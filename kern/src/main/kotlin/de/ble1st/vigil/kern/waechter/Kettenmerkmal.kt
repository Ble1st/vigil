package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.protokoll.Kettenbefund

/**
 * **E-61:** Merkmal eines Kettenbefunds, das der Wächter `PROTOKOLLKETTE` als „zuletzt gemeldet“ führt
 * ([Gesundheit.gemeldet]). Prozessstart (`DatenStart` über `:app/Dienste.startroutine`) und 6-h-Lauf
 * (`laufzeit/takt/Kettenwaechter`) benutzen **dieselbe** Marke – ein Bruch wird so je Bruch genau einmal
 * gemeldet, gleich wer ihn zuerst sieht. `null` = nichts zu merken (intakt oder nicht prüfbar).
 */
object Kettenmerkmal {
    fun von(k: Kettenbefund): String? = when (k) {
        is Kettenbefund.Bruch -> "bruch:${k.position}:${k.grund}"
        is Kettenbefund.Abbruch -> "abbruch:${k.position}"
        is Kettenbefund.Intakt, is Kettenbefund.Unpruefbar -> null
    }

    /**
     * Ein Bruch soll gemeldet werden, wenn sein Merkmal nicht schon gemerkt ist. Liefert die neue Marke und ob
     * zu melden ist; für alles außer `Bruch` ist nichts zu melden (Abbruch: Zustand, E-37; nicht prüfbar: E-35).
     */
    fun bruchMelden(k: Kettenbefund, gemeldet: String?): Boolean =
        k is Kettenbefund.Bruch && von(k) != gemeldet
}
