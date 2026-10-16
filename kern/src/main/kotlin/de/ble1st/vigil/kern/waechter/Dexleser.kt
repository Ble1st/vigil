package de.ble1st.vigil.kern.waechter

/**
 * Port: ein **Bytestrom** (eine `classes*.dex` aus der APK, geöffnet in `:waechter`). Wie `InputStream.read`:
 * liest höchstens [anzahl] Bytes nach [ziel] ab [von] und gibt die Zahl zurück, `-1` = Ende. Darf werfen (Abbruch).
 */
fun interface Bytequelle {
    fun lesen(ziel: ByteArray, von: Int, anzahl: Int): Int
}

/** Die DEX-Datei ist kaputt, abgeschnitten oder kein DEX ([grund] ohne Inhalt der Datei). */
class Dexfehler(val grund: String) : RuntimeException(grund)

/**
 * **DEX-Typtabelle lesen – nur so weit wie nötig** (Tracker-Scan, 16.10.2026; rein, ohne Android). Gelesen werden der
 * Kopf, die Tabellen `string_ids` und `type_ids` und genau die Zeichenketten, auf die ein Typ zeigt (Typ-Deskriptoren
 * wie `Lcom/appsflyer/AppsFlyerLib;`). **Keine** Dekompilierung, kein Code, keine Methoden – ein Präfixvergleich auf
 * Klassennamen braucht nicht mehr.
 *
 * Warum als Strom und nicht als Bytefeld: eine `classes.dex` ist bis zu einige zehn MB groß; der Leser hält nur die
 * beiden Index-Tabellen (höchstens 4 Byte je Zeichenkette) und überspringt den Rest. Er liest **nur vorwärts** (eine
 * Zip-Eintragung lässt sich nicht zurückspulen): Zeichenketten-Daten liegen im Datenbereich hinter den Tabellen, in
 * aufsteigender Reihenfolge abgearbeitet.
 *
 * Format (Dalvik Executable, `dex\n03x\0`, Little Endian): `header_size` @0x24, `endian_tag` @0x28 (0x12345678),
 * `string_ids_size/off` @0x38/0x3C, `type_ids_size/off` @0x40/0x44; `type_id` = Index in `string_ids`;
 * `string_ids[i]` = Versatz eines `string_data_item` (ULEB128 Länge in UTF-16-Einheiten, dann MUTF-8 bis `\0`).
 * Gelesen wird als ISO-8859-1: verglichen wird nur mit ASCII-Präfixen, Nicht-ASCII-Zeichen spielen keine Rolle.
 */
object Dexleser {
    const val KOPF: Int = 0x70
    private const val ENDIAN = 0x12345678
    private val MAGIE = "dex\n".toByteArray(Charsets.ISO_8859_1)
    private val VERSION = 4..6
    private const val MAX_TYPEN = 65_536
    private const val MAX_ZEICHENKETTEN = 1 shl 22
    private const val MAX_DESKRIPTOR = 4_096
    private const val PUFFER = 64 * 1024
    private const val O_DATEI = 0x20
    private const val O_KOPF = 0x24
    private const val O_ENDIAN = 0x28
    private const val O_STRINGS = 0x38
    private const val O_TYPEN = 0x40
    private const val BYTE = 0xFF
    private const val ULEB_WEITER = 0x80
    private const val ULEB_MAX = 5
    private const val U4 = 4

    /**
     * Ruft [je] für jeden Klassen-Typ-Deskriptor (beginnt mit `L`) auf; Rückgabe: Zahl der Typen. Wirft [Dexfehler]
     * bei kaputtem Format; Ausnahmen aus [quelle] oder [je] (Abbruch, Zeitende) laufen unverändert durch.
     */
    fun typen(quelle: Bytequelle, je: (String) -> Unit): Int {
        val s = Strom(quelle)
        val kopf = s.lesen(KOPF)
        pruefeKopf(kopf)
        val dateiGroesse = u4(kopf, O_DATEI)
        val stringAnzahl = u4(kopf, O_STRINGS)
        val stringOff = u4(kopf, O_STRINGS + U4)
        val typAnzahl = u4(kopf, O_TYPEN)
        val typOff = u4(kopf, O_TYPEN + U4)
        val kopfGroesse = u4(kopf, O_KOPF)
        dex(stringAnzahl in 0..MAX_ZEICHENKETTEN && typAnzahl in 0..MAX_TYPEN) { "Tabellen zu groß" }
        if (typAnzahl == 0L) return 0
        dex(stringAnzahl > 0) { "Typen ohne Zeichenketten" }
        val bereiche = listOf(Bereich(stringOff, stringAnzahl * U4), Bereich(typOff, typAnzahl * U4))
        bereiche.forEach { b ->
            dex(b.von >= kopfGroesse && b.von + b.laenge <= dateiGroesse) { "Tabelle außerhalb der Datei" }
        }
        val (erst, dann) = bereiche.sortedBy { it.von }
        dex(erst.von + erst.laenge <= dann.von) { "Tabellen überlappen" }
        var stringIds = LongArray(0)
        var typIds = LongArray(0)
        listOf(erst, dann).forEach { b ->
            s.ueberspringenBis(b.von)
            val werte = s.u4Liste((b.laenge / U4).toInt())
            if (b.von == stringOff) stringIds = werte else typIds = werte
        }
        val ziele = typIds.map { idx ->
            dex(idx < stringAnzahl) { "Typ zeigt außerhalb der Zeichenketten" }
            stringIds[idx.toInt()]
        }.distinct().sorted()
        ziele.forEach { off ->
            dex(off >= s.pos && off < dateiGroesse) { "Deskriptor außerhalb des Datenbereichs" }
            s.ueberspringenBis(off)
            val text = s.deskriptor()
            if (text.startsWith('L')) je(text)
        }
        return typAnzahl.toInt()
    }

    private fun pruefeKopf(k: ByteArray) {
        // „dex\n“, drei Ziffern Version, NUL (z. B. „dex\n035\0“).
        val magie = MAGIE.indices.all { k[it] == MAGIE[it] } && k[VERSION.last + 1] == 0.toByte()
        dex(magie && VERSION.all { k[it] in '0'.code.toByte()..'9'.code.toByte() }) { "kein DEX-Kopf" }
        dex(u4(k, O_ENDIAN) == ENDIAN.toLong()) { "Byte-Reihenfolge nicht unterstützt" }
        dex(u4(k, O_KOPF) >= KOPF) { "Kopf zu kurz" }
    }

    private inline fun dex(bedingung: Boolean, grund: () -> String) {
        if (!bedingung) throw Dexfehler(grund())
    }

    /** Vorzeichenlose 32-Bit-Zahl (Little Endian) ab [o]. */
    internal fun u4(b: ByteArray, o: Int): Long {
        var wert = 0L
        for (i in U4 - 1 downTo 0) wert = (wert shl Byte.SIZE_BITS) or (b[o + i].toLong() and BYTE.toLong())
        return wert
    }

    private data class Bereich(val von: Long, val laenge: Long)

    /** Vorwärts-Strom mit Puffer und Positionszähler. */
    private class Strom(private val q: Bytequelle) {
        private val puffer = ByteArray(PUFFER)
        private var fuellung = 0
        private var zeiger = 0

        /** Position des nächsten Bytes in der Datei. */
        var pos: Long = 0L
            private set

        private fun nachfuellen(): Boolean {
            if (zeiger >= fuellung) {
                val n = q.lesen(puffer, 0, puffer.size)
                if (n > 0) {
                    fuellung = n
                    zeiger = 0
                }
            }
            return zeiger < fuellung
        }

        fun byte(): Int {
            dex(nachfuellen()) { "Datei zu kurz" }
            pos++
            return puffer[zeiger++].toInt() and BYTE
        }

        fun lesen(n: Int): ByteArray {
            val ziel = ByteArray(n)
            var i = 0
            while (i < n) {
                dex(nachfuellen()) { "Datei zu kurz" }
                val k = minOf(n - i, fuellung - zeiger)
                puffer.copyInto(ziel, i, zeiger, zeiger + k)
                zeiger += k
                i += k
                pos += k
            }
            return ziel
        }

        fun ueberspringenBis(ziel: Long) {
            dex(ziel >= pos) { "Rücksprung nicht möglich" }
            var rest = ziel - pos
            while (rest > 0) {
                dex(nachfuellen()) { "Datei zu kurz" }
                val k = minOf(rest, (fuellung - zeiger).toLong()).toInt()
                zeiger += k
                pos += k
                rest -= k
            }
        }

        fun u4Liste(n: Int): LongArray {
            val werte = LongArray(n)
            val b = ByteArray(U4)
            for (i in 0 until n) {
                for (j in 0 until U4) b[j] = byte().toByte()
                werte[i] = u4(b, 0)
            }
            return werte
        }

        /** `string_data_item`: ULEB128-Länge überspringen, dann Bytes bis `\0` (höchstens [MAX_DESKRIPTOR]). */
        fun deskriptor(): String {
            var n = 0
            while (byte() and ULEB_WEITER != 0) dex(++n < ULEB_MAX) { "Länge kaputt" }
            val b = StringBuilder()
            while (true) {
                val c = byte()
                if (c == 0) break
                dex(b.length < MAX_DESKRIPTOR) { "Deskriptor zu lang" }
                b.append(c.toChar())
            }
            return b.toString()
        }
    }
}
