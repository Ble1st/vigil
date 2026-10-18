package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Core-M6 (18.10.2026, Release 1.0.2): hängende Reste eigener Laufzeit-Restriktionen. Nach einer Netzweg-Freigabe beim
 * Herunterfahren blieben `no_change_wifi_state` und `no_config_mobile_networks` am Gerät wirksam, obwohl Vigil sie
 * nicht mehr setzte – WLAN ließ sich nicht einschalten, die Mobilfunk-Einstellungen nicht öffnen.
 */
class RestriktionsResteTest {
    private val wlan = "no_change_wifi_state"
    private val mobil = "no_config_mobile_networks"

    @Test
    fun `haengendes Netzweg-Paar wird aufgefrischt und protokolliert`() {
        val w = PfadWelt()
        w.laufzeitgeraet.fremdWirksam += setOf(wlan, mobil, "no_add_private_profile")
        val text = w.pfad.restriktionsResteBereinigen()
        assertTrue(w.laufzeitgeraet.fremdWirksam == setOf("no_add_private_profile")) {
            "${w.laufzeitgeraet.fremdWirksam}"
        }
        assertTrue(text.contains("bereinigt [$wlan, $mobil]")) { text }
        assertEquals(1, w.protokoll.zeilen.size)
        // Fremde Basis-Restriktion (kein Vigil-Kandidat) nie angefasst.
        assertTrue(w.laufzeitgeraet.aufrufe.none { it.first == "no_add_private_profile" })
    }

    @Test
    fun `eigener Besitz und Soll schuetzen vor dem Auffrischen, ohne Reste keine Zeile`() {
        val wifi = KatalogId("wifi_state")
        val w = PfadWelt(Soll(Richtlinienwahl(stufe = null, ein = setOf(wifi)), setOf(wifi)))
        w.laufzeitgeraet.ids = mapOf(wlan to wifi)
        w.besitz.je[Besitzer.DIEBSTAHL_SPERRE] = setOf(mobil)
        w.laufzeitgeraet.fremdWirksam += setOf(wlan, mobil)
        assertEquals("Restriktions-Reste: keine", w.pfad.restriktionsResteBereinigen())
        assertTrue(w.laufzeitgeraet.aufrufe.isEmpty())
        assertTrue(w.protokoll.zeilen.isEmpty())
    }

    @Test
    fun `Basis-Restriktion bleibt nicht bereinigt, unlesbare Besitzliste fasst nichts an`() {
        val w = PfadWelt()
        w.laufzeitgeraet.fremdWirksam += mobil
        w.laufzeitgeraet.basis = setOf(mobil)
        assertTrue(w.pfad.restriktionsResteBereinigen().contains("nicht bereinigt [$mobil]"))
        val u = PfadWelt()
        u.laufzeitgeraet.fremdWirksam += wlan
        u.besitz.lesenWirft = true
        assertEquals("Restriktions-Reste: Besitzlisten nicht lesbar", u.pfad.restriktionsResteBereinigen())
        assertTrue(u.laufzeitgeraet.aufrufe.isEmpty())
    }
}
