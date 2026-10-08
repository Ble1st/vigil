package de.ble1st.vigil

import de.ble1st.vigil.laufzeit.anker.VigilAdminEmpfaenger

/**
 * Device-Admin-Empfänger von Vigil. Der Komponentenname `de.ble1st.vigil/.VigilDeviceAdminReceiver` ist
 * nach dem Provisioning fest (`dpm set-device-owner`) und darf nie umbenannt oder verschoben werden.
 * Seit M4 reiht er die DAR-Rückrufe nur ein (Plan §5.4 #53) – die Rückrufe stehen in `:laufzeit/VigilAdminEmpfaenger`.
 */
class VigilDeviceAdminReceiver : VigilAdminEmpfaenger()
