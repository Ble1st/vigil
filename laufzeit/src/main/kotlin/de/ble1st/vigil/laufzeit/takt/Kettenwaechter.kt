package de.ble1st.vigil.laufzeit.takt

import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Kettenmerkmal
import de.ble1st.vigil.kern.waechter.Waechter

/**
 * **Kettenalarm #22** (Plan §4.4, §5.1; Warden `AuditLog.checkIntegrityAndAlert`) im 6-h-Takt: Kette prüfen und
 * * **Bruch** ⇒ `PROTOKOLL_BRUCH` (GEFAHR) – derselbe Bruch (Stelle + Grund) nur einmal, nicht in jedem Takt und
 *   nicht noch einmal, wenn ihn der Prozessstart schon gemeldet hat (E-61, gemeinsame Marke [Kettenmerkmal]);
 * * **Abbruch** ⇒ Zustand (E-37): eine Protokollzeile, keine Benachrichtigung, keine Ereignisart;
 * * **nicht prüfbar** ⇒ Ausfall WARNUNG (E-35), kein `PROTOKOLL_BRUCH`;
 * * **intakt** ⇒ Wächter gesund.
 */
class Kettenwaechter(
    private val pruefen: () -> Kettenbefund,
    private val gesundheit: Gesundheit,
    private val ereignis: (Ereignis) -> Unit,
    private val befund: (Waechterbefund) -> Unit,
    private val uhr: Uhr,
) {
    fun laufen(): Kettenbefund {
        val k = runCatching(pruefen)
            .getOrElse { Kettenbefund.Unpruefbar("Prüfung gescheitert: ${it.javaClass.simpleName}") }
        when (k) {
            is Kettenbefund.Intakt -> if (neu(null)) merkenSetzen(null)
            is Kettenbefund.Abbruch -> if (neu(Kettenmerkmal.von(k))) {
                befund(zeile(Befundart.ZUSTAND, "Protokoll: Schreiben unterbrochen (Zeile ${k.position}: ${k.grund})"))
                // Bugfind N21: Marke erst nach der Zustellung setzen – sonst wiederholt eine fehlgeschlagene
                // Meldung sich nie.
                merkenSetzen(Kettenmerkmal.von(k))
            }
            is Kettenbefund.Bruch -> if (neu(Kettenmerkmal.von(k))) {
                ereignis(
                    Ereignis(
                        Ereignisart.PROTOKOLL_BRUCH,
                        uhr.wandMs(),
                        uhr.laufMs(),
                        Waechter.PROTOKOLLKETTE.titel,
                        mapOf(BEFUND to "Zeile ${k.position}: ${k.grund}"),
                    ),
                )
                // Bugfind N21: Marke erst nach der Zustellung setzen (s. o.).
                merkenSetzen(Kettenmerkmal.von(k))
            }
            is Kettenbefund.Unpruefbar -> {
                gesundheit.ausfall(Waechter.PROTOKOLLKETTE, "Protokoll nicht prüfbar: ${k.grund}")
                return k
            }
        }
        gesundheit.erfolg(Waechter.PROTOKOLLKETTE)
        return k
    }

    /** `true`, wenn [merkmal] noch nicht gemeldet ist (nur prüfen, nicht setzen). */
    private fun neu(merkmal: String?): Boolean = gesundheit.gemeldet(Waechter.PROTOKOLLKETTE) != merkmal

    /** Merkmal setzen – erst nach erfolgreicher Zustellung (Bugfind N21); Schreibfehler nicht werfen (N14). */
    private fun merkenSetzen(merkmal: String?) {
        runCatching { gesundheit.gemeldetSetzen(Waechter.PROTOKOLLKETTE, merkmal) }
    }

    private fun zeile(art: Befundart, text: String) =
        Waechterbefund(Waechter.PROTOKOLLKETTE.titel, art, text, uhr.wandMs(), uhr.laufMs())
}
