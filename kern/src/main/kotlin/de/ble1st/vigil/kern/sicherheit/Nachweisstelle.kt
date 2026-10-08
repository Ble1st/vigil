package de.ble1st.vigil.kern.sicherheit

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
class PinStand(val pin: PinHash?, val codes: Codesatz?) {
    val leer: Boolean get() = pin == null && codes == null

    override fun toString(): String = "PinStand(pin=${if (pin == null) "keine" else "gesetzt"}, codes=$codes)"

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
data class Nachweislage(val pinGesetzt: Boolean?, val codesUebrig: Int?, val sperreRestMs: Long)

/**
 * **Die eine Stelle, die eine bestandene PIN-Abfrage bestätigt** (Plan §4.5, Konsist „PIN-Bestätigung nur hier“):
 * prüft PIN, Wiederherstellungscode oder Class-3-Biometrie gegen die [PinBremse] und ruft erst danach
 * [FrischePin.bestaetigt] auf. Die Oberfläche (`ui/nachweis`) erreicht sie über ihr Abhängigkeits-Interface und
 * holt anschließend mit [FrischePin.nachweis] das Token für genau ihren Auftrag (30 s bzw. Einmal-Token, E-31).
 *
 * Außerdem: neue PIN setzen und Wiederherstellungscodes erzeugen (Einführung). Geheimnisse kommen als `CharArray`
 * und werden hier überschrieben. Jede sicherheitsrelevante Änderung schreibt eine Zeile [Eintragstyp.SICHERHEIT]
 * (ohne Geheimnis). Rein: Speicher, Schlüssel, Uhren und Neustartzähler sind Ports; Aufruf nur auf dem Strang.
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
    private val buch: Protokollbuch,
) {
    /** Gemerkter Treffer der Code-Vorprüfung (E-56); nur im Speicher, nie gespeichert. */
    private var vorpruefung: Vorpruefung? = null

    private class Vorpruefung(val platz: Int, val summe: ByteArray, val hash: String?, val laufMs: Long, val boot: Long)

    @Synchronized
    fun lage(): Nachweislage {
        val stand = ablage.lesen().getOrNull()
        return Nachweislage(stand?.let { it.pin != null }, stand?.let { it.codes?.uebrig ?: 0 }, sperre().restMs)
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
            else -> auswerten(PinVerfahren.pruefen(pin, hash, pfeffer), gesperrt.stand) { anheben(pin, hash) }
        }
    } finally {
        pin.fill('\u0000')
    }

    /** Prüft einen Wiederherstellungscode (wird überschrieben); ein Treffer wird **vor** der Freigabe verbraucht. */
    @Synchronized
    fun codePruefen(code: CharArray): Pinantwort {
        val gesperrt = sperre()
        val stand = ablage.lesen().getOrNull()
        val satz = stand?.codes
        return when {
            gesperrt.gesperrt -> Pinantwort.Gesperrt(gesperrt.restMs).also { code.fill('\u0000') }
            stand == null -> Pinantwort.NichtPruefbar.also { code.fill('\u0000') }
            satz == null || satz.uebrig == 0 -> Pinantwort.KeinePin.also { code.fill('\u0000') }
            else -> {
                val p = Wiederherstellungscodes.pruefen(code, satz, pfeffer)
                val verbraucht = p.ergebnis != Pinpruefung.PASST ||
                    ablage.schreiben(PinStand(stand.pin, p.satz)).isSuccess
                if (verbraucht) {
                    auswerten(p.ergebnis, gesperrt.stand) { notieren("Code verbraucht, übrig ${p.satz.uebrig}") }
                } else {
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
        return if (stand != null && hash != null && ablage.schreiben(PinStand(hash, stand.codes)).isSuccess) {
            notieren("PIN geändert")
            PinAenderung.Geaendert
        } else {
            PinAenderung.NichtSpeicherbar
        }
    }

    /**
     * **„PIN vergessen“, Schritt 1** (E-56, M3-Befund 7): prüft den Code **zuerst**, ohne ihn zu verbrauchen –
     * gesperrt ⇒ nicht geprüft, falsch ⇒ Fehlversuch in derselben Bremse (sofort gemeldet), passt ⇒
     * [Pinantwort.Bestanden] **ohne** Frische und ohne Bremsen-Rücksetzung. Der Treffer wird kurz (≤ [VORPRUEFUNG_MS],
     * gleicher Boot) mit Platz und Prüfsumme gemerkt, damit [pinMitCode] ihn ohne zweite PBKDF2-Runde einlöst. [code]
     * wird überschrieben.
     */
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
            else -> {
                val p = Wiederherstellungscodes.pruefen(code, satz, pfeffer)
                when (p.ergebnis) {
                    Pinpruefung.PASST -> {
                        val j = jetzt()
                        vorpruefung = Vorpruefung(p.platz, summe, satz.plaetze[p.platz]?.kodieren(), j.laufMs, j.boot)
                        Pinantwort.Bestanden
                    }
                    Pinpruefung.PASST_NICHT -> {
                        val n = PinBremse.fehlversuch(gesperrt.stand, jetzt())
                        bremse.schreiben(n)
                        Pinantwort.Falsch(PinBremse.pruefen(n, jetzt()).restMs, n.fehlversuche)
                    }
                    Pinpruefung.NICHT_PRUEFBAR -> Pinantwort.NichtPruefbar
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
            else -> codeUndPin(code, neu)
        }
    } finally {
        code.fill('\u0000')
        neu.fill('\u0000')
        wiederholung.fill('\u0000')
    }

    private fun codeUndPin(code: CharArray, neu: CharArray): PinNeuMitCode {
        val gesperrt = sperre()
        val stand = ablage.lesen().getOrNull()
        val satz = stand?.codes
        // Hash der neuen PIN vor der Code-Prüfung: ohne Pfeffer wird kein Code verbraucht (E-28).
        val offen = !gesperrt.gesperrt && satz != null && satz.uebrig > 0
        val hash = if (offen) PinVerfahren.erzeugen(neu, zufall, pfeffer) else null
        return when {
            gesperrt.gesperrt -> PinNeuMitCode.CodeAbgelehnt(Pinantwort.Gesperrt(gesperrt.restMs))
            stand == null -> PinNeuMitCode.CodeAbgelehnt(Pinantwort.NichtPruefbar)
            satz == null || satz.uebrig == 0 -> PinNeuMitCode.CodeAbgelehnt(Pinantwort.KeinePin)
            hash == null -> PinNeuMitCode.NichtSpeicherbar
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
        val gueltig = frisch && v != null && v.platz in satz.plaetze.indices && v.hash != null &&
            satz.plaetze[v.platz]?.kodieren() == v.hash && MessageDigest.isEqual(v.summe, codeSumme(code))
        return if (gueltig && v != null) {
            val rest = Codesatz(satz.plaetze.mapIndexed { i, h -> if (i == v.platz) null else h })
            Codepruefung(Pinpruefung.PASST, rest, v.platz)
        } else {
            null
        }
    }

    private fun codeEinloesen(p: Codepruefung, hash: PinHash, stand: Bremsstand): PinNeuMitCode = when (p.ergebnis) {
        Pinpruefung.PASST_NICHT -> {
            val n = PinBremse.fehlversuch(stand, jetzt())
            bremse.schreiben(n)
            PinNeuMitCode.CodeAbgelehnt(Pinantwort.Falsch(PinBremse.pruefen(n, jetzt()).restMs, n.fehlversuche))
        }
        Pinpruefung.NICHT_PRUEFBAR -> PinNeuMitCode.CodeAbgelehnt(Pinantwort.NichtPruefbar)
        Pinpruefung.PASST -> if (ablage.schreiben(PinStand(hash, p.satz)).isSuccess) {
            // E-56: Erfolg setzt die Bremse zurück (wie eine richtige PIN).
            bremse.schreiben(PinBremse.erfolg())
            notieren("PIN mit Wiederherstellungscode neu gesetzt, Code verbraucht, übrig ${p.satz.uebrig}")
            PinNeuMitCode.Gesetzt(p.satz.uebrig)
        } else {
            PinNeuMitCode.NichtSpeicherbar
        }
    }

    /**
     * Class-3-Biometrie bestanden (Plan §4.5, E-36): [kryptoProbe] rechnet mit dem biometrie-gebundenen
     * Keystore-Schlüssel aus dem `CryptoObject` – nur wenn sie ohne Ausnahme durchläuft, gilt der Nachweis.
     */
    @Synchronized
    fun biometrieBestanden(kryptoProbe: () -> Unit): Boolean {
        if (runCatching(kryptoProbe).isFailure) return false
        bremse.schreiben(PinBremse.erfolg())
        frischePin.bestaetigt()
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
                if (hash != null && ablage.schreiben(PinStand(hash, stand.getOrThrow().codes)).isSuccess) {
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
        val gespeichert = stand != null && satz != null && ablage.schreiben(PinStand(stand.pin, satz)).isSuccess
        if (gespeichert) notieren("Wiederherstellungscodes erzeugt (${Wiederherstellungscodes.ANZAHL})")
        return codes?.takeIf { gespeichert }
    }

    /** Zeile [Eintragstyp.SICHERHEIT] ohne Geheimnis (z. B. „Biometrie-Schlüssel ungültig“). */
    fun notieren(text: String): Result<Unit> =
        buch.eintragen(Eintraege.text(Eintragstyp.SICHERHEIT, uhr.wandMs(), uhr.laufMs(), text))

    private fun jetzt() = Zeitpunkt(uhr.wandMs(), uhr.laufMs(), boot())

    /** Bremse prüfen; ein nach einem Neustart erneuerter Stand wird gespeichert. */
    private fun sperre(): Bremsauskunft {
        val alt = bremse.lesen(jetzt())
        val a = PinBremse.pruefen(alt, jetzt())
        if (a.stand != alt) bremse.schreiben(a.stand)
        return a
    }

    private fun auswerten(p: Pinpruefung, stand: Bremsstand, beiErfolg: () -> Unit): Pinantwort = when (p) {
        Pinpruefung.PASST -> {
            bremse.schreiben(PinBremse.erfolg())
            beiErfolg()
            frischePin.bestaetigt()
            Pinantwort.Bestanden
        }
        Pinpruefung.PASST_NICHT -> {
            val neu = PinBremse.fehlversuch(stand, jetzt())
            bremse.schreiben(neu)
            Pinantwort.Falsch(PinBremse.pruefen(neu, jetzt()).restMs, neu.fehlversuche)
        }
        Pinpruefung.NICHT_PRUEFBAR -> Pinantwort.NichtPruefbar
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

    /** Ältere Iterationszahl nach richtiger Eingabe anheben (ohne Formatwechsel). */
    private fun anheben(pin: CharArray, hash: PinHash) {
        val neu = PinVerfahren.anheben(pin, hash, zufall, pfeffer) ?: return
        ablage.lesen().getOrNull()?.let { ablage.schreiben(PinStand(neu, it.codes)) }
    }

    companion object {
        /** Höchstalter einer Code-Vorprüfung (E-56): Zeit für zweimal die neue PIN. */
        const val VORPRUEFUNG_MS: Long = 5 * 60_000L
    }
}
