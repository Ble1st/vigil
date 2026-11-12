package de.ble1st.vigil.daten.datei

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/**
 * Dauerhaftes Schreiben (Plan §2.7, Warden `BERICHT-AUDIT-KETTE-2026-10-07.md`): Daten erst nach `fsync` als
 * geschrieben ansehen; Anlegen und Umbenennen erst nach `fsync` des Verzeichnisses.
 */
object Dauerhaft {
    /** Schreibt [bytes] (anhängend oder ersetzend) und kehrt erst nach `FileDescriptor.sync()` zurück. */
    fun schreiben(datei: File, bytes: ByteArray, anhaengen: Boolean) {
        FileOutputStream(datei, anhaengen).use { aus ->
            aus.write(bytes)
            aus.flush()
            aus.fd.sync()
        }
    }

    /**
     * `fsync` auf das Verzeichnis, damit ein neuer Eintrag oder ein Umbenennen einen Stromausfall übersteht
     * (Linux/Android: `open(O_RDONLY)` + `fsync` auf den Verzeichnis-Deskriptor). **Nach bestem Bemühen:**
     * Dateisysteme oder Laufzeiten, die das nicht erlauben, liefern `false`; die Datei selbst ist dann trotzdem
     * per `fsync` geschrieben, nur der Verzeichniseintrag nicht garantiert.
     */
    fun verzeichnis(verzeichnis: File): Boolean = runCatching {
        FileChannel.open(verzeichnis.toPath(), StandardOpenOption.READ).use { it.force(true) }
    }.isSuccess

    /** Legt [verzeichnis] an, falls nötig (mit fsync des Elternverzeichnisses). */
    fun anlegen(verzeichnis: File) {
        if (verzeichnis.isDirectory) return
        if (!verzeichnis.mkdirs() && !verzeichnis.isDirectory) {
            throw IOException("Verzeichnis nicht anlegbar: ${verzeichnis.name}")
        }
        verzeichnis.parentFile?.let(::verzeichnis)
    }
}

/**
 * Eine Datei, die nur als Ganzes ersetzt wird: Temp-Datei schreiben, `fsync`, atomar umbenennen (`rename(2)`),
 * `fsync` des Verzeichnisses. Nach einem Abbruch an beliebiger Stelle liegt entweder der alte oder der neue Inhalt
 * vollständig vor – nie ein Gemisch. Eine liegengebliebene Temp-Datei wird beim nächsten Schreiben überschrieben.
 *
 * @param vorUmbenennen Prüfhaken für Tests (Abbruch zwischen Temp-Datei und Umbenennen simulieren).
 */
class AtomareDatei internal constructor(val datei: File, private val vorUmbenennen: () -> Unit) {
    constructor(datei: File) : this(datei, {})

    private val temp = File(datei.parentFile, datei.name + ENDUNG)

    /** Inhalt oder `null`, wenn die Datei fehlt. Wirft bei Lesefehlern. */
    fun lesen(): ByteArray? = if (datei.isFile) datei.readBytes() else null

    fun schreiben(bytes: ByteArray): Result<Unit> = runCatching<Unit> {
        val verzeichnis = checkNotNull(datei.parentFile) { "Datei ohne Verzeichnis" }
        Dauerhaft.anlegen(verzeichnis)
        Dauerhaft.schreiben(temp, bytes, anhaengen = false)
        vorUmbenennen()
        Files.move(temp.toPath(), datei.toPath(), StandardCopyOption.ATOMIC_MOVE)
        Dauerhaft.verzeichnis(verzeichnis)
    }

    companion object {
        /** Endung der Temp-Datei (SA-14: `JsonlProtokollDatei.dateienLoeschen` entfernt liegen gebliebene). */
        internal const val ENDUNG = ".neu"
    }
}
