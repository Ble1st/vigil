# Changelog-Teil `automatik` (Branch `f/automatik`, 16.10.2026)

## 1. CHANGELOG-Absätze (für „## Unveröffentlicht nach 0.9.8“)

- **Kamera bei Sperre abschalten (Automatik, Zugabe zur Diebstahl-Sperre):** neuer Automatik-Wert
  `kameraBeiSperre` (Standard aus, Seite Automatik → Diebstahl-Sperre, Ändern mit PIN wie „Mikrofon bei Sperre“,
  gespeichert in `werte.json`; ältere Dateien ohne Feld ⇒ aus). Solange die Diebstahl-Sperre steht (Display aus bei
  gesperrtem Gerät, nach der Keyguard-Nachprüfung, Boot fail-closed), schaltet Vigil die Kamera global ab
  (`setCameraDisabled`) und beim Entsperren wieder an (`kern/automatik/Kamerasperre`). Ziel ist die Katalog-ID
  `camera_dpm` als **Laufzeitwirkung** mit Besitzer Diebstahl-Sperre – der Soll ändert sich nie. Steht `camera_dpm`
  („Kamera sperren“) im Soll, erzeugt der Automat keinen Befehl, und der Laufzeitpfad nimmt die Soll-Kamera nie
  zurück (er gibt höchstens den Besitz ab). Der Soll-Abgleich (6-h-Lauf, Boot-Abgleich) bewertet besitz-bewusst wie
  bei `usb_file_transfer` der USB-Auto-Sperre: die temporär abgeschaltete Kamera ist weder „zuviel“ noch abweichend,
  und der Abgleich schaltet ohnehin nur Soll-IDs ein. Fehlerbild wie beim Mikrofon: ein nicht wirksames Abschalten
  ist nur eine Abweichungszeile im Protokoll, ein gescheitertes Wiedereinschalten ein Ausfall (Warnung) und wird im
  nächsten Lauf (Display an/aus, Nachprüfung, 6-h-Takt) wiederholt. Kein Anruf-Bezug: Videotelefonie am
  Sperrbildschirm ist kein Ziel (dokumentiert im Hinweistext). Eigenschaftstest (600 Folgen): nie aktiv bei Wert aus,
  nach `ENTSPERRT` frei, nie Rücknahme/Besitz bei `camera_dpm` im Soll. Debug: `automatik_werte --ez kamera true`.
- **N14 Befund B-1 behoben (Direct Boot):** Die Policy-Engine sendet `DEVICE_POLICY_SET_RESULT`/`…_CHANGED` beim
  Gerätestart **vor** der Nutzerentsperrung; der `RichtlinienEmpfaenger` war nicht `directBootAware`, die Rückrufe
  gingen verloren. Jetzt ist er `directBootAware`; im Direktstart (`UserManager.isUserUnlocked == false`, unlesbar
  zählt als gesperrt) schreibt er den Rückruf – nur Policy-Identifier, Ergebniscode, Art und Zeitstempel, nie
  Zusatzangaben oder Zielnutzer – in einen Puffer im Device-Protected-Speicher
  (`richtlinien_direktstart.json`, `:daten/Richtlinienpuffer`, höchstens 50 Einträge, die ältesten fallen weg und
  werden gezählt). Kein CE-Zugriff, kein Strang, keine Laufzeit im Direktstart: auch `VigilApplication` verschiebt
  ihren Start bis `ACTION_USER_UNLOCKED` (`laufzeit/anker/Direktstart`). Nach der Entsperrung leert der neue
  Boot-Schritt „Richtlinien-Rückrufe aus dem Direktstart“ (Auslöser `BOOT_COMPLETED`, direkt nach dem
  Soll-Abgleich) den Puffer und gibt die Einträge mit ihren ursprünglichen Zeitstempeln als normale Signale
  `RICHTLINIE` an den `Richtlinienrueckruf` (Zustandszeile bei Fehler/Überstimmung, sofortiger Soll-Abgleich). Bei
  entsperrtem Gerät bleibt der bisherige Weg (direkt einreihen). Neue Konsist-Regeln: der Richtlinien-Empfänger
  reiht nur ein oder puffert (Sperrzustand vor jedem Zugriff auf die Application), er ist die einzige
  `directBootAware`-Komponente der Projekt-Manifeste, und `VigilApplication.onCreate` greift vor der Entsperrung
  auf nichts zu.

## 2. Notizen für STAND.md / features.md / PRIVACY.md / README

- **STAND.md** (Kurzstatus, Zeile mit N14/N18): ergänzen „Kamera bei Sperre (`Einstellwerte.kameraBeiSperre`,
  `kern/automatik/Kamerasperre`, `camera_dpm` als Laufzeitziel der Diebstahl-Sperre)“ und bei N14 „Befund B-1
  behoben: `RichtlinienEmpfaenger` directBootAware, DE-Puffer `richtlinien_direktstart.json`, Abfluss im
  Boot-Abgleich“. Befundliste: „B-1 N14 Direct Boot – behoben 16.10.2026 (Branch f/automatik), Emulatortest offen“.
- **STAND.md Invarianten** (falls dort geführt): „Direktstart: nur `RichtlinienEmpfaenger` ist directBootAware und
  schreibt vor der Entsperrung ausschließlich in den DE-Puffer; die Application startet erst bei
  `ACTION_USER_UNLOCKED` (Konsist `DirektstartRegelnTest`).“ und „`camera_dpm` im Soll ⇒ Kamerasperre wirkungslos,
  nie Rücknahme (Eigenschaftstest `KamerasperreTest`).“
- **features.md** (Automatik/Diebstahl-Sperre): „Kamera bei Sperre abschalten – optional, Standard aus; Kamera für
  alle Apps aus, solange das Gerät gesperrt ist, beim Entsperren wieder an. Mit ‚Kamera sperren‘ dauerhaft an ohne
  Wirkung. Keine Kamera-Schnelltaste und keine Videoanrufe bei gesperrtem Gerät.“
- **PRIVACY.md** (lokale Daten): „Vor der ersten Entsperrung nach einem Neustart puffert Vigil Rückrufe der
  Android-Richtlinienverwaltung im gerätegeschützten Speicher (`richtlinien_direktstart.json`, höchstens 50
  Einträge: Name der Richtlinie, Ergebniscode, Zeitpunkt – keine App-, Konto- oder Nutzerangaben). Die Datei wird
  nach der Entsperrung ausgewertet und geleert.“ – Hinweis: der DE-Speicher ist vor der Entsperrung lesbar (für
  Android/Root), deshalb nur diese Metadaten.
- **README**: nichts nötig (allenfalls die Automatik-Aufzählung um „Kamera bei Sperre“ ergänzen).

## 3. Emulatortest (API 35, Device Owner, Debug-Build)

Vorbereitung: `A="adb shell am broadcast -n de.ble1st.vigil/.debug.AutomatikDebugReceiver --es befehl"`,
`B="adb shell am broadcast -n de.ble1st.vigil/.debug.AenderungDebugReceiver --es befehl"`. Einführung abgeschlossen,
Selbsttest bestanden, Diebstahl-Sperre im Soll (Seite Automatik oder
`$B setzen --es id lockscreen_lockdown --ez ziel true`), `camera_dpm` **nicht** im Soll. Logcat:
`adb logcat -s VigilDebug VigilRichtlinie VigilSignal VigilDirektstart VigilBoot`.

**A. Kamera bei Sperre**
1. `$A automatik_werte --ez kamera true` ⇒ Logcat `automatik_werte (Debug, ohne PIN): Success(kotlin.Unit) werte=…
   kameraBeiSperre=true …`.
2. `$A signal --es art BILDSCHIRM_AUS --ez gesperrt true` ⇒ Logcat `signal BILDSCHIRM_AUS gesperrt=true` mit einem
   Befehl `diebstahl_sperre setzen [camera_dpm]: …` und `besitzliste: {…diebstahl_sperre=[camera_dpm, no_airplane_mode,
   …]…}`. `adb shell dumpsys device_policy | grep -i camera` ⇒ Kamera deaktiviert (Policy-Engine-Eintrag
   `userRestriction_no_camera` bzw. `cameraDisabled`/`disableCamera=true` beim Vigil-Admin – je nach Android-Ausgabe);
   Gegenprobe `$B ruecklesen --es id camera_dpm` ⇒ `ist=true … imSoll=false`. Kamera-App öffnen ⇒ „Kamera durch
   Richtlinie deaktiviert“.
3. `$A signal --es art ENTSPERRT --ez gesperrt false` ⇒ Befehl `zurücknehmen […, camera_dpm, …]`, `besitzliste` ohne
   `camera_dpm`; `dumpsys device_policy` ohne Kamera-Sperre; `ruecklesen camera_dpm` ⇒ `ist=false`.
4. Soll-Kamera: `$B setzen --es id camera_dpm --ez ziel true`, dann Schritt 2 und 3 ⇒ kein Befehl mit `camera_dpm`,
   nach ENTSPERRT `ruecklesen camera_dpm` weiterhin `ist=true imSoll=true`. Danach `camera_dpm` wieder aus (mit PIN
   bzw. `$B setzen --es id camera_dpm --ez ziel false`).
5. Soll-Abgleich bei stehender Sperre (nach Schritt 2): `$B abgleich` ⇒
   keine `SOLL_ABWEICHUNG`, keine Zustandszeile „am Gerät an, nicht im Soll: camera_dpm“; Kamera bleibt aus.
6. Seite Automatik: Schalter „Kamera bei Sperre abschalten“ unter „Mikrofon bei Sperre stummschalten“; Umschalten
   fragt die PIN; Protokoll-Zeile „Kamera bei Sperre abschalten an/aus“.

**B. Direct Boot (B-1)**
1. App installiert (Debug), Device Owner, mindestens eine Richtlinie im Soll (Stufe Alltag genügt). Am Emulator eine
   Displaysperre (PIN) setzen, sonst gibt es keinen Direktstart: `adb shell locksettings set-pin 1234`.
2. `adb reboot`; **vor** dem Entsperren: `adb logcat -b all -d | grep -E "VigilRichtlinie|VigilDirektstart|DevicePolicyEngine"`
   ⇒ kein „Couldn't find any receivers that handle ACTION_DEVICE_POLICY_SET_RESULT“ mehr, stattdessen
   `VigilDirektstart: Prozess im Direktstart: Start bis zur Entsperrung verschoben` und je Rückruf
   `VigilRichtlinie: Direktstart: Rückruf ergebnis userRestriction_… (0) gepuffert: true`; keine Ausnahme/kein Absturz
   von `de.ble1st.vigil` (`adb logcat -b crash -d` leer). `adb shell ls /data/user_de/0/de.ble1st.vigil/files/`
   (root/Emulator) ⇒ `richtlinien_direktstart.json`.
3. Entsperren (PIN 1234, bzw. `adb shell input text 1234 && adb shell input keyevent 66`) ⇒
   `VigilDirektstart: Nutzer entsperrt: Prozessstart nachgeholt`, danach im Boot-Abgleich
   `Boot-Schritt Richtlinien-Rückrufe aus dem Direktstart: N abgeflossen, davon M nicht „gesetzt“` sowie je Eintrag
   `VigilSignal: Signal RICHTLINIE {art=…, richtlinie=…, code=…, direktstart=ja}`. Die Datei ist danach leer
   (`{"eintraege":[],"verworfen":0,"v":1}`). M > 0 ⇒ Protokoll-Zustandszeile „Android meldet: Richtlinie … “ des
   Soll-Abgleichs. Zweiter Neustart ohne Änderungen ⇒ wieder N abgeflossen, Boot-Abgleich „0 gescheitert“.
4. Regression: nach dem Entsperren `adb shell am broadcast … AutomatikDebugReceiver --es befehl lage` u. ä.
   funktionieren; Startseite normal; Protokollkette intakt (Startroutine lief einmal, Logcat `Protokoll beim Start`).

**Nur am echten Gerät (Core-M6) prüfbar:** echte Diebstahl-Sperre über den Keyguard (der Emulator hat keinen
Sperrbildschirm im Automatenlauf, deshalb `--ez gesperrt true`), Kamera-Schnelltaste am Sperrbildschirm und
Videoanruf-Verhalten bei gesperrtem Gerät, Kamera-HAL-Verhalten des Herstellers bei `setCameraDisabled`, Anzahl und
Codes der Policy-Engine-Rückrufe im echten Direktstart (FBE mit echter Hardware-Keystore-Bindung), Akkulaufzeit-/
Startzeit-Einfluss des früheren Prozessstarts.

## 4. Entscheidungen, Annahmen, offene Punkte

- **Kamera als Katalog-ID-Ziel statt eigener Restriktion:** `camera_dpm` existiert als Soll-Richtlinie. Der
  Laufzeitpfad behandelt Katalog-IDs als Ziele bereits (USB-Auto-Sperre `usb_file_transfer`), inklusive „Soll
  gewinnt“ (nie setzen/eintragen, beim Zurücknehmen nur Besitz abgeben) und besitz-bewusstem Soll-Abgleich
  (`eigeneLaufzeit` aus den Besitzlisten). Deshalb brauchte es **keine** Änderung an `Laufzeitpfad`, `SollAbgleich`,
  `:geraet` oder der Konsist-Positivliste für `setzen`: gesetzt wird nur über `Auftrag.Laufzeit` →
  `kern/aenderung/Laufzeitpfad` → `Geraet.setzen` (`DpmGeraet`, Maßnahme `camera_dpm` → `kameraAusSetzen`). Die
  Positivliste ist unverändert gültig (Konsist grün).
- `Sicherheitslogwaechter`: `CAMERA_POLICY_SET`/`USER_RESTRICTION_*` von Vigil selbst sind nie ein Alarm (eigenes
  Paket) – keine Änderung nötig.
- **Kein Anruf-Bezug** (bewusst): die Kamera wird auch während eines Anrufs abgeschaltet; Hinweistext nennt
  Kamera-Schnelltaste und Videoanrufe.
- **Abfluss nur im Boot-Abgleich**, nicht im Empfänger: ein Rückruf kurz nach der Entsperrung könnte vor der
  Anmeldung der Leser (`Dienste.startenAufStrang`) auf dem Strang stehen; die entnommenen Einträge gingen dann an
  niemanden. `BOOT_COMPLETED` kommt nach `ACTION_USER_UNLOCKED`, der Boot-Abgleich läuft zudem als Worker.
  Folge: Wird ein Rückruf bei unlesbarem Sperrzustand (fail-closed) gepuffert, obwohl entsperrt, fließt er erst beim
  nächsten Boot-Abgleich (Neustart oder App-Update) ab.
- **VigilApplication** (geteilte Datei, kleiner Hunk): `onCreate` ruft nur noch `Direktstart.nachEntsperren(this,
  ::starten)`; der bisherige Inhalt steht unverändert in `starten()`. Ohne diese Verschiebung hätte der Direktstart
  (den erst der directBootAware-Empfänger ermöglicht) `Dienste` im CE-Speicher gebaut.
- Merged Manifest enthält zusätzlich `androidx.room.MultiInstanceInvalidationService` als directBootAware (Bibliothek,
  nicht exportiert, nur von Room selbst gebunden) – startet den Prozess nicht von außen; nicht geändert.
- `tools/exportierte-komponenten.txt` bleibt gültig (keine neue exportierte Komponente; `:app:pruefeR8test` grün).
- **Offen:** Emulatortest der Schritte oben (B-1 vor allem: ob API 35 tatsächlich nur `SET_RESULT` mit Code 0
  sendet und wie viele); am Core-M6 das Kamera-Verhalten am Sperrbildschirm.
