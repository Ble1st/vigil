package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Termin
import de.ble1st.vigil.kern.automatik.Terminablage
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.kern.automatik.Zubehoerablage
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [Terminablage] (#30/#31, Selbstheilung #50): die geplanten Termine in `zustand/termine.json` – Anzeige der
 * Restzeit, Folgeversuche und „nie verschieben“ bei der Selbstheilung. Unbekannte Alarm-Namen werden übergangen;
 * unlesbar ⇒ leer (die Selbstheilung plant dann aus den Einstellungen neu).
 */
class Terminspeicher(datei: File) : Terminablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    override fun lesen(): Map<Alarmart, Termin> = runCatching {
        speicher.lesen()?.je.orEmpty().mapNotNull { (name, t) ->
            val art = runCatching { Alarmart.valueOf(name) }.getOrNull()
            art?.let { a -> a to Termin(a, t.zeitpunktMs, t.boot, t.versuche) }
        }.toMap()
    }.getOrDefault(emptyMap())

    @Synchronized
    override fun schreiben(termin: Termin): Result<Unit> = runCatching {
        val alt = runCatching { speicher.lesen()?.je.orEmpty() }.getOrDefault(emptyMap())
        val neu = alt + (termin.art.name to TerminForm(termin.zeitpunktMs, termin.boot, termin.versuche))
        speicher.schreiben(Form(neu.toSortedMap())).getOrThrow()
    }

    @Synchronized
    override fun entfernen(art: Alarmart): Result<Unit> = runCatching {
        val alt = runCatching { speicher.lesen()?.je.orEmpty() }.getOrDefault(emptyMap())
        if (art.name in alt) speicher.schreiben(Form((alt - art.name).toSortedMap())).getOrThrow()
    }

    @Serializable
    internal data class TerminForm(val zeitpunktMs: Long, val boot: Long, val versuche: Int = 0)

    @Serializable
    internal data class Form(val je: Map<String, TerminForm> = emptyMap())
}

/**
 * Port [Zubehoerablage] (#26, Warden `UsbAccessoryAllowlist`): angesteckte USB-Geräte und AOA-Zubehöre in
 * `zustand/zubehoer.json` – Schlüssel `vendorId:productId` bzw. `Hersteller|Modell`, Name, zuletzt gesehen,
 * vertraut. **Keine Seriennummern.** Höchstens [HOECHSTENS] Einträge; darüber fallen die ältesten nicht vertrauten
 * weg. Neu gesehen erneuert Name und Zeit, das Vertrauen bleibt.
 */
class Zubehoerliste(datei: File) : Zubehoerablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    override fun lesen(): List<Zubehoer> = runCatching {
        speicher.lesen()?.eintraege.orEmpty().map { Zubehoer(it.schluessel, it.name, it.gesehenWandMs, it.vertraut) }
    }.getOrDefault(emptyList())

    @Synchronized
    override fun merken(z: Zubehoer): Result<Unit> = runCatching {
        val alt = lesen()
        val vorher = alt.firstOrNull { it.schluessel == z.schluessel }
        val neu = alt.filterNot { it.schluessel == z.schluessel } +
            z.copy(name = z.name.ifBlank { vorher?.name ?: z.schluessel }, vertraut = vorher?.vertraut ?: false)
        val vertraut = neu.filter { it.vertraut }
        val rest = neu.filterNot { it.vertraut }.sortedByDescending { it.gesehenWandMs }
            .take((HOECHSTENS - vertraut.size).coerceAtLeast(0))
        schreiben((vertraut + rest).sortedByDescending { it.gesehenWandMs })
    }

    @Synchronized
    override fun vertrauen(schluessel: String, vertraut: Boolean): Result<Boolean> = runCatching {
        val alt = lesen()
        if (alt.none { it.schluessel == schluessel }) return@runCatching false
        schreiben(alt.map { if (it.schluessel == schluessel) it.copy(vertraut = vertraut) else it })
        true
    }

    private fun schreiben(liste: List<Zubehoer>) {
        val form = Form(liste.map { Eintrag(it.schluessel, it.name, it.gesehenWandMs, it.vertraut) })
        speicher.schreiben(form).getOrThrow()
    }

    @Serializable
    internal data class Eintrag(
        val schluessel: String,
        val name: String,
        val gesehenWandMs: Long,
        val vertraut: Boolean,
    )

    @Serializable
    internal data class Form(val eintraege: List<Eintrag> = emptyList())

    companion object {
        const val HOECHSTENS: Int = 50
    }
}
