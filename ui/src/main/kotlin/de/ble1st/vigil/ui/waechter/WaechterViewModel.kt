package de.ble1st.vigil.ui.waechter

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.waechter.Gesundheitseintrag
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Zustand eines Wächters als Wort/Form (nie Farbe allein, nie Wald-Akzent als Status). [text] ist eine
 * String-Ressource, mit [mehrzahl] (F-1, Emulator-Nachtest 4) eine Plural-Ressource, deren Form [zahl] wählt
 * („1 app from unknown sources“/„2 apps …“).
 */
data class Waechterzustand(
    val stufe: StatusStufe,
    val text: Int,
    val zahl: Int? = null,
    val mehrzahl: Boolean = false
) {
    companion object {
        /** Zustand mit Zähler als Plural-Ressource [res]. */
        fun gezaehlt(stufe: StatusStufe, @PluralsRes res: Int, zahl: Int): Waechterzustand =
            Waechterzustand(stufe, res, zahl, mehrzahl = true)
    }
}

/**
 * Zustand der Wächter-Seiten.
 *
 * @property zeilen Protokollzeilen (für „letzte Ereignisse“ im Detail), einmal je Ansicht gelesen.
 * @property meldung Rückmeldung nach „Jetzt prüfen“/„Übernehmen“.
 */
data class WaechterZustand(
    val lage: Waechterlage? = null,
    val gelesen: Boolean = false,
    val zeilen: List<Kettenzeile>? = null,
    val laeuft: Boolean = false,
    @param:StringRes val meldung: Int? = null,
    val geprueft: Int? = null,
) {
    /**
     * **Zustand** eines Wächters aus seiner Grundlinie – getrennt vom Ausfall ([ausfall]): offen gemeldete Elemente ⇒
     * WARNUNG (ADB: GEFAHR), keine Grundlinie ⇒ HINWEIS, nicht im Soll ⇒ „aus“, sonst in Ordnung.
     */
    @Suppress("CyclomaticComplexMethod") // eine Zeile je Sonderfall, die Reihenfolge ist der Vorrang
    fun zustand(w: Waechter): Waechterzustand {
        val l = lage ?: return Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_unbekannt)
        val g = l.grundlinien
        return when {
            w !in l.verdrahtet -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_kommt)
            // F-Netzprotokoll-Auswertung (1.1.0): Zustand aus der Auswertung (eigene Datei), inaktiv mit eigenem Text.
            w == Waechter.NETZ_AUSWERTUNG -> Netzauswertungsanzeige.zustand(l.netz)
            w in l.aus && w in Waechterlogik.AUTOMATIK_EINSTELLUNG ->
                Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_aus_einstellung)
            w in l.aus -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_aus)
            w == Waechter.NETZWEG && l.netzwegAusgesetzt ->
                Waechterzustand(StatusStufe.WARNUNG, R.string.w_zustand_ausgesetzt)
            // #67: Ausweg-Bewerter – rot ist ein Zustand (WARNUNG), kein Ausfall.
            w == Waechter.AUSWEGE -> auswege(l.auswege)
            // #16 (E-17): nur Zustand der Systemfunktion – „aktiv“ oder „nicht lesbar“.
            w == Waechter.AUTO_REVOKE -> autoRevoke(l.gesundheit.von(w).gemeldet)
            w in Waechterlogik.ABLAEUFE -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_ablauf)
            g == null -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_unbekannt)
            // F-Rufumleitung, F-Kamera/Mikrofon bei Sperre (1.1.0): Zustand aus den eigenen Merkmalen der Grundlinie.
            w in EIGENER_ZUSTAND -> eigenerZustand(w, g.von(w), l.gesundheit.von(w).gemeldet)
            else -> grundlinie(w, g.von(w))
        }
    }

    /**
     * F-Rufumleitung (1.1.0): an ⇒ WARNUNG, keine aktive SIM ⇒ „ruht“ (Merkmal der Gesundheit). F-Kamera/Mikrofon bei
     * Sperre (1.1.0): gemeldete Sitzung (30 Tage) ⇒ WARNUNG, nur Hinweise ⇒ HINWEIS. F-Bildschirmübertragung (1.1.0):
     * gemeldetes Ziel (30 Tage) ⇒ WARNUNG, fremdes Ziel aktiv ⇒ HINWEIS. F-WLAN-Wächter (1.1.0): gemeldete
     * Verbindung (30 Tage) ⇒ WARNUNG, gerade mit offenem/WEP/OWE-Netz verbunden ⇒ HINWEIS.
     */
    private fun eigenerZustand(w: Waechter, g: Grundlinie?, gemeldet: String?): Waechterzustand = when (w) {
        Waechter.RUFUMLEITUNG -> Rufumleitungsanzeige.zustand(g, gemeldet)
        Waechter.BILDSCHIRM_UEBERTRAGUNG -> Uebertragungsanzeige.zustand(g)
        // Y-B2 (1.1.12): die Live-Lage nennt bei „Recht fehlt“ den genauen Grund (nur ungefähr erteilt).
        Waechter.WLAN_SICHERHEIT -> Wlananzeige.zustand(g, lage?.wlanOrt)
        else -> Sensoranzeige.zustand(g)
    }

    private fun auswege(b: de.ble1st.vigil.kern.waechter.Auswegbefund?): Waechterzustand = when {
        b == null -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_unbekannt)
        b.stufe != null -> Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_auswege_rot, b.pruefbar)
        else -> Waechterzustand.gezaehlt(StatusStufe.OK, R.plurals.w_zustand_auswege_ok, b.pruefbar)
    }

    private fun autoRevoke(text: String?): Waechterzustand = when {
        text == null -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_unbekannt)
        "zurücknehmen: an" in text -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_ar_aktiv)
        "zurücknehmen: aus" in text -> Waechterzustand(StatusStufe.WARNUNG, R.string.w_zustand_ar_aus)
        else -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_ar_unlesbar)
    }

    private fun grundlinie(w: Waechter, g: Grundlinie?): Waechterzustand = when {
        // M4-Gesamttest Befund 11: Wächter ohne Mengen-Grundlinie (Uhr-Marke, Sicherheitsprotokoll, Auto-Revoke, K-C)
        // laufen trotzdem – „noch keine Grundlinie“ wäre falsch.
        g == null && w in Waechterlogik.OHNE_GRUNDLINIE -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_laeuft)
        g == null -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_keine_grundlinie)
        // 16.10.2026: Installer-Herkunft und Tracker-Scan mit eigener Lage (Herkunftsanzeige.kt).
        // F-Eingriffswerkzeuge (1.1.0) ebenso (offener App-Befund ⇒ GEFAHR, nur Systembau ⇒ WARNUNG).
        w in Herkunftsanzeige.EIGENE_LAGE -> Herkunftsanzeige.zustand(w, g)
        // #33: „keine Displaysperre“ als Lage (die Grundlinie ist der Ist, auch ohne Sperre – kein Dauer-Alarm).
        w == Waechter.DISPLAYSPERRE && "sicher=false" in g.bekannt ->
            Waechterzustand(StatusStufe.WARNUNG, R.string.w_zustand_keine_sperre)
        w == Waechter.DISPLAYSPERRE -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_sperre_ok)
        // #34: ohne Biometrie ruht der Kanarienvogel.
        w == Waechter.BIOMETRIE && "ruht" in g.bekannt -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_ruht)
        w == Waechter.BIOMETRIE -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_kanarie)
        g.gemeldet.isNotEmpty() -> Waechterzustand(
            if (w == Waechter.ADB) StatusStufe.GEFAHR else StatusStufe.WARNUNG,
            R.string.w_zustand_gemeldet,
            g.gemeldet.size,
        )
        else -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_ok, g.bekannt.size)
    }

    /** **Ausfall** (Gesundheit #23): eigener Eintrag, unabhängig vom Zustand. */
    fun ausfall(w: Waechter): Gesundheitseintrag = lage?.gesundheit?.von(w) ?: Gesundheitseintrag()

    private companion object {
        /**
         * Wächter mit eigenem Zustand aus ihren Merkmalen (1.1.0: Rufumleitung, Kamera/Mikrofon bei Sperre,
         * Bildschirmübertragung, WLAN-Sicherheit).
         */
        val EIGENER_ZUSTAND: Set<Waechter> = setOf(
            Waechter.RUFUMLEITUNG, Waechter.SENSOR_BEI_SPERRE, Waechter.BILDSCHIRM_UEBERTRAGUNG,
            Waechter.WLAN_SICHERHEIT,
        )
    }
}

/**
 * Wächter und Wächter-Detail (Plan §3.4): Zustand und Ausfall je Wächter, „Jetzt prüfen“ (Gesamtlauf, E-70),
 * „Grundlinie übernehmen“ nur mit **frischer PIN im selben Vorgang** ([Nachweisfluss.mitPin], E-49).
 */
@Suppress("TooManyFunctions") // je Bedienelement der Wächter-Seiten eine Funktion (1.1.14: zweite WLAN-Stufe)
class WaechterViewModel(private val abh: WaechterAbhaengigkeiten) : ViewModel() {
    /** E-97: Änderungszähler der Lage (Protokollzeilen). */
    val lageStand: kotlinx.coroutines.flow.StateFlow<Long> get() = abh.lageStand

    /** AA-A1 (1.1.15): Zähler der Läufe des WLAN-Wächters – die sichtbare WLAN-Seite liest danach neu. */
    val wlanStand: StateFlow<Long> get() = abh.wlanStand

    private val zustand = MutableStateFlow(WaechterZustand())
    val stand: StateFlow<WaechterZustand> = zustand.asStateFlow()

    val fluss = Nachweisfluss(abh, viewModelScope) { fertig() }
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    /** „Jetzt prüfen“: alle Wächter laufen, danach neu lesen. */
    fun jetztPruefen() {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        viewModelScope.launch {
            val n = abh.gesamtlauf()
            zustand.update {
                it.copy(laeuft = false, geprueft = n, meldung = if (n == null) R.string.w_pruefen_fehler else null)
            }
            neuLesen()
        }
    }

    /** Grundlinie := Ist mit frischer PIN. */
    fun uebernehmen(w: Waechter) {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        fluss.mitPin { pin -> abh.grundlinieUebernehmen(w, pin) }
    }

    /**
     * Eine App der Installer-Herkunft ([paket]) mit frischer PIN als bekannt bestätigen (16.10.2026); seit 1.1.0 auch
     * „vertrauen“ eines Eingriffswerkzeugs (F-Eingriffswerkzeuge), eines Displays (F-Bildschirmübertragung,
     * [paket] = Schlüssel des Ziels), eines WLANs (F-WLAN-Wächter, [paket] = `<Netzschlüssel>-<Art>`) bzw. einer App
     * mit offenem Netzbefund (F-Netzprotokoll-Auswertung) – je mit eigenem Erfolgstext.
     */
    fun bestaetigen(w: Waechter, paket: String) {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        erfolgstext = when (w) {
            Waechter.EINGRIFFSWERKZEUGE -> R.string.w_ew_vertraut_ok
            Waechter.BILDSCHIRM_UEBERTRAGUNG -> R.string.w_bu_vertraut_ok
            Waechter.WLAN_SICHERHEIT -> R.string.w_wl_vertraut_ok
            Waechter.NETZ_AUSWERTUNG -> R.string.w_na_vertraut_ok
            else -> R.string.w_installer_bestaetigt
        }
        fluss.mitPin { pin -> abh.eintragBestaetigen(w, paket, pin) }
    }

    /**
     * **F-WLAN-Standortrecht (1.1.11):** „Netznamen prüfen“ einschalten – nach dem erklärenden Dialog und dem
     * Android-Dialog (das Recht erteilt der Nutzer dort); eine Verschärfung, darum ohne PIN.
     */
    fun wlanOrtEinschalten() {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        viewModelScope.launch {
            val ok = abh.wlanNetznamenEinschalten()
            val text = if (ok) R.string.w_wl_ort_an_ok else R.string.w_wl_ort_fehler
            zustand.update { it.copy(laeuft = false, meldung = text) }
            neuLesen()
            if (ok) nachlesen()
        }
    }

    /** F-WLAN-Standortrecht (1.1.11): ausschalten lockert die Überwachung – nur mit frischer PIN. */
    fun wlanOrtAusschalten() {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        erfolgstext = R.string.w_wl_ort_aus_ok
        fluss.mitPin { pin -> abh.wlanNetznamenAusMitPin(pin) }
    }

    /**
     * **Y-B5 (Feature-Test 12, 1.1.12):** Ergebnis der Standortrecht-Anfrage (Android-Dialog; `null` = nicht
     * abgelehnt) – sofort in der Lage der Seite und beim Dienst gemerkt: der Hinweis „abgelehnt“ übersteht so den
     * Neuaufbau der Oberfläche und das erneute Öffnen der Seite; mit erteiltem Recht verschwindet er.
     */
    fun wlanAnfrage(ablehnung: Wlanablehnung?) {
        zustand.update { z ->
            z.copy(lage = z.lage?.let { l -> l.copy(wlanOrt = l.wlanOrt?.copy(ablehnung = ablehnung)) })
        }
        viewModelScope.launch {
            abh.wlanAnfrageMerken(ablehnung)
            neuLesen()
        }
    }

    /**
     * **F-WLAN-Hintergrund (1.1.14, Plan E-114):** „Auch im Hintergrund prüfen“ einschalten – nach dem erklärenden
     * Dialog und „Immer zulassen“ auf der Einstellungsseite von Android (das Recht erteilt der Nutzer dort); eine
     * Verschärfung, darum ohne PIN.
     */
    fun wlanHintergrundEinschalten() {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        viewModelScope.launch {
            val ok = abh.wlanHintergrundEinschalten()
            val text = if (ok) R.string.w_wl_hg_an_ok else R.string.w_wl_hg_fehler
            zustand.update { it.copy(laeuft = false, meldung = text) }
            neuLesen()
            if (ok) nachlesen()
        }
    }

    /** F-WLAN-Hintergrund (1.1.14): ausschalten lockert die Überwachung – nur mit frischer PIN. */
    fun wlanHintergrundAusschalten() {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        erfolgstext = R.string.w_wl_hg_aus_ok
        fluss.mitPin { pin -> abh.wlanHintergrundAusMitPin(pin) }
    }

    /**
     * F-WLAN-Hintergrund (1.1.14): Ergebnis der Anfrage „Immer zulassen“ (`null` = erteilt) – sofort in der Lage und
     * beim Dienst gemerkt (wie [wlanAnfrage]).
     */
    fun wlanHintergrundAnfrage(ablehnung: Wlanablehnung?) {
        zustand.update { z ->
            z.copy(lage = z.lage?.let { l -> l.copy(wlanOrt = l.wlanOrt?.copy(hintergrundAblehnung = ablehnung)) })
        }
        viewModelScope.launch {
            abh.wlanHintergrundAnfrageMerken(ablehnung)
            neuLesen()
        }
    }

    /**
     * F-WLAN-Standortrecht (1.1.11): die WLAN-Seite ist sichtbar – bei aktiver Funktion meldet sich die Wache neu an;
     * danach einmal nachlesen (der Netzname kommt mit den Rückrufen, nicht im Takt).
     */
    fun wlanAuffrischen() {
        viewModelScope.launch { if (abh.wlanAuffrischen()) nachlesen() }
    }

    /** Einmal nach den Rückrufen und dem Wächterlauf (2 s entprellt) neu lesen. */
    private suspend fun nachlesen() {
        kotlinx.coroutines.delay(NACHLESEN_MS)
        neuLesen()
    }

    @StringRes
    private var erfolgstext: Int = R.string.w_uebernommen

    private fun fertig() {
        val ok = fluss.zuletztBestanden
        val text = erfolgstext
        erfolgstext = R.string.w_uebernommen
        zustand.update { it.copy(laeuft = false, meldung = if (ok) text else null) }
        viewModelScope.launch { neuLesen() }
    }

    private suspend fun neuLesen() {
        val l = abh.waechterlage()
        val z = abh.protokollZeilen()
        zustand.update { it.copy(lage = l, zeilen = z, gelesen = true) }
    }

    private companion object {
        /**
         * F-WLAN-Standortrecht (1.1.11): Rückrufe (sofort) + Entprellung des Signals (2 s) bzw. Nachlauf der Wache
         * (3,5 s) + Lauf.
         */
        const val NACHLESEN_MS = 5_000L
    }
}

/** Meldestufe → Status-Form der Design-Tokens (Text + Symbol). */
fun Meldestufe.alsStatus(): StatusStufe = when (this) {
    Meldestufe.GEFAHR -> StatusStufe.GEFAHR
    Meldestufe.WARNUNG -> StatusStufe.WARNUNG
    Meldestufe.HINWEIS -> StatusStufe.HINWEIS
}
