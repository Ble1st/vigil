package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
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
    private val auftrag = Auftrag.Einzeln(KatalogId("credentials"), false, Herkunft.OBERFLAECHE)
    private val andererAuftrag = Auftrag.Einzeln(KatalogId("debugging"), false, Herkunft.OBERFLAECHE)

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
    fun `fremder Dienst - nur ein unmittelbarer, gebundener Nachweis, kein 30-s-Fenster (E-31)`() {
        fremd = true
        pin.bestaetigt()
        assertNull(pin.nachweis(umfang)) // ungebunden: kein Einmal-Token
        val n = pin.nachweis(umfang, auftrag)!!
        assertTrue(n.unmittelbar)
        assertFalse(pin.nochFrisch()) // die Eingabe ist mit dem Token verbraucht
        assertNull(pin.nachweis(umfang, auftrag)) // kein zweiter Nachweis aus derselben Eingabe
        assertFalse(pin.einloesen(n, ids("debugging"), auftrag)) // nur genau der Umfang
        assertFalse(pin.einloesen(n, umfang, andererAuftrag)) // nur genau dieser Auftrag
        assertFalse(pin.einloesen(n, umfang)) // ohne Auftrag nie
        assertTrue(pin.einloesen(n, umfang, auftrag))
        assertFalse(pin.einloesen(n, umfang, auftrag)) // einmalig
        // Dienst wird erst nach dem Ausstellen aktiv: ein nicht unmittelbarer Nachweis gilt dann nicht mehr.
        fremd = false
        pin.bestaetigt()
        pin.nachweis(umfang)
        val spaet = pin.nachweis(umfang, auftrag)!!
        assertFalse(spaet.unmittelbar)
        fremd = true
        assertFalse(pin.einloesen(spaet, umfang, auftrag))
    }

    @Test
    fun `Lesefehler beim fremden Dienst zaehlt als aktiv`() {
        val p = FrischePin(uhr) { error("nicht lesbar") }
        p.bestaetigt()
        assertNull(p.nachweis(umfang))
        val n = p.nachweis(umfang, auftrag)!!
        assertNull(p.nachweis(umfang, auftrag))
        assertFalse(p.einloesen(n, umfang))
        assertTrue(p.einloesen(n, umfang, auftrag))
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
                    1 -> p.nachweis(umfang)?.let {
                        nachweise += it
                        epocheBei[it.nummer] = epochenwechsel
                    }
                    2 -> {
                        p.verfallen()
                        epochenwechsel++
                    }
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

    /**
     * PF13 (E-31): Solange ein fremder Dienst aktiv ist, wird jeder Nachweis höchstens einmal eingelöst, nur für
     * den Auftrag, an den er gebunden ist, nur mit genau seinem Umfang, und aus einer Eingabe entsteht höchstens
     * ein Nachweis.
     */
    @Test
    fun `PF13 fremder Dienst - Einmal-Token nur fuer genau Auftrag und Umfang`() =
        fuerAlle(Arb.list(Arb.int(0..6), 1..30)) { schritte ->
            val u = FakeUhr()
            val p = FrischePin(u) { true }
            val auftraege = listOf(auftrag, andererAuftrag)
            val umfaenge = listOf(umfang, ids("debugging"))
            val nachweise = mutableListOf<PinNachweis>()
            val eingeloest = mutableSetOf<Long>()
            var ausgestelltSeitEingabe = 0
            for ((i, s) in schritte.withIndex()) {
                when (s) {
                    0 -> {
                        p.bestaetigt()
                        ausgestelltSeitEingabe = 0
                    }
                    1, 2 -> p.nachweis(umfaenge[s - 1], auftraege[i % 2])?.let {
                        nachweise += it
                        ausgestelltSeitEingabe++
                        assertTrue(ausgestelltSeitEingabe <= 1) { "zwei Nachweise aus einer Eingabe" }
                    }
                    3 -> p.verfallen()
                    4 -> u.lauf += 10_000L
                    else -> nachweise.lastOrNull()?.let { n ->
                        val a = auftraege[i % 2]
                        val b = umfaenge[(i / 2) % 2]
                        val ok = p.einloesen(n, b, a)
                        if (ok) {
                            assertTrue(n.nummer !in eingeloest && n.auftrag == a && n.umfang == b && n.unmittelbar)
                            eingeloest += n.nummer
                        }
                    }
                }
            }
        }

    @Test
    fun `pruefen verbraucht nicht - einloesen danach genau einmal`() {
        pin.bestaetigt()
        val n = pin.nachweis(umfang)!!
        assertTrue(pin.pruefen(n, umfang))
        assertTrue(pin.pruefen(n, ids("debugging")))
        assertTrue(pin.einloesen(n, ids("debugging")))
        assertFalse(pin.pruefen(n, ids("debugging"))) { "nach dem Einloesen ist er verbraucht" }
        assertFalse(pin.einloesen(n, ids("debugging")))
    }

    @Test
    fun `pruefen urteilt wie einloesen - Umfang, Frist, Epoche`() {
        pin.bestaetigt()
        val zuGross = pin.nachweis(ids("credentials"))!!
        assertFalse(pin.pruefen(zuGross, umfang))
        assertTrue(pin.pruefen(zuGross, ids("credentials")))
        pin.bestaetigt()
        val alt = pin.nachweis(umfang)!!
        uhr.lauf += PinNachweis.GUELTIG_MS
        assertFalse(pin.pruefen(alt, umfang))
        pin.bestaetigt()
        val vorEpoche = pin.nachweis(umfang)!!
        pin.verfallen()
        assertFalse(pin.pruefen(vorEpoche, umfang))
    }

    @Test
    fun `pruefen bei fremdem Dienst - nur Einmal-Token fuer genau diesen Auftrag und Umfang`() {
        fremd = true
        pin.bestaetigt()
        val n = pin.nachweis(umfang, auftrag)!!
        assertFalse(pin.pruefen(n, ids("credentials"), auftrag)) { "Teilmenge zaehlt nicht" }
        assertFalse(pin.pruefen(n, umfang, andererAuftrag))
        assertTrue(pin.pruefen(n, umfang, auftrag))
        assertTrue(pin.einloesen(n, umfang, auftrag))
    }
}
