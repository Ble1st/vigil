package de.ble1st.vigil.kern.katalog

import de.ble1st.vigil.kern.modell.Ebene
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinie
import de.ble1st.vigil.kern.modell.Risiko
import de.ble1st.vigil.kern.modell.Risiko.AUSSPERRGEFAHR
import de.ble1st.vigil.kern.modell.Risiko.EMPFOHLEN
import de.ble1st.vigil.kern.modell.Risiko.KOMFORTVERLUST
import de.ble1st.vigil.kern.modell.Wirkungsart
import de.ble1st.vigil.kern.modell.Wirkungsart.APP_LOGIK
import de.ble1st.vigil.kern.modell.Wirkungsart.DPM_METHODE
import de.ble1st.vigil.kern.modell.Wirkungsart.KEYGUARD_BIT
import de.ble1st.vigil.kern.modell.Wirkungsart.RESTRIKTION
import de.ble1st.vigil.kern.modell.Zuordnung
import de.ble1st.vigil.kern.modell.Zuordnung.ALLTAG
import de.ble1st.vigil.kern.modell.Zuordnung.EINZELSCHALTER
import de.ble1st.vigil.kern.modell.Zuordnung.EXPERTE
import de.ble1st.vigil.kern.modell.Zuordnung.FESTUNG
import de.ble1st.vigil.kern.modell.Zuordnung.UNTERWEGS
import de.ble1st.vigil.kern.pruefstelle.Relevanz

/**
 * Der Richtlinien-Katalog (Plan §4.1, Konzept §2.2): **33 Kern** (Alltag 18 = Warden „Produktiv“ + 2, Festung +13,
 * Einzelschalter 2), **11 Zusatz** Unterwegs (= Warden Reise + Grenzübertritt + 4), **20 Experte** (E-10: ≤ 20,
 * Standard aus; mit `organization_name` und `lockscreen_info` ist die Grenze erreicht). IDs wie in Warden
 * `data/HardeningPolicy.kt`, außer `config_date_time` (Plan §4.1; Warden `date_time`).
 * Neue IDs nur mit Nutzerentscheidung (Prozessregel). Neu (F2): `trust_agents_disabled` (Smart Lock /
 * Trust Agents sperren, Keyguard-Bit `KEYGUARD_DISABLE_TRUST_AGENTS`) in Festung – Komfortverlust, nie aussperrend.
 * Neu (Feature-Recherche 16.10.2026, Abschnitt A): Alltag `content_capture_disabled` (N6) und
 * `backup_service_disabled` (N21); Festung `default_apps_locked` (N2), `vpn_config_locked` (N3),
 * `network_reset_locked` (N9) und `sim_globally_locked` (N10); Unterwegs `screen_capture_disabled` (N5),
 * `nearfield_radio_disabled` (N7), `add_wifi_config_locked` (N8) und `keyguard_secure_notifications_disabled` (N11).
 * Keine davon ist aussperr-relevant (keine Prüfregel); dass `vpn_config_locked` ein laufendes Nutzer-VPN beendet,
 * steht nur als Hinweis im Richtlinientext, nicht als Prüfregel.
 *
 * Abweichend von Warden-Festung: `location_enforce` ist Experte (E-6), `unknown_sources_global` gestrichen
 * (Review #52), `forensik_schutz` Einzelschalter (W1 §2.2). Neu aus dem Bericht 09.10.: `thread_network` (V-04,
 * Experte, `UserManager.DISALLOW_THREAD_NETWORK` erst ab API 36), `auto_time_zone` (V-07, Experte, eigene
 * Zeitzonen-Richtlinie – die Zone wirkt schwächer als die Zeit und steuert deshalb eine eigene ID) und
 * `app_functions` (V-06, Experte, `setAppFunctionsPolicy` erst ab API 36). Neu in 0.9.7 (Offen 22, Nutzerwunsch):
 * `organization_name` (`setOrganizationName`) und `lockscreen_info` (`setDeviceOwnerLockScreenInfo`) – beides
 * wertabhängig wie `private_dns_enforced` (Soll-Wert in `Einstellwerte`), nur **Anzeige**: Experte, weil sie weder
 * zu Alltag noch zu Festung gehören (kein Schutz, ein Stufenwechsel soll sie nie ändern) und Standard aus sein
 * müssen; Risiko `EMPFOHLEN` (die niedrigste Stufe – es gibt kein „kosmetisch“, und der Nutzer verliert nichts,
 * sperrt sich nie aus), ohne Prüfregel.
 */
object Katalog {
    /** Höchstzahl der Experte-Einträge (E-10). */
    const val EXPERTE_HOECHSTENS: Int = 20

    val alle: List<Richtlinie> = listOf(
        // Alltag (18)
        eintrag("usb_file_transfer", ALLTAG, RESTRIKTION, EMPFOHLEN),
        eintrag("usb_autolock_on_screen_off", ALLTAG, APP_LOGIK, EMPFOHLEN),
        eintrag("failed_attempts_guard", ALLTAG, APP_LOGIK, EMPFOHLEN),
        eintrag("unknown_sources", ALLTAG, RESTRIKTION, EMPFOHLEN),
        eintrag("keyguard_hide_notifications", ALLTAG, KEYGUARD_BIT, EMPFOHLEN),
        eintrag("security_logging", ALLTAG, DPM_METHODE, EMPFOHLEN),
        eintrag("credentials", ALLTAG, RESTRIKTION, EMPFOHLEN),
        eintrag("bluetooth_sharing", ALLTAG, RESTRIKTION, EMPFOHLEN),
        eintrag("add_user", ALLTAG, RESTRIKTION, EMPFOHLEN),
        eintrag("lockscreen_lockdown", ALLTAG, APP_LOGIK, KOMFORTVERLUST),
        eintrag("dhcp_hostname", ALLTAG, DPM_METHODE, EMPFOHLEN),
        eintrag("content_suggestions", ALLTAG, RESTRIKTION, EMPFOHLEN),
        eintrag("nearby_streaming", ALLTAG, DPM_METHODE, EMPFOHLEN),
        eintrag("debugging", ALLTAG, RESTRIKTION, AUSSPERRGEFAHR),
        eintrag("factory_reset", ALLTAG, RESTRIKTION, AUSSPERRGEFAHR),
        eintrag("frp_policy", ALLTAG, DPM_METHODE, AUSSPERRGEFAHR, brauchtKonto = true),
        // N6: Bildschirminhalt nicht an KI-Erfassung und Assistent (CONTENT_CAPTURE + ASSIST_CONTENT).
        eintrag("content_capture_disabled", ALLTAG, RESTRIKTION, EMPFOHLEN),
        // N21: Backup-Dienst aus (bei Device Owner ohnehin Standard) – als Soll mit Rücklesen und Rückbau.
        eintrag("backup_service_disabled", ALLTAG, DPM_METHODE, EMPFOHLEN),
        // Festung zusätzlich (13)
        eintrag("accessibility_ime_allowlist", FESTUNG, DPM_METHODE, AUSSPERRGEFAHR),
        eintrag("app_allowlist_suspension", FESTUNG, APP_LOGIK, AUSSPERRGEFAHR),
        eintrag("cellular_2g", FESTUNG, RESTRIKTION, EMPFOHLEN),
        eintrag("user_ca_watch", FESTUNG, APP_LOGIK, EMPFOHLEN),
        eintrag("permission_guard", FESTUNG, APP_LOGIK, EMPFOHLEN),
        eintrag("inactivity_reboot", FESTUNG, APP_LOGIK, KOMFORTVERLUST),
        eintrag("system_updates", FESTUNG, DPM_METHODE, EMPFOHLEN),
        eintrag("self_protection", FESTUNG, DPM_METHODE, AUSSPERRGEFAHR),
        // F2: Smart Lock / Trust Agents – ein Trust Agent hält das Gerät sonst ohne PIN entsperrt.
        eintrag("trust_agents_disabled", FESTUNG, KEYGUARD_BIT, KOMFORTVERLUST),
        // N2: Standard-Apps (SMS, Telefon, Browser, Launcher, Assistent) nicht umstellbar (API 34).
        eintrag("default_apps_locked", FESTUNG, RESTRIKTION, EMPFOHLEN),
        // N3: VPN-Konfiguration gesperrt; ab API 31 endet dabei ein laufendes Nutzer-VPN (nur Hinweis, keine Regel).
        eintrag("vpn_config_locked", FESTUNG, RESTRIKTION, KOMFORTVERLUST),
        // N9: „Netzwerkeinstellungen zurücksetzen“ gesperrt.
        eintrag("network_reset_locked", FESTUNG, RESTRIKTION, EMPFOHLEN),
        // N10: kein eSIM-Download (DISALLOW_SIM_GLOBALLY, API 35).
        eintrag("sim_globally_locked", FESTUNG, RESTRIKTION, KOMFORTVERLUST),
        // Einzelschalter außerhalb jeder Stufe (2)
        eintrag("forensik_schutz", EINZELSCHALTER, APP_LOGIK, KOMFORTVERLUST),
        eintrag("usb_otg", EINZELSCHALTER, RESTRIKTION, KOMFORTVERLUST),
        // Zusatz Unterwegs (11)
        eintrag("wifi_min_security", UNTERWEGS, DPM_METHODE, KOMFORTVERLUST),
        eintrag("strong_auth_timeout", UNTERWEGS, DPM_METHODE, KOMFORTVERLUST),
        eintrag("biometric_lockdown", UNTERWEGS, KEYGUARD_BIT, KOMFORTVERLUST),
        eintrag("camera_dpm", UNTERWEGS, DPM_METHODE, KOMFORTVERLUST),
        eintrag("keyguard_disable_secure_camera", UNTERWEGS, KEYGUARD_BIT, KOMFORTVERLUST),
        eintrag("keyguard_disable_shortcuts", UNTERWEGS, KEYGUARD_BIT, KOMFORTVERLUST),
        eintrag("max_time_to_lock", UNTERWEGS, DPM_METHODE, KOMFORTVERLUST),
        // N5: Screenshots und Bildschirmaufnahme geräteweit gesperrt.
        eintrag("screen_capture_disabled", UNTERWEGS, DPM_METHODE, KOMFORTVERLUST),
        // N7: Nahfeld-Funk aus (Wi-Fi Direct, UWB; NFC nur, wo das Gerät die Restriktion annimmt).
        eintrag("nearfield_radio_disabled", UNTERWEGS, RESTRIKTION, KOMFORTVERLUST),
        // N8: keine neuen WLAN-Profile; bekannte Netze bleiben (befristete Lockerung F1 passt).
        eintrag("add_wifi_config_locked", UNTERWEGS, RESTRIKTION, KOMFORTVERLUST),
        // N11: Sperrbildschirm zeigt gar keine Benachrichtigungen (stärker als keyguard_hide_notifications).
        eintrag("keyguard_secure_notifications_disabled", UNTERWEGS, KEYGUARD_BIT, KOMFORTVERLUST),
        // Experte (20)
        eintrag("usb_data_signaling", EXPERTE, DPM_METHODE, AUSSPERRGEFAHR),
        eintrag("safe_boot", EXPERTE, RESTRIKTION, AUSSPERRGEFAHR),
        eintrag("private_dns_enforced", EXPERTE, DPM_METHODE, KOMFORTVERLUST),
        eintrag("location_enforce", EXPERTE, DPM_METHODE, KOMFORTVERLUST),
        eintrag("required_password_complexity", EXPERTE, DPM_METHODE, KOMFORTVERLUST),
        eintrag("wifi_state", EXPERTE, RESTRIKTION, KOMFORTVERLUST),
        eintrag("bluetooth", EXPERTE, RESTRIKTION, KOMFORTVERLUST),
        eintrag("thread_network", EXPERTE, RESTRIKTION, KOMFORTVERLUST),
        eintrag("install_apps", EXPERTE, RESTRIKTION, AUSSPERRGEFAHR),
        eintrag("uninstall_apps", EXPERTE, RESTRIKTION, AUSSPERRGEFAHR),
        eintrag("apps_control", EXPERTE, RESTRIKTION, AUSSPERRGEFAHR),
        // V-06: App Functions (Cross-App-Orchestrierung) sperren, erst ab API 36 steuerbar.
        eintrag("app_functions", EXPERTE, DPM_METHODE, KOMFORTVERLUST),
        eintrag("config_date_time", EXPERTE, RESTRIKTION, KOMFORTVERLUST),
        eintrag("auto_time", EXPERTE, DPM_METHODE, EMPFOHLEN),
        // V-07: eigene ID für die Zeitzone (schwächer als die Zeit, deshalb nicht in auto_time gebündelt).
        eintrag("auto_time_zone", EXPERTE, DPM_METHODE, EMPFOHLEN),
        eintrag("permission_policy_auto_deny", EXPERTE, DPM_METHODE, AUSSPERRGEFAHR),
        eintrag("network_logging", EXPERTE, DPM_METHODE, KOMFORTVERLUST),
        eintrag("daily_reboot", EXPERTE, APP_LOGIK, KOMFORTVERLUST),
        // 0.9.7 (Offen 22): Anzeige auf dem Sperrbildschirm – Organisationsname und eigener Text, wertabhängig.
        eintrag("organization_name", EXPERTE, DPM_METHODE, EMPFOHLEN),
        eintrag("lockscreen_info", EXPERTE, DPM_METHODE, EMPFOHLEN),
    )

    private val nachId: Map<KatalogId, Richtlinie> = alle.associateBy { it.id }

    val ids: Set<KatalogId> = alle.mapTo(sortedSetOf()) { it.id }

    fun finde(id: KatalogId): Richtlinie? = nachId[id]

    fun mit(zuordnung: Zuordnung): Set<KatalogId> =
        alle.filter { it.zuordnung == zuordnung }.mapTo(sortedSetOf()) { it.id }

    fun auf(ebene: Ebene): Set<KatalogId> = alle.filter { it.ebene == ebene }.mapTo(sortedSetOf()) { it.id }

    private fun eintrag(
        id: String,
        zuordnung: Zuordnung,
        wirkung: Wirkungsart,
        risiko: Risiko,
        brauchtKonto: Boolean = false,
    ): Richtlinie {
        val k = KatalogId(id)
        return Richtlinie(k, zuordnung, wirkung, risiko, Relevanz.regelnFuer(k), brauchtKonto)
    }
}
