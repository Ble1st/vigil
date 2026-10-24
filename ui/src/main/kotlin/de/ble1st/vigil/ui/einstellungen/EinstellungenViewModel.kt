package de.ble1st.vigil.ui.einstellungen

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Schrittzaehlung
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Zustand der Einstellungsseiten (Einstellungen, Codes, Maßnahmenwerte).
 *
 * @property codes neue Codes – nur bis „notiert“ (Klartext genau einmal).
 * @property ergebnis letzter Auftrag einer Wertänderung (Rücklesen).
 */
data class EinstellungenZustand(
    val lage: Einstellungslage? = null,
    @param:StringRes val meldung: Int? = null,
    val codes: List<String>? = null,
    val ergebnis: Ergebnis.Ausgefuehrt? = null,
    val laeuft: Boolean = false,
    val eingabe: Eingabelage? = null,
    /** N20: offene Punkte der Checkliste „Gerät prüfen“ für die Einstellungen-Zeile; `null` = nicht gelesen. */
    val checklisteOffen: Int? = null,
)

/**
 * Einstellungen (Plan §3.4): Grund (Hinweise), Biometrie (E-49), Codes neu, Maßnahmenwerte (E-43), Export, Info.
 * Geschützte Änderungen gehen über [Nachweisfluss.mitPin] (frische PIN im selben Vorgang). Eine **Wertänderung bei
 * aktiver ID** läuft danach als `Auftrag.Einzeln(id, an)` (OBERFLAECHE) über den einen Änderungspfad: das Gerät
 * bekommt den neuen Wert und wird gegen genau ihn zurückgelesen. Lehnt der Pfad ab oder bricht der Nutzer ab, nimmt
 * die Seite den gespeicherten Wert zurück (Soll und Gerät bleiben beim alten Wert).
 */
class EinstellungenViewModel(
    private val abh: EinstellungenAbhaengigkeiten,
    private val eingabeQuelle: EingabeAbhaengigkeiten? = null,
    private val checkliste: ChecklisteAbhaengigkeiten? = null,
) : ViewModel() {
    private val zustand = MutableStateFlow(EinstellungenZustand())
    val stand: StateFlow<EinstellungenZustand> = zustand.asStateFlow()

    private enum class Phase { BIOMETRIE, CODES, WERT, WERT_AUFTRAG }

    private var phase: Phase? = null

    /**
     * B-9: welche ID die Wertänderung als Auftrag braucht – erst **nach** der PIN gegen den dann frisch gelesenen Soll
     * entschieden (vorher galt der Soll der offenen Seite: eine inzwischen eingeschaltete Richtlinie bekam den neuen
     * Wert nur gespeichert, nicht gesetzt). `null` = reine Speicherung.
     */
    private var wertId: ((Set<KatalogId>) -> KatalogId?)? = null

    val fluss = Nachweisfluss(abh, viewModelScope) { e -> fertig(e) }
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    private var mitEingabe = false

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    /** Seite „Eingabe“: zusätzlich die installierten Eingabe-Dienste lesen (bei jedem Neulesen). */
    fun ladenMitEingabe() {
        mitEingabe = true
        laden()
    }

    /**
     * Eingabe-Freigabe eines **Dritt**-Dienstes schalten (Plan §4.1): neuer Wert `eingabeFreigabe` ± Paket, sonst wie
     * jede Wertänderung – frische PIN, speichern, bei aktiver ID `Auftrag.Einzeln(accessibility_ime_allowlist)` durch
     * den Pfad (L4 prüft dort); System-Dienste haben keinen Schalter (immer erlaubt).
     */
    fun eingabeSchalten(e: Eingabeeintrag, an: Boolean) {
        val w = zustand.value.lage?.werte ?: return
        if (e.system) return
        val neu = if (an) w.eingabeFreigabe + e.paket else w.eingabeFreigabe - e.paket
        wert(w.copy(eingabeFreigabe = neu))
    }

    fun hinweise(an: Boolean) {
        viewModelScope.launch {
            abh.hinweiseSetzen(an)
            neuLesen()
        }
    }

    /** E-49: nur mit frischer PIN, nie mit Biometrie selbst. */
    fun biometrie(an: Boolean) = geschuetzt(Phase.BIOMETRIE) { pin -> abh.biometrieMitPin(pin, an) }

    /** Neue Codes (alte ungültig); Anzeige einmal bis „notiert“. */
    fun codesNeu() = geschuetzt(Phase.CODES) { pin ->
        val r = abh.codesNeu(pin)
        zustand.update { it.copy(codes = r.codes) }
        r.antwort
    }

    fun codesNotiert() = zustand.update { it.copy(codes = null, meldung = R.string.codes_fertig) }

    /** Einen Maßnahmenwert ändern: frische PIN, speichern, bei aktiver ID Auftrag über den Pfad. */
    fun wert(neu: Einstellwerte) {
        val l = zustand.value.lage
        val alt = l?.werte
        when {
            l == null || alt == null || neu == alt -> Unit
            neu.mangel() != null -> zustand.update { it.copy(meldung = R.string.werte_ungueltig) }
            else -> {
                val betroffen = alt.betroffen(neu)
                wertId = { soll -> betroffen.firstOrNull { it in soll } }
                geschuetzt(Phase.WERT) { pin -> abh.werteMitPin(pin, neu, alt) }
            }
        }
    }

    /**
     * Anzeige auf dem Sperrbildschirm (0.9.7): wie [wert] – frische PIN, speichern, dann `Auftrag.Einzeln(id, true)`
     * über den einen Pfad. Unterschied: Wird der Text **neu gesetzt** (nicht leer) und die ID steht noch nicht im Soll,
     * schaltet der Auftrag sie ein (eine Verschärfung, ohne eigenen Nachweis) – wer hier einen Text eingibt, will ihn
     * sehen. Ein leerer Wert bei ID außerhalb des Soll wird nur gespeichert. Das Zurücksetzen auf Systemstandard ist
     * **keine** Lockerung: die ID bleibt im Soll und setzt dann `null` (Systemstandard) – sie gilt wie jede
     * Wertänderung nur mit der PIN, aber ohne zweiten Nachweis. Ausschalten der Richtlinie bleibt im Katalog.
     */
    fun anzeige(neu: Einstellwerte) {
        val l = zustand.value.lage
        val alt = l?.werte
        when {
            l == null || alt == null || neu == alt -> Unit
            neu.mangel() != null -> zustand.update { it.copy(meldung = R.string.werte_ungueltig) }
            else -> {
                val betroffen = alt.betroffen(neu).firstOrNull { it in Einstellwerte.ANZEIGE_IDS }
                wertId = { soll -> betroffen?.takeIf { it in soll || !neu.anzeigeLeer(it) } }
                geschuetzt(Phase.WERT) { pin -> abh.werteMitPin(pin, neu, alt) }
            }
        }
    }

    fun exportieren(ziel: Uri?) {
        if (ziel == null) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        viewModelScope.launch {
            val ok = abh.exportieren(ziel)
            zustand.update { it.copy(laeuft = false, meldung = if (ok) R.string.export_ok else R.string.export_fehler) }
            neuLesen()
        }
    }

    private fun geschuetzt(p: Phase, pruefen: suspend (CharArray) -> Pinantwort) {
        if (zustand.value.laeuft) return
        phase = p
        zustand.update { it.copy(laeuft = true, meldung = null, ergebnis = null) }
        fluss.mitPin(pruefen)
    }

    private fun fertig(e: Ergebnis?) {
        val p = phase
        val bestanden = fluss.zuletztBestanden
        val kandidat = wertId
        wertId = null
        viewModelScope.launch {
            // B-9: der Soll von jetzt (nicht der beim Öffnen der Seite) entscheidet, ob der Wert gesetzt wird.
            val id = if (p == Phase.WERT && bestanden) kandidat?.invoke(abh.einstellungslage().soll) else null
            if (id != null) {
                phase = Phase.WERT_AUFTRAG
                // B-10: die eben eingegebene PIN gilt für den ganzen Vorgang – der Pfad bekommt ihren Nachweis
                // (FrischePin, ≤ 30 s), statt für die Lockerung (z. B. letztes FRP-Konto entfernt) erneut zu fragen.
                fluss.ausfuehren(Auftrag.Einzeln(id, true, Herkunft.OBERFLAECHE), vorabNachweis = true)
                return@launch
            }
            phase = null
            // B-06: „gespeichert“ nur bei einem ausgeführten Auftrag; sonst Rücknahme bzw. ehrlicher Hinweis.
            val ausgefuehrt = e as? Ergebnis.Ausgefuehrt
            val meldung = abschlussmeldung(p, bestanden, ausgefuehrt)
            zustand.update { it.copy(laeuft = false, meldung = meldung, ergebnis = ausgefuehrt) }
            neuLesen()
        }
    }

    @Suppress("CyclomaticComplexMethod") // je Abschluss (Phase × Ergebnis) eine Meldung, flach statt verschachtelt
    private suspend fun abschlussmeldung(p: Phase?, bestanden: Boolean, ausgefuehrt: Ergebnis.Ausgefuehrt?): Int? =
        when {
            p == Phase.WERT_AUFTRAG && ausgefuehrt == null -> {
                abh.werteZuruecknehmen()
                R.string.werte_zurueckgenommen
            }
            // B-4: hat Android den Wert abgelehnt (Schritt gescheitert oder wegen des Abbruchs nicht ausgeführt),
            // gilt am Gerät der alte – die Seite nimmt den gespeicherten Wert zurück, statt den neuen anzuzeigen.
            p == Phase.WERT_AUFTRAG && ausgefuehrt != null && Schrittzaehlung.aus(ausgefuehrt).abgelehnt -> {
                abh.werteZuruecknehmen()
                R.string.werte_abgelehnt
            }
            p == Phase.WERT_AUFTRAG && ausgefuehrt != null && Schrittzaehlung.aus(ausgefuehrt).nurNichtUnterstuetzt ->
                R.string.werte_nicht_unterstuetzt
            p == Phase.WERT_AUFTRAG && ausgefuehrt?.sollBestaetigt == false -> R.string.werte_nicht_uebernommen
            p == Phase.WERT_AUFTRAG || p == Phase.WERT && bestanden -> R.string.werte_gespeichert
            p == Phase.CODES && bestanden && zustand.value.codes == null -> R.string.codes_fehler
            else -> zustand.value.meldung
        }

    private suspend fun neuLesen() {
        val l = abh.einstellungslage()
        val e = if (mitEingabe) eingabeQuelle?.eingabelage() else null
        val offen = checkliste?.checklistenlage()?.offen
        zustand.update { it.copy(lage = l, eingabe = e, checklisteOffen = offen) }
    }
}
