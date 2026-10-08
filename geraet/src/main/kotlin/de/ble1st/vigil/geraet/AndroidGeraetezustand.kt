package de.ble1st.vigil.geraet

import android.accounts.AccountManager
import android.app.KeyguardManager
import android.content.Context
import android.media.AudioManager
import android.os.UserManager
import android.provider.Settings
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
     * Laufender Anruf (auch VoIP und Klingeln) über `AudioManager.mode` – ohne `READ_PHONE_STATE`
     * (`TelephonyManager.callState` verlangt es ab API 31). `null` = nicht lesbar (zählt wie „ja“).
     */
    override fun anrufAktiv(): Boolean? = runCatching {
        app.getSystemService(AudioManager::class.java).mode in ANRUF_MODI
    }.getOrNull()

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

    /** Offene eigene Installations-Sessions (Selbstupdate, M7); `null` = nicht lesbar. */
    fun selbstupdateSessions(): Int? = runCatching { app.packageManager.packageInstaller.mySessions.size }.getOrNull()

    /** Device Owner? */
    fun deviceOwner(): Boolean = runCatching { z.istDeviceOwner() }.getOrDefault(false)

    private companion object {
        val ANRUF_MODI: Set<Int> = setOf(
            AudioManager.MODE_RINGTONE,
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_CALL_SCREENING,
            AudioManager.MODE_CALL_REDIRECT,
            AudioManager.MODE_COMMUNICATION_REDIRECT,
        )
    }
}
