# Emulator-Test 1.1.16 (vc 48) am 11.11.2026 – nur teilweise durchgeführt: der softwareemulierte Emulator (ohne KVM) blieb überlastet (Load ≈15, SystemUI-ANR, Vigil-Start über der ANR-Grenze); belegt sind SA-04 statisch (Manifest `lockTaskMode=1`), SA-11 (`Selbstupdate-Reste: keine`, früherer 1.1.16-Bau), Update über die Vorversion mit erhaltenem Device Owner und das Setzen der PIN in der Einführung; die Laufzeitprüfungen SA-01/03/04 im Kiosk sind „nicht geprüft“; keine neuen Befunde

## Emulator-Test 1.1.16 (Sicherheitsaudit SA-01…SA-15)

Umfang: geplant waren SA-11 (Selbstupdate-Reste im Betriebsstart), Kiosk ein, SA-04 (MainActivity im Kiosk), SA-01 (12 Drehungen, Bremsen-Kontrolle) und SA-03 (signierter Export samt PC-Prüfwerkzeug). Kein Code, Test oder Fixture geändert, kein Commit.

### Umgebung
- AVD `vigil-api35` (API 35, `google_apis`, x86_64), `emulator-5556`, **ohne KVM** (`-accel off`, reine Softwareemulation, 4 Kerne, 3072 MB). Laufzeit des Emulators zu Testbeginn 1:24 h, Load Average 14–17.
- Stand: Device Owner gesetzt (`dpm list-owners`: `de.ble1st.vigil/.VigilDeviceAdminReceiver,DeviceOwner,Affiliated`), Paket installiert (`versionCode=48`, nicht gestoppt), Test-PIN gesetzt, Einführung nicht abgeschlossen.

| APK | SHA-256 | Stand |
|---|---|---|
| debug `app-debug.apk` (1.1.16, vc 48), Commit 42d1af1 | c53e82bc529fb705fd11a67e3e3ee775365dcaa46ad6da94b39de6639e35841a | laut Auftrag installiert; `versionCode=48` per `dumpsys package` bestätigt |

### Vorlauf der Elternsitzung (17:05–18:20, derselbe Emulator)
- 17:05 `adb install -r` der ersten 1.1.16-Debug-APK (vc 48, SHA-256 d2f8982863ce2319bb562d0b987955eeeca6a0e9f5422f911717f3dfd1786dcc, Arbeitsbaum vor den detekt-Korrekturen; Startschritt „Selbstupdate-Reste“ noch eigener Schritt): „Success“ (2:22 min). `dpm set-device-owner de.ble1st.vigil/.VigilDeviceAdminReceiver`: „Success: Device owner set …“.
- 17:20:15 Betriebsstart: `Betriebsstart (Dienststart): fertig; Benachrichtigungsrecht: selbst gewährt; Bluetooth-Recht (E-67): selbst gewährt; Telefonie-Recht (Rufumleitung): selbst gewährt, angemeldet; Betrieb: Prozess-Zusammenfassung: true | … ; Selbstupdate-Reste: keine; Kiosk: Kiosk aus; Automatik: Netzstand: ok; … Support-Meldung (Dienststart): angebracht, rückgelesen` – **SA-11 bestätigt** (keine verwaiste Session, Schritt läuft ohne Fehler).
- Einführung über die Oberfläche (uiautomator, englische Oberfläche): Schritt 1 „Set a PIN“ – Test-PIN 482915 zweimal auf dem Vigil-Ziffernblock, „Save PIN“; nach der PBKDF2-Rechnung erschien Schritt 2 „Recovery codes“ (PIN gespeichert). „Generate codes“ rechnet fünf PBKDF2-Hashes; währenddessen löste ein Debug-Broadcast (`stand`) ein Broadcast-ANR aus, und weil `hide_error_dialogs` vorübergehend 1 war, beendete Android Vigil sofort (`am_kill … user request after error`, 17:59:42) – **Umgebungsartefakt** (ein Broadcast wartet auf den einen Strang, der unter Softwareemulation minutenlang rechnet), kein Vigil-Befund. Ob die Codes gespeichert wurden, ist offen.
- ≈18:20 `adb install -r` der End-APK (42d1af1, SHA-256 c53e82bc…): „Success“ (1:08 min), `versionCode=48 … versionName=1.1.16`; `dpm list-owners`: `admin=de.ble1st.vigil/.VigilDeviceAdminReceiver,DeviceOwner,Affiliated` – **Update über 1.1.16 mit erhaltenem Device Owner bestätigt**.
- 18:34 wurde der Emulator nach Ablauf der Hintergrund-Laufzeit (2 h) beendet und neu gestartet; danach übernahm dieser Lauf.

### Ablauf und Ausfall
- Beim Start der Prüfung (19:49) zeigte `mCurrentFocus` „Application Not Responding: com.android.systemui“; der Prozess `de.ble1st.vigil` lief nicht (`pidof` leer). Frühere Logcat-Zeilen von Vigil (Betriebsstart) waren aus dem Ringpuffer verdrängt (129 115 Zeilen, nur noch Systemmeldungen und Bluetooth-Neustarts).
- Einzelne `adb`-Aufrufe (`logcat -d`, `dumpsys`, `pm path`) dauerten über 2 Minuten oder liefen in Zeitlimits.
- Ein `kiosk_stand`-Broadcast um 19:56 wurde nicht beantwortet (Prozess startete nicht). Ein zweiter um 20:10 wurde zugestellt (`Broadcast completed: result=0`, Prozess 15186 für Vigil sichtbar), aber bis 20:25 erschien weder eine `kiosk_stand`-Zeile noch irgendeine Vigil-Zeile im Logcat (Tags `Vigil`, `VigilDebug`, `VigilKiosk`, `VigilDienste`); danach war der Prozess wieder verschwunden. Wegen der Einschränkung (ein Broadcast zur Zeit, nie während einer Berechnung) und der verbleibenden Zeit bis zum Beenden des Emulators (≈20:34) wurden Kiosk, Drehen, Bremse und Export **nicht** gestartet. Ob es sich um eine reine Emulator-Überlastung oder um einen Absturz/ANR von Vigil handelt, ist **nicht geklärt** (kein Beleg im Logcat; das bekannte Muster ANR → Prozess beendet aus 17:59 passt, ist aber nicht nachgewiesen).

### Neustart des Emulators (20:27)
- Der Emulator wurde um ca. 20:30 vom Zeitlimit des Harness beendet (`adb devices` leer). Neustart losgelöst mit `setsid nohup … -accel off -no-snapshot -memory 3072 -cores 4` um 20:27; `sys.boot_completed=1` um 20:35 (Daten, Device Owner, PIN blieben erhalten).
- Beim ersten Vigil-Start nach dem Neustart: `ActivityManager: ANR in de.ble1st.vigil – Reason: Process … failed to complete startup` (20:45:41), danach `Killing … bg anr`; davor im Sekundentakt `Verification of … kotlin.collections… took 100–180 ms` (ART verifiziert die Klassen ohne optimiertes Abbild unter Softwareemulation). Es kam daher kein `Betriebsstart`/`kiosk_stand` im Logcat zustande. Das ist ein Emulator-/Umgebungsartefakt (Startzeit der Anwendung überschreitet die ANR-Grenze), kein Befund gegen Vigil; belegen lässt es sich hier nicht weiter.

### Prüftabellen

| Zeile | Ergebnis | Beleg |
|---|---|---|
| SA-11 `Selbstupdate-Reste: keine` im Betriebsstart | bestätigt (früherer 1.1.16-Bau, siehe „Vorlauf der Elternsitzung“) | 17:20:15 `Betriebsstart (Dienststart): fertig; … Betrieb: … ; Selbstupdate-Reste: keine; Kiosk: Kiosk aus; …`; im Endstand (42d1af1) ist derselbe Aufruf (`Installierer.verwaisteVerwerfen`) Teil des Schritts „Betrieb“ – in diesem Lauf nicht erneut gesehen |
| Kiosk ein (`kiosk_test ein STANDARD`) | nicht geprüft | nicht gestartet (siehe Ablauf) |
| SA-04 statisch: `lockTaskMode=1` (never) an MainActivity | bestätigt | `aapt2 dump xmltree --file AndroidManifest.xml app-debug.apk`: `android:name="de.ble1st.vigil.MainActivity"` gefolgt von `android:lockTaskMode(0x010104ed)=1`, danach der MAIN/LAUNCHER-Filter |
| SA-04 dynamisch: MainActivity im Kiosk startet nicht | nicht geprüft | Kiosk nicht aktiv |
| SA-01: 12 Drehungen, `Kiosk-Bildschirm: neu`, 0 `Startschleife` | nicht geprüft | Kiosk nicht aktiv |
| Bremsen-Kontrolle (`startschleife_test`) | nicht geprüft | – |
| SA-03: Export-ZIP, `schluessel.json`/`manifest.json`/`signatur.json` | nicht geprüft | kein ZIP erzeugt (`emulator-export.zip` fehlt im Scratchpad) |
| SA-03: PC-Prüfwerkzeug mit/ohne `--app-zertifikat`, `--geraeteschluessel` | nicht geprüft | ohne echtes Export-ZIP nicht möglich; nur der Selbsttest des Parent-Laufs (42/42) liegt vor |
| Export-Seite „Schlüssel-ID (für die PC-Prüfung)“ in 4er-Gruppen | nicht geprüft | – |

### Befunde
Keine neuen Befunde aus diesem Lauf. Die Umgebungsstörung (Überlastung/ANR unter Softwareemulation) ist ein Umgebungshinweis, kein Vigil-Befund. Empfehlung: Prüfung auf einem Gerät oder Emulator mit KVM/Hardwarebeschleunigung wiederholen (Reihenfolge SA-11, Kiosk ein, SA-04, SA-01, Bremse, SA-03).

### Grenzen
- Alle Laufzeitprüfungen (SA-01, SA-03, SA-04 dynamisch, SA-11) sind in diesem Lauf offen; ihre Absicherung beruht bis dahin auf den Unit-/Robolectric-Tests unten.
- SA-05/07/13/15 wurden in 1.1.16 nicht geändert; SA-08 (Hang), SA-09 (volle Platte) und SA-12 (Zustand) sind am Emulator nicht erreichbar und durch Unit-Tests abgedeckt.
- Hinweis zu SA-01 für künftige Läufe: unter Softwareemulation sind Neuaufbauten langsamer als das Bremsfenster (10 Starts in 10 s); der Emulator zeigt dort nur, dass Neuaufbauten den Kiosk nicht beenden. Der entscheidende Nachweis ist der Robolectric-Test mit Negativkontrolle (unten).

### Build- und Testergebnisse der Elternsitzung (nicht erneut ausgeführt)
- `kern`-Unit-Tests 1086/1086 grün (plus neue SA-Tests); `app` 124/124 und `ui` 534/534 grün mit `TZ=Europe/Berlin` (Screenshot-Referenzen wurden in Berliner Zeit aufgenommen; im UTC-Container scheitern 20 Screenshot-Tests nur an der angezeigten Stunde); `daten` 133/135 – die zwei roten Tests (ExportDateiTest „Archiv – … schreibgeschuetzt“, SchluesselauswegTest PX-3) prüfen `!canWrite()` auf schreibgeschützten Archiven und scheitern nur, weil der Container als root läuft.
- detekt, spotless, lint grün; `pruefeR8test` sauber („debuggable=false, … keine Debug-/Simulator-Klasse“); testapk baut.
- PC-Prüfer-Selbsttest `tools/protokoll-pruefen-selbsttest.sh` 42/42 ok (mit `LC_ALL=C.UTF-8`).
- SA-01 Negativkontrolle: mit zurückgenommenem Fix scheitert der neue Robolectric-Test `FeatureTestAchtBremseTest › SA-01 …` bei FeatureTestAchtTest.kt:681 („Kiosk bleibt aktiv“), mit Fix besteht er.
- Screenshot-Referenzen: nur export_hell/export_dunkel/export_200 geändert (neue Zeile „Schlüssel-ID (für die PC-Prüfung)“) und neu aufgenommen.
- Maven Central drosselte mit HTTP 429; ein sitzungslokales Gradle-Init-Skript (`~/.gradle/init.d/zentral-spiegel.gradle`) leitet auf Googles Maven-Central-Spiegel um; die Prüfsummen in verification-metadata sind unverändert.
