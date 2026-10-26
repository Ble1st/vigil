package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.export.Exporteur
import de.ble1st.vigil.daten.export.Exportleser
import de.ble1st.vigil.daten.protokoll.DatenProtokoll
import de.ble1st.vigil.daten.speicher.EntsperrSpeicher
import de.ble1st.vigil.daten.speicher.NetzverkehrSpeicher
import de.ble1st.vigil.daten.speicher.SperrverlaufSpeicher
import de.ble1st.vigil.kern.auswertung.Appverkehr
import de.ble1st.vigil.kern.auswertung.Domainspur
import de.ble1st.vigil.kern.auswertung.Entsperrart
import de.ble1st.vigil.kern.auswertung.Entsperrmethode
import de.ble1st.vigil.kern.auswertung.Entsperrung
import de.ble1st.vigil.kern.auswertung.Netzapp
import de.ble1st.vigil.kern.auswertung.Netzauswertung
import de.ble1st.vigil.kern.auswertung.Netzerkennung
import de.ble1st.vigil.kern.auswertung.Netzkontext
import de.ble1st.vigil.kern.auswertung.Netzverkehr
import de.ble1st.vigil.kern.auswertung.Netzverkehrstand
import de.ble1st.vigil.kern.auswertung.Sperrabschnitt
import de.ble1st.vigil.kern.auswertung.Sperrlage
import de.ble1st.vigil.kern.auswertung.Sperrverlaeufe
import de.ble1st.vigil.kern.auswertung.Sperrverlauf
import de.ble1st.vigil.kern.auswertung.Sperrzuordnung
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/** Speicherformat der Auswerter: `netzverkehr.json`, `entsperrungen.json` – Roundtrip, Fenster, kein Export. */
class AuswerterSpeicherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jetzt = 1_800_000_000_000L
    private val tag = 24L * 60 * 60 * 1000

    private fun dns(paket: String, name: String, t: Long = jetzt) = Netzeintrag(t, paket, Netzeintrag.DNS, name)

    @Test
    fun `Netzverkehr Roundtrip mit Grundlinie, Schalter und Zaehlung ohne Namen, keine Adressen in der Datei`() {
        val datei = File(tmp.root, "waechter/netzverkehr.json")
        val s = NetzverkehrSpeicher(datei)
        assertTrue("fehlende Datei = leerer Stand", s.lesen().getOrThrow().apps.isEmpty())
        val verbindung = Netzeintrag(jetzt, "com.app", Netzeintrag.VERBINDUNG, "192.0.2.7", 443, ohneName = true)
        s.aendern(jetzt) { Netzverkehr.aufnehmen(it, listOf(dns("com.app", "alt.example"), verbindung), jetzt) }
            .getOrThrow()
        s.aendern(jetzt) { Netzverkehr.grundlinieSetzen(it, jetzt).copy(aufzeichnen = false) }.getOrThrow()
        val nachher = s.aendern(jetzt + 1) {
            Netzverkehr.aufnehmen(it, listOf(dns("com.app", "neu.example", jetzt + 1)), jetzt + 1)
        }.getOrThrow()
        val gelesen = NetzverkehrSpeicher(datei).lesen().getOrThrow()
        assertEquals(nachher, gelesen)
        assertEquals(false, gelesen.aufzeichnen)
        assertEquals(jetzt, gelesen.grundlinieMs)
        assertEquals(1, gelesen.neuLetzterLauf)
        assertEquals(listOf("neu.example"), Netzverkehr.domains(gelesen, "com.app", nurNeue = true).map { it.first })
        assertEquals(1L, gelesen.apps.getValue("com.app").ohneNameGesamt)
        val text = datei.readText()
        assertFalse("keine Zieladresse", text.contains("192.0.2.7"))
        assertFalse("kein Port", text.contains("443"))
        assertTrue(text.contains("\"v\":1"))
    }

    @Test
    fun `Netzverkehr Fenster beim Schreiben, unlesbar heisst Fehler und heilt beim naechsten Schreiben`() {
        val datei = File(tmp.root, "waechter/netzverkehr.json")
        val s = NetzverkehrSpeicher(datei)
        s.aendern(jetzt) { Netzverkehr.aufnehmen(it, listOf(dns("a", "x.example")), jetzt) }.getOrThrow()
        val spaeter = s.aendern(jetzt + 31 * tag) { it }.getOrThrow()
        assertTrue(spaeter.apps.isEmpty())
        datei.writeText("kaputt")
        assertTrue(s.lesen().isFailure)
        s.aendern(jetzt) { Netzverkehr.aufnehmen(it, listOf(dns("a", "y.example")), jetzt) }.getOrThrow()
        assertEquals(setOf("y.example"), s.lesen().getOrThrow().apps.getValue("a").domains.keys)
    }

    @Test
    fun `Netzverkehr geht mit Protokoll loeschen und steht nie im Export`() {
        val netz = NetzverkehrSpeicher(File(tmp.root, "waechter/netzverkehr.json"))
        netz.aendern(jetzt) { Netzverkehr.aufnehmen(it, listOf(dns("com.app", "geheim.example")), jetzt) }.getOrThrow()
        val w = ProtokollWelt(File(tmp.root, "protokoll"))
        w.schreiben(3)
        val aus = ByteArrayOutputStream()
        Exporteur(w.datei, w.schluessel).schreiben(aus, """{"v":1}""".toByteArray(), 42L).getOrThrow()
        val dateien = Exportleser.lesen(ByteArrayInputStream(aus.toByteArray())).getOrThrow()
        assertFalse(dateien.keys.any { "netz" in it })
        assertFalse(dateien.values.any { String(it, Charsets.UTF_8).contains("geheim.example") })

        val p = DatenProtokoll(w.datei, w.schluessel, w.uhr, beimLoeschen = { netz.loeschen().map { emptyList() } })
        p.loeschen().getOrThrow()
        assertEquals(0L, netz.bytes())
        assertTrue(netz.lesen().getOrThrow().apps.isEmpty())
        netz.loeschen().getOrThrow()
    }

    /**
     * F-Netzprotokoll-Auswertung (1.1.0): Etiketten, Tageszähler, Sperrphase, Meldungen, Vertrauen und Stapelmarken
     * überstehen das Speichern – und die Datei enthält weder Adresse noch Port des Stapels.
     */
    @Test
    fun `Netzprotokoll-Auswertung Roundtrip, keine Adresse und kein Port in der Datei`() {
        val datei = File(tmp.root, "waechter/netzverkehr.json")
        val s = NetzverkehrSpeicher(datei)
        val app = Netzapp("App", jetzt - 20 * tag, "ab".repeat(32))
        val basis = Netzverkehrstand(
            apps = mapOf(
                "com.app" to Appverkehr(
                    domains = mapOf("alt.example" to Domainspur(jetzt - 10 * tag, jetzt - tag, 3, grundlinie = true)),
                    erstmalsMs = jetzt - 10 * tag,
                ),
            ),
            beginnMs = jetzt - 10 * tag,
            grundlinieMs = jetzt - 8 * tag,
            auswertungBeginnMs = jetzt - 9 * tag,
        )
        val sperre = Sperrzuordnung(Sperrverlauf(listOf(Sperrabschnitt(jetzt - tag, jetzt + 1, Sperrlage.GESPERRT))))
        val k = Netzkontext(jetzt, sperre, { app }, "de.ble1st.vigil")
        val stapel = listOf(
            Netzeintrag(jetzt - 5, "com.app", Netzeintrag.VERBINDUNG, "1.1.1.1", 853, ohneName = true),
            dns("com.app", "neu.example", jetzt - 4),
        )
        s.aendern(jetzt) { basis }.getOrThrow()
        val r = s.aendern(jetzt) { Netzauswertung.auswerten(it, stapel, k).stand }.getOrThrow()
        val v = s.aendern(jetzt) { checkNotNull(Netzauswertung.vertrauen(it, "com.app", "abababababababab", jetzt)) }
            .getOrThrow()
        val gelesen = NetzverkehrSpeicher(datei).lesen().getOrThrow()
        assertEquals(v, gelesen)
        val a = gelesen.apps.getValue("com.app")
        assertEquals(setOf(Netzerkennung.DNS_UMGEHUNG), a.vertraut)
        assertEquals(1, a.umgehung.size)
        assertEquals(true, a.domains.getValue("neu.example").erstmalsGesperrt)
        assertEquals(2L, a.sperre.phaseAnzahl)
        assertEquals(1, r.stapelmarken.size)
        assertEquals(r.stapelmarken, gelesen.stapelmarken)
        val text = datei.readText()
        assertFalse("keine Zieladresse", text.contains("1.1.1.1"))
        assertFalse("kein Port", text.contains("853"))
    }

    @Test
    fun `Sperrverlauf Roundtrip, Fenster 48 h, unlesbar heilt, geht mit Protokoll loeschen`() {
        val datei = File(tmp.root, "waechter/sperrverlauf.json")
        val s = SperrverlaufSpeicher(datei)
        assertTrue(s.lesen().getOrThrow().abschnitte.isEmpty())
        val v = s.aendern(jetzt) {
            Sperrverlaeufe.bildschirmAus(Sperrverlaeufe.beginnen(it, Sperrlage.ENTSPERRT, jetzt - 60_000), jetzt, true)
        }.getOrThrow()
        assertEquals(v, SperrverlaufSpeicher(datei).lesen().getOrThrow())
        assertEquals(Sperrlage.GESPERRT, v.offen?.lage)
        assertTrue(s.aendern(jetzt + 49 * 60 * 60 * 1000L) { it }.getOrThrow().abschnitte.isEmpty())
        datei.writeText("kaputt")
        assertTrue(s.lesen().isFailure)
        s.aendern(jetzt) { Sperrverlaeufe.beginnen(it, Sperrlage.GESPERRT, jetzt) }.getOrThrow()
        assertEquals(1, s.lesen().getOrThrow().abschnitte.size)
        val w = ProtokollWelt(File(tmp.root, "protokoll"))
        w.schreiben(2)
        DatenProtokoll(w.datei, w.schluessel, w.uhr, beimLoeschen = { s.loeschen().map { emptyList() } })
            .loeschen().getOrThrow()
        assertEquals(0L, s.bytes())
    }

    @Test
    fun `Entsperr-Chronik Roundtrip, doppelte nur einmal, Fenster, unbekannte Art faellt weg`() {
        val datei = File(tmp.root, "waechter/entsperrungen.json")
        val s = EntsperrSpeicher(datei)
        val e = listOf(
            Entsperrung(jetzt - 1000, Entsperrart.VERSUCH_OK, Entsperrmethode.PIN),
            Entsperrung(jetzt, Entsperrart.ENTSPERRT),
            Entsperrung(jetzt + 5000, Entsperrart.GESPERRT),
        )
        assertEquals(3, s.aufnehmen(e, jetzt).getOrThrow())
        assertEquals(3, s.aufnehmen(e, jetzt).getOrThrow())
        val gelesen = EntsperrSpeicher(datei).lesen().getOrThrow()
        assertEquals(Entsperrmethode.PIN, gelesen[1].methode)
        assertEquals(listOf(jetzt - 1000, jetzt, jetzt + 5000), gelesen.map { it.wandMs })
        assertEquals(0, s.aufnehmen(emptyList(), jetzt + 31 * tag).getOrThrow())
        datei.writeText("""{"v":1,"eintraege":[{"t":$jetzt,"art":"KUENFTIG","m":"PIN"},""" +
            """{"t":$jetzt,"art":"GESPERRT","m":"KUENFTIG"}]}""")
        assertEquals(listOf(Entsperrung(jetzt, Entsperrart.GESPERRT)), s.lesen().getOrThrow())
        datei.writeText("kaputt")
        assertTrue(s.lesen().isFailure)
        assertEquals(1, s.aufnehmen(listOf(Entsperrung(jetzt, Entsperrart.GESPERRT)), jetzt).getOrThrow())
    }
}
