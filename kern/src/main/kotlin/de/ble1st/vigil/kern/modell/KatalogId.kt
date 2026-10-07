package de.ble1st.vigil.kern.modell

/**
 * Stabile Kennung einer Richtlinie (Soll, Protokoll, Export) – nie umbenennen.
 *
 * Fast immer eine Katalog-ID ([de.ble1st.vigil.kern.katalog.Katalog]). Die Prüfstelle kennt daneben
 * zwei Restriktions-IDs ohne Katalogeintrag (`airplane_mode`, `cellular_config`), die in Vigil nur als
 * Laufzeitwirkung der Diebstahl-Sperre oder des Kiosks vorkommen (Plan §4.2, L5 „in Zielmenge“).
 */
@JvmInline
value class KatalogId(val wert: String) : Comparable<KatalogId> {
    init {
        require(MUSTER.matches(wert)) { "ungültige Katalog-ID: „$wert“" }
    }

    override fun compareTo(other: KatalogId): Int = wert.compareTo(other.wert)

    override fun toString(): String = wert

    private companion object {
        val MUSTER = Regex("[a-z][a-z0-9_]*")
    }
}

/** Kurzform für Mengen von IDs (Tests, Konstanten). */
fun ids(vararg werte: String): Set<KatalogId> = werte.mapTo(sortedSetOf()) { KatalogId(it) }
