package de.ble1st.vigil.kern.auswertung

import de.ble1st.vigil.kern.protokoll.Netzeintrag
import de.ble1st.vigil.kern.protokoll.Netzprotokoll
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Auswerter „Netzverkehr“: Aggregation, Obergrenzen, Grundlinie/Neu-Markierung, Lernphase, Zeitfenster. */
class NetzverkehrTest {
    private val jetzt = 1_800_000_000_000L
    private val tag = Netzverkehr.TAG_MS

    private fun dns(paket: String?, name: String, t: Long = jetzt, anzahl: Int = 1) =
        Netzeintrag(t = t, paket = paket, art = Netzeintrag.DNS, ziel = name, anzahl = anzahl)

    private fun verbindung(paket: String, ohneName: Boolean?, t: Long = jetzt) =
        Netzeintrag(t, paket, Netzeintrag.VERBINDUNG, "192.0.2.1", port = 443, ohneName = ohneName)

    @Test
    fun `DNS-Namen je App gezaehlt, vereinheitlicht, erstmals und zuletzt`() {
        val s = Netzverkehr.aufnehmen(
            Netzverkehrstand(),
            listOf(
                dns("a", "Example.ORG.", jetzt - 1000),
                dns("a", "example.org", jetzt, anzahl = 2),
                dns("b", "cdn.example.net"),
                dns(null, "x.example"),
                dns("a", ""),
            ),
            jetzt,
        )
        val a = s.apps.getValue("a").domains.getValue("example.org")
        assertEquals(Domainspur(jetzt - 1000, jetzt, 3), a)
        assertEquals(setOf("example.org"), s.apps.getValue("a").domains.keys)
        assertEquals(setOf("cdn.example.net"), s.apps.getValue("b").domains.keys)
        assertEquals(setOf("x.example"), s.apps.getValue(Netzverkehr.OHNE_PAKET).domains.keys)
        assertEquals(jetzt - 1000, s.beginnMs)
    }

    /**
     * **I-4 (Feature-Test 1, 1.1.1):** Android liefert für PTR-Abfragen (Rückwärtsauflösung, etwa durch `ping`) den
     * Text „null“ als Hostnamen – die Seite „Netzverkehr“ zeigte eine Domain „null“ und zählte sie in Domains und neue
     * Ziele. Jetzt ist eine Rückwärtsauflösung („null“, leer, `*.in-addr.arpa`, `*.ip6.arpa`) keine Domain; ein
     * gespeicherter Eintrag „null“ fällt beim nächsten Schreiben heraus und wird bis dahin nicht angezeigt.
     */
    @Test
    fun `I-4 Rueckwaertsaufloesung ist keine Domain - nicht gezaehlt, gespeicherte fallen beim Schreiben heraus`() {
        listOf("null", "NULL", "", " ", "4.3.2.1.in-addr.arpa", "1.0.0.0.ip6.arpa.", "in-addr.arpa").forEach {
            assertTrue(Netzprotokoll.rueckwaerts(it), it)
            assertNull(Netzverkehr.name(it), it)
        }
        listOf("example.org", "nullable.example", "arpa.example.org").forEach {
            assertFalse(Netzprotokoll.rueckwaerts(it), it)
        }
        assertTrue(Netzprotokoll.rueckwaerts(null as String?))
        val vorher = Netzverkehr.grundlinieSetzen(
            Netzverkehr.aufnehmen(Netzverkehrstand(), listOf(dns("shell", "example.org", jetzt - 2000)), jetzt - 2000),
            jetzt - 1000,
        )
        val ptr = listOf(dns("shell", "null"), dns("shell", "1.2.0.192.in-addr.arpa"))
        val neu = Netzverkehr.aufnehmen(vorher, ptr, jetzt)
        assertEquals(setOf("example.org"), neu.apps.getValue("shell").domains.keys)
        assertEquals(0, neu.neuLetzterLauf)
        // Ein Stand aus 1.1.0 mit einer Domain „null“: nicht angezeigt, beim nächsten Schreiben verworfen.
        val shell = neu.apps.getValue("shell")
        val mitNull = shell.copy(domains = shell.domains + ("null" to Domainspur(jetzt - 500, jetzt - 500, 3)))
        val alt = neu.copy(apps = neu.apps + ("shell" to mitNull))
        assertEquals(listOf("example.org"), Netzverkehr.domains(alt, "shell").map { it.first })
        assertEquals(1, Netzverkehr.uebersicht(alt).single().domains)
        assertEquals(0 to 0, Netzverkehr.neuGesamt(alt))
        assertEquals(setOf("example.org"), Netzverkehr.beschneiden(alt, jetzt).apps.getValue("shell").domains.keys)
        // Das Rohprotokoll (Netzprotokoll) verwirft sie ebenso bei der Bereinigung; Verbindungen bleiben.
        val roh = listOf(
            dns("shell", "null", jetzt - 10), dns("shell", "example.org", jetzt - 5), verbindung("a", true),
        )
        assertEquals(listOf("example.org", "192.0.2.1"), Netzprotokoll.bereinigen(roh, jetzt).map { it.ziel })
    }

    @Test
    fun `Verbindungen nur gezaehlt, wenn ohne DNS-Namen, keine Adressen im Stand`() {
        val s = Netzverkehr.aufnehmen(
            Netzverkehrstand(),
            listOf(verbindung("a", true), verbindung("a", true), verbindung("a", false), verbindung("a", null)),
            jetzt,
        )
        assertEquals(2L, s.apps.getValue("a").ohneNameGesamt)
        assertTrue(s.apps.getValue("a").domains.isEmpty())
        assertFalse(s.toString().contains("192.0.2.1"))
        // Nur Verbindungen: die Lernphase beginnt erst mit dem ersten DNS-Namen.
        assertNull(s.beginnMs)
    }

    @Test
    fun `hoechstens 300 Domains je App, die am laengsten nicht gesehenen fallen heraus`() {
        val viele = (0 until 350).map { i -> dns("a", "d$i.example", jetzt - (350 - i) * 1000L) }
        val s = Netzverkehr.aufnehmen(Netzverkehrstand(), viele, jetzt)
        val d = s.apps.getValue("a").domains
        assertEquals(Netzverkehr.HOECHST_DOMAINS_JE_APP, d.size)
        assertFalse("d0.example" in d)
        assertTrue("d349.example" in d && "d50.example" in d)
        assertFalse("d49.example" in d)
    }

    @Test
    fun `hoechstens 150 Apps, die zuletzt aktiven bleiben`() {
        val viele = (0 until 160).map { i -> dns("app$i", "x.example", jetzt - (160 - i) * 1000L) }
        val s = Netzverkehr.aufnehmen(Netzverkehrstand(), viele, jetzt)
        assertEquals(Netzverkehr.HOECHST_APPS, s.apps.size)
        assertFalse("app9" in s.apps)
        assertTrue("app10" in s.apps && "app159" in s.apps)
    }

    @Test
    fun `Zeitfenster 30 Tage und keine Zukunft beim Schreiben`() {
        val alt = Netzverkehr.aufnehmen(
            Netzverkehrstand(),
            listOf(dns("a", "alt.example", jetzt - 20 * tag), dns("a", "frisch.example", jetzt)),
            jetzt,
        )
        val spaeter = Netzverkehr.beschneiden(alt, jetzt + 11 * tag)
        assertEquals(setOf("frisch.example"), spaeter.apps.getValue("a").domains.keys)
        val leer = Netzverkehr.beschneiden(alt, jetzt + 31 * tag)
        assertTrue(leer.apps.isEmpty())
        val zukunft = Netzverkehr.aufnehmen(Netzverkehrstand(), listOf(dns("a", "z.example", jetzt + 2 * tag)), jetzt)
        assertTrue(zukunft.apps.isEmpty())
        val ohne = Netzverkehr.aufnehmen(Netzverkehrstand(), listOf(verbindung("a", true, jetzt - 31 * tag)), jetzt)
        assertTrue(ohne.apps.isEmpty())
    }

    @Test
    fun `ohne Grundlinie ist nichts neu`() {
        val s = Netzverkehr.aufnehmen(Netzverkehrstand(), listOf(dns("a", "a.example")), jetzt)
        assertNull(s.grundlinieMs)
        assertEquals(0, s.neuLetzterLauf)
        assertEquals(0, Netzverkehr.uebersicht(s).single().neu)
    }

    @Test
    fun `Grundlinie friert die Menge ein, danach neue Domains markiert und je Lauf gezaehlt`() {
        val vorher = Netzverkehr.aufnehmen(Netzverkehrstand(), listOf(dns("a", "alt.example")), jetzt)
        val g = Netzverkehr.grundlinieSetzen(vorher, jetzt + 1)
        assertEquals(jetzt + 1, g.grundlinieMs)
        assertTrue(g.grundlinieVonHand)
        val nachher = Netzverkehr.aufnehmen(
            g,
            listOf("alt.example", "neu.example").map { dns("a", it, jetzt + 10) } + dns("b", "b.example", jetzt + 10),
            jetzt + 20,
        )
        assertEquals(2, nachher.neuLetzterLauf)
        val zeilen = Netzverkehr.uebersicht(nachher).associateBy { it.paket }
        assertEquals(1, zeilen.getValue("a").neu)
        assertEquals(1, zeilen.getValue("b").neu)
        assertEquals(listOf("neu.example"), Netzverkehr.domains(nachher, "a", nurNeue = true).map { it.first })
        assertEquals(2, Netzverkehr.domains(nachher, "a").size)
        assertEquals(2 to 2, Netzverkehr.neuGesamt(nachher))
        // Der nächste Lauf ohne neue Domains zählt 0, die Markierung bleibt.
        val wieder = Netzverkehr.aufnehmen(nachher, listOf(dns("a", "neu.example", jetzt + 30)), jetzt + 40)
        assertEquals(0, wieder.neuLetzterLauf)
        assertEquals(1, Netzverkehr.uebersicht(wieder).first { it.paket == "a" }.neu)
    }

    @Test
    fun `automatische Grundlinie nach 7 Tagen Lernphase, spaeter Erstgesehenes ist neu`() {
        val start = Netzverkehr.aufnehmen(Netzverkehrstand(), listOf(dns("a", "lern.example", jetzt)), jetzt)
        assertEquals(jetzt + 7 * tag, start.automatischAbMs)
        val tag6 = Netzverkehr.aufnehmen(start, listOf(dns("a", "tag6.example", jetzt + 6 * tag)), jetzt + 6 * tag)
        assertNull(tag6.grundlinieMs)
        // Der erste Lauf nach der Lernphase kommt erst an Tag 9 – die Grundlinie gilt trotzdem ab Tag 7.
        val tag9 = Netzverkehr.aufnehmen(tag6, listOf(dns("a", "tag9.example", jetzt + 9 * tag)), jetzt + 9 * tag)
        assertEquals(jetzt + 7 * tag, tag9.grundlinieMs)
        assertFalse(tag9.grundlinieVonHand)
        assertEquals(listOf("tag9.example"), Netzverkehr.domains(tag9, "a", nurNeue = true).map { it.first })
        assertEquals(1, tag9.neuLetzterLauf)
        assertNull(tag9.automatischAbMs)
    }

    @Test
    fun `beschneiden setzt die Lernphase auch ohne Stapel um`() {
        val start = Netzverkehr.aufnehmen(Netzverkehrstand(), listOf(dns("a", "lern.example")), jetzt)
        val b = Netzverkehr.beschneiden(start, jetzt + 8 * tag)
        assertEquals(jetzt + 7 * tag, b.grundlinieMs)
        assertTrue(b.apps.getValue("a").domains.getValue("lern.example").grundlinie)
    }

    @Test
    fun `Schalter folgt dem Soll, bis er ausdruecklich gesetzt ist`() {
        assertTrue(Netzverkehr.aufzeichnen(Netzverkehrstand(), netzprotokollImSoll = true))
        assertFalse(Netzverkehr.aufzeichnen(Netzverkehrstand(), netzprotokollImSoll = false))
        assertFalse(Netzverkehr.aufzeichnen(Netzverkehrstand(aufzeichnen = false), netzprotokollImSoll = true))
    }

    private val eintrag = arbitrary {
        val dnsArt = Arb.int(0..2).bind() > 0
        Netzeintrag(
            t = jetzt - Arb.long(-2 * tag..40 * tag).bind(),
            paket = "app${Arb.int(0..200).bind()}",
            art = if (dnsArt) Netzeintrag.DNS else Netzeintrag.VERBINDUNG,
            ziel = "d${Arb.int(0..400).bind()}.example",
            ohneName = Arb.int(0..1).bind() == 1,
        )
    }

    /** Eigenschaft: nach jedem Schreiben Obergrenzen und Fenster eingehalten. */
    @Test
    fun `nach jedem Schreiben Obergrenzen und Fenster eingehalten`() =
        fuerAlle(Arb.list(eintrag, 0..800)) { alle ->
            val s = Netzverkehr.aufnehmen(Netzverkehrstand(), alle, jetzt)
            assertTrue(s.apps.size <= Netzverkehr.HOECHST_APPS)
            s.apps.values.forEach { a ->
                assertTrue(a.domains.size <= Netzverkehr.HOECHST_DOMAINS_JE_APP)
                assertTrue(a.domains.values.all { it.zuletztMs >= jetzt - Netzverkehr.AUFBEWAHRUNG_MS })
                assertTrue(a.domains.values.all { it.zuletztMs <= jetzt + tag })
                // F-Netzprotokoll-Auswertung (1.1.0): auch eine App nur mit Verbindungen hat Tageszähler.
                assertTrue(!a.leer)
                assertTrue(a.tage.keys.all { it * tag >= jetzt - Netzverkehr.AUFBEWAHRUNG_MS - tag })
            }
        }

    @Test
    fun `F-Netzprotokoll-Auswertung - jedes Ereignis zaehlt je Tag, erstes Ereignis, Lage beim ersten Sehen`() {
        val s = Netzverkehr.aufnehmen(
            Netzverkehrstand(),
            listOf(verbindung("a", false, jetzt - 5), dns("a", "x.example", jetzt - 3), dns("a", "x.example", jetzt)),
            jetzt,
        ) { t -> t < jetzt - 1 }
        val a = s.apps.getValue("a")
        assertEquals(3L, a.tage.getValue(jetzt.floorDiv(tag)))
        assertEquals(jetzt - 5, a.erstmalsMs)
        assertEquals(true, a.domains.getValue("x.example").erstmalsGesperrt)
        // Nur eine Verbindung mit Namen: die App ist trotzdem bekannt (Netzprotokoll-Auswertung „zuvor still“).
        val nur = Netzverkehr.aufnehmen(Netzverkehrstand(), listOf(verbindung("b", false)), jetzt)
        assertTrue("b" in nur.apps && nur.apps.getValue("b").domains.isEmpty())
    }
}
