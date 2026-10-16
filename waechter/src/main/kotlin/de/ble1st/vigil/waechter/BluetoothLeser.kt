package de.ble1st.vigil.waechter

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import de.ble1st.vigil.kern.waechter.Bluetoothlage
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **Bluetooth-Kopplung** (16.10.2026): die gekoppelten Geräte (`BluetoothAdapter.getBondedDevices`) – nur lesend.
 *
 * **Recht:** `getBondedDevices` verlangt seit Android 12 `BLUETOOTH_CONNECT`. Vigil hält es bereits: als Device Owner
 * gewährt es sich das Recht beim Start selbst (E-67, `geraet/Selbstgewaehrung`, die **einzige** Stelle mit
 * `PERMISSION_GRANT_STATE_GRANTED`; `BLUETOOTH_CONNECT` ist kein Sensorrecht, `BLUETOOTH_SCAN` bleibt verboten). Für
 * diesen Leser kommt also kein neues Recht und keine neue Selbstgewährung hinzu. Fehlt das Recht trotzdem (Gewährung
 * gescheitert, vom Nutzer entzogen), liefert der Leser `null` ⇒ **Ausfall**, nie „keine Geräte“.
 *
 * Kein Adapter (Gerät ohne Bluetooth) ⇒ „an, keine Geräte“; Adapter aus ⇒ `an = false` (Android liefert dann immer
 * eine leere Menge – der Wächter vergleicht dann nicht). Die Adressen gehen nur an den Wächter, der sie sofort in
 * Prüfwerte umrechnet; Gerätenamen werden gar nicht erst gelesen.
 */
class BluetoothLeser(context: Context) : WaechterLeser<Bluetoothlage> {
    private val app: Context = context.applicationContext

    @SuppressLint("MissingPermission") // BLUETOOTH_CONNECT wird unmittelbar davor geprüft (E-67)
    override fun lesen(): Bluetoothlage? {
        val recht = app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val adapter = if (recht) app.getSystemService(BluetoothManager::class.java)?.adapter else null
        return when {
            !recht -> null
            // Kein Bluetooth-Adapter (z. B. Emulator): nichts gekoppelt, kein Ausfall.
            adapter == null -> Bluetoothlage(true, emptyList())
            adapter.state != BluetoothAdapter.STATE_ON -> Bluetoothlage(false, emptyList())
            else -> adapter.bondedDevices?.let { g -> Bluetoothlage(true, g.map { it.address }) }
        }
    }
}
