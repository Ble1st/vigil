package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.Dauerhaft
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import de.ble1st.vigil.kern.protokoll.Netzprotokoll
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/**
 * **Netzprotokoll-Ablage** (#58, E-14) in `waechter/netzprotokoll.jsonl` – eine JSON-Zeile je [Netzeintrag], ohne
 * Nutzdaten. Jeder [anhaengen] und jedes [bereinigen] (Tageslauf) schreibt die Datei neu, nachdem
 * [Netzprotokoll.bereinigen] alles älter als 7 Tage und über der Obergrenze entfernt hat (Temp-Datei + `fsync` +
 * Umbenennen). Unlesbare Zeilen fallen weg. Kein Teil der Protokollkette und des Exports.
 */
class NetzprotokollSpeicher(private val datei: File) {
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun eintraege(): List<Netzeintrag> = lesen()

    /** Neuen Stapel anhängen (gefaltet), danach bereinigen; liefert die Zahl der Einträge danach. */
    @Synchronized
    fun anhaengen(neu: List<Netzeintrag>, jetztMs: Long): Result<Int> = runCatching {
        val alle = Netzprotokoll.bereinigen(lesen() + Netzprotokoll.falten(neu), jetztMs, ::groesse)
        schreiben(alle)
        alle.size
    }

    /** Tageslauf und Debug: alles älter als 7 Tage bzw. über der Obergrenze entfernen; liefert die Zahl entfernter. */
    @Synchronized
    fun bereinigen(jetztMs: Long): Result<Int> = runCatching {
        val vorher = lesen()
        val nachher = Netzprotokoll.bereinigen(vorher, jetztMs, ::groesse)
        if (nachher.size != vorher.size || datei.length() > Netzprotokoll.HOECHST_BYTES) schreiben(nachher)
        vorher.size - nachher.size
    }

    /**
     * Löscht die Ablage (und eine liegengebliebene Temp-Datei) endgültig – Teil von „Protokoll löschen“
     * (E-108, DSGVO Art. 17): das Netzprotokoll trägt Paketnamen, Ziele und Zeitpunkte. Fehlt die Datei, ist das
     * Ergebnis ebenfalls Erfolg (idempotent).
     */
    @Synchronized
    fun loeschen(): Result<Unit> = runCatching<Unit> {
        val temp = File(datei.parentFile, datei.name + ".tmp")
        if (datei.isFile) check(datei.delete()) { "Netzprotokoll nicht löschbar" }
        if (temp.isFile) check(temp.delete()) { "Netzprotokoll-Temp nicht löschbar" }
        datei.parentFile?.takeIf { it.isDirectory }?.let { Dauerhaft.verzeichnis(it) }
    }

    /** Dateigröße in Byte (Anzeige). */
    fun bytes(): Long = if (datei.exists()) datei.length() else 0L

    private fun groesse(e: Netzeintrag): Int = json.encodeToString(Netzeintrag.serializer(), e).length + 1

    private fun lesen(): List<Netzeintrag> {
        if (!datei.exists()) return emptyList()
        return datei.readLines().filter { it.isNotBlank() }.mapNotNull { z ->
            runCatching { json.decodeFromString(Netzeintrag.serializer(), z) }.getOrNull()
        }
    }

    private fun schreiben(alle: List<Netzeintrag>) {
        datei.parentFile?.mkdirs()
        val temp = File(datei.parentFile, datei.name + ".tmp")
        FileOutputStream(temp).use { aus ->
            alle.forEach { e -> aus.write((json.encodeToString(Netzeintrag.serializer(), e) + "\n").toByteArray()) }
            aus.fd.sync()
        }
        check(temp.renameTo(datei)) { "Netzprotokoll nicht umbenennbar" }
        // N23: Verzeichnis-Eintrag fsyncen, damit der Rename einen Stromausfall übersteht.
        Dauerhaft.verzeichnis(checkNotNull(datei.parentFile) { "Datei ohne Verzeichnis" })
    }
}
