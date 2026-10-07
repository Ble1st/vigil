package de.ble1st.vigil.design

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Formen (Plan §3.2). Kein Shape-Morphing. */
object VigilFormen {
    /** Chips, Felder. */
    val klein = RoundedCornerShape(8.dp)

    /** Zeilen in Gruppen. */
    val mittel = RoundedCornerShape(12.dp)

    /** Karten. */
    val gross = RoundedCornerShape(16.dp)

    /** Dialoge, Sheets. */
    val sehrGross = RoundedCornerShape(28.dp)

    /** Badges, Knöpfe, PIN-Tasten. */
    val voll = CircleShape

    /** Dieselben Stufen als M3-Shapes. */
    val m3 = Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = klein,
        medium = mittel,
        large = gross,
        extraLarge = sehrGross,
    )
}
