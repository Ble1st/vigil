package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId

/**
 * Die **fünf Alarme** von Vigil (Plan §2.8: `setAndAllowWhileIdle`, inexakt, ohne `SCHEDULE_EXACT_ALARM`; E-85).
 * Nur diese fünf gibt es; [code] ist der `requestCode` des `PendingIntent` (Termin-Selbstheilung #50 prüft mit
 * `FLAG_NO_CREATE`).
 * Gespeichert wird der Name – nie umbenennen.
 *
 * @property wanduhr `true` = `RTC_WAKEUP` (Uhrzeit), sonst `ELAPSED_REALTIME_WAKEUP` (Laufzeit seit dem Start).
 */
enum class Alarmart(val wanduhr: Boolean, val code: Int, val titel: String) {
    /** #30 Inaktivitäts-Neustart: N min nach dem letzten Entsperren. */
    INAKTIVITAET(wanduhr = false, code = 4201, titel = "Inaktivitäts-Neustart"),

    /** #31 Täglicher Neustart um HH:MM (Experte `daily_reboot`, E-19). */
    TAEGLICHER_NEUSTART(wanduhr = true, code = 4204, titel = "Täglicher Neustart"),

    /** #41 Funk-Auto-Aus (E-18, Automatik-Einstellung E-26): Prüfkette alle max(5 min, Frist/3) – seit M5 Dl. 3. */
    FUNK_AUS(wanduhr = false, code = 4205, titel = "Funk-Auto-Aus"),

    /**
     * #38 SIM-Frist (`sentinel/SimKillswitch.kt:67`): 15-s-**Abbruch-Fenster** nach einer SIM-Entnahme bei Sperre –
     * seit M5 Dl. 3 (ohne Löschen, E-8).
     */
    SIM_FRIST(wanduhr = false, code = 4206, titel = "SIM-Frist"),

    /**
     * #39 Offline-Prüfung (**E-85**, M5 Dl. 4): nur geplant, solange das Gerät offline ist **und** Offline-Schwellen
     * eingestellt sind; Zeitpunkt = nächste noch nicht gemeldete Schwelle (ein offline liegendes, unbenutztes Gerät
     * bekäme sonst keinen Eingang bis zum 6-h-Lauf).
     */
    OFFLINE_PRUEFUNG(wanduhr = false, code = 4207, titel = "Offline-Prüfung"),
    ;

    /** Alle fünf sind gebaut (bis M5 Dl. 2 waren `FUNK_AUS` und `SIM_FRIST` reserviert). */
    val gebaut: Boolean get() = true
}

/**
 * Ein geplanter Termin (persistent, `:daten/Terminspeicher`): [zeitpunktMs] auf der Uhr der [art] (Laufzeit bzw.
 * Wanduhr), [boot] = `BOOT_COUNT` bei der Planung (Laufzeit-Termine gelten nur im selben Boot), [versuche] =
 * Folgeversuche nach Anruf bzw. gescheitertem Neustart.
 */
data class Termin(val art: Alarmart, val zeitpunktMs: Long, val boot: Long, val versuche: Int = 0)

/**
 * Ein angestecktes USB-Gerät bzw. AOA-Zubehör (#26, Warden `UsbAccessoryAllowlist.Entry`). [schluessel] =
 * `vendorId:productId` (OTG-Gerät, Telefon ist Host) bzw. `Hersteller|Modell` (AOA-Zubehör); **nie** eine
 * Seriennummer. Ein PC taucht hier nie auf (er gibt sich über `USB_STATE` nicht zu erkennen).
 */
data class Zubehoer(
    val schluessel: String,
    val name: String,
    val gesehenWandMs: Long = 0L,
    val vertraut: Boolean = false,
) {
    /** AOA-Zubehör (`Hersteller|Modell`) – nur das ist für den Forensik-Schutz vertrauensfähig. */
    val istAoa: Boolean get() = '|' in schluessel
}

/** Ein Eingang der Automaten (Plan §2.4 Schablone 2): System-Signal, Alarm, Boot oder Rückmeldung. */
sealed interface Eingang {
    data object BildschirmAus : Eingang

    data object BildschirmAn : Eingang

    data object Entsperrt : Eingang

    /**
     * `USB_STATE`: [daten] = verbunden **und** konfiguriert (Host hat das Gerät eingerichtet), [zubehoerModus] =
     * Funktion `accessory`, [anfang] = erster (Sticky-)Wert bei der Registrierung – nur Grundlinie.
     */
    data class UsbZustand(val daten: Boolean, val zubehoerModus: Boolean, val anfang: Boolean) : Eingang

    /** 3 s nach einer USB-Datenverbindung bei Sperre (AOA-Erkennung, Warden `ForensikZubehoer.WARTEN_MS`). */
    data object UsbPruefen : Eingang

    /**
     * V-6: kurz nach „Display aus“ ohne bestätigte Displaysperre – der Keyguard greift oft erst nach der
     * Sperrverzögerung; erst jetzt wird (nur bei `gesperrt`) gesperrt.
     */
    data object SperrePruefen : Eingang

    /**
     * N18: der Audio-Modus hat gewechselt (`AudioManager.OnModeChangedListener`) – Anruf begonnen oder beendet. Nur der
     * Anlass; ob ein Anruf läuft, liest die Lage selbst ([Automatiklage.anruf], dieselbe Prüfung wie C-03/C-05).
     */
    data object AnrufWechsel : Eingang

    /** `USB_DEVICE_ATTACHED` bzw. `USB_ACCESSORY_ATTACHED`. */
    data class UsbAngesteckt(val zubehoer: Zubehoer) : Eingang

    data class Alarm(val art: Alarmart) : Eingang

    /** Boot-Abgleich (nach Neustart oder App-Update) bzw. Dienststart. */
    data object Boot : Eingang

    /** Uhr oder Zeitzone geändert (der tägliche Termin steht in Wandzeit). */
    data object Zeitwechsel : Eingang

    /** Ein Neustart der Automatik wurde nicht ausgelöst (Anruf, zu früh, Fehler) – Folgeversuch prüfen. */
    data class NeustartAusgeblieben(val art: Alarmart, val grund: String) : Eingang

    /** `SIM_STATE_CHANGED` (#38): die Slots neu lesen und vergleichen. */
    data object SimWechsel : Eingang

    /** Standardnetz verfügbar oder verloren (`ConnectivityManager.NetworkCallback`, #39/#40). */
    data object Netzwechsel : Eingang

    /** 6-h-Takt bzw. „jetzt prüfen“: Netz-Automaten und Funk-Auto-Aus auswerten (kein Sperren/Lösen). */
    data object Takt : Eingang
}

/** Was ein Automat auslöst; ausgeführt nur vom `AutomatikAusfuehrer` in `:laufzeit` (Plan §2.4). */
sealed interface Automatikbefehl {
    /** Wer den Befehl erzeugt hat (Gesundheit je Automat). */
    val automat: Automat

    /**
     * Laufzeitwirkung über den einen Änderungspfad (Herkunft REAKTION, Besitzliste, nie Soll). [ausfallBeiFehler] =
     * `false`: eine nicht wirksame Wirkung steht nur als Abweichung im Protokoll (Zeile des Pfads), sie ist kein
     * Ausfall des Automaten (N18: das Mikrofon ist eine Zugabe zur Diebstahl-Sperre, die übrigen Ziele wirken).
     */
    data class Laufzeit(
        override val automat: Automat,
        val auftrag: Auftrag.Laufzeit,
        val ausfallBeiFehler: Boolean = true,
    ) : Automatikbefehl

    /**
     * Reaktion `NEUSTART_BFU` über `kern/reaktion` (nur AFU, 1×/10 min, nie bei Anruf); [folge] = Alarm für
     * Folgeversuche.
     */
    data class Neustart(override val automat: Automat, val anlass: String, val folge: Alarmart?) : Automatikbefehl

    /** Ein Ereignis in die Pipeline (Reaktionstabelle). */
    data class Ereignis(
        override val automat: Automat,
        val art: Ereignisart,
        val stufe: Meldestufe,
        val nutzlast: Map<String, String> = emptyMap(),
    ) : Automatikbefehl

    /** Termin planen (ersetzt einen bestehenden derselben Art). */
    data class Planen(override val automat: Automat, val termin: Termin) : Automatikbefehl

    data class Absagen(override val automat: Automat, val art: Alarmart) : Automatikbefehl

    /** Nach [ms] den Eingang [dann] auf dem Strang (USB-Wartezeit). */
    data class Warten(override val automat: Automat, val ms: Long, val dann: Eingang) : Automatikbefehl

    /** Ein angestecktes Gerät in die Zubehör-Liste (#26). */
    data class Merken(override val automat: Automat, val zubehoer: Zubehoer) : Automatikbefehl

    /** Eine Zustandszeile ins Protokoll (keine Meldung). */
    data class Zeile(override val automat: Automat, val text: String) : Automatikbefehl

    /**
     * #38: die Reaktion auf ein **schon gemeldetes** Ereignis nach der Frist (ohne Pipeline: nicht entprellt, keine
     * zweite Ereigniszeile) – Reaktionstabelle mit Nutzlast `frist = abgelaufen`.
     */
    data class Reaktion(
        override val automat: Automat,
        val art: Ereignisart,
        val stufe: Meldestufe,
        val nutzlast: Map<String, String>,
    ) : Automatikbefehl

    /** #41: einen Funk abschalten (`:geraet`, Device-Owner-Ausnahme); nur lockernd, keine Restriktion, kein Soll. */
    data class FunkAus(override val automat: Automat, val funk: Funk, val minuten: Int) : Automatikbefehl

    /** Den [Netzstand] speichern (vor allen Ereignissen desselben Eingangs). */
    data class Stand(override val automat: Automat, val stand: Netzstand) : Automatikbefehl
}

/** Die Automaten (Gesundheit je Automat; `Waechter`-Eintrag mit gleichem Namen). */
enum class Automat {
    USB_AUTOSPERRE,
    USB_FORENSIK,
    DIEBSTAHL_SPERRE,
    INAKTIVITAET,
    TAEGLICHER_NEUSTART,
    TERMINE,
    SIM_NOTSCHALTER,
    OFFLINE,
    NETZWEG,
    FUNK_AUS,
}

/**
 * Die Lage zum Zeitpunkt eines Eingangs (vom Ausführer frisch gelesen). Unlesbares ist `null` und wird jeweils so
 * gedeutet, dass nie gelockert und nie neu gestartet wird.
 *
 * @property gesperrt Keyguard gesperrt (`KeyguardManager.isKeyguardLocked`).
 * @property afu seit dem Start mindestens einmal entsperrt.
 * @property anruf laufender Anruf; `null` = nicht lesbar (zählt wie „ja“).
 * @property besitz je Besitzer die von Vigil zur Laufzeit gesetzten Ziele (Besitzlisten, WD-04).
 * @property termine gespeicherte Termine.
 * @property zubehoer die Zubehör-Liste (#26); [verbunden] die Schlüssel der gerade verbundenen Geräte/Zubehöre.
 * @property usbAbschaltbar `canUsbDataSignalingBeDisabled`.
 * @property naechsterTaeglich nächster Termin des täglichen Neustarts (Wandzeit, nach jetzt; vom Ausführer gerechnet).
 * @property netz gespeicherter [Netzstand] (#38/#39/#41); `null` = nicht lesbar ⇒ die Netz-Automaten ruhen.
 * @property sim SIM-Zustand je Slot; `null` = nicht lesbar bzw. ohne Telefonie.
 * @property online Standardnetz vorhanden (`activeNetwork`); `null` = nicht lesbar.
 * @property netzweg Mobilfunk-Datenweg (L5-Fakten, #40).
 * @property funk WLAN/Bluetooth an und verbunden (#41).
 */
data class Automatiklage(
    val soll: Set<KatalogId>,
    val gesperrt: Boolean?,
    val afu: Boolean,
    val anruf: Boolean?,
    val laufMs: Long,
    val wandMs: Long,
    val boot: Long,
    val werte: Einstellwerte = Einstellwerte(),
    val besitz: Map<String, Set<String>> = emptyMap(),
    val termine: Map<Alarmart, Termin> = emptyMap(),
    val zubehoer: List<Zubehoer> = emptyList(),
    val verbunden: List<String> = emptyList(),
    val usbAbschaltbar: Boolean? = false,
    val naechsterTaeglich: Long? = null,
    val netz: Netzstand? = null,
    val sim: Map<Int, Simzustand>? = null,
    val online: Boolean? = null,
    val netzweg: Netzweglage = Netzweglage.UNLESBAR,
    val funk: Funklage = Funklage(),
) {
    fun eigene(besitzer: String): Set<String> = besitz[besitzer].orEmpty()

    /** Ein als vertraut markiertes Gerät/Zubehör ist gerade verbunden (Hardware-Ausnahme, Warden). */
    val vertrautVerbunden: Boolean get() = zubehoer.any { it.vertraut && it.schluessel in verbunden }

    /** Name des ersten verbundenen, vertrauten **AOA**-Zubehörs (Forensik, Warden `ForensikZubehoer.vertraut`). */
    val vertrautesAoa: String?
        get() = zubehoer.firstOrNull { it.vertraut && it.istAoa && it.schluessel in verbunden }?.name
}

/** Besitzer der Laufzeitwirkungen (Schlüssel der Besitzlisten, `:daten/Besitzlisten`) – nie umbenennen. */
object Besitzer {
    const val USB_AUTOSPERRE: String = "usb_autosperre"
    const val DIEBSTAHL_SPERRE: String = "diebstahl_sperre"

    /**
     * #40 Netzweg (Plan §2.6): Sonderfall – die Liste nennt die **Soll-IDs**, deren Laufzeitwirkung ausgesetzt ist
     * (nur `wifi_state`); der Soll bleibt. Nur `kern/automatik/Netzautomaten` erteilt solche Aufträge (Konsist).
     */
    const val NETZWEG: String = "netzweg"

    /**
     * #46 Vigil-Kiosk (M6, Warden `SentinelRestrictionPlan`): die Restriktionen, die der Kiosk selbst gesetzt hat –
     * nur sie nimmt das Beenden zurück; was vorher schon galt, gehört dem Nutzer.
     */
    const val KIOSK: String = "kiosk"

    /** Alle Besitzer (der Ausführer liest jede Liste in die Lage). */
    val ALLE: List<String> = listOf(USB_AUTOSPERRE, DIEBSTAHL_SPERRE, NETZWEG, KIOSK)

    /**
     * **H-3 (Emulator-Nachtest 6, 24.10.2026): Anzeigename einer gezählten Laufzeitwirkung** (Wochenbericht „Nur
     * gezählt“) statt des Zählschlüssels „‹Besitzer› setzen|zurücknehmen“ (`Laufzeitpfad.zaehlschluessel`, im
     * Zählerstand gespeichert – nie ändern): „Diebstahl-Sperre gesetzt“, „WLAN-Sperre ausgesetzt (Netzweg)“. Beim
     * Netzweg heißt „zurücknehmen“ aussetzen und „setzen“ wieder wirksam. Ein unbekannter Schlüssel bleibt stehen.
     */
    fun wirkung(schluessel: String): String {
        val besitzer = schluessel.substringBeforeLast(' ')
        val an = when (schluessel.substringAfterLast(' ')) {
            SETZEN -> true
            ZURUECKNEHMEN -> false
            else -> null
        }
        // Anzeigenamen der Besitzer mit Restriktionen (der Netzweg setzt aus statt zu setzen).
        val name = when (besitzer) {
            USB_AUTOSPERRE -> "USB-Auto-Sperre"
            DIEBSTAHL_SPERRE -> "Diebstahl-Sperre"
            KIOSK -> "Kiosk-Sperren"
            else -> null
        }
        return when {
            an == null -> schluessel
            besitzer == NETZWEG -> if (an) NETZWEG_WIEDER else NETZWEG_AUSGESETZT
            name == null -> schluessel
            an -> "$name gesetzt"
            else -> "$name zurückgenommen"
        }
    }

    private const val NETZWEG_WIEDER = "WLAN-Sperre wieder wirksam (Netzweg)"
    private const val NETZWEG_AUSGESETZT = "WLAN-Sperre ausgesetzt (Netzweg)"

    /** Die Verben des Zählschlüssels (`Laufzeitpfad.zaehlschluessel`). */
    const val SETZEN: String = "setzen"
    const val ZURUECKNEHMEN: String = "zurücknehmen"
}

/** Port: die Besitzlisten (`:daten/Besitzlisten`). Unlesbar ⇒ Fehler (dann wird nichts gelockert). */
interface Besitzablage {
    fun liste(besitzer: String): Result<Set<String>>

    /** Ersetzt die Liste; leer = Besitzer entfernt. Synchron abgeschlossen (atomare Datei). */
    fun ersetzen(besitzer: String, eintraege: Set<String>): Result<Unit>
}

/**
 * Port: Nutzerrestriktionen **ohne** Katalog-ID (Diebstahl-Sperre, `:geraet`). Schreibend nur aus dem Änderungspfad
 * (`kern/aenderung/Laufzeitpfad`, Konsist „setzen nur im Änderungspfad“).
 */
interface Laufzeitgeraet {
    /** Gesetzt? `null` = nicht lesbar. */
    fun ist(restriktion: String): Boolean?

    fun setzen(restriktion: String, an: Boolean): Result<Unit>

    /** E-65: die Katalog-ID, die diese Restriktion als Richtlinie setzt (dann gilt ihr Soll), sonst `null`. */
    fun katalogId(restriktion: String): KatalogId?

    /**
     * Restriktionen, die am Gerät **wirken**, aber nicht (mehr) von Vigil gesetzt sind – Kandidaten für hängende
     * Reste (Core-M6, 18.10.2026); `null` = nicht lesbar. Enthält auch Basis-Restriktionen des Systems, deshalb
     * schneidet der Laufzeitpfad mit Vigils eigenen Laufzeit-Restriktionen.
     */
    fun nichtEigenWirksam(): Set<String>? = emptySet()

    /** Einen hängenden Rest auffrischen (einmal setzen und aufheben); nur der Laufzeitpfad ruft das. */
    fun auffrischen(
        restriktion: String
    ): Result<Unit> = Result.failure(UnsupportedOperationException("nicht verdrahtet"))
}

/** Port: die gespeicherten Termine (`:daten/Terminspeicher`). */
interface Terminablage {
    fun lesen(): Map<Alarmart, Termin>

    fun schreiben(termin: Termin): Result<Unit>

    fun entfernen(art: Alarmart): Result<Unit>
}

/** Port: die Zubehör-Liste (`:daten/Zubehoerliste`, #26). */
interface Zubehoerablage {
    fun lesen(): List<Zubehoer>

    fun merken(z: Zubehoer): Result<Unit>

    /** Vertrauen setzen/entziehen; `false` = Schlüssel unbekannt. */
    fun vertrauen(schluessel: String, vertraut: Boolean): Result<Boolean>

    /** Eintrag entfernen (mit seinem Vertrauen, Seite Automatik M5 Dl. 4); `false` = Schlüssel unbekannt. */
    fun entfernen(schluessel: String): Result<Boolean>
}
