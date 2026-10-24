package de.ble1st.vigil.geraet

import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.media.AudioManager
import android.os.UserManager
import android.provider.Settings
import android.telecom.TelecomManager
import de.ble1st.vigil.kern.reaktion.Geraetezustand

/**
 * Gerätezustand für Reaktionen und Wächter-Grundlinien (Port `Geraetezustand`; in M2 genutzt von Neustart-Regel,
 * `Daten`/Flutschutz über [boot] und dem Debug-Knopf; die Wächter folgen in M4). Nur lesend, wirft nicht.
 */
class AndroidGeraetezustand(context: Context, private val z: DpmZugriff) : Geraetezustand {
    private val app: Context = context.applicationContext

    /** Seit dem Start mindestens einmal entsperrt (AFU); unlesbar ⇒ `true` (Neustart-Regel prüft dann weiter). */
    override fun afu(): Boolean = runCatching { app.getSystemService(UserManager::class.java).isUserUnlocked }
        .getOrDefault(true)

    /**
     * Laufender Anruf über `AudioManager.mode` – ohne `READ_PHONE_STATE` (`TelephonyManager.callState` verlangt es ab
     * API 31). `null` = nicht lesbar (zählt wie „ja“). C-05: **Telefonie-Modi** (`IN_CALL`, Klingeln, Screening,
     * Umleitung – auch WLAN-Calling und Notruf) zählen immer; der **VoIP-Modus** `MODE_IN_COMMUNICATION` setzt jede
     * App mit dem normalen Recht `MODIFY_AUDIO_SETTINGS` und zählt nur, wenn Telecom einen Anruf **über das
     * Telefonnetz** bestätigt ([TelecomManager.isInManagedCall]). Ist Telecom nicht lesbar, zählt der VoIP-Modus
     * **nicht** – sonst genügte ein beliebiger Hintergrund-Audioanruf, um den Defensiv-Neustart dauerhaft zu blockieren
     * (die Vorlage `anruf(…)` ist testbar).
     *
     * **F-Rufumleitung (1.1.0):** seit Vigil `READ_PHONE_STATE` hält, wäre `isInCall` lesbar – es zählt auch
     * **selbstverwaltete** VoIP-Anrufe jeder App (Recht `MANAGE_OWN_CALLS` ist normal), eine Schadsoftware könnte damit
     * den Defensiv-Neustart aufschieben. Deshalb `isInManagedCall`: nur Anrufe der Telefon-App/des Netzes; VoIP-Apps
     * zählen wie vor dem Recht nicht.
     */
    override fun anrufAktiv(): Boolean? = runCatching {
        val modus = app.getSystemService(AudioManager::class.java).mode
        anruf(modus) { telecomImGespraech() }
    }.getOrNull()

    /** `TelecomManager.isInManagedCall` (verlangt `READ_PHONE_STATE`); `null` = nicht lesbar. */
    @SuppressLint("MissingPermission")
    private fun telecomImGespraech(): Boolean? =
        runCatching { app.getSystemService(TelecomManager::class.java).isInManagedCall }.getOrNull()

    /**
     * Sperrbildschirm aktiv (`KeyguardManager.isKeyguardLocked`) – Eingang der Automaten #25/#27/#29/#30/#31 (M5);
     * `null` = nicht lesbar (dann wird weder gelockert noch neu gestartet).
     */
    fun gesperrt(): Boolean? = runCatching { app.getSystemService(KeyguardManager::class.java).isKeyguardLocked }
        .getOrNull()

    /** `Settings.Global.BOOT_COUNT`, −1 = unbekannt. */
    override fun boot(): Long = runCatching {
        Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1).toLong()
    }.getOrDefault(-1L)

    /** Anzahl der Konten (`AccountManager`, ohne Berechtigung nur sichtbare); `null` = nicht lesbar. */
    fun konten(): Int? = runCatching { AccountManager.get(app).accounts.size }.getOrNull()

    /** USB-Datenleitung abschaltbar (`usb_data_signaling` wirksam); `null` = nicht lesbar. */
    fun usbAbschaltbar(): Boolean? = runCatching { z.usbAbschaltbar() }.getOrNull()

    /** Device Owner? */
    fun deviceOwner(): Boolean = runCatching { z.istDeviceOwner() }.getOrDefault(false)

    companion object {
        /** Telefonie: immer ein Anruf (Notruf, WLAN-Calling, Klingeln, Screening, Umleitung). */
        private val TELEFONIE_MODI: Set<Int> = setOf(
            AudioManager.MODE_RINGTONE,
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_CALL_SCREENING,
            AudioManager.MODE_CALL_REDIRECT,
        )

        /** VoIP: von jeder App setzbar, daher nur mit Telecom-Bestätigung ein Anruf. */
        private val VOIP_MODI: Set<Int> = setOf(
            AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_COMMUNICATION_REDIRECT,
        )

        /** Ist beim Audio-[modus] ein Anruf aktiv? [telecom] wird nur für VoIP-Modi gefragt (`null` = unlesbar). */
        internal fun anruf(modus: Int, telecom: () -> Boolean?): Boolean = when (modus) {
            in TELEFONIE_MODI -> true
            in VOIP_MODI -> telecom() == true
            else -> false
        }
    }
}
