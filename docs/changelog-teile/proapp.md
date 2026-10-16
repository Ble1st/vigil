# Changelog-Teil `proapp` (Branch `f/proapp`, 16.10.2026)

Pro-App-Menü: **Mobilfunkdaten je App sperren**, **Browser härten (Managed Configuration)** und **System-Apps
pausieren**. Alle drei laufen durch den einen Paketpfad (`kern/aenderung/Paketpfad`), Setter nur in `:geraet`.

## 1. CHANGELOG-Absätze (für „Unveröffentlicht nach 0.9.8“)

- **Pro-App-Menü, Mobilfunkdaten je App sperren:** Neuer Abschnitt „Mobilfunkdaten“ auf der Detailseite jeder App
  (`setMeteredDataDisabledPackages`, API 28, Device Owner): die App bekommt auf gemessenen Netzen (Mobilfunk,
  als gebührenpflichtig markiertes WLAN) kein Netz, im Heim-WLAN weiter. Sperren ist eine Verschärfung (ohne PIN,
  Prüfstelle L3 wie beim Pausieren), Freigeben eine Lockerung (frischer Nachweis, nur Oberfläche). Weil Android die
  ganze Liste ersetzt, liest der Pfad zuerst `getMeteredDataDisabledPackages`, bildet Vereinigung/Differenz
  (Fremdeinträge bleiben) und schreibt dann vollständig; ist die Liste nicht lesbar, schreibt er nichts (FEHLER).
  Rücklesen je Paket: nicht in der Liste ⇒ ABWEICHUNG, von Android im Rückgabewert abgelehnt ⇒ ABWEICHUNG, nicht
  lesbar ⇒ UNLESBAR; der Merker (`paket#MOBILDATEN`) bleibt dann stehen. Soll in `apps.json`
  (`mobildatenGesperrt`); der App-Abgleich (Dienststart, 6 h, Paket-Signale) setzt eine verlorene Sperre über
  den Pfad nach (Herkunft REAKTION, `SOLL_ABWEICHUNG`), zieht bei Merker nach und lockert nie. Deinstallation
  ⇒ Eintrag verlässt das Soll (wie Pausieren).
- **Pro-App-Menü, Browser härten:** Bei neun Chromium-Browsern (`com.android.chrome`, `org.chromium.chrome`,
  `app.vanadium.browser`, `org.bromite.bromite`, `org.cromite.cromite`, `com.brave.browser`,
  `com.vivaldi.browser`, `com.kiwibrowser.browser`, `com.microsoft.emmx`) setzt „Browser härten“ ein **festes**
  Chrome-Enterprise-Policy-Profil als App-Restriktion (`setApplicationRestrictions`): Passwortspeicher, Autofill
  (Adressen, Karten), Browser-Anmeldung (`BrowserSignin=0`), Sync, Nutzungsstatistik, URL-Datenerhebung,
  Suchvorschläge, Werbung aus; `HttpsOnlyMode=force_enabled`, `DnsOverHttpsMode=automatic`,
  `BlockThirdPartyCookies`, `SitePerProcessAndroid`, Standort „nachfragen“ (3), Benachrichtigungen blockiert (2),
  Entwicklertools und Remote-Debugging aus. Edge bekommt nur die gemeinsamen Schlüssel. Bewusst nicht gesetzt:
  Inkognito, Safe Browsing, Übersetzen, PDF, WebRTC-IP-Handling (Begründung in `kern/waechter/Browserhaertung`).
  Fremde Schlüssel im Bündel bleiben beim Härten und Zurücknehmen erhalten; besteht das Bündel nur aus Vigils
  Schlüsseln, ist es nach dem Zurücknehmen leer. Rücklesen Schlüssel für Schlüssel (`getApplicationRestrictions`);
  abweichende Policy-Namen stehen in der Schrittzeile. Soll `browserGehaertet`, Abgleich und Deinstallation wie
  bei den Mobilfunkdaten. Die Werte-↔-Bundle-Übersetzung (`geraet/Browserbuendel`) schreibt nie ein halb
  übersetztes Bündel (unbekannte Typen ⇒ `Fremdwert` ⇒ FEHLER vor dem Setzen).
- **Pro-App-Menü, System-Apps:** Die Apps-Liste enthält jetzt auch vorinstallierte System-Apps, gekennzeichnet
  („System-App“) und standardmäßig ausgeblendet – neuer Filter-Chip „System“; unter „Pausiert“ und „Abweichung“
  erscheinen sie immer (kein Eingriff bleibt unsichtbar). System-Apps lassen sich pausieren (Hinweis „System-App –
  Pausieren kann Gerätefunktionen stören; Notruf-, Telefonie- und Systempakete sind geschützt.“), ihre
  Mobilfunkdaten sperren und – bei Chromium – härten; die Prüfstelle L3 bleibt unverändert die Schutzliste
  (Einstellungen, SystemUI, Telefonie, GMS, Launcher, Dialer, Tastatur, Installer, Notfallpakete, Vigil). **Rechte
  verweigern bietet die Seite für System-Apps nicht an** (zurückgeben schon). Lehnt Android das Pausieren ab
  (Rückgabe von `setPackagesSuspended`), steht in der Schrittzeile „– von Android abgelehnt“ (Ergebnis FEHLER,
  Merker bleibt). Die App-Prüfung ignoriert System-Apps weiter (keine Befunde).
- **Debug:** `AenderungDebugReceiver` kennt `mobildaten`, `browser`, `proapp_lesen` (`--es paket`, `--ez ziel`).

## 2. Notizen für STAND.md / features.md / PRIVACY.md / README

- **STAND.md** (Kurzstatus, Abschnitt Pro-App-Menü): „Pro-App-Menü um drei Funktionen erweitert (16.10.2026,
  `f/proapp`): Mobilfunkdaten je App sperren (`Auftrag.Mobildaten`, `setMeteredDataDisabledPackages`), Browser
  härten (`Auftrag.Browser`, festes Chromium-Policy-Profil `kern/waechter/Browserhaertung`,
  `setApplicationRestrictions`), System-Apps in der Liste (Chip „System“, Pausieren mit L3, kein Rechte-Verweigern).
  Neue Appregeln `MOBILDATEN`, `BROWSER`; `Appstand` + `mobildatenGesperrt`, `browserGehaertet` (Altbestand leer).
  Konsist `Pakete nur ueber den Aenderungspfad` erweitert. **Nicht** am Gerät geprüft.“
- **features.md**: unter Apps/Pro-App-Menü ergänzen: „Mobilfunkdaten je App sperren (nur gemessene Netze; im
  Heim-WLAN weiter Netz)“, „Browser härten: festes Datenschutz-Profil für Chromium-Browser per Managed
  Configuration (sichtbar unter chrome://policy)“, „Auch System-Apps pausieren (Filter „System“; Notruf-,
  Telefonie- und Systempakete geschützt)“.
- **PRIVACY.md**: „`zustand/apps.json` enthält zusätzlich die Paketnamen der Apps mit gesperrten Mobilfunkdaten
  und der gehärteten Browser. Vigil liest und schreibt die App-Restriktionen der Browser nur auf dem Gerät; im
  Protokoll stehen Paketname und ggf. Policy-Namen, keine Werte des Nutzers. Vigil liest keinen Browserverlauf.“
- **README**: optional ein Satz unter Funktionen (wie features.md).

## 3. Emulatortest (API 35 google_apis, Device Owner, Debug-Build)

Vorbereitung: `R="adb shell am broadcast -n de.ble1st.vigil/.debug.AenderungDebugReceiver"`,
Ausgabe `adb logcat -s VigilDebug:I`. Testapp z. B. `de.ble1st.vigil.testapp` (aus `testapk/`).

**A. Mobilfunkdaten**
1. `$R --es befehl mobildaten --es paket de.ble1st.vigil.testapp` ⇒
   `mobildaten [de.ble1st.vigil.testapp] versuch=1: AUSGEFUEHRT bestaetigt=true abbruch=-`, danach
   `proapp_lesen mobildatenListe=[de.ble1st.vigil.testapp]`, `soll mobildatenGesperrt=[de.ble1st.vigil.testapp]
   … offen=[]`.
2. `adb shell dumpsys device_policy | grep -i -A2 metered` ⇒ Paket in `meteredDisabledPackages`;
   `adb shell dumpsys netpolicy | grep -i -B2 -A6 "admin\|restrict"` ⇒ die UID der App unter den durch den Admin
   gesperrten UIDs (Abschnitt „Admin restricted uids“ bzw. `mMeteredRestrictedUids`; Bezeichnung je Version).
3. Wirkung: `adb shell cmd netpolicy set metered-network <wlan-ssid> true` (Emulator-WLAN „AndroidWifi“ als
   gemessen) ⇒ App ohne Netz (z. B. `adb shell run-as`/Testapp-Netzprobe); `… false` ⇒ Netz wieder da.
4. Fremdeintrag: zweites Paket sperren, erstes freigeben:
   `$R --es befehl mobildaten --es paket de.ble1st.vigil.testapp --ez ziel false` ⇒ `versuch=1:
   BRAUCHT_FRISCHE_PIN`, `versuch=2: AUSGEFUEHRT bestaetigt=true`, das zweite Paket bleibt in der Liste.
5. Abgleich: Sperre von Hand entfernen ist für die Shell nicht möglich – stattdessen Testapp sperren, dann
   `adb shell pm uninstall` + Neuinstallation ⇒ `proapp_lesen` zeigt das Soll ohne die App (BF-07);
   **am Gerät zu prüfen:** ob Android den Listeneintrag nach Neuinstallation wieder anwendet.
6. Abgelehnt: `$R --es befehl mobildaten --es paket de.ble1st.vigil` ⇒ VERWEIGERT (L3, Vigil selbst).

**B. Browser härten (Chrome im google_apis-Image, System-App)**
1. `$R --es befehl browser --es paket com.android.chrome` ⇒ `AUSGEFUEHRT bestaetigt=true`, `proapp_lesen
   com.android.chrome gehaertet=true abweichend=[]`, `restriktionen={AutofillAddressEnabled=false, …}`.
2. `adb shell dumpsys device_policy | grep -i -A3 restrictions` (bzw. `adb shell dumpsys user` – je Version) zeigt
   das Bündel; Chrome neu starten: `adb shell am force-stop com.android.chrome; adb shell am start -a
   android.intent.action.VIEW -d chrome://policy com.android.chrome` ⇒ Liste der Policies mit Quelle „Plattform“;
   die in `Browserhaertung.AM_GERAET_ZU_PRUEFEN` (HttpsOnlyMode, DnsOverHttpsMode, PromotionsEnabled,
   DeveloperToolsAvailability, RemoteDebuggingAllowed) auf Status „OK“ vs. „nicht unterstützt“ prüfen und
   notieren. Erwartung im UI: Passwortspeicher/Autofill ausgegraut, Inkognito weiterhin verfügbar.
3. Zurücknehmen: `$R --es befehl browser --es paket com.android.chrome --ez ziel false` ⇒ `versuch=2:
   AUSGEFUEHRT bestaetigt=true`, `restriktionen={}`; nach Neustart von Chrome `chrome://policy` leer.
4. Nicht unterstützt: `$R --es befehl browser --es paket de.ble1st.vigil.testapp` ⇒
   `VERWEIGERT … kein unterstützter Chromium-Browser`.
5. Oberfläche: Apps › Filter „System“ › Chrome ⇒ Abschnitte „Mobilfunkdaten“ und „Browser härten“ mit Hinweis
   „chrome://policy“.

**C. System-Apps pausieren**
1. Apps-Seite: ohne Filter keine System-Apps; Chip „System“ zeigt sie mit „System-App“.
2. Chrome oder YouTube in der Oberfläche pausieren (Knopf „Pausieren“, Hinweis „System-App – …“ sichtbar;
   ein eigener Debug-Befehl fürs Pausieren ist nicht nötig).
   `adb shell dumpsys package com.google.android.youtube | grep -i suspended` ⇒ `suspended=true`.
3. Einstellungen: im Detail von `com.android.settings` gibt es keinen Knopf (geschützt); direkt über den Pfad:
   `$R --es befehl setzen` kennt keine Pakete – Gegenprobe in Unit-Test `SystemAppsPfadTest` (VERWEIGERT
   `L3_KRITISCHES_PAKET`). Am Emulator: Detailseite zeigt „Geschützt: …“, kein „Pausieren“.
4. Android-Ablehnung: ein von Android geschütztes Paket (z. B. aktiver Launcher wird schon von L3 abgefangen; sonst
   `com.android.shell`) pausieren ⇒ Protokoll-Schritt „… pausieren – von Android abgelehnt“ (FEHLER).
5. Update-Deinstallation: YouTube pausieren, `adb shell pm uninstall-system-updates com.google.android.youtube`
   (bzw. `pm uninstall` ohne `--user` bei Update) ⇒ App bleibt installiert, `apps.json` behält `pausiert` und
   Merker; nach `adb shell am broadcast -n de.ble1st.vigil/.debug.WaechterDebugReceiver --es befehl lauf --es id
   APP_PRUEFUNG` ist sie wieder `suspended=true` (falls die Pausierung verloren ging).

**Nur am echten Gerät (Core-M6):** echte Mobilfunk-Wirkung (SIM), gemessenes WLAN des Nutzers; ob die
Chrome-Ableger (Vanadium, Brave, Vivaldi, Cromite) App-Restriktionen wirklich lesen; Edge-Verhalten; OEM-Abweichungen
beim Suspendieren vorinstallierter Apps.

## 4. Entscheidungen, Annahmen, offene Punkte

- **PIN-Modell:** wie Pausieren/Rechte – Verschärfung (sperren, härten, pausieren) ohne PIN, Lockerung (freigeben,
  zurücknehmen) mit frischem Nachweis, nur Oberfläche; Reaktion/Abgleich lockern nie.
- **Inkognito bleibt** (`IncognitoModeAvailability` nicht gesetzt): Auf einem Privatgerät ist Inkognito ein
  Datenschutzwerkzeug des Besitzers; Vigil härtet gegen Fremde und führt keinen Verlaufsnachweis.
- **DoH:** fest `DnsOverHttpsMode=automatic`, keine `DnsOverHttpsTemplates`: `secure` ohne verlässliche Vorlage
  bricht die Namensauflösung, die DoH-Vorlage lässt sich aus dem DoT-Host (`dnsHost`) nicht sicher ableiten; mit
  Vigils striktem privaten DNS löst der Browser über den System-Resolver (DoT) auf, den der DNS-Wächter #68 prüft.
  Das Profil hängt so von keiner Einstellung ab.
- **WebRtcIpHandling** nicht gesetzt (bricht Browser-Anrufe; Android-VPN leitet ohnehin allen Verkehr).
  `ThirdPartyBlockingEnabled` ist eine Windows-Policy ⇒ stattdessen `BlockThirdPartyCookies=true`.
- **Policy-Namen** aus der Chrome-Enterprise-Liste; als „am Gerät zu prüfen“ markiert (`AM_GERAET_ZU_PRUEFEN`):
  HttpsOnlyMode (Android-Unterstützung/Wert `force_enabled` versionsabhängig), DnsOverHttpsMode,
  PromotionsEnabled, DeveloperToolsAvailability, RemoteDebuggingAllowed. Alle Chrome-Ableger außer Chrome selbst
  sind insgesamt am Gerät zu prüfen; Edge-Schlüssel ebenso.
- **Fremdwerte:** Vigil ist der einzige Admin (keine Delegation `DELEGATION_APP_RESTRICTIONS`, kein zweiter DPC);
  trotzdem werden fremde Listeneinträge/Bündelschlüssel erhalten. Ein Profilschlüssel mit fremdem Wert wird beim
  Zurücknehmen entfernt (er kann nur aus einem älteren Vigil-Profil stammen).
- **Mobilfunkdaten, Android-Ablehnung** ⇒ ABWEICHUNG (Auftrag); **Pausieren, Android-Ablehnung** bleibt wie bisher
  FEHLER (nur die Meldung ist neu) – der Zusatzauftrag sprach von „wie bisher ABWEICHUNG“, tatsächlich war und ist
  es FEHLER mit Teilabbruch.
- **System-Apps, Rechte:** kein Verweigern (system-feste/rollengebundene Rechte lehnt Android ab, ein verweigertes
  Recht einer Systemkomponente stört still, der Abgleich würde endlos nachsetzen). Zurückgeben früher entzogener
  Rechte bleibt möglich.
- **System-Apps, Leistung:** die Apps-Seite liest jetzt für alle Pakete `isPackageSuspended` und L3 (einige hundert
  Binder-Aufrufe auf dem Strang) – am Gerät auf spürbare Ladezeit prüfen.
- **Offen:** Bleibt ein `setMeteredDataDisabledPackages`-Eintrag nach Deinstallation/Neuinstallation wirksam? (Vigil
  vergisst das Soll, die DPM-Liste behält evtl. den Namen.) Am Gerät mit `dumpsys netpolicy` prüfen; ggf. beim
  nächsten Schreiben Einträge ohne Soll entfernen (wäre eine Lockerung, deshalb nicht automatisch gebaut).
- **Geteilte Dateien (Merge):** `kern/modell/Auftrag.kt` (zwei Klassen am Ende von `Appauftrag`),
  `kern/ports/Appports.kt`, `kern/waechter/Appabgleich.kt`, `Appbindung.kt`, `Appregel.kt`, `Appregister.kt`,
  `daten/speicher/AppSpeicher.kt`, `geraet/DpmZugriff.kt`, `AndroidDpmZugriff.kt`, `Pakete.kt`,
  `testing/LaufzeitFakes.kt`, `PfadArbs.kt`, `app/Seitenlagen.kt`, `app/src/debug/.../AenderungDebugReceiver.kt`
  (drei `when`-Zweige), `pruefung-architektur/ArchitekturTest.kt` (Regex der Paketwirkung), `ui/schutz/AppsSeite.kt`,
  `AppsViewModel.kt`, `apps/*`; Referenzbilder `apps_*`, `app_detail_*` neu.
