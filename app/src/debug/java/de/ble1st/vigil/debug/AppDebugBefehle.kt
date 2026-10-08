package de.ble1st.vigil.debug

import android.content.Context
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.waechter.AppBewerter
import de.ble1st.vigil.kern.waechter.Datentraeger
import de.ble1st.vigil.kern.waechter.DatentraegerWaechter
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Konten
import de.ble1st.vigil.kern.waechter.KontenWaechter
import de.ble1st.vigil.kern.waechter.Konto
import de.ble1st.vigil.kern.waechter.UhrBewerter
import de.ble1st.vigil.kern.waechter.UhrWaechter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.waechter.AppLeser
import de.ble1st.vigil.waechter.DatentraegerLeser
import de.ble1st.vigil.waechter.KontenLeser
import de.ble1st.vigil.waechter.UhrLeser

/**
 * **Nur Debug-Build** (Plan §6.4 Regel 8): die Befehle des Emulatortests M4 Dl. 3 (Wächter #12–#20), aufgerufen vom
 * [WaechterDebugReceiver] auf dem Strang. Synthetische Signale (`uhr_test`, `datentraeger_test`, `konto_test`) laufen
 * durch die **echten** Bewerter und die Pipeline, ändern aber keine Grundlinie und keine Uhr-Marke; `freigeben`
 * simuliert die PIN (Debug-Nachweis wie `AenderungDebugReceiver`).
 */
internal class AppDebugBefehle(private val context: Context, private val d: Dienste) {
    /** `app_pruefen --es paket <pkg>`: Merkmale und Befunde einer App, dann der Wächter #13/#14. */
    fun appPruefen(paket: String) {
        val app = AppLeser(context).lesen().firstOrNull { it.paket == paket }
        if (app == null) {
            Log.w(TAG, "app_pruefen $paket: nicht installiert")
            return
        }
        val befunde = AppBewerter.befunde(app, null)
        Log.i(
            TAG,
            "app_pruefen $paket: name=${app.name} system=${app.system} quelle=${app.quelle} " +
                "installer=${app.installer} " +
                "startsymbol=${app.startsymbol} rechte=${app.angefordert.map(AppBewerter::kurz)} " +
                "gewaehrt=${app.gewaehrt.map(AppBewerter::kurz)} befunde=$befunde " +
                "verdaechtig=${AppBewerter.verdaechtig(app)}",
        )
        lauf(Waechter.APP_PRUEFUNG)
    }

    /** `zero_trust_abgleich`: Nachhol-Abgleich #12 jetzt, dann die App-Listen. */
    fun zeroTrust() {
        lauf(Waechter.ZERO_TRUST)
        Log.i(TAG, "zero_trust_abgleich apps=${runCatching { d.daten.apps.lesen() }.getOrNull()}")
    }

    /** `freigeben --es paket <pkg>`: Freigabe durch den Pfad – **Debug ohne PIN** (Token simuliert). */
    fun freigeben(paket: String) {
        val auftrag = Auftrag.Pakete(setOf(paket), pausieren = false, herkunft = Herkunft.OBERFLAECHE)
        val ohne = d.aenderungen.ausfuehren(auftrag, Freigabe.KEINE, d.fakten)
        Log.i(TAG, "freigeben $paket versuch=1: ${text(ohne)}")
        if (ohne !is Ergebnis.BrauchtFrischePin) return
        d.frischePin.bestaetigt()
        val freigabe = Freigabe(nachweis = d.frischePin.nachweis(emptySet(), auftrag))
        Log.i(TAG, "freigeben $paket versuch=2: ${text(d.aenderungen.ausfuehren(auftrag, freigabe, d.fakten))}")
        Log.i(TAG, "freigeben $paket apps=${runCatching { d.daten.apps.lesen() }.getOrNull()}")
    }

    /** `rechte_entziehen --es paket <pkg>`: wie der Berechtigungs-Wächter (Herkunft REAKTION, L3 im Pfad). */
    fun rechteEntziehen(paket: String) {
        val auftrag = Auftrag.Rechte(paket, rechte = null, entziehen = true, herkunft = Herkunft.REAKTION)
        val e = d.aenderungen.ausfuehren(auftrag, Freigabe.KEINE, d.fakten)
        val entzogen = runCatching { d.daten.apps.lesen().entzogen }.getOrNull()
        Log.i(TAG, "rechte_entziehen $paket: ${text(e)} entzogen=$entzogen")
    }

    /** `uhr_test --el sprung_ms <ms>`: synthetischer Sprung durch den Uhr-Bewerter (Uhr und Marke bleiben). */
    fun uhrTest(sprungMs: Long): String {
        lauf(Waechter.UHR)
        val stand = d.daten.uhrmarke.stand()
        val jetzt = UhrLeser(context).lesen()
        val probe = jetzt.copy(wandMs = jetzt.wandMs + sprungMs)
        val b = UhrBewerter.bewerten(stand, probe)
        val zeile = "uhr_test sprung_ms=$sprungMs: stufe=${b.stufe} sprung=${b.sprungMs} text=${b.text}"
        Log.i(TAG, zeile)
        // Befund 6: das Ereignis trägt die **echte** Wanduhr (sonst spränge die Zeitleiste im Protokoll).
        UhrWaechter.ereignis(b, probe)?.copy(wandMs = d.uhr.wandMs())?.let(::einspeisen)
        return zeile
    }

    /** `datentraeger_test --ez ein true|false`: synthetische Karte „Vigil-Test-Karte“ ein- bzw. ausgehängt. */
    fun datentraegerTest(ein: Boolean): String {
        val alt = grundlinie(Waechter.DATENTRAEGER) ?: return KEINE_GRUNDLINIE
        val lage = DatentraegerLeser(context).lesen()
        val test = Datentraeger(TEST_ID, "Vigil-Test-Karte")
        val (linie, ist) = if (ein) {
            alt to lage.copy(eingehaengt = lage.eingehaengt + test)
        } else {
            alt.copy(bekannt = alt.bekannt + TEST_ID, namen = alt.namen + (TEST_ID to test.beschreibung)) to lage
        }
        val otg = KatalogId(DatentraegerWaechter.USB_OTG) in d.daten.soll.lesen().ids
        val e = DatentraegerWaechter.ereignisse(linie, ist, otg, d.uhr.wandMs(), d.uhr.laufMs())
        val arten = e.map { "${it.art}/${it.stufe}" }
        val zeile = "datentraeger_test ein=$ein gesperrt=${lage.gesperrt} otg=$otg: $arten"
        Log.i(TAG, zeile)
        e.forEach(::einspeisen)
        return zeile
    }

    /** `konto_test [--ez weg true]`: synthetisches Google-Konto hinzu bzw. weg durch den Konten-Bewerter. */
    fun kontoTest(weg: Boolean): String {
        val alt = grundlinie(Waechter.KONTEN) ?: return KEINE_GRUNDLINIE
        val test = Konto(Konten.GOOGLE, "vigil.test@gmail.com")
        val ist = KontenLeser(context).lesen()
        val schluessel = Konten.schluessel(test)
        val b = if (weg) {
            val namen = alt.namen + (schluessel to Konten.merkmal(test))
            val linie = alt.copy(bekannt = alt.bekannt + schluessel, namen = namen)
            Konten.vergleichen(linie, ist, d.uhr.wandMs())
        } else {
            Konten.vergleichen(alt, ist + test, d.uhr.wandMs())
        }
        val frp = KatalogId("frp_policy") in d.daten.soll.lesen().ids
        val e = KontenWaechter.ereignisse(b, frp, d.uhr.wandMs(), d.uhr.laufMs())
        val zeile = "konto_test weg=$weg frp=$frp: hinzu=${b.hinzu} weg=${b.weg} ${e.map { "${it.art}/${it.stufe}" }}"
        Log.i(TAG, zeile)
        e.forEach(::einspeisen)
        return zeile
    }

    private fun grundlinie(w: Waechter): Grundlinie? {
        val g = runCatching { d.daten.grundlinien.lesen().von(w) }.getOrNull()
        if (g == null) Log.w(TAG, "${w.name}: keine Grundlinie – erst `lauf --es id ${w.name}`")
        return g
    }

    private fun lauf(w: Waechter) {
        val b = d.waechter.laufen(w)
        val text = b?.text ?: "nicht verdrahtet"
        Log.i(TAG, "lauf ${w.name}: $text ereignisse=${b?.ereignisse} ausfall=${b?.ausfall ?: "-"}")
    }

    /** Ein synthetisches Ereignis wie ein echtes in die Pipeline (auf dem Strang). */
    private fun einspeisen(e: Ereignis) {
        d.verteiler.ereignis(e)
        Log.i(TAG, "eingespeist ${e.art} stufe=${e.stufe} nutzlast=${e.nutzlast}")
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
        const val TEST_ID = "VIGIL-TEST"
        const val KEINE_GRUNDLINIE = "keine Grundlinie – erst den Wächter laufen lassen"
    }
}
