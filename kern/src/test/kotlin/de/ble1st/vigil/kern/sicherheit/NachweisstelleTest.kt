package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.testing.FakeBremsAblage
import de.ble1st.vigil.testing.FakePfeffer
import de.ble1st.vigil.testing.FakePinAblage
import de.ble1st.vigil.testing.FakeUhr
import de.ble1st.vigil.testing.FakeZufall
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NachweisstelleTest {
    private val uhr = FakeUhr()
    private val ablage = FakePinAblage()
    private val bremse = FakeBremsAblage()
    private val pfeffer = FakePfeffer()
    private val frisch = FrischePin(uhr)
    private val zeilen = mutableListOf<Eintrag>()
    private val stelle = Nachweisstelle(ablage, bremse, pfeffer, FakeZufall(), uhr, { 1L }, frisch) {
        zeilen += it
        Result.success(Unit)
    }

    private fun c(s: String) = s.toCharArray()
    private val auftrag = Auftrag.Einzeln(KatalogId("usb_file_transfer"), false, Herkunft.OBERFLAECHE)
    private val umfang = setOf(KatalogId("usb_file_transfer"))

    private fun pinSetzen(pin: String = "482915") =
        assertEquals(PinSetzung.Gesetzt, stelle.pinSetzen(c(pin), c(pin)))

    @Test
    fun `PIN setzen - zweimal gleich, Regeln aus kern, Zeile SICHERHEIT ohne Geheimnis`() {
        assertEquals(PinSetzung.Ungleich, stelle.pinSetzen(c("482915"), c("482916")))
        assertEquals(PinSetzung.Mangel(PinMangel.FOLGE), stelle.pinSetzen(c("123456"), c("123456")))
        assertEquals(PinSetzung.Mangel(PinMangel.LAENGE), stelle.pinSetzen(c("48291"), c("48291")))
        pinSetzen()
        assertEquals(PinSetzung.SchonGesetzt, stelle.pinSetzen(c("592816"), c("592816")))
        assertEquals(listOf(Eintragstyp.SICHERHEIT), zeilen.map { it.typ })
        assertFalse(zeilen.single().inhalt.contains("482915"))
    }

    /**
     * SA-09 (1.1.16): lässt sich der Fehlversuch nicht speichern (Speicher voll), wird gar nicht gerechnet – weder die
     * richtige noch eine falsche PIN, weder ein Code. Bis 1.1.15 zählte dann kein Fehlversuch mehr, und die PIN ließ
     * sich ohne Sperrfrist durchprobieren.
     */
    @Test
    fun `SA-09 Bremse nicht speicherbar - keine Pruefung, kein Durchprobieren`() {
        pinSetzen()
        val codes = requireNotNull(stelle.codesErzeugen(ersetzen = false))
        bremse.schreibfehler = true
        repeat(10) { assertEquals(Pinantwort.NichtPruefbar, stelle.pinPruefen(c("739164"))) }
        assertEquals(Pinantwort.NichtPruefbar, stelle.pinPruefen(c("482915")))
        assertEquals(Pinantwort.NichtPruefbar, stelle.codePruefen(codes.first().toCharArray()))
        assertEquals(Pinantwort.NichtPruefbar, stelle.codeVorpruefen(codes.first().toCharArray()))
        assertEquals(0, bremse.stand.fehlversuche)
        bremse.schreibfehler = false
        // Wieder speicherbar: ein Fehlversuch zählt genau einmal (Vormerkung und Fehlversuch derselbe Zähler) …
        assertInstanceOf(Pinantwort.Falsch::class.java, stelle.pinPruefen(c("739164")))
        assertEquals(1, bremse.stand.fehlversuche)
        // … ein bestandener Vorab-Code nimmt die Vormerkung zurück (E-56: keine Rücksetzung), die richtige PIN setzt
        // zurück.
        assertEquals(Pinantwort.Bestanden, stelle.codeVorpruefen(codes.first().toCharArray()))
        assertEquals(1, bremse.stand.fehlversuche)
        assertEquals(Pinantwort.Bestanden, stelle.pinPruefen(c("482915")))
        assertEquals(0, bremse.stand.fehlversuche)
    }

    @Test
    fun `Fehlversuche an PIN und Code stehen im Protokoll - Weg, Zaehler, Sperre, nie die Eingabe`() {
        pinSetzen()
        val codes = requireNotNull(stelle.codesErzeugen(ersetzen = false))
        zeilen.clear()
        assertInstanceOf(Pinantwort.Falsch::class.java, stelle.pinPruefen(c("739164")))
        assertEquals("Vigil-PIN falsch (Fehlversuch 1)", zeilen.single().inhalt)
        assertEquals(Eintragstyp.SICHERHEIT, zeilen.single().typ)
        assertInstanceOf(Pinantwort.Falsch::class.java, stelle.codeVorpruefen(c("AAAA-AAAA")))
        assertEquals("Wiederherstellungscode falsch (Fehlversuch 2)", zeilen.last().inhalt)
        repeat(3) { stelle.pinPruefen(c("739164")) }
        // Der fünfte Fehlversuch löst die Bremse aus: die Zeile nennt die Sperrfrist.
        val gesperrt = zeilen.last().inhalt
        assertTrue(gesperrt.startsWith("Vigil-PIN falsch (Fehlversuch 5, gesperrt für ")) { gesperrt }
        // Gesperrt wird nicht geprüft – keine weitere Zeile.
        val vorher = zeilen.size
        assertInstanceOf(Pinantwort.Gesperrt::class.java, stelle.pinPruefen(c("739164")))
        assertEquals(vorher, zeilen.size)
        assertTrue(zeilen.none { "739164" in it.inhalt || codes.any { k -> k in it.inhalt } })
    }

    @Test
    fun `ohne Pfeffer wird keine PIN gespeichert (E-28)`() {
        pfeffer.fehlt = true
        assertEquals(PinSetzung.NichtSpeicherbar, stelle.pinSetzen(c("482915"), c("482915")))
        assertNull(ablage.stand.pin)
    }

    @Test
    fun `Geheimnisse werden ueberschrieben`() {
        val a = c("482915")
        val b = c("482915")
        stelle.pinSetzen(a, b)
        assertTrue(a.all { it == '\u0000' } && b.all { it == '\u0000' })
        val p = c("482915")
        stelle.pinPruefen(p)
        assertTrue(p.all { it == '\u0000' })
    }

    @Test
    fun `richtige PIN bestaetigt FrischePin, erst dann gibt es ein Token`() {
        pinSetzen()
        assertNull(frisch.nachweis(umfang, auftrag))
        assertEquals(Pinantwort.Bestanden, stelle.pinPruefen(c("482915")))
        val n = requireNotNull(frisch.nachweis(umfang, auftrag))
        assertTrue(frisch.einloesen(n, umfang, auftrag))
    }

    @Test
    fun `falsche PIN zaehlt, ab dem fuenften Fehlversuch Sperre, gesperrt wird nicht gerechnet`() {
        pinSetzen()
        repeat(PinBremse.FREI) { i ->
            val a = stelle.pinPruefen(c("000001"))
            assertEquals(Pinantwort.Falsch(0, i + 1), a)
        }
        val f = stelle.pinPruefen(c("000001"))
        assertEquals(Pinantwort.Falsch(PinBremse.ERSTE_SPERRE_MS, PinBremse.FREI + 1), f)
        // Auch die richtige PIN wird während der Sperre nicht geprüft.
        assertInstanceOf(Pinantwort.Gesperrt::class.java, stelle.pinPruefen(c("482915")))
        assertFalse(frisch.nochFrisch())
        uhr.weiter(PinBremse.ERSTE_SPERRE_MS)
        assertEquals(Pinantwort.Bestanden, stelle.pinPruefen(c("482915")))
        assertEquals(0, bremse.stand.fehlversuche)
        assertEquals(0L, stelle.lage().sperreRestMs)
    }

    @Test
    fun `unlesbarer Speicher ist kein Fehlversuch, keine PIN ist KeinePin`() {
        assertEquals(Pinantwort.KeinePin, stelle.pinPruefen(c("482915")))
        pinSetzen()
        ablage.kaputt = true
        assertEquals(Pinantwort.NichtPruefbar, stelle.pinPruefen(c("482915")))
        assertEquals(0, bremse.stand.fehlversuche)
        assertEquals(Nachweislage(null, null, 0), stelle.lage())
    }

    @Test
    fun `Codes - nur mit PIN, einmal sichtbar, ersetzen nur ausdruecklich, Treffer wird verbraucht`() {
        assertNull(stelle.codesErzeugen(ersetzen = false))
        pinSetzen()
        val codes = requireNotNull(stelle.codesErzeugen(ersetzen = false))
        assertEquals(Wiederherstellungscodes.ANZAHL, codes.size)
        assertNull(stelle.codesErzeugen(ersetzen = false))
        assertEquals(5, stelle.lage().codesUebrig)
        assertEquals(Pinantwort.Bestanden, stelle.codePruefen(codes[2].lowercase().toCharArray()))
        assertEquals(4, stelle.lage().codesUebrig)
        assertInstanceOf(Pinantwort.Falsch::class.java, stelle.codePruefen(codes[2].toCharArray()))
        assertTrue(frisch.nochFrisch())
        assertNotNull(stelle.codesErzeugen(ersetzen = true))
        assertEquals(5, stelle.lage().codesUebrig)
    }

    @Test
    fun `Biometrie zaehlt nur, wenn die Krypto-Probe rechnet`() {
        assertFalse(stelle.biometrieBestanden { error("Mac nicht freigegeben") })
        assertFalse(frisch.nochFrisch())
        assertTrue(stelle.biometrieBestanden { })
        assertTrue(frisch.nochFrisch())
    }

    @Test
    fun `Biometrie hebt eine laufende PIN-Sperre nicht auf, setzt sonst den Zaehler zurueck (P-10)`() {
        pinSetzen()
        repeat(2) { stelle.pinPruefen(c("111112")) }
        assertEquals(2, bremse.stand.fehlversuche)
        assertTrue(stelle.biometrieBestanden { })
        assertEquals(0, bremse.stand.fehlversuche)
        repeat(5) { stelle.pinPruefen(c("111112")) }
        val vorher = bremse.stand
        assertTrue(PinBremse.pruefen(vorher, Zeitpunkt(uhr.wandMs(), uhr.laufMs(), 1L)).gesperrt)
        assertTrue(stelle.biometrieBestanden { })
        assertEquals(vorher, bremse.stand)
    }

    @Test
    fun `Bestaetigungswort - Gross und Klein egal, Rand egal, sonst exakt`() {
        assertTrue(Bestaetigungswort.passt("aussperren"))
        assertTrue(Bestaetigungswort.passt("  AusSperren "))
        assertFalse(Bestaetigungswort.passt("aussperre"))
        assertFalse(Bestaetigungswort.passt(""))
    }

    @Test
    fun `PIN-Regeln - triviale Folgen und Muster`() {
        mapOf(
            "111111" to PinMangel.ALLE_GLEICH,
            "123456" to PinMangel.FOLGE,
            "987654" to PinMangel.FOLGE,
            "890123" to PinMangel.FOLGE,
            "121212" to PinMangel.MUSTER,
            "123123" to PinMangel.MUSTER,
            "12345" to PinMangel.LAENGE,
            "12345678901234567" to PinMangel.LAENGE,
            "48a915" to PinMangel.NICHT_NUR_ZIFFERN,
        ).forEach { (pin, m) -> assertEquals(m, PinRegeln.mangel(pin.toCharArray()), pin) }
        listOf("482915", "135790", "112233", "2580369").forEach { assertNull(PinRegeln.mangel(it.toCharArray()), it) }
    }

    @Test
    fun `mitPin - Aktion nur bei bestandener PIN, Bremse zaehlt, Eingabe ueberschrieben (E-49)`() {
        pinSetzen()
        var laeufe = 0
        val falsch = c("999999")
        assertInstanceOf(Pinantwort.Falsch::class.java, stelle.mitPin(falsch) { laeufe++ })
        assertEquals(0, laeufe)
        assertTrue(falsch.all { it == '\u0000' })
        assertEquals(Pinantwort.Bestanden, stelle.mitPin(c("482915")) { laeufe++ })
        assertEquals(1, laeufe)
    }

    @Test
    fun `PIN aendern - Regeln vor alter PIN, alte PIN mit Bremse, Codes bleiben, Zeile SICHERHEIT`() {
        pinSetzen()
        assertNotNull(stelle.codesErzeugen(ersetzen = false))
        val codes = ablage.stand.codes
        assertEquals(PinAenderung.Ungleich, stelle.pinAendern(c("482915"), c("739164"), c("739165")))
        assertEquals(PinAenderung.Mangel(PinMangel.FOLGE), stelle.pinAendern(c("482915"), c("123456"), c("123456")))
        assertEquals(0, bremse.stand.fehlversuche)
        val falsch = stelle.pinAendern(c("000000"), c("739164"), c("739164"))
        assertInstanceOf(Pinantwort.Falsch::class.java, (falsch as PinAenderung.AltePin).antwort)
        assertEquals(PinAenderung.Geaendert, stelle.pinAendern(c("482915"), c("739164"), c("739164")))
        assertEquals(Pinantwort.Bestanden, stelle.pinPruefen(c("739164")))
        assertInstanceOf(Pinantwort.Falsch::class.java, stelle.pinPruefen(c("482915")))
        assertTrue(ablage.stand.codes === codes)
        assertTrue(zeilen.any { it.typ == Eintragstyp.SICHERHEIT && it.inhalt == "PIN geändert" })
    }

    @Test
    fun `PIN vergessen - Code wird verbraucht und setzt die neue PIN, Zeile SICHERHEIT (E-51)`() {
        pinSetzen()
        val codes = requireNotNull(stelle.codesErzeugen(ersetzen = false))
        // Regeln und Gleichheit zuerst: kein Code verbraucht, kein Fehlversuch.
        assertEquals(PinNeuMitCode.Ungleich, stelle.pinMitCode(c(codes[0]), c("739164"), c("739165")))
        assertEquals(PinNeuMitCode.Mangel(PinMangel.FOLGE), stelle.pinMitCode(c(codes[0]), c("123456"), c("123456")))
        assertEquals(Wiederherstellungscodes.ANZAHL, ablage.stand.codes?.uebrig)
        val code = c(codes[0].lowercase())
        val neu = c("739164")
        val r = stelle.pinMitCode(code, neu, c("739164"))
        assertEquals(PinNeuMitCode.Gesetzt(Wiederherstellungscodes.ANZAHL - 1), r)
        assertTrue(code.all { it == '\u0000' } && neu.all { it == '\u0000' })
        assertEquals(Pinantwort.Bestanden, stelle.pinPruefen(c("739164")))
        assertInstanceOf(Pinantwort.Falsch::class.java, stelle.pinPruefen(c("482915")))
        // Derselbe Code ein zweites Mal: verbraucht.
        val wieder = stelle.pinMitCode(c(codes[0]), c("592816"), c("592816"))
        assertInstanceOf(Pinantwort.Falsch::class.java, (wieder as PinNeuMitCode.CodeAbgelehnt).antwort)
        val zeile = zeilen.single { it.inhalt.startsWith("PIN mit Wiederherstellungscode") }
        assertEquals(Eintragstyp.SICHERHEIT, zeile.typ)
        assertFalse(zeile.inhalt.contains(codes[0]) || zeile.inhalt.contains("739164"))
    }

    @Test
    fun `PIN vergessen - falscher Code zaehlt in dieselbe Bremse, gesperrt wird nicht geprueft, nichts geaendert`() {
        pinSetzen()
        requireNotNull(stelle.codesErzeugen(ersetzen = false))
        val vorher = ablage.stand
        repeat(5) { stelle.pinMitCode(c("AAAA-AAAA"), c("739164"), c("739164")) }
        assertEquals(5, bremse.stand.fehlversuche)
        val gesperrt = stelle.pinMitCode(c("AAAA-AAAA"), c("739164"), c("739164"))
        assertInstanceOf(Pinantwort.Gesperrt::class.java, (gesperrt as PinNeuMitCode.CodeAbgelehnt).antwort)
        assertTrue(ablage.stand === vorher)
        assertEquals(Pinantwort.Gesperrt::class.java, stelle.pinPruefen(c("482915")).javaClass)
    }

    @Test
    fun `PIN vergessen - ohne Codes KeinePin, ohne Pfeffer nichts verbraucht`() {
        pinSetzen()
        val ohne = stelle.pinMitCode(c("AAAA-AAAA"), c("739164"), c("739164"))
        assertEquals(PinNeuMitCode.CodeAbgelehnt(Pinantwort.KeinePin), ohne)
        val codes = requireNotNull(stelle.codesErzeugen(ersetzen = false))
        pfeffer.fehlt = true
        assertEquals(PinNeuMitCode.NichtSpeicherbar, stelle.pinMitCode(c(codes[1]), c("739164"), c("739164")))
        assertEquals(Wiederherstellungscodes.ANZAHL, ablage.stand.codes?.uebrig)
    }

    @Test
    fun `PIN vergessen E-56 - Code zuerst, falsch zaehlt sofort, Treffer eingeloest, Erfolg setzt Bremse zurueck`() {
        pinSetzen()
        val codes = requireNotNull(stelle.codesErzeugen(ersetzen = false))
        val falsch = stelle.codeVorpruefen(c("AAAA-AAAA"))
        assertInstanceOf(Pinantwort.Falsch::class.java, falsch)
        assertEquals(1, bremse.stand.fehlversuche)
        val code = c(codes[3])
        assertEquals(Pinantwort.Bestanden, stelle.codeVorpruefen(code))
        assertTrue(code.all { it == '\u0000' })
        // Vorprüfung verbraucht nichts und bestätigt keine Frische.
        assertEquals(Wiederherstellungscodes.ANZAHL, ablage.stand.codes?.uebrig)
        assertEquals(1, bremse.stand.fehlversuche)
        val r = stelle.pinMitCode(c(codes[3].lowercase()), c("739164"), c("739164"))
        assertEquals(PinNeuMitCode.Gesetzt(Wiederherstellungscodes.ANZAHL - 1), r)
        assertEquals(0, bremse.stand.fehlversuche, "Erfolg setzt die Bremse zurück")
        // Ein anderer Code nach der Vorprüfung wird voll geprüft (kein Einlösen auf fremden Treffer).
        assertEquals(Pinantwort.Bestanden, stelle.codeVorpruefen(c(codes[0])))
        val fremd = stelle.pinMitCode(c("BBBB-BBBB"), c("592816"), c("592816"))
        assertInstanceOf(PinNeuMitCode.CodeAbgelehnt::class.java, fremd)
        assertEquals(Wiederherstellungscodes.ANZAHL - 1, ablage.stand.codes?.uebrig)
    }
}
