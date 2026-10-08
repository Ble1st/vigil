package de.ble1st.vigil.kern.bericht

import de.ble1st.vigil.testing.Eigenschaft
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** M6 Dl. 2: Export-Erinnerung (#55) – Zustand, Füllstand, einmal je Fälligkeit (PE-E1). */
class ExporterinnerungTest {
    private val tag = Exporterinnerung.TAG_MS
    private val jetzt = 1_800_000_000_000L

    private fun lage(letzter: Long?, offen: Long? = 0, jetztMs: Long = jetzt) =
        Exportlage(letzter, jetztMs, offen, GRENZE)

    @Test
    fun `alt nach 30 Tagen oder nie, Fuellstand ueber 80 Prozent, Uhr zurueck zaehlt nicht`() {
        assertEquals(Exportgrund.ALT, Exporterinnerung.grund(lage(null)))
        assertEquals(Exportgrund.KEINER, Exporterinnerung.grund(lage(jetzt - 30 * tag)))
        assertEquals(Exportgrund.ALT, Exporterinnerung.grund(lage(jetzt - 31 * tag)))
        assertEquals(Exportgrund.KEINER, Exporterinnerung.grund(lage(jetzt + 5 * tag)))
        assertEquals(Exportgrund.KEINER, Exporterinnerung.grund(lage(jetzt, offen = GRENZE * 80L / 100)))
        assertEquals(Exportgrund.FUELLSTAND, Exporterinnerung.grund(lage(jetzt, offen = GRENZE * 81L / 100)))
        assertEquals(Exportgrund.KEINER, Exporterinnerung.grund(lage(jetzt, offen = null)))
        assertNull(Exporterinnerung.faelligkeit(lage(jetzt)))
        assertTrue(Exporterinnerung.text(lage(null)).contains("noch nie"))
    }

    @Test
    fun `Wochenbericht nennt dieselbe Erinnerung`() {
        val f = Berichtsfakten(jetzt, null, emptyList(), de.ble1st.vigil.kern.protokoll.Kettenbefund.Intakt(0))
        assertEquals(Exporterinnerung.text(lage(null)), Wochenberichte.erstellen(emptyList(), f).exportZeile)
        val frisch = f.copy(letzterExportWandMs = jetzt, exportOffeneZeilen = 10, exportGrenze = GRENZE)
        assertNull(Wochenberichte.erstellen(emptyList(), frisch).exportZeile)
    }

    @Test
    fun `eine Faelligkeit wird einmal gemeldet, ein neuer Export eroeffnet eine neue, 7 Tage entprellt`() {
        var s = Erinnerungsstand()
        val l = lage(null)
        assertTrue(Exporterinnerung.melden(l, s))
        s = Exporterinnerung.gemeldet(l)
        assertFalse(Exporterinnerung.melden(lage(null, jetztMs = jetzt + 60 * tag), s))
        // Neuer Export, 31 Tage später wieder fällig: neue Fälligkeit.
        val danach = lage(jetzt + tag, jetztMs = jetzt + 33 * tag)
        assertTrue(Exporterinnerung.melden(danach, s))
        // Neue Fälligkeit binnen 7 Tagen nach der letzten Meldung: entprellt.
        val bald = lage(jetzt + tag, offen = GRENZE.toLong(), jetztMs = jetzt + 3 * tag)
        assertFalse(Exporterinnerung.melden(bald, s))
    }

    /**
     * PE-E1: Über eine beliebige Folge von 6-h-Prüfungen mit Exporten und wachsendem Protokoll wird jede Fälligkeit
     * **höchstens einmal** gemeldet – und eine Fälligkeit, die mindestens 7 Tage (+ 6 h) anhält, **genau einmal**.
     */
    @Test
    fun `PE-E1 Erinnerung genau einmal je Faelligkeit`() = Eigenschaft.fuerAlle(
        Arb.list(Arb.int(0, 400), 0..6),
        Arb.long(0, 60),
        durchlaeufe = 300,
    ) { exportSchritte, zeilenJeSchritt ->
        val schritt = 6 * 60 * 60 * 1000L
        val exporte = exportSchritte.toSet()
        var letzter: Long? = null
        var bisN = 0L
        var n = 0L
        var s = Erinnerungsstand()
        val gemeldet = mutableMapOf<String, Int>()
        val ersteFaellig = mutableMapOf<String, Long>()
        var letzteZeit = 0L
        for (k in 0 until SCHRITTE) {
            val t = jetzt + k * schritt
            letzteZeit = t
            n += zeilenJeSchritt
            if (k in exporte) {
                letzter = t
                bisN = n
            }
            val l = Exportlage(letzter, t, n - bisN, GRENZE)
            Exporterinnerung.faelligkeit(l)?.let { ersteFaellig.putIfAbsent(it, t) }
            if (Exporterinnerung.melden(l, s)) {
                val f = Exporterinnerung.faelligkeit(l)!!
                gemeldet[f] = (gemeldet[f] ?: 0) + 1
                s = Exporterinnerung.gemeldet(l)
            }
        }
        assertTrue(gemeldet.values.all { it == 1 }) { "$gemeldet" }
        // Die zuletzt fällige Sache, die seit ≥ 7 Tagen + 6 h ununterbrochen fällig ist, wurde gemeldet.
        val l = Exportlage(letzter, letzteZeit, n - bisN, GRENZE)
        val f = Exporterinnerung.faelligkeit(l)
        val seit = f?.let { ersteFaellig[it] }
        if (f != null && seit != null && letzteZeit - seit >= Exporterinnerung.ENTPRELLUNG_MS + schritt) {
            assertEquals(1, gemeldet[f]) { "$f seit $seit: $gemeldet" }
        }
    }

    private companion object {
        const val GRENZE = 2_100
        const val SCHRITTE = 4 * 120
    }
}
