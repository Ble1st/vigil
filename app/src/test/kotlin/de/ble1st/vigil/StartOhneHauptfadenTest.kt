package de.ble1st.vigil

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * M5-Gesamttest Befund 2 und M6-D1 Befund 3 (ANR beim Prozessstart): `VigilApplication.onCreate` verdrahtet nur,
 * die Dienste (Dateien, Keystore, Zufall) entstehen auf dem Strang; der Device-Admin-Empfänger reiht nur ein;
 * WorkManager hat keinen Default-Initializer mehr im gemischten Manifest.
 */
@RunWith(AndroidJUnit4::class)
class StartOhneHauptfadenTest {
    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()

    private fun strangLeer(a: VigilApplication) {
        val fertig = CountDownLatch(1)
        a.strang.einreihen { fertig.countDown() }
        assertTrue("Strang hängt", fertig.await(STRANG_S, TimeUnit.SECONDS))
    }

    @Test
    fun `Dienste werden nicht auf dem Hauptfaden gebaut`() {
        strangLeer(app)
        strangLeer(app)
        assertEquals(false, app.bauImHauptfaden)
    }

    @Test
    fun `onCreate kehrt unter 100 ms zurueck und baut nichts auf dem Hauptfaden`() {
        val neu = VigilApplication()
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
            .apply { isAccessible = true }
            .invoke(neu, app.baseContext)
        val beginn = System.nanoTime()
        neu.onCreate()
        val ms = (System.nanoTime() - beginn) / NANOS_JE_MS
        assertTrue("onCreate dauerte $ms ms", ms < GRENZE_MS)
        strangLeer(neu)
        assertEquals("Dienste auf dem Strang gebaut", false, neu.bauImHauptfaden)
    }

    @Test
    fun `Device-Admin-Empfaenger kehrt unter 100 ms zurueck`() {
        val e = VigilDeviceAdminReceiver()
        val beginn = System.nanoTime()
        e.onReceive(app, Intent(DeviceAdminReceiver.ACTION_DEVICE_ADMIN_ENABLED))
        e.onReceive(app, Intent("android.app.action.SECURITY_LOGS_AVAILABLE"))
        val ms = (System.nanoTime() - beginn) / NANOS_JE_MS
        assertTrue("onReceive dauerte $ms ms", ms < GRENZE_MS)
    }

    /** Das gemischte Manifest (Ausgabe von `processDebugMainManifest`) enthält den WorkManager-Initializer nicht. */
    @Test
    fun `kein WorkManager-Default-Initializer im gemischten Manifest`() {
        val quelle = File("src/main/AndroidManifest.xml").readText()
        assertTrue("tools:node=remove fehlt", Regex(INITIALIZER_ENTFERNT).containsMatchIn(quelle))
        val gemischt = File("build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml")
        if (gemischt.exists()) {
            val text = gemischt.readText()
            assertTrue("WorkManagerInitializer im gemischten Manifest", "WorkManagerInitializer" !in text)
        }
    }

    private companion object {
        const val STRANG_S = 30L
        const val GRENZE_MS = 100L
        const val NANOS_JE_MS = 1_000_000L
        const val INITIALIZER_ENTFERNT =
            """androidx\.work\.WorkManagerInitializer"\s+android:value="androidx\.startup"\s+tools:node="remove""""
    }
}

/** M6-D2 Befund 3: vor dem Abschluss der Einführung keine Export-Erinnerung (Schritt 3 verlangt den Export). */
@RunWith(AndroidJUnit4::class)
class ErinnerungNachEinfuehrungTest {
    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()

    @Test
    fun `Export-Erinnerung schweigt bis zum Abschluss der Einfuehrung`() {
        val fertig = CountDownLatch(1)
        var text: String? = null
        app.strang.einreihen {
            text = app.dienste.export.erinnerungPruefen()
            fertig.countDown()
        }
        assertTrue(fertig.await(30, TimeUnit.SECONDS))
        assertEquals(Exportdienst.EINFUEHRUNG_OFFEN, text)
    }

    /** M6-Gesamttest Befund 1: Wochenlauf und Ausweg-Lage schweigen ebenso bis zum Abschluss der Einführung. */
    @Test
    fun `Wochenlauf und Ausweg-Zeile schweigen bis zum Abschluss der Einfuehrung`() {
        val fertig = CountDownLatch(1)
        var text: String? = null
        app.strang.einreihen {
            text = app.dienste.bericht.wochenlauf()
            fertig.countDown()
        }
        assertTrue(fertig.await(30, TimeUnit.SECONDS))
        assertEquals(Berichtdienst.EINFUEHRUNG_OFFEN, text)
        val lage = kotlinx.coroutines.runBlocking { app.dienste.bedienung.lage() }
        assertEquals(null, lage.auswegPruefbar)
        assertEquals(false, lage.auswegRot)
        assertEquals(emptyList<Any>(), app.dienste.daten.berichte.berichte().orEmpty())
    }
}
