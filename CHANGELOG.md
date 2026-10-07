# Änderungen

## Unreleased (Vorbereitung 0.2.0) – M1 Kern, Durchlauf 1 – 07.10.2026

- `:kern/modell`: `KatalogId`, `Richtlinie` (Ebene, Zuordnung, Wirkungsart, Risiko, Prüfregeln), `Stufe`/`Zusatz`/
  `Richtlinienwahl`, `Richtlinienzustand` (Soll/Ist), `Herkunft` (5, Plan §2.6), `PinNachweis` (Token ohne Inhalt in
  `toString`), `Fakten` (Feldnamen wie Warden-Vektoren), `Anfrage`, `Plan`/`Schritt`, `Urteil`
  (`Erlaubt`/`Bestaetigung`/`Verweigert`), `Pruefcode` (19 Plan-Codes + `FAKTEN_UNLESBAR`), `Pruefregel`.
- `:kern/katalog`: 48 Katalog-IDs – 26 Kern (Alltag 16, Festung +8, Einzelschalter 2), 7 Zusatz Unterwegs,
  15 Experte (≤ 20, E-10); `location_enforce` Experte (E-6), `date_time` heißt `config_date_time`.
- `:kern/profil`: Alltag ⊂ Festung, Zusatz Unterwegs additiv, Einzelschalter außerhalb; `wirksam(…)` (`frp_policy`
  nur mit FRP-Konto), Stufenwechsel als Zielzustand, Diff (erst aus, dann ein).
- `:kern/pruefstelle`: Port von Warden `pruefstelle/` (L1 Trio/ADB, L2 Kiosk, L3 Pakete, L4 Eingabe, L5 Netzweg,
  L6 Komplexität, L7 Update, L8 Uhr, L9 Löschen, L11 Freigaben), Relevanzliste, fail-closed; Vigil-Abweichungen:
  kein Import (E-7), jede fremde Kiosk-App ⇒ L2D (E-12), nur `required_password_complexity` (L6).
- `:kern/ports`: `FaktenQuelle`, `Massnahme`/`Massnahmen` mit Vollständigkeitsprüfung „jede ID genau eine Maßnahme“.
- `:testing`: Warden-Vektor-Adapter, kotest-Generatoren, `Eigenschaft.fuerAlle` (kapselt `runBlocking`), Fakes.
- Tests: 148 Warden-Vektoren eingefroren (124 anwendbar und grün, 24 begründet ausgeschlossen), alle 20 Codes
  getroffen; 15 Prüfstellen- und 5 Profil-Eigenschaften (je 2 000 Fälle); Konsist: `:kern/src/main` importiert nur
  Stdlib/kotlinx-serialization/sich selbst, Geheimnisträger überschreiben `toString`.
- `tools/emulator.sh provisionieren`: Device Owner mit Wiederholung (Befund 1 aus dem M0-Emulatortest), README-Hinweis.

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
