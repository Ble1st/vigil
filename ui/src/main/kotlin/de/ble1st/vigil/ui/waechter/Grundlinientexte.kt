package de.ble1st.vigil.ui.waechter

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.kern.waechter.Kennung
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.kernText

/**
 * **B-7 (Emulatortest 23.10.2026): Einträge der Grundlinie im Wächter-Detail lesbar und übersetzt.** Die Grundlinien
 * (`waechter/grundlinien.json`) führen teils deutsche oder technische Schlüssel ohne Namen: USB-Debugging `adb`/
 * `entwickler` und die Phasen „vor/nach Einführung“, Standard-Apps `Assistent=<Paket>`, Displaysperre `sicher=…`/
 * `stufe=…`, Kennungen `private_dns_mode`. Hier werden sie für die Anzeige übersetzt; der Schlüssel selbst bleibt
 * darunter als Code stehen. Alles andere geht über die allgemeine Übersetzung der Kern-Texte.
 */
object Grundlinientexte {
    private const val SICHER = "sicher="
    private const val STUFE = "stufe="

    @Suppress("CyclomaticComplexMethod") // flache Tabelle: ein Zweig je Wächter und Schlüsselart
    @Composable
    fun anzeige(w: Waechter, schluessel: String, name: String?): String = when {
        w == Waechter.ADB && schluessel == "adb" -> stringResource(R.string.w_gl_adb)
        w == Waechter.ADB && schluessel == "entwickler" -> stringResource(R.string.w_gl_entwickler)
        w == Waechter.DISPLAYSPERRE && schluessel.startsWith(SICHER) -> stringResource(
            if (schluessel.removePrefix(SICHER) == "true") R.string.w_gl_sperre_ja else R.string.w_gl_sperre_nein,
        )
        w == Waechter.DISPLAYSPERRE && schluessel.startsWith(STUFE) ->
            stringResource(R.string.w_gl_stufe, schluessel.removePrefix(STUFE))
        w == Waechter.KENNUNGEN && name == null ->
            Kennung.entries.firstOrNull { it.schluessel == schluessel }?.let { kernText(it.anzeige) } ?: schluessel
        w == Waechter.STANDARD_APPS && name == null && '=' in schluessel ->
            "${rolle(schluessel.substringBefore('='))}: ${schluessel.substringAfter('=')}"
        else -> kernText(name ?: schluessel)
    }

    /** Rollenname der Standard-Apps (`StandardAppsLeser.ROLLEN`) in der Sprache der Oberfläche. */
    @Composable
    fun rolle(deutsch: String): String = when (deutsch) {
        "SMS" -> stringResource(R.string.w_rolle_sms)
        "Telefon" -> stringResource(R.string.w_rolle_telefon)
        "Browser" -> stringResource(R.string.w_rolle_browser)
        "Assistent" -> stringResource(R.string.w_rolle_assistent)
        "Startbildschirm" -> stringResource(R.string.w_rolle_start)
        else -> deutsch
    }
}
