package de.ble1st.vigil.debug

import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.auswertung.Netzauswertung
import de.ble1st.vigil.kern.auswertung.Netzverkehr
import de.ble1st.vigil.kern.waechter.NetzauswertungWaechter
import de.ble1st.vigil.kern.waechter.Waechter

/**
 * **Nur Debug-Build – F-Netzprotokoll-Auswertung (1.1.0)**. Echte Auslöser am Emulator: `network_logging` einschalten
 * (Experte, PIN), Grundlinie mit PIN (Seite Netzverkehr), Verkehr erzeugen (`adb shell ping -c 1 <name>`), dann den
 * Stapel mit `adb shell dpm force-network-logs` sofort anfordern (Shell darf das; 10 s Sperre zwischen zwei Aufrufen).
 * Für Lagen, die dort nicht entstehen (DoT, feste Resolver-Adressen, gesperrt zur richtigen Zeit), speist
 * `AuswerterDebugReceiver` `netzverkehr_einspeisen` einen Stapel durch **denselben** Pfad ein. Hier, über den
 * [WaechterDebugReceiver] auf dem Strang:
 *
 * * `netzauswertung_lauf` – der Wächterlauf (Zustand, Gesundheit; wertet nichts aus);
 * * `netzauswertung_lesen [--es paket <p>]` – Bereitschaft, Bilanz (offene Befunde, Vertrauen, Lernzeiten),
 *   Sperrverlauf (Abschnitte, Lage jetzt), Wochenzeile; mit `paket` die Zähler dieser App (Etiketten, Sperrphase,
 *   Meldungen) – **ohne** Domains, Adressen oder Ports;
 * * `netzauswertung_vertrauen --es paket <p>` – der App vertrauen (**hier ohne PIN**; in `src/main` nur
 *   `Dienste.eintragBestaetigen` mit frischer PIN);
 * * `netzauswertung_beginn [--ei vor_tagen 8]` – den Beginn der Auswertung zurückdatieren: so enden das 24-h-
 *   Schutzfenster der DNS-Etiketten (TOFU) und die 7-tägige Lernzeit „Verkehr bei Sperre“ am Emulator sofort (der
 *   Vergleichswert der Sperrphasen bleibt, wie er ist – ohne Lernen 0, die Schwelle ist dann 20).
 */
internal class NetzauswertungDebugBefehle(private val d: Dienste) {
    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "netzauswertung_lauf" ->
                Log.i(TAG, "netzauswertung_lauf: ${d.waechter.laufen(Waechter.NETZ_AUSWERTUNG)?.text}")
            "netzauswertung_lesen" -> lesen(i.getStringExtra("paket"))
            "netzauswertung_beginn" -> {
                val tage = i.getIntExtra("vor_tagen", ZURUECK_TAGE).coerceIn(0, Netzverkehr.AUFBEWAHRUNG_TAGE)
                val jetzt = d.uhr.wandMs()
                val r = d.daten.netzverkehr.aendern(jetzt) {
                    it.copy(auswertungBeginnMs = jetzt - tage * Netzverkehr.TAG_MS)
                }
                Log.i(TAG, "netzauswertung_beginn vor $tage Tagen: ${r.getOrNull()?.auswertungBeginnMs ?: r}")
            }
            "netzauswertung_vertrauen" -> {
                val p = requireNotNull(i.getStringExtra("paket")) { "--es paket fehlt" }
                val ok = d.waechter.bestaetigen(Waechter.NETZ_AUSWERTUNG, p, OHNE_PIN)
                Log.i(TAG, "netzauswertung_vertrauen $p ($OHNE_PIN): $ok")
            }
        }
    }

    private fun waechter(): NetzauswertungWaechter =
        checkNotNull(d.waechter.lauf(Waechter.NETZ_AUSWERTUNG) as? NetzauswertungWaechter) { "nicht verdrahtet" }

    private fun lesen(paket: String?) {
        waechter()
        val jetzt = d.uhr.wandMs()
        val b = d.netz.verkehr.bereitschaft()
        val s = d.daten.netzverkehr.lesen().getOrNull()
        Log.i(TAG, "netzauswertung_lesen bereitschaft=$b aktiv=${b?.aktiv} sperrverlaufdienst=${d.netz.sperrverlauf}")
        if (s == null) {
            Log.i(TAG, "netzauswertung_lesen: Stand nicht lesbar")
            return
        }
        val bilanz = Netzauswertung.bilanz(s, jetzt)
        Log.i(
            TAG,
            "netzauswertung_lesen apps=${bilanz.apps} grundlinie=${bilanz.grundlinieMs} vonHand=${bilanz.vonHand} " +
                "auswertungBeginn=${bilanz.auswertungBeginnMs} sperreLernBis=${bilanz.sperreLernBisMs} " +
                "letzterStapel=${bilanz.letzterLaufMs} stapelmarken=${s.stapelmarken.size} jetzt=$jetzt",
        )
        bilanz.offen.forEach { (p, m) ->
            val befunde = m.entries.joinToString { (e, x) -> "$e=${x.befund}/${x.stufe}/${x.anzahl}@${x.wandMs}" }
            Log.i(TAG, "netzauswertung_lesen offen $p: $befunde")
        }
        bilanz.vertraut.forEach { (p, e) -> Log.i(TAG, "netzauswertung_lesen vertraut $p: $e") }
        val v = d.daten.sperrverlauf.lesen().getOrNull()
        val zahl = v?.abschnitte?.size ?: "nicht lesbar"
        Log.i(TAG, "netzauswertung_lesen sperrverlauf $zahl Abschnitte, bytes=${d.daten.sperrverlauf.bytes()}")
        v?.abschnitte?.takeLast(ZEILEN)?.forEach { a ->
            Log.i(TAG, "netzauswertung_lesen abschnitt ${a.lage} ${a.vonMs}..${a.bisMs} offen=${a.offen}")
        }
        Log.i(TAG, "netzauswertung_lesen wochenzeile=${NetzauswertungWaechter.wochenzeile(s, jetzt)}")
        val a = paket?.let { s.apps[it] } ?: return
        Log.i(
            TAG,
            "netzauswertung_lesen $paket domains=${a.domains.size} tage=${a.tage} erstmals=${a.erstmalsMs} " +
                "sperre=${a.sperre} vertraut=${a.vertraut} bindung=${a.bindung}",
        )
        a.umgehung.forEach { (u, spur) ->
            val bekannt = Netzauswertung.bekannt(s, u, spur)
            Log.i(TAG, "netzauswertung_lesen $paket etikett ${u.art}/${u.dienst} $spur bekannt=$bekannt")
        }
        a.meldungen.forEach { (e, m) -> Log.i(TAG, "netzauswertung_lesen $paket meldung $e $m") }
    }

    companion object {
        val BEFEHLE: Set<String> =
            setOf("netzauswertung_lauf", "netzauswertung_lesen", "netzauswertung_vertrauen", "netzauswertung_beginn")
        private const val TAG = "VigilDebug"
        private const val ZEILEN = 12
        private const val ZURUECK_TAGE = 8
        private const val OHNE_PIN = "Debug, ohne PIN"
    }
}
