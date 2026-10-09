import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.system.exitProcess

/**
 * PC-Prüfung eines Vigil-Protokoll-Exports (V-03, Bericht 2026-10-09 §5, Konzept §5c): liest einen Export
 * (ZIP mit protokoll.jsonl + kopf.json, `kern/protokoll/Exportformat`) oder eine reine protokoll.jsonl-Datei
 * und prüft die SHA-256-Kette 1:1 wie `kern/protokoll/Kettenpruefung` – ohne Schlüssel, die HMAC-Prüfung
 * (mac) bleibt am Gerät. gleiches JSON wie die App (kotlinx, streng wie `Kette.json`).
 *
 * Schema und Kette aus `kern/protokoll/Kette.kt`: Zeile = {n, wandMs, laufMs, typ, inhalt, prev, mac};
 * hash = SHA-256("vigil-protokoll/1\n" + n + "\n" + wandMs + "\n" + laufMs + "\n" + typ + "\n" + prev + "\n"
 * + inhalt + "\n" + mac); erste Zeile n=1 mit prev = 64 Nullen, oder gekürzter Anfang, den ein verketteter
 * Kürzungsvermerk genau belegt (bis = n−1, letzterHash = prev); Laufnummern lückenlos aufsteigend; nur die
 * letzte Zeile darf unlesbar sein (Abbruch); der Kopf (kopf.json: v=1, n, hash) bestätigt das Dateiende.
 * Ohne auswertbaren Kopf (reine JSONL) ist das Dateiende nicht bestätigt → ABBRUCH, nie INTAKT.
 *
 * Aufruf: tools/protokoll-pruefen.sh <export.zip | protokoll.jsonl>
 * Exit: 0 INTAKT · 1 Lesefehler · 2 Aufruf · 3 ABBRUCH · 4 BRUCH; die letzte Zeile beginnt mit dem Befund.
 */

val ANFANG = "0".repeat(64)
val ZEILENFELDER = setOf("n", "wandMs", "laufMs", "typ", "inhalt", "prev", "mac")
val HEX64 = Regex("[0-9a-f]{64}")
val JSON = Json

/** Eine gelesene Kettenzeile (Felder wie `Kettenzeile`). */
class Zeile(
    val n: Long,
    val wandMs: Long,
    val laufMs: Long,
    val typ: String,
    val inhalt: String,
    val prev: String,
    val mac: String,
)

/** Ein Kürzungsvermerk (`Kuerzungsvermerk`: von, bis, anzahl, letzterHash). */
class Vermerk(val von: Long, val bis: Long, val anzahl: Long, val letzterHash: String)

fun zahl(o: JsonObject, k: String): Long? =
    o[k]?.jsonPrimitive?.let { if (it.isString) null else it.longOrNull }

fun text(o: JsonObject, k: String): String? =
    o[k]?.jsonPrimitive?.let { if (it.isString) it.content else null }

/** `Kette.lesen`: null bei Null-Bytes, fremdem JSON, Zusatz-/Fehlschlüsseln oder falschen Typen. */
fun zeileLesen(zeile: String): Zeile? {
    if ('\u0000' in zeile) return null
    val o = runCatching { JSON.parseToJsonElement(zeile).jsonObject }.getOrNull() ?: return null
    if (o.keys != ZEILENFELDER) return null // Kette.json: ignoreUnknownKeys = false, keine Defaults
    val n = zahl(o, "n") ?: return null
    val wandMs = zahl(o, "wandMs") ?: return null
    val laufMs = zahl(o, "laufMs") ?: return null
    val typ = text(o, "typ") ?: return null
    val inhalt = text(o, "inhalt") ?: return null
    val prev = text(o, "prev") ?: return null
    val mac = text(o, "mac") ?: return null
    if (n < 1 || !HEX64.matches(prev) || mac.isEmpty()) return null
    return Zeile(n, wandMs, laufMs, typ, inhalt, prev, mac)
}

/** `Kuerzung.vermerk` (Eintraege.json: ignoreUnknownKeys = true). */
fun vermerk(inhalt: String): Vermerk? {
    val o = runCatching { JSON.parseToJsonElement(inhalt).jsonObject }.getOrNull() ?: return null
    val von = zahl(o, "von") ?: return null
    val bis = zahl(o, "bis") ?: return null
    val anzahl = zahl(o, "anzahl") ?: return null
    val letzterHash = text(o, "letzterHash") ?: return null
    return Vermerk(von, bis, anzahl, letzterHash)
}

/** `JsonlProtokollDatei.kopf`: {"v":1,"n":…,"hash":"…"} – v muss 1 sein, sonst null (wie am Gerät). */
fun kopf(text: String): Pair<Long, String>? {
    val o = runCatching { JSON.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
    val v = zahl(o, "v") ?: return null
    val n = zahl(o, "n") ?: return null
    val hash = text(o, "hash") ?: return null
    if (v != 1L) return null
    return n to hash
}

/** `Kette.rumpf`/`Kette.hash`: SHA-256 (hex) über Rumpf + "\n" + MAC. */
fun hash(z: Zeile): String {
    val rumpf = "vigil-protokoll/1\n${z.n}\n${z.wandMs}\n${z.laufMs}\n${z.typ}\n${z.prev}\n${z.inhalt}"
    val d = MessageDigest.getInstance("SHA-256")
    d.update(rumpf.toByteArray(Charsets.UTF_8))
    d.update("\n${z.mac}".toByteArray(Charsets.UTF_8))
    return d.digest().joinToString("") { "%02x".format(it) }
}

/** Liest ZIP-Export (protokoll.jsonl + kopf.json, am Magic "PK" erkannt) oder reine JSONL-Datei. */
fun liesEingabe(pfad: String): Pair<List<String>, Pair<Long, String>?> {
    val bytes = File(pfad).readBytes()
    if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
        var jsonl: ByteArray? = null
        var kopfBytes: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { eintrag ->
                when (eintrag.name) {
                    "protokoll.jsonl" -> jsonl = zip.readBytes()
                    "kopf.json" -> kopfBytes = zip.readBytes()
                }
            }
        }
        val zeilenBytes = jsonl ?: throw IllegalArgumentException("ZIP ohne protokoll.jsonl")
        val kopf = kopfBytes?.let { kopf(String(it, Charsets.UTF_8)) }
        return String(zeilenBytes, Charsets.UTF_8).split('\n') to kopf
    }
    return String(bytes, Charsets.UTF_8).split('\n') to null
}

/** `Kettenpruefung.pruefen` ohne Schlüssel (nur Laufnummern, SHA-256-Verkettung und Kopf). */
fun pruefen(zeilen: List<String>, kopf: Pair<Long, String>?): String {
    val roh = zeilen.dropLastWhile { it.isEmpty() }
    if (roh.isEmpty()) return when {
        kopf == null || kopf.first == 0L -> "INTAKT – 0 Zeilen (leere Kette)"
        else -> "BRUCH – Zeile 1: Datei leer, Kopf n=${kopf.first}"
    }
    val gelesen = roh.map { zeileLesen(it) }
    val unlesbarMitte = gelesen.dropLast(1).indexOfFirst { it == null }
    val letzteUnlesbar = gelesen.last() == null
    val gueltig = gelesen.filterNotNull()
    if (unlesbarMitte >= 0) return "BRUCH – Zeile ${unlesbarMitte + 1}: unlesbare Zeile mitten in der Kette"
    if (gueltig.isEmpty()) return when {
        kopf == null || kopf.first == 0L -> "ABBRUCH – Zeile 1: erste Zeile unvollständig"
        else -> "BRUCH – Zeile 1: einzige Zeile unlesbar"
    }
    val erste = gueltig.first()
    val vermerke = gueltig.mapNotNull { if (it.typ == "KUERZUNG") vermerk(it.inhalt) else null }
    val anfangBelegt = erste.n == 1L && erste.prev == ANFANG ||
        erste.n > 1L && vermerke.any { it.bis == erste.n - 1 && it.letzterHash == erste.prev }
    if (!anfangBelegt) return "BRUCH – Zeile 1: Anfang der Kette fehlt ohne passenden Kürzungsvermerk"
    for (i in 1 until gueltig.size) {
        val z = gueltig[i]
        val vor = gueltig[i - 1]
        if (z.n != vor.n + 1) return "BRUCH – Zeile ${i + 1}: Laufnummer ${z.n} statt ${vor.n + 1}"
        if (z.prev != hash(vor)) return "BRUCH – Zeile ${i + 1}: Vorgänger-Hash passt nicht"
    }
    val letzte = gueltig.last()
    if (kopf == null) {
        return "ABBRUCH – Zeile ${gueltig.size}: Kopf fehlt – Dateiende nicht bestätigt (Schreiben evtl. unterbrochen)"
    }
    return when {
        kopf.first == letzte.n && kopf.second == hash(letzte) && letzteUnlesbar ->
            "ABBRUCH – Zeile ${gueltig.size + 1}: unvollständige letzte Zeile"
        kopf.first == letzte.n && kopf.second == hash(letzte) ->
            "INTAKT – ${gueltig.size} Zeilen, Kopf n=${letzte.n} stimmt"
        kopf.first == letzte.n - 1 && kopf.second == letzte.prev ->
            "ABBRUCH – Zeile ${gueltig.size}: Kopf eine Zeile zurück: Schreiben zwischen Zeile und Kopf unterbrochen"
        else -> "BRUCH – Zeile ${gueltig.size}: Kopf (n=${kopf.first}) passt nicht zum Dateiende (n=${letzte.n})"
    }
}

// --- Aufruf ---

val pfad = args.singleOrNull() ?: run {
    System.err.println("Aufruf: tools/protokoll-pruefen.sh <export.zip | protokoll.jsonl>")
    exitProcess(2)
}
val (zeilen, kopf) = try {
    liesEingabe(pfad)
} catch (e: Exception) {
    System.err.println("protokoll-pruefen: ${e.message}: $pfad")
    exitProcess(1)
}
val roh = zeilen.dropLastWhile { it.isEmpty() }
println("protokoll-pruefen: $pfad – ${roh.size} Zeilen" + (kopf?.let { ", Kopf n=${it.first}" } ?: ", ohne Kopf"))
roh.mapNotNull { zeileLesen(it) }.filter { it.typ == "KUERZUNG" }.forEach {
    vermerk(it.inhalt)?.let { v ->
        println("Kürzung: Zeilen ${v.von}–${v.bis} entfernt (${v.anzahl} Zeilen), letzter Hash ${v.letzterHash}")
    }
}
val befund = pruefen(zeilen, kopf)
println(befund)
exitProcess(if (befund.startsWith("INTAKT")) 0 else if (befund.startsWith("ABBRUCH")) 3 else 4)
