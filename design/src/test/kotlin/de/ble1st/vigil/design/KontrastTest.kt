package de.ble1st.vigil.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min

/**
 * Kontrast-Test (Plan §3.3 „Prüfung“, nachgebaut aus Warden `ContrastTest`): Text ≥ 4,5:1 (WCAG AA)
 * überall, Status und Fließtext ≥ 7:1, Nicht-Text ≥ 3:1, Wald ≠ OK. Rein JVM, beide Modi.
 */
class KontrastTest {
    private val modi = listOf("hell" to WaldFarben.HELL, "dunkel" to WaldFarben.DUNKEL)

    private fun pruefe(name: String, vorder: Color, hinter: Color, mindestens: Double) {
        val k = Kontrast.verhaeltnis(vorder, hinter)
        assertTrue("$name: Kontrast %.2f:1 < %.1f:1".format(k, mindestens), k >= mindestens)
    }

    @Test
    fun schriftAufFlaechen() = modi.forEach { (m, f) ->
        val flaechen = listOf(
            "seite" to f.seite, "karte" to f.karte, "lowest" to f.containerLowest, "low" to f.containerLow,
            "container" to f.container, "high" to f.containerHigh, "highest" to f.containerHighest,
        )
        flaechen.forEach { (n, flaeche) ->
            pruefe("$m aufFlaeche/$n", f.aufFlaeche, flaeche, Kontrast.TEXT_STRENG)
            pruefe("$m aufFlaecheGedaempft/$n", f.aufFlaecheGedaempft, flaeche, Kontrast.TEXT_MIN)
        }
        // Fließtext auf Seite und Karte ≥ 7:1 (Plan §3.2).
        pruefe("$m Fließtext/seite", f.aufFlaecheGedaempft, f.seite, Kontrast.TEXT_STRENG)
        pruefe("$m Fließtext/karte", f.aufFlaecheGedaempft, f.karte, Kontrast.TEXT_STRENG)
    }

    @Test
    fun akzentUndTasten() = modi.forEach { (m, f) ->
        pruefe("$m Akzent/seite", f.akzent, f.seite, Kontrast.TEXT_STRENG)
        pruefe("$m aufAkzent/akzent", f.aufAkzent, f.akzent, Kontrast.TEXT_STRENG)
        pruefe("$m aufTaste/taste", f.aufTaste, f.taste, Kontrast.TEXT_STRENG)
        pruefe("$m aufInvers/invers", f.aufInvers, f.invers, Kontrast.TEXT_STRENG)
    }

    @Test
    fun statusStufen() = modi.forEach { (m, f) ->
        StatusStufe.entries.forEach { s ->
            val st = f.status(s)
            pruefe("$m $s Akzent/seite", st.akzent, f.seite, Kontrast.TEXT_STRENG)
            pruefe("$m $s Aufschrift/container", st.aufContainer, st.container, Kontrast.TEXT_STRENG)
            pruefe("$m $s Weiß/badge", f.aufBadge, st.badge, Kontrast.TEXT_STRENG)
        }
    }

    @Test
    fun nichtTextUmriss() = modi.forEach { (m, f) ->
        pruefe("$m umriss/seite", f.umriss, f.seite, Kontrast.NICHT_TEXT_MIN)
        pruefe("$m umriss/karte", f.umriss, f.karte, Kontrast.NICHT_TEXT_MIN)
    }

    @Test
    fun waldAkzentUndStatusOkSindUnterscheidbar() = modi.forEach { (m, f) ->
        val d = abs(Kontrast.farbton(f.akzent) - Kontrast.farbton(f.ok.akzent))
        val abstand = min(d, 360 - d)
        assertTrue("$m: Wald und OK nur %.0f° auseinander".format(abstand), abstand >= MIN_FARBTON_ABSTAND)
    }

    private companion object {
        const val MIN_FARBTON_ABSTAND = 30.0
    }
}
