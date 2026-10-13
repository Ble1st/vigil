package de.ble1st.vigil.laufzeit

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Pfadumgebung
import de.ble1st.vigil.kern.ereignis.Befundart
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
import de.ble1st.vigil.laufzeit.anker.Verteiler
import de.ble1st.vigil.laufzeit.boot.Bootabgleich
import de.ble1st.vigil.laufzeit.takt.Abgleichlauf
import de.ble1st.vigil.laufzeit.takt.Kettenwaechter
import de.ble1st.vigil.laufzeit.waechter.Waechterbereich
import de.ble1st.vigil.testing.FakeFaktenQuelle
import de.ble1st.vigil.testing.FakeGeraet
import de.ble1st.vigil.testing.FakeProtokoll
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeUhr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * M7-Gesamttest Befund 1 (Ablösung): Ein stehender Ausfall von Soll-Abgleich oder Benachrichtigungen endet mit dem
 * nächsten erfolgreichen Lauf – beim Dienststart (Nachprüfung offener Ausfälle) und auf „Jetzt prüfen“ (Gesamtlauf).
 */
@RunWith(AndroidJUnit4::class)
class AusfallAbloesungTest {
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
    private val gesundheit = Gesundheit(ablage, uhr) { befunde += it }

    private val usb = KatalogId("usb_file_transfer")

    /** W-05: Kanalprobe des Melders (`null` = nicht verdrahtet). */
    private var kanalprobe: (() -> String?)? = null

    private fun laufzeit(geraet: FakeGeraet, melderBereit: () -> Boolean): Laufzeit {
        val soll = FakeSollSpeicher(Soll(Richtlinienwahl(stufe = null, ein = setOf(usb)), setOf(usb)))
        val pfad = Aenderungen(
            geraet, soll, FakeProtokoll(), uhr, FrischePin(uhr) { false },
            Pfadumgebung(FakeReaktionsSpeicher()) { true },
        )
        val abgleich = Abgleichlauf(
            soll, geraet, pfad, FakeFaktenQuelle(), { emptySet() }, gesundheit, {}, { befunde += it }, uhr,
        )
        val kette = Kettenwaechter({ Kettenbefund.Intakt(1) }, gesundheit, {}, { befunde += it }, uhr)
        val strang = VigilStrang()
        return Laufzeit(strang, Verteiler(strang) {}) {
            Ablaeufe(
                gesundheit,
                Taktwaechter(abgleich, kette, ruhigerDnswaechter(gesundheit, uhr)) {},
                Bootabgleich(emptyList(), gesundheit, { befunde += it }, uhr),
                Waechterbereich(emptyList()),
                melderBereit = melderBereit,
                kanalprobe = kanalprobe,
            )
        }
    }

    @Test
    fun `(iii) stehender Ausfall aus dem ersten Start endet mit dem naechsten erfolgreichen Lauf (Dienststart)`() {
        val geraet = FakeGeraet(zustand = mutableMapOf(usb to true))
        var darfPosten = false
        val l = laufzeit(geraet, { darfPosten })
        // Wie am API-36-AVD: Soll-Abgleich und Benachrichtigungen fielen im ersten Start aus.
        gesundheit.ausfall(Waechter.SOLL_ABGLEICH, "Gerät nicht lesbar")
        gesundheit.ausfall(Waechter.MELDER, "Benachrichtigungen nicht erlaubt")
        befunde.clear()
        val text = l.dienststart()
        assertTrue(text, text.contains("Soll-Abgleich in Ordnung"))
        assertTrue(text, text.contains("Benachrichtigungen weiter nicht erlaubt"))
        assertFalse(ablage.stand.von(Waechter.SOLL_ABGLEICH).faellt)
        assertTrue("ohne Recht bleibt der Ausfall", ablage.stand.von(Waechter.MELDER).faellt)
        // Recht selbst gewährt ⇒ „Jetzt prüfen“ (Gesamtlauf) beendet auch den Ausfall „Benachrichtigungen“.
        darfPosten = true
        val g = l.gesamtlauf()
        assertTrue(g.ablaeufe.toString(), "Benachrichtigungen wieder erlaubt" in g.ablaeufe)
        assertEquals(0, g.ablaufAusfaelle)
        assertTrue(ablage.stand.je.values.none { it.faellt })
        val zeilen = befunde.filter { it.art == Befundart.IN_ORDNUNG }
        assertEquals(listOf("Soll-Abgleich", "Benachrichtigungen"), zeilen.map { it.quelle })
        assertTrue(zeilen.all { it.text == "wieder in Ordnung" })
        // Ohne offenen Ausfall prüft der Dienststart nichts nach.
        assertEquals("Dienststart: 0 Wächter, 0 Ereignisse", l.dienststart())
    }

    @Test
    fun `Jetzt pruefen fuehrt den Soll-Abgleich immer aus, ein echter Fehler bleibt Ausfall`() {
        val l = laufzeit(FakeGeraet(wirft = true)) { true }
        val g = l.gesamtlauf()
        assertEquals(1, g.ablaufAusfaelle)
        assertEquals("Gerät nicht lesbar", ablage.stand.von(Waechter.SOLL_ABGLEICH).ausfall)
    }

    @Test
    fun `W-05 herabgestufter Kanal wird bei jedem Lauf erneut gemeldet, bis er wieder in Ordnung ist`() {
        var problem: String? = "Kanal gefahr herabgestuft"
        kanalprobe = { problem }
        val l = laufzeit(FakeGeraet(zustand = mutableMapOf(usb to true))) { true }
        fun ausfaelle() = befunde.count { it.art == Befundart.AUSFALL && it.quelle == Waechter.MELDER.titel }
        l.sechsStunden()
        assertTrue(ablage.stand.von(Waechter.MELDER).faellt)
        assertEquals(1, ausfaelle())
        l.sechsStunden()
        assertEquals("derselbe Ausfall wird wiederholt gemeldet", 2, ausfaelle())
        problem = null
        l.sechsStunden()
        assertFalse(ablage.stand.von(Waechter.MELDER).faellt)
    }
}
