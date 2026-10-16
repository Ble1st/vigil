package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.plan.Planung
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft
import de.ble1st.vigil.testing.VigilArbs
import io.kotest.property.Arb
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Soll-Abgleich #21 als reiner Bewerter (Plan §5.1, E-24, E-52) und Eigenschaft PA1. */
class SollAbgleichTest {
    private fun id(s: String) = KatalogId(s)
    private val usb = id("usb_file_transfer")
    private val kamera = id("camera_dpm")
    private val dhcp = id("dhcp_hostname")
    private val bt = id("bluetooth")

    private fun soll(vararg ids: String): Soll {
        val menge = ids.map(::KatalogId).toSet()
        return Soll(Richtlinienwahl(stufe = null, ein = menge), menge)
    }

    @Test
    fun `abweichend, unlesbar und zuviel werden getrennt, nicht unterstuetzte zaehlen nie`() {
        val ist = mapOf(usb to false, kamera to true, dhcp to null, bt to true)
        val b = SollAbgleich.bewerten(
            soll("usb_file_transfer", "camera_dpm", "dhcp_hostname", "frp_policy"),
            { if (it in ist) ist[it] else false },
            unterstuetzt = setOf(usb, kamera, dhcp, bt),
        )
        assertEquals(setOf(usb), b.abweichend)
        assertEquals(setOf(dhcp), b.unlesbar)
        assertEquals(setOf(bt), b.zuviel)
        assertEquals(Auftrag.Abgleich(setOf(usb)), b.auftrag)
    }

    /** N-2 (Emulatortest Runde 3): die Diebstahl-Sperre besitzt `no_change_wifi_state`, Katalog-ID `wifi_state`. */
    @Test
    fun `N-2 - Besitz einer rohen Restriktion erklaert die zugehoerige Katalog-ID, nie zuviel`() {
        val wifi = id("wifi_state")
        val abbildung: (String) -> KatalogId? = { if (it == "no_change_wifi_state") wifi else null }
        val besitz = SollAbgleich.besitzIds(listOf("no_change_wifi_state", "camera_dpm", "no_airplane_mode"), abbildung)
        // Rohe Einträge bleiben (sie sind gültige IDs, treffen nur nie eine Katalog-ID), die Übersetzung kommt dazu.
        assertTrue(wifi in besitz && kamera in besitz)
        val mit = SollAbgleich.bewerten(soll("usb_file_transfer"), { true }, setOf(usb, wifi, kamera), besitz)
        assertTrue(mit.zuviel.isEmpty() && mit.abweichend.isEmpty())
        // Ohne Übersetzung (nur die rohen Einträge) stünde `wifi_state` als „zuviel“ – der Befund von Runde 3.
        val ohne = SollAbgleich.bewerten(soll("usb_file_transfer"), { true }, setOf(usb, wifi), emptySet())
        assertEquals(setOf(wifi), ohne.zuviel)
    }

    @Test
    fun `BF-01 - offene Soll-ID, die das Geraet inzwischen an hat, wird als bestaetigt gemeldet`() {
        val offen = soll("usb_file_transfer", "camera_dpm").copy(offen = setOf(usb, kamera))
        val b = SollAbgleich.bewerten(offen, { it == usb }, unterstuetzt = setOf(usb, kamera))
        assertEquals(setOf(usb), b.offenBestaetigt)
        assertEquals(setOf(kamera), b.abweichend)
        val ruhig = SollAbgleich.bewerten(soll("usb_file_transfer"), { true }, unterstuetzt = setOf(usb))
        assertTrue(ruhig.offenBestaetigt.isEmpty())
    }

    @Test
    fun `eigene Laufzeitwirkung ist nie zuviel, alles am Soll ergibt keinen Auftrag`() {
        val b = SollAbgleich.bewerten(soll("usb_file_transfer"), { true }, setOf(usb, bt), eigeneLaufzeit = setOf(bt))
        assertTrue(b.ruhig)
        assertNull(b.auftrag)
    }

    @Test
    fun `fremder Wert gilt als abweichend und wird ueber den Pfad eingeschaltet (E-52)`() {
        val w = PfadWelt(soll = soll("usb_file_transfer", "camera_dpm"), geraetAn = setOf(kamera))
        w.fakten = Beispiele.fakten()
        val b = SollAbgleich.bewerten(w.speicher.soll, w.geraet::ist, w.geraet.unterstuetzt)
        val r = w.ausfuehren(checkNotNull(b.auftrag))
        assertTrue(r is Ergebnis.Ausgefuehrt, r.toString())
        assertEquals(setOf(usb, kamera), w.geraet.aktiv)
        assertEquals(listOf(usb to true), w.geraet.aufrufe)
    }

    /**
     * **PA1 „Abgleich erzeugt nie Lockerung“:** für beliebigen Soll und beliebigen (auch unlesbaren) Ist enthält
     * der Auftrag nur Soll-IDs, die Planung hat nur Einschalt-Schritte, und nach dem Pfad ist keine vorher
     * eingeschaltete ID aus.
     */
    @Test
    fun `PA1 - Abgleich erzeugt nie Lockerung`() {
        val istArb = Arb.list(Arb.element(listOf(true, false, null)), Katalog.ids.size..Katalog.ids.size)
            .map { werte -> Katalog.ids.sorted().zip(werte).toMap() }
        Eigenschaft.fuerAlle(VigilArbs.ids(), istArb, durchlaeufe = 500) { ids, ist ->
            val s = Soll(Richtlinienwahl(stufe = null, ein = ids), ids)
            val b = SollAbgleich.bewerten(s, { ist[it] }, Katalog.ids)
            val a = b.auftrag ?: return@fuerAlle
            assertTrue(a.ids.all { it in s.ids })
            val plan = Planung.planen(a, s, { ist[it] }, Katalog.ids, 0)
            assertTrue(plan.schritte.all { it.an }) { "Lockerung geplant: ${plan.schritte}" }
            assertEquals(s, plan.sollNeu)
            val w = PfadWelt(soll = s, geraetAn = ist.filterValues { it == true }.keys)
            w.fakten = Beispiele.fakten()
            val vorher = w.geraet.aktiv
            w.ausfuehren(a)
            assertTrue(w.geraet.aktiv.containsAll(vorher)) { "ausgeschaltet: ${vorher - w.geraet.aktiv}" }
            assertTrue(w.geraet.aufrufe.all { it.second }) { "Aus-Aufruf: ${w.geraet.aufrufe}" }
        }
    }
}
