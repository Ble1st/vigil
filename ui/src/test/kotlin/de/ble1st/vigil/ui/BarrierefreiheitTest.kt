package de.ble1st.vigil.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.ui.navigation.Seite
import de.ble1st.vigil.ui.navigation.VigilNavigation
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Barrierefreiheits-Abnahme M7 Dl. 2 (Plan §6.1 „Semantik“): **jede Route** des NavHost (echte Seiten mit
 * [TestOberflaeche], hell und dunkel) wird geöffnet und ihr Semantikbaum geprüft:
 * 1. keine klickbare/umschaltbare Fläche ohne Beschreibung (Text, `contentDescription` oder Eingabetext –
 *    TalkBack hätte sonst nur „Schaltfläche“),
 * 2. jedes Touch-Ziel mindestens 48 × 48 dp (Layoutgröße, wie TalkBack und der Accessibility Scanner sie sehen),
 * 3. die Seite hat eine Überschrift (Titel als `heading`) und der Titel ist der erste Überschrift-Knoten
 *    (Fokus-Reihenfolge: Kopf vor Inhalt),
 * 4. keine zwei klickbaren Knoten mit derselben Beschreibung an derselben Stelle (doppelte Fokusstelle).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class BarrierefreiheitTest {
    @get:Rule
    val regel = createComposeRule()

    private val kontext = ApplicationProvider.getApplicationContext<android.content.Context>()

    private val klickbar = SemanticsMatcher("klickbar oder umschaltbar") {
        SemanticsActions.OnClick in it.config || SemanticsProperties.ToggleableState in it.config
    }

    private fun beschreibung(n: SemanticsNode): String {
        val c = n.config
        return listOfNotNull(
            c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" "),
            c.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text },
            c.getOrNull(SemanticsProperties.EditableText)?.text,
            c.getOrNull(SemanticsProperties.StateDescription),
        ).joinToString(" ").trim()
    }

    /** Mängel der gerade sichtbaren Seite [name]. */
    private fun maengel(name: String, titel: String? = null): List<String> {
        val min = with(regel.density) { MIN_ZIEL.toPx() } - TOLERANZ_PX
        val knoten = regel.onAllNodes(klickbar).fetchSemanticsNodes()
        val liste = mutableListOf<String>()
        knoten.forEach { n ->
            val b = beschreibung(n)
            if (b.isEmpty()) liste += "$name: klickbare Fläche ohne Beschreibung bei ${n.boundsInRoot}"
            // Wirksame Zielgröße = äußere Layoutgröße des Knotens (enthält `minimumInteractiveComponentSize` der
            // M3-Knöpfe/Chips, die den sichtbaren 40-/32-dp-Körper auf 48 dp Bedienfläche erweitert).
            val breite = maxOf(n.size.width, n.layoutInfo.width)
            val hoehe = maxOf(n.size.height, n.layoutInfo.height)
            if (breite < min || hoehe < min) {
                val w = with(regel.density) { breite.toDp().value.toInt() }
                val h = with(regel.density) { hoehe.toDp().value.toInt() }
                liste += "$name: Touch-Ziel $w × $h dp < 48 dp: „${b.take(TEXT_KURZ)}“"
            }
        }
        knoten.groupBy { beschreibung(it) to it.boundsInRoot.center }.filter { it.value.size > 1 }.forEach { (k, v) ->
            liste += "$name: ${v.size} Fokusstellen für „${k.first.take(TEXT_KURZ)}“ an derselben Stelle"
        }
        val ueberschriften = regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .fetchSemanticsNodes()
        if (ueberschriften.isEmpty()) liste += "$name: keine Überschrift"
        if (titel != null && ueberschriften.firstOrNull()?.let { titel !in beschreibung(it) } == true) {
            liste += "$name: erste Überschrift ist nicht der Seitentitel „$titel“"
        }
        return liste
    }

    private fun alleRouten(dunkel: Boolean) {
        lateinit var nav: NavHostController
        regel.setContent {
            nav = rememberNavController()
            VigilTheme(dunkel = dunkel) { VigilNavigation(TestOberflaeche(), nav = nav) }
        }
        regel.waitForIdle()
        val alle = mutableListOf<String>()
        alle += maengel(Seite.START.name, kontext.getString(Seite.START.titel))
        Seite.entries.filter { it != Seite.START }.forEach { s ->
            regel.runOnIdle { nav.navigate(s.route) }
            regel.waitForIdle()
            val titel = kontext.getString(s.titel)
            val gefunden = regel.onAllNodesWithText(titel).fetchSemanticsNodes()
            assertTrue("Route ohne Titel: ${s.name}", gefunden.isNotEmpty())
            // Die Route Vorschau öffnet die Stufen-Seite „Schutz“ (Vorschau steht dort als Abschnitt).
            val kopf = if (s == Seite.VORSCHAU) kontext.getString(Seite.SCHUTZ.titel) else titel
            alle += maengel(s.name, kopf)
            regel.runOnIdle { nav.popBackStack() }
            regel.waitForIdle()
        }
        val modus = if (dunkel) "dunkel" else "hell"
        assertTrue("Barrierefreiheit ($modus):\n" + alle.joinToString("\n"), alle.isEmpty())
    }

    /** Gegenprobe: die Prüfung erkennt eine kleine, unbeschriftete Fläche und eine Seite ohne Überschrift. */
    @Test
    fun erkenntMaengel() {
        regel.setContent {
            VigilTheme(dunkel = false) { Box(Modifier.size(24.dp).clickable {}) }
        }
        val m = maengel("Probe")
        assertTrue(m.joinToString("\n"), m.any { "ohne Beschreibung" in it })
        assertTrue(m.joinToString("\n"), m.any { "Touch-Ziel 24 × 24 dp" in it })
        assertTrue(m.joinToString("\n"), m.any { "keine Überschrift" in it })
    }

    @Test fun jedeRouteHell() = alleRouten(dunkel = false)

    @Test fun jedeRouteDunkel() = alleRouten(dunkel = true)

    private companion object {
        val MIN_ZIEL = 48.dp
        const val TOLERANZ_PX = 1f
        const val TEXT_KURZ = 40
    }
}
