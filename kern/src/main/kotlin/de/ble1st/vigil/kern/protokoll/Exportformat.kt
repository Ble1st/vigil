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
 * `signatur.json`: **E-45** Signatur (ECDSA P-256, Base64) über [Exportformat.eingabe] (Format-Kennung +
 * Manifest) mit dem Protokollschlüsselpaar `vigil_protokoll_sig` (vor 0.9.3: HMAC-SHA256 mit
 * `vigil_protokoll_mac` – alte Exporte werden in [Exportpruefung] als „alter Schlüssel“ erkannt).
 * [manifestSha256] ist der Export-eigene Prüfwert ohne Keystore – er belegt nur, dass das Manifest heil
 * angekommen ist, **nicht** seine Echtheit. [signatur] `null` = beim Export rechnete der Schlüssel nicht
 * (E-38-Lage); [grund] sagt dann warum.
 */
@Serializable
data class Exportsignatur(
    val format: String,
    val verfahren: String,
    val schluessel: String,
    val manifestSha256: String,
    val signatur: String? = null,
    val grund: String? = null,
)

/** `kopf.json` in der Form der Protokolldatei (`:daten/JsonlProtokollDatei`: `v`, `n`, `hash`). */
@Serializable
data class Exportkopf(val v: Int, val n: Long, val hash: String)

/**
 * **Signierter Export** (M6 Dl. 2, Plan §4.6, Inventur #65 Kotlin-Rest): ZIP mit [PROTOKOLL], [KOPF], [LAGE], den
 * archivierten Ketten unter [ARCHIV] (E-38/E-45), [MANIFEST] (SHA-256 je Datei) und [SIGNATUR].
 *
 * **Was die Signatur beweist:** Sie ist eine Signatur (E-45: ECDSA, vor 0.9.3 HMAC) mit dem nicht exportierbaren
 * Protokollschlüsselpaar dieses Geräts. Prüfen kann sie also nur **dasselbe Gerät** (`ExportPruefen`) – sie belegt
 * „unverändert seit dem Export, gegenüber diesem Gerät“. Eine Prüfung auf einem anderen Gerät oder PC ist kein
 * Ziel (V1, E-7). Die Eingabe trägt eine eigene Format-Kennung ([eingabe]), damit eine Export-Signatur nie mit
 * einer Zeilen-Signatur (`vigil-protokoll/1`) verwechselt werden kann.
 *
 * **Format-Kennung bleibt `vigil-export/1`:** Das ZIP-Layout änderte sich nicht – nur das Signatur-Schema
 * ([Exportsignatur]: `signatur` + [VERFAHREN] statt `mac` + „HMAC-SHA256“). Alte Exporte bleiben so als solche
 * erkennbar und werden in [Exportpruefung] als „Signatur passt nicht (alter Schlüssel)“ statt als „kein Export“
 * bewertet.
 */
object Exportformat {
    const val FORMAT: String = "vigil-export/1"
    const val PROTOKOLL: String = "protokoll.jsonl"
    const val KOPF: String = "kopf.json"
    const val LAGE: String = "lagebericht.json"
    const val MANIFEST: String = "manifest.json"
    const val SIGNATUR: String = "signatur.json"
    const val ARCHIV: String = "archiv/"
    const val VERFAHREN: String = "ECDSA-P256-SHA256"
    const val SCHLUESSEL: String = "vigil_protokoll_sig"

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

    /** Eingabe der Signatur: Format-Kennung, Zweck, dann die Manifest-Bytes genau wie im ZIP. */
    fun eingabe(manifest: ByteArray): ByteArray = "$FORMAT\nmanifest\n".toByteArray(Charsets.UTF_8) + manifest

    fun signieren(manifest: ByteArray, schluessel: ProtokollSchluessel): Exportsignatur {
        val sig = Kette.signatur(schluessel, eingabe(manifest))
        return Exportsignatur(
            FORMAT,
            VERFAHREN,
            SCHLUESSEL,
            sha256(manifest),
            sig,
            grund = if (sig == null) "Protokollschlüssel rechnet nicht" else null,
        )
    }

    /**
     * Alle Dateien des ZIP: [inhalt] (Protokoll, Kopf, Lagebericht, Archive) + Manifest + Signatur. Auch ohne
     * rechnenden Schlüssel entsteht ein Export (die alte Kette soll sich vor dem E-38/E-45-Ausweg sichern
     * lassen); die Signatur trägt dann `signatur = null`.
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

    /** Anfang der Zeile SICHERHEIT, die jeder Export nach sich zieht ([vermerk], `app/Exportdienst`). */
    const val VERMERK: String = "Export geschrieben ("

    private val VERMERK_BIS =
        Regex("""^Export geschrieben \(.*, \d+ Zeilen bis Laufnummer (\d+), \d+ Archive, Manifest [0-9a-f]*…\)$""")

    /** Länge des Manifest-Prüfwerts im [vermerk] (Hex-Zeichen, danach „…“). */
    private const val MANIFEST_KURZ = 12

    /**
     * Die Zeile SICHERHEIT nach einem Export: „Export geschrieben (signiert, 230 Zeilen bis Laufnummer 230, 0 Archive,
     * Manifest b87198810a78…)“. [signatur] ist „signiert“ oder der Grund ohne Signatur; [bisN] `null` = leere Kette
     * („bis Laufnummer –“). Seit 1.1.5 hier gebaut (vorher in `app/Exportdienst`, wortgleich), damit [vermerkBis]
     * dieselbe Form liest.
     */
    fun vermerk(signatur: String, zeilen: Int, bisN: Long?, archive: Int, manifestSha256: String): String =
        "$VERMERK$signatur, $zeilen Zeilen bis Laufnummer ${bisN ?: "–"}, $archive Archive, " +
            "Manifest ${manifestSha256.take(MANIFEST_KURZ)}…)"

    /**
     * **N-B1 (Feature-Test 5, 1.1.5):** bis zu welcher Laufnummer reichte der Export, den die Zeile [z] vermerkt?
     * `null` = keine Exportzeile (anderer Typ oder Text) bzw. leere Kette. Grundlage des Exportankers im Löschvermerk
     * ([Neubeginn.bestand]): der letzte Export vor „Protokoll löschen“ zieht selbst diese Zeile nach sich und endet
     * deshalb immer eine Zeile vor der gelöschten Kette.
     */
    fun vermerkBis(z: Kettenzeile): Long? = if (z.typ == Eintragstyp.SICHERHEIT.name) {
        VERMERK_BIS.find(z.inhalt)?.groupValues?.get(1)?.toLongOrNull()
    } else {
        null
    }
}
