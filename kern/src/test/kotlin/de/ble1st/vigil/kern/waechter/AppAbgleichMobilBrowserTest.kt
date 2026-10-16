package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.ports.Appstand
import de.ble1st.vigil.testing.Beispiele
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Soll-Abgleich (App-Prüfung: Dienststart, 6 h, Paket-Signale) für **Mobilfunkdaten** und **Browser-Härtung**:
 * nachsetzen, wenn das Gerät das Soll verloren hat; nachziehen bei Merker; Lesefehler ⇒ Ausfall; nie lockern.
 */
class AppAbgleichMobilBrowserTest {
    private val chrome = "com.android.chrome"

    private class Welt(var apps: List<App>) {
        val pfad = PfadWelt(fakten = Beispiele.fakten())
        val w = WaechterWelt()
        val quellen = Appquellen({ apps }, { pfad.apps.lesen() }, Beispiele.VIGIL, {}) { aendern ->
            pfad.apps.schreiben(aendern(pfad.apps.lesen()))
        }
        val abgleich = AppAbgleich(pfad.pakete, quellen, w.umgebung, { a -> pfad.ausfuehren(a) })
        val pruefung = AppPruefungWaechter(quellen, w.umgebung, abgleich)
        val stand: Appstand get() = pfad.apps.stand
    }

    private fun app(paket: String) = App(paket = paket, name = paket, system = false)

    @Test
    fun `Mobilfunkdaten - am Geraet verloren wird nachgesetzt, Fremdeintrag bleibt`() {
        val welt = Welt(listOf(app("org.a")))
        welt.pfad.apps.stand = Appstand(mobildatenGesperrt = setOf("org.a"))
        welt.pfad.pakete.mobildaten += "org.fremd"
        val b = welt.pruefung.laufen()
        assertNull(b.ausfall) { "${b.ausfall}" }
        assertEquals(setOf("org.a", "org.fremd"), welt.pfad.pakete.mobildaten)
        assertTrue(b.text.contains("1 erneut gesetzt")) { b.text }
        welt.pruefung.laufen()
        assertEquals(1, welt.pfad.pakete.aufrufe.count { it.startsWith("mobildaten:") })
    }

    @Test
    fun `Mobilfunkdaten - Liste unlesbar ist ein Ausfall, nie in Ordnung`() {
        val welt = Welt(listOf(app("org.a")))
        welt.pfad.apps.stand = Appstand(mobildatenGesperrt = setOf("org.a"))
        welt.pfad.pakete.mobildatenUnlesbar = true
        val b = welt.pruefung.laufen()
        assertNotNull(b.ausfall)
        assertTrue(welt.pfad.pakete.aufrufe.isEmpty())
    }

    @Test
    fun `Mobilfunkdaten - Merker und Ist gesperrt zieht das Soll nach, ohne Merker bleibt Fremdes unberuehrt`() {
        val welt = Welt(listOf(app("org.a"), app("org.b")))
        welt.pfad.apps.stand = Appstand(offen = setOf("org.a#MOBILDATEN"))
        welt.pfad.pakete.mobildaten += setOf("org.a", "org.b")
        assertNull(welt.pruefung.laufen().ausfall)
        assertEquals(setOf("org.a"), welt.stand.mobildatenGesperrt)
        assertTrue(welt.stand.offen.isEmpty())
        assertTrue(welt.pfad.pakete.aufrufe.isEmpty()) { "keine Wirkung, nichts gelockert" }
    }

    @Test
    fun `Browser - verlorenes Profil wird nachgesetzt, halbe Haertung mit Merker nachgezogen und vervollstaendigt`() {
        val welt = Welt(listOf(app(chrome), app("org.chromium.chrome")))
        welt.pfad.apps.stand = Appstand(browserGehaertet = setOf(chrome), offen = setOf("org.chromium.chrome#BROWSER"))
        welt.pfad.pakete.restriktionen[chrome] = Browserhaertung.CHROME_PROFIL - "SyncDisabled"
        welt.pfad.pakete.restriktionen["org.chromium.chrome"] = mapOf("SyncDisabled" to true)
        assertNull(welt.pruefung.laufen().ausfall)
        assertEquals(Browserhaertung.CHROME_PROFIL, welt.pfad.pakete.restriktionen.getValue(chrome))
        assertEquals(setOf(chrome, "org.chromium.chrome"), welt.stand.browserGehaertet)
        // zweiter Lauf: das nachgezogene Soll wird vervollständigt (verschärfend)
        assertNull(welt.pruefung.laufen().ausfall)
        assertEquals(Browserhaertung.CHROME_PROFIL, welt.pfad.pakete.restriktionen.getValue("org.chromium.chrome"))
    }

    @Test
    fun `Deinstallation - Browser verlaesst das Soll, die Mobilfunkdaten-Sperre bleibt (B-1)`() {
        val stand = Appstand(mobildatenGesperrt = setOf("org.a", "org.b"), browserGehaertet = setOf(chrome))
        val gepflegt = Appbindung.pflegen(stand, listOf(app("org.b")))
        assertEquals(setOf("org.a", "org.b"), gepflegt.mobildatenGesperrt)
        assertTrue(gepflegt.browserGehaertet.isEmpty())
        val vergessen = Appbindung.vergessen(stand, chrome)
        assertTrue(vergessen.browserGehaertet.isEmpty())
        assertEquals(setOf("org.a", "org.b"), Appbindung.vergessen(stand, "org.a").mobildatenGesperrt)
    }

    @Test
    fun `B-1 - nach Deinstallation und Neuinstallation gilt die Sperre wieder, der Lauf prueft die neue App`() {
        val welt = Welt(listOf(app("org.b")))
        welt.pfad.apps.stand = Appstand(mobildatenGesperrt = setOf("org.a"))
        // Deinstallation: Lauf ohne org.a und BF-07-Vergessen lassen das Soll stehen.
        welt.pfad.apps.stand = Appbindung.vergessen(welt.stand, "org.a")
        assertNull(welt.pruefung.laufen().ausfall)
        assertEquals(setOf("org.a"), welt.stand.mobildatenGesperrt)
        // Neuinstallation: Android hat den Namen verloren (Fake: Liste leer) ⇒ der Abgleich setzt nach.
        welt.apps = listOf(app("org.a"), app("org.b"))
        assertNull(welt.pruefung.laufen().ausfall)
        assertEquals(setOf("org.a"), welt.pfad.pakete.mobildaten)
    }
}
