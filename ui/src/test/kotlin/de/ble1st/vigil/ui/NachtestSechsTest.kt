package de.ble1st.vigil.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.kern.auswertung.Dohdienst
import de.ble1st.vigil.kern.auswertung.Netzbefund
import de.ble1st.vigil.kern.auswertung.Netzerkennung
import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Automat
import de.ble1st.vigil.kern.automatik.Automatikbefehl
import de.ble1st.vigil.kern.automatik.Automatiklage
import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.automatik.Eingang
import de.ble1st.vigil.kern.automatik.Funk
import de.ble1st.vigil.kern.automatik.Inaktivitaet
import de.ble1st.vigil.kern.automatik.Netzstand
import de.ble1st.vigil.kern.automatik.Netzweg
import de.ble1st.vigil.kern.automatik.Netzweglage
import de.ble1st.vigil.kern.automatik.Offline
import de.ble1st.vigil.kern.automatik.SimNotschalter
import de.ble1st.vigil.kern.automatik.Simfrist
import de.ble1st.vigil.kern.automatik.Simzustand
import de.ble1st.vigil.kern.automatik.Sperrautomaten
import de.ble1st.vigil.kern.automatik.TaeglicherNeustart
import de.ble1st.vigil.kern.automatik.Termin
import de.ble1st.vigil.kern.automatik.UsbForensik
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.kern.bericht.Berichtsformen
import de.ble1st.vigil.kern.bericht.Hinweisgruppe
import de.ble1st.vigil.kern.ereignis.ABGELAUFEN
import de.ble1st.vigil.kern.ereignis.ANMELDESEITE
import de.ble1st.vigil.kern.ereignis.ANRUF
import de.ble1st.vigil.kern.ereignis.AUFLOESUNG
import de.ble1st.vigil.kern.ereignis.AUFNAHMEQUELLE
import de.ble1st.vigil.kern.ereignis.BAND
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.BILDSCHIRM
import de.ble1st.vigil.kern.ereignis.BILDSCHIRMAUFNAHME
import de.ble1st.vigil.kern.ereignis.BISHER
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.DIENST
import de.ble1st.vigil.kern.ereignis.DISPLAYART
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.FRIST
import de.ble1st.vigil.kern.ereignis.FRUEHER
import de.ble1st.vigil.kern.ereignis.GESPERRT
import de.ble1st.vigil.kern.ereignis.HERKUNFT
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.KENNUNG
import de.ble1st.vigil.kern.ereignis.MINDESTSICHERHEIT
import de.ble1st.vigil.kern.ereignis.MINUTEN
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.NETZ
import de.ble1st.vigil.kern.ereignis.OFFEN
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.ereignis.RICHTUNG
import de.ble1st.vigil.kern.ereignis.ROLLE
import de.ble1st.vigil.kern.ereignis.SCHRITT
import de.ble1st.vigil.kern.ereignis.SEKUNDEN
import de.ble1st.vigil.kern.ereignis.SHA256
import de.ble1st.vigil.kern.ereignis.SICHER
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import de.ble1st.vigil.kern.ereignis.SLOT
import de.ble1st.vigil.kern.ereignis.SPRUNG_MS
import de.ble1st.vigil.kern.ereignis.STUMM
import de.ble1st.vigil.kern.ereignis.TAG
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.ereignis.WERT_AN
import de.ble1st.vigil.kern.ereignis.WERT_AUS
import de.ble1st.vigil.kern.ereignis.WERT_JA
import de.ble1st.vigil.kern.ereignis.WERT_NEIN
import de.ble1st.vigil.kern.ereignis.WERT_UNBEKANNT
import de.ble1st.vigil.kern.ereignis.WLANSTANDARD
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ereignis.ZIEL
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.nutzer.Leihnutzerstart
import de.ble1st.vigil.kern.reaktion.Neustartentscheidung
import de.ble1st.vigil.kern.waechter.AdbWaechter
import de.ble1st.vigil.kern.waechter.App
import de.ble1st.vigil.kern.waechter.Appbefund
import de.ble1st.vigil.kern.waechter.Appdetail
import de.ble1st.vigil.kern.waechter.Appquelle
import de.ble1st.vigil.kern.waechter.Aufnahmequelle
import de.ble1st.vigil.kern.waechter.BluetoothWaechter
import de.ble1st.vigil.kern.waechter.Displayart
import de.ble1st.vigil.kern.waechter.Eingriffserkennung
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Kennung
import de.ble1st.vigil.kern.waechter.KontenWaechter
import de.ble1st.vigil.kern.waechter.Kontobefund
import de.ble1st.vigil.kern.waechter.RufumleitungBewerter
import de.ble1st.vigil.kern.waechter.Sensor
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Sicherheitslogwaechter
import de.ble1st.vigil.kern.waechter.Systembau
import de.ble1st.vigil.kern.waechter.Trackerliste
import de.ble1st.vigil.kern.waechter.Trackerscan
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Wlanband
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.kern.waechter.Wlaneinordnung
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import de.ble1st.vigil.ui.waechter.Detailfelder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

private fun ressourcen(sprache: Locale): Resources =
    Kontext.createConfigurationContext(Configuration(Kontext.resources.configuration).apply { setLocale(sprache) })
        .resources

/** Englische Anzeige eines deutschen Kern-Texts (wie `kernText` in englischer Oberfläche). */
private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

/**
 * Deutsche Wörter in englischer Anzeige – die Liste aus Nachtest 5 und die Wörter der Befunde H-1…H-3
 * (Nutzlast-Werte, Automaten-Zeilen, Zählschlüssel der Laufzeitwirkungen).
 */
private val DEUTSCH = Regex(
    "[äöüßÄÖÜ]|\\b(nicht|und|oder|gesetzt|Grundlinie|davon|keine|kein|lesbar|schreibbar|Einträge|geprüft|" +
        "gescheitert|übernommen|Geräte|Konten|Zähler|Soll|Wächter|Schritte|eingerichtet|Neustart|Gerät|seit|" +
        "wurde|ist|sind|aus|mit|ohne|nach|vor|bei|Fehlversuch|Displaysperre|Sicherheitsprotokoll|Zustand|" +
        "Ereignisse|Gefahr|Warnung|Hinweis|Hinweise|Protokollzeilen|Zeilen|Stufe|Vorgänge|beendet|gestartet|" +
        "Letzter|Ausfall|offen|Jetzt|Entprellt|Bildschirm|Entsperrt|Woche|Tagen|Tage|Tag(?! Manager)|nie|" +
        "intakt|Abbruch|Datenträger|eingehängt|entfernt|Uhr|verstellt|Minuten|mindestens|entnommen|Richtlinie|" +
        "Schlüssel|Protokoll|Abgleich|Sperre|Folge|Schwelle|Kennung|repariert|" +
        // H-1…H-3 (Nachtest 6)
        "hinzu|weg|abgelaufen|angelegt|laufend|Zeile|Kopf|Datei|Kette|Frist|Slot|erneut|Netzweg|Netz|ausgesetzt|" +
        "wirksam|Mobilfunk|Flugmodus|Daten|übersprungen|Folgeversuch|verschoben|ausgelassen|Termin|morgen|" +
        "Verbindung|abgeschaltet|Anruf|läuft|Laufzeitwirkung|TEILABBRUCH|ABGEBROCHEN|FEHLER|Besitzliste|nichts|" +
        "setzen|zurücknehmen|zurückgenommen|diebstahl_sperre|usb_autosperre|netzweg|Wieder|wieder|Inaktivität|" +
        "Täglicher|Reaktion|abgebrochen|Ereignis|bleibt|Wachhund|Kachel|verweigert)\\b",
)

private fun pruefeAlle(paare: Collection<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }
        .map { "„${it.second}“ ⇐ „${it.first}“" }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

/** Platzhalter `${…}`/`$name` eines Quelltext-Literals durch einen Wert ersetzen (wie `KernuebersetzungTest`). */
private fun mitWerten(t: String): String =
    t.replace(Regex("""\$\{[^}]*(\{[^}]*\}[^}]*)*\}"""), "1").replace(Regex("""\$[a-zA-Z_][\w.]*"""), "1")

/** Ein Quelltext-Literal als Muster: jeder Platzhalter steht für einen beliebigen Wert. */
private fun alsMuster(t: String): Regex =
    Regex(t.split(Regex("""\$\{[^}]*(\{[^}]*\}[^}]*)*\}|\$[a-zA-Z_][\w.]*""")).joinToString(".+") { Regex.escape(it) })

private const val KERN = "../kern/src/main/kotlin/de/ble1st/vigil/kern"
private const val WAECHTER = "../waechter/src/main/kotlin/de/ble1st/vigil/waechter"

private fun quellen(vararg pfade: String): List<File> = pfade.flatMap { p ->
    File(p).walkTopDown().filter { it.extension == "kt" }.toList()
}

/**
 * **H-1 (Emulator-Nachtest 6, 24.10.2026): die Nutzlast-Werte aller Ereignis-Erzeuger** – jede Art mit den Werten,
 * die ihre Erzeuger wirklich schreiben (über die öffentlichen Erzeuger bzw. ihre Konstanten): Richtung der Konten und
 * Bluetooth-Kopplung, Frist des SIM-Notschalters, Schritt des Leihnutzers, Phase der ADB-Meldung, Herkunft des
 * Sicherheitsprotokolls, Anlass des Gerätestarts, Rolle der Standard-Apps, Befund der Kettenprüfung, Einzelheiten
 * (USB, App, Installer, Tracker). `Erzeugerproben.alle()` nimmt sie auf.
 */
internal object Nutzlastproben {
    private const val T = Beispiele.JETZT

    private fun ereignis(art: Ereignisart, quelle: Waechter, n: Map<String, String>, stufe: Meldestufe = art.stufe) =
        Ereignis(art, T, 1, quelle.titel, art.pflicht.associateWith { "x" } + n, stufe)

    /** Die Rollen der Standard-Apps (`StandardAppsLeser.ROLLEN`, `:waechter` – hier aus dem Quelltext). */
    fun rollen(): List<String> =
        ROLLENMUSTER.findAll(File("$WAECHTER/StandardAppsLeser.kt").readText()).map { it.groupValues[1] }.toList()

    /** Die Befunde der Kettenprüfung (`Kettenpruefung.kt`: Bruch, Abbruch, nicht prüfbar) mit Werten. */
    fun kettenbefunde(): List<String> {
        val q = File("../kern/src/main/kotlin/de/ble1st/vigil/kern/protokoll/Kettenpruefung.kt").readText()
        return KETTE.findAll(q).map { mitWerten(it.groupValues[1]) }.toList().distinct()
    }

    fun alle(): List<Ereignis> = buildList {
        val konto = Kontobefund(Grundlinie(emptySet()), listOf("com.google"), listOf("com.example"), true, false)
        addAll(KontenWaechter.ereignisse(konto, frp = true, wandMs = T, laufMs = 1))
        listOf(BluetoothWaechter.HINZU, BluetoothWaechter.WEG).forEach { r ->
            val n = mapOf(RICHTUNG to r, KENNUNG to "ab12")
            add(ereignis(Ereignisart.BLUETOOTH_KOPPLUNG, Waechter.BLUETOOTH_KOPPLUNG, n))
        }
        listOf(OFFEN, ABGELAUFEN).forEach { f ->
            val n = mapOf(TEXT to "SIM aus Slot 1 bei gesperrtem Gerät entnommen", FRIST to f)
            add(ereignis(Ereignisart.SIM_ENTNOMMEN_GESPERRT, Waechter.SIM_NOTSCHALTER, n))
        }
        listOf(Leihnutzerstart.ANGELEGT, Leihnutzerstart.GESTARTET).forEach { s ->
            add(Ereignis(Ereignisart.LEIHNUTZER, T, 1, Leihnutzerstart.QUELLE, mapOf(SCHRITT to s)))
        }
        listOf(AdbWaechter.HINWEIS, AdbWaechter.GEFAHR).forEach { p ->
            add(ereignis(Ereignisart.ADB_AN, Waechter.ADB, mapOf(AdbWaechter.PHASE to p)))
        }
        listOf(Sicherheitslogwaechter.LAUFEND, Sicherheitslogwaechter.VOR_NEUSTART).forEach { h ->
            val text = "ADB-Shell genutzt (erster Zugriff seit dem Gerätestart)"
            val n = mapOf(TAG to "TAG_ADB_SHELL_CMD", TEXT to text)
            add(ereignis(Ereignisart.SICHERHEITSPROTOKOLL, Waechter.SICHERHEITSPROTOKOLL, n + (HERKUNFT to h)))
        }
        // Gerätestart (`Bootschritte`, `:laufzeit`): Anlass immer „Neustart“ (BootEmpfaenger.NEUSTART).
        add(ereignis(Ereignisart.GESTARTET, Waechter.BOOT_ABGLEICH, mapOf("anlass" to "Neustart")))
        rollen().forEach { r ->
            val n = mapOf(ROLLE to r, PAKET to "com.fremd", NAME to "Fremd")
            add(ereignis(Ereignisart.STANDARD_APP_GEAENDERT, Waechter.STANDARD_APPS, n))
        }
        Kennung.entries.forEach { k ->
            val n = mapOf(KENNUNG to k.schluessel, NAME to k.anzeige, TEXT to "${k.anzeige}: 0 → 1")
            add(ereignis(Ereignisart.KENNUNG_GEAENDERT, Waechter.KENNUNGEN, n))
        }
        kettenbefunde().forEach { g ->
            add(ereignis(Ereignisart.PROTOKOLL_BRUCH, Waechter.PROTOKOLLKETTE, mapOf(BEFUND to "Zeile 3: $g")))
        }
        addAll(einzelheiten())
        // F-Rufumleitung (1.1.0): jeder Text des Erzeugers (an: entsperrt/gesperrt × alt/neue SIM; aus) je Slot.
        listOf(0, 1).forEach { s ->
            listOf(false, true).forEach { g ->
                listOf(false, true).forEach { neu ->
                    val n = mapOf(SLOT to "${s + 1}", TEXT to RufumleitungBewerter.antext(s, g, neu))
                    add(ereignis(Ereignisart.RUFUMLEITUNG_AN, Waechter.RUFUMLEITUNG, n))
                }
            }
            val n = mapOf(SLOT to "${s + 1}", TEXT to RufumleitungBewerter.aus(s))
            add(ereignis(Ereignisart.RUFUMLEITUNG_AUS, Waechter.RUFUMLEITUNG, n))
        }
        addAll(eingriffe())
        addAll(sensoren())
        addAll(uebertragungen())
        addAll(wlan())
        addAll(netz())
        // Rohkennungen und Zahlen (bleiben stehen): Uhr, Soll, Fehlversuche, Offline, Zertifikat.
        add(ereignis(Ereignisart.UHR_VERSTELLT, Waechter.UHR, mapOf(SPRUNG_MS to "600000")))
        add(ereignis(Ereignisart.SOLL_ABWEICHUNG, Waechter.SOLL_ABGLEICH, mapOf(IDS to "auto_time,usb_otg")))
        add(ereignis(Ereignisart.OFFLINE_SEIT, Waechter.OFFLINE, mapOf(MINUTEN to "15")))
        add(ereignis(Ereignisart.NUTZER_CA_NEU, Waechter.NUTZER_CA, mapOf(SHA256 to "ab12cd", NAME to "CN=Fremd")))
    }

    /** Einzelheiten (`detail`) der Erzeuger: USB-Wächter, App-Prüfung, Installer-Herkunft, Tracker-Scan. */
    private fun einzelheiten(): List<Ereignis> = buildList {
        val vertraut = Zubehoer("Hersteller|Autoradio", "Autoradio", vertraut = true)
        listOf(emptyList(), listOf(vertraut)).forEach { z ->
            val verbunden = listOf(vertraut.schluessel)
            val l = Automatiklage(emptySet(), true, true, false, 1, T, 1, zubehoer = z, verbunden = verbunden)
            UsbForensik.pruefen(l).filterIsInstance<Automatikbefehl.Ereignis>().forEach { b ->
                add(ereignis(b.art, Waechter.USB_FORENSIK, b.nutzlast, b.stufe))
            }
        }
        val app = App("com.fremd", "Fremd", system = false, quelle = Appquelle.SIDELOAD)
        Appquelle.entries.forEach { q ->
            val a = app.copy(quelle = q, installer = "com.x".takeIf { q != Appquelle.SIDELOAD })
            val n = mapOf(PAKET to a.paket, NAME to a.name, BEFUND to Appbefund.SIDELOAD.text) +
                (DETAIL to Appdetail.text(a, Appbefund.entries.toSet(), setOf("android.permission.CAMERA")))
            add(ereignis(Ereignisart.APP_AUFFAELLIG, Waechter.APP_PRUEFUNG, n))
        }
        val ids = Trackerliste.ALLE.map { it.id }.take(2)
        val tracker = mapOf(
            PAKET to "com.fremd", NAME to "Fremd", BEFUND to ids.joinToString(","),
            TEXT to Trackerscan.beschreibung(ids), DETAIL to "Signaturen ${ids.joinToString()}",
        )
        add(ereignis(Ereignisart.TRACKER_NEU, Waechter.TRACKER_SCAN, tracker))
    }

    /**
     * F-Eingriffswerkzeuge (1.1.0): jeder Befund mit einem Beleg, wie die Erkennung ihn schreibt (Paketname,
     * Manifest-Eintrag, Zip-Eintrag, Systemeigenschaft) – an einer App bzw. am Systembau.
     */
    private fun eingriffe(): List<Ereignis> {
        val e = Eingriffserkennung
        val belege = listOf("com.topjohnwu.magisk", "org.lsposed.manager").flatMap { e.ausPaket(it).toList() } +
            e.ausMetadaten(listOf("xposedmodule")).toList() +
            listOf(
                "META-INF/xposed/java_init.list", "assets/xposed_init", "lib/arm64-v8a/libfrida-gadget.so",
                "assets/lspatch/config.json",
            ).mapNotNull(e::ausEintrag) + e.ausSystembau(Systembau("test-keys", "userdebug")).toList()
        return belege.map { (b, beleg) ->
            if (b.app) {
                val n = mapOf(PAKET to "com.fremd", NAME to "Fremd", BEFUND to b.text, DETAIL to "Beleg: $beleg")
                ereignis(Ereignisart.EINGRIFFSWERKZEUG, Waechter.EINGRIFFSWERKZEUGE, n)
            } else {
                val n = mapOf(BEFUND to b.text, DETAIL to "Beleg: $beleg")
                ereignis(Ereignisart.EINGRIFF_INDIZ, Waechter.EINGRIFFSWERKZEUGE, n)
            }
        }
    }

    /**
     * F-Kamera/Mikrofon bei Sperre (1.1.0): je Sensor jeder Bildschirm-, Anruf- und Stumm-Wert und jede Aufnahmequelle
     * (einzeln und zu zweit, „ · “ getrennt), wie `SensorWaechter` sie schreibt.
     */
    private fun sensoren(): List<Ereignis> = Sensor.entries.flatMap { s ->
        val art = if (s == Sensor.KAMERA) Ereignisart.KAMERA_BEI_SPERRE else Ereignisart.MIKROFON_BEI_SPERRE
        val quellen = Aufnahmequelle.entries.filter { it.sensor == s }
        val listen = quellen.map { listOf(it) } + listOf(quellen.take(2))
        var i = 0
        val werte = listOf(true, false, null)
        val faelle = listOf(WERT_AN, WERT_AUS).flatMap { b ->
            werte.flatMap { anruf -> werte.map { stumm -> Triple(b, anruf, stumm) } }
        }
        (faelle + listen.map { Triple(WERT_AUS, false, false) }).map { (b, anruf, stumm) ->
            val q = listen[i++ % listen.size]
            val n = mapOf(BILDSCHIRM to b, SEKUNDEN to "125", ANRUF to SensorWaechter.wert(anruf)) +
                (if (s == Sensor.MIKROFON) mapOf(STUMM to SensorWaechter.wert(stumm)) else emptyMap()) +
                mapOf(AUFNAHMEQUELLE to SensorWaechter.quellentext(q))
            ereignis(art, Waechter.SENSOR_BEI_SPERRE, n)
        }
    }

    /**
     * F-Bildschirmübertragung (1.1.0): jede Art des Ziels mit jedem Wert von gesperrt, Bildschirm, sicher und N5, wie
     * `UebertragungWaechter` sie schreibt (Bildschirmaufnahme ohne Name, Auflösung und sicher).
     */
    private fun uebertragungen(): List<Ereignis> {
        val werte = listOf(true, false, null)
        return Displayart.entries.flatMap { art ->
            werte.flatMap { g ->
                werte.flatMap { s ->
                    listOf(WERT_AN, WERT_AUS, null).flatMap { b ->
                        werte.map { n5 ->
                            val display = if (art == Displayart.AUFNAHME) {
                                emptyMap()
                            } else {
                                mapOf(NAME to "Living room TV", AUFLOESUNG to "1920 × 1080") +
                                    (SICHER to SensorWaechter.wert(s))
                            }
                            val n = mapOf(
                                ZIEL to "a1b2c3d4e5f6", DISPLAYART to art.text, GESPERRT to SensorWaechter.wert(g),
                                BILDSCHIRMAUFNAHME to SensorWaechter.wert(n5),
                            ) + display + (b?.let { mapOf(BILDSCHIRM to it) } ?: emptyMap())
                            ereignis(Ereignisart.BILDSCHIRM_UEBERTRAGUNG, Waechter.BILDSCHIRM_UEBERTRAGUNG, n)
                        }
                    }
                }
            }
        }
    }

    /**
     * F-WLAN-Wächter (1.1.0): jede unsichere Sicherheitsart mit jedem Wert von gesperrt, Richtlinie und Anmeldeseite
     * (Band und Standard reihum, mit und ohne Netzschlüssel), dazu Zwilling und Herabstufung mit jeder früheren und
     * jetzigen Sicherheitsart – wie `WlanWaechter` sie schreibt. Nie ein Netzname.
     */
    private fun wlan(): List<Ereignis> {
        val werte = listOf(true, false, null)
        val baender = Wlanband.entries.map { it.text } + listOf<String?>(null)
        val standards = Wlanstandard.entries.map { it.text } + listOf<String?>(null)
        val netz = Wlaneinordnung.schluessel("Heimnetz")
        var i = 0
        fun funk(): Map<String, String> {
            val b = baender[i % baender.size]
            val s = standards[i++ % standards.size]
            return listOfNotNull(b?.let { BAND to it }, s?.let { WLANSTANDARD to it }).toMap()
        }
        val unsicher = Wlansicherheit.entries.filter { it.meldbar }.flatMap { s ->
            werte.flatMap { g ->
                werte.flatMap { m ->
                    werte.map { a ->
                        val n = mapOf(
                            SICHERHEIT to s.text, GESPERRT to SensorWaechter.wert(g),
                            MINDESTSICHERHEIT to SensorWaechter.wert(m),
                        ) + funk() + (a?.let { mapOf(ANMELDESEITE to SensorWaechter.wert(it)) } ?: emptyMap()) +
                            (if (i % 2 == 0) mapOf(NETZ to netz) else emptyMap())
                        ereignis(Ereignisart.WLAN_UNSICHER, Waechter.WLAN_SICHERHEIT, n)
                    }
                }
            }
        }
        val zwilling = Wlansicherheit.entries.filter { it.meldbar }.flatMap { s ->
            Wlansicherheit.entries.filter { it.rang >= Wlansicherheit.PSK.rang }.flatMap { f ->
                werte.map { g ->
                    val n = mapOf(
                        BEFUND to Wlanbefund.ZWILLING.text, SICHERHEIT to s.text, FRUEHER to f.text,
                        GESPERRT to SensorWaechter.wert(g), MINDESTSICHERHEIT to SensorWaechter.wert(g),
                        ANMELDESEITE to SensorWaechter.wert(g), NETZ to netz,
                    ) + funk()
                    ereignis(Ereignisart.WLAN_ZWILLING, Waechter.WLAN_SICHERHEIT, n, Meldestufe.GEFAHR)
                }
            }
        }
        val herab = Wlansicherheit.entries.filter { !it.meldbar }.flatMap { s ->
            Wlansicherheit.entries.filter { s.schwaecherAls(it) || it == Wlansicherheit.UNBEKANNT }.map { f ->
                val n = mapOf(
                    BEFUND to Wlanbefund.HERABSTUFUNG.text, SICHERHEIT to s.text, FRUEHER to f.text,
                    GESPERRT to WERT_NEIN, MINDESTSICHERHEIT to WERT_NEIN, NETZ to netz,
                ) + funk()
                ereignis(Ereignisart.WLAN_ZWILLING, Waechter.WLAN_SICHERHEIT, n, Meldestufe.WARNUNG)
            }
        }
        // F-WLAN-Standortrecht (1.1.11): untergeschobenes gespeichertes WLAN – ohne Lage, Band, Richtlinie.
        val konfig = Wlansicherheit.entries.filter { it.meldbar }.flatMap { s ->
            Wlansicherheit.entries.filter { it.rang >= Wlansicherheit.PSK.rang }.map { f ->
                val n = mapOf(
                    BEFUND to Wlanbefund.KONFIGURATION.text, SICHERHEIT to s.text, FRUEHER to f.text, NETZ to netz,
                )
                ereignis(Ereignisart.WLAN_ZWILLING, Waechter.WLAN_SICHERHEIT, n, Meldestufe.GEFAHR)
            }
        }
        return unsicher + zwilling + herab + konfig
    }

    /**
     * F-Netzprotokoll-Auswertung (1.1.0): jeder Befund mit seinen Zählern, bei der DNS-Umgehung mit jedem Dienst – wie
     * `NetzauswertungWaechter` sie schreibt (Paket, Name, Etikett, Zähler, Dienst; nie Adresse, Port, Hostname).
     */
    private fun netz(): List<Ereignis> = Netzbefund.entries.flatMap { b ->
        val dienste = if (b.erkennung == Netzerkennung.DNS_UMGEHUNG) Dohdienst.entries else listOf(null)
        dienste.map { d ->
            val n = mapOf(PAKET to "com.fremd", NAME to "Fremd", BEFUND to b.text, "anzahl" to "7") +
                (if (b in MIT_BISHER) mapOf(BISHER to "3") else emptyMap()) +
                (if (b == Netzbefund.SPERRE_ANSTIEG) mapOf(MINUTEN to "65") else emptyMap()) +
                (d?.let { mapOf(DIENST to it.text) } ?: emptyMap())
            ereignis(b.erkennung.art, Waechter.NETZ_AUSWERTUNG, n, b.stufe)
        }
    }

    private val MIT_BISHER = setOf(Netzbefund.NEUE_ZIELE, Netzbefund.OHNE_NAMEN, Netzbefund.SPERRE_ANSTIEG)

    private val ROLLENMUSTER = Regex("""RoleManager\.ROLE_[A-Z]+ to "([^"]+)"""")

    /** `bruch(n, "…")`, `Abbruch(n, "…")`, `Unpruefbar("…")` der Kettenprüfung. */
    private val KETTE = Regex("""(?:bruch\([^,]+,|Abbruch\([^,]+,|Unpruefbar\()\s*"((?:[^"\\]|\\.)*)"""")
}

/**
 * **H-2 (Emulator-Nachtest 6, 24.10.2026): Zustandszeilen der Automaten und der Laufzeit.** Die Automaten
 * (`kern/automatik`) werden **getrieben** – jede Zeile (`Automatikbefehl.Zeile`) mit jedem Grund, die Anlässe der
 * Automatik-Neustarts (in der Boot-Spur „von Vigil veranlasst (…)“) und die Ereignistexte; dazu die wörtlichen
 * Zeilen des `AutomatikAusfuehrer` (`:laufzeit`, Funk-Auto-Aus, Termine, Laufzeitwirkung) und die Zeilen-Literale
 * der übrigen Laufzeit- und App-Erzeuger (Quelltext). `Erzeugerproben.zustaende()` nimmt alle Texte auf.
 */
internal object Laufzeitproben {
    private const val T = Beispiele.JETZT
    private const val MINUTE = 60_000L
    private const val STUNDE = 60 * MINUTE
    private const val BOOT = 7L
    private val WERTE = Einstellwerte(simNotschalter = true, offlineSchwellen = setOf(15, 30), inaktivitaetMinuten = 30)

    @Suppress("LongParameterList") // eine Lage, alles Werte mit Vorgabe
    private fun lage(
        stand: Netzstand? = Netzstand(boot = BOOT),
        sim: Map<Int, Simzustand>? = mapOf(0 to Simzustand.FEHLT, 1 to Simzustand.FEHLT),
        gesperrt: Boolean? = true,
        afu: Boolean = true,
        anruf: Boolean? = false,
        laufMs: Long = 10 * STUNDE,
        online: Boolean? = true,
        soll: Set<KatalogId> = emptySet(),
        besitz: Map<String, Set<String>> = emptyMap(),
        netzweg: Netzweglage = Netzweglage(true, false, true),
        termine: Map<Alarmart, Termin> = emptyMap(),
    ) = Automatiklage(
        soll, gesperrt, afu, anruf, laufMs, T, BOOT, WERTE, besitz, termine, naechsterTaeglich = T + STUNDE,
        netz = stand, sim = sim, online = online, netzweg = netzweg,
    )

    /** Alle Befehle der getriebenen Automaten. */
    fun befehle(): List<Automatikbefehl> = sim() + offline() + netzweg() + neustarts()

    private fun sim(): List<Automatikbefehl> = buildList {
        listOf(0, 1).forEach { slot ->
            val vorher = Netzstand(boot = BOOT, sim = mapOf(slot to Simzustand.BEREIT))
            val jetzt = mapOf(slot to Simzustand.FEHLT)
            // entsperrt entnommen; zweite Entnahme im selben Gerätestart; Auslösung.
            addAll(SimNotschalter.auf(Eingang.SimWechsel, lage(vorher, jetzt, gesperrt = false), vorher, false).second)
            val schon = vorher.copy(simAusgeloest = BOOT)
            addAll(SimNotschalter.auf(Eingang.SimWechsel, lage(schon, jetzt), schon, false).second)
            addAll(SimNotschalter.auf(Eingang.SimWechsel, lage(vorher, jetzt), vorher, false).second)
            // Fristende: Neustart dazwischen, entsperrt, SIM wieder da, unlesbar (ausgereizt), abgelaufen.
            val alarm = Eingang.Alarm(Alarmart.SIM_FRIST)
            val frist = Simfrist(slot, 10 * STUNDE - MINUTE, BOOT)
            listOf(
                lage(stand = null) to frist.copy(boot = BOOT - 1),
                lage(gesperrt = false) to frist,
                lage(sim = mapOf(slot to Simzustand.BEREIT)) to frist,
                lage(sim = mapOf(slot to Simzustand.UNBEKANNT)) to frist.copy(versuche = SimNotschalter.MAX_WARTEN),
                lage(sim = jetzt) to frist,
            ).forEach { (l, f) ->
                val s = Netzstand(boot = BOOT, sim = jetzt, simFrist = f)
                addAll(SimNotschalter.auf(alarm, l, s, false).second)
            }
        }
    }

    private fun offline(): List<Automatikbefehl> = listOf(1L, 30L, 125L).flatMap { minuten ->
        val s = Netzstand(boot = BOOT, offlineSeitLaufMs = 10 * STUNDE - minuten * MINUTE, offlineGefeuert = setOf(15))
        Offline.auf(lage(s), s).second
    } + Offline.auf(lage(online = false), Netzstand(boot = BOOT, offlineSeitLaufMs = 9 * STUNDE)).second

    private fun netzweg(): List<Automatikbefehl> {
        val wlan = setOf(Netzweg.WLAN_SCHALTER)
        val diebstahl = mapOf(Besitzer.DIEBSTAHL_SPERRE to Sperrautomaten.NETZWEG_RESTRIKTIONEN)
        val wege = listOf(
            Netzweglage.UNLESBAR,
            Netzweglage(true, false, null),
            Netzweglage(true, false, false),
            Netzweglage(true, null, true),
            Netzweglage(true, true, true),
            Netzweglage(null, false, true),
            Netzweglage(false, false, true),
        )
        val ohne = wege.flatMap { w -> Netzweg.auf(lage(soll = wlan, besitz = diebstahl, netzweg = w), Netzstand()) }
        // Netzverlust bei belegtem Mobilfunkweg: 5 min (nur WLAN-Sperre) und 60 min (auch Diebstahl-Sperre).
        val verlust = listOf(6L, 61L).flatMap { m ->
            val s = Netzstand(boot = BOOT, offlineSeitLaufMs = 10 * STUNDE - m * MINUTE)
            Netzweg.auf(lage(s, online = false, soll = wlan, besitz = diebstahl), s)
        }
        val ausgesetzt = mapOf(Besitzer.NETZWEG to setOf(Netzweg.WLAN_SCHALTER.wert))
        val zurueck = Netzweg.auf(lage(soll = wlan, besitz = ausgesetzt), Netzstand())
        return ohne + verlust + zurueck
    }

    private fun neustarts(): List<Automatikbefehl> = buildList {
        val inaktiv = setOf(Inaktivitaet.ID)
        val taeglich = setOf(TaeglicherNeustart.ID)
        val gruende = Neustartentscheidung.entries.map { it.grund }
        // Inaktivität: Alarm (Anruf, Neustart), Folgeversuche bis über die Grenze, ausgebliebene Neustarts.
        (0..Inaktivitaet.MAX_VERSUCHE).forEach { v ->
            val t = mapOf(Alarmart.INAKTIVITAET to Termin(Alarmart.INAKTIVITAET, 1, BOOT, v))
            val alarm = Eingang.Alarm(Alarmart.INAKTIVITAET)
            addAll(Inaktivitaet.auf(alarm, lage(soll = inaktiv, anruf = null, termine = t)))
            gruende.forEach { g ->
                val e = Eingang.NeustartAusgeblieben(Alarmart.INAKTIVITAET, g)
                addAll(Inaktivitaet.auf(e, lage(soll = inaktiv, termine = t)))
            }
        }
        addAll(Inaktivitaet.auf(Eingang.Alarm(Alarmart.INAKTIVITAET), lage(soll = inaktiv)))
        // Täglich: nicht gesperrt, BFU, Anruf, Neustart; verschoben bis ausgelassen; ausgebliebene Neustarts.
        listOf(0, TaeglicherNeustart.MAX_VERSCHIEBUNGEN).forEach { v ->
            val t = mapOf(Alarmart.TAEGLICHER_NEUSTART to Termin(Alarmart.TAEGLICHER_NEUSTART, T, BOOT, v))
            val alarm = Eingang.Alarm(Alarmart.TAEGLICHER_NEUSTART)
            listOf(
                lage(soll = taeglich, gesperrt = false, termine = t),
                lage(soll = taeglich, afu = false, termine = t),
                lage(soll = taeglich, anruf = true, termine = t),
                lage(soll = taeglich, termine = t),
            ).forEach { addAll(TaeglicherNeustart.auf(alarm, it)) }
            gruende.forEach { g ->
                val e = Eingang.NeustartAusgeblieben(Alarmart.TAEGLICHER_NEUSTART, g)
                addAll(TaeglicherNeustart.auf(e, lage(soll = taeglich, termine = t)))
            }
        }
    }

    /** Die Quelle einer Zeile wie im `AutomatikAusfuehrer` (Wächter gleichen Namens). */
    private fun quelle(a: Automat): String = Waechter.valueOf(a.name).titel

    /**
     * Die wörtlichen Zeilen des `AutomatikAusfuehrer` (`:laufzeit`; `quelltexte` sichert, dass jede Form dort steht):
     * Funk-Auto-Aus, Termin nicht planbar, Netzstand, Laufzeitwirkung mit jedem Abbruch-Grund des Laufzeitpfads.
     */
    fun ausfuehrer(): List<Waechterbefund> {
        val funk = Funk.entries.flatMap { f ->
            listOf(
                "${f.titel} nach 5 min ohne Verbindung automatisch abgeschaltet",
                "${f.titel} ließ sich nicht abschalten (unbekannt)",
                "${f.titel} nicht abgeschaltet: Anruf läuft (verschoben)",
            )
        }.map { Waechterbefund(Waechter.FUNK_AUS.titel, Befundart.ZUSTAND, it, T, 1) }
        val termine = Alarmart.entries.map { a ->
            val text = "Termin ${a.titel} nicht planbar: FEHLER X"
            Waechterbefund(quelle(Automat.TERMINE), Befundart.AUSFALL, text, T, 1)
        }
        val gruende = listOf(
            "TEILABBRUCH nicht wirksam: [no_config_wifi]", "ABGEBROCHEN Besitzliste nicht lesbar",
            "ABGEBROCHEN Soll nicht lesbar", "ABGEBROCHEN Besitzliste nicht schreibbar – nichts gesetzt",
            "ABGEBROCHEN Besitzliste nicht schreibbar – nichts ausgesetzt", "ABGEBROCHEN Protokoll nicht schreibbar",
            // J-3 (Feature-Test 2, 1.1.2): Rückfrage und frische PIN als Wort (vorher der Klassenname).
            "nicht ausgeführt – Rückfrage nötig", "nicht ausgeführt – frische PIN nötig",
        )
        val wirkung = gruende.map {
            Waechterbefund(Waechter.DIEBSTAHL_SPERRE.titel, Befundart.AUSFALL, "Laufzeitwirkung: $it", T, 1)
        }
        val stand = Waechterbefund(Waechter.OFFLINE.titel, Befundart.AUSFALL, "Netzstand nicht schreibbar", T, 1)
        return funk + termine + wirkung + stand
    }

    /** Jede Zeile der getriebenen Automaten, die Neustart-Anlässe in der Boot-Spur und die Zeilen des Ausführers. */
    fun zeilen(): List<Waechterbefund> {
        val b = befehle()
        val zeilen = b.filterIsInstance<Automatikbefehl.Zeile>()
            .map { Waechterbefund(quelle(it.automat), Befundart.ZUSTAND, it.text, T, 1) }
        val anlaesse = b.filterIsInstance<Automatikbefehl.Neustart>().map {
            Waechterbefund(Waechter.BOOT_SPUR.titel, Befundart.ZUSTAND, "Neustart (Startzähler 3 → 4): von Vigil " +
                "veranlasst (${it.anlass})", T, 1)
        }
        return (zeilen + anlaesse + ausfuehrer()).distinctBy { it.quelle to it.text }
    }

    /** Die Texte von [zeilen] (für `Erzeugerproben.zustaende()`). */
    fun texte(): List<String> = zeilen().map { it.text }.distinct()

    /** Die Ereignistexte der getriebenen Automaten (SIM, Offline). */
    fun ereignisse(): List<Ereignis> = befehle().mapNotNull { b ->
        when (b) {
            is Automatikbefehl.Ereignis -> Ereignis(b.art, T, 1, quelle(b.automat), b.nutzlast, b.stufe)
            is Automatikbefehl.Reaktion -> Ereignis(b.art, T, 1, quelle(b.automat), b.nutzlast, b.stufe)
            else -> null
        }
    }

    /**
     * Zeilen-Literale der übrigen Erzeuger in `:laufzeit`, `:app` und `:daten` (Quelltext): die Text-Argumente von
     * `befund(…)`, `zeile(…)`, `gesund(…)`, `ausfall(…)` und `Waechterbefund(…)` mit einem Wert je
     * Platzhalter; dazu die Ablehnungsgründe des Änderungspfads (`kern/aenderung`, `kern/frist` – sie stehen
     * hinter „Laufzeitwirkung: ABGEBROCHEN …“ und „Sperren über die Kachel gescheitert: …“) und [wortlaut].
     */
    fun quelltexte(): List<String> {
        val aufrufe = quellen("../laufzeit/src/main", "../app/src/main", "../daten/src/main").flatMap { f ->
            val q = f.readText()
            val konstanten = Quelltextaufrufe.konstanten(q)
            // `befund`/`zeile` nur in Erzeugern von Zustandszeilen (sonst Log- bzw. Protokollzeilen: bewusst deutsch).
            val namen = if ("Waechterbefund(" in q) AUFRUFE else AUFRUFE - setOf("befund", "zeile")
            namen.flatMap { name -> Quelltextaufrufe.argumente(q, name).flatten() }
                .flatMap { Quelltextaufrufe.texte(it, konstanten) }
        }
        val gruende = quellen("$KERN/aenderung", "$KERN/frist")
            .flatMap { f -> ABLEHNUNG.findAll(f.readText()).map { it.groupValues[1] }.toList() }
        return ((aufrufe + gruende).map(::mitWerten) + wortlaut().flatMap { it.third })
            .filter { it.any(Char::isLowerCase) && " " in it }.distinct()
    }

    /**
     * Zeilen, deren Text im Erzeuger aus Variablen zusammengesetzt wird (Datei, Literal wie im Quelltext, Beispiele):
     * Kachel, Kiosk, Nutzer, Richtlinien-Rückruf, Boot-Abgleich. Der Test prüft, dass jedes Literal noch so in seiner
     * Datei steht.
     */
    fun wortlaut(): List<Triple<String, String, List<String>>> = listOf(
        Triple(
            "../app/src/main/java/de/ble1st/vigil/Kacheldienst.kt", "\"Kiosk über die Kachel verweigert: \$grund\"",
            listOf("Prüfstelle verweigert – L5_NETZWEG", "Vigil ist nicht Device Owner: kein Kiosk")
                .map { "Kiosk über die Kachel verweigert: $it" },
        ),
        Triple(
            "../app/src/main/java/de/ble1st/vigil/Kacheldienst.kt", "\"Sperren über die Kachel gescheitert: \$grund\"",
            listOf(
                "Rücklesen bestätigt die Sperre nicht", "Rückfrage der Prüfstelle (nur in der App möglich)",
                "PIN nötig (nur in der App möglich)",
                "Prüfstellen-Selbsttest nicht bestanden: keine Verschärfung [usb_otg]",
                "Kacheln dürfen nur verschärfen: [usb_otg]", "Lage nicht lesbar (IOException)",
            ).map { "Sperren über die Kachel gescheitert: $it" },
        ),
        Triple(
            "../app/src/main/java/de/ble1st/vigil/Kioskbetrieb.kt",
            "\"Wachhund: \${Wachhund.SCHWELLE} Prozessstarts in 60 s\"",
            listOf(
                "Wachhund: 3 Prozessstarts in 60 s", "Wachhund: 3 Prozessstarts in 60 s bei aktivem Kiosk",
                "Wachhund: 3 Prozessstarts in 60 s bei ausgeschaltetem Kiosk – nur zur Information, nichts ausgelöst",
                "Kiosk nach Absturzschleife gelöst: Wachhund: 3 Prozessstarts in 60 s, 2. Auslösung im Boot",
                "Absturzschleife erkannt, aber Kiosk-Zustand nicht lesbar",
            ),
        ),
        // U-B1 (Feature-Test 8, 1.1.8): dieselben Zeilen für die Startschleife der Kiosk-Fläche (Art als Wert).
        Triple(
            "../app/src/main/java/de/ble1st/vigil/Kioskbetrieb.kt",
            "\"Kiosk nach \$art gelöst: \${ergebnis.grund}\"",
            listOf(
                "Kiosk nach Startschleife gelöst: Kiosk-Bildschirm: Startgrenze 10 in 10 s erreicht",
                "Startschleife erkannt, aber Kiosk-Zustand nicht lesbar",
                "Startschleife erkannt, Kiosk war schon aus",
                "Absturzschleife erkannt, Kiosk war schon aus",
            ),
        ),
        Triple(
            "../app/src/main/java/de/ble1st/vigil/Nutzerbetrieb.kt", "\"\$it Nutzer auf dem Gerät\"",
            listOf("2 Nutzer auf dem Gerät", "Nutzeranzahl nicht lesbar")
                .map { "Vigil hat den Leihnutzer angelegt ($it)." } +
                listOf("1 Nutzer auf dem Gerät", "Nutzeranzahl nicht lesbar").map { n ->
                    "Ein weiterer Nutzer oder ein Profil wurde angelegt ($n). Vigil sieht Apps und Konten dort nicht."
                },
        ),
        Triple(
            "../laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/takt/Richtlinienrueckruf.kt",
            "\"Android meldet: \$was\"",
            listOf(
                "aufgehoben", "von einer anderen Stelle überstimmt", "abgelehnt: Speichergrenze erreicht",
                "geändert (Grund 7)",
            ).map { "Android meldet: Richtlinie auto_time $it" },
        ),
        Triple(
            "../laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/boot/Bootabgleich.kt", "zeile(\"\${a.name}: \$it\")",
            listOf("Vor-Neustart-Sicherheitsprotokoll: keine – Sicherheitsprotokoll aus (nicht im Soll)"),
        ),
    )

    private val AUFRUFE = listOf("befund", "zeile", "gesund", "ausfall", "Waechterbefund")

    /** Ablehnungsgründe des Änderungspfads: `Ergebnis.Verweigert("…"`, `verweigert("…"` usw. */
    private val ABLEHNUNG =
        Regex("""\b(?:Verweigert|Abgebrochen|verweigert|abgebrochen)\(\s*"((?:[^"\\]|\\.|\$\{[^}]*\})*)"""")
}

/** Ein Wochenbericht mit [hinweise], [zustaende] und [ausfaelle] (Werte wie in Nachtest 5). */
private fun berichtszeilen(
    hinweise: List<Hinweisgruppe>,
    zustaende: List<Waechterbefund>,
    ausfaelle: List<Waechterbefund>,
    k: (String) -> String,
    wirkungen: Map<String, Long> = emptyMap(),
): List<Pair<String, String>> {
    val b = de.ble1st.vigil.kern.bericht.Wochenbericht(
        vonWandMs = 0, bisWandMs = 7 * 86_400_000L, zeilen = 181, jeTyp = mapOf("EREIGNIS" to 75), jeArt = emptyMap(),
        jeStufe = emptyMap(), unlesbar = 0, zusammengefasst = 0, hinweise = hinweise, exportAlterTage = 1,
        ausfaelle = ausfaelle, zustaende = zustaende, kette = de.ble1st.vigil.kern.protokoll.Kettenbefund.Intakt(181),
        gezaehlt = emptyMap(), exportZeile = null, entprellt = emptyMap(), artTitel = emptyMap(),
        ausfaelleWoche = ausfaelle.size, sicherheit = 0, aenderungen = 0, kioskEin = 0, kioskAus = 0, stufe = "Festung",
        kioskAktiv = false, wirkungen = wirkungen,
    )
    val f = Berichtsformen.aus(b, vonHand = false)
    return f.abschnitte.flatMap { a -> a.zeilen.map { it to Berichttexte.zeile(it, a.titel, k) } }
}

/** H-1: kein deutscher Nutzlast-Wert in englischer Detailanzeige (Meldungsdetail und Benachrichtigung). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class NachtestSechsNutzlastTest {
    @Test
    fun `H-1 die gemeldeten Werte - Frist und Richtung englisch, deutsch unveraendert`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val p = Nutzlastproben.alle()
        fun erste(art: Ereignisart, feld: String, wert: String) = p.first { it.art == art && it.nutzlast[feld] == wert }
        val sim = erste(Ereignisart.SIM_ENTNOMMEN_GESPERRT, FRIST, OFFEN)
        val zeilen = Detailfelder.zeilen(sim, en, ::englisch)
        assertTrue(zeilen.toString(), "Time window: open" in zeilen)
        val ab = erste(Ereignisart.SIM_ENTNOMMEN_GESPERRT, FRIST, ABGELAUFEN)
        assertTrue("Time window: expired" in Detailfelder.zeilen(ab, en, ::englisch))
        val hinzu = erste(Ereignisart.KONTO_GEAENDERT, RICHTUNG, KontenWaechter.HINZU)
        assertTrue("Direction: added" in Detailfelder.zeilen(hinzu, en, ::englisch))
        val weg = erste(Ereignisart.KONTO_GEAENDERT, RICHTUNG, KontenWaechter.WEG)
        assertTrue("Direction: removed" in Detailfelder.zeilen(weg, en, ::englisch))
        // Deutsch wörtlich der gespeicherte Wert.
        assertTrue("Frist: offen" in Detailfelder.zeilen(sim, de) { it })
        assertTrue("Richtung: hinzu" in Detailfelder.zeilen(hinzu, de) { it })
    }

    @Test
    fun `H-1 Klasse - jeder Nutzlast-Wert jeder Ereignisart englisch in Meldungsdetail und Benachrichtigung`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val proben = Erzeugerproben.alle()
        assertTrue("${proben.size}", proben.size > 150)
        // Jede Art mit mindestens einer Probe (ohne die nur gezählten Zustandswechsel ohne Nutzlast).
        val ohne = Ereignisart.entries.filter { art -> proben.none { it.art == art } }
        assertTrue("Arten ohne Probe: $ohne", ohne.isEmpty())
        val paare = proben.flatMap { e ->
            val seite = Detailfelder.zeilen(e, en, ::englisch)
            val detail = Benachrichtigungstexte.meldung(en, e).detail
            assertEquals("$e", Meldetexte.fuer(e), Benachrichtigungstexte.meldung(de, e))
            (seite + listOfNotNull(detail)).map { "${e.art} ${e.nutzlast}" to it }
        }
        pruefeAlle(paare)
    }

    @Test
    fun `H-1 Klasse - jedes beschriftete Nutzlast-Feld ist roh, frei oder hat alle Werte der Erzeuger in den Proben`() {
        val felder = Detailfelder.FELDER.keys
        val aufgezaehlt = AUFGEZAEHLT.keys
        assertEquals("Felder ohne Einordnung", felder, ROH + FREI + aufgezaehlt)
        val proben = Erzeugerproben.alle()
        AUFGEZAEHLT.forEach { (feld, werte) ->
            werte.forEach { w -> assertTrue("$feld = $w ohne Probe", proben.any { it.nutzlast[feld] == w }) }
        }
        // Freie Felder: jeder Wert der Proben ist übersetzt; die Kettenbefunde vollständig aus dem Quelltext.
        assertTrue(Nutzlastproben.kettenbefunde().size >= 12)
        assertEquals(5, Nutzlastproben.rollen().size)
    }

    @Test
    fun `Beobachtung Nachtest 6 - Detail der Mitteilungen mit Doppelpunkt nach Package`() {
        val en = ressourcen(Locale.ENGLISH)
        val paket = "Paket de.ble1st.vigil.testapp"
        assertEquals("Package: de.ble1st.vigil.testapp", Benachrichtigungstexte.text(en, paket))
        assertEquals(paket, Benachrichtigungstexte.text(ressourcen(Locale.GERMAN), paket))
    }

    private companion object {
        /** Rohkennungen und Zahlen: bleiben stehen (Paket, Prüfwert, Tag, Einstellung, Katalog-IDs, ms, Zähler). */
        val ROH = setOf(
            PAKET, SHA256, TAG, KENNUNG, SPRUNG_MS, IDS, "anzahl", MINUTEN, SLOT, SEKUNDEN, ZIEL, AUFLOESUNG, NETZ,
            // F-Netzprotokoll-Auswertung (1.1.0): Vergleichswert (Zahl).
            BISHER,
        )

        /** Freie Kern-Texte bzw. Namen: über die Erzeuger-Proben geprüft. */
        val FREI = setOf(TEXT, BEFUND, DETAIL, NAME, "reparatur", AUFNAHMEQUELLE)

        /** Feste Werte der Erzeuger (Konstanten) je Feld. */
        val AUFGEZAEHLT = mapOf(
            RICHTUNG to
                listOf(KontenWaechter.HINZU, KontenWaechter.WEG, BluetoothWaechter.HINZU, BluetoothWaechter.WEG),
            FRIST to listOf(OFFEN, ABGELAUFEN),
            SCHRITT to listOf(Leihnutzerstart.ANGELEGT, Leihnutzerstart.GESTARTET),
            AdbWaechter.PHASE to listOf(AdbWaechter.HINWEIS, AdbWaechter.GEFAHR),
            HERKUNFT to listOf(Sicherheitslogwaechter.LAUFEND, Sicherheitslogwaechter.VOR_NEUSTART),
            ROLLE to Nutzlastproben.rollen(),
            "anlass" to listOf("Neustart"),
            // F-Kamera/Mikrofon bei Sperre (1.1.0)
            BILDSCHIRM to listOf(WERT_AN, WERT_AUS),
            ANRUF to listOf(WERT_JA, WERT_NEIN, WERT_UNBEKANNT),
            STUMM to listOf(WERT_JA, WERT_NEIN, WERT_UNBEKANNT),
            // F-Bildschirmübertragung (1.1.0)
            DISPLAYART to Displayart.entries.map { it.text },
            SICHER to listOf(WERT_JA, WERT_NEIN, WERT_UNBEKANNT),
            GESPERRT to listOf(WERT_JA, WERT_NEIN, WERT_UNBEKANNT),
            BILDSCHIRMAUFNAHME to listOf(WERT_JA, WERT_NEIN, WERT_UNBEKANNT),
            // F-WLAN-Wächter (1.1.0)
            SICHERHEIT to Wlansicherheit.entries.map { it.text },
            FRUEHER to Wlansicherheit.entries.filter { it.rang >= Wlansicherheit.PSK.rang }.map { it.text },
            BAND to Wlanband.entries.map { it.text },
            WLANSTANDARD to Wlanstandard.entries.map { it.text },
            ANMELDESEITE to listOf(WERT_JA, WERT_NEIN, WERT_UNBEKANNT),
            MINDESTSICHERHEIT to listOf(WERT_JA, WERT_NEIN, WERT_UNBEKANNT),
            // F-Netzprotokoll-Auswertung (1.1.0)
            DIENST to Dohdienst.entries.map { it.text },
        )
    }
}

/** H-2: Zustandszeilen der Automaten und der Laufzeit englisch – im Wochenbericht und im Wächter-Detail. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class NachtestSechsLaufzeitTest {
    @Test
    fun `H-2 die gemeldeten Zeilen - Offline und SIM-Notschalter englisch`() {
        assertEquals(
            "Offline watchdog (state): Back online after 30 min without network (4×)",
            Berichttexte.zeile("Offline-Wächter (Zustand): Wieder online nach 30 min ohne Netz (4×)", ::englisch),
        )
        assertEquals(
            "SIM emergency switch (state): SIM removed from slot 1 again – already triggered in this device " +
                "start (3×)",
            Berichttexte.zeile(
                "SIM-Notschalter (Zustand): SIM aus Slot 1 erneut entnommen – in diesem Gerätestart schon " +
                    "ausgelöst (3×)",
                ::englisch,
            ),
        )
        assertEquals(
            "SIM emergency switch (state): SIM emergency switch: reaction cancelled – device unlocked within " +
                "the grace period (the event stays)",
            Berichttexte.zeile(
                "SIM-Notschalter (Zustand): SIM-Notschalter: Reaktion abgebrochen – Gerät in der Frist " +
                    "entsperrt (das Ereignis bleibt)",
                ::englisch,
            ),
        )
    }

    @Test
    fun `H-2 Klasse - jede Zeile jedes Automaten mit jedem Grund im Wochenbericht englisch, deutsch woertlich`() {
        val z = Laufzeitproben.zeilen()
        assertTrue("${z.size}", z.size > 60)
        val hinweise = z.map { Hinweisgruppe("${it.quelle} (Zustand)", it.text, 2) }
        val zustaende = z.filter { it.art == Befundart.ZUSTAND }
        val ausfaelle = z.filter { it.art == Befundart.AUSFALL }
        pruefeAlle(berichtszeilen(hinweise, zustaende, ausfaelle, ::englisch) + z.map { it.text to englisch(it.text) })
        berichtszeilen(hinweise, zustaende, ausfaelle, { it }).forEach { (o, a) -> assertEquals(o, a) }
        // Die Ereignistexte der Automaten (SIM, Offline) in der Benachrichtigung.
        val en = ressourcen(Locale.ENGLISH)
        pruefeAlle(
            Laufzeitproben.ereignisse().flatMap { e ->
                Benachrichtigungstexte.meldung(en, e).let { listOf(it.text, it.titel) }.map { "$e" to it }
            },
        )
    }

    @Test
    fun `H-2 Klasse - jede Zeile im Quelltext der Automaten hat eine getriebene Probe`() {
        val texte = Laufzeitproben.befehle().flatMap { b ->
            when (b) {
                is Automatikbefehl.Zeile -> listOf(b.text)
                is Automatikbefehl.Neustart -> listOf(b.anlass)
                is Automatikbefehl.Ereignis -> b.nutzlast.values.toList()
                is Automatikbefehl.Reaktion -> b.nutzlast.values.toList()
                else -> emptyList()
            }
        }.distinct()
        val dateien = quellen("../kern/src/main/kotlin/de/ble1st/vigil/kern/automatik")
        var literale = 0
        val fehlt = dateien.flatMap { f ->
            val q = f.readText()
            val k = Quelltextaufrufe.konstanten(q)
            val zeilen = Quelltextaufrufe.argumente(q, "Automatikbefehl\\.Zeile").mapNotNull { it.getOrNull(1) } +
                Quelltextaufrufe.argumente(q, "Automatikbefehl\\.Neustart").mapNotNull { it.getOrNull(1) } +
                ZEILENTEXT.findAll(q).map { it.groupValues[1] }.toList()
            zeilen.flatMap { Quelltextaufrufe.texte(it, k) }.filter { " " in it }.also { literale += it.size }
                .filter { lit -> texte.none { alsMuster(lit).matches(it) } }.map { "${f.name}: $it" }
        }
        assertTrue("$literale Literale", literale >= 15)
        assertTrue("Zeilen ohne getriebene Probe:\n" + fehlt.joinToString("\n"), fehlt.isEmpty())
        // Jeder Grund eines ausgebliebenen Neustarts steht in einer Zeile.
        Neustartentscheidung.entries.forEach { n -> assertTrue(n.name, texte.any { n.grund in it }) }
    }

    @Test
    fun `H-2 Klasse - Zeilen des AutomatikAusfuehrer und der Laufzeit- und App-Erzeuger englisch`() {
        val ausfuehrer = File(
            "../laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/automatik/AutomatikAusfuehrer.kt",
        ).readText()
        // Die wörtlichen Proben stehen so im Ausführer (sonst wäre die Probe veraltet).
        listOf(
            "nach \${b.minuten} min ohne Verbindung automatisch abgeschaltet", "ließ sich nicht abschalten (",
            "nicht abgeschaltet: Anruf läuft (verschoben)",
            "\"Termin \${b.termin.art.titel} nicht planbar: \${ok(r)}\"",
            "\"Laufzeitwirkung: \${text(r)}\"", "\"TEILABBRUCH \${r.abbruch}\"", "\"ABGEBROCHEN \${r.grund}\"",
            "\"Netzstand nicht schreibbar\"", "\"FEHLER \${",
        ).forEach { assertTrue(it, it in ausfuehrer) }
        Laufzeitproben.wortlaut().forEach { (datei, literal, _) ->
            assertTrue("$literal fehlt in $datei", literal in File(datei).readText())
        }
        val q = Laufzeitproben.quelltexte()
        assertTrue("${q.size}", q.size > 60)
        val ohne = q.filter { englisch(it) == it }
        assertTrue("${ohne.size} ohne Übersetzung:\n" + ohne.joinToString("\n"), ohne.isEmpty())
        pruefeAlle(q.map { it to englisch(it) })
    }

    private companion object {
        /** `val text = "…"` in den Automaten (eine Zeile, deren Text erst danach an `Zeile` geht). */
        val ZEILENTEXT = Regex("""val text = ((?:"(?:[^"\\]|\\.)*"\s*\+?\s*)+)""")
    }
}

/** H-3: Laufzeitwirkungen im Wochenbericht mit Anzeigenamen statt Roh-ID, englisch und deutsch. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class NachtestSechsWirkungTest {
    private val schluessel = Besitzer.ALLE.flatMap { listOf("$it ${Besitzer.SETZEN}", "$it ${Besitzer.ZURUECKNEHMEN}") }

    @Test
    fun `H-3 die gemeldeten Zeilen - Diebstahl-Sperre und Kiosk mit Namen, englisch und deutsch`() {
        val w = mapOf("diebstahl_sperre setzen" to 2L, "diebstahl_sperre zurücknehmen" to 1L, "kiosk setzen" to 1L)
        val en = berichtszeilen(emptyList(), emptyList(), emptyList(), ::englisch, w).map { it.second }
        assertTrue(en.toString(), "Runtime effect Theft lock set: 2" in en)
        assertTrue(en.toString(), "Runtime effect Theft lock withdrawn: 1" in en)
        assertTrue(en.toString(), "Runtime effect Kiosk restrictions set: 1" in en)
        val de = berichtszeilen(emptyList(), emptyList(), emptyList(), { it }, w).map { it.second }
        assertTrue(de.toString(), "Laufzeitwirkung Diebstahl-Sperre gesetzt: 2" in de)
        assertTrue(de.toString(), "Laufzeitwirkung Kiosk-Sperren gesetzt: 1" in de)
        // Gespeicherte Berichte bis 1.0.9 (Altform mit Zählschlüssel) – in beiden Sprachen mit Namen.
        val alt = "Laufzeitwirkung diebstahl_sperre setzen: 12"
        assertEquals("Runtime effect Theft lock set: 12", Berichttexte.zeile(alt, Berichtsformen.GEZAEHLT, ::englisch))
        val deutsch = Berichttexte.zeile(alt, Berichtsformen.GEZAEHLT) { it }
        assertEquals("Laufzeitwirkung Diebstahl-Sperre gesetzt: 12", deutsch)
    }

    @Test
    fun `H-3 Klasse - jeder Besitzer und jede Richtung mit Namen, Neu- und Altform, keine Roh-ID`() {
        assertEquals(8, schluessel.size)
        val namen = schluessel.map(Besitzer::wirkung)
        assertEquals(namen.toString(), 8, namen.toSet().size)
        namen.forEach { assertTrue(it, "_" !in it && Besitzer.SETZEN !in it) }
        val w = schluessel.associateWith { 3L }
        val neu = berichtszeilen(emptyList(), emptyList(), emptyList(), ::englisch, w)
        val alt = schluessel.map { "Laufzeitwirkung $it: 3" }
            .map { it to Berichttexte.zeile(it, Berichtsformen.GEZAEHLT, ::englisch) }
        pruefeAlle(neu + alt)
        // Unbekannter Schlüssel bleibt stehen (nie ein falscher Name).
        assertEquals("fremd setzen", Besitzer.wirkung("fremd setzen"))
        assertEquals("kiosk", Besitzer.wirkung("kiosk"))
    }
}
