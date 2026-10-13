package de.ble1st.vigil.geraet

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Looper
import android.telephony.TelephonyManager
import de.ble1st.vigil.kern.automatik.Funk
import de.ble1st.vigil.kern.automatik.Funklage
import de.ble1st.vigil.kern.automatik.Netzweglage
import de.ble1st.vigil.kern.automatik.Simzustand

/**
 * **Funk und Netz** für die Netz-Automaten #38–#41 (M5 Dl. 3): SIM-Zustand je Slot, Standardnetz, Mobilfunk-Datenweg
 * (dieselben drei L5-Fakten wie der [FaktenSammler]), WLAN/Bluetooth an und verbunden – und als **einzige Stelle**
 * das Abschalten von WLAN (`WifiManager.setWifiEnabled`) und Bluetooth (`BluetoothAdapter.disable`). Beide sind für
 * normale Apps seit Android 10 bzw. 13 wirkungslos, für den **Device Owner ausdrücklich ausgenommen** (AOSP-Doku
 * „Deprecation Exemptions: Device Owner (DO), Profile Owner (PO) and system apps“; Warden `RadioAutoOffManager`, dort
 * live bestätigt). Der Rückgabewert ist die Erfolgskontrolle (`false` ⇒ Fehler). Bluetooth braucht `BLUETOOTH_CONNECT`
 * (E-67, selbst gewährt). Lesen wirft nie: `null` = nicht lesbar. Konsist: `setWifiEnabled`/`BluetoothAdapter` nur
 * in `:geraet`.
 *
 * **Abschalten mit Schutz (C-03):** wie der Neustart nur ohne laufenden Anruf – ein WLAN-Anruf (auch ein Notruf über
 * Wi-Fi-Calling) oder ein Bluetooth-Headset-Anruf bräche sonst ab; ein unlesbarer Anrufzustand zählt wie „ja“
 * ([FunkAnrufException]: verschoben, kein Fehler der Maßnahme). Nach der Annahme durch das System wird
 * **zurückgelesen** (`isWifiEnabled`/`isEnabled`): „angenommen“ ist kein „aus“.
 *
 * @property anrufAktiv laufender Anruf ([AndroidGeraetezustand.anrufAktiv]); `null` = nicht lesbar (zählt wie ja).
 */
class AndroidFunk(
    context: Context,
    private val system: Systemlage,
    private val anrufAktiv: () -> Boolean?,
) {
    private val app: Context = context.applicationContext

    /** SIM-Zustand je Slot; `null` = keine Telefonie oder nicht lesbar. */
    fun simZustaende(): Map<Int, Simzustand>? = runCatching {
        if (!system.telefonie()) return@runCatching null
        val tm = checkNotNull(app.getSystemService(TelephonyManager::class.java))
        (0 until tm.activeModemCount).associateWith { slot -> zustand(tm.getSimState(slot)) }
    }.getOrNull()

    /** Ein Standardnetz ist da (`activeNetwork`); `null` = nicht lesbar. */
    fun online(): Boolean? =
        runCatching { app.getSystemService(ConnectivityManager::class.java).activeNetwork != null }.getOrNull()

    /** Der Mobilfunk-Datenweg (L5); ohne Telefonie alle `null` (wie Warden: dann nie belegt). */
    fun netzweg(): Netzweglage {
        val telefonie = runCatching { system.telefonie() }.getOrDefault(false)
        if (!telefonie) return Netzweglage.UNLESBAR
        return Netzweglage(
            mobileDatenAn = runCatching { system.mobileDatenAn() }.getOrNull(),
            flugmodusAn = runCatching { system.flugmodusAn() }.getOrNull(),
            simBereit = runCatching { system.simBereit() }.getOrNull(),
        )
    }

    fun funklage(): Funklage = Funklage(
        wlanAn = runCatching { wifi().isWifiEnabled }.getOrNull(),
        wlanVerbunden = runCatching { wlanVerbunden() }.getOrNull(),
        btAn = runCatching { adapter()?.isEnabled }.getOrNull(),
        btVerbunden = runCatching { btVerbunden() }.getOrNull(),
    )

    /**
     * WLAN bzw. Bluetooth abschalten (Device-Owner-Ausnahme): nicht während eines Anrufs ([FunkAnrufException]),
     * `false` vom System ⇒ Fehler mit Grund, danach Rücklesen – bleibt der Funk an, ist es ein Fehler.
     */
    fun aus(funk: Funk): Result<Unit> = Funkabschaltung.ausfuehren(
        titel = funk.titel,
        anrufAktiv = anrufAktiv,
        abschalten = {
            when (funk) {
                Funk.WLAN -> wlanAus()
                Funk.BT -> btAus()
            }
        },
        an = {
            when (funk) {
                Funk.WLAN -> wifi().isWifiEnabled
                Funk.BT -> adapter()?.isEnabled
            }
        },
        // Auf dem Hauptfaden nie warten (Plan §2.8); die Automaten laufen auf dem Strang.
        warten = { ms -> if (Looper.myLooper() != Looper.getMainLooper()) Thread.sleep(ms) },
    )

    @Suppress("DEPRECATION") // setWifiEnabled: für den Device Owner weiterhin erlaubt (siehe Klassenbeschreibung)
    private fun wlanAus(): Boolean = wifi().setWifiEnabled(false)

    // BLUETOOTH_CONNECT: im Manifest von :laufzeit, als Device Owner selbst gewährt (E-67); fehlt es, wirft disable().
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION") // disable(): für den Device Owner weiterhin erlaubt (siehe Klassenbeschreibung)
    private fun btAus(): Boolean {
        val a = checkNotNull(adapter()) { "kein Bluetooth-Adapter" }
        check(btRecht()) { "BLUETOOTH_CONNECT nicht gewährt" }
        return a.disable()
    }

    /**
     * „Verbunden“ = ein WLAN-Transport mit Internet-Fähigkeit (Warden: ein Netz ohne diese Fähigkeit entsteht auch
     * beim erfolglosen Verbindungsversuch).
     */
    @Suppress("DEPRECATION") // allNetworks: Momentaufnahme ohne Dauer-Rückruf (wie Warden)
    private fun wlanVerbunden(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        return cm.allNetworks.any { n ->
            val c = cm.getNetworkCapabilities(n) ?: return@any false
            c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    /** Klassische Audio-Profile und Hörhilfen (Warden); ohne Recht ⇒ „verbunden“ (nie ungewollt abschalten). */
    @SuppressLint("MissingPermission") // BLUETOOTH_CONNECT wird unmittelbar davor geprüft
    private fun btVerbunden(): Boolean {
        val a = adapter()
        val profile = listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET, BluetoothProfile.HEARING_AID)
        return when {
            a == null -> false
            !btRecht() -> true
            else -> profile.any { a.getProfileConnectionState(it) == BluetoothAdapter.STATE_CONNECTED }
        }
    }

    private fun btRecht(): Boolean =
        app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun wifi(): WifiManager = checkNotNull(app.getSystemService(WifiManager::class.java)) { "kein WLAN" }

    private fun adapter(): BluetoothAdapter? = app.getSystemService(BluetoothManager::class.java)?.adapter

    companion object {
        fun zustand(simState: Int): Simzustand = when (simState) {
            TelephonyManager.SIM_STATE_READY -> Simzustand.BEREIT
            TelephonyManager.SIM_STATE_ABSENT -> Simzustand.FEHLT
            TelephonyManager.SIM_STATE_UNKNOWN -> Simzustand.UNBEKANNT
            else -> Simzustand.ANDERS
        }
    }
}

/** C-03: Funk-Aus wegen eines laufenden (oder nicht lesbaren) Anrufs verschoben – kein Fehler der Maßnahme. */
class FunkAnrufException(message: String) : IllegalStateException(message)

/**
 * Die Abfolge „Anrufprüfung → Abschalten → Rücklesen“ von [AndroidFunk.aus], ohne Android (testbar). Wirft nie:
 * `Result.failure` mit [FunkAnrufException] (Anruf), Systemablehnung oder fehlendem Rücklese-Beleg.
 */
internal object Funkabschaltung {
    /** Rücklesen: höchstens [VERSUCHE] mal im Abstand [ABSTAND_MS] (das System wechselt asynchron in „aus“). */
    private const val VERSUCHE = 6
    private const val ABSTAND_MS = 250L

    @Suppress("LongParameterList") // vier Lambdas + Name: ein Sammelobjekt verschleierte nur die Ports
    fun ausfuehren(
        titel: String,
        anrufAktiv: () -> Boolean?,
        abschalten: () -> Boolean,
        an: () -> Boolean?,
        warten: (Long) -> Unit = { Thread.sleep(it) },
    ): Result<Unit> = runCatching {
        val anruf = runCatching(anrufAktiv).getOrNull()
        if (anruf != false) throw FunkAnrufException("$titel: Anruf läuft oder nicht lesbar – nicht abgeschaltet")
        check(abschalten()) { "$titel: vom System abgelehnt" }
        check(istAus(an, warten)) { "$titel: nach dem Abschalten noch an oder nicht lesbar" }
    }

    private fun istAus(an: () -> Boolean?, warten: (Long) -> Unit): Boolean {
        repeat(VERSUCHE) {
            if (runCatching(an).getOrNull() == false) return true
            warten(ABSTAND_MS)
        }
        return runCatching(an).getOrNull() == false
    }
}
