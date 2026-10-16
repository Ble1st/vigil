package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.modell.Einstellwerte

/**
 * Die **Automatik-Einstellwerte** (E-86: keine Katalog-IDs, Seite `Automatik`, M5 Dl. 4) – was sich zwischen zwei
 * Ständen geändert hat (Protokollzeile ohne Geheimnisse) und welche Termine danach neu geplant werden müssen (die
 * Termin-Selbstheilung allein verschiebt nie).
 */
object Automatikwerte {
    /** Namen der geänderten Automatik-Werte, sortiert (für die Protokollzeile `SICHERHEIT`). */
    fun unterschied(alt: Einstellwerte, neu: Einstellwerte): List<String> = buildList {
        if (alt.inaktivitaetMinuten != neu.inaktivitaetMinuten) add("Inaktivitätsfrist ${neu.inaktivitaetMinuten} min")
        if (alt.neustartMinute != neu.neustartMinute) add("Neustart-Uhrzeit ${neu.neustartMinute / STUNDE} Uhr")
        if (alt.usbHardware != neu.usbHardware) add("USB-Datenleitung kappen ${anAus(neu.usbHardware)}")
        if (alt.fehlversuchSchwelle != neu.fehlversuchSchwelle) add("Fehlversuch-Schwelle ${neu.fehlversuchSchwelle}")
        if (alt.simNotschalter != neu.simNotschalter) add("SIM-Notschalter ${anAus(neu.simNotschalter)}")
        if (alt.offlineSchwellen != neu.offlineSchwellen) add("Offline-Schwellen ${neu.offlineSchwellen.sorted()}")
        if (alt.funkAusWlan != neu.funkAusWlan) add("WLAN-Auto-Aus ${anAus(neu.funkAusWlan)}")
        if (alt.funkAusBt != neu.funkAusBt) add("Bluetooth-Auto-Aus ${anAus(neu.funkAusBt)}")
        if (alt.funkAusMinuten != neu.funkAusMinuten) add("Funk-Auto-Aus-Frist ${neu.funkAusMinuten} min")
        if (alt.hotspotBeiSperre != neu.hotspotBeiSperre) {
            add("Hotspot bei Sperre behalten ${anAus(neu.hotspotBeiSperre)}")
        }
        if (alt.mikrofonBeiSperre != neu.mikrofonBeiSperre) {
            add("Mikrofon bei Sperre stummschalten ${anAus(neu.mikrofonBeiSperre)}")
        }
        if (alt.kameraBeiSperre != neu.kameraBeiSperre) {
            add("Kamera bei Sperre abschalten ${anAus(neu.kameraBeiSperre)}")
        }
    }.sorted()

    /** Alarme, deren Zeitpunkt vom geänderten Wert abhängt – sie werden verworfen und mit dem neuen Wert geplant. */
    fun neuZuPlanen(alt: Einstellwerte, neu: Einstellwerte): Set<Alarmart> = buildSet {
        if (alt.inaktivitaetMinuten != neu.inaktivitaetMinuten) add(Alarmart.INAKTIVITAET)
        if (alt.neustartMinute != neu.neustartMinute) add(Alarmart.TAEGLICHER_NEUSTART)
        if (alt.funkAusMinuten != neu.funkAusMinuten || alt.funkAusWlan != neu.funkAusWlan ||
            alt.funkAusBt != neu.funkAusBt
        ) {
            add(Alarmart.FUNK_AUS)
        }
        if (alt.offlineSchwellen != neu.offlineSchwellen) add(Alarmart.OFFLINE_PRUEFUNG)
    }

    private fun anAus(b: Boolean): String = if (b) "an" else "aus"

    private const val STUNDE = 60
}
