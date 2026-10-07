package de.ble1st.vigil.kern.modell

/**
 * Gespeicherter Soll (Plan §2.7 „Zustand“): die Wahl des Nutzers und die daraus wirksame ID-Menge.
 *
 * @property ids wirksame Soll-Menge (`profil/Profile.wirksam(wahl, …)` zum Zeitpunkt der Speicherung).
 * @property offen IDs, deren Wirkung noch nicht durch Rücklesen bestätigt ist: vorgemerkt vor dem Setzen,
 *   bleibt nach einem Fehler, einer Rücklese-Abweichung oder einem Teilabbruch stehen (nie „halb gespeichert
 *   ohne Vermerk“). Der Soll-Abgleich (M4) arbeitet sie ab.
 * @property einfuehrungOffen der Soll stammt aus der Übernahme von Warden (E-27) und die Einführung (PIN, Codes,
 *   Export) ist noch nicht abgeschlossen: bis dahin keine Verschärfung über diesen Soll (= den übernommenen Ist)
 *   hinaus. Der Änderungspfad löscht die Marke beim ersten Vorgang mit abgeschlossener Einführung.
 */
data class Soll(
    val wahl: Richtlinienwahl,
    val ids: Set<KatalogId>,
    val offen: Set<KatalogId> = emptySet(),
    val einfuehrungOffen: Boolean = false,
) {
    /** Alle Wirkungen rückgelesen bestätigt. */
    val bestaetigt: Boolean get() = offen.isEmpty()

    companion object {
        /** Einrichtungsphase: keine Stufe, nichts aktiv. */
        val LEER: Soll = Soll(Richtlinienwahl(stufe = null), emptySet())
    }
}
