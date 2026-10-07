package de.ble1st.vigil.kern.modell

/**
 * Woher ein Änderungsauftrag kommt (Plan §2.6). Nur [OBERFLAECHE] darf abschwächen – mit frischem
 * PIN-Nachweis. Kacheln dürfen nur verschärfen (E-23): jede Lockerung mit Herkunft [KACHEL] wird mit
 * `KACHEL_NUR_IN_APP` verweigert; die Kachel-Entschärfen-Activity erteilt ihren Auftrag als [OBERFLAECHE].
 *
 * @property darfAbschwaechen Aus-Schritte sind überhaupt zulässig (sonst verweigert der Pfad sie vorab).
 * @property dialog eine Bestätigung (Wort, Rückfrage) kann gezeigt werden; sonst gilt BESTÄTIGEN als VERWEIGERN.
 * @property nachweisPflicht jede Lockerung und jede L1-relevante Verschärfung braucht einen frischen
 *   [PinNachweis] (Bedienung durch einen Menschen). Automatische Herkünfte brauchen keinen, dürfen dafür
 *   nur verschärfen.
 */
enum class Herkunft(val darfAbschwaechen: Boolean, val dialog: Boolean, val nachweisPflicht: Boolean) {
    OBERFLAECHE(darfAbschwaechen = true, dialog = true, nachweisPflicht = true),

    /** Schnelleinstellungs-Kachel: nur verschärfen, keine Rückfrage (E-23). */
    KACHEL(darfAbschwaechen = false, dialog = false, nachweisPflicht = true),

    /** Soll-Abgleich (6-h-Takt, Boot): stellt nur den schon beurteilten Soll wieder her (E-24). */
    ABGLEICH(darfAbschwaechen = false, dialog = false, nachweisPflicht = false),

    /** Reaktionstabelle: nur verschärfen (`RICHTLINIE_EIN`, `STUFE_ANHEBEN`, …). */
    REAKTION(darfAbschwaechen = false, dialog = false, nachweisPflicht = false),

    /** Einmalig nach `transferOwnership` von Warden: Ist als Soll, nur einschalten, prüft wie ABGLEICH (E-27). */
    UEBERNAHME(darfAbschwaechen = false, dialog = false, nachweisPflicht = false),
}
