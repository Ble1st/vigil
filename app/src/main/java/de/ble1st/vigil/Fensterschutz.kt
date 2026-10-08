package de.ble1st.vigil

import android.view.Window
import android.view.WindowManager

/**
 * **Sichere Fenster für jede Activity** (E-50, Plan §3.3 `SichereFenster`, Warden `ui/ThemedActivity.kt`): setzt
 * `FLAG_SECURE` (keine Bildschirmfotos, Aufnahmen, Vorschau in „Zuletzt verwendet“), wenn [geschuetzt] gilt, und
 * blendet fremde Overlays immer aus (`setHideOverlayWindows`, Berechtigung `HIDE_OVERLAY_WINDOWS`, gegen
 * Tapjacking). Aufgerufen nur über `Fensterregeln.anwenden` (Release: immer geschützt; Debug: Schalter).
 * Dialoge erben nicht von selbst – sie setzen `sichereDialogEigenschaften()` (`:ui`, Konsist).
 */
internal object Fensterschutz {
    fun setzen(fenster: Window, geschuetzt: Boolean) {
        if (geschuetzt) {
            fenster.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            fenster.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        // Normale Berechtigung (Manifest von :ui); fehlt sie wider Erwarten, bleibt die Seite trotzdem bedienbar.
        runCatching { fenster.setHideOverlayWindows(true) }
    }
}
