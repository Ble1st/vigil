package de.ble1st.vigil.daten.export

import de.ble1st.vigil.daten.protokoll.JsonlProtokollDatei
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Ergebnis eines Exports: Zahl der Protokollzeilen und Größe der Rohdaten. */
data class Exportbericht(val zeilen: Int, val bytes: Long)

/**
 * **Einfacher Export** (E-46, M3): Protokolldatei und Kettenkopf unverändert als ZIP (`protokoll.jsonl`,
 * `kopf.json`) in ein vom Nutzer gewähltes SAF-Ziel. Ohne Signatur und ohne Lagebericht – der signierte Export mit
 * Prüfung am Gerät folgt in M6 (`ExportPruefen`). Die Rohdaten werden unter der Sperre der Protokolldatei gelesen,
 * damit Zeile und Kopf zueinander passen.
 */
class Exporteur(private val datei: JsonlProtokollDatei) {
    fun schreiben(ziel: OutputStream): Result<Exportbericht> = runCatching {
        val (zeilen, kopf) = datei.rohdaten()
        ZipOutputStream(ziel).use { zip ->
            zip.putNextEntry(ZipEntry(JsonlProtokollDatei.DATEI))
            zip.write(zeilen)
            zip.closeEntry()
            if (kopf != null) {
                zip.putNextEntry(ZipEntry(JsonlProtokollDatei.KOPF))
                zip.write(kopf)
                zip.closeEntry()
            }
        }
        Exportbericht(zeilen.count { it == ZEILENENDE }, zeilen.size.toLong())
    }

    private companion object {
        const val ZEILENENDE: Byte = '\n'.code.toByte()
    }
}
