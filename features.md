# Features, Richtliniensuche, Kioskmodus, Pro-App-Menü

**Stand:** 13.10.2026 · Vigil 0.9.7 + Umsetzung aus `bericht.md` Abschnitt 12 · **Art:** Analyse und Konzept, **kein Code geändert**
**Teilberichte** (vollständig, mit Dateien/Zeilen): `docs/analyse-2026-10-13/`
`analyse-features.md` · `analyse-kiosk.md` · `analyse-suche.md` · `analyse-appmenue.md` · `recherche-appmenue.md`

**Belastbarkeit:** Aussagen über Vigil-Code stammen aus Code-Lektüre (Agents, nicht alle von mir nachgeprüft). Plattformverhalten ist
nicht am Gerät belegt. Aufwandsangaben sind grobe Schätzungen.

---

## 1. Was Vigil heute kann (Kurzinventar)

| Bereich | Bestand (aus dem Code gezählt) |
|---|---|
| Richtlinien | 53 Katalog-IDs: Alltag 16, Festung +8, Einzelschalter 2, Unterwegs 7, Experte 20 (Grenze E-10 erreicht) |
| Wächter/Automaten | 40 Wächter-Einträge, davon 10 Automaten („40+ Automaten“ in der Doku meint Wächter inkl. Automaten); 30 Ereignisarten, 10 Reaktions-Aktionen |
| Bedienung | 3 Kacheln, Kiosk (Soft/Standard/Streng), Anzeige-Texte (Organisationsname, Sperrbildschirm), Apps-Seite |
| Betrieb | signierter Export/Import, Wiederherstellungscodes, Selbstupdate, Protokoll mit Hash-Kette, Wochenbericht |

**Halb fertig oder lückenhaft** (aus `analyse-features.md`): Bootzustand nur als Info ohne Wächter · Netzprotokoll ohne Auswerter ·
`transferOwnership`-Verdrahtung fehlt · „Erweiterter Schutz“ nur Anzeige · Auto-Revoke fremder Apps nicht lesbar ·
Anzeige-Texte nur gegen Fake-DPM getestet · E-9 (Release-Schlüssel) widersprüchlich · nur 3 Kacheln.

---

## 2. Zehn sinnvolle, nicht vorhandene Features

Per grep als fehlend belegt und **nicht** schon in `bericht.md` als Befund geführt (VPN, Konten, Default-Apps, Backup, Profile, MTE,
DNS u. a. stehen dort).

| # | Feature | Nutzen | Machbarkeit | Aufwand | Prio |
|---|---|---|---|---|---|
| F1 | **Befristete Lockerung mit Auto-Rücknahme** („für 1 h erlauben“) | vergessene Lockerungen bleiben nie dauerhaft | reine App-Logik (Takt + Merker), keine neue ID | M | hoch |
| F2 | **Smart Lock / Trust Agents sperren** (`KEYGUARD_DISABLE_TRUST_AGENTS`) | „Vertrauenswürdiger Ort/Gerät“ entsperrt sonst ohne PIN | DPM, nur im Test vorhanden; neue Katalog-ID (nicht Experte) | S | hoch |
| F3 | **Sicherheitspatch-/Systemupdate-Wächter** (`SECURITY_PATCH`, `onSystemUpdatePending`) | veralteter Patchstand wird sichtbar | nur Hinweis; Uhr nicht vertrauenswürdig | S–M | mittel–hoch |
| F4 | **Aufnahme-Wächter** Mikrofon/Kamera bei gesperrtem Gerät | Abhören/Heimlichaufnahme erkennen | `AudioRecordingCallback`, Camera-Availability; Falschalarme | M | mittel |
| F5 | **Bluetooth-Kopplungs-Wächter** (neue Kopplung) | Tracker/Angreifer-Geräte | Recht `BLUETOOTH_CONNECT` ist schon gewährt; Art `KENNUNG_GEAENDERT` nutzbar | S–M | mittel |
| F6 | **Offline-IOC-Import** (Stalkerware-Paketnamen/Zertifikate/Domains) mit Auswertung von App-Inventar und Netzprotokoll | bekannte Spyware ohne Cloud | signierte Liste, neuer Auswerter; E-7 „kein Import“ abgrenzen | M–L | mittel |
| F7 | **Play-Protect-/Paketverifizierer-Wächter** (nur lesen) | zeigt abgeschaltete Prüfung | GMS-abhängig | S | niedrig–mittel |
| F8 | **Credential-Manager-Freigabeliste** (`setCredentialManagerPolicy`, API 34) | nur gewünschte Passwort-/Passkey-Anbieter | Aussperrgefahr für Konten; L4 erweitern; neue ID | M | mittel |
| F9 | **Lockerungs-Karenz / Time-Lock** gegen Angreifer mit bekannter PIN | Lockerung wirkt erst nach z. B. 24 h, Abbruch möglich | verletzt Sicherheitsinvariante 6 ⇒ **Nutzerentscheidung** | M–L | mittel |
| F10 | **WLAN-SSID-Policy** (`setWifiSsidPolicy`, API 33) | nur bekannte Netze | SSID spoofbar, Aussperrgefahr | M | niedrig |

**Bewusst nicht aufgenommen:** Fremdhand-Foto, SMS-Alarm, Common-Criteria-Modus (Wirkung unbelegt), Export-Verschlüsselung
(bricht den Offline-Prüfer).
**Hinweis:** Neue Katalog-IDs (F2, F8, F10) brauchen eine Nutzerentscheidung und Anpassung der `KatalogTest`-Konstanten; Experte steht bei 20/20.

---

## 3. Richtlinien suchbar machen

**Ist:** `Katalog.alle` (:kern) → `Richtlinientexte` (ui/schutz: Name, Erklärung, API je ID) → `KatalogSeite` (Gruppen, Experte eingeklappt) →
`RichtlinieSeite` über Route `Richtlinie(id)`. **Es gibt keine Suche.** Texte: 53/53 de und en vorhanden, keine leeren oder doppelten Titel.

**Störend für eine Suche:**
- 32 von 53 deutschen Titeln enthalten „sperr*“ (en: 20× „Block“); Beinahe-Dubletten bei Kamera (2), Bluetooth (2), USB (4), Zeit (5).
- „Wächter“ steckt in 3 Richtlinientiteln und kollidiert mit dem Bereich Wächter; „(ab M4)“ in 5 Texten; eine Gruppe „Härtung“ existiert real nicht.

**Konzept (MVP):**
- **Index** als reine Kotlin-Klasse im Paket `ui.suche`, gewichtet: Titel › ID › Stichwörter de+en (neue `strings_suche.xml`) › Restriktionsname
  (aus `Richtlinientexte.api` abgeleitet; :ui kennt :geraet nicht) › API-Methode › Beschreibung › Gruppe. Der Zustand wird zur Laufzeit aus
  `Schutzlage`/`Standzeile` gefiltert, nicht indiziert.
- **Matching:** Kleinschreibung, Umlaute/Diakritika, Trennzeichen als Leerzeichen, Tokens mit UND; exakt › Präfix › Teilstring (Komposita) ›
  Fuzzy (Damerau-Levenshtein ≤ 1 ab 5 Zeichen); „sperren“/„block“ als Stoppwort; exakte ID zuerst; deterministische Sortierung.
- **Filter-Chips:** Gruppe, Soll an/aus, weicht ab, Aussperrgefahr/PIN nötig, nicht unterstützt (sichtbar mit Hinweis).
- **UI:** Suchfeld und Chips inline in `KatalogInhalt` (kein Vollbild-`SearchBar` wegen Insets); `KatalogZeile` wiederverwenden; Klick →
  `Richtlinie(id)`; Experte bei aktiver Suche sichtbar mit Warnband; Live-Region für Trefferzahl, 48 dp, 200 % Schrift.
- **Später:** globale Suche über ein Interface `Suchquelle` (Richtlinien, Einstellungen, Wächter, Apps on-demand), Route `Suche` ab Start.

**Aufwand:** Richtliniensuche ~8,5 Personentage (MVP ~4), globale Suche +4–5.
**Offene Entscheidungen:** Semantik des Chips „PIN nötig“ (PIN gilt beim Ausschalten, Wort bei `aussperrRelevant`) · Soll vs. Ist · Name „Härtung“ ·
Stichwort-Texte brauchen deine Freigabe.

---

## 4. Kioskmodus: Prüfergebnis

Das Design ist solide (Zustand zuerst, Rücklesen, Rollback, Boot-Notausstieg, Wiederanheften, FLAG_SECURE, nicht exportierte Activities).
Aber **zwei Befunde können dich aussperren oder den Kiosk unbeabsichtigt beenden**:

| ID | Sev | Befund | Stelle |
|---|---|---|---|
| **K-01** | **hoch** | Prüfstelle zählt Biometrie und Displaysperre als „Ausstieg“, der Kiosk-Ausstieg akzeptiert nur PIN oder Code. PIN vergessen + 0 Codes ⇒ **Aussperrung**; Boot löst nicht, wenn PIN unlesbar und nur Biometrie da ist | `Pruefstelle.kt:51-56`, `Kioskpfad.kt:189`, `L02Kiosk.boot:349` |
| K-02 | mittel | Lesefehler des Zustands ⇒ `finish()` beendet den Lock Task; `austritt()` heftet bei unlesbarem Zustand nicht wieder an (fail-open) | `KioskActivity.kt:52,128` |
| K-03 | mittel | Scheitert das Entfernen des Home-Alias beim Beenden, bleibt kein Launcher; Boot-Abgleich räumt nicht auf | – |
| K-04 | mittel | Kiosk setzt nur `factory_reset`, `safe_boot`; es fehlen u. a. `DISALLOW_CREATE_WINDOWS` (Android-Doku), `add_user`/`user_switch`, `system_error_dialogs`, Debugging, Installation | – |
| K-05 | mittel | Tippen auf eine Vigil-Benachrichtigung öffnet in STANDARD/SCHNELL die komplette `MainActivity` im Lock Task ⇒ `LOCK_TASK_FEATURE_BLOCK_ACTIVITY_START_IN_TASK` oder Umleitung | – |
| K-06 | mittel | Absturzschleife der KioskActivity: Wachhund repariert nur, löst nie; kein Notausstieg | – |
| K-07/08 | mittel/niedrig | Update bei aktivem Kiosk: Lücke bis Wiederanheften; Wecker, Anruf, Systemdialoge im Lock Task unbelegt, in STRENG evtl. nicht bedienbar | Gerätetest |
| K-09 | niedrig | Notruf nur `ACTION_DIAL` `tel:112`; Verstoß wirft keine Exception („nichts passiert“); nie am Gerät getestet | – |
| K-10…14 | niedrig | Kiosk-Kachel ohne PIN am Sperrbildschirm; Soft-Kiosk ohne Anzeige wenn nicht angeheftet; `beendetMitNachweis` ohne Prüfung des Schreibergebnisses; Layoutsprung Beenden-Knopf (M6-D1 offen); Hinweise keine Live-Regions | – |
| K-15 | Info | STRENG ohne Power-Menü; Recovery/Fastboot letzte Rückfallebene; kein Direct Boot ⇒ kurzes Fenster nach Neustart | – |

**Fehlende Kiosk-Funktionen:** Mehr-App-Kiosk, eigener Kiosk-Launcher, Zeitplan, Gastzugang/befristeter Ausstieg, Offline-Fernentsperrung
bei vergessener PIN, Besitzerinfo, Statusanzeige (Akku, Codes übrig), Protokoll auf der Fläche.
**Priorität:** K-01 und K-02, dann K-03/K-06, dann K-04/K-05, dann Gerätetests für K-07…K-09.
**Nicht am Gerät belegt:** Anruf, Wecker, Notruf-Task, Update bei aktivem Kiosk (Annahmen aus AOSP/Doku).

---

## 5. Pro-App-Menü: dynamisch, je Richtlinie erlauben/verbieten

### 5.1 Heute
Eine Seite Apps (`AppsSeite`/`AppsViewModel`): Liste, Statusbadge, Detail mit Freigeben, Vertrauen, Rechte zurück. Pro App existiert: pausiert/freigegeben,
vertraut (nur Soll, an Signatur gebunden), Rechte entzogen/zurückgegeben (nur DENIED/DEFAULT, nie GRANTED), App-Prüfbefunde (nur Anzeige).
Der Nutzer kann **nicht** selbst pausieren, keine Einzelrechte wählen, nichts verstecken. Auftrag `Appauftrag` läuft durch `Paketpfad`
(Lockerung nur OBERFLÄCHE mit frischem PIN; Verschärfung mit Selbsttest + L3). **Lücke:** für pausiert/entzogen kein Soll-Ist-Abgleich gefunden
(nicht abschließend geprüft).

### 5.2 Was die Plattform pro App hergibt (Recherche, lokal aus SDK-37-Quelltext)
Mit minSdk 35 alle ohne Versionsweiche nutzbar:

| Pro-App-Aspekt | API | Zustände | Hinweis |
|---|---|---|---|
| Verbergen | `setApplicationHidden` (21) | 2 | rücklesbar |
| Aussetzen | `setPackagesSuspended` (24) | 2 | Rückgabe = Array der Fehlschläge |
| Deinstallation sperren | `setUninstallBlocked` (21) | 2 | bei Fremd-Apps Aussperrgefahr, nicht empfohlen |
| Beenden/Daten löschen sperren | `setUserControlDisabledPackages` (30) | 2 | ersetzt ganze Liste; kollidiert mit Selbstschutz ⇒ Besitzliste |
| Berechtigungen | `setPermissionGrantState` (23) | 3 (Standard/Erlaubt/Verweigert) | blockiert bis 20 s; Sensorrechte ab targetSdk 35 begrenzt |
| Gemessene Daten sperren | `setMeteredDataDisabledPackages` (28) | 3 | |
| Allowlists (A11y, IME, Credential, VPN) | verschiedene | 3 | Wechsel `null`→Liste kippt den Standard für alle anderen |
| App-Restriktionen | `setApplicationRestrictions` (21) | Schlüssel/Wert | nur Apps mit Manifest-Restriktionen |

**Nicht möglich:** pro-App-Netz-Aus (bräuchte eigenen `VpnService`), `setApplicationExemptions` (@SystemApi), `setCrossProfilePackages`
(nur Profile Owner), AppOps/Rollen (privilegiert), GrapheneOS-Network/Sensors/Storage-Scopes. `setPackagePolicy` und `setAutoRevoke`
gibt es im DPM **nicht** (ein Web-Fetch hatte sie halluziniert).

### 5.3 Vorbilder
**AMAPI `ApplicationPolicy`** ist die beste Blaupause: ein Objekt je Paket, unabhängige Felder, `UNSPECIFIED` = Standard, App-Wert überschreibt
globalen. Weiter: Hail (hide/suspend/disable als Intensität), Shelter (Freeze, Batch), AppOps-Manager (Dreizustand-Liste), TestDPC (Referenzstruktur;
Details unsicher), Chrome-Enterprise-Konsole („Geerbt/Überschrieben“ mit Zurücksetzen). UI: `NavigableListDetailPaneScaffold`
(material3.adaptive ≥ 1.1.0-beta1; im Katalog noch nicht enthalten), `SearchBar` + `FilterChips`, Batch per Long-Press.

### 5.4 Entwurf für Vigil
- **Register `Appregel`:** AUSFUEHREN (pausieren), RECHT (je Recht), VERTRAUEN, VERSTECKT, NICHT_STOPPBAR; Zustand `ERLAUBT/VERBOTEN/STANDARD`,
  Quelle `GLOBAL/APP`. Abbildung auf den bestehenden `Appstand` verlustfrei, neue Felder mit Standardwerten ⇒ keine Migration.
- **Katalog bleibt 53/20.** Per-App-Zustand ist ein eigener Auftragstyp (Präzedenz: Laufzeit, Kiosk). Ist = Rücklesen je Paket über den Port;
  Merker = `Appstand.offen`; Abgleich als Wächterlauf, der nur verschärft.
- **Deskriptor-Registry** (id, Zustände, `anwendbar(paket)`, lesen, setzen); Anwendbarkeit dynamisch über `requestedPermissions`,
  `RestrictionsManager.getManifestRestrictions`, `queryIntentServices`. Abweichung als Konflikt-Chip.
- **Prüfstelle:** L3 gilt auch für VERSTECKT (+ Bestätigungsdialog); VERSTECKT nie per REAKTION; kein neuer Anfragetyp.
  Protokoll nur mit Enum-Namen, Paketname, Kurzrecht, Zähler (keine Anzeigenamen).

```
┌ Apps ─ 🔍 suchen ─────────────┐   ┌ Signal ───────────────────────┐
│ [Alle] [Abweichung] [Pausiert] │   │ Ausführen      [Erlaubt ▾]   │
│ ▸ Signal              ● ok     │   │ Kamera         [Standard ▾]  │
│ ▸ Firefox             ◐ Abw.   │   │ Mikrofon       [Verboten ▾]  │ ⟵ App-Override
│ ▸ Karten              ○ pausiert│  │ Standort       [Erlaubt ▾]   │
│                                │   │ Vertrauen      [Aus ▾]       │
└────────────────────────────────┘   │ Verbergen      [Experte]     │
                                     │  „Geerbt“ / „Überschrieben ↺“ │
                                     └───────────────────────────────┘
```

### 5.5 Pakete und Aufwand (KI-Stunden grob)

| Paket | Inhalt | Aufwand | Risiko |
|---|---|---|---|
| **1** | Register + Abbildung, Nutzer-Pausieren, Einzelrechte, dynamische Detailseite, Protokoll-Härtung; **ohne neue Gerätewirkung**, ohne Änderung an Katalog/Prüfstelle | 6–10 | niedrig |
| **2** | App-Abgleich (Ist/Merker), nur verschärfend; Wächter-Gesundheit beachten (W-07) | 3–4 | mittel |
| **3** | Verbergen und Nicht-stoppbar (Experte) | 6–8 | **hoch** (Selbstschutz), nur nach Nutzerentscheidung |
| optional | Credential-Anbieter-Liste (F8) | 3–4 | mittel |

**Offene Entscheidungen:** (1) Soll VERSTECKT überhaupt kommen (Konzept: Vigil macht nichts unsichtbar)? (2) Lohnt NICHT_STOPPBAR das Risiko am Selbstschutz?
(3) Darf der Nutzer ohne PIN pausieren (Verschärfung: ja nach Konzept), Freigabe weiter nur mit PIN? (4) Darf die Reaktionstabelle VERSTECKT wählen
(Empfehlung: nein)? (5) Neue Ereignisart für App-Abweichung oder `SOLL_ABWEICHUNG` wiederverwenden? (6) `setUninstallBlocked` für Fremd-Apps bleibt gestrichen, bitte bestätigen.

---

## 6. Empfohlene Reihenfolge

| Schritt | Inhalt | Aufwand |
|---|---|---|
| A | **Kiosk K-01/K-02** (Aussperr-/fail-open-Risiko) | klein–mittel |
| B | Pro-App-Menü **Paket 1** + Richtliniensuche **MVP** (teilen sich Suche/Filter-Bausteine) | ~10–14 h bzw. ~4 Tage |
| C | F2 (Trust Agents), F3 (Patchstand), F1 (befristete Lockerung) | S/S–M/M |
| D | Kiosk K-03…K-06, Pro-App-Menü Paket 2 | mittel |
| E | Gerätetests (Kiosk, Hotspot, Funk, Eingabeliste) auf Core-M6 | – |
| F | Nach Entscheidung: F9 Time-Lock, VERSTECKT/NICHT_STOPPBAR, F8, F10 | L |

Ich setze erst um, wenn du Schritte und die offenen Entscheidungen freigibst.

---

## 7. Umsetzungsstand (13.10.2026)

Gate (spotless, detekt, Unit-Tests, lint, Roborazzi-Verifikation) und `tools/pruefen.sh` mit r8test sind grün, detekt-Baseline leer.
**Nichts am Gerät geprüft.** Katalog jetzt **54 IDs** (Zahlen oben im Inventar stammen vom Stand davor).

| Paket | Umgesetzt | Offen / bewusst nicht |
|---|---|---|
| Kiosk | K-01 (nur PIN/Code zählen als Kiosk-Ausstieg), K-02 (fail-closed bei Lesefehler), K-03 (Alias-Aufräumen), K-04 (nur STRENG: add_user, user_switch, system_error_dialogs), K-05 (Lock-Task-Merkmal), K-06 (Absturzschleife löst kontrolliert) | K-05 Umleitung der Benachrichtigung; `no_create_windows` (sperrt Toasts, Notruf-Fallback), debugging/install; K-07…K-15 Gerätetests |
| Pro-App-Menü | Paket 1 + 2: Register, Pausieren ohne PIN, Einzelrechte, dynamische Detailseite, Filter/Suche, Abgleich (nur verschärfend), Protokoll-Härtung | Verbergen, Nicht-stoppbar, Freigabe-Rücknahme als Zustand (bräuchte Auftrag-Erweiterung) |
| Richtliniensuche | MVP: Index, Matching, Chips, Treffer-Navigation, Live-Region, de/en-Stichwörter (**Entwurf, bitte prüfen**) | globale Suche, Hervorhebung, „Meintest du“, Roborazzi-Bilder der Suche |
| F1 | befristete Lockerung (15 min/1 h/4 h/24 h) mit Auto-Rücknahme, Abbruch/Verlängern per PIN | nur Einzel-Lockerungen auf der Richtlinienseite (nicht Stufenwechsel/Apps); kein exakter Alarm (WorkManager, 6-h-Takt, Boot, Entsperren) |
| F2 | `trust_agents_disabled` (Festung) | – |
| F3 | Patchstand-Wächter (HINWEIS > 120 Tage, WARNUNG > 240 Tage mit Netzzeit, Rollback-Warnung) | `onSystemUpdatePending` |

**Nicht gebaut (brauchen deine Entscheidung):** Verbergen, Nicht-stoppbar, F9 Time-Lock, F8 Credential-Manager, F10 SSID-Policy, F4–F7 (Aufnahme-,
Bluetooth-, IOC-, Play-Protect-Wächter).

**Verhaltensänderungen:**
- K-01: Scharfschalten ohne PIN-fähigen Ausstieg wird strenger bewertet (nur PIN und Codes zählen; Biometrie nicht).
  Zwei Warden-Vektoren sind als bewusste Abweichung `K01_ABWEICHUNG` im Test geführt (JSON/Prüfsummen unverändert).
- K-06: Nach der zweiten Wachhund-Auslösung im selben Boot wird der Kiosk gelöst und gemeldet.
- F1: Ein Neustart beendet jede befristete Lockerung sofort (Rücknahme als Verschärfung).

**Zum Gegenlesen:** `kern/.../aenderung/Kioskpfad.kt` (`fortsetzen`, `absturzschleifeLoesen`) wurde bei der Integration nach einem Skriptfehler aus einer
älteren Sicherung rekonstruiert und von mir gelesen; die Kiosk-Tests sind grün. Es gibt kein Git-Repository, ein Diff ist nicht möglich.

### 7.1 Nachtrag 16.10.2026 – Feature-Recherche (`docs/analyse-2026-10-16/feature-recherche.md`)

Umgesetzt (Details `CHANGELOG.md` „1.0.0“): N1, N2, N3, N5, N6, N7, N8, N9, N10, N11, N12, N13,
N14, N16, N18, N20, N21, MTE-Anzeige. Damit sind aus Abschnitt 2 dieser Datei zusätzlich erledigt: **F4** teilweise
(Durchsetzung statt Erkennung: Mikrofon bei Sperre stumm, N18), **F10-light** (N8 „keine neuen WLANs“ statt
SSID-Allowlist), Rest von **F3** (N16 OTA-Hinweis). Weiter offen mit Nutzerentscheidung: F5–F9, N4, N15, N17, N19, N22.


### 7.2 Nachtrag 16.10.2026 – Feature-Runde 2 (Details `CHANGELOG.md` „1.0.0“)

Alle Punkte: **umgesetzt, Emulatortest 16.10.2026 grün** (`docs/GERAETETEST-EMULATOR-2026-10-16-RUNDE2.md`) (Testschritte in `docs/changelog-teile/<name>.md` Abschnitt 3; nichts
am Core-M6 geprüft). Damit sind aus Abschnitt 2 dieser Datei zusätzlich erledigt: **F5** (Bluetooth-Kopplungs-Wächter,
mit eigener Ereignisart statt `KENNUNG_GEAENDERT`) und **F4** um die Kamera ergänzt.

| Bereich | Funktion | Status |
|---|---|---|
| Wächter | **Installer-Herkunft:** meldet Apps aus unbekannten Quellen (Hinweis) und einen Wechsel des Installers (Warnung); bekannte Quellen F-Droid, Droid-ify, Neo Store, Obtainium, Aurora Store, Google Play; je App mit PIN bestätigen. | umgesetzt, Emulatortest 16.10.2026 grün |
| Wächter | **Bluetooth-Kopplung:** neue Kopplung = Warnung, entkoppelt = Hinweis; nur gesalzene Kurzkennungen, keine Namen oder Adressen. | umgesetzt, Emulatortest 16.10.2026 grün |
| Wächter | **Tracker-Scan:** findet bekannte Tracker-Bibliotheken im App-Code (offline, eigene Liste mit 97 Signaturen); Hinweis, wenn ein Update neue Tracker bringt. | umgesetzt, Emulatortest 16.10.2026 grün |
| Automatik / Diebstahl-Sperre | **Kamera bei Sperre abschalten** – optional, Standard aus; Kamera für alle Apps aus, solange das Gerät gesperrt ist, beim Entsperren wieder an. Mit „Kamera sperren“ dauerhaft an ohne Wirkung. Keine Kamera-Schnelltaste und keine Videoanrufe bei gesperrtem Gerät. | umgesetzt, Emulatortest 16.10.2026 grün |
| Pro-App-Menü | **Mobilfunkdaten je App sperren** (nur gemessene Netze; im Heim-WLAN weiter Netz). | umgesetzt, Emulatortest 16.10.2026 grün |
| Pro-App-Menü | **Browser härten:** festes Datenschutz-Profil für Chromium-Browser per Managed Configuration (sichtbar unter chrome://policy). | umgesetzt, Emulatortest 16.10.2026 grün |
| Pro-App-Menü | **Auch System-Apps pausieren** (Filter „System“; Notruf-, Telefonie- und Systempakete geschützt). | umgesetzt, Emulatortest 16.10.2026 grün |
| Protokoll | **Netzverkehr** – welche Domains jede App anfragt, neu seit Grundlinie markiert (Experte, braucht `network_logging`). | umgesetzt, Emulatortest 16.10.2026 grün |
| Protokoll | **Entsperr-Chronik** – Entsperrungen und Fehlversuche je Tag, nachts hervorgehoben (braucht `security_logging`). | umgesetzt, Emulatortest 16.10.2026 grün |
| Einstellungen / Kacheln | **Leihnutzer** – Ein leerer Nutzer für Grenze, Werkstatt oder zum Verleihen. Start mit PIN (Seite oder Schnelleinstellungs-Kachel); Android verwirft ihn samt Daten beim Abmelden, beim Wechsel zurück oder beim nächsten Neustart. Zurück über den Nutzerwechsel (setzt „Mehrere Nutzer“ voraus) oder einen Neustart. Nicht möglich bei aktivem Kiosk, gesperrtem Nutzerwechsel oder wenn schon ein anderer Nutzer existiert. | umgesetzt, Emulatortest 16.10.2026 grün |
| Befund B-1 | **N14 Direct Boot:** Rückrufe der Policy-Engine vor der ersten Entsperrung werden gepuffert und danach ausgewertet. | umgesetzt, Emulatortest 16.10.2026 grün |
| Befund B-3 | **Englische Oberfläche:** Startseite und Export-Seite ohne deutsche Kern-Texte (Restliste offen). | teilweise umgesetzt, Emulatortest 16.10.2026 grün |

### 7.3 Nachtrag 25.10.2026 – Feature-Runde 1.1.0 (Details `CHANGELOG.md` „1.1.0“)

Alle sechs Funktionen am Emulator geprüft im Feature-Test 1 (`docs/GERAETETEST-EMULATOR-2026-10-25.md`); dessen
Befunde (I-1…I-5, B-1…B-7) sind in 1.1.1 behoben (`CHANGELOG.md` „1.1.1“) und im Feature-Test 2 bestätigt; dessen
Befunde (J-1…J-3) sind in 1.1.2 behoben (`CHANGELOG.md` „1.1.2“) und im Feature-Test 3 bestätigt; dessen Befunde
(K-1…K-3) sind in 1.1.3 behoben (`CHANGELOG.md` „1.1.3“) und im Feature-Test 4 bestätigt; dessen Befund L-B1 und die
Beobachtungen sind in 1.1.4 umgesetzt (`CHANGELOG.md` „1.1.4“) und im Feature-Test 5 bestätigt; dessen Befund N-B1
und die Beobachtungen O-1…O-4 sind in 1.1.5 umgesetzt (`CHANGELOG.md` „1.1.5“) und im Feature-Test 6 (Abschluss)
bestätigt; dessen Befunde P-B1 (eine Haupt-Activity) und P-B2 (Typ im Protokoll-Detail) sind in 1.1.6 behoben
(`CHANGELOG.md` „1.1.6“) und im Feature-Test 7 (Bestätigung) bestätigt; dessen Befund T-B1 (Kiosk-Ende nach „Home“)
ist in 1.1.7 behoben (`CHANGELOG.md` „1.1.7“) und im Feature-Test 8 (Bestätigung) für das Beenden bestätigt; dessen
Befunde U-B1 (Rückschritt durch 1.1.7: „Home“ im Kiosk in einer Endlosschleife) und U-B2 (Notruf-Knopf im Kiosk
abgefangen) sind in 1.1.8 behoben (`CHANGELOG.md` „1.1.8“) und im Feature-Test 9 (Bestätigung) bestätigt; dessen
Befund V-B1 (Lock Task nach einem Neustart mit aktivem Kiosk teils erst nach ≈ 20–25 s) ist in 1.1.9 behoben
(`CHANGELOG.md` „1.1.9“) und im Feature-Test 10 (Bestätigung) im Normalfall bestätigt; dessen Befunde W-B1 (ein
Fremdstart in den ersten Sekunden verzögerte den Lock Task um 12–22 s), W-B2 (`ANGEHEFTET` trotz Ablehnung) und W-B3
(Wachhund im Boot-Weg) sind in 1.1.10 behoben (`CHANGELOG.md` „1.1.10“), der Feature-Test 11 (Bestätigung) steht aus.
Der Status „Emulatortest offen“ unten heißt deshalb: Feature-Tests 1 bis 10 bestanden mit Befunden, Nachprüfung
offen.

| Bereich | Funktion | Status |
|---|---|---|
| Wächter | **Rufumleitung:** meldet, wenn für eine SIM die Umleitung aller Anrufe eingeschaltet wird (Warnung; Gefahr bei gesperrtem Gerät oder neuer SIM/eSIM), Ausschalten als Hinweis; Indikator je SIM-Abo (Dual-SIM/eSIM), ohne Rufnummer oder Ziel. Recht `READ_PHONE_STATE` (selbst gewährt). Prüfanweisungen `docs/changelog-teile/1.1.0-rufumleitung.md`. | umgesetzt, Emulatortest offen |
| Wächter | **Kamera/Mikrofon bei Sperre:** meldet, wenn eine App Kamera oder Mikrofon benutzt, während das Gerät gesperrt ist – Kamera bei ausgeschaltetem Bildschirm Gefahr, Mikrofon ab 15 s Warnung und nach 2 min Gefahr, bei eingeschaltetem Bildschirm (Sperrbildschirm-Kamera, Assistent) nur Hinweis; während eines Anrufs keine Mikrofon-Meldung, stummgeschaltet eine Stufe milder; höchstens eine Meldung je Sensor und Sperre. Nur Rückrufe, kein neues Recht; die App verrät Android nicht (Datenschutz-Dashboard). Echter Auslöser am Emulator: `testapk-lauscher.apk`. Prüfanweisungen `docs/changelog-teile/1.1.0-kamera-mikrofon-sperre.md`. | umgesetzt, Emulatortest offen |
| Wächter | **Bildschirmübertragung:** meldet, wenn der Bildschirminhalt an ein anderes Ziel geht oder gehen kann – externer Bildschirm (HDMI/USB-C), Übertragung (Miracast), öffentliches virtuelles Display, simuliertes Display (Entwickleroption) oder eine Bildschirmaufnahme mit Vigil im Bild; bei gesperrtem Gerät Warnung, bei Sperre und ausgeschaltetem Bildschirm oder ohne sichere Ausgabe (kein HDCP) Gefahr, entsperrt nur Hinweis; „Bildschirmaufnahme sperren“ wirksam eine Stufe milder; unter 2 s nur eine Protokollzeile, höchstens eine Meldung je Display und Sperre, eigene Monitore mit PIN vertrauen. Nur Rückrufe; neues normales Recht `DETECT_SCREEN_RECORDING`; private Displays anderer Apps (die meisten Bildschirmaufnahmen) bleiben unsichtbar. Echte Auslöser am Emulator: `overlay_display_devices`, `testapk-anzeige.apk`. Prüfanweisungen `docs/changelog-teile/1.1.0-bildschirmuebertragung.md`. | umgesetzt, Emulatortest offen |
| Wächter | **WLAN-Sicherheit:** meldet Verbindungen mit offenen, WEP- und OWE-WLANs – offen bei gesperrtem Gerät (Auto-Verbinden ohne Zutun, Muster eines „bösen Zwillings“) Warnung, entsperrt Hinweis, WEP Warnung, OWE Hinweis, „Nur gesicherte WLANs“ wirksam und doch offen Gefahr; Flattern unter 10 s zählt einmal, je Sicherheitsart höchstens einmal in 24 h, über Neustarts. Ein eigener Rückruf auf WLAN, nur Felder ohne Standortrecht (Sicherheitsart, Band, Standard, Anmeldeseite); Netzname, BSSID und gespeicherte Netze gibt Android ohne Standortrecht nicht heraus – Zwilling, Herabstufung und Vertrauen je Netz sind vorbereitet, aber nur mit Standortrecht wirksam (offene Nutzerentscheidung). Kein neues Recht. Echte Auslöser am Emulator: offenes „AndroidWifi“ (`svc wifi disable/enable`), `cmd wifi add-network`. Prüfanweisungen `docs/changelog-teile/1.1.0-wlan-waechter.md`. | umgesetzt, Emulatortest offen |
| Wächter | **Netzprotokoll-Auswertung:** wertet jeden Stapel des Netzprotokolls (Experte, `network_logging`, Schalter „Domains aufzeichnen“) aus – ab 5 neuen registrierbaren Domains in 24 h nach der Grundlinie Hinweis (Browser ausgenommen), erste Sendung einer zuvor stillen App Warnung, deutlich mehr Verkehr je Sperrphase als in der Lernzeit (7 Tage) oder neue Ziele zuerst bei Sperre Warnung, DNS-over-TLS und DoH über feste Adresse Warnung, DoH-Name Hinweis (feste Liste mit Quellen, TOFU nur für DoH – DoT meldet seit 1.1.5 auch in der Lernphase), viele Verbindungen ohne DNS-Namen Hinweis; je App und Erkennung höchstens eine Meldung in 24 h, Vertrauen je App mit PIN. Neuer Sperrverlauf (≤ 48 h) für verspätete Stapel; nie Hostname, Adresse oder Port in Meldungen; kein neues Recht, kein Netzwerkcode. Grenzen: ~1,5 h Verzögerung, nur Systemresolver-DNS und TCP (UDP/QUIC unsichtbar), VPN. Echte Auslöser am Emulator: `adb shell ping`, `adb shell dpm force-network-logs`. Prüfanweisungen `docs/changelog-teile/1.1.0-netzauswertung.md`. | umgesetzt, Emulatortest offen |
| Wächter | **Eingriffswerkzeuge:** findet Root- und Hooking-Werkzeuge (Magisk, KernelSU, APatch, LSPosed/Xposed samt Modulen, Frida-Gadget in Apps, LSPatch) über Paketnamen, Manifest-Einträge und das Inhaltsverzeichnis der APKs (Gefahr), dazu Test-Schlüssel/Entwicklerbau des Systems (Warnung); Grundlinie beim Einschalten, Vertrauen je App mit PIN. Kein Netz, kein Root-Befehl, kein neues Recht. Echter Auslöser am Emulator: `testapk-eingriff.apk`. Prüfanweisungen `docs/changelog-teile/1.1.0-eingriffswerkzeuge.md`. | umgesetzt, Emulatortest offen |
