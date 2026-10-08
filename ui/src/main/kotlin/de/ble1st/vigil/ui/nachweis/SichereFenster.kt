package de.ble1st.vigil.ui.nachweis

import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy

/**
 * Debug-Schalter „Bildschirmschutz“ (E-50): `true` = FLAG_SECURE überall (Release immer). Bereitgestellt von der
 * Navigation bzw. der Entschärfen-Activity aus `NachweisAbhaengigkeiten.bildschirmschutz`.
 */
val LocalBildschirmschutz = staticCompositionLocalOf { true }

/**
 * Eigenschaften **jedes** Dialogs in `:ui` (E-50, Konsist): eigenes Dialogfenster mit `FLAG_SECURE`
 * (`SecureFlagPolicy.SecureOn`), solange der Bildschirmschutz gilt – sonst erbt der Dialog vom Fenster darunter.
 */
@Composable
fun sichereDialogEigenschaften(systembreite: Boolean = true): DialogProperties = DialogProperties(
    usePlatformDefaultWidth = systembreite,
    securePolicy = if (LocalBildschirmschutz.current) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit,
)

/**
 * **Geheimnis-Bereich** (Plan §3.3 `SichereFenster`, Warden `ui/SichereFenster.kt`): Seit M3 Dl. 3 trägt jedes
 * Vigil-Fenster `FLAG_SECURE` und blendet fremde Overlays aus (Activity: `Fensterregeln` in `:app`; Dialog:
 * [sichereDialogEigenschaften]). Dieser Bereich ergänzt, solange er in der Komposition ist, für PIN-, Code- und
 * Nachweis-Inhalte:
 * * `ACCESSIBILITY_DATA_SENSITIVE_YES` (nur echte Bedienungshilfen-Werkzeuge sehen den Inhalt, API 34),
 * * im eigenen Dialogfenster zusätzlich `FLAG_SECURE` (wenn [schutz]) und `setHideOverlayWindows(true)`.
 *
 * Beim Verlassen wird nur die Bedienungshilfen-Markierung zurückgenommen; das Fenster der Activity behält seine
 * Regeln (die setzt die Activity selbst).
 */
@Composable
fun SichererBereich(schutz: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, schutz) {
        val dialog = dialogfenster(view)
        if (dialog != null) {
            if (schutz) dialog.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            runCatching { dialog.setHideOverlayWindows(true) }
        }
        val wurzel = view.rootView
        wurzel.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_YES)
        onDispose { wurzel.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_AUTO) }
    }
}

/** Fenster eines Compose-Dialogs ([DialogWindowProvider]); `null` im Fenster der Activity. */
private fun dialogfenster(view: View): Window? = (view as? DialogWindowProvider)?.window
    ?: (view.parent as? DialogWindowProvider)?.window
