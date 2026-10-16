package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.ports.Appstand
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Paketgeraet
import de.ble1st.vigil.kern.selbsttest.SelbsttestStand
import de.ble1st.vigil.kern.waechter.Browserhaertung
import de.ble1st.vigil.testing.Beispiele
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Pro-App-Menü: **Mobilfunkdaten sperren** (`setMeteredDataDisabledPackages`) und **Browser härten**
 * (`setApplicationRestrictions`) im [Paketpfad] – Vereinigung/Differenz mit Fremdwerten, Rücklesen je Paket bzw.
 * Schlüssel, Merker, PIN für die Lockerung, fail-closed bei unlesbarem Ist.
 */
class PaketpfadMobilBrowserTest {
    private val chrome = "com.android.chrome"

    private fun welt() = PfadWelt(fakten = Beispiele.fakten())

    private fun sperren(paket: String, herkunft: Herkunft = Herkunft.OBERFLAECHE) =
        Auftrag.Mobildaten(paket, sperren = true, herkunft = herkunft)

    private fun schritt(w: PfadWelt) = w.protokoll.zeilen.single { it.art == Zeilenart.SCHRITT }

    private fun pfad(w: PfadWelt, geraet: Paketgeraet) =
        Paketpfad(w.protokoll, w.uhr, w.pin, SelbsttestStand { true }, Paketumgebung(geraet, w.apps))

    private val fakten = FaktenQuelle { Beispiele.fakten() }

    // --- Mobilfunkdaten ---------------------------------------------------------------------------------------------

    @Test
    fun `Mobilfunkdaten sperren - gesetzt, Fremdeintrag bleibt, Soll und Merker`() {
        val w = welt()
        w.pakete.mobildaten += "org.fremd"
        val e = w.ausfuehren(sperren("org.a"))
        assertEquals(Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = true), e)
        assertEquals(setOf("org.a", "org.fremd"), w.pakete.mobildaten)
        assertEquals(setOf("org.a"), w.apps.stand.mobildatenGesperrt)
        assertTrue(w.apps.stand.offen.isEmpty()) { "${w.apps.stand.offen}" }
        val s = schritt(w)
        assertEquals(Schrittergebnis.GESETZT.name, s.ergebnis)
        assertEquals("org.a Mobilfunkdaten sperren", s.text)
        assertEquals(true, s.an)
    }

    @Test
    fun `B-1 - erneuern nach Neuinstallation schreibt die Liste ohne und dann mit dem Paket`() {
        val w = welt()
        w.pakete.mobildaten += setOf("org.a", "org.fremd")
        w.apps.stand = Appstand(mobildatenGesperrt = setOf("org.a"))
        val e = w.ausfuehren(Auftrag.Mobildaten("org.a", sperren = true, Herkunft.REAKTION, erneuern = true))
        assertEquals(Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = true), e)
        val schreiben = w.pakete.aufrufe.filter { it.startsWith("mobildaten:") }
        assertEquals(listOf("mobildaten:[org.fremd]", "mobildaten:[org.a, org.fremd]"), schreiben)
        assertEquals(setOf("org.a", "org.fremd"), w.pakete.mobildaten)
        assertEquals("org.a Mobilfunkdaten sperren (neu installiert)", schritt(w).text)
        // ohne erneuern bleibt es bei einem Schreibvorgang
        w.pakete.aufrufe.clear()
        w.ausfuehren(sperren("org.a", Herkunft.REAKTION))
        assertEquals(1, w.pakete.aufrufe.count { it.startsWith("mobildaten:") })
    }

    @Test
    fun `Mobilfunkdaten - von Android abgelehnt ist ABWEICHUNG, Merker bleibt, Fremdeintrag bleibt`() {
        val w = welt()
        w.pakete.mobildaten += "org.fremd"
        w.pakete.mobildatenAbgelehnt = setOf("org.a")
        val e = w.ausfuehren(sperren("org.a"))
        assertFalse((e as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertEquals(Schrittergebnis.ABWEICHUNG.name, schritt(w).ergebnis)
        assertEquals(setOf("org.a#MOBILDATEN"), w.apps.stand.offen)
        assertTrue(w.apps.stand.mobildatenGesperrt.isEmpty())
        assertEquals(setOf("org.fremd"), w.pakete.mobildaten)
    }

    @Test
    fun `Mobilfunkdaten - Liste vorher unlesbar schreibt nichts (FEHLER), Merker bleibt`() {
        val w = welt()
        w.pakete.mobildatenUnlesbar = true
        val e = w.ausfuehren(sperren("org.a"))
        assertEquals("Wirkung fehlgeschlagen: org.a", (e as Ergebnis.Ausgefuehrt).abbruch)
        assertTrue(w.pakete.aufrufe.none { it.startsWith("mobildaten:") }) { "${w.pakete.aufrufe}" }
        assertEquals(Schrittergebnis.FEHLER.name, schritt(w).ergebnis)
        assertEquals(setOf("org.a#MOBILDATEN"), w.apps.stand.offen)
    }

    @Test
    fun `Mobilfunkdaten - Ruecklesen nach dem Schreiben unlesbar ist UNLESBAR, Merker bleibt`() {
        val w = welt()
        var geschrieben = false
        val geraet = object : Paketgeraet by w.pakete {
            override fun mobildatenListe(): Set<String>? = if (geschrieben) null else w.pakete.mobildatenListe()

            override fun mobildatenSchreiben(pakete: Set<String>) =
                w.pakete.mobildatenSchreiben(pakete).also { geschrieben = true }
        }
        pfad(w, geraet).ausfuehren(sperren("org.a"), Freigabe.KEINE, fakten)
        assertEquals(Schrittergebnis.UNLESBAR.name, schritt(w).ergebnis)
        assertEquals(setOf("org.a#MOBILDATEN"), w.apps.stand.offen)
        assertEquals(setOf("org.a"), w.pakete.mobildaten)
    }

    @Test
    fun `Mobilfunkdaten freigeben ist eine Lockerung - nur mit PIN, Fremdeintrag bleibt`() {
        val w = welt()
        w.pakete.mobildaten += setOf("org.a", "org.fremd")
        w.apps.stand = Appstand(mobildatenGesperrt = setOf("org.a"))
        val frei = Auftrag.Mobildaten("org.a", sperren = false, herkunft = Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(frei))
        assertEquals(setOf("org.a", "org.fremd"), w.pakete.mobildaten)
        val e = w.ausfuehren(frei, Freigabe(w.nachweis(auftrag = frei)))
        assertTrue((e as Ergebnis.Ausgefuehrt).sollBestaetigt) { "$e" }
        assertEquals(setOf("org.fremd"), w.pakete.mobildaten)
        assertTrue(w.apps.stand.mobildatenGesperrt.isEmpty())
        // Reaktion lockert nie
        val r = w.ausfuehren(frei.copy(herkunft = Herkunft.REAKTION))
        assertInstanceOf(Ergebnis.Verweigert::class.java, r)
    }

    // --- Browser härten ---------------------------------------------------------------------------------------------

    @Test
    fun `Browser haerten - volles Profil, fremder Schluessel bleibt, Soll gesetzt`() {
        val w = welt()
        w.pakete.restriktionen[chrome] = mapOf("FremdeRichtlinie" to "x")
        val e = w.ausfuehren(Auftrag.Browser(chrome, haerten = true, herkunft = Herkunft.OBERFLAECHE))
        assertTrue((e as Ergebnis.Ausgefuehrt).sollBestaetigt) { "$e" }
        val ist = w.pakete.restriktionen.getValue(chrome)
        assertEquals(Browserhaertung.CHROME_PROFIL + ("FremdeRichtlinie" to "x"), ist)
        assertEquals(setOf(chrome), w.apps.stand.browserGehaertet)
        assertEquals("$chrome Browser härten", schritt(w).text)
        assertEquals(Schrittergebnis.GESETZT.name, schritt(w).ergebnis)
        assertFalse("IncognitoModeAvailability" in ist) { "Inkognito bleibt Nutzerwahl" }
        assertFalse(ist.keys.any { it.startsWith("SafeBrowsing") })
    }

    @Test
    fun `Edge bekommt nur die gemeinsamen Schluessel`() {
        val w = welt()
        w.ausfuehren(Auftrag.Browser(Browserhaertung.EDGE, haerten = true, herkunft = Herkunft.OBERFLAECHE))
        assertEquals(Browserhaertung.EDGE_PROFIL, w.pakete.restriktionen.getValue(Browserhaertung.EDGE))
        assertFalse("SitePerProcessAndroid" in Browserhaertung.EDGE_PROFIL)
    }

    @Test
    fun `Browser haerten - kein unterstuetzter Browser wird verweigert, nichts geschrieben`() {
        val w = welt()
        val e = w.ausfuehren(Auftrag.Browser("org.mozilla.firefox", haerten = true, herkunft = Herkunft.OBERFLAECHE))
        assertInstanceOf(Ergebnis.Verweigert::class.java, e)
        assertTrue(w.pakete.aufrufe.isEmpty())
    }

    @Test
    fun `Browser haerten - Android verwirft einen Schluessel, ABWEICHUNG mit Policy-Namen, Merker bleibt`() {
        val w = welt()
        val geraet = object : Paketgeraet by w.pakete {
            override fun browserSchreiben(paket: String, werte: Map<String, Any>) =
                w.pakete.browserSchreiben(paket, werte - "SyncDisabled")
        }
        val e = pfad(w, geraet).ausfuehren(Auftrag.Browser(chrome, true, Herkunft.OBERFLAECHE), Freigabe.KEINE, fakten)
        assertFalse((e as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertEquals(Schrittergebnis.ABWEICHUNG.name, schritt(w).ergebnis)
        assertEquals("$chrome Browser härten – abweichend: [SyncDisabled]", schritt(w).text)
        assertEquals(setOf("$chrome#BROWSER"), w.apps.stand.offen)
    }

    @Test
    fun `Browser haerten - Buendel unlesbar schreibt nichts`() {
        val w = welt()
        w.pakete.browserUnlesbar = true
        w.ausfuehren(Auftrag.Browser(chrome, haerten = true, herkunft = Herkunft.REAKTION))
        assertEquals(Schrittergebnis.FEHLER.name, schritt(w).ergebnis)
        assertTrue(w.pakete.aufrufe.isEmpty())
        assertEquals(setOf("$chrome#BROWSER"), w.apps.stand.offen)
    }

    @Test
    fun `Haertung zuruecknehmen - mit PIN, nur Vigils Schluessel weg, fremde bleiben, sonst leeres Buendel`() {
        val w = welt()
        w.pakete.restriktionen[chrome] = Browserhaertung.CHROME_PROFIL + ("FremdeRichtlinie" to 1)
        w.pakete.restriktionen["org.chromium.chrome"] = Browserhaertung.CHROME_PROFIL
        w.apps.stand = Appstand(browserGehaertet = setOf(chrome, "org.chromium.chrome"))
        val weg = Auftrag.Browser(chrome, haerten = false, herkunft = Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(weg))
        assertEquals(Browserhaertung.CHROME_PROFIL.size + 1, w.pakete.restriktionen.getValue(chrome).size)
        assertTrue((w.ausfuehren(weg, Freigabe(w.nachweis(auftrag = weg))) as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertEquals(mapOf("FremdeRichtlinie" to 1), w.pakete.restriktionen.getValue(chrome))
        val weg2 = weg.copy(paket = "org.chromium.chrome")
        w.ausfuehren(weg2, Freigabe(w.nachweis(auftrag = weg2)))
        assertEquals(emptyMap<String, Any>(), w.pakete.restriktionen.getValue("org.chromium.chrome"))
        assertTrue(w.apps.stand.browserGehaertet.isEmpty())
        assertTrue(w.apps.stand.offen.isEmpty())
    }

    @Test
    fun `Beschreibung im Protokoll`() {
        assertEquals(
            "Apps [org.a]: Mobilfunkdaten freigeben",
            Paketpfad.beschreibung(Auftrag.Mobildaten("org.a", false, Herkunft.OBERFLAECHE)),
        )
        assertEquals(
            "Apps [$chrome]: Browser-Härtung zurücknehmen",
            Paketpfad.beschreibung(Auftrag.Browser(chrome, false, Herkunft.OBERFLAECHE)),
        )
    }
}
