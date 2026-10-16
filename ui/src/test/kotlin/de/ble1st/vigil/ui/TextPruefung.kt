package de.ble1st.vigil.ui

import android.os.Looper
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/**
 * Vor einem Roborazzi-Capture aufrufen. Belegt (16.10.2026, Robolectric 4.17, Roborazzi 1.76): Im Klassenlauf blieb
 * das **erste** Bild einer Seite etwa jedes zehnte Mal einfarbig (nur der Fensterhintergrund), obwohl Semantik und
 * View-Layout vollständig waren – die Compose-Ansicht hatte ihren Inhalt noch nicht in den Zeichenpuffer gebracht;
 * jedes Bild nach einer Recomposition war in über 100 Läufen nie leer, einzeln gestartete Tests ebenfalls nie.
 * Weder Frame-Ticks allein noch `pixelCopyRenderMode=hardware` halfen; ein `invalidate()` der Compose-View mit
 * einem weiteren Frame (Haupt-Looper mit Zeitfortschritt, damit der Choreographer-Callback läuft) stellt den
 * Draw zuverlässig her (zwei Klassenläufe ohne leeres Bild).
 */
fun ComposeContentTestRule.zeichneFrame() {
    waitForIdle()
    frame()
    val ansicht = (onRoot().fetchSemanticsNode().root as ViewRootForTest).view
    runOnIdle { ansicht.invalidate() }
    frame()
}

/** Ein Frame der Compose-Uhr und eine Frame-Dauer auf dem pausierten Haupt-Looper. */
private fun ComposeContentTestRule.frame() {
    mainClock.autoAdvance = false
    mainClock.advanceTimeByFrame()
    mainClock.autoAdvance = true
    waitForIdle()
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME_MS))
    waitForIdle()
}

/** Dauer eines Frames bei 60 Hz, aufgerundet. */
private const val FRAME_MS: Long = 17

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
