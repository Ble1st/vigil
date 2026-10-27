# Gesamtplan Vigil – von Gerüst bis Release 1.0 auf dem Core-M6 (07.10.2026)

**Art:** Umsetzungsplan, kein Code. In Warden nichts geändert, nichts gebaut, kein Gerät, kein Emulator gestartet.
**Stand Vigil:** `main` = `2c21062` (Konzeptbericht) auf `af3638b` (Grundgerüst: `:app`, compileSdk/targetSdk 37,
minSdk 35, Compose, Gradle 9.7.1, AGP 9.4.0, Kotlin 2.4.20, Version Catalog `gradle/libs.versions.toml`).
**Grundlage:** `docs/KONZEPT-VIGIL-2026-10-07.md` (**Konzept**). Wo die Nutzervorgaben vom 07.10.2026 (**V1–V7**,
unten §1.2) abweichen, gehen sie vor; jede Abweichung ist im Text genannt.
**Weitere Quellen** (relativ zu `appsuite/`): `REVIEW-VEREINFACHUNG-2026-10-07.md` (**Review**),
`BERICHT-VEREINFACHUNG-W2-2026-10-07.md` (**W2**), `BERICHT-AUDIT-KETTE-2026-10-07.md`,
`Warden/docs/umbau/STIL-WALD-RUHE.md` (**Stil**), `Warden/docs/umbau/UI-DESIGNKONZEPT-WARDEN-2026-10-02.md` (**DK**),
`Warden/docs/umbau/GERAETETEST-*.md`, Warden-Code. Pfade ohne Präfix in Tabellen sind relativ zu
`Warden/app/src/main/java/de/ble1st/warden/`; Rust relativ zu `Warden/rust/crates/warden-kern/src/`.
**Kennzeichnung wie im Konzept:** [belegt] = Code/Bericht/KDoc; [Wissen] = Plattform- oder Werkzeugkenntnis ohne Beleg
in den Quellen, in M0/am Emulator zu prüfen; [Einschätzung] = aus mehreren Belegen geschlossen.
**Aufwand:** ausschließlich KI-Stunden (Agentenlaufzeit), getrennt Opus (implementiert) und Sonnet (testet).
**Nicht gelesen:** `~/.warden-keys/`, `Warden/app/keystore.properties`, alle `local.properties`.

---

## 1. Ziel, Rahmen, Nicht-Ziele

### 1.1 Ziel

Vigil härtet als Device Owner ein privates Android-15-Gerät (Hauptgerät Crosscall Core-M6, SDK 35, TEE ohne StrongBox,
kein MTE, kein Advanced Protection, Gboard als System-IME) gegen **Alltags-Schadsoftware/Stalkerware (K-B)** und
**Gerät in fremder Hand (K-C)**. Es übernimmt **alle Wächter und automatischen Prozesse** aus Warden (V5), aber mit
**einem** Änderungspfad, **einer** Ereignis-Pipeline, **einer** Reaktionstabelle und einer Prüfstelle in reinem Kotlin.
Release 1.0 = Vigil läuft als Device Owner auf dem Core-M6, alle Pflicht-Gerätekarten grün oder begründet gelb.

### 1.2 Verbindliche Vorgaben (gehen dem Konzept vor)

| Nr | Vorgabe | Folge gegenüber dem Konzept |
|---|---|---|
| V1 | Reines Kotlin, kein Rust/JNI/NDK, **kein PC-Werkzeug** | Konzept-Skript `tools/protokoll-pruefen.kts` entfällt; Kettenprüfung nur am Gerät (§4.6) |
| V2 | Gradle-Multimodul mit `build-logic/` | ~~15~~ **10** Module statt `:kern` + `:app` (§2.1; *Änderung 07.10.2026, E-15: ein `:ui` statt sechs `:ui-…`*) |
| V3 | UI ganz in Compose (M3), Navigation Compose, eine Activity + nötige Sonder-Activities | 3 Activities: Haupt, Kachel-Entschärfen, Kiosk (§3.3) |
| V4 | Design „Wald“ aus Warden | `:design` übernimmt die Wald-Tokens (§3) |
| V5 | **Alle** Warden-Wächter und Automatiken, auch die im Konzept gestrichenen | Inventur mit 67 Einträgen (§5); Kiosk, SIM-Notschalter, Funk-Auto-Aus, Auto-Reset, täglicher Neustart, Netzweg, Kennungen, Standard-App kommen zurück; Löschreaktionen hinter Schalter + offene Entscheidung |
| V6 | Lehren aus Warden (ein Pfad, Frische-PIN 30 s, Notruf nie blockiert, fsync-Kette, keine Regel ohne Aufrufpfad, Kachel nur mit PIN, keine Debug-Simulatoren im Release, wenige Kanäle/Profile) | unverändert aus Konzept §6.2; Komplexität über gemeinsame Schablonen (§2.4) |
| V7 | Prüfstelle L1–L11 nach Kotlin in `:kern`, Warden-Testvektoren als Akzeptanztests, Eigenschaftstests | statt 7 Codes des Konzepts alle 19 wirksamen Warden-Codes (§4.2) |

### 1.3 Nicht-Ziele

Kein Rust, kein PC-Werkzeug (auch kein Kontroll-PC, keine QR-Folge), keine Cloud, kein MDM/Fernsteuerung, kein
Profile-Owner-/Arbeitsprofil-Betrieb, keine Pfade für API < 35, kein freier Regel-Editor (ersetzt durch die einstellbare
Reaktionstabelle), kein Konfig-Import (E-7), kein Härtungsgrad-Score, keine eigenen Profile/Altvorlagen, kein
„Device Owner aufgeben“-Knopf. Kein Versprechen gegen Zero-Click-Implantate; grüne Wächter sind kein
Unversehrtheitsnachweis (Konzept §1.3).

---

## 2. Architektur

### 2.1 Modulgraph

```
                                   ┌──────────────── :app ────────────────┐
                                   │ VigilApp (Verdrahtung von Hand),     │
                                   │ MainActivity + NavHost, Kachel-      │
                                   │ Entschärfen-, Kiosk-Activity,        │
                                   │ Manifest, Build-Typen, src/debug     │
                                   └──┬──────────┬──────────┬─────────────┘
              ┌───────────────────────┘          │          └──────────────────────┐
              ▼                                  ▼                                 ▼
   :ui  (Pakete start, schutz,              :laufzeit                          (alle anderen,
   waechter, protokoll,                     Dienst, Empfänger, Worker,          nur zur Verdrahtung)
   einstellungen, nachweis)                 Alarme, Kanäle/Melder, Kacheln,
        │      │                            Strang, AutomatikAusfuehrer
        │      │                              │        │        │
        │      ▼                              ▼        │        ▼
        │   :design                       :waechter    │     :geraet
        │   (Wald-Tokens,                 Leser, App-   │     DpmGeraet, Massnahmen,
        │    Komponenten,                 Prüfung,      │     FaktenSammler, Installierer,
        │    keine Domäne)                Beobachter    │     LockTask, Systemschreiber
        │                                     │        │        │
        │                                     ▼        ▼        │
        │                                   :daten              │   (:geraet kennt :daten nicht)
        │                                   Zustandsdateien (E-39), Protokolldatei (fsync),
        │                                   Keystore-Schlüssel, Export (SAF)
        │                                     │
        └──────────────────────────────►    :kern   ◄──── :testing (Fakes, Arb-Generatoren, Vektor-Leser)
                                     (Kotlin/JVM, kein Android)
                                     Modell, Katalog, Profile, Prüfstelle L1–L11,
                                     Plan, Änderungspfad, FrischePin, Pipeline,
                                     Reaktionstabelle, Bewerter, Automaten, Protokollformat

   :pruefung-architektur (nur Tests, Konsist) liest die Quellen aller Module.
   build-logic/ (includeBuild): Convention-Plugins, Modulregel-Prüfung.
```

**Änderung 07.10.2026 (E-15, Nutzer):** Statt sechs Feature-Modulen `:ui-start … :ui-nachweis` gibt es **ein** Modul
`:ui` (plus `:design`, `:app`) – insgesamt **10 Module**: `:app`, `:kern`, `:geraet`, `:daten`, `:waechter`,
`:laufzeit`, `:design`, `:ui`, `:testing`, `:pruefung-architektur`. Die Bereiche bleiben als Pakete
`de.ble1st.vigil.ui.<bereich>` getrennt; wo dieser Plan `:ui-<bereich>` schreibt, ist ab jetzt dieses Paket in `:ui`
gemeint, und die Regel „kein `:ui-*` kennt ein anderes“ entfällt (Konsist darf sie später als Paketregel prüfen).
Geteilt wird erst ab ~3000 Zeilen je Bereich oder bei messbaren Bauzeitproblemen. Mit nur einem Feature-Modul entfällt
das Plugin `vigil.android.feature` (§2.3).

**Ergänzung 08.10.2026 (E-69, Supervisor):** `:testapk` ist das **11. Modul** – eine reine Testhilfe (harmlose
Test-App für Installations-Proben am Emulator, Paket `de.ble1st.vigil.testapp`), hängt von keinem Modul ab und von ihm
hängt keines ab; sie ist nie Teil der Vigil-APK.

**Erlaubte Richtungen** (alles andere bricht `./gradlew pruefeModulgraph` und den Konsist-Test):

| Modul | darf abhängen von | darf nie |
|---|---|---|
| `:kern` | Kotlin-Stdlib, `kotlinx-serialization-json` | `android.*`, Coroutines, irgendein anderes Modul |
| `:design` | Compose BOM, Material 3 | `:kern` und alles Fachliche (Design bleibt domänenfrei) |
| `:daten` | `:kern`, ~~DataStore~~ (*E-39: eigene atomare Dateien*), Coroutines | `:geraet`, `:waechter`, `:laufzeit`, `:ui-*` |
| `:geraet` | `:kern`, Coroutines | `:daten`, `:waechter`, `:laufzeit`, `:ui-*` |
| `:waechter` | `:kern`, `:daten` | `:geraet` (Wächter schreiben nie; Kompiliergrenze statt Disziplin) |
| `:laufzeit` | `:kern`, `:daten`, `:geraet`, `:waechter`, WorkManager | `:ui-*`, `:design` |
| `:ui` (vorher `:ui-*`, E-15) | `:kern`, `:design`, Navigation, Lifecycle | `:daten`, `:geraet`, `:waechter`, `:laufzeit` |
| `:app` | alle | – |
| `:testing` | `:kern`, kotest-property, JUnit 5 | Android |
| `:pruefung-architektur` | Konsist (nur `test`) | Produktionscode |

### 2.2 Module und Begründung der Grenzen

| Modul | Art | Inhalt (Pakete) | Warum eine eigene Grenze | Größe [Einschätzung] |
|---|---|---|---|---|
| `:kern` | Kotlin/JVM | `modell`, `katalog`, `profil`, `pruefstelle` (L1–L11), `plan`, `aenderung` (der eine Pfad), `sicherheit` (FrischePin, PIN-Hash-Logik, Drosselung), `ereignis` (Pipeline, Entprellung, Flutschutz), `reaktion` (Tabelle), `waechter` (Schnittstelle + reine Bewerter), `automatik` (Zustandsautomaten), `protokoll` (Zeilenformat, Kettenprüfung ohne Schlüssel), `bericht`, `ports` | Prüfstelle und Pfad müssen deterministisch und ohne Gerät testbar sein; der Compiler verbietet Android | 6–7 k Zeilen |
| `:geraet` | Android-Lib | `DpmGeraet` (einzige DPM-/UserManager-/WifiManager-Setter), `Massnahmen` (ID → Setter/Getter), `FaktenSammler`, `Installierer` (PackageInstaller), `LockTask`, `Neustart`, `Loeschen` (nur nach E-8) | eine Datei-Menge, in der Schreibzugriffe auf das System liegen; Architekturtest prüft „Setter nur hier“ | 2–2,5 k |
| `:daten` | Android-Lib | `ZustandsSpeicher` (DataStore + kotlinx-serialization), `ProtokollDatei` (FileChannel + `force`), `SicherheitsprotokollSpeicher`, `Exporteur` (SAF), `Schluessel` (Keystore: Protokoll-MAC, PIN-Pfeffer, Kanarienvogel, Export-Signatur), Migration | Persistenz-Fehler (fsync, Schema) bleiben an einer Stelle; Robolectric-Tests mit Stromausfall | 1,5–2 k |
| `:waechter` | Android-Lib | ein **Leser** je Wächter (liest Settings, PackageManager, AccountManager, Storage, Keyguard, Telephony, AppOps, Sicherheitsprotokoll), App-Prüfung | ~30 kleine Systemleser ohne Android-Komponenten; ohne Abhängigkeit zu `:geraet` kann kein Wächter schreiben | 3–3,5 k |
| `:laufzeit` | Android-Lib | `VigilAdminService` (Host aller dynamischen Empfänger/Beobachter), `BootEmpfaenger`, Worker (6 h, 24 h, 7 d, Boot), Alarme (Neustart-Termine, Funk-Auto-Aus), `Strang` (serieller Ausführer), `AutomatikAusfuehrer`, `meldung/Kanaele`, `Melder`, TileServices | genau ein Ort für Registrierung und Planung; die Warden-Inventur zeigte 6 Alarm-Empfänger + JobScheduler + FGS verteilt (§5) | 2–2,5 k |
| `:design` | Android-Lib, Compose | Wald-Tokens, `VigilTheme`, Komponenten (§3.2), Kontrast-Tests | reine Gestaltung, wiederverwendbar, schnell kompiliert; keine Fachlogik im Design | 1,5 k |
| `:ui-start` | Feature | Startseite, Einführung | Compose kompiliert langsam; Feature-Module bauen parallel und inkrementell; kein Feature kennt ein anderes | je 0,6–1,5 k |
| `:ui-schutz` | Feature | Stufen, Katalog, Vorschau, Apps/Zero-Trust, Eingabe-Freigabe | (wie oben) | |
| `:ui-waechter` | Feature | Wächter, Meldungen, Reaktionen, Automatik, Kiosk-Einrichtung | (wie oben) | |
| `:ui-protokoll` | Feature | Protokoll, Sicherheitsprotokoll, Wochenbericht, Export | (wie oben) | |
| `:ui-einstellungen` | Feature | Einstellungen, Codes, Update, Info, Hilfe | (wie oben) | |
| `:ui-nachweis` | Feature | PIN-Eingabe, Biometrie, Bestätigungswort, Prüfstellen-Dialoge, Kachel-Entschärfen-Inhalt | sicherheitskritische Oberfläche mit eigenen Regeln (FLAG_SECURE, keine IME, Geheimnisse nicht im State) und eigener Testtiefe | |
| *→ E-15:* `:ui` | Feature | die sechs Zeilen darüber als Pakete `ui.start`, `ui.schutz`, `ui.waechter`, `ui.protokoll`, `ui.einstellungen`, `ui.nachweis` in **einem** Modul | Teilung erst ab ~3000 Zeilen je Bereich oder bei Bauzeitproblemen | 4–7 k |
| `:app` | Anwendung | `VigilApp` (Verdrahtung von Hand, kein DI-Framework), Activities, NavHost, Manifest, Build-Typen, `src/debug` (Simulatoren, DS-Katalog) | Kompositionswurzel; einziges Modul, das alles kennt | 1 k |
| `:testing` | Kotlin/JVM | `FakeGeraet`, `FakeUhr`, `FakeSpeicher`, `FakeProtokollDatei` (Stromausfall nach n Bytes), `FakeMelder`, Arb-Generatoren, Warden-Vektor-Adapter | Fakes für Ports aus `:kern` werden in `:kern`, `:daten`, `:laufzeit` und `:ui-*` gebraucht | 1 k |
| `:pruefung-architektur` | JVM, nur Tests | Konsist-Regeln (§6.4) | Konsist liest alle Quellmengen; eigener Testlauf, kein Produktionscode | 0,4 k |

**Bewusst nicht als Modul:** `:sicherheit` (Logik in `:kern`, Keystore in `:daten`, BiometricPrompt in
`:ui-nachweis`), `:meldung` (3 Kanäle, eine Datei in `:laufzeit`), `:update` (Prüflogik in `:kern`, Session in
`:geraet`), eigenes Debug-Modul (`src/debug` von `:app` genügt). Gesamtziel ≤ 18 000 Zeilen Kotlin `main`
[Einschätzung; Konzept nannte ≤ 12 000 ohne V5-Umfang, Warden 65 908].

**Ports statt Querverweise:** `:kern` definiert Schnittstellen (`Geraet`, `Fakten`, `SollSpeicher`, `ProtokollSpeicher`,
`Mac`, `Uhr`, `Melder`, `WaechterLeser<B>`, `Planer`), die Android-Module implementieren; `:app` verdrahtet.
Jedes `:ui-*` deklariert sein eigenes `…Abhaengigkeiten`-Interface (nur `:kern`-Typen + `Flow`), `:app` implementiert
es. So kennen Features weder Speicher noch Gerät.

### 2.3 Gradle: build-logic, Version Catalog, Regeln

- **`build-logic/`** als `includeBuild` in `settings.gradle.kts` (`pluginManagement { includeBuild("build-logic") }`),
  Plugins in Kotlin (`kotlin-dsl`):
  `vigil.jvm` (Kotlin/JVM, Toolchain, JUnit 5, kotest-property), `vigil.android.lib` (compileSdk 37, minSdk 35,
  JVM-Ziel, Lint-Konfiguration, Robolectric-Testoption), `vigil.android.compose` (Compose-Compiler, BOM, Material 3,
  Tooling nur debug), `vigil.android.feature` (= lib + compose + Navigation + ViewModel + Serialization für typsichere
  Routen + `:kern`, `:design`), `vigil.android.app`, `vigil.detekt`, `vigil.modulregeln` (Wurzel).
  *Änderung 07.10.2026 (E-15):* `vigil.android.feature` entfällt, `:ui` nutzt `vigil.android.lib` + `vigil.android.compose`
  direkt → 6 Plugins.
  AGP 9 bringt Kotlin für Android-Module selbst mit; `:kern`/`:testing` nutzen `org.jetbrains.kotlin.jvm`
  [belegt: Kommentar `vigil/build.gradle.kts`; Plugin-API von AGP 9 für Convention-Plugins [Wissen]].
- **Version Catalog** bleibt `gradle/libs.versions.toml`, ergänzt um: kotlinx-serialization, kotlinx-coroutines,
  DataStore, WorkManager, Navigation Compose, Lifecycle-ViewModel-Compose, androidx.biometric, JUnit 5,
  kotest-property, Robolectric, Roborazzi, Konsist, detekt. **Versionen werden in M0 auf die jeweils aktuelle stabile
  Version festgelegt** (keine Alpha-Stände, wie Warden DK §3.1) [Wissen].
- **Modulregeln doppelt erzwungen:** (1) `vigil.modulregeln` liest beim `check` die `project(...)`-Abhängigkeiten aller
  Module und vergleicht mit der Tabelle §2.1 (Task `pruefeModulgraph`); (2) Konsist prüft Importe (§6.4).
- **Bauen** immer nur so (nie parallel, auch nicht mit Warden): `export JAVA_HOME=$(ls -d ~/.gradle/jdks/jdk-25* | head -1)`;
  `flock -w 3600 ~/.warden-build.lock ./gradlew --no-daemon …`.

### 2.4 Schichten und die drei Schablonen gegen Komplexität

Mit V5 wächst die Zahl der Wächter von 10 + 3 (Konzept) auf alle Warden-Wächter. Beherrscht wird das durch drei
Schablonen, die jeder Wächter und jede Automatik benutzen muss (Architekturtest):

1. **Wächter = Leser + Bewerter + Grundlinie.** `:waechter` liefert nur `lesen(): B?` (Android, 20–80 Zeilen,
   `null` = nicht lesbar ⇒ Ausfall, nie Befund). `:kern` bewertet rein: `bewerten(grundlinie: B?, neu: B): Befund`.
   Für 13 Wächter genügt der generische `MengenBewerter` (neu/entfernt gegenüber Grundlinie; erster Lauf = Grundlinie
   ohne Alarm, wie Warden `AccessibilityWatch`, `UserCaWatch`). Sonderbewerter nur für Uhr, Boot-Spur, Displaysperre,
   Sicherheitsprotokoll, Soll-Abgleich.
2. **Automatik = Zustandsautomat.** `auf(signal, zustand) → (zustand', befehle)` rein in `:kern`; Signale:
   `BILDSCHIRM_AUS/AN`, `ENTSPERRT`, `USB(daten, zubehoer)`, `NETZ(…)`, `SIM(slots)`, `TAKT`, `BOOT`, `ANRUF`.
   Befehle (`Restriktion setzen/lösen`, `Neustart`, `Sperren`, `Funk aus`, `Termin planen`) führt nur
   `:laufzeit/AutomatikAusfuehrer` aus – die **einzige zweite Aufrufstelle** von `Geraet.setzen` (Konzept §4.4).
   *Änderung 08.10.2026 (E-76):* Die Laufzeitwirkungen der Automaten laufen **nicht** über eine zweite
   Aufrufstelle, sondern als `Auftrag.Laufzeit` durch den einen Änderungspfad (`kern/aenderung/Laufzeitpfad`): Soll
   unverändert, Besitzliste vor der Wirkung, Lockern nur aus der eigenen Besitzliste. Der `AutomatikAusfuehrer`
   übersetzt nur Befehle in Aufträge, Alarme und Neustarts; `Geraet.setzen` hat damit genau eine Aufrufstelle.
3. **Eine Reaktionstabelle.** Jedes Ereignis läuft durch `Pipeline.behandeln(e)`: entprellen → Flutschutz →
   Protokollzeile → Tabelle (`EreignisArt → Aktion(en)`, nur aus der erlaubten Menge) → Melder → Aktion. Der freie
   Warden-Regel-Editor (24 Auslöser × 7 Aktionen, `sentinel/RuleEngine.kt:153`) wird zur einstellbaren Tabelle
   (§4.3).

### 2.5 Datenfluss Ereignis → Prüfung → Reaktion → Protokoll

```
 System-Signal (Broadcast · Observer · DAR-Callback · Worker-Takt · Alarm)
        │  :laufzeit (VigilAdminService/Empfänger) – nichts tun außer Signal einreihen
        ▼
 Strang (ein serieller Ausführer, Dispatchers.Default.limitedParallelism(1))
        │
        ├─► Automaten (:kern) ──Befehle──► AutomatikAusfuehrer ──► Geraet (:geraet) ──► DPM
        │                                         └─► Protokoll
        └─► Wächter: Leser (:waechter) → Bewerter (:kern) → Ereignis
                                                        │
                                                        ▼
                                Pipeline (:kern): Entprellen → Flutschutz → Protokoll (:daten, fsync)
                                                        │
                                          Reaktionstabelle (:kern)
                              ┌──────────────┬──────────┴─────┬───────────────────────┐
                           MELDEN         SPERREN/NEUSTART   RICHTLINIE_EIN/STUFE/    LOESCHEN (nur E-8,
                     Melder (:laufzeit)   Geraet             KIOSK/PAKETE/RECHTE      Schalter + PIN + Wort)
                     3 Kanäle, Hinweis =                     → Auftrag(Herkunft.REAKTION)
                     nur Wochenbericht                         → Aenderungen (nur verschärfen)
```

### 2.6 Der eine Änderungspfad

Unverändert aus Konzept §4.4, aber vollständig in `:kern/aenderung/Aenderungen.kt` (rein, mit Ports) und damit auf der
JVM testbar. Reihenfolge: (1) `Plan.schritte` (Diff, erst aus dann ein) → (2) `Pruefstelle.bewerten` zum
Ausführungszeitpunkt mit frischen Fakten → (3) `FrischePin.einloesen` deckt genau die Aus-IDs (≤ 30 s, einmalig,
ungültig nach Display-aus/Hintergrund, `security/FrischePin.kt:212-295`) → (4) Soll vormerken (DataStore, synchron
abgeschlossen) → (5) `Geraet.setzen` + Rücklesen → (6) eine Protokollzeile je Vorgang.

**Herkünfte** (V5 erweitert): `OBERFLAECHE` (darf abschwächen, Dialog), `KACHEL` (darf abschwächen nur mit Nachweis aus
der Kachel-Entschärfen-Activity), `ABGLEICH`, `REAKTION`, `UEBERNAHME` (einmalig nach `transferOwnership`, nur
einschalten). *Änderung 07.10.2026 (E-23):* `KACHEL` darf **nicht** abschwächen – jede Lockerung aus einer Kachel wird mit
`KACHEL_NUR_IN_APP` verweigert; die Entschärfen-Activity erteilt den Auftrag als `OBERFLAECHE` mit frischer PIN.
*E-24:* `ABGLEICH` stellt nur den schon beurteilten Soll wieder her (eigene Anfrageart, keine L1-Frische). *E-27:* `UEBERNAHME` übernimmt den Ist als
Soll und prüft wie `ABGLEICH`; bis zur abgeschlossenen Einführung keine Verschärfung über den Ist hinaus. Neue Auftragsarten neben Konzept §4.4: `Rechte(paket, entziehen)` (Berechtigungs-Wächter;
Auto-Reset entfällt, E-17), `Kiosk(an)`, `Notschalter(art, an)` (Duress/SIM, E-8).
**Ausnahmen, die keine sind:** Diebstahl-Sperre, USB-Auto-Sperre, Netzweg-Aussetzung und Kiosk-Restriktionen ändern den
**Soll nie**; sie sind Laufzeitwirkung mit Besitzliste (Warden WD-04, `sentinel/LockscreenLockdownManager.kt`), seit
E-76 als `Auftrag.Laufzeit` durch den einen Pfad (vom `AutomatikAusfuehrer` erteilt). Erfolgreiche Laufzeitwirkungen
schreiben keine Protokollzeile, nur Ablehnungen und Fehler; sie werden gezählt (Wochenbericht, E-77). Der Soll-Abgleich kennt diese Besitzlisten und meldet sie nicht als Abweichung (Warden N-6).
Der Netzweg-Wächter, der in Warden die WLAN-Schalter-Sperre *abschaltete*, setzt in Vigil nur deren Laufzeitwirkung aus
(Soll bleibt, Protokollzeile, Wiederherstellung bei Netz) – damit bleibt Invariante 1 („keine Abschwächung ohne PIN“)
für den Soll wörtlich wahr.

### 2.7 Persistenz, Verschlüsselung, Keystore

| Daten | Ort | Technik | Begründung |
|---|---|---|---|
| Zustand: Stufe, Zusatz, Einzelschalter, Soll (IDs + Werte), Freigabelisten, Reaktionstabelle, Automatik-Einstellungen, Besitzlisten | CE-Speicher, `zustand.json` | DataStore mit kotlinx-serialization, Feld `v`, Migration nur additiv, unbekannte Enum-Werte bleiben lesbar (Warden-Falle `data/AuditLog.kt:14`) | `updateData` schreibt atomar (Temp-Datei + Umbenennen + fsync) [Wissen] und ist vor jeder DPM-Wirkung abgeschlossen |
| Wächter-Grundlinien, Gesundheit, Boot-Spur, Uhr-Marke | CE, `waechter.json` | DataStore | getrennt, damit ein Wächterfehler den Zustand nicht sperrt |
| Sicherheit: PIN-Hash (PBKDF2, Iterationen im Eintrag), Code-Hashes, Fehlversuche (Wand + `elapsedRealtime`), Notfall-PIN-Hash (E-8) | CE, `sicherheit.json` | DataStore; Hash gepfeffert mit nicht exportierbarem Keystore-HMAC | `security/PinManager.kt`, `security/PinAttemptGuard.kt` |
| Protokoll | CE, `protokoll.jsonl` | eigene Datei: Zeile schreiben → `FileChannel.force(true)` → Kettenkopf (`last_n`, `last_mac`) per DataStore | `BERICHT-AUDIT-KETTE-2026-10-07.md`: Kopf ohne Zeile ⇒ falscher Manipulationsalarm |
| Sicherheitsprotokoll, Netzprotokoll (E-14) | CE, `*.jsonl` | gleiche Datei-Klasse, Flutschutz, Kürzung mit signiertem Vermerk | `data/SecurityLogStore.kt`, `data/AuditKuerzung.kt` |
| Boot-Merker (BFU-Neustart-Sperre) | DE-Speicher | eine kleine Datei | einziges Device-Protected-Datum (Konzept §3) |

*Änderung 08.10.2026 (E-39):* **Kein DataStore.** Alle Zustandsdateien sind eigene atomare JSON-Dateien
(`:daten/speicher/JsonSpeicher`: Temp-Datei + `fsync` + `rename` + Verzeichnis-`fsync`, Schemafeld `v`, Migration),
der Kettenkopf liegt als atomare Datei neben dem Protokoll (Zeile + `fsync` vor dem Kopf). Begründung: das
`fsync`-Verhalten von DataStore 1.2.1 ist nicht belegt; die Tabelle oben nennt DataStore nur noch als ursprünglichen
Plan. Die Abhängigkeit ist aus dem Version Catalog entfernt.

**Verschlüsselung:** Kein zusätzliches Datei-Verschlüsseln; der CE-Speicher ist dateibasiert verschlüsselt und vor dem
ersten Entsperren unlesbar. Geheimnisse liegen nur als gepfefferte Hashes vor. Keine `androidx.security:security-crypto`
[Wissen: als veraltet markiert]. **Keystore (TEE, kein StrongBox):** `vigil_protokoll_mac` (HMAC-SHA256),
`vigil_pin_pfeffer` (HMAC), `vigil_biometrie_kanarie` (AES, Authentifizierung je Vorgang,
`setInvalidatedByBiometricEnrollment(true)`, `sentinel/BiometricWatch.kt`), `vigil_biometrie_entsperren`
(CryptoObject für Class 3), ~~`vigil_export_signatur` (EC P-256, §4.6)~~ *(E-93: entfällt, der Export ist mit
`vigil_protokoll_mac` signiert)*. Kein Backup (`allowBackup=false` steht schon).

### 2.8 Nebenläufigkeit und Lebenszyklus

- **Ein Strang:** Alle Pipeline-, Wächter-, Automatik- und Änderungsaufträge laufen seriell auf einem
  `limitedParallelism(1)`-Dispatcher im Anwendungs-Scope (`SupervisorJob`), FIFO wie Warden
  `sentinel/RegelAusfuehrer.kt`. DPM, Binder, Keystore nie auf dem Hauptfaden; `:geraet` prüft das im Debug-Build
  (Muster Warden `KernThreadPruefung`). `:kern` bleibt synchron und coroutine-frei.
- **Prozessanker:** `VigilAdminService : DeviceAdminService` registriert in `onCreate` alle dynamischen Empfänger
  (`SCREEN_ON/OFF`, `USER_PRESENT`, `USB_STATE`, `USB_DEVICE/ACCESSORY_ATTACHED`, `PACKAGE_ADDED/REPLACED`,
  `TIME_CHANGED`, `TIMEZONE_CHANGED`, `ACTION_SHUTDOWN`, `SIM_STATE_CHANGED`, `MEDIA_*`), Beobachter (Settings,
  AccountManager, StorageVolumeCallback, AppOps, NetworkCallback) und meldet sie in `onDestroy` ab. Ein Vordergrunddienst
  kommt nur nach E-4 hinzu.
- **Empfänger** (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, DAR-Callbacks) reihen nur ein (`goAsync`, kurze Frist,
  `receiver/BackgroundWork.kt`); Boot-Abgleich läuft als beschleunigte einmalige Arbeit.
- **Takte:** WorkManager periodisch 6 h (Abgleich + Nachholung aller Wächter + Kettenprüfung + Termin-Selbstheilung),
  24 h (Berechtigungs-Wächter, Auto-Revoke-Zustand – E-17), 7 d (Wochenbericht, Export-Erinnerung). AlarmManager
  (`setAndAllowWhileIdle`, inexakt, ohne `SCHEDULE_EXACT_ALARM`) nur für Inaktivitäts-Neustart, täglichen Neustart,
  Funk-Auto-Aus und die SIM-Bestätigungsfrist (Warden-Muster `sentinel/InactivityRebootManager.kt`). Offline/Netzweg
  ereignisgetrieben über `NetworkCallback` + verzögerten Auftrag statt Warden-Minutentakt [Einschätzung].
  *Änderung 08.10.2026 (E-85):* **5 Alarme** statt 4 – dazu `OFFLINE_PRUEFUNG` (ELAPSED, Code 4207), nur geplant,
  solange das Gerät offline ist **und** Offline-Schwellen eingestellt sind; Zeitpunkt = nächste noch nicht gemeldete
  Schwelle. Begründung: ein gestohlenes, offline liegendes und unbenutztes Gerät bekommt sonst keinen Eingang (kein
  Netz-Rückruf, kein Bildschirm) – die 15-min-Schwelle käme erst mit dem 6-h-Lauf. Weiter kein Minutentakt;
  Selbstheilung (#50) wie bei den anderen Alarmen.

---

## 3. Design-System „Wald“ und Bildschirme

### 3.1 Herkunft und Grundsätze

Quelle: Stil Wald „Ruhe“ (`Warden/docs/umbau/STIL-WALD-RUHE.md`, Stand 04.10.2026), Tokens in
`ui/ds/WardenTokens.kt`, Theme `ui/ds/WardenTheme.kt`, Farben `res/values/colors.xml` und
`res/values-night/colors.xml`, Grundsätze DK §4.1–4.3. Vigil übernimmt **nur das Profil Wald** als festen Akzent
(Warden hatte vier Farbprofile; Schiefer/Ozean/Amethyst entfallen – „wenige Varianten“). Grundsätze:
**wahrhaftig statt beruhigend** (unbekannt heißt „nicht lesbar“, nie „in Ordnung“), **Ruhe im Normalfall** (eine große
Aussage, Listen statt Karten), **Auswege immer sichtbar**, **Folgen vor Funktionen**, **Farbe nie allein** (Symbol + Wort),
**keine dynamischen Farben** (Material You aus, Statusfarben nie harmonisiert), Systemschrift, Barrierefreiheit als
Abnahme (200 % Schrift ohne Wortbruch, TalkBack-Überschriften, 48 dp).

### 3.2 Tokens

**Flächen und Schrift** (`colors.xml` / `values-night`):

| Rolle (M3) | Hell | Dunkel | Hinweis |
|---|---|---|---|
| `background`/`surface` (Seite) | `#FBFCFA` | `#101310` | fast weiß mit Grüntönung / neutral mit Hauch Grün (OKLCH ≈ 150°) |
| Karte `surfaceContainer…`-Stufen | `#FFFFFF`, `#F6F8F5`, `#F0F3EF`, `#E9EDE8`, `#E2E8E3` | `#090C0A`, `#151815`, `#191D1A`, `#212521`, `#303631` | lowest → highest |
| `surfaceDim` / `surfaceBright` | `#D9DFDA` / `#FFFFFF` | `#101310` / `#393F3A` | |
| Linie (`stroke_card`, `surfaceVariant`) | `#E2E8E3` | `#2D322D` | Linien statt Rahmen |
| `onSurface` | `#18211C` | `#E9EEEA` | |
| `onSurfaceVariant` (Fließtext) | `#4B5A50` (7,09:1) | `#B1BAB3` (8,56:1 auf Karte) | ≥ 7:1 |
| `outline` | `#66756B` | `#838C84` (M7 Dl. 2, vorher `#808981`: 2,99:1 auf `surfaceBright`) | Nicht-Text ≥ 3:1 |
| `inverseSurface` / `inverseOnSurface` / `inversePrimary` | `#232824` / `#F3F6F3` / `#34D399` | `#E9EEEA` / `#111512` / `#047857` | Snackbar |
| **Akzent `primary`** (Wald, Moos) | `#3A5C12` auf `#FFFFFF` (7,72:1) | `#C5E1A5` auf `#1A2E05` (10,2:1) | nur Hauptknopf, Fortschrittslinie, Listensymbole, Abschnittsköpfe, Auswahl, Schalter – **nie** Statusaussage, nie Fläche |
| PIN-Taste | `#E3EBD3` / Aufdruck `#2E4A10` | `#2A3A1C` / `#DDEBC8` | tonale Akzentfläche |

**Status** (fest, profil- und modusunabhängig in der Bedeutung; je Stufe Akzent / Container / Aufschrift / Badge):

| Stufe | Hell | Dunkel | Symbol |
|---|---|---|---|
| OK („in Ordnung“, nur dafür) | `#064E3B` / `#D1FAE5` / `#064E3B` / Badge `#064E3B` | `#34D399` / `#064E3B` / `#A7F3D0` | Häkchen im Kreis |
| Hinweis | `#1E40AF` / `#DBEAFE` / `#1E3A8A` / `#1E40AF` | `#93C5FD` / `#172554` / `#BFDBFE` | `info` |
| Warnung (auch **Ausfall**) | `#843C0C` / `#FEF3C7` / `#78350F` / `#843C0C` | `#FBBF24` / `#422006` / `#FDE68A` | `warning`; Ausfall zusätzlich Werkzeug-Symbol + Wort |
| Gefahr | `#991B1B` / `#FEE2E2` / `#7F1D1D` / `#991B1B` | `#FCA5A5` / `#4C1414` / `#FECACA` | `gpp_bad` |
| Gesperrt (Stufe 5, invers) | `#111512` / `#232824` / `#F3F6F3` | `#E9EEEA` / `#E9EEEA` / `#111512` | `lock` |

Badges tragen Weiß (`#FFFFFF`) und bleiben in beiden Modi dunkel. Waldgrün (Farbton 132°) und OK (169°) sind bewusst
37° getrennt; OK trägt immer das Häkchen (`colors.xml`-Kommentar, Warden `ContrastTest.waldAkzentUndStatusOkSindUnterscheidbar`).
Warden-Stufe 4 „Notbetrieb“ entfällt mit dem Rust-Kern; ihren Platz nimmt **Ausfall** (technisch gescheitert) ein.

**Typografie** (Systemschrift, keine eingebettete Schrift, alle Größen in sp, `Hyphens.Auto`):
M3-Skala unverändert außer `headlineSmall` halbfett (Dialogtitel, PIN-Titel); `statusAussage` = `displayMedium` 45 sp
normal, **einmal je Bildschirm**, Satz mit Punkt („Geschützt.“); `zahl` = `headlineMedium` mit `tnum`;
`countdown` = `displaySmall` mit `tnum`; `code` = `labelSmall` Monospace (Hashes, Urteil-Codes, kopierbar).
`titleMedium` Abschnittsköpfe und Listentitel (`heading()`), `bodyLarge/Medium` Text, `labelLarge` Knöpfe (Verb zuerst),
`labelMedium` Badges (nie kleiner).

**Formen:** `klein` 8 dp (Chips, Felder), `mittel` 12 dp (Zeilen in Gruppen), `gross` 16 dp (Karten), `sehrGross` 28 dp
(Dialoge, Sheets), `voll` Kreis (Badges, Knöpfe, PIN-Tasten); M3 `extraSmall` 4 dp. Kein Shape-Morphing.

**Abstände (4-dp-Raster):** `xs 4`, `s 8`, `m 12`, `l 16`, `xl 24`, `xxl 32`; Seitenrand **20 dp**, Seiten mit großer
Aussage **24 dp**; zwischen Abschnitten **32 dp**, zwischen Karten 12 dp; Inhalt max. 720 dp zentriert; Trefferfläche
≥ 48 dp; PIN-Taste ≥ 64 dp hoch; Zeile 56/72 dp (ein-/zweizeilig); Fortschrittslinie 4 dp; Kopfzeile ≥ 64 dp.

**Bewegung:** `raumSchnell` = `spring(1f, StiffnessMediumLow)`, `raumStandard` = `spring(1f, StiffnessLow)`, `betont`
(nur Stufe 0–1) = `spring(0.8f, StiffnessLow)`, Effekte `tween(150/200)`. Stufe 3–5 nur Effekte, kein Schütteln bei
falscher PIN (Text + Haptik `REJECT`), reduzierte Bewegung respektieren.

**Eskalationsleiter** (DK §4.2): 0 Ruhe (keine Fläche, ein OK-Symbol) · 1 Hinweis (Satz, keine Benachrichtigung) ·
2 Warnung/Ausfall (Banner volle Breite, 4-dp-Akzentstreifen + 24-dp-Symbol) · 3 Gefahr (Vollbild-Dialog, Aktion als
Umriss, nur Überblenden) · 5 Gesperrt (inverse Vollfläche, eine Aktion, Countdown ohne Animation).

### 3.3 Komponenten in `:design` und Activities

| Komponente | Warden-Vorbild (`ui/ds/…`) | Regel |
|---|---|---|
| `VigilTheme` | `WardenTheme.kt` | `lightColorScheme/darkColorScheme` aus den Tokens, `dynamicColor` gibt es nicht; Hell/Dunkel folgt dem System, Umschalter in Einstellungen (System/Hell/Dunkel) |
| `VigilSeite` (Kopf hell, ohne Schatten; Inhalt endet an bedienbarer Navigationsleiste) | `WardenSeite.kt` | jede Seite; Startseite `KopfStil.MARKE` |
| `StatusAussage`, `StatusSatz` | `StatusAussage.kt` | große Aussage Stufe 0–1 ohne Fläche, ab 2 Banner |
| `StatusBanner`, `BannerStapel` | `StatusBanner.kt` | Streifen + Symbol + Wort, nie Farbe allein |
| `ListenAbschnitt`, `NavigationsZeile`, `Trennlinie`, `AbschnittsKopf`, `AufklappZeile`, `GemischterEintrag` | `WardenListen.kt` | Navigation und Einstellungen als Liste mit Trennlinien |
| `SchalterZeile` (Richtlinie mit Risiko-Badge, Folgezeile, Ebene) | `RichtlinienZeile.kt`, `RichtlinienSchalter.kt` (`SchalterDarstellung.ZEILE`) | Abschwächen öffnet immer `:ui-nachweis` |
| `VigilKarte`, `FehlerKarte` | `StatusKarte.kt` | nur Warnung, Fehler, Dialog, Aussperrgefahr, Vorschau, Codes |
| `FortschrittsLinie` („9 von 22“) | `Haertungsgrad.kt` | ohne Prozent, ohne Note |
| `WegeZurueckSatz` | `AuswegAnzeige.kt` | „Zurück kommst du mit PIN oder einem von 4 Codes.“ |
| `AenderungsVorschau` | `AenderungsVorschau.kt` | exakter Diff aus/an |
| `AkzentBadge`, `StatusBadge`, `WahlChip` | `WardenBadges.kt`, `WardenEingaben.kt` | tonal, ≥ 7:1 |
| `VigilDialog` | `WardenDialog.kt` | Gefahr-Aktion nie gefüllt, nie vorausgewählt |
| `PinZiffernblock`, `GesperrtFlaeche`, `SperrCountdown`, `CodeZeile` | `WardenPin.kt`, `GesperrtFlaeche.kt`, `SperrCountdown.kt` | keine IME für PIN, `FLAG_SECURE` |
| `SichereFenster` (Helfer) | `ui/SichereFenster.kt:51`, `ui/ThemedActivity.kt:85` | `FLAG_SECURE`, `setHideOverlayWindows`, `setAccessibilityDataSensitive` für jede Activity und jeden Dialog |

**Symbole:** keine `material-icons-extended` (DK §4.3.6); einzelne Vektor-Drawables im Stil Material Symbols
„Rounded“, Strichstärke 400 (Apache-2.0 [Wissen]), in `:design/res/drawable`. **Warden-Symbole, das Warden-Logo
(`Warden/docs/icon/warden-icon-1600.png`, `ic_launcher*`) und die Bereichsbilder `ic_ds_bereich_*` werden nicht
kopiert**; Vigil bekommt ein eigenes Startsymbol (E-16). Übernommen werden nur Token-Werte und Bauprinzipien.
**Prüfung:** Kontrast-Test (JVM, nachgebaut aus Warden `ui/ContrastTest.kt`: Status ≥ 7:1, Fließtext ≥ 7:1, Nicht-Text
≥ 3:1, Wald ≠ OK), Roborazzi-Referenzbilder des Komponentenkatalogs (hell/dunkel, 100 %/200 %).

**Activities (V3):** `MainActivity` (alle Seiten, Navigation Compose mit typsicheren `@Serializable`-Routen; PIN-Eingabe
ist eine Route, keine Activity), `KachelEntschaerfenActivity` (Start aus der Kachel per `startActivityAndCollapse`,
Inhalt aus `:ui-nachweis`; Warden `ui/tile/TileDisarmActivity.kt`), `KioskActivity` (Lock-Task, Startbildschirm-Alias
nur während Kiosk aktiv; Warden `ui/SentinelActivity.kt`, `SentinelHomeAlias`). Architekturtest: genau diese drei.

### 3.4 Bildschirmliste

| Route | Modul | Zweck | Inhalt | Navigation | M |
|---|---|---|---|---|---|
| `Start` | ui-start | Lage auf einen Blick | `StatusAussage` (Geschützt./Achtung./Gefahr.), Stufe + Zusatz, offene Gefahr/Warnung (max. 3), ein „nächster Schritt“, `NavigationsZeile`n zu Schutz, Wächter, Protokoll, Einstellungen; Gerät eingeklappt | Wurzel | M3 |
| `Einfuehrung/{schritt}` | ui-start | Pflichtschritte nach Provisioning | DO-Status → PIN → Codes anzeigen → erster Export → Stufe wählen → fertig; ersetzt Banner (Review §5.2) | erzwungen, solange unvollständig | M3 |
| `NichtVerwaltet` | ui-start | Vigil ist nicht DO | adb-Anleitung, Kontenhinweis, keine Schalter | statt Start | M3 |
| `Schutz` | ui-schutz | Stufe wählen | Alltag/Festung, Zusatz Unterwegs, Einzelschalter; je Wahl `AenderungsVorschau` | → `Vorschau`, `Katalog` | M3 |
| `Vorschau` | ui-schutz | exakter Diff | aus/an-Liste, Folgen, Prüfstellen-Urteil, Knopf „Anwenden“ | → `Nachweis` bei Abschwächung/Wort | M3 |
| `Katalog`, `Richtlinie/{id}` | ui-schutz | Einzelschalter | Kern offen, Experte eingeklappt; Detail mit Folgen, API-Grenze, Rücklesestand | → `Nachweis` | M3 |
| `Apps` | ui-schutz | App-Prüfung + Zero-Trust | auffällige Apps (Grund), pausierte neue Apps (freigeben = PIN), vertraute Apps, entzogene Rechte, Deinstallieren | → `Nachweis` | M4 |
| `Eingabe` | ui-schutz | Tastatur-/Bedienungshilfen-Freigabe | System-IMEs fix, Dritt-IMEs/-Dienste wählbar, L4-Hinweis | → `Nachweis` | M4 |
| `Waechter`, `Waechter/{id}` | ui-waechter | Zustand aller Wächter | je Wächter: OK/Ausfall/Zustand, letzte Prüfung, Befunde, „übernehmen“ (CA, Grundlinie), „jetzt prüfen“ | | M4 |
| `Meldungen` | ui-waechter | offene/quittierte Ereignisse | Gefahr/Warnung, Quittieren | | M4 |
| `Reaktionen` | ui-waechter | Reaktionstabelle | je Ereignisart Aktion aus erlaubter Menge; Offline-Schwellen; Löschreaktionen nur sichtbar nach E-8 | → `Nachweis` | M5 |
| `Automatik` | ui-waechter | Fristen und Automaten | Inaktivitäts-Neustart, täglicher Neustart, Fehlversuchs-Schwelle, USB-Auto-Sperre (+ Hardware), vertraute Zubehöre, Diebstahl-Sperre, Funk-Auto-Aus, Auto-Reset, SIM-Notschalter | → `Nachweis` | M5 |
| `Kiosk` | ui-waechter | Kiosk einrichten/starten | Strenge, Notruf-Hinweis, Auswege (`AuswegListe`), Start | → `KioskActivity` | M6 |
| `Protokoll` | ui-protokoll | Audit-Kette | Kettenstand (`StatusSatz`: intakt/Abbruch/Bruch), Liste, Filter, Kopierbarer Kopf-Hash | | M3 |
| `Sicherheitsprotokoll` | ui-protokoll | System-Sicherheitslog | Zeitleiste, Flutschutz-Zeilen | | M4 |
| `Wochenbericht` | ui-protokoll | Sammelstelle der Hinweise | Hinweise der Woche, Zahlen, Export-Frische | | M6 |
| `Export`, `ExportPruefen` | ui-protokoll | Export und Prüfung am Gerät | SAF-Ziel, signierter Lagebericht; vorhandene Exportdatei prüfen (nur lesen, kein Import) | | M6 |
| `Einstellungen` | ui-einstellungen | Sammelseite | PIN ändern, Codes neu, Biometrie, Darstellung, Benachrichtigungen, Notfall-PIN/SIM-Löschen (nur E-8), Hilfe/Begriffe | | M3 |
| `Codes` | ui-einstellungen | Wiederherstellungscodes | Anzeige einmalig, Karte (Geheimnis) | → `Nachweis` | M3 |
| `Update` | ui-einstellungen | Selbstupdate | Datei wählen, Prüfung (Paket, Zertifikat, Version, SHA-256 ×2), Installieren, Ergebnis | → `Nachweis` | M7 |
| `Info` | ui-einstellungen | Version, Absturzgründe, Integrität, DO-Status, Backup-Dienst-Status | | | M7 |
| `Nachweis` (Dialog-Route) | ui-nachweis | PIN/Biometrie/Wort | Ziffernblock, Drosselung mit Countdown, Bestätigungswort, Prüfstellen-Urteil mit Codes | Rückgabe an Aufrufer | M3 |
| `Debug` (nur `src/debug`) | app | Simulatoren, DS-Katalog | USB/AOA, Paket, Biometrie, Sicherheitslog, Netz, SIM, Zeit, Wochenbericht jetzt | | M4–M6 |

---

## 4. Feature-Umfang

Grundlage Konzept Kap. 2; Änderungen durch V5/V7 sind **fett**. „Herkunft“ = Warden-Datei.

### 4.1 Richtlinien und Profile

- **Katalog** wie Konzept §2.2 (26 Kern + Experte), alle über den einen Pfad, je ID eine Maßnahme mit Rücklesen
  (`data/HardeningPolicy.kt`, `data/HardeningManager.kt`). Zusätzlich, weil V5/V7 ihre Wächter bzw. Regeln
  verlangen und keine Regel ohne Aufrufpfad sein darf (V6), als **Experte-Einträge** (Standard aus, E-10):
  **`wifi_state`, `bluetooth`** (Netzweg-Wächter, L5; Plan P-06), **`install_apps`/`uninstall_apps`/`apps_control`**
  (L7, nur mit Wort; Warnung „sperrt Selbstupdate“), **`config_date_time` + automatische Zeit** (L8),
  **`permission_policy_auto_deny`** (L11), **`network_logging`** (Netzprotokoll, E-14), **`daily_reboot`**
  (täglicher Neustart, `sentinel/InactivityRebootManager.kt` O-03). `forensik_schutz`, `usb_otg` bleiben Einzelschalter.
- **Device-Admin-Policies:** `force-lock`, `watch-login`, `limit-password` (nötig für `onPasswordChanged`,
  `sentinel/ScreenLockWatch.kt` KDoc), `disable-keyguard-features`, `disable-camera`; `wipe-data` nur nach E-8
  (*E-8 entschieden 07.10.2026: `wipe-data` wird nicht deklariert*) [Wissen: ob `wipeDevice` auf API 34+ für den DO die Policy verlangt, am Emulator prüfen]; dazu
  `<support-transfer-ownership/>` ab M0.
- **Profile:** Stufen **Alltag** und **Festung**, Zusatz **Unterwegs**, Einzelschalter (Konzept §2.4, W1 §2.1).
  Keine weiteren Profile (V6). Stufenwechsel nach unten = Diff + PIN; kein „Deaktivieren“.

### 4.2 Prüfstelle (V7)

Port von `pruefstelle/*.rs` (2 116 Zeilen inkl. Tests) nach `:kern/pruefstelle`, eine Datei je Regel, gemeinsame
Grundregeln aus `pruefstelle/mod.rs:15-18`: Lockerung ⇒ ERLAUBEN; unlesbarer Fakt bei Verschärfung ⇒ VERWEIGERN
`FAKTEN_UNLESBAR`; Urteil ≠ ERLAUBEN nennt nur aussperr-relevante IDs (`relevanz.rs`).

| Regel | Warden-Datei | Codes in Vigil | Aufrufpfad in Vigil |
|---|---|---|---|
| L1 Trio | `l01_trio.rs` | `L1_TRIO_KEINE_CODES`, `L1_TRIO_EXPORT_ALT`, `L1_TRIO_BESTAETIGEN` | Katalog/Stufe mit `factory_reset`+`safe_boot`+`debugging` |
| L1 ADB | `l01_adb.rs` | `L1_ADB_BESTAETIGEN` | `debugging`, `usb_data_signaling` |
| L2 Kiosk | `l02_kiosk.rs` | `L2A_PIN_SPEICHER`, `L2B_ZU_WENIG_AUSSTIEGE`, `L2C_NOTRUF_UNBESTAETIGT`, `L2D_FREMD_APP` | Kiosk starten (Nutzer, Kachel, Reaktion); L2D nur falls Fremd-App-Kiosk (E-12) |
| L3 Pakete | `l03_pakete.rs` | `L3_KRITISCHES_PAKET` | Zero-Trust, Berechtigungs-Wächter-Einfrieren, Kiosk-Liste |
| L4 Eingabe | `l04_eingabe.rs` | `L4_IME_FEHLT`, `L4_KEINE_SYSTEM_IME` | Eingabe-Freigabe |
| L5 Netzweg | `l05_netzweg.rs` | `L5_KEIN_NETZWEG` | `wifi_state` (+ `airplane_mode`, `cellular_config` in Zielmenge) |
| L6 Komplexität | `l06_komplexitaet.rs` | `L6_KOMPLEXITAET` | Passwortkomplexität (Experte) |
| L7 Update | `l07_update.rs` | `L7_INSTALL_SPERRE`, `L7_UPDATE_WEG` | Installationssperren (Experte), `self_protection` |
| L8 Uhr | `l08_uhr.rs` | `L8_UHR` | Datum/Uhrzeit-Sperre (Experte) |
| ~~L9 Löschen~~ | `l09_loeschen.rs` | ~~`L9_LOESCHEN`~~ | *entfällt (E-22): keine Löschaktion, kein Modell dafür* |
| L11 Freigaben | `l11_freigaben.rs` | `L11_NOTFALL_OHNE_FREIGABE` | `permission_policy_auto_deny` (Experte) |
| Kachel | `urteil.rs` | `KACHEL_NUR_IN_APP` | Kachel will mehr als ihre eigene ID ändern; *E-23: jede Lockerung mit Herkunft `KACHEL`* |

**Nicht portiert:** `L5_VPN_FEHLT`, `L5_VPN_OFFLINE`, `L10_ADB` (in Warden „noch nicht bewertet“, nie vergeben,
`eigenschaften.rs:217`), `KERN_NOTBETRIEB` (nur Kotlin-Notbetrieb, entfällt mit dem Rust-Kern). Ergebnis: 19 Codes.
*Änderung 07.10.2026 (E-22):* `L9_LOESCHEN` entfällt, dafür zählt der Grundregel-Code `FAKTEN_UNLESBAR` – weiterhin
**19 Codes**. *E-24:* Anfrageart `ABGLEICH` (Soll-Abgleich) prüft nur die fail-closed-Regeln (`FAKTEN_UNLESBAR`, L2B, L3,
L4, L5), keine L1-Frische.
**Fakten** wie `fakten.rs` (camelCase-Namen der Vektoren beibehalten), gesammelt in `:geraet/FaktenSammler`;
`jetztWandMs` = max(Wanduhr, Uhr-Hochwassermarke) (`sentinel/ClockWatch.kt`).

### 4.3 Reaktionen

- **Meldestufen** HINWEIS (nur Wochenbericht), WARNUNG, GEFAHR; **Ausfall** und **Zustand** als getrennte Typen
  (Review §4.2 Nr. 1; nur Ausfälle färben die Startseite).
- **Aktionen** (= alle Warden-Aktionen, `sentinel/RuleEngine.kt:153`, plus Löschen): `MELDEN`, `SPERREN`
  (`lockNow`), `NEUSTART_BFU` (nur AFU, max. 1×/10 min, Anruf ⇒ übersprungen, Schleifenschutz gegen
  `ENTSPERRT`/`GESTARTET`, `sentinel/RegelNeustart.kt`), `RICHTLINIE_EIN(id)`, `STUFE_ANHEBEN` (nur additiv, ersetzt
  `APPLY_PROFILE`), `WLAN_AUS`, `BT_AUS`, `KIOSK_EIN` (mit L2), ~~`LOESCHEN` (nur E-8)~~ *(entfällt, E-22)*.
- **Reaktionstabelle** (`:kern/reaktion`): je `EreignisArt` Standardaktion + erlaubte Menge; der Nutzer wählt in der
  Tabelle (PIN für jede Änderung, Abschwächen einer Reaktion = Abschwächung). Standard: `USB_BEI_SPERRE` →
  `NEUSTART_BFU` (wenn `forensik_schutz`), `FEHLVERSUCHE_SCHWELLE` → `NEUSTART_BFU`, `SIM_ENTNOMMEN_GESPERRT` →
  `SPERREN`, `NOTFALL_PIN` → `NEUSTART_BFU`, `OFFLINE_SEIT(n)` → `MELDEN`, alle anderen → `MELDEN`.
  `ENTSPERRT`/`BILDSCHIRM_AUS`/`GESTARTET` erlauben nur `MELDEN`, `RICHTLINIE_EIN`, `STUFE_ANHEBEN`, `WLAN_AUS`,
  `BT_AUS` (kein Neustart, keine Löschung).
- **Löschreaktionen (V5, Entscheidung offen E-8):** Die Wächter Notfall-PIN, SIM-Notschalter und Fehlversuchs-Schwelle
  werden voll gebaut; `LOESCHEN` erscheint in der Tabelle erst, wenn der Nutzer den Hauptschalter „Löschreaktionen
  erlauben“ mit frischer PIN **und** Bestätigungswort einschaltet. Dann zusätzlich: nur bei gesperrtem Gerät, SIM-Fall
  erst nach 15 s Bestätigungsfrist (`sentinel/SimKillswitch.kt:67`), nie in einem neuen Boot (BOOT_COUNT-Regel ebd.),
  nie bei laufendem Anruf, Protokollzeile mit fsync **vor** dem Löschbefehl. Bis zur Entscheidung wird der
  `Loeschen`-Adapter nicht gebaut; der Architekturtest verbietet `wipeDevice`/`wipeData` dann im ganzen Code.
  *Änderung 07.10.2026 (E-8 entschieden):* **kein eigener Löschcode**, kein Hauptschalter, keine Aktion `LOESCHEN`;
  die drei Wächter reagieren mit Neustart/Sperren. Falls später gewünscht, nur über den OS-Mechanismus
  `setMaximumFailedPasswordsForWipe` – Entscheidung nach M7.
- *Umsetzung M1 Dl. 3 (08.10.2026, `:kern/reaktion`):* 10 Aktionen – die oben genannten ohne `LOESCHEN` plus
  `PAKETE_PAUSIEREN` und `RECHTE_ENTZIEHEN` (Supervisor; nur bei Arten mit Paket, erst nach L3). `ABGESICHERTER_START`
  und `UNERWARTETER_NEUSTART` erlauben zusätzlich zur Grundmenge nur `SPERREN`, keinen Neustart (beide kommen nach
  einem Neustart, Schleifengefahr wie Warden `NEUSTART_SCHLEIFEN_AUSLOESER`). Gefaltete Ereignisse (Flutschutz)
  lösen ihre Reaktion ohne Meldung aus.

### 4.4 Protokoll und Berichte

Protokollkette (Laufnummer, Wand + `elapsedRealtime`, Typ, Text, `prev` SHA-256, `mac` HMAC) mit fsync vor Kopf,
„Abbruch“ ≠ „Manipulation“ (`data/AuditLog.kt:285`, `data/JsonLinesStore.kt:33`); Flutschutz je Typ
(`data/AuditFlutschutz.kt`, `data/ProtokollFlut.kt`); Kürzung mit verkettetem Vermerk (`data/AuditKuerzung.kt`);
Kettenprüfung im 6-h-Takt mit Bruch-Alarm (`AuditLog.checkIntegrityAndAlert`). Sicherheitsprotokoll-Speicher inkl.
Vor-Neustart-Logs (`data/SecurityLogStore.kt`). Wochenbericht mit „Hinweisen der Woche“ (`data/SecurityReport.kt:85`).
Absturz-/ANR-Gründe beim Start (`data/AppExitDiagnose.kt`). **Netzprotokoll** (`data/NetworkLogStore.kt`) als
Experte (E-14).

### 4.5 Notfall und Rückweg

Vigil-PIN + 5 Wiederherstellungscodes + optional Class-3-Biometrie (`security/PinManager.kt`,
`security/RecoveryCodes.kt`); Drosselung (`security/PinAttemptGuard.kt`); Frische-PIN 30 s, verfällt bei Display aus
und Hintergrund (`security/SessionGuard.kt`, `WardenApplication.registerSessionLock*`); **keine 30-s-Frist, solange eine
fremde Bedienungshilfe/ein fremder Zugriff aktiv ist** (Warden S5-3, `WardenApplication.kt`). *E-31:* Der Nachweis ist dann ein
Einmal-Token für genau den Auftrag, der ihn ausgelöst hat. L1-Wort für
Aussperr-Richtlinien; adb-Rückweg-Hinweis (`data/AdbRueckweg.kt`); **Ausweg-Wächter** als Zustand, nicht Ausfall
(`sentinel/ExitHealthWatch.kt`, Review §1.4). Werksreset per Recovery als dokumentierter letzter Ausweg (Core-M6-Tasten
vor Einsatz belegen). **Notruf nie blockiert:** L3 schützt Telefon, Notfall-Rolle, SOS- und Update-Pakete
(`policy/NotfallPakete.kt`); Neustart wartet Anrufe ab; Kiosk lässt den Notruf zu (L2C).

### 4.6 Selbstschutz, Integrität, Export ohne PC

Selbstschutz (`data/SelfProtection.kt`), Backup aus + Status anzeigen, sichere Fenster, Debug-Trennung
(`src/debug`, Prüfung per `apkanalyzer`), Signatur-Selbstprüfung (`data/SelfIntegrity.kt`), Benachrichtigungsrecht
selbst gewähren (`data/SelfGrant.kt`), alle Meldungen `VISIBILITY_PRIVATE` mit neutraler öffentlicher Fassung
(`data/PrivateBenachrichtigung.kt`). **Ersatz für Kontroll-PC (V1):** Der Export (Protokoll + Lagebericht) trägt eine
~~ECDSA-Signatur aus dem Keystore; Vigil zeigt den Fingerabdruck des öffentlichen Schlüssels~~ *(E-93: HMAC-SHA256 mit
dem Protokollschlüssel über das Manifest, kein Fingerabdruck)*; die Seite
`ExportPruefen` liest eine Exportdatei per SAF nur zum Prüfen (SHA-Kette, Signatur, Lücken) – kein Import, kein
PC-Programm. Kopplung, Prüfcode und QR-Folge (`kontrolle/*`, `ui/kontrolle/QrFolgeSeite.kt`) entfallen.

### 4.7 Update und Release

Selbstupdate aus Datei (SAF, microSD): gleiches Paket, identisches Zertifikat, kein Downgrade, SHA-256 zweimal,
DO-Session ohne Nutzerdialog, Ergebnis-Empfänger (`data/SelfUpdater.kt`, `receiver/SelfUpdateResultReceiver.kt`).
Android-16-Weichen (nur `BAKLAVA`): `AdvancedProtectionManager` lesen, `setAutoTimePolicy`, `TAG_NFC_*`
(Konzept §5a).

---

## 5. Wächter- und Automatik-Inventur

**Methode:** `grep` in `Warden/app/src/main` nach `Guard`, `Watch`, `Waechter`, `Worker`, `Receiver`, `AlarmManager`,
`WorkManager`, `JobScheduler`, `registerReceiver`, `ContentObserver`, `addOnAccountsUpdatedListener`,
`registerStorageVolumeCallback`; alle 39 Dateien unter `sentinel/`, alle 12 unter `receiver/`, Manifest (3 Dienste,
11 Empfänger, 4 Kacheln), `data/GuardHealth.kt:12` (`enum Guard`, 31 Einträge), `sentinel/RuleEngine.kt`
(26 Auslöser, 7 Aktionen), Startschritte `WardenApplication.kt:39-79`, Boot-Abgleich
`receiver/BootReconciliationReceiver.kt:64-110`, 6-h-Lauf `sentinel/PolicyDriftGuard.kt:209-235`.
**Ergebnis:** In Warden laufen Wächter in vier Takten (Wächterdienst-Empfänger, 6-h-Alarm, eigene Alarmketten,
JobScheduler 12 h). Es gibt **keinen** WorkManager-Job; geplant wird über 7 AlarmManager-Ketten
(`InactivityRebootManager`, `DailyReboot`, `PermissionGuard`, `PermissionAutoReset`, `RadioAutoOff`, `PolicyDrift`,
`SecurityReport`) und `AlarmSelfHealJob` (JobScheduler). Vigil bündelt das zu 3 Worker-Takten + 4 Alarmen (§2.8; *E-85: 5 Alarme, dazu `OFFLINE_PRUEFUNG`*).

Spalten: Warden-Datei · Zweck · Auslöser · Reaktion in Warden → Vigil (Modul: Baustein; Ereignisart/Stufe) · M.
L = Leser in `:waechter`, B = Bewerter in `:kern`, A = Automat in `:kern`, LZ = `:laufzeit`.

### 5.1 Wächter gegen Schadsoftware (K-B)

| # | Warden | Zweck | Auslöser | Reaktion Warden | Vigil | M |
|---|---|---|---|---|---|---|
| 1 | `sentinel/AccessibilityWatch.kt` | neue Bedienungshilfe einer Dritt-App | Observer `ENABLED_ACCESSIBILITY_SERVICES`, Dienststart, 6 h | Audit, Meldung, Auslöser | L `Bedienungshilfen` + `MengenBewerter`; `BEDIENUNGSHILFE_NEU` Gefahr | M4 |
| 2 | `sentinel/AccessWatch.kt` (Benachr.-Zugriff) | Mitlesen aller Nachrichten | Observer `enabled_notification_listeners` | Audit, Meldung | L `Benachrichtigungszugriff`; `ZUGRIFF_NEU` Gefahr | M4 |
| 3 | `sentinel/AccessWatch.kt` (Geräteadmins) | fremder Admin | SCREEN_ON, Dienststart, 6 h | Audit, Meldung | L `Geraeteadmins`; `GERAETEADMIN_NEU` Gefahr | M4 |
| 4 | `sentinel/AccessWatch.kt` (Autofill) | Autofill-Dienst gewechselt | SCREEN_ON, 6 h | Audit, Meldung | L `Autofill`; `AUTOFILL_NEU` Warnung | M4 |
| 5 | Overlay (Plan Stufe 3 B, Review §6 „lohnt“, nicht gebaut) | Overlay-Recht einer Dritt-App | AppOps `startWatchingMode` | – | L `Overlay` im Zugriffs-Bündel; `OVERLAY_NEU` Warnung [Einschätzung: Teil von V5, da Warden-Plan]; *E-64:* verbindlich ist die Nachholung (Pakete, Dienststart, 6 h), der Beobachter ist Zugabe | M4 |
| 6 | Install-Erlaubnis je App (Review §6 „lohnt“, nicht gebaut) | „Unbekannte Apps installieren“ erteilt | AppOps `REQUEST_INSTALL_PACKAGES`, 6 h | – | in App-Prüfung; `APP_AUFFAELLIG` Warnung | M4 |
| 7 | `sentinel/AdbWatch.kt` | USB-Debugging an | Observer `ADB_ENABLED`, `DEVELOPMENT_SETTINGS_ENABLED`, 6 h | Audit, Meldung, Auslöser | L `Adb`; `ADB_AN` Gefahr (vor Einrichtung Hinweis) | M4 |
| 8 | `sentinel/UserCaWatch.kt`, `data/UserCaWatchStore.kt` | Nutzer-CA neu | 6 h, `TAG_CERT_AUTHORITY_INSTALLED` | rot bis übernommen | L `NutzerCa` (SHA-256); `NUTZER_CA_NEU` Gefahr; „übernehmen“ mit PIN | M4 |
| 9 | `sentinel/SecurityLogAlarm.kt`, `data/SecurityLogStore.kt` | Alarme aus dem Sicherheitsprotokoll | `onSecurityLogsAvailable` | Tabelle Tag → Stufe | L `Sicherheitsprotokoll` + B `SicherheitslogBewerter` (Tabelle 1:1); `SICHERHEITSPROTOKOLL`; Boot-Prüfzustand = Zustand | M4 |
| 10 | `SecurityLogStore.capturePreRebootLogs` | Ereignisse vor dem Neustart sichern | BOOT_COMPLETED | speichern | LZ Boot-Abgleich | M4 |
| 11 | `sentinel/DefaultAppWatch.kt` | Standard-SMS/Telefon/Browser/Assistent/Home gewechselt (nur beobachten) | SCREEN_ON, Dienststart | Audit, Meldung, Auslöser | L `StandardApps` (Intent-Auflösung wie Warden); `STANDARD_APP_GEAENDERT` Warnung | M4 |
| 12 | `sentinel/AppAllowlistGuardManager.kt` | Zero-Trust: neue Apps pausieren | `PACKAGE_ADDED` (nicht replacing) über DAS; Nachhol-Abgleich Boot/Dienststart | `setPackagesSuspended` | LZ Paketempfänger → `Auftrag.Pakete(REAKTION)` → L3; Freigabe nur mit PIN | M4 |
| 13 | `WardenDeviceAdminService.checkRequestedPermissions` | Update fordert neue Rechte an | `PACKAGE_REPLACED/ADDED`, gebündelt | Meldung | App-Prüfung; `APP_AUFFAELLIG` Warnung | M4 |
| 14 | `data/AppScanner.kt` (+ `data/TrustedApps.kt`) | Muster: Sideload, Bedienungshilfe, Overlay, Admin, kein Startsymbol | Paketereignisse, Seite | Befunde | L `AppPruefung` + B; vertraute Apps ausgenommen | M4 |
| 15 | `sentinel/PermissionGuardManager.kt`, `receiver/PermissionGuardAlarmReceiver.kt` | verdächtigen Apps gefährliche Rechte entziehen, optional einfrieren | Alarmkette, nach Paket-Scan | `setPermissionGrantState(DENIED)` | Worker 24 h + nach Paketereignis → `Auftrag.Rechte`/`Pakete` (L3); ~~Einfrieren nur Einzelschalter~~ *E-25: kein Einfrieren – Rechteentzug + Zero-Trust-Pausieren (Festung) reichen* | M4 |
| 16 | `sentinel/PermissionAutoResetManager.kt`, `receiver/PermissionAutoResetAlarmReceiver.kt` | ungenutzte Rechte zurücknehmen (DENIED → DEFAULT) | Alarm täglich | Rechte entziehen | ~~Worker 24 h → `Auftrag.Rechte`; braucht Nutzungszugriff~~ *Änderung 07.10.2026 (E-17):* **nicht selbst gebaut**; L `AutoRevoke` prüft im 24-h-Takt nur, ob die Android-Systemfunktion (Auto-Revoke seit Android 11) aktiv ist, und zeigt das als **Zustand** (keine Ereignisart, kein Auftrag) [Wissen: Lesbarkeit für fremde Pakete in M6 prüfen, sonst „nicht lesbar“] | M6 |
| 17 | `sentinel/IdentWatch.kt` | Gerätename, BT-Name/-Sichtbarkeit, Suche, Privates DNS, Captive Portal geändert | Observer Global, SCREEN_ON, 6 h | Hinweis | L `Kennungen` + `MengenBewerter`; `KENNUNG_GEAENDERT` Hinweis | M4 |
| 18 | `sentinel/AccountWatch.kt` | Konto hinzu/weg (FRP) | `addOnAccountsUpdatedListener`, `ACCOUNT_REMOVED`, 6 h | Warnung/Gefahr | L `Konten` (Namen gekürzt); `KONTO_GEAENDERT` | M4 |
| 19 | `sentinel/MediaWatch.kt` | microSD/USB-Stick eingehängt | `StorageVolumeCallback`, `MEDIA_*`, 6 h | Hinweis, gesperrt Warnung | L `Datentraeger`; `DATENTRAEGER_EIN/AUS` | M4 |
| 20 | `sentinel/ClockWatch.kt` | Uhr verstellt; **Hochwassermarke** für Export-Frische | `TIME_CHANGED`, `TIMEZONE_CHANGED`, 6 h | Marke, Meldung | L `Uhr` + B `UhrBewerter` (Sprung = ΔWand − ΔLauf je Boot); `UHR_VERSTELLT`; Fakt `jetztWandMs` | M4 |
| 21 | `sentinel/PolicyDriftGuard.kt`, `DriftKern.kt`, `receiver/PolicyDriftAlarmReceiver.kt` | Soll-Abgleich; Orchestrator aller Nachholprüfungen | Alarm 6 h, „jetzt prüfen“ | Befund, Reparatur | B `SollAbgleich` (rein); Worker 6 h; Reparatur `Auftrag(ABGLEICH)` nur einschalten; `SOLL_ABWEICHUNG` | M4 |
| 22 | `data/AuditLog.kt` `checkIntegrityAndAlert`, `data/AuditChain.kt`, `data/AuditMacLauf.kt` | Kettenbruch erkennen | 6 h | Alarm | `:kern/protokoll` Prüfung + Worker 6 h; `PROTOKOLL_BRUCH` Gefahr, Abbruch = Warnung | M4 |
| 23 | `data/GuardHealth.kt` | stilles Scheitern eines Wächters | jede Ausführung | Ausfall-Meldung | `:kern WaechterGesundheit`; Ausfall (Warnung) ≠ Zustand | M4 |
| 24 | `FrischePin.fremdeBedienungshilfe` (`WardenApplication.kt`) | Verschärfung des PIN-Nachweises bei fremder Bedienungshilfe | Ergebnis von #1/#2 | keine 30-s-Frist | `:kern FrischePin` liest Wächterzustand | M4 |

### 5.2 Gerät in fremder Hand (K-C) und Automatiken

| # | Warden | Zweck | Auslöser | Reaktion Warden | Vigil | M |
|---|---|---|---|---|---|---|
| 25 | `sentinel/UsbAutoLockManager.kt` | USB-Daten bei Sperre aus (MTP; optional Datenleitung) | SCREEN_OFF, USER_PRESENT | Restriktion setzen/lösen, Besitzmerker | A `UsbAutoSperre` + Besitzliste; Hardware-Variante nur mit `canUsbDataSignalingBeDisabled` | M5 |
| 26 | `data/UsbAccessoryAllowlist.kt` | angesteckte Geräte merken, vertraut markieren | `USB_DEVICE/ACCESSORY_ATTACHED` bei entsperrt | Liste | Teil von #25/#27; Seite `Automatik` | M5 |
| 27 | USB-Wächter (`WardenGuardService` USB-Empfänger, `Guard.USB_WATCH`), `sentinel/ForensikZubehoer.kt` | USB-Datenverbindung bei gesperrtem Gerät; AOA-Zubehör vertraut, PC nie | `USB_STATE` (+ 3 s Wartezeit für AOA) | Auslöser `USB_CONNECTED_LOCKED` | A `UsbForensik`; `USB_BEI_SPERRE` | M5 |
| 28 | `sentinel/RegelNeustart.kt` | Forensik-Neustart mit Schleifenschutz | Regelaktion | `reboot`, Anruf ⇒ übersprungen | Aktion `NEUSTART_BFU` (1×/10 min, nur AFU) | M5 |
| 29 | `sentinel/LockscreenLockdownManager.kt` | Diebstahl-Sperre: Funk/Standort-Einstellungen bei Sperre | SCREEN_OFF/ON, USER_PRESENT, Boot | Restriktionen mit Besitzliste (WD-04) | A `DiebstahlSperre` | M5 |
| 30 | `sentinel/InactivityRebootManager.kt`, `receiver/InactivityRebootAlarmReceiver.kt` | Neustart nach N min ohne Entsperren (BFU) | Alarm ELAPSED, Entsperren plant neu | `reboot`, Anruf ⇒ Folgeversuch | A `Inaktivitaet` + Alarm | M5 |
| 31 | `InactivityRebootManager` O-03, `receiver/DailyRebootAlarmReceiver.kt` | täglicher Neustart HH:MM (W2 hatte ihn gestrichen, V5 holt ihn zurück) | Alarm RTC | `reboot` | A `TaeglicherNeustart` + Alarm; Experte `daily_reboot` (E-19) | M5 |
| 32 | `data/LoginWatchdog.kt` | Fehlversuchs-Schutz | `onPasswordFailed/Succeeded` | Schwelle ⇒ Neustart (kein Löschen) | `FEHLVERSUCH` (Hinweis), `FEHLVERSUCHE_SCHWELLE` → `NEUSTART_BFU`; `LOESCHEN` nur E-8 | M5 |
| 33 | `sentinel/ScreenLockWatch.kt` | Displaysperre entfernt/geschwächt | `onPasswordChanged`, USER_PRESENT, Dienststart, 6 h | Gefahr/Warnung | L `Displaysperre` + B; `DISPLAYSPERRE_SCHWAECHER` | M5 |
| 34 | `sentinel/BiometricWatch.kt` | neuer Fingerabdruck/Gesicht | SCREEN_ON, Dienststart, 6 h | Meldung | L `Biometrie` (Kanarienschlüssel `Cipher.init`); `BIOMETRIE_NEU` Gefahr | M5 |
| 35 | `sentinel/BootSpur.kt` | BOOT_COUNT-Übergang einmal je Boot bewerten | Boot, Dienststart, 6 h | Grundlage #36/#37 | B `BootSpurBewerter` (rein, idempotent je Boot) | M5 |
| 36 | `sentinel/SafeModeWatch.kt` | Start im abgesicherten Modus | über #35 + Sicherheitslog-Gegenprobe | Meldung | `ABGESICHERTER_START` Warnung | M5 |
| 37 | `sentinel/RebootWatch.kt` | Neustart ohne Herunterfahren | #35 + `ACTION_SHUTDOWN` | Hinweis; > Schwelle/24 h Warnung | `UNERWARTETER_NEUSTART`; Vigil-eigene Neustarts gemerkt | M5 |
| 38 | `sentinel/SimKillswitch.kt` | SIM bei gesperrtem Gerät entnommen | `SIM_STATE_CHANGED`, SCREEN_ON/OFF, USER_PRESENT | sperren; optional Löschen nach 15 s | A `SimNotschalter` (Übergang READY→ABSENT, BOOT_COUNT); `SIM_ENTNOMMEN_GESPERRT` → `SPERREN`; Löschen nur E-8 | M5 / M8 |
| 39 | `sentinel/OfflineWatch.kt` | Gerät N min offline (15/30/60/120) | Netz-Callback, Minutentakt | Auslöser je Schwelle einmal | A `Offline` (Marke `elapsedRealtime`, persistent); `OFFLINE_SEIT(n)` | M5 |
| 40 | `sentinel/NetzwegWaechter.kt`, `data/Netzweg.kt` | WLAN-Schalter-Sperre nie ohne Mobilfunkweg | Minutentakt mit #39 | Sperre aufheben, Meldung | A `Netzweg`: Laufzeitwirkung aussetzen, Soll bleibt (§2.6); Protokoll + Hinweis | M5 |
| 41 | `sentinel/RadioAutoOffManager.kt`, `receiver/RadioAutoOffAlarmReceiver.kt` | WLAN/BT aus, wenn X min an und unverbunden | Alarmkette | Funk aus | A `FunkAutoAus` + Alarm; Experte (E-18) | M5 |
| 42 | `sentinel/RuleEngine.kt`, `sentinel/RegelAusfuehrer.kt` | „wenn X, dann Y“; serieller Ausführer | 26 Auslöser | 7 Aktionen | `:kern` Pipeline + Reaktionstabelle; LZ `Strang` | M4 / M5 |
| 43 | `security/PinManager.kt` (Duress-Hash), `security/DeviceWipe.kt` | Notfall-PIN | Eingabe der Notfall-PIN | `wipeDevice` | `:ui-nachweis` erkennt; `NOTFALL_PIN` → `NEUSTART_BFU`; Löschen nur E-8 | M5 / M8 |
| 44 | `security/PinAttemptGuard.kt` | Vigil-PIN-Durchprobieren bremsen | falsche PIN | Wartezeit | `:kern PinBremse` (Wand + Lauf) | M1 |
| 45 | `security/SessionGuard.kt`, `WardenApplication.registerSessionLock*` | Sitzung bei Display aus/Hintergrund beenden | SCREEN_OFF, Hintergrund | Sitzung sperren | `FrischePin.verfallen()`; keine Sitzung als Nachweis | M3 |

### 5.3 Kiosk

| # | Warden | Zweck | Auslöser | Reaktion Warden | Vigil | M |
|---|---|---|---|---|---|---|
| 46 | `sentinel/SentinelManager.kt`, `SentinelTriggerProfile.kt`, `SentinelRestrictionPlan.kt`, `ui/SentinelActivity.kt`, `SentinelHomeAlias` | Kiosk (Lock Task) mit Strenge-Profilen, eigene Restriktionen nur selbst zurücknehmen | Nutzer, Kachel, Regel `ENGAGE_KIOSK`, Boot | Lock Task + Restriktionen | `KioskActivity`, `:geraet/LockTask`, A `Kiosk`; `KIOSK_EIN` mit L2; nur Vigil-Kiosk (W2: „Kiosk nur Sentinel“), Fremd-App E-12 | M6 |
| 47 | `SentinelManager.escalate` (3 Tode/60 s) | Wachhund bei wiederholtem Dienst-Tod | Dienstneustart ohne Intent | Eskalation | LZ zählt DAS-Neubindungen/Prozessneustarts → `AUSFALL` Warnung; Eskalation nur bei aktivem Kiosk | M6 |
| 48 | `BootReconciliationReceiver` (Kiosk-Teil) | Kiosk nach Neustart fortsetzen | BOOT_COMPLETED | Activity starten | LZ Boot-Abgleich → `KioskActivity` | M6 |

### 5.4 Zyklen, Boot, Infrastruktur

| # | Warden | Zweck | Auslöser | Reaktion Warden | Vigil | M |
|---|---|---|---|---|---|---|
| 49 | `receiver/BootReconciliationReceiver.kt` | nach Boot/Update: Neuplanen, Selbstschutz, Lockdown, Boot-Spur, Zero-Trust, Vor-Neustart-Logs | `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED` | 11 Schritte | LZ `BootEmpfaenger` → eine beschleunigte Arbeit, Schritte einzeln abgesichert | M4 |
| 50 | `sentinel/AlarmSelfHealJob.kt` | fehlende Alarmketten neu planen (nur wenn PendingIntent fehlt) | JobScheduler 12 h | neu planen | Termin-Selbstheilung im 6-h-Worker (`FLAG_NO_CREATE`-Prinzip, kein Verschieben) | M5 |
| 51 | `sentinel/WardenGuardService.kt` | Vordergrunddienst als Empfänger-Host | unter DO immer | – | `VigilAdminService` als Host; Vordergrunddienst nur nach E-4 | M4 |
| 52 | `sentinel/WardenDeviceAdminService.kt` | Prozessanker, Paketempfang | Systembindung | Zero-Trust-Abgleich, Scan | `VigilAdminService` | M0 / M4 |
| 53 | `receiver/WardenDeviceAdminReceiver.kt` | DAR-Callbacks | `onPasswordFailed/Succeeded/Changed`, `onSecurityLogsAvailable`, `onNetworkLogsAvailable`, `onLockTaskModeEntering/Exiting`, `onEnabled/Disabled` | Verteilung | `VigilDeviceAdminReceiver` (+ `onTransferOwnershipComplete`) reiht nur ein | M0 / M4 |
| 54 | `data/SecurityReport.kt`, `receiver/SecurityReportAlarmReceiver.kt` | Wochenbericht | Alarm 7 Tage | Benachrichtigung (Kanal Bericht) | Worker 7 d; `:kern bericht` | M6 |
| 55 | `AuditExportErinnerung` (`data/DiagnoseZusammenfassung.kt:214`), `data/ConfigExporter.kt:58` (30 Tage) | Export-Erinnerung | Seite, Wochenbericht | Erinnerung | ein Zustand „Export älter als 30 Tage/Füllstand“ + Zeile im Wochenbericht; Export-Frische ≤ 7 d für L1 | M6 |
| 56 | `data/AuditFlutschutz.kt`, `data/ProtokollFlut.kt` | Flutschutz Protokolle | jeder Eintrag/Stapel | zusammenfassen | `:kern ereignis/Flutschutz` | M2 / M4 |
| 57 | `data/AuditKuerzung.kt` | Kürzung mit Vermerk | Grenze erreicht | verketteter Vermerk | `:kern protokoll` + `:daten` | M2 |
| 58 | `data/NetworkLogStore.kt` | Netzprotokoll abholen | `onNetworkLogsAvailable` | speichern | LZ + `:daten`; Experte, Standard aus (E-14) | M6 |
| 59 | `data/SelfIntegrity.kt` | debuggable/Debugger/fremde Signatur | Prozessstart | Audit-Hinweis | `Integritaet` im Start-Ablauf | M7 |
| 60 | `data/AppExitDiagnose.kt` | Exit-Gründe früherer Prozesse | Prozessstart | Audit | Start-Ablauf, ohne Stacktrace | M7 |
| 61 | `data/SelfGrant.kt` | Benachrichtigungsrecht selbst gewähren | Prozessstart | gewähren | `:geraet` im Start-Ablauf | M4 |
| 62 | `data/SelfProtection.kt` `reconcile` | Selbstschutz nach Boot/Update | Boot | nachziehen | Teil des Soll-Abgleichs (`self_protection` ist Katalog-ID) | M7 |
| 63 | `data/SelfUpdater.kt` (`UpdatePruefung`), `receiver/SelfUpdateResultReceiver.kt`, `Guard.SELF_UPDATE` | Selbstupdate-Prüfung und Ergebnis | Nutzer, Ergebnis-Broadcast | Wächter grün/rot, Meldung | `:kern update` (Prüfregeln) + `:geraet Installierer` + LZ Ergebnis-Empfänger | M7 |
| 64 | `nativecore/*` (`Guard.NATIVE_KERN`: Laden, Selbsttest, Absturz-Riegel) | Prüfkern verfügbar? | Prozessstart | Notbetrieb | **Rest in Kotlin:** Prüfstellen-Selbsttest beim Start (eingebaute Goldfälle + Katalog↔Maßnahmen-Abgleich); scheitert er ⇒ Ausfall-Meldung und fail-closed (Verschärfungen verweigert, Lockerungen erlaubt); kein zweiter Kern, kein Notbetrieb | M1 / M6 |
| 65 | `kontrolle/*` (`Guard.KONTROLLE`) | Kontroll-PC: Kopplung, signierter Prüfbericht, QR-Folge | Nutzer | – | **Rest in Kotlin:** signierter Export + `ExportPruefen` am Gerät (§4.6); Zustand „Signaturschlüssel vorhanden, letzter Export“ | M6 |
| 66 | `data/LegacyCleanup.kt` | Altlasten früherer Versionen entfernen | Boot | zurücknehmen | inhaltlich entfällt (keine Vorversion); Ersatz: Schema-Migration (`v`) im Boot-Abgleich | M2 |
| 67 | `sentinel/ExitHealthWatch.kt` (`Guard.EXIT_HEALTH`) | Auswege nutzbar? (PIN, Codes, Biometrie, Displaysperre-Notweg, Export) | 6 h, „jetzt prüfen“ | Befund ab Warnung ⇒ Wächter rot | B `AuswegBewerter` im 6-h-Lauf, gleiche Zählung wie L2; **Zustand**, nicht Ausfall (Review §1.4) | M6 |

*Vermerk 08.10.2026 (E-86):* Für #38 SIM-Notschalter, #39 Offline und #41 Funk-Auto-Aus gibt es **keine**
Katalog-IDs (`sim_killswitch`, `offline_watch`, `radio_auto_off` wurden nie angelegt); sie bleiben **dauerhaft
Automatik-Einstellwerte** (`Einstellwerte.simNotschalter`, `offlineSchwellen`, `funkAusWlan`/`funkAusBt`/
`funkAusMinuten`) wie Funk-Auto-Aus nach E-26, einstellbar auf der Seite `Automatik` mit PIN. Der Katalog bleibt bei
48 IDs.

**Nicht übernommen, weil in Warden bereits entfernt:** Auslöser `DECOY_OPENED` (Köder-App, `retired`,
`BERICHT-KOEDER-ENTFERNT-2026-10-02.md`). **Keine Automatik, nur Bedienelemente** (übernommen als Feature, §3.4):
Kacheln `ui/tile/UsbTransferTileService.kt`, `CameraTileService.kt`, `SentinelTileService.kt`, `RebootTileService.kt`
(Ausschalten nur mit Nachweis über `KachelEntschaerfenActivity`), `receiver/AppScannerActionReceiver.kt`
(Deinstallations-Ergebnis, M4). **Debug-Simulatoren** `data/WaechterSimulation.kt`, `NetzwegSimulation.kt`,
`EingabeSimulation.kt` liegen in Warden in `main` (Review §3.1) – in Vigil nur `:app/src/debug`.

**Zählung:** 67 inventarisierte Wächter/Automatiken/Abläufe (alle 31 Einträge aus `enum Guard` sind abgedeckt:
USB_AUTO_LOCK #25, INACTIVITY_REBOOT #30, PERMISSION_GUARD #15, RADIO_AUTO_OFF #41, SENTINEL #46, LOGIN_WATCHDOG #32,
SIM_KILLSWITCH #38, POLICY_DRIFT #21, PERMISSION_AUTO_RESET #16, SECURITY_REPORT #54, RULE_ENGINE #42,
ACCESSIBILITY_WATCH #1, ALARM_SELF_HEAL #50, USB_WATCH #27, ACCESS_WATCH #2–4, DEFAULT_APP_WATCH #11,
SECURITY_ALARM #9, USER_CA_WATCH #8, EXIT_HEALTH #67, KONTROLLE #65, SELF_UPDATE #63, NATIVE_KERN #64, ADB_WATCH #7,
SCREEN_LOCK_WATCH #33, ACCOUNT_WATCH #18, CLOCK_WATCH #20, MEDIA_WATCH #19, IDENT_WATCH #17, BIOMETRIC_WATCH #34,
SAFE_MODE_WATCH #36, REBOOT_WATCH #37). Ergebnis: **64 voll übernommen, 2 mit Kotlin-Rest (#64 Prüfkern, #65
Kontroll-PC), 1 durch Schema-Migration ersetzt (#66)**; zusätzlich 1 Auslöser in Warden bereits entfernt (`DECOY_OPENED`).

### 5.5 Ereignisarten in Vigil (eine Liste, Architekturtest: jede hat Erzeuger und Tabellenzeile)

`BEDIENUNGSHILFE_NEU`, `ZUGRIFF_NEU`, `GERAETEADMIN_NEU`, `AUTOFILL_NEU`, `OVERLAY_NEU`, `APP_AUFFAELLIG`, `ADB_AN`,
`NUTZER_CA_NEU`, `SICHERHEITSPROTOKOLL`, `STANDARD_APP_GEAENDERT`, `KENNUNG_GEAENDERT`, `KONTO_GEAENDERT`,
`DATENTRAEGER_EIN`, `DATENTRAEGER_AUS`, `UHR_VERSTELLT`, `SOLL_ABWEICHUNG`, `PROTOKOLL_BRUCH`, `USB_BEI_SPERRE`,
`FEHLVERSUCH`, `FEHLVERSUCHE_SCHWELLE`, `DISPLAYSPERRE_SCHWAECHER`, `BIOMETRIE_NEU`, `ABGESICHERTER_START`,
`UNERWARTETER_NEUSTART`, `SIM_ENTNOMMEN_GESPERRT`, `OFFLINE_SEIT`, `NOTFALL_PIN`, `BILDSCHIRM_AUS`, `ENTSPERRT`,
`GESTARTET` – 30 Arten (Warden: 26 Auslöser). Neue Arten nur mit Nutzerentscheidung (Prozessregel W1 §3).

---

## 6. Teststrategie

### 6.1 Ebenen

| Ebene | Wo | Werkzeug | Inhalt | Wann |
|---|---|---|---|---|
| Unit (JVM) | `:kern` | JUnit 5 | Prüfstelle je Regel, Plan, Änderungspfad je Herkunft (inkl. „Sitzung ohne Nachweis ⇒ BrauchtFrischePin“, Kachel-Lücke), FrischePin, PinBremse, alle Bewerter und Automaten, Reaktionstabelle, Protokollformat, Wochenbericht | jeder Build |
| Akzeptanz: Testvektoren | `:kern` + `:testing` | JUnit 5 `@TestFactory` | Adapter liest `Warden/testvectors/gate/*.json` (11 Dateien, 138 benannte Fälle + `relevanz.json`, `schema.json`; `format: warden-testvektoren`) als **eingefrorene Kopie** nach `kern/src/test/resources/warden-vektoren/` (Quelle + SHA-256 in `HERKUNFT.md`); gleiche Urteile, gleiche Codes, gleiche IDs. Fälle mit `KERN_NOTBETRIEB` werden mit Begründung ausgeschlossen. Dazu eigene Vigil-Vektoren (`format: vigil-testvektoren`, Konzept §5d) | jeder Build |
| Eigenschaften | `:kern` | **kotest-property** (eigenständig in JUnit-5-Tests, `checkAll`, Shrinking) | P1 Lockerung ⇒ ERLAUBEN, P2 Trio, P3 unlesbar ⇒ VERWEIGERN, P4 Urteil-IDs ⊆ relevant, P5 Monotonie, P6 Determinismus, P7–P12 wie `eigenschaften.rs:152-398`; zusätzlich Pfad-Eigenschaften: ABGLEICH/REAKTION erzeugen nie Aus-Schritte; Automaten liefern nach `ENTSPERRT` nie verbleibende Besitz-Restriktionen | jeder Build |
| Architektur | `:pruefung-architektur` | **Konsist** + `pruefeModulgraph` | §6.4 | jeder Build |
| Android-Unit | `:daten`, `:geraet`, `:waechter`, `:laufzeit` | **Robolectric: ja**, gezielt | DataStore + Protokolldatei mit simuliertem Stromausfall, Kanäle (genau 3), Empfänger-Verteilung, Leser gegen Shadows, Massnahmen-Tabelle vollständig | jeder Build |
| Compose-UI | `:design`, `:ui-*` | Compose-Test auf Robolectric + **Roborazzi** | Komponentenkatalog hell/dunkel/200 %, je Seite Kernzustände, Semantik (Überschriften, 48 dp), Nachweis-Fluss | jeder Build |
| Emulator | AVD (§6.2) | Sonnet, Testkarten | jede Durchlauf-Änderung am laufenden DO | nach jedem Coding-Durchlauf |
| Gerät Core-M6 | Nutzer + Sonnet | Gerätekarten | nur nach ausdrücklichem Nutzer-Go | M9 |

**Empfehlungen:** kotest-property statt jqwik (Kotlin-nativ, Generatoren als Kotlin-Lambdas, läuft ohne
Kotest-Runner in JUnit 5; jqwik ist Java-zentriert und eine eigene JUnit-Engine) [Einschätzung]. Konsist statt ArchUnit
(arbeitet auf Kotlin-Quelltext inkl. Dateinamen, Importen, Aufrufen und Modulen; ArchUnit prüft Bytecode, sieht
Kotlin-Erweiterungsfunktionen und Dateiebene schlechter, und Warden prüfte schon per Quelltext-Scan,
`AenderungsWegeTest`) [Einschätzung]. Robolectric nur mit `@Config(sdk = 35/36)`, falls SDK 37 noch nicht unterstützt
wird [Wissen].

### 6.2 Emulator

- Eigene Skriptkopie `vigil/tools/emulator.sh` (aus Warden `tools/emulator.sh`, AVD und Snapshot als Variablen,
  Port 5556); **nie** die Warden-AVD `warden-api36` für Vigil nutzen (zweiter DO, fremder Snapshot) und nie beide
  Emulatoren gleichzeitig.
- AVDs: `vigil-api35` (`google_apis` x86_64, wie Core-M6-Stand) und `vigil-api36`. Installiert ist heute nur
  `system-images/android-36/default` [belegt: `~/Android/Sdk/system-images`]; das API-35-Abbild muss in M0
  heruntergeladen werden.
- Snapshots: `vigil-do-basis` (DO, keine Displaysperre) und `vigil-do-gesperrt` (Test-PIN per `adb shell locksettings`).
  In Warden lehnte der Agenten-Harness `locksettings set-pin` ab (`GERAETETEST-P06-EMULATOR-2026-10-07.md`, FS-12) –
  dafür braucht es eine Freigabe-Regel, die **nur der Nutzer** setzt (E-20).
- Jede Karte beginnt mit `reset` (`start` lädt keinen Snapshot). `emu kill` = Stromausfall-Test der Kette.
- Zerstörende Karten (Löschreaktion, Werksreset-Sperre, ADB-Sperre) nur am Emulator, mit Vorankündigung im Bericht,
  danach Snapshot neu laden.
- **Nie** Notruf, Dialer oder den Kiosk-Notrufpfad bedienen; Kiosk-Karten prüfen nur Vigil-Oberfläche, Lock-Task-Zustand
  und Ausstieg per PIN. L2C/Notruf im Kiosk bleibt eine reine Nutzer-Karte.

### 6.3 Testkarten (Format wie Warden `GERAETETEST-*`)

Bericht `vigil/docs/tests/EMULATORTEST-M<n>-<lauf>-<datum>.md` mit: Kopf (Commit, APK-SHA-256, AVD, Snapshot),
**Wichtigste Abweichung der Annahmen**, **Tabelle** `| Karte / Prüfpunkt | Ergebnis | Beleg |` mit Ergebnis grün /
gelb / rot / nicht belegt / ausgelassen (Grund), **Befunde**, **Ausgelassen mit Grund**, **Endzustand**, **Laufzeit**.
Kartenkennung `V-M<n>-<nr>`; jede Karte nennt Vorbedingung (Snapshot), Schritte (UI oder adb), Erwartung, Beleg
(Bildschirmfoto, `dumpsys device_policy`, Protokollzeile, `uiautomator dump`). Keine Seriennummern, MACs, PINs oder
Bestätigungswörter in Berichten; Test-PIN nur als „Test-PIN“.

### 6.4 Architekturregeln (Konsist, ergänzt aus Konzept §5b)

1. DPM-, UserManager-, WifiManager-**Setter** und `PackageInstaller.createSession` nur in `:geraet`.
2. `Geraet.setzen(` nur in `kern/aenderung/Aenderungen.kt` (E-76: auch die Automaten gehen als `Auftrag.Laufzeit` durch
   den Pfad; `Auftrag.Laufzeit(` nur aus `kern/automatik`);
   `neustart(`/`sperrenJetzt(` nur in `kern/reaktion`, `kern/aenderung`, `laufzeit/AutomatikAusfuehrer.kt`;
   `loeschen(` nur in `kern/reaktion/Loeschreaktion.kt` (nur nach E-8, sonst kein `wipe*` im Code).
3. `NotificationChannel(` nur in `laufzeit/meldung/Kanaele.kt`; genau 3 Kanäle (Gefahr HIGH, Warnung DEFAULT,
   Bericht LOW), ein vierter nur nach E-4.
4. Kein toter Pfad: jede Katalog-ID ↔ genau eine Maßnahme; jede `Pruefregel` in `Pruefstelle.REGELN` und mit mindestens
   einer erreichbaren Katalog-ID/Anfrageart; jede `Herkunft` und jede `EreignisArt` mit Produktionserzeuger und
   Tabellenzeile; jeder Wächter-Leser in der Wächterliste von `:laufzeit` (Lehre „L3 tot“, `BERICHT-P05-L3`).
5. `registerReceiver`, `ContentObserver`, `WorkManager`, `AlarmManager`, `JobScheduler` nur in `:laufzeit`.
6. `:ui-*` importiert nichts aus `:daten`, `:geraet`, `:waechter`, `:laufzeit` und kein anderes `:ui-*`.
7. Kein `Build.VERSION.SDK_INT`-Vergleich außer gegen `BAKLAVA` (36) oder höher.
8. `src/main` enthält kein `Simulator`/`Simulation`; Debug-Hilfen nur `src/debug`.
9. Genau drei Activities; jede setzt die sicheren Fenster.
10. Klassen mit Geheimnissen (`PinNachweis`, `Code`, `PinHash`) überschreiben `toString` ohne Inhalt.
11. Jeder Wächter benutzt `WaechterLeser` + Bewerter; jede Automatik ist ein `:kern`-Automat (keine Logik in Empfängern).

**Statische Prüfung:** Android Lint (`warningsAsErrors` für Sicherheits-Checks), detekt mit Projektregeln
[Wissen: Kompatibilität detekt ↔ Kotlin 2.4 in M0 prüfen; sonst nur Lint + Konsist]. ~~**CI (GitHub Actions)**~~
*(E-104: kein CI auf GitHub – das Repo ist privat)*: **lokale Prüfung `tools/pruefen.sh`** vor jedem Commit und Release
– Gradle-Wrapper-Prüfsumme (`gradle/wrapper/gradle-wrapper.jar.sha256`, offizieller Wert von services.gradle.org),
dann unter dem Build-Lock `pruefeModulgraph testDebugUnitTest lintDebug detekt assembleDebug assembleUpdateProbe
assembleR8test pruefeR8test` mit JDK 25; keine Geheimnisse, kein Signieren, kein Release-Build (Release nur über
`tools/release.sh`, das `tools/pruefen.sh` als Vorbedingung ruft).

---

## 7. Release und Betrieb

- **Signaturschlüssel:** eigener Vigil-Schlüssel (E-9), erzeugt und offline gesichert **vom Nutzer**; Pfad über
  `keystore.properties` (gitignored, steht schon in `.gitignore`). Agenten lesen weder Schlüssel noch
  `keystore.properties`; `assembleRelease` bricht ohne Schlüssel ab. Für Agententests gibt es den Build-Typ `r8test`
  (R8, debug-signiert, nicht debuggable, wie Warden). Der Zertifikat-Fingerabdruck steht öffentlich in
  `tools/release-fingerprint.txt` und ist die Referenz der Signatur-Selbstprüfung und des Selbstupdates.
- **Versionierung:** `versionName` SemVer (0.x bis Release 1.0), `versionCode` +1 je Commit mit App-Änderung,
  CHANGELOG-Zeile je Durchlauf. Release-Ablauf als Skript `tools/release-nachbereitung.sh` (aus Warden):
  Tag, `SHA256SUMS`, R8-Mapping archivieren, `apkanalyzer`-Prüfung „keine Debug-Klassen“.
- **Selbstupdate:** einziger Update-Weg nach Inbetriebnahme; Quelle Datei (microSD/Downloads per SAF). Weil
  `usb_file_transfer` auch USB-Sticks sperrt (Plan K-8), steht der Weg über microSD in der Einführung.
- **Provisioning per adb** (Gerät ohne Konten, ein Nutzer): `adb install vigil-<version>.apk`, dann
  `adb shell dpm set-device-owner de.ble1st.vigil/.VigilDeviceAdminReceiver`; danach Einführung; USB-Debugging bleibt
  bis zur Stufe „Alltag“ an (Rückweg-Hinweis). adb ist Plattformwerkzeug, kein Vigil-PC-Programm.
- **Übergabe Warden → Vigil (Option, E-1):** Vigil erklärt `<support-transfer-ownership/>`; in
  `onTransferOwnershipComplete` liest Vigil Restriktionen zurück und übernimmt sie über `Herkunft.UEBERNAHME` (nur
  einschalten) als Soll; Warden-eigene Laufzeit-Restriktionen (Kiosk, Diebstahl-Sperre) werden vorher in Warden
  aufgehoben. Auslösen: entweder ein Übergabeknopf in Warden (frische PIN + Wort; Änderung im Warden-Repo, eigener
  Auftrag mit Nutzerfreigabe) oder ein Shell-Weg, falls `dpm` einen Übertragungsbefehl anbietet [Wissen, ungeprüft].
  **Vorher Emulator-Nachweis** (M9a): Warden als DO auf `vigil-api35`, Vigil installiert, Übertragung, Rücklesen,
  Protokoll, Neustart; scheitert er: Werksreset beim Wechsel einplanen.

---

## 8. Meilensteine

**Arbeitsregel je Durchlauf:** Opus implementiert → Build (`export JAVA_HOME=$(ls -d ~/.gradle/jdks/jdk-25* | head -1)`;
`flock -w 3600 ~/.warden-build.lock ./gradlew --no-daemon pruefeModulgraph testDebugUnitTest lintDebug assembleDebug`,
nie parallel) → Commit + Push → Sonnet-Emulatortest (Start mit `reset`) → Commit + Push des Berichts. Ein Durchlauf
≤ 3 KI-h Opus; größere Meilensteine teilen sich in Durchläufe (Spalte „Dl.“).

**Definition of Done (für jeden Meilenstein, zusätzlich zur Zeile):** Build und alle Tests grün (inkl. Konsist,
Vektoren, Eigenschaften), Lint ohne neue Befunde, Emulatorbericht mit allen Karten grün oder begründet gelb, Commit +
Push, versionCode erhöht, CHANGELOG-Zeile, keine neue Prüfregel/Ereignisart/Kanal/Katalog-ID ohne Nutzerentscheidung.

| M | Inhalt | Ergebnis / DoD-Zusatz | Testkarten (Auswahl) | Opus KI-h | Sonnet KI-h | Dl. | hängt ab von |
|---|---|---|---|---|---|---|---|
| **M0 Gerüst, Module, Design** | `build-logic` mit ~~7~~ 6 Plugins, ~~15~~ 10 Module leer (*E-15*), Version Catalog ergänzt (Versionen festgelegt), `pruefeModulgraph`, Konsist-Grundregeln (leer grün), `:design` mit Wald-Tokens, Theme, 8 Grundkomponenten, Kontrast-Test, Roborazzi-Katalog; `MainActivity` + NavHost mit Platzhaltern; `device_admin.xml` (Policies + Transfer, *ohne `wipe-data`, E-8*), `VigilAdminService`-Hülle, eigenes adaptives Icon (*E-16*); detekt/Lint; CI-Workflow; `tools/emulator.sh`, AVD `vigil-api35`, Snapshot `vigil-do-basis`, adb-Provisioning am Emulator | Modulgraph wird durch Verstoß-Test nachweislich rot; App startet als DO im Emulator | V-M0-01 Provisioning, 02 Start hell/dunkel, 03 200 % Schrift, 04 DAS gebunden (`dumpsys device_policy`) | 5–6 | 1–1,5 | 2 | – |
| **M1 Kern** | `:kern` Modell, Katalog, Profile, Prüfstelle L1–L11 (19 Codes), Fakten, Plan, `Aenderungen` mit Ports, FrischePin, PIN-Hash-Logik, PinBremse, Pipeline-Gerüst, Reaktionstabelle, Protokollformat + Kettenprüfung, Prüfstellen-Selbsttest; `:testing` Fakes + Arbs; Vektor-Adapter (138 Fälle), Eigenschaften P1–P12 + Pfad-Eigenschaften | alle Warden-Vektoren außer begründeten Ausschlüssen grün; 100 % der Codes mindestens einmal getroffen | V-M1-01 App unverändert lauffähig (Rauchtest) | 7–9 | 0,5 | 3 | M0 |
| **M2 Daten und Gerät** | `:daten` (DataStore, Protokolldatei fsync, Kopf, Kürzung – *E-29: vor einer Verweigerung wegen nicht schreibbarem Protokoll erst kürzen* –, Flutschutz, Keystore-Schlüssel, Migration), `:geraet` (DpmGeraet, Massnahmen Kern + Experte, FaktenSammler, Rücklesen inkl. asynchronem DHCP-Rücklesen), Verdrahtung `VigilApp` | Änderungspfad am Emulator per Debug-Knopf: Einzel-ID an/aus mit Rücklesen; Stromausfall-Test grün | V-M2-01 Kette nach `emu kill` = Abbruch statt Bruch, 02 Restriktion setzen/rücklesen, 03 unlesbarer Fakt ⇒ Verweigern | 5–6 | 1–1,5 | 2 | M1 |
| **M3 Bedienung Kern** | `:ui-start` (Start, Einführung, NichtVerwaltet), `:ui-nachweis` (PIN, Biometrie Class 3, Wort, Urteil-Dialoge), `:ui-schutz` (Stufen, Vorschau, Katalog), `:ui-protokoll` (Protokoll), `:ui-einstellungen` (Grund, Codes); Sitzungsende bei Display aus/Hintergrund; Kacheln USB-Übertragung + Neustart + `KachelEntschaerfenActivity` | Einführung vollständig; Stufenwechsel ohne Fußangel; Kachel-Abschwächen nur mit Nachweis | V-M3-01 Einführung, 02 Alltag anwenden (Diff), 03 Festung → Alltag nur mit PIN, 04 L1-Wort, 05 Kachel ohne PIN ⇒ verweigert, 06 Sitzung ≠ Nachweis, 07 FLAG_SECURE | 7–9 | 2–3 | 3 | M2 |
| **M4 Wächter K-B + Infrastruktur** | `:laufzeit` (DAS-Host, Empfänger, Boot-Abgleich, Worker 6 h, Strang, Kanäle, Melder privat, SelfGrant), Wächter #1–#24, Zero-Trust, App-Prüfung, Berechtigungs-Wächter, Soll-Abgleich, Kettenalarm, Wächter-Gesundheit, `:ui-waechter` (Wächter, Meldungen), `Apps`, `Eingabe`, `Sicherheitsprotokoll`; Debug-Simulatoren | jede K-B-Ereignisart am Emulator einmal ausgelöst (echt oder Simulator), richtiger Kanal; Ausfall ≠ Zustand sichtbar | V-M4-01 Bedienungshilfe, 02 Benachr.-Zugriff, 03 Admin, 04 Overlay, 05 ADB an, 06 Nutzer-CA, 07 Sicherheitslog-Tag, 08 App installieren ⇒ pausiert, 09 Soll-Abweichung repariert, 10 Konto, 11 microSD (Simulator), 12 Uhr | 9–11 | 3–4 | 4 | M3 |
| **M5 Gerät in fremder Hand, Automatiken, Reaktionen** | Automaten #25–#41, Forensik-Neustart, Fehlversuche, Displaysperre-/Biometrie-/Boot-Spur-Wächter, SIM-Notschalter (ohne Löschen), Offline, Netzweg + `wifi_state`/`bluetooth` + L5, Funk-Auto-Aus, Inaktivitäts- und täglicher Neustart, Notfall-PIN (Neustart), Termin-Selbstheilung, Reaktionstabelle vollständig + Seiten `Reaktionen`, `Automatik`; Snapshot `vigil-do-gesperrt` | Neustart-Wege nur einer (`Neustart` in `:geraet`) mit Anruf-Regel; Besitzlisten nach Entsperren leer | V-M5-01 Display aus ⇒ Diebstahl-/USB-Sperre, 02 Entsperren ⇒ frei, 03 USB bei Sperre ⇒ Neustart 1×/10 min, 04 AOA vertraut ⇒ kein Neustart (Sim.), 05 Inaktivität kurz eingestellt ⇒ Neustart, 06 Fehlversuche, 07 Displaysperre entfernt, 08 Biometrie (wenn Emulator-Fingerabdruck möglich), 09 SIM (Sim.), 10 Offline/Netzweg (Sim.), 11 Alarme nach `force-stop` wiederhergestellt | 8–10 | 3–4 | 4 | M4, E-20 |
| **M6 Kiosk, Berichte, Export** | Kiosk (#46–#48, L2, Kachel, Reaktion `KIOSK_EIN`), Ausweg-Zustand (*E-29: „Protokoll nicht schreibbar“ als Zustand*), *E-38: Ausweg „neuer Protokollschlüssel“ (PIN + Wort, alte Kette „unprüfbar archiviert“, verketteter Vermerk in der ersten neuen Zeile)*, ~~Auto-Reset~~ Auto-Revoke-Zustand (#16, *E-17: nur Systemfunktion prüfen*), Netzprotokoll (E-14), Wochenbericht, Export-Erinnerung, signierter Export + `ExportPruefen`, Seiten `Kiosk`, `Wochenbericht`, `Export` | Kiosk-Ausstieg nur per PIN/Code; Export am Gerät als „intakt“ geprüft, manipulierte Kopie als „Bruch“ | V-M6-01 Kiosk Start/Ausstieg (ohne Notrufpfad), 02 Kiosk nach Neustart, 03 Wochenbericht jetzt (Sim.), 04 Export + Prüfung, 05 manipulierte Exportzeile erkannt, 06 Auto-Revoke-Zustand angezeigt | ~~7–9~~ 6,5–8,5 | 2–3 | 3 | M5, E-12, E-14, E-17 |
| **M7 Betriebsreife** | Selbstschutz, Selbstupdate + Ergebnis, Signatur-Selbstprüfung, Absturz-Erfassung, Backup-Status, `Info`, `Update`, Release-Skript, `r8test`, `apkanalyzer`-Prüfung, Barrierefreiheits-Abnahme aller Seiten, Roborazzi-Referenzen, Android-16-Weichen | Selbstupdate vc n → n+1 unter Festung am Emulator; r8test ohne Simulatoren | V-M7-01 Update gleiches Zertifikat, 02 Downgrade verweigert, 03 fremdes Zertifikat verweigert, 04 Stopp erzwingen/Deinstallieren gesperrt, 05 r8test-Rauchtest aller Seiten, 06 API-36-AVD-Lauf | 5–6 | 2–2,5 | 2 | M6, E-9 (Fingerabdruck) |
| ~~**M8 Löschreaktionen**~~ *entfällt vorerst (E-8 07.10.2026: kein eigener Löschcode; Entscheidung über `setMaximumFailedPasswordsForWipe` nach M7); Werte unten nicht mehr in der Summe* | `:geraet/Loeschen` (`wipeDevice`), Hauptschalter mit PIN + Wort, `LOESCHEN` in Tabelle für Notfall-PIN, SIM, Fehlversuche; L9-Pfade; Konsist-Regel 2 umgestellt | Löschen nur gesperrt, nach Frist, mit Protokollzeile davor | V-M8-01 Schalter ohne Wort ⇒ verweigert, 02 SIM-Fall Abbruch bei Entsperren (Sim.), 03 **zerstörend, angekündigt:** Notfall-PIN ⇒ Emulator gelöscht, 04 L9 bei Reaktions-Herkunft | 2–3 | 1–1,5 | 1 | M7, E-8 |
| **M9 Übergabe und Inbetriebnahme Core-M6 → Release 1.0** | (a) Emulator-Nachweis `transferOwnership` Warden → Vigil; (b) Gerätekarten Core-M6 (Nutzer-Go, Gerät ohne Konto bzw. per Übergabe), 48-h-Akku-/Empfängerbeobachtung (E-4), Release 1.0 signiert vom Nutzer, Tag | Release 1.0 läuft als DO auf dem Core-M6; Pflicht-Gerätekarten grün/begründet gelb | V-M9-01 Übergabe am Emulator, 02 Provisioning/Übergabe am Gerät, 03 Alltag → Festung, 04 Display-aus-Automaten nach 24 h, 05 Selbstupdate am Gerät, 06 Kette nach echtem Neustart | 3–4 | 1,5–2 (+ Nutzertermin) | 2 | M7 (M8 optional), E-1, E-11 |
| **Summe** | *Änderung 07.10.2026: ohne M8, M6 −0,5 h (vorher 58–73 / 17–23,5 / 26)* | | | **55,5–69,5** | **16–22** | 25 | |

Zum Vergleich: Konzept §6.4 nannte 22–29 / 7–11 KI-h für den schlanken Umfang ohne V2/V5/V7 [Einschätzung: der
Mehraufwand stammt zu etwa gleichen Teilen aus den zusätzlichen Wächtern/Kiosk, der vollen Prüfstelle und dem
Multimodul-Gerüst].

---

## 9. Risiken und Gegenmaßnahmen

| Risiko | Wirkung | Gegenmaßnahme |
|---|---|---|
| V5 bringt die Komplexität zurück, die Warden unwartbar machte (Review §3) | Größe, Fehlerpfade | drei Schablonen (§2.4), Ports in `:kern`, Konsist-Regeln 4/5/11, Zeilenbudget je Modul im Meilensteinbericht |
| Robolectric/detekt/Konsist hinken compileSdk 37 bzw. Kotlin 2.4.20 hinterher [Wissen] | Tests laufen nicht | M0 klärt Versionen; Robolectric mit `sdk = 35/36`; detekt notfalls weglassen (Lint + Konsist bleiben) |
| AGP-9-Convention-Plugins: geänderte DSL/Variant-API [Wissen] | M0 verzögert | M0 beginnt mit einem minimalen Plugin je Art und baut stufenweise aus |
| `DeviceAdminService` allein hält Empfänger nicht dauerhaft (E-4) | Display-aus-Automaten fallen still aus | Wächter-Gesundheit misst Empfangsalter; 24-h-Probe am Emulator (M5) und 48 h am Core-M6 (M9); dann Vordergrunddienst + 4. Kanal |
| Netzweg/Offline ohne Minutentakt verpassen Übergänge | WLAN-Sperre ohne Netz | `NetworkCallback` + verzögerter Auftrag + 6-h-Nachholung; Simulator-Karten |
| Emulator ohne Keyguard, `locksettings` vom Harness gesperrt | Sperr-Karten nicht prüfbar | E-20: Nutzer gibt Regel frei oder setzt Test-PIN selbst; sonst Karten „nicht belegt“ bis Core-M6 |
| Löschreaktionen lösen fälschlich aus | Totalverlust | E-8; Schalter + PIN + Wort, nur gesperrt, Frist, BOOT_COUNT-Regel, nie bei Anruf, Protokoll vorher; nur am Emulator getestet |
| Kiosk sperrt aus oder behindert Notruf | Aussperrung, Notrufgefahr | L2 (zwei Ausstiege, PIN lesbar, Notruf bestätigt), PIN-Ausstieg, keine Agententests am Notrufpfad |
| Installationssperre (L7) legt Selbstupdate lahm | kein Update-Weg | nur Experte mit Wort, Warnung, Prüfstelle L7_UPDATE_WEG; Standard aus |
| Auto-Reset braucht Nutzungszugriff | Funktion wirkungslos | E-17; Wächter meldet „nicht lesbar“ als Zustand, nie still |
| Warden-Vektoren ändern sich weiter | Akzeptanztest driftet | eingefrorene Kopie mit SHA-256; Abgleich nur bewusst |
| Übergabe per `transferOwnership` scheitert | Werksreset nötig | Emulator-Nachweis vor jedem Gerätetermin (M9a) |
| Gboard verliert `FLAG_SYSTEM` nach Play-Update | Eingabe-Freigabe sperrt Tastatur | L4 prüft System-IME zum Ausführungszeitpunkt; Eingabe-Seite zeigt aktive Dritt-IMEs |
| Crosscall-FOTA ignoriert Systemupdate-Richtlinie | Updates verzögert | nur anzeigen, kein Aufschieben (Warden-Nutzerentscheidung) |
| Paralleler Build mit Warden | defekte Builds | Bau nur unter `~/.warden-build.lock` |

---

## 10. Offene Nutzerentscheidungen

1. **E-1 Core-M6: jetzt Warden, später Übergabe an Vigil?** Empfehlung wie Konzept: Warden jetzt in Betrieb, Google-Konto
   zum Schluss; Vigil erklärt ab M0 die Übergabe; Übergabe nach Emulator-Nachweis (M9a), sonst Werksreset beim Wechsel.
2. **E-2 Rust oder Kotlin:** durch V1 **entschieden** (reines Kotlin).
3. **E-3 Eigene Vigil-PIN als Nachweis:** Empfehlung ja (+ Codes, optional Class-3-Biometrie).
4. **E-4 Dauerdienst:** Empfehlung zuerst nur `DeviceAdminService`; Vordergrunddienst + 4. Kanal nur bei gemessenem
   Ausfall (24 h Emulator, 48 h Core-M6).
5. **E-5 Stufen:** Empfehlung Alltag (= Warden „Produktiv“), Festung, Zusatz Unterwegs, Einzelschalter – keine
   weiteren Profile.
6. **E-6 Standort erzwingen in Festung:** Empfehlung nein (Experte).
7. **E-7 Konfig-Import:** Empfehlung keiner; nur Export + Prüfung am Gerät.
8. **E-8 Löschreaktionen (Notfall-PIN, SIM-Notschalter, Fehlversuche):** Die **Wächter** werden gebaut (V5),
   Standardreaktion Neustart/Sperren. **Empfehlung: Löschen erst nach M7 entscheiden**; wenn ja, nur Hauptschalter mit
   PIN + Wort, nur gesperrt, mit Frist, Protokoll vorher (M8). Wenn nein, entsteht kein Löschcode.
9. **E-9 Release-Schlüssel:** Empfehlung eigener Vigil-Schlüssel, vom Nutzer erzeugt und offline gesichert; vor M7
   nötig (Fingerabdruck).
10. **E-10 Experte-Umfang:** wächst durch V5/V7 um `wifi_state`, `bluetooth`, Installationssperren, Uhr-Sperre,
    Auto-Deny, Netzprotokoll, täglicher Neustart. **Empfehlung:** alle als Experte, Standard aus, Gesamt ≤ 20 Einträge;
    sonst müssten L5/L7/L8/L11 ohne Aufrufpfad bleiben (verstößt gegen V6).
11. **E-11 Google-Konto am Core-M6:** Empfehlung ja, eigenes Konto ohne Sync, zum Schluss (FRP, Play-Updates).
12. **E-12 Kiosk-Umfang:** Empfehlung nur Vigil-Kiosk (wie W2 „Kiosk nur Sentinel“), kein Fremd-App-Kiosk; L2D wird
    dann nur als Verweigerung („nicht unterstützt“) erreicht. Kiosk als Reaktion nur für `SIM_ENTNOMMEN_GESPERRT` und
    `OFFLINE_SEIT` wählbar.
13. **E-13 Reaktionstabelle einstellbar oder fest?** Empfehlung einstellbar innerhalb der erlaubten Mengen (ersetzt den
    Regel-Editor, jede Änderung mit PIN).
14. **E-14 Netzprotokoll:** Empfehlung übernehmen als Experte, Standard aus (ohne Auswerter nur Datensammlung, Review #35).
15. **E-15 UI-Modulzahl:** Empfehlung 6 Feature-Module; Alternative ein `:ui`-Modul, falls Bauzeit in M3 nicht besser
    wird [Einschätzung].
16. **E-16 Startsymbol/Marke:** Empfehlung eigenes Vigil-Symbol (Wald-Akzent), keine Warden-Bilder.
17. **E-17 Berechtigungs-Auto-Reset:** braucht Nutzungszugriff (AppOps `GET_USAGE_STATS`) [Wissen: ob der DO ihn sich
    selbst erteilen kann]. Empfehlung übernehmen, Standard aus; ohne Zugriff Zustand „nicht lesbar“.
18. **E-18 Funk-Auto-Aus:** Empfehlung übernehmen, Standard aus (Konflikt mit Diebstahl-Sperre ausgeschlossen, weil
    Abschalten nur lockert).
19. **E-19 Täglicher Neustart:** Empfehlung übernehmen als Experte, Standard aus (W2 hatte nur Inaktivität behalten).
20. **E-20 Emulator-Displaysperre:** Für `vigil-do-gesperrt` braucht es `adb shell locksettings`; die Freigabe im
    Agenten-Harness setzt nur der Nutzer. Empfehlung: einmalig freigeben oder Test-PIN selbst setzen und Snapshot
    speichern lassen; sonst bleiben die Sperr-Karten bis M9 „nicht belegt“.
21. **E-21 Overlay- und Install-Erlaubnis-Wächter (Stufe 3 B, in Warden nicht gebaut):** Empfehlung übernehmen (Review §6
    „lohnt“), ohne neuen Kanal, im Zugriffs-Bündel bzw. in der App-Prüfung.

### Entscheidungsstand 07.10.2026 (Nutzer; Supervisor-Ergänzungen bis 08.10.2026)

| Nr. | Entscheidung | Folge für den Plan |
|---|---|---|
| E-1 | Ja: Core-M6 läuft jetzt mit Warden; Übergabe an Vigil erst nach Emulator-Nachweis | M9a bleibt Pflicht vor jedem Gerätetermin; `<support-transfer-ownership/>` ab M0 |
| E-2 | Kotlin | wie V1 |
| E-3 | Ja, eigene Vigil-PIN: PBKDF2/Argon2, Keystore-Schlüssel mit Nutzer-Authentifizierung, Ratenbremse, 5 Codes | §4.5 unverändert; Hash-Verfahren wird in M1 festgelegt |
| E-4 | Nur `DeviceAdminService`; Vordergrunddienst erst nach gemessenem Ausfall | §2.8 unverändert, kein 4. Kanal |
| E-5 | Alltag, Festung, Zusatz Unterwegs | §4.1 unverändert |
| E-6 | Nein (Standort erzwingen nur Experte) | – |
| E-7 | Kein Import | nur Export + `ExportPruefen` |
| E-8 | **Kein eigener Löschcode**; `wipe-data` wird nicht deklariert; falls später gewünscht nur über `setMaximumFailedPasswordsForWipe` (OS-Mechanismus), Entscheidung nach M7 | **M8 entfällt vorerst**; keine Aktion `LOESCHEN`, kein `Loeschen`-Adapter, Konsist verbietet `wipe*` (§4.3, §8) |
| E-9 | Eigener Schlüssel, vom Nutzer vor M7 erzeugt; Signaturschema v3 mit Rotations-Lineage von Anfang an | Rückfrage an den Nutzer vor M7; `tools/release-fingerprint.txt` danach |
| E-10 | Alle Experte-Einträge, Standard aus, ≤ 20 | §4.1 unverändert |
| E-11 | Ja, Google-Konto zum Schluss, ohne Sync, mit 2FA | M9 |
| E-12 | Nur Vigil-Kiosk | L2D nur als Verweigerung |
| E-13 | Reaktionstabelle einstellbar innerhalb fester Mengen, mit PIN, kein „Löschen“ | §4.3; Menge ohne `LOESCHEN` |
| E-14 | Netzprotokoll Experte, Standard aus, Aufbewahrung ≤ 7 Tage mit automatischer Löschung | M6 |
| E-15 | **Weniger UI-Module:** ein `:ui` (plus `:design`, `:app`) statt sechs `:ui-…`; Teilung erst ab ~3000 Zeilen je Bereich oder bei Bauzeitproblemen | **10 Module**: `:app`, `:kern`, `:geraet`, `:daten`, `:waechter`, `:laufzeit`, `:design`, `:ui`, `:testing`, `:pruefung-architektur`; Plugin `vigil.android.feature` entfällt (§2.1, §2.3, M0) |
| E-16 | Eigenes adaptives Icon mit Monochrom-Ebene | M0 |
| E-17 | **Berechtigungs-Auto-Reset nicht selbst bauen**; Vigil prüft nur, ob die Android-Systemfunktion (Auto-Revoke seit Android 11) aktiv ist | Inventur #16 angepasst (Zustand statt Auftrag); M6 −0,5 h |
| E-18 | Funk-Auto-Aus übernehmen, Standard aus | M5 |
| E-19 | Täglicher Neustart Experte, Standard aus | M5 |
| E-20 | Nutzer gibt `adb shell locksettings` am Emulator einmal frei | Snapshot `vigil-do-gesperrt` in M5; Rückfrage an den Nutzer |
| E-21 | Ja (Overlay- und Install-Erlaubnis-Wächter) | M4 |
| Zusatz | `limit-password` wird deklariert (für `onPasswordChanged`), `wipe-data` nicht | `device_admin.xml` ab M0 |
| E-22 *(Supervisor, M1 Dl. 2)* | **Codes:** `FAKTEN_UNLESBAR` bestätigt; **L9 Löschen gestrichen**, die Aktion `LOESCHEN` entfällt aus Aktions- und Reaktionsmodell (E-8: kein Löschcode, auch kein Modell dafür) | **19 Codes** (§4.2); P15 entfällt und wird zur Regel „kein Modell kennt Löschen“ (Konsist); Konsist-Regel 4 ohne Ausnahme; Warden-Vektoren, die nur L9 treffen, begründet ausgeschlossen |
| E-23 *(Supervisor)* | **Kachel:** `KACHEL_NUR_IN_APP` gilt für **jede Lockerung** mit Herkunft `KACHEL` (Kiosk aus, Einzelschalter aus, Zusatz aus); Kacheln dürfen nur verschärfen, Lockern nur in der App mit frischer PIN | §2.6: `KACHEL` darf nicht abschwächen; Pfad-Eigenschaft PF4 |
| E-24 *(Supervisor)* | **Soll-Abgleich:** Anfrageart `ABGLEICH` = Verschärfungen je ID auf den bereits beurteilten Soll; die Prüfstelle prüft nur fail-closed-Regeln (`FAKTEN_UNLESBAR`, L2 Ausstiege, L3 kritische Pakete, L4 System-IME, L5 Netzweg), **keine** L1-Frische (Codes/Export/Wort) – die wurde beim Setzen des Solls erbracht; ein Abgleich kann nie lockern | `Anfrage.Abgleich` in `:kern`; Pfad-Eigenschaft PF3 |
| E-25 *(Supervisor)* | **Einfrieren:** kein dritter Einzelschalter; verdächtige Apps werden nicht separat eingefroren – Rechteentzug (Berechtigungs-Wächter) + Zero-Trust-Pausieren in Festung reichen | §5 #15 angepasst |
| E-26 *(Supervisor)* | **Funk-Auto-Aus** ist eine Automatik-Einstellung, keine Katalog-ID (wie in M1 Dl. 1 umgesetzt) | Katalog bleibt bei 48 IDs |
| E-27 *(Supervisor, M1 Dl. 3)* | **Übernahme** (`Herkunft.UEBERNAHME`) prüft wie `ABGLEICH` (nur fail-closed-Regeln, keine L1-Frische): Der rückgelesene Ist-Zustand des Warden-Geräts wird als Soll übernommen; danach ist die Einführung (PIN, Codes, Export) Pflicht, bis dahin keine Verschärfung über den Ist hinaus | `Auftrag.Uebernahme` (nur bei leerem Soll, einmalig), `Soll.einfuehrungOffen`; umgesetzt in `kern/aenderung` |
| E-28 *(Supervisor)* | **Fehlender Pfeffer:** Die PIN wird nicht gespeichert; kein Rückfall auf einen ungepfefferten Hash | bestätigt (M1 Dl. 2) |
| E-29 *(Supervisor)* | **Protokoll nicht schreibbar ⇒ keine Änderung** (auch kein Abgleich) | bestätigt (M1 Dl. 2); **M2:** vor der Verweigerung wird die Kürzung (verketteter Vermerk) versucht; **M6:** der Ausweg-Bewerter meldet „Protokoll nicht schreibbar“ als Zustand |
| E-30 *(Supervisor)* | **PinBremse nach Neustart** beginnt in voller gedeckelter Länge neu | bestätigt (M1 Dl. 2) |
| E-31 *(Supervisor)* | **Fremde Bedienungshilfe aktiv ⇒ Nachweis ist Einmal-Token:** Er gilt nur für genau die Anfrage (Auftrag und Umfang), die ihn ausgelöst hat; kein 30-s-Fenster | `sicherheit/FrischePin` bindet den Nachweis an den Auftrag, `aenderung` löst ihn nur dafür ein; Eigenschaft PF13 ergänzt |
| E-32 *(Supervisor, M2 Dl. 1)* | **Aktionsmenge** mit 10 Aktionen (`MELDEN`, `SPERREN`, `NEUSTART_BFU`, `RICHTLINIE_EIN`, `STUFE_ANHEBEN`, `WLAN_AUS`, `BT_AUS`, `KIOSK_EIN`, `PAKETE_PAUSIEREN`, `RECHTE_ENTZIEHEN`; kein Löschen) bestätigt; **kein Neustart** als Reaktion auf `ABGESICHERTER_START`/`UNERWARTETER_NEUSTART` bestätigt | §4.3 (Umsetzung M1 Dl. 3) gilt unverändert |
| E-33 *(Supervisor)* | **Kiosk als Reaktion** läuft im Modus STRENG; ohne bestätigten Notruf (L2C) wird er verweigert (fail-closed) | bestätigt; umgesetzt in `kern/reaktion` (M1 Dl. 3), Gerätewirkung M6 |
| E-34 *(Supervisor)* | **Flutschutz** 10 je Art und Stunde, **Entprellung** 60 s bestätigt; der Entprell- und Flutschutzstand wird **ab M2 persistent** gespeichert, damit ein Prozessneustart ihn nicht umgeht | Port `Ereignisstandspeicher` in `kern/ereignis`, Datei in `:daten` (mit Neustartzähler: ein neuer Boot beginnt leer) |
| E-35 *(Supervisor)* | **Kettenbefund `Unpruefbar`** (Protokollschlüssel rechnet nicht) = Ausfall-Meldung WARNUNG, **kein** `PROTOKOLL_BRUCH` | `:daten/DatenStart` liefert dafür einen Wächterbefund `AUSFALL`; `PROTOKOLL_BRUCH` nur bei `Bruch` |
| E-36 *(Supervisor, M2 Dl. 2)* | **E-3 „Schlüssel mit Nutzer-Authentifizierung“** gilt für den Biometrie-Schlüssel (M3, `vigil_biometrie_entsperren`), **nicht** für den PIN-Pfeffer. Der Pfeffer `vigil_pin_pfeffer` ist „nur entsperrt“, sofern eine sichere Displaysperre besteht (wie umgesetzt in M2 Dl. 1) | §2.7 unverändert; `:daten/schluessel` bleibt; Biometrie-Schlüssel mit Nutzer-Authentifizierung je Vorgang in M3 |
| E-37 *(Supervisor)* | **Kettenbefund `Abbruch`** (Schreiben unterbrochen, z. B. Stromausfall) = Wächterbefund **ZUSTAND**: eine Protokollzeile, **keine** Benachrichtigung, **keine** neue Ereignisart | wie `:daten/DatenStart` (M2 Dl. 1) umgesetzt; `PROTOKOLL_BRUCH` nur bei `Bruch` (E-35) |
| E-38 *(Supervisor)* | **Protokollschlüssel verloren bei nicht leerem Protokoll:** Ausweg „neuer Schlüssel“ erst in **M6**, nur mit frischer PIN **und** Bestätigungswort; die alte Kette wird als „unprüfbar archiviert“ behalten, die erste Zeile der neuen Kette trägt einen verketteten Vermerk darauf. Bis dahin bleibt es beim Ausfall „nicht prüfbar“ (E-35, E-28) | §8 M6 (Vermerk dort); kein Schlüsselwechsel vor M6 |
| E-39 *(Supervisor)* | **DataStore** wird nicht genutzt und aus dem Version Catalog entfernt (kein toter Ballast). Vigil speichert in eigenen atomaren Dateien mit `fsync` (Temp + `fsync` + `rename` + Verzeichnis-`fsync`), weil das `fsync`-Verhalten von DataStore 1.2.1 nicht belegt ist | §2.7 (Vermerk), §2.1 Tabelle; `gradle/libs.versions.toml` ohne `datastore` |
| E-40 *(Supervisor, M3 Dl. 1)* | Für **App-Logik-IDs** und `auto_time` (API 35) gilt der **Gerätemerker** (`:daten/Merkerliste`) als Ist; bestätigt | wie M2 Dl. 2 umgesetzt (`Massnahmentabelle`, Merker statt Systemwert) |
| E-41 *(Supervisor)* | `auto_time` „aus“ auf API 35 lässt die automatische Zeit **an** (nur der Merker fällt); bestätigt | §4.1 Experte `auto_time`; die Lockerung schaltet keine Systemzeit ab |
| E-42 *(Supervisor)* | **DHCP-Vertrag:** Rücklesen nach dem Rückruf von `querySendDhcpHostnameRestriction` höchstens 2 s, sonst `UNLESBAR`, Soll bleibt offen; bestätigt | wie M2 Dl. 2 umgesetzt, kein Merker als Ersatz |
| E-43 *(Supervisor)* | **Ab M3** werden Zeit- und Komplexitätsmaßnahmen gegen den **genauen Wert** zurückgelesen; die Werte kommen aus den Einstellungen (`Massnahmenwerte`) | Einstellungsseite + Rücklesen der Werte in M3 Dl. 2/3 |
| E-44 *(Supervisor)* | **M4:** `QUERY_ALL_PACKAGES` für App-Prüfung und Zero-Trust (der Device Owner muss jedes Paket sehen; keine Play-Verteilung); `<queries>` bleibt zusätzlich | Manifest `:app` in M4 |
| E-45 *(Supervisor)* | Keystore-Stufe **`SOFTWARE`** (kein TEE) = Zustand **WARNUNG** im Wächter „Schlüssel“ (M6, Ausweg-Bewerter); am Emulator erwartet, am Core-M6 muss TEE belegt werden. Der Debug-Befehl `schluessel` nennt beide Schlüssel (`vigil_protokoll_mac`, `vigil_pin_pfeffer`) | `schluessel` ab M3 Dl. 1 mit beiden (+ `vigil_biometrie`, falls vorhanden); Bewerter M6 |
| E-46 *(Supervisor)* | Einführungsschritt **„Export“ in M3** = einfacher SAF-Export der Protokolldatei (JSONL + Kopf als ZIP) und setzt `letzterExportWandMs`; der **signierte** Export mit Prüfung folgt in **M6** | `:daten/export` (M3 Dl. 1), `ExportPruefen` M6 |
| E-47 *(Supervisor, M3 Dl. 2)* | **Eintragstyp `SICHERHEIT`** bestätigt: PIN gesetzt/geändert, Codes erzeugt/verbraucht, Biometrie zugelassen/abgeschaltet/ungültig, Export, Einführung abgeschlossen – nie ein Geheimnis. **Keine** Ereignisart (keine Meldung, keine Reaktion) | wie M3 Dl. 1 umgesetzt (`kern/protokoll/Eintragstyp.SICHERHEIT`); Protokoll-Seite filtert danach |
| E-48 *(Supervisor)* | `debugging` und `factory_reset` **bleiben in Alltag**. Im Stufen-Schritt der Einführung **und** auf der Stufen-Seite gibt es den Schalter **„ADB-Sperre jetzt“** (Standard **an**). Aus ⇒ `debugging` wird im Auftrag abgewählt (`Richtlinienwahl.aus`, der Rest der Stufe gilt); die Startseite zeigt die Lage-Zeile „ADB-Sperre offen“ (Zustand, **keine** Ereignisart); die Stufen-Seite bietet „ADB-Sperre jetzt setzen“ (L1-Wort + PIN) | `:ui` (`ui.start` Stufen-Schritt, `ui.schutz` Stufen-Seite, Startseite); am Core-M6 bleibt der adb-Weg bis zum Gerätetest offen |
| E-49 *(Supervisor)* | **Biometrie** zulassen/abschalten ab M3 Dl. 2 in den **Einstellungen**, nur mit **frischer PIN** (eingegeben im selben Vorgang), nie mit Biometrie selbst | `ui.einstellungen`; `kern/sicherheit/Nachweisstelle.mitPin` |
| E-50 *(Supervisor)* | **Sichere Fenster** (`FLAG_SECURE`, `setHideOverlayWindows`, `setAccessibilityDataSensitive`) in **M3 Dl. 3 auf alle Seiten**, mit demselben Debug-Schalter wie in Dl. 1; dazu eine Konsist-Regel | M3 Dl. 3 (Konsist-Regel 9) |
| E-51 *(Supervisor, M3 Dl. 3)* | **„PIN vergessen“:** Eine neue PIN lässt sich mit **einem Wiederherstellungscode** setzen; der Code wird dabei verbraucht, Protokollzeile `SICHERHEIT`, danach Hinweis „noch n Codes“. Der Weg steht auf der PIN-Seite (Nachweis) und in „PIN ändern“. Code-Fehlversuche zählen in dieselbe PinBremse; die Bremse wird durch den Code-Weg **nicht** zurückgesetzt | `kern/sicherheit/Nachweisstelle.pinMitCode`, `ui.nachweis`/`ui.einstellungen` (M3 Dl. 3) |
| E-52 *(Supervisor)* | Ein **fremder Wert** am Gerät (nicht der eingestellte Maßnahmenwert) gilt als **„weicht ab“**; der Soll-Abgleich (M4) darf ihn in Richtung Soll überschreiben | bestätigt das genaue Rücklesen aus E-43; Abgleich-Takt M4 |
| E-53 *(Supervisor)* | **Emulator:** `factory_reset` darf über die Oberfläche angewendet werden (sperrt nur das Zurücksetzen in den Einstellungen; der Snapshot-`reset` bleibt möglich). Weiter verboten am Emulator: `debugging`, `safe_boot`, `usb_data_signaling`, `install_apps`/`uninstall_apps`/`apps_control`, `self_protection`, `wifi_state`, `private_dns_enforced`, `location_enforce`, `required_password_complexity` | `docs/STAND.md` Liste „Nie am Emulator setzen“ gekürzt (M3 Dl. 3) |
| E-54 *(Supervisor)* | **FRP-Konten:** Die Einstellung „FRP-Konten“ kommt in **M7** (Auswahl aus den vorhandenen Google-Konten des Geräts bzw. manuelle Konto-ID; Mechanik [Wissen], am Emulator ohne Play nicht prüfbar). Bis dahin meldet `frp_policy` „nicht unterstützt“ und die Stufe lässt sie aus (wie heute) | §8 M7; keine Änderung an Katalog oder Stufen vor M7 |
| E-55 *(Supervisor, M4 Dl. 1)* | **Neustart-Kachel:** Nachweis mit frischer **PIN oder Class-3-Biometrie**; **kein** Wiederherstellungscode (ein Code ist für den Rückweg da, nicht für einen Neustart) | `ui.nachweis` Entschärfen-Seite (Neustart): Biometrie-Weg neben dem PIN-Dialog; M3-Stand „nur PIN“ wird ergänzt |
| E-56 *(Supervisor)* | **„PIN vergessen“ mit Code:** Erfolg (Code verbraucht, neue PIN gespeichert) **setzt die PinBremse zurück**; Code-Fehlversuche zählen weiter in dieselbe Bremse. **Reihenfolge** (M3-Befund 7): der Code wird **zuerst** geprüft (falsch ⇒ Fehlversuch, sofort gemeldet), erst danach die neue PIN zweimal | ersetzt in E-51 den Satz „die Bremse wird durch den Code-Weg nicht zurückgesetzt“; `kern/sicherheit/Nachweisstelle` (Vorprüfung + Einlösen), `ui.einstellungen` |
| E-57 *(Supervisor)* | **Gescheiterte Kachel-Verschärfung** (z. B. Selbsttest nicht bestanden, Prüfstelle verweigert, Rücklesen weicht ab): der Melder meldet **WARNUNG** (Kanal `warnungen`), zusätzlich eine Protokollzeile | `:app/Kacheldienst` → Ausfall-Befund über die Pipeline (keine neue Ereignisart) |
| E-58 *(Supervisor)* | M3-Befund 10 (Wald-Akzent an Abschnittsköpfen) ist **kein Mangel** – §3.2 erlaubt den Akzent an Abschnittsköpfen. M3-Befund 12 (Dialog „Codes neu erzeugen“ mit „PIN vergessen“-Link, ohne Code-Umschalter) ist **gewollt**: Codes neu erzeugen darf keinen Code verbrauchen | keine Änderung |
| E-59 *(Supervisor)* | **Benachrichtigungskanäle genau drei:** `gefahr` (hohe Wichtigkeit, Ton, Sperrbildschirm nur Titel), `warnungen` (Standard), `bericht` (niedrig; Wochenbericht, Export-Erinnerung). **HINWEIS erzeugt nie eine Benachrichtigung** (nur Protokoll/Wochenbericht). Inhalte privat (`VISIBILITY_PRIVATE`, öffentliche Fassung ohne Paketnamen und Details). Kein Vordergrunddienst (E-4) – keine vierte Rubrik | `:laufzeit/melder` (`Kanaele`, `Melder`), Konsist §6.4 Regel 3 (Pfad `laufzeit/melder/Kanaele.kt`) |
| E-60 *(Supervisor, M4 Dl. 2)* | **Hinweise ohne Reaktion nur zählen:** Ereignisse der Stufe HINWEIS, deren eingestellte Reaktion nur `MELDEN` ist (`BILDSCHIRM_AUS`, `ENTSPERRT`, `GESTARTET` u. ä.), werden **nur gezählt** (Ereignisstand → Wochenbericht), **nicht protokolliert** und lösen keine Reaktionszeile aus; sie bleiben Ereignisarten (die Automaten in M5 brauchen sie) | Pipeline-Regel in `kern/ereignis/Ereignisse` (Zähler im persistenten Ereignisstand, überlebt einen Neustart), Eigenschaft PE-Z |
| E-61 *(Supervisor)* | **Kettenbruch genau einmal:** `DatenStart` (Prozessstart) setzt dieselbe Bruch-Merkmal-Marke wie der 6-h-Lauf (`Kettenwaechter`); ein Bruch wird je Bruch genau einmal gemeldet, gleich wer ihn zuerst sieht | Merkmal in `kern/waechter/Kettenmerkmal`, Prozessstart in `:app/Dienste.startroutine` |
| E-62 *(Supervisor)* | **Soll-Abgleich:** liest alle unterstützten IDs inkl. `dhcp_hostname` (Rücklesen ≤ 2 s, E-42) und meldet „am Gerät an, nicht im Soll“ (zu viel gesetzt) **nur als Zustand** – bestätigt | wie M4 Dl. 1 umgesetzt (`kern/waechter/SollAbgleich`, `laufzeit/takt/Abgleichlauf`) |
| E-63 *(Supervisor, M4 Dl. 3)* | **E-60 eingeschränkt:** nur die Zustandswechsel/Automatensignale `BILDSCHIRM_AUS`, `ENTSPERRT`, `GESTARTET` (HINWEIS, Reaktion nur `MELDEN`) werden **nur gezählt**. Alle HINWEIS-Ereignisse der **Wächter** (`ADB_AN` vor der Einführung, ADB-Shell-/Fremdverwaltungs-Hinweise aus dem Sicherheitsprotokoll, `UHR_VERSTELLT`, `KENNUNG_GEAENDERT`, `DATENTRAEGER_*`, `FEHLVERSUCH`, `UNERWARTETER_NEUSTART`) werden **protokolliert** (Spuren), unterliegen dem Flutschutz, erzeugen aber **keine Benachrichtigung** (E-59). Der Wochenbericht nennt zusätzlich die Zählerstände | `kern/ereignis/Zaehlregel` (Art ∈ Zustandswechsel), Eigenschaft PE-Z angepasst; `Wochenbericht.gezaehlt` |
| E-64 *(Supervisor)* | **AppOps-Beobachter** (`startWatchingMode`, #5): ob Android fremde Änderungen ohne `WATCH_APPOPS` live meldet, klärt der Emulatortest M4 Dl. 2; **verbindlich** ist die Nachholung über Paket-Signale, Dienststart und 6-h-Lauf | Vermerk §5.1 #5; keine Code-Änderung |
| E-65 *(Supervisor)* | **Restriktion → Katalog-ID** in `:app/Dienste` jetzt ergänzen (aus der `Massnahmentabelle` abgeleitet), damit die Restriktionslage bei einer Systemrücknahme (Sicherheitsprotokoll B-A) lesbar bleibt: nicht im Katalog bzw. nicht im Soll ⇒ „nicht im Soll“, im Soll und gesetzt ⇒ „gesetzt“, im Soll und nicht gesetzt ⇒ „fehlt“, unlesbar ⇒ Warnung | `Massnahmentabelle.idFuerRestriktion`, `Sicherheitslogquellen.lage` |
| E-66 *(Supervisor, M4 Dl. 4)* | **Zero-Trust bleibt „nie rückwirkend“:** die Grundlinie gilt ab dem Einschalten von `app_allowlist_suspension`; der Nachhol-Abgleich (Dienststart, 6 h) erfasst nur Dritt-Apps, die seit der Grundlinie neu und unbekannt sind | wie M4 Dl. 3 umgesetzt (`kern/waechter/Appwaechter`); keine Änderung |
| E-67 *(Supervisor)* | Vigil gewährt sich als Device Owner **`BLUETOOTH_CONNECT`** selbst (wie `POST_NOTIFICATIONS`), damit der Kennungen-Wächter (#17) Bluetooth-Name und -Sichtbarkeit lesen kann; **nicht** `BLUETOOTH_SCAN` | Manifest `:app`, `:geraet/Selbstgewaehrung`; Konsist „Sensorrechte nie GRANTED“ um `BLUETOOTH_CONNECT` als zweites Selbstrecht ergänzt |
| E-68 *(Supervisor)* | Die Reaktionszeile **„MELDEN übersprungen (Hinweis)“ entfällt**: ein HINWEIS, dessen Reaktion nur `MELDEN` ist, schreibt keine Reaktionszeile (das Ereignis selbst steht im Protokoll, E-63) | `kern/ereignis`/`kern/reaktion` (M4 Dl. 4) |
| E-69 *(Supervisor)* | **`:testapk`** ist das **11. Modul** (reine Testhilfe: Installations-Probe, hängt von nichts ab, nie Teil der Vigil-APK) | §2.1 Vermerk; `pruefeModulgraph` kennt es seit M4 Dl. 3 |
| E-70 *(Supervisor)* | **Gesamtlauf nach Einführung und Stufenwechsel:** Nach dem Abschluss der Einführung und nach jedem Stufenwechsel läuft sofort ein Wächter-Gesamtlauf (M4-Dl.-2-Befund 3), damit z. B. `ADB_AN` nicht bis zu 6 h ungemeldet bleibt | `:app/Bedienung` stößt nach Erfolg `Waechterbereich.alle()` auf dem Strang an (M4 Dl. 4) |
| E-71 *(Supervisor, M5 Dl. 1)* | **Systemrücknahme-Detail** (M4-D3-Befund 3): Das Detail einer zurückgenommenen Restriktion nennt die **Katalog-ID und ihren Klartextnamen**; der Android-Schlüssel steht nur noch im Detail darunter. Ohne Katalog-ID: „keine Vigil-Richtlinie“ | `kern/waechter/Sicherheitsprotokoll` (Port `RestriktionLage` um die Katalog-ID ergänzt), `:app/Dienste.restriktionslage` |
| E-72 *(Supervisor)* | **Einmal-Schlüssel des Sicherheitsprotokoll-Wächters** (M4-D3-Befund 5) wird erst **nach** nicht-entprellter Verarbeitung verbraucht: ein entprelltes Ereignis lässt den Schlüssel frei, der nächste Lauf meldet es | `kern/waechter/Sicherheitslogwaechter` (Rückgabe der Pipeline über `Waechterumgebung.durch`) |
| E-73 *(Supervisor)* | **„Rechte entziehen“ bei verdächtigen Apps** (M4-D3-Befund 1) nagelt auch **nie erteilte** gefährliche Rechte als DENIED (`POLICY_FIXED`) fest, damit die App sie nicht später beantragen kann; bei **vertrauten** Apps geschieht nichts | `:geraet/Pakete.rechte` (alle angeforderten gefährlichen, noch nicht verweigerten), Berechtigungs-Wächter #15 nach „noch nicht festgenagelt“, `kern/aenderung/Paketpfad` verweigert den Entzug an vertrauten Apps |
| E-74 *(Supervisor)* | **Kennungen „nicht gesetzt“** (M4-D3-Befund 10): ein am Gerät nicht gesetzter Wert (`null` aus den Einstellungen bzw. vom Bluetooth-Adapter) zählt als Grundwert **„leer“**; „nicht lesbar“ nur bei Ausnahme oder fehlendem Recht | `:waechter/KennungenLeser` |
| E-75 *(Supervisor)* | **DHCP-Nachlesen** (M4-D2-Befund 6): Boot-Frist **10 min** bestätigt; am Core-M6 zu prüfen | Vermerk für M9 (Gerätekarten); keine Code-Änderung |
| E-76 *(Supervisor, M5 Dl. 2)* | **Laufzeitwirkungen der Automaten** (Diebstahl-/USB-Sperre, später Netzweg/Kiosk-Restriktionen) laufen als `Auftrag.Laufzeit` durch den **einen Änderungspfad**: Soll unverändert, Besitzliste vor der Wirkung, Lockern nur Eigenes | §2.4 Schablone 2 und §6.4 Regel 2 angepasst (keine zweite Aufrufstelle von `Geraet.setzen`); umgesetzt seit M5 Dl. 1 (`kern/aenderung/Laufzeitpfad`) |
| E-77 *(Supervisor)* | **Erfolgreiche Laufzeitwirkungen** schreiben **keine** Protokollzeile (nur Ablehnungen und Fehler, Warden-Lehre: Display-aus/Entsperren verdrängten sonst das Protokoll); sie werden **gezählt** und im Wochenbericht genannt | `kern/aenderung/Laufzeitpfad` (Dl. 1), Zähler für den Wochenbericht (M6) |
| E-78 *(Supervisor)* | **Hardware-USB-Sperre** (`usbHardware`, `usb_data_signaling` zur Laufzeit): Bestätigung mit **Wort + PIN beim Einschalten der Option** (Seite Automatik, M5 Dl. 4); zur Laufzeit prüft die Prüfstelle nur fail-closed (unlesbare Fakten ⇒ keine Wirkung) | Seite Automatik und `Laufzeitpfad` zusammen in M5 Dl. 4 (die Option hat bis dahin keinen Weg in `src/main`; bis dahin gilt die Rückfrage zur Laufzeit weiter als Verweigerung) |
| E-79 *(Supervisor)* | **Täglicher Neustart:** steht ihm „nicht gesperrt“, ein Anruf oder BFU entgegen, wird er wie Warden um **15 min verschoben**, höchstens **8** Versuche, dann nächster Tag | `kern/automatik/TaeglicherNeustart` (M5 Dl. 2) |
| E-80 *(Supervisor)* | M4-Gesamttest Befund 4: **„Vertrauen entziehen“ ist eine Verschärfung** und braucht keine PIN – Knopftext ohne „(mit PIN)“; „Vertrauen geben“ behält die PIN | `ui/schutz` App-Detail (M5 Dl. 2) |
| E-81 *(Supervisor, M5 Dl. 3)* | **Notfall-PIN still:** Die erlaubten Reaktionen auf `NOTFALL_PIN` sind **nur** `MELDEN` (stumm), `SPERREN`, `NEUSTART_BFU` – der Angreifer darf nichts sehen (kein WLAN/BT aus, keine Richtlinie, keine Stufe). Die Regel „Grundmenge für jede Art“ bekommt dafür eine **ausdrückliche Ausnahmeliste** (nur `NOTFALL_PIN`) | `kern/reaktion/Reaktionstabelle` (`AUSNAHMEN_GRUNDMENGE`), Eigenschaft PE-Z (Grundmenge außer Ausnahmeliste) und PR-1 |
| E-82 *(Supervisor)* | **Fehlversuche nach gescheitertem Neustart:** Scheitert der Reaktionsneustart (Anruf, 10-min-Schutz), löst **jeder weitere Fehlversuch über der Schwelle erneut aus** (wie Warden `LoginWatchdog`), bis eine Entsperrung gelingt; der Schleifenschutz (1×/10 min, nie bei Anruf, nur AFU) bleibt | `kern/waechter/Fremdhand` (`Fehlversuchsregel`); PF-S1 neu: „SCHWELLE bei jedem Fehlversuch ≥ Schwelle, bis Erfolg“ (ersetzt „genau ein SCHWELLE-Ereignis je Folge“) |
| E-83 *(Supervisor)* | **Notfall-PIN-Sperre persistent:** „Jede Eingabe falsch bis zum Neustart“ nach der Notfall-PIN überlebt einen Prozessneustart – gespeichert als `BOOT_COUNT` des Auslösens (`:daten`, `sicherheit/notfall.json`); ein neuer Boot hebt sie auf. Unlesbare Marke ⇒ nur der Stand im Speicher (nie Dauersperre) | `kern/sicherheit/Nachweisstelle` (Port `Notfallmarke`), `:daten/NotfallSpeicher` |
| E-84 *(Supervisor)* | **Wächter-Ausfall provozieren** (M4-Gesamttest Befund 1) nur im Debug-Build: `ausfall_test --es id <WAECHTER>` ⇒ Ausfall-Meldung WARNUNG (Kanal `warnungen`) mit Deep-Link `Waechter/{id}`; nie in `src/main` | `app/src/debug` (`WaechterDebugReceiver`), Testkarte im Emulatortest M5 Dl. 3 |
| E-85 *(Supervisor, M5 Dl. 4)* | **Fünfter Alarm `OFFLINE_PRUEFUNG`** (ELAPSED, Code 4207): nur geplant, solange offline **und** Offline-Schwellen eingestellt sind; Zeitpunkt = nächste noch nicht gemeldete Schwelle; Selbstheilung (#50) wie die anderen Alarme; kein Minutentakt | §2.8 „5 Alarme“; `kern/automatik` (`Alarmart.OFFLINE_PRUEFUNG`, `Offline`, `Terminheilung`), `laufzeit/alarm`, Konsist „genau 5 Alarme“ |
| E-86 *(Supervisor)* | Die fehlenden Katalog-IDs `sim_killswitch`, `offline_watch`, `radio_auto_off` bleiben **dauerhaft Automatik-Einstellwerte**, keine Katalog-IDs (wie E-26) | Inventur §5.2 vermerkt; Katalog bleibt bei 48 IDs; Seite `Automatik` (M5 Dl. 4) |
| E-87 *(Supervisor, M6 Dl. 1)* | **`failed_attempts_guard` bindet die Reaktion:** Die Katalog-ID schaltet die **Reaktion** des Fehlversuchs-Schutzes (#32, Neustart ab der Schwelle); Zählen und Protokollieren der Fehlversuche (`FEHLVERSUCH`, Zähler) laufen **immer**. Ohne die ID im Soll wird `FEHLVERSUCHE_SCHWELLE` weiter erzeugt und protokolliert, die Reaktion `NEUSTART_BFU` aber mit Zeile „übersprungen“ ausgelassen (Lehre „keine Regel ohne Aufrufpfad“). Die Seite `Automatik` bekommt den Schalter (Katalog-Schalter: an ohne PIN, aus mit PIN) | `kern/reaktion` (Neustart-Bedingung je Art), Seite `Automatik`; STAND Offen 11 erledigt |
| E-88 *(Supervisor, M6 Dl. 1)* | **Simulator „Neustart unterdrücken“** (nur `src/debug`): Schalter auf der Simulator-Seite, Standard **an**; dann schreibt eine Reaktion `NEUSTART_BFU` aus dem Simulator nur die Protokollzeile „Neustart unterdrückt (Debug)“ statt neu zu starten. Testanleitungen angepasst (Reaktionen vorher nicht mehr auf Melden stellen) | `app/src/debug` (Simulator), Anleitung Emulatortest |
| E-89 *(Supervisor, M6 Dl. 2)* | **Kiosk-Ausstieg ohne Biometrie**, nur PIN oder Wiederherstellungscode – durchgesetzt **im Pfad**, nicht nur in der Oberfläche: `PinNachweis` trägt seine Quelle (`Nachweisquelle` PIN/CODE/BIOMETRIE, gesetzt von der `Nachweisstelle` über `FrischePin.bestaetigt(quelle)`); `Auftrag.Kiosk(aus)` mit einem Nachweis der Quelle BIOMETRIE ⇒ `VERWEIGERT` mit dem Grund „Nachweisquelle nicht zulässig“ (**kein** neuer Prüfcode – Grund ohne Code wie bei der REAKTION-Lockerung); der Nachweis wird dabei nicht verbraucht | `kern/aenderung/Kioskpfad`, `kern/sicherheit/FrischePin`, `kern/modell/PinNachweis`; Eigenschaft PK-1 um die Nachweisquelle erweitert |
| E-90 *(Supervisor)* | **Sperrbildschirm im Kiosk:** `LOCK_TASK_FEATURE_KEYGUARD` bleibt in **jeder** Kiosk-Strenge gesetzt (Notruf-Invariante: ohne ihn schaltet Lock Task die Displaysperre samt Notruf-Taste ab) – bestätigt wie in M6 Dl. 1 umgesetzt | `:geraet/LockTask` (Merkmale je Strenge), Test „jede Strenge enthält KEYGUARD“ |
| E-91 *(Supervisor)* | **Ausnahme zu E-29:** Der **Kiosk-Ausstieg** (`Auftrag.Kiosk(aus)` mit gültigem Nachweis) wirkt auch bei nicht schreibbarem Protokoll (Aussperrschutz); das Ergebnis meldet den Teilabbruch („Protokoll“). Es ist die **einzige** Ausnahme: jeder andere Auftrag bleibt bei nicht schreibbarem Protokoll ohne Wirkung *(Änderung durch E-94: zweite Ausnahme Laufzeitwirkungen)* | `kern/aenderung/Kioskpfad` (seit Dl. 1), Test und Konsist-Regel „einzige Ausnahme zu E-29“ (ab E-94 „genau zwei“) |
| E-92 *(Supervisor)* | **`safe_boot` als Kiosk-Laufzeitrestriktion am Emulator zulässig:** Sie gilt nur während des Kiosks (Besitzer `kiosk`) und wird beim Beenden zurückgenommen; hängt der Kiosk, ist der Rückfall `tools/emulator.sh reset`. Als **Soll-ID** bleibt `safe_boot` am Emulator verboten (E-53) | `docs/STAND.md` Liste „Nie am Emulator setzen“ mit Vermerk; keine Code-Änderung |
| E-93 *(Supervisor, M6 Dl. 3)* | **Export-Signatur = HMAC-SHA256 mit dem Protokollschlüssel** `vigil_protokoll_mac` über `"vigil-export/1\nmanifest\n" + manifest.json` (so in M6 Dl. 2 umgesetzt). Der ECDSA-Schlüssel `vigil_export_signatur` und die Fingerabdruck-Anzeige **entfallen** (§2.7, §4.6 gestrichen); die Signatur beweist die Unverändertheit gegenüber **diesem** Gerät (V1, E-7) | §2.7, §4.6 (gestrichen/ersetzt); `kern/protokoll/Exportformat`, `:daten/export/Exporteur` (unverändert) |
| E-94 *(Supervisor, M6 Dl. 3)* | **Zweite Ausnahme zu E-29:** Laufzeitwirkungen der Automaten (`Auftrag.Laufzeit`, Soll unverändert, nur die eigene Besitzliste) laufen **auch bei nicht schreibbarem Protokoll** – Verschärfen **und** Zurücknehmen –, weil sonst z. B. die WLAN-Konfiguration nach dem Entsperren gesperrt bliebe. Die Fehlerzeile wird versucht (scheitert still). Neben E-91 (Kiosk-Ausstieg) gibt es **genau zwei** Ausnahmen | `kern/aenderung/Laufzeitpfad`; Konsist „genau zwei Ausnahmen zu E-29“; Eigenschaft „Laufzeitwirkung bei Protokollfehler: Besitzliste konsistent, Soll unverändert“ |
| E-95 *(Supervisor, M6 Dl. 3)* | **Füllstand der Export-Erinnerung** zählt **seit dem letzten Export** (Kopf-Laufnummer − letzte exportierte Laufnummer), so in M6 Dl. 2 umgesetzt – bestätigt | `kern/bericht/Exporterinnerung` (unverändert) |
| E-96 *(Supervisor, M7 Dl. 1)* | **L2 zählt Biometrie nur mit Vigils eigenem Biometrie-Nachweis-Schlüssel:** Die Prüfstelle L2 (Ausstiege) zählt Biometrie Klasse 3 als Ausstieg **nur**, wenn Vigils Biometrie-Schlüssel existiert und gültig ist – die System-Biometrie allein genügt nicht (gleiche Zählung wie der Ausweg-Bewerter #67, Offen 16). Warden-L2-Vektoren: Fakt-Abbildung angepasst (System-Biometrie ⇒ Vigil-Schlüssel vorhanden), Ausschlüsse nur mit Begründung | `kern/modell/Fakten` (Biometrie-Fakt aus dem Schlüssel), `kern/pruefstelle` L2, `:app` Faktensammlung, Vektor-Adapter (M7 Dl. 1) |
| E-97 *(Supervisor, M7 Dl. 1)* | **Beobachtungsmuster der Startseite** (Änderungszähler des Protokolls + entprelltes Neulesen, solange die Seite im Vordergrund ist; M6-D2-Befund 2) gilt auch für die Seiten **Wächter, Export, Meldungen und Protokoll** | `:ui` ViewModels (M7 Dl. 1) |
| E-98 *(Supervisor, M7 Dl. 1)* | **Erwarteter Release-Fingerabdruck** steht in `tools/release-fingerprint.txt` (eine Zeile SHA-256 des Signaturzertifikats, **vom Nutzer** nach E-9 eingetragen; die Datei liegt mit Platzhalterkommentar im Repo) und gelangt zur Bauzeit nach `BuildConfig.RELEASE_FINGERPRINT`. Leer ⇒ `assembleRelease` bricht mit Fehler ab; der Debug-Build zeigt den Zustand „kein Release-Fingerabdruck hinterlegt“. Die Signatur-Selbstprüfung (#59) vergleicht im Release den eigenen Signatur-Hash damit; Abweichung ⇒ GEFAHR-Mitteilung + Lage „Fremde Signatur“ (**keine** neue Ereignisart) | §7, `:app` Gradle + Start-Ablauf `Integritaet` (M7 Dl. 1); Agenten erzeugen und lesen keinen Schlüssel (E-9) |
| E-99 *(Supervisor, M7 Dl. 1, M6-Gesamttest Befund 3)* | **Roter Ausweg-Zustand färbt die Startseite:** Ist der Ausweg-Bewerter (#67) rot (< 2 prüfbare Auswege oder ein E-29/E-38/E-45-Mangel), wechselt der Kopf der Startseite auf **„Achtung – Auswege prüfen.“** (Warnform, kein Wald-Akzent) – nach Bruch, Ausfall, Schlüssel fehlt und offener Einführung, vor Abweichungen. Am Emulator wegen SOFTWARE-Keystore (E-45) dauerhaft – gewollt; am Core-M6 mit TEE nicht | `ui/start/StartViewModel.aussage`, `Lage.auswegRot` (erst nach der Einführung) |
| E-100 *(Supervisor, M7 Dl. 2)* | **Keine automatische Aufhebung einer Installationssperre vor dem Selbstupdate:** Steht `DISALLOW_INSTALL_APPS` (Installationssperre) im Soll, hebt Vigil sie für ein Selbstupdate **nicht** selbst auf; die Regel „keine Installationssperre“ bleibt VERLETZT, bis der Nutzer die Sperre über den Änderungspfad (PIN) zurücknimmt, und L7 erklärt das (offene Session ⇒ neue Sperre verweigert) | `kern/update/Updateregeln` (unverändert), Seite Update (Hinweistext) |
| E-101 *(Supervisor, M7 Dl. 2)* | **Update-Probe = aktueller `versionCode` + 1** automatisch (kein eigener Wert): Mit 0.8.0 (vc 8) trägt die Probe vc 9 und `versionName` `0.8.0-probe` | `app/build.gradle.kts` (`onVariants` für `updateProbe`) |
| E-102 *(Supervisor, M7 Dl. 2)* | **Parallelarbeit im geteilten Arbeitsbaum:** Testagenten committen nur ihre eine Berichtsdatei mit `git commit -o <Datei>`; Implementierungsagenten stagen (`git add` gezielter Dateien) **nur unmittelbar vor dem Commit**, nie `git add -A`/`git stash`; `git pull --rebase` nur bei sauberem `git status` (Zwischenfall M7 Dl. 1: geteilter Index) | `docs/STAND.md` Abschnitt „Arbeitsregeln“ |
| E-104 *(Nutzer, 08.10.2026, M7 Dl. 2)* | **Kein CI auf GitHub:** das Repo ist privat, es gibt keine GitHub-Actions-Pipeline. `.github/workflows/ci.yml` entfällt; Ersatz ist die lokale Prüfung `tools/pruefen.sh` (Wrapper-Prüfsumme + bisherige CI-Kette inkl. `assembleR8test pruefeR8test`, unter `flock`, `--no-daemon`, JDK 25) vor jedem Commit und Release; `tools/release.sh` ruft sie als Vorbedingung | §6.4, README, `docs/STAND.md` Arbeitsregeln, `tools/pruefen.sh`, `tools/release.sh` |
| E-112 *(Nutzer, 21.10.2026)* | **Sensorrechte zurückgeben, nie erteilen:** Plan §4.1 verbietet nur `GRANTED`. Ein von Vigil verweigertes Recht (`DENIED`, `POLICY_FIXED`) ist in den Android-Einstellungen gesperrt – ohne Rückgabe käme der Nutzer nie wieder an Kamera, Mikrofon oder Standort einer App, die der Berechtigungs-Wächter #15 entzogen hat. Zurückgeben (`DEFAULT`, Lockerung mit frischer PIN, nur Oberfläche) gilt deshalb auch für Sensorrechte; erteilt wird weiterhin nie, der Nutzer erteilt selbst in Android. Zurückgegebene Rechte merkt `Appstand.zurueckgegeben` (an den Signaturdigest gebunden wie Vertrauen und Freigabe); #15 entzieht sie nicht erneut, ein Entzug desselben Rechts (Oberfläche oder Reaktion) hebt den Eintrag auf | `kern/waechter/Appregister`, `kern/waechter/Appwaechter` (`Berechtigungen.erledigt`), `kern/waechter/Appbindung`, `kern/aenderung/Paketpfad`, `daten/AppSpeicher`, `ui/schutz/AppsSeite` (Knopf „App-Einstellungen öffnen“) |
| E-113 *(Nutzer, 26.10.2026)* | **WLAN-Standortrecht optional (Nutzerentscheidung 26.10.2026):** Der WLAN-Wächter darf `ACCESS_FINE_LOCATION` mit `ACCESS_COARSE_LOCATION` anfragen – **nur** wenn der Nutzer „Netznamen prüfen“ auf der WLAN-Seite selbst einschaltet, nach einem erklärenden Dialog (Nutzen, Kosten) im Android-Dialog von ihm bestätigt; ohne das Recht arbeitet alles wie bisher. Vigil erteilt es sich **nie** (§4.1, E-112: kein `setPermissionGrantState`, keine Auto-Grant-Richtlinie), schaltet die Standortfunktion **nie** ein (E-6), liest keinen Standort; **kein** `ACCESS_BACKGROUND_LOCATION` (ohne ihn gibt Android Namen nur im Vordergrund heraus – eine Erweiterung bräuchte eine neue Entscheidung), kein `NEARBY_WIFI_DEVICES`. Einschalten ohne PIN (Verschärfung), Ausschalten mit frischer PIN (vergisst die Prüfwerte); Netznamen nur als Prüfwert gespeichert, live nur auf der WLAN-Seite angezeigt | 1.1.11; `waechter/WlanLeser` + Manifest `:waechter`, `laufzeit/anker/Wlanwache` (`FLAG_INCLUDE_LOCATION_INFO`), `kern/waechter/Wlanort`/`WlanBewerter`, `app/Wlanortdienst`, `ui/waechter/Wlananzeige`; Konsist `WlanStandortRegelnTest` (Sensorrecht im Manifest nur FINE+COARSE in `:waechter`); `docs/changelog-teile/1.1.11-wlan-standort.md`, `PRIVACY.md`. *Erweitert durch E-114 (27.10.2026): `ACCESS_BACKGROUND_LOCATION` als zweite Stufe auf Wunsch.* |
| E-114 *(Nutzer, 27.10.2026)* | **WLAN-Standortrecht auch im Hintergrund (Nutzerentscheidung 27.10.2026, wörtlich „Standortrecht im Hintergrund genehmigt“; erweitert E-113):** Der WLAN-Wächter darf zusätzlich `ACCESS_BACKGROUND_LOCATION` nutzen, damit „Netznamen prüfen“ auch wirkt, wenn keine Vigil-Seite sichtbar ist (untergeschobenes offenes WLAN mit dem Namen eines gesicherten Netzes, `getConfiguredNetworks`, Namensbewertung beim Verbinden). **Opt-in in zwei Stufen:** „Auch im Hintergrund prüfen“ ist eine eigene Wahl auf der WLAN-Seite, nur mit „Netznamen prüfen“ an und genauem Recht; erst ein erklärender Dialog (Nutzen, Kosten: Android erinnert regelmäßig – seit 1.1.15 ehrlich „kann erinnern, ob und wie oft entscheidet Android“, AC-A1 –, Datenschutz-Übersicht), dann führt Android selbst weiter (Recht allein angefragt ⇒ ab API 30 Einstellungsseite „Immer zulassen“); ohne das Recht wie 1.1.13. Vigil erteilt sich nie etwas (kein `setPermissionGrantState`, keine Auto-Grant-Richtlinie, `Selbstgewaehrung` unverändert, kein `POLICY_FIXED`), schaltet die Standortfunktion nie ein (E-6), liest keinen Standort (kein `LocationManager`-Abruf, keine Fused-API), kein Abfragen, kein `startScan`, kein `NEARBY_WIFI_DEVICES`, kein Vordergrunddienst (nicht nötig: App-Op „erlaubt“). Einschalten ohne PIN, Ausschalten mit frischer PIN (danach Namen nur im Vordergrund, auch bei noch erteiltem Recht – Vigils eigene Schranke; zurücknehmen nur in Android, kein `revokeSelfPermissionOnKill`); „Netznamen prüfen“ aus schaltet die Stufe mit aus. Entzug von außen: still „nur Vordergrund“, höchstens eine Zustandszeile je 24 h, kein Alarm. Daten wie bisher (nur Prüfwerte, nie Namen in Mitteilung/Protokoll/Log); Kiosk: „erst Kiosk beenden“ | 1.1.14; Manifest `:waechter` `+ ACCESS_BACKGROUND_LOCATION`, `kern/waechter/Wlanort` (`Wlanhintergrund`), `WlanBewerter`, `waechter/WlanLeser`, `laufzeit/anker/Wlanwache` (Namens-Schranke, Empfänger `CONFIGURED_NETWORKS_CHANGE`), `laufzeit/Vordergrund`, `app/Wlanortdienst`, `ui/waechter/Wlananzeige`; Konsist `WlanStandortRegelnTest` (Sensorrechte nur FINE+COARSE+BACKGROUND in `:waechter`, BACKGROUND nie selbst gewährt, kein Standort-Vordergrunddienst); `docs/changelog-teile/1.1.14-wlan-hintergrund.md`, `PRIVACY.md` |

**Arbeitsmodus (Nutzer):** Nach M0 laufen Umsetzung (Opus) und Emulatortest (Sonnet) abwechselnd bis M7 ohne
Rückfragen; Rückfragen nur für E-9 (Schlüssel) und E-20 (`locksettings`).

---

## Anhang: Gegenlesen

- Keine Seriennummern, MACs, PINs, Bestätigungswörter oder Schlüsselpfade mit Inhalt; Testgerät nur als „Core-M6“.
- V1 §1.3/§4.6 · V2 §2.1–2.3 · V3 §3.3–3.4 · V4 §3.1–3.3 · V5 §5 (67 inventarisiert, 64 übernommen, 2 mit Kotlin-Rest,
  1 ersetzt; Löschen hinter Schalter + E-8) · V6 §2.4, §2.6, §6.4 · V7 §4.2, §6.1.
- Unbelegtes ist mit [Wissen]/[Einschätzung] markiert; alles Übrige verweist auf Warden-Dateien oder Berichte.
