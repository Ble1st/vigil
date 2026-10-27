package de.ble1st.vigil.laufzeit.waechter

import android.util.Log
import de.ble1st.vigil.kern.waechter.BootspurWaechter
import de.ble1st.vigil.kern.waechter.FehlversuchsWaechter
import de.ble1st.vigil.kern.waechter.Laufbericht
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Waechterlauf
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import java.util.concurrent.CopyOnWriteArrayList

/**
 * **Die Wächter K-B auf dem Strang** (Plan §2.5, §5.1 #1–#20): hält je [Waechter] seinen [Waechterlauf] (Leser aus
 * `:waechter`, Bewerter aus `:kern`, verdrahtet in `:app/Dienste`) und löst ihn aus –
 * * als [Signalleser] am `Verteiler` (Beobachter, Bildschirm an, Pakete, AppOps, Sicherheitsprotokoll; [AUSLOESER]),
 * * beim Dienststart und im 6-h-Grundlinienlauf ([alle]).
 *
 * Alle Aufrufe auf dem Strang. Ein Wächter, der wirft, fällt aus (Gesundheit), die anderen laufen weiter.
 */
class Waechterbereich(
    laeufe: List<Waechterlauf>,
    /**
     * B-1: ein Paket wurde installiert oder ersetzt (`PACKAGE_ADDED`/`PACKAGE_REPLACED`) – **vor** den Wächtern, damit
     * eine Mobilfunkdaten-Sperre im Soll die neue UID erfasst, bevor der App-Abgleich zurückliest.
     */
    private val paketInstalliert: (paket: String) -> Unit = {},
    /** BF-07: ein Paket wurde samt Daten deinstalliert – gespeicherte App-Regeln und -Merker vergessen. */
    private val paketEntfernt: (paket: String) -> Unit = {},
) : Signalleser {
    private val je: Map<Waechter, Waechterlauf> = laeufe.associateBy { it.waechter }

    /** Die verdrahteten Wächter (Debug `zustand`, Konsist „jeder Leser in der Wächterliste“). */
    val waechter: Set<Waechter> get() = je.keys

    fun lauf(w: Waechter): Waechterlauf? = je[w]

    /**
     * Schützt die Boot-Spur (Lesen-Ändern-Schreiben der Spurdatei): der Wächterlauf auf dem Strang und die
     * Shutdown-Marke ([herunterfahren], vom Anker-Faden) dürfen sich nicht überlappen.
     */
    private val bootspurSperre = Any()

    /** AA-A1 (1.1.15): wer nach dem Lauf eines Wächters Bescheid bekommt ([nachLauf]). */
    private val nachLaeufen = CopyOnWriteArrayList<Pair<Waechter, () -> Unit>>()

    /**
     * **AA-A1 (Emulator-Feature-Test 14, 1.1.15):** [f] nach jedem Lauf von [w] aufrufen (auf dem Strang, nach dem
     * Schreiben der Grundlinie) – so liest die offene WLAN-Seite neu, sobald der Lauf nach einem Rückruf der Wache
     * (verbunden, getrennt, wesentliche Änderung; 2 s entprellt) fertig ist, ohne „Jetzt prüfen“. Kein zusätzlicher
     * Lauf, kein Takt; [f] darf nur kurz melden (nie blockieren, nie werfen – ein Fehler wird verschluckt).
     */
    fun nachLauf(w: Waechter, f: () -> Unit) {
        nachLaeufen += w to f
    }

    /** Einen Wächter jetzt laufen lassen; `null` = nicht verdrahtet. */
    fun laufen(w: Waechter): Laufbericht? = je[w]?.let { l ->
        runCatching {
            if (w == Waechter.BOOT_SPUR) synchronized(bootspurSperre) { l.laufen() } else l.laufen()
        }
            .getOrElse { Laufbericht(w, "Fehler ${it.javaClass.simpleName}", ausfall = it.message) }
            .also { Log.i(TAG, "${w.name}: ${it.text}") }
            .also { nachLaeufen.forEach { (x, f) -> if (x == w) runCatching(f) } }
    }

    /**
     * #37: Shutdown-Marke setzen (`ACTION_SHUTDOWN`). **Von jedem Faden** – der Prozessanker ruft sie direkt auf
     * seinem Herunterfahren-Faden, ohne hinter blockierender Arbeit im Strang zu warten (sonst sprengt die
     * 3-s-Frist den Wartevorgang und die Marke fehlt, Befund 5). Idempotent; `false` = nicht verdrahtet oder
     * nicht schreibbar.
     */
    fun herunterfahren(): Boolean {
        val b = je[Waechter.BOOT_SPUR] as? BootspurWaechter ?: return false
        return synchronized(bootspurSperre) { runCatching { b.herunterfahren() }.getOrDefault(false) }
    }

    /** Alle Wächter außer den täglichen (Dienststart, 6-h-Lauf), in Reihenfolge der Inventur. */
    fun alle(): List<Laufbericht> = je.keys.filter { it !in TAEGLICH }.sortedBy { it.ordinal }.mapNotNull { laufen(it) }

    /** 24-h-Lauf: Berechtigungs-Wächter #15 und Auto-Revoke-Zustand #16. */
    fun taeglich(): List<Laufbericht> = TAEGLICH.filter { it in je }.mapNotNull { laufen(it) }

    /**
     * Grundlinie = Ist (nur nach geprüfter PIN aufrufen, `:app/Dienste.grundlinieUebernehmen`). W-14: [nachweis]
     * (Text der Zustandszeile) hat **keinen** Standardwert mehr – „mit PIN“ steht nur, wo der Aufrufer die PIN wirklich
     * geprüft hat (`Waechterlauf.MIT_PIN`), nie als stiller Default.
     */
    fun uebernehmen(w: Waechter, nachweis: String): Boolean =
        runCatching { je[w]?.uebernehmen(nachweis) == true }.getOrDefault(false)

    /**
     * Einen Eintrag als bekannt bestätigen (Installer-Herkunft je App, 16.10.2026) – nur nach geprüfter PIN
     * (`:app/Dienste.eintragBestaetigen`); [nachweis] wie bei [uebernehmen] ohne Standardwert.
     */
    fun bestaetigen(w: Waechter, schluessel: String, nachweis: String): Boolean =
        runCatching { je[w]?.bestaetigen(schluessel, nachweis) == true }.getOrDefault(false)

    /** Wächter, deren Grundlinie sich übernehmen lässt (Mengen-Wächter #1–#6, #8, #11). */
    fun uebernehmbar(w: Waechter): Boolean = je[w]?.uebernehmbar == true

    override fun empfangen(e: Systemereignis) {
        // #32: die Device-Admin-Rückrufe `onPasswordFailed/Succeeded` zählen bzw. setzen zurück.
        val fehlversuche = je[Waechter.FEHLVERSUCHE] as? FehlversuchsWaechter
        when (e.signal) {
            Signal.PASSWORT_FALSCH -> fehlversuche?.let { f -> protokollieren(runCatching { f.falsch() }) }
            Signal.PASSWORT_RICHTIG -> fehlversuche?.let { f -> protokollieren(runCatching { f.richtig() }) }
            // #37: `ACTION_SHUTDOWN` ⇒ Shutdown-Marke (der Empfänger wartet darauf, bevor der Prozess endet).
            Signal.HERUNTERFAHREN -> if (je[Waechter.BOOT_SPUR] is BootspurWaechter) {
                val ok = herunterfahren()
                Log.i(TAG, "BOOT_SPUR: Shutdown-Marke ${if (ok) "gesetzt" else "nicht schreibbar"}")
            }
            Signal.PAKET_ENTFERNT -> e.zusatz["paket"]?.takeIf { e.zusatz["datenWeg"] != "false" }?.let { p ->
                runCatching { paketEntfernt(p) }.onFailure { Log.w(TAG, "Paket vergessen: ${it.javaClass.simpleName}") }
            }
            Signal.PAKET_NEU, Signal.PAKET_ERSETZT -> e.zusatz["paket"]?.let { p ->
                runCatching { paketInstalliert(p) }.onFailure { Log.w(TAG, "Paket neu: ${it.javaClass.simpleName}") }
            }
            else -> Unit
        }
        AUSLOESER[e.signal].orEmpty().forEach { laufen(it) }
    }

    private fun protokollieren(r: Result<Laufbericht>) {
        r.onSuccess { Log.i(TAG, "${it.waechter.name}: ${it.text}") }
            .onFailure { Log.w(TAG, "FEHLVERSUCHE: Fehler ${it.javaClass.simpleName}") }
    }

    companion object {
        private const val TAG = "VigilWaechter"

        /** Nur im 24-h-Lauf (und nach Paket-Signalen): Berechtigungs-Wächter #15, Auto-Revoke #16. */
        val TAEGLICH: List<Waechter> = listOf(Waechter.BERECHTIGUNGEN, Waechter.AUTO_REVOKE)

        /**
         * Paket-Signale: Zero-Trust **zuerst** (sofort pausieren), dann App-Prüfung und die übrigen.
         * F-Eingriffswerkzeuge (1.1.0) **vor** dem Tracker-Scan: dessen Budget (bis 30 s für die erste App) soll eine
         * GEFAHR nicht aufhalten.
         */
        private val PAKET_NEU = listOf(
            Waechter.ZERO_TRUST, Waechter.APP_PRUEFUNG, Waechter.BERECHTIGUNGEN, Waechter.OVERLAY,
            Waechter.INSTALL_ERLAUBNIS, Waechter.INSTALLER_HERKUNFT, Waechter.EINGRIFFSWERKZEUGE, Waechter.TRACKER_SCAN,
        )

        /**
         * Signal → Wächter (Warden: Observer, `SCREEN_ON`, Dienststart; Plan §5.1 Spalte „Auslöser“). Install-Erlaubnis
         * und Nutzer-CA laufen zusätzlich im 6-h-Lauf, Nutzer-CA außerdem nach `TAG_CERT_AUTHORITY_INSTALLED`.
         */
        val AUSLOESER: Map<Signal, List<Waechter>> = mapOf(
            Signal.BEDIENUNGSHILFEN to listOf(Waechter.BEDIENUNGSHILFEN),
            Signal.BENACHRICHTIGUNGSZUGRIFF to listOf(Waechter.BENACHRICHTIGUNGSZUGRIFF),
            Signal.AUTOFILL to listOf(Waechter.AUTOFILL),
            Signal.ADB to listOf(Waechter.ADB),
            Signal.ENTWICKLEROPTIONEN to listOf(Waechter.ADB),
            Signal.OVERLAY_RECHT to listOf(Waechter.OVERLAY),
            Signal.BILDSCHIRM_AN to listOf(
                Waechter.GERAETEADMINS, Waechter.AUTOFILL, Waechter.STANDARD_APPS, Waechter.KENNUNGEN,
                Waechter.BIOMETRIE, Waechter.SENSOR_BEI_SPERRE,
            ),
            // F-Kamera/Mikrofon bei Sperre (1.1.0): Bildschirm aus beginnt die Sperrphase (Schwelle vormerken).
            Signal.BILDSCHIRM_AUS to listOf(Waechter.SENSOR_BEI_SPERRE),
            // #33: Displaysperre geändert (`onPasswordChanged`) und Entsperren (`USER_PRESENT`); das Entsperren beendet
            // auch die Sitzungen bei Sperre (F-Kamera/Mikrofon bei Sperre) und die Sperrphase der
            // Bildschirmübertragung.
            Signal.PASSWORT_GEAENDERT to listOf(Waechter.DISPLAYSPERRE),
            Signal.ENTSPERRT to
                listOf(Waechter.DISPLAYSPERRE, Waechter.SENSOR_BEI_SPERRE, Waechter.BILDSCHIRM_UEBERTRAGUNG),
            Signal.PAKET_NEU to PAKET_NEU,
            Signal.PAKET_ERSETZT to PAKET_NEU - Waechter.ZERO_TRUST,
            Signal.PAKET_ENTFERNT to listOf(
                Waechter.ZERO_TRUST, Waechter.APP_PRUEFUNG, Waechter.OVERLAY, Waechter.INSTALL_ERLAUBNIS,
                Waechter.STANDARD_APPS, Waechter.INSTALLER_HERKUNFT, Waechter.EINGRIFFSWERKZEUGE,
            ),
            Signal.SICHERHEITSPROTOKOLL to listOf(Waechter.SICHERHEITSPROTOKOLL),
            Signal.KENNUNG to listOf(Waechter.KENNUNGEN),
            Signal.KONTEN to listOf(Waechter.KONTEN),
            Signal.DATENTRAEGER_EIN to listOf(Waechter.DATENTRAEGER),
            Signal.DATENTRAEGER_AUS to listOf(Waechter.DATENTRAEGER),
            Signal.ZEIT_GEAENDERT to listOf(Waechter.UHR),
            Signal.ZEITZONE_GEAENDERT to listOf(Waechter.UHR),
            // N16: `onSystemUpdatePending` – der Patchstand-Wächter liest `getPendingSystemUpdate` sofort.
            Signal.SYSTEMUPDATE to listOf(Waechter.PATCHSTAND),
            // 16.10.2026: neue/entfernte Bluetooth-Kopplung sofort (Bond-State-Broadcast im Anker).
            Signal.BLUETOOTH_KOPPLUNG to listOf(Waechter.BLUETOOTH_KOPPLUNG),
            // F-Rufumleitung (1.1.0): Umleitungs-Indikator eines SIM-Abos (Rückruf der Rufumleitungswache, entprellt).
            Signal.RUFUMLEITUNG to listOf(Waechter.RUFUMLEITUNG),
            // F-Kamera/Mikrofon bei Sperre (1.1.0): Belegung geändert (Sensorwache) und Audio-Modus (Anrufende: das
            // Mikrofon zählt nach einer Anruf-Ausnahme ab hier neu – der Modus selbst ist nie eine Ausnahme).
            Signal.SENSOR to listOf(Waechter.SENSOR_BEI_SPERRE),
            Signal.AUDIOMODUS to listOf(Waechter.SENSOR_BEI_SPERRE),
            // F-Bildschirmübertragung (1.1.0): Display bzw. Aufnahme geändert (Displaywache, 2 s entprellt).
            Signal.UEBERTRAGUNG to listOf(Waechter.BILDSCHIRM_UEBERTRAGUNG),
            // F-WLAN-Wächter (1.1.0): WLAN verbunden, getrennt oder Merkmal geändert (Wlanwache, 2 s entprellt).
            Signal.WLAN to listOf(Waechter.WLAN_SICHERHEIT),
        )
    }
}
