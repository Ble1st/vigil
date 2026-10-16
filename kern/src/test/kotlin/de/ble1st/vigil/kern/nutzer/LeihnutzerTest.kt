package de.ble1st.vigil.kern.nutzer

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.SCHRITT
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Leihnutzer: Zulässigkeit (rein) und der Start-Ablauf gegen ein Fake-Gerät. */
class LeihnutzerTest {
    private val gut = Nutzerlage(
        deviceOwner = true,
        hauptnutzer = true,
        mehrnutzer = true,
        nutzerAnzahl = 1,
        hoechstens = null,
        status = Leihnutzerstatus.KEINER,
        nutzerwechselGesperrt = false,
        kioskAktiv = false,
        addUserImSoll = true,
    )

    private fun nicht(l: Nutzerlage, name: String = "") =
        (Leihnutzerregel.pruefen(l, name) as? Leihnutzerurteil.Nicht)?.hindernis

    @Test
    fun `erlaubt legt an - auch mit add_user im Soll (Device Owner umgeht die Restriktion)`() {
        assertEquals(
            Leihnutzerurteil.Erlaubt(Leihnutzerschritt.ANLEGEN, "Gast"),
            Leihnutzerregel.pruefen(gut, "  "),
        )
        assertEquals(
            Leihnutzerurteil.Erlaubt(Leihnutzerschritt.ANLEGEN, "Werkstatt"),
            Leihnutzerregel.pruefen(gut.copy(addUserImSoll = false), " Werkstatt "),
        )
    }

    @Test
    fun `Mehrnutzer-Faehigkeit, Rolle und Hauptnutzer`() {
        assertEquals(Leihnutzerhindernis.KEIN_MEHRNUTZER, nicht(gut.copy(mehrnutzer = false)))
        assertEquals(Leihnutzerhindernis.KEIN_DEVICE_OWNER, nicht(gut.copy(deviceOwner = false)))
        assertEquals(Leihnutzerhindernis.NICHT_HAUPTNUTZER, nicht(gut.copy(hauptnutzer = false, deviceOwner = false)))
    }

    @Test
    fun `unlesbar ist nie erlaubt (fail-closed)`() {
        assertEquals(Leihnutzerhindernis.LAGE_UNLESBAR, nicht(gut.copy(mehrnutzer = null)))
        assertEquals(Leihnutzerhindernis.LAGE_UNLESBAR, nicht(gut.copy(status = null)))
        assertEquals(Leihnutzerhindernis.LAGE_UNLESBAR, nicht(gut.copy(kioskAktiv = null)))
        assertEquals(Leihnutzerhindernis.LAGE_UNLESBAR, nicht(Leihnutzerstart.UNLESBAR))
    }

    @Test
    fun `Nutzerlimit - bekannt und erreicht, unbekannte Anzahl bei bekanntem Limit`() {
        assertEquals(Leihnutzerhindernis.NUTZERLIMIT, nicht(gut.copy(hoechstens = 1, nutzerAnzahl = 1)))
        assertEquals(Leihnutzerhindernis.NUTZERLIMIT, nicht(gut.copy(hoechstens = 4, nutzerAnzahl = null)))
        assertNull(nicht(gut.copy(hoechstens = 4, nutzerAnzahl = 1)))
        assertNull(nicht(gut.copy(hoechstens = null, nutzerAnzahl = null)))
    }

    @Test
    fun `vorhandener eigener Leihnutzer wird nicht verdoppelt, ein fremder Nutzer sperrt`() {
        val v = Leihnutzerregel.pruefen(gut.copy(status = Leihnutzerstatus.VORHANDEN, nutzerAnzahl = 2), "")
        assertEquals(Leihnutzerschritt.WECHSELN, (v as Leihnutzerurteil.Erlaubt).schritt)
        // Limit erreicht, aber der Leihnutzer ist schon da – Wechseln geht.
        val a = Leihnutzerregel.pruefen(gut.copy(status = Leihnutzerstatus.AKTIV, nutzerAnzahl = 2, hoechstens = 2), "")
        assertEquals(Leihnutzerschritt.WECHSELN, (a as Leihnutzerurteil.Erlaubt).schritt)
        assertEquals(Leihnutzerhindernis.ANDERER_NUTZER, nicht(gut.copy(status = Leihnutzerstatus.FREMD)))
    }

    @Test
    fun `Kiosk und Nutzerwechsel-Sperre - ohne Rueckweg kein Start`() {
        assertEquals(Leihnutzerhindernis.KIOSK_AKTIV, nicht(gut.copy(kioskAktiv = true)))
        assertEquals(Leihnutzerhindernis.NUTZERWECHSEL_GESPERRT, nicht(gut.copy(nutzerwechselGesperrt = true)))
    }

    @Test
    fun `Name - Vorgabe, Grenze, Steuerzeichen, einzeilig`() {
        assertEquals("Gast", Leihnutzerregel.name(""))
        assertEquals("a".repeat(Leihnutzerregel.NAME_MAX), Leihnutzerregel.name("a".repeat(Leihnutzerregel.NAME_MAX)))
        assertNull(Leihnutzerregel.name("a".repeat(Leihnutzerregel.NAME_MAX + 1)))
        assertNull(Leihnutzerregel.name("Gast\nZwei"))
        assertNull(Leihnutzerregel.name("Ga\u0000st"))
        assertEquals(Leihnutzerhindernis.NAME_UNGUELTIG, nicht(gut, "x\ny"))
    }

    @Test
    fun `Grundschutz ist klein und fest - nie USB-Uebertragung (nur der Hauptnutzer darf sie setzen)`() {
        assertEquals(3, Leihnutzerregel.GRUNDSCHUTZ.size)
        assertTrue("no_usb_file_transfer" !in Leihnutzerregel.GRUNDSCHUTZ)
        assertTrue("no_add_user" !in Leihnutzerregel.GRUNDSCHUTZ)
    }

    @Test
    fun `Ereignisart - Hinweis, Reaktion nur Melden`() {
        assertEquals(Meldestufe.HINWEIS, Ereignisart.LEIHNUTZER.stufe)
        assertEquals(setOf(Aktion.MELDEN), Reaktionstabelle.erlaubt(Ereignisart.LEIHNUTZER))
        assertTrue(Ereignisart.LEIHNUTZER in Reaktionstabelle.AUSNAHMEN_GRUNDMENGE)
    }

    // --- Ablauf ---

    private class FakeGeraet(
        var lage: Nutzerlage,
        var ablehnung: Systemablehnung? = null,
        var wechselOk: Boolean = true,
    ) : Leihnutzergeraet {
        val aufrufe = mutableListOf<String>()

        override fun lage(): Nutzerlage = lage

        override fun anlegen(name: String): Systemablehnung? {
            aufrufe += "anlegen $name"
            if (ablehnung == null) lage = lage.copy(status = Leihnutzerstatus.VORHANDEN)
            return ablehnung
        }

        override fun wechseln(): Boolean {
            aufrufe += "wechseln"
            return wechselOk
        }
    }

    private object Uhr0 : Uhr {
        override fun wandMs(): Long = 1_000L

        override fun laufMs(): Long = 2_000L
    }

    private fun ablauf(g: FakeGeraet, ereignisse: MutableList<Ereignis>, kiosk: Boolean = false) =
        Leihnutzerstart(g, Uhr0, { it.copy(kioskAktiv = kiosk, addUserImSoll = true) }, { ereignisse += it })

    @Test
    fun `Start legt an, wechselt und meldet beide Schritte - nie den Namen`() {
        val g = FakeGeraet(gut.copy(kioskAktiv = null))
        val ev = mutableListOf<Ereignis>()
        assertEquals(Leihnutzerergebnis.Gestartet(angelegt = true), ablauf(g, ev).starten("Grenze"))
        assertEquals(listOf("anlegen Grenze", "wechseln"), g.aufrufe)
        assertEquals(listOf("angelegt", "gestartet"), ev.map { it.nutzlast[SCHRITT] })
        assertTrue(ev.all { it.art == Ereignisart.LEIHNUTZER && "Grenze" !in it.nutzlast.values })
    }

    @Test
    fun `nicht zulaessig - kein Systemaufruf, kein Ereignis`() {
        val g = FakeGeraet(gut)
        val ev = mutableListOf<Ereignis>()
        val e = ablauf(g, ev, kiosk = true).starten("")
        assertEquals(Leihnutzerergebnis.NichtMoeglich(Leihnutzerhindernis.KIOSK_AKTIV), e)
        assertTrue(g.aufrufe.isEmpty() && ev.isEmpty())
    }

    @Test
    fun `Android lehnt ab - Limit oder anderer Grund, nichts gewechselt`() {
        val ev = mutableListOf<Ereignis>()
        val g = FakeGeraet(gut, ablehnung = Systemablehnung(true, "Fehlercode 6"))
        assertEquals(
            Leihnutzerergebnis.NichtMoeglich(Leihnutzerhindernis.NUTZERLIMIT, "Fehlercode 6"),
            ablauf(g, ev).starten(""),
        )
        val h = FakeGeraet(gut, ablehnung = Systemablehnung(false, "SecurityException"))
        assertEquals(
            Leihnutzerergebnis.NichtMoeglich(Leihnutzerhindernis.SYSTEM_ABGELEHNT, "SecurityException"),
            ablauf(h, ev).starten(""),
        )
        assertTrue(ev.isEmpty() && "wechseln" !in g.aufrufe + h.aufrufe)
    }

    @Test
    fun `Wechsel scheitert nach dem Anlegen - angelegt ohne Wechsel, der vorhandene wird beim naechsten Mal genutzt`() {
        val ev = mutableListOf<Ereignis>()
        val g = FakeGeraet(gut, wechselOk = false)
        assertEquals(Leihnutzerergebnis.AngelegtOhneWechsel, ablauf(g, ev).starten(""))
        assertEquals(listOf("angelegt"), ev.map { it.nutzlast[SCHRITT] })
        g.wechselOk = true
        assertEquals(Leihnutzerergebnis.Gestartet(angelegt = false), ablauf(g, ev).starten(""))
        assertEquals(1, g.aufrufe.count { it.startsWith("anlegen") })
    }

    @Test
    fun `Lesefehler - alles unlesbar, kein Start`() {
        val g = object : Leihnutzergeraet {
            override fun lage(): Nutzerlage = error("Binder")

            override fun anlegen(name: String): Systemablehnung? = error("darf nicht laufen")

            override fun wechseln(): Boolean = error("darf nicht laufen")
        }
        val s = Leihnutzerstart(g, Uhr0, { it }, {})
        assertEquals(Leihnutzerstart.UNLESBAR, s.lage())
        assertEquals(Leihnutzerergebnis.NichtMoeglich(Leihnutzerhindernis.LAGE_UNLESBAR), s.starten(""))
    }
}
