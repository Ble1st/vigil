package de.ble1st.vigil.kern.ereignis

import de.ble1st.vigil.kern.auswertung.Netzbefund
import de.ble1st.vigil.kern.waechter.Appdetail
import de.ble1st.vigil.kern.waechter.Displayart
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.kern.waechter.Wlansicherheit

/**
 * Klartext einer Meldung (Plan §4.3, E-59; M3-Befund 8 „keine Rohkennungen“).
 *
 * @property titel kurze Überschrift (privat; die öffentliche Fassung sagt nur „Gefahr erkannt“/„Warnung“).
 * @property text was passiert ist – mit App-Namen, **ohne** Paketnamen, Komponenten oder Katalog-IDs.
 * @property wasTun was der Nutzer jetzt tun kann.
 * @property detail Rohkennungen (Paket, Komponente, Fingerabdruck, Katalog-IDs) – nur im Detail, `null` = keine.
 */
data class Meldetext(val titel: String, val text: String, val wasTun: String, val detail: String?) {
    /** Langtext der Benachrichtigung: Text, „Was tun“, Detail. */
    val lang: String get() = listOfNotNull(text, "Was tun: $wasTun", detail?.let { "Detail: $it" }).joinToString("\n")
}

/**
 * **Melder-Klartexte** je Ereignisart (rein, getestet in `MeldetexteTest`): Titel, Text, „was tun“, Detail. Die Arten
 * aus M5 (K-C) ohne Erzeuger (SIM, Offline) haben einen allgemeinen Text, bis ihr Automat kommt.
 */
object Meldetexte {
    @Suppress("CyclomaticComplexMethod", "LongMethod") // eine Zeile je Ereignisart
    fun fuer(e: Ereignis): Meldetext {
        val n = e.nutzlast
        val name = n[NAME] ?: "Eine App"
        val app = "„$name“"
        val detail = listOfNotNull(n[PAKET]?.let { "Paket $it" }, einzelheiten(e))
            .joinToString(TRENNER).ifEmpty { null }
        return when (e.art) {
            Ereignisart.BEDIENUNGSHILFE_NEU -> Meldetext(
                "Neue Bedienungshilfe aktiv",
                "$app kann jetzt den Bildschirm lesen und das Gerät bedienen.",
                "Warst du das nicht: Einstellungen → Bedienungshilfen öffnen, den Dienst ausschalten und die App " +
                    "prüfen.",
                detail,
            )
            Ereignisart.ZUGRIFF_NEU -> Meldetext(
                "Neuer Benachrichtigungszugriff",
                "$app kann jetzt alle Benachrichtigungen mitlesen – auch Einmal-Codes.",
                "Warst du das nicht: Einstellungen → Apps → Spezieller App-Zugriff → Benachrichtigungszugriff, " +
                    "Zugriff entziehen.",
                detail,
            )
            Ereignisart.GERAETEADMIN_NEU -> Meldetext(
                "Neuer Geräteadministrator",
                "$app ist jetzt Geräteadministrator und kann etwa das Gerät sperren.",
                "Warst du das nicht: Einstellungen → Sicherheit → Geräteadmin-Apps, die App deaktivieren und " +
                    "entfernen.",
                detail,
            )
            Ereignisart.AUTOFILL_NEU -> Meldetext(
                "Autofill-Dienst gewechselt",
                "$app trägt jetzt Formulare und Passwörter ein und sieht, was du dort eingibst.",
                "Warst du das nicht: Einstellungen → Passwörter und Autofill, den bisherigen Dienst wählen.",
                detail,
            )
            Ereignisart.OVERLAY_NEU -> Meldetext(
                "Neues Overlay-Recht",
                "$app darf jetzt über anderen Apps einblenden – so lassen sich Eingaben abfangen.",
                "Warst du das nicht: Einstellungen → Apps → Spezieller App-Zugriff → Über anderen Apps einblenden, " +
                    "Recht entziehen.",
                detail,
            )
            Ereignisart.APP_AUFFAELLIG -> Meldetext(
                "Auffällige App: $name",
                "$app ${n[BEFUND] ?: "ist auffällig"}.",
                "Kennst du die App nicht: in Vigil unter Apps prüfen und deinstallieren. Ist sie in Ordnung, dort " +
                    "als vertraut markieren (mit PIN). Eine Install-Erlaubnis entziehst du unter Einstellungen → " +
                    "Apps → Spezieller App-Zugriff → Unbekannte Apps installieren.",
                detail,
            )
            Ereignisart.ADB_AN -> Meldetext(
                "USB-Debugging ist an",
                "Über USB kann ein Computer das Gerät steuern, Apps installieren und Daten lesen.",
                "Brauchst du es nicht: Entwickleroptionen → USB-Debugging aus, oder in Vigil die ADB-Sperre setzen.",
                n["phase"]?.let { "Phase: $it" },
            )
            Ereignisart.NUTZER_CA_NEU -> Meldetext(
                "Neues Nutzer-Zertifikat",
                "Ein Zertifikat einer Zertifizierungsstelle wurde installiert ($name). Damit lässt sich " +
                    "verschlüsselter Verkehr mitlesen.",
                "Warst du das nicht: Einstellungen → Sicherheit → Verschlüsselung und Anmeldedaten → " +
                    "Nutzer-Zertifikate, entfernen. Sonst in Vigil als bekannt übernehmen (mit PIN).",
                n[SHA256]?.let { "SHA-256 $it" },
            )
            Ereignisart.SICHERHEITSPROTOKOLL -> Meldetext(
                "Sicherheitsprotokoll: ${n[TEXT] ?: "Auffälligkeit"}",
                "${n[TEXT] ?: "Ein auffälliger Eintrag"} (${n[HERKUNFT] ?: "laufend"}).",
                "Prüfe, ob du das warst; das Sicherheitsprotokoll in Vigil zeigt die Einzelheiten.",
                listOfNotNull(n[TAG], n[DETAIL]).joinToString(" · ").ifEmpty { null },
            )
            Ereignisart.STANDARD_APP_GEAENDERT -> Meldetext(
                "Standard-App geändert",
                "Neue Standard-App für ${n[ROLLE] ?: "eine Rolle"}: $app.",
                "Warst du das nicht: Einstellungen → Apps → Standard-Apps prüfen und zurückstellen.",
                n[PAKET]?.let { "Paket $it" },
            )
            Ereignisart.KENNUNG_GEAENDERT -> Meldetext(
                "Kennung geändert: ${n[NAME] ?: "Gerätekennung"}",
                "${n[TEXT] ?: "Eine Gerätekennung wurde geändert"}.",
                "Warst du das nicht: Einstellungen prüfen (Gerätename, Bluetooth, Privates DNS) und zurückstellen.",
                n[KENNUNG]?.let { "Einstellung $it" },
            )
            Ereignisart.KONTO_GEAENDERT -> kontotext(n)
            Ereignisart.DATENTRAEGER_EIN -> Meldetext(
                "Datenträger eingehängt",
                "${n[TEXT] ?: "Ein Wechseldatenträger wurde eingehängt"}.",
                "Kennst du ihn nicht: Datenträger entfernen und das Gerät prüfen; Daten darauf sind unverschlüsselt.",
                n[DETAIL],
            )
            Ereignisart.DATENTRAEGER_AUS -> Meldetext(
                "Datenträger entfernt",
                "${n[TEXT] ?: "Ein Wechseldatenträger wurde entfernt"}.",
                "Nichts zu tun, wenn du ihn entnommen hast.",
                n[DETAIL],
            )
            Ereignisart.UHR_VERSTELLT -> Meldetext(
                "Uhr verstellt",
                "${n[TEXT] ?: "Die Uhr wurde verstellt"}.",
                "Warst du das nicht: Datum und Uhrzeit auf automatisch stellen. Vigil rechnet die Export-Frische mit " +
                    "der höchsten je gesehenen Zeit.",
                n[SPRUNG_MS]?.let { "Sprung $it ms" },
            )
            Ereignisart.SOLL_ABWEICHUNG -> Meldetext(
                "Schutz weicht vom Soll ab",
                "Richtlinien waren nicht wie eingestellt – ${n["reparatur"] ?: "geprüft"}.",
                "Nichts zu tun, wenn repariert; sonst Vigil öffnen und den Schutz prüfen.",
                n[IDS]?.let { "Richtlinien $it" },
            )
            Ereignisart.USB_BEI_SPERRE -> Meldetext(
                "USB-Verbindung bei gesperrtem Gerät",
                "Ein Rechner oder ein unbekanntes Zubehör hat bei gesperrtem Gerät eine USB-Datenverbindung aufgebaut.",
                "Warst du das nicht: Kabel trennen und das Gerät nicht entsperren, solange Fremde dabei sind. Mit " +
                    "„Forensik-Schutz“ startet Vigil neu (Schlüssel aus dem Speicher).",
                n[DETAIL],
            )
            Ereignisart.PROTOKOLL_BRUCH -> Meldetext(
                "Protokollkette gebrochen",
                "Das Vigil-Protokoll wurde verändert oder beschädigt.",
                "Protokoll exportieren und aufbewahren; Vigil zeigt die Stelle im Protokoll.",
                n[BEFUND],
            )
            Ereignisart.FEHLVERSUCH -> Meldetext(
                "Fehlversuch an der Displaysperre",
                n[TEXT] ?: "Falsche Eingabe an der Displaysperre (${n[ANZAHL]} in Folge).",
                "Warst du das nicht: Gerät im Blick behalten; ab der Schwelle startet Vigil neu.",
                null,
            )
            Ereignisart.FEHLVERSUCHE_SCHWELLE -> Meldetext(
                "Fehlversuche an der Displaysperre",
                n[TEXT] ?: "${n[ANZAHL]} Fehlversuche in Folge an der Displaysperre.",
                "Warst du das nicht: Jemand versucht, das Gerät zu entsperren. Vigil startet es neu (Schlüssel aus " +
                    "dem Speicher, danach ist die volle Displaysperre nötig). Es werden keine Daten gelöscht.",
                null,
            )
            Ereignisart.DISPLAYSPERRE_SCHWAECHER -> Meldetext(
                "Displaysperre geschwächt",
                n[TEXT] ?: "Die Displaysperre wurde entfernt oder geschwächt.",
                "Warst du das nicht: Einstellungen → Sicherheit → Displaysperre wieder einrichten (PIN oder Passwort).",
                n[DETAIL],
            )
            Ereignisart.BIOMETRIE_NEU -> Meldetext(
                "Neue Biometrie",
                n[TEXT] ?: "Ein Fingerabdruck oder Gesicht wurde eingerichtet oder entfernt.",
                "Warst du das nicht: Einstellungen → Sicherheit → Fingerabdruck/Gesicht prüfen und fremde Einträge " +
                    "löschen – wer seinen Finger eingerichtet hat, kommt sonst jederzeit hinein.",
                null,
            )
            Ereignisart.ABGESICHERTER_START -> Meldetext(
                "Abgesicherter Start",
                n[TEXT] ?: "Das Gerät lief im abgesicherten Modus – dort ist Vigil außer Betrieb.",
                "Warst du das nicht: Gerät prüfen; die Richtlinie „Abgesicherten Modus sperren“ verhindert das.",
                null,
            )
            Ereignisart.UNERWARTETER_NEUSTART -> Meldetext(
                "Unerwarteter Neustart",
                n[TEXT] ?: "Das Gerät startete neu, ohne heruntergefahren zu werden.",
                "Gehäuft und nicht erklärbar: Gerät prüfen (Absturz, Akku oder erzwungener Neustart).",
                null,
            )
            Ereignisart.SIM_ENTNOMMEN_GESPERRT -> Meldetext(
                "SIM entnommen",
                n[TEXT] ?: "Bei gesperrtem Gerät wurde eine SIM-Karte entnommen.",
                "Warst du das nicht: Das Gerät ist vermutlich in fremder Hand. Vigil sperrt es nach 15 Sekunden " +
                    "(eingestellte Reaktion); entsperrst du vorher, entfällt die Reaktion. Es werden keine Daten " +
                    "gelöscht.",
                null,
            )
            Ereignisart.OFFLINE_SEIT -> Meldetext(
                "Gerät offline",
                n[TEXT] ?: "Das Gerät ist seit ${n[MINUTEN] ?: "?"} Minuten ohne Netz.",
                "Warst du das nicht (Flugmodus, SIM entnommen, Abschirmhülle): Das Gerät ist vermutlich in fremder " +
                    "Hand – Ortung und Fernzugriff sind ohne Netz nicht möglich.",
                null,
            )
            Ereignisart.NOTFALL_PIN -> Meldetext(
                "Notfall-PIN eingegeben",
                "Die Notfall-PIN wurde eingegeben – Vigil hat neu gestartet (keine Benachrichtigung).",
                "Nichts – das Gerät ist nach dem Neustart wieder im Zustand vor der ersten Entsperrung.",
                null,
            )
            // M5-D3-Befund 4: auch die nur gezählten Zustandswechsel haben einen echten Klartext (kein Enum-Name).
            Ereignisart.BILDSCHIRM_AUS -> zustandswechsel("Bildschirm aus", e)
            Ereignisart.ENTSPERRT -> zustandswechsel("Gerät entsperrt", e)
            Ereignisart.GESTARTET -> zustandswechsel("Gerät gestartet", e)
            Ereignisart.LEIHNUTZER -> leihnutzertext(n[SCHRITT])
            Ereignisart.INSTALLER_AUFFAELLIG -> Meldetext(
                "Installer-Herkunft: $name",
                "$app ${n[BEFUND] ?: "stammt aus einer unbekannten Quelle"}.",
                "Kennst du die Quelle nicht: in Vigil unter Wächter → Installer-Herkunft prüfen und die App " +
                    "deinstallieren. Ist sie in Ordnung, dort als bekannt bestätigen (mit PIN).",
                detail,
            )
            Ereignisart.BLUETOOTH_KOPPLUNG -> bluetoothtext(n)
            Ereignisart.TRACKER_NEU -> Meldetext(
                "Neue Tracker in $name",
                "$app enthält neue bekannte Tracker-Bibliotheken: ${n[TEXT] ?: "siehe Tracker-Scan"}.",
                "Vigil erkennt nur, dass die Bibliotheken im Code stecken, nicht ob sie aktiv sind. Brauchst du die " +
                    "App nicht, deinstalliere sie oder suche eine Alternative ohne Tracker.",
                detail,
            )
            Ereignisart.RUFUMLEITUNG_AN -> Meldetext(
                "Rufumleitung eingeschaltet",
                "${n[TEXT] ?: "Für eine SIM wurde eine Umleitung aller Anrufe eingeschaltet"}.",
                RUFUMLEITUNG_TUN,
                n[SLOT]?.let { "SIM-Slot $it" },
            )
            Ereignisart.RUFUMLEITUNG_AUS -> Meldetext(
                "Rufumleitung ausgeschaltet",
                "${n[TEXT] ?: "Die Rufumleitung einer SIM wurde ausgeschaltet"}.",
                "Nichts zu tun, wenn du die Umleitung selbst ausgeschaltet hast.",
                n[SLOT]?.let { "SIM-Slot $it" },
            )
            Ereignisart.EINGRIFFSWERKZEUG -> Meldetext(
                "Eingriffswerkzeug: $name",
                "$app ${n[BEFUND] ?: "ist ein Werkzeug für Eingriffe in das laufende System"}.",
                EINGRIFF_TUN,
                detail,
            )
            Ereignisart.EINGRIFF_INDIZ -> Meldetext(
                "Anzeichen für verändertes System",
                "${n[BEFUND] ?: "Der Systembau deutet auf ein verändertes System hin"}.",
                EINGRIFF_INDIZ_TUN,
                detail,
            )
            Ereignisart.KAMERA_BEI_SPERRE ->
                Meldetext("Kamera bei Sperre benutzt", sensortext(n, kamera = true), KAMERA_TUN, null)
            Ereignisart.MIKROFON_BEI_SPERRE ->
                Meldetext("Mikrofon bei Sperre benutzt", sensortext(n, kamera = false), MIKROFON_TUN, null)
            Ereignisart.BILDSCHIRM_UEBERTRAGUNG ->
                Meldetext("Bildschirmübertragung erkannt", uebertragungstext(n), UEBERTRAGUNG_TUN, null)
            Ereignisart.WLAN_UNSICHER -> Meldetext("Unsicheres WLAN verbunden", wlantext(n), WLAN_TUN, null)
            Ereignisart.WLAN_ZWILLING -> when (Wlanbefund.ausText(n[BEFUND])) {
                Wlanbefund.HERABSTUFUNG ->
                    Meldetext("WLAN-Sicherheit herabgestuft", zwillingstext(n), HERABSTUFUNG_TUN, null)
                // F-WLAN-Standortrecht (1.1.11): ein untergeschobenes gespeichertes WLAN – derselbe Titel.
                Wlanbefund.KONFIGURATION ->
                    Meldetext("Möglicher WLAN-Zwilling", zwillingstext(n), KONFIGURATION_TUN, null)
                else -> Meldetext("Möglicher WLAN-Zwilling", zwillingstext(n), ZWILLING_TUN, null)
            }
            Ereignisart.NETZ_NEUE_ZIELE ->
                Meldetext("Neue Netzziele einer App", netztext(n, app), NETZ_TUN_ZIELE, detail)
            Ereignisart.NETZ_BEI_SPERRE ->
                Meldetext("Netzverkehr bei gesperrtem Gerät", netztext(n, app), NETZ_TUN_SPERRE, detail)
            Ereignisart.NETZ_DNS_UMGEHUNG ->
                Meldetext("DNS am Systemresolver vorbei", netztext(n, app), NETZ_TUN_DNS, detail)
        }
    }

    /**
     * F-Netzprotokoll-Auswertung (1.1.0): „Was ist passiert“ aus der Nutzlast – ein Satz je Befund mit den Zählern in
     * Klammern (Zahl nach Doppelpunkt: keine Einzahl/Mehrzahl). **Nie** ein Hostname, eine Adresse oder ein Port – die
     * Domains zeigt nur die Seite Netzverkehr. Fehlende Werte stehen als „–“. Die Oberfläche baut dieselben Sätze aus
     * Ressourcen (`Meldetextlokal`).
     */
    @Suppress("CyclomaticComplexMethod") // ein Satz je Befund
    fun netztext(n: Map<String, String>, app: String): String {
        val anzahl = n[ANZAHL] ?: OHNE_WERT
        val bisher = n[BISHER] ?: OHNE_WERT
        val dienst = n[DIENST] ?: OHNE_WERT
        return when (Netzbefund.ausText(n[BEFUND])) {
            Netzbefund.NEUE_ZIELE -> "$app hat in 24 Stunden Domains angesprochen, die in ihrer Grundlinie nicht " +
                "vorkamen (neu: $anzahl, in der Grundlinie: $bisher)."
            Netzbefund.STILLE_APP -> "$app hatte in der Lernphase keinen Netzverkehr und nimmt jetzt Verbindung auf " +
                "(DNS-Anfragen und Verbindungen im Stapel: $anzahl)."
            Netzbefund.OHNE_NAMEN -> "$app baut heute auffällig viele Verbindungen ohne DNS-Namen zu " +
                "fest eingebauten Adressen auf (heute: $anzahl, sonst im Schnitt: $bisher am Tag)."
            Netzbefund.SPERRE_ANSTIEG -> "$app war bei gesperrtem Gerät deutlich aktiver als gewohnt " +
                "(DNS-Anfragen und Verbindungen in einer Sperrphase: $anzahl, in der Lernzeit höchstens: $bisher, " +
                "Sperrphase bisher ${n[MINUTEN] ?: OHNE_WERT} min)."
            Netzbefund.SPERRE_NEU -> "$app hat bei gesperrtem Gerät Domains angesprochen, die vorher nie vorkamen " +
                "(neu in 24 Stunden: $anzahl)."
            Netzbefund.DOT -> "$app nutzt eine eigene verschlüsselte DNS-Verbindung (DNS-over-TLS, $dienst, " +
                "im Stapel: $anzahl) – am Systemresolver und am Privaten DNS vorbei."
            Netzbefund.DOH_ADRESSE -> "$app verbindet sich ohne vorherige DNS-Anfrage direkt mit einem bekannten " +
                "DoH-Dienst ($dienst, im Stapel: $anzahl) – eigenes DNS über HTTPS am Systemresolver vorbei."
            Netzbefund.DOH_NAME -> "$app spricht einen bekannten DoH-Dienst an ($dienst, im Stapel: $anzahl) – " +
                "vermutlich eigenes DNS über HTTPS (etwa „Sicheres DNS“ im Browser) statt des Systemresolvers."
            null -> "$app hat ungewohnten Netzverkehr."
        }
    }

    /**
     * F-WLAN-Wächter (1.1.0): „Was ist passiert“ einer unsicheren Verbindung aus der Nutzlast – Hauptsatz je
     * Sicherheitsart, Lage beim Verbinden, dazu das Risiko, die Anmeldeseite und eine umgangene Richtlinie. Nie ein
     * Netzname (Android gibt ihn ohne Standortrecht nicht heraus, Vigil speichert ihn nie). Die Oberfläche baut
     * dieselben Sätze aus Ressourcen (`Meldetextlokal`).
     */
    fun wlantext(n: Map<String, String>): String {
        val s = Wlansicherheit.ausText(n[SICHERHEIT])
        val haupt = when (s) {
            Wlansicherheit.OFFEN -> "Das Gerät hat sich mit einem offenen WLAN ohne Verschlüsselung verbunden"
            Wlansicherheit.WEP -> "Das Gerät hat sich mit einem WLAN mit veralteter WEP-Verschlüsselung verbunden"
            Wlansicherheit.OWE -> "Das Gerät hat sich mit einem WLAN mit „Enhanced Open“ (OWE) verbunden"
            else -> "Das Gerät hat sich mit einem unsicheren WLAN verbunden"
        }
        val lage = wlanlage(n)
        val zusatz = listOfNotNull(
            when (s) {
                Wlansicherheit.OFFEN -> WLAN_RISIKO_OFFEN
                Wlansicherheit.WEP -> WLAN_RISIKO_WEP
                Wlansicherheit.OWE -> WLAN_RISIKO_OWE
                else -> null
            },
            WLAN_ANMELDESEITE.takeIf { n[ANMELDESEITE] == WERT_JA },
            WLAN_UMGANGEN.takeIf {
                n[MINDESTSICHERHEIT] == WERT_JA && (s == Wlansicherheit.OFFEN || s == Wlansicherheit.OWE)
            },
        )
        return (listOf(if (lage == null) "$haupt." else "$haupt – $lage.") + zusatz).joinToString(" ")
    }

    /**
     * F-WLAN-Wächter (1.1.0): „Was ist passiert“ eines Zwillings bzw. einer Herabstufung – zuvor gesehene und jetzige
     * Sicherheitsart, Lage, das Muster; dazu Anmeldeseite und umgangene Richtlinie wie [wlantext].
     */
    fun zwillingstext(n: Map<String, String>): String {
        val vorher = n[FRUEHER] ?: OHNE_WERT
        val jetzt = n[SICHERHEIT] ?: OHNE_WERT
        val befund = Wlanbefund.ausText(n[BEFUND])
        val haupt = when (befund) {
            Wlanbefund.HERABSTUFUNG ->
                "Ein bekanntes WLAN nutzt eine schwächere Sicherheit als zuvor (zuvor $vorher, jetzt $jetzt)"
            // F-WLAN-Standortrecht (1.1.11): keine Verbindung, nur ein neuer Eintrag in den gespeicherten WLANs.
            Wlanbefund.KONFIGURATION ->
                "Ein neu gespeichertes WLAN ohne Passwort trägt den Namen eines gesicherten Netzes (gesichert: " +
                    "$vorher, neu: $jetzt)"
            else ->
                "Das Gerät hat sich mit einem WLAN gleichen Namens wie ein bisher gesichertes Netz verbunden (zuvor " +
                    "$vorher, jetzt $jetzt)"
        }
        val lage = wlanlage(n)
        val zusatz = listOfNotNull(
            when (befund) {
                Wlanbefund.HERABSTUFUNG -> WLAN_MUSTER_HERAB
                Wlanbefund.KONFIGURATION -> WLAN_MUSTER_KONFIGURATION
                else -> WLAN_MUSTER_ZWILLING
            },
            WLAN_ANMELDESEITE.takeIf { n[ANMELDESEITE] == WERT_JA },
            WLAN_UMGANGEN.takeIf {
                val s = Wlansicherheit.ausText(n[SICHERHEIT])
                n[MINDESTSICHERHEIT] == WERT_JA && (s == Wlansicherheit.OFFEN || s == Wlansicherheit.OWE)
            },
        )
        return (listOf(if (lage == null) "$haupt." else "$haupt – $lage.") + zusatz).joinToString(" ")
    }

    /** F-WLAN-Wächter: die Lage beim Verbinden; `null` = unbekannt (schon vor Vigil verbunden). */
    private fun wlanlage(n: Map<String, String>): String? = when (n[GESPERRT]) {
        WERT_JA -> WLAN_GESPERRT
        WERT_NEIN -> UE_ENTSPERRT
        else -> null
    }

    /** F-WLAN-Wächter: Lage „gesperrt“ – ohne Zutun des Nutzers (Satzende nach „ – “). */
    const val WLAN_GESPERRT: String = "bei gesperrtem Gerät, also ohne dein Zutun"

    /** F-WLAN-Wächter: das Risiko je Sicherheitsart (eigener Satz). */
    const val WLAN_RISIKO_OFFEN: String = "Ohne Verschlüsselung kann jeder in der Nähe mitlesen, und wer das Netz " +
        "betreibt oder unter gleichem Namen vortäuscht („böser Zwilling“), kann Seiten fälschen."
    const val WLAN_RISIKO_WEP: String = "WEP lässt sich in Minuten knacken – wer in der Nähe ist, kann mitlesen."
    const val WLAN_RISIKO_OWE: String = "„Enhanced Open“ verschlüsselt, prüft aber nicht, wer das Netz betreibt – " +
        "auch ein vorgetäuschtes Netz sieht den Verkehr."

    /** F-WLAN-Wächter: Zusatz bei einer Anmeldeseite (Captive Portal). */
    const val WLAN_ANMELDESEITE: String =
        "Das Netz verlangt eine Anmeldeseite – dort keine Passwörter eingeben, die du anderswo nutzt."

    /** F-WLAN-Wächter: Zusatz, wenn „Nur gesicherte WLANs“ wirksam ist und doch offen/OWE verbunden (GEFAHR). */
    const val WLAN_UMGANGEN: String =
        "„Nur gesicherte WLANs“ ist eingeschaltet und wirksam – diese Verbindung hätte Android nicht zulassen dürfen."

    /** F-WLAN-Wächter: das Muster hinter `WLAN_ZWILLING`. */
    const val WLAN_MUSTER_ZWILLING: String =
        "Muster eines „bösen Zwillings“: jemand täuscht den bekannten Netznamen ohne Passwort vor."
    const val WLAN_MUSTER_HERAB: String =
        "Muster einer Herabstufung: jemand erzwingt die ältere, leichter angreifbare Verschlüsselung."

    /** F-WLAN-Standortrecht (1.1.11): das Muster hinter einem untergeschobenen gespeicherten WLAN. */
    const val WLAN_MUSTER_KONFIGURATION: String = "Muster eines „bösen Zwillings“: Android verbindet sich mit diesem " +
        "Eintrag von selbst, sobald ein Zugangspunkt den Namen ohne Passwort aussendet – auch bei gesperrtem Gerät."

    /**
     * F-Kamera/Mikrofon bei Sperre (1.1.0): „Was ist passiert“ aus der Nutzlast – Sensor (Art), Dauer, Bildschirm; dazu
     * die Zusätze „stummgeschaltet“ und „Anruf lief“. Die App nennt Android nicht. Die Oberfläche baut dieselben Sätze
     * aus Ressourcen (`Meldetextlokal`).
     */
    fun sensortext(n: Map<String, String>, kamera: Boolean): String {
        val aus = n[BILDSCHIRM] == WERT_AUS
        val d = n[SEKUNDEN]?.toLongOrNull()?.let(SensorWaechter::dauer)
        val wer = if (kamera) "die Kamera" else "das Mikrofon"
        val haupt = when {
            d == null -> "Eine App hat $wer bei gesperrtem Gerät benutzt."
            aus -> "Eine App hat $wer $d lang bei gesperrtem Gerät und ausgeschaltetem Bildschirm benutzt."
            kamera -> "Eine App hat $wer $d lang bei gesperrtem Gerät benutzt (Bildschirm an – etwa die Kamera am " +
                "Sperrbildschirm)."
            else -> "Eine App hat $wer $d lang bei gesperrtem Gerät benutzt (Bildschirm an – etwa der " +
                "Sprachassistent am Sperrbildschirm)."
        }
        val zusatz = listOfNotNull(
            SENSOR_STUMM.takeIf { !kamera && n[STUMM] == WERT_JA },
            SENSOR_ANRUF.takeIf { n[ANRUF] == WERT_JA },
        )
        return (listOf(haupt) + zusatz).joinToString(" ")
    }

    /** F-Kamera/Mikrofon bei Sperre: Zusatz bei stummgeschaltetem Mikrofon (eine Stufe milder gemeldet). */
    const val SENSOR_STUMM: String = "Das Mikrofon war stummgeschaltet – die App nahm nur Stille auf."

    /** F-Kamera/Mikrofon bei Sperre: Zusatz, wenn dabei ein Anruf lief (Kamera, oder Mikrofon neben der Kamera). */
    const val SENSOR_ANRUF: String = "Dabei lief ein Anruf."

    /**
     * F-Bildschirmübertragung (1.1.0): „Was ist passiert“ aus der Nutzlast – Art des Ziels mit Name (Fremdtext, nie
     * übersetzt) und Auflösung, Lage beim Erscheinen; dazu die Zusätze „keine sichere Ausgabe“ und „Bildschirmaufnahme
     * gesperrt“ (N5 hält den Inhalt dort schwarz). Die Oberfläche baut dieselben Sätze aus Ressourcen
     * (`Meldetextlokal`).
     */
    fun uebertragungstext(n: Map<String, String>): String {
        val art = Displayart.ausText(n[DISPLAYART])
        val haupt = uebertragungshaupt(art, n[NAME] ?: OHNE_WERT, n[AUFLOESUNG] ?: OHNE_WERT)
        val lage = uebertragungslage(n)
        val satz = if (lage == null) "$haupt." else "$haupt – $lage."
        val zusatz = listOfNotNull(
            UE_UNSICHER.takeIf { n[SICHER] == WERT_NEIN && art != Displayart.AUFNAHME },
            UE_N5.takeIf { n[BILDSCHIRMAUFNAHME] == WERT_JA && n[SICHER] != WERT_JA },
        )
        return (listOf(satz) + zusatz).joinToString(" ")
    }

    /** F-Bildschirmübertragung: der Hauptsatz je Art des Ziels (ohne Lage und Punkt). */
    private fun uebertragungshaupt(art: Displayart?, name: String, g: String): String = when (art) {
        Displayart.EXTERN -> "Ein externer Bildschirm „$name“ ($g) wurde verbunden"
        Displayart.UEBERTRAGUNG -> "Der Bildschirm wird an „$name“ übertragen ($g)"
        Displayart.VIRTUELL -> "Eine App hat ein öffentliches virtuelles Display „$name“ ($g) angelegt"
        Displayart.SIMULIERT ->
            "Ein simuliertes Display „$name“ ($g) ist aktiv (Entwickleroption „Sekundäre Displays simulieren“)"
        Displayart.AUFNAHME -> "Eine Bildschirmaufnahme lief, während Vigil zu sehen war"
        null -> "Ein neues Display „$name“ ist aktiv"
    }

    /** F-Bildschirmübertragung: die Lage beim Erscheinen; `null` = nicht lesbar. */
    private fun uebertragungslage(n: Map<String, String>): String? = when {
        n[GESPERRT] == WERT_JA && n[BILDSCHIRM] == WERT_AUS -> UE_GESPERRT_AUS
        n[GESPERRT] == WERT_JA -> UE_GESPERRT
        n[GESPERRT] == WERT_NEIN -> UE_ENTSPERRT
        else -> null
    }

    /** F-Bildschirmübertragung: Platzhalter für einen fehlenden Namen bzw. eine fehlende Auflösung. */
    const val OHNE_WERT: String = "–"

    /** F-Bildschirmübertragung: die Lage beim Erscheinen (Satzende nach „ – “). */
    const val UE_GESPERRT_AUS: String = "bei gesperrtem Gerät und ausgeschaltetem Bildschirm"
    const val UE_GESPERRT: String = "bei gesperrtem Gerät"
    const val UE_ENTSPERRT: String = "bei entsperrtem Gerät"

    /** F-Bildschirmübertragung: Zusatz bei einem Display ohne sichere Ausgabe (der Grund für GEFAHR bei Sperre). */
    const val UE_UNSICHER: String =
        "Das Display hat keine sichere Ausgabe (kein HDCP) – was es zeigt, lässt sich dort mitschneiden."

    /** F-Bildschirmübertragung: Zusatz, wenn „Bildschirmaufnahme sperren“ im Soll und wirksam ist (milder). */
    const val UE_N5: String = "Bildschirmaufnahme gesperrt – Inhalt bleibt auf unsicheren Displays schwarz."

    /**
     * **E-1 (Emulator-Nachtest 3, 24.10.2026): die Einzelheiten (`detail`) zum Anzeigen** – ohne den Teil „Paket …“,
     * wenn er das Paket aus `paket` wiederholt (App-Prüfung, Installer-Herkunft und Tracker-Scan schrieben es bis 1.0.6
     * zusätzlich ins Detail: „Paket p · Paket p · …“), und bei `APP_AUFFAELLIG` die Altform in Klartext
     * ([Appdetail.lesbar]). Gespeichert bleibt die Zeile wie sie ist (Protokoll, Hash-Kette). `null` = kein Detail.
     */
    fun einzelheiten(e: Ereignis): String? {
        val roh = e.nutzlast[DETAIL] ?: return null
        val d = if (e.art == Ereignisart.APP_AUFFAELLIG) Appdetail.lesbar(roh) else roh
        val paket = e.nutzlast[PAKET]?.let { "Paket $it" }
        return d.split(TRENNER).filterNot { it == paket }.joinToString(TRENNER).ifEmpty { null }
    }

    /** Die Nutzlast zum Anzeigen (Meldungsdetail, Benachrichtigung): `detail` wie [einzelheiten], sonst unverändert. */
    fun anzeigeNutzlast(e: Ereignis): Map<String, String> {
        val d = einzelheiten(e)
        return if (d == null) e.nutzlast - DETAIL else e.nutzlast + (DETAIL to d)
    }

    /** `BLUETOOTH_KOPPLUNG`: neu gekoppelt (Warnung) oder entkoppelt (Hinweis); nur die gekürzte Kennung. */
    private fun bluetoothtext(n: Map<String, String>): Meldetext {
        val detail = n[KENNUNG]?.let { "Kennung ‹$it›" }
        return if (n[RICHTUNG] == "hinzu") {
            Meldetext(
                "Neues Bluetooth-Gerät gekoppelt",
                n[TEXT] ?: "Ein neues Bluetooth-Gerät wurde mit diesem Gerät gekoppelt.",
                "Warst du das nicht: Einstellungen → Verbundene Geräte, das Gerät entkoppeln. Kennst du es, in " +
                    "Vigil unter Wächter → Bluetooth-Kopplung die Grundlinie übernehmen (mit PIN).",
                detail,
            )
        } else {
            Meldetext(
                "Bluetooth-Gerät entkoppelt",
                n[TEXT] ?: "Ein gekoppeltes Bluetooth-Gerät ist nicht mehr gekoppelt.",
                "Nichts zu tun, wenn du es entkoppelt hast.",
                detail,
            )
        }
    }

    /** Zustandswechsel (E-63, nur gezählt): Titel, Quelle als Text, nichts zu tun. */
    private fun zustandswechsel(titel: String, e: Ereignis): Meldetext =
        Meldetext(titel, "$titel (${e.quelle}) – nur gezählt, keine Meldung.", "Nichts zu tun.", null)

    /** `LEIHNUTZER` (Hinweis, nur Protokoll): angelegt bzw. gestartet – vom Eigentümer mit PIN. */
    private fun leihnutzertext(schritt: String?): Meldetext = Meldetext(
        if (schritt == "angelegt") "Leihnutzer angelegt" else "Leihnutzer gestartet",
        if (schritt == "angelegt") {
            "Vigil hat mit deiner PIN einen Leihnutzer angelegt. Android verwirft ihn samt Daten beim Abmelden."
        } else {
            "Vigil hat mit deiner PIN in den Leihnutzer gewechselt."
        },
        "Nichts – zurück über den Nutzerwechsel oder einen Neustart.",
        null,
    )

    /** `KONTO_GEAENDERT`: hinzu (Warnung) oder weg (Gefahr nur bei Google-Konto und FRP im Soll). */
    private fun kontotext(n: Map<String, String>): Meldetext = if (n[RICHTUNG] == "hinzu") {
        Meldetext(
            "Konto hinzugefügt",
            "Neues Konto auf dem Gerät: ${n[NAME] ?: "unbekannt"}.",
            "Warst du das nicht: Einstellungen → Passwörter und Konten, das Konto entfernen – ein fremdes " +
                "Google-Konto bindet den Werksreset-Schutz an Fremde.",
            n[DETAIL],
        )
    } else {
        Meldetext(
            "Konto entfernt",
            "Vom Gerät entfernt: ${n[NAME] ?: "ein Konto"}.",
            "Warst du das nicht: Konto wieder anmelden – hängt der Werksreset-Schutz daran, wirkt er sonst nicht.",
            n[DETAIL],
        )
    }

    private const val TRENNER = " · "

    /**
     * F-Eingriffswerkzeuge (1.1.0): ein Root-/Hooking-Werkzeug sieht in jede App und kann Vigils Schutz umgehen –
     * entfernen, im Zweifel neu aufsetzen; wer es bewusst nutzt, vertraut ihm in Vigil (mit PIN).
     */
    private const val EINGRIFF_TUN: String = "Kennst du die App nicht: deinstallieren (Einstellungen → Apps) und " +
        "das Gerät prüfen – ein Root- oder Hooking-Werkzeug kann in jede App sehen und Vigils Schutz umgehen; im " +
        "Zweifel Gerät zurücksetzen und den Bootloader sperren. Nutzt du das Werkzeug bewusst (Entwicklung, " +
        "Test): in Vigil unter Wächter → Eingriffswerkzeuge vertrauen (mit PIN)."

    /** F-Eingriffswerkzeuge (1.1.0): Anzeichen im Systembau – Hersteller-Firmware, Boot-Integrität. */
    private const val EINGRIFF_INDIZ_TUN: String = "Hast du kein eigenes System aufgespielt: Hersteller-Firmware " +
        "neu aufspielen lassen und in Vigil die Boot-Integrität prüfen. Ist es Absicht (eigenes System, " +
        "Testgerät): in Vigil unter Wächter → Eingriffswerkzeuge vertrauen (mit PIN)."

    /**
     * F-Rufumleitung (1.1.0): prüfen mit `*#21#` (unbedingte Umleitung, zeigt auch das Ziel), löschen mit `##21#`;
     * `##002#` löscht alle Umleitungen einschließlich der bedingten zur Mailbox (GSM/UMTS/LTE-Kurzwahlen).
     */
    private const val RUFUMLEITUNG_TUN: String = "Prüfe die Umleitung: *#21# wählen (zeigt, ob und wohin alle " +
        "Anrufe umgeleitet werden) oder Telefon-App → Einstellungen → Anrufweiterleitung. Hast du sie nicht selbst " +
        "eingerichtet: mit ##21# löschen (##002# löscht alle Umleitungen, auch die zur Mailbox) und deinen " +
        "Mobilfunkanbieter informieren – über eine fremde Umleitung lassen sich Anruf-Codes und die Mailbox abfangen."

    /**
     * F-Kamera/Mikrofon bei Sperre (1.1.0): die App zeigt nur Android (Datenschutz-Dashboard, grüner Punkt); sofort
     * sperren über die Schnelleinstellung; vorbeugen mit der Zugabe der Diebstahl-Sperre.
     */
    private const val KAMERA_TUN: String = "Warst du das nicht (etwa die Kamera am Sperrbildschirm): Android zeigt " +
        "die App im Datenschutz-Dashboard (Einstellungen → Sicherheit & Datenschutz → Datenschutz-Dashboard, je nach " +
        "Gerät unter „Datenschutz“). Einer unbekannten App das Kamerarecht entziehen oder sie deinstallieren; sofort " +
        "sperrt die Schnelleinstellung „Kamerazugriff“. Vorbeugen: in Vigil unter Automatik → Diebstahl-Sperre " +
        "„Kamera bei Sperre abschalten“ einschalten – dann kann bei gesperrtem Gerät keine App die Kamera öffnen."

    /** F-Kamera/Mikrofon bei Sperre (1.1.0): wie [KAMERA_TUN], Zugabe „Mikrofon bei Sperre stummschalten“. */
    private const val MIKROFON_TUN: String = "Warst du das nicht (etwa Diktiergerät, Schlaf-Tracker oder " +
        "Sprachassistent): Android zeigt die App im Datenschutz-Dashboard (Einstellungen → Sicherheit & " +
        "Datenschutz → Datenschutz-Dashboard, je nach Gerät unter „Datenschutz“). Einer unbekannten App das " +
        "Mikrofonrecht entziehen oder sie deinstallieren; sofort sperrt die Schnelleinstellung „Mikrofonzugriff“. " +
        "Vorbeugen: in Vigil unter Automatik → Diebstahl-Sperre „Mikrofon bei Sperre stummschalten“ einschalten – " +
        "dann nimmt bei gesperrtem Gerät jede App nur Stille auf (Anrufe ausgenommen)."

    /**
     * F-WLAN-Wächter (1.1.0): trennen und vergessen (sonst verbindet sich das Gerät wieder von selbst), im Netz
     * vorsichtig sein, ein VPN (neutral, Vigil hat keins); vorbeugen mit den beiden Richtlinien (Zusatz Unterwegs),
     * auch als Reaktion.
     */
    private const val WLAN_TUN: String = "Brauchst du das Netz nicht: in den WLAN-Einstellungen trennen und " +
        "„Entfernen“ wählen – sonst verbindet sich das Gerät wieder von selbst. Im offenen Netz nur Seiten mit " +
        "https öffnen und auf Anmeldeseiten keine Passwörter eingeben; unterwegs schützt ein VPN deines Vertrauens " +
        "den Verkehr (Vigil selbst hat kein VPN). Vorbeugen: in Vigil unter Schutz „Nur gesicherte WLANs“ (keine " +
        "offenen Netze mehr) und „Keine neuen WLANs“ (keine untergeschobenen Netze) einschalten – beide Zusatz " +
        "Unterwegs; unter Wächter → Reaktionen lassen sie sich auch als Reaktion „Richtlinie einschalten“ wählen."

    /** F-WLAN-Wächter (1.1.0): ein möglicher Zwilling – sofort trennen, nichts eingeben, vorbeugen. */
    private const val ZWILLING_TUN: String = "Sofort trennen: in den WLAN-Einstellungen das Netz trennen und, wenn " +
        "es dort ohne Passwort gespeichert ist, „Entfernen“ wählen. Keine Passwörter eingeben, bis du wieder im " +
        "echten Netz bist. Vorbeugen: in Vigil unter Schutz „Nur gesicherte WLANs“ und „Keine neuen WLANs“ einschalten."

    /**
     * F-WLAN-Standortrecht (1.1.11): ein untergeschobenes gespeichertes WLAN – den Eintrag ohne Passwort entfernen,
     * Herkunft prüfen, vorbeugen.
     */
    private const val KONFIGURATION_TUN: String = "In den WLAN-Einstellungen unter „Gespeicherte Netzwerke“ den " +
        "Eintrag ohne Passwort mit diesem Namen entfernen – das gesicherte Netz bleibt. Überlege, wer das Gerät " +
        "zuletzt in der Hand hatte und welche App WLANs vorschlagen darf. Vorbeugen: in Vigil unter Schutz „Keine " +
        "neuen WLANs“ und „Nur gesicherte WLANs“ einschalten."

    /** F-WLAN-Wächter (1.1.0): eine Herabstufung – Router prüfen, sonst trennen. */
    private const val HERABSTUFUNG_TUN: String = "Hast du am Router nichts geändert (etwa WPA3 abgeschaltet): das " +
        "Netz trennen und erst wieder verbinden, wenn es mit der gewohnten Sicherheit erscheint. Ist es dein Netz " +
        "und die Änderung gewollt: in Vigil unter Wächter → WLAN-Sicherheit vertrauen (mit PIN)."

    /**
     * F-Netzprotokoll-Auswertung (1.1.0): die Domains nur auf der Seite Netzverkehr ansehen, die App prüfen/pausieren,
     * gewolltes Verhalten mit PIN vertrauen.
     */
    private const val NETZ_TUN_ZIELE: String = "Die Domains der App zeigt nur Vigil unter Protokoll → Netzverkehr " +
        "(nie in Meldungen). Passen sie nicht zur App oder kennst du die App nicht: prüfen, pausieren oder " +
        "deinstallieren (Vigil → Apps). Ist das Verhalten in Ordnung (etwa nach einem Update): unter Wächter → " +
        "Netzprotokoll-Auswertung der App vertrauen (mit PIN)."

    /** F-Netzprotokoll-Auswertung (1.1.0): Verkehr ohne Zutun – Domains ansehen, App anhalten, Hintergrund kappen. */
    private const val NETZ_TUN_SPERRE: String = "Unter Protokoll → Netzverkehr siehst du, welche Domains die App " +
        "anspricht. Sendet eine App ohne Grund im Hintergrund: sie pausieren oder deinstallieren, im Pro-App-Menü " +
        "(Vigil → Apps) ihre Mobilfunkdaten sperren oder in den Android-Einstellungen ihre Hintergrunddaten " +
        "einschränken. Ist es gewollt (Messenger, Sicherung): unter Wächter → Netzprotokoll-Auswertung der App " +
        "vertrauen (mit PIN)."

    /** F-Netzprotokoll-Auswertung (1.1.0): eigenes DNS – Browser legitim, sonst App prüfen; Privates DNS. */
    private const val NETZ_TUN_DNS: String = "Eine App mit eigenem DNS umgeht das Private DNS und den DNS-Wächter " +
        "von Vigil. Browser mit „Sicherem DNS“ tun das bewusst – dann in den Browser-Einstellungen „Sicheres DNS“ " +
        "ausschalten oder unter Wächter → Netzprotokoll-Auswertung der App vertrauen (mit PIN). Kennst du die App " +
        "nicht: prüfen, pausieren oder deinstallieren (Vigil → Apps). " +
        "Privates DNS stellst du in Vigil unter Schutz ein."

    /**
     * F-Bildschirmübertragung (1.1.0): beenden (Schnelleinstellungen, Kabel), die Entwickleroption prüfen, eine
     * unbekannte App entfernen; vorbeugen mit N5 „Bildschirmaufnahme sperren“ (Zusatz Unterwegs), auch als Reaktion.
     */
    private const val UEBERTRAGUNG_TUN: String = "Warst du das nicht: die Übertragung in den Schnelleinstellungen " +
        "(„Bildschirm übertragen“) beenden bzw. das Kabel (HDMI/USB-C) ziehen. Ein simuliertes Display schaltest du " +
        "unter Einstellungen → System → Entwickleroptionen → „Sekundäre Displays simulieren“ aus – brauchst du die " +
        "Entwickleroptionen nicht, schalte sie ganz aus. Ein virtuelles Display gehört zu einer App: unbekannte Apps " +
        "prüfen und deinstallieren. Vorbeugen: in Vigil unter Schutz die Richtlinie „Bildschirmaufnahme sperren“ " +
        "(Zusatz Unterwegs) einschalten – dann bleibt der Inhalt auf Displays ohne sichere Ausgabe schwarz; unter " +
        "Wächter → Reaktionen lässt sie sich auch als Reaktion „Richtlinie einschalten“ wählen."
}
