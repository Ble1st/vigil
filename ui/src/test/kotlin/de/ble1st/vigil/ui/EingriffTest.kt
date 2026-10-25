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
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.kern.waechter.EingriffWaechter
import de.ble1st.vigil.kern.waechter.Eingriffsbefund
import de.ble1st.vigil.kern.waechter.Eingriffsbilanz
import de.ble1st.vigil.kern.waechter.Eingriffserkennung
import de.ble1st.vigil.kern.waechter.Eingriffsmerkmal
import de.ble1st.vigil.kern.waechter.Eingriffsstatus
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Systembau
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import de.ble1st.vigil.ui.waechter.Detailfelder
import de.ble1st.vigil.ui.waechter.Eingriffsanzeige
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

/** Deutsche Wörter der Eingriffs-Texte (zusätzlich zur allgemeinen Liste der Nachtests). */
private val DEUTSCH = Regex(
    "[äöüßÄÖÜ]|\\b(Eingriff\\w*|Werkzeug\\w*|Verwaltung|Rahmen|Modul|enthält|verändert|eingebettet\\w*|Systembau|" +
        "Schlüssel\\w*|Entwicklerbau|Befund\\w*|offen\\w*|geprüft|prüfbar|vertraut|vertrauen|Beleg|Eintrag|" +
        "bekannter|Paketname|Systemeigenschaft|Grundlinie|gesetzt|keine|nicht|und|oder|ist|mit|ohne|der|die|das)\\b",
)

private fun pruefeAlle(paare: Collection<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }.map { "„${it.second}“ ⇐ „${it.first}“" }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

private fun merkmal(b: Set<Eingriffsbefund>, v: Set<Eingriffsbefund> = emptySet()) = Eingriffsmerkmal(
    "1:aa", Eingriffsstatus.GEPRUEFT, b, b - v, v, "aaaa".takeIf { v.isNotEmpty() },
).text

/** Grundlinie wie der Wächter sie schreibt: zwei offene Apps, eine vertraute, Systembau mit Test-Schlüsseln. */
private val grundlinie = Grundlinie(
    setOf("com.example.spiel", "com.topjohnwu.magisk", "de.example.dev", "org.example.notiz", EingriffWaechter.SYSTEM),
    setOf("com.example.spiel", "com.topjohnwu.magisk", EingriffWaechter.SYSTEM),
    mapOf(
        "com.example.spiel" to merkmal(setOf(Eingriffsbefund.XPOSED_MODUL, Eingriffsbefund.FRIDA_GADGET)),
        "com.topjohnwu.magisk" to merkmal(setOf(Eingriffsbefund.ROOT_VERWALTUNG)),
        "de.example.dev" to merkmal(setOf(Eingriffsbefund.FRIDA_GADGET), v = setOf(Eingriffsbefund.FRIDA_GADGET)),
        "org.example.notiz" to merkmal(emptySet()),
        EingriffWaechter.SYSTEM to merkmal(setOf(Eingriffsbefund.TEST_KEYS)),
    ),
    gesetztWandMs = M4Beispiele.T,
)

private fun zustand(g: Grundlinie?) = WaechterZustand(
    M4Beispiele.waechter.copy(
        grundlinien = Grundlinien(g?.let { mapOf(Waechter.EINGRIFFSWERKZEUGE.name to it) } ?: emptyMap()),
    ),
    gelesen = true,
    zeilen = emptyList(),
)

/** Jede Meldung, wie der Wächter sie schreibt: je Befund ein Beleg aus der Erkennung. */
private fun meldungen(): List<Ereignis> {
    val e = Eingriffserkennung
    val belege = e.ausPaket("com.topjohnwu.magisk").toList() + e.ausPaket("org.lsposed.manager").toList() +
        e.ausMetadaten(listOf("xposedmodule")).toList() +
        listOf("lib/arm64-v8a/libfrida-gadget.so", "assets/lspatch/config.json").mapNotNull(e::ausEintrag) +
        e.ausSystembau(Systembau("test-keys", "userdebug")).toList()
    return belege.map { (b, beleg) ->
        val q = Waechter.EINGRIFFSWERKZEUGE.titel
        if (b.app) {
            val n = mapOf(PAKET to "com.fremd", NAME to "Fremd", BEFUND to b.text, DETAIL to "Beleg: $beleg")
            Ereignis(Ereignisart.EINGRIFFSWERKZEUG, M4Beispiele.T, 1, q, n, b.stufe)
        } else {
            val n = mapOf(BEFUND to b.text, DETAIL to "Beleg: $beleg")
            Ereignis(Ereignisart.EINGRIFF_INDIZ, M4Beispiele.T, 1, q, n)
        }
    }
}

/** F-Eingriffswerkzeuge (1.1.0): Detailseite hell/dunkel (Roborazzi), Zustand, Vertrauen-Knopf, Reaktionen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h1900dp-mdpi")
class EingriffBilderTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun eingriffDetail() {
        var dunkel by mutableStateOf(false)
        regel.setContent {
            VigilTheme(dunkel = dunkel) {
                WaechterDetailInhalt(zustand(grundlinie), Waechter.EINGRIFFSWERKZEUGE.name, {}, {}, {})
            }
        }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            val name = "waechter_eingriff_${if (d) "dunkel" else "hell"}"
            regel.onRoot().captureRoboImage("src/test/screenshots/$name.png")
        }
    }

    @Test
    fun `Vertrauen-Knopf - je offenem Eintrag, ruft bestaetigen mit Paket bzw Systembau`() {
        val gerufen = mutableListOf<Pair<Waechter, String>>()
        regel.setContent {
            VigilTheme(dunkel = false) {
                WaechterDetailInhalt(zustand(grundlinie), Waechter.EINGRIFFSWERKZEUGE.name, {}, {}, {}) { w, p ->
                    gerufen += w to p
                }
            }
        }
        regel.onNodeWithTag("vertrauen_com.example.spiel").performScrollTo().performClick()
        regel.onNodeWithTag("vertrauen_${EingriffWaechter.SYSTEM}").performScrollTo().performClick()
        assertEquals(
            listOf(
                Waechter.EINGRIFFSWERKZEUGE to "com.example.spiel",
                Waechter.EINGRIFFSWERKZEUGE to EingriffWaechter.SYSTEM,
            ),
            gerufen,
        )
        assertTrue(regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.TestTag)).fetchSemanticsNodes()
            .none { it.config[SemanticsProperties.TestTag] == "vertrauen_de.example.dev" })
    }

    @Test
    fun `Zustand - offene App GEFAHR, nur Systembau WARNUNG, Rueckstand HINWEIS, sonst in Ordnung`() {
        val z = zustand(grundlinie).zustand(Waechter.EINGRIFFSWERKZEUGE)
        assertEquals(StatusStufe.GEFAHR, z.stufe)
        assertEquals(2, z.zahl)
        val nurSystem = grundlinie.copy(namen = grundlinie.namen.mapValues { (k, t) ->
            if (k == EingriffWaechter.SYSTEM || k == "de.example.dev") t else merkmal(emptySet())
        })
        assertEquals(StatusStufe.WARNUNG, Eingriffsanzeige.zustand(nurSystem).stufe)
        val sauber = nurSystem.copy(namen = nurSystem.namen + (EingriffWaechter.SYSTEM to merkmal(emptySet())))
        assertEquals(StatusStufe.OK, Eingriffsanzeige.zustand(sauber).stufe)
        assertEquals(4, Eingriffsanzeige.zustand(sauber).zahl)
        val offen = Eingriffsmerkmal("1:aa", Eingriffsstatus.AUSSTEHEND).text
        assertEquals(
            StatusStufe.HINWEIS,
            Eingriffsanzeige.zustand(sauber.copy(namen = sauber.namen + ("x.neu" to offen))).stufe,
        )
        assertEquals(StatusStufe.HINWEIS, Eingriffsanzeige.zustand(null).stufe)
        assertEquals(StatusStufe.HINWEIS, zustand(null).zustand(Waechter.EINGRIFFSWERKZEUGE).stufe)
    }

    @Test
    fun `Reaktionen - Werkzeug mit Paket, Anzeichen nur Grundmenge, Standard nur Melden`() {
        val w = Reaktionstabelle.erlaubt(Ereignisart.EINGRIFFSWERKZEUG)
        assertTrue(Aktion.PAKETE_PAUSIEREN in w && Aktion.RECHTE_ENTZIEHEN in w && Aktion.SPERREN in w)
        val i = Reaktionstabelle.erlaubt(Ereignisart.EINGRIFF_INDIZ)
        assertEquals(Reaktionstabelle.GRUNDMENGE, i)
        listOf(Ereignisart.EINGRIFFSWERKZEUG, Ereignisart.EINGRIFF_INDIZ).forEach {
            assertEquals(setOf(Reaktion(Aktion.MELDEN)), Reaktionstabelle.standard(it))
        }
    }
}

/**
 * F-Eingriffswerkzeuge (1.1.0), englische Oberfläche: Detailseite, Meldung (Benachrichtigung, Meldungsdetail),
 * Zustandszeilen und Wochenbericht ohne deutsche Reste; deutsch wörtlich die Kern-Texte.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class EingriffEnglischTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun texte(inhalt: @Composable () -> Unit): List<String> {
        regel.setContent { VigilTheme(dunkel = false) { inhalt() } }
        regel.waitForIdle()
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    @Test
    fun `Detailseite - alles englisch, Befunde, Vertrauen und Grenzen sichtbar`() {
        val t = texte { WaechterDetailInhalt(zustand(grundlinie), Waechter.EINGRIFFSWERKZEUGE.name, {}, {}, {}) }
        pruefeAlle(t.map { it to it })
        assertTrue(t.toString(), "Tampering tools" in t)
        assertTrue(t.toString(), "State: 2 apps with open findings" in t)
        assertTrue(t.toString(), "Xposed module · Frida gadget" in t && "Root manager" in t && "Test keys" in t)
        assertTrue(t.toString(), "System build" in t && "de.example.dev – Frida gadget" in t)
        assertTrue(t.toString(), "Apps checked: 4 · pending: 0 · not checkable: 0" in t)
        assertTrue(t.toString(), t.count { it == "Trust as a tool (with PIN)" } == 3)
        assertTrue(t.toString(), t.any { it.startsWith("A hidden frida-server or well-disguised root") })
    }

    @Test
    fun `Meldung - jede Fassung englisch in Benachrichtigung und Meldungsdetail, deutsch woertlich`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val proben = meldungen()
        assertEquals(Eingriffsbefund.entries.toSet(), proben.map { e ->
            Eingriffsbefund.entries.single { it.text == e.nutzlast[BEFUND] }
        }.toSet())
        val paare = proben.flatMap { e ->
            val m = Benachrichtigungstexte.meldung(en, e)
            assertEquals(Meldetexte.fuer(e), Benachrichtigungstexte.meldung(de, e))
            (listOfNotNull(m.titel, m.text, m.wasTun, m.detail) + Detailfelder.zeilen(e, en, ::englisch))
                .map { e.nutzlast.toString() to it }
        }
        pruefeAlle(paare)
        val magisk = Benachrichtigungstexte.meldung(en, proben.first())
        assertEquals("Tampering tool: Fremd", magisk.titel)
        assertEquals("“Fremd” is a root manager (Magisk, KernelSU, APatch or similar).", magisk.text)
        assertEquals("Package: com.fremd · Evidence: known package name (Magisk)", magisk.detail)
        val indiz = Benachrichtigungstexte.meldung(en, proben.last())
        assertEquals("Sign of a modified system", indiz.titel)
        assertEquals("Evidence: system property ro.build.type = userdebug", indiz.detail)
    }

    @Test
    fun `Zustandszeilen, Ausfall und Wochenbericht des Waechters englisch`() {
        val b = Eingriffsbilanz.aus(grundlinie)
        val viele = (1..5).associate { "p$it" to setOf(Eingriffsbefund.FRIDA_GADGET) }
        val zeilen = listOf(
            "Grundlinie gesetzt: Apps 4, offene Befunde 3",
            EingriffWaechter.zusammenfassung(b),
            EingriffWaechter.zusammenfassung(Eingriffsbilanz(5, viele, emptyMap(), 0, 0)),
            EingriffWaechter.zusammenfassung(Eingriffsbilanz(7, emptyMap(), emptyMap(), 0, 0)),
            EingriffWaechter.zusammenfassung(Eingriffsbilanz(7, emptyMap(), emptyMap(), 0, 2)),
            "als Werkzeug vertraut (mit PIN): com.example.spiel",
            "als Werkzeug vertraut (Debug, ohne PIN): ${EingriffWaechter.anzeige(EingriffWaechter.SYSTEM)}",
            "nicht mehr installiert: com.topjohnwu.magisk", "Apps nicht lesbar", "Grundlinie nicht lesbar",
        )
        assertEquals("Offene Befunde: 3 (Systembau, com.example.spiel, com.topjohnwu.magisk)", zeilen[1])
        assertEquals("Open findings: 3 (system build, com.example.spiel, com.topjohnwu.magisk)", englisch(zeilen[1]))
        assertEquals("Baseline set: apps 4, open findings 3", englisch(zeilen[0]))
        assertEquals("No open findings (apps checked: 7, not checkable: 2)", englisch(zeilen[4]))
        val q = Waechter.EINGRIFFSWERKZEUGE.titel
        val bericht = zeilen.flatMap { z -> listOf("$q (Zustand): $z", "Zustand – $q: $z", "Ausfall offen – $q: $z") } +
            listOf("Eingriffswerkzeug: Fremd: 2", "Anzeichen für verändertes System: 1")
        pruefeAlle(zeilen.map { it to englisch(it) } + bericht.map { it to Berichttexte.zeile(it, ::englisch) })
        assertEquals(
            "State – Tampering tools: Open findings: 3 (system build, com.example.spiel, com.topjohnwu.magisk)",
            Berichttexte.zeile("Zustand – $q: ${zeilen[1]}", ::englisch),
        )
        assertEquals("Open findings: 1 (com.fremd)", englisch(EingriffWaechter.zusammenfassung(
            Eingriffsbilanz(1, mapOf("com.fremd" to setOf(Eingriffsbefund.LSPATCH)), emptyMap(), 0, 0),
        )))
        // Deutsch bleibt jede Zeile wörtlich.
        bericht.forEach { assertEquals(it, Berichttexte.zeile(it) { t -> t }) }
    }
}
