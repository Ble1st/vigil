package de.ble1st.vigil.kern.bericht

import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisnamen
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ereignis.Zaehlerstand
import de.ble1st.vigil.kern.ereignis.Zusammenfassung
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.reaktion.ReaktionsWelt
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.FakeProtokollSchluessel
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.choice
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** J-3: Muster eines rohen Enum-Namens („UHR_VERSTELLT“, „ADB_AN“). */
private val ROH = Regex("[A-Z]{2,}_[A-Z_]+")

class WochenberichtTest {
    private val jetzt = Beispiele.JETZT
    private val schluessel = FakeProtokollSchluessel()

    private fun kette(eintraege: List<Eintrag>): List<Kettenzeile> {
        var kopf = Kettenkopf.LEER
        return eintraege.map { e -> Kette.anhaengen(kopf, e, schluessel)!!.also { kopf = Kette.kopf(it) } }
    }

    private fun ereignis(art: Ereignisart, wand: Long, stufe: Meldestufe = art.stufe) = Eintraege.ereignis(
        Ereignis(art, wand, 1, "Test", ReaktionsWelt.standardNutzlast(art), stufe),
    )

    private fun fakten(export: Long? = jetzt - Beispiele.TAG, waechter: List<Waechterbefund> = emptyList()) =
        Berichtsfakten(jetzt, export, waechter, Kettenbefund.Intakt(0))

    @Test
    fun `Zeitraum 7 Tage, Zaehlung je Art und Stufe, Hinweise der Woche`() {
        val alt = jetzt - 8 * Beispiele.TAG
        val zeilen = kette(
            listOf(
                ereignis(Ereignisart.ADB_AN, alt),
                ereignis(Ereignisart.ADB_AN, jetzt - 1000),
                ereignis(Ereignisart.KENNUNG_GEAENDERT, jetzt - 2000),
                ereignis(Ereignisart.KENNUNG_GEAENDERT, jetzt - 3000),
                ereignis(Ereignisart.UHR_VERSTELLT, jetzt - 4000),
                Eintraege.zusammenfassung(
                    Zusammenfassung(Ereignisart.FEHLVERSUCH, 37, jetzt - 5000, jetzt - 4000, Meldestufe.HINWEIS),
                    5,
                ),
                Eintraege.waechter(Waechterbefund("AutoRevoke", Befundart.ZUSTAND, "Auto-Revoke aus", jetzt - 100, 1)),
                Eintrag(Eintragstyp.EREIGNIS, jetzt - 50, 1, "kaputt"),
            ),
        )
        val b = Wochenberichte.erstellen(zeilen, fakten())
        assertEquals(7, b.zeilen)
        assertEquals(mapOf("EREIGNIS" to 5, "WAECHTER" to 1, "ZUSAMMENFASSUNG" to 1), b.jeTyp)
        val arten = mapOf(Ereignisart.ADB_AN to 1, Ereignisart.KENNUNG_GEAENDERT to 2, Ereignisart.UHR_VERSTELLT to 1)
        assertEquals(arten, b.jeArt)
        assertEquals(mapOf(Meldestufe.HINWEIS to 3, Meldestufe.GEFAHR to 1), b.jeStufe)
        assertEquals(1, b.unlesbar)
        assertEquals(37, b.zusammengefasst)
        val art = Ereignisart.KENNUNG_GEAENDERT
        val kennung = Ereignis(art, jetzt, 1, "Test", ReaktionsWelt.standardNutzlast(art))
        assertEquals(Hinweisgruppe("Test", Meldetexte.fuer(kennung).titel, 2), b.hinweise.first())
        assertEquals(3, b.hinweise.size)
        assertTrue(b.hinweisAbschnitt.startsWith("Hinweise der Woche: 4"))
        assertEquals("1 Gefahren in 7 Tagen", b.kopfzeile)
        assertEquals(1L, b.exportAlterTage)
        assertFalse(b.exportErinnerung)
        assertEquals(Eintragstyp.BERICHT, Wochenberichte.eintrag(b, 1).typ)
    }

    /**
     * **Feature-Test 4 (1.1.4):** „Permissions revoked: …lauscher (Notifications, Camera, Microphone) (2×)“ und
     * „… (Camera, Notifications, Microphone) (2×)“ standen als zwei Zeilen im Bericht – Kern-Text 1.1.3 (Namen nach
     * deutschem Namen) und gespeicherte Altform 1.1.2 (Kennungen). Derselbe Sachverhalt zählt jetzt in **einer** Zeile.
     */
    @Test
    fun `Feature-Test 4 - Rechte entzogen in jeder gespeicherten Form ist eine Hinweiszeile`() {
        val p = "de.ble1st.vigil.testapp.lauscher"
        val texte = listOf(
            "Rechte entzogen: $p (CAMERA, POST_NOTIFICATIONS, RECORD_AUDIO)",
            "Rechte entzogen: $p (CAMERA, POST_NOTIFICATIONS, RECORD_AUDIO)",
            "Rechte entzogen: $p (Benachrichtigungen, Kamera, Mikrofon)",
            "Rechte entzogen: $p (Kamera, Benachrichtigungen, Mikrofon)",
        )
        val zeilen = kette(
            texte.mapIndexed { i, t ->
                Eintraege.waechter(Waechterbefund("Berechtigungs-Wächter", Befundart.ZUSTAND, t, jetzt - 100 - i, 1))
            },
        )
        val b = Wochenberichte.erstellen(zeilen, fakten())
        assertEquals(
            listOf(
                Hinweisgruppe(
                    "Berechtigungs-Wächter (Zustand)", "Rechte entzogen: $p (Kamera, Benachrichtigungen, Mikrofon)", 4,
                ),
            ),
            b.hinweise,
        )
        assertTrue(b.hinweisAbschnitt.endsWith("(Kamera, Benachrichtigungen, Mikrofon) (4×)"), b.hinweisAbschnitt)
    }

    /**
     * **B-7 (Feature-Test 1, 1.1.1):** die Zählzeile je Art trug den Titel des **letzten** Ereignisses – „Möglicher
     * WLAN-Zwilling: 3“ zählte auch Herabstufungen. Jetzt: gleiche Titel bleiben; nur im App-Namen verschieden ⇒ „…“
     * statt des Namens; sonst die verschiedenen Titel, sortiert und mit „; “ verbunden.
     */
    @Test
    fun `B-7 Sammeltitel - gleich bleibt, verschiedene Namen mit Auslassung, Zwilling und Herabstufung beide`() {
        val zwilling = Ereignis(
            Ereignisart.WLAN_ZWILLING, jetzt, 1, "Test",
            mapOf(BEFUND to Wlanbefund.ZWILLING.text, SICHERHEIT to Wlansicherheit.OFFEN.text), Meldestufe.GEFAHR,
        )
        val herab = zwilling.copy(
            nutzlast = mapOf(BEFUND to Wlanbefund.HERABSTUFUNG.text, SICHERHEIT to Wlansicherheit.PSK.text),
            stufe = Meldestufe.WARNUNG,
        )
        val tz = Meldetexte.fuer(zwilling).titel
        val th = Meldetexte.fuer(herab).titel
        assertTrue(tz != th)
        assertEquals(tz, Wochenberichte.sammeltitel(listOf(zwilling, zwilling)))
        val beide = "Möglicher WLAN-Zwilling; WLAN-Sicherheit herabgestuft"
        assertEquals(beide, Wochenberichte.sammeltitel(listOf(zwilling, herab, zwilling)))
        val a = Ereignis(
            Ereignisart.EINGRIFFSWERKZEUG, jetzt, 1, "Test", mapOf(PAKET to "a.b", BEFUND to "x", NAME to "App A"),
        )
        val b = a.copy(nutzlast = a.nutzlast + (PAKET to "c.d") + (NAME to "App B"))
        assertEquals("Eingriffswerkzeug: App A", Wochenberichte.sammeltitel(listOf(a, a)))
        assertEquals("Eingriffswerkzeug: …", Wochenberichte.sammeltitel(listOf(a, b)))
        // Im Bericht: die Zählzeile der Art.
        val zeilen = kette(listOf(Eintraege.ereignis(zwilling), Eintraege.ereignis(herab)))
        val bericht = Wochenberichte.erstellen(zeilen, fakten())
        assertEquals(beide, bericht.artTitel[Ereignisart.WLAN_ZWILLING])
        assertEquals(2, bericht.jeArt[Ereignisart.WLAN_ZWILLING])
    }

    @Test
    fun `Kopfzeile - Kette, Ausfall, Export-Erinnerung, ruhig`() {
        val ausfall = Waechterbefund("Bedienungshilfen", Befundart.AUSFALL, "Lesefehler", jetzt, 1)
        val leer = emptyList<Kettenzeile>()
        val bruch = Wochenberichte.erstellen(leer, fakten().copy(kette = Kettenbefund.Bruch(3, "MAC")))
        assertEquals("Protokollkette gebrochen – bitte prüfen", bruch.kopfzeile)
        val mitAusfall = Wochenberichte.erstellen(leer, fakten(waechter = listOf(ausfall)))
        assertEquals("1 Wächter ausgefallen", mitAusfall.kopfzeile)
        val ohneExport = Wochenberichte.erstellen(leer, fakten(export = null))
        assertTrue(ohneExport.exportErinnerung)
        assertEquals("Export älter als 30 Tage", ohneExport.kopfzeile)
        assertTrue(Wochenberichte.erstellen(leer, fakten(export = jetzt - 31 * Beispiele.TAG)).exportErinnerung)
        assertEquals("Keine Auffälligkeiten in den letzten 7 Tagen", Wochenberichte.erstellen(leer, fakten()).kopfzeile)
        assertTrue(Wochenberichte.erstellen(leer, fakten()).kurzzeile.contains("Kette intakt"))
    }

    @Test
    fun `E-63 Wochenbericht nennt die Zaehlerstaende der Zustandswechsel`() {
        val leer = emptyList<Kettenzeile>()
        val f = fakten().copy(gezaehlt = mapOf(Ereignisart.ENTSPERRT to 9L, Ereignisart.BILDSCHIRM_AUS to 12L))
        val b = Wochenberichte.erstellen(leer, f)
        assertEquals(mapOf(Ereignisart.BILDSCHIRM_AUS to 12L, Ereignisart.ENTSPERRT to 9L), b.gezaehlt)
        // J-3 (Feature-Test 2, 1.1.2): Anzeigenamen statt „BILDSCHIRM_AUS 12, ENTSPERRT 9“.
        assertTrue(b.kurzzeile.endsWith(" · gezählt Bildschirm aus 12, Gerät entsperrt 9")) { b.kurzzeile }
        assertFalse(Wochenberichte.erstellen(leer, fakten()).kurzzeile.contains("gezählt"))
    }

    /**
     * **J-3 (Feature-Test 2, 1.1.2):** jede Ereignisart – mit Protokollzeile (Ereignisse, Hinweise), nur gezählt und
     * entprellt ohne Zeile der Woche – erscheint im gespeicherten Bericht mit Anzeigenamen, nie roh (bis 1.1.1
     * „Entprellt (UHR_VERSTELLT): 4“, „gezählt BILDSCHIRM_AUS 12“, „Stufe: FESTUNG“). Die Oberfläche prüft dieselben
     * Zeilen in beiden Sprachen (`ui` `FeatureTestZweiTest`).
     */
    @Test
    fun `J-3 jede Art und die Stufe mit Anzeigenamen, kein roher Name in einer Zeile`() {
        val alle = Ereignisart.entries.associateWith { 3L }
        val f = fakten().copy(gezaehlt = alle, entprellt = alle, stufe = Stufe.FESTUNG.anzeigename)
        val ohneZeile = Berichtsformen.aus(Wochenberichte.erstellen(emptyList(), f), vonHand = true)
        val mitZeile = Ereignisart.entries.flatMap { a -> Meldestufe.entries.map { ereignis(a, jetzt - 60_000L, it) } }
        val voll = Berichtsformen.aus(Wochenberichte.erstellen(kette(mitZeile), f), vonHand = false)
        val zeilen = listOf(ohneZeile, voll).flatMap { b -> b.abschnitte.flatMap { it.zeilen } + b.kurzzeile }
        val namen = Ereignisart.entries.map { it.name } + Stufe.entries.map { it.name }
        zeilen.forEach { z ->
            assertFalse(ROH.containsMatchIn(z)) { z }
            namen.forEach { n -> assertFalse(Regex("\\b$n\\b").containsMatchIn(z)) { "$n in $z" } }
        }
        assertTrue("Entprellt (Uhr verstellt): 3" in ohneZeile.abschnitte.flatMap { it.zeilen })
        assertTrue("Stufe: Festung" in ohneZeile.abschnitte.flatMap { it.zeilen })
        // Jede Art hat ihren eigenen Namen (kein Rückfall, keine Doppelung).
        assertEquals(Ereignisart.entries.size, Ereignisart.entries.map(Ereignisnamen::von).toSet().size)
    }

    @Test
    fun `PE7 PB-W1 Wochenbericht-Zaehlungen summieren zur Zeilenzahl und zu den Zaehlern`() = fuerAlle(
        Arb.list(
            Arb.choice(
                arbitrary {
                    val wand = jetzt - Arb.long(0L..10 * Beispiele.TAG).bind()
                    ereignis(Arb.enum<Ereignisart>().bind(), wand, Arb.enum<Meldestufe>().bind())
                },
                arbitrary {
                    val wand = jetzt - Arb.long(0L..10 * Beispiele.TAG).bind()
                    Eintrag(Arb.enum<Eintragstyp>().bind(), wand, 1, "x${Arb.int(0..9).bind()}")
                },
            ),
            0..40,
        ),
    ) { eintraege ->
        val z = Zaehlerstand(
            gezaehlt = mapOf(Ereignisart.BILDSCHIRM_AUS to eintraege.size.toLong(), Ereignisart.ENTSPERRT to 0L),
            entprellt = mapOf(Ereignisart.USB_BEI_SPERRE to (eintraege.size % 3).toLong()),
            wirkungen = mapOf("diebstahl_sperre setzen" to (eintraege.size / 2).toLong()),
        )
        val f = fakten().copy(gezaehlt = z.gezaehlt, entprellt = z.entprellt, wirkungen = z.wirkungen)
        val b = Wochenberichte.erstellen(kette(eintraege), f)
        // PB-W1: die nur gezählten Vorgänge summieren genau zu den Zählern (Nullen fallen weg, nichts kommt dazu).
        assertEquals(z.summe, b.nurGezaehlt)
        assertTrue(b.gezaehlt.values.all { it > 0 } && b.entprellt.values.all { it > 0 })
        // Hinweise der Woche: genau die Gruppen aus HINWEIS-Ereignissen und Zuständen (Summe unten), nichts sonst.
        val form = Berichtsformen.aus(b, vonHand = false)
        val hinweisAbschnitt = form.abschnitte.single { it.titel == Berichtsformen.HINWEISE }
        assertEquals(maxOf(1, b.hinweise.size), hinweisAbschnitt.zeilen.size)
        val imZeitraum = eintraege.count { it.wandMs in (jetzt - Wochenberichte.ZEITRAUM_MS)..jetzt }
        assertEquals(imZeitraum, b.zeilen)
        assertEquals(b.zeilen, b.jeTyp.values.sum())
        assertEquals(b.jeTyp["EREIGNIS"] ?: 0, b.jeArt.values.sum() + b.unlesbar)
        assertEquals(b.jeArt.values.sum(), b.jeStufe.values.sum())
        val hinweise = b.hinweise.filterNot { it.bereich.endsWith("(Zustand)") }.sumOf { it.anzahl }
        assertEquals(b.jeStufe[Meldestufe.HINWEIS] ?: 0, hinweise)
    }

    @Test
    fun `Wochenbericht zaehlt Stufe, Aenderungen, Sicherheit, Kiosk und Ausfaelle der Woche`() {
        fun vorgang(text: String, ergebnis: String = "AUSFUEHREN") = Eintraege.vorgang(
            de.ble1st.vigil.kern.modell.Protokollzeile(
                de.ble1st.vigil.kern.modell.Zeilenart.VORGANG, 1, jetzt - 10, 1,
                de.ble1st.vigil.kern.modell.Herkunft.OBERFLAECHE, ergebnis, text,
            ),
        )
        val zeilen = kette(
            listOf(
                vorgang("Kiosk ein (STANDARD, Anlass Nutzer)"),
                vorgang("Kiosk ein (STRENG, Anlass Nutzer)", "VERWEIGERT"),
                vorgang("Kiosk aus"),
                Eintraege.text(Eintragstyp.SICHERHEIT, jetzt - 5, 1, "Export geschrieben"),
                Eintraege.waechter(Waechterbefund("Uhr", Befundart.AUSFALL, "Lesefehler", jetzt - 3, 1)),
                ereignis(Ereignisart.UHR_VERSTELLT, jetzt - 2),
                ereignis(Ereignisart.ADB_AN, jetzt - 1),
            ),
        )
        val f = fakten().copy(stufe = "ALLTAG", kioskAktiv = false, wirkungen = mapOf("kiosk setzen" to 2L))
        val b = Wochenberichte.erstellen(zeilen, f)
        assertEquals(1, b.kioskEin)
        assertEquals(1, b.kioskAus)
        assertEquals(3, b.aenderungen)
        assertEquals(1, b.sicherheit)
        assertEquals(1, b.ausfaelleWoche)
        val form = Berichtsformen.aus(b, vonHand = true)
        assertTrue(form.vonHand && form.auffaellig) // ADB_AN ist GEFAHR
        val texte = form.abschnitte.associate { it.titel to it.zeilen }
        assertTrue(texte.getValue(Berichtsformen.PROTOKOLL).contains("Stufe: ALLTAG"))
        assertTrue(texte.getValue(Berichtsformen.KIOSK).first().contains("gestartet: 1 · beendet: 1"))
        // H-3 (Emulator-Nachtest 6): Anzeigename statt Zählschlüssel „kiosk setzen“.
        assertTrue(texte.getValue(Berichtsformen.GEZAEHLT).contains("Laufzeitwirkung Kiosk-Sperren gesetzt: 2"))
        // Hinweise der Woche: nur die HINWEIS-Art (Uhr), nicht die GEFAHR (ADB).
        val hinweise = texte.getValue(Berichtsformen.HINWEISE)
        assertEquals(1, hinweise.size)
        assertFalse(hinweise.single().contains("ADB", ignoreCase = true)) { hinweise.toString() }
    }

    @Test
    fun `M6-Gesamttest Befunde 2 und 4 - kein doppelter Praefix, eine Quelle fuer die Ausfaelle`() {
        val zeilen = kette(
            listOf(
                Eintraege.waechter(Waechterbefund("Kiosk", Befundart.AUSFALL, "Austritt", jetzt - 4, 1)),
                Eintraege.waechter(Waechterbefund("Kiosk", Befundart.AUSFALL, "Wachhund", jetzt - 3, 1)),
            ),
        )
        val b = Wochenberichte.erstellen(zeilen, fakten())
        assertEquals(2, b.ausfaelleWoche)
        val form = Berichtsformen.aus(b, vonHand = true)
        val waechter = form.abschnitte.single { it.titel == "Wächter" }.zeilen
        assertEquals(b.ausfalltext, waechter.first())
        assertTrue(b.kurzzeile.contains(b.ausfalltext)) { b.kurzzeile }
        assertFalse(b.kurzzeile.contains("Ausfälle 0")) { b.kurzzeile }
        val gruppe = Hinweisgruppe("Sicherheitsprotokoll", "Sicherheitsprotokoll: ADB-Shell", 2)
        val doppelt = b.copy(hinweise = listOf(gruppe))
        val h = Berichtsformen.aus(doppelt, vonHand = true).abschnitte.single { it.titel == Berichtsformen.HINWEISE }
        assertEquals(listOf("Sicherheitsprotokoll: ADB-Shell (2×)"), h.zeilen)
    }

    /**
     * H-3 (Emulator-Nachtest 6, 24.10.2026): jede gezählte Laufzeitwirkung mit Anzeigenamen; der Zählschlüssel
     * (`Laufzeitpfad.zaehlschluessel`) bleibt gespeichert, unbekannte Schlüssel bleiben stehen.
     */
    @Test
    fun `H-3 Laufzeitwirkungen im Bericht mit Anzeigenamen, unbekannte Schluessel unveraendert`() {
        val schluessel = Besitzer.ALLE.flatMap { listOf("$it ${Besitzer.SETZEN}", "$it ${Besitzer.ZURUECKNEHMEN}") }
        val namen = schluessel.map(Besitzer::wirkung)
        assertEquals(schluessel.size, namen.toSet().size)
        namen.forEach { assertFalse("_" in it || it.endsWith(Besitzer.SETZEN)) { it } }
        assertEquals("Diebstahl-Sperre gesetzt", Besitzer.wirkung("diebstahl_sperre setzen"))
        assertEquals("WLAN-Sperre ausgesetzt (Netzweg)", Besitzer.wirkung("netzweg zurücknehmen"))
        assertEquals("fremd setzen", Besitzer.wirkung("fremd setzen"))
        val f = fakten().copy(wirkungen = mapOf("usb_autosperre zurücknehmen" to 4L))
        val b = Wochenberichte.erstellen(kette(emptyList()), f)
        val gezaehlt = Berichtsformen.aus(b, vonHand = true).abschnitte.single { it.titel == Berichtsformen.GEZAEHLT }
        assertEquals(listOf("Laufzeitwirkung USB-Auto-Sperre zurückgenommen: 4"), gezaehlt.zeilen)
    }
}
