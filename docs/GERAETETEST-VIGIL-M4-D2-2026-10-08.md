# Emulator-Kurztest Vigil M4 Durchlauf 2 (Wächter #1–#11, #24) am 08.10.2026 – GRÜN mit Einschränkungen, 8 Beobachtungen (keine rote)

Gerät `emulator-5556`, AVD `vigil-api35` (Android 15 / API 35 `google_apis` x86_64), headless, gestartet mit `tools/emulator.sh reset`
(Snapshot `vigil-do-basis`). Getestet wurde der Stand `75e8746` (versionCode 4, Version 0.4.0) mit einer **Kopie** der vorhandenen
Debug-APK (nicht neu gebaut, während parallel gebaut wurde), SHA-256 `2fbc8ce222c025ac603e728a3dd357520534e446206ad1e535a337a9042f9aac`.
`aapt dump xmltree`: Manifest enthält `de.ble1st.vigil.debug.WaechterDebugReceiver` (Dl.-2-Stand bestätigt). Device Owner bestätigt
(`admin=ComponentInfo{de.ble1st.vigil/de.ble1st.vigil.VigilDeviceAdminReceiver}`). Warden-Emulator (5554) lief nicht und wurde nicht
angefasst. Vor dem Test: `enabled_accessibility_services=null`, `enabled_notification_listeners` = zwei System-Dienste (gesichert),
`autofill_service` = GMS. Keine Screenshots, Dumps oder APKs im Repo; Protokoll über den Debug-Export (nur im Scratchpad entpackt).
Dauer rund 30 Minuten (07:40–08:00 Emulatorzeit).

Die Einführung wurde in der Oberfläche durchlaufen (Test-PIN, 5 Codes ohne Mitschrift, Stufe „Alltag“ mit Schalter „ADB-Sperre
jetzt“ **aus**, „Einführung abschließen“). Schritt 3 (Export) entfiel, weil der Debug-Export (von mir zum Mitlesen des Protokolls
benutzt) `letzterExport` schon gesetzt hatte; die Seite sprang von „Schritt 2“ direkt auf „Schritt 4 von 5“.

## Ergebnis je Karte

| Karte | Ergebnis | Kurzbeleg |
|---|---|---|
| Start und Hauptfaden | grün | 20 s nach dem Start: `VigilFaden:E AndroidRuntime:E` leer; `Prozessanker gebunden: Empfänger/Beobachter 3/6`; `dumpsys activity services` `VigilAdminService requested=true received=true hasBound=true` |
| Grundlinien | grün | Log `Dienststart: 10 Wächter, 1 Ereignisse`; 10 Zeilen `VigilWaechter` (BEDIENUNGSHILFEN 0, BENACHRICHTIGUNGSZUGRIFF 2, GERAETEADMINS 1, AUTOFILL 1, OVERLAY 17, INSTALL_ERLAUBNIS 11, ADB, NUTZER_CA 0, SICHERHEITSPROTOKOLL „aus (nicht im Soll)“, STANDARD_APPS 5); `zustand` 10 Zeilen mit `bekannt=…`; Protokoll #2–#11: je Wächter `ZUSTAND` „Grundlinie gesetzt: n Einträge, davon 0 Dritt-Apps“, #10 „Sicherheitsprotokoll aus („security_logging“ nicht im Soll) – keine Auswertung“ (einmal) |
| E-60 | grün | `KEYCODE_SLEEP`/`WAKEUP`/`82`: `signale: {BILDSCHIRM_AUS=1, USB_ZUSTAND=2, BILDSCHIRM_AN=1} ereignisse={BILDSCHIRM_AUS=1, ADB_AN=1}`; `zustand gezaehlt={ADB_AN=1, BILDSCHIRM_AUS=1}`; Protokoll zwischen #12 und dem nächsten Export: **keine** Zeile „Bildschirm aus“, keine Reaktionszeile |
| V-M4-01 Bedienungshilfe | grün mit Einschränkung | Der synthetische Wert `com.example.fremd/.SpyDienst` wird vom System **sofort verworfen** (`settings get` ⇒ `null`, Beobachter lief: `0 Einträge`), `lauf` ebenso ⇒ Anleitungsschritt nicht ausführbar (Befund 1). Ersatz mit installiertem System-Dienst `com.android.systemui.accessibility.accessibilitymenu/.AccessibilityMenuService`: Beobachter live nach <4 s `1 Einträge, davon 0 Dritt-Apps, neu gemeldet 0`, `zustand bekannt=1`, kein Ereignis (System = nicht fremd); `settings delete` ⇒ live `weg 1`, Protokoll #15 „nicht mehr da: com.android.systemui.accessibility.accessibilitymenu“. Der **fremde** Pfad (`BEDIENUNGSHILFE_NEU`, Meldung „Neue Bedienungshilfe aktiv“) ist am Emulator nicht auslösbar; belegt nur über #2/#4 (gleiche Schablone) und Unit-Tests |
| V-M4-02 Benachr.-Zugriff | grün | `cmd notification allow_listener com.example.fremd/.Mitleser` wirkt (Wert gesetzt); live `BENACHRICHTIGUNGSZUGRIFF: 3 Einträge, davon 1 Dritt-Apps, neu gemeldet 1`; Protokoll #17 `EREIGNIS ZUGRIFF_NEU` Stufe GEFAHR (`paket: com.example.fremd`), #18 `REAKTION … MELDEN – ausgeführt`; Meldung Kanal `gefahr` (importance=4), Titel „Neuer Benachrichtigungszugriff“, Text „„com.example.fremd“ kann jetzt alle Benachrichtigungen mitlesen – auch Einmal-Codes.“, „Was tun: …“, „Detail: Paket com.example.fremd“. Zweiter `lauf` ⇒ `neu gemeldet 0 ereignisse=0`. `zustand fremderDienst=true` (#24), nach `disallow_listener` live `weg`-Zustand „nicht mehr da: com.example.fremd“ (#58) und `fremderDienst=false`. Wert danach wie vorher (nur die zwei System-Dienste) |
| V-M4-03 Admin | grün | `lauf GERAETEADMINS`: `1 Einträge, davon 0 Dritt-Apps … ereignisse=0`; `zustand bekannt=1 gemeldet=[]`; `dumpsys device_policy` nur `admin=…vigil/…VigilDeviceAdminReceiver`; kein `GERAETEADMIN_NEU` |
| V-M4-04 Overlay | grün (System-App-Zweig) | Keine Dritt-App installiert (`pm list packages -3` ⇒ nur Vigil). System-App `com.google.android.apps.photos` (fordert das Recht an, vorher nicht gezählt) `appops set … SYSTEM_ALERT_WINDOW allow`: `OVERLAY: 18 Einträge, davon 0 Dritt-Apps, neu gemeldet 0` **kein** Ereignis, `zustand bekannt=18` (+1); zurück `default` ⇒ live `17 Einträge … weg 1`, Protokoll #20 „nicht mehr da: Photos“. Der Dritt-App-Zweig (`OVERLAY_NEU`, Kanal `warnungen`) ist ohne Dritt-App nicht belegbar. Zusatz #6: `REQUEST_INSTALL_PACKAGES allow` an System-App `com.google.android.apps.docs` ⇒ `INSTALL_ERLAUBNIS: 12 Einträge, davon 0 Dritt-Apps`, kein `APP_AUFFAELLIG` (Karte: „nur bei Dritt-App“); zurück ⇒ 11, Protokoll #21 „nicht mehr da: Drive“ |
| #5 AppOps-Beobachter (E-64) | **live: ja** | siehe Abschnitt „AppOps-Beobachter“ |
| V-M4-05 ADB an | grün | Vor der Einführung: `lauf ADB` ⇒ `adb=true entwickler=false einfuehrung=false ereignisse=0`, `zustand gezaehlt={ADB_AN=1,…}`, `gemeldet=[vor Einführung]`, keine Protokollzeile, keine Meldung. Nach der Einführung (Protokoll #41 SICHERHEIT „Einführung abgeschlossen“): erster `lauf` ⇒ `einfuehrung=true ereignisse=1`, Protokoll #42 `EREIGNIS ADB_AN` Stufe GEFAHR (`phase: nach Einführung`), #43 `REAKTION … MELDEN – ausgeführt`; Meldung Kanal `gefahr` (importance=4), Titel „USB-Debugging ist an“, Text „Über USB kann ein Computer das Gerät steuern, Apps installieren und Daten lesen.“; zweiter `lauf` ⇒ `ereignisse=0`; `zustand gemeldet=[nach Einführung, vor Einführung]` |
| V-M4-06 Nutzer-CA | grün | `seclog_test CERT_AUTHORITY_INSTALLED`: `daten=[1, CN=Vigil Test-CA, 0] … 1 Einträge, 1 Alarme ereignisse=1`; Protokoll #45 `EREIGNIS SICHERHEITSPROTOKOLL` Stufe WARNUNG (`tag: CERT_AUTHORITY_INSTALLED`, `detail: CN=Vigil Test-CA`), #46 `MELDEN – ausgeführt`; Meldung Kanal `warnungen` (importance=3) „Sicherheitsprotokoll: CA-Zertifikat installiert“; direkt davor Log `NUTZER_CA: 0 Einträge, davon 0 Dritt-Apps, neu gemeldet 0, weg 0` (Wächter #8 angestoßen, 5 ms vorher) |
| V-M4-07 Sicherheitslog-Tag | grün | `LOGGING_STOPPED` ⇒ `1 Alarme`, Protokoll #48 GEFAHR, Meldung Kanal `gefahr` „Sicherheitsprotokoll: Sicherheitsprotokoll wurde ausgeschaltet“; `OS_STARTUP` (`orange, enforcing`) ⇒ `0 Alarme`, Protokoll #50 `ZUSTAND` „Gerät startete mit Prüfzustand orange / dm-verity enforcing (System gestartet, Debug-Test)“, keine Meldung; `ADB_SHELL_CMD` 1. Mal `1 Alarme ereignisse=1`, 2. Mal `0 Alarme ereignisse=0`, beide **ohne** Protokollzeile und Meldung, `gezaehlt={…, SICHERHEITSPROTOKOLL=1}`; `KEYGUARD_DISMISS_AUTH_ATTEMPT` ⇒ `0 Alarme`; `USER_RESTRICTION_REMOVED` (`com.fremd.verwaltung, no_sms`) ⇒ Protokoll #51 WARNUNG, Meldung Kanal `warnungen` mit Titel „Sicherheitsprotokoll: Eine Restriktion wurde von einer fremden Verwaltung zurückgenommen“ (kein Paketname), „Detail: USER_RESTRICTION_REMOVED · Restriktion: no_sms, Verwaltung: com.fremd.verwaltung“ |
| Sicherheitsprotokoll echt | grün, Vor-Neustart nicht belegt | Nach der Einführung `lauf SICHERHEITSPROTOKOLL` ⇒ `nichts abrufbar (Ratenbegrenzung oder leer)`, kein Ausfall. Nach `adb reboot`: Dienststart `SICHERHEITSPROTOKOLL: laufend: 44 Einträge, 1 Alarme` (87 Einträge in `sicherheitsprotokoll.json`, `bekannt=3`), danach `nichts abrufbar`; Protokoll #65 Zustand „Gerät startete mit Prüfzustand  / dm-verity enforcing (System gestartet, laufend)“. Das Vor-Neustart-Ergebnis des **echten** Boots steht nirgends (siehe Befund 5); der Debug-Befehl `boot` danach: `Vor-Neustart-Sicherheitsprotokoll: keine (Sicherheitsprotokoll aus/nicht verfügbar)`; es gibt keine Vor-Neustart-Datei in `files/waechter/` |
| V-M4-11 Standard-App | **nicht ausgeführt** | Rollenwechsel (`cmd role add-role-holder …HOME com.android.settings`) wurde vom Auto-Modus-Klassifikator der Sitzung abgelehnt; ich habe ihn nicht umgangen. Außerdem gibt es am Emulator nur je einen Inhaber für Browser (`com.android.chrome`), SMS, Telefon, Assistent; für HOME nur `FallbackHome` als Alternative. Beleg nur Grundlinie: `STANDARD_APPS: 5 Einträge`, `zustand bekannt=5 gemeldet=[]`, `lauf` ⇒ `ereignisse=0` |
| Übernehmen | grün | `grundlinie_uebernehmen BEDIENUNGSHILFEN` ⇒ `true`, `zustand gemeldet=[] bekannt=0 gesetzt=…`; zusätzlich mit echtem Fremdfall: `BENACHRICHTIGUNGSZUGRIFF` bei aktivem `com.example.fremd` ⇒ `true`, vorher `gemeldet=[com.example.fremd]`, danach `bekannt=3 gemeldet=[]`, folgender `lauf` `neu gemeldet 0`; `fremdAktiv=true` bleibt (Dienst ist noch aktiv). Protokoll #56/#57 `ZUSTAND` „Grundlinie übernommen (mit PIN): … Einträge, davon … Dritt-Apps“ |
| Melder | grün | `melder_test GEFAHR` ⇒ `kanal=gefahr gepostet=true`; `WARNUNG` ⇒ `kanal=warnungen gepostet=true`; `HINWEIS` ⇒ `kanal=keiner gepostet=false`. Beide Meldungen stehen **gleichzeitig** (ids `297694435` Kanal `gefahr` importance=4 und `1850715272` Kanal `warnungen` importance=3), Titel je „Schutz weicht vom Soll ab“ (Dl.-1-Befund 1 erledigt) |
| Gesundheit | grün | 14 Zeilen (`SOLL_ABGLEICH`, `PROTOKOLLKETTE`, `BOOT_ABGLEICH`, `MELDER` + 10 Wächter), alle `ausfall=- seit=- gemeldet=-` |
| Zusatz #4 Autofill | grün | `settings put secure autofill_service com.example.fremd/.Fuell` ⇒ live `AUTOFILL: 1 Einträge, davon 1 Dritt-Apps, neu gemeldet 1, weg 1`; Protokoll #60 „nicht mehr da: Google Play services“, #61 `EREIGNIS AUTOFILL_NEU` WARNUNG, Meldung „Autofill-Dienst gewechselt“; alter Wert zurückgesetzt ⇒ `0 Dritt-Apps` |
| Boot und Anker | grün | Nach `adb reboot` `boot_completed=1` 07:55:05; `VigilAnker … gebunden 3/6` 07:55:30; `Protokoll beim Start: Intakt(zeilen=63) → Intakt(zeilen=63)`; `Dienststart: 10 Wächter`; `VigilTakt: Boot-Abgleich: nach Neustart: 9 Schritte, 0 gescheitert`; `hasBound=true` |
| Abschluss | grün mit Anmerkungen | siehe „Nach dem Test“ |

## AppOps-Beobachter (E-64)

**Der Beobachter meldet fremde Änderungen live: ja.** Die Änderung kam von der adb-Shell (`appops set <Paket> SYSTEM_ALERT_WINDOW …`,
also von einem anderen Prozess), Vigil besitzt kein `WATCH_APPOPS`.

| Versuch | Zeit der Änderung | Logzeile `VigilWaechter: OVERLAY` | Verzug |
|---|---|---|---|
| `com.google.android.apps.photos` `allow` | 07:45:25 | 07:45:25.856 `18 Einträge, … neu gemeldet 0, weg 0` | < 1 s |
| `com.google.android.apps.photos` `default` | 07:45:48 | 07:45:48.563 `17 Einträge, … weg 1` | < 1 s |
| `com.android.settings` `allow` / `ignore` | 07:44:24 / 07:44:48 | je ein Lauf 07:44:23.4 / 07:44:48.9 (Zahl blieb 17, auch bei `ignore`; Ursache nicht geklärt, vermutlich zählt `settings` über das Paketrecht mit) | < 1 s |

Der Lauf kam ohne `lauf`-Befehl, in jedem Fall unmittelbar nach dem `appops set` (zwei Zeilen bei einem `allow` für die
Kalenderdatenbank, deren Modus sich nicht ändern ließ: der Beobachter feuert also auch bei Setzversuchen ohne Wirkung).
**Nachholung über `lauf`: ja** (der Wächter liest den vollen Ist-Zustand, `lauf OVERLAY` ⇒ `18 Einträge` bei gesetztem Recht; auch der Dienststart
nach dem Neustart las `OVERLAY: 17` wieder neu). Nicht geprüft: Wirkung auf Apps anderer Benutzer-IDs und Verhalten, wenn Vigil nicht läuft
(dann holen Dienststart und 6-h-Lauf nach).

## Beobachtungen und Befunde

| Nr. | Schwere | Befund |
|---|---|---|
| 1 | niedrig (Anleitung/Testbarkeit) | Der Anleitungsschritt zu V-M4-01 (`settings put secure enabled_accessibility_services com.example.fremd/.SpyDienst`) ist am Emulator wirkungslos: das System verwirft nicht installierte Komponenten sofort (`settings get` ⇒ `null`), der Wächter sieht 0 Einträge. Der fremde Pfad von #1 ist damit am Emulator nicht auslösbar (nur Unit-Test); mit einem installierten Dienst (System-Dienst `…AccessibilityMenuService`) gelingt der Nicht-Fremd-Zweig. Ebenso gibt es am Emulator keine Dritt-App für V-M4-04, V-M4-06 (echtes Nutzer-CA) und #6 (`APP_AUFFAELLIG`) – dafür wäre eine harmlose Test-App (nur Manifest-Rechte) nötig. Für `enabled_notification_listeners` und `autofill_service` dagegen verwirft das System den synthetischen Wert **nicht**, beide Wächter-Pfade sind belegt |
| 2 | niedrig (nicht ausgeführt) | V-M4-11 nicht belegt (Rollenwechsel vom Klassifikator der Sitzung abgelehnt; ohne zweiten Browser/SMS-Inhaber am Emulator ohnehin nur über HOME-Fallback möglich). Grundlinie und Lauf ohne Ereignis sind grün, die Rollenwechsel-Meldung („Neue Standard-App für Browser …“) offen. Vorschlag: per Hand durch den Nutzer oder eine Test-App mit Browser-Filter am Emulator |
| 3 | niedrig | Nach „Einführung abschließen“ bleibt `ADB_AN` (GEFAHR) unentdeckt, bis ein Auslöser kommt: Der Wächter lief nicht von selbst (kein `VigilWaechter: ADB`-Lauf in den 14 s zwischen Abschluss und meinem `lauf`). Ohne Einstellungsänderung kommt der nächste Lauf spätestens beim 6-h-Lauf oder beim Dienststart. Nach der Einführung bleibt das USB-Debugging bis zu 6 h ohne Meldung. Ob der Abschluss einen `ADB`-Lauf anstoßen soll, ist zu entscheiden |
| 4 | niedrig (Kosmetik) | `OS_STARTUP` echt (nach dem Neustart): Zustandstext „Gerät startete mit Prüfzustand  / dm-verity enforcing“ mit **leerem** Prüfzustand (doppeltes Leerzeichen); der Emulator liefert für den Verified-Boot-Zustand einen leeren Wert. Text sollte bei leerem Wert „unbekannt“ nennen oder den Teil auslassen |
| 5 | niedrig | #10 Vor-Neustart-Sicherheitsprotokoll am Emulator nicht belegbar: Das Ergebnis des Boot-Schritts steht nur in der Ausgabe des Debug-Befehls `boot`, nicht im Protokoll (nur „nach Neustart: 9 Schritte, davon 0 gescheitert“) und nicht in `logcat`. Der Debug-`boot` danach lieferte „keine (…)“; eine Vor-Neustart-Datei existiert nicht. Vorschlag: Schrittergebnis `Vor-Neustart-Sicherheitsprotokoll` als Logzeile `VigilTakt` oder als Teil der Protokollzeile ausgeben |
| 6 | Hinweis | Nach dem echten Neustart meldete der Soll-Abgleich `SOLL_ABWEICHUNG` Stufe WARNUNG für `dhcp_hostname` (Protokoll #66–#69, `reparatur: repariert`). Die Maßnahme hält über den Neustart am Emulator offenbar nicht (STAND nennt DHCP als Rücklese-Problem). Ergibt bei jedem Neustart am Emulator eine Warn-Meldung „Schutz weicht vom Soll ab“; am Zielgerät prüfen |
| 7 | Hinweis | `grundlinie_uebernehmen` per Debug schreibt die Zustandszeile „Grundlinie übernommen **(mit PIN)**“, obwohl der Debug-Befehl laut Log „ohne PIN“ läuft; nur Debug, aber irreführend im Protokoll |
| 8 | Hinweis | `zustand gezaehlt` nach dem Neustart: `GESTARTET=1`, obwohl ein echter Boot und ein Debug-`boot --es anlass Neustart` liefen (je Boot nur einmal gezählt? nicht dokumentiert). Der Repo-Stand ist inzwischen weiter (E-63 „nur Zustandswechsel werden gezählt“); Beobachtung gilt für `75e8746` |

Kein Hauptfaden-Absturz (`VigilFaden`), kein `AndroidRuntime`-Eintrag aus Vigil, Kette durchgehend intakt (zuletzt 63 Zeilen).
Einmalig `ANR in com.android.systemui` um 07:54:44, **Grund „failed to complete startup“** beim Neustart (Last 7,8 auf dem
Emulator, `PID 840`); das ist ein System-UI-Problem des trägen Emulators, nicht Vigil.

## Nach dem Test

- Synthetische Einstellungen zurück: `enabled_accessibility_services` = `null` (gelöscht), `enabled_notification_listeners` = die zwei
  System-Dienste wie vorher, `autofill_service` = GMS wie vorher, AppOps `SYSTEM_ALERT_WINDOW` (settings, photos, calendar) und
  `REQUEST_INSTALL_PACKAGES` (docs) auf `default`. `adb_enabled` und `development_settings_enabled` unverändert (adb lief bis zum Ende).
- **`Global Policies` ist nicht leer**: Die Einführung (Stufe Alltag, Teil der Karte V-M4-05) setzte im Soll `no_add_user`,
  `no_bluetooth_sharing`, `no_content_suggestions`, `no_factory_reset`, `no_usb_file_transfer` u. a. (nur IDs außerhalb von „Nie am
  Emulator setzen“; `debugging` ausgeschaltet). Ich habe sie nicht zurückgenommen (kein `dpm`, kein PIN-Abschwächen nötig); sie sind mit dem
  nächsten `tools/emulator.sh reset` weg, denn es wurde **kein Snapshot** gesichert. Im Gerät bleibt PIN/Codes-Stand nur im laufenden Image.
- `logcat -d -b crash`: 0 Zeilen. `logcat -d | grep -iE "FATAL|ANR in|VigilFaden"`: 1 Treffer, der SystemUI-ANR beim Neustart (siehe oben);
  keiner von Vigil. HOME-Bildschirm. Emulator mit `tools/emulator.sh stop` beendet; nichts an Warden.
- Debug-Export (`OberflaecheDebugReceiver export`) mehrfach zum Mitlesen des Protokolls (jeder Export schreibt eine SICHERHEIT-Zeile
  „Export geschrieben“); Dateien nur im Scratchpad.
