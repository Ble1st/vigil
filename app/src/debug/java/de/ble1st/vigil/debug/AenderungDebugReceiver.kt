package de.ble1st.vigil.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.KachelEntschaerfenActivity
import de.ble1st.vigil.VigilApplication
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.aenderung.Kachelschritt
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.profil.Profile

/**
 * **Nur Debug** (`app/src/debug`, Plan §6.4 Regel 8): der Debug-Knopf für den Änderungspfad (M2-DoD, Karten
 * V-M2-02/03). Ausgabe per `adb logcat -s VigilDebug:I`. Befehle (`--es befehl …`), genaue Aufrufe in
 * `docs/STAND.md`:
 *
 * * `setzen` – `--es id <katalogId> --ez ziel true|false`, optional `--es herkunft OBERFLAECHE|KACHEL|REAKTION`,
 *   `--ez bestaetigen true` (Rückfrage der Prüfstelle bestätigen, Wort automatisch), `--es unlesbar alle|<feld>`
 *   (Fakten unlesbar machen, nur für diesen Auftrag). Läuft durch den **einen Änderungspfad**; verlangt er einen
 *   frischen Nachweis, simuliert der Empfänger die PIN-Eingabe (`FrischePin.bestaetigt`) – das **Debug-Nachweis-
 *   Token** gibt es nur hier, `src/main` ruft `bestaetigt()` nie auf (Konsist).
 * * `ruecklesen` – `--es id <katalogId>`: Ist vom Gerät, unterstützt, Soll.
 * * `fakten` – alle Fakten der Prüfstelle und den Gerätezustand (optional `--es unlesbar …` zur Kontrolle).
 * * `selbsttest` – Prüfstellen-Selbsttest erneut ausführen.
 * * `abgleich` – Soll-Abgleich (Herkunft ABGLEICH, nur verschärfend) für alle Soll-IDs.
 * * `stufe` – `--es stufe ALLTAG|FESTUNG` (M3 Dl. 1): Stufenwahl über den Änderungspfad wie der Einführungsschritt,
 *   aber mit den am Emulator verbotenen IDs ([NIE_AM_EMULATOR]: adb, Installation, Netz, …) als einzeln
 *   abgewählt – so lässt sich die Einführung am Emulator abschließen, ohne adb zu verlieren. Debug-Nachweis wie bei
 *   `setzen`, Rückfragen werden bestätigt.
 *
 * * `kachel` – `--es id usb_file_transfer|neustart` (M3 Dl. 3, Karte V-M3-05): `--ez ziel true` tippt die Kachel an
 *   wie die Schnelleinstellung (`Kachelschalter.antippen`: aus ⇒ verschärfen mit Herkunft KACHEL, an ⇒
 *   `ENTSCHAERFEN`); `--ez ziel false` schickt die Lockerung **direkt mit Herkunft KACHEL** durch den Pfad
 *   (Erwartung `VERWEIGERT codes=[KACHEL_NUR_IN_APP]`); `--ez oeffnen true` öffnet die `KachelEntschaerfenActivity`
 *   (wie die Kachel bei „an“ bzw. die Neustart-Kachel) – Ersatz, falls `cmd statusbar click-tile` fehlt.
 *
 * * `mobildaten`/`browser`/`proapp_lesen` – `--es paket <pkg> [--ez ziel false]`: Pro-App-Menü ohne Oberfläche
 *   (Mobilfunkdaten sperren/freigeben, Browser härten/zurücknehmen, Rücklesen), siehe [ProAppDebugBefehle].
 *
 * Geschützt mit `android.permission.DUMP` (hat nur die adb-Shell). Gearbeitet wird auf dem einen Strang der
 * App (`Dienste.strang`), mit `goAsync`.
 */
class AenderungDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ende = goAsync()
        val d = (context.applicationContext as VigilApplication).dienste
        val befehl = intent.getStringExtra("befehl").orEmpty()
        val auftrag = Befehlsdaten(
            id = intent.getStringExtra("id") ?: intent.getStringExtra("stufe"),
            ziel = intent.getBooleanExtra("ziel", true),
            herkunft = intent.getStringExtra("herkunft"),
            bestaetigen = intent.getBooleanExtra("bestaetigen", false),
            unlesbar = intent.getStringExtra("unlesbar"),
            oeffnen = intent.getBooleanExtra("oeffnen", false),
            paket = intent.getStringExtra("paket"),
        )
        val app = context.applicationContext
        d.strang.einreihen {
            runCatching { if (befehl == "kachel") kachel(app, d, auftrag) else ausfuehren(d, befehl, auftrag) }
                .onFailure { Log.e(TAG, "$befehl: Fehler ${it.javaClass.simpleName}: ${it.message}") }
            ende.finish()
        }
    }

    private data class Befehlsdaten(
        val id: String?,
        val ziel: Boolean,
        val herkunft: String?,
        val bestaetigen: Boolean,
        val unlesbar: String?,
        val oeffnen: Boolean,
        val paket: String? = null,
    )

    private fun ausfuehren(d: Dienste, befehl: String, b: Befehlsdaten) {
        when (befehl) {
            "setzen" -> setzen(d, b)
            "ruecklesen" -> ruecklesen(d, katalogId(b.id))
            "fakten" -> {
                Log.i(TAG, "fakten: ${quelle(d, b.unlesbar).fakten()}")
                val z = d.zustand
                Log.i(
                    TAG,
                    "zustand: deviceOwner=${z.deviceOwner()} afu=${z.afu()} anrufAktiv=${z.anrufAktiv()} " +
                        "boot=${z.boot()} konten=${z.konten()} usbAbschaltbar=${z.usbAbschaltbar()} " +
                        "selbstupdateSessions=${d.installierer.offeneSitzungen()} " +
                        "selbsttest=${d.selbsttest.bestanden()}",
                )
            }
            "selbsttest" -> Log.i(TAG, "selbsttest: ${d.selbsttestAusfuehren()}")
            "abgleich" -> {
                val soll = d.daten.soll.lesen()
                val r = d.aenderungen.ausfuehren(Auftrag.Abgleich(soll.ids), Freigabe.KEINE, d.fakten)
                Log.i(TAG, "abgleich ${soll.ids.map { it.wert }}: ${text(r)}")
            }
            "stufe" -> stufe(d, b)
            // Pro-App-Menü: Mobilfunkdaten je App und Browser härten ohne Oberfläche (ProAppDebugBefehle).
            "mobildaten" -> ProAppDebugBefehle(d).mobildaten(requireNotNull(b.paket) { "--es paket fehlt" }, b.ziel)
            "browser" -> ProAppDebugBefehle(d).browser(requireNotNull(b.paket) { "--es paket fehlt" }, b.ziel)
            "proapp_lesen" -> ProAppDebugBefehle(d).lesen(b.paket)
            else -> Log.i(TAG, "unbekannter Befehl „$befehl“ – $BEFEHLE")
        }
    }

    /**
     * Einzel-ID über den Änderungspfad. Antwortet der Pfad mit „frischer Nachweis nötig“ bzw. (mit `bestaetigen`)
     * „Rückfrage“, wiederholt der Empfänger den Auftrag mit Debug-Nachweis bzw. Bestätigung – höchstens dreimal.
     */
    private fun setzen(d: Dienste, b: Befehlsdaten) {
        val id = katalogId(b.id)
        val herkunft = b.herkunft?.let { Herkunft.valueOf(it) } ?: Herkunft.OBERFLAECHE
        val auftrag = Auftrag.Einzeln(id, b.ziel, herkunft)
        val quelle = quelle(d, b.unlesbar)
        var freigabe = Freigabe.KEINE
        for (versuch in 1..VERSUCHE) {
            val r = d.aenderungen.ausfuehren(auftrag, freigabe, quelle)
            Log.i(TAG, "setzen ${id.wert} ziel=${b.ziel} herkunft=$herkunft versuch=$versuch: ${text(r)}")
            freigabe = when {
                r is Ergebnis.BrauchtFrischePin -> {
                    d.frischePin.bestaetigt()
                    freigabe.copy(nachweis = d.frischePin.nachweis(r.ids, auftrag))
                }
                r is Ergebnis.BrauchtBestaetigung && b.bestaetigen ->
                    freigabe.copy(bestaetigt = r.urteil.codes.toSet(), wort = r.urteil.wort)
                else -> break
            }
        }
        ruecklesen(d, id)
    }

    /** Kachel wie die Schnelleinstellung bzw. Lockerung direkt mit Herkunft KACHEL (V-M3-05). */
    private fun kachel(app: Context, d: Dienste, b: Befehlsdaten) {
        val art = requireNotNull(kachelart(b.id)) { "--es id usb_file_transfer|neustart|kiosk" }
        val stand = d.kachelschalter.stand(art)
        val id = art.id
        when {
            b.oeffnen -> {
                app.startActivity(KachelEntschaerfenActivity.intent(app, art).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                Log.i(TAG, "kachel ${b.id} stand=$stand: Entschärfen-Activity geöffnet")
            }
            // M6: Kiosk beenden mit Herkunft KACHEL ⇒ VERWEIGERT [KACHEL_NUR_IN_APP] (E-23).
            !b.ziel && art == Kachelart.KIOSK -> {
                val a = Auftrag.Kiosk(false, KioskStrenge.STANDARD, Herkunft.KACHEL)
                val r = d.aenderungen.ausfuehren(a, Freigabe.KEINE, d.fakten)
                Log.i(TAG, "kachel kiosk ziel=false herkunft=KACHEL stand=$stand: ${text(r)}")
            }
            !b.ziel && id != null -> {
                val r = d.aenderungen.ausfuehren(Auftrag.Einzeln(id, false, Herkunft.KACHEL), Freigabe.KEINE, d.fakten)
                Log.i(TAG, "kachel ${id.wert} ziel=false herkunft=KACHEL stand=$stand: ${text(r)}")
                ruecklesen(d, id)
            }
            else -> {
                val s = d.kachelschalter.antippen(art)
                val t = if (s is Kachelschritt.Verschaerft) text(s.ergebnis) else s.javaClass.simpleName.uppercase()
                Log.i(TAG, "kachel ${b.id} antippen stand=$stand: $t")
                id?.let { ruecklesen(d, it) }
                // M6: wie die Kachel – nach dem Einschalten öffnet der Kiosk-Bildschirm.
                if (art == Kachelart.KIOSK && s is Kachelschritt.Verschaerft && s.ergebnis is Ergebnis.Ausgefuehrt) {
                    d.kiosk.zeigen()
                }
            }
        }
    }

    private fun kachelart(id: String?): Kachelart? = when (id) {
        "neustart" -> Kachelart.NEUSTART
        "kiosk" -> Kachelart.KIOSK
        else -> Kachelart.entries.firstOrNull { it.id?.wert == id }
    }

    /** Stufe ohne die am Emulator verbotenen IDs (einzeln abgewählt) über den Pfad, mit Debug-Nachweis. */
    private fun stufe(d: Dienste, b: Befehlsdaten) {
        val stufe = Stufe.valueOf(requireNotNull(b.id) { "--es stufe fehlt" })
        val soll = d.daten.soll.lesen()
        val wahl = Profile.stufenwechsel(soll.wahl, stufe).let { w ->
            w.copy(aus = (Profile.ids(stufe) intersect NIE_AM_EMULATOR).toSortedSet(), ein = w.ein - NIE_AM_EMULATOR)
        }
        val auftrag = Auftrag.Wahl(wahl, Herkunft.OBERFLAECHE)
        var freigabe = Freigabe.KEINE
        for (versuch in 1..VERSUCHE) {
            val r = d.aenderungen.ausfuehren(auftrag, freigabe, d.fakten)
            Log.i(TAG, "stufe $stufe ohne ${wahl.aus.map { it.wert }} versuch=$versuch: ${text(r)}")
            freigabe = when (r) {
                is Ergebnis.BrauchtFrischePin -> {
                    d.frischePin.bestaetigt()
                    freigabe.copy(nachweis = d.frischePin.nachweis(r.ids, auftrag))
                }
                is Ergebnis.BrauchtBestaetigung ->
                    freigabe.copy(bestaetigt = r.urteil.codes.toSet(), wort = r.urteil.wort)
                else -> break
            }
        }
    }

    private fun ruecklesen(d: Dienste, id: KatalogId) {
        val unterstuetzt = runCatching { id in d.geraet.unterstuetzt() }
        val soll = runCatching { d.daten.soll.lesen() }.getOrNull()
        Log.i(
            TAG,
            "ruecklesen ${id.wert}: ist=${d.geraet.ist(id)} unterstuetzt=${unterstuetzt.getOrNull()} " +
                "imSoll=${soll?.let { id in it.ids }} offen=${soll?.let { id in it.offen }} " +
                "deviceOwner=${d.geraet.istDeviceOwner()}",
        )
    }

    private fun katalogId(wert: String?): KatalogId {
        val id = KatalogId(requireNotNull(wert) { "--es id fehlt" })
        require(id in Katalog.ids) { "unbekannte Katalog-ID ${id.wert}" }
        return id
    }

    /** Fakten-Quelle, optional mit absichtlich unlesbaren Fakten (V-M2-03; nur dieser Auftrag, nur Debug). */
    private fun quelle(d: Dienste, unlesbar: String?): FaktenQuelle = when (unlesbar) {
        null, "" -> d.fakten
        "alle" -> FaktenQuelle { error("Debug: alle Fakten unlesbar") }
        else -> FaktenQuelle { nullen(d.fakten.fakten(), unlesbar) }
    }

    private fun nullen(f: Fakten, feld: String): Fakten = when (feld) {
        "systemImes" -> f.copy(systemImes = null)
        "aktiveIme" -> f.copy(aktiveIme = null)
        "imeAllowlist" -> f.copy(imeAllowlist = null)
        "displaysperre" -> f.copy(displaysperre = null)
        "codesUebrig" -> f.copy(codesUebrig = null)
        "pinSpeicherLesbar" -> f.copy(pinSpeicherLesbar = null)
        "notfallPakete" -> f.copy(notfallPakete = null)
        "mobileDatenAn" -> f.copy(mobileDatenAn = null)
        "komplexitaetNeueSperre" -> f.copy(komplexitaetNeueSperre = null)
        else -> throw IllegalArgumentException("unbekanntes Fakten-Feld „$feld“")
    }

    /** Ergebnis mit Urteil-Codes (keine Bestätigungswörter, keine PINs im Log). */
    private fun text(r: Ergebnis): String = when (r) {
        is Ergebnis.Ausgefuehrt -> "AUSGEFUEHRT sollBestaetigt=${r.sollBestaetigt} abbruch=${r.abbruch} schritte=" +
            r.schritte.joinToString(prefix = "[", postfix = "]") {
                "${it.schritt.id.wert} ${if (it.schritt.an) "an" else "aus"} ${it.ergebnis} ist=${it.ist}"
            }
        is Ergebnis.BrauchtBestaetigung ->
            "BRAUCHT_BESTAETIGUNG codes=${r.urteil.codes} wortNoetig=${r.urteil.wort != null}"
        is Ergebnis.BrauchtFrischePin -> "BRAUCHT_FRISCHE_PIN ids=${r.ids.map { it.wert }}"
        is Ergebnis.Verweigert -> "VERWEIGERT codes=${r.codes} grund=${r.grund}"
        is Ergebnis.Abgebrochen -> "ABGEBROCHEN grund=${r.grund}"
    }

    private companion object {
        const val TAG = "VigilDebug"
        const val VERSUCHE = 3
        const val BEFEHLE = "setzen | ruecklesen | fakten | selbsttest | abgleich | stufe | kachel | mobildaten | " +
            "browser | proapp_lesen"

        /**
         * Wie `docs/STAND.md` „Nie am Emulator setzen“: sperren adb, Installation, Netz oder den abgesicherten Start.
         * `factory_reset` ist seit E-53 erlaubt (sperrt nur das Zurücksetzen in den Einstellungen);
         * `private_dns_enforced` ist seit E-111 erlaubt (Prüfmechanismus #68 rollt ungültiges DNS zurück).
         */
        val NIE_AM_EMULATOR: Set<KatalogId> = listOf(
            "debugging", "usb_data_signaling", "install_apps", "uninstall_apps", "apps_control", "self_protection",
            "wifi_state", "location_enforce", "required_password_complexity", "safe_boot",
        ).mapTo(sortedSetOf(), ::KatalogId)
    }
}
