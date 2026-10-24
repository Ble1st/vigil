package de.ble1st.vigil.ui.schutz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.frist.Frist
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinie
import de.ble1st.vigil.kern.modell.Risiko
import de.ble1st.vigil.kern.modell.Wirkungsart
import de.ble1st.vigil.kern.modell.Zuordnung
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.frist.FristListe
import de.ble1st.vigil.ui.frist.FristViewModel
import de.ble1st.vigil.ui.frist.Fristwahl
import de.ble1st.vigil.ui.gemeinsam.Ergebnisband
import de.ble1st.vigil.ui.nachweis.NachweisDialoge

/** Richtlinien-Detail mit ViewModel. */
@Composable
fun RichtlinieSeite(
    vm: SchutzViewModel,
    id: String,
    zurueck: () -> Unit,
    onWerte: (() -> Unit)?,
    onAnzeige: (() -> Unit)? = null,
    fristen: FristViewModel? = null,
) {
    LifecycleResumeEffect(vm, fristen) {
        vm.laden()
        fristen?.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    // BF-03: nach einer Fristaktion („Jetzt wieder einschalten“ …) Soll und Ist der Seite neu lesen.
    val fristAktionen = fristen?.stand?.collectAsStateWithLifecycle()?.value?.abgeschlossen ?: 0
    var gesehen by remember { mutableStateOf(fristAktionen) }
    LaunchedEffect(fristAktionen) {
        if (fristAktionen != gesehen) {
            gesehen = fristAktionen
            vm.laden()
        }
    }
    val kid = runCatching { KatalogId(id) }.getOrNull()
    RichtlinieInhalt(
        z,
        id,
        zurueck,
        onWerte,
        onAnzeige,
        befristet = if (vm.fristMoeglich) vm::befristet else null,
        zusatz = { if (fristen != null && kid != null) FristListe(fristen, setOf(kid)) },
    ) { k, an -> vm.einzeln(k, an) }
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * Richtlinien-Detail (Plan §3.4 `Richtlinie/{id}`): Erklärung, Bereich, Umsetzung mit API-Herkunft, Risiko mit den
 * Prüfregeln (Aussperr-Relevanz), Wert-Hinweis (E-43), Soll/Ist und **ein** Schalter über den Pfad.
 */
@Composable
fun RichtlinieInhalt(
    z: SchutzZustand,
    id: String,
    zurueck: (() -> Unit)?,
    onWerte: (() -> Unit)?,
    onAnzeige: (() -> Unit)? = null,
    befristet: ((KatalogId, Frist) -> Unit)? = null,
    zusatz: @Composable () -> Unit = {},
    einzeln: (KatalogId, Boolean) -> Unit,
) {
    VigilSeite(titel = stringResource(R.string.seite_richtlinie), zurueck = zurueck) {
        val r = runCatching { KatalogId(id) }.getOrNull()?.let(Katalog::finde)
        if (r == null) {
            Text(stringResource(R.string.rl_unbekannt, id), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        val t = Richtlinientexte.zu(r.id)
        Text(richtlinienName(r.id), style = MaterialTheme.typography.headlineSmall)
        t?.let { Text(stringResource(it.erklaerung), style = MaterialTheme.typography.bodyLarge) }
        VigilKarte {
            Wertzeile(stringResource(R.string.rl_kennung), r.id.wert, code = true)
            Wertzeile(stringResource(R.string.rl_bereich), stringResource(bereich(r.zuordnung)))
            Wertzeile(stringResource(R.string.rl_umsetzung), stringResource(wirkung(r.wirkung)))
            // B-7: deutsche Wörter der API-Herkunft („App-Logik“, „bzw.“) in der Sprache der Oberfläche.
            val res = LocalResources.current
            t?.let { Text(Richtlinientexte.anzeige(it.api, res::getString), style = VigilTypo.code) }
            Wertzeile(stringResource(R.string.rl_risiko), stringResource(risiko(r.risiko)))
            Text(pruefregelText(r), style = MaterialTheme.typography.bodyMedium)
        }
        if (r.id in Richtlinientexte.MIT_WERT) {
            Text(stringResource(R.string.rl_wert_hinweis), style = MaterialTheme.typography.bodyMedium)
            if (onWerte != null) {
                ListenAbschnitt { NavigationsZeile(stringResource(R.string.rl_wert_oeffnen), onClick = onWerte) }
            }
        }
        if (r.id in Richtlinientexte.MIT_ANZEIGE) {
            Text(stringResource(R.string.rl_anzeige_hinweis), style = MaterialTheme.typography.bodyMedium)
            if (onAnzeige != null) {
                ListenAbschnitt { NavigationsZeile(stringResource(R.string.seite_anzeige), onClick = onAnzeige) }
            }
        }
        Stand(z, r, befristet, einzeln)
        zusatz()
    }
}

@Composable
private fun Stand(
    z: SchutzZustand,
    r: Richtlinie,
    befristet: ((KatalogId, Frist) -> Unit)?,
    einzeln: (KatalogId, Boolean) -> Unit,
) {
    val lage = z.lage
    if (lage == null) {
        val text = if (z.gelesen) R.string.schutz_nicht_lesbar else R.string.schutz_laedt
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
        return
    }
    val s = Standzeile.aus(lage, r.id)
    VigilKarte {
        Wertzeile(stringResource(R.string.rl_stand), standText(s))
        // B-4: gescheiterte und nicht unterstützte Schritte getrennt, nie als „angewendet“.
        z.ergebnis?.let { Ergebnisband(it) }
        if (z.abgebrochen) Text(stringResource(R.string.schutz_abgebrochen), style = MaterialTheme.typography.bodyLarge)
    }
    val knopf = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("rl_schalter")
    if (s.sollAn) {
        // F1: die Frist wählt, wie lange die Lockerung gilt; „dauerhaft“ (Standard) ist der bisherige Weg.
        var frist by remember(r.id) { mutableStateOf<Frist?>(null) }
        if (befristet != null) Fristauswahl(frist, !z.laeuft) { frist = it }
        // Abschwächen: nie gefüllt (Plan §3.3), der Pfad verlangt die PIN.
        OutlinedButton(
            onClick = { frist?.let { befristet?.invoke(r.id, it) } ?: einzeln(r.id, false) },
            enabled = !z.laeuft,
            modifier = knopf,
        ) {
            Text(stringResource(R.string.rl_ausschalten))
        }
    } else {
        Button(onClick = { einzeln(r.id, true) }, enabled = !z.laeuft, modifier = knopf) {
            Text(stringResource(R.string.rl_einschalten))
        }
    }
}

/** Auswahl der Frist vor einer Lockerung ([Fristwahl.AUSWAHL]); `null` = dauerhaft. */
@Composable
private fun Fristauswahl(gewaehlt: Frist?, aktiv: Boolean, waehlen: (Frist?) -> Unit) {
    Text(stringResource(R.string.frist_titel), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.frist_hinweis), style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
        Fristwahl.AUSWAHL.forEach { f ->
            FilterChip(
                selected = gewaehlt == f,
                onClick = { waehlen(f) },
                enabled = aktiv,
                label = { Text(stringResource(Fristwahl.text(f))) },
                modifier = Modifier.testTag("frist_wahl_${f?.name ?: "DAUERHAFT"}"),
            )
        }
    }
}

@Composable
private fun pruefregelText(r: Richtlinie): String = if (r.pruefregeln.isEmpty()) {
    stringResource(R.string.rl_keine_pruefregel)
} else {
    stringResource(R.string.rl_pruefregeln, r.pruefregeln.sortedBy { it.ordinal }.joinToString(", ") { it.name })
}

private fun bereich(z: Zuordnung): Int = when (z) {
    Zuordnung.ALLTAG -> R.string.katalog_kern_alltag
    Zuordnung.FESTUNG -> R.string.katalog_kern_festung
    Zuordnung.EINZELSCHALTER -> R.string.katalog_kern_einzeln
    Zuordnung.UNTERWEGS -> R.string.katalog_zusatz
    Zuordnung.EXPERTE -> R.string.katalog_experte_band
}

private fun wirkung(w: Wirkungsart): Int = when (w) {
    Wirkungsart.RESTRIKTION -> R.string.wirkung_restriktion
    Wirkungsart.KEYGUARD_BIT -> R.string.wirkung_keyguard
    Wirkungsart.DPM_METHODE -> R.string.wirkung_dpm
    Wirkungsart.APP_LOGIK -> R.string.wirkung_app
}

private fun risiko(r: Risiko): Int = when (r) {
    Risiko.EMPFOHLEN -> R.string.risiko_empfohlen
    Risiko.KOMFORTVERLUST -> R.string.risiko_komfort
    Risiko.AUSSPERRGEFAHR -> R.string.risiko_aussperr
}
