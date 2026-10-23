package de.ble1st.vigil.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.komponenten.AkzentBadge
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.StatusAussage
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilDialog
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.design.komponenten.VigilSeite
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Komponentenkatalog (Plan §3.3 „Prüfung“): alle Grundkomponenten hell/dunkel bei 100 % und 200 % Schrift.
 * Prüft, dass kein Text abgeschnitten wird; Referenzbilder per `./gradlew :design:recordRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h3200dp-mdpi")
class KomponentenKatalogTest {
    @get:Rule
    val regel = createComposeRule()

    private fun katalog(dunkel: Boolean, schrift: Float, name: String) {
        regel.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = schrift)) {
                VigilTheme(dunkel = dunkel) { Katalog() }
            }
        }
        regel.onNodeWithText("Geschützt.").assertExists()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onRoot().captureRoboImage("src/test/screenshots/katalog_$name.png")
    }

    @Test fun hell100() = katalog(dunkel = false, schrift = 1f, name = "hell_100")

    @Test fun hell200() = katalog(dunkel = false, schrift = 2f, name = "hell_200")

    @Test fun dunkel100() = katalog(dunkel = true, schrift = 1f, name = "dunkel_100")

    @Test fun dunkel200() = katalog(dunkel = true, schrift = 2f, name = "dunkel_200")

    @Test
    fun dialogZeigtGefahrAktionAlsUmriss() {
        regel.setContent {
            VigilTheme(dunkel = false) {
                VigilDialog(
                    titel = "Schutz abschwächen?",
                    text = "Diese Änderung braucht deine PIN.",
                    bestaetigen = "Abschwächen",
                    onBestaetigen = {},
                    onAbbrechen = {},
                    gefahr = true,
                )
            }
        }
        regel.onNodeWithText("Abschwächen").assertExists()
        regel.onNodeWithText("Abbrechen").assertExists()
    }
}

/** Katalog nur im Test (kein DS-Katalog in main). Beispieltexte ohne Fachbezug. */
@Composable
private fun Katalog() {
    VigilSeite(titel = "Komponentenkatalog", zurueck = {}) {
        StatusAussage(aussage = "Geschützt.", stufe = StatusStufe.OK, satz = "Alle Prüfungen sind in Ordnung.")
        StatusAussage(aussage = "Hinweis.", stufe = StatusStufe.HINWEIS)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VigilAbstand.zwischenKarten)) {
            StatusBanner(
                StatusStufe.WARNUNG,
                "Eine Prüfung braucht Aufmerksamkeit.",
                text = "Mehr dazu auf der Seite.",
            )
            StatusBanner(StatusStufe.AUSFALL, "Eine Prüfung ist technisch gescheitert.")
            StatusBanner(StatusStufe.GEFAHR, "Wiederherstellungscodes fehlen.")
            StatusBanner(StatusStufe.GESPERRT, "Gesperrt bis zur Eingabe der PIN.")
        }
        ListenAbschnitt(titel = "Bereiche") {
            NavigationsZeile(titel = "Schutz", onClick = {}, untertitel = "Stufe und Einzelschalter")
            Trennlinie()
            NavigationsZeile(titel = "Einstellungen", onClick = {})
            Trennlinie()
            SchalterZeile(
                titel = "Beispielschalter",
                an = true,
                onAenderung = {},
                beschreibung = "Folge: eine Beschreibung der Wirkung.",
                badge = { AkzentBadge("Experte") },
            )
        }
        VigilKarte {
            Text("Karte für Warnung, Fehler oder Vorschau.")
            StatusBadge(StatusStufe.OK)
            StatusBadge(StatusStufe.GEFAHR)
        }
    }
}
