package de.ble1st.vigil.laufzeit.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.LaufzeitWirt
import de.ble1st.vigil.laufzeit.takt.Takte

/**
 * Ein Schritt des Boot-Abgleichs: [ausfuehren] liefert einen kurzen Ergebnistext oder wirft. [protokollieren]: das
 * Ergebnis steht zusätzlich als Zustandszeile im Protokoll (M4-Dl.-2-Befund 5: Vor-Neustart-Sicherheitsprotokoll).
 */
class Bootschritt(
    val name: String,
    val protokollieren: Boolean = false,
    val ausfuehren: (anlass: String) -> String,
)

/**
 * Ein Schritt ist **fachlich** gescheitert (Ausfall des Soll-Abgleichs, Selbstschutz nicht nachgezogen): als
 * Ausnahme geworfen, zählt er im [Bootabgleich] als gescheiterter Schritt (Zustandszeile, Wächter-Gesundheit
 * „Ausfall“). Die [message] ist der Grund im Klartext und steht ohne Klassennamen in Protokoll und Gesundheit.
 */
class Schrittausfall(message: String) : Exception(message)

/** Ergebnis je Schritt (Debug, Tests). */
data class Schrittausgang(val name: String, val ergebnis: Result<String>)

/**
 * **Boot-Abgleich #49** (Plan §5.4; Warden `receiver/BootReconciliationReceiver.kt`, 11 Schritte): alle [schritte]
 * nacheinander auf dem Strang, **jeder einzeln abgesichert** – scheitert einer, steht eine Protokollzeile (Zustand
 * mit Schritt und Ausnahme) und die Wächter-Gesundheit meldet „Boot-Abgleich: Ausfall“ (einmal je Ausfall); der
 * nächste Schritt läuft trotzdem. Am Ende eine Zusammenfassung im Protokoll.
 */
class Bootabgleich(
    private val schritte: List<Bootschritt>,
    private val gesundheit: Gesundheit,
    private val befund: (Waechterbefund) -> Unit,
    private val uhr: Uhr,
) {
    fun laufen(anlass: String): List<Schrittausgang> {
        val ausgaenge = schritte.map { s ->
            Schrittausgang(s.name, runCatching { s.ausfuehren(anlass) }).also { a ->
                // Befund 5: jedes Schrittergebnis auch im Logcat; ausgewählte zusätzlich im Protokoll.
                runCatching {
                    Log.i(TAG, "Boot-Schritt ${a.name}: ${a.ergebnis.getOrElse { "gescheitert (${grund(it)})" }}")
                }
                a.ergebnis.getOrNull()?.takeIf { s.protokollieren }?.let { befund(zeile("${a.name}: $it")) }
            }
        }
        val gescheitert = ausgaenge.filter { it.ergebnis.isFailure }
        gescheitert.forEach { a ->
            befund(zeile("Schritt „${a.name}“ gescheitert: ${grund(a.ergebnis.exceptionOrNull())}"))
        }
        if (gescheitert.isEmpty()) {
            gesundheit.erfolg(Waechter.BOOT_ABGLEICH)
        } else {
            gesundheit.ausfall(Waechter.BOOT_ABGLEICH, "Schritte gescheitert: ${gescheitert.joinToString { it.name }}")
        }
        befund(zeile("nach $anlass: ${ausgaenge.size} Schritte, davon ${gescheitert.size} gescheitert"))
        return ausgaenge
    }

    /** Grund eines gescheiterten Schritts: bei [Schrittausfall] nur der Text, sonst Klasse und Meldung. */
    private fun grund(e: Throwable?): String = when {
        e == null -> "unbekannt"
        e is Schrittausfall -> e.message.orEmpty()
        else -> "${e.javaClass.simpleName}${e.message?.let { " – $it" }.orEmpty()}"
    }

    private fun zeile(text: String) =
        Waechterbefund(Waechter.BOOT_ABGLEICH.titel, Befundart.ZUSTAND, text, uhr.wandMs(), uhr.laufMs())

    private companion object {
        const val TAG = "VigilTakt"
    }
}

/**
 * Empfänger für `BOOT_COMPLETED` und `MY_PACKAGE_REPLACED` (Plan §2.8): reiht **nur** die beschleunigte Boot-Arbeit
 * ein (WorkManager), keine Logik, kein Binder-Aufruf hier.
 */
class BootEmpfaenger : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val anlass = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> NEUSTART
            Intent.ACTION_MY_PACKAGE_REPLACED -> UPDATE
            else -> return
        }
        // WorkManager nie auf dem Hauptfaden starten (M5-Gesamttest Befund 2): auf dem Strang einreihen.
        val app = context.applicationContext
        // Leihnutzer: im Nebennutzer kein Boot-Abgleich (dort gibt es keinen Soll, Vigil ist nur Profile Owner).
        if ((app as? LaufzeitWirt)?.betrieb == false) return
        val ende = goAsync()
        val wirt = app as? LaufzeitWirt
        if (wirt != null) {
            wirt.strang.einreihen {
                runCatching { Takte.bootAbgleich(app, anlass) }
                ende.finish()
            }
        } else {
            // N12: auch der Fallback (Application ohne LaufzeitWirt) läuft nicht auf dem Hauptfaden.
            Thread({ runCatching { Takte.bootAbgleich(app, anlass) }.also { ende.finish() } }, "vigil-boot").start()
        }
    }

    companion object {
        const val NEUSTART: String = "Neustart"
        const val UPDATE: String = "App-Update"
    }
}
