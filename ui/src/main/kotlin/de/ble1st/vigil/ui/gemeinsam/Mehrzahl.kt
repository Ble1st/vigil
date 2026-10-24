package de.ble1st.vigil.ui.gemeinsam

/**
 * **F-1 (Emulator-Nachtest 4, 24.10.2026): Menge für `pluralStringResource`/`getQuantityString`** aus einem
 * `Long`-Zähler (Byte, Protokollzeilen). Android wählt die Form nur nach einem `Int`; ein Wert jenseits von
 * [Int.MAX_VALUE] ist ohnehin Mehrzahl. Der angezeigte Wert bleibt der volle `Long` (Format-Argument).
 */
fun mehrzahlMenge(n: Long): Int = n.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
