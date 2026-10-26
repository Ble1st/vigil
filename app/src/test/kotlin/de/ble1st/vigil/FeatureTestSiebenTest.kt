package de.ble1st.vigil

import android.Manifest
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.geraet.AndroidDpmZugriff
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.automatik.Kioskstand
import de.ble1st.vigil.kern.automatik.Sperrende
import de.ble1st.vigil.kern.automatik.Wachhund
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Nachweisquelle
import de.ble1st.vigil.kern.waechter.Waechter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * **T-B1 (Emulator-Feature-Test 7, 1.1.7), Schluss der Kiosk-Fläche ohne Android:** [Kioskschluss] schließt erst bei
 * „frei“ – gegen einen nachgebildeten `lockTaskModeState`, der nach `stopLockTask()` verzögert auf NONE wechselt
 * (oder nie). Eigenschaft über zufällige Verzögerungen: nie „Fläche geschlossen, Lock Task gesperrt“.
 */
class KioskschlussTest {
    /** Nachgebildeter Hauptfaden mit Uhr (Handler.postDelayed) und `lockTaskModeState`. */
    private class Welt(val nachStop: Int?) {
        var zeit = 0L
        var gesperrt = true
        var stops = 0
        var geschlossen = false
        var gescheitert: String? = null
        var verstoss = false
        private var freiAb: Long? = null
        private val faellig = sortedMapOf<Long, MutableList<() -> Unit>>()

        fun stoppen() {
            stops += 1
            if (nachStop != null && freiAb == null) freiAb = zeit + nachStop * Sperrende.TAKT_MS
        }

        fun spaeter(ms: Long, f: () -> Unit) {
            faellig.getOrPut(zeit + ms) { mutableListOf() } += f
        }

        /** Den Hauptfaden laufen lassen, bis nichts mehr ansteht. */
        fun laufen() {
            while (faellig.isNotEmpty()) {
                val t = faellig.firstKey()
                val fs = faellig.remove(t).orEmpty()
                zeit = t
                if (freiAb?.let { zeit >= it } == true) gesperrt = false
                fs.forEach { it() }
            }
        }

        fun schluss() = Kioskschluss(
            gesperrt = { gesperrt },
            loesen = ::stoppen,
            spaeter = ::spaeter,
            schliessen = {
                if (gesperrt) verstoss = true
                geschlossen = true
            },
            gescheitert = { gescheitert = it },
        )
    }

    @Test
    fun `schon frei - sofort geschlossen, kein stopLockTask`() {
        val w = Welt(nachStop = 0).also { it.gesperrt = false }
        w.schluss().beginnen()
        assertTrue(w.geschlossen)
        assertEquals(0, w.stops)
    }

    @Test
    fun `verzoegert frei - stopLockTask zuerst, geschlossen erst nach dem Wechsel`() {
        val w = Welt(nachStop = 9)
        val s = w.schluss()
        s.beginnen()
        assertEquals(1, w.stops)
        assertFalse("nicht vor NONE", w.geschlossen)
        assertTrue(s.laeuft)
        s.beginnen() // ein zweiter Anstoß (Pfad + onResume) beginnt nicht doppelt
        w.laufen()
        assertTrue(w.geschlossen)
        assertFalse(w.verstoss)
        assertEquals(9 * Sperrende.TAKT_MS, w.zeit)
        assertEquals(1, w.stops)
        assertFalse(s.laeuft)
    }

    @Test
    fun `bleibt gesperrt - drei Versuche, Flaeche bleibt offen, Ausfall, danach neu moeglich`() {
        val w = Welt(nachStop = null)
        val s = w.schluss()
        s.beginnen()
        w.laufen()
        assertFalse(w.geschlossen)
        assertEquals(Sperrende.NOCH_GESPERRT, w.gescheitert)
        assertEquals(Sperrende.VERSUCHE, w.stops)
        assertFalse(s.laeuft)
        s.beginnen()
        assertEquals(Sperrende.VERSUCHE + 1, w.stops)
    }

    @Test
    fun `Eigenschaft - nie geschlossen bei gesperrtem Lock Task, fuer zufaellige Verzoegerungen`() {
        val zufall = Random(20_261_026)
        val grenze = Sperrende.VERSUCHE * Sperrende.TAKTE_JE_VERSUCH
        var zu = 0
        var offen = 0
        repeat(2_000) {
            val nach = if (zufall.nextInt(8) == 0) null else zufall.nextInt(0, grenze + 20)
            val w = Welt(nach)
            w.schluss().beginnen()
            w.laufen()
            assertFalse("nach=$nach", w.verstoss)
            assertTrue(w.stops <= Sperrende.VERSUCHE)
            assertTrue("begrenzt", w.zeit <= grenze * Sperrende.TAKT_MS)
            if (nach != null && nach < grenze) assertTrue("nach=$nach", w.geschlossen)
            if (w.geschlossen) zu++ else offen++
            assertEquals(!w.geschlossen, w.gescheitert != null)
        }
        assertTrue(zu > 0 && offen > 0)
    }
}

/**
 * **T-B1 (Emulator-Feature-Test 7, 1.1.7) unter Robolectric:** der Pfad `Kiosk(aus)` lässt die lebende Kiosk-Fläche
 * den Lock Task lösen und wartet auf NONE, **bevor** er die Freigabeliste leert; die Fläche schließt sich erst bei
 * „frei“ (der nachgebildete `ActivityManager`-Zustand wechselt hier verzögert: erst wenn der Hauptfaden läuft bzw.
 * wenn der Test ihn umstellt). Home im Kiosk holt die eine Fläche nach vorn (kein zweiter gesperrter Task).
 */
@RunWith(AndroidJUnit4::class)
class FeatureTestSiebenKioskTest {
    @get:Rule
    val regel = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val am get() = app.getSystemService(ActivityManager::class.java)
    private val haupt get() = shadowOf(Looper.getMainLooper())

    @Before
    fun vorbereiten() {
        shadowOf(app).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)
        strangLeer()
    }

    @After
    fun aufraeumen() {
        app.dienste.daten.kiosk.schreiben(Kioskstand())
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
    }

    private fun strangLeer() {
        val fertig = CountDownLatch(1)
        app.dienste.strang.einreihen { fertig.countDown() }
        // Den Hauptfaden weiterlaufen lassen: der Strang kann auf die Fläche warten (T-B1).
        val ende = System.currentTimeMillis() + 30_000
        while (!fertig.await(10, TimeUnit.MILLISECONDS)) {
            haupt.idle()
            assertTrue("Strang hängt", System.currentTimeMillis() < ende)
        }
        // V-B1 (1.1.9): die Fläche liest auf dem Kiosk-Lesefaden – auch ihn leer laufen lassen.
        lesefadenLeer()
    }

    private fun entscheidungAbwarten() {
        strangLeer()
        haupt.idle()
        regel.waitForIdle()
    }

    private fun lockTaskErlauben() {
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        val admin = AndroidDpmZugriff.admin(app)
        shadowOf(dpm).setDeviceOwner(admin)
        dpm.setLockTaskPackages(admin, arrayOf(app.packageName))
    }

    private fun aktiv() = app.dienste.daten.kiosk.schreiben(Kioskstand(aktiv = true, strenge = KioskStrenge.STANDARD))

    private fun gesperrt(): Boolean = am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

    private fun angeheftet(s: ActivityScenario<KioskActivity>): KioskActivity {
        lateinit var a: KioskActivity
        s.onActivity { a = it }
        entscheidungAbwarten()
        assertEquals(ActivityManager.LOCK_TASK_MODE_LOCKED, am.lockTaskModeState)
        return a
    }

    @Test
    fun `T-B1 Kiosk aus mit lebender Flaeche - erst frei, dann Freigabeliste, Flaeche schliesst sich danach`() {
        aktiv()
        lockTaskErlauben()
        ActivityScenario.launch<KioskActivity>(KioskActivity.intent(app)).use { s ->
            val flaeche = angeheftet(s)
            val d = app.dienste
            val a = Auftrag.Kiosk.beenden()
            var r: Ergebnis? = null
            val fertig = CountDownLatch(1)
            d.strang.einreihen {
                d.frischePin.bestaetigt(Nachweisquelle.PIN)
                r = d.aenderungen.ausfuehren(a, Freigabe(nachweis = d.frischePin.nachweis(emptySet(), a)), d.fakten)
                fertig.countDown()
            }
            // Der Pfad wartet auf die Fläche: solange ihr Hauptfaden steht, bleibt der Lock Task gesperrt – und die
            // Freigabeliste unangetastet (bis 1.1.6 leerte er sie sofort, Android räumte die Fläche ab).
            assertFalse("Pfad wartet auf NONE", fertig.await(400, TimeUnit.MILLISECONDS))
            assertTrue(gesperrt())
            assertTrue("Freigabeliste noch nicht geleert", LockTask.erlaubt(app))
            assertFalse("Zustand zuerst aus", d.daten.kiosk.lesen().getOrThrow().aktiv)
            assertFalse(flaeche.isFinishing)
            // Die Fläche ruft stopLockTask auf ihrem Hauptfaden – erst dann geht der Pfad weiter.
            while (!fertig.await(10, TimeUnit.MILLISECONDS)) haupt.idle()
            assertTrue("$r", r is Ergebnis.Ausgefuehrt)
            assertFalse(gesperrt())
            assertFalse("Freigabeliste erst nach NONE geleert", LockTask.erlaubt(app))
            assertFalse("der Pfad schließt die Fläche nicht", flaeche.isFinishing)
            // Wie nach „Exit kiosk“ bzw. kiosk_test aus: die Fläche liest „aus“ und schließt sich (frei).
            s.moveToState(Lifecycle.State.STARTED)
            s.moveToState(Lifecycle.State.RESUMED)
            entscheidungAbwarten()
            assertTrue(s.state == Lifecycle.State.DESTROYED || flaeche.isFinishing)
            assertTrue("onLockTaskModeExiting heftet nicht wieder an", d.aenderungen.kiosk.austrittQuittieren())
        }
    }

    @Test
    fun `T-B1 Kiosk aus bei noch gesperrtem Lock Task - stopLockTask zuerst, schliessen erst bei NONE (verzoegert)`() {
        lockTaskErlauben() // Zustand aus, aber Android meldet noch einen Lock Task
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_LOCKED)
        ActivityScenario.launch<KioskActivity>(KioskActivity.intent(app)).use { s ->
            lateinit var flaeche: KioskActivity
            s.onActivity { flaeche = it }
            // Ohne Compose-Leerlauf: der nächste Schritt des Schlusses steht nach TAKT_MS an, die Uhr steht still.
            strangLeer()
            haupt.idle()
            // stopLockTask ist gerufen; Android schaltet hier verzögert um: noch gesperrt.
            shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_LOCKED)
            repeat(5) {
                haupt.idleFor(Duration.ofMillis(Sperrende.TAKT_MS))
                assertFalse("nie schließen, solange gesperrt", flaeche.isFinishing)
            }
            shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
            haupt.idleFor(Duration.ofMillis(Sperrende.TAKT_MS))
            assertTrue("bei NONE geschlossen", flaeche.isFinishing)
        }
    }

    @Test
    fun `T-B1 Lock Task bleibt gesperrt - Flaeche bleibt offen, Ausfall gemeldet`() {
        lockTaskErlauben()
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_LOCKED)
        ActivityScenario.launch<KioskActivity>(KioskActivity.intent(app)).use { s ->
            lateinit var flaeche: KioskActivity
            s.onActivity { flaeche = it }
            // Ohne Compose-Leerlauf: der nächste Schritt des Schlusses steht nach TAKT_MS an, die Uhr steht still.
            strangLeer()
            haupt.idle()
            repeat(Sperrende.VERSUCHE * Sperrende.TAKTE_JE_VERSUCH + 5) {
                shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_LOCKED)
                haupt.idleFor(Duration.ofMillis(Sperrende.TAKT_MS))
            }
            assertFalse("nie ein gesperrtes Gerät ohne Kiosk-Fläche", flaeche.isFinishing)
            strangLeer()
            assertEquals(
                "Lock Task nach dem Beenden nicht gelöst – Kiosk-Bildschirm bleibt offen",
                app.dienste.gesundheit.stand().von(Waechter.KIOSK).ausfall,
            )
        }
    }

    /** [block] auf dem Strang ausführen und dabei den Hauptfaden laufen lassen (die Fläche löst dort). */
    private fun <T> aufDemStrang(block: () -> T): T {
        var r: Result<T>? = null
        val fertig = CountDownLatch(1)
        app.dienste.strang.einreihen {
            r = runCatching(block)
            fertig.countDown()
        }
        val ende = System.currentTimeMillis() + 30_000
        while (!fertig.await(10, TimeUnit.MILLISECONDS)) {
            haupt.idle()
            assertTrue("Strang hängt", System.currentTimeMillis() < ende)
        }
        return checkNotNull(r).getOrThrow()
    }

    @Test
    fun `T-B1 Rueckschritt Wachhund - Absturzschleife loest ueber die Flaeche, sie schliesst sich bei NONE`() {
        aktiv()
        lockTaskErlauben()
        ActivityScenario.launch<KioskActivity>(KioskActivity.intent(app)).use { s ->
            val flaeche = angeheftet(s)
            // Zweimal drei Prozessstarts im selben Boot (K-06): spätestens die zweite Auslösung löst den Kiosk.
            val zeilen = mutableListOf<String>()
            repeat(Wachhund.SCHWELLE * Wachhund.ESKALATION) {
                if (app.dienste.daten.kiosk.lesen().getOrThrow().aktiv) {
                    zeilen += aufDemStrang { app.dienste.kiosk.wachhund() }
                }
            }
            assertFalse("$zeilen", app.dienste.daten.kiosk.lesen().getOrThrow().aktiv)
            assertFalse("Lock Task gelöst", gesperrt())
            assertFalse("Freigabeliste leer", LockTask.erlaubt(app))
            repeat(3) { haupt.idleFor(Duration.ofMillis(Sperrende.TAKT_MS)) }
            val zu = flaeche.isFinishing || s.state == Lifecycle.State.DESTROYED
            assertTrue("Fläche schließt sich erst bei NONE: $zeilen", zu)
            assertTrue(app.dienste.gesundheit.stand().von(Waechter.KIOSK).faellt)
        }
    }

    /**
     * **U-B1 (Feature-Test 8, 1.1.8) – dieser Test hielt in 1.1.7 den Fehler fest** („der Alias schließt sich“, er
     * startet die Fläche): Android startet eine beendete Startbildschirm-Activity sofort neu – die Endlosschleife.
     * Jetzt ist der Alias selbst die Fläche: er schließt sich nicht und startet nichts (die Nachbildung des Systems
     * mit Neustart-Regel steht in `FeatureTestAchtHomeTest`).
     */
    @Test
    fun `U-B1 Home im Kiosk - der Alias ist die Flaeche selbst, schliesst sich nicht, startet nichts`() {
        aktiv()
        lockTaskErlauben()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .setComponent(ComponentName(app.packageName, LockTask.ALIAS))
        val c = Robolectric.buildActivity(KioskActivity::class.java, home).setup()
        entscheidungAbwarten()
        val alias = c.get()
        assertFalse("der Alias schließt sich nie im Kiosk", alias.isFinishing)
        assertNull("keine Weiterleitung", shadowOf(alias).nextStartedActivity)
        assertEquals(ActivityManager.LOCK_TASK_MODE_LOCKED, am.lockTaskModeState)
        regel.onNodeWithTag("kf_notruf").assertExists()
        assertTrue("der Alias ist die lösende Fläche", KioskActivity.flaecheLoesen())
        haupt.idle()
        assertFalse(gesperrt())
        c.pause().stop().destroy()
        assertFalse("nach dem Schließen keine Fläche mehr", KioskActivity.flaecheLoesen())
    }
}
