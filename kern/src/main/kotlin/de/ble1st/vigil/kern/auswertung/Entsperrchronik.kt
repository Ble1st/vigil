package de.ble1st.vigil.kern.auswertung

import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag
import de.ble1st.vigil.kern.waechter.Sicherheitstag

/** Was am Sperrbildschirm geschah (aus den drei Keyguard-Tags des Sicherheitsprotokolls). */
enum class Entsperrart { ENTSPERRT, VERSUCH_OK, VERSUCH_FEHLGESCHLAGEN, GESPERRT }

/**
 * Methode eines Entsperrversuchs laut `TAG_KEYGUARD_DISMISS_AUTH_ATTEMPT` Feld [1] („strength“): SDK-Doku
 * `SecurityLog` (compileSdk 37): **1 = starke Methode** (Displaysperre: PIN, Muster, Passwort), **0 = sonst** –
 * AOSP `DevicePolicyManagerService.reportSuccessful/FailedBiometricAttempt` schreibt 0. Ein Wert 2 kommt in der Doku
 * nicht vor; alles außer 0/1 heißt [UNBEKANNT]. `TAG_KEYGUARD_DISMISSED` trägt keine Methode – Vigil übernimmt die
 * Methode eines erfolgreichen Versuchs kurz davor ([Entsperrchronik.ZUORDNUNG_MS]).
 */
enum class Entsperrmethode { PIN, BIOMETRIE, UNBEKANNT }

/** Ein Eintrag der Entsperr-Chronik (`:daten/EntsperrSpeicher`, `waechter/entsperrungen.json`). */
data class Entsperrung(val wandMs: Long, val art: Entsperrart, val methode: Entsperrmethode = Entsperrmethode.UNBEKANNT)

/**
 * Ein Tag der Chronik (Ortszeit): Entsperrungen, Fehlversuche, erste/letzte Entsperrung, davon nachts (23–6 Uhr).
 *
 * @property tag Tagesnummer in Ortszeit (Tage seit 1970-01-01, wie `LocalDate.toEpochDay`).
 */
data class Entsperrtag(
    val tag: Long,
    val entsperrungen: Int,
    val fehlversuche: Int,
    val ersteMs: Long?,
    val letzteMs: Long?,
    val nachts: Int,
    val eintraege: List<Entsperrung>,
)

/**
 * **Entsperr-Chronik** (Auswerter des Sicherheitsprotokolls #9) – rein. Quelle sind die drei Keyguard-Tags, die der
 * Wächter `SICHERHEITSPROTOKOLL` schon sichert (die Tag → Stufe-Tabelle bleibt unberührt, diese Tags sind dort
 * Alltag): `KEYGUARD_DISMISSED` = entsperrt, `KEYGUARD_DISMISS_AUTH_ATTEMPT` = Versuch (Feld [0] 1 = ok, 0 =
 * fehlgeschlagen), `KEYGUARD_SECURED` = gesperrt.
 *
 * **Fenster statt Löschfunktion:** jedes Schreiben behält nur [AUFBEWAHRUNG_TAGE] Tage und höchstens
 * [HOECHST_EINTRAEGE] Einträge (die neuesten). Die Ortszeit kommt als Versatz von außen ([versatzMs]), weil `:kern`
 * kein `java.time` kennt.
 */
object Entsperrchronik {
    const val AUFBEWAHRUNG_TAGE: Int = 30
    const val HOECHST_EINTRAEGE: Int = 3_000
    const val TAG_MS: Long = 24L * 60 * 60 * 1000
    const val AUFBEWAHRUNG_MS: Long = AUFBEWAHRUNG_TAGE * TAG_MS
    private const val STUNDE_MS: Long = 60L * 60 * 1000
    private const val NS_JE_MS: Long = 1_000_000L

    /** Nachts = ab [NACHT_AB] Uhr bis vor [NACHT_BIS] Uhr (Ortszeit); hervorgehoben auf der Seite. */
    const val NACHT_AB: Int = 23
    const val NACHT_BIS: Int = 6

    /** Ein erfolgreicher Versuch höchstens so lange vor `KEYGUARD_DISMISSED` gibt diesem seine Methode. */
    const val ZUORDNUNG_MS: Long = 10_000L

    /** Sicherheitsprotokoll-Eintrag → Chronik-Eintrag; `null` = kein Keyguard-Tag (alles andere bleibt draußen). */
    fun aus(e: Sicherheitslogeintrag): Entsperrung? {
        val t = e.zeitNs / NS_JE_MS
        return when (e.tag) {
            Sicherheitstag.KEYGUARD_DISMISSED.nummer -> Entsperrung(t, Entsperrart.ENTSPERRT)
            Sicherheitstag.KEYGUARD_SECURED.nummer -> Entsperrung(t, Entsperrart.GESPERRT)
            Sicherheitstag.KEYGUARD_DISMISS_AUTH_ATTEMPT.nummer -> {
                val ok = when (zahl(e.daten.getOrNull(0))) {
                    1L -> Entsperrart.VERSUCH_OK
                    0L -> Entsperrart.VERSUCH_FEHLGESCHLAGEN
                    else -> return null
                }
                Entsperrung(t, ok, methode(e.daten.getOrNull(1)))
            }
            else -> null
        }
    }

    /** Feld „strength“: 1 = PIN/Muster/Passwort, 0 = Biometrie, sonst unbekannt. */
    fun methode(wert: String?): Entsperrmethode = when (zahl(wert)) {
        1L -> Entsperrmethode.PIN
        0L -> Entsperrmethode.BIOMETRIE
        else -> Entsperrmethode.UNBEKANNT
    }

    /**
     * Neue Einträge zu den alten legen: doppelte (gleiche Zeit, Art, Methode – das Sicherheitsprotokoll kann
     * denselben Eintrag nach einem Neustart noch einmal liefern) fallen weg, `ENTSPERRT` bekommt die Methode des
     * erfolgreichen Versuchs kurz davor, dann das Fenster. Ergebnis zeitlich aufsteigend.
     */
    fun aufnehmen(alt: List<Entsperrung>, neu: List<Entsperrung>, jetztMs: Long): List<Entsperrung> {
        val alle = (alt + neu).distinct().sortedWith(compareBy<Entsperrung> { it.wandMs }.thenBy { it.art.ordinal })
        var letzterOk: Entsperrung? = null
        val zugeordnet = alle.map { e ->
            when {
                e.art == Entsperrart.VERSUCH_OK -> e.also { letzterOk = it }
                e.art == Entsperrart.ENTSPERRT && e.methode == Entsperrmethode.UNBEKANNT -> {
                    val ok = letzterOk
                    if (ok != null && e.wandMs - ok.wandMs in 0..ZUORDNUNG_MS) e.copy(methode = ok.methode) else e
                }
                else -> e
            }
        }
        return beschneiden(zugeordnet.distinct(), jetztMs)
    }

    /**
     * Fenster: nichts älter als [AUFBEWAHRUNG_TAGE] Tage, nichts jenseits von „jetzt + 1 Tag“, die neuesten
     * [HOECHST_EINTRAEGE].
     */
    fun beschneiden(eintraege: List<Entsperrung>, jetztMs: Long): List<Entsperrung> =
        eintraege.filter { it.wandMs in (jetztMs - AUFBEWAHRUNG_MS)..(jetztMs + TAG_MS) }
            .sortedBy { it.wandMs }
            .takeLast(HOECHST_EINTRAEGE)

    /** Nachts (Ortszeit 23–6 Uhr)? */
    fun nachts(wandMs: Long, versatzMs: (Long) -> Long): Boolean {
        val stunde = ((wandMs + versatzMs(wandMs)).mod(TAG_MS) / STUNDE_MS).toInt()
        return stunde >= NACHT_AB || stunde < NACHT_BIS
    }

    /** Tagesnummer in Ortszeit. */
    fun tag(wandMs: Long, versatzMs: (Long) -> Long): Long = (wandMs + versatzMs(wandMs)).floorDiv(TAG_MS)

    /**
     * Tagesübersicht, neuester Tag zuerst; [versatzMs] = Versatz der Ortszeit zu UTC im jeweiligen Augenblick
     * (Sommerzeit). Entsperrungen = `ENTSPERRT`, Fehlversuche = fehlgeschlagene Versuche.
     */
    fun tage(eintraege: List<Entsperrung>, versatzMs: (Long) -> Long): List<Entsperrtag> =
        eintraege.sortedBy { it.wandMs }.groupBy { tag(it.wandMs, versatzMs) }.map { (tag, liste) ->
            val entsperrt = liste.filter { it.art == Entsperrart.ENTSPERRT }
            Entsperrtag(
                tag = tag,
                entsperrungen = entsperrt.size,
                fehlversuche = liste.count { it.art == Entsperrart.VERSUCH_FEHLGESCHLAGEN },
                ersteMs = entsperrt.firstOrNull()?.wandMs,
                letzteMs = entsperrt.lastOrNull()?.wandMs,
                nachts = entsperrt.count { nachts(it.wandMs, versatzMs) },
                eintraege = liste,
            )
        }.sortedByDescending { it.tag }

    private fun zahl(wert: String?): Long? = wert?.trim()?.toLongOrNull()
}
