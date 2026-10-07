package de.ble1st.vigil.laufzeit

import android.app.admin.DeviceAdminService

/**
 * Hülle des Prozessankers (Plan §2.8, M0): Das System bindet diesen Dienst, solange Vigil Device Owner
 * ist, und hält damit den Prozess am Leben. Ab M4 registriert er in `onCreate` die dynamischen Empfänger
 * und Beobachter und meldet sie in `onDestroy` ab. Ein Vordergrunddienst kommt nur nach E-4 hinzu.
 */
class VigilAdminService : DeviceAdminService()
