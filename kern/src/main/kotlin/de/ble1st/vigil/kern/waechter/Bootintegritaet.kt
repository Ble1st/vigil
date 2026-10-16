package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung

// ---------------------------------------------------------------------------------------------------------------
// N12 Boot-Integrität (TOFU wie GrapheneOS Auditor)
// ---------------------------------------------------------------------------------------------------------------

/**
 * Die Boot-Merkmale einer **frischen** Key-Attestierung (AOSP `KeyDescription.hardwareEnforced`): `RootOfTrust`
 * (Tag 704) und die Patchlevel (Tags 706, 718, 719). Alle Werte stammen aus einer gegen die gepinnte Google-Wurzel
 * geprüften Kette mit frischer Challenge (`:daten/Bootattestierung`); eine unbelegte Kette liefert keine Merkmale.
 *
 * @property bootSchluessel `verifiedBootKey` (hex): Hash des Schlüssels, der die Boot-Kette signiert – bei einem
 *   OTA gleich, bei fremdem OS oder entsperrtem Bootloader anders.
 * @property gesperrt `deviceLocked`: Bootloader gesperrt.
 * @property zustand `verifiedBootState` als Kennung (`VERIFIED`, `SELF_SIGNED`, `UNVERIFIED`, `FAILED`).
 * @property bootHash `verifiedBootHash` (hex, ab Attestierung v3): Digest der vbmeta-Daten, ändert sich bei jedem
 *   OTA; `null` = nicht geliefert.
 * @property osPatch `osPatchLevel` (`JJJJMM`), [vendorPatch]/[bootPatch] `vendorPatchLevel`/`bootPatchLevel`
 *   (`JJJJMMTT`, teils `JJJJMM`); `null` = nicht geliefert.
 */
data class Bootmerkmale(
    val bootSchluessel: String,
    val gesperrt: Boolean,
    val zustand: String,
    val bootHash: String?,
    val osPatch: Long?,
    val vendorPatch: Long?,
    val bootPatch: Long?,
) {
    companion object {
        /** Kennung des einzig unverdächtigen `verifiedBootState`. */
        const val VERIFIZIERT: String = "VERIFIED"
    }
}

/**
 * Eine Messung des Lesers: [merkmale] oder – nicht attestierbar, Kette ungültig, Software-Stufe, RootOfTrust fehlt –
 * `null` mit [fehler] (kurzer Grund ohne Gerätedaten). Keine Merkmale ⇒ **Ausfall** (W-07), nie ein Erfolg.
 */
data class Integritaetsprobe(val merkmale: Bootmerkmale?, val fehler: String? = null)

/** Gespeicherte Grundlinie (TOFU): die zuletzt als in Ordnung bewerteten Merkmale. */
data class Bootgrundlinie(val merkmale: Bootmerkmale, val gesetztWandMs: Long)

/**
 * Port: Grundlinie in `:daten` (`waechter/bootgrundlinie.json`, nicht im Backup, nicht im Export). [lesen] liefert
 * `null`, wenn noch keine gesetzt ist, und **wirft** bei unlesbarer Datei (⇒ Ausfall, nie still eine neue Grundlinie).
 */
interface Bootgrundlinienablage {
    fun lesen(): Bootgrundlinie?

    fun schreiben(g: Bootgrundlinie): Result<Unit>
}

/** Die Regeln des Wächters mit ihrer Stufe und dem Text der Meldung. */
enum class Bootregel(val stufe: Meldestufe, val titel: String, val text: String) {
    SCHLUESSEL_GEWECHSELT(
        Meldestufe.GEFAHR,
        "Boot-Schlüssel gewechselt",
        "Das System startet mit einem anderen Boot-Schlüssel als bei der Einrichtung. Das passiert bei einem fremden " +
            "Betriebssystem oder entsperrtem Bootloader, nie durch ein normales Update.",
    ),
    ENTSPERRT(
        Meldestufe.GEFAHR,
        "Bootloader entsperrt",
        "Die Hardware meldet einen entsperrten Bootloader. Damit lässt sich das System verändern.",
    ),
    NICHT_VERIFIZIERT(
        Meldestufe.GEFAHR,
        "Systemstart nicht verifiziert",
        "Die Hardware meldet einen Systemstart, der nicht gegen den Herstellerschlüssel geprüft ist.",
    ),
    PATCH_ZURUECK(
        Meldestufe.WARNUNG,
        "Patchlevel zurückgesetzt",
        "Ein attestierter Patchlevel ist älter als zuvor. Ein Zurücksetzen auf einen älteren Stand ist verdächtig.",
    ),
    HASH_OHNE_UPDATE(
        Meldestufe.WARNUNG,
        "System verändert ohne Update",
        "Das Systemabbild hat sich geändert, ohne dass ein Patchlevel gestiegen ist.",
    ),
}

/**
 * Ergebnis einer Bewertung.
 *
 * @property befunde verletzte Regeln (leer = in Ordnung).
 * @property update ein Patchlevel ist gestiegen (OTA), ohne Befund: Grundlinie wird fortgeschrieben.
 * @property grundlinie zu speichernde Merkmale; `null` = Grundlinie bleibt (Befund oder nichts geändert).
 */
data class Bootbewertung(val befunde: List<Bootregel>, val update: Boolean, val grundlinie: Bootmerkmale?)

/**
 * **Bewertung rein** (N12):
 *
 * * immer: `deviceLocked` false ⇒ [Bootregel.ENTSPERRT], `verifiedBootState` ≠ VERIFIED ⇒
 *   [Bootregel.NICHT_VERIFIZIERT];
 * * gegen die Grundlinie: anderer `verifiedBootKey` ⇒ [Bootregel.SCHLUESSEL_GEWECHSELT]; ein Patchlevel kleiner als
 *   zuvor oder weggefallen ⇒ [Bootregel.PATCH_ZURUECK]; `verifiedBootHash` anders, ohne dass ein Patchlevel gestiegen
 *   ist ⇒ [Bootregel.HASH_OHNE_UPDATE] (der Hash ändert sich bei jedem OTA, dann ist der Wechsel erwartet).
 *
 * Die Grundlinie wird **nur ohne Befund** gesetzt bzw. fortgeschrieben (TOFU vertraut nur einem sauberen Stand);
 * zurückstellen lässt sie sich nur mit PIN ([BootintegritaetWaechter.uebernehmen]).
 */
object BootBewerter {
    private const val MONATSFORM_MAX: Long = 999_999L
    private const val TAGE_FAKTOR: Long = 100L

    fun bewerten(alt: Bootmerkmale?, ist: Bootmerkmale): Bootbewertung {
        val gestiegen = alt != null && gestiegen(alt, ist)
        val befunde = buildList {
            if (alt != null) addAll(vergleichen(alt, ist, gestiegen))
            if (!ist.gesperrt) add(Bootregel.ENTSPERRT)
            if (ist.zustand != Bootmerkmale.VERIFIZIERT) add(Bootregel.NICHT_VERIFIZIERT)
        }.sortedBy { it.ordinal }
        val sauber = befunde.isEmpty()
        val grundlinie = if (sauber && ist != alt) ist else null
        return Bootbewertung(befunde, update = sauber && gestiegen, grundlinie = grundlinie)
    }

    /** Regeln gegen die Grundlinie: Schlüsselwechsel, Patch-Rückgang, Hash-Wechsel ohne gestiegenen Patchlevel. */
    private fun vergleichen(alt: Bootmerkmale, ist: Bootmerkmale, gestiegen: Boolean): List<Bootregel> = buildList {
        if (alt.bootSchluessel != ist.bootSchluessel) add(Bootregel.SCHLUESSEL_GEWECHSELT)
        if (paare(alt, ist).any { (a, n) -> a != null && (n == null || patch(n) < patch(a)) }) {
            add(Bootregel.PATCH_ZURUECK)
        }
        if (alt.bootHash != ist.bootHash && !gestiegen) add(Bootregel.HASH_OHNE_UPDATE)
    }

    /** Mindestens ein Patchlevel ist gegenüber der Grundlinie gestiegen (OTA). */
    private fun gestiegen(alt: Bootmerkmale, ist: Bootmerkmale): Boolean =
        paare(alt, ist).any { (a, n) -> a != null && n != null && patch(n) > patch(a) }

    private fun paare(alt: Bootmerkmale, ist: Bootmerkmale): List<Pair<Long?, Long?>> = listOf(
        alt.osPatch to ist.osPatch,
        alt.vendorPatch to ist.vendorPatch,
        alt.bootPatch to ist.bootPatch,
    )

    /** Patchlevel vergleichbar: `JJJJMM` wird zu `JJJJMM00`, `JJJJMMTT` bleibt. */
    fun patch(wert: Long): Long = if (wert in 1..MONATSFORM_MAX) wert * TAGE_FAKTOR else wert
}

/**
 * **N12 Boot-Integrität** (Wächter `BOOT_INTEGRITAET`, TOFU wie GrapheneOS Auditor): Leser (`:waechter`, frische
 * Attestierung je Lauf über `:daten/Bootattestierung`) → [BootBewerter] → Grundlinie ([Bootgrundlinienablage]) →
 * Protokollzeile (ZUSTAND) und [Mitteilung]. Lauf: Dienststart (also je Boot) und 6-h-Takt (Anker `Waechterbereich`).
 *
 * Keine neue Ereignisart (die Arten sind Nutzerentscheidung): Befunde stehen als ZUSTAND im Protokoll, WARNUNG und
 * GEFAHR zusätzlich als [Mitteilung] über [mitteilen] – Muster [PatchstandWaechter]. Ein unveränderter Befund wird
 * nicht in jedem Takt erneut gemeldet (Merkmal in der Wächter-Gesundheit). Im Protokoll stehen Boot-Schlüssel und
 * Boot-Hash nur als Prüfwert (16 Zeichen), nie roh.
 *
 * **W-07:** nicht attestierbar, Kette ungültig oder Grundlinie unlesbar ⇒ **Ausfall**, nie Erfolg.
 */
class BootintegritaetWaechter(
    private val leser: WaechterLeser<Integritaetsprobe>,
    private val ablage: Bootgrundlinienablage,
    private val u: Waechterumgebung,
    private val mitteilen: (Mitteilung) -> Unit,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.BOOT_INTEGRITAET

    override fun laufen(): Laufbericht {
        val p = runCatching { leser.lesen() }.getOrNull()
        val ist = p?.merkmale
        val alt = runCatching { ablage.lesen() }
        return when {
            p == null -> u.ausfall(waechter, "Boot-Integrität nicht lesbar")
            ist == null -> u.ausfall(waechter, "Boot-Integrität nicht attestierbar (${p.fehler ?: "ohne Grund"})")
            alt.isFailure -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(ist, alt.getOrNull())
        }
    }

    private fun bewerten(ist: Bootmerkmale, alt: Bootgrundlinie?): Laufbericht {
        val b = BootBewerter.bewerten(alt?.merkmale, ist)
        val gespeichert = b.grundlinie?.let { ablage.schreiben(Bootgrundlinie(it, u.uhr.wandMs())).isSuccess } ?: true
        when {
            alt == null && b.grundlinie != null -> u.zustand(waechter, "Grundlinie gesetzt: ${kurz(ist)}")
            b.update && alt != null -> u.zustand(
                waechter,
                "Systemupdate erkannt, Grundlinie fortgeschrieben: ${patches(alt.merkmale)} → ${patches(ist)}, " +
                    "Boot-Hash ${pw(alt.merkmale.bootHash)} → ${pw(ist.bootHash)}",
            )
        }
        val meldungen = befundeMelden(b.befunde, ist, alt?.merkmale)
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        val text = "Boot ${ist.zustand}, gesperrt ${ist.gesperrt}, Befunde ${b.befunde.joinToString { it.name }}, " +
            "Grundlinie ${if (alt == null) "neu" else "vorhanden"}"
        return Laufbericht(waechter, text, meldungen)
    }

    /** Je neuer Befundlage eine Protokollzeile und je Regel eine Mitteilung; unverändert ⇒ still. */
    private fun befundeMelden(befunde: List<Bootregel>, ist: Bootmerkmale, alt: Bootmerkmale?): Int {
        val merkmal = if (befunde.isEmpty()) null else "${befunde.joinToString(",") { it.name }}|${kurz(ist)}"
        val neu = merkmal != u.gesundheit.gemeldet(waechter)
        // Das Merkmal wird vor den Meldungen gemerkt (ein Absturz dazwischen meldet nicht doppelt).
        if (neu) u.gesundheit.gemeldetSetzen(waechter, merkmal)
        if (!neu || merkmal == null) return 0
        val vergleich = alt?.let { " (Grundlinie: ${kurz(it)})" }.orEmpty()
        u.zustand(waechter, "${befunde.joinToString { it.titel }}: ${kurz(ist)}$vergleich")
        befunde.forEach { r ->
            mitteilen(
                Mitteilung(
                    r.stufe,
                    "$SCHLUESSEL_PRAEFIX${r.name.lowercase()}",
                    r.titel,
                    r.text,
                    detail = kurz(ist),
                    ziel = Meldeziel.waechter(waechter.name),
                    aktion = "Ansehen",
                ),
            )
        }
        return befunde.size
    }

    override val uebernehmbar: Boolean get() = true

    /**
     * Grundlinie = Ist (nur nach frischer PIN, `Waechterbereich.uebernehmen`): nach einem bewusst eingespielten
     * Fremd-OS oder einem gewollten Downgrade. Absolute Befunde (entsperrt, nicht verifiziert) bleiben bestehen und
     * werden im nächsten Lauf erneut gemeldet. Nicht attestierbar ⇒ `false`.
     */
    override fun uebernehmen(nachweis: String): Boolean {
        val ist = runCatching { leser.lesen() }.getOrNull()?.merkmale ?: return false
        val ok = runCatching { ablage.schreiben(Bootgrundlinie(ist, u.uhr.wandMs())).isSuccess }.getOrDefault(false)
        if (ok) {
            u.gesundheit.gemeldetSetzen(waechter, null)
            u.zustand(waechter, "Grundlinie übernommen ($nachweis): ${kurz(ist)}")
        }
        return ok
    }

    private companion object {
        const val SCHLUESSEL_PRAEFIX: String = "boot_"

        /** Prüfwert (16 Zeichen, gerätelokal gesalzen) statt Rohwert; `–` = nicht geliefert. */
        fun pw(roh: String?): String = roh?.let { pruefwert(it) } ?: "–"

        fun patches(m: Bootmerkmale): String =
            "OS ${m.osPatch ?: "–"}, Vendor ${m.vendorPatch ?: "–"}, Boot ${m.bootPatch ?: "–"}"

        fun kurz(m: Bootmerkmale): String =
            "Boot-Schlüssel ${pw(m.bootSchluessel)}, gesperrt ${if (m.gesperrt) "ja" else "nein"}, ${m.zustand}, " +
                "Boot-Hash ${pw(m.bootHash)}, ${patches(m)}"
    }
}
