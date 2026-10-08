package de.ble1st.vigil.ui.nachweis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Route `Nachweis` (Plan §3.4): nur die PIN prüfen, ohne Auftrag (Einstieg für Einstellungen ab Dl. 2). */
class NachweisViewModel(abh: NachweisAbhaengigkeiten) : ViewModel() {
    private val bestanden = MutableStateFlow(false)
    val erbracht: StateFlow<Boolean> = bestanden.asStateFlow()
    val schutz: Boolean = abh.bildschirmschutz

    val fluss = Nachweisfluss(abh, viewModelScope) { fertig() }

    private fun fertig() {
        bestanden.value = fluss.zuletztBestanden
    }

    fun pruefen() {
        bestanden.value = false
        fluss.nurNachweis()
    }
}
