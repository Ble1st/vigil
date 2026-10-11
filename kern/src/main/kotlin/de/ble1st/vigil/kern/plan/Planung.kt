package de.ble1st.vigil.kern.plan

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.pruefstelle.Relevanz

/** Richtung eines Schritts: Einschalten verschärft, Ausschalten lockert (für jede Katalog-ID, `Richtlinie`). */
enum class Richtung { VERSCHAERFUNG, LOCKERUNG }

/**
 * Ein Schritt des Änderungspfads für genau eine ID.
 *
 * @property an Zielwert (Soll und Gerät).
 * @property unterstuetzt auf diesem Gerät gibt es eine Maßnahme; sonst ändert der Schritt nur den Soll
 *   („nicht unterstützt“).
 * @property geraetNoetig das Gerät hat (laut Rücklesen) nicht schon den Zielwert; unlesbar zählt als nötig.
 */
data class Planschritt(val id: KatalogId, val an: Boolean, val unterstuetzt: Boolean, val geraetNoetig: Boolean) {
    val richtung: Richtung get() = if (an) Richtung.VERSCHAERFUNG else Richtung.LOCKERUNG

    /** Der Schritt wirkt am Gerät. */
    val wirkt: Boolean get() = unterstuetzt && geraetNoetig
}

/**
 * Ergebnis der Planung: Schritte in Ausführungsreihenfolge und der neue Soll.
 *
 * @property sollNeu der Soll nach dem Vorgang (bei [Auftrag.Abgleich] unverändert).
 */
data class Aenderungsplan(val schritte: List<Planschritt>, val sollNeu: Soll) {
    /** Alle Lockerungen (Soll oder Gerät) – deckt der PIN-Nachweis. */
    val aus: Set<KatalogId> get() = schritte.filter { !it.an }.mapTo(sortedSetOf()) { it.id }

    /** Alle Verschärfungen. */
    val ein: Set<KatalogId> get() = schritte.filter { it.an }.mapTo(sortedSetOf()) { it.id }

    /** Verschärfungen, die am Gerät wirken – nur sie sieht die Prüfstelle als „neu“. */
    val einAmGeraet: Set<KatalogId> get() = schritte.filter { it.an && it.wirkt }.mapTo(sortedSetOf()) { it.id }

    /** Lockerungen, die am Gerät wirken. */
    val ausAmGeraet: Set<KatalogId> get() = schritte.filter { !it.an && it.wirkt }.mapTo(sortedSetOf()) { it.id }

    val istLeer: Boolean get() = schritte.isEmpty()
}

/**
 * Auftrag → Schritte (Konzept §4.3 `Plan.schritte`, Plan §2.6 Schritt 1). Rein und deterministisch: das
 * Gerät kommt nur als Lesefunktion [ist] und als Menge der unterstützten IDs herein.
 *
 * **Umfang je Auftrag:**
 * * [Auftrag.Einzeln]: genau diese ID (Soll-Änderung oder Abweichung des Geräts).
 * * [Auftrag.Wahl]: jede ID, deren Soll-Zugehörigkeit sich ändert, und jede Soll-ID, die am Gerät fehlt.
 *   IDs außerhalb des Solls, die am Gerät an sind („zuviel“), fasst eine Wahl nicht an – sie zu lösen wäre
 *   eine Lockerung, die niemand bestellt hat (der Abgleich meldet sie nur).
 * * [Auftrag.Abgleich]: die genannten IDs des Solls, die am Gerät nicht an sind; nie eine Lockerung.
 * * [Auftrag.Uebernahme] (E-27): alle unterstützten Katalog-IDs, die am Gerät an sind, werden Soll (Wahl ohne
 *   Stufe, IDs einzeln); am Gerät ändert sich nichts (nur Soll-Schritte).
 *
 * **Reihenfolge** (Warden `ConfigExporter.computePreview`: erst Deaktivierungen, dann Aktivierungen), in
 * Vigil verfeinert:
 * 1. alle Lockerungen, nach ID sortiert – jeder Zwischenstand ist dann eine Teilmenge des alten Stands und
 *    kann keine Kombination bilden, die die Prüfstelle nicht beurteilt hat (z. B. ein Trio, das erst durch
 *    Ein-vor-Aus entstünde);
 * 2. Verschärfungen ohne Aussperr-Relevanz, sortiert – darunter die Absicherungen anderer Regeln
 *    (`auto_time` vor `config_date_time`, L8);
 * 3. aussperr-relevante Verschärfungen zuletzt, sortiert – bricht der Vorgang ab, fehlen eher die
 *    riskanten Sperren als ihre Absicherungen.
 */
object Planung {
    fun planen(
        auftrag: Auftrag,
        soll: Soll,
        ist: (KatalogId) -> Boolean?,
        unterstuetzt: Set<KatalogId>,
        frpKonten: Int?,
    ): Aenderungsplan {
        // Unlesbare Konto-Zahl: wie bisher (eine Lockerung darf nicht an fehlenden Fakten scheitern und
        // `frp_policy` nicht still aus dem Soll fallen).
        val frp = frpKonten ?: if (soll.ids.any { Katalog.finde(it)?.brauchtKonto == true }) 1 else 0
        val sollNeu = sollNeu(auftrag, soll, ist, unterstuetzt, frp)
        val bereich: Set<KatalogId> = when (auftrag) {
            is Auftrag.Einzeln -> setOf(auftrag.id)
            is Auftrag.Wahl -> (soll.ids - sollNeu.ids) + (sollNeu.ids - soll.ids) +
                sollNeu.ids.filter { ist(it) != true }
            is Auftrag.Abgleich -> auftrag.ids.filter { it in soll.ids && ist(it) != true }.toSet()
            Auftrag.Uebernahme -> soll.ids + sollNeu.ids
            is Auftrag.Reaktionswahl, is Auftrag.Appauftrag, is Auftrag.Laufzeit, is Auftrag.Kiosk -> emptySet()
        }
        val schritte = bereich.mapNotNull { id ->
            val an = id in sollNeu.ids
            val geraetNoetig = ist(id) != an
            val sollAendert = (id in soll.ids) != an
            if (sollAendert || geraetNoetig) Planschritt(id, an, id in unterstuetzt, geraetNoetig) else null
        }
        return Aenderungsplan(reihenfolge(schritte), sollNeu)
    }

    private fun sollNeu(
        auftrag: Auftrag,
        soll: Soll,
        ist: (KatalogId) -> Boolean?,
        unterstuetzt: Set<KatalogId>,
        frp: Int,
    ): Soll = when (auftrag) {
        is Auftrag.Einzeln -> {
            // Nur diese eine ID ändert ihre Soll-Zugehörigkeit (und nur, wenn sie wirkt).
            val wahl = einzeln(soll.wahl, auftrag.id, auftrag.an)
            // N13 (transparenz): eine frp-gated ID ohne FRP-Konto wird auch bei `an=true` als AUS geführt
            // (`wirksam(wahl, frp=0)` lässt sie aus) – der Nutzer-Intent landet nicht im Soll. Dokumentiert in
            // der Richtlinien-Erklärung (`rl_frp_policy_text`) und auf der FRP-Konten-Seite (`frp_text`).
            val an = auftrag.an && auftrag.id in Profile.wirksam(wahl, frp)
            val ids = if (an) soll.ids + auftrag.id else soll.ids - auftrag.id
            soll.copy(wahl = wahl, ids = ids.toSortedSet())
        }
        is Auftrag.Wahl -> soll.copy(wahl = auftrag.wahl, ids = Profile.wirksam(auftrag.wahl, frp))
        is Auftrag.Abgleich, is Auftrag.Reaktionswahl, is Auftrag.Appauftrag, is Auftrag.Laufzeit, is Auftrag.Kiosk,
        -> soll
        Auftrag.Uebernahme -> uebernahme(ist, unterstuetzt, frp)
    }

    /** Der rückgelesene Ist (nur lesbar „an“, nur Katalog-IDs) als Soll; Einführung danach Pflicht (E-27). */
    private fun uebernahme(ist: (KatalogId) -> Boolean?, unterstuetzt: Set<KatalogId>, frp: Int): Soll {
        val an = (unterstuetzt intersect Katalog.ids).filterTo(sortedSetOf()) { ist(it) == true }
        val wahl = Richtlinienwahl(stufe = null, ein = an)
        return Soll(wahl, Profile.wirksam(wahl, frp), einfuehrungOffen = true)
    }

    /**
     * Einzelne ID ein- oder ausschalten: Gehört sie zur Stufe oder zu einem aktiven Zusatz, wird sie dort
     * ab- bzw. wieder zugewählt (`aus`), sonst einzeln geführt (`ein`).
     */
    fun einzeln(wahl: Richtlinienwahl, id: KatalogId, an: Boolean): Richtlinienwahl {
        val ausWahl = id in Profile.ids(wahl.stufe) || wahl.zusatz.any { id in Profile.ids(it) }
        return when {
            an && ausWahl -> wahl.copy(aus = (wahl.aus - id).toSortedSet())
            an -> wahl.copy(ein = (wahl.ein + id).toSortedSet(), aus = (wahl.aus - id).toSortedSet())
            ausWahl -> wahl.copy(ein = (wahl.ein - id).toSortedSet(), aus = (wahl.aus + id).toSortedSet())
            else -> wahl.copy(ein = (wahl.ein - id).toSortedSet())
        }
    }

    /** Ausführungsreihenfolge (siehe Objektdoku): Lockerungen, neutrale, dann aussperr-relevante Verschärfungen. */
    fun reihenfolge(schritte: Collection<Planschritt>): List<Planschritt> = schritte.sortedWith(
        compareBy<Planschritt>({ rang(it) }, { it.id }),
    )

    private fun rang(s: Planschritt): Int = when {
        !s.an -> 0
        !Relevanz.istRelevant(s.id) -> 1
        else -> 2
    }
}
