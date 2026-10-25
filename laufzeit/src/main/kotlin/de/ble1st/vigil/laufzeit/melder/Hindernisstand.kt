package de.ble1st.vigil.laufzeit.melder

import de.ble1st.vigil.kern.ereignis.Meldekanal

/**
 * **K-2 (Feature-Test 3, 1.1.3): ein Hindernis, das den Ausfall „Benachrichtigungen“ hält** – je Kanal
 * ([Hindernisart.KANAL], [Hindernisart.POSTEN]) oder für alle Kanäle ([Hindernisart.APP_AUS],
 * [Hindernisart.GRENZE]).
 */
internal data class Hindernis(val art: Hindernisart, val kanal: Meldekanal? = null)

/** K-2: die Arten von [Hindernis]. */
internal enum class Hindernisart {
    /** Benachrichtigungen der App aus bzw. Recht `POST_NOTIFICATIONS` fehlt (echt oder vorgetäuscht). */
    APP_AUS,

    /** Ein Kanal fehlt, ist stummgeschaltet oder herabgestuft (echt oder vorgetäuscht). */
    KANAL,

    /** Grenze der Mitteilungen erreicht – auch durch Falten nicht unter 50 (echt oder vorgetäuscht). */
    GRENZE,

    /** `notify()` warf; keine Probe kann sagen, ob es wieder geht – nur ein gezeigter Posten desselben Kanals. */
    POSTEN,
}

/**
 * **K-2 (Feature-Test 3, 1.1.3): die offenen Hindernisse des Melders** (rein, getestet in `HindernisstandTest` und
 * `MelderAusfallTest`; nur unter der Sperre des [Melder]s benutzt).
 *
 * Bis 1.1.2 hob **jedes** erfolgreiche Posten den Ausfall „Benachrichtigungen“ auf – auch die Ausfall-Mitteilung
 * selbst, die im Kanal „Warnungen“ erscheint: war der Kanal „Gefahr“ stumm, setzte die verschluckte Gefahr den
 * Ausfall, die gleich danach gezeigte Ausfall-Mitteilung hob ihn wieder auf („wieder in Ordnung“ vor jedem Ausfall,
 * Wächterseite ohne Ausfall). Jetzt gilt für **alle** Hindernisse dieselbe Regel:
 * * ein Hindernis endet nur durch eine **gezeigte Meldung desselben Kanals** ([gezeigt]: Meldung, Reaktions-Mitteilung
 *   oder Bericht – nie die eigene Ausfall- oder Sammelmitteilung) oder durch eine **Probe**, die bestätigt, dass es weg
 *   ist ([probe]: Recht und App, Kanäle, Grenze);
 * * App aus und Grenze gelten für alle Kanäle – jede gezeigte Meldung widerlegt sie;
 * * „Posten gescheitert“ sieht keine Probe – es endet nur mit einem gezeigten Posten desselben Kanals;
 * * der Melder meldet Erfolg erst, wenn **kein** Hindernis mehr offen ist ([leer]).
 *
 * Der Stand liegt nur im Speicher: nach einem Prozess-Neustart kennt der Melder, was seine Probe sieht (Recht, Kanäle,
 * Grenze); ein „Posten gescheitert“ vor dem Neustart zählt erst wieder, wenn es erneut scheitert.
 */
internal class Hindernisstand {
    private val offen = LinkedHashMap<Hindernis, String>()

    /** Kein Hindernis offen (dann darf der Ausfall enden). */
    val leer: Boolean get() = offen.isEmpty()

    /** Die offenen Hindernisse (Debug, Tests). */
    val hindernisse: Set<Hindernis> get() = offen.keys.toSet()

    /** Ein Posten traf [h] (Grund [grund]). */
    fun gescheitert(h: Hindernis, grund: String) {
        offen[h] = grund
    }

    /**
     * Eine Meldung, eine Reaktions-Mitteilung oder ein Bericht wurde im Kanal [kanal] gezeigt: App aus, Grenze und die
     * Hindernisse dieses Kanals sind widerlegt – außer [herabgestuft] (dann bleibt der Kanal ein Hindernis).
     */
    fun gezeigt(kanal: Meldekanal, herabgestuft: Boolean) {
        offen.remove(Hindernis(Hindernisart.APP_AUS))
        offen.remove(Hindernis(Hindernisart.GRENZE))
        offen.remove(Hindernis(Hindernisart.POSTEN, kanal))
        if (!herabgestuft) offen.remove(Hindernis(Hindernisart.KANAL, kanal))
    }

    /**
     * Eine Probe ohne Posten sah [gefunden]: alles, was eine Probe prüfen kann (App, Kanäle, Grenze), steht danach so
     * da, wie sie es sah; „Posten gescheitert“ bleibt (keine Probe kann es widerlegen).
     */
    fun probe(gefunden: Map<Hindernis, String>) {
        offen.keys.retainAll { it.art == Hindernisart.POSTEN }
        offen.putAll(gefunden)
    }

    /**
     * Der Grund für den Ausfall „Benachrichtigungen“: alle offenen Hindernisse, je Grund einmal, mit „; “ verbunden
     * (die Oberfläche übersetzt jeden Teil für sich); `null` = keines.
     */
    fun grund(): String? = offen.entries
        .sortedWith(compareBy({ it.key.art.ordinal }, { it.key.kanal?.ordinal ?: -1 }))
        .map { it.value }.distinct().joinToString(TRENNER).ifEmpty { null }

    companion object {
        /** Verbindet mehrere Gründe (wie `{}; {}` der Kern-Übersetzung). */
        const val TRENNER: String = "; "
    }
}
