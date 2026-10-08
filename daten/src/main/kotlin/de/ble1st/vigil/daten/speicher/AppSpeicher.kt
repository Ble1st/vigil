package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.ports.Appablage
import de.ble1st.vigil.kern.ports.Appstand
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [Appablage] (M4 Dl. 3): Freigabeliste (Zero-Trust), vertraute Apps, von Vigil pausierte Pakete und entzogene
 * Rechte in `zustand/apps.json`, atomar mit `fsync`. Geschrieben **nur vom Änderungspfad**
 * (`kern/aenderung/Paketpfad`).
 * Fehlt die Datei, ist alles leer; unlesbar ⇒ wirft (Zero-Trust fällt dann aus, statt eine freigegebene App erneut
 * zu pausieren oder eine nicht freigegebene durchzulassen).
 */
class AppSpeicher(datei: File) : Appablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Synchronized
    override fun lesen(): Appstand = speicher.lesen()?.alsKern() ?: Appstand()

    @Synchronized
    override fun schreiben(stand: Appstand): Result<Unit> = speicher.schreiben(Form.aus(stand))

    @Serializable
    internal data class Form(
        val freigegeben: List<String> = emptyList(),
        val vertraut: List<String> = emptyList(),
        val pausiert: List<String> = emptyList(),
        val entzogen: Map<String, List<String>> = emptyMap(),
    ) {
        fun alsKern() = Appstand(
            freigegeben.toSortedSet(),
            vertraut.toSortedSet(),
            pausiert.toSortedSet(),
            entzogen.mapValues { it.value.toSortedSet() },
        )

        companion object {
            fun aus(s: Appstand) = Form(
                s.freigegeben.sorted(),
                s.vertraut.sorted(),
                s.pausiert.sorted(),
                s.entzogen.toSortedMap().mapValues { it.value.sorted() },
            )
        }
    }
}
