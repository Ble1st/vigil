package de.ble1st.vigil

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Looper
import android.os.SystemClock
import android.os.UserManager
import android.util.Log
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.geraet.AndroidDpmZugriff
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.kern.automatik.Kioskstand
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.laufzeit.anker.Direktstart
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import de.ble1st.vigil.laufzeit.anker.Verteiler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.shadows.ShadowActivity
import org.robolectric.shadows.ShadowLog
import java.io.File
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Test-Doppel für Android (W-B2, Feature-Test 10): `startLockTask()` ist ein Einweg-Aufruf; ist die Aufgabe nicht mehr
 * vorn, lehnt Android ab („Invalid task, not in foreground“) und die App erfährt nichts. Mit [annehmen] `false` bleibt
 * der Aufruf wirkungslos (`mLockTaskModeState` bleibt NONE); mit `true` wie Robolectric sonst (LOCKED).
 */
@Implements(Activity::class)
class AnheftenShadow : ShadowActivity() {
    @Implementation
    override fun startLockTask() {
        aufrufe++
        if (annehmen) super.startLockTask()
    }

    companion object {
        @Volatile
        var annehmen: Boolean = true

        @Volatile
        var aufrufe: Int = 0
    }
}

/**
 * **W-B1/W-B2/W-B3 (Emulator-Feature-Test 10, 1.1.10) unter Robolectric – die echte `KioskActivity`, die Kiosk-Wache
 * (eigener Faden, echte Zeit) und der Direktstart.** Android lehnt das Anheften ab ([AnheftenShadow]): kein
 * `ANGEHEFTET`, sondern „Anheften abgelehnt“, die Wache stößt neu an; pausiert ohne Lock Task, zeigt die Wache die
 * Fläche wieder (Startbildschirm-Intent); offene Notruf-Wahl hält jedes Zeigen zurück; das Lösen beendet die Wache;
 * Kiosk aus beendet sie sofort. Dazu das Manifest (`lockTaskMode="if_whitelisted"`, der Alias erbt es) und der
 * Boot-Weg des Wachhunds mit dem Prozessanker vor `isUserUnlocked()`. Mit dem Stand von 1.1.9 sind die Tests zu W-B1,
 * W-B2 und W-B3 rot (Bericht zum 1.1.10-Commit).
 */
@RunWith(AndroidJUnit4::class)
@Config(shadows = [SofortWlanShadow::class, AnheftenShadow::class])
class FeatureTestZehnFlaecheTest {
    @get:Rule
    val regel = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val am get() = app.getSystemService(ActivityManager::class.java)
    private val haupt get() = shadowOf(Looper.getMainLooper())
    private val alias get() = ComponentName(app.packageName, LockTask.ALIAS)
    private val flaechen = mutableListOf<ActivityController<KioskActivity>>()

    @Before
    fun vorbereiten() {
        AnheftenShadow.annehmen = true
        AnheftenShadow.aufrufe = 0
        shadowOf(app).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)
        shadowOf(app.getSystemService(DevicePolicyManager::class.java)).setDeviceOwner(AndroidDpmZugriff.admin(app))
        abwarten(app.dienste.strang::einreihen)
        haupt.idleFor(Duration.ofSeconds(4))
        abwarten(app.dienste.strang::einreihen)
        haupt.idle()
        ShadowLog.clear()
        gestartete()
    }

    @After
    fun aufraeumen() {
        Kioskwache.aus("Testende")
        abwarten(Kioskwache::einreihen)
        flaechen.forEach { c -> runCatching { if (!c.get().isDestroyed) c.pause().stop().destroy() } }
        abwarten(app.dienste.strang::einreihen)
        lesefadenLeer()
        app.dienste.daten.kiosk.schreiben(Kioskstand())
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
        app.packageManager.setComponentEnabledSetting(
            alias, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
        )
        AnheftenShadow.annehmen = true
    }

    private fun kioskAn(strenge: KioskStrenge = KioskStrenge.STANDARD) {
        app.dienste.daten.kiosk.schreiben(Kioskstand(aktiv = true, strenge = strenge))
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        dpm.setLockTaskPackages(AndroidDpmZugriff.admin(app), arrayOf(app.packageName))
        app.packageManager.setComponentEnabledSetting(
            alias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP,
        )
    }

    private fun flaecheAlsStartbildschirm(): ActivityController<KioskActivity> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(alias)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return Robolectric.buildActivity(KioskActivity::class.java, i).setup().also { flaechen += it }
    }

    private fun logs(): List<String> = ShadowLog.getLogsForTag("Vigil").map { it.msg }

    /** Bis [bedingung] gilt (Wanduhr, die Wache läuft auf ihrem Faden in echter Zeit; der Hauptfaden läuft mit). */
    private fun warteBis(fristMs: Long = 6_000L, bedingung: () -> Boolean): Boolean {
        val ende = System.currentTimeMillis() + fristMs
        while (System.currentTimeMillis() < ende) {
            haupt.idleFor(Duration.ofMillis(SCHRITT_MS))
            if (bedingung()) return true
            Thread.sleep(SCHLAF_MS)
        }
        return bedingung()
    }

    /** Alle seit dem letzten Aufruf gestarteten Intents (und leert die Liste). */
    private fun gestartete(): List<Intent> = generateSequence { shadowOf(app).nextStartedActivity }.toList()

    private fun gesperrt() = am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

    @Test
    fun `W-B2 Android lehnt ab - kein ANGEHEFTET, sondern Anheften abgelehnt, die Wache stoesst neu an`() {
        kioskAn()
        AnheftenShadow.annehmen = false
        flaecheAlsStartbildschirm()
        assertTrue(logs().toString(), warteBis { logs().any { it.startsWith("Kiosk-Bildschirm: Anheften abgelehnt") } })
        assertTrue("1.1.9 schrieb hier ANGEHEFTET", logs().none { it.startsWith("Kiosk-Bildschirm: ANGEHEFTET") })
        assertFalse(gesperrt())
        assertTrue(AnheftenShadow.aufrufe >= 1)
        // Android nimmt den nächsten Versuch an (die Fläche ist jetzt vorn): die Wache stößt an, ANGEHEFTET mit LOCKED.
        AnheftenShadow.annehmen = true
        assertTrue(logs().toString(), warteBis { logs().any { it.startsWith("Kiosk-Bildschirm: ANGEHEFTET") } })
        assertTrue(gesperrt())
        val zeile = logs().first { it.startsWith("Kiosk-Bildschirm: ANGEHEFTET") }
        val muster = Regex("""ANGEHEFTET \(nach \d+ ms, STANDARD, Merkmale \S+.*, LOCKED nach \d+ ms\)""")
        assertTrue(zeile, muster.containsMatchIn(zeile))
        assertTrue(logs().toString(), warteBis { logs().any { it.startsWith("Kiosk-Wache: aus (gesperrt") } })
    }

    @Test
    fun `W-B1 pausiert ohne Lock Task - die Kiosk-Wache zeigt die Flaeche wieder, keine neue Instanz`() {
        kioskAn()
        AnheftenShadow.annehmen = false
        val c = flaecheAlsStartbildschirm()
        assertTrue(warteBis { logs().any { it.startsWith("Kiosk-Bildschirm: Anheften abgelehnt") } })
        gestartete()
        val instanzen = KioskActivity.instanzen
        // Eine andere Activity kam vor das Anheften (am Emulator am start … Settings): die Fläche ist pausiert.
        c.pause()
        assertTrue(logs().contains("Kiosk-Bildschirm: pausiert ohne Lock Task"))
        var zeigen: List<Intent> = emptyList()
        assertTrue(
            logs().toString(),
            warteBis {
                zeigen = zeigen + gestartete()
                zeigen.any { it.hasCategory(Intent.CATEGORY_HOME) && it.`package` == app.packageName }
            },
        )
        val home = zeigen.first { it.hasCategory(Intent.CATEGORY_HOME) }
        assertEquals("Startbildschirm-Intent ohne Komponente (trifft dieselbe Instanz)", null, home.component)
        val erneut = "Kiosk-Wache: Kiosk-Bildschirm nicht vorn, Lock Task NONE – erneut gezeigt"
        assertTrue(logs().any { it.startsWith(erneut) })
        assertEquals("die Wache erzeugt selbst keine Instanz", instanzen, KioskActivity.instanzen)
        // Android stellt den Intent derselben Instanz zu (singleTask): onNewIntent, onResume – jetzt nimmt es an.
        AnheftenShadow.annehmen = true
        c.newIntent(home)
        c.resume()
        assertTrue(warteBis { gesperrt() && logs().any { it.startsWith("Kiosk-Bildschirm: ANGEHEFTET") } })
    }

    @Test
    fun `Notruf-Wahl offen - kein Zeigen, die Wache wartet, nach Zurueck in die Flaeche wieder frei`() {
        kioskAn()
        val c = flaecheAlsStartbildschirm()
        assertTrue(warteBis { gesperrt() })
        gestartete()
        regel.onNodeWithTag("kf_notruf").performClick()
        val notruf = gestartete()
        assertTrue(notruf.toString(), notruf.isNotEmpty() && notruf.none { it.hasCategory(Intent.CATEGORY_HOME) })
        // Die Notruf-Wahl liegt oben (die Fläche pausiert); der Lock Task ginge verloren – nichts darf sie verdrängen.
        c.pause()
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
        assertTrue(KioskActivity.stand().notruf)
        assertFalse("zeigen hält sich zurück", KioskActivity.zeigen(app))
        assertTrue(logs().contains("Kiosk-Bildschirm: nicht gezeigt – die Notruf-Wahl ist offen und geht vor"))
        Kioskwache.an(app, "Test")
        assertTrue(warteBis { logs().any { it == "Kiosk-Wache: wartet (${Wachregel.NOTRUF})" } })
        warteBis(1_500) { false }
        assertEquals("die Wache zeigt nichts über der Notruf-Wahl", emptyList<Intent>(), gestartete())
        // Zurück aus der Notruf-Wahl: die Fläche ist wieder vorn – frei, sie heftet wieder an.
        c.resume()
        assertFalse(KioskActivity.stand().notruf)
        assertTrue(warteBis { gesperrt() })
        assertTrue(KioskActivity.zeigen(app))
    }

    @Test
    fun `Beenden - das Loesen beendet die Wache sofort, danach weder Zeigen noch Anheften`() {
        kioskAn()
        AnheftenShadow.annehmen = false
        flaecheAlsStartbildschirm()
        assertTrue(warteBis { logs().any { it.startsWith("Kiosk-Wache: an (") } })
        // Wie der Pfad Kiosk(aus): erst der Zustand „aus“, dann löst die Fläche (T-B1).
        app.dienste.daten.kiosk.schreiben(Kioskstand(aktiv = false))
        assertTrue(KioskActivity.flaecheLoesen())
        assertTrue(KioskActivity.stand().loest)
        val ende = listOf("Kiosk-Wache: aus (${Wachregel.BEENDEN}", "Kiosk-Wache: aus (${Wachregel.KIOSK_AUS}")
        assertTrue(logs().toString(), warteBis { logs().any { l -> ende.any { l.startsWith(it) } } })
        val aufrufe = AnheftenShadow.aufrufe
        gestartete()
        AnheftenShadow.annehmen = true
        warteBis(2_000) { false }
        assertEquals("kein Anheften nach dem Lösen", aufrufe, AnheftenShadow.aufrufe)
        val eigene = gestartete().filter { (it.`package` ?: it.component?.packageName) == app.packageName }
        assertEquals("die Fläche wird nach dem Lösen nicht mehr gezeigt", emptyList<Intent>(), eigene)
        assertFalse(gesperrt())
    }

    @Test
    fun `Kiosk aus - die Wache endet sofort und zeigt nichts`() {
        Kioskwache.an(app, "Test")
        assertTrue(warteBis { logs().any { it.startsWith("Kiosk-Wache: aus (${Wachregel.KIOSK_AUS}") } })
        assertEquals(emptyList<Intent>(), gestartete())
    }

    @Test
    fun `Sperre beim Start - neu nennt LOCKED, onResume meldet SCHON mit Strenge und Merkmalen, kein Anheften`() {
        kioskAn(KioskStrenge.STRENG)
        // Android sperrte die Fläche beim Start selbst (if_whitelisted, realStartActivityLocked).
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_LOCKED)
        flaecheAlsStartbildschirm()
        assertTrue(warteBis { logs().any { it.startsWith("Kiosk-Bildschirm: SCHON") } })
        assertTrue(logs().toString(), logs().contains("Kiosk-Bildschirm: neu (Startbildschirm, Lock Task LOCKED)"))
        val schon = logs().first { it.startsWith("Kiosk-Bildschirm: SCHON") }
        assertTrue(schon, Regex("""SCHON \(LOCKED, nach \d+ ms, STRENG, Merkmale \S+""").containsMatchIn(schon))
        assertEquals("kein startLockTask nötig", 0, AnheftenShadow.aufrufe)
        assertTrue(warteBis { logs().any { it.startsWith("Kiosk-Wache: aus (gesperrt") } })
    }

    @Test
    fun `Vorlauf - stoesst die Wache an, die bei Lock Task sofort endet`() {
        kioskAn()
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_LOCKED)
        Kiosklesefaden.vorlauf(app)
        lesefadenLeer()
        assertTrue(warteBis { logs().any { it.startsWith("Kiosk-Wache: an (Prozessstart)") } })
        assertTrue(warteBis { logs().any { it.startsWith("Kiosk-Wache: aus (gesperrt") } })
    }

    /**
     * W-B1 (1.1.10): die Fläche (und ihr Alias) tragen `if_whitelisted`. **SA-04 (1.1.16):** die `MainActivity` trägt
     * `never` – Vigil steht auf der Lock-Task-Freigabeliste, ohne den Wert kam sie im Kiosk als neue, mitgesperrte
     * Aufgabe nach vorn (etwa nach dem Antippen einer Mitteilung). Sonst trägt keine Activity einen Wert.
     */
    @Test
    fun `Manifest - KioskActivity lockTaskMode if_whitelisted, MainActivity never, sonst keine Activity`() {
        val pm = app.packageManager
        val flaeche = pm.getActivityInfo(ComponentName(app, KioskActivity::class.java), 0)
        val a = pm.getActivityInfo(alias, PackageManager.MATCH_DISABLED_COMPONENTS)
        assertEquals(IF_WHITELISTED, sperrModus(flaeche))
        assertEquals("der Alias erbt den Wert (AOSP ParsedActivityImpl.makeAlias)", IF_WHITELISTED, sperrModus(a))
        val alle = pm.getPackageInfo(
            app.packageName,
            PackageManager.GET_ACTIVITIES or PackageManager.MATCH_DISABLED_COMPONENTS,
        ).activities.orEmpty()
        val mit = alle.filter { sperrModus(it) != 0 }.map { it.name }.toSet()
        assertTrue(mit.toString(), KioskActivity::class.java.name in mit)
        val haupt = pm.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)
        assertEquals("SA-04: die Haupt-Activity nie im Lock Task", NEVER, sperrModus(haupt))
        val fremd = mit - setOf(KioskActivity::class.java.name, LockTask.ALIAS, MainActivity::class.java.name)
        assertTrue("nur die Fläche (und ihr Alias) und die Haupt-Activity (never): $mit", fremd.isEmpty())
        // Im Quelltext genau an einer Stelle (die Fläche).
        val manifest = projektwurzel().resolve("app/src/main/AndroidManifest.xml").readText()
        assertEquals(1, Regex("""android:lockTaskMode="if_whitelisted"""").findAll(manifest).count())
        val kiosk = manifest.substring(manifest.indexOf("android:name=\".KioskActivity\""))
            .substringBefore("/>")
        assertTrue(kiosk, kiosk.contains("android:lockTaskMode=\"if_whitelisted\""))
    }

    /**
     * **X-B1 (Emulator-Feature-Test 11, 1.1.15):** die Fläche startet, ohne auf das Pausieren der oberen Activity zu
     * warten (`FLAG_RESUME_WHILE_PAUSING`) – auch als Startbildschirm-Alias; keine andere Activity trägt es. Mit dem
     * Manifest von 1.1.14 rot.
     */
    @Test
    fun `X-B1 Manifest - KioskActivity resumeWhilePausing, der Alias erbt es, sonst keine Activity`() {
        val pm = app.packageManager
        val flaeche = pm.getActivityInfo(ComponentName(app, KioskActivity::class.java), 0)
        val a = pm.getActivityInfo(alias, PackageManager.MATCH_DISABLED_COMPONENTS)
        assertTrue("Fläche: flags=0x${Integer.toHexString(flaeche.flags)}", sofort(flaeche))
        assertTrue("der Alias erbt es (AOSP ParsedActivityImpl.makeAlias)", sofort(a))
        assertEquals("die Sperre beim Start bleibt", IF_WHITELISTED, sperrModus(a))
        val alle = pm.getPackageInfo(
            app.packageName,
            PackageManager.GET_ACTIVITIES or PackageManager.MATCH_DISABLED_COMPONENTS,
        ).activities.orEmpty()
        val mit = alle.filter(::sofort).map { it.name }.toSet()
        val fremd = mit - setOf(KioskActivity::class.java.name, LockTask.ALIAS)
        assertTrue("nur die Fläche (und ihr Alias): $mit", fremd.isEmpty())
        val manifest = projektwurzel().resolve("app/src/main/AndroidManifest.xml").readText()
        assertEquals(1, Regex("""android:resumeWhilePausing="true"""").findAll(manifest).count())
        val kiosk = manifest.substring(manifest.indexOf("android:name=\".KioskActivity\"")).substringBefore("/>")
        assertTrue(kiosk, kiosk.contains("android:resumeWhilePausing=\"true\""))
    }

    private fun sofort(i: ActivityInfo): Boolean = (i.flags and ActivityInfo.FLAG_RESUME_WHILE_PAUSING) != 0

    private fun sperrModus(i: ActivityInfo): Int = ActivityInfo::class.java.getField("lockTaskLaunchMode").getInt(i)

    private fun projektwurzel(): File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    // ---------------------------------------------------------------------------------------------------------------
    // W-B3: der Boot-Weg des Wachhunds

    private fun aufStrang(f: () -> Unit) {
        val fertig = CountDownLatch(1)
        app.dienste.strang.einreihen {
            try {
                f()
            } finally {
                fertig.countDown()
            }
        }
        assertTrue(fertig.await(30, TimeUnit.SECONDS))
    }

    /**
     * Der Boot-Weg wie am Gerät: der Prozess startet im Direktstart (Start verschoben), Android entsperrt in
     * `RUNNING_UNLOCKING` (CE offen, `isUserUnlocked()` noch `false`) und bindet den Prozessanker. Der Start meldet die
     * Kiosk-Leser an einem eigenen Verteiler an und zählt früh (wie `Dienste.startenAufStrang`); danach verteilt der
     * Anker `ANKER_GEBUNDEN`. [ce] = der Anker holt als CE-Komponente nach (1.1.10); `false` = wie 1.1.9.
     */
    private fun bootweg(ce: Boolean): Pair<Boolean, List<String>> {
        val d = app.dienste
        val verteiler = Verteiler(d.strang) {}
        val um = shadowOf(app.getSystemService(UserManager::class.java))
        um.setUserUnlocked(false)
        Direktstart.nachEntsperren(app) {
            aufStrang {
                verteiler.anmelden(d.kiosk.leser)
                d.kiosk.prozessstartFrueh()?.let { Log.i("Vigil", "Wachhund (früh): $it") }
            }
        }
        val nachgeholt = Direktstart.nachholen(app, "Prozessanker", ceKomponente = ce)
        val anker = Systemereignis(Signal.ANKER_GEBUNDEN, System.currentTimeMillis(), SystemClock.elapsedRealtime())
        aufStrang { verteiler.verteilen(anker) }
        // Aufräumen: ein noch wartender Start (1.1.9-Weg) läuft jetzt, damit er keinen anderen Test berührt.
        um.setUserUnlocked(true)
        Direktstart.nachholen(app, "Testende")
        return nachgeholt to logs().filter { it.startsWith("Wachhund") }
    }

    @Test
    fun `W-B3 Boot-Weg ohne Kiosk - Anker vor isUserUnlocked holt nach, der Boot-Start wird gezaehlt`() {
        val (nachgeholt, wachhund) = bootweg(ce = true)
        assertTrue(nachgeholt)
        assertEquals(listOf("Wachhund: 1 Prozessstart(s) in 60 s"), wachhund)
        val marken = app.dienste.daten.kiosk.lesen().getOrThrow().wachhundLaufMs
        assertEquals("die Zählung selbst (Marke in kiosk.json)", 1, marken.size)
        val zeile = "Nutzer entsperrt: Prozessstart vor Prozessanker nachgeholt (Entsperrung läuft, CE-Speicher offen)"
        assertTrue(ShadowLog.getLogsForTag("VigilDirektstart").any { it.msg == zeile })
    }

    @Test
    fun `W-B3 Boot-Weg mit Kiosk - frueh gezaehlt, danach schon frueh gezaehlt (Ankerbindung zaehlt nicht doppelt)`() {
        app.dienste.daten.kiosk.schreiben(Kioskstand(aktiv = true))
        val (nachgeholt, wachhund) = bootweg(ce = true)
        assertTrue(nachgeholt)
        assertEquals(
            listOf("Wachhund (früh): Wachhund: 1 Prozessstart(s) in 60 s", "Wachhund: Prozessstart schon früh gezählt"),
            wachhund,
        )
        assertEquals(1, app.dienste.daten.kiosk.lesen().getOrThrow().wachhundLaufMs.size)
    }

    @Test
    fun `W-B3 Kontrolle - mit der Pruefung von 1_1_9 ginge ANKER_GEBUNDEN verloren, ohne Kiosk keine Zaehlung`() {
        val (nachgeholt, wachhund) = bootweg(ce = false)
        assertFalse(nachgeholt)
        assertEquals("das Signal fand keinen Leser (Feature-Test 10, V-10)", emptyList<String>(), wachhund)
        assertEquals(0, app.dienste.daten.kiosk.lesen().getOrThrow().wachhundLaufMs.size)
    }

    private companion object {
        const val SCHRITT_MS = 50L
        const val SCHLAF_MS = 20L

        /** `ActivityInfo.LOCK_TASK_LAUNCH_MODE_IF_WHITELISTED` (verborgen im SDK). */
        const val IF_WHITELISTED = 3

        /** SA-04: `ActivityInfo.LOCK_TASK_LAUNCH_MODE_NEVER` (verborgen im SDK). */
        const val NEVER = 1
    }
}
