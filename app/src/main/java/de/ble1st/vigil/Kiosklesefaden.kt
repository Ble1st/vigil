package de.ble1st.vigil

import android.content.Context
import android.util.Log
import de.ble1st.vigil.daten.DatenOrte
import de.ble1st.vigil.daten.speicher.KioskSpeicher
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.kern.automatik.Kioskstand
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * **V-B1 (Emulator-Feature-Test 9, 1.1.9): wie die Kiosk-Fläche ihren Zustand liest – nie hinter der Start-Arbeit.**
 * Bis 1.1.8 las die Fläche in `onResume` auf dem einen Strang. Nach einem Neustart steht dort aber die Start-Arbeit
 * (Protokollkette, Selbsttest, Betriebsstart mit Wächterlauf – am Emulator 9…25 s); kam das Lesen dahinter, galt der
 * Lock Task erst danach (Feature-Test 9: 3 von 6 Neustarts nach 20,5 / 21,9 / 25,3 s, `mLockTaskModeState=NONE`, und
 * `am start … Settings` kam 16 s lang nach vorn). Jetzt liest der [lesefaden] – ein eigener Faden, nie der Strang –,
 * und die Entscheidung kommt auf den [hauptfaden] zurück (dort ruft die Fläche `startLockTask()`, wie bisher die
 * einzige Stelle). Wie lange der Strang belegt ist, spielt keine Rolle mehr.
 *
 * **K-02 (fail-closed), jetzt ohne Wartezeit:** ein unlesbarer Zustand (`null`) wird bis zu [VERSUCHE]-mal mit
 * Backoff ([WARTE_MS], dann das Doppelte) wiederholt; schon nach dem **ersten** Fehlversuch entscheidet die Fläche
 * **vorläufig** ([entscheiden] mit `endgueltig = false`): anheften, falls Android es erlaubt (die Freigabeliste steht,
 * der Kiosk wurde also eingerichtet) – nie schließen, kein Ausfall. Endgültig (mit Ausfall, wenn es so bleibt) erst
 * nach dem letzten Versuch. Im Zweifel ist die Fläche so sofort gesperrt statt offen.
 */
class Kiosklesung(
    private val lesen: () -> Kioskstand?,
    private val lesefaden: (() -> Unit) -> Unit,
    private val hauptfaden: (Long, () -> Unit) -> Unit,
    private val entscheiden: (stand: Kioskstand?, endgueltig: Boolean) -> Unit,
) {
    fun beginnen() {
        versuch(0)
    }

    private fun versuch(n: Int): Unit = lesefaden {
        val stand = runCatching(lesen).getOrNull()
        hauptfaden(0L) {
            if (stand == null && n + 1 < VERSUCHE) {
                entscheiden(null, false)
                hauptfaden(WARTE_MS shl n) { versuch(n + 1) }
            } else {
                entscheiden(stand, true)
            }
        }
    }

    companion object {
        /** K-02: Leseversuche bei unlesbarem Zustand (Backoff 0,5 s, 1 s – insgesamt drei). */
        const val VERSUCHE: Int = 3

        /** K-02: erster Backoff. */
        const val WARTE_MS: Long = 500L

        /**
         * V-B1: Frist zwischen sichtbarer Fläche (Kiosk aktiv) und gesperrtem Lock Task – das Ziel der Korrektur und
         * die Grenze der Eigenschaftsprüfung (`FeatureTestNeunTest`); am Gerät gemessen im Feature-Test 10.
         */
        const val FRIST_MS: Long = 2_000L
    }
}

/**
 * **V-B1 (1.1.9): der Lesefaden des Kiosk-Zustands** – ein eigener Hintergrundfaden je Prozess, **nicht** der eine
 * Strang (Plan §2.8): auf ihm laufen keine Aufträge, Wächter oder Änderungen, nur das Lesen von `zustand/kiosk.json`
 * für die Kiosk-Fläche und den [vorlauf]. Geändert wird hier nichts (kein `Geraet.setzen`, keine DPM-Wirkung, kein
 * Schreiben); jede Wirkung bleibt beim Kioskpfad auf dem Strang bzw. bei `startLockTask()` der Fläche.
 */
object Kiosklesefaden {
    private const val TAG = "Vigil"

    /** Name des Fadens (Log, Tests). */
    const val NAME: String = "vigil-kiosk-lesen"

    private val faden: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, NAME).apply { isDaemon = true } }
    }

    /** [aufgabe] auf dem Lesefaden einreihen (der Reihe nach, ein Faden); kehrt sofort zurück. */
    fun einreihen(aufgabe: () -> Unit) {
        faden.execute {
            runCatching(aufgabe).onFailure { Log.w(TAG, "Kiosk-Lesefaden: ${it.javaClass.simpleName}") }
        }
    }

    /**
     * Den Kiosk-Zustand **nur lesen** – mit einer eigenen [KioskSpeicher]-Instanz auf dieselbe Datei wie
     * `Daten.kiosk` (atomar ersetzt: gelesen wird der alte oder der neue Inhalt, nie ein Gemisch), ohne die [Dienste]
     * (die beim Prozessstart noch im Bau sein können). `null` = unlesbar (K-02); keine Datei = Kiosk aus. Auf dem
     * Lesefaden aufrufen, nie auf dem Hauptfaden. Die Fläche läuft erst nach der Entsperrung (nicht
     * `directBootAware`), der CE-Speicher ist dann lesbar; vorher fiele das Lesen als unlesbar aus.
     */
    fun lesen(context: Context): Kioskstand? = runCatching {
        KioskSpeicher(DatenOrte.aus(context).kiosk).lesen().getOrThrow()
    }.getOrNull()

    /**
     * **Vorlauf beim Prozessstart** (`VigilApplication.starten`, also nach der Entsperrung, auch im Direktstart): ist
     * der Kiosk laut Zustand aktiv – oder der Zustand unlesbar, aber die Lock-Task-Freigabe steht (K-02) –, wird die
     * Kiosk-Fläche **sofort** gezeigt (`KioskActivity.zeigen`, bei aktivem Alias als Startbildschirm), nicht erst vom
     * Betriebsstart hinter der Start-Arbeit. So kommt sie auch dann gleich nach vorn, wenn beim Entsperren eine andere
     * Activity oben lag (Android zeigt den Startbildschirm dann nicht von selbst); sie heftet in `onResume` an. Der
     * Betriebsstart zeigt sie wie bisher noch einmal (`Kioskbetrieb.fortsetzen` – dieselbe Instanz, `onNewIntent`).
     *
     * **W-B1 (Emulator-Feature-Test 10, 1.1.10):** bis 1.1.9 genau ein Zeigen – überholte eine andere Activity den
     * Start der Fläche, blieb sie bis zum Betriebsstart (12…22 s) vorn. Jetzt stößt der Vorlauf die [Kioskwache] an:
     * bis der Lock Task gilt (Android setzt ihn seit 1.1.10 beim Start der Fläche selbst), zeigt sie die Fläche
     * begrenzt erneut.
     */
    fun vorlauf(app: Context): Unit = einreihen {
        val stand = lesen(app)
        if (stand?.aktiv == true || (stand == null && LockTask.erlaubt(app))) {
            val grund = stand?.let { "Kiosk aktiv (${it.strenge})" } ?: "Zustand unlesbar, Lock Task freigegeben"
            Log.i(TAG, "Kiosk-Vorlauf: $grund – Kiosk-Bildschirm sofort gezeigt")
            runCatching { KioskActivity.zeigen(app) }
                .onFailure { Log.w(TAG, "Kiosk-Vorlauf: ${it.javaClass.simpleName}") }
            Kioskwache.an(app, "Prozessstart", ebenGezeigt = true)
        }
    }
}
