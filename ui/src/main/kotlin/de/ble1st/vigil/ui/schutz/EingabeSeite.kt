package de.ble1st.vigil.ui.schutz

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.einstellungen.Eingabeart
import de.ble1st.vigil.ui.einstellungen.Eingabeeintrag
import de.ble1st.vigil.ui.einstellungen.Eingabelage
import de.ble1st.vigil.ui.einstellungen.EinstellungenViewModel
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.Urteiltexte

/** Eingabe-Seite mit dem ViewModel der Einstellungen (dieselbe Wertänderung mit frischer PIN und Auftrag). */
@Composable
fun EingabeSeite(vm: EinstellungenViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.ladenMitEingabe()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    EingabeInhalt(z.eingabe, z.lage?.werte?.eingabeFreigabe, z.laeuft, zurueck, vm::eingabeSchalten)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * Eingabe-Freigabe (Plan §3.4 `Eingabe`, §4.1 `accessibility_ime_allowlist`): installierte Tastaturen und
 * Bedienungshilfen; System-Einträge „immer erlaubt“ ohne Schalter, Dritt-Einträge schaltbar (frische PIN; bei aktiver
 * ID ein Auftrag über den Pfad). Was L4 verweigern würde, steht sichtbar mit Text und „was tun“.
 */
@Composable
fun EingabeInhalt(
    lage: Eingabelage?,
    freigabe: Set<String>?,
    laeuft: Boolean,
    zurueck: (() -> Unit)?,
    schalten: (Eingabeeintrag, Boolean) -> Unit,
) {
    VigilSeite(titel = stringResource(R.string.seite_eingabe), zurueck = zurueck) {
        if (lage == null || freigabe == null) {
            Text(stringResource(R.string.eingabe_nicht_lesbar), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        Text(
            stringResource(if (lage.idAktiv) R.string.eingabe_aktiv else R.string.eingabe_inaktiv),
            style = MaterialTheme.typography.bodyMedium,
        )
        Eingabelogik.l4(lage, freigabe).forEach { code ->
            val t = Urteiltexte.zu(code)
            StatusBanner(
                stufe = if (lage.idAktiv) StatusStufe.WARNUNG else StatusStufe.HINWEIS,
                titel = stringResource(R.string.eingabe_l4, stringResource(t.titel)),
                text = stringResource(t.tun),
                modifier = Modifier.testTag("l4_${code.name}"),
            )
        }
        Abschnitt(
            R.string.eingabe_tastaturen,
            lage.eintraege.filter { it.art == Eingabeart.TASTATUR },
            freigabe,
            laeuft,
            schalten,
        )
        Abschnitt(
            R.string.eingabe_bedienungshilfen,
            lage.eintraege.filter { it.art == Eingabeart.BEDIENUNGSHILFE },
            freigabe,
            laeuft,
            schalten,
        )
    }
}

@Composable
private fun Abschnitt(
    titel: Int,
    eintraege: List<Eingabeeintrag>,
    freigabe: Set<String>,
    laeuft: Boolean,
    schalten: (Eingabeeintrag, Boolean) -> Unit,
) {
    ListenAbschnitt(titel = stringResource(titel)) {
        if (eintraege.isEmpty()) {
            Text(stringResource(R.string.eingabe_keine), style = MaterialTheme.typography.bodyMedium)
        }
        eintraege.sortedWith(compareBy({ !it.system }, { it.name })).forEachIndexed { i, e ->
            if (i > 0) Trennlinie()
            if (e.system) {
                SchalterZeile(
                    titel = e.name,
                    an = true,
                    onAenderung = {},
                    beschreibung = e.paket,
                    badge = { StatusBadge(StatusStufe.OK, text = stringResource(R.string.eingabe_immer)) },
                    aktiv = false,
                    modifier = Modifier.testTag("eingabe_system_${e.paket}"),
                )
            } else {
                SchalterZeile(
                    titel = e.name,
                    an = e.paket in freigabe,
                    onAenderung = { an -> schalten(e, an) },
                    beschreibung = e.paket,
                    aktiv = !laeuft,
                    modifier = Modifier.testTag("eingabe_dritt_${e.paket}"),
                )
            }
        }
    }
}
