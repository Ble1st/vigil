package de.ble1st.vigil.ui.waechter

import androidx.annotation.StringRes
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten

/** Was die Seite „Reaktionen“ (Plan §3.4, E-13) braucht; `:app` implementiert es. */
interface ReaktionenAbhaengigkeiten : NachweisAbhaengigkeiten {
    /** Die eingestellte Reaktionstabelle; `null` = nicht lesbar (dann ist nichts änderbar). */
    suspend fun reaktionsbelegung(): Belegung?
}

/** Eine Zeile der Tabelle: Art, jetzt wirksame Reaktionen, [eigen] = vom Standard abweichend gewählt. */
data class Reaktionszeile(val art: Ereignisart, val jetzt: Set<Reaktion>, val eigen: Boolean)

/**
 * Reine Regeln der Seite „Reaktionen“ (Tests ohne Android). Angeboten wird **nur die erlaubte Menge** der Art
 * (`Reaktionstabelle.erlaubt`, E-13/E-81) – eine Aktion außerhalb erscheint gar nicht, die Auswahl nimmt sie nicht an.
 */
object Reaktionenlogik {
    /** Gruppen der Tabelle: Schadsoftware (K-B), Gerät in fremder Hand (K-C), Zustandswechsel (+ Leihnutzer). */
    val ZUSTANDSWECHSEL: List<Ereignisart> =
        listOf(Ereignisart.BILDSCHIRM_AUS, Ereignisart.ENTSPERRT, Ereignisart.GESTARTET, Ereignisart.LEIHNUTZER)
    val FREMDE_HAND: List<Ereignisart> = listOf(
        Ereignisart.USB_BEI_SPERRE, Ereignisart.FEHLVERSUCH, Ereignisart.FEHLVERSUCHE_SCHWELLE,
        Ereignisart.DISPLAYSPERRE_SCHWAECHER, Ereignisart.BIOMETRIE_NEU, Ereignisart.ABGESICHERTER_START,
        Ereignisart.UNERWARTETER_NEUSTART, Ereignisart.SIM_ENTNOMMEN_GESPERRT, Ereignisart.OFFLINE_SEIT,
        Ereignisart.NOTFALL_PIN,
    )
    val SCHADSOFTWARE: List<Ereignisart> = Ereignisart.entries - FREMDE_HAND.toSet() - ZUSTANDSWECHSEL.toSet()

    fun zeilen(b: Belegung): List<Reaktionszeile> =
        Ereignisart.entries.map { Reaktionszeile(it, b.fuer(it), it in b.je) }

    /** Wählbare Aktionen ohne ID (Reihenfolge der Aktionen); `RICHTLINIE_EIN` hat ihre eigene ID-Liste. */
    fun angebot(art: Ereignisart): List<Aktion> =
        Aktion.entries.filter { it in Reaktionstabelle.erlaubt(art) && it != Aktion.RICHTLINIE_EIN }

    fun richtlinieMoeglich(art: Ereignisart): Boolean = Aktion.RICHTLINIE_EIN in Reaktionstabelle.erlaubt(art)

    /** Nimmt [r] nur an, wenn die Aktion zur erlaubten Menge der Art gehört. */
    fun umschalten(art: Ereignisart, auswahl: Set<Reaktion>, r: Reaktion): Set<Reaktion> = when {
        r.aktion !in Reaktionstabelle.erlaubt(art) -> auswahl
        r in auswahl -> auswahl - r
        else -> auswahl + r
    }

    /** `KIOSK_EIN` (SIM, Offline – E-12): Kiosk „Streng“, ohne bestätigten Notruf verweigert (E-33). */
    fun kioskHinweis(a: Aktion): Boolean = a == Aktion.KIOSK_EIN

    /** E-81: Notfall-PIN meldet stumm (keine Benachrichtigung). */
    fun stumm(art: Ereignisart): Boolean = art in Meldekanal.STUMM
}

/** Klartexte der Arten und Aktionen (`strings_reaktionen.xml`); `when` ohne `else` – neue Arten brechen den Bau. */
object Reaktionstexte {
    @Suppress("CyclomaticComplexMethod") // ein Zweig je Ereignisart
    @StringRes
    fun art(a: Ereignisart): Int = when (a) {
        Ereignisart.BEDIENUNGSHILFE_NEU -> R.string.ea_bedienungshilfe_neu
        Ereignisart.ZUGRIFF_NEU -> R.string.ea_zugriff_neu
        Ereignisart.GERAETEADMIN_NEU -> R.string.ea_geraeteadmin_neu
        Ereignisart.AUTOFILL_NEU -> R.string.ea_autofill_neu
        Ereignisart.OVERLAY_NEU -> R.string.ea_overlay_neu
        Ereignisart.APP_AUFFAELLIG -> R.string.ea_app_auffaellig
        Ereignisart.ADB_AN -> R.string.ea_adb_an
        Ereignisart.NUTZER_CA_NEU -> R.string.ea_nutzer_ca_neu
        Ereignisart.SICHERHEITSPROTOKOLL -> R.string.ea_sicherheitsprotokoll
        Ereignisart.STANDARD_APP_GEAENDERT -> R.string.ea_standard_app_geaendert
        Ereignisart.KENNUNG_GEAENDERT -> R.string.ea_kennung_geaendert
        Ereignisart.KONTO_GEAENDERT -> R.string.ea_konto_geaendert
        Ereignisart.DATENTRAEGER_EIN -> R.string.ea_datentraeger_ein
        Ereignisart.DATENTRAEGER_AUS -> R.string.ea_datentraeger_aus
        Ereignisart.UHR_VERSTELLT -> R.string.ea_uhr_verstellt
        Ereignisart.SOLL_ABWEICHUNG -> R.string.ea_soll_abweichung
        Ereignisart.PROTOKOLL_BRUCH -> R.string.ea_protokoll_bruch
        Ereignisart.USB_BEI_SPERRE -> R.string.ea_usb_bei_sperre
        Ereignisart.FEHLVERSUCH -> R.string.ea_fehlversuch
        Ereignisart.FEHLVERSUCHE_SCHWELLE -> R.string.ea_fehlversuche_schwelle
        Ereignisart.DISPLAYSPERRE_SCHWAECHER -> R.string.ea_displaysperre_schwaecher
        Ereignisart.BIOMETRIE_NEU -> R.string.ea_biometrie_neu
        Ereignisart.ABGESICHERTER_START -> R.string.ea_abgesicherter_start
        Ereignisart.UNERWARTETER_NEUSTART -> R.string.ea_unerwarteter_neustart
        Ereignisart.SIM_ENTNOMMEN_GESPERRT -> R.string.ea_sim_entnommen_gesperrt
        Ereignisart.OFFLINE_SEIT -> R.string.ea_offline_seit
        Ereignisart.NOTFALL_PIN -> R.string.ea_notfall_pin
        Ereignisart.BILDSCHIRM_AUS -> R.string.ea_bildschirm_aus
        Ereignisart.ENTSPERRT -> R.string.ea_entsperrt
        Ereignisart.GESTARTET -> R.string.ea_gestartet
        Ereignisart.LEIHNUTZER -> R.string.ea_leihnutzer
        Ereignisart.INSTALLER_AUFFAELLIG -> R.string.ea_installer_auffaellig
        Ereignisart.BLUETOOTH_KOPPLUNG -> R.string.ea_bluetooth_kopplung
        Ereignisart.TRACKER_NEU -> R.string.ea_tracker_neu
        Ereignisart.RUFUMLEITUNG_AN -> R.string.ea_rufumleitung_an
        Ereignisart.RUFUMLEITUNG_AUS -> R.string.ea_rufumleitung_aus
        Ereignisart.EINGRIFFSWERKZEUG -> R.string.ea_eingriffswerkzeug
        Ereignisart.EINGRIFF_INDIZ -> R.string.ea_eingriff_indiz
        Ereignisart.KAMERA_BEI_SPERRE -> R.string.ea_kamera_sperre
        Ereignisart.MIKROFON_BEI_SPERRE -> R.string.ea_mikrofon_sperre
        Ereignisart.BILDSCHIRM_UEBERTRAGUNG -> R.string.ea_bildschirm_uebertragung
        Ereignisart.WLAN_UNSICHER -> R.string.ea_wlan_unsicher
        Ereignisart.WLAN_ZWILLING -> R.string.ea_wlan_zwilling
        Ereignisart.NETZ_NEUE_ZIELE -> R.string.ea_netz_neue_ziele
        Ereignisart.NETZ_BEI_SPERRE -> R.string.ea_netz_bei_sperre
        Ereignisart.NETZ_DNS_UMGEHUNG -> R.string.ea_netz_dns_umgehung
    }

    @StringRes
    fun aktion(a: Aktion): Int = when (a) {
        Aktion.MELDEN -> R.string.ak_melden
        Aktion.SPERREN -> R.string.ak_sperren
        Aktion.NEUSTART_BFU -> R.string.ak_neustart_bfu
        Aktion.RICHTLINIE_EIN -> R.string.ak_richtlinie_ein
        Aktion.STUFE_ANHEBEN -> R.string.ak_stufe_anheben
        Aktion.WLAN_AUS -> R.string.ak_wlan_aus
        Aktion.BT_AUS -> R.string.ak_bt_aus
        Aktion.KIOSK_EIN -> R.string.ak_kiosk_ein
        Aktion.PAKETE_PAUSIEREN -> R.string.ak_pakete_pausieren
        Aktion.RECHTE_ENTZIEHEN -> R.string.ak_rechte_entziehen
    }
}
