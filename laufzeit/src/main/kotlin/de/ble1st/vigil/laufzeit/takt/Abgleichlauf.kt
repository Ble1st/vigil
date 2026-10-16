package de.ble1st.vigil.laufzeit.takt

import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Geraet
import de.ble1st.vigil.kern.ports.SollSpeicher
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.waechter.Abgleichbefund
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.SollAbgleich
import de.ble1st.vigil.kern.waechter.Waechter

/**
 * Was ein Abgleich-Lauf ergab (Debug, Tests).
 *
 * @property nachStart asynchron rückgelesene IDs, die kurz nach dem Start „aus“ lasen und ohne Ereignis nachgezogen
 *   wurden (M4-Dl.-2-Befund 6, [Nachlesen]).
 */
data class Abgleichbericht(
    val befund: Abgleichbefund?,
    val reparatur: Ergebnis?,
    val ausfall: String?,
    val nachStart: Set<KatalogId> = emptySet(),
)

/**
 * **Nachlesen asynchron rückgelesener Maßnahmen** (M4-Dl.-2-Befund 6, `dhcp_hostname`): Der Rückruf von
 * `querySendDhcpHostnameRestriction` liefert kurz nach dem Gerätestart den Vorgabewert 0, solange der WLAN-Dienst seine
 * gespeicherten Einstellungen noch nicht geladen hat [Einschätzung: am Emulator nach jedem Neustart beobachtet, die
 * Reparatur las danach sofort „an“]. Deshalb gilt für [ids]: ein „aus“ wird bis zu [versuche]-mal nach [pauseMs]
 * erneut gelesen (an ⇒ in Ordnung, nicht lesbar ⇒ nur Zustand). Liest es dann **innerhalb von [bootFristMs] nach dem
 * Start** immer noch „aus“, zieht der Abgleich es nach (nur Einschalten, wie sonst) und schreibt nur eine
 * Zustandszeile – **kein** `SOLL_ABWEICHUNG`, keine Meldung. Außerhalb der Frist gilt die Abweichung wie bei jeder ID.
 *
 * N-3 (Emulatortest Runde 3): dasselbe Bild zeigte `accessibility_ime_allowlist` – die Eingabe-Freigabe las nach
 * jedem Neustart erst „aus“ und wurde als WARNUNG „repariert“; sie steht seitdem ebenfalls in [ids] (`:app/Dienste`).
 * Die Liste bleibt bewusst eng: nur IDs, deren Rücklesen nach dem Start nachweislich verzögert ist – eine allgemeine
 * Schonfrist verdeckte eine echte Manipulation in den ersten Minuten nach dem Start.
 */
class Nachlesen(
    val ids: Set<KatalogId>,
    val warten: (Long) -> Unit,
    val pauseMs: Long = PAUSE_MS,
    val versuche: Int = VERSUCHE,
    val bootFristMs: Long = BOOT_FRIST_MS,
) {
    companion object {
        const val PAUSE_MS: Long = 3_000L
        const val VERSUCHE: Int = 2
        const val BOOT_FRIST_MS: Long = 10 * 60_000L

        /** Ohne Nachlesen (Tests, Geräte ohne asynchrone Maßnahme). */
        val KEINS: Nachlesen = Nachlesen(emptySet(), {})
    }
}

/**
 * **Soll-Abgleich #21** (Plan §5.1, E-24, E-52) – auf dem Strang, im 6-h-Takt und im Boot-Abgleich: Soll lesen,
 * Ist über die Maßnahmen zurücklesen ([Geraet.ist]), rein bewerten ([SollAbgleich]), abweichende IDs **nur
 * einschalten** über den einen Pfad (`Auftrag.Abgleich`, Herkunft ABGLEICH) und dann `SOLL_ABWEICHUNG` (WARNUNG) mit
 * den IDs und dem Reparaturstand erzeugen. Rücklesen nicht möglich bzw. „am Gerät an, nicht im Soll“ ⇒ **kein**
 * Ereignis, nur eine Zustandszeile (einmal je Änderung). Soll oder Gerät nicht lesbar, Pfad abgebrochen ⇒ Ausfall.
 */
@Suppress("LongParameterList") // Ports und Senken von Hand verdrahtet (Dienste); ein Sammelobjekt verschleierte sie
class Abgleichlauf(
    private val soll: SollSpeicher,
    private val geraet: Geraet,
    private val aenderungen: Aenderungen,
    private val fakten: FaktenQuelle,
    private val eigeneLaufzeit: () -> Set<KatalogId>,
    private val gesundheit: Gesundheit,
    private val ereignis: (Ereignis) -> Unit,
    private val befund: (Waechterbefund) -> Unit,
    private val uhr: Uhr,
    private val nachlesen: Nachlesen = Nachlesen.KEINS,
    /** #40: vom Netzweg ausgesetzte Soll-IDs (Besitzliste `netzweg`) – nie abweichend, nie repariert. */
    private val ausgesetzt: () -> Set<KatalogId> = { emptySet() },
) {
    /** W-08: Eine unerwartete Ausnahme bricht den 6-h-Lauf nicht ab, sondern ist ein Ausfall dieses Laufs. */
    fun laufen(): Abgleichbericht =
        runCatching { ablauf() }.getOrElse { ausfall("Ausnahme ${it.javaClass.simpleName}") }

    private fun ablauf(): Abgleichbericht = runCatching { bewerten() }.fold(
        onSuccess = { reparierenUndMelden(it) },
        onFailure = { ausfall(it.message ?: it.javaClass.simpleName) },
    )

    private fun reparierenUndMelden(roh: Abgleichbefund): Abgleichbericht {
        val (b, nachStart) = nachgelesen(roh)
        val reparieren = b.abweichend + nachStart
        // BF-01: offene IDs, die inzwischen stimmen, bestätigt derselbe Pfad (leerer Plan, nur der Soll).
        val auftrag = (reparieren + b.offenBestaetigt).takeIf { it.isNotEmpty() }?.toSortedSet()
        val versuch: Result<Ergebnis?> = if (auftrag == null) {
            Result.success(null)
        } else {
            runCatching { aenderungen.ausfuehren(Auftrag.Abgleich(auftrag), Freigabe.KEINE, fakten) }
        }
        return versuch.fold(
            onSuccess = { abschliessen(b, nachStart, it) },
            onFailure = { ausfall("Reparatur gescheitert: ${it.javaClass.simpleName}", b) },
        )
    }

    private fun abschliessen(
        b: Abgleichbefund,
        nachStart: Set<KatalogId>,
        reparatur: Ergebnis?,
    ): Abgleichbericht = if (reparatur is Ergebnis.Abgebrochen) {
        ausfall("Reparatur abgebrochen: ${reparatur.grund}", b)
    } else {
        if (b.abweichend.isNotEmpty()) ereignis(abweichung(b, reparatur))
        if (nachStart.isNotEmpty()) nachStartZeile(nachStart, reparatur)
        zustand(b)
        gesundheit.erfolg(Waechter.SOLL_ABGLEICH)
        Abgleichbericht(b, reparatur, null, nachStart)
    }

    /**
     * Befund 6: asynchron rückgelesene „aus“-IDs erneut lesen; was in der Boot-Frist „aus“ bleibt, wird ohne Ereignis
     * nachgezogen (zweiter Wert), was nicht mehr lesbar ist, wandert zu `unlesbar`.
     */
    private fun nachgelesen(b: Abgleichbefund): Pair<Abgleichbefund, Set<KatalogId>> {
        val fraglich = b.abweichend intersect nachlesen.ids
        if (fraglich.isEmpty()) return b to emptySet()
        val stand = fraglich.associateWith<KatalogId, Boolean?> { false }.toMutableMap()
        repeat(nachlesen.versuche) {
            if (stand.values.none { it == false }) return@repeat
            runCatching { nachlesen.warten(nachlesen.pauseMs) }
            stand.filterValues { it == false }.keys.forEach { id ->
                stand[id] = runCatching { geraet.ist(id) }.getOrNull()
            }
        }
        val aus = stand.filterValues { it == false }.keys
        val frisch = uhr.laufMs() < nachlesen.bootFristMs
        val nachStart = if (frisch) aus.toSortedSet() else sortedSetOf()
        val neu = b.copy(
            abweichend = (b.abweichend - fraglich + (aus - nachStart)).toSortedSet(),
            unlesbar = (b.unlesbar + stand.filterValues { it == null }.keys).toSortedSet(),
        )
        return neu to nachStart
    }

    private fun nachStartZeile(ids: Set<KatalogId>, r: Ergebnis?) {
        val offen = (r as? Ergebnis.Ausgefuehrt)?.abweichungen.orEmpty() intersect ids
        val stand = if (r is Ergebnis.Ausgefuehrt && offen.isEmpty()) "nachgezogen" else "nicht nachgezogen"
        val text = "kurz nach dem Start „aus“ gelesen (Rücklesen asynchron), ohne Meldung $stand: ${namen(ids)}"
        befund(Waechterbefund(Waechter.SOLL_ABGLEICH.titel, Befundart.ZUSTAND, text, uhr.wandMs(), uhr.laufMs()))
    }

    /** Soll, Gerät und Besitzlisten lesen und rein bewerten; wirft mit lesbarem Grund. */
    private fun bewerten(): Abgleichbefund {
        val s = runCatching { soll.lesen() }.getOrElse { error("Soll nicht lesbar") }
        val unterstuetzt = runCatching { geraet.unterstuetzt() }.getOrElse { error("Gerät nicht lesbar") }
        val besitz = runCatching { eigeneLaufzeit() }.getOrElse { error("Besitzlisten nicht lesbar") }
        val aus = runCatching { ausgesetzt() }.getOrElse { error("Netzweg-Liste nicht lesbar") }
        return SollAbgleich.bewerten(s, { id -> runCatching { geraet.ist(id) }.getOrNull() }, unterstuetzt, besitz, aus)
    }

    private fun abweichung(b: Abgleichbefund, r: Ergebnis?): Ereignis {
        val offen = (r as? Ergebnis.Ausgefuehrt)?.abweichungen ?: b.abweichend
        val stand = when (r) {
            is Ergebnis.Ausgefuehrt -> if (offen.isEmpty()) "repariert" else "teilweise repariert"
            is Ergebnis.Verweigert -> "nicht repariert: ${r.grund}"
            else -> "nicht repariert"
        }
        return Ereignis(
            Ereignisart.SOLL_ABWEICHUNG,
            uhr.wandMs(),
            uhr.laufMs(),
            Waechter.SOLL_ABGLEICH.titel,
            mapOf(IDS to b.abweichend.joinToString(",") { it.wert }, REPARATUR to stand),
        )
    }

    /** Zustandszeile für Unlesbares und „zuviel“ – nur wenn sich die Menge seit der letzten Zeile geändert hat. */
    private fun zustand(b: Abgleichbefund) {
        val merkmal = if (b.unlesbar.isEmpty() && b.zuviel.isEmpty()) null else "u=${b.unlesbar};z=${b.zuviel}"
        if (merkmal == gesundheit.gemeldet(Waechter.SOLL_ABGLEICH)) return
        gesundheit.gemeldetSetzen(Waechter.SOLL_ABGLEICH, merkmal)
        if (merkmal == null) return
        val teile = listOfNotNull(
            b.unlesbar.takeIf { it.isNotEmpty() }?.let { "Rücklesen nicht möglich: ${namen(it)}" },
            b.zuviel.takeIf { it.isNotEmpty() }?.let { "am Gerät an, nicht im Soll: ${namen(it)}" },
        )
        val text = teile.joinToString("; ")
        befund(Waechterbefund(Waechter.SOLL_ABGLEICH.titel, Befundart.ZUSTAND, text, uhr.wandMs(), uhr.laufMs()))
    }

    private fun namen(ids: Set<KatalogId>): String = ids.joinToString { it.wert }

    private fun ausfall(grund: String, b: Abgleichbefund? = null): Abgleichbericht {
        gesundheit.ausfall(Waechter.SOLL_ABGLEICH, grund)
        return Abgleichbericht(b, null, grund)
    }

    companion object {
        /** Nutzlast-Feld: Stand der Reparatur („repariert“, „teilweise repariert“, „nicht repariert: …“). */
        const val REPARATUR: String = "reparatur"
    }
}
