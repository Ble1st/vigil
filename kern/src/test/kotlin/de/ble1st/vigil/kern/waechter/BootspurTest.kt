package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.reaktion.Neustartmarke
import de.ble1st.vigil.testing.Eigenschaft
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** #35 Boot-Spur (PB-1, PB-2), #36 abgesicherter Start, #37 unerwarteter Neustart. */
class BootspurTest {
    private val arbStand = arbitrary { rs ->
        val gesehen = Arb.long(1L..20L).sample(rs).value
        Bootspurstand(
            gesehen = gesehen,
            sauber = Arb.long(1L..20L).orNull(0.5).sample(rs).value,
            sicherGemeldet = Arb.long(1L..20L).orNull(0.7).sample(rs).value,
            unerwartet = List(Arb.long(0L..5L).sample(rs).value.toInt()) { 1_000L * it },
        )
    }

    private val arbLage = arbitrary { rs ->
        val probe = if (Arb.boolean().sample(rs).value) {
            Gegenprobe(
                Arb.boolean().sample(rs).value, Arb.boolean().sample(rs).value, Arb.boolean().sample(rs).value,
                Arb.boolean().sample(rs).value,
            )
        } else {
            null
        }
        Bootlage(
            boot = Arb.long(1L..22L).sample(rs).value,
            sicherJetzt = Arb.boolean().sample(rs).value,
            sicherGesperrt = Arb.boolean().sample(rs).value,
            vigilNeustart = Arb.long(1L..20L).orNull(0.5).sample(rs).value?.let { Neustartmarke(it, 5L, "Test") },
            gegenprobe = probe,
            wandMs = 10_000L,
            safeBootImSoll = Arb.boolean().sample(rs).value,
        )
    }

    /** **PB-1** „Boot-Spur idempotent je BOOT_COUNT“: ein zweiter Lauf im selben Boot meldet und ändert nichts. */
    @Test
    fun `PB-1 Boot-Spur idempotent je BOOT_COUNT`() = Eigenschaft.fuerAlle(arbStand.orNull(0.1), arbLage) { alt, l ->
        val erst = BootspurBewerter.bewerten(alt, l)
        val zweit = BootspurBewerter.bewerten(erst.stand, l)
        assertTrue(zweit.meldungen.isEmpty()) { "$alt / $l ⇒ ${zweit.meldungen}" }
        assertEquals(erst.stand, zweit.stand)
        assertNull(zweit.zeile)
    }

    /** **PB-2** „Vigil-eigener Neustart ⇒ nie UNERWARTET“: Merker im gesehenen Boot ⇒ kein `UNERWARTETER_NEUSTART`. */
    @Test
    fun `PB-2 Vigil-eigener Neustart ist nie unerwartet`() = Eigenschaft.fuerAlle(arbStand, arbLage) { alt, l ->
        val marke = Neustartmarke(checkNotNull(alt.gesehen), 1L, "Reaktion FEHLVERSUCHE_SCHWELLE")
        val mitMerker = l.copy(vigilNeustart = marke)
        val b = BootspurBewerter.bewerten(alt, mitMerker)
        assertTrue(b.meldungen.none { it.art == Ereignisart.UNERWARTETER_NEUSTART }) { "$alt / $mitMerker" }
    }

    @Test
    fun `Erster Lauf ist Grundlinie ohne Meldung`() {
        val b = BootspurBewerter.bewerten(null, lage(5L))
        assertTrue(b.meldungen.isEmpty())
        assertEquals(5L, b.stand.gesehen)
    }

    @Test
    fun `Unerwarteter Neustart - HINWEIS, mehr als 3 in 24 h WARNUNG, sauber oder Sicherheitsprotokoll nie`() {
        val alt = Bootspurstand(gesehen = 4L)
        val b = BootspurBewerter.bewerten(alt, lage(5L))
        assertEquals(Meldestufe.HINWEIS, b.meldungen.single().stufe)
        assertEquals(Ereignisart.UNERWARTETER_NEUSTART, b.meldungen.single().art)
        val viele = BootspurBewerter.bewerten(alt.copy(unerwartet = listOf(9_000L, 9_100L, 9_200L)), lage(5L))
        assertEquals(Meldestufe.WARNUNG, viele.meldungen.single().stufe)
        assertTrue(BootspurBewerter.bewerten(alt.copy(sauber = 4L), lage(5L)).meldungen.isEmpty())
        val probe = Gegenprobe(startGesehen = true, herunterGefahren = true, entsperrt = true, vigilLief = true)
        assertTrue(BootspurBewerter.bewerten(alt, lage(5L).copy(gegenprobe = probe)).meldungen.isEmpty())
        // Zeiten älter als 24 h zählen nicht.
        val alte = BootspurBewerter.bewerten(alt.copy(unerwartet = listOf(-99_000_000L, 1L, 2L)), lage(5L))
        assertEquals(Meldestufe.HINWEIS, alte.meldungen.single().stufe)
    }

    @Test
    fun `Abgesicherter Start - Luecke WARNUNG, mit Beleg und Soll GEFAHR, gesperrt HINWEIS, nie unerwartet`() {
        val alt = Bootspurstand(gesehen = 4L)
        val luecke = BootspurBewerter.bewerten(alt, lage(6L))
        assertEquals(listOf(Ereignisart.ABGESICHERTER_START), luecke.meldungen.map { it.art })
        assertEquals(Meldestufe.WARNUNG, luecke.meldungen.single().stufe)
        val beleg = Gegenprobe(startGesehen = true, herunterGefahren = false, entsperrt = true, vigilLief = false)
        val soll = BootspurBewerter.bewerten(alt, lage(6L).copy(gegenprobe = beleg, safeBootImSoll = true))
        assertEquals(Meldestufe.GEFAHR, soll.meldungen.single().stufe)
        val gesperrt = BootspurBewerter.bewerten(alt, lage(6L).copy(sicherGesperrt = true))
        assertEquals(Meldestufe.HINWEIS, gesperrt.meldungen.single().stufe)
        val jetzt = BootspurBewerter.bewerten(alt.copy(gesehen = 6L), lage(6L).copy(sicherJetzt = true))
        assertEquals(Ereignisart.ABGESICHERTER_START, jetzt.meldungen.single().art)
        assertTrue(BootspurBewerter.bewerten(jetzt.stand, lage(6L).copy(sicherJetzt = true)).meldungen.isEmpty())
    }

    @Test
    fun `Gegenprobe - letzter Abschnitt nach OS_STARTUP, Vigil-Prozess erkannt`() {
        val e = listOf(
            Sicherheitslogeintrag(1, Sicherheitstag.OS_SHUTDOWN.nummer, 1L, emptyList()),
            Sicherheitslogeintrag(2, Sicherheitstag.OS_STARTUP.nummer, 2L, listOf("green", "enforcing")),
            Sicherheitslogeintrag(3, Sicherheitstag.KEYGUARD_DISMISSED.nummer, 3L, emptyList()),
            Sicherheitslogeintrag(4, Sicherheitstag.APP_PROCESS_START.nummer, 4L, listOf("de.ble1st.vigil:x")),
        )
        val g = checkNotNull(Gegenprobe.aus(e, "de.ble1st.vigil"))
        assertEquals(Gegenprobe(startGesehen = true, herunterGefahren = false, entsperrt = true, vigilLief = true), g)
        assertNull(Gegenprobe.aus(emptyList(), "de.ble1st.vigil"))
    }

    private class Spur(var s: Bootspurstand? = null) : Bootspurablage {
        override fun lesen(): Bootspurstand? = s

        override fun schreiben(s: Bootspurstand): Result<Unit> = Result.success(Unit).also { this.s = s }
    }

    @Test
    fun `Waechter - Shutdown-Marke macht den naechsten Boot sauber, Gegenprobe nur bei neuem Boot gelesen`() {
        val w = WaechterWelt()
        var boot = 7L
        var gelesen = 0
        val spur = Spur()
        val q = Bootspurquellen(
            leser = { Bootprobe(boot, sicherJetzt = false, sicherGesperrt = false) },
            ablage = spur,
            vigilNeustart = { null },
            vorNeustart = {
                gelesen++
                null
            },
            paket = "de.ble1st.vigil",
            safeBootImSoll = { false },
        )
        val b = BootspurWaechter(q, w.umgebung)
        b.laufen()
        b.laufen()
        assertEquals(0, gelesen)
        assertTrue(b.herunterfahren())
        boot = 8L
        b.laufen()
        assertEquals(1, gelesen)
        assertTrue(w.ereignisse.isEmpty())
        assertTrue(w.zustaende().any { it.contains("sauber heruntergefahren") })
        boot = 9L
        b.laufen()
        assertEquals(Ereignisart.UNERWARTETER_NEUSTART, w.ereignisse.single().art)
    }

    private fun lage(boot: Long) = Bootlage(boot, false, false, null, null, 10_000L)
}
