package de.ble1st.vigil.laufzeit.anker

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import de.ble1st.vigil.kern.waechter.Wlanrueckrufe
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
 * er je geschwärzt, ist er `null`.
 *
 * **F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026 „optional“, Plan E-113):** ist „Netznamen prüfen“
 * eingeschaltet ([mitOrt]), meldet sich die Wache mit `FLAG_INCLUDE_LOCATION_INFO` an. Android hebt die Schwärzung von
 * Netzname und `networkId` dann je Rückruf auf, wenn Vigil das genaue Standortrecht hat (vom Nutzer erteilt), die
 * Standortfunktion an ist **und** der App-Op `FINE_LOCATION` erlaubt ist – ohne „Standort im Hintergrund“ nur, solange
 * Vigil im Vordergrund ist (`LocationPermissionChecker.checkCallersLocationPermission` → `noteOp`; der Prozessanker
 * `DeviceAdminService` ist nur mit `BIND_FOREGROUND_SERVICE` gebunden und hat keine Standort-Fähigkeit). Ein einmal
 * gelesener Name bleibt der Verbindung im Speicher (spätere geschwärzte Rückrufe löschen ihn nicht); der Kern macht
 * daraus einen Prüfwert. Ohne den Schalter: Anmeldung ohne die Flagge, kein Standortzugriff.
 *
 * Lage beim Verbinden (`onAvailable`): `isDeviceLocked`, `isInteractive`. Verbindungen, die schon bei der Anmeldung
 * bestehen (Android meldet sie gleich nach dem Anmelden), gelten als „schon da“: in der Momentaufnahme der bestehenden
 * WLAN-Netze bei der Anmeldung (`getAllNetworks`, einmalig) oder binnen [ANMELDUNG_MS] gemeldet; ihr Beginn ist die
 * Anmeldung. Getrennte merkt die Wache mit Ende ([HOECHSTENS_GETRENNT]) – für das Flattern (≤ 10 s zählt einmal).
 * Jede **wesentliche** Änderung (verbunden, getrennt, Sicherheitsart, Band, Standard, Prüfung, Anmeldeseite –
 * **nicht** Signalstärke oder Datenrate, die `onCapabilitiesChanged` laufend meldet) reiht **2 s entprellt**
 * ([ENTPRELLUNG_MS]) das Signal [Signal.WLAN] ein.
 *
 * **I-1 (Feature-Test 1, 1.1.1): Bereitschaft.** Android stellt die Rückrufe der bestehenden Verbindungen erst **nach**
 * `registerNetworkCallback` über den Hauptfaden zu; der Lauf, der die Wache anmeldet, las bisher sofort danach „keine
 * WLAN-Verbindung“ als Grundlinie, und die drei Sekunden später gemeldete, längst bestehende offene Verbindung galt als
 * neu (WARNUNG). Jetzt ist der Stand erst [Wlanrueckrufe.bereit], wenn jede Verbindung der Momentaufnahme ihre
 * Fähigkeiten gemeldet hat (oder getrennt ist) – ohne lesbare Momentaufnahme nach [ANMELDUNG_MS], spätestens nach
 * [HOECHSTENS_WARTEN_MS]; bis dahin wartet der Wächter. Den Nachlauf reiht die Wache selbst ein (einmalige Zeitgeber
 * nach der Anmeldung, nur solange noch kein Lauf „bereit“ bekam).
 *
 * **Lebensdauer:** Teil der Dienste des Prozesses; angemeldet beim ersten Wächterlauf ([stand] → [sicherstellen]).
 * [abmelden] meldet den Rückruf ab und vergisst den Stand (höchstens ein Rückruf, kein Leck); [neuAnmelden] (Schalter
 * umgelegt, WLAN-Seite geöffnet) meldet neu an – Android liefert die bestehenden Verbindungen sofort neu.
 *
 * **Y-B1 (Feature-Test 12, 1.1.12):** dabei behält eine Verbindung, die Android gleich nach der Neuanmeldung wieder
 * meldet (gleicher Handle, „schon da“), ihren Beginn, ihre Lage beim Verbinden und „bekannt“ ([vorNeuanmeldung]) –
 * bis 1.1.11 sprang „Verbunden seit“ bei jedem Öffnen der WLAN-Seite auf die Zeit des Öffnens (`seit` = Anmeldung),
 * und eine noch nicht bewertete Verbindung galt als „schon vor Vigil da“. Den Netznamen behält sie **nicht**: er kommt
 * mit der neuen Anmeldung wieder (mit `FLAG_INCLUDE_LOCATION_INFO`) oder gar nicht.
 *
 * **Z-B1 (Feature-Test 13, 1.1.13):** das gilt auch für mehrere Neuanmeldungen kurz hintereinander (Einschalten über
 * den Android-Dialog: `Wlanortdienst.einschalten` und gleich danach `auffrischen` beim Wiedererscheinen der Seite) –
 * der Merker wird zusammengeführt statt ersetzt ([abmeldenBehalten]), und Rückrufe einer schon abgemeldeten Anmeldung
 * sind wirkungslos ([veraltet]).
 *
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026, Plan E-114):** hat der Nutzer „Immer zulassen“
 * erteilt, hebt Android die Schwärzung auch auf, wenn Vigil nicht sichtbar ist (App-Op `FINE_LOCATION` „erlaubt“ statt
 * „Vordergrund“). Ob die Wache einen Namen samt `networkId` aus einem Rückruf übernimmt, entscheidet darum
 * [namenNutzbar] (`Wlanhintergrund.namenNutzbar`): ist „Auch im Hintergrund prüfen“ in Vigil aus, nur solange eine
 * Vigil-Seite sichtbar ist – genau wie bis 1.1.13, als Android das selbst entschied. Dazu, nur mit „Netznamen
 * prüfen“ ([mitOrt]), ein **Empfänger für geänderte gespeicherte WLANs**
 * (`android.net.wifi.CONFIGURED_NETWORKS_CHANGE`, geschützter Broadcast des Systems an Apps mit `ACCESS_WIFI_STATE`,
 * `WifiConfigManager`): ein neu gespeichertes Netz
 * löst einen Lauf aus (2 s entprellt wie jeder Rückruf), statt bis zum nächsten Verbinden oder zum 6-h-Takt zu warten –
 * ereignisgesteuert, kein Abfragen, kein Scan. Im Hintergrund ohne „Immer zulassen“ liefert Android die Liste dann
 * still leer (der Lauf ändert nichts).
 */
class Wlanwache(
    context: Context,
    private val signal: (Systemereignis) -> Unit,
    private val planen: (ms: Long, aufgabe: () -> Unit) -> Unit = { ms, a ->
        Handler(Looper.getMainLooper()).postDelayed(a, ms)
    },
    private val mitOrt: () -> Boolean = { false },
    private val namenNutzbar: () -> Boolean = { true },
) {
    private val app: Context = context.applicationContext
    private var rueckruf: ConnectivityManager.NetworkCallback? = null
    private var angemeldetLaufMs = 0L
    private val generation = AtomicLong()

    /** F-WLAN-Standortrecht (1.1.11): mit `FLAG_INCLUDE_LOCATION_INFO` angemeldet. */
    private var ortAngemeldet = false

    /** F-WLAN-Hintergrund (1.1.14): Empfänger für geänderte gespeicherte WLANs (nur mit „Netznamen prüfen“). */
    private var konfigEmpfaenger: BroadcastReceiver? = null

    /** I-1: Nummer der Anmeldung (ein Nachlauf-Zeitgeber einer früheren Anmeldung wirkt nicht mehr). */
    private var anmeldung = 0L

    /** I-1: die bei der Anmeldung bestehenden WLAN-Netze (Handles); `null` = Momentaufnahme nicht lesbar. */
    private var beiAnmeldung: Set<Long>? = null

    /** I-1: Netze, deren Fähigkeiten seit der Anmeldung kamen oder die getrennt wurden. */
    private val erledigt = HashSet<Long>()

    /** I-1: einmal bereit, bleibt bereit (bis zur nächsten Anmeldung); ein Lauf bekam schon „bereit“. */
    private var bereitSeit = false
    private var bereitGeliefert = false

    /** Verbundene WLANs (Network-Handle → Verbindung) und die zuletzt getrennten. */
    private val verbunden = LinkedHashMap<Long, Wlanverbindung>()
    private val getrennt = ArrayDeque<Wlanverbindung>()

    /**
     * Y-B1 (1.1.12): die Verbindungen vor der Neuanmeldung (Handle → [Beginn]), bis Android sie wieder meldet.
     * **Z-B1 (1.1.13):** über mehrere Neuanmeldungen zusammengeführt, ohne Netzname und `networkId`; begrenzt – ein
     * Handle, der nicht wiederkommt, fällt weg, sobald die neue Anmeldung bereit ist (I-1) oder die Verbindung getrennt
     * ist; [abmelden] vergisst alles.
     */
    private val vorNeuanmeldung = HashMap<Long, Beginn>()

    /** Z-B1 (1.1.13): was eine Verbindung über eine Neuanmeldung behält – nie der Netzname. */
    private data class Beginn(val seitLaufMs: Long, val bekannt: Boolean, val gesperrt: Boolean?, val aus: Boolean?)

    val angemeldet: Boolean @Synchronized get() = rueckruf != null

    /** Anmelden, falls noch nicht geschehen (idempotent); auf dem Strang. `false` = nicht angemeldet. Wirft nicht. */
    @Synchronized
    fun sicherstellen(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        if (rueckruf != null || cm == null) return rueckruf != null
        val ort = runCatching { mitOrt() }.getOrDefault(false)
        val flaggen = if (ort) ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO else 0
        // Z-B1 (1.1.13): jeder Rückruf nennt sein Objekt – einer einer abgemeldeten Anmeldung wirkt nicht ([veraltet]).
        val cb = object : ConnectivityManager.NetworkCallback(flaggen) {
            override fun onAvailable(network: Network) = verbunden(this, network)

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
                geaendert(this, network, caps)

            override fun onLost(network: Network) = weg(this, network)
        }
        val anfrage = NetworkRequest.Builder().clearCapabilities()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        return runCatching {
            angemeldetLaufMs = SystemClock.elapsedRealtime()
            // I-1: erst die Momentaufnahme, dann anmelden – ein Netz, das dazwischen kommt, meldet Android binnen
            // [ANMELDUNG_MS] (also „schon da“); eines, das dazwischen geht, wartet höchstens [HOECHSTENS_WARTEN_MS].
            beiAnmeldung = bestehende(cm)
            erledigt.clear()
            bereitSeit = false
            bereitGeliefert = false
            // Rückrufe über den Hauptfaden-Handler (wie Display- und Sensorwache): der Strang hält diese Wache nie
            // während eines Binder-Aufrufs, der auf einen Rückruf wartet.
            cm.registerNetworkCallback(anfrage, cb, Handler(Looper.getMainLooper()))
            rueckruf = cb
            ortAngemeldet = ort
            if (ort) konfigAnmelden()
            nachlaufPlanen(++anmeldung)
            true
        }.getOrElse {
            Log.w(TAG, "WLAN-Rückruf anmelden: ${it.javaClass.simpleName}")
            false
        }
    }

    /**
     * F-WLAN-Standortrecht (1.1.11): ab- und wieder anmelden – nach dem Umlegen von „Netznamen prüfen“ (mit bzw. ohne
     * `FLAG_INCLUDE_LOCATION_INFO`) und beim Öffnen der WLAN-Seite (Vigil im Vordergrund: Android liefert die
     * bestehenden Verbindungen sofort neu, jetzt mit Namen). Eine laufende Sitzung setzt sich fort (gleicher Handle);
     * bis die Rückrufe da sind, wartet der Wächter (I-1). `true` = angemeldet.
     */
    @Synchronized
    fun neuAnmelden(): Boolean {
        abmeldenBehalten()
        return sicherstellen()
    }

    /**
     * Y-B1 (1.1.12): abmelden, die bestehenden Verbindungen aber für die neue Anmeldung merken (ohne Netznamen).
     * **Z-B1 (Feature-Test 13, 1.1.13):** zusammenführen statt ersetzen. Folgt eine Neuanmeldung der vorigen, bevor
     * Android deren Rückrufe zustellte, ist `verbunden` noch leer und die Verbindung steht nur im Merker – bis 1.1.12
     * löschte [abmelden] ihn dabei, und Android meldete sie danach „schon da“ mit Beginn = Anmeldung (`seit` 89698 →
     * 376460). Was `verbunden` kennt, hat Vorrang (dieselbe Verbindung, neuerer Stand).
     */
    private fun abmeldenBehalten() {
        val behalten = HashMap(vorNeuanmeldung)
        verbunden.forEach { (netz, v) -> behalten[netz] = Beginn(v.seitLaufMs, v.bekannt, v.gesperrt, v.aus) }
        abmelden()
        vorNeuanmeldung.putAll(behalten)
    }

    /** Rückruf abmelden und den Stand vergessen (Debug, Tests); ein neues [sicherstellen] beginnt neu. */
    @Synchronized
    fun abmelden() {
        rueckruf?.let { cb ->
            runCatching { app.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) }
        }
        rueckruf = null
        konfigEmpfaenger?.let { r -> runCatching { app.unregisterReceiver(r) } }
        konfigEmpfaenger = null
        vorNeuanmeldung.clear()
        ortAngemeldet = false
        verbunden.clear()
        getrennt.clear()
        beiAnmeldung = null
        erledigt.clear()
        anmeldung++
        generation.incrementAndGet()
    }

    /**
     * Der Stand für den Leser (auf dem Strang; meldet bei Bedarf erst an): die Verbindungen jetzt (`null` = nicht
     * angemeldet ⇒ Ausfall), die zuletzt getrennten und – I-1 – ob der erste vollständige Rückruf-Stand da ist.
     */
    @Synchronized
    fun stand(): Wlanrueckrufe {
        // 1.1.11: der Schalter wurde umgelegt, ohne dass jemand neu anmeldete (Sicherheitsnetz) ⇒ neu anmelden.
        if (rueckruf != null && runCatching { mitOrt() }.getOrDefault(false) != ortAngemeldet) abmeldenBehalten()
        sicherstellen()
        if (!angemeldet) return Wlanrueckrufe(null, getrennt.toList())
        val b = bereit(SystemClock.elapsedRealtime())
        if (b) {
            bereitGeliefert = true
            vorNeuanmeldung.clear()
        }
        return Wlanrueckrufe(verbunden.values.toList(), getrennt.toList(), b)
    }

    /**
     * Debug/Log: angemeldet, bereit, Verbindungen (ohne Netzname), Zahl der getrennten, Momentaufnahme; **Z-B1
     * (1.1.13):** `vorher` = Zahl der Verbindungen im Merker der Neuanmeldung (nach „bereit“ 0).
     */
    @Synchronized
    override fun toString(): String =
        "Wlanwache(angemeldet=$angemeldet, mitOrt=$ortAngemeldet, bereit=$bereitSeit, verbunden=${verbunden.values}, " +
            "getrennt=${getrennt.size}, beiAnmeldung=${beiAnmeldung?.size}, erledigt=${erledigt.size}, " +
            "vorher=${vorNeuanmeldung.size})"

    /**
     * I-1: bereit, sobald jede Verbindung der Momentaufnahme ihre Fähigkeiten gemeldet hat oder getrennt ist; ohne
     * lesbare Momentaufnahme nach [ANMELDUNG_MS]; spätestens nach [HOECHSTENS_WARTEN_MS] (ein Netz, das zwischen
     * Momentaufnahme und Anmeldung ging, meldet sich nie). Einmal bereit, bleibt es bis zur nächsten Anmeldung.
     */
    private fun bereit(jetzt: Long): Boolean {
        if (bereitSeit) return true
        val seit = jetzt - angemeldetLaufMs
        val vollstaendig = beiAnmeldung?.let { erledigt.containsAll(it) }
        bereitSeit = seit >= HOECHSTENS_WARTEN_MS || vollstaendig == true ||
            (vollstaendig == null && seit >= ANMELDUNG_MS)
        return bereitSeit
    }

    /** I-1: die bestehenden WLAN-Netze (ohne VPN) – eine Momentaufnahme, kein Abfragen; `null` = nicht lesbar. */
    @Suppress("DEPRECATION") // allNetworks: einmalige Momentaufnahme bei der Anmeldung, kein Dauer-Abfragen (wie Funk)
    private fun bestehende(cm: ConnectivityManager): Set<Long>? = runCatching {
        cm.allNetworks.filter { n ->
            val c = cm.getNetworkCapabilities(n)
            c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }.map { it.networkHandle }.toSet()
    }.getOrNull()

    /**
     * I-1: der einmalige Nachlauf – nach dem Anmeldefenster und nach der Obergrenze je ein Signal, solange noch kein
     * Lauf „bereit“ bekam (danach tragen die Rückrufe selbst die Läufe).
     */
    private fun nachlaufPlanen(nr: Long) {
        listOf(ANMELDUNG_MS, HOECHSTENS_WARTEN_MS).forEach { ms ->
            runCatching { planen(ms + NACHLAUF_ZUGABE_MS) { nachlauf(nr) } }
        }
    }

    private fun nachlauf(nr: Long) {
        if (!nachlaufNoetig(nr)) return
        signal(Systemereignis(Signal.WLAN, System.currentTimeMillis(), SystemClock.elapsedRealtime()))
    }

    @Synchronized
    private fun nachlaufNoetig(nr: Long): Boolean = nr == anmeldung && rueckruf != null && !bereitGeliefert

    /**
     * Der Netzname der Verbindungen **live**, solange Android ihn herausgibt – ohne Standortrecht immer `null`. Nie
     * gespeichert, nie im Protokoll, nie im Log (Debug `wlan_lesen` zeigt nur „lesbar“/„nicht lesbar“).
     */
    @Synchronized
    fun namenLive(): List<String?> = verbunden.values.map { Wlaneinordnung.name(it.ssid) }

    /**
     * F-WLAN-Standortrecht (1.1.11): der Name der schwächsten Verbindung jetzt – nur für die Anzeige auf der WLAN-Seite
     * (live, nie gespeichert); `null` = keine Verbindung oder nicht lesbar.
     */
    @Synchronized
    fun nameJetzt(): String? = verbunden.values
        .sortedBy { if (it.sicherheit.rang < 0) Int.MAX_VALUE else it.sicherheit.rang }
        .firstNotNullOfOrNull { Wlaneinordnung.name(it.ssid) }

    /**
     * Rückruf (Hauptfaden): verbunden – Lage beim Verbinden; schon bei der Anmeldung da (Momentaufnahme oder
     * Anmeldefenster) ⇒ „schon da“ mit Beginn = Anmeldung (I-1). **Y-B1 (1.1.12):** war es dieselbe Verbindung schon
     * vor einer Neuanmeldung, bleiben Beginn, „bekannt“ und die Lage beim Verbinden von damals.
     */
    @Synchronized
    private fun verbunden(cb: ConnectivityManager.NetworkCallback, network: Network) {
        if (veraltet(cb, "verbunden", network)) return
        val jetzt = SystemClock.elapsedRealtime()
        val schonDa = beiAnmeldung?.contains(network.networkHandle) == true || jetzt - angemeldetLaufMs < ANMELDUNG_MS
        val alt = verbunden[network.networkHandle]
        val frueher = vorNeuanmeldung.remove(network.networkHandle)?.takeIf { schonDa }
        verbunden[network.networkHandle] = alt ?: Wlanverbindung(
            netz = network.networkHandle,
            sicherheit = Wlansicherheit.UNBEKANNT,
            seitLaufMs = frueher?.seitLaufMs ?: if (schonDa) angemeldetLaufMs else jetzt,
            bekannt = frueher?.bekannt ?: !schonDa,
            gesperrt = if (frueher != null) frueher.gesperrt else gesperrt(),
            aus = if (frueher != null) frueher.aus else bildschirmAus(),
        )
        val zusatz = when {
            frueher != null -> " (schon da, Beginn behalten)"
            schonDa -> " (schon da)"
            else -> ""
        }
        Log.i(TAG, "WLAN verbunden: ${network.networkHandle}$zusatz")
        melden()
    }

    /**
     * Rückruf (Hauptfaden): Fähigkeiten – Sicherheitsart, Band, Standard, Prüfung, Anmeldeseite. Nur eine
     * **wesentliche** Änderung meldet (Signalstärke und Datenrate ändern sich laufend und zählen nie).
     */
    @Synchronized
    private fun geaendert(cb: ConnectivityManager.NetworkCallback, network: Network, caps: NetworkCapabilities) {
        if (veraltet(cb, "Fähigkeiten", network)) return
        val alt = verbunden[network.networkHandle] ?: return
        // 1.1.14: Name und `networkId` nur, wenn Vigil sie jetzt nutzen darf (in Vigil „nur Vordergrund“ bei erteiltem
        // „Immer zulassen“: nur, solange eine Vigil-Seite sichtbar ist) – sonst so, als hätte Android geschwärzt.
        val info = caps.transportInfo as? WifiInfo
        val ortNutzbar = runCatching { namenNutzbar() }.getOrDefault(false)
        val neu = alt.copy(
            sicherheit = info?.let { sicherheit(it.currentSecurityType) } ?: alt.sicherheit,
            frequenzMhz = info?.frequency?.takeIf { it > 0 } ?: alt.frequenzMhz,
            standard = info?.let { standard(it.wifiStandard) } ?: alt.standard,
            validiert = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            anmeldeseite = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
            ssid = info?.ssid?.takeIf { ortNutzbar && Wlaneinordnung.name(it) != null } ?: alt.ssid,
            // 1.1.11: die gespeicherte Konfiguration der Verbindung – geschwärzt −1, dann bleibt die bekannte.
            netzId = info?.networkId?.takeIf { ortNutzbar && it >= 0 } ?: alt.netzId,
        )
        verbunden[network.networkHandle] = neu
        erledigt += network.networkHandle
        vorherVergessenWennBereit()
        // Android sendet die Fähigkeiten bei jedem Sprung von Signalpegel, Bandbreite oder Kanal neu
        // (`ClientModeImpl`, Teilbericht §2.7): nur eine Änderung der Merkmale löst einen Lauf aus.
        if (merkmale(neu) != merkmale(alt)) {
            Log.i(TAG, "WLAN geändert: $neu")
            melden()
        }
    }

    /**
     * Rückruf (Hauptfaden): getrennt – mit Ende merken (höchstens [HOECHSTENS_GETRENNT]); Z-B1 (1.1.13): auch aus dem
     * Merker der Neuanmeldung.
     */
    @Synchronized
    private fun weg(cb: ConnectivityManager.NetworkCallback, network: Network) {
        if (veraltet(cb, "getrennt", network)) return
        erledigt += network.networkHandle
        vorNeuanmeldung.remove(network.networkHandle)
        vorherVergessenWennBereit()
        val v = verbunden.remove(network.networkHandle) ?: return
        getrennt.addLast(v.copy(endeLaufMs = SystemClock.elapsedRealtime()))
        while (getrennt.size > HOECHSTENS_GETRENNT) getrennt.removeFirst()
        Log.i(TAG, "WLAN getrennt: ${network.networkHandle}")
        melden()
    }

    /**
     * **Z-B1 (Feature-Test 13, 1.1.13):** ein Rückruf einer schon abgemeldeten Anmeldung – wirkungslos (`true`).
     * Android (`ConnectivityManager.CallbackHandler.handleMessage`, AOSP `android15-release`) holt den Rückruf unter
     * der Sperre `sCallbacks` und ruft ihn **danach** ohne sie auf; `unregisterNetworkCallback` hält nur Nachrichten
     * an, deren Zustellung noch nicht begann (sonst „callback not found for CALLBACK_AVAILABLE message“). Wartete der
     * Rückruf der vorigen Anmeldung auf diese Wache, während der Strang neu anmeldete, kam er danach noch an
     * (Feature-Test 13, 02:06:15: zweimal „WLAN verbunden … (schon da)“ binnen 1 ms) – er trug die Verbindung mit
     * Beginn = Anmeldung ein; als Fähigkeiten hätte er I-1 der neuen Anmeldung vorzeitig erfüllt, als `onLost` eine
     * bestehende Verbindung getrennt.
     */
    private fun veraltet(cb: ConnectivityManager.NetworkCallback, art: String, network: Network): Boolean {
        if (cb === rueckruf) return false
        Log.i(TAG, "WLAN-Rückruf einer früheren Anmeldung übergangen: $art ${network.networkHandle}")
        return true
    }

    /**
     * Z-B1 (1.1.13): ist die neue Anmeldung bereit (I-1: jede Verbindung der Momentaufnahme hat sich gemeldet bzw.
     * die Wartezeit ist um), kommt keine Verbindung von vorher mehr – der Merker leert sich (kein veralteter Handle).
     */
    private fun vorherVergessenWennBereit() {
        if (vorNeuanmeldung.isNotEmpty() && bereit(SystemClock.elapsedRealtime())) vorNeuanmeldung.clear()
    }

    /**
     * **F-WLAN-Hintergrund (1.1.14):** der Empfänger für `CONFIGURED_NETWORKS_CHANGE` (nur mit „Netznamen prüfen“,
     * abgemeldet mit [abmelden]) – ein geändertes gespeichertes WLAN reiht entprellt einen Lauf ein; der Broadcast
     * trägt seit API 30 keine Konfiguration, gelesen wird im Lauf (`WlanLeser`, nur wenn Vigil Namen nutzen darf).
     * Nicht exportiert: er stammt vom System (`WifiConfigManager.sendConfiguredNetworkChangedBroadcast`). Wirft nicht.
     */
    private fun konfigAnmelden() {
        if (konfigEmpfaenger != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == KONFIG_GEAENDERT) konfigGeaendert()
            }
        }
        runCatching {
            app.registerReceiver(r, IntentFilter(KONFIG_GEAENDERT), null, Handler(Looper.getMainLooper()),
                Context.RECEIVER_NOT_EXPORTED)
            konfigEmpfaenger = r
        }.onFailure { Log.w(TAG, "Empfänger gespeicherte WLANs: ${it.javaClass.simpleName}") }
    }

    /** F-WLAN-Hintergrund (1.1.14): gespeicherte WLANs geändert – ein entprellter Lauf (ohne Netznamen im Log). */
    @Synchronized
    private fun konfigGeaendert() {
        if (rueckruf == null) return
        Log.i(TAG, "Gespeicherte WLANs geändert – Lauf folgt")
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

        /** I-1: so lange wartet ein Lauf höchstens auf die Rückrufe der Momentaufnahme. */
        const val HOECHSTENS_WARTEN_MS: Long = 15_000L

        /** I-1: Zugabe auf die Nachlauf-Zeitgeber (der Lauf kommt sicher nach der Grenze). */
        const val NACHLAUF_ZUGABE_MS: Long = 500L

        /** So viele getrennte Verbindungen merkt die Wache (für das Flattern). */
        const val HOECHSTENS_GETRENNT: Int = 16

        /**
         * F-WLAN-Hintergrund (1.1.14): `WifiManager.CONFIGURED_NETWORKS_CHANGED_ACTION` (`@SystemApi`, als Text
         * öffentlich) – geschützter Broadcast des Systems an Apps mit `ACCESS_WIFI_STATE`.
         */
        const val KONFIG_GEAENDERT: String = "android.net.wifi.CONFIGURED_NETWORKS_CHANGE"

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
