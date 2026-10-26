package de.ble1st.vigil.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.LetzterExport
import de.ble1st.vigil.kern.protokoll.Neubeginn
import de.ble1st.vigil.kern.protokoll.Praefixbefund
import de.ble1st.vigil.kern.protokoll.Vorkette
import de.ble1st.vigil.kern.protokoll.Vorkettenabgleich
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.gemeinsam.Kernaltform
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.navigation.Meldungsziel
import de.ble1st.vigil.ui.navigation.VigilNavigation
import de.ble1st.vigil.ui.protokoll.ExportPruefenInhalt
import de.ble1st.vigil.ui.protokoll.ExportZustand
import de.ble1st.vigil.ui.protokoll.ProtokollDetailInhalt
import de.ble1st.vigil.ui.protokoll.ProtokollInhalt
import de.ble1st.vigil.ui.protokoll.ProtokollZustand
import de.ble1st.vigil.ui.protokoll.Protokollaktionen
import de.ble1st.vigil.ui.start.Start
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

/** Englische Anzeige eines deutschen Kern-Texts (wie `kernText` in englischer Oberfläche). */
private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

private const val KOPF = "aadefe29b4796075559b98013451a12f4f14dc87456241a7afb556a398f987f1"
private const val EXPORT = "0a513f55c1d27b8e4c39a7d0e2f61b84c6d3e9a1b0f7c25d8e4a6b3c9d1f709b"

/** Der Löschvermerk des Feature-Tests 5 (231 Zeilen, Export bis 230, drei Ablagen) in der Form seit 1.1.5. */
private val VERMERK: String = Neubeginn.text(
    Vorkette(
        231, 231L, KOPF, 0,
        listOf(Neubeginn.NETZPROTOKOLL, Neubeginn.NETZVERKEHR, Neubeginn.SPERRVERLAUF),
        LetzterExport(230L, EXPORT),
    ),
)

/**
 * **Feature-Test 5 (1.1.5), Sprache:** der Löschvermerk mit dem Anker des letzten Exports (N-B1) in beiden Sprachen,
 * in der Liste vollständig mit gekürzten Prüfwerten und im Detail übersetzt samt Original (O-1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class FeatureTestFuenfTest {
    @Test
    fun `N-B1 Loeschvermerk mit letztem Export - englisch ohne deutsche Reste, deutsch wortgleich`() {
        assertEquals(
            "Protokoll gelöscht (vorherige Kette: Zeilen 231, letzte Laufnummer 231, Kopf-Hash $KOPF, archivierte " +
                "Ketten 0, letzter Export bis Laufnummer 230 mit Kopf-Hash $EXPORT) – mit gelöscht: Netzprotokoll, " +
                "Auswertung „Netzverkehr“, Sperrverlauf",
            VERMERK,
        )
        assertEquals(VERMERK, Kernaltform.umschreiben(VERMERK))
        assertEquals(
            "Log deleted (previous chain: entries 231, last entry number 231, head hash $KOPF, archived chains 0, " +
                "last export up to entry 230 with head hash $EXPORT) – also deleted: network log, “Network traffic” " +
                "analysis, lock history",
            englisch(VERMERK),
        )
    }

    @Test
    fun `O-1 Liste - Loeschvermerk ganz, Pruefwerte gekuerzt, andere Zeilen wie bisher`() {
        val z = Beispielprotokoll.zeile(1, Eintragstyp.SICHERHEIT, VERMERK)
        val en = ProtokollZustand.kurz(z, kern = ::englisch)
        assertEquals(
            "Log deleted (previous chain: entries 231, last entry number 231, head hash aadefe29b479…, archived " +
                "chains 0, last export up to entry 230 with head hash 0a513f55c1d2…) – also deleted: network log, " +
                "“Network traffic” analysis, lock history",
            en,
        )
        val de = ProtokollZustand.kurz(z, kern = Kernaltform::umschreiben)
        assertTrue(de, de.endsWith("– mit gelöscht: Netzprotokoll, Auswertung „Netzverkehr“, Sperrverlauf"))
        assertTrue(de, "Kopf-Hash aadefe29b479…," in de && KOPF !in de)
        // Andere lange Sicherheitszeilen bleiben bei 140 Zeichen gekürzt (unverändert).
        val lang = Beispielprotokoll.zeile(2, Eintragstyp.SICHERHEIT, "Export geschrieben (" + "x".repeat(200) + ")")
        assertEquals(141, ProtokollZustand.kurz(lang, kern = ::englisch).length)
    }

    @Test
    fun `O-1 Detail - uebersetzt nur Sicherheitszeilen mit Vorlage, sonst kein Zusatz`() {
        val z = Beispielprotokoll.zeile(1, Eintragstyp.SICHERHEIT, VERMERK)
        assertEquals(englisch(VERMERK), ProtokollZustand.inhaltUebersetzt(z, ::englisch))
        assertNull(ProtokollZustand.inhaltUebersetzt(z, Kernaltform::umschreiben))
        val pin = Beispielprotokoll.zeile(2, Eintragstyp.SICHERHEIT, "Vigil-PIN falsch (Fehlversuch 1)")
        assertNull(ProtokollZustand.inhaltUebersetzt(pin, ::englisch))
        val bericht = Beispielprotokoll.zeile(3, Eintragstyp.BERICHT, VERMERK)
        assertNull(ProtokollZustand.inhaltUebersetzt(bericht, ::englisch))
    }
}

/** **O-1 (Feature-Test 5, 1.1.5):** Seite „Protokoll“ – Liste und Detail des Löschvermerks in beiden Sprachen. */
@RunWith(RobolectricTestRunner::class)
class FeatureTestFuenfProtokollTest {
    @get:Rule
    val regel = createComposeRule()

    private val zeilen = listOf(
        Beispielprotokoll.zeile(1, Eintragstyp.SICHERHEIT, VERMERK),
        Beispielprotokoll.zeile(2, Eintragstyp.SICHERHEIT, "Vigil-PIN falsch (Fehlversuch 1)"),
    )

    @Test
    @Config(qualifiers = "en-w411dp-h2000dp-xhdpi")
    fun `Liste und Detail englisch - mit gelöschte Ablagen lesbar, Original darunter`() {
        val z = ProtokollZustand(zeilen, true, Kettenbefund.Intakt(2), detail = zeilen.first())
        regel.setContent { VigilTheme(dunkel = false) { ProtokollInhalt(z, {}, Protokollaktionen()) } }
        regel.onNodeWithTag("zeile_1")
            .assertTextContains("head hash aadefe29b479…, archived chains 0", substring = true)
            .assertTextContains("also deleted: network log, “Network traffic” analysis, lock history", substring = true)
        regel.onNodeWithTag("detail_1").assertExists()
        regel.onNodeWithText(englisch(VERMERK)).assertExists()
        regel.onNodeWithText("Original (log)").assertExists()
        regel.onNodeWithText(VERMERK).assertExists()
        regel.onNodeWithText("Vigil-PIN falsch (Fehlversuch 1)").assertExists()
    }

    @Test
    @Config(qualifiers = "de-w411dp-h2000dp-xhdpi")
    fun `Detail deutsch - nur der gespeicherte Text, kein Original-Zusatz`() {
        val z = ProtokollZustand(zeilen, true, Kettenbefund.Intakt(2), detail = zeilen.first())
        regel.setContent { VigilTheme(dunkel = false) { ProtokollInhalt(z, {}, Protokollaktionen()) } }
        regel.onNodeWithTag("zeile_1").assertTextContains(
            "mit gelöscht: Netzprotokoll, Auswertung „Netzverkehr“, Sperrverlauf",
            substring = true,
        )
        regel.onNodeWithText(VERMERK).assertExists()
        regel.onNodeWithText("Original (Protokoll)").assertDoesNotExist()
    }
}

private const val EXPORTZEILE =
    "Export geschrieben (signiert, 1 Zeilen bis Laufnummer 1, 0 Archive, Manifest 7df86b8fb537…)"

/** **O-1:** Referenzbilder des Löschvermerks (englisch) – Zeile der Liste und Detail. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class FeatureTestFuenfBilderTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun liste() {
        val zeilen = listOf(
            Beispielprotokoll.zeile(1, Eintragstyp.SICHERHEIT, VERMERK),
            Beispielprotokoll.zeile(2, Eintragstyp.SICHERHEIT, EXPORTZEILE),
        )
        val z = ProtokollZustand(zeilen, true, Kettenbefund.Intakt(2))
        regel.setContent { VigilTheme(dunkel = false) { ProtokollInhalt(z, {}, Protokollaktionen()) } }
        regel.zeichneFrame()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onRoot().captureRoboImage("src/test/screenshots/protokoll_loeschvermerk_en.png")
    }

    @Test
    fun detail() {
        val k = Beispielprotokoll.zeile(1, Eintragstyp.SICHERHEIT, VERMERK)
        regel.setContent {
            VigilTheme(dunkel = false) {
                Surface(color = MaterialTheme.colorScheme.surface) { ProtokollDetailInhalt(k, Modifier.padding(16.dp)) }
            }
        }
        regel.zeichneFrame()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onRoot().captureRoboImage("src/test/screenshots/protokoll_detail_loeschvermerk_en.png")
    }
}

/** **N-B1:** die Stufen des Abgleichs mit dem Löschvermerk auf der Seite „Export prüfen“ (englisch). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class FeatureTestFuenfExportTest {
    @get:Rule
    val regel = createComposeRule()

    private fun praefix(p: Praefixbefund) {
        val z = ExportZustand(befund = M6Beispiele.intakt.copy(praefix = p), geprueft = true)
        regel.setContent { VigilTheme(dunkel = false) { ExportPruefenInhalt(z, {}, {}) } }
    }

    @Test
    fun `passt - vollstaendig bis zur Loeschung`() {
        praefix(Praefixbefund.AusVorkette(230, Vorkettenabgleich.PASST, 0L))
        regel.onNodeWithTag("ex_praefix").assertTextContains(
            "up to entry 230, complete up to the deletion (at most its own export note followed); matches the " +
                "deletion note",
            substring = true,
        )
    }

    @Test
    fun `Luecke - Zahl der fehlenden Zeilen, Einzahl`() {
        praefix(Praefixbefund.AusVorkette(6, Vorkettenabgleich.LUECKE, 1L))
        regel.onNodeWithTag("ex_praefix").assertTextContains(
            "but 1 more entry was written after it (besides its export note) and is missing here",
            substring = true,
        )
    }

    @Test
    fun `aelterer Export - nicht pruefbar mit Zahl, Mehrzahl`() {
        praefix(Praefixbefund.AusVorkette(3, Vorkettenabgleich.UNBELEGT, 16L))
        regel.onNodeWithTag("ex_praefix").assertTextContains(
            "up to entry 3; 16 more entries followed until the deletion. The deletion note does not name entry 3",
            substring = true,
        )
    }

    @Test
    fun `fremde Kette und Vermerk ohne Ende`() {
        praefix(Praefixbefund.AusVorkette(9, Vorkettenabgleich.WIDERSPRICHT, null))
        regel.onNodeWithTag("ex_praefix")
            .assertTextContains("does not match the deletion note", substring = true)
            .assertTextContains("(another chain or altered)", substring = true)
    }
}

/**
 * **O-4 (Feature-Test 5, 1.1.5):** Meldeziele legen sich nicht mehr übereinander – nach beliebig vielen bleibt
 * „Startseite → Ziel“, ein Zurück führt zur Startseite, und die beginnt oben (1.1.4, M-1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h640dp-xxhdpi")
class FeatureTestFuenfNavigationTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `viele Meldeziele - ein Zurueck zur Startseite, die oben beginnt`() {
        val ui = TestOberflaeche().apply {
            stufe = Stufe.FESTUNG
            abgeschlossen = true
            ausfaelle = listOf(Waechter.BOOT_INTEGRITAET)
        }
        lateinit var nav: NavHostController
        var ziel by mutableStateOf<Meldungsziel?>(null)
        regel.setContent {
            nav = rememberNavController()
            VigilTheme(dunkel = false) { VigilNavigation(ui, nav = nav, ziel = ziel) }
        }
        regel.waitForIdle()
        // Die Startseite nach unten scrollen – die Rückkehr muss trotzdem oben beginnen.
        val scroll = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        regel.onNode(scroll).performTouchInput { swipeUp() }
        regel.waitForIdle()
        val ziele = listOf(Meldeziel.MELDUNGEN) + Waechter.entries.take(12).map { Meldeziel.waechter(it.name) } +
            listOf(Meldeziel.APPS, Meldeziel.EXPORT, Meldeziel.MELDUNGEN, Meldeziel.waechter(Waechter.UHR.name))
        ziele.forEachIndexed { i, z ->
            regel.runOnIdle { ziel = Meldungsziel(z, i + 1L) }
            regel.waitForIdle()
            val vorher = nav.previousBackStackEntry?.destination
            assertTrue("nach $z: unter dem Ziel liegt ${vorher?.route}", vorher?.hasRoute<Start>() == true)
        }
        assertFalse(nav.currentBackStackEntry?.destination?.hasRoute<Start>() == true)
        regel.runOnIdle { nav.popBackStack() }
        regel.waitForIdle()
        assertTrue(nav.currentBackStackEntry?.destination?.hasRoute<Start>() == true)
        assertNull(nav.previousBackStackEntry)
        val oben = regel.onNode(scroll).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertEquals(0f, oben.value(), 0f)
    }
}
