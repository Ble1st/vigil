# Changelog-Teil „nutzer“ (Branch f/nutzer): Leihnutzer + B-3 (deutsche Kern-Texte in englischer UI)

## 1. CHANGELOG-Absätze (für „## Unveröffentlicht nach 0.9.8“)

- **Leihnutzer (ephemerer Nebennutzer für Grenze, Werkstatt, Verleihen):** Neue Seite *Einstellungen › Leihnutzer*
  und QS-Kachel „Leihnutzer“. Mit frischer PIN (`Nachweisstelle.mitPin`) legt Vigil als Device Owner einen leeren
  Nutzer an (`createAndManageUser` mit genau `MAKE_USER_EPHEMERAL | SKIP_SETUP_WIZARD`, Name frei, Vorgabe „Gast“,
  höchstens 40 Zeichen, einzeilig) und wechselt hinein (`switchUser`). Android verwirft ihn samt Daten beim
  Abmelden, beim Wechsel zurück und spätestens beim nächsten Neustart; Vigil ruft nie `removeUser` auf (Konsist
  „kein Löschcode“ erfasst jetzt auch `removeUser`). Ein vorhandener eigener Leihnutzer wird nicht verdoppelt –
  der Knopf wechselt dann nur hinein. Fail-closed mit „Nicht möglich – Vigil änderte nichts: …“: Lage unlesbar,
  nicht im Hauptnutzer, kein Device Owner, Gerät ohne Mehrnutzer, Kiosk aktiv, `no_user_switch` (sonst fehlte der
  Rückweg), ein anderer (fremder) Nebennutzer existiert, Nutzerlimit (von Android beim Anlegen gemeldet,
  `USER_OPERATION_ERROR_MAX_USERS`), Name ungültig, Android lehnt ab. `add_user` im Soll hindert nicht (der Device
  Owner legt an der Restriktion vorbei an, AOSP `createUserEvenWhenDisallowed`); Vigil hebt nie eine Restriktion
  auf. Regeln in `kern/nutzer/Leihnutzer.kt` (`Leihnutzerregel`, `Leihnutzerstart`), Systemaufrufe nur in
  `:geraet/Leihnutzer.kt`.
- **Grundschutz im Leihnutzer:** Startet Vigil im Nebennutzer (dort Profile Owner), setzt es lokal und idempotent
  genau `no_install_unknown_sources`, `no_debugging_features`, `no_config_credentials` – sonst nichts. Im
  Nebennutzer laufen keine Dienste, Wächter, Takte, Alarme oder Boot-Abgleiche (`LaufzeitWirt.betrieb = false`),
  alle Kacheln sind „nicht verfügbar“, die App zeigt nur die Seite „Das ist ein Leihnutzer“ mit Rückweg-Hinweis.
- **Neue Ereignisart `LEIHNUTZER`** (Hinweis, Pflichtfeld `schritt` = `angelegt`/`gestartet`, nie der Name):
  Reaktion nur `MELDEN` (in `AUSNAHMEN_GRUNDMENGE` – eine Reaktion während des Nutzerwechsels würde den
  Hauptnutzer ändern), Meldetitel „Leihnutzer angelegt“/„Leihnutzer gestartet“ (de/en). `onUserAdded` (W-11)
  meldet den eigenen, binnen 2 Minuten mit PIN angelegten Leihnutzer nur als Protokollzeile statt GEFAHR.
  Ereignisarten jetzt 31.
- **B-3, englische Oberfläche:** Die Startseite zeigte ausgefallene Wächter, die Exporterinnerung und „nur n
  prüfbar“ (Auswege) auf Deutsch, weil Kern-Strings durchgereicht wurden. Jetzt liefert die Bedienung
  `Waechter`-Werte bzw. ein strukturiertes `Exporthinweis` (keiner/nie/alt/voll/voll-unbekannt) und die UI
  übersetzt (`Kerntexte.waechter`, `exporthinweisText`, `ue_ausweg_nur`); ebenso der Hinweis auf der Export-Seite.

## 2. Notizen für andere Dokumente (wörtlich übernehmen)

**docs/STAND.md** (Kurzstatus/Feature-Liste):
> Leihnutzer: Einstellungen › Leihnutzer und QS-Kachel legen mit PIN einen ephemeren Nebennutzer an
> (`MAKE_USER_EPHEMERAL|SKIP_SETUP_WIZARD`) und wechseln hinein; nie `removeUser`. Im Nebennutzer läuft Vigil ohne
> Dienste (`LaufzeitWirt.betrieb=false`), setzt nur den Grundschutz (`no_install_unknown_sources`,
> `no_debugging_features`, `no_config_credentials`). Ereignisart `LEIHNUTZER` (Hinweis, nur MELDEN); 31 Ereignisarten.

**docs/features.md** (Abschnitt Einstellungen/Kacheln):
> **Leihnutzer** – Ein leerer Nutzer für Grenze, Werkstatt oder zum Verleihen. Start mit PIN (Seite oder
> Schnelleinstellungs-Kachel); Android verwirft ihn samt Daten beim Abmelden, beim Wechsel zurück oder beim nächsten
> Neustart. Zurück über den Nutzerwechsel (setzt „Mehrere Nutzer“ voraus) oder einen Neustart. Nicht möglich bei
> aktivem Kiosk, gesperrtem Nutzerwechsel oder wenn schon ein anderer Nutzer existiert.

**PRIVACY.md**:
> Der Name des Leihnutzers wird nur an Android übergeben und nicht protokolliert; das Protokoll enthält nur
> „angelegt“/„gestartet“. Alle Daten im Leihnutzer verwirft Android beim Beenden; Vigil speichert dort nichts.

**README.md** (Funktionsliste): „Leihnutzer: ephemerer Gastnutzer mit PIN, verschwindet beim Abmelden.“

## 3. Emulatortest (API 35, Device Owner, Debug-Build)

Vorbereitung: `adb shell settings put global user_switcher_enabled 1` (sonst kein Rückweg über die UI).

1. Vor dem Start: `adb shell pm list users` ⇒ nur `UserInfo{0:…} running`.
2. App › Einstellungen › Leihnutzer: Status „Kein Leihnutzer vorhanden“, Name „Gast“. „Leihnutzer starten (mit
   PIN)“ → PIN → Gerät wechselt in den neuen Nutzer (kein Einrichtungsassistent).
3. `adb shell pm list users` ⇒ zusätzlich `UserInfo{10:Gast:…}`; `adb shell dumpsys user | grep -A3 "Gast"`
   zeigt `EPHEMERAL` in den Flags. `adb shell am get-current-user` ⇒ `10`.
4. Im Leihnutzer: Vigil öffnen ⇒ nur Seite „Das ist ein Leihnutzer“. `adb shell dumpsys user | grep -i restriction`
   bzw. `adb shell dumpsys device_policy` ⇒ für Nutzer 10 `no_install_unknown_sources`, `no_debugging_features`,
   `no_config_credentials`. `adb logcat -s Vigil` ⇒ „Grundschutz: 3/3 gesetzt“.
5. Rückkehr: `adb shell am switch-user 0` (oder Nutzerwechsel in den Schnelleinstellungen) ⇒ Sperrbildschirm des
   Hauptnutzers. Danach `adb shell pm list users` ⇒ Nutzer 10 ist weg (ephemer: beim Stoppen entfernt; sollte er
   noch gelistet sein, `adb shell am stop-user 10` – dann verschwindet er; spätestens nach `adb reboot`).
6. Protokoll im Hauptnutzer: Zeilen „Leihnutzer angelegt“ und „Leihnutzer gestartet“, **keine** GEFAHR
   „Nutzer hinzugefügt“ (nur ZUSTAND-Protokollzeile von W-11).
7. Fail-closed: zweiten Nutzer anlegen (`adb shell pm create-user Fremd`) ⇒ Seite zeigt „Es gibt schon einen
   anderen Nutzer …“, Knopf aus; `adb shell pm remove-user <id>` danach. Kiosk aktiv ⇒ „Nicht möglich …“.
   `no_user_switch` im Soll ⇒ „Nicht möglich …“.
8. QS-Kachel „Leihnutzer“ hinzufügen, tippen ⇒ öffnet die Seite (Start nur dort mit PIN).
9. Englische UI: `adb shell cmd locale set-app-locales de.ble1st.vigil --locales en-US` (oder Systemsprache
   Englisch). Startseite mit ausgefallenem Wächter, fälligem Export und Auswegen: keine deutschen Reste in
   „Watchers failed“, Exporterinnerung („The log has never been exported …“) und „only n verifiable“. Seite
   „Guest user“ komplett englisch. Zurück: `--locales de-DE`.

Nur am Core-M6 prüfbar: echtes Nutzerlimit (`USER_OPERATION_ERROR_MAX_USERS`), Hersteller-Verhalten bei
`switchUser` und beim Verwerfen ephemerer Nutzer, ob Kamera/Browser im Leihnutzer verfügbar sind (siehe offene
Punkte), Biometrie/Displaysperre bei Rückkehr, Rückweg ohne „Mehrere Nutzer“ (nur Neustart).

## 4. Entscheidungen / Annahmen

- Flags exakt laut Auftrag (`MAKE_USER_EPHEMERAL | SKIP_SETUP_WIZARD`).
- `add_user` hindert nicht: AOSP legt für den Device Owner trotz `DISALLOW_ADD_USER` an; Vigil hebt nie eine
  Restriktion auf. Nur Hinweistext auf der Seite.
- `getMaxSupportedUsers` ist nicht öffentlich ⇒ `hoechstens = null`; das Limit meldet Android beim Anlegen
  (`NUTZERLIMIT`, nichts geändert).
- Leihnutzer nur im Prozess gemerkt (`UserHandle`); jeder unbekannte Nebennutzer gilt als fremd ⇒ kein Anlegen.
  Nach einem Prozessneustart ist ein noch vorhandener eigener Leihnutzer daher „fremd“ (fail-closed; er ist ohnehin
  spätestens nach dem Neustart weg). `isUserRunning` unlesbar ⇒ „vorhanden“.
- Grundschutz bewusst ohne `no_usb_file_transfer` (PRIMARY_USER_ONLY, gilt per Haupt-Soll geräteweit),
  `no_modify_accounts`, `no_install_apps` (Nutzbarkeit; der Nutzer verschwindet ohnehin). Systemsetter nur in
  `:geraet` (`Leihnutzerschutz`), kein Weg über den Änderungspfad (kein Soll im Nebennutzer).
- `LEIHNUTZER` reagiert nur mit MELDEN (keine Grundmenge), Name nie im Ereignis.
- Wochenbericht bleibt deutsch (persistierte Kern-Strings), siehe B-3-Liste.

## 5. Offene Punkte

- **`LEAVE_ALL_SYSTEM_APPS_ENABLED`** fehlt (Flags laut Auftrag): ohne das Flag sind im Leihnutzer nur die nötigsten
  System-Apps aktiv – Kamera/Browser/Telefon fehlen evtl. (Werkstatt!). Am Core-M6 prüfen, ggf. Flag ergänzen.
- Rückweg: ohne „Mehrere Nutzer“ (`user_switcher_enabled`) nur per Neustart. Optional `setLogoutEnabled` /
  Affiliation (`setAffiliationIds`) für einen „Abmelden“-Knopf – nicht umgesetzt.
- Kurzes Fenster beim ersten Start im Leihnutzer, bevor der Grundschutz gesetzt ist (Vigil-Start im neuen Nutzer).
  Alternativ Restriktionen vom Device Owner aus vorbelegen – nicht umgesetzt.
- Lint-Warnung `PluralsCandidate` für „Höchstens %d Zeichen“ (Wert ist immer 40) – belassen.
- Merge: weitere Ereignisarten anderer Branches ⇒ Zähler (EreignisTest/ArchitekturTest/M5SeitenTest 31) und
  exhaustive `when` (Meldetexte, Kerntexte, Reaktionstexte, Reaktionstabelle, Simulator) anpassen.

## 6. B-3-Funde (deutsche Kern-Texte in englischer UI)

Behoben:
- Startseite: ausgefallene Wächter (Kern-Titel ⇒ `Waechter`-Enum, `Kerntexte.waechter`).
- Startseite und Export-Seite: Exporterinnerung (`Exporterinnerung.hinweis()` ⇒ `Exporthinweis`, `ue_export_*`).
- Startseite: „nur n prüfbar“ der Auswege (`auswegPruefbar: Int?`, `ue_ausweg_nur`).
- Meldetitel `LEIHNUTZER` (neu, gleich lokalisiert).

Nicht behoben (größer, eigener Auftrag):
- `Betriebsbild.signatur` (Betriebsdienst.kt:134, InfoSeite.kt:144) – Signaturstatus als Text; Enum nötig.
- `erweiterterSchutz.text` (InfoSeite:170) – Enum `ErweiterterSchutz` mit deutschem Text.
- `Auswegbefund.gruende` (WaechterSeite:151) und `Auswegbefund.maengel`.
- Exportprüfung-Gründe (Exportpruefung.kt:113,140,141,170–177; ExportSeite:275/279/341).
- `buildTyp` r8test-Konstante (Bedienung:680).
- Nachweisfluss.kt:279 „zu viele Rückfragen“.
- `Updatebild.start/letztes`, Updateregel-Texte mit Werten, Integritätstexte, Prozessenden.
- `Gesundheitseintrag.ausfall` (~73 Stellen).
- AUTO_REVOKE-Zeile; Meldetext `text`/`wasTun` (MeldungenSeite:215/217); Verweigert-Gründe der Pfade;
  `Kettenbefund.grund`; `Richtlinientexte.api` hartkodiert; `Sicherheitstag.titel`.
- Wochenbericht komplett deutsch (persistiert); Benachrichtigungs-Privatinhalte deutsch.
