package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Schrittbericht
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.plan.Planschritt
import de.ble1st.vigil.ui.gemeinsam.Ergebnisband
import de.ble1st.vigil.ui.gemeinsam.Schrittzaehlung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * B-4 (Emulatortest 23.10.2026): „Angewendet“ zählt nur gesetzte und schon wirksame Schritte; gescheiterte, nicht
 * unterstützte und nach einem Teilabbruch nicht ausgeführte stehen getrennt da (vorher: `schritte.size` als
 * „Applied steps“ trotz `SCHRITT FEHLER private_dns_enforced`).
 */
@RunWith(RobolectricTestRunner::class)
class ErgebnisbandTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun schritt(id: String, e: Schrittergebnis) =
        Schrittbericht(Planschritt(KatalogId(id), an = true, unterstuetzt = true, geraetNoetig = true), e)

    private val quad9 = Ergebnis.Ausgefuehrt(
        listOf(
            schritt("strong_auth_timeout", Schrittergebnis.GESETZT),
            schritt("private_dns_enforced", Schrittergebnis.FEHLER),
            schritt("max_time_to_lock", Schrittergebnis.NICHT_AUSGEFUEHRT),
            schritt("frp_policy", Schrittergebnis.NICHT_UNTERSTUETZT),
            schritt("dhcp_hostname", Schrittergebnis.UNLESBAR),
        ),
        sollBestaetigt = false,
        abbruch = "Setzen fehlgeschlagen: private_dns_enforced",
    )

    @Test
    fun `Zaehlung nach Schrittergebnis - Fehler nie als angewendet`() {
        val z = Schrittzaehlung.aus(quad9)
        assertEquals(Schrittzaehlung(1, 1, 1, 1, 1, abgebrochen = true), z)
        assertTrue(z.abgelehnt)
        assertFalse(z.nurNichtUnterstuetzt)
        val frp = Ergebnis.Ausgefuehrt(listOf(schritt("frp_policy", Schrittergebnis.NICHT_UNTERSTUETZT)), true)
        assertTrue(Schrittzaehlung.aus(frp).nurNichtUnterstuetzt)
        assertEquals(0, Schrittzaehlung.aus(frp).angewendet)
    }

    @Test
    fun `Band nennt Gescheitertes, nicht Unterstuetztes, nicht Ausgefuehrtes und den Teilabbruch`() {
        regel.setContent { VigilTheme(dunkel = false) { Ergebnisband(quad9) } }
        val a = regel.activity
        val zeile = listOf(
            a.getString(R.string.schutz_ergebnis, 1, 1),
            a.getString(R.string.schutz_ergebnis_gescheitert, 1),
            a.getString(R.string.schutz_ergebnis_nicht_unterstuetzt, 1),
            a.getString(R.string.schutz_ergebnis_nicht_ausgefuehrt, 1),
        ).joinToString(" · ")
        regel.onNodeWithText(zeile).assertExists()
        regel.onNodeWithText(a.getString(R.string.schutz_ergebnis_abbruch)).assertExists()
    }

    @Test
    fun `ohne Fehler nur die bekannte Zeile`() {
        val ok = Ergebnis.Ausgefuehrt(listOf(schritt("camera_dpm", Schrittergebnis.GESETZT)), true)
        regel.setContent { VigilTheme(dunkel = false) { Ergebnisband(ok) } }
        regel.onNodeWithText(regel.activity.getString(R.string.schutz_ergebnis, 1, 0)).assertExists()
        regel.onNodeWithText(regel.activity.getString(R.string.schutz_ergebnis_abbruch)).assertDoesNotExist()
    }
}
