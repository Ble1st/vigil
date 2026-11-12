package de.ble1st.vigil

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * **SA-08 (Sicherheitsaudit 11.11.2026, 1.1.16): eine vom Nutzer gewählte Datei außerhalb des Strangs lesen.**
 *
 * Update-Prüfung (M7) und Export-Prüfung (M6) lasen die über den Dateiauswahl-Dialog (SAF, `content://`) gewählte
 * Datei bis 1.1.15 **auf dem einen Strang** – dort laufen auch alle Wächter, Automaten und Empfänger, seriell. Ein
 * langsamer oder böswilliger Dokumentenanbieter (jede App kann sich im Auswahl-Dialog als Anbieter zeigen) hielt mit
 * einem hängenden `read` so den ganzen Betrieb an. Jetzt kopiert [kopie] die Datei zuerst auf einem IO-Faden in eine
 * private Zwischendatei (`noBackupFilesDir/eingang`, [ordner]) – höchstens `max + 1` Bytes (die Regel dahinter erkennt
 * „zu groß“ weiter selbst) und mit einer Frist ([FRIST_MS]): danach wird der Strom geschlossen, was ein hängendes
 * `read` eines Pipe-Anbieters beendet. Erst die fertige lokale Kopie geht auf den Strang (schnell, ohne Fremdcode).
 * Die Aufgabe auf dem Strang übernimmt die Zwischendatei (Update: Umbenennen in die Ablage) bzw. löscht sie (Export).
 *
 * Grenze: hängt schon das Öffnen beim Anbieter, wartet nur die Seite (der Strang läuft weiter).
 */
internal object Dateieingang {
    /** Höchstdauer des Kopierens (2 min); ein Update ist höchstens 100 MiB, lokal in Sekunden gelesen. */
    const val FRIST_MS: Long = 120_000L

    private const val PUFFER = 64 * 1024
    private const val SEKUNDE_MS = 1_000L
    private const val TAG = "VigilDateieingang"

    /**
     * Kopiert [oeffnen] nach `ordner/name` (IO-Faden, Obergrenze `max + 1`, Frist [frist]); `null` = nicht lesbar oder
     * Frist abgelaufen. **Fehlertestlauf 12.11.2026:** die Kopie gehört danach dem Aufrufer – er übergibt sie der
     * Aufgabe auf dem Strang, die sie übernimmt bzw. löscht. Bis dahin löschte ein `finally` sie schon, wenn die Seite
     * verlassen wurde, während die Aufgabe noch wartete; die las dann eine fehlende Datei.
     */
    suspend fun kopie(
        ordner: File,
        name: String,
        max: Long,
        oeffnen: () -> InputStream?,
        frist: Long = FRIST_MS
    ): File? =
        kopieren(File(ordner, name), max, oeffnen, frist)

    private suspend fun kopieren(ziel: File, max: Long, oeffnen: () -> InputStream?, frist: Long): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                ziel.parentFile?.mkdirs()
                ziel.delete()
            }
            val strom = runCatching(oeffnen).getOrNull() ?: return@withContext null
            val abgelaufen = AtomicBoolean(false)
            // Fehlertestlauf 12.11.2026: die Wache hängt nicht am Aufrufer (NonCancellable) – wird die Seite
            // verlassen, liefe ein hängendes read sonst ohne Frist weiter und hielte Faden und Dateideskriptor.
            val wache = launch(NonCancellable) {
                delay(frist)
                abgelaufen.set(true)
                // Schließen beendet ein hängendes read (ParcelFileDescriptor-Pipe des Anbieters).
                runCatching { strom.close() }
            }
            val ok = runCatching { strom.use { schreiben(it, ziel, max) } }.isSuccess
            wache.cancel()
            when {
                abgelaufen.get() -> null.also { Log.w(TAG, "Datei: Frist ${frist / SEKUNDE_MS} s abgelaufen") }
                !ok -> null.also { Log.w(TAG, "Datei: nicht lesbar") }
                else -> ziel
            }.also { if (it == null) runCatching { ziel.delete() } }
        }

    /** Höchstens `max + 1` Bytes: genug, damit die Prüfung dahinter „zu groß“ erkennt. */
    private fun schreiben(ein: InputStream, ziel: File, max: Long) {
        ziel.outputStream().use { aus ->
            val puffer = ByteArray(PUFFER)
            var gesamt = 0L
            var n = ein.read(puffer)
            while (n >= 0 && gesamt <= max) {
                val nimm = minOf(n.toLong(), max + 1 - gesamt).toInt()
                aus.write(puffer, 0, nimm)
                gesamt += nimm
                n = if (gesamt > max) -1 else ein.read(puffer)
            }
        }
    }
}
