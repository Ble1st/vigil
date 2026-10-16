package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe

// ---------------------------------------------------------------------------------------------------------------
// N16 Systemupdate-Hinweis (Rest von F3): `DevicePolicyManager.getPendingSystemUpdate` im Patchstand-Wächter
// ---------------------------------------------------------------------------------------------------------------

/**
 * Stand von `getPendingSystemUpdate` (API 26, Device Owner): [seitMs] = Wanduhr, seit der Android das Update kennt
 * (`SystemUpdateInfo.receivedTime`; `null` = keins wartet), [sicherheit] = enthält laut Android einen
 * Sicherheitspatch (`null` = unbekannt). [lesbar] `false` = der Aufruf scheiterte.
 */
data class Updatestand(val seitMs: Long?, val sicherheit: Boolean? = null, val lesbar: Boolean = true) {
    companion object {
        val KEINS: Updatestand = Updatestand(null)
        val UNLESBAR: Updatestand = Updatestand(null, lesbar = false)
    }
}

/**
 * Bewertung rein: Ein wartendes Update ist ein **HINWEIS** (nur Zustand, postet nie); wartet es **[WARNUNG_TAGE]
 * Tage oder länger** und ist die Zeit gestützt (Netzzeit, wie beim Patchalter), ist es eine **WARNUNG** (zusätzlich
 * Mitteilung). Die Wartezeit rechnet gegen `max(Wanduhr, Hochwassermarke)`; ein „Eingang in der Zukunft“ zählt 0 Tage.
 */
object SystemupdateBewerter {
    const val WARNUNG_TAGE: Long = 30L

    fun wartetTage(seitMs: Long, jetztMs: Long): Long =
        maxOf(0L, Math.floorDiv(jetztMs - seitMs, PatchstandBewerter.TAG_MS))

    fun stufe(wartetTage: Long, gestuetzt: Boolean): Meldestufe =
        if (wartetTage >= WARNUNG_TAGE && gestuetzt) Meldestufe.WARNUNG else Meldestufe.HINWEIS
}

/** Kalendertag `JJJJ-MM-TT` (UTC) aus Millisekunden seit 1970 – rein, ohne `java.time` (Umkehrung von [Patchdatum]). */
object Kalendertag {
    // Howard Hinnants „civil from days“: März als erster Monat, 400-Jahre-Zyklus.
    private const val EPOCHE_VERSATZ = 719_468L
    private const val ZYKLUS_TAGE = 146_097L
    private const val ZYKLUS_JAHRE = 400L
    private const val VIER_JAHRE_TAGE = 1_460L
    private const val JAHRHUNDERT_TAGE = 36_524L
    private const val ZYKLUS_REST_TAGE = 146_096L
    private const val JAHR_TAGE = 365L
    private const val SCHALTJAHR = 4L
    private const val JAHRHUNDERT = 100L
    private const val MONATSFAKTOR = 153L
    private const val MONATSTEILER = 5L
    private const val JANUAR_INDEX = 10L
    private const val MAERZ_VERSATZ = 3L
    private const val JANUAR_VERSATZ = 9L
    private const val FEBRUAR = 2L
    private const val ZWEISTELLIG = 10L

    fun text(ms: Long): String {
        val z = Math.floorDiv(ms, PatchstandBewerter.TAG_MS) + EPOCHE_VERSATZ
        val era = Math.floorDiv(z, ZYKLUS_TAGE)
        val doe = z - era * ZYKLUS_TAGE
        val yoe = (doe - doe / VIER_JAHRE_TAGE + doe / JAHRHUNDERT_TAGE - doe / ZYKLUS_REST_TAGE) / JAHR_TAGE
        val doy = doe - (JAHR_TAGE * yoe + yoe / SCHALTJAHR - yoe / JAHRHUNDERT)
        val mp = (MONATSTEILER * doy + 2) / MONATSFAKTOR
        val tag = doy - (MONATSFAKTOR * mp + 2) / MONATSTEILER + 1
        val monat = if (mp < JANUAR_INDEX) mp + MAERZ_VERSATZ else mp - JANUAR_VERSATZ
        val jahr = yoe + era * ZYKLUS_JAHRE + if (monat <= FEBRUAR) 1 else 0
        return "$jahr-${zwei(monat)}-${zwei(tag)}"
    }

    private fun zwei(n: Long): String = if (n < ZWEISTELLIG) "0$n" else "$n"
}
