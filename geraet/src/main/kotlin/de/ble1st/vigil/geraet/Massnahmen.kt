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
 * @property frpKonten Konto-IDs für `frp_policy` (ohne Eintrag lässt das Profil `frp_policy` aus).
 */
data class Massnahmenwerte(
    val eingabeFreigabe: Set<String> = emptySet(),
    val frpKonten: List<String> = emptyList(),
    val starkeAuthMs: Long = STARKE_AUTH_MS,
    val sperrzeitMs: Long = SPERRZEIT_MS,
    val dnsHost: String = "dns.quad9.net",
    val komplexitaet: Int = DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH,
    val update: Updatevorgabe = Updatevorgabe(SystemUpdatePolicy.TYPE_INSTALL_WINDOWED, FENSTER_START, FENSTER_ENDE),
) {
    companion object {
        /** Die Einstellungen (E-43, `:kern` [Einstellwerte]) als Werte der Maßnahmen-Tabelle. */
        fun aus(w: Einstellwerte, frpKonten: List<String> = w.frpKonten): Massnahmenwerte = Massnahmenwerte(
            eingabeFreigabe = w.eingabeFreigabe,
            frpKonten = frpKonten,
            starkeAuthMs = w.starkeAuthStunden * STUNDE_MS,
            sperrzeitMs = w.sperrzeitSekunden * SEKUNDE_MS,
            dnsHost = w.dnsHost,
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

/** Eine Maßnahme mit Geräteprüfung: [unterstuetzt] = auf diesem Gerät wirksam (Hardware, Plattform). */
interface Geraetemassnahme : Massnahme {
    fun unterstuetzt(): Boolean
}

/**
 * Die Maßnahmen-Tabelle (Plan §4.1, §6.4 Regel 4): **genau eine Maßnahme je Katalog-ID**, 51 Einträge (18
 * Nutzerrestriktionen, 4 Keyguard-Bits, 20 DPM-Methoden, 9 App-Logik). Für jede ID gilt: `an` = Verschärfung.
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
 * **Rücklesen asynchron (`dhcp_hostname`, API 35):** Android liefert den Wert nur über einen Rückruf
 * (`querySendDhcpHostnameRestriction`). Vertrag in Vigil: **Rücklesen nach dem Rückruf, höchstens
 * [DHCP_WARTEN_MS]**, nie auf dem Hauptfaden; kommt keine Antwort, ist der Ist `null` = „ungeprüft“ (der Pfad
 * meldet `UNLESBAR`, der Soll bleibt offen, der Abgleich versucht es später erneut). Kein Merker als Ersatz –
 * Warden zeigte so „aktiv“, ohne es gelesen zu haben (O-05).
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
) : Massnahmen {
    /** Restriktionsschlüssel → Katalog-ID (E-65), gefüllt beim Aufbau der [liste]. */
    private val restriktionen = mutableMapOf(UserManager.DISALLOW_CONFIG_LOCATION to KatalogId("location_enforce"))

    private val liste: List<Geraetemassnahme> = listOf(
        // Nutzerrestriktionen (18)
        restriktion("usb_file_transfer", UserManager.DISALLOW_USB_FILE_TRANSFER),
        restriktion("unknown_sources", UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES),
        restriktion("credentials", UserManager.DISALLOW_CONFIG_CREDENTIALS),
        restriktion("bluetooth_sharing", UserManager.DISALLOW_BLUETOOTH_SHARING, PackageManager.FEATURE_BLUETOOTH),
        restriktion("add_user", UserManager.DISALLOW_ADD_USER),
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
        // Keyguard-Bits (4; ihre Bits überschneiden sich nicht – Test KEYGUARD_BITS)
        keyguard("keyguard_hide_notifications"),
        keyguard("biometric_lockdown"),
        keyguard("keyguard_disable_secure_camera"),
        keyguard("keyguard_disable_shortcuts"),
        // DPM-Methoden (20)
        dpm("security_logging", z::sicherheitsprotokoll, z::sicherheitsprotokollSetzen),
        dpm("dhcp_hostname", { dhcpIst() }, { an -> z.dhcpSetzen(if (an) DHCP_BEIDE else 0) }, WLAN),
        dpm("nearby_streaming", z::nearbyGesperrt, z::nearbySetzen),
        dpm("frp_policy", z::frpAn, { an -> z.frpSetzen(an, werte().frpKonten) }, unterstuetzt = z::frpUnterstuetzt),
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
        dpm(
            "max_time_to_lock",
            { z.sperrzeitMs() == werte().sperrzeitMs },
            { an -> z.sperrzeitMsSetzen(if (an) werte().sperrzeitMs else 0L) },
        ),
        dpm("usb_data_signaling", { !z.usbDatenAn() }, { an -> usbSetzen(an) }, unterstuetzt = z::usbAbschaltbar),
        dpm("private_dns_enforced", { z.dnsModus() == DNS_HOST && z.dnsHost() == werte().dnsHost }, ::dnsSetzen),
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

    private fun dhcpIst(): Boolean? = z.dhcpLesen(DHCP_WARTEN_MS)?.let { (it and DHCP_BEIDE) == DHCP_BEIDE }

    /** Genau die Freigabe aus den Werten (E-43): beide Listen gesetzt und gleich der eingestellten Menge. */
    private fun eingabeIst(): Boolean {
        val l = z.eingabelisten()
        val soll = werte().eingabeFreigabe
        return l.bedienungshilfen?.toSet() == soll && l.tastaturen?.toSet() == soll
    }

    /** Beide Listen oder keine: Lehnt Android eine ab, wird zurückgenommen (halb gesetzt = „aktiv“ ohne Wirkung). */
    private fun eingabeSetzen(an: Boolean) {
        if (!an) {
            z.eingabelistenSetzen(null)
            return
        }
        if (!z.eingabelistenSetzen(werte().eingabeFreigabe.sorted())) {
            z.eingabelistenSetzen(null)
            error("Android lehnt die Eingabeliste ab – eine aktive Dritt-Tastatur fehlt darin")
        }
    }

    /** Genau die eingestellte Vorgabe (Typ und Fenster, E-43). */
    private fun updateIst(): Boolean = z.updatevorgabe() == werte().update

    private fun usbSetzen(an: Boolean) {
        if (an && !z.usbAbschaltbar()) throw UnsupportedOperationException("USB-Datenleitung nicht abschaltbar")
        z.usbDatenSetzen(!an)
    }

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
    }

    /**
     * Frischer Rollback-Merker (`dns_rollback:<host>:<laufMs>`) für [host]; unlesbarer Merker zählt nicht.
     * N3: auf der **Laufuhr** (monoton, nicht verstellbar) – eine verstellte Wanduhr umginge den 24-h-Guard.
     * Ältere Merker (Wanduhr-Werte) gelten als abgelaufen.
     */
    private fun dnsZuletztZurueckgesetzt(host: String): Boolean {
        val eintraege = runCatching { merker.lesen() }.getOrDefault(emptySet())
        val jetzt = laufMs()
        return eintraege.any { e ->
            val rest = e.removePrefix(DNS_ROLLBACK_PREFIX)
            e.startsWith(DNS_ROLLBACK_PREFIX) && rest.substringBefore(':') == host &&
                rest.substringAfterLast(':').toLongOrNull()?.let { jetzt - it in 0 until DNS_ROLLBACK_FRIST_MS } == true
        }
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

    private fun merkerSetzen(id: String, an: Boolean) {
        val alt = merker.lesen()
        merker.schreiben(if (an) alt + id else alt - id).getOrThrow()
    }

    private fun restriktion(
        id: String,
        schluessel: String,
        funktion: String? = null,
        unterstuetzt: () -> Boolean = { true },
    ) = Eintrag(
        KatalogId(id).also { restriktionen[schluessel] = it },
        Wirkungsart.RESTRIKTION,
        lesen = { schluessel in z.restriktionen() },
        schreiben = { an -> z.restriktionSetzen(schluessel, an) },
        unterstuetztWenn = { (funktion == null || z.hatFunktion(funktion)) && unterstuetzt() },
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

        /** Merker-Präfix für automatische DNS-Rollbacks des Wächters #68 (`dns_rollback:<host>:<laufMs>`, N3). */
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

        /** Die vier Keyguard-Bits der Tabelle (überschneidungsfrei, sonst schaltete eine ID die andere mit). */
        val KEYGUARD_BITS: Map<String, Int> = mapOf(
            "keyguard_hide_notifications" to DevicePolicyManager.KEYGUARD_DISABLE_UNREDACTED_NOTIFICATIONS,
            "biometric_lockdown" to DevicePolicyManager.KEYGUARD_DISABLE_BIOMETRICS,
            "keyguard_disable_secure_camera" to DevicePolicyManager.KEYGUARD_DISABLE_SECURE_CAMERA,
            "keyguard_disable_shortcuts" to DevicePolicyManager.KEYGUARD_DISABLE_SHORTCUTS_ALL,
        )

        private const val AUTO_TIME = "auto_time"
        private const val AUTO_TIME_ZONE = "auto_time_zone"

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
