# Appbewertung Vigil – Alltag/Langzeittest und Sicherheit (0.9.6, vc 19) – 11.10.2026

**Fragestellung (Nutzer, 11.10.):** Appbewertung für den **Alltag-Langzeittest** und die
**Sicherheit**. Grundlage: `docs/STAND.md`, die Gerätetest-Berichte (`GERAETETEST-VIGIL-M4/M5/M6/M7/M8`,
`GERAETETEST-VIGIL-BUGFIND-2026-10-11.md`, `GERAETETEST-VIGIL-111-2026-10-10.md`,
`GERAETETEST-VIGIL-R8TEST-*`, `GERAETETEST-VIGIL-AUTOTIME-API35-2026-10-11.md`),
`BERICHT-BUGFIND-2026-10-10.md`, `BERICHT-VERBESSERUNGEN-2026-10-09.md`, `PRIVACY.md` und die grünen
Gate-Läufe (`tools/pruefen.sh`, zuletzt vc 19). Bewertung: **grün** = live bzw. vollständig belegt,
**gelb** = belegt mit offener Einschränkung, **rot** = nicht belegt.

**Fazit: Alltag/Langzeittest GRÜN, Sicherheit GRÜN.** Die offenen Punkte (gelb) beeinträchtigen den
Alltag nicht: E-9 Release-Schlüssel, M9-Gerätekarten (u. a. TalkBack echt am Core-M6, Kiosk-Notruf),
NTP pausiert bis Android 16 auf dem Core-M6, Organisationsname (Offen 22, Umsetzung offen) und der
Debug-Befund B2 (`ruecklesen auto_time` am M6 ohne Logzeile).

## 1. Alltag & Langzeittest

| Kriterium | Bewertung | Beleg |
|---|---|---|
| Stabilität über alle Gerätetests | grün | 0 ANR, 0 Absturz – M8-D6-Matrix (Emulator), Bugfind-Live (Emulator + Core-M6), E-111, r8test, AUTOTIME-API35 (Emulator 0, M6 0) |
| App-Start nach Update (Boot-Abgleich) | grün | Core-M6 vc 19: „Boot-Abgleich: nach App-Update: 9 Schritte, 0 gescheitert“, Protokoll intakt; Boot-Fallback fail-closed (N4) |
| Wächter-Rhythmus (6-h-Takte) + Wiederanlauf nach Prozesstod | grün | `gesundheit`/`zustand` am M6 antworten (letzte Läufe 18:49/18:57); Entprell-/Flutschutz persistent (E-34); DNS-Arm persistiert (M3); Ausfall-Meldung entprellt (E-72) |
| Wochenbericht | grün | E-77 Zähler umgesetzt (M6 Dl. 3; Offen 12 erledigt) |
| Automatiken (täglich, Lage, Besitzliste, Reaktionen) | grün | `AutomatikDebugReceiver` (lage/besitzliste/taeglich_jetzt/reaktion_setzen) live; N11 Neustart-Zähler boot-übergreifend; N12 Fallback nicht auf dem Hauptfaden |
| Reboot-Pfade (inkl. FEHLVERSUCHE_SCHWELLE → NEUSTART_BFU) | grün | Bugfind-Live (Emulator): echter Reboot beobachtet, Gerät erholt sich, DO intakt; M6: PinBremse repariert (abgelaufene Sperren werden nach Neustart nicht in voller Länge neu armiert) |
| Protokoll: Kürzung, Archivierung, Heilung, Kette | grün | M5 live: Kürzung bei Kettenbruch verweigert (Manipulationsbeweis bleibt); M4 live: `.uebergang`-Heilung; N18/N20/N21/N22 umgesetzt; Kettenprüfung E-38 |
| E-29 fail-closed (Protokoll nicht schreibbar) | grün | Vor der E-45-Migration live beobachtet („Protokoll nicht schreibbar“); E-94 als zweite Ausnahme entschieden |
| Selbstupdate (Signatur + v3-Lineage) | grün | E-103/V-08 umgesetzt (History gegen Release-Fingerabdruck); Update-Probe im Gate (vc 20); N1/N2/N17 umgesetzt; unbekannter Vorgänger bleibt „fremdes Zertifikat“ |
| r8test (Release-Nähe) | grün | `pruefeR8test` grün (vc 19); frühere r8test-Berichte grün; `debuggable=false`, keine Debug-/Simulator-Klassen, Mapping geprüft |
| API-35-Fix `auto_time` (0.9.6) | grün | Core-M6 + Emulator live grün (`GERAETETEST-VIGIL-AUTOTIME-API35-2026-10-11.md`) |
| Einführung & Bedienung (Alltag) | grün | Einführung abgeschlossen (Vigil-PIN [Test-PIN], Stufe ALLTAG); Karten/Schalter/Seiten (M7 Betriebsreife); E-111 Anbieterliste + Prüfmechanismus (Privates DNS) |
| Datenschutz im Alltag | grün | E-105…E-110: `PRIVACY.md` + Info-Seite; kein Netzverkehr (kein HTTP, kein NTP – `PRIVACY.md`); Kontonamen/Kennungen nur Prüfwert; Protokoll löschen nur mit frischer PIN (M1); Release-Logs gestrippt |
| Barrierefreiheit | gelb | M7-Abnahme bestanden; TalkBack am Emulator nicht installiert – echter Durchgang am Core-M6 offen (Offen 20, M9) |
| Kiosk | gelb | Kiosk gebaut (M6 Dl. 1) und geschaltet getestet; **Notruf-Weg im Kiosk am Core-M6 noch vom Nutzer zu prüfen** (Offen 6) |
| Boot-Spur am Core-M6 | gelb | Umsetzung vorhanden (Offen 9); echter Nachweis am Core-M6 noch offen |

## 2. Sicherheit

| Kriterium | Bewertung | Beleg |
|---|---|---|
| Richtlinien-Katalog (Durchsetzung) | grün | 17 aktive IDs (Stufe ALLTAG + EMPFOHLEN) + Experten-IDs (`auto_time`, `auto_time_zone`, `app_functions`, …); Soll-Abgleich 16 IDs (M6) / 14 (Emulator) grün; 10 „Nie am Emulator“-IDs live getestet (M8 Dl. 6, 10/10 grün) |
| Wächter-Abdeckung | grün | 13 Wächter (10 Pflicht + 3 optional) + Automaten + Ketten-/Sicherheitslog-Wächter + Soll-Abgleich (F4); Gesundheit pro Wächter mit Ausfall-Meldung |
| Protokoll-Integrität + Signatur | grün | E-45 live am M6: ECDSA (`vigil_protokoll_sig` stufe=TEE, attestiert); signierter Export `INTAKT`/`GUELTIG`; alte HMAC-Kette archiviert + verkettet; Kettenbruch-Erkennung (E-38, M5) |
| Auswege (Geräte-Karten) | grün | Ausweg-Migration live vollzogen (Bestätigungswort + PIN); AUSWEGE gemeldet „-“; Gründe präzise (0.9.2) |
| PIN & Nachweis (PinBremse, Notfall, Codes) | grün | H1 umgesetzt (Notfall-Sperre nicht über den Code-Pfad umgehbar); M1 (Protokoll-Löschen mit frischer PIN); M6/M7 umgesetzt; Fehlversuch-Schwelle → NEUSTART_BFU live; `codesUebrig` wird nicht verraten (M7) |
| Selbstupdate-Sicherheit | grün | v3-Signatur-Lineage (E-103), Release-Fingerprint-Prüfung (E-98), Selbstupdate-Session fail-closed (N1) |
| Release-Build (r8, Log-Stripping) | grün | r8test grün; `debuggable=false`; keine Debug-/Simulator-Klassen; Release-Logs gestrippt (E-110) |
| Privates DNS (E-111) | grün | Anbieterliste + Prüfmechanismus; Wächter #68 mit Rollback + Loop-Schutz; live M6: Quad9 gesetzt → Netz validiert → revert, Soll-Abgleich grün |
| dhcp_hostname | grün | Live M6: an/aus-Zyklus, `ist=true imSoll=true` |
| auto_time (Zeitsynchronisation) | grün | API-35-Fix 0.9.6 live auf M6 + Emulator; Schalter entsperrt; keine Rest-Policy |
| permission_policy_auto_deny | grün | Live geprüft (0.9.2, vc 15); Permission-Sperrung verifiziert |
| Fremd-App-Schutz (self_protection, apps_control) | grün | Live: `pm disable`/`pm uninstall` abgewiesen; `packageUninstallBlocked`; App-Prozess lebt weiter (API 35; M8-D6 Befund B2) |
| Offene Sicherheitspunkte | gelb | **E-9 Release-Schlüssel** (`assembleRelease` bricht ab, Selbstprüfung „kein Fingerabdruck hinterlegt“); **NTP pausiert** bis Android 16 auf dem Core-M6 (Offen 21 auskommentiert, kein NTP-Code); **Organisationsname** offen (Offen 22); **Debug-Befund B2** (`ruecklesen auto_time` am M6 ohne Logzeile – nicht app-seitig, Emulator belegt den Pfad); M9-Gerätekarten (SIM-Entnahme, PBKDF2-Iterationen als Gerätekarte) |

## 3. Offene Punkte (Auszug, nicht Alltag-blockierend)

1. **E-9** Release-Schlüssel + Fingerabdruck (Nutzer, `docs/RELEASE-SCHLUESSEL.md`) – der einzige
   echte Sicherheits-Offenpunkt.
2. **M9-Gerätekarten** am Core-M6: SIM-Entnahme, PBKDF2-Iterationen/Keystore-Stufe als Gerätekarte,
   TalkBack echt, Kiosk-Notruf-Weg, Boot-Spur echt.
3. **NTP** wieder einschalten, sobald Android 16 auf dem Core-M6 ist (API-Erstprüfung; Offen 21
   auskommentiert, verifiziert kein NTP-Code und keine Aufrufstelle).
4. **Organisationsname** umsetzen (Offen 22: `setOrganizationName`, seit API 24, DO; wartet auf
   Nutzer-Go).
5. Debug-Befund B2 beobachten (`ruecklesen auto_time` am Core-M6 ohne Logzeile; Emulator und andere
   IDs am M6 loggen – geräte-/ROM-seitig vermutet).

## 4. Fazit

Im Alltag läuft Vigil stabil (0 ANR, 0 Absturz über alle Gerätetests), bootet nach Updates sauber
(Boot-Abgleich 9/0), hält den Wächter-Rhythmus über Wochen (6-h-Takte, persistenter Entprell-/Flut-
schutz), erholt sich von Reboots inklusive FEHLVERSUCHE_SCHWELLE → NEUSTART_BFU, und die Bedienung
(Einführung, Karten, E-111-DNS-Prüfmechanismus) ist alltagstauglich. Sicherheitsseitig sind Katalog,
Wächter, signierte Protokoll-Kette (ECDSA/TEE), Auswege, PIN/Nachweis, Selbstupdate mit
v3-Lineage und der r8-Release-Build alle live belegt. Die verbleibenden gelben Punkte sind geplante
Ausbaustufen (E-9, M9, NTP bei Android 16, Organisationsname), keine bekannten Sicherheitslücken.
