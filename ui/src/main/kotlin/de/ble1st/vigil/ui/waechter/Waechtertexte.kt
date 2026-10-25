package de.ble1st.vigil.ui.waechter

import androidx.annotation.StringRes
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R

/**
 * Beschreibung je Wächter für das Detail (Texte in `strings_waechter.xml`). Der `when` ist vollständig ohne `else`:
 * ein neuer Wächter bricht den Bau, bis er einen Text hat.
 */
object Waechtertexte {
    @Suppress("CyclomaticComplexMethod") // ein Zweig je Wächter, bewusst ohne else
    @StringRes
    fun beschreibung(w: Waechter): Int = when (w) {
        Waechter.SOLL_ABGLEICH -> R.string.w_b_soll_abgleich
        Waechter.PROTOKOLLKETTE -> R.string.w_b_protokollkette
        Waechter.BOOT_ABGLEICH -> R.string.w_b_boot_abgleich
        Waechter.MELDER -> R.string.w_b_melder
        Waechter.BEDIENUNGSHILFEN -> R.string.w_b_bedienungshilfen
        Waechter.BENACHRICHTIGUNGSZUGRIFF -> R.string.w_b_benachrichtigungszugriff
        Waechter.GERAETEADMINS -> R.string.w_b_geraeteadmins
        Waechter.AUTOFILL -> R.string.w_b_autofill
        Waechter.OVERLAY -> R.string.w_b_overlay
        Waechter.INSTALL_ERLAUBNIS -> R.string.w_b_install_erlaubnis
        Waechter.ADB -> R.string.w_b_adb
        Waechter.NUTZER_CA -> R.string.w_b_nutzer_ca
        Waechter.SICHERHEITSPROTOKOLL -> R.string.w_b_sicherheitsprotokoll
        Waechter.STANDARD_APPS -> R.string.w_b_standard_apps
        Waechter.ZERO_TRUST -> R.string.w_b_zero_trust
        Waechter.APP_PRUEFUNG -> R.string.w_b_app_pruefung
        Waechter.BERECHTIGUNGEN -> R.string.w_b_berechtigungen
        Waechter.AUTO_REVOKE -> R.string.w_b_auto_revoke
        Waechter.KENNUNGEN -> R.string.w_b_kennungen
        Waechter.KONTEN -> R.string.w_b_konten
        Waechter.DATENTRAEGER -> R.string.w_b_datentraeger
        Waechter.UHR -> R.string.w_b_uhr
        Waechter.USB_AUTOSPERRE -> R.string.w_b_usb_autosperre
        Waechter.USB_FORENSIK -> R.string.w_b_usb_forensik
        Waechter.DIEBSTAHL_SPERRE -> R.string.w_b_diebstahl_sperre
        Waechter.INAKTIVITAET -> R.string.w_b_inaktivitaet
        Waechter.TAEGLICHER_NEUSTART -> R.string.w_b_taeglicher_neustart
        Waechter.TERMINE -> R.string.w_b_termine
        Waechter.FEHLVERSUCHE -> R.string.w_b_fehlversuche
        Waechter.DISPLAYSPERRE -> R.string.w_b_displaysperre
        Waechter.BIOMETRIE -> R.string.w_b_biometrie
        Waechter.BOOT_SPUR -> R.string.w_b_boot_spur
        Waechter.SIM_NOTSCHALTER -> R.string.w_b_sim_notschalter
        Waechter.OFFLINE -> R.string.w_b_offline
        Waechter.NETZWEG -> R.string.w_b_netzweg
        Waechter.FUNK_AUS -> R.string.w_b_funk_aus
        Waechter.KIOSK -> R.string.w_b_kiosk
        Waechter.AUSWEGE -> R.string.w_b_auswege
        Waechter.SELBSTUPDATE -> R.string.w_b_selbstupdate
        Waechter.DNS_GESUNDHEIT -> R.string.w_b_dns_gesundheit
        Waechter.PATCHSTAND -> R.string.w_b_patchstand
        Waechter.BOOT_INTEGRITAET -> R.string.w_b_boot_integritaet
        Waechter.INSTALLER_HERKUNFT -> R.string.w_b_installer_herkunft
        Waechter.BLUETOOTH_KOPPLUNG -> R.string.w_b_bluetooth_kopplung
        Waechter.TRACKER_SCAN -> R.string.w_b_tracker_scan
        Waechter.RUFUMLEITUNG -> R.string.w_b_rufumleitung
        Waechter.EINGRIFFSWERKZEUGE -> R.string.w_b_eingriffswerkzeuge
        Waechter.SENSOR_BEI_SPERRE -> R.string.w_b_sensor_sperre
        Waechter.BILDSCHIRM_UEBERTRAGUNG -> R.string.w_b_bildschirm_uebertragung
        Waechter.WLAN_SICHERHEIT -> R.string.w_b_wlan_sicherheit
        Waechter.NETZ_AUSWERTUNG -> R.string.w_b_netz_auswertung
    }
}
