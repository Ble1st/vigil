package de.ble1st.vigil.kern.ereignis

import kotlinx.serialization.Serializable

/**
 * Ein Ereignis eines Wächters oder Automaten (Konzept §4.2, Plan §2.5) – serialisierbar, steht so im Protokoll.
 *
 * @property wandMs Wanduhr (Anzeige, Wochenbericht); verstellbar.
 * @property laufMs `elapsedRealtime` (Entprellung, Flutschutz); beginnt nach jedem Neustart bei null.
 * @property quelle Erzeuger (Wächter- oder Automatenname), nur zur Anzeige.
 * @property nutzlast Felder laut [Ereignisart.pflicht] (und optional weitere); nie Kennungen oder Geheimnisse.
 * @property stufe Meldestufe dieses Ereignisses (Standard: die der Art).
 */
@Serializable
data class Ereignis(
    val art: Ereignisart,
    val wandMs: Long,
    val laufMs: Long,
    val quelle: String,
    val nutzlast: Map<String, String> = emptyMap(),
    val stufe: Meldestufe = art.stufe,
) {
    init {
        val fehlt = art.pflicht.filter { nutzlast[it].isNullOrEmpty() }
        require(fehlt.isEmpty()) { "$art: Pflichtfeld fehlt: $fehlt" }
    }

    /**
     * Entprell-Schlüssel: Art, Schlüsselfelder und feine Felder der Art (W-04) – und die Stufe, wenn sie von der der
     * Art abweicht (ein GEFAHR darf nie von einem gleichartigen HINWEIS entprellt werden).
     */
    val schluessel: String
        get() = (
            listOf(art.name) + art.schluessel.map { nutzlast.getValue(it) } + art.fein.map { nutzlast[it].orEmpty() } +
                listOfNotNull(stufe.name.takeIf { stufe != art.stufe })
            ).joinToString("|")
}

/** Art eines Wächter-Befunds außerhalb der Ereignisarten (Plan §4.3: Ausfall ≠ Zustand, Review §4.2 Nr. 1). */
enum class Befundart {
    /** Der Wächter konnte nicht prüfen (Lesefehler, Ausnahme): Warnung, färbt die Startseite. */
    AUSFALL,

    /** Ein Zustand, den der Nutzer kennen sollte (z. B. „Auto-Revoke aus“): nur Karte und Wochenbericht. */
    ZUSTAND,

    /** Der Wächter lief wieder fehlerfrei – hebt einen früheren Ausfall auf. */
    IN_ORDNUNG,
}

/**
 * Gesundheit eines Wächters (Warden `data/GuardHealth.kt`): **kein Ereignis**, sondern eine eigene Meldung. Ein
 * Ausfall löst keine Reaktion aus und ist nie eine Ereignisart (stilles Scheitern sichtbar machen, ohne einen
 * Wächterfehler mit einem Befund zu verwechseln).
 */
@Serializable
data class Waechterbefund(
    val quelle: String,
    val art: Befundart,
    val text: String,
    val wandMs: Long,
    val laufMs: Long,
)
