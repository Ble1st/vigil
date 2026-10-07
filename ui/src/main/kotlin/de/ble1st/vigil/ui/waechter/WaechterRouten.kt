package de.ble1st.vigil.ui.waechter

import kotlinx.serialization.Serializable

/** Routen des Bereichs Wächter (Plan §3.4). */
@Serializable
data object Waechter

/** Detail eines Wächters (`Waechter/{id}`). */
@Serializable
data class WaechterDetail(val id: String)

@Serializable
data object Meldungen

@Serializable
data object Reaktionen

@Serializable
data object Automatik

@Serializable
data object Kiosk
