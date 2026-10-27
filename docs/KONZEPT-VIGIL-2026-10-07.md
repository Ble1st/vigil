# Konzept Vigil – schlanke Device-Owner-Härtung für Android 15+ (07.10.2026)

**Gegenstand:** Neuentwurf `vigil/` (`de.ble1st.vigil`, Grundgerüst `af3638b`: compileSdk/targetSdk 37, minSdk 35, Compose,
leerer `VigilDeviceAdminReceiver`). Referenz ist `Warden/` (Stand `main` nach Vereinfachung W2, 1.12.11/vc57).
**Art:** Konzept. In Warden nichts geändert, nichts gebaut, kein Gerät. Schlüsselordner, `keystore.properties` und
`local.properties` nicht gelesen.
**Hauptquellen** (relativ zu `appsuite/`): `REVIEW-VEREINFACHUNG-2026-10-07.md` (im Folgenden **Review**),
`BERICHT-VEREINFACHUNG-W1/W2-2026-10-07.md` (**W1**, **W2**), `Warden/docs/umbau/PLAN-MALWARE-SCHUTZ-2026-10-06.md` v2.3
(**Plan**), `API-PRUEFUNG-ANDROID-15-2026-10-06.md` (**API**), `BEWERTUNG-PRODUKTIVREIFE-2026-10-04.md` (**Reife**),
`CORE-M6-INVENTUR-2026-10-06.md`, `MACHBARKEIT-CORE-M6-2026-10-06.md` (**Machbarkeit**), `BEWERTUNG-KENNUNGEN-CORE-M6-…`,
`BERICHT-AUDIT-KETTE-2026-10-07.md`, `BERICHT-KACHEL-PIN-2026-10-06.md`, `BERICHT-P01-FESTUNG-2026-10-07.md`.
**Pfade:** Warden-Kotlin relativ zu `Warden/app/src/main/java/de/ble1st/warden/`, Rust relativ zu `Warden/rust/crates/`.
**Kennzeichnung:** [belegt] = Bericht/Javadoc/Code; [Wissen] = Plattformkenntnis ohne Beleg, am Emulator zu prüfen;
[Einschätzung] = aus mehreren Belegen geschlossen.
**Aufwand:** nur KI-Stunden (Agentenlaufzeit; Opus implementiert, Sonnet testet).
**Nicht gefunden:** Ein eigener Intune-Vergleich und eine eigene Zielgruppen-/Wartbarkeitsbewertung liegen weder in
`Warden/docs/umbau/` noch in `appsuite/*.md`. Zielgruppen (§1.3) sind daher [Einschätzung], Wartbarkeit stützt sich auf
Review §3.

---

## 1. Zweck und Abgrenzung

### 1.1 Zweck

Vigil macht ein privates Android-15-Gerät (Hauptgerät Crosscall Core-M6) als Device Owner widerstandsfähig gegen
**Alltags-Schadsoftware/Stalkerware (K-B)** und **Gerät in fremder Hand (K-C)**. Gegen Staatstrojaner (K-A) wirkt es nur
mittelbar über Patches, 2G-Sperre und Neustarts (Plan §1, §5). Vigil soll von **einer Person mit KI-Unterstützung**
wartbar sein: Jede Funktion muss den Satz „ohne sie wäre das Gerät messbar schwächer“ bestehen.

### 1.2 Vigil gegenüber Warden

| Größe | Warden (vc57) | Vigil (Ziel) | Beleg Warden |
|---|---|---|---|
| Kotlin `main` | 323 Dateien, 65 908 Zeilen | ≤ 12 000 Zeilen; **Ist 35 596 gesamt / 25 812 code-only – Ziel überholt**, siehe Stand | Review §3.1 |
| Rust eigen / vendor | 16 042 / 809 674 Zeilen | 0 | Review §3.1 |
| Änderungswege | 24 → 1 Durchgang + 13 begründete Ausnahmen | 1 Durchgang, 0 Ausnahmen für Richtlinien | Review §2.2, W1 §1.3 |
| Katalog sichtbar | 87 → 26 offen + 38 eingeklappt | 26 Kern + ≤ 12 Experte, Rest gar nicht im Code | W2 §2 |
| Profile | 7 → 5 | 2 Stufen + 1 Zusatz | W1 §2.1 |
| Benachrichtigungskanäle | 16 → 4 | 3 (+1 nur falls Vordergrunddienst nötig) | W2 §4.1 |
| Prüfstellen-Codes | 24 (L1–L11) | 7 (L1–L4 + FAKTEN_UNLESBAR) | `warden-kern/src/pruefstelle/urteil.rs` |
| Wächter (`Guard`) | 28 + 3 außerhalb | 10 Pflicht + 3 optional | Review §1.4 |
| Regel-Auslöser × Aktionen | 24 × 7, freier Regel-Editor | feste Reaktionstabelle (13 Ereignisarten × 3 Aktionen) | `sentinel/RuleEngine.kt:74,153` |
| SDK-Weichen | 146 `VERSION_CODES`-Verweise, davon 134 unter API 35 | nur API 36 (heute 3 Stellen) | `grep` im Warden-Code |
| Activities | 28 + Alias | 1 (+ PIN-Seite, Kachel-Entschärfen) | Review §1.6 |

**Stand Zielgröße (09.10.2026, V-15):** Das Ziel „≤ 12 000 Zeilen Kotlin `main`“ ist mit **35 596 Zeilen
gesamt (25 812 code-only)** etwa 3× überschritten, vor allem durch `:kern` (12 481) und `:ui` (10 057). Das
Wachstum ist funktional begründet (M4–M7: Wächter, Berichte, Kiosk, Update, Sicherheit) bei hoher
Doku-Dichte; die Architektur steht (ein Änderungspfad, Modulgrenzen, Konsist grün). Der geplante `:ui`-Split
nach Bereichen (`:ui-Schutz`/`:ui-Waechter`/…) ist **zurückgestellt** – zu riskant für die parallele
Umsetzung (gleichzeitige Agenten-Arbeit an vielen Dateien; der Split träfe Modulregeln, Importe und
Konsist-Regeln auf einmal). Nichts an der Architektur wird geändert; das Ziel wird neu gefasst, sobald der
Split wieder auf dem Tisch liegt (Bericht Abschnitt 5, V-15).

**Bewusst weg:** Rust-Prüfkern mit JNI, Kotlin-Notbetrieb, Absturz-Riegel und Vektorspiegel; PC-Werkzeug
`warden-kontrolle` mit Kopplung/QR-Folge; Sentinel-Kiosk und Fremd-App-Kiosk; freier Regel-Editor; Duress-PIN-Löschen und
SIM-Notschalter-Löschen; Konfig-Import; Härtungsgrad-Score; täglicher Neustart; Funk-Auto-Aus; Berechtigungs-Auto-Reset und
-Auto-Deny; Netzprotokoll; die 19 Streich-Einträge aus Review §1.2; alle Pfade für API 26–34; Debug-Simulatoren in `main`;
Textdateien nach Projektphase (`strings_p07.xml` …).

### 1.3 Zielgruppen [Einschätzung]

1. **Primär:** der Nutzer selbst – ein Privatgerät, Device Owner per adb, kein PC im Alltag, keine Cloud (Review Kopf).
2. **Später:** technisch versierte Einzelpersonen mit erhöhtem K-B/K-C-Risiko (Stalking, Diebstahl), die adb bedienen können.
3. **Später:** Angehörige, deren Gerät der Nutzer einmal einrichtet; Bedienung danach ohne Expertenwissen (ruhige Startseite).
4. **Nicht:** Firmen-Flotten/MDM (keine Konsole, keine Fernsteuerung), Elternkontrolle (`BEWERTUNG-PLAN-FEATURES-2026-10-02.md:204`).
5. **Nicht:** Versprechen gegen Zero-Click-Implantate; grüne Wächter sind kein Unversehrtheitsnachweis (Plan §5).

---

## 2. Features

P = Pflicht (M0–M3), O = Optional (Experte oder Nutzerentscheidung), S = Später (nach M4) oder gestrichen (mit Grund).
API = niedrigste API-Stufe; alles ≤ 35 ist auf dem Core-M6 ohne Weiche verfügbar.

### 2.1 Provisioning und Device-Owner-Lebenszyklus

| Feature | P/O/S | Herkunft in Warden | Android-API | Bemerkung |
|---|---|---|---|---|
| Einrichtung per `adb install` + `dpm set-device-owner` | P | Plan §2 (Stufe 0 per adb), `docs/PROVISIONING.md` | Shell-Befehl, DO ab 21 | Gerät ohne Konten, ein Nutzer; Google-Konto erst danach (Machbarkeit C.3) |
| Device-Admin-Empfänger mit genau den benutzten Policies | P | `res/xml/device_admin.xml` | 8 (`force-lock`, `watch-login`, `disable-keyguard-features`, `disable-camera`) | Vigil-Gerüst hat `<uses-policies/>` leer – nachtragen; ohne `wipe-data`, `expire-password`, `limit-password` |
| `DeviceAdminService` als Prozess-Anker und Paket-Empfänger | P | `sentinel/WardenDeviceAdminService.kt` | 26 | `PACKAGE_ADDED/REPLACED` kommen an Manifest-Receiver nicht an [belegt, KDoc] |
| Übernahme von Warden per `transferOwnership` | O | neu; Warden ist „Einbahnstraße“ (`Warden/README.md:62-75`) | 28 [Wissen] | Vigil-Empfänger erklärt `<support-transfer-ownership/>`; Warden bräuchte einen Übergabeknopf (§7 E-1) |
| QR-Provisioning | S | `provisioning/`, `tools/qr-provisioning.sh` | 23 | nur nach Werksreset nötig; adb reicht für die Zielgruppe |
| Boot- und Update-Abgleich | P | `receiver/BootReconciliationReceiver.kt` | `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED` | nur Soll-Abgleich + Wächter-Grundlinie, kein Kiosk/Lockdown-Sonderweg |
| Einführung mit Pflichtschritten PIN → Codes → Export → Stufe | P | `ui/einfuehrung/`, W2 §3 | – | ersetzt Startseiten-Banner (Review §5.2) |
| Kein Knopf „Device Owner aufgeben“ | P | `Warden/README.md:62` | – | Rückbau = Richtlinien aus + Werksreset |

### 2.2 Richtlinien

Kern = Review §1.2 „K“, unverändert übernommen. Alle laufen über den einen Änderungspfad (§4.4).

| Feature | P/O/S | Herkunft in Warden | Android-API | Bemerkung |
|---|---|---|---|---|
| USB-Dateiübertragung sperren `usb_file_transfer` | P | `data/HardeningPolicy.kt` (:222), Review #2 | `DISALLOW_USB_FILE_TRANSFER` 18 | sperrt auch USB-Sticks (Plan §4.5a K-8) |
| USB bei Display aus sperren `usb_autolock_on_screen_off` | P | `sentinel/UsbAutoLockManager.kt` | 18 / 31 | App-Logik, nur gesperrt |
| USB-Datensignal aus `usb_data_signaling` | O (Experte) | Review #1, Plan K-4 | `setUsbDataSignalingEnabled` 31 | vorher `canUsbDataSignalingBeDisabled()`; kappt adb → L1 |
| Wechseldatenträger sperren `usb_otg` | O (Einzelschalter) | W1 §2.2 | `DISALLOW_MOUNT_PHYSICAL_MEDIA` 18 | microSD wird genutzt (W2-Nutzerentscheidung) |
| ADB/Entwickleroptionen sperren `debugging` | P | Review #4, `data/AdbRueckweg.kt` | `DISALLOW_DEBUGGING_FEATURES` 18 | L1 mit Bestätigungswort; Aufheben stellt adb nicht wieder her |
| Werksreset in Einstellungen sperren `factory_reset` | P | Review #8 | `DISALLOW_FACTORY_RESET` 21 | L1-Trio |
| Abgesicherter Modus sperren `safe_boot` | O (Experte) | Review #9 | `DISALLOW_SAFE_BOOT` 23 | Trio wäre vollständig → Codes + frischer Export |
| FRP-Richtlinie `frp_policy` | P (nur mit Konto) | `PolicyProfiles.wirksam`, Machbarkeit C.3 | `setFactoryResetProtectionPolicy` 30 | ohne Google-Konto wirkungslos, Stufe lässt sie dann aus |
| Sideload sperren `unknown_sources` | P | Review #42 | `DISALLOW_INSTALL_UNKNOWN_SOURCES` 26 | Selbstupdate unberührt (DO-Session) [belegt, L7-KDoc] |
| Zero-Trust: neue Apps pausieren `app_allowlist_suspension` | P (Festung) | `sentinel/AppAllowlistGuardManager.kt` | `setPackagesSuspended` 24 | Freigabe nur mit frischer PIN; L3 schützt Notfall-Pakete |
| Installations-/Deinstallations-/App-Steuerungs-Sperre | S (gestrichen) | Plan P-03, `pruefstelle/l07_update.rs` | `DISALLOW_INSTALL_APPS` 18 | sperrt auch den DO → Selbstupdate tot [belegt, Javadoc 15] |
| Berechtigungs-Auto-Deny | S (gestrichen) | Plan O-01 (Empfehlung „nicht“), Review #48 | `setPermissionPolicy` 23 | Alltagskosten, Notfall-App bleibt stumm |
| Berechtigungs-Rücknahme bei Verdacht `permission_guard` | O | `sentinel/PermissionGuardManager.kt` | `setPermissionGrantState` 23 | in Vigil Teil der App-Prüfung (§2.3); Sensor-Rechte nie erteilen (ab targetSdk 35 `SecurityException`, API Tab. B) |
| Tastatur-/Bedienungshilfen-Freigabe `accessibility_ime_allowlist` | P (Festung) | `data/InputAllowlist.kt`, `data/EingabeFreigabe.kt` | `setPermittedInputMethods`/`…AccessibilityServices` 21 | System-IMEs immer erlaubt (`FLAG_SYSTEM`); Gboard am Core-M6 ist System-App [belegt, Inventur M6-03] |
| Nutzer-CA-Wächter `user_ca_watch` + Anmeldedaten sperren `credentials` | P | `sentinel/UserCaWatch.kt`, Review #12/#16 | `getInstalledCaCerts` 21, `DISALLOW_CONFIG_CREDENTIALS` 18 | – |
| 2G sperren `cellular_2g` | P (Festung) | Review #19, Machbarkeit #16 | `DISALLOW_CELLULAR_2G` 34 | Notrufe ausgenommen [belegt, Javadoc]; Modem-Fähigkeit am Core-M6 gelb |
| Diebstahl-Sperre `lockscreen_lockdown` | P | `sentinel/LockscreenLockdownManager.kt:47-55`, Plan P-06 | `DISALLOW_AIRPLANE_MODE`/`CONFIG_LOCATION` 28, `CONFIG_WIFI`/`CONFIG_BLUETOOTH` 18, `CONFIG_TETHERING` 21, `CHANGE_WIFI_STATE` 33, `CONFIG_MOBILE_NETWORKS` 21 | nur gesperrt, Besitzliste wie WD-04; entsperrt alles frei |
| Dauerhafte WLAN-/BT-Schalter-Sperre `wifi_state`, `bluetooth` | S (gestrichen) | Plan P-06 Punkt 2, `sentinel/NetzwegWaechter.kt` | 33 / 26 | erzwang L5 + Netzweg-Wächter + Sonderweg NETZWEG; Diebstahl-Sperre deckt den Diebstahlfall |
| Bluetooth-Teilen sperren `bluetooth_sharing` | P | Review #22 | `DISALLOW_BLUETOOTH_SHARING` 26 | – |
| DHCP-Hostname unterdrücken `dhcp_hostname` | P | Plan O-05, `data/HardeningManager.kt:537` | `setSendDhcpHostnameRestriction` **35** | Rücklesen nur asynchron |
| Mindest-WLAN-Sicherheit `wifi_min_security` | O (Zusatz Unterwegs) | W1 §2.1 (Reise-Zusatz) | `setMinimumRequiredWifiSecurityLevel` 33 | – |
| Privates DNS erzwingen | O (Experte) | Review #36/#37 | `setGlobalPrivateDnsModeSpecifiedHost` 29 | `@WorkerThread`, Anbieter-Ausfall = kein Netz |
| Standort erzwingen aus `location_enforce` | O (Experte) | Plan O-05, Review #61 | `setLocationEnabled` 30 | in Warden Festung; kostet Navigation (§7 E-6) |
| Gastnutzer sperren `add_user` | P | Review #62 | `DISALLOW_ADD_USER` 18 | hält Security-Log-Affiliation einfach |
| Inhaltsvorschläge / Nearby-Streaming aus | P | Plan O-06 | `DISALLOW_CONTENT_SUGGESTIONS` 29, `setNearby…StreamingPolicy` 31 | ohne Alltagskosten |
| Kamera sperren `camera_dpm` | O (Kachel/Zusatz) | Review #58 | `setCameraDisabled` 14 | Anlass-Schalter |
| Benachrichtigungsinhalte am Sperrbildschirm aus | P | Review #73 | Keyguard-Bit `UNREDACTED_NOTIFICATIONS` 21 | – |
| Biometrie am Sperrbildschirm aus, kurze Strong-Auth-Frist | O (Zusatz Unterwegs) | W1 §2.1 (Grenz-Zusatz) | Keyguard-Bit `BIOMETRICS` 28, `setRequiredStrongAuthTimeout` 26 | – |
| Sicherheitsprotokoll `security_logging` | P | Review #76, `data/SecurityLogStore.kt` | `setSecurityLoggingEnabled` 24, Tags bis 35 | Quelle des Sicherheitsalarms |
| Passwortkomplexität | O | Review #70/#81 (zwei Wege) | `setRequiredPasswordComplexity` 31 | nur dieser eine Weg; L6 nur falls gewählt |
| Systemupdate-Richtlinie `system_updates` | P | `data/SystemUpdatePolicyManager.kt` | `setSystemUpdatePolicy` 23 | Wirkung auf Crosscall-FOTA offen (M6-15) |
| Common-Criteria-Modus, MTE, UWB, Gesichtsentsperrung, Passwortablauf, Mikrofon stumm, Flugmodus dauerhaft u. a. | S (gestrichen) | Review §1.2, Spalte S (19 Einträge) | – | am Core-M6 wirkungslos, doppelt oder gegen den Alltag |

### 2.3 Wächter

| Feature | P/O/S | Herkunft in Warden | Android-API | Bemerkung |
|---|---|---|---|---|
| Bedienungshilfen neu/aktiv | P | `sentinel/AccessibilityWatch.kt` | `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` | Gefahr |
| Zugriffe: Benachrichtigungszugriff, Geräteadmin, Autofill, **Overlay** | P | `sentinel/AccessWatch.kt`, Plan P-04, Review §6 | `enabled_notification_listeners` (`@Readable`), `getAutofillServiceComponentName` 28, `unsafeCheckOpNoThrow` 29 | Overlay aus Stufe 3 B („lohnt“), ohne eigenen Kanal |
| ADB an | P | `sentinel/AdbWatch.kt` | `Settings.Global.ADB_ENABLED` | nach Einrichtung Gefahr, davor Hinweis |
| Nutzer-CA neu | P | `sentinel/UserCaWatch.kt` | `getInstalledCaCerts` 21 | Gefahr |
| Displaysperre entfernt/geschwächt | P | `sentinel/ScreenLockWatch.kt`, Plan P-07 #4 | `onPasswordChanged` (watch/limit), `isDeviceSecure` 23 | Gefahr / Warnung |
| Konten | P | `sentinel/AccountWatch.kt` | `addOnAccountsUpdatedListener` 26 | Gefahr nur bei Google-Konto weg mit FRP |
| Biometrie neu eingelernt | P | `sentinel/BiometricWatch.kt` (Plan A2) | Keystore `setInvalidatedByBiometricEnrollment` 24 | Kanarienschlüssel im TEE (kein StrongBox) |
| Sicherheitsprotokoll-Alarm | P | `sentinel/SecurityLogAlarm.kt` | `retrieveSecurityLogs` 24, `TAG_BACKUP_SERVICE_TOGGLED` 35 | Boot-Prüfzustand = Zustand, nicht Ausfall (W2 §1.2) |
| Soll-Abgleich | P | `sentinel/PolicyDriftGuard.kt` | Rücklesen je Richtlinie | Reparatur nur über den Änderungspfad, Herkunft ABGLEICH |
| App-Prüfung bei Installation/Update (Installer-Quelle, Startsymbol, neue Rechte) | P | `data/AppScanner.kt`, `WardenDeviceAdminService.checkRequestedPermissions`, Review §6 | `getInstallSourceInfo` 30, `getPackageSource` 33, `getUpdateOwnerPackageName` 34 | ersetzt Scanner-Seite + Berechtigungs-Wächter + Installer-Wächter |
| Abgesicherter Modus / unerwarteter Neustart | O | `sentinel/SafeModeWatch.kt`, `RebootWatch.kt` (Plan A3/A4) | `BOOT_COUNT`, `TAG_OS_SHUTDOWN` | nur Hinweis im Wochenbericht |
| Datenträger | O | `sentinel/MediaWatch.kt` | `registerStorageVolumeCallback` 30 | microSD in Nutzung → Warnung nur gesperrt |
| Uhr (Hochwassermarke) | O | `sentinel/ClockWatch.kt`, Plan E-27 | `currentNetworkTimeClock` 33 | Marke für Export-Frische auch ohne Wächter Pflicht |
| Kiosk, SIM-Notschalter, Standard-App, Kennungen, Funk-Auto-Aus, Auto-Reset, Kontroll-PC, Prüfkern, Ausweg | S (gestrichen) | Review §1.4 (E/S) | – | Kiosk/SIM: Löschpfad und Aussperrgefahr; Ausweg wird Zustand der PIN-Seite; Prüfkern entfällt mit Rust |

### 2.4 Profile

| Feature | P/O/S | Herkunft in Warden | Android-API | Bemerkung |
|---|---|---|---|---|
| Stufe **Alltag** = Warden-„Produktiv“ (13 + `debugging`, `factory_reset`, `frp_policy`) | P | `data/PolicyProfiles.kt`, Plan §3.1 | – | nach der Einrichtung gibt es keinen PC-Alltag; Einrichtungsphase = keine Stufe |
| Stufe **Festung** = Alltag + Kern-Rest (Zero-Trust, Eingabe-Freigabe, 2G, CA, Neustart, Selbstschutz, Updates) | P | Plan §3.1, Review §1.2 (Kern 26) | – | Zielzustand; Wechsel nach unten zeigt Diff + PIN |
| Zusatz **Unterwegs** (= Reise + Grenzübertritt: WLAN-Mindestsicherheit, Strong-Auth-Frist, Biometrie aus, Kamera aus, Sperrbildschirm-Kürzel aus) | O | W1 §2.1 `REISE_ZUSATZ`, `GRENZ_ZUSATZ` | – | nur additiv; Aus schaltet nur seine IDs außerhalb der Stufe ab |
| Einzelschalter außerhalb jeder Stufe (`forensik_schutz`, `usb_otg`) | P | W1 §2.2 `EINZELSCHALTER` | – | Stufenwechsel ändert sie nie |
| Eigene Profile, Altvorlagen, Kiosk-Strenge im Profil | S (gestrichen) | W1 §2.1/§2.3 | – | Fußangel „Altvorlage baut Festung ab“ |

### 2.5 Reaktionen

| Feature | P/O/S | Herkunft in Warden | Android-API | Bemerkung |
|---|---|---|---|---|
| Meldestufen HINWEIS / WARNUNG / GEFAHR | P | `sentinel/WaechterMeldungen.kt:19`, Review §4.2 | – | Hinweis ohne Benachrichtigung, nur Wochenbericht |
| Sofort sperren | P | `HardeningManager.lockNow` | `lockNow` 8 (`force-lock`) | Reaktion auf Gefahr-Ereignisse wählbar |
| Neustart in BFU (Forensik-Schutz: USB-Daten bei Sperre) | P | Plan A1, `sentinel/RegelNeustart.kt`, `ForensikZubehoer.kt` | `reboot` 24 (nur DO) | nur AFU, max. 1×/10 min, vertrautes AOA-Zubehör ausgenommen, 3-s-Wartezeit |
| Neustart nach Inaktivität | P | `sentinel/InactivityRebootManager.kt` | `reboot` 24, `setAndAllowWhileIdle` 23 | ein einziger Neustart-Weg mit Anruf-Regel (Review §7.1 Nr. 5) |
| Fehlversuchs-Schutz → Neustart (nicht Löschen) | P | `data/LoginWatchdog.kt` | `onPasswordFailed` (`watch-login`) | – |
| Löschen (Duress-PIN, SIM-Notschalter, Fehlversuche) | S (gestrichen) | `security/DeviceWipe.kt`, `sentinel/SimKillswitch.kt` | `wipeDevice` 34 | keine Löschkaskaden; frühestens nach M4 mit Nutzer-Go |
| WLAN/BT aus, Profil anwenden, Kiosk als Reaktion | S (gestrichen) | `RuleEngine.ActionType` | – | Doppelungen (Review §1.5) |

### 2.6 Audit / Protokoll

| Feature | P/O/S | Herkunft in Warden | Android-API | Bemerkung |
|---|---|---|---|---|
| Protokollkette (Laufnummer, SHA-256-Vorgänger, HMAC) mit `fsync` vor Kettenkopf | P | `data/AuditLog.kt:285`, `data/JsonLinesStore.kt:33`, `BERICHT-AUDIT-KETTE-2026-10-07.md` | Keystore-HMAC (TEE) 23 | Lesen toleriert Null-Bytes am Ende als „Abbruch“, nicht „Manipulation“ |
| Sicherheitsprotokoll-Speicher inkl. Vor-Neustart-Logs | P | `data/SecurityLogStore.kt` | `retrievePreRebootSecurityLogs` 24 | ratenbegrenzt; `null` wenn nicht unterstützt |
| Export (Protokoll + Lagebericht) per SAF | P | `data/LogExporter.kt`, Reife S3 | SAF 19 | Erinnerung monatlich; Export-Frische gilt für L1 |
| Wochenbericht mit „Hinweise der Woche“ | P | `data/SecurityReport.kt:85`, W2 §4.3 | – | einzige Sammelstelle für Hinweise |
| Absturz-/ANR-Gründe beim Start | P | `data/AppExitDiagnose.kt`, Reife S1 | `getHistoricalProcessExitReasons` 30 | Grund, Zeit, versionCode – ohne Stacktrace |
| Netzprotokoll | S (gestrichen) | Review #35 | `setNetworkLoggingEnabled` 26 | ohne Auswerter nur Datensammlung |

### 2.7 Notfall / Rückweg

| Feature | P/O/S | Herkunft in Warden | Android-API | Bemerkung |
|---|---|---|---|---|
| Vigil-PIN + 5 Wiederherstellungscodes (+ Class-3-Biometrie) | P | `security/PinManager.kt` (PBKDF2 + Keystore-Pfeffer), `security/RecoveryCodes.kt` | Keystore 23, `BiometricPrompt` (AndroidX) | zweite Schranke neben der Gerätesperre (§7 E-3) |
| Prüfung „mindestens ein prüfbarer Ausstieg“ (L2) | P | `pruefstelle/mod.rs` `ausstiege` | – | PIN + Speicher lesbar, Codes ≥ 1, Biometrie, Displaysperre-Notweg |
| Bestätigungswort für Aussperr-Richtlinien (L1) | P | `pruefstelle/l01_adb.rs`, `l01_trio.rs` | – | Trio nur mit Codes und Export ≤ 7 Tage |
| adb-Rückweg-Hinweis nach Aufheben der ADB-Sperre | P | `data/AdbRueckweg.kt` | – | Entwickleroptionen bleiben aus, Weg erklären |
| Notbetrieb bei Kern-Ausfall | S (entfällt) | `policy/GateNotbetrieb.kt`, `nativecore/AbsturzRiegel.kt` | – | ohne zweiten Kern gibt es keinen zweiten Pfad; Fehler beim Faktenlesen = Verschärfung verweigern |
| Werksreset per Recovery als letzter Ausweg | P (Doku) | Inventur M6-11 | – | Tastenkombination am Core-M6 vor Einsatz belegen |

### 2.8 Selbstschutz

| Feature | P/O/S | Herkunft in Warden | Android-API | Bemerkung |
|---|---|---|---|---|
| Selbstschutz (Beenden/Daten löschen/Deinstallieren gesperrt) | P (Festung) | `data/SelfProtection.kt` | `setUserControlDisabledPackages` 30, `setUninstallBlocked` 21 | – |
| Kein App-Backup | P | `AndroidManifest.xml:60-62` | `allowBackup=false`, `dataExtractionRules` 31 | im Vigil-Gerüst schon so |
| Backup-Dienst-Status anzeigen | P | Plan P-07 #6 | `isBackupServiceEnabled` 26 | DO-Setzen schaltet Backup dauerhaft ab [belegt] |
| Sichere Fenster | P | `ui/ThemedActivity.kt:85`, `SichereFenster.kt:51` | `FLAG_SECURE` 1, `setHideOverlayWindows` 31, `setAccessibilityDataSensitive` 34 | Compose-Dialoge erben |
| Debug-Trennung: Simulatoren nur in `src/debug` | P | Review §3.1 (340 Zeilen in `main`) | – | Release-APK per `apkanalyzer` prüfen |
| Signatur-Selbstprüfung im Release | P | `data/SelfIntegrity.kt` | `GET_SIGNING_CERTIFICATES` 28 | eigener Vigil-Schlüssel (§7 E-9) |

### 2.9 Update / Release

| Feature | P/O/S | Herkunft in Warden | Android-API | Bemerkung |
|---|---|---|---|---|
| Selbstupdate aus Datei (SAF; microSD) | P | `data/SelfUpdater.kt` | `PackageInstaller` 21, `setRequireUserAction` 31 | gleiches Paket, identisches Zertifikat, kein Downgrade, SHA-256 zweimal |
| Release-Ablauf: Signaturpflicht, Tag, CHANGELOG, SHA256SUMS, R8-Mapping archivieren | P | `tools/release-nachbereitung.sh`, Reife B4 | – | Build bricht ohne Schlüssel ab |
| Android-16-Abgleich Advanced Protection | S | Plan P-02 | `AdvancedProtectionManager` **36** | nur Lesen + Callback; Setter gibt es nicht |
| Automatische Zeit als gesperrte Policy | S | `HardeningManager.kt:652` | `setAutoTimePolicy` **36** | bis dahin `setAutoTimeEnabled` 30 |

---

## 3. Themen / Bausteine

**Device-Owner-Modell.** Vigil ist ausschließlich Device Owner eines voll verwalteten Geräts mit einem Nutzer; Profile Owner,
Arbeitsprofil und Nicht-DO-Betrieb gibt es nicht (Warden hatte dafür `dienstNoetig`-Zweige). Als DO setzt Vigil
Nutzer-Restriktionen global, ist von Akku-Optimierungen ausgenommen und wird vom System über `DeviceAdminService` dauerhaft
gebunden. Die Rolle ist eine Einbahnstraße: kein Abgabeknopf, Rückbau nur über Richtlinien-aus und Werksreset; optional
`transferOwnership` als einziger geplanter Übergabeweg (von Warden zu Vigil). Android 15 setzt unter DO selbst
`DISALLOW_ADD_PRIVATE_PROFILE` – Vigil zeigt das nur an (API K-2).

**Regelauswertung (Prüfstelle).** Eine reine, deterministische Funktion `bewerten(Anfrage, Fakten) → Urteil` in reinem
Kotlin (Modul `:kern`, ohne Android). Übernommen wird die Semantik von Warden L1 (Trio, ADB-Wort), L2 (Ausstiege),
L3 (kritische Pakete inkl. Notfall/SOS), L4 (System-IME in der Freigabe) und die Grundregeln: Lockerung immer
ERLAUBEN, unlesbarer Fakt bei Verschärfung VERWEIGERN, Urteil ≠ ERLAUBEN nennt nur aussperr-relevante IDs
(`pruefstelle/mod.rs:15-18`). L5, L7–L11 entfallen, weil ihre Auslöser (Netzweg-Schalter, Installationssperre, Uhr-Sperre,
Löschaktionen, Auto-Deny) in Vigil gar nicht existieren; L7 und L9 werden Strukturinvarianten mit Test statt Regeln.

**Zustandsmaschine.** Gerätezustand: `UNVERWALTET → EINGERICHTET (DO, keine Stufe) → ALLTAG ⇄ FESTUNG`, orthogonal dazu
`Zusatz Unterwegs an/aus` und die Einzelschalter. Bildschirmzustand: `ENTSPERRT ⇄ GESPERRT (AFU)`, nach Neustart `BFU`;
Diebstahl-Sperre, USB-Sperre und Forensik-Neustart hängen nur an diesem zweiten Automaten. Übergänge nach oben brauchen
ggf. Wort (L1), nach unten immer einen PIN-Nachweis über genau die Diff-IDs. Der Soll-Zustand (IDs + Werte) ist die eine
Wahrheit; Rücklesen vergleicht dagegen.

**Benachrichtigungen.** Drei Kanäle: Gefahr (HIGH), Warnung (DEFAULT), Bericht (LOW); Hinweise erzeugen keine
Benachrichtigung. Kanäle werden an genau einer Stelle angelegt (`meldung/Kanaele.kt`, Quelltext-Test wie Warden
`W2KanaeleTest`). „Ausfall“ (technisch gescheitert) und „Zustand“ (z. B. keine Codes, Boot-Prüfzustand) sind getrennte
Typen; nur Ausfälle färben die Startseite (Review §4.2 Nr. 1). Ein vierter Kanal (MIN, Dauerdienst) entsteht nur, falls
sich `DeviceAdminService` allein als unzuverlässig erweist (§7 E-4).

**PIN/Biometrie-Nachweis.** Jede Abschwächung braucht einen `PinNachweis`: ausgestellt nur von `FrischePin` nach Eingabe von
PIN oder Class-3-Biometrie, höchstens 30 s alt, ungültig nach Display-aus oder Hintergrund, einmalig, an die Menge der
abzuschaltenden IDs gebunden (`security/FrischePin.kt:212-295`). Eine offene Sitzung ist nie ein Nachweis – genau diese
Verwechslung war die Kachel-Lücke. PIN-Speicher: PBKDF2 mit Iterationszahl im Eintrag, gepfeffert per nicht
exportierbarem Keystore-HMAC (TEE), Fehlversuchs-Drosselung mit `elapsedRealtime` und Wanduhr.

**Persistenz.** Zwei Arten: (1) Zustand (Soll, Stufe, Einstellungen, Freigabelisten) in einem kleinen typisierten Speicher
über `SharedPreferences.commit()` bzw. DataStore mit synchronem Abschluss vor jeder DPM-Wirkung; (2) Protokolle als
JSON-Lines mit `fsync`. Alles in Credential-Protected Storage; nur ein Boot-Merker (BFU-Neustart-Sperre) liegt
Device-Protected. Ein Schema-Feld `v` je Datei, Migrationen nur additiv; unbekannte Enum-Werte werden gelesen, nicht
verworfen (Warden-Falle `AuditEventType`, `data/AuditLog.kt:14`).

**Protokollkette.** Jede Zeile: `n`, Zeit (Wand + `elapsedRealtime`), Typ, Text, `prev` (SHA-256 der Vorzeile), `mac`
(HMAC-SHA256, Keystore). Reihenfolge: Zeile schreiben → `fsync` → Kopf (`last_n`, `last_mac`) mit `commit()`. Die
SHA-Kette ist am PC ohne Schlüssel prüfbar (Kontinuität), der HMAC nur am Gerät (Echtheit) – seit N13 (16.10.2026) belegt `tools/protokoll-pruefen` die Echtheit auch am PC über den exportierten öffentlichen Schlüssel und seine Attestierungskette (`schluessel.json`). Kürzung schreibt eine
signierte Kürzungszeile; Lücken nach Stromausfall erscheinen als „Abbruch erkannt“ (Warnung), nicht als Manipulation.

**Test-Strategie.** Vier Ebenen: (a) `:kern` als JVM-Tests mit Testvektoren (JSON) und Eigenschaftstests (Lockerung ⇒
ERLAUBEN; Urteil-IDs ⊆ relevant; Monotonie); (b) Architekturtests als Quelltext-Scan (§5b); (c) Robolectric für
Empfänger, Kanäle und Compose-Seiten; (d) Emulator API 35 (`google_apis`, wie Core-M6) und API 36. Der Emulator hat
standardmäßig **keine Displaysperre** (`isDeviceSecure = false`): Vigil-PIN, Änderungspfad, Profile und die meisten
Wächter sind davon unabhängig und laufen im Snapshot `vigil-do-basis`; Displaysperre-, Biometrie-, Fehlversuchs- und
Diebstahl-Sperre-Fälle laufen in einem zweiten Snapshot `vigil-do-gesperrt` mit per `adb shell locksettings` gesetzter
Test-Sperre. USB-, Paket- und Zeit-Ereignisse kommen über Debug-Simulatoren (nur `src/debug`). Ein `emu kill` ist ein
Stromausfall – genau der Test für die Protokollkette. `tools/emulator.sh start` lädt keinen Snapshot, nur `reset`.

---

## 4. Grober Code

### 4.1 Module und Pakete

```
vigil/
├─ kern/                         Gradle-Modul :kern  (Kotlin/JVM, keine Android-Abhängigkeit)
│  └─ de.ble1st.vigil.kern
│     ├─ modell/                 Richtlinie, Profil, Ereignis, Urteil, Regel, Stufe
│     ├─ katalog/                Katalog (IDs, Ebenen), Profile (Stufen, Zusatz)
│     ├─ pruefstelle/            Pruefstelle, Fakten, Anfrage, Regeln L1–L4
│     ├─ plan/                   Diff Vorher/Nachher, Auftrag → Schritte (rein)
│     ├─ reaktion/               Reaktionstabelle Ereignis → Stufe + Aktion
│     └─ protokoll/              Zeilenformat, Kettenprüfung (ohne Schlüssel)
└─ app/                          Gradle-Modul :app  (Android)
   └─ de.ble1st.vigil
      ├─ VigilApp.kt             Abhängigkeiten von Hand verdrahtet (kein DI-Framework)
      ├─ geraet/                 DpmGeraet (einzige DPM-Setter), Massnahmen, FaktenSammler
      ├─ aenderung/              Aenderungen (der eine Pfad)
      ├─ sicherheit/             VigilPin, FrischePin, Wiederherstellungscodes, Schluessel
      ├─ daten/                  Zustandsspeicher, Soll, ProtokollDatei (fsync), Export
      ├─ waechter/               Waechter + 10 Implementierungen, SollAbgleich
      ├─ dienst/                 VigilAdminReceiver, VigilAdminService, Empfaenger, Arbeit
      ├─ meldung/                Kanaele (3), Melder, Wochenbericht
      ├─ update/                 Selbstupdate, Integritaet
      └─ ui/                     start, richtlinien, meldungen, protokoll, einstellungen, pin, kachel
```

### 4.2 Datenmodell (`:kern`)

```kotlin
// kern/modell/Richtlinie.kt
enum class Risiko { EMPFOHLEN, KOMFORTVERLUST, AUSSPERRGEFAHR }
enum class Ebene { KERN, EXPERTE }
enum class Wirkungsart { RESTRIKTION, KEYGUARD_BIT, DPM_METHODE, APP_LOGIK }

data class Richtlinie(
    val id: String,                 // stabil, nie umbenennen (Soll, Export)
    val wirkung: Wirkungsart,       // die konkrete DPM-Zuordnung liegt in app/geraet/Massnahmen
    val risiko: Risiko,
    val ebene: Ebene,
    val aussperrRelevant: Boolean = false,  // Prüfstelle muss gefragt werden
    val brauchtFeature: String? = null,     // z. B. "android.hardware.telephony" für 2G
)

data class Profil(val id: String, val ids: Set<String>, val art: Art) {
    enum class Art { STUFE, ZUSATZ }        // Stufe = Zielzustand, Zusatz = nur additiv
}

// kern/modell/Ereignis.kt
enum class Stufe { HINWEIS, WARNUNG, GEFAHR }
enum class EreignisArt {
    BEDIENUNGSHILFE_NEU, ZUGRIFF_NEU, OVERLAY_NEU, ADB_AN, NUTZER_CA_NEU, DISPLAYSPERRE_SCHWAECHER,
    KONTO_GEAENDERT, BIOMETRIE_NEU, USB_BEI_SPERRE, FEHLVERSUCHE, APP_AUFFAELLIG, SOLL_ABWEICHUNG,
    SICHERHEITSPROTOKOLL,
}
data class Ereignis(
    val art: EreignisArt,
    val stufe: Stufe,
    val zeitWandMs: Long,
    val zeitLaufMs: Long,           // elapsedRealtime, für Entprellung
    val betreff: String,            // Paket, ID oder Kurztext – nie Kennungen/Geheimnisse
    val gesperrt: Boolean,          // Gerät war gesperrt
)

// kern/modell/Regel.kt – feste Reaktionsregel (ersetzt den Regel-Editor)
enum class Aktion { MELDEN, SPERREN, NEUSTART_BFU }
data class Regel(val art: EreignisArt, val aktion: Aktion, val nurGesperrt: Boolean, val waehlbar: Set<Aktion>)

// kern/modell/Urteil.kt
enum class Code { L1_TRIO_KEINE_CODES, L1_TRIO_EXPORT_ALT, L1_WORT, L2_ZU_WENIG_AUSSTIEGE, L3_KRITISCHES_PAKET,
    L4_KEINE_SYSTEM_IME, FAKTEN_UNLESBAR }
sealed interface Urteil {
    data object Erlauben : Urteil
    data class Bestaetigen(val codes: Set<Code>, val ids: Set<String>, val wort: Boolean) : Urteil
    data class Verweigern(val codes: Set<Code>, val ids: Set<String>) : Urteil
}
```

### 4.3 Zentrale Klassen (Skelette)

```kotlin
// 1  kern/pruefstelle/Pruefstelle.kt
object Pruefstelle {
    /** Rein und deterministisch; Lockerung ⇒ Erlauben, unlesbarer Fakt bei Verschärfung ⇒ Verweigern. */
    fun bewerten(anfrage: Anfrage, fakten: Fakten): Urteil
}
sealed interface Anfrage {
    data class Richtlinien(val vorher: Set<String>, val nachher: Set<String>, val zielmenge: Boolean) : Anfrage
    data class PaketePausieren(val pakete: Set<String>) : Anfrage
}
fun interface Pruefregel { fun pruefen(a: Anfrage, f: Fakten): Befund? }   // L1…L4, je eine Datei

// 2  kern/plan/Plan.kt
object Plan {
    /** Auftrag + Ist → Schritte (erst aus, dann ein); Stufe = Zielzustand, Zusatz additiv, Einzelschalter unberührt. */
    fun schritte(auftrag: Auftrag, ist: Set<String>, unterstuetzt: Set<String>): Schritte
}

// 3  app/geraet/Geraet.kt – der einzige Weg zum DevicePolicyManager
interface Geraet {
    fun istDeviceOwner(): Boolean
    fun unterstuetzt(): Set<String>                       // Katalog-IDs mit Hardware/Plattform
    fun ist(id: String): Boolean?                         // Rücklesen; null = nicht lesbar
    fun setzen(id: String, an: Boolean): Result<Unit>     // nur von Aenderungen aufgerufen
    fun pakete(pakete: Set<String>, pausiert: Boolean): Set<String>  // Rückgabe: nicht umgestellt
    fun sperrenJetzt(): Result<Unit>
    fun neustart(): Result<Unit>                          // wirft nie; Anruf ⇒ Failure(AnrufLaeuft)
}
class DpmGeraet(ctx: Context, admin: ComponentName) : Geraet   // Massnahmen-Tabelle id → Setter/Getter

// 4  app/aenderung/Aenderungen.kt – der eine Änderungspfad (§4.4)
class Aenderungen(
    private val geraet: Geraet, private val fakten: () -> Fakten,
    private val pin: FrischePin, private val soll: SollSpeicher, private val protokoll: Protokoll,
) {
    fun ausfuehren(auftrag: Auftrag, freigabe: Freigabe = Freigabe.KEINE): Ergebnis
}

// 5  app/sicherheit/FrischePin.kt
class FrischePin(private val uhr: Uhr) {
    fun bestaetigt(art: Nachweisart)                       // nach PIN/Class-3-Biometrie
    fun verfallen()                                        // Display aus, Hintergrund
    fun nachweis(umfang: Set<String>): PinNachweis?        // ≤ 30 s, gleiche Epoche
    fun einloesen(n: PinNachweis, benoetigt: Set<String>): Boolean  // einmalig, Umfang deckt
}

// 6  app/daten/Protokoll.kt
class Protokoll(private val datei: ProtokollDatei, private val mac: MacSchluessel) {
    @Synchronized fun schreiben(typ: ProtokollTyp, text: String)   // Zeile + fsync, dann Kopf commit()
    fun pruefen(): Kettenstand                                      // INTAKT | ABBRUCH(n) | BRUCH(n)
}

// 7  app/waechter/Waechter.kt
interface Waechter {
    val id: WaechterId
    fun grundlinie(ctx: Context)                           // erster Lauf: kein Alarm
    fun pruefen(ctx: Context): List<Ereignis>              // idempotent; auch aus dem 6-h-Abgleich
}

// 8  app/waechter/SollAbgleich.kt
class SollAbgleich(private val geraet: Geraet, private val aenderungen: Aenderungen) : Waechter
//    Abweichung ⇒ Ereignis SOLL_ABWEICHUNG + Auftrag(Herkunft.ABGLEICH) – darf nur einschalten

// 9  app/reaktion/Reaktionen.kt
class Reaktionen(private val tabelle: Reaktionstabelle, private val geraet: Geraet,
                 private val melder: Melder, private val protokoll: Protokoll) {
    fun behandeln(e: Ereignis)                             // Protokoll → Melder → ggf. sperren/neustart
}

// 10 app/meldung/Melder.kt
class Melder(private val kanaele: Kanaele) {
    fun melden(e: Ereignis)                                // HINWEIS ⇒ nur Wochenbericht
    fun ausfall(w: WaechterId, grund: String)              // technischer Ausfall ⇒ Warnung
    fun zustand(w: WaechterId, text: String)               // nur Karte, nie Benachrichtigung
}

// 11 app/dienst/VigilAdminService.kt
class VigilAdminService : DeviceAdminService() {
    // registriert SCREEN_ON/OFF, USER_PRESENT, USB_STATE, PACKAGE_ADDED/REPLACED dynamisch
}

// 12 app/update/Selbstupdate.kt
class Selbstupdate(private val ctx: Context, private val integritaet: Integritaet) {
    fun pruefen(uri: Uri): Kandidat                        // Paket, Zertifikat, versionCode, SHA-256
    fun installieren(k: Kandidat): Result<Unit>            // DO-Session, Prüfung erneut direkt davor
}
```

### 4.4 Der eine Änderungspfad

```kotlin
// app/aenderung/Auftrag.kt
enum class Herkunft(val darfAbschwaechen: Boolean, val dialog: Boolean) {
    OBERFLAECHE(true, true), KACHEL(true, false), ABGLEICH(false, false), REAKTION(false, false)
}
sealed interface Auftrag {
    val herkunft: Herkunft
    data class Einzeln(val id: String, val an: Boolean, override val herkunft: Herkunft) : Auftrag
    data class Stufe(val stufe: String, override val herkunft: Herkunft) : Auftrag          // Alltag | Festung
    data class Zusatz(val an: Boolean, override val herkunft: Herkunft) : Auftrag            // Unterwegs
    data class Pakete(val pakete: Set<String>, val pausieren: Boolean, override val herkunft: Herkunft) : Auftrag
    data class Freigabeliste(val liste: Liste, val neu: Set<String>, override val herkunft: Herkunft) : Auftrag
}
data class Freigabe(val nachweis: PinNachweis? = null, val bestaetigt: Set<Code> = emptySet(), val wort: Boolean = false)
sealed interface Ergebnis {
    data class Erledigt(val schritte: List<Schritt>) : Ergebnis
    data class BrauchtBestaetigung(val urteil: Urteil.Bestaetigen) : Ergebnis
    data class BrauchtFrischePin(val ids: Set<String>) : Ergebnis
    data class Verweigert(val grund: String, val urteil: Urteil.Verweigern? = null) : Ergebnis
}

fun ausfuehren(auftrag: Auftrag, freigabe: Freigabe): Ergebnis {
    val ist = soll.ist()                                         // ein Schnappschuss
    val s = Plan.schritte(auftrag, ist, geraet.unterstuetzt())   // 1 Plan (rein, :kern)
    if (s.aus.isNotEmpty() && !auftrag.herkunft.darfAbschwaechen)
        return verweigert(auftrag, "${auftrag.herkunft} schwächt nie ab")
    if (s.braucheUrteil) {                                       // 2 Prüfstelle zum Ausführungszeitpunkt
        val f = runCatching(fakten).getOrElse { return verweigert(auftrag, "Fakten unlesbar") }
        when (val u = Pruefstelle.bewerten(s.anfrage, f)) {
            is Urteil.Verweigern -> return Ergebnis.Verweigert("Prüfstelle", u).also { protokolliere(auftrag, u) }
            is Urteil.Bestaetigen -> if (!auftrag.herkunft.dialog || !freigabe.deckt(u)) return Ergebnis.BrauchtBestaetigung(u)
            Urteil.Erlauben -> Unit
        }
    }
    if (s.aus.isNotEmpty()) {                                    // 3 PIN-Nachweis deckt genau die Diff-IDs
        val n = freigabe.nachweis
        if (n == null || !pin.einloesen(n, s.aus)) return Ergebnis.BrauchtFrischePin(s.aus).also { protokolliere(auftrag, it) }
    }
    soll.vormerken(s)                                            // 4 Soll vor der Wirkung (commit)
    val ergebnisse = s.alle.map { Schritt(it, geraet.setzen(it.id, it.an)) }   // 5 DPM + Rücklesen
    soll.bestaetigen(ergebnisse)
    protokoll.schreiben(ProtokollTyp.AENDERUNG, sammelzeile(auftrag, ergebnisse))  // 6 eine Zeile je Vorgang
    return Ergebnis.Erledigt(ergebnisse)
}
```

Katalog-Schalter, Stufen-Seite, Kachel, Zero-Trust-Freigabe, Eingabe-Freigabe, Soll-Abgleich und Reaktionen erzeugen nur
`Auftrag`-Objekte. Die Oberfläche fragt `Pruefstelle` vorher nur, um Dialoge zu zeigen; entscheidend ist der zweite Aufruf
in `ausfuehren`. Es gibt keine Ausnahmeliste wie in Warden W1 §1.3: Diebstahl-Sperre, USB-Auto-Sperre und Inaktivitäts-
Neustart sind App-Logik-Richtlinien, deren *Einschalten* über `Aenderungen` läuft; ihre *Laufzeitwirkung* (Restriktion
bei Display aus setzen) ruft `Geraet` aus `waechter/Automatik.kt` auf – das ist die einzige zweite Aufrufstelle von
`Geraet.setzen` und im Architekturtest namentlich erlaubt.

### 4.5 Datenfluss

```
 Bedienung / Kachel / Stufe            System-Ereignisse
        │                       Broadcast · SecurityLog · Paket · Keystore
        ▼                                     │
   ui/*ViewModel ──Auftrag──┐                 ▼
        ▲                   │          waechter/* ──Ereignis──► reaktion/Reaktionen
        │                   ▼                                    │        │        │
        │         aenderung/Aenderungen ◄──Auftrag(ABGLEICH)── SollAbgleich   │        │
        │           │ 1 kern/Plan                                 melden  sperren/neustart
        │           │ 2 kern/Pruefstelle ◄── geraet/FaktenSammler     │        │
        │           │ 3 sicherheit/FrischePin                         ▼        ▼
        │           │ 4 daten/Soll                              meldung/Melder  geraet/Geraet
        │           │ 5 geraet/Geraet ──► DevicePolicyManager / UserManager
        │           │ 6 daten/Protokoll (Zeile+fsync, Kopf commit)        ▲
        └──Ergebnis─┘                                                     │
                         daten/Protokoll ◄────────────────────────────────┘ (jede Reaktion)
```

---

## 5. Schnittstellen

### 5a. Android-System

| Schnittstelle | API | Nutzung in Vigil |
|---|---|---|
| `DevicePolicyManager`: `addUserRestriction`/`clearUserRestriction`/`getUserRestrictions(admin)` | 21 / 24 | Katalog-Restriktionen; Rücklesen fängt stilles Ignorieren (API A.1) |
| DPM: `setKeyguardDisabledFeatures`, `lockNow`, `reboot`, `setCameraDisabled` | 17 / 8 / 24 / 14 | Sperrbildschirm-Bits, Reaktionen; `reboot` wirft bei Anruf `IllegalStateException` |
| DPM: `setPermittedInputMethods`/`AccessibilityServices`, `setPackagesSuspended`, `setUninstallBlocked`, `setUserControlDisabledPackages` | 21 / 24 / 21 / 30 | Eingabe-Freigabe, Zero-Trust, Selbstschutz |
| DPM: `setUsbDataSignalingEnabled`, `setFactoryResetProtectionPolicy`, `setSystemUpdatePolicy`, `setSecurityLoggingEnabled`/`retrieve…` | 31 / 30 / 23 / 24 | Experte USB, FRP, Updates, Sicherheitsprotokoll |
| DPM: `setNearby…StreamingPolicy`, `setMinimumRequiredWifiSecurityLevel`, `setLocationEnabled`, `setGlobalPrivateDnsMode…` | 31 / 33 / 30 / 29 | Privatsphäre, Zusatz, Experte |
| `WifiManager.setSendDhcpHostnameRestriction` / `query…` | **35** | `dhcp_hostname`, Rücklesen asynchron |
| DPM: `transferOwnership`, `DeviceAdminReceiver.onTransferOwnershipComplete` | 28 [Wissen] | optionale Übernahme von Warden |
| `DeviceAdminService` | 26 | Prozess-Anker, dynamische Empfänger |
| `UserManager.isUserUnlocked`, `KeyguardManager.isDeviceSecure`/`isDeviceLocked` | 24 / 23 / 22 | AFU/BFU, Sperrzustand |
| `PackageManager.getInstallSourceInfo`, `InstallSourceInfo.getPackageSource`, `getUpdateOwnerPackageName` | 30 / 33 / 34 | App-Prüfung |
| `PackageInstaller.createSession` + `setRequireUserAction` | 21 / 31 | Selbstupdate |
| `AppOpsManager.unsafeCheckOpNoThrow`, `startWatchingMode` | 29 / 19 | Overlay |
| `SecurityLog.TAG_*` (bis 35: `TAG_PACKAGE_INSTALLED` 34, `TAG_BACKUP_SERVICE_TOGGLED` 35) | 24–35 | Alarm; `TAG_NFC_*` erst 36 |
| Broadcasts `SCREEN_ON/OFF`, `USER_PRESENT` (nur dynamisch), `USB_STATE`, `ACCESSORY_ATTACHED`, `ACTION_SHUTDOWN`, `TIME_SET`, `PACKAGE_ADDED/REPLACED` (über DeviceAdminService) | – | Wächter, Forensik, Diebstahl-Sperre |
| `TileService` | 24 | höchstens 2 Kacheln: USB-Übertragung, BFU-Neustart; Ausschalten nur mit Nachweis |
| `WorkManager` (periodisch 6 h, Wochenbericht) statt eigener Alarm-Ketten | AndroidX | Soll-Abgleich, Bericht; `AlarmManager.setAndAllowWhileIdle` 23 nur für den Inaktivitäts-Neustart |
| Vordergrunddienst `specialUse` | 34 | nur falls E-4 es verlangt |
| `ActivityManager.getHistoricalProcessExitReasons` | 30 | Absturz-/ANR-Erfassung |
| **Android 16 (36):** `AdvancedProtectionManager` (Lesen + Callback), `setAutoTimePolicy`, `DISALLOW_THREAD_NETWORK`, `TAG_NFC_*` | 36 | einzige SDK-Weichen in Vigil; am Core-M6 erst nach einem OTA auf 16 |

### 5b. Intern

- **Modulgrenze:** `:app` → `:kern`, nie umgekehrt. `:kern` hat keine Android- und keine Coroutine-Abhängigkeit
  (Gradle erzwingt es beim Kompilieren).
- **Paketabhängigkeiten in `:app`:** `ui → aenderung, sicherheit, daten(lesend), meldung(lesend)`;
  `waechter → geraet(lesend), aenderung, reaktion`; `reaktion → geraet, meldung, daten`; `aenderung → geraet, sicherheit,
  daten`; `geraet → kern`; nichts hängt von `ui` ab.
- **Architekturtests** (Quelltext-Scan ohne Kommentare/Strings, Muster `AenderungsWegeTest`):
  1. `DevicePolicyManager`-Setter, `UserManager`-Setter, `WifiManager.setSendDhcp…`, `PackageInstaller.createSession`
     nur in `geraet/` bzw. `update/`.
  2. `Geraet.setzen(` nur in `aenderung/Aenderungen.kt` und `waechter/Automatik.kt`; `Geraet.neustart(`/`sperrenJetzt(`
     nur in `reaktion/` und `aenderung/`.
  3. `NotificationChannel(` nur in `meldung/Kanaele.kt`; Kanalzahl = 3.
  4. Jede Katalog-ID hat genau eine Maßnahme in `geraet/Massnahmen.kt` und umgekehrt; jede `Pruefregel` wird von
     `Pruefstelle` aufgerufen; jeder Herkunftswert hat mindestens einen Produktionsaufrufer (Lehre aus „L3 tot“).
  5. Kein `Build.VERSION.SDK_INT`-Vergleich außer gegen `BAKLAVA`.
  6. `src/main` enthält kein `Simulator`/`Simulation`; Debug-Hilfen nur in `src/debug`.
  7. Kein `Wipe`/`wipeData`/`wipeDevice` im ganzen Code (Invariante 2), solange E-8 nicht anders entschieden ist.

### 5c. Extern

- **Provisioning (adb):** `adb install vigil-<version>.apk`, dann
  `adb shell dpm set-device-owner de.ble1st.vigil/.VigilDeviceAdminReceiver`. Voraussetzung: keine Konten, kein zweiter
  Nutzer [Wissen]; deshalb Google-Konto erst danach. Danach Einführung am Gerät; USB-Debugging bleibt bis zum Anwenden
  von „Alltag“ an, dann sperrt `debugging` es ab (Rückweg-Hinweis).
- **Übernahme von Warden (optional, E-1):** Warden ruft `transferOwnership(admin, vigilAdmin, bundle)` nach frischer PIN
  und Wort; Vigil prüft in `onTransferOwnershipComplete` die Restriktionen per Rücklesen und übernimmt sie als Soll.
- **Export:** SAF-Datei `vigil-protokoll-<datum>.jsonl`: Kopfzeile (`format: "vigil-protokoll"`, `v`, versionCode,
  Gerätemodell ohne Seriennummer), dann Protokollzeilen, dann Sicherheitsprotokoll-Auszug und Lagebericht (Stufe, Soll,
  Wächterzustand). Kein Import (E-7).
- **PC-Werkzeug:** **Keines.** Die SHA-Kette ist mit einem 50-Zeilen-Skript (`tools/protokoll-pruefen.kts`) offline prüfbar;
  mehr braucht ein Nutzer ohne PC-Alltag nicht. Warden-K-12 (Kopplung, Prüfcode, QR-Folge, 3 364 Zeilen in der App)
  zeigt, was ein PC-Kanal kostet (Review §3.1).

### 5d. Test-Schnittstellen

- **`FakeGeraet : Geraet`** – In-Memory-Restriktionen, programmierbare Fehler (`ignoriertStill`, `wirft`,
  `AnrufLaeuft`), Aufrufliste für Assertions. `FakeUhr` (Wand + Lauf), `FakeSpeicher`, `FakeProtokollDatei` mit
  „Stromausfall nach n Bytes“.
- **Testvektoren** `kern/src/test/resources/vektoren/*.json`, Format kompatibel zu Warden `testvectors/gate/*.json`:

```json
{ "format": "vigil-testvektoren", "version": 1, "beschreibung": "L3 kritische Pakete",
  "faelle": [ { "name": "l3_notfallpaket_verweigert",
    "anfrage": { "art": "PAKETE_PAUSIEREN", "pakete": ["com.google.android.apps.safetyhub"] },
    "fakten":  { "launcher": "…", "dialer": "…", "aktiveIme": "…", "notfallPakete": ["com.google.android.apps.safetyhub"],
                 "pinGesetzt": true, "pinSpeicherLesbar": true, "codesUebrig": 3, "systemImes": ["…"] },
    "erwartet": { "urteil": "VERWEIGERN", "codes": ["L3_KRITISCHES_PAKET"], "ids": ["com.google.android.apps.safetyhub"] } } ] }
```

  Ein Adapter-Test liest die Warden-Vektoren für L1–L4 ein (ohne Kiosk-Fälle L2C/L2D) und verlangt für die übernommenen
  Codes dasselbe Urteil (Semantik-Regression ohne Rust).
- **Debug-Simulatoren** (`src/debug`, eigener Debug-Bildschirm): USB-Host/AOA-Zubehör, Paket installiert, Biometrie
  geändert, Sicherheitsprotokoll-Ereignis, Wochenbericht jetzt.

---

## 6. Das Wichtigste

### 6.1 Top-10-Prioritäten

1. **Der eine Änderungspfad** mit Prüfstelle, PIN-Nachweis und Diff-Nachprüfung, durch Architekturtest erzwungen – vor jeder
   Richtlinie.
2. **Notruf- und Update-Weg unantastbar:** L3 mit Notfall-Rolle/SOS-Paketen, keine Installationssperre im Katalog.
3. **Protokollkette mit `fsync`** und unterscheidbarem „Abbruch“ vs. „Manipulation“.
4. **Kern-Katalog 26** mit Rücklesen je ID; nichts ohne nachgewiesene Wirkung am Core-M6.
5. **Stufen Alltag/Festung + Zusatz**, Wechsel nur als Diff mit Vorschau.
6. **Wächter gegen K-B** (Bedienungshilfe, Zugriffe inkl. Overlay, ADB, CA, App-Prüfung) und **K-C** (Displaysperre,
   Biometrie, USB/Forensik, Diebstahl-Sperre).
7. **Ruhige Meldungen:** 3 Kanäle, Hinweise nur im Wochenbericht, Ausfall ≠ Zustand.
8. **Selbstupdate + Release-Ablauf** vor dem ersten Gerätebetrieb (einziger Update-Weg).
9. **Emulator-Testbarkeit:** Fakes, Simulatoren in `src/debug`, zwei Snapshots (mit/ohne Displaysperre).
10. **Inbetriebnahme Core-M6** erst nach geklärter Übernahmefrage (E-1).

### 6.2 Sicherheitsinvarianten

1. Keine Abschwächung ohne frischen, einmaligen, an genau die betroffenen IDs gebundenen PIN-Nachweis; eine offene
   Sitzung ist nie ein Nachweis.
2. Vigil löscht nie Nutzerdaten – weder automatisch noch als Reaktion, Profil oder Import; ein späteres Löschen ginge nur
   als direkte Handlung mit frischer PIN und Nutzerentscheidung.
3. Notruf, Telefon, Notfall-Rolle, SOS-Pakete, Systemoberfläche, Einstellungen, Startbildschirm und aktive System-Tastatur
   werden nie pausiert oder versteckt; ein Neustart wartet einen laufenden Anruf ab.
4. Vigil sperrt nie den eigenen Update-Weg und nie das Entfernen fremder Apps.
5. Richtlinien ändern sich nur über `Aenderungen`; Abgleich und Reaktionen schalten nur ein, nie ab.
6. Unlesbare Fakten verweigern Verschärfungen; Lockerungen bleiben mit PIN immer möglich.
7. Eine Aussperr-Verschärfung braucht einen prüfbaren Ausstieg (PIN + Codes) und das Bestätigungswort.
8. Jede Änderung und jede Ablehnung steht im Protokoll; die Zeile liegt auf der Platte, bevor der Kettenkopf fortschreitet.

### 6.3 Risiken und Fallstricke aus Warden

| Fallstrick | Beleg | Gegenmaßnahme in Vigil |
|---|---|---|
| **Kachel-PIN-Lücke:** Kachel-Ausschalten prüfte nur die Sitzung, eine offene Seite hielt sie unbegrenzt | `BERICHT-KACHEL-PIN-2026-10-06.md` §1–3 | Kachel ist nur `Herkunft.KACHEL` im einen Pfad; Test „Sitzung ohne Nachweis ⇒ BrauchtFrischePin“ |
| **Audit-Kette ohne `fsync`:** Kopf auf Platte, Zeile verloren ⇒ falscher Manipulationsalarm | `BERICHT-AUDIT-KETTE-2026-10-07.md` | Zeile + `fsync` vor Kopf; Null-Byte-Ende = Abbruch; Emulator-Test mit `emu kill` |
| **Wirkungslose Regel ohne Aufrufpfad:** L3 existierte im Kern, kein Kotlin-Weg rief sie | Review §3.3, `BERICHT-P05-L3-2026-10-07.md:121` | Architekturtest 4 (jede Regel/Maßnahme/Herkunft hat Aufrufer) |
| **Festung-Deaktivieren-Fußangel:** „Deaktivieren“ schaltete auch Produktiv-Sperren ab; Altvorlage aus Festung baute ~22 Richtlinien ab | `BERICHT-P01-FESTUNG-2026-10-07.md:163`, W1 §2.1 | kein „Deaktivieren“, nur „Stufe wählen“; Zusatz additiv; Vorschau = exakter Diff |
| **Gboard als System-IME:** Freigabe wirkt nur, weil System-IMEs immer erlaubt sind; Dritt-Tastatur würde gesperrt | Inventur M6-03, API Tab. B, Plan §3.1 | L4 prüft System-IME in der Freigabe; Freigabe-Dialog zeigt aktive Dritt-IMEs; `FLAG_SYSTEM` nach Play-Update am Gerät prüfen (API §1 Nr. 9) |
| Installationssperre trifft den DO selbst | Plan P-03, API Tab. B | nicht im Katalog |
| ADB-Sperre schaltet Entwickleroptionen ab, Aufheben stellt adb nicht her | `data/AdbRueckweg.kt` | Rückweg-Hinweis bis adb wieder an |
| `usb_file_transfer` sperrt auch USB-Sticks | Plan K-8 | Update/Export über microSD/SAF dokumentieren |
| Forensik-Neustart am Autoradio/PC, Schleifengefahr | Plan A1, W1 §2.2 | nur AFU, 1×/10 min, vertrautes AOA-Zubehör, PC nie vertraut |
| Alarm-Müdigkeit durch Zustände als „Ausfall“ | Review §4.1 | getrennte Typen von Anfang an |
| `adb dpm set-device-owner` scheitert mit Konto auf dem Gerät | Machbarkeit C.3 (Reihenfolge Konto zum Schluss) | Konto erst nach Provisioning; sonst Übernahme/Werksreset |
| Sensor-Rechte erteilen wirft ab targetSdk 35 | API Tab. B | Vigil erteilt fremden Apps keine Rechte |
| Emulator-Snapshot wird bei `start` nicht geladen; Läufe bauen aufeinander auf | `BERICHT-AUDIT-KETTE` §1 | Testkarten beginnen mit `reset` |

### 6.4 Meilensteine

Opus implementiert, Sonnet testet am Emulator; nie zwei Builds gleichzeitig.

| Meilenstein | Inhalt | Opus | Sonnet |
|---|---|---|---|
| **M0 Fundament** | Modul `:kern`; Datenmodell; `Geraet` + `FakeGeraet`; `Protokoll` mit `fsync`; Architekturtests 1–7 (leer grün); Device-Admin-XML; `DeviceAdminService`; AVD API 35 + Snapshot `vigil-do-basis`; adb-Provisioning am Emulator | 3–4 KI-h | 0,5–1 KI-h |
| **M1 Pfad + Katalog** | `Pruefstelle` L1–L4 + Vektoren (+ Warden-Adapter); `Plan`; `Aenderungen`; `VigilPin`/`FrischePin`/Codes; Katalog 26 + Experte; Stufen + Zusatz; Soll + Abgleich; UI Start/Richtlinien/PIN/Protokoll; Einführung | 7–9 KI-h | 2–3 KI-h |
| **M2 Wächter + Reaktionen** | 10 Pflicht-Wächter; Reaktionstabelle; Diebstahl-Sperre, USB-Auto-Sperre, Forensik, Inaktivitäts-Neustart; 3 Kanäle; Wochenbericht; Kachel(n); Snapshot `vigil-do-gesperrt` | 6–8 KI-h | 2–3 KI-h |
| **M3 Betriebsreife** | Selbstschutz; Selbstupdate; Integrität; Export; Absturz-Erfassung; Release-Skript, Signaturpflicht, CHANGELOG; R8-Prüfung (`apkanalyzer` ohne Simulatoren) | 4–5 KI-h | 1,5–2 KI-h |
| **M4 Inbetriebnahme** | Übernahme oder Provisioning am Core-M6 nach E-1; Gerätekarten (Nutzer); 48-h-Akku-Beobachtung; Android-16-Weiche für AAPM vorbereitet | 2–3 KI-h | 1–2 KI-h (+ Nutzertermin) |
| **Summe** | | **22–29 KI-h** | **7–11 KI-h** |

### 6.5 Definition of Done (für jeden Meilenstein)

- `./gradlew testDebugUnitTest lintDebug assembleDebug` grün, inkl. `:kern:test` und aller Architekturtests.
- **Emulatortest Pflicht nach jedem Coding-Durchlauf** (Sonnet, AVD API 35, Start mit `reset`), Bericht mit Karten
  grün/gelb/rot; Gerätetests nur in der Vigil-App, nie Notruf/Dialer.
- **Commit + Push nach jedem Agentendurchlauf** (auch bei Teilstand), versionCode +1 je Commit mit App-Änderung,
  CHANGELOG-Zeile.
- Keine neue Prüfregel, kein neuer Kanal, keine neue Ereignisart, kein neuer Katalog-Eintrag ohne Nutzerentscheidung
  (Prozessregel aus W1 §3).
- M0: Fakes und Protokoll-Stromausfalltest grün. M1: Pfad-Tests je Herkunft, Vektoren, Stufenwechsel ohne Fußangel.
  M2: jedes Ereignis einmal am Emulator ausgelöst (Simulator oder echt), Benachrichtigung auf richtigem Kanal.
  M3: Selbstupdate vc n → n+1 am Emulator unter Festung; Release-APK ohne Debug-Klassen. M4: Gerätekarten am Core-M6
  grün oder begründet gelb.

---

## 7. Offene Entscheidungen für den Nutzer

1. **E-1 Core-M6: jetzt Warden, später Vigil?** Warden lässt sich nur per Werksreset entfernen, und adb-Provisioning
   scheitert, sobald ein Konto existiert. **Empfehlung:** Core-M6 jetzt mit Warden in Betrieb nehmen (Schutz ab sofort),
   Google-Konto wie geplant zum Schluss; Vigil erklärt ab M0 `<support-transfer-ownership/>`, und Warden bekommt in M4 einen
   kleinen Übergabeknopf (`transferOwnership`, frische PIN + Wort). Vorher am Emulator prüfen [Wissen]. Fällt die Probe
   rot aus: Werksreset beim Wechsel einplanen.
2. **E-2 Rust-Prüfkern oder reines Kotlin?** **Empfehlung: reines Kotlin** in einem Android-freien Modul `:kern` mit
   Vektoren, Eigenschaftstests und Architekturtests. Der Rust-Kern brachte in Warden gemeinsame Logik mit dem PC-Werkzeug
   (entfällt) und einen speichersicheren Parser (die JVM ist ebenfalls speichersicher); er kostete NDK, 810 000
   Vendor-Zeilen, 210 Gradle-Zeilen, JNI, Absturz-Riegel und einen Kotlin-Notbetrieb, und jede Regel entstand an vier
   Stellen (Review §3.2). Alle vier Warden-Fehler vom 06./07.10. waren Pfadfehler, kein Logikfehler, den Rust verhindert
   hätte. Vigil hat 5 statt 11 Regeln und keinen Import-Parser für fremde Dateien.
3. **E-3 Eigene Vigil-PIN oder Gerätesperre als Nachweis?** **Empfehlung: eigene PIN** (+ Codes, optional Class-3-Biometrie).
   Wer die Bildschirm-PIN abgeschaut hat (K-C, Partner), soll Vigil nicht abschwächen können.
4. **E-4 Dauerdienst:** nur `DeviceAdminService` (ohne Dauer-Benachrichtigung) oder zusätzlich Vordergrunddienst wie
   Warden? **Empfehlung:** zuerst nur `DeviceAdminService`; in M2 am Emulator und in M4 am Core-M6 prüfen, ob
   `SCREEN_OFF`/`USB_STATE` nach 24 h noch ankommen. Nur bei Ausfall den Dienst plus vierten Kanal ergänzen.
5. **E-5 Stufen:** „Alltag“ = heutiges Warden-„Produktiv“ (mit ADB- und Werksreset-Sperre), dazu „Festung“ und der Zusatz
   „Unterwegs“ – einverstanden? **Empfehlung: ja**; ein eigenes Warden-„Alltag“ ohne ADB-Sperre braucht nur die
   Einrichtungsphase, und die ist in Vigil „keine Stufe“.
6. **E-6 Standort erzwingen aus in Festung?** **Empfehlung: nein**, Experte-Schalter; Festung soll alltagstauglich bleiben
   (Navigation, Wetter). *Nachtrag E-113 (Nutzer, 26.10.2026): WLAN-Standortrecht **optional** – der WLAN-Wächter darf
   das Standortrecht anfragen, nur wenn der Nutzer „Netznamen prüfen“ selbst einschaltet; Vigil erteilt es sich nie,
   schaltet die Standortfunktion nie ein, kein Hintergrund-Standort (Plan E-113, 1.1.11). Nachtrag E-114 (Nutzer,
   27.10.2026, „Standortrecht im Hintergrund genehmigt“): als zweite Stufe „Auch im Hintergrund prüfen“ darf der
   WLAN-Wächter auch `ACCESS_BACKGROUND_LOCATION` nutzen – nur auf Wunsch, erteilt vom Nutzer auf Androids
   Einstellungsseite („Immer zulassen“), nie von Vigil; Ausschalten mit PIN; Standortfunktion weiter nie von Vigil
   (Plan E-114, 1.1.14).*
7. **E-7 Konfig-Import:** **Empfehlung: keiner** bis nach M4; nur Export. Spart einen Parser, eine Zielzustand-Herkunft und
   die Vorschau-Nachprüfung des Imports.
8. **E-8 Löschfunktionen** (Duress-PIN, SIM-Notschalter): **Empfehlung: nicht bauen.** Falls später gewünscht, nur als
   direkte Handlung mit frischer PIN und eigener Nutzerentscheidung, nie als Reaktion.
9. **E-9 Release-Schlüssel:** eigener, neuer Vigil-Schlüssel oder der Warden-Schlüssel? **Empfehlung: eigener Schlüssel**,
   offline gesichert wie bei Warden; Erzeugung und Sicherung macht der Nutzer.
10. **E-10 Experte-Umfang:** **Empfehlung:** höchstens 12 Experte-Einträge (USB-Datensignal, Wechseldatenträger,
    abgesicherter Modus, Kamera, Privates DNS, Standort, Passwortkomplexität, WLAN-Mindestsicherheit, Biometrie aus,
    Strong-Auth-Frist, max. Sperrzeit, eSIM-Download); alles Weitere nur auf ausdrücklichen Wunsch.
11. **E-11 Google-Konto am Core-M6:** **Empfehlung: ja, ein eigenes Konto ohne Sync, zum Schluss** – für FRP nach
    Diebstahl und für Play-Updates von WebView, Chrome und Gboard (Machbarkeit C.3 Zusatzpunkt).
