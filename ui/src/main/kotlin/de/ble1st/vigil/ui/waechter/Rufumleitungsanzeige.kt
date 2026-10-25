package de.ble1st.vigil.ui.waechter

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Rufmerkmal
import de.ble1st.vigil.kern.waechter.RufumleitungWaechter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R

/**
 * **F-Rufumleitung (1.1.0): Zustand und Detail des Rufumleitungs-Wächters** aus seiner Grundlinie
 * (`Grundlinie.namen` = [Rufmerkmal] je SIM-Abo) und dem Merkmal der Gesundheit („ruht“ = keine aktive SIM).
 */
object Rufumleitungsanzeige {
    /** Die Abos der Grundlinie (Subscription-ID → Merkmal), nach Slot. */
    fun abos(g: Grundlinie): List<Pair<String, Rufmerkmal>> =
        g.namen.mapNotNull { (k, t) -> Rufmerkmal.lesen(t)?.let { k to it } }.sortedWith(
            compareBy<Pair<String, Rufmerkmal>> { it.second.slot }.thenBy { it.first.toIntOrNull() ?: Int.MAX_VALUE },
        )

    /**
     * Umleitung an ⇒ **WARNUNG** (Zahl der SIM; nie GEFAHR: eine bekannte, eigene Umleitung ist kein Angriff),
     * keine aktive SIM ⇒ HINWEIS „ruht“, alle bekannt aus ⇒ in Ordnung, sonst „noch unbekannt“. **B-3 (1.1.1):** nur
     * aktive Abos zählen – ein entnommenes oder ersetztes Abo bleibt gemerkt, hält den Zustand aber nicht mehr.
     */
    fun zustand(g: Grundlinie?, gemeldet: String?): Waechterzustand {
        val a = g?.let(::abos).orEmpty().filter { it.second.aktiv }
        val an = a.count { it.second.an }
        return when {
            an > 0 -> Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_rf_an, an)
            gemeldet == RufumleitungWaechter.RUHT -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_rf_ruht)
            g == null -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_keine_grundlinie)
            a.any { it.second.umleitung == false } -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_rf_aus)
            else -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_rf_unbekannt)
        }
    }
}

/**
 * Detail: je SIM-Abo Slot und Zustand (an/aus/unbekannt, neue SIM seit …), „Prüfen und löschen“ (Kurzwahlen) und
 * die Grenzen des Indikators – ehrlich auch in der Oberfläche.
 */
@Composable
fun RufumleitungDetail(z: WaechterZustand) {
    val g = z.lage?.grundlinien?.von(Waechter.RUFUMLEITUNG)
    val abos = g?.let(Rufumleitungsanzeige::abos).orEmpty()
    val titel = stringResource(R.string.w_rf_titel, zeit(g?.gesetztWandMs))
    ListenAbschnitt(titel = titel, modifier = Modifier.testTag("rf_abos")) {
        if (abos.isEmpty()) Text(stringResource(R.string.w_rf_keine), style = MaterialTheme.typography.bodyMedium)
        abos.forEachIndexed { i, (schluessel, m) ->
            if (i > 0) Trennlinie()
            Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
                val sim = stringResource(R.string.w_rf_sim, m.slot + 1, schluessel)
                Text(sim, style = MaterialTheme.typography.titleSmall)
                val wort = when (m.umleitung) {
                    true -> R.string.w_rf_an
                    false -> R.string.w_rf_aus
                    null -> R.string.w_rf_unbekannt
                }
                Text(stringResource(wort), style = MaterialTheme.typography.bodyMedium)
                // B-3 (1.1.1): ein nicht mehr aktives Abo bleibt sichtbar, zählt aber nicht zum Zustand.
                if (!m.aktiv) {
                    Text(stringResource(R.string.w_rf_inaktiv), style = MaterialTheme.typography.bodySmall)
                }
                m.neuSeitWandMs?.let {
                    Text(stringResource(R.string.w_rf_neu_seit, zeit(it)), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    ListenAbschnitt(titel = stringResource(R.string.w_rf_tun_titel), modifier = Modifier.testTag("rf_tun")) {
        Text(stringResource(R.string.mx_tun_rufumleitung_an), style = MaterialTheme.typography.bodyMedium)
    }
    ListenAbschnitt(titel = stringResource(R.string.w_rf_grenzen_titel), modifier = Modifier.testTag("rf_grenzen")) {
        Text(stringResource(R.string.w_rf_grenzen), style = MaterialTheme.typography.bodyMedium)
    }
}
