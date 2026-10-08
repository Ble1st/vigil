package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Grundlinienablage
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [Grundlinienablage] (Plan §2.7 „Wächter-Grundlinien“): alle Grundlinien in `waechter/grundlinien.json`,
 * atomar mit `fsync`, je Wächter nach Name. Fehlt die Datei, ist nichts gesetzt (erster Lauf); unlesbar ⇒ wirft
 * (der Wächter fällt dann aus, statt still eine neue Grundlinie ohne Alarm zu setzen).
 */
class GrundlinienSpeicher(datei: File) : Grundlinienablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Synchronized
    override fun lesen(): Grundlinien = Grundlinien(speicher.lesen()?.je.orEmpty().mapValues { it.value.alsKern() })

    @Synchronized
    override fun schreiben(g: Grundlinien): Result<Unit> =
        speicher.schreiben(Form(g.je.toSortedMap().mapValues { LinieForm.aus(it.value) }))

    @Serializable
    internal data class LinieForm(
        val bekannt: List<String> = emptyList(),
        val gemeldet: List<String> = emptyList(),
        val namen: Map<String, String> = emptyMap(),
        val fremdAktiv: Boolean = false,
        val gesetztWandMs: Long = 0L,
    ) {
        fun alsKern() = Grundlinie(bekannt.toSortedSet(), gemeldet.toSortedSet(), namen, fremdAktiv, gesetztWandMs)

        companion object {
            fun aus(g: Grundlinie) =
                LinieForm(g.bekannt.sorted(), g.gemeldet.sorted(), g.namen.toSortedMap(), g.fremdAktiv, g.gesetztWandMs)
        }
    }

    @Serializable
    internal data class Form(val je: Map<String, LinieForm> = emptyMap())
}
