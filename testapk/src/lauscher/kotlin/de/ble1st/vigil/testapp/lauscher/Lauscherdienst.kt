package de.ble1st.vigil.testapp.lauscher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.ImageReader
import android.media.MediaRecorder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Size

/**
 * **Vigil-Testapp Lauscher – Vordergrunddienst (nur Emulatortest, F-Kamera/Mikrofon bei Sperre 1.1.0).** Belegt nach
 * `verzoegerung` Sekunden für `sekunden` Sekunden
 * * das **Mikrofon**: `AudioRecord` (Quelle `MIC`, 16 kHz, mono) – jeder gelesene Puffer wird sofort überschrieben;
 * * bzw. die **Kamera**: Camera2 (Rückkamera, sonst die erste) mit einer Wiederholungsanfrage in einen `ImageReader`,
 *   jedes Bild wird sofort geschlossen.
 *
 * Mit `runden` > 1 wiederholt der Dienst die Belegung nach je `pause` Sekunden (mehrere Sitzungen in derselben
 * Sperre). Nichts wird gespeichert, nichts gesendet (die App hat kein Netzrecht); danach endet der Dienst. So entsteht
 * genau der Rückruf, den Vigil beobachtet (`AudioRecordingCallback` bzw. `onCameraUnavailable`) – ohne Inhalte.
 */
class Lauscherdienst : Service() {
    private val haupt = Handler(Looper.getMainLooper())

    @Volatile
    private var laeuft = false
    private var kamera: CameraDevice? = null
    private var sitzung: CameraCaptureSession? = null
    private var leser: ImageReader? = null
    private var sensor = MIKROFON
    private var sekunden = STANDARD_SEKUNDEN
    private var rest = 1
    private var pause = STANDARD_PAUSE

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val gewuenscht = intent?.getStringExtra(SENSOR) ?: MIKROFON
        val typ = if (gewuenscht == KAMERA) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        val vorne = runCatching { startForeground(ID, mitteilung(gewuenscht), typ) }
            .onFailure { Log.e(TAG, "startForeground ($gewuenscht): ${it.javaClass.simpleName}: ${it.message}") }
        if (laeuft || vorne.isFailure) {
            if (laeuft) Log.w(TAG, "läuft schon – Aufruf ignoriert") else stopSelf()
            return START_NOT_STICKY
        }
        laeuft = true
        sensor = gewuenscht
        sekunden = zahl(intent, SEKUNDEN, STANDARD_SEKUNDEN, 1)
        rest = zahl(intent, RUNDEN, 1, 1)
        pause = zahl(intent, PAUSE, STANDARD_PAUSE, 0)
        val verzoegerung = zahl(intent, VERZOEGERUNG, STANDARD_VERZOEGERUNG, 0)
        Log.i(TAG, "Vordergrunddienst ($sensor): Beginn in $verzoegerung s, Dauer $sekunden s, Runden $rest, " +
            "Pause $pause s")
        haupt.postDelayed({ runde() }, verzoegerung * MS)
        return START_NOT_STICKY
    }

    private fun zahl(intent: Intent?, name: String, standard: Int, mindestens: Int): Int =
        (intent?.getIntExtra(name, standard) ?: standard).coerceIn(mindestens, HOECHSTENS_S)

    /** Eine Belegung (Runde) beginnen. */
    private fun runde() {
        if (!laeuft) return
        if (sensor == KAMERA) kameraOeffnen(sekunden) else aufnehmen(sekunden)
    }

    /** Eine Runde ist fertig: freigeben, nach der Pause die nächste oder Ende. */
    private fun rundeFertig() {
        schliessen()
        rest--
        if (laeuft && rest > 0) {
            Log.i(TAG, "Pause $pause s, noch $rest Runde(n)")
            haupt.postDelayed({ runde() }, pause * MS)
        } else {
            beenden()
        }
    }

    override fun onDestroy() {
        laeuft = false
        schliessen()
        super.onDestroy()
    }

    /** Mikrofon: auf einem eigenen Faden lesen und jeden Puffer sofort verwerfen. */
    @SuppressLint("MissingPermission") // RECORD_AUDIO prüft die Zeile davor (checkSelfPermission)
    private fun aufnehmen(sekunden: Int) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Mikrofon: Recht RECORD_AUDIO fehlt")
            beenden()
            return
        }
        Thread({
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val groesse = maxOf(min, MIN_PUFFER)
            val rec = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    groesse * 2,
                )
            }.getOrNull()
            if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "Mikrofon: AudioRecord nicht bereit (state=${rec?.state})")
                rec?.release()
                haupt.post { beenden() }
                return@Thread
            }
            val puffer = ShortArray(groesse / 2)
            val beginn = SystemClock.elapsedRealtime()
            rec.startRecording()
            Log.i(
                TAG,
                "Mikrofon: Aufnahme läuft (AudioRecord, Quelle MIC, $RATE Hz, Zustand ${rec.recordingState}) – " +
                    "jeder Puffer wird sofort verworfen",
            )
            var werte = 0L
            while (laeuft && SystemClock.elapsedRealtime() - beginn < sekunden * MS) {
                val n = rec.read(puffer, 0, puffer.size)
                if (n < 0) {
                    Log.w(TAG, "Mikrofon: read() = $n")
                    break
                }
                werte += n
                puffer.fill(0)
            }
            rec.stop()
            rec.release()
            val s = (SystemClock.elapsedRealtime() - beginn) / MS
            Log.i(TAG, "Mikrofon: Aufnahme beendet nach $s s ($werte Werte gelesen und verworfen)")
            haupt.post { rundeFertig() }
        }, "lauscher-mikrofon").start()
    }

    /** Kamera: öffnen, Wiederholungsanfrage in eine Wegwerf-Fläche (jedes Bild sofort zu), nach N s schließen. */
    @SuppressLint("MissingPermission") // CAMERA prüft die Zeile davor (checkSelfPermission)
    private fun kameraOeffnen(sekunden: Int) {
        val cm = getSystemService(CameraManager::class.java)
        val ids = runCatching { cm.cameraIdList.toList() }.getOrDefault(emptyList())
        val id = ids.firstOrNull { richtung(cm, it) == CameraCharacteristics.LENS_FACING_BACK } ?: ids.firstOrNull()
        if (id == null || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Kamera: keine Kamera (${ids.size}) oder Recht CAMERA fehlt")
            beenden()
            return
        }
        val karte = runCatching {
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        }.getOrNull()
        val g = karte?.getOutputSizes(ImageFormat.YUV_420_888)?.minByOrNull { it.width * it.height } ?: KLEIN
        val r = ImageReader.newInstance(g.width, g.height, ImageFormat.YUV_420_888, 2)
        r.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, haupt)
        leser = r
        val rueckruf = object : CameraDevice.StateCallback() {
            override fun onOpened(d: CameraDevice) {
                kamera = d
                Log.i(TAG, "Kamera $id geöffnet (${g.width}×${g.height}) – Bilder werden sofort verworfen")
                vorschau(d, r)
                haupt.postDelayed({
                    Log.i(TAG, "Kamera $id geschlossen nach $sekunden s")
                    rundeFertig()
                }, sekunden * MS)
            }

            override fun onDisconnected(d: CameraDevice) {
                Log.w(TAG, "Kamera $id getrennt")
                d.close()
                beenden()
            }

            override fun onError(d: CameraDevice, fehler: Int) {
                Log.e(TAG, "Kamera $id Fehler $fehler")
                d.close()
                beenden()
            }
        }
        runCatching { cm.openCamera(id, mainExecutor, rueckruf) }
            .onFailure {
                Log.e(TAG, "Kamera öffnen: ${it.javaClass.simpleName}: ${it.message}")
                beenden()
            }
    }

    private fun richtung(cm: CameraManager, id: String): Int? =
        runCatching { cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) }.getOrNull()

    /** Eine Sitzung mit Wiederholungsanfrage; scheitert sie, bleibt die Kamera trotzdem geöffnet (= belegt). */
    private fun vorschau(d: CameraDevice, r: ImageReader) {
        val rueckruf = object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(s: CameraCaptureSession) {
                sitzung = s
                val anfrage = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(r.surface) }
                runCatching { s.setRepeatingRequest(anfrage.build(), null, haupt) }
                    .onSuccess { Log.i(TAG, "Kamera: Vorschau läuft in einen ImageReader (nichts gespeichert)") }
                    .onFailure { Log.w(TAG, "Kamera: Vorschau nicht gestartet: ${it.javaClass.simpleName}") }
            }

            override fun onConfigureFailed(s: CameraCaptureSession) {
                Log.w(TAG, "Kamera: Sitzung nicht konfiguriert – Kamera bleibt geöffnet")
            }
        }
        val konfig = SessionConfiguration(
            SessionConfiguration.SESSION_REGULAR, listOf(OutputConfiguration(r.surface)), mainExecutor, rueckruf,
        )
        runCatching { d.createCaptureSession(konfig) }
            .onFailure { Log.w(TAG, "Kamera: Sitzung: ${it.javaClass.simpleName} – Kamera bleibt geöffnet") }
    }

    private fun schliessen() {
        runCatching { sitzung?.close() }
        runCatching { kamera?.close() }
        runCatching { leser?.close() }
        sitzung = null
        kamera = null
        leser = null
    }

    private fun beenden() {
        val war = laeuft
        laeuft = false
        schliessen()
        if (war) Log.i(TAG, "beendet")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun mitteilung(sensor: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        val kanal = NotificationChannel(KANAL, "Vigil-Testapp Lauscher", NotificationManager.IMPORTANCE_LOW)
        nm.createNotificationChannel(kanal)
        return Notification.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Vigil-Testapp Lauscher")
            .setContentText("Testbelegung ($sensor) – nichts wird gespeichert oder gesendet")
            .setOngoing(true)
            .build()
    }

    companion object {
        const val TAG = "VigilLauscher"
        const val SENSOR = "sensor"
        const val VERZOEGERUNG = "verzoegerung"
        const val SEKUNDEN = "sekunden"
        const val RUNDEN = "runden"
        const val PAUSE = "pause"
        const val MIKROFON = "mikrofon"
        const val KAMERA = "kamera"
        private const val STANDARD_VERZOEGERUNG = 5
        private const val STANDARD_SEKUNDEN = 30
        private const val STANDARD_PAUSE = 10
        private const val HOECHSTENS_S = 3_600
        private const val ID = 4_711
        private const val KANAL = "lauscher"
        private const val RATE = 16_000
        private const val MIN_PUFFER = 4_096
        private const val MS = 1_000L
        private val KLEIN = Size(320, 240)
    }
}
