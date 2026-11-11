package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.modell.Nachweisquelle
import de.ble1st.vigil.kern.ports.Pfeffer
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.ports.Zufall
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Protokollbuch
import java.security.MessageDigest

/**
 * PIN und Wiederherstellungscodes (Plan §2.7 „Sicherheit“, §4.5): nur Hashes ([PinHash]), je Code ein Platz, ein
 * verbrauchter Code ist `null`. [toString] verrät nichts.
 */
class PinStand(val pin: PinHash?, val codes: Codesatz?, val notfall: PinHash? = null) {
    val leer: Boolean get() = pin == null && codes == null && notfall == null

    /** Kopie mit neuer PIN und/oder neuen Codes – die Notfall-PIN (#43) bleibt erhalten. */
    fun mit(pin: PinHash? = this.pin, codes: Codesatz? = this.codes, notfall: PinHash? = this.notfall): PinStand =
        PinStand(pin, codes, notfall)

    override fun toString(): String = "PinStand(pin=${if (pin == null) "keine" else "gesetzt"}, codes=$codes, " +
        "notfall=${if (notfall == null) "keine" else "gesetzt"})"

    companion object {
        val LEER: PinStand = PinStand(null, null)
    }
}

/**
 * Port: gespeicherte PIN- und Code-Hashes (`:daten/PinSpeicher`). „Keine PIN“ ([PinStand.LEER]) und „unlesbar“
 * (Fehler) sind verschieden.
 */
interface PinAblage {
    fun lesen(): Result<PinStand>

    fun schreiben(stand: PinStand): Result<Unit>
}

/** Port: Stand der [PinBremse] (`:daten/BremseSpeicher`; unlesbar ⇒ volle gedeckelte Sperre). */
interface BremsAblage {
    fun lesen(jetzt: Zeitpunkt): Bremsstand

    fun schreiben(stand: Bremsstand): Result<Unit>
}

/** Antwort auf eine PIN- oder Code-Eingabe. */
sealed interface Pinantwort {
    /** Richtig: Bremse zurückgesetzt, [FrischePin] bestätigt. */
    data object Bestanden : Pinantwort

    /** Falsch; [restMs] > 0 = ab jetzt gesperrt. */
    data class Falsch(val restMs: Long, val fehlversuche: Int) : Pinantwort

    /** Gesperrt – die Eingabe wurde gar nicht geprüft. */
    data class Gesperrt(val restMs: Long) : Pinantwort

    /** Pfeffer fehlt oder Speicher unlesbar (kein Fehlversuch, E-28). */
    data object NichtPruefbar : Pinantwort

    /** Es gibt keine PIN bzw. keinen Code. */
    data object KeinePin : Pinantwort
}

/** Ergebnis von [Nachweisstelle.pinSetzen]. */
sealed interface PinSetzung {
    data object Gesetzt : PinSetzung

    data object Ungleich : PinSetzung

    data class Mangel(val mangel: PinMangel) : PinSetzung

    /** Es gibt schon eine PIN (Ändern nur mit Nachweis, Einstellungen M3 Dl. 2). */
    data object SchonGesetzt : PinSetzung

    /** Pfeffer fehlt oder Speicher nicht schreibbar – nichts gespeichert (E-28). */
    data object NichtSpeicherbar : PinSetzung
}

/** Ergebnis von [Nachweisstelle.pinAendern]. */
sealed interface PinAenderung {
    data object Geaendert : PinAenderung

    data object Ungleich : PinAenderung

    data class Mangel(val mangel: PinMangel) : PinAenderung

    /** Die alte PIN wurde nicht bestätigt (falsch, gesperrt, nicht prüfbar, keine PIN). */
    data class AltePin(val antwort: Pinantwort) : PinAenderung

    /** Pfeffer fehlt oder Speicher nicht schreibbar – die alte PIN gilt weiter (E-28). */
    data object NichtSpeicherbar : PinAenderung
}

/** Ergebnis von [Nachweisstelle.pinMitCode] („PIN vergessen“, E-51). */
sealed interface PinNeuMitCode {
    /** Neue PIN gespeichert, der Code ist verbraucht; [codesUebrig] gelten noch. */
    data class Gesetzt(val codesUebrig: Int) : PinNeuMitCode

    data object Ungleich : PinNeuMitCode

    data class Mangel(val mangel: PinMangel) : PinNeuMitCode

    /** Der Code wurde nicht angenommen (falsch, gesperrt, nicht prüfbar, keine Codes) – nichts geändert. */
    data class CodeAbgelehnt(val antwort: Pinantwort) : PinNeuMitCode

    /** Pfeffer fehlt oder Speicher nicht schreibbar – alte PIN und Code bleiben (E-28). */
    data object NichtSpeicherbar : PinNeuMitCode
}

/** Was die Oberfläche über den Nachweis wissen darf (keine Hashes). `null` = nicht lesbar. */
data class Nachweislage(
    val pinGesetzt: Boolean?,
    val codesUebrig: Int?,
    val sperreRestMs: Long,
    val notfallGesetzt: Boolean? = null,
)

/**
 * Port (E-83): `BOOT_COUNT`, in dem die Notfall-PIN eingegeben wurde (`:daten`, `sicherheit/notfall.json`). [lesen]
 * `null` = keine Marke; wirft bei unlesbarer Datei.
 */
interface Notfallmarke {
    fun lesen(): Long?

    fun schreiben(boot: Long): Result<Unit>

    companion object {
        /** Nur im Speicher (Tests, Oberflächen-Tests): überlebt keinen Prozessneustart. */
        fun nurImSpeicher(): Notfallmarke = object : Notfallmarke {
            private var boot: Long? = null

            override fun lesen(): Long? = boot

            override fun schreiben(boot: Long): Result<Unit> = Result.success(Unit).also { this.boot = boot }
        }
    }
}

/** Ergebnis von [Nachweisstelle.notfallSetzen] (#43 Notfall-PIN). */
sealed interface NotfallSetzung {
    data object Gesetzt : NotfallSetzung

    data object Ungleich : NotfallSetzung

    data class Mangel(val mangel: PinMangel) : NotfallSetzung

    /** Die Notfall-PIN darf **nie** gleich der Haupt-PIN sein (sonst löste jede richtige Eingabe den Notfall aus). */
    data object GleichHauptPin : NotfallSetzung

    /** Ohne Haupt-PIN gibt es keine Notfall-PIN. */
    data object KeineHauptPin : NotfallSetzung

    /** Pfeffer fehlt oder Speicher nicht schreibbar/lesbar – nichts gespeichert. */
    data object NichtSpeicherbar : NotfallSetzung
}

/**
 * **Die eine Stelle, die eine bestandene PIN-Abfrage bestätigt** (Plan §4.5, Konsist „PIN-Bestätigung nur hier“):
 * prüft PIN, Wiederherstellungscode oder Class-3-Biometrie gegen die [PinBremse] und ruft erst danach
 * [FrischePin.bestaetigt] auf. Die Oberfläche (`ui/nachweis`) erreicht sie über ihr Abhängigkeits-Interface und
 * holt anschließend mit [FrischePin.nachweis] das Token für genau ihren Auftrag (30 s bzw. Einmal-Token, E-31).
 *
 * Außerdem: neue PIN setzen und Wiederherstellungscodes erzeugen (Einführung). Geheimnisse kommen als `CharArray`
 * und werden hier überschrieben. Jede sicherheitsrelevante Änderung schreibt eine Zeile [Eintragstyp.SICHERHEIT]
 * (ohne Geheimnis). Rein: Speicher, Schlüssel, Uhren und Neustartzähler sind Ports; Aufruf nur auf dem Strang.
 *
 * **Nebenläufigkeit:** Jeder öffentliche Eingang, der den Zustand liest oder ändert, ist `@Synchronized` (Monitor =
 * diese Instanz); der veränderliche Zustand ([vorpruefung], [notfallBoot]) wird nur unter diesem Monitor gelesen und
 * geschrieben (die privaten Helfer laufen nur aus solchen Eingängen) und braucht daher kein `@Volatile`. Ein neuer
 * Eingang muss `@Synchronized` sein. [notieren] fasst keinen dieser Zustände an.
 */
// acht Ports, von Hand verdrahtet (Dienste); ein Sammelobjekt verschleierte sie nur. Je Nachweisweg eine Funktion.
@Suppress("LongParameterList", "TooManyFunctions")
class Nachweisstelle(
    private val ablage: PinAblage,
    private val bremse: BremsAblage,
    private val pfeffer: Pfeffer,
    private val zufall: Zufall,
    private val uhr: Uhr,
    private val boot: () -> Long,
    private val frischePin: FrischePin,
    /**
     * #43: Senke für das Ereignis `NOTFALL_PIN` (reiht es auf dem Strang ein – die Antwort an den Dialog kommt
     * zuerst, die Reaktion `NEUSTART_BFU` danach).
     */
    private val notfall: (Ereignis) -> Unit = {},
    /** E-83: die Notfall-Sperre („jede Eingabe falsch bis zum Neustart“) persistent, gebunden an `BOOT_COUNT`. */
    private val marke: Notfallmarke = Notfallmarke.nurImSpeicher(),
    private val buch: Protokollbuch,
) {
    /** Gemerkter Treffer der Code-Vorprüfung (E-56); nur im Speicher, nie gespeichert. Nur unter dem Monitor. */
    private var vorpruefung: Vorpruefung? = null

    /**
     * #43: Boot, in dem die Notfall-PIN eingegeben wurde – bis zum Neustart verhält sich jeder Nachweis (PIN, Code,
     * Biometrie) wie „falsch“. Im Speicher **und** (E-83) in der [marke]: ein Prozessneustart hebt die Sperre nicht
     * auf, ein neuer Boot schon. Nur unter dem Monitor (siehe Klassenbeschreibung).
     */
    private var notfallBoot: Long? = null

    private class Vorpruefung(val platz: Int, val summe: ByteArray, val hash: String?, val laufMs: Long, val boot: Long)

    @Synchronized
    fun lage(): Nachweislage {
        val stand = ablage.lesen().getOrNull()
        return Nachweislage(
            stand?.let { it.pin != null },
            stand?.let { it.codes?.uebrig ?: 0 },
            sperre().restMs,
            stand?.let { it.notfall != null },
        )
    }

    /** Prüft die PIN (wird überschrieben); gesperrt ⇒ ohne Rechnen [Pinantwort.Gesperrt]. */
    @Synchronized
    fun pinPruefen(pin: CharArray): Pinantwort = try {
        val gesperrt = sperre()
        val stand = ablage.lesen()
        val hash = stand.getOrNull()?.pin
        when {
            gesperrt.gesperrt -> Pinantwort.Gesperrt(gesperrt.restMs)
            stand.isFailure -> Pinantwort.NichtPruefbar
            hash == null -> Pinantwort.KeinePin
            // #43: nach der Notfall-PIN ist bis zum Neustart jede Eingabe „falsch“ (zählt wie ein Fehlversuch).
            notfallAktiv() -> auswerten(Pinpruefung.PASST_NICHT, gesperrt.stand) {}
            // SA-09: erst den Fehlversuch vormerken (fail-closed), dann rechnen.
            !vormerken(gesperrt.stand) -> Pinantwort.NichtPruefbar
            else -> {
                val p = PinVerfahren.pruefen(pin, hash, pfeffer)
                if (p == Pinpruefung.PASST_NICHT && notfallPruefen(pin, stand.getOrThrow())) notfallAusloesen()
                val e = if (notfallAktiv()) Pinpruefung.PASST_NICHT else p
                if (e == Pinpruefung.NICHT_PRUEFBAR) bremse.schreiben(gesperrt.stand)
                auswerten(e, gesperrt.stand) { anheben(pin, hash) }
            }
        }
    } finally {
        pin.fill('\u0000')
    }

    /**
     * **#43 Notfall-PIN erkennen** (Warden `PinManager.verifyDuressPin`, nur Erkennung – **kein Löschen**, E-8/E-22):
     * `true`, wenn [pin] die gespeicherte Notfall-PIN ist. Läuft nur nach einer **falschen** Haupt-PIN, damit eine
     * falsche Eingabe und die Notfall-PIN gleich lange rechnen (zwei Runden) und der Dialog nichts verrät. [pin]
     * bleibt unverändert.
     */
    internal fun notfallPruefen(pin: CharArray, stand: PinStand): Boolean {
        val h = stand.notfall ?: return false
        return PinVerfahren.pruefen(pin, h, pfeffer) == Pinpruefung.PASST
    }

    /**
     * E-83: aktiv, wenn der Speicher **oder** die gespeicherte Marke den jetzigen Boot nennt. Eine unlesbare Marke
     * zählt nicht (nur der Speicher) – nie eine Dauersperre aus einer beschädigten Datei. `BOOT_COUNT` unlesbar
     * (−1): −1 == −1 ⇒ die Sperre hebt nie (fail-closed, Bugfind N24).
     */
    private fun notfallAktiv(): Boolean {
        val jetzt = boot()
        if (notfallBoot != null && notfallBoot == jetzt) return true
        val gespeichert = runCatching { marke.lesen() }.getOrNull()
        return gespeichert != null && gespeichert == jetzt
    }

    /** Ab jetzt „falsch“ bis zum Neustart (Marke **vor** dem Ereignis); Ereignis `NOTFALL_PIN` (GEFAHR, stumm). */
    private fun notfallAusloesen() {
        val jetzt = boot()
        notfallBoot = jetzt
        runCatching { marke.schreiben(jetzt) }
        // M5-D3-Befund 4: mit Klartext (die Protokollzeile war leer).
        val text = mapOf(TEXT to "Notfall-PIN eingegeben – stille Reaktion (keine Benachrichtigung)")
        runCatching { notfall(Ereignis(Ereignisart.NOTFALL_PIN, uhr.wandMs(), uhr.laufMs(), NOTFALL_QUELLE, text)) }
    }

    /**
     * **Notfall-PIN setzen** (#43; Oberfläche in M5 Dl. 4 hinter `mitPin` mit der Haupt-PIN): gleiche Regeln wie die
     * Haupt-PIN ([PinRegeln]), zweimal gleich, **nie gleich der Haupt-PIN**. Eigener Hash (eigenes Salz, gleicher
     * Pfeffer). Beide Eingaben werden überschrieben. Zeile SICHERHEIT ohne Geheimnis.
     */
    @Synchronized
    fun notfallSetzen(neu: CharArray, wiederholung: CharArray): NotfallSetzung = try {
        val stand = ablage.lesen().getOrNull()
        val haupt = stand?.pin
        val mangel = PinRegeln.mangel(neu)
        when {
            stand == null -> NotfallSetzung.NichtSpeicherbar
            haupt == null -> NotfallSetzung.KeineHauptPin
            !neu.contentEquals(wiederholung) -> NotfallSetzung.Ungleich
            mangel != null -> NotfallSetzung.Mangel(mangel)
            else -> when (PinVerfahren.pruefen(neu, haupt, pfeffer)) {
                Pinpruefung.PASST -> NotfallSetzung.GleichHauptPin
                Pinpruefung.NICHT_PRUEFBAR -> NotfallSetzung.NichtSpeicherbar
                Pinpruefung.PASST_NICHT -> notfallSpeichern(stand, neu)
            }
        }
    } finally {
        neu.fill('\u0000')
        wiederholung.fill('\u0000')
    }

    private fun notfallSpeichern(stand: PinStand, neu: CharArray): NotfallSetzung {
        val h = PinVerfahren.erzeugen(neu, zufall, pfeffer)
        val ok = h != null && ablage.schreiben(stand.mit(notfall = h)).isSuccess
        if (ok) notieren("Notfall-PIN gesetzt")
        return if (ok) NotfallSetzung.Gesetzt else NotfallSetzung.NichtSpeicherbar
    }

    /** Notfall-PIN entfernen (Oberfläche Dl. 4, hinter `mitPin`); `false` = nicht schreibbar. */
    @Synchronized
    fun notfallEntfernen(): Boolean {
        val stand = ablage.lesen().getOrNull()
        val ok = stand != null && (stand.notfall == null || ablage.schreiben(stand.mit(notfall = null)).isSuccess)
        if (ok && stand.notfall != null) notieren("Notfall-PIN entfernt")
        return ok
    }

    /** Eine neue Haupt-PIN darf nicht die Notfall-PIN sein (sonst löste jede richtige Eingabe den Notfall aus). */
    private fun wieNotfall(neu: CharArray): Boolean {
        val h = ablage.lesen().getOrNull()?.notfall ?: return false
        return PinVerfahren.pruefen(neu, h, pfeffer) == Pinpruefung.PASST
    }

    /** Prüft einen Wiederherstellungscode (wird überschrieben); ein Treffer wird **vor** der Freigabe verbraucht. */
    // SA-09: je Vorbedingung ein Zweig (gesperrt, unlesbar, keine Codes, Notfall, Vormerkung) – bewusst eine Tabelle.
    @Suppress("CyclomaticComplexMethod")
    @Synchronized
    fun codePruefen(code: CharArray): Pinantwort {
        val gesperrt = sperre()
        val stand = ablage.lesen().getOrNull()
        val satz = stand?.codes
        return when {
            gesperrt.gesperrt -> Pinantwort.Gesperrt(gesperrt.restMs).also { code.fill('\u0000') }
            stand == null -> Pinantwort.NichtPruefbar.also { code.fill('\u0000') }
            satz == null || satz.uebrig == 0 -> Pinantwort.KeinePin.also { code.fill('\u0000') }
            notfallAktiv() ->
                auswerten(Pinpruefung.PASST_NICHT, gesperrt.stand, Nachweisquelle.CODE) {}.also { code.fill('\u0000') }
            !vormerken(gesperrt.stand) -> Pinantwort.NichtPruefbar.also { code.fill('\u0000') }
            else -> {
                val p = Wiederherstellungscodes.pruefen(code, satz, pfeffer)
                val verbraucht = p.ergebnis != Pinpruefung.PASST ||
                    ablage.schreiben(stand.mit(codes = p.satz)).isSuccess
                if (verbraucht && p.ergebnis != Pinpruefung.NICHT_PRUEFBAR) {
                    auswerten(p.ergebnis, gesperrt.stand, Nachweisquelle.CODE) {
                        notieren("Code verbraucht, übrig ${p.satz.uebrig}")
                    }
                } else {
                    // Nichts geprüft bzw. nichts verbraucht: der vorgemerkte Fehlversuch wird zurückgenommen.
                    bremse.schreiben(gesperrt.stand)
                    Pinantwort.NichtPruefbar
                }
            }
        }
    }

    /**
     * **Frische PIN im selben Vorgang** (E-49, Einstellungen): prüft [pin] wie [pinPruefen] (Bremse, wird
     * überschrieben) und führt [aktion] nur bei Erfolg aus – unter derselben Sperre, ohne 30-s-Fenster dazwischen.
     * Für Codes neu, Biometrie zulassen/abschalten und Maßnahmenwerte; Biometrie selbst genügt hier nie.
     */
    @Synchronized
    fun mitPin(pin: CharArray, aktion: () -> Unit): Pinantwort {
        val a = pinPruefen(pin)
        if (a == Pinantwort.Bestanden) aktion()
        return a
    }

    /**
     * PIN ändern (Einstellungen): neue PIN zweimal gleich und ohne [PinMangel] (vor der Prüfung der alten, damit
     * ein Tippfehler keinen Fehlversuch kostet), dann die **alte** PIN mit Bremse, dann speichern; die Codes
     * bleiben. Alle drei Eingaben werden überschrieben.
     */
    @Synchronized
    fun pinAendern(alt: CharArray, neu: CharArray, wiederholung: CharArray): PinAenderung = try {
        val mangel = PinRegeln.mangel(neu)
        when {
            !neu.contentEquals(wiederholung) -> PinAenderung.Ungleich
            mangel != null -> PinAenderung.Mangel(mangel)
            wieNotfall(neu) -> PinAenderung.Mangel(PinMangel.WIE_NOTFALL)
            else -> {
                val a = pinPruefen(alt)
                if (a != Pinantwort.Bestanden) PinAenderung.AltePin(a) else neueSpeichern(neu)
            }
        }
    } finally {
        alt.fill('\u0000')
        neu.fill('\u0000')
        wiederholung.fill('\u0000')
    }

    private fun neueSpeichern(neu: CharArray): PinAenderung {
        val stand = ablage.lesen().getOrNull()
        val hash = stand?.let { PinVerfahren.erzeugen(neu, zufall, pfeffer) }
        return if (stand != null && hash != null && ablage.schreiben(stand.mit(pin = hash)).isSuccess) {
            notieren("PIN geändert")
            PinAenderung.Geaendert
        } else {
            PinAenderung.NichtSpeicherbar
        }
    }

    /**
     * **„PIN vergessen“, Schritt 1** (E-56, M3-Befund 7): prüft den Code **zuerst**, ohne ihn zu verbrauchen –
     * gesperrt ⇒ nicht geprüft, falsch ⇒ Fehlversuch in derselben Bremse (sofort gemeldet), Notfall-Sperre (#43)
     * ⇒ wie falsch (Fehlversuch, Bugfind H1), passt ⇒ [Pinantwort.Bestanden] **ohne** Frische und ohne
     * Bremsen-Rücksetzung. Der Treffer wird kurz (≤ [VORPRUEFUNG_MS], gleicher Boot) mit Platz und Prüfsumme
     * gemerkt, damit [pinMitCode] ihn ohne zweite PBKDF2-Runde einlöst. [code] wird überschrieben.
     */
    @Suppress("CyclomaticComplexMethod") // wie codePruefen (SA-09), dazu je Ergebnis ein Zweig
    @Synchronized
    fun codeVorpruefen(code: CharArray): Pinantwort {
        vorpruefung = null
        val summe = codeSumme(code)
        val gesperrt = sperre()
        val stand = ablage.lesen().getOrNull()
        val satz = stand?.codes
        return when {
            gesperrt.gesperrt -> Pinantwort.Gesperrt(gesperrt.restMs).also { code.fill('\u0000') }
            stand == null -> Pinantwort.NichtPruefbar.also { code.fill('\u0000') }
            satz == null || satz.uebrig == 0 -> Pinantwort.KeinePin.also { code.fill('\u0000') }
            // #43/E-83 (Bugfind H1): während der Notfall-Sperre zählt auch ein Code wie ein Fehlversuch.
            notfallAktiv() ->
                auswerten(Pinpruefung.PASST_NICHT, gesperrt.stand, Nachweisquelle.CODE) {}.also { code.fill('\u0000') }
            !vormerken(gesperrt.stand) -> Pinantwort.NichtPruefbar.also { code.fill('\u0000') }
            else -> {
                val p = Wiederherstellungscodes.pruefen(code, satz, pfeffer)
                when (p.ergebnis) {
                    Pinpruefung.PASST -> {
                        // Ohne Bremsen-Rücksetzung (E-56): der Stand vor dem Vormerken gilt wieder.
                        bremse.schreiben(gesperrt.stand)
                        val j = jetzt()
                        vorpruefung = Vorpruefung(p.platz, summe, satz.plaetze[p.platz]?.kodieren(), j.laufMs, j.boot)
                        Pinantwort.Bestanden
                    }
                    Pinpruefung.PASST_NICHT -> fehlversuch(gesperrt.stand, Nachweisquelle.CODE)
                    Pinpruefung.NICHT_PRUEFBAR -> Pinantwort.NichtPruefbar.also { bremse.schreiben(gesperrt.stand) }
                }
            }
        }
    }

    /**
     * **PIN vergessen** (E-51, E-56), Schritt 2: neue PIN mit einem Wiederherstellungscode setzen. Erst die neue PIN
     * (zweimal gleich, ohne [PinMangel] – ein Tippfehler kostet keinen Code), dann der Code gegen die [PinBremse]
     * (gesperrt ⇒ nicht geprüft; ein falscher Code ist ein Fehlversuch derselben Bremse; ein frischer Treffer aus
     * [codeVorpruefen] wird ohne zweite Rechnung eingelöst), dann **ein** Schreibvorgang: neue PIN und verbrauchter
     * Code zusammen – scheitert er, gilt beides wie vorher. **E-56:** Erfolg setzt die Bremse zurück; der Code-Weg
     * bestätigt keine [FrischePin] (er ist kein Nachweis für einen Auftrag). Zeile SICHERHEIT ohne Geheimnis. Alle drei
     * Eingaben werden überschrieben.
     */
    @Synchronized
    fun pinMitCode(code: CharArray, neu: CharArray, wiederholung: CharArray): PinNeuMitCode = try {
        val mangel = PinRegeln.mangel(neu)
        when {
            !neu.contentEquals(wiederholung) -> PinNeuMitCode.Ungleich
            mangel != null -> PinNeuMitCode.Mangel(mangel)
            wieNotfall(neu) -> PinNeuMitCode.Mangel(PinMangel.WIE_NOTFALL)
            else -> codeUndPin(code, neu)
        }
    } finally {
        code.fill('\u0000')
        neu.fill('\u0000')
        wiederholung.fill('\u0000')
    }

    @Suppress("CyclomaticComplexMethod") // wie codePruefen (SA-09)
    private fun codeUndPin(code: CharArray, neu: CharArray): PinNeuMitCode {
        val gesperrt = sperre()
        val stand = ablage.lesen().getOrNull()
        val satz = stand?.codes
        // Hash der neuen PIN vor der Code-Prüfung: ohne Pfeffer wird kein Code verbraucht (E-28).
        val offen = !gesperrt.gesperrt && !notfallAktiv() && satz != null && satz.uebrig > 0
        val hash = if (offen) PinVerfahren.erzeugen(neu, zufall, pfeffer) else null
        return when {
            gesperrt.gesperrt -> PinNeuMitCode.CodeAbgelehnt(Pinantwort.Gesperrt(gesperrt.restMs))
            stand == null -> PinNeuMitCode.CodeAbgelehnt(Pinantwort.NichtPruefbar)
            satz == null || satz.uebrig == 0 -> PinNeuMitCode.CodeAbgelehnt(Pinantwort.KeinePin)
            // #43/E-83 (Bugfind H1): während der Notfall-Sperre wird keine PIN über einen Code neu gesetzt.
            notfallAktiv() ->
                PinNeuMitCode.CodeAbgelehnt(auswerten(Pinpruefung.PASST_NICHT, gesperrt.stand, Nachweisquelle.CODE) {})
            hash == null -> PinNeuMitCode.NichtSpeicherbar
            !vormerken(gesperrt.stand) -> PinNeuMitCode.CodeAbgelehnt(Pinantwort.NichtPruefbar)
            else -> {
                val p = vorgeprueft(code, satz) ?: Wiederherstellungscodes.pruefen(code, satz, pfeffer)
                codeEinloesen(p, hash, gesperrt.stand)
            }
        }.also { vorpruefung = null }
    }

    /**
     * Treffer aus [codeVorpruefen] für genau diesen Code (Prüfsumme), denselben noch gültigen Platz (gleicher Hash) und
     * innerhalb der Frist im selben Boot – sonst `null` (dann wird voll geprüft). Überschreibt [code] nicht.
     */
    private fun vorgeprueft(code: CharArray, satz: Codesatz): Codepruefung? {
        val v = vorpruefung
        val j = jetzt()
        val frisch = v != null && v.boot == j.boot && j.laufMs >= v.laufMs && j.laufMs - v.laufMs <= VORPRUEFUNG_MS
        val gueltig = frisch && v.platz in satz.plaetze.indices && v.hash != null &&
            satz.plaetze[v.platz]?.kodieren() == v.hash && MessageDigest.isEqual(v.summe, codeSumme(code))
        return if (gueltig) {
            val rest = Codesatz(satz.plaetze.mapIndexed { i, h -> if (i == v.platz) null else h })
            Codepruefung(Pinpruefung.PASST, rest, v.platz)
        } else {
            null
        }
    }

    private fun codeEinloesen(p: Codepruefung, hash: PinHash, stand: Bremsstand): PinNeuMitCode = when (p.ergebnis) {
        Pinpruefung.PASST_NICHT -> PinNeuMitCode.CodeAbgelehnt(fehlversuch(stand, Nachweisquelle.CODE))
        Pinpruefung.NICHT_PRUEFBAR ->
            PinNeuMitCode.CodeAbgelehnt(Pinantwort.NichtPruefbar).also { bremse.schreiben(stand) }
        Pinpruefung.PASST -> if (schreibenMitNotfall(hash, p.satz)) {
            // E-56: Erfolg setzt die Bremse zurück (wie eine richtige PIN).
            bremse.schreiben(PinBremse.erfolg())
            notieren("PIN mit Wiederherstellungscode neu gesetzt, Code verbraucht, übrig ${p.satz.uebrig}")
            PinNeuMitCode.Gesetzt(p.satz.uebrig)
        } else {
            // Nichts gesetzt, kein Code verbraucht: der vorgemerkte Fehlversuch wird zurückgenommen.
            bremse.schreiben(stand)
            PinNeuMitCode.NichtSpeicherbar
        }
    }

    /**
     * Class-3-Biometrie bestanden (Plan §4.5, E-36): [kryptoProbe] rechnet mit dem biometrie-gebundenen
     * Keystore-Schlüssel aus dem `CryptoObject` – nur wenn sie ohne Ausnahme durchläuft, gilt der Nachweis.
     */
    @Synchronized
    fun biometrieBestanden(kryptoProbe: () -> Unit): Boolean {
        if (notfallAktiv() || runCatching(kryptoProbe).isFailure) return false
        // P-10: Eine Biometrie hebt eine laufende PIN-Sperre nicht auf (ein erzwungener Finger darf die Bremse
        // gegen das Durchprobieren nicht zurücksetzen); ohne aktive Sperre bleibt das Zurücksetzen wie bisher.
        if (!sperre().gesperrt) bremse.schreiben(PinBremse.erfolg())
        frischePin.bestaetigt(Nachweisquelle.BIOMETRIE)
        return true
    }

    /** Neue PIN (Einführung): nur ohne bestehende PIN, zweimal gleich, ohne [PinMangel]. Beide werden überschrieben. */
    @Synchronized
    fun pinSetzen(pin: CharArray, wiederholung: CharArray): PinSetzung = try {
        val stand = ablage.lesen()
        val mangel = PinRegeln.mangel(pin)
        when {
            stand.isFailure -> PinSetzung.NichtSpeicherbar
            stand.getOrThrow().pin != null -> PinSetzung.SchonGesetzt
            !pin.contentEquals(wiederholung) -> PinSetzung.Ungleich
            mangel != null -> PinSetzung.Mangel(mangel)
            else -> {
                val hash = PinVerfahren.erzeugen(pin, zufall, pfeffer)
                if (hash != null && ablage.schreiben(stand.getOrThrow().mit(pin = hash)).isSuccess) {
                    notieren("PIN gesetzt")
                    PinSetzung.Gesetzt
                } else {
                    PinSetzung.NichtSpeicherbar
                }
            }
        }
    } finally {
        pin.fill('\u0000')
        wiederholung.fill('\u0000')
    }

    /**
     * Fünf neue Wiederherstellungscodes (Einführung): nur mit gesetzter PIN und nur, wenn noch keine Codes
     * gespeichert sind oder [ersetzen] (die Einführung ersetzt Codes, deren Anzeige nicht bestätigt wurde). Die
     * Klartexte gibt es genau hier und nur einmal; `null` = nichts gespeichert.
     */
    @Synchronized
    fun codesErzeugen(ersetzen: Boolean): List<String>? {
        val stand = ablage.lesen().getOrNull()?.takeIf { it.pin != null && (it.codes == null || ersetzen) }
        val codes = stand?.let { Wiederherstellungscodes.erzeugen(zufall) }
        val satz = codes?.let { Wiederherstellungscodes.hashen(it, zufall, pfeffer) }
        val gespeichert = stand != null && satz != null && ablage.schreiben(stand.mit(codes = satz)).isSuccess
        if (gespeichert) notieren("Wiederherstellungscodes erzeugt (${Wiederherstellungscodes.ANZAHL})")
        return codes?.takeIf { gespeichert }
    }

    /** Zeile [Eintragstyp.SICHERHEIT] ohne Geheimnis (z. B. „Biometrie-Schlüssel ungültig“). */
    fun notieren(text: String): Result<Unit> =
        buch.eintragen(Eintraege.text(Eintragstyp.SICHERHEIT, uhr.wandMs(), uhr.laufMs(), text))

    private fun jetzt() = Zeitpunkt(uhr.wandMs(), uhr.laufMs(), boot())

    /**
     * **SA-09 (Sicherheitsaudit 11.11.2026, 1.1.16):** den Fehlversuch **vor** dem Rechnen vormerken – `false` = der
     * Stand lässt sich nicht speichern, dann wird nicht geprüft (fail-closed). Bis 1.1.15 schrieb die Bremse erst
     * nach dem Rechnen und überging einen Schreibfehler: war `/data` voll, zählte kein Fehlversuch mehr, und die PIN
     * ließ sich ohne Sperrfrist durchprobieren (begrenzt nur durch die PBKDF2-Dauer). Ein Erfolg setzt danach wie
     * bisher zurück, ein Fehlversuch schreibt denselben Zähler noch einmal (mit Sperrfrist), „nicht prüfbar“ und
     * ein bestandener Vorab-Code nehmen die Vormerkung zurück.
     */
    private fun vormerken(stand: Bremsstand): Boolean =
        bremse.schreiben(PinBremse.fehlversuch(stand, jetzt())).isSuccess

    /** Bremse prüfen; ein nach einem Neustart erneuerter Stand wird gespeichert. */
    private fun sperre(): Bremsauskunft {
        val alt = bremse.lesen(jetzt())
        val a = PinBremse.pruefen(alt, jetzt())
        if (a.stand != alt) bremse.schreiben(a.stand)
        return a
    }

    private fun auswerten(
        p: Pinpruefung,
        stand: Bremsstand,
        quelle: Nachweisquelle = Nachweisquelle.PIN,
        beiErfolg: () -> Unit,
    ): Pinantwort = when (p) {
        Pinpruefung.PASST -> {
            bremse.schreiben(PinBremse.erfolg())
            beiErfolg()
            frischePin.bestaetigt(quelle)
            Pinantwort.Bestanden
        }
        Pinpruefung.PASST_NICHT -> fehlversuch(stand, quelle)
        Pinpruefung.NICHT_PRUEFBAR -> Pinantwort.NichtPruefbar
    }

    /**
     * Ein Fehlversuch in der [PinBremse] – und seit dem Emulatortest 23.10.2026 (Hinweis „Fehlversuche an der
     * Vigil-PIN tauchen nicht im Protokoll auf“) eine Zeile SICHERHEIT **ohne Geheimnis**: welcher Weg (PIN oder
     * Wiederherstellungscode), der Zähler und eine etwaige Sperrfrist. Nie die Eingabe, nie ihre Länge. Ob die
     * Eingabe die Notfall-PIN war, verrät die Zeile nicht (sie lautet wie jede falsche PIN, #43). Die Bremse begrenzt
     * die Zahl der Zeilen (ab dem fünften Versuch nur noch eine je Sperrfrist). Scheitert die Zeile, bleibt der
     * Fehlversuch gezählt.
     */
    private fun fehlversuch(stand: Bremsstand, quelle: Nachweisquelle): Pinantwort.Falsch {
        val n = PinBremse.fehlversuch(stand, jetzt())
        bremse.schreiben(n)
        val rest = PinBremse.pruefen(n, jetzt()).restMs
        val was = if (quelle == Nachweisquelle.CODE) "Wiederherstellungscode falsch" else "Vigil-PIN falsch"
        val sperre = if (rest > 0) ", gesperrt für ${(rest + SEKUNDE_MS - 1) / SEKUNDE_MS} s" else ""
        runCatching { notieren("$was (Fehlversuch ${n.fehlversuche}$sperre)") }
        return Pinantwort.Falsch(rest, n.fehlversuche)
    }

    /** SHA-256 des normalisierten Codes; [code] bleibt, die Normalform wird überschrieben. */
    private fun codeSumme(code: CharArray): ByteArray {
        val n = Wiederherstellungscodes.normalisieren(code)
        return try {
            MessageDigest.getInstance("SHA-256").digest(String(n).toByteArray(Charsets.UTF_8))
        } finally {
            n.fill('\u0000')
        }
    }

    /** Neue PIN und Codes schreiben, die Notfall-PIN bleibt (PIN vergessen). */
    private fun schreibenMitNotfall(hash: PinHash, satz: Codesatz): Boolean =
        ablage.schreiben(PinStand(hash, satz, ablage.lesen().getOrNull()?.notfall)).isSuccess

    /** Ältere Iterationszahl nach richtiger Eingabe anheben (ohne Formatwechsel). */
    private fun anheben(pin: CharArray, hash: PinHash) {
        val neu = PinVerfahren.anheben(pin, hash, zufall, pfeffer) ?: return
        ablage.lesen().getOrNull()?.let { ablage.schreiben(it.mit(pin = neu)) }
    }

    companion object {
        /** Höchstalter einer Code-Vorprüfung (E-56): Zeit für zweimal die neue PIN. */
        const val VORPRUEFUNG_MS: Long = 5 * 60_000L

        /** Quelle des Ereignisses `NOTFALL_PIN`. */
        const val NOTFALL_QUELLE: String = "PIN-Dialog"

        private const val SEKUNDE_MS = 1_000L
    }
}
