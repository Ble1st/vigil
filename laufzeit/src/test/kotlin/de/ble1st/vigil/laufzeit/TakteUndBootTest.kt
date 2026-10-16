package de.ble1st.vigil.laufzeit

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Pfadumgebung
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Gesundheitsablage
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.boot.Bootabgleich
import de.ble1st.vigil.laufzeit.boot.Bootschritt
import de.ble1st.vigil.laufzeit.boot.Bootschritte
import de.ble1st.vigil.laufzeit.boot.Schrittausfall
import de.ble1st.vigil.laufzeit.takt.Abgleichbericht
import de.ble1st.vigil.laufzeit.takt.Abgleichlauf
import de.ble1st.vigil.laufzeit.takt.Kettenwaechter
import de.ble1st.vigil.laufzeit.takt.Nachlesen
import de.ble1st.vigil.testing.FakeFaktenQuelle
import de.ble1st.vigil.testing.FakeGeraet
import de.ble1st.vigil.testing.FakeProtokoll
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeUhr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Boot-Abgleich (#49), Soll-Abgleich (#21) und Kettenalarm (#22) mit Fakes (Robolectric nur für `Log`). */
@RunWith(AndroidJUnit4::class)
class TakteUndBootTest {
    private class Ablage(var stand: Gesundheitsstand = Gesundheitsstand()) : Gesundheitsablage {
        override fun lesen(): Gesundheitsstand = stand

        override fun schreiben(stand: Gesundheitsstand): Result<Unit> {
            this.stand = stand
            return Result.success(Unit)
        }
    }

    private val uhr = FakeUhr()
    private val ablage = Ablage()
    private val befunde = mutableListOf<Waechterbefund>()
    private val ereignisse = mutableListOf<Ereignis>()
    private val gesundheit = Gesundheit(ablage, uhr) { befunde += it }

    @Test
    fun `Boot-Abgleich fuehrt alle Schritte aus, auch wenn einer scheitert`() {
        val gelaufen = mutableListOf<String>()
        val schritte = (1..9).map { i ->
            Bootschritt("Schritt $i") { anlass ->
                gelaufen += "$i:$anlass"
                if (i == 4) error("absichtlich")
                "ok"
            }
        }
        val ausgaenge = Bootabgleich(schritte, gesundheit, { befunde += it }, uhr).laufen("Neustart")
        assertEquals((1..9).map { "$it:Neustart" }, gelaufen)
        assertEquals(listOf("Schritt 4"), ausgaenge.filter { it.ergebnis.isFailure }.map { it.name })
        assertEquals("Schritte gescheitert: Schritt 4", ablage.stand.von(Waechter.BOOT_ABGLEICH).ausfall)
        // Zeile zum Schritt, Ausfall-Meldung (einmal), Zusammenfassung.
        assertTrue(befunde.any { it.art == Befundart.ZUSTAND && it.text.contains("Schritt 4") })
        assertEquals(1, befunde.count { it.art == Befundart.AUSFALL })
        assertTrue(befunde.last().text.contains("9 Schritte, davon 1 gescheitert"))
    }

    @Test
    fun `Vor-Neustart-Ergebnis steht als Zustandszeile im Protokoll (Befund 5)`() {
        val schritte = listOf(
            Bootschritt("Vor-Neustart-Sicherheitsprotokoll", protokollieren = true) {
                "3 Einträge gesichert; 0 Alarme"
            },
            Bootschritt("Takte planen") { "geplant" },
        )
        Bootabgleich(schritte, gesundheit, { befunde += it }, uhr).laufen("Neustart")
        assertTrue(befunde.any { it.text == "Vor-Neustart-Sicherheitsprotokoll: 3 Einträge gesichert; 0 Alarme" })
        assertTrue(befunde.none { it.text.startsWith("Takte planen") })
    }

    @Test
    fun `Soll-Abgleich-Ausfall ist ein gescheiterter Boot-Schritt, kein Erfolgstext (Befund 4)`() {
        val ausfall = Abgleichbericht(befund = null, reparatur = null, ausfall = "Gerät nicht lesbar")
        val schritte = listOf(
            Bootschritt("Soll-Abgleich") { Bootschritte.sollAbgleichText(ausfall) },
            Bootschritt("Selbstschutz") {
                Bootschritte.selbstschutzText(Ergebnis.Abgebrochen("Soll nicht lesbar"))
            },
            Bootschritt("Takte planen") { "geplant" },
        )
        val ausgaenge = Bootabgleich(schritte, gesundheit, { befunde += it }, uhr).laufen("Neustart")
        val gescheitert = ausgaenge.filter { it.ergebnis.isFailure }.map { it.name }
        assertEquals(listOf("Soll-Abgleich", "Selbstschutz"), gescheitert)
        // Gesundheit meldet Ausfall statt Erfolg.
        assertTrue(ablage.stand.von(Waechter.BOOT_ABGLEICH).faellt)
        // Grund im Klartext, ohne Klassennamen.
        val texte = befunde.map { it.text }
        assertTrue(texte.contains("Schritt „Soll-Abgleich“ gescheitert: Soll-Abgleich Ausfall: Gerät nicht lesbar"))
        assertTrue(
            texte.contains("Schritt „Selbstschutz“ gescheitert: Selbstschutz nicht nachgezogen: Soll nicht lesbar"),
        )
    }

    @Test
    fun `selbstschutzText - nur bestaetigtes Nachziehen ist Erfolg`() {
        assertEquals("nachgezogen", Bootschritte.selbstschutzText(Ergebnis.Ausgefuehrt(emptyList(), true)))
        assertEquals(
            "nachgezogen (Protokollzeile fehlt)",
            Bootschritte.selbstschutzText(Ergebnis.Ausgefuehrt(emptyList(), true, protokollAusfall = true)),
        )
        val faelle = listOf(
            Ergebnis.Ausgefuehrt(emptyList(), false, abbruch = "Gerät lehnt ab"),
            Ergebnis.Verweigert("Prüfstelle"),
            Ergebnis.Abgebrochen("Gerät nicht lesbar"),
        )
        faelle.forEach { r ->
            val e = runCatching { Bootschritte.selbstschutzText(r) }.exceptionOrNull()
            assertTrue("$r ⇒ $e", e is Schrittausfall)
        }
    }

    private val usb = KatalogId("usb_file_transfer")
    private val kamera = KatalogId("camera_dpm")
    private val dhcp = KatalogId("dhcp_hostname")

    private fun abgleich(geraet: FakeGeraet, soll: Soll, nachlesen: Nachlesen = Nachlesen.KEINS): Abgleichlauf {
        val speicher = FakeSollSpeicher(soll)
        val pfad = Aenderungen(
            geraet, speicher, FakeProtokoll(), uhr, FrischePin(uhr) { false },
            Pfadumgebung(FakeReaktionsSpeicher()) { true },
        )
        return Abgleichlauf(
            speicher, geraet, pfad, FakeFaktenQuelle(), { emptySet() }, gesundheit, { ereignisse += it },
            { befunde += it }, uhr, nachlesen,
        )
    }

    @Test
    fun `DHCP nach dem Start - Nachlesen ohne Fehlalarm (Befund 6)`() {
        uhr.lauf = 60_000L
        val soll = Soll(Richtlinienwahl(stufe = null, ein = setOf(dhcp)), setOf(dhcp))
        // Erster Rücklesewert kurz nach dem Start „aus“, beim Nachlesen „an“ ⇒ nichts zu tun, kein Ereignis.
        val geraet = FakeGeraet(zustand = mutableMapOf(dhcp to false))
        val spaeter = Nachlesen(setOf(dhcp), { geraet.zustand[dhcp] = true }, pauseMs = 1)
        val b1 = abgleich(geraet, soll, spaeter).laufen()
        assertTrue(ereignisse.isEmpty() && geraet.aufrufe.isEmpty() && b1.nachStart.isEmpty())
        // Bleibt es „aus“: in der Boot-Frist nachgezogen, nur Zustandszeile, kein SOLL_ABWEICHUNG.
        geraet.zustand[dhcp] = false
        var gewartet = 0
        val bleibt = Nachlesen(setOf(dhcp), { gewartet++ }, pauseMs = 1)
        val b2 = abgleich(geraet, soll, bleibt).laufen()
        assertEquals(2, gewartet)
        assertEquals(setOf(dhcp), b2.nachStart)
        assertEquals(listOf(dhcp to true), geraet.aufrufe)
        assertTrue(ereignisse.isEmpty())
        assertTrue(befunde.any { it.art == Befundart.ZUSTAND && it.text.contains("ohne Meldung nachgezogen") })
        // Außerhalb der Boot-Frist ist es eine echte Abweichung.
        geraet.zustand[dhcp] = false
        uhr.lauf = Nachlesen.BOOT_FRIST_MS + 1
        abgleich(geraet, soll, bleibt).laufen()
        assertEquals(Ereignisart.SOLL_ABWEICHUNG, ereignisse.single().art)
    }

    /** N-3 (Emulatortest Runde 3): die Eingabe-Freigabe liest nach dem Start „aus“ – gleiche Schonfrist wie DHCP. */
    @Test
    fun `N-3 Eingabe-Freigabe nach dem Start - nachgezogen ohne Warnung, spaeter Abweichung`() {
        val ime = KatalogId("accessibility_ime_allowlist")
        uhr.lauf = 60_000L
        val soll = Soll(Richtlinienwahl(stufe = null, ein = setOf(ime)), setOf(ime))
        val geraet = FakeGeraet(zustand = mutableMapOf(ime to false))
        val nachlesen = Nachlesen(setOf(dhcp, ime), {}, pauseMs = 1)
        val b = abgleich(geraet, soll, nachlesen).laufen()
        assertEquals(setOf(ime), b.nachStart)
        assertEquals(listOf(ime to true), geraet.aufrufe)
        assertTrue(ereignisse.isEmpty())
        assertTrue(befunde.any { it.art == Befundart.ZUSTAND && it.text.contains("accessibility_ime_allowlist") })
        geraet.zustand[ime] = false
        uhr.lauf = Nachlesen.BOOT_FRIST_MS + 1
        abgleich(geraet, soll, nachlesen).laufen()
        assertEquals(Ereignisart.SOLL_ABWEICHUNG, ereignisse.single().art)
    }

    @Test
    fun `Soll-Abgleich repariert nur durch Einschalten und meldet SOLL_ABWEICHUNG mit den IDs`() {
        val soll = Soll(Richtlinienwahl(stufe = null, ein = setOf(usb, kamera, dhcp)), setOf(usb, kamera, dhcp))
        val geraet = FakeGeraet(zustand = mutableMapOf(kamera to true), unlesbar = setOf(dhcp))
        val bericht = abgleich(geraet, soll).laufen()
        assertNull(bericht.ausfall)
        assertEquals(listOf(usb to true), geraet.aufrufe)
        val e = ereignisse.single()
        assertEquals(Ereignisart.SOLL_ABWEICHUNG, e.art)
        assertEquals("usb_file_transfer", e.nutzlast[IDS])
        assertEquals("repariert", e.nutzlast[Abgleichlauf.REPARATUR])
        // Unlesbar: kein Ereignis, nur eine Zustandszeile – beim nächsten Lauf nicht noch einmal.
        assertEquals(1, befunde.count { it.art == Befundart.ZUSTAND && it.text.contains("dhcp_hostname") })
        abgleich(geraet, soll).laufen()
        assertEquals(1, ereignisse.size)
        assertEquals(1, befunde.count { it.art == Befundart.ZUSTAND })
    }

    @Test
    fun `Soll-Abgleich ohne lesbares Geraet ist Ausfall, kein Ereignis`() {
        val soll = Soll(Richtlinienwahl(stufe = null, ein = setOf(usb)), setOf(usb))
        val bericht = abgleich(FakeGeraet(wirft = true), soll).laufen()
        assertEquals("Gerät nicht lesbar", bericht.ausfall)
        assertTrue(ereignisse.isEmpty())
        assertEquals(Befundart.AUSFALL, befunde.single().art)
    }

    @Test
    fun `Kettenalarm - Bruch einmal GEFAHR, Abbruch nur Zustand, nicht pruefbar Ausfall`() {
        var befund: Kettenbefund = Kettenbefund.Intakt(3)
        val k = Kettenwaechter({ befund }, gesundheit, { ereignisse += it }, { befunde += it }, uhr)
        k.laufen()
        assertTrue(ereignisse.isEmpty() && befunde.isEmpty())
        befund = Kettenbefund.Abbruch(4, "Kopf eine Zeile zurück")
        k.laufen()
        assertEquals(Befundart.ZUSTAND, befunde.single().art)
        assertTrue(ereignisse.isEmpty())
        befund = Kettenbefund.Bruch(2, "MAC passt nicht")
        k.laufen()
        k.laufen()
        val bruch = ereignisse.single()
        assertEquals(Ereignisart.PROTOKOLL_BRUCH, bruch.art)
        assertEquals("Zeile 2: MAC passt nicht", bruch.nutzlast[BEFUND])
        befund = Kettenbefund.Unpruefbar("Schlüssel rechnet nicht")
        k.laufen()
        assertEquals(1, ereignisse.size)
        assertEquals(Befundart.AUSFALL, befunde.last().art)
        assertTrue(ablage.stand.von(Waechter.PROTOKOLLKETTE).faellt)
    }

    @Test
    fun `Kettenalarm - Marke erst nach Zustellung, fehlgeschlagenes Ereignis wird wiederholt (Bugfind N21)`() {
        val befund = Kettenbefund.Bruch(2, "MAC passt nicht")
        var wirft = true
        val k = Kettenwaechter(
            { befund }, gesundheit,
            { e -> if (wirft) error("Zustellung gescheitert") else ereignisse += e },
            { befunde += it }, uhr,
        )
        // Erste Zustellung scheitert ⇒ keine Marke, das Ereignis wirft aus dem Lauf.
        assertTrue(runCatching { k.laufen() }.isFailure)
        assertTrue(ereignisse.isEmpty())
        assertNull(ablage.stand.von(Waechter.PROTOKOLLKETTE).gemeldet)
        // Zweiter Lauf: Zustellung klappt ⇒ Ereignis da, Marke gesetzt, danach nicht wiederholt.
        wirft = false
        k.laufen()
        assertEquals(1, ereignisse.size)
        assertEquals("bruch:2:MAC passt nicht", ablage.stand.von(Waechter.PROTOKOLLKETTE).gemeldet)
        k.laufen()
        assertEquals(1, ereignisse.size)
    }
}
