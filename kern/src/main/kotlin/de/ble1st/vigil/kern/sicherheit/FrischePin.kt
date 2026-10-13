package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Nachweisquelle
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
 * **Einmal-Token bei fremdem Dienst** (Warden S5-3, `WardenApplication.kt`; E-31): Ist eine Bedienungshilfe,
 * ein Benachrichtigungszugriff oder ein Autofill-Dienst einer Dritt-App aktiv ([fremderDienst]), gibt es kein
 * 30-s-Fenster: Aus einer Eingabe entsteht genau ein Nachweis („unmittelbar“), nur wenn er an den auslösenden
 * [Auftrag] gebunden wird, und die Frische endet mit dem Ausstellen. Eingelöst wird er nur für genau diesen
 * Auftrag und genau den benötigten Umfang (nicht für eine Teilmenge). Ein Lesefehler zählt als „aktiv“.
 *
 * Uhr ist `elapsedRealtime` ([Uhr.laufMs]) – die Wanduhr ist verstellbar und spielt für die Frist keine Rolle.
 */
class FrischePin(private val uhr: Uhr, private val fremderDienst: () -> Boolean = { false }) {
    private var bestaetigtLaufMs: Long? = null
    private var unmittelbar: Boolean = false
    private var quelle: Nachweisquelle = Nachweisquelle.PIN
    private var epoche: Long = 0L
    private var zaehler: Long = 0L
    private val eingeloest = LinkedHashSet<Long>()

    /** Die PIN-Abfrage wurde gerade bestanden – mit [quelle] (E-89: der Nachweis trägt sie weiter). */
    @Synchronized
    fun bestaetigt(quelle: Nachweisquelle = Nachweisquelle.PIN) {
        bestaetigtLaufMs = uhr.laufMs()
        unmittelbar = true
        this.quelle = quelle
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
     * Stellt einen Nachweis für [umfang] aus, gebunden an [auftrag] (die Oberfläche übergibt den Auftrag, der
     * `BrauchtFrischePin` geliefert hat). `null` ohne frische Eingabe; bei aktivem fremdem Dienst außerdem, wenn
     * der eine unmittelbare Nachweis schon ausgestellt ist oder kein Auftrag genannt wird (E-31).
     */
    @Synchronized
    fun nachweis(umfang: Set<KatalogId>, auftrag: Auftrag? = null): PinNachweis? {
        val direkt = unmittelbar
        val frisch = nochFrisch()
        val fremd = frisch && fremderDienstAktiv()
        val tokenMoeglich = direkt && auftrag != null
        if (!frisch || fremd && !tokenMoeglich) return null
        unmittelbar = false
        // E-31: kein 30-s-Fenster – mit dem Einmal-Token ist die Eingabe verbraucht.
        if (fremd) bestaetigtLaufMs = null
        zaehler++
        return PinNachweis(umfang.toSortedSet(), uhr.laufMs(), uhr.wandMs(), epoche, zaehler, direkt, auftrag, quelle)
    }

    /**
     * Wie [einloesen], aber **ohne zu verbrauchen**: gilt [n] jetzt für [benoetigt] (beim [auftrag])? Der Pfad
     * entscheidet damit vor der Kopfzeile, löst erst nach ihr ein ([einloesen]) – so verliert eine Ablehnung oder
     * ein Protokollausfall den Nachweis nicht. Wirkungen dürfen nie allein auf [pruefen] hin geschehen.
     */
    @Synchronized
    fun pruefen(n: PinNachweis, benoetigt: Set<KatalogId>, auftrag: Auftrag? = null): Boolean =
        gueltig(n, benoetigt, auftrag)

    /**
     * Löst [n] für [benoetigt] (beim [auftrag]) ein: gleiche Epoche, ≤ 30 s alt (Laufuhr), [benoetigt] ⊆ Umfang
     * und noch nie eingelöst. Bei aktivem fremdem Dienst zusätzlich (E-31): unmittelbar ausgestellt, an genau
     * diesen [auftrag] gebunden und Umfang = [benoetigt]. `true` = gültig, danach verbraucht.
     */
    @Synchronized
    fun einloesen(n: PinNachweis, benoetigt: Set<KatalogId>, auftrag: Auftrag? = null): Boolean {
        if (!gueltig(n, benoetigt, auftrag)) return false
        eingeloest += n.nummer
        // Ältere Nummern sind ohnehin abgelaufen; die Liste bleibt klein.
        while (eingeloest.size > MERKEN) eingeloest.remove(eingeloest.first())
        return true
    }

    private fun gueltig(n: PinNachweis, benoetigt: Set<KatalogId>, auftrag: Auftrag?): Boolean {
        val grund = n.epoche == epoche &&
            frisch(n.ausgestelltLaufMs, uhr.laufMs()) &&
            n.umfang.containsAll(benoetigt) &&
            n.nummer !in eingeloest
        return grund && (!fremderDienstAktiv() || einmalToken(n, benoetigt, auftrag))
    }

    private fun fremderDienstAktiv(): Boolean = runCatching(fremderDienst).getOrDefault(true)

    /** E-31: unmittelbar, für genau diesen Auftrag ausgestellt und genau der benötigte Umfang. */
    private fun einmalToken(n: PinNachweis, benoetigt: Set<KatalogId>, auftrag: Auftrag?): Boolean =
        n.unmittelbar && auftrag != null && n.auftrag == auftrag && n.umfang == benoetigt

    companion object {
        private const val MERKEN = 64

        /** Frist auf der Laufuhr: nicht in der Zukunft, jünger als [PinNachweis.GUELTIG_MS]. */
        fun frisch(ausgestelltLaufMs: Long, jetztLaufMs: Long): Boolean =
            jetztLaufMs >= ausgestelltLaufMs && jetztLaufMs - ausgestelltLaufMs < PinNachweis.GUELTIG_MS
    }
}
