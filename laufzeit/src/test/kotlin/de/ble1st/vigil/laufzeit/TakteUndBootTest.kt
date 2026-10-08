package de.ble1st.vigil.laufzeit

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.aenderung.Aenderungen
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
import de.ble1st.vigil.laufzeit.takt.Abgleichlauf
import de.ble1st.vigil.laufzeit.takt.Kettenwaechter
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

    private val usb = KatalogId("usb_file_transfer")
    private val kamera = KatalogId("camera_dpm")
    private val dhcp = KatalogId("dhcp_hostname")

    private fun abgleich(geraet: FakeGeraet, soll: Soll): Abgleichlauf {
        val speicher = FakeSollSpeicher(soll)
        val pfad = Aenderungen(
            geraet, speicher, FakeProtokoll(), uhr, FrischePin(uhr) { false },
            Pfadumgebung(FakeReaktionsSpeicher()) { true },
        )
        return Abgleichlauf(
            speicher, geraet, pfad, FakeFaktenQuelle(), { emptySet() }, gesundheit, { ereignisse += it },
            { befunde += it }, uhr,
        )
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
}
