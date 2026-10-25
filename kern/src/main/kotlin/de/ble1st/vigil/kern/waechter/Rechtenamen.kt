package de.ble1st.vigil.kern.waechter

/**
 * **K-1 (Feature-Test 3, 1.1.3): lesbare Namen der gefährlichen Rechte** für Kern-Texte („Rechte entzogen: … (Kamera,
 * Benachrichtigungen, Mikrofon)“ statt „(CAMERA, POST_NOTIFICATIONS, RECORD_AUDIO)“). Eigene Texte statt
 * `PermissionInfo.loadLabel`: der System-Text käme in der **System**sprache (nicht in Vigils App-Sprache), wäre je
 * Hersteller anders und ließe sich in `:kern` nicht prüfen; ein neues Recht braucht es dafür nicht. Die Namen folgen
 * den Bezeichnungen der Android-Einstellungen (Berechtigungen der App); die Oberfläche übersetzt jeden über eine eigene
 * Ressource (`Rechtetexte`, deutsch wörtlich dieser Name). Ein Recht späterer Android-Versionen ohne Eintrag bleibt
 * beim Kurznamen (`AppBewerter.kurz`) – lieber die Kennung als ein falscher Name. Die Kennung selbst steht weiter im
 * Meldungsdetail der App-Prüfung („neu angefordert: CAMERA“) und in den Vorgangszeilen des Protokolls.
 */
object Rechtenamen {
    /** Kurzname (`CAMERA`) → deutscher Name. Kein Name enthält „, “ (Listentrenner) oder Klammern. */
    val NAMEN: Map<String, String> = mapOf(
        "READ_CALENDAR" to "Kalender lesen",
        "WRITE_CALENDAR" to "Kalender ändern",
        "READ_CALL_LOG" to "Anrufliste lesen",
        "WRITE_CALL_LOG" to "Anrufliste ändern",
        "PROCESS_OUTGOING_CALLS" to "Ausgehende Anrufe umleiten",
        "CAMERA" to "Kamera",
        "READ_CONTACTS" to "Kontakte lesen",
        "WRITE_CONTACTS" to "Kontakte ändern",
        "GET_ACCOUNTS" to "Konten auf dem Gerät finden",
        "ACCESS_FINE_LOCATION" to "Genauer Standort",
        "ACCESS_COARSE_LOCATION" to "Ungefährer Standort",
        "ACCESS_BACKGROUND_LOCATION" to "Standort im Hintergrund",
        "RECORD_AUDIO" to "Mikrofon",
        "READ_PHONE_STATE" to "Telefonstatus lesen",
        "READ_PHONE_NUMBERS" to "Telefonnummern lesen",
        "CALL_PHONE" to "Anrufe tätigen",
        "ANSWER_PHONE_CALLS" to "Anrufe annehmen",
        "ADD_VOICEMAIL" to "Mailbox-Nachrichten hinzufügen",
        "USE_SIP" to "SIP-Anrufe",
        "ACCEPT_HANDOVER" to "Anruf aus einer anderen App fortsetzen",
        "BODY_SENSORS" to "Körpersensoren",
        "BODY_SENSORS_BACKGROUND" to "Körpersensoren im Hintergrund",
        "ACTIVITY_RECOGNITION" to "Körperliche Aktivität",
        "SEND_SMS" to "SMS senden",
        "RECEIVE_SMS" to "SMS empfangen",
        "READ_SMS" to "SMS lesen",
        "RECEIVE_WAP_PUSH" to "WAP-Push empfangen",
        "RECEIVE_MMS" to "MMS empfangen",
        "READ_EXTERNAL_STORAGE" to "Speicher lesen",
        "WRITE_EXTERNAL_STORAGE" to "Speicher ändern",
        "ACCESS_MEDIA_LOCATION" to "Standort in Medien",
        "READ_MEDIA_IMAGES" to "Fotos",
        "READ_MEDIA_VIDEO" to "Videos",
        "READ_MEDIA_AUDIO" to "Musik und Audio",
        "READ_MEDIA_VISUAL_USER_SELECTED" to "Ausgewählte Fotos und Videos",
        "BLUETOOTH_SCAN" to "Bluetooth-Geräte suchen",
        "BLUETOOTH_CONNECT" to "Mit Bluetooth-Geräten verbinden",
        "BLUETOOTH_ADVERTISE" to "Für Bluetooth-Geräte sichtbar sein",
        "UWB_RANGING" to "UWB-Abstandsmessung",
        "NEARBY_WIFI_DEVICES" to "WLAN-Geräte in der Nähe",
        "POST_NOTIFICATIONS" to "Benachrichtigungen",
    )

    /** Der Name eines Rechts (`android.permission.CAMERA` oder `CAMERA`); unbekannt ⇒ der Kurzname. */
    fun von(recht: String): String = AppBewerter.kurz(recht).let { NAMEN[it] ?: it }
}
