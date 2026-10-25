package de.ble1st.vigil.debug

import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.waechter.Displayart
import de.ble1st.vigil.kern.waechter.Displayroh
import de.ble1st.vigil.kern.waechter.Displaysicht
import de.ble1st.vigil.kern.waechter.UebertragungWaechter
import de.ble1st.vigil.kern.waechter.Uebertragungslage
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.waechter.UebertragungLeser

/**
 * **Nur Debug-Build – F-Bildschirmübertragung (1.1.0)**: die **echten** Auslöser am Emulator sind die Entwickleroption
 * „Sekundäre Displays simulieren“ (`adb shell settings put global overlay_display_devices 1280x720/320`) und die
 * Test-APK `testapk-anzeige.apk` (öffentliches virtuelles Display, MediaProjection-Aufnahme); für Lagen, die dort nicht
 * entstehen (HDMI mit Hersteller-Kennung, Miracast, sichere Ausgabe, Bildschirm aus bei Sperre ohne Warten), täuschen
 * diese Befehle **ein** Ziel für **einen** Lauf vor. Über den [WaechterDebugReceiver], auf dem Strang:
 *
 * * `anzeige_test --es art extern|virtuell|uebertragung|simuliert|aufnahme --ez an <b> [--es name <n>]
 *   [--ez sicher <b>] [--ez gesperrt <b>] [--ez bildschirm_aus <b>] [--ei breite <px> --ei hoehe <px>] [--ez neu true]`
 *   – der **echte** Wächter mit der echten Lage und zusätzlich dem vorgetäuschten Ziel (seit 3 s vorhanden, Lage beim
 *   Erscheinen wie angegeben; Standard: gesperrt, Bildschirm an, ohne sichere Ausgabe, „Vigil-Test“, 1920 × 1080).
 *   Ohne `neu` setzt der Lauf die gespeicherte Sperrphase fort (ein zweiter Aufruf meldet nicht erneut); `neu` beginnt
 *   eine neue Phase. `--ez an false` entfernt das Ziel (Zustandszeile mit Dauer). Ereignis, Benachrichtigung,
 *   Protokoll und Grundlinie sind echt; der nächste normale Lauf liest wieder den echten Stand (ein vorgetäuschtes,
 *   noch offenes Ziel endet dann mit einer Zeile);
 * * `anzeige_lesen [--ez neu true]` – Wache (angemeldet, Ziele samt Schlüssel, eingebaute, entfernte, verborgene
 *   IDs, Aufnahme, Sperrphase, Simulation, Route), Lage des Lesers, Grundlinie und Wochenzeile; mit `neu` vorher ab-
 *   und wieder anmelden (Lecktest: je Art ein Rückruf);
 * * `anzeige_vertrauen --es schluessel <k>` – vertrauen (**hier ohne PIN**; in `src/main` nur
 *   `Dienste.eintragBestaetigen` mit frischer PIN).
 */
internal class UebertragungDebugBefehle(private val context: Context, private val d: Dienste) {
    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "anzeige_test" -> test(i)
            "anzeige_lesen" -> lesen(i.getBooleanExtra("neu", false))
            "anzeige_vertrauen" -> vertrauen(requireNotNull(i.getStringExtra("schluessel")) { "--es schluessel fehlt" })
        }
    }

    private fun waechter(): UebertragungWaechter =
        checkNotNull(d.waechter.lauf(Waechter.BILDSCHIRM_UEBERTRAGUNG) as? UebertragungWaechter) { "nicht verdrahtet" }

    private fun schalter(i: Intent, name: String): Boolean? =
        if (i.hasExtra(name)) i.getBooleanExtra(name, false) else null

    private fun art(i: Intent): Displayart = when (i.getStringExtra("art")?.lowercase()) {
        null, "extern" -> Displayart.EXTERN
        "virtuell" -> Displayart.VIRTUELL
        "uebertragung" -> Displayart.UEBERTRAGUNG
        "simuliert" -> Displayart.SIMULIERT
        "aufnahme" -> Displayart.AUFNAHME
        else -> error("--es art extern|virtuell|uebertragung|simuliert|aufnahme")
    }

    private fun test(i: Intent) {
        val art = art(i)
        val jetzt = d.uhr.laufMs()
        val an = i.getBooleanExtra("an", true)
        val probe = ziel(i, art, jetzt - SEIT_MS)
        // Läuft schon eine Sitzung dieses Ziels (zweiter Aufruf), setzt das vorgetäuschte Ziel sie fort.
        val g = runCatching { d.daten.grundlinien.lesen().von(Waechter.BILDSCHIRM_UEBERTRAGUNG) }.getOrNull()
        val offen = UebertragungWaechter.offene(g).firstOrNull { it.schluessel == probe.schluessel }
        val ziel = offen?.let { probe.copy(seitLaufMs = it.seitLaufMs) } ?: probe
        val echt = UebertragungLeser(context, d.uebertragung::stand).lesen() ?: Uebertragungslage(emptyList())
        val gesperrt = schalter(i, "gesperrt") ?: true
        val aus = schalter(i, "bildschirm_aus") ?: false
        val neu = i.getBooleanExtra("neu", false)
        // `an false`: nur eine offene Sitzung endet (Entfernt mit Dauer); ohne offene Sitzung ein gewöhnlicher Lauf.
        val weg = ziel.copy(endeLaufMs = jetzt).takeIf { !an && offen != null }
        val lage = echt.copy(
            ziele = echt.ziele.orEmpty().filter { it.schluessel != ziel.schluessel } +
                listOfNotNull(ziel.takeIf { an }),
            entfernt = echt.entfernt + listOfNotNull(weg),
            gesperrt = gesperrt,
            bildschirmAus = aus,
            phaseSeitLaufMs = (jetzt - SEIT_MS).takeIf { gesperrt },
            phaseBekannt = neu,
        )
        val b = waechter().pruefen(lage)
        Log.i(
            TAG,
            "anzeige_test ${art.name} an=$an schluessel=${ziel.schluessel} name=${ziel.name} " +
                "sicher=${ziel.roh?.sicher} gesperrt=$gesperrt bildschirm_aus=$aus neu=$neu: ${b.text} " +
                "ereignisse=${b.ereignisse} " +
                "ausfall=${b.ausfall ?: "-"}",
        )
    }

    /** Das vorgetäuschte Ziel: Display mit Name, Größe, sicher (bzw. die Aufnahme), Lage beim Erscheinen. */
    private fun ziel(i: Intent, art: Displayart, seit: Long): Displaysicht {
        val gesperrt = schalter(i, "gesperrt") ?: true
        val aus = schalter(i, "bildschirm_aus") ?: false
        val roh = Displayroh(
            id = DEBUG_ID,
            name = i.getStringExtra("name") ?: NAME,
            breite = i.getIntExtra("breite", BREITE),
            hoehe = i.getIntExtra("hoehe", HOEHE),
            praesentation = true,
            sicher = schalter(i, "sicher") ?: false,
            an = true,
            hersteller = HERSTELLER.takeIf { art == Displayart.EXTERN },
        ).takeIf { art != Displayart.AUFNAHME }
        return Displaysicht(roh, art, seit, bekannt = true, gesperrt = gesperrt, aus = aus)
    }

    private fun lesen(neu: Boolean) {
        if (neu) {
            d.uebertragung.abmelden()
            Log.i(TAG, "anzeige_lesen: abgemeldet, neu angemeldet=${d.uebertragung.sicherstellen()}")
        }
        val lage = UebertragungLeser(context, d.uebertragung::stand).lesen()
        val g = d.daten.grundlinien.lesen().von(Waechter.BILDSCHIRM_UEBERTRAGUNG)
        Log.i(
            TAG,
            "anzeige_lesen: ${d.uebertragung}; lage=${lage ?: "nicht lesbar"}; grundlinie=${g?.namen}; " +
                "woche=${UebertragungWaechter.wochenzeile(g, d.uhr.wandMs()) ?: "-"}",
        )
    }

    private fun vertrauen(schluessel: String) {
        val ok = d.waechter.bestaetigen(Waechter.BILDSCHIRM_UEBERTRAGUNG, schluessel, OHNE_PIN)
        Log.i(TAG, "anzeige_vertrauen $schluessel ($OHNE_PIN): $ok")
    }

    companion object {
        private const val TAG = "VigilDebug"
        private const val OHNE_PIN = "Debug, ohne PIN"

        /** Das Ziel ist „seit 3 s“ da – über der Entprellung von 2 s, es zählt sofort. */
        private const val SEIT_MS = 3_000L
        private const val DEBUG_ID = 9_999
        private const val NAME = "Vigil-Test"
        private const val BREITE = 1_920
        private const val HOEHE = 1_080

        /** Erfundene Hersteller-Kennung (EDID) für `art extern` – so ordnet die Wache ein Kabel-Display ein. */
        private const val HERSTELLER = "VGL:4711:2026"

        val BEFEHLE: Set<String> = setOf("anzeige_test", "anzeige_lesen", "anzeige_vertrauen")
    }
}
