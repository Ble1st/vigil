package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.reaktion.Neustartmarke

/**
 * Gespeicherte **Boot-Spur** (#35, `waechter/bootspur.json`).
 *
 * @property gesehen der zuletzt bewertete `BOOT_COUNT` (Grundlinie; erst **nach** der Bewertung geschrieben).
 * @property sauber `BOOT_COUNT`, in dem `ACTION_SHUTDOWN` ankam (sauber heruntergefahren).
 * @property sicherGemeldet `BOOT_COUNT`, in dem „läuft jetzt im abgesicherten Modus“ gemeldet wurde.
 * @property unerwartet Wandzeiten der unerwarteten Neustarts (nur die letzten 24 h zählen).
 */
data class Bootspurstand(
    val gesehen: Long? = null,
    val sauber: Long? = null,
    val sicherGemeldet: Long? = null,
    val unerwartet: List<Long> = emptyList(),
)

/** Port: die Boot-Spur (`:daten/Bootspur`). [lesen] wirft bei unlesbarer Datei; `null` = noch keine. */
interface Bootspurablage {
    fun lesen(): Bootspurstand?

    fun schreiben(s: Bootspurstand): Result<Unit>
}

/**
 * Sicherheitsprotokoll-Gegenprobe des Abschnitts **vor** dem letzten Neustart (Warden `BootSpur.Gegenprobe`; nur
 * soweit Android Vor-Neustart-Einträge liefert).
 */
data class Gegenprobe(
    /** Ein `TAG_OS_STARTUP` lag im Abschnitt (sonst begann der Puffer mittendrin). */
    val startGesehen: Boolean,
    /** `TAG_OS_SHUTDOWN` nach dem letzten Start: sauber heruntergefahren. */
    val herunterGefahren: Boolean,
    /** `TAG_KEYGUARD_DISMISSED` nach dem letzten Start: das Gerät wurde entsperrt. */
    val entsperrt: Boolean,
    /** `TAG_APP_PROCESS_START` eines Vigil-Prozesses nach dem letzten Start. */
    val vigilLief: Boolean,
) {
    companion object {
        /** Rein: Einträge (beliebige Reihenfolge) → Gegenprobe des letzten Abschnitts; `null` = keine Einträge. */
        fun aus(eintraege: List<Sicherheitslogeintrag>, paket: String): Gegenprobe? {
            if (eintraege.isEmpty()) return null
            val folge = eintraege.sortedBy { it.zeitNs }
            val letzterStart = folge.indexOfLast { it.tag == Sicherheitstag.OS_STARTUP.nummer }
            val abschnitt = if (letzterStart >= 0) folge.drop(letzterStart + 1) else folge
            return Gegenprobe(
                startGesehen = letzterStart >= 0,
                herunterGefahren = abschnitt.any { it.tag == Sicherheitstag.OS_SHUTDOWN.nummer },
                entsperrt = abschnitt.any { it.tag == Sicherheitstag.KEYGUARD_DISMISSED.nummer },
                vigilLief = abschnitt.any { e ->
                    e.tag == Sicherheitstag.APP_PROCESS_START.nummer &&
                        e.daten.getOrNull(0)?.let { it == paket || it.startsWith("$paket:") } == true
                },
            )
        }
    }
}

/**
 * Was der Boot-Spur-Wächter vom Gerät weiß.
 *
 * @property boot `BOOT_COUNT` jetzt.
 * @property sicherJetzt `PackageManager.isSafeMode` (Vigil läuft im abgesicherten Modus – als Dritt-App praktisch nie).
 * @property sicherGesperrt `no_safe_boot` ist am Gerät gesetzt.
 * @property vigilNeustart Merker des letzten **Vigil-eigenen** Neustarts (Reaktion, Automatik, von Hand; mit Anlass).
 * @property safeBootImSoll `safe_boot` steht im Soll (ein abgesicherter Start ist dann eine Soll-Abweichung ⇒ GEFAHR).
 */
data class Bootlage(
    val boot: Long,
    val sicherJetzt: Boolean,
    val sicherGesperrt: Boolean,
    val vigilNeustart: Neustartmarke?,
    val gegenprobe: Gegenprobe?,
    val wandMs: Long,
    val safeBootImSoll: Boolean = false,
)

/** Eine Meldung des Boot-Spur-Bewerters. */
data class Bootmeldung(val art: Ereignisart, val stufe: Meldestufe, val text: String)

/** Ergebnis: neuer Stand, Meldungen, Zustandszeile über den Übergang (`null` = nichts Neues). */
data class Bootbefund(val stand: Bootspurstand, val meldungen: List<Bootmeldung>, val zeile: String?)

/**
 * **#35 Boot-Spur-Bewerter** (rein, **idempotent je `BOOT_COUNT`** – Eigenschaft PB-1; Warden `BootSpur`,
 * `SafeModeWatch`, `RebootWatch`): bewertet einmal je Boot den Übergang vom zuletzt gesehenen zum jetzigen Boot.
 *
 * * **#36 abgesicherter Start** (`ABGESICHERTER_START`): läuft Vigil jetzt im abgesicherten Modus (einmal je Boot)
 *   oder lag zwischen dem gesehenen und dem jetzigen Boot mindestens ein Start **ohne Vigil** (Vigil startet im
 *   abgesicherten Modus nicht) – mit Sicherheitsprotokoll-Beleg „entsperrt, Vigil lief nicht“ bzw. „vermutlich“
 *   WARNUNG; ist `no_safe_boot` gesetzt, nur HINWEIS (vermutlich ohne Entsperren ausgeschaltet); steht `safe_boot`
 *   im Soll, ist ein belegter abgesicherter Start eine Soll-Abweichung ⇒ GEFAHR. **Kein Neustart** als Reaktion (E-32).
 * * **#37 unerwarteter Neustart** (`UNERWARTETER_NEUSTART`): neuer Boot ohne Lücke, **nicht** von Vigil veranlasst
 *   (Merker-Anlass, Eigenschaft PB-2), ohne Shutdown-Marke und ohne `TAG_OS_SHUTDOWN` in der Gegenprobe ⇒ HINWEIS;
 *   mehr als [SCHWELLE] in 24 h ⇒ WARNUNG.
 */
object BootspurBewerter {
    const val SCHWELLE: Int = 3
    const val FENSTER_MS: Long = 24 * 60 * 60_000L

    const val TEXT_UNERWARTET: String =
        "Unerwarteter Neustart ohne sauberes Herunterfahren (Absturz, Akku schlagartig leer oder erzwungener Neustart)"
    const val BELEG: String = " – Sicherheitsprotokoll: kein Herunterfahren protokolliert"
    const val TEXT_JETZT: String = "Gerät läuft im abgesicherten Modus – Vigil und alle Dritt-Apps sind außer Betrieb"
    const val TEXT_BELEG: String =
        "Gerät war im abgesicherten Modus gestartet (Sicherheitsprotokoll: entsperrt, Vigil lief nicht)"
    const val TEXT_SOLL: String = " – trotz Richtlinie „abgesicherten Modus sperren“ (Soll-Abweichung)"

    /**
     * **K-1 (Feature-Test 3, 1.1.3):** so heißt `Settings.Global.BOOT_COUNT` in Kern-Texten („Neustart (Startzähler
     * 26 → 27): sauber heruntergefahren“, „Grundlinie gesetzt: Startzähler 7“) – bis 1.1.2 stand der rohe Name dort
     * („Neustart BOOT_COUNT 26 → 27: …“); die Oberfläche schreibt solche Zeilen um (`Kernaltform`).
     */
    const val STARTZAEHLER: String = "Startzähler"

    /** Ist für [l] noch etwas zu bewerten? (Sonst liest der Wächter die Gegenprobe gar nicht erst.) */
    fun offen(alt: Bootspurstand?, l: Bootlage): Boolean =
        alt?.gesehen != l.boot || (l.sicherJetzt && alt.sicherGemeldet != l.boot)

    fun bewerten(alt: Bootspurstand?, l: Bootlage): Bootbefund {
        val gesehen = alt?.gesehen
        return when {
            alt == null || gesehen == null -> grundlinie(alt, l)
            !offen(alt, l) -> Bootbefund(alt, emptyList(), null)
            else -> uebergang(alt, gesehen, l)
        }
    }

    /** Erster Lauf: Grundlinie, ohne Meldung – außer Vigil läuft gerade im abgesicherten Modus. */
    private fun grundlinie(alt: Bootspurstand?, l: Bootlage): Bootbefund {
        val s = Bootspurstand(
            gesehen = l.boot,
            sauber = alt?.sauber,
            sicherGemeldet = if (l.sicherJetzt) l.boot else alt?.sicherGemeldet,
            unerwartet = alt?.unerwartet.orEmpty().filter { l.wandMs - it in 0 until FENSTER_MS },
        )
        return Bootbefund(s, listOfNotNull(abgesichert(l, 0L)), "Grundlinie gesetzt: $STARTZAEHLER ${l.boot}")
    }

    private fun uebergang(alt: Bootspurstand, gesehen: Long, l: Bootlage): Bootbefund {
        val frische = alt.unerwartet.filter { l.wandMs - it in 0 until FENSTER_MS }
        val neuerBoot = gesehen != l.boot
        val luecke = if (neuerBoot && l.boot > gesehen) l.boot - gesehen - 1 else 0L
        val meldungen = mutableListOf<Bootmeldung>()
        abgesichert(l, luecke)?.let { meldungen += it }
        var zeiten = frische
        var zeile: String? = null
        if (neuerBoot) {
            val (art, z) = ende(alt, l, luecke)
            zeile = "Neustart ($STARTZAEHLER $gesehen → ${l.boot}): $z"
            if (art) {
                zeiten = frische + l.wandMs
                val beleg = if (l.gegenprobe?.startGesehen == true) BELEG else ""
                meldungen += if (zeiten.size > SCHWELLE) {
                    Bootmeldung(
                        Ereignisart.UNERWARTETER_NEUSTART, Meldestufe.WARNUNG,
                        "$TEXT_UNERWARTET$beleg – ${zeiten.size}-mal in 24 Stunden",
                    )
                } else {
                    Bootmeldung(Ereignisart.UNERWARTETER_NEUSTART, Meldestufe.HINWEIS, "$TEXT_UNERWARTET$beleg")
                }
            }
        }
        val stand = alt.copy(
            gesehen = l.boot,
            sicherGemeldet = if (l.sicherJetzt) l.boot else alt.sicherGemeldet,
            unerwartet = zeiten,
        )
        return Bootbefund(stand, meldungen, zeile)
    }

    /** Wie endete der gesehene Boot? `true` = unerwartet (zu melden); dazu der Text der Zustandszeile. */
    private fun ende(alt: Bootspurstand, l: Bootlage, luecke: Long): Pair<Boolean, String> {
        val gesehen = alt.gesehen
        val vigil = l.vigilNeustart?.takeIf { it.boot == gesehen }
        return when {
            luecke > 0 -> false to "$luecke Start(s) ohne Vigil dazwischen"
            vigil != null -> false to "von Vigil veranlasst (${vigil.anlass ?: "ohne Anlass"})"
            alt.sauber == gesehen -> false to "sauber heruntergefahren"
            l.gegenprobe?.herunterGefahren == true -> false to "sauber heruntergefahren (Sicherheitsprotokoll)"
            else -> true to "unerwartet (kein Herunterfahren gesehen)"
        }
    }

    private fun abgesichert(l: Bootlage, luecke: Long): Bootmeldung? {
        val soll = if (l.safeBootImSoll) TEXT_SOLL else ""
        val belegt = if (l.safeBootImSoll) Meldestufe.GEFAHR else Meldestufe.WARNUNG
        val art = Ereignisart.ABGESICHERTER_START
        return when {
            l.sicherJetzt -> Bootmeldung(art, belegt, TEXT_JETZT + soll)
            luecke <= 0 -> null
            l.gegenprobe?.let { it.entsperrt && !it.vigilLief } == true -> Bootmeldung(art, belegt, TEXT_BELEG + soll)
            l.sicherGesperrt -> Bootmeldung(
                art, Meldestufe.HINWEIS,
                "${starts(luecke)} ohne Vigil – abgesicherter Modus ist gesperrt, vermutlich ohne Entsperren " +
                    "wieder ausgeschaltet",
            )
            else -> Bootmeldung(
                art, Meldestufe.WARNUNG,
                "Gerät war vermutlich im abgesicherten Modus gestartet: ${starts(luecke)} ohne Vigil (oder ohne " +
                    "Entsperren wieder ausgeschaltet)",
            )
        }
    }

    private fun starts(n: Long) = if (n == 1L) "1 Gerätestart" else "$n Gerätestarts"
}

/** Was der Boot-Spur-Leser liest (`:waechter/BootLeser`); `boot` < 0 = nicht lesbar. */
data class Bootprobe(val boot: Long, val sicherJetzt: Boolean, val sicherGesperrt: Boolean)

/** Quellen des Boot-Spur-Wächters (verdrahtet in `:app`). */
class Bootspurquellen(
    val leser: WaechterLeser<Bootprobe>,
    val ablage: Bootspurablage,
    /** Merker des letzten Vigil-eigenen Neustarts (`NeustartMerker.lesen`). */
    val vigilNeustart: () -> Neustartmarke?,
    /** Vor-Neustart-Sicherheitsprotokoll (nur bei einem neuen Boot gelesen); `null` = keine Einträge. */
    val vorNeustart: () -> List<Sicherheitslogeintrag>?,
    val paket: String,
    val safeBootImSoll: () -> Boolean,
)

/**
 * **#35–#37 Boot-Spur-Wächter** (Boot-Abgleich, Dienststart, 6 h – wer zuerst kommt, bewertet; idempotent je Boot):
 * liest Probe und Stand, bei einem neuen Boot die Gegenprobe, bewertet, speichert den Stand **vor** den Ereignissen.
 * [herunterfahren] setzt die Shutdown-Marke (`ACTION_SHUTDOWN`, synchron vor dem Ende des Prozesses).
 */
class BootspurWaechter(private val q: Bootspurquellen, private val u: Waechterumgebung) : Waechterlauf {
    override val waechter: Waechter = Waechter.BOOT_SPUR

    override fun laufen(): Laufbericht {
        val p = runCatching { q.leser.lesen() }.getOrNull()
        val alt = runCatching { q.ablage.lesen() }
        return when {
            p == null || p.boot < 0 -> u.ausfall(waechter, "Startzähler nicht lesbar")
            alt.isFailure -> u.ausfall(waechter, "Boot-Spur nicht lesbar")
            else -> bewerten(alt.getOrNull(), p)
        }
    }

    /** Debug (`boot_spur`): eine vorgegebene Lage bewerten, ohne die echte Spur zu ändern. */
    fun probe(alt: Bootspurstand?, l: Bootlage): Bootbefund = BootspurBewerter.bewerten(alt, l)

    private fun bewerten(alt: Bootspurstand?, p: Bootprobe): Laufbericht {
        val ohneProbe = Bootlage(
            p.boot, p.sicherJetzt, p.sicherGesperrt, runCatching(q.vigilNeustart).getOrNull(), null, u.uhr.wandMs(),
            runCatching(q.safeBootImSoll).getOrDefault(false),
        )
        if (alt?.gesehen != null && !BootspurBewerter.offen(alt, ohneProbe)) return schonBewertet(p.boot)
        val neuerBoot = alt?.gesehen != null && alt.gesehen != p.boot
        val probe = if (neuerBoot) {
            runCatching { q.vorNeustart() }.getOrNull()?.let { Gegenprobe.aus(it, q.paket) }
        } else {
            null
        }
        val b = BootspurBewerter.bewerten(alt, ohneProbe.copy(gegenprobe = probe))
        val gespeichert = q.ablage.schreiben(b.stand).isSuccess
        b.zeile?.let { u.zustand(waechter, it) }
        b.meldungen.forEach { m -> u.ereignis(ereignis(m, u.uhr.wandMs(), u.uhr.laufMs())) }
        if (gespeichert) u.gesundheit.erfolg(waechter)
        return if (gespeichert) {
            Laufbericht(waechter, b.zeile ?: "${BootspurBewerter.STARTZAEHLER} ${p.boot}", b.meldungen.size)
        } else {
            u.ausfall(waechter, "Boot-Spur nicht schreibbar")
        }
    }

    private fun schonBewertet(boot: Long): Laufbericht {
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "${BootspurBewerter.STARTZAEHLER} $boot schon bewertet")
    }

    /** `ACTION_SHUTDOWN`: Shutdown-Marke = dieser Boot (sauber heruntergefahren). */
    fun herunterfahren(): Boolean {
        val boot = runCatching { q.leser.lesen()?.boot }.getOrNull()?.takeIf { it >= 0 } ?: return false
        val alt = runCatching { q.ablage.lesen() }.getOrNull() ?: Bootspurstand()
        return q.ablage.schreiben(alt.copy(sauber = boot)).isSuccess
    }

    companion object {
        fun ereignis(m: Bootmeldung, wandMs: Long, laufMs: Long): Ereignis =
            Ereignis(m.art, wandMs, laufMs, Waechter.BOOT_SPUR.titel, mapOf(TEXT to m.text), m.stufe)
    }
}
