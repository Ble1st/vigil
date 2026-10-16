package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.ports.Appstand
import de.ble1st.vigil.kern.waechter.App
import de.ble1st.vigil.kern.waechter.AppAbgleich
import de.ble1st.vigil.kern.waechter.AppPruefungWaechter
import de.ble1st.vigil.kern.waechter.Appbindung
import de.ble1st.vigil.kern.waechter.Appquellen
import de.ble1st.vigil.kern.waechter.Appregel
import de.ble1st.vigil.kern.waechter.Appregister
import de.ble1st.vigil.kern.waechter.Appsicht
import de.ble1st.vigil.kern.waechter.Appzustand
import de.ble1st.vigil.kern.waechter.WaechterWelt
import de.ble1st.vigil.testing.Beispiele
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * System-Apps im Pro-App-Menü: Pausieren über den einen Pfad (L3 schützt die kritischen Pakete unverändert),
 * Android-Ablehnung mit klarer Schrittzeile, kein Rechte-Verweigern, Soll-Abgleich und Merker bleiben.
 */
class SystemAppsPfadTest {
    private fun welt() = PfadWelt(fakten = Beispiele.fakten())

    private fun pausieren(p: String) = Auftrag.Pakete(setOf(p), pausieren = true, herkunft = Herkunft.OBERFLAECHE)

    @Test
    fun `Einstellungen pausieren wird von L3 verweigert, nichts am Geraet`() {
        val w = welt()
        val e = w.ausfuehren(pausieren("com.android.settings"))
        assertInstanceOf(Ergebnis.Verweigert::class.java, e)
        assertTrue(Pruefcode.L3_KRITISCHES_PAKET in (e as Ergebnis.Verweigert).codes)
        assertTrue(w.pakete.aufrufe.isEmpty())
    }

    @Test
    fun `vorinstallierte App pausieren wirkt, Android-Ablehnung ist FEHLER mit klarer Schrittzeile`() {
        val w = welt()
        assertTrue((w.ausfuehren(pausieren("com.google.android.youtube")) as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertTrue("com.google.android.youtube" in w.pakete.pausiert)
        w.pakete.nichtPausierbar = setOf("com.android.chrome")
        val e = w.ausfuehren(pausieren("com.android.chrome")) as Ergebnis.Ausgefuehrt
        assertEquals("Wirkung fehlgeschlagen: com.android.chrome", e.abbruch)
        val s = w.protokoll.zeilen.last { it.art == Zeilenart.SCHRITT }
        assertEquals(Schrittergebnis.FEHLER.name, s.ergebnis)
        assertEquals("com.android.chrome pausieren – von Android abgelehnt", s.text)
        assertEquals(setOf("com.android.chrome#AUSFUEHREN"), w.apps.stand.offen)
    }

    @Test
    fun `System-App - Pausieren und Mobilfunkdaten waehlbar, Rechte verweigern nicht`() {
        val kamera = "android.permission.CAMERA"
        val s = Appsicht(
            "com.google.android.youtube", false, false, false, false, setOf(kamera), setOf(kamera), emptySet(),
            system = true,
        )
        val z = Appregister.zeilen(s)
        assertEquals(setOf(Appzustand.VERBOTEN), z.single { it.regel == Appregel.AUSFUEHREN }.waehlbar)
        assertEquals(setOf(Appzustand.VERBOTEN), z.single { it.regel == Appregel.MOBILDATEN }.waehlbar)
        assertTrue(z.single { it.regel == Appregel.RECHT }.waehlbar.isEmpty())
        // Ein früher entzogenes Recht lässt sich zurückgeben (Lockerung, PIN).
        val entzogen = Appregister.zeilen(s.copy(entzogen = setOf("android.permission.READ_CONTACTS")))
        assertEquals(setOf(Appzustand.STANDARD), entzogen.single {
            it.parameter?.endsWith("CONTACTS") == true
        }.waehlbar)
    }

    @Test
    fun `Soll-Abgleich pausiert eine System-App erneut, Werksversion nach Update-Deinstallation behaelt den Merker`() {
        val yt = App(paket = "com.google.android.youtube", name = "YouTube", system = true)
        val pfad = welt()
        val w = WaechterWelt()
        val apps = listOf(yt)
        val q = Appquellen({ apps }, { pfad.apps.lesen() }, Beispiele.VIGIL, {}) { f ->
            pfad.apps.schreiben(f(pfad.apps.lesen()))
        }
        val pruefung =
            AppPruefungWaechter(q, w.umgebung, AppAbgleich(pfad.pakete, q, w.umgebung, { pfad.ausfuehren(it) }))
        pfad.apps.stand = Appstand(pausiert = setOf(yt.paket), offen = setOf("${yt.paket}#AUSFUEHREN"))
        // Update deinstalliert: Werksversion bleibt installiert (Paketname gleich), die Pausierung ging verloren.
        val gepflegt = Appbindung.pflegen(pfad.apps.stand, apps)
        assertEquals(setOf(yt.paket), gepflegt.pausiert)
        assertEquals(setOf("${yt.paket}#AUSFUEHREN"), gepflegt.offen)
        assertNull(pruefung.laufen().ausfall)
        assertTrue(yt.paket in pfad.pakete.pausiert)
        assertTrue(pfad.apps.stand.offen.isEmpty()) { "Merker erst nach belegtem Rücklesen gelöscht" }
    }
}
