package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.GESPERRT
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **F-WLAN-Wächter, Feature-Test 2 (1.1.2): Geräteneustart mit bestehender Verbindung** – die beim Herunterfahren
 * offene Sitzung setzt sich fort, wenn dieselbe Verbindung (gleiche Sicherheitsart, gleicher Netzschlüssel) nach dem
 * Start schon vor Vigil besteht und ihr letzter Stand höchstens 24 h zurückliegt; eine andere Sicherheitsart, eine
 * Verbindung nach Vigils Start oder eine lange Pause bleiben neu (Nachbildung [Funkbild] aus `WlanWaechterTest`).
 */
class WlanNeustartTest {
    private val welt = WaechterWelt()
    private val bild = Funkbild(welt)
    private var w = neuerWaechter()

    private fun neuerWaechter() = WlanWaechter({ bild.lage() }, welt.umgebung) { emptySet() }

    private fun weiter(s: Long) = welt.uhr.weiter(s * 1_000L)

    private fun laufen(): Laufbericht = w.laufen()

    private fun meldungen(): List<Ereignis> = welt.ereignisse.toList()

    private fun linie(): Grundlinie = checkNotNull(welt.linien.g.von(Waechter.WLAN_SICHERHEIT))

    /** Grundlinie ohne WLAN setzen; danach ist alles „entsperrt, nicht verbunden“. */
    private fun grundlinie() {
        laufen()
        assertEquals(listOf("Grundlinie gesetzt: keine WLAN-Verbindung"), welt.zustaende())
        welt.befunde.clear()
    }

    /**
     * **Feature-Test 2 (1.1.2), §17 letzter Punkt:** „Lage unbekannt“ nach einem Geräteneustart – ohne Debug-Befehl
     * erreichbar: eine Grundlinie mit offenem WLAN (frische Installation, Update ohne WLAN-Grundlinie, Grundlinie
     * fehlt/unlesbar) legt keine Drossel an, eine entsperrt aufgebaute Verbindung meldet nur HINWEIS – der erste
     * Neustart meldete die schon bestehende Verbindung als neue WARNUNG (im Test nach zwei Rücksetzungen der
     * Grundlinie). Jetzt setzt sie die beim Herunterfahren offene Sitzung fort; Neues bleibt neu.
     */
    @Test
    fun `Geraeteneustart - die offene Sitzung setzt sich fort, nach Grundlinie und Hinweis keine Warnung`() {
        // Grundlinie mit offenem WLAN (TOFU, keine Drossel), Gerät eine Stunde später neu gestartet.
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(5)
        laufen()
        weiter(3_600)
        laufen()
        bild.geraeteneustart()
        w = neuerWaechter()
        weiter(5)
        assertEquals(0, laufen().ereignisse)
        val g = WlanWaechter.sitzungen(linie()).single()
        assertTrue(g.offen)
        assertEquals(Wlanohnemeldung.GRUNDLINIE, g.grund)
        // Entsperrt neu verbunden (HINWEIS), danach Neustart: keine WARNUNG „Lage unbekannt“.
        bild.alleTrennen()
        weiter(15)
        laufen()
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        assertEquals(Meldestufe.HINWEIS, meldungen().single().stufe)
        weiter(600)
        bild.geraeteneustart()
        w = neuerWaechter()
        weiter(5)
        assertEquals(0, laufen().ereignisse)
        assertEquals(Meldestufe.HINWEIS, WlanWaechter.sitzungen(linie()).single { it.offen }.stufe)
        // Zweiter und dritter Neustart binnen Stunden: weiter still.
        repeat(2) {
            weiter(4 * 3_600)
            laufen()
            bild.geraeteneustart()
            w = neuerWaechter()
            weiter(5)
            assertEquals(0, laufen().ereignisse)
        }
        assertEquals(1, meldungen().size)
    }

    @Test
    fun `Geraeteneustart - andere Sicherheitsart, Verbindung nach Vigil oder lange aus ist neu`() {
        grundlinie()
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        // Nach dem Neustart WEP statt offen (anderes Netz): neu, WARNUNG; die offene Sitzung endet in der Liste.
        weiter(60)
        bild.geraeteneustart()
        bild.alleTrennen()
        val wep = bild.verbinden(Wlansicherheit.WEP)
        bild.verbunden[wep] = bild.verbunden.getValue(wep).copy(bekannt = false)
        w = neuerWaechter()
        weiter(5)
        assertEquals(1, laufen().ereignisse)
        assertEquals(listOf("offen", "WEP"), meldungen().map { it.nutzlast[SICHERHEIT] })
        assertEquals(1, WlanWaechter.sitzungen(linie()).count { !it.offen && it.sicherheit == Wlansicherheit.OFFEN })
        // Die Verbindung kommt erst nach Vigil (Rückruf, gesperrt): wie jede neue Verbindung bewertet – hier WEP schon
        // gemeldet (Drossel), offen gesperrt ⇒ WARNUNG, aber offen meldete binnen 24 h schon HINWEIS ⇒ meldet nach.
        weiter(60)
        bild.geraeteneustart()
        bild.alleTrennen()
        bild.gesperrt = true
        bild.verbinden(Wlansicherheit.OFFEN)
        w = neuerWaechter()
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        assertEquals(Meldestufe.WARNUNG, meldungen().last().stufe)
        assertEquals("ja", meldungen().last().nutzlast[GESPERRT])
        // Mehr als 24 h ohne Lauf (Gerät lange aus): neu, „schon da“ ⇒ Lage unbekannt (die Drossel ist abgelaufen).
        welt.uhr.wand += 25 * 3_600_000L
        bild.geraeteneustart()
        w = neuerWaechter()
        weiter(5)
        assertEquals(1, laufen().ereignisse)
        assertEquals("unbekannt", meldungen().last().nutzlast[GESPERRT])
    }

    /**
     * Android trennt das WLAN beim Herunterfahren mitunter noch vor dem Ende des Prozesses (`onLost` ⇒ ein Lauf setzt
     * ein Ende): die Sitzung setzt sich trotzdem fort, wenn das Ende höchstens 10 min vor dem Start liegt; eine länger
     * zurückliegende Trennung ist ein Ende – die Verbindung danach ist neu.
     */
    @Test
    fun `Geraeteneustart - beim Herunterfahren getrennt setzt fort, laenger getrennt ist neu`() {
        grundlinie()
        val n = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        weiter(3_600)
        laufen()
        // Trennung beim Herunterfahren, Lauf noch im alten Prozess, 30 s später Start mit Verbindung „schon da“.
        bild.trennen(n)
        weiter(2)
        laufen()
        weiter(30)
        bild.geraeteneustart()
        schonDa(Wlansicherheit.OFFEN)
        w = neuerWaechter()
        weiter(5)
        assertEquals(0, laufen().ereignisse)
        assertEquals(Meldestufe.HINWEIS, WlanWaechter.sitzungen(linie()).single { it.offen }.stufe)
        // Getrennt, 20 min später Neustart: neu (hier binnen 24 h als Hinweis schon gemeldet – „schon da“ ist aber
        // Lage unbekannt ⇒ WARNUNG über dem Hinweis).
        bild.alleTrennen()
        weiter(2)
        laufen()
        weiter(20 * 60)
        bild.geraeteneustart()
        schonDa(Wlansicherheit.OFFEN)
        w = neuerWaechter()
        weiter(5)
        assertEquals(1, laufen().ereignisse)
        assertEquals(Meldestufe.WARNUNG, meldungen().last().stufe)
    }

    /** Nach einem Geräteneustart ohne Verbindung: eine Verbindung, die vor Vigil entstand („schon da“). */
    private fun schonDa(art: Wlansicherheit) {
        val n = bild.verbinden(art)
        bild.verbunden[n] = bild.verbunden.getValue(n).copy(bekannt = false, gesperrt = false)
    }

    private enum class Neustartschritt { GERAET, PROZESS, STUNDE, MINUTE, SPERREN }

    /**
     * **Feature-Test 2 (1.1.2), Eigenschaft:** eine bestehende offene Verbindung – aus der Grundlinie oder entsperrt
     * gemeldet (HINWEIS) – meldet über beliebig viele Geräte- und Prozess-Neustarts, Sperren und Wartezeiten mit Läufen
     * (höchstens Stunden auseinander) nie ein zweites Mal.
     */
    @Test
    fun `Eigenschaft - eine bestehende Verbindung meldet ueber Neustarts mit Laeufen nie neu`() {
        fuerAlle(
            Arb.enum<Wlansicherheit>(),
            Arb.boolean(),
            Arb.list(Arb.enum<Neustartschritt>(), 1..30),
            durchlaeufe = 400,
        ) { art, grundlinie, schritte ->
            val welt = WaechterWelt()
            val f = Funkbild(welt)
            var w = WlanWaechter({ f.lage() }, welt.umgebung)
            // Aus der Grundlinie (erster Lauf mit der Verbindung) oder entsperrt neu verbunden und gemeldet.
            if (!grundlinie) w.laufen()
            f.verbinden(art)
            welt.uhr.weiter(2_000L)
            w.laufen()
            val vorher = welt.ereignisse.size
            schritte.forEach { s ->
                when (s) {
                    Neustartschritt.GERAET -> {
                        f.geraeteneustart()
                        w = WlanWaechter({ f.lage() }, welt.umgebung)
                    }
                    Neustartschritt.PROZESS -> {
                        f.prozessNeustart()
                        w = WlanWaechter({ f.lage() }, welt.umgebung)
                    }
                    Neustartschritt.STUNDE -> welt.uhr.weiter(3_600_000L)
                    Neustartschritt.MINUTE -> welt.uhr.weiter(60_000L)
                    Neustartschritt.SPERREN -> f.gesperrt = !f.gesperrt
                }
                welt.uhr.weiter(2_000L)
                w.laufen()
            }
            assertEquals(vorher, welt.ereignisse.size) {
                "neu gemeldet: ${welt.ereignisse.drop(vorher)} ($art $grundlinie $schritte)"
            }
            val g = checkNotNull(welt.linien.g.von(Waechter.WLAN_SICHERHEIT))
            assertTrue(WlanWaechter.sitzungen(g).count { it.offen } <= 1) { "$art $grundlinie $schritte" }
        }
    }
}
