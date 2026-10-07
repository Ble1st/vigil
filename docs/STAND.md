# Stand Vigil

**Stand:** 07.10.2026 · Version 0.1.0 (versionCode 1) · Meilenstein **M0 Durchlauf 1 umgesetzt**, Emulatortest offen.

## Erledigt (M0, Durchlauf 1)

- Gerüst mit 10 Modulen und `build-logic/` (6 Plugins); Pflicht-Build grün
  (`pruefeModulgraph testDebugUnitTest lintDebug detekt assembleDebug`).
- `pruefeModulgraph` nachweislich rot bei absichtlichem Verstoß `:waechter → :geraet`, danach wieder grün.
- `:design` (Wald-Tokens, Theme, 8 Komponenten, Kontrast-Test, Roborazzi-Katalog), `:ui` (Platzhalter aller Seiten),
  `:app` (MainActivity → `VigilApp()`), `device_admin.xml` ohne `wipe-data`, `VigilAdminService`-Hülle, Startsymbol.
- AVD `vigil-api35` angelegt (Systemabbild API 35 `google_apis` x86_64), Port 5556. Snapshot `vigil-do-basis` gibt es
  noch nicht.

## Nächste Schritte

1. **Sonnet-Emulatortest M0** (V-M0-01…04): `tools/emulator.sh start`, APK installieren, `dpm set-device-owner`,
   Start hell/dunkel, 200 % Schrift, DAS gebunden (`dumpsys device_policy`); danach
   `tools/emulator.sh snapshot-sichern` → `vigil-do-basis`. Bericht `docs/tests/EMULATORTEST-M0-1-<datum>.md`.
2. Danach M1 (`:kern`: Modell, Katalog, Prüfstelle L1–L11, Änderungspfad, Vektoren, Eigenschaften).
3. Rückfragen an den Nutzer nur für E-9 (Release-Schlüssel, vor M7) und E-20 (`locksettings`, vor M5).
