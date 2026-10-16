package de.ble1st.vigil.kern.waechter

/**
 * Testhilfe: baut eine **synthetische, minimale DEX-Datei** (Kopf, `string_ids`, `type_ids`, Zeichenketten-Daten) –
 * genau die Teile, die [Dexleser] liest. Kein echter Bytecode; Prüfsumme und SHA-1 bleiben null (der Leser prüft sie
 * bewusst nicht: Android hat die APK beim Installieren geprüft).
 */
object DexBauer {
    fun bauen(zeichenketten: List<String>, typen: List<Int> = zeichenketten.indices.toList()): ByteArray {
        val kopf = Dexleser.KOPF
        val stringOff = kopf
        val typOff = stringOff + 4 * zeichenketten.size
        var datenOff = typOff + 4 * typen.size
        val daten = mutableListOf<Byte>()
        val versatz = zeichenketten.map { s ->
            val off = datenOff + daten.size
            uleb(s.length).forEach { daten += it }
            s.toByteArray(Charsets.ISO_8859_1).forEach { daten += it }
            daten += 0
            off
        }
        val groesse = datenOff + daten.size
        val b = ByteArray(groesse)
        "dex\n035".toByteArray(Charsets.ISO_8859_1).copyInto(b)
        u4(b, 0x20, groesse)
        u4(b, 0x24, kopf)
        u4(b, 0x28, 0x12345678)
        u4(b, 0x38, zeichenketten.size)
        u4(b, 0x3C, if (zeichenketten.isEmpty()) 0 else stringOff)
        u4(b, 0x40, typen.size)
        u4(b, 0x44, if (typen.isEmpty()) 0 else typOff)
        versatz.forEachIndexed { i, o -> u4(b, stringOff + 4 * i, o) }
        typen.forEachIndexed { i, t -> u4(b, typOff + 4 * i, t) }
        daten.toByteArray().copyInto(b, datenOff)
        datenOff = 0
        return b
    }

    fun u4(b: ByteArray, o: Int, wert: Int) {
        for (i in 0 until 4) b[o + i] = (wert ushr (8 * i)).toByte()
    }

    private fun uleb(n: Int): List<Byte> {
        val out = mutableListOf<Byte>()
        var v = n
        do {
            var byte = v and 0x7F
            v = v ushr 7
            if (v != 0) byte = byte or 0x80
            out += byte.toByte()
        } while (v != 0)
        return out
    }

    /** Eine [Bytequelle] über [b], die je Aufruf höchstens [stueck] Bytes liefert (prüft das Nachfüllen). */
    fun quelle(b: ByteArray, stueck: Int = 7): Bytequelle {
        var pos = 0
        return Bytequelle { ziel, von, anzahl ->
            if (pos >= b.size) {
                -1
            } else {
                val n = minOf(anzahl, stueck, b.size - pos)
                b.copyInto(ziel, von, pos, pos + n)
                pos += n
                n
            }
        }
    }
}
