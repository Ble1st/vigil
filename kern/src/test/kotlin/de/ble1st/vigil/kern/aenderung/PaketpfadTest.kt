package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.ports.Appstand
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Paketgeraet
import de.ble1st.vigil.kern.selbsttest.SelbsttestStand
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.FakePaketgeraet
import de.ble1st.vigil.testing.NachweisArt
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Verhalten des [Paketpfad]s (Aufträge an Apps) und der Appauftrag-Zweige in [Aenderungen]: Erfolg, Ablehnung,
 * Nachweispflicht, Protokollierung – mit den Fakes der Pfad-Welt, ohne Wächter.
 */
class PaketpfadTest {
    private val kamera = "android.permission.CAMERA"

    private fun welt() = PfadWelt(fakten = Beispiele.fakten())

    private fun pausieren(vararg pakete: String, herkunft: Herkunft = Herkunft.OBERFLAECHE) =
        Auftrag.Pakete(pakete.toSet(), pausieren = true, herkunft = herkunft)

    private fun freigeben(vararg pakete: String, herkunft: Herkunft = Herkunft.OBERFLAECHE) =
        Auftrag.Pakete(pakete.toSet(), pausieren = false, herkunft = herkunft)

    // --- Erfolg ---------------------------------------------------------------------------------------------------

    @Test
    fun `Pausieren - Wirkung, Rücklesen, App-Liste, Kopfzeile und je Paket eine Schrittzeile`() {
        val w = welt()
        val e = w.ausfuehren(pausieren("org.b", "org.a"))
        assertEquals(Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = true), e)
        assertEquals(setOf("org.a", "org.b"), w.pakete.pausiert)
        assertEquals(setOf("org.a", "org.b"), w.apps.stand.pausiert)

        val z = w.protokoll.zeilen
        assertEquals(listOf(Zeilenart.VORGANG, Zeilenart.SCHRITT, Zeilenart.SCHRITT), z.map { it.art })
        assertEquals(Vorgangsentscheidung.AUSFUEHREN.name, z[0].ergebnis)
        assertEquals(listOf("org.a pausieren", "org.b pausieren"), z.drop(1).map { it.text })
        assertTrue(z.drop(1).all { it.ergebnis == Schrittergebnis.GESETZT.name && it.an == true })
        assertEquals(1, z.map { it.vorgang }.toSet().size) { "Kopf und Schritte teilen die Vorgangskennung" }
        assertTrue(z.all { it.herkunft == Herkunft.OBERFLAECHE })
        assertFalse(e.protokollAusfall)
    }

    @Test
    fun `Reaktion darf Rechte entziehen - Liste entzogen, Schrittzeile als Verschaerfung`() {
        val w = welt()
        w.pakete.gewaehrt["org.a"] = setOf(kamera)
        val e = w.ausfuehren(Auftrag.Rechte("org.a", null, entziehen = true, herkunft = Herkunft.REAKTION))
        assertTrue((e as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertEquals(mapOf("org.a" to setOf(kamera)), w.apps.stand.entzogen)
        val schritt = w.protokoll.zeilen.single { it.art == Zeilenart.SCHRITT }
        assertEquals(true, schritt.an)
        assertEquals("org.a Rechte entziehen (alle gefährlichen)", schritt.text)
    }

    @Test
    fun `Vertrauen entziehen braucht keinen Nachweis und keine Pruefstelle, nur Soll-Schritt`() {
        val w = PfadWelt(fakten = null) // nicht lesbare Fakten: Vertrauen entziehen verschärft nur
        w.apps.stand = Appstand(vertraut = setOf("org.a"))
        val e = w.ausfuehren(Auftrag.Vertrauen("org.a", vertraut = false, herkunft = Herkunft.OBERFLAECHE))
        assertTrue((e as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertTrue(w.apps.stand.vertraut.isEmpty())
        val schritt = w.protokoll.zeilen.single { it.art == Zeilenart.SCHRITT }
        assertEquals(Schrittergebnis.NUR_SOLL.name, schritt.ergebnis)
        assertEquals("org.a Vertrauen entziehen", schritt.text)
        assertTrue(w.pakete.aufrufe.isEmpty())
    }

    @Test
    fun `Teilfehler am Geraet - Paket nicht in der Liste, Teilabbruch nennt es`() {
        val w = welt()
        w.pakete.nichtPausierbar = setOf("org.b")
        val e = w.ausfuehren(pausieren("org.a", "org.b")) as Ergebnis.Ausgefuehrt
        assertFalse(e.sollBestaetigt)
        assertEquals("Wirkung fehlgeschlagen: org.b", e.abbruch)
        assertEquals(setOf("org.a"), w.apps.stand.pausiert)
        val ergebnisse = w.protokoll.zeilen.filter { it.art == Zeilenart.SCHRITT }.associate { it.text to it.ergebnis }
        assertEquals(Schrittergebnis.FEHLER.name, ergebnisse["org.b pausieren – von Android abgelehnt"])
        assertEquals(Schrittergebnis.GESETZT.name, ergebnisse["org.a pausieren"])
    }

    @Test
    fun `App-Liste nicht schreibbar - Wirkung steht, Vermerk im Ergebnis und in jeder Schrittzeile`() {
        val w = welt()
        w.apps.schreibenScheitert = true
        val e = w.ausfuehren(pausieren("org.a")) as Ergebnis.Ausgefuehrt
        assertFalse(e.sollBestaetigt)
        assertEquals("App-Liste nicht gespeichert", e.abbruch)
        assertTrue("org.a" in w.pakete.pausiert)
        assertTrue(w.protokoll.zeilen.last().text.contains("App-Liste nicht gespeichert"))
    }

    // --- Ablehnung ------------------------------------------------------------------------------------------------

    @Test
    fun `kritisches Paket wird nie pausiert - L3, genau eine Kopfzeile mit Code`() {
        val w = welt()
        val e = w.ausfuehren(pausieren(Beispiele.VIGIL, "org.a", herkunft = Herkunft.REAKTION))
        val v = assertInstanceOf(Ergebnis.Verweigert::class.java, e)
        assertTrue(Pruefcode.L3_KRITISCHES_PAKET in v.codes) { "${v.codes}" }
        assertTrue(w.pakete.aufrufe.isEmpty())
        assertEquals(Appstand(), w.apps.stand)
        val z = w.protokoll.zeilen.single()
        assertEquals(Vorgangsentscheidung.VERWEIGERT.name, z.ergebnis)
        assertTrue(Pruefcode.L3_KRITISCHES_PAKET.name in z.codes)
    }

    @Test
    fun `nicht lesbare Fakten verweigern jede Verschaerfung an Apps`() {
        val w = PfadWelt(fakten = null)
        val e = w.ausfuehren(pausieren("org.a"))
        assertEquals(listOf(Pruefcode.FAKTEN_UNLESBAR), (e as Ergebnis.Verweigert).codes)
        assertTrue(w.pakete.aufrufe.isEmpty())
    }

    @Test
    fun `ohne bestandenen Selbsttest keine Verschaerfung an Apps (fail-closed)`() {
        val w = welt()
        w.selbsttestBestanden = false
        val e = w.ausfuehren(pausieren("org.a"))
        assertTrue((e as Ergebnis.Verweigert).grund.contains("Selbsttest"))
        assertTrue(w.pakete.aufrufe.isEmpty())
    }

    @Test
    fun `keine oder leere Paketnamen werden verweigert`() {
        val w = welt()
        assertInstanceOf(Ergebnis.Verweigert::class.java, w.ausfuehren(pausieren()))
        assertInstanceOf(Ergebnis.Verweigert::class.java, w.ausfuehren(pausieren("org.a", " ")))
        assertTrue(w.pakete.aufrufe.isEmpty())
        assertEquals(2, w.protokoll.zeilen.size)
    }

    @Test
    fun `vertraute App verliert keine Rechte (E-73) auch nicht durch eine Reaktion`() {
        val w = welt()
        w.apps.stand = Appstand(vertraut = setOf("org.a"))
        w.pakete.gewaehrt["org.a"] = setOf(kamera)
        val e = w.ausfuehren(Auftrag.Rechte("org.a", null, entziehen = true, herkunft = Herkunft.REAKTION))
        assertTrue((e as Ergebnis.Verweigert).grund.contains("vertraute App"))
        assertTrue(w.pakete.rechteAufrufe.isEmpty())
        assertEquals(setOf(kamera), w.pakete.gewaehrt["org.a"])
    }

    @Test
    fun `Appauftrag-Zweige - Kachel nie, Abgleich und Uebernahme gar nicht, Lockerung nur Oberflaeche`() {
        val w = welt()
        val kachel = w.ausfuehren(pausieren("org.a", herkunft = Herkunft.KACHEL))
        assertEquals(listOf(Pruefcode.KACHEL_NUR_IN_APP), (kachel as Ergebnis.Verweigert).codes)

        val abgleich = w.ausfuehren(pausieren("org.a", herkunft = Herkunft.ABGLEICH))
        assertTrue((abgleich as Ergebnis.Verweigert).grund.contains("ändert keine Apps"))
        val uebernahme = w.ausfuehren(pausieren("org.a", herkunft = Herkunft.UEBERNAHME))
        assertTrue((uebernahme as Ergebnis.Verweigert).grund.contains("ändert keine Apps"))

        val n = w.nachweis()
        val lockernd = w.ausfuehren(freigeben("org.a", herkunft = Herkunft.REAKTION), Freigabe(n))
        assertTrue((lockernd as Ergebnis.Verweigert).grund.contains("schwächt nie ab"))

        assertTrue(w.pakete.aufrufe.isEmpty())
        assertEquals(4, w.protokoll.zeilen.size)
        assertTrue(w.protokoll.zeilen.all { it.ergebnis == Vorgangsentscheidung.VERWEIGERT.name })
        // Der Nachweis der abgelehnten Lockerung ist unverbraucht und gilt für die Oberfläche.
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(freigeben("org.a"), Freigabe(n)))
    }

    // --- Nachweispflicht --------------------------------------------------------------------------------------------

    @Test
    fun `Freigeben ohne Nachweis - BrauchtFrischePin, nichts geaendert, Zeile BRAUCHT_FRISCHE_PIN`() {
        val w = welt()
        w.pakete.pausiert += "org.a"
        val e = w.ausfuehren(freigeben("org.a"))
        assertEquals(Ergebnis.BrauchtFrischePin(emptySet()), e)
        assertTrue("org.a" in w.pakete.pausiert)
        assertEquals(Vorgangsentscheidung.BRAUCHT_FRISCHE_PIN.name, w.protokoll.zeilen.single().ergebnis)
    }

    @Test
    fun `Freigeben mit Nachweis - Freigabeliste, Schrittzeile als Lockerung, Nachweis nur einmal`() {
        val w = welt()
        w.pakete.pausiert += "org.a"
        val n = w.nachweis()
        val e = w.ausfuehren(freigeben("org.a"), Freigabe(n)) as Ergebnis.Ausgefuehrt
        assertTrue(e.sollBestaetigt)
        assertEquals(setOf("org.a"), w.apps.stand.freigegeben)
        assertFalse("org.a" in w.pakete.pausiert)
        assertEquals(false, w.protokoll.zeilen.last().an)
        w.pakete.pausiert += "org.a"
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(freigeben("org.a"), Freigabe(n)))
        assertTrue("org.a" in w.pakete.pausiert)
    }

    @Test
    fun `Rechte zurueckgeben und Vertrauen schenken brauchen den Nachweis`() {
        val w = welt()
        val zurueck = Auftrag.Rechte("org.a", null, entziehen = false, herkunft = Herkunft.OBERFLAECHE)
        val vertrauen = Auftrag.Vertrauen("org.a", vertraut = true, herkunft = Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(zurueck))
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(vertrauen))
        assertTrue(w.pakete.rechteAufrufe.isEmpty())
        assertTrue(w.apps.stand.vertraut.isEmpty())
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(vertrauen, Freigabe(w.nachweis())))
        assertEquals(setOf("org.a"), w.apps.stand.vertraut)
    }

    @Test
    fun `abgelaufener oder verbrauchter Nachweis loest nicht`() {
        val w = welt()
        w.pakete.pausiert += "org.a"
        for (art in listOf(NachweisArt.ABGELAUFEN, NachweisArt.VERBRAUCHT, NachweisArt.ALTE_EPOCHE)) {
            val e = w.ausfuehren(freigeben("org.a"), Freigabe(w.nachweis(art)))
            assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, e) { "$art" }
        }
        assertTrue("org.a" in w.pakete.pausiert)
    }

    // --- Protokollierung --------------------------------------------------------------------------------------------

    @Test
    fun `W-09 Protokollausfall beim Kopf - Verschaerfung wirkt trotzdem, Ergebnis vermerkt ihn`() {
        val w = welt()
        w.protokoll.fehlerAb = 1
        val e = w.ausfuehren(pausieren("org.a"))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
        assertTrue(e.protokollAusfall)
        assertTrue("org.a" in w.pakete.pausiert)
    }

    @Test
    fun `Protokollausfall verbraucht den Nachweis einer Lockerung nicht`() {
        val w = welt()
        w.pakete.pausiert += "org.a"
        val n = w.nachweis()
        w.protokoll.fehlerAb = 1
        val e = w.ausfuehren(freigeben("org.a"), Freigabe(n))
        assertTrue(e.protokollAusfall)
        assertInstanceOf(Ergebnis.Abgebrochen::class.java, e)
        assertTrue("org.a" in w.pakete.pausiert)
        w.protokoll.fehlerAb = null
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(freigeben("org.a"), Freigabe(n)))
        assertFalse("org.a" in w.pakete.pausiert)
    }

    @Test
    fun `Protokollausfall bei einer Ablehnung bleibt eine Ablehnung, wird aber vermerkt`() {
        val w = welt()
        w.protokoll.fehlerAb = 1
        val e = w.ausfuehren(pausieren("org.a", herkunft = Herkunft.KACHEL))
        assertInstanceOf(Ergebnis.Verweigert::class.java, e)
        assertTrue(e.protokollAusfall)
        assertEquals(listOf(Pruefcode.KACHEL_NUR_IN_APP), (e as Ergebnis.Verweigert).codes)
    }

    @Test
    fun `Protokollausfall bei den Schrittzeilen - Wirkung bleibt, Ergebnis vermerkt ihn`() {
        val w = welt()
        w.protokoll.fehlerAb = 2 // Kopf ok, erste Schrittzeile scheitert
        val e = w.ausfuehren(pausieren("org.a", "org.b")) as Ergebnis.Ausgefuehrt
        assertTrue(e.protokollAusfall)
        assertTrue(e.sollBestaetigt)
        assertEquals(setOf("org.a", "org.b"), w.apps.stand.pausiert)
    }

    @Test
    fun `aufeinanderfolgende Vorgaenge haben verschiedene Kennungen, auch bei gleicher Laufuhr`() {
        val w = welt()
        w.ausfuehren(pausieren("org.a"))
        w.ausfuehren(pausieren("org.b"))
        w.ausfuehren(pausieren("org.c", herkunft = Herkunft.KACHEL))
        val kennungen = w.protokoll.zeilen.filter { it.art == Zeilenart.VORGANG }.map { it.vorgang }
        assertEquals(3, kennungen.toSet().size) { "$kennungen" }
        assertNotEquals(kennungen[0], kennungen[1])
    }

    // --- Pro-App-Menü: Nutzer-Pausieren, Merker, Protokoll-Härtung --------------------------------------------------

    @Test
    fun `Nutzer pausiert ohne PIN (Verschaerfung), Freigeben braucht weiter den Nachweis`() {
        val w = welt()
        val e = w.ausfuehren(pausieren("org.a"))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
        assertEquals(setOf("org.a"), w.apps.stand.pausiert)
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(freigeben("org.a")))
        assertTrue("org.a" in w.pakete.pausiert)
    }

    @Test
    fun `Einzelrecht verweigern ohne PIN, zurueckgeben nur mit PIN - nur das eine Recht`() {
        val w = welt()
        val kontakte = "android.permission.READ_CONTACTS"
        w.pakete.gewaehrt["org.a"] = setOf(kamera, kontakte)
        val weg = Auftrag.Rechte("org.a", setOf(kontakte), entziehen = true, herkunft = Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(weg))
        assertEquals(mapOf("org.a" to setOf(kontakte)), w.apps.stand.entzogen)
        assertEquals(setOf(kamera), w.pakete.gewaehrt["org.a"])
        val zurueck = Auftrag.Rechte("org.a", setOf(kontakte), entziehen = false, herkunft = Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(zurueck))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(zurueck, Freigabe(w.nachweis())))
        assertTrue(w.apps.stand.entzogen.isEmpty())
        assertEquals(mapOf("org.a" to setOf(kontakte)), w.apps.stand.zurueckgegeben)
    }

    @Test
    fun `Sensorrecht zurueckgeben - DEFAULT mit PIN, gemerkt als zurueckgegeben, Entzug hebt es auf`() {
        val w = welt()
        w.pakete.gewaehrt["org.a"] = setOf(kamera)
        w.ausfuehren(Auftrag.Rechte("org.a", null, entziehen = true, herkunft = Herkunft.REAKTION))
        assertEquals(mapOf("org.a" to setOf(kamera)), w.apps.stand.entzogen)
        val zurueck = Auftrag.Rechte("org.a", setOf(kamera), entziehen = false, herkunft = Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, w.ausfuehren(zurueck))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(zurueck, Freigabe(w.nachweis())))
        assertTrue(w.apps.stand.entzogen.isEmpty())
        assertEquals(mapOf("org.a" to setOf(kamera)), w.apps.stand.zurueckgegeben)
        // Der Nutzer erteilt es in Android; eine Reaktion (Ereignis) darf erneut entziehen – dann gilt die Ausnahme
        // nicht mehr.
        w.pakete.gewaehrt["org.a"] = setOf(kamera)
        w.ausfuehren(Auftrag.Rechte("org.a", null, entziehen = true, herkunft = Herkunft.REAKTION))
        assertEquals(mapOf("org.a" to setOf(kamera)), w.apps.stand.entzogen)
        assertTrue(w.apps.stand.zurueckgegeben.isEmpty())
    }

    @Test
    fun `Merker - nach bestaetigtem Ruecklesen geloescht, nach Fehler bleibt er stehen`() {
        val w = welt()
        w.ausfuehren(pausieren("org.a"))
        assertTrue(w.apps.stand.offen.isEmpty())
        w.pakete.nichtPausierbar = setOf("org.b")
        w.ausfuehren(pausieren("org.a", "org.b"))
        assertEquals(setOf("org.b#AUSFUEHREN"), w.apps.stand.offen)
        assertEquals(setOf("org.a"), w.apps.stand.pausiert)
    }

    @Test
    fun `Merker - Rechte, Fehler am Geraet laesst den Merker des Rechts stehen`() {
        val w = welt()
        w.pakete.gewaehrt["org.a"] = setOf(kamera)
        w.ausfuehren(Auftrag.Rechte("org.a", null, entziehen = true, herkunft = Herkunft.REAKTION))
        assertTrue(w.apps.stand.offen.isEmpty())
        w.pakete.wirft = true
        w.ausfuehren(Auftrag.Rechte("org.b", setOf(kamera), entziehen = true, herkunft = Herkunft.REAKTION))
        assertEquals(setOf("org.b#RECHT#$kamera"), w.apps.stand.offen)
    }

    @Test
    fun `gewaehlte Rechte - Android lehnt eines ab, Schritt ist ABWEICHUNG und dessen Merker bleibt`() {
        val w = welt()
        val mikro = "android.permission.RECORD_AUDIO"
        w.pakete.gewaehrt["org.a"] = setOf(kamera, mikro)
        w.pakete.nichtEntziehbar = setOf(mikro)
        val auftrag = Auftrag.Rechte("org.a", setOf(kamera, mikro), entziehen = true, herkunft = Herkunft.OBERFLAECHE)
        val e = w.ausfuehren(auftrag)
        assertFalse((e as Ergebnis.Ausgefuehrt).sollBestaetigt) { "Teilablehnung ist nie ein bestätigter Erfolg" }
        assertEquals(mapOf("org.a" to setOf(kamera)), w.apps.stand.entzogen)
        assertEquals(setOf("org.a#RECHT#$mikro"), w.apps.stand.offen)
        val schritt = w.protokoll.zeilen.single { it.art == Zeilenart.SCHRITT }
        assertEquals(Schrittergebnis.ABWEICHUNG.name, schritt.ergebnis)
    }

    @Test
    fun `gewaehlte Rechte - Ruecklesen nicht moeglich ist UNLESBAR, Merker bleibt`() {
        val w = welt()
        var lesbar = true
        val fake = w.pakete
        val geraet = object : Paketgeraet by fake {
            override fun rechtVerweigert(paket: String, recht: String): Boolean? =
                if (lesbar) fake.rechtVerweigert(paket, recht) else null
        }
        fake.gewaehrt["org.a"] = setOf(kamera)
        val pfad = Paketpfad(w.protokoll, w.uhr, w.pin, SelbsttestStand { true }, Paketumgebung(geraet, w.apps))
        lesbar = false
        val auftrag = Auftrag.Rechte("org.a", setOf(kamera), entziehen = true, herkunft = Herkunft.REAKTION)
        pfad.ausfuehren(auftrag, Freigabe.KEINE, FaktenQuelle { Beispiele.fakten() })
        assertEquals(setOf("org.a#RECHT#$kamera"), w.apps.stand.offen)
        val schritt = w.protokoll.zeilen.single { it.art == Zeilenart.SCHRITT }
        assertEquals(Schrittergebnis.UNLESBAR.name, schritt.ergebnis)
    }

    @Test
    fun `Zurueckgeben - bleibt ein Recht verweigert, bleibt es in der Liste entzogen`() {
        val w = welt()
        val kontakte = "android.permission.READ_CONTACTS"
        w.pakete.verweigert["org.a"] = setOf(kontakte)
        w.apps.stand = Appstand(entzogen = mapOf("org.a" to setOf(kontakte)))
        val geraet = object : Paketgeraet by w.pakete {
            // Android nimmt das DEFAULT an, das Recht bleibt aber verweigert (kein Beleg).
            override fun rechte(paket: String, rechte: Set<String>?, entziehen: Boolean) =
                Result.success(emptySet<String>())
        }
        val pfad = Paketpfad(w.protokoll, w.uhr, w.pin, SelbsttestStand { true }, Paketumgebung(geraet, w.apps))
        val auftrag = Auftrag.Rechte("org.a", setOf(kontakte), entziehen = false, herkunft = Herkunft.OBERFLAECHE)
        val e = pfad.ausfuehren(auftrag, Freigabe(w.nachweis()), FaktenQuelle { Beispiele.fakten() })
        assertFalse((e as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertEquals(mapOf("org.a" to setOf(kontakte)), w.apps.stand.entzogen)
        assertEquals(setOf("org.a#RECHT#$kontakte"), w.apps.stand.offen)
    }

    @Test
    fun `B-1 Zurueckgeben - Android gibt FINE und COARSE zusammen zurueck, die Liste folgt dem Geraet`() {
        val w = welt()
        val fein = "android.permission.ACCESS_FINE_LOCATION"
        val grob = "android.permission.ACCESS_COARSE_LOCATION"
        val kontakte = "android.permission.READ_CONTACTS"
        w.pakete.verweigert["org.a"] = setOf(fein, grob, kontakte)
        w.apps.stand = Appstand(entzogen = mapOf("org.a" to setOf(fein, grob, kontakte)))
        val geraet = object : Paketgeraet by w.pakete {
            // Wie Android: FINE auf DEFAULT setzt auch COARSE auf DEFAULT (POLICY_FIXED fällt weg).
            override fun rechte(paket: String, rechte: Set<String>?, entziehen: Boolean): Result<Set<String>> {
                val r = w.pakete.rechte(paket, rechte, entziehen)
                if (!entziehen &&
                    rechte == setOf(fein)) w.pakete.verweigert[paket] = w.pakete.verweigert[paket].orEmpty() - grob
                return r
            }
        }
        val pfad = Paketpfad(w.protokoll, w.uhr, w.pin, SelbsttestStand { true }, Paketumgebung(geraet, w.apps))
        val auftrag = Auftrag.Rechte("org.a", setOf(fein), entziehen = false, herkunft = Herkunft.OBERFLAECHE)
        val e = pfad.ausfuehren(auftrag, Freigabe(w.nachweis()), FaktenQuelle { Beispiele.fakten() })
        assertTrue((e as Ergebnis.Ausgefuehrt).sollBestaetigt)
        // COARSE ist nicht mehr „von Vigil entzogen“, sondern zurückgegeben (Wächter #15 entzieht es nicht erneut);
        // das nicht berührte Recht bleibt entzogen. Erteilt wird nie.
        assertEquals(mapOf("org.a" to setOf(kontakte)), w.apps.stand.entzogen)
        assertEquals(mapOf("org.a" to setOf(fein, grob)), w.apps.stand.zurueckgegeben)
        val schritt = w.protokoll.zeilen.single { it.art == Zeilenart.SCHRITT }
        assertTrue("mit zurückgegeben: [ACCESS_COARSE_LOCATION]" in schritt.text) { schritt.text }
    }

    @Test
    fun `Merker steht schon vor der Wirkung im Speicher`() {
        val w = welt()
        var beiWirkung: Set<String>? = null
        val geraet = object : Paketgeraet by FakePaketgeraet() {
            override fun pausieren(pakete: Set<String>, an: Boolean): Result<Set<String>> {
                beiWirkung = w.apps.stand.offen
                return Result.success(emptySet())
            }
        }
        val pfad = Paketpfad(w.protokoll, w.uhr, w.pin, SelbsttestStand { true }, Paketumgebung(geraet, w.apps))
        val e = pfad.ausfuehren(pausieren("org.a"), Freigabe.KEINE, FaktenQuelle { Beispiele.fakten() })
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
        assertEquals(setOf("org.a#AUSFUEHREN"), beiWirkung)
    }

    @Test
    fun `Protokoll - mehr als drei Pakete nur als Zahl, Rechte als Kurzname, nie ein Anzeigename`() {
        val w = welt()
        w.ausfuehren(pausieren("org.a", "org.b", "org.c", "org.d"))
        val kopf = w.protokoll.zeilen.first { it.art == Zeilenart.VORGANG }
        assertEquals("Apps (4 Pakete): pausieren", kopf.text)
        val klein = Auftrag.Rechte("org.a", setOf(kamera), entziehen = true, herkunft = Herkunft.REAKTION)
        assertEquals("Apps [org.a]: Rechte entziehen [CAMERA]", Paketpfad.beschreibung(klein))
        val fuenf = (1..5).map { "x.R$it" }.toSet()
        val viele = Auftrag.Rechte("org.a", fuenf, entziehen = true, herkunft = Herkunft.REAKTION)
        assertEquals("Apps [org.a]: Rechte entziehen (5 Rechte)", Paketpfad.beschreibung(viele))
    }
}
