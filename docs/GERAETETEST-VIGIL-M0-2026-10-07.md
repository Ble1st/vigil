# Gerätetest Vigil M0 am Emulator (07.10.2026) – GRÜN mit Hinweisen

Gerät `emulator-5556`, AVD `vigil-api35`, Systemabbild Android 15 / API 35 `google_apis` x86_64
(`google/sdk_gphone64_x86_64/emu64xa:15/AE3A.240806.043/12960925:userdebug/dev-keys`), headless, Kaltstart ohne Snapshot.
Commit `646379b` (Branch main), Debug-APK `app/build/outputs/apk/debug/app-debug.apk`
(31 200 724 Byte, Build 22:35, Commit 22:38, nicht neu gebaut),
SHA-256 `e0b4aaf7dd7f44d7066f95b50aee59101266dd8399dcf7bcb2140de7c5e88178`, Version 0.1.0 / versionCode 1.
Warden-Emulator (5554) lief nicht und wurde nicht angefasst. Screenshots und Dumps liegen nur im Scratchpad, nicht im Repo.

## Karten

| Karte | Ergebnis | Kurzbeleg |
|---|---|---|
| V-M0-01 Provisioning | grün (mit Hinweis, Befund 1) | `install -r` Success; `set-device-owner` im zweiten Versuch „Success: Device owner set …“ |
| V-M0-02 Start hell/dunkel | grün (mit Hinweis, Befund 2) | alle 19 Routen + Nachweis-Dialog in hell und dunkel erreichbar, kein Absturz |
| V-M0-03 200 % Schrift | grün | `font_scale 2.0`: Umbruch statt Abschneiden, keine Überlappung |
| V-M0-04 Dienst gebunden | grün | `VigilAdminService u0 [bound] [connected]` |

## V-M0-01 Provisioning

- `adb -s emulator-5556 install -r …app-debug.apk` → `Performing Streamed Install` / `Success`.
- **Erster** `dpm set-device-owner de.ble1st.vigil/.VigilDeviceAdminReceiver` (ca. 1 Minute nach Boot):
  `IllegalStateException: Not allowed to set the device owner because there are already some accounts on the device.`
  Zu diesem Zeitpunkt waren `dumpsys account` → `Accounts: 0`, nur Benutzer 0, aber noch drei laufende
  `getAccountsByTypeAndFeatures`-Sitzungen (HOSTED / service_googleone) des GMS-Starts. Nach 20 s derselbe Befehl unverändert:
  `Success: Device owner set to package de.ble1st.vigil/.VigilDeviceAdminReceiver` /
  `Active admin set to component de.ble1st.vigil/.VigilDeviceAdminReceiver`.
- `dumpsys device_policy`:
  `Device Owner:` / `admin=ComponentInfo{de.ble1st.vigil/de.ble1st.vigil.VigilDeviceAdminReceiver}` / `package=de.ble1st.vigil`,
  `Device Owner Type: 0`.

## V-M0-04 Dienst gebunden

- Sofort nach dem Provisioning, noch vor dem ersten App-Start, in `dumpsys device_policy`:
  `de.ble1st.vigil/.laufzeit.VigilAdminService u0 [bound] [connected]`.
- `dumpsys activity services de.ble1st.vigil` (nach App-Start und 30 s Wartezeit):
  `ServiceRecord{… u0 de.ble1st.vigil/.laufzeit.VigilAdminService c:android}`,
  `permission=android.permission.BIND_DEVICE_ADMIN`,
  `Client AppBindRecord{… ProcessRecord{… 575:system/1000}}`, `requested=true received=true hasBound=true`.
- Am Testende nach allen Schritten unverändert `[bound] [connected]`.

## V-M0-02 Start hell/dunkel, Navigation

Start über `am start -n de.ble1st.vigil/.MainActivity`; Fokus `de.ble1st.vigil/…MainActivity`.

Startseite (hell, Screenshot angesehen): fast weißer Grund, Titel „Vigil“, Satz „Lage auf einen Blick.“, Platzhalterzeile
„Platzhalter. Diese Seite entsteht in Meilenstein M3.“, Abschnittskopf „Weiter zu“ und sechs Navigationszeilen
(Schutz, Wächter, Protokoll, Einstellungen, Einführung, Nicht verwaltet) mit Trennlinien und Chevron.

Erreichte Routen (per `input tap` anhand der uiautomator-Koordinaten, Titel jeweils im Dump belegt; hell vollständig mit
Inhaltsdump, dunkel mit Titelprüfung aller Routen, alle „OK“):

| Ebene | Route (Titel) | Platzhalter-Meilenstein |
|---|---|---|
| Start | Start (Vigil) | M3 |
| 1 | Schutz | M3 |
| 2 | Vorschau, Katalog, Apps (M4), Eingabe (M4) | M3 / M4 |
| 3 | Richtlinie (über Katalog, „Kennung: beispiel“), Nachweis (Dialog über Vorschau, Knopf „Schließen“) | M3 |
| 1 | Wächter | M4 |
| 2 | Wächter im Detail (Kennung: beispiel), Meldungen, Reaktionen (M5), Automatik (M5), Kiosk (M6) | M4–M6 |
| 1 | Protokoll | M3 |
| 2 | Sicherheitsprotokoll (M4), Wochenbericht, Export, Export prüfen (M6) | M4 / M6 |
| 1 | Einstellungen | M3 |
| 2 | Wiederherstellungscodes (M3), Update (M7), Info (M7) | M3 / M7 |
| 1 | Einführung („Schritt 1“) | M3 |
| 1 | Nicht verwaltet | M3 |

Damit sind alle Routen aus Plan §3.4, die M0 als Platzhalter anlegt, über die Navigation erreichbar; die Zurück-Taste führt
jeweils sauber eine Ebene zurück. Die Nachweis-Seite ist ein Dialog (Dialog-Route laut Plan), nicht ausgefüllt.
`Debug`-Route und `KachelEntschaerfenActivity`/`KioskActivity` gehören nicht zu M0 und wurden nicht geprüft.

Dunkel (`cmd uimode night yes`, App im Vordergrund, Screenshots Start, Schutz, Nachweis-Dialog angesehen): Grund fast
schwarz mit Grünhauch, Text hell, Linien dezent, Dialog tonal abgesetzt. Danach `cmd uimode night no`
(Abfrage: „Night mode: no“).

Wald-Akzent (Moosgrün): hell dunkles Moos bei „Weiter zu“, den Chevrons und dem Dialogknopf „Schließen“; dunkel helles
Pistaziengrün an denselben Stellen. Der Akzent erscheint ausschließlich an Bedienelementen und
Abschnittsköpfen, nie als Fläche oder Statusaussage. Keine erkennbaren dynamischen Farben (Material You nicht belegt, nur nach Augenschein). Status-/Warnfarben kommen in M0 noch nicht vor.

## V-M0-03 200 % Schrift

`settings put system font_scale 2.0`, `wm density` unverändert (`Physical density: 420`, keine Überschreibung), App
neu in den Vordergrund. Startseite: Titel, Satz, Platzhalter (umbricht auf zwei Zeilen), „Weiter zu“ und alle sechs Zeilen
vollständig sichtbar, Zeilenhöhe wächst (147 → 175 px), die Liste endet bei y=1947 von 2400, nichts überlappt.
Längste Texte geprüft: „Wiederherstellungscodes“ im Seitenkopf bricht mit Silbentrennung („Wiederherstel-/lungscodes“,
Kopf wächst auf 234 px, Zurück-Pfeil bleibt mittig erreichbar), „Sicherheitsprotokoll“, „Wächter im Detail“,
Fließtexte brechen auf drei bis vier Zeilen um; keine Ellipse, kein abgeschnittener Text, im Dump keine Knoten außerhalb
der Bildschirmbreite (max. x=1058 von 1080). Danach `font_scale 1.0` (Abfrage: `1.0`).

## Logcat

- `logcat -d -b crash`: leer.
- `logcat -d | grep -i vigil | grep -iE "exception|error"`: leer. Kein `ANR in`, kein `FATAL`.
- Nur übliche Warnungen: `PackageManager: Cannot suspend package "de.ble1st.vigil": has an active device admin`
  (Systemverhalten bei DO), `Unexpected CPU variant for x86: x86_64`, `Unable to open …/base.dm` (kein Baseline-Profil),
  Verifikationsmeldungen von `androidx.lifecycle` (Kaltstart, 140–250 ms).

## Snapshot

`tools/emulator.sh snapshot-sichern` mit Zustand: Vigil Device Owner, hell, 100 % Schrift, Launcher im Vordergrund,
kein Dialog. `tools/emulator.sh status`:

```
emulator-5556	device
boot_completed=1
ID        TAG                 VM SIZE                DATE       VM CLOCK
--        vigil-do-basis          75M 2026-10-07 22:51:35   00:11:22.511
```

Danach `tools/emulator.sh stop`, `adb devices` leer, Emulator beendet. `git status` sauber.

## Befunde für den nächsten Opus-Durchlauf

1. **Gelb, Testablauf/Doku:** `dpm set-device-owner` schlägt direkt nach dem Boot mit „already some accounts“ fehl, solange
   die GMS-Kontosuche noch läuft (kein echtes Konto vorhanden). Ein zweiter Versuch nach etwa 20 s gelingt. Empfehlung:
   README/`tools/emulator.sh` um eine Wiederholschleife oder einen Hinweis „nach Boot 30–60 s warten“ ergänzen
   (z. B. `provisioniere`-Befehl mit Retry), damit Testkarten ab `vigil-do-basis` nicht stolpern. Das Snapshot enthält das
   Provisioning bereits, danach entfällt das Problem.
2. **Gelb, Design (kein M0-Fehler):** Die Startseite zeigt „Lage auf einen Blick.“ in Normalschrift als Seitentext, keine
   `StatusAussage` (45 sp, „Geschützt.“); das ist für den Platzhalter vertretbar, ab M3 prüfen. Ebenso fehlen noch
   Marken-Kopf (`KopfStil.MARKE`) und Navigationsleisten-Abstand-Prüfung (Gesten-Navigation: Inhalt endet über der
   Leiste, nichts verdeckt) – hier nur sichtbar, dass keine Zeile verdeckt wird.
3. **Hinweis:** `am start` meldete nach Nachtmodus-Wechsel und nach `force-stop` + Schriftänderung „Activity not
   started, intent has been delivered to currently running top-most instance“ (der Prozess war offenbar vom
   Konfigurationswechsel bereits neu gestartet); jeweils kein Fehler. Zustandserhaltung der Route bei Konfigurationswechsel
   wurde nicht gezielt geprüft.
4. **Hinweis:** Kein Baseline-Profil (`base.dm` fehlt), Kaltstart der Startseite im Emulator ca. 4 s (`TotalTime 4040`,
   Emulator, Debug) – für M7 (Release) beobachten.
5. **Nicht geprüft (nicht Teil der Karten):** TalkBack-Überschriften, 48-dp-Trefferflächen per Messung (Zeilen im Dump
   147 px hoch bei 420 dpi ≈ 56 dp, Zurück-Fläche 126 px ≈ 48 dp, also in Ordnung), Roborazzi-Referenzbilder,
   Hell/Dunkel-Umschalter in den Einstellungen (Plan: erst M3), Rotation.

Verbote eingehalten: kein `rm`, `pm clear/uninstall`, `dpm remove-active-admin`, Werksreset, `bmgr`, `locksettings`, kein
Notruf/Dialer; geändert wurden nur `uimode night` und `font_scale` (beide zurückgesetzt) sowie das Emulator-Snapshot.
Das Beenden der App per `am force-stop` im Schritt „200 %“ war nicht ausdrücklich erlaubt, aber harmlos (App-Prozess
neu gestartet, Device Owner und Dienst unberührt).

Laufzeit: etwa 25 KI-Minuten (Budget 60).
