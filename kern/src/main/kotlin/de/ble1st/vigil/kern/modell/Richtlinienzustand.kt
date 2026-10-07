package de.ble1st.vigil.kern.modell

/**
 * Rückgelesener Ist-Stand je ID; `null` = nicht lesbar (z. B. DHCP-Hostname vor dem asynchronen Rücklesen).
 */
data class Ist(val werte: Map<KatalogId, Boolean?>) {
    val aktiv: Set<KatalogId> get() = werte.filterValues { it == true }.keys.toSortedSet()
    val unlesbar: Set<KatalogId> get() = werte.filterValues { it == null }.keys.toSortedSet()
}

/**
 * Soll (wirksame Menge aus der [Richtlinienwahl]) gegen Ist (Rücklesen) für die in [geprueft] genannten IDs
 * (alle unterstützten Katalog-IDs). Grundlage des Soll-Abgleichs (M4): [fehlt] repariert er über den Pfad
 * (Herkunft ABGLEICH), [zuviel] meldet er nur (Abschalten wäre eine Abschwächung).
 */
data class Richtlinienzustand(val soll: Set<KatalogId>, val ist: Ist, val geprueft: Set<KatalogId>) {
    /** Soll an, Gerät aus. */
    val fehlt: Set<KatalogId> get() = geprueft.filter { it in soll && ist.werte[it] == false }.toSortedSet()

    /** Gerät an, Soll aus. */
    val zuviel: Set<KatalogId> get() = geprueft.filter { it !in soll && ist.werte[it] == true }.toSortedSet()

    /** Nicht lesbar oder nicht zurückgemeldet – Ausfall, nie Abweichung. */
    val unbekannt: Set<KatalogId> get() = geprueft.filter { ist.werte[it] == null }.toSortedSet()

    val stimmt: Boolean get() = fehlt.isEmpty() && zuviel.isEmpty() && unbekannt.isEmpty()
}
