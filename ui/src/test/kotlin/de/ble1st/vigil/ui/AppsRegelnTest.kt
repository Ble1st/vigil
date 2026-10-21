package de.ble1st.vigil.ui

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.waechter.Appregel
import de.ble1st.vigil.kern.waechter.Appregister
import de.ble1st.vigil.kern.waechter.Appzustand
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.schutz.AppsViewModel
import de.ble1st.vigil.ui.schutz.Appslage
import de.ble1st.vigil.ui.schutz.Appslogik
import de.ble1st.vigil.ui.schutz.Appzeile
import de.ble1st.vigil.ui.schutz.apps.Appsfilter
import de.ble1st.vigil.ui.schutz.apps.Appsliste
import de.ble1st.vigil.ui.schutz.apps.alsSicht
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

/** Pro-App-Menü Paket 1 ohne Oberfläche: Nutzer-Pausieren, Einzelrechte, Register-Zeilen, Filter und Suche. */
@OptIn(ExperimentalCoroutinesApi::class)
class AppsRegelnTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val kamera = M4Beispiele.KAMERA
    private val kontakte = M4Beispiele.KONTAKTE

    /** Eine unauffällige, nicht pausierte Dritt-App mit zwei gewährten Rechten. */
    private val normal = M4Beispiele.app.copy(
        paket = "org.example.neu",
        name = "Neue App",
        pausiert = false,
        vonVigilPausiert = false,
        befunde = emptySet(),
        gewaehrt = setOf(kamera, kontakte),
        entzogen = emptySet(),
    )

    private fun vm(vararg apps: Appzeile): Pair<TestOberflaeche, AppsViewModel> {
        val ui = TestOberflaeche().apply { this.apps = Appslage(apps.toList(), zeroTrustAn = true) }
        return ui to AppsViewModel(ui).also { it.laden() }
    }

    // --- Nutzer-Pausieren und Einzelrechte --------------------------------------------------------------------------

    @Test
    fun `Nutzer pausiert ohne PIN - Auftrag der Oberflaeche, kein Nachweis, kein PIN-Dialog`() {
        val (ui, vm) = vm(normal)
        vm.pausieren(normal)
        val (auftrag, freigabe) = ui.auftraege.single()
        assertEquals(Auftrag.Pakete(setOf(normal.paket), pausieren = true, herkunft = Herkunft.OBERFLAECHE), auftrag)
        assertNull(freigabe.nachweis)
        assertFalse(vm.fluss.dialog.value is Dialogzustand.Pin)
        assertTrue(vm.stand.value.ergebnis != null)
    }

    @Test
    fun `Einzelrecht verweigern ist genau ein Recht, Zurueckgeben ein anderes Recht`() {
        val (ui, vm) = vm(normal, M4Beispiele.app)
        vm.regel(normal, Appregel.RECHT, kontakte, Appzustand.VERBOTEN)
        assertEquals(
            Auftrag.Rechte(normal.paket, setOf(kontakte), entziehen = true, herkunft = Herkunft.OBERFLAECHE),
            ui.auftraege.last().first,
        )
        vm.regel(M4Beispiele.app, Appregel.RECHT, kontakte, Appzustand.STANDARD)
        assertEquals(
            Auftrag.Rechte(M4Beispiele.app.paket, setOf(kontakte), entziehen = false, herkunft = Herkunft.OBERFLAECHE),
            ui.auftraege.last().first,
        )
    }

    @Test
    fun `Sensorrecht verweigern und zurueckgeben - nie erlauben`() {
        val (ui, vm) = vm(M4Beispiele.app, normal)
        vm.regel(M4Beispiele.app, Appregel.RECHT, kamera, Appzustand.ERLAUBT)
        assertTrue(ui.auftraege.isEmpty())
        vm.regel(M4Beispiele.app, Appregel.RECHT, kamera, Appzustand.STANDARD)
        assertEquals(
            Auftrag.Rechte(M4Beispiele.app.paket, setOf(kamera), entziehen = false, herkunft = Herkunft.OBERFLAECHE),
            ui.auftraege.single().first,
        )
        vm.regel(normal, Appregel.RECHT, kamera, Appzustand.VERBOTEN)
        assertEquals(2, ui.auftraege.size)
    }

    @Test
    fun `geschuetzte und vertraute Apps bekommen keine Verschaerfung`() {
        val geschuetzt = normal.copy(paket = "com.android.emergency", geschuetzt = true)
        val vertraut = normal.copy(paket = "org.example.vertraut", vertraut = true)
        val (ui, vm) = vm(geschuetzt, vertraut)
        vm.pausieren(geschuetzt)
        vm.regel(geschuetzt, Appregel.RECHT, kamera, Appzustand.VERBOTEN)
        vm.regel(vertraut, Appregel.RECHT, kamera, Appzustand.VERBOTEN)
        assertTrue(ui.auftraege.isEmpty())
        vm.pausieren(vertraut) // Pausieren bleibt möglich, Vertrauen schützt nur die Rechte (E-73)
        assertEquals(1, ui.auftraege.size)
    }

    @Test
    fun `Vertrauen ueber das Register - geben ist eine Lockerung, entziehen nicht`() {
        val (ui, vm) = vm(normal, normal.copy(paket = "org.example.v", vertraut = true))
        vm.regel(normal, Appregel.VERTRAUEN, null, Appzustand.ERLAUBT)
        assertEquals(Auftrag.Vertrauen(normal.paket, true, Herkunft.OBERFLAECHE), ui.auftraege.last().first)
        assertTrue(ui.auftraege.last().first.let { it is Auftrag.Appauftrag && it.lockert })
        vm.regel(normal.copy(paket = "org.example.v", vertraut = true), Appregel.VERTRAUEN, null, Appzustand.STANDARD)
        assertEquals(Auftrag.Vertrauen("org.example.v", false, Herkunft.OBERFLAECHE), ui.auftraege.last().first)
    }

    // --- Anzeige nach dem Auftrag, Register-Sicht -------------------------------------------------------------------

    @Test
    fun `erwartete Lage nach Pausieren und nach Verweigern`() {
        val lage = Appslage(listOf(normal), zeroTrustAn = true)
        val pause = Auftrag.Pakete(setOf(normal.paket), true, Herkunft.OBERFLAECHE)
        val pausiert = Appslogik.nach(lage, pause).apps.single()
        assertEquals(true, pausiert.pausiert)
        assertTrue(pausiert.vonVigilPausiert)
        val verweigert = Appslogik.nach(
            lage, Auftrag.Rechte(normal.paket, setOf(kontakte), entziehen = true, herkunft = Herkunft.OBERFLAECHE),
        ).apps.single()
        assertEquals(setOf(kontakte), verweigert.entzogen)
        val alle = Appslogik.nach(
            lage, Auftrag.Rechte(normal.paket, null, entziehen = true, herkunft = Herkunft.REAKTION),
        ).apps.single()
        assertEquals(normal.angefordert, alle.entzogen)
    }

    @Test
    fun `Detailseite kommt aus dem Register - Zeilen je Recht, Sensorrecht zurueckgebbar`() {
        val zeilen = Appregister.zeilen(M4Beispiele.app.alsSicht())
        assertEquals(
            listOf(Appregel.AUSFUEHREN, Appregel.RECHT, Appregel.RECHT, Appregel.VERTRAUEN, Appregel.MOBILDATEN),
            zeilen.map { it.regel },
        )
        val cam = zeilen.single { it.parameter == kamera }
        assertEquals(setOf(Appzustand.STANDARD), cam.waehlbar)
        val kon = zeilen.single { it.parameter == kontakte }
        assertEquals(setOf(Appzustand.STANDARD), kon.waehlbar)
        assertEquals(setOf(Appzustand.ERLAUBT), zeilen.first().waehlbar) // pausiert von Vigil: Freigeben
    }

    // --- Filter und Suche -------------------------------------------------------------------------------------------

    @Test
    fun `Filter - Pausiert, Auffaellig, Vertraut, Abweichung`() {
        val abweichend = normal.copy(paket = "org.example.abw", name = "Abweichung", vonVigilPausiert = true)
        val alle = M4Beispiele.apps.apps + abweichend
        fun namen(f: Appsfilter) = Appsliste.gefiltert(alle, f, "").map { it.name }
        assertEquals(3, namen(Appsfilter.ALLE).size)
        assertEquals(listOf("Vigil-Testapp"), namen(Appsfilter.PAUSIERT))
        assertEquals(listOf("Vigil-Testapp"), namen(Appsfilter.AUFFAELLIG))
        assertEquals(listOf("Notizen"), namen(Appsfilter.VERTRAUT))
        // Soll pausiert, Gerät nicht: Abweichung; die pausierte Test-App stimmt dagegen überein.
        assertEquals(listOf("Abweichung"), namen(Appsfilter.ABWEICHUNG))
    }

    @Test
    fun `Suche - Teilwort in Name oder Paket, Gross-Klein egal, Filter und Suche zusammen`() {
        val alle = M4Beispiele.apps.apps
        assertEquals(listOf("Notizen"), Appsliste.gefiltert(alle, Appsfilter.ALLE, "NOTIZ").map { it.name })
        assertEquals(listOf("Vigil-Testapp"), Appsliste.gefiltert(alle, Appsfilter.ALLE, " testapp ").map { it.name })
        assertEquals(2, Appsliste.gefiltert(alle, Appsfilter.ALLE, "").size)
        assertTrue(Appsliste.gefiltert(alle, Appsfilter.PAUSIERT, "notizen").isEmpty())
    }

    @Test
    fun `ViewModel - Filter und Suche bestimmen die sichtbare Liste`() {
        val (_, vm) = vm(M4Beispiele.app, normal)
        assertEquals(2, vm.stand.value.sichtbar.size)
        vm.filter(Appsfilter.PAUSIERT)
        assertEquals(listOf(M4Beispiele.app.paket), vm.stand.value.sichtbar.map { it.paket })
        vm.filter(Appsfilter.ALLE)
        vm.suche("neue")
        assertEquals(listOf(normal.paket), vm.stand.value.sichtbar.map { it.paket })
    }
}
