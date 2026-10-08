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
import de.ble1st.vigil.kern.waechter.Gesundheitseintrag
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R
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
) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    WaechterInhalt(z, zurueck, oeffnen, meldungen, vm::jetztPruefen, reaktionen, automatik)
}

/**
 * Wächter (Plan §3.4 `Waechter`): je Wächter **Zustand** (Wort + Form) und **getrennt davon** die Prüfung (#23:
 * letzter Lauf, letzter Erfolg, Ausfall mit Grund) – Ausfall ≠ Zustand (Plan §4.3, M4-DoD). M5-Wächter stehen als
 * „kommt“ ausgegraut darunter. „Jetzt prüfen“ lässt alle Wächter laufen.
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
) {
    VigilSeite(titel = stringResource(R.string.seite_waechter), zurueck = zurueck) {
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
        z.geprueft?.let { Text(stringResource(R.string.w_geprueft, it), style = MaterialTheme.typography.bodyMedium) }
        z.meldung?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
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
        ListenAbschnitt(titel = stringResource(R.string.w_abschnitt_kommt)) {
            KOMMT.forEachIndexed { i, t ->
                if (i > 0) Trennlinie()
                Text(
                    stringResource(R.string.w_kommt_zeile, stringResource(t)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = VigilAbstand.s),
                )
            }
        }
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
        Text(w.titel, style = MaterialTheme.typography.titleMedium)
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
            s.zahl?.let { stringResource(s.text, it) } ?: stringResource(s.text),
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
            text = stringResource(R.string.w_ausfall, grund, zeit(g.ausfallSeitWandMs)),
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

/** Wächter-Detail mit ViewModel. */
@Composable
fun WaechterDetailSeite(vm: WaechterViewModel, id: String, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    WaechterDetailInhalt(z, id, zurueck, vm::jetztPruefen, vm::uebernehmen)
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
) {
    val w = Waechter.entries.firstOrNull { it.name == id }
    VigilSeite(titel = w?.titel ?: stringResource(R.string.seite_waechter_detail), zurueck = zurueck) {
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
        z.meldung?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
        Button(
            onClick = pruefen,
            enabled = !z.laeuft,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
        ) { Text(stringResource(if (z.laeuft) R.string.w_pruefen_laeuft else R.string.w_pruefen)) }
        Grundlinie(z, w)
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

@Composable
private fun Grundlinie(z: WaechterZustand, w: Waechter) {
    val g = z.lage?.grundlinien?.von(w) ?: return
    ListenAbschnitt(titel = stringResource(R.string.w_grundlinie, g.bekannt.size, zeit(g.gesetztWandMs))) {
        val alle = (g.gemeldet.map { it to true } + g.bekannt.map { it to false })
        alle.take(Waechterlogik.GRUNDLINIE_KURZ).forEachIndexed { i, (schluessel, gemeldet) ->
            if (i > 0) Trennlinie()
            val name = g.namen[schluessel]
            Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
                val anzeige = name ?: schluessel
                Text(
                    if (gemeldet) stringResource(R.string.w_gemeldet_eintrag, anzeige) else anzeige,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (name != null && name != schluessel) Text(schluessel, style = VigilTypo.code)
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
                Text(text, style = MaterialTheme.typography.bodyMedium)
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

/** M5-Wächter (K-C), noch nicht gebaut – ausgegraut als „kommt“. */
private val KOMMT: List<Int> = listOf(
    R.string.w_m5_usb,
    R.string.w_m5_sim,
    R.string.w_m5_offline,
)
