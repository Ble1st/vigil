package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.waechter.Sicherheitslogablage
import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [Sicherheitslogablage] (Plan §5.1 #9, Warden `data/SecurityLogStore.kt`): die abgeholten Einträge des
 * Sicherheitsprotokolls in `waechter/sicherheitsprotokoll.json` (höchstens [HOECHSTENS], die neuesten bleiben) und
 * die Merker der Einmal-Alarme. Unlesbare Datei ⇒ leer beginnen (das Protokoll ist ein Puffer, kein Beweis; die
 * Alarme selbst stehen in der Protokollkette).
 */
class SicherheitsprotokollSpeicher(datei: File) : Sicherheitslogablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    private fun form(): Form = runCatching { speicher.lesen() }.getOrNull() ?: Form()

    /** Gesicherte Einträge, neueste zuerst (Seite „Sicherheitsprotokoll“ in Dl. 4). N23: wie die Schreiber synchron. */
    @Synchronized
    fun eintraege(): List<Sicherheitslogeintrag> = form().eintraege.map { it.alsKern() }

    @Synchronized
    override fun anhaengen(neu: List<Sicherheitslogeintrag>, wandMs: Long): Result<Int> = runCatching {
        val f = form()
        val alle = (neu.map { EintragForm.aus(it) } + f.eintraege).sortedByDescending { it.zeitNs }.take(HOECHSTENS)
        speicher.schreiben(f.copy(geholtWandMs = wandMs, eintraege = alle)).getOrThrow()
        alle.size
    }

    @Synchronized
    override fun schluessel(): Set<String> = form().eintraege.mapTo(HashSet()) { it.alsKern().schluessel }

    @Synchronized
    override fun bekannt(): Set<String> = form().bekannt.toSet()

    @Synchronized
    override fun bekanntSetzen(bekannt: Set<String>): Result<Unit> =
        speicher.schreiben(form().copy(bekannt = bekannt.sorted()))

    @Serializable
    internal data class EintragForm(val id: Long, val tag: Int, val zeitNs: Long, val daten: List<String>) {
        fun alsKern() = Sicherheitslogeintrag(id, tag, zeitNs, daten)

        companion object {
            fun aus(e: Sicherheitslogeintrag) = EintragForm(e.id, e.tag, e.zeitNs, e.daten)
        }
    }

    @Serializable
    internal data class Form(
        val geholtWandMs: Long = 0L,
        val eintraege: List<EintragForm> = emptyList(),
        val bekannt: List<String> = emptyList(),
    )

    companion object {
        const val HOECHSTENS: Int = 2_000
    }
}
