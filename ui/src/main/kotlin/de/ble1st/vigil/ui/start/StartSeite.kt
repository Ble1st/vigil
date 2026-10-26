package de.ble1st.vigil.ui.start

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.StatusAussage
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Zeitformat
import de.ble1st.vigil.ui.gemeinsam.anzeigename
import de.ble1st.vigil.ui.gemeinsam.exporthinweisText
import de.ble1st.vigil.ui.nachweis.CODES_KNAPP
import de.ble1st.vigil.ui.navigation.Seite

/**
 * Startseite mit ViewModel (lädt die Lage bei jeder Rückkehr).
 *
 * **Feature-Test 4 (1.1.4), Statusbanner fehlte:** Der Inhalt scrollte über einen gemerkten Stand
 * (`rememberScrollState`, von der Navigation gespeichert). Wer auf der Startseite nach unten gescrollt hatte (etwa zu
 * „Bereiche“) und von einer anderen Seite zurückkam, fand die Seite wieder unten – das Ausfall-Banner lag oberhalb des
 * sichtbaren Bereichs, unter dem Titel stand gleich „Zu den Wächtern“; der Barrierefreiheitsbaum meldete die
 * Bannertexte als unsichtbar. Jetzt beginnt die Seite bei jeder Rückkehr (Navigation, App wieder im Vordergrund) oben,
 * und eine neue Aussage ab Warnung (Banner) holt die Seite nach oben.
 */
@Composable
fun StartSeite(vm: StartViewModel, onOeffnen: (Seite) -> Unit) {
    val scroll = remember { ScrollState(0) }
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    // M6-D2 Befund 2: solange die Seite sichtbar ist, liest sie nach jeder Änderung der Lage neu.
    val lebenszyklus = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(vm, lebenszyklus) {
        lebenszyklus.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            scroll.scrollTo(0)
            vm.beobachten()
        }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    LaunchedEffect(z.aussage) {
        if (z.aussage.stufe.alsBanner && scroll.value > 0) scroll.animateScrollTo(0)
    }
    StartInhalt(z, scroll, onOeffnen)
}

/**
 * Startseite (Plan §3.4): **eine** große Aussage, Lage-Karte (Stufe, offene Abweichungen, letzter Export,
 * Protokoll) und die Bereiche. Ohne Device Owner „Nicht verwaltet“ (adb-Hinweis, kein Knopf); solange die
 * Einführung offen ist, führt nur ein Weg weiter – in die Einführung.
 */
@Composable
fun StartInhalt(z: StartZustand, scroll: ScrollState? = null, onOeffnen: (Seite) -> Unit) {
    val lage = z.lage
    if (lage != null && !lage.deviceOwner) {
        NichtVerwaltetSeite(zurueck = null)
        return
    }
    VigilSeite(titel = stringResource(R.string.seite_start), scrollZustand = scroll) {
        StatusAussage(
            aussage = stringResource(z.aussage.text),
            stufe = z.aussage.stufe,
            satz = z.aussage.satz?.let { stringResource(it) },
        )
        if (lage == null) return@VigilSeite
        if (lage.ausfaelle.isNotEmpty()) {
            Button(
                onClick = { onOeffnen(Seite.WAECHTER) },
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("start_ausfall"),
            ) { Text(stringResource(R.string.start_ausfall_weg)) }
        }
        // M7-D1-Befund 2: der E-99-Kopf „Achtung – Auswege prüfen.“ führt wie ein Ausfall zur Wächter-Seite.
        if (z.aussage.text == R.string.start_aussage_auswege) {
            Button(
                onClick = { onOeffnen(Seite.WAECHTER) },
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("start_auswege"),
            ) { Text(stringResource(R.string.start_auswege_weg)) }
        }
        if (lage.schluesselFehlt) {
            Button(
                onClick = { onOeffnen(Seite.EXPORT) },
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("start_schluessel"),
            ) { Text(stringResource(R.string.start_schluessel_weg)) }
        }
        if (lage.einfuehrungOffen) {
            Button(
                onClick = { onOeffnen(Seite.EINFUEHRUNG) },
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
            ) { Text(stringResource(R.string.start_einfuehrung_fortsetzen)) }
        }
        LageKarte(lage)
        if (!lage.einfuehrungOffen) {
            ListenAbschnitt(titel = stringResource(R.string.start_bereiche)) {
                listOf(Seite.SCHUTZ, Seite.WAECHTER, Seite.PROTOKOLL, Seite.EINSTELLUNGEN).forEachIndexed { i, s ->
                    if (i > 0) Trennlinie()
                    NavigationsZeile(titel = stringResource(s.titel), onClick = { onOeffnen(s) })
                }
            }
        }
    }
}

@Composable
private fun LageKarte(l: Lage) {
    VigilKarte {
        Text(stringResource(R.string.start_lage), style = MaterialTheme.typography.titleMedium)
        Zeile(stringResource(R.string.lage_stufe), stufeText(l.stufe))
        Zeile(
            stringResource(R.string.lage_offen),
            when (l.offen) {
                null -> stringResource(R.string.nicht_lesbar)
                0 -> stringResource(R.string.offen_keine)
                else -> l.offen.toString()
            },
        )
        ExportZeilen(l)
        Zeile(stringResource(R.string.lage_protokoll), protokollText(l.protokoll))
        if (l.adbSperreOffen) Zeile(stringResource(R.string.lage_adb), stringResource(R.string.lage_adb_offen))
        l.ausfaelle.forEach { w -> Zeile(stringResource(R.string.lage_ausfall), w.anzeigename()) }
        l.auswegPruefbar?.let {
            Zeile(stringResource(R.string.lage_ausweg), stringResource(R.string.ue_ausweg_nur, it))
        }
        if (l.fremdeSignatur) {
            Zeile(stringResource(R.string.lage_signatur), stringResource(R.string.lage_signatur_fremd))
        }
        if (l.netzwegAusgesetzt) {
            Zeile(stringResource(R.string.lage_netzweg), stringResource(R.string.lage_netzweg_ausgesetzt))
        }
        l.offlineMinuten?.let { m ->
            Zeile(stringResource(R.string.lage_netz), stringResource(R.string.lage_offline_seit, m))
        }
        if (l.keineDisplaysperre) {
            Zeile(stringResource(R.string.lage_sperre), stringResource(R.string.lage_sperre_keine))
        }
        Zeile(
            stringResource(R.string.lage_codes),
            when (val c = l.codesUebrig) {
                null -> stringResource(R.string.nicht_lesbar)
                in 0 until CODES_KNAPP -> stringResource(R.string.lage_codes_knapp, c)
                else -> c.toString()
            },
        )
    }
}

/** #55 Export-Erinnerung und E-38 Schlüssel fehlt (M6 Dl. 2). */
@Composable
private fun ExportZeilen(l: Lage) {
    Zeile(
        stringResource(R.string.lage_export),
        (l.letzterExportWandMs?.let(::datum) ?: stringResource(R.string.export_nie)) +
            if (l.exportFaellig) " – " + stringResource(R.string.lage_export_faellig) else "",
    )
    l.exportHinweis?.takeIf { l.exportFaellig }?.let {
        Text(
            exporthinweisText(it),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("lage_export_hinweis"),
        )
    }
    if (l.schluesselFehlt) {
        Zeile(stringResource(R.string.lage_schluessel), stringResource(R.string.lage_schluessel_fehlt))
    }
}

/**
 * Eine Zeile der Lage-Karte. **B-8 (Emulatortest 23.10.2026):** bei großer Schrift (ab 150 %) steht der Wert unter der
 * Beschriftung – in zwei halben Spalten brach „23.10.2026, 21:23“ mitten in der Zahl um und „Offene Abweichungen“
 * wurde getrennt (wie `Wertzeile`, M7-Gesamttest Befund 2).
 */
@Composable
private fun Zeile(titel: String, wert: String) {
    if (LocalDensity.current.fontScale >= GROSSE_SCHRIFT) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
            Text(titel, style = MaterialTheme.typography.bodyLarge)
            Text(wert, style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VigilAbstand.m)) {
        Text(titel, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(wert, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

/** Ab dieser Schriftgröße stehen Beschriftung und Wert untereinander (wie `Wertzeile`). */
private const val GROSSE_SCHRIFT = 1.5f

@Composable
private fun stufeText(s: Stufe?): String = stringResource(
    when (s) {
        Stufe.ALLTAG -> R.string.stufe_alltag
        Stufe.FESTUNG -> R.string.stufe_festung
        null -> R.string.stufe_keine
    },
)

@Composable
private fun protokollText(k: Kettenbefund?): String = when (k) {
    is Kettenbefund.Intakt -> stringResource(R.string.protokoll_intakt, k.zeilen)
    is Kettenbefund.Abbruch -> stringResource(R.string.protokoll_abbruch)
    is Kettenbefund.Bruch -> stringResource(R.string.protokoll_bruch)
    is Kettenbefund.Unpruefbar -> stringResource(R.string.protokoll_unpruefbar)
    null -> stringResource(R.string.nicht_lesbar)
}

private fun datum(wandMs: Long): String =
    Zeitformat.datumZeit(wandMs)

/** Vigil ist nicht Device Owner (Plan §3.4 `NichtVerwaltet`): adb-Anleitung und Kontenhinweis, keine Schalter. */
@Composable
fun NichtVerwaltetSeite(zurueck: (() -> Unit)?) {
    VigilSeite(titel = stringResource(R.string.seite_nicht_verwaltet), zurueck = zurueck) {
        StatusAussage(
            aussage = stringResource(R.string.nv_aussage),
            stufe = StatusStufe.WARNUNG,
            satz = stringResource(R.string.nv_satz),
        )
        VigilKarte {
            Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
                Text(stringResource(R.string.nv_anleitung_titel), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.nv_anleitung), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.nv_befehl), style = VigilTypo.code)
                Text(stringResource(R.string.nv_konten), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
