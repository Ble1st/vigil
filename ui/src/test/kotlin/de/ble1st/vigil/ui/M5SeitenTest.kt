package de.ble1st.vigil.ui

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import de.ble1st.vigil.ui.waechter.AutomatikIds
import de.ble1st.vigil.ui.waechter.AutomatikViewModel
import de.ble1st.vigil.ui.waechter.ReaktionenViewModel
import de.ble1st.vigil.ui.waechter.Reaktionenlogik
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** M5 Dl. 4 ohne Oberfläche: Seiten Reaktionen (E-13, E-81) und Automatik (E-78, D1-3, #43). */
@OptIn(ExperimentalCoroutinesApi::class)
class M5SeitenTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val pin = "482915"

    private fun ui() = TestOberflaeche().apply {
        wahl = Richtlinienwahl(Stufe.ALLTAG)
        nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
        nachweis.codesErzeugen(ersetzen = false)
    }

    private fun Nachweisfluss.pinEingeben() {
        assertTrue(dialog.value is Dialogzustand.Pin)
        pin.forEach(::ziffer)
        pinBestaetigen()
    }

    @Test
    fun `Reaktionen - Angebot nur aus der erlaubten Menge, Notfall-PIN still`() {
        Ereignisart.entries.forEach { art ->
            assertTrue(art.name, Reaktionstabelle.erlaubt(art).containsAll(Reaktionenlogik.angebot(art)))
            assertFalse(Aktion.RICHTLINIE_EIN in Reaktionenlogik.angebot(art))
            val kiosk = Aktion.KIOSK_EIN in Reaktionenlogik.angebot(art)
            assertEquals(art.name, art in setOf(Ereignisart.SIM_ENTNOMMEN_GESPERRT, Ereignisart.OFFLINE_SEIT), kiosk)
        }
        assertEquals(
            listOf(Aktion.MELDEN, Aktion.SPERREN, Aktion.NEUSTART_BFU),
            Reaktionenlogik.angebot(Ereignisart.NOTFALL_PIN),
        )
        assertFalse(Reaktionenlogik.richtlinieMoeglich(Ereignisart.NOTFALL_PIN))
        assertTrue(Reaktionenlogik.stumm(Ereignisart.NOTFALL_PIN))
        assertEquals(40, Reaktionenlogik.SCHADSOFTWARE.size + Reaktionenlogik.FREMDE_HAND.size +
            Reaktionenlogik.ZUSTANDSWECHSEL.size)
    }

    @Test
    fun `Reaktionen - Auswahl ausserhalb der Menge wird nicht angenommen`() {
        val vm = ReaktionenViewModel(ui()).also { it.laden() }
        vm.oeffnen(Ereignisart.NOTFALL_PIN)
        val vorher = vm.stand.value.auswahl?.gewaehlt
        vm.umschalten(Reaktion(Aktion.WLAN_AUS))
        vm.umschalten(Reaktion(Aktion.KIOSK_EIN))
        assertEquals(vorher, vm.stand.value.auswahl?.gewaehlt)
        vm.umschalten(Reaktion(Aktion.SPERREN))
        assertTrue(Reaktion(Aktion.SPERREN) in vm.stand.value.auswahl!!.gewaehlt)
    }

    @Test
    fun `Reaktionen - Speichern ist ein Auftrag mit frischer PIN, Standard ebenso`() {
        val ui = ui().apply { antworten = mutableListOf(Ergebnis.BrauchtFrischePin(emptySet())) }
        val vm = ReaktionenViewModel(ui).also { it.laden() }
        vm.oeffnen(Ereignisart.OFFLINE_SEIT)
        vm.umschalten(Reaktion(Aktion.SPERREN))
        vm.speichern()
        vm.fluss.pinEingeben()
        val (a, f) = ui.auftraege.last()
        assertEquals(
            Auftrag.Reaktionswahl(
                Ereignisart.OFFLINE_SEIT,
                setOf(Reaktion(Aktion.MELDEN), Reaktion(Aktion.SPERREN)),
                Herkunft.OBERFLAECHE,
            ),
            a,
        )
        assertNotNull(f.nachweis)
        assertEquals(R.string.re_gespeichert, vm.stand.value.meldung)
        assertNull(vm.stand.value.auswahl)
        assertTrue(vm.stand.value.zeilen.single { it.art == Ereignisart.OFFLINE_SEIT }.eigen)
        // Standard wiederherstellen: wieder ein Auftrag (die eigene Zeile entfällt).
        ui.antworten = mutableListOf(Ergebnis.BrauchtFrischePin(emptySet()))
        vm.oeffnen(Ereignisart.OFFLINE_SEIT)
        vm.standard()
        vm.fluss.pinEingeben()
        assertEquals(Reaktionstabelle.standard(Ereignisart.OFFLINE_SEIT), (ui.auftraege.last().first as
            Auftrag.Reaktionswahl).reaktionen)
        assertFalse(vm.stand.value.zeilen.single { it.art == Ereignisart.OFFLINE_SEIT }.eigen)
    }

    /** M5-D3-Befund 1: ein Wächter-Ausfall färbt die Startseite (Form AUSFALL, eigener Satz), Bruch geht vor. */
    @Test
    fun `Start - Ausfall faerbt die Aussage, Bruch geht vor`() {
        val l = de.ble1st.vigil.ui.start.Lage(true, false, Stufe.ALLTAG, 0, 1L,
            de.ble1st.vigil.kern.protokoll.Kettenbefund.Intakt(3))
        assertEquals(de.ble1st.vigil.design.StatusStufe.OK, de.ble1st.vigil.ui.start.StartViewModel.aussage(l).stufe)
        val a = de.ble1st.vigil.ui.start.StartViewModel.aussage(l.copy(ausfaelle = listOf(WaechterUhr)))
        assertEquals(de.ble1st.vigil.design.StatusStufe.AUSFALL, a.stufe)
        assertEquals(R.string.start_aussage_ausfall, a.text)
        val bruch = l.copy(
            ausfaelle = listOf(WaechterUhr),
            protokoll = de.ble1st.vigil.kern.protokoll.Kettenbefund.Bruch(1, "x"),
        )
        val g = de.ble1st.vigil.ui.start.StartViewModel.aussage(bruch)
        assertEquals(de.ble1st.vigil.design.StatusStufe.GEFAHR, g.stufe)
    }

    // --- Automatik ---

    @Test
    fun `Automatik - USB-Hardware verlangt Wort und PIN, Ausschalten nur PIN`() {
        val ui = ui()
        val vm = AutomatikViewModel(ui).also { it.laden() }
        vm.usbHardware(true)
        val wort = vm.fluss.dialog.value as Dialogzustand.Wort
        assertTrue(wort.wortNoetig)
        assertEquals(listOf(Pruefcode.L1_ADB_BESTAETIGEN), wort.codes)
        vm.fluss.wortBestaetigen("falsch")
        assertTrue((vm.fluss.dialog.value as Dialogzustand.Wort).falsch)
        assertFalse(ui.werte!!.usbHardware)
        vm.fluss.wortBestaetigen(BESTAETIGUNGSWORT.lowercase())
        val p = vm.fluss.dialog.value as Dialogzustand.Pin
        assertFalse(p.codeMoeglich)
        assertFalse(ui.werte!!.usbHardware)
        vm.fluss.pinEingeben()
        assertTrue(ui.werte!!.usbHardware)
        assertEquals(R.string.au_gespeichert, vm.stand.value.meldung)
        // Ausschalten: ohne Wort, mit PIN.
        vm.usbHardware(false)
        assertTrue(vm.fluss.dialog.value is Dialogzustand.Pin)
        vm.fluss.pinEingeben()
        assertFalse(ui.werte!!.usbHardware)
    }

    @Test
    fun `Automatik - Mikrofon bei Sperre ein und aus nur mit PIN (N18)`() {
        val ui = ui()
        val vm = AutomatikViewModel(ui).also { it.laden() }
        val w = vm.stand.value.stand!!.werte!!
        assertFalse(w.mikrofonBeiSperre)
        vm.werte(w.copy(mikrofonBeiSperre = true))
        assertFalse(ui.werte!!.mikrofonBeiSperre)
        vm.fluss.pinEingeben()
        assertTrue(ui.werte!!.mikrofonBeiSperre)
        assertEquals(R.string.au_gespeichert, vm.stand.value.meldung)
        vm.werte(ui.werte!!.copy(mikrofonBeiSperre = false))
        assertTrue(ui.werte!!.mikrofonBeiSperre)
        vm.fluss.pinEingeben()
        assertFalse(ui.werte!!.mikrofonBeiSperre)
    }

    @Test
    fun `Automatik - USB-Hardware ohne Faehigkeit des Geraets nicht einschaltbar`() {
        val ui = ui().apply { automatik = automatik!!.copy(usbAbschaltbar = false) }
        val vm = AutomatikViewModel(ui).also { it.laden() }
        vm.usbHardware(true)
        assertNull(vm.fluss.dialog.value)
        assertEquals(R.string.au_usb_hw_nicht_moeglich, vm.stand.value.meldung)
    }

    @Test
    fun `Automatik - Zubehoer vertrauen nur AOA mit PIN, entfernen ohne PIN`() {
        val ui = ui()
        val vm = AutomatikViewModel(ui).also { it.laden() }
        val (aoa, otg) = vm.stand.value.stand!!.zubehoer.partition { it.istAoa }
        vm.vertrauen(otg.single())
        assertNull(vm.fluss.dialog.value)
        vm.vertrauen(aoa.single())
        vm.fluss.pinEingeben()
        assertEquals(listOf("Vigil|Testradio"), ui.vertrautGesetzt)
        vm.entfernen(otg.single())
        assertNull(vm.fluss.dialog.value)
        assertEquals(listOf("Vigil|Testradio"), vm.stand.value.stand!!.zubehoer.map { it.schluessel })
    }

    @Test
    fun `Automatik - Notfall-PIN zweimal, Regeln, nie gleich der Haupt-PIN`() {
        val ui = ui()
        val vm = AutomatikViewModel(ui).also { it.laden() }
        fun eingeben(p: String) {
            p.forEach(vm::notfallZiffer)
            vm.notfallWeiter()
        }
        // Regeln: zu einfach.
        vm.notfallStarten()
        eingeben("123456")
        assertEquals(R.string.au_notfall_regeln, vm.stand.value.notfall?.meldung)
        // Verschieden.
        eingeben("739154")
        assertTrue(vm.stand.value.notfall!!.zweite)
        eingeben("739155")
        assertEquals(R.string.au_notfall_ungleich, vm.stand.value.notfall?.meldung)
        // Gleich der Haupt-PIN ⇒ eigener Fehlertext, nichts gesetzt.
        eingeben(pin)
        eingeben(pin)
        vm.fluss.pinEingeben()
        assertEquals(R.string.au_notfall_gleich, vm.stand.value.meldung)
        assertNull(ui.ablage.stand.notfall)
        // Richtig: gesetzt, Stand zeigt es.
        vm.notfallStarten()
        eingeben("739154")
        eingeben("739154")
        vm.fluss.pinEingeben()
        assertEquals(R.string.au_notfall_gesetzt, vm.stand.value.meldung)
        assertNotNull(ui.ablage.stand.notfall)
        assertTrue(vm.stand.value.stand!!.notfallGesetzt == true)
        // Entfernen mit Haupt-PIN.
        vm.notfallEntfernen()
        vm.fluss.pinEingeben()
        assertNull(ui.ablage.stand.notfall)
    }

    @Test
    fun `Automatik - Katalog-Schalter als Auftrag, Werte mit PIN und nur gueltige`() {
        val ui = ui().apply { antworten = mutableListOf(Ergebnis.BrauchtFrischePin(setOf(AutomatikIds.DIEBSTAHL))) }
        val vm = AutomatikViewModel(ui).also { it.laden() }
        vm.richtlinie(AutomatikIds.DIEBSTAHL, false)
        vm.fluss.pinEingeben()
        assertEquals(Auftrag.Einzeln(AutomatikIds.DIEBSTAHL, false, Herkunft.OBERFLAECHE), ui.auftraege.last().first)
        vm.werte(ui.werte!!.copy(inaktivitaetMinuten = 7))
        assertEquals(R.string.au_ungueltig, vm.stand.value.meldung)
        assertNull(vm.fluss.dialog.value)
        vm.werte(ui.werte!!.copy(offlineSchwellen = setOf(15, 60)))
        vm.fluss.pinEingeben()
        assertEquals(setOf(15, 60), ui.werte!!.offlineSchwellen)
    }

    @Test
    fun `Reaktionen - leere Auswahl und Abbruch speichern nichts`() {
        val ui = ui().apply { antworten = mutableListOf(Ergebnis.BrauchtFrischePin(emptySet())) }
        val vm = ReaktionenViewModel(ui).also { it.laden() }
        vm.oeffnen(Ereignisart.ADB_AN)
        vm.umschalten(Reaktion(Aktion.MELDEN))
        vm.speichern()
        assertEquals(R.string.re_mindestens_eine, vm.stand.value.meldung)
        assertTrue(ui.auftraege.isEmpty())
        vm.umschalten(Reaktion(Aktion.SPERREN))
        vm.speichern()
        vm.fluss.abbrechen()
        assertEquals(1, ui.auftraege.size)
        assertFalse(vm.stand.value.zeilen.single { it.art == Ereignisart.ADB_AN }.eigen)
        assertNotNull(vm.stand.value.auswahl)
    }
}

/** B-3: der Wächter selbst (nicht sein deutscher Titel) in `Lage.ausfaelle`. */
private val WaechterUhr = de.ble1st.vigil.kern.waechter.Waechter.UHR
