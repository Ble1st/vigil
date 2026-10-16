# Changelog-Teil „auswerter“ (Branch `f/auswerter`, 16.10.2026)

Zwei Auswerter über vorhandene Protokollquellen, je eine neue Seite im Bereich **Protokoll**: **Netzverkehr**
(Domains je App aus dem Netzprotokoll #58) und **Entsperr-Chronik** (Keyguard-Tags des Sicherheitsprotokolls #9).
Kein neuer Wächter, keine neue Ereignisart, Tag → Stufe-Tabelle unverändert.

## 1. CHANGELOG-Absätze (für „## Unveröffentlicht nach 0.9.8“)

- **Auswerter „Netzverkehr“ (Domains je App):** Jeder vom Netzprotokoll (#58, `network_logging`) abgeholte Stapel
  geht zusätzlich an `kern/auswertung/Netzverkehr` und wird in `waechter/netzverkehr.json`
  (`:daten/NetzverkehrSpeicher`) gezählt: je App die angefragten Hostnamen (`DnsEvent.hostname`, vereinheitlicht)
  mit erstmals/zuletzt/Anzahl, dazu je Tag nur die **Zahl** der Verbindungen ohne DNS-Namen – `:geraet/Netzprotokolle`
  vergleicht die Zieladresse einer `ConnectEvent` im Speicher mit den DNS-Antworten **desselben Stapels**
  (neues Feld `Netzeintrag.ohneName`, Loopback zählt nicht); Adressen und Ports landen nicht in der Auswertung.
  Fenster statt Löschfunktion: jedes Schreiben beschneidet auf 30 Tage (nach `zuletzt`), 300 Domains je App, 150
  Apps; der 6-h-Lauf (`Netzverkehrdienst.pflegen`) wendet das Fenster auch ohne neuen Stapel an.
  **Grundlinie:** Knopf „Grundlinie jetzt festlegen“ (frische PIN) friert die Domains je App ein, danach ist jede
  weitere Domain „neu seit Grundlinie“ und wird je Stapel gezählt; ohne Grundlinie lernt der Auswerter 7 Tage ab dem
  ersten Stapel und legt sie dann selbst fest (Zeitpunkt entscheidet, nicht der Lauf). **Schalter „Domains
  aufzeichnen“** (Standard: an, solange `network_logging` im Soll ist; unlesbares Soll ⇒ aus; Umschalten nur mit
  PIN; Zeile SICHERHEIT ohne Domains). Seite „Netzverkehr“: App-Liste (Name, Domains, davon neu, Verbindungen ohne
  Namen), Detail je App (zuletzt gesehen zuerst, Markierung „neu“, Filter „Nur neue“), Hinweise zu den Grenzen.
  Kein Ereignis je Domain, keine Domain im Log/Protokoll. **Datenschutz:** `netzverkehr.json` ist nicht im Export
  (Konsist `AuswerterRegelnTest`), nicht im Backup und wird mit „Protokoll löschen“ (E-108) zusammen mit dem
  Netzprotokoll entfernt.
- **Entsperr-Chronik:** Die Ablage des Wächters `SICHERHEITSPROTOKOLL` ist in `Dienste` mit
  `Entsperrdienst.ablage(...)` umhüllt – alles, was der Wächter sichert (laufend und vor dem Neustart), geht auch an
  `kern/auswertung/Entsperrchronik`: `KEYGUARD_DISMISSED` = entsperrt, `KEYGUARD_DISMISS_AUTH_ATTEMPT` = Versuch
  ok/fehlgeschlagen mit Methode, `KEYGUARD_SECURED` = gesperrt. Methode laut SDK-Doku `SecurityLog`
  (compileSdk 37): Feld [1] **1 = starke Methode (PIN/Muster/Passwort), 0 = sonst (Biometrie)** – nicht „2 =
  Biometrie“; `KEYGUARD_DISMISSED` übernimmt die Methode eines erfolgreichen Versuchs ≤ 10 s davor. Speicher
  `waechter/entsperrungen.json` (`:daten/EntsperrSpeicher`), Fenster 30 Tage / 3 000 Einträge, Doppelte fallen weg.
  Seite „Entsperr-Chronik“: Tagesübersicht (Datum, Entsperrungen, Fehlversuche, erste/letzte Entsperrung, davon
  nachts 23–6 Uhr Ortszeit als Badge), Detail je Tag als Liste; Hinweis „braucht `security_logging`, vor dem
  Einschalten keine Daten“.
- **Debug:** neuer `AuswerterDebugReceiver` (nur `src/debug`, DUMP): `netzverkehr_einspeisen`,
  `netzverkehr_grundlinie`, `netzverkehr_pflegen`, `netzverkehr_stand`, `entsperr_einspeisen`, `entsperr_stand`.
- **Tests:** `:kern` `NetzverkehrTest` (11, inkl. Eigenschaft Obergrenzen/Fenster), `EntsperrchronikTest` (5);
  `:daten` `AuswerterSpeicherTest` (4: Roundtrip, keine Adresse/Port in der Datei, Fenster, unlesbar heilt, nicht im
  Export, „Protokoll löschen“); `:ui` `AuswerterComposeTest` (7, u. a. Grundlinie nur mit PIN gegen echte
  `Nachweisstelle`), Roborazzi `netzverkehr`, `netzverkehr_app`, `entsperrchronik`, `entsperr_tag` hell/dunkel (neu,
  feste Zone Europe/Berlin); Konsist `AuswerterRegelnTest` (3: Aufbewahrung ≤ 30 als Konstante, Speicher nur durch
  das Fenster, Export kennt beide Dateien nicht).

## 2. Notizen für STAND.md / features.md / PRIVACY.md / README

**STAND.md** – Kurzstatus ergänzen:
> **Auswerter (16.10.2026, Branch `f/auswerter`):** Seite „Netzverkehr“ (Domains je App aus #58,
> `kern/auswertung/Netzverkehr`, `waechter/netzverkehr.json`, Fenster 30 Tage/300 Domains je App/150 Apps,
> Grundlinie mit PIN oder automatisch nach 7 Tagen Lernphase, Schalter „Domains aufzeichnen“) und Seite
> „Entsperr-Chronik“ (Keyguard-Tags aus #9 über die umhüllte Ablage des Wächters, `waechter/entsperrungen.json`,
> 30 Tage/3 000 Einträge). Kein neuer Wächter, keine neue Ereignisart. **Nicht** am Gerät geprüft.

Unter dem Abschnitt Netzprotokoll #58 (E-14): „Kein Auswerter.“ ersetzen durch „Auswerter ‚Netzverkehr‘ seit
16.10.2026 (siehe oben); das Netzprotokoll selbst bleibt ≤ 7 Tage.“

**features.md** – im Bereich Protokoll: „Netzverkehr – welche Domains jede App anfragt, neu seit Grundlinie markiert
(Experte, braucht `network_logging`)“ und „Entsperr-Chronik – Entsperrungen und Fehlversuche je Tag, nachts
hervorgehoben (braucht `security_logging`)“.

**PRIVACY.md** – Tabelle (Zeile nach „Netzprotokoll“) einfügen:
> | Auswertung „Netzverkehr“ (nur mit Netzprotokoll, Schalter „Domains aufzeichnen“, Standard an solange
> `network_logging` im Soll) | Welche Domains jede App anfragt, neue Domains erkennen | Paketname, angefragter
> Hostname, erstmals/zuletzt gesehen, Anzahl; je Tag nur die **Zahl** der Verbindungen ohne DNS-Namen – **keine**
> Adressen, Ports oder Inhalte | interner Speicher (`waechter/netzverkehr.json`) | ≤ 30 Tage, ≤ 300 Domains je App,
> ≤ 150 Apps; Löschung mit „Protokoll löschen“; nicht im Export, nicht im Backup |
> | Entsperr-Chronik (nur mit Sicherheitsprotokoll) | Entsperrungen und Fehlversuche nachvollziehen | Zeitpunkt, Art
> (entsperrt, Versuch ok/fehlgeschlagen, gesperrt), Methode (Displaysperre/Biometrie/unbekannt) | interner Speicher
> (`waechter/entsperrungen.json`) | ≤ 30 Tage, ≤ 3 000 Einträge; nicht im Export, nicht im Backup |

Unter Aufbewahrung ergänzen: „Auswertung Netzverkehr: höchstens 30 Tage nach letzter Sichtung einer Domain; Entsperr-
Chronik: höchstens 30 Tage und 3 000 Einträge.“ Unter „Protokoll löschen“: „… und die Auswertung ‚Netzverkehr‘“.
Satz zum Export: „Der Export enthält weder Netzprotokoll noch Netzverkehr noch Entsperr-Chronik (Domains und
Entsperrzeiten verlassen das Gerät nie).“ Geprüft: `Exporteur` schreibt nur Protokollkette, Kopf, Lagebericht,
`schluessel.json`, Archive; `lagebericht.json` enthält keine Netzdaten; `export_debug` nutzt denselben Exporteur.

**README:** keine Pflicht; optional in der Funktionsliste die zwei Seiten nennen.

## 3. Emulatortest (API 35, Device Owner, Debug-Build)

Abkürzungen: `A="adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.AuswerterDebugReceiver --es befehl"`,
Log: `adb logcat -d -s VigilDebug:I Vigil:I`.

**Netzverkehr, synthetisch**
1. Ohne `network_logging` im Soll: Protokoll → „Netzverkehr“: Banner „Netzprotokoll ist aus“, Knopf führt zur
   Richtlinie `network_logging`; Schalter „Domains aufzeichnen“ aus (Standard). `$A netzverkehr_einspeisen --es paket
   com.android.chrome --es domains "example.org,a.example"` ⇒ Log `netzverkehr_einspeisen …: Netzverkehr:
   Aufzeichnung aus` (nichts gespeichert).
2. Schutz → Katalog → `network_logging` einschalten (Experte). Erneut einspeisen ⇒ `Netzverkehr: 1 Apps, 0 neue
   Domains im Stapel`. Seite: Zeile „Chrome“ mit „2 Domains“ (ohne Grundlinie kein „davon … neu“), Abschnitt
   Grundlinie „Lernphase bis <jetzt + 7 Tage>“.
3. `$A netzverkehr_einspeisen --es paket com.android.chrome --es domains "example.org" --ei ohne_name 3` ⇒ Zeile
   „2 Domains · 3 Verbindungen ohne Namen“; Detail: „3 Verbindungen ohne DNS-Namen (Adressen nicht gespeichert)“.
4. Grundlinie per Knopf „Grundlinie jetzt festlegen“ (PIN) **oder** `$A netzverkehr_grundlinie`; Protokoll zeigt
   Zeile SICHERHEIT „Netzverkehr: Grundlinie festgelegt (PIN|Debug, 2 Domains in 1 Apps)“.
5. `$A netzverkehr_einspeisen --es paket com.android.chrome --es domains "neu.example,example.org"` ⇒ Log „1 neue
   Domains im Stapel“; Seite: „Neu seit Grundlinie: 1 Domain in 1 App.“, „Letzter Stapel (…): 1 neue Domain.“,
   Chrome „2→3 Domains · davon 1 neu“; Detail: Badge „neu“ an `neu.example`, Filter „Nur neue“ zeigt nur diese.
6. Lernphase (ohne Grundlinie): App-Daten nicht nötig – `$A netzverkehr_einspeisen --es paket x.y --es domains
   alt.example --ei vor_tagen 8` in einem frischen Stand (vorher „Protokoll löschen“, entfernt `netzverkehr.json`),
   dann `$A netzverkehr_pflegen` ⇒ Log „…, Grundlinie automatisch gesetzt“; Seite „Grundlinie vom …, automatisch nach
   der Lernphase.“
7. Fenster: `$A netzverkehr_einspeisen --es paket x.y --es domains uralt.example --ei vor_tagen 31` ⇒ nichts
   aufgenommen (`netzverkehr_stand` unverändert).
8. Schalter „Domains aufzeichnen“ aus (PIN) ⇒ Banner „Aufzeichnung aus“, Zeile SICHERHEIT, Einspeisen ⇒
   „Aufzeichnung aus“. Danach wieder an.
9. Datenschutz: `$X export_debug` (ExportDebugReceiver), dann `adb exec-out run-as de.ble1st.vigil cat
   files/vigil-export-debug.zip > e.zip; unzip -l e.zip` ⇒ nur `protokoll.jsonl`, `kopf.json`, `lagebericht.json`,
   `schluessel.json`, `manifest.json`, `signatur.json` (ggf. Archive) – kein `netz*`; `unzip -p e.zip | grep -c
   neu.example` ⇒ 0. Protokoll → „Protokoll löschen“ (PIN) ⇒ `run-as … ls files/waechter` ohne `netzverkehr.json`.

**Netzverkehr, echter Verkehr**
1. `network_logging` an, `adb shell am start -a android.intent.action.VIEW -d https://example.org`.
2. Stapel erzwingen: `adb shell dpm force-network-logs` (Shell-Befehl von `DevicePolicyManagerService`, ruft die
   `@TestApi` `DevicePolicyManager.forceNetworkLogs()` – im SDK-Quelltext: „Makes all accumulated network logs
   available to DPC in a new batch. If throttled, returns time to wait in milliseconds, otherwise 0“). Bei Drosselung
   meldet der Befehl die Wartezeit; dann warten und wiederholen. Ohne den Befehl kommt ein Stapel erst nach ~1 200
   Ereignissen bzw. periodisch (~1,5 h). **Am Emulator nicht von mir geprüft** (kein adb erlaubt) – bitte Ausgabe
   protokollieren; falls `dpm` den Befehl nicht kennt: `adb shell cmd device_policy` ohne Argument listet die
   verfügbaren Befehle.
3. `adb logcat -d -s Vigil:I | grep Netzprotokoll` ⇒ `Netzprotokoll: n Ereignisse aus Stapel … übernommen, jetzt …
   Einträge; Netzverkehr: k Apps, m neue Domains im Stapel`; Seite Netzverkehr zeigt den Browser mit `example.org`.

**Entsperr-Chronik**
1. Ohne `security_logging`: Seite zeigt Banner „Sicherheitsprotokoll ist aus“ + Knopf zur Richtlinie, „Tage (0)“.
2. `$A entsperr_einspeisen --ei entsperrungen 3 --ei fehl 2` ⇒ Log `entsperr_einspeisen 11 Einträge: Entsperr-Chronik:
   11 Keyguard-Einträge, jetzt 11 gespeichert`; Seite: heutiger Tag „3 Entsperrungen · erste …, letzte …“, Badge
   „2 Fehlversuche“. Erneut dasselbe ⇒ zusätzliche Einträge (neue Zeitstempel).
3. `$A entsperr_einspeisen --ez nachts true --ei entsperrungen 2 --ei fehl 0 --ez biometrie true` ⇒ Vortag mit Badge
   „1 nachts“ (23:30) bzw. heutiger Tag „1 nachts“ (23:50/0:10 je nach Tageswechsel); Detail: „nachts“-Badge, Methode
   „Biometrie“.
4. `$A entsperr_stand` ⇒ je Tag `entsperrungen=… fehl=… nachts=…`.
5. Echt: `security_logging` an, am Emulator mit Displaysperre (Snapshot `vigil-do-gesperrt`) einmal falsche PIN, dann
   richtige; `adb shell dpm force-security-logs` (analog, gedrosselt) oder 6-h-Lauf/„Jetzt prüfen“ ⇒ Tag mit
   1 Fehlversuch, 1 Entsperrung; Methode „Displaysperre“.

**Nur am Core-M6 prüfbar:** Methode bei Fingerabdruck-Entsperrung (Feld „strength“ = 0 erwartet) und Smart-Lock/
Trust-Agent-Entsperrung (nur `KEYGUARD_DISMISSED`, Methode unbekannt); echte Verkehrsmengen (Obergrenzen, Dateigröße,
Laufzeit des JSON-Schreibens je Stapel); Verhalten mit Privatem DNS/VPN/Chrome-„Sicheres DNS“ (Hinweistexte).

## 4. Entscheidungen, Annahmen, offene Punkte

- **E-14 / Invariante (Entscheidung für den Autor):** E-14 verbietet die Speicherung von Zielen **nicht** (das
  Netzprotokoll speichert Zielhost und Port schon heute, ≤ 7 Tage). Daher Schalter-Standard **an**, solange
  `network_logging` im Soll ist (das selbst Experte und Standard aus ist). **Aber:** die Auswertung hält Domains je App
  bis **30 Tage** – länger als die 7 Tage von E-14. Vorschlag: neue Invariante „E-14a: abgeleitete Auswertung
  Netzverkehr ≤ 30 Tage, nur Hostnamen + Zähler, nie Adressen/Ports, nie Export/Backup, gelöscht mit ‚Protokoll
  löschen‘“ (Konsist `AuswerterRegelnTest` sichert ≤ 30). Lehnt der Autor das ab: `Netzverkehr.AUFBEWAHRUNG_TAGE`
  auf 7 setzen (eine Konstante) oder den Schalter-Standard auf aus stellen (`Netzverkehr.aufzeichnen`: `?: false`).
- **Konsist „kein Löschcode“:** Die Regel verbietet in `:kern` Namen mit „loesch“/„wipe“ und `wipeData/wipeDevice`
  überall. Die Bereinigung heißt `beschneiden` und läuft als Fenster bei **jedem Schreiben** (und im 6-h-Lauf als
  „Schreiben ohne Änderung“). `NetzverkehrSpeicher.loeschen()` liegt in `:daten` (wie `NetzprotokollSpeicher`) und
  wird nur von „Protokoll löschen“ (E-108) gerufen.
- **„Verbindung ohne DNS-Namen“** ist eine Näherung: Abgleich nur innerhalb eines Stapels (Adressen werden nie
  gespeichert, also kein Abgleich über Stapel); Antworten aus einem früheren Stapel zählen fälschlich als „ohne
  Namen“. Auf der Seite erklärt. `DnsEvent.getInetAddresses()` liefert höchstens 10 Adressen.
- **Hinweistexte geprüft/formuliert:** Netzprotokoll = DNS-Anfragen über den System-Resolver + **TCP**-Verbindungen
  (`ConnectEvent`-Doku „TCP connect event“), daher kein UDP/QUIC. Privates DNS (DoT) verbirgt Namen **nicht** (läuft
  über den System-Resolver). Eigenes DoH einer App / fest eingetragene Adressen ⇒ nur „ohne Namen“. VPN verbirgt
  Namen nur, wenn DNS am System-Resolver vorbei aufgelöst wird. Der „System-DNS-Cache“ verbirgt nach meinem Stand keine
  Namen (der Resolver meldet die Anfrage auch bei Cache-Treffern); verborgen wird durch **App-eigene** Caches und
  gehaltene Verbindungen – so formuliert. Nicht am Gerät belegt.
- **Grundlinie:** Domain-Flag `grundlinie` statt eigener Menge; was über Fenster/Obergrenze herausfällt und wiederkommt,
  gilt erneut als neu (erklärt). Automatische Grundlinie ab `beginnMs + 7 Tage` (erster Stapel mit DNS-Namen).
- **Unlesbare Datei:** Seite „nicht lesbar“; der nächste Stapel bzw. das nächste Schreiben beginnt neu (nur
  abgeleitete Zähler gehen verloren). Bewusst, damit sich die Auswertung selbst heilt.
- **Entsperr-Chronik und „Protokoll löschen“:** nicht gelöscht – konsistent mit dem gesicherten Sicherheitsprotokoll
  (`sicherheitsprotokoll.json`), aus dem sie abgeleitet ist und das „Protokoll löschen“ ebenfalls nicht entfernt.
  Offener Punkt für den Autor (DSGVO Art. 17: beide gemeinsam aufnehmen?).
- **Wochenbericht:** weggelassen – `Wochenbericht.kt` hat kein Muster für einen Satz aus externen Zählern (nur
  Protokollzeilen und feste `Berichtsfakten`-Felder); ein neues Feld hätte Berichtsform/Speicher/UI berührt.
- **Kein Wächter, keine Ereignisart, kein Seite-Enum-Eintrag** (Routen nur über `navigate(...)` erreichbar, Konsist
  „jede Route erreichbar“ grün).
- **Merge-Risiken (geteilte Dateien, nur kleine Blöcke):** `app/Dienste.kt` (Ablage-Hülle im
  `sicherheitswaechter()`, eine Zeile im 6-h-Block, `val entsperrchronik` nach `netz`), `app/Bedienung.kt` (Block
  „Auswerter“ vor `companion object`, zwei Importe), `daten/Daten.kt` (`beimLoeschen`, zwei Speicher am Ende, zwei
  Importe), `ui/Oberflaeche.kt` (zwei Interfaces am Ende der Liste), `ui/navigation/VigilNavigation.kt` (Importe,
  zwei Parameter im `Protokoll`-Ziel, vier `composable` nach `ExportPruefen`, Konstante am Dateiende),
  `ui/protokoll/ProtokollSeite.kt`, `ProtokollRouten.kt`, `app/src/debug/AndroidManifest.xml` (Receiver am Ende),
  `kern/protokoll/Netzprotokoll.kt` (Feld `ohneName`), `geraet/Netzprotokolle.kt`, `app/Netzdienst.kt`.
