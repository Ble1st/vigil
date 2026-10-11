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
 * @property sig **E-45:** Signatur (Base64, ECDSA) über [Kette.rumpf] mit dem Keystore-Schlüsselpaar
 *   ([ProtokollSchluessel]) – seit 0.9.3 statt HMAC.
 * @property mac **Alt (vor E-45):** HMAC-SHA256 (Base64) – nur in archivierten Ketten (E-38/E-45-Migration)
 *   lesbar; neue Zeilen schreiben das Feld nie (Default ⇒ nicht serialisiert).
 */
@Serializable
data class Kettenzeile(
    val n: Long,
    val wandMs: Long,
    val laufMs: Long,
    val typ: String,
    val inhalt: String,
    val prev: String,
    val sig: String? = null,
    val mac: String? = null,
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
 * Port: Signatur mit dem nicht exportierbaren Keystore-Schlüsselpaar `vigil_protokoll_sig` (ECDSA P-256,
 * `:daten`, M2; **E-45:** Signaturen statt HMAC – das Schlüsselpaar attestiert auf Geräten mit TEE gegen
 * die Google-Wurzel, ein HMAC-Schlüssel tat das nicht). `null` = Schlüssel fehlt oder ist unbrauchbar.
 */
interface ProtokollSchluessel {
    /** Signatur über [daten]; `null`, wenn der Schlüssel fehlt oder nicht rechnet. */
    fun signieren(daten: ByteArray): ByteArray?

    /**
     * Prüft [signatur] über [daten]: `null` = Schlüssel fehlt oder ist unbrauchbar (nicht prüfbar), `false` =
     * Signatur ungültig (Bruch), `true` = gültig. ECDSA-Signaturen sind nicht byte-stabil – prüfen, nie vergleichen.
     */
    fun verifizieren(daten: ByteArray, signatur: ByteArray): Boolean?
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

/** Verkettung: Rumpf, Hash, Signatur und die neue Zeile – rein, ohne Datei. */
object Kette {
    /** Vorgänger der ersten Zeile: 64 Nullen. */
    val ANFANG: String = "0".repeat(HEX_LAENGE)

    /**
     * Kennung des Rumpfes. **Unverändert seit V1** (auch für E-45): Das Rumpf-Layout (Felder bis `inhalt`)
     * änderte sich nicht – das Auth-Feld (`sig` bzw. alt `mac`) liegt außerhalb des Rumpfes und wird beim
     * Hash angehängt. So bleibt die SHA-256-Verkettung archivierter Alt-Ketten (E-38/E-45) prüfbar.
     */
    private const val FORMAT = "vigil-protokoll/1"

    val json: Json = Json { ignoreUnknownKeys = false }

    /** Eingabe der Signatur (alles außer dem Auth-Feld); Felder durch `\n`, Inhalt zuletzt. */
    fun rumpf(z: Kettenzeile): ByteArray =
        "$FORMAT\n${z.n}\n${z.wandMs}\n${z.laufMs}\n${z.typ}\n${z.prev}\n${z.inhalt}".toByteArray(Charsets.UTF_8)

    /** Das Auth-Feld der Zeile: die Signatur (E-45) oder der alte HMAC (archivierte Ketten). */
    fun auth(z: Kettenzeile): String? = z.sig ?: z.mac

    /** SHA-256 (hex) über Rumpf und Auth-Feld – der `prev`-Wert der Folgezeile und der Kopf-Hash. */
    fun hash(z: Kettenzeile): String {
        val d = MessageDigest.getInstance("SHA-256")
        d.update(rumpf(z))
        d.update("\n${auth(z) ?: ""}".toByteArray(Charsets.UTF_8))
        return d.digest().joinToString("") { "%02x".format(it) }
    }

    /** Signatur als Base64; `null` ohne Schlüssel. */
    fun signatur(schluessel: ProtokollSchluessel, rumpf: ByteArray): String? =
        runCatching { schluessel.signieren(rumpf) }.getOrNull()?.let { Base64.getEncoder().encodeToString(it) }

    /**
     * Prüft die Base64-Signatur [sig] über [rumpf]: `null` = Schlüssel unbrauchbar (nicht prüfbar), `false` =
     * ungültig oder unlesbar (Bruch), `true` = gültig.
     */
    fun signaturPruefen(schluessel: ProtokollSchluessel, rumpf: ByteArray, sig: String): Boolean? {
        val bytes = runCatching { Base64.getDecoder().decode(sig) }.getOrNull() ?: return false
        return runCatching { schluessel.verifizieren(rumpf, bytes) }.getOrNull()
    }

    /** Die nächste Zeile nach [kopf]; `null`, wenn der Schlüssel nicht rechnet (dann wird nichts geschrieben). */
    fun anhaengen(kopf: Kettenkopf, e: Eintrag, schluessel: ProtokollSchluessel): Kettenzeile? {
        val ohneSig = Kettenzeile(kopf.n + 1, e.wandMs, e.laufMs, e.typ.name, e.inhalt, kopf.hash, sig = "")
        return signatur(schluessel, rumpf(ohneSig))?.let { ohneSig.copy(sig = it) }
    }

    fun kopf(z: Kettenzeile): Kettenkopf = Kettenkopf(z.n, hash(z))

    fun text(z: Kettenzeile): String = json.encodeToString(Kettenzeile.serializer(), z)

    /**
     * Liest eine Zeile streng; `null` bei Null-Bytes, abgeschnittenem oder fremdem JSON. Genau eines der
     * Auth-Felder muss gefüllt sein: `sig` (E-45) oder `mac` (Alt-Kette vor E-45).
     */
    fun lesen(zeile: String): Kettenzeile? {
        if ('\u0000' in zeile) return null
        val z = runCatching { json.decodeFromString(Kettenzeile.serializer(), zeile) }.getOrNull()
        return z?.takeIf {
            it.n >= 1 && HEX.matches(it.prev) && (it.sig == null) != (it.mac == null) &&
                auth(it)?.isNotEmpty() == true
        }
    }

    private const val HEX_LAENGE = 64
    private val HEX = Regex("[0-9a-f]{64}")
}
