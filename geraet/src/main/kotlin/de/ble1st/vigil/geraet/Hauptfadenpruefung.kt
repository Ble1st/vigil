package de.ble1st.vigil.geraet

import android.os.Build
import android.os.Looper
import android.util.Log

/**
 * **„DPM nie auf dem Hauptfaden“** (Plan §2.8, Muster Warden `nativecore/KernThreadPruefung`): Ein Aufruf an den
 * `DevicePolicyManager` ist ein Binder-Aufruf (teils mit Warten, z. B. DHCP-Rücklesen) und gehört auf den einen
 * Strang. Im **Debug-Build** bricht ein Verstoß hart ab (`IllegalStateException` mit Ort), damit der Emulatortest ihn
 * sofort zeigt; Release prüft nicht (`BuildConfig.DEBUG`). Unter Robolectric laufen Tests auf dem Hauptfaden – dort
 * gilt die Prüfung nicht.
 */
object Hauptfadenpruefung {
    private const val TAG = "VigilFaden"

    fun pruefen(wo: String) {
        if (!BuildConfig.DEBUG) return
        verstoss(debug = true, hauptfaden = hauptfaden() && !robolectric(), wo = wo)?.let { meldung ->
            Log.e(TAG, meldung)
            error(meldung)
        }
    }

    /** Meldetext bei einem Verstoß, sonst `null` (rein, für Tests). */
    fun verstoss(debug: Boolean, hauptfaden: Boolean, wo: String): String? =
        if (debug && hauptfaden) "$wo auf dem Hauptfaden (Binder/Keystore gehört auf den Strang)" else null

    private fun hauptfaden(): Boolean = runCatching { Looper.getMainLooper()?.isCurrentThread == true }
        .getOrDefault(false)

    private fun robolectric(): Boolean = runCatching { Build.FINGERPRINT == "robolectric" }.getOrDefault(false)
}
