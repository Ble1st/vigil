package de.ble1st.vigil.daten.schluessel

import android.os.Build
import android.os.Looper
import android.util.Log
import de.ble1st.vigil.daten.BuildConfig

/**
 * **„Keystore nie auf dem Hauptfaden“** (Plan §2.8; Gegenstück zu `:geraet/Hauptfadenpruefung`, `:daten` kennt
 * `:geraet` nicht): im Debug-Build ein harter Abbruch mit Ort, im Release keine Prüfung, unter Robolectric nie.
 */
internal object Fadenpruefung {
    fun pruefen(wo: String) {
        if (!BuildConfig.DEBUG) return
        val haupt = runCatching { Looper.getMainLooper()?.isCurrentThread == true }.getOrDefault(false)
        val robolectric = runCatching { Build.FINGERPRINT == "robolectric" }.getOrDefault(false)
        if (haupt && !robolectric) {
            val meldung = "$wo auf dem Hauptfaden (Keystore gehört auf den Strang)"
            Log.e("VigilFaden", meldung)
            error(meldung)
        }
    }
}
