package de.ble1st.vigil.laufzeit

import android.app.admin.PolicyUpdateReceiver
import android.app.admin.PolicyUpdateResult
import android.app.admin.TargetUser
import android.content.Intent
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.RichtlinienEmpfaenger
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import de.ble1st.vigil.laufzeit.anker.VigilAdminEmpfaenger
import de.ble1st.vigil.laufzeit.takt.Abgleichbericht
import de.ble1st.vigil.laufzeit.takt.EigeneRichtlinien
import de.ble1st.vigil.laufzeit.takt.Richtlinienrueckruf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** N14 (Policy-Engine-Rückrufe) und N16 (`onSystemUpdatePending`): nur einreihen, Bewertung auf dem Strang. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestWirt::class)
class RichtlinienrueckrufTest {
    private val app = ApplicationProvider.getApplicationContext<TestWirt>()

    private class Testuhr(var lauf: Long = 1_000L) : Uhr {
        override fun wandMs(): Long = 5_000L

        override fun laufMs(): Long = lauf
    }

    private class AdminEmpfaenger : VigilAdminEmpfaenger()

    private fun gesehen(): List<Systemereignis> {
        val liste = mutableListOf<Systemereignis>()
        app.laufzeit.verteiler.anmelden { liste += it }
        return liste
    }

    private fun strangLeer() {
        val fertig = CountDownLatch(1)
        app.strang.einreihen { fertig.countDown() }
        assertTrue(fertig.await(10, TimeUnit.SECONDS))
    }

    private fun signal(art: String, code: Int, name: String = "userRestriction_no_debugging_features") =
        Systemereignis(
            Signal.RICHTLINIE,
            5_000L,
            1_000L,
            mapOf(
                RichtlinienEmpfaenger.ART to art,
                RichtlinienEmpfaenger.RICHTLINIE to name,
                RichtlinienEmpfaenger.ERGEBNIS_CODE to "$code",
            ),
        )

    @Test
    fun `Empfaenger reiht nur Identifier und Code ein, nie die Zusatzangaben`() {
        val liste = gesehen()
        val zusatz = Bundle().apply { putString(PolicyUpdateReceiver.EXTRA_PACKAGE_NAME, "com.beispiel.privat") }
        RichtlinienEmpfaenger().onPolicyChanged(
            app,
            "permissionGrant",
            zusatz,
            TargetUser.LOCAL_USER,
            PolicyUpdateResult(PolicyUpdateResult.RESULT_FAILURE_CONFLICTING_ADMIN_POLICY),
        )
        strangLeer()
        val e = liste.single { it.signal == Signal.RICHTLINIE }
        assertEquals(
            mapOf(
                RichtlinienEmpfaenger.ART to RichtlinienEmpfaenger.GEAENDERT,
                RichtlinienEmpfaenger.RICHTLINIE to "permissionGrant",
                RichtlinienEmpfaenger.ERGEBNIS_CODE to "1",
            ),
            e.zusatz,
        )
        assertTrue(e.zusatz.values.none { "beispiel" in it })
        assertEquals("userRestriction_x", RichtlinienEmpfaenger.name("userRestriction_x </>"))
        assertEquals("?", RichtlinienEmpfaenger.name(" "))
    }

    @Test
    fun `onSystemUpdatePending reiht SYSTEMUPDATE mit Eingang ein`() {
        val liste = gesehen()
        AdminEmpfaenger().onSystemUpdatePending(app, Intent(), 1_234L)
        strangLeer()
        val e = liste.single { it.signal == Signal.SYSTEMUPDATE }
        assertEquals("1234", e.zusatz[VigilAdminEmpfaenger.UPDATE_SEIT])
    }

    @Test
    fun `Erfolg ohne Zeile, Konflikt mit Zeile und Abgleich, entprellt, Abgleich hoechstens einmal je Pause`() {
        val uhr = Testuhr()
        val befunde = mutableListOf<Waechterbefund>()
        var abgleiche = 0
        val r = Richtlinienrueckruf({
            abgleiche++
            Abgleichbericht(null, null, null)
        }, { befunde += it }, uhr)
        assertNull(r.bearbeiten(signal(RichtlinienEmpfaenger.ERGEBNIS, RichtlinienEmpfaenger.GESETZT)))
        assertNull(r.bearbeiten(signal(RichtlinienEmpfaenger.GEAENDERT, RichtlinienEmpfaenger.GESETZT)))
        assertTrue(befunde.isEmpty())
        assertEquals(0, abgleiche)

        val t = r.bearbeiten(signal(RichtlinienEmpfaenger.GEAENDERT, RichtlinienEmpfaenger.KONFLIKT))!!
        assertTrue(t, t.contains("überstimmt") && t.contains("Soll-Abgleich"))
        val b = befunde.single()
        assertEquals(Waechter.SOLL_ABGLEICH.titel, b.quelle)
        assertEquals(Befundart.ZUSTAND, b.art)
        assertTrue(b.text.contains("userRestriction_no_debugging_features"))
        assertEquals(1, abgleiche)

        // andere Richtlinie kurz danach: Zeile ja, Abgleich erst nach der Pause
        uhr.lauf += 10_000L
        r.bearbeiten(signal(RichtlinienEmpfaenger.ERGEBNIS, RichtlinienEmpfaenger.KONFLIKT, "lockTask"))
        assertEquals(2, befunde.size)
        assertEquals(1, abgleiche)
        // dieselbe Meldung binnen 30 min: keine weitere Zeile, kein Abgleich (Schleifenschutz)
        uhr.lauf += 5 * 60_000L
        r.bearbeiten(signal(RichtlinienEmpfaenger.GEAENDERT, RichtlinienEmpfaenger.KONFLIKT))
        assertEquals(2, befunde.size)
        assertEquals(1, abgleiche)
        uhr.lauf += Richtlinienrueckruf.PAUSE_MS
        r.bearbeiten(signal(RichtlinienEmpfaenger.GEAENDERT, RichtlinienEmpfaenger.AUFGEHOBEN, "cameraDisabled"))
        assertEquals(2, abgleiche)
        uhr.lauf += Richtlinienrueckruf.SPERRFRIST_MS
        r.bearbeiten(signal(RichtlinienEmpfaenger.GEAENDERT, RichtlinienEmpfaenger.KONFLIKT))
        assertEquals(4, befunde.size)
        assertEquals(3, abgleiche)
    }

    @Test
    fun `B-7 - eigene Aufhebung binnen der Frist ohne Zeile, fremde und Konflikte mit Zeile`() {
        val uhr = Testuhr()
        val eigene = EigeneRichtlinien(uhr)
        val befunde = mutableListOf<Waechterbefund>()
        var abgleiche = 0
        val r = Richtlinienrueckruf({
            abgleiche++
            Abgleichbericht(null, null, null)
        }, { befunde += it }, uhr, eigen = eigene::eigen)
        val kamera = "userRestriction_no_camera"
        eigene.vermerken(kamera)
        uhr.lauf += 2_000L
        val t = r.bearbeiten(signal(RichtlinienEmpfaenger.ERGEBNIS, RichtlinienEmpfaenger.AUFGEHOBEN, kamera))!!
        assertTrue(t, t.contains("eigene Änderung"))
        assertTrue(befunde.isEmpty())
        assertEquals(0, abgleiche)
        assertEquals(1, r.eigeneUnterdrueckt)
        // fremd: keine eigene Änderung dieser Richtlinie ⇒ Zeile wie bisher
        val fremd = "userRestriction_no_sms"
        r.bearbeiten(signal(RichtlinienEmpfaenger.GEAENDERT, RichtlinienEmpfaenger.AUFGEHOBEN, fremd))
        assertEquals(1, befunde.size)
        // eigene Änderung, aber Konflikt: Vigils Wert gilt nicht ⇒ Zeile
        eigene.vermerken("cameraDisabled")
        r.bearbeiten(signal(RichtlinienEmpfaenger.ERGEBNIS, RichtlinienEmpfaenger.KONFLIKT, "cameraDisabled"))
        assertEquals(2, befunde.size)
        // nach Ablauf der Frist gilt dieselbe Richtlinie wieder als fremd
        uhr.lauf += EigeneRichtlinien.FRIST_MS + 1
        r.bearbeiten(signal(RichtlinienEmpfaenger.GEAENDERT, RichtlinienEmpfaenger.AUFGEHOBEN, kamera))
        assertEquals(3, befunde.size)
        assertEquals(1, r.eigeneUnterdrueckt)
    }

    @Test
    fun `Gruende je Code`() {
        val g = RichtlinienEmpfaenger.GEAENDERT
        val e = RichtlinienEmpfaenger.ERGEBNIS
        assertNull(Richtlinienrueckruf.grund(e, RichtlinienEmpfaenger.GESETZT))
        assertEquals("aufgehoben", Richtlinienrueckruf.grund(g, RichtlinienEmpfaenger.AUFGEHOBEN))
        assertTrue(Richtlinienrueckruf.grund(e, RichtlinienEmpfaenger.KONFLIKT)!!.startsWith("abgelehnt"))
        assertTrue(Richtlinienrueckruf.grund(e, RichtlinienEmpfaenger.HARDWAREGRENZE)!!.contains("nicht unterstützt"))
        assertEquals("nicht gesetzt (Grund -1)", Richtlinienrueckruf.grund(e, RichtlinienEmpfaenger.UNBEKANNT))
    }
}
