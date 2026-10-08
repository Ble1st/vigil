package de.ble1st.vigil.ui.start

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.sicherheit.PinMangel
import de.ble1st.vigil.kern.sicherheit.PinRegeln
import de.ble1st.vigil.kern.sicherheit.PinSetzung
import de.ble1st.vigil.kern.sicherheit.PinVerfahren
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Pflichtschritte in fester Reihenfolge (Plan §3.4 `Einfuehrung`). */
enum class Schritt { PIN, CODES, EXPORT, STUFE, ABSCHLUSS }

/**
 * Zustand der Einführung. Geheimnisse stehen nicht darin – außer den Codes, die genau einmal angezeigt werden
 * müssen ([codes], nach „notiert“ gelöscht). Von der PIN nur die Ziffernzahl.
 */
data class EinfuehrungZustand(
    val schritt: Schritt? = null,
    val lage: Einfuehrungslage? = null,
    val pinZweite: Boolean = false,
    val pinZiffern: Int = 0,
    @param:StringRes val meldung: Int? = null,
    val codes: List<String>? = null,
    val vorschau: Map<Stufe, Stufenvorschau> = emptyMap(),
    val gewaehlt: Stufe? = null,
    val adbSperre: Boolean = true,
    val ergebnis: Ergebnis.Ausgefuehrt? = null,
    val laeuft: Boolean = false,
    val fertig: Boolean = false,
) {
    /** 1-basiert für „Schritt n von 5“. */
    val nummer: Int get() = (schritt?.ordinal ?: 0) + 1
}

/**
 * Die Einführung (Plan §3.4, E-27, E-46): PIN → Codes → Export → Stufe → Abschluss, **nicht überspringbar** und
 * ohne Zurück. Der aktuelle Schritt ergibt sich immer aus dem gespeicherten Stand ([Einfuehrungslage]), nie aus der
 * Oberfläche – ein Neustart mitten in der Einführung setzt am ersten offenen Schritt fort. Die Stufe geht als
 * `Auftrag.Wahl` (Herkunft OBERFLAECHE) durch den einen Änderungspfad, mit Rückfragen über den [fluss].
 */
@Suppress("TooManyFunctions") // eine Funktion je Bedienung der fünf Schritte
class EinfuehrungViewModel(private val abh: EinfuehrungAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(EinfuehrungZustand())
    val stand: StateFlow<EinfuehrungZustand> = zustand.asStateFlow()

    val fluss = Nachweisfluss(abh, viewModelScope) { e -> stufeErgebnis(e) }
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    private val erste = CharArray(PinVerfahren.PIN_LAENGE.last)
    private val zweite = CharArray(PinVerfahren.PIN_LAENGE.last)
    private var laenge = 0
    private var erstLaenge = 0

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    // --- PIN ---

    fun ziffer(z: Char) {
        val s = zustand.value
        if (s.schritt != Schritt.PIN || z !in '0'..'9' || laenge >= erste.size) return
        (if (s.pinZweite) zweite else erste)[laenge++] = z
        zustand.update { it.copy(pinZiffern = laenge, meldung = null) }
    }

    fun loeschen() {
        val s = zustand.value
        if (laenge == 0) return
        (if (s.pinZweite) zweite else erste)[--laenge] = '\u0000'
        zustand.update { it.copy(pinZiffern = laenge) }
    }

    fun pinWeiter() {
        val s = zustand.value
        if (s.schritt != Schritt.PIN || laenge < PinRegeln.MINDESTLAENGE || s.laeuft) return
        if (s.pinZweite) pinSpeichern() else ersteGeprueft()
    }

    /** Erste Eingabe: Regeln aus `:kern` sofort prüfen, dann zur Wiederholung. */
    private fun ersteGeprueft() {
        val kopie = erste.copyOf(laenge)
        val mangel = PinRegeln.mangel(kopie)
        kopie.fill('\u0000')
        if (mangel != null) {
            pinNeu(text(mangel))
        } else {
            erstLaenge = laenge
            laenge = 0
            zustand.update { it.copy(pinZweite = true, pinZiffern = 0, meldung = null) }
        }
    }

    private fun pinSpeichern() {
        val a = erste.copyOf(erstLaenge)
        val b = zweite.copyOf(laenge)
        zustand.update { it.copy(laeuft = true) }
        viewModelScope.launch {
            val r = abh.pinSetzen(a, b)
            when (r) {
                PinSetzung.Gesetzt, PinSetzung.SchonGesetzt -> {
                    pinNeu(null)
                    neuLesen()
                }
                PinSetzung.Ungleich -> pinNeu(R.string.einf_pin_ungleich)
                is PinSetzung.Mangel -> pinNeu(text(r.mangel))
                PinSetzung.NichtSpeicherbar -> pinNeu(R.string.einf_pin_fehler)
            }
        }
    }

    private fun pinNeu(@StringRes meldung: Int?) {
        erste.fill('\u0000')
        zweite.fill('\u0000')
        laenge = 0
        erstLaenge = 0
        zustand.update { it.copy(pinZweite = false, pinZiffern = 0, meldung = meldung, laeuft = false) }
    }

    // --- Codes ---

    fun codesErzeugen() {
        val l = zustand.value.lage ?: return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        viewModelScope.launch {
            val codes = abh.codesErzeugen(ersetzen = l.codesVorhanden && !l.codesNotiert)
            zustand.update {
                val fehler = if (codes == null) R.string.einf_codes_fehler else null
                it.copy(codes = codes, laeuft = false, meldung = fehler)
            }
        }
    }

    fun codesNotiert() {
        if (zustand.value.codes == null) return
        viewModelScope.launch {
            if (abh.codesNotiert()) {
                zustand.update { it.copy(codes = null) }
                neuLesen()
            }
        }
    }

    // --- Export ---

    fun exportieren(ziel: Uri?) {
        if (ziel == null) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        viewModelScope.launch {
            val ok = abh.exportieren(ziel)
            zustand.update { it.copy(laeuft = false, meldung = if (ok) null else R.string.einf_export_fehler) }
            if (ok) neuLesen()
        }
    }

    // --- Stufe ---

    fun waehlen(s: Stufe) = zustand.update { it.copy(gewaehlt = s, ergebnis = null) }

    /** E-48: „ADB-Sperre jetzt“ (Standard an); aus ⇒ `debugging` im Auftrag abgewählt, Vorschau neu. */
    fun adbSperre(an: Boolean) {
        zustand.update { it.copy(adbSperre = an, ergebnis = null) }
        viewModelScope.launch {
            val v = vorschauen(an)
            zustand.update { it.copy(vorschau = v) }
        }
    }

    private suspend fun vorschauen(adb: Boolean): Map<Stufe, Stufenvorschau> =
        Stufe.entries.mapNotNull { s -> abh.vorschau(s, adb)?.let { s to it } }.toMap()

    fun anwenden() {
        val v = zustand.value.gewaehlt?.let { zustand.value.vorschau[it] } ?: return
        zustand.update { it.copy(laeuft = true, ergebnis = null) }
        fluss.ausfuehren(v.auftrag)
    }

    private fun stufeErgebnis(e: Ergebnis?) {
        zustand.update { it.copy(laeuft = false, ergebnis = e as? Ergebnis.Ausgefuehrt) }
        if (e != null) viewModelScope.launch { neuLesen() }
    }

    // --- Abschluss ---

    fun biometrie(an: Boolean) {
        viewModelScope.launch {
            abh.biometrieSetzen(an)
            neuLesen()
        }
    }

    fun abschliessen() {
        zustand.update { it.copy(laeuft = true) }
        viewModelScope.launch {
            val ok = abh.abschliessen()
            zustand.update { it.copy(laeuft = false, fertig = ok) }
        }
    }

    override fun onCleared() {
        erste.fill('\u0000')
        zweite.fill('\u0000')
    }

    private suspend fun neuLesen() {
        val l = abh.einfuehrungslage()
        val schritt = schritt(l)
        val vorschau = if (schritt == Schritt.STUFE && zustand.value.vorschau.isEmpty()) {
            vorschauen(zustand.value.adbSperre)
        } else {
            zustand.value.vorschau
        }
        zustand.update { it.copy(schritt = schritt, lage = l, vorschau = vorschau) }
    }

    companion object {
        const val SCHRITTE: Int = 5

        /** Der erste offene Pflichtschritt. */
        fun schritt(l: Einfuehrungslage): Schritt = when {
            !l.pinGesetzt -> Schritt.PIN
            !l.codesVorhanden || !l.codesNotiert -> Schritt.CODES
            !l.exportiert -> Schritt.EXPORT
            l.stufe == null -> Schritt.STUFE
            else -> Schritt.ABSCHLUSS
        }

        @StringRes
        fun text(m: PinMangel): Int = when (m) {
            PinMangel.LAENGE -> R.string.einf_pin_laenge
            PinMangel.NICHT_NUR_ZIFFERN -> R.string.einf_pin_ziffern
            PinMangel.ALLE_GLEICH -> R.string.einf_pin_gleich
            PinMangel.FOLGE -> R.string.einf_pin_folge
            PinMangel.MUSTER -> R.string.einf_pin_muster
            PinMangel.WIE_NOTFALL -> R.string.einf_pin_wie_notfall
        }
    }
}
