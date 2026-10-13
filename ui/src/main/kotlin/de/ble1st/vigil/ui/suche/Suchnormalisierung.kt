package de.ble1st.vigil.ui.suche

import java.text.Normalizer
import java.util.Locale

/**
 * Normalisierung für die Richtliniensuche (reine Funktionen, ohne Android): Kleinschreibung, Umlaute und ß
 * ausgeschrieben, Diakritika entfernt, jedes Trennzeichen ein Leerzeichen. Eingabe und Index werden gleich
 * normalisiert, daher sind „Wächter“, „Waechter“ und „WAECHTER“ dasselbe und „usb-debugging“, „usb_debugging“ und
 * „USB Debugging“ ebenso.
 */
object Suchnormalisierung {
    /** Kürzeste Anfrage (normalisiert, in Zeichen), ab der der Text zählt; „2g“ ist genau so lang. */
    const val MIN_ANFRAGE = 2

    private val UMLAUTE = mapOf('ä' to "ae", 'ö' to "oe", 'ü' to "ue", 'ß' to "ss")
    private val DIAKRITIKA = Regex("\\p{M}+")
    private val KEIN_WORTZEICHEN = Regex("[^a-z0-9]+")

    /**
     * Wörter ohne Suchwert (normalisiert). Vor allem das Verb-Rauschen des Katalogs („sperren“ steht in 32 deutschen
     * Titeln, „block“ in 20 englischen) und Funktionswörter.
     */
    val STOPPWOERTER: Set<String> = setOf(
        "der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "einem", "und", "oder", "fuer", "mit", "von",
        "vom", "im", "in", "am", "an", "auf", "aus", "zu", "zum", "zur", "bei", "the", "a", "and", "or", "for", "of",
        "to", "on", "off", "with", "sperren", "sperre", "sperrt", "gesperrt", "block", "blocks", "blocked",
    )

    fun normalisiere(text: String): String {
        val klein = text.lowercase(Locale.ROOT)
        val ausgeschrieben = StringBuilder(klein.length)
        klein.forEach { ausgeschrieben.append(UMLAUTE[it] ?: it) }
        return Normalizer.normalize(ausgeschrieben, Normalizer.Form.NFD)
            .replace(DIAKRITIKA, "")
            .replace(KEIN_WORTZEICHEN, " ")
            .trim()
    }

    /** Wörter des normalisierten Texts (ohne leere). */
    fun woerter(text: String): List<String> = normalisiere(text).split(' ').filter { it.isNotEmpty() }

    fun istStoppwort(wort: String): Boolean = wort in STOPPWOERTER

    /** Damerau-Levenshtein-Abstand (Einfügen, Löschen, Ersetzen, Vertauschen benachbarter Zeichen). */
    fun distanz(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val kosten = if (a[i - 1] == b[j - 1]) 0 else 1
                var m = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + kosten)
                if (i > 1 && j > 1 && vertauscht(a, b, i, j)) m = minOf(m, d[i - 2][j - 2] + 1)
                d[i][j] = m
            }
        }
        return d[a.length][b.length]
    }

    /** Benachbarte Zeichen vertauscht (Teil des Damerau-Abstands; setzt `i > 1` und `j > 1` voraus). */
    private fun vertauscht(a: String, b: String, i: Int, j: Int): Boolean =
        a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]
}
