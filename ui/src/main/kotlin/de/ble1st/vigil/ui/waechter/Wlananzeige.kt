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
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlanband
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.kern.waechter.Wlanohnemeldung
import de.ble1st.vigil.kern.waechter.Wlansitzung
import de.ble1st.vigil.kern.waechter.Wlanstand
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.kern.waechter.Wlanvertrauen
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.einstellungen.einstellungenOeffnen
import de.ble1st.vigil.ui.gemeinsam.Wlantexte

/**
 * **F-WLAN-Wächter (1.1.0): Zustand und Detail des Wächters** aus seiner Grundlinie (Sitzungen `Wlansitzung`, vertraute
 * Netze `Wlanvertrauen`, Lage `Wlanstand`; beendete Sitzungen bleiben 30 Tage). Kein Netzname – nie gespeichert und
 * ohne Standortrecht nie lesbar.
 */
object Wlananzeige {
    /**
     * Gemeldete Verbindung (Warnung/Gefahr) in den gespeicherten 30 Tagen ⇒ **WARNUNG** (nie GEFAHR: es kann das eigene
     * offene Gastnetz gewesen sein); gerade mit einem offenen/WEP/OWE-Netz verbunden ⇒ HINWEIS; sonst in Ordnung.
     */
    fun zustand(g: Grundlinie?): Waechterzustand {
        if (g == null) return Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_keine_grundlinie)
        val gemeldet = WlanWaechter.gemeldet(g).size
        val jetzt = Wlanstand.aus(g)?.sicherheit?.meldbar == true
        return when {
            gemeldet > 0 -> Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_wl_gemeldet, gemeldet)
            jetzt -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_wl_verbunden)
            else -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_wl_keine)
        }
    }
}

/**
 * Detail: aktuelle Verbindung (Sicherheit, Band, Standard, Prüfung, Netzname nur als Hinweis), die beiden Richtlinien,
 * gespeicherte Netze (ehrlich: nicht lesbar), vertraute Netze, letzte unsichere Verbindungen (mit „Vertrauen (mit
 * PIN)“, nur mit Netzschlüssel), „Was tun“ mit dem Knopf zu den WLAN-Einstellungen und die Grenzen.
 */
@Composable
fun WlanDetail(z: WaechterZustand, bestaetigen: (Waechter, String) -> Unit) {
    val g = z.lage?.grundlinien?.von(Waechter.WLAN_SICHERHEIT)
    val st = Wlanstand.aus(g)
    ListenAbschnitt(titel = stringResource(R.string.w_wl_jetzt_titel), modifier = Modifier.testTag("wl_jetzt")) {
        Verbindung(st)
    }
    ListenAbschnitt(titel = stringResource(R.string.w_wl_richtlinien_titel), modifier = Modifier.testTag("wl_regeln")) {
        Text(stringResource(R.string.w_wl_mindest, an(st?.mindest)), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.w_wl_konfig, an(st?.konfigsperre)), style = MaterialTheme.typography.bodyMedium)
    }
    ListenAbschnitt(titel = stringResource(R.string.w_wl_gespeichert_titel), modifier = Modifier.testTag("wl_gesp")) {
        Text(stringResource(R.string.w_wl_gespeichert), style = MaterialTheme.typography.bodyMedium)
    }
    val vertraut = Wlanvertrauen.alle(g)
    ListenAbschnitt(titel = stringResource(R.string.w_wl_vertraut_titel), modifier = Modifier.testTag("wl_vertraut")) {
        if (vertraut.isEmpty()) {
            Text(stringResource(R.string.w_wl_vertraut_keins), style = MaterialTheme.typography.bodyMedium)
        }
        vertraut.toSortedMap().forEach { (k, v) ->
            val name = stringResource(Wlantexte.sicherheit(v.sicherheit))
            val eintrag = stringResource(R.string.w_wl_vertraut_eintrag, k.substringBeforeLast('-'), name)
            Text(eintrag, style = VigilTypo.code)
        }
        if (vertraut.isNotEmpty()) {
            Text(stringResource(R.string.w_wl_vertraut_hinweis), style = MaterialTheme.typography.bodySmall)
        }
    }
    ListenAbschnitt(
        titel = stringResource(R.string.w_wl_liste_titel, zeit(g?.gesetztWandMs)),
        modifier = Modifier.testTag("wl_liste"),
    ) {
        val liste = WlanWaechter.gezaehlt(g)
        if (liste.isEmpty()) {
            Text(stringResource(R.string.w_wl_liste_keine), style = MaterialTheme.typography.bodyMedium)
        }
        liste.forEachIndexed { i, s ->
            if (i > 0) Trennlinie()
            val vertrauen = s.vertrauensschluessel?.takeIf { it !in vertraut && s.stufe != null }
                ?.let { k -> { bestaetigen(Waechter.WLAN_SICHERHEIT, k) } }
            Sitzungszeile(s, vertrauen, z.laeuft)
        }
    }
    WasTun()
    ListenAbschnitt(titel = stringResource(R.string.w_bu_grenzen_titel), modifier = Modifier.testTag("wl_grenzen")) {
        Text(stringResource(R.string.w_wl_grenzen), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Die aktuelle Verbindung: Sicherheit, Band und Standard, seit wann, Prüfung, Netzname (nur ob lesbar). */
@Composable
private fun Verbindung(st: Wlanstand?) {
    val s = st?.sicherheit
    if (s == null) {
        Text(stringResource(R.string.w_wl_jetzt_keine), style = MaterialTheme.typography.bodyMedium)
        return
    }
    Text(
        stringResource(R.string.w_wl_sicherheit, stringResource(Wlantexte.sicherheit(s))),
        style = MaterialTheme.typography.titleSmall,
    )
    funk(st.band, st.standard)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    Text(stringResource(R.string.w_wl_seit, zeit(st.seitWandMs)), style = MaterialTheme.typography.bodySmall)
    Text(
        stringResource(R.string.w_wl_pruefung, ja(st.validiert), ja(st.anmeldeseite)),
        style = MaterialTheme.typography.bodySmall,
    )
    Text(
        stringResource(if (st.namenLesbar) R.string.w_wl_name_pruefwert else R.string.w_wl_name_nicht),
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Je Sitzung: Kopf (Zeit · Sicherheit · Dauer bzw. „verbunden“), Band/Standard, Umstände, ggf. Vertrauen. */
@Composable
private fun Sitzungszeile(s: Wlansitzung, vertrauen: (() -> Unit)?, laeuft: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
        val art = stringResource(Wlantexte.sicherheit(s.sicherheit))
        val kopf = stringResource(R.string.w_bu_zeile, zeit(s.beginnWandMs), art, SensorWaechter.dauer(s.sekunden))
        val zeile = if (s.offen) stringResource(R.string.w_wl_laeuft, kopf) else kopf
        Text(zeile, style = MaterialTheme.typography.titleSmall)
        funk(s.band, s.standard)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        s.schluessel?.let { Text(stringResource(R.string.w_wl_netz, it), style = VigilTypo.code) }
        Text(umstaende(s), style = MaterialTheme.typography.bodyMedium)
        if (vertrauen != null) {
            OutlinedButton(
                onClick = vertrauen,
                enabled = !laeuft,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                    .testTag("wl_vertrauen_${s.id}"),
            ) { Text(stringResource(R.string.w_wl_vertrauen)) }
        }
    }
}

@Composable
private fun WasTun() {
    ListenAbschnitt(titel = stringResource(R.string.w_bu_tun_titel), modifier = Modifier.testTag("wl_tun")) {
        Text(stringResource(R.string.mx_tun_wlan_unsicher), style = MaterialTheme.typography.bodyMedium)
        val kontext = LocalContext.current
        OutlinedButton(
            onClick = {
                if (!einstellungenOeffnen(kontext, Settings.ACTION_WIFI_SETTINGS)) {
                    einstellungenOeffnen(kontext, Settings.ACTION_SETTINGS)
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("wl_einstellungen"),
        ) { Text(stringResource(R.string.w_wl_einstellungen)) }
    }
}

/** „5 GHz · Wi-Fi 6 (802.11ax)“; `null` = beides unbekannt. */
@Composable
private fun funk(band: Wlanband?, standard: Wlanstandard?): String? {
    val teile = listOfNotNull(
        band?.let { stringResource(Wlantexte.band(it)) },
        standard?.let { stringResource(Wlantexte.standard(it)) },
    )
    return teile.joinToString(" · ").ifEmpty { null }
}

/** „bei gesperrtem Gerät · mit Anmeldeseite · Zwilling eines Netzes mit WPA3-Personal · als Gefahr gemeldet“. */
@Composable
private fun umstaende(s: Wlansitzung): String {
    val frueher = s.frueher?.let { stringResource(Wlantexte.sicherheit(it)) }
    val teile = listOfNotNull(
        stringResource(
            when (s.gesperrt) {
                true -> R.string.w_bu_gesperrt
                false -> R.string.w_bu_entsperrt
                null -> R.string.w_wl_lage_unbekannt
            },
        ),
        stringResource(R.string.w_wl_anmeldeseite).takeIf { s.anmeldeseite == true },
        stringResource(R.string.w_wl_mindest_kurz).takeIf { s.mindest == true },
        when (s.befund) {
            Wlanbefund.ZWILLING -> stringResource(R.string.w_wl_zwilling_kurz, frueher.orEmpty())
            Wlanbefund.HERABSTUFUNG -> stringResource(R.string.w_wl_herab_kurz, frueher.orEmpty())
            null -> null
        },
        stringResource(ergebnis(s)),
    )
    return teile.joinToString(" · ")
}

private fun ergebnis(s: Wlansitzung): Int = when (s.stufe) {
    Meldestufe.GEFAHR -> R.string.w_bu_gemeldet_gefahr
    Meldestufe.WARNUNG -> R.string.w_bu_gemeldet_warnung
    Meldestufe.HINWEIS -> R.string.w_bu_hinweis
    null -> when (s.grund) {
        Wlanohnemeldung.SCHON_GEMELDET -> R.string.w_wl_schon
        Wlanohnemeldung.GRUNDLINIE -> R.string.w_bu_grundlinie
        Wlanohnemeldung.VERTRAUT -> R.string.w_bu_ist_vertraut
        null -> R.string.w_bu_nicht
    }
}

@Composable
private fun ja(b: Boolean?): String = stringResource(
    when (b) {
        true -> R.string.w_bu_ja
        false -> R.string.w_bu_nein
        null -> R.string.w_bu_unbekannt
    },
)

@Composable
private fun an(b: Boolean?): String = stringResource(
    when (b) {
        true -> R.string.w_bu_an
        false -> R.string.w_bu_aus
        null -> R.string.w_bu_nicht_lesbar
    },
)
