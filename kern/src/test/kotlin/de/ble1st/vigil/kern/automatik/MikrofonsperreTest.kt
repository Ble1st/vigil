package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Soll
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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **N18 Mikrofon bei Sperre** (`no_unmute_microphone`): Zustandsmaschine über alle Automaten und den einen
 * Änderungspfad – Setzen mit der Diebstahl-Sperre, nie während eines Anrufs, Nachholen nach dem Anrufende,
 * Zurücknehmen beim Entsperren, Wiederholen eines gescheiterten Zurücknehmens.
 */
class MikrofonsperreTest {
    private val mik = Mikrofonsperre.RESTRIKTION

    private class Welt(soll: Set<KatalogId> = setOf(Sperrautomaten.DIEBSTAHL_ID), an: Boolean = true) {
        val p = PfadWelt(Soll.LEER.copy(ids = soll.toSortedSet()), emptySet(), fakten = Beispiele.fakten(emptySet()))
        var gesperrt: Boolean? = true
        var anruf: Boolean? = false
        var werte = Einstellwerte(mikrofonBeiSperre = an)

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

        /** Ein Eingang durch alle Automaten; die Laufzeit-Befehle mit ihrem Ergebnis aus dem Pfad. */
        fun auf(e: Eingang): List<Pair<Automatikbefehl.Laufzeit, Ergebnis>> =
            Automaten.auf(e, lage(), Forensikstand()).second
                .filterIsInstance<Automatikbefehl.Laufzeit>().map { b -> b to p.ausfuehren(b.auftrag) }

        val aktiv: Set<String> get() = p.laufzeitgeraet.aktiv
        val besitz: Set<String> get() = p.besitz.je[Besitzer.DIEBSTAHL_SPERRE].orEmpty()
    }

    @Test
    fun `Standard aus - die Diebstahl-Sperre laesst das Mikrofon in Ruhe`() {
        assertFalse(Einstellwerte().mikrofonBeiSperre)
        val w = Welt(an = false)
        w.auf(Eingang.BildschirmAus)
        assertTrue(w.aktiv.containsAll(Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN))
        assertFalse(mik in w.aktiv)
        // Ohne Diebstahl-Sperre im Soll auch mit Wert an nichts.
        val ohne = Welt(soll = emptySet())
        ohne.auf(Eingang.BildschirmAus)
        assertTrue(ohne.aktiv.isEmpty())
    }

    @Test
    fun `Display aus setzt, Entsperren nimmt mit der Besitzliste zurueck`() {
        val w = Welt()
        val befehle = w.auf(Eingang.BildschirmAus)
        assertTrue(mik in w.aktiv && mik in w.besitz)
        // Eigener Auftrag (eine Abweichung wäre kein Ausfall), gleicher Besitzer wie die Sperre.
        val eigen = befehle.single { mik in it.first.auftrag.ziele }.first
        assertEquals(setOf(mik), eigen.auftrag.ziele)
        assertFalse(eigen.ausfallBeiFehler)
        assertEquals(Besitzer.DIEBSTAHL_SPERRE, eigen.auftrag.besitzer)
        assertTrue(w.p.protokoll.zeilen.isEmpty())
        w.gesperrt = false
        w.auf(Eingang.Entsperrt)
        assertFalse(mik in w.aktiv)
        assertTrue(w.besitz.isEmpty())
    }

    @Test
    fun `V-6 und F-06 - erst nach der Nachpruefung bzw beim Boot fail-closed`() {
        val w = Welt()
        w.gesperrt = false
        w.auf(Eingang.BildschirmAus)
        assertFalse(mik in w.aktiv)
        w.gesperrt = true
        w.auf(Eingang.SperrePruefen)
        assertTrue(mik in w.aktiv)
        val boot = Welt()
        boot.gesperrt = null
        boot.auf(Eingang.Boot)
        assertTrue(mik in boot.aktiv)
        val entsperrt = Welt()
        entsperrt.gesperrt = false
        entsperrt.auf(Eingang.Boot)
        assertFalse(mik in entsperrt.aktiv)
        // N-2: lesbar „gesperrt“ beim Boot ⇒ erst nach der Keyguard-Nachprüfung.
        val nachpruefung = Welt()
        nachpruefung.gesperrt = true
        nachpruefung.auf(Eingang.Boot)
        assertFalse(mik in nachpruefung.aktiv)
        nachpruefung.auf(Eingang.SperrePruefen)
        assertTrue(mik in nachpruefung.aktiv)
    }

    @Test
    fun `Anruf - nicht stummschalten, nach dem Anrufende nachholen`() {
        val w = Welt()
        w.anruf = true
        w.auf(Eingang.BildschirmAus)
        assertTrue(w.aktiv.containsAll(Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN))
        assertFalse(mik in w.aktiv)
        // Anrufende (Audio-Modus), Sperre steht noch ⇒ nachgeholt.
        w.anruf = false
        w.auf(Eingang.AnrufWechsel)
        assertTrue(mik in w.aktiv && mik in w.besitz)
        // Unlesbarer Anrufzustand zählt wie ein Anruf: nie stummschalten.
        val u = Welt()
        u.anruf = null
        u.auf(Eingang.BildschirmAus)
        assertFalse(mik in u.aktiv)
        // Anrufende nach dem Entsperren: nichts nachholen.
        val e = Welt()
        e.anruf = true
        e.auf(Eingang.BildschirmAus)
        e.gesperrt = false
        e.auf(Eingang.Entsperrt)
        e.anruf = false
        e.auf(Eingang.AnrufWechsel)
        assertTrue(e.aktiv.isEmpty())
    }

    @Test
    fun `Anruf beginnt bei Sperre - nur das Mikrofon wird freigegeben, die Sperre bleibt`() {
        val w = Welt()
        w.auf(Eingang.BildschirmAus)
        w.anruf = true
        w.auf(Eingang.AnrufWechsel)
        assertFalse(mik in w.aktiv)
        assertFalse(mik in w.besitz)
        assertTrue(w.aktiv.containsAll(Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN))
        // Display aus während des Gesprächs (Näherungssensor): bleibt frei.
        w.auf(Eingang.BildschirmAus)
        assertFalse(mik in w.aktiv)
        // Klingeln weckt das Display: auch dann frei (Annehmen am Sperrbildschirm).
        val k = Welt()
        k.auf(Eingang.BildschirmAus)
        k.anruf = true
        k.auf(Eingang.BildschirmAn)
        assertFalse(mik in k.aktiv)
        k.anruf = false
        k.auf(Eingang.BildschirmAn)
        assertTrue(mik in k.aktiv)
    }

    @Test
    fun `Abweichung nach dem Setzen - Protokollzeile, kein Ausfall, die uebrige Sperre wirkt`() {
        val w = Welt()
        w.p.laufzeitgeraet.verworfen = setOf(mik)
        val r = w.auf(Eingang.BildschirmAus)
        val (befehl, ergebnis) = r.single { mik in it.first.auftrag.ziele }
        assertFalse(befehl.ausfallBeiFehler)
        assertTrue(ergebnis is Ergebnis.Ausgefuehrt && ergebnis.abbruch != null) { "$ergebnis" }
        val sperre = r.single { mik !in it.first.auftrag.ziele }.second
        assertTrue(sperre is Ergebnis.Ausgefuehrt && sperre.abbruch == null) { "$sperre" }
        assertTrue(w.aktiv.containsAll(Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN))
        assertTrue(w.p.protokoll.zeilen.single().text.contains("nicht wirksam [$mik]"))
    }

    @Test
    fun `Zuruecknehmen scheitert - Ausfall, Besitz bleibt, naechster Lauf wiederholt`() {
        val w = Welt()
        w.auf(Eingang.BildschirmAus)
        w.p.laufzeitgeraet.schlaegtFehl = setOf(mik)
        w.gesperrt = false
        val r = w.auf(Eingang.Entsperrt).single()
        assertTrue(r.first.ausfallBeiFehler)
        assertTrue(r.second is Ergebnis.Ausgefuehrt && (r.second as Ergebnis.Ausgefuehrt).abbruch != null)
        assertEquals(setOf(mik), w.besitz)
        assertTrue(mik in w.aktiv)
        // 6-h-Lauf (bzw. Audio-Modus, Display aus): entsperrt und noch eigen ⇒ erneut zurücknehmen.
        w.p.laufzeitgeraet.schlaegtFehl = emptySet()
        w.auf(Eingang.Takt)
        assertFalse(mik in w.aktiv)
        assertTrue(w.besitz.isEmpty())
    }

    @Test
    fun `Wert aus bei stehender Sperre - Mikrofon frei, Fremdgesetztes bleibt`() {
        val w = Welt()
        w.auf(Eingang.BildschirmAus)
        w.werte = Einstellwerte()
        w.auf(Eingang.Takt)
        assertFalse(mik in w.aktiv)
        // Schon vorher (fremd) gesetzt: nie eigen, nie zurückgenommen.
        val f = Welt()
        f.p.laufzeitgeraet.aktiv += mik
        f.auf(Eingang.BildschirmAus)
        assertFalse(mik in f.besitz)
        f.gesperrt = false
        f.auf(Eingang.Entsperrt)
        assertTrue(mik in f.aktiv)
    }

    private val schritte = Arb.list(
        Arb.bind(
            Arb.element(
                Eingang.BildschirmAus, Eingang.BildschirmAn, Eingang.Entsperrt, Eingang.SperrePruefen,
                Eingang.Boot, Eingang.AnrufWechsel, Eingang.Takt,
            ),
            Arb.boolean().orNull(0.2),
            Arb.boolean().orNull(0.2),
        ) { e, gesperrt, anruf -> Triple(e, gesperrt, anruf) },
        1..12,
    )

    /**
     * Eigenschaft: Nach jedem Eingang mit (möglichem) Anruf ist das Mikrofon frei; nie stumm ohne Wert; nach dem
     * Entsperren ist die Besitzliste leer; ein Lockern trifft nie Fremdes (keine Verweigerung im Protokoll).
     */
    @Test
    fun `Eigenschaft - nie stumm waehrend eines Anrufs, Entsperren gibt alles frei`() = fuerAlle(
        schritte,
        Arb.boolean(),
        durchlaeufe = 600,
    ) { folge, an ->
        val w = Welt(an = an)
        folge.forEach { (e, gesperrt, anruf) ->
            w.gesperrt = if (e == Eingang.Entsperrt) false else gesperrt
            w.anruf = anruf
            w.auf(e)
            if (anruf != false) assertFalse(mik in w.aktiv) { "stumm während Anruf nach $e" }
            if (!an) assertFalse(mik in w.aktiv) { "stumm ohne Wert" }
        }
        w.gesperrt = false
        w.auf(Eingang.Entsperrt)
        assertTrue(w.aktiv.isEmpty() && w.besitz.isEmpty()) { "nach ENTSPERRT: ${w.aktiv} ${w.besitz}" }
        assertTrue(w.p.protokoll.zeilen.none { it.ergebnis == "VERWEIGERT" }) { "${w.p.protokoll.zeilen}" }
    }

    @Test
    fun `Automatik-Wert - Protokollname und Lost-Update-Schutz`() {
        val alt = Einstellwerte()
        val neu = alt.copy(mikrofonBeiSperre = true)
        assertEquals(listOf("Mikrofon bei Sperre stummschalten an"), Automatikwerte.unterschied(alt, neu))
        assertTrue(Automatikwerte.neuZuPlanen(alt, neu).isEmpty())
        assertTrue(alt.betroffen(neu).isEmpty())
        // B-07: eine Seite, die den Wert nicht angefasst hat, überschreibt ihn nicht.
        val frisch = Einstellwerte(mikrofonBeiSperre = true)
        assertTrue(frisch.mitAenderungen(alt, alt.copy(hotspotBeiSperre = true)).mikrofonBeiSperre)
        assertTrue(neu.toString().contains("mikrofonBeiSperre=true"))
    }
}
