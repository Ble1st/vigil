package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.kern.ports.Pfeffer
import de.ble1st.vigil.kern.ports.Zufall
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Gespeicherter Hash einer PIN oder eines Wiederherstellungscodes (Plan §2.7 „Sicherheit“, E-3):
 * `Wert = HMAC_Pfeffer(PBKDF2-HMAC-SHA256(Geheimnis, Salz, Iterationen))`, Format
 * `v1|<Iterationen>|<Salz Base64>|<Wert Base64>` (wie Warden Schema v3, `security/PinManager.kt` `PinHashing`;
 * Vigil beginnt bei v1 und kennt keine ungepfefferten Altformate).
 *
 * Die Iterationszahl steht im Eintrag: Eine spätere Anhebung von [PinVerfahren.ITERATIONEN] macht bestehende
 * Hashes nicht ungültig – sie werden nach der nächsten richtigen Eingabe neu berechnet ([PinVerfahren.anheben]).
 * [toString] verrät nichts (Plan §6.4 Regel 10); kein `data class`.
 */
class PinHash internal constructor(val iterationen: Int, private val salz: ByteArray, private val wert: ByteArray) {
    internal fun salz(): ByteArray = salz.copyOf()

    internal fun passt(kandidat: ByteArray): Boolean = MessageDigest.isEqual(kandidat, wert)

    fun kodieren(): String = listOf(KENNUNG, iterationen.toString(), b64(salz), b64(wert)).joinToString(TRENNER)

    override fun toString(): String = "PinHash(…)"

    companion object {
        private const val KENNUNG = "v1"
        private const val TRENNER = "|"
        private const val TEILE = 4
        private const val SALZ_TEIL = 2
        private const val WERT_TEIL = 3

        /** `null` bei jedem Formfehler – der Aufrufer behandelt das als beschädigten Speicher. */
        fun lesen(text: String): PinHash? {
            val t = text.split(TRENNER)
            val iter = t.getOrNull(1)?.toIntOrNull()?.takeIf { it in PinVerfahren.ITERATIONEN_BEREICH }
            val form = t.size == TEILE && t[0] == KENNUNG
            val salz = if (form) dekodiert(t[SALZ_TEIL], PinVerfahren.SALZ_BYTES) else null
            val wert = if (form) dekodiert(t[WERT_TEIL], PinVerfahren.WERT_BYTES) else null
            return if (iter != null && salz != null && wert != null) PinHash(iter, salz, wert) else null
        }

        private fun dekodiert(text: String, laenge: Int): ByteArray? =
            runCatching { Base64.getDecoder().decode(text) }.getOrNull()?.takeIf { it.size == laenge }

        private fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
    }
}

/** Ergebnis einer Prüfung. [NICHT_PRUEFBAR] (Pfeffer fehlt) ist kein Fehlversuch (Warden `UNAVAILABLE`). */
enum class Pinpruefung { PASST, PASST_NICHT, NICHT_PRUEFBAR }

/**
 * PBKDF2-HMAC-SHA256 mit Keystore-Pfeffer (Plan §2.7). **Iterationen nach OWASP angehoben** (V-01,
 * 09.10.2026): Das OWASP Password Storage Cheat Sheet empfiehlt 600 000 Iterationen für PBKDF2-HMAC-SHA256.
 * Vigil übernahm zunächst 120 000 aus Warden v3 (`PinHashing.PBKDF2_ITERATIONS_V3`); Salz (16 Byte) und Wert
 * (256 Bit) bleiben. Der Pfeffer ist ein nicht exportierbarer Keystore-HMAC – ohne das Gerät lässt sich offline
 * nichts durchprobieren, die Iterationen sind die zweite Linie. Die Laufzeitmessung am Core-M6 (Ziel ≈ 250–400 ms
 * je Prüfung inkl. HMAC; fünf Codes werden je Eingabe geprüft) bleibt ein Folge-Test (Emulatortest) und ist nicht
 * Teil dieser Änderung. Bestehende Hashes mit weniger Iterationen werden nach der nächsten richtigen Eingabe neu
 * berechnet ([anheben]) – ohne neues Format.
 *
 * Geheimnisse kommen als `CharArray`; der Aufrufer überschreibt sie, interne Kopien werden hier überschrieben.
 * Ohne Pfeffer wird nichts gespeichert (fail-closed; Warden fiel auf ungepfeffert zurück).
 */
object PinVerfahren {
    /** OWASP-Empfehlung für PBKDF2-HMAC-SHA256 (V-01); Anhebung ohne Formatwechsel ([anheben]). */
    const val ITERATIONEN: Int = 600_000
    const val SALZ_BYTES: Int = 16
    const val WERT_BYTES: Int = 32
    private const val BITS_JE_BYTE = 8

    /** Plausible Iterationszahlen eines gelesenen Eintrags (wie Warden `MIN/MAX_ITERATIONS`). */
    val ITERATIONEN_BEREICH: IntRange = 1_000..10_000_000

    /** Länge einer neuen PIN: nur Ziffern, 6–16 (Warden: sechs Ziffern für neue PINs). */
    val PIN_LAENGE: IntRange = 6..16

    fun pinZulaessig(pin: CharArray): Boolean = pin.size in PIN_LAENGE && pin.all { it in '0'..'9' }

    /** PBKDF2-HMAC-SHA256; die Kopie in [PBEKeySpec] wird geleert. */
    fun pbkdf2(geheim: CharArray, salz: ByteArray, iterationen: Int): ByteArray {
        val spec = PBEKeySpec(geheim, salz, iterationen, WERT_BYTES * BITS_JE_BYTE)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Neuer Hash mit frischem Salz; `null`, wenn der Pfeffer fehlt (dann nichts speichern). */
    fun erzeugen(geheim: CharArray, zufall: Zufall, pfeffer: Pfeffer, iterationen: Int = ITERATIONEN): PinHash? {
        require(iterationen in ITERATIONEN_BEREICH) { "Iterationen außerhalb des Bereichs" }
        val salz = zufall.bytes(SALZ_BYTES)
        require(salz.size == SALZ_BYTES) { "Zufall lieferte zu wenig Bytes" }
        return wert(geheim, salz, iterationen, pfeffer)?.let { PinHash(iterationen, salz, it) }
    }

    /** Prüft zeitkonstant; ein fehlender Pfeffer ist [Pinpruefung.NICHT_PRUEFBAR]. */
    fun pruefen(geheim: CharArray, h: PinHash, pfeffer: Pfeffer): Pinpruefung {
        val kandidat = wert(geheim, h.salz(), h.iterationen, pfeffer) ?: return Pinpruefung.NICHT_PRUEFBAR
        try {
            return if (h.passt(kandidat)) Pinpruefung.PASST else Pinpruefung.PASST_NICHT
        } finally {
            kandidat.fill(0)
        }
    }

    /** Nach einer richtigen Eingabe: neuer Hash mit den aktuellen Iterationen, falls der alte weniger hat. */
    fun anheben(geheim: CharArray, h: PinHash, zufall: Zufall, pfeffer: Pfeffer): PinHash? =
        if (h.iterationen < ITERATIONEN) erzeugen(geheim, zufall, pfeffer) else null

    private fun wert(geheim: CharArray, salz: ByteArray, iterationen: Int, pfeffer: Pfeffer): ByteArray? {
        val basis = pbkdf2(geheim, salz, iterationen)
        try {
            return runCatching { pfeffer.hmac(basis) }.getOrNull()?.takeIf { it.size == WERT_BYTES }
        } finally {
            basis.fill(0)
        }
    }
}
