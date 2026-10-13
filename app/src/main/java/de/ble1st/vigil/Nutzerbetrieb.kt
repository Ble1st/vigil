package de.ble1st.vigil

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser

/**
 * **Neue Nutzer und Profile** (W-11) über die [Dienste]: `onUserAdded` (Signal `NUTZER_NEU`) macht aus der
 * Blindheit gegenüber Sekundärnutzern einen Fakt – Protokollzeile mit der Nutzeranzahl und eine GEFAHR-Meldung.
 * Vigil sieht Apps und Konten anderer Nutzer nicht; ein neuer Nutzer soll deshalb nie still bleiben. Auf dem Strang.
 */
class Nutzerbetrieb(private val d: Dienste) {
    /** Das Signal `NUTZER_NEU` am Verteiler (auf dem Strang). */
    val leser: Signalleser = Signalleser { e ->
        if (e.signal == Signal.NUTZER_NEU) runCatching { melden() }
    }

    private fun melden() {
        val anzahl = d.zugriff.nutzerAnzahl()?.let { "$it Nutzer auf dem Gerät" } ?: "Nutzeranzahl nicht lesbar"
        val text = "Ein weiterer Nutzer oder ein Profil wurde angelegt ($anzahl). " +
            "Vigil sieht Apps und Konten dort nicht."
        d.ereignisse.befund(Waechterbefund(QUELLE, Befundart.ZUSTAND, text, d.uhr.wandMs(), d.uhr.laufMs()))
        val meldung = Mitteilung(Meldestufe.GEFAHR, "nutzer|neu", "Neuer Nutzer auf dem Gerät", text)
        runCatching { d.melder.mitteilen(meldung) }
    }

    private companion object {
        const val QUELLE = "Nutzer"
    }
}
