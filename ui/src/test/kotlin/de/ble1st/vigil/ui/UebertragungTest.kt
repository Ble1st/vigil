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
import de.ble1st.vigil.kern.ereignis.AUFLOESUNG
import de.ble1st.vigil.kern.ereignis.BILDSCHIRM
import de.ble1st.vigil.kern.ereignis.BILDSCHIRMAUFNAHME
import de.ble1st.vigil.kern.ereignis.DISPLAYART
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.GESPERRT
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.SICHER
import de.ble1st.vigil.kern.ereignis.WERT_AN
import de.ble1st.vigil.kern.ereignis.WERT_AUS
import de.ble1st.vigil.kern.ereignis.ZIEL
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.kern.waechter.Displayart
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Ohnemeldung
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.UebertragungWaechter
import de.ble1st.vigil.kern.waechter.Uebertragungsstand
import de.ble1st.vigil.kern.waechter.Vertrauensmerkmal
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Zielsitzung
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import de.ble1st.vigil.ui.waechter.Detailfelder
import de.ble1st.vigil.ui.waechter.Reaktionenlogik
import de.ble1st.vigil.ui.waechter.Uebertragungsanzeige
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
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
    "[äöüßÄÖÜ]|\\b(Bildschirm\\w*|Übertragung\\w*|virtuell\\w*|simuliert\\w*|Entwickler\\w*|gesperrt\\w*|" +
        "entsperrt\\w*|Gerät\\w*|sicher\\w*|Ausgabe|gemeldet|protokolliert|entfernt|endete|beendet|Neustart|zuletzt|" +
        "nach|vorhanden|weitere|Verbindung\\w*|einzeln|vertraut\\w*|Grundlinie|gesetzt|zusätzlich\\w*|aktiv|" +
        "Aufnahme\\w*|Sperre|Tage\\w*|letzten|Neue|lesbar|Ziel\\w*|Kennung|Auflösung|Hinweis|Warnung|Gefahr|" +
        "keine|kein|nicht|und|oder|mit|ohne|bei|nur|im|Bild|ja|nein|unbekannt|aus|der|die|das|ein|eine)\\b",
)

private fun pruefeAlle(paare: Collection<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }.map { "„${it.second}“ ⇐ „${it.first}“" }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

private const val T = M4Beispiele.T
private const val STUNDE = 3_600_000L
private const val SCHLUESSEL = "a1b2c3d4e5f6"

/** Zwei offene Ziele (eins aus der Grundlinie), fünf beendete, wie der Bewerter sie schreibt. */
private val offen = listOf(
    Zielsitzung(
        SCHLUESSEL, Displayart.EXTERN, "Living room TV", 1_920, 1_080, true, T - 300_000L, 300, false, false, false,
        Meldestufe.HINWEIS,
    ),
    Zielsitzung(
        "0f0f0f0f0f0f", Displayart.SIMULIERT, "Overlay #1", 1_280, 720, false, T - 24 * STUNDE, 86_400, false,
        false, false, grund = Ohnemeldung.GRUNDLINIE,
    ),
)
private val beendet = listOf(
    Zielsitzung(
        "111111111111", Displayart.VIRTUELL, "Capture", 1_280, 720, false, T - 2 * STUNDE, 754, true, true, false,
        Meldestufe.GEFAHR, offen = false,
    ),
    Zielsitzung(
        "222222222222", Displayart.UEBERTRAGUNG, "[TV] Samsung 7 Series", 3_840, 2_160, true, T - 30 * STUNDE, 3_725,
        true, false, true, Meldestufe.WARNUNG, offen = false,
    ),
    Zielsitzung(
        "aufnahme", Displayart.AUFNAHME, "Vigil", beginnWandMs = T - 50 * STUNDE, sekunden = 3, gesperrt = false,
        aus = false, n5 = false, stufe = Meldestufe.HINWEIS, offen = false,
    ),
    Zielsitzung(
        "333333333333", Displayart.EXTERN, "Blitz", 1_920, 1_080, false, T - 70 * STUNDE, 1, true, true, false,
        grund = Ohnemeldung.KURZ, offen = false,
    ),
    Zielsitzung(
        "444444444444", Displayart.EXTERN, "Monitor", 2_560, 1_440, true, T - 100 * STUNDE, 40, true, false, false,
        grund = Ohnemeldung.SCHON_GEMELDET, offen = false,
    ),
)
private val vertraut = mapOf("555555555555" to Vertrauensmerkmal(Displayart.EXTERN, "My monitor", 2_560, 1_440, T))

private fun grundlinie(
    o: List<Zielsitzung> = offen,
    b: List<Zielsitzung> = beendet,
    v: Map<String, Vertrauensmerkmal> = vertraut,
): Grundlinie {
    val namen = o.associate { UebertragungWaechter.OFFEN + it.schluessel to it.text } +
        b.associate { it.listenschluessel to it.text } +
        v.map { (k, m) -> UebertragungWaechter.VERTRAUT + k to m.text } +
        (UebertragungWaechter.STAND to Uebertragungsstand(1, true, false).text)
    return Grundlinie(namen.keys, emptySet(), namen, gesetztWandMs = T - 240 * STUNDE)
}

private fun zustand(g: Grundlinie?) = WaechterZustand(
    M4Beispiele.waechter.copy(
        grundlinien = Grundlinien(g?.let { mapOf(Waechter.BILDSCHIRM_UEBERTRAGUNG.name to it) } ?: emptyMap()),
    ),
    gelesen = true,
    zeilen = emptyList(),
)

/** Jede Meldungsform: Art × gesperrt × Bildschirm × sicher × N5, mit und ohne Name und Auflösung. */
private fun meldungen(): List<Ereignis> {
    val w = listOf(true, false, null)
    val a = Ereignisart.BILDSCHIRM_UEBERTRAGUNG
    return Displayart.entries.flatMap { art ->
        w.flatMap { g ->
            w.flatMap { s ->
                listOf(WERT_AN, WERT_AUS).flatMap { b ->
                    w.map { n5 ->
                        val display = if (art == Displayart.AUFNAHME) {
                            emptyMap()
                        } else {
                            mapOf(NAME to "Living room TV", AUFLOESUNG to "1920 × 1080") +
                                (SICHER to SensorWaechter.wert(s))
                        }
                        val n = mapOf(
                            ZIEL to SCHLUESSEL, DISPLAYART to art.text, GESPERRT to SensorWaechter.wert(g),
                            BILDSCHIRM to b, BILDSCHIRMAUFNAHME to SensorWaechter.wert(n5),
                        ) + display
                        Ereignis(a, T, 1, Waechter.BILDSCHIRM_UEBERTRAGUNG.titel, n, Meldestufe.WARNUNG)
                    }
                }
            }
        }
    } + Ereignis(a, T, 1, Waechter.BILDSCHIRM_UEBERTRAGUNG.titel, mapOf(ZIEL to "x", DISPLAYART to "x"))
}

/** Jede Zustandszeile, Ausfall und Wochenbericht-Zeile, wie der Wächter sie schreibt. */
private fun zeilen(): List<String> {
    val alle = offen + beendet
    // I-5 (1.1.1): jede Endzeile auch mit „mindestens …“ (Dauer über einen Neustart nicht sicher bestimmbar).
    val ende = alle.flatMap { s ->
        listOf(false, true).flatMap { neu ->
            listOf(false, true).map { m -> UebertragungWaechter.endzeile(s.copy(offen = false, mindestens = m), neu) }
        }
    }
    val kurz = alle.map { UebertragungWaechter.kurzzeile(it.copy(grund = Ohnemeldung.KURZ, stufe = null)) }
    val sonst = listOf(0, 1, 3).map(UebertragungWaechter::grundlinientext) +
        listOf(1, 4).map { UebertragungWaechter.drosselzeile("Living room TV", it) } +
        listOf(
            "als Display vertraut (mit PIN): „Living room TV“ (externer Bildschirm)",
            "als Display vertraut (Debug, ohne PIN): „Overlay #1“ (simuliertes Display (Entwickleroption))",
            "Displays nicht lesbar", "Grundlinie nicht lesbar", "Grundlinie nicht schreibbar",
        ) + listOfNotNull(
            UebertragungWaechter.wochenzeile(grundlinie(), T),
            UebertragungWaechter.wochenzeile(grundlinie(b = beendet.filter { it.gesperrt == true }), T),
        )
    return ende + kurz + sonst
}

/** F-Bildschirmübertragung (1.1.0): Detailseite hell/dunkel (Roborazzi), Zustand, Knöpfe, Vertrauen, Reaktionen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h3200dp-mdpi")
class UebertragungBilderTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun uebertragungDetail() {
        var dunkel by mutableStateOf(false)
        regel.setContent {
            VigilTheme(dunkel = dunkel) {
                WaechterDetailInhalt(zustand(grundlinie()), Waechter.BILDSCHIRM_UEBERTRAGUNG.name, {}, {}, {})
            }
        }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            val name = "waechter_uebertragung_${if (d) "dunkel" else "hell"}"
            regel.onRoot().captureRoboImage("src/test/screenshots/$name.png")
        }
    }

    @Test
    fun `Abschnitte, Knoepfe und Vertrauen mit dem Schluessel des Ziels`() {
        val bestaetigt = mutableListOf<Pair<Waechter, String>>()
        regel.setContent {
            VigilTheme(dunkel = false) {
                WaechterDetailInhalt(
                    zustand(grundlinie()), Waechter.BILDSCHIRM_UEBERTRAGUNG.name, {}, {}, {},
                ) { w, k -> bestaetigt += w to k }
            }
        }
        listOf("bu_aktiv", "bu_vertraut", "bu_liste", "bu_tun", "bu_grenzen").forEach {
            regel.onNodeWithTag(it).performScrollTo()
        }
        regel.onNodeWithTag("bu_uebertragung").performScrollTo().assertHasClickAction()
        regel.onNodeWithTag("bu_entwickler").performScrollTo().assertHasClickAction()
        regel.onNodeWithTag("vertrauen_$SCHLUESSEL").performScrollTo().performClick()
        assertEquals(listOf(Waechter.BILDSCHIRM_UEBERTRAGUNG to SCHLUESSEL), bestaetigt)
        // Die Aufnahme lässt sich nicht vertrauen.
        assertTrue(regel.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, "vertrauen_aufnahme"))
            .fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `Zustand - gemeldet WARNUNG, nur aktiv HINWEIS, sonst OK, ohne Grundlinie HINWEIS`() {
        val z = zustand(grundlinie()).zustand(Waechter.BILDSCHIRM_UEBERTRAGUNG)
        assertEquals(StatusStufe.WARNUNG, z.stufe)
        assertEquals(2, z.zahl)
        val aktiv = grundlinie(b = emptyList())
        assertEquals(StatusStufe.HINWEIS, Uebertragungsanzeige.zustand(aktiv).stufe)
        assertEquals(1, Uebertragungsanzeige.zustand(aktiv).zahl)
        assertEquals(StatusStufe.OK, Uebertragungsanzeige.zustand(grundlinie(emptyList(), emptyList())).stufe)
        assertEquals(StatusStufe.HINWEIS, Uebertragungsanzeige.zustand(null).stufe)
    }

    @Test
    fun `Reaktionen - nur Grundmenge, Standard Melden, Richtlinie ein waehlbar, kein Paket`() {
        val a = Ereignisart.BILDSCHIRM_UEBERTRAGUNG
        assertEquals(Reaktionstabelle.GRUNDMENGE, Reaktionstabelle.erlaubt(a))
        assertEquals(setOf(Reaktion(Aktion.MELDEN)), Reaktionstabelle.standard(a))
        // „Richtlinie einschalten“ mit N5 (über den einen Änderungspfad) ist wählbar, eine Paket-Aktion nicht.
        assertTrue(Reaktionenlogik.richtlinieMoeglich(a))
        val n5 = Reaktion(Aktion.RICHTLINIE_EIN, KatalogId("screen_capture_disabled"))
        val gewaehlt = Reaktionenlogik.umschalten(a, Reaktionstabelle.standard(a), n5)
        assertEquals(setOf(Reaktion(Aktion.MELDEN), n5), gewaehlt)
        assertTrue(Aktion.PAKETE_PAUSIEREN !in Reaktionenlogik.angebot(a))
        assertTrue(a in Reaktionenlogik.SCHADSOFTWARE)
    }
}

/**
 * F-Bildschirmübertragung (1.1.0), englische Oberfläche: Detailseite, Meldung (Benachrichtigung, Meldungsdetail),
 * Zustandszeilen, Ausfälle und Wochenbericht ohne deutsche Reste; deutsch wörtlich die Kern-Texte; Display-Namen
 * bleiben wie sie sind.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class UebertragungEnglischTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun texte(inhalt: @Composable () -> Unit): List<String> {
        regel.setContent { VigilTheme(dunkel = false) { inhalt() } }
        regel.waitForIdle()
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    @Test
    fun `Detailseite - alles englisch, aktive, vertraute und letzte Ziele, Was tun und Grenzen sichtbar`() {
        val t = texte {
            WaechterDetailInhalt(zustand(grundlinie()), Waechter.BILDSCHIRM_UEBERTRAGUNG.name, {}, {}, {})
        }
        // Display-Namen sind Fremdtext (wie Paketnamen) – nicht prüfen, nicht übersetzen.
        pruefeAlle(t.filterNot { "Overlay" in it || "Samsung" in it }.map { it to it })
        assertTrue(t.toString(), "Screen cast & displays" in t)
        assertTrue(t.toString(), "State: 2 displays or casts reported (30 days)" in t)
        assertTrue(t.toString(), t.any { it.endsWith(" · external display · 5 min · ongoing") })
        assertTrue(t.toString(), "Living room TV · 1920 × 1080" in t)
        assertTrue(t.toString(), "while unlocked · secure output: yes · logged as notice" in t)
        assertTrue(t.toString(), "while unlocked · secure output: no · already present at the baseline" in t)
        assertTrue(t.toString(), "Built-in displays: 1 (never counted)" in t)
        assertTrue(t.toString(), "Developer option “Simulate secondary displays”: on" in t)
        assertTrue(t.toString(), "“Block screen capture” set and effective: off" in t)
        assertTrue(t.toString(), "My monitor · external display · 2560 × 1440" in t)
        assertTrue(t.toString(), "while locked · screen off · secure output: no · reported as danger" in t)
        val warnung = "while locked · secure output: yes · screen capture blocked · reported as warning"
        assertTrue(t.toString(), warnung in t)
        assertTrue(t.toString(), "while unlocked · logged as notice" in t)
        assertTrue(t.toString(), "while locked · screen off · secure output: no · not reported (under 2 s)" in t)
        assertTrue(t.toString(), "while locked · secure output: yes · already reported during this lock" in t)
        assertTrue(t.toString(), t.any { it.endsWith(" · screen recording showing Vigil · 3 s") })
        assertTrue(t.toString(), "Trust this display (with PIN)" in t)
        assertTrue(t.toString(), "Stop casting (settings)" in t && "Open developer options" in t)
        assertTrue(t.toString(), t.any { it.startsWith("Vigil only sees public displays.") })
        assertTrue(t.toString(), t.any { "Block screen capture" in it && "On-the-Go add-on" in it })
    }

    /** I-5 (1.1.1): eine über einen Geräteneustart nicht sicher bestimmbare Dauer steht als „at least …“. */
    @Test
    fun `I-5 Detailseite - nicht sicher bestimmbare Dauer als at least`() {
        val m = texte {
            WaechterDetailInhalt(
                zustand(grundlinie(b = listOf(beendet[0].copy(mindestens = true)))),
                Waechter.BILDSCHIRM_UEBERTRAGUNG.name, {}, {}, {},
            )
        }
        assertTrue(m.toString(), m.any { it.endsWith(" · virtual display · at least 12 min 34 s") })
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
            it.nutzlast[DISPLAYART] == Displayart.EXTERN.text && it.nutzlast[GESPERRT] == "ja" &&
                it.nutzlast[BILDSCHIRM] == WERT_AUS && it.nutzlast[SICHER] == "nein" &&
                it.nutzlast[BILDSCHIRMAUFNAHME] == "ja"
        }
        val m = Benachrichtigungstexte.meldung(en, e)
        assertEquals("Screen cast or new display", m.titel)
        assertEquals(
            "An external display “Living room TV” (1920 × 1080) was connected – while the device was locked and the " +
                "screen was off. The display has no secure output (no HDCP) – what it shows can be recorded there. " +
                "Screen capture is blocked – content stays black on insecure displays.",
            m.text,
        )
        val z = Detailfelder.zeilen(e, en, ::englisch)
        assertTrue(z.toString(), "Target ID: $SCHLUESSEL" in z && "Target: external display" in z)
        assertTrue(z.toString(), "Resolution: 1920 × 1080" in z && "Secure output (HDCP): no" in z)
        assertTrue(z.toString(), "Device locked: yes" in z && "Screen: off" in z)
        assertTrue(z.toString(), "Screen capture blocked (policy): yes" in z && "Name: Living room TV" in z)
        val aufnahme = meldungen().first { it.nutzlast[DISPLAYART] == Displayart.AUFNAHME.text }
        val a = Benachrichtigungstexte.meldung(en, aufnahme)
        assertTrue(a.text, a.text.startsWith("A screen recording ran while Vigil was visible"))
    }

    @Test
    fun `Zustandszeilen, Ausfall und Wochenbericht englisch, deutsch woertlich`() {
        val z = zeilen()
        val q = Waechter.BILDSCHIRM_UEBERTRAGUNG.titel
        val bericht = z.flatMap { listOf("$q (Zustand): $it", "Zustand – $q: $it", "Ausfall offen – $q: $it") } +
            listOf("Bildschirmübertragung erkannt: 2")
        pruefeAlle(
            z.map { it to englisch(it) }.filterNot { "Overlay" in it.second } +
                bericht.map { it to Berichttexte.zeile(it, ::englisch) }.filterNot { "Overlay" in it.second },
        )
        assertEquals(
            "Display “Capture” (virtual display) removed after 12 min 34 s (while locked, with the screen off, " +
                "without secure output, reported as danger)",
            englisch(UebertragungWaechter.endzeile(beendet[0])),
        )
        assertEquals(
            "Display “[TV] Samsung 7 Series” (screen cast) ended with the restart, last seen after 1 h 2 min " +
                "(while locked, with secure output, screen capture blocked, reported as warning)",
            englisch(UebertragungWaechter.endzeile(beendet[1], neustart = true)),
        )
        assertEquals(
            "Screen recording showing Vigil ended after 3 s (while unlocked, logged as notice)",
            englisch(UebertragungWaechter.endzeile(beendet[2])),
        )
        // I-5 (1.1.1): über einen Geräteneustart nicht sicher bestimmbar ⇒ „mindestens …“ / „at least …“.
        val mindestens = beendet[0].copy(mindestens = true)
        assertTrue(UebertragungWaechter.endzeile(mindestens).contains(" entfernt nach mindestens 12 min 34 s ("))
        assertEquals(
            "Display “Capture” (virtual display) removed after at least 12 min 34 s (while locked, with the screen " +
                "off, without secure output, reported as danger)",
            englisch(UebertragungWaechter.endzeile(mindestens)),
        )
        assertEquals(
            "Display “Blitz” (external display) present for only 1 s (while locked, with the screen off, without " +
                "secure output, not reported (under 2 s))",
            englisch(UebertragungWaechter.kurzzeile(beendet[3])),
        )
        assertEquals(
            "“Living room TV”: 4 more connections not logged individually",
            englisch(UebertragungWaechter.drosselzeile("Living room TV", 4)),
        )
        assertEquals("Baseline set: 1 additional display active", englisch(UebertragungWaechter.grundlinientext(1)))
        assertEquals(
            "trusted as display (with PIN): “Living room TV” (external display)",
            englisch("als Display vertraut (mit PIN): „Living room TV“ (externer Bildschirm)"),
        )
        assertEquals(
            "New displays and casts in the last 7 days: 4× while locked, 2× while unlocked",
            englisch(checkNotNull(UebertragungWaechter.wochenzeile(grundlinie(), T))),
        )
        assertEquals("Displays not readable", englisch("Displays nicht lesbar"))
        // Deutsch bleibt jede Zeile wörtlich.
        bericht.forEach { assertEquals(it, Berichttexte.zeile(it) { t -> t }) }
    }
}
