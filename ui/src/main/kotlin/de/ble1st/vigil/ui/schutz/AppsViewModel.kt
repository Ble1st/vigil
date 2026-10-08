package de.ble1st.vigil.ui.schutz

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.waechter.Appbefund
import de.ble1st.vigil.kern.waechter.Appquelle
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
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
 * @property entzogen von Vigil entzogene Rechte (nur diese lassen sich zurückgeben – Sensorrechte nie, s. [Appslogik]).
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
    /**
     * **Sensorrechte gibt Vigil nie zurück** (Plan §4.1, Konsist „Sensorrechte nie GRANTED“): für sie zeigt die Seite
     * gar keinen Knopf – der Nutzer erteilt sie selbst in den Android-Einstellungen.
     */
    val SENSORRECHTE: Set<String> = setOf(
        "android.permission.CAMERA",
        "android.permission.RECORD_AUDIO",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_BACKGROUND_LOCATION",
        "android.permission.BODY_SENSORS",
        "android.permission.BODY_SENSORS_BACKGROUND",
    )

    fun status(a: Appzeile): Appstatus = when {
        a.pausiert == true -> Appstatus.PAUSIERT
        a.vertraut -> Appstatus.VERTRAUT
        // M4-Gesamttest Befund 3: eine Freigabe muss sichtbar sein, auch wenn die App auffällig bleibt.
        a.freigegeben -> Appstatus.FREIGEGEBEN
        a.befunde.isNotEmpty() -> Appstatus.AUFFAELLIG
        else -> Appstatus.UNAUFFAELLIG
    }

    /** Rechte mit „Zurückgeben“-Knopf: von Vigil entzogen und **kein** Sensorrecht. */
    fun zurueckgebbar(a: Appzeile): Set<String> = (a.entzogen - SENSORRECHTE).toSortedSet()

    /** Von Vigil entzogene Sensorrechte: nur Hinweis, kein Knopf. */
    fun nurSelbst(a: Appzeile): Set<String> = (a.entzogen intersect SENSORRECHTE).toSortedSet()

    fun freigebbar(a: Appzeile): Boolean = a.pausiert == true && a.vonVigilPausiert

    /** Erwartete Lage nach einem ausgeführten Auftrag der Seite (sofort angezeigt, bis neu gelesen ist). */
    fun nach(l: Appslage, a: Auftrag): Appslage = Appslage(
        l.apps.map { z ->
            when {
                a is Auftrag.Pakete && !a.pausieren && z.paket in a.pakete ->
                    z.copy(pausiert = false, vonVigilPausiert = false, freigegeben = true)
                a is Auftrag.Vertrauen && z.paket == a.paket -> z.copy(vertraut = a.vertraut)
                a is Auftrag.Rechte && !a.entziehen && z.paket == a.paket ->
                    z.copy(entzogen = z.entzogen - a.rechte.orEmpty())
                else -> z
            }
        },
        l.zeroTrustAn,
    )

    /** Sortierung: pausiert, auffällig, dann nach Name. */
    fun sortiert(apps: List<Appzeile>): List<Appzeile> = apps.sortedWith(compareBy({ status(it).ordinal }, { it.name }))
}

/**
 * Zustand der Apps-Seite.
 *
 * @property detail Paket des geöffneten App-Details (`null` = Liste).
 */
data class AppsZustand(
    val lage: Appslage? = null,
    val gelesen: Boolean = false,
    val detail: String? = null,
    val laeuft: Boolean = false,
    val ergebnis: Ergebnis.Ausgefuehrt? = null,
    val abgebrochen: Boolean = false,
) {
    val detailApp: Appzeile? get() = detail?.let { p -> lage?.apps?.firstOrNull { it.paket == p } }
}

/**
 * Apps (Plan §3.4 `Apps`, §5.1 #12–#15): Dritt-Apps mit Status und Befunden. Jede Lockerung ist ein Auftrag mit
 * Herkunft OBERFLAECHE durch den einen Pfad – **Freigeben** (`Auftrag.Pakete(freigeben)`), **Vertrauen geben/
 * entziehen** (`Auftrag.Vertrauen`), **Rechte zurückgeben** (`Auftrag.Rechte(zurück)`, nur von Vigil entzogene, nie
 * Sensorrechte); der Pfad verlangt den frischen Nachweis für genau diesen Auftrag, der [fluss] fragt ihn ab.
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

    /** Nur die zurückgebbaren Rechte (ohne Sensorrechte); leer ⇒ kein Auftrag. */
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
)
