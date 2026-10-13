package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.ports.Zufall
import kotlinx.serialization.Serializable
import java.io.File

/**
 * `zustand/pruefsalz.json`: der **gerätelokale Schlüssel der Prüfwerte** (B-02, HMAC statt ungesalzenem SHA-256; die
 * Verwendung steht in `:kern` `Pruefsalz`). Zufällig, einmal erzeugt, nur in diesem Verzeichnis (intern, nicht im
 * Backup, nie im Export oder Protokoll). Er ist kein Geheimnis gegenüber einem Angreifer mit Zugriff auf den Prozess –
 * er verhindert, dass ein **exportiertes** Protokoll per Wörterbuch auf Namen und Telefonnummern zurückgerechnet wird.
 *
 * Fehlt die Datei, wird ein Schlüssel erzeugt; eine **unlesbare** Datei wird nie überschrieben (das würde alle
 * Grundlinien-Prüfwerte entwerten): [laden] liefert dann `null` und es gilt das Altformat.
 */
class Pruefsalzspeicher(datei: File, private val zufall: Zufall) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    /** Der Schlüssel oder `null` (Datei unlesbar oder nicht schreibbar). Erzeugt ihn beim ersten Gebrauch. */
    @Synchronized
    fun laden(): ByteArray? {
        val vorhanden = runCatching { speicher.lesen() }
        val form = vorhanden.getOrNull()
        return when {
            vorhanden.isFailure -> null
            form != null -> hexZuBytes(form.schluessel)?.takeIf { it.size >= MINDEST }
            else -> erzeugen()
        }
    }

    private fun erzeugen(): ByteArray? {
        val neu = zufall.bytes(BYTES)
        return neu.takeIf { speicher.schreiben(Form(bytesZuHex(neu))).isSuccess }
    }

    @Serializable
    internal data class Form(val schluessel: String)

    private fun bytesZuHex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

    private fun hexZuBytes(h: String): ByteArray? =
        if (h.length % 2 != 0 || !h.all { it in '0'..'9' || it in 'a'..'f' }) {
            null
        } else {
            ByteArray(h.length / 2) { h.substring(it * 2, it * 2 + 2).toInt(HEX).toByte() }
        }

    private companion object {
        const val BYTES = 32
        const val MINDEST = 16
        const val HEX = 16
    }
}
