package de.ble1st.vigil.kern.modell

/**
 * Woher ein Änderungsauftrag kommt (Plan §2.6). Nur [OBERFLAECHE] und [KACHEL] dürfen abschwächen – beide
 * nur mit frischem Nachweis; die Kachel nur mit dem Nachweis aus der Kachel-Entschärfen-Activity.
 *
 * @property darfAbschwaechen Aus-Schritte sind überhaupt zulässig (sonst verweigert der Pfad sie vorab).
 * @property dialog eine Bestätigung (Wort, Rückfrage) kann gezeigt werden.
 */
enum class Herkunft(val darfAbschwaechen: Boolean, val dialog: Boolean) {
    OBERFLAECHE(darfAbschwaechen = true, dialog = true),
    KACHEL(darfAbschwaechen = true, dialog = false),

    /** Soll-Abgleich (6-h-Takt, Boot): stellt nur den Soll wieder her, schaltet nie ab. */
    ABGLEICH(darfAbschwaechen = false, dialog = false),

    /** Reaktionstabelle: nur verschärfen (`RICHTLINIE_EIN`, `STUFE_ANHEBEN`, …). */
    REAKTION(darfAbschwaechen = false, dialog = false),

    /** Einmalig nach `transferOwnership` von Warden: nur einschalten. */
    UEBERNAHME(darfAbschwaechen = false, dialog = false),
}
