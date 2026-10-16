package de.ble1st.vigil.daten.export

import de.ble1st.vigil.daten.protokoll.JsonlProtokollDatei
import de.ble1st.vigil.kern.protokoll.Exportformat
import de.ble1st.vigil.kern.protokoll.Exportsignatur
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.ProtokollSchluessel
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Ergebnis eines Exports.
 *
 * @property zeilen Protokollzeilen im Export; [bisN] Laufnummer der letzten lesbaren (`null` = keine).
 * @property archive archivierte Ketten (E-38/E-45) im Export.
 * @property signiert die Signatur rechnete (sonst `signatur = null`, E-38-Lage).
 */
data class Exportbericht(
    val zeilen: Int,
    val bytes: Long,
    val bisN: Long?,
    val archive: Int,
    val signiert: Boolean,
    val manifestSha256: String,
)

/**
 * **Signierter Export** (M6 Dl. 2, Plan §4.6; ersetzt den einfachen Export aus M3, E-46): Protokoll, Kopf,
 * Lagebericht und die archivierten Ketten (E-38/E-45) mit Manifest und Signatur (E-45: ECDSA statt HMAC,
 * [Exportformat]) als ZIP in ein vom Nutzer gewähltes SAF-Ziel. Protokoll und Kopf werden unter der Sperre der
 * Protokolldatei gelesen, damit Zeile und Kopf zueinander passen. Die Einführung nutzt denselben Exporteur.
 * **N13:** [beleg] liefert `schluessel.json` ([Schluesselbeleg]: öffentlicher Schlüssel + Attestierungskette);
 * `null` ⇒ die Datei fehlt (wie vor N13).
 */
class Exporteur(
    private val datei: JsonlProtokollDatei,
    private val schluessel: ProtokollSchluessel,
    private val beleg: () -> ByteArray? = { null },
) {
    fun schreiben(ziel: OutputStream, lagebericht: ByteArray?, wandMs: Long): Result<Exportbericht> = runCatching {
        val (zeilen, kopf) = datei.rohdaten()
        val inhalt = linkedMapOf(Exportformat.PROTOKOLL to zeilen)
        if (kopf != null) inhalt[Exportformat.KOPF] = kopf
        if (lagebericht != null) inhalt[Exportformat.LAGE] = lagebericht
        // N13: öffentlicher Schlüssel + Attestierungskette (für die PC-Prüfung), im Manifest wie jede Datei.
        runCatching(beleg).getOrNull()?.let { inhalt[Schluesselbeleg.DATEI] = it }
        datei.archive().forEach { f -> inhalt[Exportformat.archivname(f.name)] = f.readBytes() }
        val alle = Exportformat.zusammenstellen(inhalt, wandMs, schluessel)
        ZipOutputStream(ziel).use { zip ->
            alle.forEach { (name, b) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(b)
                zip.closeEntry()
            }
        }
        val signatur = Exportformat.json.decodeFromString(
            Exportsignatur.serializer(),
            String(alle.getValue(Exportformat.SIGNATUR), Charsets.UTF_8),
        )
        val text = String(zeilen, Charsets.UTF_8).split('\n').filter { it.isNotEmpty() }
        Exportbericht(
            zeilen = text.size,
            bytes = zeilen.size.toLong(),
            bisN = text.asReversed().firstNotNullOfOrNull(Kette::lesen)?.n,
            archive = inhalt.keys.count { it.startsWith(Exportformat.ARCHIV) && it.endsWith(".jsonl") },
            signiert = signatur.signatur != null,
            manifestSha256 = signatur.manifestSha256,
        )
    }
}

/**
 * Liest eine Exportdatei (ZIP) **nur zum Prüfen** (E-7: kein Import) in den Speicher: höchstens [HOECHST_DATEIEN]
 * Dateien und [HOECHST_BYTES] entpackt (Schutz vor ZIP-Bomben), keine Ordner, keine doppelten Namen. Geschrieben wird
 * nichts.
 */
object Exportleser {
    private const val MIB = 1024L * 1024
    const val HOECHST_BYTES: Long = 32L * MIB
    const val HOECHST_DATEIEN: Int = 256
    private const val PUFFER = 8192

    fun lesen(quelle: InputStream): Result<Map<String, ByteArray>> = runCatching {
        val dateien = LinkedHashMap<String, ByteArray>()
        var gesamt = 0L
        ZipInputStream(quelle).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                require(!e.isDirectory && e.name !in dateien) { "Ordner oder doppelte Datei im Export: ${e.name}" }
                require(dateien.size < HOECHST_DATEIEN) { "zu viele Dateien im Export" }
                val aus = java.io.ByteArrayOutputStream()
                val puffer = ByteArray(PUFFER)
                while (true) {
                    val n = zip.read(puffer)
                    if (n < 0) break
                    gesamt += n
                    require(gesamt <= HOECHST_BYTES) { "Export zu groß (über ${HOECHST_BYTES / MIB} MiB)" }
                    aus.write(puffer, 0, n)
                }
                dateien[e.name] = aus.toByteArray()
            }
        }
        require(dateien.isNotEmpty()) { "keine ZIP-Datei oder leer" }
        dateien
    }
}
