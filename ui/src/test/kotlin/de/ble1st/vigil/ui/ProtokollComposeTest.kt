package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.protokoll.ProtokollSeite
import de.ble1st.vigil.ui.protokoll.ProtokollViewModel
import de.ble1st.vigil.ui.schutz.SchutzSeite
import de.ble1st.vigil.ui.schutz.SchutzViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Compose auf Robolectric: Protokoll-Filter wirkt auf die Liste; Code-Eingabe verbraucht genau einen Code. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xhdpi")
class ProtokollComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun anzahl(praefix: String) = regel.onAllNodes(
        SemanticsMatcher("Tag $praefix…") { n ->
            n.config.getOrElseNullable(SemanticsProperties.TestTag) { null }?.startsWith(praefix) == true
        },
    ).fetchSemanticsNodes().size

    @Test
    fun `Protokoll - Kettenstatus oben, Filter Sicherheit zeigt nur Sicherheitszeilen`() {
        val ui = TestOberflaeche().apply { zeilen = Beispielprotokoll.zeilen }
        val vm = ProtokollViewModel(ui)
        regel.setContent { VigilTheme(dunkel = false) { ProtokollSeite(vm, {}) } }
        regel.waitForIdle()
        regel.onNodeWithText(regel.activity.getString(R.string.prot_intakt)).assertExists()
        assertEquals(ProtokollViewModel.SEITE, anzahl("zeile_"))
        regel.onNodeWithTag("zeile_120").assertExists()

        regel.onNodeWithTag("typ_SICHERHEIT").performClick()
        regel.waitForIdle()
        assertEquals(30, anzahl("zeile_"))
        assertTrue(vm.stand.value.seite.all { it.typ == "SICHERHEIT" })
        regel.onNodeWithTag("zeile_120").performScrollTo().performClick()
        regel.waitForIdle()
        regel.onNodeWithText(regel.activity.getString(R.string.prot_detail, 120)).assertExists()
    }

    @Test
    fun `Protokoll loeschen - erst Bestaetigung, dann frische PIN, Loeschen endgueltig (E-108 M1)`() {
        val pin = "482915"
        val ui = TestOberflaeche().apply {
            zeilen = Beispielprotokoll.zeilen
            nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
        }
        val vm = ProtokollViewModel(ui)
        regel.setContent { VigilTheme(dunkel = false) { ProtokollSeite(vm, {}) } }
        regel.waitForIdle()
        regel.onNodeWithTag("prot_loeschen").performScrollTo().performClick()
        regel.waitForIdle()
        regel.onNodeWithText(regel.activity.getString(R.string.prot_loeschen_titel)).assertExists()
        // M1: ohne PIN im folgenden Nachweis-Dialog passiert nichts.
        regel.onNodeWithText(regel.activity.getString(R.string.prot_loeschen_ja)).performClick()
        regel.waitForIdle()
        regel.onNodeWithText(regel.activity.getString(R.string.nachweis_titel)).assertExists()
        assertTrue(!ui.protokollGeloescht)
        pin.forEach { z -> regel.onNodeWithText(z.toString()).performClick() }
        regel.onNodeWithText(regel.activity.getString(R.string.nachweis_pruefen)).performClick()
        regel.waitForIdle()
        assertTrue(ui.protokollGeloescht)
        assertEquals(0, anzahl("zeile_"))
    }

    @Test
    fun `Protokoll loeschen - falsche PIN loescht nicht, richtige danach schon (E-108 M1)`() {
        val pin = "482915"
        val ui = TestOberflaeche().apply {
            zeilen = Beispielprotokoll.zeilen
            nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
        }
        val vm = ProtokollViewModel(ui)
        regel.setContent { VigilTheme(dunkel = false) { ProtokollSeite(vm, {}) } }
        regel.waitForIdle()
        regel.onNodeWithTag("prot_loeschen").performScrollTo().performClick()
        regel.waitForIdle()
        regel.onNodeWithText(regel.activity.getString(R.string.prot_loeschen_ja)).performClick()
        regel.waitForIdle()
        "000000".forEach { z -> regel.onNodeWithText(z.toString()).performClick() }
        regel.onNodeWithText(regel.activity.getString(R.string.nachweis_pruefen)).performClick()
        regel.waitForIdle()
        assertTrue(!ui.protokollGeloescht)
        assertEquals(ProtokollViewModel.SEITE, anzahl("zeile_"))
        pin.forEach { z -> regel.onNodeWithText(z.toString()).performClick() }
        regel.onNodeWithText(regel.activity.getString(R.string.nachweis_pruefen)).performClick()
        regel.waitForIdle()
        assertTrue(ui.protokollGeloescht)
        assertEquals(0, anzahl("zeile_"))
    }

    @Test
    fun `Code-Eingabe im Nachweis-Dialog verbraucht einen Code, Hinweis nennt die uebrigen`() {
        val pin = "482915"
        val ui = TestOberflaeche().apply {
            wahl = Richtlinienwahl(Stufe.ALLTAG, ein = setOf(KatalogId("forensik_schutz")))
            nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
        }
        val codes = checkNotNull(ui.nachweis.codesErzeugen(ersetzen = false))
        ui.antworten = mutableListOf(Ergebnis.BrauchtFrischePin(setOf(KatalogId("forensik_schutz"))))
        val vm = SchutzViewModel(ui)
        regel.setContent { VigilTheme(dunkel = false) { SchutzSeite(vm, {}, onKatalog = {}) } }
        regel.waitForIdle()
        regel.onNodeWithTag("einzeln_forensik_schutz").performScrollTo().performClick()
        regel.waitForIdle()

        regel.onNodeWithTag("code_umschalter").performClick()
        regel.waitForIdle()
        regel.onNodeWithTag("code_feld").performTextInput(codes[2].lowercase())
        regel.onNodeWithTag("code_pruefen").performClick()
        regel.waitForIdle()

        assertEquals(2, ui.auftraege.size)
        assertNotNull(ui.auftraege.last().second.nachweis)
        assertEquals(4, ui.ablage.stand.codes?.uebrig)
        regel.onNodeWithText(regel.activity.getString(R.string.code_hinweis_rest, 4)).assertExists()
        // Derselbe Code ein zweites Mal: passt nicht mehr.
        assertTrue(ui.nachweis.codePruefen(codes[2].toCharArray()) !is Pinantwort.Bestanden)
        assertTrue(regel.onAllNodes(hasTestTag("code_feld")).fetchSemanticsNodes().isEmpty())
    }
}
