package de.ble1st.vigil.ui.waechter

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.kern.waechter.EingriffWaechter
import de.ble1st.vigil.kern.waechter.Eingriffsbefund
import de.ble1st.vigil.kern.waechter.Eingriffsbilanz
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Werkzeugliste
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Eingriffstexte

/**
 * **F-Eingriffswerkzeuge (1.1.0): Zustand und Detail des Wächters „Eingriffswerkzeuge“** aus seiner Grundlinie
 * (`Grundlinie.namen` = `Eingriffsmerkmal` je App, `@system` für den Systembau).
 */
object Eingriffsanzeige {
    /**
     * Offener Befund an einer App ⇒ **GEFAHR** (Zahl der Apps) – auch aus der ersten Grundlinie (TOFU meldet nicht,
     * zeigt aber); nur der Systembau ⇒ WARNUNG; Rückstand oder nicht prüfbare Apps ⇒ HINWEIS; sonst in Ordnung.
     */
    fun zustand(g: Grundlinie?): Waechterzustand {
        if (g == null) return Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_keine_grundlinie)
        val b = Eingriffsbilanz.aus(g)
        return when {
            b.offeneApps > 0 -> Waechterzustand.gezaehlt(StatusStufe.GEFAHR, R.plurals.w_zustand_ew_offen, b.offeneApps)
            b.offenesSystem -> Waechterzustand(StatusStufe.WARNUNG, R.string.w_zustand_ew_system)
            b.ausstehend > 0 -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_ew_laeuft, b.ausstehend)
            b.unlesbar > 0 ->
                Waechterzustand.gezaehlt(StatusStufe.HINWEIS, R.plurals.w_zustand_ew_ungeprueft, b.unlesbar)
            else -> Waechterzustand.gezaehlt(StatusStufe.OK, R.plurals.w_zustand_ew_keine, b.apps)
        }
    }
}

/** Grundlinien-Schlüssel zur Anzeige: Paketname bzw. „Systembau“. */
@Composable
private fun eingriffsziel(schluessel: String): String =
    if (schluessel == EingriffWaechter.SYSTEM) stringResource(R.string.w_ew_systembau) else schluessel

/** Stichworte der Befunde, übersetzt („Xposed-Modul · Frida-Gadget“). */
@Composable
private fun stichworte(befunde: Set<Eingriffsbefund>): String =
    befunde.sorted().map { stringResource(Eingriffstexte.titel(it)) }.joinToString(" · ")

/**
 * Detail: offene Befunde je App mit „Als Werkzeug vertrauen (mit PIN)“, vertraute Werkzeuge, Prüfstand, „Was tun“
 * und die Grenzen – ehrlich auch in der Oberfläche.
 */
@Composable
fun EingriffDetail(z: WaechterZustand, bestaetigen: (Waechter, String) -> Unit) {
    val g = z.lage?.grundlinien?.von(Waechter.EINGRIFFSWERKZEUGE)
    val b = g?.let(Eingriffsbilanz::aus)
    ListenAbschnitt(titel = stringResource(R.string.w_ew_offen_titel), modifier = Modifier.testTag("ew_offen")) {
        val offen = b?.offen.orEmpty()
        if (offen.isEmpty()) {
            Text(stringResource(R.string.w_ew_offen_keine), style = MaterialTheme.typography.bodyMedium)
        }
        offen.entries.forEachIndexed { i, (schluessel, befunde) ->
            if (i > 0) Trennlinie()
            Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
                Text(eingriffsziel(schluessel), style = VigilTypo.code)
                Text(stichworte(befunde), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = { bestaetigen(Waechter.EINGRIFFSWERKZEUGE, schluessel) },
                    enabled = !z.laeuft,
                    modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                        .testTag("vertrauen_$schluessel"),
                ) { Text(stringResource(R.string.w_ew_vertrauen)) }
            }
        }
        if (offen.isNotEmpty()) {
            Text(stringResource(R.string.w_ew_vertrauen_hinweis), style = MaterialTheme.typography.bodySmall)
        }
    }
    val vertraut = b?.vertraut.orEmpty()
    if (vertraut.isNotEmpty()) {
        val tag = Modifier.testTag("ew_vertraut")
        ListenAbschnitt(titel = stringResource(R.string.w_ew_vertraut_titel), modifier = tag) {
            vertraut.entries.forEachIndexed { i, (schluessel, befunde) ->
                if (i > 0) Trennlinie()
                Text(
                    stringResource(R.string.w_ew_vertraut_eintrag, eingriffsziel(schluessel), stichworte(befunde)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    val titel = stringResource(R.string.w_ew_pruefung_titel, zeit(g?.gesetztWandMs))
    ListenAbschnitt(titel = titel, modifier = Modifier.testTag("ew_pruefung")) {
        if (b != null) {
            Text(
                stringResource(R.string.w_ew_pruefung, b.apps, b.ausstehend, b.unlesbar),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val n = Werkzeugliste.ALLE.size
        Text(pluralStringResource(R.plurals.w_ew_liste, n, n), style = MaterialTheme.typography.bodySmall)
    }
    ListenAbschnitt(titel = stringResource(R.string.w_ew_tun_titel), modifier = Modifier.testTag("ew_tun")) {
        Text(stringResource(R.string.mx_tun_eingriffswerkzeug), style = MaterialTheme.typography.bodyMedium)
    }
    ListenAbschnitt(titel = stringResource(R.string.w_ew_grenzen_titel), modifier = Modifier.testTag("ew_grenzen")) {
        Text(stringResource(R.string.w_ew_grenzen), style = MaterialTheme.typography.bodyMedium)
    }
}
