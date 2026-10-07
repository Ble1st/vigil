# Stand Vigil

**Stand:** 07.10.2026 · Version 0.1.0 (versionCode 1) · Meilenstein **M1 Kern, Durchlauf 1 von 3 umgesetzt**
(Modell, Katalog, Profile, Prüfstelle, Vektoren, Eigenschaften). M0 am Emulator grün
(`docs/GERAETETEST-VIGIL-M0-2026-10-07.md`).

## Erledigt

### M0 (Gerüst)

- 10 Module, `build-logic/` (6 Plugins), `pruefeModulgraph`, Konsist-Grundregeln, `:design` (Wald), `:ui`
  (Platzhalter), `device_admin.xml` ohne `wipe-data`, `VigilAdminService`-Hülle, Startsymbol, AVD `vigil-api35`,
  Snapshot `vigil-do-basis`.

### M1 Durchlauf 1 (`:kern`, `:testing`)

- Pakete `modell`, `katalog`, `profil`, `pruefstelle`, `ports` (1 191 Zeilen `main`).
- Katalog 48 IDs: 26 Kern, 7 Zusatz Unterwegs, 15 Experte (≤ 20).
- Prüfstelle L1–L11 als reine Funktionen, 20 Codes (19 laut Plan-Tabelle + `FAKTEN_UNLESBAR`).
- Warden-Vektoren eingefroren unter `kern/src/test/resources/vektoren/` (Herkunft und SHA-256 in der README dort):
  148 Fälle, 124 anwendbar und grün, 24 begründet ausgeschlossen (10 Import, 4 `password_quality`, 1 zulässige
  fremde Kiosk-App, 9 JSON-Schema der JNI-Grenze); alle 20 Codes getroffen.
- 20 Eigenschaften (P1–P15 Prüfstelle, PR1–PR5 Profile) mit kotest-property, je 2 000 Fälle, fester Startwert.
- 186 Tests in `:kern`, 12 Konsist-Regeln; Pflicht-Build grün.
- `tools/emulator.sh provisionieren` (Device Owner mit Wiederholung, Befund 1 M0).

## Offen in M1 (Durchlauf 2/3)

1. `plan` (Auftrag → Schritte mit `unterstuetzt`), `aenderung` (der eine Pfad mit Ports `Geraet`, `SollSpeicher`,
   `Protokoll`, `Uhr`), Pfad-Eigenschaften (ABGLEICH/REAKTION nie Aus-Schritte, Kachel nur mit Nachweis).
2. `sicherheit`: FrischePin (30 s, Epoche, einmalig), PIN-Hash-Logik (Verfahren festlegen, E-3), PinBremse.
3. `ereignis` (Pipeline-Gerüst, 30 Ereignisarten §5.5), `reaktion` (Tabelle), `protokoll` (Zeilenformat,
   Kettenprüfung), `bericht`, Prüfstellen-Selbsttest; eigene Vigil-Vektoren (`format: vigil-testvektoren`).
4. Danach Sonnet-Rauchtest V-M1-01 (App unverändert lauffähig).

## Nächste Schritte

- M1 Durchlauf 2 (Opus): Punkte 1–2 oben.
- Rückfragen an den Nutzer nur für E-9 (Release-Schlüssel, vor M7) und E-20 (`locksettings`, vor M5).
