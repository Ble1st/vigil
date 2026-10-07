package de.ble1st.vigil.kern.reaktion

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Entprellung
import de.ble1st.vigil.kern.ereignis.Flutschutz
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.PfadArbs
import de.ble1st.vigil.testing.PfadFall
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.subsequence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** PE1–PE4, PE6 (Ereignis-Pipeline und Reaktionen), je 2 000 Fälle, fester Startwert. */
class ReaktionsEigenschaftenTest {
    private val pakete = listOf(ReaktionsWelt.APP, Beispiele.NOTFALL, Beispiele.VIGIL, Beispiele.DIALER)

    private val ereignis: Arb<Ereignis> = arbitrary {
        val art = Arb.enum<Ereignisart>().bind()
        val paket = Arb.element(pakete).bind()
        val nutzlast = art.pflicht.associateWith { if (it == PAKET) paket else Arb.int(0..3).bind().toString() }
        Ereignis(art, Beispiele.JETZT, Arb.long(0L..4 * Flutschutz.FENSTER_MS).bind(), "Arb", nutzlast)
    }

    private val mitBelegung: Arb<Pair<Ereignis, Set<Reaktion>>> = arbitrary {
        val e = ereignis.bind()
        e to belegung(e.art).bind()
    }

    /** Beliebige zulässige Belegung je Art (inklusive RICHTLINIE_EIN mit beliebigen Katalog-IDs). */
    private fun belegung(art: Ereignisart): Arb<Set<Reaktion>> = arbitrary {
        val aktionen = Arb.subsequence(Reaktionstabelle.erlaubt(art).toList()).bind().toSet()
        val r = aktionen.filter { it != Aktion.RICHTLINIE_EIN }.map { Reaktion(it) } +
            if (Aktion.RICHTLINIE_EIN in aktionen) {
                Arb.subsequence(PfadArbs.ID_AUSWAHL).bind().take(3).map { Reaktion(Aktion.RICHTLINIE_EIN, it) }
            } else {
                emptyList()
            }
        r.toSet().ifEmpty { setOf(Reaktion(Aktion.MELDEN)) }
    }

    @Test
    fun `PE1 jede Ereignisart hat Tabellenzeile und Standardaktion`() = fuerAlle(Arb.enum<Ereignisart>()) { art ->
        val erlaubt = Reaktionstabelle.erlaubt(art)
        val standard = Reaktionstabelle.standard(art)
        assertTrue(standard.isNotEmpty())
        assertTrue(erlaubt.containsAll(standard.map { it.aktion })) { "$art: $standard ⊄ $erlaubt" }
        assertTrue(Aktion.MELDEN in erlaubt)
        assertEquals(null, Reaktionstabelle.fehler(art, standard))
        assertEquals(standard, Belegung.STANDARD.fuer(art))
    }

    @Test
    fun `PE2 Reaktion erzeugt nie eine Lockerung`() =
        fuerAlle(mitBelegung, PfadArbs.fall, Arb.boolean()) { eb, f, falt -> pe2(eb, f, falt) }

    private fun pe2(eb: Pair<Ereignis, Set<Reaktion>>, f: PfadFall, falt: Boolean) {
        val (e, reaktionen) = eb
        val w = ReaktionsWelt(f.soll, f.geraetAn)
        w.pfad.fakten = f.fakten
        w.pfad.reaktionsSpeicher.belegung = Belegung().mit(e.art, reaktionen)
        val vorher = w.pfad.speicher.soll
        w.reaktionen.reagieren(e, falt)
        assertTrue(w.pfad.geraet.aufrufe.none { !it.second }) { "Aus-Setzen: ${w.pfad.geraet.aufrufe}" }
        assertTrue(w.pfad.speicher.soll.ids.containsAll(vorher.ids)) { "Soll gelockert" }
        assertTrue(w.pfad.protokoll.zeilen.all { it.herkunft == Herkunft.REAKTION })
        assertTrue(w.pfad.protokoll.zeilen.filter { it.art == Zeilenart.SCHRITT }.all { it.an == true })
        assertFalse(w.pfad.speicher.soll.einfuehrungOffen && !vorher.einfuehrungOffen)
    }

    @Test
    fun `PE3 Entprellung idempotent`() = fuerAlle(Arb.list(ereignis, 1..20)) { folge ->
        var s = Entprellung.Stand()
        folge.sortedBy { it.laufMs }.forEach { e ->
            val einmal = Entprellung.pruefen(s, e)
            val zweimal = Entprellung.pruefen(einmal.stand, e)
            assertFalse(zweimal.durch) { "dasselbe Ereignis zweimal durch: $e" }
            assertEquals(einmal.stand, zweimal.stand)
            s = einmal.stand
        }
    }

    @Test
    fun `PE4 Flutschutz - hoechstens N+1 Zeilen je Art und Fenster`() =
        fuerAlle(Arb.enum<Ereignisart>(), Arb.list(Arb.long(0L..60_000L), 1..80)) { art, abstaende ->
            var s = Flutschutz.Stand()
            var lauf = 0L
            val ausgaben = mutableListOf<Long>()
            abstaende.forEach { d ->
                lauf += d
                val nutzlast = art.pflicht.associateWith { "1" }
                val f = Flutschutz.pruefen(s, Ereignis(art, lauf, lauf, "Arb", nutzlast))
                s = f.stand
                repeat(f.zusammenfassungen.size + if (f.einzeln) 1 else 0) { ausgaben += lauf }
            }
            // Fenster beginnen beim ersten Ereignis nach Ablauf – je Fensterbeginn höchstens N + 1 Zeilen.
            var beginn = -1L
            var imFenster = 0
            ausgaben.forEach { t ->
                if (beginn < 0 || t - beginn >= Flutschutz.FENSTER_MS) {
                    beginn = t
                    imFenster = 0
                }
                imFenster++
                assertTrue(imFenster <= Flutschutz.KONTINGENT + 1) { "$imFenster Zeilen im Fenster ab $beginn" }
            }
        }

    @Test
    fun `PE6 NEUSTART_BFU hoechstens einmal je 10 min, auch ueber Neustarts`() =
        fuerAlle(Arb.list(Arb.long(1_000L..8 * 60_000L), 1..40), Arb.list(Arb.boolean(), 40..40)) { abstaende, fremd ->
            val w = ReaktionsWelt()
            var absolut = 0L
            var boot = 1L
            val zeiten = mutableListOf<Long>()
            abstaende.forEachIndexed { i, d ->
                absolut += d
                w.pfad.uhr.weiter(d)
                if (fremd[i]) { // fremder Neustart dazwischen: neue Laufuhr, neuer Boot
                    boot++
                    w.pfad.uhr.lauf = d
                }
                w.zustand.boot = boot
                val b = w.reaktionen.reagieren(w.ereignis(Ereignisart.FEHLVERSUCHE_SCHWELLE), false)
                if (b.any { it.befehl.aktion == Aktion.NEUSTART_BFU && it.ok && it.befehl is Befehl.Geraet }) {
                    zeiten += absolut
                    boot++ // der Reaktionsneustart selbst
                    w.pfad.uhr.lauf = 0L
                }
            }
            zeiten.zipWithNext().forEach { (a, b) ->
                assertTrue(b - a >= Neustartregel.SPERRFRIST_MS) { "Neustarts bei $a und $b" }
            }
            assertEquals(zeiten.size, w.laufzeit.aufrufe.count { it == "neustart" })
        }

}
