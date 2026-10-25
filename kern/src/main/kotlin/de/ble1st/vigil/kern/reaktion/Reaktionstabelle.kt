package de.ble1st.vigil.kern.reaktion

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisart.ABGESICHERTER_START
import de.ble1st.vigil.kern.ereignis.Ereignisart.ADB_AN
import de.ble1st.vigil.kern.ereignis.Ereignisart.APP_AUFFAELLIG
import de.ble1st.vigil.kern.ereignis.Ereignisart.AUTOFILL_NEU
import de.ble1st.vigil.kern.ereignis.Ereignisart.BEDIENUNGSHILFE_NEU
import de.ble1st.vigil.kern.ereignis.Ereignisart.BILDSCHIRM_AUS
import de.ble1st.vigil.kern.ereignis.Ereignisart.BILDSCHIRM_UEBERTRAGUNG
import de.ble1st.vigil.kern.ereignis.Ereignisart.BIOMETRIE_NEU
import de.ble1st.vigil.kern.ereignis.Ereignisart.BLUETOOTH_KOPPLUNG
import de.ble1st.vigil.kern.ereignis.Ereignisart.DATENTRAEGER_AUS
import de.ble1st.vigil.kern.ereignis.Ereignisart.DATENTRAEGER_EIN
import de.ble1st.vigil.kern.ereignis.Ereignisart.DISPLAYSPERRE_SCHWAECHER
import de.ble1st.vigil.kern.ereignis.Ereignisart.EINGRIFFSWERKZEUG
import de.ble1st.vigil.kern.ereignis.Ereignisart.EINGRIFF_INDIZ
import de.ble1st.vigil.kern.ereignis.Ereignisart.ENTSPERRT
import de.ble1st.vigil.kern.ereignis.Ereignisart.FEHLVERSUCH
import de.ble1st.vigil.kern.ereignis.Ereignisart.FEHLVERSUCHE_SCHWELLE
import de.ble1st.vigil.kern.ereignis.Ereignisart.GERAETEADMIN_NEU
import de.ble1st.vigil.kern.ereignis.Ereignisart.GESTARTET
import de.ble1st.vigil.kern.ereignis.Ereignisart.INSTALLER_AUFFAELLIG
import de.ble1st.vigil.kern.ereignis.Ereignisart.KAMERA_BEI_SPERRE
import de.ble1st.vigil.kern.ereignis.Ereignisart.KENNUNG_GEAENDERT
import de.ble1st.vigil.kern.ereignis.Ereignisart.KONTO_GEAENDERT
import de.ble1st.vigil.kern.ereignis.Ereignisart.LEIHNUTZER
import de.ble1st.vigil.kern.ereignis.Ereignisart.MIKROFON_BEI_SPERRE
import de.ble1st.vigil.kern.ereignis.Ereignisart.NETZ_BEI_SPERRE
import de.ble1st.vigil.kern.ereignis.Ereignisart.NETZ_DNS_UMGEHUNG
import de.ble1st.vigil.kern.ereignis.Ereignisart.NETZ_NEUE_ZIELE
import de.ble1st.vigil.kern.ereignis.Ereignisart.NOTFALL_PIN
import de.ble1st.vigil.kern.ereignis.Ereignisart.NUTZER_CA_NEU
import de.ble1st.vigil.kern.ereignis.Ereignisart.OFFLINE_SEIT
import de.ble1st.vigil.kern.ereignis.Ereignisart.OVERLAY_NEU
import de.ble1st.vigil.kern.ereignis.Ereignisart.PROTOKOLL_BRUCH
import de.ble1st.vigil.kern.ereignis.Ereignisart.RUFUMLEITUNG_AN
import de.ble1st.vigil.kern.ereignis.Ereignisart.RUFUMLEITUNG_AUS
import de.ble1st.vigil.kern.ereignis.Ereignisart.SICHERHEITSPROTOKOLL
import de.ble1st.vigil.kern.ereignis.Ereignisart.SIM_ENTNOMMEN_GESPERRT
import de.ble1st.vigil.kern.ereignis.Ereignisart.SOLL_ABWEICHUNG
import de.ble1st.vigil.kern.ereignis.Ereignisart.STANDARD_APP_GEAENDERT
import de.ble1st.vigil.kern.ereignis.Ereignisart.TRACKER_NEU
import de.ble1st.vigil.kern.ereignis.Ereignisart.UHR_VERSTELLT
import de.ble1st.vigil.kern.ereignis.Ereignisart.UNERWARTETER_NEUSTART
import de.ble1st.vigil.kern.ereignis.Ereignisart.USB_BEI_SPERRE
import de.ble1st.vigil.kern.ereignis.Ereignisart.WLAN_UNSICHER
import de.ble1st.vigil.kern.ereignis.Ereignisart.WLAN_ZWILLING
import de.ble1st.vigil.kern.ereignis.Ereignisart.ZUGRIFF_NEU
import de.ble1st.vigil.kern.reaktion.Aktion.BT_AUS
import de.ble1st.vigil.kern.reaktion.Aktion.KIOSK_EIN
import de.ble1st.vigil.kern.reaktion.Aktion.MELDEN
import de.ble1st.vigil.kern.reaktion.Aktion.NEUSTART_BFU
import de.ble1st.vigil.kern.reaktion.Aktion.PAKETE_PAUSIEREN
import de.ble1st.vigil.kern.reaktion.Aktion.RECHTE_ENTZIEHEN
import de.ble1st.vigil.kern.reaktion.Aktion.RICHTLINIE_EIN
import de.ble1st.vigil.kern.reaktion.Aktion.SPERREN
import de.ble1st.vigil.kern.reaktion.Aktion.STUFE_ANHEBEN
import de.ble1st.vigil.kern.reaktion.Aktion.WLAN_AUS

/**
 * Reaktionstabelle (Plan §4.3, E-13): je [Ereignisart] die **erlaubte Aktionsmenge** und die
 * **Standardbelegung**. Der Nutzer wählt innerhalb der erlaubten Menge (Auftrag `Reaktionswahl`, nur Oberfläche
 * mit frischer PIN); jede Zeile steht hier ausdrücklich (`when` über alle 46 Arten, Konsist-Regel 4).
 *
 * Mengen:
 * * **Grundmenge** für jede Art außer der **Ausnahmeliste** [AUSNAHMEN_GRUNDMENGE]: `MELDEN`, `RICHTLINIE_EIN`,
 *   `STUFE_ANHEBEN`, `WLAN_AUS`, `BT_AUS`.
 * * **Zustandswechsel** (`ENTSPERRT`, `BILDSCHIRM_AUS`, `GESTARTET`): nur die Grundmenge – kein Sperren, kein
 *   Neustart (Schleifen, Plan §4.3).
 * * **Nach einem Neustart gemeldet** (`ABGESICHERTER_START`, `UNERWARTETER_NEUSTART`): Grundmenge + Sperren, kein
 *   Neustart (Schleifengefahr wie Warden `NEUSTART_SCHLEIFEN_AUSLOESER`).
 * * **Alle übrigen**: Grundmenge + `SPERREN` + `NEUSTART_BFU`.
 * * `KIOSK_EIN` nur bei `SIM_ENTNOMMEN_GESPERRT` und `OFFLINE_SEIT` (E-12).
 * * `PAKETE_PAUSIEREN`/`RECHTE_ENTZIEHEN` nur bei Arten mit Paket in der Nutzlast.
 * * `NOTFALL_PIN` (M5 Dl. 2, PN-1; **E-81**): nur `MELDEN` (stumm, `Meldekanal.STUMM`), `SPERREN`, `NEUSTART_BFU` –
 *   der Angreifer darf nichts sehen (kein Funk aus, keine Richtlinie, keine Stufe); Standard Melden + Neustart; nie
 *   Löschen.
 * * `LEIHNUTZER` (Leihnutzer angelegt/gestartet): nur `MELDEN` (HINWEIS, also nur Protokoll) – der Eigentümer startet
 *   ihn selbst mit PIN; eine Reaktion während des Nutzerwechsels (Richtlinie ein, Stufe, Funk aus) änderte den
 *   Hauptnutzer, während jemand anderes das Gerät hält. Zweite Art der Ausnahmeliste.
 *
 * * **F-Rufumleitung (1.1.0):** `RUFUMLEITUNG_AN` die volle Menge (ohne Paket), `RUFUMLEITUNG_AUS` (Hinweis) nur die
 *   Grundmenge; Standard beide nur Melden – die Abhilfe (Umleitung löschen) kann Vigil nicht selbst, Sperren oder
 *   Neustart helfen gegen eine Umleitung aus dem Netz nicht.
 * * **F-Eingriffswerkzeuge (1.1.0):** `EINGRIFFSWERKZEUG` (GEFAHR, mit Paket) die volle Menge **mit** Paket –
 *   Pausieren hält eine App mit Frida-Gadget oder ein Modul-Werkzeug an, Rechte entziehen begrenzt eine gehookte App;
 *   `EINGRIFF_INDIZ` (Systembau, ohne Paket) nur die Grundmenge (Sperren/Neustart ändern den Systembau nicht).
 *   Standard beide nur Melden: gegen ein aktives Root wirkt keine App-Reaktion (der Root-Dienst läuft unabhängig von
 *   der Verwaltungs-App), und ein bewusst genutztes Entwicklerwerkzeug soll nicht ungefragt pausiert werden.
 * * **F-Kamera/Mikrofon bei Sperre (1.1.0):** `KAMERA_BEI_SPERRE`/`MIKROFON_BEI_SPERRE` nur die Grundmenge, Standard
 *   nur Melden – Android verrät die App nicht (kein Pausieren, kein Rechte-Entzug), das Gerät ist schon gesperrt, und
 *   ein Neustart hielte die Aufnahme nur bis zum nächsten Start der App an. Wählbar bleiben etwa WLAN/Bluetooth aus.
 * * **F-Bildschirmübertragung (1.1.0):** `BILDSCHIRM_UEBERTRAGUNG` nur die Grundmenge, Standard nur Melden – darin
 *   „Richtlinie einschalten“ mit `screen_capture_disabled` (N5: auf Displays ohne sichere Ausgabe bleibt der Inhalt
 *   schwarz, über den einen Änderungspfad) und WLAN aus (beendet Miracast). Kein Paket (Kabel, Empfänger), Sperren
 *   hilft nicht (meist schon gesperrt), ein Neustart trennt kein Kabel; ungefragt soll Vigil die eigene Präsentation
 *   des Nutzers nicht abbrechen.
 * * **F-WLAN-Wächter (1.1.0):** `WLAN_UNSICHER` und `WLAN_ZWILLING` nur die Grundmenge, Standard nur Melden – darin
 *   „Richtlinie einschalten“ mit `wifi_min_security` („Nur gesicherte WLANs“: Android trennt offene und OWE-Netze und
 *   verbindet nicht mehr) bzw. `add_wifi_config_locked` („Keine neuen WLANs“) über den einen Änderungspfad, und
 *   „WLAN aus“ (`AndroidFunk`). Kein Paket (das Netz ist keine App), Sperren und Neustart trennen kein WLAN; ungefragt
 *   soll Vigil das Café-WLAN des Nutzers nicht abschalten.
 * * **F-Netzprotokoll-Auswertung (1.1.0):** `NETZ_NEUE_ZIELE`, `NETZ_BEI_SPERRE`, `NETZ_DNS_UMGEHUNG` die volle Menge
 *   **mit** Paket wie Eingriffswerkzeuge – Pausieren hält eine sendende App sofort an (über den bestehenden Paketpfad,
 *   Prüfstelle L3), Rechte entziehen begrenzt, was sie mitschicken kann. Standard nur Melden: neue Ziele sind meist ein
 *   Update, ein Browser mit „Sicherem DNS“ ist legitim – ungefragt soll Vigil keine App anhalten. Eine eigene Aktion
 *   „Mobilfunkdaten sperren“ (`Auftrag.Mobildaten`) gibt es bewusst nicht: sie ließe WLAN offen, bräuchte eine eigene
 *   Rücknahme und eine neue Aktion im Reaktionsmodell (Plan §4.3) – sie bleibt im Pro-App-Menü (PIN).
 *
 * Standard (Plan §4.3): `USB_BEI_SPERRE`, `FEHLVERSUCHE_SCHWELLE`, `NOTFALL_PIN` → Neustart (bei
 * `USB_BEI_SPERRE` nur mit Einzelschalter `forensik_schutz`), `SIM_ENTNOMMEN_GESPERRT` → Sperren, alle → Melden.
 */
object Reaktionstabelle {
    private val GRUND = setOf(MELDEN, RICHTLINIE_EIN, STUFE_ANHEBEN, WLAN_AUS, BT_AUS)
    private val VOLL = GRUND + SPERREN + NEUSTART_BFU
    private val NACH_NEUSTART = GRUND + SPERREN
    private val MIT_PAKET = VOLL + PAKETE_PAUSIEREN + RECHTE_ENTZIEHEN
    private val MIT_KIOSK = VOLL + KIOSK_EIN

    /** E-81: Notfall-PIN – still, ohne sichtbare Wirkung außer Sperren und Neustart. */
    private val STILL = setOf(MELDEN, SPERREN, NEUSTART_BFU)

    /** Leihnutzer: nur die Spur im Protokoll. */
    private val NUR_SPUR = setOf(MELDEN)

    /** E-81: Arten, die die Grundmenge **nicht** haben (ausdrückliche Ausnahmeliste, Eigenschaft PE-Z). */
    val AUSNAHMEN_GRUNDMENGE: Set<Ereignisart> = setOf(NOTFALL_PIN, LEIHNUTZER)

    /** Die Grundmenge (für jede Art außer [AUSNAHMEN_GRUNDMENGE]). */
    val GRUNDMENGE: Set<Aktion> = GRUND

    /** Erlaubte Aktionen je Art. */
    fun erlaubt(art: Ereignisart): Set<Aktion> = when (art) {
        BEDIENUNGSHILFE_NEU, ZUGRIFF_NEU, GERAETEADMIN_NEU, AUTOFILL_NEU, OVERLAY_NEU, APP_AUFFAELLIG -> MIT_PAKET
        ADB_AN, NUTZER_CA_NEU, SICHERHEITSPROTOKOLL, STANDARD_APP_GEAENDERT, KENNUNG_GEAENDERT, KONTO_GEAENDERT,
        DATENTRAEGER_EIN, DATENTRAEGER_AUS, UHR_VERSTELLT, SOLL_ABWEICHUNG, PROTOKOLL_BRUCH,
        -> VOLL
        USB_BEI_SPERRE, FEHLVERSUCH, FEHLVERSUCHE_SCHWELLE, DISPLAYSPERRE_SCHWAECHER, BIOMETRIE_NEU -> VOLL
        NOTFALL_PIN -> STILL
        SIM_ENTNOMMEN_GESPERRT, OFFLINE_SEIT -> MIT_KIOSK
        ABGESICHERTER_START, UNERWARTETER_NEUSTART -> NACH_NEUSTART
        BILDSCHIRM_AUS, ENTSPERRT, GESTARTET -> GRUND
        LEIHNUTZER -> NUR_SPUR
        // 16.10.2026: Herkunft und Tracker tragen ein Paket (Pausieren/Rechte wählbar), die Kopplung nicht.
        // F-Eingriffswerkzeuge (1.1.0): das Werkzeug ist eine App (Pausieren/Rechte wählbar), das Anzeichen
        // (Systembau, ohne Paket) nur die Grundmenge wie die Entwarnung der Rufumleitung.
        // F-Netzprotokoll-Auswertung (1.1.0): die auffällige App ist bekannt (Pausieren/Rechte wählbar).
        INSTALLER_AUFFAELLIG, TRACKER_NEU, EINGRIFFSWERKZEUG, NETZ_NEUE_ZIELE, NETZ_BEI_SPERRE, NETZ_DNS_UMGEHUNG,
        -> MIT_PAKET
        BLUETOOTH_KOPPLUNG, RUFUMLEITUNG_AN -> VOLL
        RUFUMLEITUNG_AUS, EINGRIFF_INDIZ -> GRUND
        // F-Kamera/Mikrofon bei Sperre (1.1.0): die App ist unbekannt (keine Paket-Reaktion); Sperren hilft nicht –
        // das Gerät ist schon gesperrt, ein Neustart beendet die Aufnahme nur bis zum nächsten Start der App.
        KAMERA_BEI_SPERRE, MIKROFON_BEI_SPERRE -> GRUND
        // F-Bildschirmübertragung (1.1.0): Richtlinie ein (N5) und WLAN aus wirken; Sperren/Neustart trennen nichts.
        // F-WLAN-Wächter (1.1.0): ebenso – Richtlinie ein (wifi_min_security, add_wifi_config_locked), WLAN aus.
        BILDSCHIRM_UEBERTRAGUNG, WLAN_UNSICHER, WLAN_ZWILLING -> GRUND
    }

    /** Standardbelegung je Art (⊆ [erlaubt], nie leer). */
    fun standard(art: Ereignisart): Set<Reaktion> = when (art) {
        USB_BEI_SPERRE, FEHLVERSUCHE_SCHWELLE, NOTFALL_PIN -> setOf(Reaktion(MELDEN), Reaktion(NEUSTART_BFU))
        SIM_ENTNOMMEN_GESPERRT -> setOf(Reaktion(MELDEN), Reaktion(SPERREN))
        BEDIENUNGSHILFE_NEU, ZUGRIFF_NEU, GERAETEADMIN_NEU, AUTOFILL_NEU, OVERLAY_NEU, APP_AUFFAELLIG, ADB_AN,
        NUTZER_CA_NEU, SICHERHEITSPROTOKOLL, STANDARD_APP_GEAENDERT, KENNUNG_GEAENDERT, KONTO_GEAENDERT,
        DATENTRAEGER_EIN, DATENTRAEGER_AUS, UHR_VERSTELLT, SOLL_ABWEICHUNG, PROTOKOLL_BRUCH, FEHLVERSUCH,
        DISPLAYSPERRE_SCHWAECHER, BIOMETRIE_NEU, ABGESICHERTER_START, UNERWARTETER_NEUSTART, OFFLINE_SEIT,
        BILDSCHIRM_AUS, ENTSPERRT, GESTARTET, LEIHNUTZER, INSTALLER_AUFFAELLIG, BLUETOOTH_KOPPLUNG, TRACKER_NEU,
        RUFUMLEITUNG_AN, RUFUMLEITUNG_AUS, EINGRIFFSWERKZEUG, EINGRIFF_INDIZ, KAMERA_BEI_SPERRE, MIKROFON_BEI_SPERRE,
        BILDSCHIRM_UEBERTRAGUNG, WLAN_UNSICHER, WLAN_ZWILLING, NETZ_NEUE_ZIELE, NETZ_BEI_SPERRE, NETZ_DNS_UMGEHUNG,
        -> setOf(Reaktion(MELDEN))
    }

    /** Warum [reaktionen] für [art] nicht zulässig sind; `null` = zulässig. */
    fun fehler(art: Ereignisart, reaktionen: Set<Reaktion>): String? {
        val fremd = reaktionen.map { it.aktion }.toSet() - erlaubt(art)
        if (reaktionen.isEmpty()) return "$art: mindestens eine Reaktion"
        return "$art: nicht erlaubt ${fremd.sorted()}".takeIf { fremd.isNotEmpty() }
    }
}

/** Die eingestellte Tabelle (Zustand, `:daten` in M2): fehlende Arten haben die Standardbelegung. */
data class Belegung(val je: Map<Ereignisart, Set<Reaktion>> = emptyMap()) {
    init {
        je.forEach { (art, r) ->
            val fehler = Reaktionstabelle.fehler(art, r)
            require(fehler == null) { fehler.orEmpty() }
        }
    }

    fun fuer(art: Ereignisart): Set<Reaktion> = je[art] ?: Reaktionstabelle.standard(art)

    /** Neue Belegung für [art]; gleich der Standardbelegung ⇒ der Eintrag entfällt („Standard wiederherstellen“). */
    fun mit(art: Ereignisart, reaktionen: Set<Reaktion>): Belegung =
        if (reaktionen == Reaktionstabelle.standard(art)) Belegung(je - art) else Belegung(je + (art to reaktionen))

    companion object {
        val STANDARD: Belegung = Belegung()
    }
}
