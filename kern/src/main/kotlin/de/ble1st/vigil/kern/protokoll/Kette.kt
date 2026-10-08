package de.ble1st.vigil.kern.protokoll

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Base64

/**
 * Eine Zeile der Protokolldatei (JSON Lines, Plan §2.7/§4.4, Warden `data/AuditChain.kt` + `AuditMacLauf.kt`):
 *
 * @property n Laufnummer, lückenlos ab 1 (nach einer Kürzung ab dem ersten behaltenen Eintrag).
 * @property typ Name eines [Eintragstyp] (unbekannte Namen späterer Versionen bleiben lesbar).
 * @property inhalt serialisierter Inhalt ([Eintraege]).
 * @property prev SHA-256 (hex) der Vorgängerzeile ([Kette.hash]); [Kette.ANFANG] bei `n = 1`.
 * @property mac HMAC-SHA256 (Base64) über [Kette.rumpf] mit dem Keystore-Schlüssel ([ProtokollSchluessel]).
 */
@Serializable
data class Kettenzeile(
    val n: Long,
    val wandMs: Long,
    val laufMs: Long,
    val typ: String,
    val inhalt: String,
    val prev: String,
    val mac: String,
)

/**
 * Kettenkopf (Plan §2.7: `last_n`, `last_mac`): Laufnummer und [Kette.hash] der zuletzt dauerhaft geschriebenen
 * Zeile. Getrennt von der Datei gespeichert; zeigt ein abgeschnittenes Ende.
 */
@Serializable
data class Kettenkopf(val n: Long, val hash: String) {
    companion object {
        /** Leere Kette. */
        val LEER: Kettenkopf = Kettenkopf(0L, Kette.ANFANG)
    }
}

/**
 * Port: HMAC-SHA256 mit dem nicht exportierbaren Keystore-Schlüssel `vigil_protokoll_mac` (`:daten`, M2).
 * `null` = Schlüssel fehlt oder ist unbrauchbar.
 */
fun interface ProtokollSchluessel {
    fun mac(daten: ByteArray): ByteArray?
}

/**
 * Port: die Protokolldatei (`:daten`, M2). **Vertrag zur Schreibreihenfolge** (Warden
 * `BERICHT-AUDIT-KETTE-2026-10-07.md`): [anhaengen] schreibt die Zeile **und** `FileChannel.force(true)`, erst
 * danach schreibt [kopfSetzen] den Kopf (ebenfalls mit fsync). So liegt nach einem Stromausfall nie ein Kopf
 * vor seiner Zeile; ein unvollständiges Dateiende ist „Abbruch“, keine Manipulation. Vor dem Anhängen schneidet
 * [anhaengen] ein unvollständiges Dateiende (Null-Bytes, Zeile ohne `\n`) ab, damit unlesbare Zeilen nur am
 * Ende stehen können. [ersetzen] tauscht die Datei atomar (Temp-Datei, fsync, Umbenennen) – nur für die Kürzung.
 */
interface ProtokollDatei {
    /** Alle Zeilen in Schreibreihenfolge, roh (auch eine unvollständige letzte). */
    fun zeilen(): List<String>

    /**
     * Die letzte nicht leere Zeile (roh), `null` bei leerer Datei – was der Schreiber vor jedem Eintrag braucht.
     * Standard über [zeilen]; die Datei-Implementierung liest nur das Dateiende (M2-Offenpunkt).
     */
    fun letzte(): String? = zeilen().lastOrNull { it.isNotEmpty() }

    fun kopf(): Kettenkopf?

    fun anhaengen(zeile: String): Result<Unit>

    fun kopfSetzen(kopf: Kettenkopf): Result<Unit>

    fun ersetzen(zeilen: List<String>): Result<Unit>
}

/** Verkettung: Rumpf, Hash, MAC und die neue Zeile – rein, ohne Datei. */
object Kette {
    /** Vorgänger der ersten Zeile: 64 Nullen. */
    val ANFANG: String = "0".repeat(HEX_LAENGE)

    private const val FORMAT = "vigil-protokoll/1"

    val json: Json = Json { ignoreUnknownKeys = false }

    /** Eingabe des MAC (alles außer [Kettenzeile.mac]); Felder durch `\n`, Inhalt zuletzt. */
    fun rumpf(z: Kettenzeile): ByteArray =
        "$FORMAT\n${z.n}\n${z.wandMs}\n${z.laufMs}\n${z.typ}\n${z.prev}\n${z.inhalt}".toByteArray(Charsets.UTF_8)

    /** SHA-256 (hex) über Rumpf und MAC – der `prev`-Wert der Folgezeile und der Kopf-Hash. */
    fun hash(z: Kettenzeile): String {
        val d = MessageDigest.getInstance("SHA-256")
        d.update(rumpf(z))
        d.update("\n${z.mac}".toByteArray(Charsets.UTF_8))
        return d.digest().joinToString("") { "%02x".format(it) }
    }

    /** MAC als Base64; `null` ohne Schlüssel. */
    fun mac(schluessel: ProtokollSchluessel, rumpf: ByteArray): String? =
        runCatching { schluessel.mac(rumpf) }.getOrNull()?.let { Base64.getEncoder().encodeToString(it) }

    /** Die nächste Zeile nach [kopf]; `null`, wenn der Schlüssel nicht rechnet (dann wird nichts geschrieben). */
    fun anhaengen(kopf: Kettenkopf, e: Eintrag, schluessel: ProtokollSchluessel): Kettenzeile? {
        val ohneMac = Kettenzeile(kopf.n + 1, e.wandMs, e.laufMs, e.typ.name, e.inhalt, kopf.hash, mac = "")
        return mac(schluessel, rumpf(ohneMac))?.let { ohneMac.copy(mac = it) }
    }

    fun kopf(z: Kettenzeile): Kettenkopf = Kettenkopf(z.n, hash(z))

    fun text(z: Kettenzeile): String = json.encodeToString(Kettenzeile.serializer(), z)

    /** Liest eine Zeile streng; `null` bei Null-Bytes, abgeschnittenem oder fremdem JSON. */
    fun lesen(zeile: String): Kettenzeile? {
        if ('\u0000' in zeile) return null
        val z = runCatching { json.decodeFromString(Kettenzeile.serializer(), zeile) }.getOrNull()
        return z?.takeIf { it.n >= 1 && HEX.matches(it.prev) && it.mac.isNotEmpty() }
    }

    private const val HEX_LAENGE = 64
    private val HEX = Regex("[0-9a-f]{64}")
}
