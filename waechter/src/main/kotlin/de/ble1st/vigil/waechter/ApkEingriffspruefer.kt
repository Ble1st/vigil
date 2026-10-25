package de.ble1st.vigil.waechter

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import de.ble1st.vigil.kern.waechter.App
import de.ble1st.vigil.kern.waechter.Eingriffsbefund
import de.ble1st.vigil.kern.waechter.Eingriffserkennung
import de.ble1st.vigil.kern.waechter.Eingriffsprobe
import de.ble1st.vigil.kern.waechter.Eingriffspruefer
import de.ble1st.vigil.kern.waechter.Systembau
import de.ble1st.vigil.kern.waechter.WaechterLeser
import java.io.File
import java.io.IOException
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * **F-Eingriffswerkzeuge (1.1.0): Manifest und APK einer App prüfen** – nur lesend, nur **Namen**:
 *
 * * die Schlüssel der Manifest-Metadaten (`ApplicationInfo.metaData`, `GET_META_DATA`; die Werte werden nie gelesen) –
 *   `xposedmodule`, `xposedminversion`, `xposeddescription`;
 * * die Einträge des **Zip-Zentralverzeichnisses** der Basis- und Split-APKs (`sourceDir`, `splitSourceDirs` – für
 *   jede App lesbar, dieselben Dateien wie beim Tracker-Scan): `lib/<abi>/libfrida-gadget*.so`, `assets/xposed_init`,
 *   `META-INF/xposed/`, `assets/lspatch/`. Native Bibliotheken liegen bei Play-Apps in den Konfigurations-Splits
 *   (`split_config.arm64_v8a.apk`) – deshalb alle APKs.
 *
 * Kein Entpacken, kein Inhalt, keine Datei außerhalb der APKs (keine `su`-Probe im System: auf `userdebug`-Bauten
 * erzeugte ein `stat` auf `su_exec` SELinux-Ablehnungen im Logcat, und ein getarntes Root verbirgt die Datei ohnehin),
 * kein Netz. **Warum ein eigener Durchlauf statt des Tracker-Scans:** der Tracker-Scan liest den **Inhalt** der DEX
 * (teuer, 10-s-Budget, Inventur über Minuten, überspringt Apps mit über 150 MB DEX und solche mit kaputtem DEX); hier
 * genügt das Zentralverzeichnis (Millisekunden je APK, das Zip-Format legt es ans Dateiende). Eine Kopplung an den
 * Tracker-Zwischenspeicher hätte GEFAHR-Befunde hinter dessen Rückstand warten lassen und nach dem Update auf 1.1.0
 * für alle schon gescannten Apps gefehlt (deren Merkmal gilt bis zum nächsten App-Update).
 *
 * Fail-closed sichtbar: Paket weg, keine APK, nicht lesbar oder kaputtes Zip ⇒ [Eingriffsprobe.Unlesbar] („nicht
 * prüfbar“), nie „unauffällig“.
 *
 * @param metadaten Schlüssel der Manifest-Metadaten eines Pakets; `null` = nicht lesbar (Tests ersetzen ihn).
 */
class ApkEingriffspruefer(
    context: Context,
    private val metadaten: (String) -> Set<String>? = metadatenLeser(context.applicationContext),
) : Eingriffspruefer {
    override fun pruefen(app: App): Eingriffsprobe {
        val meta = runCatching { metadaten(app.paket) }.getOrNull() ?: return Eingriffsprobe.Unlesbar("Manifest")
        val dateien = app.apks.map(::File)
        return when {
            dateien.isEmpty() -> Eingriffsprobe.Unlesbar("keine APK bekannt")
            dateien.any { !it.canRead() } -> Eingriffsprobe.Unlesbar("APK nicht lesbar")
            else -> runCatching {
                val treffer = sortedMapOf<Eingriffsbefund, String>()
                dateien.forEach { f ->
                    eintraege(f).forEach { (b, beleg) -> treffer.merge(b, beleg) { x, y -> minOf(x, y) } }
                }
                Eingriffsprobe.Gelesen(treffer + Eingriffserkennung.ausMetadaten(meta))
            }.getOrElse(::fehler)
        }
    }

    /** Befunde der Einträge einer APK (nur das Zentralverzeichnis, je Befund der kleinste Name als Beleg). */
    private fun eintraege(f: File): Map<Eingriffsbefund, String> = ZipFile(f).use { zip ->
        Eingriffserkennung.ausEintraegen(zip.entries().asSequence().filter { !it.isDirectory }.map { it.name })
    }

    private fun fehler(e: Throwable): Eingriffsprobe = when (e) {
        is ZipException -> Eingriffsprobe.Unlesbar("Zip kaputt")
        is IOException -> Eingriffsprobe.Unlesbar("Lesefehler")
        else -> Eingriffsprobe.Unlesbar(e.javaClass.simpleName)
    }

    companion object {
        /** Schlüssel von `ApplicationInfo.metaData` (auch pausierter Apps); unbekanntes Paket ⇒ `null`. */
        fun metadatenLeser(app: Context): (String) -> Set<String>? = { paket ->
            runCatching {
                val flags = (PackageManager.GET_META_DATA or PackageManager.MATCH_UNINSTALLED_PACKAGES).toLong()
                val info = app.packageManager.getApplicationInfo(paket, PackageManager.ApplicationInfoFlags.of(flags))
                info.metaData?.keySet().orEmpty().toSortedSet()
            }.getOrNull()
        }
    }
}

/**
 * **F-Eingriffswerkzeuge (1.1.0): Systembau** – `Build.TAGS` (`ro.build.tags`) und `Build.TYPE` (`ro.build.type`),
 * öffentliche Felder ohne Recht und ohne Systemaufruf.
 */
class SystembauLeser : WaechterLeser<Systembau> {
    override fun lesen(): Systembau = Systembau(Build.TAGS, Build.TYPE)
}
