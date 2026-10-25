package de.ble1st.vigil.laufzeit.anker

import android.app.KeyguardManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.kern.waechter.Aufnahmequelle
import de.ble1st.vigil.kern.waechter.Sensorbelegung
import de.ble1st.vigil.kern.waechter.Sensorlage
import java.util.concurrent.atomic.AtomicLong

/**
 * **F-Kamera/Mikrofon bei Sperre (1.1.0): die Belegung von Kamera und Mikrofon.** Nur Rückrufe, kein Abfragen, kein
 * Takt (Akku/Doze):
 * * **Kamera:** `CameraManager.registerAvailabilityCallback` – `onCameraUnavailable(id)` = in Benutzung,
 *   `onCameraAvailable(id)` = frei. Der erste Rückruf je Kamera nach dem Anmelden meldet ihren Ist-Zustand: das ist
 *   **Grundlinie** (Beginn = Anmeldung, `bekannt = false`), kein Übergang. Vigil selbst öffnet nie eine Kamera (kein
 *   `CAMERA`-Recht, kein `openCamera`) – jede belegte Kamera ist fremd. Die Ausrichtung (`LENS_FACING`, ohne Recht
 *   lesbar) ergibt das Etikett.
 * * **Mikrofon:** `AudioManager.registerAudioRecordingCallback` und für den Ist `getActiveRecordingConfigurations()`.
 *   Paket und UID der aufnehmenden App sind für Vigil verborgen (Android anonymisiert sie) – genutzt werden nur Anzahl,
 *   Quelle (`clientAudioSource`) und `isClientSilenced`. Vigil nimmt nie auf (kein `RECORD_AUDIO`) – jede Aufnahme ist
 *   fremd. System- und Hotword-Aufnahmen (`HOTWORD`, privilegierte Quellen) meldet Android Apps nicht.
 * * **Sperre:** als [Signalleser] am Verteiler (vor den Wächtern angemeldet): Bildschirm aus beginnt die Sperrphase
 *   (sie endet mit dem Entsperren bzw. bei Bildschirm an und offenem Gerät); bei der Anmeldung liest die Wache
 *   `isInteractive`/`isDeviceLocked` (Beginn dann unbekannt).
 *
 * Jede Änderung reiht – **1 s entprellt** ([ENTPRELLUNG_MS]) und nur bei ausgeschaltetem Bildschirm oder offener
 * Sperrphase – das Signal [Signal.SENSOR] ein; den Vergleich macht der Wächter (`kern/waechter/SensorWaechter`) auf
 * dem Strang. Die nächste Schwelle (3 s, 15 s, 2 min) merkt der Wächter über [vormerken] als **einmaligen**
 * Zeitgeber vor (der früheste Termin gewinnt). Gespeichert wird hier nur im Speicher, nie ein Inhalt.
 *
 * **I-1 (Feature-Test 1, 1.1.1): Bereitschaft der Kamera.** Die ersten Kamera-Rückrufe (der Ist je Kamera) stellt
 * Android erst **nach** `registerAvailabilityCallback` über den Hauptfaden zu – der Lauf, der die Wache anmeldet, sah
 * bisher immer „Kamera frei“: im Erstlauf wäre eine schon belegte Kamera nicht Teil der Grundlinie, nach einem
 * Prozess-Neustart endete eine offene Kamera-Sitzung vorzeitig. Jetzt ist die Kamera erst [Sensorbelegung.bereit],
 * wenn jede Kamera aus `cameraIdList` (bei der Anmeldung, ohne Recht) ihren ersten Rückruf hatte – ohne lesbare Liste
 * nach [KAMERA_FENSTER_MS], spätestens nach [KAMERA_HOECHSTENS_MS]; der Nachlauf kommt als einmaliger Zeitgeber. Das
 * Mikrofon liest seinen Ist synchron (`getActiveRecordingConfigurations`) und ist sofort bereit.
 *
 * **Lebensdauer:** wie die Rufumleitungswache Teil der Dienste des Prozesses (den hält der Prozessanker am Leben);
 * angemeldet beim ersten Wächterlauf (Betriebsstart-Schritt „Wächter“; [stand] → [sicherstellen]). [abmelden] meldet
 * beide Rückrufe ab und vergisst den Stand; ein neues [sicherstellen] beginnt mit einer frischen Grundlinie (kein
 * Leck: je Art höchstens ein Rückruf angemeldet).
 *
 * @param signal reiht das Signal ein (`Verteiler.einreihen`); von jedem Faden.
 * @param planen führt die Aufgabe nach `ms` aus (Hauptfaden-`Handler`; das Signal geht ohnehin über den Strang).
 */
class Sensorwache(
    context: Context,
    private val signal: (Systemereignis) -> Unit,
    private val planen: (ms: Long, aufgabe: () -> Unit) -> Unit = { ms, a ->
        Handler(Looper.getMainLooper()).postDelayed(a, ms)
    },
) : Signalleser {
    private val app: Context = context.applicationContext
    private var kameraRueckruf: CameraManager.AvailabilityCallback? = null
    private var audioRueckruf: AudioManager.AudioRecordingCallback? = null
    private val generation = AtomicLong()

    /** Zeitpunkt (`elapsedRealtime`) des frühesten vorgemerkten Signals ([vormerken]). */
    private val vorgemerkt = AtomicLong(Long.MAX_VALUE)

    /** Belegte Kameras (IDs) und die Kameras, deren erster Rückruf schon kam (Grundlinie). */
    private val belegteKameras = LinkedHashSet<String>()
    private val gesehen = HashSet<String>()
    private val ausrichtung = HashMap<String, Aufnahmequelle>()
    private var kamera: Sensorbelegung? = null

    /** I-1: Kameras laut `cameraIdList` bei der Anmeldung (`null` = nicht lesbar), Anmeldezeit, Bereitschaft. */
    private var kamerasErwartet: Set<String>? = null
    private var kameraAngemeldetLaufMs = 0L
    private var kameraBereitSeit = false
    private var kameraBereitGeliefert = false
    private var anmeldung = 0L

    private var aufnahmen: List<AudioRecordingConfiguration> = emptyList()
    private var mikrofon: Sensorbelegung? = null

    private var phaseSeit: Long? = null
    private var phaseBekannt = true
    private var ausSeit: Long? = null
    private var ausBekannt = true

    /** Beide Rückrufe angemeldet? */
    val angemeldet: Boolean @Synchronized get() = kameraRueckruf != null && audioRueckruf != null

    /**
     * Anmelden, was noch nicht angemeldet ist (idempotent); auf dem Strang. `false` = mindestens ein Rückruf nicht
     * angemeldet (der Wächter meldet dann einen Ausfall). Wirft nicht.
     */
    @Synchronized
    fun sicherstellen(): Boolean {
        val jetzt = SystemClock.elapsedRealtime()
        if (kameraRueckruf == null && audioRueckruf == null) sperreLesen(jetzt)
        if (kameraRueckruf == null) kameraAnmelden(jetzt)
        if (audioRueckruf == null) mikrofonAnmelden(jetzt)
        return angemeldet
    }

    /** Beide Rückrufe abmelden und den Stand vergessen (Debug, Tests); ein neues [sicherstellen] beginnt neu. */
    @Synchronized
    fun abmelden() {
        val cm = app.getSystemService(CameraManager::class.java)
        val am = app.getSystemService(AudioManager::class.java)
        kameraRueckruf?.let { cb -> runCatching { cm?.unregisterAvailabilityCallback(cb) } }
        audioRueckruf?.let { cb -> runCatching { am?.unregisterAudioRecordingCallback(cb) } }
        kameraRueckruf = null
        audioRueckruf = null
        belegteKameras.clear()
        gesehen.clear()
        kamerasErwartet = null
        anmeldung++
        aufnahmen = emptyList()
        kamera = null
        mikrofon = null
        generation.incrementAndGet()
    }

    /**
     * Der Stand für den Leser (auf dem Strang; meldet bei Bedarf erst an). [gesperrt] und [bildschirmAus] sind die
     * frisch gelesenen Werte: gesperrt ohne bekannte Phase ⇒ Phase ab jetzt (Beginn unbekannt); Bildschirm an und offen
     * ⇒ keine Phase. Belegung `null` = nicht angemeldet (nicht lesbar).
     */
    @Synchronized
    fun stand(gesperrt: Boolean?, bildschirmAus: Boolean?): Sensorlage {
        sicherstellen()
        val jetzt = SystemClock.elapsedRealtime()
        if (bildschirmAus == false && gesperrt == false) phaseSeit = null
        if (gesperrt == true && phaseSeit == null) {
            phaseSeit = jetzt
            phaseBekannt = false
        }
        if (bildschirmAus == true && ausSeit == null) {
            ausSeit = jetzt
            ausBekannt = false
        }
        if (bildschirmAus == false) ausSeit = null
        // Etiketten erst hier (Strang): getCameraCharacteristics nie aus einem Rückruf heraus.
        val quellen = belegteKameras.map(::etikett).distinct().sorted()
        val bereit = kameraBereit(jetzt)
        if (bereit) kameraBereitGeliefert = true
        return Sensorlage(
            kamera = kamera?.copy(quellen = quellen, bereit = bereit),
            mikrofon = mikrofon,
            gesperrt = gesperrt,
            bildschirmAus = bildschirmAus,
            phaseSeitLaufMs = phaseSeit,
            phaseBekannt = phaseBekannt,
            ausSeitLaufMs = ausSeit,
            ausBekannt = ausBekannt,
        )
    }

    /**
     * Die nächste Schwelle vormerken: nach [ms] das Signal [Signal.SENSOR] (einmaliger Zeitgeber, kein Takt). Der
     * früheste Termin gewinnt – ein schon früher vorgemerkter Lauf merkt die nächste Schwelle selbst neu vor; ein
     * zusätzlicher Lauf ist harmlos. Von jedem Faden.
     */
    fun vormerken(ms: Long) {
        val jetzt = SystemClock.elapsedRealtime()
        val ziel = jetzt + ms
        if (vorgemerkt.get() in jetzt..ziel) return
        vorgemerkt.set(ziel)
        runCatching {
            planen(ms) {
                vorgemerkt.compareAndSet(ziel, Long.MAX_VALUE)
                signal(Systemereignis(Signal.SENSOR, System.currentTimeMillis(), SystemClock.elapsedRealtime()))
            }
        }
    }

    /** Bildschirm aus/an und Entsperren (der Verteiler ruft auf dem Strang, vor dem Wächterbereich). */
    @Synchronized
    override fun empfangen(e: Systemereignis) {
        when (e.signal) {
            Signal.BILDSCHIRM_AUS -> {
                ausSeit = e.laufMs
                ausBekannt = true
                if (phaseSeit == null) {
                    phaseSeit = e.laufMs
                    phaseBekannt = true
                }
            }
            Signal.BILDSCHIRM_AN -> {
                ausSeit = null
                // Kurz aus und wieder an, ohne dass gesperrt wurde (Sperrverzögerung): keine Sperrphase.
                if (geraetGesperrt() == false) phaseSeit = null
            }
            Signal.ENTSPERRT -> {
                ausSeit = null
                phaseSeit = null
            }
            else -> Unit
        }
    }

    /** Debug/Log: angemeldet, belegte Kameras, Aufnahmen, Sperrphase. */
    @Synchronized
    override fun toString(): String = "Sensorwache(angemeldet=$angemeldet, kameraBereit=$kameraBereitSeit, " +
        "erwartet=${kamerasErwartet?.sorted()}, kameras=${gesehen.sorted()}, " +
        "belegt=$belegteKameras, aufnahmen=${aufnahmen.map { quelle(it.clientAudioSource) to it.isClientSilenced }}, " +
        "kamera=$kamera, mikrofon=$mikrofon, phaseSeit=$phaseSeit/$phaseBekannt, ausSeit=$ausSeit/$ausBekannt)"

    private fun sperreLesen(jetzt: Long) {
        val aus = runCatching { app.getSystemService(PowerManager::class.java)?.isInteractive }.getOrNull()?.not()
        if (aus == true && ausSeit == null) {
            ausSeit = jetzt
            ausBekannt = false
        }
        if (geraetGesperrt() == true && phaseSeit == null) {
            phaseSeit = jetzt
            phaseBekannt = false
        }
    }

    private fun geraetGesperrt(): Boolean? =
        runCatching { app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked }.getOrNull()

    private fun kameraAnmelden(jetzt: Long) {
        val cm = app.getSystemService(CameraManager::class.java) ?: return
        val cb = object : CameraManager.AvailabilityCallback() {
            override fun onCameraUnavailable(cameraId: String) = kameraWechsel(cameraId, belegt = true)

            override fun onCameraAvailable(cameraId: String) = kameraWechsel(cameraId, belegt = false)
        }
        kamera = Sensorbelegung(false, jetzt, bekannt = false)
        // I-1: welche Kameras einen ersten Rückruf schulden (ohne Recht lesbar; nicht lesbar ⇒ nur das Zeitfenster).
        kamerasErwartet = runCatching { cm.cameraIdList.toSet() }.getOrNull()
        kameraAngemeldetLaufMs = jetzt
        kameraBereitSeit = false
        kameraBereitGeliefert = false
        // Rückrufe über den Hauptfaden-Handler: Android stellt sie dann außerhalb seiner eigenen Sperre zu (mit
        // `Runnable::run` liefen sie unter ihr, während der Strang diese Wache hält – Verklemmungsgefahr).
        runCatching { cm.registerAvailabilityCallback(cb, Handler(Looper.getMainLooper())) }
            .onSuccess {
                kameraRueckruf = cb
                nachlaufPlanen(++anmeldung)
            }
            .onFailure {
                kamera = null
                Log.w(TAG, "Kamera anmelden: ${it.javaClass.simpleName}")
            }
    }

    private fun mikrofonAnmelden(jetzt: Long) {
        val am = app.getSystemService(AudioManager::class.java) ?: return
        val cb = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) =
                aufnahmeWechsel(configs.orEmpty().toList())
        }
        runCatching {
            am.registerAudioRecordingCallback(cb, Handler(Looper.getMainLooper()))
            audioRueckruf = cb
            // Der Ist bei der Anmeldung ist Grundlinie: Beginn unbekannt (ab jetzt), kein Übergang.
            aufnahmen = am.activeRecordingConfigurations.orEmpty().toList()
            mikrofon = mikrofonbelegung(jetzt, bekannt = false)
        }.onFailure {
            mikrofon = null
            Log.w(TAG, "Mikrofon anmelden: ${it.javaClass.simpleName}")
        }
    }

    /**
     * I-1: die Kamera ist bereit, sobald jede erwartete Kamera ihren ersten Rückruf hatte; ohne lesbare Liste nach
     * [KAMERA_FENSTER_MS], spätestens nach [KAMERA_HOECHSTENS_MS]. Einmal bereit, bleibt es bis zur nächsten Anmeldung.
     */
    private fun kameraBereit(jetzt: Long): Boolean {
        if (kameraBereitSeit || kameraRueckruf == null) return true
        val seit = jetzt - kameraAngemeldetLaufMs
        val vollstaendig = kamerasErwartet?.let { gesehen.containsAll(it) }
        kameraBereitSeit = seit >= KAMERA_HOECHSTENS_MS || vollstaendig == true ||
            (vollstaendig == null && seit >= KAMERA_FENSTER_MS)
        return kameraBereitSeit
    }

    /** I-1: der einmalige Nachlauf nach Fenster und Obergrenze, solange noch kein Lauf eine bereite Kamera bekam. */
    private fun nachlaufPlanen(nr: Long) {
        listOf(KAMERA_FENSTER_MS, KAMERA_HOECHSTENS_MS).forEach { ms ->
            runCatching { planen(ms + NACHLAUF_ZUGABE_MS) { nachlauf(nr) } }
        }
    }

    private fun nachlauf(nr: Long) {
        if (!nachlaufNoetig(nr)) return
        signal(Systemereignis(Signal.SENSOR, System.currentTimeMillis(), SystemClock.elapsedRealtime()))
    }

    @Synchronized
    private fun nachlaufNoetig(nr: Long): Boolean = nr == anmeldung && kameraRueckruf != null && !kameraBereitGeliefert

    /** Rückruf einer Kamera (Hauptfaden). Der erste je ID ist der Ist-Zustand (Grundlinie, kein Übergang). */
    @Synchronized
    private fun kameraWechsel(id: String, belegt: Boolean) {
        val jetzt = SystemClock.elapsedRealtime()
        val vorher = belegteKameras.isNotEmpty()
        val erster = gesehen.add(id)
        if (belegt) belegteKameras += id else belegteKameras -= id
        val nachher = belegteKameras.isNotEmpty()
        val alt = kamera
        kamera = when {
            vorher == nachher -> alt
            // Grundlinie: eine schon bei der Anmeldung belegte Kamera zählt ab der Anmeldung.
            erster && alt?.bekannt == false -> alt.copy(belegt = nachher)
            else -> Sensorbelegung(nachher, jetzt, bekannt = true)
        }
        if (vorher != nachher) melden()
    }

    /** Rückruf der Aufnahmen (Hauptfaden): Wechsel belegt/frei ⇒ neuer Beginn; sonst nur Quellen und stumm. */
    @Synchronized
    private fun aufnahmeWechsel(neu: List<AudioRecordingConfiguration>) {
        val vorher = aufnahmen.isNotEmpty()
        aufnahmen = neu
        val jetzt = SystemClock.elapsedRealtime()
        val alt = mikrofon
        mikrofon = if (alt != null && vorher == neu.isNotEmpty()) {
            mikrofonbelegung(alt.seitLaufMs, alt.bekannt)
        } else {
            mikrofonbelegung(jetzt, bekannt = true)
        }
        melden()
    }

    private fun mikrofonbelegung(seit: Long, bekannt: Boolean): Sensorbelegung = Sensorbelegung(
        belegt = aufnahmen.isNotEmpty(),
        seitLaufMs = seit,
        bekannt = bekannt,
        quellen = aufnahmen.map { quelle(it.clientAudioSource) }.distinct().sorted(),
        stumm = aufnahmen.isNotEmpty() && aufnahmen.all { it.isClientSilenced },
    )

    /** Etikett einer Kamera aus `LENS_FACING` (ohne Recht lesbar; je ID einmal gelesen, auf dem Strang). */
    private fun etikett(id: String): Aufnahmequelle = ausrichtung.getOrPut(id) {
        val richtung = runCatching {
            app.getSystemService(CameraManager::class.java)?.getCameraCharacteristics(id)
                ?.get(CameraCharacteristics.LENS_FACING)
        }.getOrNull()
        when (richtung) {
            CameraCharacteristics.LENS_FACING_BACK -> Aufnahmequelle.RUECKKAMERA
            CameraCharacteristics.LENS_FACING_FRONT -> Aufnahmequelle.FRONTKAMERA
            CameraCharacteristics.LENS_FACING_EXTERNAL -> Aufnahmequelle.EXTERNE_KAMERA
            else -> Aufnahmequelle.KAMERA
        }
    }

    /** Entprellt und nur, wenn es zählen kann (Bildschirm aus oder Sperrphase offen): das Signal nach Ruhe. */
    private fun melden() {
        if (phaseSeit == null && ausSeit == null) return
        val g = generation.incrementAndGet()
        runCatching {
            planen(ENTPRELLUNG_MS) {
                val e = Systemereignis(Signal.SENSOR, System.currentTimeMillis(), SystemClock.elapsedRealtime())
                if (generation.get() == g) signal(e)
            }
        }
    }

    companion object {
        /** Ruhezeit vor dem Signal: mehrere Rückrufe (mehrere Kameras, Start einer Aufnahme) ergeben einen Lauf. */
        const val ENTPRELLUNG_MS: Long = 1_000L

        /** I-1: ohne lesbare Kamera-Liste gilt die Kamera so lange nach der Anmeldung als noch nicht bereit. */
        const val KAMERA_FENSTER_MS: Long = 1_000L

        /** I-1: so lange wartet ein Lauf höchstens auf die ersten Kamera-Rückrufe. */
        const val KAMERA_HOECHSTENS_MS: Long = 5_000L

        /** I-1: Zugabe auf die Nachlauf-Zeitgeber. */
        const val NACHLAUF_ZUGABE_MS: Long = 500L
        private const val TAG = "VigilSensor"

        /** `AudioRecordingConfiguration.getClientAudioSource()` → lesbares Etikett (nie die rohe Zahl). */
        fun quelle(q: Int): Aufnahmequelle = when (q) {
            MediaRecorder.AudioSource.DEFAULT -> Aufnahmequelle.STANDARD
            MediaRecorder.AudioSource.MIC -> Aufnahmequelle.MIKROFON
            MediaRecorder.AudioSource.CAMCORDER -> Aufnahmequelle.VIDEOAUFNAHME
            MediaRecorder.AudioSource.VOICE_RECOGNITION -> Aufnahmequelle.SPRACHERKENNUNG
            MediaRecorder.AudioSource.VOICE_COMMUNICATION -> Aufnahmequelle.SPRACHKOMMUNIKATION
            MediaRecorder.AudioSource.UNPROCESSED -> Aufnahmequelle.UNBEARBEITET
            MediaRecorder.AudioSource.VOICE_PERFORMANCE -> Aufnahmequelle.LIVEAUFNAHME
            MediaRecorder.AudioSource.VOICE_CALL, MediaRecorder.AudioSource.VOICE_UPLINK,
            MediaRecorder.AudioSource.VOICE_DOWNLINK,
            -> Aufnahmequelle.ANRUFTON
            else -> Aufnahmequelle.ANDERE
        }
    }
}
