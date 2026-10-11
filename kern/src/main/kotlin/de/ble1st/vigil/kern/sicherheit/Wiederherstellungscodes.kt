package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.kern.ports.Pfeffer
import de.ble1st.vigil.kern.ports.Zufall

/**
 * Die gespeicherten Codes: [ANZAHL] Plätze, ein verbrauchter Platz ist `null`.
 *
 * @property uebrig Zahl nutzbarer Codes – Grundlage von `Fakten.codesUebrig` (L1-Trio, L2 Ausstiege).
 */
class Codesatz(val plaetze: List<PinHash?>) {
    init {
        require(plaetze.size == Wiederherstellungscodes.ANZAHL) { "Codesatz braucht genau fünf Plätze" }
    }

    val uebrig: Int get() = plaetze.count { it != null }

    override fun toString(): String = "Codesatz(übrig=$uebrig)"
}

/**
 * Ergebnis einer Code-Eingabe; bei [Pinpruefung.PASST] ist [satz] der neue Satz ohne den verbrauchten Code
 * (erst speichern, dann freigeben – Warden „Einmaligkeit: erst löschen, dann freigeben“).
 *
 * @property platz verbrauchter Platz (0-basiert) oder −1.
 */
class Codepruefung(val ergebnis: Pinpruefung, val satz: Codesatz, val platz: Int = -1)

/**
 * Wiederherstellungscodes (Warden `security/RecoveryCodes.kt`, Plan §4.5): [ANZAHL] Codes `XXXX-XXXX` aus
 * [ALPHABET] (32 Zeichen ohne 0/O/1/I, 40 Bit je Code), gespeichert nur als [PinHash] mit Pfeffer, jeder genau
 * einmal verwendbar. Eine Eingabe wird gegen **alle** Plätze gerechnet (leere mit Blindwert) und zeitkonstant
 * verglichen – die Laufzeit verrät weder den Treffer noch die Zahl übriger Codes. Fehlversuche zählt dieselbe
 * [PinBremse] wie bei der PIN.
 */
object Wiederherstellungscodes {
    const val ANZAHL: Int = 5
    const val ALPHABET: String = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val GRUPPE = 4
    private const val LAENGE = GRUPPE * 2
    private const val MASKE = 0x1F // 32 Zeichen: jedes Byte gleichverteilt auf das Alphabet
    private val BLINDSALZ = ByteArray(PinVerfahren.SALZ_BYTES)

    /** [ANZAHL] verschiedene Codes im Anzeigeformat. */
    fun erzeugen(zufall: Zufall): List<String> {
        val codes = LinkedHashSet<String>()
        while (codes.size < ANZAHL) {
            val roh = zufall.bytes(LAENGE)
            val text = String(CharArray(LAENGE) { ALPHABET[roh[it].toInt() and MASKE] })
            roh.fill(0)
            codes += text.substring(0, GRUPPE) + "-" + text.substring(GRUPPE)
        }
        return codes.toList()
    }

    /** Großschreibung, ohne Bindestriche und Leerraum; neue Kopie, [eingabe] bleibt unverändert. */
    fun normalisieren(eingabe: CharArray): CharArray =
        eingabe.filter { it != '-' && !it.isWhitespace() }.map { it.uppercaseChar() }.toCharArray()

    fun wohlgeformt(normalisiert: CharArray): Boolean =
        normalisiert.size == LAENGE && normalisiert.all { it in ALPHABET }

    /** Hashes zu frisch erzeugten Codes; `null`, wenn der Pfeffer fehlt (dann alte Codes behalten). */
    fun hashen(
        codes: List<String>,
        zufall: Zufall,
        pfeffer: Pfeffer,
        iterationen: Int = PinVerfahren.ITERATIONEN,
    ): Codesatz? {
        require(codes.size == ANZAHL) { "genau $ANZAHL Codes" }
        val hashes = codes.map { c ->
            val n = normalisieren(c.toCharArray())
            try {
                PinVerfahren.erzeugen(n, zufall, pfeffer, iterationen)
            } finally {
                n.fill('\u0000')
            }
        }
        return if (hashes.all { it != null }) Codesatz(hashes) else null
    }

    /**
     * Prüft [eingabe] (wird in jedem Fall überschrieben). Falsches Format ⇒ [Pinpruefung.PASST_NICHT] ohne
     * Rechnen (Tippfehler sind kein Geheimnis); sonst alle Plätze, der erste Treffer wird verbraucht.
     */
    fun pruefen(eingabe: CharArray, satz: Codesatz, pfeffer: Pfeffer): Codepruefung {
        val n = try {
            normalisieren(eingabe)
        } finally {
            eingabe.fill('\u0000')
        }
        try {
            if (!wohlgeformt(n)) return Codepruefung(Pinpruefung.PASST_NICHT, satz)
            // Zeitkonstant (Bugfind M7): leere Plätze rechnen mit der höchsten Iterationszahl belegter Plätze –
            // sonst verrät die Laufzeit eines Fehlversuchs die Zahl übriger Codes.
            val blind = satz.plaetze.mapNotNull { it?.iterationen }.maxOrNull() ?: PinVerfahren.ITERATIONEN
            var treffer = -1
            var unpruefbar = false
            satz.plaetze.forEachIndexed { i, h ->
                if (h == null) {
                    PinVerfahren.pbkdf2(n, BLINDSALZ, blind).fill(0)
                } else {
                    when (PinVerfahren.pruefen(n, h, pfeffer)) {
                        Pinpruefung.PASST -> if (treffer < 0) treffer = i
                        Pinpruefung.NICHT_PRUEFBAR -> unpruefbar = true
                        Pinpruefung.PASST_NICHT -> Unit
                    }
                }
            }
            return when {
                treffer >= 0 -> Codepruefung(
                    Pinpruefung.PASST,
                    Codesatz(satz.plaetze.mapIndexed { i, h -> if (i == treffer) null else h }),
                    treffer,
                )
                unpruefbar -> Codepruefung(Pinpruefung.NICHT_PRUEFBAR, satz)
                else -> Codepruefung(Pinpruefung.PASST_NICHT, satz)
            }
        } finally {
            n.fill('\u0000')
        }
    }
}
