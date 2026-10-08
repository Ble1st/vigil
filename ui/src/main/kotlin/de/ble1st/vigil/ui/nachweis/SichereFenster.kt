package de.ble1st.vigil.ui.nachweis

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

/**
 * **Sichere Fenster** für PIN-, Codes- und Nachweis-Seiten (Plan §3.3 `SichereFenster`, Warden
 * `ui/SichereFenster.kt`, `ThemedActivity`): solange dieser Bereich in der Komposition ist, trägt sein Fenster –
 * die Activity oder, innerhalb eines Dialogs, das eigene Dialogfenster –
 * * `FLAG_SECURE` (keine Bildschirmfotos, Aufnahmen, Vorschau in „Zuletzt verwendet“), wenn [schutz] gilt
 *   (Release immer; der Debug-Build kann ihn für Emulator-Fotos abschalten, nur `src/debug`),
 * * `setHideOverlayWindows(true)` (fremde Overlays aus, gegen Tapjacking; Berechtigung `HIDE_OVERLAY_WINDOWS`),
 * * `ACCESSIBILITY_DATA_SENSITIVE_YES` (nur echte Bedienungshilfen-Werkzeuge sehen den Inhalt, API 34).
 *
 * M3 Dl. 1: **nur** dort, damit der Emulatortest die übrigen Seiten fotografieren kann. Beim Verlassen wird alles
 * zurückgenommen.
 */
@Composable
fun SichererBereich(schutz: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, schutz) {
        val fenster = fensterVon(view)
        val wurzel = view.rootView
        val vorher = fenster?.attributes?.flags?.and(WindowManager.LayoutParams.FLAG_SECURE) ?: 0
        if (schutz) fenster?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        runCatching { fenster?.setHideOverlayWindows(true) }
        wurzel.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_YES)
        onDispose {
            if (schutz && vorher == 0) fenster?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            runCatching { fenster?.setHideOverlayWindows(false) }
            wurzel.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_AUTO)
        }
    }
}

/** Fenster eines Compose-Dialogs ([DialogWindowProvider]) oder der Activity. */
private fun fensterVon(view: View): Window? = (view as? DialogWindowProvider)?.window
    ?: (view.parent as? DialogWindowProvider)?.window
    ?: activityVon(view.context)?.window

private fun activityVon(c: Context): Activity? = when (c) {
    is Activity -> c
    is ContextWrapper -> activityVon(c.baseContext)
    else -> null
}
