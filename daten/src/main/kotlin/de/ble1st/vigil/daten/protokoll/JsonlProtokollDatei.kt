package de.ble1st.vigil.daten.protokoll

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.daten.datei.Dauerhaft
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.ProtokollDatei
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** Das Protokoll ist voll (Obergrenze [JsonlProtokollDatei.hoechstBytes]); vor der Verweigerung kürzen (E-29). */
class ProtokollVoll(text: String) : IOException(text)

/** Was [JsonlProtokollDatei.endeBereinigen] am Dateiende vorfand. */
sealed interface Endebefund {
    /** Datei leer oder endet mit einem Zeilenende. */
    data object Sauber : Endebefund

    /** Die letzte Zeile war vollständig, nur das `\n` fehlte – es wurde ergänzt (nichts verworfen). */
    data object Ergaenzt : Endebefund

    /** Ein unvollständiges Ende (Bruchstück, Null-Bytes) von [bytes] Byte wurde abgeschnitten. */
    data class Abgeschnitten(val bytes: Int) : Endebefund
}

/**
 * Die Protokolldatei (Port [ProtokollDatei], Plan §2.7/§4.4) im App-internen Speicher:
 * `<verzeichnis>/protokoll.jsonl` (JSON Lines, eine [de.ble1st.vigil.kern.protokoll.Kettenzeile] je Zeile) und
 * `<verzeichnis>/kopf.json` (Kettenkopf: letzte Laufnummer und Hash).
 *
 * **Schreibreihenfolge** (Vertrag des Ports, Warden-Fix `b585bf6`): [anhaengen] schreibt Zeile + `\n` und kehrt
 * erst nach `fsync` zurück; erst danach schreibt der Aufrufer mit [kopfSetzen] den Kopf – atomar über eine
 * Temp-Datei, `fsync`, Umbenennen und `fsync` des Verzeichnisses. Ein Stromausfall hinterlässt so höchstens eine
 * unvollständige letzte Zeile oder einen Kopf eine Zeile zurück („Abbruch“), nie einen Kopf ohne Zeile („Bruch“).
 *
 * **Unvollständiges Ende:** Vor jedem Anhängen (und beim Start über `DatenStart`) bereinigt [endeBereinigen] das
 * Dateiende: Fehlt nur das `\n` hinter einer gültigen Zeile, wird es ergänzt; jedes andere Bruchstück (auch
 * Null-Bytes aus einem Stromausfall, Warden `JsonLinesStore`) wird abgeschnitten. So können unlesbare Zeilen nur
 * am Ende stehen.
 *
 * **Übergänge (Bugfind M4):** [archivieren] und [loeschen] sind zwei Schritte und damit nicht crash-atomar. Ein
 * Marker (`.uebergang`) wird **vor** dem ersten Schritt geschrieben und nach dem letzten gelöscht;
 * [uebergangAbschliessen] schließt einen unterbrochenen Übergang beim Start ab – sonst entstünde aus dem halb
 * vollzogenen Schritt ein dauerhafter falscher Bruch („Datei leer, Kopf n=…“).
 *
 * **Bekanntes Limit (K9):** Der Kopf ist nicht selbst signiert. Eine Manipulation des Kopfes ohne Datei-Rollback
 * bricht die Kettenprüfung (Bruch); Kopf und Datei gemeinsam zu manipulieren, erfordert Schreibzugriff auf den
 * App-privaten Speicher (root) – außerhalb des Bedrohungsmodells.
 *
 * [ersetzen] (nur für die Kürzung) tauscht die Datei atomar. Alle Methoden sind über die Instanz synchronisiert;
 * je Verzeichnis darf es nur eine Instanz im Prozess geben.
 *
 * @param hoechstBytes eigene Obergrenze der Datei; darüber verweigert [anhaengen] mit [ProtokollVoll], außer
 *   während [kuerzungsreserve] (dann bis [RESERVE_BYTES] darüber, damit der Kürzungsvermerk Platz hat).
 */
@Suppress("TooManyFunctions") // Port ProtokollDatei + Startbereinigung + Export-Rohdaten, alle unter einer Sperre
class JsonlProtokollDatei internal constructor(
    val verzeichnis: File,
    val hoechstBytes: Long,
    vorUmbenennen: () -> Unit,
) : ProtokollDatei {
    constructor(verzeichnis: File, hoechstBytes: Long = HOECHST_BYTES) : this(verzeichnis, hoechstBytes, {})

    val datei: File = File(verzeichnis, DATEI)

    /** E-38: archivierte (unprüfbare) Ketten. */
    val archivVerzeichnis: File = File(verzeichnis, ARCHIV)
    private val ersatz = AtomareDatei(datei, vorUmbenennen)
    private val kopfDatei = AtomareDatei(File(verzeichnis, KOPF))
    private val markerDatei = AtomareDatei(File(verzeichnis, MARKER))

    @Volatile
    private var reserve = false

    /** Zeilenzahl zur Dateilänge [gezaehltBei] (−1 = ungültig) – damit [anzahl] nicht je Eintrag die Datei liest. */
    private var gezaehlt = 0
    private var gezaehltBei = -1L

    @Synchronized
    override fun zeilen(): List<String> {
        if (!datei.isFile) return emptyList()
        return String(datei.readBytes(), Charsets.UTF_8).split('\n').dropLastWhile { it.isEmpty() }
    }

    /** Liest nur das Dateiende rückwärts in Blöcken (nicht die ganze Datei je Eintrag). */
    @Synchronized
    override fun letzte(): String? {
        if (!datei.isFile) return null
        return RandomAccessFile(datei, "r").use { f ->
            var ende = f.length()
            while (ende > 0 && byteAn(f, ende - 1) == ZEILENENDE) ende--
            if (ende == 0L) return@use null
            var start = ende
            val puffer = ByteArray(BLOCK)
            while (start > 0) {
                val n = minOf(BLOCK.toLong(), start).toInt()
                f.seek(start - n)
                f.readFully(puffer, 0, n)
                val i = (n - 1 downTo 0).firstOrNull { puffer[it] == ZEILENENDE }
                if (i != null) {
                    start = start - n + i + 1
                    break
                }
                start -= n
            }
            val bytes = ByteArray((ende - start).toInt())
            f.seek(start)
            f.readFully(bytes)
            String(bytes, Charsets.UTF_8)
        }
    }

    /**
     * Zahl der Zeilen wie `zeilen().size`, aber ohne die Datei zu lesen, solange nur diese Instanz anhängt
     * (gemerkt zur Dateilänge; ändert sich die Länge von außen, wird neu gezählt).
     */
    @Synchronized
    fun anzahl(): Int {
        val l = laenge()
        if (l != gezaehltBei) {
            gezaehlt = zeilen().size
            gezaehltBei = l
        }
        return gezaehlt
    }

    private fun byteAn(f: RandomAccessFile, pos: Long): Byte {
        f.seek(pos)
        return f.read().toByte()
    }

    /** `null`, wenn kein Kopf geschrieben ist **oder** die Kopfdatei unlesbar ist (gilt dann als leerer Kopf). */
    @Synchronized
    override fun kopf(): Kettenkopf? = runCatching {
        kopfDatei.lesen()?.let { json.decodeFromString(KopfForm.serializer(), String(it, Charsets.UTF_8)) }
    }.getOrNull()?.takeIf { it.v == KOPF_VERSION }?.let { Kettenkopf(it.n, it.hash) }

    /** Zeilen und Kopf in einem Schritt (ein Lock) – für die Kettenprüfung (Bugfind N22, sonst TOCTOU). */
    @Synchronized
    fun zeilenUndKopf(): Pair<List<String>, Kettenkopf?> = zeilen() to kopf()

    @Synchronized
    override fun anhaengen(zeile: String): Result<Unit> = runCatching<Unit> {
        require('\n' !in zeile) { "Zeilenumbruch in einer Protokollzeile" }
        Dauerhaft.anlegen(verzeichnis)
        endeBereinigen()
        val bytes = (zeile + "\n").toByteArray(Charsets.UTF_8)
        val grenze = if (reserve) hoechstBytes + RESERVE_BYTES else hoechstBytes
        if (datei.length() + bytes.size > grenze) throw ProtokollVoll("Protokoll hat die Obergrenze erreicht")
        val neu = !datei.exists()
        val vorher = datei.length()
        val zaehlerGilt = gezaehltBei == vorher
        Dauerhaft.schreiben(datei, bytes, anhaengen = true)
        if (neu) Dauerhaft.verzeichnis(verzeichnis)
        if (zaehlerGilt) {
            gezaehlt++
            gezaehltBei = datei.length()
        }
    }

    @Synchronized
    override fun kopfSetzen(kopf: Kettenkopf): Result<Unit> {
        val text = json.encodeToString(KopfForm.serializer(), KopfForm(KOPF_VERSION, kopf.n, kopf.hash))
        return kopfDatei.schreiben(text.toByteArray(Charsets.UTF_8))
    }

    @Synchronized
    override fun ersetzen(zeilen: List<String>): Result<Unit> = runCatching {
        require(zeilen.none { '\n' in it }) { "Zeilenumbruch in einer Protokollzeile" }
        ersatz.schreiben(zeilen.joinToString("") { it + "\n" }.toByteArray(Charsets.UTF_8)).getOrThrow()
        gezaehltBei = -1L
    }

    /**
     * Bereinigt das Dateiende (siehe Klassenbeschreibung) und meldet, was es vorfand. Wirft bei Ein-/Ausgabefehlern.
     */
    @Synchronized
    fun endeBereinigen(): Endebefund {
        if (!datei.isFile || datei.length() == 0L || endetMitZeilenende()) return Endebefund.Sauber
        val bytes = datei.readBytes()
        val ende = bytes.lastIndexOf(ZEILENENDE) + 1
        val rest = String(bytes, ende, bytes.size - ende, Charsets.UTF_8)
        return if (Kette.lesen(rest) != null) {
            Dauerhaft.schreiben(datei, byteArrayOf(ZEILENENDE), anhaengen = true)
            Endebefund.Ergaenzt
        } else {
            RandomAccessFile(datei, "rw").use { f ->
                f.setLength(ende.toLong())
                f.fd.sync()
            }
            Endebefund.Abgeschnitten(bytes.size - ende)
        }
    }

    /** Rohbytes von Protokoll und Kopf (Kopf `null`, wenn keiner geschrieben ist) – für den Export (E-46). */
    @Synchronized
    fun rohdaten(): Pair<ByteArray, ByteArray?> =
        (if (datei.isFile) datei.readBytes() else ByteArray(0)) to kopfDatei.lesen()

    /** Archivierte Ketten (E-38) unter `archiv/`: je Kette `kette-….jsonl` und `kette-….kopf.json`, nach Namen. */
    @Synchronized
    fun archive(): List<File> = archivVerzeichnis.listFiles()
        ?.filter { it.isFile && (it.name.endsWith(".jsonl") || it.name.endsWith(KOPF_ENDUNG)) }
        ?.sortedBy { it.name }.orEmpty()

    /**
     * **E-38:** Protokoll und Kopf unverändert nach `archiv/<name>.jsonl` bzw. `archiv/<name>.kopf.json` verschieben
     * (Umbenennen im selben Dateisystem, dann `fsync` beider Verzeichnisse), schreibgeschützt. Danach ist die Datei
     * leer – die nächste Zeile beginnt eine neue Kette. Nur der Schlüsselverlust-Ausweg ruft das auf.
     *
     * Crash-atomar über einen Marker (Bugfind M4): vor dem ersten Schritt steht `.uebergang`, nach dem letzten
     * ist er weg; [uebergangAbschliessen] schließt einen unterbrochenen Übergang beim Start ab.
     */
    @Synchronized
    fun archivieren(name: String): Result<File> = runCatching {
        require(NAME.matches(name)) { "ungültiger Archivname" }
        Dauerhaft.anlegen(archivVerzeichnis)
        val ziel = File(archivVerzeichnis, "$name.jsonl")
        val kopfZiel = File(archivVerzeichnis, name + KOPF_ENDUNG)
        require(!ziel.exists() && !kopfZiel.exists()) { "Archiv $name gibt es schon" }
        markerDatei.schreiben(markerText(MARKER_ARCHIVIEREN, name)).getOrThrow()
        dateienArchivieren(name)
        Dauerhaft.verzeichnis(archivVerzeichnis)
        Dauerhaft.verzeichnis(verzeichnis)
        markerLoeschen()
        gezaehltBei = -1L
        ziel
    }

    /**
     * **E-108:** Löscht Protokoll, Kopf und archivierte Ketten (E-38) endgültig (Nutzerfunktion „Protokoll
     * löschen“, DSGVO Art. 17). Danach ist die Datei leer – die nächste Zeile beginnt eine neue Kette.
     * Crash-atomar über einen Marker (Bugfind M4), siehe [archivieren].
     *
     * **Feature-Test 4 (1.1.4):** [vermerk] (der Löschvermerk, `kern/protokoll/Neubeginn`) steht schon im Marker,
     * **bevor** etwas gelöscht wird (`loeschen:<vermerk>`), danach als „Vermerk offen“ (`vermerk:<vermerk>`), bis der
     * Aufrufer ihn als erste Zeile der neuen Kette geschrieben hat ([vermerkErledigt]). Endet der Prozess dazwischen,
     * schließt [uebergangAbschliessen] die Löschung ab und `DatenStart` schreibt den Vermerk nach ([offenerVermerk]) –
     * eine Löschung bleibt so nie ohne Spur.
     */
    @Synchronized
    fun loeschen(vermerk: String? = null): Result<Unit> = runCatching {
        require(vermerk == null || '\n' !in vermerk) { "Vermerk mit Zeilenumbruch" }
        markerDatei.schreiben(markerText(MARKER_LOESCHEN, vermerk)).getOrThrow()
        dateienLoeschen()
        if (vermerk == null) {
            markerLoeschen()
        } else {
            markerDatei.schreiben(markerText(MARKER_VERMERK, vermerk)).getOrThrow()
        }
        gezaehlt = 0
        gezaehltBei = -1L
    }

    /** Feature-Test 4 (1.1.4): der Löschvermerk, der als erste Zeile der neuen Kette noch fehlt, sonst `null`. */
    @Synchronized
    fun offenerVermerk(): String? = markerDatei.lesen()?.let { String(it, Charsets.UTF_8) }
        ?.takeIf { it.startsWith("$MARKER_VERMERK:") }?.removePrefix("$MARKER_VERMERK:")

    /** Der Löschvermerk steht in der neuen Kette (oder kann nicht mehr ihre erste Zeile werden): Marker entfernen. */
    @Synchronized
    fun vermerkErledigt() {
        if (offenerVermerk() != null) markerLoeschen()
    }

    /**
     * Schließt einen durch Stromausfall unterbrochenen Übergang ab (Bugfind M4): Marker `archivieren:<name>`
     * oder `loeschen` (seit 1.1.4 auch `loeschen:<vermerk>`). Liefert eine Beschreibung des Abschlusses oder `null`,
     * wenn kein Marker vorliegt bzw. nur noch der Löschvermerk offen ist ([offenerVermerk]).
     * Wirft bei Ein-/Ausgabefehlern; ein unlesbarer Marker wird entfernt (vor dem ersten Schritt geschrieben ⇒
     * nichts verschoben oder gelöscht).
     */
    @Synchronized
    fun uebergangAbschliessen(): String? {
        val text = markerDatei.lesen()?.let { String(it, Charsets.UTF_8) } ?: return null
        return when {
            text.startsWith(MARKER_ARCHIVIEREN + ":") -> {
                val name = text.removePrefix(MARKER_ARCHIVIEREN + ":")
                require(NAME.matches(name)) { "ungültiger Archivname im Marker" }
                Dauerhaft.anlegen(archivVerzeichnis)
                dateienArchivieren(name)
                Dauerhaft.verzeichnis(archivVerzeichnis)
                Dauerhaft.verzeichnis(verzeichnis)
                markerLoeschen()
                gezaehltBei = -1L
                "unterbrochene Archivierung ($name) abgeschlossen"
            }
            text == MARKER_LOESCHEN -> {
                dateienLoeschen()
                markerLoeschen()
                gezaehlt = 0
                gezaehltBei = -1L
                "unterbrochene Löschung abgeschlossen"
            }
            // Feature-Test 4 (1.1.4): Löschung mit Vermerk – abschließen, der Vermerk bleibt offen (DatenStart).
            text.startsWith("$MARKER_LOESCHEN:") -> {
                dateienLoeschen()
                markerDatei.schreiben(markerText(MARKER_VERMERK, text.removePrefix("$MARKER_LOESCHEN:"))).getOrThrow()
                gezaehlt = 0
                gezaehltBei = -1L
                "unterbrochene Löschung abgeschlossen (Löschvermerk folgt)"
            }
            // Gelöscht, nur der Vermerk fehlt noch – das holt DatenStart nach ([offenerVermerk]).
            text.startsWith("$MARKER_VERMERK:") -> null
            else -> {
                markerLoeschen()
                "unlesbarer Übergangs-Marker entfernt (nichts zu tun)"
            }
        }
    }

    /** Verschiebt Protokoll und Kopf ins Archiv (sofern noch nicht geschehen), schreibgeschützt. */
    private fun dateienArchivieren(name: String) {
        val ziel = File(archivVerzeichnis, "$name.jsonl")
        val kopfZiel = File(archivVerzeichnis, name + KOPF_ENDUNG)
        if (datei.isFile && !ziel.exists()) {
            check(datei.renameTo(ziel)) { "Protokoll nicht archivierbar" }
            ziel.setReadOnly()
        }
        val kopfAlt = File(verzeichnis, KOPF)
        if (kopfAlt.isFile && !kopfZiel.exists()) {
            check(kopfAlt.renameTo(kopfZiel)) { "Kopf nicht archivierbar" }
            kopfZiel.setReadOnly()
        }
    }

    /**
     * Löscht Protokoll, Kopf und archivierte Ketten endgültig. **SA-14 (1.1.16):** auch liegen gebliebene
     * Temp-Dateien des atomaren Ersetzens (`protokoll.jsonl.neu` nach einem Abbruch beim Kürzen, `kopf.json.neu`) –
     * sie trugen alte Zeilen über „Protokoll löschen“ hinaus (Art. 17).
     */
    private fun dateienLoeschen() {
        if (datei.isFile) check(datei.delete()) { "Protokoll nicht löschbar" }
        val kopfAlt = File(verzeichnis, KOPF)
        if (kopfAlt.isFile) check(kopfAlt.delete()) { "Kopf nicht löschbar" }
        listOf(File(verzeichnis, datei.name + TEMP_ENDUNG), File(verzeichnis, KOPF + TEMP_ENDUNG)).forEach { t ->
            if (t.isFile) check(t.delete()) { "Temp-Datei nicht löschbar: ${t.name}" }
        }
        archivVerzeichnis.listFiles()?.forEach { check(it.delete()) { "Archiv nicht löschbar: ${it.name}" } }
        if (archivVerzeichnis.isDirectory) Dauerhaft.verzeichnis(archivVerzeichnis)
        Dauerhaft.verzeichnis(verzeichnis)
    }

    private fun markerLoeschen() {
        val m = File(verzeichnis, MARKER)
        if (m.isFile) check(m.delete()) { "Marker nicht löschbar" }
        Dauerhaft.verzeichnis(verzeichnis)
    }

    private fun markerText(art: String, name: String? = null): ByteArray =
        (if (name == null) art else "$art:$name").toByteArray(Charsets.UTF_8)

    /** Dateilänge in Byte (0, wenn es sie nicht gibt). */
    @Synchronized
    fun laenge(): Long = if (datei.isFile) datei.length() else 0L

    /** Noch keine Zeile geschrieben (dann darf z. B. ein fehlender Protokollschlüssel neu erzeugt werden). */
    @Synchronized
    fun leer(): Boolean = laenge() == 0L

    /** Endet die Datei mit `\n` (oder ist leer)? */
    @Synchronized
    fun endetMitZeilenende(): Boolean = laenge() == 0L || RandomAccessFile(datei, "r").use { f ->
        f.seek(f.length() - 1)
        f.read() == ZEILENENDE.toInt()
    }

    /**
     * Führt [block] mit erlaubter Reserve über [hoechstBytes] aus (nur für den Kürzungsvermerk, E-29). Bewusst
     * nicht synchronisiert (keine Sperre um fremden Code); Schreiber serialisiert `DatenProtokoll`.
     */
    fun <T> kuerzungsreserve(block: () -> T): T {
        reserve = true
        try {
            return block()
        } finally {
            reserve = false
        }
    }

    @Serializable
    private data class KopfForm(val v: Int, val n: Long, val hash: String)

    companion object {
        const val DATEI: String = "protokoll.jsonl"
        const val KOPF: String = "kopf.json"
        const val ARCHIV: String = "archiv"
        const val KOPF_ENDUNG: String = ".kopf.json"

        /** SA-14: Endung der Temp-Datei von [AtomareDatei] (dort `ENDUNG`, privat). */
        const val TEMP_ENDUNG: String = ".neu"

        /** Marker für crash-atomare Übergänge (Bugfind M4): vor dem ersten Schritt geschrieben. */
        const val MARKER: String = ".uebergang"
        const val MARKER_ARCHIVIEREN: String = "archivieren"
        const val MARKER_LOESCHEN: String = "loeschen"

        /** Feature-Test 4 (1.1.4): gelöscht, der Löschvermerk fehlt noch als erste Zeile (`vermerk:<text>`). */
        const val MARKER_VERMERK: String = "vermerk"

        private val NAME = Regex("[A-Za-z0-9_-]{1,64}")

        /** Obergrenze 4 MiB (≈ 2000 Zeilen wie Warden `AuditLog.MAX_ENTRIES` mit viel Luft). */
        const val HOECHST_BYTES: Long = 4L * 1024 * 1024

        /** Platz für den Kürzungsvermerk über der Obergrenze. */
        const val RESERVE_BYTES: Long = 64L * 1024

        private const val KOPF_VERSION = 1
        private const val BLOCK = 4096
        private const val ZEILENENDE: Byte = '\n'.code.toByte()
        private val json = Json { ignoreUnknownKeys = true }
    }
}
