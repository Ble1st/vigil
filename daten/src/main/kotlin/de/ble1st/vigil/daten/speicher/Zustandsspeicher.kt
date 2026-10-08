package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Zusatz
import de.ble1st.vigil.kern.ports.SollSpeicher
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.NeustartMerker
import de.ble1st.vigil.kern.reaktion.Neustartmarke
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.ReaktionsSpeicher
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [SollSpeicher] (Plan §2.7 „Zustand“): `zustand/soll.json`. Fehlt die Datei, ist der Soll [Soll.LEER]
 * (Einrichtung). Eine unlesbare Datei, eine unbekannte Stufe oder ein Widerspruch in der Wahl **wirft** – der
 * Änderungspfad bricht dann ab (fail-closed), statt mit einem geratenen Soll zu planen.
 */
class DateiSollSpeicher(datei: File) : SollSpeicher {
    private val speicher = JsonSpeicher(AtomareDatei(datei), SollForm.serializer())

    override fun lesen(): Soll = speicher.lesen()?.alsSoll() ?: Soll.LEER

    override fun schreiben(soll: Soll): Result<Unit> = speicher.schreiben(SollForm.aus(soll))

    @Serializable
    internal data class SollForm(
        val stufe: String? = null,
        val zusatz: List<String> = emptyList(),
        val ein: List<String> = emptyList(),
        val aus: List<String> = emptyList(),
        val ids: List<String> = emptyList(),
        val offen: List<String> = emptyList(),
        val einfuehrungOffen: Boolean = false,
    ) {
        fun alsSoll(): Soll = Soll(
            wahl = Richtlinienwahl(
                stufe = stufe?.let(Stufe::valueOf),
                zusatz = zusatz.mapTo(mutableSetOf(), Zusatz::valueOf),
                ein = ein.ids(),
                aus = aus.ids(),
            ),
            ids = ids.ids(),
            offen = offen.ids(),
            einfuehrungOffen = einfuehrungOffen,
        )

        companion object {
            fun aus(s: Soll) = SollForm(
                stufe = s.wahl.stufe?.name,
                zusatz = s.wahl.zusatz.map { it.name }.sorted(),
                ein = s.wahl.ein.texte(),
                aus = s.wahl.aus.texte(),
                ids = s.ids.texte(),
                offen = s.offen.texte(),
                einfuehrungOffen = s.einfuehrungOffen,
            )
        }
    }
}

/**
 * Port [ReaktionsSpeicher] (E-13): `zustand/reaktionen.json` mit der vom Nutzer eingestellten Belegung je Art.
 * Fehlt die Datei, gilt [Belegung.STANDARD]. Eine Art mit unbekanntem Namen, unbekannter Aktion oder einer
 * nicht erlaubten Kombination fällt einzeln auf den Standard zurück (Reaktionen verschärfen nur; der Standard ist
 * immer erlaubt) – eine unlesbare Datei wirft (`Reaktionen` nimmt dann ebenfalls den Standard).
 */
class DateiReaktionsSpeicher(datei: File) : ReaktionsSpeicher {
    private val speicher = JsonSpeicher(AtomareDatei(datei), BelegungForm.serializer())

    override fun lesen(): Belegung = speicher.lesen()?.alsBelegung() ?: Belegung.STANDARD

    override fun schreiben(belegung: Belegung): Result<Unit> = speicher.schreiben(BelegungForm.aus(belegung))

    @Serializable
    internal data class ReaktionForm(val aktion: String, val id: String? = null) {
        fun alsReaktion(): Reaktion = Reaktion(Aktion.valueOf(aktion), id?.let(::KatalogId))
    }

    @Serializable
    internal data class BelegungForm(val je: Map<String, List<ReaktionForm>> = emptyMap()) {
        fun alsBelegung(): Belegung = je.entries.fold(Belegung.STANDARD) { b, (art, liste) ->
            runCatching { b.mit(Ereignisart.valueOf(art), liste.mapTo(mutableSetOf()) { it.alsReaktion() }) }
                .getOrDefault(b)
        }

        companion object {
            fun aus(b: Belegung) = BelegungForm(
                b.je.entries.sortedBy { it.key }.associate { (art, r) ->
                    art.name to r.map { ReaktionForm(it.aktion.name, it.id?.wert) }.sortedBy { it.toString() }
                },
            )
        }
    }
}

/**
 * Port [NeustartMerker]: der letzte eigene Reaktionsneustart (Laufzeit + `BOOT_COUNT`). Liegt im
 * **Device-Protected-Speicher** (Plan §2.7: einziges DE-Datum), damit er auch vor dem ersten Entsperren nach dem
 * Neustart lesbar ist. Wird **vor** dem Neustart geschrieben (`Reaktionen`); `null` löscht die Marke.
 */
class DateiNeustartMerker(datei: File) : NeustartMerker {
    private val speicher = JsonSpeicher(AtomareDatei(datei), MerkerForm.serializer())

    override fun lesen(): Neustartmarke? =
        speicher.lesen()?.marke?.let { Neustartmarke(it.boot, it.laufMs, it.anlass) }

    override fun schreiben(marke: Neustartmarke?): Result<Unit> =
        speicher.schreiben(MerkerForm(marke?.let { MarkeForm(it.boot, it.laufMs, it.anlass) }))

    /** Seit M5 mit Anlass (Vigil-eigener Neustart, #37); alte Dateien ohne Feld bleiben lesbar. */
    @Serializable
    internal data class MarkeForm(val boot: Long, val laufMs: Long, val anlass: String? = null)

    @Serializable
    internal data class MerkerForm(val marke: MarkeForm? = null)
}

private fun List<String>.ids(): Set<KatalogId> = mapTo(sortedSetOf(), ::KatalogId)

private fun Set<KatalogId>.texte(): List<String> = map { it.wert }.sorted()
