package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.PAKET
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Installer-Herkunft: Positivliste, Grundlinie je Paket, Wechsel = Warnung, „als bekannt bestätigen“, Ausfall. */
class InstallerHerkunftTest {
    private val eigen = "de.ble1st.vigil"
    private val welt = WaechterWelt()
    private var apps: List<App>? = emptyList()
    private val w = InstallerHerkunftWaechter({ apps }, eigen, welt.umgebung)

    private fun app(paket: String, installer: String?, system: Boolean = false) =
        App(paket, "App $paket", system, herkunft = Installerherkunft(installer, installer, null))

    private fun merkmal(paket: String): Herkunftsmerkmal? =
        welt.linien.g.von(Waechter.INSTALLER_HERKUNFT)?.namen?.get(paket)?.let(Herkunftsmerkmal::lesen)

    @Test
    fun `Positivliste - Stores der Vorgabe vertraut, adb, Paketinstaller und andere Stores fremd`() {
        listOf(
            "org.fdroid.fdroid", "org.fdroid.basic", "com.looker.droidify", "com.machiav3lli.fdroid",
            "dev.imranr.obtainium", "com.aurora.store", "com.android.vending", "de.ble1st.vigil",
        ).forEach { assertTrue(Herkunftsliste.vertraut(Installerherkunft(it), eigen), it) }
        listOf(null, "com.google.android.packageinstaller", "com.android.shell", "com.sec.android.app.samsungapps")
            .forEach { assertFalse(Herkunftsliste.vertraut(Installerherkunft(it), eigen), "$it") }
        assertTrue(Herkunftsliste.vertraut(Installerherkunft("de.ble1st.vigil.debug"), "de.ble1st.vigil.debug"))
    }

    @Test
    fun `erster Lauf - Grundlinie ohne Ereignis, offene Befunde stehen trotzdem fest`() {
        apps = listOf(app("a.fdroid", "org.fdroid.fdroid"), app("b.adb", null), app("sys", null, system = true))
        val b = w.laufen()
        assertEquals(0, b.ereignisse)
        assertTrue(welt.ereignisse.isEmpty())
        val g = welt.linien.g.von(Waechter.INSTALLER_HERKUNFT)!!
        assertEquals(setOf("a.fdroid", "b.adb"), g.bekannt) // System-Apps nie
        assertEquals(setOf("b.adb"), g.gemeldet)
        assertTrue(welt.zustaende().single().contains("davon 1 fremder Herkunft"))
    }

    @Test
    fun `neue App fremder Herkunft - ein HINWEIS, danach still`() {
        apps = listOf(app("a.play", "com.android.vending"))
        w.laufen()
        apps = apps!! + app("neu.sideload", "com.google.android.packageinstaller")
        assertEquals(1, w.laufen().ereignisse)
        val e = welt.ereignisse.single()
        assertEquals(Ereignisart.INSTALLER_AUFFAELLIG, e.art)
        assertEquals(Meldestufe.HINWEIS, e.stufe)
        assertEquals("neu.sideload", e.nutzlast[PAKET])
        assertEquals(Herkunftsbefund.FREMD.text, e.nutzlast[BEFUND])
        assertEquals(0, w.laufen().ereignisse)
    }

    @Test
    fun `Installer-Wechsel - WARNUNG, bleibt offen, ein weiterer Wechsel meldet erneut`() {
        apps = listOf(app("x.app", "org.fdroid.fdroid"))
        w.laufen()
        apps = listOf(app("x.app", "com.aurora.store"))
        w.laufen()
        val e = welt.ereignisse.single()
        assertEquals(Meldestufe.WARNUNG, e.stufe)
        assertEquals(Herkunftsbefund.GEWECHSELT.text, e.nutzlast[BEFUND])
        assertTrue(e.nutzlast.getValue("detail").contains("org.fdroid.fdroid → com.aurora.store"))
        assertEquals("org.fdroid.fdroid", merkmal("x.app")!!.grundlinie) // Grundlinie bleibt bis zur Bestätigung
        assertEquals(0, w.laufen().ereignisse)
        apps = listOf(app("x.app", "dev.imranr.obtainium"))
        assertEquals(1, w.laufen().ereignisse)
        apps = listOf(app("x.app", null)) // Wechsel zu adb: Wechsel + fremd
        val arten = run {
            welt.ereignisse.clear()
            w.laufen()
            welt.ereignisse.map { it.nutzlast[BEFUND] }.toSet()
        }
        assertEquals(setOf(Herkunftsbefund.GEWECHSELT.text, Herkunftsbefund.FREMD.text), arten)
    }

    @Test
    fun `als bekannt bestaetigen - kein Befund mehr, bis sich der Installer wieder aendert`() {
        apps = listOf(app("y.app", "com.example.store"))
        w.laufen()
        assertTrue(w.bestaetigen("y.app", "Test"))
        assertTrue(welt.zustaende().last().contains("als bekannt bestätigt (Test): y.app"))
        val g = welt.linien.g.von(Waechter.INSTALLER_HERKUNFT)!!
        assertFalse("y.app" in g.gemeldet)
        assertTrue(merkmal("y.app")!!.bestaetigt)
        assertEquals(0, w.laufen().ereignisse)
        assertFalse("y.app" in welt.linien.g.von(Waechter.INSTALLER_HERKUNFT)!!.gemeldet)
        apps = listOf(app("y.app", "com.android.vending"))
        assertEquals(1, w.laufen().ereignisse)
        assertEquals(Meldestufe.WARNUNG, welt.ereignisse.last().stufe)
        assertFalse(w.bestaetigen("gibt.es.nicht"))
        assertFalse(w.bestaetigen(eigen))
    }

    @Test
    fun `Vigil selbst und deinstallierte Apps`() {
        apps = listOf(app(eigen, null), app("weg.app", "com.android.vending"))
        w.laufen()
        assertFalse(eigen in welt.linien.g.von(Waechter.INSTALLER_HERKUNFT)!!.bekannt)
        apps = listOf(app(eigen, eigen))
        w.laufen()
        assertTrue(welt.ereignisse.isEmpty())
        assertTrue(welt.zustaende().last().contains("nicht mehr installiert: weg.app"))
    }

    @Test
    fun `nicht lesbar ist Ausfall, nie in Ordnung`() {
        apps = null
        assertTrue(w.laufen().ausfall != null)
        apps = emptyList()
        welt.linien.wirft = true
        assertTrue(w.laufen().ausfall != null)
        assertTrue(welt.ausfaelle().isNotEmpty())
    }

    @Test
    fun `Merkmal - Hin und zurueck, kaputt ist null`() {
        val m = Herkunftsmerkmal("a", null, "u", "j", true, setOf(Herkunftsbefund.GEWECHSELT, Herkunftsbefund.FREMD))
        assertEquals(m, Herkunftsmerkmal.lesen(m.text))
        assertEquals(Herkunftsmerkmal(null), Herkunftsmerkmal.lesen(Herkunftsmerkmal(null).text))
        assertEquals(null, Herkunftsmerkmal.lesen("g=a|b=1|m=X"))
        assertEquals(null, Herkunftsmerkmal.lesen("irgendwas"))
    }
}
