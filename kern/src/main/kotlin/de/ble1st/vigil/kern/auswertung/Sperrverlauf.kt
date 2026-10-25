package de.ble1st.vigil.kern.auswertung

// ---------------------------------------------------------------------------------------------------------------
// F-Netzprotokoll-Auswertung (1.1.0): Sperrverlauf – „war das Gerät zum Zeitpunkt t gesperrt?“
// ---------------------------------------------------------------------------------------------------------------

/** Lage eines Abschnitts im [Sperrverlauf]. [kurz] steht in der Datei (nie ändern). */
enum class Sperrlage(val kurz: String) {
    /** Gesperrt (Bildschirm aus und gesperrt bzw. Sperrbildschirm) – bis zum Entsperren. */
    GESPERRT("G"),

    /** Entsperrt (in Benutzung). */
    ENTSPERRT("E"),

    /**
     * Bildschirm aus, die Sperre ist aber noch nicht bestätigt (Sperrverzögerung, Smart Lock, keine sichere Sperre) –
     * zählt als **unklar**, bis ein späterer Blick sie bestätigt oder als entsperrt umdeutet.
     */
    VORLAEUFIG("V"),
    ;

    companion object {
        fun zu(kurz: String?): Sperrlage? = entries.firstOrNull { it.kurz == kurz }
    }
}

/**
 * Ein Abschnitt bekannter Lage [vonMs]..[bisMs] (Wanduhr). [offen] = der jüngste, noch laufende Abschnitt; sein
 * [bisMs] ist der zuletzt **bestätigte** Zeitpunkt (Signal, Stapel, Wächterlauf) – stirbt der Prozess, endet das Wissen
 * dort, die Lücke bis zum Neustart ist unbekannt.
 */
data class Sperrabschnitt(val vonMs: Long, val bisMs: Long, val lage: Sperrlage, val offen: Boolean = false)

/** Der Sperrverlauf (`:daten/SperrverlaufSpeicher`, `waechter/sperrverlauf.json`), zeitlich aufsteigend. */
data class Sperrverlauf(val abschnitte: List<Sperrabschnitt> = emptyList()) {
    val offen: Sperrabschnitt? get() = abschnitte.lastOrNull()?.takeIf { it.offen }
}

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): Regeln des Sperrverlaufs** – rein. Die Netzprotokoll-Stapel kommen bis zu
 * ~1,5 h verspätet; die Erkennung „Verkehr bei Sperre“ braucht deshalb die Lage **zum Zeitpunkt jedes Ereignisses**.
 * Weder die Sperrphase der Sensorwache noch die der Displaywache taugt dafür: beide kennen nur die **laufende** Phase
 * (`elapsedRealtime`, ohne Verlauf). Der Verlauf hier entsteht aus denselben Signalen (Bildschirm aus/an, Entsperren)
 * mit der Wanduhr; die Entsperr-Chronik (Keyguard-Tags des Sicherheitsprotokolls #9) ergänzt Lücken
 * ([Sperrzuordnung]), wenn `security_logging` an ist – sie kommt selbst gestapelt (bis ~2 h verzögert).
 *
 * **Fenster statt Löschfunktion:** jedes Schreiben behält nur [AUFBEWAHRUNG_STUNDEN] Stunden und höchstens
 * [HOECHST_ABSCHNITTE] Abschnitte (die Stapel liegen höchstens wenige Stunden zurück). Eine vorgestellte Uhr hält
 * nichts am Leben (nichts jenseits von „jetzt + 1 Tag“).
 */
@Suppress("TooManyFunctions") // je Signal eine Funktion (Beginn, Wechsel, Bildschirm aus/an, Entsperrt, Fenster, Lage)
object Sperrverlaeufe {
    const val AUFBEWAHRUNG_STUNDEN: Int = 48
    const val AUFBEWAHRUNG_MS: Long = AUFBEWAHRUNG_STUNDEN * 60L * 60 * 1000
    const val HOECHST_ABSCHNITTE: Int = 2_000
    private const val TAG_MS: Long = 24L * 60 * 60 * 1000

    /**
     * Beginn nach einem Prozessstart, einer Zeitumstellung oder dem Einschalten: ein offener Abschnitt endet bei seiner
     * letzten Bestätigung (die Zeit danach ist unbekannt), dann beginnt ein neuer mit der jetzt gelesenen [lage]
     * (`null` = nicht lesbar: kein neuer Abschnitt).
     */
    fun beginnen(v: Sperrverlauf, lage: Sperrlage?, wandMs: Long): Sperrverlauf {
        val geschlossen = v.abschnitte.map { it.copy(offen = false) }
        val neu = lage?.let { listOf(Sperrabschnitt(wandMs, wandMs, it, offen = true)) }.orEmpty()
        return Sperrverlauf(geschlossen + neu)
    }

    /**
     * Wechsel zu [lage] um [wandMs]: gleiche Lage ⇒ der offene Abschnitt reicht bis [wandMs]; sonst endet er dort und
     * ein neuer beginnt. Ohne offenen Abschnitt (noch nicht begonnen) beginnt einer.
     */
    fun wechsel(v: Sperrverlauf, lage: Sperrlage, wandMs: Long): Sperrverlauf {
        val o = v.offen ?: return beginnen(v, lage, wandMs)
        val bis = maxOf(o.bisMs, wandMs)
        val vorher = v.abschnitte.dropLast(1)
        return if (o.lage == lage) {
            Sperrverlauf(vorher + o.copy(bisMs = bis))
        } else {
            Sperrverlauf(vorher + o.copy(bisMs = bis, offen = false) + Sperrabschnitt(bis, bis, lage, offen = true))
        }
    }

    /**
     * Ein vorläufiger offener Abschnitt (Bildschirm aus) wird zu [lage] – gesperrt bestätigt oder entsperrt geblieben –
     * und reicht bis [wandMs]. Andere Abschnitte bleiben; gibt es keinen vorläufigen, ist es ein [wechsel].
     */
    fun umdeuten(v: Sperrverlauf, lage: Sperrlage, wandMs: Long): Sperrverlauf {
        val o = v.offen
        if (o == null || o.lage != Sperrlage.VORLAEUFIG) return wechsel(v, lage, wandMs)
        return Sperrverlauf(v.abschnitte.dropLast(1) + o.copy(lage = lage, bisMs = maxOf(o.bisMs, wandMs)))
    }

    /**
     * Bestätigen (Stapel, Wächterlauf): der offene Abschnitt reicht bis [wandMs]; ist er vorläufig und das Gerät
     * jetzt gesperrt ([gesperrt]), gilt er als gesperrt. Ohne offenen Abschnitt unverändert.
     */
    fun bestaetigen(v: Sperrverlauf, wandMs: Long, gesperrt: Boolean?): Sperrverlauf {
        val o = v.offen ?: return v
        val lage = if (o.lage == Sperrlage.VORLAEUFIG && gesperrt == true) Sperrlage.GESPERRT else o.lage
        return Sperrverlauf(v.abschnitte.dropLast(1) + o.copy(lage = lage, bisMs = maxOf(o.bisMs, wandMs)))
    }

    /**
     * Signal „Bildschirm aus“ um [t]: gesperrt (sofort gesperrt) bzw. **vorläufig** – wie die Sperrphase der
     * Sensorwache beginnt die Phase mit dem Ausschalten; ob wirklich gesperrt wurde, klärt das nächste Einschalten bzw.
     * Entsperren.
     */
    fun bildschirmAus(v: Sperrverlauf, t: Long, gesperrt: Boolean?): Sperrverlauf =
        wechsel(v, if (gesperrt == true) Sperrlage.GESPERRT else Sperrlage.VORLAEUFIG, t)

    /**
     * Signal „Bildschirm an“ um [t]: gesperrt ⇒ der vorläufige Abschnitt war eine Sperrphase (sie läuft weiter bis zum
     * Entsperren); nicht gesperrt ⇒ kurz aus und wieder an ohne Sperre (Sperrverzögerung, Smart Lock): entsperrt.
     * Nicht lesbar ⇒ unverändert (bleibt unklar).
     */
    fun bildschirmAn(v: Sperrverlauf, t: Long, gesperrt: Boolean?): Sperrverlauf {
        val lage = v.offen?.lage
        return when (gesperrt) {
            true -> if (lage == Sperrlage.ENTSPERRT) {
                wechsel(v, Sperrlage.GESPERRT, t)
            } else {
                umdeuten(v, Sperrlage.GESPERRT, t)
            }
            false -> if (lage == Sperrlage.VORLAEUFIG) {
                umdeuten(v, Sperrlage.ENTSPERRT, t)
            } else {
                wechsel(v, Sperrlage.ENTSPERRT, t)
            }
            null -> v
        }
    }

    /**
     * Signal „Entsperrt“ (`USER_PRESENT`) um [t]: ein vorläufiger Abschnitt war bei sicherer Displaysperre ([sicher])
     * gesperrt, sonst nie; danach entsperrt.
     */
    fun entsperrt(v: Sperrverlauf, t: Long, sicher: Boolean?): Sperrverlauf {
        val geklaert = if (v.offen?.lage == Sperrlage.VORLAEUFIG) {
            umdeuten(v, if (sicher == true) Sperrlage.GESPERRT else Sperrlage.ENTSPERRT, t)
        } else {
            v
        }
        return wechsel(geklaert, Sperrlage.ENTSPERRT, t)
    }

    /**
     * Den Zeitraum [vonMs]..[bisMs] mit [lage] überschreiben (Debug-Befehl „gesperrt vortäuschen“, Tests): überlappende
     * Abschnitte werden gekürzt bzw. geteilt, der neue ist geschlossen; ein offener jüngster Abschnitt bleibt offen.
     */
    fun ueberschreiben(v: Sperrverlauf, vonMs: Long, bisMs: Long, lage: Sperrlage): Sperrverlauf {
        if (bisMs < vonMs) return v
        val teile = v.abschnitte.flatMap { a ->
            when {
                a.bisMs < vonMs || a.vonMs > bisMs -> listOf(a)
                else -> listOfNotNull(
                    a.copy(bisMs = vonMs, offen = false).takeIf { a.vonMs < vonMs },
                    a.copy(vonMs = bisMs, bisMs = maxOf(a.bisMs, bisMs)).takeIf { a.bisMs > bisMs || a.offen },
                )
            }
        }
        val neu = teile + Sperrabschnitt(vonMs, bisMs, lage)
        return Sperrverlauf(neu.sortedWith(compareBy({ it.vonMs }, { it.offen })))
    }

    /** Fenster: nichts vor `jetzt − 48 h`, nichts jenseits von `jetzt + 1 Tag`, höchstens [HOECHST_ABSCHNITTE]. */
    fun beschneiden(v: Sperrverlauf, jetztMs: Long): Sperrverlauf {
        val grenze = jetztMs - AUFBEWAHRUNG_MS
        val zukunft = jetztMs + TAG_MS
        return Sperrverlauf(
            v.abschnitte.filter { it.bisMs >= grenze && it.vonMs <= zukunft && it.vonMs <= it.bisMs }
                .sortedBy { it.vonMs }.takeLast(HOECHST_ABSCHNITTE),
        )
    }

    /** Lage um [t]; `null` = kein Abschnitt (unbekannt). Ein Wechselzeitpunkt gehört zum neuen Abschnitt. */
    fun lage(v: Sperrverlauf, t: Long): Sperrlage? =
        v.abschnitte.lastOrNull { it.vonMs <= t && t <= it.bisMs }?.lage

    /**
     * Beginn der gesperrten Phase um [t] (zusammenhängende gesperrte Abschnitte ohne Lücke gehören zu einer Phase);
     * `null` = um [t] nicht sicher gesperrt.
     */
    fun phase(v: Sperrverlauf, t: Long): Long? {
        val i = v.abschnitte.indexOfLast { it.vonMs <= t && t <= it.bisMs }
        if (i < 0 || v.abschnitte[i].lage != Sperrlage.GESPERRT) return null
        var beginn = i
        while (beginn > 0) {
            val davor = v.abschnitte[beginn - 1]
            if (davor.lage != Sperrlage.GESPERRT || davor.bisMs != v.abschnitte[beginn].vonMs) break
            beginn--
        }
        return v.abschnitte[beginn].vonMs
    }
}

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): Lage zu einem Zeitpunkt** aus dem [verlauf] (zuerst) und – für Lücken – der
 * Entsperr-Chronik [chronik] (Keyguard-Tags `KEYGUARD_SECURED`/`KEYGUARD_DISMISSED`): dort gilt eine Zeit nur als
 * gesperrt, wenn sie **eingeklammert** ist (zuletzt gesperrt, danach entsperrt); eine Zeit nach dem letzten Eintrag ist
 * unbekannt (die Chronik kommt verzögert). **Unklare Lage zählt nicht** (`null`).
 */
class Sperrzuordnung(private val verlauf: Sperrverlauf, chronik: List<Entsperrung> = emptyList()) {
    private val wechsel: List<Entsperrung> = chronik
        .filter { it.art == Entsperrart.GESPERRT || it.art == Entsperrart.ENTSPERRT }
        .sortedBy { it.wandMs }

    /** `true` = gesperrt, `false` = entsperrt, `null` = unklar. */
    fun gesperrt(t: Long): Boolean? = when (Sperrverlaeufe.lage(verlauf, t)) {
        Sperrlage.GESPERRT -> true
        Sperrlage.ENTSPERRT -> false
        Sperrlage.VORLAEUFIG -> null
        null -> klammer(t)?.let { it.art == Entsperrart.GESPERRT }
    }

    /** Beginn der gesperrten Phase um [t] (Wanduhr) – die Phase zählt Ereignisse je App; `null` = nicht gesperrt. */
    fun phase(t: Long): Long? = when {
        Sperrverlaeufe.lage(verlauf, t) != null -> Sperrverlaeufe.phase(verlauf, t)
        else -> klammer(t)?.takeIf { it.art == Entsperrart.GESPERRT }?.wandMs
    }

    /** Der Chronik-Eintrag vor [t], wenn [t] zwischen zwei **verschiedenen** Wechseln liegt; sonst `null`. */
    private fun klammer(t: Long): Entsperrung? {
        val i = wechsel.indexOfLast { it.wandMs <= t }
        if (i < 0 || i + 1 >= wechsel.size) return null
        val vorher = wechsel[i]
        return vorher.takeIf { it.art != wechsel[i + 1].art }
    }

    companion object {
        /** Ohne Wissen: alles unklar (Tests, inaktive Auswertung). */
        val UNKLAR: Sperrzuordnung = Sperrzuordnung(Sperrverlauf())
    }
}
