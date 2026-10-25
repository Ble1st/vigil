package de.ble1st.vigil.debug

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlanlage
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.kern.waechter.Wlanverbindung
import de.ble1st.vigil.waechter.WlanLeser

/**
 * **Nur Debug-Build – F-WLAN-Wächter (1.1.0)**: die **echten** Auslöser am Emulator sind das offene „AndroidWifi“
 * (`adb shell svc wifi disable; adb shell svc wifi enable` ⇒ Neuverbindung) und die Richtlinie „Nur gesicherte
 * WLANs“; für Lagen, die dort nicht entstehen (WEP, OWE, Anmeldeseite, ein lesbarer Netzname – nur mit Standortrecht –
 * und damit Zwilling, Herabstufung und Vertrauen, eine umgangene Richtlinie), täuschen diese Befehle **eine**
 * Verbindung für **einen** Lauf vor. Über den [WaechterDebugReceiver], auf dem Strang:
 *
 * * `wlan_test [--es sicherheit offen|wep|owe|wpa2|wpa3|eap|unbekannt] [--es ssid <s>] [--es frueher <art>]
 *   [--ez gesperrt <b>] [--ez anmeldeseite <b>] [--ei frequenz <MHz>] [--ez mindest <b>] [--ez neu true]
 *   [--ez trennen true]` – der **echte** Wächter mit der echten Lage und zusätzlich der vorgetäuschten Verbindung
 *   (Standard: offen, gesperrt, 2,4 GHz, ohne Anmeldeseite, ohne Netzname). Ohne `neu` setzt der Aufruf dieselbe
 *   vorgetäuschte Verbindung fort (meldet nicht erneut); `neu` ist eine neue Verbindung (Drossel 24 h greift);
 *   `trennen` trennt sie (eine neue binnen 10 s setzt die Sitzung fort – Flattern). `ssid` gibt der Verbindung einen
 *   lesbaren Netznamen (so, als hätte Vigil ein Standortrecht – nur Speicher, gespeichert wird der Prüfwert);
 *   `frueher` verbindet dasselbe Netz vorher kurz mit dieser Sicherheit (Verlauf für Zwilling/Herabstufung); `mindest`
 *   täuscht „Nur gesicherte WLANs“ im Soll **und** wirksam vor. Ereignis, Benachrichtigung, Protokoll und Grundlinie
 *   sind echt; der nächste normale Lauf liest wieder den echten Stand (eine noch verbundene vorgetäuschte Verbindung
 *   endet dann);
 * * `wlan_lesen [--ez neu true]` – was Android **ohne Standortrecht** herausgibt: je Weg (Rückruf der Wache,
 *   synchrones `getNetworkCapabilities`, `WifiManager.getConnectionInfo`) Netzname, BSSID, `networkId`,
 *   Sicherheitsart, dazu die Zahl der gespeicherten Netze (`getConfiguredNetworks` – ohne Standortrecht 0); Wache,
 *   Lage, Grundlinie, Wochenzeile; mit `neu` vorher ab- und wieder anmelden (Lecktest: ein Rückruf);
 * * `wlan_vertrauen --es schluessel <k>` – vertrauen (**hier ohne PIN**; in `src/main` nur
 *   `Dienste.eintragBestaetigen` mit frischer PIN); `k` = Netzschlüssel aus der Meldung (Feld `netz`) oder
 *   `<Netzschlüssel>-<Art>`.
 */
internal class WlanDebugBefehle(private val context: Context, private val d: Dienste) {
    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "wlan_test" -> test(i)
            "wlan_lesen" -> lesen(i.getBooleanExtra("neu", false))
            "wlan_vertrauen" -> vertrauen(requireNotNull(i.getStringExtra("schluessel")) { "--es schluessel fehlt" })
        }
    }

    private fun waechter(): WlanWaechter =
        checkNotNull(d.waechter.lauf(Waechter.WLAN_SICHERHEIT) as? WlanWaechter) { "nicht verdrahtet" }

    private fun schalter(i: Intent, name: String): Boolean? =
        if (i.hasExtra(name)) i.getBooleanExtra(name, false) else null

    private fun sicherheit(t: String?): Wlansicherheit = when (t?.lowercase()) {
        null, "offen", "open" -> Wlansicherheit.OFFEN
        "wep" -> Wlansicherheit.WEP
        "owe" -> Wlansicherheit.OWE
        "wpa2", "psk" -> Wlansicherheit.PSK
        "wpa3", "sae" -> Wlansicherheit.SAE
        "eap" -> Wlansicherheit.EAP
        "unbekannt" -> Wlansicherheit.UNBEKANNT
        else -> error("--es sicherheit offen|wep|owe|wpa2|wpa3|eap|unbekannt")
    }

    private fun echt(): Wlanlage = WlanLeser(context, d.wlan::stand).lesen() ?: Wlanlage(emptyList())

    private fun test(i: Intent) {
        val jetzt = d.uhr.laufMs()
        val ssid = i.getStringExtra("ssid")?.let { "\"$it\"" }
        val mindest = schalter(i, "mindest")
        val ueber = mindest?.let { m -> { l: Wlanlage -> l.copy(mindestWirksam = m) } } ?: { l: Wlanlage -> l }
        i.getStringExtra("frueher")?.let { f ->
            // Verlauf: dasselbe Netz kurz mit der früheren Sicherheit verbunden (gesichert ⇒ keine Meldung), getrennt.
            val vorher = verbindung(i, sicherheit(f), ssid, naechsterHandle(), jetzt - VORHER_MS)
            val e = echt()
            waechter().pruefen(ueber(e.copy(verbindungen = e.verbindungen.orEmpty() + vorher)), mindest)
            val weg = vorher.copy(endeLaufMs = jetzt - SEIT_MS - 1)
            waechter().pruefen(ueber(e.copy(getrennt = e.getrennt + weg)), mindest)
        }
        val alt = probe
        val trennen = i.getBooleanExtra("trennen", false)
        val neu = i.getBooleanExtra("neu", false) || alt == null || i.hasExtra("frueher")
        val v = if (neu) {
            verbindung(i, sicherheit(i.getStringExtra("sicherheit")), ssid, naechsterHandle(), jetzt - SEIT_MS)
        } else {
            checkNotNull(alt)
        }
        val e = echt()
        val lage = if (trennen) {
            probe = null
            e.copy(getrennt = e.getrennt + v.copy(endeLaufMs = jetzt))
        } else {
            probe = v
            e.copy(verbindungen = e.verbindungen.orEmpty() + v)
        }
        val b = waechter().pruefen(ueber(lage), mindest)
        Log.i(
            TAG,
            "wlan_test ${v.sicherheit.name} netz=${v.netz} neu=$neu trennen=$trennen gesperrt=${v.gesperrt} " +
                "name=${if (ssid == null) "nicht lesbar" else "‹lesbar›"} frueher=${i.getStringExtra("frueher")} " +
                "mindest=$mindest: ${b.text} ereignisse=${b.ereignisse} ausfall=${b.ausfall ?: "-"}",
        )
    }

    /** Die vorgetäuschte Verbindung: Sicherheit, Lage beim Verbinden, Band, Anmeldeseite, ggf. Netzname. */
    private fun verbindung(i: Intent, s: Wlansicherheit, ssid: String?, netz: Long, seit: Long): Wlanverbindung {
        val gesperrt = schalter(i, "gesperrt") ?: true
        val anmeldeseite = schalter(i, "anmeldeseite") ?: false
        return Wlanverbindung(
            netz = netz,
            sicherheit = s,
            seitLaufMs = seit,
            bekannt = true,
            gesperrt = gesperrt,
            aus = gesperrt,
            frequenzMhz = i.getIntExtra("frequenz", FREQUENZ),
            standard = Wlanstandard.N,
            validiert = !anmeldeseite,
            anmeldeseite = anmeldeseite,
            ssid = ssid,
        )
    }

    private fun lesen(neu: Boolean) {
        if (neu) {
            d.wlan.abmelden()
            Log.i(TAG, "wlan_lesen: abgemeldet, neu angemeldet=${d.wlan.sicherstellen()}")
        }
        val lage = WlanLeser(context, d.wlan::stand).lesen()
        val g = d.daten.grundlinien.lesen().von(Waechter.WLAN_SICHERHEIT)
        Log.i(TAG, "wlan_lesen: ${d.wlan}; Netzname live (Rückruf): ${d.wlan.namenLive().map { it ?: "nicht lesbar" }}")
        Log.i(TAG, "wlan_lesen: synchron ${synchron()}; getConnectionInfo ${verbindungsinfo()}")
        Log.i(TAG, "wlan_lesen: gespeicherte Netze (getConfiguredNetworks, ohne Standortrecht): ${gespeichert()}")
        Log.i(
            TAG,
            "wlan_lesen: lage=${lage ?: "nicht lesbar"}; grundlinie=${g?.namen}; " +
                "woche=${WlanWaechter.wochenzeile(g, d.uhr.wandMs()) ?: "-"}",
        )
    }

    /** `ConnectivityManager.getNetworkCapabilities(activeNetwork)` – die `TransportInfo` ohne Standortrecht. */
    private fun synchron(): String = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val nc = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        if (nc?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            felder(nc.transportInfo as? WifiInfo)
        } else {
            "kein WLAN als Standardnetz"
        }
    }.getOrElse { "Fehler ${it.javaClass.simpleName}" }

    /** Das veraltete `WifiManager.getConnectionInfo()` – auch für einen Device Owner ohne Ausnahme geschwärzt. */
    @Suppress("DEPRECATION") // nur zum Beleg der Recherche am Emulator (Teilbericht §2.1)
    private fun verbindungsinfo(): String = runCatching {
        felder(context.applicationContext.getSystemService(WifiManager::class.java)?.connectionInfo)
    }.getOrElse { "Fehler ${it.javaClass.simpleName}" }

    /**
     * `WifiManager.getConfiguredNetworks()` – verlangt `ACCESS_FINE_LOCATION`, das Vigil nicht hat und nie bekommt;
     * Android liefert dann eine leere Liste (Teilbericht §2.2). Nur hier, nur zum Beleg.
     */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION") // nur zum Beleg der Recherche am Emulator
    private fun gespeichert(): String = runCatching {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java)
        "${wm?.configuredNetworks?.size} Einträge"
    }.getOrElse { "Fehler ${it.javaClass.simpleName}: ${it.message}" }

    /** Netzname, BSSID, networkId und Sicherheitsart einer `WifiInfo` – so, wie Android sie herausgibt. */
    private fun felder(w: WifiInfo?): String = if (w == null) {
        "keine WifiInfo"
    } else {
        "ssid=${w.ssid} bssid=${w.bssid} networkId=${w.networkId} sicherheit=${w.currentSecurityType} " +
            "frequenz=${w.frequency} standard=${w.wifiStandard}"
    }

    private fun vertrauen(schluessel: String) {
        val ok = d.waechter.bestaetigen(Waechter.WLAN_SICHERHEIT, schluessel, OHNE_PIN)
        Log.i(TAG, "wlan_vertrauen $schluessel ($OHNE_PIN): $ok")
    }

    companion object {
        private const val TAG = "VigilDebug"
        private const val OHNE_PIN = "Debug, ohne PIN"

        /** Die Verbindung besteht „seit 3 s“ (über der Entprellung der Wache). */
        private const val SEIT_MS = 3_000L

        /** Die frühere Verbindung (`frueher`) lag 60 s zurück. */
        private const val VORHER_MS = 60_000L
        private const val FREQUENZ = 2_437

        /** Vorgetäuschte Network-Handles weit über denen von Android (die echten Handles sind klein). */
        private const val DEBUG_HANDLE = 9_000_000_000L

        /** Die vorgetäuschte Verbindung zwischen zwei Aufrufen (nur dieser Prozess). */
        @Volatile
        private var probe: Wlanverbindung? = null
        private var zaehler = 0L

        @Synchronized
        private fun naechsterHandle(): Long = DEBUG_HANDLE + zaehler++

        val BEFEHLE: Set<String> = setOf("wlan_test", "wlan_lesen", "wlan_vertrauen")
    }
}
