package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.automatik.Kiosk
import de.ble1st.vigil.kern.automatik.Kioskanlass
import de.ble1st.vigil.kern.automatik.Kioskstand
import de.ble1st.vigil.kern.automatik.Startschleife
import de.ble1st.vigil.kern.automatik.Wachhund
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Nachweisquelle
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft
import de.ble1st.vigil.testing.NachweisArt
import de.ble1st.vigil.testing.PfadArbs
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.orNull
import io.kotest.property.arbitrary.string
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** M6 Dl. 1: Vigil-Kiosk im einen Pfad (#46–#48), L2-Anbindung, Eigenschaften PK-1…PK-4. */
class KioskTest {
    private fun welt(geraetAn: Set<KatalogId> = emptySet(), notruf: Boolean = false): PfadWelt =
        PfadWelt(Soll.LEER, geraetAn, fakten = Beispiele.fakten(geraetAn).copy(notrufBestaetigt = notruf))

    private fun ein(s: KioskStrenge, h: Herkunft = Herkunft.OBERFLAECHE) = Auftrag.Kiosk(true, s, h)

    @Test
    fun `Einschalten - Zustand aktiv, Freigabe mit Strenge, Restriktionen mit Besitzliste, Alias, Soll bleibt`() {
        val w = welt()
        val r = w.ausfuehren(ein(KioskStrenge.STANDARD))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, r)
        val s = w.kioskablage.stand
        assertTrue(s.aktiv)
        assertEquals(KioskStrenge.STANDARD, s.strenge)
        assertEquals(Kioskanlass.NUTZER, s.anlass)
        assertEquals(listOf("vorbereiten STANDARD", "startbildschirm true"), w.kioskgeraet.aufrufe)
        assertEquals(setOf("factory_reset", "safe_boot"), w.besitz.je[Besitzer.KIOSK])
        assertEquals(true, w.geraet.ist(KatalogId("safe_boot")))
        assertEquals(Soll.LEER, w.speicher.soll)
    }

    @Test
    fun `STRENG ohne Notruf-Bestaetigung - Rueckfrage in der App, verweigert ohne Dialog (Kachel, Reaktion)`() {
        val w = welt()
        val r = w.ausfuehren(ein(KioskStrenge.STRENG))
        assertInstanceOf(Ergebnis.BrauchtBestaetigung::class.java, r)
        assertTrue(Pruefcode.L2C_NOTRUF_UNBESTAETIGT in (r as Ergebnis.BrauchtBestaetigung).urteil.codes)
        assertFalse(w.kioskablage.stand.aktiv)
        val k = w.ausfuehren(ein(KioskStrenge.STRENG, Herkunft.KACHEL)) as Ergebnis.Verweigert
        assertEquals(listOf(Pruefcode.L2C_NOTRUF_UNBESTAETIGT, Pruefcode.KACHEL_NUR_IN_APP), k.codes)
        assertInstanceOf(Ergebnis.Verweigert::class.java, w.ausfuehren(ein(KioskStrenge.STRENG, Herkunft.REAKTION)))
        assertTrue(w.kioskgeraet.aufrufe.isEmpty())
        // Mit der Bestätigung im Dialog läuft er.
        val f = Freigabe(bestaetigt = r.urteil.codes.toSet(), wort = r.urteil.wort)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(ein(KioskStrenge.STRENG), f))
    }

    @Test
    fun `Beenden - ohne Nachweis nie, Kachel nie, mit PIN-Nachweis nur das Eigene zurueck`() {
        val w = welt(geraetAn = setOf(KatalogId("factory_reset")))
        w.ausfuehren(ein(KioskStrenge.SCHNELL))
        assertEquals(setOf("safe_boot"), w.besitz.je[Besitzer.KIOSK])
        assertEquals(Ergebnis.BrauchtFrischePin(emptySet()), w.ausfuehren(Auftrag.Kiosk.beenden()))
        val k = w.ausfuehren(Auftrag.Kiosk(false, KioskStrenge.SCHNELL, Herkunft.KACHEL)) as Ergebnis.Verweigert
        assertEquals(listOf(Pruefcode.KACHEL_NUR_IN_APP), k.codes)
        assertTrue(w.kioskablage.stand.aktiv)
        val a = Auftrag.Kiosk.beenden()
        val r = w.ausfuehren(a, Freigabe(nachweis = w.nachweis(emptySet(), a)))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, r)
        assertFalse(w.kioskablage.stand.aktiv)
        assertTrue(w.pfad.kiosk.austrittQuittieren())
        assertEquals(false, w.geraet.ist(KatalogId("safe_boot")))
        assertEquals(true, w.geraet.ist(KatalogId("factory_reset"))) // gehörte dem Nutzer (PK-3)
        // T-B1 (1.1.7): zuerst den Lock Task über die Fläche lösen, erst dann Alias und Freigabeliste.
        assertEquals(listOf("sperre loesen", "startbildschirm false", "freigeben"), w.kioskgeraet.aufrufe.takeLast(3))
        assertTrue(w.besitz.je[Besitzer.KIOSK].isNullOrEmpty())
    }

    @Test
    fun `Bugfind N8 - Zustands-Schreibfehler beim Beenden setzt die Austrittsmarke nicht`() {
        val w = welt(geraetAn = setOf(KatalogId("factory_reset")))
        w.ausfuehren(ein(KioskStrenge.SCHNELL))
        assertTrue(w.kioskablage.stand.aktiv)
        w.kioskablage.schreibenScheitert = true
        val a = Auftrag.Kiosk.beenden()
        val r = w.ausfuehren(a, Freigabe(nachweis = w.nachweis(emptySet(), a))) as Ergebnis.Ausgefuehrt
        assertFalse(r.abbruch == null, "Teilabbruch: Kiosk-Zustand offen")
        // N8: ohne geschriebenen Zustand gilt der Kiosk weiter als aktiv – kein Austritt quittiert.
        assertFalse(w.pfad.kiosk.beendetMitNachweis)
        assertFalse(w.pfad.kiosk.austrittQuittieren())
        assertTrue(w.kioskablage.stand.aktiv)
        // Schreibbar: der nächste Versuch quittiert den Austritt.
        w.kioskablage.schreibenScheitert = false
        val r2 = w.ausfuehren(a, Freigabe(nachweis = w.nachweis(emptySet(), a)))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, r2)
        assertFalse(w.kioskablage.stand.aktiv)
        assertTrue(w.pfad.kiosk.beendetMitNachweis)
        assertTrue(w.pfad.kiosk.austrittQuittieren())
    }

    @Test
    fun `Lock Task nicht freigegeben - alles zurueckgenommen, Zustand aus`() {
        val w = welt()
        w.kioskgeraet.vorbereitenScheitert = true
        assertInstanceOf(Ergebnis.Abgebrochen::class.java, w.ausfuehren(ein(KioskStrenge.STANDARD)))
        assertFalse(w.kioskablage.stand.aktiv)
        assertFalse(w.kioskgeraet.freigegeben)
        assertTrue(w.besitz.je[Besitzer.KIOSK].isNullOrEmpty())
    }

    @Test
    fun `Selbsttest, kein Device Owner, unlesbarer Zustand - kein Kiosk`() {
        val w = welt()
        w.selbsttestBestanden = false
        assertInstanceOf(Ergebnis.Verweigert::class.java, w.ausfuehren(ein(KioskStrenge.STANDARD)))
        w.selbsttestBestanden = true
        w.kioskgeraet.deviceOwner = false
        assertInstanceOf(Ergebnis.Verweigert::class.java, w.ausfuehren(ein(KioskStrenge.STANDARD)))
        w.kioskgeraet.deviceOwner = true
        w.kioskablage.lesenWirft = true
        assertInstanceOf(Ergebnis.Abgebrochen::class.java, w.ausfuehren(ein(KioskStrenge.STANDARD)))
        assertTrue(w.kioskgeraet.aufrufe.isEmpty())
    }

    @Test
    fun `Fortsetzen nach dem Neustart - mit Ausstieg fortgesetzt, ohne Ausstieg geloest (E-06)`() {
        val w = welt()
        w.ausfuehren(ein(KioskStrenge.STANDARD))
        w.kioskgeraet.freigeben()
        val f = w.pfad.kiosk.fortsetzen({ checkNotNull(w.fakten) }, "Neustart")
        assertEquals(Kioskfortsetzung.Fortgesetzt(KioskStrenge.STANDARD, emptyList()), f)
        assertTrue(w.kioskgeraet.freigegeben)
        w.fakten = w.fakten!!.copy(pinGesetzt = false, codesUebrig = 0, displaysperre = false)
        assertInstanceOf(Kioskfortsetzung.Geloest::class.java, w.pfad.kiosk.fortsetzen({ checkNotNull(w.fakten) }, "x"))
        assertFalse(w.kioskablage.stand.aktiv)
        assertFalse(w.kioskgeraet.freigegeben)
        assertEquals(Kioskfortsetzung.Aus, w.pfad.kiosk.fortsetzen({ checkNotNull(w.fakten) }, "x"))
    }

    @Test
    fun `K-01 Boot loest den Kiosk, wenn PIN unlesbar ist und nur Biometrie oder Displaysperre bleibt`() {
        val w = welt()
        w.ausfuehren(ein(KioskStrenge.STANDARD))
        assertTrue(w.kioskablage.stand.aktiv)
        w.fakten = w.fakten!!.copy(
            pinSpeicherLesbar = false, codesUebrig = 0, biometrieKlasse3 = true, displaysperre = true,
        )
        val f = w.pfad.kiosk.fortsetzen({ checkNotNull(w.fakten) }, "Neustart")
        assertInstanceOf(Kioskfortsetzung.Geloest::class.java, f)
        assertFalse(w.kioskablage.stand.aktiv)
        assertFalse(w.kioskgeraet.freigegeben)
    }

    @Test
    fun `K-01 Boot mit nur einem Code und unlesbarer PIN setzt fort (der Code ist ein echter Ausstieg)`() {
        val w = welt()
        w.ausfuehren(ein(KioskStrenge.STANDARD))
        w.fakten = w.fakten!!.copy(pinSpeicherLesbar = false, codesUebrig = 1, biometrieKlasse3 = false)
        val f = w.pfad.kiosk.fortsetzen({ checkNotNull(w.fakten) }, "Neustart")
        assertInstanceOf(Kioskfortsetzung.Fortgesetzt::class.java, f)
        assertTrue(w.kioskablage.stand.aktiv)
    }

    @Test
    fun `K-01 Einschalten mit PIN und Biometrie, aber ohne Codes - Rueckfrage, ohne Dialog verweigert`() {
        val w = welt()
        w.fakten = w.fakten!!.copy(codesUebrig = 0, biometrieKlasse3 = true)
        val r = w.ausfuehren(ein(KioskStrenge.STANDARD))
        assertTrue(r is Ergebnis.BrauchtBestaetigung && r.urteil.hat(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE)) { "$r" }
        val k = w.ausfuehren(ein(KioskStrenge.STANDARD, Herkunft.KACHEL)) as Ergebnis.Verweigert
        assertTrue(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE in k.codes)
        assertFalse(w.kioskablage.stand.aktiv)
        assertTrue(w.kioskgeraet.aufrufe.isEmpty())
    }

    @Test
    fun `K-03 Kiosk aus mit verwaistem Alias - der Boot-Abgleich raeumt auf`() {
        val w = welt()
        w.kioskgeraet.startbildschirm = true // das Beenden scheiterte beim Alias
        val f = w.pfad.kiosk.fortsetzen({ checkNotNull(w.fakten) }, "Neustart")
        assertEquals(Kioskfortsetzung.Aufgeraeumt(emptyList()), f)
        assertFalse(w.kioskgeraet.startbildschirm)
        assertEquals(listOf("startbildschirm false"), w.kioskgeraet.aufrufe)
        // Ein zweiter Lauf findet nichts mehr.
        assertEquals(Kioskfortsetzung.Aus, w.pfad.kiosk.fortsetzen({ checkNotNull(w.fakten) }, "x"))
        assertNull(w.pfad.kiosk.startbildschirmAufraeumen())
    }

    @Test
    fun `K-03 aktiver Kiosk oder unlesbarer Zustand - der Alias bleibt unangetastet`() {
        val w = welt()
        w.ausfuehren(ein(KioskStrenge.STANDARD))
        val vorher = w.kioskgeraet.aufrufe.toList()
        assertNull(w.pfad.kiosk.startbildschirmAufraeumen())
        assertTrue(w.kioskgeraet.startbildschirm)
        w.kioskablage.stand = Kioskstand()
        w.kioskablage.lesenWirft = true
        assertNull(w.pfad.kiosk.startbildschirmAufraeumen())
        assertEquals(vorher, w.kioskgeraet.aufrufe)
    }

    @Test
    fun `K-04 nur STRENG setzt die Zusatz-Restriktionen, alle ruecklesbar und mit Besitzliste zurueck`() {
        val standard = welt()
        standard.ausfuehren(ein(KioskStrenge.STANDARD))
        assertEquals(setOf("factory_reset", "safe_boot"), standard.besitz.je[Besitzer.KIOSK])
        assertTrue(standard.laufzeitgeraet.aktiv.isEmpty())

        val w = welt(notruf = true)
        val r = w.ausfuehren(ein(KioskStrenge.STRENG))
        assertTrue(r is Ergebnis.Ausgefuehrt && r.sollBestaetigt) { "$r" }
        assertEquals(
            setOf("factory_reset", "safe_boot", "add_user", "no_user_switch", "no_system_error_dialogs"),
            w.besitz.je[Besitzer.KIOSK],
        )
        assertEquals(true, w.geraet.ist(KatalogId("add_user")))
        assertEquals(setOf("no_user_switch", "no_system_error_dialogs"), w.laufzeitgeraet.aktiv)
        // Nicht dabei: nichts mit Aussperrgefahr (debugging, install_apps) und kein create_windows.
        assertEquals(false, w.geraet.ist(KatalogId("debugging")))
        assertFalse("no_create_windows" in Kiosk.ziele(KioskStrenge.STRENG))
        val a = Auftrag.Kiosk.beenden()
        w.ausfuehren(a, Freigabe(nachweis = w.nachweis(emptySet(), a)))
        assertTrue(w.laufzeitgeraet.aktiv.isEmpty())
        assertEquals(false, w.geraet.ist(KatalogId("add_user")))
        assertTrue(w.besitz.je[Besitzer.KIOSK].isNullOrEmpty())
    }

    @Test
    fun `K-04 eine Zusatz-Restriktion, die nicht wirkt, haelt den Kiosk an und wird gemeldet`() {
        val w = welt(notruf = true)
        w.laufzeitgeraet.schlaegtFehl = setOf("no_user_switch")
        val r = w.ausfuehren(ein(KioskStrenge.STRENG)) as Ergebnis.Ausgefuehrt
        assertFalse(r.sollBestaetigt) { "$r" }
        assertTrue(w.kioskablage.stand.aktiv) // Härtung ist kein Grund, den Kiosk abzubrechen
        // Beenden nimmt trotzdem alles Eigene zurück.
        w.laufzeitgeraet.schlaegtFehl = emptySet()
        val a = Auftrag.Kiosk.beenden()
        w.ausfuehren(a, Freigabe(nachweis = w.nachweis(emptySet(), a)))
        assertTrue(w.laufzeitgeraet.aktiv.isEmpty())
    }

    @Test
    fun `K-06 Wachhund eskaliert erst bei der zweiten Ausloesung im selben Boot und nur bei aktivem Kiosk`() {
        val boot = 7L
        var s = Kioskstand(aktiv = true)
        fun burst(t0: Long): Wachhund.Auswertung {
            var a = Wachhund.auswerten(s, boot, t0)
            s = s.copy(wachhundBoot = boot, wachhundLaufMs = a.marken, wachhundAusloesungen = a.ausloesungen)
            listOf(t0 + 1_000, t0 + 2_000).forEach { t ->
                a = Wachhund.auswerten(s, boot, t)
                s = s.copy(wachhundBoot = boot, wachhundLaufMs = a.marken, wachhundAusloesungen = a.ausloesungen)
            }
            return a
        }
        val erste = burst(0L)
        assertTrue(erste.ausgeloest)
        assertEquals(1, erste.ausloesungen)
        assertFalse(erste.eskaliert)
        val zweite = burst(100_000L)
        assertTrue(zweite.ausgeloest)
        assertEquals(2, zweite.ausloesungen)
        assertTrue(zweite.eskaliert)
        // Ein neuer Boot beginnt bei null; ohne aktiven Kiosk wird nie eskaliert.
        val neuerBoot = Wachhund.auswerten(s, boot + 1, 200_000L)
        assertEquals(0, neuerBoot.ausloesungen)
        assertFalse(neuerBoot.eskaliert)
        val aus = s.copy(aktiv = false, wachhundLaufMs = listOf(0L, 1_000L))
        val ohneKiosk = Wachhund.auswerten(aus, boot, 2_000L)
        assertTrue(ohneKiosk.ausgeloest)
        assertFalse(ohneKiosk.eskaliert)
        assertEquals(2, ohneKiosk.ausloesungen)
    }

    @Test
    fun `K-06 Absturzschleife loest den Kiosk kontrolliert - Zustand aus, Freigabe leer, kein Wiederanheften`() {
        val w = welt(geraetAn = setOf(KatalogId("factory_reset")), notruf = true)
        w.ausfuehren(ein(KioskStrenge.STRENG))
        assertTrue(w.kioskablage.stand.aktiv)
        val f = w.pfad.kiosk.absturzschleifeLoesen({ checkNotNull(w.fakten) }, "3 Prozessstarts, 2. Auslösung")
        assertInstanceOf(Kioskfortsetzung.Geloest::class.java, f)
        assertFalse(w.kioskablage.stand.aktiv)
        assertFalse(w.kioskgeraet.freigegeben)
        assertFalse(w.kioskgeraet.startbildschirm)
        assertTrue(w.besitz.je[Besitzer.KIOSK].isNullOrEmpty())
        assertEquals(true, w.geraet.ist(KatalogId("factory_reset"))) // gehörte dem Nutzer (PK-3)
        // Der folgende onLockTaskModeExiting heftet nicht wieder an.
        assertTrue(w.pfad.kiosk.austrittQuittieren())
        // Zweiter Aufruf: nichts mehr zu lösen.
        assertEquals(Kioskfortsetzung.Aus, w.pfad.kiosk.absturzschleifeLoesen({ checkNotNull(w.fakten) }, "x"))
    }

    @Test
    fun `U-B1 Startschleife - derselbe Notausgang, das Protokoll nennt die Art ehrlich`() {
        val w = welt(notruf = true)
        w.ausfuehren(ein(KioskStrenge.STANDARD))
        val grund = Startschleife.grund()
        val f = w.pfad.kiosk.absturzschleifeLoesen({ checkNotNull(w.fakten) }, grund, Kioskpfad.STARTSCHLEIFE)
        assertEquals(Kioskfortsetzung.Geloest(grund), f)
        assertFalse(w.kioskablage.stand.aktiv)
        assertFalse(w.kioskgeraet.freigegeben)
        assertFalse(w.kioskgeraet.startbildschirm)
        assertTrue(w.protokoll.zeilen.any { it.text == "Kiosk gelöst (Startschleife): $grund" })
        assertTrue(w.protokoll.zeilen.none { "Absturzschleife" in it.text })
        assertTrue(w.pfad.kiosk.austrittQuittieren())
        // Die Absturzschleife bleibt beim alten Wortlaut (Vorgabe der Art).
        val v = welt(notruf = true)
        v.ausfuehren(ein(KioskStrenge.STANDARD))
        v.pfad.kiosk.absturzschleifeLoesen({ checkNotNull(v.fakten) }, "x")
        assertTrue(v.protokoll.zeilen.any { it.text == "Kiosk gelöst (Absturzschleife): x" })
    }

    @Test
    fun `K-06 Absturzschleife bei unlesbarem Zustand loest nie, Schreibfehler setzt keine Austrittsmarke`() {
        val w = welt(notruf = true)
        w.ausfuehren(ein(KioskStrenge.STANDARD))
        w.kioskablage.lesenWirft = true
        assertInstanceOf(
            Kioskfortsetzung.Unlesbar::class.java,
            w.pfad.kiosk.absturzschleifeLoesen({ checkNotNull(w.fakten) }, "x"),
        )
        w.kioskablage.lesenWirft = false
        assertTrue(w.kioskablage.stand.aktiv)
        // Zustand nicht schreibbar: Freigabe weg, aber der Kiosk gilt weiter als aktiv ⇒ keine Marke (wie N8).
        w.kioskablage.schreibenScheitert = true
        w.pfad.kiosk.absturzschleifeLoesen({ checkNotNull(w.fakten) }, "x")
        assertFalse(w.pfad.kiosk.austrittQuittieren())
        assertTrue(w.kioskablage.stand.aktiv)
    }

    @Test
    fun `Austritt - aktiv ohne Pfad wieder anheften, regulaer nichts, unlesbar nie anheften`() {
        val aktiv = Result.success(Kioskstand(aktiv = true))
        assertEquals(Kiosk.Austritt.WIEDER_ANHEFTEN, Kiosk.nachAustritt(aktiv, beendet = false))
        assertEquals(Kiosk.Austritt.NICHTS, Kiosk.nachAustritt(aktiv, beendet = true))
        assertEquals(Kiosk.Austritt.NICHTS, Kiosk.nachAustritt(Result.success(Kioskstand()), beendet = false))
        val unlesbar = Result.failure<Kioskstand>(IllegalStateException())
        assertEquals(Kiosk.Austritt.UNLESBAR, Kiosk.nachAustritt(unlesbar, beendet = false))
    }

    @Test
    fun `Wachhund - 3 Prozessstarts in 60 s im selben Boot loesen aus, dann neu zaehlen`() {
        var s = Kioskstand()
        val boot = 7L
        listOf(0L, 20_000L).forEach { t ->
            val z = Wachhund.zaehlen(s, boot, t)
            assertFalse(z.ausgeloest)
            s = s.copy(wachhundBoot = boot, wachhundLaufMs = z.marken)
        }
        val z = Wachhund.zaehlen(s, boot, 59_000L)
        assertTrue(z.ausgeloest)
        assertTrue(z.marken.isEmpty())
        // Außerhalb des Fensters oder in einem anderen Boot zählt die alte Marke nicht.
        assertFalse(Wachhund.zaehlen(s, boot, 81_000L).ausgeloest)
        assertFalse(Wachhund.zaehlen(s, boot + 1, 30_000L).ausgeloest)
    }

    @Test
    fun `Notruf-Bestaetigung gilt nur unter derselben Android-Version`() {
        val s = Kioskstand(notrufSdk = 15, notrufWandMs = 1L)
        assertTrue(s.notrufBestaetigt(15))
        assertFalse(s.notrufBestaetigt(16))
        assertFalse(Kioskstand().notrufBestaetigt(15))
    }

    // --- Eigenschaften (Plan §6.1, je 2 000 Fälle, fester Startwert) ---

    /**
     * PK-1: Der Kiosk endet nie ohne gültigen frischen Nachweis – egal welche Herkunft, Strenge oder Freigabe – und
     * (E-89) nie mit einem Nachweis aus Biometrie: nur PIN oder Wiederherstellungscode.
     */
    @Test
    fun `PK-1 Kiosk-Ausstieg nie ohne Nachweis und nie mit Biometrie`() = Eigenschaft.fuerAlle(
        Arb.enum<Herkunft>(),
        Arb.enum<NachweisArt>(),
        Arb.enum<KioskStrenge>(),
        Arb.enum<Nachweisquelle>(),
    ) { h, n, s, q ->
        val w = welt(notruf = true)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(ein(s)))
        val a = Auftrag.Kiosk(false, s, h)
        val nachweis = w.nachweis(n, q)
        val r = w.ausfuehren(a, PfadWelt.allesBestaetigt(nachweis))
        // Der Kiosk braucht keinen ID-Umfang: auch ein Nachweis mit leerem Umfang (ZU_KLEIN) ist gültig.
        val gueltig = h == Herkunft.OBERFLAECHE && n in setOf(NachweisArt.GUELTIG, NachweisArt.ZU_KLEIN) &&
            q != Nachweisquelle.BIOMETRIE
        if (h == Herkunft.OBERFLAECHE && nachweis != null && q == Nachweisquelle.BIOMETRIE) {
            assertEquals(Kioskpfad.QUELLE_UNZULAESSIG, r) { "$n $s: $r" }
            assertTrue(r is Ergebnis.Verweigert && r.codes.isEmpty())
        }
        if (!gueltig) {
            assertFalse(r is Ergebnis.Ausgefuehrt) { "$h $n $s $q: $r" }
            assertTrue(w.kioskablage.stand.aktiv)
            assertTrue(w.kioskgeraet.freigegeben)
            assertFalse(w.pfad.kiosk.beendetMitNachweis)
        } else {
            assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, r)
            assertFalse(w.kioskablage.stand.aktiv)
        }
    }

    /**
     * PK-2: `KIOSK_EIN` ist nur bei SIM-Entnahme und Offline erlaubt (E-12); als Reaktion nur STRENG (E-33) und ohne
     * bestätigten Notruf immer verweigert (L2C ohne Dialog, fail-closed).
     */
    @Test
    fun `PK-2 KIOSK_EIN nur SIM-Offline, nur STRENG, ohne Notruf verweigert`() {
        val erlaubt = Ereignisart.entries.filter { Aktion.KIOSK_EIN in Reaktionstabelle.erlaubt(it) }.toSet()
        assertEquals(setOf(Ereignisart.SIM_ENTNOMMEN_GESPERRT, Ereignisart.OFFLINE_SEIT), erlaubt)
        Eigenschaft.fuerAlle(Arb.enum<KioskStrenge>(), Arb.boolean()) { s, notruf ->
            val w = welt(notruf = notruf)
            val r = w.ausfuehren(ein(s, Herkunft.REAKTION))
            val darf = s == KioskStrenge.STRENG && notruf
            assertEquals(darf, r is Ergebnis.Ausgefuehrt) { "$s notruf=$notruf: $r" }
            if (!darf) assertTrue(w.kioskgeraet.aufrufe.isEmpty())
            if (s == KioskStrenge.STRENG && !notruf) {
                assertTrue(Pruefcode.L2C_NOTRUF_UNBESTAETIGT in (r as Ergebnis.Verweigert).codes)
            }
        }
    }

    /**
     * PK-3: Beim Beenden nimmt der Kiosk nur seine eigene Besitzliste zurück – was vorher galt (Nutzer/Soll), bleibt
     * gesetzt; der Soll ändert sich nie.
     */
    @Test
    fun `PK-3 Kiosk-Restriktionen nur Eigenes zurueck`() = Eigenschaft.fuerAlle(
        Arb.boolean(),
        Arb.boolean(),
        Arb.enum<KioskStrenge>(),
    ) { frVorher, sbVorher, s ->
        val vorher = listOfNotNull(
            KatalogId("factory_reset").takeIf { frVorher },
            KatalogId("safe_boot").takeIf { sbVorher },
        ).toSet()
        val w = welt(geraetAn = vorher, notruf = true)
        w.ausfuehren(ein(s))
        val vorherNamen = vorher.map { it.wert }.toSet()
        // K-04: je Strenge die Basis plus (nur STRENG) die Zusatz-Restriktionen; nur was nicht schon galt, ist eigen.
        assertEquals(Kiosk.ziele(s) - vorherNamen, w.besitz.je[Besitzer.KIOSK].orEmpty())
        val a = Auftrag.Kiosk.beenden()
        w.ausfuehren(a, Freigabe(nachweis = w.nachweis(emptySet(), a)))
        Kiosk.RESTRIKTIONEN.forEach { id -> assertEquals(id in vorher, w.geraet.ist(id)) { "$id vorher=$vorher" } }
        Kiosk.ZUSATZ_STRENG.forEach { z -> assertFalse(z in w.laufzeitgeraet.aktiv) { "$z nach dem Beenden" } }
        assertEquals(false, w.geraet.ist(KatalogId("add_user")))
        assertEquals(Soll.LEER, w.speicher.soll)
    }

    /** PK-4: Ein Fremd-App-Kiosk wird immer verweigert (E-12, L2D) – jede Herkunft, Strenge und Freigabe. */
    @Test
    fun `PK-4 Fremd-App-Kiosk immer verweigert (L2D)`() = Eigenschaft.fuerAlle(
        Arb.string(1, 30),
        Arb.enum<Herkunft>(),
        Arb.int(0, 2).orNull(),
    ) { paket, h, _ ->
        val w = welt(notruf = true)
        val a = Auftrag.Kiosk(true, KioskStrenge.STANDARD, h, paket)
        val r = w.ausfuehren(a, PfadWelt.allesBestaetigt(w.nachweis()))
        assertFalse(r is Ergebnis.Ausgefuehrt) { "$h $paket: $r" }
        assertFalse(w.kioskablage.stand.aktiv)
        assertTrue(w.kioskgeraet.aufrufe.isEmpty())
        if (h in setOf(Herkunft.OBERFLAECHE, Herkunft.KACHEL)) {
            assertTrue(Pruefcode.L2D_FREMD_APP in (r as Ergebnis.Verweigert).codes)
        }
    }

    /**
     * E-91: Der Kiosk-Ausstieg ist die **einzige** Ausnahme zu E-29 – bei nicht schreibbarem Protokoll endet der Kiosk
     * mit gültigem Nachweis trotzdem (Teilabbruch „Protokoll“); jeder Richtlinien-Auftrag (beliebiger Fall) und der
     * Kiosk-Start bleiben ohne Wirkung.
     */
    @Test
    fun `E-91 Kiosk-Ausstieg einzige Ausnahme zu E-29`() {
        val w = welt(notruf = true)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(ein(KioskStrenge.STANDARD)))
        w.protokoll.fehlerAb = 1
        val a = Auftrag.Kiosk.beenden()
        val r = w.ausfuehren(a, Freigabe(nachweis = w.nachweis(emptySet(), a))) as Ergebnis.Ausgefuehrt
        assertTrue(r.abbruch.orEmpty().contains("Protokoll")) { r.toString() }
        assertFalse(w.kioskablage.stand.aktiv)
        assertFalse(w.kioskgeraet.freigegeben)
        // Kiosk-Start ohne Protokoll: nichts angefasst.
        val vorher = w.kioskgeraet.aufrufe.size
        assertInstanceOf(Ergebnis.Abgebrochen::class.java, w.ausfuehren(ein(KioskStrenge.STANDARD)))
        assertEquals(vorher, w.kioskgeraet.aufrufe.size)
        assertFalse(w.kioskablage.stand.aktiv)
        // Jeder Richtlinien-Auftrag ohne Protokoll: weder Gerät noch Soll.
        Eigenschaft.fuerAlle(PfadArbs.fall, durchlaeufe = 500) { f ->
            val (p, freigabe) = PfadWelt.aus(f)
            p.protokoll.fehlerAb = 1
            p.ausfuehren(f.auftrag, freigabe)
            assertTrue(p.geraet.aufrufe.isEmpty()) { "${f.auftrag}: ${p.geraet.aufrufe}" }
            assertTrue(p.speicher.geschrieben.isEmpty()) { "${f.auftrag}" }
        }
    }
}
