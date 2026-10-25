package de.ble1st.vigil.kern.reaktion

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.testing.Beispiele
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReaktionTest {
    private val lage = Reaktionslage(afu = true, anrufAktiv = false, boot = 3, laufMs = 20 * 60_000L, soll = forensik())

    private fun mitIds(vararg id: String): Soll {
        val wahl = Richtlinienwahl(stufe = null, ein = ids(*id))
        return Soll(wahl, Profile.wirksam(wahl, 1))
    }

    @Test
    fun `E-87 - ohne failed_attempts_guard wird die Schwelle gemeldet, aber nicht neu gestartet`() {
        val w = ReaktionsWelt()
        val berichte = w.reaktionen.reagieren(w.ereignis(Ereignisart.FEHLVERSUCHE_SCHWELLE), gefaltet = false)
        assertEquals(listOf(Aktion.MELDEN, Aktion.NEUSTART_BFU), berichte.map { it.befehl.aktion })
        assertTrue(w.laufzeit.aufrufe.isEmpty())
        assertTrue(berichte.last().text.contains("failed_attempts_guard"))
        assertEquals(1, w.melder.meldungen.size)
    }

    private fun forensik(): Soll {
        val wahl = Richtlinienwahl(stufe = null, ein = ids("forensik_schutz"))
        return Soll(wahl, Profile.wirksam(wahl, 1))
    }

    @Test
    fun `Standardbelegung laut Plan 4_3, KIOSK nur SIM und Offline, kein Loeschen`() {
        val melden = Reaktion(Aktion.MELDEN)
        assertEquals(
            setOf(melden, Reaktion(Aktion.NEUSTART_BFU)),
            Reaktionstabelle.standard(Ereignisart.USB_BEI_SPERRE),
        )
        assertEquals(
            setOf(melden, Reaktion(Aktion.SPERREN)),
            Reaktionstabelle.standard(Ereignisart.SIM_ENTNOMMEN_GESPERRT),
        )
        assertEquals(setOf(Reaktion(Aktion.MELDEN)), Reaktionstabelle.standard(Ereignisart.OFFLINE_SEIT))
        val mitKiosk = Ereignisart.entries.filter { Aktion.KIOSK_EIN in Reaktionstabelle.erlaubt(it) }
        assertEquals(listOf(Ereignisart.SIM_ENTNOMMEN_GESPERRT, Ereignisart.OFFLINE_SEIT), mitKiosk)
        listOf(Ereignisart.ENTSPERRT, Ereignisart.BILDSCHIRM_AUS, Ereignisart.GESTARTET).forEach {
            val grund = setOf(
                Aktion.MELDEN, Aktion.RICHTLINIE_EIN, Aktion.STUFE_ANHEBEN, Aktion.WLAN_AUS, Aktion.BT_AUS,
            )
            assertEquals(grund, Reaktionstabelle.erlaubt(it))
        }
        assertTrue(Aktion.entries.none { it.name.contains("LOESCH") })
        assertThrows(IllegalArgumentException::class.java) {
            Belegung().mit(Ereignisart.ADB_AN, setOf(Reaktion(Aktion.KIOSK_EIN)))
        }
        assertThrows(IllegalArgumentException::class.java) { Reaktion(Aktion.RICHTLINIE_EIN) }
        assertThrows(IllegalArgumentException::class.java) {
            Reaktion(Aktion.RICHTLINIE_EIN, KatalogId("gibt_es_nicht"))
        }
    }

    @Test
    fun `Neustartregel - Schleife, Forensik, BFU, Anruf, Sperrfrist`() {
        fun pin(l: Reaktionslage, m: Neustartmarke? = null) = Neustartregel.entscheiden(Ereignisart.NOTFALL_PIN, l, m)
        val usb = Ereignisart.USB_BEI_SPERRE
        assertEquals(Neustartentscheidung.NEUSTART, Neustartregel.entscheiden(usb, lage, null))
        assertEquals(Neustartentscheidung.SCHLEIFE, Neustartregel.entscheiden(Ereignisart.ENTSPERRT, lage, null))
        assertEquals(
            Neustartentscheidung.SCHLEIFE,
            Neustartregel.entscheiden(Ereignisart.UNERWARTETER_NEUSTART, lage, null),
        )
        assertEquals(
            Neustartentscheidung.FORENSIK_AUS,
            Neustartregel.entscheiden(usb, lage.copy(soll = Soll.LEER), null),
        )
        assertEquals(Neustartentscheidung.NEUSTART, pin(lage.copy(soll = Soll.LEER)))
        assertEquals(Neustartentscheidung.BEREITS_BFU, pin(lage.copy(afu = false)))
        assertEquals(Neustartentscheidung.ANRUF, pin(lage.copy(anrufAktiv = true)))
        assertEquals(Neustartentscheidung.ANRUF, pin(lage.copy(anrufAktiv = null)))
        val marke = Neustartmarke(boot = 3, laufMs = lage.laufMs - 9 * 60_000L)
        assertEquals(Neustartentscheidung.ZU_FRUEH, pin(lage, marke))
        assertEquals(Neustartentscheidung.NEUSTART, pin(lage, marke.copy(laufMs = lage.laufMs - 10 * 60_000L)))
        // Neuer Boot: die Laufzeit seit dem Start ist die Untergrenze.
        assertEquals(Neustartentscheidung.ZU_FRUEH, pin(lage.copy(boot = 4, laufMs = 60_000), marke))
        assertEquals(Neustartentscheidung.NEUSTART, pin(lage.copy(boot = 4), marke))
    }

    @Test
    fun `Bugfind N4 - unlesbares Boot (-1), Marke im selben Boot gilt trotzdem`() {
        fun pin(l: Reaktionslage, m: Neustartmarke? = null) = Neustartregel.entscheiden(Ereignisart.NOTFALL_PIN, l, m)
        val lage = Reaktionslage(afu = true, anrufAktiv = false, boot = -1, laufMs = 700_000L, soll = Soll.LEER)
        // Gleicher (unlesbarer) Boot, 200 s seit der Marke: zu früh – trotz Laufuhr ≥ 10 min seit Start.
        assertEquals(Neustartentscheidung.ZU_FRUEH, pin(lage, Neustartmarke(boot = -1, laufMs = 500_000L)))
        // Mehr als 10 min seit der Marke im selben Boot: erlaubt.
        assertEquals(Neustartentscheidung.NEUSTART, pin(lage, Neustartmarke(boot = -1, laufMs = 50_000L)))
        // Neustart dazwischen (Laufuhr gefallen): die Laufuhr des neuen Boots ist die Untergrenze.
        assertEquals(Neustartentscheidung.ZU_FRUEH, pin(lage.copy(laufMs = 60_000L), Neustartmarke(-1, 500_000L)))
        assertEquals(Neustartentscheidung.NEUSTART, pin(lage, Neustartmarke(-1, 900_000L)))
    }

    @Test
    fun `Fehlversuchs-Schwelle - melden und Neustart, Merker vor dem Neustart`() {
        // E-87: der Neustart ab der Schwelle braucht failed_attempts_guard im Soll.
        val w = ReaktionsWelt(soll = mitIds("failed_attempts_guard"))
        val berichte = w.reaktionen.reagieren(w.ereignis(Ereignisart.FEHLVERSUCHE_SCHWELLE), gefaltet = false)
        assertEquals(listOf(Aktion.MELDEN, Aktion.NEUSTART_BFU), berichte.map { it.befehl.aktion })
        assertTrue(berichte.all { it.ok })
        assertEquals(listOf("neustart"), w.laufzeit.aufrufe)
        assertEquals(Neustartmarke(1, w.pfad.uhr.lauf, "Reaktion Fehlversuche über der Schwelle"), w.merker.marke)
        val texte = w.buch.eintraege.filter { it.typ == Eintragstyp.REAKTION }.map { it.inhalt }
        assertTrue(texte.any { it.contains("Neustart wird ausgelöst") })
        // Zweites Ereignis innerhalb von 10 min: kein zweiter Neustart.
        w.pfad.uhr.weiter(60_000)
        w.reaktionen.reagieren(w.ereignis(Ereignisart.FEHLVERSUCHE_SCHWELLE), gefaltet = false)
        assertEquals(1, w.laufzeit.aufrufe.count { it == "neustart" })
    }

    @Test
    fun `Neustart bei Anruf scheitert, der alte Merker gilt wieder, ohne Merker kein Neustart`() {
        val w = ReaktionsWelt()
        w.laufzeit.anruf = true // Anruf-Fakt sagt „nein“, DPM wirft trotzdem
        val b = w.reaktionen.reagieren(w.ereignis(Ereignisart.NOTFALL_PIN), false).last()
        assertFalse(b.ok)
        assertEquals(null, w.merker.marke)
        val w2 = ReaktionsWelt()
        w2.merker.schreibenScheitert = true
        val b2 = w2.reaktionen.reagieren(w2.ereignis(Ereignisart.NOTFALL_PIN), false).last()
        assertFalse(b2.ok)
        assertTrue(w2.laufzeit.aufrufe.isEmpty())
    }

    @Test
    fun `Richtlinie und Stufe nur ueber den Aenderungspfad mit Herkunft REAKTION`() {
        val alltag = Soll(Richtlinienwahl(Stufe.ALLTAG), Profile.ALLTAG)
        val w = ReaktionsWelt(alltag, Profile.ALLTAG)
        w.pfad.reaktionsSpeicher.belegung = Belegung().mit(
            Ereignisart.ADB_AN,
            setOf(Reaktion(Aktion.RICHTLINIE_EIN, KatalogId("bluetooth")), Reaktion(Aktion.STUFE_ANHEBEN)),
        )
        val berichte = w.reaktionen.reagieren(w.ereignis(Ereignisart.ADB_AN), false)
        assertEquals(listOf(Aktion.RICHTLINIE_EIN, Aktion.STUFE_ANHEBEN), berichte.map { it.befehl.aktion })
        assertTrue(w.pfad.protokoll.zeilen.all { it.herkunft == Herkunft.REAKTION })
        assertTrue(KatalogId("bluetooth") in w.pfad.speicher.soll.ids)
        assertTrue(w.pfad.geraet.aufrufe.none { !it.second }) // nie ausgeschaltet
        if (berichte[1].ok) assertEquals(Stufe.FESTUNG, w.pfad.speicher.soll.wahl.stufe)
        assertTrue(w.pfad.speicher.soll.ids.containsAll(Profile.ALLTAG))
    }

    /**
     * **B-5 und I-3 (Feature-Test 1, 1.1.1):** die Protokollzeile der Reaktion sagt „ausgeführt“ als Wort (bisher
     * „PAKETE_PAUSIEREN – Ausgefuehrt“, der Klassenname) und bei einer Mitteilung, die Android nicht zeigen kann,
     * ehrlich „Mitteilung nicht angezeigt“ statt „MELDEN – ausgeführt“.
     */
    @Test
    fun `B-5 und I-3 - Ergebnis als Wort, eine nicht gezeigte Mitteilung ehrlich im Protokoll`() {
        val w = ReaktionsWelt()
        w.pfad.reaktionsSpeicher.belegung = Belegung().mit(
            Ereignisart.BEDIENUNGSHILFE_NEU,
            setOf(Reaktion(Aktion.MELDEN), Reaktion(Aktion.PAKETE_PAUSIEREN)),
        )
        val r = w.reaktionen.reagieren(w.ereignis(Ereignisart.BEDIENUNGSHILFE_NEU), false)
        assertTrue(r.all { it.ok }) { "$r" }
        val zeilen = { w.buch.eintraege.filter { it.typ == Eintragstyp.REAKTION }.map { it.inhalt } }
        assertTrue("BEDIENUNGSHILFE_NEU: MELDEN – ausgeführt" in zeilen()) { "${zeilen()}" }
        assertTrue("BEDIENUNGSHILFE_NEU: PAKETE_PAUSIEREN – ausgeführt" in zeilen()) { "${zeilen()}" }
        assertTrue(zeilen().none { "Ausgefuehrt" in it })
        // I-3: Android kann die Mitteilung nicht zeigen (Grenze der Mitteilungen) – kein „ausgeführt“.
        w.melder.ausgang = Meldeausgang.NichtGezeigt("Grenze der Mitteilungen erreicht")
        val nicht = w.reaktionen.reagieren(w.ereignis(Ereignisart.ADB_AN), false)
            .single { it.befehl.aktion == Aktion.MELDEN }
        assertFalse(nicht.ok)
        assertEquals("Mitteilung nicht angezeigt: Grenze der Mitteilungen erreicht", nicht.text)
        assertTrue("ADB_AN: MELDEN – Mitteilung nicht angezeigt: Grenze der Mitteilungen erreicht" in zeilen())
        // Bewusst ohne Mitteilung (HINWEIS, stumme Art) bleibt es „ausgeführt“.
        w.melder.ausgang = Meldeausgang.OhneMitteilung
        val still = w.reaktionen.reagieren(w.ereignis(Ereignisart.ADB_AN), false)
            .single { it.befehl.aktion == Aktion.MELDEN }
        assertTrue(still.ok)
        assertEquals("ausgeführt", still.text)
    }

    @Test
    fun `Pakete nur nach L3 - Notfall-App nie, fremde App ja`() {
        val w = ReaktionsWelt()
        w.pfad.reaktionsSpeicher.belegung = Belegung().mit(
            Ereignisart.BEDIENUNGSHILFE_NEU,
            setOf(Reaktion(Aktion.PAKETE_PAUSIEREN), Reaktion(Aktion.RECHTE_ENTZIEHEN)),
        )
        val fremd = w.reaktionen.reagieren(w.ereignis(Ereignisart.BEDIENUNGSHILFE_NEU), false)
        assertTrue(fremd.all { it.ok }) { "$fremd" }
        assertEquals(
            listOf("pausieren:${ReaktionsWelt.APP}", "entziehen:${ReaktionsWelt.APP}"),
            w.pfad.pakete.aufrufe,
        )
        // seit M4 Dl. 3 über den Änderungspfad: Kopfzeilen mit Herkunft REAKTION
        assertTrue(w.pfad.protokoll.zeilen.all { it.herkunft == Herkunft.REAKTION })
        val notfall = w.ereignis(Ereignisart.BEDIENUNGSHILFE_NEU, mapOf(PAKET to Beispiele.NOTFALL))
        val r = w.reaktionen.reagieren(notfall, false)
        assertTrue(r.none { it.ok }) { "$r" }
        assertTrue(r.first().text.contains(Pruefcode.L3_KRITISCHES_PAKET.name))
        assertEquals(2, w.pfad.pakete.aufrufe.size)
    }

    @Test
    fun `Kiosk als Reaktion nur nach L2 - ohne Dialog ist die Notruf-Rueckfrage eine Verweigerung`() {
        val w = ReaktionsWelt()
        val kiosk = setOf(Reaktion(Aktion.KIOSK_EIN))
        w.pfad.reaktionsSpeicher.belegung = Belegung().mit(Ereignisart.SIM_ENTNOMMEN_GESPERRT, kiosk)
        val r = w.reaktionen.reagieren(w.ereignis(Ereignisart.SIM_ENTNOMMEN_GESPERRT), false).single()
        assertFalse(r.ok)
        assertTrue(w.laufzeit.aufrufe.isEmpty())
        w.pfad.fakten = w.pfad.fakten!!.copy(notrufBestaetigt = true)
        assertTrue(w.reaktionen.reagieren(w.ereignis(Ereignisart.SIM_ENTNOMMEN_GESPERRT), false).single().ok)
        assertEquals(listOf("kiosk"), w.laufzeit.aufrufe)
    }

    @Test
    fun `Hinweis wird nie gemeldet und schreibt keine Reaktionszeile (E-68)`() {
        val w = ReaktionsWelt()
        val berichte = w.reaktionen.reagieren(w.ereignis(Ereignisart.KENNUNG_GEAENDERT), false)
        assertTrue(berichte.isEmpty())
        assertTrue(w.melder.meldungen.isEmpty())
    }

    @Test
    fun `Reaktionstabelle aendern nur ueber den Aenderungspfad - Oberflaeche mit frischer PIN (E-13)`() {
        val w = ReaktionsWelt()
        val wunsch = setOf(Reaktion(Aktion.MELDEN), Reaktion(Aktion.SPERREN))
        val auftrag = Auftrag.Reaktionswahl(Ereignisart.ADB_AN, wunsch, Herkunft.OBERFLAECHE)
        assertEquals(Ergebnis.BrauchtFrischePin(emptySet()), w.pfad.ausfuehren(auftrag))
        assertEquals(Belegung.STANDARD, w.pfad.reaktionsSpeicher.belegung)
        val e = w.pfad.ausfuehren(auftrag, Freigabe(w.pfad.nachweis(emptySet())))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
        assertEquals(wunsch, w.pfad.reaktionsSpeicher.belegung.fuer(Ereignisart.ADB_AN))
        assertEquals(Herkunft.OBERFLAECHE, w.pfad.protokoll.zeilen.last().herkunft)

        val kachel = w.pfad.ausfuehren(auftrag.copy(herkunft = Herkunft.KACHEL), Freigabe(w.pfad.nachweis(emptySet())))
        assertEquals(listOf(Pruefcode.KACHEL_NUR_IN_APP), (kachel as Ergebnis.Verweigert).codes)
        val reaktion = w.pfad.ausfuehren(auftrag.copy(herkunft = Herkunft.REAKTION))
        assertInstanceOf(Ergebnis.Verweigert::class.java, reaktion)
        val unerlaubt = auftrag.copy(reaktionen = setOf(Reaktion(Aktion.KIOSK_EIN)))
        val e2 = w.pfad.ausfuehren(unerlaubt, Freigabe(w.pfad.nachweis(emptySet())))
        assertInstanceOf(Ergebnis.Verweigert::class.java, e2)
        val leer = auftrag.copy(reaktionen = emptySet())
        val e3 = w.pfad.ausfuehren(leer, Freigabe(w.pfad.nachweis(emptySet())))
        assertInstanceOf(Ergebnis.Verweigert::class.java, e3)
        assertEquals(wunsch, w.pfad.reaktionsSpeicher.belegung.fuer(Ereignisart.ADB_AN))
    }

    @Test
    fun `Reaktionstabelle - ohne Protokoll keine Aenderung (E-29)`() {
        val w = ReaktionsWelt()
        w.pfad.protokoll.fehlerAb = 1
        val auftrag = Auftrag.Reaktionswahl(Ereignisart.ADB_AN, setOf(Reaktion(Aktion.SPERREN)), Herkunft.OBERFLAECHE)
        val e = w.pfad.ausfuehren(auftrag, Freigabe(w.pfad.nachweis(emptySet())))
        assertInstanceOf(Ergebnis.Abgebrochen::class.java, e)
        assertEquals(Belegung.STANDARD, w.pfad.reaktionsSpeicher.belegung)
    }

    @Test
    fun `W-07 unbekannter Soll - die Schutzschalter gelten als an, ein bekannter leerer Soll nicht`() {
        val unbekannt = Reaktionslage(true, false, 3, 20 * 60_000L, Soll.LEER, sollBekannt = false)
        assertTrue(unbekannt.fehlversuchsSchutz)
        assertTrue(unbekannt.forensikSchutz)
        val leer = unbekannt.copy(sollBekannt = true)
        assertFalse(leer.fehlversuchsSchutz)
        assertFalse(leer.forensikSchutz)
    }

    @Test
    fun `W-08 eine Ausnahme im Befehl wirft nicht aus der Reaktion, der Bericht nennt sie`() {
        val w = ReaktionsWelt()
        val werfend = object : Reaktionsgeraet by w.laufzeit {
            override fun sperrenJetzt(): Result<Unit> = error("Binder")
        }
        val quellen = Reaktionsquellen(w.pfad.reaktionsSpeicher, { checkNotNull(w.pfad.fakten) }, w.pfad.speicher)
        val ports = Reaktionsports(werfend, w.zustand, w.merker, w.melder)
        val r = Reaktionen(w.pfad.pfad, quellen, ports, w.buch, w.pfad.uhr)
        val berichte = r.reagieren(w.ereignis(Ereignisart.SIM_ENTNOMMEN_GESPERRT), gefaltet = false)
        val sperre = berichte.single { it.befehl.aktion == Aktion.SPERREN }
        assertFalse(sperre.ok)
        assertTrue(sperre.text.contains("Ausnahme"))
        assertTrue(berichte.any { it.befehl.aktion == Aktion.MELDEN && it.ok })
    }
}
