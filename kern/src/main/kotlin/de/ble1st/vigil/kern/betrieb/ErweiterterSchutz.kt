package de.ble1st.vigil.kern.betrieb

/**
 * Zustand von Androids **Erweitertem Schutz** (Advanced Protection, ab Android 16; Plan §4.7). Vigil liest ihn nur
 * (Seite Info) und setzt ihn nie.
 */
enum class ErweiterterSchutz(val text: String) {
    AN("an"),
    AUS("aus"),
    NICHT_VERFUEGBAR("nicht verfügbar (Android 15)"),
    UNLESBAR("nicht lesbar"),
    ;

    companion object {
        fun von(an: Boolean): ErweiterterSchutz = if (an) AN else AUS
    }
}
