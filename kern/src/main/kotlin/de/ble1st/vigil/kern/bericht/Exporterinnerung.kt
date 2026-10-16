package de.ble1st.vigil.kern.bericht

import kotlinx.serialization.Serializable

/**
 * Lage für die Export-Erinnerung (#55).
 *
 * @property letzterExportWandMs letzter Export; `null` = nie.
 * @property offeneZeilen Protokollzeilen seit dem letzten Export (Kopf-Laufnummer − letzte exportierte Laufnummer;
 *   nie exportiert = alle); `null` = nicht lesbar.
 * @property grenze Kürzungsgrenze der Protokolldatei (darüber kürzt `DatenProtokoll` die ältesten Zeilen).
 */
data class Exportlage(
    val letzterExportWandMs: Long?,
    val jetztWandMs: Long,
    val offeneZeilen: Long?,
    val grenze: Int,
)

/** Gemerkte Erinnerung: für welche Fälligkeit ([faelligkeit]) und wann zuletzt erinnert wurde. */
@Serializable
data class Erinnerungsstand(val faelligkeit: String? = null, val erinnertWandMs: Long? = null)

/**
 * Die Export-Erinnerung **typisiert** für die Oberfläche (Befund B-3: der Klartext aus [Exporterinnerung.text] ist
 * deutsch; `:ui` rendert diesen Wert mit de/en-Ressourcen). Der Wochenbericht und die Benachrichtigung nutzen weiter
 * den Klartext (beides ist deutscher Text wie das Protokoll).
 *
 * @property nie noch nie exportiert (nur bei [Exportgrund.ALT] bedeutsam).
 * @property tage die Frist in Tagen ([Exporterinnerung.TAGE]).
 * @property prozent Füllstand bis zur Kürzungsgrenze; `null` = nicht lesbar.
 */
data class Exporthinweis(val grund: Exportgrund, val nie: Boolean, val tage: Long, val prozent: Int?)

/** Warum ein Export fällig ist. */
enum class Exportgrund {
    /** Kein Grund. */
    KEINER,

    /** Letzter Export älter als [Exporterinnerung.TAGE] Tage oder nie (Warden `AuditExportErinnerung`, 30 Tage). */
    ALT,

    /** Mehr als [Exporterinnerung.FUELLSTAND_PROZENT] % der Kürzungsgrenze seit dem letzten Export – sonst gehen
     * nicht exportierte Zeilen bei der nächsten Kürzung verloren. */
    FUELLSTAND,
}

/**
 * **Export-Erinnerung** (Plan §5.4 #55, M6 Dl. 2) – rein. Ein Zustand „Export älter als 30 Tage oder nie“ bzw.
 * „Füllstand > 80 %“ (Startseite, Wochenbericht) und **eine** Benachrichtigung im Kanal `bericht` je Fälligkeit,
 * entprellt auf [ENTPRELLUNG_MS] (PE-E1). Eine Fälligkeit ist „Grund + letzter Export“: Erst ein neuer Export (oder ein
 * anderer Grund) eröffnet eine neue. Die Export-Frische ≤ 7 Tage für L1 (`L01Trio`) ist davon unabhängig.
 */
object Exporterinnerung {
    const val TAGE: Long = Wochenberichte.EXPORT_ERINNERUNG_TAGE
    const val FUELLSTAND_PROZENT: Int = 80
    const val TAG_MS: Long = 24 * 60 * 60 * 1000L
    const val ENTPRELLUNG_MS: Long = 7 * TAG_MS

    fun grund(l: Exportlage): Exportgrund = when {
        alt(l.letzterExportWandMs, l.jetztWandMs) -> Exportgrund.ALT
        (fuellstand(l) ?: 0) > FUELLSTAND_PROZENT -> Exportgrund.FUELLSTAND
        else -> Exportgrund.KEINER
    }

    /** Wie der Wochenbericht: ganze Tage seit dem Export > [TAGE] (Uhr zurück zählt als 0 Tage), nie = alt. */
    fun alt(letzter: Long?, jetzt: Long): Boolean = letzter == null || maxOf(0L, jetzt - letzter) / TAG_MS > TAGE

    /** Anteil der offenen Zeilen an der Kürzungsgrenze in Prozent; `null` = nicht lesbar. */
    fun fuellstand(l: Exportlage): Int? = l.offeneZeilen?.takeIf { l.grenze > 0 }
        ?.let { (maxOf(0L, it) * PROZENT / l.grenze).toInt() }

    /** Schlüssel der Fälligkeit; `null` = nichts fällig. */
    fun faelligkeit(l: Exportlage): String? = when (grund(l)) {
        Exportgrund.KEINER -> null
        Exportgrund.ALT -> "alt:${l.letzterExportWandMs ?: "nie"}"
        Exportgrund.FUELLSTAND -> "voll:${l.letzterExportWandMs ?: "nie"}"
    }

    /** Jetzt benachrichtigen? Nur eine neue Fälligkeit und nicht binnen [ENTPRELLUNG_MS] nach der letzten. */
    fun melden(l: Exportlage, s: Erinnerungsstand): Boolean {
        val f = faelligkeit(l) ?: return false
        val zuletzt = s.erinnertWandMs
        val entprellt = zuletzt != null && l.jetztWandMs >= zuletzt && l.jetztWandMs - zuletzt < ENTPRELLUNG_MS
        return f != s.faelligkeit && !entprellt
    }

    /** Stand nach einer Benachrichtigung. */
    fun gemeldet(l: Exportlage): Erinnerungsstand = Erinnerungsstand(faelligkeit(l), l.jetztWandMs)

    /** Der typisierte Hinweis für Startseite und Seite Export (B-3). */
    fun hinweis(
        l: Exportlage
    ): Exporthinweis = Exporthinweis(grund(l), l.letzterExportWandMs == null, TAGE, fuellstand(l))

    /** Klartext für Benachrichtigung und Wochenbericht (deutsch; die Oberfläche nimmt [hinweis]). */
    fun text(l: Exportlage): String = when (grund(l)) {
        Exportgrund.KEINER -> "Kein Export fällig."
        Exportgrund.ALT -> if (l.letzterExportWandMs == null) {
            "Das Protokoll wurde noch nie exportiert. Exportiere es auf eine Speicherkarte oder ein anderes Ziel."
        } else {
            "Der letzte Export ist älter als $TAGE Tage. Exportiere das Protokoll erneut."
        }
        Exportgrund.FUELLSTAND -> "Seit dem letzten Export ist das Protokoll zu ${fuellstand(l)} % bis zur " +
            "Kürzungsgrenze gefüllt – exportiere es, bevor alte Zeilen gekürzt werden."
    }

    private const val PROZENT = 100L
}
