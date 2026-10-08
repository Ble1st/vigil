package de.ble1st.vigil.laufzeit

import de.ble1st.vigil.laufzeit.anker.Verteiler

/**
 * Die Laufzeit-Bausteine eines Prozesses (Plan §2.2 `:laufzeit`), gebaut von `:app/Dienste` (Verdrahtung von Hand):
 * der eine [strang] und der [verteiler] der System-Signale. Anker, Device-Admin-Empfänger, Boot-Empfänger und Worker
 * erreichen sie über [LaufzeitWirt] (die Application).
 */
class Laufzeit(val strang: VigilStrang, val verteiler: Verteiler)

/** Die Application stellt die [Laufzeit] bereit (wie `KachelWirt`). */
interface LaufzeitWirt {
    val laufzeit: Laufzeit
}
