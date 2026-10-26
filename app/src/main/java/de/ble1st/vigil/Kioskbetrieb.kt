package de.ble1st.vigil

import android.content.Context
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.kern.aenderung.Kioskfortsetzung
import de.ble1st.vigil.kern.automatik.Kiosk
import de.ble1st.vigil.kern.automatik.Wachhund
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser

/**
 * **Kiosk-Betrieb** (M6, Inventur #46–#48) über die [Dienste]: Kiosk-Bildschirm zeigen, nach Neustart bzw.
 * Dienststart fortsetzen, Austritt ohne Nachweis, Wachhund. Die Regeln stehen in `kern/automatik/Kiosk` und
 * `kern/aenderung/Kioskpfad`; hier nur Verdrahtung. Auf dem Strang aufrufen (außer [zeigen]).
 */
class Kioskbetrieb(private val d: Dienste, private val app: Context) {
    /** Den Kiosk-Bildschirm zeigen (Reaktion, Kachel, Boot, Austritt) – er heftet in `onResume` an. */
    fun zeigen() = app.startActivity(KioskActivity.intent(app))

    /**
     * S-03: [zeigen] **und** abwarten, ob der Kiosk-Bildschirm wirklich in `onResume` kommt. `startActivity` aus dem
     * Hintergrund wirft bei einer Blockade (Background Activity Launch) keine Ausnahme – „keine Exception“ ist also
     * kein Erfolg. `false` = nicht bestätigt (blockiert, oder das Gerät ist gesperrt/aus und die Activity läuft erst
     * nach dem Entsperren); der Aufrufer sagt das ehrlich, meldet aber keinen Ausfall (kein Fehlalarm im Schlaf).
     * Blockiert bis zu [BESTAETIGUNG_MS] – nur auf dem Strang aufrufen.
     */
    fun zeigenBestaetigt(): Boolean {
        val zaehler = fortsetzungen
        zeigen()
        val ende = SystemClock.elapsedRealtime() + BESTAETIGUNG_MS
        while (!sichtbar && fortsetzungen == zaehler && SystemClock.elapsedRealtime() < ende) {
            Thread.sleep(POLL_MS)
        }
        return sichtbar || fortsetzungen != zaehler
    }

    /**
     * #48 / Dienststart / #47: Kiosk laut Zustand aktiv ⇒ Prüfstelle Kiosk-Boot, Freigabe/Restriktionen/Startbildschirm
     * nachziehen und den Kiosk-Bildschirm zeigen; ohne prüfbaren Ausstieg gelöst (Warden E-06) – Ausfall-Meldung.
     */
    fun fortsetzen(anlass: String): String = when (val f = d.aenderungen.kiosk.fortsetzen(d.fakten, anlass)) {
        Kioskfortsetzung.Aus -> "Kiosk aus"
        is Kioskfortsetzung.Aufgeraeumt -> aufgeraeumtMeldung(f.fehler)
        is Kioskfortsetzung.Unlesbar -> f.grund.also { d.gesundheit.ausfall(Waechter.KIOSK, it) }
        is Kioskfortsetzung.Geloest -> {
            d.gesundheit.ausfall(Waechter.KIOSK, "Kiosk nach $anlass gelöst: ${f.grund}")
            // T-B1: der Lock Task ist gelöst, die Fläche liegt noch vorn – sie schließt sich bei „frei“.
            KioskActivity.flaecheSchliessen()
            "gelöst: ${f.grund}"
        }
        is Kioskfortsetzung.Fortgesetzt -> {
            val gezeigt = runCatching { zeigenBestaetigt() }.getOrDefault(false)
            if (f.fehler.isEmpty()) d.gesundheit.erfolg(Waechter.KIOSK)
            "fortgesetzt (${f.strenge}${if (f.fehler.isEmpty()) "" else ", nicht wirksam ${f.fehler}"})" +
                if (gezeigt) ", Kiosk-Bildschirm gezeigt" else ", Kiosk-Bildschirm nicht bestätigt"
        }
    }

    /**
     * K-03: Kiosk aus, aber der Startbildschirm-Alias noch aktiv (Home führte in die sich schließende Fläche) ⇒
     * aufräumen. `true` = der Alias wurde zurückgenommen (ein Home-Druck erreicht wieder den Launcher), sonst `false`
     * (nichts zu tun oder nicht wirksam – Letzteres als Ausfall gemeldet). Auf dem Strang aufrufen.
     */
    fun startbildschirmAufraeumen(): Boolean {
        val fehler = d.aenderungen.kiosk.startbildschirmAufraeumen("Kiosk-Bildschirm") ?: return false
        if (fehler.isNotEmpty()) d.gesundheit.ausfall(Waechter.KIOSK, aufgeraeumtMeldung(fehler))
        return fehler.isEmpty()
    }

    /**
     * K-02: Der Kiosk-Zustand blieb auch nach den Wiederholungen unlesbar – die Fläche bleibt offen (fail-closed, nie
     * `finish()` wegen eines Lesefehlers); hier nur die Ausfall-Meldung. Auf dem Strang aufrufen.
     */
    fun zustandUnlesbar(): String =
        "Kiosk-Zustand nicht lesbar – Kiosk-Bildschirm bleibt offen".also { d.gesundheit.ausfall(Waechter.KIOSK, it) }

    /**
     * **T-B1 (1.1.7):** Der Kiosk ist beendet, aber Android meldet auch nach den Wiederholungen ([Kioskschluss]) noch
     * einen Lock Task – die Fläche bleibt offen (nie ein gesperrtes Gerät ohne Kiosk-Fläche); hier der Ausfall. Auf dem
     * Strang aufrufen.
     */
    fun sperreNichtGeloest() {
        d.gesundheit.ausfall(Waechter.KIOSK, "Lock Task nach dem Beenden nicht gelöst – Kiosk-Bildschirm bleibt offen")
    }

    private fun aufgeraeumtMeldung(fehler: List<String>): String =
        if (fehler.isEmpty()) {
            "Kiosk aus, verwaisten Startbildschirm-Alias aufgeräumt"
        } else {
            "Kiosk aus, Alias nicht aufgeräumt $fehler"
        }

    /**
     * `onLockTaskModeExiting` (#46): Kiosk laut Zustand aktiv und **nicht** über den Pfad mit Nachweis beendet ⇒ sofort
     * wieder zeigen/anheften und eine WARNUNG (Ausfall-Befund, Kanal `warnungen`). **K-02:** Zustand unlesbar ⇒
     * ebenfalls wieder zeigen (fail-closed: ein Lesefehler lockert den Kiosk nicht) – die Fläche heftet nur an,
     * solange Android Vigil das Anheften erlaubt (Freigabeliste steht), und bleibt sonst offen; zusätzlich Ausfall.
     */
    fun austritt(): String {
        val beendet = d.aenderungen.kiosk.austrittQuittieren()
        return when (Kiosk.nachAustritt(d.daten.kiosk.lesen(), beendet)) {
            Kiosk.Austritt.NICHTS -> "Kiosk regulär beendet"
            Kiosk.Austritt.UNLESBAR -> {
                d.gesundheit.ausfall(Waechter.KIOSK, "Zustand nicht lesbar – Kiosk-Bildschirm wieder gezeigt")
                runCatching { zeigen() }
                "Zustand nicht lesbar, wieder gezeigt"
            }
            Kiosk.Austritt.WIEDER_ANHEFTEN -> {
                befund(Befundart.AUSFALL, "Kiosk ohne Nachweis verlassen – sofort wieder angeheftet")
                runCatching { zeigen() }
                "wieder angeheftet"
            }
        }
    }

    /**
     * #47 Wachhund: jede Bindung des Prozessankers zählt; 3 in 60 s im selben Boot ⇒ bei aktivem Kiosk Ausfall-Meldung
     * (WARNUNG) und Reparatur (fortsetzen), sonst nur eine Zustandszeile. Ohne neue Ereignisart. **Beobachtung
     * Feature-Test 3 (1.1.3):** bei ausgeschaltetem Kiosk stand dort „Wachhund: 3 Prozessstarts in 60 s“ – auf der
     * Kiosk-Seite las sich das wie eine Auslösung. Die Zeile sagt jetzt, dass nichts ausgelöst wurde ([NUR_INFO]); drei
     * Prozessstarts binnen einer Minute bleiben als Hinweis sichtbar (etwa schnelle Installationen oder ein Absturz).
     * **K-06:** Löst er bei aktivem Kiosk im selben Boot zum [Wachhund.ESKALATION]. Mal aus, ist es eine
     * Absturzschleife – die Reparatur würde sie nur verstärken: der Kiosk wird kontrolliert gelöst (Lock Task frei,
     * Alias aus, Zustand aus) und gemeldet.
     */
    fun wachhund(): String {
        val stand = d.daten.kiosk.lesen().getOrNull() ?: return "Kiosk-Zustand nicht lesbar"
        val boot = d.zustand.boot()
        val w = Wachhund.auswerten(stand, boot, d.uhr.laufMs())
        // N15: ein Schreibfehler der Wachhund-Marke wird gemeldet (sonst läuft die 3-in-60-s-Erkennung ungesehen).
        d.daten.kiosk.schreiben(
            stand.copy(wachhundBoot = boot, wachhundLaufMs = w.marken, wachhundAusloesungen = w.ausloesungen),
        ).onFailure { Log.w(TAG, "Wachhund-Marke nicht schreibbar: ${it.message.orEmpty()}") }
        val text = "Wachhund: ${Wachhund.SCHWELLE} Prozessstarts in 60 s"
        return when {
            !w.ausgeloest -> "Wachhund: ${w.marken.size} Prozessstart(s) in 60 s"
            stand.aktiv && w.eskaliert -> absturzschleife("$text, ${w.ausloesungen}. Auslösung im Boot")
            stand.aktiv -> {
                d.gesundheit.ausfall(Waechter.KIOSK, "$text bei aktivem Kiosk")
                "$text bei aktivem Kiosk – ${fortsetzen("Wachhund")}"
            }
            else -> "$text$NUR_INFO".also { befund(Befundart.ZUSTAND, it) }
        }
    }

    /** K-06: Kiosk lösen und melden (Ausfall-Befund = Benachrichtigung über die Wächter-Gesundheit). */
    private fun absturzschleife(grund: String): String {
        val ergebnis = d.aenderungen.kiosk.absturzschleifeLoesen(d.fakten, grund)
        val text = when (ergebnis) {
            is Kioskfortsetzung.Geloest -> "Kiosk nach Absturzschleife gelöst: ${ergebnis.grund}"
            is Kioskfortsetzung.Unlesbar -> "Absturzschleife erkannt, aber ${ergebnis.grund}"
            else -> "Absturzschleife erkannt, Kiosk war schon aus"
        }
        d.gesundheit.ausfall(Waechter.KIOSK, text)
        // T-B1: eine noch lebende Fläche schließt sich erst bei „frei“ (Lock Task über sie gelöst oder Notausgang).
        if (ergebnis is Kioskfortsetzung.Geloest) KioskActivity.flaecheSchliessen()
        return text
    }

    /** Die Kiosk-Signale am Verteiler (auf dem Strang). */
    val leser: Signalleser = Signalleser { e ->
        when (e.signal) {
            Signal.SPERRMODUS_AUS -> Log.i(TAG, "Kiosk-Austritt: ${austritt()}")
            Signal.ANKER_GEBUNDEN -> Log.i(TAG, wachhund())
            else -> Unit
        }
    }

    private fun befund(art: Befundart, text: String) =
        d.ereignisse.befund(Waechterbefund(Waechter.KIOSK.titel, art, text, d.uhr.wandMs(), d.uhr.laufMs()))

    companion object {
        private const val TAG = "Vigil"

        /** Zusatz der Wachhund-Zeile bei ausgeschaltetem Kiosk (neutral: keine Auslösung, keine Reparatur). */
        const val NUR_INFO = " bei ausgeschaltetem Kiosk – nur zur Information, nichts ausgelöst"
        private const val BESTAETIGUNG_MS = 2_000L
        private const val POLL_MS = 100L

        /** S-03: Ist die [KioskActivity] gerade im Vordergrund (`onResume` bis `onPause`)? */
        @Volatile
        private var sichtbar = false

        /** S-03: Zähler der `onResume` der [KioskActivity] in diesem Prozess. */
        @Volatile
        private var fortsetzungen = 0

        /** Von der [KioskActivity] (Hauptfaden): `true` in `onResume`, `false` in `onPause`. */
        fun sichtbarGesetzt(an: Boolean) {
            sichtbar = an
            if (an) fortsetzungen += 1
        }
    }
}
