# Bericht: DPC-Landschaft, Schnittstellen, Device Commands, Policies, Wächter

**Objekt:** Vigil 0.9.7 (vc 20), Device-Owner-Härtung für Android 15+ · **Stand:** 13.10.2026
**Fokus:** Bugs und Sicherheit/Hardening · **Art:** Code-Lektüre und Web-Recherche, nichts am Gerät ausgeführt

---

## 1. Kurzfazit

Vigil ist für eine lokale Device-Owner-Härtung **überdurchschnittlich sauber gebaut**: ein einziger Änderungspfad,
Setzen mit Rücklesen, Nachweis erst nach der Kopfzeile, kein `wipeData`/`transferOwnership`/`resetPassword` im Code,
minimale Manifest-Angriffsfläche, Debug-Hebel nur im Debug-Sourceset und per APK-Prüfung ausgeschlossen.

Es wurden **79 Einzelbefunde** in sechs Paketen gemeldet. **Kein Befund ist kritisch.** Zwei sind „hoch“, rund 25 „mittel“,
der Rest niedrig oder Information. Die Schwächen liegen nicht in der Ansteckung von außen, sondern in drei Klassen:

| Klasse | Kern |
|---|---|
| **Stille Ausfälle / fail-open** | Wächter, Rollenverlust und Meldekanal können ausfallen, ohne dass der Nutzer es merkt (W-02, W-07, W-05, W-03/04). |
| **Sicherheit hängt an Annahmen über Zeit und Netz** | Hochwassermarke, PinBremse, DNS-Downgrade, Netzverlust-Freigabe (P-01, P-09, P-06/W-06, W-15). |
| **Abdeckungslücken gegenüber der Recherche** | Zusatzprofile/Nutzer, VPN, Konten, Default-Apps, Backup, Screen-Capture; Experten-Grenze ausgeschöpft (P-07, C-06, W-11). |

**Die zehn wichtigsten Maßnahmen** (Details in Abschnitt 8):

1. Verlust der Device-Owner-Rolle als GEFAHR-Ereignis melden (W-02).
2. AOA-Zubehör-Allowlist nicht mehr als Neustart-Ausnahme werten (W-01).
3. Eingabelisten-Rollback auf den Vorzustand statt `null` (C-02, **vom Koordinator bestätigt**).
4. Lesefehler der Wächter als eigenes Ergebnis führen statt „Erfolg“ (W-07).
5. DNS-Rücksetzen nur pro Netz und nie auf Klartext fallen (P-06/W-06, P-05).
6. Meldekette härten: Flutschutz je Stufe, Entprellung, Kanalwichtigkeit (W-03/04/05).
7. Reaktionen nicht „alles-oder-nichts“; Export-Frische darf Schutzreaktionen nicht blocken (P-02/P-03).
8. FRP-Konten-Rücklese ergänzen (C-01).
9. Hotspot-Verhalten der Diebstahl-Sperre klären und dokumentieren (F-01/F-02).
10. Katalog-Lücken schließen oder bewusst als Restrisiko dokumentieren (P-07/C-06/W-11).

---

## 2. Methodik und Belastbarkeit

- **Recherche** (2 Agents, Web): DPC-Landschaft und Schnittstellen/Angriffsklassen. CVE-Angaben stammen aus
  Sekundärquellen (SentinelOne, Halo, OffSeq) und sind gegen die Android Security Bulletins zu prüfen.
- **Analyse** (6 Agents, nur lesend): Schnittstellen · Device Commands · Policies · Wächter · Funk bei Sperre/Hotspot ·
  Benennungsfunktion. Jeder Agent hatte die Recherche als Maßstab.
- **Belegstufen:** `[B]` = im Code belegt, `[V]` = vermutet (Plattform-/OEM-Verhalten, nicht ausgeführt).
- **Stichproben des Koordinators** (selbst im Code nachgelesen): C-02 bestätigt (`Massnahmen.kt:359-360`);
  W-02 bestätigt (kein `onDisabled`/`onDisableRequested`-Handler in `laufzeit`/`app`, `verwaltet=false` zählt als
  WARTET, `WaechterGesundheit.kt:100-101`); W-01 Logik bestätigt (Zubehör wird bei entsperrtem Gerät gemerkt,
  Identität ist ein vom Host gesendeter String), **Ausnutzbarkeit nicht belegt**.
- **Nicht geprüft:** Verhalten am Gerät (Core-M6, Pixel, OEM). Der Emulator stürzt auf dem Analyse-Rechner ab.
  Alle `[V]`-Aussagen brauchen einen Gerätetest.
- **Ausgenommen:** In dieser Sitzung bereits behobene Punkte (Takte/`setExpedited`, DNS-24-h-Guard über Reboots,
  Merker-Ergebnisse im DNS-Wächter, Boot-Ausfallstatus, Shutdown-Marke, Kiosk-`onResume`).

---

## 3. Recherche: DPC-Landschaft

| DPC | Modus | Besonderheit |
|---|---|---|
| Android Device Policy (AMAPI) | DO/PO/Dedicated | Cloud-Pflicht, Google-Backend; einziger AMAPI-kompatibler DPC |
| TestDPC | DO/PO/Role Holder | Google-Referenz, nicht für Produktivbetrieb |
| Headwind MDM | DO + Launcher | Open Source, Server selbst hostbar |
| Shelter / Island | PO (Work Profile) | lokal; Island nicht verifiziert |
| OwnDroid, MDPC, Dhizuku | DO, lokal | adb/Shizuku/Dhizuku; klein, individuell gepflegt, kein unabhängiges Audit |

**Einordnung:** Das Muster „lokaler Device Owner als Härtung für Privatnutzer“ existiert (OwnDroid, MDPC), ist aber
klein und ohne Audit. Vigil liegt im Funktionsumfang, in der Teststrategie und in der Architekturdurchsetzung
deutlich darüber. GrapheneOS empfiehlt primär Zweitnutzer/Work-Profile statt DO-Apps (Forum, keine offizielle Aussage).

**Wiederkehrende Fehlerklassen** (Aggregatorangaben, [V] bis gegen Bulletins geprüft):

1. Logikfehler an der Ownership-Grenze, z. B. CVE-2025-48633 (DO nachträglich setzbar, als ausgenutzt geführt).
2. Zustandsdesynchronisation bei Install/Uninstall, z. B. CVE-2026-0068, CVE-2026-0055.
3. Abbruch/Umgehung von Wipe und FRP, z. B. CVE-2024-29748, mehrere FRP-Bypässe.
4. Missbrauch legitimer Admin-APIs bei physischem Zugriff; Device Admin als Persistenz bei Stalkerware
   (31,75 % von 2674 Apps laut arXiv 2508.02454; DAAX-Studie).

**Konsequenz für Vigil:** Der Verlust oder die Aushebelung der DO-Rolle ist ein Bedrohungsmodell, das die App allein
nicht ausschließen kann. Sie muss ihn aber **laut** melden (siehe W-02).

---

## 4. Recherche: Schnittstellen und Plattformverhalten (API 35/36)

- **Rücklese-Semantik:** Viele Getter liefern seit API 34 die *aufgelöste Gesamt-Policy*, nicht nur die eigene
  (`getUserControlDisabledPackages`, `isApplicationHidden`, Lock-Task-Bundle). `setPermittedInputMethods`:
  `null` = alles erlaubt, leer = nur System; false, wenn eine aktivierte Nicht-System-IME fehlt.
- **Advanced Protection** setzt Restriktionen als System-Entität; `hasUserRestriction()=true` heißt nicht,
  dass der DPC sie gesetzt hat, und ein Clear durch den DPC hebt sie nicht auf.
- **Geschützte Broadcasts:** `DEVICE_ADMIN_*`, `PASSWORD_*`, `NETWORK_/SECURITY_LOGS`, `TRANSFER_OWNERSHIP` sind
  `protected-broadcast`. `BIND_DEVICE_ADMIN` ist `signature|role` und gehört an den Receiver.
- **ADB:** `dpm remove-active-admin` greift nur bei `testOnly`-Admins; Force-Stop und `pm disable` auf das DO-Paket
  werden abgelehnt. `settings put global auto_time` wird bei `DISALLOW_CONFIG_DATE_TIME` abgewiesen.
  `DISALLOW_DEBUGGING_FEATURES` sperrt auch den eigenen ADB-Zugang.
- **Policies** liegen im System-Server (`device_policies.xml`) und gelten unabhängig vom DPC-Prozess.
- **Zeit:** Mit Auto-Time bleibt die Uhr von NTP/NITZ abhängig; sie ist keine Sicherheitsgrenze.
- **Neu API 35/36:** `DISALLOW_ADD_PRIVATE_PROFILE`, `DISALLOW_CONFIG_DEFAULT_APPS`, `setAutoTimePolicy`,
  `setAppFunctionsPolicy`, `DISALLOW_THREAD_NETWORK`, NFC-Restriktionen.
- **Pflichten:** Edge-to-Edge ohne Opt-out (Target 36), Predictive Back, FGS-Typ-Beschränkungen für
  `BOOT_COMPLETED`; DO/PO sind vom FGS-Hintergrundstart ausgenommen, **nicht** vom BAL.
- **Lücken:** OEM-Verhalten (Samsung/Crosscall), PendingIntent-Doku, `FLAG_SECURE`/Clipboard/FileProvider nur als
  Einschätzung belegt; Android 16 QPR und Android 17 nicht geprüft.

---

## 5. Befunde nach Paket

Schweregrade: **H** hoch · **M** mittel · **N** niedrig · **I** Information.

### 5.1 Schnittstellen (App ↔ DPC-Framework ↔ Außenwelt)

Keine kritischen oder hohen Befunde. Kein Provider/FileProvider, keine Intent-API; alle Komponenten korrekt
geschützt; PendingIntents `IMMUTABLE` bis auf den nötigen, expliziten Installer-Rücksender.

| ID | Sev | Befund | Stelle |
|---|---|---|---|
| S-01 | N | Exportierte Receiver `USER_PRESENT`/`SIM_STATE_CHANGED`: Schutzstatus auf dem Crosscall-OEM unbelegt; Folgen begrenzt, da Automaten den Zustand neu lesen | `Anker.kt:66,206` |
| S-02 | N | `KachelEntschaerfenActivity` (singleTask) ohne `onNewIntent`: veraltete Kachelart bei erneutem Tipp | `KachelEntschaerfenActivity.kt:26-46` |
| S-03 | N | `Kioskbetrieb.zeigen()` meldet Erfolg bei „keine Exception“; BAL-Blockade bliebe unbemerkt [V] | `Kioskbetrieb.kt:21,35-38` |
| S-04 | N | `taskAffinity` der KioskActivity erratbar (Task-Hijacking-Restrisiko, durch Lock Task gemindert) [V] | `AndroidManifest.xml:51-52` |
| S-05 | N | `MainActivity` übernimmt `Waechter/{id}` ungeprüft aus Fremd-Intents (Content Spoofing, keine Aktion) | `MainActivity.kt:43-47` |
| S-06 | N | Tapjacking-Schutz nur per `HIDE_OVERLAY_WINDOWS`; kein `filterTouchesWhenObscured` am Ziffernblock | `Fensterschutz.kt:307-316` |
| S-07 | I | Kein `intentMatchingFlags=enforceIntentFilter`; `apk-pruefen.sh` prüft weder `testOnly` noch Export-Allowlist | Manifeste, `tools/apk-pruefen.sh` |
| S-08 | I | `INTERNET` nur für die DPM-Prüfung, aber app-weit; Konsist-Regel „kein Netzcode“ empfohlen | `geraet/AndroidManifest.xml:5-12` |
| S-09 | I | Debug-/r8test-Builds debuggable bzw. debug-signiert; Test-Activities exportiert | Debug-Manifest |
| S-10 | I | Kein Direct-Boot-Pfad: BFU-Fenster ohne Vigil-Code | `Bootabgleich.kt:89-109` |
| S-11 | I | `support-transfer-ownership` nach Migration entfernen; Melder-RequestCode-Kollision; impliziter Notruf-Fallback; `openOutputStream` „w“ statt „wt“ | verschiedene |

### 5.2 Device Commands (Setter, Rücklesen, Befehlswege)

Positiv: kein Wipe-/Ownership-Pfad, Selbstgewährung per Allowlist, Selbstupdate mit Doppel-Hash, DPM nie auf dem
Hauptfaden, API-Weiche an einer Stelle.

| ID | Sev | Befund | Stelle |
|---|---|---|---|
| C-01 | M | `frp_policy` liest nur „enabled“, nicht die Konto-IDs; Konten-Änderung erreicht das Gerät nie → falsches Konto, Selbstaussperrung nach Reset | `Massnahmen.kt:255`, `AndroidDpmZugriff.kt:120-130`, `Planung.kt:122-125` |
| C-02 | M | **Eingabeliste: Rollback auf `null` statt Vorzustand → stille Lockerung ohne Nachweis** [B, bestätigt] | `Massnahmen.kt:354-363` |
| C-03 | M | WLAN_AUS/BT_AUS (Reaktion, #41) ohne Anruf-/Notruf-Prüfung und ohne Rücklesen; WLAN-Calling-Notruf könnte abbrechen | `AndroidFunk.kt:62-80`, `AutomatikAusfuehrer.kt:253-267` |
| C-04 | N | Funk-Auto-Aus: „unverbunden“-Heuristik zu eng (LAN-WLAN, BLE/GATT) | `AndroidFunk.kt:87-106` |
| C-05 | N | Anruferkennung über `AudioManager.mode`: jede VoIP-App blockiert den Defensiv-Neustart | `AndroidGeraetezustand.kt:26-59` |
| C-06 | M | Keine `DISALLOW_ADD_PRIVATE/CLONE/MANAGED_PROFILE`, keine MTE-Policy, keine Erkennung zusätzlicher Nutzer; Security-/Netzprotokoll würde bei unaffiliierten Profilen stumm | `Massnahmen.kt:225-330` |
| C-07 | N | Rechte-Entzug ohne Rücklesen; Teilerfolge zählen als GESETZT | `Pakete.kt:42-48` |
| C-08 | N | L3-Festliste ohne `com.android.phone`/`telecom`/`gms` (= P-14) | `L03Pakete.kt:14-22` |
| C-09 | N | Selbstschutz liest aufgelöste Policy; Rollback schreibt Fremdquellen als eigene Liste | `AndroidDpmZugriff.kt:200-226` |
| C-10 | N | Eine Liste für Bedienungshilfen **und** Tastaturen (Tastatur+A11y-Privilegienausweitung) | `AndroidDpmZugriff.kt:143-147` |
| C-11 | N | `cellular_2g` ohne Hardware-Fähigkeitsprüfung; Advanced-Protection-Entität unsichtbar | `Massnahmen.kt:235` |
| C-12 | N | Private DNS: Rücklese = Settings-Zustand, kein Sperrschalter (= P-05) | `Massnahmen.kt:277` |
| C-13 | N | Laufzeitpfad: Prüfstelle nur für Katalog-ID-Ziele (latent); Besitz als Liste statt Zähler | `Laufzeitpfad.kt:266,306` |
| C-14 | I | `Auftrag.Uebernahme` nicht verdrahtet (nur Tests) | `Auftrag.kt:37` |
| C-15 | I | Debug-/Probe-Build auf Produktivgerät = PIN-Bypass über Debug-Receiver (`FrischePin.bestaetigt` öffentlich) | `AenderungDebugReceiver.kt`, `FrischePin.kt:36` |

### 5.3 Policies (Katalog, Prüfstelle, Nachweis)

Positiv: Katalog (53 IDs, Experten genau 20) und Maßnahmentabelle konsistent; Biometrieschlüssel wird bei neuer
Einlernung invalidiert; Lockerung nur über OBERFLÄCHE mit frischem Nachweis.

| ID | Sev | Befund | Stelle |
|---|---|---|---|
| P-01 | M | Hochwassermarke steigt nach Neustart um den vollen Sprung und sinkt nie → L1-Export-Frische dauerhaft unerfüllbar (Datum +1 Jahr, Neustart, zurück) | `Systemwaechter.kt:417-446` |
| P-02 | M | Bei vollständigem Trio verweigert die Prüfstelle Reaktionen/Profile nach 7 Tagen ohne Export oder bei 0 Codes; Schutzreaktionen entfallen | `L01Trio.kt:39-64` |
| P-03 | M | Reaktionen alles-oder-nichts: ein L4/L5/L3-Befund kippt die ganze Eskalation | `Aenderungen.kt:305-312` |
| P-04 | N-M | `usb_data_signaling` ersetzt `debugging` im Trio ohne Rückwege-Pflicht | `Relevanz.kt:18,21` |
| P-05 | M | `private_dns_enforced` setzt `DISALLOW_CONFIG_PRIVATE_DNS` nicht; Reparatur erst im 6-h-Takt | `Massnahmen.kt:277,380-396` |
| P-06 | M | DNS-Wächter als Downgrade-Vektor: Netz sperrt Port 853 → global Klartext-DNS für 24 h (= W-06) | `Dnswaechter.kt:105-203` |
| P-07 | M | Katalog-Lücken: VPN, `MODIFY_ACCOUNTS`, Default-Apps, Backup, Screen-Capture, `USER_SWITCH`/Klon/Private Space, Mikrofon, MTE; `unknown_sources` nur per User | `Katalog.kt:45-107` |
| P-08 | N | Experten-Grenze E-10 (20) ausgeschöpft | `Katalog.kt:43,83-106` |
| P-09 | N | PinBremse: Uhr vorstellen + Neustart setzt Sperre zurück; Zurückstellen verlängert sie (Griefing) | `PinBremse.kt:74-92` |
| P-10 | N | Biometrie setzt die Bremse zurück und wirkt auch während der PIN-Sperre | `Nachweisstelle.kt:518-523` |
| P-11 | N | Notfall-Sperre bei `BOOT_COUNT=-1` dauerhaft (bewusst fail-closed) | `Nachweisstelle.kt:257-262` |
| P-12 | N | Soll-Abgleich stellt das Trio ohne Codes/Export her | `Pruefstelle.kt:399-410` |
| P-13 | N | Nur FEHLER bricht den Plan ab; ABWEICHUNG/UNLESBAR nicht (L8-Absicherung kann wirkungslos bleiben) | `Aenderungen.kt:421-429` |
| P-14 | N | L3-Kritikliste unvollständig (= C-08) | `L03Pakete.kt:134-142` |
| P-15 | N | Verschärfungen (`install_apps`, `location_enforce` …) brauchen nur das öffentliche Wort, keine PIN | `Aenderungen.kt:490-494` |
| P-16/17 | I | Uhrenmodell Wand- vs. Laufuhr; Wechselwirkungen (`location_enforce`↔Ortung, `wifi_min_security`↔Captive-Portal, `restriktionen()` sieht nur eigene) | verschiedene |

**Bedrohungsmatrix (Auszug):**

| Bedrohung | Abgedeckt durch | Lücke |
|---|---|---|
| Stalkerware-Sideload | `unknown_sources`, Zero-Trust, `install_apps` | per User statt global; Play-Remote-Installation über Fremdkonto offen |
| Accessibility/IME-Missbrauch | `accessibility_ime_allowlist` (Festung) | im Alltag ungeschützt; Reaktion alles-oder-nichts |
| Notification Listener/Overlay/Geräteadmin | nur Signale, `permission_guard` | keine DPM-API, nur Detektion |
| Zweitnutzer/Klon/Private Space | `add_user` (Alltag) | `ADD_CLONE/PRIVATE_PROFILE`, `USER_SWITCH` fehlen |
| Netzabfang (VPN/DNS/CA) | `credentials`, `user_ca_watch`, `private_dns_enforced`, `cellular_2g` | VPN-Sperre fehlt, DNS nicht gesperrt, Downgrade |
| Uhr-Manipulation | `config_date_time`+`auto_time`, Hochwassermarke | Marke vergiftbar |
| Persistenz/Factory-Reset | `factory_reset`, `frp_policy`, `safe_boot` | Recovery/Bootloader nicht per DPM (Hardware) |

### 5.4 Wächter (Erkennung, Auslöser, Reaktion)

| ID | Sev | Befund | Stelle |
|---|---|---|---|
| W-01 | **H** | AOA-Allowlist (`manufacturer\|model`, vom Host gesendet) spoofbar → vertrautes Zubehör verhindert den BFU-Neustart bei USB-Forensik [Logik B, Ausnutzbarkeit V] | `Usbkennung.kt:20-22`, `Automaten.kt:142-151` |
| W-02 | **H** | **Verlust der DO-Rolle bleibt still**: Gesundheit WARTET, 6-h-Lauf „übersprungen“, kein `onDisabled`/Ereignis [B, bestätigt] | `WaechterGesundheit.kt:100-125`, `Laufzeit.kt:635-638` |
| W-03 | M | Flutschutz je Art ohne Stufenvorrang: nach 10 harmlosen Ereignissen wird eine folgende GEFAHR nicht gemeldet (Flood-then-hide) | `Flutschutz.kt:258-275` |
| W-04 | M | Entprell-Schlüssel zu grob; Grundlinie verbraucht, verschluckte Ereignisse (Konten, Datenträger, Uhr, Sicherheitsprotokoll) nie wiederholt | `Systemwaechter.kt:230-281` |
| W-05 | M | Melder erkennt nur `IMPORTANCE_NONE`; Kanal-Herabstufung/DND/Listener-`cancel` unbemerkt, Ausfall nur 1× gemeldet | `Melder.kt:104-139` |
| W-06 | M | DNS-Rollback + 24-h-Guard netzübergreifend (= P-06) | `Dnswaechter.kt:105-203` |
| W-07 | M | Fail-open bei Lesefehlern: ZeroTrust, Berechtigungen, Sicherheitslog, Biometrie; `Soll=LEER` sagt Neustartautomaten ab | `Appwaechter.kt:636-876`, `Sicherheitslogwaechter.kt:215-229`, `Reaktionen.kt` |
| W-08 | M | Ungeschützte Ausnahmen brechen den 6-h-Lauf/die Reaktion ab; Sperre/Neustart zuletzt | `Abgleichlauf.kt:389-407`, `Reaktionen.kt:124-179` |
| W-09 | M | Nicht schreibbares Änderungsprotokoll blockiert Schutzänderungen (Zero-Trust, Rechteentzug) | `Paketpfad.kt:77-78` |
| W-10 | M | „Vertraut“/„freigegeben“ nur nach Paketname, ohne Signatur und ohne Bereinigung bei Deinstallation | `Paketpfad.kt:177,188` |
| W-11 | M | Nur User 0 beobachtet; kein `onUserAdded`; `add_user` nur optional | `Verwaltung.kt`, `VigilAdminEmpfaenger` |
| W-12 | M | Nicht beobachtet: `adb_wifi_enabled`, IME, Always-on-VPN, Policy-Access, BFU | `Sicherheitsprotokoll.kt` |
| W-13 | N | Auslöserlatenz (6 h/BILDSCHIRM_AN; Trust-Store-Broadcast ungenutzt; inexakte Alarme) | `Waechterbereich.kt:105-132` |
| W-14 | N | TOFU-Grundlinie unsigniert; `uebernehmen`-Default `MIT_PIN` irreführend | `Grundlinie.kt:429-453` |
| W-15 | N | SIM-/Netzverlust ≥ 5 min gibt Restriktionen der Diebstahl-Sperre frei; Neustart-DoS durch Dritte | `Netzautomaten.kt` |
| W-16 | N/I | Installquelle per Installer-Name spoofbar; Sicherheitsprotokoll im Klartext; App-Labels unbegrenzt | `AppLeser.kt:66-76` |

**Top-Wächter (Auszug):**

| Wächter | Auslöser | Latenz | Fail-Verhalten | Lücke |
|---|---|---|---|---|
| BEDIENUNGSHILFEN/Listener | ContentObserver, 6 h | sofort/≤ 6 h | letzter Stand | Observer-Anmeldung nicht wiederholt |
| GERAETEADMINS | BILDSCHIRM_AN, 6 h | Minuten–6 h | letzter Stand | nur User 0 (W-11) |
| NUTZER_CA | Sicherheitsprotokoll, 6 h | ≤ ca. 2 h | nur 6 h | Trust-Store-Broadcast ungenutzt |
| ZERO_TRUST | Paketsignal | sofort | `aktiv()`-Fehler → aus | fail-open (W-07), Paketname (W-10) |
| KONTEN | Observer, 6 h | sofort | ignoriert Entprellung | verschluckte Ereignisse (W-04) |
| FEHLVERSUCHE | `onPasswordFailed` | sofort (nach Entsperren) | `Soll.LEER` → kein Neustart | DoS-Auslöser (W-15) |
| USB_FORENSIK | USB-Ereignis | sofort | vertrautes AOA → kein Neustart | Host-Spoofing (W-01) |
| DNS_GESUNDHEIT/MELDER | Takt, Netz | Minuten | Rollback + 24-h-Guard / nur 1× Ausfall | Downgrade (W-06), Unterdrückung (W-05) |

---

## 6. Sonderthemen (vom Nutzer angefordert)

### 6.1 Richtlinie „WLAN und Bluetooth bei Sperre“ und Hotspot

**Fazit zur Hypothese „Der Hotspot wird bei aktivierter Policy immer bei Lock ausgeschaltet“: bestätigt, mit
Präzisierung zu Ursache und Auslöser.**

| Punkt | Ergebnis |
|---|---|
| Welche Richtlinie? | Es gibt **keine** Richtlinie, die WLAN/Bluetooth bei Sperre *ausschaltet*. Gemeint ist die Diebstahl-Sperre `lockscreen_lockdown` (Automat #29, `Automaten.kt:57,64-70,90-94`). Sie setzt nur Restriktionen. |
| Gesetzte Restriktionen | `no_airplane_mode`, `no_config_location`, `no_config_wifi`, `no_config_bluetooth`, `no_config_tethering` (+ `no_change_wifi_state`, `no_config_mobile_networks` nur mit Mobilfunkweg) |
| Auslöser | `ACTION_SCREEN_OFF` ohne `isKeyguardLocked`-Prüfung und ohne Verzögerung (`Automaten.kt:23-25,39-45`), also auch ohne Displaysperre |
| Ursache für den Hotspot | Kein Vigil-Code beendet ihn. `no_config_tethering` bewirkt in AOSP `Tethering.java` (`UserRestrictionActionListener` → `stopAllTethering()`) das Beenden; zusätzlich blockiert `isTetheringAllowed()` den Start bis zum Entsperren [AOSP-Quelle gelesen, nicht auf Pixel/OEM geprüft] |
| Nach dem Entsperren | Hotspot bleibt **aus**; kein Merker, keine Wiederherstellung |
| Dokumentiert? | Nein: Texte sagen nur „nicht ändern“; STAND/CHANGELOG/Konzept erwähnen das Beenden nicht; Gerätetests prüften es nicht |

| ID | Sev | Befund |
|---|---|---|
| F-01 | **M** (Agent: hoch) | Laufender Hotspot wird bei jedem Display-aus beendet, undokumentiert und ohne Wiederherstellung. Einstufung: Usability-Bug mit Doku-Lücke, nicht sicherheitskritisch; ich stufe mittel ein. |
| F-02 | M | „Bildschirm aus“ gilt ohne Keyguard-Prüfung als „gesperrt“ (gewollt fail-closed, aber unbegründet für den Hotspot) |
| F-03 | M | Nur die *Konfiguration* wird gesperrt, nicht der Ein/Aus-Schalter: Bluetooth lässt sich bei Sperre per Schnellkachel einschalten [V]; bestehende Verbindungen bleiben |
| F-04 | N | Beschreibungstexte mehrdeutig („gesperrt“ kann als „aus“ gelesen werden), „Wirkung ab M5“ veraltet |
| F-06 | N [V] | Boot im gesperrten Zustand: bei `gesperrt==null` passiert nichts (fail-open), Lücke vor dem Boot-Schritt |
| F-07 | N | Setzfehler (Selbsttest/Besitzliste) im Alltag unsichtbar, nur Wächter-Gesundheit zeigt es |
| F-08 | I | NFC, Wi-Fi Aware/Direct, UWB und BLE-Scans nicht abgedeckt; Notruf bleibt unberührt (positiv) |

**Optionen** (Aufwand/Risiko laut Analyse):

| # | Option | Aufwand | Risiko |
|---|---|---|---|
| V-1 | Texte korrigieren („ein laufender Hotspot wird beim Ausschalten des Displays beendet“) | gering | keines |
| V-2 | Schalter „Hotspot bei Sperre beenden/ausnehmen“ | mittel | Hotspot als Fremdzugriffsweg bleibt offen, Nutzer entscheidet |
| V-4 | Getrennte Schalter WLAN/Bluetooth/Hotspot | mittel | Konfigurationsumfang |
| V-6 | Keyguard-Prüfung oder kurze Verzögerung | mittel | Fenster bis zur Sperrung |
| V-7 | Bluetooth-Schalter nur bei gesperrtem Gerät sperren | gering | trennt Funk bei Sperre (Wearable) |
| V-3 | Hotspot nach Entsperren wiederherstellen | hoch | Start aus dem Hintergrund eingeschränkt, API/OEM-abhängig |
| V-5 | Echtes „Aus bei Sperre“ mit Verzögerung und Merker | hoch | Verbindungsverlust, Race mit Schalter |

**Empfehlung:** V-1 sofort, dann V-6 + V-2 (kleinste sinnvolle Kombination). Ein Gerätetest mit aktivem Hotspot
(Display aus ⇒ aus; entsperrt ⇒ bleibt aus) macht den Befund verbindlich.

### 6.2 Benennungsfunktion (Organisationsname, Sperrbildschirm-Text)

Kein kritischer oder hoher Befund. Die Nachweisregel (frische PIN je Änderung inkl. Zurücksetzen, Biometrie genügt
nicht) und der Änderungspfad sind lückenlos: Ein Fremder ohne PIN kann über UI, Kachel oder Release-Build nichts ändern.
Zustandsmaschine (Merker, `leer = null`, Idempotenz, Boot-Abgleich, Migration, fail-closed) ist stimmig.

| ID | Sev | Befund | Stelle |
|---|---|---|---|
| B-01 | M | Ein ungültiger Anzeigetext lässt `WerteSpeicher.lesen()` für die **ganze** `werte.json` werfen; Fehlversuchs-Schwelle, Komplexität, DNS-Host hängen an einem kosmetischen Feld (Folgen in Wächtern [V]) | `Bedienspeicher.kt:100,156` |
| B-02 | N-M | `pruefwert` = ungesalzenes, gekürztes SHA-256 über niedrig-entropischen Text (Name, Telefonnummer), im Protokoll und Export; per Wörterbuch umkehrbar | `Systemwaechter.kt:17`, `Anzeigetexte.kt:76` |
| B-03 | N | Unsichtbare Namen bestehen die Validierung (ZWJ überall erlaubt, U+2800, U+3164, U+FFA0 …); Bidi-Overrides/ZWSP/BOM werden abgelehnt | `Anzeigetexte.kt:89-96` |
| B-04 | N | Kein NFC, Zählung in Code Points, keine Homoglyphenprüfung, Combining Marks unbegrenzt | `Anzeigetexte.kt:44-70` |
| B-05 | N [V] | Annahme „Grenzen unter Plattformgrenzen“ unbelegt; OEM-Kürzung erzeugt dauerhafte `SOLL_ABWEICHUNG` | `Massnahmen.kt:281-290` |
| B-06 | N | „Gespeichert“-Meldung trotz abgelehntem Auftrag; Soll ohne Wirkung | `EinstellungenViewModel.kt:123-171` |
| B-07 | N | `werteMitPin`/`automatikMitPin` schreiben den kompletten UI-Snapshot (Lost Update; Anzeigeänderung dort ohne Protokollvermerk) | `Bedienung.kt:350-458` |
| B-08 | N | Kein `NO_PERSONALIZED_LEARNING`/Autofill-Ausschluss; Großschreibung „Sentences“ im Namensfeld; `take` kann Surrogate zerreißen | `AnzeigeSeite.kt:163-175` |
| B-09 | N | Zähler/Fehlertext ohne Live-Region; „Höchstens 3 Zeilen“ hart in der Ressource | `AnzeigeSeite.kt:200-222` |
| B-10 | I | PRIVACY.md: „verschwindet mit dem Entfernen der Geräteeigentümer-Rolle“ unbelegt | `PRIVACY.md:32-36` |
| B-11 | I | Debug-Befehl `anzeige_setzen` schreibt ohne PIN (nur Debug, `DUMP`) | `AnzeigeDebugBefehle.kt:46-60` |
| B-12 | I | Vigil setzt keinen Geräte-/Bluetooth-Namen; `dhcp_hostname` begrenzt nur das Senden, Namen werden nur beobachtet | `Systemwaechter.kt:83-150` |

---

## 7. Querschnittsbefunde (konsolidiert)

Mehrere Teilberichte treffen dieselbe Ursache. Zusammengeführt:

| Cluster | Enthaltene IDs | Kern |
|---|---|---|
| **DNS-Downgrade** | P-05, P-06, W-06, C-12 | Rücklesen = Settings, keine Sperre, netzübergreifender Guard, Fallback auf Klartext |
| **Nutzer/Profile/Katalog** | C-06, W-11, P-07, P-08 | Zweitnutzer-/Klon-/Private-Space-Blindheit; Experten-Grenze verhindert neue IDs |
| **Stille Ausfälle** | W-02, W-05, W-07, W-08, F-07, B-01 | Wächter/Meldekanal/Rolle können ausfallen, Gesundheit bleibt „grün“ |
| **Meldeintegrität** | W-03, W-04, W-05, W-13 | Flutschutz, Entprellung, Kanal-Herabstufung, Latenz |
| **Reaktionslogik** | P-02, P-03, W-08, W-09, W-15, C-03, C-05 | Alles-oder-nichts, Protokoll-Abhängigkeit, Notruf-Interaktion, manipulierbare Anrufbedingung |
| **Zeitmodell** | P-01, P-09, P-16, W-13 | Hochwassermarke vergiftbar, Bremse per Uhr/Neustart, inexakte Alarme |
| **Vertrauensbindung** | W-01, W-10, W-14, W-16 | Identität nur über Strings/Paketnamen, unsignierte TOFU-Grundlinie |
| **L3-Kritikliste** | C-08, P-14 | Telefonie-/GMS-Systempakete fehlen |
| **Debug auf Produktivgerät** | C-15, S-09, B-11 | Debug-/Probe-Build bietet PIN-Bypass; organisatorisch ausgeschlossen, nicht technisch |

---

## 8. Priorisierte Maßnahmen

### P1: zeitnah (Sicherheit/Verfügbarkeit, überschaubarer Aufwand)

| # | Maßnahme | IDs | Aufwand |
|---|---|---|---|
| 1 | Rollenverlust (verwaltet→nicht verwaltet, nach 2 Messungen) als GEFAHR-Ereignis; `onDisabled`/`onDisableRequested` auswerten; Meldung ohne Rollenabhängigkeit | W-02 | mittel |
| 2 | AOA-Allowlist nur als Hinweisstufe, nicht als Neustart-Ausnahme; sonst Ausnahme nur nach Pairing-Zeitfenster | W-01 | mittel |
| 3 | Eingabelisten-Rollback: Vorzustand (beide Listen) lesen, im Fehlerfall exakt wiederherstellen; getrennte Mengen für A11y und IME | C-02, C-10 | gering–mittel |
| 4 | Lesefehler als `UNLESBAR` führen, Grundlinie behalten, nach n Fehlern Ausfall melden; bei unbekanntem Soll letzten Stand statt „leer“ | W-07 | mittel |
| 5 | DNS: Rücksetzen nur pro Netz, nie Klartext-Fallback ohne Nutzerwahl; zusätzlich `DISALLOW_CONFIG_PRIVATE_DNS` | P-05, P-06, W-06 | mittel |
| 6 | Flutschutz je Art und Stufe (GEFAHR nie unterdrücken, nur zusammenfassen); Entprell-Schlüssel um Kennung/Tag; Kanalwichtigkeit periodisch prüfen | W-03/04/05 | mittel |
| 7 | Reaktionen als Teilplan je ID; für REAKTION nur „Trio vollständig“ prüfen, Export-Alter als Warnung | P-02, P-03 | mittel |
| 8 | FRP: Konto-IDs zurücklesen und vergleichen | C-01 | gering |

### P2: kurzfristig

| # | Maßnahme | IDs |
|---|---|---|
| 9 | Hotspot/Diebstahl-Sperre: Texte korrigieren (V-1), Keyguard-Prüfung/Verzögerung, optional Hotspot-Ausnahme | F-01–F-04 |
| 10 | `ADD_PRIVATE/CLONE/MANAGED_PROFILE`, `USER_SWITCH`, `onUserAdded`, Nutzerzähler als Fakt | C-06, W-11, P-07 |
| 11 | Funk-Aus: Anrufprüfung (`TelecomManager`/`TelephonyCallback`) und Rücklesen | C-03, C-05 |
| 12 | Vertrauen mit Signaturdigest binden, bei Deinstallation löschen | W-10 |
| 13 | Hochwassermarke nach Neustart begrenzen; PinBremse Restdauer erneuern | P-01, P-09 |
| 14 | Anzeigetexte tolerant lesen (eigene Datei oder Leerwert + Zustandszeile) | B-01 |
| 15 | Ausnahmen je Befehl kapseln; Protokollfehler nie vor restriktive Schutzmaßnahmen stellen | W-08, W-09 |
| 16 | `Waechter/{id}` gegen `Waechter.entries` prüfen; `filterTouchesWhenObscured` am Ziffernblock | S-05, S-06 |

### P3: mittelfristig / Design-Entscheidungen

- Experten-Grenze E-10 (20) anheben oder in Härtung/Komfort teilen; sicherheitsrelevante IDs in Festung (P-07/P-08).
- Pflicht-PIN für Verschärfungen, die Vandalismus erlauben (`install_apps`, `location_enforce`) (P-15).
- Debug-Selbstcheck: `debuggable` + Release-Fingerabdruck leer/abweichend ⇒ Betriebsstart verweigern oder markieren (C-15).
- Direct-Boot-Pfad dokumentieren oder bauen (S-10, W-12).
- `pruefwert` mit gerätelokalem Schlüssel statt ungesalzenem Hash (B-02); Unicode-Härtung (B-03/B-04).
- L3-Kritikliste um `phone`/`telecom`/`gms` ergänzen, besser über Rollen (`RoleManager`) (C-08/P-14).
- Release-Gate: Allowlist exportierter Komponenten und `testOnly=false` abgleichen; Konsist-Regel „kein Netzcode“ (S-07/S-08).
- `Auftrag.Uebernahme` verdrahten oder entfernen; `support-transfer-ownership` nach Migration entfernen (C-14/S-11).

---

## 9. Positive Befunde

- Ein einziger Änderungspfad; Setzen mit Rücklesen; Nachweis erst nach der Kopfzeile; Herkunftsregeln (nur OBERFLÄCHE lockert).
- Keine Wipe-/Ownership-/Reset-Pfade im Code; `device_admin.xml` ohne `wipe-data`.
- Selbstupdate: Doppel-Hash, Zertifikats-/Downgrade-/`testOnly`-Regeln, SAF-Kopie app-privat.
- Manifest: keine Provider, Receiver nicht exportiert (außer systembedingt), Debug-Receiver mit `DUMP` nur im Debug-Sourceset.
- `allowBackup=false`, Extraktionsregeln schließen alle Domänen aus, Logs in Release per R8 entfernt, FLAG_SECURE überall.
- Prüfstelle deterministisch, Vektor-Regression gegen Warden (148 Fälle), Property-Tests, leere detekt-Baseline.
- Biometrieschlüssel wird bei neuer Einlernung invalidiert; PBKDF2 600.000 + Keystore-Pfeffer.

---

## 10. Offene Punkte und Verifikation

| Thema | Was fehlt |
|---|---|
| Gerätetests | Hotspot bei Display-aus; Bluetooth-Schalter bei Sperre; Verhalten von `getOrganizationName`/`getDeviceOwnerLockScreenInfo` (null vs. leer, OEM-Kürzung); `auto_time` API 35; 2G-Hardware-Fähigkeit |
| Negativtests | Fremd-App sendet `USER_PRESENT`/`SIM_STATE_CHANGED` an Vigil (S-01) |
| Quellen | CVE-Angaben aus Aggregatoren gegen Android Security Bulletins prüfen; Android 16 QPR/Android 17 nicht geprüft |
| Recherche-Lücken | Provisioning-Extras-CVEs, PendingIntent-Fehler in DPCs, `transferOwnership`, GrapheneOS-offizielle DO-Aussage |
| Projektstand | E-9-Widerspruch (Release-Schlüssel offen/erledigt) weiterhin zu klären; Emulator auf diesem Rechner nicht lauffähig (QEMU-SIGSEGV) |

---

## 11. Quellen und Teilberichte

Teilberichte (Scratchpad der Sitzung, flüchtig): `analyse-schnittstellen.md`, `analyse-commands.md`,
`analyse-policies.md`, `analyse-waechter.md`, `analyse-funk-sperre.md`, `analyse-benennung.md`,
`recherche-dpc-apps.md`, `recherche-dpc-schnittstellen.md`.

Wichtigste externe Quellen (aus den Recherchen):

- Google: Build a DPC / DPC Security: https://developer.android.com/work/dpc/build-dpc , https://developer.android.com/work/dpc/security
- Android 15/16 Verhaltensänderungen: https://developer.android.com/about/versions/15/behavior-changes-15 , https://developer.android.com/about/versions/16/behavior-changes-16
- AOSP-Spiegel `platform_frameworks_base` (`android16-release`): `DevicePolicyManager.java`, `DeviceAdminReceiver.java`, `UserRestrictionsUtils.java`, `Tethering.java`
- TestDPC: https://github.com/googlesamples/android-testdpc · OwnDroid: https://github.com/BinTianqi/OwnDroid · Headwind: https://github.com/h-mdm/hmdm-android
- Stalkerware-Studie: https://arxiv.org/html/2508.02454v1 · DAAX: https://digitalcommons.njit.edu/fac_pubs/7930
- CVEs (Sekundärquellen): CVE-2025-48633, CVE-2026-0068, CVE-2026-0055, CVE-2024-29748

---

## 12. Umsetzungsstand (13.10.2026, nach „alle Punkte abfrühstücken“)

Umgesetzt mit Tests; Gate (spotless, detekt, Unit-Tests, lint) grün, detekt-Baseline leer. **Nichts am Gerät geprüft.**

| Bereich | Umgesetzt | Bewusst offen (Grund) |
|---|---|---|
| Wächter | W-02 (Rollenverlust GEFAHR, `onDisabled`/`onDisableRequested`), W-03 (eigenes GEFAHR-Kontingent, Sammelmeldung), W-04, W-05, W-07, W-08, W-09, W-10 (Signaturbindung), W-11 (`onUserAdded`), S-02, S-05, S-06 | W-12, W-13 (neuer Empfänger), W-14 Rest (HMAC-Grundlinie), W-16 |
| Geräte/DNS | C-01, C-02, C-03, C-05, C-06 (drei Profil-Restriktionen an `add_user`, E-10 bleibt 20), C-07, C-08/P-14, P-05, P-06/W-06 (Guard je Netz), S-08 (Konsist-Regel) | C-10 Persistenz-Trennung (modulübergreifend), Nutzerzähler/MTE, Klartext-Fallback nur nach Nutzerwahl, `support-transfer-ownership` (Migration E-1), C-14 nur dokumentiert |
| Kern/Hotspot | P-01, P-02, P-03, P-09b/P-10, P-12, P-13, P-15, W-01 (AOA nur Hinweisstufe, Neustart bleibt), W-15 (60 min), V-1, V-2 (Schalter „Hotspot bei Sperre nicht beenden“), V-6 (10 s Keyguard-Nachprüfung), F-06 | P-09a (nicht unterscheidbar von abgelaufener Sperre) |
| Benennung/Tools | B-01 bis B-10, C-15 (Debug-Warnung), S-03, S-04, S-07 (testOnly + Export-Allowlist) | `enforceIntentFilter` (nur per Gerätetest absicherbar) |

**Bewusste Abweichung von Warden:** P-02. Die Reaktion prüft das Trio nur beim Vervollständigen; der Vektor
`l1_trio.json/l1_regel_zielmenge_ohne_export` wird im Test als dokumentierte Abweichung geführt (Datei unverändert, Prüfsumme stimmt).

**Verhaltensänderungen, die du kennen solltest:**
- Bei Display-aus ohne Entsperrung wartet die Diebstahl-Sperre 10 s auf den Keyguard (V-6).
- C-05: Ohne `READ_PHONE_STATE` zählt ein reiner VoIP-Anruf nicht mehr als Anruf (blockiert den Defensiv-Neustart nicht).
- W-01: Mit `forensik_schutz` startet das gesperrte Gerät auch beim Anstecken an vertrautes Zubehör neu.
- W-15: Netzverlust gibt die Diebstahl-Sperre erst nach 60 min frei (vorher 5).
- Debug-Build mit hinterlegtem Release-Fingerabdruck erzeugt eine WARNUNG (C-15).

**Gerätetests nötig:** Hotspot (Display aus, V-6/V-2), `taskAffinity=""` am Kiosk (S-04), Eingabelisten-Rollback (C-02),
Notruf/Funk-Aus (C-03), `DISALLOW_CONFIG_PRIVATE_DNS`-Wirkung (P-05), `onDisabled`-Meldung (W-02).
