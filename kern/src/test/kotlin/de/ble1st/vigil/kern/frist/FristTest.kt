package de.ble1st.vigil.kern.frist

import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Pfadumgebung
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.PinNachweis
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.FakeGeraet
import de.ble1st.vigil.testing.FakeProtokoll
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeUhr
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Merkerablage im Speicher; Lesen und Schreiben lassen sich scheitern. */
private class FakeFristablage : Fristablage {
    var eintraege: List<Fristeintrag> = emptyList()
    var lesenScheitert = false
    var schreibenScheitert = false

    override fun lesen(): Result<List<Fristeintrag>> =
        if (lesenScheitert) Result.failure(IllegalStateException("Fristmerker unlesbar")) else Result.success(eintraege)

    override fun schreiben(eintraege: List<Fristeintrag>): Result<Unit> {
        if (schreibenScheitert) return Result.failure(IllegalStateException("Fristmerker nicht schreibbar"))
        this.eintraege = eintraege
        return Result.success(Unit)
    }
}

private class FakeFristmeldung : Fristmeldung {
    val ausfaelle: MutableList<String> = mutableListOf()
    var erfolge: Int = 0

    override fun ausfall(grund: String) {
        ausfaelle += grund
    }

    override fun erfolg() {
        erfolge++
    }
}

/** Ein Änderungspfad mit Fristen; Uhr, Neustartzähler und Fakten sind stellbar. */
private class FristWelt(
    soll: Soll = Soll.LEER,
    geraetAn: Set<KatalogId> = emptySet(),
    fristenVerdrahtet: Boolean = true,
    protokollFehlerAb: Int? = null,
) {
    val uhr = FakeUhr()
    val geraet = FakeGeraet(zustand = geraetAn.associateWith { true }.toMutableMap())
    val speicher = FakeSollSpeicher(soll)
    val protokoll = FakeProtokoll(protokollFehlerAb)
    val pin = FrischePin(uhr)
    val ablage = FakeFristablage()
    val meldung = FakeFristmeldung()
    var boot: Long? = 7L
    var faktenLesbar = true
    val fakten = FaktenQuelle {
        check(faktenLesbar) { "Fakten nicht lesbar" }
        Beispiele.fakten()
    }
    private val umgebung = if (fristenVerdrahtet) Fristumgebung(ablage, { boot }, meldung) else Fristumgebung.KEINE
    val pfad = Aenderungen(
        geraet,
        speicher,
        protokoll,
        uhr,
        pin,
        Pfadumgebung(FakeReaktionsSpeicher()) { true },
        frist = umgebung,
    )
    val fristen: Fristpfad get() = pfad.fristen

    fun nachweis(umfang: Set<KatalogId>, auftrag: Auftrag? = null): PinNachweis {
        pin.bestaetigt()
        return checkNotNull(pin.nachweis(umfang, auftrag))
    }

    /** Eine Lockerung über die Oberfläche mit frischem Nachweis und [frist]. */
    fun lockern(id: String, frist: Frist = Frist.STD_1): Ergebnis {
        val a = Auftrag.Einzeln(KatalogId(id), false, Herkunft.OBERFLAECHE)
        return fristen.lockern(a, Freigabe(nachweis(ids(id), a)), fakten, frist)
    }

    fun faellige(): Fristbericht = fristen.zuruecknehmenFaellige(fakten)
}

class FristTest {
    private val credentials = KatalogId("credentials")
    private val bluetooth = KatalogId("bluetooth_sharing")

    private fun soll(vararg an: String): Soll {
        val wahl = Richtlinienwahl(stufe = null, ein = ids(*an))
        return Soll(wahl, Profile.wirksam(wahl, 1))
    }

    private fun welt(vararg an: String): FristWelt = FristWelt(soll(*an), ids(*an))

    // --- Vormerken und Rücknahme ------------------------------------------------------------------------------

    @Test
    fun `befristete Lockerung merkt vor, lockert und ist vor Ablauf nicht faellig`() {
        val w = welt("credentials")
        val e = w.lockern("credentials", Frist.STD_1)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
        assertEquals(listOf(credentials to false), w.geraet.aufrufe)
        val m = w.ablage.eintraege.single()
        assertEquals(ids("credentials"), m.ids)
        assertEquals(Frist.STD_1.ms, m.fristMs)
        assertEquals(7L, m.boot)
        w.uhr.weiter(Frist.STD_1.ms - 1)
        val b = w.faellige()
        assertTrue(b.zurueckgenommen.isEmpty())
        assertEquals(1, b.offen)
        assertEquals(1, w.geraet.aufrufe.size)
    }

    @Test
    fun `nach Ablauf nimmt der Lauf die Lockerung als Verschaerfung zurueck, ohne Nachweis`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_1)
        assertFalse(credentials in w.speicher.soll.ids)
        w.uhr.weiter(Frist.STD_1.ms)
        val b = w.faellige()
        assertEquals(listOf(1L), b.zurueckgenommen)
        assertTrue(b.ok)
        assertEquals(listOf(credentials to false, credentials to true), w.geraet.aufrufe)
        assertTrue(credentials in w.speicher.soll.ids)
        assertTrue(w.ablage.eintraege.isEmpty())
        assertEquals(1, w.meldung.erfolge)
        // Die Rücknahme steht im Protokoll: Herkunft REAKTION (nie ABGLEICH, nie OBERFLAECHE), nur IDs und Fristen.
        val zeile = w.protokoll.zeilen.first { it.text.startsWith("Frist abgelaufen") }
        assertEquals(Herkunft.REAKTION, zeile.herkunft)
    }

    @Test
    fun `ohne Nachweis wird nichts vorgemerkt - der Pfad antwortet wie bisher`() {
        val w = welt("credentials")
        val a = Auftrag.Einzeln(credentials, false, Herkunft.OBERFLAECHE)
        val e = w.fristen.lockern(a, Freigabe.KEINE, w.fakten, Frist.STD_1)
        assertEquals(Ergebnis.BrauchtFrischePin(ids("credentials")), e)
        assertTrue(w.ablage.eintraege.isEmpty())
        assertTrue(w.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `ohne Fristablage oder bei Speicherfehler gibt es keine Lockerung`() {
        val ohne = FristWelt(soll("credentials"), ids("credentials"), fristenVerdrahtet = false)
        assertInstanceOf(Ergebnis.Abgebrochen::class.java, ohne.lockern("credentials"))
        assertTrue(ohne.geraet.aufrufe.isEmpty())
        assertEquals(ids("credentials"), ohne.speicher.soll.ids)

        val voll = welt("credentials")
        voll.ablage.schreibenScheitert = true
        assertInstanceOf(Ergebnis.Abgebrochen::class.java, voll.lockern("credentials"))
        assertTrue(voll.geraet.aufrufe.isEmpty())

        val blind = welt("credentials")
        blind.boot = null
        assertInstanceOf(Ergebnis.Abgebrochen::class.java, blind.lockern("credentials"))
        assertTrue(blind.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `Protokollausfall vor der Kopfzeile verhindert die Lockerung und entfernt den Merker`() {
        val w = FristWelt(soll("credentials"), ids("credentials"), protokollFehlerAb = 1)
        val e = w.lockern("credentials")
        assertInstanceOf(Ergebnis.Abgebrochen::class.java, e)
        assertTrue(w.geraet.aufrufe.isEmpty())
        assertTrue(w.ablage.eintraege.isEmpty())
    }

    @Test
    fun `nur Richtlinien der Oberflaeche lassen sich befristen`() {
        val w = welt("credentials")
        val kachel = Auftrag.Einzeln(credentials, false, Herkunft.KACHEL)
        val e = w.fristen.lockern(kachel, Freigabe(w.nachweis(ids("credentials"), kachel)), w.fakten, Frist.STD_1)
        assertInstanceOf(Ergebnis.Verweigert::class.java, e)
        assertTrue(w.ablage.eintraege.isEmpty())
        assertTrue(w.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `eine verweigerte Lockerung hinterlaesst keinen Merker`() {
        val w = welt("credentials")
        // Nachweis ohne passenden Umfang: der Pfad verlangt die frische PIN, der Merker fällt wieder weg.
        val a = Auftrag.Einzeln(credentials, false, Herkunft.OBERFLAECHE)
        val e = w.fristen.lockern(a, Freigabe(w.nachweis(emptySet(), a)), w.fakten, Frist.STD_1)
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, e)
        assertTrue(w.ablage.eintraege.isEmpty())
        assertTrue(w.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `Stufe bleibt Stufe - die Rücknahme stellt die Wahl davor wieder her`() {
        val id = Profile.ALLTAG.first { i -> Katalog.finde(i)?.aussperrRelevant == false }
        val wahl = Richtlinienwahl(Stufe.ALLTAG)
        val soll = Soll(wahl, Profile.wirksam(wahl, 1))
        val w = FristWelt(soll, soll.ids)
        w.lockern(id.wert)
        assertTrue(id !in w.speicher.soll.ids)
        w.uhr.weiter(Frist.STD_1.ms)
        assertTrue(w.faellige().ok)
        assertEquals(wahl, w.speicher.soll.wahl)
        assertEquals(soll.ids, w.speicher.soll.ids)
    }

    // --- Uhren, Neustart --------------------------------------------------------------------------------------

    @Test
    fun `Neustart macht den Merker sofort faellig - im Zweifel frueher`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_24)
        w.boot = 8L
        w.uhr.lauf = 5_000L // die Laufuhr beginnt nach dem Neustart bei null
        assertEquals(0L, w.fristen.naechsterTerminMs())
        val b = w.faellige()
        assertEquals(listOf(1L), b.zurueckgenommen)
        assertTrue(credentials in w.speicher.soll.ids)
    }

    @Test
    fun `nicht lesbarer Neustartzaehler zaehlt als faellig`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_24)
        w.boot = null
        assertEquals(listOf(1L), w.faellige().zurueckgenommen)
    }

    @Test
    fun `zurueckgestellte Wanduhr verlaengert die Frist nie, vorgestellte verkuerzt sie`() {
        val zurueck = welt("credentials")
        zurueck.lockern("credentials", Frist.STD_1)
        zurueck.uhr.wand -= TAG_MS
        zurueck.uhr.lauf += Frist.STD_1.ms / 2
        assertTrue(zurueck.faellige().zurueckgenommen.isEmpty())
        zurueck.uhr.lauf += Frist.STD_1.ms / 2
        assertEquals(listOf(1L), zurueck.faellige().zurueckgenommen)

        val vor = welt("credentials")
        vor.lockern("credentials", Frist.STD_1)
        vor.uhr.wand += Frist.STD_1.ms // Laufuhr nur um eine Sekunde weiter
        vor.uhr.lauf += 1_000L
        assertEquals(listOf(1L), vor.faellige().zurueckgenommen)
    }

    @Test
    fun `rueckwaerts laufende Laufuhr ist ein Widerspruch und gilt als faellig`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_24)
        w.uhr.lauf -= 10L
        assertEquals(listOf(1L), w.faellige().zurueckgenommen)
    }

    // --- Mehrere Fristen --------------------------------------------------------------------------------------

    @Test
    fun `mehrere Fristen laufen unabhaengig, die kleinste bestimmt den naechsten Termin`() {
        val w = welt("credentials", "bluetooth_sharing")
        w.lockern("credentials", Frist.MIN_15)
        w.lockern("bluetooth_sharing", Frist.STD_4)
        assertEquals(listOf(1L, 2L), w.ablage.eintraege.map { it.nr })
        assertEquals(Frist.MIN_15.ms, w.fristen.naechsterTerminMs())

        w.uhr.weiter(Frist.MIN_15.ms)
        assertEquals(listOf(1L), w.faellige().zurueckgenommen)
        assertTrue(credentials in w.speicher.soll.ids)
        assertFalse(bluetooth in w.speicher.soll.ids)
        assertEquals(Frist.STD_4.ms - Frist.MIN_15.ms, w.fristen.naechsterTerminMs())

        w.uhr.weiter(Frist.STD_4.ms)
        assertEquals(listOf(2L), w.faellige().zurueckgenommen)
        assertTrue(w.speicher.soll.ids.containsAll(ids("credentials", "bluetooth_sharing")))
        assertTrue(w.ablage.eintraege.isEmpty())
    }

    @Test
    fun `dieselbe ID ein zweites Mal zu lockern legt keinen zweiten Merker an`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_1)
        val zweite = w.lockern("credentials", Frist.STD_24)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, zweite)
        assertEquals(1, w.ablage.eintraege.size)
        assertEquals(Frist.STD_1.ms, w.ablage.eintraege.single().fristMs)
        assertEquals(1, w.geraet.aufrufe.size)
    }

    @Test
    fun `eine Lockerung ohne Frist loest den Merker derselben ID ab`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_1)
        val an = Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.pfad.ausfuehren(an, Freigabe.KEINE, w.fakten))
        val aus = Auftrag.Einzeln(credentials, false, Herkunft.OBERFLAECHE)
        val nachweis = w.nachweis(ids("credentials"), aus)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.pfad.ausfuehren(aus, Freigabe(nachweis), w.fakten))
        assertTrue(w.ablage.eintraege.isEmpty())
        w.uhr.weiter(Frist.STD_24.ms)
        assertTrue(w.faellige().zurueckgenommen.isEmpty())
        assertFalse(credentials in w.speicher.soll.ids)
    }

    // --- Rücknahme-Fehler -------------------------------------------------------------------------------------

    @Test
    fun `scheitert die Ruecknahme, bleibt der Merker, die Gesundheit wird gemeldet und es folgt eine Wiederholung`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_1)
        w.uhr.weiter(Frist.STD_1.ms)
        w.faktenLesbar = false
        val b = w.faellige()
        assertFalse(b.ok)
        assertTrue(b.zurueckgenommen.isEmpty())
        assertEquals(1, b.offen)
        assertEquals(1, w.meldung.ausfaelle.size)
        assertEquals(0, w.meldung.erfolge)
        val rest = w.ablage.eintraege.single()
        assertEquals(1, rest.versuche)
        assertEquals(ids("credentials"), rest.ids)
        assertFalse(credentials in w.speicher.soll.ids)
        assertEquals(Fristpfad.WIEDERHOLUNG_MS, w.fristen.naechsterTerminMs())

        w.faktenLesbar = true
        w.uhr.weiter(Fristpfad.WIEDERHOLUNG_MS)
        val zweite = w.faellige()
        assertEquals(listOf(1L), zweite.zurueckgenommen)
        assertEquals(1, w.meldung.erfolge)
        assertTrue(w.ablage.eintraege.isEmpty())
    }

    @Test
    fun `unlesbarer Merker ist ein Ausfall, kein leerer Stand`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_1)
        w.ablage.lesenScheitert = true
        val b = w.faellige()
        assertNotNull(b.ausfall)
        assertEquals(1, w.meldung.ausfaelle.size)
        assertTrue(w.fristen.offene().isFailure)
    }

    @Test
    fun `Schreibfehler nach der Ruecknahme meldet einen Ausfall, die Wiederholung ist harmlos`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_1)
        w.uhr.weiter(Frist.STD_1.ms)
        w.ablage.schreibenScheitert = true
        val b = w.faellige()
        assertNotNull(b.ausfall)
        assertTrue(credentials in w.speicher.soll.ids)
        w.ablage.schreibenScheitert = false
        w.uhr.weiter(1L)
        val noch = w.faellige()
        assertTrue(noch.ok)
        assertTrue(w.ablage.eintraege.isEmpty())
        // Die zweite Rücknahme war ein No-op: kein weiteres Einschalten am Gerät.
        assertEquals(listOf(credentials to false, credentials to true), w.geraet.aufrufe)
    }

    // --- Abbruch und Verlängerung ------------------------------------------------------------------------------

    @Test
    fun `Abbruch nur mit frischem Nachweis fuer genau die IDs, danach bleibt die Lockerung`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_1)
        val nr = w.ablage.eintraege.single().nr
        assertEquals(Fristantwort.BrauchtFrischePin(ids("credentials")), w.fristen.abbrechen(nr, Freigabe.KEINE))
        val zuKlein = w.nachweis(emptySet(), w.fristen.bindung(nr))
        assertInstanceOf(Fristantwort.BrauchtFrischePin::class.java, w.fristen.abbrechen(nr, Freigabe(zuKlein)))
        assertEquals(1, w.ablage.eintraege.size)

        val n = w.nachweis(w.fristen.umfang(nr), w.fristen.bindung(nr))
        assertEquals(Fristantwort.Erledigt, w.fristen.abbrechen(nr, Freigabe(n)))
        assertTrue(w.ablage.eintraege.isEmpty())
        // Ein Nachweis gilt nur einmal; der Merker ist weg.
        assertEquals(Fristantwort.Unbekannt, w.fristen.abbrechen(nr, Freigabe(n)))

        w.uhr.weiter(Frist.STD_24.ms)
        assertTrue(w.faellige().zurueckgenommen.isEmpty())
        assertFalse(credentials in w.speicher.soll.ids)
        assertEquals(1, w.geraet.aufrufe.size)
    }

    @Test
    fun `Verlaengern braucht Nachweis und setzt die Frist ab jetzt neu`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_1)
        val nr = w.ablage.eintraege.single().nr
        w.uhr.weiter(Frist.MIN_15.ms * 3)
        assertEquals(
            Fristantwort.BrauchtFrischePin(ids("credentials")),
            w.fristen.verlaengern(nr, Frist.STD_4, Freigabe.KEINE),
        )
        val n = w.nachweis(w.fristen.umfang(nr), w.fristen.bindung(nr))
        assertEquals(Fristantwort.Erledigt, w.fristen.verlaengern(nr, Frist.STD_4, Freigabe(n)))
        assertEquals(Frist.STD_4.ms, w.ablage.eintraege.single().fristMs)

        w.uhr.weiter(Frist.STD_1.ms) // die ursprüngliche Frist wäre längst um
        assertTrue(w.faellige().zurueckgenommen.isEmpty())
        w.uhr.weiter(Frist.STD_4.ms)
        assertEquals(listOf(nr), w.faellige().zurueckgenommen)
    }

    @Test
    fun `sofortige Ruecknahme ist eine Verschaerfung ohne Nachweis`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.STD_24)
        val b = w.fristen.jetztZuruecknehmen(1L, w.fakten)
        assertEquals(listOf(1L), b.zurueckgenommen)
        assertTrue(credentials in w.speicher.soll.ids)
    }

    // --- Protokoll --------------------------------------------------------------------------------------------

    @Test
    fun `Fristzeilen im Protokoll nennen nur Nummer, Frist und IDs`() {
        val w = welt("credentials")
        w.lockern("credentials", Frist.MIN_15)
        w.uhr.weiter(Frist.MIN_15.ms)
        w.faellige()
        val muster = Regex("""Frist[^:]*: Nr \d+, \d+ min, ids \[[a-z0-9_, ]*](, Versuch \d+)?""")
        val fristzeilen = w.protokoll.zeilen.filter { it.text.startsWith("Frist") }
        assertTrue(fristzeilen.size >= 2) { "$fristzeilen" }
        fristzeilen.forEach { assertTrue(muster.matches(it.text)) { it.text } }
    }

    private companion object {
        const val TAG_MS: Long = 24L * 60L * 60_000L
    }
}
