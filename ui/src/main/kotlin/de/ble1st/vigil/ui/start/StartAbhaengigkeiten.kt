package de.ble1st.vigil.ui.start

import de.ble1st.vigil.kern.bericht.Exporthinweis
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.gemeinsam.Lagebeobachtung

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
 * @property netzwegAusgesetzt #40: die WLAN-Sperre ist mangels Mobilfunk-Datenweg ausgesetzt (Soll bleibt).
 * @property offlineMinuten #39: das Gerät ist seit so vielen Minuten ohne Netz (`null` = online/unbekannt).
 * @property ausfaelle Wächter/Automaten mit **Ausfall** (#23) – färbt die Aussage (M5-D3-Befund 1). B-3: der Wächter
 *   selbst, nicht sein (deutscher) Titel – die Oberfläche übersetzt ihn (`Kerntexte.waechter`).
 * @property exportFaellig #55: Export älter als 30 Tage/nie oder Füllstand > 80 % ([exportHinweis] typisiert, B-3).
 * @property schluesselFehlt E-38/E-45: Protokollschlüssel fehlt oder ist veraltet bei nicht leerem Protokoll ⇒
 *   „Achtung“, Weg zur Seite Export.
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
    val netzwegAusgesetzt: Boolean = false,
    val offlineMinuten: Long? = null,
    val ausfaelle: List<Waechter> = emptyList(),
    val exportFaellig: Boolean = false,
    val exportHinweis: Exporthinweis? = null,
    val schluesselFehlt: Boolean = false,
    /** #67: so viele Auswege prüfbar, wenn es zu wenige sind („Ausweg: nur n prüfbar“), sonst `null` (B-3: Zahl). */
    val auswegPruefbar: Int? = null,
    /** E-99: Ausweg-Bewerter rot (< 2 prüfbar oder E-29/E-38/E-45-Mangel) – Kopf „Achtung – Auswege prüfen.“. */
    val auswegRot: Boolean = false,
    /** E-98 (#59): eigene Signatur weicht vom hinterlegten Release-Fingerabdruck ab (nur Release). */
    val fremdeSignatur: Boolean = false,
)

/** Was `ui.start` (Startseite) von außen braucht; `:app` implementiert es (Plan §2.2). */
interface StartAbhaengigkeiten : Lagebeobachtung {
    suspend fun lage(): Lage
}
