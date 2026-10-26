package de.ble1st.vigil.laufzeit

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import de.ble1st.vigil.kern.update.Sitzungsergebnis
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Laufbericht
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.Verteiler
import de.ble1st.vigil.laufzeit.automatik.AutomatikAusfuehrer
import de.ble1st.vigil.laufzeit.boot.Bootabgleich
import de.ble1st.vigil.laufzeit.boot.Schrittausgang
import de.ble1st.vigil.laufzeit.takt.Abgleichlauf
import de.ble1st.vigil.laufzeit.takt.Dnswaechter
import de.ble1st.vigil.laufzeit.takt.Kettenwaechter
import de.ble1st.vigil.laufzeit.waechter.Waechterbereich

/** Die Wächter und Abläufe der Takte, gebündelt (gebaut von `:app/Dienste`). */
class Taktwaechter(
    val abgleich: Abgleichlauf,
    val kette: Kettenwaechter,
    /** #68 DNS-Wächter (Prüfmechanismus strenges Private DNS): Netz-Gesundheit im Takt prüfen. */
    val dns: Dnswaechter,
    val flutAbschliessen: () -> Unit,
)

/** Gesundheit, Takt-Wächter, Boot-Abgleich, die Wächter K-B und die Automaten (gebaut von `:app/Dienste`). */
class Ablaeufe(
    val gesundheit: Gesundheit,
    val takt: Taktwaechter,
    val bootabgleich: Bootabgleich,
    val waechter: Waechterbereich,
    val automatik: AutomatikAusfuehrer? = null,
    /** 7-d-Lauf (#54, M6 Dl. 3): Wochenbericht erstellen und melden; liefert die Logzeile. */
    val wochenbericht: (() -> String)? = null,
    /** 24-h-Lauf, zusätzlich (#58: Netzprotokoll-Aufbewahrung ≤ 7 Tage); liefert die Logzeile. */
    val taeglich: (() -> String)? = null,
    /** #63 (M7): Ergebnis einer Selbstupdate-Session (Empfänger) – Protokoll, Mitteilung, Wächter; Logzeile. */
    val selbstupdate: ((Sitzungsergebnis) -> String)? = null,
    /** M7-Gesamttest Befund 1: Probe „darf Vigil posten?“ (`Melder.bereit`) für die Ausfall-Nachprüfung. */
    val melderBereit: (() -> Boolean)? = null,
    /** W-05: Zustand der Benachrichtigungskanäle (`null` = in Ordnung, sonst Grund) – im 6-h-Lauf geprüft. */
    val kanalprobe: (() -> String?)? = null,
    /**
     * K-2 (Feature-Test 3, 1.1.3): Probe aller Hindernisse des Melders (`Melder.probe`: Recht/App, Kanäle, Grenze,
     * offenes „Posten gescheitert“) – `null` = keines offen; erst dann endet ein Ausfall „Benachrichtigungen“.
     */
    val melderProbe: (() -> String?)? = null,
    /** M7-Gesamttest Befund 1: Betriebsstart erst mit Geräteverwaltung; der 6-h-Lauf stößt ihn mit an. */
    val einrichtung: Einrichtung? = null,
)

/** Ergebnis eines [Laufzeit.gesamtlauf]: Wächter K-B, Zeilen der Abläufe, Zahl der Ausfälle der Abläufe. */
data class Gesamtlaufbericht(
    val waechter: List<Laufbericht>,
    val ablaeufe: List<String>,
    val ablaufAusfaelle: Int,
)

/**
 * Die Laufzeit-Bausteine eines Prozesses (Plan §2.2 `:laufzeit`), gebaut von `:app/Dienste` (Verdrahtung von Hand):
 * der eine [strang], der [verteiler] der System-Signale und die [ablaeufe] (Wächter-Gesundheit, Takte,
 * Boot-Abgleich; erst beim ersten Gebrauch gebaut). Anker, Device-Admin-Empfänger, Boot-Empfänger und Worker
 * erreichen sie über [LaufzeitWirt]. Alle Läufe hier **auf dem Strang** aufrufen (Worker: `strang.warten`).
 */
class Laufzeit(val strang: VigilStrang, val verteiler: Verteiler, bauen: () -> Ablaeufe) {
    val ablaeufe: Ablaeufe by lazy(bauen)

    /** Zuletzt gelaufener Boot-Abgleich (Debug). */
    @Volatile
    var letzterBoot: List<Schrittausgang> = emptyList()
        private set

    /** BF-04: Anlass eines übersprungenen Boot-Abgleichs (Geräteverwaltung fehlte); `null` = nichts ausstehend. */
    @Volatile
    private var bootAusstehend: String? = null

    /**
     * 6-h-Lauf (Plan §2.8): Soll-Abgleich (#21), Kettenprüfung (#22), DNS-Wächter (#68), Nachholung aller Wächter
     * K-B gegen ihre Grundlinien (#1–#11), offene Flutschutz-Zusammenfassungen, Termin-Selbstheilung (#50, M5).
     */
    fun sechsStunden(): String {
        // W-02: die Rolle wird zuerst gemessen – „übersprungen“ darf einen Verlust nicht verdecken.
        runCatching { ablaeufe.gesundheit.rolleMessen() }
        ablaeufe.einrichtung?.let { e ->
            hook(e.versuchen("6-h-Lauf"))
            if (!e.bereit()) return "6-h-Lauf: Einrichtung läuft – übersprungen (kein Ausfall)"
        }
        val t = ablaeufe.takt
        val a = t.abgleich.laufen()
        // W-08: jeder Schritt für sich – eine Ausnahme nimmt die folgenden nicht mit.
        val k = runCatching { t.kette.laufen() }.map { it.javaClass.simpleName }.getOrElse { "Ausnahme" }
        val d = runCatching { t.dns.pruefen() }.getOrElse { "Ausfall (${it.javaClass.simpleName})" }
        val melder = runCatching { melderNachpruefen() }.getOrNull()
        val w = runCatching { ablaeufe.waechter.alle() }.getOrDefault(emptyList())
        runCatching(t.flutAbschliessen)
        val abgleich = a.ausfall?.let { "Ausfall ($it)" }
            ?: "abweichend=${a.befund?.abweichend?.size ?: 0} unlesbar=${a.befund?.unlesbar?.size ?: 0}"
        val ausfall = w.count { it.ausfall != null }
        val waechter = "${w.size} gelaufen, ${w.sumOf { it.ereignisse }} Ereignisse, $ausfall Ausfall"
        // M5 Dl. 3: Netz-Automaten (SIM, Offline, Netzweg, Funk-Auto-Aus) im Takt, dann die Termin-Selbstheilung.
        val termine = ablaeufe.automatik?.let { runCatching { it.takt() }.getOrElse { e -> "Ausfall ($e)" } }
        val vorn = "Soll-Abgleich $abgleich; Kette $k; " + (melder?.let { "$it; " } ?: "")
        return vorn + "Wächter $waechter; DNS $d; ${termine ?: "Termine: –"}"
    }

    /**
     * Dienststart (Prozessstart): offene Ausfälle der Abläufe nachprüfen ([ausfaelleNachpruefen]), dann alle
     * Wächter K-B einmal gegen ihre Grundlinien (Warden „bei Dienststart“).
     */
    fun dienststart(): String {
        val nach = ausfaelleNachpruefen()
        val w = ablaeufe.waechter.alle()
        val kopf = "Dienststart: ${w.size} Wächter, ${w.sumOf { it.ereignisse }} Ereignisse"
        return if (nach.isEmpty()) kopf else "$kopf; nachgeprüft: ${nach.joinToString()}"
    }

    /**
     * **Gesamtlauf** („Jetzt prüfen“, Einführungsabschluss, Stufenwechsel; M7-Gesamttest Befund 1): jeder Wächter
     * und Ablauf, der einen Ausfall halten kann, läuft einzeln – Soll-Abgleich (#21) immer, Kette (#22) und
     * Benachrichtigungen nur bei offenem Ausfall ([ausfaelleNachpruefen]), dann die Wächter K-B (ohne die
     * täglichen). Jeder erfolgreiche Lauf beendet einen Ausfall desselben Wächters.
     */
    fun gesamtlauf(): Gesamtlaufbericht {
        val a = ablaeufe.takt.abgleich.laufen()
        val nach = ausfaelleNachpruefen(abgleich = false)
        val w = ablaeufe.waechter.alle()
        val abgleich = a.ausfall?.let { "Soll-Abgleich Ausfall ($it)" } ?: "Soll-Abgleich in Ordnung"
        return Gesamtlaufbericht(w, listOf(abgleich) + nach, if (a.ausfall != null) 1 else 0)
    }

    /**
     * **Ausfall-Nachprüfung** (M7-Gesamttest Befund 1): Soll-Abgleich (#21), Protokollkette (#22) und
     * Benachrichtigungen laufen sonst nur im 6-h-Takt bzw. beim nächsten Posten – ein Ausfall aus dem ersten Start
     * stand deshalb bis zu 6 h (oder bis zur nächsten Meldung) auf der Startseite. Hier läuft jeder dieser Abläufe
     * **mit offenem Ausfall** sofort erneut; ein Erfolg beendet den Ausfall (Zeile „wieder in Ordnung“). Für die
     * Benachrichtigungen die Proben „darf posten“ ([Ablaeufe.melderBereit]) und – K-2 (1.1.3) – „kein Hindernis mehr“
     * ([Ablaeufe.melderProbe]); gepostet wird nichts.
     */
    fun ausfaelleNachpruefen(abgleich: Boolean = true): List<String> {
        val g = ablaeufe.gesundheit.stand()
        val t = ablaeufe.takt
        return listOfNotNull(
            if (abgleich && g.von(Waechter.SOLL_ABGLEICH).faellt) {
                t.abgleich.laufen().ausfall?.let { "Soll-Abgleich weiter Ausfall ($it)" } ?: "Soll-Abgleich in Ordnung"
            } else {
                null
            },
            if (g.von(Waechter.PROTOKOLLKETTE).faellt) "Kette ${t.kette.laufen().javaClass.simpleName}" else null,
            if (g.von(Waechter.MELDER).faellt) melderNachpruefen() else null,
            bootNachholen(g.von(Waechter.BOOT_ABGLEICH).faellt),
        )
    }

    /**
     * BF-04: ein Boot-Abgleich, der wegen fehlender Geräteverwaltung übersprungen wurde ([bootAusstehend]), läuft
     * nach, sobald Vigil Device Owner ist; ein offener Ausfall des Boot-Abgleichs wird sofort neu geprüft. Ein
     * erfolgreicher Lauf beendet den Ausfall („Check now“ räumt ihn ab). Ohne Geräteverwaltung passiert nichts.
     */
    private fun bootNachholen(ausfallOffen: Boolean): String? {
        val anlass = bootAusstehend ?: NACHPRUEFUNG.takeIf { ausfallOffen }
        val bereit = ablaeufe.einrichtung?.bereit() != false
        return if (anlass != null && bereit) boot(anlass) else null
    }

    /**
     * **I-3c (Feature-Test 2, 1.1.2):** die Probe der Benachrichtigungen jetzt, wie in der Ausfall-Nachprüfung
     * (Kanalproblem ⇒ Ausfall wiederholt, offener Ausfall und „darf posten“ ⇒ Erfolg) – für den Debug-Befehl
     * `lauf --es id MELDER` (bisher „nicht verdrahtet“: der Melder ist kein Wächterlauf). Gepostet wird nichts.
     */
    fun melderPruefen(): String {
        val ergebnis = melderNachpruefen()
        val darf = ablaeufe.melderBereit?.let { runCatching(it).getOrDefault(false) }
        return ergebnis ?: when (darf) {
            false -> "Benachrichtigungen nicht erlaubt (Ausfall erst mit der nächsten Meldung)"
            else -> "Benachrichtigungen in Ordnung"
        }
    }

    /**
     * Benachrichtigungen mit offenem Ausfall: darf Vigil wieder posten ⇒ Erfolg (Ausfall endet). **K-2 (Feature-Test 3,
     * 1.1.3):** Erfolg nur, wenn die Probe des Melders ([Ablaeufe.melderProbe]) **kein** Hindernis mehr sieht – eine
     * vorgetäuschte oder echte Grenze, ein offenes „Posten gescheitert“ halten den Ausfall wie ein stummer Kanal; bis
     * 1.1.2 schrieb ein Lauf bei stummem Kanal „Gefahr“ „wieder in Ordnung“ vor dem erneuten Ausfall.
     */
    @Suppress("ReturnCount") // Kanalproblem, nichts offen, nicht erlaubt, weiter eingeschränkt, Erfolg
    private fun melderNachpruefen(): String? {
        // W-05: ein herabgestufter oder fehlender Kanal ist ein Ausfall, der bei jedem Lauf erneut gemeldet wird.
        val problem = ablaeufe.kanalprobe?.let { runCatching(it).getOrNull() }
        val probe = ablaeufe.melderBereit
        val offen = ablaeufe.gesundheit.stand().von(Waechter.MELDER).faellt
        if (problem != null) {
            // Feature-Test 4 (1.1.4): gespeichert (Wächterseite) wird wie beim Posten der Grund aller offenen
            // Hindernisse aus der Probe des Melders; die Protokollzeile bleibt „Benachrichtigungen eingeschränkt: …“.
            val grund = ablaeufe.melderProbe?.let { p -> runCatching(p).getOrNull() } ?: problem
            ablaeufe.gesundheit.ausfallWiederholt(Waechter.MELDER, grund, "Benachrichtigungen eingeschränkt: $problem")
            return "Benachrichtigungen eingeschränkt ($problem)"
        }
        if (probe == null || !offen) return null
        if (!runCatching(probe).getOrDefault(false)) return "Benachrichtigungen weiter nicht erlaubt"
        val rest = ablaeufe.melderProbe?.let { p -> runCatching(p).getOrElse { "Probe: ${it.javaClass.simpleName}" } }
        if (rest != null) return "Benachrichtigungen weiter eingeschränkt ($rest)"
        ablaeufe.gesundheit.erfolg(Waechter.MELDER)
        return "Benachrichtigungen wieder erlaubt"
    }

    /** 24-h-Lauf: Berechtigungs-Wächter #15 und Auto-Revoke-Zustand #16 (E-17). */
    fun tagesLauf(): String {
        ablaeufe.taeglich?.let { t -> hook(runCatching(t).getOrElse { e -> "Tageslauf: ${e.javaClass.simpleName}" }) }
        val w = ablaeufe.waechter.taeglich()
        if (w.isEmpty()) return hook("Tageslauf: keine Wächter")
        val text = w.joinToString { b -> "${b.waechter.name} ${b.ausfall?.let { "Ausfall ($it)" } ?: b.text}" }
        return hook("Tageslauf: $text")
    }

    /** 7-d-Lauf (#54): Wochenbericht erstellen, ablegen, im Kanal `bericht` melden, Zähler leeren. */
    fun wochenLauf(): String {
        val lauf = ablaeufe.wochenbericht ?: return hook(WOCHENLAUF)
        return hook(runCatching(lauf).getOrElse { e -> "Wochenbericht: Ausfall (${e.javaClass.simpleName})" })
    }

    /** Boot-Abgleich (#49) mit Anlass „Neustart“ oder „App-Update“. */
    fun boot(anlass: String): String {
        // BF-04: vor der Owner-Setzung gibt es nichts abzugleichen – „wartet“ (kein Ausfall), Nachholen s. unten.
        ablaeufe.einrichtung?.let { e ->
            if (!e.bereit()) {
                bootAusstehend = bootAusstehend ?: anlass
                return hook("Boot-Abgleich ($anlass): Einrichtung läuft – übersprungen (kein Ausfall)")
            }
        }
        bootAusstehend = null
        letzterBoot = ablaeufe.bootabgleich.laufen(anlass)
        val gescheitert = letzterBoot.count { it.ergebnis.isFailure }
        return "nach $anlass: ${letzterBoot.size} Schritte, $gescheitert gescheitert"
    }

    private fun hook(text: String): String {
        Log.i(TAG, text)
        return text
    }

    private companion object {
        const val TAG = "VigilTakt"
        const val WOCHENLAUF = "Wochenbericht: nicht verdrahtet"
        const val NACHPRUEFUNG = "Nachprüfung"
    }
}

/**
 * Die Application stellt die [Laufzeit] bereit (wie `KachelWirt`). [laufzeit] darf teuer sein (baut beim ersten
 * Gebrauch alle Dienste, Dateien, Keystore) – Empfänger und Dienste auf dem Hauptfaden reihen deshalb nur auf dem
 * [strang] ein und greifen erst **dort** auf [laufzeit] zu (M5-Gesamttest Befund 2, M6-D1 Befund 3).
 */
interface LaufzeitWirt {
    val laufzeit: Laufzeit

    /** Der eine Strang des Prozesses – billig, ohne Datei- oder Keystore-Zugriff erreichbar. */
    val strang: VigilStrang get() = laufzeit.strang

    /**
     * Leihnutzer: `false`, wenn dieser Prozess in einem Nebennutzer läuft (Vigil dort nur Profile Owner) – dann gibt es
     * keinen Betrieb (kein Boot-Abgleich, keine Takte, keine Alarme), nur den Grundschutz. Billig, ohne Binder.
     */
    val betrieb: Boolean get() = true
}

/**
 * **Prozesswurzel-Basis** (M5-Gesamttest Befund 2): Der Strang entsteht ohne Datei-/Keystore-Zugriff mit der
 * Application; WorkManager wird **nicht** vom Default-Initializer (`androidx.startup`, im Manifest von `:app` per
 * `tools:node="remove"` entfernt) auf dem Hauptfaden gestartet, sondern beim ersten `WorkManager.getInstance` auf dem
 * Strang (On-Demand-Initialisierung über [Configuration.Provider]). WorkManager bleibt so in `:laufzeit` (Plan §6.4
 * Regel 5).
 */
abstract class LaufzeitAnwendung : Application(), Configuration.Provider, LaufzeitWirt {
    final override val strang: VigilStrang = VigilStrang()

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setMinimumLoggingLevel(Log.INFO).build()
}
