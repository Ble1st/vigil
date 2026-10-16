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

// --- Auswerter (Netzverkehr, Entsperr-Chronik) ---

@Serializable
data object NetzverkehrRoute

/** Domains einer App ([paket] = Paketname bzw. „?“ für Ereignisse ohne App-Zuordnung). */
@Serializable
data class NetzverkehrAppRoute(val paket: String)

@Serializable
data object EntsperrchronikRoute

/** Ein Tag der Entsperr-Chronik ([tag] = Tagesnummer in Ortszeit, wie `LocalDate.toEpochDay`). */
@Serializable
data class EntsperrTagRoute(val tag: Long)
