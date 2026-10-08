package de.ble1st.vigil.ui.start

import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Kettenbefund

/**
 * Die Lage für die Startseite (Plan §3.4 `Start`). `null` heißt jeweils **nicht lesbar** (wahrhaftig statt
 * beruhigend: unbekannt ist nie „in Ordnung“).
 *
 * @property deviceOwner Vigil ist Device Owner; `false` ⇒ Seite „Nicht verwaltet“.
 * @property einfuehrungOffen Einführung nicht abgeschlossen (oder nach einer Übernahme offen, E-27).
 * @property offen Soll-IDs ohne bestätigtes Rücklesen.
 * @property letzterExportWandMs letzter Export (E-46); `null` = noch nie.
 * @property adbSperreOffen E-48: die Stufe sperrt USB-Debugging, der Soll aber nicht („ADB-Sperre offen“, Zustand).
 * @property codesUebrig noch gültige Wiederherstellungscodes (`null` = nicht lesbar).
 * @property keineDisplaysperre #33: laut Displaysperre-Wächter gibt es keine Sperre (Lage-Zeile, kein Dauer-Alarm).
 */
data class Lage(
    val deviceOwner: Boolean,
    val einfuehrungOffen: Boolean,
    val stufe: Stufe?,
    val offen: Int?,
    val letzterExportWandMs: Long?,
    val protokoll: Kettenbefund?,
    val adbSperreOffen: Boolean = false,
    val codesUebrig: Int? = null,
    val keineDisplaysperre: Boolean = false,
)

/** Was `ui.start` (Startseite) von außen braucht; `:app` implementiert es (Plan §2.2). */
interface StartAbhaengigkeiten {
    suspend fun lage(): Lage
}
