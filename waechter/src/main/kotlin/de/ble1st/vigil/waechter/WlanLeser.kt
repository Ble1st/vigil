package de.ble1st.vigil.waechter

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.UserManager
import android.provider.Settings
import de.ble1st.vigil.kern.waechter.WaechterLeser
import de.ble1st.vigil.kern.waechter.Wlanlage
import de.ble1st.vigil.kern.waechter.Wlanrueckrufe

/**
 * **F-WLAN-Wächter (1.1.0): Leser des Wächters** – nur lesend, **ohne Standortrecht**. Die Verbindungen kommen aus dem
 * Rückruf in `:laufzeit` ([stand], `Wlanwache`: `NetworkCallback` auf `TRANSPORT_WIFI`); dazu frisch gelesen:
 * * „Nur gesicherte WLANs“ **wirksam**: `DevicePolicyManager.getMinimumRequiredWifiSecurityLevel()` ab
 *   `WIFI_SECURITY_PERSONAL` (der Stand am Gerät, egal wer ihn setzte; ob `wifi_min_security` im **Soll** steht, gibt
 *   `:app/Dienste` dem Wächter mit);
 * * „Keine neuen WLANs“ **wirksam**: `UserManager.hasUserRestriction(DISALLOW_ADD_WIFI_CONFIG)`;
 * * `Settings.Global.BOOT_COUNT` (trennt Verbindungen über einen Geräteneustart – ein Network-Handle kann
 *   wiederkehren).
 *
 * **Nicht gelesen** (Teilbericht `docs/changelog-teile/1.1.0-wlan-waechter.md` §2): die gespeicherten Netze –
 * `WifiManager.getConfiguredNetworks()` liefert auch einem Device Owner ohne Standortrecht eine leere Liste
 * (`WifiServiceImpl.getConfiguredNetworks` → `enforceCanAccessScanResults`); Vigil erteilt sich das Recht nie (Plan
 * §4.1, E-112) und erzwingt den Standort nie (E-6) – offene Nutzerentscheidung.
 *
 * Nicht angemeldeter Rückruf ⇒ `verbindungen = null` ⇒ Ausfall des Wächters, nie „kein WLAN“. **I-1 (1.1.1):** die
 * Bereitschaft der Wache ([Wlanrueckrufe.bereit]) geht unverändert in die Lage – vor dem ersten vollständigen
 * Rückruf-Stand wartet der Wächter.
 */
class WlanLeser(
    context: Context,
    private val stand: () -> Wlanrueckrufe,
) : WaechterLeser<Wlanlage> {
    private val app: Context = context.applicationContext

    override fun lesen(): Wlanlage? {
        val r = stand()
        val verbindungen = r.verbindungen ?: return null
        val mindest = runCatching {
            app.getSystemService(DevicePolicyManager::class.java)?.minimumRequiredWifiSecurityLevel
        }.getOrNull()?.let { it >= DevicePolicyManager.WIFI_SECURITY_PERSONAL }
        val sperre = runCatching {
            app.getSystemService(UserManager::class.java)?.hasUserRestriction(UserManager.DISALLOW_ADD_WIFI_CONFIG)
        }.getOrNull()
        return Wlanlage(verbindungen, r.getrennt, mindest, sperre, boot(), r.bereit)
    }

    private fun boot(): Long = runCatching {
        Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1).toLong()
    }.getOrDefault(-1L)
}
