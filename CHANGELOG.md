# Änderungen

## 0.1.0 (versionCode 1) – M0 Gerüst – 07.10.2026

- 10 Module nach Plan §2.1/E-15 (`:app`, `:kern`, `:geraet`, `:daten`, `:waechter`, `:laufzeit`, `:design`, `:ui`,
  `:testing`, `:pruefung-architektur`), `build-logic/` mit 6 Convention-Plugins, Version Catalog mit festgelegten
  stabilen Versionen.
- `pruefeModulgraph` (erlaubte Modulrichtungen) und Konsist-Grundregeln (Importgrenzen, kein Löschcode, keine
  Simulatoren in `main`, höchstens drei Activities, Systemplanung nur in `:laufzeit`).
- `:design`: Wald-Tokens hell/dunkel (aus Warden Stil Wald „Ruhe“), `VigilTheme` ohne dynamische Farben, Typografie,
  Formen, Abstände, 8 Grundkomponenten, eigene Status-Symbole; Kontrast-Test, Komponentenkatalog mit
  Roborazzi-Referenzbildern (hell/dunkel, 100 %/200 %).
- `:ui`: NavHost mit typsicheren Routen und Platzhaltern für alle 25 Seiten der Bildschirmliste (§3.4), Nachweis als
  Dialog-Route; Test: jede Route registriert, 200 % Schrift ohne Abschneiden.
- `device_admin.xml`: `limit-password`, `watch-login`, `force-lock`, `disable-keyguard-features`, `disable-camera`,
  `support-transfer-ownership`; kein `wipe-data` (E-8). Hülle `VigilAdminService` (DeviceAdminService) in `:laufzeit`.
- Eigenes adaptives Startsymbol mit Monochrom-Ebene (E-16).
- detekt (CLI, leere Baseline), Lint-Konfiguration, GitHub-Actions-CI, `tools/emulator.sh`,
  `tools/emulator-einrichten.sh` (AVD `vigil-api35`, Port 5556).
