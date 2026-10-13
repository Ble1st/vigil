package de.ble1st.vigil.ui.suche

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.ui.schutz.Richtlinientexte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** Index aus den echten Ressourcen: Vollständigkeit der Stichwörter (de/en) und Suchbeispiele aus dem Konzept. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h2400dp-xhdpi")
class SuchindexTest {
    private val kontext: Context get() = ApplicationProvider.getApplicationContext()

    private val stand = Richtlinienstand(sollAn = true, weichtAb = false, unterstuetzt = true)

    private fun ids(text: String, k: Context = kontext) =
        Suchindex.bauen(k).suche(Suchzustand(text = text)) { stand }.map { it.id.wert }

    private fun englisch(): Context {
        val c = Configuration(kontext.resources.configuration)
        c.setLocale(Locale.ENGLISH)
        return kontext.createConfigurationContext(c)
    }

    @Test
    fun `jede Katalog-ID hat Stichwoerter in de und en`() {
        assertEquals(Katalog.ids.map { it.wert }.toSet(), Suchindex.STICHWORT_RESSOURCEN.keys)
        assertEquals(Katalog.ids.map { it.wert }.toSet(), Richtlinientexte.ids)
        Katalog.ids.forEach { id ->
            listOf("de", "en").forEach { sprache ->
                val w = Suchindex.stichwoerter(kontext, id.wert, sprache)
                assertTrue("${id.wert}/$sprache: mindestens 2 Stichwörter, ist $w", w.size >= 2)
                assertTrue("${id.wert}/$sprache: Stichwort zu kurz", w.all { it.length >= 2 })
                val leer = w.filter { Suchnormalisierung.normalisiere(it).isEmpty() }
                assertTrue("${id.wert}/$sprache: Stichwort nicht normalisierbar: $leer", leer.isEmpty())
            }
        }
    }

    @Test
    fun `Titel bleiben je Sprache eindeutig`() {
        listOf(kontext, englisch()).forEach { k ->
            val titel = Katalog.ids.map { Suchnormalisierung.normalisiere(k.getString(Richtlinientexte.zu(it)!!.name)) }
            assertEquals(titel.size, titel.toSet().size)
        }
    }

    @Test
    fun `Stichwoerter der anderen Sprache sind in jeder Sprachumgebung durchsuchbar`() {
        // „werksreset“ steht nur deutsch, „developer options“ nur englisch.
        assertEquals("factory_reset", ids("werksreset", englisch()).first())
        assertEquals("debugging", ids("developer options").first())
    }

    @Test
    fun `Beispiele aus dem Konzept deutsch`() {
        assertEquals("debugging", ids("adb").first())
        assertEquals("cellular_2g", ids("2g").first())
        val bt = ids("bluetooth")
        assertTrue(bt.indexOf("bluetooth") < bt.indexOf("bluetooth_sharing"))
        assertEquals("bluetooth", bt.first())
        val kamera = ids("kamera")
        assertTrue(kamera.containsAll(listOf("camera_dpm", "keyguard_disable_secure_camera")))
        val usb = ids("usb")
        val usbIds = listOf("usb_file_transfer", "usb_autolock_on_screen_off", "usb_data_signaling", "usb_otg")
        assertTrue(usb.containsAll(usbIds))
        assertTrue(ids("xyzxyz").isEmpty())
        // „sperren“ allein dominiert nicht: mit einem echten Wort entscheidet nur dieses.
        assertEquals(ids("kamera"), ids("sperren kamera"))
        // Tippfehler.
        assertEquals("bluetooth", ids("bluetoth").first())
        assertTrue(ids("kammera").contains("camera_dpm"))
        assertTrue(ids("kamer").contains("camera_dpm"))
        // Wächter, Schreibweisen.
        val waechter = listOf("failed_attempts_guard", "user_ca_watch", "permission_guard")
        assertTrue(ids("Wächter").containsAll(waechter))
        assertTrue(ids("WAECHTER").containsAll(waechter))
    }

    @Test
    fun `Beispiele englisch`() {
        val en = englisch()
        assertEquals("factory_reset", ids("factory reset", en).first())
        assertEquals("debugging", ids("adb", en).first())
        assertEquals("cellular_2g", ids("2g", en).first())
        assertTrue(ids("camera", en).containsAll(listOf("camera_dpm", "keyguard_disable_secure_camera")))
        assertTrue(ids("wächter", en).containsAll(listOf("failed_attempts_guard", "user_ca_watch", "permission_guard")))
    }

    @Test
    fun `Ergebnis ist deterministisch und Teilmenge des Katalogs`() {
        val a = ids("sperren")
        assertEquals(a, ids("sperren"))
        assertTrue(a.all { KatalogId(it) in Katalog.ids })
        assertEquals(Katalog.ids.size, ids("").size)
    }
}
