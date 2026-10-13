package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.ports.Appistleser
import de.ble1st.vigil.kern.ports.Appstand
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.FakePaketgeraet
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Pro-App-Menü Paket 2: Ist-Rücklesen je Paket, Merker `Appstand.offen`, Abgleich **nur verschärfend** – mit dem
 * echten Änderungspfad, im Lauf der App-Prüfung (Wächter-Gesundheit, W-07).
 */
class AppAbgleichTest {
    /** Der Ist-Leser über den Fake-Geräte-Stand; `wirft` ⇒ nicht lesbar. */
    private class Ist(val g: FakePaketgeraet) : Appistleser {
        override fun pausiert(paket: String): Boolean? = g.pausiert(paket)

        override fun rechtVerweigert(paket: String, recht: String): Boolean? =
            if (g.wirft) null else recht in g.verweigert[paket].orEmpty()
    }

    private class Welt(var apps: List<App>) {
        val pfad = PfadWelt(fakten = Beispiele.fakten())
        val w = WaechterWelt()
        val quellen = Appquellen({ apps }, { pfad.apps.lesen() }, Beispiele.VIGIL, {}) { aendern ->
            pfad.apps.schreiben(aendern(pfad.apps.lesen()))
        }
        val abgleich = AppAbgleich(Ist(pfad.pakete), quellen, w.umgebung, { a -> pfad.ausfuehren(a) })
        val pruefung = AppPruefungWaechter(quellen, w.umgebung, abgleich)
        val stand: Appstand get() = pfad.apps.stand
    }

    private fun app(paket: String, name: String = paket, angefordert: Set<String> = emptySet()) =
        App(paket = paket, name = name, system = false, angefordert = angefordert, gewaehrt = angefordert)

    private val kamera = "android.permission.CAMERA"
    private val kontakte = "android.permission.READ_CONTACTS"

    @Test
    fun `von Hand entpausierte App wird erneut pausiert - Soll-Abweichung, kein Anzeigename im Protokoll`() {
        val welt = Welt(listOf(app("org.a", name = "Geheime Bank-App")))
        welt.pfad.apps.stand = Appstand(pausiert = setOf("org.a"))
        val b = welt.pruefung.laufen()
        assertNull(b.ausfall) { "${b.ausfall}" }
        assertEquals(listOf("pausieren:org.a"), welt.pfad.pakete.aufrufe)
        assertTrue("org.a" in welt.pfad.pakete.pausiert)
        assertEquals(Herkunft.REAKTION, welt.pfad.protokoll.zeilen.first().herkunft)
        val e = welt.w.ereignisse.single { it.art == Ereignisart.SOLL_ABWEICHUNG }
        assertEquals("Pro-App-Regeln", e.nutzlast["ids"])
        val texte = welt.w.befunde.map { it.text } + welt.pfad.protokoll.zeilen.map { it.text }
        assertTrue(texte.none { it.contains("Geheime") }) { "$texte" }
        assertTrue(b.text.contains("1 erneut gesetzt")) { b.text }
        // zweiter Lauf: alles stimmt, nichts mehr zu tun
        welt.pruefung.laufen()
        assertEquals(1, welt.pfad.pakete.aufrufe.size)
    }

    @Test
    fun `Ist strenger als das Soll - ohne Merker unberuehrt, nie gelockert oder uebernommen`() {
        val welt = Welt(listOf(app("org.a")))
        welt.pfad.pakete.pausiert += "org.a"
        val b = welt.pruefung.laufen()
        assertNull(b.ausfall)
        assertTrue(welt.pfad.pakete.aufrufe.isEmpty())
        assertEquals(Appstand(), welt.stand)
        assertTrue("org.a" in welt.pfad.pakete.pausiert)
    }

    @Test
    fun `Merker und Ist strenger - das Soll wird nachgezogen und der Merker geloescht`() {
        val welt = Welt(listOf(app("org.a", angefordert = setOf(kamera, kontakte))))
        welt.pfad.apps.stand = Appstand(offen = setOf("org.a#AUSFUEHREN", "org.a#RECHT#$kamera", "org.a#RECHT"))
        welt.pfad.pakete.pausiert += "org.a"
        welt.pfad.pakete.verweigert["org.a"] = setOf(kamera)
        val b = welt.pruefung.laufen()
        assertNull(b.ausfall) { "${b.ausfall}" }
        assertTrue(welt.pfad.pakete.aufrufe.isEmpty()) { "keine Wirkung am Gerät" }
        assertEquals(setOf("org.a"), welt.stand.pausiert)
        assertEquals(mapOf("org.a" to setOf(kamera)), welt.stand.entzogen)
        assertTrue(welt.stand.offen.isEmpty()) { "${welt.stand.offen}" }
    }

    @Test
    fun `Freigabe und zurueckgegebene Rechte werden nie zurueckgenommen`() {
        val welt = Welt(listOf(app("org.f", angefordert = setOf(kontakte))))
        welt.pfad.apps.stand = Appstand(freigegeben = setOf("org.f"))
        welt.pfad.pakete.pausiert += "org.f" // jemand anderes hat sie wieder pausiert
        val b = welt.pruefung.laufen()
        assertNull(b.ausfall)
        assertTrue(welt.pfad.pakete.aufrufe.isEmpty())
        assertEquals(setOf("org.f"), welt.stand.freigegeben)
        assertTrue("org.f" in welt.pfad.pakete.pausiert)
    }

    @Test
    fun `neu erteiltes Recht wird erneut verweigert, nur dieses`() {
        val welt = Welt(listOf(app("org.a", angefordert = setOf(kamera, kontakte))))
        welt.pfad.apps.stand = Appstand(entzogen = mapOf("org.a" to setOf(kamera)))
        welt.pfad.pakete.gewaehrt["org.a"] = setOf(kamera, kontakte)
        val b = welt.pruefung.laufen()
        assertNull(b.ausfall) { "${b.ausfall}" }
        assertEquals(listOf("entziehen:org.a"), welt.pfad.pakete.aufrufe)
        assertEquals(setOf(kamera), welt.pfad.pakete.verweigert["org.a"])
        assertEquals(setOf(kontakte), welt.pfad.pakete.gewaehrt["org.a"])
        assertEquals(mapOf("org.a" to setOf(kamera)), welt.stand.entzogen)
    }

    @Test
    fun `vertraute App - Rechte werden nicht erneut entzogen (E-73)`() {
        val welt = Welt(listOf(app("org.v", angefordert = setOf(kamera))))
        welt.pfad.apps.stand = Appstand(vertraut = setOf("org.v"), entzogen = mapOf("org.v" to setOf(kamera)))
        val b = welt.pruefung.laufen()
        assertNull(b.ausfall)
        assertTrue(welt.pfad.pakete.rechteAufrufe.isEmpty())
    }

    @Test
    fun `W-07 Ist nicht lesbar ist ein Ausfall, kein Erfolg - der Merker bleibt`() {
        val welt = Welt(listOf(app("org.a")))
        welt.pfad.apps.stand = Appstand(pausiert = setOf("org.a"), offen = setOf("org.a#AUSFUEHREN"))
        welt.pfad.pakete.wirft = true
        val b = welt.pruefung.laufen()
        assertNotNull(b.ausfall)
        assertTrue(b.ausfall.orEmpty().contains("Ist nicht lesbar")) { "${b.ausfall}" }
        assertTrue(welt.w.gesundheit.stand().von(Waechter.APP_PRUEFUNG).faellt)
        assertEquals(setOf("org.a#AUSFUEHREN"), welt.stand.offen)
        welt.pfad.pakete.wirft = false
        welt.pfad.pakete.pausiert += "org.a"
        assertNull(welt.pruefung.laufen().ausfall)
        assertFalse(welt.w.gesundheit.stand().von(Waechter.APP_PRUEFUNG).faellt)
        assertTrue(welt.stand.offen.isEmpty())
    }

    @Test
    fun `Verschaerfung scheitert - Ausfall mit Paketname, Soll und Merker bleiben`() {
        val welt = Welt(listOf(app("org.a")))
        welt.pfad.apps.stand = Appstand(pausiert = setOf("org.a"))
        welt.pfad.pakete.nichtPausierbar = setOf("org.a")
        val b = welt.pruefung.laufen()
        assertTrue(b.ausfall.orEmpty().contains("Verschärfung gescheitert (org.a)")) { "${b.ausfall}" }
        assertEquals(setOf("org.a"), welt.stand.pausiert)
        assertEquals(setOf("org.a#AUSFUEHREN"), welt.stand.offen)
    }

    @Test
    fun `kritisches Paket bleibt unberuehrt - geschuetzt, kein Ausfall, kein Wirkungsaufruf`() {
        val welt = Welt(listOf(app(Beispiele.NOTFALL)))
        welt.pfad.apps.stand = Appstand(pausiert = setOf(Beispiele.NOTFALL))
        val b = welt.pruefung.laufen()
        assertNull(b.ausfall) { "${b.ausfall}" }
        assertTrue(welt.pfad.pakete.aufrufe.isEmpty())
        assertTrue(b.text.contains("1 geschützt")) { b.text }
    }

    @Test
    fun `Liste nicht schreibbar - das Nachziehen wird als Ausfall gemeldet`() {
        val welt = Welt(listOf(app("org.a")))
        welt.pfad.apps.stand = Appstand(offen = setOf("org.a#AUSFUEHREN"))
        welt.pfad.pakete.pausiert += "org.a"
        welt.pfad.apps.schreibenScheitert = true
        val b = welt.pruefung.laufen()
        assertTrue(b.ausfall.orEmpty().contains("nicht schreibbar")) { "${b.ausfall}" }
    }

    @Test
    fun `Deinstallierte App verliert ihren Merker, leere App-Liste aendert nichts`() {
        val welt = Welt(listOf(app("org.da")))
        welt.pfad.apps.stand = Appstand(offen = setOf("org.weg#AUSFUEHREN", "org.da#AUSFUEHREN"))
        val b = welt.pruefung.laufen()
        assertNull(b.ausfall)
        assertEquals(emptySet<String>(), welt.stand.offen)
        // Ohne Apps (unlesbar/leer) kein Abgleich.
        val leer = AppAbgleich(Ist(welt.pfad.pakete), welt.quellen, welt.w.umgebung, { error("nie") })
        assertEquals(Appabgleichsbericht(), leer.abgleichen(emptyList(), Appstand(pausiert = setOf("org.a"))))
    }

    @Test
    fun `der Abgleich ruft nur Verschaerfungen mit Herkunft Reaktion auf`() {
        val welt = Welt(listOf(app("org.a", angefordert = setOf(kamera)), app("org.b")))
        welt.pfad.apps.stand = Appstand(
            pausiert = setOf("org.b"),
            entzogen = mapOf("org.a" to setOf(kamera)),
            freigegeben = setOf("org.c"),
            vertraut = setOf("org.d"),
        )
        welt.pfad.pakete.gewaehrt["org.a"] = setOf(kamera)
        val gesehen = mutableListOf<Auftrag.Appauftrag>()
        val abgleich = AppAbgleich(Ist(welt.pfad.pakete), welt.quellen, welt.w.umgebung, { a ->
            gesehen += a
            welt.pfad.ausfuehren(a)
        })
        val b = abgleich.abgleichen(welt.apps, welt.stand)
        assertNull(b.ausfall)
        assertEquals(2, gesehen.size)
        assertTrue(gesehen.all { it.herkunft == Herkunft.REAKTION && !it.lockert })
    }
}
