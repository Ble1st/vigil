package de.ble1st.vigil

import android.Manifest
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Looper
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.geraet.AndroidDpmZugriff
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.automatik.Kioskstand
import de.ble1st.vigil.kern.automatik.Sperrende
import de.ble1st.vigil.kern.automatik.Startschleife
import de.ble1st.vigil.kern.automatik.Wachhund
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Nachweisquelle
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowWifiManager
import java.io.File
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.function.IntConsumer
import kotlin.random.Random

/**
 * **U-B1 (Emulator-Feature-Test 8, 1.1.8), Schluss der Kiosk-Fläche ohne Android:** nach „frei“ schließt
 * [Kioskschluss] erst, wenn auch der Startbildschirm-Alias aus ist – die Fläche ist im Kiosk selbst der
 * Startbildschirm, und eine beendete Startbildschirm-Activity startet Android sofort neu (die Schleife von 1.1.7).
 */
class KioskschlussStartbildschirmTest {
    /** Nachgebildeter Hauptfaden mit Uhr, Lock Task (frei) und dem Alias, der nach [aliasAusNach] Schritten aus ist. */
    private class Welt(val aliasAusNach: Int?) {
        var zeit = 0L
        var schritte = 0
        var alias = true
        var aufgeraeumt = 0
        var geschlossen = false
        var gescheitert: String? = null
        var verstoss = false
        private val faellig = sortedMapOf<Long, MutableList<() -> Unit>>()

        fun spaeter(ms: Long, f: () -> Unit) {
            faellig.getOrPut(zeit + ms) { mutableListOf() } += f
        }

        fun laufen() {
            while (faellig.isNotEmpty()) {
                val t = faellig.firstKey()
                val fs = faellig.remove(t).orEmpty()
                zeit = t
                schritte++
                if (aliasAusNach?.let { schritte >= it } == true) alias = false
                fs.forEach { it() }
            }
        }

        fun schluss() = Kioskschluss(
            gesperrt = { false },
            loesen = {},
            spaeter = ::spaeter,
            schliessen = {
                if (alias) verstoss = true
                geschlossen = true
            },
            gescheitert = { gescheitert = it },
            startbildschirm = { alias },
            aufraeumen = { aufgeraeumt++ },
        )
    }

    @Test
    fun `Alias schon aus - sofort geschlossen, nichts aufzuraeumen`() {
        val w = Welt(aliasAusNach = 0).also { it.alias = false }
        w.schluss().beginnen()
        assertTrue(w.geschlossen)
        assertEquals(0, w.aufgeraeumt)
    }

    @Test
    fun `Alias noch an - einmal aufraeumen, schliessen erst danach`() {
        val w = Welt(aliasAusNach = 7)
        val s = w.schluss()
        s.beginnen()
        assertFalse("nie schließen, solange der Alias Startbildschirm ist", w.geschlossen)
        assertEquals(1, w.aufgeraeumt)
        w.laufen()
        assertTrue(w.geschlossen)
        assertFalse(w.verstoss)
        assertEquals(1, w.aufgeraeumt)
        assertFalse(s.laeuft)
    }

    @Test
    fun `Alias bleibt an - begrenzt, Flaeche bleibt offen, Grund ALIAS_AKTIV`() {
        val w = Welt(aliasAusNach = null)
        w.schluss().beginnen()
        w.laufen()
        assertFalse(w.geschlossen)
        assertEquals(Kioskschluss.ALIAS_AKTIV, w.gescheitert)
        val grenze = Kioskschluss.ALIAS_SCHNELL * Sperrende.TAKT_MS +
            (Kioskschluss.ALIAS_SCHRITTE - Kioskschluss.ALIAS_SCHNELL) * Kioskschluss.ALIAS_LANGSAM_MS
        assertEquals(grenze, w.zeit)
        assertTrue("≈ 30 s", grenze in 25_000L..35_000L)
    }

    @Test
    fun `Eigenschaft - nie geschlossen, solange der Alias an ist`() {
        val zufall = Random(20_261_026)
        repeat(1_000) {
            val nach = if (zufall.nextInt(6) == 0) null else zufall.nextInt(0, Kioskschluss.ALIAS_SCHRITTE + 20)
            val w = Welt(nach)
            w.schluss().beginnen()
            w.laufen()
            assertFalse("nach=$nach", w.verstoss)
            assertEquals(!w.geschlossen, w.gescheitert != null)
            if (nach != null && nach < Kioskschluss.ALIAS_SCHRITTE) assertTrue("nach=$nach", w.geschlossen)
        }
    }
}

/**
 * **U-B1 (Emulator-Feature-Test 8, 1.1.8), Manifest:** die Kiosk-Fläche ist genau eine Activity (`singleTask`, eigene
 * leere Affinität, nicht exportiert, kein Intent-Filter); der Startbildschirm-Alias zeigt auf sie, erbt `singleTask`,
 * ist standardmäßig aus und trägt genau `MAIN` + `HOME` + `DEFAULT` – so trifft „Home“ dieselbe Instanz.
 */
@RunWith(AndroidJUnit4::class)
class FeatureTestAchtManifestTest {
    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val pm get() = app.packageManager
    private val flaeche = ComponentName(app, KioskActivity::class.java)
    private val alias get() = ComponentName(app.packageName, LockTask.ALIAS)

    private fun home() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(app.packageName)

    @Test
    fun `Kiosk-Flaeche - singleTask, leere Affinitaet, nicht exportiert, nicht in Zuletzt verwendet, kein Filter`() {
        val k = pm.getActivityInfo(flaeche, 0)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, k.launchMode)
        assertTrue("leere Affinität (S-04)", k.taskAffinity.isNullOrEmpty())
        assertFalse(k.exported)
        assertTrue(k.flags and ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS != 0)
        val alle = pm.queryIntentActivities(home(), PackageManager.MATCH_DISABLED_COMPONENTS)
        assertEquals("nur der Alias ist Kandidat", listOf(LockTask.ALIAS), alle.map { it.activityInfo.name })
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app.packageName)
        assertTrue(pm.queryIntentActivities(launcher, 0).none { it.activityInfo.targetActivity != null })
    }

    @Test
    fun `Startbildschirm-Alias - Ziel die Kiosk-Flaeche, erbt singleTask, aus, genau MAIN HOME DEFAULT`() {
        val a = pm.getActivityInfo(alias, PackageManager.MATCH_DISABLED_COMPONENTS)
        assertEquals(KioskActivity::class.java.name, a.targetActivity)
        assertEquals("erbt singleTask der Fläche", ActivityInfo.LAUNCH_SINGLE_TASK, a.launchMode)
        assertTrue(a.exported)
        assertNotEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(alias))
        assertEquals(false, LockTask.startbildschirmAn(app))
        assertTrue("aus ⇒ kein Startbildschirm", pm.queryIntentActivities(home(), 0).isEmpty())
        val flags = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.GET_RESOLVED_FILTER
        val treffer = pm.queryIntentActivities(home(), flags).single()
        val f = checkNotNull(treffer.filter)
        assertEquals(listOf(Intent.ACTION_MAIN), (0 until f.countActions()).map(f::getAction))
        assertEquals(
            setOf(Intent.CATEGORY_HOME, Intent.CATEGORY_DEFAULT),
            (0 until f.countCategories()).map(f::getCategory).toSet(),
        )
        // Eingeschaltet (wie im Kiosk) ist er der eine Kandidat.
        aliasSetzen(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        try {
            assertEquals(true, LockTask.startbildschirmAn(app))
            assertEquals(listOf(LockTask.ALIAS), pm.queryIntentActivities(home(), 0).map { it.activityInfo.name })
        } finally {
            aliasSetzen(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }
    }

    private fun aliasSetzen(zustand: Int) = pm.setComponentEnabledSetting(alias, zustand, PackageManager.DONT_KILL_APP)

    private fun assertNotEquals(nicht: Int, ist: Int) = assertTrue("$ist", nicht != ist)
}

/**
 * Test: die WLAN-Abfrage `querySendDhcpHostnameRestriction` antwortet sofort. Robolectric ruft sie sonst nie zurück,
 * und jede Fakten-Sammlung der Kiosk-Fläche (bei jedem `onResume`) wartete auf dem Strang die volle Frist.
 */
@Implements(WifiManager::class)
class SofortWlanShadow : ShadowWifiManager() {
    @Implementation
    fun querySendDhcpHostnameRestriction(executor: Executor, rueckruf: IntConsumer) {
        executor.execute { rueckruf.accept(0) }
    }
}

/**
 * **U-B1 (Emulator-Feature-Test 8, 1.1.8) unter Robolectric – „Home“ im Kiosk mit nachgebildetem System.** [Android]
 * bildet nach, was Android tut (Logcat Feature-Test 8, `lc/u1-03.log`): „Home“ startet die Startbildschirm-Activity
 * (den Alias); lebt sie, bekommt dieselbe Instanz den Intent (`singleTask`: `onPause` → `onNewIntent` → `onResume`);
 * **endet sie, solange der Alias Startbildschirm ist, startet Android sie sofort neu** („noMoreActivities“ → go home).
 * Mit dem Code von 1.1.7 (der Alias leitet in `onCreate` weiter und schließt sich) wird jeder Test hier rot: die
 * Nachbildung zählt bis zur [GRENZE] Starts. Erwartet ist genau **ein** Start der Fläche, gleich wie oft „Home“
 * gedrückt wird; der Lock Task bleibt LOCKED; Beenden (Debug-Pfad oder wie nach „Exit kiosk“) löst erst den Lock Task,
 * dann Alias und Freigabeliste, und erst dann schließt sich die Fläche – ohne Neustart, ohne zweite Fläche.
 */
@RunWith(AndroidJUnit4::class)
@Config(shadows = [SofortWlanShadow::class])
class FeatureTestAchtHomeTest {
    @get:Rule
    val regel = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val am get() = app.getSystemService(ActivityManager::class.java)
    private val haupt get() = shadowOf(Looper.getMainLooper())
    private val alias get() = ComponentName(app.packageName, LockTask.ALIAS)

    @Before
    fun vorbereiten() {
        shadowOf(app).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)
        betriebsstartAbwarten()
    }

    /**
     * Ohne Device Owner wartet der Betriebsstart und fasst nach 3 s nach (`Einrichtung`); mit Device Owner läuft er
     * dann ganz – samt Kiosk-Boot-Prüfung, die einen Kiosk ohne prüfbaren Ausstieg löst (E-06). Darum vor jedem Test
     * Device Owner setzen und den Betriebsstart ablaufen lassen, ehe der Kiosk „läuft“.
     */
    private fun betriebsstartAbwarten() {
        shadowOf(app.getSystemService(DevicePolicyManager::class.java)).setDeviceOwner(AndroidDpmZugriff.admin(app))
        strangLeer()
        haupt.idleFor(Duration.ofSeconds(4))
        strangLeer()
        haupt.idle()
    }

    @After
    fun aufraeumen() {
        app.dienste.daten.kiosk.schreiben(Kioskstand())
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
        aliasSetzen(false)
    }

    private fun strangLeer() {
        val fertig = CountDownLatch(1)
        app.dienste.strang.einreihen { fertig.countDown() }
        val ende = System.currentTimeMillis() + 30_000
        while (!fertig.await(10, TimeUnit.MILLISECONDS)) {
            haupt.idle()
            assertTrue("Strang hängt", System.currentTimeMillis() < ende)
        }
        // V-B1 (1.1.9): die Fläche liest auf dem Kiosk-Lesefaden – auch ihn leer laufen lassen.
        lesefadenLeer()
    }

    private fun ruhe() {
        strangLeer()
        haupt.idle()
    }

    private fun aliasSetzen(an: Boolean) = app.packageManager.setComponentEnabledSetting(
        alias,
        if (an) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP,
    )

    private fun aliasAn() = LockTask.startbildschirmAn(app) == true

    /** Der Kiosk läuft wie nach `Kiosk(ein)`: Zustand aktiv, Freigabeliste Vigil, Startbildschirm-Alias an. */
    private fun kioskAn(strenge: KioskStrenge = KioskStrenge.STANDARD) {
        app.dienste.daten.kiosk.schreiben(Kioskstand(aktiv = true, strenge = strenge))
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        val admin = AndroidDpmZugriff.admin(app)
        shadowOf(dpm).setDeviceOwner(admin)
        dpm.setLockTaskPackages(admin, arrayOf(app.packageName))
        aliasSetzen(true)
    }

    private fun gesperrt() = am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

    /** Der Startbildschirm-Intent, wie Android ihn nach „Home“ zustellt (aufgelöst auf den Alias). */
    private fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        .setComponent(alias).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Nachbildung des Systems für die Startbildschirm-Aufgabe (siehe Klassenbeschreibung). */
    private inner class Android {
        var starts = 0
        var flaeche: ActivityController<KioskActivity>? = null
        val lebt: Boolean get() = flaeche?.get()?.let { !it.isFinishing && !it.isDestroyed } == true

        /**
         * „Home“: ist der Alias Startbildschirm, dieselbe Instanz (`onNewIntent`) oder, ohne lebende, ein Start; danach
         * die Neustart-Regel. Ohne Alias ist der Launcher Startbildschirm – Vigil wird nicht gestartet.
         */
        fun home() {
            if (aliasAn()) zustellen(homeIntent())
        }

        /** Ein Start aus Vigil (`Kioskbetrieb.zeigen`): Startbildschirm-Intent bzw. die Fläche direkt. */
        fun zustellen(i: Intent) {
            if (lebt) {
                val c = checkNotNull(flaeche)
                c.pause()
                c.newIntent(i)
                c.resume()
                ruhe()
            } else if (i.component != null || aliasAn()) {
                starten(i)
            }
            neustartRegel()
        }

        /** Android: eine beendete Startbildschirm-Activity bei aktivem Alias sofort neu starten (begrenzt). */
        fun neustartRegel() {
            while (mussNeuStarten()) starten(homeIntent())
        }

        private fun mussNeuStarten(): Boolean {
            val home = !lebt && aliasAn()
            return home && starts < GRENZE && (gesperrt() || app.dienste.daten.kiosk.lesen().getOrNull()?.aktiv == true)
        }

        fun starten(i: Intent = homeIntent()) {
            weg()
            starts++
            flaeche = Robolectric.buildActivity(KioskActivity::class.java, Intent(i).setComponent(alias)).setup()
            ruhe()
        }

        /** Konfigurationswechsel: Android baut die Instanz neu auf (eine neue Activity in derselben Aufgabe). */
        fun neuaufbau() {
            starts++
            checkNotNull(flaeche).recreate()
            ruhe()
        }

        /** Prozess-Tod: die Instanz geht ohne `finish()`; Android stellt die Startbildschirm-Aufgabe wieder her. */
        fun prozesstod() {
            val c = checkNotNull(flaeche)
            c.pause().stop().destroy()
            flaeche = null
            starten()
        }

        fun weg() {
            flaeche?.let { c -> if (!c.get().isDestroyed) runCatching { c.pause().stop().destroy() } }
        }
    }

    /** `kiosk_test aus` (Debug, simulierte PIN) auf dem Strang, der Hauptfaden läuft weiter (die Fläche löst dort). */
    private fun beendenPfad(): Ergebnis {
        val d = app.dienste
        val a = Auftrag.Kiosk.beenden()
        var r: Ergebnis? = null
        val fertig = CountDownLatch(1)
        d.strang.einreihen {
            d.frischePin.bestaetigt(Nachweisquelle.PIN)
            r = d.aenderungen.ausfuehren(a, Freigabe(nachweis = d.frischePin.nachweis(emptySet(), a)), d.fakten)
            fertig.countDown()
        }
        val ende = System.currentTimeMillis() + 30_000
        while (!fertig.await(10, TimeUnit.MILLISECONDS)) {
            haupt.idle()
            assertTrue("Pfad hängt", System.currentTimeMillis() < ende)
        }
        return checkNotNull(r)
    }

    private fun gestartet(): Intent? = shadowOf(app).nextStartedActivity

    @Test
    fun `Kiosk-Start als Startbildschirm, Home 1x 3x 5x und schnell - genau ein Start, LOCKED, dieselbe Flaeche`() {
        kioskAn()
        // Kiosk ein: Vigil zeigt die Fläche als Startbildschirm (kein expliziter Start der KioskActivity).
        app.dienste.kiosk.zeigen()
        val zeigen = checkNotNull(gestartet())
        assertNull("Startbildschirm-Intent ohne Komponente", zeigen.component)
        assertEquals(app.packageName, zeigen.`package`)
        assertEquals(setOf(Intent.CATEGORY_HOME), zeigen.categories)
        val android = Android()
        android.zustellen(zeigen)
        assertEquals(1, android.starts)
        assertTrue(gesperrt())
        val erste = checkNotNull(android.flaeche).get()
        listOf(1, 3, 5).forEach { n ->
            repeat(n) {
                android.home()
                haupt.idleFor(Duration.ofMillis(300))
            }
            assertEquals("nach $n × Home", 1, android.starts)
        }
        repeat(10) { android.home() } // schnell hintereinander
        assertEquals("Home startet nie eine zweite Fläche (1.1.7: Schleife)", 1, android.starts)
        assertTrue(android.lebt)
        assertTrue("dieselbe Instanz", erste === checkNotNull(android.flaeche).get())
        assertNull("die Fläche startet selbst nichts (1.1.7: Weiterleitung)", gestartet())
        assertTrue(gesperrt())
        assertTrue(app.dienste.daten.kiosk.lesen().getOrThrow().aktiv)
        assertNull("keine Startschleife gemeldet", app.dienste.gesundheit.stand().von(Waechter.KIOSK).ausfall)
    }

    @Test
    fun `STRENG mit Startbildschirm - Home fuehrt in dieselbe Flaeche, nicht ohne Wirkung und nie in eine Schleife`() {
        kioskAn(KioskStrenge.STRENG)
        val android = Android()
        android.home() // nach einem Neustart: Android startet den Startbildschirm = die Fläche
        assertEquals(1, android.starts)
        assertTrue(gesperrt())
        repeat(5) { android.home() }
        assertEquals(1, android.starts)
        assertTrue(android.lebt)
    }

    @Test
    fun `Home, dann Debug-Beenden - erst frei, dann Alias und Freigabeliste, Flaeche schliesst sich, kein Neustart`() {
        kioskAn()
        val android = Android()
        android.home()
        repeat(3) { android.home() }
        assertTrue(gesperrt())
        val r = beendenPfad()
        assertTrue("$r", r is Ergebnis.Ausgefuehrt)
        assertFalse("Lock Task gelöst", gesperrt())
        assertFalse("Alias aus", aliasAn())
        assertFalse("Freigabeliste erst nach NONE leer", LockTask.erlaubt(app))
        // Wie `kiosk_test aus`: danach zeigt Vigil die Fläche – sie liest „aus“ und schließt sich.
        app.dienste.kiosk.zeigen()
        val i = checkNotNull(gestartet())
        assertEquals("Alias aus ⇒ die Fläche direkt", KioskActivity::class.java.name, i.component?.className)
        android.zustellen(i)
        repeat(3) { haupt.idleFor(Duration.ofMillis(Sperrende.TAKT_MS)) }
        android.neustartRegel()
        assertFalse(android.lebt)
        assertEquals("kein Neustart nach dem Schließen (Alias aus ⇒ Launcher)", 1, android.starts)
        assertTrue("onLockTaskModeExiting heftet nicht wieder an", app.dienste.aenderungen.kiosk.austrittQuittieren())
        // Home danach: der Launcher, nicht Vigil.
        android.home()
        assertEquals(1, android.starts)
        assertFalse(gesperrt())
    }

    @Test
    fun `Home, dann Beenden wie nach Exit kiosk - die Flaeche schliesst sich erst bei frei und Alias aus`() {
        kioskAn()
        val android = Android()
        android.home()
        android.home()
        val flaeche = checkNotNull(android.flaeche).get()
        val r = beendenPfad()
        assertTrue("$r", r is Ergebnis.Ausgefuehrt)
        assertFalse(flaeche.isFinishing)
        // Nach dem Pfad ruft die Fläche ihren Schluss (KioskFlaeche → beendet); hier über flaecheSchliessen.
        assertTrue(KioskActivity.flaecheSchliessen())
        ruhe()
        repeat(3) { haupt.idleFor(Duration.ofMillis(Sperrende.TAKT_MS)) }
        assertTrue(flaeche.isFinishing)
        android.neustartRegel()
        assertEquals(1, android.starts)
        assertFalse(gesperrt())
    }

    @Test
    fun `Kiosk aus, Alias verwaist - die Flaeche wartet, raeumt auf und schliesst erst ohne Alias`() {
        kioskAn()
        app.dienste.daten.kiosk.schreiben(Kioskstand(aktiv = false))
        val android = Android()
        android.home()
        // K-03: die Fläche liest „aus“, der Lock Task ist frei, der Alias noch an ⇒ aufräumen, dann schließen.
        repeat(5) { haupt.idleFor(Duration.ofMillis(Sperrende.TAKT_MS)) }
        strangLeer()
        repeat(5) { haupt.idleFor(Duration.ofMillis(Sperrende.TAKT_MS)) }
        assertFalse("Alias aufgeräumt", aliasAn())
        assertFalse(android.lebt)
        android.neustartRegel()
        assertEquals("kein Neustart", 1, android.starts)
    }

    /**
     * Eigenschaft über zufällige Folgen aus Home (einzeln und schnell hintereinander), Zurück, Zeigen aus Vigil,
     * Prozess-Tod und Konfigurationswechsel, dann Beenden (Debug-Pfad oder wie nach „Exit kiosk“): nie mehr Starts als
     * Kiosk-Start, Prozess-Tode und Neuaufbauten; immer LOCKED und dieselbe eine Fläche; keine Startschleife; am Ende
     * frei, Alias aus, die Fläche geschlossen, kein Neustart.
     */
    @Test
    fun `Eigenschaft - Folgen aus Home, Zurueck, Zeigen, Prozess-Tod, dann Beenden`() {
        val zufall = Random(20_261_026)
        repeat(FOLGEN) { lauf ->
            kioskAn(if (zufall.nextBoolean()) KioskStrenge.STANDARD else KioskStrenge.STRENG)
            val android = Android()
            android.home()
            var erlaubt = 1
            val folge = mutableListOf("Start")
            repeat(zufall.nextInt(2, 8)) {
                haupt.idleFor(Duration.ofMillis(ABSTAND_MS))
                val schritt = schritt(android, zufall)
                folge += schritt
                if (schritt == "Prozess-Tod" || schritt == "Neuaufbau") erlaubt++
                val text = "Lauf $lauf: $folge"
                assertEquals(text, erlaubt, android.starts)
                assertTrue(text, android.lebt)
                assertTrue(text, gesperrt())
                assertTrue(text, app.dienste.daten.kiosk.lesen().getOrThrow().aktiv)
            }
            val text = "Lauf $lauf: $folge"
            assertTrue(text, beendenPfad() is Ergebnis.Ausgefuehrt)
            if (zufall.nextBoolean()) {
                app.dienste.kiosk.zeigen()
                android.zustellen(checkNotNull(gestartet()))
            } else {
                KioskActivity.flaecheSchliessen()
                ruhe()
            }
            repeat(3) { haupt.idleFor(Duration.ofMillis(Sperrende.TAKT_MS)) }
            android.neustartRegel()
            assertFalse(text, gesperrt())
            assertFalse(text, aliasAn())
            assertFalse(text, android.lebt)
            assertEquals(text, erlaubt, android.starts)
            android.home()
            assertEquals("$text, Home danach", erlaubt, android.starts)
            assertNull(text, app.dienste.gesundheit.stand().von(Waechter.KIOSK).ausfall)
            android.weg()
            generateSequence { gestartet() }.count() // die aufgezeichneten Starts leeren
            app.dienste.aenderungen.kiosk.austrittQuittieren()
        }
    }

    /** Ein zufälliger Schritt der Folge; liefert seinen Namen. */
    private fun schritt(android: Android, zufall: Random): String = when (zufall.nextInt(6)) {
        0 -> "Home".also { repeat(zufall.nextInt(1, 6)) { android.home() } }
        1 -> "Zurück".also {
            checkNotNull(android.flaeche).get().onBackPressedDispatcher.onBackPressed()
            ruhe()
        }
        2 -> "Zeigen".also {
            app.dienste.kiosk.zeigen()
            android.zustellen(checkNotNull(gestartet()))
        }
        3 -> "Prozess-Tod".also { android.prozesstod() }
        4 -> "Neuaufbau".also { android.neuaufbau() }
        else -> "Home×5".also { repeat(5) { android.home() } }
    }

    private companion object {
        /** Mehr Starts zählt die Nachbildung nicht – die Schleife von 1.1.7 erreicht die Grenze sofort. */
        const val GRENZE = 25

        const val FOLGEN = 12

        /** Abstand zweier Schritte (Uhr von Robolectric): so liegen nie zehn Neuaufbauten in zehn Sekunden. */
        const val ABSTAND_MS = 1_600L
    }
}

/**
 * **U-B1 (1.1.8): Bremse gegen Startschleifen und früh gezählter Prozessstart** – unter Robolectric mit dem echten
 * Kiosk-Betrieb.
 */
@RunWith(AndroidJUnit4::class)
@Config(shadows = [SofortWlanShadow::class])
class FeatureTestAchtBremseTest {
    @get:Rule
    val regel = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val am get() = app.getSystemService(ActivityManager::class.java)
    private val haupt get() = shadowOf(Looper.getMainLooper())

    @Before
    fun vorbereiten() {
        shadowOf(app).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)
        betriebsstartAbwarten()
    }

    /**
     * Ohne Device Owner wartet der Betriebsstart und fasst nach 3 s nach (`Einrichtung`); mit Device Owner läuft er
     * dann ganz – samt Kiosk-Boot-Prüfung, die einen Kiosk ohne prüfbaren Ausstieg löst (E-06). Darum vor jedem Test
     * Device Owner setzen und den Betriebsstart ablaufen lassen, ehe der Kiosk „läuft“.
     */
    private fun betriebsstartAbwarten() {
        shadowOf(app.getSystemService(DevicePolicyManager::class.java)).setDeviceOwner(AndroidDpmZugriff.admin(app))
        strangLeer()
        haupt.idleFor(Duration.ofSeconds(4))
        strangLeer()
        haupt.idle()
    }

    @After
    fun aufraeumen() {
        app.dienste.daten.kiosk.schreiben(Kioskstand())
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
    }

    private fun strangLeer() {
        val fertig = CountDownLatch(1)
        app.dienste.strang.einreihen { fertig.countDown() }
        val ende = System.currentTimeMillis() + 30_000
        while (!fertig.await(10, TimeUnit.MILLISECONDS)) {
            haupt.idle()
            assertTrue("Strang hängt", System.currentTimeMillis() < ende)
        }
        // V-B1 (1.1.9): die Fläche liest auf dem Kiosk-Lesefaden – auch ihn leer laufen lassen.
        lesefadenLeer()
    }

    private fun kioskAn() {
        app.dienste.daten.kiosk.schreiben(Kioskstand(aktiv = true, strenge = KioskStrenge.STANDARD))
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        val admin = AndroidDpmZugriff.admin(app)
        shadowOf(dpm).setDeviceOwner(admin)
        dpm.setLockTaskPackages(admin, arrayOf(app.packageName))
    }

    @Test
    fun `Startschleife der Flaeche - nach SCHWELLE neuen Instanzen Notausgang, Kiosk geloest, ehrlich gemeldet`() {
        kioskAn()
        val c = Robolectric.buildActivity(KioskActivity::class.java, KioskActivity.intent(app)).setup()
        strangLeer()
        haupt.idle()
        assertTrue(am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE)
        // Weitere neue Instanzen ohne Zeit dazwischen (wie die Schleife von 1.1.7, ≈ 28 je Sekunde).
        repeat(Startschleife.SCHWELLE - 1) {
            Robolectric.buildActivity(KioskActivity::class.java, KioskActivity.intent(app)).create()
        }
        strangLeer()
        haupt.idle()
        strangLeer()
        assertFalse("Kiosk gelöst", app.dienste.daten.kiosk.lesen().getOrThrow().aktiv)
        assertEquals(ActivityManager.LOCK_TASK_MODE_NONE, am.lockTaskModeState)
        assertEquals(
            "Kiosk nach Startschleife gelöst: Kiosk-Bildschirm: Startgrenze 10 in 10 s erreicht",
            app.dienste.gesundheit.stand().von(Waechter.KIOSK).ausfall,
        )
        c.pause().stop().destroy()
    }

    /**
     * SA-01 (Sicherheitsaudit 11.11.2026, 1.1.16): ein Neuaufbau nach einem Konfigurationswechsel (Drehen, Tastatur,
     * Automodus) trägt `savedInstanceState` und zählt nicht – bis 1.1.15 beendete zehnmal Drehen binnen 10 s den Kiosk
     * über den Notausgang ohne PIN.
     */
    @Test
    fun `SA-01 - viele Neuaufbauten ohne Zeit dazwischen loesen die Bremse nie aus, der Kiosk bleibt`() {
        kioskAn()
        val c = Robolectric.buildActivity(KioskActivity::class.java, KioskActivity.intent(app)).setup()
        strangLeer()
        haupt.idle()
        val vorher = KioskActivity.instanzen
        repeat(Startschleife.SCHWELLE * 3) { c.recreate() }
        strangLeer()
        haupt.idle()
        strangLeer()
        assertEquals("Neuaufbauten sind neue Instanzen", vorher + Startschleife.SCHWELLE * 3, KioskActivity.instanzen)
        assertTrue("Kiosk bleibt aktiv", app.dienste.daten.kiosk.lesen().getOrThrow().aktiv)
        assertTrue(am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE)
        assertNull(app.dienste.gesundheit.stand().von(Waechter.KIOSK).ausfall)
        c.pause().stop().destroy()
    }

    @Test
    fun `kein Fehlalarm - neue Instanzen im Abstand von 1,2 s und viele Home-Intents loesen nie aus`() {
        kioskAn()
        val c = Robolectric.buildActivity(KioskActivity::class.java, KioskActivity.intent(app)).setup()
        strangLeer()
        repeat(30) {
            c.pause()
            c.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
            c.resume()
        }
        // Neue Instanzen im Abstand von 1,2 s (Prozess-Tode, Neuaufbauten): nie zehn in zehn Sekunden.
        val t0 = android.os.SystemClock.elapsedRealtime()
        repeat(Startschleife.SCHWELLE * 3) { app.dienste.kiosk.flaecheGestartet(t0 + (it + 1) * 1_200L) }
        strangLeer()
        assertTrue(app.dienste.daten.kiosk.lesen().getOrThrow().aktiv)
        assertNull(app.dienste.gesundheit.stand().von(Waechter.KIOSK).ausfall)
        c.pause().stop().destroy()
    }

    @Test
    fun `Wachhund zaehlt frueh bei aktivem Kiosk, einmal je Prozess, die Ankerbindung zaehlt nicht doppelt`() {
        kioskAn()
        var text: String? = null
        val fertig = CountDownLatch(1)
        app.dienste.strang.einreihen {
            text = app.dienste.kiosk.prozessstartFrueh()
            fertig.countDown()
        }
        assertTrue(fertig.await(30, TimeUnit.SECONDS))
        assertEquals("Wachhund: 1 Prozessstart(s) in 60 s", text)
        app.dienste.verteiler.einreihen(Systemereignis(Signal.ANKER_GEBUNDEN, 0L, 0L))
        strangLeer()
        assertEquals(1, app.dienste.daten.kiosk.lesen().getOrThrow().wachhundLaufMs.size)
        assertNull("einmal je Prozess", app.dienste.kiosk.prozessstartFrueh())
    }

    @Test
    fun `Wachhund bei Kiosk aus - nichts frueh, die Ankerbindung zaehlt wie bisher`() {
        assertNull(app.dienste.kiosk.prozessstartFrueh())
        app.dienste.verteiler.einreihen(Systemereignis(Signal.ANKER_GEBUNDEN, 0L, 0L))
        strangLeer()
        assertEquals(1, app.dienste.daten.kiosk.lesen().getOrThrow().wachhundLaufMs.size)
    }

    @Test
    fun `Dienststart - der fruehe Zaehlschritt steht vor dem Betriebsstart`() {
        val code = File(quelle("app/src/main/java/de/ble1st/vigil/Dienste.kt")).readText()
        val start = code.substring(code.indexOf("fun startenAufStrang()"))
        val frueh = start.indexOf("kiosk.prozessstartFrueh()")
        assertTrue("früher Zählschritt fehlt", frueh > 0)
        assertTrue("vor dem Betriebsstart", frueh < start.indexOf("einrichtung.versuchen(\"Dienststart\")"))
        assertTrue("nach der Startroutine", frueh > start.indexOf("startroutine()"))
        assertEquals(3, Wachhund.SCHWELLE)
    }

    private fun quelle(pfad: String): String =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
            .resolve(pfad).path
}

/**
 * **U-B2 (Emulator-Feature-Test 8, 1.1.8): Notruf-Knopf im Kiosk.** Er öffnet zuerst die Notruf-Wahl des Systems
 * (`ACTION_DIAL_EMERGENCY` an die System-App, mit 112); deren Paket – und nur dieses – steht in der Lock-Task-
 * Freigabeliste. Die normale Telefon-App und eine fremde App mit demselben Filter kommen nie hinein.
 */
@RunWith(AndroidJUnit4::class)
class FeatureTestAchtNotrufTest {
    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val pm get() = shadowOf(app.packageManager)

    private fun paket(name: String, system: Boolean, notrufWahl: Boolean) {
        val ai = ApplicationInfo().apply {
            packageName = name
            flags = if (system) ApplicationInfo.FLAG_SYSTEM else 0
        }
        pm.installPackage(PackageInfo().apply {
            packageName = name
            applicationInfo = ai
        })
        if (notrufWahl) {
            val c = ComponentName(name, "$name.EmergencyDialer")
            pm.addActivityIfNotPresent(c)
            val filter = IntentFilter(LockTask.NOTRUF_WAHL).apply { addCategory(Intent.CATEGORY_DEFAULT) }
            pm.addIntentFilterForActivity(c, filter)
        }
    }

    @Test
    fun `System-Notruf-Wahl - zuerst sie mit 112, ihr Paket allein in der Freigabeliste`() {
        paket("com.android.phone", system = true, notrufWahl = true)
        paket("com.google.android.dialer", system = true, notrufWahl = false)
        assertEquals("com.android.phone", LockTask.notrufPaket(app))
        val wege = KioskActivity.notrufIntents(app)
        val erste = wege.first()
        assertEquals(LockTask.NOTRUF_WAHL, erste.action)
        assertEquals("com.android.phone", erste.`package`)
        assertEquals("tel:112", erste.dataString)
        assertTrue(erste.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue("danach die Telefon-App (außerhalb des Kiosks)", wege.drop(1).all { it.action == DIAL })
        val liste = LockTask.freigabeliste(app.packageName, LockTask.notrufPaket(app)).toList()
        assertEquals(listOf(app.packageName, "com.android.phone"), liste)
        assertFalse("nie die normale Telefon-App", "com.google.android.dialer" in liste)
    }

    private companion object {
        const val DIAL = Intent.ACTION_DIAL
    }

    @Test
    fun `fremde App mit demselben Filter - nie in der Freigabeliste, nie angesprochen`() {
        paket("org.fremd.notruf", system = false, notrufWahl = true)
        assertNull(LockTask.notrufPaket(app))
        assertEquals(listOf(app.packageName), LockTask.freigabeliste(app.packageName, null).toList())
        assertTrue(KioskActivity.notrufIntents(app).none { it.action == LockTask.NOTRUF_WAHL })
        assertEquals(listOf(app.packageName), LockTask.freigabeliste(app.packageName, app.packageName).toList())
    }

    @Test
    fun `vorbereiten - Freigabeliste Vigil und Notruf-Wahl, Vigil bleibt erlaubt`() {
        paket("com.android.phone", system = true, notrufWahl = true)
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        val admin = AndroidDpmZugriff.admin(app)
        shadowOf(dpm).setDeviceOwner(admin)
        val geraet = LockTask(app)
        var r: Result<Unit>? = null
        val t = Thread { r = geraet.vorbereiten(KioskStrenge.STANDARD) }
        t.start()
        t.join(30_000)
        assertTrue("$r", r?.isSuccess == true)
        assertEquals(listOf(app.packageName, "com.android.phone"), dpm.getLockTaskPackages(admin).toList())
        assertTrue(LockTask.erlaubt(app))
    }
}
