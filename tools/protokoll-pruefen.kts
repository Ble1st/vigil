import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayInputStream
import java.io.File
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.util.Base64
import java.util.zip.ZipInputStream
import kotlin.system.exitProcess

/**
 * PC-Prüfung eines Vigil-Protokoll-Exports (V-03, Bericht 2026-10-09 §5, Konzept §5c): liest einen Export
 * (ZIP mit protokoll.jsonl + kopf.json, `kern/protokoll/Exportformat`) oder eine reine protokoll.jsonl-Datei
 * und prüft die SHA-256-Kette 1:1 wie `kern/protokoll/Kettenpruefung`. Gleiches JSON wie die App (kotlinx, streng
 * wie `Kette.json`). Der private Schlüssel verlässt das Gerät nie.
 *
 * **N13 Echtheit:** Trägt der Export `schluessel.json` (öffentlicher Schlüssel + Attestierungskette von
 * `vigil_protokoll_sig`, `daten/export/Schluesselbeleg`), prüft das Werkzeug zusätzlich – nur mit JDK-Mitteln
 * (`java.security`, X.509), offline:
 * * jede `sig` (ECDSA P-256/SHA-256 über den Rumpf) und die Export-Signatur (`signatur.json` über
 *   „vigil-export/1\nmanifest\n“ + manifest.json) gegen den exportierten Schlüssel, dazu SHA-256 und Größe jeder
 *   Datei gegen das Manifest (das Manifest prüft es auch ohne Schlüssel);
 * * die Attestierungskette: Signaturen entlang der Kette, Wurzel gegen die gepinnten Google-Wurzeln (dieselben wie
 *   `GoogleAttestierung` in :daten; `--wurzel <pem>` nimmt ausdrücklich weitere an, z. B. die Testwurzel des
 *   Selbsttests), Leaf-Schlüssel = exportierter Schlüssel, `attestationSecurityLevel` TEE/StrongBox, zeitliche
 *   Gültigkeit **zum Erzeugungszeitpunkt** des Schlüssels (`creationDateTime`, sonst erste Zeile; die kurzlebigen
 *   Zwischenzertifikate laufen nach Wochen ab, „heute abgelaufen“ ist darum nur Info);
 * * als Bericht (ohne Einfluss auf den Befund): RootOfTrust (`deviceLocked`, `verifiedBootState`), Patchlevel,
 *   etwaige Geräte-IDs in der Attestierung;
 * * optional die Sperrliste: liegt `attestation-status.json` (Googles Liste, von Hand von
 *   https://android.googleapis.com/attestation/status geladen) neben dem Export, wird jede Seriennummer der Kette
 *   dagegen geprüft; fehlt sie, meldet das Werkzeug „Sperrliste nicht geprüft“.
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
 * * **Löschvermerk (Feature-Test 4, 1.1.4):** Nach „Protokoll löschen“ beginnt die neue Kette mit einer Zeile Typ
 *   SICHERHEIT „Protokoll gelöscht (vorherige Kette: Zeilen n, letzte Laufnummer x, Kopf-Hash h, archivierte Ketten
 *   k[, letzter Export bis Laufnummer e mit Kopf-Hash g])[ – mit gelöscht: …]“ – nur Zahlen und Hashes, keine Inhalte.
 *   Das Werkzeug meldet ihn als Hinweis (Befund und Exit-Code unverändert); „Kopf-Hash“ ist der Hash, den ein
 *   früherer Export als Kopf (`kopf.json`) trägt – die Kopfzeile der Ausgabe nennt ihn dafür mit.
 * * **Abgleich mit dem Löschvermerk (N-B1, Feature-Test 5, 1.1.5):** `--loeschvermerk <export-danach.zip>` stellt
 *   den geprüften (früheren) Export neben den Löschvermerk in Zeile n=1 des anderen Exports – dieselbe Regel wie die
 *   Export-Prüfung am Gerät (`kern/protokoll/Exportpruefung.vorkette`): **passt** (die letzte Zeile ist das Ende der
 *   gelöschten Kette, oder sie ist der Anker des letzten Exports und danach kam nur dessen eigener Exportvermerk),
 *   **Lücke** (Anker stimmt, danach kamen k weitere Zeilen), **nicht prüfbar** (ein älterer Export: der Vermerk nennt
 *   seine letzte Zeile nicht; k Zeilen folgten), **passt NICHT** (gleiche Laufnummer, anderer Hash, oder über das Ende
 *   hinaus). Nur ein Hinweis: Befund und Exit-Code bleiben die des geprüften Exports; die Echtheit des anderen
 *   Exports prüft ein eigener Aufruf.
 *
 * Aufruf: tools/protokoll-pruefen.sh [--wurzel <wurzel.pem>]… [--app-zertifikat <sha256>]… [--geraeteschluessel <id>]
 *   [--loeschvermerk <export-danach.zip>] <export.zip | protokoll.jsonl>
 *   (das Shell-Skript gibt den Release-Fingerabdruck aus tools/release-fingerprint.txt als --app-zertifikat mit)
 * Selbsttest mit den Fixtures: tools/testdaten/protokoll/README.md (`tools/protokoll-pruefen-selbsttest.sh`).
 * Exit: 0 INTAKT · 1 Lesefehler · 2 Aufruf · 3 ABBRUCH · 4 BRUCH (auch: `sig`, Export-Signatur oder Manifest passt
 * nicht) · 5 UNBELEGT (Kette intakt, aber die Echtheit nicht belegt: `schluessel.json` fehlt, Attestierung
 * fehlt/scheitert, Wurzel nicht gepinnt, fremde App, Schlüssel gesperrt). Die letzte Zeile beginnt mit dem Befund.
 *
 * **SA-02 (Sicherheitsaudit 11.11.2026, 1.1.16) – fail-closed:** Die SHA-256-Kette hat keinen Schlüssel; wer
 * Zeilen ändert, rechnet sie samt Kopf neu. INTAKT heißt darum nur noch „Kette intakt **und** Echtheit belegt“:
 * * ein Export **ohne** `schluessel.json` (vor N13 – oder die Datei wurde entfernt) endet mit UNBELEGT (Exit 5),
 *   nicht mehr mit INTAKT;
 * * mit `schluessel.json` fehlen `manifest.json` oder `signatur.json` nie (`Exportformat.zusammenstellen` schreibt
 *   alle drei gemeinsam) – fehlt eines, ist das ein BRUCH;
 * * eine Kette, die `sig`- und `mac`-Zeilen mischt, ist ein BRUCH (Vigil beginnt mit dem ECDSA-Schlüssel immer eine
 *   neue Kette, E-38/E-45) – sonst ließe sich ein Ende als „alter mac“ tarnen;
 * * das ZIP wird mit denselben Grenzen gelesen wie am Gerät (`Exportleser`: 256 Dateien, 32 MiB entpackt).
 * **SA-03:** die Attestierung muss Vigil nennen (`attestationApplicationId`: Paket `de.ble1st.vigil`, Signatur =
 * hinterlegter Release-Fingerabdruck `tools/release-fingerprint.txt` oder `--app-zertifikat`), der Schlüssel muss in
 * der Hardware erzeugt sein (`origin` GENERATED) und signieren dürfen (EC, Zweck SIGN); jedes Zertifikat über dem
 * Leaf muss eine CA sein (`basicConstraints`), und nur das Leaf trägt die Attestierungs-Erweiterung (gegen eine
 * Kette, die ein attestierter Schlüssel selbst verlängert). `--geraeteschluessel <ID>` vergleicht zusätzlich die
 * Schlüssel-ID mit der, die Vigil auf der Seite „Export“ zeigt (Gerätebindung).
 */

val ANFANG = "0".repeat(64)
val PFLICHTFELDER = setOf("n", "wandMs", "laufMs", "typ", "inhalt", "prev")
val ZEILENFELDER = PFLICHTFELDER + setOf("sig", "mac")
val HEX64 = Regex("[0-9a-f]{64}")
val WECHSEL_PRAEFIX = "Protokollschlüssel neu angelegt (E-38, mit PIN und Bestätigungswort)"
val WECHSEL_HASH = Regex("""letzter Hash ([0-9a-f]{64})""")
val WECHSEL_ARCHIV = Regex("""archiviert als (\S+) """)
val LOESCH_PRAEFIX = "Protokoll gelöscht ("
val LOESCH_LETZTE = Regex("""letzte Laufnummer (\d+)""")
val LOESCH_HASH = Regex("""Kopf-Hash ([0-9a-f]{64})""")
val LOESCH_MIT = Regex(""" – mit gelöscht: (.+)$""")
val LOESCH_EXPORT = Regex("""letzter Export bis Laufnummer (\d+) mit Kopf-Hash ([0-9a-f]{64})""")
val JSON = Json

/** SA-02: Grenzen beim Lesen des ZIP – dieselben wie am Gerät (`daten/export/Exportleser`). */
val HOECHST_DATEIEN = 256
val HOECHST_BYTES = 32L * 1024 * 1024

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

/**
 * Eingabe: Zeilen, Kopf (falls vorhanden), die archivierten Ketten (ZIP-Name → Bytes) und alle Dateien des ZIP
 * (für Manifest, Export-Signatur und `schluessel.json`; leer bei reiner JSONL).
 */
class Eingabe(
    val zeilen: List<String>,
    val kopf: Pair<Long, String>?,
    val archiv: Map<String, ByteArray>,
    val dateien: Map<String, ByteArray> = emptyMap(),
)

/** SA-02: höchstens [rest] Bytes aus dem aktuellen ZIP-Eintrag; mehr ⇒ Ausnahme (Schutz vor ZIP-Bomben). */
fun begrenztLesen(zip: ZipInputStream, rest: Long): ByteArray {
    val aus = java.io.ByteArrayOutputStream()
    val puffer = ByteArray(8192)
    var n = zip.read(puffer)
    while (n >= 0) {
        require(aus.size() + n <= rest) { "ZIP entpackt größer als ${HOECHST_BYTES / 1024 / 1024} MiB" }
        aus.write(puffer, 0, n)
        n = zip.read(puffer)
    }
    return aus.toByteArray()
}

/** Liest ZIP-Export (protokoll.jsonl + kopf.json + archiv-Ordner, am Magic "PK" erkannt) oder reine JSONL-Datei. */
fun liesEingabe(pfad: String): Eingabe {
    val bytes = File(pfad).readBytes()
    if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
        var jsonl: ByteArray? = null
        var kopfBytes: ByteArray? = null
        val archiv = mutableMapOf<String, ByteArray>()
        val dateien = linkedMapOf<String, ByteArray>()
        var gesamt = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.filter { !it.isDirectory }.forEach { eintrag ->
                require(dateien.size < HOECHST_DATEIEN) { "mehr als $HOECHST_DATEIEN Dateien im ZIP" }
                val inhalt = begrenztLesen(zip, HOECHST_BYTES - gesamt)
                gesamt += inhalt.size
                require(eintrag.name !in dateien) { "doppelte Datei im ZIP: ${eintrag.name}" }
                dateien[eintrag.name] = inhalt
                when {
                    eintrag.name == "protokoll.jsonl" -> jsonl = inhalt
                    eintrag.name == "kopf.json" -> kopfBytes = inhalt
                    eintrag.name.startsWith("archiv/") -> archiv[eintrag.name.removePrefix("archiv/")] = inhalt
                }
            }
        }
        val zeilenBytes = jsonl ?: throw IllegalArgumentException("ZIP ohne protokoll.jsonl")
        val kopf = kopfBytes?.let { kopf(String(it, Charsets.UTF_8)) }
        return Eingabe(String(zeilenBytes, Charsets.UTF_8).split('\n'), kopf, archiv, dateien)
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
    // SA-02: sig- und mac-Zeilen in einer Kette gibt es nie (E-38/E-45 beginnt eine neue Kette) – Tarnung eines Endes.
    // Nach der Verkettung geprüft, damit eine frühere Bruchstelle zuerst genannt wird (dritter Fehlertestlauf).
    if (gueltig.any { it.sig != null }) {
        val alt = gueltig.indexOfFirst { it.mac != null }
        if (alt >= 0) return "BRUCH – Zeile ${alt + 1}: alter mac in einer signierten Kette"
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

// --- N13 Echtheit: Schlüssel, Signaturen, Manifest, Attestierungskette, Sperrliste ---

/**
 * Gepinnte Google-Hardware-Attestation-Wurzeln: SHA-256 über den DER-`SubjectPublicKeyInfo`, **übernommen aus**
 * `daten/src/main/kotlin/de/ble1st/vigil/daten/schluessel/Attestierung.kt`
 * (`GoogleAttestierung.WURZEL_PUBLIC_KEY_SHA256`,
 * Herkunft dort: RSA-4096-Wurzel `f92009e853b6b045` und EC-Wurzel „Key Attestation CA1“). Gleiches Format
 * (`:`-getrennt); `daten/SchluesselbelegTest` prüft, dass beide Listen gleich sind. Nie aus dem Netz.
 */
val GOOGLE_WURZELN: Set<String> = listOf(
    "fe:b2:ea:75:51:ee:31:6e:d4:bb:44:3c:82:93:b8:84:db:fd:ea:40:b6:03:ee:3e:4f:4a:89:7e:45:80:fb:ae",
    "3e:e4:45:12:a1:af:2b:eb:39:c8:89:49:0c:60:ea:3f:82:e4:3f:5d:5a:55:32:f5:ab:94:19:f6:76:cd:07:ec",
).map { it.replace(":", "") }.toSet()

val ATTEST_OID = "1.3.6.1.4.1.11129.2.1.17"
val VERFAHREN = "SHA256withECDSA"
val SCHLUESSEL_DATEI = "schluessel.json"
val SPERRLISTE = "attestation-status.json"
val UHR_TOLERANZ_MS = 24L * 60 * 60 * 1000

/** Tags der `AuthorizationList` (AOSP `KeyDescription`). */
val TAG_ERZEUGT = 701
val TAG_ROOT_OF_TRUST = 704
val TAG_OS_PATCH = 706
val TAG_VENDOR_PATCH = 718
val TAG_BOOT_PATCH = 719
val ID_TAGS = mapOf(
    710 to "Marke", 711 to "Gerät", 712 to "Produkt", 713 to "Seriennummer", 714 to "IMEI", 715 to "MEID",
    716 to "Hersteller", 717 to "Modell", 723 to "zweite IMEI",
)
val STUFEN = mapOf(0 to "Software", 1 to "TEE", 2 to "StrongBox")

/** SA-03: Tags und Werte der Bindung (AOSP `KeyDescription`/KeyMint `Tag`, `KeyPurpose`, `Algorithm`, `KeyOrigin`). */
val TAG_ZWECK = 1
val TAG_ALGORITHMUS = 2
val TAG_HERKUNFT = 702
val TAG_APP_ID = 709
val ZWECK_SIGN = 2L
val ALGORITHMUS_EC = 3L
val HERKUNFT_ERZEUGT = 0L
val VIGIL_PAKET = "de.ble1st.vigil"
val BOOTZUSTAENDE = listOf("Verified", "SelfSigned", "Unverified", "Failed")

fun sha256(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

fun signaturOk(schluessel: PublicKey, daten: ByteArray, sigB64: String): Boolean = runCatching {
    Signature.getInstance(VERFAHREN).run {
        initVerify(schluessel)
        update(daten)
        verify(Base64.getDecoder().decode(sigB64))
    }
}.getOrDefault(false)

fun objekt(b: ByteArray?): JsonObject? =
    b?.let { runCatching { JSON.parseToJsonElement(String(it, Charsets.UTF_8)).jsonObject }.getOrNull() }

/** Ein DER-Element: erstes Tag-Byte, Tag-Nummer (Langform aufgelöst) und Inhalt. */
class Tlv(val tag: Int, val nummer: Int, val wert: ByteArray)

/** Alle DER-Elemente in [b] hintereinander; wirft bei kaputtem DER (Aufrufer fangen das ab). */
fun derAlle(b: ByteArray): List<Tlv> {
    val aus = mutableListOf<Tlv>()
    var i = 0
    while (i < b.size) {
        val tag = b[i++].toInt() and 0xFF
        var nummer = tag and 0x1F
        if (nummer == 0x1F) {
            nummer = 0
            var gelesen = 0
            do {
                val x = b[i++].toInt() and 0xFF
                nummer = (nummer shl 7) or (x and 0x7F)
                require(++gelesen <= 4) { "DER-Tag zu lang" }
            } while (x and 0x80 != 0)
        }
        var laenge = b[i++].toInt() and 0xFF
        if (laenge and 0x80 != 0) {
            val n = laenge and 0x7F
            require(n in 1..4) { "DER-Länge" }
            laenge = 0
            repeat(n) { laenge = (laenge shl 8) or (b[i++].toInt() and 0xFF) }
        }
        require(laenge >= 0 && i + laenge <= b.size) { "DER-Länge zeigt hinaus" }
        aus += Tlv(tag, nummer, b.copyOfRange(i, i + laenge))
        i += laenge
    }
    return aus
}

fun derZahl(t: Tlv): Long {
    require(t.wert.size in 1..8) { "DER-Zahl" }
    return t.wert.fold(if (t.wert[0] < 0) -1L else 0L) { acc, x -> (acc shl 8) or (x.toLong() and 0xFF) }
}

/** Die gelesene `KeyDescription` (nur, was der Bericht braucht). */
class Attestierungsangaben(
    val version: Long,
    val stufe: Int,
    val keyMintStufe: Int,
    val challengeBytes: Int,
    val uniqueIdBytes: Int,
    val software: List<Tlv>,
    val hardware: List<Tlv>,
)

fun keyDescription(leaf: X509Certificate): Attestierungsangaben? = runCatching {
    val huelle = derAlle(leaf.getExtensionValue(ATTEST_OID)).single()
    require(huelle.tag == 0x04)
    val folge = derAlle(huelle.wert).single()
    require(folge.tag == 0x30)
    val f = derAlle(folge.wert)
    Attestierungsangaben(
        version = derZahl(f[0]),
        stufe = derZahl(f[1]).toInt(),
        keyMintStufe = derZahl(f[3]).toInt(),
        challengeBytes = f[4].wert.size,
        uniqueIdBytes = f[5].wert.size,
        software = derAlle(f[6].wert),
        hardware = derAlle(f[7].wert),
    )
}.getOrNull()

/** Der Inhalt von `EXPLICIT [nummer]` aus einer AuthorizationList; `null` = fehlt oder fremd. */
fun eintrag(liste: List<Tlv>, nummer: Int): Tlv? =
    liste.firstOrNull { it.tag and 0xC0 == 0x80 && it.nummer == nummer }
        ?.let { runCatching { derAlle(it.wert).single() }.getOrNull() }

/** `EXPLICIT [nummer] INTEGER` als Zahl; `null` = fehlt oder fremd. */
fun eintragZahl(liste: List<Tlv>, nummer: Int): Long? =
    eintrag(liste, nummer)?.let { runCatching { derZahl(it) }.getOrNull() }

/** `EXPLICIT [nummer]` als Zahlen: ein `SET OF INTEGER` (Zweck) oder eine einzelne Zahl; `null` = fehlt/fremd. */
fun eintragZahlen(liste: List<Tlv>, nummer: Int): List<Long>? = eintrag(liste, nummer)?.let { t ->
    runCatching { if (t.tag == 0x31) derAlle(t.wert).map(::derZahl) else listOf(derZahl(t)) }.getOrNull()
}

/** SA-03: `attestationApplicationId` – Paketnamen und SHA-256 der Signaturzertifikate (hex, klein). */
class AppKennung(val pakete: List<String>, val signaturen: List<String>)

/**
 * `attestationApplicationId` ([709] EXPLICIT OCTET STRING mit DER von `SEQUENCE { SET OF AttestationPackageInfo
 * { OCTET STRING packageName, INTEGER version }, SET OF OCTET STRING signatureDigest }`); `null` = fehlt/unlesbar.
 */
fun appKennung(a: Attestierungsangaben): AppKennung? = runCatching {
    val huelle = eintrag(a.software, TAG_APP_ID) ?: eintrag(a.hardware, TAG_APP_ID) ?: return null
    require(huelle.tag == 0x04)
    val folge = derAlle(huelle.wert).single()
    require(folge.tag == 0x30)
    val teile = derAlle(folge.wert)
    require(teile.size == 2 && teile[0].tag == 0x31 && teile[1].tag == 0x31)
    val pakete = derAlle(teile[0].wert).map { info ->
        require(info.tag == 0x30)
        val name = derAlle(info.wert).first()
        require(name.tag == 0x04)
        String(name.wert, Charsets.UTF_8)
    }
    val signaturen = derAlle(teile[1].wert).map { d ->
        require(d.tag == 0x04)
        d.wert.joinToString("") { "%02x".format(it) }
    }
    AppKennung(pakete, signaturen)
}.getOrNull()

/**
 * SA-03: bindet den attestierten Schlüssel an Vigil – Paket, App-Signatur ([appZertifikate]: Release-Fingerabdruck
 * bzw. `--app-zertifikat`), im Gerät erzeugt, EC-Signaturschlüssel. Gründe dagegen landen in [unbelegt].
 */
fun bindungPruefen(a: Attestierungsangaben, appZertifikate: Set<String>, unbelegt: MutableList<String>) {
    val app = appKennung(a)
    when {
        app == null -> unbelegt += "Attestierung nennt keine App (attestationApplicationId fehlt oder unlesbar)"
        app.pakete != listOf(VIGIL_PAKET) ->
            unbelegt += "Attestierung nennt eine fremde App (${app.pakete.joinToString().ifEmpty { "keine" }})"
        appZertifikate.isEmpty() ->
            unbelegt += "kein App-Zertifikat hinterlegt (tools/release-fingerprint.txt oder --app-zertifikat)"
        app.signaturen.none { it in appZertifikate } ->
            unbelegt += "App-Signatur der Attestierung (${app.signaturen.joinToString()}) ist nicht das hinterlegte " +
                "App-Zertifikat"
        else -> println("  App: $VIGIL_PAKET, Signatur ${app.signaturen.first { it in appZertifikate }} (hinterlegt)")
    }
    val herkunft = eintragZahl(a.hardware, TAG_HERKUNFT) ?: eintragZahl(a.software, TAG_HERKUNFT)
    if (herkunft != HERKUNFT_ERZEUGT) {
        unbelegt += "Schlüssel nicht im Gerät erzeugt (origin ${herkunft ?: "fehlt"}, erwartet GENERATED)"
    }
    val algorithmus = eintragZahl(a.hardware, TAG_ALGORITHMUS) ?: eintragZahl(a.software, TAG_ALGORITHMUS)
    val zweck = eintragZahlen(a.hardware, TAG_ZWECK) ?: eintragZahlen(a.software, TAG_ZWECK)
    if (algorithmus != ALGORITHMUS_EC || zweck == null || ZWECK_SIGN !in zweck) {
        unbelegt += "Schlüssel ist kein EC-Signaturschlüssel (Algorithmus ${algorithmus ?: "?"}, Zweck ${zweck ?: "?"})"
    }
}

fun zeit(ms: Long): String = Instant.ofEpochMilli(ms).toString()

/** Seriennummer wie in Googles Sperrliste: Hex, klein, ohne führende Nullen. */
fun serie(c: X509Certificate): String = c.serialNumber.toString(16).lowercase()

/**
 * Ergebnis der Echtheitsprüfung: [bruch] = Manipulation belegt (Signatur/Manifest passt nicht) ⇒ BRUCH;
 * [unbelegt] = Gründe, warum die Echtheit nicht belegt ist ⇒ UNBELEGT; [zusammenfassung] für den Befund.
 */
class Echtheit(val bruch: String?, val unbelegt: List<String>, val zusammenfassung: String)

/** SHA-256 und Größe jeder Datei gegen manifest.json; `null` = stimmt oder kein Manifest. */
fun manifestPruefen(dateien: Map<String, ByteArray>): String? {
    val roh = dateien["manifest.json"]
    if (roh == null) {
        if (dateien.isNotEmpty()) println("Manifest: fehlt – Dateien nicht gegen das Manifest geprüft")
        return null
    }
    val liste = objekt(roh)?.get("dateien") as? JsonArray ?: return "manifest.json unlesbar"
    val genannt = mutableSetOf<String>()
    for (e in liste) {
        val o = e as? JsonObject ?: return "manifest.json unlesbar"
        val name = text(o, "name") ?: return "manifest.json unlesbar"
        genannt += name
        val b = dateien[name] ?: return "Datei $name aus dem Manifest fehlt"
        if (sha256(b) != text(o, "sha256") || b.size.toLong() != zahl(o, "bytes")) {
            return "Datei $name passt nicht zum Manifest (SHA-256/Größe)"
        }
    }
    val fremd = dateien.keys - genannt - setOf("manifest.json", "signatur.json")
    if (fremd.isNotEmpty()) return "Datei ${fremd.sorted().first()} steht nicht im Manifest"
    println("Manifest: ${genannt.size} Dateien, SHA-256 und Größe stimmen")
    return null
}

/** Zeilen-`sig` und Export-Signatur gegen den exportierten Schlüssel; liefert Bruch-Grund oder null. */
fun signaturenPruefen(
    schluessel: PublicKey,
    zeilen: List<Zeile>,
    dateien: Map<String, ByteArray>,
    unbelegt: MutableList<String>,
): String? {
    var ok = 0
    for (z in zeilen) {
        val sig = z.sig ?: continue
        val rumpf = "vigil-protokoll/1\n${z.n}\n${z.wandMs}\n${z.laufMs}\n${z.typ}\n${z.prev}\n${z.inhalt}"
        if (!signaturOk(schluessel, rumpf.toByteArray(Charsets.UTF_8), sig)) {
            return "Zeile n=${z.n}: Signatur passt nicht zum exportierten Schlüssel"
        }
        ok++
    }
    val alt = zeilen.count { it.mac != null }
    println("Signaturen: $ok von ${zeilen.size} Zeilen mit dem exportierten Schlüssel geprüft, gültig")
    if (alt > 0) unbelegt += "$alt Zeilen tragen einen alten mac (nicht prüfbar)"
    val manifest = dateien["manifest.json"]
    val signatur = objekt(dateien["signatur.json"])
    when {
        // SA-02: mit schluessel.json schreibt Vigil Manifest und signatur.json immer mit – Fehlen ist Manipulation.
        manifest == null || signatur == null -> return "Manifest oder signatur.json fehlt trotz $SCHLUESSEL_DATEI"
        text(signatur, "manifestSha256") != sha256(manifest) -> return "signatur.json passt nicht zum Manifest"
        text(signatur, "signatur") == null ->
            unbelegt += "Export unsigniert (${text(signatur, "grund") ?: "ohne Grund"})"
        !signaturOk(schluessel, "vigil-export/1\nmanifest\n".toByteArray() + manifest, text(signatur, "signatur")!!) ->
            return "Export-Signatur (signatur.json) passt nicht zum exportierten Schlüssel"
        else -> println("Export-Signatur: gültig (über Format-Kennung + manifest.json)")
    }
    return null
}

/** Bericht zur Attestierungs-Erweiterung (RootOfTrust, Patchlevel, Geräte-IDs) – ändert den Befund nicht. */
fun attestierungBerichten(a: Attestierungsangaben) {
    val uniqueId = if (a.uniqueIdBytes == 0) "leer" else "${a.uniqueIdBytes} Bytes"
    println(
        "  Attestierung v${a.version}: Stufe ${STUFEN[a.stufe] ?: a.stufe}, " +
            "KeyMint ${STUFEN[a.keyMintStufe] ?: a.keyMintStufe}, " +
            "Challenge ${a.challengeBytes} Bytes (Vigil-eigen, Zufall), uniqueId $uniqueId",
    )
    val rot = eintrag(a.hardware, TAG_ROOT_OF_TRUST)?.let { runCatching { derAlle(it.wert) }.getOrNull() }
    if (rot != null && rot.size >= 3) {
        val gesperrt = rot[1].wert.singleOrNull()?.let { it != 0.toByte() }
        val zustand = rot[2].wert.singleOrNull()?.toInt()?.let { BOOTZUSTAENDE.getOrNull(it) }
        println(
            "  RootOfTrust: deviceLocked=${gesperrt ?: "?"}, " +
                "verifiedBootState=${zustand ?: "?"} (Bericht, kein Urteil)",
        )
    } else {
        println("  RootOfTrust: fehlt oder unlesbar")
    }
    val patch = listOf(TAG_OS_PATCH to "System", TAG_VENDOR_PATCH to "Vendor", TAG_BOOT_PATCH to "Boot")
        .joinToString(", ") { (tag, name) -> "$name ${eintragZahl(a.hardware, tag) ?: "?"}" }
    println("  Patchlevel: $patch")
    val ids = ID_TAGS.filterKeys { eintrag(a.hardware, it) != null || eintrag(a.software, it) != null }.values
    println("  Geräte-IDs in der Attestierung: ${if (ids.isEmpty()) "keine" else ids.joinToString()}")
}

/** Attestierungskette prüfen (Signaturen, Wurzel, Leaf = Schlüssel, Stufe, Gültigkeit) – Gründe in [unbelegt]. */
fun kettePruefen(
    kette: List<X509Certificate>,
    schluessel: PublicKey,
    zusatzWurzeln: Set<String>,
    appZertifikate: Set<String>,
    ersatzzeit: Long,
    unbelegt: MutableList<String>,
): String {
    if (kette.isEmpty()) {
        unbelegt += "keine Attestierungskette im Export (Software-Schlüssel/Emulator?)"
        return "ohne Kette"
    }
    println("Attestierungskette: ${kette.size} Zertifikate")
    kette.forEachIndexed { i, c ->
        println(
            "  [$i] ${c.subjectX500Principal.name} – Serie ${serie(c)}, " +
                "gültig ${zeit(c.notBefore.time)} bis ${zeit(c.notAfter.time)}",
        )
    }
    val signaturfehler = (1 until kette.size).firstOrNull { i ->
        runCatching { kette[i - 1].verify(kette[i].publicKey) }.isFailure
    }
    if (signaturfehler != null) unbelegt += "Zertifikat ${signaturfehler - 1} ist nicht vom nächsten signiert"
    // SA-03: über dem Leaf nur CAs, und nur das Leaf trägt die Attestierung – sonst hat ein attestierter Schlüssel
    // (der beliebige Daten signieren kann) die Kette um ein selbst ausgestelltes Leaf verlängert.
    (1 until kette.size).firstOrNull { kette[it].basicConstraints < 0 }?.let {
        unbelegt += "Zertifikat $it ist keine CA (Kette um ein fremdes Leaf verlängert?)"
    }
    (1 until kette.size).firstOrNull { kette[it].getExtensionValue(ATTEST_OID) != null }?.let {
        unbelegt += "Zertifikat $it trägt eine Attestierungs-Erweiterung (nur das Leaf darf)"
    }
    val wurzel = kette.last()
    if (runCatching { wurzel.verify(wurzel.publicKey) }.isFailure) unbelegt += "Wurzel ist nicht selbstsigniert"
    val wurzelSha = sha256(wurzel.publicKey.encoded)
    val wurzelArt = when (wurzelSha) {
        in GOOGLE_WURZELN -> "gepinnte Google-Wurzel"
        in zusatzWurzeln -> "per --wurzel angenommene Wurzel (NICHT Google)"
        else -> {
            unbelegt += "Wurzel nicht gepinnt (Public-Key-SHA-256 $wurzelSha; " +
                "neue Google-Wurzel ⇒ Werkzeug aktualisieren)"
            "fremde Wurzel"
        }
    }
    println("  Wurzel: $wurzelArt")
    val leaf = kette.first()
    if (!leaf.publicKey.encoded.contentEquals(schluessel.encoded)) {
        unbelegt += "Leaf-Schlüssel der Kette ≠ exportierter Schlüssel (fremder Schlüssel)"
    }
    val angaben = keyDescription(leaf)
    if (angaben == null) {
        unbelegt += "Leaf ohne lesbare Attestierungs-Erweiterung"
    } else {
        if (angaben.stufe !in setOf(1, 2)) {
            unbelegt += "Attestierung nicht in Hardware (Stufe ${STUFEN[angaben.stufe] ?: angaben.stufe})"
        }
        attestierungBerichten(angaben)
        bindungPruefen(angaben, appZertifikate, unbelegt)
    }
    // Gültigkeit zum Erzeugungszeitpunkt (creationDateTime; so prüft auch das Gerät bei der Erzeugung).
    val erzeugt = angaben?.let { a -> eintragZahl(a.software, TAG_ERZEUGT) ?: eintragZahl(a.hardware, TAG_ERZEUGT) }
    val t = erzeugt ?: ersatzzeit
    println("  Erzeugt: ${zeit(t)}${if (erzeugt == null) " (geschätzt: keine creationDateTime)" else ""}")
    when {
        kette.any { t > it.notAfter.time } -> unbelegt += "Kette zum Erzeugungszeitpunkt ${zeit(t)} abgelaufen"
        kette.any { t + UHR_TOLERANZ_MS < it.notBefore.time } ->
            unbelegt += "Kette zum Erzeugungszeitpunkt ${zeit(t)} noch nicht gültig"
    }
    val jetzt = System.currentTimeMillis()
    val heuteAbgelaufen = kette.count { jetzt > it.notAfter.time }
    if (heuteAbgelaufen > 0) {
        println(
            "  Hinweis: $heuteAbgelaufen Zertifikat(e) heute abgelaufen – " +
                "bei kurzlebigen Zwischenzertifikaten normal (Info)",
        )
    }
    return wurzelArt
}

/** Sperrliste neben dem Export (Googles `attestation/status`-JSON: `entries` → Seriennummer → status/reason). */
fun sperrlistePruefen(exportDatei: File, kette: List<X509Certificate>, unbelegt: MutableList<String>) {
    val datei = File(exportDatei.absoluteFile.parentFile, SPERRLISTE)
    if (!datei.isFile) {
        println(
            "Sperrliste nicht geprüft: keine $SPERRLISTE neben dem Export " +
                "(von Hand laden: https://android.googleapis.com/attestation/status)",
        )
        return
    }
    val eintraege = objekt(runCatching { datei.readBytes() }.getOrNull())?.get("entries") as? JsonObject
    if (eintraege == null) {
        unbelegt += "Sperrliste $SPERRLISTE unlesbar"
        return
    }
    val gesperrt = eintraege.mapKeys { it.key.lowercase().trimStart('0') }
    val treffer = kette.mapIndexedNotNull { i, c ->
        gesperrt[serie(c).trimStart('0')]?.let { e ->
            val o = e as? JsonObject
            val status = o?.let { text(it, "status") } ?: "?"
            "Zertifikat $i (Serie ${serie(c)}) gesperrt: $status/${o?.let { text(it, "reason") } ?: "?"}"
        }
    }
    unbelegt += treffer
    println("Sperrliste: ${eintraege.size} Einträge, ${kette.size} Zertifikate geprüft, ${treffer.size} gesperrt")
}

fun echtheitPruefen(
    exportDatei: File,
    eingabe: Eingabe,
    zeilen: List<Zeile>,
    zusatzWurzeln: Set<String>,
    appZertifikate: Set<String>,
    geraeteschluessel: String?,
): Echtheit {
    val dateien = eingabe.dateien
    manifestPruefen(dateien)?.let { return Echtheit(it, emptyList(), "") }
    // SA-02: ohne Schlüssel ist die Kette nur unbelegt verkettet (jeder kann sie neu rechnen) – nie INTAKT.
    val roh = dateien[SCHLUESSEL_DATEI]
        ?: return Echtheit(
            null,
            listOf("Export ohne $SCHLUESSEL_DATEI – keine Signatur prüfbar (vor N13 oder entfernt)"),
            "",
        )
    val unbelegt = mutableListOf<String>()
    val beleg = objekt(roh)
    val schluessel = beleg?.let { text(it, "publicKey") }?.let { b64 ->
        runCatching {
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(b64)))
        }.getOrNull()
    } ?: return Echtheit(null, listOf("$SCHLUESSEL_DATEI unlesbar"), "")
    val id = sha256(schluessel.encoded)
    println("Schlüssel: ${text(beleg, "alias") ?: "?"}, ID $id")
    if (text(beleg, "id") != id) unbelegt += "Schlüssel-ID in $SCHLUESSEL_DATEI passt nicht zum Schlüssel"
    // SA-03: Gerätebindung – die ID zeigt Vigil auf der Seite „Export“ (Protokollschlüssel).
    when {
        geraeteschluessel == null -> println(
            "Gerätebindung: nicht geprüft – Schlüssel-ID mit der Seite „Export“ in Vigil vergleichen " +
                "oder --geraeteschluessel <ID> angeben",
        )
        geraeteschluessel == id -> println("Gerätebindung: Schlüssel-ID = --geraeteschluessel")
        else -> unbelegt += "Schlüssel-ID ≠ --geraeteschluessel (Schlüssel eines anderen Geräts)"
    }
    signaturenPruefen(schluessel, zeilen, dateien, unbelegt)?.let { return Echtheit(it, unbelegt, "") }
    val fabrik = CertificateFactory.getInstance("X.509")
    val kette = runCatching {
        (beleg["kette"] as? JsonArray).orEmpty().map { e ->
            val b64 = (e as JsonPrimitive).content
            fabrik.generateCertificate(ByteArrayInputStream(Base64.getDecoder().decode(b64))) as X509Certificate
        }
    }.getOrNull()
    if (kette == null) return Echtheit(null, unbelegt + "Attestierungskette unlesbar", "")
    val ersatz = zeilen.firstOrNull { it.n == 1L }?.wandMs
        ?: objekt(dateien["manifest.json"])?.let { zahl(it, "erstelltWandMs") }
        ?: System.currentTimeMillis()
    val wurzelArt = kettePruefen(kette, schluessel, zusatzWurzeln, appZertifikate, ersatz, unbelegt)
    if (kette.isNotEmpty()) sperrlistePruefen(exportDatei, kette, unbelegt)
    return Echtheit(
        null,
        unbelegt,
        "Echtheit belegt: ${zeilen.count { it.sig != null }} Signaturen + Export-Signatur, " +
            "attestierter Schlüssel, $wurzelArt",
    )
}

/** `--wurzel <pem>`: zusätzliche Wurzeln (SHA-256 des Public Keys) – ausdrücklich angenommen, nie Google. */
fun wurzelnLesen(pfade: List<String>): Set<String> = pfade.flatMap { p ->
    File(p).inputStream().use { CertificateFactory.getInstance("X.509").generateCertificates(it) }
        .map { sha256(it.publicKey.encoded) }
}.toSet()

// --- N-B1 (1.1.5): Abgleich eines früheren Exports mit dem Löschvermerk (wie `Exportpruefung.vorkette`) ---

/** Ist [z] ein Löschvermerk (`Neubeginn.ist`)? */
fun loeschvermerk(z: Zeile): Boolean = z.typ == "SICHERHEIT" && z.inhalt.startsWith(LOESCH_PRAEFIX)

/**
 * Die letzte Zeile [ende] des geprüften Exports gegen den Löschvermerk [v] – gleiche Stufen und Zahlen wie
 * `Exportpruefung.vorkette` in der App (passt, Lücke, nicht prüfbar, passt NICHT).
 */
fun vorkette(v: Zeile, ende: Zeile): String {
    val letzteN = LOESCH_LETZTE.find(v.inhalt)?.groupValues?.get(1)?.toLongOrNull()
    val kopfHash = LOESCH_HASH.find(v.inhalt)?.groupValues?.get(1)
    if (letzteN == null || kopfHash == null) {
        return "nicht prüfbar – bis Laufnummer ${ende.n}; der Löschvermerk nennt kein Ende der gelöschten Kette"
    }
    val h = hash(ende)
    val anker = LOESCH_EXPORT.find(v.inhalt)?.groupValues?.let { (it[1].toLongOrNull() ?: -1L) to it[2] }
    val fremd = "passt NICHT – bis Laufnummer ${ende.n} (andere Kette oder verändert)"
    return when {
        ende.n > letzteN -> fremd
        ende.n == letzteN && h == kopfHash ->
            "passt – bis Laufnummer ${ende.n}, vollständig bis zur Löschung (Ende der Kette)"
        ende.n == letzteN -> fremd
        anker != null && ende.n == anker.first -> when {
            h != anker.second -> fremd
            letzteN - ende.n <= 1 ->
                "passt – bis Laufnummer ${ende.n}, vollständig bis zur Löschung (danach nur sein eigener Exportvermerk)"
            else -> "Lücke – bis Laufnummer ${ende.n} passt zum Löschvermerk, danach " +
                zeilen(letzteN - ende.n - 1, "fehlt", "fehlen", "weitere ") + " (außer seinem Exportvermerk)"
        }
        else -> "nicht prüfbar – bis Laufnummer ${ende.n}, bis zur Löschung " +
            zeilen(letzteN - ende.n, "folgte", "folgten") + "; der Löschvermerk nennt Laufnummer ${ende.n} nicht"
    }
}

/** „folgte 1 Zeile“ / „folgten 3 Zeilen“ (Verb und Wort nach der Zahl). */
fun zeilen(n: Long, eins: String, mehr: String, vor: String = ""): String =
    if (n == 1L) "$eins 1 ${vor}Zeile" else "$mehr $n ${vor}Zeilen"

/** Der Hinweis „Abgleich mit dem Löschvermerk …“ für [gelesen] (geprüfter Export) und den Export [bezugPfad]. */
fun abgleich(bezugPfad: String, gelesen: List<Zeile>, kettenbefund: String): String {
    val ort = "Abgleich mit dem Löschvermerk aus $bezugPfad"
    val bezug = runCatching { liesEingabe(bezugPfad) }.getOrElse { return "$ort: nicht lesbar (${it.message})" }
    val bezugBefund = pruefen(bezug.zeilen, bezug.kopf)
    if (bezugBefund.startsWith("BRUCH")) return "$ort: dessen Kette ist gebrochen – nicht abgeglichen ($bezugBefund)"
    // SA-06 (Fehlertestlauf 12.11.2026): der Vermerk steht in Zeile n=1 oder – nach einer Kürzung – weitergetragen
    // weiter hinten; der erste Löschvermerk der Kette zählt.
    val bezugZeilen = bezug.zeilen.filter { it.isNotEmpty() }.mapNotNull(::zeileLesen)
    val erste = bezugZeilen.firstOrNull(::loeschvermerk) ?: return "$ort: kein Löschvermerk in der Kette"
    if (kettenbefund.startsWith("BRUCH")) return "$ort: übersprungen – die Kette dieses Exports ist gebrochen"
    val ende = gelesen.lastOrNull() ?: return "$ort: dieser Export hat keine lesbare Zeile"
    if (gelesen.any { loeschvermerk(it) && it.inhalt == erste.inhalt }) {
        return "$ort: dieser Export enthält selbst den Löschvermerk (neue Kette) – nichts abzugleichen"
    }
    return "$ort: ${vorkette(erste, ende)}"
}

// --- Aufruf ---

val AUFRUF = "Aufruf: tools/protokoll-pruefen.sh [--wurzel <wurzel.pem>]… [--app-zertifikat <sha256>]… " +
    "[--geraeteschluessel <id>] [--loeschvermerk <export-danach.zip>] <export.zip | protokoll.jsonl>"
val wurzelPfade = mutableListOf<String>()
val positionen = mutableListOf<String>()
var loeschvermerkPfad: String? = null

/** SA-03: SHA-256 eines Zertifikats bzw. einer Schlüssel-ID: 64 Hex-Zeichen, `:`/Leerzeichen und Schreibung egal. */
fun hex64(wert: String): String? = wert.replace(":", "").replace(" ", "").lowercase().takeIf { HEX64.matches(it) }
val appZertifikate = mutableSetOf<String>()
var geraeteschluessel: String? = null
run {
    var i = 0
    while (i < args.size) {
        when {
            args[i] == "--wurzel" && i + 1 < args.size -> {
                wurzelPfade += args[i + 1]
                i += 2
            }
            args[i] == "--loeschvermerk" && i + 1 < args.size && loeschvermerkPfad == null -> {
                loeschvermerkPfad = args[i + 1]
                i += 2
            }
            args[i] == "--app-zertifikat" && i + 1 < args.size -> {
                appZertifikate += hex64(args[i + 1]) ?: run {
                    System.err.println("protokoll-pruefen: --app-zertifikat ist kein SHA-256: ${args[i + 1]}")
                    exitProcess(2)
                }
                i += 2
            }
            args[i] == "--geraeteschluessel" && i + 1 < args.size && geraeteschluessel == null -> {
                geraeteschluessel = hex64(args[i + 1]) ?: run {
                    System.err.println("protokoll-pruefen: --geraeteschluessel ist keine Schlüssel-ID: ${args[i + 1]}")
                    exitProcess(2)
                }
                i += 2
            }
            else -> positionen += args[i++]
        }
    }
}
val pfad = positionen.singleOrNull()?.takeUnless { it.startsWith("--") } ?: run {
    System.err.println(AUFRUF)
    exitProcess(2)
}
val zusatzWurzeln = try {
    wurzelnLesen(wurzelPfade)
} catch (e: Exception) {
    System.err.println("protokoll-pruefen: --wurzel nicht lesbar: ${e.message}")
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
println(
    "protokoll-pruefen: $pfad – ${roh.size} Zeilen" +
        (kopf?.let { ", Kopf n=${it.first}, Kopf-Hash ${it.second}" } ?: ", ohne Kopf"),
)
println(
    "Format: ${gelesen.count { it.sig != null }} Zeilen mit sig (ECDSA), " +
        "${gelesen.count { it.mac != null }} Zeilen mit mac (Alt, vor E-45)" +
        if (SCHLUESSEL_DATEI in eingabe.dateien) "" else "; ohne $SCHLUESSEL_DATEI keine Signaturprüfung am PC",
)
gelesen.filter { it.typ == "KUERZUNG" }.forEach {
    vermerk(it.inhalt)?.let { v ->
        println("Kürzung: Zeilen ${v.von}–${v.bis} entfernt (${v.anzahl} Zeilen), letzter Hash ${v.letzterHash}")
    }
}
// Feature-Test 4 (1.1.4): Löschvermerk nach „Protokoll löschen“ (nur Hinweis, Befund unverändert).
gelesen.filter(::loeschvermerk).forEach { z ->
    val letzteN = LOESCH_LETZTE.find(z.inhalt)?.groupValues?.get(1) ?: "?"
    val kopfHash = LOESCH_HASH.find(z.inhalt)?.groupValues?.get(1) ?: "?"
    // N-B1 (1.1.5): der Anker des letzten Exports (ältere Vermerke haben ihn nicht).
    val export = LOESCH_EXPORT.find(z.inhalt)?.groupValues
        ?.let { "; letzter Export bis Laufnummer ${it[1]}, Kopf-Hash ${it[2]}" } ?: ""
    val mit = LOESCH_MIT.find(z.inhalt)?.groupValues?.get(1)?.let { "; mit gelöscht: $it" } ?: ""
    // SA-06 (1.1.16): nach einer Kürzung trägt der Schreiber den Vermerk als neue Zeile weiter (vor dem
    // Kürzungsvermerk).
    val weiter = gelesen.any { k -> k.typ == "KUERZUNG" && k.n == z.n + 1 }
    // Dritter Fehlertestlauf: ein Vermerk weiter hinten ohne folgende Kürzung hat Vigil nachgetragen (DatenStart,
    // der Vermerk scheiterte zuerst) – signiert wie jede Zeile, also kein eingeschobener.
    val ort = when {
        z.n == 1L -> ""
        weiter -> " (bei einer Kürzung weitergetragen)"
        else -> " (nicht am Anfang der Kette – von Vigil nachgetragen)"
    }
    println(
        "Löschvermerk in Zeile n=${z.n}$ort: vorherige Kette bis Laufnummer $letzteN, Kopf-Hash $kopfHash$export$mit",
    )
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
val kettenbefund = pruefen(zeilen, kopf)
// N-B1 (1.1.5): früherer Export gegen den Löschvermerk eines Exports von danach (nur Hinweis).
loeschvermerkPfad?.let { println(abgleich(it, gelesen, kettenbefund)) }
// N13: Echtheit nur, wenn die Kette nicht schon gebrochen ist (sonst zählt der Bruch).
val echtheit = if (kettenbefund.startsWith("BRUCH")) {
    null
} else {
    echtheitPruefen(File(pfad), eingabe, gelesen, zusatzWurzeln, appZertifikate, geraeteschluessel)
}
val befund = when {
    echtheit == null -> kettenbefund
    echtheit.bruch != null -> "BRUCH – ${echtheit.bruch} (Verkettung allein: ${kettenbefund.substringBefore(" –")})"
    kettenbefund.startsWith("ABBRUCH") -> kettenbefund +
        if (echtheit.unbelegt.isEmpty()) "; ${echtheit.zusammenfassung}" else "; Echtheit nicht belegt"
    echtheit.unbelegt.isNotEmpty() ->
        "UNBELEGT – ${kettenbefund.removePrefix("INTAKT – ")}, " +
            "aber Echtheit nicht belegt: ${echtheit.unbelegt.joinToString("; ")}"
    else -> "$kettenbefund; ${echtheit.zusammenfassung}"
}
println(befund)
exitProcess(
    when {
        befund.startsWith("INTAKT") -> 0
        befund.startsWith("ABBRUCH") -> 3
        befund.startsWith("UNBELEGT") -> 5
        else -> 4
    },
)
