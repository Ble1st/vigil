package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Befehl
import de.ble1st.vigil.kern.reaktion.Neustartmarke
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionslage
import de.ble1st.vigil.kern.reaktion.Reaktionsplanung
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.testing.Eigenschaft
import de.ble1st.vigil.testing.FakeBremsAblage
import de.ble1st.vigil.testing.FakePfeffer
import de.ble1st.vigil.testing.FakePinAblage
import de.ble1st.vigil.testing.FakeUhr
import de.ble1st.vigil.testing.FakeZufall
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.orNull
import io.kotest.property.arbitrary.subsequence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** #43 Notfall-PIN (PN-1): eigener Hash, ≠ Haupt-PIN, Erkennung wie „falsch“, Ereignis stumm, nie Löschen. */
class NotfallPinTest {
    private val uhr = FakeUhr()
    private val ablage = FakePinAblage()
    private val bremse = FakeBremsAblage()
    private val frisch = FrischePin(uhr)
    private val zeilen = mutableListOf<Eintrag>()
    private val ereignisse = mutableListOf<Ereignis>()
    private var boot = 1L
    private val stelle = Nachweisstelle(
        ablage, bremse, FakePfeffer(), FakeZufall(), uhr, { boot }, frisch, notfall = { ereignisse += it },
    ) {
        zeilen += it
        Result.success(Unit)
    }

    private fun pin(s: String) = s.toCharArray()

    private fun einrichten() {
        assertEquals(PinSetzung.Gesetzt, stelle.pinSetzen(pin(HAUPT), pin(HAUPT)))
        assertEquals(NotfallSetzung.Gesetzt, stelle.notfallSetzen(pin(NOTFALL), pin(NOTFALL)))
    }

    @Test
    fun `PN-1 Notfall-PIN gleich Haupt-PIN wird abgelehnt, ebenso eine neue Haupt-PIN gleich der Notfall-PIN`() {
        assertEquals(NotfallSetzung.KeineHauptPin, stelle.notfallSetzen(pin(NOTFALL), pin(NOTFALL)))
        stelle.pinSetzen(pin(HAUPT), pin(HAUPT))
        assertEquals(NotfallSetzung.GleichHauptPin, stelle.notfallSetzen(pin(HAUPT), pin(HAUPT)))
        assertEquals(NotfallSetzung.Ungleich, stelle.notfallSetzen(pin(NOTFALL), pin("592731")))
        assertEquals(NotfallSetzung.Mangel(PinMangel.FOLGE), stelle.notfallSetzen(pin("123456"), pin("123456")))
        assertNull(ablage.stand.notfall)
        assertEquals(NotfallSetzung.Gesetzt, stelle.notfallSetzen(pin(NOTFALL), pin(NOTFALL)))
        val r = stelle.pinAendern(pin(HAUPT), pin(NOTFALL), pin(NOTFALL))
        assertEquals(PinAenderung.Mangel(PinMangel.WIE_NOTFALL), r)
        assertTrue(zeilen.any { it.inhalt == "Notfall-PIN gesetzt" })
        assertFalse(zeilen.any { it.inhalt.contains(NOTFALL) })
    }

    @Test
    fun `Notfall-PIN wird wie falsch beantwortet, erzeugt NOTFALL_PIN und sperrt bis zum Neustart`() {
        einrichten()
        val a = stelle.pinPruefen(pin(NOTFALL))
        assertTrue(a is Pinantwort.Falsch) { "$a" }
        assertEquals(Ereignisart.NOTFALL_PIN, ereignisse.single().art)
        assertEquals(Meldestufe.GEFAHR, ereignisse.single().stufe)
        // Bis zum Neustart ist auch die richtige PIN „falsch“ (Dialog verrät nichts).
        assertTrue(stelle.pinPruefen(pin(HAUPT)) is Pinantwort.Falsch)
        assertFalse(stelle.biometrieBestanden {})
        boot = 2L
        assertEquals(Pinantwort.Bestanden, stelle.pinPruefen(pin(HAUPT)))
        // Eine gewöhnliche falsche PIN löst nichts aus.
        assertTrue(stelle.pinPruefen(pin("592731")) is Pinantwort.Falsch)
        assertEquals(1, ereignisse.size)
    }

    /**
     * **E-83:** Die Sperre nach der Notfall-PIN ist an `BOOT_COUNT` gebunden und gespeichert – eine **neue**
     * Nachweisstelle (Prozessneustart) mit derselben Marke antwortet weiter „falsch“; ein neuer Boot hebt sie auf; eine
     * unlesbare Marke sperrt nie.
     */
    @Test
    fun `E-83 Notfall-Sperre ueberlebt einen Prozessneustart, nicht einen Neustart`() {
        val marke = Notfallmarke.nurImSpeicher()
        fun stelle() = Nachweisstelle(
            ablage, bremse, FakePfeffer(), FakeZufall(), uhr, { boot }, frisch, notfall = { ereignisse += it },
            marke = marke,
        ) { Result.success(Unit) }
        val erste = stelle()
        assertEquals(PinSetzung.Gesetzt, erste.pinSetzen(pin(HAUPT), pin(HAUPT)))
        assertEquals(NotfallSetzung.Gesetzt, erste.notfallSetzen(pin(NOTFALL), pin(NOTFALL)))
        assertTrue(erste.pinPruefen(pin(NOTFALL)) is Pinantwort.Falsch)
        assertEquals(1L, marke.lesen())
        // Prozessneustart: neue Instanz, gleicher Boot ⇒ weiter „falsch“, auch die richtige PIN.
        val zweite = stelle()
        assertTrue(zweite.pinPruefen(pin(HAUPT)) is Pinantwort.Falsch)
        assertFalse(zweite.biometrieBestanden {})
        // Neuer Boot ⇒ wieder richtig.
        boot = 2L
        assertEquals(Pinantwort.Bestanden, stelle().pinPruefen(pin(HAUPT)))
        // Unlesbare Marke ⇒ keine Dauersperre.
        val kaputt = object : Notfallmarke {
            override fun lesen(): Long? = error("unlesbar")

            override fun schreiben(boot: Long): Result<Unit> = Result.failure(IllegalStateException())
        }
        val dritte =
            Nachweisstelle(ablage, bremse, FakePfeffer(), FakeZufall(), uhr, { boot }, frisch, marke = kaputt) {
                Result.success(Unit)
            }
        assertEquals(Pinantwort.Bestanden, dritte.pinPruefen(pin(HAUPT)))
    }

    /**
     * **Bugfind H1:** Die Notfall-Sperre (#43/E-83) gilt auch für den Code-Pfad – `codeVorpruefen` und
     * `pinMitCode` dürfen während der Sperre weder prüfen noch eine neue PIN setzen; sonst wäre die Sperre
     * „jede Eingabe falsch bis zum Neustart“ über „PIN vergessen“ aufgehoben, ohne dass der Notfall-PIN-Inhaber
     * etwas merkt.
     */
    @Test
    fun `H1 Notfall-Sperre blockiert auch codeVorpruefen und pinMitCode`() {
        einrichten()
        val codes = requireNotNull(stelle.codesErzeugen(ersetzen = false))
        // Ohne Sperre funktioniert der Code-Pfad normal.
        assertEquals(Pinantwort.Bestanden, stelle.codeVorpruefen(codes[0].toCharArray()))
        val neu = pin("693825")
        assertEquals(PinNeuMitCode.Gesetzt(4), stelle.pinMitCode(codes[0].toCharArray(), neu, neu.copyOf()))
        // Frische Codes für die Sperr-Phase.
        val frische = requireNotNull(stelle.codesErzeugen(ersetzen = true))
        // Notfall-PIN auslösen ⇒ Sperre bis zum Neustart.
        assertTrue(stelle.pinPruefen(pin(NOTFALL)) is Pinantwort.Falsch)
        // H1: der Code-Pfad antwortet wie „falsch“ (zählt als Fehlversuch) und setzt keine PIN.
        assertTrue(stelle.codeVorpruefen(frische[0].toCharArray()) is Pinantwort.Falsch)
        val r = stelle.pinMitCode(frische[0].toCharArray(), pin("271840"), pin("271840"))
        assertTrue(r is PinNeuMitCode.CodeAbgelehnt) { "$r" }
        assertTrue((r as PinNeuMitCode.CodeAbgelehnt).antwort is Pinantwort.Falsch)
        // Neuer Boot hebt die Sperre auf: die alte PIN gilt, die PIN wurde nicht heimlich geändert,
        // der Code ist nicht verbraucht.
        boot = 2L
        assertEquals(Pinantwort.Bestanden, stelle.pinPruefen(pin("693825")))
        assertTrue(stelle.pinPruefen(pin("271840")) is Pinantwort.Falsch)
        assertEquals(Pinantwort.Bestanden, stelle.codeVorpruefen(frische[0].toCharArray()))
    }

    @Test
    fun `PIN-Wechsel und PIN vergessen behalten die Notfall-PIN`() {
        einrichten()
        assertEquals(PinAenderung.Geaendert, stelle.pinAendern(pin(HAUPT), pin("693825"), pin("693825")))
        assertTrue(ablage.stand.notfall != null)
        assertTrue(stelle.notfallEntfernen())
        assertNull(ablage.stand.notfall)
    }

    /**
     * **PN-1** (Reaktion): Die Erkennung erzeugt nie Löschen – die Standardreaktion liegt in {`NEUSTART_BFU`,
     * `SPERREN`, `MELDEN`}, keine Aktion löscht, und für jede Teilmenge davon und jede Lage plant die Reaktion nur
     * Befehle daraus; `MELDEN` postet nie (stumm).
     */
    @Test
    fun `PN-1 Notfall-Reaktion nur Neustart, Sperren, Melden stumm, nie Loeschen`() {
        val kern = setOf(Aktion.NEUSTART_BFU, Aktion.SPERREN, Aktion.MELDEN)
        assertTrue(Aktion.entries.none { it.name.contains("LOESCH") || it.name.contains("WIPE") })
        assertTrue(Reaktionstabelle.standard(Ereignisart.NOTFALL_PIN).map { it.aktion }.toSet().all { it in kern })
        assertTrue(kern.all { it in Reaktionstabelle.erlaubt(Ereignisart.NOTFALL_PIN) })
        val erlaubt = kern
        val e = Ereignis(Ereignisart.NOTFALL_PIN, 1L, 1L, Nachweisstelle.NOTFALL_QUELLE)
        Eigenschaft.fuerAlle(
            Arb.subsequence(erlaubt.toList()),
            Arb.boolean(),
            Arb.long(0L..1_000_000L).orNull(0.3),
        ) { aktionen, afu, marke ->
            val belegung = aktionen.map { Reaktion(it) }.toSet()
            val lage = Reaktionslage(afu, false, 3L, 900_000L, Soll.LEER)
            val befehle = Reaktionsplanung.planen(e, belegung, lage, marke?.let { Neustartmarke(3L, it) }, false)
            assertTrue(befehle.all { it.aktion in erlaubt })
            assertTrue(befehle.none { it is Befehl.Melden }) { "$befehle" }
        }
        assertNull(Meldekanal.fuerEreignis(Ereignisart.NOTFALL_PIN, Meldestufe.GEFAHR))
        assertEquals(Meldekanal.GEFAHR, Meldekanal.fuerEreignis(Ereignisart.USB_BEI_SPERRE, Meldestufe.GEFAHR))
    }

    private companion object {
        const val HAUPT = "482916"
        const val NOTFALL = "730518"
    }
}
