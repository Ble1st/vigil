package de.ble1st.vigil

import android.Manifest
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import android.os.UserManager
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.daten.DatenOrte
import de.ble1st.vigil.geraet.AndroidDpmZugriff
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.kern.automatik.Kioskstand
import de.ble1st.vigil.kern.automatik.Sperrende
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Nachweisquelle
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.Direktstart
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
import java.io.File
import java.time.Duration
import java.util.PriorityQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * **V-B1 (Emulator-Feature-Test 9, 1.1.9) als Modell ohne Android – Eigenschaft über zufällige Reihenfolgen.** Eine
 * ereignisgesteuerte Nachbildung mit virtueller Uhr: Prozessstart im Direktstart, Entsperren, Prozessanker,
 * `ACTION_USER_UNLOCKED`, Startbildschirm, Start-Arbeit auf dem einen Strang (0…30 s, oft genau 25 s), verzögertes
 * Lesen der Datei (0…600 ms je Lesen), kurz unlesbare Datei, Konfigurationswechsel, Prozess-Tod mit Neustart, eine
 * andere Activity vorn beim Entsperren. Geprüft werden die echten [Kiosklesung] und [Kioskanheftung]; die Verdrahtung
 * (Lesefaden statt Strang, Vorlauf, `Direktstart.nachholen`) ist nachgebildet und im Quelltext geprüft
 * ([FeatureTestNeunFlaecheTest]).
 *
 * Eigenschaften (Kiosk aktiv, Freigabeliste steht – sie überdauert den Neustart als DPM-Richtlinie):
 * 1. nie „Fläche sichtbar, Lock Task NONE“ länger als [Kiosklesung.FRIST_MS];
 * 2. nach dem Entsperren bzw. nach einem Prozessstart nie länger als [FRIST_VORN_MS] „nicht Fläche vorn und
 *    gesperrt“ – auch wenn eine andere Activity vorn lag (dafür der Vorlauf).
 *
 * Mit der Verdrahtung von 1.1.8 (Lesen auf dem Strang, kein Vorlauf, Start erst bei `ACTION_USER_UNLOCKED`) ist das
 * Modell rot – die Kontrolle unten verlangt das, sonst bildete es V-B1 nicht nach.
 */
class FeatureTestNeunModellTest {
    private class Termin(val t: Long, val nr: Long, val f: () -> Unit)

    /** Ein Ablauf; [alt] = Verdrahtung von 1.1.8. */
    private class Welt(private val z: Random, private val alt: Boolean) {
        var zeit = 0L
            private set
        private var nr = 0L
        private val faellig = PriorityQueue<Termin>(compareBy<Termin>({ it.t }, { it.nr }))

        fun um(t: Long, f: () -> Unit) {
            faellig += Termin(maxOf(t, zeit), nr++, f)
        }

        fun nach(ms: Long, f: () -> Unit) = um(zeit + ms, f)

        /** Ein Faden des Prozesses [gen]: der Reihe nach, jede Aufgabe mit Dauer, Wirkung am Ende; stirbt mit ihm. */
        inner class Faden(private val gen: Int) {
            private var frei = 0L

            fun einreihen(dauer: Long, f: () -> Unit) {
                frei = maxOf(zeit, frei) + dauer
                um(frei) { if (gen == prozess) f() }
            }
        }

        var prozess = 1
        private var strang = Faden(prozess)
        private var lesefaden = Faden(prozess)
        private var haupt = Faden(prozess)

        // Gerät
        private val entsperrtAb = z.nextLong(1_000, 10_000)
        private val unlesbarBis = if (z.nextInt(4) == 0) entsperrtAb + z.nextLong(0, 1_500) else 0L
        private var startWartet = true
        var lock = false
        private var flaeche = 0
        private var lebt = false
        private var kommt = false
        private var vorn = false
        var protokoll = mutableListOf<String>()

        private val anheftung = Kioskanheftung(erlaubt = { true }, imLockTask = { lock }, anheften = { lock = true })

        // Messung: wie lange eine Bedingung am Stück galt (ab frühestens [ab]).
        class Dauer {
            private var seit: Long? = null
            var laengste = 0L
                private set

            fun beobachten(gilt: Boolean, zeit: Long, ab: Long) {
                val s = seit
                if (gilt && s == null) seit = zeit
                if (!gilt && s != null) {
                    laengste = maxOf(laengste, zeit - maxOf(s, ab))
                    seit = null
                }
            }
        }

        private val c = Dauer()
        private val d = Dauer()
        private var dAb = entsperrtAb
        val laengsteC: Long get() = c.laengste
        val laengsteD: Long get() = d.laengste

        private fun lesedauer() = z.nextLong(0, 600)

        /** Die Datei: vor dem Entsperren und im Fenster [unlesbarBis] unlesbar, sonst „Kiosk aktiv“. */
        private fun dateiLesen(): Kioskstand? =
            if (zeit < entsperrtAb || zeit < unlesbarBis) null else Kioskstand(aktiv = true)

        fun ablauf(): Welt {
            val fremd = z.nextInt(4) == 0
            um(entsperrtAb) { entsperren(fremd) }
            if (z.nextInt(3) == 0) um(entsperrtAb + z.nextLong(0, 40_000)) { neuaufbau() }
            if (z.nextBoolean()) um(entsperrtAb + z.nextLong(0, 40_000)) { prozesstod() }
            val ende = entsperrtAb + 60_000
            while (true) {
                val t = faellig.peek()?.takeIf { it.t <= ende } ?: break
                faellig.remove(t)
                zeit = t.t
                t.f()
                messen()
            }
            zeit = ende
            messen(schluss = true)
            return this
        }

        private fun entsperren(fremd: Boolean) {
            protokoll += "$zeit entsperrt${if (fremd) ", andere Activity vorn" else ""}"
            // Android: Anker binden („unlock-user“), Broadcast an dynamische Empfänger, Startbildschirm.
            nach(z.nextLong(0, 500)) {
                protokoll += "$zeit Anker"
                if (!alt) nachholen()
            }
            nach(z.nextLong(0, 1_000)) {
                protokoll += "$zeit USER_UNLOCKED"
                if (startWartet) starten()
            }
            if (!fremd) nach(z.nextLong(100, 1_000)) { flaecheStarten("Startbildschirm") }
        }

        private fun nachholen() {
            if (startWartet) starten()
        }

        /** `VigilApplication.starten`: Vorlauf (neu) und die Start-Arbeit auf dem Strang, an ihrem Ende `zeigen`. */
        private fun starten() {
            startWartet = false
            val arbeit = if (z.nextInt(3) == 0) 25_000L else z.nextLong(0, 30_000)
            protokoll += "$zeit Start (Arbeit $arbeit ms)"
            if (!alt) {
                lesefaden.einreihen(lesedauer()) {
                    val s = dateiLesen()
                    if (s?.aktiv == true || s == null) zeigen("Vorlauf")
                }
            }
            strang.einreihen(arbeit) { zeigen("Betriebsstart") }
        }

        private fun zeigen(wer: String) {
            protokoll += "$zeit zeigen ($wer)"
            if (lebt) {
                vorn = true
                lesen(flaeche)
            } else if (!kommt) {
                kommt = true
                nach(z.nextLong(50, 500)) { flaecheStarten(wer) }
            }
        }

        private fun flaecheStarten(wer: String) {
            kommt = false
            if (lebt) return
            if (!alt) nachholen()
            flaeche++
            lebt = true
            vorn = true
            protokoll += "$zeit Fläche $flaeche ($wer)"
            lesen(flaeche)
        }

        /** `KioskActivity.onResume` → [Kiosklesung]: neu auf dem Lesefaden, 1.1.8 auf dem Strang. */
        private fun lesen(id: Int) {
            val faden = if (alt) strang else lesefaden
            val h = haupt
            Kiosklesung(
                lesen = ::dateiLesen,
                lesefaden = { f -> faden.einreihen(lesedauer()) { f() } },
                hauptfaden = { ms, f -> nach(ms) { h.einreihen(0L) { f() } } },
                entscheiden = { stand, endgueltig -> entscheiden(id, stand, endgueltig) },
            ).beginnen()
        }

        /** Wie `KioskActivity.entscheiden`: nur die lebende, vorn liegende Fläche. */
        private fun entscheiden(id: Int, stand: Kioskstand?, endgueltig: Boolean) {
            if (!lebt || id != flaeche || !vorn) return
            val a = if (endgueltig) anheftung.fortsetzen(stand?.aktiv) else anheftung.fortsetzen(null)
            if (a == Anheftung.ANGEHEFTET) protokoll += "$zeit ANGEHEFTET (Fläche $id)"
        }

        /** Konfigurationswechsel: Android baut die Fläche neu auf (der Lock Task bleibt mit der Aufgabe). */
        private fun neuaufbau() {
            if (!lebt) return
            lebt = false
            nach(z.nextLong(50, 300)) {
                flaeche++
                lebt = true
                vorn = true
                protokoll += "$zeit Neuaufbau, Fläche $flaeche"
                lesen(flaeche)
            }
        }

        /** Prozess-Tod: Android löst den Lock Task, startet den Prozess neu (entsperrt) und den Startbildschirm. */
        private fun prozesstod() {
            prozess++
            strang = Faden(prozess)
            lesefaden = Faden(prozess)
            haupt = Faden(prozess)
            lock = false
            lebt = false
            kommt = false
            vorn = false
            startWartet = false
            protokoll += "$zeit Prozess-Tod"
            val neu = z.nextLong(100, 2_000)
            nach(neu) {
                dAb = zeit
                protokoll += "$zeit neuer Prozess"
                starten()
            }
            nach(neu + z.nextLong(100, 1_000)) { flaecheStarten("Startbildschirm") }
        }

        /** Nach jedem Termin: 1. Fläche vorn, Lock Task NONE; 2. entsperrt, aber nicht „Fläche vorn und gesperrt“. */
        private fun messen(schluss: Boolean = false) {
            val gesperrtVorn = lebt && vorn && lock
            c.beobachten(!schluss && lebt && vorn && !lock, zeit, 0L)
            d.beobachten(!schluss && zeit >= entsperrtAb && !gesperrtVorn, zeit, dAb)
        }
    }

    @Test
    fun `Eigenschaft - Boot, Entsperren, Prozess-Tod, Start-Arbeit in jeder Reihenfolge - nie offen ueber die Frist`() {
        val zufall = Random(20_261_026)
        repeat(LAEUFE) { lauf ->
            val w = Welt(Random(zufall.nextLong()), alt = false).ablauf()
            val text = "Lauf $lauf: ${w.protokoll}"
            assertTrue("Fläche sichtbar ohne Lock Task ${w.laengsteC} ms – $text", w.laengsteC <= Kiosklesung.FRIST_MS)
            assertTrue("nicht gesperrt vorn ${w.laengsteD} ms – $text", w.laengsteD <= FRIST_VORN_MS)
            assertTrue(text, w.lock)
        }
    }

    @Test
    fun `Kontrolle - mit der Verdrahtung von 1_1_8 ist das Modell rot (V-B1 nachgebildet)`() {
        val zufall = Random(20_261_026)
        val welten = List(LAEUFE) { Welt(Random(zufall.nextLong()), alt = true).ablauf() }
        val offen = welten.count { it.laengsteC > Kiosklesung.FRIST_MS }
        assertTrue("1.1.8 muss im Modell offen bleiben: $offen von $LAEUFE", offen > LAEUFE / 4)
        assertTrue("bis über 20 s offen", welten.maxOf { it.laengsteC } > 20_000L)
        assertTrue("andere Activity vorn bis zum Betriebsstart", welten.maxOf { it.laengsteD } > 20_000L)
        // Und in einigen Läufen war 1.1.8 schnell – wie im Feature-Test 9 (3 von 6 nach ≈ 2 s).
        assertTrue(welten.any { it.laengsteC <= Kiosklesung.FRIST_MS })
    }

    @Test
    fun `Kiosklesung - verzoegerte Datei und Fehlversuche - vorlaeufig fail-closed, endgueltig nach VERSUCHE`() {
        val haupt = ArrayDeque<Pair<Long, () -> Unit>>()
        var lesungen = 0
        val entscheidungen = mutableListOf<Pair<Kioskstand?, Boolean>>()
        Kiosklesung(
            lesen = {
                lesungen++
                null
            },
            lesefaden = { it() },
            hauptfaden = { ms, f -> haupt.addLast(ms to f) },
            entscheiden = { s, e -> entscheidungen += s to e },
        ).beginnen()
        val wartezeiten = mutableListOf<Long>()
        while (haupt.isNotEmpty()) {
            val (ms, f) = haupt.removeFirst()
            if (ms > 0) wartezeiten += ms
            f()
        }
        assertEquals(Kiosklesung.VERSUCHE, lesungen)
        assertEquals(listOf(Kiosklesung.WARTE_MS, Kiosklesung.WARTE_MS * 2), wartezeiten)
        assertEquals(listOf<Pair<Kioskstand?, Boolean>>(null to false, null to false, null to true), entscheidungen)
        // Lesbar: genau eine, endgültige Entscheidung.
        val einmal = mutableListOf<Boolean>()
        Kiosklesung({ Kioskstand(aktiv = true) }, { it() }, { _, f -> f() }) { _, e -> einmal += e }.beginnen()
        assertEquals(listOf(true), einmal)
    }

    private companion object {
        const val LAEUFE = 2_000

        /** Eigenschaft 2: Entsperren bzw. Prozessstart → Fläche vorn und gesperrt. */
        const val FRIST_VORN_MS = 3_000L
    }
}

/**
 * **V-B1 (Emulator-Feature-Test 9, 1.1.9) unter Robolectric – die Kiosk-Fläche mit hängender Start-Arbeit.** Der Strang
 * ist blockiert wie nach einem Neustart (Start-Arbeit 9…25 s am Emulator); die Fläche wird als Startbildschirm
 * gestartet. Erwartet: `LOCKED` binnen [Kiosklesung.FRIST_MS] (Wanduhr), **während der Strang noch hängt**. Mit dem
 * `onResume` von 1.1.8 (Lesen auf dem Strang) bleibt der Lock Task `NONE` – der erste Test ist dann rot (geprüft).
 */
@RunWith(AndroidJUnit4::class)
@Config(shadows = [SofortWlanShadow::class])
class FeatureTestNeunFlaecheTest {
    @get:Rule
    val regel = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val am get() = app.getSystemService(ActivityManager::class.java)
    private val haupt get() = shadowOf(Looper.getMainLooper())
    private val alias get() = ComponentName(app.packageName, LockTask.ALIAS)
    private val offen = mutableListOf<CountDownLatch>()
    private val flaechen = mutableListOf<ActivityController<KioskActivity>>()

    @Before
    fun vorbereiten() {
        shadowOf(app).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)
        // Wie FeatureTestAchtHomeTest: Device Owner, Betriebsstart einmal ganz ablaufen lassen.
        shadowOf(app.getSystemService(DevicePolicyManager::class.java)).setDeviceOwner(AndroidDpmZugriff.admin(app))
        abwarten(app.dienste.strang::einreihen)
        haupt.idleFor(Duration.ofSeconds(4))
        abwarten(app.dienste.strang::einreihen)
        haupt.idle()
    }

    @After
    fun aufraeumen() {
        offen.forEach { it.countDown() }
        flaechen.forEach { c -> runCatching { if (!c.get().isDestroyed) c.pause().stop().destroy() } }
        abwarten(app.dienste.strang::einreihen)
        lesefadenLeer()
        app.dienste.daten.kiosk.schreiben(Kioskstand())
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
        app.packageManager.setComponentEnabledSetting(
            alias, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
        )
    }

    /** Kiosk wie nach `Kiosk(ein)` und einem Neustart: Zustand aktiv, Freigabeliste (DPM-Richtlinie), Alias an. */
    private fun kioskAn(strenge: KioskStrenge = KioskStrenge.STANDARD, freigabe: Boolean = true) {
        app.dienste.daten.kiosk.schreiben(Kioskstand(aktiv = true, strenge = strenge))
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        if (freigabe) dpm.setLockTaskPackages(AndroidDpmZugriff.admin(app), arrayOf(app.packageName))
        app.packageManager.setComponentEnabledSetting(
            alias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP,
        )
    }

    /** Die Start-Arbeit hängt auf dem Strang, bis der Test sie freigibt (oder `aufraeumen`). */
    private fun startArbeitHaengt(): CountDownLatch = CountDownLatch(1).also { l ->
        offen += l
        app.dienste.strang.einreihen { l.await(60, TimeUnit.SECONDS) }
    }

    private fun gesperrt() = am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

    /** Die Fläche, wie Android sie als Startbildschirm startet (Alias, `CATEGORY_HOME`). */
    private fun flaecheAlsStartbildschirm(): ActivityController<KioskActivity> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(alias)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return Robolectric.buildActivity(KioskActivity::class.java, i).setup().also { flaechen += it }
    }

    /** Wanduhr-Millisekunden bis `LOCKED` (Hauptfaden läuft weiter), `null` = nicht binnen [fristMs]. */
    private fun bisGesperrt(fristMs: Long = Kiosklesung.FRIST_MS): Long? {
        val beginn = System.currentTimeMillis()
        while (System.currentTimeMillis() - beginn <= fristMs) {
            haupt.idle()
            if (gesperrt()) return System.currentTimeMillis() - beginn
            Thread.sleep(5)
        }
        return null
    }

    @Test
    fun `Start-Arbeit haengt auf dem Strang - die Flaeche als Startbildschirm heftet trotzdem binnen der Frist an`() {
        kioskAn()
        val arbeit = startArbeitHaengt()
        flaecheAlsStartbildschirm()
        val ms = bisGesperrt()
        assertNotNull("V-B1: LOCKED binnen ${Kiosklesung.FRIST_MS} ms trotz hängender Start-Arbeit", ms)
        assertEquals("der Strang hängt noch – angeheftet ohne ihn", 1L, arbeit.count)
        assertEquals(ActivityManager.LOCK_TASK_MODE_LOCKED, am.lockTaskModeState)
        // Danach läuft der Betriebsstart wie bisher (Kioskpfad setzt Freigabe und Merkmale erneut): bleibt LOCKED.
        arbeit.countDown()
        abwarten(app.dienste.strang::einreihen)
        lesefadenLeer()
        haupt.idle()
        assertTrue(gesperrt())
        assertTrue(app.dienste.daten.kiosk.lesen().getOrThrow().aktiv)
    }

    @Test
    fun `STRENG und verzoegerte Datei - der Lesefaden ist 800 ms belegt - angeheftet sobald gelesen`() {
        kioskAn(KioskStrenge.STRENG)
        startArbeitHaengt()
        // „Verzögerte Datei“: das Lesen kommt erst nach 800 ms dran (Lesefaden belegt, langsamer Speicher).
        Kiosklesefaden.einreihen { Thread.sleep(800) }
        val beginn = System.currentTimeMillis()
        flaecheAlsStartbildschirm()
        val ms = bisGesperrt()
        assertNotNull("binnen der Frist trotz verzögerter Datei", ms)
        val dauer = System.currentTimeMillis() - beginn
        assertTrue("erst nach dem Lesen: $dauer ms", dauer >= 700)
    }

    @Test
    fun `Prozess-Tod im Kiosk bei haengender Start-Arbeit - die neue Flaeche heftet sofort wieder an`() {
        kioskAn()
        val erste = flaecheAlsStartbildschirm()
        assertNotNull(bisGesperrt())
        // Prozess-Tod: Android löst den Lock Task mit der Aufgabe, der neue Prozess beginnt mit der Start-Arbeit.
        erste.pause().stop().destroy()
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
        startArbeitHaengt()
        flaecheAlsStartbildschirm()
        assertNotNull("nach dem Prozess-Tod binnen der Frist wieder LOCKED (Feature-Test 9 K-4: ≈ 5 s)", bisGesperrt())
    }

    @Test
    fun `Konfigurationswechsel und Home bei haengender Start-Arbeit - LOCKED bleibt, keine Schleife`() {
        kioskAn()
        startArbeitHaengt()
        val c = flaecheAlsStartbildschirm()
        assertNotNull(bisGesperrt())
        c.recreate()
        repeat(5) {
            c.pause()
            c.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
            c.resume()
        }
        lesefadenLeer()
        haupt.idle()
        assertTrue(gesperrt())
        assertFalse(c.get().isFinishing)
    }

    @Test
    fun `Vorlauf - Kiosk aktiv beim Prozessstart - die Flaeche wird gezeigt, ohne auf den Strang zu warten`() {
        kioskAn()
        startArbeitHaengt()
        generateSequence { shadowOf(app).nextStartedActivity }.count()
        Kiosklesefaden.vorlauf(app)
        lesefadenLeer()
        val i = checkNotNull(shadowOf(app).nextStartedActivity) { "Vorlauf hat die Fläche nicht gezeigt" }
        assertNull("als Startbildschirm (Alias aktiv), ohne Komponente", i.component)
        assertEquals(setOf(Intent.CATEGORY_HOME), i.categories)
        assertEquals(app.packageName, i.`package`)
        // Android stellt den Startbildschirm-Intent der Fläche zu: sie heftet an, der Strang hängt weiter.
        flaecheAlsStartbildschirm()
        assertNotNull(bisGesperrt())
    }

    @Test
    fun `Vorlauf - Kiosk aus zeigt nichts, unlesbar nur mit Lock-Task-Freigabe`() {
        generateSequence { shadowOf(app).nextStartedActivity }.count()
        Kiosklesefaden.vorlauf(app)
        lesefadenLeer()
        assertNull("Kiosk aus: nichts", shadowOf(app).nextStartedActivity)
        unlesbarMachen()
        Kiosklesefaden.vorlauf(app)
        lesefadenLeer()
        assertNull("unlesbar ohne Freigabe: nichts (kein Kiosk eingerichtet)", shadowOf(app).nextStartedActivity)
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        dpm.setLockTaskPackages(AndroidDpmZugriff.admin(app), arrayOf(app.packageName))
        Kiosklesefaden.vorlauf(app)
        lesefadenLeer()
        assertNotNull("K-02: unlesbar, Freigabe steht ⇒ zeigen (fail-closed)", shadowOf(app).nextStartedActivity)
    }

    private fun unlesbarMachen() {
        val datei = DatenOrte.aus(app).kiosk
        datei.parentFile?.mkdirs()
        datei.writeText("kaputt")
        assertNull(Kiosklesefaden.lesen(app))
    }

    @Test
    fun `K-02 unlesbar mit Freigabe - schon nach dem ersten Lesefehler angeheftet, nie geschlossen, kein Ausfall`() {
        kioskAn()
        unlesbarMachen()
        val c = flaecheAlsStartbildschirm()
        // Die Robolectric-Uhr steht: die Wiederholungen (+0,5 s, +1 s) laufen erst mit idleFor – gesperrt ist also
        // schon nach dem ersten Lesefehler (vorläufig fail-closed).
        assertNotNull("vorläufig fail-closed, ohne die Wiederholungen abzuwarten", bisGesperrt())
        repeat(4) {
            haupt.idleFor(Duration.ofMillis(Kiosklesung.WARTE_MS))
            lesefadenLeer()
        }
        haupt.idle()
        abwarten(app.dienste.strang::einreihen)
        assertTrue(gesperrt())
        assertFalse(c.get().isFinishing)
        assertNull(app.dienste.gesundheit.stand().von(Waechter.KIOSK).ausfall)
    }

    @Test
    fun `K-02 unlesbar ohne Freigabe - Flaeche bleibt offen, Ausfall erst nach den Wiederholungen`() {
        kioskAn(freigabe = false)
        unlesbarMachen()
        val c = flaecheAlsStartbildschirm()
        lesefadenLeer()
        haupt.idle()
        assertFalse(gesperrt())
        assertNull("noch kein Ausfall", app.dienste.gesundheit.stand().von(Waechter.KIOSK).ausfall)
        repeat(4) {
            haupt.idleFor(Duration.ofMillis(Kiosklesung.WARTE_MS))
            lesefadenLeer()
        }
        haupt.idle()
        abwarten(app.dienste.strang::einreihen)
        assertFalse(c.get().isFinishing)
        assertEquals(
            "Kiosk-Zustand nicht lesbar – Kiosk-Bildschirm bleibt offen",
            app.dienste.gesundheit.stand().von(Waechter.KIOSK).ausfall,
        )
    }

    @Test
    fun `der Lesefaden ist weder Hauptfaden noch Strang`() {
        var faden: String? = null
        var strang: String? = null
        Kiosklesung(
            lesen = {
                faden = Thread.currentThread().name
                null
            },
            lesefaden = Kiosklesefaden::einreihen,
            hauptfaden = { _, _ -> },
            entscheiden = { _, _ -> },
        ).beginnen()
        lesefadenLeer()
        abwarten({ f ->
            app.dienste.strang.einreihen {
                strang = Thread.currentThread().name
                f()
            }
        })
        assertEquals(Kiosklesefaden.NAME, faden)
        assertTrue("$strang", strang != faden && faden != Looper.getMainLooper().thread.name)
    }

    @Test
    fun `Direktstart - Flaeche vor ACTION_USER_UNLOCKED - sie holt den Start nach und heftet ohne Strang an`() {
        kioskAn()
        val um = shadowOf(app.getSystemService(UserManager::class.java))
        um.setUserUnlocked(false)
        var gestartet = 0
        Direktstart.nachEntsperren(app) { gestartet++ }
        assertEquals("im Direktstart verschoben", 0, gestartet)
        // Android hat entsperrt und startet den Startbildschirm, der Broadcast ist noch unterwegs.
        um.setUserUnlocked(true)
        startArbeitHaengt()
        flaecheAlsStartbildschirm()
        assertEquals("die Fläche holte den Start nach", 1, gestartet)
        assertNotNull(bisGesperrt())
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        haupt.idle()
        assertEquals("der späte Broadcast startet nicht noch einmal", 1, gestartet)
    }

    @Test
    fun `Rueckschritt T-B1 und U-B1 - Beenden nach dem schnellen Anheften - erst frei, dann Alias aus, dann zu`() {
        kioskAn()
        val c = flaecheAlsStartbildschirm()
        assertNotNull(bisGesperrt())
        val d = app.dienste
        val a = Auftrag.Kiosk.beenden()
        val fertig = CountDownLatch(1)
        d.strang.einreihen {
            d.frischePin.bestaetigt(Nachweisquelle.PIN)
            d.aenderungen.ausfuehren(a, Freigabe(nachweis = d.frischePin.nachweis(emptySet(), a)), d.fakten)
            fertig.countDown()
        }
        val ende = System.currentTimeMillis() + 30_000
        while (!fertig.await(10, TimeUnit.MILLISECONDS)) {
            haupt.idle()
            assertTrue(System.currentTimeMillis() < ende)
        }
        assertFalse(gesperrt())
        assertEquals(false, LockTask.startbildschirmAn(app))
        // Home danach (onResume): liest „aus“, heftet nie wieder an, schließt sich bei frei und Alias aus.
        c.pause()
        c.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        c.resume()
        lesefadenLeer()
        repeat(3) { haupt.idleFor(Duration.ofMillis(Sperrende.TAKT_MS)) }
        assertFalse(gesperrt())
        assertTrue(c.get().isFinishing)
        assertTrue(app.dienste.aenderungen.kiosk.austrittQuittieren())
    }

    @Test
    fun `Verdrahtung im Quelltext - Lesefaden statt Strang, Vorlauf beim Start, Start vor dem Einreihen nachgeholt`() {
        val flaeche = nurCode(quelle("app/src/main/java/de/ble1st/vigil/KioskActivity.kt"))
        val lesen = flaeche.substring(flaeche.indexOf("private fun zustandLesen()"))
            .substringBefore("private fun entscheiden(")
        assertTrue("zustandLesen über den Kiosk-Lesefaden", "Kiosklesefaden::einreihen" in lesen)
        assertFalse("zustandLesen nie über den Strang", Regex("""strang\s*\.\s*einreihen""").containsMatchIn(lesen))
        val oncreate = flaeche.substring(flaeche.indexOf("override fun onCreate("))
        assertTrue(oncreate.indexOf("Direktstart.nachholen(") in 0 until oncreate.indexOf(".dienste"))
        val anwendung = nurCode(quelle("app/src/main/java/de/ble1st/vigil/VigilApplication.kt"))
        val starten = anwendung.substring(anwendung.indexOf("private fun starten()"))
        assertTrue("Vorlauf vor der Start-Arbeit", starten.indexOf("Kiosklesefaden.vorlauf(") in 0 until
            starten.indexOf("dienste.startenAufStrang()"))
        val lesefaden = nurCode(quelle("app/src/main/java/de/ble1st/vigil/Kiosklesefaden.kt"))
        val verboten = Regex("""\b(strang|aenderungen|setzen|schreiben|startLockTask|stopLockTask|dienste)\b""")
        val treffer = verboten.findAll(lesefaden).map { it.value }.toList()
        assertEquals("der Lesefaden liest nur", emptyList<String>(), treffer)
    }

    private fun nurCode(text: String): String = text
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
        .replace(Regex("//[^\\n]*"), " ")

    private fun quelle(pfad: String): String =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
            .resolve(pfad).readText()
}
