package de.ble1st.vigil.kern.betrieb

/**
 * Ein früheres Prozessende (Auszug aus `ApplicationExitInfo`, gelesen von `:geraet/Betriebslage`) – **ohne
 * Stacktrace** (#60, Warden `data/AppExitDiagnose.kt`).
 *
 * @property grund `ApplicationExitInfo.REASON_*`.
 * @property status Signal bei `REASON_SIGNALED`, sonst Exit-Code.
 * @property versionCode aus der Prozess-Zusammenfassung (`setProcessStateSummary`), `null` = unbekannt.
 * @property beschreibung Systembeschreibung, schon gekürzt; nie ein Stack.
 */
data class Prozessende(
    val grund: Int,
    val status: Int,
    val zeitMs: Long,
    val versionCode: Long?,
    val beschreibung: String?,
)

/** Auffällige Arten eines Prozessendes; [absturz] = Absturz oder ANR (⇒ Mitteilung WARNUNG, entprellt 24 h). */
enum class Endeart(val text: String, val absturz: Boolean) {
    ABSTURZ("Absturz (Kotlin/Java)", true),
    ABSTURZ_NATIV("Absturz (nativ)", true),
    ABSTURZ_SIGNAL("Durch ein Absturzsignal beendet", true),
    ANR("App reagierte nicht (ANR)", true),
    START_FEHLER("Start fehlgeschlagen", true),
    SPEICHERMANGEL("Vom System wegen Speichermangel beendet", false),
    RESSOURCEN("Vom System wegen zu hohem Ressourcenverbrauch beendet", false),
}

/** Ein zu protokollierendes Ende. */
data class Endemeldung(val ende: Prozessende, val art: Endeart) {
    /** Protokolltext (ZUSTAND): Art, Zeit, versionCode, gekürzte Beschreibung – nie ein Stacktrace. */
    fun text(zeitText: String): String {
        val vc = ende.versionCode?.let { "versionCode $it" } ?: "versionCode unbekannt"
        val b = ende.beschreibung?.let { ", „${Prozessenden.kuerzen(it)}“" } ?: ""
        return "Prozessende: ${art.text} am $zeitText, $vc$b"
    }
}

/**
 * Ergebnis einer Auswertung beim Start.
 *
 * @property neueMarke jüngste gesehene Zeit (auch harmloser Enden) – beim nächsten Start nur, was danach kam.
 * @property melden ein Absturz/ANR ist neu **und** die letzte Mitteilung liegt ≥ 24 h zurück.
 */
data class Endeauswertung(
    val meldungen: List<Endemeldung>,
    val neueMarke: Long?,
    val ausgelassen: Int,
    val melden: Boolean,
)

/**
 * **Absturz-Erfassung #60**, rein: neue auffällige Enden seit der Marke (je Ende genau einmal), höchstens
 * [MAX_JE_START] je Start (eine Absturzschleife flutet das Protokoll nicht), Absturz/ANR ⇒ Mitteilung WARNUNG
 * höchstens einmal je [ENTPRELLUNG_MS].
 */
object Prozessenden {
    // ApplicationExitInfo.REASON_* (API 30), als Zahlen, damit :kern android-frei bleibt.
    const val GRUND_SIGNALED: Int = 2
    const val GRUND_LOW_MEMORY: Int = 3
    const val GRUND_CRASH: Int = 4
    const val GRUND_CRASH_NATIVE: Int = 5
    const val GRUND_ANR: Int = 6
    const val GRUND_INITIALIZATION_FAILURE: Int = 7
    const val GRUND_EXCESSIVE_RESOURCE_USAGE: Int = 9

    /** SIGSEGV, SIGABRT, SIGBUS, SIGFPE, SIGILL, SIGTRAP, SIGSYS. */
    val ABSTURZ_SIGNALE: Set<Int> = setOf(11, 6, 7, 8, 4, 5, 31)

    const val MAX_JE_START: Int = 10
    const val ENTPRELLUNG_MS: Long = 24L * 60 * 60 * 1000
    const val BESCHREIBUNG_MAX: Int = 120

    fun art(e: Prozessende): Endeart? = when (e.grund) {
        GRUND_CRASH -> Endeart.ABSTURZ
        GRUND_CRASH_NATIVE -> Endeart.ABSTURZ_NATIV
        GRUND_ANR -> Endeart.ANR
        GRUND_LOW_MEMORY -> Endeart.SPEICHERMANGEL
        GRUND_EXCESSIVE_RESOURCE_USAGE -> Endeart.RESSOURCEN
        GRUND_INITIALIZATION_FAILURE -> Endeart.START_FEHLER
        GRUND_SIGNALED -> if (e.status in ABSTURZ_SIGNALE) Endeart.ABSTURZ_SIGNAL else null
        else -> null
    }

    /**
     * Neue auffällige Enden seit [marke] (`null` = noch nie: alle vorhandenen), älteste zuerst. [letzteMitteilung] =
     * Wanduhr der letzten Absturz-Mitteilung (`null` = nie).
     */
    fun auswerten(enden: List<Prozessende>, marke: Long?, letzteMitteilung: Long?, jetzt: Long): Endeauswertung {
        val neu = enden.filter { marke == null || it.zeitMs > marke }
        val stand = (neu.map { it.zeitMs } + listOfNotNull(marke)).maxOrNull()
        val alle = neu.mapNotNull { e -> art(e)?.let { Endemeldung(e, it) } }.sortedBy { it.ende.zeitMs }
        val ausgelassen = (alle.size - MAX_JE_START).coerceAtLeast(0)
        val absturz = alle.any { it.art.absturz }
        val entprellt = letzteMitteilung != null && jetzt - letzteMitteilung in 0 until ENTPRELLUNG_MS
        return Endeauswertung(alle.drop(ausgelassen), stand, ausgelassen, absturz && !entprellt)
    }

    /** Beschreibung kürzen: eine Zeile, ohne Pfade, höchstens [BESCHREIBUNG_MAX] Zeichen – nie ein Stack. */
    fun kuerzen(text: String): String = text.lineSequence().firstOrNull().orEmpty()
        .replace(Regex("""(?<![\w])/[\w.\-/]+"""), "<pfad>")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .take(BESCHREIBUNG_MAX)

    /** Prozess-Zusammenfassung (≤ 128 Byte), trägt den versionCode bis zum Exit-Eintrag. */
    fun zusammenfassung(versionCode: Long): ByteArray = "$PRAEFIX$versionCode".toByteArray(Charsets.US_ASCII)

    fun versionAus(zusammenfassung: ByteArray?): Long? = zusammenfassung?.toString(Charsets.US_ASCII)
        ?.takeIf { it.startsWith(PRAEFIX) }?.removePrefix(PRAEFIX)?.toLongOrNull()

    private const val PRAEFIX = "vc="
}
