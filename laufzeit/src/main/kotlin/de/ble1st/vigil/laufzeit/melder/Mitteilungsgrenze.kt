package de.ble1st.vigil.laufzeit.melder

import de.ble1st.vigil.kern.ereignis.Meldekanal

/**
 * **I-3 (Feature-Test 1, 1.1.1): eine aktive Mitteilung von Vigil** – nur, was die [Mitteilungsgrenze] braucht (aus
 * `NotificationManager.getActiveNotifications()`, eigene Mitteilungen).
 *
 * @property nummer Mitteilungs-ID; [tag] ihr Tag (Vigil postet ohne Tag – fremde Tags zählen, weichen aber nie).
 * @property kanal Kanal-ID (`gefahr`, `warnungen`, `bericht`); `null` = unbekannt.
 * @property folge Reihenfolge des Postens (älteste zuerst; aus den Extras, sonst die Postzeit).
 * @property sammel eine Sammelmitteilung (weicht nie, wird nur aktualisiert).
 */
internal data class Aktivmitteilung(
    val nummer: Int,
    val tag: String?,
    val kanal: String?,
    val folge: Long,
    val sammel: Boolean = false,
)

/** I-3: was vor dem Posten geschieht – [weichen] entfernen (je Kanal in die Sammelmitteilung), dann posten? */
internal data class Grenzplan(val weichen: List<Aktivmitteilung>, val zeigen: Boolean)

/**
 * **I-3 (Feature-Test 1, 1.1.1): die Grenze der aktiven Mitteilungen** (rein, getestet in `MitteilungsgrenzeTest`).
 * Android verwirft ab **50** aktiven Mitteilungen einer App jede neue still (`NotificationManagerService`: „Package has
 * already posted or enqueued 50 notifications. Not showing more.“) – `notify()` kehrt ohne Fehler zurück. Jede Sache
 * hat bei Vigil ihre eigene Nummer, wer nicht wegwischt, erreicht die Grenze; im Emulatortest ging so eine WARNUNG
 * verloren, während das Protokoll „MELDEN – ausgeführt“ sagte.
 *
 * Regel vor jedem Posten einer **neuen** Nummer (eine vorhandene Nummer ersetzt nur):
 * 1. Höchstens [HOECHSTENS] aktive Mitteilungen: die ältesten **Berichte**, dann **Warnungen und Ausfälle** weichen
 *    in die Sammelmitteilung ihres Kanals („n ältere Mitteilungen zusammengefasst“); die Meldungen selbst stehen
 *    weiter auf der Seite „Meldungen“.
 * 2. **GEFAHR geht nie verloren:** Gefahr-Mitteilungen weichen nie für die weiche Grenze. Erst wenn auch ohne alle
 *    niedrigeren mehr als [HART] stünden, wird die älteste Gefahr-Mitteilung in die Sammelmitteilung „Gefahr“ gefaltet
 *    – die neue wird immer gezeigt, die gefaltete bleibt gezählt sichtbar.
 * 3. Sammelmitteilungen (höchstens eine je Kanal) weichen nie; eine neue zählt mit.
 * 4. Bleibt es trotzdem über [ANDROID] (fremd getaggte, nicht weichende), wird nicht gepostet: [Grenzplan.zeigen] =
 *    `false` – der Melder sagt das ehrlich („nicht angezeigt – Grenze“).
 */
internal object Mitteilungsgrenze {
    /** Weiche Grenze: so viele aktive Mitteilungen höchstens (Puffer zur Android-Grenze für gleichzeitige Posts). */
    const val HOECHSTENS: Int = 40

    /** Harte Grenze: erst darüber falten auch Gefahr-Mitteilungen. */
    const val HART: Int = 48

    /** Die Grenze von Android (`NotificationManagerService.MAX_PACKAGE_NOTIFICATIONS`). */
    const val ANDROID: Int = 50

    fun planen(aktiv: List<Aktivmitteilung>, nummer: Int, kanal: String): Grenzplan {
        if (aktiv.any { it.nummer == nummer && it.tag == null }) return Grenzplan(emptyList(), true)
        val sammelDa = aktiv.filter { it.sammel }.mapNotNull { it.kanal }.toMutableSet()
        val kandidaten = aktiv.filter { !it.sammel && it.tag == null }
            .sortedWith(compareBy<Aktivmitteilung> { rang(it.kanal) }.thenBy { it.folge }.thenBy { it.nummer })
        val weichen = mutableListOf<Aktivmitteilung>()
        var neueSammel = 0
        fun zahl() = aktiv.size + 1 - weichen.size + neueSammel
        fun weiche(m: Aktivmitteilung) {
            weichen += m
            if (m.kanal != null && sammelDa.add(m.kanal)) neueSammel++
        }
        // 1. weiche Grenze: Berichte, dann Warnungen und Ausfälle, je älteste zuerst – nie Gefahr.
        val niedrig = kandidaten.filter { it.kanal != GEFAHR }.iterator()
        while (zahl() > HOECHSTENS && niedrig.hasNext()) weiche(niedrig.next())
        // 2. harte Grenze: erst jetzt die älteste Gefahr-Mitteilung (die neue wird gezeigt).
        val gefahr = kandidaten.filter { it.kanal == GEFAHR }.iterator()
        while (zahl() > HART && gefahr.hasNext()) weiche(gefahr.next())
        return Grenzplan(weichen, zahl() <= ANDROID)
    }

    /** Rang zum Weichen: Bericht zuerst, dann Warnungen/Ausfälle, Gefahr zuletzt; unbekannt wie Bericht. */
    private fun rang(kanal: String?): Int = when (kanal) {
        GEFAHR -> 2
        Meldekanal.WARNUNGEN.id -> 1
        else -> 0
    }

    private val GEFAHR = Meldekanal.GEFAHR.id
}
