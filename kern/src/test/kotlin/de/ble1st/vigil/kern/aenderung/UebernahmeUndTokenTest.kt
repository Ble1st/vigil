package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.testing.Beispiele
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** E-27 (Übernahme prüft wie Abgleich, Einführung danach Pflicht) und E-31 (Einmal-Token bei fremdem Dienst). */
class UebernahmeUndTokenTest {
    private val credentials = KatalogId("credentials")
    private val kamera = KatalogId("bluetooth_sharing")

    /** Nach der Übernahme: PIN gesetzt, aber noch keine Codes und kein Export. */
    private val ohneEinfuehrung = Beispiele.fakten().copy(codesUebrig = 0, letzterExportWandMs = null)

    @Test
    fun `Uebernahme macht den rueckgelesenen Ist zum Soll, ohne das Geraet anzufassen`() {
        val ist = ids("credentials", "debugging", "factory_reset", "safe_boot", "usb_file_transfer")
        val w = PfadWelt(geraetAn = ist, fakten = ohneEinfuehrung.copy(katalogAktiv = ist))
        val e = w.ausfuehren(Auftrag.Uebernahme)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
        e as Ergebnis.Ausgefuehrt
        assertTrue(e.schritte.all { it.ergebnis == Schrittergebnis.NUR_SOLL }) { "${e.schritte}" }
        assertTrue(w.geraet.aufrufe.isEmpty())
        assertEquals(ist, w.speicher.soll.ids)
        assertEquals(Richtlinienwahl(stufe = null, ein = ist), w.speicher.soll.wahl)
        assertTrue(w.speicher.soll.einfuehrungOffen)
        assertEquals(Herkunft.UEBERNAHME, w.protokoll.zeilen.first().herkunft)
    }

    @Test
    fun `Uebernahme nur einmal bei leerem Soll und UEBERNAHME nur als Uebernahme`() {
        val wahl = Richtlinienwahl(stufe = null, ein = ids("credentials"))
        val w = PfadWelt(Soll(wahl, Profile.wirksam(wahl, 1)), ids("credentials"), fakten = Beispiele.fakten())
        val zweite = w.ausfuehren(Auftrag.Uebernahme)
        assertTrue((zweite as Ergebnis.Verweigert).grund.contains("einmalig"))
        val falsch = w.ausfuehren(Auftrag.Einzeln(kamera, true, Herkunft.UEBERNAHME))
        assertInstanceOf(Ergebnis.Verweigert::class.java, falsch)
        assertTrue(w.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `nach der Uebernahme keine Verschaerfung ueber den Ist hinaus, bis die Einfuehrung fertig ist`() {
        val w = PfadWelt(geraetAn = ids("credentials"), fakten = ohneEinfuehrung)
        w.ausfuehren(Auftrag.Uebernahme)
        val zuFrueh = w.ausfuehren(Auftrag.Einzeln(kamera, true, Herkunft.OBERFLAECHE))
        assertTrue((zuFrueh as Ergebnis.Verweigert).grund.startsWith("Einführung"))
        val reaktion = w.ausfuehren(Auftrag.Einzeln(kamera, true, Herkunft.REAKTION))
        assertInstanceOf(Ergebnis.Verweigert::class.java, reaktion)
        assertTrue(w.geraet.aufrufe.isEmpty())

        // Abgleich des übernommenen Solls bleibt erlaubt (stellt nur den Ist von damals wieder her).
        w.geraet.zustand[credentials] = false
        val abgleich = w.ausfuehren(Auftrag.Abgleich(ids("credentials")))
        assertTrue((abgleich as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertEquals(listOf(credentials to true), w.geraet.aufrufe)

        // Einführung abgeschlossen (Codes + Export): Verschärfung geht, die Marke verschwindet.
        w.fakten = Beispiele.fakten()
        val danach = w.ausfuehren(Auftrag.Einzeln(kamera, true, Herkunft.OBERFLAECHE))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, danach)
        assertFalse(w.speicher.soll.einfuehrungOffen)
    }

    @Test
    fun `Uebernahme prueft wie der Abgleich - unlesbare Fakten verhindern sie nicht, sie wirkt ja nicht`() {
        val w = PfadWelt(geraetAn = ids("debugging", "factory_reset", "safe_boot"), fakten = null)
        val e = w.ausfuehren(Auftrag.Uebernahme)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
        assertEquals(ids("debugging", "factory_reset", "safe_boot"), w.speicher.soll.ids)
    }

    @Test
    fun `E-31 fremder Dienst - Token gilt nur fuer den ausloesenden Auftrag und genau den Umfang`() {
        val w = PfadWelt(soll(ZWEI), ZWEI, fakten = Beispiele.fakten())
        w.fremderDienst = true
        val aus = Auftrag.Einzeln(credentials, false, Herkunft.OBERFLAECHE)
        val anderer = Auftrag.Einzeln(kamera, false, Herkunft.OBERFLAECHE)

        // Ungebunden gibt es keinen Nachweis, ein zu großer Umfang gilt nicht.
        w.pin.bestaetigt()
        assertEquals(null, w.pin.nachweis(ids("credentials")))
        val zuGross = w.nachweis(Katalog.ids, aus)
        assertEquals(Ergebnis.BrauchtFrischePin(ids("credentials")), w.ausfuehren(aus, Freigabe(zuGross)))

        // Für einen anderen Auftrag ausgestellt: gilt nicht.
        val fremdGebunden = w.nachweis(ids("credentials"), anderer)
        assertEquals(Ergebnis.BrauchtFrischePin(ids("credentials")), w.ausfuehren(aus, Freigabe(fremdGebunden)))

        // Genau dieser Auftrag, genau dieser Umfang: gilt einmal.
        val token = w.nachweis(ids("credentials"), aus)
        assertFalse(w.pin.nochFrisch()) // kein 30-s-Fenster
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(aus, Freigabe(token)))
        w.geraet.zustand[credentials] = true
        val nochmal = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, nochmal)
        assertEquals(Ergebnis.BrauchtFrischePin(ids("credentials")), w.ausfuehren(aus, Freigabe(token)))
    }

    @Test
    fun `ohne fremden Dienst bleibt der Nachweis 30 s fuer jeden Auftrag im Umfang gueltig`() {
        val w = PfadWelt(soll(ZWEI), ZWEI, fakten = Beispiele.fakten())
        val n = w.nachweis(Katalog.ids)
        assertTrue(w.pin.nochFrisch())
        val e = w.ausfuehren(Auftrag.Einzeln(kamera, false, Herkunft.OBERFLAECHE), Freigabe(n))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
        assertEquals(emptyList<Pruefcode>(), (e as? Ergebnis.Verweigert)?.codes ?: emptyList<Pruefcode>())
    }

    private fun soll(an: Set<KatalogId>): Soll {
        val wahl = Richtlinienwahl(stufe = null, ein = an)
        return Soll(wahl, Profile.wirksam(wahl, 1))
    }

    private companion object {
        val ZWEI = ids("bluetooth_sharing", "credentials")
    }
}
