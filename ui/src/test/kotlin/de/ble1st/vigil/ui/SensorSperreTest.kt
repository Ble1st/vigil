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
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.ereignis.ANRUF
import de.ble1st.vigil.kern.ereignis.AUFNAHMEQUELLE
import de.ble1st.vigil.kern.ereignis.BILDSCHIRM
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.SEKUNDEN
import de.ble1st.vigil.kern.ereignis.STUMM
import de.ble1st.vigil.kern.ereignis.WERT_AN
import de.ble1st.vigil.kern.ereignis.WERT_AUS
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.kern.waechter.Aufnahmequelle
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Sensor
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Sensorbelegung
import de.ble1st.vigil.kern.waechter.Sensorlage
import de.ble1st.vigil.kern.waechter.Sitzungseintrag
import de.ble1st.vigil.kern.waechter.Sitzungsende
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import de.ble1st.vigil.ui.waechter.Detailfelder
import de.ble1st.vigil.ui.waechter.Reaktionenlogik
import de.ble1st.vigil.ui.waechter.Sensoranzeige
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
    "[äöüßÄÖÜ]|\\b(Kamera|Mikrofon|Sperre|gesperrt\\w*|Bildschirm|Sitzung\\w*|beendet|endete|zuletzt|nach|bei|" +
        "während|Anruf\\w*|stumm\\w*|gemeldet|protokolliert|Hinweis|Warnung|Gefahr|frei|belegt|lesbar|zusammen|" +
        "Tage\\w*|letzten|Grundlinie|gesetzt|Quelle|Aufnahme\\w*|Spracherkennung|Ton|benutzt|Stille|Datenschutz\\w*|" +
        "keine|nicht|und|oder|ist|mit|ohne|der|die|das|ein|eine|nur|aus|ja|nein|unbekannt)\\b",
)

private fun pruefeAlle(paare: Collection<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }.map { "„${it.second}“ ⇐ „${it.first}“" }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

private const val T = M4Beispiele.T
private const val STUNDE = 3_600_000L

/** Vier beendete Sitzungen und eine laufende, wie der Bewerter sie schreibt. */
private val sitzungen = listOf(
    Sitzungseintrag(
        Sensor.MIKROFON, T - 2 * STUNDE, 754, aus = true, anruf = false, stumm = false, stufe = Meldestufe.GEFAHR,
        quellen = listOf(Aufnahmequelle.MIKROFON), gezaehlt = true, offen = false,
    ),
    Sitzungseintrag(
        Sensor.KAMERA, T - 24 * STUNDE, 6, aus = false, anruf = false, stufe = Meldestufe.HINWEIS,
        quellen = listOf(Aufnahmequelle.RUECKKAMERA), gezaehlt = true, offen = false,
    ),
    Sitzungseintrag(
        Sensor.MIKROFON, T - 72 * STUNDE, 200, aus = true, anruf = true, stumm = false, ausnahme = true,
        quellen = listOf(Aufnahmequelle.SPRACHKOMMUNIKATION), gezaehlt = true, offen = false,
    ),
    Sitzungseintrag(
        Sensor.MIKROFON, T - 120 * STUNDE, 140, aus = true, anruf = null, stumm = true, stufe = Meldestufe.WARNUNG,
        quellen = listOf(Aufnahmequelle.MIKROFON, Aufnahmequelle.SPRACHERKENNUNG), gezaehlt = true, offen = false,
    ),
    Sitzungseintrag(
        Sensor.KAMERA, T - 60_000L, 60, aus = true, anruf = false, stufe = Meldestufe.GEFAHR,
        quellen = listOf(Aufnahmequelle.FRONTKAMERA), gezaehlt = true, offen = true,
    ),
)

private fun grundlinie(liste: List<Sitzungseintrag> = sitzungen): Grundlinie {
    val namen = liste.associate { e ->
        (if (e.offen) SensorWaechter.offen(e.sensor) else e.listenschluessel) to e.text
    }
    return Grundlinie(namen.keys, emptySet(), namen, gesetztWandMs = T - 240 * STUNDE)
}

private fun zustand(g: Grundlinie?) = WaechterZustand(
    M4Beispiele.waechter.copy(
        grundlinien = Grundlinien(g?.let { mapOf(Waechter.SENSOR_BEI_SPERRE.name to it) } ?: emptyMap()),
    ),
    gelesen = true,
    zeilen = emptyList(),
)

/** Jede Meldungsform: Sensor × Bildschirm × Anruf × stumm, mit und ohne Dauer und Quelle. */
private fun meldungen(): List<Ereignis> = Sensor.entries.flatMap { s ->
    val art = if (s == Sensor.KAMERA) Ereignisart.KAMERA_BEI_SPERRE else Ereignisart.MIKROFON_BEI_SPERRE
    val quelle = if (s == Sensor.KAMERA) Aufnahmequelle.RUECKKAMERA else Aufnahmequelle.SPRACHERKENNUNG
    listOf(WERT_AN, WERT_AUS).flatMap { b ->
        listOf(true, false, null).flatMap { anruf ->
            listOf(true, false, null).map { stumm ->
                val n = mapOf(
                    BILDSCHIRM to b, SEKUNDEN to "125", ANRUF to SensorWaechter.wert(anruf),
                    AUFNAHMEQUELLE to SensorWaechter.quellentext(listOf(quelle, Aufnahmequelle.entries.first())),
                ) + (if (s == Sensor.MIKROFON) mapOf(STUMM to SensorWaechter.wert(stumm)) else emptyMap())
                Ereignis(art, T, 1, Waechter.SENSOR_BEI_SPERRE.titel, n, art.stufe)
            }
        }
    } + Ereignis(art, T, 1, Waechter.SENSOR_BEI_SPERRE.titel, mapOf(BILDSCHIRM to WERT_AUS))
}

/** Jede Zustandszeile, Ausfall und Wochenbericht-Zeile, wie der Wächter sie schreibt. */
private fun zeilen(): List<String> {
    val belegungen = listOf(Sensorbelegung(true, 1), Sensorbelegung(false, 1), null)
    val grund = belegungen.flatMap { k ->
        belegungen.map { m -> SensorWaechter.grundlinientext(Sensorlage(k, m, true, true, 1)) }
    }
    val ende = sitzungen.flatMap { e ->
        listOf(false, true).map { neu -> SensorWaechter.endzeile(Sitzungsende(e.copy(offen = false), neu)) }
    } + SensorWaechter.endzeile(Sitzungsende(sitzungen[2].copy(stufe = null, ausnahme = false)))
    val woche = listOfNotNull(
        SensorWaechter.wochenzeile(grundlinie(), T),
        SensorWaechter.wochenzeile(grundlinie(sitzungen.filter { it.sensor == Sensor.KAMERA }), T),
    )
    val ausfall = listOf(
        "Kamera und Mikrofon nicht lesbar", "Kamera nicht lesbar", "Mikrofon nicht lesbar", "Grundlinie nicht lesbar",
        "Grundlinie nicht schreibbar",
    )
    return grund + ende + woche + ausfall
}

/** F-Kamera/Mikrofon bei Sperre (1.1.0): Detailseite hell/dunkel (Roborazzi), Zustand, Knopf, Reaktionen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h2300dp-mdpi")
class SensorSperreBilderTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun sensorDetail() {
        var dunkel by mutableStateOf(false)
        regel.setContent {
            VigilTheme(dunkel = dunkel) {
                WaechterDetailInhalt(zustand(grundlinie()), Waechter.SENSOR_BEI_SPERRE.name, {}, {}, {})
            }
        }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            val name = "waechter_sensor_${if (d) "dunkel" else "hell"}"
            regel.onRoot().captureRoboImage("src/test/screenshots/$name.png")
        }
    }

    @Test
    fun `Datenschutz-Knopf, Sitzungen, Was tun und Grenzen vorhanden`() {
        regel.setContent {
            VigilTheme(dunkel = false) {
                WaechterDetailInhalt(zustand(grundlinie()), Waechter.SENSOR_BEI_SPERRE.name, {}, {}, {})
            }
        }
        listOf("ss_sitzungen", "ss_tun", "ss_grenzen").forEach { regel.onNodeWithTag(it).performScrollTo() }
        regel.onNodeWithTag("ss_datenschutz").performScrollTo().assertHasClickAction()
    }

    @Test
    fun `Zustand - gemeldete Sitzung WARNUNG, nur Hinweise HINWEIS, keine OK, ohne Grundlinie HINWEIS`() {
        val z = zustand(grundlinie()).zustand(Waechter.SENSOR_BEI_SPERRE)
        assertEquals(StatusStufe.WARNUNG, z.stufe)
        assertEquals(3, z.zahl)
        val hinweise = grundlinie(sitzungen.filter { it.stufe == null || it.stufe == Meldestufe.HINWEIS })
        assertEquals(StatusStufe.HINWEIS, Sensoranzeige.zustand(hinweise).stufe)
        assertEquals(2, Sensoranzeige.zustand(hinweise).zahl)
        assertEquals(StatusStufe.OK, Sensoranzeige.zustand(grundlinie(emptyList())).stufe)
        assertEquals(StatusStufe.HINWEIS, Sensoranzeige.zustand(null).stufe)
        assertEquals(StatusStufe.HINWEIS, zustand(null).zustand(Waechter.SENSOR_BEI_SPERRE).stufe)
    }

    @Test
    fun `Reaktionen - nur Grundmenge, Standard Melden, Gruppe Schadsoftware`() {
        listOf(Ereignisart.KAMERA_BEI_SPERRE, Ereignisart.MIKROFON_BEI_SPERRE).forEach { a ->
            assertEquals(Reaktionstabelle.GRUNDMENGE, Reaktionstabelle.erlaubt(a))
            assertEquals(setOf(Reaktion(Aktion.MELDEN)), Reaktionstabelle.standard(a))
            assertTrue(a in Reaktionenlogik.SCHADSOFTWARE)
            assertTrue(Aktion.PAKETE_PAUSIEREN !in Reaktionenlogik.angebot(a))
        }
    }
}

/**
 * F-Kamera/Mikrofon bei Sperre (1.1.0), englische Oberfläche: Detailseite, Meldung (Benachrichtigung,
 * Meldungsdetail), Zustandszeilen, Ausfälle und Wochenbericht ohne deutsche Reste; deutsch wörtlich die Kern-Texte.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class SensorSperreEnglischTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun texte(inhalt: @Composable () -> Unit): List<String> {
        regel.setContent { VigilTheme(dunkel = false) { inhalt() } }
        regel.waitForIdle()
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    @Test
    fun `Detailseite - alles englisch, Sitzungen, Was tun und Grenzen sichtbar`() {
        val t = texte { WaechterDetailInhalt(zustand(grundlinie()), Waechter.SENSOR_BEI_SPERRE.name, {}, {}, {}) }
        pruefeAlle(t.map { it to it })
        assertTrue(t.toString(), "Camera/microphone while locked" in t)
        assertTrue(t.toString(), "State: 3 sessions while locked reported (30 days)" in t)
        assertTrue(t.toString(), t.any { it.endsWith(" · Microphone · 12 min 34 s") })
        assertTrue(t.toString(), "screen off · call: no · muted: no · reported as danger" in t)
        assertTrue(t.toString(), "screen on only · call: no · logged as notice" in t)
        assertTrue(t.toString(), "screen off · call: yes · muted: no · not reported (call)" in t)
        assertTrue(t.toString(), "screen off · call: unknown · muted: yes · reported as warning" in t)
        assertTrue(t.toString(), "Source: microphone, voice recognition" in t)
        assertTrue(t.toString(), t.any { it.endsWith(" · Camera · 1 min · ongoing") })
        assertTrue(t.toString(), "Open privacy settings" in t)
        assertTrue(t.toString(), t.any { it.startsWith("Android does not tell Vigil which app uses the camera") })
        assertTrue(t.toString(), t.any { "Turn off the camera when locked" in it && "Mute the microphone when" in it })
    }

    @Test
    fun `Meldung - jede Form englisch in Benachrichtigung und Meldungsdetail, deutsch woertlich`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val paare = meldungen().flatMap { e ->
            val m = Benachrichtigungstexte.meldung(en, e)
            assertEquals(Meldetexte.fuer(e), Benachrichtigungstexte.meldung(de, e))
            // Deutsch: der Satz aus Ressourcen gleich dem Kern-Text, auch „Was tun“.
            assertEquals("$e", Meldetexte.fuer(e).text, Meldetextlokal.text(e, { r, a -> de.getString(r, *a) }) { it })
            assertEquals(Meldetexte.fuer(e).wasTun, de.getString(Meldetextlokal.wasTun(e)))
            assertNull(m.detail)
            (listOfNotNull(m.titel, m.text, m.wasTun) + Detailfelder.zeilen(e, en, ::englisch))
                .map { e.nutzlast.toString() to it }
        }
        pruefeAlle(paare)
        val e = meldungen().first {
            it.art == Ereignisart.MIKROFON_BEI_SPERRE && it.nutzlast[STUMM] == "ja" &&
                it.nutzlast[BILDSCHIRM] == WERT_AUS && it.nutzlast[ANRUF] == "nein"
        }
        val m = Benachrichtigungstexte.meldung(en, e)
        assertEquals("Microphone used while locked", m.titel)
        assertEquals(
            "An app used the microphone for 2 min 5 s while the device was locked and the screen was off. " +
                "The microphone was muted – the app recorded only silence.",
            m.text,
        )
        val zeilen = Detailfelder.zeilen(e, en, ::englisch)
        assertTrue(zeilen.toString(), "Screen: off" in zeilen && "Duration until alert (s): 125" in zeilen)
        assertTrue(zeilen.toString(), "Call: no" in zeilen && "Microphone muted: yes" in zeilen)
        assertTrue(zeilen.toString(), "Capture source: voice recognition · default microphone" in zeilen)
        val k = Benachrichtigungstexte.meldung(en, meldungen().first { it.art == Ereignisart.KAMERA_BEI_SPERRE })
        assertEquals("Camera used while locked", k.titel)
        assertTrue(k.text, k.text.contains("(screen on – for example the lock screen camera)"))
    }

    @Test
    fun `Zustandszeilen, Ausfall und Wochenbericht englisch, deutsch woertlich`() {
        val z = zeilen()
        val q = Waechter.SENSOR_BEI_SPERRE.titel
        val bericht = z.flatMap { listOf("$q (Zustand): $it", "Zustand – $q: $it", "Ausfall offen – $q: $it") } +
            listOf("Kamera bei Sperre benutzt: 2", "Mikrofon bei Sperre benutzt: 1")
        pruefeAlle(z.map { it to englisch(it) } + bericht.map { it to Berichttexte.zeile(it, ::englisch) })
        assertEquals("Baseline set: camera free, microphone in use", englisch(z[3]))
        assertEquals(
            "Microphone while locked: session ended after 12 min 34 s (with the screen off, reported as danger)",
            englisch(SensorWaechter.endzeile(Sitzungsende(sitzungen[0]))),
        )
        assertEquals(
            "Microphone while locked: session ended with the restart, last seen after 3 min 20 s (with the screen " +
                "off, during a call, not reported (call))",
            englisch(SensorWaechter.endzeile(Sitzungsende(sitzungen[2], neustart = true))),
        )
        assertEquals(
            "Sessions in the last 7 days: camera 2× (1 min 6 s in total), microphone 3× (18 min 14 s in total)",
            englisch(checkNotNull(SensorWaechter.wochenzeile(grundlinie(), T))),
        )
        assertEquals(
            "State – Camera/microphone while locked: Sessions in the last 7 days: camera 2× (1 min 6 s in total), " +
                "microphone 3× (18 min 14 s in total)",
            Berichttexte.zeile("Zustand – $q: ${SensorWaechter.wochenzeile(grundlinie(), T)}", ::englisch),
        )
        assertEquals("Camera and microphone not readable", englisch("Kamera und Mikrofon nicht lesbar"))
        // Deutsch bleibt jede Zeile wörtlich.
        bericht.forEach { assertEquals(it, Berichttexte.zeile(it) { t -> t }) }
    }
}
