package de.ble1st.vigil.design

import androidx.compose.ui.unit.dp

/** Abstände im 4-dp-Raster und feste Maße (Plan §3.2). */
object VigilAbstand {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    /** Seitenrand; Seiten mit großer Aussage nutzen [seitenrandWeit]. */
    val seitenrand = 20.dp
    val seitenrandWeit = 24.dp
    val zwischenAbschnitten = 32.dp
    val zwischenKarten = 12.dp

    /** Inhalt höchstens so breit, zentriert. */
    val inhaltMaxBreite = 720.dp
    val trefferMin = 48.dp
    val pinTasteMinHoehe = 64.dp
    val zeileEinzeilig = 56.dp
    val zeileZweizeilig = 72.dp
    val linieHoehe = 4.dp
    val kopfzeileMinHoehe = 64.dp
    val symbolBanner = 24.dp
}
