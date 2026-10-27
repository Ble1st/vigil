package de.ble1st.vigil

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlaneinordnung
import de.ble1st.vigil.kern.waechter.Wlanhintergrund
import de.ble1st.vigil.kern.waechter.Wlanort
import de.ble1st.vigil.kern.waechter.Wlanortbetrieb
import de.ble1st.vigil.laufzeit.Vordergrund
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
 *
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026 „Standortrecht im Hintergrund genehmigt“, Plan E-114):
 * die zweite Stufe „Auch im Hintergrund prüfen“** (Einstellwert `wlanHintergrund`):
 * * **Einschalten** ([hintergrundEinschalten]) ohne PIN (Verschärfung), nur mit „Netznamen prüfen“ an, genauem
 *   Standortrecht und dem vom Nutzer auf der Einstellungsseite von Android erteilten `ACCESS_BACKGROUND_LOCATION`
 *   („Immer zulassen“) – Vigil erteilt es sich nie (keine Änderung an `Selbstgewaehrung`, kein `POLICY_FIXED`).
 * * **Ausschalten** ([hintergrundAusschalten]) nur in `mitPin`: danach nutzt Vigil Netznamen nur noch, solange eine
 *   Vigil-Seite sichtbar ist ([namenNutzbar]) – auch wenn das Recht noch erteilt ist. Zurücknehmen kann es nur Android
 *   (App-Einstellungen); `Context.revokeSelfPermissionOnKill` nutzt Vigil bewusst nicht (Teilbericht 1.1.14 §4: der
 *   Widerruf wartete, bis Vigils Prozess endet – den hält das System mit dem `DeviceAdminService` am Leben).
 * * Das Ausschalten von „Netznamen prüfen“ ([ausschalten]) schaltet die zweite Stufe mit aus.
 */
@Suppress("TooManyFunctions") // je Schalter (zwei Stufen) ein- und ausschalten, Lage und je Recht eine Abfrage
class Wlanortdienst(private val app: Context, private val d: Dienste) {
    /**
     * Der Leser des WLAN-Wächters (Verbindungen aus der Wache, Richtlinien, `BOOT_COUNT`; dazu Schalter, Recht,
     * Standortfunktion und – nur bei aktiver Funktion – die gespeicherten WLANs), auch für die Debug-Befehle. Ohne
     * Zustand – `Dienste`, `Bedienung`, `Seitenlagen` und die Debug-Befehle bauen je eine Instanz.
     */
    val leser: WlanLeser by lazy {
        WlanLeser(app, d.wlan::stand, ::gewuenscht, ::standortAn, ::hintergrundGewuenscht, ::namenNutzbar)
    }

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

    /**
     * Nur aufrufen innerhalb von `Nachweisstelle.mitPin` (frische PIN). Wirft nicht. **1.1.14:** schaltet „Auch im
     * Hintergrund prüfen“ mit aus (eine eigene Sicherheitszeile, wenn es an war).
     */
    fun ausschalten() {
        val alt = d.daten.werte.lesen()
        if (!alt.wlanNetznamen) return
        if (d.daten.werte.schreiben(alt.copy(wlanNetznamen = false, wlanHintergrund = false)).isFailure) {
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
        if (alt.wlanHintergrund) {
            d.nachweis.notieren("WLAN-Netznamen im Hintergrund prüfen mit „Netznamen prüfen“ ausgeschaltet")
        }
        Log.i(TAG, "Netznamen prüfen: aus, neu angemeldet=${d.wlan.neuAnmelden()}")
    }

    /**
     * **F-WLAN-Hintergrund (1.1.14):** „Auch im Hintergrund prüfen“ einschalten – eine Verschärfung, ohne PIN; nur mit
     * „Netznamen prüfen“ an, genauem Recht und vom Nutzer erteiltem „Immer zulassen“. Schon an ⇒ nur neu anmelden.
     * `false` = nicht möglich.
     */
    fun hintergrundEinschalten(): Boolean {
        val alt = d.daten.werte.lesen()
        if (!alt.wlanNetznamen || !genau() || !hintergrundRecht()) return false
        val ok = alt.wlanHintergrund || d.daten.werte.schreiben(alt.copy(wlanHintergrund = true)).isSuccess
        if (ok && !alt.wlanHintergrund) {
            d.nachweis.notieren(
                "WLAN-Netznamen auch im Hintergrund prüfen eingeschaltet („Immer zulassen“ vom Nutzer erteilt)",
            )
        }
        if (ok) Log.i(TAG, "Netznamen im Hintergrund: an, neu angemeldet=${d.wlan.neuAnmelden()}")
        return ok
    }

    /**
     * **F-WLAN-Hintergrund (1.1.14):** nur innerhalb von `Nachweisstelle.mitPin` (frische PIN) – danach nutzt Vigil
     * Netznamen nur noch im Vordergrund ([namenNutzbar]); die Prüfwerte der Netze bleiben (sie entstehen auch im
     * Vordergrund). Die Wache meldet sich neu an und vergisst dabei die im Hintergrund gelesenen Namen. Wirft nicht.
     */
    fun hintergrundAusschalten() {
        val alt = d.daten.werte.lesen()
        if (!alt.wlanHintergrund) return
        if (d.daten.werte.schreiben(alt.copy(wlanHintergrund = false)).isFailure) {
            Log.w(TAG, "Netznamen im Hintergrund: Einstellung nicht schreibbar")
            return
        }
        d.nachweis.notieren(
            "WLAN-Netznamen im Hintergrund prüfen ausgeschaltet (mit PIN) – Vigil nutzt Netznamen nur im Vordergrund",
        )
        Log.i(TAG, "Netznamen im Hintergrund: aus, neu angemeldet=${d.wlan.neuAnmelden()}")
    }

    /**
     * Die WLAN-Seite ist offen (Vigil im Vordergrund): bei aktiver Funktion neu anmelden – Android liefert die
     * bestehenden Verbindungen sofort, jetzt mit Namen, und der folgende Lauf (Rückruf bzw. Nachlauf der Wache, auch
     * ohne Verbindung) liest die gespeicherten WLANs. Kein Abfragen im Takt: nur auf dieses Ereignis.
     */
    fun auffrischen(): Boolean = betrieb() == Wlanortbetrieb.AKTIV && d.wlan.neuAnmelden()

    /** Betriebsart jetzt (Schalter, Recht, Standortfunktion). */
    fun betrieb(): Wlanortbetrieb = Wlanort(gewuenscht(), genau(), standortAn()).betrieb

    /**
     * **F-WLAN-Hintergrund (1.1.14):** darf Vigil einen Netznamen jetzt nutzen (Wache, Leser)? Ohne „Immer zulassen“
     * entscheidet Android (wie 1.1.13); mit erteiltem Recht und „Auch im Hintergrund prüfen“ aus nur, solange eine
     * Vigil-Seite sichtbar ist ([Vordergrund]). Läuft auch auf dem Hauptfaden (Rückrufe der Wache): nur
     * zwischengespeicherte Einstellwerte und `checkSelfPermission`.
     */
    fun namenNutzbar(): Boolean =
        Wlanhintergrund.namenNutzbar(hintergrundRecht(), hintergrundGewuenscht(), Vordergrund.sichtbar())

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
            hintergrundGewuenscht = hintergrundGewuenscht(),
            hintergrundRecht = hintergrundRecht(),
            kiosk = runCatching { d.daten.kiosk.lesen().getOrNull()?.aktiv == true }.getOrDefault(false),
        )
    }

    fun gewuenscht(): Boolean = runCatching { d.daten.werte.lesen().wlanNetznamen }.getOrDefault(false)

    /** F-WLAN-Hintergrund (1.1.14): der Schalter „Auch im Hintergrund prüfen“ (zwischengespeicherter Einstellwert). */
    fun hintergrundGewuenscht(): Boolean = runCatching { d.daten.werte.lesen().wlanHintergrund }.getOrDefault(false)

    /** Der Schalterstand der Standortfunktion (`:geraet`, `LocationManager.isLocationEnabled`) – nie ein Standort. */
    fun standortAn(): Boolean? = runCatching { d.zugriff.standortAn() }.getOrNull()

    /** F-WLAN-Hintergrund (1.1.14): `ACCESS_BACKGROUND_LOCATION` erteilt („Immer zulassen“, nur vom Nutzer). */
    fun hintergrundRecht(): Boolean = erteilt(Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    private fun genau(): Boolean = erteilt(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun erteilt(recht: String): Boolean =
        runCatching { app.checkSelfPermission(recht) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    private companion object {
        const val TAG = "VigilWlan"
    }
}
