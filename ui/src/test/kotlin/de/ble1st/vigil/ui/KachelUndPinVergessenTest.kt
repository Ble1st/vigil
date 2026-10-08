package de.ble1st.vigil.ui

import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.aenderung.Kachelstand
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.einstellungen.PinAendernViewModel
import de.ble1st.vigil.ui.einstellungen.PinPhase
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.nachweis.KachelEnde
import de.ble1st.vigil.ui.nachweis.KachelEntschaerfenViewModel
import de.ble1st.vigil.ui.nachweis.KachelPhase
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

/** Entschärfen aus der Kachel (Sitzung ≠ Nachweis, Neustart mit PIN) und „PIN vergessen“ (E-51) ohne Oberfläche. */
@OptIn(ExperimentalCoroutinesApi::class)
class KachelUndPinVergessenTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val pin = "482915"
    private val usb = KatalogId("usb_file_transfer")
    private val ui = TestOberflaeche().apply { nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray()) }

    private fun KachelEntschaerfenViewModel.pinEingeben(p: String = pin) {
        assertTrue(fluss.dialog.value is Dialogzustand.Pin)
        p.forEach(fluss::ziffer)
        fluss.pinBestaetigen()
    }

    @Test
    fun `gesperrtes Geraet - nur der Hinweis, keine PIN-Abfrage, kein Auftrag`() {
        ui.gesperrt = true
        val vm = KachelEntschaerfenViewModel(ui, Kachelart.USB_UEBERTRAGUNG)
        vm.pruefen()
        assertEquals(KachelPhase.GESPERRT, vm.phase.value)
        assertNull(vm.fluss.dialog.value)
        assertTrue(ui.auftraege.isEmpty())
        // Nach dem Entsperren beginnt der Nachweis.
        ui.gesperrt = false
        vm.pruefen()
        assertEquals(KachelPhase.USB, vm.phase.value)
    }

    @Test
    fun `USB erlauben - die Sitzung genuegt nie, erst frischer Nachweis, dann Auftrag als OBERFLAECHE`() {
        // Eine eben bestandene PIN in der App (Sitzung noch frisch) ersetzt den Nachweis nicht.
        ui.nachweis.pinPruefen(pin.toCharArray())
        ui.antworten += de.ble1st.vigil.kern.aenderung.Ergebnis.BrauchtFrischePin(setOf(usb))
        val vm = KachelEntschaerfenViewModel(ui, Kachelart.USB_UEBERTRAGUNG)
        vm.pruefen()
        assertEquals(Auftrag.Einzeln(usb, false, Herkunft.OBERFLAECHE), ui.auftraege.single().first)
        assertNull(ui.auftraege.single().second.nachweis)
        vm.pinEingeben()
        val (auftrag, freigabe) = ui.auftraege.last()
        assertEquals(Herkunft.OBERFLAECHE, auftrag.herkunft)
        assertNotNull(freigabe.nachweis)
        assertEquals(KachelEnde(R.string.kachel_usb_erlaubt), vm.ende.value)
    }

    @Test
    fun `USB - Abbruch der PIN schliesst ohne Aenderung`() {
        ui.antworten += de.ble1st.vigil.kern.aenderung.Ergebnis.BrauchtFrischePin(setOf(usb))
        val vm = KachelEntschaerfenViewModel(ui, Kachelart.USB_UEBERTRAGUNG)
        vm.pruefen()
        vm.fluss.abbrechen()
        assertEquals(KachelEnde(null), vm.ende.value)
        assertEquals(1, ui.auftraege.size)
    }

    @Test
    fun `Neustart - Rueckfrage, dann frische PIN im selben Vorgang, ohne Code-Umschalter`() {
        val vm = KachelEntschaerfenViewModel(ui, Kachelart.NEUSTART)
        vm.pruefen()
        assertEquals(KachelPhase.NEUSTART, vm.phase.value)
        vm.neustarten()
        val d = vm.fluss.dialog.value as Dialogzustand.Pin
        assertFalse(d.codeMoeglich || d.biometrie)
        vm.pinEingeben("000000")
        assertTrue(ui.neustarts.isEmpty())
        vm.fluss.abbrechen()
        assertEquals(KachelPhase.NEUSTART, vm.phase.value)
        vm.neustarten()
        vm.pinEingeben()
        assertEquals(listOf("neustart"), ui.neustarts)
        assertEquals(KachelPhase.NEUSTART_LAEUFT, vm.phase.value)
    }

    @Test
    fun `Neustart bei Anruf verweigert - schon vor der PIN und auch nach der PIN`() {
        ui.anruf = true
        val vm = KachelEntschaerfenViewModel(ui, Kachelart.NEUSTART)
        vm.pruefen()
        assertEquals(KachelPhase.ANRUF, vm.phase.value)
        vm.neustarten()
        assertNull(vm.fluss.dialog.value)
        // Der Anruf beginnt erst nach dem Öffnen: die Prüfung nach der PIN verweigert trotzdem.
        ui.anruf = false
        val vm2 = KachelEntschaerfenViewModel(ui, Kachelart.NEUSTART).also { it.pruefen() }
        ui.anruf = null
        vm2.neustarten()
        vm2.pinEingeben()
        assertEquals(KachelPhase.ANRUF, vm2.phase.value)
        assertTrue(ui.neustarts.isEmpty())
    }

    @Test
    fun `ohne Device Owner nicht verfuegbar`() {
        ui.kachelstand = Kachelstand.NICHT_VERFUEGBAR
        val vm = KachelEntschaerfenViewModel(ui, Kachelart.USB_UEBERTRAGUNG).also { it.pruefen() }
        assertEquals(KachelPhase.NICHT_VERFUEGBAR, vm.phase.value)
        assertTrue(ui.auftraege.isEmpty())
    }

    @Test
    fun `PIN vergessen - Code zuerst geprueft, dann verbraucht, Erfolg setzt die Bremse zurueck (E-51, E-56)`() {
        val codes = requireNotNull(ui.nachweis.codesErzeugen(ersetzen = false))
        val vm = PinAendernViewModel(ui, mitCode = true)
        assertEquals(PinPhase.CODE, vm.stand.value.phase)
        vm.codeWeiter("12-3")
        assertEquals(R.string.pin_code_ungueltig, vm.stand.value.meldung)
        // E-56: ein falscher Code fällt sofort auf (vor der neuen PIN) und zählt in die Bremse.
        vm.codeWeiter("AAAA-AAAA")
        assertEquals(R.string.pin_code_falsch, vm.stand.value.meldung)
        assertEquals(PinPhase.CODE, vm.stand.value.phase)
        assertEquals(1, ui.bremse.stand.fehlversuche)
        assertEquals(5, ui.ablage.stand.codes?.uebrig)
        vm.codeWeiter(codes[2].lowercase())
        assertEquals(PinPhase.NEU, vm.stand.value.phase)
        "739164".forEach(vm::ziffer)
        vm.weiter()
        "739164".forEach(vm::ziffer)
        vm.weiter()
        assertTrue(vm.stand.value.fertig)
        assertEquals(R.string.pin_neu_gesetzt, vm.stand.value.meldung)
        assertEquals(4L, vm.stand.value.meldungZahl)
        assertEquals(4, ui.ablage.stand.codes?.uebrig)
        assertEquals("E-56: Erfolg setzt die Bremse zurück", 0, ui.bremse.stand.fehlversuche)
        assertEquals(Pinantwort.Bestanden, ui.nachweis.pinPruefen("739164".toCharArray()))
    }

    @Test
    fun `PIN aendern bietet den Code-Weg an, falscher Code zaehlt und die Sperre laeuft als Countdown`() {
        requireNotNull(ui.nachweis.codesErzeugen(ersetzen = false))
        val vm = PinAendernViewModel(ui)
        vm.codeWeg(true)
        assertTrue(vm.stand.value.mitCode)
        repeat(5) {
            vm.codeWeiter("AAAA-AAAA")
            "739164".forEach(vm::ziffer)
            vm.weiter()
            "739164".forEach(vm::ziffer)
            vm.weiter()
        }
        assertEquals(5, ui.bremse.stand.fehlversuche)
        assertTrue(vm.stand.value.sperreRestS > 0)
        assertEquals(PinPhase.CODE, vm.stand.value.phase)
        vm.codeWeg(false)
        assertEquals(PinPhase.ALT, vm.stand.value.phase)
        assertTrue("Sperre bleibt beim Wegwechsel", vm.stand.value.sperreRestS > 0)
    }
}
