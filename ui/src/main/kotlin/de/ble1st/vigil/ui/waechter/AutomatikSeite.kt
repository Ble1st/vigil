@file:Suppress("MatchingDeclarationName") // Seite + ihre Bedienungsklasse

package de.ble1st.vigil.ui.waechter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.AkzentBadge
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.sicherheit.PinRegeln
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.PinFenster
import de.ble1st.vigil.ui.nachweis.PinFlaeche
import de.ble1st.vigil.ui.nachweis.SichererBereich
import de.ble1st.vigil.ui.nachweis.Ziffernbedienung
import de.ble1st.vigil.ui.nachweis.sichereDialogEigenschaften

/** Bedienungen der Seite „Automatik“ (Vorschau und Tests ohne ViewModel). */
class Automatikbedienung(
    val richtlinie: (KatalogId, Boolean) -> Unit = { _, _ -> },
    val werte: (Einstellwerte) -> Unit = {},
    val usbHardware: (Boolean) -> Unit = {},
    val vertrauen: (Zubehoer) -> Unit = {},
    val entfernen: (Zubehoer) -> Unit = {},
    val notfallStarten: () -> Unit = {},
    val notfallEntfernen: () -> Unit = {},
)

/** Seite „Automatik“ mit ViewModel. */
@Composable
fun AutomatikSeite(vm: AutomatikViewModel, zurueck: () -> Unit, stufenSeite: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    val b = Automatikbedienung(
        vm::richtlinie, vm::werte, vm::usbHardware, vm::vertrauen, vm::entfernen, vm::notfallStarten,
        vm::notfallEntfernen,
    )
    AutomatikInhalt(z, zurueck, stufenSeite, b)
    z.notfall?.let { n ->
        NotfallDialog(n, vm.bildschirmschutz, vm::notfallZiffer, vm::notfallLoeschen, vm::notfallWeiter) {
            vm.notfallAbbrechen()
        }
    }
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * Automatik (Plan §3.4 `Automatik`): Fristen und Automaten in Abschnitten – USB (Auto-Sperre, Hardware-Option E-78,
 * Zubehör), Diebstahl-Sperre, Inaktivitäts- und täglicher Neustart, Fehlversuchs-Schwelle, Notfall-PIN,
 * SIM-Notschalter, Offline-Schwellen, Funk-Auto-Aus, Forensik-Schutz.
 */
@Composable
fun AutomatikInhalt(z: AutomatikZustand, zurueck: (() -> Unit)?, stufenSeite: () -> Unit, b: Automatikbedienung) {
    VigilSeite(
        titel = stringResource(R.string.seite_automatik),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
        rueckmeldungTag = "au_meldung",
    ) {
        Text(stringResource(R.string.au_einleitung), style = MaterialTheme.typography.bodyLarge)
        val s = z.stand
        when {
            !z.gelesen -> Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            s == null -> Text(stringResource(R.string.au_unlesbar), style = MaterialTheme.typography.bodyLarge)
            else -> {
                val aktiv = !z.laeuft
                UsbAbschnitt(s, aktiv, b)
                ZubehoerAbschnitt(s, aktiv, b)
                DiebstahlAbschnitt(s, aktiv, b)
                NeustartAbschnitte(s, aktiv, b)
                FehlversucheAbschnitt(s, aktiv, b)
                NotfallAbschnitt(s, aktiv, b)
                NetzAbschnitte(s, aktiv, b)
                ForensikAbschnitt(s, aktiv, b, stufenSeite)
            }
        }
    }
}

@Composable
private fun UsbAbschnitt(s: Automatikstand, aktiv: Boolean, b: Automatikbedienung) {
    ListenAbschnitt(titel = stringResource(R.string.au_usb)) {
        SchalterZeile(
            titel = stringResource(R.string.au_usb_autosperre),
            beschreibung = stringResource(R.string.au_usb_autosperre_text) + " " +
                besitzText(s.haelt(AutomatikIds.USB_BESITZ)),
            an = s.an(AutomatikIds.USB_AUTOSPERRE),
            onAenderung = { b.richtlinie(AutomatikIds.USB_AUTOSPERRE, it) },
            aktiv = aktiv,
            modifier = Modifier.testTag("au_usb_autosperre"),
        )
        Trennlinie()
        val moeglich = s.usbAbschaltbar == true
        SchalterZeile(
            titel = stringResource(R.string.au_usb_hw),
            beschreibung = stringResource(if (moeglich) R.string.au_usb_hw_text else R.string.au_usb_hw_nicht_moeglich),
            an = s.werte?.usbHardware == true,
            onAenderung = b.usbHardware,
            aktiv = aktiv && s.werte != null && (moeglich || s.werte.usbHardware),
            modifier = Modifier.testTag("au_usb_hw"),
        )
    }
}

@Composable
private fun ZubehoerAbschnitt(s: Automatikstand, aktiv: Boolean, b: Automatikbedienung) {
    ListenAbschnitt(titel = stringResource(R.string.au_zubehoer)) {
        Text(stringResource(R.string.au_zubehoer_text), style = MaterialTheme.typography.bodyMedium)
        if (s.zubehoer.isEmpty()) {
            Text(stringResource(R.string.au_zubehoer_leer), style = MaterialTheme.typography.bodyMedium)
        }
        s.zubehoer.forEachIndexed { i, z ->
            if (i > 0) Trennlinie()
            Column(
                Modifier.fillMaxWidth().padding(vertical = VigilAbstand.s).testTag("zubehoer_${z.schluessel}"),
                verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
            ) {
                Text(z.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(if (z.istAoa) R.string.au_zubehoer_aoa else R.string.au_zubehoer_geraet),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (z.vertraut && z.istAoa) AkzentBadge(stringResource(R.string.au_zubehoer_vertraut_badge))
                Row(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
                    // D1-3: „vertrauen“ nur für AOA-Zubehör (nur das ist für den Forensik-Schutz vertrauensfähig).
                    if (z.istAoa && !z.vertraut) {
                        OutlinedButton(
                            onClick = { b.vertrauen(z) },
                            enabled = aktiv,
                            modifier = Modifier
                                .heightIn(min = VigilAbstand.trefferMin)
                                .testTag("vertrauen_${z.schluessel}"),
                        ) { Text(stringResource(R.string.au_zubehoer_vertrauen)) }
                    }
                    TextButton(
                        onClick = { b.entfernen(z) },
                        enabled = aktiv,
                        modifier = Modifier
                            .heightIn(min = VigilAbstand.trefferMin)
                            .testTag("entfernen_${z.schluessel}"),
                    ) { Text(stringResource(R.string.au_zubehoer_entfernen)) }
                }
            }
        }
    }
}

@Composable
private fun DiebstahlAbschnitt(s: Automatikstand, aktiv: Boolean, b: Automatikbedienung) {
    ListenAbschnitt(titel = stringResource(R.string.au_diebstahl)) {
        SchalterZeile(
            titel = stringResource(R.string.au_diebstahl_schalter),
            beschreibung = stringResource(R.string.au_diebstahl_text) + " " +
                besitzText(s.haelt(AutomatikIds.DIEBSTAHL_BESITZ)),
            an = s.an(AutomatikIds.DIEBSTAHL),
            onAenderung = { b.richtlinie(AutomatikIds.DIEBSTAHL, it) },
            aktiv = aktiv,
            modifier = Modifier.testTag("au_diebstahl"),
        )
        // V-2: Hotspot bei Sperre nicht beenden (Lockern wie jede Automatik-Einstellung mit PIN).
        val w = s.werte
        if (w != null) {
            Trennlinie()
            SchalterZeile(
                titel = stringResource(R.string.au_diebstahl_hotspot),
                beschreibung = stringResource(R.string.au_diebstahl_hotspot_text),
                an = w.hotspotBeiSperre,
                onAenderung = { b.werte(w.copy(hotspotBeiSperre = it)) },
                aktiv = aktiv,
                modifier = Modifier.testTag("au_diebstahl_hotspot"),
            )
            // N18: Mikrofon bei Sperre stumm (Verschärfung und Lockern wie jede Automatik-Einstellung mit PIN).
            Trennlinie()
            SchalterZeile(
                titel = stringResource(R.string.au_diebstahl_mikrofon),
                beschreibung = stringResource(R.string.au_diebstahl_mikrofon_text),
                an = w.mikrofonBeiSperre,
                onAenderung = { b.werte(w.copy(mikrofonBeiSperre = it)) },
                aktiv = aktiv,
                modifier = Modifier.testTag("au_diebstahl_mikrofon"),
            )
            // Kamera bei Sperre aus (Kamerasperre; Verschärfung und Lockern wie jede Automatik-Einstellung mit PIN).
            Trennlinie()
            SchalterZeile(
                titel = stringResource(R.string.au_diebstahl_kamera),
                beschreibung = stringResource(R.string.au_diebstahl_kamera_text),
                an = w.kameraBeiSperre,
                onAenderung = { b.werte(w.copy(kameraBeiSperre = it)) },
                aktiv = aktiv,
                modifier = Modifier.testTag("au_diebstahl_kamera"),
            )
        }
    }
}

@Composable
private fun NeustartAbschnitte(s: Automatikstand, aktiv: Boolean, b: Automatikbedienung) {
    val w = s.werte
    ListenAbschnitt(titel = stringResource(R.string.au_inaktivitaet)) {
        SchalterZeile(
            titel = stringResource(R.string.au_inaktivitaet_schalter),
            beschreibung = stringResource(R.string.au_inaktivitaet_text),
            an = s.an(AutomatikIds.INAKTIVITAET),
            onAenderung = { b.richtlinie(AutomatikIds.INAKTIVITAET, it) },
            aktiv = aktiv,
            modifier = Modifier.testTag("au_inaktivitaet"),
        )
        if (w != null) {
            Auswahl(
                titel = stringResource(R.string.au_frist),
                optionen = Einstellwerte.INAKTIVITAET_MINUTEN,
                wert = w.inaktivitaetMinuten,
                text = { dauer(it) },
                aktiv = aktiv,
                tag = "au_frist",
            ) { b.werte(w.copy(inaktivitaetMinuten = it)) }
        }
    }
    ListenAbschnitt(titel = stringResource(R.string.au_taeglich)) {
        SchalterZeile(
            titel = stringResource(R.string.au_taeglich_schalter),
            beschreibung = stringResource(R.string.au_taeglich_text),
            an = s.an(AutomatikIds.TAEGLICH),
            onAenderung = { b.richtlinie(AutomatikIds.TAEGLICH, it) },
            aktiv = aktiv,
            modifier = Modifier.testTag("au_taeglich"),
        )
        if (w != null) {
            Auswahl(
                titel = stringResource(R.string.au_uhrzeit),
                optionen = Einstellwerte.NEUSTART_MINUTEN,
                wert = w.neustartMinute,
                text = { uhrzeit(it) },
                aktiv = aktiv,
                tag = "au_uhrzeit",
            ) { b.werte(w.copy(neustartMinute = it)) }
        }
    }
}

@Composable
private fun FehlversucheAbschnitt(s: Automatikstand, aktiv: Boolean, b: Automatikbedienung) {
    val w = s.werte ?: return
    ListenAbschnitt(titel = stringResource(R.string.au_fehlversuche)) {
        // E-87: die Katalog-ID bindet die Reaktion; gezählt und protokolliert wird immer.
        SchalterZeile(
            titel = stringResource(R.string.au_fehlversuche_schalter),
            beschreibung = stringResource(R.string.au_fehlversuche_schalter_text),
            an = s.an(AutomatikIds.FEHLVERSUCHSSCHUTZ),
            onAenderung = { b.richtlinie(AutomatikIds.FEHLVERSUCHSSCHUTZ, it) },
            aktiv = aktiv,
            modifier = Modifier.testTag("au_fehlversuchsschutz"),
        )
        Text(stringResource(R.string.au_fehlversuche_text), style = MaterialTheme.typography.bodyMedium)
        Auswahl(
            titel = stringResource(R.string.au_schwelle),
            optionen = Einstellwerte.FEHLVERSUCHE,
            wert = w.fehlversuchSchwelle,
            text = { pluralStringResource(R.plurals.au_schwelle_wert, it, it) },
            aktiv = aktiv,
            tag = "au_schwelle",
        ) { b.werte(w.copy(fehlversuchSchwelle = it)) }
    }
}

@Composable
private fun NotfallAbschnitt(s: Automatikstand, aktiv: Boolean, b: Automatikbedienung) {
    ListenAbschnitt(titel = stringResource(R.string.au_notfall)) {
        Text(stringResource(R.string.au_notfall_text), style = MaterialTheme.typography.bodyMedium)
        val gesetzt = s.notfallGesetzt
        Text(
            stringResource(
                when (gesetzt) {
                    true -> R.string.au_notfall_an
                    false -> R.string.au_notfall_aus
                    null -> R.string.au_notfall_unlesbar
                },
            ),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.testTag("au_notfall_stand"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            OutlinedButton(
                onClick = b.notfallStarten,
                enabled = aktiv && gesetzt != null,
                modifier = Modifier.heightIn(min = VigilAbstand.trefferMin).testTag("au_notfall_setzen"),
            ) {
                val t = if (gesetzt == true) R.string.au_notfall_aendern else R.string.au_notfall_einrichten
                Text(stringResource(t))
            }
            if (gesetzt == true) {
                TextButton(
                    onClick = b.notfallEntfernen,
                    enabled = aktiv,
                    modifier = Modifier.heightIn(min = VigilAbstand.trefferMin).testTag("au_notfall_entfernen"),
                ) { Text(stringResource(R.string.au_notfall_entfernen)) }
            }
        }
    }
}

@Composable
private fun NetzAbschnitte(s: Automatikstand, aktiv: Boolean, b: Automatikbedienung) {
    val w = s.werte ?: return
    ListenAbschnitt(titel = stringResource(R.string.au_sim)) {
        SchalterZeile(
            titel = stringResource(R.string.au_sim_schalter),
            beschreibung = stringResource(R.string.au_sim_text),
            an = w.simNotschalter,
            onAenderung = { b.werte(w.copy(simNotschalter = it)) },
            aktiv = aktiv,
            modifier = Modifier.testTag("au_sim"),
        )
    }
    ListenAbschnitt(titel = stringResource(R.string.au_offline)) {
        Text(stringResource(R.string.au_offline_text), style = MaterialTheme.typography.bodyMedium)
        Einstellwerte.OFFLINE_MINUTEN.forEachIndexed { i, m ->
            if (i > 0) Trennlinie()
            SchalterZeile(
                titel = stringResource(R.string.au_offline_schwelle, dauer(m)),
                an = m in w.offlineSchwellen,
                onAenderung = { an ->
                    b.werte(w.copy(offlineSchwellen = if (an) w.offlineSchwellen + m else w.offlineSchwellen - m))
                },
                aktiv = aktiv,
                modifier = Modifier.testTag("au_offline_$m"),
            )
        }
    }
    ListenAbschnitt(titel = stringResource(R.string.au_funk)) {
        Text(stringResource(R.string.au_funk_text), style = MaterialTheme.typography.bodyMedium)
        SchalterZeile(
            titel = stringResource(R.string.au_funk_wlan),
            an = w.funkAusWlan,
            onAenderung = { b.werte(w.copy(funkAusWlan = it)) },
            aktiv = aktiv,
            modifier = Modifier.testTag("au_funk_wlan"),
        )
        Trennlinie()
        SchalterZeile(
            titel = stringResource(R.string.au_funk_bt),
            an = w.funkAusBt,
            onAenderung = { b.werte(w.copy(funkAusBt = it)) },
            aktiv = aktiv,
            modifier = Modifier.testTag("au_funk_bt"),
        )
        Auswahl(
            titel = stringResource(R.string.au_funk_frist),
            optionen = Einstellwerte.FUNK_AUS_MINUTEN,
            wert = w.funkAusMinuten,
            text = { dauer(it) },
            aktiv = aktiv,
            tag = "au_funk_frist",
        ) { b.werte(w.copy(funkAusMinuten = it)) }
    }
}

@Composable
private fun ForensikAbschnitt(s: Automatikstand, aktiv: Boolean, b: Automatikbedienung, stufenSeite: () -> Unit) {
    ListenAbschnitt(titel = stringResource(R.string.au_forensik)) {
        SchalterZeile(
            titel = stringResource(R.string.au_forensik_schalter),
            beschreibung = stringResource(R.string.au_forensik_text),
            an = s.an(AutomatikIds.FORENSIK),
            onAenderung = { b.richtlinie(AutomatikIds.FORENSIK, it) },
            aktiv = aktiv,
            modifier = Modifier.testTag("au_forensik"),
        )
        TextButton(onClick = stufenSeite) { Text(stringResource(R.string.au_forensik_verweis)) }
    }
}

/** Feste Auswahl (nur gültige Werte, E-43) als Knopf mit Menü. */
@Suppress("LongParameterList") // ein Auswahl-Element: Titel, Optionen, Wert, Text, Zustand, Kennung, Rückruf
@Composable
private fun Auswahl(
    titel: String,
    optionen: List<Int>,
    wert: Int,
    text: @Composable (Int) -> String,
    aktiv: Boolean,
    tag: String,
    onWahl: (Int) -> Unit,
) {
    var offen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s),
    ) {
        Text(titel, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { offen = true }, enabled = aktiv, modifier = Modifier.testTag(tag)) {
                Text(text(wert))
            }
            DropdownMenu(expanded = offen, onDismissRequest = { offen = false }) {
                optionen.forEach { o ->
                    DropdownMenuItem(
                        text = { Text(text(o)) },
                        onClick = {
                            offen = false
                            onWahl(o)
                        },
                        modifier = Modifier.testTag("${tag}_$o"),
                    )
                }
            }
        }
    }
}

/** Status einer Besitzliste: „gerade gesetzt: n“ bzw. „nichts gesetzt“. */
@Composable
private fun besitzText(h: Set<String>?): String = when {
    h == null -> stringResource(R.string.au_besitz_unlesbar)
    h.isEmpty() -> stringResource(R.string.au_besitz_leer)
    else -> pluralStringResource(R.plurals.au_besitz_gesetzt, h.size, h.size)
}

@Composable
private fun dauer(minuten: Int): String = when {
    // M5-Gesamttest Befund 4: „1 Tag“, „3 Tage“.
    minuten % MINUTEN_TAG == 0 -> pluralStringResource(R.plurals.au_tage, minuten / MINUTEN_TAG, minuten / MINUTEN_TAG)
    minuten % MINUTEN_STUNDE == 0 -> stringResource(R.string.au_stunden, minuten / MINUTEN_STUNDE)
    else -> stringResource(R.string.au_minuten, minuten)
}

private fun uhrzeit(minute: Int): String = "%02d:%02d".format(minute / MINUTEN_STUNDE, minute % MINUTEN_STUNDE)

private const val MINUTEN_STUNDE = 60
private const val MINUTEN_TAG = 1440

/**
 * Neue Notfall-PIN zweimal eingeben (eigenes sicheres Dialogfenster, dieselbe [PinFlaeche] wie jeder PIN-Dialog);
 * danach fragt der Nachweis die Haupt-PIN ab.
 */
@Composable
fun NotfallDialog(
    n: Notfalleingabe,
    schutz: Boolean,
    ziffer: (Char) -> Unit,
    loeschen: () -> Unit,
    weiter: () -> Unit,
    abbrechen: () -> Unit,
) {
    Dialog(onDismissRequest = abbrechen, properties = sichereDialogEigenschaften(systembreite = false)) {
        SichererBereich(schutz)
        PinFenster {
            PinFlaeche(
                ziffern = n.ziffern,
                meldung = n.meldung?.let { stringResource(it) },
                bedienung = Ziffernbedienung(
                    ziffer = ziffer,
                    loeschen = loeschen,
                    bestaetigen = weiter,
                    text = stringResource(R.string.weiter),
                    aktiv = true,
                    bestaetigenAktiv = n.ziffern >= PinRegeln.MINDESTLAENGE,
                ),
                modifier = Modifier.testTag("notfall_dialog"),
            ) {
                Text(stringResource(R.string.au_notfall), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(if (n.zweite) R.string.au_notfall_zweite else R.string.au_notfall_erste),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(stringResource(R.string.au_notfall_regeln_text), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = abbrechen) { Text(stringResource(R.string.abbrechen)) }
            }
        }
    }
}
