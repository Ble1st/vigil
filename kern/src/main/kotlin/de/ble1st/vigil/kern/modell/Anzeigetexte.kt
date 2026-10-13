package de.ble1st.vigil.kern.modell

import de.ble1st.vigil.kern.waechter.pruefwert
import java.text.BreakIterator
import java.text.Normalizer

/** Was an einem Anzeigetext (Organisationsname, Sperrbildschirm-Text) nicht stimmt (Text in der Oberfläche). */
enum class Anzeigemangel {
    /** Mehr Zeichen als erlaubt ([Anzeigetexte.NAME_MAX] bzw. [Anzeigetexte.TEXT_MAX]). */
    ZU_LANG,

    /** Nicht druckbares Zeichen (Steuer-, Format-, Trenn-, Privat-, nicht zugewiesenes Zeichen), im Namen auch `\n`. */
    ZEICHEN,

    /** Mehr als [Anzeigetexte.ZEILEN_MAX] Zeilen (nur der Sperrbildschirm-Text darf mehrzeilig sein). */
    ZEILEN,

    /** Nicht getrimmt bzw. mit `\r` – gespeichert werden nur bereinigte Werte ([Anzeigetexte.bereinigtName]). */
    NICHT_BEREINIGT,
}

/**
 * **Anzeigetexte auf dem Sperrbildschirm** (Offen 22, 0.9.7): der Organisationsname
 * (`DevicePolicyManager.setOrganizationName`; steht in dem system-gerenderten Satz „Dieses Gerät wird von <Name>
 * verwaltet“ – der Satz selbst ist nicht änderbar) und ein eigener Sperrbildschirm-Text
 * (`setDeviceOwnerLockScreenInfo`). Beides sind **Nutzerdaten**: Klartext nur im Soll-Speicher (`:daten`
 * `werte.json`, intern, nicht im Backup); Protokoll, Export und Log kennen nur den [vermerk] (Länge + Prüfwert,
 * Muster E-105…E-110). Leer = Systemstandard (am Gerät `null`).
 *
 * Reine Regeln (keine Plattform): Länge in **Unicode-Zeichen** (Code Points, ein Emoji zählt eins), nur druckbare
 * Zeichen, getrimmt, **NFC-normalisiert** (zusammengesetzt und zerlegt „ä“ ergeben denselben Soll-Wert), innere
 * Leerräume als U+0020. Härtung (B-03/B-04): unsichtbare „Leerglyphen“ (U+2800, U+3164, U+FFA0 …) sind abgelehnt, ein
 * nichtleerer Text braucht ein sichtbares Zeichen, der Zero-Width-Joiner steht nur zwischen zwei Zeichen, und
 * Combining Marks sind je Zeichen auf [MARKEN_MAX] begrenzt. Die Obergrenzen liegen unter den Plattformgrenzen,
 * damit Android nichts still kürzt (dann wiche das Rücklesen vom Soll ab).
 */
object Anzeigetexte {
    /** Organisationsname: höchstens 60 Zeichen, einzeilig. */
    const val NAME_MAX: Int = 60

    /** Sperrbildschirm-Text: höchstens 200 Zeichen (Zeilenumbrüche zählen mit). */
    const val TEXT_MAX: Int = 200

    /** Sperrbildschirm-Text: höchstens 3 Zeilen. */
    const val ZEILEN_MAX: Int = 3

    /** Combining Marks (Mn/Me/Mc) in Folge höchstens – mehr ist „Zalgo“, das Nachbarzeilen überlagert. */
    const val MARKEN_MAX: Int = 4

    /**
     * Der Name, wie er gespeichert wird: NFC, innere Leerräume als U+0020, getrimmt
     * ([Anzeigemangel.NICHT_BEREINIGT] gilt für alles andere).
     */
    fun bereinigtName(roh: String): String = normalisiert(roh).trim()

    /**
     * Der Text, wie er gespeichert wird: `\r\n`/`\r` ⇒ `\n`, jede Zeile und das Ganze getrimmt (Leerzeilen am Anfang
     * und Ende fallen weg, Leerzeilen in der Mitte bleiben).
     */
    fun bereinigtText(roh: String): String =
        normalisiert(roh).replace("\r\n", "\n").replace('\r', '\n').split('\n')
            .joinToString("\n") { it.trim() }.trim()

    /** Was am Namen [name] nicht stimmt, `null` = gültig (leer ist gültig = Systemstandard). */
    fun mangelName(name: String): Anzeigemangel? = when {
        name != bereinigtName(name) -> Anzeigemangel.NICHT_BEREINIGT
        zeichen(name) > NAME_MAX -> Anzeigemangel.ZU_LANG
        !druckbar(name, zeilenumbruch = false) -> Anzeigemangel.ZEICHEN
        else -> null
    }

    /** Was am Sperrbildschirm-Text [text] nicht stimmt, `null` = gültig. */
    fun mangelText(text: String): Anzeigemangel? = when {
        text != bereinigtText(text) -> Anzeigemangel.NICHT_BEREINIGT
        zeichen(text) > TEXT_MAX -> Anzeigemangel.ZU_LANG
        !druckbar(text, zeilenumbruch = true) -> Anzeigemangel.ZEICHEN
        text.isNotEmpty() && text.count { it == '\n' } + 1 > ZEILEN_MAX -> Anzeigemangel.ZEILEN
        else -> null
    }

    /**
     * Tolerantes Lesen aus dem Speicher (B-01): der bereinigte Name, wenn er gültig ist, sonst `null` – ein einzelner
     * ungültiger kosmetischer Wert darf die Datei der Sicherheitswerte nicht unlesbar machen.
     */
    fun gelesenerName(roh: String): String? = bereinigtName(roh).takeIf { mangelName(it) == null }

    /** Wie [gelesenerName] für den Sperrbildschirm-Text. */
    fun gelesenerText(roh: String): String? = bereinigtText(roh).takeIf { mangelText(it) == null }

    /**
     * Kürzt [roh] auf höchstens [max] Unicode-Zeichen ([zeichen]) – nur an Graphem-Grenzen: weder ein Surrogatpaar
     * noch eine Emoji-Sequenz oder ein Zeichen mit seinen Combining Marks wird zerrissen (B-08).
     */
    fun kuerzen(roh: String, max: Int): String {
        if (zeichen(roh) <= max) return roh
        val grenzen = BreakIterator.getCharacterInstance().also { it.setText(roh) }
        var ende = 0
        var grenze = grenzen.next()
        while (grenze != BreakIterator.DONE && roh.codePointCount(0, grenze) <= max) {
            ende = grenze
            grenze = grenzen.next()
        }
        return roh.substring(0, ende)
    }

    /** NFC; jedes Leerzeichen-Zeichen (Kategorie Zs, z. B. U+00A0, U+2003, U+3000) wird zu U+0020. */
    private fun normalisiert(roh: String): String {
        val b = StringBuilder(roh.length)
        Normalizer.normalize(roh, Normalizer.Form.NFC).codePoints().forEach {
            b.appendCodePoint(if (Character.getType(it) == Character.SPACE_SEPARATOR.toInt()) ' '.code else it)
        }
        return b.toString()
    }

    /** Anzahl der Unicode-Zeichen (Code Points) – das, was der Zeichenzähler und die Grenzen zählen. */
    fun zeichen(text: String): Int = text.codePointCount(0, text.length)

    /**
     * Protokoll-tauglicher Vermerk eines Anzeigetexts – **nie** der Klartext: „leer“ (Systemstandard) bzw.
     * „Länge n ‹prüfwert›“ (SHA-256, 16 Hex-Zeichen wie bei Kennungen und Konten).
     */
    fun vermerk(text: String): String = if (text.isEmpty()) "leer" else "Länge ${zeichen(text)} ‹${pruefwert(text)}›"

    /** Alle Code Points druckbar? Zeilenumbruch `\n` nur mit [zeilenumbruch]. */
    private fun druckbar(text: String, zeilenumbruch: Boolean): Boolean {
        val cps = text.codePoints().toArray()
        return cps.all { cp -> (zeilenumbruch && cp == '\n'.code) || druckbar(cp) } && folgeOk(cps)
    }

    /**
     * Regeln über Folgen (B-03/B-04): ein nichtleerer Text enthält ein sichtbares Zeichen; Combining Marks höchstens
     * [MARKEN_MAX] hintereinander; der ZWJ steht nur nach einem Zeichen (kein Leerraum, kein ZWJ) und vor einem
     * sichtbaren Zeichen – so bleiben Emoji-Sequenzen möglich, ein Name aus ZWJ allein aber nicht.
     */
    private fun folgeOk(cps: IntArray): Boolean {
        var marken = 0
        val folgenOk = cps.withIndex().all { (i, cp) ->
            marken = if (marke(cp)) marken + 1 else 0
            marken <= MARKEN_MAX && (cp != ZWJ || zwjOk(cps, i))
        }
        return folgenOk && (cps.isEmpty() || cps.any(::sichtbar))
    }

    /** Der ZWJ an Stelle [i]: davor ein Zeichen (kein Leerraum, kein ZWJ), danach ein sichtbares Zeichen. */
    private fun zwjOk(cps: IntArray, i: Int): Boolean {
        val davor = cps.getOrNull(i - 1)
        val danach = cps.getOrNull(i + 1)
        val davorOk = davor != null && !leer(davor) && davor != ZWJ
        return davorOk && danach != null && sichtbar(danach)
    }

    private fun marke(cp: Int): Boolean = when (Character.getType(cp).toByte()) {
        Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK -> true
        else -> false
    }

    private fun leer(cp: Int): Boolean = cp == '\n'.code || Character.isWhitespace(cp) || Character.isSpaceChar(cp)

    private fun sichtbar(cp: Int): Boolean = !leer(cp) && !marke(cp) && cp != ZWJ

    /**
     * Druckbar: kein Steuer-, Format-, Zeilen-/Absatztrenner-, Ersatz- (unpaariges Surrogat), Privatnutzungs-
     * oder nicht zugewiesenes Zeichen. Der Zero-Width-Joiner (U+200D) bleibt erlaubt – ohne ihn zerfielen Emoji-
     * Sequenzen; die
     * Richtungssteuerzeichen (U+202A…U+202E, U+2066…U+2069), die einen Text optisch umdrehen könnten, sind
     * Formatzeichen und damit abgelehnt.
     */
    private fun druckbar(cp: Int): Boolean = cp == ZWJ || cp !in LEERGLYPHEN && when (Character.getType(cp).toByte()) {
        Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
        Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED,
        -> false
        else -> true
    }

    private const val ZWJ = 0x200D

    /**
     * Zeichen ohne sichtbare Darstellung, die nicht als Format-/Leerzeichen-Kategorie gelten (B-03): Braille-Blank,
     * Hangul-Füller, kombinierender Graphem-Joiner, Khmer-Inherent-Vokale, Mongolische Variationsselektoren.
     */
    private val LEERGLYPHEN: Set<Int> = buildSet {
        addAll(listOf(0x2800, 0x3164, 0xFFA0, 0x115F, 0x1160, 0x034F, 0x17B4, 0x17B5))
        addAll(0x180B..0x180D)
    }
}
