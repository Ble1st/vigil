package de.ble1st.vigil

import android.content.res.Configuration
import android.os.Looper
import de.ble1st.vigil.laufzeit.Laufzeit
import de.ble1st.vigil.laufzeit.LaufzeitAnwendung
import de.ble1st.vigil.laufzeit.Sitzungsende
import de.ble1st.vigil.laufzeit.anker.Direktstart
import de.ble1st.vigil.laufzeit.kachel.KachelWirt
import de.ble1st.vigil.laufzeit.kachel.Kachelbedienung
import de.ble1st.vigil.laufzeit.melder.Kanaele
import de.ble1st.vigil.laufzeit.takt.FristWirt
import de.ble1st.vigil.laufzeit.takt.Fristlauf
import de.ble1st.vigil.laufzeit.takt.Fristtakte

/**
 * Prozesswurzel. **`onCreate` verdrahtet nur** (M5-Gesamttest Befund 2, M6-D1 Befund 3): Die [Dienste] (Dateien,
 * Keystore, Zufall, Protokoll) entstehen beim ersten Gebrauch – im Normalfall als erste Aufgabe auf dem einen Strang,
 * nie auf dem Hauptfaden während `handleBindApplication`. Danach reiht `Dienste.starten` die Startroutine ein
 * (Protokollkette prüfen, Prüfstellen-Selbsttest; bis er bestanden ist, keine Verschärfung am Gerät). Seit M3 meldet
 * sie das Sitzungsende an (`FrischePin.verfallen`), seit M4 stellt sie die `Laufzeit` bereit. WorkManager startet
 * erst auf dem Strang (`LaufzeitAnwendung`, kein Default-Initializer).
 */
class VigilApplication : LaufzeitAnwendung(), KachelWirt, FristWirt {
    private val bau: Lazy<Dienste> = lazy {
        bauImHauptfaden = Looper.myLooper() == Looper.getMainLooper()
        Dienste(this, strang)
    }

    /**
     * Leihnutzer: läuft dieser Prozess in einem Nebennutzer (Vigil dort nur Profile Owner)? Dann gibt es keine [Dienste]
     * – nur [Nebennutzer] (Grundschutz, Kacheln nicht verfügbar, Seite „Das ist ein Leihnutzer“).
     */
    val nebennutzer: Boolean by lazy { Nebennutzer.erkennen(this) }

    private val leih: Nebennutzer by lazy { Nebennutzer(this, strang) }

    /** Alle Dienste des Prozesses; der erste Zugriff baut sie (Activities greifen erst nach dem Start zu). */
    val dienste: Dienste get() = bau.value

    /** Test/Debug: wurden die Dienste auf dem Hauptfaden gebaut? `null` = noch nicht gebaut. */
    @Volatile
    var bauImHauptfaden: Boolean? = null
        private set

    /** Die Kacheln in `:laufzeit` erreichen die Dienste nur über diese Schnittstelle (M3 Dl. 3). */
    override val kacheln: Kachelbedienung by lazy { if (nebennutzer) leih.kacheln else Kacheldienst(dienste, this) }

    /** Prozessanker, Device-Admin-Empfänger, Boot-Empfänger und Worker erreichen die Laufzeit hierüber (M4). */
    override val laufzeit: Laufzeit get() = if (nebennutzer) leih.laufzeit else dienste.laufzeit

    /** Leihnutzer: im Nebennutzer kein Betrieb (Boot-Abgleich, Takte, Alarme entfallen). */
    override val betrieb: Boolean get() = !nebennutzer

    /** F1: Rücknahme befristeter Lockerungen für den `FristArbeit`-Worker (erst nach dem Bau der Dienste). */
    override val fristlauf: Fristlauf get() = dienste.fristlauf

    /**
     * D-1: nach einem Sprachwechsel (App-Sprache oder System) die Kanäle neu benennen – Android behält sonst Name und
     * Beschreibung aus der Sprache des ersten Anlegens. Auf dem Strang (Binder-Aufruf, nie auf dem Hauptfaden).
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        strang.einreihen { Kanaele.anlegen(this) }
    }

    override fun onCreate() {
        super.onCreate()
        // N14 B-1: startet Android den Prozess im Direktstart (Policy-Engine-Rückruf vor der Entsperrung), entsteht
        // nichts aus dem CE-Speicher – der Start folgt bei ACTION_USER_UNLOCKED.
        Direktstart.nachEntsperren(this, ::starten)
    }

    private fun starten() {
        // V-M3-06: Display aus oder Hintergrund beendet jede Frische – eine Sitzung ist nie Nachweis. Ohne gebaute
        // Dienste gibt es noch keinen Nachweis, der verfallen könnte.
        Sitzungsende { if (bau.isInitialized()) dienste.frischePin.verfallen() }.anmelden(this)
        // Leihnutzer: nur der Grundschutz, kein Betriebsstart (kein Protokoll, kein Soll, keine Fristen).
        if (nebennutzer) {
            strang.einreihen { leih.einrichten("Prozessstart") }
            return
        }
        // V-B1 (1.1.9): bei aktivem Kiosk die Kiosk-Fläche sofort zeigen – auf dem Kiosk-Lesefaden, nicht hinter der
        // Start-Arbeit des Strangs (sie heftet in onResume selbst an, auch das ohne den Strang).
        Kiosklesefaden.vorlauf(this)
        strang.einreihen {
            dienste.startenAufStrang()
            // F1: offene Fristen überleben den Prozess – die verzögerte Arbeit auf den nächsten Termin setzen.
            dienste.fristlauf.naechsterTerminMs()?.let { Fristtakte.planen(this, it) }
        }
    }
}
