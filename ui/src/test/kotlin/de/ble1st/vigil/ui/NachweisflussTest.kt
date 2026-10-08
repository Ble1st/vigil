package de.ble1st.vigil.ui

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.sicherheit.PinBremse
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import de.ble1st.vigil.ui.nachweis.PinMeldung
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Der Nachweis-Ablauf (ViewModel-Baustein) gegen echte `Nachweisstelle`/`FrischePin` und einen geskripteten Pfad. */
@OptIn(ExperimentalCoroutinesApi::class)
class NachweisflussTest {
    private val ui = TestOberflaeche()
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val ergebnisse = mutableListOf<Ergebnis?>()
    private val fluss = Nachweisfluss(ui, scope) { ergebnisse += it }

    private val adb = KatalogId("debugging")
    private val auftrag = Auftrag.Wahl(Richtlinienwahl(Stufe.ALLTAG), Herkunft.OBERFLAECHE)
    private val urteil =
        Urteil.Bestaetigung(listOf(Pruefcode.L1_ADB_BESTAETIGEN), BESTAETIGUNGSWORT, setOf("debugging"), 2)

    private fun pinSetzen() = scope.runCurrent().also {
        ui.nachweis.pinSetzen("482915".toCharArray(), "482915".toCharArray())
    }

    private fun tippen(pin: String) {
        pin.forEach(fluss::ziffer)
        fluss.pinBestaetigen()
        scope.runCurrent()
    }

    @Test
    fun `Wort, dann PIN, dann derselbe Auftrag mit Wort und Token`() {
        pinSetzen()
        ui.antworten = mutableListOf(
            Ergebnis.BrauchtBestaetigung(urteil),
            Ergebnis.BrauchtFrischePin(setOf(adb)),
            Ergebnis.Ausgefuehrt(emptyList(), true),
        )
        fluss.ausfuehren(auftrag)
        assertEquals(Dialogzustand.Wort(urteil.codes, wortNoetig = true), fluss.dialog.value)

        fluss.wortBestaetigen("aussperr")
        assertEquals(true, (fluss.dialog.value as Dialogzustand.Wort).falsch)
        fluss.wortBestaetigen(" aussperren ")
        assertTrue(fluss.dialog.value is Dialogzustand.Pin)

        tippen("482915")
        assertNull(fluss.dialog.value)
        assertEquals(3, ui.auftraege.size)
        assertTrue(ui.auftraege.all { it.first == auftrag })
        val letzte = ui.auftraege.last().second
        assertEquals(BESTAETIGUNGSWORT, letzte.wort)
        assertEquals(setOf(Pruefcode.L1_ADB_BESTAETIGEN), letzte.bestaetigt)
        val n = requireNotNull(letzte.nachweis)
        assertEquals(setOf(adb), n.umfang)
        assertEquals(auftrag, n.auftrag)
        assertTrue(ergebnisse.single() is Ergebnis.Ausgefuehrt)
    }

    @Test
    fun `falsche PIN - Fehlversuche, ab dem fuenften Bremse mit Countdown, kein Auftrag`() {
        pinSetzen()
        ui.antworten = mutableListOf(Ergebnis.BrauchtFrischePin(setOf(adb)))
        fluss.ausfuehren(auftrag)
        repeat(PinBremse.FREI) { tippen("000001") }
        val p = fluss.dialog.value as Dialogzustand.Pin
        assertEquals(PinMeldung.FALSCH, p.meldung)
        assertEquals(PinBremse.FREI, p.fehlversuche)
        tippen("000001")
        assertEquals(PinBremse.ERSTE_SPERRE_MS / 1000, (fluss.dialog.value as Dialogzustand.Pin).sperreRestS)
        // Gesperrt: Ziffern werden nicht angenommen.
        fluss.ziffer('4')
        assertEquals(0, (fluss.dialog.value as Dialogzustand.Pin).ziffern)
        assertEquals(1, ui.auftraege.size)
        fluss.abbrechen()
        assertEquals(listOf<Ergebnis?>(null), ergebnisse)
    }

    @Test
    fun `Verweigert zeigt die Codes, Sitzung ohne Nachweis gibt kein Token`() {
        ui.antworten = mutableListOf(
            Ergebnis.Verweigert("Prüfstelle verweigert", listOf(Pruefcode.L4_KEINE_SYSTEM_IME)),
        )
        fluss.ausfuehren(auftrag)
        assertEquals(
            Dialogzustand.Verweigert(listOf(Pruefcode.L4_KEINE_SYSTEM_IME), "Prüfstelle verweigert"),
            fluss.dialog.value,
        )
        assertNull(ui.nachweisAusstellen(setOf(adb), auftrag))
    }

    @Test
    fun `nach Display aus verfaellt die Frische (V-M3-06)`() {
        pinSetzen()
        fluss.nurNachweis()
        scope.runCurrent()
        tippen("482915")
        assertTrue(fluss.zuletztBestanden)
        assertTrue(ui.frischePin.nochFrisch())
        ui.frischePin.verfallen()
        assertNull(ui.nachweisAusstellen(setOf(adb), auftrag))
    }
}
