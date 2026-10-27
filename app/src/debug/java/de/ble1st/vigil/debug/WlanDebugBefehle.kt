package de.ble1st.vigil.debug

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.Wlanortdienst
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlaneinordnung
import de.ble1st.vigil.kern.waechter.Wlankonfiguration
import de.ble1st.vigil.kern.waechter.Wlanlage
import de.ble1st.vigil.kern.waechter.Wlanort
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.kern.waechter.Wlanverbindung
import de.ble1st.vigil.laufzeit.Vordergrund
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
 * * `wlan_lesen [--ez neu true] [--ez doppelt true [--el pause_ms <n>]]` – was Android herausgibt: je Weg (Rückruf
 *   der Wache, synchrones `getNetworkCapabilities`, `WifiManager.getConnectionInfo`) ob Netzname und BSSID lesbar
 *   sind (**nie** der Wert – ein lesbarer Name erscheint als „‹lesbar›“, sein Prüfwert daneben), `networkId`,
 *   Sicherheitsart; **1.1.11:** Schalter „Netznamen prüfen“, Recht (genau/ungefähr), Standortfunktion, Betriebsart und
 *   die Zahl der gespeicherten Netze (`getConfiguredNetworks` – ohne Recht, mit ausgeschalteter Standortfunktion oder
 *   im Hintergrund 0; Einträge je Sicherheitsart und Netze je `networkId`, ohne Namen); Wache, Lage, Grundlinie,
 *   Wochenzeile; mit `neu` vorher ab- und wieder anmelden (Lecktest: ein Rückruf); **Z-B1 (1.1.13):** mit `--ez
 *   doppelt true [--el pause_ms <n>]` vorher zweimal direkt hintereinander neu anmelden, ohne Rückruf dazwischen
 *   ([doppelt]); **F-WLAN-Hintergrund (1.1.14):** dazu eine Zeile `wlan_lesen: Hintergrund: in Vigil=… immer=…
 *   stufe=… sichtbar=… namenNutzbar=… appop=…` (Schalter, `ACCESS_BACKGROUND_LOCATION`, Stufe, ob eine Vigil-Seite
 *   sichtbar ist, Namens-Schranke, App-Op `FINE_LOCATION` – `allowed`/`foreground`/`ignored`, wie `cmd appops get`);
 * * `wlan_vertrauen --es schluessel <k>` – vertrauen (**hier ohne PIN**; in `src/main` nur
 *   `Dienste.eintragBestaetigen` mit frischer PIN); `k` = Netzschlüssel aus der Meldung (Feld `netz`) oder
 *   `<Netzschlüssel>-<Art>`;
 * * **F-WLAN-Standortrecht (1.1.11)** `wlan_ort --es fall entzug|standort_aus|aktiv|aus` – der echte Wächter mit der
 *   echten Lage, aber vorgetäuschter Betriebsart (Recht entzogen, Standortfunktion aus, aktiv, ausgeschaltet) für
 *   **einen** Lauf: die Zustandszeilen (entprellt 24 h) ohne `pm revoke`/`cmd location`; **F-WLAN-Hintergrund
 *   (1.1.14):** dazu `--es fall hintergrund` (aktiv, „Auch im Hintergrund prüfen“ an, „Immer zulassen“ erteilt) und
 *   `--es fall hintergrund_entzug` (aktiv, an, aber „Immer zulassen“ fehlt – die Zustandszeile, entprellt 24 h) ohne
 *   `pm revoke`. Echt erteilt der Tester das Recht auf der Einstellungsseite („Immer zulassen“) oder mit `adb shell pm
 *   grant de.ble1st.vigil android.permission.ACCESS_BACKGROUND_LOCATION` – nie Vigil selbst;
 * * **F-WLAN-Standortrecht (1.1.11)** `wlan_konfig --es ssid <s> [--es sicherheit offen|wep|owe|wpa2|wpa3]
 *   [--ez feste_mac true] [--ez weg true] [--ez leeren true]` – gespeicherte WLANs vortäuschen (zusätzlich zu den
 *   echten, sofern Android sie gerade herausgibt; dieser Prozess merkt sie sich): der echte Wächter läuft mit
 *   „Netznamen prüfen“ **aktiv** (vorgetäuscht) – das erste Lesen setzt die Grundlinie, ein neues offenes Netz mit dem
 *   Namen eines gesicherten meldet `WLAN_ZWILLING` (Gefahr). `weg` vergisst das Netz, `leeren` alle vorgetäuschten.
 *   Der Name bleibt im Speicher; im Log steht nur sein Prüfwert.
 */
internal class WlanDebugBefehle(private val context: Context, private val d: Dienste) {
    /** Der echte Leser des Wächters (mit Schalter, Recht und Standortfunktion). */
    private val leser: WlanLeser by lazy { Wlanortdienst(context, d).leser }

    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "wlan_test" -> test(i)
            "wlan_lesen" -> {
                if (i.getBooleanExtra("doppelt", false)) doppelt(i.getLongExtra("pause_ms", 0L))
                lesen(i.getBooleanExtra("neu", false))
            }
            "wlan_vertrauen" -> vertrauen(requireNotNull(i.getStringExtra("schluessel")) { "--es schluessel fehlt" })
            "wlan_ort" -> ort(requireNotNull(i.getStringExtra("fall")) { FAELLE })
            "wlan_konfig" -> konfig(i)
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

    private fun echt(): Wlanlage = leser.lesen() ?: Wlanlage(emptyList())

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

    /**
     * **Z-B1 (Feature-Test 13, 1.1.13):** zwei Neuanmeldungen der Wache direkt hintereinander (wie `einschalten` und
     * gleich danach `auffrischen` nach dem Android-Dialog), ohne dass ein Rückruf der ersten dazwischenkommt: der
     * Strang hält dafür die Wache (ihren Monitor, wie ihre eigenen `@Synchronized`-Funktionen) über beide. Bis 1.1.12
     * verlor die zweite so immer den Beginn der Verbindung (`seit` = Anmeldung, nur „(schon da)“). `pause_ms`
     * (höchstens [PAUSE_HOECHSTENS_MS]) hält die Wache zwischen beiden fest: in der Zeit stellt Android den Rückruf der
     * ersten Anmeldung zu, er wartet auf die Wache und kommt nach der zweiten an – veraltet (wie im Feature-Test 13 um
     * 02:06:15). Ohne Pause verwirft Android ihn meist selbst („callback not found for CALLBACK_AVAILABLE message“).
     */
    private fun doppelt(pauseMs: Long) {
        val w = d.wlan
        val pause = pauseMs.coerceIn(0L, PAUSE_HOECHSTENS_MS)
        val (erste, zweite) = synchronized(w) {
            val a = w.neuAnmelden()
            if (pause > 0) SystemClock.sleep(pause)
            a to w.neuAnmelden()
        }
        Log.i(TAG, "wlan_lesen: zweimal neu angemeldet ohne Rückruf dazwischen (Pause $pause ms): $erste, $zweite")
    }

    private fun lesen(neu: Boolean) {
        if (neu) {
            d.wlan.abmelden()
            Log.i(TAG, "wlan_lesen: abgemeldet, neu angemeldet=${d.wlan.sicherstellen()}")
        }
        val lage = leser.lesen()
        val g = d.daten.grundlinien.lesen().von(Waechter.WLAN_SICHERHEIT)
        val live = d.wlan.namenLive().map { n -> n?.let(::lesbar) ?: "nicht lesbar" }
        Log.i(TAG, "wlan_lesen: ${d.wlan}; Netzname live (Rückruf): $live")
        Log.i(TAG, "wlan_lesen: synchron ${synchron()}; getConnectionInfo ${verbindungsinfo()}")
        val o = leser.ort()
        Log.i(
            TAG,
            "wlan_lesen: Standort: Netznamen prüfen=${o.gewuenscht} genau=${o.recht} " +
                "ungefähr=${erteilt(Manifest.permission.ACCESS_COARSE_LOCATION)} standortAn=${o.standortAn} " +
                "betrieb=${o.betrieb}; Leser: ${o.konfigurationen?.size ?: "nicht lesbar"} gespeicherte Netze",
        )
        Log.i(TAG, "wlan_lesen: gespeicherte Netze (getConfiguredNetworks): ${gespeichert()}")
        Log.i(
            TAG,
            "wlan_lesen: Hintergrund: in Vigil=${o.hintergrundGewuenscht} immer=${o.hintergrundRecht} " +
                "stufe=${o.hintergrund} sichtbar=${Vordergrund.sichtbar()} " +
                "namenNutzbar=${Wlanortdienst(context, d).namenNutzbar()} appop=${appop()}",
        )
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
     * `WifiManager.getConfiguredNetworks()` – verlangt `ACCESS_FINE_LOCATION` (vom Nutzer erteilt, 1.1.11) und
     * eingeschaltete Standortfunktion; ohne, im Hintergrund oder bei ausgeschalteter Standortfunktion liefert Android
     * eine leere Liste (Teilbericht 1.1.0 §2.2). Nur Zahlen, nie Namen. Das Recht ist vorher geprüft.
     */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION") // nur zum Beleg am Emulator
    private fun gespeichert(): String = runCatching {
        if (!erteilt(Manifest.permission.ACCESS_FINE_LOCATION)) return@runCatching "0 Einträge (kein Standortrecht)"
        val liste = context.applicationContext.getSystemService(WifiManager::class.java)?.configuredNetworks.orEmpty()
        val netze = WlanLeser.zusammenfassen(liste)
        "${liste.size} Einträge, ${netze.size} Netze (networkId), ohne Passwort " +
            "${netze.count { it.schwaechste.meldbar }}, feste MAC ${netze.count { it.festeMac == true }}"
    }.getOrElse { "Fehler ${it.javaClass.simpleName}" }

    private fun erteilt(recht: String): Boolean =
        context.checkSelfPermission(recht) == PackageManager.PERMISSION_GRANTED

    /**
     * F-WLAN-Hintergrund (1.1.14): der App-Op `FINE_LOCATION` von Vigil im **Rohmodus**, nur geprüft (kein Vermerk in
     * der Datenschutz-Übersicht, unabhängig davon, ob gerade eine Seite sichtbar ist): `allowed` mit „Immer zulassen“,
     * `foreground` mit „Bei Nutzung der App“.
     */
    @Suppress("DEPRECATION") // API 35 (minSdk): einziger Weg zum Rohmodus; checkOpRawNoThrow gibt es erst ab API 36
    private fun appop(): String = runCatching {
        val ops = context.getSystemService(AppOpsManager::class.java)
        when (ops.unsafeCheckOpRawNoThrow(AppOpsManager.OPSTR_FINE_LOCATION, Process.myUid(), context.packageName)) {
            AppOpsManager.MODE_ALLOWED -> "allowed"
            AppOpsManager.MODE_FOREGROUND -> "foreground"
            AppOpsManager.MODE_IGNORED -> "ignored"
            AppOpsManager.MODE_ERRORED -> "errored"
            AppOpsManager.MODE_DEFAULT -> "default"
            else -> "?"
        }
    }.getOrElse { "Fehler ${it.javaClass.simpleName}" }

    /**
     * BSSID, networkId und Sicherheitsart einer `WifiInfo` – Netzname und BSSID **nie** im Klartext: geschwärzt der
     * Platzhalter von Android, lesbar nur „‹lesbar›“ (der Name mit Prüfwert).
     */
    private fun felder(w: WifiInfo?): String = if (w == null) {
        "keine WifiInfo"
    } else {
        val name = Wlaneinordnung.name(w.ssid)
        val ssid = name?.let(::lesbar) ?: w.ssid
        val bssid = w.bssid?.takeIf { it != GESCHWAERZT_BSSID }?.let { "‹lesbar›" } ?: w.bssid
        "ssid=$ssid bssid=$bssid networkId=${w.networkId} sicherheit=${w.currentSecurityType} " +
            "frequenz=${w.frequency} standard=${w.wifiStandard}"
    }

    /** Ein lesbarer Netzname im Log: nur „lesbar“ und sein Prüfwert, nie der Name. */
    private fun lesbar(name: String): String = "‹lesbar› ‹${Wlaneinordnung.schluessel(name)}›"

    /**
     * `wlan_ort`: ein Lauf mit vorgetäuschter Betriebsart (Zustandszeilen; gespeicherte WLANs „nicht lesbar“ wie bis
     * 1.1.13); 1.1.14 auch die zweite Stufe (`hintergrund`, `hintergrund_entzug`) – `aktiv` behält die echte.
     */
    private fun ort(fall: String) {
        val e = echt()
        val o = when (fall) {
            "entzug" -> Wlanort(gewuenscht = true, recht = false, standortAn = true)
            "standort_aus" -> Wlanort(gewuenscht = true, recht = true, standortAn = false)
            "aktiv" -> Wlanort(
                true, true, true, null, e.ort?.hintergrundGewuenscht ?: false, e.ort?.hintergrundRecht,
            )
            "aus" -> Wlanort(gewuenscht = false, recht = null, standortAn = null)
            "hintergrund" -> Wlanort(true, true, true, null, hintergrundGewuenscht = true, hintergrundRecht = true)
            "hintergrund_entzug" ->
                Wlanort(true, true, true, null, hintergrundGewuenscht = true, hintergrundRecht = false)
            else -> error(FAELLE)
        }
        val b = waechter().pruefen(e.copy(ort = o))
        Log.i(
            TAG,
            "wlan_ort $fall (${o.betrieb}, Hintergrund ${o.hintergrund}): ${b.text} ereignisse=${b.ereignisse} " +
                "ausfall=${b.ausfall ?: "-"}",
        )
    }

    /** `wlan_konfig`: gespeicherte WLANs vortäuschen, ein Lauf mit „Netznamen prüfen“ aktiv. */
    private fun konfig(i: Intent) {
        if (i.getBooleanExtra("leeren", false)) synchronized(KONFIGS) { KONFIGS.clear() }
        val ssid = i.getStringExtra("ssid")
        if (ssid != null) {
            val s = sicherheit(i.getStringExtra("sicherheit") ?: "wpa2")
            synchronized(KONFIGS) {
                KONFIGS.removeAll { it.ssid == "\"$ssid\"" && (i.getBooleanExtra("weg", false) || it.schwaechste == s) }
                if (!i.getBooleanExtra("weg", false)) {
                    val fest = i.getBooleanExtra("feste_mac", false)
                    KONFIGS += Wlankonfiguration(DEBUG_NETZID - konfigZaehler++, "\"$ssid\"", setOf(s), fest)
                }
            }
        }
        val e = echt()
        val vorgetaeuscht = synchronized(KONFIGS) { KONFIGS.toList() }
        // 1.1.14: die zweite Stufe wie echt (kein vorgetäuschter Wechsel der Hintergrund-Zeilen).
        val o = Wlanort(
            true, true, true, e.ort?.konfigurationen.orEmpty() + vorgetaeuscht,
            e.ort?.hintergrundGewuenscht ?: false, e.ort?.hintergrundRecht,
        )
        val b = waechter().pruefen(e.copy(ort = o))
        Log.i(
            TAG,
            "wlan_konfig ${ssid?.let { "‹${Wlaneinordnung.schluessel(it)}›" } ?: "-"}: vorgetäuscht " +
                "${vorgetaeuscht.size}, echt ${e.ort?.konfigurationen?.size ?: "nicht lesbar"}: ${b.text} " +
                "ereignisse=${b.ereignisse} ausfall=${b.ausfall ?: "-"}",
        )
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

        /** `wlan_ort --es fall …`: die vorgetäuschten Lagen (1.1.14 dazu die zweite Stufe). */
        private const val FAELLE = "--es fall entzug|standort_aus|aktiv|aus|hintergrund|hintergrund_entzug"

        /** Z-B1 (1.1.13): `wlan_lesen --ez doppelt true --el pause_ms <n>` hält die Wache höchstens so lange fest. */
        private const val PAUSE_HOECHSTENS_MS = 2_000L

        /** Vorgetäuschte Network-Handles weit über denen von Android (die echten Handles sind klein). */
        private const val DEBUG_HANDLE = 9_000_000_000L

        /** Die vorgetäuschte Verbindung zwischen zwei Aufrufen (nur dieser Prozess). */
        @Volatile
        private var probe: Wlanverbindung? = null
        private var zaehler = 0L

        @Synchronized
        private fun naechsterHandle(): Long = DEBUG_HANDLE + zaehler++

        /** So meldet Android eine geschwärzte BSSID. */
        private const val GESCHWAERZT_BSSID = "02:00:00:00:00:00"

        /** Vorgetäuschte `networkId`s weit unter denen von Android (die echten zählen ab 0). */
        private const val DEBUG_NETZID = -1_000

        /** `wlan_konfig`: die vorgetäuschten gespeicherten WLANs (nur dieser Prozess, nur im Speicher). */
        private val KONFIGS = mutableListOf<Wlankonfiguration>()
        private var konfigZaehler = 0

        val BEFEHLE: Set<String> = setOf("wlan_test", "wlan_lesen", "wlan_vertrauen", "wlan_ort", "wlan_konfig")
    }
}
