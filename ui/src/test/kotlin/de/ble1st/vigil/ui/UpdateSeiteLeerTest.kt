package de.ble1st.vigil.ui

import android.net.Uri
import de.ble1st.vigil.kern.update.Paketstand
import de.ble1st.vigil.kern.update.Updatelage
import de.ble1st.vigil.kern.update.Updateregeln
import de.ble1st.vigil.ui.einstellungen.UpdateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** M7-Gesamttest Befund 3c: Die Seite Update zeigt vor der ersten Auswahl kein früheres (Debug-)Prüfergebnis. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class UpdateSeiteLeerTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val inst = Paketstand("de.ble1st.vigil", 7, "0.7.0", setOf("AA"))

    private fun pruefung(vc: Long) = Updateregeln.pruefen(
        Updatelage(
            "de.ble1st.vigil", inst, inst.copy(versionCode = vc, versionName = "x"), 10, "AB".repeat(32), true, false,
        ),
    )

    @Test
    fun `frueheres Pruefergebnis erscheint erst nach eigener Auswahl, Verwerfen leert`() {
        // Eine Datei wurde vorher (z. B. per Debug-Befehl) geprüft – der Dienst kennt die Prüfung noch.
        val ui = TestOberflaeche().apply { updatepruefung = pruefung(6) }
        val vm = UpdateViewModel(ui).also { it.laden() }
        assertNull("vor der ersten Auswahl kein Ergebnis", vm.stand.value.bild?.pruefung)
        assertEquals("0.7.0", vm.stand.value.bild?.versionName)
        ui.updatepruefung = pruefung(8)
        vm.pruefen(Uri.parse("content://vigil/probe.apk"))
        assertNotNull(vm.stand.value.bild?.pruefung)
        assertEquals(true, vm.stand.value.bild?.pruefung?.erlaubt)
        vm.verwerfen()
        assertNull(vm.stand.value.bild?.pruefung)
    }
}
