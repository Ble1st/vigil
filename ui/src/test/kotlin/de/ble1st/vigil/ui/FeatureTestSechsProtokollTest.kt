package de.ble1st.vigil.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.ui.protokoll.ProtokollInhalt
import de.ble1st.vigil.ui.protokoll.ProtokollZustand
import de.ble1st.vigil.ui.protokoll.Protokollaktionen
import de.ble1st.vigil.ui.protokoll.Typfilter
import de.ble1st.vigil.ui.protokoll.typWort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Anzeigenamen der Eintragstypen (Zeilenkopf der Liste) – englisch. */
private val TYP_EN: Map<Eintragstyp, String> = mapOf(
    Eintragstyp.VORGANG to "Change",
    Eintragstyp.SCHRITT to "Change step",
    Eintragstyp.EREIGNIS to "Event",
    Eintragstyp.ZUSAMMENFASSUNG to "Summary",
    Eintragstyp.WAECHTER to "Watchdog",
    Eintragstyp.REAKTION to "Reaction",
    Eintragstyp.KUERZUNG to "Truncation",
    Eintragstyp.BERICHT to "Report",
    Eintragstyp.SELBSTTEST to "Self-test",
    Eintragstyp.SICHERHEIT to "Security",
)

/** Dieselben deutsch. */
private val TYP_DE: Map<Eintragstyp, String> = mapOf(
    Eintragstyp.VORGANG to "Änderung",
    Eintragstyp.SCHRITT to "Änderungsschritt",
    Eintragstyp.EREIGNIS to "Ereignis",
    Eintragstyp.ZUSAMMENFASSUNG to "Zusammenfassung",
    Eintragstyp.WAECHTER to "Wächter",
    Eintragstyp.REAKTION to "Reaktion",
    Eintragstyp.KUERZUNG to "Kürzung",
    Eintragstyp.BERICHT to "Bericht",
    Eintragstyp.SELBSTTEST to "Selbsttest",
    Eintragstyp.SICHERHEIT to "Sicherheit",
)

/**
 * **P-B2 (Feature-Test 6, 1.1.6):** der Typ im Detail einer Protokollzeile steht mit demselben Anzeigenamen wie im
 * Zeilenkopf der Liste und im Filter – für **alle** [Eintragstyp]en, en und de. Bis 1.1.5 zeigte das Detail den rohen
 * Namen („Type SICHERHEIT“, „Type REAKTION“, „Typ EREIGNIS“).
 */
@RunWith(RobolectricTestRunner::class)
class FeatureTestSechsProtokollTest {
    @get:Rule
    val regel = createComposeRule()

    private val kontext: Context get() = ApplicationProvider.getApplicationContext()

    /** Je Typ eine Zeile; der Inhalt nennt keinen Typnamen. */
    private val zeilen = Eintragstyp.entries.map { t -> Beispielprotokoll.zeile(t.ordinal + 1L, t, "z${t.ordinal}") }

    @Test
    @Config(qualifiers = "en-w411dp-h2000dp-xhdpi")
    fun `englisch - Typ im Detail wie in Liste und Filter, alle Typen`() = pruefen(TYP_EN, "Type")

    @Test
    @Config(qualifiers = "de-w411dp-h2000dp-xhdpi")
    fun `deutsch - Typ im Detail wie in Liste und Filter, alle Typen`() = pruefen(TYP_DE, "Typ")

    @Test
    fun `unbekannter Typ einer spaeteren Version bleibt stehen`() {
        assertEquals(null, typWort("SPAETER"))
        Eintragstyp.entries.forEach { t -> assertEquals(typWort(t), typWort(t.name)) }
        assertEquals("ein Wort je Typ", Eintragstyp.entries.size, Eintragstyp.entries.map(::typWort).toSet().size)
    }

    private fun pruefen(woerter: Map<Eintragstyp, String>, feld: String) {
        assertEquals("jeder Typ hat ein erwartetes Wort", Eintragstyp.entries.toSet(), woerter.keys)
        Eintragstyp.entries.forEach { t -> assertEquals(t.name, woerter.getValue(t), kontext.getString(typWort(t))) }
        // Filter: eine Gruppe mit genau einem Typ (Sicherheit) heißt wie der Typ.
        Typfilter.entries.filter { it.typen.size == 1 }.forEach { f ->
            assertEquals(f.name, kontext.getString(typWort(f.typen.single())), kontext.getString(f.titel))
        }
        var z by mutableStateOf(ProtokollZustand(zeilen, true, Kettenbefund.Intakt(zeilen.size)))
        regel.setContent { VigilTheme(dunkel = false) { ProtokollInhalt(z, {}, Protokollaktionen()) } }
        zeilen.forEach { k ->
            val t = Eintragstyp.valueOf(k.typ)
            val wort = woerter.getValue(t)
            // Liste: Zeilenkopf „#n · Zeit · Wort“.
            val kopf = regel.onNodeWithTag("zeile_${k.n}").fetchSemanticsNode()
                .config[SemanticsProperties.Text].first().text
            assertTrue(kopf, kopf.endsWith(" · $wort"))
            // Detail: dasselbe Wort neben „Type“/„Typ“, nie der rohe Name.
            regel.runOnIdle { z = z.copy(detail = k) }
            regel.waitForIdle()
            val imDetail = hasAnyAncestor(hasTestTag("detail_${k.n}"))
            regel.onNode(hasText(feld) and imDetail).assertExists()
            regel.onNode(hasText(wort) and imDetail).assertExists()
            regel.onNode(hasText(t.name) and imDetail).assertDoesNotExist()
        }
    }
}
