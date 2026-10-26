package de.ble1st.vigil.laufzeit

import android.app.Application
import android.app.admin.PolicyUpdateReceiver
import android.app.admin.PolicyUpdateResult
import android.app.admin.TargetUser
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.daten.speicher.Richtlinienpuffer
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.laufzeit.anker.Direktstart
import de.ble1st.vigil.laufzeit.anker.RichtlinienEmpfaenger
import de.ble1st.vigil.laufzeit.anker.Richtlinienabfluss
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import de.ble1st.vigil.laufzeit.anker.Verteiler
import de.ble1st.vigil.laufzeit.anker.VigilAdminEmpfaenger
import de.ble1st.vigil.laufzeit.takt.Abgleichbericht
import de.ble1st.vigil.laufzeit.takt.Richtlinienrueckruf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Application, die jeden Zugriff auf Laufzeit bzw. Strang zählt: im Direktstart darf der Empfänger keinen davon
 * auslösen (kein CE-Speicher, keine Dienste). Der Strang führt sofort aus.
 */
class DirektWirt : Application(), LaufzeitWirt {
    var zugriffe: Int = 0
    val signale: MutableList<Systemereignis> = java.util.concurrent.CopyOnWriteArrayList()
    private val echt: Laufzeit by lazy {
        Laufzeit(VigilStrang(), Verteiler({ it() }) {}) { error("im Direktstart-Test nicht gebraucht") }
            .also { l -> l.verteiler.anmelden { signale += it } }
    }
    override val laufzeit: Laufzeit
        get() {
            zugriffe++
            return echt
        }
}

/** N14 Befund B-1: Puffern im Direktstart, normaler Weg entsperrt, Abfluss nach der Entsperrung, Start-Verschiebung. */
@RunWith(AndroidJUnit4::class)
@Config(application = DirektWirt::class)
class DirektstartTest {
    private val app = ApplicationProvider.getApplicationContext<DirektWirt>()
    private val puffer: Richtlinienpuffer get() = Richtlinienabfluss.puffer(app)

    private fun entsperrt(an: Boolean) = shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(an)

    private fun rueckruf(code: Int, name: String = "userRestriction_no_debugging_features") =
        RichtlinienEmpfaenger().onPolicySetResult(
            app,
            name,
            Bundle().apply { putString(PolicyUpdateReceiver.EXTRA_PACKAGE_NAME, "com.beispiel.privat") },
            TargetUser.LOCAL_USER,
            PolicyUpdateResult(code),
        )

    @Before
    fun leer() {
        puffer.entnehmen()
    }

    @Test
    fun `Direktstart - nur der DE-Puffer, kein Zugriff auf Laufzeit oder Strang, nie Zusatzangaben`() {
        entsperrt(false)
        rueckruf(PolicyUpdateResult.RESULT_POLICY_SET)
        rueckruf(PolicyUpdateResult.RESULT_FAILURE_CONFLICTING_ADMIN_POLICY, "cameraDisabled </>")
        assertEquals(0, app.zugriffe)
        assertTrue(puffer.datei.path.startsWith(app.createDeviceProtectedStorageContext().filesDir.path))
        val text = puffer.datei.readText()
        assertFalse(text, text.contains("beispiel"))
        val inhalt = puffer.entnehmen().getOrThrow()
        val namen = inhalt.eintraege.map { it.richtlinie }
        assertEquals(listOf("userRestriction_no_debugging_features", "cameraDisabled"), namen)
        val codes = inhalt.eintraege.map { it.code }
        assertEquals(listOf(RichtlinienEmpfaenger.GESETZT, RichtlinienEmpfaenger.KONFLIKT), codes)
        assertTrue(inhalt.eintraege.all { it.art == RichtlinienEmpfaenger.ERGEBNIS && it.wandMs > 0 })
    }

    @Test
    fun `entsperrt - der bisherige Weg, direkt eingereiht, Puffer unberuehrt`() {
        entsperrt(true)
        rueckruf(PolicyUpdateResult.RESULT_POLICY_SET)
        assertTrue(app.zugriffe > 0)
        val fertig = CountDownLatch(1)
        app.strang.einreihen { fertig.countDown() }
        assertTrue(fertig.await(10, TimeUnit.SECONDS))
        assertEquals(Signal.RICHTLINIE, app.signale.single().signal)
        assertFalse(puffer.datei.exists())
    }

    @Test
    fun `Abfluss - gepufferte Rueckrufe werden wie normale bewertet, mit ursprunglichen Zeiten, danach leer`() {
        puffer.anhaengen(Richtlinienpuffer.Eintrag("ergebnis", "lockTask", RichtlinienEmpfaenger.GESETZT, 11L, 12L))
        puffer.anhaengen(
            Richtlinienpuffer.Eintrag("geaendert", "cameraDisabled", RichtlinienEmpfaenger.AUFGEHOBEN, 21L, 22L),
        )
        val befunde = mutableListOf<Waechterbefund>()
        var abgleiche = 0
        val uhr = object : Uhr {
            override fun wandMs(): Long = 5_000L

            override fun laufMs(): Long = 1_000L
        }
        val verteiler = Verteiler({ it() }) {}
        val gesehen = mutableListOf<Systemereignis>()
        verteiler.anmelden { gesehen += it }
        val abgleich = {
            abgleiche++
            Abgleichbericht(null, null, null)
        }
        verteiler.anmelden(Richtlinienrueckruf(abgleich, { befunde += it }, uhr))
        val text = Richtlinienabfluss.abfliessen(puffer, verteiler)
        assertEquals("2 abgeflossen, davon 1 nicht „gesetzt“", text)
        assertEquals(listOf(11L, 21L), gesehen.map { it.wandMs })
        assertEquals("ja", gesehen.first().zusatz[Richtlinienabfluss.DIREKTSTART])
        // Nur der aufgehobene Rückruf schreibt eine Zeile und stößt den Soll-Abgleich an.
        assertTrue(befunde.single().text.contains("cameraDisabled aufgehoben"))
        assertEquals(22L, befunde.single().laufMs)
        assertEquals(1, abgleiche)
        assertEquals("keine", Richtlinienabfluss.abfliessen(puffer, verteiler))
    }

    @Test
    fun `Abfluss - unlesbarer Puffer ist ein gescheiterter Schritt, danach wieder leer`() {
        puffer.datei.parentFile?.mkdirs()
        puffer.datei.writeText("kaputt")
        val verteiler = Verteiler({ it() }) {}
        assertTrue(runCatching { Richtlinienabfluss.abfliessen(puffer, verteiler) }.isFailure)
        assertEquals("keine", Richtlinienabfluss.abfliessen(puffer, verteiler))
    }

    @Test
    fun `Application-Start - im Direktstart verschoben bis USER_UNLOCKED, genau einmal`() {
        entsperrt(false)
        var gestartet = 0
        Direktstart.nachEntsperren(app) { gestartet++ }
        assertEquals(0, gestartet)
        entsperrt(true)
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, gestartet)
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, gestartet)
        // Entsperrt: sofort, ohne Empfänger.
        Direktstart.nachEntsperren(app) { gestartet++ }
        assertEquals(2, gestartet)
    }

    private fun strangLeer() {
        val fertig = CountDownLatch(1)
        app.strang.einreihen { fertig.countDown() }
        assertTrue("Strang hängt", fertig.await(10, TimeUnit.SECONDS))
    }

    /**
     * V-B1 Nebenbefund: den Start im Direktstart verschieben, dann entsperren **ohne** den Broadcast (so steht es auf
     * dem Gerät zwischen Entsperrung und `ACTION_USER_UNLOCKED`). Die Folge auf dem Strang hält [folge] fest.
     */
    private fun wartenderStart(folge: MutableList<String>) {
        app.laufzeit.verteiler.anmelden { folge += "Signal ${it.signal}" }
        entsperrt(false)
        Direktstart.nachEntsperren(app) { app.strang.einreihen { folge += "Startroutine" } }
        assertTrue("im Direktstart nichts gestartet", folge.isEmpty())
        entsperrt(true)
    }

    private class Empfaenger : VigilAdminEmpfaenger()

    /**
     * W-B3 (Feature-Test 10): wie [wartenderStart], aber Android bleibt in `RUNNING_UNLOCKING` – der CE-Speicher ist
     * offen und der Anker wird gebunden, `isUserUnlocked()` meldet aber noch `false` (AOSP `UserController`:
     * `onUserUnlocking` vor `finishUserUnlocked`). So stand es in jedem Boot-Lauf des Feature-Tests 10.
     */
    private fun wartenderStartInUnlocking(folge: MutableList<String>) {
        app.laufzeit.verteiler.anmelden { folge += "Signal ${it.signal}" }
        entsperrt(false)
        Direktstart.nachEntsperren(app) { app.strang.einreihen { folge += "Startroutine" } }
        assertTrue("im Direktstart nichts gestartet", folge.isEmpty())
    }

    /**
     * **W-B3 (Emulator-Feature-Test 10, 1.1.10): der Anker entsteht, bevor `isUserUnlocked()` `true` meldet.** In 1.1.9
     * holte er dann nicht nach – `ANKER_GEBUNDEN` stand vor der Startroutine und fand keinen Leser („schon früh
     * gezählt“ fehlte in 9 von 9 Neustarts, ohne Kiosk fehlte die Zählung). Jetzt belegt sein Dasein (nicht
     * directBootAware) den offenen CE-Speicher: Startroutine, dann das Signal. Mit 1.1.9 ist dieser Test rot.
     */
    @Test
    fun `W-B3 Prozessanker in RUNNING_UNLOCKING (isUserUnlocked false) - erst Startroutine, dann ANKER_GEBUNDEN`() {
        val folge = CopyOnWriteArrayList<String>()
        wartenderStartInUnlocking(folge)
        Prozessmarke.zuruecksetzen()
        val ctl = Robolectric.buildService(VigilAdminService::class.java).create()
        shadowOf(Looper.getMainLooper()).idle()
        strangLeer()
        assertEquals("$folge", "Startroutine", folge.first())
        assertTrue("$folge", folge.indexOf("Signal ${Signal.ANKER_GEBUNDEN}") > 0)
        // Danach wird Android RUNNING_UNLOCKED und sendet ACTION_USER_UNLOCKED: kein zweiter Start.
        entsperrt(true)
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()
        strangLeer()
        assertEquals("$folge", 1, folge.count { it == "Startroutine" })
        ctl.destroy()
    }

    @Test
    fun `W-B3 Device-Admin-Rueckruf in RUNNING_UNLOCKING - erst Startroutine, dann das Signal`() {
        val folge = CopyOnWriteArrayList<String>()
        wartenderStartInUnlocking(folge)
        Empfaenger().onLockTaskModeEntering(app, Intent(), app.packageName)
        strangLeer()
        assertEquals("$folge", listOf("Startroutine", "Signal ${Signal.SPERRMODUS_EIN}"), folge.toList())
        entsperrt(true)
        assertFalse("schon gelaufen", Direktstart.nachholen(app, "Test"))
    }

    @Test
    fun `W-B3 Richtlinien-Rueckruf in RUNNING_UNLOCKING - directBootAware, prueft selbst und puffert nur`() {
        val folge = CopyOnWriteArrayList<String>()
        wartenderStartInUnlocking(folge)
        rueckruf(PolicyUpdateResult.RESULT_POLICY_SET, "lockTask")
        strangLeer()
        assertTrue("kein Start, kein Signal: $folge", folge.isEmpty())
        assertEquals(1, puffer.entnehmen().getOrThrow().eintraege.size)
        // Aufräumen: den wartenden Start (wie am Gerät mit USER_UNLOCKED) laufen lassen.
        entsperrt(true)
        assertTrue(Direktstart.nachholen(app, "Test"))
    }

    @Test
    fun `W-B3 nachholen - nur mit ceKomponente vor isUserUnlocked, genau einmal`() {
        var gestartet = 0
        entsperrt(false)
        Direktstart.nachEntsperren(app) { gestartet++ }
        assertFalse("ohne CE-Beleg nichts (directBootAware-Aufrufer)", Direktstart.nachholen(app, "Test"))
        assertEquals(0, gestartet)
        assertTrue(Direktstart.nachholen(app, "Prozessanker", ceKomponente = true))
        assertEquals(1, gestartet)
        assertFalse("schon gelaufen", Direktstart.nachholen(app, "Prozessanker", ceKomponente = true))
        entsperrt(true)
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("der späte Broadcast startet nicht noch einmal", 1, gestartet)
    }

    @Test
    fun `V-B1 nachholen - wartender Start laeuft sofort und genau einmal, der spaete Broadcast ohne Wirkung`() {
        var gestartet = 0
        assertFalse("nichts wartet", Direktstart.nachholen(app, "Test"))
        entsperrt(false)
        Direktstart.nachEntsperren(app) { gestartet++ }
        assertFalse("noch gesperrt: kein CE-Zugriff", Direktstart.nachholen(app, "Test"))
        assertEquals(0, gestartet)
        entsperrt(true)
        assertTrue(Direktstart.nachholen(app, "Test"))
        assertEquals(1, gestartet)
        assertFalse("schon gelaufen", Direktstart.nachholen(app, "Test"))
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("der Empfänger ist abgemeldet", 1, gestartet)
    }

    /**
     * **V-B1 Nebenbefund (Feature-Test 9, K-3): der Prozessanker im Direktstart.** Android bindet ihn gleich nach der
     * Entsperrung, vor `ACTION_USER_UNLOCKED` – bis 1.1.8 stand `ANKER_GEBUNDEN` deshalb vor der Startroutine auf dem
     * Strang und fand keine Leser („Prozessstart schon früh gezählt“ fehlte in allen Boot-Läufen). Jetzt holt der
     * Anker den Start zuerst nach: Startroutine, dann sein Signal.
     */
    @Test
    fun `V-B1 Prozessanker zwischen Entsperrung und USER_UNLOCKED - die Startroutine steht vor ANKER_GEBUNDEN`() {
        val folge = CopyOnWriteArrayList<String>()
        wartenderStart(folge)
        Prozessmarke.zuruecksetzen()
        val ctl = Robolectric.buildService(VigilAdminService::class.java).create()
        shadowOf(Looper.getMainLooper()).idle()
        strangLeer()
        assertEquals("$folge", "Startroutine", folge.first())
        assertTrue("$folge", folge.indexOf("Signal ${Signal.ANKER_GEBUNDEN}") > 0)
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()
        strangLeer()
        assertEquals("$folge", 1, folge.count { it == "Startroutine" })
        ctl.destroy()
    }

    @Test
    fun `V-B1 Device-Admin- und Richtlinien-Rueckruf vor USER_UNLOCKED - erst die Startroutine, dann das Signal`() {
        val folge = CopyOnWriteArrayList<String>()
        wartenderStart(folge)
        // Etwa der Lock Task der Kiosk-Fläche gleich nach dem Neustart (onLockTaskModeEntering).
        Empfaenger().onLockTaskModeEntering(app, Intent(), app.packageName)
        rueckruf(PolicyUpdateResult.RESULT_POLICY_SET, "lockTask")
        strangLeer()
        assertEquals(
            "$folge",
            listOf("Startroutine", "Signal ${Signal.SPERRMODUS_EIN}", "Signal ${Signal.RICHTLINIE}"),
            folge.toList(),
        )
        assertFalse("entsperrt: nichts gepuffert", puffer.datei.exists())
    }
}
