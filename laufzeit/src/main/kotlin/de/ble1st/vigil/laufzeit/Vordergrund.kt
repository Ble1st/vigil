package de.ble1st.vigil.laufzeit

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026, Plan E-114): ist gerade eine Vigil-Activity sichtbar?**
 * (`ProcessLifecycleOwner` mindestens `STARTED` – wie [Sitzungsende]: ein Seitenwechsel oder eine Drehung zählt nicht,
 * Android meldet das Verlassen erst nach einer kurzen Pause.) Der WLAN-Wächter nutzt Netznamen bei erteiltem „Immer
 * zulassen“, aber ausgeschaltetem „Auch im Hintergrund prüfen“ nur dann – so wie Android sie bis 1.1.13 nur im
 * Vordergrund herausgab. Nur lesend (der Zustand wird auf dem Hauptfaden gesetzt, gelesen von jedem Faden); wirft
 * nicht, im Zweifel „nicht sichtbar“.
 */
object Vordergrund {
    fun sichtbar(): Boolean = runCatching {
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }.getOrDefault(false)
}
