package de.ble1st.vigil.waechter

import android.os.SystemClock
import de.ble1st.vigil.kern.waechter.App
import de.ble1st.vigil.kern.waechter.Bytequelle
import de.ble1st.vigil.kern.waechter.Dexfehler
import de.ble1st.vigil.kern.waechter.Dexleser
import de.ble1st.vigil.kern.waechter.Scanergebnis
import de.ble1st.vigil.kern.waechter.Trackerliste
import de.ble1st.vigil.kern.waechter.Trackerscan
import de.ble1st.vigil.kern.waechter.Trackerscanner
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * **Tracker-Scan: die APK öffnen** (16.10.2026) – nur lesend. Die APK-Dateien einer App (`ApplicationInfo.sourceDir`
 * und `splitSourceDirs`, für Apps ohne Recht lesbar) werden als Zip geöffnet; jede `classes*.dex` geht als Strom an
 * den reinen [Dexleser] in `:kern` (nur Typtabelle, keine Dekompilierung), jeder Klassen-Deskriptor an
 * [Trackerliste.finden]. Kein Entpacken auf die Platte, kein Netz, keine neue Abhängigkeit (`java.util.zip`).
 *
 * Grenzen (fail-closed sichtbar, nie „keine Tracker“): **DEX-Gesamtgröße** über [maxDexBytes] ⇒
 * [Scanergebnis.ZuGross]; Zeitgrenze erreicht ⇒ [Scanergebnis.Zeitende]; keine APK, kein DEX, kaputtes Zip/DEX ⇒
 * [Scanergebnis.Unlesbar].
 *
 * **B-6 (Emulatortest Runde 2): DEX- statt APK-Größe.** Bis dahin zählte die Größe der APK-Dateien; die Play-Dienste
 * (240 MB, vor allem native Bibliotheken und Ressourcen) fielen deshalb als „zu groß“ heraus. Gelesen wird aber nur
 * die Typtabelle der `classes*.dex` (das Zip-Verzeichnis liegt am Dateiende und wird direkt angesprungen, Ressourcen,
 * `lib/` und `assets/` werden nie entpackt). Aufwand und Laufzeit hängen deshalb an der **entpackten DEX-Größe**
 * (`ZipEntry.size` aus dem Zentralverzeichnis, ohne Entpacken); der Speicher am Tabellenumfang, den [Dexleser]
 * selbst begrenzt. Die Grenze bleibt [Trackerscan.MAX_BYTES] (150 MB DEX), die Zeit hält das Budget
 * ([Trackerscan.EINZEL_MS]) ohnehin. Eine unbekannte Eintragsgröße (`-1`) zählt als „zu groß“ (fail-closed).
 *
 * @param maxDexBytes Obergrenze der entpackten DEX-Gesamtgröße (Tests verkleinern sie).
 * @param jetzt `elapsedRealtime` (Tests ersetzen die Uhr).
 */
class ApkTrackerScanner(
    private val maxDexBytes: Long = Trackerscan.MAX_BYTES,
    private val jetzt: () -> Long = SystemClock::elapsedRealtime,
) : Trackerscanner {
    override fun scannen(app: App, bisLaufMs: Long): Scanergebnis {
        val dateien = app.apks.map(::File)
        return when {
            dateien.isEmpty() -> Scanergebnis.Unlesbar("keine APK bekannt")
            dateien.any { !it.canRead() } -> Scanergebnis.Unlesbar("APK nicht lesbar")
            else -> runCatching {
                if (dexGroesse(dateien) > maxDexBytes) Scanergebnis.ZuGross else pruefen(dateien, bisLaufMs)
            }.getOrElse(::fehler)
        }
    }

    /** Entpackte Größe aller Wurzel-DEX (nur Zentralverzeichnis); unbekannte Größe ⇒ über der Grenze. */
    private fun dexGroesse(dateien: List<File>): Long = dateien.sumOf { f ->
        ZipFile(f).use { zip ->
            zip.entries().asSequence().filter { !it.isDirectory && DEX.matches(it.name) }
                .sumOf { e -> if (e.size < 0) maxDexBytes + 1 else minOf(e.size, maxDexBytes + 1) }
        }
    }

    private fun fehler(e: Throwable): Scanergebnis = when (e) {
        is Zeitende -> Scanergebnis.Zeitende
        is Dexfehler -> Scanergebnis.Unlesbar("DEX: ${e.grund}")
        is ZipException -> Scanergebnis.Unlesbar("Zip kaputt")
        is IOException -> Scanergebnis.Unlesbar("Lesefehler")
        else -> Scanergebnis.Unlesbar(e.javaClass.simpleName)
    }

    private fun pruefen(dateien: List<File>, bis: Long): Scanergebnis {
        val ids = sortedSetOf<String>()
        var dex = 0
        dateien.forEach { f -> dex += zipPruefen(f, bis, ids) }
        return if (dex == 0) Scanergebnis.Unlesbar("kein DEX in der APK") else Scanergebnis.Gefunden(ids)
    }

    /** Alle Wurzel-DEX einer APK; Zahl der gelesenen DEX-Dateien, Treffer nach [ids]. */
    private fun zipPruefen(f: File, bis: Long, ids: MutableSet<String>): Int = ZipFile(f).use { zip ->
        val eintraege = zip.entries().asSequence().filter { !it.isDirectory && DEX.matches(it.name) }.toList()
        eintraege.forEach { e ->
            zip.getInputStream(e).use { s ->
                Dexleser.typen(quelle(s, bis)) { d -> Trackerliste.finden(d)?.let { ids += it.id } }
            }
        }
        eintraege.size
    }

    /** Strom mit Zeitgrenze: jedes Nachfüllen (höchstens 64 KB) prüft die Frist. */
    private fun quelle(s: InputStream, bis: Long) = Bytequelle { ziel, von, anzahl ->
        if (jetzt() >= bis) throw Zeitende()
        s.read(ziel, von, anzahl)
    }

    /** Abbruch an der Zeitgrenze (läuft durch den Dexleser durch). */
    private class Zeitende : RuntimeException("Zeitgrenze")

    private companion object {
        /** `classes.dex`, `classes2.dex`, … im Wurzelverzeichnis der APK (dort lädt ART sie). */
        val DEX = Regex("""classes\d*\.dex""")
    }
}
