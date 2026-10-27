package de.ble1st.vigil.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.VigilApplication
import de.ble1st.vigil.kern.waechter.Fremddienststand
import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag
import de.ble1st.vigil.kern.waechter.Sicherheitslogwaechter
import de.ble1st.vigil.kern.waechter.Sicherheitstag
import de.ble1st.vigil.kern.waechter.Waechter
import java.time.Instant

/**
 * **Nur Debug-Build** (Plan §6.4 Regel 8): Befehle für die Wächter K-B (Emulatortest M4 Dl. 2, V-M4-01…07, 11).
 * Geschützt mit `android.permission.DUMP` (nur die adb-Shell). Alles läuft auf dem Strang der App (`goAsync`).
 *
 * `adb shell am broadcast -n de.ble1st.vigil/.debug.WaechterDebugReceiver --es befehl <befehl> [Extras]`:
 * * `lauf --es id <WAECHTER>` – einen Wächter jetzt laufen lassen (`BEDIENUNGSHILFEN`, `OVERLAY`, … oder `alle`);
 * * `grundlinie_uebernehmen --es id <WAECHTER>` – Grundlinie = Ist; **hier ohne PIN** (in `src/main` nur über
 *   `Dienste.grundlinieUebernehmen` mit frischer PIN, Oberfläche in Dl. 4);
 * * `zustand` – je Wächter Gesundheit und Grundlinie, dazu „fremder Dienst aktiv“ (#24) und die nur gezählten
 *   Hinweise (E-60);
 * * `seclog_test --es tag <TAG_…> [--es daten "a|b|c"]` – speist einen **synthetischen** Sicherheitsprotokoll-Eintrag
 *   in die Tag → Stufe-Tabelle (Herkunft „Debug-Test“); ohne `daten` passende Beispielwerte je Tag.
 *
 * Seit M4 Dl. 3 ([AppDebugBefehle]): `app_pruefen --es paket <pkg>`, `zero_trust_abgleich`, `freigeben --es paket
 * <pkg>` (Debug ohne PIN), `rechte_entziehen --es paket <pkg>`, `uhr_test --el sprung_ms <ms>`, `datentraeger_test
 * --ez ein true|false`, `konto_test [--ez weg true]`.
 *
 * Seit M5 Dl. 3: `ausfall_test --es id <WAECHTER>` (E-84) – Ausfall-Meldung WARNUNG mit Deep-Link.
 *
 * #68 (Prüfmechanismus strenges Private DNS): `dns_jetzt` – Netz-Gesundheit unter dem gesetzten strengen Anbieter
 * jetzt prüfen (sonst erst nach der Gnadenfrist bzw. im 6-h-Takt); loggt die Zeile des Wächters.
 *
 * Seit M5 Dl. 2 ([FremdhandDebugBefehle]): `fehlversuch --ei anzahl n [--ez richtig true]`, `displaysperre_test
 * [--ez sicher false] [--ei stufe <DPM>] [--ez soll true]`, `biometrie_test`, `boot_spur [--ez shutdown false]
 * [--ez safe true] [--ei luecke n] [--ez vigil true]`, `notfall_pin_setzen --es pin <Ziffern> [--ez entfernen true]`.
 *
 * Seit 16.10.2026 ([HerkunftDebugBefehle]): `grundlinie_zuruecksetzen --es id <WAECHTER>`, `installer_bestaetigen
 * --es paket <pkg>`, `tracker_scan --es paket <pkg>`, `tracker_bilanz`, `bt_lesen`, `simulieren --es art <ART>`.
 *
 * F-Rufumleitung (1.1.0, [RufumleitungDebugBefehle]): `rufumleitung_test --ei slot <n> --ez an <b> [--ez gesperrt
 * <b>] [--ez neu true] [--ez sofort true]`, `rufumleitung_signal --ei slot <n> --ez an <b>`, `rufumleitung_lesen`.
 *
 * F-Eingriffswerkzeuge (1.1.0, [EingriffDebugBefehle]): `eingriff_test [--es befund <BEFUND>] [--es paket <pkg>]
 * [--es tags <t>] [--es typ <t>]`, `eingriff_pruefen --es paket <pkg>`, `eingriff_lesen`,
 * `eingriff_vertrauen --es paket <pkg|@system>`.
 *
 * F-Kamera/Mikrofon bei Sperre (1.1.0, [SensorDebugBefehle]): `sensor_sperre_test --es sensor kamera|mikrofon --ez an
 * <b> [--ez bildschirm_aus <b>] [--ez gesperrt <b>] [--ez anruf <b>] [--ez stumm <b>] [--ei sekunden <s>] [--ez neu
 * true]`, `sensor_sperre_lesen [--ez neu true]`.
 *
 * F-Bildschirmübertragung (1.1.0, [UebertragungDebugBefehle]): `anzeige_test --es art
 * extern|virtuell|uebertragung|simuliert|aufnahme --ez an <b> [--es name <n>] [--ez sicher <b>] [--ez gesperrt <b>]
 * [--ez bildschirm_aus <b>] [--ei breite <px> --ei hoehe <px>] [--ez neu true]`, `anzeige_lesen [--ez neu true]`,
 * `anzeige_vertrauen --es schluessel <k>`.
 *
 * F-WLAN-Wächter (1.1.0, [WlanDebugBefehle]): `wlan_test [--es sicherheit offen|wep|owe|wpa2|wpa3|eap|unbekannt]
 * [--es ssid <s>] [--es frueher <art>] [--ez gesperrt <b>] [--ez anmeldeseite <b>] [--ei frequenz <MHz>] [--ez mindest
 * <b>] [--ez neu true] [--ez trennen true]`, `wlan_lesen [--ez neu true] [--ez doppelt true [--el pause_ms <n>]]`
 * (Z-B1, 1.1.13: zweimal neu anmelden ohne Rückruf dazwischen), `wlan_vertrauen --es schluessel <k>`;
 * F-WLAN-Standortrecht (1.1.11): `wlan_ort --es fall entzug|standort_aus|aktiv|aus` (F-WLAN-Hintergrund, 1.1.14:
 * dazu `hintergrund|hintergrund_entzug`), `wlan_konfig --es ssid <s>
 * [--es sicherheit offen|wep|owe|wpa2|wpa3] [--ez feste_mac true] [--ez weg true] [--ez leeren true]`.
 *
 * F-Netzprotokoll-Auswertung (1.1.0, [NetzauswertungDebugBefehle]): `netzauswertung_lauf`, `netzauswertung_lesen
 * [--es paket <p>]`, `netzauswertung_vertrauen --es paket <p>`, `netzauswertung_beginn [--ei vor_tagen 8]`; Stapel
 * einspeisen mit `AuswerterDebugReceiver` `netzverkehr_einspeisen` (`--es verbindungen`, `--ez gesperrt`).
 *
 * I-3 (Feature-Test 1, 1.1.1, [MelderDebugBefehle]): `mitteilungen_test --ei anzahl <n> [--es stufe WARNUNG|GEFAHR]
 * [--ei ab <k>] [--ez reaktion true]`, `mitteilungen_lesen` – viele verschiedene Mitteilungen durch den echten Melder.
 * I-3c (Feature-Test 2, 1.1.2): `mitteilungen_test … --es zwinge kanal_stumm|app_aus|grenze|aus [--es kanal
 * warnungen|gefahr]` (vorgetäuschtes Hindernis) und `lauf --es id MELDER` (Probe der Benachrichtigungen).
 */
class WaechterDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ende = goAsync()
        val d = (context.applicationContext as VigilApplication).dienste
        val befehl = intent.getStringExtra("befehl").orEmpty()
        val id = intent.getStringExtra("id") ?: intent.getStringExtra("tag")
        val daten = intent.getStringExtra("daten")
        val paket = intent.getStringExtra("paket")
        val sprung = intent.getLongExtra("sprung_ms", SPRUNG_STANDARD)
        val schalter = intent.getBooleanExtra("ein", !intent.getBooleanExtra("weg", false))
        val app = context.applicationContext
        d.strang.einreihen {
            runCatching {
                val a = AppDebugBefehle(app, d)
                when (befehl) {
                    "app_pruefen" -> a.appPruefen(requireNotNull(paket) { "--es paket fehlt" })
                    "zero_trust_abgleich" -> a.zeroTrust()
                    "freigeben" -> a.freigeben(requireNotNull(paket) { "--es paket fehlt" })
                    "rechte_entziehen" -> a.rechteEntziehen(requireNotNull(paket) { "--es paket fehlt" })
                    "uhr_test" -> a.uhrTest(sprung)
                    "datentraeger_test" -> a.datentraegerTest(schalter)
                    "konto_test" -> a.kontoTest(weg = !schalter)
                    in FREMDHAND -> fremdhand(FremdhandDebugBefehle(d), befehl, intent)
                    else -> if (!bereich(app, d, befehl, intent)) ausfuehren(d, befehl, id, daten)
                }
            }
                .onFailure { Log.e(TAG, "$befehl: Fehler ${it.javaClass.simpleName}: ${it.message}") }
            ende.finish()
        }
    }

    /** Befehle der Feature-Runden (16.10.2026, 1.1.0) – je Bereich eine Klasse; `false` = keiner davon. */
    private fun bereich(app: Context, d: Dienste, befehl: String, i: Intent): Boolean {
        when (befehl) {
            in HerkunftDebugBefehle.BEFEHLE -> HerkunftDebugBefehle(app, d).ausfuehren(befehl, i)
            in RufumleitungDebugBefehle.BEFEHLE -> RufumleitungDebugBefehle(app, d).ausfuehren(befehl, i)
            in EingriffDebugBefehle.BEFEHLE -> EingriffDebugBefehle(app, d).ausfuehren(befehl, i)
            in SensorDebugBefehle.BEFEHLE -> SensorDebugBefehle(app, d).ausfuehren(befehl, i)
            in UebertragungDebugBefehle.BEFEHLE -> UebertragungDebugBefehle(app, d).ausfuehren(befehl, i)
            in WlanDebugBefehle.BEFEHLE -> WlanDebugBefehle(app, d).ausfuehren(befehl, i)
            in NetzauswertungDebugBefehle.BEFEHLE -> NetzauswertungDebugBefehle(d).ausfuehren(befehl, i)
            in MelderDebugBefehle.BEFEHLE -> MelderDebugBefehle(d).ausfuehren(befehl, i)
            else -> return false
        }
        return true
    }

    private fun ausfuehren(d: Dienste, befehl: String, id: String?, daten: String?) {
        when (befehl) {
            "lauf" -> lauf(d, id)
            "grundlinie_uebernehmen" -> {
                val w = waechter(id)
                val ok = d.waechter.uebernehmen(w, OHNE_PIN)
                Log.i(TAG, "grundlinie_uebernehmen ${w.name} ($OHNE_PIN): $ok")
            }
            "zustand" -> zustand(d)
            "seclog_test" -> seclog(d, requireNotNull(id) { "--es tag <TAG_…> fehlt" }, daten)
            "ausfall_test" -> ausfall(d, id)
            "dns_jetzt" -> Log.i(TAG, "dns_jetzt: ${d.dnswaechter.pruefen()}")
            else -> Log.w(TAG, "unbekannter Befehl „$befehl“ – lauf | grundlinie_uebernehmen | zustand | $NEU")
        }
    }

    /** M5 Dl. 2: Befehle „Gerät in fremder Hand“ (#32–#37, #43). */
    private fun fremdhand(f: FremdhandDebugBefehle, befehl: String, i: Intent) {
        when (befehl) {
            "fehlversuch" -> f.fehlversuch(i.getIntExtra("anzahl", 1), i.getBooleanExtra("richtig", false))
            "displaysperre_test" -> f.displaysperre(
                i.getBooleanExtra("sicher", false),
                i.getIntExtra("stufe", -1).takeIf { it >= 0 },
                i.getBooleanExtra("soll", false),
            )
            "biometrie_test" -> f.biometrie()
            "boot_spur" -> f.bootspur(
                shutdown = i.getBooleanExtra("shutdown", true),
                safe = i.getBooleanExtra("safe", false),
                luecke = i.getIntExtra("luecke", 0),
                vigil = i.getBooleanExtra("vigil", false),
            )
            "notfall_pin_setzen" -> f.notfallPin(i.getStringExtra("pin"), i.getBooleanExtra("entfernen", false))
        }
    }

    /**
     * **E-84** (M4-Gesamttest Befund 1): einen Wächter-**Ausfall** provozieren – über die echte Gesundheit (`Gesundheit
     * .ausfall`), also mit Ausfall-Meldung WARNUNG (Kanal `warnungen`) und Deep-Link `Waechter/{id}`. Der nächste
     * erfolgreiche Lauf des Wächters meldet die Rückkehr (`lauf --es id <id>`).
     */
    private fun ausfall(d: Dienste, id: String?) {
        val w = waechter(id)
        val folge = d.gesundheit.ausfall(w, "Debug: provozierter Ausfall (ausfall_test, E-84)")
        Log.i(TAG, "ausfall_test ${w.name}: $folge – Meldung Kanal warnungen, Deep-Link Waechter/${w.name}")
    }

    private fun waechter(id: String?): Waechter =
        Waechter.valueOf(requireNotNull(id) { "--es id <WAECHTER> fehlt" }.uppercase())

    private fun lauf(d: Dienste, id: String?) {
        // I-3c (Feature-Test 2, 1.1.2): der Melder ist kein Wächterlauf – `lauf --es id MELDER` prüft ihn wie die
        // Ausfall-Nachprüfung (Kanäle, Recht; ein vorgetäuschtes Hindernis aus `mitteilungen_test --es zwinge` zählt).
        if (id.equals(Waechter.MELDER.name, ignoreCase = true)) {
            Log.i(TAG, "lauf MELDER: ${d.laufzeit.melderPruefen()}")
            return
        }
        val berichte = if (id.equals("alle", ignoreCase = true)) {
            d.waechter.alle()
        } else {
            listOfNotNull(d.waechter.laufen(waechter(id)))
        }
        if (berichte.isEmpty()) Log.w(TAG, "lauf $id: nicht verdrahtet")
        berichte.forEach { b ->
            Log.i(TAG, "lauf ${b.waechter.name}: ${b.text} ereignisse=${b.ereignisse} ausfall=${b.ausfall ?: "-"}")
        }
    }

    private fun zustand(d: Dienste) {
        val gesundheit = d.gesundheit.stand()
        val linien = runCatching { d.daten.grundlinien.lesen() }
        d.waechter.waechter.sortedBy { it.ordinal }.forEach { w ->
            val g = gesundheit.von(w)
            val l = linien.getOrNull()?.von(w)
            val linie = when {
                linien.isFailure -> "Grundlinie unlesbar"
                l == null -> "keine Grundlinie"
                else -> "bekannt=${l.bekannt.size} gemeldet=${l.gemeldet.map { l.namen[it] ?: it }} " +
                    "fremdAktiv=${l.fremdAktiv} gesetzt=${zeit(l.gesetztWandMs)}"
            }
            Log.i(
                TAG,
                "zustand ${w.name} letzterLauf=${zeit(g.letzterLaufWandMs)} ausfall=${g.ausfall ?: "-"} $linie",
            )
        }
        Log.i(TAG, "zustand fremderDienst=${Fremddienststand(d.daten.grundlinien) { false }()} (FrischePin, E-31)")
        Log.i(TAG, "zustand gezaehlt=${d.ereignisse.gezaehlt()} (E-60/E-63)")
        Log.i(TAG, "zustand apps=${runCatching { d.daten.apps.lesen() }.getOrNull()}")
        Log.i(TAG, "zustand uhr=${runCatching { d.daten.uhrmarke.stand() }.getOrNull()}")
    }

    private fun seclog(d: Dienste, name: String, daten: String?) {
        val tag = Sicherheitstag.valueOf(name.removePrefix("TAG_").uppercase())
        val werte = daten?.split('|') ?: BEISPIEL[tag].orEmpty()
        val e = Sicherheitslogeintrag(-1, tag.nummer, System.currentTimeMillis() * NS_JE_MS, werte)
        val w = d.waechter.lauf(Waechter.SICHERHEITSPROTOKOLL) as? Sicherheitslogwaechter
        val b = requireNotNull(w) { "Sicherheitsprotokoll-Wächter nicht verdrahtet" }.auswerten(listOf(e), HERKUNFT)
        Log.i(TAG, "seclog_test ${tag.name} daten=$werte: ${b.text} ereignisse=${b.ereignisse}")
    }

    private fun zeit(ms: Long?): String = ms?.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).toString() } ?: "-"

    private companion object {
        const val TAG = "VigilDebug"
        const val HERKUNFT = "Debug-Test"

        /** Befund 7 (M4 Dl. 2): die Zustandszeile nennt den Debug-Weg, nie „mit PIN“. */
        const val OHNE_PIN = "Debug, ohne PIN"
        const val NS_JE_MS = 1_000_000L
        const val FREMD = "com.fremd.verwaltung"
        const val SPRUNG_STANDARD = 7_200_000L
        const val NEU = "seclog_test | ausfall_test | dns_jetzt | app_pruefen | zero_trust_abgleich | freigeben | " +
            "rechte_entziehen | uhr_test | datentraeger_test | konto_test | fehlversuch | displaysperre_test | " +
            "biometrie_test | boot_spur | " +
            "notfall_pin_setzen | grundlinie_zuruecksetzen | installer_bestaetigen | tracker_scan | " +
            "tracker_bilanz | bt_lesen | simulieren"
        val FREMDHAND = setOf("fehlversuch", "displaysperre_test", "biometrie_test", "boot_spur", "notfall_pin_setzen")

        /** Beispielwerte, die die Tabelle auslösen (Warden-Datenformat je Tag). */
        val BEISPIEL: Map<Sicherheitstag, List<String>> = mapOf(
            Sicherheitstag.CERT_AUTHORITY_INSTALLED to listOf("1", "CN=Vigil Test-CA", "0"),
            Sicherheitstag.OS_STARTUP to listOf("orange", "enforcing"),
            Sicherheitstag.CRYPTO_SELF_TEST_COMPLETED to listOf("0"),
            Sicherheitstag.KEY_INTEGRITY_VIOLATION to listOf("vigil_test_alias", "1000"),
            Sicherheitstag.USER_RESTRICTION_REMOVED to listOf(FREMD, "0", "no_sms"),
            Sicherheitstag.USER_RESTRICTION_ADDED to listOf(FREMD, "0", "no_sms"),
            Sicherheitstag.BACKUP_SERVICE_TOGGLED to listOf(FREMD, "0", "1"),
            Sicherheitstag.PASSWORD_CHANGED to listOf("0", "0"),
            Sicherheitstag.PASSWORD_COMPLEXITY_SET to listOf(FREMD, "0", "6", "0", "0", "0", "0", "0", "0", "0"),
            Sicherheitstag.PASSWORD_COMPLEXITY_REQUIRED to listOf(FREMD, "0", "0", "65536"),
            Sicherheitstag.CAMERA_POLICY_SET to listOf(FREMD, "0", "0", "1"),
            Sicherheitstag.MAX_SCREEN_LOCK_TIMEOUT_SET to listOf(FREMD, "0", "0", "30000"),
            Sicherheitstag.MAX_PASSWORD_ATTEMPTS_SET to listOf(FREMD, "0", "0", "10"),
            Sicherheitstag.KEYGUARD_DISABLED_FEATURES_SET to listOf(FREMD, "0", "0", "16"),
            Sicherheitstag.PASSWORD_EXPIRATION_SET to listOf(FREMD, "0", "0", "0"),
            Sicherheitstag.PASSWORD_HISTORY_LENGTH_SET to listOf(FREMD, "0", "0", "5"),
            Sicherheitstag.REMOTE_LOCK to listOf(FREMD, "0", "0"),
        )
    }
}
