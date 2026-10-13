# Gerätetest Vigil 0.9.6 – API-35-Fix `auto_time`: Schalter „Automatische Einstellung“ entsperrt – live Core-M6 + Emulator am 11.10.2026 – GRÜN, keine Code-Fehler, ein gerätegebundener ROM-Befund (B1) + ein Debug-Befund (B2)

Ziel: den API-35-Fix für `auto_time` (Offen 21 alt, Befund mittel: „aus“ war eine No-Op
(`ZeitSchalter.schalten`: `if (!an) return`), `setAutoTimeEnabled(admin, true)` sperrte den Schalter
„Automatische Einstellung“ dauerhaft) **live auf beiden Geräten** testen, die beide Android 15 / API 35
laufen: Fix-Zyklus an/aus über den Debug-Pfad (`AenderungDebugReceiver setzen`), UI-Schalter in den
Datumseinstellungen (entsperrt + umschaltbar), Werte-Freiheit (`settings global auto_time` ohne
Rest-Policy) und Soll-Abgleich. HEAD `bd4c6e0` + Arbeitsbaum (Fix in
`geraet/.../AndroidDpmZugriff.kt`, Version bump `app/build.gradle.kts`); die getestete APK ist der
Gate-Build (vc 19, `tools/pruefen.sh` grün, `pruefen-api35fix.log`):

| Datei | SHA-256 | Paket / versionCode |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` (Gate-Lauf, grün) | `3dc7ff719ff8a88e066975c0a77927d76d7ebe0222fc66059be663562343df79` | `de.ble1st.vigil` **19** / `0.9.6` (debug-signiert) |

Geräte: **Core-M6** (`a753g9frcn73sdv020a`, Android 15 / API 35, Crosscall-ROM, Device Owner, kein
root, Geräte-PIN [Test-PIN], Vigil-PIN [Test-PIN]; vor dem Test vc 18, nach `install -r` vc 19, DO erhalten,
Boot-Abgleich nach App-Update: 9 Schritte, 0 gescheitert, Protokoll intakt; `ntp_server` leer) und
**Emulator** `emulator-5556` (AVD `vigil-api35`, Android 15 / API 35 `google_apis` x86_64, stock AOSP,
englische UI, Device Owner, adb root; vor dem Test vc 18 / 0.9.5, nach `install -r` vc 19 / 0.9.6,
DO erhalten, `versionCode=19 versionName=0.9.6` bestätigt).

Verbote nicht berührt: kein `pm uninstall/clear` von Vigil, kein `rm`, kein `locksettings`, kein
Werksreset, kein `git stash`, keine `dpm`-Shell-Befehle (Richtlinien nur über
`AenderungDebugReceiver setzen`), kein Zugriff auf `~/.vigil-keys`, nichts an Warden, keine
`sudo`-/iptables-Regeln auf der Workstation. **Test-Aktionen (reversibel, zurückgesetzt):** Core-M6
– `settings put global auto_time 0/1` (Force-Test, Endzustand 1), `settings put system
screen_off_timeout 600000` während des Entsperrens (zurück auf 30000), `svc power stayon true/false`
(während des Tests an, danach aus), `input keyevent`/`input tap` (Bildschirm wecken, PIN, Schalter);
`settings get global ntp_server` blieb leer (unverändert). Emulator – `install -r` der Debug-APK
(gleiche Signatur, DO erhalten), `am start` Datumseinstellungen, UI-Taps am Schalter (Endzustand
`auto_time=1`).

Debug-Abkürzungen: `M=./m6.sh …` (Core-M6), `E=./emu.sh …` (Emulator), `S=adb -s <serial> shell`.
UI-Hilfen (Scratchpad, nicht im Repo): `m6pin.py`/`m6finish.py` (Entsperren per Keyevents +
Eingabe-Submit), `m6autotime.py`/`m6toggle.py`/`emuautotime.py` (Schalter finden, tappen, Zustand
+ `settings global auto_time` lesen).

## Ergebnis je Prüfung

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Core-M6: Fix-Zyklus an | grün | 20:50:01 `setzen auto_time ziel=true … AUSGEFUEHRT … schritte=[auto_time an GESETZT ist=true]` |
| Core-M6: Fix-Zyklus aus (Fix-Pfad) | grün | 20:50:09 `setzen auto_time ziel=false … BRAUCHT_FRISCHE_PIN → AUSGEFUEHRT … schritte=[auto_time aus GESETZT ist=false]` – `setAutoTimeRequired(admin, false)` statt No-Op |
| Core-M6: Schalter entsperrt | grün | Datumseinstellungen (deutsch): `Switch 'Automatische Einstellung' enabled=true` (mit vc 18: gesperrt, Tap wirkungslos); Tap flippt `checked` true→false→true, Position (474,409)-(552,481) |
| Core-M6: keine Rest-Policy | grün | Force-Test: `settings put global auto_time 0` hält (t+1s=0, t+3s=0); wieder `1` (t+1s=1) – der Wert ist frei schreibbar, nichts zwingt ihn zurück |
| Core-M6: Soll-Abgleich | grün | 21:15:07 + 21:23:20 `abgleich [16 IDs]: AUSGEFUEHRT sollBestaetigt=true abbruch=null schritte=[]` (`auto_time` nicht in der aktiven Soll, da „aus“) |
| Core-M6: PIN/Gerät | grün | Geräte-PIN [Test-PIN] bestätigt (Keyevents + Eingabe-Submit, kein Fehlversuch); `fakten`: `codesUebrig=5`, `pinGesetzt=true`; `screen_off_timeout` wieder 30000, `svc power stayon false` |
| Emulator: install vc 19 | grün | `install -r` → `Success`; `versionCode=19 versionName=0.9.6`; DO erhalten (`Device Owner: admin=ComponentInfo{de.ble1st.vigil/…VigilDeviceAdminReceiver}`) |
| Emulator: Zyklus an | grün | 21:44:42 `setzen auto_time ziel=true … AUSGEFUEHRT … schritte=[auto_time an GESETZT ist=true]` |
| Emulator: ruecklesen auto_time | grün | 21:44:42/21:44:46 `ruecklesen auto_time: ist=true unterstuetzt=true imSoll=true offen=false deviceOwner=true` – **loggt am Emulator** (Gegensatz M6, Befund B2) |
| Emulator: ruecklesen auto_time_zone | grün | 21:44:50 `ruecklesen auto_time_zone: ist=false unterstuetzt=true imSoll=false` |
| Emulator: Zyklus aus (Fix-Pfad) | grün | 21:44:53 `setzen auto_time ziel=false … BRAUCHT_FRISCHE_PIN → AUSGEFUEHRT … schritte=[auto_time aus GESETZT ist=false]` |
| Emulator: UI-Schalter | grün | `Set time automatically` `enabled=true`; Tap 1 → `settings global auto_time = 0` + `checked=false`; Tap 2 → `auto_time = 1` + `checked=true` – **UI schreibt den Global-Wert** (stock AOSP; Gegensatz M6, Befund B1) |
| Emulator: Endzustand | grün | `auto_time=1`; 21:45:11 `abgleich [14 IDs]: AUSGEFUEHRT sollBestaetigt=true schritte=[]`; 0 ANR, 0 FATAL |
| App-Gesundheit (beide Geräte) | grün | 0 ANR, 0 Absturz; Empfänger antworten (`fakten`, `abgleich`, `gesundheit`, `waechter zustand` am M6; `fakten`, `ruecklesen`, `abgleich` am Emulator) |

## Befunde

- **B1 – Core-M6 ROM-Quirk: UI-Schalter schreibt `auto_time` nicht (gerätegebunden, nicht Vigil).**
  Auf dem M6 flippt der Schalter sichtbar (`checked` true→false→true), aber `settings global
  auto_time` bleibt 1 (zweimal gemessen: nach 0,5 s und 2,5 s). Derselbe Test am Emulator (stock AOSP,
  API 35) schreibt den Wert korrekt (1→0→1). Der Shell-Schreibzugriff hält auf dem M6 (Force-Test) –
  es gibt keine Rest-Policy. Schluss: die Crosscall-Settings-App persistiert den Toggle nicht; Vigil
  ist nicht betroffen (die Policy ist nachweislich aufgehoben, der Wert frei wählbar). Am M6 lässt sich
  der Wert derzeit per Shell setzen (`settings put global auto_time 0`).
- **B2 – `ruecklesen auto_time` am Core-M6 ohne Logzeile (Debug-Pfad, M6-seitig).** Vier Broadcasts
  (`--es id auto_time`, Wartezeit 3–15 s) lieferten weder eine I- noch eine E-Zeile; andere IDs am M6
  (`dhcp_hostname`, `credentials`), `fakten` und `abgleich` loggen sofort. Am Emulator loggt derselbe
  Befehl (`ist=true …`), ebenso `auto_time_zone`. App-seitig funktioniert der Pfad – der Ist-Wert am
  M6 ist über den Setzen-Zyklus (`ist=false` nach „aus“) und den Force-Test corroboriert. Ursache
  geräte-/ROM-seitig vermutet (Crosscall-DPM-Service); kein Produktiv-Pfad betroffen (Wächter-Ablesung
  am Emulator belegt). Offen: bei Android 16 auf dem M6 erneut prüfen.
- **B3 – Core-M6 Bildschirmschlaf nach 10 s (Test-Rahmen, kein App-Befund).**
  `mUserActivityTimeoutOverrideFromWindowManager=10000`: Der Bildschirm schläft 10 s nach der letzten
  Eingabe wieder ein (Keyguard aktiv), `svc power stayon` greift nicht. Folge für den Test: Entsperren
  per Power-Key + Keyevents (PIN [Test-PIN]) + Eingabe-Submit; das erste Keyevent-Batch verlor das Submit an
  den Schlaf (Pad zeigte 4 Punkte, Eingabe-Tap schloss ab). `screen_off_timeout` am Ende wieder 30000.

## Abgrenzung

- Der 24h-Kontroll-Tap am M6 wurde auf Nutzer-Anweisung nicht durchgeführt („kein 24 std test“).
- NTP ist nicht Teil dieses Tests (Offen 21 auskommentiert, wartet auf Android 16 auf dem Core-M6;
  verifiziert: kein NTP-Code im Repo, keine Aufrufstelle; M6 `ntp_server` leer).
- `auto_time_zone` (V-07) wurde nur lesend gegengeprüft (Emulator `ist=false`), nicht geschaltet.
- Der Wächter-Pfad mit `auto_time` **im Soll** wurde nicht erneut durchlaufen (Soll ist „aus“); der
  Setzen-Zyklus, der Abgleich und (am Emulator) `ruecklesen` belegen den Pfad.
- Organisationsname/Sperrbildschirm-Text ist nicht Teil dieses Tests (Recherche in STAND.md Offen 22).
