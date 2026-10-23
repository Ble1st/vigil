package de.ble1st.vigil.geraet

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.app.admin.SystemUpdatePolicy
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.os.UserManager
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Komplexitaet
import de.ble1st.vigil.kern.modell.Wirkungsart
import de.ble1st.vigil.kern.ports.Massnahme
import de.ble1st.vigil.kern.ports.Massnahmen

/**
 * Einstellbare Werte der Maßnahmen (Nutzereinstellungen ab M3 Dl. 2 über [aus]; Vorgaben = Warden-Standard,
 * `data/WardenSettings.kt`). Kommt über eine Funktion herein, damit `:geraet` `:daten` nicht kennt (Plan §2.1).
 *
 * @property eingabeFreigabe Dritt-Pakete, die trotz `accessibility_ime_allowlist` Tastatur/Bedienungshilfe sein
 *   dürfen (System-Dienste lässt Android ohnehin zu).
 * @property bedienungshilfenFreigabe C-10: eigene Menge für die Bedienungshilfen-Liste; `null` = wie
 *   [eingabeFreigabe] (die Einstellungen kennen heute nur eine Menge – [aus]). Eine Tastatur darf so nicht
 *   zugleich Bedienungshilfe sein, sobald die Einstellungen beide Mengen führen.
 * @property tastaturFreigabe C-10: eigene Menge für die Tastaturen-Liste; `null` = wie [eingabeFreigabe].
 * @property frpKonten Konto-IDs für `frp_policy` (ohne Eintrag lässt das Profil `frp_policy` aus).
 * @property organisationsname Soll für `organization_name` (leer = Systemstandard, am Gerät `null`). Nutzerdaten.
 * @property sperrbildschirmText Soll für `lockscreen_info` (leer = Systemstandard). Nutzerdaten.
 */
data class Massnahmenwerte(
    val eingabeFreigabe: Set<String> = emptySet(),
    val frpKonten: List<String> = emptyList(),
    val organisationsname: String = "",
    val sperrbildschirmText: String = "",
    val starkeAuthMs: Long = STARKE_AUTH_MS,
    val sperrzeitMs: Long = SPERRZEIT_MS,
    val dnsHost: String = "dns.quad9.net",
    val komplexitaet: Int = DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH,
    val update: Updatevorgabe = Updatevorgabe(SystemUpdatePolicy.TYPE_INSTALL_WINDOWED, FENSTER_START, FENSTER_ENDE),
    val bedienungshilfenFreigabe: Set<String>? = null,
    val tastaturFreigabe: Set<String>? = null,
) {
    /** Soll der Bedienungshilfen-Liste (C-10). */
    val bedienungshilfen: Set<String> get() = bedienungshilfenFreigabe ?: eingabeFreigabe

    /** Soll der Tastaturen-Liste (C-10). */
    val tastaturen: Set<String> get() = tastaturFreigabe ?: eingabeFreigabe

    /** Die Anzeigetexte sind Nutzerdaten: im Text (Log, Testmeldung) nur die Länge, nie der Klartext. */
    override fun toString(): String =
        "Massnahmenwerte(eingabeFreigabe=$eingabeFreigabe, bedienungshilfen=$bedienungshilfen, " +
            "tastaturen=$tastaturen, frpKonten=${frpKonten.size}, " +
            "starkeAuthMs=$starkeAuthMs, sperrzeitMs=$sperrzeitMs, dnsHost=$dnsHost, komplexitaet=$komplexitaet, " +
            "update=$update, organisationsname=${organisationsname.length} Zeichen, " +
            "sperrbildschirmText=${sperrbildschirmText.length} Zeichen)"

    companion object {
        /** Die Einstellungen (E-43, `:kern` [Einstellwerte]) als Werte der Maßnahmen-Tabelle. */
        fun aus(w: Einstellwerte, frpKonten: List<String> = w.frpKonten): Massnahmenwerte = Massnahmenwerte(
            eingabeFreigabe = w.eingabeFreigabe,
            frpKonten = frpKonten,
            starkeAuthMs = w.starkeAuthStunden * STUNDE_MS,
            sperrzeitMs = w.sperrzeitSekunden * SEKUNDE_MS,
            dnsHost = w.dnsHost,
            organisationsname = w.organisationsname,
            sperrbildschirmText = w.sperrbildschirmText,
            komplexitaet = when (w.komplexitaet) {
                Komplexitaet.NIEDRIG -> DevicePolicyManager.PASSWORD_COMPLEXITY_LOW
                Komplexitaet.MITTEL -> DevicePolicyManager.PASSWORD_COMPLEXITY_MEDIUM
                Komplexitaet.HOCH -> DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH
            },
            update = Updatevorgabe(
                SystemUpdatePolicy.TYPE_INSTALL_WINDOWED,
                w.updatefenster.startMinute,
                w.updatefenster.endeMinute,
            ),
        )
    }
}

/** Vorgaben wie Warden (`WardenSettings`): starke Authentifizierung 4 h, Sperre nach 60 s, Updates 02:00–04:00. */
private const val STARKE_AUTH_MS: Long = 4 * 3_600_000L
private const val SPERRZEIT_MS: Long = 60_000L
private const val FENSTER_START: Int = 120
private const val FENSTER_ENDE: Int = 240
private const val STUNDE_MS: Long = 3_600_000L
private const val SEKUNDE_MS: Long = 1_000L

/**
 * Port: kleine Merkliste von `:geraet` (`:daten/Merkerliste`, verdrahtet in `:app`): Katalog-IDs, deren „an“ es
 * **nur** als Vigil-Wunsch gibt – die App-Logik-IDs (Wächter, Automaten; ihr Ist ist dieser Merker, die Laufzeit
 * richtet sich ab M4/M5 danach) und `auto_time`/`auto_time_zone` auf API 35 (dort kennt Android kein
 * „nicht gesteuert“). [lesen] wirft, wenn die Datei unlesbar ist (dann ist das Rücklesen `null`).
 */
interface Geraetemerker {
    fun lesen(): Set<String>

    fun schreiben(merker: Set<String>): Result<Unit>
}

/**
 * Beobachtung eines erfolgreichen Strict-DNS-Setzens (DNS-Wächter #68): [host] ist der gesetzte Anbieter,
 * [vorherModus]/[vorherHost] der Zustand davor (exaktes Zurücksetzen; `PRIVATE_DNS_MODE_OFF` kann die DPM-API
 * nicht setzen – dafür gilt „opportunistisch“ als früherer Zustand, wie beim Ausschalten der Richtlinie).
 */
data class DnsBeobachtung(val host: String, val vorherModus: Int, val vorherHost: String?)

/**
 * Format und Frische des DNS-Rollback-Merkers (#68), gemeinsam für Schreiber ([Dnswaechter] in `:laufzeit`) und
 * Guard ([Massnahmentabelle]): `dns_rollback:<host>:<laufMs>:<wandMs>:<boot>[:<netz>]`.
 *
 * **Netzspezifisch (P-06/W-06):** Ein Fremdnetz, das den Port 853 sperrt, löst das Zurücksetzen aus – die Sperre gegen
 * ein erneutes Setzen soll aber nur in **diesem** Netz gelten, nicht 24 h lang überall. [netz] ist die Kennung des
 * Netzes, in dem zurückgesetzt wurde ([DpmZugriff.netzKennung]); trägt der Merker eine und hat das aktuelle Netz eine
 * andere, ist der Guard nicht fristnah (strenges DNS wird im anderen Netz wieder gesetzt). Unbekannte Kennung auf
 * einer Seite ⇒ wie bisher (fail-safe, Guard gilt).
 *
 * Die Laufuhr (`elapsedRealtime`) ist nicht verstellbar, **beginnt aber bei jedem Boot bei 0** – ein Vergleich mit
 * einem Wert aus dem früheren Boot ist negativ oder bedeutungslos. Daher zusätzlich Wanduhr und Boot-Zähler.
 * Abwärtskompatibel: ältere Einträge `dns_rollback:<host>:<laufMs>` haben nur den Laufwert.
 */
object DnsRollbackMerker {
    /** „Jetzt“ auf beiden Uhren und der Boot-Zähler (−1 = unbekannt). */
    data class Jetzt(val laufMs: Long, val wandMs: Long, val boot: Long, val netz: String? = null)

    /** Merker-Eintrag für [host]; [boot] −1 = unbekannt, [netz] `null`/leer = Kennung unbekannt (kein Feld). */
    fun eintrag(host: String, laufMs: Long, wandMs: Long, boot: Long, netz: String? = null): String =
        "${Massnahmentabelle.DNS_ROLLBACK_PREFIX}$host:$laufMs:$wandMs:$boot" +
            (netz?.takeIf { it.isNotEmpty() && ':' !in it }?.let { ":$it" }.orEmpty())

    /**
     * Sperrt [eintrag] ein erneutes Setzen von [host] (jetzt = [jetzt], Frist [fristMs])?
     *
     * * Beweisbar abgelaufen: Laufdifferenz ≥ Frist (auch nach einem Neustart vergeht mindestens so viel Zeit,
     *   wie die neue Laufzeit seit dem Boot beträgt) ⇒ nicht fristnah, unabhängig von der Wanduhr.
     * * Derselbe Boot (Boot-Zähler gleich): die Laufuhr entscheidet; eine Wanduhrverstellung wirkt nicht.
     * * Anderer Boot (Zähler verschieden): die Laufuhr ist wertlos, die Wanduhr entscheidet; liegt der Merker
     *   in der Wanduhr-Zukunft (Uhr zurückgestellt), bleibt der Guard aktiv.
     * * Boot-Zähler unbekannt: fristnah, wenn **eine** der Uhren das sagt (fail-safe).
     * * Altformat ohne Wanduhr: nur die Laufuhr; eine negative Differenz (anderer Boot, nicht prüfbar) gilt als
     *   abgelaufen – der Guard ist ohnehin begrenzt (ein erneutes Setzen wird vom Wächter erneut zurückgesetzt,
     *   dabei entsteht ein Merker im neuen Format).
     * Unlesbarer Laufwert ⇒ nicht fristnah. Anderes Netz (beide Kennungen bekannt und verschieden) ⇒ nicht fristnah.
     */
    fun fristnah(eintrag: String, host: String, jetzt: Jetzt, fristMs: Long): Boolean {
        val gelesen = lesen(eintrag, host) ?: return false
        val dLauf = jetzt.laufMs - gelesen.laufMs
        val laufFrisch = dLauf in 0 until fristMs
        return when {
            dLauf >= fristMs -> false
            anderesNetz(gelesen, jetzt) -> false
            gelesen.wandMs == null -> laufFrisch
            else -> wanduhrBewertung(gelesen, jetzt, fristMs, laufFrisch)
        }
    }

    /** Gelesene Merker-Felder: Wanduhr (`null` = Altformat/unlesbar), Boot-Zähler und Netz (`null` = unbekannt). */
    private class Gelesen(val laufMs: Long, val wandMs: Long?, val boot: Long?, val netz: String?)

    private fun anderesNetz(g: Gelesen, jetzt: Jetzt): Boolean =
        g.netz != null && jetzt.netz != null && g.netz != jetzt.netz

    /** Zerlegt [eintrag]; `null`, wenn er nicht zu [host] gehört oder der Laufwert unlesbar ist. */
    private fun lesen(eintrag: String, host: String): Gelesen? {
        val teile = eintrag
            .takeIf { it.startsWith(Massnahmentabelle.DNS_ROLLBACK_PREFIX) }
            ?.removePrefix(Massnahmentabelle.DNS_ROLLBACK_PREFIX)
            ?.split(':')
            ?.takeIf { it[0] == host }
        return teile?.getOrNull(FELD_LAUF)?.toLongOrNull()?.let { lauf ->
            Gelesen(
                laufMs = lauf,
                wandMs = teile.getOrNull(FELD_WAND)?.toLongOrNull()?.takeIf { it > 0 },
                boot = teile.getOrNull(FELD_BOOT)?.toLongOrNull()?.takeIf { it >= 0 },
                netz = teile.getOrNull(FELD_NETZ)?.takeIf { it.isNotEmpty() },
            )
        }
    }

    /** Bewertung eines Merkers mit Wanduhr (nicht beweisbar abgelaufen): Boot-Zähler, sonst eine der Uhren. */
    private fun wanduhrBewertung(g: Gelesen, jetzt: Jetzt, fristMs: Long, laufFrisch: Boolean): Boolean {
        val wandFrisch = jetzt.wandMs - requireNotNull(g.wandMs) < fristMs
        val bootBekannt = g.boot != null && jetzt.boot >= 0
        return when {
            bootBekannt && g.boot == jetzt.boot -> true
            bootBekannt -> wandFrisch
            else -> laufFrisch || wandFrisch
        }
    }

    private const val FELD_LAUF = 1
    private const val FELD_WAND = 2
    private const val FELD_BOOT = 3
    private const val FELD_NETZ = 4
}

/** Eine Maßnahme mit Geräteprüfung: [unterstuetzt] = auf diesem Gerät wirksam (Hardware, Plattform). */
interface Geraetemassnahme : Massnahme {
    fun unterstuetzt(): Boolean
}

/**
 * Die Maßnahmen-Tabelle (Plan §4.1, §6.4 Regel 4): **genau eine Maßnahme je Katalog-ID**, 64 Einträge (25
 * Nutzerrestriktionen, 6 Keyguard-Bits, 24 DPM-Methoden, 9 App-Logik). Für jede ID gilt: `an` = Verschärfung.
 *
 * Vertrag je Maßnahme: [Massnahme.setzen] führt nur den Systemaufruf aus (keine eigene Prüfung des Ergebnisses –
 * das **Rücklesen macht der Änderungspfad** mit [Massnahme.ist]); [Massnahme.ist] liest den Ist frisch vom System,
 * `null` = nicht lesbar (wirft nie). Nicht unterstützte IDs ([Geraetemassnahme.unterstuetzt]) setzt der Pfad nicht.
 *
 * **Genaue Werte (E-43, ab M3 Dl. 2):** `strong_auth_timeout`, `max_time_to_lock`, `required_password_complexity`,
 * `system_updates`, `private_dns_enforced` und `accessibility_ime_allowlist` gelten nur als „an“, wenn das Gerät
 * **genau** den eingestellten Wert ([Massnahmenwerte]) zurückliefert; ein anderer Wert ist „aus“ (Abweichung, der
 * Soll-Abgleich setzt ihn neu).
 *
 * **Anzeige auf dem Sperrbildschirm (0.9.7, Offen 22):** `organization_name` und `lockscreen_info` sind ebenfalls
 * wertabhängig, aber **kein Schutz**: Der Ist ist „Wunsch gemerkt **und** Gerät hat genau den Soll-Wert“. Den Wunsch
 * trägt der [Geraetemerker] (wie `auto_time` auf API 35) – ohne ihn wäre bei leerem Soll-Wert (= Systemstandard)
 * jedes unberührte Gerät „an“ (die Übernahme [Auftrag.Uebernahme] nähme beide IDs ungefragt ins Soll). Ein Merker
 * zuerst beim Einschalten, zuletzt beim Ausschalten; ausgeschaltet setzt die Maßnahme den Systemstandard zurück.
 * Leer und `null` sind am Gerät dasselbe (Android liefert für „nicht gesetzt“ je nach Version beides).
 *
 * **Rücklesen asynchron (`dhcp_hostname`, API 35):** Android liefert den Wert nur über einen Rückruf
 * (`querySendDhcpHostnameRestriction`). Vertrag in Vigil: **Rücklesen nach dem Rückruf, höchstens
 * [DHCP_WARTEN_MS]**, nie auf dem Hauptfaden; kommt keine Antwort, ist der Ist `null` = „ungeprüft“ (der Pfad
 * meldet `UNLESBAR`, der Soll bleibt offen, der Abgleich versucht es später erneut). Kein Merker als Ersatz –
 * Warden zeigte so „aktiv“, ohne es gelesen zu haben (O-05).
 *
 * **Feature-Recherche 16.10.2026 (N2–N21):** alle zehn neuen IDs lesen ihren Ist vom Gerät, nie über den
 * Schreiberfolg. Zusammengesetzt sind `content_capture_disabled` (N6: `no_content_capture` **und**
 * `no_assist_content`, beide ab minSdk 35 vorhanden – „an“ verlangt beide) und `nearfield_radio_disabled` (N7, siehe
 * [nahfeld]). `backup_service_disabled` (N21) ist „an“, wenn `isBackupServiceEnabled` gelesen `false` liefert –
 * auch ohne Zutun von Vigil (bei einem Device Owner ist Backup Standard aus); nicht lesbar ⇒ `null`. „Aus“ gibt den
 * Dienst frei (`setBackupServiceEnabled(true)`), einen Zustand „nicht gesteuert“ kennt die API nicht.
 */
class Massnahmentabelle(
    private val z: DpmZugriff,
    private val werte: () -> Massnahmenwerte,
    private val merker: Geraetemerker,
    /** Arm des DNS-Wächters #68 nach erfolgreichem Setzen (verdrahtet in `:app/Dienste`). */
    private val dnsBeobachten: (DnsBeobachtung) -> Unit = {},
    /**
     * Laufuhr (`elapsedRealtime`) für die Frische des Rollback-Merkers. N3: die Wanduhr ist verstellbar –
     * vorwärts gestellt umgeht sie den 24-h-Schleifenschutz. Tests ohne Uhr: Standard `SystemClock`.
     */
    private val laufMs: () -> Long = { SystemClock.elapsedRealtime() },
    /**
     * Wanduhr für den Guard **über einen Neustart hinweg**: die Laufuhr beginnt bei jedem Boot neu, ein Merker
     * aus dem früheren Boot ist auf ihr nicht vergleichbar ([DnsRollbackMerker.fristnah]). Nur Ergänzung zur Laufuhr.
     */
    private val wandMs: () -> Long = { System.currentTimeMillis() },
    /** Boot-Zähler (`Settings.Global.BOOT_COUNT`, −1 = unbekannt): erkennt „derselbe Boot“ sicher. */
    private val bootZaehler: () -> Long = { z.bootZaehler() },
) : Massnahmen {
    /** Restriktionsschlüssel → Katalog-ID (E-65), gefüllt beim Aufbau der [liste]. */
    private val restriktionen = mutableMapOf(
        UserManager.DISALLOW_CONFIG_LOCATION to KatalogId("location_enforce"),
        // P-05: die Sperre der Private-DNS-Einstellung gehört zu `private_dns_enforced` (zweiteilige Maßnahme).
        UserManager.DISALLOW_CONFIG_PRIVATE_DNS to KatalogId("private_dns_enforced"),
    )

    private val liste: List<Geraetemassnahme> = listOf(
        // Nutzerrestriktionen (25)
        restriktion("usb_file_transfer", UserManager.DISALLOW_USB_FILE_TRANSFER),
        restriktion("unknown_sources", UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES),
        restriktion("credentials", UserManager.DISALLOW_CONFIG_CREDENTIALS),
        restriktion("bluetooth_sharing", UserManager.DISALLOW_BLUETOOTH_SHARING, PackageManager.FEATURE_BLUETOOTH),
        // C-06: `add_user` sperrt zugleich die Profiltypen (privater Bereich, Klon, verwaltetes Profil) – keine neue
        // Katalog-ID (E-10: Experten genau 20), die Maßnahme ist zusammengesetzt; „an“ verlangt alle vier Schlüssel.
        restriktion("add_user", UserManager.DISALLOW_ADD_USER, zusatz = PROFIL_RESTRIKTIONEN),
        restriktion("content_suggestions", UserManager.DISALLOW_CONTENT_SUGGESTIONS),
        restriktion("debugging", UserManager.DISALLOW_DEBUGGING_FEATURES),
        restriktion("factory_reset", UserManager.DISALLOW_FACTORY_RESET),
        restriktion("cellular_2g", UserManager.DISALLOW_CELLULAR_2G, PackageManager.FEATURE_TELEPHONY),
        restriktion("usb_otg", UserManager.DISALLOW_MOUNT_PHYSICAL_MEDIA),
        restriktion("safe_boot", UserManager.DISALLOW_SAFE_BOOT),
        restriktion("wifi_state", UserManager.DISALLOW_CHANGE_WIFI_STATE, PackageManager.FEATURE_WIFI),
        restriktion("bluetooth", UserManager.DISALLOW_BLUETOOTH, PackageManager.FEATURE_BLUETOOTH),
        // V-04: erst ab API 36 wirksam (Weiche in AndroidDpmZugriff), sonst wirkungslose Restriktion.
        restriktion("thread_network", threadNetzwerkSchluessel(), unterstuetzt = z::threadNetzwerkUnterstuetzt),
        restriktion("install_apps", UserManager.DISALLOW_INSTALL_APPS),
        restriktion("uninstall_apps", UserManager.DISALLOW_UNINSTALL_APPS),
        restriktion("apps_control", UserManager.DISALLOW_APPS_CONTROL),
        restriktion("config_date_time", UserManager.DISALLOW_CONFIG_DATE_TIME),
        // N2 (API 34): sperrt nur die Einstellungen/Rollen-Oberfläche – der Kiosk-Startbildschirm setzt seine Vorgabe
        // über die DPM-API `addPersistentPreferredActivity` (Device Owner), die die Restriktion nicht prüft.
        restriktion("default_apps_locked", UserManager.DISALLOW_CONFIG_DEFAULT_APPS),
        // N3: ab API 31 beendet das Setzen ein laufendes, vom Nutzer eingerichtetes VPN (Hinweis im Richtlinientext).
        restriktion("vpn_config_locked", UserManager.DISALLOW_CONFIG_VPN),
        // N6: Inhaltserfassung (KI) und Assist-Inhalt; beide ab minSdk 35 vorhanden, „an“ verlangt beide Schlüssel.
        restriktion(
            "content_capture_disabled",
            UserManager.DISALLOW_CONTENT_CAPTURE,
            zusatz = listOf(UserManager.DISALLOW_ASSIST_CONTENT),
        ),
        nahfeld("nearfield_radio_disabled"),
        restriktion("add_wifi_config_locked", UserManager.DISALLOW_ADD_WIFI_CONFIG, PackageManager.FEATURE_WIFI),
        restriktion("network_reset_locked", UserManager.DISALLOW_NETWORK_RESET),
        // N10: nur mit eUICC sinnvoll (sperrt den eSIM-Download) – ohne eSIM-Hardware „nicht unterstützt“.
        restriktion(
            "sim_globally_locked",
            UserManager.DISALLOW_SIM_GLOBALLY,
            PackageManager.FEATURE_TELEPHONY_EUICC,
        ),
        // Keyguard-Bits (6; ihre Bits überschneiden sich nicht – Test KEYGUARD_BITS)
        keyguard("keyguard_hide_notifications"),
        keyguard("biometric_lockdown"),
        keyguard("keyguard_disable_secure_camera"),
        keyguard("keyguard_disable_shortcuts"),
        keyguard("trust_agents_disabled"),
        keyguard("keyguard_secure_notifications_disabled"),
        // DPM-Methoden (24)
        dpm("security_logging", z::sicherheitsprotokoll, z::sicherheitsprotokollSetzen),
        dpm("dhcp_hostname", { dhcpIst() }, { an -> z.dhcpSetzen(if (an) DHCP_BEIDE else 0) }, WLAN),
        dpm("nearby_streaming", z::nearbyGesperrt, z::nearbySetzen),
        dpm("frp_policy", { frpIst() }, { an -> frpSetzen(an) }, unterstuetzt = z::frpUnterstuetzt),
        dpm("accessibility_ime_allowlist", { eingabeIst() }, { an -> eingabeSetzen(an) }),
        dpm("system_updates", { updateIst() }, { an -> z.updatevorgabeSetzen(if (an) werte().update else null) }),
        dpm("self_protection", z::selbstschutz, z::selbstschutzSetzen),
        dpm(
            "wifi_min_security",
            { z.wlanMindeststufe() >= DevicePolicyManager.WIFI_SECURITY_PERSONAL },
            { an -> z.wlanMindeststufeSetzen(if (an) PERSONAL else DevicePolicyManager.WIFI_SECURITY_OPEN) },
            WLAN,
        ),
        dpm(
            "strong_auth_timeout",
            { z.starkeAuthMs() == werte().starkeAuthMs },
            { an -> z.starkeAuthMsSetzen(if (an) werte().starkeAuthMs else 0L) },
        ),
        dpm("camera_dpm", z::kameraAus, z::kameraAusSetzen),
        // N5: Screenshots/Bildschirmaufnahme geräteweit (Device Owner = alle Nutzer).
        dpm("screen_capture_disabled", z::bildschirmaufnahmeAus, z::bildschirmaufnahmeAusSetzen),
        // N21: Ist = gelesen `isBackupServiceEnabled == false`; nicht lesbar ⇒ null (fail-closed).
        dpm("backup_service_disabled", { z.backupDienst()?.not() }, { an -> z.backupDienstSetzen(!an) }),
        dpm(
            "max_time_to_lock",
            { z.sperrzeitMs() == werte().sperrzeitMs },
            { an -> z.sperrzeitMsSetzen(if (an) werte().sperrzeitMs else 0L) },
        ),
        dpm("usb_data_signaling", { !z.usbDatenAn() }, { an -> usbSetzen(an) }, unterstuetzt = z::usbAbschaltbar),
        dpm("private_dns_enforced", { dnsIst() }, ::dnsSetzen),
        // 0.9.7 (Offen 22): Anzeige auf dem Sperrbildschirm – Wunsch im Merker + genau der Soll-Wert am Gerät.
        dpm(
            "organization_name",
            ::organisationsnameIst,
            { an -> anzeigeSetzen(ORGANISATIONSNAME, an, werte().organisationsname, z::organisationsnameSetzen) },
        ),
        dpm(
            "lockscreen_info",
            {
                SPERRBILDSCHIRM_INFO in merker.lesen() &&
                    z.sperrbildschirmText().orEmpty() == werte().sperrbildschirmText
            },
            { an ->
                anzeigeSetzen(SPERRBILDSCHIRM_INFO, an, werte().sperrbildschirmText, z::sperrbildschirmTextSetzen)
            },
        ),
        dpm("location_enforce", { standortIst() }, { an -> standortSetzen(an) }),
        dpm(
            "required_password_complexity",
            { z.komplexitaet() == werte().komplexitaet },
            { an -> z.komplexitaetSetzen(if (an) werte().komplexitaet else KEINE_KOMPLEXITAET) },
        ),
        dpm("auto_time", { AUTO_TIME in merker.lesen() && z.autoZeitDurchgesetzt() }, { an -> autoZeitSetzen(an) }),
        // V-07: eigene ID für die Zeitzone (schwächer als die Zeit); Merker wie auto_time auf API 35.
        dpm(
            "auto_time_zone",
            { AUTO_TIME_ZONE in merker.lesen() && z.autoZeitzoneDurchgesetzt() },
            { an -> autoZeitzoneSetzen(an) },
        ),
        dpm(
            "permission_policy_auto_deny",
            { z.berechtigungsRichtlinie() == DevicePolicyManager.PERMISSION_POLICY_AUTO_DENY },
            { an -> z.berechtigungsRichtlinieSetzen(if (an) AUTO_DENY else NACHFRAGEN) },
        ),
        dpm("network_logging", z::netzprotokoll, z::netzprotokollSetzen),
        // V-06: App Functions (Cross-App-Orchestrierung) erst ab API 36 steuerbar.
        dpm(
            "app_functions",
            z::appFunktionenGesperrt,
            z::appFunktionenSetzen,
            unterstuetzt = z::appFunktionenUnterstuetzt,
        ),
        // App-Logik (9): Ist = Gerätemerker; Wirkung durch Wächter/Automaten ab M4/M5
        appLogik("usb_autolock_on_screen_off"),
        appLogik("failed_attempts_guard"),
        appLogik("lockscreen_lockdown"),
        appLogik("app_allowlist_suspension"),
        appLogik("user_ca_watch"),
        appLogik("permission_guard"),
        appLogik("inactivity_reboot"),
        appLogik("forensik_schutz"),
        appLogik("daily_reboot"),
    )

    private val nachId: Map<KatalogId, Geraetemassnahme> = liste.associateBy { it.id }

    override fun alle(): List<Geraetemassnahme> = liste

    fun finde(id: KatalogId): Geraetemassnahme? = nachId[id]

    /**
     * E-65: zu einem Restriktionsschlüssel (`no_…`, Sicherheitsprotokoll `USER_RESTRICTION_REMOVED`) die Katalog-ID,
     * die ihn setzt; `null` = Vigil setzt diese Restriktion nie.
     */
    fun idFuerRestriktion(schluessel: String): KatalogId? = restriktionen[schluessel]

    /**
     * C-01: „an“ = FRP aktiv **und** genau die eingestellten Konto-IDs (E-43, wie die übrigen wertabhängigen IDs).
     * Eine geänderte Kontenliste ist damit eine Abweichung ⇒ der Planer sieht „Gerät nötig“ und setzt neu.
     */
    private fun frpIst(): Boolean = z.frpAn() && z.frpKonten().toSet() == werte().frpKonten.toSet()

    /**
     * Ohne Konto-ID nie einschalten: eine Richtlinie mit leerer Kontenliste ist laut Javadoc undefiniert (und
     * schützt nicht vor einem fremden Konto). Das Profil lässt `frp_policy` dann ohnehin aus (Planung).
     */
    private fun frpSetzen(an: Boolean) {
        val konten = werte().frpKonten
        check(!an || konten.isNotEmpty()) { "FRP ohne Konto-ID nicht setzbar" }
        z.frpSetzen(an, konten)
    }

    private fun dhcpIst(): Boolean? = z.dhcpLesen(DHCP_WARTEN_MS)?.let { (it and DHCP_BEIDE) == DHCP_BEIDE }

    /**
     * Genau die Freigabe aus den Werten (E-43): beide Listen gesetzt, jede gleich ihrer eingestellten Menge
     * (C-10: Bedienungshilfen und Tastaturen getrennt).
     */
    private fun eingabeIst(): Boolean {
        val l = z.eingabelisten()
        val w = werte()
        return l.bedienungshilfen?.toSet() == w.bedienungshilfen && l.tastaturen?.toSet() == w.tastaturen
    }

    /**
     * Beide Listen oder keine: Lehnt Android eine ab, kehrt **der exakte Vorzustand** zurück (C-02) – nie `null`
     * („alles erlaubt“), sonst höbe ein abgelehntes Setzen eine zuvor strengere Liste still auf. Der Vorzustand wird
     * vor dem Setzen gelesen; ist er nicht lesbar, wird nichts geändert (die Ausnahme macht das Setzen zum Fehler).
     * Ausschalten (`an = false`) ist die bestellte Lockerung: beide Listen `null`.
     */
    private fun eingabeSetzen(an: Boolean) {
        if (!an) {
            z.eingabelistenSetzen(null, null)
            return
        }
        val vorher = z.eingabelisten()
        val w = werte()
        if (!z.eingabelistenSetzen(w.bedienungshilfen.sorted(), w.tastaturen.sorted())) {
            val zurueck = runCatching {
                z.eingabelistenSetzen(vorher.bedienungshilfen, vorher.tastaturen)
            }.getOrDefault(false)
            val stand = if (zurueck) "Vorzustand wiederhergestellt" else "Vorzustand nicht wiederherstellbar"
            error("Android lehnt die Eingabeliste ab – eine aktive Dritt-Tastatur fehlt darin ($stand)")
        }
    }

    /** Genau die eingestellte Vorgabe (Typ und Fenster, E-43). */
    private fun updateIst(): Boolean = z.updatevorgabe() == werte().update

    private fun usbSetzen(an: Boolean) {
        if (an && !z.usbAbschaltbar()) throw UnsupportedOperationException("USB-Datenleitung nicht abschaltbar")
        z.usbDatenSetzen(!an)
    }

    /**
     * P-05: „an“ = strenger Anbieter genau wie eingestellt **und** die Einstellung „Privates DNS“ für den Nutzer
     * gesperrt (`DISALLOW_CONFIG_PRIVATE_DNS`) – ohne die Sperre stellt die Settings-Oberfläche das DNS auf „Aus“.
     */
    private fun dnsIst(): Boolean =
        z.dnsModus() == DNS_HOST && z.dnsHost() == werte().dnsHost &&
            UserManager.DISALLOW_CONFIG_PRIVATE_DNS in z.restriktionen()

    /**
     * #68 Prüfmechanismus: Beim Einschalten erst der Rollback-Guard – ein Anbieter, den der DNS-Wächter fristnah
     * automatisch zurückgesetzt hat, wird nicht erneut gesetzt, sonst kämpften Soll-Abgleich und Wächter
     * gegeneinander. Dann der blockierende Verbindungstest der DPM-API selbst (`setGlobalPrivateDnsModeSpecifiedHost`
     * prüft den Resolver; Code ≠ NO_ERROR ⇒ nichts gesetzt). Nach erfolgreichem Setzen armiert der DNS-Wächter
     * die Beobachtung ([dnsBeobachten]).
     */
    private fun dnsSetzen(an: Boolean) {
        check(!z.hauptfaden()) { "Privates DNS nie auf dem Hauptfaden (@WorkerThread)" }
        if (!an) {
            // P-05: erst die Sperre lösen, dann den Modus – ein Abbruch dazwischen lässt nie „gesperrt“ zurück.
            z.restriktionSetzen(UserManager.DISALLOW_CONFIG_PRIVATE_DNS, false)
            val code = z.dnsOpportunistisch()
            check(code == DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR) { "Privates DNS nicht übernommen (Code $code)" }
            return
        }
        val host = werte().dnsHost
        check(!dnsZuletztZurueckgesetzt(host)) {
            "Privates DNS $host zuletzt automatisch zurückgesetzt (Netz nicht validiert) – anderer Anbieter oder später"
        }
        val vorherModus = z.dnsModus()
        val vorherHost = z.dnsHost()
        val code = z.dnsHostSetzen(host)
        check(code == DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR) { "Privates DNS nicht übernommen (Code $code)" }
        dnsBeobachten(DnsBeobachtung(host, vorherModus, vorherHost))
        // P-05: Sperre erst nach dem erfolgreichen Setzen (und nach dem Armen des Wächters); scheitert sie, ist der
        // Ist „aus“ (Sperre fehlt) und der Abgleich versucht es erneut – der Anbieter bleibt solange gesetzt.
        z.restriktionSetzen(UserManager.DISALLOW_CONFIG_PRIVATE_DNS, true)
    }

    /**
     * Frischer Rollback-Merker (`dns_rollback:<host>:<laufMs>[:<wandMs>:<boot>]`) für [host]; unlesbarer Merker
     * zählt nicht. N3: primär auf der **Laufuhr** (monoton, nicht verstellbar) – eine verstellte Wanduhr umginge
     * den 24-h-Guard. Die Laufuhr beginnt aber bei jedem Neustart neu; deshalb trägt der Merker zusätzlich Wanduhr
     * und Boot-Zähler, und [DnsRollbackMerker.fristnah] entscheidet **fail-safe** (im Zweifel Guard aktiv).
     * Ältere Merker (nur Laufwert; Wanduhr-Werte noch älter) gelten, wenn nicht fristnah auf der Laufuhr, als
     * abgelaufen.
     */
    private fun dnsZuletztZurueckgesetzt(host: String): Boolean {
        val eintraege = runCatching { merker.lesen() }.getOrDefault(emptySet())
        val jetzt = DnsRollbackMerker.Jetzt(
            laufMs(),
            runCatching(wandMs).getOrDefault(0L),
            runCatching(bootZaehler).getOrDefault(-1L),
            runCatching(z::netzKennung).getOrNull(),
        )
        return eintraege.any { DnsRollbackMerker.fristnah(it, host, jetzt, DNS_ROLLBACK_FRIST_MS) }
    }

    /** Durchgesetzt = Standort aus **und** Standort-Einstellungen gesperrt. */
    private fun standortIst(): Boolean =
        UserManager.DISALLOW_CONFIG_LOCATION in z.restriktionen() && !z.standortAn()

    /** Aus = nur die Sperre weg; den Standort schaltet der Nutzer selbst wieder ein (Warden O-05). */
    private fun standortSetzen(an: Boolean) {
        if (an) z.standortSetzen(false)
        z.restriktionSetzen(UserManager.DISALLOW_CONFIG_LOCATION, an)
    }

    /** Merker zuerst beim Einschalten, zuletzt beim Ausschalten: ein Abbruch lässt nie „an“ ohne Wunsch stehen. */
    private fun autoZeitSetzen(an: Boolean) {
        if (an) merkerSetzen(AUTO_TIME, true)
        z.autoZeitSetzen(an)
        if (!an) merkerSetzen(AUTO_TIME, false)
    }

    /** Wie [autoZeitSetzen], für die eigene Zeitzonen-Richtlinie (V-07). */
    private fun autoZeitzoneSetzen(an: Boolean) {
        if (an) merkerSetzen(AUTO_TIME_ZONE, true)
        z.autoZeitzoneSetzen(an)
        if (!an) merkerSetzen(AUTO_TIME_ZONE, false)
    }

    /**
     * Anzeigetext setzen (`organization_name`, `lockscreen_info`): an ⇒ erst der Merker, dann der Soll-Wert (leer ⇒
     * `null` = Systemstandard); aus ⇒ erst Systemstandard, dann fällt der Merker. Ein Abbruch dazwischen lässt nie „an“
     * ohne Wunsch stehen. Der Text selbst steht in keiner Meldung (Nutzerdaten).
     */
    private fun anzeigeSetzen(id: String, an: Boolean, wert: String, setzen: (String?) -> Unit) {
        if (an) merkerSetzen(id, true)
        setzen(if (an) wert.ifEmpty { null } else null)
        if (!an) merkerSetzen(id, false)
    }

    /**
     * Ist von `organization_name`: Wunsch gemerkt und das Gerät hat genau den Soll-Wert. BF-02: Android gibt den Namen
     * dem Device Owner teils nicht zurück (`getOrganizationName` wirft `SecurityException`, nur Profile Owner). Dann
     * gilt die Maßnahme als bestätigt über den Schreiberfolg und den Merker – sonst bliebe der Soll dauerhaft offen.
     */
    private fun organisationsnameIst(): Boolean {
        if (ORGANISATIONSNAME !in merker.lesen()) return false
        return try {
            z.organisationsname().orEmpty() == werte().organisationsname
        } catch (_: SecurityException) {
            true
        }
    }

    private fun merkerSetzen(id: String, an: Boolean) {
        val alt = merker.lesen()
        merker.schreiben(if (an) alt + id else alt - id).getOrThrow()
    }

    private fun restriktion(
        id: String,
        schluessel: String,
        funktion: String? = null,
        unterstuetzt: () -> Boolean = { true },
        zusatz: List<String> = emptyList(),
    ) = Eintrag(
        KatalogId(id).also { katalogId ->
            restriktionen[schluessel] = katalogId
            zusatz.forEach { restriktionen[it] = katalogId }
        },
        Wirkungsart.RESTRIKTION,
        lesen = {
            val gesetzt = z.restriktionen()
            schluessel in gesetzt && zusatz.all { it in gesetzt }
        },
        // Zusatzschlüssel zuerst: bricht das Setzen ab, steht der Hauptschlüssel nicht „an“ ohne die Profil-Sperren.
        schreiben = { an ->
            zusatz.forEach { z.restriktionSetzen(it, an) }
            z.restriktionSetzen(schluessel, an)
        },
        unterstuetztWenn = { (funktion == null || z.hatFunktion(funktion)) && unterstuetzt() },
    )

    /**
     * N7 Nahfeld-Funk: `no_wifi_direct` (API 33) und `no_ultra_wideband_radio` (API 34) sind der **Kern** – „an“ heißt,
     * beide sind am Gerät zurückgelesen gesetzt. NFC (`no_near_field_communication_radio`, API 35) ist `@FlaggedApi`
     * (`enable_nfc_user_restriction`) und deshalb nur als Zeichenkette geführt: Android nimmt den Schlüssel nur an, wo
     * das Flag aktiv ist; sonst verwirft der DPM ihn still oder wirft. Das darf die ID nicht blockieren: Beim
     * Einschalten wird NFC **zuerst** und fehlertolerant gesetzt, der Ist zählt nur den Kern. Hat das Gerät NFC
     * angenommen, steht der Schlüssel in den gelesenen Restriktionen (Anzeige/E-65 über [idFuerRestriktion]); ein
     * fremdes Entfernen allein von NFC ist keine Abweichung der ID, das Sicherheitsprotokoll meldet es aber
     * (`USER_RESTRICTION_REMOVED`, E-65). Beim Ausschalten fällt NFC nur, wenn es gelesen gesetzt ist (oder unlesbar)
     * – ein Fehler dabei ist dann ein Fehler des Setzens, nie ein stilles „aus“.
     */
    private fun nahfeld(id: String) = Eintrag(
        KatalogId(id).also { katalogId -> (NAHFELD_KERN + NFC_RESTRIKTION).forEach { restriktionen[it] = katalogId } },
        Wirkungsart.RESTRIKTION,
        lesen = { z.restriktionen().containsAll(NAHFELD_KERN) },
        schreiben = { an ->
            if (an) {
                runCatching { z.restriktionSetzen(NFC_RESTRIKTION, true) }
                NAHFELD_KERN.forEach { z.restriktionSetzen(it, true) }
            } else {
                NAHFELD_KERN.forEach { z.restriktionSetzen(it, false) }
                val gesetzt = runCatching { NFC_RESTRIKTION in z.restriktionen() }.getOrDefault(true)
                if (gesetzt) z.restriktionSetzen(NFC_RESTRIKTION, false)
            }
        },
    )

    private fun keyguard(id: String, bit: Int = KEYGUARD_BITS.getValue(id)) = Eintrag(
        KatalogId(id),
        Wirkungsart.KEYGUARD_BIT,
        lesen = { (z.keyguardBits() and bit) == bit },
        schreiben = { an ->
            val alt = z.keyguardBits()
            z.keyguardBitsSetzen(if (an) alt or bit else alt and bit.inv())
        },
    )

    private fun dpm(
        id: String,
        lesen: () -> Boolean?,
        schreiben: (Boolean) -> Unit,
        funktion: String? = null,
        unterstuetzt: () -> Boolean = { true },
    ) = Eintrag(
        KatalogId(id),
        Wirkungsart.DPM_METHODE,
        lesen,
        schreiben,
        unterstuetztWenn = { (funktion == null || z.hatFunktion(funktion)) && unterstuetzt() },
    )

    private fun appLogik(id: String) = Eintrag(
        KatalogId(id),
        Wirkungsart.APP_LOGIK,
        lesen = { id in merker.lesen() },
        schreiben = { an -> merkerSetzen(id, an) },
    )

    /** Eine Zeile der Tabelle. Wirft nie: Lesefehler ⇒ `null`, Setzfehler ⇒ `Result.failure`. */
    private class Eintrag(
        override val id: KatalogId,
        override val wirkung: Wirkungsart,
        private val lesen: () -> Boolean?,
        private val schreiben: (Boolean) -> Unit,
        private val unterstuetztWenn: () -> Boolean = { true },
    ) : Geraetemassnahme {
        override fun ist(): Boolean? = runCatching { lesen() }.getOrNull()

        override fun setzen(an: Boolean): Result<Unit> = runCatching { schreiben(an) }

        /** Nicht feststellbar ⇒ nicht unterstützt (kein Setzen ins Ungewisse). */
        override fun unterstuetzt(): Boolean = runCatching { unterstuetztWenn() }.getOrDefault(false)

        override fun toString(): String = "Massnahme($id, $wirkung)"
    }

    companion object {
        /** Höchste Wartezeit auf den DHCP-Rückruf (Warden O-05: 2 s). */
        const val DHCP_WARTEN_MS: Long = 2_000L

        /**
         * Merker-Präfix für automatische DNS-Rollbacks des Wächters #68 (N3): `dns_rollback:<host>:<laufMs>` (alt)
         * bzw. `dns_rollback:<host>:<laufMs>:<wandMs>:<boot>` ([DnsRollbackMerker]).
         */
        const val DNS_ROLLBACK_PREFIX: String = "dns_rollback:"

        /**
         * Merker-Präfix für die persistierte Armung des DNS-Wächters #68 (M3: `dns_arm:<host>:<vorherModus>:
         * <vorherHost>` – überdauert den Prozess, damit ein Rollback nach einem Prozesstod den Zustand vor
         * dem Setzen wiederherstellt statt auf „opportunistisch“ zu fallen).
         */
        const val DNS_ARM_PREFIX: String = "dns_arm:"

        /** Frische eines Rollback-Merkers: innerhalb dieser Frist setzt die Maßnahme den Host nicht erneut. */
        const val DNS_ROLLBACK_FRIST_MS: Long = 24 * 60 * 60 * 1_000L

        /** Hostname weder an offene noch an gesicherte Netze. */
        const val DHCP_BEIDE: Int =
            WifiManager.FLAG_SEND_DHCP_HOSTNAME_RESTRICTION_OPEN or
                WifiManager.FLAG_SEND_DHCP_HOSTNAME_RESTRICTION_SECURE

        /** Die sechs Keyguard-Bits der Tabelle (überschneidungsfrei, sonst schaltete eine ID die andere mit). */
        val KEYGUARD_BITS: Map<String, Int> = mapOf(
            "keyguard_hide_notifications" to DevicePolicyManager.KEYGUARD_DISABLE_UNREDACTED_NOTIFICATIONS,
            "biometric_lockdown" to DevicePolicyManager.KEYGUARD_DISABLE_BIOMETRICS,
            "keyguard_disable_secure_camera" to DevicePolicyManager.KEYGUARD_DISABLE_SECURE_CAMERA,
            "keyguard_disable_shortcuts" to DevicePolicyManager.KEYGUARD_DISABLE_SHORTCUTS_ALL,
            "trust_agents_disabled" to DevicePolicyManager.KEYGUARD_DISABLE_TRUST_AGENTS,
            // N11: gar keine Benachrichtigungen auf dem Sperrbildschirm (Bit 4; UNREDACTED oben ist Bit 8).
            "keyguard_secure_notifications_disabled" to DevicePolicyManager.KEYGUARD_DISABLE_SECURE_NOTIFICATIONS,
        )

        /** N7: Kern des Nahfeld-Funks – beide Schlüssel ab minSdk 35 vorhanden und nicht flag-gebunden. */
        val NAHFELD_KERN: List<String> =
            listOf(UserManager.DISALLOW_WIFI_DIRECT, UserManager.DISALLOW_ULTRA_WIDEBAND_RADIO)

        /**
         * N7: `UserManager.DISALLOW_NEAR_FIELD_COMMUNICATION_RADIO` (API 35, `@FlaggedApi`) – bewusst als Literal, die
         * Konstante ist flag-gebunden; fehlertolerant gesetzt ([nahfeld]).
         */
        const val NFC_RESTRIKTION: String = "no_near_field_communication_radio"

        /** C-06: Profiltypen, die `add_user` mitsperrt (API 26/34/35; minSdk 35, daher ohne Weiche). */
        @Suppress("DEPRECATION") // DISALLOW_ADD_MANAGED_PROFILE: in SDK 37 veraltet, bleibt Teil der C-06-Sperre
        private val PROFIL_RESTRIKTIONEN: List<String> = listOf(
            UserManager.DISALLOW_ADD_MANAGED_PROFILE,
            "no_add_clone_profile",
            UserManager.DISALLOW_ADD_PRIVATE_PROFILE,
        )

        private const val AUTO_TIME = "auto_time"
        private const val AUTO_TIME_ZONE = "auto_time_zone"
        private const val ORGANISATIONSNAME = "organization_name"
        private const val SPERRBILDSCHIRM_INFO = "lockscreen_info"

        /** `UserManager.DISALLOW_THREAD_NETWORK` – erst ab API 36 (V-04); Zugriff nur über die eine SDK-Weiche. */
        @SuppressLint("NewApi")
        private fun threadNetzwerkSchluessel(): String = UserManager.DISALLOW_THREAD_NETWORK
        private const val DNS_HOST = DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME
        private const val PERSONAL = DevicePolicyManager.WIFI_SECURITY_PERSONAL
        private const val AUTO_DENY = DevicePolicyManager.PERMISSION_POLICY_AUTO_DENY
        private const val NACHFRAGEN = DevicePolicyManager.PERMISSION_POLICY_PROMPT
        private const val KEINE_KOMPLEXITAET = DevicePolicyManager.PASSWORD_COMPLEXITY_NONE
        private const val WLAN = PackageManager.FEATURE_WIFI
    }
}
