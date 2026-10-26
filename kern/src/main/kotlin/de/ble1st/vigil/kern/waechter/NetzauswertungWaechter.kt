package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.auswertung.Auswertungsergebnis
import de.ble1st.vigil.kern.auswertung.Netzappleser
import de.ble1st.vigil.kern.auswertung.Netzauswertung
import de.ble1st.vigil.kern.auswertung.Netzkontext
import de.ble1st.vigil.kern.auswertung.Netzmeldung
import de.ble1st.vigil.kern.auswertung.Netzverkehrstand
import de.ble1st.vigil.kern.auswertung.Sperrzuordnung
import de.ble1st.vigil.kern.ereignis.ANZAHL
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.BISHER
import de.ble1st.vigil.kern.ereignis.DIENST
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.MINUTEN
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.protokoll.Netzeintrag

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): ist die Auswertung wirksam?** `network_logging` im Soll (sonst liefert Android
 * keine Stapel) **und** Schalter „Domains aufzeichnen“ an (sonst speichert Vigil nichts, also gibt es keine
 * Grundlinie).
 */
data class Netzbereitschaft(val imSoll: Boolean, val aufzeichnen: Boolean) {
    val aktiv: Boolean get() = imSoll && aufzeichnen
}

/** Port: der Stand des Auswerters „Netzverkehr“ (`:daten/NetzverkehrSpeicher`, Fenster 30 Tage, E-14a). */
interface Netzverkehrablage {
    fun lesen(): Result<Netzverkehrstand>

    /** Stand lesen, [aenderung] anwenden, beschnitten schreiben; liefert den geschriebenen Stand. */
    fun aendern(jetztMs: Long, aenderung: (Netzverkehrstand) -> Netzverkehrstand): Result<Netzverkehrstand>
}

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): Wächter „Netzprotokoll-Auswertung“** (`Waechter.NETZ_AUSWERTUNG`,
 * Ereignisarten `NETZ_NEUE_ZIELE`, `NETZ_BEI_SPERRE`, `NETZ_DNS_UMGEHUNG`). Die Erkennungen ([Netzauswertung]) laufen
 * **im bestehenden Stapelpfad**: `Netzdienst` holt jeden Stapel genau einmal (`:geraet/Netzprotokolle`, die einzige
 * `retrieveNetworkLogs`-Stelle) und reicht ihn über den Auswerter „Netzverkehr“ an [stapel] – kein Abfragen, kein
 * zweiter Abruf. [laufen] (Dienststart, 6 h, „Jetzt prüfen“) wertet nichts aus, sondern hält Zustand und Gesundheit
 * aktuell: **inaktiv**, solange `network_logging` nicht im Soll oder „Domains aufzeichnen“ aus ist.
 *
 * Stand, Drossel und Vertrauen liegen in `waechter/netzverkehr.json` ([ablage]) – **nicht** in `grundlinien.json`: so
 * gelten Fenster (30 Tage), „nie Export/Backup“ und „Protokoll löschen“ (E-14a) für alles, was aus dem Netzprotokoll
 * abgeleitet ist. Der Stand wird **vor** den Ereignissen geschrieben (keine Doppelmeldung nach einem Absturz
 * dazwischen; scheitert das Schreiben, wird trotzdem gemeldet und der Lauf ist ein Ausfall). Die Nutzlast trägt nur
 * Paket, App-Name, Etikett, Zähler und Dienst – nie Hostname, Adresse oder Port (sie geht in die Hash-Kette und den
 * Export).
 */
@Suppress("LongParameterList") // Ports getrennt (Tests setzen sie)
class NetzauswertungWaechter(
    private val ablage: Netzverkehrablage,
    private val bereitschaft: WaechterLeser<Netzbereitschaft>,
    private val apps: Netzappleser,
    private val sperre: () -> Sperrzuordnung,
    private val eigenesPaket: String,
    private val u: Waechterumgebung,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.NETZ_AUSWERTUNG

    @Suppress("ReturnCount") // Einstellung unlesbar, Stand unlesbar, Zustand
    override fun laufen(): Laufbericht {
        val b = runCatching { bereitschaft.lesen() }.getOrNull()
            ?: return u.ausfall(waechter, "Netzprotokoll-Einstellung nicht lesbar")
        val s = ablage.lesen().getOrNull() ?: return u.ausfall(waechter, "Netzverkehr nicht lesbar")
        zusammenfassen(b, s)
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, bericht(b, s), 0)
    }

    /**
     * Einen abgeholten Stapel auswerten (auf dem Strang, aus `Netzverkehrdienst.aufnehmen`). `null` = Auswertung
     * inaktiv (der Aufrufer zählt dann wie bisher nur für die Seite Netzverkehr, wenn „Domains aufzeichnen“ an ist).
     */
    @Suppress("ReturnCount") // inaktiv, Auswertung gescheitert, Schreiben gescheitert, ausgewertet
    fun stapel(eintraege: List<Netzeintrag>): Laufbericht? {
        val b = runCatching { bereitschaft.lesen() }.getOrNull()
        if (b?.aktiv != true) return null
        val jetzt = u.uhr.wandMs()
        val lage = runCatching(sperre).getOrDefault(Sperrzuordnung.UNKLAR)
        val k = Netzkontext(jetzt, lage, apps, eigenesPaket)
        var ergebnis: Auswertungsergebnis? = null
        val geschrieben = ablage.aendern(jetzt) { s ->
            Netzauswertung.auswerten(s, eintraege, k).also { ergebnis = it }.stand
        }
        val e = ergebnis ?: return u.ausfall(waechter, "Netzverkehr nicht schreibbar")
        e.meldungen.forEach { u.ereignis(ereignis(it)) }
        if (geschrieben.isFailure) return u.ausfall(waechter, "Netzverkehr nicht schreibbar")
        geschrieben.getOrNull()?.let { zusammenfassen(b, it) }
        u.gesundheit.erfolg(waechter)
        val text = "Stapel ${eintraege.size} Ereignisse, ${if (e.doppelt) "schon verarbeitet" else "ausgewertet"}, " +
            "gemeldet ${e.meldungen.size}"
        return Laufbericht(waechter, text, e.meldungen.size)
    }

    private fun ereignis(m: Netzmeldung): Ereignis {
        val n = listOfNotNull(
            PAKET to m.paket,
            NAME to m.name,
            BEFUND to m.befund.text,
            ANZAHL to m.anzahl.toString(),
            m.bisher?.let { BISHER to it.toString() },
            m.minuten?.let { MINUTEN to it.toString() },
            m.dienst?.let { DIENST to it.text },
        ).toMap()
        val art = m.befund.erkennung.art
        return Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, n, m.befund.stufe)
    }

    /** Zusammenfassung als Zustand – nur, wenn sie sich geändert hat (Wächter-Detail, letzte Ereignisse). */
    private fun zusammenfassen(b: Netzbereitschaft, s: Netzverkehrstand) {
        val text = zusammenfassung(b, s, u.uhr.wandMs())
        if (runCatching { u.gesundheit.gemeldet(waechter) }.getOrNull() == text) return
        runCatching { u.gesundheit.gemeldetSetzen(waechter, text) }
        u.zustand(waechter, text)
    }

    private fun bericht(b: Netzbereitschaft, s: Netzverkehrstand): String =
        "aktiv=${b.aktiv} imSoll=${b.imSoll} aufzeichnen=${b.aufzeichnen} apps=${s.apps.size} " +
            "grundlinie=${s.grundlinieMs != null} letzterStapel=${s.letzterLaufMs}"

    /**
     * „Vertrauen“ (mit frischer PIN): die offenen Erkennungen der App [schluessel] gelten als in Ordnung, gebunden an
     * ihren Signaturdigest – eine andere Signatur oder eine neue Erkennung meldet wieder. `false` = App nicht lesbar,
     * ohne offenen Befund oder Stand nicht schreibbar.
     */
    override fun bestaetigen(schluessel: String, nachweis: String): Boolean {
        val info = runCatching { apps.lesen(schluessel) }.getOrNull() ?: return false
        val bindung = Netzauswertung.bindung(info)
        val jetzt = u.uhr.wandMs()
        var vertraut = false
        val r = ablage.aendern(jetzt) { s ->
            Netzauswertung.vertrauen(s, schluessel, bindung, jetzt)?.also { vertraut = true } ?: s
        }
        val ok = vertraut && r.isSuccess
        if (ok) u.zustand(waechter, "Netzverkehr der App vertraut ($nachweis): $schluessel")
        return ok
    }

    companion object {
        /** Zustand: inaktiv, Lernphase, offene Befunde oder keine. */
        const val INAKTIV_SOLL: String = "Auswertung inaktiv – Netzprotokoll aus (Experte)"
        const val INAKTIV_AUFZEICHNEN: String = "Auswertung inaktiv – Domains aufzeichnen aus"
        const val LERNPHASE: String = "Lernphase – noch keine Grundlinie"
        const val KEINE: String = "Keine offenen Befunde"

        /**
         * Die Zusammenfassung (Zustand bei Änderung): nur Pakete und Zahlen, nie Domains. O-3 (1.1.5): offene Befunde
         * vor der Lernphase – DoT meldet auch ohne Grundlinie, dann zählt der Befund, nicht das Lernen.
         */
        fun zusammenfassung(b: Netzbereitschaft, s: Netzverkehrstand, jetztMs: Long): String {
            val offen = Netzauswertung.bilanz(s, jetztMs).offen
            return when {
                !b.imSoll -> INAKTIV_SOLL
                !b.aufzeichnen -> INAKTIV_AUFZEICHNEN
                offen.isNotEmpty() -> "Offene Befunde: ${offen.size} (${Appnamen.liste(offen.keys)})"
                s.grundlinieMs == null -> LERNPHASE
                else -> KEINE
            }
        }

        /** Wochenbericht: Apps je Erkennung mit Meldung in den letzten 7 Tagen; `null` = keine. */
        fun wochenzeile(
            s: Netzverkehrstand?,
            jetztMs: Long
        ): String? = s?.let { Netzauswertung.wochenzeile(it, jetztMs) }
    }
}
