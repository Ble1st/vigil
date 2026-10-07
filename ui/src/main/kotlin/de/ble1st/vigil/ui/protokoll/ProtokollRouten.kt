package de.ble1st.vigil.ui.protokoll

import kotlinx.serialization.Serializable

/** Routen des Bereichs Protokoll (Plan §3.4). */
@Serializable
data object Protokoll

@Serializable
data object Sicherheitsprotokoll

@Serializable
data object Wochenbericht

@Serializable
data object Export

@Serializable
data object ExportPruefen
