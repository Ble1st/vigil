package de.ble1st.vigil

import android.content.Context

/** Release: FLAG_SECURE auf PIN-, Codes- und Nachweis-Seiten **immer** (kein Schalter, Plan §3.3). */
object Fensterregeln {
    @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
    fun bildschirmschutz(context: Context): Boolean = true
}
