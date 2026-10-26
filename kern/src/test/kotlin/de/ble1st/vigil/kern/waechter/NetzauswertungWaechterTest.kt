package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.auswertung.Appverkehr
import de.ble1st.vigil.kern.auswertung.Domainspur
import de.ble1st.vigil.kern.auswertung.Netzapp
import de.ble1st.vigil.kern.auswertung.Netzbefund
import de.ble1st.vigil.kern.auswertung.Netzerkennung
import de.ble1st.vigil.kern.auswertung.Netzverkehr
import de.ble1st.vigil.kern.auswertung.Netzverkehrstand
import de.ble1st.vigil.kern.auswertung.Sperrabschnitt
import de.ble1st.vigil.kern.auswertung.Sperrlage
import de.ble1st.vigil.kern.auswertung.Sperrverlauf
import de.ble1st.vigil.kern.auswertung.Sperrzuordnung
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DIENST
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Stand im Speicher; [wirft] = Datei nicht lesbar/schreibbar. */
private class Ablage(var s: Netzverkehrstand = Netzverkehrstand(), var wirft: Boolean = false) : Netzverkehrablage {
    var vorDemEreignis: (() -> Unit)? = null

    override fun lesen(): Result<Netzverkehrstand> =
        if (wirft) Result.failure(IllegalStateException("unlesbar")) else Result.success(s)

    override fun aendern(jetztMs: Long, aenderung: (Netzverkehrstand) -> Netzverkehrstand): Result<Netzverkehrstand> =
        runCatching {
            check(!wirft) { "nicht schreibbar" }
            Netzverkehr.beschneiden(aenderung(s), jetztMs).also { s = it }
        }
}

/**
 * **F-Netzprotokoll-Auswertung (1.1.0):** der Wächter – inaktiv ohne Soll bzw. Aufzeichnung (Zustand mit Text), Stapel
 * ⇒ Ereignis mit Nutzlast nur aus Paket, Name, Etikett, Zähler und Dienst (nie Adresse, Port, Hostname), Stand vor dem
 * Ereignis gespeichert, Ausfall, Vertrauen mit PIN, Reaktionen, Wochenzeile; Eigenschaft: je App und Erkennung
 * höchstens eine Meldung in 24 h (Steigerung ausgenommen), auch über Prozess-Neustarts und doppelt gelieferte Stapel.
 */
class NetzauswertungWaechterTest {
    private val welt = WaechterWelt()
    private val ablage = Ablage()
    private var bereit: Netzbereitschaft? = Netzbereitschaft(imSoll = true, aufzeichnen = true)
    private val apps = mutableMapOf(A to Netzapp("App A", T0 - 20 * TAG, "aa".repeat(32)))
    private var sperre: Sperrzuordnung = Sperrzuordnung.UNKLAR

    private fun waechter(u: Waechterumgebung = welt.umgebung) =
        NetzauswertungWaechter(ablage, { bereit }, { apps[it] }, { sperre }, VIGIL, u)

    private fun grundlinie(jetzt: Long = welt.uhr.wand): Netzverkehrstand = grundlinieFuer(listOf(A, B), jetzt)

    private fun dot(t: Long = welt.uhr.wand - 1) =
        Netzeintrag(t, A, Netzeintrag.VERBINDUNG, "1.1.1.1", 853, ohneName = true)

    @Test
    fun `inaktiv ohne Soll oder Aufzeichnung - kein Stapel, Zustand mit Text, nie ein Ausfall`() {
        ablage.s = grundlinie()
        bereit = Netzbereitschaft(imSoll = false, aufzeichnen = true)
        val w = waechter()
        assertNull(w.stapel(listOf(dot())))
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(listOf(NetzauswertungWaechter.INAKTIV_SOLL), welt.zustaende())
        bereit = Netzbereitschaft(imSoll = true, aufzeichnen = false)
        assertNull(w.stapel(listOf(dot())))
        w.laufen()
        w.laufen()
        assertEquals(
            listOf(NetzauswertungWaechter.INAKTIV_SOLL, NetzauswertungWaechter.INAKTIV_AUFZEICHNEN),
            welt.zustaende(),
        )
        assertTrue(welt.ausfaelle().isEmpty())
        assertTrue(welt.ereignisse.isEmpty())
        bereit = null
        assertEquals("Netzprotokoll-Einstellung nicht lesbar", w.laufen().ausfall)
    }

    @Test
    fun `Lernphase, offene Befunde, keine - Zustand nur bei Aenderung`() {
        val w = waechter()
        w.laufen()
        assertEquals(listOf(NetzauswertungWaechter.LERNPHASE), welt.zustaende())
        ablage.s = grundlinie()
        w.laufen()
        w.stapel(listOf(dot()))
        w.laufen()
        assertEquals(
            listOf(NetzauswertungWaechter.LERNPHASE, NetzauswertungWaechter.KEINE, "Offene Befunde: 1 ($A)"),
            welt.zustaende(),
        )
    }

    /**
     * **O-3 (Feature-Test 5, 1.1.5):** nach „Protokoll löschen“ (leerer Stand, Lernphase) meldet DoT sofort – der
     * Zustand nennt dann den offenen Befund statt „Lernphase“; ein DoH-Name derselben Lernphase bleibt still (TOFU).
     */
    @Test
    fun `Lernphase - DoT meldet ohne Grundlinie, DoH bleibt still, Zustand nennt den Befund`() {
        val w = waechter()
        w.laufen()
        assertEquals(listOf(NetzauswertungWaechter.LERNPHASE), welt.zustaende())
        val doh = Netzeintrag(welt.uhr.wand - 5, B, Netzeintrag.DNS, "dns.google", antworten = 1)
        assertEquals(0, w.stapel(listOf(doh))?.ereignisse)
        assertEquals(1, w.stapel(listOf(dot()))?.ereignisse)
        val e = welt.ereignisse.single()
        assertEquals(Ereignisart.NETZ_DNS_UMGEHUNG to Meldestufe.WARNUNG, e.art to e.stufe)
        assertEquals("DNS-over-TLS", e.nutzlast[BEFUND])
        assertNull(ablage.s.grundlinieMs)
        assertEquals(listOf(NetzauswertungWaechter.LERNPHASE, "Offene Befunde: 1 ($A)"), welt.zustaende())
    }

    @Test
    fun `Stapel - Ereignis nur mit Paket, Name, Etikett, Zaehler, Dienst und nach dem Speichern`() {
        ablage.s = grundlinie()
        val u = Waechterumgebung(welt.linien, welt.gesundheit, { e ->
            // Die Drossel-Marke steht schon im Stand, wenn das Ereignis kommt.
            assertTrue(ablage.s.apps.getValue(A).meldungen.containsKey(Netzerkennung.DNS_UMGEHUNG))
            welt.ereignisse += e
        }, { welt.befunde += it }, welt.uhr)
        val b = checkNotNull(waechter(u).stapel(listOf(dot(), dot(welt.uhr.wand - 2))))
        assertEquals(1, b.ereignisse)
        val e = welt.ereignisse.single()
        assertEquals(Ereignisart.NETZ_DNS_UMGEHUNG, e.art)
        assertEquals(Meldestufe.WARNUNG, e.stufe)
        assertEquals(Waechter.NETZ_AUSWERTUNG.titel, e.quelle)
        assertEquals(
            mapOf(PAKET to A, NAME to "App A", BEFUND to "DNS-over-TLS", "anzahl" to "2", DIENST to "Cloudflare"),
            e.nutzlast,
        )
        val t = Meldetexte.fuer(e)
        assertEquals("DNS am Systemresolver vorbei", t.titel)
        assertEquals(
            "„App A“ nutzt eine eigene verschlüsselte DNS-Verbindung (DNS-over-TLS, Cloudflare, im Stapel: 2) – am " +
                "Systemresolver und am Privaten DNS vorbei.",
            t.text,
        )
        assertEquals("Paket $A", t.detail)
        assertFalse((t.lang + e.nutzlast).contains("1.1.1.1") || t.lang.contains("853"))
        // Doppelt geliefert: nichts.
        assertEquals(0, waechter().stapel(listOf(dot(), dot(welt.uhr.wand - 2)))?.ereignisse)
        assertEquals(1, welt.ereignisse.size)
    }

    @Test
    fun `Ausfall - Stand nicht schreibbar oder nicht lesbar`() {
        ablage.s = grundlinie()
        ablage.wirft = true
        assertEquals("Netzverkehr nicht schreibbar", waechter().stapel(listOf(dot()))?.ausfall)
        assertEquals("Netzverkehr nicht lesbar", waechter().laufen().ausfall)
        assertTrue(welt.ereignisse.isEmpty())
    }

    @Test
    fun `Vertrauen mit PIN - nur mit offenem Befund und lesbarer App, danach still`() {
        ablage.s = grundlinie()
        val w = waechter()
        assertFalse(w.bestaetigen(A, Waechterlauf.MIT_PIN))
        w.stapel(listOf(dot()))
        assertFalse(w.bestaetigen("com.unbekannt", Waechterlauf.MIT_PIN))
        assertTrue(w.bestaetigen(A, Waechterlauf.MIT_PIN))
        assertTrue("Netzverkehr der App vertraut (mit PIN): $A" in welt.zustaende())
        assertEquals(setOf(Netzerkennung.DNS_UMGEHUNG), ablage.s.apps.getValue(A).vertraut)
        welt.uhr.weiter(2 * TAG)
        w.stapel(listOf(Netzeintrag(welt.uhr.wand, A, Netzeintrag.VERBINDUNG, "9.9.9.9", 443, ohneName = true)))
        assertEquals(1, welt.ereignisse.size)
    }

    @Test
    fun `Reaktionen - volle Menge mit Paket, Standard nur Melden`() {
        listOf(Ereignisart.NETZ_NEUE_ZIELE, Ereignisart.NETZ_BEI_SPERRE, Ereignisart.NETZ_DNS_UMGEHUNG).forEach { a ->
            assertTrue(Aktion.PAKETE_PAUSIEREN in Reaktionstabelle.erlaubt(a))
            assertTrue(Aktion.RECHTE_ENTZIEHEN in Reaktionstabelle.erlaubt(a))
            assertEquals(setOf(Reaktion(Aktion.MELDEN)), Reaktionstabelle.standard(a))
        }
        assertEquals(Meldestufe.HINWEIS, Ereignisart.NETZ_NEUE_ZIELE.stufe)
        assertEquals(Meldestufe.WARNUNG, Ereignisart.NETZ_BEI_SPERRE.stufe)
    }

    @Test
    fun `Wochenzeile - nur bei Vorkommen`() {
        assertNull(NetzauswertungWaechter.wochenzeile(null, T0))
        ablage.s = grundlinie()
        assertNull(NetzauswertungWaechter.wochenzeile(ablage.s, welt.uhr.wand))
        waechter().stapel(listOf(dot()))
        assertEquals(
            "Auffälliger Netzverkehr der letzten 7 Tage (Apps mit DNS-Umgehung: 1)",
            NetzauswertungWaechter.wochenzeile(ablage.s, welt.uhr.wand),
        )
    }

    /** Ein Schritt der Eigenschaft. */
    private enum class Schritt { NEUE, DOT, DOH, SPERRE, WIEDER, PROZESS, MINUTE, STUNDE, TAG }

    /** Eine Folge von Stapeln, doppelten Lieferungen, Prozess-Neustarts und Zeit gegen den Wächter. */
    private class Folge {
        val welt = WaechterWelt()
        val ablage = Ablage(grundlinieFuer(listOf(A, B), welt.uhr.wand))
        val apps = mapOf(
            A to Netzapp("App A", welt.uhr.wand - 20 * TAG, "aa".repeat(32)),
            B to Netzapp("App B", welt.uhr.wand - 20 * TAG, "bb".repeat(32)),
        )
        var sperre: Sperrzuordnung = Sperrzuordnung.UNKLAR
        var w = neu()
        var letzter: List<Netzeintrag> = emptyList()
        var zaehler = 0
        val je = mutableMapOf<Pair<String, Netzerkennung>, MutableList<Pair<Long, Meldestufe>>>()
        val fehler = mutableListOf<String>()

        fun neu() = NetzauswertungWaechter(
            ablage,
            { Netzbereitschaft(true, true) },
            { apps[it] },
            { sperre },
            VIGIL,
            welt.umgebung,
        )

        @Suppress("CyclomaticComplexMethod") // ein Zweig je Schritt, bewusst flach
        fun schritt(s: Schritt) {
            val t = welt.uhr.wand
            val stapel = when (s) {
                Schritt.NEUE -> (1..6).map { Netzeintrag(t - it, A, Netzeintrag.DNS, "z${zaehler++}.example") }
                Schritt.DOT -> listOf(Netzeintrag(t - 1, B, Netzeintrag.VERBINDUNG, "1.1.1.1", 853, ohneName = true))
                Schritt.DOH -> listOf(Netzeintrag(t - 1 - zaehler++, B, Netzeintrag.DNS, "dns.google"))
                Schritt.SPERRE -> {
                    sperre = Sperrzuordnung(Sperrverlauf(listOf(Sperrabschnitt(t - 10 * MIN, t, Sperrlage.GESPERRT))))
                    (1..25).map { Netzeintrag(t - it * 1000L, A, Netzeintrag.DNS, "base0.example") }
                }
                Schritt.WIEDER -> letzter
                Schritt.PROZESS -> null.also { w = neu() }
                Schritt.MINUTE -> null.also { welt.uhr.weiter(MIN) }
                Schritt.STUNDE -> null.also { welt.uhr.weiter(60 * MIN) }
                Schritt.TAG -> null.also { welt.uhr.weiter(TAG) }
            } ?: return
            if (stapel.isEmpty()) return
            val vorher = welt.ereignisse.size
            w.stapel(stapel)
            val neu = welt.ereignisse.drop(vorher)
            if (s == Schritt.WIEDER && neu.isNotEmpty()) fehler += "doppelter Stapel meldete $neu"
            neu.forEach(::pruefen)
            letzter = stapel
            welt.uhr.weiter(1_000L)
        }

        private fun pruefen(e: Ereignis) {
            val b = checkNotNull(Netzbefund.ausText(e.nutzlast[BEFUND])) { "Etikett ${e.nutzlast}" }
            if (!ERLAUBT.containsAll(e.nutzlast.keys)) fehler += "Nutzlast ${e.nutzlast.keys}"
            val werte = e.nutzlast.filterKeys { it != PAKET }.values
            if (werte.any { v -> VERBOTEN.any { it in v } }) {
                fehler += "Adresse/Name/Port in ${e.nutzlast}"
            }
            je.getOrPut(checkNotNull(e.nutzlast[PAKET]) to b.erkennung) { mutableListOf() } += welt.uhr.wand to e.stufe
        }
    }

    @Test
    fun `Eigenschaft - je App und Erkennung eine Meldung in 24 h, Steigerung ausgenommen, ueber Neustarts`() {
        fuerAlle(Arb.list(Arb.enum<Schritt>(), 5..40), durchlaeufe = 300) { schritte ->
            val f = Folge()
            schritte.forEach(f::schritt)
            assertTrue(f.fehler.isEmpty()) { "${f.fehler} ($schritte)" }
            f.je.forEach { (schluessel, liste) ->
                liste.zipWithNext().forEach { (a, b) ->
                    assertTrue(b.first - a.first >= TAG || b.second > a.second) { "$schluessel: $liste ($schritte)" }
                }
            }
        }
    }

    private companion object {
        const val A = "com.example.a"
        const val B = "com.example.b"
        const val VIGIL = "de.ble1st.vigil"
        const val MIN = 60_000L
        const val TAG = Netzverkehr.TAG_MS
        val T0: Long = de.ble1st.vigil.testing.Beispiele.JETZT
        val ERLAUBT = setOf(PAKET, NAME, BEFUND, "anzahl", "bisher", "minuten", DIENST)

        /** Adresse, Name oder Port der Folge – nie in einer Nutzlast (außer im Paketnamen). */
        val VERBOTEN = listOf("1.1.1.1", ".example", "dns.google", "853")

        /** Apps mit je einer Domain in der Grundlinie, Grundlinie vor 8 Tagen, Auswertung seit 9 Tagen. */
        fun grundlinieFuer(pakete: List<String>, jetzt: Long) = Netzverkehrstand(
            apps = pakete.mapIndexed { i, p ->
                p to Appverkehr(
                    domains = mapOf(
                        "base$i.example" to Domainspur(jetzt - 10 * TAG, jetzt - TAG, 3, grundlinie = true),
                    ),
                    erstmalsMs = jetzt - 10 * TAG,
                )
            }.toMap(),
            beginnMs = jetzt - 10 * TAG,
            grundlinieMs = jetzt - 8 * TAG,
            auswertungBeginnMs = jetzt - 9 * TAG,
        )
    }
}
