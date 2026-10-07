package de.ble1st.vigil.kern.modell

/**
 * Frische-PIN-Nachweis (Warden `security/FrischePin.kt` `PinNachweis`): ausgestellt nur von
 * `sicherheit/FrischePin` nach PIN oder Class-3-Biometrie, gilt ≤ 30 s, nur in derselben Epoche (Display
 * aus/Hintergrund beendet sie), einmalig und nur für genau die IDs in [umfang].
 *
 * Kein `data class`: kein `copy`, keine Gleichheit über Inhalte; der Konstruktor ist modul-intern, damit kein
 * anderes Modul einen Nachweis fälschen kann. [toString] verrät nichts (Plan §6.4 Regel 10).
 *
 * @property ausgestelltLaufMs `elapsedRealtime` beim Ausstellen (unabhängig von der Wanduhr).
 * @property ausgestelltWandMs Wanduhr beim Ausstellen (nur Protokoll).
 * @property epoche Sitzungsepoche; endet bei Display aus oder Hintergrund.
 * @property nummer fortlaufende Nummer gegen doppeltes Einlösen.
 * @property unmittelbar direkt nach der PIN-Eingabe ausgestellt – nur ein solcher Nachweis gilt, solange ein
 *   fremder Dienst (Bedienungshilfe, Benachrichtigungszugriff, Autofill) aktiv ist (Warden S5-3).
 */
class PinNachweis internal constructor(
    val umfang: Set<KatalogId>,
    val ausgestelltLaufMs: Long,
    val ausgestelltWandMs: Long,
    val epoche: Long,
    val nummer: Long,
    val unmittelbar: Boolean,
) {
    override fun toString(): String = "PinNachweis(…)"

    companion object {
        /** Gültigkeit eines Nachweises (Plan §2.6: ≤ 30 s). */
        const val GUELTIG_MS: Long = 30_000L
    }
}
