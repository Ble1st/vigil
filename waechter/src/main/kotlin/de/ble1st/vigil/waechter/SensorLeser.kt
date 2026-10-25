package de.ble1st.vigil.waechter

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.media.AudioManager
import android.os.PowerManager
import android.os.UserManager
import android.provider.Settings
import android.telecom.TelecomManager
import de.ble1st.vigil.kern.waechter.Sensorlage
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **F-Kamera/Mikrofon bei Sperre (1.1.0): Leser des Wächters** – nur lesend. Die Belegung von Kamera und Mikrofon
 * kommt aus den Rückrufen in `:laufzeit` ([stand], `Sensorwache`: `CameraManager.AvailabilityCallback`,
 * `AudioManager.AudioRecordingCallback`); dazu frisch gelesen:
 * * gesperrt: `KeyguardManager.isDeviceLocked` (sichere Sperre; Smart Lock zählt als offen);
 * * Bildschirm aus: `!PowerManager.isInteractive`;
 * * Anruf: `TelecomManager.isInCall` – auch selbstverwaltete VoIP-Anrufe mit eigenem `ConnectionService` (Recht
 *   `READ_PHONE_STATE`, seit F-Rufumleitung selbst gewährt). Bewusst **nicht** der Audio-Modus: den kann jede App
 *   setzen.
 *   Auch `isInCall` lässt sich mit einem eigenen ConnectionService vortäuschen (Grenze, siehe Detailseite);
 * * Mikrofon stumm: die Restriktion `no_unmute_microphone` (`UserManager.hasUserRestriction` – der wirksame Stand, egal
 *   wer sie setzte; die Zugabe „Mikrofon bei Sperre“ der Diebstahl-Sperre setzt genau sie) oder
 *   `AudioManager.isMicrophoneMute` (System stumm). So zählt eine gescheiterte Stummschaltung nie als „stumm“;
 * * `Settings.Global.BOOT_COUNT` (trennt Sitzungen über einen Geräteneustart).
 *
 * Nicht angemeldete Rückrufe ⇒ Belegung `null` ⇒ Ausfall des Wächters, nie „frei“.
 */
class SensorLeser(
    context: Context,
    private val stand: (gesperrt: Boolean?, bildschirmAus: Boolean?) -> Sensorlage?,
) : WaechterLeser<Sensorlage> {
    private val app: Context = context.applicationContext

    override fun lesen(): Sensorlage? {
        val gesperrt = runCatching { app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked }.getOrNull()
        val aus = runCatching { app.getSystemService(PowerManager::class.java)?.isInteractive }.getOrNull()?.not()
        val l = stand(gesperrt, aus) ?: return null
        return l.copy(anruf = anruf(), mikrofonStumm = stumm(), boot = boot())
    }

    /** `TelecomManager.isInCall` (verlangt `READ_PHONE_STATE`, selbst gewährt); `null` = nicht lesbar. */
    @SuppressLint("MissingPermission") // READ_PHONE_STATE gewährt sich Vigil als Device Owner selbst
    private fun anruf(): Boolean? = runCatching {
        app.getSystemService(TelecomManager::class.java)?.isInCall
    }.getOrNull()

    private fun stumm(): Boolean? {
        val restriktion = runCatching {
            app.getSystemService(UserManager::class.java)?.hasUserRestriction(UserManager.DISALLOW_UNMUTE_MICROPHONE)
        }.getOrNull()
        val system = runCatching { app.getSystemService(AudioManager::class.java)?.isMicrophoneMute }.getOrNull()
        return when {
            restriktion == true || system == true -> true
            restriktion == null && system == null -> null
            else -> false
        }
    }

    private fun boot(): Long = runCatching {
        Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1).toLong()
    }.getOrDefault(-1L)
}
