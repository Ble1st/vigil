package de.ble1st.vigil.debug

import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Anzeigetexte
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId

/**
 * **Nur Debug** (0.9.7, Offen 22) über den `ExportDebugReceiver` (`X`): die Anzeige auf dem Sperrbildschirm
 * (`organization_name`, `lockscreen_info`) setzen und zurücklesen – für den Emulatortest, ohne die Oberfläche.
 *
 * * `anzeige_setzen` – `--es name <Text>` und/oder `--es text <Text>` (mehrere Zeilen mit `\n`; ein Wert, den man
 *   nicht angibt, bleibt), `--ez name_leer true` / `--ez text_leer true` setzt den Systemstandard (leer). Speichert
 *   die Werte **ohne PIN** (Debug-Ersatz wie `automatik_werte`), prüft sie mit denselben Regeln wie die Oberfläche und
 *   schickt je geänderter ID `Einzeln(id, true)` durch den **einen Änderungspfad** (schaltet die ID ein, setzt, liest
 *   zurück).
 * * `anzeige_lesen` – Soll und Gerät beider Werte, Rücklesen der ID und Soll-Zugehörigkeit.
 *
 * **Nie der Klartext im Log:** Ausgabe nur als Länge und Prüfwert (`Anzeigetexte.vermerk`) – den echten Text am
 * Emulator prüft man mit `adb shell dumpsys device_policy` bzw. dem Sperrbildschirm. Ausschalten: der vorhandene
 * Befehl `setzen --es id organization_name --ez ziel false` des `AenderungDebugReceiver`.
 */
class AnzeigeDebugBefehle(private val d: Dienste) {
    val befehle: Set<String> = setOf("anzeige_setzen", "anzeige_lesen")

    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "anzeige_setzen" -> setzen(i)
            "anzeige_lesen" -> lesen("anzeige_lesen")
        }
    }

    private fun setzen(i: Intent) {
        val alt = d.daten.werte.lesen()
        val name = wert(i, "name", "name_leer")
        val text = wert(i, "text", "text_leer")
        val neu = alt.copy(
            organisationsname = name?.let(Anzeigetexte::bereinigtName) ?: alt.organisationsname,
            sperrbildschirmText = text?.let { Anzeigetexte.bereinigtText(it.replace("\\n", "\n")) }
                ?: alt.sperrbildschirmText,
        )
        val mangel = neu.mangel()
        if (mangel != null) {
            Log.i(TAG, "anzeige_setzen: abgelehnt ($mangel) – nichts gespeichert")
            return
        }
        val gespeichert = d.daten.werte.schreiben(neu)
        Log.i(
            TAG,
            "anzeige_setzen (Debug, ohne PIN): gespeichert=${gespeichert.isSuccess} " +
                "name=${Anzeigetexte.vermerk(neu.organisationsname)} " +
                "text=${Anzeigetexte.vermerk(neu.sperrbildschirmText)}",
        )
        alt.betroffen(neu).filter { it in Einstellwerte.ANZEIGE_IDS }.forEach { id ->
            val r = d.aenderungen.ausfuehren(Auftrag.Einzeln(id, true, Herkunft.OBERFLAECHE), Freigabe.KEINE, d.fakten)
            val kurz = (r as? Ergebnis.Ausgefuehrt)?.let { a ->
                "AUSGEFUEHRT schritte=${a.schritte.map { it.ergebnis }} bestaetigt=${a.sollBestaetigt}"
            } ?: r.javaClass.simpleName
            Log.i(TAG, "anzeige_setzen ${id.wert}: $kurz")
        }
        lesen("anzeige_setzen Rücklesen")
    }

    /** `--es <schluessel>` bzw. `--ez <leer> true` (Systemstandard = ""); `null` = nicht angegeben. */
    private fun wert(i: Intent, schluessel: String, leer: String): String? = when {
        i.getBooleanExtra(leer, false) -> ""
        else -> i.getStringExtra(schluessel)
    }

    private fun lesen(titel: String) {
        val w = d.daten.werte.lesen()
        val soll = d.daten.soll.lesen().ids
        val z = d.zugriff
        val name = runCatching { z.organisationsname() } // SecurityException = BF-02
        val text = runCatching { z.sperrbildschirmText() }
        Log.i(
            TAG,
            "$titel: deviceOwner=${d.zustand.deviceOwner()}\n" +
                "  organization_name: soll=${Anzeigetexte.vermerk(w.organisationsname)} " +
                "gerät=${name.fold({ Anzeigetexte.vermerk(it.orEmpty()) }, { "nicht lesbar" })} " +
                "gleich=${name.getOrNull().orEmpty() == w.organisationsname} " +
                "ist=${ist(Einstellwerte.ORGANISATIONSNAME_ID)} " +
                "imSoll=${Einstellwerte.ORGANISATIONSNAME_ID in soll}\n" +
                "  lockscreen_info: soll=${Anzeigetexte.vermerk(w.sperrbildschirmText)} " +
                "gerät=${text.fold({ Anzeigetexte.vermerk(it.orEmpty()) }, { "nicht lesbar" })} " +
                "gleich=${text.getOrNull().orEmpty() == w.sperrbildschirmText} " +
                "ist=${ist(Einstellwerte.SPERRBILDSCHIRM_ID)} " +
                "imSoll=${Einstellwerte.SPERRBILDSCHIRM_ID in soll}",
        )
    }

    private fun ist(id: KatalogId): Boolean? = runCatching { d.geraet.ist(id) }.getOrNull()

    private companion object {
        const val TAG = "VigilDebug"
    }
}
