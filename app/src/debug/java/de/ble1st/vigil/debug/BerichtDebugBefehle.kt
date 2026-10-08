package de.ble1st.vigil.debug

import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.waechter.Schluesselstufe
import java.io.File

/**
 * **Nur Debug** (M6 Dl. 3) über den `ExportDebugReceiver` (`X`): Wochenbericht, Ausweg-Bewerter, Netzprotokoll.
 *
 * * `wochenbericht_jetzt [--ez melden true]` – Bericht jetzt (wie „Jetzt erstellen“); `melden` = wie der Wochenlauf
 *   (Benachrichtigung Kanal `bericht`, Zähler geleert).
 * * `ausweg_test [--ei codes 0] [--ez software true]` – der **echte** Bewerter-Lauf mit synthetisch angepassten Fakten
 *   (nur wegnehmen): Zustand, Mitteilung WARNUNG einmal je Verschlechterung, Lage-Zeile der Startseite bis zum nächsten
 *   echten Lauf (`ausweg_stand`, 6-h-Lauf, „Jetzt prüfen“).
 * * `ausweg_stand` – echter Lauf ohne Anpassung.
 * * `netzprotokoll_alt_einspeisen [--ei tage 8] [--ei anzahl 3]` – synthetische Einträge mit Zeitstempel vor n Tagen
 *   direkt in die Datei (am Bereinigen vorbei, nur Debug) – danach `netzprotokoll_bereinigen` belegt die Löschung.
 * * `netzprotokoll_bereinigen` – wie der Tageslauf.
 * * `netzprotokoll_stand` – an/aus, Zahl, Größe, ältester und neuester Eintrag.
 */
class BerichtDebugBefehle(private val app: Context, private val d: Dienste) {
    val befehle: Set<String> = setOf(
        "wochenbericht_jetzt", "ausweg_test", "ausweg_stand", "netzprotokoll_alt_einspeisen",
        "netzprotokoll_bereinigen", "netzprotokoll_stand",
    )

    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "wochenbericht_jetzt" -> {
                val melden = i.getBooleanExtra("melden", false)
                val b = d.bericht.erstellen(vonHand = !melden)
                Log.i(TAG, "wochenbericht_jetzt melden=$melden: ${b.kopfzeile} | ${b.kurzzeile}")
                b.abschnitte.forEach { a -> Log.i(TAG, "wochenbericht ${a.titel}: ${a.zeilen.joinToString(" / ")}") }
            }
            "ausweg_test" -> {
                val codes = if (i.hasExtra("codes")) i.getIntExtra("codes", 0) else null
                val software = i.getBooleanExtra("software", false)
                val b = d.auswege.pruefen { f ->
                    f.copy(
                        fakten = f.fakten?.let { x -> codes?.let { x.copy(codesUebrig = it) } ?: x },
                        schluesselstufe = if (software) Schluesselstufe.SOFTWARE else f.schluesselstufe,
                    )
                }
                Log.i(TAG, "ausweg_test codes=$codes software=$software: ${b.text} je=${b.je} lage=${b.lagezeile}")
            }
            "ausweg_stand" -> d.auswege.pruefen().let { b ->
                val f = d.auswege.fakten().copy(fakten = null)
                Log.i(TAG, "ausweg_stand: ${b.text} je=${b.je} lage=${b.lagezeile} fakten=$f")
            }
            "netzprotokoll_alt_einspeisen" ->
                einspeisen(i.getIntExtra("tage", ALT_TAGE), i.getIntExtra("anzahl", ALT_ANZAHL))
            "netzprotokoll_bereinigen" -> Log.i(TAG, "netzprotokoll_bereinigen: ${d.netz.bereinigen()}")
            "netzprotokoll_stand" -> {
                val l = d.netz.lage()
                val alle = d.daten.netzprotokoll.eintraege()
                // M6-Gesamttest Befund 7: Ereignisse (Summe der Faltungen) vs. gespeicherte Zeilen klar benannt;
                // ältester/neuester als Minimum/Maximum der Zeitstempel (nicht die Dateireihenfolge).
                Log.i(TAG, "netzprotokoll_stand an=${l.an} ereignisse=${l.eintraege} zeilen=${l.zeilen} " +
                    "bytes=${l.bytes} aeltester=${alle.minOfOrNull { it.t }} neuester=${alle.maxOfOrNull { it.t }} " +
                    "jetzt=${d.uhr.wandMs()} aufbewahrungTage=${l.aufbewahrungTage}")
            }
        }
    }

    private fun einspeisen(tage: Int, anzahl: Int) {
        val datei = File(app.filesDir, "waechter/netzprotokoll.jsonl")
        datei.parentFile?.mkdirs()
        val t = d.uhr.wandMs() - tage * TAG_MS
        val zeilen = (1..anzahl.coerceIn(1, MAX)).joinToString("") { n ->
            "{\"t\":${t + n},\"paket\":\"de.ble1st.vigil.debugtest\",\"art\":\"dns\",\"ziel\":\"alt-$n.example\"}\n"
        }
        datei.appendText(zeilen)
        Log.i(TAG, "netzprotokoll_alt_einspeisen: $anzahl Einträge vor $tage Tagen angehängt (am Bereinigen vorbei)")
    }

    private companion object {
        const val TAG = "VigilDebug"
        const val ALT_TAGE = 8
        const val ALT_ANZAHL = 3
        const val MAX = 100
        const val TAG_MS = 24L * 60 * 60 * 1000
    }
}
