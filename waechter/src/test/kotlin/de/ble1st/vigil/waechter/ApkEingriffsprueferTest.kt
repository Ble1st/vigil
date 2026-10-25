package de.ble1st.vigil.waechter

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.waechter.App
import de.ble1st.vigil.kern.waechter.Eingriffsbefund
import de.ble1st.vigil.kern.waechter.Eingriffsprobe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * **F-Eingriffswerkzeuge (1.1.0):** Manifest-Metadaten und Zip-Verzeichnis der Basis- und Split-APKs – Frida-Gadget im
 * Konfigurations-Split, Xposed-Modul (Metadaten, `META-INF/xposed/`), LSPatch, unauffällig, unlesbar.
 */
@RunWith(AndroidJUnit4::class)
class ApkEingriffsprueferTest {
    @get:Rule
    val ordner = TemporaryFolder()

    private val kontext: Application = ApplicationProvider.getApplicationContext()
    private var meta: Set<String>? = emptySet()
    private val pruefer = ApkEingriffspruefer(kontext) { meta }

    private fun apk(name: String, vararg eintraege: String): String {
        val f = ordner.newFile(name)
        ZipOutputStream(f.outputStream()).use { z ->
            eintraege.forEach { n ->
                z.putNextEntry(ZipEntry(n))
                z.write(byteArrayOf(1, 2, 3))
                z.closeEntry()
            }
        }
        return f.path
    }

    private fun app(vararg apks: String) = App("x.y", "X", false, apks = apks.toList())

    private fun befunde(r: Eingriffsprobe): Map<Eingriffsbefund, String> = (r as Eingriffsprobe.Gelesen).befunde

    @Test
    fun `Frida-Gadget im Konfigurations-Split, Xposed-Modul aus Metadaten und libxposed-Eintrag`() {
        val basis = apk("base.apk", "AndroidManifest.xml", "classes.dex", "META-INF/xposed/java_init.list")
        val split = apk("split_config.arm64_v8a.apk", "lib/arm64-v8a/libfrida-gadget.so", "lib/arm64-v8a/libc++.so")
        meta = setOf("xposedmodule", "com.google.android.gms.version")
        val b = befunde(pruefer.pruefen(app(basis, split)))
        assertEquals(setOf(Eingriffsbefund.FRIDA_GADGET, Eingriffsbefund.XPOSED_MODUL), b.keys)
        assertEquals("APK-Eintrag lib/arm64-v8a/libfrida-gadget.so", b[Eingriffsbefund.FRIDA_GADGET])
        // Metadaten gehen dem Zip-Eintrag als Beleg vor (eine Quelle je Befund).
        assertEquals("Manifest-Eintrag xposedmodule", b[Eingriffsbefund.XPOSED_MODUL])
        meta = emptySet()
        assertEquals(
            "APK-Eintrag META-INF/xposed/java_init.list",
            befunde(pruefer.pruefen(app(basis, split)))[Eingriffsbefund.XPOSED_MODUL],
        )
    }

    @Test
    fun `LSPatch und unauffaellige App`() {
        val lspatch = apk("lspatch.apk", "classes.dex", "assets/lspatch/config.json", "assets/lspatch/loader.dex")
        assertEquals(setOf(Eingriffsbefund.LSPATCH), befunde(pruefer.pruefen(app(lspatch))).keys)
        val sauber = apk("sauber.apk", "classes.dex", "lib/x86_64/libapp.so", "assets/frida.txt", "res/raw/x")
        assertTrue(befunde(pruefer.pruefen(app(sauber))).isEmpty())
    }

    @Test
    fun `unlesbar - Manifest, keine APK, fehlende Datei, kaputtes Zip`() {
        val gut = apk("gut.apk", "classes.dex")
        meta = null
        assertEquals(Eingriffsprobe.Unlesbar("Manifest"), pruefer.pruefen(app(gut)))
        meta = emptySet()
        assertEquals(Eingriffsprobe.Unlesbar("keine APK bekannt"), pruefer.pruefen(app()))
        assertEquals(Eingriffsprobe.Unlesbar("APK nicht lesbar"), pruefer.pruefen(app("/gibt/es/nicht.apk")))
        val kaputt = ordner.newFile("kaputt.apk").also { it.writeText("kein Zip") }
        assertTrue(pruefer.pruefen(app(kaputt.path)) is Eingriffsprobe.Unlesbar)
    }

    @Test
    fun `Metadaten-Leser - unbekanntes Paket ist nicht lesbar, Systembau-Leser liefert Werte`() {
        assertEquals(null, ApkEingriffspruefer.metadatenLeser(kontext)("gibt.es.nicht"))
        val bau = SystembauLeser().lesen()
        assertTrue(bau.tags != null && bau.typ != null)
    }
}
