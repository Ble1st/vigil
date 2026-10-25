package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.ANRUF
import de.ble1st.vigil.kern.ereignis.AUFNAHMEQUELLE
import de.ble1st.vigil.kern.ereignis.BILDSCHIRM
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.SEKUNDEN
import de.ble1st.vigil.kern.ereignis.STUMM
import de.ble1st.vigil.kern.ereignis.WERT_AN
import de.ble1st.vigil.kern.ereignis.WERT_AUS
import de.ble1st.vigil.kern.ereignis.WERT_JA
import de.ble1st.vigil.kern.ereignis.WERT_NEIN
import de.ble1st.vigil.kern.ereignis.WERT_UNBEKANNT

// ---------------------------------------------------------------------------------------------------------------
// F-Kamera/Mikrofon bei Sperre (1.1.0, Nutzerauftrag 25.10.2026, Vorschlag Nr. 14)
// ---------------------------------------------------------------------------------------------------------------

/** **F-Kamera/Mikrofon bei Sperre (1.1.0):** die beiden Sensoren. [kuerzel] steht in der Grundlinie (nie ändern). */
enum class Sensor(val titel: String, val kuerzel: String) {
    KAMERA("Kamera", "k"),
    MIKROFON("Mikrofon", "m"),
}

/**
 * **F-Kamera/Mikrofon bei Sperre (1.1.0): lesbares Etikett der Aufnahmequelle.** Die Wache (`:laufzeit/Sensorwache`)
 * ordnet `AudioRecordingConfiguration.getClientAudioSource()` bzw. `CameraCharacteristics.LENS_FACING` zu – nie eine
 * rohe Plattform-Konstante in Nutzlast oder Anzeige. [text] ist der Kern-Wert (die Oberfläche übersetzt ihn), der Name
 * steht in der Grundlinie (nie umbenennen).
 */
enum class Aufnahmequelle(val sensor: Sensor, val text: String) {
    STANDARD(Sensor.MIKROFON, "Standard-Mikrofon"),
    MIKROFON(Sensor.MIKROFON, "Mikrofon"),
    VIDEOAUFNAHME(Sensor.MIKROFON, "Ton einer Videoaufnahme"),
    SPRACHERKENNUNG(Sensor.MIKROFON, "Spracherkennung"),
    SPRACHKOMMUNIKATION(Sensor.MIKROFON, "Sprachkommunikation"),
    UNBEARBEITET(Sensor.MIKROFON, "unbearbeitetes Mikrofon"),
    LIVEAUFNAHME(Sensor.MIKROFON, "Live-Aufnahme"),
    ANRUFTON(Sensor.MIKROFON, "Anrufton"),
    ANDERE(Sensor.MIKROFON, "andere Aufnahmequelle"),
    RUECKKAMERA(Sensor.KAMERA, "Rückkamera"),
    FRONTKAMERA(Sensor.KAMERA, "Frontkamera"),
    EXTERNE_KAMERA(Sensor.KAMERA, "externe Kamera"),
    KAMERA(Sensor.KAMERA, "Kamera"),
}

/**
 * **F-Kamera/Mikrofon bei Sperre: Belegung eines Sensors** laut Wache (Rückrufe, kein Abfragen).
 *
 * @property belegt Kamera: mindestens eine Kamera „nicht verfügbar“ (`onCameraUnavailable`); Mikrofon: mindestens eine
 *   aktive Aufnahme (`AudioRecordingCallback`). Vigil selbst öffnet nie eine Kamera und nimmt nie auf – jede Belegung
 *   ist fremd.
 * @property seitLaufMs seit wann der jetzige Zustand gilt (`elapsedRealtime`): belegt ⇒ Beginn, frei ⇒ Ende.
 * @property bekannt der Übergang kam als Rückruf; `false` = schon bei der Anmeldung so (**Grundlinie**: Beginn
 *   unbekannt, gezählt ab der Anmeldung).
 * @property quellen Etiketten (Kamera: Ausrichtung; Mikrofon: Aufnahmequelle).
 * @property stumm nur Mikrofon: **jede** aktive Aufnahme ist vom System stummgeschaltet (`isClientSilenced`).
 * @property bereit **I-1 (Feature-Test 1, 1.1.1):** der Ist bei der Anmeldung ist schon gemeldet (Kamera: jede Kamera
 *   hatte ihren ersten Rückruf). `false` ⇒ [belegt] ist noch unbekannt: der Bewerter lässt den Sensor in diesem Lauf
 *   aus (eine offene Sitzung bleibt offen), und der Erstlauf setzt noch keine Grundlinie.
 */
data class Sensorbelegung(
    val belegt: Boolean,
    val seitLaufMs: Long,
    val bekannt: Boolean = true,
    val quellen: List<Aufnahmequelle> = emptyList(),
    val stumm: Boolean = false,
    val bereit: Boolean = true,
)

/**
 * **F-Kamera/Mikrofon bei Sperre: was der Leser sieht.** `null` = nicht lesbar.
 *
 * @property gesperrt `KeyguardManager.isDeviceLocked`.
 * @property bildschirmAus `!PowerManager.isInteractive`.
 * @property phaseSeitLaufMs Beginn der Sperrphase laut Wache (Bildschirm aus, danach gesperrt; bis zum Entsperren).
 * @property phaseBekannt die Wache hat das Ausschalten gesehen; `false` = bei der Anmeldung schon gesperrt.
 * @property ausSeitLaufMs Bildschirm aus seit (Wache); `null` = an.
 * @property ausBekannt die Wache hat das Ausschalten gesehen; `false` = bei der Anmeldung schon aus (Beginn unbekannt).
 * @property anruf `TelecomManager.isInCall` (auch VoIP-Apps mit eigenem ConnectionService).
 * @property mikrofonStumm Mikrofon systemweit stumm: Restriktion `no_unmute_microphone` (Zugabe „Mikrofon bei Sperre“
 *   der Diebstahl-Sperre) oder `AudioManager.isMicrophoneMute`.
 * @property boot `BOOT_COUNT` (−1 = unbekannt) – trennt Phasen und Sitzungen über einen Geräteneustart.
 */
data class Sensorlage(
    val kamera: Sensorbelegung?,
    val mikrofon: Sensorbelegung?,
    val gesperrt: Boolean?,
    val bildschirmAus: Boolean?,
    val phaseSeitLaufMs: Long?,
    val phaseBekannt: Boolean = true,
    val ausSeitLaufMs: Long? = null,
    val ausBekannt: Boolean = true,
    val anruf: Boolean? = null,
    val mikrofonStumm: Boolean? = null,
    val boot: Long = -1L,
) {
    fun belegung(s: Sensor): Sensorbelegung? = if (s == Sensor.KAMERA) kamera else mikrofon

    /** I-1 (1.1.1): jeder lesbare Sensor hat seinen Ist bei der Anmeldung gemeldet ([Sensorbelegung.bereit]). */
    val bereit: Boolean get() = kamera?.bereit != false && mikrofon?.bereit != false
}

/** F-Kamera/Mikrofon bei Sperre: eine fällige Meldung. [sekunden] = Dauer der für die Stufe maßgeblichen Strecke. */
data class Sensormeldung(
    val sensor: Sensor,
    val stufe: Meldestufe,
    val bildschirmAus: Boolean,
    val sekunden: Long,
    val anruf: Boolean?,
    val stumm: Boolean?,
    val quellen: List<Aufnahmequelle>,
)

/** F-Kamera/Mikrofon bei Sperre: beendete Sitzung (Zustandszeile); [neustart] = durch einen Gerätestart beendet. */
data class Sitzungsende(val eintrag: Sitzungseintrag, val neustart: Boolean = false)

/**
 * F-Kamera/Mikrofon bei Sperre: Ergebnis einer Bewertung.
 *
 * @property geaendert die Grundlinie unterscheidet sich von der alten (nur dann schreiben).
 * @property pruefenInMs die nächste Schwelle (Entprellung, 2 min) bzw. die nächste Sperr-Nachprüfung – in so vielen ms
 *   erneut bewerten (einmaliger Zeitgeber, kein Takt).
 */
data class Sensorbefund(
    val grundlinie: Grundlinie,
    val ersterLauf: Boolean,
    val meldungen: List<Sensormeldung>,
    val beendet: List<Sitzungsende>,
    val pruefenInMs: Long?,
    val geaendert: Boolean,
)

/**
 * **F-Kamera/Mikrofon bei Sperre (1.1.0): Bewerter** (rein). Bewertet wird der Teil einer Belegung, der bei gesperrtem
 * Gerät liegt (Beginn bei der Sperre oder Fortdauer nach dem Sperren):
 *
 * * **Kamera:** ab [KAMERA_MS] (3 s) am Stück bei Sperre – Bildschirm aus ⇒ **GEFAHR**, Bildschirm an (Kamera am
 *   Sperrbildschirm) ⇒ HINWEIS.
 * * **Mikrofon:** ab [MIKROFON_MS] (15 s) – Bildschirm aus ⇒ **WARNUNG**, länger als [MIKROFON_GEFAHR_MS] (2 min) bei
 *   ausgeschaltetem Bildschirm ⇒ **GEFAHR**, Bildschirm an (Assistent am Sperrbildschirm) ⇒ HINWEIS. Stummgeschaltet
 *   (Zugabe „Mikrofon bei Sperre“, System stumm, jede Aufnahme `isClientSilenced`) ⇒ eine Stufe milder. Läuft ein
 *   Anruf (`isInCall`) und ist nur das Mikrofon belegt ⇒ **keine Meldung**; danach zählt das Mikrofon erst ab dem
 *   ersten Lauf ohne Anruf neu. Der Audio-Modus zählt bewusst nicht (jede App kann ihn setzen).
 * * Entprellung: Hotword-Blitze und kurze Systemzugriffe erreichen die Schwellen nicht.
 * * **Keine Doppelmeldung:** je Sensor und Sperrphase höchstens eine Meldung; eine höhere Stufe darf nachmelden
 *   ([Sperrphase.gemeldet]). Phase und offene Sitzungen stehen in der Grundlinie – nach einem Prozess-Neustart setzt
 *   der Lauf dieselbe Phase und Sitzung fort (gleicher `BOOT_COUNT`), nach einem Geräteneustart beginnt alles neu.
 * * **Grundlinie (TOFU):** der erste Lauf meldet nichts (übernimmt den Ist samt erreichter Stufe); der Ist bei der
 *   Anmeldung der Wache zählt ab der Anmeldung (Beginn unbekannt), nie als eigene Meldung.
 * * Ende einer Sitzung (frei, entsperrt, Geräteneustart) ⇒ nur eine Zustandszeile mit der Dauer, keine Meldung.
 *
 * Gerät **nicht** gesperrt (auch Smart Lock): nichts zählt. Bildschirm aus, aber noch nicht gesperrt
 * (Sperrverzögerung) und ein Sensor belegt ⇒ einmalige Nachprüfungen an den üblichen Sperrverzögerungen
 * ([SPERR_NACHPRUEFUNG_S]); die Sperre beginnt dann mit dem Ausschalten des Bildschirms.
 */
object SensorBewerter {
    const val KAMERA_MS: Long = 3_000L
    const val MIKROFON_MS: Long = 15_000L
    const val MIKROFON_GEFAHR_MS: Long = 120_000L

    /** Zugabe auf jede Schwelle (der Zeitgeber feuert sicher nach ihr). */
    const val ZUGABE_MS: Long = 500L

    /** Höchstens so viele beendete Sitzungen in der Liste (älteste zuerst heraus). */
    const val HOECHSTENS: Int = 20

    /** Beendete Sitzungen fallen nach 30 Tagen aus der Liste. */
    const val AUFBEWAHREN_MS: Long = 30L * 24 * 60 * 60_000L

    /** Sperrverzögerungen (s nach dem Ausschalten), an denen ein belegter Sensor bei noch offenem Gerät nachprüft. */
    val SPERR_NACHPRUEFUNG_S: List<Long> = listOf(6L, 16L, 31L, 61L, 121L, 301L, 601L, 1_801L)

    fun schwelle(s: Sensor): Long = if (s == Sensor.KAMERA) KAMERA_MS else MIKROFON_MS

    fun bewerten(alt: Grundlinie?, l: Sensorlage, wandMs: Long, laufMs: Long): Sensorbefund =
        Bewertung(alt, l, wandMs, laufMs).ergebnis()

    /** Rohe Stufe (vor „stumm“) und ob sie aus der Regel „Bildschirm aus“ kommt. */
    internal fun rohstufe(s: Sensor, zaehlMs: Long, ausMs: Long): Pair<Meldestufe, Boolean>? = when {
        s == Sensor.KAMERA && ausMs >= KAMERA_MS -> Meldestufe.GEFAHR to true
        s == Sensor.KAMERA && zaehlMs >= KAMERA_MS -> Meldestufe.HINWEIS to false
        s == Sensor.KAMERA -> null
        ausMs > MIKROFON_GEFAHR_MS -> Meldestufe.GEFAHR to true
        ausMs >= MIKROFON_MS -> Meldestufe.WARNUNG to true
        zaehlMs >= MIKROFON_MS -> Meldestufe.HINWEIS to false
        else -> null
    }

    /** Eine Stufe milder (stummgeschaltetes Mikrofon): GEFAHR → WARNUNG → HINWEIS. */
    fun milder(s: Meldestufe): Meldestufe = when (s) {
        Meldestufe.GEFAHR -> Meldestufe.WARNUNG
        else -> Meldestufe.HINWEIS
    }
}

/** Ein Bewertungslauf mit veränderlichem Zwischenstand (rein; nur [SensorBewerter.bewerten] baut ihn). */
private class Bewertung(
    private val alt: Grundlinie?,
    private val l: Sensorlage,
    private val wandMs: Long,
    private val laufMs: Long,
) {
    private val namen = alt?.namen.orEmpty()
    private var phase: Sperrphase? = namen[SensorWaechter.PHASE]?.let(Sperrphase::lesen)
    private val offen: MutableMap<Sensor, Sitzungseintrag> = Sensor.entries.mapNotNull { s ->
        namen[SensorWaechter.offen(s)]?.let(Sitzungseintrag::lesen)?.let { s to it }
    }.toMap().toMutableMap()
    private val liste: MutableMap<String, Sitzungseintrag> = namen.filterKeys { it.startsWith(SensorWaechter.LISTE) }
        .mapNotNull { (k, t) -> Sitzungseintrag.lesen(t)?.let { k to it } }.toMap().toMutableMap()
    private val meldungen = mutableListOf<Sensormeldung>()
    private val beendet = mutableListOf<Sitzungsende>()
    private var pruefen: Long? = null

    fun ergebnis(): Sensorbefund {
        geraetestart()
        val gesperrt = l.gesperrt ?: (l.bildschirmAus == true)
        if (gesperrt) {
            phaseOeffnen()
            Sensor.entries.forEach(::sensor)
        } else {
            phaseSchliessen(laufMs)
            sperrNachpruefung()
        }
        val g = grundlinie()
        return Sensorbefund(g, alt == null, meldungen, beendet, pruefen, g != alt)
    }

    /**
     * Ein anderer `BOOT_COUNT` (oder eine Laufzeit vor dem gespeicherten Beginn – `elapsedRealtime` beginnt nach einem
     * Neustart bei 0): Phase und offene Sitzungen gehörten zum vorigen Gerätestart.
     */
    private fun geraetestart() {
        phase?.let { p -> if (p.boot != l.boot || p.seitLaufMs > laufMs) phase = null }
        offen.filterValues { it.boot != l.boot || it.sensorSeitLaufMs > laufMs }
            .forEach { (s, e) -> schliessen(s, e, null, neustart = true) }
    }

    private fun phaseOeffnen() {
        val seit = l.phaseSeitLaufMs ?: laufMs
        val p = phase
        val fort = p?.takeIf { !l.phaseBekannt || it.seitLaufMs == seit }
        if (p != null && fort == null) {
            // Eine neue Phase (die Wache sah das Ausschalten): eine alte endete mit einem nicht gesehenen Entsperren.
            offen.toMap().forEach { (s, e) -> schliessen(s, e, null) }
        }
        // Bildschirm aus seit: bei unbekanntem Beginn (Prozess-Neustart) der gespeicherte, sonst der der Wache.
        val aus = when {
            l.bildschirmAus != true -> null
            !l.ausBekannt && fort?.ausSeitLaufMs != null -> minOf(fort.ausSeitLaufMs, l.ausSeitLaufMs ?: laufMs)
            else -> l.ausSeitLaufMs ?: laufMs
        }
        phase = fort?.copy(seitLaufMs = minOf(fort.seitLaufMs, seit), ausSeitLaufMs = aus)
            ?: Sperrphase(l.boot, seit, ausSeitLaufMs = aus)
    }

    /**
     * Sperrphase zu Ende (entsperrt): offene Sitzungen enden jetzt – ein schon freier Sensor beim Freiwerden (I-1:
     * nur, wenn sein Ist schon gemeldet ist).
     */
    private fun phaseSchliessen(ende: Long) {
        offen.toMap().forEach { (s, e) ->
            schliessen(s, e, l.belegung(s)?.takeIf { !it.belegt && it.bereit }?.seitLaufMs ?: ende)
        }
        phase = null
    }

    /** Bildschirm aus, noch nicht gesperrt, ein Sensor belegt: einmal nach der nächsten üblichen Sperrverzögerung. */
    private fun sperrNachpruefung() {
        val aus = l.ausSeitLaufMs?.takeIf { l.bildschirmAus == true } ?: return
        if (Sensor.entries.none { l.belegung(it)?.belegt == true }) return
        val vergangen = laufMs - aus
        SensorBewerter.SPERR_NACHPRUEFUNG_S.map { it * MS }.firstOrNull { it > vergangen }
            ?.let { vormerken(it - vergangen) }
    }

    private fun sensor(s: Sensor) {
        // I-1 (1.1.1): Ist noch nicht gemeldet ⇒ in diesem Lauf nichts entscheiden (keine Sitzung endet oder beginnt).
        val b = l.belegung(s)?.takeIf { it.bereit } ?: return
        val e = offen[s]
        if (!b.belegt) {
            if (e != null) schliessen(s, e, b.seitLaufMs)
            return
        }
        // Dieselbe Sitzung (gleicher Gerätestart; Beginn gleich oder – nach einem Prozess-Neustart – unbekannt)?
        val fort = e?.takeIf { (!b.bekannt || it.sensorSeitLaufMs == b.seitLaufMs) }
        if (e != null && fort == null) schliessen(s, e, null)
        val sensorSeit = fort?.let { minOf(it.sensorSeitLaufMs, b.seitLaufMs) } ?: b.seitLaufMs
        val p = checkNotNull(phase)
        val sperrSeit = maxOf(sensorSeit, p.seitLaufMs)
        val basis = fort ?: Sitzungseintrag(s, wandMs, 0L, boot = l.boot)
        bewerten(s, b, basis.copy(sensorSeitLaufMs = sensorSeit, sperrSeitLaufMs = sperrSeit), p)
    }

    @Suppress("CyclomaticComplexMethod") // eine Bedingung je Regel (Anruf, stumm, Schwelle, Steigerung)
    private fun bewerten(s: Sensor, b: Sensorbelegung, basis: Sitzungseintrag, p: Sperrphase) {
        val anrufJetzt = l.anruf == true
        // Ausnahme Anruf: nur das Mikrofon belegt (ist die Kamera zugleich belegt, gilt sie nicht).
        val ausnahme = s == Sensor.MIKROFON && anrufJetzt && l.kamera?.belegt != true
        val nachAnruf = when {
            ausnahme -> null
            basis.ausnahme -> basis.nachAnrufLaufMs ?: laufMs
            else -> basis.nachAnrufLaufMs
        }
        val zaehl = maxOf(basis.sperrSeitLaufMs, nachAnruf ?: basis.sperrSeitLaufMs)
        val sperrMs = laufMs - basis.sperrSeitLaufMs
        val zaehlMs = laufMs - zaehl
        val ausMs = p.ausSeitLaufMs?.let { laufMs - maxOf(zaehl, it) } ?: 0L
        val stumm = if (s == Sensor.MIKROFON) stumm(b) else null
        val roh = SensorBewerter.rohstufe(s, zaehlMs, ausMs)
        val stufe = roh?.first?.let { if (stumm == true) SensorBewerter.milder(it) else it }.takeUnless { ausnahme }
        val vorher = p.gemeldet[s]
        // Höher als in dieser Phase schon gemeldet? Der erste Lauf (TOFU) übernimmt die Stufe ohne Meldung.
        val neu = stufe?.takeIf { vorher == null || it > vorher }
        if (neu != null) phase = p.copy(gemeldet = p.gemeldet + (s to neu))
        val gemeldet = neu?.takeIf { alt != null }
        val quellen = (basis.quellen + b.quellen).distinct().sorted()
        if (gemeldet != null) {
            val sek = (if (roh?.second == true) ausMs else zaehlMs) / MS
            meldungen += Sensormeldung(s, gemeldet, roh?.second == true, sek, l.anruf, stumm, quellen)
        }
        offen[s] = basis.copy(
            beginnWandMs = wandMs - sperrMs,
            sekunden = sperrMs / MS,
            aus = basis.aus || ausMs >= SensorBewerter.schwelle(s),
            anruf = when {
                anrufJetzt || basis.anruf == true -> true
                l.anruf == null -> null
                else -> false
            },
            stumm = stumm,
            stufe = gemeldet?.let { g -> basis.stufe?.let { maxOf(it, g) } ?: g } ?: basis.stufe,
            ausnahme = basis.ausnahme || ausnahme,
            quellen = quellen,
            gezaehlt = basis.gezaehlt || sperrMs >= SensorBewerter.schwelle(s),
            nachAnrufLaufMs = nachAnruf,
        )
        if (!ausnahme) naechsteSchwelle(s, zaehlMs, ausMs, phase?.gemeldet?.get(s), stumm == true)
    }

    /** Stumm: Restriktion bzw. System stumm, oder jede Aufnahme vom System stummgeschaltet; sonst unbekannt/nein. */
    private fun stumm(b: Sensorbelegung): Boolean? = when {
        l.mikrofonStumm == true || b.stumm -> true
        l.mikrofonStumm == null -> null
        else -> false
    }

    /** Die nächste Schwelle, deren Stufe höher wäre als die schon gemeldete – als einmaliger Zeitgeber. */
    private fun naechsteSchwelle(s: Sensor, zaehlMs: Long, ausMs: Long, gemeldet: Meldestufe?, stumm: Boolean) {
        val aus = l.bildschirmAus == true
        val kandidaten = if (s == Sensor.KAMERA) {
            listOf(
                (SensorBewerter.KAMERA_MS - zaehlMs) to Meldestufe.HINWEIS,
                (if (aus) SensorBewerter.KAMERA_MS - ausMs else -1L) to Meldestufe.GEFAHR,
            )
        } else {
            fun eff(m: Meldestufe) = if (stumm) SensorBewerter.milder(m) else m
            listOf(
                (SensorBewerter.MIKROFON_MS - zaehlMs) to Meldestufe.HINWEIS,
                (if (aus) SensorBewerter.MIKROFON_MS - ausMs else -1L) to eff(Meldestufe.WARNUNG),
                (if (aus) SensorBewerter.MIKROFON_GEFAHR_MS + 1 - ausMs else -1L) to eff(Meldestufe.GEFAHR),
            )
        }
        kandidaten.filter { (ms, stufe) -> ms >= 0 && (gemeldet == null || stufe > gemeldet) }
            .minOfOrNull { it.first }?.let { vormerken(it + SensorBewerter.ZUGABE_MS) }
        // I-2 (Feature-Test 1, 1.1.1): auch eine Sitzung, deren Stufe in dieser Phase schon gemeldet ist, wird ab der
        // Schwelle gezählt (Liste, Zustand, Wochenzahl) – einmal nachprüfen, sobald sie die Schwelle erreicht.
        val gezaehlt = offen[s]?.gezaehlt == true
        if (!gezaehlt && zaehlMs < SensorBewerter.schwelle(s)) {
            vormerken(SensorBewerter.schwelle(s) - zaehlMs + SensorBewerter.ZUGABE_MS)
        }
    }

    private fun vormerken(ms: Long) {
        pruefen = minOf(pruefen ?: ms, ms)
    }

    /**
     * Sitzung beenden: gezählt ⇒ in die Liste (Dauer bis [ende], sonst die zuletzt bewertete) und eine Zeile.
     *
     * **I-2 (Feature-Test 1, 1.1.1):** „gezählt“ entscheidet auch das Ende selbst – eine Sitzung über der Schwelle, die
     * kein Lauf über der Schwelle sah (zweite Sitzung derselben Sperrphase unterhalb der gemeldeten Stufe: kein
     * Zeitgeber für ihre Schwelle), wurde bisher verworfen. Sie kommt jetzt mit Endzeile in Liste und Wochenzahl,
     * „nicht gemeldet“ (keine Mitteilung); „bei ausgeschaltetem Bildschirm“ ebenso nach dem Ende bestimmt.
     */
    private fun schliessen(s: Sensor, e: Sitzungseintrag, ende: Long?, neustart: Boolean = false) {
        offen.remove(s)
        val bisEnde = ende?.takeIf { it >= e.sperrSeitLaufMs }
        val sekBisEnde = bisEnde?.let { (it - e.sperrSeitLaufMs) / MS }
        val schwelle = SensorBewerter.schwelle(s)
        val dauerMs = bisEnde?.let { it - e.sperrSeitLaufMs } ?: (e.sekunden * MS)
        if (!e.gezaehlt && dauerMs < schwelle) return
        val ausSeit = phase?.ausSeitLaufMs
        val zaehlSeit = maxOf(e.sperrSeitLaufMs, e.nachAnrufLaufMs ?: e.sperrSeitLaufMs)
        val ausMs = if (bisEnde != null && ausSeit != null) bisEnde - maxOf(zaehlSeit, ausSeit) else 0L
        val fertig = e.copy(
            sekunden = maxOf(sekBisEnde ?: e.sekunden, e.sekunden),
            offen = false,
            gezaehlt = true,
            aus = e.aus || ausMs >= schwelle,
        )
        liste[fertig.listenschluessel] = fertig
        beendet += Sitzungsende(fertig, neustart)
    }

    private fun grundlinie(): Grundlinie {
        val grenze = wandMs - SensorBewerter.AUFBEWAHREN_MS
        val behalten = liste.filterValues { it.beginnWandMs >= grenze }.toSortedMap().entries.toList()
            .takeLast(SensorBewerter.HOECHSTENS).associate { it.key to it.value }
        val eintraege = offen.mapKeys { SensorWaechter.offen(it.key) } + behalten
        val n = listOfNotNull(phase?.let { SensorWaechter.PHASE to it.text }).toMap() +
            eintraege.mapValues { it.value.text }
        val gemeldet = eintraege.filterValues { (it.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS }.keys
        val gesetzt = alt?.gesetztWandMs ?: wandMs
        return Grundlinie(n.keys.toSortedSet(), gemeldet.toSortedSet(), n.toSortedMap(), false, gesetzt)
    }

    private companion object {
        const val MS = 1_000L
    }
}

/**
 * **F-Kamera/Mikrofon bei Sperre (1.1.0): Wächter** (`Waechter.SENSOR_BEI_SPERRE`, Ereignisarten `KAMERA_BEI_SPERRE`/
 * `MIKROFON_BEI_SPERRE`). Leser `:waechter/SensorLeser` (Belegung aus `:laufzeit/Sensorwache`, Sperre, Bildschirm,
 * Anruf, stumm, `BOOT_COUNT`), Bewerter [SensorBewerter], Grundlinie in `waechter/grundlinien.json`.
 *
 * Auslöser: Rückrufe der Wache (Signal `SENSOR`, entprellt), Bildschirm aus/an, Entsperren, Audio-Modus (Anrufende),
 * Dienststart, 6 h und die vom Bewerter vorgemerkte nächste Schwelle ([nachpruefen]). Kamera und Mikrofon nicht lesbar
 * ⇒ **Ausfall**; ist nur einer nicht lesbar, wird der andere bewertet und der Lauf zählt als Ausfall.
 *
 * Grundlinie **vor** den Ereignissen gespeichert (nur wenn geändert): nach Prozess- oder Geräteneustart meldet dieselbe
 * Sitzung nicht erneut.
 *
 * **Stufenzuordnung:** läuft in jeder Stufe und schon während der Einführung – nur lesend, keine Gerätewirkung,
 * Rückrufe statt Abfragen; keine Katalog-ID, kein Schalter. **Reaktionen:** Standard nur Melden, wählbar nur die
 * Grundmenge (die App ist unbekannt, eine Paket-Reaktion gibt es nicht).
 */
class SensorWaechter(
    private val leser: WaechterLeser<Sensorlage>,
    private val u: Waechterumgebung,
    private val nachpruefen: (Long) -> Unit = {},
) : Waechterlauf {
    override val waechter: Waechter = Waechter.SENSOR_BEI_SPERRE

    override fun laufen(): Laufbericht = pruefen(runCatching { leser.lesen() }.getOrNull())

    /** Bewertet [lage] (öffentlich für den Debug-Befehl `sensor_sperre_test`: synthetische Lage, echte Pipeline). */
    fun pruefen(lage: Sensorlage?): Laufbericht {
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            lage == null || (lage.kamera == null && lage.mikrofon == null) ->
                u.ausfall(waechter, "Kamera und Mikrofon nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            // I-1 (Feature-Test 1, 1.1.1): die erste Grundlinie erst mit dem gemeldeten Ist beider Sensoren – sonst
            // wäre eine schon belegte Kamera „frei“ und meldete im nächsten Lauf als neue Sitzung.
            alle.von(waechter) == null && !lage.bereit -> Laufbericht(waechter, NICHT_BEREIT)
            else -> bewerten(lage, alle)
        }
    }

    private fun bewerten(lage: Sensorlage, alle: Grundlinien): Laufbericht {
        val b = SensorBewerter.bewerten(alle.von(waechter), lage, u.uhr.wandMs(), u.uhr.laufMs())
        val gespeichert = !b.geaendert || u.ablage.schreiben(alle.mit(waechter, b.grundlinie)).isSuccess
        if (b.ersterLauf) u.zustand(waechter, grundlinientext(lage))
        b.beendet.forEach { u.zustand(waechter, endzeile(it)) }
        b.meldungen.forEach { u.ereignis(ereignis(it)) }
        b.pruefenInMs?.let { ms -> runCatching { nachpruefen(ms) } }
        val bericht = Laufbericht(waechter, berichtstext(lage, b), b.meldungen.size)
        return when {
            !gespeichert -> u.ausfall(waechter, "Grundlinie nicht schreibbar")
            lage.kamera == null -> u.ausfall(waechter, "Kamera nicht lesbar")
            lage.mikrofon == null -> u.ausfall(waechter, "Mikrofon nicht lesbar")
            else -> bericht.also { u.gesundheit.erfolg(waechter) }
        }
    }

    private fun ereignis(m: Sensormeldung): Ereignis {
        val art = if (m.sensor == Sensor.KAMERA) Ereignisart.KAMERA_BEI_SPERRE else Ereignisart.MIKROFON_BEI_SPERRE
        val stumm = if (m.sensor == Sensor.MIKROFON) mapOf(STUMM to wert(m.stumm)) else emptyMap()
        val quelle = if (m.quellen.isEmpty()) emptyMap() else mapOf(AUFNAHMEQUELLE to quellentext(m.quellen))
        val nutzlast = mapOf(
            BILDSCHIRM to (if (m.bildschirmAus) WERT_AUS else WERT_AN),
            SEKUNDEN to m.sekunden.toString(),
            ANRUF to wert(m.anruf),
        ) + stumm + quelle
        return Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, m.stufe)
    }

    private fun berichtstext(lage: Sensorlage, b: Sensorbefund): String =
        "Kamera ${belegt(lage.kamera)}, Mikrofon ${belegt(lage.mikrofon)}, gesperrt ${lage.gesperrt}, " +
            "Bildschirm aus ${lage.bildschirmAus}, Anruf ${lage.anruf}, gemeldet ${b.meldungen.size}, " +
            "beendet ${b.beendet.size}" + (b.pruefenInMs?.let { ", nächste Prüfung in $it ms" } ?: "")

    companion object {
        /** Grundlinien-Schlüssel der offenen Sperrphase. */
        const val PHASE: String = "phase"

        /** I-1 (1.1.1): Text des Laufberichts, solange der Ist der Kamera noch fehlt (nur Log, nie Protokoll). */
        const val NICHT_BEREIT: String = "Kamera-Rückrufe noch nicht vollständig – Lauf folgt"

        /** Präfix der beendeten Sitzungen in der Grundlinie. */
        const val LISTE: String = "l"

        /** Grundlinien-Schlüssel der offenen Sitzung eines Sensors. */
        fun offen(s: Sensor): String = "offen-${s.kuerzel}"

        private const val MINUTE_S = 60L
        private const val STUNDE_S = 60L * MINUTE_S
        private const val WOCHE_MS = 7L * 24 * STUNDE_S * 1_000L

        /** Nutzlast-Wert eines Ja/Nein/unbekannt-Felds. */
        fun wert(b: Boolean?): String = when (b) {
            true -> WERT_JA
            false -> WERT_NEIN
            null -> WERT_UNBEKANNT
        }

        /** Die Etiketten der Quellen, mit „ · “ getrennt (die Oberfläche übersetzt jedes einzeln). */
        fun quellentext(q: List<Aufnahmequelle>): String = q.joinToString(" · ") { it.text }

        /** Dauer lesbar und sprachneutral: „45 s“, „2 min 5 s“, „1 h 3 min“. */
        fun dauer(sekunden: Long): String {
            val s = sekunden.coerceAtLeast(0L)
            return when {
                s < MINUTE_S -> "$s s"
                s < STUNDE_S -> "${s / MINUTE_S} min" + (s % MINUTE_S).let { if (it > 0) " $it s" else "" }
                else -> "${s / STUNDE_S} h" + ((s % STUNDE_S) / MINUTE_S).let { if (it > 0) " $it min" else "" }
            }
        }

        /** Zustandszeile der ersten Grundlinie: Belegung je Sensor. */
        fun grundlinientext(l: Sensorlage): String =
            "Grundlinie gesetzt: Kamera ${belegt(l.kamera)}, Mikrofon ${belegt(l.mikrofon)}"

        private fun belegt(b: Sensorbelegung?): String = when (b?.belegt) {
            true -> "belegt"
            false -> "frei"
            null -> "nicht lesbar"
        }

        /** Merkmale einer beendeten Sitzung für die Zustandszeile (je Eintrag eine Kern-Vorlage). */
        fun merkmale(e: Sitzungseintrag): List<String> = listOfNotNull(
            if (e.aus) BEI_AUS else NUR_BEI_AN,
            ANRUF_LIEF.takeIf { e.anruf == true },
            STUMMGESCHALTET.takeIf { e.stumm == true },
            when (e.stufe) {
                Meldestufe.GEFAHR -> GEMELDET_GEFAHR
                Meldestufe.WARNUNG -> GEMELDET_WARNUNG
                Meldestufe.HINWEIS -> ALS_HINWEIS
                null -> if (e.ausnahme) NICHT_GEMELDET_ANRUF else NICHT_GEMELDET
            },
        )

        /** Zustandszeile am Ende einer Sitzung bei Sperre (nur Protokoll, keine Meldung). */
        fun endzeile(ende: Sitzungsende): String {
            val e = ende.eintrag
            val wie = merkmale(e).joinToString(", ")
            val d = dauer(e.sekunden)
            return if (ende.neustart) {
                "${e.sensor.titel} bei Sperre: Sitzung endete mit dem Neustart, zuletzt nach $d ($wie)"
            } else {
                "${e.sensor.titel} bei Sperre: Sitzung beendet nach $d ($wie)"
            }
        }

        /** Alle Sitzungen der Grundlinie (offene gezählte und beendete), neueste zuerst. */
        fun sitzungen(g: Grundlinie?): List<Sitzungseintrag> = g?.namen.orEmpty()
            .filterKeys { it.startsWith(LISTE) || it.startsWith("offen-") }.values
            .mapNotNull(Sitzungseintrag::lesen).filter { it.gezaehlt }
            .sortedByDescending { it.beginnWandMs }

        /**
         * Wochenbericht-Zeile (`Berichtdienst`): Zahl und Gesamtdauer der Sitzungen bei Sperre je Sensor in den
         * letzten 7 Tagen – `null`, wenn es keine gab (die Meldungen selbst zählt der Bericht über ihre Titel).
         */
        fun wochenzeile(g: Grundlinie?, jetztWandMs: Long): String? {
            val woche = sitzungen(g).filter { it.beginnWandMs >= jetztWandMs - WOCHE_MS }
            val teile = Sensor.entries.mapNotNull { s ->
                val je = woche.filter { it.sensor == s }
                if (je.isEmpty()) null else "${s.titel} ${je.size}× (zusammen ${dauer(je.sumOf { it.sekunden })})"
            }
            return if (teile.isEmpty()) null else "Sitzungen der letzten 7 Tage: ${teile.joinToString(", ")}"
        }

        const val BEI_AUS: String = "bei ausgeschaltetem Bildschirm"
        const val NUR_BEI_AN: String = "nur bei eingeschaltetem Bildschirm"
        const val ANRUF_LIEF: String = "während eines Anrufs"
        const val STUMMGESCHALTET: String = "Mikrofon stummgeschaltet"
        const val GEMELDET_GEFAHR: String = "als Gefahr gemeldet"
        const val GEMELDET_WARNUNG: String = "als Warnung gemeldet"
        const val ALS_HINWEIS: String = "als Hinweis protokolliert"
        const val NICHT_GEMELDET_ANRUF: String = "nicht gemeldet (Anruf)"
        const val NICHT_GEMELDET: String = "nicht gemeldet"
    }
}
