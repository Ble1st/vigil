package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.protokoll.DatenProtokoll
import de.ble1st.vigil.daten.protokoll.DatenStart
import de.ble1st.vigil.daten.protokoll.JsonlProtokollDatei
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.ProtokollSchluessel
import de.ble1st.vigil.testing.FakeProtokollSchluessel
import de.ble1st.vigil.testing.FakeUhr
import java.io.File
import java.io.FileOutputStream

/** Protokoll über einem echten Verzeichnis (Temp-Ordner), mit Testschlüssel und Testuhr. */
internal class ProtokollWelt(
    val verzeichnis: File,
    val schluessel: ProtokollSchluessel = FakeProtokollSchluessel(),
    hoechstBytes: Long = JsonlProtokollDatei.HOECHST_BYTES,
    hoechstZeilen: Int = DatenProtokoll.HOECHST_ZEILEN,
    vorUmbenennen: () -> Unit = {},
    val uhr: FakeUhr = FakeUhr(),
) {
    val datei = JsonlProtokollDatei(verzeichnis, hoechstBytes, vorUmbenennen)
    val protokoll = DatenProtokoll(datei, schluessel, uhr, hoechstZeilen)
    val start = DatenStart(protokoll, uhr)

    fun eintrag(text: String): Eintrag {
        uhr.wand += 1
        uhr.lauf += 1
        return Eintraege.text(Eintragstyp.BERICHT, uhr.wand, uhr.lauf, text)
    }

    fun schreiben(anzahl: Int) =
        repeat(anzahl) { protokoll.eintragen(eintrag("Zeile $it – äöü ß \"x\"")).getOrThrow() }

    /** Rohe Bytes ans Dateiende (simulierter Stromausfall), ohne Kopf. */
    fun roh(bytes: ByteArray) = FileOutputStream(datei.datei, true).use { it.write(bytes) }

    fun bytes(): ByteArray = datei.datei.readBytes()
}
