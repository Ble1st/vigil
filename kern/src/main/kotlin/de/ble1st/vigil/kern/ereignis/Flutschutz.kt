package de.ble1st.vigil.kern.ereignis

import kotlinx.serialization.Serializable

/**
 * Zusammenfassung gefalteter Ereignisse einer Art (Vermerkzeile im Protokoll, Warden `AuditFlutschutz`
 * „Zusammengefasst: 37-mal in 12 min …“).
 */
@Serializable
data class Zusammenfassung(
    val art: Ereignisart,
    val anzahl: Int,
    val ersteWandMs: Long,
    val letzteWandMs: Long,
    val letzteStufe: Meldestufe,
) {
    val text: String
        get() = "Zusammengefasst: $art $anzahl-mal in ${minuten(letzteWandMs - ersteWandMs)} min"
}

private const val MINUTE_MS = 60_000L

/** Ganze Minuten einer Spanne, mindestens 1 (Warden `ProtokollFlut.Gruppe.minuten`). */
private fun minuten(ms: Long): Long = maxOf(1L, (maxOf(0L, ms) + MINUTE_MS - 1) / MINUTE_MS)

/**
 * Flutschutz je Ereignisart (Warden `data/AuditFlutschutz.kt`, `data/ProtokollFlut.kt`; Plan §5.4 #56): In einem
 * Fenster von [FENSTER_MS] (Laufuhr) werden höchstens [KONTINGENT] Ereignisse einer Art einzeln protokolliert und
 * gemeldet; weitere werden nur gezählt und beim ersten Ereignis nach dem Fenster (oder bei [abschliessen]) als
 * **eine** [Zusammenfassung] geschrieben. Je Fenster entstehen so höchstens `KONTINGENT + 1` Zeilen je Art und
 * Stufenklasse (Eigenschaft PE4).
 *
 * **GEFAHR hat Vorrang (W-03):** Ereignisse der Stufe [Meldestufe.GEFAHR] zählen gegen ein **eigenes** Kontingent
 * ([Fenster.gefahr]); harmlose Ereignisse derselben Art (Konten an/ab, Protokolleinträge) können es nicht
 * aufbrauchen („Flood-then-hide“). Erst die GEFAHR-Flut selbst wird gefaltet, und diese Zusammenfassung wird
 * gemeldet (`Ereignisse`) – nie still.
 *
 * Gefaltete Ereignisse lösen weiter ihre Reaktion aus – nur ohne Meldung (`Ereignisse`): Reaktionen
 * verschärfen nur, und der Neustart hat seinen eigenen Schleifenschutz. Eine kleinere Laufuhr (Neustart)
 * beendet das Fenster.
 */
object Flutschutz {
    const val FENSTER_MS: Long = 60 * 60_000L
    const val KONTINGENT: Int = 10

    /** Zustand einer Art; [beginnLaufMs] < 0 = kein Fenster offen. */
    data class Fenster(
        val beginnLaufMs: Long = -1L,
        val einzeln: Int = 0,
        val gefaltet: Int = 0,
        val ersteWandMs: Long = 0L,
        val letzteWandMs: Long = 0L,
        val letzteStufe: Meldestufe = Meldestufe.HINWEIS,
        /** Einzeln behandelte GEFAHR-Ereignisse dieses Fensters (eigenes Kontingent, W-03). */
        val gefahr: Int = 0,
        /** Davon gefaltete GEFAHR-Ereignisse (löst die Sammelmeldung aus, unabhängig von harmlos Gefaltetem). */
        val gefahrGefaltet: Int = 0,
    )

    data class Stand(val je: Map<Ereignisart, Fenster> = emptyMap())

    /**
     * @property einzeln das Ereignis wird einzeln protokolliert und gemeldet.
     * @property zusammenfassungen vorher zu schreibende Vermerkzeilen (abgelaufenes Fenster).
     */
    data class Entscheidung(val einzeln: Boolean, val zusammenfassungen: List<Zusammenfassung>, val stand: Stand)

    fun pruefen(stand: Stand, e: Ereignis): Entscheidung {
        val f = stand.je[e.art] ?: Fenster()
        if (vorbei(f, e.laufMs)) {
            val gefahr = e.stufe == Meldestufe.GEFAHR
            val neu = Fenster(
                beginnLaufMs = e.laufMs,
                einzeln = if (gefahr) 0 else 1,
                gefahr = if (gefahr) 1 else 0,
            )
            return Entscheidung(true, listOfNotNull(zusammenfassung(e.art, f)), Stand(stand.je + (e.art to neu)))
        }
        val gefahr = e.stufe == Meldestufe.GEFAHR
        val frei = if (gefahr) f.gefahr < KONTINGENT else f.einzeln < KONTINGENT
        val neu = if (frei) {
            if (gefahr) f.copy(gefahr = f.gefahr + 1) else f.copy(einzeln = f.einzeln + 1)
        } else {
            f.copy(
                gefaltet = f.gefaltet + 1,
                gefahrGefaltet = if (gefahr) f.gefahrGefaltet + 1 else f.gefahrGefaltet,
                ersteWandMs = if (f.gefaltet == 0) e.wandMs else f.ersteWandMs,
                letzteWandMs = e.wandMs,
                // die höchste gefaltete Stufe bleibt stehen: ein gefaltetes GEFAHR darf nicht verblassen (W-03)
                letzteStufe = if (f.gefaltet == 0) e.stufe else maxOf(f.letzteStufe, e.stufe),
            )
        }
        return Entscheidung(neu.gefaltet == f.gefaltet, emptyList(), Stand(stand.je + (e.art to neu)))
    }

    /** Offene Zusammenfassungen abgelaufener Fenster (6-h-Takt, vor dem Wochenbericht, vor einem Export). */
    fun abschliessen(stand: Stand, jetztLaufMs: Long, erzwingen: Boolean = false): Pair<List<Zusammenfassung>, Stand> {
        val faellig = stand.je.filter { (_, f) -> f.gefaltet > 0 && (erzwingen || vorbei(f, jetztLaufMs)) }
        val texte = faellig.entries.sortedBy { it.key }.mapNotNull { (art, f) -> zusammenfassung(art, f) }
        val rest = stand.je.mapValues { (art, f) ->
            if (art in
                faellig) f.copy(gefaltet = 0, gefahrGefaltet = 0) else f
        }
        return texte to Stand(rest)
    }

    private fun vorbei(f: Fenster, jetztLaufMs: Long): Boolean =
        f.beginnLaufMs < 0L || jetztLaufMs < f.beginnLaufMs || jetztLaufMs - f.beginnLaufMs >= FENSTER_MS

    private fun zusammenfassung(art: Ereignisart, f: Fenster): Zusammenfassung? =
        if (f.gefaltet <= 0) null else Zusammenfassung(art, f.gefaltet, f.ersteWandMs, f.letzteWandMs, f.letzteStufe)
}
