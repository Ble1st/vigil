package de.ble1st.vigil.testapp.lauscher

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * **Vigil-Testapp Lauscher – Start (nur Emulatortest, F-Kamera/Mikrofon bei Sperre 1.1.0).** Startet aus dem
 * Vordergrund den [Lauscherdienst] (Android 14+ erlaubt Vordergrunddienste der Typen `microphone`/`camera` nur so)
 * und schließt sich nach einer Sekunde wieder. Extras werden durchgereicht: `--es sensor mikrofon|kamera`,
 * `--ei verzoegerung <s>` (Standard 5), `--ei sekunden <s>` (Standard 30), `--ei runden <n>` (Standard 1) und
 * `--ei pause <s>` (Standard 10, zwischen den Runden). Fehlt das Recht, nur ein Logeintrag
 * (`adb shell pm grant de.ble1st.vigil.testapp.lauscher android.permission.RECORD_AUDIO` bzw. `…CAMERA`).
 */
class Start : Activity() {
    private var gestartet = false

    override fun onResume() {
        super.onResume()
        if (gestartet) return
        gestartet = true
        val sensor = intent.getStringExtra(Lauscherdienst.SENSOR) ?: Lauscherdienst.MIKROFON
        val kamera = sensor == Lauscherdienst.KAMERA
        val recht = if (kamera) Manifest.permission.CAMERA else Manifest.permission.RECORD_AUDIO
        if (checkSelfPermission(recht) == PackageManager.PERMISSION_GRANTED) {
            startForegroundService(Intent(this, Lauscherdienst::class.java).putExtras(intent))
            Log.i(Lauscherdienst.TAG, "Start: Vordergrunddienst angefordert (sensor=$sensor)")
        } else {
            Log.w(Lauscherdienst.TAG, "Start: Recht fehlt – adb shell pm grant $packageName $recht")
        }
        // Noch kurz sichtbar bleiben: der Dienst ruft startForeground, solange die App im Vordergrund ist.
        Handler(Looper.getMainLooper()).postDelayed({ finish() }, SCHLIESSEN_MS)
    }

    private companion object {
        const val SCHLIESSEN_MS = 1_000L
    }
}
