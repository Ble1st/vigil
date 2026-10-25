package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET

// ---------------------------------------------------------------------------------------------------------------
// F-Eingriffswerkzeuge (1.1.0): Werkzeuge, die ein Android-System nach dem Start verändern (Root, Hooking)
// ---------------------------------------------------------------------------------------------------------------

/**
 * **F-Eingriffswerkzeuge (1.1.0): Befunde.** [kurz] steht im gespeicherten Merkmal (nie ändern), [text] in der Meldung
 * und im Entprell-Schlüssel (`befund`), [titel] als Stichwort im Wächter-Detail. App-Befunde ([app]) sind GEFAHR, die
 * Anzeichen im Systembau WARNUNG.
 *
 * @property ausApk der Befund kommt aus Manifest-Metadaten oder dem Zip-Verzeichnis der APK (braucht den
 *   [Eingriffspruefer]), nicht aus dem Paketnamen.
 */
enum class Eingriffsbefund(
    val kurz: String,
    val stufe: Meldestufe,
    val text: String,
    val titel: String,
    val ausApk: Boolean = false,
) {
    ROOT_VERWALTUNG(
        "R", Meldestufe.GEFAHR, "ist eine Root-Verwaltung (Magisk, KernelSU, APatch o. Ä.)", "Root-Verwaltung",
    ),
    HOOK_VERWALTUNG(
        "H", Meldestufe.GEFAHR, "ist die Verwaltung eines Hooking-Rahmens (LSPosed, Xposed o. Ä.)",
        "Hooking-Verwaltung",
    ),
    XPOSED_MODUL(
        "X", Meldestufe.GEFAHR, "ist ein Xposed-/LSPosed-Modul und kann in andere Apps eingreifen", "Xposed-Modul",
        ausApk = true,
    ),
    FRIDA_GADGET(
        "F", Meldestufe.GEFAHR, "enthält das Frida-Gadget (Werkzeug für Eingriffe zur Laufzeit)", "Frida-Gadget",
        ausApk = true,
    ),
    LSPATCH(
        "P", Meldestufe.GEFAHR, "ist mit LSPatch verändert (eingebetteter Hooking-Rahmen)", "LSPatch-Umbau",
        ausApk = true,
    ),
    TEST_KEYS(
        "T", Meldestufe.WARNUNG, "Das System ist mit Test- oder Entwicklerschlüsseln signiert (test-keys/dev-keys)",
        "Test-Schlüssel",
    ),
    ENTWICKLERBAU(
        "E", Meldestufe.WARNUNG, "Das System ist ein Entwicklerbau (userdebug/eng) – dort ist Root über adb möglich",
        "Entwicklerbau",
    ),
    ;

    /** Befund an einer App (GEFAHR, `EINGRIFFSWERKZEUG`) – sonst ein Anzeichen im Systembau (`EINGRIFF_INDIZ`). */
    val app: Boolean get() = this != TEST_KEYS && this != ENTWICKLERBAU

    companion object {
        fun zu(kurz: String): Eingriffsbefund? = entries.firstOrNull { it.kurz == kurz }
    }
}

/** Ein bekanntes Werkzeug der festen [Werkzeugliste]. */
data class Werkzeug(val paket: String, val name: String, val befund: Eingriffsbefund)

/**
 * **Die feste Liste bekannter Root- und Hooking-Verwaltungen** (Paketnamen). Fest im Code wie die Positivliste der
 * Installer-Herkunft: jede Erweiterung zur Laufzeit (Import, Einstellung) wäre ein Hebel für genau den Angreifer, den
 * der Wächter finden soll (E-7: kein Import). Quelle je Eintrag ist der `applicationId`/`namespace` im
 * Manager-Quelltext des Projekts (Stand 25.10.2026):
 *
 * | Paket | Werkzeug | Quelle / Begründung |
 * |---|---|---|
 * | `com.topjohnwu.magisk` | Magisk | github.com/topjohnwu/Magisk, `app/apk` – verbreitetstes systemloses Root |
 * | `io.github.vvb2060.magisk` | Magisk Alpha | Fork von vvb2060 (eigene `applicationId`) |
 * | `io.github.huskydg.magisk` | Kitsune Mask (Magisk Delta) | Fork von HuskyDG (eigene `applicationId`) |
 * | `me.weishu.kernelsu` | KernelSU | github.com/tiann/KernelSU, `manager/app/build.gradle.kts` – Root im Kernel |
 * | `com.rifsxd.ksunext` | KernelSU Next | github.com/KernelSU-Next/KernelSU-Next, `namespace` des Managers |
 * | `com.sukisu.ultra` | SukiSU Ultra | github.com/SukiSU-Ultra/SukiSU-Ultra, Vorgabe `defaultManagerPackageName` |
 * | `me.bmax.apatch` | APatch | github.com/bmax121/APatch – Root über einen Kernel-Patch (KernelPatch) |
 * | `eu.chainfire.supersu` | SuperSU | Chainfire (Altbestand, Android ≤ 7) – klassisches `su` |
 * | `com.koushikdutta.superuser` | Superuser (Koush) | CyanogenMod-Zeit, Altbestand |
 * | `com.noshufou.android.su` | Superuser (ChainsDD) | erster verbreiteter `su`-Manager, Altbestand |
 * | `com.kingroot.kinguser` | KingRoot | Ein-Klick-Root über Exploits – von Dritten, Verhalten intransparent |
 * | `org.lsposed.manager` | LSPosed | github.com/LSPosed/LSPosed – unter Zygisk meist ohne eigene App („parasitär“) |
 * | `org.meowcat.edxposed.manager` | EdXposed | Vorgänger von LSPosed (Riru) |
 * | `de.robv.android.xposed.installer` | Xposed Installer | rovo89, das ursprüngliche Xposed |
 * | `org.lsposed.lspatch` | LSPatch | github.com/LSPosed/LSPatch – baut Apps um und bettet Xposed ohne Root ein |
 * | `io.va.exposed` | VirtualXposed | virtuelle Umgebung mit Xposed ohne Root |
 * | `me.weishu.exp` | TaiChi (太极) | Xposed-artiger Rahmen ohne Root (weishu) |
 *
 * Frida hat keine App (`frida-server` ist eine Binärdatei, das Gadget steckt in fremden APKs – [Eingriffserkennung]).
 * Ein **versteckter** Magisk-Manager (zufälliger Paketname, frei gewählter Name, beim Verstecken zufällige Signatur;
 * die Komponenten-Klassennamen wechseln je Magisk-Bau) hat kein robustes Merkmal – bewusst keine Heuristik über
 * Name oder Größe (falsche Alarme gegen jede kleine App), sondern eine benannte Grenze.
 */
object Werkzeugliste {
    val ALLE: List<Werkzeug> = listOf(
        Werkzeug("com.topjohnwu.magisk", "Magisk", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("io.github.vvb2060.magisk", "Magisk Alpha", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("io.github.huskydg.magisk", "Kitsune Mask", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("me.weishu.kernelsu", "KernelSU", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("com.rifsxd.ksunext", "KernelSU Next", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("com.sukisu.ultra", "SukiSU Ultra", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("me.bmax.apatch", "APatch", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("eu.chainfire.supersu", "SuperSU", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("com.koushikdutta.superuser", "Superuser", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("com.noshufou.android.su", "Superuser", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("com.kingroot.kinguser", "KingRoot", Eingriffsbefund.ROOT_VERWALTUNG),
        Werkzeug("org.lsposed.manager", "LSPosed", Eingriffsbefund.HOOK_VERWALTUNG),
        Werkzeug("org.meowcat.edxposed.manager", "EdXposed", Eingriffsbefund.HOOK_VERWALTUNG),
        Werkzeug("de.robv.android.xposed.installer", "Xposed Installer", Eingriffsbefund.HOOK_VERWALTUNG),
        Werkzeug("org.lsposed.lspatch", "LSPatch", Eingriffsbefund.HOOK_VERWALTUNG),
        Werkzeug("io.va.exposed", "VirtualXposed", Eingriffsbefund.HOOK_VERWALTUNG),
        Werkzeug("me.weishu.exp", "TaiChi", Eingriffsbefund.HOOK_VERWALTUNG),
    )

    private val je: Map<String, Werkzeug> = ALLE.associateBy { it.paket }

    fun zu(paket: String): Werkzeug? = je[paket]
}

/** Systembau (`Build.TAGS`, `Build.TYPE`), wie der Leser in `:waechter` ihn liest; `null` = nicht lesbar. */
data class Systembau(val tags: String?, val typ: String?)

/**
 * **Erkennung rein** (getestet in `EingriffWaechterTest`): was an Manifest-Metadaten, Zip-Einträgen und Systembau ein
 * Befund ist – mit dem **Beleg** (Klartext für das Detail der Meldung, nie ein Inhalt der Datei). Gelesen wird nur
 * der Name eines Eintrags bzw. Schlüssels:
 *
 * * **Xposed-Modul (alte API):** `<meta-data>` `xposedmodule`, `xposedminversion` oder `xposeddescription` im
 *   Manifest (rovo89 Xposed-API, auch EdXposed/LSPosed), dazu der Einstieg `assets/xposed_init`;
 * * **Xposed-Modul (libxposed-API, LSPosed seit 1.9):** Einträge unter `META-INF/xposed/` (`java_init.list`,
 *   `module.prop`, `scope.list`);
 * * **Frida-Gadget:** `lib/<abi>/libfrida-gadget*.so` (auch `libfrida-gadget.config.so`) – der Name, unter dem Frida
 *   und Objection (`objection patchapk`) es einbetten; ein umbenanntes Gadget bleibt unerkannt (Grenze);
 * * **LSPatch:** `assets/lspatch/` (LSPatch `Constants`: `config.json`, `loader.dex`, `origin.apk`, `modules/`);
 * * **Systembau:** `test-keys`/`dev-keys` in `ro.build.tags`, `userdebug`/`eng` als `ro.build.type`.
 */
object Eingriffserkennung {
    /** Manifest-Metadaten der Xposed-API (nur die Schlüssel werden gelesen, nie die Werte). */
    val XPOSED_METADATEN: Set<String> = setOf("xposedmodule", "xposedminversion", "xposeddescription")

    private val FRIDA = Regex("""lib/[^/]+/libfrida-gadget[^/]*\.so""")
    private const val XPOSED_INIT = "assets/xposed_init"
    private const val LIBXPOSED = "META-INF/xposed/"
    private const val LSPATCH = "assets/lspatch/"
    private val TEST_SCHLUESSEL = setOf("test-keys", "dev-keys")
    private val ENTWICKLER_TYPEN = setOf("userdebug", "eng")

    /** Befunde aus Manifest-Metadaten-Schlüsseln (erster passender Schlüssel als Beleg). */
    fun ausMetadaten(schluessel: Collection<String>): Map<Eingriffsbefund, String> =
        schluessel.sorted().firstOrNull { it in XPOSED_METADATEN }
            ?.let { mapOf(Eingriffsbefund.XPOSED_MODUL to "Manifest-Eintrag $it") }.orEmpty()

    /** Befund eines Zip-Eintrags (Name), `null` = unauffällig. */
    fun ausEintrag(name: String): Pair<Eingriffsbefund, String>? = when {
        FRIDA.matches(name) -> Eingriffsbefund.FRIDA_GADGET to "APK-Eintrag $name"
        name == XPOSED_INIT || name.startsWith(LIBXPOSED) -> Eingriffsbefund.XPOSED_MODUL to "APK-Eintrag $name"
        name.startsWith(LSPATCH) -> Eingriffsbefund.LSPATCH to "APK-Eintrag $name"
        else -> null
    }

    /** Befunde aller Einträge; je Befund der erste Beleg (in Namensfolge – stabil über Läufe). */
    fun ausEintraegen(namen: Sequence<String>): Map<Eingriffsbefund, String> {
        val je = sortedMapOf<Eingriffsbefund, String>()
        namen.mapNotNull(::ausEintrag).forEach { (b, beleg) -> je.merge(b, beleg) { a, n -> minOf(a, n) } }
        return je
    }

    /** Anzeichen im Systembau; nicht lesbar ⇒ keins. */
    fun ausSystembau(s: Systembau): Map<Eingriffsbefund, String> = buildMap {
        val tags = s.tags.orEmpty().split(',').map { it.trim() }
        if (tags.any { it in TEST_SCHLUESSEL }) {
            put(Eingriffsbefund.TEST_KEYS, "Systemeigenschaft ro.build.tags = ${s.tags}")
        }
        if (s.typ in ENTWICKLER_TYPEN) {
            put(Eingriffsbefund.ENTWICKLERBAU, "Systemeigenschaft ro.build.type = ${s.typ}")
        }
    }

    /** Beleg eines Paketnamens aus der [Werkzeugliste]. */
    fun ausPaket(paket: String): Map<Eingriffsbefund, String> =
        Werkzeugliste.zu(paket)?.let { mapOf(it.befund to "bekannter Paketname (${it.name})") }.orEmpty()
}

/** Ergebnis des [Eingriffspruefer]s für eine App. */
sealed interface Eingriffsprobe {
    /** Gelesen: Befunde aus Manifest und APK mit Beleg (leer = unauffällig). */
    data class Gelesen(val befunde: Map<Eingriffsbefund, String>) : Eingriffsprobe

    /** APK oder Manifest nicht lesbar ([grund] ohne Pfad) – sichtbar „nicht prüfbar“, nie „unauffällig“. */
    data class Unlesbar(val grund: String) : Eingriffsprobe
}

/**
 * Port: Manifest-Metadaten (`PackageManager`, `GET_META_DATA`) und das **Zip-Verzeichnis** der APKs einer App lesen
 * (`:waechter/ApkEingriffspruefer`) – nur Namen, kein Entpacken, kein Inhalt.
 */
fun interface Eingriffspruefer {
    fun pruefen(app: App): Eingriffsprobe
}

/** Stand einer App im Merkmal. */
enum class Eingriffsstatus(val kurz: String) {
    /** Geprüft (Manifest und APK) – gilt bis zum nächsten Update ([Eingriffsmerkmal.schluessel]). */
    GEPRUEFT("O"),

    /** Noch nicht geprüft (Zeitbudget des Laufs erschöpft) – ein Fortsetzungslauf folgt. */
    AUSSTEHEND("A"),

    /** Nicht lesbar – jeder Lauf versucht es erneut. */
    UNLESBAR("F"),
}

/**
 * Gespeichertes Merkmal je App bzw. für den Systembau ([EingriffWaechter.SYSTEM]) in `Grundlinie.namen`:
 * `k=<Schlüssel>|s=<Status>|b=<Befunde>|m=<bekannt>|v=<vertraut>|t=<Bindung>|i=<0/1>`.
 *
 * @property schluessel `lastUpdateTime:Signaturdigest` ([Trackerscan.schluessel]) – ändert sich bei jedem Update;
 *   dann wird neu geprüft.
 * @property befunde alle Befunde jetzt (Paketname + Prüfung).
 * @property bekannt offene Befunde, die schon gemeldet sind – oder bei der ersten Grundlinie still übernommen (TOFU);
 *   immer Teilmenge der offenen Befunde (ein vertrauter Befund ist nie „bekannt“: verfällt das Vertrauen, meldet er).
 * @property vertraut vom Nutzer mit PIN vertraute Befunde; gilt nur, solange [bindung] zur App passt.
 * @property bindung Signaturdigest (16 Hex) beim Vertrauen; ein anderes Signaturzertifikat hebt das Vertrauen auf.
 * @property inventur die App gehört zur ersten Grundlinie und ist noch nicht fertig geprüft: was ihre Prüfung findet,
 *   geht still in die Grundlinie (kein Ereignis).
 */
data class Eingriffsmerkmal(
    val schluessel: String,
    val status: Eingriffsstatus,
    val befunde: Set<Eingriffsbefund> = emptySet(),
    val bekannt: Set<Eingriffsbefund> = emptySet(),
    val vertraut: Set<Eingriffsbefund> = emptySet(),
    val bindung: String? = null,
    val inventur: Boolean = false,
) {
    /** Offene (nicht vertraute) Befunde. */
    val offen: Set<Eingriffsbefund> get() = befunde - vertraut

    val text: String
        get() = listOf(
            "k=$schluessel",
            "s=${status.kurz}",
            "b=" + kuerzel(befunde),
            "m=" + kuerzel(bekannt),
            "v=" + kuerzel(vertraut),
            "t=" + bindung.orEmpty(),
            "i=" + if (inventur) "1" else "0",
        ).joinToString("|")

    companion object {
        private fun kuerzel(s: Set<Eingriffsbefund>) = s.sorted().joinToString(",") { it.kurz }

        private fun befunde(t: String?): Set<Eingriffsbefund> = t.orEmpty().split(',').filter { it.isNotEmpty() }
            .mapTo(sortedSetOf()) { requireNotNull(Eingriffsbefund.zu(it)) }

        /** `null` = kein gültiges Merkmal (der Wächter behandelt die App dann wie beim ersten Sehen). */
        fun lesen(text: String): Eingriffsmerkmal? = runCatching {
            val t = text.split('|').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            Eingriffsmerkmal(
                schluessel = requireNotNull(t["k"]),
                status = Eingriffsstatus.entries.single { it.kurz == t["s"] },
                befunde = befunde(t["b"]),
                bekannt = befunde(t["m"]),
                vertraut = befunde(t["v"]),
                bindung = t["t"]?.ifEmpty { null },
                inventur = t["i"] == "1",
            )
        }.getOrNull()
    }
}

/** Zahlen der Grundlinie (Zustand, Detailseite, Wochenbericht). */
data class Eingriffsbilanz(
    val apps: Int,
    val offen: Map<String, Set<Eingriffsbefund>>,
    val vertraut: Map<String, Set<Eingriffsbefund>>,
    val ausstehend: Int,
    val unlesbar: Int,
) {
    /** Offene Befunde an Apps (GEFAHR) – ohne den Systembau. */
    val offeneApps: Int get() = offen.keys.count { it != EingriffWaechter.SYSTEM }

    /** Offene Anzeichen im Systembau (WARNUNG). */
    val offenesSystem: Boolean get() = EingriffWaechter.SYSTEM in offen

    companion object {
        fun aus(g: Grundlinie): Eingriffsbilanz {
            val m = g.namen.mapNotNull { (k, t) -> Eingriffsmerkmal.lesen(t)?.let { k to it } }.toMap()
            val apps = m.filterKeys { it != EingriffWaechter.SYSTEM }
            return Eingriffsbilanz(
                apps = apps.size,
                offen = m.mapValues { it.value.offen }.filterValues { it.isNotEmpty() }.toSortedMap(),
                vertraut = m.mapValues { it.value.vertraut }.filterValues { it.isNotEmpty() }.toSortedMap(),
                ausstehend = apps.values.count { it.status == Eingriffsstatus.AUSSTEHEND },
                unlesbar = apps.values.count { it.status == Eingriffsstatus.UNLESBAR },
            )
        }
    }
}

/** Ergebnis eines Schritts für eine App bzw. den Systembau: neues Merkmal und die jetzt zu meldenden Befunde. */
data class Eingriffsschritt(val merkmal: Eingriffsmerkmal, val zuMelden: Map<Eingriffsbefund, String>)

/**
 * **Bewertung rein** (Eigenschaften in `EingriffWaechterTest`): aus dem alten Merkmal, den Befunden jetzt (mit Beleg),
 * dem Prüfstand und der Bindung das neue Merkmal und die zu meldenden Befunde.
 *
 * * **TOFU:** in der ersten Grundlinie ([still]) und für Apps der Inventur ([Eingriffsmerkmal.inventur]) gehen offene
 *   Befunde still nach `bekannt` – ein Update der App beendet die Inventur (danach meldet sie);
 * * gemeldet wird je offenem Befund **einmal** (`bekannt`); fällt ein Befund weg, verlässt er `bekannt` (ein erneutes
 *   Auftauchen meldet wieder);
 * * **Vertrauen** gilt nur bei gleicher Bindung (Signatur) und nur für die vertrauten Befunde – ein neuer Befund oder
 *   eine andere Signatur meldet.
 */
object EingriffBewerter {
    @Suppress("LongParameterList") // ein Schritt: alles Werte, keine Ports
    fun schritt(
        alt: Eingriffsmerkmal?,
        schluessel: String,
        status: Eingriffsstatus,
        befunde: Map<Eingriffsbefund, String>,
        bindung: String,
        still: Boolean,
    ): Eingriffsschritt {
        val inventur = still || (alt?.inventur == true && alt.schluessel == schluessel)
        val vertraut = if (alt?.bindung == bindung) alt.vertraut intersect befunde.keys else emptySet()
        val offen = befunde.keys - vertraut
        val vorher = alt?.bekannt.orEmpty()
        val zuMelden = if (inventur) emptySet() else offen - vorher
        val bekannt = (vorher + offen.takeIf { inventur }.orEmpty() + zuMelden) intersect offen
        val m = Eingriffsmerkmal(
            schluessel = schluessel,
            status = status,
            befunde = befunde.keys.toSortedSet(),
            bekannt = bekannt.toSortedSet(),
            vertraut = vertraut.toSortedSet(),
            bindung = bindung.takeIf { vertraut.isNotEmpty() },
            inventur = inventur && status != Eingriffsstatus.GEPRUEFT,
        )
        return Eingriffsschritt(m, befunde.filterKeys { it in zuMelden }.toSortedMap())
    }

    /** „Vertrauen“: alle Befunde jetzt gelten als vertraut (Bindung = Signatur jetzt), nichts mehr offen. */
    fun vertrauen(m: Eingriffsmerkmal, bindung: String): Eingriffsmerkmal =
        m.copy(vertraut = m.befunde, bekannt = emptySet(), bindung = bindung.takeIf { m.befunde.isNotEmpty() })
}

/**
 * **F-Eingriffswerkzeuge (1.1.0): Wächter „Eingriffswerkzeuge“** (`Waechter.EINGRIFFSWERKZEUGE`, Ereignisarten
 * `EINGRIFFSWERKZEUG` GEFAHR und `EINGRIFF_INDIZ` WARNUNG). Die Boot-Integrität prüft die **Startkette**; dieser
 * Wächter sucht die Werkzeuge, mit denen ein System **nach** dem Start verändert wird – nur aus Daten, die jede App
 * lesen darf, ohne Netz, ohne Root-Befehl, ohne Dateiproben im System:
 *
 * * **Paketname** jeder App (auch System-Apps) gegen die [Werkzeugliste] – Root-/Hooking-Verwaltungen;
 * * **Manifest-Metadaten und Zip-Verzeichnis** jeder Nutzer-App ([pruefer], nur Namen) – Xposed-/LSPosed-Module,
 *   Frida-Gadget, LSPatch ([Eingriffserkennung]);
 * * **Systembau** ([systembau]: `Build.TAGS`, `Build.TYPE`) – Test-Schlüssel, Entwicklerbau (WARNUNG).
 *
 * Derselbe App-Leser wie App-Prüfung, Installer-Herkunft und Tracker-Scan (ein `PackageManager`-Durchlauf); geprüft
 * werden nur neue oder geänderte Apps (Merkmal mit `lastUpdateTime` + Signaturdigest, wie der Tracker-Scan), mit
 * Zeitbudget [BUDGET_MS] je Lauf und Fortsetzung ([fortsetzen]). Erster Lauf = **Grundlinie (TOFU)** ohne Ereignis;
 * offene Befunde stehen trotzdem im Zustand und im Detail. Die Grundlinie wird **vor** den Ereignissen gespeichert:
 * nach Neustart oder Update meldet derselbe Befund nicht erneut. Vertrauen je App mit PIN ([bestaetigen]).
 * Deinstallierte Apps verlassen die Grundlinie (Zustand, wenn sie einen Befund hatten).
 */
@Suppress("LongParameterList") // Ports, Budget und Fortsetzung getrennt (Tests setzen sie)
class EingriffWaechter(
    private val leser: WaechterLeser<List<App>>,
    private val pruefer: Eingriffspruefer,
    private val systembau: WaechterLeser<Systembau>,
    private val eigenesPaket: String,
    private val u: Waechterumgebung,
    private val fortsetzen: () -> Unit = {},
    private val budgetMs: Long = BUDGET_MS,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.EINGRIFFSWERKZEUGE

    override fun laufen(): Laufbericht {
        val apps = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            apps == null -> u.ausfall(waechter, "Apps nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(apps, alle, runCatching { systembau.lesen() }.getOrNull())
        }
    }

    /**
     * Ein Lauf mit vorgegebenem [systembau] und [zusatz]-Befunden je Paket (Debug-Befehl `eingriff_test`: synthetische
     * Befunde, echte Grundlinie und Pipeline; `src/main` ruft nur [laufen]).
     */
    fun pruefen(systembau: Systembau?, zusatz: Map<String, Map<Eingriffsbefund, String>>): Laufbericht {
        val apps = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            apps == null -> u.ausfall(waechter, "Apps nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(apps, alle, systembau, zusatz)
        }
    }

    /** Lauf-Zustand: Frist, Zahl der Prüfungen, neue Merkmale, Ereignisse. */
    private class Lauf(val ende: Long, val still: Boolean) {
        var geprueft = 0
        val namen = sortedMapOf<String, String>()
        val ereignisse = mutableListOf<Ereignis>()
    }

    private fun bewerten(
        apps: List<App>,
        alle: Grundlinien,
        bau: Systembau?,
        zusatz: Map<String, Map<Eingriffsbefund, String>> = emptyMap(),
    ): Laufbericht {
        val alt = alle.von(waechter)
        val l = Lauf(u.uhr.laufMs() + budgetMs, still = alt == null)
        val ziele = apps.filter { it.paket != eigenesPaket }.sortedBy { it.paket }
        ziele.forEach { a -> app(a, alt?.namen?.get(a.paket)?.let(Eingriffsmerkmal::lesen), l, zusatz[a.paket]) }
        system(bau, alt?.namen?.get(SYSTEM)?.let(Eingriffsmerkmal::lesen), l, zusatz[SYSTEM])
        val merkmale = l.namen.mapValues { Eingriffsmerkmal.lesen(it.value) }
        val offen = merkmale.filterValues { it?.offen?.isNotEmpty() == true }.keys
        val neu = Grundlinie(l.namen.keys, offen, l.namen.toMap(), gesetztWandMs = alt?.gesetztWandMs ?: u.uhr.wandMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        val bilanz = Eingriffsbilanz.aus(neu)
        if (alt == null) {
            u.zustand(waechter, "Grundlinie gesetzt: Apps ${bilanz.apps}, offene Befunde ${bilanz.offen.size}")
        } else {
            weg(alt, l.namen.keys)
        }
        zusammenfassen(bilanz)
        l.ereignisse.forEach(u.ereignis)
        if (bilanz.ausstehend > 0) runCatching(fortsetzen)
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        val text = "${bilanz.apps} Apps, offen ${bilanz.offen.size}, ausstehend ${bilanz.ausstehend}, " +
            "nicht prüfbar ${bilanz.unlesbar}, geprüft ${l.geprueft}, gemeldet ${l.ereignisse.size}"
        return Laufbericht(waechter, text, l.ereignisse.size)
    }

    /** Deinstallierte Apps mit Befund: eine Zustandszeile (ohne Befund: still). */
    private fun weg(alt: Grundlinie, jetzt: Set<String>) {
        val weg = (alt.namen.keys - jetzt - SYSTEM).filter { p ->
            alt.namen[p]?.let(Eingriffsmerkmal::lesen)?.befunde?.isNotEmpty() == true
        }
        if (weg.isNotEmpty()) u.zustand(waechter, "nicht mehr installiert: ${Appnamen.liste(weg)}")
    }

    /** Zusammenfassung als Zustand – nur ohne Rückstand und nur, wenn sie sich geändert hat (Wochenbericht). */
    private fun zusammenfassen(b: Eingriffsbilanz) {
        if (b.ausstehend > 0) return
        val text = zusammenfassung(b)
        if (runCatching { u.gesundheit.gemeldet(waechter) }.getOrNull() == text) return
        runCatching { u.gesundheit.gemeldetSetzen(waechter, text) }
        u.zustand(waechter, text)
    }

    private fun app(a: App, m: Eingriffsmerkmal?, l: Lauf, zusatz: Map<Eingriffsbefund, String>?) {
        val schluessel = Trackerscan.schluessel(a)
        val bindung = bindung(a)
        val p = probe(a, m, schluessel, l)
        val befunde = Eingriffserkennung.ausPaket(a.paket) + p.befunde + zusatz.orEmpty()
        // System-Apps ohne Befund stehen nicht in der Grundlinie (nur der Paketname wird geprüft).
        if (a.system && befunde.isEmpty() && m?.befunde.isNullOrEmpty()) return
        // Debug-Befunde ([pruefen]) gelten nur für diesen Lauf: das Merkmal verlangt beim nächsten Lauf eine Prüfung.
        val gespeichert = if (zusatz == null) schluessel else ERNEUT
        val s = EingriffBewerter.schritt(m, gespeichert, p.status, befunde, bindung, l.still)
        l.namen[a.paket] = s.merkmal.text
        s.zuMelden.forEach { (b, beleg) -> l.ereignisse += appereignis(a, b, beleg) }
    }

    /** Befunde aus Manifest und APK: aus dem Merkmal (unverändert), neu geprüft oder – über dem Budget – ausstehend. */
    private fun probe(a: App, m: Eingriffsmerkmal?, schluessel: String, l: Lauf): Probenstand {
        val bisher = m?.befunde.orEmpty().filter { it.ausApk }.associateWith { it.titel }
        return when {
            a.system -> Probenstand(Eingriffsstatus.GEPRUEFT, emptyMap())
            m != null && m.schluessel == schluessel && m.status == Eingriffsstatus.GEPRUEFT ->
                Probenstand(Eingriffsstatus.GEPRUEFT, bisher)
            u.uhr.laufMs() >= l.ende && l.geprueft > 0 -> Probenstand(Eingriffsstatus.AUSSTEHEND, bisher)
            else -> {
                l.geprueft++
                val r = runCatching { pruefer.pruefen(a) }
                    .getOrElse { Eingriffsprobe.Unlesbar(it.javaClass.simpleName) }
                when (r) {
                    is Eingriffsprobe.Gelesen ->
                        Probenstand(Eingriffsstatus.GEPRUEFT, r.befunde.filterKeys { it.ausApk })
                    is Eingriffsprobe.Unlesbar -> Probenstand(Eingriffsstatus.UNLESBAR, bisher)
                }
            }
        }
    }

    /** Prüfstand einer App in diesem Lauf und ihre Befunde aus Manifest und APK (mit Beleg). */
    private data class Probenstand(val status: Eingriffsstatus, val befunde: Map<Eingriffsbefund, String>)

    private fun system(bau: Systembau?, m: Eingriffsmerkmal?, l: Lauf, zusatz: Map<Eingriffsbefund, String>?) {
        if (bau == null && m == null && zusatz == null) return
        val befunde = if (bau == null) {
            m?.befunde.orEmpty().associateWith { it.titel }
        } else {
            Eingriffserkennung.ausSystembau(bau)
        } + zusatz.orEmpty()
        val s = EingriffBewerter.schritt(m, SYSTEM, Eingriffsstatus.GEPRUEFT, befunde, SYSTEM_BINDUNG, l.still)
        l.namen[SYSTEM] = s.merkmal.text
        s.zuMelden.forEach { (b, beleg) -> l.ereignisse += systemereignis(b, beleg) }
    }

    private fun appereignis(a: App, b: Eingriffsbefund, beleg: String): Ereignis {
        val nutzlast = mapOf(PAKET to a.paket, NAME to a.name, BEFUND to b.text, DETAIL to "Beleg: $beleg")
        val art = Ereignisart.EINGRIFFSWERKZEUG
        return Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, b.stufe)
    }

    private fun systemereignis(b: Eingriffsbefund, beleg: String): Ereignis {
        val nutzlast = mapOf(BEFUND to b.text, DETAIL to "Beleg: $beleg")
        val art = Ereignisart.EINGRIFF_INDIZ
        return Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, b.stufe)
    }

    /**
     * „Vertrauen“ (mit frischer PIN): alle jetzigen Befunde der App [schluessel] (bzw. des Systembaus [SYSTEM]) gelten
     * als vertraut – gebunden an das Signaturzertifikat; ein neuer Befund oder eine andere Signatur meldet wieder.
     */
    override fun bestaetigen(schluessel: String, nachweis: String): Boolean {
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        val neu = alle?.let { vertraut(it.von(waechter), schluessel) }
        val ok = alle != null && neu != null && u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        if (ok) u.zustand(waechter, "als Werkzeug vertraut ($nachweis): ${anzeige(schluessel)}")
        return ok
    }

    /** Grundlinie mit vertrautem [schluessel]; `null` = unbekannt, ohne Befund oder App nicht lesbar. */
    private fun vertraut(alt: Grundlinie?, schluessel: String): Grundlinie? {
        val m = alt?.namen?.get(schluessel)?.let(Eingriffsmerkmal::lesen)?.takeIf { it.befunde.isNotEmpty() }
        val bindung = if (schluessel == SYSTEM) {
            SYSTEM_BINDUNG
        } else {
            runCatching { leser.lesen() }.getOrNull()?.firstOrNull { it.paket == schluessel }?.let(::bindung)
        }
        if (alt == null || m == null || bindung == null) return null
        val neu = EingriffBewerter.vertrauen(m, bindung)
        return alt.copy(gemeldet = alt.gemeldet - schluessel, namen = alt.namen + (schluessel to neu.text))
    }

    companion object {
        /** Zeitbudget je Lauf auf dem Strang: Metadaten und Zip-Verzeichnis sind schnell (ms je App). */
        const val BUDGET_MS: Long = 5_000L

        /** Schlüssel des Systembaus in der Grundlinie (kein Paketname beginnt mit „@“). */
        const val SYSTEM: String = "@system"

        /** Bindung des Systembau-Vertrauens: an die Befunde, nicht an einen Systemstand (sonst nach jedem Update). */
        private const val SYSTEM_BINDUNG: String = "-"

        private const val DIGEST = 16

        /** Schlüssel eines Merkmals, das beim nächsten Lauf neu geprüft wird (nach einem Debug-Lauf). */
        private const val ERNEUT = "-"

        /** Bindung des Vertrauens einer App: Signaturdigest (16 Hex), unlesbar „-“. */
        fun bindung(a: App): String = a.signatur?.take(DIGEST) ?: "-"

        /** Anzeige eines Grundlinien-Schlüssels: Paketname bzw. „Systembau“. */
        fun anzeige(schluessel: String): String = if (schluessel == SYSTEM) SYSTEMBAU else schluessel

        const val SYSTEMBAU: String = "Systembau"

        /** Die Zusammenfassung (Zustand bei Änderung, Wochenbericht-Zeile). */
        fun zusammenfassung(b: Eingriffsbilanz): String = when {
            b.offen.isNotEmpty() -> "Offene Befunde: ${b.offen.size} (${Appnamen.liste(b.offen.keys.map(::anzeige))})"
            b.unlesbar > 0 -> "Keine offenen Befunde (Apps geprüft: ${b.apps}, nicht prüfbar: ${b.unlesbar})"
            else -> "Keine offenen Befunde (Apps geprüft: ${b.apps})"
        }

        /** Wochenbericht: die offenen Befunde der Grundlinie [g] als Zeile; `null` = keine offenen Befunde. */
        fun wochenzeile(g: Grundlinie?): String? =
            g?.let(Eingriffsbilanz::aus)?.takeIf { it.offen.isNotEmpty() }?.let(::zusammenfassung)
    }
}
