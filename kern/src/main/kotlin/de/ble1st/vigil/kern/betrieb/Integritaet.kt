package de.ble1st.vigil.kern.betrieb

import de.ble1st.vigil.kern.ereignis.Meldestufe

/** Ergebnis des Signaturvergleichs (#59, E-98). */
enum class Signaturstatus(val text: String) {
    /** Eigener Signatur-Hash = `BuildConfig.RELEASE_FINGERPRINT`. */
    PASST("Signatur passt zum hinterlegten Release-Fingerabdruck"),

    /** Abweichung im Release ⇒ GEFAHR + Lage „Fremde Signatur“. */
    FREMD("Fremde Signatur – weicht vom hinterlegten Release-Fingerabdruck ab"),

    /** E-98: Datei `tools/release-fingerprint.txt` leer (nur im Debug-Build möglich; der Release bricht ab). */
    KEIN_FINGERABDRUCK("kein Release-Fingerabdruck hinterlegt"),

    /** Hinterlegter Wert ist kein SHA-256 (64 Hex-Zeichen). */
    UNGUELTIG_HINTERLEGT("hinterlegter Release-Fingerabdruck ist kein SHA-256"),

    /** Debug-Build: debug-signiert, Vergleich nur angezeigt, nicht bewertet. */
    NICHT_GEPRUEFT("Debug-Build – debug-signiert, nicht mit dem Release verglichen"),

    /** Eigene Signer nicht lesbar. */
    UNLESBAR("eigene Signatur nicht lesbar"),
}

/** Was die Selbstprüfung liest (`:geraet/Betriebslage`, `BuildConfig`). */
data class Integritaetsfakten(
    /** Build-Typ `release` (nur dort wird die Signatur bewertet; Debug und später `r8test` sind debug-signiert). */
    val releaseBuild: Boolean,
    /** `ApplicationInfo.FLAG_DEBUGGABLE` des laufenden Pakets. */
    val debuggable: Boolean,
    /** `Debug.isDebuggerConnected()`. */
    val debugger: Boolean,
    /** SHA-256 der eigenen Signer (`GET_SIGNING_CERTIFICATES`); `null` = nicht lesbar. */
    val eigeneSigner: Set<String>?,
    /** `BuildConfig.RELEASE_FINGERPRINT` (E-98), leer = nicht hinterlegt. */
    val erwartet: String,
)

/** Ein Befund der Selbstprüfung (Klartext, Stufe). */
data class Integritaetsbefund(val stufe: Meldestufe, val text: String)

/** Ergebnis der Selbstprüfung: Signaturstatus, Befunde, gekürzter eigener Fingerabdruck. */
data class Integritaetsergebnis(
    val signatur: Signaturstatus,
    val befunde: List<Integritaetsbefund>,
    val eigenerKurz: String,
    val hinterlegt: Boolean,
) {
    /** Höchste Stufe, `null` = alles in Ordnung. */
    val stufe: Meldestufe? get() = befunde.map { it.stufe }.maxByOrNull { it.ordinal }

    /** Merkmal für „einmal je Befund melden“ (gleiche Befunde ⇒ gleiches Merkmal). */
    val merkmal: String get() = befunde.joinToString("|") { "${it.stufe}:${it.text}" }

    val text: String get() = if (befunde.isEmpty()) signatur.text else befunde.joinToString("; ") { it.text }
}

/**
 * **Signatur-Selbstprüfung #59** (Warden `data/SelfIntegrity.kt`, E-98), rein: Im Release ist `debuggable` eine
 * **GEFAHR** (APK vermutlich umgepackt, PI-1), ein verbundener Debugger eine **WARNUNG**, ein eigener Signatur-Hash
 * ungleich `BuildConfig.RELEASE_FINGERPRINT` eine **GEFAHR** („Fremde Signatur“). Im Debug-Build sind debuggable und
 * Debugger normal; der Vergleich wird nur angezeigt. Bewusst Hinweis statt Sperre (eine Sperre wäre Scheinsicherheit
 * und könnte bei einem Fehlalarm den Device Owner lahmlegen).
 *
 * **C-15:** Ein `debuggable` **Nicht-Release**-Build, der einen gültigen Release-Fingerabdruck kennt, ist die
 * Einrichtung eines Produktivgeräts mit einem Debug-Build – dessen Debug-Befehle (`FrischePin.bestaetigt`) umgehen die
 * PIN. Das ist eine **WARNUNG** (Markierung statt stiller Bypass; kein Betriebsstopp, aus demselben Grund wie oben).
 */
object Integritaet {
    fun pruefen(f: Integritaetsfakten): Integritaetsergebnis {
        val erwartet = normalisieren(f.erwartet)
        val signatur = signatur(f, erwartet)
        val befunde = buildList {
            if (f.releaseBuild && f.debuggable) {
                add(Integritaetsbefund(Meldestufe.GEFAHR, DEBUGGABLE))
            }
            if (f.releaseBuild && signatur == Signaturstatus.FREMD) {
                add(Integritaetsbefund(Meldestufe.GEFAHR, "Fremde Signatur: ${eigenerKurz(f)} statt ${kurz(erwartet)}"))
            }
            if (f.releaseBuild && signatur in RELEASE_FEHLER) add(Integritaetsbefund(Meldestufe.WARNUNG, signatur.text))
            if (!f.releaseBuild && f.debuggable && erwartet != null) {
                add(Integritaetsbefund(Meldestufe.WARNUNG, DEBUG_BUILD))
            }
            if (f.debugger && f.releaseBuild) {
                add(Integritaetsbefund(Meldestufe.WARNUNG, "Ein Debugger ist mit dem Vigil-Prozess verbunden"))
            }
        }
        return Integritaetsergebnis(signatur, befunde, eigenerKurz(f), erwartet != null)
    }

    private fun signatur(f: Integritaetsfakten, erwartet: String?): Signaturstatus = when {
        f.erwartet.isBlank() -> Signaturstatus.KEIN_FINGERABDRUCK
        erwartet == null -> Signaturstatus.UNGUELTIG_HINTERLEGT
        !f.releaseBuild -> Signaturstatus.NICHT_GEPRUEFT
        f.eigeneSigner.isNullOrEmpty() -> Signaturstatus.UNLESBAR
        f.eigeneSigner.mapNotNull(::normalisieren).contains(erwartet) -> Signaturstatus.PASST
        else -> Signaturstatus.FREMD
    }

    /** 64 Hex-Zeichen (Trenner `:`/Leerzeichen und Groß-/Kleinschreibung egal) ⇒ Großbuchstaben, sonst `null`. */
    fun normalisieren(wert: String?): String? {
        val hex = wert?.replace(":", "")?.replace(" ", "")?.trim()?.uppercase() ?: return null
        return hex.takeIf { it.length == SHA256_HEX && it.all { c -> c in '0'..'9' || c in 'A'..'F' } }
    }

    /** Gekürzt zum Wiedererkennen: die ersten 8 und die letzten 8 Zeichen in Paaren. */
    fun kurz(hex: String?): String {
        val h = normalisieren(hex) ?: return "–"
        return h.take(KURZ).chunked(2).joinToString(":") + " … " + h.takeLast(KURZ).chunked(2).joinToString(":")
    }

    private fun eigenerKurz(f: Integritaetsfakten): String =
        f.eigeneSigner?.sorted()?.joinToString { kurz(it) }?.ifEmpty { null } ?: "–"

    private val RELEASE_FEHLER =
        setOf(Signaturstatus.UNLESBAR, Signaturstatus.UNGUELTIG_HINTERLEGT, Signaturstatus.KEIN_FINGERABDRUCK)
    private const val DEBUGGABLE = "Release-Build ist als debuggable markiert (APK vermutlich umgepackt)"
    private const val DEBUG_BUILD =
        "Debug-Build (debuggable) auf einem Gerät mit hinterlegtem Release-Fingerabdruck: " +
            "Seine Debug-Befehle umgehen die PIN – nicht für den Alltagsbetrieb"
    private const val SHA256_HEX = 64
    private const val KURZ = 8
}
