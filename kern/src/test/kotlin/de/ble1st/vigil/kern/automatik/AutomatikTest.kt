package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.reaktion.Neustartentscheidung
import de.ble1st.vigil.kern.reaktion.ReaktionsWelt
import de.ble1st.vigil.kern.waechter.pruefwert
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.orNull
import io.kotest.property.arbitrary.subsequence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Automaten #25–#31 (M5 Dl. 1): reine Zustandsautomaten, Laufzeitpfad und Eigenschaften PA-U1/D1/N1/I1/F1. */
class AutomatikTest {
    private val usbId = Sperrautomaten.USB_FILE_TRANSFER
    private val sollIds = listOf(
        Sperrautomaten.USB_AUTOSPERRE_ID, Sperrautomaten.DIEBSTAHL_ID, usbId, KatalogId("location_enforce"),
        Inaktivitaet.ID, TaeglicherNeustart.ID,
    )

    /** Pfad + Automaten; das Gerät hält Katalog-IDs (FakeGeraet) und Restriktionen ohne ID (FakeLaufzeitgeraet). */
    private class Welt(soll: Set<KatalogId>, geraetAn: Set<KatalogId>, restriktionen: Set<String>) {
        val p = PfadWelt(Soll.LEER.copy(ids = soll.toSortedSet()), geraetAn, fakten = Beispiele.fakten(geraetAn))
        var gesperrt: Boolean? = false

        init {
            p.laufzeitgeraet.aktiv += restriktionen
        }

        fun lage(): Automatiklage = Automatiklage(
            soll = p.speicher.soll.ids,
            gesperrt = gesperrt,
            afu = true,
            anruf = false,
            laufMs = p.uhr.lauf,
            wandMs = p.uhr.wand,
            boot = 1L,
            besitz = p.besitz.je.toMap(),
        )

        /** Ein Eingang durch beide Sperr-Automaten und den Pfad. */
        fun auf(e: Eingang): List<Ergebnis> =
            (Sperrautomaten.USB.auf(e, lage()) + Sperrautomaten.DIEBSTAHL.auf(e, lage()))
                .filterIsInstance<Automatikbefehl.Laufzeit>().map { b -> p.ausfuehren(b.auftrag) }
    }

    private val eingaenge = Arb.list(
        Arb.element(Eingang.BildschirmAus, Eingang.Entsperrt, Eingang.BildschirmAn, Eingang.Boot),
        1..8,
    )

    /**
     * **PA-U1** „UsbAutoSperre lockert nur Besitzliste“ (und PA-D1 für die Diebstahl-Sperre): beliebiger Soll,
     * beliebig vorgesetzte Restriktionen, beliebige Folgen aus Bildschirm aus/an, Entsperren, Boot – nie wird ein
     * Ziel abgeschaltet, das nicht in der eigenen Besitzliste stand; der Soll ändert sich nie; eine ID im Soll wird
     * nie abgeschaltet; Vorgesetztes bleibt; gesetzt wird nie eine ID, die im Soll steht.
     */
    @Test
    fun `PA-U1 und PA-D1 Sperr-Automaten lockern nur Eigenes, Soll bleibt`() = fuerAlle(
        Arb.subsequence(sollIds),
        Arb.subsequence(Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN.toList()),
        eingaenge,
        durchlaeufe = 600,
    ) { soll, vorher, folge ->
        val w = Welt(soll.toSet(), soll.toSet(), vorher.toSet())
        val sollVorher = w.p.speicher.soll
        folge.forEach { e ->
            w.gesperrt = e != Eingang.Entsperrt && e != Eingang.BildschirmAn
            val besitzVorher = w.p.besitz.je.toMap()
            val geraetVorher = w.p.geraet.aufrufe.size
            val restVorher = w.p.laufzeitgeraet.aufrufe.size
            w.auf(e)
            val eigene = besitzVorher.values.flatten().toSet()
            w.p.geraet.aufrufe.drop(geraetVorher).filter { !it.second }.forEach { (id, _) ->
                assertTrue(id.wert in eigene) { "$id ohne Besitz abgeschaltet" }
                assertFalse(id in soll) { "$id im Soll abgeschaltet" }
            }
            w.p.laufzeitgeraet.aufrufe.drop(restVorher).filter { !it.second }.forEach { (r, _) ->
                assertTrue(r in eigene) { "$r ohne Besitz zurückgenommen" }
            }
            w.p.geraet.aufrufe.drop(geraetVorher).filter { it.second }.forEach { (id, _) ->
                assertFalse(id in soll) { "$id im Soll trotzdem gesetzt (gehört dem Soll)" }
            }
        }
        assertEquals(sollVorher, w.p.speicher.soll)
        assertTrue(w.p.laufzeitgeraet.aktiv.containsAll(vorher)) { "vorgesetzte Restriktion verloren" }
        // PA-D1: nach dem Entsperren ist jede Besitzliste leer und alles Eigene zurückgenommen.
        w.gesperrt = false
        w.auf(Eingang.Entsperrt)
        assertTrue(w.p.besitz.je.isEmpty()) { "Besitz nach ENTSPERRT: ${w.p.besitz.je}" }
        assertEquals(vorher.toSortedSet(), w.p.laufzeitgeraet.aktiv.toSortedSet())
    }

    /** V-6: Display aus ohne Sperre setzt nicht sofort, sondern prüft nach kurzer Wartezeit erneut. */
    @Test
    fun `V-6 Diebstahl-Sperre setzt bei Display aus nur bei Sperre, sonst nach kurzer Pruefung`() {
        val soll = setOf(Sperrautomaten.DIEBSTAHL_ID)
        val l = Welt(soll, emptySet(), emptySet()).lage()
        fun auf(e: Eingang, gesperrt: Boolean?) = Sperrautomaten.DIEBSTAHL.auf(e, l.copy(gesperrt = gesperrt))
        assertTrue(auf(Eingang.BildschirmAus, true).single() is Automatikbefehl.Laufzeit)
        // Unlesbar: fail-closed sofort.
        assertTrue(auf(Eingang.BildschirmAus, null).single() is Automatikbefehl.Laufzeit)
        // Noch nicht gesperrt: erst warten, dann prüfen.
        val warten = auf(Eingang.BildschirmAus, false).single() as Automatikbefehl.Warten
        assertEquals(Eingang.SperrePruefen, warten.dann)
        assertEquals(Sperrautomat.KEYGUARD_WARTEN_MS, warten.ms)
        assertTrue(auf(Eingang.SperrePruefen, false).isEmpty())
        assertTrue(auf(Eingang.SperrePruefen, null).isEmpty())
        assertTrue(auf(Eingang.SperrePruefen, true).single() is Automatikbefehl.Laufzeit)
        // Die USB-Auto-Sperre bleibt sofort wirksam (keine Hotspot-Nebenwirkung) und kennt die Nachprüfung nicht.
        val usbLage = l.copy(gesperrt = false, soll = setOf(Sperrautomaten.USB_AUTOSPERRE_ID))
        assertTrue(Sperrautomaten.USB.auf(Eingang.BildschirmAus, usbLage).single() is Automatikbefehl.Laufzeit)
        assertTrue(Sperrautomaten.USB.auf(Eingang.SperrePruefen, l.copy(gesperrt = true)).isEmpty())
        // Ohne Richtlinie wird nicht einmal gewartet.
        assertTrue(Sperrautomaten.DIEBSTAHL.auf(Eingang.BildschirmAus, l.copy(soll = emptySet(), gesperrt = false))
            .isEmpty())
    }

    /** F-06: Boot mit unlesbarem Sperrzustand ist fail-closed „gesperrt“; entsperrt nimmt Eigenes zurück. */
    @Test
    fun `F-06 Boot setzt auch bei unlesbarem Sperrzustand`() {
        val l = Welt(setOf(Sperrautomaten.DIEBSTAHL_ID), emptySet(), emptySet()).lage()
        val setzen = Sperrautomaten.DIEBSTAHL.auf(Eingang.Boot, l.copy(gesperrt = null)).single()
        assertTrue((setzen as Automatikbefehl.Laufzeit).auftrag.an)
        assertTrue(Sperrautomaten.DIEBSTAHL.auf(Eingang.Boot, l.copy(gesperrt = false)).isEmpty())
        // N-2: lesbar „gesperrt“ beim Boot ⇒ erst die Keyguard-Nachprüfung, dann (noch gesperrt) setzen.
        val warten = Sperrautomaten.DIEBSTAHL.auf(Eingang.Boot, l.copy(gesperrt = true)).single()
        assertTrue(warten is Automatikbefehl.Warten && warten.dann == Eingang.SperrePruefen)
        val nach = Sperrautomaten.DIEBSTAHL.auf(Eingang.SperrePruefen, l.copy(gesperrt = true)).single()
        assertTrue((nach as Automatikbefehl.Laufzeit).auftrag.an)
        assertTrue(Sperrautomaten.DIEBSTAHL.auf(Eingang.SperrePruefen, l.copy(gesperrt = false)).isEmpty())
        // Ohne Keyguard-Nachprüfung (USB) setzt der Boot bei „gesperrt“ sofort.
        val usb = Welt(setOf(Sperrautomaten.USB_AUTOSPERRE_ID), emptySet(), emptySet()).lage()
        assertTrue(Sperrautomaten.USB.auf(Eingang.Boot, usb.copy(gesperrt = true)).single() is Automatikbefehl.Laufzeit)
    }

    /** V-2: Mit „Hotspot bei Sperre behalten“ fehlt `no_config_tethering` in den Zielen. */
    @Test
    fun `V-2 Hotspot-Option nimmt no_config_tethering aus der Diebstahl-Sperre`() {
        val soll = setOf(Sperrautomaten.DIEBSTAHL_ID)
        val l = Welt(soll, emptySet(), emptySet()).lage().copy(gesperrt = true)
        fun ziele(werte: Einstellwerte) = (Sperrautomaten.DIEBSTAHL.auf(Eingang.BildschirmAus, l.copy(werte = werte))
            .single() as Automatikbefehl.Laufzeit).auftrag.ziele
        assertTrue(Sperrautomaten.TETHERING in ziele(Einstellwerte()))
        val mit = ziele(Einstellwerte(hotspotBeiSperre = true))
        assertFalse(Sperrautomaten.TETHERING in mit)
        assertTrue(mit.containsAll(Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN - Sperrautomaten.TETHERING))
    }

    @Test
    fun `Laufzeitpfad verweigert REAKTION-Lockerung fremder Ziele ohne Pruefcode`() {
        val w = Welt(setOf(usbId), setOf(usbId), setOf("no_config_wifi"))
        val r = w.p.ausfuehren(Auftrag.Laufzeit(Besitzer.USB_AUTOSPERRE, setOf(usbId.wert), an = false))
        assertTrue(r is Ergebnis.Verweigert && r.codes.isEmpty()) { "$r" }
        val d = w.p.ausfuehren(Auftrag.Laufzeit(Besitzer.DIEBSTAHL_SPERRE, setOf("no_config_wifi"), an = false))
        assertTrue(d is Ergebnis.Verweigert) { "$d" }
        assertTrue(w.p.geraet.aufrufe.isEmpty() && w.p.laufzeitgeraet.aufrufe.isEmpty())
        assertTrue(w.p.protokoll.zeilen.all { it.art == Zeilenart.VORGANG && it.ergebnis == "VERWEIGERT" })
    }

    @Test
    fun `Diebstahl-Sperre setzt Besitz vor der Wirkung, Erfolg ohne Protokollzeile`() {
        val w = Welt(setOf(Sperrautomaten.DIEBSTAHL_ID), emptySet(), setOf("no_config_tethering"))
        w.gesperrt = true
        w.auf(Eingang.BildschirmAus)
        assertEquals(
            Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN - "no_config_tethering",
            w.p.besitz.je[Besitzer.DIEBSTAHL_SPERRE],
        )
        assertTrue(w.p.protokoll.zeilen.isEmpty())
        // Besitzliste nicht schreibbar ⇒ nichts gesetzt.
        val v = Welt(setOf(Sperrautomaten.DIEBSTAHL_ID), emptySet(), emptySet())
        v.gesperrt = true
        v.p.besitz.schreibenScheitert = true
        v.auf(Eingang.BildschirmAus)
        assertTrue(v.p.laufzeitgeraet.aktiv.isEmpty())
        assertEquals("ABGEBROCHEN", v.p.protokoll.zeilen.single().ergebnis)
    }

    /**
     * **E-78** zur Laufzeit: Die Option „Datenleitung kappen“ wurde mit Wort + PIN eingeschaltet – die USB-Auto-Sperre
     * setzt `usb_data_signaling` daher ohne Rückfrage, nur fail-closed (unlesbare Fakten ⇒ keine Wirkung). Jeder andere
     * Besitzer bleibt bei „Rückfrage = Verweigerung“.
     */
    @Test
    fun `E-78 USB-Datenleitung zur Laufzeit nur fail-closed, andere Besitzer weiter verweigert`() {
        val ziele = setOf(usbId.wert, Sperrautomaten.USB_DATENLEITUNG.wert)
        val w = Welt(setOf(Sperrautomaten.USB_AUTOSPERRE_ID), emptySet(), emptySet())
        val r = w.p.ausfuehren(Auftrag.Laufzeit(Besitzer.USB_AUTOSPERRE, ziele, an = true))
        assertTrue(r is Ergebnis.Ausgefuehrt && r.abbruch == null) { "$r" }
        assertEquals(true, w.p.geraet.zustand[Sperrautomaten.USB_DATENLEITUNG])
        assertEquals(ziele, w.p.besitz.je[Besitzer.USB_AUTOSPERRE])
        val fremd = Welt(setOf(Sperrautomaten.DIEBSTAHL_ID), emptySet(), emptySet())
        val d = fremd.p.ausfuehren(
            Auftrag.Laufzeit(Besitzer.DIEBSTAHL_SPERRE, setOf(Sperrautomaten.USB_DATENLEITUNG.wert), an = true),
        )
        assertTrue(d is Ergebnis.Verweigert && Pruefcode.L1_ADB_BESTAETIGEN in d.codes) { "$d" }
        val blind = Welt(setOf(Sperrautomaten.USB_AUTOSPERRE_ID), emptySet(), emptySet()).also { it.p.fakten = null }
        val u = blind.p.ausfuehren(Auftrag.Laufzeit(Besitzer.USB_AUTOSPERRE, ziele, an = true))
        assertTrue(u is Ergebnis.Verweigert && Pruefcode.FAKTEN_UNLESBAR in u.codes) { "$u" }
        assertTrue(blind.p.geraet.zustand[Sperrautomaten.USB_DATENLEITUNG] != true)
    }

    @Test
    fun `USB-Hardware-Variante nur mit Einstellung, abschaltbar und ohne vertrautes Zubehoer`() {
        val basis = Welt(setOf(Sperrautomaten.USB_AUTOSPERRE_ID), emptySet(), emptySet()).lage()
        fun ziele(l: Automatiklage) =
            (Sperrautomaten.USB.auf(Eingang.BildschirmAus, l).single() as Automatikbefehl.Laufzeit).auftrag.ziele
        assertEquals(setOf(usbId.wert), ziele(basis))
        val hw = basis.copy(werte = basis.werte.copy(usbHardware = true), usbAbschaltbar = true)
        assertEquals(setOf(usbId.wert, Sperrautomaten.USB_DATENLEITUNG.wert), ziele(hw))
        assertEquals(setOf(usbId.wert), ziele(hw.copy(usbAbschaltbar = false)))
        val auto = Zubehoer("Hersteller|Radio", "Radio", vertraut = true)
        assertEquals(setOf(usbId.wert), ziele(hw.copy(zubehoer = listOf(auto), verbunden = listOf(auto.schluessel))))
    }

    /**
     * **PA-N1** „NEUSTART_BFU ≤ 1/10 min, nie bei Anruf, nie in BFU“: beliebige Folgen von Automatik-Neustarts mit
     * zufälligem Abstand, Anruf und AFU – zwischen zwei ausgelösten Neustarts liegen ≥ 10 min, keiner bei Anruf
     * (oder unlesbar) und keiner im BFU-Zustand; jeder ausgelöste hat vorher einen Merker mit Anlass.
     */
    @Test
    fun `PA-N1 Automatik-Neustart hoechstens 1 je 10 min, nie bei Anruf, nie BFU`() = fuerAlle(
        Arb.list(Arb.bind(Arb.long(0L..900_000L), Arb.boolean().orNull(0.2), Arb.boolean(), ::Triple), 1..12),
        durchlaeufe = 600,
    ) { schritte ->
        val w = ReaktionsWelt()
        var letzter: Long? = null
        schritte.forEach { (abstand, anruf, afu) ->
            w.pfad.uhr.weiter(abstand)
            w.zustand.anruf = anruf
            w.zustand.afu = afu
            val vorher = w.laufzeit.aufrufe.size
            val n = w.reaktionen.automatikNeustart("Test")
            val ausgeloest = w.laufzeit.aufrufe.size > vorher
            assertEquals(n == Neustartentscheidung.NEUSTART, ausgeloest)
            if (ausgeloest) {
                assertTrue(anruf == false && afu) { "Neustart bei Anruf=$anruf afu=$afu" }
                letzter?.let { assertTrue(w.pfad.uhr.lauf - it >= 600_000L) { "zwei Neustarts < 10 min" } }
                letzter = w.pfad.uhr.lauf
                assertEquals("Test", w.merker.marke?.anlass)
            }
        }
    }

    /**
     * **PA-I1** „Inaktivitäts-Alarm wird bei jedem ENTSPERRT neu geplant, feuert nur bei gesperrt“: beliebige Lagen –
     * ENTSPERRT plant mit `inactivity_reboot` im Soll immer jetzt + Frist (ELAPSED); ein fälliger Alarm löst nur bei
     * gesperrtem Gerät, AFU und ohne Anruf einen Neustart aus, sonst wird neu geplant bzw. ein Folgeversuch.
     */
    @Test
    fun `PA-I1 Inaktivitaet plant bei Entsperren, Neustart nur gesperrt`() = fuerAlle(
        Arb.boolean().orNull(0.2),
        Arb.boolean(),
        Arb.boolean().orNull(0.2),
        durchlaeufe = 600,
    ) { gesperrt, afu, anruf ->
        val l = Automatiklage(setOf(Inaktivitaet.ID), gesperrt, afu, anruf, 5_000_000L, Beispiele.JETZT, 1L)
        val e = Inaktivitaet.auf(Eingang.Entsperrt, l)
        assertEquals(
            listOf(Termin(Alarmart.INAKTIVITAET, l.laufMs + Inaktivitaet.fristMs(l), 1L)),
            e.filterIsInstance<Automatikbefehl.Planen>().map { it.termin },
        )
        val a = Inaktivitaet.auf(Eingang.Alarm(Alarmart.INAKTIVITAET), l)
        val neustart = a.any { it is Automatikbefehl.Neustart }
        assertEquals(gesperrt == true && afu && anruf == false, neustart)
        assertTrue(a.any { it is Automatikbefehl.Planen }) { "nach dem Alarm immer ein Termin" }
        // ohne Richtlinie: nichts geplant
        assertTrue(Inaktivitaet.auf(Eingang.Entsperrt, l.copy(soll = emptySet())).none { it is Automatikbefehl.Planen })
    }

    @Test
    fun `Inaktivitaet - Anruf ergibt hoechstens drei Folgeversuche in 5 min`() {
        var l = Automatiklage(setOf(Inaktivitaet.ID), true, true, true, 10_000_000L, Beispiele.JETZT, 1L)
        repeat(Inaktivitaet.MAX_VERSUCHE) { i ->
            val p = Inaktivitaet.auf(Eingang.Alarm(Alarmart.INAKTIVITAET), l)
                .filterIsInstance<Automatikbefehl.Planen>().single().termin
            assertEquals(i + 1, p.versuche)
            assertEquals(l.laufMs + Inaktivitaet.FOLGE_MS, p.zeitpunktMs)
            l = l.copy(laufMs = p.zeitpunktMs, termine = mapOf(Alarmart.INAKTIVITAET to p))
        }
        val danach = Inaktivitaet.auf(Eingang.Alarm(Alarmart.INAKTIVITAET), l)
            .filterIsInstance<Automatikbefehl.Planen>().single().termin
        assertEquals(0, danach.versuche)
        assertEquals(l.laufMs + Inaktivitaet.fristMs(l), danach.zeitpunktMs)
    }

    /**
     * **PA-F1/W-01** „USB_BEI_SPERRE immer, vertrautes AOA nur HINWEIS; PC nie vertraut“: beliebige Zubehör-Listen
     * (AOA und OTG, vertraut oder nicht) und verbundene Schlüssel – das Ereignis kommt immer (die Reaktion wird nie
     * ausgehebelt, die Kennung ist host-gesendet), seine Stufe ist genau dann HINWEIS, wenn ein vertrautes **AOA**-
     * Zubehör verbunden ist; ein vertrautes OTG-Gerät (`vendor:product`) oder ein PC (keine Kennung) senkt sie nie.
     */
    @Test
    fun `PA-F1 vertrautes AOA senkt nur die Stufe, PC und OTG nie`() = fuerAlle(
        Arb.subsequence(ZUBEHOER),
        Arb.subsequence(ZUBEHOER.map { it.schluessel } + "pc-ohne-kennung"),
        durchlaeufe = 600,
    ) { liste, verbunden ->
        val l = Automatiklage(emptySet(), true, true, false, 1L, 1L, 1L, zubehoer = liste, verbunden = verbunden)
        val ereignis = UsbForensik.pruefen(l).filterIsInstance<Automatikbefehl.Ereignis>().single()
        assertEquals(Ereignisart.USB_BEI_SPERRE, ereignis.art)
        val vertrautAoa = liste.any { it.vertraut && it.istAoa && it.schluessel in verbunden }
        assertEquals(if (vertrautAoa) Meldestufe.HINWEIS else Meldestufe.GEFAHR, ereignis.stufe)
    }

    @Test
    fun `Forensik - nur Flanke bei gesperrt, 3 s Wartezeit, Anfangswert nur Grundlinie, Merken nur entsperrt`() {
        val l = Automatiklage(emptySet(), true, true, false, 100_000L, 1L, 1L)
        var s = Forensikstand()
        val (s1, b1) = UsbForensik.auf(Eingang.UsbZustand(daten = true, zubehoerModus = false, anfang = true), l, s)
        assertTrue(b1.isEmpty())
        val (s2, _) = UsbForensik.auf(Eingang.UsbZustand(false, false, false), l, s1)
        val (s3, b3) = UsbForensik.auf(Eingang.UsbZustand(true, false, false), l, s2)
        assertEquals(listOf(Automatikbefehl.Warten(Automat.USB_FORENSIK, 3_000L, Eingang.UsbPruefen)), b3)
        s = s3
        // innerhalb 30 s: entprellt
        val (s4, b4) = UsbForensik.auf(Eingang.UsbZustand(false, false, false), l, s)
        val (_, b5) = UsbForensik.auf(Eingang.UsbZustand(true, false, false), l.copy(laufMs = 110_000L), s4)
        assertTrue(b5.isEmpty())
        assertTrue(b4.isEmpty())
        // entsperrt: keine Bewertung; Zubehör wird gemerkt
        val (_, b6) = UsbForensik.auf(Eingang.UsbZustand(true, false, false), l.copy(gesperrt = false), s2)
        assertTrue(b6.isEmpty())
        val z = Zubehoer("1:2", "Stick")
        assertEquals(1, UsbForensik.auf(Eingang.UsbAngesteckt(z), l.copy(gesperrt = false), s).second.size)
        assertTrue(UsbForensik.auf(Eingang.UsbAngesteckt(z), l, s).second.isEmpty())
    }

    @Test
    fun `Forensik-Ereignis nennt vertrautes Zubehoer nur als Pruefwert (E-107)`() {
        val l = Automatiklage(
            emptySet(), true, true, false, 1L, 1L, 1L,
            zubehoer = listOf(Zubehoer("Vigil|Radio", "Vigil Testradio", vertraut = true)),
            verbunden = listOf("Vigil|Radio"),
        )
        val e = UsbForensik.pruefen(l).filterIsInstance<Automatikbefehl.Ereignis>().single()
        assertEquals(Meldestufe.HINWEIS, e.stufe)
        val zeile = e.nutzlast.getValue(DETAIL)
        assertTrue(zeile.contains(pruefwert("Vigil Testradio")))
        assertFalse(zeile.contains("Vigil Testradio"))
    }

    @Test
    fun `Taeglicher Neustart - nur gesperrt AFU ohne Anruf, immer naechster Tag`() {
        val l = Automatiklage(
            setOf(TaeglicherNeustart.ID), true, true, false, 1L, 1_000L, 1L, naechsterTaeglich = 9_000L,
        )
        val ok = TaeglicherNeustart.auf(Eingang.Alarm(Alarmart.TAEGLICHER_NEUSTART), l)
        assertTrue(ok.any { it is Automatikbefehl.Neustart })
        assertEquals(9_000L, ok.filterIsInstance<Automatikbefehl.Planen>().single().termin.zeitpunktMs)
        val offen = TaeglicherNeustart.auf(Eingang.Alarm(Alarmart.TAEGLICHER_NEUSTART), l.copy(gesperrt = false))
        assertTrue(offen.none { it is Automatikbefehl.Neustart })
        assertTrue(offen.any { it is Automatikbefehl.Zeile && it.text.contains("nicht gesperrt") })
        assertEquals("04:00", TaeglicherNeustart.uhrzeit(240))
    }

    @Test
    fun `E-79 Taeglicher Neustart - 15 min verschoben, hoechstens 8-mal, dann naechster Tag`() {
        val l = Automatiklage(
            setOf(TaeglicherNeustart.ID), false, true, false, 1L, 100_000L, 1L, naechsterTaeglich = 86_400_000L,
        )
        val a = Alarmart.TAEGLICHER_NEUSTART
        val erst = TaeglicherNeustart.auf(Eingang.Alarm(a), l)
        val p = erst.filterIsInstance<Automatikbefehl.Planen>().single().termin
        assertEquals(100_000L + TaeglicherNeustart.VERSCHIEBUNG_MS, p.zeitpunktMs)
        assertEquals(1, p.versuche)
        val zeile = erst.filterIsInstance<Automatikbefehl.Zeile>().single().text
        assertTrue(zeile.contains("verschoben") && zeile.contains("1/8")) { zeile }
        // Anruf und BFU verschieben ebenso.
        val anruf = TaeglicherNeustart.auf(Eingang.Alarm(a), l.copy(gesperrt = true, anruf = true))
        assertEquals(1, anruf.filterIsInstance<Automatikbefehl.Planen>().single().termin.versuche)
        val bfu = TaeglicherNeustart.auf(Eingang.Alarm(a), l.copy(gesperrt = true, afu = false))
        assertTrue(bfu.none { it is Automatikbefehl.Neustart })
        // Nach 8 Verschiebungen: nächster Tag, Versuche zurück auf 0.
        val achte = l.copy(termine = mapOf(a to Termin(a, 99_000L, 1L, versuche = 8)))
        val aus = TaeglicherNeustart.auf(Eingang.Alarm(a), achte)
        val t = aus.filterIsInstance<Automatikbefehl.Planen>().single().termin
        assertEquals(86_400_000L, t.zeitpunktMs)
        assertEquals(0, t.versuche)
        assertTrue(aus.any { it is Automatikbefehl.Zeile && it.text.contains("ausgelassen") })
        // Ein ausgebliebener Neustart verschiebt ebenfalls (Folgeversuch).
        val ausgeblieben = TaeglicherNeustart.auf(Eingang.NeustartAusgeblieben(a, "zu früh"), l.copy(gesperrt = true))
        assertEquals(1, ausgeblieben.filterIsInstance<Automatikbefehl.Planen>().single().termin.versuche)
    }

    @Test
    fun `Bugfind N11 - Boot und Zeitwechsel setzen den Verschiebungszaehler nicht zurueck`() {
        val a = Alarmart.TAEGLICHER_NEUSTART
        val l = Automatiklage(
            setOf(TaeglicherNeustart.ID), true, true, false, 1L, 100_000L, 1L,
            termine = mapOf(a to Termin(a, 99_000L, 1L, versuche = 5)), naechsterTaeglich = 86_400_000L,
        )
        // Boot mit bestehendem Termin: der Zähler (5) bleibt, statt auf 0 zurückzufallen.
        val boot = TaeglicherNeustart.auf(Eingang.Boot, l)
        val p = boot.filterIsInstance<Automatikbefehl.Planen>().single().termin
        assertEquals(86_400_000L, p.zeitpunktMs)
        assertEquals(5, p.versuche)
        // Zeitwechsel ebenso.
        val zeit = TaeglicherNeustart.auf(Eingang.Zeitwechsel, l)
        assertEquals(5, zeit.filterIsInstance<Automatikbefehl.Planen>().single().termin.versuche)
        // Ohne gespeicherten Termin startet der Zähler bei 0.
        val ohne = TaeglicherNeustart.auf(Eingang.Boot, l.copy(termine = emptyMap()))
        assertEquals(0, ohne.filterIsInstance<Automatikbefehl.Planen>().single().termin.versuche)
    }

    @Test
    fun `Selbstheilung plant nur fehlende aktive Alarme, nie verschoben, reservierte nie`() {
        val t = Termin(Alarmart.INAKTIVITAET, 9_000_000L, 1L, versuche = 2)
        val l = Automatiklage(
            setOf(Inaktivitaet.ID, TaeglicherNeustart.ID), true, true, false, 5_000_000L, 1_000L, 1L,
            termine = mapOf(Alarmart.INAKTIVITAET to t), naechsterTaeglich = 50_000L,
        )
        val b = Terminheilung.auf(l, geplant = emptySet())
        val geplant = b.filterIsInstance<Automatikbefehl.Planen>().associate { it.termin.art to it.termin }
        assertEquals(t, geplant[Alarmart.INAKTIVITAET])
        assertEquals(50_000L, geplant[Alarmart.TAEGLICHER_NEUSTART]?.zeitpunktMs)
        assertFalse(Alarmart.FUNK_AUS in geplant || Alarmart.SIM_FRIST in geplant)
        assertTrue(Terminheilung.auf(l, geplant = setOf(Alarmart.INAKTIVITAET, Alarmart.TAEGLICHER_NEUSTART)).isEmpty())
        // Überfällig (gefeuert, aber nicht verarbeitet): trotz PendingIntent neu, mit neuer Frist.
        val alt = l.copy(laufMs = t.zeitpunktMs + Terminheilung.UEBERFAELLIG_MS + 1)
        val neu = Terminheilung.auf(alt, setOf(Alarmart.INAKTIVITAET, Alarmart.TAEGLICHER_NEUSTART))
            .filterIsInstance<Automatikbefehl.Planen>().single().termin
        assertEquals(alt.laufMs + Inaktivitaet.fristMs(alt), neu.zeitpunktMs)
        // Boot/Dienststart setzt einen gültigen Inaktivitäts-Termin nicht zurück.
        assertTrue(Inaktivitaet.auf(Eingang.Boot, l).isEmpty())
        assertEquals(1, Inaktivitaet.auf(Eingang.Boot, l.copy(boot = 2L)).size)
        val aus = Terminheilung.auf(l.copy(soll = emptySet()), geplant = setOf(Alarmart.INAKTIVITAET))
        assertEquals(listOf(Automatikbefehl.Absagen(Automat.TERMINE, Alarmart.INAKTIVITAET)), aus)
    }

    private companion object {
        val ZUBEHOER = listOf(
            Zubehoer("Hersteller|Radio", "Radio", vertraut = true),
            Zubehoer("Firma|Dock", "Dock", vertraut = false),
            Zubehoer("1234:5678", "Kopfhörer", vertraut = true),
            Zubehoer("9:9", "Stick", vertraut = false),
        )
    }
}
