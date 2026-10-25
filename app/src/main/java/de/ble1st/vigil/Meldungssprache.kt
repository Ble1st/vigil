package de.ble1st.vigil

import android.content.Context
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Meldetext
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.melder.Benachrichtigungssprache
import de.ble1st.vigil.laufzeit.melder.Melder
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte

/**
 * D-1 (Emulator-Nachtest 2, 24.10.2026): der Melder (`:laufzeit`) übersetzt seine Texte mit der Anzeige-Übersetzung
 * der Oberfläche (`:ui`, [Benachrichtigungstexte]) – `:laufzeit` und `:ui` kennen einander nicht, `:app` verbindet sie.
 * [Context] ist der Sprachkontext des Melders (App-Sprache vor Systemsprache).
 */
object Meldungssprache : Benachrichtigungssprache {
    override fun meldung(k: Context, e: Ereignis): Meldetext = Benachrichtigungstexte.meldung(k.resources, e)

    override fun text(k: Context, kern: String): String = Benachrichtigungstexte.text(k.resources, kern)
}

/**
 * Melder (E-59) der App: drei Kanäle, private Inhalte; gescheitertes Posten = Ausfall „Benachrichtigungen“ – solange
 * Vigil noch nicht Device Owner ist, nur „wartet auf Geräteverwaltung“ (`Gesundheit`, M7-Gesamttest Befund 1). D-1:
 * Titel und Texte in der App-Sprache, derselbe Übersetzungsweg wie die Oberfläche ([Meldungssprache]). I-3c
 * (Feature-Test 2, 1.1.2): das vorgetäuschte Hindernis kommt nur im Debug-Bau ([Meldezwaenge] in `src/debug`), der
 * Release liefert immer `null`. [gesundheit] erst beim ersten Ausfall gelesen (in `Dienste` später angelegt).
 */
internal fun appMelder(app: Context, gesundheit: () -> Gesundheit): Melder = Melder(
    app,
    sprache = Meldungssprache,
    fehler = { grund -> gesundheit().ausfall(Waechter.MELDER, grund) },
    erfolg = { gesundheit().erfolg(Waechter.MELDER) },
    zwang = Meldezwaenge::aktuell,
)
