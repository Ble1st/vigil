package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.automatik.Besitzablage
import de.ble1st.vigil.kern.ereignis.Entprellung
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisstand
import de.ble1st.vigil.kern.ereignis.Ereignisstandspeicher
import de.ble1st.vigil.kern.ereignis.Flutschutz
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.waechter.Uhrablage
import de.ble1st.vigil.kern.waechter.Uhrstand
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [Ereignisstandspeicher] (E-34): Entprell- und Flutschutzstand in `waechter/ereignisstand.json`, damit ein
 * Prozessneustart (Absturz, `force-stop`) den Flutschutz nicht umgeht. Beide Stände rechnen mit der Laufuhr
 * (`elapsedRealtime`), die nach einem Geräte-Neustart wieder bei null beginnt – deshalb wird der Neustartzähler
 * ([boot], `Settings.Global.BOOT_COUNT`, −1 = unbekannt) mitgespeichert: aus einem anderen Boot gilt nichts.
 * Unlesbares ⇒ `null` (Pipeline beginnt leer); Ereignisarten mit unbekanntem Namen werden übergangen.
 */
class FlutschutzSpeicher(datei: File, private val boot: () -> Long) : Ereignisstandspeicher {
    private val speicher = JsonSpeicher(AtomareDatei(datei), StandForm.serializer())

    override fun lesen(): Ereignisstand? = runCatching {
        val f = speicher.lesen() ?: return@runCatching null
        val gezaehlt = f.gezaehlt.alsArten()
        val entprellt = f.entprellt.alsArten()
        // E-60: die Zähler gelten über einen Neustart hinweg, Entprellung und Flutschutz nicht.
        if (f.boot != boot()) {
            return@runCatching Ereignisstand(gezaehlt = gezaehlt, entprellt = entprellt, wirkungen = f.wirkungen)
        }
        Ereignisstand(
            Entprellung.Stand(f.entprellung),
            Flutschutz.Stand(f.flut.alsFenster()),
            gezaehlt,
            entprellt,
            f.wirkungen,
        )
    }.getOrNull()

    override fun schreiben(stand: Ereignisstand): Result<Unit> = runCatching {
        val gezaehlt = stand.gezaehlt.entries.associate { (art, n) -> art.name to n }
        val entprellt = stand.entprellt.entries.associate { (art, n) -> art.name to n }
        val form = StandForm(
            boot(), stand.entprellung.zuletzt, stand.flut.je.alsForm(), gezaehlt, entprellt, stand.wirkungen,
        )
        speicher.schreiben(form).getOrThrow()
    }

    @Serializable
    internal data class FensterForm(
        val beginnLaufMs: Long,
        val einzeln: Int,
        val gefaltet: Int,
        val ersteWandMs: Long,
        val letzteWandMs: Long,
        val letzteStufe: String,
        val gefahr: Int = 0,
        val gefahrGefaltet: Int = 0,
    ) {
        fun alsFenster() = Flutschutz.Fenster(
            beginnLaufMs,
            einzeln,
            gefaltet,
            ersteWandMs,
            letzteWandMs,
            Meldestufe.valueOf(letzteStufe),
            gefahr,
            gefahrGefaltet,
        )

        companion object {
            fun aus(f: Flutschutz.Fenster) =
                FensterForm(
                    f.beginnLaufMs, f.einzeln, f.gefaltet, f.ersteWandMs, f.letzteWandMs, f.letzteStufe.name, f.gefahr,
                    f.gefahrGefaltet,
                )
        }
    }

    @Serializable
    internal data class StandForm(
        val boot: Long,
        val entprellung: Map<String, Long> = emptyMap(),
        val flut: Map<String, FensterForm> = emptyMap(),
        val gezaehlt: Map<String, Long> = emptyMap(),
        val entprellt: Map<String, Long> = emptyMap(),
        val wirkungen: Map<String, Long> = emptyMap(),
    )

    private fun Map<String, Long>.alsArten(): Map<Ereignisart, Long> =
        entries.mapNotNull { (art, n) -> runCatching { Ereignisart.valueOf(art) to n }.getOrNull() }.toMap()

    private fun Map<String, FensterForm>.alsFenster(): Map<Ereignisart, Flutschutz.Fenster> =
        entries.mapNotNull { (art, f) -> runCatching { Ereignisart.valueOf(art) to f.alsFenster() }.getOrNull() }
            .toMap()

    private fun Map<Ereignisart, Flutschutz.Fenster>.alsForm(): Map<String, FensterForm> =
        entries.associate { (art, f) -> art.name to FensterForm.aus(f) }
}

/**
 * Hochwassermarke der Wanduhr (Uhr-Wächter #20, Plan §5.1): die höchste je gesehene Wanduhrzeit in
 * `waechter/uhr.json`, seit M4 Dl. 3 zusammen mit dem **Bezug** des Uhr-Bewerters (Wand, Lauf, `BOOT_COUNT`,
 * Netzzeit-Abweichung; Port `Uhrablage`). Die Marke sinkt nie – [schreiben] und [anheben] behalten das Maximum.
 * Alte Dateien (nur Marke, M2) bleiben lesbar: ohne Bezug gilt der nächste Lauf als „anderer Boot“.
 */
class Hochwassermarke(datei: File) : Uhrablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), MarkeForm.serializer())

    /** Die Marke oder `null` (noch keine, oder unlesbar). */
    fun lesen(): Long? = runCatching { speicher.lesen()?.hoechsteWandMs }.getOrNull()

    /** Hebt die Marke auf [wandMs], falls größer; liefert die gültige Marke. */
    @Synchronized
    fun anheben(wandMs: Long): Result<Long> = runCatching {
        val alt = speicher.lesen()
        if (alt != null && alt.hoechsteWandMs >= wandMs) return@runCatching alt.hoechsteWandMs
        speicher.schreiben((alt ?: MarkeForm(wandMs)).copy(hoechsteWandMs = wandMs)).getOrThrow()
        wandMs
    }

    /** Bezug und Marke; `null` = noch nichts gespeichert; unlesbar ⇒ wirft. */
    @Synchronized
    override fun stand(): Uhrstand? = speicher.lesen()?.let { f ->
        Uhrstand(f.bezugWandMs ?: f.hoechsteWandMs, f.bezugLaufMs ?: -1L, f.bezugBoot, f.hoechsteWandMs, f.netzAbwMs)
    }

    @Synchronized
    override fun schreiben(stand: Uhrstand): Result<Unit> = runCatching {
        val alt = runCatching { speicher.lesen()?.hoechsteWandMs }.getOrNull() ?: Long.MIN_VALUE
        val form = MarkeForm(
            hoechsteWandMs = maxOf(alt, stand.markeMs),
            bezugWandMs = stand.bezugWandMs,
            bezugLaufMs = stand.bezugLaufMs,
            bezugBoot = stand.bezugBoot,
            netzAbwMs = stand.netzAbwMs,
        )
        speicher.schreiben(form).getOrThrow()
    }

    @Serializable
    internal data class MarkeForm(
        val hoechsteWandMs: Long,
        val bezugWandMs: Long? = null,
        val bezugLaufMs: Long? = null,
        val bezugBoot: Long? = null,
        val netzAbwMs: Long? = null,
    )
}

/**
 * Besitzlisten der Laufzeitwirkungen (Plan §2.6; vorbereitet für M5: Diebstahl-Sperre, USB-Auto-Sperre,
 * Netzweg-Aussetzung, Kiosk): je Besitzer die Restriktionen, die **Vigil zur Laufzeit** gesetzt hat und selbst
 * wieder zurücknimmt – sie ändern den Soll nie, und der Soll-Abgleich meldet sie nicht als Abweichung
 * (Warden WD-04, N-6). `zustand/besitz.json`; der Aufrufer trägt **vor** der Wirkung ein und entfernt **nach**
 * dem Zurücknehmen. Unlesbar ⇒ Fehler (der Abgleich darf dann nichts als „eigene Laufzeitwirkung“ übergehen).
 */
class Besitzlisten(datei: File) : Besitzablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), BesitzForm.serializer())

    fun lesen(): Result<Map<String, Set<String>>> =
        runCatching { speicher.lesen()?.je.orEmpty().mapValues { it.value.toSortedSet() } }

    override fun liste(besitzer: String): Result<Set<String>> = lesen().map { it[besitzer].orEmpty() }

    /** Ersetzt die Liste von [besitzer]; eine leere Liste entfernt den Besitzer. */
    @Synchronized
    override fun ersetzen(besitzer: String, eintraege: Set<String>): Result<Unit> = runCatching {
        val alt = lesen().getOrThrow()
        val neu = if (eintraege.isEmpty()) alt - besitzer else alt + (besitzer to eintraege)
        speicher.schreiben(BesitzForm(neu.toSortedMap().mapValues { it.value.sorted() })).getOrThrow()
    }

    @Serializable
    internal data class BesitzForm(val je: Map<String, List<String>> = emptyMap())
}

/**
 * Merkliste des Geräts (`zustand/geraetemerker.json`, Port `Geraetemerker` in `:geraet`, verdrahtet in `:app`):
 * Katalog-IDs, deren „an“ es nur als Vigil-Wunsch gibt – App-Logik-IDs (Wächter, Automaten) und `auto_time` auf
 * API 35. Fehlt die Datei, ist die Liste leer; ist sie unlesbar, wirft [lesen] (Rücklesen dann „nicht lesbar“).
 */
class Merkerliste(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), MerkerForm.serializer())

    fun lesen(): Set<String> = speicher.lesen()?.ids.orEmpty().toSortedSet()

    @Synchronized
    fun schreiben(ids: Set<String>): Result<Unit> = speicher.schreiben(MerkerForm(ids.sorted()))

    @Serializable
    internal data class MerkerForm(val ids: List<String> = emptyList())
}
