package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.ereignis.TEXT

// ---------------------------------------------------------------------------------------------------------------
// Tracker-Scan je App (16.10.2026)
// ---------------------------------------------------------------------------------------------------------------

/** Ergebnis eines APK-Scans (Port [Trackerscanner], in `:waechter` die APK als Zip). */
sealed interface Scanergebnis {
    /** Gelesen; [ids] = gefundene Signaturen ([Trackerliste]), leer = keine bekannte Bibliothek. */
    data class Gefunden(val ids: Set<String>) : Scanergebnis

    /** Über [Trackerscan.MAX_BYTES] – bewusst nicht geprüft (sichtbar, nie „keine Tracker“). */
    data object ZuGross : Scanergebnis

    /** Zeitgrenze [Trackerscanner.scannen] `bisLaufMs` erreicht – Abbruch, später weiter. */
    data object Zeitende : Scanergebnis

    /** APK oder DEX nicht lesbar ([grund] ohne Pfad oder Inhalt). */
    data class Unlesbar(val grund: String) : Scanergebnis
}

/** Port: die APK(s) einer App öffnen und die DEX-Typtabellen gegen die [Trackerliste] prüfen (`:waechter`). */
fun interface Trackerscanner {
    /** @param bisLaufMs `elapsedRealtime`, ab dem der Scan mit [Scanergebnis.Zeitende] abbricht. */
    fun scannen(app: App, bisLaufMs: Long): Scanergebnis
}

/** Stand eines Pakets im Zwischenspeicher. [fertig] = gilt bis zum nächsten Update (kein erneuter Scan). */
enum class Scanstatus(val kurz: String, val fertig: Boolean) {
    GEPRUEFT("O", true),
    ZU_GROSS("G", true),

    /** Auch mit der Einzelfrist nicht fertig geworden – wie [ZU_GROSS] sichtbar „nicht geprüft“. */
    ZEITLIMIT("Z", true),

    /** Nicht lesbar – jeder Lauf versucht es erneut. */
    UNLESBAR("F", false),

    /** Noch nicht gescannt (Inventur verteilt über mehrere Läufe, oder Zeitbudget des Laufs erschöpft). */
    AUSSTEHEND("A", false),
}

/**
 * Zwischenspeicher je Paket (in `Grundlinie.namen`): `k=<Schlüssel>|s=<Status>|t=<ids>|m=<0/1>`.
 *
 * @property schluessel `lastUpdateTime:Signaturdigest` ([Trackerscan.schluessel]) – ändert sich bei Update oder
 *   anderem Signaturzertifikat; dann wird neu gescannt.
 * @property ids gefundene Signaturen (bei [Scanstatus.AUSSTEHEND]/[Scanstatus.UNLESBAR]: die des letzten Scans, für
 *   den Vergleich „neue Tracker“).
 * @property melden ein noch ausstehender Scan gehört zu einer Neuinstallation/einem Update (nicht zur Inventur): sein
 *   Ergebnis meldet neue Tracker.
 */
data class Trackermerkmal(
    val schluessel: String,
    val status: Scanstatus,
    val ids: Set<String> = emptySet(),
    val melden: Boolean = false,
) {
    val text: String
        get() = "k=$schluessel|s=${status.kurz}|t=${ids.sorted().joinToString(",")}|m=${if (melden) 1 else 0}"

    companion object {
        fun lesen(text: String): Trackermerkmal? = runCatching {
            val t = text.split('|').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            Trackermerkmal(
                schluessel = requireNotNull(t["k"]),
                status = Scanstatus.entries.single { it.kurz == t["s"] },
                ids = t["t"].orEmpty().split(',').filterTo(sortedSetOf()) { it.isNotEmpty() },
                melden = t["m"] == "1",
            )
        }.getOrNull()
    }
}

/** Reine Regeln des Tracker-Scans. */
object Trackerscan {
    /**
     * Apps mit über 150 MB **DEX** (entpackt, Basis + Splits) werden nicht geprüft (Laufzeit) – sichtbar als „zu
     * groß“. B-6: früher die APK-Größe; die zählte Ressourcen und native Bibliotheken mit, die der Scan nie liest.
     */
    const val MAX_BYTES: Long = 150L * 1024 * 1024

    /**
     * Zeitbudget je Lauf **auf dem Strang** (10 s): der Scan läuft auf dem einen Strang, ein längerer Block hielte
     * jede Reaktion auf (USB bei Sperre, SIM). Vorgabe war „höchstens 60 s je Lauf“ – 10 s halten sie ein; der Rest
     * folgt in Fortsetzungsläufen ([TrackerWaechter] `fortsetzen`).
     */
    const val BUDGET_MS: Long = 10_000L

    /** Die erste App eines Laufs darf bis zu 30 s brauchen (sonst käme eine große App nie durch). */
    const val EINZEL_MS: Long = 30_000L

    private const val DIGEST = 16

    fun schluessel(a: App): String = "${a.aktualisiertMs}:${a.signatur?.take(DIGEST) ?: "-"}"

    /** Bekannte Signaturen zu [ids], nach Name; unbekannte IDs fallen heraus. */
    fun signaturen(ids: Collection<String>): List<Trackersignatur> =
        ids.mapNotNull { Trackerliste.zu(it) }.sortedBy { it.name.lowercase() }

    /** „AppsFlyer (Profilbildung), Google AdMob (Werbung)“. */
    fun beschreibung(ids: Collection<String>): String =
        signaturen(ids).joinToString { "${it.name} (${it.kategorie.titel})" }
}

/** Zahlen des Zwischenspeichers (Zusammenfassung, Detailseite). */
data class Trackerbilanz(
    val apps: Int,
    val mitTrackern: Int,
    val signaturen: Int,
    val zuGross: Int,
    val unlesbar: Int,
    val ausstehend: Int,
) {
    val nichtGeprueft: Int get() = zuGross + unlesbar + ausstehend

    /** „n Apps mit Trackern (m Signaturen)“ und, falls nötig, was nicht geprüft ist. */
    val text: String
        get() = "$mitTrackern Apps mit Trackern ($signaturen Signaturen) von $apps Nutzer-Apps" +
            if (nichtGeprueft == 0) "" else ", nicht geprüft $nichtGeprueft " +
                "(zu groß/Zeitlimit $zuGross, unlesbar $unlesbar, ausstehend $ausstehend)"

    companion object {
        fun aus(merkmale: Collection<Trackermerkmal>): Trackerbilanz {
            val geprueft = merkmale.filter { it.status == Scanstatus.GEPRUEFT }
            return Trackerbilanz(
                apps = merkmale.size,
                mitTrackern = geprueft.count { it.ids.isNotEmpty() },
                signaturen = geprueft.flatMapTo(HashSet()) { it.ids }.size,
                zuGross = merkmale.count { it.status == Scanstatus.ZU_GROSS || it.status == Scanstatus.ZEITLIMIT },
                unlesbar = merkmale.count { it.status == Scanstatus.UNLESBAR },
                ausstehend = merkmale.count { it.status == Scanstatus.AUSSTEHEND },
            )
        }

        /** Bilanz aus einer gespeicherten Grundlinie (Detailseite); unlesbare Merkmale zählen als ausstehend. */
        fun aus(g: Grundlinie): Trackerbilanz = aus(
            g.namen.values.map { Trackermerkmal.lesen(it) ?: Trackermerkmal("?", Scanstatus.AUSSTEHEND) },
        )
    }
}

/**
 * **Tracker-Scan** (16.10.2026, `TRACKER_NEU`; Vorbild der Methode: Exodus Privacy, eigene Liste [Trackerliste]):
 * Für jede Nutzer-App (System-Apps nur mit [mitSystemApps]) liest der [scanner] die Typ-Deskriptoren aller
 * `classes*.dex` ([Dexleser]) und vergleicht sie mit den Signaturpräfixen – offline, ohne Import (E-7).
 *
 * * **Zwischenspeicher** je Paket ([Trackermerkmal], Schlüssel `lastUpdateTime` + Signaturdigest): nur neue oder
 *   geänderte Apps werden gescannt.
 * * **Zeitbudget** [Trackerscan.BUDGET_MS] je Lauf (die erste App bis [Trackerscan.EINZEL_MS]); was nicht mehr passt,
 *   bleibt AUSSTEHEND, [fortsetzen] stößt einen weiteren Lauf an. Die erste Inventur verteilt sich so über mehrere
 *   Läufe.
 * * **Fail-closed sichtbar:** zu groß (> 150 MB DEX), Zeitlimit und unlesbar heißen „nicht geprüft“ – nie
 *   „keine Tracker“.
 * * **Ereignis** nur bei Neuinstallation/Update mit **neuen** Signaturen (`TRACKER_NEU`, HINWEIS); der 6-h-Lauf und die
 *   Inventur erzeugen keine Ereignisse (zu laut), die Zusammenfassung steht als Zustand, wenn sie sich ändert.
 */
@Suppress("LongParameterList") // Ports und Budget getrennt (Tests setzen Budget und Fortsetzung)
class TrackerWaechter(
    private val leser: WaechterLeser<List<App>>,
    private val scanner: Trackerscanner,
    private val eigenesPaket: String,
    private val u: Waechterumgebung,
    private val mitSystemApps: () -> Boolean = { false },
    private val fortsetzen: () -> Unit = {},
    private val budgetMs: Long = Trackerscan.BUDGET_MS,
    private val einzelMs: Long = Trackerscan.EINZEL_MS,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.TRACKER_SCAN

    override fun laufen(): Laufbericht {
        val apps = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            apps == null -> u.ausfall(waechter, "Apps nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> pruefen(apps, alle)
        }
    }

    /** Lauf-Zustand: Frist, Zahl der Scans, neue Merkmale und Ereignisse. */
    private class Lauf(val ende: Long) {
        var gescannt = 0
        val namen = sortedMapOf<String, String>()
        val ereignisse = mutableListOf<Ereignis>()
    }

    private fun pruefen(apps: List<App>, alle: Grundlinien): Laufbericht {
        val alt = alle.von(waechter)
        val system = runCatching(mitSystemApps).getOrDefault(false)
        val ziele = apps.filter { (system || !it.system) && it.paket != eigenesPaket }.sortedBy { it.paket }
        val l = Lauf(u.uhr.laufMs() + budgetMs)
        ziele.forEach { a -> app(a, alt, l) }
        val merkmale = l.namen.values.mapNotNull(Trackermerkmal::lesen)
        val gemeldet = l.namen.filterValues { t -> Trackermerkmal.lesen(t)?.ids?.isNotEmpty() == true }.keys
        val neu = Grundlinie(l.namen.keys, gemeldet, l.namen.toMap(), gesetztWandMs =
            alt?.gesetztWandMs ?: u.uhr.wandMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        val bilanz = Trackerbilanz.aus(merkmale)
        if (alt == null) {
            u.zustand(waechter, "Grundlinie gesetzt: ${ziele.size} Nutzer-Apps, Inventur läuft (ohne Ereignisse)")
        }
        zusammenfassen(bilanz)
        l.ereignisse.forEach(u.ereignis)
        if (bilanz.ausstehend > 0) runCatching(fortsetzen)
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "${bilanz.text}; gescannt ${l.gescannt}", l.ereignisse.size)
    }

    /** Zusammenfassung als Zustand – nur wenn die Inventur fertig ist und sich geändert hat (kein Takt-Rauschen). */
    private fun zusammenfassen(b: Trackerbilanz) {
        if (b.ausstehend > 0) return
        val text = "Tracker-Scan: ${b.text}"
        if (runCatching { u.gesundheit.gemeldet(waechter) }.getOrNull() == text) return
        runCatching { u.gesundheit.gemeldetSetzen(waechter, text) }
        u.zustand(waechter, text)
    }

    private fun app(a: App, alt: Grundlinie?, l: Lauf) {
        val schluessel = Trackerscan.schluessel(a)
        val m = alt?.namen?.get(a.paket)?.let(Trackermerkmal::lesen)
        if (m != null && m.schluessel == schluessel && m.status.fertig) {
            l.namen[a.paket] = m.text
            return
        }
        val melden = melden(alt, m, schluessel)
        val vorher = m?.ids.orEmpty()
        val jetzt = u.uhr.laufMs()
        if (jetzt >= l.ende && l.gescannt > 0) {
            l.namen[a.paket] = Trackermerkmal(schluessel, Scanstatus.AUSSTEHEND, vorher, melden).text
            return
        }
        val erste = l.gescannt == 0
        val bis = if (erste) maxOf(l.ende, jetzt + einzelMs) else l.ende
        val r = runCatching { scanner.scannen(a, bis) }.getOrElse { Scanergebnis.Unlesbar(it.javaClass.simpleName) }
        l.gescannt++
        if (r is Scanergebnis.Gefunden && melden && (r.ids - vorher).isNotEmpty()) {
            l.ereignisse += ereignis(a, r.ids - vorher)
        }
        l.namen[a.paket] = merkmal(r, Trackermerkmal(schluessel, Scanstatus.AUSSTEHEND, vorher, melden), erste).text
    }

    /** Gemeldet wird nur bei Neuinstallation/Update – nie in der Inventur (erster Lauf, deren Rückstand). */
    private fun melden(alt: Grundlinie?, m: Trackermerkmal?, schluessel: String): Boolean = when {
        alt == null -> false
        m == null -> true
        !m.status.fertig -> m.melden
        else -> m.schluessel != schluessel
    }

    /** Neues Merkmal aus dem Scan; [offen] = „ausstehend“ mit alten IDs (Basis für Zeitende/Unlesbar). */
    private fun merkmal(r: Scanergebnis, offen: Trackermerkmal, erste: Boolean): Trackermerkmal = when (r) {
        is Scanergebnis.Gefunden -> Trackermerkmal(offen.schluessel, Scanstatus.GEPRUEFT, r.ids)
        Scanergebnis.ZuGross -> Trackermerkmal(offen.schluessel, Scanstatus.ZU_GROSS)
        Scanergebnis.Zeitende -> if (erste) Trackermerkmal(offen.schluessel, Scanstatus.ZEITLIMIT) else offen
        is Scanergebnis.Unlesbar -> offen.copy(status = Scanstatus.UNLESBAR)
    }

    private fun ereignis(a: App, neu: Set<String>): Ereignis {
        val ids = neu.sorted()
        val nutzlast = mapOf(
            PAKET to a.paket,
            NAME to a.name,
            BEFUND to ids.joinToString(","),
            TEXT to Trackerscan.beschreibung(ids),
            // E-1 (Nachtest 3): ohne „Paket …“ – Meldetexte setzt das Paket aus `paket` davor (vorher doppelt).
            DETAIL to "Signaturen ${ids.joinToString()}",
        )
        return Ereignis(Ereignisart.TRACKER_NEU, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast)
    }
}
