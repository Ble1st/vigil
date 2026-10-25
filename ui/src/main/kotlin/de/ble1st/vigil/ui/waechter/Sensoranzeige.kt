package de.ble1st.vigil.ui.waechter

import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Sensor
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Sitzungseintrag
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.einstellungen.einstellungenOeffnen
import de.ble1st.vigil.ui.gemeinsam.Sensortexte

/**
 * **F-Kamera/Mikrofon bei Sperre (1.1.0): Zustand und Detail des Wächters** aus seiner Grundlinie (offene und
 * beendete Sitzungen bei Sperre, `Sitzungseintrag`; beendete bleiben 30 Tage).
 */
object Sensoranzeige {
    /**
     * Gemeldete Sitzung (Warnung/Gefahr) in den gespeicherten 30 Tagen ⇒ **WARNUNG** (nie GEFAHR: es kann eine
     * eigene, bewusste Aufnahme gewesen sein); nur Hinweise oder Anruf-Ausnahmen ⇒ HINWEIS; keine ⇒ in Ordnung.
     */
    fun zustand(g: Grundlinie?): Waechterzustand {
        if (g == null) return Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_keine_grundlinie)
        val alle = SensorWaechter.sitzungen(g)
        val gemeldet = alle.count { (it.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS }
        return when {
            gemeldet > 0 -> Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_ss_gemeldet, gemeldet)
            alle.isNotEmpty() ->
                Waechterzustand.gezaehlt(StatusStufe.HINWEIS, R.plurals.w_zustand_ss_hinweis, alle.size)
            else -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_ss_keine)
        }
    }
}

/**
 * Detail: die letzten Sitzungen bei Sperre (Zeit, Sensor, Dauer, Bildschirm, Anruf, stumm, Meldung, Quelle), „Was tun“
 * mit „Datenschutz öffnen“ (Datenschutz-Dashboard) und die Grenzen – ehrlich auch in der Oberfläche.
 */
@Composable
fun SensorDetail(z: WaechterZustand) {
    val g = z.lage?.grundlinien?.von(Waechter.SENSOR_BEI_SPERRE)
    val sitzungen = SensorWaechter.sitzungen(g)
    val titel = stringResource(R.string.w_ss_titel, zeit(g?.gesetztWandMs))
    ListenAbschnitt(titel = titel, modifier = Modifier.testTag("ss_sitzungen")) {
        if (sitzungen.isEmpty()) Text(stringResource(R.string.w_ss_keine), style = MaterialTheme.typography.bodyMedium)
        sitzungen.forEachIndexed { i, s ->
            if (i > 0) Trennlinie()
            Sitzungszeile(s)
        }
    }
    ListenAbschnitt(titel = stringResource(R.string.w_ss_tun_titel), modifier = Modifier.testTag("ss_tun")) {
        Text(stringResource(R.string.w_ss_tun), style = MaterialTheme.typography.bodyMedium)
        val kontext = LocalContext.current
        OutlinedButton(
            onClick = {
                // Datenschutz (Android 12+: dort das Datenschutz-Dashboard); fehlt die Seite, die Einstellungen.
                if (!einstellungenOeffnen(kontext, Settings.ACTION_PRIVACY_SETTINGS)) {
                    einstellungenOeffnen(kontext, Settings.ACTION_SETTINGS)
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("ss_datenschutz"),
        ) { Text(stringResource(R.string.w_ss_datenschutz)) }
    }
    ListenAbschnitt(titel = stringResource(R.string.w_ss_grenzen_titel), modifier = Modifier.testTag("ss_grenzen")) {
        Text(stringResource(R.string.w_ss_grenzen), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Sitzungszeile(s: Sitzungseintrag) {
    Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
        val kopf = stringResource(
            R.string.w_ss_zeile, zeit(s.beginnWandMs), stringResource(Sensortexte.sensor(s.sensor)),
            SensorWaechter.dauer(s.sekunden),
        )
        val zeile = if (s.offen) stringResource(R.string.w_ss_laeuft, kopf) else kopf
        Text(zeile, style = MaterialTheme.typography.titleSmall)
        Text(umstaende(s), style = MaterialTheme.typography.bodyMedium)
        if (s.quellen.isNotEmpty()) {
            val quellen = s.quellen.map { stringResource(Sensortexte.quelle(it)) }.joinToString(", ")
            Text(stringResource(R.string.w_ss_quelle, quellen), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** „Bildschirm aus · Anruf: nein · stumm: ja · als Warnung gemeldet“ (stumm nur beim Mikrofon). */
@Composable
private fun umstaende(s: Sitzungseintrag): String {
    val teile = listOfNotNull(
        stringResource(if (s.aus) R.string.w_ss_bildschirm_aus else R.string.w_ss_bildschirm_an),
        stringResource(R.string.w_ss_anruf, wert(s.anruf)),
        if (s.sensor == Sensor.MIKROFON) stringResource(R.string.w_ss_stumm, wert(s.stumm)) else null,
        stringResource(
            when (s.stufe) {
                Meldestufe.GEFAHR -> R.string.w_ss_gemeldet_gefahr
                Meldestufe.WARNUNG -> R.string.w_ss_gemeldet_warnung
                Meldestufe.HINWEIS -> R.string.w_ss_hinweis
                null -> if (s.ausnahme) R.string.w_ss_nicht_anruf else R.string.w_ss_nicht
            },
        ),
    )
    return teile.joinToString(" · ")
}

@Composable
private fun wert(b: Boolean?): String = stringResource(
    when (b) {
        true -> R.string.w_ss_ja
        false -> R.string.w_ss_nein
        null -> R.string.w_ss_unbekannt
    },
)
