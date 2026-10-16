package de.ble1st.vigil.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.VigilApplication
import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Automaten
import de.ble1st.vigil.kern.automatik.Eingang
import de.ble1st.vigil.kern.automatik.Funk
import de.ble1st.vigil.kern.automatik.Netzweg
import de.ble1st.vigil.kern.automatik.Netzweglage
import de.ble1st.vigil.kern.automatik.Simzustand
import de.ble1st.vigil.kern.automatik.Termin
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.laufzeit.anker.Usbkennung
import de.ble1st.vigil.laufzeit.automatik.AutomatikAusfuehrer
import java.time.Instant

/**
 * **Nur Debug-Build** (Plan §6.4 Regel 8): Automaten #25–#31 am Emulator (M5 Dl. 1). Der Emulator hat keinen
 * Sperrbildschirm – Befehle mit `--ez gesperrt true` laufen deshalb durch einen **eigenen** Ausführer mit dem
 * Debug-Fakt „gesperrt“ (alle übrigen Ports echt: Pfad, Besitzlisten, Alarme, Pipeline, Neustart-Weg). Geschützt mit
 * `android.permission.DUMP` (nur die adb-Shell); alles auf dem Strang.
 *
 * `adb shell am broadcast -n de.ble1st.vigil/.debug.AutomatikDebugReceiver --es befehl <befehl> [Extras]`:
 * * `usb_state --ez connected true --ez gesperrt true [--ez zubehoer true] [--es aoa "Hersteller|Modell"]` –
 *   synthetische USB-Datenverbindung (Grundlinie „aus“, dann die Flanke); nach 3 s `USB_BEI_SPERRE` oder „vertraut“.
 *   `aoa` gilt nur für diesen Befehl als verbunden (V-M5-04);
 * * `signal --es art BILDSCHIRM_AUS|BILDSCHIRM_AN|ENTSPERRT|BOOT [--ez gesperrt true]` – ein Automaten-Eingang;
 * * `zubehoer_merken --es kennung "Hersteller|Modell" [--es name …]` – wie Anstecken bei entsperrtem Gerät;
 * * `zubehoer_vertrauen --es kennung <k> [--ez vertraut false]` – **Debug ohne PIN** (`src/main`: Seite Automatik,
 *   Dl. 4);
 * * `zubehoer` – die Zubehör-Liste;
 * * `inaktivitaet_jetzt [--ez gesperrt true] [--ez echt true]` – Inaktivitäts-Alarm sofort (echt: über AlarmManager
 *   und den echten Empfänger mit echtem Sperrzustand);
 * * `taeglich_jetzt [--ez gesperrt true]` – Alarm des täglichen Neustarts sofort;
 * * `alarme` – je Alarm `geplant` (`FLAG_NO_CREATE`), gespeicherter Termin, Restzeit, Versuche; dazu der
 *   Neustart-Merker (Anlass des letzten Vigil-eigenen Neustarts);
 * * `alarm_verlieren --es art INAKTIVITAET|TAEGLICHER_NEUSTART` – nur den `PendingIntent` absagen (Termin bleibt),
 *   wie nach `force-stop` (V-M5-11);
 * * `frist --ei minuten <10|30|60|…>` / `uhrzeit --ei minute <0|60|…|1380>` – Automatik-Werte (Debug ohne PIN);
 * * `selbstheilung` – Termin-Selbstheilung #50 jetzt;
 * * `besitzliste` – Besitzlisten der Laufzeitwirkungen;
 * * `lage` – die Lage der Automaten.
 *
 * Seit M5 Dl. 3 (Netz-Automaten #38–#41, synthetisch – der Emulator hat ein Modem, die SIM wird nie angefasst):
 * * `sim_test [--ez gesperrt true] [--ez echt_frist true]` – synthetischer Übergang Slot 0 BEREIT → FEHLT im
 *   selben Boot (Notschalter wird dafür eingeschaltet); ohne `echt_frist` wird der echte `SIM_FRIST`-Alarm wieder
 *   abgesagt, damit der echte Ausführer (Emulator: entsperrt) nicht dazwischenfunkt;
 * * `sim_entsperrt` – Eingang `ENTSPERRT` mit offener Frist ⇒ Abbruch (Ereignis bleibt, keine Reaktion);
 * * `sim_frist [--ez gesperrt true]` – Frist-Ende jetzt (Slot 0 FEHLT) ⇒ Reaktion `SPERREN` (Standard);
 * * `offline_test --ei minuten 30 [--es schwellen 15,30,60,120]` – synthetische Offline-Marke vor n Minuten,
 *   Eingang `Takt` mit „kein Netz“; der nächste echte Eingang (online) setzt die Marke zurück;
 * * `netzweg_test --ez mobilfunk false [--ez gesperrt true] [--ez soll true]` – Netzweg mit synthetischem
 *   Mobilfunkweg; `soll true` rechnet nur den Plan mit `wifi_state` im Soll (nie am Emulator setzen, E-53);
 * * `funk_aus_jetzt [--es funk WLAN|BT] [--ez direkt true]` – Funk-Auto-Aus mit abgelaufener Leerlauf-Marke bzw.
 *   `direkt` das Abschalten selbst (Device-Owner-Ausnahme belegen; danach `svc wifi enable`);
 * * `automatik_werte [--ez sim true] [--es schwellen 15,30] [--ez wlan true] [--ez bt true] [--ei funk_minuten 15]
 *   [--ez hotspot true] [--ez mikrofon true] [--ez kamera true]` – Automatik-Einstellungen **ohne PIN** (Debug;
 *   `src/main`: Seite Automatik, Dl. 4; `mikrofon` = N18 Mikrofon bei Sperre stummschalten, `kamera` = Kamera bei
 *   Sperre abschalten – Beleg: danach `signal --es art BILDSCHIRM_AUS --ez gesperrt true`, `dumpsys device_policy`);
 * * `reaktion_setzen --es art <ART> --es aktionen "MELDEN,SPERREN" [--ez standard true]` – E-13 über den
 *   Änderungspfad (Oberfläche, simulierte PIN wie `setzen`).
 */
class AutomatikDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ende = goAsync()
        val d = (context.applicationContext as VigilApplication).dienste
        val befehl = intent.getStringExtra("befehl").orEmpty()
        d.strang.einreihen {
            runCatching { ausfuehren(context.applicationContext, d, befehl, intent) }
                .onFailure { Log.e(TAG, "$befehl: Fehler ${it.javaClass.simpleName}: ${it.message}") }
            ende.finish()
        }
    }

    @Suppress("CyclomaticComplexMethod") // ein Zweig je Befehl
    private fun ausfuehren(app: Context, d: Dienste, befehl: String, i: Intent) {
        val gesperrt = if (i.hasExtra("gesperrt")) i.getBooleanExtra("gesperrt", false) else null
        when (befehl) {
            "usb_state" -> usb(app, d, i, gesperrt)
            "signal" -> {
                val e = when (i.getStringExtra("art")) {
                    "BILDSCHIRM_AUS" -> Eingang.BildschirmAus
                    "BILDSCHIRM_AN" -> Eingang.BildschirmAn
                    "ENTSPERRT" -> Eingang.Entsperrt
                    "BOOT" -> Eingang.Boot
                    else -> error("--es art BILDSCHIRM_AUS|BILDSCHIRM_AN|ENTSPERRT|BOOT")
                }
                val kopf = "signal ${i.getStringExtra("art")} gesperrt=${gesperrt ?: "echt"}"
                melden(kopf, ausfuehrer(d, gesperrt).verarbeiten(e))
                Log.i(TAG, "besitzliste: ${d.daten.besitz.lesen().getOrNull()}")
            }
            "zubehoer_merken" -> {
                val k = requireNotNull(i.getStringExtra("kennung")) { "--es kennung fehlt" }
                val z = Zubehoer(k, i.getStringExtra("name") ?: k.replace('|', ' '), d.uhr.wandMs())
                Log.i(TAG, "zubehoer_merken $k: ${d.daten.zubehoer.merken(z)}")
            }
            "zubehoer_vertrauen" -> {
                val k = requireNotNull(i.getStringExtra("kennung")) { "--es kennung fehlt" }
                val v = i.getBooleanExtra("vertraut", true)
                Log.i(TAG, "zubehoer_vertrauen $k vertraut=$v (Debug, ohne PIN): ${d.daten.zubehoer.vertrauen(k, v)}")
            }
            "zubehoer" -> d.daten.zubehoer.lesen().forEach { z ->
                val g = zeit(z.gesehenWandMs)
                Log.i(TAG, "zubehoer ${z.schluessel} name=${z.name} aoa=${z.istAoa} vertraut=${z.vertraut} gesehen=$g")
            }
            "inaktivitaet_jetzt" -> inaktivitaet(d, i, gesperrt)
            "taeglich_jetzt" -> {
                val e = Eingang.Alarm(Alarmart.TAEGLICHER_NEUSTART)
                melden("taeglich_jetzt gesperrt=${gesperrt ?: "echt"}", ausfuehrer(d, gesperrt).verarbeiten(e))
            }
            "alarme" -> alarme(d)
            "alarm_verlieren" -> {
                val art = Alarmart.valueOf(requireNotNull(i.getStringExtra("art")) { "--es art fehlt" })
                Log.i(TAG, "alarm_verlieren $art: ${d.alarme.loeschen(art)} geplant=${d.alarme.geplant(art)}")
            }
            "frist", "uhrzeit" -> werte(d, befehl, i)
            "selbstheilung" -> Log.i(TAG, "selbstheilung: ${d.automatik.selbstheilung()}")
            "besitzliste" -> {
                val b = d.daten.besitz.lesen().getOrElse { "unlesbar (${it.javaClass.simpleName})" }
                Log.i(TAG, "besitzliste: $b")
            }
            "lage" -> Log.i(TAG, "lage: ${d.automatik.lage()}")
            in KioskDebugBefehle.BEFEHLE -> KioskDebugBefehle(app, d).ausfuehren(befehl, i)
            in NetzDebugBefehle.BEFEHLE -> NetzDebugBefehle(d, ::ausfuehrer, ::melden).ausfuehren(befehl, i, gesperrt)
            else -> Log.w(TAG, "unbekannter Befehl „$befehl“ – $BEFEHLE")
        }
    }

    private fun inaktivitaet(d: Dienste, i: Intent, gesperrt: Boolean?) {
        d.daten.termine.schreiben(Termin(Alarmart.INAKTIVITAET, d.uhr.laufMs(), d.zustand.boot()))
        if (i.getBooleanExtra("echt", false)) {
            Log.i(TAG, "inaktivitaet_jetzt echt: ${d.alarme.planen(Alarmart.INAKTIVITAET, d.uhr.laufMs())}")
        } else {
            val e = Eingang.Alarm(Alarmart.INAKTIVITAET)
            melden("inaktivitaet_jetzt gesperrt=${gesperrt ?: "echt"}", ausfuehrer(d, gesperrt).verarbeiten(e))
        }
    }

    private fun werte(d: Dienste, befehl: String, i: Intent) {
        val alt = d.daten.werte.lesen()
        val neu = if (befehl == "frist") {
            alt.copy(inaktivitaetMinuten = i.getIntExtra("minuten", alt.inaktivitaetMinuten))
        } else {
            alt.copy(neustartMinute = i.getIntExtra("minute", alt.neustartMinute))
        }
        Log.i(TAG, "$befehl (Debug, ohne PIN): ${d.daten.werte.schreiben(neu)} werte=$neu")
    }

    private fun usb(app: Context, d: Dienste, i: Intent, gesperrt: Boolean?) {
        val verbunden = i.getBooleanExtra("connected", true)
        val aoa = i.getStringExtra("aoa")
        val a = ausfuehrer(d, gesperrt) { Usbkennung.verbunden(app) + listOfNotNull(aoa) }
        // Grundlinie „keine Daten“, dann die Flanke (der echte Anker liefert sie über USB_STATE).
        a.verarbeiten(Eingang.UsbZustand(daten = false, zubehoerModus = false, anfang = false))
        val e = Eingang.UsbZustand(verbunden, i.getBooleanExtra("zubehoer", false), anfang = false)
        melden("usb_state connected=$verbunden gesperrt=${gesperrt ?: "echt"} aoa=${aoa ?: "-"}", a.verarbeiten(e))
    }

    private fun alarme(d: Dienste) {
        val termine = d.daten.termine.lesen()
        Alarmart.entries.forEach { art ->
            val t = termine[art]
            val rest = t?.let { if (art.wanduhr) it.zeitpunktMs - d.uhr.wandMs() else it.zeitpunktMs - d.uhr.laufMs() }
            val wann = t?.let { if (art.wanduhr) zeit(it.zeitpunktMs) else "lauf=${it.zeitpunktMs} boot=${it.boot}" }
            Log.i(
                TAG,
                "alarm ${art.name} gebaut=${art.gebaut} geplant=${d.alarme.geplant(art)} termin=${wann ?: "-"} " +
                    "restMs=${rest ?: "-"} versuche=${t?.versuche ?: "-"}",
            )
        }
        Log.i(TAG, "neustartmerker: ${d.daten.neustart.lesen()}")
    }

    /** Eigener Ausführer mit Debug-Fakt „gesperrt“ (`null` = echter Sperrzustand). */
    private fun ausfuehrer(
        d: Dienste,
        gesperrt: Boolean?,
        verbunden: (() -> List<String>)? = null,
    ): AutomatikAusfuehrer = ausfuehrer(d, gesperrt, Netzfakten(), verbunden)

    /** Eigener Ausführer mit Debug-Fakten (`null` je Fakt = echt). */
    private fun ausfuehrer(
        d: Dienste,
        gesperrt: Boolean?,
        netz: Netzfakten,
        verbunden: (() -> List<String>)? = null,
    ): AutomatikAusfuehrer {
        if (gesperrt == null && verbunden == null && netz == Netzfakten()) return d.automatik
        val echt = d.automatikumgebung()
        val u = d.automatikumgebung(
            gesperrt = gesperrt?.let { g -> { g } } ?: echt.lage.gesperrt,
            verbunden = verbunden ?: echt.lage.verbunden,
            sim = netz.sim?.let { s -> { s } } ?: echt.lage.sim,
            online = netz.online?.let { o -> { o } } ?: echt.lage.online,
            netzweg = netz.netzweg?.let { n -> { n } } ?: echt.lage.netzweg,
        )
        return AutomatikAusfuehrer(u)
    }

    private fun melden(kopf: String, zeilen: List<String>) {
        Log.i(TAG, "$kopf: ${zeilen.size} Befehle")
        zeilen.forEach { Log.i(TAG, "$kopf → $it") }
    }

    private fun zeit(ms: Long): String = Instant.ofEpochMilli(ms).toString()

    private companion object {
        const val TAG = "VigilDebug"
        val BEFEHLE = "usb_state | signal | zubehoer_merken | zubehoer_vertrauen | zubehoer | " +
            "inaktivitaet_jetzt | taeglich_jetzt | alarme | alarm_verlieren | frist | uhrzeit | selbstheilung | " +
            "besitzliste | lage | " + NetzDebugBefehle.BEFEHLE.joinToString(" | ")
    }
}

/** Debug-Fakten der Netz-Automaten (`null` = echt). */
data class Netzfakten(
    val sim: Map<Int, Simzustand>? = null,
    val online: Boolean? = null,
    val netzweg: Netzweglage? = null,
)

/** **Nur Debug-Build:** Befehle der Netz-Automaten #38–#41 und der Reaktionswahl (M5 Dl. 3), siehe oben. */
class NetzDebugBefehle(
    private val d: Dienste,
    private val ausfuehrer: (Dienste, Boolean?, Netzfakten, (() -> List<String>)?) -> AutomatikAusfuehrer,
    private val melden: (String, List<String>) -> Unit,
) {
    fun ausfuehren(befehl: String, i: Intent, gesperrt: Boolean?) {
        when (befehl) {
            "sim_test" -> simTest(gesperrt ?: true, i.getBooleanExtra("echt_frist", false))
            "sim_entsperrt" -> melden("sim_entsperrt", a(false).verarbeiten(Eingang.Entsperrt))
            "sim_frist" -> melden(
                "sim_frist gesperrt=${gesperrt ?: true}",
                a(gesperrt ?: true, Netzfakten(sim = mapOf(0 to Simzustand.FEHLT)))
                    .verarbeiten(Eingang.Alarm(de.ble1st.vigil.kern.automatik.Alarmart.SIM_FRIST)),
            )
            "offline_test" -> offline(i)
            "netzweg_test" -> netzweg(i, gesperrt)
            "funk_aus_jetzt" -> funkAus(i)
            "automatik_werte" -> werte(i)
            "reaktion_setzen" -> ReaktionDebug(d).setzen(i)
        }
    }

    private fun a(gesperrt: Boolean?, netz: Netzfakten = Netzfakten()) = ausfuehrer(d, gesperrt, netz, null)

    private fun simTest(gesperrt: Boolean, echtFrist: Boolean) {
        val w = d.daten.werte.lesen()
        if (!w.simNotschalter) {
            Log.i(TAG, "sim_test: Notschalter an ${d.daten.werte.schreiben(w.copy(simNotschalter = true))}")
        }
        val bereit = a(gesperrt, Netzfakten(sim = mapOf(0 to Simzustand.BEREIT)))
        melden("sim_test Grundlinie BEREIT", bereit.verarbeiten(Eingang.SimWechsel))
        val fehlt = a(gesperrt, Netzfakten(sim = mapOf(0 to Simzustand.FEHLT)))
        melden("sim_test BEREIT → FEHLT gesperrt=$gesperrt", fehlt.verarbeiten(Eingang.SimWechsel))
        if (!echtFrist) {
            val r = d.alarme.loeschen(de.ble1st.vigil.kern.automatik.Alarmart.SIM_FRIST)
            Log.i(TAG, "sim_test: echter SIM_FRIST-Alarm abgesagt ($r) – weiter mit sim_frist oder sim_entsperrt")
        }
        Log.i(TAG, "sim_test netzstand: ${runCatching { d.daten.netz.lesen() }.getOrNull()}")
    }

    private fun offline(i: Intent) {
        val minuten = i.getIntExtra("minuten", OFFLINE_STANDARD)
        i.getStringExtra("schwellen")?.let { s ->
            val w = d.daten.werte.lesen()
            val neu = w.copy(offlineSchwellen = s.split(',').mapNotNull { it.trim().toIntOrNull() }.toSortedSet())
            Log.i(TAG, "offline_test Schwellen ${neu.offlineSchwellen}: ${d.daten.werte.schreiben(neu)}")
        }
        val stand = runCatching { d.daten.netz.lesen() }.getOrDefault(de.ble1st.vigil.kern.automatik.Netzstand())
        val marke = stand.copy(
            boot = d.zustand.boot(),
            offlineSeitLaufMs = d.uhr.laufMs() - minuten * MINUTE_MS,
            offlineGefeuert = emptySet(),
        )
        Log.i(TAG, "offline_test Marke vor $minuten min: ${d.daten.netz.schreiben(marke)}")
        melden("offline_test", a(null, Netzfakten(online = false)).verarbeiten(Eingang.Takt))
    }

    private fun netzweg(i: Intent, gesperrt: Boolean?) {
        val mobil = i.getBooleanExtra("mobilfunk", false)
        val lage = if (mobil) Netzweglage(true, false, true) else Netzweglage(false, false, false)
        val a = a(gesperrt, Netzfakten(netzweg = lage))
        if (i.getBooleanExtra("soll", false)) {
            // Nur rechnen: wifi_state im Soll (nie am Emulator setzen, E-53).
            val l = a.lage().let { it.copy(soll = it.soll + Netzweg.WLAN_SCHALTER) }
            val (_, plan) = Automaten.auf(Eingang.Takt, l, a.forensik)
            Log.i(TAG, "netzweg_test (nur Plan, wifi_state im Soll) grund=${Netzweg.grund(l, l.netz ?: return)}")
            plan.forEach { Log.i(TAG, "netzweg_test Plan → $it") }
            return
        }
        melden("netzweg_test mobilfunk=$mobil gesperrt=${gesperrt ?: "echt"}", a.verarbeiten(Eingang.Takt))
        Log.i(TAG, "besitzliste: ${d.daten.besitz.lesen().getOrNull()}")
    }

    private fun funkAus(i: Intent) {
        val funk = i.getStringExtra("funk")?.let { Funk.valueOf(it) }
        if (i.getBooleanExtra("direkt", false)) {
            (funk?.let(::listOf) ?: Funk.entries).forEach { f ->
                Log.i(TAG, "funk_aus_jetzt direkt $f: ${d.funk.aus(f)}")
            }
            return
        }
        Log.i(TAG, "funk_aus_jetzt lage: ${d.funk.funklage()}")
        // Leerlauf-Marken auf „seit der Frist“ zurückdatieren, dann den Alarm-Eingang verarbeiten.
        val w = d.daten.werte.lesen()
        val stand = runCatching { d.daten.netz.lesen() }.getOrDefault(de.ble1st.vigil.kern.automatik.Netzstand())
        val alt = d.uhr.laufMs() - w.funkAusMinuten * MINUTE_MS
        d.daten.netz.schreiben(stand.copy(boot = d.zustand.boot(), wlanLeerSeitLaufMs = alt, btLeerSeitLaufMs = alt))
        melden(
            "funk_aus_jetzt wlan=${w.funkAusWlan} bt=${w.funkAusBt}",
            d.automatik.verarbeiten(Eingang.Alarm(de.ble1st.vigil.kern.automatik.Alarmart.FUNK_AUS)),
        )
    }

    private fun werte(i: Intent) {
        val w = d.daten.werte.lesen()
        val neu = w.copy(
            simNotschalter = if (i.hasExtra("sim")) i.getBooleanExtra("sim", false) else w.simNotschalter,
            offlineSchwellen = i.getStringExtra("schwellen")?.let { s ->
                s.split(',').mapNotNull { it.trim().toIntOrNull() }.toSortedSet()
            } ?: w.offlineSchwellen,
            funkAusWlan = if (i.hasExtra("wlan")) i.getBooleanExtra("wlan", false) else w.funkAusWlan,
            funkAusBt = if (i.hasExtra("bt")) i.getBooleanExtra("bt", false) else w.funkAusBt,
            funkAusMinuten = i.getIntExtra("funk_minuten", w.funkAusMinuten),
            hotspotBeiSperre = schalter(i, "hotspot", w.hotspotBeiSperre),
            mikrofonBeiSperre = schalter(i, "mikrofon", w.mikrofonBeiSperre),
            kameraBeiSperre = schalter(i, "kamera", w.kameraBeiSperre),
        )
        Log.i(TAG, "automatik_werte (Debug, ohne PIN): ${d.daten.werte.schreiben(neu)} werte=$neu")
        Log.i(TAG, "automatik_werte selbstheilung: ${d.automatik.selbstheilung()}")
    }

    companion object {
        val BEFEHLE: Set<String> = setOf(
            "sim_test", "sim_entsperrt", "sim_frist", "offline_test", "netzweg_test", "funk_aus_jetzt",
            "automatik_werte", "reaktion_setzen",
        )
        private const val TAG = "VigilDebug"
        private const val MINUTE_MS = 60_000L
        private const val OFFLINE_STANDARD = 30
    }

    /** Bool-Extra, falls vorhanden – sonst der bisherige Wert. */
    private fun schalter(i: Intent, name: String, bisher: Boolean): Boolean =
        if (i.hasExtra(name)) i.getBooleanExtra(name, false) else bisher
}
