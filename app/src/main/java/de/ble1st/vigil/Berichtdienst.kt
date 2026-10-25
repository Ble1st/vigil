package de.ble1st.vigil

import de.ble1st.vigil.kern.bericht.Berichtsfakten
import de.ble1st.vigil.kern.bericht.Berichtsform
import de.ble1st.vigil.kern.bericht.Berichtsformen
import de.ble1st.vigil.kern.bericht.Wochenbericht
import de.ble1st.vigil.kern.bericht.Wochenberichte
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.waechter.EingriffWaechter
import de.ble1st.vigil.kern.waechter.NetzauswertungWaechter
import de.ble1st.vigil.kern.waechter.RufumleitungWaechter
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.UebertragungWaechter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter

/**
 * **Wochenbericht** (#54, M6 Dl. 3, Warden `data/SecurityReport.kt`): sammelt die Berichtsfakten (Protokoll der
 * letzten 7 Tage, Zähler E-60/E-63/E-77, Wächter, Kette, Export, Stufe, Kiosk), legt den Bericht ab (letzte 8),
 * schreibt die Kurzzeile (Typ `BERICHT`) ins Protokoll und meldet im Kanal `bericht` (Antippen ⇒ Seite
 * Wochenbericht). Alles auf dem Strang aufrufen.
 */
class Berichtdienst(private val d: Dienste) {
    /**
     * Wochenlauf (7-d-Worker): Bericht erstellen, ablegen, protokollieren, **einmal** melden und die Zähler leeren.
     * [vonHand] = „Jetzt erstellen“ (Seite/Debug): ablegen ja, aber keine Benachrichtigung, Zähler bleiben stehen.
     */
    fun erstellen(vonHand: Boolean): Berichtsform {
        d.ereignisse.abschliessen()
        val b = bericht()
        val form = Berichtsformen.aus(b, vonHand)
        d.daten.berichte.ablegen(form)
        d.daten.protokoll.eintragen(Wochenberichte.eintrag(b, d.uhr.laufMs()))
        if (!vonHand) {
            d.ereignisse.zaehlerLeeren()
            d.melder.berichten(TITEL, b.kopfzeile, Meldeziel.WOCHENBERICHT)
        }
        return form
    }

    /**
     * Wochenlauf als Logzeile. M6-Gesamttest Befund 1: vor dem Abschluss der Einführung weder Bericht noch Meldung
     * (wie die Export-Erinnerung); die Zähler laufen weiter.
     */
    fun wochenlauf(): String {
        val eingefuehrt = runCatching { d.daten.einfuehrung.lesen().abgeschlossen }.getOrDefault(false)
        if (!eingefuehrt) return EINFUEHRUNG_OFFEN
        return "Wochenbericht: ${erstellen(vonHand = false).kopfzeile}"
    }

    /** Gespeicherte Berichte, neueste zuerst (`null` = unlesbar). */
    fun berichte(): List<Berichtsform>? = d.daten.berichte.berichte()

    /** Der Bericht über die letzten 7 Tage – ohne Seiteneffekte. */
    fun bericht(): Wochenbericht {
        val zeilen = runCatching {
            d.daten.protokollDatei.zeilen().filter { it.isNotEmpty() }.mapNotNull(Kette::lesen)
        }.getOrDefault(emptyList())
        val z = d.ereignisse.zaehler()
        val lage = d.export.exportlage()
        val f = Berichtsfakten(
            jetztWandMs = d.uhr.wandMs(),
            letzterExportWandMs = d.daten.export.letzterExportWandMs(),
            waechter = waechterbefunde(),
            kette = runCatching { d.daten.protokoll.pruefen() }.getOrElse { Kettenbefund.Unpruefbar("nicht lesbar") },
            gezaehlt = z.gezaehlt,
            exportOffeneZeilen = lage.offeneZeilen,
            exportGrenze = lage.grenze,
            entprellt = z.entprellt,
            wirkungen = z.wirkungen,
            // J-3 (Feature-Test 2, 1.1.2): Anzeigename („Stufe: Festung“) statt des rohen Namens.
            stufe = runCatching { d.daten.soll.lesen().wahl.stufe?.anzeigename }.getOrNull(),
            kioskAktiv = d.daten.kiosk.lesen().getOrNull()?.aktiv,
        )
        return Wochenberichte.erstellen(zeilen, f)
    }

    /**
     * Offene Ausfälle aus der Wächter-Gesundheit, der Ausweg-Zustand (#67) und – **F-Eingriffswerkzeuge (1.1.0)** – die
     * offenen Befunde des Wächters Eingriffswerkzeuge als Befunde. Die Eingriffs-Zeile steht in **jedem** Bericht,
     * solange ein Befund offen ist (nicht nur in der Woche, in der er auftauchte): ein Root-Werkzeug ist kein Ereignis
     * der Woche, sondern ein Zustand des Geräts.
     *
     * **F-Kamera/Mikrofon bei Sperre (1.1.0):** Zahl und Gesamtdauer der Sitzungen bei Sperre je Sensor in den letzten
     * 7 Tagen (`SensorWaechter.wochenzeile`) – nur, wenn es welche gab; die Meldungen zählt der Bericht über die
     * Titel.
     *
     * **F-Bildschirmübertragung (1.1.0):** neue Displays und Übertragungen der letzten 7 Tage je Lage (gesperrt/
     * entsperrt, `UebertragungWaechter.wochenzeile`) – nur, wenn es welche gab.
     *
     * **F-WLAN-Wächter (1.1.0):** unsichere WLAN-Verbindungen der letzten 7 Tage je Lage (`WlanWaechter.wochenzeile`) –
     * nur, wenn es welche gab.
     *
     * **F-Netzprotokoll-Auswertung (1.1.0):** Zahl der Apps mit neuen Zielen, Verkehr bei Sperre, DNS-Umgehung bzw.
     * vielen Verbindungen ohne DNS-Namen in den letzten 7 Tagen (`NetzauswertungWaechter.wochenzeile`) – nur, wenn es
     * welche gab; nie eine Domain.
     *
     * **B-2 (Feature-Test 1, 1.1.1):** Rufumleitung – eine eingeschaltete Umleitung in einer aktiven SIM
     * (`RufumleitungWaechter.wochenzeile`) steht wie ein offener Eingriffs-Befund in jedem Bericht, solange sie an ist.
     */
    private fun waechterbefunde(): List<Waechterbefund> {
        val g = runCatching { d.gesundheit.stand() }.getOrNull() ?: return emptyList()
        val jetzt = d.uhr.wandMs()
        val ausfaelle = Waechter.entries.mapNotNull { w ->
            val e = g.von(w)
            e.ausfall?.let { Waechterbefund(w.titel, Befundart.AUSFALL, it, e.ausfallSeitWandMs ?: jetzt, 0) }
        }
        val linien = runCatching { d.daten.grundlinien.lesen() }.getOrNull()
        val ruf = linien?.von(Waechter.RUFUMLEITUNG)
            ?.let(RufumleitungWaechter::wochenzeile)
            ?.let { Waechterbefund(Waechter.RUFUMLEITUNG.titel, Befundart.ZUSTAND, it, jetzt, 0) }
        val eingriff = linien?.von(Waechter.EINGRIFFSWERKZEUGE)
            ?.let(EingriffWaechter::wochenzeile)
            ?.let { Waechterbefund(Waechter.EINGRIFFSWERKZEUGE.titel, Befundart.ZUSTAND, it, jetzt, 0) }
        val sensoren = linien?.let { SensorWaechter.wochenzeile(it.von(Waechter.SENSOR_BEI_SPERRE), jetzt) }
            ?.let { Waechterbefund(Waechter.SENSOR_BEI_SPERRE.titel, Befundart.ZUSTAND, it, jetzt, 0) }
        val ziele = linien?.let { UebertragungWaechter.wochenzeile(it.von(Waechter.BILDSCHIRM_UEBERTRAGUNG), jetzt) }
            ?.let { Waechterbefund(Waechter.BILDSCHIRM_UEBERTRAGUNG.titel, Befundart.ZUSTAND, it, jetzt, 0) }
        val wlan = linien?.let { WlanWaechter.wochenzeile(it.von(Waechter.WLAN_SICHERHEIT), jetzt) }
            ?.let { Waechterbefund(Waechter.WLAN_SICHERHEIT.titel, Befundart.ZUSTAND, it, jetzt, 0) }
        val netz = NetzauswertungWaechter.wochenzeile(d.daten.netzverkehr.lesen().getOrNull(), jetzt)
            ?.let { Waechterbefund(Waechter.NETZ_AUSWERTUNG.titel, Befundart.ZUSTAND, it, jetzt, 0) }
        return ausfaelle + listOfNotNull(d.auswege.zustandsbefund(jetzt), ruf, eingriff, sensoren, ziele, wlan, netz)
    }

    companion object {
        const val TITEL: String = "Wochenbericht"
        const val EINFUEHRUNG_OFFEN: String = "Wochenbericht: Einführung offen – kein Bericht, keine Meldung"
    }
}
