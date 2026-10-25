package de.ble1st.vigil.debug

import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.waechter.Aufnahmequelle
import de.ble1st.vigil.kern.waechter.Sensor
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Sensorbelegung
import de.ble1st.vigil.kern.waechter.Sensorlage
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.waechter.SensorLeser

/**
 * **Nur Debug-Build – F-Kamera/Mikrofon bei Sperre (1.1.0)**: der **echte** Auslöser am Emulator ist die Test-APK
 * `testapk-lauscher.apk` (Vordergrunddienst mit `AudioRecord` bzw. Camera2); für Lagen, die dort nicht oder nur langsam
 * entstehen (Anruf, stummgeschaltet, Bildschirm an bei Sperre, 2 min), täuschen diese Befehle Rückrufe und Lage für
 * **einen** Lauf vor. Über den [WaechterDebugReceiver], auf dem Strang:
 *
 * * `sensor_sperre_test --es sensor kamera|mikrofon --ez an <b> [--ez bildschirm_aus <b>] [--ez gesperrt <b>]
 *   [--ez anruf <b>] [--ez stumm <b>] [--ei sekunden <s>] [--ez neu true]` – der **echte** Wächter mit einer
 *   synthetischen Lage: der Sensor belegt seit `sekunden` (Standard Kamera 5, Mikrofon 20), gesperrt und Bildschirm aus
 *   seit ebenso lange (Standard je `true`), Anruf/stumm wie angegeben (sonst wie gelesen), der andere Sensor wie
 *   gelesen. Ohne `neu` setzt der Lauf die gespeicherte Sperrphase und Sitzung fort (wie nach einem Prozess-Neustart:
 *   der früheste Beginn gilt) – so meldet ein zweiter Aufruf mit `--ei sekunden 150` die Steigerung auf GEFAHR; `neu`
 *   beginnt eine neue Phase. `--ez an false` beendet die Sitzung, `--ez gesperrt false` die Phase (Zustandszeile mit
 *   Dauer). Ereignis, Benachrichtigung, Protokoll und Grundlinie sind echt; der nächste normale Lauf liest wieder den
 *   echten Stand;
 * * `sensor_sperre_lesen [--ez neu true]` – Wache (angemeldet, belegte Kameras, Aufnahmen, Sperrphase), Lage des
 *   Lesers, Grundlinie und Wochenzeile; mit `neu` vorher ab- und wieder anmelden (Lecktest: je Art ein Rückruf).
 */
internal class SensorDebugBefehle(private val context: Context, private val d: Dienste) {
    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "sensor_sperre_test" -> test(i)
            "sensor_sperre_lesen" -> lesen(i.getBooleanExtra("neu", false))
        }
    }

    private fun waechter(): SensorWaechter =
        checkNotNull(d.waechter.lauf(Waechter.SENSOR_BEI_SPERRE) as? SensorWaechter) { "nicht verdrahtet" }

    private fun schalter(i: Intent, name: String): Boolean? =
        if (i.hasExtra(name)) i.getBooleanExtra(name, false) else null

    private fun sensor(i: Intent): Sensor = when (i.getStringExtra("sensor")?.lowercase()) {
        null, "mikrofon" -> Sensor.MIKROFON
        "kamera" -> Sensor.KAMERA
        else -> error("--es sensor kamera|mikrofon")
    }

    private fun test(i: Intent) {
        val sensor = sensor(i)
        val jetzt = d.uhr.laufMs()
        val sek = i.getIntExtra("sekunden", if (sensor == Sensor.KAMERA) KAMERA_S else MIKROFON_S).toLong()
        val an = i.getBooleanExtra("an", true)
        val lage = lage(i, sensor, an, jetzt - sek * MS, jetzt)
        val b = waechter().pruefen(lage)
        Log.i(
            TAG,
            "sensor_sperre_test ${sensor.name} an=$an sekunden=$sek gesperrt=${lage.gesperrt} " +
                "bildschirm_aus=${lage.bildschirmAus} anruf=${lage.anruf} stumm=${lage.mikrofonStumm} " +
                "neu=${lage.phaseBekannt}: ${b.text} ereignisse=${b.ereignisse} ausfall=${b.ausfall ?: "-"}",
        )
    }

    /** Die vorgetäuschte Lage: [sensor] belegt seit [seit] (bzw. frei), Sperre/Bildschirm/Anruf/stumm wie angegeben. */
    private fun lage(i: Intent, sensor: Sensor, an: Boolean, seit: Long, jetzt: Long): Sensorlage {
        val quelle = if (sensor == Sensor.KAMERA) Aufnahmequelle.RUECKKAMERA else Aufnahmequelle.MIKROFON
        val belegung = if (an) Sensorbelegung(true, seit, bekannt = false, quellen = listOf(quelle)) else
            Sensorbelegung(false, jetzt)
        val gesperrt = schalter(i, "gesperrt") ?: true
        val aus = schalter(i, "bildschirm_aus") ?: true
        val neu = i.getBooleanExtra("neu", false)
        val echt = SensorLeser(context, d.sensoren::stand).lesen() ?: Sensorlage(null, null, null, null, null)
        val frei = Sensorbelegung(false, jetzt, bekannt = false)
        return echt.copy(
            kamera = if (sensor == Sensor.KAMERA) belegung else echt.kamera ?: frei,
            mikrofon = if (sensor == Sensor.MIKROFON) belegung else echt.mikrofon ?: frei,
            gesperrt = gesperrt,
            bildschirmAus = aus,
            phaseSeitLaufMs = seit.takeIf { gesperrt },
            phaseBekannt = neu,
            ausSeitLaufMs = seit.takeIf { aus },
            ausBekannt = neu,
            anruf = schalter(i, "anruf") ?: echt.anruf,
            mikrofonStumm = schalter(i, "stumm") ?: echt.mikrofonStumm,
        )
    }

    private fun lesen(neu: Boolean) {
        if (neu) {
            d.sensoren.abmelden()
            Log.i(TAG, "sensor_sperre_lesen: abgemeldet, neu angemeldet=${d.sensoren.sicherstellen()}")
        }
        val lage = SensorLeser(context, d.sensoren::stand).lesen()
        val g = d.daten.grundlinien.lesen().von(Waechter.SENSOR_BEI_SPERRE)
        Log.i(
            TAG,
            "sensor_sperre_lesen: ${d.sensoren}; lage=${lage ?: "nicht lesbar"}; grundlinie=${g?.namen}; " +
                "woche=${SensorWaechter.wochenzeile(g, d.uhr.wandMs()) ?: "-"}",
        )
    }

    companion object {
        private const val TAG = "VigilDebug"
        private const val MS = 1_000L
        private const val KAMERA_S = 5
        private const val MIKROFON_S = 20

        val BEFEHLE: Set<String> = setOf("sensor_sperre_test", "sensor_sperre_lesen")
    }
}
