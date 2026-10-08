package de.ble1st.vigil.ui.einstellungen

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.sicherheit.PinAenderung
import de.ble1st.vigil.kern.sicherheit.PinRegeln
import de.ble1st.vigil.kern.sicherheit.PinVerfahren
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.start.EinfuehrungViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Eingabe-Phase beim PIN-Ändern. */
enum class PinPhase { ALT, NEU, WIEDERHOLUNG }

/**
 * Zustand von „PIN ändern“ – von den Eingaben nur die Ziffernzahl.
 *
 * @property meldungZahl Zahl für die [meldung] (Fehlversuche bzw. Sekunden).
 */
data class PinAendernZustand(
    val phase: PinPhase = PinPhase.ALT,
    val ziffern: Int = 0,
    @param:StringRes val meldung: Int? = null,
    val meldungZahl: Long = 0,
    val laeuft: Boolean = false,
    val fertig: Boolean = false,
)

/**
 * PIN ändern (Plan §3.4 `Einstellungen`): alte PIN → neue PIN → Wiederholung, dann **ein** Aufruf
 * `Nachweisstelle.pinAendern` (Regeln und Gleichheit zuerst, dann die alte PIN mit Bremse, dann speichern). Die
 * Ziffern liegen nur in `CharArray`s und werden nach jedem Versuch überschrieben.
 */
class PinAendernViewModel(private val abh: EinstellungenAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(PinAendernZustand())
    val stand: StateFlow<PinAendernZustand> = zustand.asStateFlow()
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    private val felder = PinPhase.entries.associateWith { CharArray(PinVerfahren.PIN_LAENGE.last) }
    private val laengen = PinPhase.entries.associateWith { 0 }.toMutableMap()

    private fun feld() = felder.getValue(zustand.value.phase)

    fun ziffer(z: Char) {
        val p = zustand.value.phase
        val n = laengen.getValue(p)
        val gesperrt = zustand.value.laeuft || zustand.value.fertig
        if (z !in '0'..'9' || n >= feld().size || gesperrt) return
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

    fun weiter() {
        val z = zustand.value
        if (laengen.getValue(z.phase) < PinRegeln.MINDESTLAENGE || z.laeuft || z.fertig) return
        when (z.phase) {
            PinPhase.ALT -> zustand.update { it.copy(phase = PinPhase.NEU, ziffern = 0) }
            PinPhase.NEU -> neuGeprueft()
            PinPhase.WIEDERHOLUNG -> aendern()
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
                is PinAenderung.AltePin -> altePin(r.antwort)
            }
        }
    }

    private fun altePin(a: Pinantwort): PinAendernZustand = when (a) {
        is Pinantwort.Falsch ->
            PinAendernZustand(meldung = R.string.pin_alt_falsch, meldungZahl = a.fehlversuche.toLong())
        is Pinantwort.Gesperrt ->
            PinAendernZustand(meldung = R.string.pin_alt_gesperrt, meldungZahl = sekunden(a.restMs))
        Pinantwort.NichtPruefbar -> PinAendernZustand(meldung = R.string.nachweis_nicht_pruefbar)
        Pinantwort.KeinePin -> PinAendernZustand(meldung = R.string.nachweis_keine_pin)
        Pinantwort.Bestanden -> PinAendernZustand()
    }

    private fun kopie(p: PinPhase) = felder.getValue(p).copyOf(laengen.getValue(p))

    private fun leeren(p: PinPhase) {
        felder.getValue(p).fill('\u0000')
        laengen[p] = 0
    }

    override fun onCleared() = PinPhase.entries.forEach(::leeren)

    private companion object {
        const val SEKUNDE_MS = 1_000L

        fun sekunden(ms: Long): Long = (ms + SEKUNDE_MS - 1) / SEKUNDE_MS
    }
}
