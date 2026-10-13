package de.ble1st.vigil.ui.frist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.frist.Frist
import de.ble1st.vigil.kern.frist.Fristantwort
import de.ble1st.vigil.kern.frist.Fristanzeige
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Zustand der Liste „Befristete Lockerungen“.
 *
 * @property offene die offenen Merker; `null` = noch nicht gelesen oder nicht lesbar ([gelesen]).
 * @property fehler die letzte Aktion ist nicht gelungen (Nachweis fehlt, Merker weg, Ausfall).
 * @property abgeschlossen Zähler beendeter Aktionen (BF-03: die Seite liest danach neu; ein Zähler geht anders als
 *   `laeuft` bei schneller Ausführung nicht in der Zusammenfassung des StateFlow verloren).
 */
data class FristZustand(
    val offene: List<Fristanzeige>? = null,
    val gelesen: Boolean = false,
    val laeuft: Boolean = false,
    val fehler: Boolean = false,
    val abgeschlossen: Int = 0,
)

/**
 * Liste der offenen Fristen mit **Jetzt wieder einschalten** (Verschärfung, ohne PIN), **Dauerhaft lockern** (Abbruch)
 * und **Verlängern** – die beiden Letzten nur mit frischem Nachweis für genau die IDs des Merkers: Die PIN wird über
 * den [fluss] abgefragt, danach stellt die Implementierung das Token aus und der Pfad prüft es selbst.
 */
class FristViewModel(private val abh: FristAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(FristZustand())
    val stand: StateFlow<FristZustand> = zustand.asStateFlow()

    private var ausstehend: (suspend () -> Fristantwort)? = null

    val fluss = Nachweisfluss(abh, viewModelScope) { _ -> nachweisFertig() }
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    /** Sofort wieder einschalten: eine Verschärfung durch den Pfad, kein Nachweis. */
    fun jetzt(nr: Long) {
        if (!beginnen()) return
        viewModelScope.launch {
            val b = abh.fristJetztZuruecknehmen(nr)
            ende(fehler = !b.ok)
        }
    }

    /** Lockerung dauerhaft lassen (Merker weg) – mit PIN. */
    fun abbrechen(nr: Long) = mitNachweis(nr) { freigabe -> abh.fristAbbrechen(nr, freigabe) }

    /** Frist von jetzt neu setzen – mit PIN. */
    fun verlaengern(nr: Long, frist: Frist) = mitNachweis(nr) { f -> abh.fristVerlaengern(nr, frist, f) }

    private fun mitNachweis(nr: Long, aktion: suspend (Freigabe) -> Fristantwort) {
        if (!beginnen()) return
        viewModelScope.launch {
            val bedarf = abh.fristNachweisbedarf(nr)
            if (bedarf == null) {
                ende(fehler = true)
                return@launch
            }
            val (umfang, bindung) = bedarf
            ausstehend = {
                val token = abh.nachweisAusstellen(umfang, bindung)
                if (token == null) {
                    Fristantwort.Fehler("kein Nachweis")
                } else {
                    aktion(Freigabe.KEINE.copy(nachweis = token))
                }
            }
            fluss.nurNachweis()
        }
    }

    private fun nachweisFertig() {
        val aktion = ausstehend
        ausstehend = null
        if (aktion == null || !fluss.zuletztBestanden) {
            zustand.update { it.copy(laeuft = false) }
            return
        }
        viewModelScope.launch { ende(fehler = aktion() != Fristantwort.Erledigt) }
    }

    private fun beginnen(): Boolean {
        if (zustand.value.laeuft) return false
        zustand.update { it.copy(laeuft = true, fehler = false) }
        return true
    }

    private suspend fun ende(fehler: Boolean) {
        zustand.update { it.copy(laeuft = false, fehler = fehler, abgeschlossen = it.abgeschlossen + 1) }
        neuLesen()
    }

    private suspend fun neuLesen() {
        val liste = abh.offeneFristen()
        zustand.update { it.copy(offene = liste, gelesen = true) }
    }
}
