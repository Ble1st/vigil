package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.testing.FakeBootgrundlinienablage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * N12 Boot-Integrität: TOFU-Grundlinie, GEFAHR bei Schlüsselwechsel/entsperrt/nicht verifiziert, WARNUNG bei
 * Patch-Rückgang und Hash-Wechsel ohne Update, OTA schreibt fort, nicht attestierbar ⇒ Ausfall (W-07), Entprellung,
 * „übernehmen“ nur über den PIN-Pfad, Protokoll nur mit Prüfwerten.
 */
class BootintegritaetTest {
    private val schluessel = "a1".repeat(32)
    private val hash = "b2".repeat(32)
    private val basis = Bootmerkmale(schluessel, true, "VERIFIED", hash, 202_609L, 20_260_905L, 20_260_905L)

    private class Lauf(val welt: WaechterWelt = WaechterWelt()) {
        var probe: Integritaetsprobe? = null
        var wirft: Boolean = false
        val ablage = FakeBootgrundlinienablage()
        val mitteilungen = mutableListOf<Mitteilung>()
        val waechter = BootintegritaetWaechter(
            leser = {
                check(!wirft) { "Keystore" }
                probe
            },
            ablage = ablage,
            u = welt.umgebung,
            mitteilen = { mitteilungen += it },
        )

        fun mit(m: Bootmerkmale): Laufbericht {
            probe = Integritaetsprobe(m)
            return waechter.laufen()
        }

        fun faellt(): Boolean = welt.gesundheit.stand().von(Waechter.BOOT_INTEGRITAET).faellt
    }

    @Test
    fun `erster sauberer Lauf setzt die Grundlinie ohne Meldung`() {
        val l = Lauf()
        val b = l.mit(basis)
        assertEquals(basis, l.ablage.g?.merkmale)
        assertEquals(0, b.ereignisse)
        assertTrue(l.mitteilungen.isEmpty())
        assertEquals(1, l.welt.zustaende().size)
        assertTrue(l.welt.zustaende().single().startsWith("Grundlinie gesetzt"))
        assertFalse(l.faellt())
        // Zweiter Lauf, gleicher Stand: nichts geschrieben, nichts gemeldet.
        l.mit(basis)
        assertEquals(1, l.ablage.schreibvorgaenge)
        assertEquals(1, l.welt.zustaende().size)
    }

    @Test
    fun `Protokoll und Meldung tragen nur Pruefwerte, nie Rohwerte`() {
        val l = Lauf()
        l.mit(basis)
        l.mit(basis.copy(bootSchluessel = "c3".repeat(32)))
        val texte = l.welt.zustaende() + l.mitteilungen.map { it.lang }
        assertTrue(texte.none { schluessel in it || hash in it || "c3".repeat(32) in it }) { texte.toString() }
        assertTrue(texte.any { pruefwert(schluessel) in it && pruefwert("c3".repeat(32)) in it })
    }

    @Test
    fun `Schluesselwechsel - GEFAHR, Grundlinie bleibt, einmal gemeldet`() {
        val l = Lauf()
        l.mit(basis)
        val fremd = basis.copy(bootSchluessel = "c3".repeat(32))
        val b = l.mit(fremd)
        assertEquals(1, b.ereignisse)
        assertEquals(Meldestufe.GEFAHR, l.mitteilungen.single().stufe)
        assertEquals(basis, l.ablage.g?.merkmale)
        assertFalse(l.faellt())
        l.mit(fremd)
        assertEquals(1, l.mitteilungen.size)
        // Zurück zum alten Stand: Merkmal gelöscht, ein erneuter Wechsel meldet wieder.
        l.mit(basis)
        l.mit(fremd)
        assertEquals(2, l.mitteilungen.size)
    }

    @Test
    fun `entsperrt und nicht verifiziert - GEFAHR, auch ohne Grundlinie, keine Grundlinie aus unsauberem Stand`() {
        val l = Lauf()
        l.mit(basis.copy(gesperrt = false, zustand = "UNVERIFIED"))
        assertNull(l.ablage.g)
        assertEquals(
            listOf(Bootregel.ENTSPERRT.titel, Bootregel.NICHT_VERIFIZIERT.titel),
            l.mitteilungen.map { it.titel },
        )
        assertTrue(l.mitteilungen.all { it.stufe == Meldestufe.GEFAHR })
        val s = BootBewerter.bewerten(basis, basis.copy(zustand = "SELF_SIGNED"))
        assertEquals(listOf(Bootregel.NICHT_VERIFIZIERT), s.befunde)
    }

    @Test
    fun `OTA - Patch gestiegen und Hash neu - Grundlinie fortgeschrieben, Protokollzeile, keine Meldung`() {
        val l = Lauf()
        l.mit(basis)
        val ota = basis.copy(bootHash = "d4".repeat(32), osPatch = 202_610L, vendorPatch = 20_261_005L)
        l.mit(ota)
        assertEquals(ota, l.ablage.g?.merkmale)
        assertTrue(l.mitteilungen.isEmpty())
        assertTrue(l.welt.zustaende().last().startsWith("Systemupdate erkannt"))
    }

    @Test
    fun `Hash-Wechsel ohne Patch-Aenderung - WARNUNG`() {
        val b = BootBewerter.bewerten(basis, basis.copy(bootHash = "d4".repeat(32)))
        assertEquals(listOf(Bootregel.HASH_OHNE_UPDATE), b.befunde)
        assertNull(b.grundlinie)
        assertEquals(Meldestufe.WARNUNG, Bootregel.HASH_OHNE_UPDATE.stufe)
    }

    @Test
    fun `Patch-Rueckgang oder weggefallener Patchlevel - WARNUNG, Monatsform vergleichbar`() {
        val zurueck = BootBewerter.bewerten(basis, basis.copy(osPatch = 202_608L, bootHash = "d4".repeat(32)))
        assertTrue(Bootregel.PATCH_ZURUECK in zurueck.befunde)
        assertTrue(Bootregel.HASH_OHNE_UPDATE in zurueck.befunde)
        val weg = BootBewerter.bewerten(basis, basis.copy(vendorPatch = null))
        assertEquals(listOf(Bootregel.PATCH_ZURUECK), weg.befunde)
        // Vendor einmal JJJJMM, einmal JJJJMMTT: 202609 == 20260900 < 20260905.
        assertEquals(20_260_900L, BootBewerter.patch(202_609L))
        val form = BootBewerter.bewerten(basis.copy(vendorPatch = 202_609L), basis)
        assertTrue(form.befunde.isEmpty())
        assertTrue(form.update)
    }

    @Test
    fun `nicht attestierbar, Leser wirft, Grundlinie unlesbar oder nicht schreibbar - Ausfall statt Erfolg (W-07)`() {
        val l = Lauf()
        l.probe = Integritaetsprobe(null, "Software-Stufe")
        assertEquals("Boot-Integrität nicht attestierbar (Software-Stufe)", l.waechter.laufen().ausfall)
        assertTrue(l.faellt())
        l.wirft = true
        assertTrue(l.waechter.laufen().ausfall != null)
        l.wirft = false
        l.ablage.wirft = true
        assertEquals("Grundlinie nicht lesbar", l.mit(basis).ausfall)
        l.ablage.wirft = false
        l.ablage.schreibfehler = true
        assertEquals("Grundlinie nicht schreibbar", l.mit(basis).ausfall)
        l.ablage.schreibfehler = false
        l.mit(basis)
        assertFalse(l.faellt())
    }

    @Test
    fun `uebernehmen - Grundlinie gleich Ist mit Nachweis, nicht attestierbar ergibt false`() {
        val l = Lauf()
        l.mit(basis)
        val fremd = basis.copy(bootSchluessel = "c3".repeat(32))
        l.mit(fremd)
        assertTrue(l.waechter.uebernehmbar)
        l.probe = Integritaetsprobe(fremd)
        assertTrue(l.waechter.uebernehmen(Waechterlauf.MIT_PIN))
        assertEquals(fremd, l.ablage.g?.merkmale)
        assertTrue(l.welt.zustaende().last().startsWith("Grundlinie übernommen (mit PIN)"))
        l.mit(fremd)
        assertEquals(1, l.mitteilungen.size)
        l.probe = Integritaetsprobe(null, "Kette ungültig")
        assertFalse(l.waechter.uebernehmen(Waechterlauf.MIT_PIN))
    }
}
