package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.bericht.Exportgrund
import de.ble1st.vigil.kern.protokoll.Dateifehler
import de.ble1st.vigil.kern.protokoll.Exportbefund
import de.ble1st.vigil.kern.protokoll.Exporturteil
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Praefixbefund
import de.ble1st.vigil.kern.protokoll.Signaturbefund
import de.ble1st.vigil.ui.protokoll.ExportInhalt
import de.ble1st.vigil.ui.protokoll.ExportPruefenInhalt
import de.ble1st.vigil.ui.protokoll.ExportZustand
import de.ble1st.vigil.ui.protokoll.Exportbild
import de.ble1st.vigil.ui.protokoll.WochenberichtInhalt
import de.ble1st.vigil.ui.protokoll.WochenberichtZustand
import de.ble1st.vigil.ui.waechter.WaechterInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Compose auf Robolectric (M6 Dl. 3): Export, ExportPruefen (D2-1), Wochenbericht, Kiosk-Weg (D1-1), Rückmeldung. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h4000dp-xhdpi")
class M6ComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun inhalt(block: @androidx.compose.runtime.Composable () -> Unit) =
        regel.setContent { VigilTheme(dunkel = false) { block() } }

    @Test
    fun `Export - Stand, Knoepfe, Rueckmeldung unten verankert`() {
        var exportiert = 0
        val z = ExportZustand(bild = M6Beispiele.exportbild, gelesen = true, meldung = R.string.ex_geschrieben)
        inhalt { ExportInhalt(z, {}, { exportiert++ }, {}, {}) }
        regel.onNodeWithTag("ex_meldung").assertExists()
        regel.onNodeWithText(regel.activity.getString(R.string.ex_geschrieben)).assertExists()
        regel.onNodeWithTag("ex_exportieren").performScrollTo().performClick()
        assertEquals(1, exportiert)
    }

    @Test
    fun `ExportPruefen intakt zeigt Signatur gueltig und Praefix`() {
        inhalt { ExportPruefenInhalt(ExportZustand(befund = M6Beispiele.intakt, geprueft = true), {}, {}) }
        regel.onNodeWithTag("ex_urteil").assertExists()
        regel.onNodeWithTag("ex_signatur").assertTextContains("gültig", substring = true)
        regel.onNodeWithTag("ex_praefix").assertTextContains("48", substring = true)
    }

    /** M6-D2 Befund 1: bei BRUCH weder „Teil der heutigen Kette“ noch eine schlichte „gültig“-Signatur. */
    @Test
    fun `ExportPruefen Bruch - Praefix nicht verlaesslich, Signatur nur Manifest`() {
        val bruch = M6Beispiele.intakt.copy(
            urteil = Exporturteil.BRUCH,
            kette = Kettenbefund.Bruch(7, "MAC passt nicht"),
            dateifehler = listOf(Dateifehler("protokoll.jsonl", "verändert")),
        )
        inhalt { ExportPruefenInhalt(ExportZustand(befund = bruch, geprueft = true), {}, {}) }
        regel.onNodeWithTag("ex_praefix").assertTextContains("nicht verlässlich", substring = true)
        regel.onNodeWithTag("ex_signatur").assertTextContains("nur das Manifest", substring = true)
        regel.onNodeWithTag("ex_praefix").assertTextContains("nicht verlässlich", substring = true)
    }

    @Test
    fun `Wochenbericht - aktueller Bericht mit Hinweisen, Verlauf, Jetzt erstellen`() {
        var erstellt = 0
        val z = WochenberichtZustand(berichte = M6Beispiele.berichte, gelesen = true)
        inhalt { WochenberichtInhalt(z, {}) { erstellt++ } }
        regel.onNodeWithTag("wb_aktuell").assertExists()
        regel.onNodeWithText("Hinweise der Woche").assertExists()
        regel.onNodeWithText("Uhr verstellt: 2×", substring = true).assertExists()
        regel.onNodeWithTag("wb_verlauf").assertExists()
        regel.onNodeWithTag("wb_erstellen").performClick()
        assertEquals(1, erstellt)
    }

    @Test
    fun `Wochenbericht - noch keiner`() {
        inhalt { WochenberichtInhalt(WochenberichtZustand(berichte = emptyList(), gelesen = true), {}) {} }
        regel.onNodeWithText(regel.activity.getString(R.string.wb_keiner)).assertExists()
    }

    /** M6-D1 Befund 1: die Wächter-Seite führt zur Seite Kiosk. */
    @Test
    fun `Waechter-Seite fuehrt zum Kiosk`() {
        var kiosk = 0
        val z = WaechterZustand(M4Beispiele.waechter, gelesen = true)
        inhalt { WaechterInhalt(z, {}, {}, {}, {}, kiosk = { kiosk++ }) }
        regel.onNodeWithTag("zu_kiosk").performScrollTo().performClick()
        assertEquals(1, kiosk)
    }

    /** #67: Detail „Auswege und Schlüssel“ zeigt den Zustand je Ausweg und die Mängel (Zustand, kein Ausfall). */
    @Test
    fun `Auswege-Detail zeigt Zustand je Ausweg und Maengel`() {
        val befund = de.ble1st.vigil.kern.waechter.AuswegBewerter.bewerten(
            de.ble1st.vigil.kern.waechter.Auswegfakten(
                de.ble1st.vigil.testing.Beispiele.fakten().copy(codesUebrig = 0),
                null,
                true,
                true,
                de.ble1st.vigil.kern.waechter.Schluesselstufe.SOFTWARE,
            ),
        )
        val z = WaechterZustand(M4Beispiele.waechter.copy(auswege = befund), gelesen = true)
        inhalt { de.ble1st.vigil.ui.waechter.WaechterDetailInhalt(z, "AUSWEGE", {}, {}, {}) }
        regel.onNodeWithTag("auswege").assertExists()
        regel.onNodeWithText("Wiederherstellungscodes: fehlt").assertExists()
        regel.onNodeWithTag("ausweg_maengel").assertExists()
        regel.onNodeWithText("E-45", substring = true).assertExists()
        regel.onNodeWithText("Achtung – 1 Auswege prüfbar", substring = true).assertExists()
    }

    /** #16 (E-17): Auto-Revoke-Detail mit Erklärtext und Einstellungen-Pfad. */
    @Test
    fun `Auto-Revoke-Detail erklaert die Systemfunktion`() {
        inhalt {
            de.ble1st.vigil.ui.waechter.WaechterDetailInhalt(
                WaechterZustand(M4Beispiele.waechter, gelesen = true), "AUTO_REVOKE", {}, {}, {},
            )
        }
        regel.onNodeWithTag("auto_revoke").assertExists()
        regel.onNodeWithText("App-Aktivität bei Nichtnutzung pausieren", substring = true).assertExists()
    }

    /** #58 (E-14): Abschnitt „Netzprotokoll (Experte)“ mit Zähler und Aufbewahrungshinweis. */
    @Test
    fun `Netzprotokoll-Abschnitt auf der Seite Sicherheitsprotokoll`() {
        val netz = de.ble1st.vigil.ui.protokoll.Netzlage(
            an = true,
            eintraege = 5,
            zeilen = 2,
            bytes = 2048,
            letzte = listOf(
                de.ble1st.vigil.kern.protokoll.Netzeintrag(
                    1_760_000_000_000L, "com.app", "dns", "beispiel.de", anzahl = 4,
                ),
            ),
            aufbewahrungTage = 7,
        )
        val z = de.ble1st.vigil.ui.protokoll.SicherheitsprotokollZustand(
            M4Beispiele.sicherheit.copy(netz = netz),
            gelesen = true,
        )
        inhalt { de.ble1st.vigil.ui.protokoll.SicherheitsprotokollInhalt(z, {}, {}, {}, {}) }
        regel.onNodeWithTag("netzprotokoll").performScrollTo().assertExists()
        regel.onNodeWithTag("np_aufbewahrung").assertTextContains("älter als 7 Tage", substring = true)
        regel.onNodeWithText("beispiel.de (4×)", substring = true).assertExists()
    }
}

/** Beispieldaten der M6-Seiten (Compose- und Bildtests). */
object M6Beispiele {
    val exportbild = Exportbild(
        letzterExportWandMs = 1_760_000_000_000L,
        exporte = 3,
        offeneZeilen = 12,
        fuellstand = 1,
        grund = Exportgrund.KEINER,
        hinweis = de.ble1st.vigil.kern.bericht.Exporthinweis(Exportgrund.KEINER, false, 30, 1),
        schluesselFehlt = false,
        archive = emptyList(),
        kette = Kettenbefund.Intakt(48),
    )

    val intakt = Exportbefund(
        urteil = Exporturteil.INTAKT,
        signatur = Signaturbefund.GUELTIG,
        dateifehler = emptyList(),
        kette = Kettenbefund.Intakt(48),
        mitSignatur = true,
        praefix = Praefixbefund.Teil(48),
        zeilen = 48,
        ersteN = 1,
        letzteN = 48,
        erstelltWandMs = 1_760_000_000_000L,
        lagebericht = true,
        archive = emptyList(),
    )

    private val abschnitte = listOf(
        de.ble1st.vigil.kern.bericht.Berichtsabschnitt(
            "Ereignisse der Woche",
            listOf("Protokollzeilen: 120", "Ereignisse: 4 (Gefahr 0 · Warnung 1 · Hinweis 3)"),
        ),
        de.ble1st.vigil.kern.bericht.Berichtsabschnitt("Hinweise der Woche", listOf("Uhr: Uhr verstellt: 2×")),
        de.ble1st.vigil.kern.bericht.Berichtsabschnitt(
            "Nur gezählt (ohne Protokollzeile)",
            listOf("Bildschirm aus: 41", "Laufzeitwirkung diebstahl_sperre setzen: 12"),
        ),
        de.ble1st.vigil.kern.bericht.Berichtsabschnitt("Wächter", listOf("Ausfälle in der Woche: 0")),
        de.ble1st.vigil.kern.bericht.Berichtsabschnitt(
            "Protokoll, Export und Änderungen",
            listOf("Protokollkette: intakt", "Letzter Export: vor 2 Tagen", "Stufe: ALLTAG"),
        ),
        de.ble1st.vigil.kern.bericht.Berichtsabschnitt(
            "Kiosk",
            listOf("Kiosk gestartet: 1 · beendet: 1", "Jetzt: aus"),
        ),
    )

    val berichte = listOf(
        de.ble1st.vigil.kern.bericht.Berichtsform(
            vonWandMs = 1_759_400_000_000L,
            bisWandMs = 1_760_000_000_000L,
            vonHand = true,
            kopfzeile = "Keine Auffälligkeiten in den letzten 7 Tagen",
            auffaellig = false,
            abschnitte = abschnitte,
            kurzzeile = "7 Tage: …",
        ),
        de.ble1st.vigil.kern.bericht.Berichtsform(
            vonWandMs = 1_758_800_000_000L,
            bisWandMs = 1_759_400_000_000L,
            vonHand = false,
            kopfzeile = "1 Gefahren in 7 Tagen",
            auffaellig = true,
            abschnitte = abschnitte,
            kurzzeile = "7 Tage: …",
        ),
    )
}
