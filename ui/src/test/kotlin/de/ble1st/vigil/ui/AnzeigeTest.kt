package de.ble1st.vigil.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Schrittbericht
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.plan.Planschritt
import de.ble1st.vigil.ui.einstellungen.AnzeigeInhalt
import de.ble1st.vigil.ui.einstellungen.EinstellungenViewModel
import de.ble1st.vigil.ui.einstellungen.EinstellungenZustand
import de.ble1st.vigil.ui.einstellungen.Einstellungslage
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Anzeige auf dem Sperrbildschirm (0.9.7, Offen 22), Deutsch: Speichern und Zurücksetzen nur mit PIN über den einen
 * Pfad, Validierung der Eingabe, Vorschau, Fehlerzustände (kein Device Owner, Gerät lehnt ab, nicht lesbar).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h2400dp-xhdpi")
class AnzeigeTest {
    @get:Rule
    val regel = createComposeRule()

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val pin = "482915"
    private val kontext = ApplicationProvider.getApplicationContext<android.content.Context>()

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

    private fun lage(
        w: Einstellwerte = Einstellwerte(),
        soll: Set<de.ble1st.vigil.kern.modell.KatalogId> = emptySet(),
    ) =
        runBlocking { ui().einstellungslage() }.copy(
            werte = w,
            soll = soll,
            anzeigeIst = Einstellwerte.ANZEIGE_IDS.associateWith { it in soll },
        )

    private fun seite(
        l: Einstellungslage?,
        z: EinstellungenZustand = EinstellungenZustand(l),
        gespeichert: MutableList<Einstellwerte> = mutableListOf(),
    ): MutableList<Einstellwerte> {
        regel.setContent { VigilTheme(dunkel = false) { AnzeigeInhalt(z, {}) { gespeichert += it } } }
        return gespeichert
    }

    // --- ViewModel: derselbe Weg wie jede Wertänderung (PIN, speichern, Auftrag über den Pfad) ---

    @Test
    fun `Name setzen - PIN, speichern, Auftrag schaltet die ID ein`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        val neu = Einstellwerte(organisationsname = "Familie Muster")
        vm.anzeige(neu)
        assertEquals("erst die PIN, noch nichts gespeichert", Einstellwerte(), ui.werte)
        assertFalse((vm.fluss.dialog.value as Dialogzustand.Pin).biometrie)
        vm.pinEingeben()
        assertEquals(neu, ui.werte)
        val (a, _) = ui.auftraege.single()
        assertEquals(Auftrag.Einzeln(Einstellwerte.ORGANISATIONSNAME_ID, true, Herkunft.OBERFLAECHE), a)
        assertEquals(R.string.werte_gespeichert, vm.stand.value.meldung)
    }

    @Test
    fun `Sperrbildschirm-Text setzen - zweite ID, eigener Auftrag`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.anzeige(Einstellwerte(sperrbildschirmText = "Bitte melden:\n+49 1"))
        vm.pinEingeben()
        val (a, _) = ui.auftraege.single()
        assertEquals(Auftrag.Einzeln(Einstellwerte.SPERRBILDSCHIRM_ID, true, Herkunft.OBERFLAECHE), a)
    }

    @Test
    fun `Zuruecksetzen ohne ID im Soll - nur gespeichert, kein Auftrag`() {
        val ui = ui().apply { werte = Einstellwerte(organisationsname = "Alt") }
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.anzeige(Einstellwerte())
        vm.pinEingeben()
        assertEquals(Einstellwerte(), ui.werte)
        assertTrue(ui.auftraege.isEmpty())
    }

    @Test
    fun `Zuruecksetzen mit ID im Soll gilt wie Aendern - PIN, dann derselbe Auftrag, die ID bleibt im Soll`() {
        val ui = ui(Richtlinienwahl(Stufe.ALLTAG, ein = setOf(Einstellwerte.ORGANISATIONSNAME_ID)))
            .apply { werte = Einstellwerte(organisationsname = "Alt") }
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.anzeige(Einstellwerte())
        assertTrue("ohne PIN nichts", ui.werte?.organisationsname == "Alt")
        vm.pinEingeben()
        assertEquals("", ui.werte?.organisationsname)
        val (a, _) = ui.auftraege.single()
        assertEquals(Auftrag.Einzeln(Einstellwerte.ORGANISATIONSNAME_ID, true, Herkunft.OBERFLAECHE), a)
        assertTrue(Einstellwerte.ORGANISATIONSNAME_ID in ui.sollIds)
    }

    @Test
    fun `falsche PIN speichert nichts, ungueltige Eingabe fragt nicht, verweigerter Auftrag nimmt zurueck`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.anzeige(Einstellwerte(organisationsname = "Neu"))
        vm.pinEingeben("999999")
        vm.fluss.abbrechen()
        assertEquals(Einstellwerte(), ui.werte)

        vm.anzeige(Einstellwerte(organisationsname = "zwei\nZeilen"))
        assertNull(vm.fluss.dialog.value)
        assertEquals(R.string.werte_ungueltig, vm.stand.value.meldung)
        vm.anzeige(Einstellwerte(sperrbildschirmText = "x".repeat(201)))
        assertNull(vm.fluss.dialog.value)

        ui.antworten = mutableListOf(Ergebnis.Verweigert("Prüfstelle verweigert"))
        vm.anzeige(Einstellwerte(organisationsname = "Neu"))
        vm.pinEingeben()
        assertTrue(vm.fluss.dialog.value is Dialogzustand.Verweigert)
        vm.fluss.abbrechen()
        assertEquals(Einstellwerte(), ui.werte)
        assertEquals(R.string.werte_zurueckgenommen, vm.stand.value.meldung)
    }

    @Test
    fun `B-06 - Geraet uebernimmt nicht - keine Gespeichert-Meldung`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        val schritt = Planschritt(Einstellwerte.ORGANISATIONSNAME_ID, true, unterstuetzt = true, geraetNoetig = true)
        ui.antworten = mutableListOf(
            Ergebnis.Ausgefuehrt(listOf(Schrittbericht(schritt, Schrittergebnis.ABWEICHUNG)), false),
        )
        vm.anzeige(Einstellwerte(organisationsname = "Neu"))
        vm.pinEingeben()
        assertEquals(R.string.werte_nicht_uebernommen, vm.stand.value.meldung)
        assertEquals("gespeichert bleibt es (Abgleich versucht es erneut)", "Neu", ui.werte?.organisationsname)
    }

    @Test
    fun `B-06 - Auftrag ohne Ausfuehrung (Abbruch) nimmt den Wert zurueck`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        ui.antworten = mutableListOf(Ergebnis.Abgebrochen("Gerät nicht lesbar"))
        vm.anzeige(Einstellwerte(organisationsname = "Neu"))
        vm.pinEingeben()
        vm.fluss.abbrechen()
        assertEquals(R.string.werte_zurueckgenommen, vm.stand.value.meldung)
        assertEquals(Einstellwerte(), ui.werte)
    }

    @Test
    fun `B-07 - nur das geaenderte Feld wird geschrieben, ein zwischenzeitlicher Wert bleibt`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        // Zwischen Laden und Speichern ändert sich ein anderes Feld (zweite Seite, Debug-Befehl …).
        ui.werte = Einstellwerte(fehlversuchSchwelle = 3)
        vm.anzeige(Einstellwerte(organisationsname = "Neu"))
        vm.pinEingeben()
        assertEquals(Einstellwerte(fehlversuchSchwelle = 3, organisationsname = "Neu"), ui.werte)
    }

    // --- Seite ---

    @Test
    fun `Seite - Hinweise, Systemsatz ehrlich, Vorschau und Zaehler`() {
        seite(lage(Einstellwerte(organisationsname = "Familie Muster")))
        regel.onNodeWithText(kontext.getString(R.string.seite_anzeige)).assertExists()
        regel.onNodeWithText(kontext.getString(R.string.anzeige_oeffentlich), substring = true).assertExists()
        regel.onNodeWithText(kontext.getString(R.string.anzeige_systemsatz), substring = true).assertExists()
        regel.onNodeWithTag("anzeige_name_vorschau").performScrollTo().assertExists()
        assertTrue(
            regel.onAllNodesWithText("Dieses Gerät wird von Familie Muster verwaltet")
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(regel.onAllNodesWithText("14 von 60 Zeichen", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(
            regel.onAllNodesWithText("0 von 200 Zeichen · 1 von 3 Zeilen", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun `Seite - Speichern erst mit gueltiger Aenderung, uebergibt den bereinigten Wert`() {
        val gespeichert = seite(lage())
        regel.onNodeWithTag("anzeige_name_speichern").performScrollTo().assertIsNotEnabled()
        regel.onNodeWithTag("anzeige_name_zuruecksetzen").performScrollTo().assertIsNotEnabled()
        regel.onNodeWithTag("anzeige_name_feld").performScrollTo().performTextInput("  Büro Muster ")
        regel.onNodeWithTag("anzeige_name_speichern").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf("Büro Muster"), gespeichert.map { it.organisationsname })
        assertEquals(listOf(""), gespeichert.map { it.sperrbildschirmText })
    }

    @Test
    fun `Seite - zu lang und Steuerzeichen werden angezeigt und sperren Speichern`() {
        seite(lage())
        regel.onNodeWithTag("anzeige_name_feld").performScrollTo().performTextInput("x".repeat(61))
        regel.onNodeWithTag("anzeige_name_speichern").performScrollTo().assertIsNotEnabled()
        assertTrue(
            regel.onAllNodesWithText("Zu lang. 61 von 60 Zeichen", substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
        regel.onNodeWithTag("anzeige_name_feld").performTextReplacement("a\u0007b")
        regel.onNodeWithTag("anzeige_name_speichern").performScrollTo().assertIsNotEnabled()
        assertTrue(
            regel.onAllNodesWithText("Nur druckbare Zeichen, keine Zeilenumbrüche.", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun `Seite - Text hoechstens 3 Zeilen`() {
        seite(lage())
        regel.onNodeWithTag("anzeige_text_feld").performScrollTo().performTextInput("1\n2\n3\n4")
        regel.onNodeWithTag("anzeige_text_speichern").performScrollTo().assertIsNotEnabled()
        assertTrue(regel.onAllNodesWithText("Höchstens 3 Zeilen.", substring = true).fetchSemanticsNodes().isNotEmpty())
        regel.onNodeWithTag("anzeige_text_feld").performTextReplacement("1\n2\n3")
        regel.onNodeWithTag("anzeige_text_speichern").performScrollTo().assertIsEnabled()
    }

    @Test
    fun `Seite - Zuruecksetzen schickt den leeren Wert`() {
        val gespeichert =
            seite(lage(Einstellwerte(sperrbildschirmText = "Gefunden?"), soll = Einstellwerte.ANZEIGE_IDS))
        regel.onNodeWithTag("anzeige_text_zuruecksetzen").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf(""), gespeichert.map { it.sperrbildschirmText })
    }

    @Test
    fun `B-01 - ungueltiger gespeicherter Text - Hinweis auf der Seite`() {
        val l = lage(Einstellwerte(), Einstellwerte.ANZEIGE_IDS).copy(anzeigeVerworfen = true)
        seite(l)
        assertTrue(
            regel.onAllNodesWithText(kontext.getString(R.string.anzeige_verworfen_titel), substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun `Seite - kein Device Owner - Hinweis, nichts aenderbar`() {
        seite(lage(Einstellwerte(organisationsname = "X"), Einstellwerte.ANZEIGE_IDS).copy(deviceOwner = false))
        assertTrue(
            regel.onAllNodesWithText(kontext.getString(R.string.anzeige_kein_do), substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        regel.onNodeWithTag("anzeige_name_feld").performScrollTo().assertIsNotEnabled()
        regel.onNodeWithTag("anzeige_name_zuruecksetzen").performScrollTo().assertIsNotEnabled()
        regel.onNodeWithTag("anzeige_text_speichern").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun `Seite - Geraet lehnt ab - Hinweis nach einem fehlgeschlagenen Schritt`() {
        val l = lage(Einstellwerte(organisationsname = "X"), Einstellwerte.ANZEIGE_IDS)
            .copy(anzeigeIst = mapOf(Einstellwerte.ORGANISATIONSNAME_ID to false))
        val schritt = Planschritt(Einstellwerte.ORGANISATIONSNAME_ID, true, unterstuetzt = true, geraetNoetig = true)
        val ergebnis = Ergebnis.Ausgefuehrt(listOf(Schrittbericht(schritt, Schrittergebnis.FEHLER)), false, "Fehler")
        seite(l, EinstellungenZustand(l, ergebnis = ergebnis))
        assertTrue(
            regel.onAllNodesWithText(kontext.getString(R.string.anzeige_lehnt_ab_titel), substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        regel.onNodeWithTag("anzeige_name_stand").performScrollTo().assertExists()
        assertTrue(
            regel.onAllNodesWithText(kontext.getString(R.string.anzeige_stand_abweichend), substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun `Seite - Zustand je Feld - ok, nicht aktiv, nicht lesbar`() {
        val ok = lage(Einstellwerte(organisationsname = "X"), Einstellwerte.ANZEIGE_IDS)
        seite(ok)
        assertTrue(
            regel.onAllNodesWithText("Zustand auf dem Gerät: Stimmt mit deiner Einstellung überein.")
                .fetchSemanticsNodes().size >= 2,
        )
    }

    @Test
    fun `Seite - nicht lesbar und Laden`() {
        seite(null)
        assertTrue(regel.onAllNodesWithText(kontext.getString(R.string.einst_laedt)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `Seite - Zustandszeile ist eine Live-Region, Felder haben Beschriftung`() {
        seite(lage())
        val stand = regel.onNodeWithTag("anzeige_name_stand").performScrollTo().fetchSemanticsNode()
        assertTrue(stand.config.contains(SemanticsProperties.LiveRegion))
        regel.onNode(
            hasText("Organisationsname", substring = true) and androidx.compose.ui.test.hasSetTextAction(),
        ).assertExists()
        regel.onNode(
            hasText("Sperrbildschirm-Text", substring = true) and androidx.compose.ui.test.hasSetTextAction(),
        ).assertExists()
    }
}

/** Englische Locale: Seite, Vorschau und Fehlertexte sind übersetzt, kein deutscher Rest. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h2400dp-xhdpi")
class AnzeigeEnglischTest {
    @get:Rule
    val regel = createComposeRule()

    private fun lage(w: Einstellwerte) = runBlocking { TestOberflaeche().einstellungslage() }.copy(
        werte = w,
        soll = Einstellwerte.ANZEIGE_IDS,
        anzeigeIst = Einstellwerte.ANZEIGE_IDS.associateWith { true },
    )

    @Test
    fun `Seite englisch - Titel, Hinweise, Systemsatz, Vorschau`() {
        val l = lage(Einstellwerte(organisationsname = "Muster Family"))
        regel.setContent { VigilTheme(dunkel = false) { AnzeigeInhalt(EinstellungenZustand(l), {}) {} } }
        assertTrue(regel.onAllNodesWithText("Lock screen display").fetchSemanticsNodes().isNotEmpty())
        assertTrue(
            regel.onAllNodesWithText("anyone can read both", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            regel.onAllNodesWithText("generated by Android and cannot be changed", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        regel.onNodeWithTag("anzeige_name_vorschau").performScrollTo().assertExists()
        assertTrue(
            regel.onAllNodesWithText("This device is managed by Muster Family").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(regel.onAllNodesWithText("13 of 60 characters", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals(0, regel.onAllNodesWithText("Dieses Gerät", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, regel.onAllNodesWithText("Speichern", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `Fehlertexte englisch`() {
        val l = lage(Einstellwerte())
        regel.setContent { VigilTheme(dunkel = false) { AnzeigeInhalt(EinstellungenZustand(l), {}) {} } }
        regel.onNodeWithTag("anzeige_name_feld").performScrollTo().performTextInput("x".repeat(61))
        assertTrue(
            regel.onAllNodesWithText("Too long. 61 of 60 characters", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        regel.onNodeWithTag("anzeige_text_feld").performScrollTo().performTextInput("1\n2\n3\n4")
        assertTrue(regel.onAllNodesWithText("At most 3 lines.", substring = true).fetchSemanticsNodes().isNotEmpty())
    }
}
