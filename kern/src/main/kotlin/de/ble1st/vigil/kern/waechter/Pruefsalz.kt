package de.ble1st.vigil.kern.waechter

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Der **gerätelokale Schlüssel** der Prüfwerte (B-02): Ein Prüfwert ist ein HMAC-SHA256 (gekürzt auf 16 Hex-Zeichen)
 * unter einem zufälligen Schlüssel, der nur auf dem Gerät liegt (nicht im Backup, nie im Export, nie im Protokoll).
 * Ohne ihn war der Prüfwert ein ungesalzener SHA-256 über niedrig-entropischen Text (Name, Telefonnummer) und per
 * Wörterbuch umkehrbar – und stand im Export, der das Gerät verlässt.
 *
 * **Verdrahtung:** `:app/Dienste` lädt (bzw. erzeugt) den Schlüssel beim Bau der Dienste und ruft [setzen]. Solange
 * keiner gesetzt ist (Tests, Datei unlesbar), gilt das Altformat ([ungesalzen]) – fail-soft: ein Protokolleintrag
 * ohne Salz ist besser als ein Wächter ohne Vergleichswert. **Migration:** Grundlinien im Altformat werden von den
 * Wächtern beim Vergleich aus den aktuellen Klartextwerten neu berechnet ([Kennungen.migriert], [Konten.vergleichen]),
 * damit der Umstieg kein Fehl-Ereignis erzeugt.
 */
object Pruefsalz {
    /** Länge des erzeugten Schlüssels in Bytes. */
    const val SCHLUESSEL_BYTES: Int = 32

    private const val MINDEST_BYTES = 16
    private const val ZEICHEN = 16

    @Volatile
    private var schluessel: ByteArray? = null

    /** Setzt den Schlüssel dieses Prozesses; `null` = zurück zum Altformat (Tests). */
    fun festlegen(neu: ByteArray?) {
        require(neu == null || neu.size >= MINDEST_BYTES) { "Prüfsalz zu kurz" }
        schluessel = neu?.copyOf()
    }

    /** Ist ein Schlüssel gesetzt (gesalzenes Format aktiv)? */
    fun aktiv(): Boolean = schluessel != null

    /** Der Prüfwert im aktuellen Format: HMAC mit Schlüssel, sonst [ungesalzen]. */
    internal fun pruefwert(text: String): String {
        val k = schluessel ?: return ungesalzen(text)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(k, "HmacSHA256"))
        return hex(mac.doFinal(text.toByteArray(Charsets.UTF_8)))
    }

    /** Das Altformat (vor B-02): SHA-256 ohne Salz, 16 Hex-Zeichen – nur für die Migration alter Grundlinien. */
    internal fun ungesalzen(text: String): String =
        hex(MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)))

    private fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }.take(ZEICHEN)
}
