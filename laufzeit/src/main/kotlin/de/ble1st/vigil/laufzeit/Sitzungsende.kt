package de.ble1st.vigil.laufzeit

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * **Sitzungsende** (Plan §4.5, Karte V-M3-06 „Sitzung ≠ Nachweis“; Warden `WardenApplication.registerSessionLock*`):
 * ruft [ende] bei **Display aus** (`ACTION_SCREEN_OFF`, dynamisch registriert, nicht exportiert) und, sobald keine
 * Vigil-Activity mehr sichtbar ist (**Hintergrund**, `ProcessLifecycleOwner` `ON_STOP`; ein Seitenwechsel oder eine
 * Drehung zählt nicht). [ende] ist `FrischePin.verfallen()`: Danach gilt kein älterer Nachweis mehr.
 *
 * Lebt so lange wie der Prozess (angemeldet aus `VigilApplication`); deshalb kein Abmelden. Registrierung von
 * Empfängern nur in `:laufzeit` (Plan §6.4 Regel 5).
 */
class Sitzungsende(private val ende: () -> Unit) {
    fun anmelden(context: Context) {
        val app = context.applicationContext
        app.registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.action == Intent.ACTION_SCREEN_OFF) ende()
                }
            },
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            Context.RECEIVER_NOT_EXPORTED,
        )
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStop(owner: LifecycleOwner) = ende()
            },
        )
    }
}
