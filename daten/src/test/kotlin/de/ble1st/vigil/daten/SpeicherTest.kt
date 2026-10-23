package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.daten.datei.Dauerhaft
import de.ble1st.vigil.daten.speicher.AppSpeicher
import de.ble1st.vigil.daten.speicher.Besitzlisten
import de.ble1st.vigil.daten.speicher.BremseSpeicher
import de.ble1st.vigil.daten.speicher.DateiNeustartMerker
import de.ble1st.vigil.daten.speicher.DateiReaktionsSpeicher
import de.ble1st.vigil.daten.speicher.DateiSollSpeicher
import de.ble1st.vigil.daten.speicher.FlutschutzSpeicher
import de.ble1st.vigil.daten.speicher.Hochwassermarke
import de.ble1st.vigil.daten.speicher.Merkerliste
import de.ble1st.vigil.daten.speicher.PinSpeicher
import de.ble1st.vigil.kern.ereignis.Entprellung
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisstand
import de.ble1st.vigil.kern.ereignis.Flutschutz
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Zusatz
import de.ble1st.vigil.kern.ports.Appstand
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Neustartmarke
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.sicherheit.Bremsstand
import de.ble1st.vigil.kern.sicherheit.Codesatz
import de.ble1st.vigil.kern.sicherheit.PinBremse
import de.ble1st.vigil.kern.sicherheit.PinStand
import de.ble1st.vigil.kern.sicherheit.PinVerfahren
import de.ble1st.vigil.kern.sicherheit.Wiederherstellungscodes
import de.ble1st.vigil.kern.sicherheit.Zeitpunkt
import de.ble1st.vigil.kern.waechter.Uhrstand
import de.ble1st.vigil.testing.FakePfeffer
import de.ble1st.vigil.testing.FakeZufall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SpeicherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun datei(name: String) = File(tmp.root, "unter/$name")

    @Test
    fun `Soll - fehlt ergibt LEER, Rundweg mit Einfuehrungsmarke und offenen IDs, Datei mit v`() {
        val s = DateiSollSpeicher(datei("soll.json"))
        assertEquals(Soll.LEER, s.lesen())
        val soll = Soll(
            Richtlinienwahl(
                Stufe.FESTUNG,
                setOf(Zusatz.UNTERWEGS),
                ein = setOf(KatalogId("usb_otg")),
                aus = setOf(KatalogId("unknown_sources")),
            ),
            ids = setOf(KatalogId("add_user"), KatalogId("usb_otg")),
            offen = setOf(KatalogId("add_user")),
            einfuehrungOffen = true,
        )
        s.schreiben(soll).getOrThrow()
        assertEquals(soll, DateiSollSpeicher(datei("soll.json")).lesen())
        assertTrue(datei("soll.json").readText().contains("\"v\":1"))
    }

    @Test
    fun `Soll - unlesbar oder unbekannte Stufe wirft (fail-closed)`() {
        val f = datei("soll.json")
        checkNotNull(f.parentFile).mkdirs()
        f.writeText("{\"v\":1,\"stufe\":\"PARANOIA\"}")
        assertThrows(IllegalArgumentException::class.java) { DateiSollSpeicher(f).lesen() }
        f.writeText("kein json")
        assertThrows(Exception::class.java) { DateiSollSpeicher(f).lesen() }
        f.writeText("{\"stufe\":\"ALLTAG\"}")
        assertThrows(IllegalStateException::class.java) { DateiSollSpeicher(f).lesen() }
    }

    @Test
    fun `Reaktionen - Standard, Rundweg, unbekannte Art faellt einzeln auf Standard`() {
        val s = DateiReaktionsSpeicher(datei("reaktionen.json"))
        assertEquals(Belegung.STANDARD, s.lesen())
        val addUser = KatalogId("add_user")
        val b = Belegung.STANDARD
            .mit(Ereignisart.ADB_AN, setOf(Reaktion(Aktion.MELDEN), Reaktion(Aktion.RICHTLINIE_EIN, addUser)))
            .mit(Ereignisart.BILDSCHIRM_AUS, setOf(Reaktion(Aktion.WLAN_AUS)))
        s.schreiben(b).getOrThrow()
        assertEquals(b, s.lesen())
        val text = datei("reaktionen.json").readText()
        datei("reaktionen.json").writeText(text.replace("BILDSCHIRM_AUS", "GIBT_ES_NICHT"))
        assertEquals(Belegung.STANDARD.mit(Ereignisart.ADB_AN, b.fuer(Ereignisart.ADB_AN)), s.lesen())
    }

    @Test
    fun `Neustart-Merker - Rundweg und Loeschen`() {
        val m = DateiNeustartMerker(datei("neustart.json"))
        assertNull(m.lesen())
        m.schreiben(Neustartmarke(7, 123_456)).getOrThrow()
        assertEquals(Neustartmarke(7, 123_456), DateiNeustartMerker(datei("neustart.json")).lesen())
        m.schreiben(null).getOrThrow()
        assertNull(m.lesen())
    }

    @Test
    fun `PIN - leer, Rundweg mit verbrauchtem Code, beschaedigt ist nicht leer`() {
        val p = PinSpeicher(datei("pin.json"))
        assertTrue(p.leer())
        val pfeffer = FakePfeffer()
        val zufall = FakeZufall()
        val pin = checkNotNull(PinVerfahren.erzeugen("123456".toCharArray(), zufall, pfeffer, iterationen = 1_000))
        val codes = Wiederherstellungscodes.erzeugen(zufall)
        val satz = Wiederherstellungscodes.hashen(codes, zufall, pfeffer, iterationen = 1_000)
        val verbraucht = Codesatz(checkNotNull(satz).plaetze.mapIndexed { i, h -> h.takeIf { i != 2 } })
        p.schreiben(PinStand(pin, verbraucht)).getOrThrow()
        val gelesen = PinSpeicher(datei("pin.json")).lesen().getOrThrow()
        assertEquals(pin.kodieren(), gelesen.pin?.kodieren())
        assertEquals(4, gelesen.codes?.uebrig)
        assertFalse(p.leer())
        assertFalse(gelesen.toString().contains("v1|"))

        datei("pin.json").writeText(datei("pin.json").readText().replace("v1|", "v9|"))
        assertTrue(p.lesen().isFailure)
        assertFalse("beschädigt ist nie „keine PIN“", p.leer())
    }

    /**
     * M5-D2-Befund 1 (HOCH): Die Notfall-PIN (#43) muss die **Datei** überleben – schreiben, mit einer neuen Instanz
     * neu laden, Notfall-Hash vorhanden und gleich; eine ältere Datei ohne Feld `notfall` heißt „keine Notfall-PIN“;
     * Wechsel der Haupt-PIN behält den Notfall-Hash.
     */
    @Test
    fun `PIN - Notfall-PIN Datei-Rundweg, Altdatei ohne Feld, PIN-Wechsel behaelt sie`() {
        val p = PinSpeicher(datei("pin.json"))
        val pfeffer = FakePfeffer()
        val zufall = FakeZufall()
        val pin = checkNotNull(PinVerfahren.erzeugen("123456".toCharArray(), zufall, pfeffer, iterationen = 1_000))
        val notfall = checkNotNull(PinVerfahren.erzeugen("592731".toCharArray(), zufall, pfeffer, iterationen = 1_000))
        p.schreiben(PinStand(pin, null, notfall)).getOrThrow()
        assertTrue(datei("pin.json").readText().contains("\"notfall\""))
        val gelesen = PinSpeicher(datei("pin.json")).lesen().getOrThrow()
        assertEquals(notfall.kodieren(), gelesen.notfall?.kodieren())
        assertEquals(pin.kodieren(), gelesen.pin?.kodieren())
        val neuePin = checkNotNull(PinVerfahren.erzeugen("693825".toCharArray(), zufall, pfeffer, iterationen = 1_000))
        p.schreiben(gelesen.mit(pin = neuePin)).getOrThrow()
        assertEquals(notfall.kodieren(), PinSpeicher(datei("pin.json")).lesen().getOrThrow().notfall?.kodieren())
        // Altdatei (vor M5 Dl. 3): nur pin und codes ⇒ keine Notfall-PIN, kein Fehler.
        datei("alt.json").writeText("""{"v":1,"pin":"${pin.kodieren()}"}""")
        val alt = PinSpeicher(datei("alt.json")).lesen().getOrThrow()
        assertEquals(pin.kodieren(), alt.pin?.kodieren())
        assertEquals(null, alt.notfall)
    }

    @Test
    fun `Bremse - fehlt ergibt keinen Fehlversuch, Rundweg, unlesbar ergibt volle gedeckelte Sperre`() {
        val jetzt = Zeitpunkt(1_000_000, 5_000, 3)
        val b = BremseSpeicher(datei("bremse.json"))
        assertEquals(Bremsstand(), b.lesen(jetzt))
        val stand = PinBremse.fehlversuch(Bremsstand(fehlversuche = 4), jetzt)
        b.schreiben(stand).getOrThrow()
        assertEquals(stand, b.lesen(jetzt))
        datei("bremse.json").writeText("{")
        val voll = b.lesen(jetzt)
        assertEquals(PinBremse.HOECHSTE_SPERRE_MS, PinBremse.pruefen(voll, jetzt).restMs)
        assertEquals(PinBremse.HOECHSTE_SPERRE_MS, PinBremse.sperrdauer(BremseSpeicher.GEDECKELT))
        assertEquals(PinBremse.HOECHSTE_SPERRE_MS, PinBremse.fehlversuch(voll, jetzt).dauerMs)
    }

    @Test
    fun `Flutschutz-Stand - Rundweg im selben Boot, anderer Boot beginnt leer (E-34), Zaehler bleiben (E-60)`() {
        var boot = 5L
        val s = FlutschutzSpeicher(datei("ereignisstand.json")) { boot }
        assertNull(s.lesen())
        val stand = Ereignisstand(
            Entprellung.Stand(mapOf("ADB_AN" to 10L)),
            Flutschutz.Stand(mapOf(Ereignisart.FEHLVERSUCH to Flutschutz.Fenster(1, 10, 3, 4, 5, Meldestufe.WARNUNG))),
            mapOf(Ereignisart.BILDSCHIRM_AUS to 7L),
        )
        s.schreiben(stand).getOrThrow()
        assertEquals(stand, s.lesen())
        boot = 6L
        assertEquals(Ereignisstand(gezaehlt = mapOf(Ereignisart.BILDSCHIRM_AUS to 7L)), s.lesen())
        datei("ereignisstand.json").writeText("kaputt")
        assertNull(s.lesen())
    }

    @Test
    fun `Hochwassermarke steigt nur`() {
        val h = Hochwassermarke(datei("uhr.json"))
        assertNull(h.lesen())
        assertEquals(100L, h.anheben(100).getOrThrow())
        assertEquals(100L, h.anheben(50).getOrThrow())
        assertEquals(200L, h.anheben(200).getOrThrow())
        assertEquals(200L, Hochwassermarke(datei("uhr.json")).lesen())
        // M2-Datei nur mit Marke: Bezug fehlt ⇒ „anderer Boot“ (bezugBoot null)
        assertEquals(Uhrstand(200L, -1L, null, 200L), h.stand())
        // Bezug speichern; eine kleinere Marke senkt sie nie
        h.schreiben(Uhrstand(150L, 10L, 3L, 120L, 5L)).getOrThrow()
        assertEquals(Uhrstand(150L, 10L, 3L, 200L, 5L), Hochwassermarke(datei("uhr.json")).stand())
        assertEquals(200L, h.lesen())
    }

    @Test
    fun `Besitzlisten - ersetzen, leeren, unlesbar ist Fehler`() {
        val b = Besitzlisten(datei("besitz.json"))
        assertEquals(emptyMap<String, Set<String>>(), b.lesen().getOrThrow())
        b.ersetzen("diebstahl", setOf("no_usb_file_transfer", "no_config_wifi")).getOrThrow()
        b.ersetzen("usb", setOf("no_usb_file_transfer")).getOrThrow()
        assertEquals(setOf("no_config_wifi", "no_usb_file_transfer"), b.liste("diebstahl").getOrThrow())
        b.ersetzen("diebstahl", emptySet()).getOrThrow()
        assertEquals(setOf("usb"), b.lesen().getOrThrow().keys)
        datei("besitz.json").writeText("{\"v\":1,\"je\":7}")
        assertTrue(b.lesen().isFailure)
    }

    @Test
    fun `Atomare Datei - Abbruch vor dem Umbenennen laesst den alten Inhalt stehen`() {
        val f = datei("x.json")
        AtomareDatei(f).schreiben("alt".toByteArray()).getOrThrow()
        val gestoert = AtomareDatei(f) { error("Stromausfall") }
        assertTrue(gestoert.schreiben("neu".toByteArray()).isFailure)
        assertEquals("alt", f.readText())
        AtomareDatei(f).schreiben("neu".toByteArray()).getOrThrow()
        assertEquals("neu", f.readText())
        assertTrue("fsync des Verzeichnisses klappt unter Linux", Dauerhaft.verzeichnis(checkNotNull(f.parentFile)))
    }

    @Test
    fun `Geraetemerker - fehlt ergibt leer, Rundweg, unlesbar wirft`() {
        val f = datei("geraetemerker.json")
        val m = Merkerliste(f)
        assertTrue(m.lesen().isEmpty())
        m.schreiben(setOf("forensik_schutz", "auto_time")).getOrThrow()
        assertEquals(setOf("auto_time", "forensik_schutz"), Merkerliste(f).lesen())
        f.writeText("{kaputt")
        assertThrows(Exception::class.java) { Merkerliste(f).lesen() }
    }

    @Test
    fun `App-Listen - fehlt ergibt leer, Rundweg, unlesbar wirft`() {
        val f = datei("apps.json")
        val a = AppSpeicher(f)
        assertEquals(Appstand(), a.lesen())
        val stand = Appstand(
            freigegeben = setOf("org.b", "org.a"),
            vertraut = setOf("org.v"),
            pausiert = setOf("org.p"),
            entzogen = mapOf("org.s" to setOf("android.permission.CAMERA")),
            signaturen = mapOf("org.v" to "ab12"),
            offen = setOf("org.p#AUSFUEHREN", "org.s#RECHT#android.permission.CAMERA"),
            mobildatenGesperrt = setOf("org.m"),
            browserGehaertet = setOf("com.android.chrome"),
            zurueckgegeben = mapOf("org.z" to setOf("android.permission.RECORD_AUDIO")),
        )
        a.schreiben(stand).getOrThrow()
        assertEquals(stand, AppSpeicher(f).lesen())
        f.writeText("{kaputt")
        assertThrows(Exception::class.java) { AppSpeicher(f).lesen() }
    }

    @Test
    fun `App-Listen - Altbestand ohne Merker liest sich leer, keine Migration`() {
        val f = datei("apps.json")
        f.parentFile?.mkdirs()
        // Datei im Format vor Paket 2: kein Feld „offen“.
        f.writeText(
            """{"v":1,"freigegeben":["org.a"],"vertraut":["org.v"],"pausiert":["org.p"],""" +
                """"entzogen":{"org.s":["android.permission.CAMERA"]},"signaturen":{"org.v":"ab12"}}""",
        )
        val stand = AppSpeicher(f).lesen()
        assertEquals(setOf("org.p"), stand.pausiert)
        assertEquals(setOf("org.a"), stand.freigegeben)
        assertTrue(stand.mobildatenGesperrt.isEmpty() && stand.browserGehaertet.isEmpty())
        assertTrue(stand.zurueckgegeben.isEmpty())
        assertEquals(emptySet<String>(), stand.offen)
        assertEquals(mapOf("org.s" to setOf("android.permission.CAMERA")), stand.entzogen)
    }
}
