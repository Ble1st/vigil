package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.waechter.SollAbgleich
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **Kamera bei Sperre** (`camera_dpm` als Laufzeitziel der Diebstahl-Sperre): Zustandsmaschine über alle Automaten
 * und den einen Änderungspfad – Abschalten mit der Sperre, Einschalten beim Entsperren, Wiederholen eines
 * gescheiterten Einschaltens, nie etwas, wenn `camera_dpm` im Soll steht, und kein Befund des Soll-Abgleichs.
 */
class KamerasperreTest {
    private val kamera = Kamerasperre.ID

    private class Welt(kameraImSoll: Boolean = false, an: Boolean = true) {
        private val ids: Set<KatalogId> =
            setOfNotNull(Sperrautomaten.DIEBSTAHL_ID, Kamerasperre.ID.takeIf { kameraImSoll })
        val p = PfadWelt(
            Soll.LEER.copy(ids = ids.toSortedSet()),
            geraetAn = if (kameraImSoll) setOf(Kamerasperre.ID) else emptySet(),
            fakten = Beispiele.fakten(emptySet()),
        )
        var gesperrt: Boolean? = true
        var anruf: Boolean? = false
        var werte = Einstellwerte(kameraBeiSperre = an)

        fun lage(): Automatiklage = Automatiklage(
            soll = p.speicher.soll.ids,
            gesperrt = gesperrt,
            afu = true,
            anruf = anruf,
            laufMs = p.uhr.lauf,
            wandMs = p.uhr.wand,
            boot = 1L,
            werte = werte,
            besitz = p.besitz.je.toMap(),
        )

        fun auf(e: Eingang): List<Pair<Automatikbefehl.Laufzeit, Ergebnis>> =
            Automaten.auf(e, lage(), Forensikstand()).second
                .filterIsInstance<Automatikbefehl.Laufzeit>().map { b -> b to p.ausfuehren(b.auftrag) }

        /** Kamera am Gerät abgeschaltet (`camera_dpm` an). */
        val aus: Boolean get() = Kamerasperre.ID in p.geraet.aktiv
        val besitz: Set<String> get() = p.besitz.je[Besitzer.DIEBSTAHL_SPERRE].orEmpty()
    }

    @Test
    fun `Standard aus - die Diebstahl-Sperre laesst die Kamera in Ruhe`() {
        assertFalse(Einstellwerte().kameraBeiSperre)
        val w = Welt(an = false)
        w.auf(Eingang.BildschirmAus)
        assertTrue(w.p.laufzeitgeraet.aktiv.containsAll(Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN))
        assertFalse(w.aus)
        assertTrue(w.p.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `Display aus schaltet ab, Entsperren mit der Besitzliste wieder an`() {
        val w = Welt()
        val befehle = w.auf(Eingang.BildschirmAus)
        assertTrue(w.aus && kamera.wert in w.besitz)
        val eigen = befehle.single { kamera.wert in it.first.auftrag.ziele }.first
        assertEquals(setOf(kamera.wert), eigen.auftrag.ziele)
        assertEquals(Besitzer.DIEBSTAHL_SPERRE, eigen.auftrag.besitzer)
        assertFalse(eigen.ausfallBeiFehler)
        assertTrue(w.p.protokoll.zeilen.isEmpty())
        // Kein Anruf-Bezug: auch während eines Anrufs bleibt sie aus (Videotelefonie am Sperrbildschirm kein Ziel).
        w.anruf = true
        w.auf(Eingang.AnrufWechsel)
        w.auf(Eingang.BildschirmAn)
        assertTrue(w.aus)
        w.gesperrt = false
        w.auf(Eingang.Entsperrt)
        assertFalse(w.aus)
        assertTrue(w.besitz.isEmpty())
        assertEquals(listOf(kamera to true, kamera to false), w.p.geraet.aufrufe)
    }

    @Test
    fun `V-6 und F-06 - erst nach der Nachpruefung bzw beim Boot fail-closed`() {
        val w = Welt()
        w.gesperrt = false
        w.auf(Eingang.BildschirmAus)
        assertFalse(w.aus)
        w.gesperrt = true
        w.auf(Eingang.SperrePruefen)
        assertTrue(w.aus)
        val boot = Welt()
        boot.gesperrt = null
        boot.auf(Eingang.Boot)
        assertTrue(boot.aus)
        val entsperrt = Welt()
        entsperrt.gesperrt = false
        entsperrt.auf(Eingang.Boot)
        assertFalse(entsperrt.aus)
        // N-2: lesbar „gesperrt“ beim Boot ⇒ erst nach der Keyguard-Nachprüfung.
        val nachpruefung = Welt()
        nachpruefung.gesperrt = true
        nachpruefung.auf(Eingang.Boot)
        assertFalse(nachpruefung.aus)
        nachpruefung.auf(Eingang.SperrePruefen)
        assertTrue(nachpruefung.aus)
    }

    @Test
    fun `camera_dpm im Soll - kein Befehl, kein Besitz, die Kamera bleibt aus`() {
        val w = Welt(kameraImSoll = true)
        listOf(Eingang.BildschirmAus, Eingang.SperrePruefen, Eingang.Takt, Eingang.Boot).forEach { e ->
            assertTrue(Kamerasperre.auf(e, w.lage()).isEmpty()) { "$e" }
        }
        w.auf(Eingang.BildschirmAus)
        assertFalse(kamera.wert in w.besitz)
        w.gesperrt = false
        w.auf(Eingang.Entsperrt)
        assertTrue(w.aus)
        assertTrue(w.p.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `camera_dpm kommt bei stehender Sperre in den Soll - Entsperren gibt nur den Besitz ab`() {
        val w = Welt()
        w.auf(Eingang.BildschirmAus)
        assertTrue(w.aus && kamera.wert in w.besitz)
        w.p.speicher.soll = w.p.speicher.soll.copy(ids = (w.p.speicher.soll.ids + kamera).toSortedSet())
        assertTrue(Kamerasperre.auf(Eingang.Takt, w.lage()).isEmpty())
        w.gesperrt = false
        w.auf(Eingang.Entsperrt)
        assertTrue(w.aus) { "Soll-Kamera darf nie zurückgenommen werden" }
        assertTrue(w.besitz.isEmpty())
        assertFalse(kamera to false in w.p.geraet.aufrufe)
    }

    @Test
    fun `Abschalten ohne Wirkung - Protokollzeile, kein Ausfall, die uebrige Sperre wirkt`() {
        val w = Welt()
        w.p.geraet.ignoriertStill = setOf(kamera)
        val r = w.auf(Eingang.BildschirmAus)
        val (befehl, ergebnis) = r.single { kamera.wert in it.first.auftrag.ziele }
        assertFalse(befehl.ausfallBeiFehler)
        assertTrue(ergebnis is Ergebnis.Ausgefuehrt && ergebnis.abbruch != null) { "$ergebnis" }
        assertTrue(w.p.laufzeitgeraet.aktiv.containsAll(Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN))
        assertTrue(w.p.protokoll.zeilen.single().text.contains("nicht wirksam [${kamera.wert}]"))
    }

    @Test
    fun `Einschalten scheitert - Ausfall, Besitz bleibt, naechster Lauf wiederholt`() {
        val w = Welt()
        w.auf(Eingang.BildschirmAus)
        w.p.geraet.schlaegtFehl = setOf(kamera)
        w.gesperrt = false
        val r = w.auf(Eingang.Entsperrt).single()
        assertTrue(r.first.ausfallBeiFehler)
        assertTrue(r.second is Ergebnis.Ausgefuehrt && (r.second as Ergebnis.Ausgefuehrt).abbruch != null)
        assertEquals(setOf(kamera.wert), w.besitz)
        assertTrue(w.aus)
        // 6-h-Lauf: entsperrt und noch eigen ⇒ erneut einschalten; der Befehl zählt als Ausfall, falls er scheitert.
        w.p.geraet.schlaegtFehl = emptySet()
        val wiederholt = w.auf(Eingang.Takt).single { kamera.wert in it.first.auftrag.ziele }
        assertTrue(wiederholt.first.ausfallBeiFehler)
        assertFalse(w.aus)
        assertTrue(w.besitz.isEmpty())
    }

    @Test
    fun `Wert aus bei stehender Sperre - Kamera wieder an, fremd Abgeschaltetes bleibt`() {
        val w = Welt()
        w.auf(Eingang.BildschirmAus)
        w.werte = Einstellwerte()
        w.auf(Eingang.Takt)
        assertFalse(w.aus)
        // Schon vorher (fremd) abgeschaltet: nie eigen, nie zurückgenommen.
        val f = Welt()
        f.p.geraet.zustand[kamera] = true
        f.auf(Eingang.BildschirmAus)
        assertFalse(kamera.wert in f.besitz)
        f.gesperrt = false
        f.auf(Eingang.Entsperrt)
        assertTrue(f.aus)
    }

    @Test
    fun `Soll-Abgleich - die temporaer abgeschaltete Kamera ist weder zuviel noch abweichend`() {
        val w = Welt()
        w.auf(Eingang.BildschirmAus)
        val eigene = w.besitz.mapTo(sortedSetOf()) { KatalogId(it) }
        val ist: (KatalogId) -> Boolean? = { w.p.geraet.ist(it) }
        val befund = SollAbgleich.bewerten(w.p.speicher.soll, ist, w.p.geraet.unterstuetzt, eigene)
        assertFalse(kamera in befund.zuviel)
        assertFalse(kamera in befund.abweichend)
        assertNull(befund.auftrag?.ids?.firstOrNull { it == kamera })
        // Ohne Besitz-Bewusstsein wäre sie „zuviel“ (Gegenprobe: der Besitz trägt die Bewertung).
        assertTrue(kamera in SollAbgleich.bewerten(w.p.speicher.soll, ist, w.p.geraet.unterstuetzt).zuviel)
    }

    private val schritte = Arb.list(
        Arb.bind(
            Arb.element(
                Eingang.BildschirmAus, Eingang.BildschirmAn, Eingang.Entsperrt, Eingang.SperrePruefen,
                Eingang.Boot, Eingang.AnrufWechsel, Eingang.Takt,
            ),
            Arb.boolean().orNull(0.2),
        ) { e, gesperrt -> e to gesperrt },
        1..12,
    )

    /**
     * Eigenschaft: Ohne Wert nie abgeschaltet; nach `ENTSPERRT` frei (Kamera an, Besitzliste leer); steht
     * `camera_dpm` im Soll, schaltet Vigil die Kamera nie ein (kein Rücknehmen) und hält nie Besitz an ihr; ein
     * Lockern trifft nie Fremdes.
     */
    @Test
    fun `Eigenschaft - nie aktiv ohne Wert, nach ENTSPERRT frei, nie Ruecknahme bei camera_dpm im Soll`() = fuerAlle(
        schritte,
        Arb.boolean(),
        Arb.boolean(),
        durchlaeufe = 600,
    ) { folge, an, imSoll ->
        val w = Welt(kameraImSoll = imSoll, an = an)
        folge.forEach { (e, gesperrt) ->
            w.gesperrt = if (e == Eingang.Entsperrt) false else gesperrt
            w.auf(e)
            if (!an && !imSoll) assertFalse(w.aus) { "Kamera aus ohne Wert nach $e" }
            if (imSoll) {
                assertTrue(w.aus) { "Soll-Kamera nach $e eingeschaltet" }
                assertFalse(kamera.wert in w.besitz) { "Besitz an der Soll-Kamera nach $e" }
            }
        }
        w.gesperrt = false
        w.auf(Eingang.Entsperrt)
        assertTrue(w.besitz.isEmpty()) { "nach ENTSPERRT: ${w.besitz}" }
        assertEquals(imSoll, w.aus) { "nach ENTSPERRT: Kamera aus=${w.aus}" }
        if (imSoll) assertFalse(kamera to false in w.p.geraet.aufrufe)
        assertTrue(w.p.protokoll.zeilen.none { it.ergebnis == "VERWEIGERT" }) { "${w.p.protokoll.zeilen}" }
    }

    @Test
    fun `Automatik-Wert - Protokollname und Lost-Update-Schutz`() {
        val alt = Einstellwerte()
        val neu = alt.copy(kameraBeiSperre = true)
        assertEquals(listOf("Kamera bei Sperre abschalten an"), Automatikwerte.unterschied(alt, neu))
        assertTrue(Automatikwerte.neuZuPlanen(alt, neu).isEmpty())
        assertTrue(alt.betroffen(neu).isEmpty())
        val frisch = Einstellwerte(kameraBeiSperre = true)
        assertTrue(frisch.mitAenderungen(alt, alt.copy(mikrofonBeiSperre = true)).kameraBeiSperre)
        assertTrue(neu.toString().contains("kameraBeiSperre=true"))
    }
}
