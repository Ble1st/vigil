package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.ports.Appstand

/**
 * Woher eine App kam (Warden `AppScanner.isSideloadInstaller`, `TRUSTED_STORES`). [text] ist der Klartext in den
 * Einzelheiten einer Meldung ([Appdetail]; E-1, Emulator-Nachtest 3 24.10.2026: vorher der Enum-Name `sideload`) –
 * wörtlich wie die Seite Apps (`apps_quelle_*`).
 */
enum class Appquelle(val text: String) {
    /** Ein bekannter App-Store (Play, F-Droid, …). */
    STORE("App-Store"),

    /** Von Hand: kein Installer, Paketinstaller/adb, oder Android meldet „lokale/heruntergeladene Datei“. */
    SIDELOAD("von Hand installiert"),

    /** Ein anderer, unbekannter Installer (z. B. Umzugs-App) – bewusst **kein** Sideload (Warden). */
    ANDERE("anderer Installer"),

    /**
     * B-2 (Emulatortest 23.10.2026): vorinstallierte System-App (Systemabbild, `FLAG_SYSTEM`) ohne Installer bzw. nur
     * von Paketinstaller/adb aktualisiert – vorher als „von Hand installiert“ angezeigt. Kein Befund (System-Apps
     * haben nie Befunde, [AppBewerter]); ein Update über einen App-Store bleibt [STORE].
     */
    SYSTEM("vorinstalliert (System)"),
}

/**
 * Eine installierte App, wie der App-Leser (`:waechter/AppLeser`) sie sieht – nur lesend erhoben.
 *
 * @property installer Installer-Paket bzw. Update-Eigentümer (Anzeige); `null` = keiner.
 * @property startsymbol hat eine Activity mit `CATEGORY_LAUNCHER`.
 * @property bedienungshilfe deklariert einen Dienst mit `BIND_ACCESSIBILITY_SERVICE`.
 * @property overlay fordert `SYSTEM_ALERT_WINDOW` an.
 * @property admin deklariert einen Empfänger mit `BIND_DEVICE_ADMIN`.
 * @property installieren fordert `REQUEST_INSTALL_PACKAGES` an (#6 meldet die **erteilte** Erlaubnis).
 * @property angefordert angeforderte gefährliche Rechte (Grundlage „neue Rechte bei Update“, #13).
 * @property gewaehrt davon gewährte (Berechtigungs-Wächter #15).
 * @property signatur W-10: SHA-256 des Signaturzertifikats (Hex); `null` = nicht lesbar (oder System-App).
 * @property herkunft Installer-Herkunft (`getInstallSourceInfo`: installierend, anstoßend, Ursprung) für den Wächter
 *   Installer-Herkunft – derselbe Leseaufruf wie [installer]/[quelle], kein zweiter Leser.
 * @property aktualisiertMs `PackageInfo.lastUpdateTime` (Schlüssel des Tracker-Scan-Zwischenspeichers).
 * @property apks Pfade der APK-Dateien (Basis + Splits) für den Tracker-Scan; leer = unbekannt.
 */
data class App(
    val paket: String,
    val name: String,
    val system: Boolean,
    val installer: String? = null,
    val quelle: Appquelle = Appquelle.STORE,
    val startsymbol: Boolean = true,
    val bedienungshilfe: Boolean = false,
    val overlay: Boolean = false,
    val admin: Boolean = false,
    val installieren: Boolean = false,
    val angefordert: Set<String> = emptySet(),
    val gewaehrt: Set<String> = emptySet(),
    val signatur: String? = null,
    val herkunft: Installerherkunft = Installerherkunft(),
    val aktualisiertMs: Long = 0L,
    val apks: List<String> = emptyList(),
)

/**
 * Befunde der App-Prüfung #13/#14 (Warden `ScannedApp.suspicionFlags`, `checkRequestedPermissions`). [text] steht im
 * Satz der Meldung und im Entprell-Schlüssel (`befund`) – nie ändern; [kurz] ist der Stichpunkt in den Einzelheiten
 * ([Appdetail], E-1: vorher der Enum-Name).
 */
enum class Appbefund(val text: String, val kurz: String) {
    SIDELOAD("wurde ohne App-Store installiert", "ohne App-Store"),
    KEIN_STARTSYMBOL("hat kein Startsymbol", "ohne Startsymbol"),
    BEDIENUNGSHILFE("bringt eine Bedienungshilfe mit", "Bedienungshilfe"),
    OVERLAY("fordert „Über anderen Apps einblenden“ an", "Über anderen Apps einblenden"),
    ADMIN("bringt einen Geräteadministrator mit", "Geräteadministrator"),
    INSTALLIEREN("fordert „Unbekannte Apps installieren“ an", "Unbekannte Apps installieren"),
    NEUE_RECHTE("fordert nach einem Update neue gefährliche Rechte an", "neue gefährliche Rechte"),
}

/**
 * **E-1 (Emulator-Nachtest 3, 24.10.2026): Einzelheiten einer Meldung `APP_AUFFAELLIG`** (Nutzlast `detail`). Bis
 * 1.0.6 standen dort das Paket (doppelt: Meldetexte setzt `Paket …` aus `paket` davor), die Quelle als Enum-Name und
 * die Befunde als Enum-Namen (`Paket p · Quelle keine (sideload) · Befunde SIDELOAD, OVERLAY`) – auch deutsch. Jetzt
 * Klartext ohne Paket: `Quelle: kein Installer (von Hand installiert) · Befunde: ohne App-Store, …`. Die Oberfläche
 * übersetzt die Teile über die Kern-Vorlagen; [lesbar] bringt gespeicherte Zeilen der Altform (Protokoll, nie
 * umgeschrieben) beim **Anzeigen** in dieselbe Form. Entprell-Schlüssel und Merkmal hängen nicht am Detail.
 */
object Appdetail {
    /** Die Einzelheiten zu [a] mit [befunde] und den nach einem Update neu angeforderten Rechten [neueRechte]. */
    fun text(a: App, befunde: Set<Appbefund>, neueRechte: Set<String>): String = listOfNotNull(
        quelle(a.installer, a.quelle),
        befunde(befunde),
        neueRechte.takeIf { it.isNotEmpty() }?.let { r -> rechte(r.joinToString { AppBewerter.kurz(it) }) },
    ).joinToString(TRENNER)

    /**
     * Altform bis 1.0.6 → heutige Form, Teil für Teil; ein Teil, der nicht passt, bleibt wörtlich (nie ein falscher
     * Text). Das Paket fällt weg (steht in `paket`).
     */
    fun lesbar(detail: String): String = detail.split(TRENNER).mapNotNull { teil ->
        ALT_QUELLE.matchEntire(teil)?.let { m ->
            val q = Appquelle.entries.firstOrNull { it.name.lowercase() == m.groupValues[2] }
            q?.let { quelle(m.groupValues[1].takeIf { i -> i != ALT_KEINE }, it) }
        } ?: ALT_BEFUNDE.matchEntire(teil)?.let { m ->
            val namen = m.groupValues[1].split(", ")
            val b = namen.mapNotNull { n -> Appbefund.entries.firstOrNull { it.name == n } }
            b.takeIf { it.size == namen.size }?.let { befunde(it.toSet()) }
        } ?: ALT_RECHTE.matchEntire(teil)?.let { rechte(it.groupValues[1]) }
            ?: teil.takeUnless { ALT_PAKET.matches(it) }
    }.joinToString(TRENNER)

    private fun quelle(installer: String?, q: Appquelle) = "Quelle: ${installer ?: KEIN_INSTALLER} (${q.text})"

    private fun befunde(b: Set<Appbefund>) = "Befunde: ${b.sorted().joinToString { it.kurz }}"

    private fun rechte(r: String) = "neu angefordert: $r"

    /** Ohne Installer (adb, Datei) – Klartext statt der Altform „keine“. */
    const val KEIN_INSTALLER: String = "kein Installer"
    private const val TRENNER = " · "
    private const val ALT_KEINE = "keine"
    private val ALT_QUELLE = Regex("Quelle (.+) \\(([a-z]+)\\)")
    private val ALT_BEFUNDE = Regex("Befunde ([A-Z_, ]+)")
    private val ALT_RECHTE = Regex("neu angefordert (.+)")
    private val ALT_PAKET = Regex("Paket \\S+")
}

/** Der Bewerter der App-Prüfung (rein). System-Apps haben nie Befunde (Warden: ~300 Fehlalarme ohne diese Regel). */
object AppBewerter {
    /** Befunde von [a]; [vorher] = beim letzten Lauf angeforderte gefährliche Rechte (`null` = unbekannt). */
    fun befunde(a: App, vorher: Set<String>?): Set<Appbefund> {
        if (a.system) return emptySet()
        return buildSet {
            if (a.quelle == Appquelle.SIDELOAD) add(Appbefund.SIDELOAD)
            if (!a.startsymbol) add(Appbefund.KEIN_STARTSYMBOL)
            if (a.bedienungshilfe) add(Appbefund.BEDIENUNGSHILFE)
            if (a.overlay) add(Appbefund.OVERLAY)
            if (a.admin) add(Appbefund.ADMIN)
            if (a.installieren) add(Appbefund.INSTALLIEREN)
            if (vorher != null && neueRechte(a, vorher).isNotEmpty()) add(Appbefund.NEUE_RECHTE)
        }
    }

    fun neueRechte(a: App, vorher: Set<String>): Set<String> = (a.angefordert - vorher).toSortedSet()

    /** Verdächtig im Sinn des Berechtigungs-Wächters: mindestens ein bleibender Befund (ohne „neue Rechte“). */
    fun verdaechtig(a: App): Boolean = (befunde(a, null) - Appbefund.NEUE_RECHTE).isNotEmpty()

    /** Kurzname eines Rechts für Texte: `android.permission.CAMERA` → `CAMERA`. */
    fun kurz(recht: String): String = recht.substringAfterLast('.')
}

/** Was die App-Wächter außer Leser und Umgebung brauchen (verdrahtet in `:app/Dienste`). */
class Appquellen(
    val leser: WaechterLeser<List<App>>,
    val stand: () -> Appstand,
    val eigenesPaket: String,
    val mitteilen: (Mitteilung) -> Unit,
    /** W-10: gespeicherten Appstand lesen-ändern-schreiben (auf dem Strang); Standard: nichts speichern. */
    val aendern: ((Appstand) -> Appstand) -> Unit = {},
) {
    /**
     * W-10: Pflegt den gespeicherten Stand ([Appbindung.pflegen]: Deinstalliertes vergessen, Signaturdigests
     * nachtragen) und liefert den **wirksamen** Stand – Vertrauen und Freigabe nur, wo das Signaturzertifikat noch
     * zum gespeicherten passt ([Appbindung.gebunden]). Ein Schreibfehler ändert am Ergebnis nichts.
     */
    fun gepflegt(stand: Appstand, apps: List<App>): Appstand {
        val neu = Appbindung.pflegen(stand, apps)
        if (neu != stand) runCatching { aendern { s -> Appbindung.pflegen(s, apps) } }
        return Appbindung.gebunden(neu, apps)
    }
}

/**
 * **Zero-Trust #12** (`app_allowlist_suspension`, nur wenn im Soll – Festung; Warden `AppAllowlistGuardManager`):
 * jede **neu** installierte Dritt-App wird sofort pausiert – über den **Änderungspfad** ([pausieren] erteilt
 * `Auftrag.Pakete(pausieren, REAKTION)`; L3 schützt Notfall-, Telefon-, Startbildschirm-, Tastatur-, Installer-Pakete
 * und Vigil). Grundlinie = Pakete beim Einschalten (nie rückwirkend, Warden); der **Nachhol-Abgleich** (Dienststart,
 * 6 h, jedes Paket-Signal) prüft jede unbekannte Nicht-System-App so, als wäre sie gerade installiert. Ausgenommen:
 * System-Apps, Vigil, freigegebene und vertraute Apps, [geschuetzt] (SMS-Rolle). Pausiert ⇒ Mitteilung WARNUNG
 * „Neue App pausiert“ mit „Freigeben“ (Seite Apps; Freigabe nur mit frischer PIN, `Auftrag.Pakete(freigeben)`).
 * Das **Ereignis** zur App liefert die App-Prüfung (#13/#14), nicht dieser Wächter.
 */
class ZeroTrustWaechter(
    private val q: Appquellen,
    private val u: Waechterumgebung,
    private val aktiv: () -> Boolean,
    private val geschuetzt: () -> Set<String>,
    private val pausieren: (String) -> Ergebnis,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.ZERO_TRUST

    override fun laufen(): Laufbericht {
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        // W-07: ein Lesefehler beim Soll ist **nicht** „aus“ – die Grundlinie bleibt, der Lauf zählt als Ausfall.
        val soll = runCatching(aktiv).getOrNull()
        val an = soll == true
        val apps = if (an) runCatching { q.leser.lesen() }.getOrNull() else null
        val stand = if (an) runCatching(q.stand).getOrNull()?.let { s -> apps?.let { q.gepflegt(s, it) } } else null
        return when {
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            soll == null -> u.ausfall(waechter, "Soll nicht lesbar – Grundlinie bleibt")
            !an -> aus(alle)
            apps == null -> u.ausfall(waechter, "Apps nicht lesbar")
            stand == null -> u.ausfall(waechter, "App-Listen nicht lesbar")
            else -> abgleichen(alle, apps, stand)
        }
    }

    private fun abgleichen(alle: Grundlinien, apps: List<App>, stand: Appstand): Laufbericht {
        val installiert = apps.mapTo(sortedSetOf()) { it.paket }
        val alt = alle.von(waechter)
        if (alt == null) {
            val ok = u.ablage.schreiben(alle.mit(waechter, Grundlinie(installiert, gesetztWandMs = u.uhr.wandMs())))
            u.zustand(waechter, "Zero-Trust an: ${installiert.size} Pakete als Grundlinie (nie rückwirkend)")
            return abschluss(ok.isSuccess, "Grundlinie gesetzt (${installiert.size} Pakete)")
        }
        val ausgenommen = stand.freigegeben + stand.vertraut + runCatching(geschuetzt).getOrDefault(emptySet())
        val neu = ZeroTrust.kandidaten(apps, alt.bekannt, ausgenommen, q.eigenesPaket)
        val gescheitert = neu.filterNot { behandeln(it) }.mapTo(sortedSetOf()) { it.paket }
        val bekannt = installiert - gescheitert
        val ok = u.ablage.schreiben(alle.mit(waechter, alt.copy(bekannt = bekannt))).isSuccess
        return if (gescheitert.isNotEmpty()) {
            u.ausfall(waechter, "Pausieren gescheitert: ${Appnamen.liste(gescheitert)}")
        } else {
            abschluss(ok, "${apps.size} Apps, neu ${neu.size}, bekannt ${bekannt.size}")
        }
    }

    /**
     * Eine neue App pausieren; `false` = nicht beurteilbar (Fakten, Protokoll, Ausnahme) – sie bleibt unbekannt, der
     * nächste Lauf versucht es erneut. Lehnt Android selbst ab, gilt sie als behandelt (Warden: einmal vermerkt).
     */
    private fun behandeln(a: App): Boolean = when (val e = runCatching { pausieren(a.paket) }.getOrNull()) {
        is Ergebnis.Ausgefuehrt -> {
            if (e.abbruch == null) {
                u.zustand(waechter, "neue App pausiert: ${a.paket}")
                q.mitteilen(ZeroTrust.mitteilung(a))
            } else {
                u.zustand(waechter, "neue App nicht pausiert: ${a.paket} – Android lehnt ab")
            }
            true
        }
        is Ergebnis.Verweigert -> {
            val kritisch = Pruefcode.L3_KRITISCHES_PAKET in e.codes
            val grund = if (kritisch) "geschützt (L3)" else e.grund
            u.zustand(waechter, "neue App nicht pausiert: ${a.paket} – $grund")
            kritisch
        }
        else -> {
            u.zustand(waechter, "neue App nicht pausiert: ${a.paket} – ${e?.javaClass?.simpleName}")
            false
        }
    }

    /** Nicht im Soll: Grundlinie verwerfen (ein neues Einschalten beginnt mit dem dann installierten Stand). */
    private fun aus(alle: Grundlinien): Laufbericht {
        if (alle.von(waechter) != null) {
            u.ablage.schreiben(alle.ohne(waechter))
            u.zustand(waechter, "Zero-Trust aus – Grundlinie verworfen")
        }
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "aus (nicht im Soll)")
    }

    private fun abschluss(gespeichert: Boolean, text: String): Laufbericht {
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, text)
    }
}

/** Reine Regeln von Zero-Trust (Eigenschaft PZ1 in `AppWaechterTest`). */
object ZeroTrust {
    /** Neue Dritt-Apps außerhalb der Grundlinie, die nicht ausgenommen sind. */
    fun kandidaten(apps: List<App>, bekannt: Set<String>, ausgenommen: Set<String>, eigen: String): List<App> =
        apps.filter { !it.system && it.paket != eigen && it.paket !in bekannt && it.paket !in ausgenommen }
            .sortedBy { it.paket }

    fun mitteilung(a: App): Mitteilung = Mitteilung(
        stufe = Meldestufe.WARNUNG,
        schluessel = "zero-trust:${a.paket}",
        titel = "Neue App pausiert: ${a.name}",
        text = "„${a.name}“ wurde neu installiert und startet erst nach deiner Freigabe (mit PIN).",
        detail = "Paket ${a.paket}",
        ziel = Meldeziel.APPS,
        aktion = "Freigeben",
    )
}

/**
 * **App-Prüfung #13/#14** (`APP_AUFFAELLIG`, WARNUNG; Warden `AppScanner`, `checkRequestedPermissions`): je Dritt-App
 * die [Appbefund]e – Quelle (Sideload), kein Startsymbol, Bedienungshilfe, Overlay, Admin, Install-Erlaubnis
 * angefordert, **neue gefährliche Rechte nach einem Update** (Vergleich mit den beim letzten Lauf angeforderten).
 * Ein Ereignis je App und **neuer** Befund-Menge (danach still, bis ein Befund dazukommt); vertraute Apps, System
 * und Vigil nie. Erster Lauf = Grundlinie ohne Ereignis. Gespeichert je Paket: gemeldete Befunde und angeforderte
 * Rechte ([Appmerkmal]).
 */
class AppPruefungWaechter(
    private val q: Appquellen,
    private val u: Waechterumgebung,
    private val abgleich: AppAbgleich? = null,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.APP_PRUEFUNG

    override fun laufen(): Laufbericht {
        val apps = runCatching { q.leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        val stand = runCatching { q.stand() }.getOrNull()?.let { s -> apps?.let { q.gepflegt(s, it) } }
        return when {
            apps == null -> u.ausfall(waechter, "Apps nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            stand == null -> u.ausfall(waechter, "App-Listen nicht lesbar")
            else -> pruefen(apps, alle, stand)
        }
    }

    private fun pruefen(apps: List<App>, alle: Grundlinien, stand: Appstand): Laufbericht {
        val vertraut = stand.vertraut
        val alt = alle.von(waechter)
        val dritt = apps.filter { !it.system && it.paket != q.eigenesPaket }.sortedBy { it.paket }
        val zuMelden = mutableListOf<Pair<App, Set<Appbefund>>>()
        val merkmale = dritt.associate { a ->
            val m = alt?.namen?.get(a.paket)?.let(Appmerkmal::lesen)
            val befunde = AppBewerter.befunde(a, m?.rechte)
            val melden = alt != null && a.paket !in vertraut && befunde.isNotEmpty() &&
                !(m?.gemeldet.orEmpty()).containsAll(befunde)
            if (melden) zuMelden += a to befunde
            a.paket to Appmerkmal(befunde - Appbefund.NEUE_RECHTE, a.angefordert).text
        }
        val neu = Grundlinie(merkmale.keys, namen = merkmale, gesetztWandMs = alt?.gesetztWandMs ?: u.uhr.wandMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        if (alt == null) {
            val auffaellig = dritt.count { AppBewerter.verdaechtig(it) }
            u.zustand(waechter, "Grundlinie gesetzt: ${dritt.size} Dritt-Apps, davon $auffaellig auffällig")
        }
        zuMelden.forEach { (a, b) -> u.ereignis(ereignis(a, b, alt?.namen?.get(a.paket))) }
        // Paket 2: der App-Abgleich läuft auch bei einer nicht schreibbaren Grundlinie; ein Fehler dort (Ist nicht
        // lesbar, Verschärfung gescheitert) ist ein Ausfall – nie ein stiller Erfolg (W-07).
        val ab = abgleich?.let { runCatching { it.abgleichen(apps, stand) }.getOrElse { e -> abgleichFehler(e) } }
        val ausfall = if (gespeichert) ab?.ausfall else "Grundlinie nicht schreibbar"
        if (ausfall != null) return u.ausfall(waechter, ausfall)
        u.gesundheit.erfolg(waechter)
        val text = "${dritt.size} Dritt-Apps, neu gemeldet ${zuMelden.size}" + (ab?.let { ", ${it.text}" } ?: "")
        return Laufbericht(waechter, text, zuMelden.size)
    }

    private fun abgleichFehler(e: Throwable) = Appabgleichsbericht(ausfall = "Abgleich: ${e.javaClass.simpleName}")

    private fun ereignis(a: App, befunde: Set<Appbefund>, alt: String?): Ereignis {
        val neueRechte = alt?.let(Appmerkmal::lesen)?.let { AppBewerter.neueRechte(a, it.rechte) }.orEmpty()
        // E-1: Klartext ohne Paket und Enum-Namen; `befund` (Entprell-Schlüssel, Benachrichtigungsnummer) unverändert.
        val detail = Appdetail.text(a, befunde, neueRechte)
        val nutzlast = mapOf(
            PAKET to a.paket,
            NAME to a.name,
            BEFUND to befunde.sorted().joinToString("; ") { it.text },
            DETAIL to detail,
        )
        return Ereignis(Ereignisart.APP_AUFFAELLIG, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast)
    }
}

/** Namen im Protokoll: höchstens drei, sonst nur die Zahl (Protokoll-Härtung, keine langen Listen). */
internal object Appnamen {
    private const val MAX = 3

    fun liste(namen: Collection<String>, einheit: String = "Pakete"): String =
        if (namen.size <= MAX) namen.sorted().joinToString() else "${namen.size} $einheit"

    /** Wie [liste], aber in der gegebenen Folge (Rechte nach Kennung, [Rechtenamen.namen], Feature-Test 4). */
    fun folge(namen: List<String>, einheit: String): String =
        if (namen.size <= MAX) namen.joinToString() else "${namen.size} $einheit"
}

/** Gespeichertes Merkmal einer App: gemeldete Befunde und angeforderte gefährliche Rechte (`g=…|r=…`). */
data class Appmerkmal(val gemeldet: Set<Appbefund>, val rechte: Set<String>) {
    val text: String
        get() = "g=" + gemeldet.sorted().joinToString(",") { it.name } + "|r=" + rechte.sorted().joinToString(",")

    companion object {
        fun lesen(text: String): Appmerkmal? = runCatching {
            val teile = text.split('|').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            Appmerkmal(
                teile["g"].orEmpty().split(',').filter { it.isNotEmpty() }
                    .mapTo(sortedSetOf()) { Appbefund.valueOf(it) },
                teile["r"].orEmpty().split(',').filterTo(sortedSetOf()) { it.isNotEmpty() },
            )
        }.getOrNull()
    }
}

/**
 * **Berechtigungs-Wächter #15** (`permission_guard`, optional, Standard aus; Warden `PermissionGuardManager`): im
 * 24-h-Lauf und nach Paket-Signalen werden **verdächtigen** Dritt-Apps (bleibender Befund der App-Prüfung, nicht
 * vertraut) die **gewährten gefährlichen Rechte entzogen** – über den Änderungspfad ([entziehen] erteilt
 * `Auftrag.Rechte(entziehen, REAKTION)`, L3 schützt Notfall-Apps). **Nie erteilen** (Sensorrechte schon gar nicht);
 * kein Einfrieren (E-25). Entzogen ⇒ Zustandszeile und Mitteilung WARNUNG „Rechte entzogen“.
 */
class BerechtigungsWaechter(
    private val q: Appquellen,
    private val u: Waechterumgebung,
    private val aktiv: () -> Boolean,
    private val entziehen: (String, Set<String>) -> Ergebnis,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.BERECHTIGUNGEN

    override fun laufen(): Laufbericht {
        // W-07: ein Lesefehler beim Soll ist nicht „aus“ (kein stiller Erfolg).
        val soll = runCatching(aktiv).getOrNull()
        val an = soll == true
        val apps = if (an) runCatching { q.leser.lesen() }.getOrNull() else null
        val roh = if (an) runCatching { q.stand() }.getOrNull() else null
        val stand = roh?.let { s -> apps?.let { q.gepflegt(s, it) } }
        return when {
            soll == null -> u.ausfall(waechter, "Soll nicht lesbar")
            !an -> {
                u.gesundheit.erfolg(waechter)
                Laufbericht(waechter, "aus (permission_guard nicht im Soll)")
            }
            apps == null -> u.ausfall(waechter, "Apps nicht lesbar")
            stand == null -> u.ausfall(waechter, "App-Listen nicht lesbar")
            else -> durchgehen(apps, stand.vertraut, Berechtigungen.erledigt(stand))
        }
    }

    private fun durchgehen(apps: List<App>, vertraut: Set<String>, entzogen: Map<String, Set<String>>): Laufbericht {
        val ziele = Berechtigungen.ziele(apps, vertraut, q.eigenesPaket, entzogen)
        val gescheitert = ziele.filterNot { behandeln(it, Berechtigungen.offen(it, entzogen)) }.map { it.paket }
        if (gescheitert.isNotEmpty()) return u.ausfall(waechter, "Entzug gescheitert: ${Appnamen.liste(gescheitert)}")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "${apps.size} Apps, ${ziele.size} verdächtig mit offenen gefährlichen Rechten")
    }

    private fun behandeln(a: App, offen: Set<String>): Boolean {
        // K-1 (Feature-Test 3, 1.1.3): die Rechte mit ihrem Namen („Kamera“), nicht als Kennung („CAMERA“);
        // Feature-Test 4 (1.1.4): in fester Folge nach Kennung, in Zeile und Mitteilung gleich.
        val namen = Rechtenamen.namen(offen)
        val rechte = namen.joinToString()
        // Protokoll: Paketname und Rechte (höchstens drei, sonst die Zahl) – nie der Anzeigename der App.
        val kurz = Appnamen.folge(namen, "Rechte")
        return when (val e = runCatching { entziehen(a.paket, offen) }.getOrNull()) {
            is Ergebnis.Ausgefuehrt -> {
                u.zustand(waechter, "Rechte entzogen: ${a.paket} ($kurz)")
                q.mitteilen(Berechtigungen.mitteilung(a, rechte))
                e.abbruch == null
            }
            is Ergebnis.Verweigert -> {
                u.zustand(waechter, "Rechte nicht entzogen: ${a.paket} – ${e.codes.ifEmpty { listOf(e.grund) }}")
                Pruefcode.L3_KRITISCHES_PAKET in e.codes
            }
            else -> false
        }
    }
}

/** Reine Regeln des Berechtigungs-Wächters (Eigenschaft PP1). */
object Berechtigungen {
    /**
     * Verdächtige, nicht vertraute Dritt-Apps mit mindestens einem **offenen** gefährlichen Recht – E-73: gewährt
     * oder nur angefordert und noch nicht von Vigil verweigert ([entzogen]); auch nie erteilte werden festgenagelt.
     */
    fun ziele(
        apps: List<App>,
        vertraut: Set<String>,
        eigen: String,
        entzogen: Map<String, Set<String>> = emptyMap(),
    ): List<App> = apps.filter {
        !it.system && it.paket != eigen && it.paket !in vertraut && offen(it, entzogen).isNotEmpty() &&
            AppBewerter.verdaechtig(it)
    }.sortedBy { it.paket }

    /**
     * Rechte je Paket, die der Wächter nicht (mehr) anfasst: von Vigil verweigerte **und** vom Nutzer mit PIN
     * zurückgegebene (`Appstand.zurueckgegeben`). Ohne die zweite Menge entzöge der nächste Lauf ein eben
     * zurückgegebenes Recht einer weiter verdächtigen App sofort wieder – die Rückgabe wäre wirkungslos.
     */
    fun erledigt(stand: Appstand): Map<String, Set<String>> =
        (stand.entzogen.keys + stand.zurueckgegeben.keys).associateWith { p ->
            stand.entzogen[p].orEmpty() + stand.zurueckgegeben[p].orEmpty()
        }

    /** Gewährte und angeforderte gefährliche Rechte, die Vigil noch nicht verweigert hat (E-73). */
    fun offen(a: App, entzogen: Map<String, Set<String>>): Set<String> =
        (a.gewaehrt + a.angefordert).toSortedSet() - entzogen[a.paket].orEmpty()

    fun mitteilung(a: App, rechte: String): Mitteilung = Mitteilung(
        stufe = Meldestufe.WARNUNG,
        schluessel = "rechte:${a.paket}",
        titel = "Rechte entzogen: ${a.name}",
        text = "Vigil hat der auffälligen App „${a.name}“ gefährliche Rechte entzogen bzw. gesperrt ($rechte).",
        detail = "Paket ${a.paket}",
        ziel = Meldeziel.APPS,
        aktion = "Ansehen",
    )
}
