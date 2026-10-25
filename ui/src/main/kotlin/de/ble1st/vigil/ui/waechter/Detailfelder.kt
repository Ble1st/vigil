package de.ble1st.vigil.ui.waechter

import android.content.res.Resources
import androidx.annotation.StringRes
import de.ble1st.vigil.kern.ereignis.ANMELDESEITE
import de.ble1st.vigil.kern.ereignis.ANRUF
import de.ble1st.vigil.kern.ereignis.ANZAHL
import de.ble1st.vigil.kern.ereignis.AUFLOESUNG
import de.ble1st.vigil.kern.ereignis.AUFNAHMEQUELLE
import de.ble1st.vigil.kern.ereignis.BAND
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.BILDSCHIRM
import de.ble1st.vigil.kern.ereignis.BILDSCHIRMAUFNAHME
import de.ble1st.vigil.kern.ereignis.BISHER
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.DIENST
import de.ble1st.vigil.kern.ereignis.DISPLAYART
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.FRIST
import de.ble1st.vigil.kern.ereignis.FRUEHER
import de.ble1st.vigil.kern.ereignis.GESPERRT
import de.ble1st.vigil.kern.ereignis.HERKUNFT
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.KENNUNG
import de.ble1st.vigil.kern.ereignis.MINDESTSICHERHEIT
import de.ble1st.vigil.kern.ereignis.MINUTEN
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.NETZ
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.ereignis.RICHTUNG
import de.ble1st.vigil.kern.ereignis.ROLLE
import de.ble1st.vigil.kern.ereignis.SCHRITT
import de.ble1st.vigil.kern.ereignis.SEKUNDEN
import de.ble1st.vigil.kern.ereignis.SHA256
import de.ble1st.vigil.kern.ereignis.SICHER
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import de.ble1st.vigil.kern.ereignis.SLOT
import de.ble1st.vigil.kern.ereignis.SPRUNG_MS
import de.ble1st.vigil.kern.ereignis.STUMM
import de.ble1st.vigil.kern.ereignis.TAG
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.ereignis.WLANSTANDARD
import de.ble1st.vigil.kern.ereignis.ZIEL
import de.ble1st.vigil.ui.R

/**
 * **C-4 (Emulator-Nachtest 24.10.2026): Beschriftungen der Detaildaten einer Meldung.** Das Meldungsdetail zeigte die
 * Nutzlast mit ihren gespeicherten Schlüsseln (`reparatur: …`, deutsch auch in englischer Oberfläche) und die Art als
 * Enum-Namen (`type: UNERWARTETER_NEUSTART`). Jetzt trägt jedes bekannte Feld eine Beschriftung in der Sprache der
 * Oberfläche (de/en), die Art ihren Anzeigenamen ([Reaktionstexte.art]); der Wert geht wie bisher durch die
 * Übersetzung der Kern-Texte. Ein unbekannter Schlüssel bleibt als Rohkennung stehen (nie ein falscher Text).
 *
 * Die Schlüssel sind gespeichert (Protokoll) – nie umbenennen. `phase`, `reparatur` und `anlass` stehen hier als Text,
 * weil ihre Konstanten in `:kern/waechter`, `:laufzeit` bzw. privat liegen. `KernuebersetzungTest` prüft, dass jeder
 * Nutzlast-Schlüssel der Erzeuger-Quelltexte hier eine Beschriftung hat.
 */
object Detailfelder {
    /** Gespeicherter Nutzlast-Schlüssel → Beschriftung. */
    val FELDER: Map<String, Int> = mapOf(
        PAKET to R.string.m_feld_paket,
        BEFUND to R.string.m_feld_befund,
        SHA256 to R.string.m_feld_sha256,
        TAG to R.string.m_feld_tag,
        ROLLE to R.string.m_feld_rolle,
        KENNUNG to R.string.m_feld_kennung,
        RICHTUNG to R.string.m_feld_richtung,
        SPRUNG_MS to R.string.m_feld_sprung,
        IDS to R.string.m_feld_ids,
        ANZAHL to R.string.m_feld_anzahl,
        MINUTEN to R.string.m_feld_minuten,
        NAME to R.string.m_feld_name,
        DETAIL to R.string.m_feld_detail,
        TEXT to R.string.m_feld_text,
        HERKUNFT to R.string.m_feld_herkunft,
        FRIST to R.string.m_feld_frist,
        SCHRITT to R.string.m_feld_schritt,
        // F-Rufumleitung (1.1.0): SIM-Slot (1-basiert).
        SLOT to R.string.m_feld_slot,
        // F-Kamera/Mikrofon bei Sperre (1.1.0): Bildschirm (an/aus), Dauer bis zur Meldung, Anruf, stumm, Quelle.
        BILDSCHIRM to R.string.m_feld_bildschirm,
        SEKUNDEN to R.string.m_feld_sekunden,
        ANRUF to R.string.m_feld_anruf,
        STUMM to R.string.m_feld_stumm,
        AUFNAHMEQUELLE to R.string.m_feld_aufnahmequelle,
        // F-Bildschirmübertragung (1.1.0): Kennung und Art des Ziels, Auflösung, sichere Ausgabe, gesperrt, N5.
        ZIEL to R.string.m_feld_ziel,
        DISPLAYART to R.string.m_feld_displayart,
        AUFLOESUNG to R.string.m_feld_aufloesung,
        SICHER to R.string.m_feld_sicher,
        GESPERRT to R.string.m_feld_gesperrt,
        BILDSCHIRMAUFNAHME to R.string.m_feld_bildschirmaufnahme,
        // F-WLAN-Wächter (1.1.0): Sicherheitsart jetzt und zuvor, Band, Standard, Anmeldeseite, Richtlinie, Prüfwert.
        SICHERHEIT to R.string.m_feld_sicherheit,
        FRUEHER to R.string.m_feld_frueher,
        BAND to R.string.m_feld_band,
        WLANSTANDARD to R.string.m_feld_wlanstandard,
        ANMELDESEITE to R.string.m_feld_anmeldeseite,
        MINDESTSICHERHEIT to R.string.m_feld_mindestsicherheit,
        NETZ to R.string.m_feld_netz,
        // F-Netzprotokoll-Auswertung (1.1.0): Dienst (Etikett) und Vergleichswert aus Grundlinie bzw. Lernzeit.
        DIENST to R.string.m_feld_dienst,
        BISHER to R.string.m_feld_bisher,
        "phase" to R.string.m_feld_phase,
        "reparatur" to R.string.m_feld_reparatur,
        "anlass" to R.string.m_feld_anlass,
    )

    /** Beschriftung des Felds [schluessel]; `null` = unbekannt (Rohkennung anzeigen). */
    @StringRes
    fun feld(schluessel: String): Int? = FELDER[schluessel]

    /**
     * Die Zeilen der Detaildaten von [e] („Beschriftung: Wert“) in der Sprache von [r]; [kern] übersetzt den Wert
     * (deutsch: unverändert). **H-1 (Emulator-Nachtest 6, 24.10.2026):** auch die Werte selbst gehen durch die
     * Übersetzung – feste Kern-Werte wie `richtung = hinzu|weg`, `frist = offen|abgelaufen`, `schritt =
     * angelegt|gestartet` haben eine Vorlage („Direction: added“ statt „Direction: hinzu“); `NachtestSechsTest`
     * prüft jeden Nutzlast-Wert jeder Ereignisart der Erzeuger.
     */
    fun zeilen(e: Ereignis, r: Resources, kern: (String) -> String): List<String> =
        Meldetexte.anzeigeNutzlast(e).map { (k, v) ->
            r.getString(R.string.m_daten_feld, feld(k)?.let(r::getString) ?: k, kern(v))
        }
}
