package de.ble1st.vigil.ui

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Zusatz
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.einstellungen.EinstellungenViewModel
import de.ble1st.vigil.ui.einstellungen.PinAendernViewModel
import de.ble1st.vigil.ui.einstellungen.PinPhase
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Einstellungen ohne Oberfläche: Werte ⇒ Auftrag (E-43), PIN ändern, Codes neu, Biometrie nur mit PIN (E-49). */
@OptIn(ExperimentalCoroutinesApi::class)
class EinstellungenTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val pin = "482915"

    private fun ui(wahl: Richtlinienwahl = Richtlinienwahl(Stufe.ALLTAG)) = TestOberflaeche().apply {
        this.wahl = wahl
        nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
        nachweis.codesErzeugen(ersetzen = false)
    }

    private fun EinstellungenViewModel.pinEingeben(p: String = pin) {
        assertTrue(fluss.dialog.value is Dialogzustand.Pin)
        p.forEach(fluss::ziffer)
        fluss.pinBestaetigen()
    }

    @Test
    fun `Werteaenderung bei aktiver ID - PIN, speichern, dann Auftrag Einzeln ueber den Pfad`() {
        val ui = ui(Richtlinienwahl(Stufe.ALLTAG, zusatz = setOf(Zusatz.UNTERWEGS)))
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        val neu = Einstellwerte(starkeAuthStunden = 8)
        vm.wert(neu)
        assertEquals(Einstellwerte(), ui.werte)
        assertFalse((vm.fluss.dialog.value as Dialogzustand.Pin).biometrie)
        vm.pinEingeben()
        assertEquals(neu, ui.werte)
        val (a, _) = ui.auftraege.single()
        assertEquals(Auftrag.Einzeln(Einstellwerte.STARKE_AUTH, true, Herkunft.OBERFLAECHE), a)
        assertEquals(R.string.werte_gespeichert, vm.stand.value.meldung)
    }

    @Test
    fun `Werteaenderung bei inaktiver ID - nur speichern, kein Auftrag`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.wert(Einstellwerte(sperrzeitSekunden = 30))
        vm.pinEingeben()
        assertEquals(30, ui.werte?.sperrzeitSekunden)
        assertTrue(ui.auftraege.isEmpty())
    }

    @Test
    fun `verweigerter Auftrag nimmt den Wert zurueck, falsche PIN speichert nichts`() {
        val ui = ui(Richtlinienwahl(Stufe.ALLTAG, zusatz = setOf(Zusatz.UNTERWEGS)))
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.wert(Einstellwerte(sperrzeitSekunden = 15))
        vm.pinEingeben("999999")
        assertEquals(Einstellwerte(), ui.werte)
        vm.fluss.abbrechen()
        assertEquals(Einstellwerte(), ui.werte)

        ui.antworten = mutableListOf(Ergebnis.Verweigert("Prüfstelle verweigert"))
        vm.wert(Einstellwerte(sperrzeitSekunden = 15))
        vm.pinEingeben()
        assertTrue(vm.fluss.dialog.value is Dialogzustand.Verweigert)
        vm.fluss.abbrechen()
        assertEquals(Einstellwerte(), ui.werte)
        assertEquals(R.string.werte_zurueckgenommen, vm.stand.value.meldung)
    }

    @Test
    fun `ungueltiger Wert wird gar nicht erst angefragt`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.wert(Einstellwerte(dnsHost = "kein host"))
        assertNull(vm.fluss.dialog.value)
        assertEquals(R.string.werte_ungueltig, vm.stand.value.meldung)
    }

    @Test
    fun `Codes neu nur mit PIN - alte ungueltig, neue einmal angezeigt`() {
        val ui = ui()
        val alt = checkNotNull(ui.ablage.stand.codes)
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.codesNeu()
        vm.pinEingeben("999999")
        assertNull(vm.stand.value.codes)
        vm.fluss.abbrechen()
        vm.codesNeu()
        vm.pinEingeben()
        assertEquals(5, vm.stand.value.codes?.size)
        assertTrue(ui.ablage.stand.codes !== alt)
        vm.codesNotiert()
        assertNull(vm.stand.value.codes)
    }

    @Test
    fun `Biometrie zulassen fragt die PIN ohne Biometrie-Knopf`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.biometrie(true)
        assertFalse((vm.fluss.dialog.value as Dialogzustand.Pin).biometrie)
        vm.pinEingeben()
        assertNull(vm.fluss.dialog.value)
        assertTrue(vm.fluss.zuletztBestanden)
    }

    @Test
    fun `PIN aendern - alte falsch zaehlt, neue Regeln, danach gilt nur die neue`() {
        val ui = ui()
        val vm = PinAendernViewModel(ui)
        fun tippen(p: String) {
            p.forEach(vm::ziffer)
            vm.weiter()
        }
        tippen("111111")
        tippen("123456")
        assertEquals(R.string.einf_pin_folge, vm.stand.value.meldung)
        assertEquals(PinPhase.NEU, vm.stand.value.phase)
        tippen("739164")
        tippen("739164")
        assertEquals(R.string.pin_alt_falsch, vm.stand.value.meldung)
        assertEquals(PinPhase.ALT, vm.stand.value.phase)

        tippen(pin)
        tippen("739164")
        tippen("739164")
        assertTrue(vm.stand.value.fertig)
        assertEquals(Pinantwort.Bestanden, ui.nachweis.pinPruefen("739164".toCharArray()))
        assertTrue(ui.nachweis.pinPruefen(pin.toCharArray()) is Pinantwort.Falsch)
    }
}
