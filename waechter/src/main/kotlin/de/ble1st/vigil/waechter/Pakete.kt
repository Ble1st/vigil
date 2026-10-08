package de.ble1st.vigil.waechter

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import de.ble1st.vigil.kern.waechter.Element

/**
 * Paketlage für die Leser (nur lesend, Plan §2.2 `:waechter`): System-App? Anzeigename? Dritt-App? Ein unbekanntes
 * Paket gilt nie still als System-App (Warden `AccessWatch.isSystemApp`).
 *
 * @param freigegeben Pakete, die der Nutzer ausdrücklich zugelassen hat (Eingabe-Freigabe, `Einstellwerte`) – sie
 *   zählen nicht als „fremd“ (Warden `TrustedApps`/`EingabeFreigabe`).
 */
class Paketlage(context: Context, private val freigegeben: () -> Set<String> = { emptySet() }) {
    private val app: Context = context.applicationContext
    private val pm: PackageManager get() = app.packageManager
    val eigenesPaket: String get() = app.packageName

    fun system(paket: String): Boolean = runCatching {
        val flags = pm.getApplicationInfo(paket, PackageManager.ApplicationInfoFlags.of(0)).flags
        flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    }.getOrDefault(false)

    /** App-Label; unbekannt ⇒ der Paketname (ehrlicher als nichts). */
    fun name(paket: String): String = runCatching {
        pm.getApplicationInfo(paket, PackageManager.ApplicationInfoFlags.of(0)).loadLabel(pm).toString()
    }.getOrDefault(paket)

    /** Ein Lauf liest die Freigaben einmal: Prüfer für „Dritt-App“. */
    fun fremdPruefer(): (String) -> Boolean {
        val frei = runCatching(freigegeben).getOrDefault(emptySet())
        return { paket -> paket != eigenesPaket && paket !in frei && !system(paket) }
    }

    /** Element eines Pakets (Schlüssel = [schluessel], Standard: das Paket). */
    fun element(paket: String, fremd: (String) -> Boolean, schluessel: String = paket): Element =
        Element(schluessel, name(paket), paket, fremd(paket))
}

/**
 * Settings-Werte der Form `pkg/cls:pkg/.Cls` (Bedienungshilfen, Benachrichtigungszugriff) zerlegen; Kurzformen und
 * leere Abschnitte werden toleriert, ein Eintrag ohne `/` gilt als Paketname (Warden `parseListenerPackages`).
 */
object Komponenten {
    /** Paket → normierte Komponente (`pkg/voller.Klassenname`, sonst der Eintrag selbst), in Reihenfolge. */
    fun zerlegen(roh: String?): List<Pair<String, String>> = roh.orEmpty().split(':')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { eintrag ->
            val paket = eintrag.substringBefore('/').trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val voll = ComponentName.unflattenFromString(eintrag)?.flattenToString() ?: eintrag
            paket to voll
        }
        .distinctBy { it.second }
}
