# Datenschutzerklärung – Vigil

**Stand:** 27.10.2026 · Version 1.1.14 (optional, zweite Stufe: WLAN-Netznamen auch im Hintergrund prüfen – „Standort im Hintergrund“, nur vom Nutzer erteilt); davor 27.10.2026 · Version 1.1.12 (WLAN-Wächter: Ausschalten von „Netznamen prüfen“ löscht jeden Prüfwert der Netze im Wächter); davor 26.10.2026 · Version 1.1.11 (optional: Netznamen prüfen mit Standortrecht im WLAN-Wächter); davor 25.10.2026 · Version 1.1.0 (Wächter Rufumleitung, Eingriffswerkzeuge, Kamera/Mikrofon bei Sperre, Bildschirmübertragung, WLAN-Sicherheit, Netzprotokoll-Auswertung); davor 16.10.2026 · Version 0.9.8 und Änderungen danach

Vigil ist ein privates Sicherheitsprojekt für ein einzelnes Android-Gerät (Device Owner). Diese
Erklärung beschreibt, welche Daten die App verarbeitet, wo sie liegen und welche Rechte du hast.
Rechtsgrundlage ist die DSGVO; bei rein privater Nutzung greift die Haushaltsausnahme
(Art. 2 Abs. 2 lit. c DSGVO). Stellst du die App anderen Personen zur Verfügung, ist der jeweilige
Betreiber Verantwortlicher im Sinne der DSGVO – diese Erklärung gilt dann für ihn.

## Verantwortlicher

Privates Projekt (`de.ble1st.vigil`). Kontakt über das Repository.

## Welche Daten verarbeitet werden

| Daten | Wozu | Klartext oder minimiert |
|---|---|---|
| Ereignisse (z. B. „neue Bedienungshilfe“, „Konto hinzugefügt“) | Schutz des Geräts, Meldungen, Protokoll | App-Namen; Paketnamen nur im Meldungs-Detail |
| Konten (Wächter #18) | Konten-Änderungen erkennen | nur Typ + Prüfwert (HMAC-SHA-256 mit gerätelokalem Schlüssel, 16 Zeichen) – nie der Kontoname |
| Kennungen: Gerätename, Bluetooth-Name (Wächter #17) | Kennungs-Änderungen erkennen | nur Prüfwert – nie im Klartext |
| Boot-Integrität (Wächter N12) | fremdes System, entsperrten Bootloader oder Downgrade erkennen | aus einer frischen Hardware-Bestätigung (Key-Attestierung, kurzlebiger Schlüssel `vigil_boot_attest`, sofort gelöscht): Boot-Schlüssel- und Systemabbild-Hash (je Firmware für alle Geräte gleich, keine Gerätekennung), Bootloader-Sperre, Prüfstatus und Patchlevel – im Klartext nur in `waechter/bootgrundlinie.json` (intern, nicht im Backup, nicht im Export); im Protokoll nur als Prüfwert |
| USB-Zubehör (Forensik-Schutz #26/#27) | vertrautes Zubehör erkennen | Schlüssel `vendorId:productId` bzw. `Hersteller|Modell` (nie eine Seriennummer): Klartext nur in der app-internen Zubehör-Liste zur Wiedererkennung; im Protokoll nur als Prüfwert |
| Netzprotokoll (Wächter #58, nur Experte, Standard **aus**) | Netzaktivität des Geräts sichtbar machen | Zeitpunkt, **Paketname** der verursachenden App, Art (DNS-Anfrage oder Verbindung), **Zielhost** (angefragter DNS-Name bzw. Zieladresse) und **Port**; keine Nutzdaten, Antwortadressen einer DNS-Anfrage nur gezählt. Aufbewahrung **höchstens 7 Tage**, höchstens 5 000 Einträge; nicht Teil von Protokollkette und Export |
| Auswertung „Netzverkehr“ (nur mit Netzprotokoll, Schalter „Domains aufzeichnen“, Standard an solange `network_logging` im Soll) | Welche Domains jede App anfragt, neue Domains erkennen | Paketname, angefragter Hostname, erstmals/zuletzt gesehen, Anzahl; je Tag nur die **Zahl** der Verbindungen ohne DNS-Namen – **keine** Adressen, Ports oder Inhalte. Interner Speicher (`waechter/netzverkehr.json`), ≤ 30 Tage, ≤ 300 Domains je App, ≤ 150 Apps; Löschung mit „Protokoll löschen“; nicht im Export, nicht im Backup |
| Netzprotokoll-Auswertung (Wächter, seit 1.1.0; nur mit Netzprotokoll und Schalter „Domains aufzeichnen“) | Auffälligkeiten je App melden: neue Ziele nach der Grundlinie, erste Sendung einer stillen App, Verkehr bei gesperrtem Gerät, DNS am Systemresolver vorbei | aus jedem Stapel **nur Zähler und Etiketten** in derselben Datei `waechter/netzverkehr.json`: je App Ereignisse je Tag, erstes Ereignis, Etiketten der DNS-Umgehung (Art und Dienst aus einer festen Liste, erstmals/zuletzt, Anzahl, gemeldet), Zähler der laufenden Sperrphase, letzte Meldung je Erkennung (Zeit, Stufe, Etikett, Anzahl), vertraute Erkennungen mit gekürztem Signaturdigest; je Domain „erstmals bei Sperre“; Beginn der Auswertung; Fingerabdruck (Zahl, erste/letzte Zeit) der letzten 16 Stapel. Adressen und Ports vergleicht Vigil **nur im Speicher** mit der festen Liste und speichert sie nie. Für die Meldungen nur Paket, App-Name, Etikett, Zähler, Dauer und Dienst – **nie** Hostname, Adresse oder Port. App-Daten (Name, erste Installation, Signaturdigest, System-App, Browser) nur für Pakete eines Stapels. ≤ 30 Tage; Löschung mit „Protokoll löschen“; nicht im Export, nicht im Backup |
| Sperrverlauf (für die Netzprotokoll-Auswertung, seit 1.1.0; nur solange sie wirkt) | „War das Gerät zum Zeitpunkt t gesperrt?“ für verspätet gelieferte Stapel | nur Zeitabschnitte mit der Lage gesperrt/entsperrt/vorläufig (aus Bildschirm aus/an und Entsperren) in `waechter/sperrverlauf.json`, **≤ 48 h**, ≤ 2 000 Abschnitte; Löschung mit „Protokoll löschen“; nicht im Export, nicht im Backup |
| Entsperr-Chronik (nur mit Sicherheitsprotokoll) | Entsperrungen und Fehlversuche nachvollziehen | Zeitpunkt, Art (entsperrt, Versuch ok/fehlgeschlagen, gesperrt), Methode (Displaysperre/Biometrie/unbekannt). Interner Speicher (`waechter/entsperrungen.json`), ≤ 30 Tage, ≤ 3 000 Einträge; nicht im Export, nicht im Backup |
| Installer-Herkunft und Tracker-Scan (Wächter) | Apps aus unbekannten Quellen, Installer-Wechsel und Tracker-Bibliotheken erkennen | je installierter Nutzer-App der Paketname des installierenden, anstoßenden und Ursprungs-Installers sowie die IDs gefundener Tracker-Signaturen und der Prüfstand (Aktualisierungszeit, gekürzter Signaturdigest); lokal in `waechter/grundlinien.json`, nie übertragen |
| Gekoppelte Bluetooth-Geräte (Wächter Bluetooth-Kopplung) | neue Kopplungen erkennen | nur ein gesalzener Prüfwert der Geräteadresse – weder Adresse noch Name; angezeigt wird eine 8-stellige Kurzkennung |
| Benutzung von Kamera und Mikrofon bei gesperrtem Gerät (Wächter Kamera/Mikrofon bei Sperre, seit 1.1.0) | heimliches Mitschneiden (Stalkerware, Spyware) erkennen | gelesen werden nur **belegt/frei** je Kamera und deren Ausrichtung (vorn/hinten/extern) sowie Anzahl, Aufnahmequelle (Mikrofon, Spracherkennung …) und Stumm-Status der aktiven Aufnahmen – **kein Ton, kein Bild, keine App** (Android anonymisiert die aufnehmende App); dazu Sperre, Bildschirm an/aus, ob ein Anruf läuft und ob das Mikrofon stummgeschaltet ist. Gespeichert die offene Sperrphase (Gerätestart, Beginn, gemeldete Stufe je Sensor) und je **Sitzung bei Sperre** Beginn (Uhrzeit), Sensor, Dauer, Bildschirm aus ja/nein, Anruf, stumm, gemeldete Stufe und das Etikett der Quelle – höchstens 20 Sitzungen, längstens 30 Tage, in `waechter/grundlinien.json`; im Protokoll je Meldung diese Angaben und je Sitzungsende eine Zeile mit Dauer. Kein neues Recht (die Anruf-Frage nutzt das vorhandene `READ_PHONE_STATE`); Vigil hat weder Kamera- noch Mikrofonrecht |
| Displays und Bildschirmübertragungen (Wächter Bildschirmübertragung, seit 1.1.0) | erkennen, wenn der Bildschirminhalt an ein anderes Ziel geht (externer Bildschirm, Miracast, virtuelles oder simuliertes Display), besonders bei gesperrtem Gerät | gelesen werden nur **Merkmale** der Displays – Name, Größe, Flags (Präsentation, sichere Ausgabe), Zustand an/aus, Hersteller-Kennung aus dem EDID (PnP-Kennung, Produkt, Modelljahr) –, die gewählte Live-Video-Route (nur deren Display und Name), die Entwickleroption „Sekundäre Displays simulieren“ und ob ein Fenster von Vigil in einer laufenden Bildschirmaufnahme zu sehen ist (ja/nein) – **kein Bildinhalt**; dazu Sperre, Bildschirm an/aus und ob „Bildschirmaufnahme sperren“ wirkt. Gespeichert je Ziel ein Schlüssel (Prüfwert aus Name, Größe, Hersteller-Kennung), Art, Name, Größe, sichere Ausgabe, Beginn (Uhrzeit), Dauer, Lage beim Erscheinen und gemeldete Stufe; die offene und die letzten vier Sperrphasen; vertraute Displays (Art, Name, Größe, Zeitpunkt) – höchstens 20 beendete Einträge, längstens 30 Tage, in `waechter/grundlinien.json`; im Protokoll je Meldung diese Angaben und je Ende eine Zeile mit Dauer. Neues normales Recht `DETECT_SCREEN_RECORDING` (ohne Dialog) |
| WLAN-Verbindungen (Wächter WLAN-Sicherheit, seit 1.1.0) | Verbindungen mit offenen, WEP- und OWE-WLANs erkennen, besonders das Auto-Verbinden bei gesperrtem Gerät („böser Zwilling“) | gelesen werden nur, was Android **ohne Standortrecht** herausgibt: **Sicherheitsart**, Frequenz(band), WLAN-Standard, ob das Internet geprüft ist und ob eine Anmeldeseite verlangt wird, dazu Sperre und Bildschirm beim Verbinden und ob die Richtlinien „Nur gesicherte WLANs“/„Keine neuen WLANs“ wirken. **Nie** Netzname (SSID), Adresse des Zugangspunkts (BSSID), MAC, IP oder die Liste gespeicherter Netze – Android schwärzt sie ohne Standortrecht; das optionale Recht (nächste Zeilen, Standard aus) erteilt nur der Nutzer, Vigil nie. Gäbe Android einen Netznamen heraus, würde er nur im Speicher gehalten und sofort zum Prüfwert (HMAC-SHA-256 mit gerätelokalem Schlüssel, 16 Zeichen). Gespeichert je unsicherer Verbindung Sicherheitsart, Band, Standard, Beginn (Uhrzeit), Dauer, Lage, Anmeldeseite, gemeldete Stufe und eine Verbindungs-Nummer (Network-Handle mit Boot-Zähler, keine Adresse); je Sicherheitsart der Zeitpunkt der letzten Meldung (Drossel 24 h); die aktuelle Verbindung für die Detailseite; nur mit Netzname zusätzlich Prüfwerte (Verlauf ≤ 32 Netze, vertraute Netze) – höchstens 20 Verbindungen, längstens 30 Tage, in `waechter/grundlinien.json`; im Protokoll je Meldung diese Angaben. Kein neues Recht, kein Scan |
| **Optional, Standard aus:** Netznamen und gespeicherte WLANs („Netznamen prüfen“ im WLAN-Wächter, seit 1.1.11) | ein untergeschobenes gespeichertes WLAN ohne Passwort mit dem Namen eines gesicherten Netzes („böser Zwilling“), Zwillinge und Herabstufungen beim Verbinden erkennen; Vertrauen je Netz | **nur wenn du die Funktion auf der WLAN-Seite selbst einschaltest und Android das Standortrecht („Genau“, „Bei Nutzung der App“) in seinem Dialog von dir bekommt** – Vigil erteilt es sich nie und schaltet die Standortfunktion nie ein; „Standort im Hintergrund“ fragt Vigil nur für die zweite Stufe (nächste Zeile) an. Dann liest Vigil, **solange eine Vigil-Seite offen ist** (Android gibt es sonst nicht heraus): den **Netznamen** der Verbindung und deren `networkId`, die **gespeicherten WLANs** (Name, Sicherheitsart, ob eine feste Geräte-MAC genutzt wird) und ob die Standortfunktion an ist. **Kein Standort, keine Koordinaten, keine BSSID-Auswertung, kein Scan.** Namen bleiben nur im Arbeitsspeicher und werden sofort zum **Prüfwert** (HMAC-SHA-256 mit gerätelokalem Schlüssel, 16 Zeichen). Gespeichert in `waechter/grundlinien.json`: je gespeichertem WLAN Prüfwert + Sicherheitsart, seit wann, ob Grundlinie, feste MAC, gemeldet (≤ 256, bis das Netz vergessen oder die Funktion ausgeschaltet wird), Verlauf je Netz (≤ 32), Prüfwert der aktuellen Verbindung, vertraute Netze und – an den unsicheren Verbindungen und an der Meldedrossel – der Prüfwert des Netzes. **Ausschalten (mit PIN) löscht seit 1.1.12 jeden dieser Prüfwerte im Wächter:** gespeicherte WLANs samt Grundlinie, Verlauf, vertraute Netze und Netz der Verbindung fallen weg; die unsicheren Verbindungen bleiben (wie ohne das Recht) ohne Netzkennung in der Liste, die Meldedrossel gilt ohne Netzkennung je Sicherheitsart weiter (bis 1.1.11 blieben Verbindungen, Drossel und vertraute Netze mit Prüfwert stehen). **Was schon im Protokoll steht** – Meldungen mit „Netzkennung (Prüfwert)“, Zeilen zu Vertrauen und fester MAC – bleibt dort (und damit in Export und Wochenbericht): das Protokoll ist eine Hash-Kette, die nur angehängt wird; es löscht nur „Protokoll löschen“. Der **Name des verbundenen WLANs** wird auf der WLAN-Seite **angezeigt**, solange sie offen ist – **nie gespeichert**, nie in Mitteilung, Protokoll, Export, Wochenbericht oder Systemprotokoll. Android führt Vigil dann als App mit Standortzugriff (Datenschutz-Übersicht); das Recht entziehst du in den App-Einstellungen |
| **Optional, Standard aus, seit 1.1.14:** dieselben Netznamen und gespeicherten WLANs **auch im Hintergrund** („Auch im Hintergrund prüfen“, zweite Stufe von „Netznamen prüfen“) | ein untergeschobenes WLAN sofort melden und einen „bösen Zwilling“ schon beim Verbinden erkennen – auch wenn das Gerät in der Tasche liegt | **nur wenn „Netznamen prüfen“ an ist, du die zweite Stufe auf der WLAN-Seite selbst wählst und auf Androids Einstellungsseite „Immer zulassen“ (`ACCESS_BACKGROUND_LOCATION`) erteilst** – Vigil erteilt es sich nie. Dann liest Vigil **dieselben Angaben wie oben** (Netzname und `networkId` der Verbindung, gespeicherte WLANs) auch, wenn keine Vigil-Seite offen ist – **nur wenn etwas geschieht** (Verbinden, Trennen, ein geändertes gespeichertes WLAN, Dienststart, alle 6 h), kein Abfragen im Takt, kein Scan, **kein Standort, keine Koordinaten**, keine BSSID-Auswertung. Gespeichert wird wie oben nur der Prüfwert; neu gespeichert nur dein Schalter und, ob „Immer zulassen“ fehlt (Zeitpunkt der letzten Zustandszeile) – nie ein Name. Meldungen aus dem Hintergrund nennen **keinen Netznamen** (wie alle Meldungen). Android kann dich mit einer Mitteilung an den Hintergrund-Standort erinnern – ob und wie oft, entscheidet Android (seit 1.1.15 so gesagt: Vigils Zugriffe zählt Android meist nicht als Hintergrundzugriffe, die Erinnerung kann ausbleiben); die Datenschutz-Übersicht zeigt die Zugriffe. **Ausschalten (mit PIN):** danach nutzt Vigil Netznamen nur noch, solange eine Vigil-Seite offen ist, auch wenn das Recht noch erteilt ist; zurücknehmen kannst du „Immer zulassen“ nur in den App-Einstellungen (Standort → „Nur während der Nutzung der App zulassen“). Nimmst du es dort zurück, prüft Vigil still nur im Vordergrund weiter. „Netznamen prüfen“ ausschalten schaltet die zweite Stufe mit aus |
| Eingriffswerkzeuge (Wächter Eingriffswerkzeuge, seit 1.1.0) | Root- und Hooking-Werkzeuge erkennen, die das System nach dem Start verändern | gelesen werden nur **Namen**: Paketnamen, die **Schlüssel** der Manifest-Metadaten (nie die Werte), die Einträge des Zip-Inhaltsverzeichnisses der APKs (nie ein Inhalt), `ro.build.tags`/`ro.build.type`. Gespeichert je Nutzer-App (und je System-App mit Befund) Prüfschlüssel (Aktualisierungszeit, gekürzter Signaturdigest), Prüfstand und Befund-Kürzel (gefunden, gemeldet, vertraut), beim Vertrauen der gekürzte Signaturdigest; für den Systembau nur die Kürzel – in `waechter/grundlinien.json`; im Protokoll je Ereignis Paketname, App-Name, Befund und Beleg (Paketname, Metadaten-Schlüssel, Zip-Eintrag oder Systemeigenschaft). Kein neues Recht, kein Netz, kein Root-Befehl |
| Rufumleitung je SIM-Abo (Wächter Rufumleitung, seit 1.1.0) | eine heimlich eingeschaltete Umleitung aller Anrufe erkennen (Abfangen von Anruf-Codes und Mailbox) | je SIM-Abo die **Subscription-ID** (lokale Laufnummer des Geräts), der **SIM-Slot**, Umleitung an/aus/unbekannt und ggf. der Zeitpunkt, zu dem eine neue SIM/eSIM zuerst gesehen wurde; höchstens 16 Abos, in `waechter/grundlinien.json`; im Protokoll je Ereignis Slot und Klartext. **Nie** Rufnummer, Umleitungsziel (Android liefert keins), IMEI, ICCID, Anbieter- oder Zelldaten |
| Anzeige auf dem Sperrbildschirm (Experte, Standard **aus**): Organisationsname, eigener Sperrbildschirm-Text (seit 0.9.7) | von dir eingegebener Text, den Vigil am Gerät setzt und wiederherstellt | Klartext **nur** im Soll-Speicher (`zustand/werte.json`, intern, nicht im Backup, nicht im Export); im Protokoll nur als Prüfwert (Länge + HMAC-SHA-256 mit gerätelokalem Schlüssel, 16 Zeichen) – nie der Text |
| Fehlversuche an der Vigil-PIN und an Wiederherstellungscodes (seit 1.0.4) | Rateversuche an Vigils Schutz sichtbar machen | Protokollzeile mit Weg (PIN oder Code), Zähler und Sperrfrist – nie die Eingabe, nie ihre Länge |
| Zeitstempel, Wächter-Zustände, Gesundheit | Protokoll, Lagebericht, Wochenbericht | – |

**Nie verarbeitet:** PINs und Wiederherstellungscodes (nur gehashte Werte, PBKDF2-HMAC-SHA256 mit
Keystore-Pepper), Hardware-Gerätekennungen (keine Seriennummer des Geräts oder von Zubehör, keine
ANDROID_ID, keine IMEI, keine MAC-Adresse – gekoppelte Bluetooth-Geräte nur als gesalzener Prüfwert –, keine
Werbe-ID), Standortdaten (auch mit dem optionalen Standortrecht des WLAN-Wächters – im Vordergrund wie im
Hintergrund – liest Vigil keinen Ort und keine Koordinaten – nur Netznamen, siehe oben), Inhalte von Apps,
Benachrichtigungen, Kontakten oder Dateien.

**Anzeige auf dem Sperrbildschirm (seit 0.9.7):** Den Organisationsnamen und den Sperrbildschirm-Text gibst du
selbst ein (Einstellungen › Anzeige auf dem Sperrbildschirm). Beides **zeigt Android auf dem gesperrten Gerät für
jeden an** – trage keine Geheimnisse ein. Vigil speichert den Text im Klartext nur im internen Soll-Speicher (um ihn
wiederherzustellen, falls er am Gerät abweicht) und übergibt ihn an Android (`DevicePolicyManager`); den
Systemsatz „Dieses Gerät wird von … verwaltet“ erzeugt Android selbst. Im Protokoll, im Export und im Log steht nur,
dass sich ein Wert geändert hat, samt Länge und Prüfwert. Leeren stellt den Systemstandard wieder her; die
Deinstallation löscht den Soll-Speicher. Der am Gerät gesetzte Text liegt bei Android, nicht bei Vigil – **ob und wann
Android ihn nach der Deinstallation oder dem Entfernen der Geräteeigentümer-Rolle selbst entfernt, ist nicht belegt**;
der Sperrbildschirm-Text wird von Android in den Sperreinstellungen geführt und kann bis zu einem Zurücksetzen des
Geräts stehen bleiben. Leere beide Felder deshalb **vor** der Deinstallation (Auf Systemstandard zurücksetzen).

**Prüfwerte:** Wo Vigil einen Namen oder Text nicht im Klartext ablegen will (Protokoll, Export, Grundlinien), steht
ein auf 16 Hex-Zeichen gekürzter HMAC-SHA-256. Der Schlüssel ist zufällig, liegt nur im internen Speicher des Geräts
(`zustand/pruefsalz.json`, nicht im Backup) und verlässt es nie – ein exportiertes Protokoll lässt sich daher nicht
per Wörterbuch auf Namen oder Telefonnummern zurückrechnen. Ältere Prüfwerte ohne Schlüssel werden beim ersten Lauf
nach dem Update ohne Fehlmeldung auf das neue Format umgestellt.

**Zur Präzisierung:** Gerätename und Bluetooth-Name werden nur als Prüfwert gespeichert. Von USB-Zubehör
liegen `Hersteller|Modell` bzw. `vendorId:productId` (Angaben, die das Zubehör selbst meldet, keine
Seriennummer) im Klartext nur in der app-internen Zubehör-Liste; im Protokoll steht nur ein Prüfwert.
Paketnamen stehen im Klartext in Meldungen und – im Experten-Netzprotokoll – im Netzprotokoll (siehe Tabelle).

**Wächter Rufumleitung (seit 1.1.0) und das Recht `READ_PHONE_STATE`:** Der Umleitungs-Indikator einer SIM ist unter
Android nur mit dem Laufzeitrecht `READ_PHONE_STATE` lesbar; Vigil gewährt es sich als Device Owner selbst (wie das
Benachrichtigungs- und das Bluetooth-Recht, kein Dialog). Vigil nutzt das Recht **nur** für den Indikator je SIM-Abo,
die Liste der aktiven Abos (Subscription-ID und Slot) und die Frage, ob gerade ein Telefonat über das Mobilfunknetz
läuft (`isInManagedCall`, für die Neustart-Regel) – seit dem Wächter Kamera/Mikrofon bei Sperre auch, ob irgendein
Anruf läuft (`isInCall`, auch VoIP; nur als Ausnahme für das Mikrofon). Vigil liest damit **keine** Rufnummer (eigene oder fremde), kein
Umleitungsziel, keine IMEI/ICCID, keinen Anbieter und keine Funkzellen. Der Indikator lebt nur im Arbeitsspeicher; auf
der Platte steht je Abo nur Slot, an/aus und ggf. „neue SIM seit“ (Grundlinie). Zurücksetzen löscht die Grundlinie,
„Protokoll löschen“ die Protokollzeilen.

**Wächter Kamera/Mikrofon bei Sperre (seit 1.1.0):** Vigil hört nur auf die Rückrufe, die Android jeder App ohne Recht
gibt: ob eine Kamera gerade von einer App belegt ist (`CameraManager.AvailabilityCallback`) und welche Aufnahmen laufen
(`AudioManager.AudioRecordingCallback` – nur Anzahl, Quelle und ob Android sie stummschaltet; Paket und UID der App
verbirgt Android). Vigil hat **kein** Kamera- oder Mikrofonrecht, öffnet nie eine Kamera, nimmt nie auf und sieht
keinen Inhalt. Gespeichert werden nur Zeiten, Sensor, Dauer und Umstände der Sitzungen bei gesperrtem Gerät (höchstens
20, längstens 30 Tage); Zurücksetzen löscht sie, „Protokoll löschen“ die Protokollzeilen. Welche App es war, zeigt nur
Android selbst (Datenschutz-Dashboard).

**Wächter Bildschirmübertragung (seit 1.1.0) und das Recht `DETECT_SCREEN_RECORDING`:** Vigil hört auf die Rückrufe,
die Android jeder App gibt, wenn ein Display kommt, geht oder sich ändert (`DisplayManager.DisplayListener`), und
liest dabei nur öffentliche Merkmale (Name, Größe, Flags, Zustand, EDID-Kennung). Private Displays anderer Apps zeigt
Android nicht. Das normale Recht `DETECT_SCREEN_RECORDING` (Installationsrecht, kein Dialog) erlaubt nur die Frage, ob
ein Fenster von Vigil gerade in einer Bildschirmaufnahme zu sehen ist – Antwort ja/nein, kein Bild, keine App; Vigils
Fenster sind dort ohnehin schwarz (`FLAG_SECURE`). Vigil legt nie ein Display an, nimmt nie auf und sieht keinen
Bildinhalt. Gespeichert werden nur Merkmale und Zeiten der Displays (höchstens 20 Einträge, längstens 30 Tage) und die
vertrauten Displays; im Systemprotokoll (logcat) des Geräts steht je Erscheinen/Entfernen eine Zeile mit Name, Größe und
Flags. Zurücksetzen löscht die Grundlinie, „Protokoll löschen“ die Protokollzeilen.

**Wächter WLAN-Sicherheit (seit 1.1.0):** Vigil hört auf den Rückruf, den Android jeder App mit
`ACCESS_NETWORK_STATE` für WLAN-Verbindungen gibt (`ConnectivityManager.NetworkCallback`), und liest daraus nur
Sicherheitsart, Frequenz, WLAN-Standard und den Prüfstand des Netzes – es gibt keinen Scan und keine Abfrage im Takt.
**Standortdaten verarbeitet Vigil nicht:** ohne Standortrecht schwärzt Android Netzname, BSSID, `networkId` und die
Liste der gespeicherten Netze (auch für einen Geräteverwalter). Standardmäßig fordert Vigil dieses Recht nicht an.
**Seit 1.1.11 optional:** schaltest du auf der WLAN-Seite „Netznamen prüfen“ ein, erklärt Vigil zuerst Nutzen und Kosten
und lässt dann Android nach dem Standortrecht fragen – nur du erteilst es; Vigil erteilt es sich nie und schaltet die
Standortfunktion nie ein. **Seit 1.1.14 optional, zweite Stufe:** „Auch im Hintergrund prüfen“ – nach einem erklärenden
Dialog öffnet Android seine Einstellungsseite, und nur wenn du dort „Immer zulassen“ wählst, liest Vigil dieselben
Netznamen und gespeicherten WLANs auch, wenn keine Vigil-Seite offen ist (nur bei Ereignissen, kein Scan, kein Standort;
Meldungen ohne Namen). Ausschalten braucht die PIN; danach nutzt Vigil Namen nur noch im Vordergrund, auch wenn das Recht
noch erteilt ist – zurücknehmen kannst du es nur in den App-Einstellungen. Netznamen sind ortsbezogen (der Name des
Heimnetzes verrät den Ort): Vigil hält sie nur im Arbeitsspeicher, speichert nur gesalzene Prüfwerte, zeigt den Namen
des verbundenen WLANs nur live auf der WLAN-Seite und wertet die BSSID nicht aus; einen Standort liest Vigil auch dann
nicht. Ausschalten braucht die PIN und löscht (seit 1.1.12 vollständig) die Prüfwerte der Netze im Wächter –
Verlauf, gespeicherte WLANs, vertraute Netze und die Netzkennung an Verbindungen und Meldedrossel; Meldungen und Zeilen,
die schon im Protokoll stehen, behalten ihre Netzkennung (die Kette wird nie geändert). Das Recht selbst entziehst du in
den App-Einstellungen. Im Systemprotokoll (logcat) des Geräts steht je Verbinden/Trennen eine Zeile mit Verbindungs-Nummer,
Sicherheitsart und Band – nie ein Name. Zurücksetzen löscht die Grundlinie, „Protokoll löschen“ die Protokollzeilen.

**Wächter Netzprotokoll-Auswertung (seit 1.1.0):** Vigil wertet das Netzprotokoll (nur wenn du es als Experte
eingeschaltet hast) und den Auswerter „Netzverkehr“ aus – **auf dem Gerät**, ohne Netzwerkzugriff, ohne Cloud und ohne
Bewertung von Domains durch Dritte. Gespeichert werden aus jedem Stapel nur Zähler und Etiketten aus einer festen Liste
(siehe Tabelle) im selben 30-Tage-Fenster wie die Domains; Adressen und Ports vergleicht Vigil nur im Speicher mit der
festen Liste bekannter DNS-Dienste. Meldungen, Protokoll, Export und Wochenbericht enthalten nur Paket, App-Name,
Etikett und Zahlen – Hostnamen zeigt nur die Seite „Netzverkehr“. Für „Verkehr bei gesperrtem Gerät“ führt Vigil einen
kurzen **Sperrverlauf** (nur Zeiten und Lage, höchstens 48 Stunden). Im Systemprotokoll (logcat) des Geräts steht je
Stapel eine Zeile mit Zahlen – nie ein Hostname. „Protokoll löschen“ entfernt beides.

**Wächter Eingriffswerkzeuge (seit 1.1.0):** Vigil liest dafür nur, was jede App lesen darf – Paketnamen (Recht
`QUERY_ALL_PACKAGES`, schon vorhanden), die Schlüssel der Manifest-Metadaten, das Inhaltsverzeichnis der APK-Dateien
(dieselben Dateien wie beim Tracker-Scan, nur die Namen der Einträge) und zwei öffentliche Systemeigenschaften
(`ro.build.tags`, `ro.build.type`). Es gibt keine Port- oder Netzabfrage, keinen Root-Befehl und keine Dateiprobe im
System. Gespeichert werden nur Befund-Kürzel und Prüfstand je App (Grundlinie); Zurücksetzen löscht sie, „Protokoll
löschen“ die Protokollzeilen.

**Wächter Installer-Herkunft, Tracker-Scan, Bluetooth-Kopplung:** Vigil speichert lokal (nie übertragen) je
installierter Nutzer-App den Paketnamen des installierenden, anstoßenden und Ursprungs-Installers sowie die IDs
gefundener Tracker-Signaturen und den Prüfstand (Aktualisierungszeit, gekürzter Signaturdigest). Für gekoppelte
Bluetooth-Geräte speichert Vigil nur einen gesalzenen Prüfwert der Geräteadresse – weder Adresse noch Name. Der
Tracker-Scan liest die APK-Dateien der Apps nur lesend und lokal; es gibt keine Online-Abfrage. Die
Tracker-Signaturliste ist eine eigene, fest eingebaute Liste allgemein bekannter Bibliotheks-Präfixe – ohne
Fremddaten (keine Exodus-Daten, keine Online-Liste).

**Pro-App-Menü:** `zustand/apps.json` enthält zusätzlich die Paketnamen der Apps mit gesperrten Mobilfunkdaten
und der gehärteten Browser. Vigil liest und schreibt die App-Restriktionen der Browser nur auf dem Gerät; im
Protokoll stehen Paketname und ggf. Policy-Namen, keine Werte des Nutzers. Vigil liest keinen Browserverlauf.

**Leihnutzer:** Der Name des Leihnutzers wird nur an Android übergeben und nicht protokolliert; das Protokoll
enthält nur „angelegt“/„gestartet“. Alle Daten im Leihnutzer verwirft Android beim Beenden; Vigil speichert dort
nichts.

**Neustart vor der ersten Entsperrung:** Vor der ersten Entsperrung nach einem Neustart puffert Vigil Rückrufe der
Android-Richtlinienverwaltung im gerätegeschützten Speicher (`richtlinien_direktstart.json`, höchstens 50
Einträge: Name der Richtlinie, Ergebniscode, Zeitpunkt – keine App-, Konto- oder Nutzerangaben). Die Datei wird
nach der Entsperrung ausgewertet und geleert. Dieser Speicher ist schon vor der Entsperrung lesbar (für Android
selbst bzw. mit Root-Rechten), deshalb liegen dort nur diese Metadaten.

**Export:** Der Export enthält weder Netzprotokoll noch Netzverkehr (samt den Zählern der Netzprotokoll-Auswertung)
noch Sperrverlauf noch Entsperr-Chronik (Domains und Entsperrzeiten verlassen das Gerät nie). Die Meldungen der
Netzprotokoll-Auswertung im Protokoll tragen nur Paket, App-Name, Etikett und Zahlen.

## Wo die Daten liegen

- Ausschließlich im **internen Speicher der App** (`MODE_PRIVATE`); einzige Ausnahme ist der kleine Puffer
  `richtlinien_direktstart.json` im gerätegeschützten Speicher der App (siehe „Neustart vor der ersten Entsperrung“).
- **Kein Backup:** `allowBackup=false`; `backup_rules.xml` und `data_extraction_rules.xml`
  schließen Cloud-Backup und Geräte-Transfer vollständig aus.
- **Keine eigene Netzlogik:** Vigil baut selbst keine Verbindung auf (kein HTTP, kein NTP, keine
  Telemetrie); das Selbstupdate liest eine lokale APK-Datei. Benachrichtigungen verlassen das Gerät
  nicht.
- **Berechtigung `INTERNET`:** Vigil deklariert sie, aber **ausschließlich**, weil die
  Geräteverwaltungs-API beim Setzen eines strengen Privaten-DNS-Anbieters (Richtlinie
  `private_dns_enforced`) den Anbieter **im Prozess der App** per TLS-Handshake auf Port 853 prüft
  (`DevicePolicyManager.setGlobalPrivateDnsModeSpecifiedHost`) – ohne das Recht scheitert diese Prüfung. Dabei
  verbindet sich das Gerät mit dem DNS-Anbieter, den du selbst gewählt hast, und nur dann, wenn du diesen Wert
  setzt. Die Gesundheitsprüfung des DNS-Wächters (#68) liest nur den lokalen Netzzustand
  (`NET_CAPABILITY_VALIDATED`) und verbindet sich nicht.
- Das Protokoll ist hash-gekettet; jede Zeile trägt eine **ECDSA-Signatur** (P-256, Keystore-Schlüsselpaar
  `vigil_protokoll_sig`, nicht exportierbar; seit Version 0.9.3 – frühere Ketten nutzten HMAC und liegen nur
  als archivierte Kette vor); der Export ist zusätzlich signiert. Seit N13 enthält der Export
  (`schluessel.json`) den **öffentlichen** Schlüssel dieses Paars und seine Attestierungskette, damit ein PC die
  Echtheit prüfen kann – ohne Gerätekennung: Vigil fordert keine ID-Attestierung an (keine Seriennummer, IMEI oder
  Modell-ID in der Bestätigung), die Kette nennt nur Vigils eigene Challenge und App-Kennung, Boot-Zustand,
  Patchlevel und Erzeugungszeit, ihre Zertifikate lassen aber den Hersteller erkennen und sind von Google
  ausgestellt. Log-Ausgaben werden im Release-Build entfernt (R8).

## Speicherdauer

- Protokoll: selbstkürzend auf 2 000 Zeilen (plus Kürzungsvermerk), spätestens beim Löschen.
- Netzprotokoll (nur wenn der Experten-Schalter an ist): höchstens 7 Tage und 5 000 Einträge; ältere
  Einträge werden bei jedem Abruf und im Tageslauf entfernt.
- Auswertung Netzverkehr: höchstens 30 Tage nach letzter Sichtung einer Domain (ebenso die Zähler und Etiketten der
  Netzprotokoll-Auswertung); Sperrverlauf: höchstens 48 Stunden; Entsperr-Chronik: höchstens 30 Tage und 3 000
  Einträge.
- Puffer `richtlinien_direktstart.json`: bis zur ersten Entsperrung nach dem Neustart, dann geleert.
- Grundlinien und Einstellungen: bis zur Änderung bzw. Deinstallation. Dazu gehören die beiden Anzeigetexte (Leeren
  oder „Auf Systemstandard zurücksetzen“ löscht sie aus dem Soll-Speicher).
- Archivierte Ketten (nur nach einem Schlüsselausweg, E-38): bis zum Löschen.

## Deine Rechte (DSGVO)

- **Auskunft und Datenübertragbarkeit (Art. 15, 20):** signierter Export
  (Einstellungen → Export) mit Protokoll, Lagebericht und Signatur.
- **Löschung (Art. 17):** „Protokoll löschen“ auf der Protokoll-Seite (mit PIN) löscht Protokoll, Kopf,
  archivierte Ketten, **das Netzprotokoll, die Auswertung „Netzverkehr“ (samt Netzprotokoll-Auswertung) und den
  Sperrverlauf** endgültig (die Entsperr-Chronik
  bleibt wie das gesicherte Sicherheitsprotokoll, aus dem sie stammt, bis höchstens 30 Tage bestehen); die
  Deinstallation löscht alle übrigen App-Daten. Seit 1.1.4 beginnt die neue Kette mit einem **Löschvermerk**: Zahl der
  gelöschten Zeilen, letzte Laufnummer, Kopf-Hash (SHA-256 der letzten Zeile – kein Inhalt, nicht umkehrbar),
  Zahl der archivierten Ketten, seit 1.1.5 die Laufnummer und der Hash der letzten Zeile des **letzten Exports** (falls
  es einen gab – ebenfalls kein Inhalt) und die Namen der mit gelöschten Ablagen. Er belegt, **dass** gelöscht wurde,
  nicht **was** in den Zeilen stand, und verbindet einen früheren Export mit der Löschung.
  (Erst mit der Änderung vom 13.10.2026, nach Version 0.9.6, ist das Netzprotokoll Teil dieser Löschung; in
  0.9.6 und früher blieb es bis zu 7 Tage bzw. bis zur Deinstallation bestehen.)
- **Berichtigung (Art. 16):** Die beiden Anzeigetexte kannst du jederzeit ändern oder leeren (mit PIN); sonst nicht
  anwendbar – Vigil erhebt keine weiteren von dir eingegebenen Daten.
- **Widerruf (Art. 7):** nicht anwendbar – Vigil holt keine Einwilligungen ein.

Rechtsgrundlage der Verarbeitung ist Art. 6 Abs. 1 lit. f DSGVO (berechtigtes Interesse: Schutz
des eigenen Geräts); bei rein privater Nutzung die Haushaltsausnahme (Art. 2 Abs. 2 lit. c DSGVO).

## Übersicht der Verarbeitungstätigkeiten

| Tätigkeit | Daten | Ort | Dauer |
|---|---|---|---|
| Wächter (#1–#43, #58, #68; seit 1.1.0 Rufumleitung, Eingriffswerkzeuge, Kamera/Mikrofon bei Sperre, Bildschirmübertragung, WLAN-Sicherheit, Netzprotokoll-Auswertung) | Ereignisse, Zustände, Prüfwerte; Rufumleitung: Subscription-ID, Slot, an/aus; Eingriffswerkzeuge: Befund-Kürzel und Prüfstand je App; Kamera/Mikrofon bei Sperre: Sitzungszeiten, Sensor, Dauer, Umstände (kein Inhalt, keine App); Bildschirmübertragung: Display-Merkmale (Name, Größe, Art, sichere Ausgabe) und Zeiten, vertraute Displays (kein Bildinhalt); WLAN-Sicherheit: Sicherheitsart, Band, Standard, Zeiten und Lage unsicherer Verbindungen, Meldedrossel je Sicherheitsart (nie Netzname, BSSID, MAC); nur mit „Netznamen prüfen“ (optional, seit 1.1.11; seit 1.1.14 auf Wunsch auch im Hintergrund) Prüfwerte von Netzen und gespeicherten WLANs | interner Speicher | bis Löschung/Kürzung; Sitzungen bei Sperre, Display- und WLAN-Einträge ≤ 30 Tage, ≤ 20 |
| Protokoll | verkettete, ECDSA-signierte Zeilen | interner Speicher | 2 000 Zeilen (Kürzung) |
| Netzprotokoll (Experte, Standard aus) | Zeitpunkt, Paketname, Zielhost, Port | interner Speicher (`waechter/netzprotokoll.jsonl`) | ≤ 7 Tage, ≤ 5 000 Einträge; Löschung mit „Protokoll löschen“ |
| Auswertung „Netzverkehr“ (nur mit Netzprotokoll, Schalter „Domains aufzeichnen“, Standard an solange `network_logging` im Soll) | Paketname, angefragter Hostname, erstmals/zuletzt gesehen, Anzahl; je Tag nur die **Zahl** der Verbindungen ohne DNS-Namen – **keine** Adressen, Ports oder Inhalte | interner Speicher (`waechter/netzverkehr.json`) | ≤ 30 Tage, ≤ 300 Domains je App, ≤ 150 Apps; Löschung mit „Protokoll löschen“; nicht im Export, nicht im Backup |
| Netzprotokoll-Auswertung (Wächter, seit 1.1.0) | je App Zähler je Tag, Etiketten der DNS-Umgehung (Art, Dienst), Sperrphasen-Zähler, letzte Meldung je Erkennung, Vertrauen mit gekürztem Signaturdigest, Stapel-Fingerabdrücke – **keine** Adressen, Ports oder Hostnamen in Meldungen | interner Speicher (`waechter/netzverkehr.json`) | ≤ 30 Tage; Löschung mit „Protokoll löschen“; nicht im Export, nicht im Backup |
| Sperrverlauf (seit 1.1.0) | Zeitabschnitte gesperrt/entsperrt/vorläufig | interner Speicher (`waechter/sperrverlauf.json`) | ≤ 48 h, ≤ 2 000 Abschnitte; Löschung mit „Protokoll löschen“; nicht im Export, nicht im Backup |
| Entsperr-Chronik (nur mit Sicherheitsprotokoll) | Zeitpunkt, Art (entsperrt, Versuch ok/fehlgeschlagen, gesperrt), Methode (Displaysperre/Biometrie/unbekannt) | interner Speicher (`waechter/entsperrungen.json`) | ≤ 30 Tage, ≤ 3 000 Einträge; nicht im Export, nicht im Backup |
| Rückrufe der Richtlinienverwaltung vor der ersten Entsperrung | Name der Richtlinie, Ergebniscode, Zeitpunkt | gerätegeschützter Speicher (`richtlinien_direktstart.json`) | ≤ 50 Einträge, nach der Entsperrung geleert |
| Prüfung des Privaten-DNS-Anbieters | TLS-Handshake zum gewählten DNS-Anbieter (Port 853), keine Nutzdaten gespeichert | Netz, vom System ausgelöst | nur beim Setzen der Richtlinie |
| Export | Kopie von Protokoll + Lagebericht, öffentlicher Protokollschlüssel + Attestierungskette (N13) | vom Nutzer gewähltes Ziel | Nutzer bestimmt |
| PIN und Codes | gehashte Werte + Keystore-Pepper | Keystore + interner Speicher | bis Änderung/Deinstallation |
| Anzeige auf dem Sperrbildschirm (Organisationsname, Text) | von dir eingegebener Text (Klartext), im Protokoll nur Länge + Prüfwert | interner Speicher (`zustand/werte.json`), am Gerät über `DevicePolicyManager` | bis Änderung/Leeren bzw. Deinstallation |
