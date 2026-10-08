package de.ble1st.vigil.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.VigilApplication
import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Eingang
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
    ): AutomatikAusfuehrer {
        val u = when {
            gesperrt == null && verbunden == null -> return d.automatik
            verbunden == null -> d.automatikumgebung(gesperrt = { gesperrt })
            gesperrt == null -> d.automatikumgebung(verbunden = verbunden)
            else -> d.automatikumgebung(gesperrt = { gesperrt }, verbunden = verbunden)
        }
        return AutomatikAusfuehrer(u)
    }

    private fun melden(kopf: String, zeilen: List<String>) {
        Log.i(TAG, "$kopf: ${zeilen.size} Befehle")
        zeilen.forEach { Log.i(TAG, "$kopf → $it") }
    }

    private fun zeit(ms: Long): String = Instant.ofEpochMilli(ms).toString()

    private companion object {
        const val TAG = "VigilDebug"
        const val BEFEHLE = "usb_state | signal | zubehoer_merken | zubehoer_vertrauen | zubehoer | " +
            "inaktivitaet_jetzt | taeglich_jetzt | alarme | alarm_verlieren | frist | uhrzeit | selbstheilung | " +
            "besitzliste | lage"
    }
}
