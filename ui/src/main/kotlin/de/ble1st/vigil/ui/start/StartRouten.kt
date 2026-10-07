package de.ble1st.vigil.ui.start

import kotlinx.serialization.Serializable

/** Routen des Bereichs Start (Plan §3.4). */
@Serializable
data object Start

/** Pflichtschritte nach dem Provisioning; [schritt] zählt ab 1. */
@Serializable
data class Einfuehrung(val schritt: Int)

/** Vigil ist (noch) nicht Device Owner. */
@Serializable
data object NichtVerwaltet
