package de.ble1st.vigil.laufzeit.anker

import android.app.KeyguardManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.kern.waechter.Wlaneinordnung
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.kern.waechter.Wlanverbindung
import java.util.concurrent.atomic.AtomicLong

/**
 * **F-WLAN-Wächter (1.1.0): die WLAN-Verbindungen.** Nur ein Rückruf, kein Abfragen, kein Scan, kein Takt:
 * `ConnectivityManager.registerNetworkCallback` mit einer Anfrage auf `TRANSPORT_WIFI` (alle Fähigkeiten gelöscht,
 * nur `NOT_VPN` – ein VPN trägt die Transporte seines Unterbaus). Ein **eigener** Rückruf neben dem Standardnetz-
 * Rückruf des [Anker] (#39/#40), weil der nur das **Standardnetz** sieht: mit VPN ist das das VPN (dessen
 * `TransportInfo` ist keine `WifiInfo`), ohne Internet-Prüfung (Captive Portal) bleibt Mobilfunk Standard – genau das
 * offene Netz mit Anmeldeseite sähe er nie (`ConnectivityManager.registerDefaultNetworkCallback`, Javadoc; Teilbericht
 * §2.7).
 *
 * Gelesen wird nur, was Android **ohne Standortrecht** herausgibt: `WifiInfo.getCurrentSecurityType()` (API 31),
 * `getFrequency()`, `getWifiStandard()` (die `TransportInfo` aus `onCapabilitiesChanged`, ohne
 * `FLAG_INCLUDE_LOCATION_INFO` – Netzname, BSSID und `networkId` sind dann geschwärzt: `<unknown ssid>`,
 * `02:00:00:00:00:00`, −1; `WifiInfo(WifiInfo, long)`/`makeCopy`, `shouldRedactLocationSensitiveFields`), dazu
 * `NET_CAPABILITY_VALIDATED`/`_CAPTIVE_PORTAL`. Den Netznamen liest die Wache trotzdem ([Wlaneinordnung.name]): kommt
 * er je geschwärzt, ist er `null`; nur mit Standortrecht (offene Nutzerentscheidung) wäre er lesbar – dann bleibt er
 * im Speicher, der Kern macht daraus einen Prüfwert.
 *
 * Lage beim Verbinden (`onAvailable`): `isDeviceLocked`, `isInteractive`. Verbindungen, die schon bei der Anmeldung
 * bestehen (Android meldet sie gleich nach dem Anmelden), gelten als „schon da“ ([ANMELDUNG_MS]). Getrennte merkt die
 * Wache mit Ende ([HOECHSTENS_GETRENNT]) – für das Flattern (≤ 10 s zählt einmal). Jede **wesentliche** Änderung
 * (verbunden, getrennt, Sicherheitsart, Band, Standard, Prüfung, Anmeldeseite – **nicht** Signalstärke oder
 * Datenrate, die `onCapabilitiesChanged` laufend meldet) reiht **2 s entprellt** ([ENTPRELLUNG_MS]) das Signal
 * [Signal.WLAN] ein.
 *
 * **Lebensdauer:** Teil der Dienste des Prozesses; angemeldet beim ersten Wächterlauf ([stand] → [sicherstellen]).
 * [abmelden] meldet den Rückruf ab und vergisst den Stand (höchstens ein Rückruf, kein Leck).
 */
class Wlanwache(
    context: Context,
    private val signal: (Systemereignis) -> Unit,
    private val planen: (ms: Long, aufgabe: () -> Unit) -> Unit = { ms, a ->
        Handler(Looper.getMainLooper()).postDelayed(a, ms)
    },
) {
    private val app: Context = context.applicationContext
    private var rueckruf: ConnectivityManager.NetworkCallback? = null
    private var angemeldetLaufMs = 0L
    private val generation = AtomicLong()

    /** Verbundene WLANs (Network-Handle → Verbindung) und die zuletzt getrennten. */
    private val verbunden = LinkedHashMap<Long, Wlanverbindung>()
    private val getrennt = ArrayDeque<Wlanverbindung>()

    val angemeldet: Boolean @Synchronized get() = rueckruf != null

    /** Anmelden, falls noch nicht geschehen (idempotent); auf dem Strang. `false` = nicht angemeldet. Wirft nicht. */
    @Synchronized
    fun sicherstellen(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        if (rueckruf != null || cm == null) return rueckruf != null
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = verbunden(network)

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = geaendert(network, caps)

            override fun onLost(network: Network) = weg(network)
        }
        val anfrage = NetworkRequest.Builder().clearCapabilities()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        return runCatching {
            angemeldetLaufMs = SystemClock.elapsedRealtime()
            // Rückrufe über den Hauptfaden-Handler (wie Display- und Sensorwache): der Strang hält diese Wache nie
            // während eines Binder-Aufrufs, der auf einen Rückruf wartet.
            cm.registerNetworkCallback(anfrage, cb, Handler(Looper.getMainLooper()))
            rueckruf = cb
            true
        }.getOrElse {
            Log.w(TAG, "WLAN-Rückruf anmelden: ${it.javaClass.simpleName}")
            false
        }
    }

    /** Rückruf abmelden und den Stand vergessen (Debug, Tests); ein neues [sicherstellen] beginnt neu. */
    @Synchronized
    fun abmelden() {
        rueckruf?.let { cb ->
            runCatching { app.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) }
        }
        rueckruf = null
        verbunden.clear()
        getrennt.clear()
        generation.incrementAndGet()
    }

    /**
     * Der Stand für den Leser (auf dem Strang; meldet bei Bedarf erst an): die Verbindungen jetzt (`null` = nicht
     * angemeldet ⇒ Ausfall) und die zuletzt getrennten.
     */
    @Synchronized
    fun stand(): Pair<List<Wlanverbindung>?, List<Wlanverbindung>> {
        sicherstellen()
        return (if (angemeldet) verbunden.values.toList() else null) to getrennt.toList()
    }

    /** Debug/Log: angemeldet, Verbindungen (ohne Netzname), Zahl der getrennten. */
    @Synchronized
    override fun toString(): String =
        "Wlanwache(angemeldet=$angemeldet, verbunden=${verbunden.values}, getrennt=${getrennt.size})"

    /**
     * Nur Debug-Build (`wlan_lesen`): der Netzname der Verbindungen **live**, solange Android ihn herausgibt – ohne
     * Standortrecht immer „nicht lesbar“. Nie gespeichert, nie im Protokoll.
     */
    @Synchronized
    fun namenLive(): List<String?> = verbunden.values.map { Wlaneinordnung.name(it.ssid) }

    /** Rückruf (Hauptfaden): verbunden – Lage beim Verbinden; schon bei der Anmeldung da ⇒ „schon da“. */
    @Synchronized
    private fun verbunden(network: Network) {
        val jetzt = SystemClock.elapsedRealtime()
        val schonDa = jetzt - angemeldetLaufMs < ANMELDUNG_MS
        val alt = verbunden[network.networkHandle]
        verbunden[network.networkHandle] = alt ?: Wlanverbindung(
            netz = network.networkHandle,
            sicherheit = Wlansicherheit.UNBEKANNT,
            seitLaufMs = jetzt,
            bekannt = !schonDa,
            gesperrt = gesperrt(),
            aus = bildschirmAus(),
        )
        Log.i(TAG, "WLAN verbunden: ${network.networkHandle}${if (schonDa) " (schon da)" else ""}")
        melden()
    }

    /**
     * Rückruf (Hauptfaden): Fähigkeiten – Sicherheitsart, Band, Standard, Prüfung, Anmeldeseite. Nur eine
     * **wesentliche** Änderung meldet (Signalstärke und Datenrate ändern sich laufend und zählen nie).
     */
    @Synchronized
    private fun geaendert(network: Network, caps: NetworkCapabilities) {
        val alt = verbunden[network.networkHandle] ?: return
        val info = caps.transportInfo as? WifiInfo
        val neu = alt.copy(
            sicherheit = info?.let { sicherheit(it.currentSecurityType) } ?: alt.sicherheit,
            frequenzMhz = info?.frequency?.takeIf { it > 0 } ?: alt.frequenzMhz,
            standard = info?.let { standard(it.wifiStandard) } ?: alt.standard,
            validiert = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            anmeldeseite = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
            ssid = info?.ssid?.takeIf { Wlaneinordnung.name(it) != null } ?: alt.ssid,
        )
        verbunden[network.networkHandle] = neu
        // Android sendet die Fähigkeiten bei jedem Sprung von Signalpegel, Bandbreite oder Kanal neu
        // (`ClientModeImpl`, Teilbericht §2.7): nur eine Änderung der Merkmale löst einen Lauf aus.
        if (merkmale(neu) == merkmale(alt)) return
        Log.i(TAG, "WLAN geändert: $neu")
        melden()
    }

    /** Rückruf (Hauptfaden): getrennt – mit Ende merken (höchstens [HOECHSTENS_GETRENNT]). */
    @Synchronized
    private fun weg(network: Network) {
        val v = verbunden.remove(network.networkHandle) ?: return
        getrennt.addLast(v.copy(endeLaufMs = SystemClock.elapsedRealtime()))
        while (getrennt.size > HOECHSTENS_GETRENNT) getrennt.removeFirst()
        Log.i(TAG, "WLAN getrennt: ${network.networkHandle}")
        melden()
    }

    /** Die Merkmale, deren Änderung zählt (das Band statt der genauen Frequenz – ein Kanalwechsel zählt nicht). */
    private fun merkmale(v: Wlanverbindung): List<Any?> =
        listOf(v.sicherheit, v.band, v.standard, v.validiert, v.anmeldeseite, v.ssid != null)

    private fun gesperrt(): Boolean? =
        runCatching { app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked }.getOrNull()

    private fun bildschirmAus(): Boolean? =
        runCatching { app.getSystemService(PowerManager::class.java)?.isInteractive }.getOrNull()?.not()

    /** Entprellt: das Signal nach 2 s Ruhe – Verbinden, Fähigkeiten und Prüfung ergeben einen Lauf. */
    private fun melden() {
        val g = generation.incrementAndGet()
        runCatching {
            planen(ENTPRELLUNG_MS) {
                val e = Systemereignis(Signal.WLAN, System.currentTimeMillis(), SystemClock.elapsedRealtime())
                if (generation.get() == g) signal(e)
            }
        }
    }

    companion object {
        /** Ruhezeit vor dem Signal (Fähigkeiten und Internet-Prüfung kommen kurz nach dem Verbinden). */
        const val ENTPRELLUNG_MS: Long = 2_000L

        /** So kurz nach der Anmeldung gemeldete Verbindungen bestanden schon (Android meldet sie sofort). */
        const val ANMELDUNG_MS: Long = 3_000L

        /** So viele getrennte Verbindungen merkt die Wache (für das Flattern). */
        const val HOECHSTENS_GETRENNT: Int = 16

        private const val TAG = "VigilWlan"

        /** `WifiInfo.SECURITY_TYPE_*` (API 31) → Etikett; unbekannte, künftige Werte ⇒ [Wlansicherheit.UNBEKANNT]. */
        fun sicherheit(typ: Int): Wlansicherheit = when (typ) {
            WifiInfo.SECURITY_TYPE_OPEN -> Wlansicherheit.OFFEN
            WifiInfo.SECURITY_TYPE_WEP -> Wlansicherheit.WEP
            WifiInfo.SECURITY_TYPE_OWE -> Wlansicherheit.OWE
            WifiInfo.SECURITY_TYPE_PSK -> Wlansicherheit.PSK
            WifiInfo.SECURITY_TYPE_WAPI_PSK -> Wlansicherheit.WAPI_PSK
            WifiInfo.SECURITY_TYPE_SAE -> Wlansicherheit.SAE
            WifiInfo.SECURITY_TYPE_EAP -> Wlansicherheit.EAP
            WifiInfo.SECURITY_TYPE_WAPI_CERT -> Wlansicherheit.WAPI_CERT
            WifiInfo.SECURITY_TYPE_PASSPOINT_R1_R2, WifiInfo.SECURITY_TYPE_PASSPOINT_R3, WifiInfo.SECURITY_TYPE_OSEN ->
                Wlansicherheit.PASSPOINT
            WifiInfo.SECURITY_TYPE_DPP -> Wlansicherheit.DPP
            WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE -> Wlansicherheit.EAP_WPA3
            WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT -> Wlansicherheit.EAP_192
            else -> Wlansicherheit.UNBEKANNT
        }

        /** `ScanResult.WIFI_STANDARD_*` → Etikett; unbekannt ⇒ `null`. */
        fun standard(s: Int): Wlanstandard? = when (s) {
            ScanResult.WIFI_STANDARD_LEGACY -> Wlanstandard.ALT
            ScanResult.WIFI_STANDARD_11N -> Wlanstandard.N
            ScanResult.WIFI_STANDARD_11AC -> Wlanstandard.AC
            ScanResult.WIFI_STANDARD_11AX -> Wlanstandard.AX
            ScanResult.WIFI_STANDARD_11AD -> Wlanstandard.AD
            ScanResult.WIFI_STANDARD_11BE -> Wlanstandard.BE
            else -> null
        }
    }
}
