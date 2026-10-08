package de.ble1st.vigil.ui

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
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

/** M5 Dl. 4 ohne Oberfläche: Seite Reaktionen (E-13, E-81). */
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
        assertEquals(30, Reaktionenlogik.SCHADSOFTWARE.size + Reaktionenlogik.FREMDE_HAND.size +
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
