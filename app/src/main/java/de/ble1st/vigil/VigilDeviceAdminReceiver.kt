package de.ble1st.vigil

import android.app.admin.DeviceAdminReceiver

/**
 * Device-Admin-Empfänger von Vigil. Der Komponentenname `de.ble1st.vigil/.VigilDeviceAdminReceiver` ist
 * nach dem Provisioning fest (`dpm set-device-owner`) und darf nie umbenannt oder verschoben werden.
 * M0: ohne eigene Logik; ab M4 reiht er DAR-Callbacks nur ein (Plan §5.4 #53).
 */
class VigilDeviceAdminReceiver : DeviceAdminReceiver()
