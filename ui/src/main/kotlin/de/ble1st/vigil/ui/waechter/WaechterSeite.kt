package de.ble1st.vigil.ui.waechter

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.waechter.Ausweg
import de.ble1st.vigil.kern.waechter.AuswegBewerter
import de.ble1st.vigil.kern.waechter.Auswegbefund
import de.ble1st.vigil.kern.waechter.Auswegzustand
import de.ble1st.vigil.kern.waechter.Gesundheitseintrag
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Kerntexte
import de.ble1st.vigil.ui.gemeinsam.NeuLesenImVordergrund
import de.ble1st.vigil.ui.gemeinsam.anzeigename
import de.ble1st.vigil.ui.gemeinsam.kernText
import de.ble1st.vigil.ui.gemeinsam.oder
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Wächter-Seite mit ViewModel. */
@Composable
fun WaechterSeite(
    vm: WaechterViewModel,
    zurueck: () -> Unit,
    oeffnen: (Waechter) -> Unit,
    meldungen: () -> Unit,
    reaktionen: () -> Unit = {},
    automatik: () -> Unit = {},
    kiosk: () -> Unit = {},
) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    // E-97: solange die Seite sichtbar ist, nach jeder Lage-Änderung neu lesen (wie die Startseite).
    NeuLesenImVordergrund(vm.lageStand, vm::laden)
    val z by vm.stand.collectAsStateWithLifecycle()
    WaechterInhalt(z, zurueck, oeffnen, meldungen, vm::jetztPruefen, reaktionen, automatik, kiosk)
}

/**
 * Wächter (Plan §3.4 `Waechter`): je Wächter **Zustand** (Wort + Form) und **getrennt davon** die Prüfung (#23:
 * letzter Lauf, letzter Erfolg, Ausfall mit Grund) – Ausfall ≠ Zustand (Plan §4.3, M4-DoD). Seit M5 Dl. 4 stehen
 * auch alle Automaten mit Zustand und Gesundheit da. „Jetzt prüfen“ lässt alle Wächter laufen.
 */
@Composable
fun WaechterInhalt(
    z: WaechterZustand,
    zurueck: (() -> Unit)?,
    oeffnen: (Waechter) -> Unit,
    meldungen: () -> Unit,
    pruefen: () -> Unit,
    reaktionen: () -> Unit = {},
    automatik: () -> Unit = {},
    kiosk: () -> Unit = {},
) {
    VigilSeite(
        titel = stringResource(R.string.seite_waechter),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
    ) {
        if (!z.gelesen) {
            Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        Text(stringResource(R.string.w_einleitung), style = MaterialTheme.typography.bodyMedium)
        Button(
            onClick = pruefen,
            enabled = !z.laeuft,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("jetzt_pruefen"),
        ) { Text(stringResource(if (z.laeuft) R.string.w_pruefen_laeuft else R.string.w_pruefen)) }
        z.geprueft?.let {
            Text(pluralStringResource(R.plurals.w_geprueft, it, it), style = MaterialTheme.typography.bodyMedium)
        }
        OutlinedButton(
            onClick = meldungen,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
        ) { Text(stringResource(R.string.seite_meldungen)) }
        OutlinedButton(
            onClick = reaktionen,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("zu_reaktionen"),
        ) { Text(stringResource(R.string.seite_reaktionen)) }
        OutlinedButton(
            onClick = automatik,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("zu_automatik"),
        ) { Text(stringResource(R.string.seite_automatik)) }
        // M6-D1 Befund 1: die Seite Kiosk war registriert, aber von nirgends erreichbar.
        OutlinedButton(
            onClick = kiosk,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("zu_kiosk"),
        ) { Text(stringResource(R.string.seite_kiosk)) }
        ListenAbschnitt(titel = stringResource(R.string.w_abschnitt_kb)) {
            Waechterlogik.KB.forEachIndexed { i, w ->
                if (i > 0) Trennlinie()
                Waechterzeile(z, w) { oeffnen(w) }
            }
        }
        ListenAbschnitt(titel = stringResource(R.string.w_abschnitt_fremde_hand)) {
            Waechterlogik.FREMDE_HAND.forEachIndexed { i, w ->
                if (i > 0) Trennlinie()
                Waechterzeile(z, w) { oeffnen(w) }
            }
        }
        ListenAbschnitt(titel = stringResource(R.string.w_abschnitt_ablaeufe)) {
            Waechterlogik.ABLAEUFE.forEachIndexed { i, w ->
                if (i > 0) Trennlinie()
                Waechterzeile(z, w) { oeffnen(w) }
            }
        }
        ListenAbschnitt(titel = stringResource(R.string.w_abschnitt_automaten)) {
            Waechterlogik.AUTOMATEN.forEachIndexed { i, w ->
                if (i > 0) Trennlinie()
                Waechterzeile(z, w) { oeffnen(w) }
            }
        }
    }
}

/** #67: Zustand je Ausweg, Zählung wie L2 und die Mängel (M6 Dl. 3). */
@Composable
private fun AuswegDetail(b: Auswegbefund?) {
    if (b == null) return
    ListenAbschnitt(titel = stringResource(R.string.w_auswege_titel), modifier = Modifier.testTag("auswege")) {
        Ausweg.entries.forEach { a ->
            val wort = when (b.je[a]) {
                Auswegzustand.OK -> R.string.w_ausweg_ok
                Auswegzustand.FEHLT -> R.string.w_ausweg_fehlt
                else -> R.string.w_ausweg_unlesbar
            }
            val grund = b.gruende[a]?.let { " – ${kernText(it)}" }.orEmpty()
            Text(
                "${stringResource(Kerntexte.ausweg(a))}: ${stringResource(wort)}$grund",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Text(
            stringResource(R.string.w_ausweg_gezaehlt, b.pruefbar, AuswegBewerter.MINDESTENS),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (b.maengel.isNotEmpty()) {
        val tag = Modifier.testTag("ausweg_maengel")
        ListenAbschnitt(titel = stringResource(R.string.w_auswege_maengel), modifier = tag) {
            b.maengel.forEach { Text(kernText(it), style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

/** #16 (E-17): Zustand der Systemfunktion mit Erklärung und Einstellungen-Pfad; nie eine Meldung. */
@Composable
private fun AutoRevokeDetail(text: String?) {
    ListenAbschnitt(titel = stringResource(R.string.w_ar_titel), modifier = Modifier.testTag("auto_revoke")) {
        val anzeige = text?.let { kernText(it) } ?: stringResource(R.string.w_zustand_ar_unlesbar)
        Text(anzeige, style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.w_ar_erklaerung), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Eine Zeile: Name, Zustand (Badge mit Wort) und darunter die Prüfung bzw. der Ausfall (eigenes Badge). */
@Composable
private fun Waechterzeile(z: WaechterZustand, w: Waechter, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.zeileZweizeilig)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = VigilAbstand.s)
            .testTag("waechter_${w.name}"),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        Text(w.anzeigename(), style = MaterialTheme.typography.titleMedium)
        Zustandszeile(z, w)
        Pruefzeile(z.ausfall(w), w)
    }
}

@Composable
fun Zustandszeile(z: WaechterZustand, w: Waechter) {
    val s = z.zustand(w)
    StatusBadge(
        stufe = s.stufe,
        text = stringResource(
            R.string.w_zustand_text,
            when {
                s.zahl == null -> stringResource(s.text)
                s.mehrzahl -> pluralStringResource(s.text, s.zahl, s.zahl)
                else -> stringResource(s.text, s.zahl)
            },
        ),
        modifier = Modifier.testTag("zustand_${w.name}"),
    )
}

/** Gesundheit #23 getrennt vom Zustand: Ausfall als eigenes Badge, sonst letzter Lauf und letzter Erfolg. */
@Composable
fun Pruefzeile(g: Gesundheitseintrag, w: Waechter) {
    val grund = g.ausfall
    if (grund != null) {
        StatusBadge(
            stufe = StatusStufe.AUSFALL,
            text = stringResource(R.string.w_ausfall, kernText(grund), zeit(g.ausfallSeitWandMs)),
            modifier = Modifier.testTag("ausfall_${w.name}"),
        )
    } else {
        Text(
            if (g.letzterLaufWandMs == null) {
                stringResource(R.string.w_nie_gelaufen)
            } else {
                stringResource(R.string.w_pruefung, zeit(g.letzterLaufWandMs), zeit(g.letzterErfolgWandMs))
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("pruefung_${w.name}"),
        )
    }
}

/** Wächter-Detail mit ViewModel; [wege] führen zu anderen Seiten (F-Netzprotokoll-Auswertung). */
@Composable
fun WaechterDetailSeite(vm: WaechterViewModel, id: String, zurueck: () -> Unit, wege: Waechterwege = Waechterwege()) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        // F-WLAN-Standortrecht (1.1.11): Vigil ist im Vordergrund – Android gibt Netznamen jetzt heraus.
        if (id == Waechter.WLAN_SICHERHEIT.name) vm.wlanAuffrischen()
        onPauseOrDispose { }
    }
    // E-97: solange die Seite sichtbar ist, nach jeder Lage-Änderung neu lesen (wie die Startseite).
    NeuLesenImVordergrund(vm.lageStand, vm::laden)
    // AA-A1 (Emulator-Feature-Test 14, 1.1.15): die WLAN-Seite liest nach jedem Lauf des WLAN-Wächters neu – Verbinden,
    // Trennen und eine wesentliche Änderung erscheinen ohne „Jetzt prüfen“ (Rückruf der Wache → 2 s Entprellung →
    // Lauf → hier ohne weitere Ruhe). Kein Takt, kein zusätzlicher Lauf; bis 1.1.14 nur nach neuer Protokollzeile.
    if (id == Waechter.WLAN_SICHERHEIT.name) NeuLesenImVordergrund(vm.wlanStand, vm::laden, ruheMs = 0L)
    val z by vm.stand.collectAsStateWithLifecycle()
    val alle = wege.mitWlan(vm::wlanOrtEinschalten, vm::wlanOrtAusschalten, vm::wlanAnfrage)
        .mitHintergrund(vm::wlanHintergrundEinschalten, vm::wlanHintergrundAusschalten, vm::wlanHintergrundAnfrage)
    WaechterDetailInhalt(z, id, zurueck, vm::jetztPruefen, vm::uebernehmen, alle, vm::bestaetigen)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * Wächter-Detail (Plan §3.4 `Waechter/{id}`): Beschreibung, Zustand und Prüfung getrennt, Grundlinie (gekürzt, Name
 * und Kennung), letzte Ereignisse aus dem Protokoll, „Jetzt prüfen“ und – bei Mengen-Wächtern – „Grundlinie
 * übernehmen“ mit frischer PIN.
 */
@Composable
fun WaechterDetailInhalt(
    z: WaechterZustand,
    id: String,
    zurueck: (() -> Unit)?,
    pruefen: () -> Unit,
    uebernehmen: (Waechter) -> Unit,
    wege: Waechterwege = Waechterwege(),
    bestaetigen: (Waechter, String) -> Unit = { _, _ -> },
) {
    val w = Waechter.entries.firstOrNull { it.name == id }
    VigilSeite(
        titel = w?.anzeigename() ?: stringResource(R.string.seite_waechter_detail),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
    ) {
        if (w == null) {
            Text(stringResource(R.string.w_unbekannt, id), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        Text(stringResource(Waechtertexte.beschreibung(w)), style = MaterialTheme.typography.bodyLarge)
        if (!z.gelesen) {
            Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        Zustandszeile(z, w)
        Pruefzeile(z.ausfall(w), w)
        Button(
            onClick = pruefen,
            enabled = !z.laeuft,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
        ) { Text(stringResource(if (z.laeuft) R.string.w_pruefen_laeuft else R.string.w_pruefen)) }
        if (w == Waechter.AUSWEGE) AuswegDetail(z.lage?.auswege)
        if (w == Waechter.AUTO_REVOKE) AutoRevokeDetail(z.ausfall(w).gemeldet)
        Detailansicht(z, w, bestaetigen, wege)
        if (z.lage?.uebernehmbar?.contains(w) == true) {
            OutlinedButton(
                onClick = { uebernehmen(w) },
                enabled = !z.laeuft,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("uebernehmen"),
            ) { Text(stringResource(R.string.w_uebernehmen)) }
            Text(stringResource(R.string.w_uebernehmen_hinweis), style = MaterialTheme.typography.bodySmall)
        }
        LetzteEreignisse(z, w)
    }
}

/** Detailansicht je Wächter: eigene Ansichten statt der Rohgrundlinie (Merkmale, Prüfwerte), sonst die Grundlinie. */
@Composable
private fun Detailansicht(
    z: WaechterZustand,
    w: Waechter,
    bestaetigen: (Waechter, String) -> Unit,
    wege: Waechterwege,
) {
    when (w) {
        // 16.10.2026: eigene Detailansichten statt der Rohgrundlinie (Merkmale, Prüfwerte).
        Waechter.INSTALLER_HERKUNFT -> InstallerDetail(z, bestaetigen)
        Waechter.BLUETOOTH_KOPPLUNG -> BluetoothDetail(z)
        Waechter.TRACKER_SCAN -> TrackerDetail(z)
        // F-Rufumleitung (1.1.0): je SIM-Abo Zustand, Prüfen/Löschen und Grenzen.
        Waechter.RUFUMLEITUNG -> RufumleitungDetail(z)
        // F-Eingriffswerkzeuge (1.1.0): Befunde je App mit Vertrauen (PIN), Systembau, Was tun, Grenzen.
        Waechter.EINGRIFFSWERKZEUGE -> EingriffDetail(z, bestaetigen)
        // F-Kamera/Mikrofon bei Sperre (1.1.0): letzte Sitzungen bei Sperre, Was tun (Datenschutz), Grenzen.
        Waechter.SENSOR_BEI_SPERRE -> SensorDetail(z)
        // F-Bildschirmübertragung (1.1.0): aktive und letzte Ziele mit Vertrauen (PIN), Was tun, Grenzen.
        Waechter.BILDSCHIRM_UEBERTRAGUNG -> UebertragungDetail(z, bestaetigen)
        // F-WLAN-Wächter (1.1.0): aktuelle Verbindung, Richtlinien, letzte unsichere Verbindungen, Was tun, Grenzen.
        // F-WLAN-Standortrecht (1.1.11): dazu die Karte „Netznamen prüfen“ und die gespeicherten WLANs.
        Waechter.WLAN_SICHERHEIT -> WlanDetail(z, bestaetigen, wege)
        // F-Netzprotokoll-Auswertung (1.1.0): Stand, offene Befunde mit Vertrauen (PIN), Wege, Grenzen.
        Waechter.NETZ_AUSWERTUNG -> NetzauswertungDetail(z, bestaetigen, wege)
        else -> Grundlinie(z, w)
    }
}

@Composable
private fun Grundlinie(z: WaechterZustand, w: Waechter) {
    val g = z.lage?.grundlinien?.von(w) ?: return
    ListenAbschnitt(titel = stringResource(R.string.w_grundlinie, g.bekannt.size, zeit(g.gesetztWandMs))) {
        val alle = (g.gemeldet.map { it to true } + g.bekannt.map { it to false })
        alle.take(Waechterlogik.GRUNDLINIE_KURZ).forEachIndexed { i, (schluessel, gemeldet) ->
            if (i > 0) Trennlinie()
            val name = g.namen[schluessel]
            Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
                // B-7: deutsche Schlüssel und Namen (Rollen, Phasen, Displaysperre, Kennungen) übersetzt anzeigen.
                val anzeige = Grundlinientexte.anzeige(w, schluessel, name)
                Text(
                    if (gemeldet) stringResource(R.string.w_gemeldet_eintrag, anzeige) else anzeige,
                    style = MaterialTheme.typography.bodyMedium,
                )
                // C-2: Zweite Zeile lesbar (Rolle: Paket, Wert der Kennung), sonst der Schlüssel als Code.
                Grundlinientexte.unterzeile(w, schluessel, name)?.let { Text(it, style = VigilTypo.code) }
            }
        }
        if (alle.size > Waechterlogik.GRUNDLINIE_KURZ) {
            Text(
                stringResource(R.string.w_weitere, alle.size - Waechterlogik.GRUNDLINIE_KURZ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun LetzteEreignisse(z: WaechterZustand, w: Waechter) {
    val letzte = Waechterlogik.letzte(z.zeilen.orEmpty(), w)
    ListenAbschnitt(titel = stringResource(R.string.w_letzte)) {
        if (letzte.isEmpty()) Text(stringResource(R.string.w_letzte_keine), style = MaterialTheme.typography.bodyMedium)
        letzte.forEachIndexed { i, (k, text) ->
            if (i > 0) Trennlinie()
            Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
                Text("#${k.n} · ${zeit(k.wandMs)}", style = MaterialTheme.typography.labelLarge)
                // B-7: Ereignisse mit ihrem Meldungstitel (nie der Enum-Name), Befunde und Sicherheitszeilen übersetzt.
                val ereignis = Eintraege.alsEreignis(k)
                val anzeige = ereignis?.let { Kerntexte.meldetitel(it).oder(text) } ?: kernText(text)
                Text(anzeige, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Wanduhr als Text; `null`/0 ⇒ „–“. */
fun zeit(wandMs: Long?): String = if (wandMs == null || wandMs <= 0L) {
    "–"
} else {
    DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").format(Instant.ofEpochMilli(wandMs).atZone(ZoneId.systemDefault()))
}
