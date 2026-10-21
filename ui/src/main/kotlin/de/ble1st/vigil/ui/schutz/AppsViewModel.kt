package de.ble1st.vigil.ui.schutz

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.waechter.Appbefund
import de.ble1st.vigil.kern.waechter.Appquelle
import de.ble1st.vigil.kern.waechter.Appregel
import de.ble1st.vigil.kern.waechter.Appregister
import de.ble1st.vigil.kern.waechter.Appzustand
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import de.ble1st.vigil.ui.schutz.apps.Appsfilter
import de.ble1st.vigil.ui.schutz.apps.Appsliste
import de.ble1st.vigil.ui.schutz.apps.alsSicht
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Eine Dritt-App für die Apps-Seite (gelesen in `:app` über den App-Leser und den gespeicherten `Appstand`).
 *
 * @property pausiert Android meldet die App als pausiert (`null` = nicht lesbar).
 * @property vonVigilPausiert Vigil hat sie pausiert (Zero-Trust/Reaktion) – nur dann bietet die Seite „Freigeben“.
 * @property entzogen von Vigil entzogene Rechte (nur diese lassen sich zurückgeben, auch Sensorrechte –
 *   s. [Appslogik]).
 * @property geschuetzt die Prüfstelle (L3) verweigert jede Verschärfung (Notfall-, Telefon-, Startbildschirm-,
 *   Tastatur-, Installer-Paket): die Seite bietet dann kein Pausieren und Verweigern an (Quelle: `Fakten.kritische`,
 *   gefüllt in `:app/Seitenlagen`; Standard `false`).
 * @property mobildatenGesperrt Vigil sperrt ihr Mobilfunkdaten (Soll); [mobildatenIst] das Rücklesen der
 *   Sperrliste (`null` = nicht lesbar).
 * @property browserGehaertet Vigil hat den Browser gehärtet (Soll); [browserIst] das Rücklesen des Bündels hält das
 *   volle Profil (`null` = nicht lesbar oder kein unterstützter Browser).
 * @property system vorinstallierte System-App: in der Liste nur unter den Filtern „System“, „Pausiert“ und
 *   „Abweichung“ (`Appsliste`), gekennzeichnet; Pausieren mit Warnhinweis, kein Rechte-Verweigern.
 * @property zurueckgegeben vom Nutzer zurückgegebene Rechte (`Appstand.zurueckgegeben`): der Berechtigungs-Wächter
 *   entzieht sie nicht erneut; erteilen muss der Nutzer sie selbst in Android.
 */
data class Appzeile(
    val paket: String,
    val name: String,
    val quelle: Appquelle,
    val installer: String?,
    val pausiert: Boolean?,
    val vonVigilPausiert: Boolean,
    val freigegeben: Boolean,
    val vertraut: Boolean,
    val befunde: Set<Appbefund>,
    val angefordert: Set<String>,
    val gewaehrt: Set<String>,
    val entzogen: Set<String>,
    val geschuetzt: Boolean = false,
    val mobildatenGesperrt: Boolean = false,
    val mobildatenIst: Boolean? = null,
    val browserGehaertet: Boolean = false,
    val browserIst: Boolean? = null,
    val system: Boolean = false,
    val zurueckgegeben: Set<String> = emptySet(),
)

/** Lage der Apps-Seite; [zeroTrustAn] = `app_allowlist_suspension` im Soll (sonst Hinweisband). */
data class Appslage(val apps: List<Appzeile>, val zeroTrustAn: Boolean)

/** Was `ui.schutz` für die Apps-Seite braucht; `:app` implementiert es. Aufträge nur über den Pfad. */
interface AppsAbhaengigkeiten : NachweisAbhaengigkeiten {
    /** `null` = Apps oder App-Listen nicht lesbar. */
    suspend fun appslage(): Appslage?
}

/** Status einer App als Wort (Reihenfolge = Vorrang). */
enum class Appstatus(@param:StringRes val wort: Int) {
    PAUSIERT(R.string.apps_status_pausiert),
    AUFFAELLIG(R.string.apps_status_auffaellig),
    VERTRAUT(R.string.apps_status_vertraut),
    FREIGEGEBEN(R.string.apps_status_freigegeben),
    UNAUFFAELLIG(R.string.apps_status_ok),
}

/** Reine Regeln der Apps-Seite (Tests ohne Android). */
object Appslogik {
    fun status(a: Appzeile): Appstatus = when {
        a.pausiert == true -> Appstatus.PAUSIERT
        a.vertraut -> Appstatus.VERTRAUT
        // M4-Gesamttest Befund 3: eine Freigabe muss sichtbar sein, auch wenn die App auffällig bleibt.
        a.freigegeben -> Appstatus.FREIGEGEBEN
        a.befunde.isNotEmpty() -> Appstatus.AUFFAELLIG
        else -> Appstatus.UNAUFFAELLIG
    }

    /**
     * Rechte mit „Zurückgeben“-Knopf: alle von Vigil entzogenen, **auch Sensorrechte**. Zurückgeben heißt `DEFAULT`
     * (Vigils Festlegung fällt weg), nie `GRANTED` (Plan §4.1, Konsist „Sensorrechte nie GRANTED“) – ohne Rückgabe
     * bliebe ein entzogenes Recht in den Android-Einstellungen gesperrt.
     */
    fun zurueckgebbar(a: Appzeile): Set<String> = a.entzogen.toSortedSet()

    /**
     * Zurückgegebene, aber (noch) nicht erteilte Rechte: Hinweis und Knopf zu den App-Einstellungen von Android –
     * erteilen kann sie nur der Nutzer selbst.
     */
    fun selbstErteilen(a: Appzeile): Set<String> = (a.zurueckgegeben - a.entzogen - a.gewaehrt).toSortedSet()

    fun freigebbar(a: Appzeile): Boolean = a.pausiert == true && a.vonVigilPausiert

    /** Erwartete Lage nach einem ausgeführten Auftrag der Seite (sofort angezeigt, bis neu gelesen ist). */
    fun nach(l: Appslage, a: Auftrag): Appslage = Appslage(l.apps.map { nach(it, a) }, l.zeroTrustAn)

    private fun nach(z: Appzeile, a: Auftrag): Appzeile = when {
        a is Auftrag.Pakete && z.paket in a.pakete -> if (a.pausieren) {
            z.copy(pausiert = true, vonVigilPausiert = true, freigegeben = false)
        } else {
            z.copy(pausiert = false, vonVigilPausiert = false, freigegeben = true)
        }
        a is Auftrag.Vertrauen && z.paket == a.paket -> z.copy(vertraut = a.vertraut)
        a is Auftrag.Rechte && z.paket == a.paket -> if (a.entziehen) {
            val rechte = a.rechte ?: z.angefordert
            z.copy(entzogen = z.entzogen + rechte, zurueckgegeben = z.zurueckgegeben - rechte)
        } else {
            val rechte = a.rechte ?: z.entzogen
            z.copy(entzogen = z.entzogen - rechte, zurueckgegeben = z.zurueckgegeben + (rechte intersect z.entzogen))
        }
        else -> nachProApp(z, a)
    }

    /** Mobilfunkdaten und Browser-Härtung (Pro-App-Menü). */
    private fun nachProApp(z: Appzeile, a: Auftrag): Appzeile = when {
        a is Auftrag.Mobildaten && z.paket == a.paket ->
            z.copy(mobildatenGesperrt = a.sperren, mobildatenIst = a.sperren)
        a is Auftrag.Browser && z.paket == a.paket -> z.copy(browserGehaertet = a.haerten, browserIst = a.haerten)
        else -> z
    }

    /** Sortierung: pausiert, auffällig, dann nach Name. */
    fun sortiert(apps: List<Appzeile>): List<Appzeile> = apps.sortedWith(compareBy({ status(it).ordinal }, { it.name }))
}

/**
 * Zustand der Apps-Seite.
 *
 * @property detail Paket des geöffneten App-Details (`null` = Liste).
 * @property filter Filter der Liste (Chips); [suche] Teilwort in Anzeige- oder Paketname.
 */
data class AppsZustand(
    val lage: Appslage? = null,
    val gelesen: Boolean = false,
    val detail: String? = null,
    val laeuft: Boolean = false,
    val ergebnis: Ergebnis.Ausgefuehrt? = null,
    val abgebrochen: Boolean = false,
    val filter: Appsfilter = Appsfilter.ALLE,
    val suche: String = "",
) {
    val detailApp: Appzeile? get() = detail?.let { p -> lage?.apps?.firstOrNull { it.paket == p } }

    /** Die Apps der Liste nach Filter und Suche. */
    val sichtbar: List<Appzeile> get() = Appsliste.gefiltert(lage?.apps.orEmpty(), filter, suche)
}

/**
 * Apps (Plan §3.4 `Apps`, §5.1 #12–#15): Dritt-Apps mit Status und Befunden. Jede Lockerung ist ein Auftrag mit
 * Herkunft OBERFLAECHE durch den einen Pfad – **Freigeben** (`Auftrag.Pakete(freigeben)`), **Vertrauen geben/
 * entziehen** (`Auftrag.Vertrauen`), **Rechte zurückgeben** (`Auftrag.Rechte(zurück)`, nur von Vigil entzogene, nie
 * Sensorrechte); der Pfad verlangt den frischen Nachweis für genau diesen Auftrag, der [fluss] fragt ihn ab.
 *
 * **Pro-App-Menü (Paket 1):** der Nutzer darf eine App **ohne PIN pausieren** und je Recht **verweigern**
 * ([regel] – Verschärfung wie bei jedem Auftrag); Freigeben, Recht zurückgeben und Vertrauen geben bleiben
 * Lockerungen mit frischem Nachweis. Die Zeilen der Detailseite kommen aus dem Register
 * (`kern/waechter/Appregister`); [regel] setzt nur, was das Register für diese App als wählbar ausweist.
 */
class AppsViewModel(private val abh: AppsAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(AppsZustand())
    val stand: StateFlow<AppsZustand> = zustand.asStateFlow()

    val fluss = Nachweisfluss(abh, viewModelScope) { e -> fertig(e) }
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    fun detail(paket: String?) = zustand.update { it.copy(detail = paket, ergebnis = null, abgebrochen = false) }

    fun freigeben(a: Appzeile) = start(Auftrag.Pakete(setOf(a.paket), pausieren = false, Herkunft.OBERFLAECHE))

    fun vertrauen(a: Appzeile, vertraut: Boolean) = start(Auftrag.Vertrauen(a.paket, vertraut, Herkunft.OBERFLAECHE))

    /** Pausieren durch den Nutzer: eine Verschärfung, der Pfad verlangt keine PIN (Prüfstelle L3 gilt). */
    fun pausieren(a: Appzeile) = regel(a, Appregel.AUSFUEHREN, null, Appzustand.VERBOTEN)

    /**
     * Eine Regel der Detailseite auf [ziel] setzen. Nur was das Register für diese App ausweist (nicht für
     * geschützte Apps verschärfen, nie ein Sensorrecht zurückgeben, nie ein Recht erlauben) wird zum Auftrag.
     */
    fun regel(a: Appzeile, regel: Appregel, parameter: String?, ziel: Appzustand) {
        val zeile = Appregister.zeilen(a.alsSicht()).firstOrNull { it.regel == regel && it.parameter == parameter }
        if (zeile == null || ziel !in zeile.waehlbar) return
        Appregister.auftrag(a.paket, regel, parameter, ziel)?.let { start(it) }
    }

    fun filter(f: Appsfilter) = zustand.update { it.copy(filter = f) }

    fun suche(text: String) = zustand.update { it.copy(suche = text) }

    /** Alle von Vigil entzogenen Rechte (auch Sensorrechte, `DEFAULT`); leer ⇒ kein Auftrag. */
    fun rechteZurueck(a: Appzeile) {
        val rechte = Appslogik.zurueckgebbar(a)
        if (rechte.isEmpty()) return
        start(Auftrag.Rechte(a.paket, rechte, entziehen = false, herkunft = Herkunft.OBERFLAECHE))
    }

    /** Der laufende Auftrag (für die sofortige Anzeige nach „Ausgeführt“, M4-Gesamttest Befund 5). */
    private var auftrag: Auftrag? = null

    private fun start(a: Auftrag) {
        if (zustand.value.laeuft) return
        auftrag = a
        zustand.update { it.copy(laeuft = true, ergebnis = null, abgebrochen = false) }
        fluss.ausfuehren(a)
    }

    /**
     * Befund 5: Nach „Ausgeführt“ zeigt die Seite die Wirkung **sofort** (Status und Knopf aus dem Auftrag); die Knöpfe
     * bleiben gesperrt, bis die Lage neu gelesen ist (das Lesen aller Apps dauert einige Sekunden).
     */
    private fun fertig(e: Ergebnis?) {
        val a = auftrag.takeIf { e is Ergebnis.Ausgefuehrt }
        auftrag = null
        zustand.update {
            it.copy(
                lage = a?.let { x -> it.lage?.let { l -> Appslogik.nach(l, x) } } ?: it.lage,
                ergebnis = e as? Ergebnis.Ausgefuehrt,
                abgebrochen = e == null,
            )
        }
        viewModelScope.launch {
            neuLesen()
            zustand.update { it.copy(laeuft = false) }
        }
    }

    private suspend fun neuLesen() {
        val l = abh.appslage()
        zustand.update { it.copy(lage = l, gelesen = true) }
    }
}

/** Bedienungen der Apps-Seite (Tests und Bilder ohne ViewModel). */
class Appsaktionen(
    val detail: (String?) -> Unit = {},
    val freigeben: (Appzeile) -> Unit = {},
    val vertrauen: (Appzeile, Boolean) -> Unit = { _, _ -> },
    val rechteZurueck: (Appzeile) -> Unit = {},
    val regel: (Appzeile, Appregel, String?, Appzustand) -> Unit = { _, _, _, _ -> },
    val filter: (Appsfilter) -> Unit = {},
    val suche: (String) -> Unit = {},
)
