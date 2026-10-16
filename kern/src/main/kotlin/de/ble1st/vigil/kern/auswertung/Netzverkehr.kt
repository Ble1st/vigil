package de.ble1st.vigil.kern.auswertung

import de.ble1st.vigil.kern.protokoll.Netzeintrag

/**
 * Eine Domain einer App im Auswerter „Netzverkehr“: erstmals/zuletzt gesehen (Wanduhr) und wie oft.
 *
 * @property grundlinie die Domain gehörte zur eingefrorenen Menge, als die Grundlinie festgelegt wurde – danach ist
 *   sie nie „neu“. Eine Domain, die über die Aufbewahrung oder die Obergrenze herausfällt und später wiederkommt,
 *   zählt wieder als neu (bewusst: Vigil merkt sich keine Liste außerhalb des Fensters).
 */
data class Domainspur(val erstmalsMs: Long, val zuletztMs: Long, val anzahl: Long, val grundlinie: Boolean = false)

/**
 * Netzverkehr einer App: [domains] (Hostname → Spur) und die **Verbindungen ohne DNS-Namen** je Tag
 * ([ohneName]: Tagesnummer seit 1970 in UTC → Anzahl) – Zieladressen werden nie gespeichert, nur gezählt.
 */
data class Appverkehr(val domains: Map<String, Domainspur> = emptyMap(), val ohneName: Map<Long, Long> = emptyMap()) {
    val ohneNameGesamt: Long get() = ohneName.values.sum()

    /** Jüngster Zeitpunkt der App (für die App-Obergrenze); Verbindungen ohne Namen zählen mit dem Tagesbeginn. */
    val zuletztMs: Long
        get() = maxOf(
            domains.values.maxOfOrNull { it.zuletztMs } ?: Long.MIN_VALUE,
            ohneName.keys.maxOfOrNull { it * Netzverkehr.TAG_MS } ?: Long.MIN_VALUE,
        )
}

/**
 * Der ganze Stand des Auswerters (`:daten/NetzverkehrSpeicher`, `waechter/netzverkehr.json`).
 *
 * @property beginnMs erster Stapel mit Domains – Beginn der Lernphase für die automatische Grundlinie.
 * @property grundlinieMs ab hier gilt die Grundlinie (`null` = noch keine: nichts ist „neu“).
 * @property grundlinieVonHand mit PIN festgelegt (sonst automatisch nach [Netzverkehr.LERNPHASE_TAGE] Tagen).
 * @property aufzeichnen Schalter „Domains aufzeichnen“; `null` = Standard (an, solange `network_logging` im Soll ist).
 * @property neuLetzterLauf neue Domains (nach der Grundlinie) im letzten Stapel; [letzterLaufMs] dessen Zeit.
 */
data class Netzverkehrstand(
    val apps: Map<String, Appverkehr> = emptyMap(),
    val beginnMs: Long? = null,
    val grundlinieMs: Long? = null,
    val grundlinieVonHand: Boolean = false,
    val aufzeichnen: Boolean? = null,
    val neuLetzterLauf: Int = 0,
    val letzterLaufMs: Long? = null,
) {
    /** Ist [s] neu seit der Grundlinie? Ohne Grundlinie ist nichts neu. */
    fun neu(s: Domainspur): Boolean = grundlinieMs != null && !s.grundlinie

    /** Zeitpunkt, zu dem die automatische Grundlinie greift (`null` = schon gesetzt oder noch kein Stapel). */
    val automatischAbMs: Long?
        get() = if (grundlinieMs == null) beginnMs?.let { it + Netzverkehr.LERNPHASE_MS } else null
}

/** Eine Zeile der App-Liste: Domains, davon neu, Verbindungen ohne Namen, zuletzt gesehen. */
data class Appzeile(val paket: String, val domains: Int, val neu: Int, val ohneName: Long, val zuletztMs: Long)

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
 */
object Netzverkehr {
    const val AUFBEWAHRUNG_TAGE: Int = 30
    const val HOECHST_DOMAINS_JE_APP: Int = 300
    const val HOECHST_APPS: Int = 150
    const val LERNPHASE_TAGE: Int = 7
    const val TAG_MS: Long = 24L * 60 * 60 * 1000
    const val AUFBEWAHRUNG_MS: Long = AUFBEWAHRUNG_TAGE * TAG_MS
    const val LERNPHASE_MS: Long = LERNPHASE_TAGE * TAG_MS

    /** Längster DNS-Name (RFC 1035); längere Werte sind kein Hostname und werden ignoriert. */
    const val HOECHST_NAMENSLAENGE: Int = 253

    /** Schlüssel für Ereignisse ohne Paketnamen (Android liefert manchmal keinen). */
    const val OHNE_PAKET: String = "?"

    /** Hostname vereinheitlichen: klein, ohne Schlusspunkt; `null` = leer oder kein Hostname. */
    fun name(roh: String): String? {
        val n = roh.trim().trimEnd('.').lowercase()
        return n.takeIf { it.isNotEmpty() && it.length <= HOECHST_NAMENSLAENGE && it.none(Char::isWhitespace) }
    }

    /**
     * Einen Stapel aufnehmen: DNS-Namen je App zählen, Verbindungen ohne Namen je Tag zählen, dann
     * Lernphase/Grundlinie und Fenster anwenden. [neuLetzterLauf] zählt die in **diesem** Stapel neu
     * hinzugekommenen Domains, die nach der Grundlinie liegen.
     */
    fun aufnehmen(alt: Netzverkehrstand, eintraege: List<Netzeintrag>, jetztMs: Long): Netzverkehrstand {
        val grenze = jetztMs + TAG_MS
        val gueltig = eintraege.filter { it.t <= grenze && it.t >= jetztMs - AUFBEWAHRUNG_MS }
        val apps = alt.apps.toMutableMap()
        val vorher = alt.apps.mapValues { it.value.domains.keys }
        for (e in gueltig.sortedBy { it.t }) {
            val paket = e.paket?.takeIf { it.isNotBlank() } ?: OHNE_PAKET
            apps[paket] = zaehlen(apps[paket] ?: Appverkehr(), e)
        }
        val mitDns = gueltig.any { it.art == Netzeintrag.DNS && name(it.ziel) != null }
        val beginn = alt.beginnMs ?: gueltig.minOfOrNull { it.t }?.takeIf { mitDns }
        val gelernt = lernphase(alt.copy(apps = apps, beginnMs = beginn), jetztMs)
        val neu = gelernt.apps.entries.sumOf { (p, a) ->
            a.domains.count { (n, s) -> n !in vorher[p].orEmpty() && gelernt.neu(s) }
        }
        return beschneiden(gelernt.copy(neuLetzterLauf = neu, letzterLaufMs = jetztMs), jetztMs)
    }

    /** Ein Ereignis zählen: DNS ⇒ Domain, Verbindung ohne Namen ⇒ Tageszähler, sonst nichts. */
    private fun zaehlen(a: Appverkehr, e: Netzeintrag): Appverkehr = when {
        e.art == Netzeintrag.DNS -> name(e.ziel)?.let { n -> mitDomain(a, n, e) } ?: a
        e.art == Netzeintrag.VERBINDUNG && e.ohneName == true -> {
            val tag = e.t.floorDiv(TAG_MS)
            a.copy(ohneName = a.ohneName + (tag to (a.ohneName[tag] ?: 0L) + e.anzahl))
        }
        else -> a
    }

    private fun mitDomain(a: Appverkehr, n: String, e: Netzeintrag): Appverkehr {
        val bis = e.bisMs ?: e.t
        val s = a.domains[n]
        val neu = if (s == null) {
            Domainspur(e.t, bis, e.anzahl.toLong())
        } else {
            s.copy(
                erstmalsMs = minOf(s.erstmalsMs, e.t),
                zuletztMs = maxOf(s.zuletztMs, bis),
                anzahl = s.anzahl + e.anzahl,
            )
        }
        return a.copy(domains = a.domains + (n to neu))
    }

    /**
     * Fenster anwenden (6-h-Lauf und jedes Schreiben): Lernphase prüfen, dann nichts älter als [AUFBEWAHRUNG_TAGE]
     * Tage, nichts jenseits von „jetzt + 1 Tag“, höchstens [HOECHST_DOMAINS_JE_APP] Domains je App und
     * [HOECHST_APPS] Apps (jeweils die zuletzt gesehenen bleiben). Leere Apps fallen heraus.
     */
    fun beschneiden(stand: Netzverkehrstand, jetztMs: Long): Netzverkehrstand {
        val s = lernphase(stand, jetztMs)
        val grenze = jetztMs - AUFBEWAHRUNG_MS
        val zukunft = jetztMs + TAG_MS
        val ersterTag = grenze.floorDiv(TAG_MS)
        val letzterTag = zukunft.floorDiv(TAG_MS)
        val apps = s.apps.mapValues { (_, a) ->
            Appverkehr(
                domains = a.domains.filterValues { it.zuletztMs in grenze..zukunft && it.erstmalsMs <= zukunft }
                    .entries.sortedWith(compareByDescending<Map.Entry<String, Domainspur>> { it.value.zuletztMs }
                        .thenBy { it.key })
                    .take(HOECHST_DOMAINS_JE_APP)
                    .associate { it.key to it.value },
                ohneName = a.ohneName.filter { (tag, n) -> tag in ersterTag..letzterTag && n > 0 },
            )
        }.filterValues { it.domains.isNotEmpty() || it.ohneName.isNotEmpty() }
            .entries.sortedWith(compareByDescending<Map.Entry<String, Appverkehr>> { it.value.zuletztMs }
                .thenBy { it.key })
            .take(HOECHST_APPS)
            .associate { it.key to it.value }
        return s.copy(apps = apps)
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

    /** Liste der Apps für die Seite: meiste neue Domains zuerst, dann zuletzt gesehen. */
    fun uebersicht(stand: Netzverkehrstand): List<Appzeile> = stand.apps.map { (p, a) ->
        Appzeile(p, a.domains.size, a.domains.values.count(stand::neu), a.ohneNameGesamt, a.zuletztMs)
    }.sortedWith(compareByDescending<Appzeile> { it.neu }.thenByDescending { it.zuletztMs }.thenBy { it.paket })

    /** Domains einer App, zuletzt gesehen zuerst; [nurNeue] = nur „neu seit Grundlinie“. */
    fun domains(stand: Netzverkehrstand, paket: String, nurNeue: Boolean = false): List<Pair<String, Domainspur>> =
        stand.apps[paket]?.domains.orEmpty().entries
            .filter { !nurNeue || stand.neu(it.value) }
            .sortedWith(compareByDescending<Map.Entry<String, Domainspur>> { it.value.zuletztMs }.thenBy { it.key })
            .map { it.key to it.value }

    /** Neue Domains und Apps mit neuen Domains insgesamt (Kopf der Seite). */
    fun neuGesamt(stand: Netzverkehrstand): Pair<Int, Int> {
        val je = stand.apps.values.map { a -> a.domains.values.count(stand::neu) }
        return je.sum() to je.count { it > 0 }
    }

    /** Schalter „Domains aufzeichnen“: ausdrücklicher Wert, sonst an genau dann, wenn `network_logging` im Soll ist. */
    fun aufzeichnen(stand: Netzverkehrstand, netzprotokollImSoll: Boolean): Boolean =
        stand.aufzeichnen ?: netzprotokollImSoll
}
