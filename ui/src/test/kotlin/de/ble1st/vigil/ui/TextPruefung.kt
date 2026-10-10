package de.ble1st.vigil.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric

/**
 * Vor einem Roborazzi-Capture aufrufen: Der Pixel-Draw der Compose-Ansicht läuft über den in Robolectric
 * pausierten Haupt-Looper – ohne Flush entsteht ein Race, bei dem das Capture ein einfarbiges (leeres)
 * Bild liefert, obwohl die Semantik vollständig aufgebaut ist. Manueller Frame-Tick + Looper-Flush +
 * Idle stellt den Draw sicher.
 */
fun ComposeContentTestRule.zeichneFrame() {
    waitForIdle()
    mainClock.autoAdvance = false
    mainClock.advanceTimeByFrame()
    mainClock.autoAdvance = true
    waitForIdle()
    Robolectric.flushForegroundThreadScheduler()
    waitForIdle()
}

/**
 * Prüft für jeden Textknoten (Plan §3.1: 200 % Schrift ohne Abschneiden): keine Zeilenbegrenzung
 * überschritten, keine Ellipse, Knoten so hoch wie der gesetzte Text und nicht über den rechten Rand.
 *
 * Bewusst nicht `hasVisualOverflow`: Für einfache String-Texte liefert die Semantik-Aktion ein
 * nachgebautes Ergebnis mit veralteter Größe (in Robolectric belegt), die Breitenprüfung wäre falsch rot.
 */
fun ComposeContentTestRule.pruefeKeinAbgeschnittenerText() {
    val breite = onRoot(useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.right
    val knoten = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes()
    assertTrue("keine Textknoten gefunden", knoten.isNotEmpty())
    knoten.forEach { k ->
        val ergebnisse = mutableListOf<TextLayoutResult>()
        k.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(ergebnisse)
        ergebnisse.forEach { r ->
            val text = r.layoutInput.text.text
            assertFalse("Zeilen begrenzt: „$text“", r.multiParagraph.didExceedMaxLines)
            assertFalse("Ellipse: „$text“", (0 until r.lineCount).any { r.isLineEllipsized(it) })
            assertTrue(
                "Text abgeschnitten (Höhe ${k.size.height} < ${r.multiParagraph.height}): „$text“",
                k.size.height + 1 >= r.multiParagraph.height,
            )
            assertTrue("Text ragt über den Rand: „$text“", k.boundsInRoot.right <= breite + 1f)
        }
    }
}
