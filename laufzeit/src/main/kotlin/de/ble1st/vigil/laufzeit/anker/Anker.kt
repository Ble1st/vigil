package de.ble1st.vigil.laufzeit.anker

import android.accounts.AccountManager
import android.accounts.OnAccountsUpdateListener
import android.app.AppOpsManager
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.usb.UsbManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.Settings

/**
 * **Anmeldung aller dynamischen Empfänger und Beobachter** (Plan §2.8, Inventur #51/#52) – gehalten vom Prozessanker
 * `VigilAdminService` (`onCreate` → [anmelden], `onDestroy` → [abmelden]). Jeder Empfang wird nur als
 * [Systemereignis] an [ziel] gegeben (der [Verteiler] reiht ihn auf dem Strang ein); hier steht keine Logik.
 *
 * Empfänger: Bildschirm an/aus, Entsperren, USB-Zustand, USB-Gerät/-Zubehör angesteckt, Zeit und Zeitzone,
 * Herunterfahren, SIM-Zustand (ein Filter); Paket neu/ersetzt/entfernt (Schema `package`); Datenträger ein/aus
 * (Schema `file`). Beobachter: Bedienungshilfen, Benachrichtigungszugriff, ADB, Entwickleroptionen, Autofill-Dienst
 * (M4 Dl. 2) und AppOps „Über anderen Apps einblenden“ (`startWatchingMode`, #5; meldet laut Emulatortest M4 Dl. 2
 * auch fremde Änderungen live – verbindlich bleibt die Nachholung über Pakete, Dienststart und 6 h, E-64); seit
 * Dl. 3 die Kennungen (#17: Gerätename, Privates DNS, Captive Portal), Konten (#18, `OnAccountsUpdateListener`) und
 * Datenträger (#19, `StorageVolumeCallback`); seit M5 Dl. 3 das Standardnetz (#39/#40, `NetworkCallback`); seit N18
 * der Audio-Modus (`OnModeChangedListener`: Anruf begonnen/beendet für die Mikrofon-Sperre).
 * **Nicht exportiert** sind alle Empfänger außer [EXPORTIERTE_AKTIONEN]: `USER_PRESENT` und `SIM_STATE_CHANGED`
 * kommen nicht vom Systemprozess (uid 1000), sondern vom SystemUI (uid 10183) bzw. Telefon-Prozess (uid 1001) –
 * einem nicht exportierten Empfänger werden sie nie zugestellt (Befund Core-M6, 10.10.2026: `ENTSPERRT` blieb
 * aus, obwohl das System `USER_PRESENT` sendet). Beide sind **geschützte Broadcasts** – nur das System darf
 * sie senden; exportiert registriert ist daher sicher (Fix 0.8.4).
 */
class Anker(
    private val ziel: (Systemereignis) -> Unit,
    /**
     * #37: `ACTION_SHUTDOWN` muss **vor** dem Prozessende verarbeitet sein (Shutdown-Marke). Der Empfänger hält den
     * Broadcast mit `goAsync` offen und ruft dies auf einem eigenen Faden (wartet höchstens kurz auf den Strang).
     * Der Aufgerufene setzt die Marke **zuerst und direkt** (nicht hinter einer belegten Warteschlange im Strang,
     * Befund 5, `VigilAdminService`) und wartet erst danach auf die übrige Verarbeitung.
     */
    private val dringend: ((Systemereignis) -> Unit)? = null,
) {
    private val empfaenger = mutableListOf<BroadcastReceiver>()
    private val beobachter = mutableListOf<ContentObserver>()
    private var appOps: AppOpsManager.OnOpChangedListener? = null
    private var konten: OnAccountsUpdateListener? = null
    private var volumes: StorageManager.StorageVolumeCallback? = null
    private var netz: ConnectivityManager.NetworkCallback? = null
    private var audiomodus: AudioManager.OnModeChangedListener? = null

    val empfaengerZahl: Int get() = empfaenger.size
    val beobachterZahl: Int
        get() = beobachter.size + listOfNotNull(appOps, konten, volumes, netz, audiomodus).size

    fun anmelden(context: Context) {
        if (empfaenger.isNotEmpty() || beobachter.isNotEmpty() || appOps != null) return
        registrieren(context, systemFilter())
        registrieren(context, paketFilter())
        registrieren(context, datentraegerFilter())
        registrieren(context, exportiertFilter(), exportiert = true)
        BEOBACHTET.forEach { (uri, signal) -> beobachten(context.contentResolver, uri, signal) }
        KENNUNGEN.forEach { uri -> beobachten(context.contentResolver, uri, Signal.KENNUNG) }
        overlayBeobachten(context)
        kontenBeobachten(context)
        datentraegerBeobachten(context)
        netzBeobachten(context)
        audiomodusBeobachten(context)
    }

    /**
     * N18: Audio-Modus (`addOnModeChangedListener`, API 31, ohne Berechtigung; Rückruf auf einem Binder-Faden, nur
     * einreihen) – das einzige Anrufende-Signal ohne `READ_PHONE_STATE`. Ob ein Anruf läuft, liest der Automat selbst.
     */
    private fun audiomodusBeobachten(context: Context) {
        val am = context.getSystemService(AudioManager::class.java) ?: return
        val l = AudioManager.OnModeChangedListener { modus ->
            ziel(Systemereignis(Signal.AUDIOMODUS, wand(), lauf(), mapOf("modus" to modus.toString())))
        }
        val ok = runCatching { am.addOnModeChangedListener(Runnable::run, l) }.isSuccess
        if (ok) audiomodus = l
    }

    /**
     * #39/#40: Standardnetz (`registerDefaultNetworkCallback`; Rückruf auf einem Systemfaden, nur einreihen). Der
     * Automat liest den Netzzustand selbst (`activeNetwork`) – das Signal ist nur der Anlass.
     */
    private fun netzBeobachten(context: Context) {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) =
                ziel(Systemereignis(Signal.NETZ, wand(), lauf(), mapOf("netz" to "verfuegbar")))

            override fun onLost(network: Network) =
                ziel(Systemereignis(Signal.NETZ, wand(), lauf(), mapOf("netz" to "verloren")))
        }
        val ok = runCatching { cm.registerDefaultNetworkCallback(cb) }.isSuccess
        if (ok) netz = cb
    }

    /** #18: Konten (`addOnAccountsUpdatedListener`, API 26; Rückruf auf dem Hauptfaden, nur einreihen). */
    private fun kontenBeobachten(context: Context) {
        val l = OnAccountsUpdateListener { ziel(Systemereignis(Signal.KONTEN, wand(), lauf())) }
        val ok = runCatching { AccountManager.get(context).addOnAccountsUpdatedListener(l, null, false) }.isSuccess
        if (ok) konten = l
    }

    /** #19: Datenträger (`registerStorageVolumeCallback`, API 30) zusätzlich zu `MEDIA_MOUNTED/EJECT`. */
    private fun datentraegerBeobachten(context: Context) {
        val sm = context.getSystemService(StorageManager::class.java) ?: return
        val cb = object : StorageManager.StorageVolumeCallback() {
            override fun onStateChanged(volume: StorageVolume) {
                val ein = volume.state in setOf(Environment.MEDIA_MOUNTED, Environment.MEDIA_MOUNTED_READ_ONLY)
                ziel(Systemereignis(if (ein) Signal.DATENTRAEGER_EIN else Signal.DATENTRAEGER_AUS, wand(), lauf()))
            }
        }
        val ok = runCatching { sm.registerStorageVolumeCallback(Runnable::run, cb) }.isSuccess
        if (ok) volumes = cb
    }

    private fun overlayBeobachten(context: Context) {
        val l = AppOpsManager.OnOpChangedListener { _, _ -> ziel(Systemereignis(Signal.OVERLAY_RECHT, wand(), lauf())) }
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return
        val ok = runCatching { ops.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, null, l) }.isSuccess
        if (ok) appOps = l
    }

    fun abmelden(context: Context) {
        empfaenger.forEach { runCatching { context.unregisterReceiver(it) } }
        empfaenger.clear()
        beobachter.forEach { runCatching { context.contentResolver.unregisterContentObserver(it) } }
        beobachter.clear()
        appOps?.let { l -> runCatching { context.getSystemService(AppOpsManager::class.java)?.stopWatchingMode(l) } }
        appOps = null
        konten?.let { l -> runCatching { AccountManager.get(context).removeOnAccountsUpdatedListener(l) } }
        konten = null
        volumes?.let { cb ->
            runCatching { context.getSystemService(StorageManager::class.java)?.unregisterStorageVolumeCallback(cb) }
        }
        volumes = null
        netz?.let { cb ->
            runCatching { context.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) }
        }
        netz = null
        audiomodus?.let { l ->
            runCatching { context.getSystemService(AudioManager::class.java)?.removeOnModeChangedListener(l) }
        }
        audiomodus = null
    }

    /**
     * [exportiert] nur für [EXPORTIERTE_AKTIONEN]: geschützte Broadcasts, die nicht vom Systemprozess
     * (uid 1000) stammen und einem nicht exportierten Empfänger nie zugestellt würden.
     */
    private fun registrieren(context: Context, filter: IntentFilter, exportiert: Boolean = false) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                // USB_STATE ist ein Sticky-Broadcast: der erste Wert bei der Registrierung ist nur Grundlinie (#27).
                val anfang = if (isInitialStickyBroadcast) mapOf("anfang" to "true") else emptyMap()
                val (s, zusatz) = signal(intent) ?: return
                val e = Systemereignis(s, wand(), lauf(), zusatz + anfang)
                val sofort = dringend
                if (s == Signal.HERUNTERFAHREN && sofort != null) {
                    val offen = goAsync()
                    Thread({ runCatching { sofort(e) }.also { offen.finish() } }, "vigil-herunterfahren").start()
                } else {
                    ziel(e)
                }
            }
        }
        val flag = if (exportiert) Context.RECEIVER_EXPORTED else Context.RECEIVER_NOT_EXPORTED
        context.registerReceiver(r, filter, flag)
        empfaenger += r
    }

    private fun beobachten(resolver: ContentResolver, uri: Uri, signal: Signal) {
        val o = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) = ziel(Systemereignis(signal, wand(), lauf()))
        }
        resolver.registerContentObserver(uri, false, o)
        beobachter += o
    }

    companion object {
        /** SIM-Zustand (`TelephonyIntents.ACTION_SIM_STATE_CHANGED`, nicht öffentlich als Konstante). */
        const val SIM_ZUSTAND: String = "android.intent.action.SIM_STATE_CHANGED"

        /** Benachrichtigungszugriff (`Settings.Secure.ENABLED_NOTIFICATION_LISTENERS`, nicht öffentlich). */
        const val BENACHRICHTIGUNGSZUGRIFF: String = "enabled_notification_listeners"

        /** Autofill-Dienst (`Settings.Secure.AUTOFILL_SERVICE`, nicht öffentlich, aber lesbar). */
        const val AUTOFILL_DIENST: String = "autofill_service"

        private val SYSTEM = mapOf(
            Intent.ACTION_SCREEN_ON to Signal.BILDSCHIRM_AN,
            Intent.ACTION_SCREEN_OFF to Signal.BILDSCHIRM_AUS,
            Intent.ACTION_USER_PRESENT to Signal.ENTSPERRT,
            USB_STATE to Signal.USB_ZUSTAND,
            UsbManager.ACTION_USB_DEVICE_ATTACHED to Signal.USB_GERAET,
            UsbManager.ACTION_USB_ACCESSORY_ATTACHED to Signal.USB_ZUBEHOER,
            Intent.ACTION_TIME_CHANGED to Signal.ZEIT_GEAENDERT,
            Intent.ACTION_TIMEZONE_CHANGED to Signal.ZEITZONE_GEAENDERT,
            Intent.ACTION_SHUTDOWN to Signal.HERUNTERFAHREN,
            SIM_ZUSTAND to Signal.SIM_ZUSTAND,
            Intent.ACTION_LOCALE_CHANGED to Signal.SPRACHE,
            BluetoothDevice.ACTION_BOND_STATE_CHANGED to Signal.BLUETOOTH_KOPPLUNG,
        )

        /** Alle Aktionen, die der Anker anmeldet (Tests, Debug). */
        val AKTIONEN: Set<String> = SYSTEM.keys + setOf(
            Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REPLACED, Intent.ACTION_PACKAGE_REMOVED,
            Intent.ACTION_MEDIA_MOUNTED, Intent.ACTION_MEDIA_EJECT,
        )

        /**
         * Aktionen, die einem nicht exportierten Empfänger **nie** zugestellt werden, weil sie nicht vom
         * Systemprozess (uid 1000) stammen: `USER_PRESENT` (SystemUI, uid 10183) und `SIM_STATE_CHANGED`
         * (Telefon-Prozess, uid 1001). Beide sind geschützte Broadcasts – nur das System darf sie senden,
         * daher ist die exportierte Registrierung sicher (Fix 0.8.4, Befund Core-M6).
         *
         * Seit 16.10.2026 auch `BOND_STATE_CHANGED`: Android sendet ihn aus dem Bluetooth-Prozess (uid `bluetooth`,
         * 1002, nicht 1000) und nur an Empfänger mit `BLUETOOTH_CONNECT` (Vigil hält es, E-67). Auch er ist ein
         * geschützter Broadcast – exportiert ist sicher; der Empfänger reiht nur ein, ohne Gerätedaten.
         */
        private val EXPORTIERTE_AKTIONEN: Set<String> =
            setOf(Intent.ACTION_USER_PRESENT, SIM_ZUSTAND, BluetoothDevice.ACTION_BOND_STATE_CHANGED)

        /** `UsbManager.ACTION_USB_STATE` ist versteckt; der Text ist seit API 12 fest. */
        private const val USB_STATE = "android.hardware.usb.action.USB_STATE"

        private val BEOBACHTET: List<Pair<Uri, Signal>> = listOf(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) to Signal.BEDIENUNGSHILFEN,
            Settings.Secure.getUriFor(BENACHRICHTIGUNGSZUGRIFF) to Signal.BENACHRICHTIGUNGSZUGRIFF,
            Settings.Global.getUriFor(Settings.Global.ADB_ENABLED) to Signal.ADB,
            Settings.Global.getUriFor(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED) to Signal.ENTWICKLEROPTIONEN,
            Settings.Secure.getUriFor(AUTOFILL_DIENST) to Signal.AUTOFILL,
            // B-5: Schalter „Uhrzeit automatisch einstellen“ (API 35 sperrt ihn für `auto_time` nicht).
            Settings.Global.getUriFor(Settings.Global.AUTO_TIME) to Signal.AUTO_ZEIT,
        )

        /** #17 Kennungen: Settings.Global-Schlüssel mit Beobachter (Bluetooth hat keinen – Bildschirm an holt nach). */
        private val KENNUNGEN: List<Uri> = listOf(
            Settings.Global.DEVICE_NAME, "private_dns_mode", "private_dns_specifier", "captive_portal_mode",
        ).map { Settings.Global.getUriFor(it) }

        private fun systemFilter() = IntentFilter().apply { (SYSTEM.keys - EXPORTIERTE_AKTIONEN).forEach(::addAction) }

        /** Wird exportiert registriert: [EXPORTIERTE_AKTIONEN] (nicht vom Systemprozess gesendet). */
        private fun exportiertFilter() = IntentFilter().apply { EXPORTIERTE_AKTIONEN.forEach(::addAction) }

        private fun paketFilter() = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }

        private fun datentraegerFilter() = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }

        /** Intent → Signal mit wenigen Zusatzangaben (nie Geheimnisse); `null` = nicht unseres. */
        fun signal(intent: Intent): Pair<Signal, Map<String, String>>? {
            val paket = intent.data?.schemeSpecificPart
            return when (val a = intent.action) {
                Intent.ACTION_PACKAGE_ADDED -> {
                    // Beim Update kommt REMOVED+ADDED mit EXTRA_REPLACING, danach REPLACED: nur REPLACED zählt.
                    if (ersetzt(intent)) null else Signal.PAKET_NEU to paket(paket)
                }
                Intent.ACTION_PACKAGE_REPLACED -> Signal.PAKET_ERSETZT to paket(paket)
                Intent.ACTION_PACKAGE_REMOVED -> if (ersetzt(intent)) null else Signal.PAKET_ENTFERNT to
                    entfernt(intent, paket)
                Intent.ACTION_MEDIA_MOUNTED -> Signal.DATENTRAEGER_EIN to emptyMap()
                Intent.ACTION_MEDIA_EJECT -> Signal.DATENTRAEGER_AUS to emptyMap()
                USB_STATE -> Signal.USB_ZUSTAND to usb(intent)
                UsbManager.ACTION_USB_DEVICE_ATTACHED, UsbManager.ACTION_USB_ACCESSORY_ATTACHED ->
                    SYSTEM.getValue(a) to Usbkennung.zusatz(intent)
                SIM_ZUSTAND -> Signal.SIM_ZUSTAND to mapOf("zustand" to (intent.getStringExtra("ss") ?: "?"))
                else -> SYSTEM[a]?.let { it to emptyMap() }
            }
        }

        private fun ersetzt(intent: Intent): Boolean = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)

        /**
         * USB-Zustand (#27): verbunden, **konfiguriert** (ein Host hat das Gerät eingerichtet – ein Ladegerät nicht),
         * Zubehör-Modus (AOA), Datenfunktion (MTP/PTP) an.
         */
        private fun usb(intent: Intent): Map<String, String> = mapOf(
            "verbunden" to intent.getBooleanExtra("connected", false).toString(),
            "konfiguriert" to intent.getBooleanExtra("configured", false).toString(),
            "zubehoer" to intent.getBooleanExtra("accessory", false).toString(),
            "daten" to (intent.getBooleanExtra("mtp", false) || intent.getBooleanExtra("ptp", false)).toString(),
        )

        /** BF-07: `datenWeg=false` = mit behaltenen Daten deinstalliert (Merker der App bleiben dann stehen). */
        private fun entfernt(intent: Intent, name: String?): Map<String, String> =
            paket(name) + ("datenWeg" to intent.getBooleanExtra(Intent.EXTRA_DATA_REMOVED, true).toString())

        private fun paket(name: String?): Map<String, String> = name?.let { mapOf("paket" to it) } ?: emptyMap()

        private fun wand(): Long = System.currentTimeMillis()

        private fun lauf(): Long = SystemClock.elapsedRealtime()
    }
}
