package de.ble1st.vigil.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.pow

/** WCAG-2.x-Kontrast, rein (ohne Android), für Kontrast-Test und spätere Prüfungen. */
object Kontrast {
    /** Relative Leuchtdichte nach sRGB/WCAG. */
    fun leuchtdichte(farbe: Color): Double {
        val argb = farbe.toArgb()
        fun kanal(wert: Int): Double {
            val c = wert / KANAL_MAX
            return if (c <= SRGB_KNICK) c / SRGB_LINEAR else ((c + SRGB_VERSATZ) / (1 + SRGB_VERSATZ)).pow(SRGB_GAMMA)
        }
        return GEWICHT_ROT * kanal((argb shr ROT) and BYTE) +
            GEWICHT_GRUEN * kanal((argb shr GRUEN) and BYTE) +
            GEWICHT_BLAU * kanal(argb and BYTE)
    }

    /** Kontrastverhältnis 1…21. */
    fun verhaeltnis(a: Color, b: Color): Double {
        val la = leuchtdichte(a)
        val lb = leuchtdichte(b)
        return (maxOf(la, lb) + AUFSCHLAG) / (minOf(la, lb) + AUFSCHLAG)
    }

    /** Farbton (HSL) in Grad 0…360, für „Wald ≠ OK“. */
    fun farbton(farbe: Color): Double {
        val r = farbe.red.toDouble()
        val g = farbe.green.toDouble()
        val b = farbe.blue.toDouble()
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val d = max - min
        if (d == 0.0) return 0.0
        val h = when (max) {
            r -> ((g - b) / d).mod(SEKTOREN)
            g -> (b - r) / d + SEKTOR_GRUEN
            else -> (r - g) / d + SEKTOR_BLAU
        }
        return h * GRAD_JE_SEKTOR
    }

    /** Mindestwerte (Plan §3.3 „Prüfung“, WCAG). */
    const val TEXT_MIN = 4.5
    const val TEXT_STRENG = 7.0
    const val NICHT_TEXT_MIN = 3.0

    // WCAG 2.x / sRGB-Konstanten.
    private const val KANAL_MAX = 255.0
    private const val SRGB_KNICK = 0.04045
    private const val SRGB_LINEAR = 12.92
    private const val SRGB_VERSATZ = 0.055
    private const val SRGB_GAMMA = 2.4
    private const val GEWICHT_ROT = 0.2126
    private const val GEWICHT_GRUEN = 0.7152
    private const val GEWICHT_BLAU = 0.0722
    private const val AUFSCHLAG = 0.05
    private const val ROT = 16
    private const val GRUEN = 8
    private const val BYTE = 0xFF
    private const val SEKTOREN = 6.0
    private const val SEKTOR_GRUEN = 2
    private const val SEKTOR_BLAU = 4
    private const val GRAD_JE_SEKTOR = 60
}
