package de.ble1st.vigil.kern.protokoll

import kotlinx.serialization.Serializable

/**
 * Ein Eintrag des **Netzprotokolls** (#58, E-14, Experte `network_logging`): nur Metadaten, **keine Nutzdaten** –
 * Zeit, App (Paket), Art und Ziel (DNS: angefragter Name; Verbindung: Adresse und Port). Die Antwortadressen einer
 * DNS-Anfrage werden nur gezählt, nicht gespeichert. [anzahl] fasst gleiche Einträge binnen [Netzprotokoll.FALTEN_MS]
 * zusammen (bis [bisMs]).
 *
 * [ohneName] (nur Verbindungen, Auswerter „Netzverkehr“): `true` = zur Zieladresse gab es im **selben Stapel** keine
 * DNS-Antwort (`:geraet` vergleicht die Adressen nur im Speicher, gespeichert werden sie nie); `null` = nicht bestimmt.
 */
@Serializable
data class Netzeintrag(
    val t: Long,
    val paket: String?,
    val art: String,
    val ziel: String,
    val port: Int? = null,
    val antworten: Int? = null,
    val anzahl: Int = 1,
    val bisMs: Long? = null,
    val ohneName: Boolean? = null,
) {
    companion object {
        const val DNS: String = "dns"
        const val VERBINDUNG: String = "connect"
    }
}

/**
 * Regeln des Netzprotokolls – rein. **Aufbewahrung höchstens [AUFBEWAHRUNG_TAGE] Tage (E-14, hart)**: bei jedem
 * Abruf und im Tageslauf fällt alles Ältere weg; dazu eine Obergrenze an Einträgen und Bytes (die ältesten gehen
 * zuerst). Kein Auswerter, keine Ereignisse – nur Ablage und Anzeige.
 */
object Netzprotokoll {
    /** E-14: Aufbewahrung ≤ 7 Tage (Konsist prüft die Konstante). */
    const val AUFBEWAHRUNG_TAGE: Int = 7
    const val AUFBEWAHRUNG_MS: Long = AUFBEWAHRUNG_TAGE * 24L * 60 * 60 * 1000
    const val HOECHST_EINTRAEGE: Int = 5_000
    const val HOECHST_BYTES: Long = 2L * 1024 * 1024

    /** N19: Zukunfts-Obergrenze – nichts jenseits von [jetztMs] + [TAG_MS] (eine vorgestellte Uhr …). */
    const val TAG_MS: Long = 24L * 60 * 60 * 1000

    /** Gleiche DNS-Anfrage bzw. Verbindung (App + Ziel + Port) binnen 10 min wird ein Eintrag (Warden S9-1). */
    const val FALTEN_MS: Long = 10 * 60_000L

    /**
     * Bereinigen: nichts älter als [AUFBEWAHRUNG_MS] vor [jetztMs] und nichts aus der Zukunft jenseits von
     * [jetztMs] + [TAG_MS] (N19 – eine zurückgestellte Uhr hält alte Einträge nicht am Leben, eine vorgestellte
     * nicht neue), höchstens [HOECHST_EINTRAEGE] und [HOECHST_BYTES] (gemessen mit [groesse]), neueste bleiben.
     * Ergebnis zeitlich aufsteigend.
     */
    fun bereinigen(
        eintraege: List<Netzeintrag>,
        jetztMs: Long,
        groesse: (Netzeintrag) -> Int = { it.toString().length + 1 },
    ): List<Netzeintrag> {
        val grenze = jetztMs - AUFBEWAHRUNG_MS
        val frisch = eintraege.filter { e -> (e.bisMs ?: e.t) >= grenze && e.t >= grenze && e.t <= jetztMs + TAG_MS }
            .sortedBy { it.t }
            .takeLast(HOECHST_EINTRAEGE)
        var bytes = 0L
        val behalten = ArrayDeque<Netzeintrag>()
        for (e in frisch.asReversed()) {
            bytes += groesse(e)
            if (bytes > HOECHST_BYTES) break
            behalten.addFirst(e)
        }
        return behalten.toList()
    }

    /** Zusammenfassen: gleiche Art/App/Ziel/Port binnen [FALTEN_MS] ⇒ ein Eintrag mit [Netzeintrag.anzahl]. */
    fun falten(neu: List<Netzeintrag>): List<Netzeintrag> {
        val offen = linkedMapOf<String, Netzeintrag>()
        val fertig = mutableListOf<Netzeintrag>()
        for (e in neu.sortedBy { it.t }) {
            val k = "${e.art}|${e.paket}|${e.ziel}|${e.port}"
            val g = offen[k]
            if (g != null && e.t - g.t <= FALTEN_MS) {
                offen[k] = g.copy(anzahl = g.anzahl + e.anzahl, bisMs = maxOf(g.bisMs ?: g.t, e.bisMs ?: e.t))
            } else {
                g?.let(fertig::add)
                offen[k] = e
            }
        }
        return (fertig + offen.values).sortedBy { it.t }
    }
}
