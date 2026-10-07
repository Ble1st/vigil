package de.ble1st.vigil.daten

import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.Kettenpruefung
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.Codepoint
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.ascii
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.choice
import io.kotest.property.arbitrary.cyrillic
import io.kotest.property.arbitrary.egyptianHieroglyphs
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.string
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Eigenschaften der Protokolldatei auf echten Dateien (je Fall ein frischer Temp-Ordner, fester Startwert):
 * * **PD1** Nach beliebiger Folge von Anhängen (dazwischen Kürzungen und Prozessneustarts) ist die Kette INTAKT.
 * * **PD2** Abschneiden des letzten Schreibvorgangs an beliebiger Byte-Position (mit oder ohne Null-Bytes
 *   dahinter, Kopf noch alt) ⇒ ABBRUCH oder INTAKT, nie BRUCH; nach dem Start wieder INTAKT.
 */
class ProtokollEigenschaftenTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val text: Arb<String> = Arb.choice(
        Arb.string(0..40, Codepoint.ascii()),
        Arb.string(0..20, Codepoint.cyrillic()),
        Arb.string(0..10, Codepoint.egyptianHieroglyphs()),
    )

    private sealed interface Schritt {
        data class Anhaengen(val text: String) : Schritt

        data class Kuerzen(val behalten: Int) : Schritt

        data object Neustart : Schritt
    }

    private val schritt: Arb<Schritt> = arbitrary {
        when (Arb.int(0..9).bind()) {
            0 -> Schritt.Kuerzen(Arb.int(1..5).bind())
            1 -> Schritt.Neustart
            else -> Schritt.Anhaengen(text.bind())
        }
    }

    @Test
    fun `PD1 - nach beliebiger Folge von Anhaengen ist die Kette intakt`() {
        fuerAlle(Arb.list(schritt, 0..15), durchlaeufe = DURCHLAEUFE) { schritte ->
            val ordner = tmp.newFolder()
            var w = ProtokollWelt(ordner)
            schritte.forEach { s ->
                when (s) {
                    is Schritt.Anhaengen -> w.protokoll.eintragen(w.eintrag(s.text)).getOrThrow()
                    is Schritt.Kuerzen -> w.protokoll.kuerzen(s.behalten).getOrThrow()
                    Schritt.Neustart -> w = ProtokollWelt(ordner, uhr = w.uhr).also { it.start.pruefen() }
                }
            }
            assertEquals(Kettenbefund.Intakt(w.datei.zeilen().size), w.protokoll.pruefen())
            ordner.deleteRecursively()
        }
    }

    @Test
    fun `PD2 - Abschneiden an beliebiger Byte-Position ist Abbruch oder intakt, nie Bruch`() {
        val faelle = Arb.list(text, 0..6)
        fuerAlle(faelle, Arb.int(0..Int.MAX_VALUE), Arb.boolean(), durchlaeufe = DURCHLAEUFE) { vorher, wo, nullen ->
            val ordner = tmp.newFolder()
            val w = ProtokollWelt(ordner)
            vorher.forEach { w.protokoll.eintragen(w.eintrag(it)).getOrThrow() }
            val kopf = w.datei.kopf() ?: Kettenkopf.LEER
            val z = checkNotNull(Kette.anhaengen(kopf, w.eintrag("letzte äöü"), w.schluessel))
            val ganz = (Kette.text(z) + "\n").toByteArray()
            val schnitt = wo % (ganz.size + 1)
            w.roh(ganz.copyOf(schnitt) + ByteArray(if (nullen) 1 + wo % NULLEN else 0))

            val befund = Kettenpruefung.pruefen(w.datei.zeilen(), w.datei.kopf(), w.schluessel)
            assertFalse("Bruch bei Schnitt $schnitt/${ganz.size}: $befund", befund is Kettenbefund.Bruch)
            assertTrue(befund is Kettenbefund.Abbruch || befund is Kettenbefund.Intakt)

            val bericht = ProtokollWelt(ordner, uhr = w.uhr).start.pruefen()
            assertTrue("${bericht.nachher}", bericht.nachher is Kettenbefund.Intakt)
            val danach = ProtokollWelt(ordner, uhr = w.uhr)
            danach.protokoll.eintragen(danach.eintrag("danach")).getOrThrow()
            assertEquals(Kettenbefund.Intakt(danach.datei.zeilen().size), danach.protokoll.pruefen())
            ordner.deleteRecursively()
        }
    }

    private companion object {
        /** Echte Dateien mit fsync: weniger Fälle als die reinen Kern-Eigenschaften (2 000), gleicher Startwert. */
        const val DURCHLAEUFE = 500
        const val NULLEN = 64
    }
}
