package de.ble1st.vigil.debug

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.automatik.Startschleife
import de.ble1st.vigil.kern.automatik.Wachhund
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Nachweisquelle
import de.ble1st.vigil.kern.ports.FaktenQuelle

/**
 * **Nur Debug-Build – Kiosk (M6 Dl. 1)** über `AutomatikDebugReceiver` (`${U}`):
 * * `kiosk_test --ez ein true --es strenge STRENG|STANDARD|SCHNELL [--es herkunft OBERFLAECHE|KACHEL|REAKTION]
 *   [--ez bestaetigen true] [--es simulation NUR_PIN|KEINER] [--es fremd <paket>]` – `Auftrag.Kiosk(ein)` durch den
 *   **echten** Pfad (L2 mit echten Fakten; `simulation` nimmt Auswege nur **weg**, wie Warden `AuswegSimulation`);
 *   ausgeführt ⇒ Kiosk-Bildschirm. `--ez ein false` = `Kiosk(aus)` mit **simulierter PIN** (nur Debug).
 * * `kiosk_test --ez ein false [--es simulation PIN|CODE|BIOMETRIE]` – Beenden mit simuliertem Nachweis der Quelle
 *   (BIOMETRIE ⇒ E-89 `VERWEIGERT … Nachweisquelle nicht zulässig`).
 * * `kiosk_notruf_bestaetigen [--ez zuruecknehmen true]` – L2C setzen/zurücknehmen **ohne PIN** (nur Debug).
 * * `kiosk_austritt_simulieren` – derselbe Weg wie `onLockTaskModeExiting` (`Kioskbetrieb.austritt`).
 * * `wachhund_test [--ei anzahl 3]` – n Prozessanker-Bindungen jetzt (#47, `Dienste.wachhund`).
 * * `startschleife_test [--ei anzahl 10]` – **U-B1 (1.1.8):** n neue Instanzen der Kiosk-Fläche jetzt melden
 *   (`Kioskbetrieb.flaecheGestartet`, wie `KioskActivity.onCreate`); ab [Startschleife.SCHWELLE] binnen
 *   [Startschleife.FENSTER_MS] löst der Notausgang den Kiosk („Kiosk nach Startschleife gelöst: …“). Die echte Schleife
 *   gibt es nach der Korrektur nicht mehr – nur so ist die Bremse am Emulator prüfbar.
 * * `kiosk_stand` – Zustand, Lock-Task-Lage, Besitzliste `kiosk`, `lockTaskModeState`, Startbildschirm-Alias, das
 *   Paket der Notruf-Wahl in der Freigabeliste (U-B2).
 */
class KioskDebugBefehle(private val app: Context, private val d: Dienste) {
    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "kiosk_test" -> if (i.getBooleanExtra("ein", true)) ein(i) else aus(i.getStringExtra("simulation"))
            "kiosk_notruf_bestaetigen" -> notruf(i.getBooleanExtra("zuruecknehmen", false))
            "kiosk_austritt_simulieren" -> Log.i(TAG, "kiosk_austritt_simulieren: ${d.kiosk.austritt()}")
            "wachhund_test" -> repeat(i.getIntExtra("anzahl", Wachhund.SCHWELLE).coerceIn(1, MAX)) { n ->
                Log.i(TAG, "wachhund_test ${n + 1}: ${d.kiosk.wachhund()}")
            }
            "startschleife_test" -> {
                val n = i.getIntExtra("anzahl", Startschleife.SCHWELLE).coerceIn(1, MAX_STARTS)
                repeat(n) { d.kiosk.flaecheGestartet(SystemClock.elapsedRealtime()) }
                Log.i(TAG, "startschleife_test $n: gemeldet (Notausgang folgt auf dem Strang, falls ausgelöst)")
            }
            "kiosk_stand" -> Unit
        }
        stand()
    }

    private fun ein(i: Intent) {
        val strenge = KioskStrenge.valueOf(i.getStringExtra("strenge") ?: KioskStrenge.STANDARD.name)
        val herkunft = Herkunft.valueOf(i.getStringExtra("herkunft") ?: Herkunft.OBERFLAECHE.name)
        val a = Auftrag.Kiosk(true, strenge, herkunft, i.getStringExtra("fremd"))
        val fakten = simulation(i.getStringExtra("simulation"))
        var freigabe = Freigabe.KEINE
        var r = d.aenderungen.ausfuehren(a, freigabe, fakten)
        Log.i(TAG, "kiosk_test ein $strenge $herkunft versuch=1: ${text(r)}")
        if (r is Ergebnis.BrauchtBestaetigung && i.getBooleanExtra("bestaetigen", false)) {
            freigabe = Freigabe(bestaetigt = r.urteil.codes.toSet(), wort = r.urteil.wort)
            r = d.aenderungen.ausfuehren(a, freigabe, fakten)
            Log.i(TAG, "kiosk_test ein $strenge $herkunft versuch=2 (bestätigt): ${text(r)}")
        }
        if (r is Ergebnis.Ausgefuehrt) d.kiosk.zeigen()
    }

    /** M6-D2 Befund 4: `--es simulation BIOMETRIE` simuliert einen Biometrie-Nachweis (E-89 ⇒ verweigert). */
    private fun aus(simulation: String?) {
        val quelle = when (simulation) {
            null, "PIN" -> Nachweisquelle.PIN
            "BIOMETRIE" -> Nachweisquelle.BIOMETRIE
            "CODE" -> Nachweisquelle.CODE
            else -> error("--es simulation PIN|CODE|BIOMETRIE")
        }
        val a = Auftrag.Kiosk.beenden()
        var r = d.aenderungen.ausfuehren(a, Freigabe.KEINE, d.fakten)
        Log.i(TAG, "kiosk_test aus versuch=1: ${text(r)}")
        if (r is Ergebnis.BrauchtFrischePin) {
            d.frischePin.bestaetigt(quelle)
            r = d.aenderungen.ausfuehren(a, Freigabe(nachweis = d.frischePin.nachweis(r.ids, a)), d.fakten)
            Log.i(TAG, "kiosk_test aus versuch=2 (Nachweis $quelle simuliert): ${text(r)}")
        }
        // Der Kiosk-Bildschirm sieht „aus“ und schließt sich (und löst einen noch hängenden Lock Task).
        if (r is Ergebnis.Ausgefuehrt) d.kiosk.zeigen()
    }

    private fun notruf(zuruecknehmen: Boolean) {
        val s = d.daten.kiosk.lesen().getOrThrow()
        val neu = if (zuruecknehmen) {
            s.copy(notrufSdk = null, notrufWandMs = null)
        } else {
            s.copy(notrufSdk = LockTask.androidVersion(), notrufWandMs = d.uhr.wandMs())
        }
        val r = d.daten.kiosk.schreiben(neu)
        Log.i(TAG, "kiosk_notruf_bestaetigen (Debug, ohne PIN) zuruecknehmen=$zuruecknehmen: $r")
    }

    /** Warden `AuswegSimulation`: nimmt Auswege nur weg (nie hinzu). */
    private fun simulation(name: String?): FaktenQuelle = when (name) {
        null -> d.fakten
        "NUR_PIN" -> angepasst { it.copy(codesUebrig = 0, biometrieKlasse3 = false, displaysperre = false) }
        "KEINER" -> angepasst {
            it.copy(pinGesetzt = false, codesUebrig = 0, biometrieKlasse3 = false, displaysperre = false)
        }
        else -> error("--es simulation NUR_PIN|KEINER")
    }

    private fun angepasst(f: (Fakten) -> Fakten) = FaktenQuelle { f(d.fakten.fakten()) }

    private fun stand() {
        val modus = runCatching { app.getSystemService(ActivityManager::class.java).lockTaskModeState }.getOrNull()
        Log.i(
            TAG,
            "kiosk_stand: ${d.daten.kiosk.lesen().getOrElse { "unlesbar (${it.javaClass.simpleName})" }} " +
                "lage=${d.aenderungen.kiosk.lage()} lockTaskModeState=$modus " +
                "besitz=${d.daten.besitz.liste(Besitzer.KIOSK).getOrNull()} android=${LockTask.androidVersion()} " +
                "startbildschirm=${LockTask.startbildschirmAn(app)} notrufWahl=${LockTask.notrufPaket(app)}",
        )
    }

    private fun text(r: Ergebnis): String = when (r) {
        is Ergebnis.Ausgefuehrt -> if (r.abbruch == null) "AUSGEFUEHRT" else "TEILABBRUCH ${r.abbruch}"
        is Ergebnis.Verweigert -> "VERWEIGERT grund=${r.grund} codes=${r.codes}"
        is Ergebnis.BrauchtFrischePin -> "BRAUCHT_FRISCHE_PIN"
        is Ergebnis.BrauchtBestaetigung -> "BRAUCHT_BESTAETIGUNG codes=${r.urteil.codes}"
        is Ergebnis.Abgebrochen -> "ABGEBROCHEN grund=${r.grund}"
    }

    companion object {
        val BEFEHLE: Set<String> = setOf(
            "kiosk_test", "kiosk_notruf_bestaetigen", "kiosk_austritt_simulieren", "wachhund_test",
            "startschleife_test", "kiosk_stand",
        )
        private const val TAG = "VigilDebug"
        private const val MAX = 10
        private const val MAX_STARTS = 50
    }
}
