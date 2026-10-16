package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.waechter.Browserhaertung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pro-App-Menü in `:geraet`: Mobilfunkdaten-Sperrliste und Browser-Restriktionen über [Pakete] sowie die
 * Übersetzung Werte ↔ Bündel ([Browserbuendel]) ohne Android-Laufzeit.
 */
class PaketeMobilBrowserTest {
    private val z = FakeDpmZugriff()
    private val p = Pakete(z)

    /** Merkt die Aufrufe wie ein `Bundle` (Typ je Schlüssel). */
    private class Merker : Buendelziel {
        val werte = sortedMapOf<String, Pair<String, Any>>()

        override fun wahrheit(schluessel: String, wert: Boolean) {
            werte[schluessel] = "boolean" to wert
        }

        override fun zahl(schluessel: String, wert: Int) {
            werte[schluessel] = "int" to wert
        }

        override fun text(schluessel: String, wert: String) {
            werte[schluessel] = "string" to wert
        }
    }

    @Test
    fun `Mobilfunkdaten - ganze Liste schreiben, Ablehnung zurueck, nicht lesbar ist null`() {
        z.mobildatenAbgelehnt += "org.b"
        assertEquals(setOf("org.b"), p.mobildatenSchreiben(setOf("org.a", "org.b")).getOrThrow())
        assertEquals(setOf("org.a"), p.mobildatenListe())
        z.lesenWirft = true
        assertNull(p.mobildatenListe())
        z.lesenWirft = false
        z.deviceOwner = false
        assertTrue(p.mobildatenSchreiben(emptySet()).isFailure)
        assertEquals(setOf("org.a"), z.mobildaten)
    }

    @Test
    fun `Browser - Profil schreiben und lesen, Fremdwert wird nie geschrieben`() {
        val chrome = "com.android.chrome"
        p.browserSchreiben(chrome, Browserhaertung.CHROME_PROFIL).getOrThrow()
        assertEquals(Browserhaertung.CHROME_PROFIL, p.browserRestriktionen(chrome))
        val mitFremd = Browserhaertung.CHROME_PROFIL + ("Liste" to Fremdwert("String[]"))
        assertTrue(p.browserSchreiben(chrome, mitFremd).isFailure)
        assertEquals(Browserhaertung.CHROME_PROFIL, z.appRestriktionen.getValue(chrome))
        z.lesenWirft = true
        assertNull(p.browserRestriktionen(chrome))
    }

    @Test
    fun `Uebersetzung - jeder Profilwert mit seinem Bundle-Typ, unbekannte Typen als Fremdwert`() {
        val m = Merker()
        Browserbuendel.uebertragen(Browserhaertung.CHROME_PROFIL, m)
        assertEquals(Browserhaertung.CHROME_PROFIL.keys, m.werte.keys)
        assertEquals("boolean" to false, m.werte["PasswordManagerEnabled"])
        assertEquals("int" to 3, m.werte["DefaultGeolocationSetting"])
        assertEquals("string" to "force_enabled", m.werte["HttpsOnlyMode"])

        val gelesen = mapOf<String, Any?>("A" to true, "B" to 2, "C" to "x", "D" to 5L, "E" to null)
        val werte = Browserbuendel.lesen(gelesen.keys) { gelesen[it] }
        assertEquals(mapOf("A" to true, "B" to 2, "C" to "x", "D" to Fremdwert("Long")), werte)

        val leer = Merker()
        val fehler = runCatching { Browserbuendel.uebertragen(werte, leer) }.exceptionOrNull()
        assertTrue(fehler is IllegalArgumentException)
        assertTrue("nie ein halb gefülltes Bündel", leer.werte.isEmpty())
    }
}
