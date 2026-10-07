package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.PinNachweis
import de.ble1st.vigil.kern.ports.Uhr

/**
 * Frische PIN (Warden `security/FrischePin.kt`, Plan §2.6 Schritt 3, §4.5): Nach einer bestandenen
 * PIN-Abfrage (PIN, Code oder Class-3-Biometrie) stellt [nachweis] für höchstens [PinNachweis.GUELTIG_MS]
 * Nachweise aus; [einloesen] prüft einen Nachweis genau einmal gegen die IDs, die der Pfad braucht.
 *
 * Eine offene Sitzung ist nie ein Nachweis (Konzept §6.2 Invariante 1). [verfallen] (Display aus, Vigil im
 * Hintergrund, Sitzung gesperrt – verdrahtet in `:laufzeit`/`:app`) beendet die Epoche: Kein älterer Nachweis
 * gilt danach mehr.
 *
 * **Verschärfung bei fremdem Dienst** (Warden S5-3, `WardenApplication.kt`): Ist eine Bedienungshilfe, ein
 * Benachrichtigungszugriff oder ein Autofill-Dienst einer Dritt-App aktiv ([fremderDienst]), gibt es keine
 * 30-s-Frist für weitere Nachweise: Nur der erste Nachweis unmittelbar nach der Eingabe wird ausgestellt, und
 * nur ein solcher („unmittelbar“) lässt sich dann einlösen. Ein Lesefehler zählt als „aktiv“.
 *
 * Uhr ist `elapsedRealtime` ([Uhr.laufMs]) – die Wanduhr ist verstellbar und spielt für die Frist keine Rolle.
 */
class FrischePin(private val uhr: Uhr, private val fremderDienst: () -> Boolean = { false }) {
    private var bestaetigtLaufMs: Long? = null
    private var unmittelbar: Boolean = false
    private var epoche: Long = 0L
    private var zaehler: Long = 0L
    private val eingeloest = LinkedHashSet<Long>()

    /** Die PIN-Abfrage wurde gerade bestanden. */
    @Synchronized
    fun bestaetigt() {
        bestaetigtLaufMs = uhr.laufMs()
        unmittelbar = true
    }

    /** Display aus, Hintergrund oder Sitzung gesperrt: neue Epoche, keine Frische mehr. */
    @Synchronized
    fun verfallen() {
        bestaetigtLaufMs = null
        unmittelbar = false
        epoche++
    }

    /** Liegt die letzte bestandene Abfrage höchstens [PinNachweis.GUELTIG_MS] zurück (in dieser Epoche)? */
    @Synchronized
    fun nochFrisch(): Boolean = bestaetigtLaufMs?.let { frisch(it, uhr.laufMs()) } == true

    /**
     * Stellt einen Nachweis für [umfang] aus, oder `null` ohne frische Eingabe bzw. – bei aktivem fremdem
     * Dienst – wenn der eine unmittelbare Nachweis schon ausgestellt ist.
     */
    @Synchronized
    fun nachweis(umfang: Set<KatalogId>): PinNachweis? {
        val direkt = unmittelbar
        if (!nochFrisch() || !direkt && fremderDienstAktiv()) return null
        unmittelbar = false
        zaehler++
        return PinNachweis(umfang.toSortedSet(), uhr.laufMs(), uhr.wandMs(), epoche, zaehler, direkt)
    }

    /**
     * Löst [n] für [benoetigt] ein: gleiche Epoche, ≤ 30 s alt (Laufuhr), [benoetigt] ⊆ Umfang, noch nie
     * eingelöst und – bei aktivem fremdem Dienst – unmittelbar ausgestellt. `true` = gültig, danach verbraucht.
     */
    @Synchronized
    fun einloesen(n: PinNachweis, benoetigt: Set<KatalogId>): Boolean {
        val gueltig = n.epoche == epoche &&
            frisch(n.ausgestelltLaufMs, uhr.laufMs()) &&
            n.umfang.containsAll(benoetigt) &&
            n.nummer !in eingeloest &&
            (n.unmittelbar || !fremderDienstAktiv())
        if (!gueltig) return false
        eingeloest += n.nummer
        // Ältere Nummern sind ohnehin abgelaufen; die Liste bleibt klein.
        while (eingeloest.size > MERKEN) eingeloest.remove(eingeloest.first())
        return true
    }

    private fun fremderDienstAktiv(): Boolean = runCatching(fremderDienst).getOrDefault(true)

    companion object {
        private const val MERKEN = 64

        /** Frist auf der Laufuhr: nicht in der Zukunft, jünger als [PinNachweis.GUELTIG_MS]. */
        fun frisch(ausgestelltLaufMs: Long, jetztLaufMs: Long): Boolean =
            jetztLaufMs >= ausgestelltLaufMs && jetztLaufMs - ausgestelltLaufMs < PinNachweis.GUELTIG_MS
    }
}
