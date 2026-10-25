package de.ble1st.vigil.ui.gemeinsam

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.kern.waechter.AppBewerter
import de.ble1st.vigil.ui.R

/**
 * **K-1 (Feature-Test 3, 1.1.3): Ressourcen der Rechtenamen** (`kern/waechter/Rechtenamen`): je Kurzname eines
 * gefährlichen Rechts die Ressource `rn_*` (deutsch wörtlich der Kern-Name, englisch wie in den Android-Einstellungen).
 * [Kernuebersetzung] übersetzt so „Rechte entzogen: … (Kamera, Mikrofon)“; `FeatureTestDreiTest` sichert, dass jeder
 * Kern-Name eine Ressource hat.
 */
object Rechtetexte {
    /** Ressource des Rechts [kurz] (`CAMERA`); `null` = kein Eintrag in `Rechtenamen`. */
    @Suppress("CyclomaticComplexMethod", "LongMethod") // eine Zeile je Recht
    fun res(kurz: String): Int? = when (kurz) {
        "READ_CALENDAR" -> R.string.rn_read_calendar
        "WRITE_CALENDAR" -> R.string.rn_write_calendar
        "READ_CALL_LOG" -> R.string.rn_read_call_log
        "WRITE_CALL_LOG" -> R.string.rn_write_call_log
        "PROCESS_OUTGOING_CALLS" -> R.string.rn_process_outgoing_calls
        "CAMERA" -> R.string.rn_camera
        "READ_CONTACTS" -> R.string.rn_read_contacts
        "WRITE_CONTACTS" -> R.string.rn_write_contacts
        "GET_ACCOUNTS" -> R.string.rn_get_accounts
        "ACCESS_FINE_LOCATION" -> R.string.rn_access_fine_location
        "ACCESS_COARSE_LOCATION" -> R.string.rn_access_coarse_location
        "ACCESS_BACKGROUND_LOCATION" -> R.string.rn_access_background_location
        "RECORD_AUDIO" -> R.string.rn_record_audio
        "READ_PHONE_STATE" -> R.string.rn_read_phone_state
        "READ_PHONE_NUMBERS" -> R.string.rn_read_phone_numbers
        "CALL_PHONE" -> R.string.rn_call_phone
        "ANSWER_PHONE_CALLS" -> R.string.rn_answer_phone_calls
        "ADD_VOICEMAIL" -> R.string.rn_add_voicemail
        "USE_SIP" -> R.string.rn_use_sip
        "ACCEPT_HANDOVER" -> R.string.rn_accept_handover
        "BODY_SENSORS" -> R.string.rn_body_sensors
        "BODY_SENSORS_BACKGROUND" -> R.string.rn_body_sensors_background
        "ACTIVITY_RECOGNITION" -> R.string.rn_activity_recognition
        "SEND_SMS" -> R.string.rn_send_sms
        "RECEIVE_SMS" -> R.string.rn_receive_sms
        "READ_SMS" -> R.string.rn_read_sms
        "RECEIVE_WAP_PUSH" -> R.string.rn_receive_wap_push
        "RECEIVE_MMS" -> R.string.rn_receive_mms
        "READ_EXTERNAL_STORAGE" -> R.string.rn_read_external_storage
        "WRITE_EXTERNAL_STORAGE" -> R.string.rn_write_external_storage
        "ACCESS_MEDIA_LOCATION" -> R.string.rn_access_media_location
        "READ_MEDIA_IMAGES" -> R.string.rn_read_media_images
        "READ_MEDIA_VIDEO" -> R.string.rn_read_media_video
        "READ_MEDIA_AUDIO" -> R.string.rn_read_media_audio
        "READ_MEDIA_VISUAL_USER_SELECTED" -> R.string.rn_read_media_visual_user_selected
        "BLUETOOTH_SCAN" -> R.string.rn_bluetooth_scan
        "BLUETOOTH_CONNECT" -> R.string.rn_bluetooth_connect
        "BLUETOOTH_ADVERTISE" -> R.string.rn_bluetooth_advertise
        "UWB_RANGING" -> R.string.rn_uwb_ranging
        "NEARBY_WIFI_DEVICES" -> R.string.rn_nearby_wifi_devices
        "POST_NOTIFICATIONS" -> R.string.rn_post_notifications
        else -> null
    }

    /** Der Name des Rechts [recht] (`android.permission.CAMERA`) in der Oberflächen-Sprache; unbekannt ⇒ Kurzname. */
    @Composable
    fun name(recht: String): String = AppBewerter.kurz(recht).let { k -> res(k)?.let { stringResource(it) } ?: k }
}
