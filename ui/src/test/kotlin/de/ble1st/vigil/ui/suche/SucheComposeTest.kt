package de.ble1st.vigil.ui.suche

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Ebene
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.schutz.KatalogInhalt
import de.ble1st.vigil.ui.schutz.SchutzZustand
import de.ble1st.vigil.ui.schutz.Schutzlage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Suche im Katalog (Robolectric, deutsch): Feld, Treffer, Experte, Filter, Live-Region, Mindestgrößen. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h2400dp-xhdpi")
class SucheComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun vorhanden(tag: String) = regel.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    private fun text(id: Int, vararg a: Any) = regel.activity.getString(id, *a)

    /** Soll = nur [soll]; Ist = alles aus ⇒ nur [soll] weicht ab. [nichtUnterstuetzt] fehlen im Gerät. */
    private fun zustand(soll: Set<KatalogId> = emptySet(), nichtUnterstuetzt: Set<KatalogId> = emptySet()) =
        SchutzZustand(
            lage = Schutzlage(
                wahl = Richtlinienwahl(Stufe.ALLTAG),
                soll = soll,
                offen = emptySet(),
                ist = Katalog.ids.associateWith { false },
                unterstuetzt = Katalog.ids - nichtUnterstuetzt,
                frpKonten = 0,
            ),
            gelesen = true,
        )

    private fun zeige(z: SchutzZustand, geklickt: MutableList<KatalogId> = mutableListOf()) {
        regel.setContent { VigilTheme(dunkel = false) { KatalogInhalt(z, {}) { geklickt += it } } }
        regel.waitForIdle()
    }

    private fun tippe(s: String) {
        regel.onNodeWithTag("suche_feld").performTextInput(s)
        regel.waitForIdle()
    }

    private fun sichtbareRichtlinien() =
        Katalog.ids.filter { vorhanden("rl_${it.wert}") }.map { it.wert }

    @Test
    fun `ohne Anfrage bleibt die Gruppenansicht und Experte eingeklappt`() {
        zeige(zustand())
        assertTrue(vorhanden("suche_feld"))
        assertTrue(vorhanden("experte_kopf"))
        assertFalse(vorhanden("suche_anzahl"))
        Katalog.auf(Ebene.EXPERTE).forEach { assertFalse(vorhanden("rl_${it.wert}")) }
    }

    @Test
    fun `Anfrage zeigt nur Treffer und Klick meldet die ID`() {
        val geklickt = mutableListOf<KatalogId>()
        zeige(zustand(), geklickt)
        tippe("adb")
        assertTrue(vorhanden("rl_debugging"))
        assertFalse(vorhanden("rl_cellular_2g"))
        assertFalse(vorhanden("experte_kopf"))
        regel.onNodeWithTag("rl_debugging").performScrollTo().performClick()
        assertEquals(listOf(KatalogId("debugging")), geklickt)
    }

    @Test
    fun `Experte ist bei aktiver Suche sichtbar mit Warnband`() {
        val experte = Katalog.auf(Ebene.EXPERTE).first()
        zeige(zustand())
        tippe(experte.wert)
        assertTrue(vorhanden("rl_${experte.wert}"))
        regel.onNodeWithText(text(R.string.katalog_experte_text)).assertExists()
    }

    @Test
    fun `Filter Weicht ab zeigt genau die abweichenden IDs und Zuruecksetzen stellt her`() {
        val abweichend = KatalogId("debugging")
        zeige(zustand(soll = setOf(abweichend)))
        regel.onNodeWithTag("suche_weicht_ab").performScrollTo().performClick()
        regel.waitForIdle()
        assertEquals(listOf("debugging"), sichtbareRichtlinien())
        tippe("kamera")
        assertTrue(vorhanden("suche_leer"))
        regel.onNodeWithTag("suche_zuruecksetzen").performScrollTo().performClick()
        regel.waitForIdle()
        assertTrue(vorhanden("rl_camera_dpm"))
    }

    @Test
    fun `Filter Gruppe und Soll`() {
        zeige(zustand(soll = setOf(KatalogId("debugging"))))
        regel.onNodeWithTag("suche_soll_an").performScrollTo().performClick()
        regel.waitForIdle()
        assertEquals(listOf("debugging"), sichtbareRichtlinien())
        regel.onNodeWithTag("suche_soll_an").performScrollTo().performClick()
        regel.onNodeWithTag("suche_gruppe_FESTUNG").performScrollTo().performClick()
        regel.waitForIdle()
        val festung = Katalog.alle.filter { it.zuordnung.name == "FESTUNG" }.map { it.id.wert }
        assertEquals(festung.toSet(), sichtbareRichtlinien().toSet())
    }

    @Test
    fun `nicht unterstuetzte IDs bleiben sichtbar mit Hinweis und lassen sich isolieren`() {
        val fehlt = KatalogId("thread_network")
        zeige(zustand(nichtUnterstuetzt = setOf(fehlt)))
        tippe("thread")
        assertTrue(vorhanden("rl_thread_network"))
        regel.onNodeWithText(text(R.string.suche_nicht_unterstuetzt_hinweis)).assertExists()
        regel.onNodeWithTag("suche_leeren").performScrollTo().performClick()
        regel.onNodeWithTag("suche_nicht_unterstuetzt").performScrollTo().performClick()
        regel.waitForIdle()
        assertEquals(listOf("thread_network"), sichtbareRichtlinien())
    }

    @Test
    fun `Trefferzahl ist hoefliche Live-Region mit Zaehlung`() {
        zeige(zustand())
        tippe("adb")
        regel.onNodeWithTag("suche_anzahl")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        val n = sichtbareRichtlinien().size
        assertTrue(n >= 1)
        val gesamt = Katalog.alle.size
        regel.onNodeWithText(regel.activity.resources.getQuantityString(R.plurals.suche_anzahl, gesamt, n, gesamt))
            .assertExists()
    }

    @Test
    fun `Bedienelemente sind mindestens 48 dp hoch`() {
        zeige(zustand())
        listOf("suche_feld", "suche_gruppe_ALLTAG", "suche_soll_an", "suche_weicht_ab", "suche_aussperr").forEach {
            regel.onNodeWithTag(it).performScrollTo().assertHeightIsAtLeast(48.dp)
        }
        tippe("xyzxyz")
        regel.onNodeWithTag("suche_leeren").assertHeightIsAtLeast(48.dp)
    }
}
