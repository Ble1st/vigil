package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import kotlin.math.abs

// ---------------------------------------------------------------------------------------------------------------
// F3 Sicherheitspatch-Wächter (`Build.VERSION.SECURITY_PATCH`)
// ---------------------------------------------------------------------------------------------------------------

/**
 * Eine Messung: Rohwert von `Build.VERSION.SECURITY_PATCH` ([patch], `null`/leer = nicht lesbar), Wanduhr,
 * `elapsedRealtime` und Netzzeit (`null` = keine). Die Wanduhr ist nicht vertrauenswürdig – [netzMs] dient der
 * Gegenprobe, die Hochwassermarke kommt über den Wächter. [update]: N16, wartendes Systemupdate.
 */
data class Patchprobe(
    val patch: String?,
    val wandMs: Long,
    val laufMs: Long,
    val netzMs: Long?,
    val update: Updatestand = Updatestand.KEINS,
)

/** Patchdatum `JJJJ-MM-TT` als Tage seit 1970-01-01 (rein, ohne `java.time`). */
object Patchdatum {
    private val FORMAT = Regex("""(\d{4})-(\d{2})-(\d{2})""")

    /** Frühestes glaubhaftes Jahr (Android 1.0); Platzhalter wie `1970-01-01` zählen als nicht lesbar. */
    private const val ERSTES_JAHR = 2008
    private const val LETZTES_JAHR = 2999

    // Kalenderrechnung (Howard Hinnants „days from civil“): März als erster Monat, 400-Jahre-Zyklus.
    private const val MONATE = 12
    private const val FEBRUAR = 2
    private const val TAGE_MARZ_VERSATZ = 3
    private const val TAGE_JAN_FEB_VERSATZ = 9
    private const val ZYKLUS_JAHRE = 400
    private const val JAHRHUNDERT = 100
    private const val SCHALTJAHR = 4
    private const val JAHR_TAGE = 365
    private const val MONATSFAKTOR = 153
    private const val MONATSVERSATZ = 2
    private const val MONATSTEILER = 5
    private const val TAGE_SCHALT = 29
    private const val TAGE_FEB = 28
    private const val TAGE_KURZ = 30
    private const val TAGE_LANG = 31
    private val KURZE_MONATE = setOf(4, 6, 9, 11)
    private const val ZYKLUS_TAGE = 146_097L
    private const val EPOCHE_VERSATZ = 719_468L

    /** Tage seit Epoche; `null` bei Fehlformat, unmöglichem Datum oder Platzhalter. */
    fun tage(text: String?): Long? {
        val (jahr, monat, tag) = FORMAT.matchEntire(text?.trim().orEmpty())?.destructured ?: return null
        val j = jahr.toInt()
        val mo = monat.toInt()
        val d = tag.toInt()
        val gueltig = j in ERSTES_JAHR..LETZTES_JAHR && mo in 1..MONATE && d in 1..monatstage(j, mo)
        return if (gueltig) tageSeitEpoche(j, mo, d) else null
    }

    private fun tageSeitEpoche(j: Int, mo: Int, d: Int): Long {
        val y = if (mo <= FEBRUAR) j - 1 else j
        val era = Math.floorDiv(y, ZYKLUS_JAHRE)
        val yoe = y - era * ZYKLUS_JAHRE
        val versatz = if (mo > FEBRUAR) -TAGE_MARZ_VERSATZ else TAGE_JAN_FEB_VERSATZ
        val doy = (MONATSFAKTOR * (mo + versatz) + MONATSVERSATZ) / MONATSTEILER + d - 1
        val doe = yoe * JAHR_TAGE + yoe / SCHALTJAHR - yoe / JAHRHUNDERT + doy
        return era * ZYKLUS_TAGE + doe - EPOCHE_VERSATZ
    }

    private fun monatstage(j: Int, m: Int): Int = when (m) {
        FEBRUAR -> if (j % SCHALTJAHR == 0 && (j % JAHRHUNDERT != 0 || j % ZYKLUS_JAHRE == 0)) TAGE_SCHALT else TAGE_FEB
        in KURZE_MONATE -> TAGE_KURZ
        else -> TAGE_LANG
    }
}

/** Was sich gegenüber dem zuletzt gesehenen Patchstand geändert hat. */
enum class Patchwechsel { ERSTER, UNVERAENDERT, UPDATE, ZURUECK }

/**
 * Bewertung rein (PU-Muster der Uhr): Alter des Patchstands gegen eine **fest einkodierte** Schwelle und der Wechsel
 * gegenüber dem letzten Stand.
 *
 * * Älter als [HINWEIS_TAGE] ⇒ HINWEIS; älter als [WARNUNG_TAGE] ⇒ WARNUNG – aber nur, wenn die Zeit gestützt ist
 *   (Netzzeit stimmt innerhalb [NETZ_SPIELRAUM_MS] mit der Wanduhr); sonst bleibt es HINWEIS (die Uhr ist nicht
 *   vertrauenswürdig, nie eine Reaktion).
 * * Ein **Zurücksetzen** des Patchstands (neuer Wert älter als der gemerkte) ist verdächtig (Rollback) ⇒ WARNUNG,
 *   unabhängig von der Uhr; ein Update ist ein HINWEIS.
 */
object PatchstandBewerter {
    const val HINWEIS_TAGE: Long = 120L
    const val WARNUNG_TAGE: Long = 240L
    const val NETZ_SPIELRAUM_MS: Long = 5 * 60_000L
    const val TAG_MS: Long = 24 * 60 * 60_000L

    fun wechsel(altTage: Long?, neuTage: Long): Patchwechsel = when {
        altTage == null -> Patchwechsel.ERSTER
        neuTage > altTage -> Patchwechsel.UPDATE
        neuTage < altTage -> Patchwechsel.ZURUECK
        else -> Patchwechsel.UNVERAENDERT
    }

    /** Alter in vollen Tagen gegen [jetztMs] (Hochwassermarke eingerechnet); negativ = Patch liegt „in der Zukunft“. */
    fun alterTage(patchTage: Long, jetztMs: Long): Long = Math.floorDiv(jetztMs, TAG_MS) - patchTage

    /** Ist die Zeit durch eine übereinstimmende Netzzeit gestützt? */
    fun gestuetzt(p: Patchprobe): Boolean = p.netzMs != null && abs(p.netzMs - p.wandMs) <= NETZ_SPIELRAUM_MS

    fun stufe(alterTage: Long, gestuetzt: Boolean): Meldestufe? = when {
        alterTage > WARNUNG_TAGE -> if (gestuetzt) Meldestufe.WARNUNG else Meldestufe.HINWEIS
        alterTage > HINWEIS_TAGE -> Meldestufe.HINWEIS
        else -> null
    }
}

/**
 * Gemerkter Zustand des Wächters, abgelegt im **Merkmal** der Wächter-Gesundheit (`Gesundheit.gemeldet`; kein
 * eigener Speicher): letzter Patchstand und die zuletzt gemeldete Alters-Meldung (Stufe und Woche – wöchentlich
 * entprellt, Hersteller liefern Patches teils spät); N16: der zuletzt gemeldete Update-Stand ([update]: Stufe und
 * Eingang, `x` = nicht lesbar, `null` = keins).
 */
data class Patchmerkmal(val patch: String?, val alter: String?, val update: String? = null) {
    fun text(): String = listOfNotNull(patch?.let { "$P$it" }, alter?.let { "$A$it" }, update?.let { "$U$it" })
        .joinToString(TRENNER)

    companion object {
        private const val P = "p="
        private const val A = "a="
        private const val U = "u="
        private const val TRENNER = "|"

        fun lesen(text: String?): Patchmerkmal {
            val teile = text.orEmpty().split(TRENNER)
            return Patchmerkmal(
                patch = teile.firstOrNull { it.startsWith(P) }?.removePrefix(P),
                alter = teile.firstOrNull { it.startsWith(A) }?.removePrefix(A),
                update = teile.firstOrNull { it.startsWith(U) }?.removePrefix(U),
            )
        }
    }
}

/**
 * **F3 Sicherheitspatch** (Plan F3): Leser ([WaechterLeser] in `:waechter`) → Bewerter → Befund und Mitteilung.
 * Lauf: Dienststart und 6-h-Takt (Anker `Waechterbereich`). Kein neues Ereignis (die Ereignisarten sind
 * Nutzerentscheidung): der Befund steht als ZUSTAND im Protokoll und Wochenbericht, WARNUNGEN zusätzlich als
 * [Mitteilung] über [mitteilen]; HINWEIS postet nie (E-59).
 *
 * **W-07:** Ist der Patchstand nicht lesbar oder kein gültiges Datum, ist das ein **Ausfall**, nie ein Erfolg.
 *
 * **N16 Systemupdate:** Ein wartendes Update (`getPendingSystemUpdate`, Anstoß auch durch `onSystemUpdatePending`)
 * steht als ZUSTAND „Systemupdate wartet seit <Datum>“ (HINWEIS, einmal je Eingang); wartet es 30 Tage oder länger
 * bei gestützter Zeit, folgt einmal eine WARNUNG samt [Mitteilung] ([SystemupdateBewerter]). Ist der Update-Stand
 * nicht lesbar, steht das einmal als Zustand – der Patchstand bleibt die Hauptmessung, kein Ausfall.
 *
 * @param marke Hochwassermarke (`Uhrstand.markeMs`; `null` = unbekannt): die Zeit ist `max(Wanduhr, Marke)`, eine
 *   zurückgestellte Uhr lässt den Patch nicht jünger erscheinen. Eine Marke nicht lesbar ⇒ nur Wanduhr.
 */
class PatchstandWaechter(
    private val leser: WaechterLeser<Patchprobe>,
    private val marke: () -> Long?,
    private val u: Waechterumgebung,
    private val mitteilen: (Mitteilung) -> Unit,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.PATCHSTAND

    override fun laufen(): Laufbericht {
        val p = runCatching { leser.lesen() }.getOrNull()
        val tage = p?.let { Patchdatum.tage(it.patch) }
        return when {
            p == null -> u.ausfall(waechter, "Sicherheitspatch nicht lesbar")
            tage == null -> u.ausfall(waechter, "Sicherheitspatch kein gültiges Datum („${roh(p)}“)")
            else -> bewerten(p, tage)
        }
    }

    private fun roh(p: Patchprobe): String = p.patch.orEmpty().take(MAX_ROH)

    private fun bewerten(p: Patchprobe, tage: Long): Laufbericht {
        val patch = p.patch.orEmpty().trim()
        val alt = Patchmerkmal.lesen(u.gesundheit.gemeldet(waechter))
        val wechsel = PatchstandBewerter.wechsel(Patchdatum.tage(alt.patch), tage)
        val jetztMs = maxOf(p.wandMs, runCatching(marke).getOrNull() ?: p.wandMs)
        val alter = PatchstandBewerter.alterTage(tage, jetztMs)
        val stufe = PatchstandBewerter.stufe(alter, PatchstandBewerter.gestuetzt(p))
        val woche = Math.floorDiv(jetztMs, WOCHE_MS)
        val alterMerkmal = stufe?.let { "${it.name}@$woche" }
        val meldeAlter = alterMerkmal != null && alterMerkmal != alt.alter
        val update = updateMerkmal(p, jetztMs)
        // Der Stand wird vor den Meldungen gemerkt (ein Absturz dazwischen meldet nicht doppelt).
        u.gesundheit.gemeldetSetzen(waechter, Patchmerkmal(patch, alterMerkmal, update).text())
        var meldungen = if (update != alt.update) updateMelden(p, jetztMs, alt.update) else 0
        if (wechsel == Patchwechsel.UPDATE || wechsel == Patchwechsel.ZURUECK) {
            meldungen += wechselMelden(wechsel, alt.patch.orEmpty(), patch, p)
        }
        if (meldeAlter && stufe != null) {
            meldungen += alterMelden(stufe, patch, alter, p)
        }
        u.gesundheit.erfolg(waechter)
        val text = "Sicherheitspatch $patch, Alter $alter Tage, Wechsel ${wechsel.name}, " +
            "Netzzeit ${p.netzMs != null}, Update ${updateKurz(p.update)}"
        return Laufbericht(waechter, text, meldungen)
    }

    /** N16: Merkmal des Update-Stands – Stufe und Eingang, `x` = nicht lesbar, `null` = keins wartet. */
    private fun updateMerkmal(p: Patchprobe, jetztMs: Long): String? {
        val seit = p.update.seitMs
        return when {
            !p.update.lesbar -> UPDATE_UNLESBAR
            seit == null -> null
            else -> "${updateStufe(p, seit, jetztMs).name}@$seit"
        }
    }

    private fun updateStufe(p: Patchprobe, seit: Long, jetztMs: Long): Meldestufe =
        SystemupdateBewerter.stufe(SystemupdateBewerter.wartetTage(seit, jetztMs), PatchstandBewerter.gestuetzt(p))

    private fun updateKurz(s: Updatestand): String = when {
        !s.lesbar -> "nicht lesbar"
        s.seitMs == null -> "keins"
        else -> "wartet seit ${Kalendertag.text(s.seitMs)}"
    }

    /** N16: Zustandszeile zum geänderten Update-Stand, bei WARNUNG zusätzlich die Mitteilung. */
    private fun updateMelden(p: Patchprobe, jetztMs: Long, vorher: String?): Int {
        val seit = p.update.seitMs
        when {
            !p.update.lesbar -> zeile("Systemupdate-Stand nicht lesbar (getPendingSystemUpdate)", p)
            seit == null -> {
                if (vorher == null || vorher == UPDATE_UNLESBAR) return 0
                zeile("Systemupdate wartet nicht mehr (installiert oder zurückgezogen)", p)
            }
            else -> updateWartet(p, seit, jetztMs)
        }
        return 1
    }

    private fun updateWartet(p: Patchprobe, seit: Long, jetztMs: Long) {
        val tage = SystemupdateBewerter.wartetTage(seit, jetztMs)
        val datum = Kalendertag.text(seit)
        val art = if (p.update.sicherheit == true) "Sicherheitsupdate" else "Systemupdate"
        val zeitHinweis = if (PatchstandBewerter.gestuetzt(p)) "" else " (Uhr nicht durch Netzzeit bestätigt)"
        zeile("$art wartet seit $datum ($tage Tage)$zeitHinweis", p)
        if (updateStufe(p, seit, jetztMs) == Meldestufe.WARNUNG) {
            mitteilen(
                Mitteilung(
                    Meldestufe.WARNUNG,
                    SCHLUESSEL_UPDATE,
                    "$art wartet seit $tage Tagen",
                    "Seit $datum liegt ein $art bereit, das noch nicht installiert ist. Installieren Sie es in den " +
                        "Systemeinstellungen (System › Softwareupdates).",
                    ziel = Meldeziel.waechter(waechter.name),
                    aktion = "Ansehen",
                ),
            )
        }
    }

    private fun wechselMelden(w: Patchwechsel, alt: String, neu: String, p: Patchprobe): Int {
        val zurueck = w == Patchwechsel.ZURUECK
        val text = if (zurueck) {
            "Sicherheitspatch zurückgesetzt: $alt → $neu – ein älterer Patchstand ist verdächtig (Rollback)"
        } else {
            "Sicherheitspatch aktualisiert: $alt → $neu"
        }
        zeile(text, p)
        if (zurueck) {
            mitteilen(
                Mitteilung(
                    Meldestufe.WARNUNG,
                    SCHLUESSEL_ROLLBACK,
                    "Sicherheitspatch zurückgesetzt",
                    "Der Sicherheitspatch des Geräts ist älter als zuvor ($alt → $neu). Ein Zurücksetzen auf " +
                        "einen älteren Stand ist verdächtig, wenn Sie kein Zurücksetzen beauftragt haben.",
                    ziel = Meldeziel.waechter(waechter.name),
                    aktion = "Ansehen",
                ),
            )
        }
        return 1
    }

    private fun alterMelden(stufe: Meldestufe, patch: String, alter: Long, p: Patchprobe): Int {
        val zeitHinweis = if (PatchstandBewerter.gestuetzt(p)) "" else " (Uhr nicht durch Netzzeit bestätigt)"
        zeile("Sicherheitspatch $patch ist $alter Tage alt$zeitHinweis", p)
        if (stufe != Meldestufe.HINWEIS) {
            mitteilen(
                Mitteilung(
                    stufe,
                    SCHLUESSEL_ALTER,
                    "Sicherheitspatch veraltet",
                    "Der Sicherheitspatch des Geräts ($patch) ist $alter Tage alt. Prüfen Sie in den " +
                        "Systemeinstellungen, ob ein Systemupdate bereitsteht.",
                    ziel = Meldeziel.waechter(waechter.name),
                    aktion = "Ansehen",
                ),
            )
        }
        return 1
    }

    private fun zeile(text: String, p: Patchprobe) = u.befund(
        Waechterbefund(waechter.titel, Befundart.ZUSTAND, text, p.wandMs, p.laufMs),
    )

    private companion object {
        const val MAX_ROH: Int = 24
        const val WOCHE_MS: Long = 7 * PatchstandBewerter.TAG_MS
        const val SCHLUESSEL_ALTER: String = "patchstand_alt"
        const val SCHLUESSEL_ROLLBACK: String = "patchstand_zurueck"
        const val SCHLUESSEL_UPDATE: String = "patchstand_update"
        const val UPDATE_UNLESBAR: String = "x"
    }
}
