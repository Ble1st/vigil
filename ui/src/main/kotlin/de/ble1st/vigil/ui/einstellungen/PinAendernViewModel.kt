package de.ble1st.vigil.ui.einstellungen

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.sicherheit.PinAenderung
import de.ble1st.vigil.kern.sicherheit.PinNeuMitCode
import de.ble1st.vigil.kern.sicherheit.PinRegeln
import de.ble1st.vigil.kern.sicherheit.PinVerfahren
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.kern.sicherheit.Wiederherstellungscodes
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.CODES_KNAPP
import de.ble1st.vigil.ui.start.EinfuehrungViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Eingabe-Phase beim PIN-Ändern; [CODE] nur auf dem Weg „PIN vergessen“ (E-51) statt [ALT]. */
enum class PinPhase { ALT, CODE, NEU, WIEDERHOLUNG }

/**
 * Zustand von „PIN ändern“ bzw. „PIN vergessen“ – von den Eingaben nur die Ziffernzahl.
 *
 * @property meldungZahl Zahl für die [meldung] (Fehlversuche, Sekunden bzw. übrige Codes).
 * @property mitCode Weg „PIN vergessen“: Wiederherstellungscode statt alter PIN (E-51).
 * @property sperreRestS Bremse aktiv – der Countdown läuft mit, Eingaben sind gesperrt.
 * @property codesKnapp nach „PIN vergessen“ weniger als [CODES_KNAPP] Codes übrig (Rat zu neuen Codes).
 */
data class PinAendernZustand(
    val phase: PinPhase = PinPhase.ALT,
    val ziffern: Int = 0,
    @param:StringRes val meldung: Int? = null,
    val meldungZahl: Long = 0,
    val laeuft: Boolean = false,
    val fertig: Boolean = false,
    val mitCode: Boolean = false,
    val sperreRestS: Long = 0,
    val codesKnapp: Boolean = false,
)

/**
 * PIN ändern (Plan §3.4 `Einstellungen`): alte PIN → neue PIN → Wiederholung, dann **ein** Aufruf
 * `Nachweisstelle.pinAendern` (Regeln und Gleichheit zuerst, dann die alte PIN mit Bremse, dann speichern).
 * **PIN vergessen** (E-51/E-56, [mitCode]): Wiederherstellungscode (sofort geprüft, `codeVorpruefen`) → neue PIN →
 * Wiederholung, dann **ein** Aufruf `Nachweisstelle.pinMitCode` (der Code wird verbraucht, Fehlversuche zählen in
 * dieselbe Bremse, Erfolg setzt sie zurück). Die Bremse läuft
 * als Countdown mit. Die Eingaben liegen nur in `CharArray`s und werden nach jedem Versuch überschrieben.
 */
@Suppress("TooManyFunctions") // je Bedienung (Ziffer, Löschen, Weiter, Code, Weg) eine Funktion
class PinAendernViewModel(private val abh: EinstellungenAbhaengigkeiten, mitCode: Boolean = false) : ViewModel() {
    private val zustand = MutableStateFlow(start(mitCode))
    val stand: StateFlow<PinAendernZustand> = zustand.asStateFlow()
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    private val felder = PinPhase.entries.associateWith { CharArray(FELD_MAX) }
    private val laengen = PinPhase.entries.associateWith { 0 }.toMutableMap()
    private var ticker: Job? = null

    init {
        // Läuft die Bremse schon (z. B. nach Fehlversuchen im Nachweis), zählt der Countdown gleich mit.
        viewModelScope.launch { sperren(abh.nachweislage().sperreRestMs) }
    }

    private fun feld() = felder.getValue(zustand.value.phase)

    private fun gesperrt(): Boolean = zustand.value.let { it.laeuft || it.fertig || it.sperreRestS > 0 }

    fun ziffer(z: Char) {
        val p = zustand.value.phase
        val n = laengen.getValue(p)
        val annehmen = p != PinPhase.CODE && !gesperrt()
        if (z !in '0'..'9' || n >= PinVerfahren.PIN_LAENGE.last || !annehmen) return
        feld()[n] = z
        laengen[p] = n + 1
        zustand.update { it.copy(ziffern = n + 1, meldung = null) }
    }

    fun loeschen() {
        val p = zustand.value.phase
        val n = laengen.getValue(p)
        if (n == 0) return
        feld()[n - 1] = '\u0000'
        laengen[p] = n - 1
        zustand.update { it.copy(ziffern = n - 1) }
    }

    /** Weg wechseln: „PIN vergessen? Mit Wiederherstellungscode“ bzw. zurück zur alten PIN. */
    fun codeWeg(an: Boolean) {
        if (zustand.value.laeuft) return
        PinPhase.entries.forEach(::leeren)
        zustand.update { start(an).copy(sperreRestS = it.sperreRestS) }
    }

    /**
     * Den Code übernehmen (E-56, M3-Befund 7): Form prüfen, dann den Code **sofort** prüfen lassen (ohne ihn zu
     * verbrauchen); falsch ⇒ Meldung und Fehlversuch jetzt, nicht erst nach der neuen PIN. Verbraucht wird er erst
     * zusammen mit der neuen PIN ([mitCodeSetzen]).
     */
    fun codeWeiter(eingabe: String) {
        if (zustand.value.phase != PinPhase.CODE || gesperrt()) return
        val n = Wiederherstellungscodes.normalisieren(eingabe.toCharArray())
        if (!Wiederherstellungscodes.wohlgeformt(n) || n.size > FELD_MAX) {
            n.fill('\u0000')
            zustand.update { it.copy(meldung = R.string.pin_code_ungueltig) }
            return
        }
        leeren(PinPhase.CODE)
        n.copyInto(felder.getValue(PinPhase.CODE))
        laengen[PinPhase.CODE] = n.size
        zustand.update { it.copy(laeuft = true, meldung = null) }
        viewModelScope.launch {
            val r = abh.codeVorpruefen(n)
            if (r == Pinantwort.Bestanden) {
                zustand.update { it.copy(phase = PinPhase.NEU, ziffern = 0, laeuft = false) }
            } else {
                leeren(PinPhase.CODE)
                zustand.value = abgelehnt(r, mitCode = true)
                sperren(rest(r))
            }
        }
    }

    fun weiter() {
        val z = zustand.value
        if (laengen.getValue(z.phase) < PinRegeln.MINDESTLAENGE || gesperrt()) return
        when (z.phase) {
            PinPhase.ALT -> zustand.update { it.copy(phase = PinPhase.NEU, ziffern = 0) }
            PinPhase.CODE -> Unit
            PinPhase.NEU -> neuGeprueft()
            PinPhase.WIEDERHOLUNG -> if (z.mitCode) mitCodeSetzen() else aendern()
        }
    }

    private fun neuGeprueft() {
        val kopie = kopie(PinPhase.NEU)
        val mangel = PinRegeln.mangel(kopie)
        kopie.fill('\u0000')
        if (mangel != null) {
            leeren(PinPhase.NEU)
            zustand.update { it.copy(ziffern = 0, meldung = EinfuehrungViewModel.text(mangel)) }
        } else {
            zustand.update { it.copy(phase = PinPhase.WIEDERHOLUNG, ziffern = 0) }
        }
    }

    private fun aendern() {
        val alt = kopie(PinPhase.ALT)
        val neu = kopie(PinPhase.NEU)
        val wdh = kopie(PinPhase.WIEDERHOLUNG)
        zustand.update { it.copy(laeuft = true) }
        viewModelScope.launch {
            val r = abh.pinAendern(alt, neu, wdh)
            PinPhase.entries.forEach(::leeren)
            zustand.value = when (r) {
                PinAenderung.Geaendert -> PinAendernZustand(meldung = R.string.pin_geaendert, fertig = true)
                PinAenderung.Ungleich -> PinAendernZustand(meldung = R.string.einf_pin_ungleich)
                is PinAenderung.Mangel -> PinAendernZustand(meldung = EinfuehrungViewModel.text(r.mangel))
                PinAenderung.NichtSpeicherbar -> PinAendernZustand(meldung = R.string.einf_pin_fehler)
                is PinAenderung.AltePin -> abgelehnt(r.antwort, mitCode = false)
            }
            sperren(restMs(r))
        }
    }

    private fun mitCodeSetzen() {
        val code = kopie(PinPhase.CODE)
        val neu = kopie(PinPhase.NEU)
        val wdh = kopie(PinPhase.WIEDERHOLUNG)
        zustand.update { it.copy(laeuft = true) }
        viewModelScope.launch {
            val r = abh.pinMitCode(code, neu, wdh)
            PinPhase.entries.forEach(::leeren)
            val leer = start(mitCode = true)
            zustand.value = when (r) {
                is PinNeuMitCode.Gesetzt -> PinAendernZustand(
                    meldung = R.string.pin_neu_gesetzt,
                    meldungZahl = r.codesUebrig.toLong(),
                    fertig = true,
                    mitCode = true,
                    codesKnapp = r.codesUebrig < CODES_KNAPP,
                )
                PinNeuMitCode.Ungleich -> leer.copy(meldung = R.string.einf_pin_ungleich)
                is PinNeuMitCode.Mangel -> leer.copy(meldung = EinfuehrungViewModel.text(r.mangel))
                PinNeuMitCode.NichtSpeicherbar -> leer.copy(meldung = R.string.einf_pin_fehler)
                is PinNeuMitCode.CodeAbgelehnt -> abgelehnt(r.antwort, mitCode = true)
            }
            sperren((r as? PinNeuMitCode.CodeAbgelehnt)?.antwort?.let(::rest) ?: 0L)
        }
    }

    /** Alte PIN bzw. Code nicht angenommen: Meldung, zurück zum ersten Schritt. */
    private fun abgelehnt(a: Pinantwort, mitCode: Boolean): PinAendernZustand {
        val leer = start(mitCode)
        return when (a) {
            is Pinantwort.Falsch -> leer.copy(
                meldung = if (mitCode) R.string.pin_code_falsch else R.string.pin_alt_falsch,
                meldungZahl = a.fehlversuche.toLong(),
            )
            is Pinantwort.Gesperrt -> leer
            Pinantwort.NichtPruefbar -> leer.copy(meldung = R.string.nachweis_nicht_pruefbar)
            Pinantwort.KeinePin ->
                leer.copy(meldung = if (mitCode) R.string.pin_code_keine else R.string.nachweis_keine_pin)
            Pinantwort.Bestanden -> leer
        }
    }

    /** Countdown der Bremse, sekündlich mitlaufend; Eingaben bleiben bis 0 gesperrt. */
    private fun sperren(restMs: Long) {
        if (restMs <= 0) return
        zustand.update { it.copy(sperreRestS = sekunden(restMs)) }
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (zustand.value.sperreRestS > 0) {
                delay(SEKUNDE_MS)
                zustand.update { it.copy(sperreRestS = (it.sperreRestS - 1).coerceAtLeast(0)) }
            }
        }
    }

    private fun kopie(p: PinPhase) = felder.getValue(p).copyOf(laengen.getValue(p))

    private fun leeren(p: PinPhase) {
        felder.getValue(p).fill('\u0000')
        laengen[p] = 0
    }

    override fun onCleared() = PinPhase.entries.forEach(::leeren)

    private companion object {
        const val SEKUNDE_MS = 1_000L

        /** Platz für einen normalisierten Code (8 Zeichen) wie für die längste PIN. */
        const val FELD_MAX = 16

        fun start(mitCode: Boolean) =
            PinAendernZustand(phase = if (mitCode) PinPhase.CODE else PinPhase.ALT, mitCode = mitCode)

        fun sekunden(ms: Long): Long = (ms + SEKUNDE_MS - 1) / SEKUNDE_MS

        fun rest(a: Pinantwort): Long = when (a) {
            is Pinantwort.Falsch -> a.restMs
            is Pinantwort.Gesperrt -> a.restMs
            else -> 0L
        }

        fun restMs(r: PinAenderung): Long = (r as? PinAenderung.AltePin)?.antwort?.let(::rest) ?: 0L
    }
}
