package de.ble1st.vigil.laufzeit.takt

import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Waechterbefund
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

/** Was ein Abgleich-Lauf ergab (Debug, Tests). */
data class Abgleichbericht(val befund: Abgleichbefund?, val reparatur: Ergebnis?, val ausfall: String?)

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
) {
    fun laufen(): Abgleichbericht {
        val b = runCatching { bewerten() }.getOrElse { return ausfall(it.message ?: it.javaClass.simpleName) }
        val reparatur = b.auftrag?.let { aenderungen.ausfuehren(it, Freigabe.KEINE, fakten) }
        return if (reparatur is Ergebnis.Abgebrochen) {
            ausfall("Reparatur abgebrochen: ${reparatur.grund}", b)
        } else {
            if (b.abweichend.isNotEmpty()) ereignis(abweichung(b, reparatur))
            zustand(b)
            gesundheit.erfolg(Waechter.SOLL_ABGLEICH)
            Abgleichbericht(b, reparatur, null)
        }
    }

    /** Soll, Gerät und Besitzlisten lesen und rein bewerten; wirft mit lesbarem Grund. */
    private fun bewerten(): Abgleichbefund {
        val s = runCatching { soll.lesen() }.getOrElse { error("Soll nicht lesbar") }
        val unterstuetzt = runCatching { geraet.unterstuetzt() }.getOrElse { error("Gerät nicht lesbar") }
        val besitz = runCatching { eigeneLaufzeit() }.getOrElse { error("Besitzlisten nicht lesbar") }
        return SollAbgleich.bewerten(s, { id -> runCatching { geraet.ist(id) }.getOrNull() }, unterstuetzt, besitz)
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
