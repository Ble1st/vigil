package de.ble1st.vigil.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.update.Paketstand
import de.ble1st.vigil.kern.update.Updatelage
import de.ble1st.vigil.kern.update.Updateregel
import de.ble1st.vigil.kern.update.Updateregeln
import de.ble1st.vigil.kern.waechter.Appbefund
import de.ble1st.vigil.kern.waechter.Ausweg
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.einstellungen.UpdateInhalt
import de.ble1st.vigil.ui.einstellungen.UpdateZustand
import de.ble1st.vigil.ui.einstellungen.Updatebild
import de.ble1st.vigil.ui.gemeinsam.Kerntexte
import de.ble1st.vigil.ui.protokoll.SicherheitsprotokollInhalt
import de.ble1st.vigil.ui.protokoll.SicherheitsprotokollZustand
import de.ble1st.vigil.ui.schutz.AppsInhalt
import de.ble1st.vigil.ui.schutz.AppsZustand
import de.ble1st.vigil.ui.schutz.Appsaktionen
import de.ble1st.vigil.ui.schutz.KatalogInhalt
import de.ble1st.vigil.ui.schutz.SchutzZustand
import de.ble1st.vigil.ui.schutz.Stufenlogik
import de.ble1st.vigil.ui.waechter.KioskFlaechenInhalt
import de.ble1st.vigil.ui.waechter.KioskFlaechenModell
import de.ble1st.vigil.ui.waechter.KioskFlaechenZustand
import de.ble1st.vigil.ui.waechter.MeldungenInhalt
import de.ble1st.vigil.ui.waechter.MeldungenZustand
import de.ble1st.vigil.ui.waechter.Meldungsaktionen
import de.ble1st.vigil.ui.waechter.WaechterInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import de.ble1st.vigil.ui.waechter.Waechterlogik
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

/**
 * Deutsche Locale (Standard der Tests): die Zuordnung `Kerntexte` liefert **genau** die Kern-Texte – ändert `:kern`
 * einen Titel oder Befundtext, ohne `strings_kerntexte.xml` nachzuziehen, wird das hier rot (und nicht erst im UI).
 */
@RunWith(RobolectricTestRunner::class)
class KerntexteDeutschTest {
    private fun s(id: Int) = Kontext.getString(id)

    @Test
    fun `Waechter, Auswege, Befunde, Regeln - deutsche Ressource gleich Kern-Text`() {
        Waechter.entries.forEach { assertEquals(it.name, it.titel, s(Kerntexte.waechter(it))) }
        Ausweg.entries.forEach { assertEquals(it.name, it.titel, s(Kerntexte.ausweg(it))) }
        Appbefund.entries.forEach { assertEquals(it.name, it.text, s(Kerntexte.appbefund(it))) }
        Updateregel.entries.forEach { assertEquals(it.name, it.titel, s(Kerntexte.updateregel(it))) }
    }

    @Test
    fun `Meldetitel - deutsche Ressource gleich Kern-Titel (feste und benannte Titel)`() {
        Ereignisart.entries.forEach { art ->
            val e = Ereignis(art, 1, 1, "Quelle", art.pflicht.associateWith { "x" } + ("name" to "Fremd-App"))
            val lokal = Kerntexte.meldetitel(e) ?: return@forEach
            val text = lokal.arg?.let { s(lokal.res).format(it) } ?: s(lokal.res)
            assertEquals(art.name, Meldetexte.fuer(e).titel, text)
        }
        // Konto: beide Richtungen
        listOf("hinzu", "weg").forEach { r ->
            val e = Ereignis(Ereignisart.KONTO_GEAENDERT, 1, 1, "Konten", mapOf("richtung" to r, "name" to "a@b.c"))
            assertEquals(Meldetexte.fuer(e).titel, s(checkNotNull(Kerntexte.meldetitel(e)).res))
        }
    }

    @Test
    fun `Regeltexte - jeder feste Kern-Text hat eine Ressource, Wertetexte bleiben Fallback`() {
        val inst = Paketstand("de.ble1st.vigil", 7, "0.7.0", setOf("AA"))
        fun lage(d: Boolean?, k: Paketstand?) = Updateregeln.pruefen(
            Updatelage("de.ble1st.vigil", inst, k, 10, "AB".repeat(32), d, false),
        )
        // Verletzte und erfüllte feste Texte
        val texte = (lage(true, null).regeln + lage(false, null).regeln + lage(null, null).regeln).map { it.text }
        texte.mapNotNull { Kerntexte.regeltext(it) }.forEach { assertTrue(s(it).isNotBlank()) }
        assertEquals("ja", s(checkNotNull(Kerntexte.regeltext("ja"))))
        assertEquals(null, Kerntexte.regeltext("Version 0.7.0 (7) → 0.8.0 (8)"))
    }

    @Test
    fun `Kiosk-Fehlertexte - nie ein Klassenname`() {
        val ergebnisse = listOf(
            Ergebnis.Verweigert("x"),
            Ergebnis.Abgebrochen("x"),
            Ergebnis.BrauchtFrischePin(emptySet()),
        )
        ergebnisse.forEach {
            val t = s(KioskFlaechenModell.fehlertext(it))
            assertTrue(t, t.startsWith("Beenden nicht möglich"))
            assertTrue(t, !t.contains("Ergebnis") && !t.contains("Verweigert"))
        }
    }
}

/** Englische Locale: die Seiten zeigen englische Anzeigetexte, wo `Kerntexte` eine Zuordnung hat. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class KerntexteEnglischTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun inhalt(block: @androidx.compose.runtime.Composable () -> Unit) =
        regel.setContent { VigilTheme(dunkel = false) { block() } }

    private fun anzahl(text: String, substring: Boolean = false) =
        regel.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().size

    private fun s(id: Int) = Kontext.getString(id)

    @Test
    fun `Ressourcen - englisch unterscheidet sich vom Kern-Text und ist nicht leer`() {
        assertEquals("Accessibility services", s(Kerntexte.waechter(Waechter.BEDIENUNGSHILFEN)))
        assertEquals("Screen lock", s(Kerntexte.waechter(Waechter.DISPLAYSPERRE)))
        assertEquals("Identical signing certificate", s(Kerntexte.updateregel(Updateregel.ZERTIFIKAT)))
        assertEquals("was installed without an app store", s(Kerntexte.appbefund(Appbefund.SIDELOAD)))
        assertEquals("Recovery codes", s(Kerntexte.ausweg(Ausweg.CODES)))
        // Jede Zuordnung ist belegt und – bis auf gleiche Wörter – übersetzt.
        val gleichBleibend = setOf(Waechter.KIOSK, Waechter.DNS_GESUNDHEIT)
        Waechter.entries.forEach {
            val t = s(Kerntexte.waechter(it))
            assertTrue(it.name, t.isNotBlank())
            if (it !in gleichBleibend) assertNotEquals(it.name, it.titel, t)
        }
    }

    @Test
    fun `Waechter-Seite - Namen englisch, kein deutscher Kern-Titel`() {
        val z = WaechterZustand(M4Beispiele.waechter, gelesen = true)
        inhalt { WaechterInhalt(z, {}, {}, {}, {}) }
        assertTrue(anzahl("Accessibility services") > 0)
        assertEquals(0, anzahl("Bedienungshilfen"))
        assertEquals(0, anzahl("Geräteadministratoren"))
    }

    @Test
    fun `Meldungen-Seite - Titel und Quelle englisch`() {
        val m = Waechterlogik.meldungen(M4Beispiele.zeilen)
        inhalt { MeldungenInhalt(MeldungenZustand(m, true), {}, Meldungsaktionen()) }
        assertTrue("Titel", anzahl("New notification access", substring = true) > 0)
        assertTrue("Quelle", anzahl("Notification access", substring = true) > 0)
        assertEquals(0, anzahl("Neuer Benachrichtigungszugriff", substring = true))
    }

    @Test
    fun `Apps-Seite - Befund-Kategorie englisch`() {
        val z = AppsZustand(M4Beispiele.apps, gelesen = true, detail = M4Beispiele.app.paket)
        inhalt { AppsInhalt(z, {}, Appsaktionen()) }
        assertTrue(anzahl("was installed without an app store", substring = true) > 0)
        assertEquals(0, anzahl("wurde ohne App-Store installiert", substring = true))
    }

    @Test
    fun `Update-Seite - Regeltitel englisch`() {
        val inst = Paketstand("de.ble1st.vigil", 7, "0.7.0", setOf("AA"))
        val kandidat = inst.copy(versionCode = 8, versionName = "x")
        val p = Updateregeln.pruefen(
            Updatelage("de.ble1st.vigil", inst, kandidat, 10, "AB".repeat(32), true, false),
        )
        val b = Updatebild("0.7.0", 7, true, p, letztes = null, start = null, sitzungOffen = false)
        inhalt { UpdateInhalt(UpdateZustand(b, gelesen = true), {}, {}, {}, {}) }
        assertTrue(anzahl("Identical signing certificate", substring = true) > 0)
        assertTrue("fester Text", anzahl("Vigil is Device Owner: yes", substring = true) > 0)
        assertEquals(0, anzahl("Identisches Signaturzertifikat", substring = true))
    }

    @Test
    fun `Kiosk-Flaeche - Fehler als verstaendlicher englischer Text`() {
        val z = KioskFlaechenZustand(fehler = KioskFlaechenModell.fehlertext(Ergebnis.Verweigert("x")))
        inhalt { KioskFlaechenInhalt(z, {}, {}) }
        assertTrue(anzahl("Exiting not possible: Vigil rejected", substring = true) > 0)
        assertEquals(0, anzahl("Verweigert", substring = true))
    }

    private fun schutz(): SchutzZustand {
        val ui = TestOberflaeche().apply { wahl = Richtlinienwahl(Stufe.FESTUNG) }
        val l = checkNotNull(runBlocking { ui.schutzlage() })
        return SchutzZustand(l, true, Stufenlogik.entwurf(l.wahl).copy(stufe = Stufe.ALLTAG, adbSperre = false))
    }

    private fun zustand(erwartet: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, erwartet)

    @Test
    fun `Katalog - Experte-Zeile sagt ihren Zustand an (Eingeklappt, dann Ausgeklappt)`() {
        inhalt { KatalogInhalt(schutz(), {}) {} }
        regel.onNodeWithTag("experte_kopf").performScrollTo().assert(zustand("Collapsed"))
        regel.onNodeWithTag("experte_kopf").performClick()
        regel.onNodeWithTag("experte_kopf").assert(zustand("Expanded"))
    }

    @Test
    fun `Sicherheitsprotokoll - Zeile mit Einzelheiten sagt ihren Zustand an, auch nur mit Android-Kennung`() {
        inhalt { SicherheitsprotokollInhalt(SicherheitsprotokollZustand(M4Beispiele.sicherheit, true), {}, {}, {}, {}) }
        fun zeile(id: Int) = hasTestTag("sp_$id" + "_" + ((M4Beispiele.T + id * 1000) * 1_000_000L))
        // Eintrag 2 (ADB_SHELL_CMD, Daten „ls“) klappt auf. D-2 (Nachtest 2): auch Eintrag 3 (KEYGUARD_DISMISSED, ohne
        // Daten) hat jetzt Einzelheiten – die beschriftete Android-Kennung, die nicht mehr in der Kurzzeile steht.
        regel.onNode(zeile(2)).performScrollTo().assert(zustand("Collapsed"))
        regel.onNode(zeile(2)).performClick()
        regel.onNode(zeile(2)).assert(zustand("Expanded"))
        regel.onNode(zeile(3)).performScrollTo().assert(zustand("Collapsed"))
        regel.onNode(zeile(3)).performClick()
        regel.onNode(zeile(3)).assert(zustand("Expanded"))
        regel.onNodeWithText("Android identifier: TAG_KEYGUARD_DISMISSED", substring = true).assertExists()
    }
}
