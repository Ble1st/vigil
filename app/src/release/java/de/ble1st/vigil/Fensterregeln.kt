package de.ble1st.vigil

import android.app.Activity
import android.content.Context

/** Release: FLAG_SECURE auf **jedem** Fenster, immer (kein Schalter, E-50); fremde Overlays aus. */
object Fensterregeln {
    @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
    fun bildschirmschutz(context: Context): Boolean = true

    /** In `onCreate` (vor `setContent`) und `onResume` jeder Activity (Konsist „jede Activity nutzt Fensterregeln“). */
    fun anwenden(activity: Activity) = Fensterschutz.setzen(activity.window, geschuetzt = true)
}
