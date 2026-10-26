package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.FRUEHER
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NETZ
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026 „optional“, Plan E-113):** Update ohne Recht wie
 * bisher, Grundlinie (TOFU) der gespeicherten WLANs ohne Alarm, eine neue offene Konfiguration gleichen Namens wie ein
 * gesichertes Netz ⇒ GEFAHR ohne Klartextnamen (einmal, auch nach Neustart nicht doppelt), feste MAC als Hinweis,
 * Entzug und Standortfunktion aus als entprellte Zustandszeile, Nachbewertung beim späteren Namen, Übergänge zwischen
 * „mit Namen“ und „ohne Namen“ ohne Doppelmeldung, Ausschalten vergisst die Prüfwerte.
 */
class WlanStandortTest {
    private val welt = WaechterWelt()
    private val bild = Funkbild(welt)
    private var w = neuerWaechter()

    private fun neuerWaechter() = WlanWaechter({ bild.lage() }, welt.umgebung) { emptySet() }

    private fun weiter(s: Long) = welt.uhr.weiter(s * 1_000L)

    private fun laufen(): Laufbericht = w.laufen()

    private fun meldungen(): List<Ereignis> = welt.ereignisse.toList()

    private fun zeilen(): List<String> = welt.zustaende()

    private fun linie(): Grundlinie = checkNotNull(welt.linien.g.von(Waechter.WLAN_SICHERHEIT))

    private fun aktiv(vararg k: Wlankonfiguration) {
        bild.ort = Wlanort(gewuenscht = true, recht = true, standortAn = true, konfigurationen = k.toList())
    }

    private fun konfig(id: Int, name: String, vararg s: Wlansicherheit, fest: Boolean = false) =
        Wlankonfiguration(id, "\"$name\"", s.toSet(), fest)

    /** Grundlinie ohne WLAN (wie bis 1.1.10, ohne Angabe zum Standort). */
    private fun grundlinie() {
        laufen()
        welt.befunde.clear()
    }

    /** Kein Klartextname in Nutzlast, Texten, Zustandszeilen und Grundlinie. */
    private fun ohneNamen(vararg namen: String) {
        val texte = meldungen().flatMap { e ->
            val t = Meldetexte.fuer(e)
            e.nutzlast.values + listOfNotNull(t.text, t.titel, t.detail)
        } + zeilen() + linie().namen.keys + linie().namen.values
        namen.forEach { n -> assertTrue(texte.none { n in it }) { "Name „$n“ im Klartext: $texte" } }
    }

    @Test
    fun `Update von 1_1_10 ohne Recht - Betriebsart AUS ohne Zeile, kein Fehlalarm, Konfigurationen nie gelesen`() {
        bild.gesperrt = true
        bild.verbinden(Wlansicherheit.OFFEN)
        laufen()
        welt.befunde.clear()
        // 1.1.11: die Lage trägt jetzt den Standort-Stand – Funktion aus.
        bild.ort = Wlanort(gewuenscht = false, recht = false, standortAn = true)
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        assertTrue(zeilen().isEmpty(), zeilen().toString())
        assertEquals(Wlanortbetrieb.AUS, Wlanortstand.aus(linie())?.betrieb)
        // Ein mitgeliefertes Konfigurationen-Feld ohne aktive Funktion wird nie ausgewertet.
        bild.ort = Wlanort(false, true, true, listOf(konfig(1, "Heim", Wlansicherheit.PSK)))
        laufen()
        assertNull(WlanWaechter.konfigUebersicht(linie()).gesetztWandMs)
        assertTrue(meldungen().isEmpty() && zeilen().isEmpty())
    }

    @Test
    fun `TOFU - vorhandene gespeicherte WLANs sind Grundlinie, auch ein schon gespeicherter Zwilling`() {
        grundlinie()
        aktiv(
            konfig(0, "Heim", Wlansicherheit.PSK, Wlansicherheit.SAE),
            konfig(1, "Heim", Wlansicherheit.OFFEN, Wlansicherheit.OWE),
            konfig(2, "Cafe", Wlansicherheit.OFFEN),
            konfig(3, "Alt", Wlansicherheit.WEP, fest = true),
        )
        assertEquals(0, laufen().ereignisse)
        assertEquals(listOf("Gespeicherte WLANs als Grundlinie übernommen: 4"), zeilen())
        val u = WlanWaechter.konfigUebersicht(linie())
        assertEquals(4, u.anzahl)
        assertEquals(3, u.ohnePasswort)
        assertEquals(1, u.festeMac)
        assertEquals(1, u.zwillingeInGrundlinie)
        assertEquals(0, u.gemeldet)
        assertEquals(welt.uhr.wandMs(), u.gesetztWandMs)
        weiter(60)
        welt.befunde.clear()
        assertEquals(0, laufen().ereignisse)
        assertTrue(zeilen().isEmpty())
        ohneNamen("Heim", "Cafe", "Alt")
    }

    @Test
    fun `neue offene Konfiguration gleicher SSID wie ein gesichertes Netz - GEFAHR einmal, ohne Klartextnamen`() {
        grundlinie()
        val wpa2 = konfig(5, "VigilTest", Wlansicherheit.PSK, Wlansicherheit.SAE)
        aktiv(konfig(0, "AndroidWifi", Wlansicherheit.OFFEN), wpa2)
        laufen()
        welt.befunde.clear()
        // cmd wifi add-network VigilTest open (Auto-Upgrade ergänzt OWE).
        val offen = konfig(6, "VigilTest", Wlansicherheit.OFFEN, Wlansicherheit.OWE)
        aktiv(konfig(0, "AndroidWifi", Wlansicherheit.OFFEN), wpa2, offen)
        weiter(5)
        assertEquals(1, laufen().ereignisse)
        val e = meldungen().single()
        assertEquals(Ereignisart.WLAN_ZWILLING, e.art)
        assertEquals(Meldestufe.GEFAHR, e.stufe)
        assertEquals(
            mapOf(
                SICHERHEIT to "offen", BEFUND to Wlanbefund.KONFIGURATION.text, FRUEHER to "WPA/WPA2-Personal",
                NETZ to Wlaneinordnung.schluessel("VigilTest"),
            ),
            e.nutzlast,
        )
        val t = Meldetexte.fuer(e)
        assertEquals("Möglicher WLAN-Zwilling", t.titel)
        assertEquals(
            "Ein neu gespeichertes WLAN ohne Passwort trägt den Namen eines gesicherten Netzes (gesichert: " +
                "WPA/WPA2-Personal, neu: offen). Muster eines „bösen Zwillings“: Android verbindet sich mit diesem " +
                "Eintrag von selbst, sobald ein Zugangspunkt den Namen ohne Passwort aussendet – auch bei gesperrtem " +
                "Gerät.",
            t.text,
        )
        assertTrue(t.wasTun.startsWith("In den WLAN-Einstellungen unter „Gespeicherte Netzwerke“"), t.wasTun)
        assertEquals(1, WlanWaechter.konfigUebersicht(linie()).gemeldet)
        ohneNamen("VigilTest", "AndroidWifi")
        // Weitere Läufe, ein Prozess-Neustart und ein Lauf im Hintergrund (Liste nicht lesbar) melden nicht erneut.
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        w = neuerWaechter()
        assertEquals(0, laufen().ereignisse)
        aktiv()
        assertEquals(0, laufen().ereignisse)
        aktiv(konfig(0, "AndroidWifi", Wlansicherheit.OFFEN), wpa2, konfig(7, "VigilTest", Wlansicherheit.OFFEN))
        assertEquals(0, laufen().ereignisse)
        assertEquals(1, meldungen().size)
        // Vergessen und wieder gespeichert ⇒ wieder neu.
        aktiv(konfig(0, "AndroidWifi", Wlansicherheit.OFFEN), wpa2)
        laufen()
        aktiv(konfig(0, "AndroidWifi", Wlansicherheit.OFFEN), wpa2, konfig(8, "VigilTest", Wlansicherheit.OFFEN))
        assertEquals(1, laufen().ereignisse)
    }

    @Test
    fun `neue offene Konfiguration - gesichert bekannt auch aus Verlauf und Grundlinie, sonst kein Alarm`() {
        grundlinie()
        aktiv(konfig(0, "Buero", Wlansicherheit.EAP))
        laufen()
        // Verlauf: das Heimnetz war mit WPA3 verbunden (Vigil im Vordergrund, Name lesbar), ist aber nicht gespeichert.
        val n = bild.verbinden(Wlansicherheit.SAE, ssid = "\"Heimnetz\"")
        weiter(2)
        laufen()
        bild.trennen(n)
        weiter(30)
        laufen()
        aktiv(
            konfig(0, "Buero", Wlansicherheit.EAP),
            konfig(1, "Heimnetz", Wlansicherheit.OFFEN),
            konfig(2, "Neu", Wlansicherheit.OFFEN),
        )
        assertEquals(1, laufen().ereignisse)
        val e = meldungen().single()
        assertEquals(Wlansicherheit.SAE.text, e.nutzlast[FRUEHER])
        assertEquals(Wlaneinordnung.schluessel("Heimnetz"), e.nutzlast[NETZ])
        // Gesichert bekannt aus der Liste bzw. Grundlinie: ein OWE-Eintrag „Buero“ neben dem gespeicherten EAP-Büro.
        aktiv(
            konfig(0, "Buero", Wlansicherheit.EAP),
            konfig(1, "Heimnetz", Wlansicherheit.OFFEN),
            konfig(2, "Neu", Wlansicherheit.OFFEN),
            konfig(3, "Buero", Wlansicherheit.OWE),
        )
        assertEquals(1, laufen().ereignisse)
        assertEquals(Wlansicherheit.EAP.text, meldungen().last().nutzlast[FRUEHER])
        ohneNamen("Heimnetz", "Buero", "Neu")
    }

    @Test
    fun `feste Geraete-MAC - Hinweiszeile nur fuer neue, nicht wenn jede gespeicherte eine nutzt`() {
        grundlinie()
        aktiv(konfig(0, "A", Wlansicherheit.PSK))
        laufen()
        welt.befunde.clear()
        aktiv(konfig(0, "A", Wlansicherheit.PSK), konfig(1, "Fest", Wlansicherheit.PSK, fest = true))
        assertEquals(0, laufen().ereignisse)
        val fest = Wlaneinordnung.schluessel("Fest")
        assertEquals(listOf("Neues gespeichertes WLAN mit fester Geräte-MAC: Netz ‹$fest›"), zeilen())
        welt.befunde.clear()
        // Ein Gerät ohne MAC-Zufall meldet für jedes Netz „fest“ – dann kein Hinweis.
        val ohneZufall = Funkbild(WaechterWelt())
        val welt2 = WaechterWelt()
        val w2 = WlanWaechter({ ohneZufall.lage() }, welt2.umgebung) { emptySet() }
        w2.laufen()
        ohneZufall.ort = Wlanort(true, true, true, listOf(konfig(0, "A", Wlansicherheit.PSK, fest = true)))
        w2.laufen()
        welt2.befunde.clear()
        ohneZufall.ort = Wlanort(
            true, true, true,
            listOf(konfig(0, "A", Wlansicherheit.PSK, fest = true), konfig(1, "B", Wlansicherheit.PSK, fest = true)),
        )
        w2.laufen()
        assertTrue(welt2.zustaende().isEmpty(), welt2.zustaende().toString())
    }

    @Test
    fun `Entzug und Standortfunktion aus - eine Zeile je Wechsel, entprellt 24 h, wieder aktiv nur nach Zeile`() {
        grundlinie()
        aktiv()
        laufen()
        assertTrue(zeilen().isEmpty(), "erster Stand ab 1.1.11 ohne Zeile: ${zeilen()}")
        // Recht außerhalb von Vigil entzogen (Android beendet den Prozess; der Dienststart läuft).
        bild.ort = Wlanort(true, false, true)
        w = neuerWaechter()
        laufen()
        assertEquals(listOf("Netznamen prüfen: Standortrecht fehlt – Vigil prüft ohne Netznamen weiter"), zeilen())
        weiter(600)
        laufen()
        assertEquals(1, zeilen().size)
        aktiv()
        laufen()
        assertEquals("Netznamen prüfen: wieder aktiv", zeilen().last())
        // Binnen 24 h erneut entzogen: keine zweite Zeile, und danach auch kein „wieder aktiv“.
        bild.ort = Wlanort(true, false, true)
        laufen()
        aktiv()
        laufen()
        assertEquals(2, zeilen().size)
        // Standortfunktion aus – eigene Zeile; Stand und Zustand der Seite.
        bild.ort = Wlanort(true, true, false)
        laufen()
        assertEquals("Netznamen prüfen: Standortfunktion aus – Vigil prüft ohne Netznamen weiter", zeilen().last())
        assertEquals(Wlanortbetrieb.STANDORT_AUS, Wlanortstand.aus(linie())?.betrieb)
        // Nach 24 h meldet ein neuer Entzug wieder.
        aktiv()
        laufen()
        weiter(24 * 3_600 + 1)
        bild.ort = Wlanort(true, false, true)
        laufen()
        assertEquals("Netznamen prüfen: Standortrecht fehlt – Vigil prüft ohne Netznamen weiter", zeilen().last())
        assertEquals(5, zeilen().size)
        // Ausschalten in Vigil schreibt hier keine Zeile (das notiert die Bedienung mit PIN).
        bild.ort = Wlanort(false, false, true)
        laufen()
        assertEquals(5, zeilen().size)
        assertTrue(meldungen().isEmpty())
    }

    @Test
    fun `keine Doppelmeldung - dieselbe offene Verbindung erst ohne, dann mit Namen, Wiederverbindung mit und ohne`() {
        grundlinie()
        aktiv()
        bild.gesperrt = true
        val n = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        assertEquals(Meldestufe.WARNUNG, meldungen().single().stufe)
        // Vigil kommt in den Vordergrund: Android gibt den Namen derselben Verbindung heraus.
        bild.verbunden[n] = checkNotNull(bild.verbunden[n]).copy(ssid = "\"Bahn\"")
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        assertEquals(Wlaneinordnung.schluessel("Bahn"), WlanWaechter.sitzungen(linie()).first().schluessel)
        // Neu verbunden mit Namen (Vordergrund) und ohne (Hintergrund): binnen 24 h schon gemeldet.
        bild.trennen(n)
        weiter(30)
        laufen()
        val m = bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"Bahn\"")
        weiter(2)
        assertEquals(0, laufen().ereignisse)
        bild.trennen(m)
        weiter(30)
        laufen()
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        assertEquals(0, laufen().ereignisse)
        assertEquals(1, meldungen().size)
        ohneNamen("Bahn")
    }

    @Test
    fun `Nachbewertung - der spaeter lesbare Name einer offenen Verbindung zeigt den Zwilling`() {
        grundlinie()
        aktiv()
        val heim = bild.verbinden(Wlansicherheit.SAE, ssid = "\"Heimnetz\"")
        weiter(2)
        laufen()
        bild.trennen(heim)
        weiter(30)
        laufen()
        // In der Tasche (Hintergrund): offen, ohne Namen ⇒ unsicher (WARNUNG).
        bild.gesperrt = true
        val n = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        assertEquals(listOf(Ereignisart.WLAN_UNSICHER), meldungen().map { it.art })
        // Vigil geöffnet: derselbe Name wie das WPA3-Heimnetz ⇒ Zwilling (GEFAHR), einmal.
        bild.verbunden[n] = checkNotNull(bild.verbunden[n]).copy(ssid = "\"Heimnetz\"")
        weiter(5)
        assertEquals(1, laufen().ereignisse)
        val z = meldungen().last()
        assertEquals(Ereignisart.WLAN_ZWILLING, z.art)
        assertEquals(Meldestufe.GEFAHR, z.stufe)
        assertEquals(Wlanbefund.ZWILLING.text, z.nutzlast[BEFUND])
        assertEquals(Wlansicherheit.SAE.text, z.nutzlast[FRUEHER])
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        w = neuerWaechter()
        assertEquals(0, laufen().ereignisse)
        ohneNamen("Heimnetz")
    }

    @Test
    fun `offene Verbindung im Vordergrund mit Namen eines gespeicherten gesicherten Netzes - Zwilling`() {
        grundlinie()
        aktiv(konfig(3, "Heim", Wlansicherheit.PSK), konfig(4, "Heim", Wlansicherheit.OFFEN))
        laufen()
        bild.gesperrt = true
        bild.verbunden[200] = Wlanverbindung(200, Wlansicherheit.OFFEN, welt.uhr.lauf, ssid = "\"Heim\"", netzId = 4)
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        assertEquals(Wlanbefund.ZWILLING.text, meldungen().single().nutzlast[BEFUND])
        assertEquals("WPA/WPA2-Personal", meldungen().single().nutzlast[FRUEHER])
    }

    @Test
    fun `Geraeteneustart nach dem Einschalten - Sitzung ohne Namen setzt sich mit Namen fort`() {
        grundlinie()
        val n = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        aktiv()
        weiter(600)
        laufen()
        bild.geraeteneustart()
        bild.verbunden.replaceAll { _, v -> v.copy(ssid = "\"Cafe\"") }
        weiter(30)
        assertEquals(0, laufen().ereignisse)
        assertFalse(bild.verbunden.containsKey(n))
        assertEquals(1, WlanWaechter.sitzungen(linie()).count { it.offen })
    }

    @Test
    fun `Ausschalten vergisst die Pruefwerte - erneutes Einschalten setzt eine neue Grundlinie ohne Alarm`() {
        grundlinie()
        aktiv(konfig(0, "Heim", Wlansicherheit.PSK))
        laufen()
        val n = bild.verbinden(Wlansicherheit.SAE, ssid = "\"Heim\"")
        weiter(2)
        laufen()
        assertTrue(linie().namen.keys.any { it.startsWith(WlanWaechter.VERLAUF) })
        assertTrue(w.ortVergessen())
        val g = linie()
        assertTrue(g.namen.keys.none { it.startsWith(WlanWaechter.VERLAUF) || it.startsWith(WlanWaechter.KONFIG) })
        assertNull(g.namen[WlanWaechter.KONFIG_GRUNDLINIE])
        assertNull(Wlanstand.aus(g)?.netz)
        bild.trennen(n)
        welt.befunde.clear()
        // Wieder eingeschaltet, inzwischen ein offener Zwilling gespeichert: Grundlinie, kein Alarm (TOFU).
        aktiv(konfig(0, "Heim", Wlansicherheit.PSK), konfig(1, "Heim", Wlansicherheit.OFFEN))
        weiter(30)
        assertEquals(0, laufen().ereignisse)
        assertEquals(listOf("Gespeicherte WLANs als Grundlinie übernommen: 2"), zeilen())
    }

    @Test
    fun `Merkmale - Text hin und zurueck, Betriebsart, Konfiguration ohne Namen im toString`() {
        val m = Wlankonfigmerkmal(123L, grundlinie = true, festeMac = false, stufe = Meldestufe.GEFAHR)
        assertEquals(m, Wlankonfigmerkmal.lesen(m.text))
        val r = Wlanortbetrieb.OHNE_RECHT
        val o = Wlanortstand(r, r, mapOf(r to 9L))
        assertEquals(o, Wlanortstand.lesen(o.text))
        assertNull(Wlanortstand.lesen("x=1"))
        assertEquals(Wlanortbetrieb.AUS, Wlanort(false, true, true).betrieb)
        assertEquals(Wlanortbetrieb.OHNE_RECHT, Wlanort(true, null, true).betrieb)
        assertEquals(Wlanortbetrieb.STANDORT_AUS, Wlanort(true, true, null).betrieb)
        assertEquals(Wlanortbetrieb.AKTIV, Wlanort(true, true, true).betrieb)
        val k = konfig(4, "Geheim", Wlansicherheit.PSK, Wlansicherheit.SAE)
        assertEquals(Wlansicherheit.PSK, k.schwaechste)
        assertTrue(k.gesichert)
        assertFalse("Geheim" in k.toString())
        assertFalse("Geheim" in Wlanverbindung(1, Wlansicherheit.OFFEN, 0, ssid = "\"Geheim\"", netzId = 3).toString())
        assertNull(Wlanverbindung(1, Wlansicherheit.OFFEN, 0, ssid = "\"Geheim\"", netzId = 3).ohneOrt().ssid)
        assertEquals(Wlanstand(netz = "abc"), Wlanstand.lesen(Wlanstand(netz = "abc").text))
        // Ohne Netz bleibt der Stand-Text wie bis 1.1.10 (keine Änderung der Grundlinie durch das Update).
        assertFalse("z=" in Wlanstand(Wlansicherheit.OFFEN).text)
    }
}
