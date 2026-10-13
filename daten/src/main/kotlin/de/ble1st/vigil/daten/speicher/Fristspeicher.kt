package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.frist.Fristablage
import de.ble1st.vigil.kern.frist.Fristeintrag
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Zusatz
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [Fristablage] (F1, befristete Lockerung): `zustand/fristen.json` – je Merker die gelockerten IDs, die Wahl
 * davor und danach, die Frist und die drei Uhren (Laufuhr, Wanduhr, `BOOT_COUNT`). **Nur IDs, Namen von Stufe und
 * Zusatz und Zahlen** – keine Texte.
 *
 * Fehlt die Datei ⇒ keine Merker. **Unlesbar, zu neu oder mit unbekanntem Namen ⇒ Fehler** (nie „leer“ geraten:
 * sonst würde eine beschädigte Datei alle offenen Lockerungen vergessen; der Fristlauf meldet den Ausfall).
 */
class Fristspeicher(datei: File) : Fristablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Synchronized
    override fun lesen(): Result<List<Fristeintrag>> = runCatching {
        speicher.lesen()?.eintraege.orEmpty().map { it.alsEintrag() }
    }

    @Synchronized
    override fun schreiben(eintraege: List<Fristeintrag>): Result<Unit> =
        speicher.schreiben(Form(eintraege.sortedBy { it.nr }.map(EintragForm::aus)))

    @Serializable
    internal data class WahlForm(
        val stufe: String? = null,
        val zusatz: List<String> = emptyList(),
        val ein: List<String> = emptyList(),
        val aus: List<String> = emptyList(),
    ) {
        fun alsWahl(): Richtlinienwahl = Richtlinienwahl(
            stufe = stufe?.let(Stufe::valueOf),
            zusatz = zusatz.mapTo(mutableSetOf(), Zusatz::valueOf),
            ein = ein.mapTo(sortedSetOf()) { KatalogId(it) },
            aus = aus.mapTo(sortedSetOf()) { KatalogId(it) },
        )

        companion object {
            fun aus(w: Richtlinienwahl) = WahlForm(
                stufe = w.stufe?.name,
                zusatz = w.zusatz.map { it.name }.sorted(),
                ein = w.ein.map { it.wert }.sorted(),
                aus = w.aus.map { it.wert }.sorted(),
            )
        }
    }

    @Serializable
    internal data class EintragForm(
        val nr: Long,
        val ids: List<String>,
        val vorher: WahlForm,
        val nachher: WahlForm,
        val fristMs: Long,
        val laufMs: Long,
        val wandMs: Long,
        val boot: Long,
        val versuche: Int = 0,
    ) {
        fun alsEintrag(): Fristeintrag = Fristeintrag(
            nr = nr,
            ids = ids.mapTo(sortedSetOf()) { KatalogId(it) },
            vorher = vorher.alsWahl(),
            nachher = nachher.alsWahl(),
            fristMs = fristMs,
            laufMs = laufMs,
            wandMs = wandMs,
            boot = boot,
            versuche = versuche,
        )

        companion object {
            fun aus(e: Fristeintrag) = EintragForm(
                nr = e.nr,
                ids = e.ids.map { it.wert }.sorted(),
                vorher = WahlForm.aus(e.vorher),
                nachher = WahlForm.aus(e.nachher),
                fristMs = e.fristMs,
                laufMs = e.laufMs,
                wandMs = e.wandMs,
                boot = e.boot,
                versuche = e.versuche,
            )
        }
    }

    @Serializable
    internal data class Form(val eintraege: List<EintragForm> = emptyList())
}
