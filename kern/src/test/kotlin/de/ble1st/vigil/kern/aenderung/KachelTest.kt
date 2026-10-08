package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.testing.Beispiele
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Kacheln (M3 Dl. 3, E-23, V-M3-05): verschärfen ohne PIN, lockern nie mit Herkunft KACHEL. */
class KachelTest {
    private val usb = KatalogId("usb_file_transfer")
    private var deviceOwner = true

    private fun welt(an: Boolean): Pair<PfadWelt, Kachelschalter> {
        val soll = if (an) Soll(Richtlinienwahl(null, ein = setOf(usb)), setOf(usb)) else Soll.LEER
        val w = PfadWelt(soll, geraetAn = if (an) setOf(usb) else emptySet(), fakten = Beispiele.fakten(emptySet()))
        return w to Kachelschalter(w.pfad, w.geraet, { checkNotNull(w.fakten) }) { deviceOwner }
    }

    @Test
    fun `Lockerung mit Herkunft KACHEL wird mit KACHEL_NUR_IN_APP verweigert - auch mit gueltigem Nachweis`() {
        val (w, _) = welt(an = true)
        val auftrag = Auftrag.Einzeln(usb, false, Herkunft.KACHEL)
        listOf(Freigabe.KEINE, Freigabe(nachweis = w.nachweis(setOf(usb), auftrag))).forEach { f ->
            val r = w.ausfuehren(auftrag, f)
            assertInstanceOf(Ergebnis.Verweigert::class.java, r)
            assertEquals(listOf(Pruefcode.KACHEL_NUR_IN_APP), (r as Ergebnis.Verweigert).codes)
        }
        assertEquals(true, w.geraet.ist(usb))
        assertTrue(w.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `Antippen bei aus verschaerft ohne PIN ueber den Pfad mit Herkunft KACHEL`() {
        val (w, k) = welt(an = false)
        assertEquals(Kachelstand.INAKTIV, k.stand(Kachelart.USB_UEBERTRAGUNG))
        val s = k.antippen(Kachelart.USB_UEBERTRAGUNG)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, (s as Kachelschritt.Verschaerft).ergebnis)
        assertEquals(listOf(usb to true), w.geraet.aufrufe)
        assertTrue(usb in w.speicher.lesen().ids)
        assertEquals(Kachelstand.AKTIV, k.stand(Kachelart.USB_UEBERTRAGUNG))
    }

    @Test
    fun `Antippen bei an lockert nie selbst, sondern verlangt die Entschaerfen-Activity`() {
        val (w, k) = welt(an = true)
        assertEquals(Kachelschritt.Entschaerfen, k.antippen(Kachelart.USB_UEBERTRAGUNG))
        assertTrue(w.geraet.aufrufe.isEmpty())
        // Die Activity erteilt den Auftrag als OBERFLAECHE: ohne Nachweis BRAUCHT_FRISCHE_PIN, mit Token ausgeführt.
        val a = Kachelschalter.entschaerfen(usb)
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(a))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(a, Freigabe(w.nachweis(setOf(usb), a))))
        assertEquals(false, w.geraet.ist(usb))
    }

    @Test
    fun `ohne Device Owner oder unlesbar nicht verfuegbar, Neustart ist eine Aktion`() {
        val (w, k) = welt(an = false)
        assertEquals(Kachelstand.INAKTIV, k.stand(Kachelart.NEUSTART))
        assertEquals(Kachelschritt.Entschaerfen, k.antippen(Kachelart.NEUSTART))
        w.geraet.unlesbar = setOf(usb)
        assertEquals(Kachelstand.NICHT_VERFUEGBAR, k.stand(Kachelart.USB_UEBERTRAGUNG))
        deviceOwner = false
        Kachelart.entries.forEach {
            assertEquals(Kachelstand.NICHT_VERFUEGBAR, k.stand(it))
            assertEquals(Kachelschritt.NichtVerfuegbar, k.antippen(it))
        }
        assertFalse(w.geraet.aufrufe.isNotEmpty())
    }
}
