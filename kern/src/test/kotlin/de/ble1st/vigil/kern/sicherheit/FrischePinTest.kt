package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.kern.modell.PinNachweis
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.FakeUhr
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FrischePinTest {
    private val uhr = FakeUhr()
    private var fremd = false
    private val pin = FrischePin(uhr) { fremd }
    private val umfang = ids("credentials", "debugging")

    @Test
    fun `ohne bestandene Abfrage gibt es keinen Nachweis - eine offene Sitzung ist keiner`() {
        assertNull(pin.nachweis(umfang))
        assertFalse(pin.nochFrisch())
    }

    @Test
    fun `Nachweis gilt 30 s auf der Laufuhr, die Wanduhr zaehlt nicht`() {
        pin.bestaetigt()
        val n = pin.nachweis(umfang)!!
        uhr.wand -= 1_000_000L // Wanduhr zurückgestellt: egal
        uhr.lauf += PinNachweis.GUELTIG_MS - 1
        assertTrue(pin.einloesen(n, umfang))
        pin.bestaetigt()
        val m = pin.nachweis(umfang)!!
        uhr.lauf += PinNachweis.GUELTIG_MS
        assertFalse(pin.einloesen(m, umfang))
    }

    @Test
    fun `einmalig, nur im Umfang, nicht nach Display aus`() {
        pin.bestaetigt()
        val n = pin.nachweis(umfang)!!
        assertFalse(pin.einloesen(n, umfang + ids("safe_boot")))
        assertTrue(pin.einloesen(n, ids("debugging")))
        assertFalse(pin.einloesen(n, ids("debugging")))
        val m = pin.nachweis(umfang)!!
        pin.verfallen()
        assertFalse(pin.einloesen(m, emptySet()))
        assertNull(pin.nachweis(umfang))
    }

    @Test
    fun `fremder Dienst - nur der unmittelbare Nachweis gilt (keine Frist)`() {
        fremd = true
        pin.bestaetigt()
        val n = pin.nachweis(umfang)!!
        assertTrue(n.unmittelbar)
        assertNull(pin.nachweis(umfang)) // kein zweiter Nachweis aus derselben Eingabe
        assertTrue(pin.einloesen(n, umfang))
        // Dienst wird erst nach dem Ausstellen aktiv: ein nicht unmittelbarer Nachweis gilt dann nicht mehr.
        fremd = false
        pin.bestaetigt()
        pin.nachweis(umfang)
        val spaet = pin.nachweis(umfang)!!
        assertFalse(spaet.unmittelbar)
        fremd = true
        assertFalse(pin.einloesen(spaet, umfang))
    }

    @Test
    fun `Lesefehler beim fremden Dienst zaehlt als aktiv`() {
        val p = FrischePin(uhr) { error("nicht lesbar") }
        p.bestaetigt()
        val n = p.nachweis(umfang)!!
        assertNull(p.nachweis(umfang))
        assertTrue(p.einloesen(n, umfang))
    }

    @Test
    fun `PF13 kein Nachweis wird nach Ablauf, Epochenwechsel oder zweimal eingeloest`() =
        fuerAlle(Arb.list(Arb.int(0..5), 1..30)) { schritte ->
            val u = FakeUhr()
            val p = FrischePin(u)
            val nachweise = mutableListOf<PinNachweis>()
            val eingeloest = mutableSetOf<Long>()
            var epochenwechsel = 0L
            val epocheBei = mutableMapOf<Long, Long>()
            for (s in schritte) {
                when (s) {
                    0 -> p.bestaetigt()
                    1 -> p.nachweis(umfang)?.let { nachweise += it; epocheBei[it.nummer] = epochenwechsel }
                    2 -> { p.verfallen(); epochenwechsel++ }
                    3 -> u.lauf += 10_000L
                    else -> nachweise.lastOrNull()?.let { n ->
                        val ok = p.einloesen(n, umfang)
                        val darf = n.nummer !in eingeloest && epocheBei[n.nummer] == epochenwechsel &&
                            u.lauf - n.ausgestelltLaufMs < PinNachweis.GUELTIG_MS
                        assertTrue(ok == darf) { "Nachweis ${n.nummer}: eingelöst=$ok, erlaubt=$darf" }
                        if (ok) eingeloest += n.nummer
                    }
                }
            }
        }
}
