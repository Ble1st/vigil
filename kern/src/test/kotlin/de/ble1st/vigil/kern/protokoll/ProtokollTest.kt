package de.ble1st.vigil.kern.protokoll

import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Pfadumgebung
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.FakeGeraet
import de.ble1st.vigil.testing.FakeProtokollDatei
import de.ble1st.vigil.testing.FakeProtokollSchluessel
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeUhr
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProtokollTest {
    private val datei = FakeProtokollDatei()
    private val schluessel = FakeProtokollSchluessel()
    private val schreiber = Protokollschreiber(datei, schluessel)

    private fun schreiben(anzahl: Int, ab: Int = 0) = repeat(anzahl) { i ->
        val e = Eintrag(Eintragstyp.REAKTION, 1_000L + ab + i, 10L + ab + i, "Zeile ${ab + i}")
        assertTrue(schreiber.eintragen(e).isSuccess)
    }

    private fun pruefen(mitSchluessel: Boolean = true) =
        Kettenpruefung.pruefen(datei.zeilen(), datei.kopf(), schluessel.takeIf { mitSchluessel })

    @Test
    fun `geschriebene Kette ist intakt, mit und ohne Schluessel`() {
        assertEquals(Kettenbefund.Intakt(0), pruefen())
        schreiben(5)
        assertEquals(Kettenbefund.Intakt(5), pruefen())
        assertEquals(Kettenbefund.Intakt(5), pruefen(mitSchluessel = false))
        val erste = Kette.lesen(datei.inhalt[0])!!
        assertEquals(1L, erste.n)
        assertEquals(Kette.ANFANG, erste.prev)
        assertEquals(Kettenkopf(5, Kette.hash(Kette.lesen(datei.inhalt[4])!!)), datei.kopf())
    }

    @Test
    fun `manipulierte Zeile ergibt BRUCH - in der Mitte und am Ende, auch ohne Schluessel`() {
        schreiben(5)
        val original = datei.inhalt.toList()
        for (i in original.indices) {
            datei.ersetzen(original)
            val z = Kette.lesen(original[i])!!
            datei.inhalt[i] = Kette.text(z.copy(inhalt = z.inhalt + "!"))
            assertInstanceOf(Kettenbefund.Bruch::class.java, pruefen(), "Zeile $i mit Schlüssel")
            assertInstanceOf(Kettenbefund.Bruch::class.java, pruefen(mitSchluessel = false), "Zeile $i ohne Schlüssel")
        }
        // Neu verkettet ohne Schlüssel (SHA stimmt, Signatur nicht): nur die Signatur-Prüfung findet es.
        datei.ersetzen(original)
        val letzte = Kette.lesen(original.last())!!
        val gefaelscht = letzte.copy(inhalt = "gefälscht")
        datei.inhalt[datei.inhalt.lastIndex] = Kette.text(gefaelscht)
        datei.kopfSetzen(Kette.kopf(gefaelscht))
        assertEquals(Kettenbefund.Bruch(5, "Signatur passt nicht"), pruefen())
    }

    @Test
    fun `Signatur ist verify-basiert und nicht byte-stabil (E-45 ECDSA)`() {
        val a = checkNotNull(schluessel.signieren("probe".toByteArray()))
        val b = checkNotNull(schluessel.signieren("probe".toByteArray()))
        assertFalse(a.contentEquals(b)) // ECDSA signiert randomisiert – Vergleich wäre falsch.
        assertEquals(true, schluessel.verifizieren("probe".toByteArray(), a))
        assertEquals(true, schluessel.verifizieren("probe".toByteArray(), b))
        assertEquals(false, schluessel.verifizieren("anderes".toByteArray(), a))
        assertEquals(false, schluessel.verifizieren("probe".toByteArray(), a.copyOf(a.size - 1)))
        schluessel.fehlt = true
        assertNull(schluessel.verifizieren("probe".toByteArray(), a))
        schluessel.fehlt = false
    }

    @Test
    fun `Legacy-Zeilen (mac statt sig, vor E-45) bleiben lesbar und verkettet pruefbar`() {
        // Eine Alt-Kette wie in archiv/ (E-38/E-45): HMAC-Feld, kein sig – Hash deckt mac ab.
        var prev = Kette.ANFANG
        val zeilen = (1..3).map { n ->
            val z = Kettenzeile(
                n.toLong(), 1_000L + n, 10L + n, Eintragstyp.REAKTION.name, "alt $n", prev,
                mac = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { n.toByte() }),
            )
            prev = Kette.hash(z)
            Kette.text(z)
        }
        val gelesen = zeilen.mapNotNull(Kette::lesen)
        assertEquals(3, gelesen.size)
        assertTrue(gelesen.all { it.sig == null && it.mac != null })
        // Ohne Schlüssel (Archiv-Prüfung): Verkettung intakt.
        assertEquals(Kettenbefund.Intakt(3), Kettenpruefung.pruefen(zeilen, Kettenkopf(3, prev)))
        // Mit dem Signaturschlüssel: nicht prüfbar (alter HMAC), kein Bruch.
        val mit = Kettenpruefung.pruefen(zeilen, Kettenkopf(3, prev), schluessel)
        assertEquals(Kettenbefund.Unpruefbar("Zeile 1 trägt einen alten HMAC (vor E-45)"), mit)
        // Zeile mit beiden Auth-Feldern oder keinem ist unlesbar.
        val beide = Kette.lesen(zeilen.first())!!.copy(sig = "AAAA")
        assertNull(Kette.lesen(Kette.text(beide)))
        val keins = Kette.lesen(zeilen.first())!!.copy(mac = null)
        assertNull(Kette.lesen(Kette.text(keins)))
    }

    @Test
    fun `abgeschnittene letzte Zeile ergibt ABBRUCH, der naechste Eintrag heilt`() {
        schreiben(3)
        datei.stromausfall = FakeProtokollDatei.Abbruch.MITTEN_IN_ZEILE
        assertTrue(schreiber.eintragen(Eintrag(Eintragstyp.REAKTION, 2_000, 20, "halb")).isFailure)
        val b = pruefen()
        assertInstanceOf(Kettenbefund.Abbruch::class.java, b)
        assertEquals(4, (b as Kettenbefund.Abbruch).position)
        datei.stromausfall = FakeProtokollDatei.Abbruch.KEINER
        schreiben(1, ab = 10)
        assertEquals(Kettenbefund.Intakt(4), pruefen())
    }

    @Test
    fun `Abbruch zwischen Zeile und Kopf ergibt ABBRUCH, der Kopf wird nachgezogen`() {
        schreiben(3)
        datei.stromausfall = FakeProtokollDatei.Abbruch.NACH_ZEILE
        assertTrue(schreiber.eintragen(Eintrag(Eintragstyp.REAKTION, 2_000, 20, "ohne Kopf")).isFailure)
        assertInstanceOf(Kettenbefund.Abbruch::class.java, pruefen())
        datei.stromausfall = FakeProtokollDatei.Abbruch.KEINER
        schreiben(1, ab = 10)
        assertEquals(Kettenbefund.Intakt(5), pruefen())
    }

    @Test
    fun `vertauschte, fehlende oder eingeschobene Zeilen ergeben BRUCH`() {
        schreiben(5)
        val original = datei.inhalt.toList()
        datei.ersetzen(original.toMutableList().also { java.util.Collections.swap(it, 1, 2) })
        assertInstanceOf(Kettenbefund.Bruch::class.java, pruefen())
        datei.ersetzen(original.filterIndexed { i, _ -> i != 2 })
        assertInstanceOf(Kettenbefund.Bruch::class.java, pruefen())
        datei.ersetzen(original.drop(1))
        assertEquals(Kettenbefund.Bruch(1, "Anfang der Kette fehlt ohne passenden Kürzungsvermerk"), pruefen())
        datei.ersetzen(original.dropLast(1))
        assertInstanceOf(Kettenbefund.Bruch::class.java, pruefen()) // Kopf ohne Zeile
        datei.ersetzen(original.take(2) + original[1] + original.drop(2))
        assertInstanceOf(Kettenbefund.Bruch::class.java, pruefen())
        datei.ersetzen(original.take(2) + "\u0000\u0000" + original.drop(2))
        assertEquals(Kettenbefund.Bruch(3, "unlesbare Zeile mitten in der Kette"), pruefen())
    }

    @Test
    fun `Kuerzung mit verkettetem Vermerk bleibt INTAKT, ohne Vermerk ist es ein Bruch`() {
        schreiben(10)
        assertEquals(true, schreiber.kuerzen(behalten = 4, wandMs = 5_000, laufMs = 50).getOrThrow())
        assertEquals(5, datei.inhalt.size) // 4 alte + Vermerk
        val erste = Kette.lesen(datei.inhalt.first())!!
        assertEquals(7L, erste.n)
        val vermerk = Kuerzung.vermerk(Kette.lesen(datei.inhalt.last())!!)!!
        assertEquals(Kuerzungsvermerk(1, 6, 6, erste.prev), vermerk)
        assertEquals(Kettenbefund.Intakt(5), pruefen())
        schreiben(2, ab = 100)
        assertEquals(Kettenbefund.Intakt(7), pruefen())
        assertEquals(false, schreiber.kuerzen(behalten = 100, wandMs = 0, laufMs = 0).getOrThrow())
        // Ein zweites Mal kürzen, dabei fällt der erste Vermerk weg – der neue belegt den Anfang.
        assertEquals(true, schreiber.kuerzen(behalten = 2, wandMs = 6_000, laufMs = 60).getOrThrow())
        assertEquals(Kettenbefund.Intakt(3), pruefen())
        // Vermerk entfernt: Anfang nicht mehr belegt.
        datei.ersetzen(datei.inhalt.dropLast(1))
        datei.kopfSetzen(Kette.kopf(Kette.lesen(datei.inhalt.last())!!))
        assertInstanceOf(Kettenbefund.Bruch::class.java, pruefen())
    }

    /**
     * SA-06 (1.1.16): der Vermerk „Protokoll löschen“ (Neubeginn, Zeile n=1) geht mit einer Kürzung nicht verloren –
     * der Schreiber trägt ihn vor dem Kürzungsvermerk als neue, signierte Zeile weiter; die Kette bleibt intakt. Eine
     * weitere Kürzung, die die Kopie behält, trägt nichts doppelt weiter.
     */
    @Test
    fun `SA-06 Kuerzung traegt den Loeschvermerk weiter, die Kette bleibt intakt`() {
        val text = "Protokoll gelöscht (vorherige Kette: Zeilen 9, letzte Laufnummer 9, Kopf-Hash " +
            "a".repeat(64) + ", archivierte Ketten 0) – mit gelöscht: Netzprotokoll"
        assertTrue(schreiber.eintragen(Neubeginn.eintrag(text, 900L, 9L)).isSuccess)
        schreiben(9)
        assertEquals(true, schreiber.kuerzen(behalten = 4, wandMs = 5_000, laufMs = 50).getOrThrow())
        val zeilen = datei.inhalt.mapNotNull(Kette::lesen)
        val neubeginn = zeilen.filter(Neubeginn::ist)
        assertEquals(1, neubeginn.size, "genau eine weitergetragene Kopie")
        assertEquals(text, neubeginn.single().inhalt)
        assertEquals(Eintragstyp.KUERZUNG.name, zeilen.last().typ)
        assertEquals(neubeginn.single().n + 1, zeilen.last().n, "Kopie direkt vor dem Kürzungsvermerk")
        assertEquals(Kettenbefund.Intakt(zeilen.size), pruefen())
        // Zweite Kürzung behält die Kopie (sie liegt hinten) – keine weitere.
        schreiben(3, ab = 50)
        assertEquals(true, schreiber.kuerzen(behalten = 5, wandMs = 6_000, laufMs = 60).getOrThrow())
        assertEquals(1, datei.inhalt.mapNotNull(Kette::lesen).count(Neubeginn::ist))
        assertEquals(Kettenbefund.Intakt(datei.inhalt.size), pruefen())
        // Ohne Neubeginn unter den entfernten Zeilen: nichts weiterzutragen.
        val ohne = datei.inhalt.mapNotNull(Kette::lesen).filterNot(Neubeginn::ist)
        assertNull(Kuerzung.neubeginnWeitertragen(ohne, 2))
    }

    /**
     * SA-02 (1.1.16): Signatur- und HMAC-Zeilen in einer Kette gibt es nie – ein Ende, als „alter HMAC“ getarnt (Hashes
     * und Kopf neu gerechnet), ist ein Bruch, mit und ohne Schlüssel; eine reine Alt-Kette bleibt prüfbar.
     */
    @Test
    fun `SA-02 Gemisch aus sig und mac ist ein Bruch, mit und ohne Schluessel`() {
        schreiben(3)
        val letzte = Kette.lesen(datei.inhalt.last())!!
        val alt = Kettenzeile(
            4L, 2_000L, 20L, Eintragstyp.REAKTION.name, "getarnt", Kette.hash(letzte),
            mac = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { 7 }),
        )
        datei.inhalt.add(Kette.text(alt))
        datei.kopfSetzen(Kette.kopf(alt))
        assertEquals(Kettenbefund.Bruch(4, "alter HMAC in einer signierten Kette"), pruefen())
        assertEquals(Kettenbefund.Bruch(4, "alter HMAC in einer signierten Kette"), pruefen(mitSchluessel = false))
        // Dritter Fehlertestlauf: eine gefälschte Signatur davor ist die erste Bruchstelle (Hashes neu gerechnet).
        val zeilen = datei.inhalt.mapNotNull(Kette::lesen).toMutableList()
        zeilen[1] = zeilen[1].copy(inhalt = "gefälscht")
        var prev = Kette.ANFANG
        val neu = zeilen.map { z -> z.copy(prev = prev).also { prev = Kette.hash(it) } }
        datei.ersetzen(neu.map(Kette::text))
        datei.kopfSetzen(Kette.kopf(neu.last()))
        assertEquals(Kettenbefund.Bruch(2, "Signatur passt nicht"), pruefen())
        assertEquals(Kettenbefund.Bruch(4, "alter HMAC in einer signierten Kette"), pruefen(mitSchluessel = false))
    }

    @Test
    fun `Kuerzung verweigert sich bei Kettenbruch - der Manipulationsbeweis bleibt (Bugfind M5)`() {
        schreiben(10)
        val original = datei.inhalt.toList()
        // Manipulation: eine Zeile mitten in der Kette verändern.
        val z = Kette.lesen(original[3])!!
        datei.inhalt[3] = Kette.text(z.copy(inhalt = z.inhalt + "!"))
        val manipuliert = datei.inhalt.toList()
        assertInstanceOf(Kettenbefund.Bruch::class.java, pruefen())
        val r = schreiber.kuerzen(behalten = 4, wandMs = 5_000, laufMs = 50)
        assertTrue(r.isFailure)
        assertInstanceOf(IllegalStateException::class.java, r.exceptionOrNull())
        assertTrue(r.exceptionOrNull()!!.message.orEmpty().contains("verweigert"))
        // Nichts entfernt, kein Vermerk angehängt: der Beweis bleibt liegen.
        assertEquals(manipuliert, datei.inhalt)
        // Nach der Reparatur klappt die Kürzung wieder.
        datei.ersetzen(original)
        assertEquals(true, schreiber.kuerzen(behalten = 4, wandMs = 5_000, laufMs = 50).getOrThrow())
        assertEquals(5, datei.inhalt.size)
        assertEquals(Kettenbefund.Intakt(5), pruefen())
    }

    @Test
    fun `Kuerzung verweigert sich ohne Schluessel (Unpruefbar, Bugfind M5)`() {
        schreiben(10)
        schluessel.fehlt = true
        val r = schreiber.kuerzen(behalten = 4, wandMs = 5_000, laufMs = 50)
        assertTrue(r.isFailure)
        assertEquals(10, datei.inhalt.size)
        schluessel.fehlt = false
        assertEquals(true, schreiber.kuerzen(behalten = 4, wandMs = 5_000, laufMs = 50).getOrThrow())
        assertEquals(5, datei.inhalt.size)
    }

    @Test
    fun `nicht-leere Datei ohne lesbaren Kopf wird nicht mit n=1 angehaengt (Bugfind N18)`() {
        schreiben(3)
        assertEquals(Kettenbefund.Intakt(3), pruefen())
        datei.gespeicherterKopf = null // Kopf fehlt/ist unlesbar, Datei aber voll
        val r = schreiber.eintragen(Eintrag(Eintragstyp.REAKTION, 2_000, 20, "x"))
        assertTrue(r.isFailure)
        assertInstanceOf(ProtokollKopfFehlt::class.java, r.exceptionOrNull())
        assertEquals(3, datei.inhalt.size) // nichts angehängt
        // Leerer Kopf bei leerer Datei ist dagegen in Ordnung (Neuanfang).
        val leer = Protokollschreiber(FakeProtokollDatei(), schluessel)
        assertTrue(leer.eintragen(Eintrag(Eintragstyp.REAKTION, 1, 1, "erste")).isSuccess)
    }

    @Test
    fun `ohne Schluessel wird nichts geschrieben (E-29) und die Pruefung ist nicht moeglich`() {
        schreiben(2)
        schluessel.fehlt = true
        assertTrue(schreiber.eintragen(Eintrag(Eintragstyp.REAKTION, 1, 1, "x")).isFailure)
        assertEquals(2, datei.inhalt.size)
        assertInstanceOf(Kettenbefund.Unpruefbar::class.java, pruefen())
        assertEquals(Kettenbefund.Intakt(2), pruefen(mitSchluessel = false))
    }

    @Test
    fun `Aenderungspfad ueber den Protokollschreiber - intakte Kette, ohne Protokoll keine Aenderung`() {
        val uhr = FakeUhr()
        val geraet = FakeGeraet()
        val umgebung = Pfadumgebung(FakeReaktionsSpeicher()) { true }
        val pfad = Aenderungen(geraet, FakeSollSpeicher(), schreiber, uhr, FrischePin(uhr), umgebung)
        val faktenQuelle = { Beispiele.fakten() }
        fun ein(id: String) = Auftrag.Einzeln(KatalogId(id), true, Herkunft.OBERFLAECHE)
        val e = pfad.ausfuehren(ein("credentials"), Freigabe.KEINE, faktenQuelle)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
        val typen = datei.inhalt.map { Kette.lesen(it)!!.typ }
        assertEquals(listOf(Eintragstyp.VORGANG.name, Eintragstyp.SCHRITT.name), typen)
        assertEquals(Kettenbefund.Intakt(2), pruefen())
        datei.anhaengenScheitert = true
        val nichts = pfad.ausfuehren(ein("bluetooth_sharing"), Freigabe.KEINE, faktenQuelle)
        assertEquals(Ergebnis.Abgebrochen("Protokoll nicht schreibbar", protokollAusfall = true), nichts)
        assertEquals(1, geraet.aufrufe.size)
    }
}
