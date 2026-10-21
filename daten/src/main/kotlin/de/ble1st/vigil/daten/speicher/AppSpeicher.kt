package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.ports.Appablage
import de.ble1st.vigil.kern.ports.Appstand
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [Appablage] (M4 Dl. 3): Freigabeliste (Zero-Trust), vertraute Apps, von Vigil pausierte Pakete, entzogene
 * Rechte, vom Nutzer zurückgegebene Rechte, die Merker „Ist nicht bestätigt“ (`offen`, Paket 2) sowie
 * Mobilfunkdaten-Sperren und gehärtete Browser (Pro-App-Menü) in `zustand/apps.json`, atomar mit `fsync`.
 * Geschrieben **nur vom Änderungspfad** (`kern/aenderung/Paketpfad`) und – bereinigend – von der App-Pflege der
 * Wächter (`Appquellen.aendern`: Deinstalliertes vergessen, Merker löschen, Soll nachziehen).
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
        val signaturen: Map<String, String> = emptyMap(),
        /** Paket 2: Merker `Appstand.offen`; fehlt das Feld (Altbestand), ist es leer – keine Migration. */
        val offen: List<String> = emptyList(),
        /** Pro-App-Menü: Mobilfunkdaten gesperrt bzw. Browser gehärtet; fehlt das Feld (Altbestand), ist es leer. */
        val mobildatenGesperrt: List<String> = emptyList(),
        val browserGehaertet: List<String> = emptyList(),
        /** Vom Nutzer zurückgegebene Rechte (Wächter #15 entzieht sie nicht erneut); fehlt das Feld, ist es leer. */
        val zurueckgegeben: Map<String, List<String>> = emptyMap(),
    ) {
        fun alsKern() = Appstand(
            freigegeben.toSortedSet(),
            vertraut.toSortedSet(),
            pausiert.toSortedSet(),
            entzogen.mapValues { it.value.toSortedSet() },
            signaturen,
            offen.toSortedSet(),
            mobildatenGesperrt.toSortedSet(),
            browserGehaertet.toSortedSet(),
            zurueckgegeben.mapValues { it.value.toSortedSet() },
        )

        companion object {
            fun aus(s: Appstand) = Form(
                s.freigegeben.sorted(),
                s.vertraut.sorted(),
                s.pausiert.sorted(),
                s.entzogen.toSortedMap().mapValues { it.value.sorted() },
                s.signaturen.toSortedMap(),
                s.offen.sorted(),
                s.mobildatenGesperrt.sorted(),
                s.browserGehaertet.sorted(),
                s.zurueckgegeben.toSortedMap().mapValues { it.value.sorted() },
            )
        }
    }
}
