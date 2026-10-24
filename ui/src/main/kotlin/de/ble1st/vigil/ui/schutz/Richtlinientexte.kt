package de.ble1st.vigil.ui.schutz

import androidx.annotation.StringRes
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.ui.R

/**
 * Klartext je Katalog-ID (Plan §3.4 `Richtlinie/{id}`): Name und Erklärung aus `strings_richtlinien.xml`, dazu die
 * API-Herkunft (technischer Name, nicht übersetzt). Ein Test prüft, dass jede der 64 IDs einen Eintrag hat.
 */
object Richtlinientexte {
    /** Name, Erklärung und API-Herkunft einer ID. */
    data class Text(@param:StringRes val name: Int, @param:StringRes val erklaerung: Int, val api: String)

    private val tabelle: Map<String, Text> = mapOf(
        "usb_file_transfer" to Text(
            R.string.rl_usb_file_transfer,
            R.string.rl_usb_file_transfer_text,
            "UserManager.DISALLOW_USB_FILE_TRANSFER",
        ),
        "usb_autolock_on_screen_off" to Text(
            R.string.rl_usb_autolock_on_screen_off,
            R.string.rl_usb_autolock_on_screen_off_text,
            "App-Logik (Gerätemerker), USB-Restriktion beim Sperren",
        ),
        "failed_attempts_guard" to Text(
            R.string.rl_failed_attempts_guard,
            R.string.rl_failed_attempts_guard_text,
            "App-Logik (Gerätemerker), DeviceAdminReceiver.onPasswordFailed",
        ),
        "unknown_sources" to Text(
            R.string.rl_unknown_sources,
            R.string.rl_unknown_sources_text,
            "UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES",
        ),
        "keyguard_hide_notifications" to Text(
            R.string.rl_keyguard_hide_notifications,
            R.string.rl_keyguard_hide_notifications_text,
            "Keyguard-Bit KEYGUARD_DISABLE_UNREDACTED_NOTIFICATIONS",
        ),
        "security_logging" to Text(
            R.string.rl_security_logging,
            R.string.rl_security_logging_text,
            "DevicePolicyManager.setSecurityLoggingEnabled",
        ),
        "credentials" to Text(
            R.string.rl_credentials,
            R.string.rl_credentials_text,
            "UserManager.DISALLOW_CONFIG_CREDENTIALS",
        ),
        "bluetooth_sharing" to Text(
            R.string.rl_bluetooth_sharing,
            R.string.rl_bluetooth_sharing_text,
            "UserManager.DISALLOW_BLUETOOTH_SHARING",
        ),
        "add_user" to Text(
            R.string.rl_add_user,
            R.string.rl_add_user_text,
            "UserManager.DISALLOW_ADD_USER",
        ),
        "lockscreen_lockdown" to Text(
            R.string.rl_lockscreen_lockdown,
            R.string.rl_lockscreen_lockdown_text,
            "App-Logik (Gerätemerker), Nutzerrestriktionen beim Sperren",
        ),
        "dhcp_hostname" to Text(
            R.string.rl_dhcp_hostname,
            R.string.rl_dhcp_hostname_text,
            "WifiManager.setSendDhcpHostnameRestriction (API 35)",
        ),
        "content_suggestions" to Text(
            R.string.rl_content_suggestions,
            R.string.rl_content_suggestions_text,
            "UserManager.DISALLOW_CONTENT_SUGGESTIONS",
        ),
        "nearby_streaming" to Text(
            R.string.rl_nearby_streaming,
            R.string.rl_nearby_streaming_text,
            "DevicePolicyManager.setNearbyNotificationStreamingPolicy, setNearbyAppStreamingPolicy",
        ),
        "debugging" to Text(
            R.string.rl_debugging,
            R.string.rl_debugging_text,
            "UserManager.DISALLOW_DEBUGGING_FEATURES",
        ),
        "factory_reset" to Text(
            R.string.rl_factory_reset,
            R.string.rl_factory_reset_text,
            "UserManager.DISALLOW_FACTORY_RESET",
        ),
        "frp_policy" to Text(
            R.string.rl_frp_policy,
            R.string.rl_frp_policy_text,
            "DevicePolicyManager.setFactoryResetProtectionPolicy",
        ),
        "accessibility_ime_allowlist" to Text(
            R.string.rl_accessibility_ime_allowlist,
            R.string.rl_accessibility_ime_allowlist_text,
            "DevicePolicyManager.setPermittedInputMethods, setPermittedAccessibilityServices",
        ),
        "app_allowlist_suspension" to Text(
            R.string.rl_app_allowlist_suspension,
            R.string.rl_app_allowlist_suspension_text,
            "App-Logik (Gerätemerker), DevicePolicyManager.setPackagesSuspended",
        ),
        "cellular_2g" to Text(
            R.string.rl_cellular_2g,
            R.string.rl_cellular_2g_text,
            "UserManager.DISALLOW_CELLULAR_2G",
        ),
        "user_ca_watch" to Text(
            R.string.rl_user_ca_watch,
            R.string.rl_user_ca_watch_text,
            "App-Logik (Gerätemerker), DevicePolicyManager.getInstalledCaCerts",
        ),
        "permission_guard" to Text(
            R.string.rl_permission_guard,
            R.string.rl_permission_guard_text,
            "App-Logik (Gerätemerker), DevicePolicyManager.setPermissionGrantState",
        ),
        "inactivity_reboot" to Text(
            R.string.rl_inactivity_reboot,
            R.string.rl_inactivity_reboot_text,
            "App-Logik (Gerätemerker), DevicePolicyManager.reboot",
        ),
        "system_updates" to Text(
            R.string.rl_system_updates,
            R.string.rl_system_updates_text,
            "DevicePolicyManager.setSystemUpdatePolicy",
        ),
        "self_protection" to Text(
            R.string.rl_self_protection,
            R.string.rl_self_protection_text,
            "DevicePolicyManager.setUserControlDisabledPackages, setUninstallBlocked",
        ),
        "forensik_schutz" to Text(
            R.string.rl_forensik_schutz,
            R.string.rl_forensik_schutz_text,
            "App-Logik (Gerätemerker), Reaktion NEUSTART_BFU",
        ),
        "usb_otg" to Text(
            R.string.rl_usb_otg,
            R.string.rl_usb_otg_text,
            "UserManager.DISALLOW_MOUNT_PHYSICAL_MEDIA",
        ),
        "wifi_min_security" to Text(
            R.string.rl_wifi_min_security,
            R.string.rl_wifi_min_security_text,
            "DevicePolicyManager.setMinimumRequiredWifiSecurityLevel",
        ),
        "strong_auth_timeout" to Text(
            R.string.rl_strong_auth_timeout,
            R.string.rl_strong_auth_timeout_text,
            "DevicePolicyManager.setRequiredStrongAuthTimeout",
        ),
        "biometric_lockdown" to Text(
            R.string.rl_biometric_lockdown,
            R.string.rl_biometric_lockdown_text,
            "Keyguard-Bit KEYGUARD_DISABLE_BIOMETRICS",
        ),
        "camera_dpm" to Text(
            R.string.rl_camera_dpm,
            R.string.rl_camera_dpm_text,
            "DevicePolicyManager.setCameraDisabled",
        ),
        "keyguard_disable_secure_camera" to Text(
            R.string.rl_keyguard_disable_secure_camera,
            R.string.rl_keyguard_disable_secure_camera_text,
            "Keyguard-Bit KEYGUARD_DISABLE_SECURE_CAMERA",
        ),
        "keyguard_disable_shortcuts" to Text(
            R.string.rl_keyguard_disable_shortcuts,
            R.string.rl_keyguard_disable_shortcuts_text,
            "Keyguard-Bit KEYGUARD_DISABLE_SHORTCUTS_ALL",
        ),
        "trust_agents_disabled" to Text(
            R.string.rl_trust_agents_disabled,
            R.string.rl_trust_agents_disabled_text,
            "Keyguard-Bit KEYGUARD_DISABLE_TRUST_AGENTS",
        ),
        "default_apps_locked" to Text(
            R.string.rl_default_apps_locked,
            R.string.rl_default_apps_locked_text,
            "UserManager.DISALLOW_CONFIG_DEFAULT_APPS (API 34)",
        ),
        "vpn_config_locked" to Text(
            R.string.rl_vpn_config_locked,
            R.string.rl_vpn_config_locked_text,
            "UserManager.DISALLOW_CONFIG_VPN",
        ),
        "network_reset_locked" to Text(
            R.string.rl_network_reset_locked,
            R.string.rl_network_reset_locked_text,
            "UserManager.DISALLOW_NETWORK_RESET",
        ),
        "sim_globally_locked" to Text(
            R.string.rl_sim_globally_locked,
            R.string.rl_sim_globally_locked_text,
            "UserManager.DISALLOW_SIM_GLOBALLY (API 35)",
        ),
        "content_capture_disabled" to Text(
            R.string.rl_content_capture_disabled,
            R.string.rl_content_capture_disabled_text,
            "UserManager.DISALLOW_CONTENT_CAPTURE, UserManager.DISALLOW_ASSIST_CONTENT (API 35)",
        ),
        "backup_service_disabled" to Text(
            R.string.rl_backup_service_disabled,
            R.string.rl_backup_service_disabled_text,
            "DevicePolicyManager.setBackupServiceEnabled",
        ),
        "screen_capture_disabled" to Text(
            R.string.rl_screen_capture_disabled,
            R.string.rl_screen_capture_disabled_text,
            "DevicePolicyManager.setScreenCaptureDisabled",
        ),
        "nearfield_radio_disabled" to Text(
            R.string.rl_nearfield_radio_disabled,
            R.string.rl_nearfield_radio_disabled_text,
            "UserManager.DISALLOW_WIFI_DIRECT, UserManager.DISALLOW_ULTRA_WIDEBAND_RADIO, " +
                "UserManager.DISALLOW_NEAR_FIELD_COMMUNICATION_RADIO (API 35, Flag)",
        ),
        "add_wifi_config_locked" to Text(
            R.string.rl_add_wifi_config_locked,
            R.string.rl_add_wifi_config_locked_text,
            "UserManager.DISALLOW_ADD_WIFI_CONFIG",
        ),
        "keyguard_secure_notifications_disabled" to Text(
            R.string.rl_keyguard_secure_notifications_disabled,
            R.string.rl_keyguard_secure_notifications_disabled_text,
            "Keyguard-Bit KEYGUARD_DISABLE_SECURE_NOTIFICATIONS",
        ),
        "max_time_to_lock" to Text(
            R.string.rl_max_time_to_lock,
            R.string.rl_max_time_to_lock_text,
            "DevicePolicyManager.setMaximumTimeToLock",
        ),
        "usb_data_signaling" to Text(
            R.string.rl_usb_data_signaling,
            R.string.rl_usb_data_signaling_text,
            "DevicePolicyManager.setUsbDataSignalingEnabled",
        ),
        "safe_boot" to Text(
            R.string.rl_safe_boot,
            R.string.rl_safe_boot_text,
            "UserManager.DISALLOW_SAFE_BOOT",
        ),
        "private_dns_enforced" to Text(
            R.string.rl_private_dns_enforced,
            R.string.rl_private_dns_enforced_text,
            "DevicePolicyManager.setGlobalPrivateDnsModeSpecifiedHost",
        ),
        "organization_name" to Text(
            R.string.rl_organization_name,
            R.string.rl_organization_name_text,
            "DevicePolicyManager.setOrganizationName",
        ),
        "lockscreen_info" to Text(
            R.string.rl_lockscreen_info,
            R.string.rl_lockscreen_info_text,
            "DevicePolicyManager.setDeviceOwnerLockScreenInfo",
        ),
        "location_enforce" to Text(
            R.string.rl_location_enforce,
            R.string.rl_location_enforce_text,
            "DevicePolicyManager.setLocationEnabled, UserManager.DISALLOW_CONFIG_LOCATION",
        ),
        "required_password_complexity" to Text(
            R.string.rl_required_password_complexity,
            R.string.rl_required_password_complexity_text,
            "DevicePolicyManager.setRequiredPasswordComplexity",
        ),
        "wifi_state" to Text(
            R.string.rl_wifi_state,
            R.string.rl_wifi_state_text,
            "UserManager.DISALLOW_CHANGE_WIFI_STATE",
        ),
        "bluetooth" to Text(
            R.string.rl_bluetooth,
            R.string.rl_bluetooth_text,
            "UserManager.DISALLOW_BLUETOOTH",
        ),
        "thread_network" to Text(
            R.string.rl_thread_network,
            R.string.rl_thread_network_text,
            "UserManager.DISALLOW_THREAD_NETWORK (API 36)",
        ),
        "install_apps" to Text(
            R.string.rl_install_apps,
            R.string.rl_install_apps_text,
            "UserManager.DISALLOW_INSTALL_APPS",
        ),
        "uninstall_apps" to Text(
            R.string.rl_uninstall_apps,
            R.string.rl_uninstall_apps_text,
            "UserManager.DISALLOW_UNINSTALL_APPS",
        ),
        "apps_control" to Text(
            R.string.rl_apps_control,
            R.string.rl_apps_control_text,
            "UserManager.DISALLOW_APPS_CONTROL",
        ),
        "app_functions" to Text(
            R.string.rl_app_functions,
            R.string.rl_app_functions_text,
            "DevicePolicyManager.setAppFunctionsPolicy (API 36)",
        ),
        "config_date_time" to Text(
            R.string.rl_config_date_time,
            R.string.rl_config_date_time_text,
            "UserManager.DISALLOW_CONFIG_DATE_TIME",
        ),
        "auto_time" to Text(
            R.string.rl_auto_time,
            R.string.rl_auto_time_text,
            "DevicePolicyManager.setAutoTimePolicy (API 36) bzw. setAutoTimeEnabled (API 35)",
        ),
        "auto_time_zone" to Text(
            R.string.rl_auto_time_zone,
            R.string.rl_auto_time_zone_text,
            "DevicePolicyManager.setAutoTimeZonePolicy (API 36) bzw. setAutoTimeZoneEnabled (API 35)",
        ),
        "permission_policy_auto_deny" to Text(
            R.string.rl_permission_policy_auto_deny,
            R.string.rl_permission_policy_auto_deny_text,
            "DevicePolicyManager.setPermissionPolicy (AUTO_DENY)",
        ),
        "network_logging" to Text(
            R.string.rl_network_logging,
            R.string.rl_network_logging_text,
            "DevicePolicyManager.setNetworkLoggingEnabled",
        ),
        "daily_reboot" to Text(
            R.string.rl_daily_reboot,
            R.string.rl_daily_reboot_text,
            "App-Logik (Gerätemerker), DevicePolicyManager.reboot",
        ),
    )

    fun zu(id: KatalogId): Text? = tabelle[id.wert]

    /** IDs mit einstellbarem Wert (E-43, Einstellungen → Maßnahmenwerte); gegen genau diesen Wert rückgelesen. */
    val MIT_WERT: Set<KatalogId> = Einstellwerte.IDS

    /** 0.9.7: IDs mit Wert auf der eigenen Seite „Anzeige auf dem Sperrbildschirm“ (wie [MIT_WERT] rückgelesen). */
    val MIT_ANZEIGE: Set<KatalogId> = Einstellwerte.ANZEIGE_IDS

    /** Alle IDs mit Text (für den Vollständigkeitstest). */
    val ids: Set<String> get() = tabelle.keys

    /**
     * B-7 (Emulatortest 23.10.2026): die deutschen Wörter der API-Herkunft und ihre Ressource – die Detailseite zeigt
     * sie in der Sprache der Oberfläche ([anzeige]); Suche und Tabelle behalten die Rohform (technische Namen).
     */
    val API_WOERTER: List<Pair<String, Int>> = listOf(
        "App-Logik (Gerätemerker)" to R.string.rl_api_applogik,
        "USB-Restriktion beim Sperren" to R.string.rl_api_usb_beim_sperren,
        "Nutzerrestriktionen beim Sperren" to R.string.rl_api_restriktionen_beim_sperren,
        "Reaktion NEUSTART_BFU" to R.string.rl_api_reaktion_neustart,
        "Keyguard-Bit" to R.string.rl_api_keyguard_bit,
        "bzw." to R.string.rl_api_oder,
    )

    /** Die API-Herkunft mit übersetzten Wörtern ([API_WOERTER]); [text] liefert die Ressource. */
    fun anzeige(api: String, text: (Int) -> String): String =
        API_WOERTER.fold(api) { a, (wort, res) -> if (wort in a) a.replace(wort, text(res)) else a }
}
