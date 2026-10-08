package de.ble1st.vigil.ui.waechter

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Die offene Auswahl einer Art: [gewaehlt] ⊆ erlaubte Menge (nie etwas anderes, [Reaktionenlogik.umschalten]). */
data class Reaktionsauswahl(val art: Ereignisart, val gewaehlt: Set<Reaktion>, val bisher: Set<Reaktion>)

/**
 * Zustand der Seite „Reaktionen“.
 *
 * @property belegung `null` = noch nicht gelesen bzw. nicht lesbar ([gelesen] unterscheidet).
 */
data class ReaktionenZustand(
    val belegung: Belegung? = null,
    val gelesen: Boolean = false,
    val auswahl: Reaktionsauswahl? = null,
    val laeuft: Boolean = false,
    @param:StringRes val meldung: Int? = null,
) {
    val zeilen: List<Reaktionszeile> get() = belegung?.let(Reaktionenlogik::zeilen).orEmpty()
}

/**
 * Seite „Reaktionen“ (Plan §3.4, E-13): je Ereignisart die wirksamen Reaktionen (Standard oder eigene Wahl);
 * Antippen öffnet die Auswahl **nur aus der erlaubten Menge** (E-81 bei der Notfall-PIN). Speichern und „Standard
 * wiederherstellen“ sind je ein `Auftrag.Reaktionswahl` (Herkunft OBERFLAECHE) durch den einen Änderungspfad – der
 * verlangt für **jede** Änderung die frische PIN ([Nachweisfluss]); eine Löschreaktion gibt es nicht (E-8/E-22).
 */
class ReaktionenViewModel(private val abh: ReaktionenAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(ReaktionenZustand())
    val stand: StateFlow<ReaktionenZustand> = zustand.asStateFlow()

    val fluss = Nachweisfluss(abh, viewModelScope) { e -> fertig(e) }
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    /** Auswahl einer Art öffnen (nur bei lesbarer Tabelle). */
    fun oeffnen(art: Ereignisart) {
        val b = zustand.value.belegung ?: return
        zustand.update { it.copy(auswahl = Reaktionsauswahl(art, b.fuer(art), b.fuer(art)), meldung = null) }
    }

    fun schliessen() = zustand.update { it.copy(auswahl = null) }

    /** Eine Reaktion an/ab – außerhalb der erlaubten Menge geschieht nichts. */
    fun umschalten(r: Reaktion) = zustand.update { z ->
        val a = z.auswahl ?: return@update z
        z.copy(auswahl = a.copy(gewaehlt = Reaktionenlogik.umschalten(a.art, a.gewaehlt, r)))
    }

    /** Speichern: leer ⇒ Hinweis, unverändert ⇒ nur schließen, sonst der Auftrag mit frischer PIN. */
    fun speichern() {
        val a = zustand.value.auswahl ?: return
        when {
            zustand.value.laeuft -> Unit
            a.gewaehlt.isEmpty() -> zustand.update { it.copy(meldung = R.string.re_mindestens_eine) }
            Reaktionstabelle.fehler(a.art, a.gewaehlt) != null ->
                zustand.update { it.copy(meldung = R.string.re_nicht_erlaubt) }
            a.gewaehlt == a.bisher -> schliessen()
            else -> auftrag(a.art, a.gewaehlt)
        }
    }

    /** „Standard wiederherstellen“ – ebenfalls ein Auftrag mit frischer PIN (die eigene Zeile entfällt). */
    fun standard() {
        val a = zustand.value.auswahl ?: return
        if (zustand.value.laeuft || zustand.value.belegung?.je?.containsKey(a.art) != true) return
        auftrag(a.art, Reaktionstabelle.standard(a.art))
    }

    private fun auftrag(art: Ereignisart, r: Set<Reaktion>) {
        zustand.update { it.copy(laeuft = true, meldung = null) }
        fluss.ausfuehren(Auftrag.Reaktionswahl(art, r, Herkunft.OBERFLAECHE))
    }

    private fun fertig(e: Ergebnis?) {
        val ok = e is Ergebnis.Ausgefuehrt && e.sollBestaetigt
        zustand.update {
            it.copy(
                laeuft = false,
                auswahl = if (ok) null else it.auswahl,
                meldung = when {
                    ok -> R.string.re_gespeichert
                    e is Ergebnis.Ausgefuehrt -> R.string.re_nicht_gespeichert
                    else -> null
                },
            )
        }
        viewModelScope.launch { neuLesen() }
    }

    private suspend fun neuLesen() {
        val b = abh.reaktionsbelegung()
        zustand.update { it.copy(belegung = b, gelesen = true) }
    }
}
