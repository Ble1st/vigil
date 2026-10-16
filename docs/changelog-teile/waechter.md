# Changelog-Teil `waechter` (Branch `f/waechter`, 16.10.2026)

Drei neue Wächter: Installer-Herkunft, Bluetooth-Kopplung, Tracker-Scan.

## 1. Fertige CHANGELOG-Absätze (für „## Unveröffentlicht nach 0.9.8“)

- **Drei neue Ereignisarten (30 → 33), ausdrücklich beauftragt:** `INSTALLER_AUFFAELLIG` (Standard WARNUNG, Pflicht
  `paket` + `befund`), `BLUETOOTH_KOPPLUNG` (WARNUNG, Pflicht `richtung` + `kennung`) und `TRACKER_NEU` (HINWEIS,
  Pflicht `paket`, fein nach `befund`). Erlaubte Reaktionen: Installer/Tracker wie App-Arten (`MIT_PAKET`),
  Bluetooth voll; Standard bei allen dreien **nur Melden**. KONZEPT §6.5 („keine neue Ereignisart ohne
  Nutzerentscheidung“) gilt als durch den Auftrag entschieden. Meldetexte (de/en), Reaktionstexte, Simulator-Fälle
  (`SimulatorHerkunft`) und Konsist-Zähler (`ANZAHL_EREIGNISARTEN`/`ANZAHL_ARTEN` = 33) nachgezogen.
- **Wächter „Installer-Herkunft“ (`INSTALLER_HERKUNFT`):** Der eine App-Leser der App-Wächter liest jetzt zusätzlich
  `InstallSourceInfo` (installierend, anstoßend, Ursprung), `lastUpdateTime` und die APK-Pfade. Positivliste:
  `org.fdroid.fdroid`, `org.fdroid.basic`, `com.looker.droidify`, `com.machiav3lli.fdroid`, `dev.imranr.obtainium`,
  `com.aurora.store`, `com.android.vending` und Vigil selbst. Je Nutzer-App merkt sich die Grundlinie den
  Installer beim ersten Sehen (`waechter/grundlinien.json`, Merkmal `g=|a=|u=|j=|b=|m=` je Paket). Fremde Herkunft
  (auch `null`/Paketinstaller/adb) ist ein **Hinweis**, ein **Wechsel** des Installers gegenüber der Grundlinie eine
  **Warnung**; ein weiterer Wechsel meldet erneut, Abwarten löscht den Befund nicht. „Als bekannt bestätigen“ je App
  nur mit **frischer PIN** (`Dienste.eintragBestaetigen` → `Nachweisstelle.mitPin` → `Waechterlauf.bestaetigen`).
  System-Apps und Vigil selbst sind ausgenommen. Auslöser: Paket neu/ersetzt/entfernt und der 6-h-Lauf.
- **Wächter „Bluetooth-Kopplung“ (`BLUETOOTH_KOPPLUNG`):** liest `BluetoothAdapter.getBondedDevices()` (Recht
  `BLUETOOTH_CONNECT`, das Vigil sich als Device Owner ohnehin selbst gewährt, E-67 – kein neues Recht). Gespeichert
  wird **nie** Adresse oder Name, nur ein gesalzener Prüfwert (`Pruefsalz`, 16 Hex) je Gerät; Anzeige und Meldung
  nennen nur die 8-stellige Kurzkennung. Neu gekoppelt ⇒ Warnung, entkoppelt ⇒ Hinweis; Bluetooth aus ⇒ kein
  Vergleich, Grundlinie bleibt. Ohne Recht ⇒ Ausfall, nie „leer“. „Grundlinie übernehmen“ mit PIN. Sofort-Auslöser:
  `BluetoothDevice.ACTION_BOND_STATE_CHANGED` im Prozessanker (Signal `BLUETOOTH_KOPPLUNG` ohne Gerätedaten), dazu
  der 6-h-Lauf.
- **Wächter „Tracker-Scan“ (`TRACKER_SCAN`):** eigene Signaturliste (`kern/waechter/Trackersignaturen.kt`, 97
  allgemein bekannte SDK-Paketpräfixe in sechs Kategorien: Analyse, Werbung, Absturzberichte, Profilbildung,
  Standort, Identifikation; keine Exodus-Daten, keine Online-Liste). Ein reiner DEX-Leser in `:kern`
  (`Dexleser`, liest nur Kopf, `string_ids` und `type_ids`, streamend, mit Grenzprüfungen; kaputte Dateien ⇒
  `Dexfehler`) wertet jede `classes*.dex` der Basis- und Split-APKs aus (`:waechter/ApkTrackerScanner`, `ZipFile`,
  nichts wird entpackt). Zwischenspeicher je Paket (`lastUpdateTime` + Signaturdigest) in
  `waechter/grundlinien.json` – gescannt werden nur neue oder geänderte Apps. Zeitbudget **10 s je Lauf** auf dem
  Strang (erste App bis 30 s), Rest bleibt „ausstehend“ und wird eine Minute später fortgesetzt. Über 150 MB,
  Zeitlimit oder unlesbar ⇒ „nicht geprüft“, nie „ohne Tracker“. Die Erstinventur erzeugt **keine** Ereignisse;
  ein Ereignis `TRACKER_NEU` (Hinweis) gibt es nur, wenn eine Neuinstallation oder ein Update **neue** Signaturen
  bringt. Die Zusammenfassung („n Apps mit Trackern (m Signaturen) …“) steht als Wächter-Zustand, wenn sie sich
  ändert. Standard nur Nutzer-Apps.
- **Wächter-Seite:** die drei Wächter stehen im Abschnitt K-B; eigene Detailansichten statt der Rohgrundlinie
  (Installer: offene Apps mit „Als bekannt bestätigen (mit PIN)“ und alle Apps mit Installer; Bluetooth: Anzahl
  und Kurzkennungen; Tracker: Bilanz, Apps mit Tracker-Namen und Kategorien, nicht geprüfte Apps, Quelle der
  Liste). Zustand: offener Installer-Wechsel = Warnung, nur fremde Herkunft = Hinweis; Apps mit Trackern = Hinweis.
  Texte de/en in `strings_installer.xml`, `strings_bluetooth.xml`, `strings_tracker.xml`. Neue
  Roborazzi-Referenzen `waechter_installer`, `waechter_bluetooth`, `waechter_tracker` (hell/dunkel).
- **Debug-Befehle** (`WaechterDebugReceiver`, neu `HerkunftDebugBefehle`): `grundlinie_zuruecksetzen --es id <W>`,
  `installer_bestaetigen --es paket <p>` (ohne PIN, Debug), `tracker_scan --es paket <p>`, `tracker_bilanz`,
  `bt_lesen`, `simulieren --es art <ART>`.

## 2. Notizen für STAND / features / PRIVACY / README (wörtlich übernehmbar)

**docs/STAND.md:**
> Wächter 16.10.2026: Installer-Herkunft (`INSTALLER_HERKUNFT`), Bluetooth-Kopplung (`BLUETOOTH_KOPPLUNG`) und
> Tracker-Scan (`TRACKER_SCAN`) verdrahtet (`Dienste.herkunftwaechter()`); Ereignisarten jetzt 33. Grundlinien aller
> drei in `waechter/grundlinien.json`. Tracker-Scan: 10 s Budget je Lauf, Fortsetzung nach 60 s.

**docs/features.md:**
> - Installer-Herkunft: meldet Apps aus unbekannten Quellen (Hinweis) und einen Wechsel des Installers (Warnung);
>   bekannte Quellen F-Droid, Droid-ify, Neo Store, Obtainium, Aurora Store, Google Play; je App mit PIN bestätigen.
> - Bluetooth-Kopplung: neue Kopplung = Warnung, entkoppelt = Hinweis; nur gesalzene Kurzkennungen, keine Namen
>   oder Adressen.
> - Tracker-Scan: findet bekannte Tracker-Bibliotheken im App-Code (offline, eigene Liste mit 97 Signaturen);
>   Hinweis, wenn ein Update neue Tracker bringt.

**PRIVACY.md:**
> Vigil speichert lokal (nie übertragen) je installierter Nutzer-App den Paketnamen des installierenden,
> anstoßenden und Ursprungs-Installers sowie die IDs gefundener Tracker-Signaturen und den Prüfstand
> (Aktualisierungszeit, gekürzter Signaturdigest). Für gekoppelte Bluetooth-Geräte speichert Vigil nur einen
> gesalzenen Prüfwert der Geräteadresse – weder Adresse noch Name. Der Tracker-Scan liest die APK-Dateien der Apps
> nur lesend und lokal; es gibt keine Online-Abfrage.

**README.md:**
> Neu: Wächter für Installer-Herkunft, Bluetooth-Kopplung und Tracker-Bibliotheken in Apps.

## 3. Emulatortest (API 35, Device Owner, Debug-Build)

Präfix: `R="adb shell am broadcast -n de.ble1st.vigil/.debug.WaechterDebugReceiver --es befehl"`; Logcat
`adb logcat -s VigilDebug Vigil`.

1. **Installer-Herkunft, Erstlauf:** `$R lauf --es id INSTALLER_HERKUNFT` → `lauf INSTALLER_HERKUNFT: n Nutzer-Apps,
   offen k, neu gemeldet 0 ereignisse=0 ausfall=-`. Wächter-Seite → Installer-Herkunft: per adb installierte Apps
   stehen unter „Offen“ als „fremde Herkunft: keiner (Datei oder adb)“.
2. **Fremde Herkunft:** `adb install irgendeine.apk` → Paket-Signal → Lauf; Logcat Ereignis `INSTALLER_AUFFAELLIG`
   Stufe HINWEIS (keine Benachrichtigung über Warnungen, nur Protokoll/Liste; zusätzlich meldet die App-Prüfung den
   Sideload wie bisher).
3. **Wechsel:** dieselbe App mit `adb install -r -i com.android.vending <apk>` neu installieren → Ereignis
   `INSTALLER_AUFFAELLIG` Stufe WARNUNG, Text „… wurde von einem anderen Installer als bisher installiert“, Detail
   „Installer keiner (adb/Datei) → com.android.vending“.
4. **Bestätigen:** in der Detailseite „Als bekannt bestätigen (mit PIN)“ → PIN → „Herkunft als bekannt
   bestätigt.“, App verschwindet aus „Offen“. Debug ohne PIN: `$R installer_bestaetigen --es paket <p>` →
   `installer_bestaetigen <p> (Debug, ohne PIN): true`.
5. **Bluetooth:** `$R bt_lesen` → `bt_lesen: Bluetoothlage(an=…, geraete=n) kennungen=[…]` (nie eine MAC). Der
   Emulator hat meist keinen Bluetooth-Adapter ⇒ `an=true, geraete=0` (Lauf: „0 gekoppelt …“). Echte Kopplung,
   Bond-State-Broadcast und Entkoppeln **nur am Core-M6 prüfbar**: Kopfhörer koppeln → sofort (ohne 6-h-Takt)
   Benachrichtigung „Neues Bluetooth-Gerät gekoppelt“ (Warnung, Kennung ‹8 Hex›); entkoppeln → Hinweis; Bluetooth
   aus → `lauf BLUETOOTH_KOPPLUNG: Bluetooth aus – Grundlinie unverändert`.
6. **Tracker-Scan:** `$R lauf --es id TRACKER_SCAN` mehrfach (oder warten: Fortsetzung nach 60 s) bis
   `$R tracker_bilanz` → `tracker_bilanz: x Apps mit Trackern (y Signaturen) von n Nutzer-Apps` ohne „ausstehend“.
   Einzelscan: `$R tracker_scan --es paket <p>` → `tracker_scan <p>: Gefunden(ids=[…]) in … ms` und je Treffer
   `… = Name (Kategorie)`. Eine Tracker-App (z. B. ein Spiel mit AdMob) per Update neu installieren → Ereignis
   `TRACKER_NEU` (HINWEIS) nur bei **neuen** Signaturen.
7. **Simulator:** `$R simulieren --es art INSTALLER_AUFFAELLIG` / `BLUETOOTH_KOPPLUNG` / `TRACKER_NEU` → je
   `simulator <ART> (Stufe …, Kanal …): …; Ereignisse 1` (Stufen WARNUNG, WARNUNG, HINWEIS). Ebenso über die
   Simulator-Seite.
8. **Grundlinie zurücksetzen:** `$R grundlinie_zuruecksetzen --es id TRACKER_SCAN` → `…: true`; nächster Lauf setzt
   sie neu ohne Ereignisse.

Nur am Core-M6 prüfbar: echte Bluetooth-Kopplungen und der Bond-State-Broadcast aus dem Bluetooth-Prozess; Laufzeit
des Tracker-Scans auf großen APKs (Ziel: Inventur ohne spürbare Verzögerung anderer Wächter); `InstallSourceInfo`
von F-Droid/Droid-ify-Installationen (wer als „installierend“ eingetragen wird, ggf. Privileged Extension).

## 4. Entscheidungen, Annahmen, offene Punkte

- **33 Ereignisarten** trotz KONZEPT §6.5: der Auftrag verlangt ausdrücklich Ereignisse/Benachrichtigungen; als
  Nutzerentscheidung gewertet. Bitte beim Merge mit anderen Branches die Zähler im `ArchitekturTest` abgleichen.
- **Fremde Herkunft nur HINWEIS** (nicht Warnung): die App-Prüfung meldet einen Sideload bereits als WARNUNG
  (`APP_AUFFAELLIG`, Befund SIDELOAD) – eine zweite Warnung für dieselbe Installation wäre doppelt. Der Wechsel ist
  neu und daher WARNUNG.
- **Bestätigung je App** über eine neue Default-Methode `Waechterlauf.bestaetigen(schluessel, nachweis)` und
  `Waechterbereich.bestaetigen`; nur nach `Nachweisstelle.mitPin` (wie `grundlinieUebernehmen`).
- **BOND_STATE_CHANGED exportiert registriert:** der Broadcast kommt aus dem Bluetooth-Prozess (uid 1002, nicht
  System), ein `RECEIVER_NOT_EXPORTED`-Empfänger bekäme ihn nicht (wie `USER_PRESENT`/SIM, Fix 0.8.4). Er ist ein
  geschützter Broadcast und verlangt `BLUETOOTH_CONNECT` beim Empfänger; der Empfänger reiht nur ein und liest keine
  Extras (keine MAC im Signal).
- **Bluetooth-Recht:** kein neues Recht nötig – `BLUETOOTH_CONNECT` steht schon im Manifest und wird per
  Selbstgewährung erteilt (E-67). Fehlt es (z. B. ohne Device Owner), ist der Wächter im Ausfall (sichtbar).
- **Tracker-Budget 10 s statt eines längeren Laufs:** der Strang ist seriell; ein Scan über alle Apps würde
  Reaktionen und andere Wächter blockieren. Fortsetzung über `Handler.postDelayed(60 s)` + `strang.einreihen`, mit
  Flag gegen Mehrfachplanung.
- **Grundlinien in `grundlinien.json`** (kein neuer `:daten`-Code): `Grundlinie.namen` trägt die Merkmale. Damit
  gelten Verschlüsselung, Export und Zurücksetzen wie bei allen Wächtern.
- **Positivliste:** die F-Droid Privileged Extension (`org.fdroid.fdroid.privileged`) steht nicht drauf – bei ihr
  ist der installierende Paketname je nach Android-Version die Extension; falls am Gerät so beobachtet, nachtragen.
  `originatingPackageName` ist meist `null` (nur mit `INSTALL_PACKAGES` gesetzt) und wird nur angezeigt.
- **DEX:** nur die Typtabelle (Klassen-Deskriptoren), keine Code-Analyse; DEX-Container v41 (mehrere DEX in einer
  Datei) wird nur im ersten Teil gelesen. Ein Fund heißt „Bibliothek im Code“, nicht „aktiv“.
- **System-Apps:** Tracker-Scan hat einen Parameter `mitSystemApps` (Standard aus); keine UI-Einstellung (offen).
- Weggelassen: Benachrichtigung je App im 6-h-Lauf (laut Auftrag), Online-Signaturliste (E-7, offline).
