# Bericht: Analyse, Stand der Technik und Verbesserungsvorschläge für Vigil (09.10.2026)

**Gegenstand:** `vigil/` (Stand `91fa27c`, Version 0.8.2, versionCode 10), Device-Owner-Härtung für
Android 15+ (`de.ble1st.vigil`). **Methode:** statische Code- und Dokumentationsanalyse (alle 10 Module,
`build-logic`, `config/`, `tools/`, `docs/`) plus Recherche zum Stand der Technik (Quellen in §3, teils
mit Abrufdatum 09.10.2026). **Kein Build, kein Emulator** – die Bewertung beruht auf Quelltext, Tests und
Recherche, nicht auf einem lokalen Lauf; `tools/pruefen.sh` bleibt vor dem nächsten Commit Pflicht.
**Bewertungsskala:** 0–10 je Kategorie, gewichtet; Gesamtscore in §4.

---

## 1. Was die App leistet (Funktionsanalyse)

Vigil macht ein privates Android-15+-Gerät als **Device Owner** widerstandsfähig gegen zwei Bedrohungen
(Konzept §1.1): **K-B** (Alltags-Schadsoftware/Stalkerware – insb. neue Bedienungshilfen, Zugriffe, ADB,
Nutzer-CAs, auffällige Apps) und **K-C** (Gerät in fremder Hand – Displaysperre geschwächt, Biometrie neu,
USB bei Sperre, Diebstahl). Gegen Staatstrojaner (K-A) wirkt sie nur mittelbar (Patches, 2G-Sperre,
Neustarts). Sie ist der schlanke Nachfolger von Warden (Konzept §1.2: statt 323 Dateien/65 908 Zeilen,
Rust-Kern, 24 Änderungswegen, 87 sichtbarem Katalog, 16 Kanälen, 28 Activities → 10 Module, ein
Änderungspfad, 48 Katalog-IDs, 3 Kanäle (+1 Reserve), 1 Activity + 2 Spezial-Activities).

### 1.1 Funktionsgruppen

| # | Funktion | Wo | Kernpunkte |
|---|---|---|---|
| F1 | **Der eine Änderungspfad** | `kern/aenderung/Aenderungen.kt` | Jede Richtlinien-/App-/Kiosk-/Reaktionsänderung läuft durch `ausfuehren()`: Lage lesen → planen → Herkunftsregel → Selbsttest fail-closed → Prüfstelle → frischer PIN-Nachweis → Kopfzeile ins Protokoll → Soll vormerken → setzen + rücklesen → Soll abschließen → Schrittzeilen. 10 Stufen, jede kann ablehnen, bevor etwas wirkt. |
| F2 | **Prüfstelle** | `kern/pruefstelle/` (L01–L11, 19 Codes) | Reine, deterministische Funktion `bewerten(Anfrage, Fakten) → Urteil` ohne Android. Regeln: L1 Trio/ADB-Wort, L2 Ausstiege/Kiosk, L3 kritische Pakete, L4 System-IME, L5 Netzweg, L6 Komplexität, L7 Update, L8 Uhr, L11 Freigaben + `FAKTEN_UNLESBAR`. Semantik per Warden-Vektoren regressionstestgesichert (123/148 anwendbar). |
| F3 | **Katalog & Profile** | `kern/katalog/Katalog.kt`, `kern/profil/` | 48 IDs: 26 Kern (Alltag 16, Festung +8, Einzelschalter 2), 7 Zusatz „Unterwegs“, 15 Experte (Cap 20). Stufen **Alltag ⇄ Festung** als Zielzustand, Zusatz additiv, Einzelschalter unangetastet. Wechsel nur als Diff mit Vorschau und PIN-Nachweis. |
| F4 | **Wächter** | `kern/waechter/` + `waechter/` (Leser) + `laufzeit/` (Takt) | 13 Wächter (10 Pflicht + 3 optional, Konzept §1.2), 30 Ereignisarten, Entprellung 60 s, Flutschutz 10/Art/h persistent (E-34). K-B: Bedienungshilfen, Zugriffe (Notification/Autofill/Overlay), ADB, Nutzer-CA, App-Prüfung, Berechtigungen. K-C: Displaysperre, Biometrie (Kanarienschlüssel), Konten, Boot/Neustart, Datenträger, Uhr. Dazu Soll-Abgleich, Kettenwächter, Ausweg-Bewerter, Sicherheitsprotokoll. Befunde getrennt in **Ausfall** (technisch) und **Zustand** (z. B. keine Codes). |
| F5 | **Reaktionen** | `kern/reaktion/` | Feste Tabelle 30 Ereignisarten × 10 Aktionen (kein freier Editor): melden, sperren, BFU-Neustart; Sperren/Neustart wählbar pro Ereignis (`Auftrag.Reaktionswahl`, E-13). Neustart nur AFU, max. 1×/10 min, Anruf-Regel. |
| F6 | **Protokollkette** | `kern/protokoll/Kette.kt`, `daten/protokoll/JsonlProtokollDatei.kt` | JSON Lines: Laufnummer, SHA-256-Vorgänger, HMAC-SHA256 (Keystore, TEE/StrongBox). Schreibreihenfolge Zeile + `fsync` **vor** atomarem Kopf – Stromausfall ergibt „Abbruch“, nie „Bruch“. Kürzung (2 100 → 2 000 Zeilen, 4 MiB-Obergrenze) mit signiertem Vermerk; Archivierung bei Schlüsselverlust (E-38). Kettenprüfung INTAKT/ABBRUCH/BRUCH/nicht prüfbar. |
| F7 | **PIN & Codes** | `kern/sicherheit/` | Vigil-PIN (6–16 Ziffern) + 5 Wiederherstellungscodes + Class-3-Biometrie + Notfall-PIN. PBKDF2-HMAC-SHA256 (120 000 Iterationen, Salz 16 B), gepfeffert über nicht exportierbaren Keystore-HMAC. Fehlversuchs-Drosselung (elapsedRealtime + Wanduhr). `FrischePin`: Nachweis ≤ 30 s, einmalig, an exakt die Diff-IDs gebunden; bei aktivem fremdem Dienst nur Einmal-Token (E-31) – die Kachel-PIN-Lücke ist strukturell geschlossen. |
| F8 | **Automaten (App-Logik)** | `kern/automatik/`, `laufzeit/automatik/` | Diebstahl-Sperre (WLAN/BT/Tethering/Mobilfunk bei Sperre), USB-Auto-Sperre bei Display aus, Forensik-Neustart in BFU (nur AFU, vertrautes AOA-Zubehör ausgenommen), Inaktivitäts-Neustart (`setAndAllowWhileIdle`), Funk-Auto-Aus, SIM-Frist, Netzwerg-Automatik, Vigil-Kiosk (Lock Task, Besitzerliste, Start über eigene Activity-Alias). |
| F9 | **Selbstupdate & Integrität** | `kern/update/`, `geraet/Installierer.kt`, `laufzeit/update/` | Update aus Datei (SAF/microSD): DO, keine Installationssperre, ≤ 100 MiB, gültige APK, gleicher Paketname, **identisches Signaturzertifikat**, keine Test-Version, **neuere Version**; SHA-256 zweimal geprüft; `PackageInstaller`-Session ohne Nutzerdialog. Signatur-Selbstprüfung beim Start (fremde Signatur/Debugger/Release → Gefahr/Warnung), Prozessenden-Erfassung (`getHistoricalProcessExitReasons`), Backup-Status. |
| F10 | **Bedienoberfläche** | `ui/` (10 057 Zeilen), `design/` | Jetpack Compose + Material 3 („Wald“-Design, keine dynamischen Farben – Statusfarben nie harmonisiert), typisierte Navigation-Routen, ein ViewModel je Seite mit `StateFlow` (MVVM/UDF), Live-Regionen, 48-dp-Ziele, 200-%-Referenzbilder. Bereiche: Start, Schutz (Katalog/Richtlinie/Apps/Eingabe), Wächter (Meldungen/Reaktionen/Automatik/Kiosk), Protokoll (Protokoll/Export/Export-Prüfen/Sicherheitsprotokoll/Wochenbericht), Einstellungen (inkl. Update, Info, FRP-Konten, PIN ändern), Nachweis (PIN/Codes/Biometrie), Einführung. |
| F11 | **Laufzeit & Taktung** | `laufzeit/` | `VigilAdminService` (Prozessanker, dynamische Empfänger), Boot-Abgleich (`BOOT_COMPLETED`/`MY_PACKAGE_REPLACED`), ein Strang (`limitedParallelism(1)`), Worker-Takte 6 h/24 h/7 d (WorkManager, KEEP) + beschleunigte Boot-Arbeit, 2 Quick-Settings-Kacheln, Sitzungsende (Display aus/Hintergrund → Frische verfällt). |
| F12 | **Release & Werkzeug** | `tools/`, `app/build.gradle.kts` | Release nur lokal (`tools/release.sh`: apksigner v3 + Lineage, Fingerabdruck-Vergleich, apkanalyzer, SHA256SUMS, R8-Mapping, Tag); Schlüssel außerhalb des Repos (E-9), `assembleRelease` bricht ohne Fingerabdruck ab (E-98). Build-Typen `r8test` (R8-Prüfbau) und `updateProbe` (vc+1). `tools/pruefen.sh` als lokale CI-Ersatzkette (E-104). Emulator-AVD `vigil-api35` mit Snapshot `vigil-do-basis`. |

### 1.2 Sicherheitsinvarianten (Konzept §6.2, per Architekturtest erzwungen)

1. Keine Abschwächung ohne frischen, einmaligen, an die Diff-IDs gebundenen Nachweis.
2. Vigil löscht nie Nutzerdaten (kein `wipeData`/`wipeDevice` im gesamten Code – Konsist-Regel).
3. Notruf, Telefon, Notfall-Apps, Systemoberfläche, aktive System-Tastatur werden nie pausiert; Neustart wartet Anrufe ab.
4. Der eigene Update-Weg wird nie gesperrt.
5. Richtlinien ändern sich nur über `Aenderungen`; Abgleich/Reaktionen schalten nur ein.
6. Unlesbare Fakten verweigern Verschärfungen (fail-closed).
7. Aussperr-Verschärfungen brauchen prüfbaren Ausweg + Bestätigungswort.
8. Jede Änderung und Ablehnung steht im Protokoll, die Zeile liegt vor dem Kettenkopf auf der Platte.

---

## 2. Architektur und Kennzahlen

```
vigil/
├─ kern/          Kotlin/JVM, keine Android-/Coroutine-Abhängigkeit (Konsist erzwungen)
│                 modell, katalog, profil, pruefstelle, plan, aenderung, ereignis,
│                 reaktion, protokoll, bericht, waechter (rein), sicherheit, update, ports
├─ testing/       Fakes, Generatoren, Eigenschaftstest-Hüllen (JVM)
├─ daten/         Atomare JSON-Dateien (Temp+fsync+rename+Dir-fsync), Protokolldatei, Keystore
├─ geraet/        einzige DPM-Setter (Massnahmentabelle 48/48), FaktenSammler, Neustart, Pakete
├─ waechter/      nur Leser (nie :geraet) – Konsist-Regel
├─ laufzeit/      VigilAdminService, Empfänger, Worker, Kacheln, Melder, ein Strang
├─ design/        Wald-Tokens, VigilTheme, 8 Grundkomponenten (domänenfrei)
├─ ui/            NavHost + Seiten als Pakete; kennt weder Speicher noch Gerät
├─ app/           MainActivity, VigilDeviceAdminReceiver, manuelle Verdrahtung (Dienste)
├─ pruefung-architektur/  61 Konsist-Tests (Importgrenzen, Setter-Positivlisten, …)
└─ testapk/       Installations-Probe für den Emulatortest
```

Datenfluss (Konzept §4.5): Bedienung/Kachel/Stufe und System-Ereignisse → `ui/ViewModel` → `Auftrag` →
`Aenderungen` (1 Plan → 2 Prüfstelle → 3 FrischePin → 4 Soll → 5 `Geraet` → 6 Protokoll) → DPM;
Ereignisse → Wächter → `Reaktionen` → Melder/`Geraet`. `Geraet.setzen` ruft außerhalb des Pfads nur
`laufzeit/automatik` auf (Konsist-Positivliste).

| Modul | main (gesamt / code-only) | test | Bemerkung |
|---|---|---|---|
| kern | 12 481 / 8 142 | 7 829 | enthält Doku-lastige KDoc; 19 Prüfcodes, 48 Katalog-IDs |
| testing | 1 138 / 889 | – | Fakes + `fuerAlle`-Eigenschaftshüllen |
| daten | 2 742 / 1 906 | 1 548 | inkl. PD1/PD2-Eigenschaften auf echten Dateien |
| geraet | 2 034 / 1 317 | 956 | einzige SDK-Weiche (API 36, auto_time) |
| waechter | 629 / 434 | 250 | reine Leser |
| laufzeit | 2 468 / 1 762 | 873 | Worker, Empfänger, Melder, Kacheln |
| design | 1 201 / 998 | 436 | inkl. Kontrast- und Katalog-Screenshot-Tests |
| ui | 10 057 / 8 275 | 3 681 | größtes Modul; Roborazzi-Seitenbilder |
| app | 2 846 / 2 089 | 414 | Verdrahtung, Activities, Dienste |
| **Gesamt** | **35 596 / 25 812** | **15 987** | Test/Main-Verhältnis 0,45 |

**Tests:** 745 `@Test`-Methoden (inkl. 61 Konsist-Architekturtests), laut STAND zuletzt „855 Tests grün“
(M7 Dl. 1) inkl. parametrisierter Zählung; 41+ Eigenschaftstests à 2 000 Fälle (kotest-property, fester
Startwert) zu Prüfstelle, Pfad, Profilen, Protokoll (PD1/PD2), Update (PU/PI); Warden-Vektoren als
Regression (123/148 anwendbar, 25 begründet ausgeschlossen); Robolectric (offline, android-all-JAR über
Gradle) für Android-Module; Roborazzi-Screenshot-Tests für Komponenten und Seiten.

**Zielerreichung Größenordnung:** Konzept §1.2 setzte „≤ 12 000 Zeilen Kotlin main“ als Ziel (Warden:
65 908). Ist: **35 596 Zeilen gesamt (25 812 code-only)** – das Ziel ist ≈ 3× überschritten, vor allem
durch `:kern` (12 481) und `:ui` (10 057). Funktional ist das Wachstum M4–M7 geschuldet (Wächter,
Berichte, Kiosk, Update, Sicherheit); die Doku-Dichte ist hoch. Das Konzept-Ziel sollte entweder
aktualisiert oder `:ui` weiter aufgeteilt werden (siehe V-15).

---

## 3. Stand der Technik (Recherche, 09.10.2026)

### 3.1 Android-Plattform: Device Owner, Härtung, Android 16/17

- **Device-Owner-Modell:** Vigil nutzt ausschließlich die DO-Rolle eines voll verwalteten Geräts
  (kein Profile Owner/Arbeitsprofil) – konsistent mit der Zielgruppe (Konzept §3). `device_admin.xml`
  deklariert genau die genutzten Policies (`limit-password`, `watch-login`, `force-lock`,
  `disable-keyguard-features`, `disable-camera`) plus `support-transfer-ownership` – **Best Practice
  erfüllt** (nur benötigte Policies, kein `wipe-data`).
- **SecurityLog:** `setSecurityLoggingEnabled` + `retrieveSecurityLogs`/`retrievePreRebootSecurityLogs`
  mit Callback `onSecurityLogsAvailable` ist der dokumentierte Enterprise-Weg (developer.android.com/work/dpc/security)
  – so umgesetzt, inkl. Vor-Neustart-Logs und Duplikat-Vermeidung.
- **Android 16 (API 36) Enterprise-Neuerungen** (developer.android.com/work/versions/android-16):
  `DISALLOW_THREAD_NETWORK` (Thread/Matter-Funk sperrbar), `DevicePolicyManager.setAppFunctionsPolicy`
  (App-Functions-/Cross-App-Orchestrierung steuerbar), `setAutoTimePolicy`/`setAutoTimeZonePolicy`.
  Vigil deckt `setAutoTimePolicy` ab (die eine SDK-Weiche); **Thread-Netzwerk, App-Functions und
  Auto-Time-Zone sind nicht im Katalog** (V-04, V-06, V-07).
- **Advanced Protection (Android 16):** `AdvancedProtectionManager` (API 36, `isAdvancedProtectionEnabled`
  + Callback) erlaubt Apps, bei aktivem AAPM „ihre eigenen Sicherheitsmaßnahmen“ einzuschalten
  (developer.android.com/privacy-and-security/advanced-protection-mode). Vigil liest nur + Callback und
  setzt nie (E-Design „folgt Änderungen“) – **korrekt**, es gibt keine Setter-API. Android 17 bringt
  AAPM als Enterprise-Policy (Bayton, Mai 2026) – ab dann per DPM setzbar; heute Read-only richtig.
- **Android 17 (API 37, targetSdk von Vigil):** Certificate Transparency default-on (Vigil: kein
  Netzwerk – N/A), Local-Network-Pflicht (N/A), HID-Datastream-Gating (N/A), striktes
  RemoteViews-Speicherlimit (N/A – Kacheln sind `TileService`, keine RemoteViews), Orientation-/Resizability-
  Restriktionen auf sw600dp+ ignoriert (→ Large-Screen-Test empfehlenswert, V-09).
  Play-Pflicht „target API 36 ab 31.08.2026“ betrifft Vigil nicht (kein Play-Vertrieb).
- **Background Work:** WorkManager ist die empfohlene Basis für deferrable periodische Arbeit; in Doze
  werden Periodic Works verschoben (maintenance windows), `setExpedited` für zeitkritische Arbeit
  (developer.android.com/develop/background-work/background-tasks/persistent). Vigil: 6 h/24 h/7 d KEEP
  + expedited Boot-Arbeit + `setAndAllowWhileIdle` nur für den Inaktivitäts-Neustart – **konform**;
  Doze-Drift des 6-h-Takts wird durch Boot-Abgleich, Ereignis-Empfänger und „Jetzt prüfen“ kompensiert.

### 3.2 Kryptografie & Schlüssel

- **OWASP Password Storage Cheat Sheet (2023, bestätigt 2025):** PBKDF2-HMAC-SHA256 mit **600 000
  Iterationen** empfohlen (cheatsheetseries.owasp.org). Vigil: 120 000, mit dokumentierter Anhebung nach
  Messung am Core-M6 (PinHash.kt KDoc) – **offener Punkt** (V-01). Der Keystore-Pfeffer (nicht
  exportierbarer HMAC) macht Offline-Angriffe ohnehin gerätegebunden; die Iterationen sind zweite Linie.
- **Android Keystore (source.android.com/docs/security/features/keystore + /attestation):** TEE/StrongBox
  bevorzugt (`setIsStrongBoxBacked`, `FEATURE_STRONGBOX_KEYSTORE` prüfen), Zweckbindung
  (`PURPOSE_SIGN` nur), `setInvalidatedByBiometricEnrollment(true)` für den Biometrie-Schlüssel +
  `KeyPermanentlyInvalidatedException` abfangen – Vigil macht beides (BiometrieSchluessel,
  KanarienSchlüssel). **Schlüssel-Attestierung** (`setAttestationChallenge`, Zertifikatskette gegen
  Google-Root prüfen) fehlt; `KeyInfo.securityLevel` allein ist kein Nachweis (V-02).
- **Tamper-evident Logging (Crosby/Wallach 2009; Schneier/Kelsey forward integrity):** Hash-Kette +
  pro-Eintrag-MAC + Truncation-Marker + offline verifizierbare SHA-Kette ist Stand der Technik; ein
  HMAC-Schlüssel ohne Forward Security ist für ein On-Device-Log mit monatlichem Export vertretbar.
  Vigil erfüllt das Muster inkl. fsync-Reihenfolge und signierter Kürzung – **Best Practice erfüllt**.
  Das angekündigte Offline-Prüfskript existiert allerdings nicht (V-03).

### 3.3 UI: Jetpack Compose

- **Architektur:** Offizielles Muster ist MVVM + unidirektionaler Datenfluss: ViewModel exponiert
  `StateFlow`, Compose konsumiert, Events gehen nach oben (developer.android.com/develop/ui/compose/architecture).
  Vigil setzt das konsequent um (ein ViewModel je Seite, `StateFlow`, Aufträge nur über `Aenderungen`).
- **Navigation:** Typisierte Routen (Navigation Compose 2.10) – modern, typsicher.
- **Plattform-Verhalten:** Edge-to-Edge (seit targetSdk 35 erzwungen) wird aktiv via `enableEdgeToEdge()`
  in allen Activities gesetzt; predictive Back ist ab targetSdk 36 default-on (nicht deaktiviert –
  korrekt). Strong Skipping ist in aktuellen Compose-Versionen default – Vigil profitiert ohne
  Zusatzaufwand.
- **Performance:** Offizielle Empfehlung: **app-spezifische Baseline Profiles** + Macrobenchmark
  (developer.android.com/develop/ui/compose/performance/bestpractices), `derivedStateOf`, stabile
  Lazy-List-Keys, stabile State-Klassen. Vigil hat **kein Baseline Profile und kein Benchmark-Modul**
  (V-05) – für eine App, die nach jedem Boot schnell prüfen muss, die größte Performance-Lücke.

### 3.4 Persistenz

- **DataStore vs. SharedPreferences:** Google empfiehlt DataStore (asynchron, konsistent,
  transaktional, Korruptionsbehandlung) als Ersatz für SharedPreferences
  (developer.android.com/topic/libraries/architecture/datastore). **DataStore exponiert jedoch kein
  fsync/commit-Hook** – für Vigils Invariante „Soll durable vormerken, bevor die DPM-Wirkung läuft“
  ist ein synchroner, fsync-gesicherter Schreibpfad nötig. Die eigene `AtomareDatei`-Lösung
  (Temp + `fsync` + atomarer `rename` + Verzeichnis-`fsync`) mit Schemafeld `v`, additiven Migrationen
  und Eigenschaftstests (PD1/PD2 auf echten Dateien) ist eine **begründete, bessere Abweichung** –
  die Begründung steht in `JsonSpeicher.kt` (V-17: aktuell halten).

### 3.5 Self-Update (Sideload)

- Best Practice (apksigner-Workflow, faktisch konsistent über mehrere Quellen 2025/2026):
  **Signaturzertifikat gegen veröffentlichten Fingerabdruck prüfen + Datei-Hash (SHA-256) verifizieren,
  bevor installiert wird**; kein Downgrade; System würde eine ungültige Signatur ohnehin ablehnen,
  aber die manuelle Prüfung schützt vor Repackaging *vor* der Installation. Vigil prüft Paketname,
  identisches Zertifikat, neuere Version, zweimal SHA-256, Größe, DO-Session ohne Nutzerdialog –
  **Best Practice erfüllt**. Ergänzbar: `signingCertificateHistory` (v3-Lineage) gegen den hinterlegten
  Fingerabdruck prüfen (E-103, V-08) und Post-Install-Re-Verifikation (MY_PACKAGE_REPLACED →
  Signatur + Selbsttest; letzteres läuft bereits über den Boot-Abgleich).

### 3.6 Build, Tests, Qualität

- **Gradle:** Version Catalog + Convention-Plugins (`build-logic`, includeBuild), Configuration Cache,
  Build Cache, `RepositoriesMode.FAIL_ON_PROJECT_REPOS`, zentrale SDK-Versionen – State of the Art.
  AGP 9.4.0, Kotlin 2.4.20 (neueste stabile Linie), Compose BOM 2026.09.0.
- **Kotlin 2.4:** Context Parameters und Explicit Backing Fields sind stable (kotlinlang.org/docs/whatsnew24)
  – für neue Kern-APIs prüfenswert (V-14), kein akuter Handlungsbedarf.
- **Statische Analyse:** detekt 1.23.8 als CLI (letzte stabile; 2.0 Alpha) + Konsist-Architekturtests
  (61 Regeln: Importgrenzen, Setter-Positivlisten, Geheimnis-`toString`, kein Löschcode, eine SDK-Weiche)
  + Lint mit Sicherheits-Checks als `error` (`config/lint/lint.xml`) – dreistufig, vorbildlich.
- **Tests:** JUnit 5 (JVM) + JUnit 4/Robolectric (Android, offline android-all), kotest-property für
  Eigenschaften, Roborazzi für Screenshots, Konsist für Architektur, Emulator-AVD mit Snapshot +
  `r8test`-Rauchbau – mehrstufig und aktuell.
- **Kein CI (E-104):** bewusst (privates Repo); `tools/pruefen.sh` ersetzt die frühere Actions-Kette
  lokal inkl. Wrapper-Prüfsumme und „alles aus einem Lauf“. Verankerung per pre-commit-Hook möglich (V-13).

---

## 4. Bewertung

Skala 0–10 (10 = Stand der Technik vollständig umgesetzt). Gewichtung nach Risiko für ein
Sicherheitsprodukt.

| Kategorie | Gewicht | Score | Begründung |
|---|---|---|---|
| Architektur & Modultrennung | 20 % | **9,5** | Klare Grenzen (`:kern` ohne Android/Coroutines, `:waechter` nie `:geraet`, `:ui` ohne Speicher/Gerät), ein Änderungspfad, Ports/Fakes, 61 Konsist-Regeln. Abzug: Größenwachstum über das Konzept-Ziel hinaus (35,6k vs. ≤ 12k Zeilen). |
| Sicherheit: Krypto, PIN, Protokollkette | 20 % | **9,0** | PBKDF2 + Keystore-Pfeffer, konstantes Vergleichen, Einmal-Nachweise, HMAC-Kette mit fsync-Reihenfolge und Kürzungsvermerk, Selbsttest fail-closed. Abzüge: 120k statt OWASP-600k-Iterationen (V-01), keine Key-Attestierung (V-02). |
| Geräte-Härtung & Plattformabgleich | 15 % | **8,5** | 48/48 Maßnahmen, Rücklesen je ID, FRP, SecurityLog, AAPM read-only, einzige SDK-Weiche. Abzüge: Thread-Netzwerk (API 36), App-Functions-Policy, Auto-Time-Zone noch nicht im Katalog (V-04, V-06, V-07). |
| UI/Compose & Barrierefreiheit | 10 % | **9,0** | MVVM/UDF, typisierte Routen, Edge-to-Edge, Live-Regionen, 48-dp-Ziele, Kontrasttests aller Tokens, 200-%-Bilder. Abzug: keine Large-Screen-Referenz (V-09). |
| Tests & Qualitätssicherung | 15 % | **9,5** | 745 Testmethoden + 61 Konsist + 41+ Eigenschaften à 2 000 Fälle, Warden-Vektor-Regression, Robolectric offline, Roborazzi, r8test + apkanalyzer. Abzug: keine androidTest-Instrumentation auf echtem Gerät (bewusst: Emulator deckt ab). |
| Build, Release & Tooling | 10 % | **9,0** | Schlüssel außerhalb des Repos, v3 + Lineage, Fingerabdruck-Pflicht, Wrapper-Prüfsumme, ein-Lauf-Prüfkette, Emulator-Skripte. Abzug: kein CI (bewusst, E-104), `protokoll-pruefen.kts` fehlt (V-03). |
| Dokumentation & Wartbarkeit | 5 % | **8,5** | Konzept/Plan/STAND/CHANGELOG vorbildlich dicht, KDoc mit Bezügen. Abzüge: Konzept-Größenziel überholt, ein angekündigtes Werkzeug fehlt (V-03), Konzept-Tabellen teils von der Implementierung überholt (z. B. „Installationssperre gestrichen“ vs. L7-geschützt umgesetzt). |
| Performance & Betrieb | 5 % | **7,5** | Doze-konforme Taktung, kein Hauptfaden-Arbeit, ANR-Befunde behoben. Abzug: **keine Baseline Profiles, kein Benchmark** (V-05) – Kaltstart nach Boot ist für einen Wächter kritisch. |
| **Gesamt (gewichtet)** | 100 % | **≈ 9,0 / 10** | Ausgereiftes, sicherheitsbewusstes Produkt mit dokumentierten, begründeten Abweichungen; die Lücken sind bekannt und behebbar. |

**Bewusst so – gegen Recherche geprüft und bestätigt (keine Änderung empfohlen):**
DataStore-Verzicht zugunsten fsync-gesicherter atomarer Dateien; manuelle Verdrahtung statt DI-Framework
(10 Module, volle Testbarkeit, keine Laufzeit-Magie); kein CI (privates Repo); keine dynamischen
Farben (Statusfarben müssen auch bei System-Theming eindeutig bleiben); kein eigener Löschcode (E-8);
keine Sensor-Rechte für fremde Apps (ab targetSdk 35 `SecurityException`);
`allowBackup=false` + beide Regeldateien; Simulatoren nur in `src/debug` (r8test + apkanalyzer belegt).

---

## 5. Konkrete Verbesserungsvorschläge

Priorisierung: **P1** vor „Go für den Core-M6“ (M9), **P2** mit Android-16-Gerät/danach, **P3** Backlog.
Aufwand in KI-Stunden (Agentenlaufzeit, wie Konzept üblich).

### P1 – vor dem Gerätebetrieb

**V-01 – PBKDF2-Iterationen messen und anheben (OWASP-Konformität)**
*Befund:* `PinVerfahren.ITERATIONEN = 120_000` (kern/sicherheit/PinHash.kt); OWASP empfiehlt 600 000 für
PBKDF2-HMAC-SHA256 (Cheat Sheet 2023/2025). Die Anhebung ist im KDoc als „nach Messung am Core-M6 in M2“
geplant, aber nie erfolgt – M9 wartet auf das Gerät.
*Vorschlag:* Am Core-M6 messen (Ziel laut KDoc ≈ 250–400 ms je Prüfung inkl. HMAC, fünf Codes je
Eingabe), dann `ITERATIONEN` anheben; bestehende Hashes werden per `PinVerfahren.anheben` nach
richtiger Eingabe neu berechnet – kein Formatwechsel nötig. Eigenschaftstest „Anhebung erhält
Bestehendes“ existiert; Messung als Emulatortest-Karte auf dem Core-M6 dokumentieren.
*Aufwand:* gering. *Nutzen:* Konformität mit OWASP; zweite Linie hinter dem Keystore-Pfeffer.

**V-02 – Key-Attestierung für Protokoll- und PIN-Schlüssel**
*Befund:* `AndroidSchluesselquelle` prüft nur `KeyInfo.securityLevel` (TEE/STRONGBOX/SOFTWARE) – das ist
kein kryptografischer Nachweis (source.android.com: erst Attestierung gegen den Google-Root beweist
Hardware-Backing). Bei einem Produkt mit K-A-Anteil im Bedrohungsmodell ist das eine echte Lücke.
*Vorschlag:* Bei Erzeugung von `vigil_protokoll_mac` und `vigil_pin_pfeffer` ein Attestation-Challenge
setzen (`setAttestationChallenge`), die Zertifikatskette verifizieren (Root = Google Hardware
Attestation Root, `android.keystore` Schlüssel), den Fingerabdruck der Kette speichern und das
Ergebnis als Wächter-Zustand („Schlüssel attestiert / nicht attestierbar“) führen; SOFTWARE ⇒
bestehende WARNUNG. Kanarienschlüssel ebenso. Export/Info zeigen die Attestierung an.
*Aufwand:* mittel (neues Schlüssel-V2-Format additiver Migration, Konsist-Regel „nur in :daten“
beachten). *Nutzen:* Nachweis statt Annahme; frühzeitige Erkennung von Emulator/Root im Feld.

**V-03 – `tools/protokoll-pruefen.kts` nachliefern (Doku-Code-Drift)**
*Befund:* Konzept §5c und PLAN V1 verweisen auf ein „50-Zeilen-Skript“, das die SHA-Kette **ohne
Schlüssel** offline prüfbar macht – es existiert nicht in `tools/`. Der monatliche Export (mit
Erinnerung) ist ohne dieses Skript am PC nicht gegen Kürzung prüfbar; die Kettenprüfung läuft nur am
Gerät.
*Vorschlag:* Skript anlegen (JSONL lesen, `prev`-SHA-256-Kette ab `n=1` prüfen, Kopf vergleichen,
Kürzungsvermerk erkennen, INTAKT/ABBRUCH/BRUCH ausgeben – HMAC bleibt geräteseitig); in README und
Konzept §5c verlinken; Konsist-Test „Werkzeug referenziert Dateien, die existieren“ ergänzen.
*Aufwand:* gering. *Nutzen:* schließt die Lücke zwischen Export und unabhängiger Prüfung; hoch für
das Vertrauen in das Protokoll.

**V-04 – `DISALLOW_THREAD_NETWORK` (API 36) als Experte-ID**
*Befund:* Android 16 erlaubt Admins, Thread-Netzwerke (Matter/IoT-Funk) zu sperren
(developer.android.com/work/versions/android-16). Nicht im Katalog – eine Funk-Angriffsfläche bleibt
offen; Konzept §5a listet die API, §2.2 hat sie nicht übernommen.
*Vorschlag:* Neue Experte-ID `thread_network` (RESTRIKTION, `UserManager.DISALLOW_THREAD_NETWORK`,
Feature-Check `PackageManager.FEATURE Thread`? – stattdessen „unterstützt“-Rücklesen wie andere IDs),
über die bestehende einzige SDK-Weiche in `AndroidDpmZugriff` (Regel 7 Konsist: Weiche nur in
`:geraet` und nur `>= 36` – eine zweite Weiche im selben Muster ist konsistent). Katalog-Eintrag,
Maßnahme, Soll-Abgleich-Test, Konsist „jede ID hat genau eine Maßnahme“ bleibt grün.
*Aufwand:* gering. *Nutzen:* schließt eine reale API-36-Härtungslücke.

### P2 – mit Android 16 / danach

**V-05 – Baseline Profile + Macrobenchmark**
*Befund:* Kein Baseline Profile, kein `:benchmark`-Modul (offizielle Compose-Empfehlung; Kaltstart
nach Boot ist für den Wächter-Betrieb kritisch).
*Vorschlag:* `androidx.baselineprofile`-Plugin in `build-logic` (neuer Convention-Plugin
`vigil.baselineprofile` nur für `:app`), `src/main/baseline-prof.txt` (über
`generateDebugBaselineProfile` erzeugt aus den Roborazzi/Compose-Testläufen: Start, Einführung,
Katalog, Wächter), `androidx.profileinstaller` in den Catalog; Macrobenchmark für Kaltstart und
„Jetzt prüfen“. Optional in `tools/pruefen.sh` nur das Vorhandensein des Profils prüfen (kein
Benchmark im Pflichtlauf – Laufzeit).
*Aufwand:* mittel. *Nutzen:* schnellere, reproduzierbare Kaltstarts; Regressionsschutz.

**V-06 – `setAppFunctionsPolicy` (API 36) evaluieren**
*Befund:* Android 16 führt App Functions (Cross-App-Orchestrierung) ein und erlaubt Admins die
Steuerung per Policy – eine neue Angriffsfläche, die Stalkerware/Datendiebstahl nutzen kann.
*Vorschlag:* Evaluieren, ob `DISALLOW`-Stufe als Experte-ID sinnvoll ist; Entscheidung (E-…)
dokumentieren; ggf. wie V-04 umsetzen.
*Aufwand:* gering (Evaluation), mittel (Umsetzung). *Nutzen:* Plattformabgleich API 36.

**V-07 – `setAutoTimeZonePolicy` (API 36) ergänzen**
*Befund:* Vigil steuert `auto_time` (ab API 36 `setAutoTimePolicy`, darunter `setAutoTimeEnabled`);
die Zeitzone ist ab API 36 getrennt policy-steuerbar – ungenutzt. Uhr-Wächter/Hochwassermarke könnten
von einer Sperre profitieren.
*Vorschlag:* Experte-ID `auto_time_zone` oder Erweiterung von `auto_time` um die Zone (bevorzugt:
eigene ID, da die Zone schwächer wirkt als die Zeit); über die bestehende SDK-Weiche.
*Aufwand:* gering. *Nutzen:* Konsistenz der Uhr-Sperre auf API 36.

**V-08 – E-103: Schlüsselrotation im Selbstupdate (v3-Lineage) umsetzen**
*Befund:* Offen aus M9 (STAND). `tools/release.sh` signiert mit Lineage; die App prüft nur das
aktuelle Zertifikat. Nach einer Rotation würde ein legitim signiertes Update mit neuerem Schlüssel
in der History landen – die Prüfung sollte die **History** (`PackageInfo.signingInfo.
signingCertificateHistory`) gegen den hinterlegten Fingerabdruck (E-98) akzeptieren und „unbekannter
Vorgänger“ als Gefahr melden.
*Vorschlag:* In `kern/update/Updateregeln.kt` + `Selbstupdate.kt` History-Prüfung ergänzen
(dokumentiert in `docs/RELEASE-SCHLUESSEL.md`); Test: gefälschte History wird verweigert.
*Aufwand:* mittel. *Nutzen:* Rotation ohne Aussperrung; konsistente Vertrauenskette.

**V-09 – Android-17-Checkliste (targetSdk 37) + Large-Screen-Referenz**
*Befund:* Vigil zielt auf API 37. Android 17 ändert: CT default-on (Vigil ohne Netzwerk – N/A),
Local-Network-Pflicht (N/A), HID-Gating (N/A), RemoteViews-Speicherlimit (N/A – Kacheln sind
TileService), Orientation/Resizability auf sw600dp+ ignoriert (betrifft Vigil potenziell).
*Vorschlag:* Checkliste im STAND abhaken; Roborazzi-Referenzbilder für sw600dp (Katalog, Start,
Wächter) ergänzen; Resizability auf einem Tablet/Foldable einmalig am Emulator (AVD mit sw600dp)
prüfen. Predictive Back ist default-on – sicherstellen, dass keine Seite eigene Back-Logik bricht.
*Aufwand:* gering. *Nutzen:* Plattformabgleich ohne Überraschungen beim nächsten OTA.

**V-10 – Doze-Drift des 6-h-Takts dokumentieren/optional expedited**
*Befund:* Periodic Work wird in Doze verschoben (dokumentiertes Plattformverhalten); Vigil
kompensiert über Boot-Abgleich, Ereignis-Empfänger und „Jetzt prüfen“.
*Vorschlag:* Verhalten in STAND/Testkarte dokumentieren; optional `setExpedited` für den 6-h-Lauf
nach einem offenen Wächter-Ausfall (expedited hat Kontingent – nur bei Ausfall, nicht dauerhaft).
*Aufwand:* gering. *Nutzen:* vorhersehbare Wächter-Latenz.

### P3 – Backlog

**V-11 – Lokalisierung `values-en`** (optional; Zielgruppe „später: technisch versierte
Einzelpersonen“ – Konzept §1.3). Strings liegen zentral in `values/`, Umstellung ist mechanisch.
*Aufwand:* mittel (Übersetzung + Pflege). *Nutzen:* Reichweite.

**V-12 – Spotless/ktlint für Formatierung** – detekt prüft Stil, formatiert nicht. Einheitliche
Formatierung erleichtert externe Beiträge. *Aufwand:* gering.

**V-13 – pre-commit-Hook für `tools/pruefen.sh`** – E-104 lokal verankern (Hook-Skript in `tools/`,
Doku in README; kein CI). *Aufwand:* gering.

**V-14 – Kotlin 2.4 idiomatisch nutzen** – Explicit Backing Fields und Context Parameters (stable in
2.4) für neue Kern-APIs prüfen; kein Retrofit bestehender APIs. *Aufwand:* laufend. *Nutzen:* weniger
Boilerplate in neuen Pfaden.

**V-15 – Konzept-Größenziel aktualisieren / `:ui` splitten** – Ist 35,6k Zeilen vs. Ziel ≤ 12k
(Konzept §1.2). Vorschlag: Ziel im Konzept neu fassen („≤ 12k Kern ohne Doku, UI nach Bereichen
getrennt“) oder `:ui` in `:ui-Schutz/:ui-Waechter/…` aufteilen; Konsist-Modulregeln mitnehmen.
*Aufwand:* mittel (ui), gering (Doku). *Nutzen:* Wartbarkeit, ehrliche Ziele.

**V-16 – `runBlocking`-Brücke in `VigilStrang.warten` langfristig ersetzen** – Worker rufen eine
suspend-Variante; heute bewusst blockierend auf Worker-Threads (dokumentiert). *Aufwand:* gering.

**V-17 – DataStore-Vergleich in `JsonSpeicher.kt` aktuell halten** – die Begründung (kein
fsync-Hook in DataStore) bleibt nur solange tragfähig, wie DataStore keines exponiert; bei
Bibliothekswechsel prüfen. *Aufwand:* gering (Doku).

---

## 6. Offene Punkte aus dem Projekt (M9) – eingeordnet

Aus STAND („Nächster Schritt M9 wartet auf den Nutzer“): **E-9** Release-Schlüssel/Fingerabdruck
(V-01/V-02 änderen daran nichts, V-08 baut darauf auf), **E-103** Rotation im Selbstupdate (= V-08),
**Go für den Core-M6** (adb-Provisionierung; V-01 misst dort), optional **E-20** (`locksettings`).
Keiner der Vorschläge in §5 blockiert M9; V-01–V-04 sind vor oder mit dem Gerätebetrieb sinnvoll.

## 7. Fazit

Vigil ist ein ausgereiftes, sicherheitsarchitektonisch bemerkenswertes Produkt: ein einzelner,
architekturtest-erzwungener Änderungspfad, fail-closed-Prüfstelle, fsync-gesicherte HMAC-Protokollkette
mit Kürzungsvermerk, Einmal-PIN-Nachweise, die die Warden-Kachel-Lücke strukturell schließen, und eine
dreistufige Qualitätssicherung (745 Testmethoden + 61 Konsist-Regeln + 41+ Eigenschaftstests +
Warden-Vektor-Regression). Gegen den recherchierten Stand der Technik (Android 16/17 Enterprise,
OWASP MAS/Password-Storage, Keystore-Attestierung, Compose-UDF/Performance, Sideload-Update-Prüfung,
Gradle/Konsist/Robolectric) steht es insgesamt sehr gut da – **Gesamtbewertung ≈ 9,0/10**. Die
wesentlichen Verbesserungspotenziale sind kein Neuland, sondern teils schon im Projekt angelegt:
PBKDF2-Anhebung (V-01), Key-Attestierung (V-02), das fehlende Offline-Prüfskript (V-03), die
API-36-Kataloglücken Thread/App-Functions/Zeitzone (V-04, V-06, V-07) und als größte technische Lücke
Baseline Profiles + Benchmark (V-05).

---

*Quellen (Abruf 09.10.2026):* developer.android.com/privacy-and-security/advanced-protection-mode;
developer.android.com/work/versions/android-16 und /android-17; developer.android.com/work/dpc/security;
developer.android.com/develop/ui/compose/architecture und /performance(+/bestpractices);
developer.android.com/topic/libraries/architecture/datastore;
developer.android.com/develop/background-work/background-tasks/persistent;
developer.android.com/about/versions/16/behavior-changes-16 und /17/behavior-changes-17;
source.android.com/docs/security/features/keystore und /keystore/attestation;
cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet; mas.owasp.org (MASVS/MASTG);
kotlinlang.org/docs/whatsnew24; Crosby/Wallach, „Tamper-Evident Logging“ (Usenix 2009);
Bayton.org „What is Advanced Protection, and can it be managed?“ (Mai 2026).
