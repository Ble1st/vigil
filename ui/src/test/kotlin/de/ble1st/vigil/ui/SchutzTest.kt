package de.ble1st.vigil.ui

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Zusatz
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.schutz.Richtlinientexte
import de.ble1st.vigil.ui.schutz.SchutzViewModel
import de.ble1st.vigil.ui.schutz.Stufenlogik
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

/** Stufen-Seite ohne Oberfläche: Diff, ADB-Schalter (E-48), Festung → Alltag nur mit PIN, Einzelschalter. */
@OptIn(ExperimentalCoroutinesApi::class)
class SchutzTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val debugging = Stufenlogik.DEBUGGING

    private fun ui(stufe: Stufe?) = TestOberflaeche().apply { wahl = Richtlinienwahl(stufe) }

    private fun vm(ui: TestOberflaeche) = SchutzViewModel(ui).also { it.laden() }

    @Test
    fun `Festung nach Alltag - Diff zeigt genau die Festung-IDs als aus, nichts an`() {
        val vm = vm(ui(Stufe.FESTUNG))
        vm.stufe(Stufe.ALLTAG)
        val d = checkNotNull(vm.stand.value.diff)
        assertEquals(Profile.FESTUNG - Profile.ALLTAG, d.aus)
        assertTrue(d.ein.isEmpty())
    }

    @Test
    fun `Alltag nach Festung - Diff an mit aussperr-relevanten IDs, Zusatz additiv`() {
        val vm = vm(ui(Stufe.ALLTAG))
        vm.stufe(Stufe.FESTUNG)
        val d = checkNotNull(vm.stand.value.diff)
        assertEquals(Profile.FESTUNG - Profile.ALLTAG, d.ein)
        assertTrue(d.aus.isEmpty())
        assertTrue(KatalogId("self_protection") in d.relevant)
        vm.unterwegs(true)
        assertEquals(Profile.FESTUNG - Profile.ALLTAG + Profile.UNTERWEGS, checkNotNull(vm.stand.value.diff).ein)
    }

    @Test
    fun `Unterwegs aus schaltet nur seine IDs ab`() {
        val ui = ui(Stufe.ALLTAG).apply { wahl = wahl.copy(zusatz = setOf(Zusatz.UNTERWEGS)) }
        val vm = vm(ui)
        vm.unterwegs(false)
        assertEquals(Profile.UNTERWEGS, checkNotNull(vm.stand.value.diff).aus)
    }

    @Test
    fun `ADB-Sperre jetzt aus waehlt debugging ab, der Rest der Stufe gilt`() {
        val ui = ui(null)
        val vm = vm(ui)
        assertTrue(checkNotNull(vm.stand.value.entwurf).adbSperre)
        vm.adbSperre(false)
        val w = checkNotNull(vm.stand.value.neueWahl)
        assertTrue(debugging in w.aus)
        val alltag = Profile.wirksam(Richtlinienwahl(Stufe.ALLTAG), 0)
        assertEquals(alltag - debugging, checkNotNull(vm.stand.value.diff).ein)
        vm.anwenden()
        val (a, _) = ui.auftraege.single()
        assertEquals(Herkunft.OBERFLAECHE, a.herkunft)
        assertTrue(debugging in (a as Auftrag.Wahl).wahl.aus)
        assertTrue(vm.stand.value.adbOffen)
        assertFalse(debugging in ui.sollIds)
    }

    @Test
    fun `ADB-Sperre jetzt setzen ist ein Einzelauftrag, offen danach nicht mehr`() {
        val ui = ui(Stufe.ALLTAG).apply { wahl = wahl.copy(aus = setOf(debugging)) }
        val vm = vm(ui)
        assertTrue(vm.stand.value.adbOffen)
        assertFalse(checkNotNull(vm.stand.value.entwurf).adbSperre)
        vm.adbJetztSetzen()
        assertEquals(Auftrag.Einzeln(debugging, true, Herkunft.OBERFLAECHE), ui.auftraege.single().first)
        assertFalse(vm.stand.value.adbOffen)
    }

    @Test
    fun `Festung nach Alltag braucht PIN - erst mit Nachweis fuer genau diesen Auftrag`() {
        val ui = ui(Stufe.FESTUNG)
        ui.nachweis.pinSetzen("482915".toCharArray(), "482915".toCharArray())
        val aus = Profile.FESTUNG - Profile.ALLTAG
        ui.antworten = mutableListOf(Ergebnis.BrauchtFrischePin(aus))
        val vm = vm(ui)
        vm.stufe(Stufe.ALLTAG)
        vm.anwenden()
        assertTrue(vm.fluss.dialog.value is Dialogzustand.Pin)
        assertNull(ui.auftraege.single().second.nachweis)
        "482915".forEach(vm.fluss::ziffer)
        vm.fluss.pinBestaetigen()
        assertEquals(2, ui.auftraege.size)
        val (a, f) = ui.auftraege.last()
        assertEquals(ui.auftraege.first().first, a)
        assertNotNull(f.nachweis)
        assertEquals(aus, f.nachweis?.umfang)
        assertEquals(Stufe.ALLTAG, ui.wahl.stufe)
    }

    @Test
    fun `Einzelschalter laufen als Einzelauftrag ueber den Pfad, kein Auftrag ohne Diff`() {
        val ui = ui(Stufe.ALLTAG)
        val vm = vm(ui)
        vm.anwenden()
        assertTrue(ui.auftraege.isEmpty())
        vm.einzeln(KatalogId("forensik_schutz"), true)
        val erwartet = Auftrag.Einzeln(KatalogId("forensik_schutz"), true, Herkunft.OBERFLAECHE)
        assertEquals(erwartet, ui.auftraege.single().first)
    }

    @Test
    fun `Soll nicht lesbar - keine Lage, kein Entwurf`() {
        val ui = ui(Stufe.ALLTAG).apply { schutzLesbar = false }
        val vm = vm(ui)
        assertTrue(vm.stand.value.gelesen)
        assertNull(vm.stand.value.lage)
        vm.anwenden()
        assertTrue(ui.auftraege.isEmpty())
    }

    @Test
    fun `jede Katalog-ID hat Klartextname, Erklaerung und API-Herkunft`() {
        assertEquals(Katalog.ids.map { it.wert }.toSet(), Richtlinientexte.ids)
        assertTrue(Katalog.ids.all { Richtlinientexte.zu(it)?.api?.isNotBlank() == true })
        assertTrue(Richtlinientexte.MIT_WERT.all { it in Katalog.ids })
    }
}
