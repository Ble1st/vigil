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

    /**
     * B-5 (Emulatortest Runde 2): Pakete hinter einem **Namen mit gemeinsamer UID**. Das Netzprotokoll nennt bei Apps
     * mit `sharedUserId` statt eines Pakets den UID-Namen (`com.google.uid.shared:10144`,
     * `PackageManager.getNameForUid`).
     * Liefert die Pakete dieser UID sortiert (`getPackagesForUid`); `null` = kein solcher Name oder nicht auflösbar
     * (dann bleibt die Anzeige beim Namen – ehrlicher als eine geratene App).
     */
    fun uidPakete(name: String): List<String>? {
        val uid = GemeinsameUid.uid(name) ?: return null
        return runCatching { pm.getPackagesForUid(uid)?.filter { it.isNotBlank() }?.sorted() }
            .getOrNull()?.takeIf { it.isNotEmpty() }
    }

    /**
     * N-4 (Emulatortest Runde 3): [pakete] einer gemeinsamen UID in Anzeigereihenfolge – das vertretende Paket
     * ([GemeinsameUid.anzeigePaket], Startsymbol über den Package Manager) zuerst, danach die übrigen sortiert.
     */
    fun anzeigeReihenfolge(name: String, pakete: List<String>): List<String> {
        val erstes = GemeinsameUid.anzeigePaket(name, pakete) { p ->
            runCatching { pm.getLaunchIntentForPackage(p) != null }.getOrDefault(false)
        } ?: return pakete.sorted()
        return listOf(erstes) + (pakete.sorted() - erstes)
    }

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

/**
 * Namen mit gemeinsamer UID erkennen: `<sharedUserId>:<uid>` (so bildet Android `getNameForUid` für eine geteilte
 * UID). Ein normaler Paketname enthält nie `:`.
 */
object GemeinsameUid {
    private val FORM = Regex("""^[A-Za-z0-9_.]+:(\d{1,10})$""")

    /** Namensteile, die kein Paket auszeichnen (`android.uid.…`, `com.google.uid.shared`). */
    private val ALLGEMEIN = setOf("android", "com", "org", "net", "uid", "shared", "google")

    /** Die UID aus [name]; `null` = kein Name mit gemeinsamer UID. */
    fun uid(name: String): Int? = FORM.matchEntire(name)?.groupValues?.get(1)?.toIntOrNull()

    /**
     * N-4 (Emulatortest Runde 3): das Paket, dessen Name eine Zeile mit gemeinsamer UID vertritt. Das alphabetisch
     * erste Paket war irreführend (`android.uid.networkstack:1073` ⇒ „Cell Broadcast Service“, der Verkehr stammt vom
     * Netzstack). Reihenfolge: 1. ein Paket, dessen Namensteil ein kennzeichnendes Wort der sharedUserId enthält
     * (`networkstack` ⇒ `com.android.networkstack`), 2. sonst eines mit Startsymbol ([startbar]), 3. sonst das
     * alphabetisch erste; bei Gleichstand immer das alphabetisch erste. `null` nur ohne Pakete.
     */
    fun anzeigePaket(name: String, pakete: List<String>, startbar: (String) -> Boolean = { false }): String? {
        val sortiert = pakete.filter { it.isNotBlank() }.sorted()
        if (sortiert.isEmpty()) return null
        val woerter = name.substringBefore(':').split('.').filter { it.isNotBlank() && it !in ALLGEMEIN }
        return sortiert.firstOrNull { p -> p.split('.').any { teil -> woerter.any { w -> teil.contains(w) } } }
            ?: sortiert.firstOrNull { p -> runCatching { startbar(p) }.getOrDefault(false) }
            ?: sortiert.first()
    }
}
