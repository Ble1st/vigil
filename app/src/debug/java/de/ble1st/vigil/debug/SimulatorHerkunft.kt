package de.ble1st.vigil.debug

import de.ble1st.vigil.kern.waechter.App
import de.ble1st.vigil.kern.waechter.Aufnahmequelle
import de.ble1st.vigil.kern.waechter.BluetoothWaechter
import de.ble1st.vigil.kern.waechter.Bluetoothlage
import de.ble1st.vigil.kern.waechter.Displayart
import de.ble1st.vigil.kern.waechter.Displayroh
import de.ble1st.vigil.kern.waechter.Displaysicht
import de.ble1st.vigil.kern.waechter.EingriffWaechter
import de.ble1st.vigil.kern.waechter.Eingriffsbefund
import de.ble1st.vigil.kern.waechter.Eingriffsmerkmal
import de.ble1st.vigil.kern.waechter.Eingriffsprobe
import de.ble1st.vigil.kern.waechter.Eingriffsstatus
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Herkunftsmerkmal
import de.ble1st.vigil.kern.waechter.InstallerHerkunftWaechter
import de.ble1st.vigil.kern.waechter.Installerherkunft
import de.ble1st.vigil.kern.waechter.Netzverlauf
import de.ble1st.vigil.kern.waechter.Rufabo
import de.ble1st.vigil.kern.waechter.Rufmerkmal
import de.ble1st.vigil.kern.waechter.RufumleitungBewerter
import de.ble1st.vigil.kern.waechter.RufumleitungWaechter
import de.ble1st.vigil.kern.waechter.Rufumleitungslage
import de.ble1st.vigil.kern.waechter.Scanergebnis
import de.ble1st.vigil.kern.waechter.Scanstatus
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Sensorbelegung
import de.ble1st.vigil.kern.waechter.Sensorlage
import de.ble1st.vigil.kern.waechter.Systembau
import de.ble1st.vigil.kern.waechter.TrackerWaechter
import de.ble1st.vigil.kern.waechter.Trackermerkmal
import de.ble1st.vigil.kern.waechter.UebertragungWaechter
import de.ble1st.vigil.kern.waechter.Uebertragungslage
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Waechterumgebung
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlaneinordnung
import de.ble1st.vigil.kern.waechter.Wlanlage
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanverbindung

/**
 * **Nur Debug-Build – Simulator-Fälle Installer-Herkunft, Bluetooth-Kopplung, Tracker-Scan** (16.10.2026): je Art
 * der **echte** Wächter gegen eine Grundlinien-Kopie mit synthetischem Ist (eine erfundene App, eine erfundene
 * lokal verwaltete Adresse `02:…`, ein erfundener Scan) – die echten Grundlinien bleiben, das Ereignis läuft durch
 * die echte Pipeline ([umgebung] aus dem [Simulator]).
 */
internal class SimulatorHerkunft(
    private val eigenesPaket: String,
    private val umgebung: (Grundlinien) -> Waechterumgebung
) {
    /** Installer gewechselt (F-Droid → unbekannt) ⇒ `INSTALLER_AUFFAELLIG` WARNUNG. */
    fun installer(): String {
        val app = App(PAKET, NAME, false, herkunft = Installerherkunft(FREMDER_INSTALLER))
        val basis = Grundlinie(setOf(PAKET), namen = mapOf(PAKET to Herkunftsmerkmal("org.fdroid.fdroid").text))
        val u = umgebung(Grundlinien().mit(Waechter.INSTALLER_HERKUNFT, basis))
        val b = InstallerHerkunftWaechter({ listOf(app) }, eigenesPaket, u).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /** Ein neu gekoppeltes Gerät gegen eine leere Grundlinie ⇒ `BLUETOOTH_KOPPLUNG` WARNUNG (nur Kurzkennung). */
    fun bluetooth(): String {
        val u = umgebung(Grundlinien().mit(Waechter.BLUETOOTH_KOPPLUNG, Grundlinie(emptySet())))
        val b = BluetoothWaechter({ Bluetoothlage(true, listOf(ADRESSE)) }, u).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /** Update einer App ohne Tracker auf eine mit zwei Trackern ⇒ `TRACKER_NEU` HINWEIS. */
    fun tracker(): String {
        val app = App(PAKET, NAME, false, aktualisiertMs = 2)
        val alt = Trackermerkmal("1:-", Scanstatus.GEPRUEFT).text
        val u =
            umgebung(Grundlinien().mit(Waechter.TRACKER_SCAN, Grundlinie(setOf(PAKET), namen = mapOf(PAKET to alt))))
        val scanner = { _: App, _: Long -> Scanergebnis.Gefunden(setOf("appsflyer", "google_admob")) }
        val b = TrackerWaechter({ listOf(app) }, scanner, eigenesPaket, u).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /**
     * F-Rufumleitung (1.1.0): ein erfundenes SIM-Abo, Grundlinie „aus“ ⇒ an (entsperrt) ⇒ `RUFUMLEITUNG_AN` WARNUNG;
     * Grundlinie „an“ ⇒ seit 5 min aus ⇒ `RUFUMLEITUNG_AUS` HINWEIS.
     */
    fun rufumleitung(an: Boolean): String {
        val basis = Grundlinie(setOf(ABO), namen = mapOf(ABO to Rufmerkmal(0, !an).text))
        val u = umgebung(Grundlinien().mit(Waechter.RUFUMLEITUNG, basis))
        val seit = u.uhr.laufMs() - if (an) 0L else RufumleitungBewerter.ENTWARNUNG_MS
        val lage = Rufumleitungslage(listOf(Rufabo(ABO, 0, an, seit, bereit = true)), gesperrt = false)
        val b = RufumleitungWaechter({ lage }, u).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /**
     * F-Eingriffswerkzeuge (1.1.0): eine erfundene App, Grundlinie ohne Befund ⇒ ihr Update bringt das Frida-Gadget ⇒
     * `EINGRIFFSWERKZEUG` GEFAHR; bzw. Systembau mit Hersteller-Schlüsseln ⇒ Test-Schlüssel ⇒ `EINGRIFF_INDIZ` WARNUNG.
     */
    fun eingriff(app: Boolean): String {
        val a = App(PAKET, NAME, false, aktualisiertMs = 2)
        val sauber = Eingriffsmerkmal("1:-", Eingriffsstatus.GEPRUEFT).text
        val namen = mapOf(PAKET to sauber, EingriffWaechter.SYSTEM to sauber)
        val basis = Grundlinie(namen.keys, namen = namen)
        val u = umgebung(Grundlinien().mit(Waechter.EINGRIFFSWERKZEUGE, basis))
        val beleg = "APK-Eintrag lib/arm64-v8a/libfrida-gadget.so (Simulator)"
        val apk = if (app) mapOf(Eingriffsbefund.FRIDA_GADGET to beleg) else emptyMap()
        val bau = if (app) Systembau("release-keys", "user") else Systembau("test-keys", "user")
        val b = EingriffWaechter({ listOf(a) }, { Eingriffsprobe.Gelesen(apk) }, { bau }, eigenesPaket, u).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /**
     * F-Kamera/Mikrofon bei Sperre (1.1.0): Gerät gesperrt, Bildschirm aus, die Kamera seit 5 s bzw. das Mikrofon seit
     * 20 s belegt (erfundene Rückrufe), leere Grundlinie ⇒ `KAMERA_BEI_SPERRE` GEFAHR bzw. `MIKROFON_BEI_SPERRE`
     * WARNUNG.
     */
    fun sensor(kamera: Boolean): String {
        val u = umgebung(Grundlinien().mit(Waechter.SENSOR_BEI_SPERRE, Grundlinie(emptySet())))
        val seit = u.uhr.laufMs() - if (kamera) KAMERA_MS else MIKROFON_MS
        val quelle = if (kamera) Aufnahmequelle.RUECKKAMERA else Aufnahmequelle.MIKROFON
        val belegt = Sensorbelegung(true, seit, quellen = listOf(quelle))
        val frei = Sensorbelegung(false, seit)
        val lage = Sensorlage(
            kamera = if (kamera) belegt else frei,
            mikrofon = if (kamera) frei else belegt,
            gesperrt = true,
            bildschirmAus = true,
            phaseSeitLaufMs = seit,
            ausSeitLaufMs = seit,
            anruf = false,
            mikrofonStumm = false,
        )
        val b = SensorWaechter({ lage }, u).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /**
     * F-Bildschirmübertragung (1.1.0): Gerät gesperrt, Bildschirm an, ein externer Bildschirm **mit** sicherer Ausgabe
     * seit 3 s (erfundener Rückruf, erfundene Hersteller-Kennung), leere Grundlinie ⇒ `BILDSCHIRM_UEBERTRAGUNG`
     * WARNUNG.
     */
    fun uebertragung(): String {
        val u = umgebung(Grundlinien().mit(Waechter.BILDSCHIRM_UEBERTRAGUNG, Grundlinie(emptySet())))
        val seit = u.uhr.laufMs() - UEBERTRAGUNG_MS
        val roh = Displayroh(
            DISPLAY_ID, "Simulator-Bildschirm", BREITE, HOEHE, praesentation = true, sicher = true, an = true,
            hersteller = "SIM:1:2026",
        )
        val ziel = Displaysicht(roh, Displayart.EXTERN, seit, bekannt = true, gesperrt = true, aus = false)
        val lage = Uebertragungslage(
            listOf(ziel), gesperrt = true, bildschirmAus = false, phaseSeitLaufMs = seit, n5Wirksam = false,
        )
        val b = UebertragungWaechter({ lage }, u).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /**
     * F-WLAN-Wächter (1.1.0): Gerät gesperrt, seit 3 s mit einem offenen WLAN verbunden (erfundener Rückruf und
     * Handle), leere Grundlinie ⇒ `WLAN_UNSICHER` WARNUNG; mit [zwilling] trägt die Verbindung den erfundenen Namen
     * „Vigil-Simulator“, den die Grundlinie als WPA3-Netz kennt (nur der Prüfwert) ⇒ `WLAN_ZWILLING` GEFAHR.
     */
    fun wlan(zwilling: Boolean): String {
        val verlauf = if (zwilling) {
            val k = WlanWaechter.VERLAUF + Wlaneinordnung.schluessel(WLAN_NAME)
            mapOf(k to Netzverlauf(Wlansicherheit.SAE, 0).text)
        } else {
            emptyMap()
        }
        val u = umgebung(Grundlinien().mit(Waechter.WLAN_SICHERHEIT, Grundlinie(verlauf.keys, namen = verlauf)))
        val v = Wlanverbindung(
            WLAN_HANDLE, Wlansicherheit.OFFEN, u.uhr.laufMs() - UEBERTRAGUNG_MS, gesperrt = true, aus = true,
            frequenzMhz = WLAN_FREQUENZ, ssid = "\"$WLAN_NAME\"".takeIf { zwilling },
        )
        val b = WlanWaechter({ Wlanlage(listOf(v), mindestWirksam = false, konfigsperreWirksam = false) }, u).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    private companion object {
        const val WLAN_HANDLE = 9_999_000_000L
        const val WLAN_FREQUENZ = 2_437
        const val WLAN_NAME = "Vigil-Simulator"
        const val UEBERTRAGUNG_MS = 3_000L
        const val DISPLAY_ID = 9_998
        const val BREITE = 1_920
        const val HOEHE = 1_080
        const val KAMERA_MS = 5_000L
        const val MIKROFON_MS = 20_000L

        /** Erfundenes SIM-Abo (keine echte Subscription-ID). */
        const val ABO = "simulator-abo"
        const val PAKET = "com.example.vigilsimulator"
        const val NAME = "Vigil-Simulator"
        const val FREMDER_INSTALLER = "com.example.fremdinstaller"

        /** Lokal verwaltete (erfundene) Adresse – nie ein echtes Gerät. */
        const val ADRESSE = "02:00:00:56:49:47"
    }
}
