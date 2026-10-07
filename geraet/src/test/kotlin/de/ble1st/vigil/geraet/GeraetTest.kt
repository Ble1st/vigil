package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Pfadumgebung
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.testing.FakeGeraetezustand
import de.ble1st.vigil.testing.FakeProtokoll
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeUhr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** `DpmGeraet` (fail-closed ohne Device Owner, nie Hauptfaden) und der Änderungspfad gegen die echte Tabelle. */
class GeraetTest {
    private val z = FakeDpmZugriff()
    private val merker = FakeGeraetemerker()
    private val tabelle = Massnahmentabelle(z, { Massnahmenwerte() }, merker)
    private val geraet = DpmGeraet(z, tabelle)
    private val usb = KatalogId("usb_file_transfer")

    @Test
    fun `ohne Device Owner bricht die Lage ab und nichts wird gesetzt`() {
        z.deviceOwner = false
        assertTrue(runCatching { geraet.unterstuetzt() }.isFailure)
        assertTrue(geraet.setzen(usb, true).isFailure)
        assertTrue(z.restriktionen.isEmpty())
    }

    @Test
    fun `nie auf dem Hauptfaden, nie ohne Massnahme, nie nicht unterstuetzt`() {
        z.hauptfaden = true
        assertTrue(geraet.setzen(usb, true).isFailure)
        z.hauptfaden = false
        assertTrue(geraet.setzen(KatalogId("mte"), true).isFailure)
        z.funktionen.clear()
        assertTrue(geraet.setzen(KatalogId("wifi_state"), true).isFailure)
        assertFalse(KatalogId("wifi_state") in geraet.unterstuetzt())
        assertTrue(geraet.setzen(usb, true).isSuccess)
        assertEquals(true, geraet.ist(usb))
    }

    @Test
    fun `Aenderungspfad mit echter Tabelle - Einzel-ID an und aus mit Ruecklesen`() {
        val uhr = FakeUhr()
        val soll = FakeSollSpeicher()
        val pin = FrischePin(uhr)
        val pfad = Aenderungen(geraet, soll, FakeProtokoll(), uhr, pin, Pfadumgebung(FakeReaktionsSpeicher()) { true })
        val fakten = FaktenSammler(FakeSystemlage(), tabelle, { Eigenstand.UNLESBAR }, { Massnahmenwerte() }, "x")

        val an = pfad.ausfuehren(Auftrag.Einzeln(usb, true, Herkunft.OBERFLAECHE), Freigabe.KEINE, fakten)
        assertTrue(an.toString(), an is Ergebnis.Ausgefuehrt && an.sollBestaetigt)
        assertEquals(Schrittergebnis.GESETZT, (an as Ergebnis.Ausgefuehrt).schritte.single().ergebnis)
        assertTrue(usb in soll.soll.ids)

        val aus = Auftrag.Einzeln(usb, false, Herkunft.OBERFLAECHE)
        val ohne = pfad.ausfuehren(aus, Freigabe.KEINE, fakten)
        assertEquals(Ergebnis.BrauchtFrischePin(setOf(usb)), ohne)
        pin.bestaetigt()
        val mit = pfad.ausfuehren(aus, Freigabe(nachweis = pin.nachweis(setOf(usb), aus)), fakten)
        assertTrue(mit.toString(), mit is Ergebnis.Ausgefuehrt && mit.sollBestaetigt)
        assertFalse(usb in soll.soll.ids)
        assertTrue(z.restriktionen.isEmpty())
    }

    @Test
    fun `ohne bestandenen Selbsttest keine Verschaerfung am Geraet`() {
        val uhr = FakeUhr()
        val pfad = Aenderungen(geraet, FakeSollSpeicher(), FakeProtokoll(), uhr, FrischePin(uhr),
            Pfadumgebung(FakeReaktionsSpeicher()) { false })
        val fakten = FaktenSammler(FakeSystemlage(), tabelle, { Eigenstand.UNLESBAR }, { Massnahmenwerte() }, "x")
        val r = pfad.ausfuehren(Auftrag.Einzeln(usb, true, Herkunft.OBERFLAECHE), Freigabe.KEINE, fakten)
        assertTrue(r.toString(), r is Ergebnis.Verweigert)
        assertTrue(z.restriktionen.isEmpty())
    }

    @Test
    fun `Neustart nur ohne Anruf, Reaktionen ohne Bau melden ehrlich Fehler`() {
        val zustand = FakeGeraetezustand(anruf = null)
        val r = DpmReaktionsgeraet(SperrenJetzt(z), Neustart(z, zustand), Pakete(z))
        assertTrue(r.neustart().isFailure)
        zustand.anruf = true
        assertTrue(r.neustart().isFailure)
        zustand.anruf = false
        assertTrue(r.neustart().isSuccess)
        assertEquals(1, z.neustarts)
        assertTrue(r.sperrenJetzt().isSuccess)
        assertEquals(1, z.gesperrt)
        assertTrue(r.wlanAus().isFailure)
        assertTrue(r.kioskEin().isFailure)
        assertTrue(r.paketPausieren("org.example.spiel").isSuccess)
        z.nichtPausierbar += "com.android.dialer"
        assertTrue(r.paketPausieren("com.android.dialer").isFailure)
        assertEquals(true, Pakete(z).pausiert("org.example.spiel"))
    }
}
