package de.ble1st.vigil.ui.gemeinsam

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.RICHTUNG
import de.ble1st.vigil.kern.ereignis.SCHRITT
import de.ble1st.vigil.kern.update.Updateregel
import de.ble1st.vigil.kern.waechter.Appbefund
import de.ble1st.vigil.kern.waechter.Appquelle
import de.ble1st.vigil.kern.waechter.Ausweg
import de.ble1st.vigil.kern.waechter.Sicherheitstag
import de.ble1st.vigil.kern.waechter.Trackerkategorie
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.ui.R

/**
 * **Lokalisierte Anzeigetexte zu Schlüsseln aus `:kern`** (Befund „deutsche Kern-Texte im englischen UI“): `:kern`
 * liefert Titel und Befundtexte nur deutsch; die UI ordnet sie per Schlüssel (Enum, Ereignisart, exakter Kerntext)
 * einer String-Ressource zu (`strings_kerntexte.xml`, de/en). Wo es keine Zuordnung gibt (dynamische Texte mit
 * Versionen, Namen, Gründen), bleibt der Kern-Text als **Fallback** stehen – nie ein leerer oder falscher Text.
 * Die `when`-Blöcke über Enums sind vollständig ohne `else`: ein neuer Eintrag in `:kern` bricht den Bau, bis er
 * eine Ressource hat (wie `Waechtertexte`).
 */
object Kerntexte {
    @Suppress("CyclomaticComplexMethod", "LongMethod") // ein Zweig je Wächter, bewusst ohne else
    @StringRes
    fun waechter(w: Waechter): Int = when (w) {
        Waechter.SOLL_ABGLEICH -> R.string.kt_w_soll_abgleich
        Waechter.PROTOKOLLKETTE -> R.string.kt_w_protokollkette
        Waechter.BOOT_ABGLEICH -> R.string.kt_w_boot_abgleich
        Waechter.MELDER -> R.string.kt_w_melder
        Waechter.BEDIENUNGSHILFEN -> R.string.kt_w_bedienungshilfen
        Waechter.BENACHRICHTIGUNGSZUGRIFF -> R.string.kt_w_benachrichtigungszugriff
        Waechter.GERAETEADMINS -> R.string.kt_w_geraeteadmins
        Waechter.AUTOFILL -> R.string.kt_w_autofill
        Waechter.OVERLAY -> R.string.kt_w_overlay
        Waechter.INSTALL_ERLAUBNIS -> R.string.kt_w_install_erlaubnis
        Waechter.ADB -> R.string.kt_w_adb
        Waechter.NUTZER_CA -> R.string.kt_w_nutzer_ca
        Waechter.SICHERHEITSPROTOKOLL -> R.string.kt_w_sicherheitsprotokoll
        Waechter.STANDARD_APPS -> R.string.kt_w_standard_apps
        Waechter.ZERO_TRUST -> R.string.kt_w_zero_trust
        Waechter.APP_PRUEFUNG -> R.string.kt_w_app_pruefung
        Waechter.BERECHTIGUNGEN -> R.string.kt_w_berechtigungen
        Waechter.AUTO_REVOKE -> R.string.kt_w_auto_revoke
        Waechter.KENNUNGEN -> R.string.kt_w_kennungen
        Waechter.KONTEN -> R.string.kt_w_konten
        Waechter.DATENTRAEGER -> R.string.kt_w_datentraeger
        Waechter.UHR -> R.string.kt_w_uhr
        Waechter.USB_AUTOSPERRE -> R.string.kt_w_usb_autosperre
        Waechter.USB_FORENSIK -> R.string.kt_w_usb_forensik
        Waechter.DIEBSTAHL_SPERRE -> R.string.kt_w_diebstahl_sperre
        Waechter.INAKTIVITAET -> R.string.kt_w_inaktivitaet
        Waechter.TAEGLICHER_NEUSTART -> R.string.kt_w_taeglicher_neustart
        Waechter.TERMINE -> R.string.kt_w_termine
        Waechter.FEHLVERSUCHE -> R.string.kt_w_fehlversuche
        Waechter.DISPLAYSPERRE -> R.string.kt_w_displaysperre
        Waechter.BIOMETRIE -> R.string.kt_w_biometrie
        Waechter.BOOT_SPUR -> R.string.kt_w_boot_spur
        Waechter.SIM_NOTSCHALTER -> R.string.kt_w_sim_notschalter
        Waechter.OFFLINE -> R.string.kt_w_offline
        Waechter.NETZWEG -> R.string.kt_w_netzweg
        Waechter.FUNK_AUS -> R.string.kt_w_funk_aus
        Waechter.KIOSK -> R.string.kt_w_kiosk
        Waechter.AUSWEGE -> R.string.kt_w_auswege
        Waechter.SELBSTUPDATE -> R.string.kt_w_selbstupdate
        Waechter.DNS_GESUNDHEIT -> R.string.kt_w_dns_gesundheit
        Waechter.PATCHSTAND -> R.string.kt_w_patchstand
        Waechter.BOOT_INTEGRITAET -> R.string.kt_w_boot_integritaet
        Waechter.INSTALLER_HERKUNFT -> R.string.kt_w_installer_herkunft
        Waechter.BLUETOOTH_KOPPLUNG -> R.string.kt_w_bluetooth_kopplung
        Waechter.TRACKER_SCAN -> R.string.kt_w_tracker_scan
        Waechter.RUFUMLEITUNG -> R.string.kt_w_rufumleitung
        Waechter.EINGRIFFSWERKZEUGE -> R.string.kt_w_eingriffswerkzeuge
        Waechter.SENSOR_BEI_SPERRE -> R.string.kt_w_sensor_sperre
        Waechter.BILDSCHIRM_UEBERTRAGUNG -> R.string.kt_w_bildschirm_uebertragung
        Waechter.WLAN_SICHERHEIT -> R.string.kt_w_wlan_sicherheit
        Waechter.NETZ_AUSWERTUNG -> R.string.kt_w_netz_auswertung
    }

    /** Wächter zu seinem Anzeigenamen (die „Quelle“ in Protokoll und Meldung); `null` = keiner dieser Namen. */
    fun waechterZuTitel(titel: String): Waechter? = Waechter.entries.firstOrNull { it.titel == titel }

    @StringRes
    fun ausweg(a: Ausweg): Int = when (a) {
        Ausweg.PIN -> R.string.kt_aw_pin
        Ausweg.CODES -> R.string.kt_aw_codes
        Ausweg.BIOMETRIE -> R.string.kt_aw_biometrie
        Ausweg.DISPLAYSPERRE_NOTWEG -> R.string.kt_aw_displaysperre_notweg
        Ausweg.EXPORT -> R.string.kt_aw_export
    }

    @StringRes
    fun appbefund(b: Appbefund): Int = when (b) {
        Appbefund.SIDELOAD -> R.string.kt_ab_sideload
        Appbefund.KEIN_STARTSYMBOL -> R.string.kt_ab_kein_startsymbol
        Appbefund.BEDIENUNGSHILFE -> R.string.kt_ab_bedienungshilfe
        Appbefund.OVERLAY -> R.string.kt_ab_overlay
        Appbefund.ADMIN -> R.string.kt_ab_admin
        Appbefund.INSTALLIEREN -> R.string.kt_ab_installieren
        Appbefund.NEUE_RECHTE -> R.string.kt_ab_neue_rechte
    }

    @StringRes
    fun updateregel(r: Updateregel): Int = when (r) {
        Updateregel.DEVICE_OWNER -> R.string.kt_ur_device_owner
        Updateregel.INSTALLSPERRE -> R.string.kt_ur_installsperre
        Updateregel.DATEI -> R.string.kt_ur_datei
        Updateregel.APK -> R.string.kt_ur_apk
        Updateregel.PAKET -> R.string.kt_ur_paket
        Updateregel.ZERTIFIKAT -> R.string.kt_ur_zertifikat
        Updateregel.TESTVERSION -> R.string.kt_ur_testversion
        Updateregel.VERSION -> R.string.kt_ur_version
        Updateregel.HASH -> R.string.kt_ur_hash
    }

    /**
     * Die festen Ergebnistexte der Update-Regeln (Kern-Text → Ressource). Texte mit Werten (Version, Paketname,
     * Größe, Zertifikat) sind nicht dabei und bleiben deutsch (Fallback).
     */
    @Suppress("CyclomaticComplexMethod") // flache Zuordnungstabelle: Kern-Text → Ressource, keine Logik
    @StringRes
    fun regeltext(text: String): Int? = when (text) {
        "ja" -> R.string.kt_ut_ja
        "keine" -> R.string.kt_ut_keine
        "nicht lesbar" -> R.string.kt_ut_nicht_lesbar
        "Datei nicht lesbar" -> R.string.kt_ut_datei_nicht_lesbar
        "Datei ist leer" -> R.string.kt_ut_datei_leer
        "keine lesbare APK" -> R.string.kt_ut_keine_apk
        "installierte App nicht lesbar" -> R.string.kt_ut_app_nicht_lesbar
        "Zertifikat nicht lesbar" -> R.string.kt_ut_zert_nicht_lesbar
        "nicht prüfbar (keine lesbare APK)" -> R.string.kt_ut_nicht_pruefbar
        "Vigil ist nicht Device Owner – ohne die Rolle nur mit Dialog" -> R.string.kt_ut_kein_do
        "„Installation sperren“ ist aktiv – sperrt auch das Selbstupdate" -> R.string.kt_ut_sperre_aktiv
        "Datei ist als Test-Version markiert (testOnly)" -> R.string.kt_ut_testonly
        "Datei ist debuggable, die App nicht" -> R.string.kt_ut_debuggable
        "Debug auf Debug" -> R.string.kt_ut_debug_auf_debug
        else -> null
    }

    /**
     * Titel einer Meldung je Ereignisart. `null` = kein fester Titel (Text kommt vom Erzeuger, etwa
     * `SICHERHEITSPROTOKOLL`) bzw. Name fehlt – dann gilt der Kern-Titel. Der Text darunter bleibt Kern-Text.
     */
    @Suppress("CyclomaticComplexMethod") // flache Zuordnungstabelle (exhaustives `when` über Ereignisart)
    fun meldetitel(e: Ereignis): Lokaltext? = when (e.art) {
        Ereignisart.APP_AUFFAELLIG -> e.nutzlast[NAME]?.let { Lokaltext(R.string.kt_mt_app_auffaellig, it) }
        // C-3: der Name der Kennung ist selbst ein deutscher Kern-Text („Bluetooth-Name“) – mit übersetzen.
        Ereignisart.KENNUNG_GEAENDERT ->
            e.nutzlast[NAME]?.let { Lokaltext(R.string.kt_mt_kennung_geaendert, it, argKern = true) }
        Ereignisart.KONTO_GEAENDERT ->
            Lokaltext(if (e.nutzlast[RICHTUNG] == "hinzu") R.string.kt_mt_konto_hinzu else R.string.kt_mt_konto_weg)
        Ereignisart.SICHERHEITSPROTOKOLL -> null
        Ereignisart.BEDIENUNGSHILFE_NEU -> Lokaltext(R.string.kt_mt_bedienungshilfe_neu)
        Ereignisart.ZUGRIFF_NEU -> Lokaltext(R.string.kt_mt_zugriff_neu)
        Ereignisart.GERAETEADMIN_NEU -> Lokaltext(R.string.kt_mt_geraeteadmin_neu)
        Ereignisart.AUTOFILL_NEU -> Lokaltext(R.string.kt_mt_autofill_neu)
        Ereignisart.OVERLAY_NEU -> Lokaltext(R.string.kt_mt_overlay_neu)
        Ereignisart.ADB_AN -> Lokaltext(R.string.kt_mt_adb_an)
        Ereignisart.NUTZER_CA_NEU -> Lokaltext(R.string.kt_mt_nutzer_ca_neu)
        Ereignisart.STANDARD_APP_GEAENDERT -> Lokaltext(R.string.kt_mt_standard_app_geaendert)
        Ereignisart.DATENTRAEGER_EIN -> Lokaltext(R.string.kt_mt_datentraeger_ein)
        Ereignisart.DATENTRAEGER_AUS -> Lokaltext(R.string.kt_mt_datentraeger_aus)
        Ereignisart.UHR_VERSTELLT -> Lokaltext(R.string.kt_mt_uhr_verstellt)
        Ereignisart.SOLL_ABWEICHUNG -> Lokaltext(R.string.kt_mt_soll_abweichung)
        Ereignisart.USB_BEI_SPERRE -> Lokaltext(R.string.kt_mt_usb_bei_sperre)
        Ereignisart.PROTOKOLL_BRUCH -> Lokaltext(R.string.kt_mt_protokoll_bruch)
        Ereignisart.FEHLVERSUCH -> Lokaltext(R.string.kt_mt_fehlversuch)
        Ereignisart.FEHLVERSUCHE_SCHWELLE -> Lokaltext(R.string.kt_mt_fehlversuche_schwelle)
        Ereignisart.DISPLAYSPERRE_SCHWAECHER -> Lokaltext(R.string.kt_mt_displaysperre_schwaecher)
        Ereignisart.BIOMETRIE_NEU -> Lokaltext(R.string.kt_mt_biometrie_neu)
        Ereignisart.ABGESICHERTER_START -> Lokaltext(R.string.kt_mt_abgesicherter_start)
        Ereignisart.UNERWARTETER_NEUSTART -> Lokaltext(R.string.kt_mt_unerwarteter_neustart)
        Ereignisart.SIM_ENTNOMMEN_GESPERRT -> Lokaltext(R.string.kt_mt_sim_entnommen_gesperrt)
        Ereignisart.OFFLINE_SEIT -> Lokaltext(R.string.kt_mt_offline_seit)
        Ereignisart.NOTFALL_PIN -> Lokaltext(R.string.kt_mt_notfall_pin)
        Ereignisart.BILDSCHIRM_AUS -> Lokaltext(R.string.kt_mt_bildschirm_aus)
        Ereignisart.ENTSPERRT -> Lokaltext(R.string.kt_mt_entsperrt)
        Ereignisart.GESTARTET -> Lokaltext(R.string.kt_mt_gestartet)
        Ereignisart.LEIHNUTZER -> Lokaltext(
            if (e.nutzlast[SCHRITT] ==
                "angelegt") R.string.kt_mt_leihnutzer_angelegt else R.string.kt_mt_leihnutzer_gestartet,
        )
        Ereignisart.INSTALLER_AUFFAELLIG ->
            e.nutzlast[NAME]?.let { Lokaltext(R.string.kt_mt_installer_auffaellig, it) }
        Ereignisart.BLUETOOTH_KOPPLUNG -> Lokaltext(
            if (e.nutzlast[RICHTUNG] == "hinzu") R.string.kt_mt_bluetooth_hinzu else R.string.kt_mt_bluetooth_weg,
        )
        Ereignisart.TRACKER_NEU -> e.nutzlast[NAME]?.let { Lokaltext(R.string.kt_mt_tracker_neu, it) }
        // F-Rufumleitung (1.1.0)
        Ereignisart.RUFUMLEITUNG_AN -> Lokaltext(R.string.kt_mt_rufumleitung_an)
        Ereignisart.RUFUMLEITUNG_AUS -> Lokaltext(R.string.kt_mt_rufumleitung_aus)
        // F-Eingriffswerkzeuge (1.1.0)
        Ereignisart.EINGRIFFSWERKZEUG -> e.nutzlast[NAME]?.let { Lokaltext(R.string.kt_mt_eingriffswerkzeug, it) }
        Ereignisart.EINGRIFF_INDIZ -> Lokaltext(R.string.kt_mt_eingriff_indiz)
        // F-Kamera/Mikrofon bei Sperre (1.1.0)
        Ereignisart.KAMERA_BEI_SPERRE -> Lokaltext(R.string.kt_mt_kamera_sperre)
        Ereignisart.MIKROFON_BEI_SPERRE -> Lokaltext(R.string.kt_mt_mikrofon_sperre)
        // F-Bildschirmübertragung (1.1.0)
        Ereignisart.BILDSCHIRM_UEBERTRAGUNG -> Lokaltext(R.string.kt_mt_bildschirm_uebertragung)
        // F-WLAN-Wächter (1.1.0): der Titel des Zwillings hängt am Befund (Herabstufung).
        Ereignisart.WLAN_UNSICHER -> Lokaltext(R.string.kt_mt_wlan_unsicher)
        Ereignisart.WLAN_ZWILLING -> Lokaltext(
            if (Wlanbefund.ausText(e.nutzlast[BEFUND]) ==
                Wlanbefund.HERABSTUFUNG) R.string.kt_mt_wlan_herab else R.string.kt_mt_wlan_zwilling,
        )
        // F-Netzprotokoll-Auswertung (1.1.0): ein fester Titel je Art (der Befund steht im Text).
        Ereignisart.NETZ_NEUE_ZIELE -> Lokaltext(R.string.kt_mt_netz_neue_ziele)
        Ereignisart.NETZ_BEI_SPERRE -> Lokaltext(R.string.kt_mt_netz_bei_sperre)
        Ereignisart.NETZ_DNS_UMGEHUNG -> Lokaltext(R.string.kt_mt_netz_dns_umgehung)
    }

    /** B-7: Titel eines Sicherheitsprotokoll-Tags; deutsch = `Sicherheitstag.titel`. */
    @Suppress("CyclomaticComplexMethod", "LongMethod") // ein Zweig je Tag, bewusst ohne else
    @StringRes
    fun sicherheitstag(t: Sicherheitstag): Int = when (t) {
        Sicherheitstag.ADB_SHELL_INTERACTIVE -> R.string.kt_st_adb_shell_interactive
        Sicherheitstag.ADB_SHELL_CMD -> R.string.kt_st_adb_shell_cmd
        Sicherheitstag.SYNC_RECV_FILE -> R.string.kt_st_sync_recv_file
        Sicherheitstag.SYNC_SEND_FILE -> R.string.kt_st_sync_send_file
        Sicherheitstag.APP_PROCESS_START -> R.string.kt_st_app_process_start
        Sicherheitstag.KEYGUARD_DISMISSED -> R.string.kt_st_keyguard_dismissed
        Sicherheitstag.KEYGUARD_DISMISS_AUTH_ATTEMPT -> R.string.kt_st_keyguard_dismiss_auth_attempt
        Sicherheitstag.KEYGUARD_SECURED -> R.string.kt_st_keyguard_secured
        Sicherheitstag.OS_STARTUP -> R.string.kt_st_os_startup
        Sicherheitstag.OS_SHUTDOWN -> R.string.kt_st_os_shutdown
        Sicherheitstag.LOGGING_STARTED -> R.string.kt_st_logging_started
        Sicherheitstag.LOGGING_STOPPED -> R.string.kt_st_logging_stopped
        Sicherheitstag.MEDIA_MOUNT -> R.string.kt_st_media_mount
        Sicherheitstag.MEDIA_UNMOUNT -> R.string.kt_st_media_unmount
        Sicherheitstag.PASSWORD_CHANGED -> R.string.kt_st_password_changed
        Sicherheitstag.PASSWORD_EXPIRATION_SET -> R.string.kt_st_password_expiration_set
        Sicherheitstag.PASSWORD_COMPLEXITY_SET -> R.string.kt_st_password_complexity_set
        Sicherheitstag.MAX_SCREEN_LOCK_TIMEOUT_SET -> R.string.kt_st_max_screen_lock_timeout_set
        Sicherheitstag.MAX_PASSWORD_ATTEMPTS_SET -> R.string.kt_st_max_password_attempts_set
        Sicherheitstag.KEYGUARD_DISABLED_FEATURES_SET -> R.string.kt_st_keyguard_disabled_features_set
        Sicherheitstag.REMOTE_LOCK -> R.string.kt_st_remote_lock
        Sicherheitstag.WIPE_FAILURE -> R.string.kt_st_wipe_failure
        Sicherheitstag.KEY_GENERATED -> R.string.kt_st_key_generated
        Sicherheitstag.KEY_IMPORT -> R.string.kt_st_key_import
        Sicherheitstag.KEY_DESTRUCTION -> R.string.kt_st_key_destruction
        Sicherheitstag.CERT_AUTHORITY_INSTALLED -> R.string.kt_st_cert_authority_installed
        Sicherheitstag.CERT_AUTHORITY_REMOVED -> R.string.kt_st_cert_authority_removed
        Sicherheitstag.USER_RESTRICTION_ADDED -> R.string.kt_st_user_restriction_added
        Sicherheitstag.USER_RESTRICTION_REMOVED -> R.string.kt_st_user_restriction_removed
        Sicherheitstag.CAMERA_POLICY_SET -> R.string.kt_st_camera_policy_set
        Sicherheitstag.PASSWORD_COMPLEXITY_REQUIRED -> R.string.kt_st_password_complexity_required
        Sicherheitstag.WIFI_CONNECTION -> R.string.kt_st_wifi_connection
        Sicherheitstag.WIFI_DISCONNECTION -> R.string.kt_st_wifi_disconnection
        Sicherheitstag.BLUETOOTH_CONNECTION -> R.string.kt_st_bluetooth_connection
        Sicherheitstag.BLUETOOTH_DISCONNECTION -> R.string.kt_st_bluetooth_disconnection
        Sicherheitstag.PACKAGE_INSTALLED -> R.string.kt_st_package_installed
        Sicherheitstag.PACKAGE_UPDATED -> R.string.kt_st_package_updated
        Sicherheitstag.PACKAGE_UNINSTALLED -> R.string.kt_st_package_uninstalled
        Sicherheitstag.CERT_VALIDATION_FAILURE -> R.string.kt_st_cert_validation_failure
        Sicherheitstag.KEY_INTEGRITY_VIOLATION -> R.string.kt_st_key_integrity_violation
        Sicherheitstag.CRYPTO_SELF_TEST_COMPLETED -> R.string.kt_st_crypto_self_test_completed
        Sicherheitstag.BACKUP_SERVICE_TOGGLED -> R.string.kt_st_backup_service_toggled
        Sicherheitstag.NFC_ENABLED -> R.string.kt_st_nfc_enabled
        Sicherheitstag.NFC_DISABLED -> R.string.kt_st_nfc_disabled
        Sicherheitstag.PASSWORD_HISTORY_LENGTH_SET -> R.string.kt_st_password_history_length_set
        Sicherheitstag.LOG_BUFFER_SIZE_CRITICAL -> R.string.kt_st_log_buffer_size_critical
    }

    /** Tracker-Kategorie (16.10.2026); deutsch = `Trackerkategorie.titel`. */
    @StringRes
    fun trackerkategorie(k: Trackerkategorie): Int = when (k) {
        Trackerkategorie.ANALYTICS -> R.string.kt_tk_analytics
        Trackerkategorie.WERBUNG -> R.string.kt_tk_werbung
        Trackerkategorie.CRASH -> R.string.kt_tk_crash
        Trackerkategorie.PROFILING -> R.string.kt_tk_profiling
        Trackerkategorie.STANDORT -> R.string.kt_tk_standort
        Trackerkategorie.IDENTIFIKATION -> R.string.kt_tk_identifikation
    }
}

/**
 * Eine String-Ressource mit höchstens einem Argument; [argKern] = das Argument ist ein deutscher Kern-Text und wird
 * beim Anzeigen mit übersetzt (App-Namen dagegen nie).
 */
data class Lokaltext(@StringRes val res: Int, val arg: String? = null, val argKern: Boolean = false)

/** Der Text in [r] ohne Compose (D-1: Benachrichtigungen); [kern] übersetzt ein Kern-Argument wie [oder]. */
fun Lokaltext.text(r: Resources, kern: (String) -> String): String = when {
    arg == null -> r.getString(res)
    argKern -> r.getString(res, kern(arg))
    else -> r.getString(res, arg)
}

/** Anzeigename eines Wächters in der Sprache der Oberfläche. */
@Composable
fun Waechter.anzeigename(): String = stringResource(Kerntexte.waechter(this))

/** Die Quelle eines Ereignisses (Wächtername) lokalisiert; unbekannte Quellen unverändert. */
@Composable
fun quelleText(quelle: String): String =
    Kerntexte.waechterZuTitel(quelle)?.anzeigename() ?: quelle

/**
 * Der lokalisierte Text oder, ohne Zuordnung, der Kern-Text – **übersetzt** über [kernText] (C-3, Nachtest 24.10.2026:
 * „Sicherheitsprotokoll: ADB-Shell genutzt …“ hat keinen festen Titel und blieb im Wächter-Detail deutsch).
 */
@Composable
fun Lokaltext?.oder(kern: String): String = when {
    this == null -> kernText(kern)
    arg == null -> stringResource(res)
    argKern -> stringResource(res, kernText(arg))
    else -> stringResource(res, arg)
}

/** E-1 (Emulator-Nachtest 3, 24.10.2026): Texte der Einzelheiten der Meldung „Auffällige App“ (Appdetail). */
object Appdetailtexte {
    /** E-1: Stichpunkt eines App-Befunds ([Appbefund.kurz]) in den Einzelheiten der Meldung. */
    fun appbefundKurz(b: Appbefund): Int = when (b) {
        Appbefund.SIDELOAD -> R.string.kt_abk_sideload
        Appbefund.KEIN_STARTSYMBOL -> R.string.kt_abk_kein_startsymbol
        Appbefund.BEDIENUNGSHILFE -> R.string.kt_abk_bedienungshilfe
        Appbefund.OVERLAY -> R.string.kt_abk_overlay
        Appbefund.ADMIN -> R.string.kt_abk_admin
        Appbefund.INSTALLIEREN -> R.string.kt_abk_installieren
        Appbefund.NEUE_RECHTE -> R.string.kt_abk_neue_rechte
    }

    /** E-1: Quelle einer App ([Appquelle.text]) – dieselben Texte wie die Seite Apps. */
    fun appquelle(q: Appquelle): Int = when (q) {
        Appquelle.STORE -> R.string.apps_quelle_store
        Appquelle.SIDELOAD -> R.string.apps_quelle_sideload
        Appquelle.ANDERE -> R.string.apps_quelle_andere
        Appquelle.SYSTEM -> R.string.apps_quelle_system
    }
}
