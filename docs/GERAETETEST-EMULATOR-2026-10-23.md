# Emulatortest Vigil 1.0.3 (vc 25) + Warnungs-Bereinigung am 23.10.2026 – GRÜN mit 3 niedrigen Befunden, kein Absturz, Prüfumfang eingeschränkt (siehe „Nicht getestet“)

Umfang: gezielte Fixes (E-112, N-1…N-4, 1.0.2), Regression der Warnungs-Bereinigung, Kernwege mit Debug- und r8test-APK. Nicht jede Seite und jeder Schalter wurde bedient (Liste unten). Kein Code geändert, kein Gradle, kein Commit.

## Umgebung
- Zuerst AVD `vigil-api35` (Daten mit Vigil 0.9.6): Update-Install 1.0.3 über den Device Owner OK (`dpm list-owners` vorher/nachher gleich, Boot-Abgleich 11 Schritte/0 gescheitert). PIN dort unbekannt (4829173 → „Wrong PIN (failed attempts: 1)“). Snapshot `vigil-do-basis` nicht ladbar („different AVD configuration“, später „Failed to load snapshot“). Ein Eingriff in die PIN-Datei per Root wurde verweigert und nicht ausgeführt.
- Weiter auf der vorgesehenen Zweit-AVD `vigil-api35-frisch` (`start-neu`, 4 Kerne/6144 MB, Gast `nproc`=4, 5929 MB), `provisionieren`, Einführung per Oberfläche (PIN 4829173, Codes, Export per SAF, Stufe per Debug-Befehl `stufe`, weil „Lock ADB now“ standardmäßig an ist und adb beenden würde).
- APK-Hashes vor dem Test geprüft, alle drei identisch mit dem Auftrag.

## Ergebnisse bisher
| Punkt | Ergebnis | Beleg |
|---|---|---|
| Update 0.9.6→1.0.3 | grün | `versionCode=25`, DO bleibt, `boot: nach Neustart: 11 Schritte, 0 gescheitert` |
| Einführung Schritt 1–3,5 | grün | PIN, 5 Codes (Haken „geschrieben“), SAF-Export `vigil-export-20261023-2036.zip` 9900 Byte, „Finish setup“, `abgeschlossen=true` |
| Stufenwechsel per Oberfläche | grün | Fortress→Everyday mit PIN „Applied steps: 12 · not confirmed: 0“, Restriktionen 16→12; zurück 13 Schritte |
| Katalog, Suche, Einzelschalter | grün | „2 of 64 policies“ für „camera“; „Turn on“ fragt Frist; `dumpsys device_policy` `disable-camera` |
| E-112 einzeln (Kamera, Testapp) | grün | vorher `granted=false, flags=[USER_SET\|POLICY_FIXED…]`, nach „Reset (with PIN)“ `flags=[USER_SET\|USER_SENSITIVE…]` (kein POLICY_FIXED, nicht GRANTED); Text „returned by you, not granted“, „Open app settings“ öffnet `com.android.settings/.spa.SpaActivity`; `apps.json` `zurueckgegeben:{testapp:[CAMERA]}` |
| E-112 Wächter entzieht nicht erneut | grün | nach `pm grant`: `lauf BERECHTIGUNGEN: 243 Apps, 0 verdächtig mit offenen gefährlichen Rechten`, CAMERA bleibt `granted=true` |
| E-112 erneuter Entzug hebt auf | grün | „CAMERA: Deny“ → `entzogen={…CAMERA}`, `zurueckgegeben={}` |
| E-112 gesammelt | grün | Testapp: „Return permissions (with PIN): CAMERA“ → DEFAULT; Messages (22 Rechte inkl. RECORD_AUDIO, CAMERA, Standort): `POLICY_FIXED`-Zähler 20→0, alle `granted=false` |
| E-112 Deinstallation | grün | nach `adb uninstall` `zurueckgegeben={}` |
| N-1 Kamera-Rückruf | grün | Sperrzyklus: 9× „…aufgehoben – eigene Änderung, keine Zeile (9 bisher)“, 0 neue Protokollzeilen |
| 1.0.2 Restriktions-Reste | teils | Per Root `pm set-user-restriction no_change_wifi_state/no_config_mobile_networks 1`: Protokoll #107 `VORGANG TEILWEISE REAKTION „Restriktions-Reste … bereinigt [], nicht bereinigt [no_change_wifi_state, no_config_mobile_networks]“`; nach Entfernen „Restriktions-Reste: keine“. Ein Rest im Device-Policy-Anteil ist am Emulator nicht herstellbar (nicht prüfbar) |

## Befunde bisher
- **B-1 (niedrig, Anzeige):** Standortrechte einzeln zurückgeben: gibt man ACCESS_FINE_LOCATION zurück, setzt Android auch ACCESS_COARSE_LOCATION auf DEFAULT (POLICY_FIXED weg), Vigils Register führt COARSE weiter als „Forbidden · revoked by Vigil“ in `entzogen`. Beleg: `dumpsys package com.google.android.apps.messaging` COARSE `flags=[USER_SET\|USER_SENSITIVE…]` ohne POLICY_FIXED, UI „ACCESS_COARSE_LOCATION Forbidden“. Folge nur Anzeige, danach Sammelrückgabe räumt auf.
- **B-2 (niedrig, Anzeige):** Detailseite vorinstallierter System-App (Messages) zeigt „Source: installed manually“.

## APKs (sha256sum vor dem Test, = Auftrag)
| APK | SHA-256 |
|---|---|
| app-debug.apk | a0845767f66600366ff2a60d3afdb368ca52cef50bdc68680721d8257bba4f6a |
| app-r8test.apk | 5e235242dd350dbad8726c19fa009148b298c4a94f57150711d081827416560d |
| testapk-debug.apk | 583ce6d36664c7ee1856e235b2404068c274ac9a74a6acf5a56d96fd1fa5d49f |

## Weitere Ergebnisse (Debug-APK, Debug-Befehle plus Gegenprobe)
| Punkt | Ergebnis | Kurzbeleg |
|---|---|---|
| N-2 (Boot, Diebstahl-Sperre) | grün | nach `adb reboot` mit Displaysperre kein `diebstahl_sperre setzen`, keine Zeile „am Gerät an, nicht im Soll: wifi_state“ (Protokoll #197–#209) |
| N-3 (IME-Schonfrist) | grün | #206 „kurz nach dem Start „aus“ gelesen …, ohne Meldung nachgezogen: accessibility_ime_allowlist, dhcp_hostname“, keine SOLL_ABWEICHUNG |
| N-4 (Anzeigepaket gemeinsame UID) | nicht getestet | kein Netzverkehr der Netzstack-UID erzeugt |
| Neustart Debug | grün | `Couldn't find any receivers` 0×; `VigilDirektstart … verschoben`; Puffer `securityLogging`; nach Entsperren `{"eintraege":[]}`; „Boot-Abgleich: 11 Schritte, 0 gescheitert“; Restriktionen vor/nach identisch |
| Wächter-Läufe | grün | `lauf alle`: 27 Wächter ohne Fehler; einziger Ausfall BOOT_INTEGRITAET (Emulator erwartet); PATCHSTAND „Sicherheitspatch 2024-09-05, Alter 778 Tage“ (Meldung #22) |
| Notfall-PIN setzen/entfernen | grün | #145 „Notfall-PIN gesetzt“, #146 „Notfall-PIN entfernt“ |
| USB bei Sperre / USB-Automatik-Schalter | grün | `USB_BEI_SPERRE: MELDEN – ausgeführt`; UI-Schalter „Turn off USB data transfer“ aus mit PIN (#192–#194) und wieder an (#195/#196) |
| USB-Hardware-Datenleitung | nicht getestet | würde adb trennen |
| Installer-/Bluetooth-/Tracker-Wächter, Simulator | grün | `tracker_scan chrome: Gefunden(ids=[])`, Simulator INSTALLER_AUFFAELLIG/BLUETOOTH_KOPPLUNG/TRACKER_NEU eingespeist; Installer-Bestätigung true |
| Pro-App Mobildaten | grün | `dumpsys netpolicy` „u0: {10211}“; Freigabe mit simulierter PIN, Liste leer |
| Pro-App Browser härten | grün | gehaertet=true abweichend=[]; Zurücknehmen: abweichend = alle Schlüssel (wie erwartet) |
| Leihnutzer | grün | UI „Start guest user (with PIN)“ → Nutzer 10 ephemer, „Grundschutz: 3/3 gesetzt“; `am switch-user 0` → Nutzer nach ~30 s weg |
| Netzverkehr | teils | ohne `network_logging`: „Schalter übergangen“ (korrekt); Schalter-an-Pfad nicht erneut geprüft |
| Entsperr-Chronik | grün | `entsperr_stand tag=2026-10-23 entsperrungen=3 fehl=1` |
| Export / Prüfung / Schlüsselbeleg | grün | `export_pruefen`: INTAKT, Signatur GUELTIG; manipuliert: BRUCH (position=78); `tools/protokoll-pruefen.sh` auf SAF-Export: 214 Zeilen, Kopf stimmt, „UNBELEGT“ nur wegen Software-Keystore |
| Wochenbericht, Update-Stand, Selbstprüfung, Prozessenden, Backup, Selbstschutz | grün | Ausgaben unauffällig; `integritaet_jetzt` WARNUNG „Debug-Build“ (erwartet) |
| Anzeige (Sperrbildschirm) | grün | `anzeige_setzen` lockscreen_info gleich=true; Organisationsname Gerät „nicht lesbar“ (bekannte API-Grenze) |
| Kiosk SCHNELL ein/aus | grün | `aktiv=true` / PIN simuliert / `aktiv=false` |
| Seiten (Debug) | grün | Schutz, Katalog, Detail, Apps, Wächter, Meldungen, Reaktionen, Automatik, Kiosk, Einstellungen, Export, Wochenbericht, Update, Info, Leihnutzer geöffnet, Inhalt vorhanden |
| Dunkelmodus | grün | `cmd uimode night yes`: Einstellungen dunkel (Screenshot) |
| Sprache Deutsch, Barrierefreiheit (TalkBack, Schriftgröße 200 %) | nicht getestet | |

## r8test (über Debug installiert, Device Owner blieb)
| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Install | grün | `Success`, `pkgFlags=[ HAS_CODE ALLOW_CLEAR_USER_DATA ]`, DO unverändert; `grep -c DebugReceiver` = 0 |
| Start, Seiten | grün | Startseite, Apps, Meldungen, Export, Wochenbericht, Update, Info, Leihnutzer, Schutz, Wächter, Einstellungen |
| PIN | grün | Verify PIN: „Verification provided. It is valid for 30 seconds …“ |
| Wächterlauf | grün | „Check now“, „last success 21:22“ |
| Export | grün | SAF-Export `vigil-export-20261023-2123.zip`, PC-Prüfung Kette intakt |
| Neustart | grün | 0 Vigil-Logzeilen, 0× „Couldn't find any receivers“, Puffer 1 Eintrag, nach Entsperren leer, Protokoll „nach Neustart: 11 Schritte, davon 0 gescheitert“, Restriktionen vor/nach identisch |
| R8-Fehler | keine | `logcat -b crash` 0; kein ClassNotFound/NoSuchMethod/SerializationException |
| Reaktion ändern in r8 | nicht getestet | |

## Befunde
- **B-1 (niedrig, Anzeige)** und **B-2 (niedrig, Anzeige):** siehe oben.
- **B-3 (niedrig, Sprache):** Info-Seite in englischer Oberfläche zeigt „nicht verfügbar (Android 15)“ (Zeile „Advanced Protection (Android 16)“).
- Hinweis: Appearance- und Language-Zeile der Einstellungen reagierten auf einen Tipp nicht sichtbar (nur einmal versucht, nicht als Befund gewertet).
- Hinweis zum Werkzeug: `anzeige_setzen --es text "Bei Fund anrufen"` über adb-Shell schneidet am Leerzeichen („Bei“) – Shell-Quoting, kein App-Fehler.
- Abstürze: keine. `logcat -b crash` zeigt nur den FATAL von uiautomator (Werkzeug, PID 11261, durch meinen eigenen Abbruch), keinen aus `de.ble1st.vigil`.

## Nicht prüfbar / nicht getestet
- Nicht prüfbar (Emulator): Restriktions-Rest im Device-Policy-Anteil (1.0.2 „Auffrischen“), fremde Policy-Rückrufe, Mobilfunk/SIM, Hardware-Keystore/Boot-Integrität, Bluetooth-Kopplung, Nutzer-10-Oberfläche.
- Nicht getestet: N-4, Selbstupdate mit echter APK (Update-Weg nur Stand/Version; Installer über `update_installieren` nicht ausgeführt), Auto-Zeit-Richtlinie, Profil-Restriktion, USB-Hardware-Schalter (adb-Verlust), Reaktionen ändern, Meldungen-Detail, Wiederherstellungscode-Eingabe, PIN ändern/vergessen, FRP-Konten, Maßnahmenwerte, Gerät-prüfen-Seite im Detail, Eingabe-Seite, Wächter-Detailseiten, Kiosk STRENG/STANDARD, Sprache de, Barrierefreiheit, befristete Lockerung bis Ablauf, Netzprotokoll-Bereinigung, Diebstahl-Sperre mit echter Entsperrung am Keyguard.
- PIN-Weg: Einführung Stufenwahl per Debug-Befehl, nicht per UI („Lock ADB now“ ist standardmäßig an).

## Aufräumen
Test-Sperr-PIN entfernt („Lock credential cleared“), Test-App deinstalliert, Nachtmodus aus, `config.ini` beider AVDs im Ursprungszustand (`ncore = 2`, `ramSize = 2048M`; Sicherung im Scratch), Emulator gestoppt. Hinweise: Die AVD `vigil-api35` trägt jetzt Vigil 1.0.3 (vorher 0.9.6) mit einem Fehlversuch und Testzuständen; ihr Snapshot `vigil-do-basis` ist mit dem aktuellen Emulator nicht ladbar. Die AVD `vigil-api35-frisch` wurde mit `start-neu` gelöscht und neu provisioniert (jetzt r8test, Stufe Festung, PIN 4829173, Chrome/Messages/Google-App mit zurückgegebenen bzw. entzogenen Rechten). Scratch: `/tmp/claude-1000/-home-gerd-Schreibtisch-appsuite-vigil/f7844ac6-96a3-49ec-8afb-585cdbf34d6e/scratchpad/emutest/`.
