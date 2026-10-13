package de.ble1st.vigil.ui.schutz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.frist.Frist
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.ui.frist.FristAbhaengigkeiten
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Zustand der Schutz-Seiten.
 *
 * @property gelesen die Lage wurde mindestens einmal gelesen ([lage] `null` danach = nicht lesbar).
 * @property entwurf Stufen-Entwurf (nur Stufen-Seite), `null` bis zur ersten Lage.
 * @property ergebnis letzter ausgeführter Auftrag (Rücklesen je Schritt).
 * @property abgebrochen der letzte Auftrag wurde abgebrochen oder verweigert (nichts geändert).
 */
data class SchutzZustand(
    val lage: Schutzlage? = null,
    val gelesen: Boolean = false,
    val entwurf: Stufenentwurf? = null,
    val ergebnis: Ergebnis.Ausgefuehrt? = null,
    val abgebrochen: Boolean = false,
    val laeuft: Boolean = false,
) {
    /** Wahl aus dem Entwurf (gegen die gespeicherte Wahl). */
    val neueWahl get() = lage?.let { l -> entwurf?.let { Stufenlogik.wahl(l.wahl, it) } }

    /** Vorschau-Diff des Entwurfs gegen den Soll. */
    val diff: Stufendiff?
        get() = lage?.let { l -> neueWahl?.let { Stufenlogik.diff(l.soll, it, l.frpFuerVorschau) } }

    /** E-48: ADB-Sperre der gewählten Stufe ist offen. */
    val adbOffen: Boolean get() = lage?.let { Stufenlogik.adbOffen(it.wahl, it.soll) } == true
}

/**
 * Stufen-Seite, Katalog und Richtlinien-Detail (Plan §3.4 `Schutz`, `Katalog`, `Richtlinie/{id}`): je Seite eine
 * Instanz. Jede Änderung ist ein Auftrag (`Auftrag.Wahl` bzw. `Auftrag.Einzeln`, Herkunft OBERFLAECHE) durch den
 * einen Änderungspfad über den [fluss] – der Pfad verlangt Wort (L1) und PIN (jede Abschwächung, z. B. Festung →
 * Alltag) selbst; die Seite zeigt vorher den exakten Diff.
 */
class SchutzViewModel(
    private val abh: SchutzAbhaengigkeiten,
    /** F1: befristete Lockerung (`null` = nicht verdrahtet, dann nur „dauerhaft“). */
    private val fristen: FristAbhaengigkeiten? = null,
) : ViewModel() {
    private val zustand = MutableStateFlow(SchutzZustand())
    val stand: StateFlow<SchutzZustand> = zustand.asStateFlow()

    val fluss = Nachweisfluss(abh, viewModelScope) { e -> fertig(e) }
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    fun laden() {
        viewModelScope.launch { neuLesen(entwurfNeu = zustand.value.entwurf == null) }
    }

    fun stufe(s: Stufe) = entwurf { it.copy(stufe = s) }

    fun unterwegs(an: Boolean) = entwurf { it.copy(unterwegs = an) }

    fun adbSperre(an: Boolean) = entwurf { it.copy(adbSperre = an) }

    /** Den Entwurf als `Auftrag.Wahl` durch den Pfad (Diff vorher sichtbar). */
    fun anwenden() {
        val w = zustand.value.neueWahl ?: return
        if (zustand.value.diff?.leer != false) return
        start(Auftrag.Wahl(w, Herkunft.OBERFLAECHE))
    }

    /** Einzelschalter, Katalog-Zeile, Richtlinien-Detail, „ADB-Sperre jetzt setzen“: eine ID über den Pfad. */
    fun einzeln(id: KatalogId, an: Boolean) = start(Auftrag.Einzeln(id, an, Herkunft.OBERFLAECHE))

    /** Kann die Richtlinienseite eine Frist anbieten? */
    val fristMoeglich: Boolean get() = fristen != null

    /**
     * F1: eine ID **befristet** lockern – derselbe Auftrag, Nachweis und Pfad wie [einzeln]; der Merker entsteht im
     * Pfad vor der Lockerung, die Rücknahme macht Vigil nach Ablauf selbst.
     */
    fun befristet(id: KatalogId, frist: Frist) {
        val f = fristen ?: return einzeln(id, false)
        start(Auftrag.Einzeln(id, false, Herkunft.OBERFLAECHE)) { a, fg -> f.befristetLockern(a, fg, frist) }
    }

    /** E-48: „ADB-Sperre jetzt setzen“ – L1-Wort und PIN verlangt der Pfad. */
    fun adbJetztSetzen() = einzeln(Stufenlogik.DEBUGGING, true)

    private fun start(a: Auftrag, ausfuehrer: (suspend (Auftrag, Freigabe) -> Ergebnis)? = null) {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, ergebnis = null, abgebrochen = false) }
        fluss.ausfuehren(a, ausfuehrer = ausfuehrer)
    }

    private fun entwurf(f: (Stufenentwurf) -> Stufenentwurf) =
        zustand.update { z -> z.copy(entwurf = z.entwurf?.let(f), ergebnis = null, abgebrochen = false) }

    private fun fertig(e: Ergebnis?) {
        zustand.update { it.copy(laeuft = false, ergebnis = e as? Ergebnis.Ausgefuehrt, abgebrochen = e == null) }
        viewModelScope.launch { neuLesen(entwurfNeu = e != null) }
    }

    private suspend fun neuLesen(entwurfNeu: Boolean) {
        val l = abh.schutzlage()
        zustand.update { z ->
            val e = if (entwurfNeu || z.entwurf == null) l?.let { Stufenlogik.entwurf(it.wahl) } else z.entwurf
            z.copy(lage = l, gelesen = true, entwurf = e)
        }
    }
}
