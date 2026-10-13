package de.ble1st.vigil.ui

import de.ble1st.vigil.kern.frist.Frist
import de.ble1st.vigil.kern.frist.Fristanzeige
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.ui.frist.FristViewModel
import de.ble1st.vigil.ui.frist.Fristrest
import de.ble1st.vigil.ui.frist.Fristwahl
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.schutz.SchutzViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** F1 in der Oberfläche: Fristwahl, befristete Lockerung über den Nachweisfluss, Abbruch/Verlängerung mit PIN. */
@OptIn(ExperimentalCoroutinesApi::class)
class FristViewModelTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val id = KatalogId("camera_dpm")
    private val pin = "482915"

    private fun ui() = TestOberflaeche().also {
        it.nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
        it.offeneFristen = listOf(Fristanzeige(nr = 3L, ids = setOf(id), restMs = 600_000L, versuche = 0))
    }

    @Test
    fun `Auswahl bietet die vier Fristen und dauerhaft, dauerhaft zuletzt`() {
        assertEquals(Frist.entries + listOf<Frist?>(null), Fristwahl.AUSWAHL)
        assertNull(Fristwahl.AUSWAHL.last())
    }

    @Test
    fun `befristet lockern geht als dieselbe Einzel-Lockerung durch den Pfad mit Frist`() {
        val ui = ui()
        val vm = SchutzViewModel(ui, ui)
        vm.befristet(id, Frist.STD_1)
        // Erster Lauf ohne Nachweis: Testpfad antwortet „ausgeführt“; die Frist ist am Pfad angekommen.
        val (auftrag, _, frist) = ui.befristete.single()
        assertEquals(Frist.STD_1, frist)
        assertEquals(Herkunft.OBERFLAECHE, auftrag.herkunft)
        assertTrue(ui.auftraege.isNotEmpty())
    }

    @Test
    fun `ohne Fristverdrahtung faellt befristet auf dauerhaft zurueck`() {
        val ui = ui()
        val vm = SchutzViewModel(ui)
        vm.befristet(id, Frist.MIN_15)
        assertTrue(ui.befristete.isEmpty())
        assertEquals(1, ui.auftraege.size)
    }

    @Test
    fun `Abbrechen verlangt die PIN, danach laeuft es mit Nachweis`() {
        val ui = ui()
        val vm = FristViewModel(ui)
        vm.laden()
        assertEquals(1, vm.stand.value.offene?.size)
        vm.abbrechen(3L)
        assertTrue(vm.fluss.dialog.value is Dialogzustand.Pin)
        assertTrue(ui.fristAktionen.isEmpty())
        pin.forEach(vm.fluss::ziffer)
        vm.fluss.pinBestaetigen()
        assertEquals(listOf("abbrechen 3 nachweis=true"), ui.fristAktionen)
    }

    @Test
    fun `Verlaengern mit PIN setzt die gewaehlte Frist`() {
        val ui = ui()
        val vm = FristViewModel(ui)
        vm.laden()
        vm.verlaengern(3L, Frist.STD_4)
        pin.forEach(vm.fluss::ziffer)
        vm.fluss.pinBestaetigen()
        assertEquals(listOf("verlaengern 3 STD_4 nachweis=true"), ui.fristAktionen)
    }

    @Test
    fun `Abbruch des PIN-Dialogs aendert nichts`() {
        val ui = ui()
        val vm = FristViewModel(ui)
        vm.laden()
        vm.verlaengern(3L, Frist.MIN_15)
        vm.fluss.abbrechen()
        assertTrue(ui.fristAktionen.isEmpty())
        assertEquals(false, vm.stand.value.laeuft)
    }

    @Test
    fun `Jetzt wieder einschalten braucht keine PIN`() {
        val ui = ui()
        val vm = FristViewModel(ui)
        vm.laden()
        vm.jetzt(3L)
        assertEquals(listOf("jetzt 3"), ui.fristAktionen)
        assertNull(vm.fluss.dialog.value)
    }

    @Test
    fun `unbekannte Nummer ist ein Fehler ohne Dialog`() {
        val ui = ui()
        val vm = FristViewModel(ui)
        vm.laden()
        vm.abbrechen(99L)
        assertNull(vm.fluss.dialog.value)
        assertTrue(vm.stand.value.fehler)
    }

    @Test
    fun `Restzeit wird aufgerundet angezeigt`() {
        assertEquals("1 min", Fristrest.text(1L))
        assertEquals("10 min", Fristrest.text(600_000L))
        assertEquals("1 h 1 min", Fristrest.text(61 * 60_000L))
    }
}
