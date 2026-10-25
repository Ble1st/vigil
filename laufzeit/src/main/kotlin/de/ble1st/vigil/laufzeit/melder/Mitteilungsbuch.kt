package de.ble1st.vigil.laufzeit.melder

/**
 * **J-1/U-2 (Feature-Test 2, 1.1.2): eine eigene Mitteilung, wie Android sie meldet**
 * (`NotificationManager.getActiveNotifications()`) – nur das, was das [Mitteilungsbuch] braucht.
 *
 * @property tag Vigil postet ohne Tag – fremd getaggte zählen, gehören aber nicht ins Buch.
 * @property folge Reihenfolge des Postens aus den Extras (sonst die Postzeit).
 * @property art Art aus den Extras (`meldung`, `ausfall`, `mitteilung`, `bericht`, `sammel`); `null` = unbekannt.
 * @property schluessel der Platz der Mitteilung (Sache und Stufe, `ausfall:<Quelle>`, `sammel:<Kanal>` …).
 * @property sache bei einer Meldung `Ereignis.schluessel`.
 * @property anzahl bei einer Sammelmitteilung die Zahl in ihren Extras.
 */
internal data class Systemmitteilung(
    val nummer: Int,
    val tag: String? = null,
    val kanal: String? = null,
    val folge: Long = 0L,
    val art: String? = null,
    val schluessel: String? = null,
    val sache: String? = null,
    val anzahl: Int = 0,
)

/**
 * **J-1/U-2 (Feature-Test 2, 1.1.2): Vigils eigenes Buch der gezeigten Mitteilungen** (rein, getestet in
 * `MitteilungsbuchTest` und `MelderTest`; nur unter der Sperre des [Melder]s benutzt).
 *
 * **J-1:** bis 1.1.1 las der Melder vor jedem Posten die Zahl der Sammelmitteilung aus den Extras der aktiven
 * Mitteilungen zurück. Android stellt `notify()` und `cancel()` aber verzögert zu (Handler des Systemdienstes) und
 * verwirft schnelle Aktualisierungen einer **schon gezeigten** Mitteilung (mehr als 5 je Sekunde und App, „Shedding“);
 * bei Stößen las der Melder einen veralteten Stand und rechnete von dort weiter („zusammengefasst: 11“ statt 66). Jetzt
 * hält das Buch den Zähler je Kanal ([zusammengefasst]) und die Menge der gezeigten Nummern selbst; Android dient nur
 * noch dem **Abgleich** ([abgleichen]) für das, was Vigil nicht selbst tut:
 * * eine Mitteilung, die Android nicht mehr listet, obwohl es sie schon gelistet hatte (oder länger als [gnadeMs]
 *   nach dem Posten nie), ist weg – weggewischt, angetippt, vom System entfernt; war es die **Sammelmitteilung**,
 *   beginnt ihr Zähler von vorn;
 * * eine unbekannte, die Android listet, wird übernommen – nach einem Prozess-Neustart (die Zahl einer Sammelmitteilung
 *   dann aus ihren Extras), nach dem Ende einer Zurückstellung.
 *
 * **U-2:** Android listet zurückgestellte Mitteilungen weiter in `getActiveNotifications()` (der Systemdienst mischt
 * die gerade zurückgestellten in die Liste), auch nachdem Vigil sie entfernt hat – bis die Zurückstellung abläuft. Eine
 * von Vigil entfernte Nummer, die Android mit derselben oder einer älteren Folge weiter listet, ist ein **Geist**
 * ([ausgeblendet]): sie zählt nicht zur Grenze und ihre Nummer wird für einen neuen Posten gemieden (Android würde ihn
 * verschlucken, solange die Zurückstellung läuft). Eine nie entfernte, vom Nutzer zurückgestellte Mitteilung zählt, bis
 * sie selbst weicht – dann ist sie ein Geist, die Grenze füllt sie nie dauerhaft.
 *
 * Zurückgesetzt wird der Zähler einer Sammelmitteilung, wenn sie weggewischt oder angetippt wurde (Abgleich), mit „Alle
 * gelesen“ ([alleGelesen]); beim Paketersatz und nach einem Geräteneustart entfernt Android alle Mitteilungen von
 * Vigil (Buch und Zähler beginnen leer); nach einem Prozess-Neustart übernimmt das Buch die Zahl aus den Extras.
 */
internal class Mitteilungsbuch(private val gnadeMs: Long = GNADE_MS) {
    /**
     * Eine Mitteilung, die Vigil für aktiv hält.
     *
     * @property seitMs Laufzeit des letzten eigenen Postens bzw. der Übernahme.
     * @property gesehen Android hat die Nummer seit dem Posten gelistet.
     */
    data class Eintrag(
        val nummer: Int,
        val kanal: String?,
        val folge: Long,
        val art: String?,
        val schluessel: String?,
        val sache: String?,
        val seitMs: Long,
        val gesehen: Boolean = false,
    ) {
        val sammel: Boolean get() = art == Melder.ART_SAMMEL
    }

    private val eintraege = LinkedHashMap<Int, Eintrag>()

    /** Von Vigil entfernte Nummern → Folge des entfernten Postens (begrenzt; ältere Geister sind längst weg). */
    private val entfernt = object : LinkedHashMap<Int, Long>(16, LAST, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Long>): Boolean = size > MAX_ENTFERNT
    }
    private val gefaltet = HashMap<String, Int>()
    private var fremd: List<Systemmitteilung> = emptyList()
    private var geister: Set<Int> = emptySet()

    /** Die eigenen aktiven Mitteilungen, älteste zuerst. */
    val aktiv: List<Eintrag> get() = eintraege.values.sortedBy { it.folge }

    /** Zahl je Kanal-ID in der Sammelmitteilung (nur Kanäle mit Zahl). */
    val zusammengefasst: Map<String, Int> get() = gefaltet.filterValues { it > 0 }.toSortedMap()

    /** U-2: so viele Nummern listet Android noch, obwohl Vigil sie entfernt hat (zurückgestellt). */
    val ausgeblendet: Int get() = geister.size

    /** Fremd getaggte Mitteilungen beim letzten Abgleich (zählen zur Grenze, weichen nie). */
    val fremde: Int get() = fremd.size

    /** Abgleich mit Androids Liste (`null` = nicht lesbar ⇒ das Buch bleibt, wie es ist). */
    fun abgleichen(system: List<Systemmitteilung>?, jetztMs: Long) {
        system ?: return
        fremd = system.filter { it.tag != null }
        val eigen = system.filter { it.tag == null }.associateBy { it.nummer }
        val neueGeister = mutableSetOf<Int>()
        eigen.values.forEach { s ->
            val e = eintraege[s.nummer]
            val weg = entfernt[s.nummer]
            when {
                e != null -> if (!e.gesehen) eintraege[s.nummer] = e.copy(gesehen = true)
                weg != null && s.folge <= weg -> neueGeister += s.nummer
                else -> uebernehmen(s, jetztMs)
            }
        }
        geister = neueGeister
        eintraege.values.filter { it.nummer !in eigen && (it.gesehen || jetztMs - it.seitMs > gnadeMs) }.forEach { e ->
            eintraege.remove(e.nummer)
            if (e.sammel) e.kanal?.let(gefaltet::remove)
        }
    }

    private fun uebernehmen(s: Systemmitteilung, jetztMs: Long) {
        eintraege[s.nummer] = Eintrag(s.nummer, s.kanal, s.folge, s.art, s.schluessel, s.sache, jetztMs, true)
        if (s.art == Melder.ART_SAMMEL && s.kanal != null && s.kanal !in gefaltet) gefaltet[s.kanal] = s.anzahl
    }

    /** Die Einträge eines Platzes (normal höchstens einer). */
    fun mitSchluessel(schluessel: String): List<Eintrag> = eintraege.values.filter { it.schluessel == schluessel }

    /** Darf ein Posten des Platzes [schluessel] die Nummer [nummer] nehmen (nicht fremd belegt, kein Geist)? */
    fun frei(nummer: Int, schluessel: String): Boolean =
        nummer !in geister && eintraege[nummer]?.let { it.schluessel == schluessel } != false

    /**
     * Vigil hat [e] gepostet. Eine Aktualisierung einer schon gelisteten Nummer bleibt „gesehen“: Android zeigt bis
     * zur Zustellung die ältere Fassung – fehlt die Nummer danach, ist sie weg (sonst hielte jede Aktualisierung, etwa
     * der Nachzug, eine weggewischte Sammelmitteilung noch eine Gnadenfrist lang fest).
     */
    fun gepostet(e: Eintrag) {
        eintraege[e.nummer] = if (eintraege[e.nummer]?.gesehen == true) e.copy(gesehen = true) else e
    }

    /** Von Vigil entfernt (`cancel`); `null` = war nicht im Buch. */
    fun entfernen(nummer: Int): Eintrag? = eintraege.remove(nummer)?.also { entfernt[nummer] = it.folge }

    /** Für die [Mitteilungsgrenze]: die eigenen aktiven (ohne Geister) und die fremd getaggten. */
    fun fuerGrenze(ohne: Set<Int> = emptySet()): List<Aktivmitteilung> = eintraege.values
        .filter { it.nummer !in ohne }
        .map { Aktivmitteilung(it.nummer, null, it.kanal, it.folge, it.sammel) } +
        fremd.map { Aktivmitteilung(it.nummer, it.tag, it.kanal, it.folge, it.art == Melder.ART_SAMMEL) }

    /** Die weichenden Nummern aus dem Buch nehmen und je Kanal zählen; Ergebnis = neue Zahl je betroffenem Kanal. */
    fun falten(nummern: List<Int>): Map<String, Int> {
        val je = nummern.mapNotNull { entfernen(it)?.kanal }.groupingBy { it }.eachCount()
        je.forEach { (k, n) -> gefaltet[k] = (gefaltet[k] ?: 0) + n }
        return je.keys.associateWith { gefaltet.getValue(it) }
    }

    /** „Alle gelesen“: die Zähler der Sammelmitteilungen beginnen von vorn. */
    fun alleGelesen() = gefaltet.clear()

    companion object {
        /** So lange nach dem Posten darf eine Mitteilung in Androids Liste fehlen (Zustellung über den Handler). */
        const val GNADE_MS: Long = 5_000L

        /** So viele entfernte Nummern merkt das Buch (Geister: zurückgestellte, höchstens 50 je App). */
        const val MAX_ENTFERNT: Int = 256
        private const val LAST = 0.75f
    }
}
