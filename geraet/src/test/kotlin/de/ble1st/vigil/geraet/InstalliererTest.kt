package de.ble1st.vigil.geraet

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.update.Paketstand
import de.ble1st.vigil.kern.update.Sitzungsstatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

/**
 * `:geraet/Installierer` unter Robolectric (`ShadowPackageInstaller`, M7): Session anlegen, die Kopie schreiben und
 * Hash 2 der **geschriebenen** Bytes liefern, offene Sessions zählen (L7-Fakt), verwerfen; Ergebnis-Extras → Status.
 */
@RunWith(AndroidJUnit4::class)
class InstalliererTest {
    private val app: Context = ApplicationProvider.getApplicationContext()

    private fun installierer() = Installierer(app) { _, _ -> error("commit ist hier nicht Teil des Tests") }

    @Test
    fun `Session oeffnen, schreiben liefert Hash 2, zaehlt als offen, verwerfen`() {
        val datei = File(app.filesDir, "kandidat.apk").apply { writeBytes(ByteArray(10_000) { it.toByte() }) }
        val erwartet = MessageDigest.getInstance("SHA-256").digest(datei.readBytes())
            .joinToString("") { "%02X".format(it) }
        val i = installierer()
        assertEquals(0, i.offeneSitzungen())
        val s = i.sitzung { datei }
        val id = s.oeffnen(Paketstand(app.packageName, 8, "x", setOf("AA")), datei.length())
        assertEquals(1, i.offeneSitzungen())
        assertEquals(erwartet, s.schreiben(id))
        s.verwerfen(id)
        assertEquals(0, i.offeneSitzungen())
    }

    @Test
    fun `installierte App lesbar, Archiv ohne Datei unlesbar`() {
        val i = installierer()
        assertEquals(app.packageName, i.installiert()?.paket)
        assertNull(i.archiv(File(app.filesDir, "gibt-es-nicht.apk")))
    }

    @Test
    fun `Ergebnis-Extras - jeder unbekannte Status ist ein Fehlschlag, Ziel aus den eigenen Extras`() {
        val b = Bundle().apply {
            putInt(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_SUCCESS)
            putInt(PackageInstaller.EXTRA_SESSION_ID, 7)
            putLong(Installierer.EXTRA_ZIEL_VC, 8)
            putString(Installierer.EXTRA_ZIEL_NAME, "0.7.1")
        }
        val e = Installierer.ergebnis(b)
        assertEquals(Sitzungsstatus.ERFOLG, e.status)
        assertEquals(7, e.sessionId)
        assertEquals(8L, e.zielVersionCode)
        assertEquals(Sitzungsstatus.FEHLGESCHLAGEN, Installierer.ergebnis(Intent().extras).status)
        val bestaetigung = Installierer.status(PackageInstaller.STATUS_PENDING_USER_ACTION)
        assertEquals(Sitzungsstatus.NUTZERAKTION_VERLANGT, bestaetigung)
        assertEquals(Sitzungsstatus.FEHLGESCHLAGEN, Installierer.status(4711))
        assertTrue(Sitzungsstatus.entries.size >= 9)
    }
}
