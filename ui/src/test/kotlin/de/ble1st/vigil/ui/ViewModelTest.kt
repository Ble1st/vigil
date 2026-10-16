package de.ble1st.vigil.ui

import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.ui.start.EinfuehrungViewModel
import de.ble1st.vigil.ui.start.Einfuehrungslage
import de.ble1st.vigil.ui.start.Lage
import de.ble1st.vigil.ui.start.Schritt
import de.ble1st.vigil.ui.start.StartViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** ViewModels von Start und Einführung ohne Oberfläche (Main = Unconfined). */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val basis = Lage(true, false, Stufe.FESTUNG, 0, 1L, Kettenbefund.Intakt(4))

    @Test
    fun `Startaussage - Gefahr vor Einfuehrung vor Achtung vor Geschuetzt, unbekannt nie in Ordnung`() {
        fun stufe(l: Lage) = StartViewModel.aussage(l).stufe
        fun text(l: Lage) = StartViewModel.aussage(l).text
        assertEquals(R.string.start_aussage_festung, text(basis))
        assertEquals(StatusStufe.OK, stufe(basis))
        assertEquals(R.string.start_aussage_alltag, text(basis.copy(stufe = Stufe.ALLTAG)))
        assertEquals(R.string.start_aussage_einfuehrung, text(basis.copy(einfuehrungOffen = true)))
        val bruch = basis.copy(einfuehrungOffen = true, protokoll = Kettenbefund.Bruch(2, "x"))
        assertEquals(StatusStufe.GEFAHR, stufe(bruch))
        assertEquals(StatusStufe.WARNUNG, stufe(basis.copy(offen = 2)))
        assertEquals(StatusStufe.WARNUNG, stufe(basis.copy(offen = null)))
        assertEquals(StatusStufe.WARNUNG, stufe(basis.copy(protokoll = null)))
        assertEquals(StatusStufe.WARNUNG, stufe(basis.copy(protokoll = Kettenbefund.Unpruefbar("x"))))
        assertEquals(StatusStufe.OK, stufe(basis.copy(protokoll = Kettenbefund.Abbruch(3, "x"))))
        assertEquals(R.string.start_aussage_keine_stufe, text(basis.copy(stufe = null)))
    }

    @Test
    fun `E-99 roter Ausweg - Kopf Achtung Auswege pruefen, unter Bruch, Ausfall und Einfuehrung, E-98 vor allem`() {
        fun a(l: Lage) = StartViewModel.aussage(l)
        val rot = basis.copy(auswegRot = true)
        assertEquals(R.string.start_aussage_auswege, a(rot).text)
        assertEquals(StatusStufe.WARNUNG, a(rot).stufe)
        assertEquals(R.string.start_satz_auswege, a(rot).satz)
        assertEquals(StatusStufe.GEFAHR, a(rot.copy(protokoll = Kettenbefund.Bruch(1, "x"))).stufe)
        assertEquals(StatusStufe.AUSFALL, a(rot.copy(ausfaelle = listOf(WaechterUhr))).stufe)
        assertEquals(R.string.start_aussage_einfuehrung, a(rot.copy(einfuehrungOffen = true)).text)
        assertEquals(R.string.start_satz_signatur, a(rot.copy(fremdeSignatur = true)).satz)
        assertEquals(StatusStufe.GEFAHR, a(basis.copy(fremdeSignatur = true)).stufe)
    }

    @Test
    fun `StartViewModel liest die Lage`() {
        val ui = TestOberflaeche()
        val vm = StartViewModel(ui)
        vm.laden()
        assertEquals(R.string.start_aussage_einfuehrung, vm.stand.value.aussage.text)
    }

    /** M6-D2 Befund 2: im Vordergrund liest die Startseite nach jeder Änderung neu (ohne Zurück-Navigation). */
    @Test
    fun `StartViewModel beobachtet die Lage`() = kotlinx.coroutines.test.runTest {
        val ui = TestOberflaeche()
        val vm = StartViewModel(ui)
        vm.laden()
        assertEquals(R.string.start_aussage_einfuehrung, vm.stand.value.aussage.text)
        val job = launch { vm.beobachten() }
        runCurrent()
        ui.abgeschlossen = true
        ui.stufe = de.ble1st.vigil.kern.modell.Stufe.ALLTAG
        ui.lageZaehler.value = 1
        advanceTimeBy(StartViewModel.BEOBACHTEN_MS + 1)
        runCurrent()
        org.junit.Assert.assertNotEquals(R.string.start_aussage_einfuehrung, vm.stand.value.aussage.text)
        job.cancel()
    }

    @Test
    fun `Pflichtreihenfolge der Einfuehrung ergibt sich nur aus dem Stand`() {
        val l = Einfuehrungslage(false, false, false, false, null, false, 0, false, false)
        assertEquals(Schritt.PIN, EinfuehrungViewModel.schritt(l))
        assertEquals(Schritt.PIN, EinfuehrungViewModel.schritt(l.copy(codesVorhanden = true, exportiert = true)))
        assertEquals(Schritt.CODES, EinfuehrungViewModel.schritt(l.copy(pinGesetzt = true, exportiert = true)))
        assertEquals(Schritt.CODES, EinfuehrungViewModel.schritt(l.copy(pinGesetzt = true, codesVorhanden = true)))
        val codes = l.copy(pinGesetzt = true, codesVorhanden = true, codesNotiert = true)
        assertEquals(Schritt.EXPORT, EinfuehrungViewModel.schritt(codes.copy(stufe = Stufe.ALLTAG)))
        assertEquals(Schritt.STUFE, EinfuehrungViewModel.schritt(codes.copy(exportiert = true)))
        val fertig = codes.copy(exportiert = true, stufe = Stufe.FESTUNG)
        assertEquals(Schritt.ABSCHLUSS, EinfuehrungViewModel.schritt(fertig))
    }

    @Test
    fun `Einfuehrung - triviale PIN und verschiedene Wiederholung werden abgewiesen, gute PIN fuehrt zu Codes`() {
        val ui = TestOberflaeche()
        val vm = EinfuehrungViewModel(ui)
        vm.laden()
        assertEquals(Schritt.PIN, vm.stand.value.schritt)
        "123456".forEach(vm::ziffer)
        vm.pinWeiter()
        assertEquals(R.string.einf_pin_folge, vm.stand.value.meldung)
        assertEquals(false, vm.stand.value.pinZweite)

        "482915".forEach(vm::ziffer)
        vm.pinWeiter()
        assertEquals(true, vm.stand.value.pinZweite)
        "482916".forEach(vm::ziffer)
        vm.pinWeiter()
        assertEquals(R.string.einf_pin_ungleich, vm.stand.value.meldung)
        assertNull(ui.ablage.stand.pin)

        "482915".forEach(vm::ziffer)
        vm.pinWeiter()
        "482915".forEach(vm::ziffer)
        vm.pinWeiter()
        assertEquals(Schritt.CODES, vm.stand.value.schritt)

        vm.codesErzeugen()
        assertEquals(5, vm.stand.value.codes?.size)
        vm.codesNotiert()
        assertNull(vm.stand.value.codes)
        assertEquals(Schritt.EXPORT, vm.stand.value.schritt)
    }
}

/** B-3: der Wächter selbst (nicht sein deutscher Titel) in `Lage.ausfaelle`. */
private val WaechterUhr = de.ble1st.vigil.kern.waechter.Waechter.UHR
