package de.ble1st.vigil.ui.gemeinsam

import androidx.annotation.StringRes
import de.ble1st.vigil.kern.waechter.Eingriffsbefund
import de.ble1st.vigil.ui.R

/**
 * **F-Eingriffswerkzeuge (1.1.0): Anzeigetexte der Befunde** (`strings_eingriff.xml`, de = wörtlich
 * `Eingriffsbefund.text`/`titel`) – eigenes Objekt neben [Kerntexte] (dessen Funktionsgrenze). `when` ohne `else`: ein
 * neuer Befund bricht den Bau, bis er Texte hat.
 */
object Eingriffstexte {
    /** F-Eingriffswerkzeuge (1.1.0): Satzteil eines Befunds (`Eingriffsbefund.text`, Nutzlast `befund`). */
    @StringRes
    fun befund(b: Eingriffsbefund): Int = when (b) {
        Eingriffsbefund.ROOT_VERWALTUNG -> R.string.kt_eb_root
        Eingriffsbefund.HOOK_VERWALTUNG -> R.string.kt_eb_hook
        Eingriffsbefund.XPOSED_MODUL -> R.string.kt_eb_xposed
        Eingriffsbefund.FRIDA_GADGET -> R.string.kt_eb_frida
        Eingriffsbefund.LSPATCH -> R.string.kt_eb_lspatch
        Eingriffsbefund.TEST_KEYS -> R.string.kt_eb_test_keys
        Eingriffsbefund.ENTWICKLERBAU -> R.string.kt_eb_entwicklerbau
    }

    /** F-Eingriffswerkzeuge (1.1.0): Stichwort eines Befunds (`Eingriffsbefund.titel`, Wächter-Detail). */
    @StringRes
    fun titel(b: Eingriffsbefund): Int = when (b) {
        Eingriffsbefund.ROOT_VERWALTUNG -> R.string.kt_et_root
        Eingriffsbefund.HOOK_VERWALTUNG -> R.string.kt_et_hook
        Eingriffsbefund.XPOSED_MODUL -> R.string.kt_et_xposed
        Eingriffsbefund.FRIDA_GADGET -> R.string.kt_et_frida
        Eingriffsbefund.LSPATCH -> R.string.kt_et_lspatch
        Eingriffsbefund.TEST_KEYS -> R.string.kt_et_test_keys
        Eingriffsbefund.ENTWICKLERBAU -> R.string.kt_et_entwicklerbau
    }
}
