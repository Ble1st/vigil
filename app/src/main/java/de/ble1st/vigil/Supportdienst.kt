package de.ble1st.vigil

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import android.util.Log
import de.ble1st.vigil.geraet.Supportmeldung
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser

/**
 * **N1 Support-Meldung** (Recherche 2026-10-16, Abschnitt A): bringt die kurze und die lange Meldung beim
 * Betriebsstart (Dienststart), im Boot-Abgleich und nach einem Sprachwechsel (`ACTION_LOCALE_CHANGED`, Signal
 * `SPRACHE`) an. Die Texte kommen aus `res/values(-en)/strings_support.xml` in der **Systemsprache** (die Meldung
 * zeigt die Einstellungen-App, nicht Vigil). Immer an, keine Katalog-ID, keine Nutzerdaten. Das Rücklesen steht nur
 * im Log; ein Fehlschlag (z. B. ohne Geräteverwaltung) ist kein Ausfall – beim Rollenverlust lehnt Android ohnehin ab.
 *
 * @param sprache Sprachliste der Texte (Tests); Standard: die des Systems.
 */
class Supportdienst(
    private val app: Context,
    private val meldung: Supportmeldung,
    private val sprache: () -> LocaleList = { Resources.getSystem().configuration.locales },
) {
    /** Am Verteiler angemeldet: nur `SPRACHE`. */
    val leser: Signalleser = Signalleser { e ->
        if (e.signal == Signal.SPRACHE) anbringen("Sprachwechsel")
    }

    /** Texte der aktuellen Systemsprache (kurz, lang). */
    fun texte(): Pair<String, String> {
        val konfig = Configuration(app.resources.configuration).apply { setLocales(sprache()) }
        val r = app.createConfigurationContext(konfig).resources
        return r.getString(R.string.support_kurz) to r.getString(R.string.support_lang)
    }

    /** Anbringen; liefert die Logzeile und wirft nie (kein fail-closed). */
    fun anbringen(anlass: String): String {
        val text = runCatching {
            val (kurz, lang) = texte()
            meldung.anbringen(kurz, lang).text()
        }.getOrElse { "nicht angebracht (${it.javaClass.simpleName})" }
        val zeile = "Support-Meldung ($anlass): $text"
        Log.i(TAG, zeile)
        return zeile
    }

    private companion object {
        const val TAG = "Vigil"
    }
}
