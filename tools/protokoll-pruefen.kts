import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.system.exitProcess

/**
 * PC-Prüfung eines Vigil-Protokoll-Exports (V-03, Bericht 2026-10-09 §5, Konzept §5c): liest einen Export
 * (ZIP mit protokoll.jsonl + kopf.json, `kern/protokoll/Exportformat`) oder eine reine protokoll.jsonl-Datei
 * und prüft die SHA-256-Kette 1:1 wie `kern/protokoll/Kettenpruefung` – ohne Schlüssel: die Signaturprüfung
 * (ECDSA P-256, Keystore-Schlüsselpaar `vigil_protokoll_sig`, E-45) bleibt am Gerät, der private Schlüssel
 * verlässt es nie. Gleiches JSON wie die App (kotlinx, streng wie `Kette.json`).
 *
 * Schema und Kette aus `kern/protokoll/Kette.kt` (E-45, seit 0.9.3):
 * * Zeile = {n, wandMs, laufMs, typ, inhalt, prev} plus **genau eines** der Auth-Felder `sig` (ECDSA,
 *   Base64; aktuelle Zeilen) oder `mac` (HMAC-SHA256, Base64; nur archivierte Ketten vor E-45). Beide oder
 *   keines ⇒ Zeile unlesbar (wie `Kette.lesen`); ein Auth-Feld `null` gilt als nicht gesetzt.
 * * hash = SHA-256("vigil-protokoll/1\n" + n + "\n" + wandMs + "\n" + laufMs + "\n" + typ + "\n" + prev + "\n"
 *   + inhalt + "\n" + auth) mit auth = sig ?: mac (`Kette.hash`/`Kette.auth`). Das Rumpf-Layout ist seit V1
 *   unverändert, das Auth-Feld liegt außerhalb des Rumpfes und wird beim Hash angehängt – so bleibt die
 *   SHA-256-Verkettung archivierter Alt-Ketten (mac) prüfbar.
 * * Erste Zeile n=1 mit prev = 64 Nullen, oder gekürzter Anfang, den ein verketteter Kürzungsvermerk genau
 *   belegt (bis = n−1, letzterHash = prev); Laufnummern lückenlos aufsteigend; nur die letzte Zeile darf
 *   unlesbar sein (Abbruch); der Kopf (kopf.json: v=1, n, hash) bestätigt das Dateiende.
 * * Ohne auswertbaren Kopf (reine JSONL) ist das Dateiende nicht bestätigt → ABBRUCH, nie INTAKT.
 * * **Migration (E-38/E-45):** Beginnt die Kette mit einem Schlüsselwechsel-Vermerk (Typ SICHERHEIT,
 *   „Protokollschlüssel neu angelegt …“, nennt Archivname und letzten Hash der alten Kette), meldet das
 *   Werkzeug ihn und – bei einem ZIP-Export – prüft das mitgelieferte Archiv `archiv/<name>` auf dieselbe Weise
 *   (SHA-256-Kette, letzter Hash gegen den Vermerk). Diese Archiv-Hinweise ändern den Befund und den Exit-Code
 *   **nicht**: die alte Kette ist „unprüfbar archiviert“ (kein Schlüssel für ihre Signaturen/MACs).
 *
 * Aufruf: tools/protokoll-pruefen.sh <export.zip | protokoll.jsonl>
 * Selbsttest mit den Fixtures: tools/testdaten/protokoll/README.md (`tools/protokoll-pruefen-selbsttest.sh`).
 * Exit: 0 INTAKT · 1 Lesefehler · 2 Aufruf · 3 ABBRUCH · 4 BRUCH; die letzte Zeile beginnt mit dem Befund.
 */

val ANFANG = "0".repeat(64)
val PFLICHTFELDER = setOf("n", "wandMs", "laufMs", "typ", "inhalt", "prev")
val ZEILENFELDER = PFLICHTFELDER + setOf("sig", "mac")
val HEX64 = Regex("[0-9a-f]{64}")
val WECHSEL_PRAEFIX = "Protokollschlüssel neu angelegt (E-38, mit PIN und Bestätigungswort)"
val WECHSEL_HASH = Regex("""letzter Hash ([0-9a-f]{64})""")
val WECHSEL_ARCHIV = Regex("""archiviert als (\S+) """)
val JSON = Json

/** Eine gelesene Kettenzeile (Felder wie `Kettenzeile`): [sig] oder [mac] ist gesetzt, nie beide. */
class Zeile(
    val n: Long,
    val wandMs: Long,
    val laufMs: Long,
    val typ: String,
    val inhalt: String,
    val prev: String,
    val sig: String?,
    val mac: String?,
) {
    /** `Kette.auth`: Signatur (E-45) oder alter HMAC. */
    val auth: String get() = sig ?: mac ?: ""
}

/** Ein Kürzungsvermerk (`Kuerzungsvermerk`: von, bis, anzahl, letzterHash). */
class Vermerk(val von: Long, val bis: Long, val anzahl: Long, val letzterHash: String)

/** Zahl (unquotiert, ganzzahlig); alles andere – auch Objekte/Arrays – ist null, nie eine Ausnahme. */
fun zahl(o: JsonObject, k: String): Long? =
    (o[k] as? JsonPrimitive)?.let { if (it is JsonNull || it.isString) null else it.longOrNull }

/** String (quotiert); alles andere ist null. */
fun text(o: JsonObject, k: String): String? =
    (o[k] as? JsonPrimitive)?.let { if (it !is JsonNull && it.isString) it.content else null }

/** Auth-Feld: fehlt (`null`), JSON-null (`null`), String (Wert) oder falscher Typ (`FALSCH`). */
val FALSCH = "\u0000falsch"

fun authFeld(o: JsonObject, k: String): String? {
    val v = o[k] ?: return null
    val p = v as? JsonPrimitive ?: return FALSCH
    return when {
        p is JsonNull -> null
        p.isString -> p.content
        else -> FALSCH
    }
}

/** `Kette.lesen`: null bei Null-Bytes, fremdem JSON, Zusatz-/Fehlschlüsseln, falschen Typen oder Auth-Feldern ≠ genau eines. */
fun zeileLesen(zeile: String): Zeile? {
    if ('\u0000' in zeile) return null
    val o = runCatching { JSON.parseToJsonElement(zeile).jsonObject }.getOrNull() ?: return null
    // Kette.json: ignoreUnknownKeys = false; n..prev ohne Default, sig/mac optional.
    if (!o.keys.containsAll(PFLICHTFELDER) || !ZEILENFELDER.containsAll(o.keys)) return null
    val n = zahl(o, "n") ?: return null
    val wandMs = zahl(o, "wandMs") ?: return null
    val laufMs = zahl(o, "laufMs") ?: return null
    val typ = text(o, "typ") ?: return null
    val inhalt = text(o, "inhalt") ?: return null
    val prev = text(o, "prev") ?: return null
    val sig = authFeld(o, "sig")
    val mac = authFeld(o, "mac")
    if (sig == FALSCH || mac == FALSCH) return null
    // Genau eines der Auth-Felder (E-45), nicht leer.
    if ((sig == null) == (mac == null) || (sig ?: mac).isNullOrEmpty()) return null
    if (n < 1 || !HEX64.matches(prev)) return null
    return Zeile(n, wandMs, laufMs, typ, inhalt, prev, sig, mac)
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

/** `Kette.rumpf`/`Kette.hash`: SHA-256 (hex) über Rumpf + "\n" + Auth-Feld (`sig`, sonst alt `mac`). */
fun hash(z: Zeile): String {
    val rumpf = "vigil-protokoll/1\n${z.n}\n${z.wandMs}\n${z.laufMs}\n${z.typ}\n${z.prev}\n${z.inhalt}"
    val d = MessageDigest.getInstance("SHA-256")
    d.update(rumpf.toByteArray(Charsets.UTF_8))
    d.update("\n${z.auth}".toByteArray(Charsets.UTF_8))
    return d.digest().joinToString("") { "%02x".format(it) }
}

/** Eingabe: Zeilen, Kopf (falls vorhanden) und die archivierten Ketten (ZIP-Name → Bytes, nur bei ZIP). */
class Eingabe(val zeilen: List<String>, val kopf: Pair<Long, String>?, val archiv: Map<String, ByteArray>)

/** Liest ZIP-Export (protokoll.jsonl + kopf.json + archiv-Ordner, am Magic "PK" erkannt) oder reine JSONL-Datei. */
fun liesEingabe(pfad: String): Eingabe {
    val bytes = File(pfad).readBytes()
    if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
        var jsonl: ByteArray? = null
        var kopfBytes: ByteArray? = null
        val archiv = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { eintrag ->
                when {
                    eintrag.name == "protokoll.jsonl" -> jsonl = zip.readBytes()
                    eintrag.name == "kopf.json" -> kopfBytes = zip.readBytes()
                    eintrag.name.startsWith("archiv/") && !eintrag.isDirectory ->
                        archiv[eintrag.name.removePrefix("archiv/")] = zip.readBytes()
                }
            }
        }
        val zeilenBytes = jsonl ?: throw IllegalArgumentException("ZIP ohne protokoll.jsonl")
        val kopf = kopfBytes?.let { kopf(String(it, Charsets.UTF_8)) }
        return Eingabe(String(zeilenBytes, Charsets.UTF_8).split('\n'), kopf, archiv)
    }
    return Eingabe(String(bytes, Charsets.UTF_8).split('\n'), null, emptyMap())
}

/** `Kettenpruefung.pruefen` ohne Schlüssel (nur Laufnummern, SHA-256-Verkettung und Kopf; sig/mac unberührt). */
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
val eingabe = try {
    liesEingabe(pfad)
} catch (e: Exception) {
    System.err.println("protokoll-pruefen: ${e.message}: $pfad")
    exitProcess(1)
}
val zeilen = eingabe.zeilen
val kopf = eingabe.kopf
val roh = zeilen.dropLastWhile { it.isEmpty() }
val gelesen = roh.mapNotNull { zeileLesen(it) }
println("protokoll-pruefen: $pfad – ${roh.size} Zeilen" + (kopf?.let { ", Kopf n=${it.first}" } ?: ", ohne Kopf"))
println(
    "Format: ${gelesen.count { it.sig != null }} Zeilen mit sig (ECDSA), " +
        "${gelesen.count { it.mac != null }} Zeilen mit mac (Alt, vor E-45); Signaturen werden am PC nicht geprüft",
)
gelesen.filter { it.typ == "KUERZUNG" }.forEach {
    vermerk(it.inhalt)?.let { v ->
        println("Kürzung: Zeilen ${v.von}–${v.bis} entfernt (${v.anzahl} Zeilen), letzter Hash ${v.letzterHash}")
    }
}
// Migration (E-38/E-45): Schlüsselwechsel-Vermerke und – bei ZIP – das mitgelieferte Archiv (nur Hinweise).
gelesen.filter { it.typ == "SICHERHEIT" && it.inhalt.startsWith(WECHSEL_PRAEFIX) }.forEach { z ->
    val archivName = WECHSEL_ARCHIV.find(z.inhalt)?.groupValues?.get(1)
    val letzterHash = WECHSEL_HASH.find(z.inhalt)?.groupValues?.get(1)
    println("Schlüsselwechsel in Zeile n=${z.n}: alte Kette ${archivName ?: "?"}, letzter Hash ${letzterHash ?: "?"}")
    val jsonl = archivName?.let { eingabe.archiv[it] }
    if (archivName != null && jsonl != null) {
        val aZeilen = String(jsonl, Charsets.UTF_8).split('\n')
        val aKopf = eingabe.archiv[archivName.removeSuffix(".jsonl") + ".kopf.json"]
            ?.let { kopf(String(it, Charsets.UTF_8)) }
        val aLetzte = aZeilen.dropLastWhile { it.isEmpty() }.asReversed().firstNotNullOfOrNull { zeileLesen(it) }
        val hashOk = aLetzte?.let { hash(it) } == letzterHash
        println(
            "  Archiv $archivName: ${pruefen(aZeilen, aKopf)}; letzter Hash " +
                (
                    if (hashOk) {
                        "passt zum Vermerk"
                    } else {
                        "passt NICHT zum Vermerk (Hinweis, alte Kette unprüfbar archiviert)"
                    }
                    ),
        )
    } else if (archivName != null) {
        println("  Archiv $archivName nicht im Export enthalten (nicht geprüft)")
    }
}
val befund = pruefen(zeilen, kopf)
println(befund)
exitProcess(if (befund.startsWith("INTAKT")) 0 else if (befund.startsWith("ABBRUCH")) 3 else 4)
