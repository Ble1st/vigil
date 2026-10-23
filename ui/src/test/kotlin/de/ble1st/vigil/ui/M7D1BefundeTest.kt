package de.ble1st.vigil.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.navigation.Seite
import de.ble1st.vigil.ui.start.Lage
import de.ble1st.vigil.ui.start.StartInhalt
import de.ble1st.vigil.ui.start.StartViewModel
import de.ble1st.vigil.ui.start.StartZustand
import de.ble1st.vigil.ui.waechter.Waechterlogik
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Befunde aus dem Emulatortest M7 Dl. 1 (Bericht `GERAETETEST-VIGIL-M7-D1-2026-10-08.md`). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp-xhdpi")
class M7D1BefundeTest {
    @get:Rule
    val regel = createComposeRule()

    /** Befund 2: der E-99-Kopf „Achtung – Auswege prüfen.“ hat einen Knopf zur Wächter-Seite. */
    @Test
    fun `Auswege-Kopf fuehrt zu den Waechtern`() {
        val l = Lage(true, false, Stufe.ALLTAG, 0, 1_760_000_000_000L, Kettenbefund.Intakt(3), auswegRot = true)
        val geoeffnet = mutableListOf<Seite>()
        regel.setContent {
            VigilTheme(dunkel = false) { StartInhalt(StartZustand(l, StartViewModel.aussage(l))) { geoeffnet += it } }
        }
        regel.onNodeWithTag("start_auswege").performScrollTo().performClick()
        assertEquals(listOf(Seite.WAECHTER), geoeffnet)
    }

    /** Befund 4: die Wächter-Detailseite „Selbstupdate“ zeigt die SICHERHEIT-Zeilen des Selbstupdates. */
    @Test
    fun `Selbstupdate-Detail zeigt SICHERHEIT-Zeilen`() {
        fun zeile(n: Long, text: String) = Kettenzeile(n, n, n, Eintragstyp.SICHERHEIT.name, text, "", "")
        val zeilen = listOf(
            zeile(1, "Selbstupdate geprüft: erlaubt – 0.8.0 (8) → (9)"),
            zeile(2, "Kiosk beendet"),
            zeile(3, "Selbstupdate installiert: jetzt Version 0.8.0"),
        )
        val l = Waechterlogik.letzte(zeilen, Waechter.SELBSTUPDATE)
        assertEquals(listOf(3L, 1L), l.map { it.first.n })
        assertEquals("Selbstupdate installiert: jetzt Version 0.8.0", l.first().second)
    }
}
