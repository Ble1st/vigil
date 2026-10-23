package de.ble1st.vigil.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.komponenten.AkzentBadge
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.StatusAussage
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.design.komponenten.VigilSeite
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Komponentenkatalog auf großem Bildschirm (V-09: ab sw600dp ignoriert Android 17 Orientation- und
 * Resizability-Beschränkungen – Referenzbilder für die Large-Screen-Darstellung), hell und dunkel.
 * Vorlage ist KomponentenKatalogTest (Telefon); hier mit sw600dp. Der Qualifier ergänzt
 * `w600dp-h960dp-mdpi`: Robolectric setzt die Display-Maße nur über w/h-Qualifier, ein nacktes
 * sw600dp zeichnet sonst weiterhin 320x470 (Telefonbreite) – siehe QualifierParser in Robolectric.
 * `de-` vorn: @Config-Qualifier verdrängen das globale `qualifiers=de` aus robolectric.properties (V-11) –
 * ohne das Präfix rendern die Tests mit values-en englisch statt deutsch.
 * Aufnehmen: `./gradlew :design:recordRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-sw600dp-w600dp-h960dp-mdpi")
class KomponentenKatalogGrossTest {
    @get:Rule
    val regel = createComposeRule()

    private fun katalog(dunkel: Boolean, name: String) {
        regel.setContent { VigilTheme(dunkel = dunkel) { KatalogGross() } }
        regel.onNodeWithText("Geschützt.").assertExists()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onRoot().captureRoboImage("src/test/screenshots/katalog_$name.png")
    }

    @Test fun hell() = katalog(dunkel = false, name = "sw600dp_hell")

    @Test fun dunkel() = katalog(dunkel = true, name = "sw600dp_dunkel")
}

/** Katalog nur im Test; dieselben Grundkomponenten wie KomponentenKatalogTest, ohne Fachbezug. */
@Composable
private fun KatalogGross() {
    VigilSeite(titel = "Komponentenkatalog", zurueck = {}) {
        StatusAussage(aussage = "Geschützt.", stufe = StatusStufe.OK, satz = "Alle Prüfungen sind in Ordnung.")
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VigilAbstand.zwischenKarten)) {
            StatusBanner(
                StatusStufe.WARNUNG,
                "Eine Prüfung braucht Aufmerksamkeit.",
                text = "Mehr dazu auf der Seite.",
            )
            StatusBanner(StatusStufe.GEFAHR, "Wiederherstellungscodes fehlen.")
        }
        ListenAbschnitt(titel = "Bereiche") {
            NavigationsZeile(titel = "Schutz", onClick = {}, untertitel = "Stufe und Einzelschalter")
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
