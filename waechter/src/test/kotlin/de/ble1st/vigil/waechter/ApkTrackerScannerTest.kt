package de.ble1st.vigil.waechter

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.waechter.App
import de.ble1st.vigil.kern.waechter.Scanergebnis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Tracker-Scan: APK als Zip mit synthetischen DEX-Dateien (Basis + Split), Zeitgrenze, kaputte Dateien. */
@RunWith(AndroidJUnit4::class)
class ApkTrackerScannerTest {
    @get:Rule
    val ordner = TemporaryFolder()

    private val scanner = ApkTrackerScanner { 0L }

    /** Minimale DEX-Datei: Kopf, string_ids, type_ids, Zeichenketten (wie `DexBauer` in `:kern`). */
    private fun dex(vararg typen: String): ByteArray {
        val kopf = 0x70
        val typOff = kopf + 4 * typen.size
        val datenOff = typOff + 4 * typen.size
        val daten = java.io.ByteArrayOutputStream()
        val versatz = typen.map { t ->
            val off = datenOff + daten.size()
            daten.write(t.length) // ULEB128 (< 128)
            daten.write(t.toByteArray(Charsets.ISO_8859_1))
            daten.write(0)
            off
        }
        val b = ByteArray(datenOff + daten.size())
        fun u4(o: Int, w: Int) = (0 until 4).forEach { b[o + it] = (w ushr (8 * it)).toByte() }
        "dex\n035".toByteArray(Charsets.ISO_8859_1).copyInto(b)
        u4(0x20, b.size)
        u4(0x24, kopf)
        u4(0x28, 0x12345678)
        u4(0x38, typen.size)
        u4(0x3C, kopf)
        u4(0x40, typen.size)
        u4(0x44, typOff)
        versatz.forEachIndexed { i, o -> u4(kopf + 4 * i, o) }
        typen.indices.forEach { i -> u4(typOff + 4 * i, i) }
        daten.toByteArray().copyInto(b, datenOff)
        return b
    }

    private fun apk(name: String, vararg eintraege: Pair<String, ByteArray>): String {
        val f = ordner.newFile(name)
        ZipOutputStream(f.outputStream()).use { z ->
            eintraege.forEach { (n, inhalt) ->
                z.putNextEntry(ZipEntry(n))
                z.write(inhalt)
                z.closeEntry()
            }
        }
        return f.path
    }

    private fun app(vararg apks: String) = App("x.y", "X", false, apks = apks.toList())

    @Test
    fun `Basis und Split, mehrere classes-DEX, nur Wurzel-DEX zaehlen`() {
        val basis = apk(
            "base.apk",
            "classes.dex" to dex("Ljava/lang/Object;", "Lcom/appsflyer/AppsFlyerLib;"),
            "classes2.dex" to dex("Lio/sentry/Sentry;"),
            "assets/classes.dex" to dex("Lcom/flurry/Agent;"), // kein ART-DEX
            "AndroidManifest.xml" to ByteArray(4),
        )
        val split = apk("split.apk", "classes.dex" to dex("Lcom/google/android/gms/ads/AdView;"))
        val r = scanner.scannen(app(basis, split), Long.MAX_VALUE)
        assertEquals(Scanergebnis.Gefunden(setOf("appsflyer", "sentry", "google_admob")), r)
    }

    @Test
    fun `ohne Tracker leer, ohne DEX und kaputt unlesbar, keine APK unlesbar`() {
        val leer = app(apk("a.apk", "classes.dex" to dex("La/B;")))
        assertEquals(Scanergebnis.Gefunden(emptySet()), scanner.scannen(leer, 1))
        assertTrue(scanner.scannen(app(apk("b.apk", "res/x" to ByteArray(1))), 1) is Scanergebnis.Unlesbar)
        assertTrue(scanner.scannen(app(apk("c.apk", "classes.dex" to ByteArray(10))), 1) is Scanergebnis.Unlesbar)
        val kaputt = ordner.newFile("d.apk").apply { writeBytes(ByteArray(64) { 1 }) }
        assertTrue(scanner.scannen(app(kaputt.path), 1) is Scanergebnis.Unlesbar)
        assertTrue(scanner.scannen(app(), 1) is Scanergebnis.Unlesbar)
        assertTrue(scanner.scannen(app(File(ordner.root, "fehlt.apk").path), 1) is Scanergebnis.Unlesbar)
    }

    @Test
    fun `B-6 - die Groessengrenze zaehlt nur die DEX, nicht Ressourcen und Bibliotheken`() {
        val code = dex("Lcom/appsflyer/A;")
        val gross = apk(
            "g.apk",
            "classes.dex" to code,
            "lib/arm64-v8a/libgross.so" to ByteArray(200_000) { (it % 251).toByte() },
            "assets/daten.bin" to ByteArray(100_000) { (it % 13).toByte() },
        )
        val knapp = ApkTrackerScanner(maxDexBytes = code.size.toLong()) { 0L }
        assertEquals(Scanergebnis.Gefunden(setOf("appsflyer")), knapp.scannen(app(gross), Long.MAX_VALUE))
        val zuKlein = ApkTrackerScanner(maxDexBytes = code.size.toLong() - 1) { 0L }
        assertEquals(Scanergebnis.ZuGross, zuKlein.scannen(app(gross), Long.MAX_VALUE))
    }

    @Test
    fun `Zeitgrenze erreicht - Zeitende`() {
        val p = apk("e.apk", "classes.dex" to dex("Lcom/appsflyer/A;"))
        assertEquals(Scanergebnis.Zeitende, ApkTrackerScanner { 100L }.scannen(app(p), 50L))
    }

    @Test
    fun `Bluetooth-Leser ohne Recht ist nicht lesbar (Ausfall), nie leer`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(android.Manifest.permission.BLUETOOTH_CONNECT)
        assertNull(BluetoothLeser(app).lesen())
    }
}
