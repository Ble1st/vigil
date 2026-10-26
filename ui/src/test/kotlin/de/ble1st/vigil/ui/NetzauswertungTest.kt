package de.ble1st.vigil.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.auswertung.Dohdienst
import de.ble1st.vigil.kern.auswertung.Netzbefund
import de.ble1st.vigil.kern.auswertung.Netzbilanz
import de.ble1st.vigil.kern.auswertung.Netzerkennung
import de.ble1st.vigil.kern.auswertung.Netzmeldemarke
import de.ble1st.vigil.kern.auswertung.Netzverkehrstand
import de.ble1st.vigil.kern.auswertung.Sperrspur
import de.ble1st.vigil.kern.auswertung.Umgehung
import de.ble1st.vigil.kern.auswertung.Umgehungsspur
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.BISHER
import de.ble1st.vigil.kern.ereignis.DIENST
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.MINUTEN
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.waechter.NetzauswertungWaechter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.protokoll.NetzverkehrAppInhalt
import de.ble1st.vigil.ui.protokoll.NetzverkehrInhalt
import de.ble1st.vigil.ui.protokoll.NetzverkehrZustand
import de.ble1st.vigil.ui.protokoll.Netzverkehraktionen
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import de.ble1st.vigil.ui.waechter.Detailfelder
import de.ble1st.vigil.ui.waechter.Netzauswertungsanzeige
import de.ble1st.vigil.ui.waechter.Netzauswertungslage
import de.ble1st.vigil.ui.waechter.Reaktionenlogik
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import de.ble1st.vigil.ui.waechter.Waechterwege
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.util.Locale

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

private fun ressourcen(sprache: Locale): Resources =
    Kontext.createConfigurationContext(Configuration(Kontext.resources.configuration).apply { setLocale(sprache) })
        .resources

private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

private const val TRACKER = "tracker.example.com"

/** Deutsche Wörter der Texte dieses Wächters (zusätzlich zu Umlauten und Allerweltswörtern). */
private val DEUTSCH = Regex(
    "[äöüßÄÖÜ]|\\b(Netz\\w*|Verkehr\\w*|Verbindung\\w*|Ziel\\w*|Domains?n?|Grundlinie|Lern\\w*|Sperr\\w*|" +
        "gesperrt\\w*|Stapel|Befund\\w*|vertraut\\w*|Dienst\\w*|unbekannt\\w*|bekannt\\w*|Anfrage\\w*|" +
        "Auswertung|inaktiv|aus|ein|" +
        "eine|keine|kein|nicht|und|oder|mit|ohne|bei|nur|im|in der|seit|bis|zuletzt|gemeldet|Hinweis|Warnung|" +
        "Gefahr|Tage?|Stunden|letzte\\w*|offen\\w*|Apps? mit)\\b",
)

private fun pruefeAlle(paare: Collection<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }.map { "„${it.second}“ ⇐ „${it.first}“" }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

private const val T = M4Beispiele.T
private const val MIN = 60_000L
private const val STD = 60 * MIN
private const val TAG = 24 * STD
private const val MESSENGER = "com.example.messenger"
private const val FIREFOX = "org.mozilla.firefox"
private const val SICHERUNG = "com.example.sicherung"

/** Zwei Apps mit offenen Befunden (Warnung bei Sperre; DoH-Hinweis und neue Ziele), eine vertraut. */
private val bilanz = Netzbilanz(
    grundlinieMs = T - 8 * TAG,
    vonHand = true,
    automatischAbMs = null,
    letzterLaufMs = T - 20 * MIN,
    auswertungBeginnMs = T - 3 * TAG,
    sperreLernBisMs = T + 4 * TAG,
    apps = 23,
    offen = sortedMapOf(
        MESSENGER to mapOf(
            Netzerkennung.BEI_SPERRE to Netzmeldemarke(T - 2 * STD, Meldestufe.WARNUNG, Netzbefund.SPERRE_ANSTIEG, 48),
        ),
        FIREFOX to mapOf(
            Netzerkennung.DNS_UMGEHUNG to Netzmeldemarke(T - 5 * STD, Meldestufe.HINWEIS, Netzbefund.DOH_NAME, 3),
            Netzerkennung.NEUE_ZIELE to Netzmeldemarke(T - 26 * STD, Meldestufe.HINWEIS, Netzbefund.NEUE_ZIELE, 7),
        ),
    ),
    vertraut = sortedMapOf(SICHERUNG to setOf(Netzerkennung.BEI_SPERRE, Netzerkennung.NEUE_ZIELE)),
)

private val namen = mapOf(MESSENGER to "Messenger", FIREFOX to "Firefox", SICHERUNG to "Sicherung")

private fun lage(imSoll: Boolean? = true, aufzeichnen: Boolean = true, b: Netzbilanz? = bilanz) =
    Netzauswertungslage(imSoll, aufzeichnen, b, namen, T)

private fun zustand(l: Netzauswertungslage?) =
    WaechterZustand(M4Beispiele.waechter.copy(netz = l), gelesen = true, zeilen = emptyList())

/** Jede Meldungsform: jeder Befund, bei der DNS-Umgehung jeder Dienst, mit und ohne Zähler. */
private fun meldungen(): List<Ereignis> = Netzbefund.entries.flatMap { b ->
    val dienste = if (b.erkennung == Netzerkennung.DNS_UMGEHUNG) Dohdienst.entries else listOf(null)
    dienste.flatMap { d ->
        listOf(true, false).map { voll ->
            val n = mapOf(PAKET to MESSENGER, NAME to "Messenger", BEFUND to b.text, "anzahl" to "12") +
                (if (voll) mapOf(BISHER to "3", MINUTEN to "65") else emptyMap()) +
                (d?.let { mapOf(DIENST to it.text) } ?: emptyMap())
            Ereignis(b.erkennung.art, T, 1, Waechter.NETZ_AUSWERTUNG.titel, n, b.stufe)
        }
    }
}

/** Seite Netzverkehr mit Markierungen: Firefox mit DoH-Etikett, Sperrzählern, einer Domain erstmals bei Sperre. */
private fun netzstand(): Netzverkehrstand {
    val s = Auswerterbeispiele.netzstand()
    val ff = s.apps.getValue(Auswerterbeispiele.BROWSER)
    val j = Auswerterbeispiele.JETZT
    val markiert = ff.copy(
        domains = ff.domains + (TRACKER to ff.domains.getValue(TRACKER).copy(erstmalsGesperrt = true)),
        umgehung = mapOf(
            Umgehung(Netzbefund.DOH_NAME, Dohdienst.CLOUDFLARE) to
                Umgehungsspur(j - 3 * STD, j - STD, 4, gemeldet = true),
        ),
        sperre = Sperrspur(hoechstens = 4, phaseMs = j - 5 * STD, phaseAnzahl = 12, phaseBisMs = j - 4 * STD),
        meldungen = mapOf(
            Netzerkennung.DNS_UMGEHUNG to Netzmeldemarke(j - STD, Meldestufe.HINWEIS, Netzbefund.DOH_NAME, 4),
        ),
        vertraut = setOf(Netzerkennung.NEUE_ZIELE),
    )
    return s.copy(apps = s.apps + (Auswerterbeispiele.BROWSER to markiert), auswertungBeginnMs = j - 3 * TAG)
}

/** F-Netzprotokoll-Auswertung (1.1.0): Detailseite und Netzverkehr hell/dunkel (Roborazzi), Zustand, Knöpfe, Wege. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h3200dp-mdpi")
class NetzauswertungBilderTest {
    @get:Rule
    val regel = createComposeRule()

    private val zone: ZoneId = ZoneId.of("Europe/Berlin")

    private fun bild(name: String, inhalt: @Composable () -> Unit) {
        var dunkel by mutableStateOf(false)
        regel.setContent { VigilTheme(dunkel = dunkel) { inhalt() } }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            regel.onRoot().captureRoboImage("src/test/screenshots/${name}_${if (d) "dunkel" else "hell"}.png")
        }
    }

    @Test fun netzauswertungDetail() = bild("waechter_netzauswertung") {
        WaechterDetailInhalt(zustand(lage()), Waechter.NETZ_AUSWERTUNG.name, {}, {}, {})
    }

    @Test fun netzauswertungInaktiv() = bild("waechter_netzauswertung_aus") {
        WaechterDetailInhalt(zustand(lage(imSoll = false, b = null)), Waechter.NETZ_AUSWERTUNG.name, {}, {}, {})
    }

    @Test fun netzverkehrMitBefunden() = bild("netzverkehr_befunde") {
        val l = Auswerterbeispiele.netzlage().copy(stand = netzstand())
        NetzverkehrInhalt(NetzverkehrZustand(l, gelesen = true), {}, Netzverkehraktionen(), zone)
    }

    @Test fun netzverkehrAppMitBefunden() = bild("netzverkehr_app_befunde") {
        val l = Auswerterbeispiele.netzlage().copy(stand = netzstand())
        NetzverkehrAppInhalt(NetzverkehrZustand(l, gelesen = true), Auswerterbeispiele.BROWSER, {}, {}, zone)
    }

    @Test
    fun `Knoepfe - vertrauen je App mit offenem Befund, Wege zu Netzverkehr, Apps, Privatem DNS und Richtlinie`() {
        val bestaetigt = mutableListOf<Pair<Waechter, String>>()
        val wege = mutableListOf<String>()
        var l by mutableStateOf(lage())
        regel.setContent {
            VigilTheme(dunkel = false) {
                WaechterDetailInhalt(
                    zustand(l), Waechter.NETZ_AUSWERTUNG.name, {}, {}, {},
                    Waechterwege({ wege += "netzverkehr" }, { wege += it }, { wege += "apps" }),
                ) { w, k -> bestaetigt += w to k }
            }
        }
        listOf("na_stand", "na_offen", "na_vertraut", "na_tun", "na_grenzen").forEach {
            regel.onNodeWithTag(it).performScrollTo()
        }
        regel.onNodeWithTag("na_vertrauen_$FIREFOX").performScrollTo().performClick()
        assertEquals(listOf(Waechter.NETZ_AUSWERTUNG to FIREFOX), bestaetigt)
        assertTrue(
            regel.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, "na_vertrauen_$SICHERUNG"))
                .fetchSemanticsNodes().isEmpty(),
        )
        listOf("na_zu_netzverkehr", "na_zu_apps", "na_zu_dns").forEach {
            regel.onNodeWithTag(it).performScrollTo().performClick()
        }
        regel.runOnIdle { l = lage(imSoll = false) }
        regel.onNodeWithTag("na_zu_richtlinie").performScrollTo().performClick()
        regel.runOnIdle { l = lage(aufzeichnen = false) }
        regel.onNodeWithTag("na_zu_schalter").performScrollTo().performClick()
        assertEquals(listOf("netzverkehr", "apps", "private_dns_enforced", "network_logging", "netzverkehr"), wege)
    }

    @Test
    fun `Zustand - inaktiv und Lernphase Hinweis, Warnung bei offener Warnung, Hinweise, sonst in Ordnung`() {
        val z = zustand(lage()).zustand(Waechter.NETZ_AUSWERTUNG)
        assertEquals(StatusStufe.WARNUNG, z.stufe)
        assertEquals(2, z.zahl)
        assertEquals(R.string.w_zustand_na_aus_soll, Netzauswertungsanzeige.zustand(lage(imSoll = false)).text)
        val aufzeichnenAus = Netzauswertungsanzeige.zustand(lage(aufzeichnen = false))
        assertEquals(R.string.w_zustand_na_aus_aufzeichnen, aufzeichnenAus.text)
        assertEquals(StatusStufe.HINWEIS, Netzauswertungsanzeige.zustand(lage(imSoll = false)).stufe)
        val lernt = bilanz.copy(grundlinieMs = null, offen = sortedMapOf())
        assertEquals(R.string.w_zustand_na_lernt, Netzauswertungsanzeige.zustand(lage(b = lernt)).text)
        // O-3 (1.1.5): DoT meldet auch in der Lernphase – eine offene Warnung geht dann vor „lernt“.
        val lerntMitWarnung = Netzauswertungsanzeige.zustand(lage(b = bilanz.copy(grundlinieMs = null)))
        assertEquals(StatusStufe.WARNUNG, lerntMitWarnung.stufe)
        assertEquals(R.plurals.w_zustand_na_auffaellig, lerntMitWarnung.text)
        val hinweise = bilanz.copy(offen = sortedMapOf(FIREFOX to bilanz.offen.getValue(FIREFOX)))
        assertEquals(StatusStufe.HINWEIS, Netzauswertungsanzeige.zustand(lage(b = hinweise)).stufe)
        val ruhig = bilanz.copy(offen = sortedMapOf())
        assertEquals(StatusStufe.OK, Netzauswertungsanzeige.zustand(lage(b = ruhig)).stufe)
        assertEquals(StatusStufe.HINWEIS, Netzauswertungsanzeige.zustand(null).stufe)
        assertEquals(StatusStufe.HINWEIS, Netzauswertungsanzeige.zustand(lage(imSoll = null)).stufe)
        listOf(
            de.ble1st.vigil.kern.ereignis.Ereignisart.NETZ_NEUE_ZIELE,
            de.ble1st.vigil.kern.ereignis.Ereignisart.NETZ_BEI_SPERRE,
            de.ble1st.vigil.kern.ereignis.Ereignisart.NETZ_DNS_UMGEHUNG,
        ).forEach { a ->
            assertTrue(a in Reaktionenlogik.SCHADSOFTWARE)
            assertTrue(de.ble1st.vigil.kern.reaktion.Aktion.PAKETE_PAUSIEREN in Reaktionenlogik.angebot(a))
        }
    }
}

/**
 * F-Netzprotokoll-Auswertung (1.1.0), englische Oberfläche: Detailseite, Netzverkehr mit Markierungen, Meldungen
 * (Benachrichtigung, Meldungsdetail), Zustandszeilen, Ausfälle und Wochenbericht ohne deutsche Reste; deutsch wörtlich
 * die Kern-Texte.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class NetzauswertungEnglischTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun texte(inhalt: @Composable () -> Unit): List<String> {
        regel.setContent { VigilTheme(dunkel = false) { inhalt() } }
        regel.waitForIdle()
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    /**
     * **O-3 (Feature-Test 5, 1.1.5):** in der Lernphase sagt die Seite, was schon meldet (DoT) und was erst nach der
     * Grundlinie; eine offene DoT-Warnung geht im Zustand vor „lernt“.
     */
    @Test
    fun `Detailseite Lernphase - DoT meldet schon, DoH und neue Ziele erst nach der Grundlinie`() {
        val lernt = bilanz.copy(grundlinieMs = null, vonHand = false, automatischAbMs = T + 6 * TAG)
        val t = texte { WaechterDetailInhalt(zustand(lage(b = lernt)), Waechter.NETZ_AUSWERTUNG.name, {}, {}, {}) }
        pruefeAlle(t.filterNot { it in namen.values || it in namen.keys }.map { it to it })
        assertTrue(t.toString(), t.any { it.startsWith("Learning phase – baseline automatically from ") })
        assertTrue(
            t.toString(),
            "During the learning phase only “DNS over TLS” reports – a DNS connection of its own to port 853 is " +
                "never the system resolver. DoH services, new destinations and traffic while locked report only " +
                "after the baseline; DoH only for what first appears after it (at the earliest 24 hours after the " +
                "analysis started)." in t,
        )
        assertTrue(t.toString(), "State: 2 apps with findings (7 days)" in t)
    }

    @Test
    fun `Detailseite - alles englisch, Stand, Befunde, Vertrauen, Grenzen`() {
        val t = texte { WaechterDetailInhalt(zustand(lage()), Waechter.NETZ_AUSWERTUNG.name, {}, {}, {}) }
        pruefeAlle(t.filterNot { it in namen.values || it in namen.keys }.map { it to it })
        assertTrue(t.toString(), "Network log analysis" in t)
        assertTrue(t.toString(), "State: 2 apps with findings (7 days)" in t)
        assertTrue(t.toString(), t.any { it.startsWith("Baseline since ") && it.endsWith("(set with PIN)") })
        assertTrue(t.toString(), t.any { it.startsWith("“Traffic while locked” is still learning until ") })
        assertTrue(t.toString(), "23 apps observed" in t)
        assertTrue(t.toString(), "Open findings (7 days)" in t)
        assertTrue(
            t.toString(),
            t.any { it.startsWith("much more traffic while locked · ") && it.endsWith(" · warning · 48×") },
        )
        assertTrue(t.toString(), t.any { it.startsWith("known DoH service · ") && it.endsWith(" · notice · 3×") })
        assertTrue(t.toString(), "Trust this app (with PIN)" in t)
        assertTrue(
            t.toString(),
            "Sicherung – Traffic while locked · New destinations" in t ||
                "Sicherung – New destinations · Traffic while locked" in t,
        )
        assertTrue(t.toString(), "Open network traffic (domains per app)" in t && "Set up private DNS" in t)
        val grenzen = "Only DNS queries via the system resolver and TCP connections"
        assertTrue(t.toString(), t.any { it.startsWith(grenzen) })
    }

    @Test
    fun `Detailseite inaktiv - englisch mit Weg zur Richtlinie`() {
        val aus = texte {
            WaechterDetailInhalt(zustand(lage(imSoll = false, b = null)), Waechter.NETZ_AUSWERTUNG.name, {}, {}, {})
        }
        pruefeAlle(aus.map { it to it })
        assertTrue(aus.toString(), "State: inactive – network log off (Expert)" in aus)
        assertTrue(aus.toString(), "Switch on the network log (Expert)" in aus)
    }

    @Test
    fun `Netzverkehr - Markierung je App englisch`() {
        val l = Auswerterbeispiele.netzlage().copy(stand = netzstand())
        val liste = texte { NetzverkehrInhalt(NetzverkehrZustand(l, gelesen = true), {}, Netzverkehraktionen()) }
        assertTrue(liste.toString(), liste.any { "Unusual: DNS bypass" in it })
    }

    @Test
    fun `Netzverkehr einer App - Etiketten, Sperrzaehler, Vertrauen und Markierung erstmals bei Sperre englisch`() {
        val l = Auswerterbeispiele.netzlage().copy(stand = netzstand())
        val app = texte {
            NetzverkehrAppInhalt(NetzverkehrZustand(l, gelesen = true), Auswerterbeispiele.BROWSER, {}, {})
        }
        assertTrue(app.toString(), "first seen while locked" in app)
        assertTrue(
            app.toString(),
            app.any { it.startsWith("known DoH service · Cloudflare · last ") && it.endsWith(" · 4×") },
        )
        assertTrue(app.toString(), "reported" in app)
        assertTrue(app.toString(), "At most 4 in one lock phase (learning), last 12." in app)
        assertTrue(app.toString(), "Trusted: New destinations" in app)
    }

    @Test
    fun `Meldung - jede Form englisch in Benachrichtigung und Meldungsdetail, deutsch woertlich`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val paare = meldungen().flatMap { e ->
            val m = Benachrichtigungstexte.meldung(en, e)
            assertEquals(Meldetexte.fuer(e), Benachrichtigungstexte.meldung(de, e))
            assertEquals("$e", Meldetexte.fuer(e).text, Meldetextlokal.text(e, { r, a -> de.getString(r, *a) }) { it })
            assertEquals(Meldetexte.fuer(e).wasTun, de.getString(Meldetextlokal.wasTun(e)))
            (listOfNotNull(m.titel, m.text, m.wasTun) + Detailfelder.zeilen(e, en, ::englisch))
                .map { e.nutzlast.toString() to it }
        }
        pruefeAlle(paare.filterNot { "Messenger" == it.second })
        val dot = meldungen().first {
            it.nutzlast[BEFUND] == Netzbefund.DOT.text && it.nutzlast[DIENST] == "Cloudflare"
        }
        val m = Benachrichtigungstexte.meldung(en, dot)
        assertEquals("DNS bypassing the system resolver", m.titel)
        assertEquals(
            "Own encrypted DNS connection by “Messenger” (DNS over TLS, Cloudflare, in the batch: 12) – " +
                "bypassing the system resolver and private DNS.",
            m.text,
        )
        val z = Detailfelder.zeilen(dot, en, ::englisch)
        assertTrue(z.toString(), "Service: Cloudflare" in z && "Comparison value (baseline): 3" in z)
        val unbekannt = meldungen().first { it.nutzlast[DIENST] == Dohdienst.UNBEKANNT.text }
        val zeilen = Detailfelder.zeilen(unbekannt, en, ::englisch)
        assertTrue(zeilen.toString(), "Service: unknown service" in zeilen)
    }

    @Test
    fun `Zustandszeilen, Ausfaelle, Vertrauen und Wochenbericht englisch, deutsch woertlich`() {
        val q = Waechter.NETZ_AUSWERTUNG.titel
        val zeilen = listOf(
            NetzauswertungWaechter.INAKTIV_SOLL, NetzauswertungWaechter.INAKTIV_AUFZEICHNEN,
            NetzauswertungWaechter.LERNPHASE, NetzauswertungWaechter.KEINE, "Offene Befunde: 2 ($FIREFOX, $MESSENGER)",
            "Netzprotokoll-Einstellung nicht lesbar", "Netzverkehr nicht lesbar", "Netzverkehr nicht schreibbar",
            "Netzverkehr der App vertraut (mit PIN): $FIREFOX",
            "Netzverkehr der App vertraut (Debug, ohne PIN): $FIREFOX",
            "Auffälliger Netzverkehr der letzten 7 Tage (Apps mit neuen Zielen: 2, Apps mit Verkehr bei Sperre: 1, " +
                "Apps mit DNS-Umgehung: 1, Apps mit vielen Verbindungen ohne DNS-Namen: 1)",
            "Auffälliger Netzverkehr der letzten 7 Tage (Apps mit DNS-Umgehung: 1)",
        )
        val bericht = zeilen.flatMap { listOf("$q (Zustand): $it", "Zustand – $q: $it", "Ausfall offen – $q: $it") }
        pruefeAlle(zeilen.map { it to englisch(it) } + bericht.map { it to Berichttexte.zeile(it, ::englisch) })
        assertEquals("Analysis inactive – network log off (Expert)", englisch(NetzauswertungWaechter.INAKTIV_SOLL))
        assertEquals(
            "Unusual network traffic in the last 7 days (Apps with DNS bypass: 1)",
            englisch("Auffälliger Netzverkehr der letzten 7 Tage (Apps mit DNS-Umgehung: 1)"),
        )
        assertEquals(
            "Network traffic of the app trusted (with PIN): $FIREFOX",
            englisch("Netzverkehr der App vertraut (mit PIN): $FIREFOX"),
        )
        bericht.forEach { assertEquals(it, Berichttexte.zeile(it) { t -> t }) }
    }
}
