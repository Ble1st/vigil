package de.ble1st.vigil.kern.auswertung

import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import de.ble1st.vigil.kern.protokoll.Netzprotokoll

/**
 * Eine Domain einer App im Auswerter „Netzverkehr“: erstmals/zuletzt gesehen (Wanduhr) und wie oft.
 *
 * @property grundlinie die Domain gehörte zur eingefrorenen Menge, als die Grundlinie festgelegt wurde – danach ist
 *   sie nie „neu“. Eine Domain, die über die Aufbewahrung oder die Obergrenze herausfällt und später wiederkommt,
 *   zählt wieder als neu (bewusst: Vigil merkt sich keine Liste außerhalb des Fensters).
 * @property erstmalsGesperrt **F-Netzprotokoll-Auswertung (1.1.0):** beim ersten Sehen war das Gerät gesperrt
 *   (`true`), entsperrt (`false`) oder die Lage unklar (`null`) – Markierung „erstmals bei Sperre“, Erkennung „neue
 *   Ziele nur bei Sperre“.
 */
data class Domainspur(
    val erstmalsMs: Long,
    val zuletztMs: Long,
    val anzahl: Long,
    val grundlinie: Boolean = false,
    val erstmalsGesperrt: Boolean? = null,
)

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): ein Etikett der DNS-Umgehung** einer App – Art (DNS-over-TLS, DoH über feste
 * Adresse, DoH über Namen) und bekannter Dienst. Aus fester Liste im Code, nie ein Hostname oder eine Adresse.
 */
data class Umgehung(val art: Netzbefund, val dienst: Dohdienst)

/**
 * Zähler eines [Umgehung]-Etiketts: erstmals/zuletzt gesehen, wie oft; [gemeldet] = schon in einer Meldung (je Etikett
 * genau eine Meldung, bis es aus dem Fenster fällt).
 */
data class Umgehungsspur(val erstmalsMs: Long, val zuletztMs: Long, val anzahl: Long, val gemeldet: Boolean = false)

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): Verkehr einer App bei Sperre**, je Sperrphase gezählt (DNS-Anfragen und
 * Verbindungen): [hoechstens] = die meisten Ereignisse in einer Sperrphase während der Lernzeit (der Vergleichswert),
 * [phaseMs] Beginn der zuletzt gezählten Sperrphase, [phaseAnzahl] ihre Ereignisse, [phaseBisMs] das letzte davon.
 */
data class Sperrspur(
    val hoechstens: Long = 0L,
    val phaseMs: Long? = null,
    val phaseAnzahl: Long = 0L,
    val phaseBisMs: Long? = null,
)

/** **F-Netzprotokoll-Auswertung (1.1.0):** die letzte Meldung einer Erkennung je App (Drossel 24 h, offene Befunde). */
data class Netzmeldemarke(val wandMs: Long, val stufe: Meldestufe, val befund: Netzbefund, val anzahl: Long)

/**
 * **F-Netzprotokoll-Auswertung (1.1.0):** Fingerabdruck eines verarbeiteten Stapels (Zahl der Ereignisse, erste und
 * letzte Zeit – keine Adresse, kein Name). Android gibt einen abgeholten Stapel noch ~5 min lang erneut heraus; ein
 * zweites Mal geliefert, zählt er nicht doppelt und meldet nichts.
 */
data class Stapelmarke(val anzahl: Int, val vonMs: Long, val bisMs: Long)

/**
 * Netzverkehr einer App: [domains] (Hostname → Spur) und die **Verbindungen ohne DNS-Namen** je Tag
 * ([ohneName]: Tagesnummer seit 1970 in UTC → Anzahl) – Zieladressen werden nie gespeichert, nur gezählt.
 *
 * **F-Netzprotokoll-Auswertung (1.1.0)**, nur Zähler und Etiketten (E-14a): [tage] alle Ereignisse je Tag (eine App mit
 * Verkehr ist so auch ohne eigene DNS-Anfrage bekannt), [erstmalsMs] erstes Ereignis im Fenster (Lernzeit neuer Apps),
 * [umgehung] Etiketten der DNS-Umgehung, [sperre] Verkehr bei Sperre, [meldungen] letzte Meldung je Erkennung,
 * [vertraut] mit PIN vertraute Erkennungen, gebunden an den Signaturdigest [bindung].
 */
data class Appverkehr(
    val domains: Map<String, Domainspur> = emptyMap(),
    val ohneName: Map<Long, Long> = emptyMap(),
    val tage: Map<Long, Long> = emptyMap(),
    val erstmalsMs: Long? = null,
    val umgehung: Map<Umgehung, Umgehungsspur> = emptyMap(),
    val sperre: Sperrspur = Sperrspur(),
    val meldungen: Map<Netzerkennung, Netzmeldemarke> = emptyMap(),
    val vertraut: Set<Netzerkennung> = emptySet(),
    val bindung: String? = null,
) {
    val ohneNameGesamt: Long get() = ohneName.values.sum()

    /** Jüngster Zeitpunkt der App (für die App-Obergrenze); Tageszähler zählen mit dem Tagesbeginn. */
    val zuletztMs: Long
        get() = maxOf(
            domains.values.maxOfOrNull { it.zuletztMs } ?: Long.MIN_VALUE,
            ohneName.keys.maxOfOrNull { it * Netzverkehr.TAG_MS } ?: Long.MIN_VALUE,
            tage.keys.maxOfOrNull { it * Netzverkehr.TAG_MS } ?: Long.MIN_VALUE,
            umgehung.values.maxOfOrNull { it.zuletztMs } ?: Long.MIN_VALUE,
        )

    /** Hat die App etwas, das das Fenster behalten muss? */
    val leer: Boolean
        get() = domains.isEmpty() && ohneName.isEmpty() && tage.isEmpty() && umgehung.isEmpty() && meldungen.isEmpty()
}

/**
 * Der ganze Stand des Auswerters (`:daten/NetzverkehrSpeicher`, `waechter/netzverkehr.json`).
 *
 * @property beginnMs erster Stapel mit Domains – Beginn der Lernphase für die automatische Grundlinie.
 * @property grundlinieMs ab hier gilt die Grundlinie (`null` = noch keine: nichts ist „neu“).
 * @property grundlinieVonHand mit PIN festgelegt (sonst automatisch nach [Netzverkehr.LERNPHASE_TAGE] Tagen).
 * @property aufzeichnen Schalter „Domains aufzeichnen“; `null` = Standard (an, solange `network_logging` im Soll ist).
 * @property neuLetzterLauf neue Domains (nach der Grundlinie) im letzten Stapel; [letzterLaufMs] dessen Zeit.
 * @property auswertungBeginnMs **F-Netzprotokoll-Auswertung (1.1.0):** erster ausgewerteter Stapel – Beginn der
 *   Lernzeit „Verkehr bei Sperre“ und des Schutzfensters der DNS-Etiketten.
 * @property stapelmarken die zuletzt verarbeiteten Stapel ([Stapelmarke], höchstens
 *   [Netzverkehr.HOECHST_STAPELMARKEN]).
 */
data class Netzverkehrstand(
    val apps: Map<String, Appverkehr> = emptyMap(),
    val beginnMs: Long? = null,
    val grundlinieMs: Long? = null,
    val grundlinieVonHand: Boolean = false,
    val aufzeichnen: Boolean? = null,
    val neuLetzterLauf: Int = 0,
    val letzterLaufMs: Long? = null,
    val auswertungBeginnMs: Long? = null,
    val stapelmarken: List<Stapelmarke> = emptyList(),
) {
    /** Ist [s] neu seit der Grundlinie? Ohne Grundlinie ist nichts neu. */
    fun neu(s: Domainspur): Boolean = grundlinieMs != null && !s.grundlinie

    /** Zeitpunkt, zu dem die automatische Grundlinie greift (`null` = schon gesetzt oder noch kein Stapel). */
    val automatischAbMs: Long?
        get() = if (grundlinieMs == null) beginnMs?.let { it + Netzverkehr.LERNPHASE_MS } else null
}

/**
 * Eine Zeile der App-Liste: Domains, davon neu, Verbindungen ohne Namen, zuletzt gesehen; **F-Netzprotokoll-Auswertung
 * (1.1.0):** [befunde] = Erkennungen mit Meldung in den letzten [Netzauswertung.OFFEN_TAGE] Tagen (nicht vertraut),
 * [umgehung] = die App hat Etiketten der DNS-Umgehung.
 */
data class Appzeile(
    val paket: String,
    val domains: Int,
    val neu: Int,
    val ohneName: Long,
    val zuletztMs: Long,
    val befunde: Set<Netzerkennung> = emptySet(),
    val umgehung: Boolean = false,
)

/**
 * **Auswerter „Netzverkehr“** (Domains je App aus dem Netzprotokoll #58) – rein, ohne Android. Aus einem Stapel
 * zählt Vigil je App die angefragten Hostnamen (`DnsEvent`) und nur die **Zahl** der Verbindungen ohne passende
 * DNS-Antwort (`ConnectEvent`); Adressen, Ports und Inhalte bleiben draußen.
 *
 * **Fenster statt Löschfunktion:** Jedes Schreiben ([aufnehmen], [beschneiden]) beschneidet den Stand auf die
 * Aufbewahrung von [AUFBEWAHRUNG_TAGE] Tagen (nach `zuletzt`), höchstens [HOECHST_DOMAINS_JE_APP] Domains je App
 * (die am längsten nicht gesehenen fallen heraus) und [HOECHST_APPS] Apps. So bleibt die Datei begrenzt, ohne
 * dass es eine Lösch-Aktion im Modell gibt (E-8/E-22). Eine vorgestellte Uhr hält nichts künstlich am Leben:
 * Einträge jenseits von „jetzt + 1 Tag“ werden ignoriert (wie N19 im Netzprotokoll).
 *
 * **Grundlinie:** [grundlinieSetzen] friert die aktuelle Domain-Menge je App ein; danach ist jede weitere Domain
 * „neu seit Grundlinie“. Ohne Grundlinie lernt der Auswerter [LERNPHASE_TAGE] Tage ab dem ersten Stapel und legt
 * die Grundlinie dann selbst fest (alles, was in der Lernphase erstmals auftrat, gehört dazu).
 *
 * **F-Netzprotokoll-Auswertung (1.1.0):** dieselbe Datei trägt die Zähler und Etiketten des Wächters (siehe
 * [Netzauswertung]); auch sie gehen durch dieses Fenster (E-14a: ≤ 30 Tage, nie Adressen oder Ports).
 */
@Suppress("TooManyFunctions") // je Schritt eine Funktion (Gültigkeit, Schlüssel, Aufnehmen, Fenster, Grundlinie, Liste)
object Netzverkehr {
    const val AUFBEWAHRUNG_TAGE: Int = 30
    const val HOECHST_DOMAINS_JE_APP: Int = 300
    const val HOECHST_APPS: Int = 150
    const val LERNPHASE_TAGE: Int = 7
    const val TAG_MS: Long = 24L * 60 * 60 * 1000
    const val AUFBEWAHRUNG_MS: Long = AUFBEWAHRUNG_TAGE * TAG_MS
    const val LERNPHASE_MS: Long = LERNPHASE_TAGE * TAG_MS

    /** F-Netzprotokoll-Auswertung (1.1.0): so viele Stapel merkt sich der Stand gegen doppelte Lieferung. */
    const val HOECHST_STAPELMARKEN: Int = 16

    /** Längster DNS-Name (RFC 1035); längere Werte sind kein Hostname und werden ignoriert. */
    const val HOECHST_NAMENSLAENGE: Int = 253

    /** Schlüssel für Ereignisse ohne Paketnamen (Android liefert manchmal keinen). */
    const val OHNE_PAKET: String = "?"

    /**
     * Hostname vereinheitlichen: klein, ohne Schlusspunkt; `null` = leer oder kein Hostname. I-4 (1.1.1): auch eine
     * Rückwärtsauflösung ([Netzprotokoll.rueckwaerts], Hostname „null“ oder `*.arpa`) ist keine Domain.
     */
    fun name(roh: String): String? {
        val n = roh.trim().trimEnd('.').lowercase()
        return n.takeIf {
            it.isNotEmpty() && it.length <= HOECHST_NAMENSLAENGE && it.none(Char::isWhitespace) &&
                !Netzprotokoll.rueckwaerts(it)
        }
    }

    /** Schlüssel einer App im Stand (leerer Paketname ⇒ [OHNE_PAKET]). */
    fun schluessel(paket: String?): String = paket?.takeIf { it.isNotBlank() } ?: OHNE_PAKET

    /** Gilt [e] im Fenster um [jetztMs] (nicht zu alt, nicht aus der Zukunft)? */
    fun gueltig(e: Netzeintrag, jetztMs: Long): Boolean = e.t <= jetztMs + TAG_MS && e.t >= jetztMs - AUFBEWAHRUNG_MS

    /**
     * Einen Stapel aufnehmen: DNS-Namen je App zählen, Verbindungen ohne Namen je Tag zählen, dann
     * Lernphase/Grundlinie und Fenster anwenden. [neuLetzterLauf] zählt die in **diesem** Stapel neu
     * hinzugekommenen Domains, die nach der Grundlinie liegen. [gesperrt] (F-Netzprotokoll-Auswertung) gibt neuen
     * Domains die Lage beim ersten Sehen mit; ohne Wissen bleibt sie unklar.
     */
    fun aufnehmen(
        alt: Netzverkehrstand,
        eintraege: List<Netzeintrag>,
        jetztMs: Long,
        gesperrt: (Long) -> Boolean? = { null },
    ): Netzverkehrstand {
        val gueltig = eintraege.filter { gueltig(it, jetztMs) }
        val apps = alt.apps.toMutableMap()
        val vorher = alt.apps.mapValues { it.value.domains.keys }
        for (e in gueltig.sortedBy { it.t }) {
            val paket = schluessel(e.paket)
            apps[paket] = zaehlen(apps[paket] ?: Appverkehr(), e, gesperrt)
        }
        val mitDns = gueltig.any { it.art == Netzeintrag.DNS && name(it.ziel) != null }
        val beginn = alt.beginnMs ?: gueltig.minOfOrNull { it.t }?.takeIf { mitDns }
        val gelernt = lernphase(alt.copy(apps = apps, beginnMs = beginn), jetztMs)
        val neu = gelernt.apps.entries.sumOf { (p, a) ->
            a.domains.count { (n, s) -> n !in vorher[p].orEmpty() && gelernt.neu(s) }
        }
        return beschneiden(gelernt.copy(neuLetzterLauf = neu, letzterLaufMs = jetztMs), jetztMs)
    }

    /** Ein Ereignis zählen: Tag und erstes Ereignis immer; DNS ⇒ Domain, Verbindung ohne Namen ⇒ Tageszähler. */
    private fun zaehlen(alt: Appverkehr, e: Netzeintrag, gesperrt: (Long) -> Boolean?): Appverkehr {
        val tag = e.t.floorDiv(TAG_MS)
        val a = alt.copy(
            tage = alt.tage + (tag to (alt.tage[tag] ?: 0L) + e.anzahl),
            erstmalsMs = minOf(alt.erstmalsMs ?: e.t, e.t),
        )
        return when {
            e.art == Netzeintrag.DNS -> name(e.ziel)?.let { n -> mitDomain(a, n, e, gesperrt) } ?: a
            e.art == Netzeintrag.VERBINDUNG && e.ohneName == true ->
                a.copy(ohneName = a.ohneName + (tag to (a.ohneName[tag] ?: 0L) + e.anzahl))
            else -> a
        }
    }

    private fun mitDomain(a: Appverkehr, n: String, e: Netzeintrag, gesperrt: (Long) -> Boolean?): Appverkehr {
        val bis = e.bisMs ?: e.t
        val s = a.domains[n]
        val neu = if (s == null) {
            Domainspur(e.t, bis, e.anzahl.toLong(), erstmalsGesperrt = gesperrt(e.t))
        } else {
            val frueher = e.t < s.erstmalsMs
            s.copy(
                erstmalsMs = minOf(s.erstmalsMs, e.t),
                zuletztMs = maxOf(s.zuletztMs, bis),
                anzahl = s.anzahl + e.anzahl,
                erstmalsGesperrt = if (frueher) gesperrt(e.t) else s.erstmalsGesperrt,
            )
        }
        return a.copy(domains = a.domains + (n to neu))
    }

    /**
     * Fenster anwenden (6-h-Lauf und jedes Schreiben): Lernphase prüfen, dann nichts älter als [AUFBEWAHRUNG_TAGE]
     * Tage, nichts jenseits von „jetzt + 1 Tag“, höchstens [HOECHST_DOMAINS_JE_APP] Domains je App und
     * [HOECHST_APPS] Apps (jeweils die zuletzt gesehenen bleiben). Leere Apps fallen heraus. Dasselbe Fenster gilt für
     * die Zähler und Etiketten der Netzprotokoll-Auswertung (E-14a).
     */
    fun beschneiden(stand: Netzverkehrstand, jetztMs: Long): Netzverkehrstand {
        val s = lernphase(stand, jetztMs)
        val grenze = jetztMs - AUFBEWAHRUNG_MS
        val zukunft = jetztMs + TAG_MS
        val ersterTag = grenze.floorDiv(TAG_MS)
        val letzterTag = zukunft.floorDiv(TAG_MS)
        val apps = s.apps.mapValues { (_, a) -> fenster(a, grenze, zukunft, ersterTag..letzterTag) }
            .filterValues { !it.leer }
            .entries.sortedWith(compareByDescending<Map.Entry<String, Appverkehr>> { it.value.zuletztMs }
                .thenBy { it.key })
            .take(HOECHST_APPS)
            .associate { it.key to it.value }
        val marken = s.stapelmarken.filter { it.bisMs in grenze..zukunft }.takeLast(HOECHST_STAPELMARKEN)
        return s.copy(
            apps = apps,
            stapelmarken = marken,
            auswertungBeginnMs = s.auswertungBeginnMs?.coerceIn(grenze, zukunft),
        )
    }

    /**
     * Eine App auf das Fenster beschneiden (Domains, Tageszähler, Etiketten, Meldungen, Sperrphase). I-4 (1.1.1):
     * gespeicherte Einträge, die keine Domain sind (Rückwärtsauflösung „null“ aus 1.1.0), fallen dabei heraus.
     */
    private fun fenster(a: Appverkehr, grenze: Long, zukunft: Long, tage: LongRange): Appverkehr {
        val domains = a.domains
            .filter { (n, s) -> name(n) != null && s.zuletztMs in grenze..zukunft && s.erstmalsMs <= zukunft }
            .entries.sortedWith(compareByDescending<Map.Entry<String, Domainspur>> { it.value.zuletztMs }
                .thenBy { it.key })
            .take(HOECHST_DOMAINS_JE_APP)
            .associate { it.key to it.value }
        val phaseAlt = a.sperre.phaseBisMs?.let { it < grenze } == true
        return a.copy(
            domains = domains,
            ohneName = a.ohneName.filter { (tag, n) -> tag in tage && n > 0 },
            tage = a.tage.filter { (tag, n) -> tag in tage && n > 0 },
            erstmalsMs = a.erstmalsMs?.coerceIn(grenze, zukunft),
            umgehung = a.umgehung.filterValues { it.zuletztMs in grenze..zukunft },
            sperre = if (phaseAlt) a.sperre.copy(phaseMs = null, phaseAnzahl = 0L, phaseBisMs = null) else a.sperre,
            meldungen = a.meldungen.filterValues { it.wandMs in grenze..zukunft },
        )
    }

    /** Grundlinie von Hand (PIN): die jetzt bekannten Domains aller Apps gehören dazu; Zähler „neu“ auf 0. */
    fun grundlinieSetzen(stand: Netzverkehrstand, jetztMs: Long): Netzverkehrstand = stand.copy(
        apps = stand.apps.mapValues { (_, a) ->
            a.copy(domains = a.domains.mapValues { it.value.copy(grundlinie = true) })
        },
        grundlinieMs = jetztMs,
        grundlinieVonHand = true,
        beginnMs = stand.beginnMs ?: jetztMs,
        neuLetzterLauf = 0,
    )

    /**
     * Automatische Grundlinie nach der Lernphase: alles, was **vor** ihrem Ende erstmals auftrat, gehört dazu –
     * auch wenn der erste Lauf nach der Lernphase erst Tage später kommt (die Zeit entscheidet, nicht der Lauf).
     */
    fun lernphase(stand: Netzverkehrstand, jetztMs: Long): Netzverkehrstand {
        val ab = stand.automatischAbMs?.takeIf { jetztMs >= it } ?: return stand
        return stand.copy(
            apps = stand.apps.mapValues { (_, a) ->
                a.copy(domains = a.domains.mapValues { (_, s) -> einfrieren(s, ab) })
            },
            grundlinieMs = ab,
            grundlinieVonHand = false,
        )
    }

    private fun einfrieren(s: Domainspur, abMs: Long): Domainspur = if (s.erstmalsMs <
        abMs) s.copy(grundlinie = true) else s

    /**
     * Liste der Apps für die Seite: meiste neue Domains zuerst, dann zuletzt gesehen. F-Netzprotokoll-Auswertung: mit
     * den offenen Befunden (Meldung in den letzten 7 Tagen vor dem letzten Stapel, nicht vertraut).
     */
    fun uebersicht(stand: Netzverkehrstand): List<Appzeile> = stand.apps.map { (p, a) ->
        val ab = (stand.letzterLaufMs ?: 0L) - Netzauswertung.OFFEN_TAGE * TAG_MS
        val befunde = a.meldungen.filter { (k, m) -> m.wandMs >= ab && k !in a.vertraut }.keys
        val d = echte(a)
        Appzeile(p, d.size, d.values.count(stand::neu), a.ohneNameGesamt, a.zuletztMs, befunde, a.umgehung.isNotEmpty())
    }.sortedWith(compareByDescending<Appzeile> { it.neu }.thenByDescending { it.zuletztMs }.thenBy { it.paket })

    /** I-4 (1.1.1): die Domains einer App ohne gespeicherte Rückwärtsauflösungen (bis zum nächsten Schreiben). */
    private fun echte(a: Appverkehr): Map<String, Domainspur> = a.domains.filterKeys { name(it) != null }

    /** Domains einer App, zuletzt gesehen zuerst; [nurNeue] = nur „neu seit Grundlinie“. */
    fun domains(stand: Netzverkehrstand, paket: String, nurNeue: Boolean = false): List<Pair<String, Domainspur>> =
        stand.apps[paket]?.let(::echte).orEmpty().entries
            .filter { !nurNeue || stand.neu(it.value) }
            .sortedWith(compareByDescending<Map.Entry<String, Domainspur>> { it.value.zuletztMs }.thenBy { it.key })
            .map { it.key to it.value }

    /** Neue Domains und Apps mit neuen Domains insgesamt (Kopf der Seite). */
    fun neuGesamt(stand: Netzverkehrstand): Pair<Int, Int> {
        val je = stand.apps.values.map { a -> echte(a).values.count(stand::neu) }
        return je.sum() to je.count { it > 0 }
    }

    /** Schalter „Domains aufzeichnen“: ausdrücklicher Wert, sonst an genau dann, wenn `network_logging` im Soll ist. */
    fun aufzeichnen(stand: Netzverkehrstand, netzprotokollImSoll: Boolean): Boolean =
        stand.aufzeichnen ?: netzprotokollImSoll
}
