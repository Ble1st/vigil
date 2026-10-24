package de.ble1st.vigil.laufzeit.melder

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Meldetext
import de.ble1st.vigil.kern.ereignis.Meldetexte

/**
 * **D-1 (Emulator-Nachtest 2, 24.10.2026): Sprache der Benachrichtigungen.** `:kern` liefert Titel und Texte nur
 * deutsch (`Meldetexte`, Mitteilungen, Ausfälle, Berichte); die Benachrichtigung war deshalb in englischer
 * App-Sprache deutsch, während das Meldungsdetail derselben Meldung englisch war. Der [Melder] lässt jetzt jeden Text
 * durch diesen Port laufen – `:app` reicht die Anzeige-Übersetzung von `:ui` hinein (`Kernuebersetzung`,
 * `Meldetextlokal`, `Kerntexte`), dieselbe wie in der Oberfläche. `:laufzeit` kennt `:ui` nicht (Modulgraph).
 * Der Kontext ist immer der [Sprachkontext] (App-Sprache vor Systemsprache).
 */
interface Benachrichtigungssprache {
    /** Titel, Text, „Was tun“ und Detail der Meldung [e] in der Sprache von [k]. */
    fun meldung(k: Context, e: Ereignis): Meldetext

    /** Ein deutscher Kern-Text (Titel, Text, Knopf einer Mitteilung, eines Berichts, eines Ausfalls) in [k]. */
    fun text(k: Context, kern: String): String

    companion object {
        /** Ohne Übersetzung: die Kern-Texte unverändert (Tests von `:laufzeit`, deutsche Fassung). */
        val KERN: Benachrichtigungssprache = object : Benachrichtigungssprache {
            override fun meldung(k: Context, e: Ereignis): Meldetext = Meldetexte.fuer(e)
            override fun text(k: Context, kern: String): String = kern
        }
    }
}

/**
 * **Der Kontext in der Sprache der App** (D-1): Benachrichtigungen und Kanäle entstehen in Workern, Empfängern und auf
 * dem Strang mit dem Anwendungskontext. Ist eine eigene App-Sprache gesetzt (`LocaleManager`, Einstellungen › Apps ›
 * Sprache bzw. `cmd locale set-app-locales`), gilt sie; sonst die Systemsprache (der Anwendungskontext unverändert).
 */
object Sprachkontext {
    fun fuer(context: Context): Context {
        val app = context.applicationContext ?: context
        val sprachen = runCatching { app.getSystemService(LocaleManager::class.java)?.applicationLocales }.getOrNull()
        val eigen = sprachen?.takeUnless { it.isEmpty || it == app.resources.configuration.locales }
            ?: return app
        val konfig = Configuration(app.resources.configuration).apply { setLocales(eigen) }
        return runCatching { app.createConfigurationContext(konfig) }.getOrDefault(app)
    }
}
