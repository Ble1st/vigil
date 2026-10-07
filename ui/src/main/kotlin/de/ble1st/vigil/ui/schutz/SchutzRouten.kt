package de.ble1st.vigil.ui.schutz

import kotlinx.serialization.Serializable

/** Routen des Bereichs Schutz (Plan §3.4). */
@Serializable
data object Schutz

@Serializable
data object Vorschau

@Serializable
data object Katalog

/** Detail einer Richtlinie; [id] ist eine Katalog-ID (ab M1). */
@Serializable
data class Richtlinie(val id: String)

@Serializable
data object Apps

@Serializable
data object Eingabe
