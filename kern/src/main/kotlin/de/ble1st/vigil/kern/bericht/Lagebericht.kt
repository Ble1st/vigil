package de.ble1st.vigil.kern.bericht

import de.ble1st.vigil.kern.protokoll.Exportformat
import kotlinx.serialization.Serializable

/** Ein Wächter im Lagebericht: Name, letzter Lauf/Erfolg (Wanduhr) und ein offener Ausfall. */
@Serializable
data class Lagewaechter(
    val name: String,
    val letzterLaufWandMs: Long? = null,
    val letzterErfolgWandMs: Long? = null,
    val ausfall: String? = null,
)

/**
 * `lagebericht.json` im signierten Export (M6 Dl. 2, Plan §4.6 „Protokoll + Lagebericht“): Stufe, Soll, Wächter,
 * Gesundheit, Version, Zeit und `BOOT_COUNT`. **Keine Gerätekennungen** – keine Seriennummer, keine MAC-Adresse,
 * keine IMEI, keine Konten (E-7/Plan §6.3).
 */
@Serializable
data class Lagebericht(
    val v: Int = 1,
    val erstelltWandMs: Long,
    val erstelltLaufMs: Long,
    val boot: Long,
    val version: String,
    val versionCode: Long,
    val commit: String,
    val android: Int,
    val deviceOwner: Boolean?,
    val stufe: String?,
    val zusatz: List<String>,
    val sollIds: List<String>,
    val offen: List<String>,
    val waechter: List<Lagewaechter>,
    val kette: String,
    val protokollZeilen: Int?,
    val kioskAktiv: Boolean?,
    val exporte: Int,
) {
    /** Als `lagebericht.json` (eine JSON-Konfiguration für den ganzen Export). */
    fun bytes(): ByteArray =
        Exportformat.json.encodeToString(serializer(), this).toByteArray(Charsets.UTF_8)
}
