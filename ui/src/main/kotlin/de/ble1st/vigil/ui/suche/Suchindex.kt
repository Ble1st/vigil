package de.ble1st.vigil.ui.suche

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Zuordnung
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.schutz.Richtlinientexte
import java.util.Locale

/**
 * Baut den [RichtlinienIndex] aus den Ressourcen: Titel und Beschreibung in der aktuellen Sprache, Stichwörter in
 * **beiden** Sprachen (wer die App deutsch nutzt, tippt oft „wifi“, „adb“ oder „2g“), dazu der Titel der jeweils
 * anderen Sprache. Stichwörter stehen in `strings_suche.xml` (`suche_<id>`, Trenner „;“).
 */
object Suchindex {
    private val SPRACHEN = listOf("de", "en")
    private const val TRENNER = ';'

    /** Katalog-ID zu Stichwort-Ressource; ein Test erzwingt jede Katalog-ID. */
    val STICHWORT_RESSOURCEN: Map<String, Int> = mapOf(
        "usb_file_transfer" to R.string.suche_usb_file_transfer,
        "usb_autolock_on_screen_off" to R.string.suche_usb_autolock_on_screen_off,
        "failed_attempts_guard" to R.string.suche_failed_attempts_guard,
        "unknown_sources" to R.string.suche_unknown_sources,
        "keyguard_hide_notifications" to R.string.suche_keyguard_hide_notifications,
        "security_logging" to R.string.suche_security_logging,
        "credentials" to R.string.suche_credentials,
        "bluetooth_sharing" to R.string.suche_bluetooth_sharing,
        "add_user" to R.string.suche_add_user,
        "lockscreen_lockdown" to R.string.suche_lockscreen_lockdown,
        "dhcp_hostname" to R.string.suche_dhcp_hostname,
        "content_suggestions" to R.string.suche_content_suggestions,
        "nearby_streaming" to R.string.suche_nearby_streaming,
        "debugging" to R.string.suche_debugging,
        "factory_reset" to R.string.suche_factory_reset,
        "frp_policy" to R.string.suche_frp_policy,
        "accessibility_ime_allowlist" to R.string.suche_accessibility_ime_allowlist,
        "app_allowlist_suspension" to R.string.suche_app_allowlist_suspension,
        "cellular_2g" to R.string.suche_cellular_2g,
        "user_ca_watch" to R.string.suche_user_ca_watch,
        "permission_guard" to R.string.suche_permission_guard,
        "inactivity_reboot" to R.string.suche_inactivity_reboot,
        "system_updates" to R.string.suche_system_updates,
        "self_protection" to R.string.suche_self_protection,
        "forensik_schutz" to R.string.suche_forensik_schutz,
        "usb_otg" to R.string.suche_usb_otg,
        "wifi_min_security" to R.string.suche_wifi_min_security,
        "strong_auth_timeout" to R.string.suche_strong_auth_timeout,
        "biometric_lockdown" to R.string.suche_biometric_lockdown,
        "camera_dpm" to R.string.suche_camera_dpm,
        "keyguard_disable_secure_camera" to R.string.suche_keyguard_disable_secure_camera,
        "keyguard_disable_shortcuts" to R.string.suche_keyguard_disable_shortcuts,
        "max_time_to_lock" to R.string.suche_max_time_to_lock,
        "usb_data_signaling" to R.string.suche_usb_data_signaling,
        "safe_boot" to R.string.suche_safe_boot,
        "private_dns_enforced" to R.string.suche_private_dns_enforced,
        "location_enforce" to R.string.suche_location_enforce,
        "required_password_complexity" to R.string.suche_required_password_complexity,
        "wifi_state" to R.string.suche_wifi_state,
        "bluetooth" to R.string.suche_bluetooth,
        "thread_network" to R.string.suche_thread_network,
        "install_apps" to R.string.suche_install_apps,
        "uninstall_apps" to R.string.suche_uninstall_apps,
        "apps_control" to R.string.suche_apps_control,
        "app_functions" to R.string.suche_app_functions,
        "config_date_time" to R.string.suche_config_date_time,
        "auto_time" to R.string.suche_auto_time,
        "auto_time_zone" to R.string.suche_auto_time_zone,
        "permission_policy_auto_deny" to R.string.suche_permission_policy_auto_deny,
        "network_logging" to R.string.suche_network_logging,
        "daily_reboot" to R.string.suche_daily_reboot,
        "organization_name" to R.string.suche_organization_name,
        "lockscreen_info" to R.string.suche_lockscreen_info,
        "trust_agents_disabled" to R.string.suche_trust_agents_disabled,
        "default_apps_locked" to R.string.suche_default_apps_locked,
        "vpn_config_locked" to R.string.suche_vpn_config_locked,
        "network_reset_locked" to R.string.suche_network_reset_locked,
        "sim_globally_locked" to R.string.suche_sim_globally_locked,
        "content_capture_disabled" to R.string.suche_content_capture_disabled,
        "backup_service_disabled" to R.string.suche_backup_service_disabled,
        "screen_capture_disabled" to R.string.suche_screen_capture_disabled,
        "nearfield_radio_disabled" to R.string.suche_nearfield_radio_disabled,
        "add_wifi_config_locked" to R.string.suche_add_wifi_config_locked,
        "keyguard_secure_notifications_disabled" to R.string.suche_keyguard_secure_notifications_disabled,
    )

    /** Kurzname der Gruppe (Chips, Trefferzeile). */
    @StringRes
    fun gruppenName(z: Zuordnung): Int = when (z) {
        Zuordnung.ALLTAG -> R.string.suche_gruppe_alltag
        Zuordnung.FESTUNG -> R.string.suche_gruppe_festung
        Zuordnung.EINZELSCHALTER -> R.string.suche_gruppe_einzeln
        Zuordnung.UNTERWEGS -> R.string.suche_gruppe_unterwegs
        Zuordnung.EXPERTE -> R.string.suche_gruppe_experte
    }

    /** Text zum Treffergrund (nur für nicht-Titel-Felder). */
    @StringRes
    fun grundText(f: Suchfeld): Int? = when (f) {
        Suchfeld.TITEL -> null
        Suchfeld.KENNUNG -> R.string.suche_grund_kennung
        Suchfeld.STICHWORT -> R.string.suche_grund_stichwort
        Suchfeld.RESTRIKTION -> R.string.suche_grund_restriktion
        Suchfeld.API -> R.string.suche_grund_api
        Suchfeld.BESCHREIBUNG -> R.string.suche_grund_beschreibung
        Suchfeld.GRUPPE -> R.string.suche_grund_gruppe
    }

    /** Stichwörter einer ID in [sprache] (`de`/`en`); leer ohne Eintrag. */
    fun stichwoerter(kontext: Context, id: String, sprache: String): List<String> {
        val res = STICHWORT_RESSOURCEN[id] ?: return emptyList()
        return inSprache(kontext, sprache).getString(res).split(TRENNER).map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun bauen(kontext: Context): RichtlinienIndex {
        val sprachen = SPRACHEN.associateWith { inSprache(kontext, it) }
        val eintraege = Katalog.alle.map { r ->
            val text = Richtlinientexte.zu(r.id)
            val andereTitel = text?.let { t -> sprachen.values.map { it.getString(t.name) } }.orEmpty()
            SuchEintrag(
                id = r.id,
                zuordnung = r.zuordnung,
                aussperrRelevant = r.aussperrRelevant,
                titel = text?.let { kontext.getString(it.name) } ?: r.id.wert,
                beschreibung = text?.let { kontext.getString(it.erklaerung) }.orEmpty(),
                gruppe = kontext.getString(gruppenName(r.zuordnung)),
                stichwoerter = SPRACHEN.flatMap { stichwoerter(kontext, r.id.wert, it) } + andereTitel,
                api = text?.api.orEmpty(),
            )
        }
        return RichtlinienIndex(eintraege)
    }

    private fun inSprache(kontext: Context, sprache: String): Context {
        val k = Configuration(kontext.resources.configuration)
        k.setLocale(Locale.forLanguageTag(sprache))
        return kontext.createConfigurationContext(k)
    }
}
