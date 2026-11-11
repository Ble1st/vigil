package de.ble1st.vigil.kern.update

import de.ble1st.vigil.kern.betrieb.Integritaet

/**
 * Was über ein Paket bekannt ist – aus der installierten App oder aus der APK-Datei (Warden `data/SelfUpdater.kt`
 * `PaketStand`, Plan §5.4 #63).
 *
 * @property zertifikate SHA-256 (Hex) der Signer des Inhalts (`apkContentsSigners`); leer = unbekannt (⇒ verweigert).
 * @property zertifikatshistorie SHA-256 (Hex) der `signingCertificateHistory` (v3-Signaturschema-Lineage: ältestes
 *   Zertifikat zuerst, das letzte ist der aktuelle Signer – so von der Plattform verifiziert); ohne Rotation nur der
 *   aktuelle Signer (SA-10), leer = keine History (mehrere Signer, unlesbar ⇒ keine Rotation erkennbar, E-103).
 * @property testOnly Manifest `android:testOnly`; Android installiert so eine Datei ohne Sonderrecht nicht.
 * @property debuggable Manifest `android:debuggable`.
 */
data class Paketstand(
    val paket: String,
    val versionCode: Long,
    val versionName: String?,
    val zertifikate: Set<String>,
    val testOnly: Boolean = false,
    val debuggable: Boolean = false,
    val zertifikatshistorie: Set<String> = emptySet(),
)

/** Die Regeln des Selbstupdates in Prüfreihenfolge; [titel] steht auf der Seite `Update` (Klartext je Regel). */
enum class Updateregel(val titel: String) {
    DEVICE_OWNER("Vigil ist Device Owner"),
    INSTALLSPERRE("Keine Installationssperre aktiv"),
    DATEI("Datei lesbar, nicht leer, höchstens 100 MiB"),
    APK("Lesbare App-Datei (APK) mit gültiger Signatur"),
    PAKET("Gleicher Paketname"),
    ZERTIFIKAT("Identisches Signaturzertifikat"),
    TESTVERSION("Keine Test-Version"),
    VERSION("Neuere Version (kein Downgrade, nicht gleich)"),
    HASH("SHA-256 der Kopie unverändert"),
}

/** [ERFUELLT]; [VERLETZT] (auch: nicht lesbar – fail-closed); [OFFEN] = nicht prüfbar, weil eine frühere fehlt. */
enum class Regelstand { ERFUELLT, VERLETZT, OFFEN }

/** Ergebnis einer Regel mit Klartext ([text] ohne Pfade und URIs). */
data class Regelergebnis(val regel: Updateregel, val stand: Regelstand, val text: String)

/**
 * Ergebnis der Prüfung: jede Regel mit Klartext, dazu die Versionen und der SHA-256 der eigenen Kopie (Hash 1).
 * [erlaubt] nur, wenn **jede** Regel erfüllt ist.
 */
data class Updatepruefung(
    val regeln: List<Regelergebnis>,
    val installiert: Paketstand?,
    val kandidat: Paketstand?,
    val groesse: Long,
    val sha256: String?,
) {
    val erlaubt: Boolean get() = regeln.isNotEmpty() && regeln.all { it.stand == Regelstand.ERFUELLT }

    /** Erste verletzte Regel (Grund der Verweigerung), sonst `null`. */
    val verletzt: Regelergebnis? get() = regeln.firstOrNull { it.stand != Regelstand.ERFUELLT }

    /** Kurzform des Hashes zum Wiedererkennen: 16 Zeichen in Vierergruppen und „…“. */
    val hashKurz: String get() = Updateregeln.kurz(sha256)
}

/** Eingaben der reinen Regelprüfung (alles, was gelesen wurde; `null` = nicht lesbar). */
data class Updatelage(
    val eigenesPaket: String,
    val installiert: Paketstand?,
    val kandidat: Paketstand?,
    val groesse: Long,
    val sha256: String?,
    val deviceOwner: Boolean?,
    val installSperre: Boolean?,
    val maxGroesse: Long = Updateregeln.MAX_GROESSE,
    /**
     * Hinterlegter Release-Fingerabdruck (E-98, `BuildConfig.RELEASE_FINGERPRINT`); leer = nicht hinterlegt
     * (Debug-Build) ⇒ keine Lineage-Prüfung (E-103), Verhalten wie bisher.
     */
    val erwarteterFingerabdruck: String = "",
)

/**
 * **Prüfregeln des Selbstupdates, rein** (Plan §4.7/§4.8, #63; Warden `UpdateRegeln`): gleiches Paket, **identisches**
 * Signaturzertifikat (gleiche Signer-Menge; **E-103:** eine v3-Rotation gilt als identisch, wenn die History der
 * Datei ([Paketstand.zertifikatshistorie]) ein Zertifikat trägt, das dem hinterlegten Release-Fingerabdruck
 * ([Updatelage.erwarteterFingerabdruck], E-98) entspricht – ohne hinterlegten Fingerabdruck (Debug) gilt eine
 * Rotation weiter als fremd), **kein Downgrade** (`versionCode` strikt größer), Dateigröße ≤ [MAX_GROESSE], keine
 * Test-Version (eine `debuggable` Datei nur, wenn die installierte App selbst `debuggable` ist – Debug auf Debug),
 * Device Owner, keine Installationssperre (sperrt auch den Device Owner). Jede Unklarheit verletzt die Regel
 * (fail-closed), nie ein stiller Rückfall.
 */
object Updateregeln {
    /** Obergrenze der Datei (Debug-APK rund 30 MB, Release deutlich kleiner). */
    const val MAX_GROESSE: Long = 100L * 1024 * 1024

    @Suppress("CyclomaticComplexMethod") // je Regel ein Zweig, bewusst in einer Tabelle
    fun pruefen(l: Updatelage): Updatepruefung {
        val i = l.installiert
        val k = l.kandidat
        val r = mutableListOf<Regelergebnis>()
        r += when (l.deviceOwner) {
            true -> ok(Updateregel.DEVICE_OWNER, "ja")
            false -> nein(Updateregel.DEVICE_OWNER, "Vigil ist nicht Device Owner – ohne die Rolle nur mit Dialog")
            null -> nein(Updateregel.DEVICE_OWNER, "nicht lesbar")
        }
        r += when (l.installSperre) {
            false -> ok(Updateregel.INSTALLSPERRE, "keine")
            true -> nein(Updateregel.INSTALLSPERRE, "„Installation sperren“ ist aktiv – sperrt auch das Selbstupdate")
            null -> nein(Updateregel.INSTALLSPERRE, "nicht lesbar")
        }
        r += when {
            l.sha256 == null -> nein(Updateregel.DATEI, "Datei nicht lesbar")
            l.groesse <= 0L -> nein(Updateregel.DATEI, "Datei ist leer")
            l.groesse > l.maxGroesse -> nein(Updateregel.DATEI, "Datei größer als ${l.maxGroesse / MIB} MiB")
            else -> ok(Updateregel.DATEI, "${l.groesse} Byte, SHA-256 ${kurz(l.sha256)}")
        }
        r += if (k == null) nein(Updateregel.APK, "keine lesbare APK") else ok(Updateregel.APK, "Version ${version(k)}")
        r += when {
            k == null -> offen(Updateregel.PAKET)
            i == null -> nein(Updateregel.PAKET, "installierte App nicht lesbar")
            k.paket == l.eigenesPaket && i.paket == l.eigenesPaket -> ok(Updateregel.PAKET, k.paket)
            else -> nein(Updateregel.PAKET, "Datei ist „${k.paket}“, nicht ${l.eigenesPaket}")
        }
        r += when {
            k == null || i == null -> offen(Updateregel.ZERTIFIKAT)
            k.zertifikate.isEmpty() || i.zertifikate.isEmpty() ->
                nein(Updateregel.ZERTIFIKAT, "Zertifikat nicht lesbar")
            zertifikateGleich(i.zertifikate, k.zertifikate) ->
                ok(Updateregel.ZERTIFIKAT, liste(k.zertifikate))
            rotationPasst(k.zertifikatshistorie, i.zertifikate, l.erwarteterFingerabdruck) ->
                ok(Updateregel.ZERTIFIKAT, "Rotation laut Release-Fingerabdruck: ${liste(k.zertifikatshistorie)}")
            else -> nein(Updateregel.ZERTIFIKAT, "fremdes Zertifikat ${liste(k.zertifikate)}")
        }
        r += when {
            k == null || i == null -> offen(Updateregel.TESTVERSION)
            k.testOnly -> nein(Updateregel.TESTVERSION, "Datei ist als Test-Version markiert (testOnly)")
            k.debuggable && !i.debuggable -> nein(Updateregel.TESTVERSION, "Datei ist debuggable, die App nicht")
            else -> ok(Updateregel.TESTVERSION, if (k.debuggable) "Debug auf Debug" else "keine")
        }
        r += when {
            k == null || i == null -> offen(Updateregel.VERSION)
            k.versionCode > i.versionCode -> ok(Updateregel.VERSION, "${version(i)} → ${version(k)}")
            k.versionCode == i.versionCode -> nein(Updateregel.VERSION, "gleiche Version ${version(k)}")
            else -> nein(Updateregel.VERSION, "Downgrade: Datei ${version(k)} ist älter als ${version(i)}")
        }
        return Updatepruefung(r, i, k, l.groesse, l.sha256)
    }

    /** Identisch heißt: dieselbe Signer-Menge, Groß-/Kleinschreibung egal; leer ist nie identisch. */
    fun zertifikateGleich(a: Set<String>, b: Set<String>): Boolean =
        a.isNotEmpty() && b.isNotEmpty() && a.map { it.uppercase() }.toSet() == b.map { it.uppercase() }.toSet()

    /**
     * **E-103:** v3-Signaturschema-Lineage – die History ([Paketstand.zertifikatshistorie]) wird akzeptiert, wenn
     * ein Zertifikat ihr dem hinterlegten Release-Fingerabdruck (E-98) entspricht (Format wie
     * [Integritaet.normalisieren]: 64 Hex-Zeichen, Doppelpunkte/Leerzeichen und Groß-/Kleinschreibung egal). Die
     * History ist plattformseitig verifiziert (ältestes Zertifikat zuerst, das letzte ist der aktuelle Signer, jede
     * Stufe vom Vorgänger signiert) – ein fremder Signer kann den Fingerabdruck nicht in seine History einschleusen.
     * Leer oder ungültig ⇒ keine Lineage-Prüfung (N16: Verhalten wie bisher bei einem Fremd-Build ohne
     * hinterlegten Fingerabdruck – „leer“ ist kein Debug-Build, `defaultConfig` setzt den Wert für alle Typen).
     */
    fun historyPasst(history: Set<String>, erwartet: String): Boolean {
        val e = Integritaet.normalisieren(erwartet) ?: return false
        return history.mapNotNull { Integritaet.normalisieren(it) }.contains(e)
    }

    /**
     * **SA-10 (Sicherheitsaudit 11.11.2026, 1.1.16):** die Rotation gilt nur, wenn [historyPasst] **und** jeder Signer
     * der installierten App ([installiert]) in der History der Datei steht – die installierte App muss ein Vorgänger in
     * der Lineage sein (so beschreibt es `docs/RELEASE-SCHLUESSEL.md`). Bis 1.1.15 prüfte die Regel nur den
     * Fingerabdruck in der History; ohne Rotation enthält die History aber schon den aktuellen Signer, eine beliebige
     * mit dem Release-Schlüssel signierte Datei galt dann über einer Debug-/r8test-Installation als „Rotation“
     * (Android lehnte sie danach ab – Vigil sagte es nur nicht selbst).
     */
    fun rotationPasst(history: Set<String>, installiert: Set<String>, erwartet: String): Boolean {
        if (!historyPasst(history, erwartet)) return false
        val lineage = history.mapNotNull { Integritaet.normalisieren(it) }.toSet()
        val vorgaenger = installiert.map { Integritaet.normalisieren(it) }
        return vorgaenger.isNotEmpty() && vorgaenger.all { it != null && it in lineage }
    }

    /** Zweiter Hash-Vergleich (direkt vor `commit`): beide gelesen und gleich, sonst Abbruch. */
    fun hashGleich(erst: String?, zweit: String?): Boolean =
        erst != null && zweit != null && erst.isNotEmpty() && erst.equals(zweit, ignoreCase = true)

    fun version(p: Paketstand): String = "${p.versionName ?: "?"} (${p.versionCode})"

    fun kurz(hex: String?): String = hex?.uppercase()?.take(KURZ)?.chunked(VIERER)?.joinToString(" ")?.plus(" …") ?: "–"

    /**
     * Systemmeldungen können Pfade enthalten (`/data/app/vmdl….tmp`): alles, was wie ein Pfad oder eine URI aussieht,
     * wird ersetzt, der Rest gekürzt (Warden `UpdateRegeln.bereinigen`).
     */
    fun bereinigen(text: String): String =
        text.replace(Regex("""(content|file)://\S+"""), "<uri>")
            .replace(Regex("""(?<![\w])/[\w.\-/]+"""), "<pfad>")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(MAX_MELDUNG)

    private fun liste(z: Set<String>): String = z.sorted().joinToString { kurz(it) }

    private fun ok(r: Updateregel, text: String) = Regelergebnis(r, Regelstand.ERFUELLT, text)

    private fun nein(r: Updateregel, text: String) = Regelergebnis(r, Regelstand.VERLETZT, text)

    private fun offen(r: Updateregel) = Regelergebnis(r, Regelstand.OFFEN, "nicht prüfbar (keine lesbare APK)")

    private const val MIB = 1024L * 1024
    private const val KURZ = 16
    private const val VIERER = 4
    private const val MAX_MELDUNG = 200
}
