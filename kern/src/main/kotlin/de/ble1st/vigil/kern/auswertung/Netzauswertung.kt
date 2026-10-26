package de.ble1st.vigil.kern.auswertung

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.protokoll.Netzeintrag

// ---------------------------------------------------------------------------------------------------------------
// F-Netzprotokoll-Auswertung (1.1.0): Auffälligkeiten aus dem Netzprotokoll #58 – rein, ohne Android
// ---------------------------------------------------------------------------------------------------------------

/**
 * **Die vier Erkennungen** – Einheit der Drossel (je App und Erkennung höchstens eine Meldung in 24 h) und des
 * Vertrauens. [kurz] steht in der Datei (nie ändern); [art] ist die Ereignisart der Meldung.
 */
enum class Netzerkennung(val kurz: String, val art: Ereignisart) {
    /** 1: neue registrierbare Domains nach der Grundlinie, erster Verkehr einer stillen App. */
    NEUE_ZIELE("Z", Ereignisart.NETZ_NEUE_ZIELE),

    /** 2: deutlich mehr Verkehr bei gesperrtem Gerät, neue Ziele zuerst bei Sperre. */
    BEI_SPERRE("S", Ereignisart.NETZ_BEI_SPERRE),

    /** 3: eigenes DNS am Systemresolver vorbei (DNS-over-TLS, bekannter DoH-Dienst). */
    DNS_UMGEHUNG("D", Ereignisart.NETZ_DNS_UMGEHUNG),

    /** 4: starker Anstieg der Verbindungen ohne DNS-Namen (fest eingebaute Adressen) – meldet als „neue Ziele“. */
    OHNE_NAMEN("O", Ereignisart.NETZ_NEUE_ZIELE),
    ;

    companion object {
        fun zu(kurz: String?): Netzerkennung? = entries.firstOrNull { it.kurz == kurz }
    }
}

/**
 * **Befunde mit fester Stufe und festem Etikett** ([text], Nutzlast `befund`; die Oberfläche übersetzt es). Nie ein
 * Hostname, eine Adresse oder ein Port. Die Stufen:
 * * [NEUE_ZIELE] HINWEIS – neue Domains sind meist ein Update oder eine neue Funktion; zu laut für eine Mitteilung.
 * * [STILLE_APP] WARNUNG – eine installierte App, die die ganze Lernphase still war, sendet plötzlich (Schläfer).
 * * [OHNE_NAMEN] HINWEIS – fest eingebaute Adressen sind auch bei harmlosen Apps verbreitet (CDN, Push).
 * * [SPERRE_ANSTIEG], [SPERRE_NEU] WARNUNG – Verkehr ohne dein Zutun.
 * * [DOT], [DOH_ADRESSE] WARNUNG – bewusstes Umgehen von Privatem DNS und DNS-Wächter, ohne Browser-Grund.
 * * [DOH_NAME] HINWEIS – Browser mit „Sicherem DNS“ fragen genau so; legitim, aber sichtbar.
 */
enum class Netzbefund(val kurz: String, val erkennung: Netzerkennung, val stufe: Meldestufe, val text: String) {
    NEUE_ZIELE("Z", Netzerkennung.NEUE_ZIELE, Meldestufe.HINWEIS, "neue Ziele nach der Grundlinie"),
    STILLE_APP("S", Netzerkennung.NEUE_ZIELE, Meldestufe.WARNUNG, "erster Netzverkehr einer zuvor stillen App"),
    OHNE_NAMEN("O", Netzerkennung.OHNE_NAMEN, Meldestufe.HINWEIS, "viele Verbindungen ohne DNS-Namen"),
    SPERRE_ANSTIEG("A", Netzerkennung.BEI_SPERRE, Meldestufe.WARNUNG, "deutlich mehr Verkehr bei Sperre"),
    SPERRE_NEU("N", Netzerkennung.BEI_SPERRE, Meldestufe.WARNUNG, "neue Ziele zuerst bei Sperre"),
    DOT("T", Netzerkennung.DNS_UMGEHUNG, Meldestufe.WARNUNG, "DNS-over-TLS"),
    DOH_ADRESSE(
        "F", Netzerkennung.DNS_UMGEHUNG, Meldestufe.WARNUNG, "bekannter DoH-Dienst über feste Adresse",
    ),
    DOH_NAME("D", Netzerkennung.DNS_UMGEHUNG, Meldestufe.HINWEIS, "bekannter DoH-Dienst"),
    ;

    companion object {
        fun zu(kurz: String?): Netzbefund? = entries.firstOrNull { it.kurz == kurz }

        /** Etikett → Befund (Nutzlast `befund`). */
        fun ausText(text: String?): Netzbefund? = entries.firstOrNull { it.text == text }
    }
}

/**
 * Was die Auswertung über eine App wissen muss (`:waechter/NetzappLeser`, nur für Pakete eines Stapels): Anzeigename,
 * erste Installation, Signaturdigest (Bindung des Vertrauens), System-App, Browser (bearbeitet beliebige
 * `http(s)`-Links – besucht naturgemäß neue Seiten).
 */
data class Netzapp(
    val name: String,
    val installiertMs: Long?,
    val signatur: String?,
    val system: Boolean = false,
    val browser: Boolean = false,
)

/** Port: eine App (Paket oder Name einer gemeinsamen UID) lesen; `null` = nicht installiert bzw. nicht lesbar. */
fun interface Netzappleser {
    fun lesen(schluessel: String): Netzapp?
}

/**
 * Was ein Stapel zur Auswertung mitbringt: Wanduhr, Sperrlage je Zeitpunkt ([sperre]), App-Leser (je Paket höchstens
 * einmal gelesen), Vigils eigenes Paket (ausgenommen – die DPM-Prüfung eines strengen Private DNS baut aus Vigils
 * Prozess selbst eine Verbindung zu Port 853 auf).
 */
class Netzkontext(
    val jetztMs: Long,
    val sperre: Sperrzuordnung = Sperrzuordnung.UNKLAR,
    private val leser: Netzappleser = Netzappleser { null },
    val eigenesPaket: String = "",
) {
    private val gelesen = HashMap<String, Netzapp?>()

    fun app(schluessel: String): Netzapp? = if (schluessel in gelesen) {
        gelesen[schluessel]
    } else {
        runCatching { leser.lesen(schluessel) }.getOrNull().also { gelesen[schluessel] = it }
    }
}

/**
 * Eine fällige Meldung: Paket, Anzeigename, Befund, Zähler ([anzahl]), Vergleichswert der Grundlinie ([bisher]),
 * Dauer der Sperrphase ([minuten]) und Dienst ([dienst], nur DNS-Umgehung). Mehr steht nie darin.
 */
data class Netzmeldung(
    val paket: String,
    val name: String,
    val befund: Netzbefund,
    val anzahl: Long,
    val bisher: Long? = null,
    val minuten: Long? = null,
    val dienst: Dohdienst? = null,
)

/** Ergebnis eines Stapels: neuer Stand (vor den Meldungen zu speichern), Meldungen, [doppelt] = schon verarbeitet. */
data class Auswertungsergebnis(val stand: Netzverkehrstand, val meldungen: List<Netzmeldung>, val doppelt: Boolean)

/** Zahlen für Zustand, Detailseite und Wochenbericht (nur Zähler, Zeiten, Pakete – nie Domains). */
data class Netzbilanz(
    val grundlinieMs: Long?,
    val vonHand: Boolean,
    val automatischAbMs: Long?,
    val letzterLaufMs: Long?,
    val auswertungBeginnMs: Long?,
    val sperreLernBisMs: Long?,
    val apps: Int,
    val offen: Map<String, Map<Netzerkennung, Netzmeldemarke>>,
    val vertraut: Map<String, Set<Netzerkennung>>,
) {
    /** Höchste Stufe der offenen Befunde; `null` = keine. */
    val stufe: Meldestufe? get() = offen.values.flatMap { it.values }.maxOfOrNull { it.stufe }
}

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): die Erkennungen** (getestet in `NetzauswertungTest`). Läuft im bestehenden
 * Stapelpfad (`Netzdienst` → Wächter) genau einmal je Stapel; die Adressen und Ports der Verbindungen werden **nur
 * hier im Speicher** mit festen Listen verglichen, gespeichert werden Zähler und Etiketten (E-14a).
 *
 * 1. **Neue Ziele:** eine App spricht in 24 h mindestens [NEUE_ZIELE_SCHWELLE] neue **registrierbare** Domains
 *    ([Registrierbar]) an, die in ihrer Grundlinie nicht vorkamen ⇒ HINWEIS. Browser sind ausgenommen (sie besuchen
 *    naturgemäß neue Seiten). Eine Nutzer-App, die schon vor dem Beginn der Lernphase installiert war und in der
 *    ganzen Zeit **keinen** Verkehr hatte, sendet jetzt ⇒ WARNUNG ([Netzbefund.STILLE_APP]) – nur solange das
 *    Fenster (30 Tage) den Beginn der Lernphase noch abdeckt; danach ist „still“ nicht mehr belegbar.
 * 2. **Verkehr bei Sperre:** je Sperrphase gezählt; nach der Lernzeit ([SPERRE_LERNZEIT_TAGE] Tage ab dem ersten
 *    ausgewerteten Stapel) meldet eine Phase mit mindestens [SPERRE_MINDESTENS] Ereignissen und dem
 *    [SPERRE_FAKTOR]-fachen des bisher größten Werts ⇒ WARNUNG; ebenso [SPERRE_NEU_SCHWELLE] neue Domains in 24 h,
 *    die zuerst bei Sperre auftraten. Unklare Lage zählt nicht. **„Nachts“ bewusst weggelassen:** Nachtzeit ohne
 *    Sperre ist selten, mit Sperre schon erfasst – eine eigene Regel brächte nur Rauschen (Sicherungen, Updates).
 * 3. **DNS-Umgehung:** Verbindung auf Port [DOT_PORT] (DNS-over-TLS) ⇒ WARNUNG; auf [HTTPS_PORT] zu einer Adresse
 *    eines bekannten DoH-Dienstes ([Dohdienst]) **ohne** DNS-Anfrage im Stapel ⇒ WARNUNG, mit Anfrage bzw. eine
 *    DNS-Anfrage nach einem DoH-Namen ⇒ HINWEIS. Je Etikett eine Meldung; DoH bekannt vor
 *    `max(Grundlinie, Beginn + 24 h)` ⇒ nur angezeigt (TOFU). **DoT meldet immer** – auch in der Lernphase und ohne
 *    Grundlinie ([bekannt], O-3, 1.1.5): der Systemresolver erzeugt nie eine Verbindung zu Port 853, sie ist stets das
 *    eigene DNS einer App. Ausgenommen: Vigil, der Systemresolver ([systemresolver]).
 * 4. **Verbindungen ohne Namen:** heute mindestens [OHNE_NAMEN_MINDESTENS] und das [OHNE_NAMEN_FAKTOR]-fache des
 *    Schnitts der letzten [OHNE_NAMEN_VORTAGE] Tage ⇒ HINWEIS.
 *
 * Neue Apps lernen [LERNZEIT_APP_TAGE] Tage (Regeln 1, 2, 4), ohne Grundlinie meldet nichts außer DoT. **Drossel:**
 * je App und Erkennung höchstens eine Meldung in [DROSSEL_MS] (eine höhere Stufe darf nachmelden), die Marke steht
 * vor den Meldungen im Stand – nach Prozess- und Geräteneustart meldet nichts doppelt; ein doppelt gelieferter Stapel
 * ([Stapelmarke]) zählt nicht. **Vertrauen** je App und Erkennung mit PIN, gebunden an den Signaturdigest.
 */
@Suppress("TooManyFunctions") // je Regel eine Funktion (Etikett, TOFU, Drossel, Offen, Vertrauen, Bilanz, Woche)
object Netzauswertung {
    const val NEUE_ZIELE_SCHWELLE: Int = 5
    const val SPERRE_NEU_SCHWELLE: Int = 2
    const val SPERRE_MINDESTENS: Long = 20L
    const val SPERRE_FAKTOR: Long = 5L
    const val OHNE_NAMEN_MINDESTENS: Long = 50L
    const val OHNE_NAMEN_FAKTOR: Long = 10L
    const val OHNE_NAMEN_VORTAGE: Int = 7
    const val OHNE_NAMEN_VERLAUF_TAGE: Int = 3
    const val LERNZEIT_APP_TAGE: Int = 3
    const val SPERRE_LERNZEIT_TAGE: Int = 7
    const val OFFEN_TAGE: Int = 7
    const val DOT_PORT: Int = 853
    const val HTTPS_PORT: Int = 443
    private const val TAG_MS: Long = Netzverkehr.TAG_MS
    const val DROSSEL_MS: Long = TAG_MS
    const val LERNZEIT_APP_MS: Long = LERNZEIT_APP_TAGE * TAG_MS
    const val SPERRE_LERNZEIT_MS: Long = SPERRE_LERNZEIT_TAGE * TAG_MS
    private const val MINUTE_MS: Long = 60_000L
    private const val DIGEST = 16

    /**
     * Schlüssel des Systems, die nie als „DNS-Umgehung“ gelten: ohne Paket (`?`), System-Server, NetworkStack
     * (prüft Privates DNS selbst) und der DNS-Dienst – siehe Teilbericht §2 (Rechercheergebnis).
     */
    val SYSTEM_SCHLUESSEL: Set<String> = setOf(Netzverkehr.OHNE_PAKET, "android", "root", "dns", "system")
    val SYSTEM_PRAEFIXE: List<String> = listOf(
        "android.uid.system:", "android.uid.networkstack:", "android.uid.dns", "com.android.networkstack",
        "com.google.android.networkstack",
    )

    /** Der Systemresolver bzw. ein System-Schlüssel (nie DNS-Umgehung). */
    fun systemresolver(schluessel: String): Boolean =
        schluessel in SYSTEM_SCHLUESSEL || SYSTEM_PRAEFIXE.any { schluessel.startsWith(it) }

    /** Bindung des Vertrauens: Signaturdigest (16 Hex), unlesbar „-“. */
    fun bindung(a: Netzapp?): String = a?.signatur?.take(DIGEST) ?: "-"

    /** Einen Stapel auswerten: zählen ([Netzverkehr.aufnehmen]), Etiketten und Sperrphasen, Befunde, Drossel. */
    @Suppress("ReturnCount") // leerer Stapel, schon verarbeiteter Stapel, ausgewertet
    fun auswerten(alt: Netzverkehrstand, eintraege: List<Netzeintrag>, k: Netzkontext): Auswertungsergebnis {
        val jetzt = k.jetztMs
        val gueltig = eintraege.filter { Netzverkehr.gueltig(it, jetzt) }
        if (gueltig.isEmpty()) {
            val gezaehlt = Netzverkehr.aufnehmen(alt, eintraege, jetzt, k.sperre::gesperrt)
            return Auswertungsergebnis(gezaehlt, emptyList(), doppelt = false)
        }
        val marke = Stapelmarke(gueltig.size, gueltig.minOf { it.t }, gueltig.maxOf { it.t })
        if (marke in alt.stapelmarken) return Auswertungsergebnis(alt, emptyList(), doppelt = true)
        val gezaehlt = Netzverkehr.aufnehmen(alt, gueltig, jetzt, k.sperre::gesperrt)
        val stand = gezaehlt.copy(
            auswertungBeginnMs = gezaehlt.auswertungBeginnMs ?: jetzt,
            stapelmarken = (gezaehlt.stapelmarken + marke).takeLast(Netzverkehr.HOECHST_STAPELMARKEN),
        )
        val apps = stand.apps.toMutableMap()
        val meldungen = mutableListOf<Netzmeldung>()
        gueltig.groupBy { Netzverkehr.schluessel(it.paket) }.toSortedMap().forEach { (p, liste) ->
            val a = apps[p] ?: return@forEach
            val (neu, m) = app(p, a, liste.sortedBy { it.t }, alt, stand, k)
            apps[p] = neu
            meldungen += m
        }
        return Auswertungsergebnis(stand.copy(apps = apps), meldungen, doppelt = false)
    }

    /** Eine App eines Stapels: Vertrauen prüfen, zählen, Befunde, Drossel. */
    @Suppress("LongParameterList") // ein Schritt: Werte des Stapels
    private fun app(
        p: String,
        start: Appverkehr,
        liste: List<Netzeintrag>,
        alt: Netzverkehrstand,
        s: Netzverkehrstand,
        k: Netzkontext,
    ): Pair<Appverkehr, List<Netzmeldung>> {
        val jetzt = k.jetztMs
        val ausgenommen = p == k.eigenesPaket || p == Netzverkehr.OHNE_PAKET
        if (ausgenommen) return start to emptyList()
        var a = vertrauenPruefen(start, p, k)
        val treffer = if (systemresolver(p)) emptyList() else treffer(p, liste, k)
        val etiketten = treffer.groupBy({ it.first }, { it.second.anzahl.toLong() }).mapValues { it.value.sum() }
        a = a.copy(umgehung = mitEtiketten(a.umgehung, treffer))
        val beginn = s.auswertungBeginnMs ?: jetzt
        val appBeginn = a.erstmalsMs ?: jetzt
        val sperreLernt = s.grundlinieMs == null ||
            jetzt < maxOf(beginn + SPERRE_LERNZEIT_MS, appBeginn + LERNZEIT_APP_MS)
        val (sperre, gesperrtGezaehlt) = sperreZaehlen(a.sperre, liste, k.sperre, sperreLernt)
        a = a.copy(sperre = sperre)
        val kandidaten = buildList {
            stilleApp(p, liste, alt, k)?.let(::add)
            val lernBis = s.grundlinieMs?.let { maxOf(it, appBeginn + LERNZEIT_APP_MS) }
            if (lernBis != null && jetzt >= lernBis) {
                addAll(ziele(p, a, lernBis, liste, k))
                ohneNamen(p, a, liste, jetzt)?.let(::add)
            }
            if (!sperreLernt && gesperrtGezaehlt) anstieg(p, a.sperre)?.let(::add)
            umgehung(p, a, etiketten, s)?.let(::add)
        }
        return melden(p, a, kandidaten, etiketten.keys, k)
    }

    /** Vertrauen gilt nur bei gleicher Signatur: eine andere (Neuinstallation, fremder Schlüssel) hebt es auf. */
    private fun vertrauenPruefen(a: Appverkehr, p: String, k: Netzkontext): Appverkehr {
        val info = if (a.vertraut.isEmpty()) null else k.app(p)
        return if (info == null || a.bindung == bindung(info)) a else a.copy(vertraut = emptySet(), bindung = null)
    }

    /** Etikett eines Ereignisses (nur im Speicher verglichen); `null` = keine DNS-Umgehung. */
    fun etikett(e: Netzeintrag): Umgehung? = when (e.art) {
        Netzeintrag.VERBINDUNG -> {
            val d = Dohdienst.zuAdresse(e.ziel)
            when {
                e.port == DOT_PORT -> Umgehung(Netzbefund.DOT, d ?: Dohdienst.UNBEKANNT)
                e.port == HTTPS_PORT && d != null ->
                    Umgehung(if (e.ohneName == true) Netzbefund.DOH_ADRESSE else Netzbefund.DOH_NAME, d)
                else -> null
            }
        }
        Netzeintrag.DNS -> Dohdienst.zuName(e.ziel)?.let { Umgehung(Netzbefund.DOH_NAME, it) }
        else -> null
    }

    /**
     * Die Ereignisse eines Stapels mit Etikett. Ein **Browser** mit eigenem DNS-Client (Chrome löst ohne Privates DNS
     * selbst über UDP 53 auf – im Netzprotokoll unsichtbar) verbindet sich auch ohne DNS-Anfrage zu einer Resolver-
     * Adresse, auf der die Webseite des Dienstes liegt: bei ihm zählt „feste Adresse“ nur als DoH-Hinweis.
     */
    private fun treffer(p: String, liste: List<Netzeintrag>, k: Netzkontext): List<Pair<Umgehung, Netzeintrag>> {
        val roh = liste.mapNotNull { e -> etikett(e)?.let { it to e } }
        if (roh.none { it.first.art == Netzbefund.DOH_ADRESSE } || k.app(p)?.browser != true) return roh
        return roh.map { (u, e) ->
            (if (u.art == Netzbefund.DOH_ADRESSE) u.copy(art = Netzbefund.DOH_NAME) else u) to e
        }
    }

    private fun mitEtiketten(
        alt: Map<Umgehung, Umgehungsspur>,
        treffer: List<Pair<Umgehung, Netzeintrag>>,
    ): Map<Umgehung, Umgehungsspur> {
        if (treffer.isEmpty()) return alt
        return alt + treffer.groupBy({ it.first }, { it.second }).mapValues { (u, ereignisse) ->
            val von = ereignisse.minOf { it.t }
            val bis = ereignisse.maxOf { it.bisMs ?: it.t }
            val n = ereignisse.sumOf { it.anzahl.toLong() }
            val s = alt[u]
            if (s == null) {
                Umgehungsspur(von, bis, n)
            } else {
                s.copy(
                    erstmalsMs = minOf(s.erstmalsMs, von),
                    zuletztMs = maxOf(s.zuletztMs, bis),
                    anzahl = s.anzahl + n,
                )
            }
        }
    }

    /**
     * Sperrphasen zählen (nur Ereignisse mit sicher gesperrter Lage); in der Lernzeit wächst der Vergleichswert mit.
     * Liefert die Spur und ob dieser Stapel Ereignisse bei Sperre hatte.
     */
    private fun sperreZaehlen(
        alt: Sperrspur,
        liste: List<Netzeintrag>,
        z: Sperrzuordnung,
        lernt: Boolean,
    ): Pair<Sperrspur, Boolean> {
        var s = alt
        var gezaehlt = false
        for (e in liste) {
            val ph = if (z.gesperrt(e.t) == true) z.phase(e.t) else null
            val bisher = s.phaseMs
            val neu = when {
                ph == null -> null
                bisher == null || ph > bisher -> Sperrspur(s.hoechstens, ph, e.anzahl.toLong(), e.t)
                ph == bisher -> s.copy(
                    phaseAnzahl = s.phaseAnzahl + e.anzahl,
                    phaseBisMs = maxOf(s.phaseBisMs ?: e.t, e.t),
                )
                else -> null // eine ältere Phase: zählt nicht mehr
            }
            if (neu != null) {
                s = neu
                gezaehlt = true
            }
        }
        if (lernt) s = s.copy(hoechstens = maxOf(s.hoechstens, s.phaseAnzahl))
        return s to gezaehlt
    }

    /** Regel 2: die laufende Sperrphase übersteigt Mindestwert und Vielfaches des Vergleichswerts. */
    private fun anstieg(p: String, s: Sperrspur): Kandidat? {
        val schwelle = maxOf(SPERRE_MINDESTENS, SPERRE_FAKTOR * s.hoechstens)
        if (s.phaseMs == null || s.phaseAnzahl < schwelle) return null
        val minuten = (s.phaseBisMs ?: s.phaseMs).minus(s.phaseMs) / MINUTE_MS
        return Kandidat(Netzbefund.SPERRE_ANSTIEG, p, s.phaseAnzahl, s.hoechstens, minuten)
    }

    /**
     * Regel 1 ohne Grundlinie der App: eine Nutzer-App war schon vor der Lernphase installiert, hatte im ganzen Fenster
     * keinen Verkehr und sendet jetzt. Nur solange das Fenster den Beginn der Lernphase abdeckt.
     */
    @Suppress("ReturnCount") // je Voraussetzung ein früher Ausstieg (Beginn, Fenster, App, Installation, System)
    private fun stilleApp(p: String, liste: List<Netzeintrag>, alt: Netzverkehrstand, k: Netzkontext): Kandidat? {
        val beginn = alt.beginnMs ?: return null
        if (p in alt.apps || alt.grundlinieMs == null || k.jetztMs - Netzverkehr.AUFBEWAHRUNG_MS > beginn) return null
        val info = k.app(p) ?: return null
        val seit = info.installiertMs ?: return null
        if (info.system || seit >= beginn) return null
        return Kandidat(Netzbefund.STILLE_APP, p, liste.sumOf { it.anzahl.toLong() })
    }

    /** Regel 1 und 2b: neue registrierbare Domains in 24 h (aus diesem Stapel angestoßen). */
    @Suppress("ReturnCount") // ohne DNS im Stapel bzw. ohne frische Domain aus diesem Stapel: nichts
    private fun ziele(
        p: String,
        a: Appverkehr,
        lernBis: Long,
        liste: List<Netzeintrag>,
        k: Netzkontext
    ): List<Kandidat> {
        val basis = HashSet<String>()
        a.domains.forEach { (n, s) ->
            if (s.grundlinie || s.erstmalsMs < lernBis) Registrierbar.domain(n)?.let(basis::add)
        }
        val neu = HashMap<String, Domainspur>()
        a.domains.forEach { (n, s) ->
            val r = Registrierbar.domain(n)?.takeIf { it !in basis } ?: return@forEach
            val x = neu[r]
            if (x == null || s.erstmalsMs < x.erstmalsMs) neu[r] = s
        }
        val frisch = neu.values.filter { it.erstmalsMs >= k.jetztMs - DROSSEL_MS }
        val vonMs = liste.filter { it.art == Netzeintrag.DNS }.minOfOrNull { it.t } ?: return emptyList()
        if (frisch.none { it.erstmalsMs >= vonMs }) return emptyList()
        return buildList {
            if (frisch.size >= NEUE_ZIELE_SCHWELLE && k.app(p)?.browser != true) {
                add(Kandidat(Netzbefund.NEUE_ZIELE, p, frisch.size.toLong(), basis.size.toLong()))
            }
            val gesperrt = frisch.count { it.erstmalsGesperrt == true }
            if (gesperrt >= SPERRE_NEU_SCHWELLE) add(Kandidat(Netzbefund.SPERRE_NEU, p, gesperrt.toLong()))
        }
    }

    /** Regel 4: heute deutlich mehr Verbindungen ohne DNS-Namen als im eigenen Schnitt. */
    @Suppress("ReturnCount") // je Voraussetzung ein früher Ausstieg (Verlauf, Stapel, Schwelle)
    private fun ohneNamen(p: String, a: Appverkehr, liste: List<Netzeintrag>, jetzt: Long): Kandidat? {
        val seit = a.erstmalsMs ?: return null
        if (seit > jetzt - OHNE_NAMEN_VERLAUF_TAGE * TAG_MS) return null
        if (liste.none { it.art == Netzeintrag.VERBINDUNG && it.ohneName == true }) return null
        val heute = jetzt.floorDiv(TAG_MS)
        val n = a.ohneName[heute] ?: 0L
        val vortage = (1..OHNE_NAMEN_VORTAGE).sumOf { a.ohneName[heute - it] ?: 0L }
        if (n < OHNE_NAMEN_MINDESTENS || n * OHNE_NAMEN_VORTAGE < OHNE_NAMEN_FAKTOR * vortage) return null
        val schnitt = (vortage + OHNE_NAMEN_VORTAGE / 2) / OHNE_NAMEN_VORTAGE
        return Kandidat(Netzbefund.OHNE_NAMEN, p, n, schnitt)
    }

    /**
     * TOFU der DNS-Etiketten: bekannt vor `max(Grundlinie, Beginn der Auswertung + 24 h)` bzw. ohne Grundlinie ⇒ nur
     * angezeigt, nie gemeldet (ein Browser mit „Sicherem DNS“ aus der Lernphase meldet nicht).
     *
     * **O-3 (Feature-Test 5, 1.1.5): DNS-over-TLS ist nie „bekannt“.** Bis 1.1.4 schwieg auch DoT bis zur Grundlinie
     * (nach „Protokoll löschen“ bis zu 7 Tage, und was in der Lernphase auftrat, galt danach dauerhaft als bekannt).
     * DoT ist aber kein „neu für diese App“: eine Verbindung zu Port 853 baut der Systemresolver nie über das
     * Netzprotokoll auf (Teilbericht §2.1) – sie ist immer das eigene DNS einer App, am Privaten DNS vorbei. Der TOFU
     * schützt nur DoH (Browser mit „Sicherem DNS“, Webseiten auf Resolver-Adressen). Bewusst eingesetzte DoT-Apps
     * (etwa ein eigener DNS-Filter) meldet Vigil einmal je Etikett; „Vertrauen“ (PIN) stellt sie still.
     */
    fun bekannt(s: Netzverkehrstand, u: Umgehung, spur: Umgehungsspur): Boolean {
        val g = s.grundlinieMs
        return when {
            u.art == Netzbefund.DOT -> false
            g == null -> true
            else -> spur.erstmalsMs < maxOf(g, (s.auswertungBeginnMs ?: g) + TAG_MS)
        }
    }

    /** Regel 3: neue Etiketten dieses Stapels nach dem Schutzfenster (TOFU, nicht für DoT), je Etikett einmal. */
    private fun umgehung(p: String, a: Appverkehr, etiketten: Map<Umgehung, Long>, s: Netzverkehrstand): Kandidat? {
        val neu = etiketten.keys.filter { u ->
            val spur = a.umgehung[u]
            spur != null && !spur.gemeldet && !bekannt(s, u, spur)
        }
        val staerkste = neu.minByOrNull { it.art.ordinal } ?: return null
        return Kandidat(staerkste.art, p, neu.sumOf { etiketten[it] ?: 0L }, dienst = staerkste.dienst, etiketten = neu)
    }

    /** Ein möglicher Befund vor Drossel und Vertrauen. */
    private data class Kandidat(
        val befund: Netzbefund,
        val paket: String,
        val anzahl: Long,
        val bisher: Long? = null,
        val minuten: Long? = null,
        val dienst: Dohdienst? = null,
        val etiketten: List<Umgehung> = emptyList(),
    )

    /** Je Erkennung der stärkste Kandidat; fällig, wenn nicht vertraut und nicht gedrosselt. Marken setzen. */
    private fun melden(
        p: String,
        start: Appverkehr,
        kandidaten: List<Kandidat>,
        imStapel: Set<Umgehung>,
        k: Netzkontext,
    ): Pair<Appverkehr, List<Netzmeldung>> {
        var a = start
        val meldungen = mutableListOf<Netzmeldung>()
        kandidaten.groupBy { it.befund.erkennung }.toSortedMap().forEach { (erk, liste) ->
            val c = liste.sortedWith(compareByDescending<Kandidat> { it.befund.stufe }.thenBy { it.befund.ordinal })
                .first()
            if (!faellig(a, c.befund, k.jetztMs)) return@forEach
            val name = k.app(p)?.name ?: p
            meldungen += Netzmeldung(p, name, c.befund, c.anzahl, c.bisher, c.minuten, c.dienst)
            a = a.copy(meldungen = a.meldungen + (erk to Netzmeldemarke(k.jetztMs, c.befund.stufe, c.befund, c.anzahl)))
            if (erk == Netzerkennung.DNS_UMGEHUNG) {
                val gemeldet = c.etiketten.toSet() intersect imStapel
                val umgehung = a.umgehung.mapValues { (u, s) -> if (u in gemeldet) s.copy(gemeldet = true) else s }
                a = a.copy(umgehung = umgehung)
            }
        }
        return a to meldungen
    }

    /** Drossel: vertraut ⇒ nie; sonst erste Meldung, nach 24 h oder mit höherer Stufe. */
    fun faellig(a: Appverkehr, b: Netzbefund, jetztMs: Long): Boolean {
        val m = a.meldungen[b.erkennung]
        return b.erkennung !in a.vertraut && (m == null || jetztMs - m.wandMs >= DROSSEL_MS || b.stufe > m.stufe)
    }

    /** Offene Befunde einer App: Meldung in den letzten [OFFEN_TAGE] Tagen, nicht vertraut. */
    fun offen(a: Appverkehr, jetztMs: Long): Map<Netzerkennung, Netzmeldemarke> =
        a.meldungen.filter { (k, m) -> m.wandMs >= jetztMs - OFFEN_TAGE * TAG_MS && k !in a.vertraut }

    /**
     * „Vertrauen“ (mit frischer PIN): die offenen Erkennungen der App gelten als vertraut, gebunden an [bindung]; ihre
     * Etiketten der DNS-Umgehung gelten als gemeldet. `null` = App unbekannt oder ohne offenen Befund.
     */
    fun vertrauen(s: Netzverkehrstand, paket: String, bindung: String, jetztMs: Long): Netzverkehrstand? {
        val a = s.apps[paket]
        val offen = a?.let { offen(it, jetztMs).keys }
        if (a == null || offen.isNullOrEmpty()) return null
        val basis = if (a.bindung == bindung) a.vertraut else emptySet()
        val neu = a.copy(
            vertraut = basis + offen,
            bindung = bindung,
            umgehung = a.umgehung.mapValues { it.value.copy(gemeldet = true) },
        )
        return s.copy(apps = s.apps + (paket to neu))
    }

    /** Ende der Lernzeit „Verkehr bei Sperre“; `null` = noch kein ausgewerteter Stapel. */
    fun sperreLernBis(s: Netzverkehrstand): Long? = s.auswertungBeginnMs?.plus(SPERRE_LERNZEIT_MS)

    /** Zahlen für Zustand, Detailseite und Wochenbericht. */
    fun bilanz(s: Netzverkehrstand, jetztMs: Long): Netzbilanz = Netzbilanz(
        grundlinieMs = s.grundlinieMs,
        vonHand = s.grundlinieVonHand,
        automatischAbMs = s.automatischAbMs,
        letzterLaufMs = s.letzterLaufMs,
        auswertungBeginnMs = s.auswertungBeginnMs,
        sperreLernBisMs = sperreLernBis(s),
        apps = s.apps.size,
        offen = s.apps.mapValues { offen(it.value, jetztMs) }.filterValues { it.isNotEmpty() }.toSortedMap(),
        vertraut = s.apps.mapValues { it.value.vertraut }.filterValues { it.isNotEmpty() }.toSortedMap(),
    )

    /**
     * Wochenbericht: je Erkennung die Zahl der Apps mit einer Meldung in den letzten 7 Tagen – nur Zähler, nie Domains;
     * `null` = keine.
     */
    fun wochenzeile(s: Netzverkehrstand, jetztMs: Long): String? {
        val ab = jetztMs - WOCHE_TAGE * TAG_MS
        fun zahl(e: Netzerkennung) = s.apps.values.count { a -> a.meldungen[e]?.wandMs?.let { it >= ab } == true }
        val teile = listOf(
            Netzerkennung.NEUE_ZIELE to "Apps mit neuen Zielen: ",
            Netzerkennung.BEI_SPERRE to "Apps mit Verkehr bei Sperre: ",
            Netzerkennung.DNS_UMGEHUNG to "Apps mit DNS-Umgehung: ",
            Netzerkennung.OHNE_NAMEN to "Apps mit vielen Verbindungen ohne DNS-Namen: ",
        ).mapNotNull { (e, text) -> zahl(e).takeIf { it > 0 }?.let { "$text$it" } }
        return if (teile.isEmpty()) null else "$WOCHE${teile.joinToString(", ")})"
    }

    private const val WOCHE_TAGE = 7

    /**
     * Anfang der Wochenbericht-Zeile (Vorlage `… ({})` mit Liste) – die Klammer schließt die Zeile, damit sie nie auf
     * eine bloße Zahl endet (der Wochenbericht liest „Titel: n“ als Zählzeile).
     */
    const val WOCHE: String = "Auffälliger Netzverkehr der letzten 7 Tage ("
}
