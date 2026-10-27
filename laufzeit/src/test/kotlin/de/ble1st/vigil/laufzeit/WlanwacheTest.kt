package de.ble1st.vigil.laufzeit

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.laufzeit.anker.Wlanwache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * **Y-B1 (Feature-Test 12, 1.1.12):** die Wache meldet sich beim Öffnen der WLAN-Seite bzw. beim Umlegen von
 * „Netznamen prüfen“ neu an; Android meldet die bestehende Verbindung dann sofort wieder. Bis 1.1.11 galt sie danach
 * als „schon da“ mit Beginn = Anmeldung (`wlan_lesen`: `seit=801039` → `seit=904578`) – „Verbunden seit“ sprang auf die
 * Zeit des Öffnens. Jetzt behält dieselbe Verbindung Beginn, „bekannt“ und Lage beim Verbinden; eine neue nicht.
 *
 * **Z-B1 (Feature-Test 13, 1.1.13):** zwei Neuanmeldungen unmittelbar hintereinander (Einschalten über den
 * Android-Dialog: `einschalten` und `auffrischen`) – die zweite fand `verbunden` noch leer und löschte den Merker, der
 * veraltete Rückruf der ersten trug die Verbindung danach „schon da“ mit Beginn = Anmeldung ein (`seit` 89698 → 376460,
 * zweimal „(schon da)“ binnen 1 ms). Die Tests bilden die Reihenfolge der Rückrufe nach, wie Android sie zustellen kann
 * (`ConnectivityManager.CallbackHandler`: Rückruf unter `sCallbacks` geholt, danach ohne Sperre aufgerufen).
 */
@RunWith(AndroidJUnit4::class)
class WlanwacheTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val cm = checkNotNull(app.getSystemService(ConnectivityManager::class.java))

    private fun rueckruf(): ConnectivityManager.NetworkCallback = shadowOf(cm).networkCallbacks.single()

    private fun weiter(s: Long) = ShadowSystemClock.advanceBy(Duration.ofSeconds(s))

    /** Z-B1: WLAN-Fähigkeiten (wie Android sie ohne Standortrecht meldet: Transport WLAN, kein VPN). */
    private fun faehigkeiten(): NetworkCapabilities = ShadowNetworkCapabilities.newInstance().also {
        shadowOf(it).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
    }

    /** Z-B1: ein bestehendes WLAN – in der Momentaufnahme jeder folgenden Anmeldung (`getAllNetworks`, I-1). */
    @Suppress("DEPRECATION") // NetworkInfo: nur so nimmt der Robolectric-Schatten ein Netz in getAllNetworks auf
    private fun wlan(id: Int): Network = ShadowNetwork.newInstance(id).also { n ->
        val info = ShadowNetworkInfo.newInstance(
            NetworkInfo.DetailedState.CONNECTED,
            ConnectivityManager.TYPE_WIFI,
            0,
            true,
            true,
        )
        shadowOf(cm).addNetwork(n, info)
        shadowOf(cm).setNetworkCapabilities(n, faehigkeiten())
    }

    /** Z-B1: so stellt Android eine bestehende Verbindung nach dem Anmelden zu (`CALLBACK_AVAILABLE`). */
    private fun meldet(cb: ConnectivityManager.NetworkCallback, n: Network) {
        cb.onAvailable(n)
        cb.onCapabilitiesChanged(n, faehigkeiten())
    }

    /** Z-B1: eine Wache mit einer Verbindung, die Vigil selbst verbinden sah (`bekannt`, Beginn = Verbinden). */
    private fun wacheMitVerbindung(vararg ids: Int): Pair<Wlanwache, List<Network>> {
        shadowOf(cm).clearAllNetworks()
        val wache = Wlanwache(app, {}, { _, _ -> })
        assertTrue(wache.sicherstellen())
        weiter(10)
        val netze = ids.map { wlan(it) }
        netze.forEach { meldet(rueckruf(), it) }
        assertEquals(ids.size, checkNotNull(wache.stand().verbindungen).size)
        return wache to netze
    }

    @Test
    fun `Y-B1 - Neuanmelden bei derselben Verbindung behaelt den Beginn, eine neue Verbindung beginnt neu`() {
        val wache = Wlanwache(app, {}, { _, _ -> })
        assertTrue(wache.sicherstellen())
        weiter(10)
        val netz = ShadowNetwork.newInstance(42)
        rueckruf().onAvailable(netz)
        val vorher = checkNotNull(wache.stand().verbindungen).single()
        assertTrue(vorher.bekannt)
        // Die WLAN-Seite wird geöffnet: neu anmelden, Android meldet die bestehende Verbindung gleich wieder.
        weiter(90)
        assertTrue(wache.neuAnmelden())
        rueckruf().onAvailable(netz)
        val nachher = checkNotNull(wache.stand().verbindungen).single()
        assertEquals("Beginn derselben Verbindung", vorher.seitLaufMs, nachher.seitLaufMs)
        assertTrue("weiter „bekannt“ (kein „schon vor Vigil da“)", nachher.bekannt)
        assertEquals(vorher.gesperrt, nachher.gesperrt)
        assertEquals(vorher.aus, nachher.aus)
        // Noch einmal (Schalter umgelegt): dasselbe.
        weiter(30)
        assertTrue(wache.neuAnmelden())
        rueckruf().onAvailable(netz)
        assertEquals(vorher.seitLaufMs, checkNotNull(wache.stand().verbindungen).single().seitLaufMs)
        // Eine andere Verbindung, die erst nach dem Anmeldefenster kommt, ist neu (Beginn = jetzt).
        weiter(10)
        rueckruf().onAvailable(ShadowNetwork.newInstance(43))
        val neu = checkNotNull(wache.stand().verbindungen).first { it.netz != vorher.netz }
        assertTrue(neu.seitLaufMs > vorher.seitLaufMs)
        assertTrue(neu.bekannt)
    }

    @Test
    fun `abmelden vergisst alles - danach ist eine bestehende Verbindung wieder schon da mit Beginn der Anmeldung`() {
        val wache = Wlanwache(app, {}, { _, _ -> })
        assertTrue(wache.sicherstellen())
        weiter(10)
        val netz = ShadowNetwork.newInstance(44)
        rueckruf().onAvailable(netz)
        val vorher = checkNotNull(wache.stand().verbindungen).single()
        weiter(60)
        wache.abmelden()
        assertTrue(wache.sicherstellen())
        rueckruf().onAvailable(netz)
        val nachher = checkNotNull(wache.stand().verbindungen).single()
        assertFalse(nachher.bekannt)
        assertTrue(nachher.seitLaufMs > vorher.seitLaufMs)
    }

    @Test
    fun `Z-B1 - zwei Neuanmeldungen ohne Rueckruf dazwischen behalten den Beginn, veralteter Rueckruf wirkt nicht`() {
        val (wache, netze) = wacheMitVerbindung(42)
        val netz = netze.single()
        val vorher = checkNotNull(wache.stand().verbindungen).single()
        assertTrue(vorher.bekannt)
        weiter(90)
        // Einschalten über den Android-Dialog: `einschalten` und gleich danach `auffrischen` – ohne Rückruf dazwischen.
        assertTrue(wache.neuAnmelden())
        val erster = rueckruf()
        assertTrue(wache.neuAnmelden())
        val zweiter = rueckruf()
        assertNotSame(erster, zweiter)
        // Android hatte den Rückruf der ersten Anmeldung schon geholt; er kommt erst jetzt an – veraltet.
        meldet(erster, netz)
        val zwischen = wache.stand()
        assertEquals("der veraltete Rückruf trägt nichts ein", emptyList<Any>(), zwischen.verbindungen)
        assertFalse("der veraltete Rückruf erfüllt I-1 der neuen Anmeldung nicht", zwischen.bereit)
        meldet(zweiter, netz)
        val stand = wache.stand()
        val nachher = checkNotNull(stand.verbindungen).single()
        assertEquals("Beginn derselben Verbindung", vorher.seitLaufMs, nachher.seitLaufMs)
        assertTrue("weiter „bekannt“", nachher.bekannt)
        assertEquals(vorher.gesperrt, nachher.gesperrt)
        assertEquals(vorher.aus, nachher.aus)
        assertTrue(stand.bereit)
        assertTrue("Merker nach „bereit“ leer: $wache", wache.toString().endsWith("vorher=0)"))
    }

    @Test
    fun `Z-B1 - dreifach in jeder Reihenfolge, veraltete Rueckrufe dazwischen und danach, der Beginn bleibt`() {
        val (wache, netze) = wacheMitVerbindung(42)
        val netz = netze.single()
        val vorher = checkNotNull(wache.stand().verbindungen).single()
        weiter(60)
        assertTrue(wache.neuAnmelden())
        val erster = rueckruf()
        assertTrue(wache.neuAnmelden())
        val zweiter = rueckruf()
        meldet(erster, netz) // veraltet, zwischen der zweiten und der dritten Neuanmeldung
        weiter(1)
        assertTrue(wache.neuAnmelden())
        val dritter = rueckruf()
        meldet(zweiter, netz) // veraltet
        meldet(dritter, netz)
        erster.onLost(netz) // veraltet: trennt nichts
        zweiter.onCapabilitiesChanged(netz, faehigkeiten()) // veraltet
        val stand = wache.stand()
        val nachher = checkNotNull(stand.verbindungen).single()
        assertEquals(vorher.seitLaufMs, nachher.seitLaufMs)
        assertTrue(nachher.bekannt)
        assertEquals("kein falsches „getrennt“", emptyList<Any>(), stand.getrennt)
        // Und noch einmal, nachdem die dritte Anmeldung ihre Rückrufe bekam (der übliche Weg, Y-B1): dasselbe.
        weiter(30)
        assertTrue(wache.neuAnmelden())
        meldet(rueckruf(), netz)
        assertEquals(vorher.seitLaufMs, checkNotNull(wache.stand().verbindungen).single().seitLaufMs)
    }

    @Test
    fun `Z-B1 - ein Handle, der nach der Neuanmeldung nicht wiederkommt, wird nicht mitgeschleppt`() {
        val (wache, netze) = wacheMitVerbindung(42, 43)
        val (bleibt, geht) = netze
        val vorher = checkNotNull(wache.stand().verbindungen).associateBy { it.netz }
        weiter(60)
        assertTrue(wache.neuAnmelden())
        // Netzwechsel zwischen den Neuanmeldungen: 43 ist weg (nicht mehr in der Momentaufnahme, kein Rückruf).
        shadowOf(cm).removeNetwork(geht)
        assertTrue(wache.neuAnmelden())
        meldet(rueckruf(), bleibt)
        val stand = wache.stand()
        assertTrue("bereit: jede Verbindung der Momentaufnahme hat sich gemeldet", stand.bereit)
        val nachher = checkNotNull(stand.verbindungen).single()
        assertEquals(bleibt.networkHandle, nachher.netz)
        assertEquals(vorher.getValue(bleibt.networkHandle).seitLaufMs, nachher.seitLaufMs)
        assertTrue("43 ist aus dem Merker gefallen: $wache", wache.toString().endsWith("vorher=0)"))
        // Meldete Android 43 nach einer weiteren Neuanmeldung (gedacht: derselbe Handle), begänne es neu – der alte
        // Beginn wurde nicht mitgeschleppt.
        weiter(30)
        assertTrue(wache.neuAnmelden())
        val cb = rueckruf()
        meldet(cb, bleibt)
        meldet(cb, geht)
        val neu = checkNotNull(wache.stand().verbindungen).single { it.netz == geht.networkHandle }
        assertTrue(neu.seitLaufMs > vorher.getValue(geht.networkHandle).seitLaufMs)
        assertFalse("„schon da“, nicht der alte Stand", neu.bekannt)
    }

    @Test
    fun `Z-B1 - getrennt waehrend der Neuanmeldung faellt aus dem Merker, die neue Verbindung beginnt neu`() {
        val (wache, netze) = wacheMitVerbindung(42)
        val netz = netze.single()
        val vorher = checkNotNull(wache.stand().verbindungen).single()
        weiter(60)
        assertTrue(wache.neuAnmelden())
        meldet(rueckruf(), netz)
        rueckruf().onLost(netz)
        val stand = wache.stand()
        assertEquals(emptyList<Any>(), stand.verbindungen)
        assertEquals(vorher.seitLaufMs, stand.getrennt.single().seitLaufMs)
        assertTrue(wache.toString().endsWith("vorher=0)"))
        // `svc wifi disable`/`enable`: eine neue Verbindung (neuer Handle) nach dem Anmeldefenster ist neu.
        shadowOf(cm).removeNetwork(netz)
        weiter(20)
        rueckruf().onAvailable(wlan(44))
        val neu = checkNotNull(wache.stand().verbindungen).single()
        assertTrue(neu.seitLaufMs > vorher.seitLaufMs)
        assertTrue(neu.bekannt)
    }
}
