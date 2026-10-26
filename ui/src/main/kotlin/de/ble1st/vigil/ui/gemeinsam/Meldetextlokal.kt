package de.ble1st.vigil.ui.gemeinsam

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.kern.auswertung.Netzbefund
import de.ble1st.vigil.kern.ereignis.ANMELDESEITE
import de.ble1st.vigil.kern.ereignis.ANRUF
import de.ble1st.vigil.kern.ereignis.ANZAHL
import de.ble1st.vigil.kern.ereignis.AUFLOESUNG
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.BILDSCHIRM
import de.ble1st.vigil.kern.ereignis.BILDSCHIRMAUFNAHME
import de.ble1st.vigil.kern.ereignis.BISHER
import de.ble1st.vigil.kern.ereignis.DIENST
import de.ble1st.vigil.kern.ereignis.DISPLAYART
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.FRUEHER
import de.ble1st.vigil.kern.ereignis.GESPERRT
import de.ble1st.vigil.kern.ereignis.HERKUNFT
import de.ble1st.vigil.kern.ereignis.MINDESTSICHERHEIT
import de.ble1st.vigil.kern.ereignis.MINUTEN
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.RICHTUNG
import de.ble1st.vigil.kern.ereignis.ROLLE
import de.ble1st.vigil.kern.ereignis.SCHRITT
import de.ble1st.vigil.kern.ereignis.SEKUNDEN
import de.ble1st.vigil.kern.ereignis.SICHER
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import de.ble1st.vigil.kern.ereignis.STUMM
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.ereignis.WERT_AUS
import de.ble1st.vigil.kern.ereignis.WERT_JA
import de.ble1st.vigil.kern.ereignis.WERT_NEIN
import de.ble1st.vigil.kern.waechter.Displayart
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.ui.R

/**
 * **„Was ist passiert“ und „Was tun“ einer Meldung in der Sprache der Oberfläche** (B-7, Emulatortest 23.10.2026):
 * `:kern/Meldetexte` liefert beide nur deutsch. Hier dieselbe Auswahl je [Ereignisart] mit String-Ressourcen
 * (`strings_meldetexte.xml`, de = wörtlich der Kern-Text – `MeldetextlokalTest` vergleicht beide für jede Art);
 * Werte aus der Nutzlast (App-Name, Rolle, Anzahl) gehen als Argument hinein, ein freier Text der Nutzlast über
 * [Kernuebersetzung]. Vollständiges `when` ohne `else`: eine neue Ereignisart bricht den Bau, bis sie Texte hat.
 */
object Meldetextlokal {
    /** Der Text „Was ist passiert“; [t] übersetzt eine Ressource mit Argumenten, [kern] einen freien Kern-Text. */
    @Suppress("CyclomaticComplexMethod", "LongMethod") // ein Zweig je Ereignisart, bewusst ohne else
    fun text(e: Ereignis, t: (Int, Array<out Any>) -> String, kern: (String) -> String): String {
        val n = e.nutzlast
        val app = t(R.string.mx_app_name, arrayOf(n[NAME] ?: t(R.string.mx_eine_app_roh, emptyArray())))
        fun r(res: Int, vararg a: Any) = t(res, a)
        fun frei(fallback: Int, vararg a: Any) = n[TEXT]?.let(kern) ?: r(fallback, *a)
        return when (e.art) {
            Ereignisart.BEDIENUNGSHILFE_NEU -> r(R.string.mx_bedienungshilfe_neu, app)
            Ereignisart.ZUGRIFF_NEU -> r(R.string.mx_zugriff_neu, app)
            Ereignisart.GERAETEADMIN_NEU -> r(R.string.mx_geraeteadmin_neu, app)
            Ereignisart.AUTOFILL_NEU -> r(R.string.mx_autofill_neu, app)
            Ereignisart.OVERLAY_NEU -> r(R.string.mx_overlay_neu, app)
            Ereignisart.APP_AUFFAELLIG ->
                r(R.string.mx_satz, app, n[BEFUND]?.let(kern) ?: r(R.string.mx_ist_auffaellig))
            Ereignisart.ADB_AN -> r(R.string.mx_adb_an)
            Ereignisart.NUTZER_CA_NEU -> r(R.string.mx_nutzer_ca_neu, n[NAME] ?: r(R.string.mx_eine_app_roh))
            Ereignisart.SICHERHEITSPROTOKOLL -> r(
                R.string.mx_sicherheitsprotokoll,
                n[TEXT]?.let(kern) ?: r(R.string.mx_auffaelliger_eintrag),
                n[HERKUNFT]?.let(kern) ?: r(R.string.mx_laufend),
            )
            Ereignisart.STANDARD_APP_GEAENDERT ->
                r(R.string.mx_standard_app, n[ROLLE]?.let(kern) ?: r(R.string.mx_eine_rolle), app)
            Ereignisart.KENNUNG_GEAENDERT -> r(R.string.mx_punkt, frei(R.string.mx_kennung_geaendert))
            Ereignisart.KONTO_GEAENDERT -> if (n[RICHTUNG] == "hinzu") {
                r(R.string.mx_konto_hinzu, n[NAME] ?: r(R.string.mx_unbekannt))
            } else {
                r(R.string.mx_konto_weg, n[NAME] ?: r(R.string.mx_ein_konto))
            }
            Ereignisart.DATENTRAEGER_EIN -> r(R.string.mx_punkt, frei(R.string.mx_datentraeger_ein))
            Ereignisart.DATENTRAEGER_AUS -> r(R.string.mx_punkt, frei(R.string.mx_datentraeger_aus))
            Ereignisart.UHR_VERSTELLT -> r(R.string.mx_punkt, frei(R.string.mx_uhr_verstellt))
            Ereignisart.SOLL_ABWEICHUNG ->
                r(R.string.mx_soll_abweichung, n["reparatur"]?.let(kern) ?: r(R.string.mx_geprueft))
            Ereignisart.USB_BEI_SPERRE -> r(R.string.mx_usb_bei_sperre)
            Ereignisart.PROTOKOLL_BRUCH -> r(R.string.mx_protokoll_bruch)
            Ereignisart.FEHLVERSUCH -> frei(R.string.mx_fehlversuch, n[ANZAHL].toString())
            Ereignisart.FEHLVERSUCHE_SCHWELLE -> frei(
                if (n[ANZAHL] == EINS) R.string.mx_fehlversuche_schwelle_1 else R.string.mx_fehlversuche_schwelle,
                n[ANZAHL].toString(),
            )
            Ereignisart.DISPLAYSPERRE_SCHWAECHER -> frei(R.string.mx_displaysperre_schwaecher)
            Ereignisart.BIOMETRIE_NEU -> frei(R.string.mx_biometrie_neu)
            Ereignisart.ABGESICHERTER_START -> frei(R.string.mx_abgesicherter_start)
            Ereignisart.UNERWARTETER_NEUSTART -> frei(R.string.mx_unerwarteter_neustart)
            Ereignisart.SIM_ENTNOMMEN_GESPERRT -> frei(R.string.mx_sim_entnommen)
            Ereignisart.OFFLINE_SEIT ->
                frei(if (n[MINUTEN] ==
                    EINS) R.string.mx_offline_seit_1 else R.string.mx_offline_seit, n[MINUTEN] ?: "?")
            Ereignisart.NOTFALL_PIN -> r(R.string.mx_notfall_pin)
            Ereignisart.BILDSCHIRM_AUS -> zustandswechsel(R.string.mx_titel_bildschirm_aus, e, t, kern)
            Ereignisart.ENTSPERRT -> zustandswechsel(R.string.mx_titel_entsperrt, e, t, kern)
            Ereignisart.GESTARTET -> zustandswechsel(R.string.mx_titel_gestartet, e, t, kern)
            Ereignisart.LEIHNUTZER ->
                r(if (n[SCHRITT] == "angelegt") R.string.mx_leihnutzer_angelegt else R.string.mx_leihnutzer_gestartet)
            Ereignisart.INSTALLER_AUFFAELLIG ->
                r(R.string.mx_satz, app, n[BEFUND]?.let(kern) ?: r(R.string.mx_unbekannte_quelle))
            Ereignisart.BLUETOOTH_KOPPLUNG -> if (n[RICHTUNG] == "hinzu") {
                frei(R.string.mx_bluetooth_hinzu)
            } else {
                frei(R.string.mx_bluetooth_weg)
            }
            Ereignisart.TRACKER_NEU ->
                r(R.string.mx_tracker_neu, app, n[TEXT]?.let { trackerliste(it, kern) } ?: r(R.string.mx_siehe_scan))
            // F-Rufumleitung (1.1.0): der Erzeuger-Text („Rufumleitung in SIM-Slot 1 eingeschaltet …“) übersetzt.
            Ereignisart.RUFUMLEITUNG_AN -> r(R.string.mx_punkt, frei(R.string.mx_rufumleitung_an))
            Ereignisart.RUFUMLEITUNG_AUS -> r(R.string.mx_punkt, frei(R.string.mx_rufumleitung_aus))
            // F-Eingriffswerkzeuge (1.1.0): der Befund (Satzteil bzw. Satz) aus der Nutzlast übersetzt.
            Ereignisart.EINGRIFFSWERKZEUG ->
                r(R.string.mx_satz, app, n[BEFUND]?.let(kern) ?: r(R.string.mx_eingriffswerkzeug))
            Ereignisart.EINGRIFF_INDIZ -> r(R.string.mx_punkt, n[BEFUND]?.let(kern) ?: r(R.string.mx_eingriff_indiz))
            // F-Kamera/Mikrofon bei Sperre (1.1.0): dieselben Sätze wie `Meldetexte.sensortext`, aus Ressourcen.
            Ereignisart.KAMERA_BEI_SPERRE -> sensortext(n, t, kamera = true)
            Ereignisart.MIKROFON_BEI_SPERRE -> sensortext(n, t, kamera = false)
            // F-Bildschirmübertragung (1.1.0): dieselben Sätze wie `Meldetexte.uebertragungstext`, aus Ressourcen.
            Ereignisart.BILDSCHIRM_UEBERTRAGUNG -> uebertragungstext(n, t)
            // F-WLAN-Wächter (1.1.0): dieselben Sätze wie `Meldetexte.wlantext`/`zwillingstext`, aus Ressourcen.
            Ereignisart.WLAN_UNSICHER -> wlantext(n, t)
            Ereignisart.WLAN_ZWILLING -> zwillingstext(n, t, kern)
            // F-Netzprotokoll-Auswertung (1.1.0): dieselben Sätze wie `Meldetexte.netztext`, aus Ressourcen.
            Ereignisart.NETZ_NEUE_ZIELE, Ereignisart.NETZ_BEI_SPERRE, Ereignisart.NETZ_DNS_UMGEHUNG ->
                netztext(n, app, t, kern)
        }
    }

    /**
     * F-Netzprotokoll-Auswertung (1.1.0): ein Satz je Befund mit App, Zählern und Dienst (übersetzt) – deutsch wörtlich
     * `Meldetexte.netztext`; fehlende Werte „–“.
     */
    private fun netztext(
        n: Map<String, String>,
        app: String,
        t: (Int, Array<out Any>) -> String,
        kern: (String) -> String,
    ): String {
        val anzahl = n[ANZAHL] ?: Meldetexte.OHNE_WERT
        val bisher = n[BISHER] ?: Meldetexte.OHNE_WERT
        val dienst = n[DIENST]?.let(kern) ?: Meldetexte.OHNE_WERT
        val minuten = n[MINUTEN] ?: Meldetexte.OHNE_WERT
        return when (Netzbefund.ausText(n[BEFUND])) {
            Netzbefund.NEUE_ZIELE -> t(R.string.mx_na_neue_ziele, arrayOf(app, anzahl, bisher))
            Netzbefund.STILLE_APP -> t(R.string.mx_na_stille_app, arrayOf(app, anzahl))
            Netzbefund.OHNE_NAMEN -> t(R.string.mx_na_ohne_namen, arrayOf(app, anzahl, bisher))
            Netzbefund.SPERRE_ANSTIEG -> t(R.string.mx_na_sperre_anstieg, arrayOf(app, anzahl, bisher, minuten))
            Netzbefund.SPERRE_NEU -> t(R.string.mx_na_sperre_neu, arrayOf(app, anzahl))
            Netzbefund.DOT -> t(R.string.mx_na_dot, arrayOf(app, dienst, anzahl))
            Netzbefund.DOH_ADRESSE -> t(R.string.mx_na_doh_adresse, arrayOf(app, dienst, anzahl))
            Netzbefund.DOH_NAME -> t(R.string.mx_na_doh_name, arrayOf(app, dienst, anzahl))
            null -> t(R.string.mx_na_unbekannt, arrayOf(app))
        }
    }

    /**
     * F-WLAN-Wächter (1.1.0): Hauptsatz je Sicherheitsart, Lage beim Verbinden, Risiko, Anmeldeseite, umgangene
     * Richtlinie – deutsch wörtlich `Meldetexte.wlantext`.
     */
    private fun wlantext(n: Map<String, String>, t: (Int, Array<out Any>) -> String): String {
        val s = Wlansicherheit.ausText(n[SICHERHEIT])
        val haupt = when (s) {
            Wlansicherheit.OFFEN -> R.string.mx_wl_offen
            Wlansicherheit.WEP -> R.string.mx_wl_wep
            Wlansicherheit.OWE -> R.string.mx_wl_owe
            else -> R.string.mx_wl_unbekannt
        }
        val risiko = when (s) {
            Wlansicherheit.OFFEN -> R.string.mx_wl_risiko_offen
            Wlansicherheit.WEP -> R.string.mx_wl_risiko_wep
            Wlansicherheit.OWE -> R.string.mx_wl_risiko_owe
            else -> null
        }
        val zusatz = listOfNotNull(risiko?.let { t(it, emptyArray()) }) + wlanzusatz(n, s, t)
        return (listOf(wlansatz(t(haupt, emptyArray()), n, t)) + zusatz).joinToString(" ")
    }

    /**
     * F-WLAN-Wächter (1.1.0): Zwilling bzw. Herabstufung – seit 1.1.11 auch ein untergeschobenes gespeichertes WLAN
     * (F-WLAN-Standortrecht) – deutsch wörtlich `Meldetexte.zwillingstext`.
     */
    private fun zwillingstext(n: Map<String, String>, t: (Int, Array<out Any>) -> String, kern: (String) -> String):
        String {
        val befund = Wlanbefund.ausText(n[BEFUND])
        val vorher = n[FRUEHER]?.let(kern) ?: Meldetexte.OHNE_WERT
        val jetzt = n[SICHERHEIT]?.let(kern) ?: Meldetexte.OHNE_WERT
        val (hauptRes, musterRes) = when (befund) {
            Wlanbefund.HERABSTUFUNG -> R.string.mx_wl_herab to R.string.mx_wl_muster_herab
            Wlanbefund.KONFIGURATION -> R.string.mx_wl_konfig to R.string.mx_wl_muster_konfig
            else -> R.string.mx_wl_zwilling to R.string.mx_wl_muster_zwilling
        }
        val haupt = t(hauptRes, arrayOf(vorher, jetzt))
        val muster = t(musterRes, emptyArray())
        val zusatz = listOf(muster) + wlanzusatz(n, Wlansicherheit.ausText(n[SICHERHEIT]), t)
        return (listOf(wlansatz(haupt, n, t)) + zusatz).joinToString(" ")
    }

    /** F-WLAN-Wächter: der Satz mit der Lage beim Verbinden (unbekannt ⇒ ohne Lage). */
    private fun wlansatz(haupt: String, n: Map<String, String>, t: (Int, Array<out Any>) -> String): String {
        val lage = when (n[GESPERRT]) {
            WERT_JA -> R.string.mx_wl_gesperrt
            WERT_NEIN -> R.string.mx_bu_entsperrt
            else -> null
        }
        return lage?.let { t(R.string.mx_bu_satz_lage, arrayOf(haupt, t(it, emptyArray()))) }
            ?: t(R.string.mx_bu_satz, arrayOf(haupt))
    }

    /** F-WLAN-Wächter: Anmeldeseite und umgangene Richtlinie (nur bei offen/OWE). */
    private fun wlanzusatz(
        n: Map<String, String>,
        s: Wlansicherheit?,
        t: (Int, Array<out Any>) -> String,
    ): List<String> = listOfNotNull(
        t(R.string.mx_wl_anmeldeseite, emptyArray()).takeIf { n[ANMELDESEITE] == WERT_JA },
        t(R.string.mx_wl_umgangen, emptyArray()).takeIf {
            n[MINDESTSICHERHEIT] == WERT_JA && (s == Wlansicherheit.OFFEN || s == Wlansicherheit.OWE)
        },
    )

    /**
     * F-Bildschirmübertragung (1.1.0): Art des Ziels mit Name (Fremdtext, unübersetzt) und Auflösung, Lage beim
     * Erscheinen, Zusätze „keine sichere Ausgabe“ und „Bildschirmaufnahme gesperrt“ – deutsch wörtlich
     * `Meldetexte.uebertragungstext`.
     */
    private fun uebertragungstext(n: Map<String, String>, t: (Int, Array<out Any>) -> String): String {
        val art = Displayart.ausText(n[DISPLAYART])
        val name = n[NAME] ?: Meldetexte.OHNE_WERT
        val g = n[AUFLOESUNG] ?: Meldetexte.OHNE_WERT
        val haupt = when (art) {
            null -> t(R.string.mx_bu_unbekannt, arrayOf(name))
            Displayart.AUFNAHME -> t(R.string.mx_bu_aufnahme, emptyArray())
            else -> t(UEBERTRAGUNG_HAUPT.getValue(art), arrayOf(name, g))
        }
        val lage = uebertragungslage(n)
        val satz = lage?.let { t(R.string.mx_bu_satz_lage, arrayOf(haupt, t(it, emptyArray()))) }
            ?: t(R.string.mx_bu_satz, arrayOf(haupt))
        val zusatz = listOfNotNull(
            t(R.string.mx_bu_unsicher, emptyArray()).takeIf { n[SICHER] == WERT_NEIN && art != Displayart.AUFNAHME },
            t(R.string.mx_bu_n5, emptyArray()).takeIf { n[BILDSCHIRMAUFNAHME] == WERT_JA && n[SICHER] != WERT_JA },
        )
        return (listOf(satz) + zusatz).joinToString(" ")
    }

    /** F-Bildschirmübertragung: die Lage beim Erscheinen; `null` = nicht lesbar. */
    private fun uebertragungslage(n: Map<String, String>): Int? = when {
        n[GESPERRT] == WERT_JA && n[BILDSCHIRM] == WERT_AUS -> R.string.mx_bu_gesperrt_aus
        n[GESPERRT] == WERT_JA -> R.string.mx_bu_gesperrt
        n[GESPERRT] == WERT_NEIN -> R.string.mx_bu_entsperrt
        else -> null
    }

    /**
     * F-Kamera/Mikrofon bei Sperre (1.1.0): Sensor (Art), Dauer (sprachneutral „2 min 5 s“) und Bildschirm, dazu die
     * Zusätze „stummgeschaltet“ und „Anruf lief“ – deutsch wörtlich `Meldetexte.sensortext`.
     */
    private fun sensortext(n: Map<String, String>, t: (Int, Array<out Any>) -> String, kamera: Boolean): String {
        val d = n[SEKUNDEN]?.toLongOrNull()?.let(SensorWaechter::dauer)
        val haupt = when {
            d == null -> t(if (kamera) R.string.mx_kamera_sperre else R.string.mx_mikrofon_sperre, emptyArray())
            n[BILDSCHIRM] == WERT_AUS ->
                t(if (kamera) R.string.mx_kamera_sperre_aus else R.string.mx_mikrofon_sperre_aus, arrayOf(d))
            else -> t(if (kamera) R.string.mx_kamera_sperre_an else R.string.mx_mikrofon_sperre_an, arrayOf(d))
        }
        val zusatz = listOfNotNull(
            t(R.string.mx_sensor_stumm, emptyArray()).takeIf { !kamera && n[STUMM] == WERT_JA },
            t(R.string.mx_sensor_anruf, emptyArray()).takeIf { n[ANRUF] == WERT_JA },
        )
        return (listOf(haupt) + zusatz).joinToString(" ")
    }

    /** „Was tun“ je Art (feste Texte). */
    @Suppress("CyclomaticComplexMethod") // ein Zweig je Ereignisart, bewusst ohne else
    fun wasTun(e: Ereignis): Int = when (e.art) {
        Ereignisart.BEDIENUNGSHILFE_NEU -> R.string.mx_tun_bedienungshilfe_neu
        Ereignisart.ZUGRIFF_NEU -> R.string.mx_tun_zugriff_neu
        Ereignisart.GERAETEADMIN_NEU -> R.string.mx_tun_geraeteadmin_neu
        Ereignisart.AUTOFILL_NEU -> R.string.mx_tun_autofill_neu
        Ereignisart.OVERLAY_NEU -> R.string.mx_tun_overlay_neu
        Ereignisart.APP_AUFFAELLIG -> R.string.mx_tun_app_auffaellig
        Ereignisart.ADB_AN -> R.string.mx_tun_adb_an
        Ereignisart.NUTZER_CA_NEU -> R.string.mx_tun_nutzer_ca_neu
        Ereignisart.SICHERHEITSPROTOKOLL -> R.string.mx_tun_sicherheitsprotokoll
        Ereignisart.STANDARD_APP_GEAENDERT -> R.string.mx_tun_standard_app
        Ereignisart.KENNUNG_GEAENDERT -> R.string.mx_tun_kennung
        Ereignisart.KONTO_GEAENDERT ->
            if (e.nutzlast[RICHTUNG] == "hinzu") R.string.mx_tun_konto_hinzu else R.string.mx_tun_konto_weg
        Ereignisart.DATENTRAEGER_EIN -> R.string.mx_tun_datentraeger_ein
        Ereignisart.DATENTRAEGER_AUS -> R.string.mx_tun_datentraeger_aus
        Ereignisart.UHR_VERSTELLT -> R.string.mx_tun_uhr
        Ereignisart.SOLL_ABWEICHUNG -> R.string.mx_tun_soll_abweichung
        Ereignisart.USB_BEI_SPERRE -> R.string.mx_tun_usb_bei_sperre
        Ereignisart.PROTOKOLL_BRUCH -> R.string.mx_tun_protokoll_bruch
        Ereignisart.FEHLVERSUCH -> R.string.mx_tun_fehlversuch
        Ereignisart.FEHLVERSUCHE_SCHWELLE -> R.string.mx_tun_fehlversuche_schwelle
        Ereignisart.DISPLAYSPERRE_SCHWAECHER -> R.string.mx_tun_displaysperre
        Ereignisart.BIOMETRIE_NEU -> R.string.mx_tun_biometrie
        Ereignisart.ABGESICHERTER_START -> R.string.mx_tun_abgesicherter_start
        Ereignisart.UNERWARTETER_NEUSTART -> R.string.mx_tun_unerwarteter_neustart
        Ereignisart.SIM_ENTNOMMEN_GESPERRT -> R.string.mx_tun_sim
        Ereignisart.OFFLINE_SEIT -> R.string.mx_tun_offline
        Ereignisart.NOTFALL_PIN -> R.string.mx_tun_notfall_pin
        Ereignisart.BILDSCHIRM_AUS, Ereignisart.ENTSPERRT, Ereignisart.GESTARTET -> R.string.mx_tun_nichts
        Ereignisart.LEIHNUTZER -> R.string.mx_tun_leihnutzer
        Ereignisart.INSTALLER_AUFFAELLIG -> R.string.mx_tun_installer
        Ereignisart.BLUETOOTH_KOPPLUNG ->
            if (e.nutzlast[RICHTUNG] == "hinzu") R.string.mx_tun_bluetooth_hinzu else R.string.mx_tun_bluetooth_weg
        Ereignisart.TRACKER_NEU -> R.string.mx_tun_tracker
        Ereignisart.RUFUMLEITUNG_AN -> R.string.mx_tun_rufumleitung_an
        Ereignisart.RUFUMLEITUNG_AUS -> R.string.mx_tun_rufumleitung_aus
        Ereignisart.EINGRIFFSWERKZEUG -> R.string.mx_tun_eingriffswerkzeug
        Ereignisart.EINGRIFF_INDIZ -> R.string.mx_tun_eingriff_indiz
        Ereignisart.KAMERA_BEI_SPERRE -> R.string.mx_tun_kamera_sperre
        Ereignisart.MIKROFON_BEI_SPERRE -> R.string.mx_tun_mikrofon_sperre
        Ereignisart.BILDSCHIRM_UEBERTRAGUNG -> R.string.mx_tun_bildschirm_uebertragung
        Ereignisart.WLAN_UNSICHER -> R.string.mx_tun_wlan_unsicher
        Ereignisart.WLAN_ZWILLING -> when (Wlanbefund.ausText(e.nutzlast[BEFUND])) {
            Wlanbefund.HERABSTUFUNG -> R.string.mx_tun_wlan_herab
            Wlanbefund.KONFIGURATION -> R.string.mx_tun_wlan_konfig
            else -> R.string.mx_tun_wlan_zwilling
        }
        Ereignisart.NETZ_NEUE_ZIELE -> R.string.mx_tun_netz_neue_ziele
        Ereignisart.NETZ_BEI_SPERRE -> R.string.mx_tun_netz_bei_sperre
        Ereignisart.NETZ_DNS_UMGEHUNG -> R.string.mx_tun_netz_dns
    }

    /** F-1: Zähler genau 1 ⇒ Einzahl-Ressource `…_1` (deutsch wörtlich der Kern-Text). */
    private const val EINS = "1"

    /** F-Bildschirmübertragung (1.1.0): der Hauptsatz je Art eines Displays (Name, Auflösung). */
    private val UEBERTRAGUNG_HAUPT: Map<Displayart, Int> = mapOf(
        Displayart.EXTERN to R.string.mx_bu_extern,
        Displayart.UEBERTRAGUNG to R.string.mx_bu_uebertragung,
        Displayart.VIRTUELL to R.string.mx_bu_virtuell,
        Displayart.SIMULIERT to R.string.mx_bu_simuliert,
    )

    /**
     * G-2-Klasse (Emulator-Nachtest 5, 24.10.2026): „AppsFlyer (Profilbildung), Google AdMob (Werbung)“
     * (`Trackerscan.beschreibung`) – je Eintrag Name und Kategorie übersetzen (Eigennamen bleiben stehen).
     */
    private fun trackerliste(t: String, kern: (String) -> String): String {
        val eintraege = t.split(LISTE).map { KATEGORIE.matchEntire(it) }
        if (eintraege.any { it == null }) return kern(t)
        return eintraege.filterNotNull()
            .joinToString(LISTE) { m -> "${kern(m.groupValues[1])} (${kern(m.groupValues[2])})" }
    }

    private const val LISTE = ", "
    private val KATEGORIE = Regex("""(.+) \(([^()]+)\)""")

    private fun zustandswechsel(
        titel: Int,
        e: Ereignis,
        t: (Int, Array<out Any>) -> String,
        kern: (String) -> String,
    ): String = t(R.string.mx_zustandswechsel, arrayOf(t(titel, emptyArray()), kern(e.quelle)))
}

/** „Was ist passiert“ in der Sprache der Oberfläche (Deutsch: wörtlich `Meldetexte.fuer(e).text`). */
@Suppress("SpreadOperator") // getString nimmt die Werte nur als vararg
@Composable
fun meldungText(e: Ereignis): String {
    val k = LocalResources.current
    val kern = Kernuebersetzung.uebersetzer()
    return Meldetextlokal.text(e, { res, a -> k.getString(res, *a) }, kern)
}

/** „Was tun“ in der Sprache der Oberfläche (Deutsch: wörtlich `Meldetexte.fuer(e).wasTun`). */
@Composable
fun meldungWasTun(e: Ereignis): String = stringResource(Meldetextlokal.wasTun(e))
