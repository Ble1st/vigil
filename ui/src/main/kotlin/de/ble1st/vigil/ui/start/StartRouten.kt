package de.ble1st.vigil.ui.start

import kotlinx.serialization.Serializable

/** Routen des Bereichs Start (Plan §3.4). */
@Serializable
data object Start

/** Pflichtschritte nach dem Provisioning; der Schritt ergibt sich aus dem gespeicherten Stand (nie aus der Route). */
@Serializable
data object Einfuehrung

/** Vigil ist (noch) nicht Device Owner. */
@Serializable
data object NichtVerwaltet
