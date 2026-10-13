package de.ble1st.vigil.kern.frist

import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl

/**
 * **F1 – befristete Lockerung** (features.md §2): die wählbaren Fristen. Nur diese vier; mehr als
 * [HOECHSTENS_MS] gibt es nicht (ein Merker mit größerer Frist wird beim Auswerten gekappt).
 */
enum class Frist(val minuten: Long) {
    MIN_15(15L),
    STD_1(60L),
    STD_4(240L),
    STD_24(1_440L),
    ;

    val ms: Long get() = minuten * MS_JE_MINUTE

    companion object {
        const val MS_JE_MINUTE: Long = 60_000L

        /** Längste zulässige Frist: 24 h. */
        const val HOECHSTENS_MS: Long = 1_440L * MS_JE_MINUTE

        /** Die Frist mit genau [minuten] Minuten, sonst `null`. */
        fun vonMinuten(minuten: Long): Frist? = entries.firstOrNull { it.minuten == minuten }
    }
}

/**
 * Ein persistenter Merker einer befristeten Lockerung (`:daten/Fristspeicher`). Er enthält **nur IDs und Zeiten** –
 * keine Texte, keine Pakete, keine Geheimnisse.
 *
 * Die Zeit wird dreifach gemerkt (Laufuhr, Wanduhr, `BOOT_COUNT`), damit weder eine verstellte Uhr noch ein Neustart
 * die Frist verlängern kann; im Zweifel gilt sie früher als abgelaufen ([Fristzeit]).
 *
 * @property nr fortlaufende Nummer (Schlüssel für Anzeige, Abbruch, Verlängerung).
 * @property ids die gelockerten IDs (nur diese nimmt die Rücknahme wieder auf).
 * @property vorher die Richtlinienwahl vor der Lockerung (Stufe/Zusatz bleiben bei der Rücknahme erhalten).
 * @property nachher die Wahl unmittelbar nach der Lockerung (die Rücknahme stellt [vorher] nur her, wenn der Soll
 *   seither unverändert ist; sonst werden nur [ids] einzeln wieder eingeschaltet).
 * @property fristMs gewählte Frist (≤ [Frist.HOECHSTENS_MS]).
 * @property laufMs `elapsedRealtime` beim Vormerken.
 * @property wandMs Wanduhr beim Vormerken.
 * @property boot `BOOT_COUNT` beim Vormerken.
 * @property versuche gescheiterte Rücknahme-Versuche (nur Zähler, steuert die Wiederholung).
 */
data class Fristeintrag(
    val nr: Long,
    val ids: Set<KatalogId>,
    val vorher: Richtlinienwahl,
    val nachher: Richtlinienwahl,
    val fristMs: Long,
    val laufMs: Long,
    val wandMs: Long,
    val boot: Long,
    val versuche: Int = 0,
)

/**
 * Die reine Zeitregel der Fristen – **im Zweifel früher**:
 * * anderer `BOOT_COUNT` (Neustart) oder nicht lesbarer Zähler ⇒ fällig (die Laufuhr begann bei null; ein Neustart
 *   beendet die Lockerung);
 * * Laufuhr läuft rückwärts (Widerspruch) ⇒ fällig;
 * * verstrichen ist das **Maximum** aus Laufuhr und Wanduhr: eine vorgestellte Wanduhr verkürzt die Frist, eine
 *   zurückgestellte Wanduhr verlängert sie nie (die Laufuhr zählt weiter).
 */
object Fristzeit {
    /** Die drei Uhren zum Zeitpunkt der Auswertung; [boot] `null` = nicht lesbar. */
    class Zeitpunkt(val laufMs: Long, val wandMs: Long, val boot: Long?)

    /** Restzeit bis zur Fälligkeit in ms (0 = fällig). */
    fun restMs(e: Fristeintrag, jetzt: Zeitpunkt): Long {
        val frist = e.fristMs.coerceIn(0L, Frist.HOECHSTENS_MS)
        val lauf = jetzt.laufMs - e.laufMs
        val wand = (jetzt.wandMs - e.wandMs).coerceAtLeast(0L)
        val unsicher = jetzt.boot == null || jetzt.boot != e.boot || lauf < 0L
        return if (unsicher) 0L else (frist - maxOf(lauf, wand)).coerceAtLeast(0L)
    }

    fun faellig(e: Fristeintrag, jetzt: Zeitpunkt): Boolean = restMs(e, jetzt) == 0L
}

/**
 * Port: der persistente Fristmerker (`:daten/Fristspeicher`, atomare Datei). [lesen] schlägt bei unlesbarer Datei
 * fehl (kein geratener leerer Stand: Der Pfad meldet den Ausfall, statt Lockerungen zu vergessen).
 */
interface Fristablage {
    fun lesen(): Result<List<Fristeintrag>>

    fun schreiben(eintraege: List<Fristeintrag>): Result<Unit>

    companion object {
        /** Ohne Ablage (Tests, nicht verdrahtet): leer lesbar, aber nicht schreibbar ⇒ keine befristete Lockerung. */
        val KEINE: Fristablage = object : Fristablage {
            override fun lesen(): Result<List<Fristeintrag>> = Result.success(emptyList())

            override fun schreiben(eintraege: List<Fristeintrag>): Result<Unit> =
                Result.failure(IllegalStateException("keine Fristablage verdrahtet"))
        }
    }
}

/**
 * Port: Meldung des Rücknahme-Laufs an die Wächter-Gesundheit (`:laufzeit`): [ausfall] solange eine fällige Rücknahme
 * nicht gelingt (Merker bleibt, der Takt versucht es erneut), [erfolg] wenn ein Lauf mit offenen Merkern alles
 * erledigt hat.
 */
interface Fristmeldung {
    fun ausfall(grund: String)

    fun erfolg()

    companion object {
        val KEINE: Fristmeldung = object : Fristmeldung {
            override fun ausfall(grund: String) = Unit

            override fun erfolg() = Unit
        }
    }
}

/**
 * Was [de.ble1st.vigil.kern.aenderung.Aenderungen] für die befristete Lockerung braucht.
 *
 * @property boot `BOOT_COUNT` (`Geraetezustand.boot()`); `null` = nicht lesbar ⇒ keine neue Frist, fällige Rücknahme.
 */
class Fristumgebung(
    val ablage: Fristablage,
    val boot: () -> Long?,
    val meldung: Fristmeldung = Fristmeldung.KEINE,
) {
    companion object {
        /** Ohne Fristen (Tests, nicht verdrahtet): jede befristete Lockerung bricht ab, ohne etwas zu lockern. */
        val KEINE: Fristumgebung = Fristumgebung(Fristablage.KEINE, { null })
    }
}
