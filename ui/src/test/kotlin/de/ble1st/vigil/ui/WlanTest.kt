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
import androidx.compose.ui.test.assertHasClickAction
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
import de.ble1st.vigil.kern.ereignis.ANMELDESEITE
import de.ble1st.vigil.kern.ereignis.BAND
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.FRUEHER
import de.ble1st.vigil.kern.ereignis.GESPERRT
import de.ble1st.vigil.kern.ereignis.MINDESTSICHERHEIT
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NETZ
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import de.ble1st.vigil.kern.ereignis.WLANSTANDARD
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlanband
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.kern.waechter.Wlanohnemeldung
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlansitzung
import de.ble1st.vigil.kern.waechter.Wlanstand
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.kern.waechter.Wlanvertrauen
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import de.ble1st.vigil.ui.waechter.Detailfelder
import de.ble1st.vigil.ui.waechter.Reaktionenlogik
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import de.ble1st.vigil.ui.waechter.Wlananzeige
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

private fun ressourcen(sprache: Locale): Resources =
    Kontext.createConfigurationContext(Configuration(Kontext.resources.configuration).apply { setLocale(sprache) })
        .resources

private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

/** Deutsche Wörter der Texte dieses Wächters (zusätzlich zu Umlauten und Allerweltswörtern). */
private val DEUTSCH = Regex(
    "[äöüßÄÖÜ]|\\b(WLAN\\w*|offen\\w*|unsicher\\w*|gesichert\\w*|Zwilling\\w*|Herabstufung|herabgestuft|" +
        "verbunden|Verbindung\\w*|Netz\\w*|Sicherheit\\w*|gesperrt\\w*|entsperrt\\w*|Gerät\\w*|Anmeldeseite|" +
        "Richtlinie\\w*|wirksam|gemeldet|protokolliert|vertraut\\w*|Grundlinie|gesetzt|Lage|unbekannt|zuvor|" +
        "jetzt|Tage\\w*|letzten|lesbar|Prüfwert|Standortrecht|Hinweis|Warnung|Gefahr|keine|kein|nicht|und|oder|" +
        "mit|ohne|bei|nur|im|ja|nein|aus|der|die|das|ein|eine)\\b",
)

private fun pruefeAlle(paare: Collection<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }.map { "„${it.second}“ ⇐ „${it.first}“" }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

private const val T = M4Beispiele.T
private const val STUNDE = 3_600_000L
private const val NETZSCHLUESSEL = "a1b2c3d4e5f60718"

/** Eine offene Sitzung (gemeldet), eine aus der Grundlinie, vier beendete, wie der Bewerter sie schreibt. */
private val sitzungen = listOf(
    Wlansitzung(
        "7-101", Wlansicherheit.OFFEN, T - 300_000L, 300, null, Wlanband.GHZ_2, Wlanstandard.N, true, true, false,
        stufe = Meldestufe.WARNUNG, boot = 7,
    ),
    Wlansitzung(
        "7-100", Wlansicherheit.OFFEN, T - 24 * STUNDE, 86_400, null, Wlanband.GHZ_2, Wlanstandard.N, false,
        grund = Wlanohnemeldung.GRUNDLINIE, boot = 7,
    ),
    Wlansitzung(
        "7-90", Wlansicherheit.OWE, T - 2 * STUNDE, 754, NETZSCHLUESSEL, Wlanband.GHZ_5, Wlanstandard.AX, true,
        false, true, Wlanbefund.ZWILLING, Wlansicherheit.SAE, Meldestufe.GEFAHR, offen = false, boot = 7,
    ),
    Wlansitzung(
        "6-80", Wlansicherheit.PSK, T - 30 * STUNDE, 3_725, "0f0f0f0f0f0f0f0f", Wlanband.GHZ_6, Wlanstandard.BE,
        false, befund = Wlanbefund.HERABSTUFUNG, frueher = Wlansicherheit.SAE, stufe = Meldestufe.WARNUNG,
        offen = false, boot = 6,
    ),
    Wlansitzung(
        "6-70", Wlansicherheit.WEP, T - 50 * STUNDE, 61, null, null, Wlanstandard.ALT, null, stufe = Meldestufe.WARNUNG,
        offen = false, boot = 6,
    ),
    Wlansitzung(
        "6-60", Wlansicherheit.OFFEN, T - 70 * STUNDE, 40, null, Wlanband.GHZ_2, null, false,
        grund = Wlanohnemeldung.SCHON_GEMELDET, offen = false, boot = 6,
    ),
)
private val vertraut = mapOf("5555555555555555-o" to Wlanvertrauen(Wlansicherheit.OFFEN, T))
private val stand = Wlanstand(
    Wlansicherheit.OFFEN, Wlanband.GHZ_2, Wlanstandard.N, true, false, T - 300_000L, false, false, true,
)

private fun grundlinie(
    s: List<Wlansitzung> = sitzungen,
    v: Map<String, Wlanvertrauen> = vertraut,
    st: Wlanstand? = stand,
): Grundlinie {
    val namen = s.associate { (if (it.offen) WlanWaechter.OFFEN + it.id else it.listenschluessel) to it.text } +
        v.map { (k, m) -> WlanWaechter.VERTRAUT + k to m.text } +
        (st?.let { mapOf(WlanWaechter.STAND to it.text) } ?: emptyMap())
    return Grundlinie(namen.keys, emptySet(), namen, gesetztWandMs = T - 240 * STUNDE)
}

private fun zustand(g: Grundlinie?) = WaechterZustand(
    M4Beispiele.waechter.copy(
        grundlinien = Grundlinien(g?.let { mapOf(Waechter.WLAN_SICHERHEIT.name to it) } ?: emptyMap()),
    ),
    gelesen = true,
    zeilen = emptyList(),
)

/** Jede Meldungsform: unsicher (Art × gesperrt × Richtlinie × Anmeldeseite) und Zwilling/Herabstufung. */
private fun meldungen(): List<Ereignis> {
    val w = listOf(true, false, null)
    val q = Waechter.WLAN_SICHERHEIT.titel
    val unsicher = (Wlansicherheit.entries.filter { it.meldbar } + Wlansicherheit.UNBEKANNT).flatMap { s ->
        w.flatMap { g ->
            w.flatMap { m ->
                w.map { a ->
                    val n = mapOf(
                        SICHERHEIT to s.text, GESPERRT to SensorWaechter.wert(g),
                        MINDESTSICHERHEIT to SensorWaechter.wert(m),
                        BAND to Wlanband.GHZ_5.text, WLANSTANDARD to Wlanstandard.AX.text,
                    ) + (a?.let { mapOf(ANMELDESEITE to SensorWaechter.wert(it)) } ?: emptyMap())
                    Ereignis(Ereignisart.WLAN_UNSICHER, T, 1, q, n, Meldestufe.WARNUNG)
                }
            }
        }
    }
    val zwilling = Wlanbefund.entries.flatMap { b ->
        w.map { g ->
            val s = if (b == Wlanbefund.ZWILLING) Wlansicherheit.OFFEN else Wlansicherheit.PSK
            val n = mapOf(
                BEFUND to b.text, SICHERHEIT to s.text, FRUEHER to Wlansicherheit.SAE.text,
                GESPERRT to SensorWaechter.wert(g), MINDESTSICHERHEIT to SensorWaechter.wert(g),
                ANMELDESEITE to SensorWaechter.wert(g), NETZ to NETZSCHLUESSEL,
            )
            Ereignis(Ereignisart.WLAN_ZWILLING, T, 1, q, n, Meldestufe.GEFAHR)
        }
    }
    return unsicher + zwilling
}

/** Jede Zustandszeile, Ausfall und Wochenbericht-Zeile, wie der Wächter sie schreibt. */
private fun zeilen(): List<String> = listOf(
    WlanWaechter.grundlinientext(null),
    WlanWaechter.grundlinientext(stand),
    WlanWaechter.grundlinientext(Wlanstand(Wlansicherheit.EAP_192)),
    "als WLAN vertraut (mit PIN): Netz ‹$NETZSCHLUESSEL› (offen)",
    "als WLAN vertraut (Debug, ohne PIN): Netz ‹$NETZSCHLUESSEL› (WPA/WPA2-Personal)",
    "WLAN-Verbindungen nicht lesbar", "Grundlinie nicht lesbar", "Grundlinie nicht schreibbar",
) + Wlansicherheit.entries.map { WlanWaechter.grundlinientext(Wlanstand(it)) } +
    listOfNotNull(WlanWaechter.wochenzeile(grundlinie(), T))

/** F-WLAN-Wächter (1.1.0): Detailseite hell/dunkel (Roborazzi), Zustand, Knöpfe, Vertrauen, Reaktionen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h3600dp-mdpi")
class WlanBilderTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun wlanDetail() {
        var dunkel by mutableStateOf(false)
        regel.setContent {
            VigilTheme(dunkel = dunkel) {
                WaechterDetailInhalt(zustand(grundlinie()), Waechter.WLAN_SICHERHEIT.name, {}, {}, {})
            }
        }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            val name = "waechter_wlan_${if (d) "dunkel" else "hell"}"
            regel.onRoot().captureRoboImage("src/test/screenshots/$name.png")
        }
    }

    @Test
    fun `Abschnitte, Knopf und Vertrauen nur mit Netzschluessel`() {
        val bestaetigt = mutableListOf<Pair<Waechter, String>>()
        regel.setContent {
            VigilTheme(dunkel = false) {
                WaechterDetailInhalt(
                    zustand(grundlinie()), Waechter.WLAN_SICHERHEIT.name, {}, {}, {},
                ) { w, k -> bestaetigt += w to k }
            }
        }
        listOf("wl_jetzt", "wl_regeln", "wl_gesp", "wl_vertraut", "wl_liste", "wl_tun", "wl_grenzen").forEach {
            regel.onNodeWithTag(it).performScrollTo()
        }
        regel.onNodeWithTag("wl_einstellungen").performScrollTo().assertHasClickAction()
        regel.onNodeWithTag("wl_vertrauen_7-90").performScrollTo().performClick()
        assertEquals(listOf(Waechter.WLAN_SICHERHEIT to "$NETZSCHLUESSEL-e"), bestaetigt)
        // Ohne Netzschlüssel (die gemeldete offene Verbindung) und ohne Meldung gibt es keinen Knopf.
        listOf("wl_vertrauen_7-101", "wl_vertrauen_6-60", "wl_vertrauen_6-70").forEach { tag ->
            assertTrue(
                tag,
                regel.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, tag)).fetchSemanticsNodes()
                    .isEmpty(),
            )
        }
    }

    @Test
    fun `Zustand - gemeldet WARNUNG, nur verbunden HINWEIS, sonst OK, ohne Grundlinie HINWEIS`() {
        val z = zustand(grundlinie()).zustand(Waechter.WLAN_SICHERHEIT)
        assertEquals(StatusStufe.WARNUNG, z.stufe)
        assertEquals(4, z.zahl)
        val nurVerbunden = grundlinie(s = emptyList())
        assertEquals(StatusStufe.HINWEIS, Wlananzeige.zustand(nurVerbunden).stufe)
        val gesichert = grundlinie(s = emptyList(), st = Wlanstand(Wlansicherheit.SAE))
        assertEquals(StatusStufe.OK, Wlananzeige.zustand(gesichert).stufe)
        assertEquals(StatusStufe.OK, Wlananzeige.zustand(grundlinie(s = emptyList(), st = null)).stufe)
        assertEquals(StatusStufe.HINWEIS, Wlananzeige.zustand(null).stufe)
    }

    @Test
    fun `Reaktionen - nur Grundmenge, Standard Melden, beide WLAN-Richtlinien und WLAN aus waehlbar`() {
        listOf(Ereignisart.WLAN_UNSICHER, Ereignisart.WLAN_ZWILLING).forEach { a ->
            assertEquals(Reaktionstabelle.GRUNDMENGE, Reaktionstabelle.erlaubt(a))
            assertEquals(setOf(Reaktion(Aktion.MELDEN)), Reaktionstabelle.standard(a))
            assertTrue(Reaktionenlogik.richtlinieMoeglich(a))
            listOf("wifi_min_security", "add_wifi_config_locked").forEach { id ->
                val r = Reaktion(Aktion.RICHTLINIE_EIN, KatalogId(id))
                val gewaehlt = Reaktionenlogik.umschalten(a, Reaktionstabelle.standard(a), r)
                assertEquals(setOf(Reaktion(Aktion.MELDEN), r), gewaehlt)
            }
            assertTrue(Aktion.WLAN_AUS in Reaktionenlogik.angebot(a))
            assertTrue(Aktion.PAKETE_PAUSIEREN !in Reaktionenlogik.angebot(a))
            assertTrue(a in Reaktionenlogik.SCHADSOFTWARE)
        }
    }
}

/**
 * F-WLAN-Wächter (1.1.0), englische Oberfläche: Detailseite, Meldung (Benachrichtigung, Meldungsdetail),
 * Zustandszeilen, Ausfälle und Wochenbericht ohne deutsche Reste; deutsch wörtlich die Kern-Texte; Prüfwerte bleiben.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class WlanEnglischTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun texte(inhalt: @Composable () -> Unit): List<String> {
        regel.setContent { VigilTheme(dunkel = false) { inhalt() } }
        regel.waitForIdle()
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    @Test
    fun `Detailseite - alles englisch, Verbindung, Richtlinien, Grenzen sichtbar`() {
        val t = texte { WaechterDetailInhalt(zustand(grundlinie()), Waechter.WLAN_SICHERHEIT.name, {}, {}, {}) }
        pruefeAlle(t.map { it to it })
        assertTrue(t.toString(), "Wi-Fi security" in t)
        assertTrue(t.toString(), "State: 4 insecure Wi-Fi connections reported (30 days)" in t)
        assertTrue(t.toString(), "Security: open" in t && "2.4 GHz · Wi-Fi 4 (802.11n)" in t)
        assertTrue(t.toString(), "Internet checked: yes · Sign-in page: no" in t)
        assertTrue(t.toString(), t.any { it.startsWith("Network name: not readable") })
        assertTrue(t.toString(), "“Only secured Wi-Fi networks” set and effective: off" in t)
        assertTrue(t.toString(), "“No new Wi-Fi networks” set and effective: on" in t)
        assertTrue(t.toString(), t.any { it.startsWith("Not readable: Android hands out the list of saved networks") })
        assertTrue(t.toString(), "Network ‹5555555555555555› · open" in t)
        assertTrue(t.toString(), t.any { it.endsWith(" · open · 5 min · connected") })
        assertTrue(t.toString(), "while locked · with sign-in page · reported as warning" in t)
        val zwilling = "while locked · “Only secured Wi-Fi networks” effective · twin of a network with " +
            "WPA3-Personal · reported as danger"
        assertTrue(t.toString(), zwilling in t)
        assertTrue(t.toString(), "while unlocked · downgraded from WPA3-Personal · reported as warning" in t)
        assertTrue(t.toString(), "lock state unknown · reported as warning" in t)
        assertTrue(t.toString(), "while unlocked · already reported in the last 24 h" in t)
        assertTrue(t.toString(), "Network ‹$NETZSCHLUESSEL›" in t && "6 GHz · Wi-Fi 7 (802.11be)" in t)
        assertTrue(t.toString(), "Trust this network (with PIN)" in t)
        assertTrue(t.toString(), "Open Wi-Fi settings (disconnect, forget)" in t)
        assertTrue(
            t.toString(),
            t.any { it.startsWith("Without location permission (“Check network names” off) Android hands out") },
        )
        assertTrue(t.toString(), t.any { "Only secured Wi-Fi networks" in it && "On-the-Go add-on" in it })
        // Die Grundlinien-Sitzung erscheint nicht in der Liste.
        assertTrue(t.toString(), t.none { "already present at the baseline" in it })
    }

    @Test
    fun `Detailseite ohne Verbindung und ohne Vertrauen`() {
        val t = texte {
            WaechterDetailInhalt(
                zustand(grundlinie(emptyList(), emptyMap(), Wlanstand())), Waechter.WLAN_SICHERHEIT.name, {}, {}, {},
            )
        }
        pruefeAlle(t.map { it to it })
        assertTrue(t.toString(), "No Wi-Fi connection." in t)
        assertTrue(t.toString(), "State: no reported insecure connection (30 days)" in t)
        assertTrue(t.toString(), t.any { it.startsWith("Without network names Vigil cannot trust any network.") })
        assertTrue(t.toString(), "No insecure connections stored (entries are kept for 30 days)." in t)
        assertTrue(t.toString(), "“Only secured Wi-Fi networks” set and effective: not readable" in t)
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
            assertNull(m.detail)
            (listOfNotNull(m.titel, m.text, m.wasTun) + Detailfelder.zeilen(e, en, ::englisch))
                .map { e.nutzlast.toString() to it }
        }
        pruefeAlle(paare)
        val e = meldungen().first {
            it.art == Ereignisart.WLAN_UNSICHER && it.nutzlast[SICHERHEIT] == "offen" &&
                it.nutzlast[GESPERRT] == "ja" && it.nutzlast[MINDESTSICHERHEIT] == "ja" &&
                it.nutzlast[ANMELDESEITE] == "ja"
        }
        val m = Benachrichtigungstexte.meldung(en, e)
        assertEquals("Insecure Wi-Fi connected", m.titel)
        assertEquals(
            "The device connected to an open Wi-Fi network without encryption – while the device was locked, so " +
                "without your doing. Without encryption, anyone nearby can read along, and whoever runs the network " +
                "or imitates it under the same name (“evil twin”) can fake pages. The network asks for a sign-in " +
                "page – do not enter passwords there that you use elsewhere. “Only secured Wi-Fi networks” is " +
                "switched on and effective – Android should not have allowed this connection.",
            m.text,
        )
        val z = Detailfelder.zeilen(e, en, ::englisch)
        assertTrue(z.toString(), "Security: open" in z && "Device locked: yes" in z)
        assertTrue(z.toString(), "Frequency band: 5 GHz" in z && "Wi-Fi standard: Wi-Fi 6 (802.11ax)" in z)
        assertTrue(z.toString(), "Sign-in page (captive portal): yes" in z)
        assertTrue(z.toString(), "“Only secured Wi-Fi networks” (policy): yes" in z)
        val herab = meldungen().first { it.nutzlast[BEFUND] == Wlanbefund.HERABSTUFUNG.text }
        val h = Benachrichtigungstexte.meldung(en, herab)
        assertEquals("Wi-Fi security downgraded", h.titel)
        assertTrue(h.text, h.text.startsWith("A known Wi-Fi network uses weaker security than before (previously " +
            "WPA3-Personal, now WPA/WPA2-Personal)"))
        val hz = Detailfelder.zeilen(herab, en, ::englisch)
        assertTrue(hz.toString(), "Network ID (check value): $NETZSCHLUESSEL" in hz)
        assertTrue(hz.toString(), "Seen before: WPA3-Personal" in hz)
        assertTrue(hz.toString(), "Finding: known network with weaker security than before" in hz)
        val zwilling = meldungen().first { it.nutzlast[BEFUND] == Wlanbefund.ZWILLING.text }
        val zw = Benachrichtigungstexte.meldung(en, zwilling)
        assertEquals("Possible Wi-Fi evil twin", zw.titel)
        assertTrue(zw.text, "(previously WPA3-Personal, now open)" in zw.text)
    }

    @Test
    fun `Zustandszeilen, Ausfall und Wochenbericht englisch, deutsch woertlich`() {
        val z = zeilen()
        val q = Waechter.WLAN_SICHERHEIT.titel
        val bericht = z.flatMap { listOf("$q (Zustand): $it", "Zustand – $q: $it", "Ausfall offen – $q: $it") } +
            listOf("Unsicheres WLAN verbunden: 2", "Möglicher WLAN-Zwilling: 1", "WLAN-Sicherheit herabgestuft: 1")
        pruefeAlle(z.map { it to englisch(it) } + bericht.map { it to Berichttexte.zeile(it, ::englisch) })
        assertEquals("Baseline set: connected to Wi-Fi (open)", englisch(WlanWaechter.grundlinientext(stand)))
        assertEquals("Baseline set: no Wi-Fi connection", englisch(WlanWaechter.grundlinientext(null)))
        assertEquals(
            "trusted as Wi-Fi (with PIN): network ‹$NETZSCHLUESSEL› (open)",
            englisch("als WLAN vertraut (mit PIN): Netz ‹$NETZSCHLUESSEL› (offen)"),
        )
        assertEquals("Wi-Fi connections not readable", englisch("WLAN-Verbindungen nicht lesbar"))
        assertEquals(
            "Insecure Wi-Fi connections in the last 7 days: 2× while locked, 2× while unlocked, 1× with unknown " +
                "lock state",
            englisch(checkNotNull(WlanWaechter.wochenzeile(grundlinie(), T))),
        )
        assertEquals("Wi-Fi security downgraded", englisch("WLAN-Sicherheit herabgestuft"))
        // Deutsch bleibt jede Zeile wörtlich.
        bericht.forEach { assertEquals(it, Berichttexte.zeile(it) { t -> t }) }
    }
}
