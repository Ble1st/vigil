# Analyse: Was Vigil kann, was fehlt – 10 neue Feature-Vorschläge

Stand 13.10.2026, Version 0.9.7 (vc 20). Nur Lektüre, kein Code geändert. Belegstufen: **[B]** im Code geprüft,
**[V]** Plattform-/OEM-Verhalten, nicht ausgeführt. Ausgeschlossen (laufen separat oder stehen in `bericht.md`):
Pro-App-Menü, Richtliniensuche, Kiosk; alle Befunde/Maßnahmen W-/P-/C-/S-/F-/B-IDs, ferner VPN, Konten sperren,
Default-Apps, Backup, Screen-Capture, `USER_SWITCH`/Klon/Private Space/`ADD_*_PROFILE`, Mikrofon-Restriktion, MTE,
Direct Boot, NFC/UWB/Wi-Fi Aware (F-08), `DISALLOW_CONFIG_PRIVATE_DNS`, FRP-Konten-Rücklese.

---

## 1. Inventar: Was Vigil heute kann

**Architektur [B]:** 12 Module (10 Fach + `:testapk` + `:benchmark`), ein einziger Änderungspfad
(`kern/aenderung/Aenderungen`), DPM-Setter nur in `:geraet`, Wächter in `:waechter` ohne `:geraet`, Prüfstelle L1–L11,
Setzen mit Rücklesen, fail-closed. `minSdk 35`, `target/compile 37`, kein HTTP/NTP (`PRIVACY.md`).

| Bereich | Umfang (Zahlen aus dem Code, nicht nur aus der Doku) |
|---|---|
| **Katalog** | 53 IDs: Alltag 16, Festung +8, Einzelschalter 2, Unterwegs 7, Experte 20 (= E-10-Grenze `Katalog.EXPERTE_HOECHSTENS`). Wirkungsarten: Restriktion, DPM-Methode, Keyguard-Bit, App-Logik. Wertabhängig: Privates DNS (Anbieterliste), FRP-Konten, Update-Fenster, Komplexität, Strong-Auth, Eingabe-Freigabe, Organisationsname, Sperrbildschirm-Text. |
| **Stufen/Profile** | Alltag ⊂ Festung, Zusatz Unterwegs (additiv), Einzelschalter; keine eigenen Profile (bewusst). |
| **Wächter/Abläufe** | `Waechter`-Enum: 40 Einträge (Soll-Abgleich, Kette, Boot, Melder, Bedienungshilfen, Zugriff, Geräteadmins, Autofill, Overlay, Install-Erlaubnis, ADB, Nutzer-CA, Sicherheitsprotokoll, Standard-Apps, Zero-Trust, App-Prüfung, Berechtigungen, Auto-Revoke, Kennungen, Konten, Datenträger, Uhr, Fehlversuche, Displaysperre, Biometrie, Boot-Spur, Kiosk, Auswege, Selbstupdate, DNS-Gesundheit …). |
| **Automaten** | `Automat`-Enum: 10 (USB-Autosperre, USB-Forensik, Diebstahl-Sperre, Inaktivitäts-Neustart, Täglicher Neustart, Termine, SIM-Notschalter, Offline, Netzweg, Funk-Aus). Fünf Alarmarten (`Alarmart`). Die genannte Zahl „40+ Automaten“ ist in Wahrheit 40 Wächter/Abläufe **inklusive** 10 Automaten. |
| **Ereignisse/Reaktionen** | 30 `Ereignisart` (genau, „neue nur mit Nutzerentscheidung“), 3 Meldestufen, feste Reaktionstabelle, 10 `Aktion` (MELDEN, SPERREN, NEUSTART_BFU, RICHTLINIE_EIN, STUFE_ANHEBEN, WLAN_AUS, BT_AUS, KIOSK_EIN, PAKETE_PAUSIEREN, RECHTE_ENTZIEHEN); alle nur verschärfend, kein Löschen. Flutschutz, Entprellung, Meldekanäle. |
| **Nachweis** | PIN (PBKDF2 + Keystore-Pfeffer), PinBremse, 5 Wiederherstellungscodes, Biometrie (Class 3, Kanarienschlüssel), frischer Nachweis je Lockerung, Notfall-PIN-Ereignis. |
| **Protokoll** | SHA-256-Kette, ECDSA-Signatur (E-45, TEE + Attestierung belegt am Core-M6), Kürzung mit Vermerk, signierter Export (ZIP, SAF), Offline-Prüfer `tools/protokoll-pruefen.sh`, Export-Erinnerung, Sicherheitsprotokoll (inkl. Vor-Neustart), Netzprotokoll (7 Tage, nur Anzeige). |
| **Berichte** | Wochenbericht (7-d-Worker, letzte 8 abgelegt), Lagebericht, Hinweise der Woche. |
| **Kiosk** | Lock-Task-Kiosk mit Strenge, Wachhund, Fortsetzen nach Neustart, Austritt nur mit Nachweis (läuft separat). |
| **Selbstupdate** | Aus Datei (SAF), Doppel-Hash, Zertifikats-/Downgrade-/`testOnly`-Regeln, v3-Lineage (E-103), Update-Probe. |
| **Kacheln** | 3: USB-Übertragung, Neustart, Kiosk; Lockerung nur über `KachelEntschaerfenActivity` mit PIN. |
| **Anzeige** | Organisationsname + Sperrbildschirm-Text (0.9.7), `values-en`, Barrierefreiheit, FLAG_SECURE. |
| **UI** | Start, Einführung, Schutz (Katalog, Richtlinie, Eingabe, Apps), Wächter, Automatik, Reaktionen, Meldungen, Protokoll, Sicherheitsprotokoll, Wochenbericht, Export/Export prüfen, Einstellungen (PIN, Codes, FRP, Update, Anzeige, Werte, Info). |
| **Bewusst nicht vorhanden (Konzept §1.2/§6.2)** | Löschen/Wipe, Duress-PIN-Löschen, freier Regel-Editor, Konfig-Import (E-7), Härtungsgrad-Score, Fernsteuerung, Intent-API, Netzcode. |

---

## 2. Maßstab (Kurzfassung aus den drei Quellen)

- `recherche-dpc-apps.md`: Vigil liegt über OwnDroid/MDPC (lokal, ohne Audit). Praxisliste: minimale Exports,
  Security Patch Level prüfen und anzeigen, Policies idempotent neu anwenden, FRP, Security Logging, Hersteller-Eigenheiten.
  Bedrohungsklassen: Ownership-Logik, Zustandsdesync, Wipe/FRP-Umgehung, Device-Admin als Persistenz (Stalkerware).
- `recherche-dpc-schnittstellen.md`: API 35/36 (u. a. `setAutoTimePolicy`, `setAppFunctionsPolicy`, `DISALLOW_THREAD_NETWORK`),
  aufgelöste Policy beim Rücklesen, Advanced Protection als System-Entität, BAL nicht für DO.
- `bericht.md`: 79 Befunde, Top-10-Maßnahmen (Rollenverlust, AOA, Eingabelisten-Rollback, Lesefehler, DNS, Meldekette,
  Reaktionen, FRP, Hotspot, Katalog-Lücken). Die zehn Vorschläge unten sind **keine** dieser Punkte.

---

## 3. Zehn neue Feature-Vorschläge (alle im Code als fehlend geprüft)

Prüfgrundlage: `grep` über `kern daten geraet waechter laufzeit ui app/src/main` (ohne Tests) – Suchbegriffe je Feature genannt.
Aufwand: S ≤ 1 Tag, M = 2–5 Tage, L > 1 Woche (Einschätzung inkl. Tests, Konsist, Gerätekarte).

Gemeinsame Randbedingungen: (a) **E-10**: Experte steht bei 20/20, neue Experte-IDs gehen nicht; neue IDs nur in
Alltag/Festung/Unterwegs und nur mit Nutzerentscheidung; `KatalogTest` rechnet `KERN + ZUSATZ + EXPERTE` fest.
(b) **Ereignisarten**: genau 30; jede neue Art braucht Reaktionstabellen-Zeile, Meldetext, Erzeuger (Konsist-Regel 4) und
Nutzerentscheidung – wo möglich wird eine bestehende Art mit angepasster Stufe wiederverwendet (der Bewerter darf die
Stufe je Ereignis anpassen). (c) **Waechter-Enum**: nur anhängen, nie umbenennen. (d) **INTERNET**: bleibt nur für die
DPM-Prüfung; kein Feature unten braucht Netz.

### F1 – Befristete Lockerung („Wartungsfenster“ mit automatischer Rücknahme)

- **Befund [B]:** Keine Frist-/Ablauflogik für Lockerungen (`grep befristet|Wartungsfenster|Karenz|Ablauf` ohne Treffer);
  `Einstellwerte` kennt nur Dauerwerte, `Alarmart` nur 5 Arten (Neustart, Funk, SIM, Offline).
- **Nutzen:** Eine Lockerung (z. B. `install_apps`, `debugging`, `usb_file_transfer`, `usb_data_signaling`) fällt nach
  15/60 min selbst wieder auf Soll zurück. Heute bleibt eine vergessene Lockerung dauerhaft offen; die einzige Heilung
  ist der Soll-Abgleich, der aber den Soll respektiert (der Soll ist ja gelockert).
- **Bedrohung/Anwendungsfall:** Menschliches Versagen (Entwickler-ADB offen gelassen, App-Installation, Kabel-Datenübertragung),
  Fenster für Angreifer mit Zugang nach kurzer Nutzerentschuldigung.
- **Machbarkeit:** reine App-Logik, keine DPM-API. Neue `Alarmart` (Muster `SIM_FRIST`/`FUNK_AUS`, `Termin` je Boot, Laufuhr
  statt Wanduhr, Termin-Selbstheilung #50 deckt Neustart). Rücknahme = Verschärfung (Herkunft REAKTION/ABGLEICH) – braucht
  keinen Nachweis. Min-API n/a. Lokaler DO ohne Server unproblematisch.
- **Aufwand:** M.
- **Risiken/Konflikte:** (1) Änderungspfad: die Lockerung selbst bleibt OBERFLAECHE + frischer Nachweis, die Frist ist
  nur Zusatzfeld im `Auftrag`; Rücknahme darf nie ein Trio-Ausweg brechen (L1/L2 prüfen bereits). (2) fail-closed:
  Termin unlesbar/abgelaufen ⇒ sofort verschärfen, nie offen lassen. (3) Zeitmodell: Laufuhr, nicht Wanduhr (Hochwassermarke
  ist vergiftbar, P-01 im Bericht). (4) Bei `debugging` Rücknahme mitten in adb-Sitzung: Hinweis in der UI. (5) Keine neue
  Ereignisart nötig (Pfadprotokoll-Zeile genügt); E-10 unberührt.
- **Priorität:** **hoch** (billig, schließt eine echte Alltagslücke, trifft keine Invariante).

### F2 – Smart Lock/Trust Agents sperren (`KEYGUARD_DISABLE_TRUST_AGENTS`)

- **Befund [B]:** `Massnahmen.kt:631–634` ordnet vier Keyguard-Bits zu (unredacted Notifications, Biometrie,
  Secure Camera, Shortcuts). `KEYGUARD_DISABLE_TRUST_AGENTS` kommt nur im Test vor (`MassnahmenTest.kt:125,130`, als
  Fremdbit-Erhalt), nicht im Produktivcode.
- **Nutzen:** Ein aktiver Trust Agent (Smart Lock: vertrauenswürdiges Gerät, vertrauter Ort, am Körper) hält das Gerät
  entsperrt, wenn z. B. die gekoppelte Uhr/der Kopfhörer in der Nähe ist oder das Gerät am Körper getragen wird.
- **Bedrohung:** Gerät in fremder Hand (K-C): Dieb oder Angreifer neben dem Besitzer, Partner mit Zugriff auf das
  gekoppelte Zubehör; entwertet Diebstahl-Sperre, Displaysperre-Wächter (#33), Forensik-Annahmen (Gerät gilt als
  gesperrt, ist es aber nicht).
- **Machbarkeit:** `DevicePolicyManager.setKeyguardDisabledFeatures(admin, KEYGUARD_DISABLE_TRUST_AGENTS)`, API 21,
  DO und PO; Rücklese per Bitmaske über denselben Mechanismus wie die anderen Keyguard-IDs (Fremdbits bleiben erhalten,
  per Test belegt). Keine Zusatzrechte. Hinweis: Trust-Agent-Konfiguration pro Agent (`setTrustAgentConfiguration`)
  bräuchte Agent-Komponente, ist hier nicht nötig.
- **Aufwand:** S.
- **Risiken/Konflikte:** Neue Katalog-ID nötig (Nutzerentscheidung, KatalogTest, Texte, `values-en`); Zuordnung
  Festung oder Unterwegs (nicht Experte, 20/20). Alternative ohne neue ID: Bit in `biometric_lockdown` bündeln –
  ändert aber dessen Semantik (nicht empfohlen). Komfortverlust (Smart Lock fällt aus), kein Aussperren.
  Rücklesen kann Fremdquellen enthalten (aufgelöste Policy). [V] Verhalten auf dem Crosscall-OEM.
- **Priorität:** **hoch** (kleinster Aufwand, klarer K-C-Gewinn).

### F3 – Sicherheitspatch-/Plattformstand-Wächter

- **Befund [B]:** `grep SECURITY_PATCH|Patchstand` ohne Treffer; `Build.VERSION` wird nur für Android-Hauptversion
  (`LockTask.androidVersion`) und SDK-Weichen benutzt. Kein `onSystemUpdatePending` im Receiver.
  `system_updates` setzt nur die Update-Policy (Fenster), meldet nie einen fehlenden Patch.
- **Nutzen:** Meldung/Anzeige „Sicherheitspatch älter als N Tage“ und „Systemupdate wartet“, in Info-Seite und
  Wochenbericht. Die Recherche nennt „Patchlevel prüfen und anzeigen“ ausdrücklich als Praxis; das Konzept gibt zu,
  dass Vigil gegen K-A nur „mittelbar über Patches“ wirkt – ohne Anzeige weiß der Nutzer nicht, ob das trägt.
- **Bedrohung:** Bekannte Plattformfehler an der Ownership-Grenze (CVE-2025-48633, CVE-2026-0055/-0068 laut Recherche,
  Sekundärquellen) – Vigil kann sie nicht beheben, aber ein altes Patchlevel sichtbar machen.
- **Machbarkeit:** `Build.VERSION.SECURITY_PATCH` (API 23, String `JJJJ-MM-TT`), `Build.VERSION.SDK_INT`;
  `DeviceAdminReceiver.onSystemUpdatePending` (API 23) für Systemupdate in Wartestellung. Keine Rechte, kein Netz.
- **Aufwand:** S–M.
- **Risiken/Konflikte:** Vergleich braucht eine Uhr – die Wanduhr ist manipulierbar (Hochwassermarke ist die
  gedämpfte Variante); deshalb nur **Hinweis**, nie Reaktion/Sperre. Neuer `Waechter`-Eintrag; Ereignisart: entweder
  neue Art `PATCH_ALT` (Nutzerentscheidung, Reaktionstabelle, Meldetext) oder Zählung nur im Wochenbericht und in
  `WaechterGesundheit`. Schwellen (z. B. 90/180 Tage) als Konstanten, nicht einstellbar (E-10 unberührt).
  Hersteller liefern Patches teils spät (Core-M6) → Dauerwarnung: Entprellung wöchentlich.
- **Priorität:** **mittel–hoch.**

### F4 – Aufnahme-Wächter: Mikrofon/Kamera aktiv bei gesperrtem Gerät

- **Befund [B]:** Weder `AudioRecordingCallback` noch `CameraManager`-Callback im Code. Es gibt `camera_dpm`
  (Kamera aus, Unterwegs), aber keine Erkennung heimlicher Aufnahme; Mikrofon-Restriktion steht schon im Bericht (P-07)
  – hier geht es um **Erkennung**, nicht um Sperre.
- **Nutzen:** Meldung, wenn bei gesperrtem Gerät/Display aus ohne Anruf eine Audioaufnahme läuft oder die Kamera
  belegt wird.
- **Bedrohung:** Stalkerware/Abhörtrojaner (K-B), die bei Display-aus aufnimmt; die Android-12-Privacy-Indikatoren sieht
  der Nutzer dann nicht.
- **Machbarkeit:** `AudioManager.registerAudioRecordingCallback` (API 24, **kein Recht**; Konfigurationen ohne
  Paketangabe, `isClientSilenced` unterscheidet Hotword), `CameraManager.registerAvailabilityCallback`
  (API 21; `onCameraUnavailable` ohne Identität). Identität per `AppOpsManager.startWatchingActive` braucht
  `WATCH_APPOPS` (Signatur) – für einen DO **nicht** verfügbar [V]. Callbacks leben nur im Prozess; Vigil läuft als vom
  System gebundener `VigilAdminService`, ob der Prozess zuverlässig lebt, ist am Gerät zu prüfen [V].
- **Aufwand:** M.
- **Risiken/Konflikte:** Falschalarme (Assistent, Sprachnachricht, Aufnahme-Apps bei entsperrtem Gerät) → nur bei
  `gesperrt == true` und `anruf == false` (Fakten gibt es), nie Reaktion, nur MELDEN; Flutschutz (W-03) beachten.
  Neue Ereignisart nötig (`AUFNAHME_BEI_SPERRE`) und neuer `Waechter`-Eintrag; Reaktionstabelle-Zeile.
  Datenschutz: nur Zeit und Zähler im Protokoll.
- **Priorität:** **mittel** (hoher Nutzen, aber Falschalarm-Risiko; erst Gerätetest).

### F5 – Bluetooth-Kopplungs-Wächter (neu gekoppelte Geräte)

- **Befund [B]:** `grep bondedDevices|BOND_BONDED|ACTION_BOND_STATE` ohne Treffer. Der Kennungen-Wächter #17
  beobachtet nur BT-**Name** und Sichtbarkeit (`laufzeit/AndroidManifest.xml:7–9`: `BLUETOOTH_CONNECT` ist schon
  per E-67 selbst gewährt, nie `BLUETOOTH_SCAN`).
- **Nutzen:** Meldung, wenn ein neues Gerät gekoppelt wird oder eine Kopplung verschwindet (Grundlinie nach dem
  TOFU-Muster der anderen Wächter).
- **Bedrohung:** Fremdhand koppelt eine Funktastatur (HID-Eingabe: Einstellungen, Rechte), ein Smart-Lock-Gerät
  (siehe F2) oder einen Tracker; `bluetooth`/`bluetooth_sharing` im Katalog sperren nur Schalter/Teilen, nicht die
  Kopplung bei Alltag.
- **Machbarkeit:** `BluetoothAdapter.getBondedDevices()` (API 5; ab 31 mit `BLUETOOTH_CONNECT`, hier vorhanden) im
  6-h-Abgleich und bei Bildschirm-an; `ACTION_BOND_STATE_CHANGED` per zur Laufzeit registriertem Empfänger. Min-API 35 ok.
- **Aufwand:** S–M.
- **Risiken/Konflikte:** Kennung (Name/Adresse) nur als Prüfwert (E-105…E-110-Muster). Ereignis: bestehende Art
  `KENNUNG_GEAENDERT` (Kennung `bt_kopplung`) mit angehobener Stufe WARNUNG wiederverwenden – keine neue Art nötig.
  Wearables verursachen Hinweise beim ersten Mal; Entprell-Schlüssel um Adressprüfwert verfeinern (`fein`, W-04).
- **Priorität:** **mittel.**

### F6 – Offline-IOC-Import (Stalkerware-Indikatoren) mit Abgleich von App-Inventar und Netzprotokoll

- **Befund [B]:** Kein IOC-/Indikator-Bestand (`grep stalkerware|IOC|Indikator` leer). Das Netzprotokoll ist ohne
  Auswerter (`Netzprotokoll.kt`: „Kein Auswerter, keine Ereignisse – nur Ablage und Anzeige“; im Konzept gestrichen als
  „ohne Auswerter nur Datensammlung“). `APP_AUFFAELLIG` prüft Quelle/Startsymbol/Rechte, nicht gegen bekannte Muster.
- **Nutzen:** Der Nutzer importiert (SAF/SD) eine öffentliche Stalkerware-Indikatorenliste (Paketnamen, Zertifikat-
  SHA-256, Domains). Treffer im App-Inventar bzw. in den DNS-Namen der letzten 7 Tage werden gemeldet; auf Wunsch greift
  die bestehende Reaktion `PAKETE_PAUSIEREN` (L3 schützt Telefon/Notruf).
- **Bedrohung:** Bekannte, wenig getarnte Stalkerware – das häufigste reale K-B-Szenario (Recherche: 31,75 % der
  Stalkerware-Apps verlangen Device Admin). Verhaltensmuster allein erkennen sie erst, wenn sie Rechte nutzt.
- **Machbarkeit:** `PackageManager` + `signingInfo` (API 28; Inventur gibt es in `AppLeser`), `retrieveNetworkLogs`
  (API 26, DO; Netzprotokoll-Ablage vorhanden). Import wie das Selbstupdate (SAF, Größenlimit wie `Exporteur`,
  Hash-Pin durch den Nutzer). Kein Netz. [V]: Netzprotokoll liefert Stapel erst nach ~1200 Ereignissen
  (STAND Offen 15) → DNS-Teil träge.
- **Aufwand:** M (nur Pakete/Zertifikate) bis L (mit Domains und Listenpflege).
- **Risiken/Konflikte:** (1) Konzept/E-7 „kein Import“ – IOC ist **Daten, keine Konfiguration**, darf nur Ereignisse
  erzeugen, nie Soll lockern; muss als Ausnahme festgehalten werden (Nutzerentscheidung). (2) Fremdlisten sind
  Angriffsfläche: strikt parsen, Länge/Zeilen begrenzen, Integrität pinnen. (3) Listen veralten (kein Update-Kanal ohne
  Netz). (4) Datenschutz: Domains im Netzprotokoll sind sensibel; E-14 (≤ 7 Tage) bleibt. (5) Ereignis über bestehende
  Art `APP_AUFFAELLIG` (Befund `ioc`), keine neue Art; Konsist „kein Netzcode“ bleibt gewahrt.
- **Priorität:** **mittel** (hoher Nutzen für die Stalking-Zielgruppe, aber größter Aufwand).

### F7 – Play-Protect-/Paketverifizierer-Wächter

- **Befund [B]:** `grep package_verifier|Play Protect|verify_apps` leer. `unknown_sources` und der Install-Quellen-Wächter
  existieren, die Prüfung durch den Verifizierer aber nicht.
- **Nutzen:** Meldung, wenn der Paketverifizierer/Play Protect abgeschaltet wird (`package_verifier_enable`,
  `package_verifier_user_consent`, `verifier_verify_adb_installs`).
- **Bedrohung:** Stalkerware-Anleitungen verlangen als ersten Schritt „Play Protect ausschalten“.
- **Machbarkeit:** `Settings.Global` ist für Apps lesbar; Schlüsselnamen sind versteckt/GMS-abhängig [V]. **Setzen**
  per DPM nicht möglich (`setGlobalSetting` kennt diese Schlüssel nicht; GMS-Managed-Config ist nur in der AMAPI
  dokumentiert, [V]). Also reiner Beobachter.
- **Aufwand:** S.
- **Risiken/Konflikte:** Ohne GMS (GrapheneOS) „nicht lesbar“ – darf nie Alarm sein (Fakten unlesbar ≠ Befund, siehe
  W-07 im Bericht). Neuer `Waechter`; Ereignis: `KENNUNG_GEAENDERT` oder `SOLL_ABWEICHUNG` wiederverwenden ist
  unsauber → vermutlich neue Art. Kein Eingriff möglich, der Nutzer muss selbst reagieren → Nutzen begrenzt.
- **Priorität:** **niedrig–mittel.**

### F8 – Credential-Manager-Freigabeliste (`setCredentialManagerPolicy`)

- **Befund [B]:** `grep CredentialManagerPolicy|PackagePolicy` ohne Treffer. `accessibility_ime_allowlist` deckt
  Bedienungshilfen und Tastaturen; der Autofill-Dienst wird nur beobachtet (Wächter #4).
- **Nutzen:** Passwörter/Passkeys nur über freigegebene Anbieter (z. B. Google, Bitwarden).
- **Bedrohung:** Eine Phishing-/Stalkerware-App als Credential-Provider oder Autofill-Ziel liest Passkeys und
  Passwörter; heute nur gemeldet, nicht verhindert.
- **Machbarkeit:** `DevicePolicyManager.setCredentialManagerPolicy(admin, PackagePolicy)` und
  `getCredentialManagerPolicy` (API 34, DO/PO; Allow- oder Blocklist, `null` = ungesteuert). Min-API 35 ok. [V]
  Verhalten der Anbieter-Auflösung auf dem Core-M6 und die Rücklese als aufgelöste Policy (Fremdquellen).
- **Aufwand:** M.
- **Risiken/Konflikte:** Wertabhängig wie `eingabeFreigabe`: Liste im Soll, PIN je Änderung. **Aussperrgefahr**
  (Konten/Passkeys), nicht Geräte-Aussperrung: Prüfstellenregel L4 sollte die aktive Passwort-/Passkey-App einschließen
  (analog „aktive IME in der Liste“). Neue ID Festung (Experte 20/20) mit Nutzerentscheidung. Rollback muss
  Vorzustand wiederherstellen (siehe C-02 im Bericht – gleiches Fehlerbild vermeiden). Rücklese vs. Policy anderer
  Quellen (C-09).
- **Priorität:** **mittel.**

### F9 – Lockerungs-Karenz (Time-Lock) für Hochrisiko-Lockerungen

- **Befund [B]:** Jede Lockerung wirkt sofort nach frischem PIN (`Nachweisstelle`, Herkunft OBERFLAECHE); die
  `PinBremse` begrenzt nur Fehlversuche. Keine Karenz-/Verzögerungslogik (`grep Karenz|Abkühl|Cooling` leer).
- **Nutzen:** Lockerungen bestimmter IDs (z. B. `debugging`, `unknown_sources`, `install_apps`, `factory_reset`,
  `security_logging`, `self_protection`) werden erst nach einer Frist (z. B. 6–24 h) wirksam und sind in der Zwischenzeit
  per Meldung sichtbar und abbrechbar.
- **Bedrohung:** Angreifer **kennt die PIN** (Partner, Schulterblick, Zwang): heute kann er in einer Minute die Härtung
  abbauen; der Wächter meldet es erst danach. Deckt die Vigil-eigene Nachweisgrenze, die der Bericht nicht berührt (P-09
  betrifft nur die Bremse).
- **Machbarkeit:** App-Logik auf der Termin-Infrastruktur aus F1 (nicht exakte Alarme, Laufuhr, Termin-Selbstheilung);
  Meldung über bestehenden Melder; Abbruch per PIN. Kein DPM, Min-API n/a.
- **Aufwand:** M–L.
- **Risiken/Konflikte:** **Verletzt Sicherheitsinvariante 6** („Lockerungen bleiben mit PIN immer möglich“) –
  nur mit ausdrücklicher Konzeptänderung. Aussperr-Rückweg: Karenz darf nie ID-Gruppen betreffen, die das
  Trio L1/L2 retten (Wiederherstellung, Export, Codes), und braucht einen Notweg (Recovery-Codes?) – sonst fail-closed
  in die falsche Richtung. Konflikt mit Gerätetest-Praxis (adb). Mehrere gleichzeitige Karenzaufträge, Uhrenmodell,
  UI-Zustand „ausstehend“ im Soll-Modell (`Soll.offen` nur für Verschärfungen gedacht).
- **Priorität:** **mittel**, hängt an einer Nutzerentscheidung (Invariante 6).

### F10 – WLAN-SSID-Freigabe/-Sperre (`setWifiSsidPolicy`)

- **Befund [B]:** `grep WifiSsidPolicy` leer; vorhanden sind `wifi_min_security` (Mindestsicherheitsstufe) und
  `wifi_state` (Schalter), nicht die Netzauswahl.
- **Nutzen:** Zusatz „Unterwegs“/Festung: nur eigene Netze (Allowlist) bzw. bekannte Köder-SSIDs sperren (Denylist).
- **Bedrohung:** Evil-Twin-/Köder-AP, Fremdhand fügt ein Netz hinzu, um Datenverkehr umzuleiten (kombiniert mit
  Nutzer-CA, DNS). Mit WPA2/3-PSK ist ein Evil Twin ohne Schlüssel ohnehin schwach; Wirkung daher begrenzt.
- **Machbarkeit:** `DevicePolicyManager.setWifiSsidPolicy(WifiSsidPolicy)`, API 33, DO/PO; Rücklese per
  `getWifiSsidPolicy`. Min-API 35 ok. [V] Wirkung auf bereits gespeicherte Netze und Hotspots.
- **Aufwand:** M.
- **Risiken/Konflikte:** SSID ist spoofbar (kein Authentizitätsnachweis); **Aussperrgefahr** (keine Verbindung am
  Reiseziel, Captive Portal) – analog zur Netzweg-Regel L5 nur mit gesichertem Mobilfunk-Datenweg zulassen (neue
  Prüfstellenregel). Wertabhängig (Liste im Soll, `werteMitPin`). Neue ID außerhalb Experte. Wechselwirkung mit F-03/W-15
  (Funk bei Sperre) und `wifi_min_security`.
- **Priorität:** **niedrig.**

---

## 4. Rangfolge (Aufwand gegen Wirkung)

| Rang | Feature | Aufwand | Priorität | Braucht Nutzerentscheidung |
|---|---|---|---|---|
| 1 | F2 Trust Agents sperren | S | hoch | neue ID |
| 2 | F1 Befristete Lockerung | M | hoch | nein (Konzept-konform) |
| 3 | F3 Patch-/Update-Wächter | S–M | mittel–hoch | evtl. neue Art |
| 4 | F5 BT-Kopplungs-Wächter | S–M | mittel | nein (bestehende Art) |
| 5 | F4 Aufnahme-Wächter | M | mittel | neue Art |
| 6 | F8 Credential-Manager-Liste | M | mittel | neue ID |
| 7 | F6 IOC-Import | M–L | mittel | E-7-Abgrenzung |
| 8 | F9 Lockerungs-Karenz | M–L | mittel | Invariante 6 |
| 9 | F7 Play-Protect-Wächter | S | niedrig–mittel | neue Art |
| 10 | F10 SSID-Policy | M | niedrig | neue ID |

Gruppierung nach Änderungspfad: F2/F8/F10 sind Katalog-Features (Maßnahme + Rücklesen + Prüfstelle + Texte);
F3/F4/F5/F7 sind reine Wächter (Leser in `:waechter`, kein DPM-Setter); F1/F9 sind Auftrags-/Termin-Features im Kern;
F6 ist ein Daten-Import mit Wächter.

**Geprüft und bewusst nicht aufgenommen:** Fremdhand-Foto bei Fehlversuch (Kamera im Hintergrund seit Android 11
nicht zuverlässig; Sensorrechte seit Android 12 nicht still gewährbar, Datenschutz); SMS-Alarm an Vertrauensnummer
(`SEND_SMS` ist neues gefährliches Recht, Kosten/Ortsleck, widerspricht „keine Fernkanäle“); Common-Criteria-Modus
`setCommonCriteriaModeEnabled` (API 30, DO; Wirkung plattformabhängig und hier nicht belegt – erst messen);
Export-Verschlüsselung (bricht den schlüssellosen Offline-Prüfer V-03); Hotspot-Wiederherstellung (V-3 im Bericht).

---

## 5. Halb fertige bzw. lückenhafte vorhandene Funktionen

| Nr | Funktion | Zustand [B] | Quelle |
|---|---|---|---|
| H1 | Bootzustand (`verifiedBootState`, `deviceLocked`) | wird aus der Attestierung des Protokollschlüssels gelesen und gespeichert, aber ausdrücklich nur „Info“; kein Wächter, keine Meldung, kein Wochenbericht-Eintrag. Wert ist nur zum Erzeugungszeitpunkt des Schlüssels gültig (Bootloader-Entsperrung löscht ohnehin die Daten). | `Attestierung.kt:116`, `Attestierungsablage.kt:44` |
| H2 | Netzprotokoll | wird gesammelt und angezeigt, kein Auswerter, keine Ereignisse; Abruf am Emulator unbelegt (~1200 Ereignisse/Stapel). Basis für F6. | `Netzprotokoll.kt`, STAND Offen 15 |
| H3 | `transferOwnership`-Übernahme (M9) | `support-transfer-ownership`, Receiver reiht Signal ein, `Auftrag.Uebernahme` existiert; Verdrahtung Signal ⇒ Auftrag und Protokollzeile fehlen; Emulator-Karte V-M9-01 offen (= C-14 im Bericht). | STAND „Nächste Schritte“, `Auftrag.kt:37` |
| H4 | Erweiterter Schutz (Advanced Protection, Android 16) | nur Anzeige auf der Info-Seite; keine Meldung bei Wechsel, kein Abgleich mit `DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY`/`cellular_2g` (System-Entität setzt Restriktionen, Vigil-Rücklese trennt „eigene“ nicht von „effektiver“). | `ErweiterterSchutz.kt`, `InfoSeite.kt` |
| H5 | #16 Auto-Revoke | nur Zustand der Systemfunktion; für fremde Apps nicht lesbar („nicht lesbar“ mit Erklärung), Zero-Trust-Freigabeliste überlebt Deinstallation. | STAND Offen 10 |
| H6 | NTP / `auto_time` | NTP bewusst pausiert, kein Code; `auto_time` API 35 hat ungeklärten Befund B2 (`ruecklesen auto_time` ohne Logzeile am Core-M6). Alte `setAutoTimeRequired`-Pfad API 35 ist Kompromiss. | STAND Offen 21, Gerätetest AUTOTIME |
| H7 | Organisationsname/Sperrbildschirm-Text (0.9.7) | umgesetzt, aber nur mit Fake-DPM getestet; Rücklesewert, `null` vs. leer, OEM-Kürzung und Anzeige am Gerät ungeprüft; `setOrganizationColor` bewusst nicht umgesetzt. | STAND „Nächste Schritte“ |
| H8 | Bericht-Umsetzung 0.9.7+ (P-01…P-15, W-01, W-15, V-1/V-2/V-6) | im Code und mit Unit-Tests, **am Gerät nicht geprüft** (Hotspot, 10-s-Nachprüfung, USB-AOA-Neustart). | `CHANGELOG.md` „Unveröffentlicht“ |
| H9 | Wiederherstellungs-/Release-Kette | E-9-Widerspruch (Schlüssel offen vs. erledigt) ungeklärt; `~/.vigil-keys` nicht prüfbar; Release-Signatur-Selbstprüfung hängt daran. | STAND Kopf, Offen 17 |
| H10 | Wächter-Zusammenspiel „Zero-Trust-Freigabe“ | Freigabeliste nach Paketname (W-10), überlebt Deinstallation – im Bericht, hier nur als Verweis. | `Paketpfad.kt` |
| H11 | Debug-/Probe-Builds | PIN-Bypass nur organisatorisch, nicht technisch ausgeschlossen (C-15) – im Bericht, nur Verweis. | `FrischePin.kt` |
| H12 | Kachel „Neustart“ und USB | nur 3 Kacheln; keine Kachel für Diebstahl-Sperre/„Funk aus“ (Alltagsbedienung nur in der App). Kein Mangel, aber Lücke gegenüber dem Warden-Funktionsumfang. | `Kachelschalter.kt` |
| H13 | Selbstupdate | nur Datei/SAF, kein Hinweis auf neue Version (kein Netz, bewusst); Ablauf nur am Emulator vollständig getestet, Core-M6 teilweise. | STAND M7 |

Hinweis zur Zählung: H10/H11 stehen bereits im Bericht (W-10, C-15) und sind nur der Vollständigkeit halber genannt.
Neu gegenüber `bericht.md` sind H1, H2 (als Funktionslücke), H4, H5 (teilweise), H7, H12.
