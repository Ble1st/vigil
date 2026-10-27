package de.ble1st.vigil

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlaneinordnung
import de.ble1st.vigil.kern.waechter.Wlanort
import de.ble1st.vigil.kern.waechter.Wlanortbetrieb
import de.ble1st.vigil.ui.waechter.Netzname
import de.ble1st.vigil.ui.waechter.Wlanortlage
import de.ble1st.vigil.waechter.WlanLeser

/**
 * **F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026 „optional“, Plan E-113): der Schalter „Netznamen
 * prüfen“** des WLAN-Wächters – auf dem Strang (`Bedienung.strang`).
 *
 * * **Einschalten** ([einschalten]) ist eine Verschärfung (mehr Prüfung) und braucht darum keine PIN (wie „Vertrauen
 *   entziehen“, E-80) – aber das genaue Standortrecht, das **der Nutzer** vorher im Android-Dialog erteilt hat (die
 *   Oberfläche fragt es nur nach dem erklärenden Dialog an). Vigil erteilt es sich nie (kein `setPermissionGrantState`,
 *   keine Auto-Grant-Richtlinie – Plan §4.1, E-112) und schaltet die Standortfunktion nie ein (E-6).
 * * **Ausschalten** ([ausschalten]) lockert die Überwachung – nur innerhalb von `Nachweisstelle.mitPin` (frische PIN,
 *   Invariante 1). Die Prüfwerte der Netze werden im Wächter vergessen (`WlanWaechter.ortVergessen`; seit 1.1.12, Y-B3,
 *   alle – auch die der Sitzungen, der Drossel und vertrauter Netze); was schon im Protokoll steht, bleibt dort. Ein
 *   erteiltes Recht kann Vigil nicht selbst entziehen – die Oberfläche bietet dafür den Weg in die
 *   App-Einstellungen an.
 *
 * Beides schreibt eine Zeile `SICHERHEIT` und meldet die Wache neu an (mit bzw. ohne `FLAG_INCLUDE_LOCATION_INFO`);
 * der Wächter läuft mit ihren Rückrufen nach. Ohne eigenen Zustand (alles liegt in Einstellwerten, Wache und Android).
 */
class Wlanortdienst(private val app: Context, private val d: Dienste) {
    /**
     * Der Leser des WLAN-Wächters (Verbindungen aus der Wache, Richtlinien, `BOOT_COUNT`; dazu Schalter, Recht,
     * Standortfunktion und – nur bei aktiver Funktion – die gespeicherten WLANs), auch für die Debug-Befehle. Ohne
     * Zustand – `Dienste`, `Bedienung`, `Seitenlagen` und die Debug-Befehle bauen je eine Instanz.
     */
    val leser: WlanLeser by lazy { WlanLeser(app, d.wlan::stand, ::gewuenscht, ::standortAn) }

    /** Nur mit erteiltem genauem Standortrecht; schon an ⇒ nur neu anmelden. `false` = nicht möglich. */
    fun einschalten(): Boolean {
        if (!genau()) return false
        val alt = d.daten.werte.lesen()
        val ok = alt.wlanNetznamen || d.daten.werte.schreiben(alt.copy(wlanNetznamen = true)).isSuccess
        if (ok && !alt.wlanNetznamen) {
            d.nachweis.notieren("WLAN-Netznamen prüfen eingeschaltet (Standortrecht vom Nutzer erteilt)")
        }
        if (ok) Log.i(TAG, "Netznamen prüfen: an, neu angemeldet=${d.wlan.neuAnmelden()}")
        return ok
    }

    /** Nur aufrufen innerhalb von `Nachweisstelle.mitPin` (frische PIN). Wirft nicht. */
    fun ausschalten() {
        val alt = d.daten.werte.lesen()
        if (!alt.wlanNetznamen) return
        if (d.daten.werte.schreiben(alt.copy(wlanNetznamen = false)).isFailure) {
            Log.w(TAG, "Netznamen prüfen: Einstellung nicht schreibbar")
            return
        }
        val vergessen = (d.waechter.lauf(Waechter.WLAN_SICHERHEIT) as? WlanWaechter)?.ortVergessen() == true
        // Y-B3 (1.1.12): ehrlich, was gelöscht ist und was bleibt (bis 1.1.11 „– Prüfwerte der Netze gelöscht“).
        d.nachweis.notieren(
            if (vergessen) {
                "WLAN-Netznamen prüfen ausgeschaltet (mit PIN) – Prüfwerte der Netze im Wächter gelöscht, " +
                    "Protokolleinträge bleiben"
            } else {
                "WLAN-Netznamen prüfen ausgeschaltet (mit PIN)"
            },
        )
        Log.i(TAG, "Netznamen prüfen: aus, neu angemeldet=${d.wlan.neuAnmelden()}")
    }

    /**
     * Die WLAN-Seite ist offen (Vigil im Vordergrund): bei aktiver Funktion neu anmelden – Android liefert die
     * bestehenden Verbindungen sofort, jetzt mit Namen, und der folgende Lauf (Rückruf bzw. Nachlauf der Wache, auch
     * ohne Verbindung) liest die gespeicherten WLANs. Kein Abfragen im Takt: nur auf dieses Ereignis.
     */
    fun auffrischen(): Boolean = betrieb() == Wlanortbetrieb.AKTIV && d.wlan.neuAnmelden()

    /** Betriebsart jetzt (Schalter, Recht, Standortfunktion). */
    fun betrieb(): Wlanortbetrieb = Wlanort(gewuenscht(), genau(), standortAn()).betrieb

    /** Lage für die WLAN-Seite – der Netzname nur bei aktiver Funktion und nur zur Anzeige. */
    fun lage(): Wlanortlage {
        val genau = genau()
        val an = standortAn()
        val gewuenscht = gewuenscht()
        val name = if (Wlanort(gewuenscht, genau, an).betrieb == Wlanortbetrieb.AKTIV) d.wlan.nameJetzt() else null
        return Wlanortlage(
            gewuenscht = gewuenscht,
            genau = genau,
            ungefaehr = erteilt(Manifest.permission.ACCESS_COARSE_LOCATION),
            standortAn = an,
            netzname = name?.let(::Netzname),
            netzschluessel = name?.let(Wlaneinordnung::schluessel),
        )
    }

    fun gewuenscht(): Boolean = runCatching { d.daten.werte.lesen().wlanNetznamen }.getOrDefault(false)

    /** Der Schalterstand der Standortfunktion (`:geraet`, `LocationManager.isLocationEnabled`) – nie ein Standort. */
    fun standortAn(): Boolean? = runCatching { d.zugriff.standortAn() }.getOrNull()

    private fun genau(): Boolean = erteilt(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun erteilt(recht: String): Boolean =
        runCatching { app.checkSelfPermission(recht) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    private companion object {
        const val TAG = "VigilWlan"
    }
}
