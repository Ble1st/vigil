package de.ble1st.vigil.ui.nachweis

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.sicherheit.Bestaetigungswort
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.kern.sicherheit.PinRegeln
import de.ble1st.vigil.kern.sicherheit.PinVerfahren
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Meldung im PIN-Dialog (Texte in `strings.xml`). */
enum class PinMeldung { FALSCH, NICHT_PRUEFBAR, KEINE_PIN, BIOMETRIE_UNGUELTIG, BIOMETRIE_GESCHEITERT }

/** Was der Nachweis gerade zeigt; `null` = kein Dialog. Geheimnisse stehen nie im Zustand (nur die Ziffernzahl). */
sealed interface Dialogzustand {
    /**
     * Rückfrage der Prüfstelle ([codes]); [wortNoetig] = das Bestätigungswort muss getippt werden (L1, L7-Sperre),
     * [falsch] nach einer falschen Eingabe.
     */
    data class Wort(val codes: List<Pruefcode>, val wortNoetig: Boolean = true, val falsch: Boolean = false) :
        Dialogzustand

    /** PIN-Eingabe; [sperreRestS] > 0 = Bremse aktiv („noch n s“). */
    data class Pin(
        val ziffern: Int = 0,
        val meldung: PinMeldung? = null,
        val fehlversuche: Int = 0,
        val sperreRestS: Long = 0,
        val pruefend: Boolean = false,
        val biometrie: Boolean = false,
    ) : Dialogzustand

    /** Die Prüfstelle (oder der Pfad) verweigert: je Code ein Text und „was tun“. */
    data class Verweigert(val codes: List<Pruefcode>, val grund: String) : Dialogzustand
}

/**
 * Der Nachweis-Ablauf eines Auftrags (Plan §3.4 „Nachweis (Dialog-Route)“): [ausfuehren] schickt den Auftrag durch
 * den einen Änderungspfad; verlangt der Pfad eine Bestätigung (L1-Wort) oder einen frischen Nachweis, zeigt der
 * Fluss den passenden Dialog und wiederholt den **gleichen** Auftrag mit der ergänzten [Freigabe] – höchstens
 * [HOECHSTENS_LAEUFE]-mal. Der Nachweis ist das Token aus `FrischePin.nachweis`, an genau diesen Auftrag gebunden
 * (E-31); eine Sitzung allein ist nie Nachweis (V-M3-06).
 *
 * Läuft im `viewModelScope` des Aufrufers; [fertig] bekommt das letzte [Ergebnis] (`null` = abgebrochen oder,
 * bei [nurNachweis], bestanden ohne Auftrag).
 */
@Suppress("TooManyFunctions") // je Bedienung des Dialogs (Ziffer, Wort, Code, Biometrie, Abbruch) eine Funktion
class Nachweisfluss(
    private val abh: NachweisAbhaengigkeiten,
    private val scope: CoroutineScope,
    private val fertig: (Ergebnis?) -> Unit,
) {
    private val zustand = MutableStateFlow<Dialogzustand?>(null)
    val dialog: StateFlow<Dialogzustand?> = zustand.asStateFlow()

    private var auftrag: Auftrag? = null
    private var freigabe = Freigabe.KEINE
    private var benoetigt: Set<KatalogId> = emptySet()
    private var urteil: Urteil.Bestaetigung? = null
    private var laeufe = 0
    private var pruefer: (suspend (CharArray) -> Pinantwort)? = null
    private var ticker: Job? = null
    private val pin = CharArray(PinVerfahren.PIN_LAENGE.last)
    private var laenge = 0

    /** Die letzte PIN-/Biometrie-Abfrage dieses Flusses wurde bestanden. */
    var zuletztBestanden: Boolean = false
        private set

    /** Auftrag über den Pfad; Rückfragen erscheinen als [dialog]. */
    fun ausfuehren(a: Auftrag) {
        auftrag = a
        pruefer = null
        freigabe = Freigabe.KEINE
        laeufe = 0
        scope.launch { lauf() }
    }

    /** Nur die PIN prüfen (Route `Nachweis`): bestanden ⇒ `fertig(null)`, Token holt der Aufrufer selbst. */
    fun nurNachweis() {
        auftrag = null
        pruefer = null
        zuletztBestanden = false
        benoetigt = emptySet()
        scope.launch { pinZeigen() }
    }

    /**
     * **Frische PIN im selben Vorgang** (E-49): PIN-Dialog ohne Biometrie; [pruefen] bekommt die Eingabe und
     * führt die geschützte Aktion selbst aus (`Nachweisstelle.mitPin`). Bestanden ⇒ `fertig(null)` mit
     * [zuletztBestanden] = `true`.
     */
    fun mitPin(pruefen: suspend (CharArray) -> Pinantwort) {
        auftrag = null
        pruefer = pruefen
        zuletztBestanden = false
        benoetigt = emptySet()
        scope.launch { pinZeigen() }
    }

    fun ziffer(z: Char) {
        val p = zustand.value as? Dialogzustand.Pin ?: return
        val annehmen = !p.pruefend && p.sperreRestS == 0L
        if (z !in '0'..'9' || laenge >= pin.size || !annehmen) return
        pin[laenge++] = z
        zustand.value = p.copy(ziffern = laenge, meldung = null)
    }

    fun loeschen() {
        val p = zustand.value as? Dialogzustand.Pin ?: return
        if (laenge > 0) pin[--laenge] = '\u0000'
        zustand.value = p.copy(ziffern = laenge)
    }

    fun pinBestaetigen() {
        val p = zustand.value as? Dialogzustand.Pin ?: return
        if (laenge < PinRegeln.MINDESTLAENGE || p.pruefend) return
        val eingabe = pin.copyOf(laenge)
        pinLeeren()
        zustand.value = p.copy(ziffern = 0, pruefend = true, meldung = null)
        val eigen = pruefer
        scope.launch { pinAntwort(if (eigen != null) eigen(eingabe) else abh.pinPruefen(eingabe)) }
    }

    /** Das eingegebene Bestätigungswort (Groß/Klein egal, zeitkonstanter Vergleich in `:kern`). */
    fun wortBestaetigen(eingabe: String) {
        val u = urteil ?: return
        val w = u.wort
        if (w != null && !Bestaetigungswort.passt(eingabe, w)) {
            zustand.value = Dialogzustand.Wort(u.codes, wortNoetig = true, falsch = true)
            return
        }
        // Der Pfad vergleicht exakt: nach bestandenem Vergleich das kanonische Wort übergeben.
        freigabe = freigabe.copy(bestaetigt = freigabe.bestaetigt + u.codes, wort = w)
        zustand.value = null
        scope.launch { lauf() }
    }

    /** Biometrie bestanden: der Mac aus dem `CryptoObject` muss rechnen. */
    fun biometrieErgebnis(probe: (() -> Unit)?) {
        scope.launch {
            val ok = probe != null && abh.biometrieBestanden(probe)
            if (ok) bestanden() else pinMeldung(PinMeldung.BIOMETRIE_GESCHEITERT)
        }
    }

    /** Schlüssel für den Prompt (`Mac` als CryptoObject) – auf dem Strang der Implementierung. */
    suspend fun biometrieVorbereiten(): Biometriezugang = abh.biometrieVorbereiten()

    /** Der Biometrie-Schlüssel war ungültig: Hinweis, weiter mit PIN. */
    fun biometrieUngueltig() {
        val p = zustand.value as? Dialogzustand.Pin ?: return
        zustand.value = p.copy(biometrie = false, meldung = PinMeldung.BIOMETRIE_UNGUELTIG)
    }

    fun abbrechen() {
        zuletztBestanden = false
        pinLeeren()
        ticker?.cancel()
        zustand.value = null
        auftrag = null
        fertig(null)
    }

    private suspend fun lauf() {
        val a = auftrag ?: return
        if (++laeufe > HOECHSTENS_LAEUFE) {
            zustand.value = Dialogzustand.Verweigert(emptyList(), "zu viele Rückfragen")
            return
        }
        when (val e = abh.ausfuehren(a, freigabe)) {
            is Ergebnis.BrauchtBestaetigung -> {
                urteil = e.urteil
                zustand.value = Dialogzustand.Wort(e.urteil.codes, wortNoetig = e.urteil.wort != null)
            }
            is Ergebnis.BrauchtFrischePin -> {
                benoetigt = e.ids
                pinZeigen()
            }
            is Ergebnis.Verweigert -> zustand.value = Dialogzustand.Verweigert(e.codes, e.grund)
            is Ergebnis.Abgebrochen -> zustand.value = Dialogzustand.Verweigert(emptyList(), e.grund)
            is Ergebnis.Ausgefuehrt -> {
                zustand.value = null
                auftrag = null
                fertig(e)
            }
        }
    }

    private suspend fun pinZeigen() {
        val lage = abh.nachweislage()
        val bio = pruefer == null && abh.biometrieZugelassen()
        pinLeeren()
        zustand.value = Dialogzustand.Pin(biometrie = bio, sperreRestS = sekunden(lage.sperreRestMs))
        if (lage.sperreRestMs > 0) zaehlen()
    }

    private suspend fun pinAntwort(a: Pinantwort) {
        when (a) {
            Pinantwort.Bestanden -> bestanden()
            is Pinantwort.Falsch -> {
                val rest = sekunden(a.restMs)
                val n = a.fehlversuche
                aktualisieren { it.copy(meldung = PinMeldung.FALSCH, fehlversuche = n, sperreRestS = rest) }
                if (a.restMs > 0) zaehlen()
            }
            is Pinantwort.Gesperrt -> {
                aktualisieren { it.copy(sperreRestS = sekunden(a.restMs)) }
                zaehlen()
            }
            Pinantwort.NichtPruefbar -> pinMeldung(PinMeldung.NICHT_PRUEFBAR)
            Pinantwort.KeinePin -> pinMeldung(PinMeldung.KEINE_PIN)
        }
    }

    private suspend fun bestanden() {
        zuletztBestanden = true
        val a = auftrag
        zustand.value = null
        if (a == null) {
            fertig(null)
            return
        }
        freigabe = freigabe.copy(nachweis = abh.nachweisAusstellen(benoetigt, a))
        lauf()
    }

    private fun pinMeldung(m: PinMeldung) = aktualisieren { it.copy(meldung = m) }

    private fun aktualisieren(f: (Dialogzustand.Pin) -> Dialogzustand.Pin) {
        val p = zustand.value as? Dialogzustand.Pin ?: return
        zustand.value = f(p.copy(pruefend = false))
    }

    /** Countdown der Bremse, sekündlich. */
    private fun zaehlen() {
        ticker?.cancel()
        ticker = scope.launch {
            while (((zustand.value as? Dialogzustand.Pin)?.sperreRestS ?: 0L) > 0L) {
                delay(SEKUNDE_MS)
                aktualisieren { it.copy(sperreRestS = (it.sperreRestS - 1).coerceAtLeast(0)) }
            }
        }
    }

    private fun pinLeeren() {
        pin.fill('\u0000')
        laenge = 0
    }

    private companion object {
        const val HOECHSTENS_LAEUFE = 4
        const val SEKUNDE_MS = 1_000L

        fun sekunden(ms: Long): Long = (ms + SEKUNDE_MS - 1) / SEKUNDE_MS
    }
}
