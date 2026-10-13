package de.ble1st.vigil.ui.waechter

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.sicherheit.NotfallSetzung
import de.ble1st.vigil.kern.sicherheit.PinRegeln
import de.ble1st.vigil.kern.sicherheit.PinVerfahren
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Offene Eingabe einer neuen Notfall-PIN (zweimal); Ziffern nur als Zahl, nie im Zustand. */
data class Notfalleingabe(val zweite: Boolean = false, val ziffern: Int = 0, @param:StringRes val meldung: Int? = null)

/** Zustand der Seite „Automatik“. */
data class AutomatikZustand(
    val stand: Automatikstand? = null,
    val gelesen: Boolean = false,
    val laeuft: Boolean = false,
    @param:StringRes val meldung: Int? = null,
    val notfall: Notfalleingabe? = null,
)

/**
 * Seite „Automatik“ (Plan §3.4, M5 Dl. 4): Katalog-Schalter (USB-Auto-Sperre, Diebstahl-Sperre, Inaktivitäts- und
 * täglicher Neustart, Forensik-Schutz) als `Auftrag.Einzeln` über den Pfad; Automatik-Einstellwerte (E-86) mit
 * frischer PIN; **E-78** USB-Hardware: Einschalten mit Bestätigungswort **und** PIN, Ausschalten mit PIN; Zubehör
 * vertrauen nur **AOA** (D1-3) mit PIN, entfernen ohne; Notfall-PIN (#43) zweimal eingeben, dann Haupt-PIN – nie
 * gleich der Haupt-PIN.
 */
@Suppress("TooManyFunctions") // je Bedienelement der Seite eine Funktion
class AutomatikViewModel(private val abh: AutomatikAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(AutomatikZustand())
    val stand: StateFlow<AutomatikZustand> = zustand.asStateFlow()

    private enum class Phase { AUFTRAG, WERTE, ZUBEHOER, NOTFALL, NOTFALL_WEG }

    private var phase: Phase? = null
    private var notfallSetzung: NotfallSetzung? = null
    private val neu = CharArray(PinVerfahren.PIN_LAENGE.last)
    private var neuLaenge = 0
    private val wdh = CharArray(PinVerfahren.PIN_LAENGE.last)
    private var wdhLaenge = 0

    val fluss = Nachweisfluss(abh, viewModelScope) { e -> fertig(e) }
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    /** Katalog-Schalter: `Auftrag.Einzeln` (OBERFLAECHE) über den Pfad – Abschalten verlangt dort die frische PIN. */
    fun richtlinie(id: KatalogId, an: Boolean) {
        if (!bereit()) return
        start(Phase.AUFTRAG)
        fluss.ausfuehren(Auftrag.Einzeln(id, an, Herkunft.OBERFLAECHE))
    }

    /** Automatik-Einstellwerte (nur gültige) mit frischer PIN. */
    fun werte(neuWerte: Einstellwerte) {
        val alt = zustand.value.stand?.werte ?: return
        when {
            !bereit() || neuWerte == alt -> Unit
            neuWerte.mangel() != null -> zustand.update { it.copy(meldung = R.string.au_ungueltig) }
            else -> {
                start(Phase.WERTE)
                fluss.mitPin { pin -> abh.automatikMitPin(pin, neuWerte, alt) }
            }
        }
    }

    /**
     * **E-78** USB-Hardware-Sperre: Einschalten nur mit Bestätigungswort (L1 ADB – kappt Laden-Daten und adb) **und**
     * frischer PIN; nur wenn das Gerät es kann. Ausschalten = Lockerung mit PIN.
     */
    fun usbHardware(an: Boolean) {
        val s = zustand.value.stand
        val w = s?.werte
        when {
            w == null || !bereit() || w.usbHardware == an -> Unit
            !an -> werte(w.copy(usbHardware = false))
            s?.usbAbschaltbar != true -> zustand.update { it.copy(meldung = R.string.au_usb_hw_nicht_moeglich) }
            else -> {
                start(Phase.WERTE)
                fluss.mitWortUndPin(listOf(Pruefcode.L1_ADB_BESTAETIGEN)) { pin ->
                    abh.automatikMitPin(pin, w.copy(usbHardware = true), w)
                }
            }
        }
    }

    /** D1-3: nur AOA-Zubehör ist vertrauensfähig – für andere Einträge geschieht nichts. */
    fun vertrauen(z: Zubehoer) {
        if (!bereit() || !z.istAoa || z.vertraut) return
        start(Phase.ZUBEHOER)
        fluss.mitPin { pin -> abh.zubehoerVertrauen(pin, z.schluessel) }
    }

    /** Eintrag entfernen (auch das Vertrauen) – Verschärfung, ohne PIN. */
    fun entfernen(z: Zubehoer) {
        if (!bereit()) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        viewModelScope.launch {
            val ok = abh.zubehoerEntfernen(z.schluessel)
            zustand.update { it.copy(laeuft = false, meldung = if (ok) R.string.au_zubehoer_entfernt else null) }
            neuLesen()
        }
    }

    // --- Notfall-PIN (#43) ---

    fun notfallStarten() {
        if (!bereit()) return
        leeren()
        zustand.update { it.copy(notfall = Notfalleingabe(), meldung = null) }
    }

    fun notfallZiffer(z: Char) {
        val n = zustand.value.notfall ?: return
        if (z !in '0'..'9') return
        if (n.zweite && wdhLaenge < wdh.size) wdh[wdhLaenge++] = z
        if (!n.zweite && neuLaenge < neu.size) neu[neuLaenge++] = z
        zustand.update { it.copy(notfall = n.copy(ziffern = if (n.zweite) wdhLaenge else neuLaenge, meldung = null)) }
    }

    fun notfallLoeschen() {
        val n = zustand.value.notfall ?: return
        if (n.zweite && wdhLaenge > 0) wdh[--wdhLaenge] = '\u0000'
        if (!n.zweite && neuLaenge > 0) neu[--neuLaenge] = '\u0000'
        zustand.update { it.copy(notfall = n.copy(ziffern = if (n.zweite) wdhLaenge else neuLaenge)) }
    }

    /** Erste Eingabe: Regeln prüfen; zweite: gleich? Dann die Haupt-PIN (frisch) und setzen. */
    fun notfallWeiter() {
        val n = zustand.value.notfall ?: return
        when {
            !n.zweite -> notfallErste()
            !neu.copyOf(neuLaenge).contentEquals(wdh.copyOf(wdhLaenge)) -> {
                leeren()
                zustand.update { it.copy(notfall = Notfalleingabe(meldung = R.string.au_notfall_ungleich)) }
            }
            else -> notfallSetzen()
        }
    }

    /** Erste Eingabe: Regeln (6–16 Ziffern, keine Folge, kein Muster). */
    private fun notfallErste() {
        val m = if (PinRegeln.mangel(neu.copyOf(neuLaenge)) != null) R.string.au_notfall_regeln else null
        if (m != null) {
            neu.fill('\u0000')
            neuLaenge = 0
        }
        zustand.update { it.copy(notfall = Notfalleingabe(zweite = m == null, meldung = m)) }
    }

    private fun notfallSetzen() {
        val a = neu.copyOf(neuLaenge)
        val b = wdh.copyOf(wdhLaenge)
        leeren()
        zustand.update { it.copy(notfall = null) }
        start(Phase.NOTFALL)
        notfallSetzung = null
        fluss.mitPin { pin ->
            val r = abh.notfallMitPin(pin, a, b)
            notfallSetzung = r.setzung
            r.antwort
        }
    }

    fun notfallAbbrechen() {
        leeren()
        zustand.update { it.copy(notfall = null) }
    }

    fun notfallEntfernen() {
        if (!bereit()) return
        start(Phase.NOTFALL_WEG)
        fluss.mitPin { pin -> abh.notfallEntfernen(pin) }
    }

    private fun leeren() {
        neu.fill('\u0000')
        wdh.fill('\u0000')
        neuLaenge = 0
        wdhLaenge = 0
    }

    private fun bereit(): Boolean = !zustand.value.laeuft && zustand.value.stand != null

    private fun start(p: Phase) {
        phase = p
        zustand.update { it.copy(laeuft = true, meldung = null) }
    }

    private fun fertig(e: Ergebnis?) {
        val p = phase
        val ok = fluss.zuletztBestanden
        phase = null
        val meldung = when (p) {
            Phase.AUFTRAG -> if (e is Ergebnis.Ausgefuehrt) R.string.au_ausgefuehrt else null
            Phase.WERTE -> if (ok) R.string.au_gespeichert else null
            Phase.ZUBEHOER -> if (ok) R.string.au_zubehoer_vertraut else null
            Phase.NOTFALL -> if (ok) notfallText(notfallSetzung) else null
            Phase.NOTFALL_WEG -> if (ok) R.string.au_notfall_entfernt else null
            null -> null
        }
        zustand.update { it.copy(laeuft = false, meldung = meldung) }
        viewModelScope.launch { neuLesen() }
    }

    private suspend fun neuLesen() {
        val s = abh.automatikstand()
        zustand.update { it.copy(stand = s, gelesen = true) }
    }

    companion object {
        /** Ergebnis des Setzens als Text – „gleich der Haupt-PIN“ mit eigenem Fehlertext. */
        @StringRes
        fun notfallText(s: NotfallSetzung?): Int = when (s) {
            NotfallSetzung.Gesetzt -> R.string.au_notfall_gesetzt
            NotfallSetzung.GleichHauptPin -> R.string.au_notfall_gleich
            NotfallSetzung.Ungleich -> R.string.au_notfall_ungleich
            is NotfallSetzung.Mangel -> R.string.au_notfall_regeln
            NotfallSetzung.KeineHauptPin -> R.string.au_notfall_keine_pin
            NotfallSetzung.NichtSpeicherbar, null -> R.string.au_notfall_fehler
        }

        /** Antwort der Haupt-PIN ohne Setzen (falsche PIN bleibt im Dialog). */
        fun bestanden(a: Pinantwort): Boolean = a == Pinantwort.Bestanden
    }
}
