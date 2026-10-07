package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L1 ADB-Sperre (Warden `l01_adb.rs`): Jede Sperre, die adb kappt (`debugging`, `usb_data_signaling`),
 * verlangt das Wort – auch allein, ohne vollständiges Trio. Vervollständigt dieselbe Änderung das Trio,
 * entscheidet für `debugging` allein L1-Trio; diese Regel tritt dann nur für `usb_data_signaling` hinzu.
 */
internal object L01Adb {
    private val DEBUGGING = KatalogId("debugging")

    fun pruefen(s: Sammler, neu: Set<KatalogId>, nachher: Set<KatalogId>) {
        val trio = L01Trio.enthaeltTrio(nachher)
        val betroffen = Relevanz.ADB.filter { it in neu && !(trio && it == DEBUGGING) }
        if (betroffen.isNotEmpty()) s.befund(Pruefcode.L1_ADB_BESTAETIGEN, Art.BESTAETIGEN, betroffen)
    }
}
