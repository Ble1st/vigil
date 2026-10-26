package de.ble1st.vigil.kern.auswertung

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **F-Netzprotokoll-Auswertung (1.1.0):** die vier Erkennungen (neue Ziele, stille App, ohne Namen; Verkehr bei Sperre;
 * DNS-Umgehung), Lernzeiten, TOFU, Ausnahmen (Vigil, Systemresolver, Browser), Drossel mit Steigerung, doppelt
 * gelieferter Stapel, Vertrauen mit Signatur, Fenster, Bilanz und Wochenzeile – und: nie eine Adresse im Stand.
 */
class NetzauswertungTest {
    private val t0 = 1_800_000_000_000L
    private val tag = Netzverkehr.TAG_MS
    private val std = 3_600_000L
    private val min = 60_000L
    private val apps = mutableMapOf<String, Netzapp>()

    private fun kontext(jetzt: Long, sperre: Sperrzuordnung = Sperrzuordnung.UNKLAR) =
        Netzkontext(jetzt, sperre, { apps[it] }, VIGIL)

    private fun auswerten(
        s: Netzverkehrstand,
        liste: List<Netzeintrag>,
        jetzt: Long,
        sperre: Sperrzuordnung = Sperrzuordnung.UNKLAR,
    ) =
        Netzauswertung.auswerten(s, liste, kontext(jetzt, sperre))

    private fun dns(p: String, name: String, t: Long) = Netzeintrag(t, p, Netzeintrag.DNS, name, antworten = 1)

    private fun verbindung(p: String, ziel: String, port: Int, t: Long, ohneName: Boolean = true) =
        Netzeintrag(t, p, Netzeintrag.VERBINDUNG, ziel, port, ohneName = ohneName)

    private fun spur(t: Long, grundlinie: Boolean = true) = Domainspur(t, t + std, 3, grundlinie)

    /** App [A] mit drei Domains in der Grundlinie, Grundlinie vor 8 Tagen, Auswertung seit 9 Tagen (Lernzeit um). */
    private fun grundlinie(
        a: Appverkehr = Appverkehr(
            domains = mapOf(
                "base1.example" to spur(t0 - 10 * tag), "www.base2.example" to spur(t0 - 10 * tag),
                "base3.example" to spur(t0 - 9 * tag),
            ),
            erstmalsMs = t0 - 10 * tag,
        ),
        auswertungBeginn: Long = t0 - 9 * tag,
    ) = Netzverkehrstand(
        apps = mapOf(A to a),
        beginnMs = t0 - 10 * tag,
        grundlinieMs = t0 - 8 * tag,
        auswertungBeginnMs = auswertungBeginn,
    )

    private fun app(
        name: String,
        seit: Long = t0 - 20 * tag,
        sig: String = SIG_A,
        system: Boolean = false,
        browser: Boolean = false,
    ) = Netzapp(name, seit, sig, system, browser)

    init {
        apps[A] = app("App A")
    }

    private fun gesperrt(von: Long, bis: Long, lage: Sperrlage = Sperrlage.GESPERRT) =
        Sperrzuordnung(Sperrverlauf(listOf(Sperrabschnitt(von, bis, lage))))

    @Test
    fun `neue Ziele - ab 5 neuen registrierbaren Domains in 24 h ein HINWEIS, Unterdomaenen zaehlen einmal`() {
        val b1 = listOf("n1.example", "cdn.n1.example", "n2.example", "n3.example", "n4.example", "img.base1.example")
            .mapIndexed { i, n -> dns(A, n, t0 - 5 * min + i) }
        val r1 = auswerten(grundlinie(), b1, t0)
        assertTrue(r1.meldungen.isEmpty(), "${r1.meldungen}")
        val r2 = auswerten(r1.stand, listOf(dns(A, "shop.n5.co.uk", t0 + 10 * min)), t0 + 20 * min)
        val m = r2.meldungen.single()
        assertEquals(Netzbefund.NEUE_ZIELE, m.befund)
        assertEquals(Ereignisart.NETZ_NEUE_ZIELE, m.befund.erkennung.art)
        assertEquals(Meldestufe.HINWEIS, m.befund.stufe)
        assertEquals(5L, m.anzahl)
        assertEquals(3L, m.bisher)
        assertEquals("App A", m.name)
        assertEquals(
            Netzmeldemarke(t0 + 20 * min, Meldestufe.HINWEIS, Netzbefund.NEUE_ZIELE, 5),
            r2.stand.apps.getValue(A).meldungen[Netzerkennung.NEUE_ZIELE],
        )
        // Ein Stapel ohne neue Domain stößt nichts an.
        val r3 = auswerten(r2.stand, listOf(dns(A, "base1.example", t0 + 30 * min)), t0 + 25 * std)
        assertTrue(r3.meldungen.isEmpty())
    }

    @Test
    fun `ohne Grundlinie meldet nichts, neue Apps lernen 3 Tage, Browser sind ausgenommen`() {
        val zehn = (1..10).map { dns(A, "d$it.example", t0 + it) }
        assertTrue(auswerten(Netzverkehrstand(), zehn, t0 + std).meldungen.isEmpty())
        apps[N] = app("Neu", seit = t0)
        val erst = auswerten(grundlinie(), (1..6).map { dns(N, "a$it.example", t0 + it) }, t0 + min)
        assertTrue(erst.meldungen.isEmpty())
        val b2 = (1..6).map { dns(N, "b$it.example", t0 + 4 * tag + it) }
        val spaeter = auswerten(erst.stand, b2, t0 + 4 * tag + min)
        assertEquals(Netzbefund.NEUE_ZIELE, spaeter.meldungen.single().befund)
        assertEquals(6L, spaeter.meldungen.single().bisher)
        apps[A] = app("Browser", browser = true)
        val acht = (1..8).map { dns(A, "c$it.example", t0 + it) }
        assertTrue(auswerten(grundlinie(), acht, t0 + min).meldungen.isEmpty())
    }

    @Test
    fun `stille App - vor der Lernphase installiert, im Fenster nie Verkehr, sendet jetzt WARNUNG, sonst nichts`() {
        apps[S] = app("Schläfer", seit = t0 - 20 * tag)
        val b = listOf(dns(S, "c2.example", t0), verbindung(S, "192.0.2.7", 443, t0 + 1), dns(S, "c2.example", t0 + 2))
        val r = auswerten(grundlinie(), b, t0 + min)
        val m = r.meldungen.single()
        assertEquals(Netzbefund.STILLE_APP, m.befund)
        assertEquals(Meldestufe.WARNUNG, m.befund.stufe)
        assertEquals(3L, m.anzahl)
        // Danach ist sie bekannt: kein zweites Mal, und ihre neuen Domains lernen 3 Tage.
        val weiter = auswerten(r.stand, (1..6).map { dns(S, "x$it.example", t0 + std + it) }, t0 + 2 * std)
        assertTrue(weiter.meldungen.isEmpty())
        // Später installiert, System-App, unbekannte App, Fenster deckt den Beginn nicht mehr ab: nichts.
        apps[S] = app("Schläfer", seit = t0 - 5 * tag)
        assertTrue(auswerten(grundlinie(), b, t0 + min).meldungen.isEmpty())
        apps[S] = app("System", system = true)
        assertTrue(auswerten(grundlinie(), b, t0 + min).meldungen.isEmpty())
        apps.remove(S)
        assertTrue(auswerten(grundlinie(), b, t0 + min).meldungen.isEmpty())
        apps[S] = app("Schläfer")
        val spaet = b.map { it.copy(t = it.t + 25 * tag) }
        val r25 = auswerten(grundlinie(), spaet, t0 + 25 * tag + min)
        assertTrue(r25.meldungen.none { it.befund == Netzbefund.STILLE_APP })
    }

    @Test
    fun `ohne Namen - heute mindestens 50 und das Zehnfache des Schnitts, HINWEIS`() {
        val heute = t0.floorDiv(tag)
        val vortage = (1..7).associate { heute - it to 2L }
        val domains = grundlinie().apps.getValue(A).domains
        val s = grundlinie(Appverkehr(domains = domains, ohneName = vortage, erstmalsMs = t0 - 10 * tag))
        val b = (1..50).map { verbindung(A, "192.0.2.${it % 200}", 443, t0 + it) }
        val m = auswerten(s, b, t0 + min).meldungen.single()
        assertEquals(Netzbefund.OHNE_NAMEN, m.befund)
        assertEquals(50L, m.anzahl)
        assertEquals(2L, m.bisher)
        val viel = s.copy(apps = mapOf(A to s.apps.getValue(A).copy(ohneName = (1..7).associate { heute - it to 10L })))
        assertTrue(auswerten(viel, b.take(60), t0 + min).meldungen.isEmpty())
    }

    @Test
    fun `Verkehr bei Sperre - Lernzeit 7 Tage, danach max(20, 5x) je Sperrphase WARNUNG, unklare Lage zaehlt nicht`() {
        val sperre = gesperrt(t0 - std, t0 + std)
        val lernend = grundlinie(auswertungBeginn = t0 - 2 * tag)
        val l = auswerten(lernend, (1..30).map { dns(A, "base1.example", t0 + it * 1000L) }, t0 + min, sperre)
        assertTrue(l.meldungen.isEmpty())
        assertEquals(30L, l.stand.apps.getValue(A).sperre.hoechstens)
        // Nach der Lernzeit mit Vergleichswert 3: 19 Ereignisse still, das 20. meldet.
        val s = grundlinie().let { g ->
            g.copy(apps = mapOf(A to g.apps.getValue(A).copy(sperre = Sperrspur(hoechstens = 3))))
        }
        val r19 = auswerten(s, (1..19).map { dns(A, "base1.example", t0 + it * 1000L) }, t0 + min, sperre)
        assertTrue(r19.meldungen.isEmpty())
        assertEquals(19L, r19.stand.apps.getValue(A).sperre.phaseAnzahl)
        val r20 = auswerten(r19.stand, listOf(dns(A, "base2.example", t0 + 5 * min)), t0 + 6 * min, sperre)
        val m = r20.meldungen.single()
        assertEquals(Netzbefund.SPERRE_ANSTIEG, m.befund)
        assertEquals(Ereignisart.NETZ_BEI_SPERRE, m.befund.erkennung.art)
        assertEquals(20L, m.anzahl)
        assertEquals(3L, m.bisher)
        assertEquals(65L, m.minuten)
        // Vergleichswert 10 ⇒ Schwelle 50; vorläufige (unklare) Lage zählt nie.
        val hoch = s.copy(apps = mapOf(A to s.apps.getValue(A).copy(sperre = Sperrspur(hoechstens = 10))))
        val dreissig = (1..30).map { dns(A, "base1.example", t0 + it * 1000L) }
        assertTrue(auswerten(hoch, dreissig, t0 + min, sperre).meldungen.isEmpty())
        val vierzig = (1..40).map { dns(A, "base1.example", t0 + it * 1000L) }
        val unklar = auswerten(s, vierzig, t0 + min, gesperrt(t0 - std, t0 + std, Sperrlage.VORLAEUFIG))
        assertTrue(unklar.meldungen.isEmpty())
        assertEquals(0L, unklar.stand.apps.getValue(A).sperre.phaseAnzahl)
    }

    @Test
    fun `neue Ziele zuerst bei Sperre - zwei in 24 h WARNUNG, die Domain traegt die Markierung`() {
        val sperre = gesperrt(t0 - std, t0 + std)
        val nacht = listOf(dns(A, "nacht1.example", t0), dns(A, "nacht2.example", t0 + 1))
        val r = auswerten(grundlinie(), nacht, t0 + min, sperre)
        val m = r.meldungen.single()
        assertEquals(Netzbefund.SPERRE_NEU, m.befund)
        assertEquals(2L, m.anzahl)
        assertEquals(true, r.stand.apps.getValue(A).domains.getValue("nacht1.example").erstmalsGesperrt)
        val tag2 = listOf(dns(A, "tag1.example", t0), dns(A, "tag2.example", t0 + 1))
        val tags = auswerten(grundlinie(), tag2, t0 + min, gesperrt(t0 - std, t0 + std, Sperrlage.ENTSPERRT))
        assertTrue(tags.meldungen.isEmpty())
        assertEquals(false, tags.stand.apps.getValue(A).domains.getValue("tag1.example").erstmalsGesperrt)
    }

    @Test
    fun `DNS-Umgehung - DoT und feste Adresse WARNUNG, DoH-Name HINWEIS, je Etikett einmal`() {
        apps[B] = app("App B", seit = t0 - 5 * tag)
        apps[C] = app("App C", seit = t0 - 5 * tag)
        val r = auswerten(
            grundlinie(),
            listOf(
                verbindung(A, "1.1.1.1", 853, t0), verbindung(A, "1.1.1.1", 853, t0 + 1),
                dns(B, "dns.google", t0 + 2),
                verbindung(C, "9.9.9.9", 443, t0 + 3),
            ),
            t0 + min,
        )
        val je = r.meldungen.associateBy { it.paket }
        assertEquals(Netzbefund.DOT, je.getValue(A).befund)
        assertEquals(Dohdienst.CLOUDFLARE, je.getValue(A).dienst)
        assertEquals(2L, je.getValue(A).anzahl)
        assertEquals(Netzbefund.DOH_NAME, je.getValue(B).befund)
        assertEquals(Meldestufe.HINWEIS, je.getValue(B).befund.stufe)
        assertEquals(Dohdienst.GOOGLE, je.getValue(B).dienst)
        assertEquals(Netzbefund.DOH_ADRESSE, je.getValue(C).befund)
        assertEquals(Meldestufe.WARNUNG, je.getValue(C).befund.stufe)
        // Dasselbe Etikett meldet nie wieder – auch nach 24 h nicht (es bleibt angezeigt).
        val wieder = auswerten(r.stand, listOf(verbindung(A, "1.1.1.1", 853, t0 + 2 * tag)), t0 + 2 * tag + min)
        assertTrue(wieder.meldungen.isEmpty())
        val dot = Umgehung(Netzbefund.DOT, Dohdienst.CLOUDFLARE)
        assertTrue(wieder.stand.apps.getValue(A).umgehung.getValue(dot).gemeldet)
        // DoT zu einer fremden Adresse: Dienst unbekannt; 443 zu einer fremden Adresse ist nichts.
        val zwei = listOf(verbindung(A, "192.0.2.53", 853, t0), verbindung(A, "192.0.2.80", 443, t0))
        val fremd = auswerten(grundlinie(), zwei, t0 + min)
        assertEquals(Dohdienst.UNBEKANNT, fremd.meldungen.single().dienst)
    }

    @Test
    fun `DNS-Umgehung - TOFU fuer DoH, Vigil und Systemresolver ausgenommen, Browser milder, Lernphase nur DoT`() {
        val alt = Umgehungsspur(t0 - 9 * tag, t0 - tag, 4)
        val doh = Umgehung(Netzbefund.DOH_NAME, Dohdienst.GOOGLE)
        val bekannt = grundlinie().let { g ->
            g.copy(apps = mapOf(A to g.apps.getValue(A).copy(umgehung = mapOf(doh to alt))))
        }
        assertTrue(auswerten(bekannt, listOf(dns(A, "dns.google", t0)), t0 + min).meldungen.isEmpty())
        assertTrue(Netzauswertung.bekannt(bekannt, doh, bekannt.apps.getValue(A).umgehung.values.single()))
        // O-3 (Feature-Test 5, 1.1.5): DoT ist nie „bekannt“ – auch ein Etikett aus der Zeit vor der Grundlinie meldet.
        val dot = Umgehung(Netzbefund.DOT, Dohdienst.CLOUDFLARE)
        val dotAlt = bekannt.copy(apps = mapOf(A to bekannt.apps.getValue(A).copy(umgehung = mapOf(dot to alt))))
        assertFalse(Netzauswertung.bekannt(dotAlt, dot, alt))
        assertEquals(
            Netzbefund.DOT,
            auswerten(dotAlt, listOf(verbindung(A, "1.1.1.1", 853, t0)), t0 + min).meldungen.single().befund,
        )
        val ausgenommen = auswerten(
            grundlinie(),
            listOf(
                verbindung(VIGIL, "8.8.8.8", 853, t0), dns(VIGIL, "dns.google", t0),
                dns(NETWORKSTACK, "dns.google", t0), dns(Netzverkehr.OHNE_PAKET, "dns.google", t0),
            ),
            t0 + min,
        )
        assertTrue(ausgenommen.meldungen.isEmpty())
        assertTrue(ausgenommen.stand.apps[VIGIL]?.umgehung.isNullOrEmpty())
        assertTrue(ausgenommen.stand.apps.getValue(NETWORKSTACK).umgehung.isEmpty())
        apps[A] = app("Browser", browser = true)
        val browser = auswerten(grundlinie(), listOf(verbindung(A, "8.8.8.8", 443, t0)), t0 + min)
        assertEquals(Netzbefund.DOH_NAME, browser.meldungen.single().befund)
        // Ohne Grundlinie (Lernphase, etwa nach „Protokoll löschen“): DoH schweigt (TOFU), DoT meldet als WARNUNG –
        // einmal je Etikett, auch nach 24 h nicht wieder (es bleibt angezeigt).
        apps[A] = app("App A", seit = t0 - 5 * tag)
        val ohne = Netzverkehrstand(apps = grundlinie().apps)
        assertTrue(auswerten(ohne, listOf(dns(A, "dns.google", t0), verbindung(A, "8.8.8.8", 443, t0)), t0 + min)
            .meldungen.isEmpty())
        val lernt = auswerten(ohne, listOf(verbindung(A, "1.1.1.1", 853, t0)), t0 + min)
        val m = lernt.meldungen.single()
        assertEquals(Netzbefund.DOT to Meldestufe.WARNUNG, m.befund to m.befund.stufe)
        assertEquals(null, lernt.stand.grundlinieMs)
        val spaeter = auswerten(lernt.stand, listOf(verbindung(A, "1.1.1.1", 853, t0 + 2 * tag)), t0 + 2 * tag + min)
        assertTrue(spaeter.meldungen.isEmpty())
    }

    @Test
    fun `Drossel - je App und Erkennung einmal in 24 h, eine hoehere Stufe meldet nach`() {
        val h = auswerten(grundlinie(), listOf(dns(A, "dns.google", t0)), t0 + min)
        assertEquals(Netzbefund.DOH_NAME, h.meldungen.single().befund)
        val w = auswerten(h.stand, listOf(verbindung(A, "1.1.1.1", 853, t0 + std)), t0 + std + min)
        assertEquals(Netzbefund.DOT, w.meldungen.single().befund)
        // Gleiche Stufe binnen 24 h: still, das Etikett bleibt offen und meldet beim nächsten Auftreten nach 24 h.
        val still = auswerten(w.stand, listOf(verbindung(A, "9.9.9.9", 443, t0 + 2 * std)), t0 + 2 * std + min)
        assertTrue(still.meldungen.isEmpty())
        val quad9 = Umgehung(Netzbefund.DOH_ADRESSE, Dohdienst.QUAD9)
        assertFalse(still.stand.apps.getValue(A).umgehung.getValue(quad9).gemeldet)
        val spaeter = auswerten(still.stand, listOf(verbindung(A, "9.9.9.9", 443, t0 + 26 * std)), t0 + 26 * std + min)
        assertEquals(Netzbefund.DOH_ADRESSE, spaeter.meldungen.single().befund)
    }

    @Test
    fun `ein doppelt gelieferter Stapel zaehlt nicht und meldet nicht`() {
        val b = (1..6).map { dns(A, "neu$it.example", t0 + it) }
        val r = auswerten(grundlinie(), b, t0 + min)
        assertEquals(1, r.meldungen.size)
        val nochmal = auswerten(r.stand, b, t0 + 2 * min)
        assertTrue(nochmal.doppelt)
        assertTrue(nochmal.meldungen.isEmpty())
        assertEquals(r.stand, nochmal.stand)
        // Auch einen Tag später (nach der Drossel) zählt derselbe Stapel nicht.
        assertTrue(auswerten(r.stand, b, t0 + 2 * tag).doppelt)
    }

    @Test
    fun `Vertrauen - nur offene Erkennungen, gebunden an die Signatur`() {
        val r = auswerten(grundlinie(), (1..6).map { dns(A, "v$it.example", t0 + it) }, t0 + min)
        assertNull(Netzauswertung.vertrauen(grundlinie(), A, Netzauswertung.bindung(apps[A]), t0))
        val v = checkNotNull(Netzauswertung.vertrauen(r.stand, A, Netzauswertung.bindung(apps[A]), t0 + 2 * min))
        assertEquals(setOf(Netzerkennung.NEUE_ZIELE), v.apps.getValue(A).vertraut)
        assertEquals(SIG_A.take(16), v.apps.getValue(A).bindung)
        assertTrue(Netzauswertung.bilanz(v, t0 + 3 * min).offen.isEmpty())
        val ruhig = auswerten(v, (1..6).map { dns(A, "w$it.example", t0 + 2 * tag + it) }, t0 + 2 * tag + min)
        assertTrue(ruhig.meldungen.isEmpty())
        // Andere Signatur: das Vertrauen fällt, die nächste Auffälligkeit meldet.
        apps[A] = app("App A", sig = "bb".repeat(32))
        val neu = auswerten(ruhig.stand, (1..6).map { dns(A, "z$it.example", t0 + 4 * tag + it) }, t0 + 4 * tag + min)
        assertEquals(Netzbefund.NEUE_ZIELE, neu.meldungen.single().befund)
        assertTrue(neu.stand.apps.getValue(A).vertraut.isEmpty())
        assertEquals("-", Netzauswertung.bindung(null))
    }

    @Test
    fun `nie eine Adresse oder ein Port im Stand, Fenster 30 Tage auch fuer Etiketten und Meldungen`() {
        apps[B] = app("App B", seit = t0 - 5 * tag)
        val r = auswerten(
            grundlinie(),
            listOf(
                verbindung(A, "1.1.1.1", 853, t0),
                verbindung(B, "2606:4700:4700::1111", 443, t0),
                verbindung(B, "192.0.2.9", 8443, t0),
            ),
            t0 + min,
        )
        val text = r.stand.toString()
        listOf("1.1.1.1", "2606:4700", "192.0.2.", "8443").forEach { assertFalse(text.contains(it), it) }
        assertTrue(r.meldungen.isNotEmpty())
        val spaeter = Netzverkehr.beschneiden(r.stand, t0 + 31 * tag)
        assertTrue(spaeter.apps.isEmpty())
        assertTrue(spaeter.stapelmarken.isEmpty())
    }

    @Test
    fun `Bilanz und Wochenzeile - nur Zaehler, nur bei Vorkommen`() {
        apps[B] = app("App B", seit = t0 - 5 * tag)
        val r = auswerten(
            grundlinie(),
            (1..6).map { dns(A, "q$it.example", t0 + it) } + verbindung(B, "1.1.1.1", 853, t0) +
                dns(A, "dns.google", t0 + 9),
            t0 + min,
        )
        val b = Netzauswertung.bilanz(r.stand, t0 + min)
        assertEquals(setOf(A, B), b.offen.keys)
        assertEquals(Meldestufe.WARNUNG, b.stufe)
        assertEquals(t0 + Netzauswertung.SPERRE_LERNZEIT_MS - 9 * tag, b.sperreLernBisMs)
        assertEquals(
            "Auffälliger Netzverkehr der letzten 7 Tage (Apps mit neuen Zielen: 1, Apps mit DNS-Umgehung: 2)",
            Netzauswertung.wochenzeile(r.stand, t0 + std),
        )
        assertNull(Netzauswertung.wochenzeile(r.stand, t0 + 8 * tag))
        assertNull(Netzauswertung.wochenzeile(grundlinie(), t0))
        assertNotNull(Netzbefund.ausText("DNS-over-TLS"))
    }

    private companion object {
        const val A = "com.example.a"
        const val B = "com.example.b"
        const val C = "com.example.c"
        const val N = "com.example.neu"
        const val S = "com.example.schlaefer"
        const val VIGIL = "de.ble1st.vigil"
        const val NETWORKSTACK = "android.uid.networkstack:1073"
        val SIG_A = "aa".repeat(32)
    }
}
