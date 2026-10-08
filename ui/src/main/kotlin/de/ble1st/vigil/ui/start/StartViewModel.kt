package de.ble1st.vigil.ui.start

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.ui.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Die eine große Aussage der Startseite (Plan §3.2: einmal je Bildschirm, Satz mit Punkt). */
data class Aussage(@param:StringRes val text: Int, val stufe: StatusStufe, @param:StringRes val satz: Int? = null)

/** Zustand der Startseite: [lage] `null` = wird gelesen. */
data class StartZustand(val lage: Lage? = null, val aussage: Aussage = LAEDT) {
    companion object {
        val LAEDT = Aussage(R.string.start_aussage_laedt, StatusStufe.HINWEIS)
    }
}

/** Startseite (Plan §3.4): liest die [Lage] beim Öffnen und bei jeder Rückkehr ([laden]). */
class StartViewModel(private val abh: StartAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(StartZustand())
    val stand: StateFlow<StartZustand> = zustand.asStateFlow()

    fun laden() {
        viewModelScope.launch {
            val l = abh.lage()
            zustand.value = StartZustand(l, aussage(l))
        }
    }

    /**
     * M6-D2 Befund 2: im Vordergrund jede Änderung der Lage beobachten (entprellt) statt nur beim Fortsetzen zu lesen.
     * Läuft im Scope des Aufrufers (Seite: solange sie sichtbar ist).
     */
    suspend fun beobachten() {
        de.ble1st.vigil.ui.gemeinsam.beobachten(abh.lageStand) {
            val l = abh.lage()
            zustand.value = StartZustand(l, aussage(l))
        }
    }

    companion object {
        /** Ruhezeit, bevor die Startseite nach einer Änderung neu liest. */
        const val BEOBACHTEN_MS: Long = de.ble1st.vigil.ui.gemeinsam.BEOBACHTEN_MS

        /**
         * Reihenfolge: fremde Signatur (E-98) vor Bruch (Gefahr) vor Ausfall (M5-D3-Befund 1) vor Einführung
         * vor rotem Ausweg (E-99) vor Abweichungen/unprüfbar (Achtung) vor „Geschützt“. Ohne
         * Device Owner zeigt die Seite „Nicht verwaltet“ statt einer Aussage.
         */
        fun aussage(l: Lage): Aussage = when {
            // E-98: fremde Signatur (umgepackte App) ist eine Gefahr – vor allem anderen.
            l.fremdeSignatur -> Aussage(R.string.start_aussage_gefahr, StatusStufe.GEFAHR, R.string.start_satz_signatur)
            l.protokoll is Kettenbefund.Bruch ->
                Aussage(R.string.start_aussage_gefahr, StatusStufe.GEFAHR, R.string.start_satz_bruch)
            // M5-D3-Befund 1: ein Ausfall (Wächter konnte nicht prüfen) färbt die Aussage – Form AUSFALL, nie Akzent.
            l.ausfaelle.isNotEmpty() ->
                Aussage(R.string.start_aussage_ausfall, StatusStufe.AUSFALL, R.string.start_satz_ausfall)
            // E-38: Schlüssel fehlt – Protokoll nicht prüfbar und nicht schreibbar (keine Änderungen, E-29).
            l.schluesselFehlt ->
                Aussage(R.string.start_aussage_achtung, StatusStufe.WARNUNG, R.string.start_satz_schluessel)
            l.einfuehrungOffen ->
                Aussage(R.string.start_aussage_einfuehrung, StatusStufe.HINWEIS, R.string.start_satz_einfuehrung)
            // E-99: roter Ausweg-Zustand – Warnform, kein Wald-Akzent (am Emulator wegen E-45 dauerhaft, gewollt).
            l.auswegRot -> Aussage(R.string.start_aussage_auswege, StatusStufe.WARNUNG, R.string.start_satz_auswege)
            l.offen == null || l.offen > 0 ->
                Aussage(R.string.start_aussage_achtung, StatusStufe.WARNUNG, R.string.start_satz_offen)
            l.protokoll == null || l.protokoll is Kettenbefund.Unpruefbar ->
                Aussage(R.string.start_aussage_achtung, StatusStufe.WARNUNG, R.string.start_satz_unpruefbar)
            l.stufe == Stufe.FESTUNG -> Aussage(R.string.start_aussage_festung, StatusStufe.OK)
            l.stufe == Stufe.ALLTAG -> Aussage(R.string.start_aussage_alltag, StatusStufe.OK)
            else -> Aussage(R.string.start_aussage_keine_stufe, StatusStufe.HINWEIS)
        }
    }
}
