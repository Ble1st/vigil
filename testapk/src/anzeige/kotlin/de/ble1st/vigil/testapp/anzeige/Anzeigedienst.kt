package de.ble1st.vigil.testapp.anzeige

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log

/**
 * **Vigil-Testapp Anzeige – Vordergrunddienst (nur Emulatortest, F-Bildschirmübertragung 1.1.0).** Legt nach
 * `verzoegerung` Sekunden für `sekunden` Sekunden an:
 * * `art=virtuell`: ein **öffentliches virtuelles Display** mit eigenem Inhalt (`VIRTUAL_DISPLAY_FLAG_PUBLIC |
 *   VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY`, mit `praesentation` dazu `…_PRESENTATION`) – erlaubt ohne Sonderrecht,
 *   weil es nichts spiegelt (ein öffentliches Display **ohne** „nur eigener Inhalt“ spiegelt automatisch und verlangt
 *   `CAPTURE_VIDEO_OUTPUT`). Genau das sieht Vigils `DisplayListener`;
 * * `art=aufnahme`: eine **Bildschirmaufnahme** per MediaProjection (Zustimmung in [Start]) in ein privates
 *   virtuelles Display – damit lässt sich am Emulator messen, ob Vigil sie sieht (erwartet: nicht, außer Vigils Fenster
 *   ist währenddessen zu sehen – dann meldet `addScreenRecordingCallback`).
 *
 * Fläche ist ein `ImageReader`, jedes Bild wird sofort geschlossen: nichts gespeichert, nichts gesendet (kein
 * Netzrecht). Danach endet der Dienst.
 */
class Anzeigedienst : Service() {
    private val haupt = Handler(Looper.getMainLooper())
    private var laeuft = false
    private var anzeige: VirtualDisplay? = null
    private var leser: ImageReader? = null
    private var projektion: MediaProjection? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val art = intent?.getStringExtra(ART) ?: VIRTUELL
        val aufnahme = art == AUFNAHME
        val typ = if (aufnahme) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        }
        val vorne = runCatching { startForeground(ID, mitteilung(art), typ) }
            .onFailure { Log.e(TAG, "startForeground ($art): ${it.javaClass.simpleName}: ${it.message}") }
        if (laeuft || vorne.isFailure) {
            if (laeuft) Log.w(TAG, "läuft schon – Aufruf ignoriert") else stopSelf()
            return START_NOT_STICKY
        }
        laeuft = true
        // MediaProjection erst nach startForeground (Typ mediaProjection) holen – Android 14+ verlangt die Reihenfolge.
        if (aufnahme && !projektionHolen(intent)) {
            beenden()
            return START_NOT_STICKY
        }
        val verzoegerung = zahl(intent, VERZOEGERUNG, STANDARD_VERZOEGERUNG, 0)
        val sekunden = zahl(intent, SEKUNDEN, STANDARD_SEKUNDEN, 1)
        Log.i(TAG, "Vordergrunddienst ($art): Beginn in $verzoegerung s, Dauer $sekunden s")
        haupt.postDelayed({ anlegen(intent, aufnahme, sekunden) }, verzoegerung * MS)
        return START_NOT_STICKY
    }

    private fun zahl(intent: Intent?, name: String, standard: Int, mindestens: Int): Int =
        (intent?.getIntExtra(name, standard) ?: standard).coerceIn(mindestens, HOECHSTENS_S)

    private fun projektionHolen(intent: Intent?): Boolean {
        val code = intent?.getIntExtra(ERGEBNIS, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val daten = intent?.getParcelableExtra(DATEN, Intent::class.java)
        val mpm = getSystemService(MediaProjectionManager::class.java)
        val p = daten?.let { runCatching { mpm.getMediaProjection(code, it) }.getOrNull() }
        if (p == null) {
            Log.e(TAG, "Aufnahme: keine MediaProjection (resultCode=$code)")
            return false
        }
        // Android 14+: vor createVirtualDisplay einen Rückruf anmelden.
        p.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    Log.i(TAG, "Aufnahme: vom System beendet")
                    haupt.post { beenden() }
                }
            },
            haupt,
        )
        projektion = p
        Log.i(TAG, "Aufnahme: MediaProjection erteilt")
        return true
    }

    /** Das Display anlegen (virtuell bzw. Aufnahme), nach [sekunden] wieder freigeben. */
    private fun anlegen(intent: Intent?, aufnahme: Boolean, sekunden: Int) {
        if (!laeuft) return
        val breite = intent?.getIntExtra(BREITE, STANDARD_BREITE) ?: STANDARD_BREITE
        val hoehe = intent?.getIntExtra(HOEHE, STANDARD_HOEHE) ?: STANDARD_HOEHE
        val dpi = intent?.getIntExtra(DPI, STANDARD_DPI) ?: STANDARD_DPI
        val name = intent?.getStringExtra(NAME) ?: STANDARD_NAME
        val r = ImageReader.newInstance(breite, hoehe, PixelFormat.RGBA_8888, 2)
        r.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, haupt)
        leser = r
        val d = runCatching {
            if (aufnahme) {
                checkNotNull(projektion).createVirtualDisplay(
                    name, breite, hoehe, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, haupt,
                )
            } else {
                val praesentation = intent?.getBooleanExtra(PRAESENTATION, false) == true
                val f = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                    (if (praesentation) DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION else 0)
                val dm = getSystemService(DisplayManager::class.java)
                dm.createVirtualDisplay(name, breite, hoehe, dpi, r.surface, f)
            }
        }.onFailure { Log.e(TAG, "Display anlegen: ${it.javaClass.simpleName}: ${it.message}") }.getOrNull()
        if (d == null) {
            beenden()
            return
        }
        anzeige = d
        val anzeigeId = d.display?.displayId
        val art = if (aufnahme) "Aufnahme (privates virtuelles Display)" else "öffentliches virtuelles Display"
        Log.i(
            TAG,
            "$art „$name“ angelegt: id=$anzeigeId flags=${d.display?.flags} $breite×$hoehe/$dpi – " +
                "Bilder werden sofort verworfen",
        )
        haupt.postDelayed({
            Log.i(TAG, "$art „$name“ freigegeben nach $sekunden s")
            beenden()
        }, sekunden * MS)
    }

    override fun onDestroy() {
        laeuft = false
        freigeben()
        super.onDestroy()
    }

    private fun freigeben() {
        runCatching { anzeige?.release() }
        runCatching { projektion?.stop() }
        runCatching { leser?.close() }
        anzeige = null
        projektion = null
        leser = null
    }

    private fun beenden() {
        val war = laeuft
        laeuft = false
        freigeben()
        if (war) Log.i(TAG, "beendet")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun mitteilung(art: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        val kanal = NotificationChannel(KANAL, "Vigil-Testapp Anzeige", NotificationManager.IMPORTANCE_LOW)
        nm.createNotificationChannel(kanal)
        return Notification.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Vigil-Testapp Anzeige")
            .setContentText("Testanzeige ($art) – nichts wird gespeichert oder gesendet")
            .setOngoing(true)
            .build()
    }

    companion object {
        const val TAG = "VigilAnzeigeTest"
        const val ART = "art"
        const val VIRTUELL = "virtuell"
        const val AUFNAHME = "aufnahme"
        const val VERZOEGERUNG = "verzoegerung"
        const val SEKUNDEN = "sekunden"
        const val NAME = "name"
        const val BREITE = "breite"
        const val HOEHE = "hoehe"
        const val DPI = "dpi"
        const val PRAESENTATION = "praesentation"
        const val ERGEBNIS = "ergebnis"
        const val DATEN = "daten"
        private const val STANDARD_VERZOEGERUNG = 3
        private const val STANDARD_SEKUNDEN = 30
        private const val STANDARD_BREITE = 1_280
        private const val STANDARD_HOEHE = 720
        private const val STANDARD_DPI = 320
        private const val STANDARD_NAME = "Vigil-Testapp Anzeige"
        private const val HOECHSTENS_S = 3_600
        private const val ID = 4_713
        private const val KANAL = "anzeige"
        private const val MS = 1_000L
    }
}
