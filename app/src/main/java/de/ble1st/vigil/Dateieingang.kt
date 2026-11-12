package de.ble1st.vigil

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Eine lokale Kopie aus [Dateieingang]: die Datei, ihre Größe und ihr SHA-256 (hex, groß – wie
 * `Updateablage.hex`), beim Kopieren außerhalb des Strangs mitgerechnet.
 */
internal class Eingang(val datei: File, val groesse: Long, val sha256: String)

/**
 * **SA-08 (Sicherheitsaudit 11.11.2026, 1.1.16): eine vom Nutzer gewählte Datei außerhalb des Strangs lesen.**
 *
 * Update-Prüfung (M7) und Export-Prüfung (M6) lasen die über den Dateiauswahl-Dialog (SAF, `content://`) gewählte
 * Datei bis 1.1.15 **auf dem einen Strang** – dort laufen auch alle Wächter, Automaten und Empfänger, seriell. Ein
 * langsamer oder böswilliger Dokumentenanbieter (jede App kann sich im Auswahl-Dialog als Anbieter zeigen) hielt mit
 * einem hängenden `read` so den ganzen Betrieb an. Jetzt kopiert [kopie] die Datei zuerst auf einem IO-Faden in eine
 * private Zwischendatei unter [ordner] (`noBackupFilesDir/eingang`) – höchstens `max + 1` Bytes (die Regel dahinter
 * erkennt „zu groß“ weiter selbst), SHA-256 nebenbei, mit einer Frist ([FRIST_MS]): danach wird der Strom
 * geschlossen, was ein hängendes `read` eines Pipe-Anbieters beendet. Erst die fertige lokale Kopie geht auf den
 * Strang (ohne Fremdcode, ohne zweites Lesen); die Aufgabe dort übernimmt sie (Update: Umbenennen in die Ablage) bzw.
 * löscht sie (Export).
 *
 * **Fehlertestläufe 12.11.2026:** die Wache hängt nicht am Aufrufer (`NonCancellable`); jede Kopie hat einen eigenen
 * Namen (zwei Versuche kurz nacheinander löschen sich nicht gegenseitig die Datei); wird der Aufrufer abgebrochen,
 * wird die Kopie gelöscht; Reste (Prozessende mitten im Kopieren) räumt [aufraeumen] beim Start und vor jeder neuen
 * Kopie weg.
 *
 * Grenze: hängt schon das Öffnen beim Anbieter, wartet nur die Seite (der Strang läuft weiter).
 */
internal object Dateieingang {
    /** Höchstdauer des Kopierens (2 min); ein Update ist höchstens 100 MiB, lokal in Sekunden gelesen. */
    const val FRIST_MS: Long = 120_000L

    /** Älter als das ist eine Zwischendatei ein Rest (keine Kopie dauert länger als die Frist). */
    private const val REST_MS: Long = 2 * FRIST_MS

    private const val ENDUNG = ".teil"
    private const val PUFFER = 64 * 1024
    private const val SEKUNDE_MS = 1_000L
    private const val TAG = "VigilDateieingang"

    /**
     * Kopiert [oeffnen] in eine neue Zwischendatei `ordner/<praefix>….teil` (IO-Faden, Obergrenze `max + 1`, Frist
     * [frist]); `null` = nicht lesbar oder Frist abgelaufen. Die Kopie gehört danach dem Aufrufer – er übergibt sie der
     * Aufgabe auf dem Strang, die sie übernimmt bzw. löscht. Wird der Aufrufer abgebrochen, ist sie schon gelöscht.
     */
    suspend fun kopie(
        ordner: File,
        praefix: String,
        max: Long,
        oeffnen: () -> InputStream?,
        frist: Long = FRIST_MS,
    ): Eingang? {
        var ziel: File? = null
        return try {
            withContext(Dispatchers.IO) {
                aufraeumen(ordner, nurAlte = true)
                ordner.mkdirs()
                File.createTempFile(praefix, ENDUNG, ordner).also { ziel = it }
                    .let { kopieren(it, max, oeffnen, frist) }
            }
        } catch (e: CancellationException) {
            ziel?.let { runCatching { it.delete() } }
            throw e
        }
    }

    /**
     * Zwischendateien unter [ordner] löschen – alle (Prozessstart: es läuft keine Kopie) bzw. nur Reste älter als
     * [REST_MS] ([nurAlte], vor jeder neuen Kopie). Wirft nie.
     */
    fun aufraeumen(ordner: File, nurAlte: Boolean = false) {
        val grenze = System.currentTimeMillis() - REST_MS
        ordner.listFiles { f -> f.isFile && f.name.endsWith(ENDUNG) }?.forEach { f ->
            if (!nurAlte || f.lastModified() < grenze) runCatching { f.delete() }
        }
    }

    private suspend fun kopieren(ziel: File, max: Long, oeffnen: () -> InputStream?, frist: Long): Eingang? =
        withContext(Dispatchers.IO) {
            val strom = runCatching(oeffnen).getOrNull()
            if (strom == null) {
                runCatching { ziel.delete() }
                return@withContext null
            }
            val abgelaufen = AtomicBoolean(false)
            // Die Wache hängt nicht am Aufrufer (NonCancellable) – wird die Seite verlassen, liefe ein hängendes read
            // sonst ohne Frist weiter und hielte Faden und Dateideskriptor.
            val wache = launch(NonCancellable) {
                delay(frist)
                abgelaufen.set(true)
                // Schließen beendet ein hängendes read (ParcelFileDescriptor-Pipe des Anbieters).
                runCatching { strom.close() }
            }
            val ergebnis = runCatching { strom.use { schreiben(it, ziel, max) } }.getOrNull()
            wache.cancel()
            when {
                abgelaufen.get() -> null.also { Log.w(TAG, "Datei: Frist ${frist / SEKUNDE_MS} s abgelaufen") }
                ergebnis == null -> null.also { Log.w(TAG, "Datei: nicht lesbar") }
                else -> ergebnis
            }.also { if (it == null) runCatching { ziel.delete() } }
        }

    /** Höchstens `max + 1` Bytes (genug, damit die Prüfung dahinter „zu groß“ erkennt), SHA-256 nebenbei. */
    private fun schreiben(ein: InputStream, ziel: File, max: Long): Eingang {
        val digest = MessageDigest.getInstance("SHA-256")
        var gesamt = 0L
        ziel.outputStream().use { aus ->
            val puffer = ByteArray(PUFFER)
            var n = ein.read(puffer)
            while (n >= 0 && gesamt <= max) {
                val nimm = minOf(n.toLong(), max + 1 - gesamt).toInt()
                aus.write(puffer, 0, nimm)
                digest.update(puffer, 0, nimm)
                gesamt += nimm
                n = if (gesamt > max) -1 else ein.read(puffer)
            }
        }
        return Eingang(ziel, gesamt, digest.digest().joinToString("") { "%02X".format(it) })
    }
}
