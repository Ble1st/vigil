package de.ble1st.vigil.debug

import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.waechter.Browserhaertung

/**
 * **Nur Debug-Build** (Plan §6.4 Regel 8): Pro-App-Menü ohne Oberfläche – **Mobilfunkdaten** je App sperren und
 * **Browser härten**, aufgerufen vom [AenderungDebugReceiver] auf dem Strang. Alles läuft durch den **einen**
 * Änderungspfad (Herkunft OBERFLAECHE wie das Menü); verlangt er für die Lockerung einen frischen Nachweis,
 * simuliert der Befehl die PIN (Debug-Nachweis wie `freigeben`, `src/main` ruft `bestaetigt()` nie auf).
 *
 * * `mobildaten --es paket <pkg> [--ez ziel false]` – sperren (Standard) bzw. freigeben;
 * * `browser --es paket <pkg> [--ez ziel false]` – härten (Standard) bzw. zurücknehmen;
 * * `proapp_lesen [--es paket <pkg>]` – Rücklesen: Mobilfunkdaten-Sperrliste, Bündel des Pakets (Schlüssel und
 *   Werte – nur Policy-Namen, keine Nutzerdaten), abweichende Profilschlüssel und das Soll aus `apps.json`.
 */
internal class ProAppDebugBefehle(private val d: Dienste) {
    fun mobildaten(paket: String, sperren: Boolean) =
        ausfuehren("mobildaten", Auftrag.Mobildaten(paket, sperren, Herkunft.OBERFLAECHE))

    fun browser(paket: String, haerten: Boolean) =
        ausfuehren("browser", Auftrag.Browser(paket, haerten, Herkunft.OBERFLAECHE))

    fun lesen(paket: String?) {
        Log.i(TAG, "proapp_lesen mobildatenListe=${d.pakete.mobildatenListe()}")
        val stand = runCatching { d.daten.apps.lesen() }.getOrNull()
        Log.i(
            TAG,
            "proapp_lesen soll mobildatenGesperrt=${stand?.mobildatenGesperrt} " +
                "browserGehaertet=${stand?.browserGehaertet} offen=${stand?.offen}",
        )
        if (paket == null) return
        val ist = d.pakete.browserRestriktionen(paket)
        Log.i(TAG, "proapp_lesen $paket restriktionen=$ist")
        val profil = Browserhaertung.profil(paket)
        if (profil != null && ist != null) {
            Log.i(
                TAG,
                "proapp_lesen $paket gehaertet=${Browserhaertung.gehaertet(paket, ist)} " +
                    "abweichend=${Browserhaertung.abweichungen(ist, profil)}",
            )
        }
    }

    private fun ausfuehren(befehl: String, auftrag: Auftrag.Appauftrag) {
        val ohne = d.aenderungen.ausfuehren(auftrag, Freigabe.KEINE, d.fakten)
        Log.i(TAG, "$befehl ${auftrag.pakete} versuch=1: ${text(ohne)}")
        if (ohne is Ergebnis.BrauchtFrischePin) {
            d.frischePin.bestaetigt()
            val freigabe = Freigabe(nachweis = d.frischePin.nachweis(emptySet(), auftrag))
            val mit = d.aenderungen.ausfuehren(auftrag, freigabe, d.fakten)
            Log.i(TAG, "$befehl ${auftrag.pakete} versuch=2: ${text(mit)}")
        }
        lesen(auftrag.pakete.single())
    }

    private fun text(e: Ergebnis): String = when (e) {
        is Ergebnis.Ausgefuehrt -> "AUSGEFUEHRT bestaetigt=${e.sollBestaetigt} abbruch=${e.abbruch ?: "-"}"
        is Ergebnis.Verweigert -> "VERWEIGERT codes=${e.codes} grund=${e.grund}"
        is Ergebnis.BrauchtFrischePin -> "BRAUCHT_FRISCHE_PIN"
        is Ergebnis.BrauchtBestaetigung -> "BRAUCHT_BESTAETIGUNG"
        is Ergebnis.Abgebrochen -> "ABGEBROCHEN grund=${e.grund}"
    }

    private companion object {
        const val TAG = "VigilDebug"
    }
}
