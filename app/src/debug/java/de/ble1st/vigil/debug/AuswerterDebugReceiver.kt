package de.ble1st.vigil.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.VigilApplication
import de.ble1st.vigil.kern.auswertung.Entsperrchronik
import de.ble1st.vigil.kern.auswertung.Netzverkehr
import de.ble1st.vigil.kern.auswertung.Sperrlage
import de.ble1st.vigil.kern.auswertung.Sperrverlaeufe
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag
import de.ble1st.vigil.kern.waechter.Sicherheitstag

/**
 * **Nur Debug** (`app/src/debug`): Auswerter „Netzverkehr“ und Entsperr-Chronik am Emulator ohne echten Verkehr
 * füllen. `adb shell am broadcast -n de.ble1st.vigil/.debug.AuswerterDebugReceiver --es befehl …`, Ausgabe
 * `adb logcat -d -s VigilDebug:I Vigil:I`. Die Einspeisung läuft durch **denselben** Weg wie ein echter Stapel
 * (`Netzverkehrdienst.aufnehmen` bzw. `Entsperrdienst.aufnehmen`), nur die Quelle ist synthetisch.
 *
 * * `netzverkehr_einspeisen --es paket <paket> --es domains "a.example,b.example" [--ei ohne_name 3]
 *   [--ei vor_tagen 0]` – ein synthetischer Stapel (DNS je Domain, `ohne_name` Verbindungen ohne DNS-Namen, Zeit
 *   vor n Tagen); gilt wie ein echter Stapel nur bei wirksamem Schalter „Domains aufzeichnen“, mit `--ez immer true`
 *   auch sonst (dann ohne Netzprotokoll-Auswertung). **F-Netzprotokoll-Auswertung (1.1.0):** `[--es verbindungen
 *   "1.1.1.1:853,8.8.8.8:443"]` Verbindungen mit Adresse und Port (ohne DNS-Namen im Stapel; `--ez mit_namen true`
 *   mit), `[--ei vor_minuten n]` Zeitversatz, `[--ei wiederholen n]` alles n-mal im Sekundenabstand, `[--ez gesperrt
 *   true|false]` den Zeitraum des Stapels im Sperrverlauf als gesperrt bzw. entsperrt vortäuschen. Der Stapel geht
 *   durch denselben Pfad (`Netzverkehrdienst.aufnehmen` → Wächter `NETZ_AUSWERTUNG`).
 * * `netzverkehr_grundlinie` – Grundlinie jetzt (wie der PIN-Knopf, ohne PIN – nur Debug).
 * * `netzverkehr_pflegen` – wie der 6-h-Lauf (Fenster, automatische Grundlinie).
 * * `netzverkehr_stand [--es paket <paket>]` – Zahlen; mit `paket` auch dessen Domains (nur Debug-Log).
 * * `entsperr_einspeisen [--ei vor_tagen 0] [--ei entsperrungen 3] [--ei fehl 1] [--ez nachts true]
 *   [--ez biometrie false]` – synthetische Keyguard-Einträge (Versuch → Entsperrt → Gesperrt je Entsperrung, dazu
 *   Fehlversuche) über den Weg der Ablage; `nachts` legt die Entsperrungen auf 23:30–0:30 Uhr Ortszeit.
 * * `entsperr_stand` – Zahl der Einträge und die letzten Tage.
 *
 * Geschützt mit `android.permission.DUMP` (nur die adb-Shell); Arbeit auf dem Strang der App.
 */
class AuswerterDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ende = goAsync()
        val d = (context.applicationContext as VigilApplication).dienste
        val befehl = intent.getStringExtra("befehl").orEmpty()
        d.strang.einreihen {
            runCatching {
                when (befehl) {
                    "netzverkehr_einspeisen" -> netzEinspeisen(d, intent)
                    "netzverkehr_grundlinie" ->
                        Log.i(TAG, "netzverkehr_grundlinie: ${d.netz.verkehr.grundlinieSetzen("Debug").isSuccess}")
                    "netzverkehr_pflegen" -> Log.i(TAG, "netzverkehr_pflegen: ${d.netz.verkehr.pflegen()}")
                    "netzverkehr_stand" -> netzStand(d, intent.getStringExtra("paket"))
                    "entsperr_einspeisen" -> entsperrEinspeisen(d, intent)
                    "entsperr_stand" -> entsperrStand(d)
                    else -> Log.i(TAG,
                        "unbekannter Befehl „$befehl“ – netzverkehr_einspeisen | netzverkehr_grundlinie" +
                            " | netzverkehr_pflegen | netzverkehr_stand | entsperr_einspeisen | entsperr_stand")
                }
            }.onFailure { Log.e(TAG, "$befehl: ${it.javaClass.simpleName}: ${it.message.orEmpty()}") }
            ende.finish()
        }
    }

    private fun netzEinspeisen(d: de.ble1st.vigil.Dienste, i: Intent) {
        val paket = i.getStringExtra("paket") ?: DEBUG_PAKET
        val domains = i.getStringExtra("domains").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .take(MAX)
        val ohne = i.getIntExtra("ohne_name", 0).coerceIn(0, MAX)
        val t = d.uhr.wandMs() - i.getIntExtra("vor_tagen", 0) * Netzverkehr.TAG_MS -
            i.getIntExtra("vor_minuten", 0) * MINUTE
        // F-Netzprotokoll-Auswertung (1.1.0): Verbindungen mit Adresse und Port, ohne bzw. mit DNS-Namen im Stapel.
        val mitNamen = i.getBooleanExtra("mit_namen", false)
        val verbindungen = i.getStringExtra("verbindungen").orEmpty().split(',').mapNotNull(::zielPort).take(MAX)
        val einmal = domains.mapIndexed { n, dom -> Netzeintrag(t + n, paket, Netzeintrag.DNS, dom, antworten = 1) } +
            (0 until ohne).map { n ->
                Netzeintrag(t + n, paket, Netzeintrag.VERBINDUNG, "192.0.2.${n % ADRESSEN + 1}", HTTPS, ohneName = true)
            } +
            verbindungen.mapIndexed { n, (ziel, port) ->
                Netzeintrag(t + n, paket, Netzeintrag.VERBINDUNG, ziel, port, ohneName = !mitNamen)
            }
        val wiederholen = i.getIntExtra("wiederholen", 1).coerceIn(1, MAX)
        val stapel = (0 until wiederholen).flatMap { w -> einmal.map { it.copy(t = it.t + w * SEKUNDE) } }
        if (i.hasExtra("gesperrt")) sperreVortaeuschen(d, stapel, i.getBooleanExtra("gesperrt", true))
        val text = if (i.getBooleanExtra("immer", false)) {
            val jetzt = d.uhr.wandMs()
            d.daten.netzverkehr.aendern(jetzt) { Netzverkehr.aufnehmen(it, stapel, jetzt) }
                .fold({ "${it.apps.size} Apps, ${it.neuLetzterLauf} neu (Schalter übergangen)" }, { "Fehler $it" })
        } else {
            d.netz.verkehr.aufnehmen(stapel)
        }
        Log.i(
            TAG,
            "netzverkehr_einspeisen paket=$paket domains=${domains.size} ohne_name=$ohne " +
                "verbindungen=${verbindungen.size} ereignisse=${stapel.size}: $text",
        )
    }

    /** `1.1.1.1:853`, `[2606:4700:4700::1111]:443` → Adresse und Port; `null` = keine Angabe. */
    private fun zielPort(roh: String): Pair<String, Int>? {
        val t = roh.trim()
        val port = t.substringAfterLast(':', "").toIntOrNull() ?: return null
        val ziel = t.substringBeforeLast(':').removePrefix("[").removeSuffix("]")
        return (ziel to port).takeIf { ziel.isNotEmpty() }
    }

    /**
     * F-Netzprotokoll-Auswertung (1.1.0): den Zeitraum des Stapels (± 1 min) im Sperrverlauf als gesperrt bzw.
     * entsperrt vortäuschen – so zählt „Verkehr bei Sperre“ ohne echte Sperre zur richtigen Zeit.
     */
    private fun sperreVortaeuschen(d: de.ble1st.vigil.Dienste, stapel: List<Netzeintrag>, gesperrt: Boolean) {
        val von = (stapel.minOfOrNull { it.t } ?: return) - MINUTE
        val bis = stapel.maxOf { it.t } + MINUTE
        val lage = if (gesperrt) Sperrlage.GESPERRT else Sperrlage.ENTSPERRT
        val r = d.daten.sperrverlauf.aendern(d.uhr.wandMs()) { Sperrverlaeufe.ueberschreiben(it, von, bis, lage) }
        Log.i(TAG, "netzverkehr_einspeisen Sperrverlauf $von..$bis $lage: ${r.isSuccess}")
    }

    private fun netzStand(d: de.ble1st.vigil.Dienste, paket: String?) {
        val l = d.netz.verkehr.lage()
        val s = l.stand
        if (s == null) {
            Log.i(TAG, "netzverkehr_stand: nicht lesbar")
            return
        }
        val (neu, apps) = Netzverkehr.neuGesamt(s)
        Log.i(TAG,
            "netzverkehr_stand imSoll=${l.imSoll} aufzeichnen=${l.aufzeichnen} ausdruecklich=${l.ausdruecklich} " +
                "apps=${s.apps.size} domains=${s.apps.values.sumOf { it.domains.size }} neu=$neu inApps=$apps " +
                "neuLetzterLauf=${s.neuLetzterLauf} grundlinie=${s.grundlinieMs} vonHand=${s.grundlinieVonHand} " +
                "beginn=${s.beginnMs} automatischAb=${s.automatischAbMs} bytes=${d.daten.netzverkehr.bytes()}")
        Netzverkehr.uebersicht(s).take(ZEILEN).forEach { z ->
            Log.i(TAG, "netzverkehr_stand app=${z.paket} domains=${z.domains} neu=${z.neu} ohneName=${z.ohneName}")
        }
        if (paket != null) {
            Netzverkehr.domains(s, paket).take(ZEILEN).forEach { (dom, x) ->
                Log.i(TAG, "netzverkehr_stand $paket $dom n=${x.anzahl} neu=${s.neu(x)} zuletzt=${x.zuletztMs}")
            }
        }
    }

    private fun entsperrEinspeisen(d: de.ble1st.vigil.Dienste, i: Intent) {
        val jetzt = d.uhr.wandMs()
        val basis = jetzt - i.getIntExtra("vor_tagen", 0) * Netzverkehr.TAG_MS
        val nachts = i.getBooleanExtra("nachts", false)
        val start = if (nachts) nachtBeginn(basis) else basis -
            (i.getIntExtra("entsperrungen", ENTSPERRUNGEN) + 1) * MINUTE
        val staerke = if (i.getBooleanExtra("biometrie", false)) "0" else "1"
        val eintraege = mutableListOf<Sicherheitslogeintrag>()
        val fehl = i.getIntExtra("fehl", 1).coerceIn(0, MAX)
        repeat(fehl) { n ->
            eintraege += eintrag(Sicherheitstag.KEYGUARD_DISMISS_AUTH_ATTEMPT, start + n, "0", staerke)
        }
        repeat(i.getIntExtra("entsperrungen", ENTSPERRUNGEN).coerceIn(0, MAX)) { n ->
            val t = start + MAX + n * (if (nachts) NACHT_ABSTAND else MINUTE)
            eintraege += eintrag(Sicherheitstag.KEYGUARD_DISMISS_AUTH_ATTEMPT, t, "1", staerke)
            eintraege += eintrag(Sicherheitstag.KEYGUARD_DISMISSED, t + ENTSPERRT_NACH_MS)
            eintraege += eintrag(Sicherheitstag.KEYGUARD_SECURED, t + GESPERRT_NACH_MS)
        }
        Log.i(TAG, "entsperr_einspeisen ${eintraege.size} Einträge: ${d.entsperrchronik.aufnehmen(eintraege)}")
    }

    /** 23:30 Uhr Ortszeit des Vortags von [ms] (die Entsperrungen liegen dann zwischen 23:30 und etwa 0:30). */
    private fun nachtBeginn(ms: Long): Long {
        val zone = java.time.ZoneId.systemDefault()
        val tag = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().minusDays(1)
        return tag.atTime(NACHT_STUNDE, NACHT_MINUTE).atZone(zone).toInstant().toEpochMilli()
    }

    private fun eintrag(tag: Sicherheitstag, ms: Long, vararg daten: String) =
        Sicherheitslogeintrag(DEBUG_ID, tag.nummer, ms * NS_JE_MS, daten.toList())

    private fun entsperrStand(d: de.ble1st.vigil.Dienste) {
        val l = d.entsperrchronik.lage()
        val e = l.eintraege
        Log.i(TAG, "entsperr_stand imSoll=${l.imSoll} eintraege=${e?.size ?: "nicht lesbar"}")
        val zone = java.time.ZoneId.systemDefault()
        val versatz: (Long) -> Long = { ms ->
            zone.rules.getOffset(java.time.Instant.ofEpochMilli(ms)).totalSeconds * MS_JE_S
        }
        Entsperrchronik.tage(e.orEmpty(), versatz).take(ZEILEN).forEach { t ->
            Log.i(TAG, "entsperr_stand tag=${java.time.LocalDate.ofEpochDay(t.tag)} entsperrungen=${t.entsperrungen} " +
                "fehl=${t.fehlversuche} nachts=${t.nachts} erste=${t.ersteMs} letzte=${t.letzteMs}")
        }
    }

    private companion object {
        const val TAG = "VigilDebug"
        const val DEBUG_PAKET = "de.ble1st.vigil.debugtest"
        const val DEBUG_ID = -1L
        const val MAX = 200
        const val ZEILEN = 20
        const val MINUTE = 60_000L
        const val SEKUNDE = 1_000L
        const val NACHT_ABSTAND = 20 * 60_000L
        const val NACHT_STUNDE = 23
        const val NACHT_MINUTE = 30
        const val NS_JE_MS = 1_000_000L
        const val MS_JE_S = 1000L
        const val ADRESSEN = 250
        const val HTTPS = 443
        const val ENTSPERRUNGEN = 3
        const val ENTSPERRT_NACH_MS = 300L
        const val GESPERRT_NACH_MS = 30_000L
    }
}
