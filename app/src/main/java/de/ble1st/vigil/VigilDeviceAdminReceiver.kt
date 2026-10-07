package de.ble1st.vigil

import android.app.admin.DeviceAdminReceiver

/**
 * Device-Admin-Empfänger von Vigil. Noch ohne eigene Logik; die Klasse wird für die
 * Manifest-Deklaration und die spätere Einrichtung als Device Owner benötigt.
 */
class VigilDeviceAdminReceiver : DeviceAdminReceiver()
