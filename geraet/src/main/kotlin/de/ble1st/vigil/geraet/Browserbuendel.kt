package de.ble1st.vigil.geraet

/**
 * Ziel der Übersetzung Werte → `Bundle` (in [AndroidDpmZugriff] ein echtes `Bundle`, im Test ein Merker). Getrennt
 * vom `Bundle`, damit die Übersetzung ohne Android-Laufzeit (kein Robolectric in `:geraet`) prüfbar bleibt.
 */
interface Buendelziel {
    fun wahrheit(schluessel: String, wert: Boolean)

    fun zahl(schluessel: String, wert: Int)

    fun text(schluessel: String, wert: String)
}

/**
 * Ein gelesener Restriktionswert, den Vigil **nicht** übersetzt (`Long`, `String[]`, verschachteltes `Bundle` …).
 * Er ist nie gleich einem Soll-Wert und lässt sich nicht schreiben: ein Bündel mit einem Fremdwert schreibt Vigil
 * gar nicht (FEHLER), statt den Wert verfälscht als Text zurückzuschreiben.
 */
data class Fremdwert(val typ: String)

/**
 * **Übersetzung der Browser-Restriktionen** (Managed Configuration) zwischen `:kern`-Werten
 * (`Map<String, Any>` mit `Boolean`/`Int`/`String`, `kern/waechter/Browserhaertung`) und dem `Bundle` von
 * `setApplicationRestrictions`/`getApplicationRestrictions`. Keine Logik außer Typen: zusammenführen und
 * vergleichen tut der Änderungspfad.
 */
object Browserbuendel {
    /** Wirft `IllegalArgumentException`, wenn ein Wert nicht übersetzbar ist (nennt nur die Schlüssel). */
    fun pruefen(werte: Map<String, Any>) {
        val falsch = werte.filterValues { it !is Boolean && it !is Int && it !is String }.keys.sorted()
        require(falsch.isEmpty()) { "nicht übersetzbare Restriktionswerte: $falsch" }
    }

    /** Alle [werte] in [ziel] – erst nach [pruefen] (nie ein halb gefülltes Bündel). */
    fun uebertragen(werte: Map<String, Any>, ziel: Buendelziel) {
        pruefen(werte)
        werte.toSortedMap().forEach { (k, v) ->
            when (v) {
                is Boolean -> ziel.wahrheit(k, v)
                is Int -> ziel.zahl(k, v)
                is String -> ziel.text(k, v)
            }
        }
    }

    /** Die gelesenen Werte der [schluessel]; `null`-Werte fehlen, unbekannte Typen werden zum [Fremdwert]. */
    fun lesen(schluessel: Set<String>, wert: (String) -> Any?): Map<String, Any> =
        schluessel.mapNotNull { k ->
            wert(k)?.let { v ->
                k to when (v) {
                    is Boolean, is Int, is String -> v
                    else -> Fremdwert(v.javaClass.simpleName)
                }
            }
        }.toMap().toSortedMap()
}
