package de.ble1st.vigil.laufzeit.waechter

import android.util.Log
import de.ble1st.vigil.kern.waechter.Laufbericht
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Waechterlauf
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser
import de.ble1st.vigil.laufzeit.anker.Systemereignis

/**
 * **Die Wächter K-B auf dem Strang** (Plan §2.5, §5.1 #1–#11): hält je [Waechter] seinen [Waechterlauf] (Leser aus
 * `:waechter`, Bewerter aus `:kern`, verdrahtet in `:app/Dienste`) und löst ihn aus –
 * * als [Signalleser] am `Verteiler` (Beobachter, Bildschirm an, Pakete, AppOps, Sicherheitsprotokoll; [AUSLOESER]),
 * * beim Dienststart und im 6-h-Grundlinienlauf ([alle]).
 *
 * Alle Aufrufe auf dem Strang. Ein Wächter, der wirft, fällt aus (Gesundheit), die anderen laufen weiter.
 */
class Waechterbereich(laeufe: List<Waechterlauf>) : Signalleser {
    private val je: Map<Waechter, Waechterlauf> = laeufe.associateBy { it.waechter }

    /** Die verdrahteten Wächter (Debug `zustand`, Konsist „jeder Leser in der Wächterliste“). */
    val waechter: Set<Waechter> get() = je.keys

    fun lauf(w: Waechter): Waechterlauf? = je[w]

    /** Einen Wächter jetzt laufen lassen; `null` = nicht verdrahtet. */
    fun laufen(w: Waechter): Laufbericht? = je[w]?.let { l ->
        runCatching { l.laufen() }
            .getOrElse { Laufbericht(w, "Fehler ${it.javaClass.simpleName}", ausfall = it.message) }
            .also { Log.i(TAG, "${w.name}: ${it.text}") }
    }

    /** Alle Wächter (Dienststart, 6-h-Lauf). */
    fun alle(): List<Laufbericht> = je.keys.mapNotNull { laufen(it) }

    /** Grundlinie = Ist (nur nach geprüfter PIN aufrufen, `:app/Dienste.grundlinieUebernehmen`). */
    fun uebernehmen(w: Waechter): Boolean = runCatching { je[w]?.uebernehmen() == true }.getOrDefault(false)

    override fun empfangen(e: Systemereignis) {
        AUSLOESER[e.signal].orEmpty().forEach { laufen(it) }
    }

    companion object {
        private const val TAG = "VigilWaechter"

        /**
         * Signal → Wächter (Warden: Observer, `SCREEN_ON`, Dienststart; Plan §5.1 Spalte „Auslöser“). Install-Erlaubnis
         * und Nutzer-CA laufen zusätzlich im 6-h-Lauf, Nutzer-CA außerdem nach `TAG_CERT_AUTHORITY_INSTALLED`.
         */
        val AUSLOESER: Map<Signal, List<Waechter>> = mapOf(
            Signal.BEDIENUNGSHILFEN to listOf(Waechter.BEDIENUNGSHILFEN),
            Signal.BENACHRICHTIGUNGSZUGRIFF to listOf(Waechter.BENACHRICHTIGUNGSZUGRIFF),
            Signal.AUTOFILL to listOf(Waechter.AUTOFILL),
            Signal.ADB to listOf(Waechter.ADB),
            Signal.ENTWICKLEROPTIONEN to listOf(Waechter.ADB),
            Signal.OVERLAY_RECHT to listOf(Waechter.OVERLAY),
            Signal.BILDSCHIRM_AN to listOf(Waechter.GERAETEADMINS, Waechter.AUTOFILL, Waechter.STANDARD_APPS),
            Signal.PAKET_NEU to listOf(Waechter.OVERLAY, Waechter.INSTALL_ERLAUBNIS),
            Signal.PAKET_ERSETZT to listOf(Waechter.OVERLAY, Waechter.INSTALL_ERLAUBNIS),
            Signal.PAKET_ENTFERNT to listOf(Waechter.OVERLAY, Waechter.INSTALL_ERLAUBNIS, Waechter.STANDARD_APPS),
            Signal.SICHERHEITSPROTOKOLL to listOf(Waechter.SICHERHEITSPROTOKOLL),
        )
    }
}
