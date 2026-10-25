package de.ble1st.vigil.kern.ereignis

import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.ReaktionsWelt
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EreignisTest {
    @Test
    fun `genau die 46 Ereignisarten - Plan 5_5, Leihnutzer, Waechter-Erweiterung 16_10_2026 und Feature-Runde 1_1_0`() {
        val plan = """
            BEDIENUNGSHILFE_NEU ZUGRIFF_NEU GERAETEADMIN_NEU AUTOFILL_NEU OVERLAY_NEU APP_AUFFAELLIG ADB_AN
            NUTZER_CA_NEU SICHERHEITSPROTOKOLL STANDARD_APP_GEAENDERT KENNUNG_GEAENDERT KONTO_GEAENDERT
            DATENTRAEGER_EIN DATENTRAEGER_AUS UHR_VERSTELLT SOLL_ABWEICHUNG PROTOKOLL_BRUCH USB_BEI_SPERRE
            FEHLVERSUCH FEHLVERSUCHE_SCHWELLE DISPLAYSPERRE_SCHWAECHER BIOMETRIE_NEU ABGESICHERTER_START
            UNERWARTETER_NEUSTART SIM_ENTNOMMEN_GESPERRT OFFLINE_SEIT NOTFALL_PIN BILDSCHIRM_AUS ENTSPERRT GESTARTET
            LEIHNUTZER INSTALLER_AUFFAELLIG BLUETOOTH_KOPPLUNG TRACKER_NEU RUFUMLEITUNG_AN RUFUMLEITUNG_AUS
            EINGRIFFSWERKZEUG EINGRIFF_INDIZ KAMERA_BEI_SPERRE MIKROFON_BEI_SPERRE BILDSCHIRM_UEBERTRAGUNG
            WLAN_UNSICHER WLAN_ZWILLING NETZ_NEUE_ZIELE NETZ_BEI_SPERRE NETZ_DNS_UMGEHUNG
        """.trim().split(Regex("\\s+")).toSet()
        assertEquals(46, plan.size)
        assertEquals(plan, Ereignisart.entries.map { it.name }.toSet())
        Ereignisart.entries.forEach { assertTrue(it.pflicht.containsAll(it.schluessel)) { "$it" } }
    }

    @Test
    fun `Pflichtfelder werden verlangt, Stufe ist die der Art, serialisierbar`() {
        assertThrows(IllegalArgumentException::class.java) {
            Ereignis(Ereignisart.BEDIENUNGSHILFE_NEU, 1, 1, "Test")
        }
        val e = Ereignis(Ereignisart.BEDIENUNGSHILFE_NEU, 1, 2, "Bedienungshilfen", mapOf(PAKET to "x.y"))
        assertEquals(Meldestufe.GEFAHR, e.stufe)
        assertEquals("BEDIENUNGSHILFE_NEU|x.y", e.schluessel)
        val json = Json.encodeToString(Ereignis.serializer(), e)
        assertEquals(e, Json.decodeFromString(Ereignis.serializer(), json))
        val hinweis = e.copy(art = Ereignisart.ADB_AN, nutzlast = emptyMap(), stufe = Meldestufe.HINWEIS)
        val zurueck = Json.decodeFromString(Ereignis.serializer(), Json.encodeToString(Ereignis.serializer(), hinweis))
        assertEquals(Meldestufe.HINWEIS, zurueck.stufe)
    }

    @Test
    fun `Entprellung - gleicher Schluessel innerhalb 60 s faellt weg, Neustart oeffnet das Fenster`() {
        val e = Ereignis(Ereignisart.ADB_AN, 0, 100_000, "Adb")
        val a = Entprellung.pruefen(Entprellung.Stand(), e)
        assertTrue(a.durch)
        val b = Entprellung.pruefen(a.stand, e.copy(laufMs = 159_999))
        assertFalse(b.durch)
        assertEquals(a.stand, b.stand) // unterdrückt verlängert nichts
        assertTrue(Entprellung.pruefen(b.stand, e.copy(laufMs = 160_000)).durch)
        assertTrue(Entprellung.pruefen(a.stand, e.copy(laufMs = 5)).durch) // kleinere Laufuhr: Neustart
        val anderes = Ereignis(Ereignisart.OVERLAY_NEU, 0, 100_001, "Overlay", mapOf(PAKET to "p"))
        assertTrue(Entprellung.pruefen(a.stand, anderes).durch)
    }

    @Test
    fun `Flutschutz - 10 einzeln, dann gezaehlt, Zusammenfassung zu Beginn des naechsten Fensters`() {
        var s = Flutschutz.Stand()
        val einzeln = (0 until 25).map { i ->
            val e = Ereignis(Ereignisart.FEHLVERSUCH, i * 1000L, i * 1000L, "x", mapOf(ANZAHL to "$i"))
            val f = Flutschutz.pruefen(s, e)
            s = f.stand
            assertTrue(f.zusammenfassungen.isEmpty())
            f.einzeln
        }
        assertEquals(Flutschutz.KONTINGENT, einzeln.count { it })
        val spaeter = Flutschutz.FENSTER_MS + 1
        val f = Flutschutz.pruefen(s, Ereignis(Ereignisart.FEHLVERSUCH, spaeter, spaeter, "x", mapOf(ANZAHL to "99")))
        assertTrue(f.einzeln)
        assertEquals(15, f.zusammenfassungen.single().anzahl)
        assertTrue(f.zusammenfassungen.single().text.startsWith("Zusammengefasst: FEHLVERSUCH 15-mal"))
        // abschliessen schreibt offene Zusammenfassungen erst nach Fensterende
        assertTrue(Flutschutz.abschliessen(s, 1).first.isEmpty())
        assertEquals(15, Flutschutz.abschliessen(s, spaeter).first.single().anzahl)
        assertEquals(15, Flutschutz.abschliessen(s, 1, erzwingen = true).first.single().anzahl)
    }

    @Test
    fun `Pipeline - entprellt schreibt nichts, Ereignis wird protokolliert und gemeldet`() {
        val w = ReaktionsWelt()
        val e = w.ereignis(Ereignisart.ADB_AN)
        val v = w.ereignisse.verarbeiten(e) as Verarbeitung.Weitergegeben
        assertTrue(v.protokolliert)
        assertEquals(Eintragstyp.EREIGNIS, w.buch.eintraege.first().typ)
        assertEquals(listOf(e to Meldestufe.GEFAHR), w.melder.meldungen)
        assertInstanceOf(Verarbeitung.Entprellt::class.java, w.ereignisse.verarbeiten(e))
        assertEquals(1, w.buch.eintraege.count { it.typ == Eintragstyp.EREIGNIS })
    }

    @Test
    fun `Pipeline - gefaltete Ereignisse ohne Zeile und Meldung, Reaktion laeuft weiter`() {
        val w = ReaktionsWelt()
        repeat(Flutschutz.KONTINGENT + 3) { i ->
            w.pfad.uhr.weiter(61_000)
            w.ereignisse.verarbeiten(w.ereignis(Ereignisart.SIM_ENTNOMMEN_GESPERRT))
        }
        assertEquals(Flutschutz.KONTINGENT, w.buch.eintraege.count { it.typ == Eintragstyp.EREIGNIS })
        assertEquals(Flutschutz.KONTINGENT, w.melder.meldungen.size)
        assertEquals(Flutschutz.KONTINGENT + 3, w.laufzeit.aufrufe.count { it == "sperren" })
        w.pfad.uhr.weiter(Flutschutz.FENSTER_MS)
        val zusammen = w.ereignisse.abschliessen()
        assertEquals(1, zusammen.size)
        assertEquals(Eintragstyp.ZUSAMMENFASSUNG, w.buch.eintraege.last().typ)
    }

    @Test
    fun `Ausfall ist kein Ereignis - eigene Zeile, Meldung als Ausfall, keine Reaktion`() {
        val w = ReaktionsWelt()
        val b = Waechterbefund("Bedienungshilfen", Befundart.AUSFALL, "Lesefehler", 1, 1)
        assertTrue(w.befund(b).isSuccess)
        assertEquals(listOf(b), w.melder.ausfaelle)
        assertTrue(w.melder.meldungen.isEmpty())
        assertTrue(w.laufzeit.aufrufe.isEmpty())
        assertEquals(Eintragstyp.WAECHTER, w.buch.eintraege.single().typ)
        w.befund(b.copy(art = Befundart.ZUSTAND))
        assertEquals(1, w.melder.ausfaelle.size)
    }

    @Test
    fun `einreihen laeuft seriell auf dem Strang`() {
        val w = ReaktionsWelt()
        w.ereignisse.einreihen(w.ereignis(Ereignisart.ADB_AN))
        w.ereignisse.einreihen(w.ereignis(Ereignisart.BIOMETRIE_NEU))
        assertTrue(w.buch.eintraege.isEmpty())
        w.strang.abarbeiten()
        val arten = w.buch.eintraege.filter { it.typ == Eintragstyp.EREIGNIS }
            .map { Json.decodeFromString(Ereignis.serializer(), it.inhalt).art.name }
        assertEquals(listOf("ADB_AN", "BIOMETRIE_NEU"), arten)
        val entsperrt = w.reaktionen.reagieren(w.ereignis(Ereignisart.ENTSPERRT), false)
        assertTrue(entsperrt.none { it.befehl.aktion == Aktion.NEUSTART_BFU })
    }

    @Test
    fun `W-03 Flutschutz - harmlose Ereignisse verbrauchen das GEFAHR-Kontingent nicht`() {
        var s = Flutschutz.Stand()
        repeat(Flutschutz.KONTINGENT + 5) { i ->
            val e = Ereignis(Ereignisart.KONTO_GEAENDERT, i * 1000L, i * 1000L, "x", mapOf(RICHTUNG to "weg$i"))
            s = Flutschutz.pruefen(s, e).stand
        }
        val gefahr = Ereignis(
            Ereignisart.KONTO_GEAENDERT, 20_000, 20_000, "x", mapOf(RICHTUNG to "weg"), stufe = Meldestufe.GEFAHR,
        )
        val f = Flutschutz.pruefen(s, gefahr)
        assertTrue(f.einzeln)
        // die Zusammenfassung merkt sich die höchste gefaltete Stufe
        val harmlos = Ereignis(Ereignisart.KONTO_GEAENDERT, 21_000, 21_000, "x", mapOf(RICHTUNG to "an"))
        var t = f.stand
        repeat(Flutschutz.KONTINGENT) { i -> t = Flutschutz.pruefen(t, gefahr.copy(laufMs = 22_000L + i)).stand }
        assertTrue(Flutschutz.pruefen(t, gefahr).einzeln.not())
        t = Flutschutz.pruefen(t, harmlos).stand
        assertEquals(Meldestufe.GEFAHR, Flutschutz.abschliessen(t, 1, erzwingen = true).first.single().letzteStufe)
    }

    @Test
    fun `W-03 Pipeline - gefaltete GEFAHR wird als Sammelmeldung gemeldet, harmlose Flut versteckt sie nicht`() {
        val w = ReaktionsWelt()
        repeat(Flutschutz.KONTINGENT + 2) { i ->
            w.pfad.uhr.weiter(61_000)
            w.ereignisse.verarbeiten(w.ereignis(Ereignisart.KONTO_GEAENDERT, mapOf(RICHTUNG to "weg$i")))
        }
        w.pfad.uhr.weiter(61_000)
        val gefahr = w.ereignis(Ereignisart.KONTO_GEAENDERT, mapOf(RICHTUNG to "gefahr"))
            .copy(stufe = Meldestufe.GEFAHR)
        w.ereignisse.verarbeiten(gefahr)
        assertTrue(w.melder.meldungen.any { it.first == gefahr && it.second == Meldestufe.GEFAHR })
        // GEFAHR-Flut: das erste gefaltete Ereignis löst eine Sammelmeldung aus
        repeat(Flutschutz.KONTINGENT + 1) { i ->
            w.pfad.uhr.weiter(1_000)
            w.ereignisse.verarbeiten(gefahr.copy(laufMs = w.pfad.uhr.lauf, nutzlast = mapOf(RICHTUNG to "g$i")))
        }
        assertEquals(1, w.melder.mitteilungen.count { it.stufe == Meldestufe.GEFAHR })
    }
}
