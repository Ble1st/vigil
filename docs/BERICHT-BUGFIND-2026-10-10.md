# Tiefer Bugfind — Vigil (repo-weit, read-only)

**Methodik:** 4 parallele Subagenten (PIN/Nachweis, Protokoll-Kette, Richtlinien/Wächter, Selbstupdate) + manuelle Komplettprüfung aller `app/`-, `laufzeit/`- und `ui/`-Dateien + Spot-Verifikation jedes offenen Subagent-Fundes im Code. **Keine Code-Änderungen, nichts gepusht.** Alle Funde unten sind gegen den aktuellen Quellstand (HEAD `4e0fb91`) verifiziert.

**Bilanz: 1 HOCH, 7 MITTEL, 24 NIEDRIG + 2 Design-Notizen.**

---

## HOCH

### H1 — Notfall-Sperre (#43/E-83) über den Wiederherstellungscode-Pfad umgehbar
`kern/sicherheit/Nachweisstelle.kt`: `pinPruefen` (225/229), `codePruefen` (326) und `biometrieBestanden` (509) prüfen `notfallAktiv()` — **`codeVorpruefen` (396), `pinMitCode` (435) und `codeUndPin` (449) nicht**. Die UI ist während der Sperre erreichbar: `PinAendernViewModel.kt:117,176` ruft beide Pfade direkt (seine `gesperrt()`-Anzeige ist nur die Bremse), der Link „PIN vergessen" steht in `NachweisDialoge.kt:146-149`, die Navigation stellt ihn bereit (`VigilNavigation.kt:125`). **Mechanismus:** Mit einem gültigen Code wird während der Notfall-Sperre die neue PIN persistiert, der Code verbraucht und die Bremse zurückgesetzt; nach dem anschließenden NEUSTART_BFU-Reboot ist die neue PIN aktiv — die Sperre „jede Eingabe falsch bis zum Neustart" ist damit aufgehoben, ohne dass der Notfall-PIN-Inhaber etwas merkt. **Testlücke:** `NotfallPinTest` deckt nur `pinPruefen`/`biometrieBestanden`. **Fix:** `notfallAktiv()` in `codeVorpruefen` und `codeUndPin` prüfen (als Fehlversuch zählen, Sperre halten) + Regressionstest.

---

## MITTEL

### M1 — E-108 „Protokoll löschen" ohne jeglichen Nachweis, selbstverwischend *(neu, manuell gefunden)*
`ProtokollSeite.kt:127-147` (Knopf + Dialog) → `ProtokollViewModel.loeschen()` (209-213) → `Bedienung.protokollLoeschen()` (`Bedienung.kt:248`) → `DatenProtokoll.loeschen()` — **keine frische PIN**, im Gegensatz zu jeder anderen zerstörerischen Aktion (E-49, E-55, E-23, E-51). STAND dokumentiert es als „Knopf mit Bestätigungsdialog" (DSGVO Art. 17) — aber das widerspricht dem eigenen Bedrohungsmodell: Die PIN existiert genau gegen kurzzeitigen Zugriff auf das *entsperrte* Gerät. Dazu verwischt sich die Löschung selbst: Es wird keine Zeile über die Löschung geschrieben, die nächste Kette beginnt bei n=1, der Kettenwächter prüft nur die *aktuelle* Datei. Jemand mit kurzzeitigem Zugriff löscht die gesamte Manipulationsspur — inklusive der Spuren eigener Versuche, bevor Wochenbericht oder Export sie sichern. **Fix:** frische PIN im selben Vorgang (`mitPin`) verlangen; hilfsweise Lösch-Vermerk + Mitteilung, bevor die Datei fällt.

### M2 — Melder erkennt einen stummgeschalteten GEFAHR-Kanal nicht
`laufzeit/melder/Melder.kt:82-90`: `bereit()` prüft nur `POST_NOTIFICATIONS` + globale `areNotificationsEnabled()`. `nm.notify()` wirft **nicht**, wenn der Kanal `IMPORTANCE_NONE` hat → GEFAHR-Meldungen werden still verworfen, `erfolg()` meldet den Melder gesund. Ein stummgeschalteter „gefahr"-Kanal schweigt sämtliche Alarme, ohne Ausfall. **Fix:** Kanal-Wichtigkeit pro Kanal in `bereit()` prüfen (`nm.getNotificationChannel(...).importance`), bei Aus Sperre melden.

### M3 — Dnswaechter: Vor-Zustand nicht persistiert (Privacy-Downgrade nach Prozesstod)
`laufzeit/takt/Dnswaechter.kt:56-57,140-144`: `arm` ist `@Volatile` im Speicher; nach Prozesstod ist `vorher = null` → Rollback landet in „opportunistisch", auch wenn der Nutzer zuvor einen *anderen* strengen Host eingestellt hatte. **Fix:** Vor-Zustand über `DateiMerker` persistieren.

### M4 — Protokoll-Archivierung/Löschung nicht crash-atomar (dauerhafter falscher Bruch)
`daten/protokoll/JsonlProtokollDatei.kt:201-231` (`archivieren`: zwei Renames; `loeschen`): Crash dazwischen → dauerhafter falscher Bruch („Datei leer, Kopf n=500"). `DatenStart.pruefen()` heilt nur `Abbruch`; E-38 greift nicht (leere Datei → Schlüssel wird neu erstellt); die einzige Reparatur (E-108) löscht das Archiv — Beweisverlust. **Fix:** einzelner Rename + Marker, oder Heilung des halb-archivierten Zustands im Start.

### M5 — Regelkürzung löscht Manipulationsbeweis, bevor der Wächter meldet
`DatenProtokoll.kt:87-95` (`regelkuerzung`/`notkuerzung`) → `Protokollschreiber.kuerzen` — **ohne `Kettenpruefung` vorher**. Eine Kürzung entfernt manipulierte Zeilen, bevor Kettenwächter/GEFAHR sie melden können. **Fix:** vor dem Kürzen prüfen, bei Bruch verweigern (und melden).

### M6 — PinBremse setzt abgelaufene Sperren nach jedem Neustart in voller Länge neu
`kern/sicherheit/PinBremse.kt:70-87`: Der Neustart-Zweig in `pruefen` re-armed mit `stand.dauerMs`, egal ob die Sperre schon abgelaufen war (`dauerMs` wird bei Ablauf nie neutralisiert; `Nachweisstelle.sperre()` schreibt nur bei Änderung zurück). Eine abgelaufene Sperre lebt nach **jedem** Reboot (inkl. `daily_reboot`) bis zu 15 min wieder auf. **Fix:** nur re-armen, wenn `bisWandMs > jetzt.wandMs`.

### M7 — Wiederherstellungscodes: Blindberechnung verrät die Zahl übriger Codes
`kern/sicherheit/Wiederherstellungscodes.kt:98`: Leere Plätze werden mit `ITERATIONEN_BEREICH.first` = **1.000** PBKDF2-Runden berechnet (`PinHash.kt:77`: Bereich 1.000–10.000.000; reale Plätze mit ihrem gespeicherten, hohen Wert). Die Doku (Zeile 32) verspricht „zeitkonstant … verrät weder den Treffer noch die Zahl übriger Codes" — tatsächlich skaliert die Dauer eines Fehlversuchs mit der Zahl belegter Plätze (600.000 vs. 1.000 Runden ≈ deutlich messbar). **Fix:** Blindwerte mit der maximalen/gespeicherten Iterationszahl rechnen (so ist die Doku gedacht).

---

## NIEDRIG

| # | Befund | Stelle | Kern des Problems | Fix |
|---|--------|--------|------------------|-----|
| N1 | Fail-open-Default `selbstupdateOffen = false` | `kern/modell/Fakten.kt:66`, `geraet/FaktenSammler.kt:26` | `null` wäre fail-closed (L7 verweigert); `false` heißt „keine Session offen". Beide Builder setzen es heute, ein vergessener Builder schaltet L7 still aus | Default `null` |
| N2 | Update-Ergebnis-Dedup nur (sessionId, status) | `daten/update/Updateablage.kt:107-110` | Session-IDs sind kleine Ints, nach Neustart wieder niedrig → neues FEHLGESCHLAGEN mit gleicher ID wird als Duplikat verworfen, Wächter/Mitteilung unterschlagen einen Ausfall | `wandMs`/monotone Kennung mitvergleichen |
| N3 | DNS-Rollback-Loop-Guard über `wandMs()` | `geraet/Massnahmen.kt:276-284,385` | Verstellbare Uhr: Uhr vorwärts ⇒ Setzen→Rollback-Schleifenschutz (24 h) umgehbar | `laufMs`/boot-basiert |
| N4 | `zuFrueh`-Fallback bei boot == -1 | `kern/reaktion/Reaktionsplanung.kt:97-101` | Loop-Schutz degradiert auf 10-min-Uptime-only | Boot-Fallback fail-closed |
| N5 | offen-Marker-Verlust bei fremdem Soll-Save | `kern/aenderung/Aenderungen.kt:297-303` | `altOffen = soll.offen - beruehrt`: unberührte offene IDs gelten als „bestätigt" (UI täuscht; Schutz selbst intakt) | offen-Menge beim Speichern erhalten |
| N6 | `behalten()` verwirft adb-Schlüssel des aktuellen Boots | `kern/waechter/Sicherheitslogwaechter.kt:97` + `Sicherheitsprotokoll.kt:210-211` | `boot = "vor:"+boot` bei VOR_NEUSTART: `adb:<boot>` wird verworfen; läuft der geplante Neustart nicht aus, meldet der nächste Lauf adb-Alarme doppelt | Schlüssel nur mit echten Boot-Werten filtern |
| N7 | Notification-IDs via `String.hashCode()` (32-bit) | `laufzeit/melder/Melder.kt:49,56,65,74` | Kollision ersetzt eine kritische Meldung durch eine andere | Sequenz/64-bit-Hash |
| N8 | `beendetMitNachweis = true` vor Zustands-Schreiben | `kern/aenderung/Kioskpfad.kt:186-192` | Reihenfolge bewusst (Kommentar), aber im Fehlerfall (Zustand nicht schreibbar) bleibt die Marke stehen — gering, nächster Boot heftet über Zustand wieder an | Marke bei Schreibfehler zurücknehmen |
| N9 | Fremddienststand-Fallback prüft nur Bedienungshilfe | `kern/waechter/Grundlinie.kt:114-118`, verdrahtet `Dienste.kt:199` | Ohne Grundlinie (Fenster bis erster Wächterlauf) zählt ein fremder NotificationListener/Autofill nicht → E-31-Token trotz Fremddienst | Fallback alle drei Dienste prüfen |
| N10 | Automatik: `Verweigert` zählt als Wächter-Ausfall | `laufzeit/automatik/AutomatikAusfuehrer.kt:190` (`gesund(w, ok, …)`, ok=false bei Verweigert) | Korrekte Schutz-Verweigerungen (z. B. L7 während Selbstupdate, Notfall-Sperre) erzeugen rote Wächter → Alarm-Fatigue | Verweigert als „geplant verweigert" zählen, nicht als Ausfall |
| N11 | TaeglicherNeustart: `versuche` bei Boot/Zeitwechsel zurückgesetzt | `kern/automatik/Automaten.kt:264-265` (`planen(l, naechster)` mit Default 0) | 8er-Verschiebungs-Obergrenze durch dazwischenliegende Boots umgehbar | Zähler boot-übergreifend persistieren |
| N12 | BootEmpfaenger-Fallback startet WorkManager auf dem Hauptfaden | `laufzeit/boot/Bootabgleich.kt:84` | `?: return Takte.bootAbgleich(...)` direkt in `onReceive` — genau was der Kommentar verbietet; nur wenn Application nicht `LaufzeitWirt` (nahezu toter Pfad) | Fallback ebenfalls auf Strang/Worker |
| N13 | Einzeln-Pfad invertiert AN→AUS bei frp-gated ID ohne FRP-Konto | `kern/plan/Planung.kt:112` (`an = auftrag.an && id in wirksam(wahl, frp)`) | Nutzer-Intent wird still als AUS im Soll gespeichert (dokumentiert „unlesbar ⇒ aus", aber intransparent) | UI-Hinweis + Soll-Transparenz |
| N14 | `gemeldetSetzen` ohne `runCatching` an 2 Stellen | `kern/waechter/Sicherheitslogwaechter.kt:125`, `kern/waechter/Systemwaechter.kt:50` | `ablage.schreiben` kann werfen → Wächterlauf crasht statt geloggt; andere Aufrufer (`Dienste.kt:754`, `Auswegdienst.kt:62`) fangen ab — inkonsistent | überall `runCatching` |
| N15 | Kiosk-Zustands-Schreiben: Ergebnis ignoriert | `app/Kioskbetrieb.kt:68` | Schreibfehler bleibt unbemerkt | Fehler loggen/melden |
| N16 | Doku-Drift „Leer = Debug-Build" | `kern/update/Selbstupdate.kt:23-26`, `Updateregeln.kt:159-161` vs. `app/build.gradle.kts:88` (Fingerabdruck in `defaultConfig` für alle Build-Typen) | Kommentar beschreibt ein Debug-Verhalten, das dieser Repo-Stand nicht hat; Test verankert Phantom-Zustand. Richtung fail-closed, harmlos | Doku + Test korrigieren |
| N17 | Update-Erfolgszweig ignoriert Versions-Mismatch | `app/Updatedienst.kt:107-110` vs. `kern/update/Sitzungsergebnis.kt:40-41` | Wächter grün + „Update installiert", während Protokoll „laufende Version X statt Y" meldet | Wächter/Mitteilung an `text()` koppeln |
| N18 | `kopf()` null bei unlesbar → n=1 an nicht-leere Datei | `daten/protokoll/JsonlProtokollDatei.kt:127-130` | `aktuellerKopf()` behandelt null als LEER → dauerhafter Bruch; nur Reparatur E-108 | null ≠ leer unterscheiden |
| N19 | Netzprotokoll-`bereinigen` ohne Zukunfts-Obergrenze | `kern/protokoll/Netzprotokoll.kt` (`e.t <= jetztMs + TAG_MS` fehlt) | Trotz Doku „nichts aus der Zukunft": Uhr vorwärts ⇒ 7-Tage-Aufbewahrung verletzt | Future-Bound ergänzen |
| N20 | `gelandet`-Heuristik in `eintragen` | `daten/protokoll/DatenProtokoll.kt:57-59` | Längenänderung durch `endeBereinigen`-Reparatur zählt als „gelandet" → E-29-Retry entfällt einmalig | Nur echte Schreibbestätigung zählen |
| N21 | Bruch-Marke vor Zustellung persistiert | `laufzeit/takt/Kettenwaechter.kt:58-62`, `app/Dienste.kt:751-756` (`bruchErstmals` setzt Marke vor `ereignisse.verarbeiten`) | Fehlgeschlagene GEFAHR-Zustellung wird nie wiederholt | Marke erst nach erfolgreicher Pipeline setzen |
| N22 | `pruefen()` liest zeilen()+kopf() in zwei Locks (TOCTOU) | `daten/protokoll/DatenProtokoll.kt:64-66` | Aktuell durch `@Synchronized` + einen Strang entschärft; latent | Beide Werte in einem Lock lesen |
| N23 | NetzprotokollSpeicher ohne dir-fsync; SicherheitsprotokollSpeicher unsynchronisiert | `daten/speicher/NetzprotokollSpeicher.kt`, `SicherheitsprotokollSpeicher.kt` | Nach Crash evtl. verlorene/halb geschriebene Zustände | dir-fsync + `@Synchronized` |
| N24 | `notfallAktiv()` mit `boot() == -1` hebt nie | `kern/sicherheit/Nachweisstelle.kt:251` | BOOT_COUNT unlesbar ⇒ Marke `-1 == -1` ⇒ Sperre bleibt (fail-closed, Edge Case) | Unlesbar als „aktiv" werten dokumentieren/prüfen |

**Design-Notizen (bekannte Limits, keine neuen Bugs):** `kopf.json` ist nicht integritätsgeschützt (K9 — Datei-Rollbacks ohne Kopf-Manipulation werden erkannt); E-108 dialog-only ist in STAND dokumentiert (M1 ist eine Design-Abweichung, kein Implementierungsfehler).

---

## Geprüft und ohne Befund (Auswahl, verifiziert)

PinHash (isEqual, PBKDF2, Keystore-Pepper fail-closed) · FrischePin (Epoch, Einmal-Token) · PinRegeln/Bestaetigungswort · Nachweisstelle (Bremse-first, consume-after-write, Duress-2-Runden-Timing, Vorprüfung gebunden) · Kette/Kettenpruefung · Export/Exporteur/Exportleser (Manifest deckt alle Dateien, ZIP-Bomb-Limits 32 MiB/256 Einträge, kein Disk-Extrakt → kein ZIP-Slip) · JsonSpeicher/AtomareDatei/Dauerhaft (atomar + fsync) · Protokollschreiber · E-29-Retry (mit gebrochenem Schlüssel kürzt `kuerzen` vor dem Halbieren — kein Datenverlust) · Selbstupdate-Kette (3× Hash, striktes `versionCode >`, E-103-Lineage v3, fail-closed, Empfänger nicht exportiert) · AndroidDpmZugriff · Flutschutz · Verteiler · VigilStrang · KioskActivity/Kioskbetrieb (unautorisierter Austritt → sofortiges Wiederanheften) · alle Manifeste (Debug-Receiver nur in `src/debug` + DUMP; Kiosk-Activities nicht exportiert) · Deep-Link-Whitelist in MainActivity · Dienste-Verdrahtung (eine `Daten`-Instanz, lazy Singleton) · Auswegdienst, Sitzungsende (Rotation zählt dank ProcessLifecycleOwner-Delay nicht), Fensterschutz, Kacheldienst, Berichtdienst, Netzdienst, Exportdienst, Betriebsdienst, Bedienung/Seitenlagen, VigilApplication, KachelEntschaerfenActivity (Allowlist), Anker (exportierte Empfänger nur geschützte System-Broadcasts), Alarme, Kanaele, Kacheln, Takte, Laufzeit, Einrichtung, Bootschritte, Waechterbereich, VigilAdminService/Empfaenger, SelbstupdateEmpfaenger · UI-ViewModels (alle Aufrufe über `Oberflaeche`; nur Typ-Importe und reine Validierungs-Helper aus `:kern`).

---

**Empfohlene Fix-Reihenfolge:** H1 (Sicherheitsloch, klein: zwei Prüfungen + Test) → M1 (PIN für E-108) → M2 (Kanal-Check) → M7 (Blindwert-Iterationen) → M6 (Bremse) → M3/M4/M5 → dann die NIEDRIG-Liste.

Sag Bescheid, welche Funde ich umsetzen soll — ich würde mit H1 + M1 beginnen.