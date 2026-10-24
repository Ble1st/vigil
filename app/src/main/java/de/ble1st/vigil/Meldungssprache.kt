package de.ble1st.vigil

import android.content.Context
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Meldetext
import de.ble1st.vigil.laufzeit.melder.Benachrichtigungssprache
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
