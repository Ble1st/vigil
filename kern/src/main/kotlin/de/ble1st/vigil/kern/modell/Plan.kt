package de.ble1st.vigil.kern.modell

/** Ein Schritt des Änderungspfads: eine ID ein- oder ausschalten. */
data class Schritt(val id: KatalogId, val an: Boolean)

/**
 * Gewünschte Änderungen als Diff (Konzept §4.3 `Plan`): erst alle [aus], dann alle [ein], je sortiert
 * (Warden: „erst Deaktivierungen, dann Aktivierungen, nur Änderungen“).
 */
data class Plan(val aus: Set<KatalogId>, val ein: Set<KatalogId>) {
    init {
        require(aus.intersect(ein).isEmpty()) { "ID zugleich ein und aus: ${aus.intersect(ein)}" }
    }

    val schritte: List<Schritt>
        get() = aus.sorted().map { Schritt(it, an = false) } + ein.sorted().map { Schritt(it, an = true) }

    val istLeer: Boolean get() = aus.isEmpty() && ein.isEmpty()

    /** Nur Abschwächungen: die Prüfstelle erlaubt immer, der Pfad verlangt den Nachweis. */
    val istLockerung: Boolean get() = ein.isEmpty()

    /** Die Änderung für die Prüfstelle, angewendet auf den Ist-Stand. */
    fun aenderung(ist: Set<KatalogId>): Aenderung = Aenderung(vorher = ist, nachher = ist - aus + ein)

    companion object {
        val LEER: Plan = Plan(emptySet(), emptySet())

        /** Diff zweier wirksamer Mengen. */
        fun diff(vorher: Set<KatalogId>, nachher: Set<KatalogId>): Plan =
            Plan(aus = (vorher - nachher).toSortedSet(), ein = (nachher - vorher).toSortedSet())
    }
}
