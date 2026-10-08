package de.ble1st.vigil.kern.protokoll

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/** Eine Datei im Manifest: Name im ZIP, SHA-256 (hex) und Größe. */
@Serializable
data class Manifesteintrag(val name: String, val sha256: String, val bytes: Long)

/** `manifest.json`: alle Inhaltsdateien des Exports (ohne Manifest und Signatur), nach Namen sortiert. */
@Serializable
data class Manifest(val format: String, val erstelltWandMs: Long, val dateien: List<Manifesteintrag>)

/**
 * `signatur.json`: HMAC-SHA256 über [Exportformat.eingabe] (Format-Kennung + Manifest) mit dem Protokollschlüssel
 * `vigil_protokoll_mac`. [manifestSha256] ist der Export-eigene Prüfwert ohne Keystore – er belegt nur, dass das
 * Manifest heil angekommen ist, **nicht** seine Echtheit. [mac] `null` = beim Export rechnete der Schlüssel nicht
 * (E-38-Lage); [grund] sagt dann warum.
 */
@Serializable
data class Exportsignatur(
    val format: String,
    val verfahren: String,
    val schluessel: String,
    val manifestSha256: String,
    val mac: String?,
    val grund: String? = null,
)

/** `kopf.json` in der Form der Protokolldatei (`:daten/JsonlProtokollDatei`: `v`, `n`, `hash`). */
@Serializable
data class Exportkopf(val v: Int, val n: Long, val hash: String)

/**
 * **Signierter Export** (M6 Dl. 2, Plan §4.6, Inventur #65 Kotlin-Rest): ZIP mit [PROTOKOLL], [KOPF], [LAGE], den
 * archivierten Ketten unter [ARCHIV] (E-38), [MANIFEST] (SHA-256 je Datei) und [SIGNATUR].
 *
 * **Was die Signatur beweist:** Sie ist ein HMAC mit dem nicht exportierbaren Protokollschlüssel dieses Geräts. Prüfen
 * kann sie also nur **dasselbe Gerät** (`ExportPruefen`) – sie belegt „unverändert seit dem Export, gegenüber diesem
 * Gerät“. Eine Prüfung auf einem anderen Gerät oder PC ist kein Ziel (V1, E-7). Die Eingabe trägt eine eigene
 * Format-Kennung ([eingabe]), damit eine Export-Signatur nie mit einer Zeilen-MAC (`vigil-protokoll/1`)
 * verwechselt werden kann.
 */
object Exportformat {
    const val FORMAT: String = "vigil-export/1"
    const val PROTOKOLL: String = "protokoll.jsonl"
    const val KOPF: String = "kopf.json"
    const val LAGE: String = "lagebericht.json"
    const val MANIFEST: String = "manifest.json"
    const val SIGNATUR: String = "signatur.json"
    const val ARCHIV: String = "archiv/"
    const val VERFAHREN: String = "HMAC-SHA256"
    const val SCHLUESSEL: String = "vigil_protokoll_mac"

    val json: Json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun manifest(inhalt: Map<String, ByteArray>, erstelltWandMs: Long): Manifest = Manifest(
        FORMAT,
        erstelltWandMs,
        inhalt.toSortedMap().map { (name, b) -> Manifesteintrag(name, sha256(b), b.size.toLong()) },
    )

    fun text(m: Manifest): ByteArray = json.encodeToString(Manifest.serializer(), m).toByteArray(Charsets.UTF_8)

    /** Eingabe des HMAC: Format-Kennung, Zweck, dann die Manifest-Bytes genau wie im ZIP. */
    fun eingabe(manifest: ByteArray): ByteArray = "$FORMAT\nmanifest\n".toByteArray(Charsets.UTF_8) + manifest

    fun signieren(manifest: ByteArray, schluessel: ProtokollSchluessel): Exportsignatur {
        val mac = Kette.mac(schluessel, eingabe(manifest))
        return Exportsignatur(
            FORMAT,
            VERFAHREN,
            SCHLUESSEL,
            sha256(manifest),
            mac,
            grund = if (mac == null) "Protokollschlüssel rechnet nicht" else null,
        )
    }

    /**
     * Alle Dateien des ZIP: [inhalt] (Protokoll, Kopf, Lagebericht, Archive) + Manifest + Signatur. Auch ohne
     * rechnenden Schlüssel entsteht ein Export (die alte Kette soll sich vor dem E-38-Ausweg sichern lassen); die
     * Signatur trägt dann `mac = null`.
     */
    fun zusammenstellen(
        inhalt: Map<String, ByteArray>,
        erstelltWandMs: Long,
        schluessel: ProtokollSchluessel,
    ): Map<String, ByteArray> {
        require(MANIFEST !in inhalt && SIGNATUR !in inhalt) { "Manifest und Signatur entstehen hier" }
        val manifest = text(manifest(inhalt, erstelltWandMs))
        val signatur = json.encodeToString(Exportsignatur.serializer(), signieren(manifest, schluessel))
        return inhalt.toSortedMap() + (MANIFEST to manifest) + (SIGNATUR to signatur.toByteArray(Charsets.UTF_8))
    }

    /** Dateiname im Archiv-Ordner des ZIP. */
    fun archivname(datei: String): String = ARCHIV + datei
}
