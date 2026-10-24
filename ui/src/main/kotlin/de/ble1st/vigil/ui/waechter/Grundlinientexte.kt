package de.ble1st.vigil.ui.waechter

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.kern.waechter.Kennung
import de.ble1st.vigil.kern.waechter.Kennungen
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.kernText

/**
 * **B-7 (Emulatortest 23.10.2026): Einträge der Grundlinie im Wächter-Detail lesbar und übersetzt.** Die Grundlinien
 * (`waechter/grundlinien.json`) führen teils deutsche oder technische Schlüssel ohne Namen: USB-Debugging `adb`/
 * `entwickler` und die Phasen „vor/nach Einführung“, Standard-Apps `Assistent=<Paket>`, Displaysperre `sicher=…`/
 * `stufe=…`, Kennungen `private_dns_mode`. Hier werden sie für die Anzeige übersetzt; der Schlüssel selbst bleibt
 * darunter als Code stehen. Alles andere geht über die allgemeine Übersetzung der Kern-Texte.
 *
 * **C-2 (Emulator-Nachtest 24.10.2026):** Die Übersetzung griff nur bei Einträgen **ohne** Namen – die Grundlinien
 * führen aber Namen (Standard-Apps: App-Name, Kennungen: das Merkmal), und die Zeile darunter zeigte den rohen
 * Schlüssel (`Assistent=com.google…`, `bluetooth_name`). Jetzt liefert [unterzeile] die zweite Zeile lesbar: bei
 * Standard-Apps „Rolle: Paket“ mit übersetzter Rolle, bei Kennungen den Wert (`Kennungen.anzeige`, übersetzt) unter
 * dem übersetzten Namen der Kennung; sonst wie bisher der Schlüssel als Code.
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
        w == Waechter.KENNUNGEN && kennung(schluessel) != null -> kernText(checkNotNull(kennung(schluessel)).anzeige)
        w == Waechter.STANDARD_APPS && name == null && '=' in schluessel -> rolleUndPaket(schluessel)
        else -> kernText(name ?: schluessel)
    }

    /**
     * C-2: Zweite Zeile eines Grundlinien-Eintrags (`null` = keine). Kennungen: der Wert lesbar (Prüfwert, „nicht
     * gesetzt“, „automatisch“ …); Standard-Apps: „Rolle: Paket“; sonst der Schlüssel als Code, wenn ein Name davor
     * steht.
     */
    @Composable
    fun unterzeile(w: Waechter, schluessel: String, name: String?): String? {
        val k = if (w == Waechter.KENNUNGEN) kennung(schluessel) else null
        return when {
            k != null -> name?.let { kernText(Kennungen.anzeige(k, it)) }
            name == null || name == schluessel -> null
            w == Waechter.STANDARD_APPS && '=' in schluessel -> rolleUndPaket(schluessel)
            else -> schluessel
        }
    }

    private fun kennung(schluessel: String): Kennung? = Kennung.entries.firstOrNull { it.schluessel == schluessel }

    @Composable
    private fun rolleUndPaket(schluessel: String): String =
        "${rolle(schluessel.substringBefore('='))}: ${schluessel.substringAfter('=')}"

    /** Rollenname der Standard-Apps (`StandardAppsLeser.ROLLEN`) in der Sprache der Oberfläche. */
    @Composable
    fun rolle(deutsch: String): String = rolleRes(deutsch)?.let { stringResource(it) } ?: deutsch

    /** Ressource des Rollennamens; `null` = unbekannt (`KernuebersetzungTest` prüft alle `ROLLEN`). */
    @StringRes
    fun rolleRes(deutsch: String): Int? = when (deutsch) {
        "SMS" -> R.string.w_rolle_sms
        "Telefon" -> R.string.w_rolle_telefon
        "Browser" -> R.string.w_rolle_browser
        "Assistent" -> R.string.w_rolle_assistent
        "Startbildschirm" -> R.string.w_rolle_start
        else -> null
    }
}
