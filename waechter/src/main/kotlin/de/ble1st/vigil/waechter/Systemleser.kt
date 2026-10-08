package de.ble1st.vigil.waechter

import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Environment
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.Settings
import de.ble1st.vigil.kern.waechter.Autorevoke
import de.ble1st.vigil.kern.waechter.Datentraeger
import de.ble1st.vigil.kern.waechter.Datentraegerlage
import de.ble1st.vigil.kern.waechter.Kennung
import de.ble1st.vigil.kern.waechter.Konto
import de.ble1st.vigil.kern.waechter.Uhrprobe
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **#16 Auto-Revoke** (E-17): Android bietet **keinen** öffentlichen Lesezugriff auf den globalen Schalter
 * (`DeviceConfig` `permissions`, nur mit `READ_DEVICE_CONFIG`) [Wissen]; lesbar ist nur, ob Vigil selbst ausgenommen
 * ist (`isAutoRevokeWhitelisted()` für das eigene Paket). Für fremde Pakete verlangt
 * `isAutoRevokeWhitelisted(paket)` die Installer-Rolle – deshalb wird es nicht versucht.
 */
class AutoRevokeLeser(context: Context) : WaechterLeser<Autorevoke> {
    private val app: Context = context.applicationContext

    override fun lesen(): Autorevoke = Autorevoke(
        systemAktiv = null,
        vigilAusgenommen = runCatching { app.packageManager.isAutoRevokeWhitelisted }.getOrNull(),
    )
}

/**
 * **#17 Kennungen** (Warden `IdentWatch.lesen`): Gerätename (`Settings.Global.DEVICE_NAME`), Bluetooth-Name und
 * -Sichtbarkeit (`BluetoothAdapter`; `BLUETOOTH_CONNECT` gewährt sich Vigil als Device Owner selbst, E-67 – ohne
 * das Recht bzw. ohne `BLUETOOTH_SCAN` für die Sichtbarkeit „nicht lesbar“), Privates DNS (`private_dns_mode`,
 * `private_dns_specifier`) und Captive-Portal-Modus
 * (`captive_portal_mode`). Jeder nicht lesbare Wert ist `null` (Settings-Schlüssel ohne `@Readable` werfen ab
 * targetSdk 31) und wird nie als Änderung gemeldet.
 */
class KennungenLeser(context: Context) : WaechterLeser<Map<Kennung, String?>> {
    private val app: Context = context.applicationContext

    override fun lesen(): Map<Kennung, String?> {
        val (name, sichtbar) = bluetooth()
        return mapOf(
            Kennung.GERAETENAME to global(Settings.Global.DEVICE_NAME),
            Kennung.BT_NAME to name,
            Kennung.BT_SICHTBAR to sichtbar,
            Kennung.DNS_MODUS to global(Kennung.DNS_MODUS.schluessel),
            Kennung.DNS_ANBIETER to global(Kennung.DNS_ANBIETER.schluessel),
            Kennung.CAPTIVE_PORTAL to global(Kennung.CAPTIVE_PORTAL.schluessel),
        )
    }

    /** E-74: nicht gesetzt (`null`) = Grundwert „leer“; nur eine Ausnahme heißt „nicht lesbar“ (`null`). */
    private fun global(schluessel: String): String? =
        runCatching { Settings.Global.getString(app.contentResolver, schluessel).orEmpty() }.getOrNull()

    /**
     * Bluetooth-Name und -Sichtbarkeit. E-74: kein Adapter bzw. kein Name = „leer“; nur ohne Recht
     * (`SecurityException`) oder bei einer anderen Ausnahme „nicht lesbar“.
     */
    @SuppressLint("MissingPermission") // ohne Recht: SecurityException ⇒ nicht lesbar
    private fun bluetooth(): Pair<String?, String?> {
        val dienst = runCatching { app.getSystemService(BluetoothManager::class.java) }
        val adapter = dienst.getOrNull()?.adapter
        if (adapter == null) return if (dienst.isFailure) null to null else LEER to LEER
        val name = runCatching { adapter.name.orEmpty() }.getOrNull()
        val sichtbar = runCatching {
            if (adapter.scanMode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE) "1" else "0"
        }.getOrNull()
        return name to sichtbar
    }

    companion object {
        private const val LEER = ""

        /** Global-Schlüssel mit Beobachter im Anker (Bluetooth hat keinen; Bildschirm an holt nach). */
        val BEOBACHTET: List<String> = listOf(
            Settings.Global.DEVICE_NAME,
            Kennung.DNS_MODUS.schluessel,
            Kennung.DNS_ANBIETER.schluessel,
            Kennung.CAPTIVE_PORTAL.schluessel,
        )
    }
}

/** **#18 Konten** (Warden `AccountWatch.konten`): als Device Owner sieht Vigil alle Konten ohne `GET_ACCOUNTS`. */
class KontenLeser(context: Context) : WaechterLeser<List<Konto>> {
    private val app: Context = context.applicationContext

    override fun lesen(): List<Konto> = AccountManager.get(app).accounts.map { Konto(it.type, it.name) }
}

/**
 * **#19 Datenträger** (Warden `MediaWatch.lage`): eingehängte, entnehmbare Datenträger ohne den eingebauten Speicher
 * (`StorageManager.storageVolumes`, keine Berechtigung nötig) und ob das Gerät gesperrt ist
 * (`KeyguardManager.isDeviceLocked`).
 */
class DatentraegerLeser(context: Context) : WaechterLeser<Datentraegerlage> {
    private val app: Context = context.applicationContext

    override fun lesen(): Datentraegerlage {
        val sm = app.getSystemService(StorageManager::class.java)
        val eingehaengt = sm.storageVolumes
            .filter { it.isRemovable && !it.isPrimary && it.state in EINGEHAENGT }
            .map { v ->
                val beschreibung = runCatching { v.getDescription(app) }.getOrNull() ?: "Datenträger"
                Datentraeger(v.uuid ?: beschreibung, beschreibung)
            }
        val gesperrt = runCatching { app.getSystemService(KeyguardManager::class.java).isDeviceLocked }.getOrNull()
        return Datentraegerlage(eingehaengt, gesperrt)
    }

    private companion object {
        val EINGEHAENGT = setOf(Environment.MEDIA_MOUNTED, Environment.MEDIA_MOUNTED_READ_ONLY)
    }
}

/**
 * **#20 Uhr** (Warden `ClockWatch`): Wanduhr, `elapsedRealtime`, `BOOT_COUNT` und – als Gegenprobe – die Netzzeit
 * (`SystemClock.currentNetworkTimeClock()`, API 33; wirft `DateTimeException` ohne Netzzeit ⇒ `null`).
 */
class UhrLeser(context: Context) : WaechterLeser<Uhrprobe> {
    private val app: Context = context.applicationContext

    override fun lesen(): Uhrprobe = Uhrprobe(
        wandMs = System.currentTimeMillis(),
        laufMs = SystemClock.elapsedRealtime(),
        boot = runCatching {
            Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT).toLong()
        }.getOrNull(),
        netzMs = runCatching { SystemClock.currentNetworkTimeClock().millis() }.getOrNull(),
    )
}
