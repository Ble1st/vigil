package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NETZ
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026 „Standortrecht im Hintergrund genehmigt“, Plan E-114):**
 * die zweite Stufe „Auch im Hintergrund prüfen“ – Betriebsarten und Übergänge, Namens-Schranke bei erteiltem Recht und
 * ausgeschalteter Stufe, Entzug von außen als höchstens eine Zustandszeile je 24 h (kein Alarm, kein Fehlalarm), keine
 * Doppelmeldung beim Wechsel Vordergrund/Hintergrund und nach Prozess-/Geräteneustart bzw. Update von 1.1.13, kein Name
 * in Grundlinie, Zeilen und Meldungen.
 */
class WlanHintergrundTest {
    private val welt = WaechterWelt()
    private val bild = Funkbild(welt)
    private var w = neuerWaechter()

    private fun neuerWaechter() = WlanWaechter({ bild.lage() }, welt.umgebung) { emptySet() }

    private fun weiter(s: Long) = welt.uhr.weiter(s * 1_000L)

    private fun laufen(): Laufbericht = w.laufen()

    private fun meldungen(): List<Ereignis> = welt.ereignisse.toList()

    private fun zeilen(): List<String> = welt.zustaende()

    private fun linie(): Grundlinie = checkNotNull(welt.linien.g.von(Waechter.WLAN_SICHERHEIT))

    private fun stand(): Wlanortstand = checkNotNull(Wlanortstand.aus(linie()))

    private fun konfig(id: Int, name: String, vararg s: Wlansicherheit) =
        Wlankonfiguration(id, "\"$name\"", s.toSet(), false)

    /** Netznamen prüfen aktiv; zweite Stufe [gewuenscht] mit Recht [recht]; gespeicherte WLANs [k]. */
    private fun ort(gewuenscht: Boolean, recht: Boolean?, vararg k: Wlankonfiguration) {
        bild.ort = Wlanort(true, true, true, k.toList().ifEmpty { null }, gewuenscht, recht)
    }

    private fun grundlinie() {
        laufen()
        welt.befunde.clear()
    }

    private fun ohneNamen(vararg namen: String) {
        val texte = meldungen().flatMap { e ->
            val t = Meldetexte.fuer(e)
            e.nutzlast.values + listOfNotNull(t.text, t.titel, t.detail)
        } + zeilen() + linie().namen.keys + linie().namen.values
        namen.forEach { n -> assertTrue(texte.none { n in it }) { "Name „$n“ im Klartext: $texte" } }
    }

    @Test
    fun `Namens-Schranke - ohne Immer zulassen entscheidet Android, mit Recht und Stufe aus nur sichtbar`() {
        // Ohne „Immer zulassen“ (oder nicht lesbar): Android schwärzt im Hintergrund selbst – wie bis 1.1.13.
        listOf(false, null).forEach { r ->
            listOf(false, true).forEach { g ->
                listOf(false, true).forEach { s -> assertTrue(Wlanhintergrund.namenNutzbar(r, g, s)) }
            }
        }
        assertTrue(Wlanhintergrund.namenNutzbar(recht = true, gewuenscht = true, sichtbar = false))
        assertTrue(Wlanhintergrund.namenNutzbar(recht = true, gewuenscht = false, sichtbar = true))
        // Nach dem Ausschalten mit PIN ist das Recht womöglich noch erteilt – Vigil nutzt Namen nur im Vordergrund.
        assertFalse(Wlanhintergrund.namenNutzbar(recht = true, gewuenscht = false, sichtbar = false))
    }

    @Test
    fun `Betriebsarten - zweite Stufe nur bei aktiver Funktion, entzogen ohne Recht`() {
        fun h(g: Boolean, r: Boolean?, recht: Boolean = true, standort: Boolean = true, an: Boolean = true) =
            Wlanort(an, recht, standort, null, g, r).hintergrund
        assertEquals(Wlanhintergrund.AUS, h(g = false, r = true))
        assertEquals(Wlanhintergrund.AUS, h(g = false, r = false))
        assertEquals(Wlanhintergrund.AKTIV, h(g = true, r = true))
        assertEquals(Wlanhintergrund.ENTZOGEN, h(g = true, r = false))
        assertEquals(Wlanhintergrund.ENTZOGEN, h(g = true, r = null))
        // Ruht, solange „Netznamen prüfen“ nicht aktiv ist (Recht fehlt, Standortfunktion aus, aus).
        assertEquals(Wlanhintergrund.AUS, h(g = true, r = true, recht = false))
        assertEquals(Wlanhintergrund.AUS, h(g = true, r = true, standort = false))
        assertEquals(Wlanhintergrund.AUS, h(g = true, r = true, an = false))
        // Ohne Angabe (Lagen bis 1.1.13): aus.
        assertEquals(Wlanhintergrund.AUS, Wlanort(true, true, true).hintergrund)
        Wlanhintergrund.entries.forEach { assertEquals(it, Wlanhintergrund.zu(it.kuerzel)) }
        assertEquals(Wlanhintergrund.entries.size, Wlanhintergrund.entries.map { it.kuerzel }.toSet().size)
    }

    @Test
    fun `Stand - Text ohne zweite Stufe wortgleich wie 1_1_13, mit ihr hin und zurueck`() {
        val alt = Wlanortstand(Wlanortbetrieb.AKTIV, Wlanortbetrieb.AKTIV, mapOf(Wlanortbetrieb.OHNE_RECHT to 5L))
        assertEquals("z=o|p=o|tr=5", alt.text)
        assertEquals(alt, Wlanortstand.lesen(alt.text))
        val neu = alt.copy(hintergrund = Wlanhintergrund.ENTZOGEN, hintergrundGemeldet = true, hintergrundZeile = 9L)
        assertEquals("z=o|p=o|tr=5|h=e|hp=1|th=9", neu.text)
        assertEquals(neu, Wlanortstand.lesen(neu.text))
        // Ein Stand von 1.1.13 liest sich ohne zweite Stufe (erster Lauf ab 1.1.14: keine Zeile).
        assertNull(Wlanortstand.lesen("z=o|p=")?.hintergrund)
    }

    @Test
    fun `Entzug von aussen - eine Zeile je 24 h, kein Alarm, wieder aktiv nur nach Zeile`() {
        grundlinie()
        ort(gewuenscht = true, recht = true)
        laufen()
        assertTrue(zeilen().isEmpty(), "erster Stand ab 1.1.14 ohne Zeile: ${zeilen()}")
        assertEquals(Wlanhintergrund.AKTIV, stand().hintergrund)
        // „Immer zulassen“ in den Android-Einstellungen zurückgenommen (Android beendet den Prozess, Dienststart).
        ort(gewuenscht = true, recht = false)
        w = neuerWaechter()
        weiter(30)
        assertEquals(0, laufen().ereignisse)
        val entzogen = "Netznamen im Hintergrund: „Immer zulassen“ fehlt – Vigil prüft Netznamen nur im Vordergrund"
        assertEquals(listOf(entzogen), zeilen())
        weiter(600)
        laufen()
        assertEquals(1, zeilen().size)
        // Wieder erteilt: „wieder aktiv“ (nur nach einer Zeile).
        ort(gewuenscht = true, recht = true)
        laufen()
        assertEquals("Netznamen im Hintergrund: wieder aktiv", zeilen().last())
        // Binnen 24 h erneut entzogen und erteilt: keine weitere Zeile.
        ort(gewuenscht = true, recht = false)
        laufen()
        ort(gewuenscht = true, recht = true)
        laufen()
        assertEquals(2, zeilen().size)
        // Nach 24 h meldet ein neuer Entzug wieder.
        weiter(24 * 3_600 + 1)
        ort(gewuenscht = true, recht = false)
        laufen()
        assertEquals(entzogen, zeilen().last())
        assertEquals(3, zeilen().size)
        // In Vigil ausgeschaltet (mit PIN, notiert die Bedienung) und wieder ein: kein „wieder aktiv“.
        ort(gewuenscht = false, recht = false)
        laufen()
        ort(gewuenscht = true, recht = true)
        laufen()
        assertEquals(3, zeilen().size)
        assertTrue(meldungen().isEmpty(), "Entzug ist kein Alarm: ${meldungen()}")
        assertTrue(welt.ausfaelle().isEmpty())
    }

    @Test
    fun `Standortrecht oder Standortfunktion weg - nur die Zeile der ersten Stufe, keine doppelte`() {
        grundlinie()
        ort(gewuenscht = true, recht = true)
        laufen()
        // Genaues Recht weg (Android nimmt dann auch „Immer zulassen“ zurück).
        bild.ort = Wlanort(true, false, true, null, true, false)
        laufen()
        assertEquals(listOf("Netznamen prüfen: Standortrecht fehlt – Vigil prüft ohne Netznamen weiter"), zeilen())
        assertEquals(Wlanhintergrund.AUS, stand().hintergrund)
        // Genau wieder erteilt („Bei Nutzung der App“), „Immer zulassen“ fehlt: dann auch die Zeile der zweiten Stufe.
        ort(gewuenscht = true, recht = false)
        laufen()
        assertEquals(
            listOf(
                "Netznamen prüfen: Standortrecht fehlt – Vigil prüft ohne Netznamen weiter",
                "Netznamen prüfen: wieder aktiv",
                "Netznamen im Hintergrund: „Immer zulassen“ fehlt – Vigil prüft Netznamen nur im Vordergrund",
            ),
            zeilen(),
        )
        // Standortfunktion aus bei laufender zweiter Stufe: nur die Zeile der ersten Stufe.
        ort(gewuenscht = true, recht = true)
        laufen()
        welt.befunde.clear()
        bild.ort = Wlanort(true, true, false, null, true, true)
        laufen()
        bild.ort = Wlanort(true, true, true, null, true, true)
        laufen()
        assertEquals(
            listOf(
                "Netznamen prüfen: Standortfunktion aus – Vigil prüft ohne Netznamen weiter",
                "Netznamen prüfen: wieder aktiv",
            ),
            zeilen(),
        )
    }

    @Test
    fun `Hintergrund - untergeschobenes WLAN sofort, einmal, auch ueber Vordergrund und Neustart`() {
        grundlinie()
        val heim = konfig(0, "Heimnetz", Wlansicherheit.PSK, Wlansicherheit.SAE)
        ort(true, true, heim)
        laufen()
        welt.befunde.clear()
        // Vigil nicht sichtbar, „Immer zulassen“: Android gibt die Liste heraus – das untergeschobene offene Netz.
        val zwilling = konfig(1, "Heimnetz", Wlansicherheit.OFFEN, Wlansicherheit.OWE)
        ort(true, true, heim, zwilling)
        weiter(5)
        assertEquals(1, laufen().ereignisse)
        val e = meldungen().single()
        assertEquals(Ereignisart.WLAN_ZWILLING, e.art)
        assertEquals(Meldestufe.GEFAHR, e.stufe)
        assertEquals(Wlaneinordnung.schluessel("Heimnetz"), e.nutzlast[NETZ])
        // Vordergrund (gleiche Liste), Hintergrund ohne Liste (Recht entzogen), Prozess- und Geräteneustart.
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        ort(true, false)
        w = neuerWaechter()
        assertEquals(0, laufen().ereignisse)
        ort(true, true, heim, zwilling)
        bild.geraeteneustart()
        w = neuerWaechter()
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        assertEquals(1, meldungen().size)
        ohneNamen("Heimnetz")
    }

    @Test
    fun `Hintergrund - offene Verbindung mit dem Namen eines gesicherten Netzes schon beim Verbinden, nie doppelt`() {
        grundlinie()
        val heim = konfig(0, "Heimnetz", Wlansicherheit.SAE)
        ort(true, true, heim)
        laufen()
        welt.befunde.clear()
        // In der Tasche, gesperrt: Verbinden mit dem offenen Zwilling – der Name kommt im Hintergrund mit.
        bild.gesperrt = true
        val n = bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"Heimnetz\"")
        ort(true, true, heim, konfig(7, "Heimnetz", Wlansicherheit.OFFEN))
        weiter(2)
        val gemeldet = laufen().ereignisse
        assertTrue(gemeldet >= 1, "beim Verbinden gemeldet: ${meldungen()}")
        assertTrue(meldungen().all { it.art == Ereignisart.WLAN_ZWILLING && it.stufe == Meldestufe.GEFAHR })
        // Vigil kommt in den Vordergrund; danach fällt der Name im Hintergrund weg (Stufe in Vigil aus) – still.
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        bild.verbunden[n] = checkNotNull(bild.verbunden[n]).copy(ssid = null)
        ort(false, true)
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        bild.prozessNeustart()
        w = neuerWaechter()
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        assertEquals(gemeldet, meldungen().size)
        ohneNamen("Heimnetz")
    }

    @Test
    fun `Update von 1_1_13 - alter Stand ohne zweite Stufe, keine Zeile, keine Meldung`() {
        grundlinie()
        bild.ort = Wlanort(true, true, true)
        laufen()
        // Stand wie von 1.1.13 geschrieben (ohne h/hp/th).
        val g = linie()
        val alt = g.namen + (WlanWaechter.ORT to "z=o|p=")
        welt.linien.g = welt.linien.g.mit(Waechter.WLAN_SICHERHEIT, g.copy(namen = alt))
        welt.befunde.clear()
        w = neuerWaechter()
        ort(gewuenscht = false, recht = false)
        laufen()
        ort(gewuenscht = false, recht = true)
        laufen()
        assertTrue(zeilen().isEmpty(), zeilen().toString())
        assertEquals(Wlanhintergrund.AUS, stand().hintergrund)
        assertTrue(meldungen().isEmpty())
    }

    @Test
    fun `Eigenschaft - zufaellige Wechsel von Stufe, Recht und Sichtbarkeit - hoechstens eine Entzugszeile je 24 h`() {
        val zufall = java.util.Random(1_114L)
        repeat(50) {
            val welt = WaechterWelt()
            val bild = Funkbild(welt)
            val w = WlanWaechter({ bild.lage() }, welt.umgebung) { emptySet() }
            w.laufen()
            val zeiten = mutableListOf<Long>()
            repeat(40) {
                bild.ort = Wlanort(true, true, true, null, zufall.nextBoolean(), zufall.nextInt(3) != 0)
                welt.uhr.weiter((zufall.nextInt(8) + 1) * 3_600_000L)
                val vorher = welt.zustaende().size
                w.laufen()
                if (welt.zustaende().drop(vorher).any { "„Immer zulassen“ fehlt" in it }) zeiten += welt.uhr.wandMs()
            }
            zeiten.zipWithNext().forEach { (a, b) ->
                assertTrue(b - a >= WlanBewerter.ORT_MS) { "zwei Entzugszeilen binnen 24 h: $zeiten" }
            }
            assertTrue(welt.ereignisse.isEmpty())
            val zeilen = welt.zustaende()
            zeilen.zipWithNext().forEach { (a, b) ->
                assertFalse(a == b && "wieder aktiv" in a) { "doppeltes „wieder aktiv“: $zeilen" }
            }
        }
    }
}
