package de.ble1st.vigil.design

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M7 Dl. 2 (Barrierefreiheits-Abnahme): Kontrast über **alle** Tokens – jedes Farbfeld von [WaldFarben] (beide Modi,
 * alle Statusstufen) und jedes Vorder-/Hintergrund-Paar des M3-Farbschemas, das Vigil-Komponenten benutzen. Ergänzt
 * [KontrastTest] (Kernpaare) um die Vollständigkeit: ein neues Token ohne Paar macht den Test rot.
 * Text ≥ 4,5:1 (WCAG AA), Nicht-Text ≥ 3:1. `linie` ist rein dekorativ (Trennlinie, `outlineVariant`) und als
 * Fläche geprüft (Text darauf), nicht als Umriss.
 */
class KontrastTokensTest {
    private val modi = listOf("hell" to WaldFarben.HELL, "dunkel" to WaldFarben.DUNKEL)

    private data class Paar(val name: String, val vorder: Color, val hinter: Color, val mindestens: Double)

    /** Paare je Modus; die Namen tragen die Token-Namen (Abdeckung unten). */
    private fun paare(f: WaldFarben): List<Paar> {
        val text = Kontrast.TEXT_MIN
        val nichtText = Kontrast.NICHT_TEXT_MIN
        val flaechen = listOf(
            "seite" to f.seite, "karte" to f.karte, "containerLowest" to f.containerLowest,
            "containerLow" to f.containerLow, "container" to f.container, "containerHigh" to f.containerHigh,
            "containerHighest" to f.containerHighest, "flaecheGedimmt" to f.flaecheGedimmt,
            "flaecheHell" to f.flaecheHell, "linie" to f.linie,
        )
        val l = mutableListOf<Paar>()
        flaechen.forEach { (n, h) ->
            l += Paar("aufFlaeche/$n", f.aufFlaeche, h, text)
            l += Paar("aufFlaecheGedaempft/$n", f.aufFlaecheGedaempft, h, text)
            // Textknöpfe und Abschnittsköpfe in Akzentfarbe auf jeder Fläche.
            l += Paar("akzent/$n", f.akzent, h, text)
            if (n != "linie") l += Paar("umriss/$n", f.umriss, h, nichtText)
        }
        l += Paar("aufAkzent/akzent", f.aufAkzent, f.akzent, text)
        l += Paar("aufTaste/taste", f.aufTaste, f.taste, text)
        l += Paar("akzent/taste", f.akzent, f.taste, nichtText)
        l += Paar("aufInvers/invers", f.aufInvers, f.invers, text)
        l += Paar("inversAkzent/invers", f.inversAkzent, f.invers, text)
        STATUS.forEach { (n, s) ->
            val st = s(f)
            listOf("seite" to f.seite, "karte" to f.karte, "container" to f.container).forEach { (fn, h) ->
                l += Paar("$n.akzent/$fn", st.akzent, h, text)
            }
            l += Paar("$n.aufContainer/$n.container", st.aufContainer, st.container, text)
            l += Paar("aufBadge/$n.badge", f.aufBadge, st.badge, text)
        }
        return l
    }

    @Test
    fun allePaareBeiderModi() {
        val fehler = modi.flatMap { (m, f) ->
            paare(f).mapNotNull { p ->
                val k = Kontrast.verhaeltnis(p.vorder, p.hinter)
                if (k + EPS < p.mindestens) "$m ${p.name}: %.2f:1 < %.1f:1".format(k, p.mindestens) else null
            }
        }
        assertTrue("Kontrast zu gering:\n" + fehler.joinToString("\n"), fehler.isEmpty())
    }

    /** Jedes Farbfeld von WaldFarben (und jedes Feld der Statusfarben) kommt in mindestens einem Paar vor. */
    @Test
    fun jedesTokenIstGeprueft() {
        val namen = paare(WaldFarben.HELL).flatMap { it.name.split('/') }.toSet()
        val felder = WaldFarben::class.java.declaredFields
            .filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) && it.name != "dunkel" }
            .flatMap { feld ->
                if (feld.type == StatusFarben::class.java) {
                    listOf("akzent", "container", "aufContainer", "badge").map { "${feld.name}.$it" }
                } else {
                    listOf(feld.name)
                }
            }
        val ungeprueft = felder.filter { it !in namen }
        assertTrue("Tokens ohne Kontrastpaar: $ungeprueft", ungeprueft.isEmpty())
        assertTrue("aufBadge fehlt", "aufBadge" in namen)
    }

    /** Das M3-Schema: jede on*-Rolle auf ihrer Fläche (Komponenten wie Button, Snackbar, Fehlertext). */
    @Test
    fun m3RollenAufIhrenFlaechen() {
        val fehler = modi.flatMap { (m, f) ->
            val c: ColorScheme = farbschema(f)
            listOf(
                Paar("onPrimary/primary", c.onPrimary, c.primary, Kontrast.TEXT_MIN),
                Paar(
                    "onPrimaryContainer/primaryContainer",
                    c.onPrimaryContainer,
                    c.primaryContainer,
                    Kontrast.TEXT_MIN,
                ),
                Paar("onSecondary/secondary", c.onSecondary, c.secondary, Kontrast.TEXT_MIN),
                Paar(
                    "onSecondaryContainer/secondaryContainer",
                    c.onSecondaryContainer,
                    c.secondaryContainer,
                    Kontrast.TEXT_MIN,
                ),
                Paar("onTertiary/tertiary", c.onTertiary, c.tertiary, Kontrast.TEXT_MIN),
                Paar("onBackground/background", c.onBackground, c.background, Kontrast.TEXT_MIN),
                Paar("onSurface/surface", c.onSurface, c.surface, Kontrast.TEXT_MIN),
                Paar("onSurfaceVariant/surfaceVariant", c.onSurfaceVariant, c.surfaceVariant, Kontrast.TEXT_MIN),
                Paar("onSurfaceVariant/surface", c.onSurfaceVariant, c.surface, Kontrast.TEXT_MIN),
                Paar("inverseOnSurface/inverseSurface", c.inverseOnSurface, c.inverseSurface, Kontrast.TEXT_MIN),
                Paar("inversePrimary/inverseSurface", c.inversePrimary, c.inverseSurface, Kontrast.TEXT_MIN),
                Paar("onError/error", c.onError, c.error, Kontrast.TEXT_MIN),
                Paar("onErrorContainer/errorContainer", c.onErrorContainer, c.errorContainer, Kontrast.TEXT_MIN),
                Paar("error/surface", c.error, c.surface, Kontrast.TEXT_MIN),
                Paar("primary/surface", c.primary, c.surface, Kontrast.TEXT_MIN),
                Paar("outline/surface", c.outline, c.surface, Kontrast.NICHT_TEXT_MIN),
                Paar("onSurface/surfaceContainerHighest", c.onSurface, c.surfaceContainerHighest, Kontrast.TEXT_MIN),
                Paar("onSurface/surfaceBright", c.onSurface, c.surfaceBright, Kontrast.TEXT_MIN),
                Paar("onSurface/surfaceDim", c.onSurface, c.surfaceDim, Kontrast.TEXT_MIN),
            ).mapNotNull { p ->
                val k = Kontrast.verhaeltnis(p.vorder, p.hinter)
                if (k + EPS < p.mindestens) "$m ${p.name}: %.2f:1 < %.1f:1".format(k, p.mindestens) else null
            }
        }
        assertTrue("M3-Rollen mit zu geringem Kontrast:\n" + fehler.joinToString("\n"), fehler.isEmpty())
    }

    private companion object {
        const val EPS = 1e-9
        val STATUS: List<Pair<String, (WaldFarben) -> StatusFarben>> = listOf(
            "ok" to { f -> f.ok }, "hinweis" to { f -> f.hinweis }, "warnung" to { f -> f.warnung },
            "gefahr" to { f -> f.gefahr }, "gesperrt" to { f -> f.gesperrt },
        )
    }
}
