package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.PinNachweis
import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.kern.plan.Planschritt
import de.ble1st.vigil.kern.plan.Planung
import de.ble1st.vigil.kern.ports.Protokoll
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.FakeGeraet
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeUhr
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Härtung des einen Änderungspfads (Befunde 1, 2, 4, 5, 6, 8 der Prüfung): Protokollausfall im Ergebnis, Nachweis erst
 * nach der Kopfzeile verbraucht, eindeutige Vorgangskennung, wirkungslose Planschritte, FRP ohne Konto, kein
 * Programmfehler als Ausnahme.
 */
class PfadHaertungTest {
    private val credentials = KatalogId("credentials")
    private val frp = KatalogId("frp_policy")
    private val gut = Beispiele.fakten()

    private fun soll(vararg an: String): Soll {
        val wahl = Richtlinienwahl(stufe = null, ein = ids(*an))
        return Soll(wahl, Profile.wirksam(wahl, 1))
    }

    private fun lockern(herkunft: Herkunft = Herkunft.OBERFLAECHE) = Auftrag.Einzeln(credentials, false, herkunft)

    // --- Befund 1: Protokollausfall im Ergebnis ---------------------------------------------------------------------

    @Test
    fun `Ablehnung bleibt Ablehnung, der Protokollausfall steht im Ergebnis`() {
        val w = PfadWelt(soll("credentials"), ids("credentials"), fakten = gut)
        val ohne = w.ausfuehren(lockern(Herkunft.KACHEL))
        assertFalse(ohne.protokollAusfall)

        w.protokoll.fehlerAb = 1
        val mit = w.ausfuehren(lockern(Herkunft.KACHEL))
        assertTrue(mit.protokollAusfall)
        assertEquals((ohne as Ergebnis.Verweigert).copy(protokollAusfall = true), mit)
        assertTrue(w.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `Schrittzeile nicht schreibbar - Wirkung und Soll bleiben, Ergebnis nennt den Ausfall`() {
        val w = PfadWelt(fakten = gut)
        w.protokoll.fehlerAb = 2 // Kopfzeile ok, Schrittzeile scheitert
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)) as Ergebnis.Ausgefuehrt
        assertTrue(e.protokollAusfall)
        assertTrue(e.sollBestaetigt)
        assertEquals(listOf(Schrittergebnis.GESETZT), e.schritte.map { it.ergebnis })
        assertEquals(ids("credentials"), w.speicher.soll.ids)
        assertEquals(listOf(credentials to true), w.geraet.aufrufe)
    }

    @Test
    fun `ohne Ausfall ist das Ergebnis unveraendert - Standardwert false`() {
        val w = PfadWelt(fakten = gut)
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)) as Ergebnis.Ausgefuehrt
        assertFalse(e.protokollAusfall)
        assertEquals(Ergebnis.Ausgefuehrt(e.schritte, sollBestaetigt = true), e)
    }

    // --- Befund 2: Nachweis erst nach der Kopfzeile ---------------------------------------------------------------

    @Test
    fun `Protokollausfall verbraucht den Nachweis einer Lockerung nicht - danach gilt er`() {
        val w = PfadWelt(soll("credentials"), ids("credentials"), fakten = gut)
        val freigabe = Freigabe(w.nachweis(ids("credentials")))
        w.protokoll.fehlerAb = 1
        val ersterVersuch = w.ausfuehren(lockern(), freigabe)
        assertEquals(Ergebnis.Abgebrochen("Protokoll nicht schreibbar", protokollAusfall = true), ersterVersuch)
        assertTrue(w.geraet.aufrufe.isEmpty())
        assertTrue(w.speicher.geschrieben.isEmpty())

        w.protokoll.fehlerAb = null
        val zweiter = w.ausfuehren(lockern(), freigabe) as Ergebnis.Ausgefuehrt
        assertTrue(zweiter.sollBestaetigt)
        assertEquals(listOf(credentials to false), w.geraet.aufrufe)
    }

    @Test
    fun `Reaktionstabelle - Protokollausfall verbraucht den Nachweis nicht`() {
        val w = PfadWelt(fakten = gut)
        val auftrag = Auftrag.Reaktionswahl(
            Ereignisart.ADB_AN,
            setOf(Reaktion(Aktion.MELDEN), Reaktion(Aktion.SPERREN)),
            Herkunft.OBERFLAECHE,
        )
        val freigabe = Freigabe(w.nachweis(emptySet()))
        w.protokoll.fehlerAb = 1
        val e = w.ausfuehren(auftrag, freigabe)
        assertEquals(Ergebnis.Abgebrochen("Protokoll nicht schreibbar", protokollAusfall = true), e)
        assertEquals(Belegung.STANDARD, w.reaktionsSpeicher.belegung)

        w.protokoll.fehlerAb = null
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(auftrag, freigabe))
        assertEquals(auftrag.reaktionen, w.reaktionsSpeicher.belegung.fuer(Ereignisart.ADB_AN))
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(auftrag, freigabe))
    }

    @Test
    fun `Ablehnung der Pruefstelle verbraucht den Nachweis nicht`() {
        val w = PfadWelt(fakten = null)
        val auftrag = Auftrag.Einzeln(KatalogId("accessibility_ime_allowlist"), true, Herkunft.OBERFLAECHE)
        val n = w.nachweis()
        val e = w.ausfuehren(auftrag, PfadWelt.allesBestaetigt(n))
        assertInstanceOf(Ergebnis.Verweigert::class.java, e)
        // derselbe Nachweis löst noch: später eine Lockerung (Fakten unnötig)
        w.speicher.soll = soll("credentials")
        w.geraet.zustand[credentials] = true
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(lockern(), Freigabe(n)))
    }

    @Test
    fun `Nachweis zwischen Pruefen und Einloesen abgelaufen - keine Lockerung ohne eingeloesten Nachweis`() {
        val uhr = FakeUhr()
        val geraet = FakeGeraet(zustand = mutableMapOf(credentials to true))
        val speicher = FakeSollSpeicher(soll("credentials"))
        val zeilen = mutableListOf<Protokollzeile>()
        val protokoll = Protokoll { z ->
            // Die erste Kopfzeile liegt auf der Platte; währenddessen läuft die 30-s-Frist ab.
            if (zeilen.isEmpty()) uhr.weiter(PinNachweis.GUELTIG_MS)
            zeilen += z
            Result.success(Unit)
        }
        val pin = FrischePin(uhr)
        val pfad = Aenderungen(geraet, speicher, protokoll, uhr, pin, Pfadumgebung(FakeReaktionsSpeicher()) { true })
        pin.bestaetigt()
        val n = checkNotNull(pin.nachweis(ids("credentials")))
        val e = pfad.ausfuehren(lockern(), Freigabe(n)) { gut }
        assertEquals(Ergebnis.BrauchtFrischePin(ids("credentials")), e)
        assertTrue(geraet.aufrufe.isEmpty())
        assertTrue(speicher.geschrieben.isEmpty())
        assertEquals(
            listOf(Vorgangsentscheidung.AUSFUEHREN.name, Vorgangsentscheidung.BRAUCHT_FRISCHE_PIN.name),
            zeilen.map { it.ergebnis },
        )
    }

    // --- Befund 4: eindeutige Vorgangskennung -----------------------------------------------------------------------

    @Test
    fun `Vorgangskennung - streng monoton, folgt der Laufuhr, auch bei Stillstand und Rueckwaerts`() {
        val uhr = FakeUhr(lauf = 5_000L)
        val k = Vorgangskennung(uhr)
        assertEquals(listOf(5_000L, 5_001L, 5_002L), List(3) { k.naechste() })
        uhr.lauf = 9_000L
        assertEquals(9_000L, k.naechste())
        uhr.lauf = 100L // rückwärts (darf nicht vorkommen) – trotzdem nie doppelt
        assertEquals(9_001L, k.naechste())
        assertEquals(9_002L, k.naechste())
    }

    @Test
    fun `viele Vorgaenge in derselben Millisekunde - jede Kopfzeile eine eigene Kennung`() {
        val w = PfadWelt(soll("credentials"), ids("credentials"), fakten = gut)
        repeat(5) { w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)) } // NICHTS_ZU_TUN
        repeat(5) { w.ausfuehren(lockern(Herkunft.KACHEL)) }
        val kennungen = w.protokoll.zeilen.filter { it.art == Zeilenart.VORGANG }.map { it.vorgang }
        assertEquals(10, kennungen.size)
        assertEquals(10, kennungen.toSet().size) { "$kennungen" }
        assertEquals(kennungen.sorted(), kennungen)
    }

    // --- Befund 5: wirkungslose Schritte nicht unterstützter IDs ---------------------------------------------

    private val ohneCredentials = Katalog.ids - credentials

    @Test
    fun `Planung - nicht unterstuetzte ID ohne Soll-Aenderung ergibt keinen Schritt`() {
        val s = soll("credentials")
        val ist = { id: KatalogId -> if (id in ohneCredentials) false else null }
        fun plan(a: Auftrag) = Planung.planen(a, s, ist, ohneCredentials, 1)

        assertTrue(plan(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)).istLeer)
        assertTrue(plan(Auftrag.Abgleich(ids("credentials"))).istLeer)
        assertTrue(plan(Auftrag.Wahl(s.wahl, Herkunft.OBERFLAECHE)).istLeer)
        // Soll ändert sich ⇒ der Schritt bleibt (nur Soll, „nicht unterstützt“)
        val lockerung = plan(Auftrag.Einzeln(credentials, false, Herkunft.OBERFLAECHE))
        val erwartet = Planschritt(credentials, an = false, unterstuetzt = false, geraetNoetig = true)
        assertEquals(listOf(erwartet), lockerung.schritte)
        // ID außerhalb des Solls, nicht unterstützt, „aus“: nichts zu tun
        val leer = Planung.planen(
            Auftrag.Einzeln(credentials, false, Herkunft.OBERFLAECHE), Soll.LEER, ist, ohneCredentials, 1,
        )
        assertTrue(leer.istLeer)
    }

    @Test
    fun `nicht unterstuetzte Soll-ID - Wiederholung ist NICHTS_ZU_TUN und schreibt den Soll nicht neu`() {
        val s = soll("credentials", "bluetooth_sharing")
        val w = PfadWelt(s, ids("bluetooth_sharing"), unterstuetzt = ohneCredentials, fakten = gut)
        val e = w.ausfuehren(Auftrag.Wahl(s.wahl, Herkunft.OBERFLAECHE)) as Ergebnis.Ausgefuehrt
        assertTrue(e.schritte.isEmpty())
        assertTrue(w.speicher.geschrieben.isEmpty())
        assertEquals(Vorgangsentscheidung.NICHTS_ZU_TUN.name, w.protokoll.zeilen.single().ergebnis)
        assertTrue(w.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `nicht unterstuetzte ID ausserhalb des Solls abwaehlen ist keine Lockerung`() {
        val w = PfadWelt(unterstuetzt = ohneCredentials, fakten = gut)
        val oberflaeche = w.ausfuehren(lockern(Herkunft.OBERFLAECHE))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, oberflaeche)
        val reaktion = w.ausfuehren(lockern(Herkunft.REAKTION))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, reaktion)
        assertTrue(w.geraet.aufrufe.isEmpty())
        assertTrue(w.speicher.geschrieben.isEmpty())
    }

    @Test
    fun `nicht unterstuetzte Soll-ID abwaehlen bleibt eine Lockerung mit Nachweis`() {
        val w = PfadWelt(soll("credentials"), unterstuetzt = ohneCredentials, fakten = gut)
        assertInstanceOf(Ergebnis.Verweigert::class.java, w.ausfuehren(lockern(Herkunft.KACHEL)))
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(lockern(Herkunft.OBERFLAECHE)))
        assertEquals(ids("credentials"), w.speicher.soll.ids)
        val e = w.ausfuehren(lockern(), Freigabe(w.nachweis(ids("credentials")))) as Ergebnis.Ausgefuehrt
        assertEquals(listOf(Schrittergebnis.NICHT_UNTERSTUETZT), e.schritte.map { it.ergebnis })
        assertTrue(w.speicher.soll.ids.isEmpty())
    }

    // --- Befund 6: FRP-gesteuerte ID ohne Konto ------------------------------------------------------------------

    private val keinKonto = gut.copy(frpKonten = 0)

    @Test
    fun `FRP einschalten ohne Konto ist keine Lockerung - Kachel und Reaktion nicht verweigert, Geraet unberuehrt`() {
        for (herkunft in listOf(Herkunft.KACHEL, Herkunft.REAKTION, Herkunft.OBERFLAECHE)) {
            for (geraetAn in listOf(emptySet<KatalogId>(), setOf(frp))) {
                val w = PfadWelt(geraetAn = geraetAn, fakten = keinKonto)
                val e = w.ausfuehren(Auftrag.Einzeln(frp, true, herkunft))
                val ausgefuehrt = assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e) { "$herkunft $geraetAn: $e" }
                assertTrue(ausgefuehrt.schritte.isEmpty())
                assertTrue(w.geraet.aufrufe.isEmpty()) { "$herkunft $geraetAn: ${w.geraet.aufrufe}" }
                assertFalse(frp in w.speicher.soll.ids)
            }
        }
    }

    @Test
    fun `FRP einschalten ohne Konto bei unlesbarem Geraet - ebenfalls kein Schritt`() {
        val w = PfadWelt(fakten = keinKonto)
        w.geraet.unlesbar = setOf(frp)
        val e = w.ausfuehren(Auftrag.Einzeln(frp, true, Herkunft.KACHEL))
        assertTrue((e as Ergebnis.Ausgefuehrt).schritte.isEmpty())
        assertTrue(w.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `FRP mit Konto wirkt unveraendert, ohne Konto aber im Soll bleibt das Entfernen eine Lockerung`() {
        val mit = PfadWelt(fakten = gut)
        val e = mit.ausfuehren(Auftrag.Einzeln(frp, true, Herkunft.KACHEL)) as Ergebnis.Ausgefuehrt
        assertEquals(listOf(Schrittergebnis.GESETZT), e.schritte.map { it.ergebnis })
        assertEquals(listOf(frp to true), mit.geraet.aufrufe)

        val imSoll = PfadWelt(soll("frp_policy"), ids("frp_policy"), fakten = keinKonto)
        val verweigert = imSoll.ausfuehren(Auftrag.Einzeln(frp, true, Herkunft.KACHEL))
        assertEquals(listOf(Pruefcode.KACHEL_NUR_IN_APP), (verweigert as Ergebnis.Verweigert).codes)
        assertTrue(imSoll.geraet.aufrufe.isEmpty())
    }

    // --- Befund 8: Programmfehler wird nie zur Ausnahme -------------------------------------------------------------

    /** Uhr, die auf Wunsch wirft (ein Programmfehler außerhalb jeder Port-Absicherung). */
    private class SchaltUhr(val basis: FakeUhr = FakeUhr(), var wirft: Boolean = false) : Uhr {
        override fun wandMs(): Long = if (wirft) error("Uhr kaputt") else basis.wandMs()

        override fun laufMs(): Long = if (wirft) error("Uhr kaputt") else basis.laufMs()
    }

    private fun pfadMit(uhr: Uhr, pin: FrischePin, protokoll: Protokoll, geraet: FakeGeraet, soll: FakeSollSpeicher) =
        Aenderungen(geraet, soll, protokoll, uhr, pin, Pfadumgebung(FakeReaktionsSpeicher()) { true })

    @Test
    fun `Programmfehler beim Pruefen des Nachweises - fail-closed Abgebrochen, nichts geaendert`() {
        val uhr = FakeUhr()
        val pinUhr = SchaltUhr(uhr)
        val pin = FrischePin(pinUhr)
        val zeilen = mutableListOf<Protokollzeile>()
        val geraet = FakeGeraet(zustand = mutableMapOf(credentials to true))
        val speicher = FakeSollSpeicher(soll("credentials"))
        val pfad = pfadMit(uhr, pin, { z ->
            zeilen += z
            Result.success(Unit)
        }, geraet, speicher)
        pin.bestaetigt()
        val n = checkNotNull(pin.nachweis(ids("credentials")))
        pinUhr.wirft = true // ab jetzt wirft jede Prüfung des Nachweises
        val e = pfad.ausfuehren(lockern(), Freigabe(n)) { gut }
        val abgebrochen = assertInstanceOf(Ergebnis.Abgebrochen::class.java, e)
        assertTrue(abgebrochen.grund.contains("Programmfehler")) { abgebrochen.grund }
        assertTrue(abgebrochen.grund.contains("nichts geändert"))
        assertTrue(geraet.aufrufe.isEmpty())
        assertTrue(speicher.geschrieben.isEmpty())
        assertEquals(Vorgangsentscheidung.ABGEBROCHEN.name, zeilen.single().ergebnis)
        assertFalse(abgebrochen.protokollAusfall)
    }

    @Test
    fun `Programmfehler beim Einloesen nach der Kopfzeile - Abgebrochen mit Protokollversuch, keine Wirkung`() {
        val uhr = FakeUhr()
        val pinUhr = SchaltUhr(uhr)
        val pin = FrischePin(pinUhr)
        val zeilen = mutableListOf<Protokollzeile>()
        // Sobald die Kopfzeile geschrieben ist, bricht die Uhr des Nachweises weg: `einloesen` wirft.
        val protokoll = Protokoll { z ->
            zeilen += z
            pinUhr.wirft = true
            Result.success(Unit)
        }
        val geraet = FakeGeraet(zustand = mutableMapOf(credentials to true))
        val speicher = FakeSollSpeicher(soll("credentials"))
        val pfad = pfadMit(uhr, pin, protokoll, geraet, speicher)
        pin.bestaetigt()
        val n = checkNotNull(pin.nachweis(ids("credentials")))
        val e = pfad.ausfuehren(lockern(), Freigabe(n)) { gut }
        val abgebrochen = assertInstanceOf(Ergebnis.Abgebrochen::class.java, e)
        assertTrue(abgebrochen.grund.startsWith("Programmfehler"))
        assertTrue(geraet.aufrufe.isEmpty()) { "keine Lockerung ohne eingelösten Nachweis" }
        assertTrue(speicher.geschrieben.isEmpty())
        assertEquals(
            listOf(Vorgangsentscheidung.AUSFUEHREN.name, Vorgangsentscheidung.ABGEBROCHEN.name),
            zeilen.map { it.ergebnis },
        )
        assertFalse(abgebrochen.protokollAusfall)
    }

    @Test
    fun `Uhr wirft schon beim Vorgangsbeginn - Ergebnis statt Ausnahme, Ausfall vermerkt`() {
        val uhr = SchaltUhr(wirft = true)
        val geraet = FakeGeraet()
        val speicher = FakeSollSpeicher()
        val pfad = pfadMit(uhr, FrischePin(FakeUhr()), { Result.success(Unit) }, geraet, speicher)
        val e = pfad.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE), Freigabe.KEINE) { gut }
        val abgebrochen = assertInstanceOf(Ergebnis.Abgebrochen::class.java, e)
        assertTrue(abgebrochen.protokollAusfall)
        assertTrue(geraet.aufrufe.isEmpty())
        assertTrue(speicher.geschrieben.isEmpty())
    }

    @Test
    fun `jeder Auftragstyp wirft bei kaputter Uhr nicht`() {
        val uhr = SchaltUhr(wirft = true)
        val pfad = pfadMit(uhr, FrischePin(FakeUhr()), { Result.success(Unit) }, FakeGeraet(), FakeSollSpeicher())
        val auftraege = listOf(
            Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE),
            Auftrag.Wahl(Richtlinienwahl(stufe = null, ein = ids("credentials")), Herkunft.OBERFLAECHE),
            Auftrag.Abgleich(ids("credentials")),
            Auftrag.Uebernahme,
            Auftrag.Pakete(setOf("org.a"), true, Herkunft.REAKTION),
            Auftrag.Laufzeit("usb_autosperre", setOf("usb_file_transfer"), true),
            Auftrag.Kiosk.beenden(),
        )
        auftraege.forEach { a ->
            assertInstanceOf(Ergebnis::class.java, pfad.ausfuehren(a, Freigabe.KEINE) { gut }) { "$a" }
        }
    }
}
