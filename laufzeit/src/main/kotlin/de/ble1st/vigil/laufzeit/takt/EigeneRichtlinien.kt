package de.ble1st.vigil.laufzeit.takt

import de.ble1st.vigil.kern.ports.Uhr

/**
 * **Vigils eigene Richtlinien-Änderungen der letzten Sekunden** (B-7, Emulatortest Runde 2): Nach jeder Rücknahme der
 * Diebstahl-Sperre schrieb der N14-Rückruf ([Richtlinienrueckruf]) je zurückgenommener Restriktion eine Zustandszeile
 * „Android meldet: Richtlinie … aufgehoben“ – neun Zeilen Rauschen je Sperrzyklus, obwohl Vigil die Änderung selbst
 * ausgelöst hatte.
 *
 * Der Gerätezugriff (`:geraet/AndroidDpmZugriff`, die eine Stelle für Nutzer-Restriktionen, Kamera und
 * Keyguard-Merkmale – Änderungs- und Laufzeitpfad gehen beide hindurch) [vermerkt] den Policy-Identifier **vor** dem
 * DPM-Aufruf; der Rückruf fragt auf dem Strang [eigen]. Nur innerhalb von [fristMs] (Laufuhr) gilt ein Rückruf als
 * Echo der eigenen Änderung – danach (oder ohne Vermerk) bleibt er eine fremde Änderung und wird protokolliert wie
 * bisher. Der Vermerk enthält nur den Identifier (kein Paket, kein Nutzer).
 *
 * Thread-sicher (Setzen läuft auf dem Strang oder einem Wirkungsfaden, die Abfrage auf dem Strang). Höchstens
 * [HOECHST] Vermerke (Älteste fallen heraus) – eine Endlosschleife kann den Speicher nicht füllen.
 */
class EigeneRichtlinien(private val uhr: Uhr, private val fristMs: Long = FRIST_MS) {
    private val vermerkt = LinkedHashMap<String, Long>()

    /** Vigil ändert gleich die Richtlinie [identifier] (Policy-Identifier, `DevicePolicyIdentifiers`). */
    fun vermerken(identifier: String) {
        synchronized(vermerkt) {
            vermerkt.remove(identifier)
            vermerkt[identifier] = uhr.laufMs()
            while (vermerkt.size > HOECHST) vermerkt.remove(vermerkt.keys.first())
        }
    }

    /** Hat Vigil [identifier] in den letzten [fristMs] selbst geändert? */
    fun eigen(identifier: String): Boolean {
        val jetzt = uhr.laufMs()
        val zuletzt = synchronized(vermerkt) { vermerkt[identifier] } ?: return false
        return jetzt - zuletzt in 0..fristMs
    }

    companion object {
        /** 30 s: die Rückrufe der Policy-Engine kommen binnen Millisekunden bis weniger Sekunden. */
        const val FRIST_MS: Long = 30_000L
        private const val HOECHST = 200
    }
}
