package de.ble1st.vigil.waechter

import android.Manifest
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.os.UserManager
import android.provider.Settings
import de.ble1st.vigil.kern.waechter.WaechterLeser
import de.ble1st.vigil.kern.waechter.Wlankonfiguration
import de.ble1st.vigil.kern.waechter.Wlanlage
import de.ble1st.vigil.kern.waechter.Wlanort
import de.ble1st.vigil.kern.waechter.Wlanortbetrieb
import de.ble1st.vigil.kern.waechter.Wlanrueckrufe
import de.ble1st.vigil.kern.waechter.Wlansicherheit

/**
 * **F-WLAN-Wächter (1.1.0): Leser des Wächters** – nur lesend. Die Verbindungen kommen aus dem Rückruf in `:laufzeit`
 * ([stand], `Wlanwache`: `NetworkCallback` auf `TRANSPORT_WIFI`); dazu frisch gelesen:
 * * „Nur gesicherte WLANs“ **wirksam**: `DevicePolicyManager.getMinimumRequiredWifiSecurityLevel()` ab
 *   `WIFI_SECURITY_PERSONAL` (der Stand am Gerät, egal wer ihn setzte; ob `wifi_min_security` im **Soll** steht, gibt
 *   `:app/Dienste` dem Wächter mit);
 * * „Keine neuen WLANs“ **wirksam**: `UserManager.hasUserRestriction(DISALLOW_ADD_WIFI_CONFIG)`;
 * * `Settings.Global.BOOT_COUNT` (trennt Verbindungen über einen Geräteneustart – ein Network-Handle kann
 *   wiederkehren).
 *
 * **F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026 „optional“, Plan E-113):** [ort] – der Schalter
 * „Netznamen prüfen“ ([gewuenscht], Einstellwert), das **vom Nutzer** erteilte `ACCESS_FINE_LOCATION`
 * (`checkSelfPermission`; Vigil erteilt es sich nie, Plan §4.1, E-112) und die Standortfunktion ([standortAn], der
 * Schalterstand aus `:geraet` – kein Standort, keine Koordinaten; Vigil schaltet sie nie ein, E-6). Nur bei
 * [Wlanortbetrieb.AKTIV]:
 * * bleiben Netzname und `networkId` der Verbindungen stehen (sonst entfernt der Leser sie – „wie bis 1.1.10“, auch
 *   wenn der Schalter bei bestehender Verbindung ausgeschaltet wurde);
 * * liest er die gespeicherten WLANs (`WifiManager.getConfiguredNetworks()`, **ereignisgesteuert** – nur in einem
 *   Wächterlauf: WLAN-Rückruf, Dienststart, 6 h; kein Abfragen im Takt, kein `startScan`). Android gibt sie ohne
 *   „Standort im Hintergrund“ nur heraus, solange Vigil im Vordergrund ist, und liefert sonst **still eine leere
 *   Liste** (`WifiServiceImpl.getConfiguredNetworks` → `enforceCanAccessScanResults`, App-Op `FINE_LOCATION` im Modus
 *   „Vordergrund“) – eine leere Liste gilt darum als „nicht lesbar“, nie als „alle vergessen“.
 *
 * Nicht angemeldeter Rückruf ⇒ `verbindungen = null` ⇒ Ausfall des Wächters, nie „kein WLAN“. **I-1 (1.1.1):** die
 * Bereitschaft der Wache ([Wlanrueckrufe.bereit]) geht unverändert in die Lage – vor dem ersten vollständigen
 * Rückruf-Stand wartet der Wächter.
 *
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026, Plan E-114):** dazu der Schalter „Auch im Hintergrund
 * prüfen“ ([hintergrundGewuenscht]) und das **vom Nutzer** erteilte `ACCESS_BACKGROUND_LOCATION` („Immer zulassen“,
 * `checkSelfPermission` – Vigil erteilt es sich nie). Mit dem Recht steht der App-Op `FINE_LOCATION` auf „erlaubt“
 * (`PermissionPolicyService.addPermissionAppOp`: Vordergrund-Recht mit erteiltem Hintergrund-Recht ⇒ `MODE_ALLOWED`),
 * und `getConfiguredNetworks` liefert die Liste auch im Hintergrund. Ob Vigil sie dann nutzen darf, entscheidet
 * [namenNutzbar] (`Wlanhintergrund.namenNutzbar`: in Vigil aus ⇒ nur, solange eine Vigil-Seite sichtbar ist) – sonst
 * liest der Leser die gespeicherten WLANs nicht (wie 1.1.13 im Hintergrund).
 */
class WlanLeser(
    context: Context,
    private val stand: () -> Wlanrueckrufe,
    private val gewuenscht: () -> Boolean = { false },
    private val standortAn: () -> Boolean? = { null },
    private val hintergrundGewuenscht: () -> Boolean = { false },
    private val namenNutzbar: () -> Boolean = { true },
) : WaechterLeser<Wlanlage> {
    private val app: Context = context.applicationContext

    override fun lesen(): Wlanlage? {
        val r = stand()
        val alle = r.verbindungen ?: return null
        val ort = ort()
        val aktiv = ort.betrieb == Wlanortbetrieb.AKTIV
        val verbindungen = if (aktiv) alle else alle.map { it.ohneOrt() }
        val getrennt = if (aktiv) r.getrennt else r.getrennt.map { it.ohneOrt() }
        val mindest = runCatching {
            app.getSystemService(DevicePolicyManager::class.java)?.minimumRequiredWifiSecurityLevel
        }.getOrNull()?.let { it >= DevicePolicyManager.WIFI_SECURITY_PERSONAL }
        val sperre = runCatching {
            app.getSystemService(UserManager::class.java)?.hasUserRestriction(UserManager.DISALLOW_ADD_WIFI_CONFIG)
        }.getOrNull()
        return Wlanlage(verbindungen, getrennt, mindest, sperre, boot(), r.bereit, ort)
    }

    /**
     * F-WLAN-Standortrecht (1.1.11): Schalter, Recht und Standortfunktion; die gespeicherten WLANs nur bei
     * [Wlanortbetrieb.AKTIV] (sonst wird nichts gelesen).
     */
    fun ort(): Wlanort {
        val basis = Wlanort(
            gewuenscht = runCatching { gewuenscht() }.getOrDefault(false),
            recht = genauErteilt(app),
            standortAn = runCatching { standortAn() }.getOrNull(),
            hintergrundGewuenscht = runCatching { hintergrundGewuenscht() }.getOrDefault(false),
            hintergrundRecht = hintergrundErteilt(app),
        )
        // 1.1.14: gespeicherte WLANs nur, wenn Vigil Namen jetzt nutzen darf (in Vigil „nur Vordergrund“ bei erteiltem
        // „Immer zulassen“: nur, solange eine Vigil-Seite sichtbar ist).
        val lesen = basis.betrieb == Wlanortbetrieb.AKTIV && runCatching { namenNutzbar() }.getOrDefault(false)
        return if (lesen) basis.copy(konfigurationen = gespeicherte()) else basis
    }

    /**
     * Die gespeicherten WLANs je `networkId`; `null` = nicht lesbar (Recht fehlt, Ausnahme, leere Liste – im
     * Hintergrund gibt Android still keine heraus). `MissingPermission` nur hier: das Recht ist unmittelbar davor
     * geprüft.
     */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION") // getConfiguredNetworks: für Device Owner weiter der einzige Weg (Teilbericht 1.1.0 §2.2)
    private fun gespeicherte(): List<Wlankonfiguration>? {
        if (app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val liste = runCatching { app.getSystemService(WifiManager::class.java)?.configuredNetworks }.getOrNull()
        return liste?.let(::zusammenfassen)?.takeIf { it.isNotEmpty() }
    }

    private fun boot(): Long = runCatching {
        Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1).toLong()
    }.getOrDefault(-1L)

    companion object {
        /** `ACCESS_FINE_LOCATION` erteilt (nur der Nutzer erteilt es); `null` = nicht lesbar. */
        fun genauErteilt(app: Context): Boolean? = runCatching {
            app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }.getOrNull()

        /**
         * F-WLAN-Hintergrund (1.1.14): `ACCESS_BACKGROUND_LOCATION` erteilt („Immer zulassen“ – nur der Nutzer erteilt
         * es auf der Einstellungsseite von Android); `null` = nicht lesbar.
         */
        fun hintergrundErteilt(app: Context): Boolean? = runCatching {
            app.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }.getOrNull()

        /**
         * Android liefert je Sicherheitsart einer Konfiguration einen Eintrag (WPA2 + WPA3 durch das Auto-Upgrade,
         * offen + OWE); hier wieder **eine** [Wlankonfiguration] je `networkId`. Der Netzname bleibt im Speicher – der
         * Kern macht daraus den Prüfwert.
         */
        @Suppress("DEPRECATION") // WifiConfiguration-Felder: Lesen der von Android gelieferten Konfigurationen
        fun zusammenfassen(liste: List<WifiConfiguration>): List<Wlankonfiguration> =
            liste.groupBy { it.networkId }.map { (id, eintraege) ->
                Wlankonfiguration(
                    netzId = id,
                    ssid = eintraege.firstNotNullOfOrNull { it.SSID },
                    sicherheiten = eintraege.map(::sicherheit).toSet(),
                    festeMac = eintraege.mapNotNull(::festeMac).takeIf { it.isNotEmpty() }?.any { it },
                )
            }

        /**
         * Sicherheitsart eines (einzelnen) Eintrags aus seinen Schlüsselverwaltungen (`allowedKeyManagement`, gesetzt
         * aus den `SecurityParams` des Eintrags): WEP ist „keine Schlüsselverwaltung“ mit geteilter Anmeldung bzw.
         * WEP-Schlüssel (maskiert), sonst offen.
         */
        @Suppress("DEPRECATION", "CyclomaticComplexMethod") // je Schlüsselverwaltung eine Zeile
        fun sicherheit(c: WifiConfiguration): Wlansicherheit {
            val k = c.allowedKeyManagement
            val wep = c.allowedAuthAlgorithms.get(WifiConfiguration.AuthAlgorithm.SHARED) ||
                c.wepKeys?.any { !it.isNullOrEmpty() } == true
            return when {
                c.isPasspoint || k.get(WifiConfiguration.KeyMgmt.OSEN) -> Wlansicherheit.PASSPOINT
                k.get(WifiConfiguration.KeyMgmt.SUITE_B_192) -> Wlansicherheit.EAP_192
                k.get(WifiConfiguration.KeyMgmt.WPA_EAP) || k.get(WifiConfiguration.KeyMgmt.IEEE8021X) ->
                    Wlansicherheit.EAP
                k.get(WifiConfiguration.KeyMgmt.SAE) -> Wlansicherheit.SAE
                k.get(WifiConfiguration.KeyMgmt.WPA_PSK) -> Wlansicherheit.PSK
                k.get(WifiConfiguration.KeyMgmt.WAPI_PSK) -> Wlansicherheit.WAPI_PSK
                k.get(WifiConfiguration.KeyMgmt.WAPI_CERT) -> Wlansicherheit.WAPI_CERT
                k.get(WifiConfiguration.KeyMgmt.DPP) -> Wlansicherheit.DPP
                k.get(WifiConfiguration.KeyMgmt.OWE) -> Wlansicherheit.OWE
                (k.get(WifiConfiguration.KeyMgmt.NONE) || k.isEmpty) && wep -> Wlansicherheit.WEP
                k.get(WifiConfiguration.KeyMgmt.NONE) || k.isEmpty -> Wlansicherheit.OFFEN
                else -> Wlansicherheit.UNBEKANNT
            }
        }

        /** Feste Geräte-MAC (`RANDOMIZATION_NONE`); `null` = nicht lesbar. */
        private fun festeMac(c: WifiConfiguration): Boolean? =
            runCatching { c.macRandomizationSetting == WifiConfiguration.RANDOMIZATION_NONE }.getOrNull()
    }
}
