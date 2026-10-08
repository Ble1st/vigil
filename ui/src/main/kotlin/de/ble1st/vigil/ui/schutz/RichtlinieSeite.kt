package de.ble1st.vigil.ui.schutz

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinie
import de.ble1st.vigil.kern.modell.Risiko
import de.ble1st.vigil.kern.modell.Wirkungsart
import de.ble1st.vigil.kern.modell.Zuordnung
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisDialoge

/** Richtlinien-Detail mit ViewModel. */
@Composable
fun RichtlinieSeite(vm: SchutzViewModel, id: String, zurueck: () -> Unit, onWerte: (() -> Unit)?) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    RichtlinieInhalt(z, id, zurueck, onWerte) { kid, an -> vm.einzeln(kid, an) }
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
            t?.let { Text(it.api, style = VigilTypo.code) }
            Wertzeile(stringResource(R.string.rl_risiko), stringResource(risiko(r.risiko)))
            Text(pruefregelText(r), style = MaterialTheme.typography.bodyMedium)
        }
        if (r.id in Richtlinientexte.MIT_WERT) {
            Text(stringResource(R.string.rl_wert_hinweis), style = MaterialTheme.typography.bodyMedium)
            if (onWerte != null) {
                ListenAbschnitt { NavigationsZeile(stringResource(R.string.rl_wert_oeffnen), onClick = onWerte) }
            }
        }
        Stand(z, r, einzeln)
    }
}

@Composable
private fun Stand(z: SchutzZustand, r: Richtlinie, einzeln: (KatalogId, Boolean) -> Unit) {
    val lage = z.lage
    if (lage == null) {
        val text = if (z.gelesen) R.string.schutz_nicht_lesbar else R.string.schutz_laedt
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
        return
    }
    val s = Standzeile.aus(lage, r.id)
    VigilKarte {
        Wertzeile(stringResource(R.string.rl_stand), standText(s))
        z.ergebnis?.let { e ->
            Text(
                stringResource(R.string.schutz_ergebnis, e.schritte.size, e.abweichungen.size),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (z.abgebrochen) Text(stringResource(R.string.schutz_abgebrochen), style = MaterialTheme.typography.bodyLarge)
    }
    val knopf = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("rl_schalter")
    if (s.sollAn) {
        // Abschwächen: nie gefüllt (Plan §3.3), der Pfad verlangt die PIN.
        OutlinedButton(onClick = { einzeln(r.id, false) }, enabled = !z.laeuft, modifier = knopf) {
            Text(stringResource(R.string.rl_ausschalten))
        }
    } else {
        Button(onClick = { einzeln(r.id, true) }, enabled = !z.laeuft, modifier = knopf) {
            Text(stringResource(R.string.rl_einschalten))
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
