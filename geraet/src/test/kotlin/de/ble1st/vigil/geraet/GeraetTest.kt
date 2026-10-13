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
        val r = DpmReaktionsgeraet(SperrenJetzt(z), Neustart(z, zustand))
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
    }

    @Test
    fun `Pakete pausieren und Rechte - DENIED oder DEFAULT, Sensorrechte nie erteilt`() {
        val p = Pakete(z)
        assertEquals(emptySet<String>(), p.pausieren(setOf("org.example.spiel"), true).getOrThrow())
        z.nichtPausierbar += "com.android.dialer"
        assertEquals(setOf("com.android.dialer"), p.pausieren(setOf("com.android.dialer"), true).getOrThrow())
        assertEquals(true, p.pausiert("org.example.spiel"))
        val kamera = "android.permission.CAMERA"
        val mikro = "android.permission.RECORD_AUDIO"
        z.rechte["org.example.spiel"] = mutableMapOf(kamera to true, mikro to false)
        // E-73: auch das nie erteilte Mikrofon wird festgenagelt (DENIED), danach beide zurückgebbar.
        assertEquals(setOf(kamera, mikro), p.rechte("org.example.spiel", null, entziehen = true).getOrThrow())
        assertEquals(setOf(kamera, mikro), p.rechte("org.example.spiel", null, entziehen = false).getOrThrow())
        assertEquals(listOf(true, true, false, false), z.rechtAufrufe.map { it.third })
        // jedes Sensorrecht: entziehen ja, ein Weg zu GRANTED existiert nicht (DpmZugriff.rechtSetzen kennt ihn nicht)
        z.rechte["org.x"] = Pakete.SENSORRECHTE.associateWith { true }.toMutableMap()
        assertEquals(Pakete.SENSORRECHTE, p.rechte("org.x", null, entziehen = true).getOrThrow())
        assertTrue(z.rechte.getValue("org.x").values.none { it })
    }

    @Test
    fun `App-Abgleich - Ruecklesen je Paket und Recht, nicht lesbar ist null und nie false`() {
        val p = Pakete(z)
        val kamera = "android.permission.CAMERA"
        z.verweigertRechte["org.a"] = mutableSetOf(kamera)
        assertEquals(true, p.rechtVerweigert("org.a", kamera))
        assertEquals(false, p.rechtVerweigert("org.a", "android.permission.RECORD_AUDIO"))
        assertEquals(false, p.rechtVerweigert("org.unbekannt", kamera))
        z.lesenWirft = true
        assertEquals(null, p.rechtVerweigert("org.a", kamera))
        assertEquals(null, p.pausiert("org.a"))
    }

    @Test
    fun `C-07 Rechte-Entzug wird zurueckgelesen - angenommen ohne Wirkung ist ein Fehler`() {
        val p = Pakete(z)
        val kamera = "android.permission.CAMERA"
        val mikro = "android.permission.RECORD_AUDIO"
        z.rechte["org.example.spiel"] = mutableMapOf(kamera to true, mikro to true)
        z.rechteIgnoriert += mikro
        val r = p.rechte("org.example.spiel", null, entziehen = true)
        assertTrue(r.isFailure)
        assertTrue(r.exceptionOrNull()?.message.orEmpty().contains("Rücklesen"))
        // ohne die Ignorierung: bestätigt (die Kamera ist schon verweigert, bleibt also außerhalb des Ziels)
        z.rechteIgnoriert.clear()
        assertEquals(setOf(mikro), p.rechte("org.example.spiel", null, entziehen = true).getOrThrow())
    }
}
