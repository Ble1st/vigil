# Gerätetest Vigil M2 am Emulator (08.10.2026) – V-M2-02 und V-M2-03 GRÜN, V-M2-01 GRÜN mit Hinweis

Gerät `emulator-5556`, AVD `vigil-api35` (Android 15 / API 35 `google_apis` x86_64), headless, gestartet mit
`tools/emulator.sh reset` (Snapshot `vigil-do-basis`, Stand M0). Commit `e2351bd` (Branch main).
Geprüft wurde die vorhandene Debug-APK `app/build/outputs/apk/debug/app-debug.apk` (31 854 962 Byte, Datei vom 08.10. 02:02,
nicht neu gebaut), SHA-256 `a2399b75675f23d9fbdb5e7df48a8bb5fd52c96c4d041aba4920630ff3ccefa8`.
`aapt dump badging`: `versionCode='3' versionName='0.3.0'`, `targetSdkVersion='37'`.
Warden-Emulator (5554) lief nicht und wurde nicht angefasst. Keine Screenshots, Dumps oder APKs im Repo.

## Karten

| Karte | Ergebnis | Kurzbeleg |
|---|---|---|
| V-M2-02 Restriktion setzen/rücklesen | grün | 5 IDs an/aus (`usb_file_transfer`, `keyguard_disable_secure_camera`, `camera_dpm`, `forensik_schutz`, `dhcp_hostname`): an `AUSGEFUEHRT … GESETZT ist=true`, aus erst `BRAUCHT_FRISCHE_PIN`, dann `AUSGEFUEHRT … ist=false`; `dumpsys` bestätigt Restriktion bzw. Keyguard-Bit; `abgleich` `AUSGEFUEHRT schritte=[]` |
| V-M2-03 unlesbarer Fakt ⇒ Verweigern | grün | `systemImes` und `alle` ⇒ `VERWEIGERT codes=[FAKTEN_UNLESBAR]`, `ist=false`; Gegenprobe `usb_file_transfer` mit `unlesbar alle` ⇒ `AUSGEFUEHRT` |
| V-M2-01 Kette nach `emu kill` | grün mit Hinweis | 3 harte Kills, Neustart ohne Snapshot-Laden, jedes Mal `Intakt → Intakt`, `pruefen` nie `Bruch`; der Zustand `Abbruch` wurde am Gerät **nicht getroffen** (siehe Hinweis) |

## Vorbereitung

1. `tools/emulator.sh reset` ⇒ `Boot fertig.` nach 6 s. Installation `install -r` ⇒ `Performing Streamed Install` / `Success`.
2. `dumpsys device_policy`: `Device Owner:` / `admin=ComponentInfo{de.ble1st.vigil/de.ble1st.vigil.VigilDeviceAdminReceiver}` /
   `package=de.ble1st.vigil` / `isOrganizationOwnedDevice=true`. `dumpsys package`: `versionCode=3 minSdk=35 targetSdk=37`, `versionName=0.3.0`.
3. Start (`am start`, 10 s): `Vigil: Protokoll beim Start: Intakt(zeilen=0) → Intakt(zeilen=0)` und
   `Vigil: Prüfstellen-Selbsttest bestanden (Protokoll geschrieben)`.

## V-M2-02 Belege (Befehle am `AenderungDebugReceiver`, Ausgabe aus `logcat -s VigilDebug:I`)

- `fakten`: `zustand: deviceOwner=true afu=true anrufAktiv=false boot=1 konten=0 usbAbschaltbar=true selbstupdateSessions=0 selbsttest=true`
  (Fakten u. a. `aktiveIme=com.google.android.inputmethod.latin`, `imeAllowlist=[…latin, …tts]`, `pinGesetzt=false`, `frpKonten=0`).
- `usb_file_transfer` an: `versuch=1: AUSGEFUEHRT sollBestaetigt=true abbruch=null schritte=[usb_file_transfer an GESETZT ist=true]`;
  `ruecklesen usb_file_transfer: ist=true unterstuetzt=true imSoll=true offen=false deviceOwner=true`.
  Gegenprobe `dumpsys device_policy` (unter „Global Policies“): `UserRestrictionPolicyKey userRestriction_no_usb_file_transfer` …
  `BooleanPolicyValue { mValue= true }`, `EnforcingAdmin { mPackageName= de.ble1st.vigil … }`.
  (Der Suchbegriff „user restrictions“ aus dem Auftrag liefert auf API 35 keine Zeile; die Restriktion steht als
  `UserRestrictionPolicyKey userRestriction_…` unter „Global Policies“.)
- `usb_file_transfer` aus: `versuch=1: BRAUCHT_FRISCHE_PIN ids=[usb_file_transfer]`, dann
  `versuch=2: AUSGEFUEHRT … schritte=[usb_file_transfer aus GESETZT ist=false]`, `ruecklesen … ist=false imSoll=false offen=false`.
  `dumpsys` danach: „Global Policies:“ leer.
- `keyguard_disable_secure_camera` an/aus: `GESETZT ist=true` / `BRAUCHT_FRISCHE_PIN` → `GESETZT ist=false`; `dumpsys`: `disabledKeyguardFeatures=2`
  (an), `disabledKeyguardFeatures=0` (aus).
- `camera_dpm` an/aus: `GESETZT ist=true` / `BRAUCHT_FRISCHE_PIN` → `GESETZT ist=false`; `dumpsys` während „an“: `userRestriction_no_camera` unter
  „Global Policies“ (das Auftauchen von `disable-camera` im Dump ist nur die Liste der Admin-Berechtigungen).
- `forensik_schutz` (App-Logik, Gerätemerker) an/aus: `GESETZT ist=true` / `BRAUCHT_FRISCHE_PIN` → `GESETZT ist=false`.
- `dhcp_hostname` an: `AUSGEFUEHRT … schritte=[dhcp_hostname an GESETZT ist=true]` (Rückruf kam binnen 2 s, nicht `UNLESBAR`, nicht `ABWEICHUNG`);
  aus: `BRAUCHT_FRISCHE_PIN` → `GESETZT ist=false`.
- `abgleich`: `abgleich []: AUSGEFUEHRT sollBestaetigt=true abbruch=null schritte=[]` (nichts weicht ab).

## V-M2-03 Belege

- `setzen accessibility_ime_allowlist true --es unlesbar systemImes`: `versuch=1: VERWEIGERT codes=[FAKTEN_UNLESBAR] grund=Prüfstelle verweigert`;
  `ruecklesen accessibility_ime_allowlist: ist=false unterstuetzt=true imSoll=false offen=false deviceOwner=true`.
- Dasselbe mit `--es unlesbar alle`: `VERWEIGERT codes=[FAKTEN_UNLESBAR] grund=Fakten nicht lesbar`; `ruecklesen … ist=false imSoll=false`.
- Gegenprobe `usb_file_transfer true --es unlesbar alle`: `versuch=1: AUSGEFUEHRT sollBestaetigt=true … usb_file_transfer an GESETZT ist=true`
  (keine Regel braucht Fakten); danach `ziel false`: `BRAUCHT_FRISCHE_PIN` → `AUSGEFUEHRT … aus GESETZT ist=false`.

## V-M2-01 Belege

Ablauf je Versuch: `logcat -c`, `anhaengen --ei anzahl 2000 --ei pause_ms 5` im Hintergrund (der `am broadcast` blockiert bis zum Ende
der Schreibfolge, daher im Hintergrund abgesetzt), `adb emu kill`, `tools/emulator.sh start` (Kaltstart ohne Snapshot-Laden), `am start`.

| Versuch | Kill | Start nach Neustart (`Vigil`-Zeile) | `pruefen` danach |
|---|---|---|---|
| 1 | nach Ende der Folge (Fehlgriff, Aufruf war noch synchron; `anhaengen: fertig ok=2000/2000 zeilen=2044 kopf=2044`) | `Protokoll beim Start: Intakt(zeilen=2044) → Intakt(zeilen=2044)` | `befund=Intakt(zeilen=2045) zeilen=2045 kopf=2045 bytes=469997` |
| 2 | 4 s nach Beginn, mitten in der Folge | `Protokoll beim Start: Intakt(zeilen=2043) → Intakt(zeilen=2043)` | `befund=Intakt(zeilen=2044) zeilen=2044 kopf=2145 bytes=459889` |
| 3 | 1,5 s nach Beginn | `Protokoll beim Start: Intakt(zeilen=2091) → Intakt(zeilen=2091)` | `befund=Intakt(zeilen=2092) zeilen=2092 kopf=2193 bytes=470601` |

- Nie `Bruch`. Danach folgte jedes Mal `Prüfstellen-Selbsttest bestanden (Protokoll geschrieben)`.
- Schlüssel: `--es befehl schluessel` ⇒ `schluessel: vigil_protokoll_mac stufe=SOFTWARE` (siehe Befund 2).
- Hinweis: Der Zustand `Abbruch(…)` konnte in drei Versuchen nicht erzeugt werden; die Karte verlangt für diesen Fall „grün mit Hinweis“.
  Ein Kill zwischen Zeilen traf also immer ein konsistentes Protokoll. Der Abbruchpfad ist damit am Gerät nicht belegt; er bleibt durch die
  Eigenschaften PD1/PD2 (Abschneiden an beliebiger Byte-Position ⇒ ABBRUCH oder INTAKT, nie BRUCH) in den Unit-Tests belegt.
- Bei Versuch 2 und 3 liegt `kopf` über `zeilen` (2145 gegenüber 2044, 2193 gegenüber 2092): erwartet, da die Regelkürzung ab 2 100 auf
  2 000 Zeilen kürzt, die Laufnummer im Kopf aber weiterzählt (Versuch 1 vor jeder Kürzung: gleich).

## Abschluss

- Alle gesetzten IDs sind wieder aus. `dumpsys device_policy` am Ende: „Local Policies: User 0“ nur noch Schlüssel `userRestriction_no_usb_file_transfer` und
  `userRestriction_no_camera` mit `Per-admin Policy: null` / `Resolved Policy (MostRestrictive): null`, „Global Policies:“ leer,
  `disabledKeyguardFeatures=0`, kein `mValue= true`.
- `logcat -d -b crash` leer (0 Byte). `input keyevent HOME`. Kein Snapshot gesichert. `tools/emulator.sh stop` ⇒ `OK: killing emulator`.

## Beobachtungen

- Der Emulator war nach `start` sehr langsam (Load Average über 30 in der ersten Minute); die `Vigil`-Startzeilen erscheinen daher
  erst 5 bis 20 s nach Boot. Nach dem Boot startet der Prozess selbst (Device Admin), die Startzeilen stehen dann schon im Puffer; ein
  `logcat -c` vor `am start` entfernt sie (so beim ersten Neustart geschehen, daher dort keine Startzeile; `pruefen` wurde stattdessen abgefragt).
- `am broadcast` an die Debug-Empfänger ist synchron (wartet bis zum Ende, bei `anhaengen` ca. 10 s).
- Nach `emu kill` und Kaltstart ohne Snapshot bleibt der Zustand der App-Daten erhalten (Protokoll 2 044 Zeilen).

## Befunde für den nächsten Opus-Durchlauf

1. **Abbruch am Gerät nicht belegt.** `fsync` je Zeile und atomarer Kopf lassen dem Kill kaum ein Fenster. Vorschlag für V-M2-01-Wiederholung
   in M3/M4: Debug-Befehl `anhaengen` mit Modus „Kopf überspringen“ oder ein Haltepunkt zwischen Zeile und Kopf (nur Debug), damit der Abbruch gezielt
   erzeugt und beim nächsten Start belegt werden kann.
2. **`schluessel` meldet `stufe=SOFTWARE`** für `vigil_protokoll_mac` am Emulator (erwartet war TEE oder STRONGBOX). Am Emulator plausibel
   (keine Hardware-Keymint), muss aber am Core-M6 geprüft werden; Entscheidung, ob `SOFTWARE` dort als Ausfall/Hinweis gilt (E-28/E-35), steht noch aus.
   Der Befehl nennt nur den Protokollschlüssel; `vigil_pin_pfeffer` fehlt in der Ausgabe.
3. STAND.md nennt für die Gegenprobe `grep no_usb_file_transfer`; funktioniert, ist aber ohne `-A` nur ein Treffer im „Local Policies“-Block (Wert `null`)
   und im „Global Policies“-Block (Wert `true`). Besser: `dumpsys device_policy | grep -A6 "Global Policies"`.
4. Nicht geprüft (nicht Teil der Karten): Oberfläche (unverändert Platzhalter), `Abbruch → Zustandszeile „Schreiben unterbrochen“`,
   PIN-Ablauf mit echter Eingabe (der Debug-Empfänger simuliert die PIN, Zeile `versuch=2`).

Verbote eingehalten: keine ID aus der Liste „Nie am Emulator setzen“, kein `rm`, `pm clear/uninstall`, `dpm remove-active-admin`, Werksreset, `bmgr`,
`locksettings`, kein Notruf/Dialer, kein Gradle-Aufruf, nichts an Warden. Verändert wurden nur die installierte Vigil-Version im Emulator
(Snapshot unverändert), die temporär gesetzten und zurückgenommenen Restriktionen und das App-Protokoll im Emulator.
