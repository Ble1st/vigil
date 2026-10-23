package de.ble1st.vigil.laufzeit

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Automatikbefehl
import de.ble1st.vigil.kern.automatik.Automatiklage
import de.ble1st.vigil.kern.automatik.Eingang
import de.ble1st.vigil.kern.automatik.Inaktivitaet
import de.ble1st.vigil.kern.automatik.Termin
import de.ble1st.vigil.kern.automatik.Terminheilung
import de.ble1st.vigil.laufzeit.alarm.AlarmEmpfaenger
import de.ble1st.vigil.laufzeit.alarm.Alarme
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import de.ble1st.vigil.laufzeit.automatik.AutomatikAusfuehrer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.time.ZoneId
import java.time.ZonedDateTime

/** Alarm-Hülle (M5 Dl. 1, #50) gegen den `ShadowAlarmManager`, Empfänger im Manifest, Signal → Eingang. */
@RunWith(AndroidJUnit4::class)
class AlarmeTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val schatten = shadowOf(app.getSystemService(AlarmManager::class.java))

    @Test
    fun `planen, geplant per FLAG_NO_CREATE, loeschen - ELAPSED und RTC`() {
        val a = Alarme(app)
        assertFalse(a.geplant(Alarmart.INAKTIVITAET))
        assertTrue(a.planen(Alarmart.INAKTIVITAET, 1_000_000L).isSuccess)
        assertTrue(a.planen(Alarmart.TAEGLICHER_NEUSTART, 2_000_000_000_000L).isSuccess)
        assertTrue(a.geplant(Alarmart.INAKTIVITAET))
        val geplant = schatten.scheduledAlarms
        assertEquals(2, geplant.size)
        assertEquals(
            setOf(AlarmManager.ELAPSED_REALTIME_WAKEUP, AlarmManager.RTC_WAKEUP),
            geplant.map { it.getType() }.toSet(),
        )
        // Neu planen ersetzt (derselbe PendingIntent), statt zu verdoppeln.
        a.planen(Alarmart.INAKTIVITAET, 3_000_000L)
        assertEquals(2, schatten.scheduledAlarms.size)
        assertTrue(a.loeschen(Alarmart.INAKTIVITAET).isSuccess)
        assertFalse(a.geplant(Alarmart.INAKTIVITAET))
        assertEquals(1, schatten.scheduledAlarms.size)
    }

    @Test
    fun `Funk-Auto-Aus und SIM-Frist sind seit M5 Dl 3 gebaut (ELAPSED, eigener PendingIntent)`() {
        val a = Alarme(app)
        assertTrue(Alarmart.entries.all { it.gebaut })
        assertTrue(a.planen(Alarmart.FUNK_AUS, 1_000L).isSuccess)
        assertTrue(a.planen(Alarmart.SIM_FRIST, 2_000L).isSuccess)
        assertEquals(2, schatten.scheduledAlarms.size)
        assertTrue(a.geplant(Alarmart.FUNK_AUS) && a.geplant(Alarmart.SIM_FRIST))
        assertTrue(a.loeschen(Alarmart.SIM_FRIST).isSuccess)
        assertFalse(a.geplant(Alarmart.SIM_FRIST))
    }

    @Test
    fun `Selbstheilung plant einen fehlenden aktiven Alarm mit gespeichertem Zeitpunkt neu`() {
        val a = Alarme(app)
        val t = Termin(Alarmart.INAKTIVITAET, 9_000_000L, 1L)
        val l = Automatiklage(setOf(Inaktivitaet.ID), true, true, false, 5_000_000L, 1L, 1L,
            termine = mapOf(Alarmart.INAKTIVITAET to t))
        // „force-stop“: der PendingIntent fehlt.
        val geplant = Alarmart.entries.filter { a.geplant(it) }.toSet()
        val b = Terminheilung.auf(l, geplant).filterIsInstance<Automatikbefehl.Planen>().single()
        a.planen(b.termin.art, b.termin.zeitpunktMs)
        assertEquals(9_000_000L, schatten.scheduledAlarms.single().triggerAtMs)
        assertTrue(Terminheilung.auf(l, Alarmart.entries.filter { a.geplant(it) }.toSet()).isEmpty())
    }

    @Test
    fun `Empfaenger im Manifest, nicht exportiert, Aktion je Alarm`() {
        val treffer = app.packageManager.queryBroadcastReceivers(
            Intent(app, AlarmEmpfaenger::class.java).setAction(Alarme.AKTION + Alarmart.INAKTIVITAET.name), 0,
        )
        assertEquals(1, treffer.size)
        assertFalse(treffer.single().activityInfo.exported)
        assertEquals(Alarmart.TAEGLICHER_NEUSTART, Alarme.art(Intent(Alarme.AKTION + "TAEGLICHER_NEUSTART")))
        assertNull(Alarme.art(Intent("fremd")))
    }

    @Test
    fun `naechster taeglicher Termin heute oder morgen in Ortszeit`() {
        val zone = ZoneId.of("Europe/Berlin")
        val drei = ZonedDateTime.of(2026, 10, 8, 3, 0, 0, 0, zone).toInstant().toEpochMilli()
        val fuenf = ZonedDateTime.of(2026, 10, 8, 5, 0, 0, 0, zone).toInstant().toEpochMilli()
        val heute4 = ZonedDateTime.of(2026, 10, 8, 4, 0, 0, 0, zone).toInstant().toEpochMilli()
        val morgen4 = ZonedDateTime.of(2026, 10, 9, 4, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(heute4, Alarme.naechsterTermin(240, drei, zone))
        assertEquals(morgen4, Alarme.naechsterTermin(240, fuenf, zone))
        assertEquals(morgen4, Alarme.naechsterTermin(240, heute4, zone))
    }

    @Test
    fun `Signal wird Automaten-Eingang - USB nur mit konfiguriertem Host, Anfangswert markiert`() {
        fun usb(z: Map<String, String>) = AutomatikAusfuehrer.eingang(Systemereignis(Signal.USB_ZUSTAND, 1L, 1L, z))
        assertEquals(
            Eingang.UsbZustand(daten = false, zubehoerModus = false, anfang = false),
            usb(mapOf("verbunden" to "true", "konfiguriert" to "false")),
        )
        assertEquals(
            Eingang.UsbZustand(daten = true, zubehoerModus = true, anfang = true),
            usb(mapOf("verbunden" to "true", "konfiguriert" to "true", "zubehoer" to "true", "anfang" to "true")),
        )
        val z = AutomatikAusfuehrer.eingang(
            Systemereignis(Signal.USB_ZUBEHOER, 1L, 1L, mapOf("schluessel" to "Firma|Radio", "name" to "Radio")),
        )
        assertTrue(z is Eingang.UsbAngesteckt && z.zubehoer.istAoa)
        assertEquals(Eingang.Entsperrt, AutomatikAusfuehrer.eingang(Systemereignis(Signal.ENTSPERRT, 1L, 1L)))
        assertNull(AutomatikAusfuehrer.eingang(Systemereignis(Signal.PAKET_NEU, 1L, 1L)))
    }
}
