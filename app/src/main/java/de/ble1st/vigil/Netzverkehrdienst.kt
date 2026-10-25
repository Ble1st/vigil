package de.ble1st.vigil

import android.content.Context
import android.util.Log
import de.ble1st.vigil.kern.auswertung.Netzauswertung
import de.ble1st.vigil.kern.auswertung.Netzverkehr
import de.ble1st.vigil.kern.auswertung.Netzverkehrstand
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import de.ble1st.vigil.kern.waechter.Netzbereitschaft
import de.ble1st.vigil.ui.protokoll.Netzverkehrlage
import de.ble1st.vigil.ui.waechter.Netzauswertungslage
import de.ble1st.vigil.waechter.Paketlage

/**
 * **Auswerter „Netzverkehr“** (Domains je App aus dem Netzprotokoll #58): [aufnehmen] bekommt jeden abgeholten Stapel
 * vom [Netzdienst] (auf dem Strang) und zählt ihn in `waechter/netzverkehr.json` – nur, wenn „Domains aufzeichnen“
 * wirksam ist (Standard: an, solange `network_logging` im Soll steht; unlesbares Soll ⇒ aus, lieber nichts
 * speichern). [pflegen] beschneidet im 6-h-Lauf auf das Fenster (30 Tage, Obergrenzen) und setzt die
 * automatische Grundlinie nach der Lernphase. **Kein Ereignis je Domain** (zu laut), keine Domain im Log oder
 * Protokoll – Logzeilen nennen nur Zahlen. **F-Netzprotokoll-Auswertung (1.1.0):** ist die Auswertung wirksam
 * ([bereitschaft]), geht der Stapel an den Wächter `NETZ_AUSWERTUNG` (`Dienste.netzauswertung`), der zählt und je App
 * und Erkennung zusammengefasst meldet – nur Pakete, Etiketten und Zähler, nie Domains, Adressen oder Ports.
 */
class Netzverkehrdienst(private val d: Dienste, app: Context) {
    private val pakete = Paketlage(app)

    /** `network_logging` im Soll; `null` = Soll nicht lesbar. */
    fun imSoll(): Boolean? = runCatching { NETZPROTOKOLL_ID in d.daten.soll.lesen().ids }.getOrNull()

    /**
     * **F-Netzprotokoll-Auswertung (1.1.0):** Soll und Schalter „Domains aufzeichnen“ für den Wächter; `null` = Soll
     * nicht lesbar. Unlesbare Auswertung ⇒ Standard des Schalters (an, wenn im Soll).
     */
    fun bereitschaft(): Netzbereitschaft? {
        val soll = imSoll() ?: return null
        val stand = d.daten.netzverkehr.lesen().getOrNull() ?: Netzverkehrstand()
        return Netzbereitschaft(soll, Netzverkehr.aufzeichnen(stand, soll))
    }

    /**
     * Einen Stapel zählen (Strang); liefert eine Logzeile ohne Domains. **F-Netzprotokoll-Auswertung (1.1.0):** ist die
     * Auswertung wirksam, zählt und bewertet der Wächter den Stapel in **einem** Schritt (dieselbe Datei, ein
     * Schreiben vor den Meldungen); sonst wie bisher nur zählen.
     */
    @Suppress("ReturnCount") // ausgewertet, Aufzeichnung aus, gezählt
    fun aufnehmen(neu: List<Netzeintrag>): String {
        val bericht = runCatching { d.netzauswertung.stapel(neu) }
            .onFailure { Log.w(TAG, "Netzprotokoll-Auswertung: ${it.javaClass.simpleName}") }.getOrNull()
        if (bericht != null) return "Netzverkehr: ${bericht.text}"
        val jetzt = d.uhr.wandMs()
        val alt = d.daten.netzverkehr.lesen().getOrNull() ?: Netzverkehrstand()
        if (!Netzverkehr.aufzeichnen(alt, imSoll() == true)) return "Netzverkehr: Aufzeichnung aus"
        return d.daten.netzverkehr.aendern(jetzt) { Netzverkehr.aufnehmen(it, neu, jetzt) }.fold(
            { s -> "Netzverkehr: ${s.apps.size} Apps, ${s.neuLetzterLauf} neue Domains im Stapel" },
            { e -> "Netzverkehr nicht speicherbar: ${e.javaClass.simpleName}" },
        )
    }

    /** 6-h-Lauf: Fenster und Lernphase anwenden – nur wenn es schon eine Auswertung gibt (legt nichts an). */
    fun pflegen(): String {
        if (d.daten.netzverkehr.bytes() == 0L) return "Netzverkehr: nichts gespeichert"
        val vorher = d.daten.netzverkehr.lesen().getOrNull()
        return d.daten.netzverkehr.aendern(d.uhr.wandMs()) { it }.fold(
            { s ->
                val weg =
                    (vorher?.apps?.values?.sumOf { it.domains.size } ?: 0) - s.apps.values.sumOf { it.domains.size }
                "Netzverkehr gepflegt: ${s.apps.size} Apps, $weg Domains aus dem Fenster" +
                    if (vorher?.grundlinieMs == null &&
                        s.grundlinieMs != null) ", Grundlinie automatisch gesetzt" else ""
            },
            { e -> "Netzverkehr nicht pflegbar: ${e.javaClass.simpleName}" },
        )
    }

    /**
     * Anzeige: Stand, Schalter, App-Namen (unbekannt ⇒ fehlt, die Seite zeigt den Paketnamen). B-5: ein Schlüssel mit
     * gemeinsamer UID (`com.google.uid.shared:10144`) wird **nur zur Anzeige** in seine Pakete aufgelöst – Name des
     * vertretenden Pakets (N-4: `Paketlage.anzeigeReihenfolge`, es steht vorn), die Seite ergänzt „(+n weitere)“.
     * Gespeichert bleibt der UID-Name: Android ordnet den Verkehr der UID zu, nicht einem Paket; ihn auf ein Paket
     * umzubuchen oder je Paket zu verdoppeln wäre eine falsche Zuordnung.
     */
    fun lage(): Netzverkehrlage {
        val stand = d.daten.netzverkehr.lesen().getOrNull()
        val soll = imSoll()
        val schluessel = stand?.apps?.keys.orEmpty().filter { it != Netzverkehr.OHNE_PAKET }
        val gemeinsam = schluessel
            .mapNotNull { k -> pakete.uidPakete(k)?.let { k to pakete.anzeigeReihenfolge(k, it) } }
            .toMap()
        return Netzverkehrlage(
            imSoll = soll,
            aufzeichnen = Netzverkehr.aufzeichnen(stand ?: Netzverkehrstand(), soll == true),
            ausdruecklich = stand?.aufzeichnen != null,
            stand = stand,
            namen = schluessel.associateWith { p -> pakete.name(gemeinsam[p]?.first() ?: p) }
                .filter { (p, n) -> n != p },
            gemeinsam = gemeinsam,
        )
    }

    /**
     * **F-Netzprotokoll-Auswertung (1.1.0):** Lage des Wächters für die Wächter-Seite – Soll, Schalter und die Zahlen
     * der Auswertung (offene Befunde, Vertrauen, Lernzeiten; nie Domains), dazu die App-Namen der genannten Pakete.
     */
    fun auswertungslage(): Netzauswertungslage {
        val soll = imSoll()
        val stand = d.daten.netzverkehr.lesen().getOrNull()
        val jetzt = d.uhr.wandMs()
        val bilanz = stand?.let { Netzauswertung.bilanz(it, jetzt) }
        val genannt = bilanz?.let { it.offen.keys + it.vertraut.keys }.orEmpty().filter { it != Netzverkehr.OHNE_PAKET }
        return Netzauswertungslage(
            imSoll = soll,
            aufzeichnen = Netzverkehr.aufzeichnen(stand ?: Netzverkehrstand(), soll == true),
            bilanz = bilanz,
            namen = genannt.associateWith(::anzeigename).filter { (p, n) -> n != p },
            jetztMs = jetzt,
        )
    }

    /** Anzeigename eines Schlüssels (gemeinsame UID: das vertretende Paket). */
    private fun anzeigename(schluessel: String): String {
        val gemeinsam = pakete.uidPakete(schluessel)?.let { pakete.anzeigeReihenfolge(schluessel, it) }
        return pakete.name(gemeinsam?.first() ?: schluessel)
    }

    /** Grundlinie jetzt (nach bestandener PIN aufrufen); Zeile SICHERHEIT ohne Domains. */
    fun grundlinieSetzen(herkunft: String): Result<Netzverkehrstand> {
        val jetzt = d.uhr.wandMs()
        return d.daten.netzverkehr.aendern(jetzt) { Netzverkehr.grundlinieSetzen(it, jetzt) }.onSuccess { s ->
            val (domains, apps) = s.apps.values.sumOf { it.domains.size } to s.apps.size
            zeile("Netzverkehr: Grundlinie festgelegt ($herkunft, $domains Domains in $apps Apps)")
        }
    }

    /** Schalter „Domains aufzeichnen“ (nach bestandener PIN aufrufen); Zeile SICHERHEIT. */
    fun aufzeichnenSetzen(an: Boolean): Result<Netzverkehrstand> =
        d.daten.netzverkehr.aendern(d.uhr.wandMs()) { it.copy(aufzeichnen = an) }.onSuccess {
            zeile("Netzverkehr: Domains aufzeichnen ${if (an) "an" else "aus"}")
        }

    private fun zeile(text: String) {
        d.daten.protokoll.eintragen(Eintraege.text(Eintragstyp.SICHERHEIT, d.uhr.wandMs(), d.uhr.laufMs(), text))
    }

    companion object {
        private const val TAG = "Vigil"
        val NETZPROTOKOLL_ID: KatalogId = KatalogId("network_logging")
    }
}
