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
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.bericht.Berichtsformen
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.SLOT
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.kern.waechter.Gesundheitseintrag
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Rufmerkmal
import de.ble1st.vigil.kern.waechter.RufumleitungBewerter
import de.ble1st.vigil.kern.waechter.RufumleitungWaechter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import de.ble1st.vigil.ui.waechter.Detailfelder
import de.ble1st.vigil.ui.waechter.Rufumleitungsanzeige
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import org.junit.Assert.assertEquals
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

/** Deutsche Wörter der Rufumleitungs-Texte (zusätzlich zur allgemeinen Liste der Nachtests). */
private val DEUTSCH = Regex(
    "[äöüßÄÖÜ]|\\b(Rufumleitung|Umleitung|eingeschaltet|ausgeschaltet|gesperrt|während|Gerät|neue|seit|weniger|" +
        "Grundlinie|gesetzt|keine|ergänzt|aktive|ruht|nicht|lesbar|Recht|Wächter|Abo|Prüfe|wählen|" +
        "löschen|Anbieter|und|oder|der|die|das|mit)\\b",
)

private fun pruefeAlle(paare: Collection<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }.map { "„${it.second}“ ⇐ „${it.first}“" }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

/** Grundlinie wie der Wächter sie schreibt: Slot 1 mit Umleitung (TOFU), Slot 2 neue SIM ohne Umleitung. */
private val grundlinie = Grundlinie(
    setOf("1", "4"),
    setOf("1"),
    mapOf("1" to Rufmerkmal(0, true).text, "4" to Rufmerkmal(1, false, M4Beispiele.T).text),
    gesetztWandMs = M4Beispiele.T,
)

private fun zustand(g: Grundlinie?, gemeldet: String? = null) = WaechterZustand(
    M4Beispiele.waechter.copy(
        grundlinien = Grundlinien(g?.let { mapOf(Waechter.RUFUMLEITUNG.name to it) } ?: emptyMap()),
        gesundheit = Gesundheitsstand(mapOf(Waechter.RUFUMLEITUNG.name to Gesundheitseintrag(gemeldet = gemeldet))),
    ),
    gelesen = true,
    zeilen = emptyList(),
)

/** F-Rufumleitung (1.1.0): Detailseite hell/dunkel (Roborazzi), Zustand der Wächter-Liste. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h1400dp-mdpi")
class RufumleitungBilderTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun rufumleitungDetail() {
        var dunkel by mutableStateOf(false)
        regel.setContent {
            VigilTheme(dunkel = dunkel) {
                WaechterDetailInhalt(zustand(grundlinie), Waechter.RUFUMLEITUNG.name, {}, {}, {})
            }
        }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            val name = "waechter_rufumleitung_${if (d) "dunkel" else "hell"}"
            regel.onRoot().captureRoboImage("src/test/screenshots/$name.png")
        }
    }

    @Test
    fun `Zustand - an WARNUNG mit Zahl, ruht HINWEIS, alle aus in Ordnung, unbekannt HINWEIS`() {
        val an = zustand(grundlinie).zustand(Waechter.RUFUMLEITUNG)
        assertEquals(StatusStufe.WARNUNG, an.stufe)
        assertEquals(1, an.zahl)
        val aus = grundlinie.copy(gemeldet = emptySet(), namen = mapOf("1" to Rufmerkmal(0, false).text))
        assertEquals(StatusStufe.OK, Rufumleitungsanzeige.zustand(aus, null).stufe)
        assertEquals(StatusStufe.HINWEIS, Rufumleitungsanzeige.zustand(aus, RufumleitungWaechter.RUHT).stufe)
        val unbekannt = grundlinie.copy(gemeldet = emptySet(), namen = mapOf("1" to Rufmerkmal(0, null).text))
        assertEquals(StatusStufe.HINWEIS, Rufumleitungsanzeige.zustand(unbekannt, null).stufe)
        assertEquals(StatusStufe.HINWEIS, zustand(null).zustand(Waechter.RUFUMLEITUNG).stufe)
        // B-3 (1.1.1): ein nicht mehr aktives Abo mit Umleitung hält den Zustand „an“ nicht mehr.
        val weg = grundlinie.copy(
            gemeldet = emptySet(),
            namen = mapOf("1" to Rufmerkmal(0, true, aktiv = false).text, "4" to Rufmerkmal(1, false).text),
        )
        assertEquals(StatusStufe.OK, Rufumleitungsanzeige.zustand(weg, null).stufe)
    }

    @Test
    fun `Reaktionen - an volle Menge ohne Paket, aus nur Grundmenge, Standard nur Melden`() {
        val an = Reaktionstabelle.erlaubt(Ereignisart.RUFUMLEITUNG_AN)
        assertTrue(Aktion.SPERREN in an && Aktion.NEUSTART_BFU in an && Aktion.PAKETE_PAUSIEREN !in an)
        val aus = Reaktionstabelle.erlaubt(Ereignisart.RUFUMLEITUNG_AUS)
        assertTrue(Aktion.SPERREN !in aus && Aktion.MELDEN in aus)
        listOf(Ereignisart.RUFUMLEITUNG_AN, Ereignisart.RUFUMLEITUNG_AUS).forEach {
            assertEquals(setOf(Reaktion(Aktion.MELDEN)), Reaktionstabelle.standard(it))
        }
    }
}

/**
 * F-Rufumleitung (1.1.0), englische Oberfläche: Detailseite, Meldung (Benachrichtigung, Meldungsdetail),
 * Zustandszeilen des Wächters und Wochenbericht ohne deutsche Reste; deutsch wörtlich die Kern-Texte.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class RufumleitungEnglischTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun texte(inhalt: @Composable () -> Unit): List<String> {
        regel.setContent { VigilTheme(dunkel = false) { inhalt() } }
        regel.waitForIdle()
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    private fun ereignis(art: Ereignisart, text: String, stufe: Meldestufe = art.stufe) =
        Ereignis(art, M4Beispiele.T, 1, Waechter.RUFUMLEITUNG.titel, mapOf(SLOT to "2", TEXT to text), stufe)

    @Test
    fun `Detailseite - alles englisch, Kurzwahlen und Grenzen sichtbar`() {
        val t = texte { WaechterDetailInhalt(zustand(grundlinie), Waechter.RUFUMLEITUNG.name, {}, {}, {}) }
        pruefeAlle(t.map { it to it })
        assertTrue(t.toString(), "Call forwarding" in t)
        assertTrue(t.toString(), t.any { "State: call forwarding on (1 SIM)" == it })
        assertTrue(t.toString(), "SIM slot 1 · subscription 1" in t && "Call forwarding on" in t)
        assertTrue(t.toString(), "SIM slot 2 · subscription 4" in t && "Call forwarding off" in t)
        assertTrue(t.toString(), t.any { it.startsWith("new SIM since ") })
        assertTrue(t.toString(), t.any { "*#21#" in it && "##21#" in it && "##002#" in it })
        assertTrue(t.toString(), t.any { it.startsWith("The indicator only shows forwarding of all calls") })
    }

    /** B-3 (1.1.1): ein nicht mehr aktives Abo bleibt sichtbar, gekennzeichnet, englisch. */
    @Test
    fun `B-3 Detailseite - nicht mehr aktives Abo gekennzeichnet`() {
        val weg = grundlinie.copy(namen = grundlinie.namen + ("1" to Rufmerkmal(0, true, aktiv = false).text))
        val tw = texte { WaechterDetailInhalt(zustand(weg), Waechter.RUFUMLEITUNG.name, {}, {}, {}) }
        pruefeAlle(tw.map { it to it })
        assertTrue(tw.toString(), tw.any { it.startsWith("SIM subscription no longer active (removed or replaced)") })
    }

    @Test
    fun `Meldung - jede Fassung englisch in Benachrichtigung und Meldungsdetail, deutsch woertlich`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val proben = listOf(false, true).flatMap { g ->
            listOf(false, true).map { neu ->
                val stufe = if (g || neu) Meldestufe.GEFAHR else Meldestufe.WARNUNG
                ereignis(Ereignisart.RUFUMLEITUNG_AN, RufumleitungBewerter.antext(1, g, neu), stufe)
            }
        } + ereignis(Ereignisart.RUFUMLEITUNG_AUS, RufumleitungBewerter.aus(1))
        val paare = proben.flatMap { e ->
            val m = Benachrichtigungstexte.meldung(en, e)
            assertEquals(Meldetexte.fuer(e), Benachrichtigungstexte.meldung(de, e))
            (listOfNotNull(m.titel, m.text, m.wasTun, m.detail) + Detailfelder.zeilen(e, en, ::englisch))
                .map { e.nutzlast.toString() to it }
        }
        pruefeAlle(paare)
        val gefahr = Benachrichtigungstexte.meldung(en, proben[3])
        assertEquals("Call forwarding switched on", gefahr.titel)
        assertEquals(
            "Call forwarding switched on for SIM slot 2 while the device was locked – new SIM (less than 24 h ago).",
            gefahr.text,
        )
        assertEquals("SIM slot: 2", gefahr.detail)
        assertEquals("Call forwarding switched off", Benachrichtigungstexte.meldung(en, proben.last()).titel)
        assertTrue("SIM slot: 2" in Detailfelder.zeilen(proben.last(), en, ::englisch))
    }

    @Test
    fun `Zustandszeilen, Ausfall und Wochenbericht des Waechters englisch`() {
        val zeilen = listOf(
            RufumleitungWaechter.grundlinientext(grundlinie),
            RufumleitungWaechter.grundlinientext(grundlinie.copy(namen = mapOf("1" to Rufmerkmal(0, false).text))),
            "Neue SIM in Slot 2 – Grundlinie ergänzt", "Keine aktive SIM – Wächter ruht",
            "Rufumleitung nicht lesbar (Recht „Telefonstatus lesen“ fehlt?)",
            // B-2 (1.1.1): Zustandszeile des Abschnitts „Wächter“, solange eine Umleitung an ist.
            checkNotNull(RufumleitungWaechter.wochenzeile(grundlinie)),
        )
        assertEquals("Grundlinie gesetzt: 2 SIM, Rufumleitung an in Slot 1", zeilen[0])
        assertEquals("Baseline set: 2 SIM, call forwarding on in slot 1", englisch(zeilen[0]))
        val q = Waechter.RUFUMLEITUNG.titel
        val bericht = zeilen.flatMap { z -> listOf("$q (Zustand): $z", "Zustand – $q: $z", "Ausfall offen – $q: $z") } +
            listOf("Rufumleitung eingeschaltet: 2", "$q: Rufumleitung ausgeschaltet", "Rufumleitung ausgeschaltet: 1")
        pruefeAlle(zeilen.map { it to englisch(it) } + bericht.map { it to Berichttexte.zeile(it, ::englisch) })
        val aus = Berichttexte.zeile("$q: Rufumleitung ausgeschaltet", ::englisch)
        assertEquals("Call forwarding: Call forwarding switched off", aus)
        assertEquals("Rufumleitung an: SIM-Slot 1", zeilen.last())
        assertEquals(
            "State – Call forwarding: Call forwarding on: SIM slot 1",
            Berichttexte.zeile("Zustand – $q: ${zeilen.last()}", Berichtsformen.WAECHTER, ::englisch),
        )
        // Deutsch bleibt jede Zeile wörtlich.
        bericht.forEach { assertEquals(it, Berichttexte.zeile(it) { t -> t }) }
    }
}
