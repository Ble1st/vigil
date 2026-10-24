package de.ble1st.vigil.laufzeit

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.laufzeit.anker.Anker
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Verteiler
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Application mit Laufzeit für den Prozessanker; der Strang führt sofort aus (Test). */
class TestWirt : Application(), LaufzeitWirt {
    val ereignisse: MutableList<Ereignis> = mutableListOf()
    override val laufzeit: Laufzeit by lazy {
        val strang = VigilStrang()
        Laufzeit(strang, Verteiler({ it() }) { e -> ereignisse += e }) { error("im Anker-Test nicht gebraucht") }
    }
}

/**
 * Prozessanker (Plan §2.8, Inventur #51/#52): `onCreate` meldet alle dynamischen Empfänger und Beobachter an,
 * `onDestroy` wieder ab; SCREEN_OFF/USER_PRESENT werden als Systemereignis verteilt und erzeugen ihre Ereignisart.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = TestWirt::class)
class AnkerTest {
    private val app = ApplicationProvider.getApplicationContext<TestWirt>()

    private fun unsereAktionen(): List<String> = shadowOf(app).registeredReceivers
        .flatMap { w -> w.intentFilter.actionsIterator().asSequence().toList() }
        .filter { it in Anker.AKTIONEN }

    @Test
    fun `onCreate meldet alle Empfaenger und Beobachter an, onDestroy meldet ab`() {
        val ctl = Robolectric.buildService(VigilAdminService::class.java).create()
        val dienst = ctl.get()
        // 4 Empfänger: System, Pakete, Datenträger sowie exportiert USER_PRESENT/SIM_STATE_CHANGED (Fix 0.8.4);
        // 6 Settings- (seit B-5 auch AUTO_TIME) + 4 Kennungs-Beobachter, dazu AppOps (Overlay), Konten,
        // Datenträger, (M5 Dl. 3) der Netz-Rückruf und (N18) der Audio-Modus, soweit Robolectric sie kennt (M4 Dl. 3).
        assertEquals("4 Empfänger", 4, dienst.angemeldet.first)
        assertTrue("10 bis 15 Beobachter: ${dienst.angemeldet.second}", dienst.angemeldet.second in 10..15)
        val autoZeit = Settings.Global.getUriFor(Settings.Global.AUTO_TIME)
        val zeitBeobachter = shadowOf(dienst.contentResolver).getContentObservers(autoZeit)
        assertEquals("B-5: AUTO_TIME beobachtet", 1, zeitBeobachter.size)
        val geraetename = Settings.Global.getUriFor(Settings.Global.DEVICE_NAME)
        assertEquals(1, shadowOf(dienst.contentResolver).getContentObservers(geraetename).size)
        assertEquals(Anker.AKTIONEN, unsereAktionen().toSet())
        val resolver = shadowOf(dienst.contentResolver)
        val adb = Settings.Global.getUriFor(Settings.Global.ADB_ENABLED)
        val bedienung = Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        assertEquals(1, resolver.getContentObservers(adb).size)
        assertEquals(1, resolver.getContentObservers(bedienung).size)

        ctl.destroy()
        assertEquals(0 to 0, dienst.angemeldet)
        assertTrue("abgemeldet", unsereAktionen().isEmpty())
        assertEquals(0, resolver.getContentObservers(adb).size)
        assertEquals(0, resolver.getContentObservers(bedienung).size)
    }

    @Test
    fun `nur USER_PRESENT und SIM_STATE_CHANGED sind exportiert registriert, alle anderen nicht`() {
        val ctl = Robolectric.buildService(VigilAdminService::class.java).create()
        val wrappers = shadowOf(app).registeredReceivers.filter { w ->
            w.intentFilter.actionsIterator().asSequence().any { it in Anker.AKTIONEN }
        }
        assertEquals(4, wrappers.size)
        wrappers.forEach { w ->
            val aktionen = w.intentFilter.actionsIterator().asSequence().toSet()
            val erwartet =
                if (aktionen.any { it == Intent.ACTION_USER_PRESENT || it == Anker.SIM_ZUSTAND }) {
                    Context.RECEIVER_EXPORTED
                } else {
                    Context.RECEIVER_NOT_EXPORTED
                }
            assertEquals("flags für $aktionen", erwartet, w.flags)
        }
        ctl.destroy()
    }

    @Test
    fun `Bildschirm aus und Entsperren werden verteilt und erzeugen ihre Ereignisart, andere nur gezaehlt`() {
        val ctl = Robolectric.buildService(VigilAdminService::class.java).create()
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        app.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        // Seit M6 Dl. 3 reiht der Anker auf dem Strang ein (die Laufzeit entsteht erst dort): Strang abwarten.
        val fertig = CountDownLatch(1)
        app.strang.einreihen { fertig.countDown() }
        assertTrue(fertig.await(10, TimeUnit.SECONDS))
        val v = app.laufzeit.verteiler
        assertEquals(1L, v.signalzaehler()[Signal.BILDSCHIRM_AUS])
        assertEquals(1L, v.signalzaehler()[Signal.ENTSPERRT])
        assertEquals(1L, v.signalzaehler()[Signal.ZEITZONE_GEAENDERT])
        assertEquals(listOf(Ereignisart.BILDSCHIRM_AUS, Ereignisart.ENTSPERRT), app.ereignisse.map { it.art })
        assertEquals(1L, v.ereigniszaehler()[Ereignisart.ENTSPERRT])
        ctl.destroy()
    }

    @Test
    fun `Paket-Update zaehlt nur als ersetzt, nicht als entfernt und neu`() {
        fun paket(aktion: String, ersetzt: Boolean) = Intent(aktion, android.net.Uri.parse("package:de.beispiel"))
            .putExtra(Intent.EXTRA_REPLACING, ersetzt)
        assertEquals(null, Anker.signal(paket(Intent.ACTION_PACKAGE_REMOVED, true)))
        assertEquals(null, Anker.signal(paket(Intent.ACTION_PACKAGE_ADDED, true)))
        assertEquals(Signal.PAKET_ERSETZT, Anker.signal(paket(Intent.ACTION_PACKAGE_REPLACED, true))?.first)
        val neu = Anker.signal(paket(Intent.ACTION_PACKAGE_ADDED, false))
        assertEquals(Signal.PAKET_NEU to mapOf("paket" to "de.beispiel"), neu)
    }

    @Test
    fun `Strang arbeitet seriell in Einreihungsreihenfolge und ueberlebt eine Ausnahme`() {
        val strang = VigilStrang()
        val folge = java.util.Collections.synchronizedList(mutableListOf<Int>())
        val fertig = CountDownLatch(1)
        repeat(200) { i ->
            strang.einreihen {
                if (i == 50) error("absichtlich")
                folge += i
            }
        }
        strang.einreihen { fertig.countDown() }
        assertTrue(fertig.await(10, TimeUnit.SECONDS))
        assertEquals((0 until 200).filter { it != 50 }, folge.toList())
        assertEquals(42, runBlocking { strang.warten(5_000) { 42 } })
        assertTrue(
            "nie der Hauptfaden",
            runBlocking { strang.warten(5_000) { Looper.myLooper() != Looper.getMainLooper() } } == true,
        )
    }
}
