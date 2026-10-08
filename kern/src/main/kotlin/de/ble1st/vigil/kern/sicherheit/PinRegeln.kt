package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import java.security.MessageDigest

/** Warum eine neue PIN abgelehnt wird (Texte in `:ui`). */
enum class PinMangel {
    /** Kürzer als [PinRegeln.MINDESTLAENGE] oder länger als 16 Ziffern. */
    LAENGE,

    /** Andere Zeichen als Ziffern. */
    NICHT_NUR_ZIFFERN,

    /** Eine Ziffer wiederholt (`111111`). */
    ALLE_GLEICH,

    /** Fortlaufende Folge auf- oder abwärts, auch über 9→0 (`123456`, `987654`, `890123`). */
    FOLGE,

    /** Kurzes Muster wiederholt (`121212`, `123123`). */
    MUSTER,

    /** #43: gleich der Notfall-PIN (Haupt- und Notfall-PIN müssen verschieden sein). */
    WIE_NOTFALL,
}

/**
 * Regeln für eine **neue** PIN (Plan §4.5, M3 Einführung): nur Ziffern, Länge [PinVerfahren.PIN_LAENGE]
 * (mindestens [MINDESTLAENGE]), keine trivialen Folgen. Bestehende PINs prüft nur [PinVerfahren] – eine Regel-
 * Verschärfung sperrt niemanden aus.
 */
object PinRegeln {
    const val MINDESTLAENGE: Int = 6
    private const val ZIFFERN = 10
    private val MUSTER_PERIODEN = 2..3

    /** Der erste Mangel von [pin] oder `null` = zulässig. [pin] bleibt unverändert. */
    fun mangel(pin: CharArray): PinMangel? = when {
        !pin.all { it in '0'..'9' } -> PinMangel.NICHT_NUR_ZIFFERN
        pin.size !in PinVerfahren.PIN_LAENGE -> PinMangel.LAENGE
        pin.all { it == pin[0] } -> PinMangel.ALLE_GLEICH
        folge(pin, 1) || folge(pin, ZIFFERN - 1) -> PinMangel.FOLGE
        MUSTER_PERIODEN.any { muster(pin, it) } -> PinMangel.MUSTER
        else -> null
    }

    /** Jede Ziffer = Vorgänger + [schritt] (mod 10). */
    private fun folge(pin: CharArray, schritt: Int): Boolean =
        (1 until pin.size).all { i -> (pin[i - 1] - '0' + schritt) % ZIFFERN == pin[i] - '0' }

    /** [pin] besteht nur aus Wiederholungen der ersten [periode] Ziffern. */
    private fun muster(pin: CharArray, periode: Int): Boolean =
        pin.size >= 2 * periode && pin.indices.all { pin[it] == pin[it % periode] }
}

/**
 * Bestätigungswort-Vergleich (Plan §4.5 „L1-Wort“): Groß-/Kleinschreibung und Leerraum am Rand egal, Vergleich
 * zeitkonstant über die Bytes ([MessageDigest.isEqual]). Das Wort selbst ist kein Geheimnis; der konstante
 * Vergleich verhindert nur, dass die Laufzeit Teiltreffer verrät.
 */
object Bestaetigungswort {
    fun passt(eingabe: String, wort: String = BESTAETIGUNGSWORT): Boolean =
        MessageDigest.isEqual(normal(eingabe), normal(wort))

    private fun normal(text: String): ByteArray = text.trim().uppercase().toByteArray(Charsets.UTF_8)
}
