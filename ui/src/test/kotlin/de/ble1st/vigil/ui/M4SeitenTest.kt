package de.ble1st.vigil.ui

import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.einstellungen.EinstellungenViewModel
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.nachweis.KachelEntschaerfenViewModel
import de.ble1st.vigil.ui.nachweis.KachelPhase
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import de.ble1st.vigil.ui.protokoll.Sicherheitsfilter
import de.ble1st.vigil.ui.protokoll.SicherheitsprotokollViewModel
import de.ble1st.vigil.ui.schutz.AppsViewModel
import de.ble1st.vigil.ui.schutz.Appslogik
import de.ble1st.vigil.ui.schutz.Appstatus
import de.ble1st.vigil.ui.schutz.Eingabelogik
import de.ble1st.vigil.ui.waechter.MeldungenViewModel
import de.ble1st.vigil.ui.waechter.Meldungsfilter
import de.ble1st.vigil.ui.waechter.WaechterViewModel
import de.ble1st.vigil.ui.waechter.Waechterlogik
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** M4 Dl. 4 ohne Oberfläche: Wächter, Meldungen, Apps, Eingabe, Sicherheitsprotokoll, E-55. */
@OptIn(ExperimentalCoroutinesApi::class)
class M4SeitenTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val pin = "482915"

    private fun ui() = TestOberflaeche().apply {
        wahl = Richtlinienwahl(Stufe.ALLTAG)
        nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
        nachweis.codesErzeugen(ersetzen = false)
        waechter = M4Beispiele.waechter
        zeilen = M4Beispiele.zeilen
        apps = M4Beispiele.apps
        eingabe = M4Beispiele.eingabe
        sicherheit = M4Beispiele.sicherheit
    }

    private fun Nachweisfluss.pinEingeben() {
        assertTrue(dialog.value is Dialogzustand.Pin)
        pin.forEach(::ziffer)
        pinBestaetigen()
    }

    @Test
    fun `Waechter - Zustand und Ausfall getrennt (Ausfall ist nicht Zustand)`() {
        val vm = WaechterViewModel(ui()).also { it.laden() }
        val z = vm.stand.value
        // Bedienungshilfen: Zustand „in Ordnung“, gleichzeitig Ausfall – beides sichtbar, keins verdeckt das andere.
        assertEquals(StatusStufe.OK, z.zustand(Waechter.BEDIENUNGSHILFEN).stufe)
        assertTrue(z.ausfall(Waechter.BEDIENUNGSHILFEN).faellt)
        assertEquals(StatusStufe.GEFAHR, z.zustand(Waechter.ADB).stufe)
        assertFalse(z.ausfall(Waechter.ADB).faellt)
        assertEquals(StatusStufe.HINWEIS, z.zustand(Waechter.ZERO_TRUST).stufe)
        assertEquals(R.string.w_zustand_aus, z.zustand(Waechter.ZERO_TRUST).text)
        assertEquals(R.string.w_zustand_keine_grundlinie, z.zustand(Waechter.KONTEN).text)
    }

    @Test
    fun `Jetzt pruefen laesst den Gesamtlauf laufen`() {
        val ui = ui()
        val vm = WaechterViewModel(ui).also { it.laden() }
        vm.jetztPruefen()
        assertEquals(1, ui.gesamtlaeufe)
        assertEquals(Waechter.entries.size, vm.stand.value.geprueft)
    }

    @Test
    fun `Grundlinie uebernehmen nur mit frischer PIN, ohne Code und ohne Biometrie`() {
        val ui = ui().apply { biometrieZu = true }
        val vm = WaechterViewModel(ui).also { it.laden() }
        vm.uebernehmen(Waechter.BEDIENUNGSHILFEN)
        val d = vm.fluss.dialog.value as Dialogzustand.Pin
        assertFalse(d.codeMoeglich)
        assertFalse(d.biometrie)
        assertTrue(ui.uebernommen.isEmpty())
        vm.fluss.pinEingeben()
        assertEquals(listOf(Waechter.BEDIENUNGSHILFEN), ui.uebernommen)
        assertEquals(R.string.w_uebernommen, vm.stand.value.meldung)
    }

    @Test
    fun `Meldungen - nur ab Warnung, neueste zuerst, gelesen nur lokal`() {
        val ui = ui()
        val vm = MeldungenViewModel(ui).also { it.laden() }
        val m = checkNotNull(vm.stand.value.meldungen)
        assertEquals(listOf(5L, 2L, 1L), m.map { it.n })
        assertTrue(m.none { it.ereignis.stufe == Meldestufe.HINWEIS })
        vm.filter(Meldungsfilter.GEFAHR)
        assertEquals(listOf(1L), vm.stand.value.sichtbar.map { it.n })
        vm.detail(m.first())
        assertEquals(setOf(5L), ui.gelesenNr)
        assertEquals(2, vm.stand.value.ungelesen)
        // B-6 (1.1.1): „Gelesen“ entfernt die Mitteilung dieser Meldung, ein zweites Öffnen nichts mehr.
        assertEquals(listOf(setOf(m.first().ereignis.schluessel)), ui.entfernt)
        vm.detail(null)
        vm.detail(m.first())
        assertEquals(1, ui.entfernt.size)
        vm.alleGelesen()
        assertEquals(setOf(1L, 2L, 5L), ui.gelesenNr)
        // „Alle gelesen“ entfernt alle Meldungs-Mitteilungen (samt Sammelmitteilung).
        assertEquals(null, ui.entfernt.last())
        assertEquals(M4Beispiele.zeilen, ui.zeilen) // Protokoll unberührt
    }

    @Test
    fun `letzte Ereignisse eines Waechters aus dem Protokoll`() {
        val l = Waechterlogik.letzte(M4Beispiele.zeilen, Waechter.BENACHRICHTIGUNGSZUGRIFF)
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), l.map { it.first.n })
    }

    @Test
    fun `Apps - Freigeben ist ein Auftrag der Oberflaeche mit frischem Nachweis`() {
        val ui = ui().apply { antworten = mutableListOf(Ergebnis.BrauchtFrischePin(emptySet())) }
        val vm = AppsViewModel(ui).also { it.laden() }
        vm.freigeben(M4Beispiele.app)
        val erwartet = Auftrag.Pakete(setOf(M4Beispiele.app.paket), pausieren = false, Herkunft.OBERFLAECHE)
        vm.fluss.pinEingeben()
        assertEquals(listOf(erwartet, erwartet), ui.auftraege.map { it.first })
        assertNotNull(ui.auftraege.last().second.nachweis)
    }

    @Test
    fun `Apps - Rechte zurueck auch fuer Sensorrechte, Vertrauen als Auftrag`() {
        val ui = ui()
        val vm = AppsViewModel(ui).also { it.laden() }
        vm.rechteZurueck(M4Beispiele.app)
        assertEquals(
            Auftrag.Rechte(
                M4Beispiele.app.paket, setOf(M4Beispiele.KAMERA, M4Beispiele.KONTAKTE), false, Herkunft.OBERFLAECHE,
            ),
            ui.auftraege.single().first,
        )
        // Nichts entzogen ⇒ kein Auftrag.
        vm.rechteZurueck(M4Beispiele.app.copy(entzogen = emptySet()))
        assertEquals(1, ui.auftraege.size)
        vm.vertrauen(M4Beispiele.app, true)
        assertEquals(Auftrag.Vertrauen(M4Beispiele.app.paket, true, Herkunft.OBERFLAECHE), ui.auftraege.last().first)
        assertEquals(Appstatus.PAUSIERT, Appslogik.status(M4Beispiele.app))
        // Zurückgegeben und nicht erteilt ⇒ Hinweis „selbst erteilen“; erteilt oder wieder entzogen ⇒ keiner.
        val zurueck = M4Beispiele.app.copy(entzogen = emptySet(), zurueckgegeben = setOf(M4Beispiele.KAMERA))
        assertEquals(setOf(M4Beispiele.KAMERA), Appslogik.selbstErteilen(zurueck))
        assertTrue(Appslogik.selbstErteilen(zurueck.copy(gewaehrt = setOf(M4Beispiele.KAMERA))).isEmpty())
        assertTrue(Appslogik.selbstErteilen(M4Beispiele.app.copy(zurueckgegeben = M4Beispiele.app.entzogen)).isEmpty())
    }

    @Test
    fun `Eingabe - Dritt-Dienst schalten mit PIN und Auftrag, System-Dienst nie`() {
        val ui = ui().apply { wahl = Richtlinienwahl(Stufe.FESTUNG) }
        val vm = EinstellungenViewModel(ui, ui).also { it.ladenMitEingabe() }
        val lage = checkNotNull(vm.stand.value.eingabe)
        vm.eingabeSchalten(lage.eintraege.first { it.system }, false)
        assertTrue(vm.fluss.dialog.value == null)
        vm.eingabeSchalten(lage.eintraege.first { it.paket == "org.example.tastatur" }, true)
        vm.fluss.pinEingeben()
        assertEquals(setOf("org.example.tastatur"), ui.werte?.eingabeFreigabe)
        val a = ui.auftraege.single().first
        assertEquals(Auftrag.Einzeln(Einstellwerte.EINGABE, true, Herkunft.OBERFLAECHE), a)
    }

    @Test
    fun `Eingabe - L4 sichtbar, wenn die aktive Dritt-Tastatur fehlt oder keine System-Tastatur da ist`() {
        val l = M4Beispiele.eingabe
        assertEquals(listOf(Pruefcode.L4_IME_FEHLT), Eingabelogik.l4(l, emptySet()))
        assertEquals(emptyList<Pruefcode>(), Eingabelogik.l4(l, setOf("org.example.tastatur")))
        val ohneSystem = l.copy(eintraege = l.eintraege.filterNot { it.system })
        assertTrue(Pruefcode.L4_KEINE_SYSTEM_IME in Eingabelogik.l4(ohneSystem, setOf("org.example.tastatur")))
        assertEquals(KatalogId("accessibility_ime_allowlist"), Einstellwerte.EINGABE)
    }

    @Test
    fun `Sicherheitsprotokoll - neueste zuerst, Filter Stufe und ohne Alarm`() {
        val vm = SicherheitsprotokollViewModel(ui()).also { it.laden() }
        assertEquals(listOf(4L, 3L, 2L, 1L), vm.stand.value.gefiltert.map { it.eintrag.id })
        vm.filter(Sicherheitsfilter.GEFAHR)
        assertEquals(listOf(1L), vm.stand.value.gefiltert.map { it.eintrag.id })
        assertTrue(vm.stand.value.gefiltert.single().vorNeustart)
        vm.filter(Sicherheitsfilter.OHNE)
        assertEquals(listOf(3L), vm.stand.value.gefiltert.map { it.eintrag.id })
    }

    @Test
    fun `E-55 Neustart-Kachel mit Biometrie statt PIN, nie mit Code`() {
        val ui = ui().apply { biometrieZu = true }
        val vm = KachelEntschaerfenViewModel(ui, Kachelart.NEUSTART)
        vm.pruefen()
        assertEquals(KachelPhase.NEUSTART, vm.phase.value)
        vm.neustarten()
        val d = vm.fluss.dialog.value as Dialogzustand.Pin
        assertTrue(d.biometrie)
        assertFalse(d.codeMoeglich)
        vm.fluss.biometrieErgebnis { }
        assertEquals(listOf("neustart-biometrie"), ui.neustarts)
        assertEquals(KachelPhase.NEUSTART_LAEUFT, vm.phase.value)
    }

    @Test
    fun `E-55 gescheiterte Biometrie-Probe startet nie neu`() {
        val ui = ui().apply { biometrieZu = true }
        val vm = KachelEntschaerfenViewModel(ui, Kachelart.NEUSTART)
        vm.pruefen()
        vm.neustarten()
        vm.fluss.biometrieErgebnis { error("Mac rechnet nicht") }
        assertTrue(ui.neustarts.isEmpty())
        assertEquals(KachelPhase.NEUSTART, vm.phase.value)
    }
}
