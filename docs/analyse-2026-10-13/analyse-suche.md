# Konzept: Richtlinien in Vigil suchbar machen

Stand: Lesen des Projekts /home/gerd/vigil-main (nichts geändert). Pfade relativ dazu.

## 1. Ist-Zustand

### Katalog (:kern)
- `kern/.../katalog/Katalog.kt`: `Katalog.alle: List<Richtlinie>` mit 53 Einträgen (26 Kern + 7 Zusatz + 20 Experte).
  `Katalog.finde(id)`, `Katalog.ids`, `Katalog.mit(zuordnung)`, `Katalog.auf(ebene)`.
- `kern/.../modell/Richtlinie.kt`: `Richtlinie(id, zuordnung, wirkung, risiko, pruefregeln, brauchtKonto, einschaltenVerschaerft)`.
  - `Zuordnung`: ALLTAG (16), FESTUNG (8), EINZELSCHALTER (2), UNTERWEGS (7), EXPERTE (20).
  - Es gibt **keine** Gruppe "Härtung". Die vier Namen aus der Aufgabe entsprechen real: Alltag, Festung,
    (Einzelschalter), Unterwegs (Zusatz), Experte. "Härtung" wäre am ehesten ein Oberbegriff für Festung+Unterwegs;
    für die Suche bei den echten fünf Zuordnungen bleiben (Chips: Alltag / Festung / Einzeln / Unterwegs / Experte).
  - `Wirkungsart`: RESTRIKTION, KEYGUARD_BIT, DPM_METHODE, APP_LOGIK. `Risiko`: EMPFOHLEN, KOMFORTVERLUST, AUSSPERRGEFAHR.
  - `aussperrRelevant` = `pruefregeln.isNotEmpty()` (aus `kern/.../pruefstelle/Relevanz.kt`).
- `kern/.../modell/Richtlinienzustand.kt`: `fehlt`, `zuviel`, `unbekannt` (Soll/Ist-Abweichung) -- in der UI wird aber
  `Schutzlage` + `Standzeile` benutzt (s. u.).
- `kern/.../modell/KatalogId.kt`: ID-Muster `[a-z][a-z0-9_]*`, `airplane_mode`/`cellular_config` sind reserviert, keine Katalogeinträge.

### UI (:ui, Paket `de.ble1st.vigil.ui.schutz`)
- `KatalogSeite.kt`: `KatalogSeite(vm, zurueck, onRichtlinie)` -> `KatalogInhalt(z: SchutzZustand, zurueck, onRichtlinie)`.
  Gruppen über `Kataloggruppen.KERN` (Alltag, Festung, Einzelschalter), `Zusatz Unterwegs`, `Experte` **eingeklappt**
  (`experteOffen` per `rememberSaveable`, Tag `experte_kopf`). Zeile `KatalogZeile` (private): Tag `rl_<id>`,
  `IstPunkt`, `richtlinienName(id)`, `standText(s)`, optional Erklärtext (`lage.hinweise`). Klick -> `onRichtlinie(id)`.
- `RichtlinieSeite.kt`: Route `Richtlinie(id: String)`; zeigt Name, Erklärung, Kennung, Bereich, Umsetzung, API,
  Risiko, Prüfregeln, ggf. Wert/Anzeige-Hinweis, Soll/Ist und **einen** Schalter (Einschalten / Ausschalten mit PIN).
  Unbekannte ID -> `rl_unbekannt` (robust gegen falsche Suchtreffer-Links).
- `Richtlinientexte.kt`: `object Richtlinientexte` mit `tabelle: Map<String, Text(name:@StringRes, erklaerung:@StringRes, api:String)>`
  (53 Einträge, handgepflegt). `zu(id)`, `ids`, `MIT_WERT`, `MIT_ANZEIGE`.
  `api` ist nicht übersetzt und enthält z. B. `UserManager.DISALLOW_USB_FILE_TRANSFER` oder `App-Logik (Gerätemerker), ...`.
- `SchutzTeile.kt`: `richtlinienName(id)` (@Composable, Fallback auf `id.wert`), `Standzeile.aus(lage, id)`
  (`sollAn`, `ist`, `unterstuetzt`, `offen`, `weichtAb`), `standText`, `IstPunkt`.
- `SchutzAbhaengigkeiten.kt`: `Schutzlage(wahl, soll, offen, ist: Map<KatalogId,Boolean?>, unterstuetzt, frpKonten, hinweise)`
  und `suspend fun schutzlage()`; `SchutzViewModel.stand: StateFlow<SchutzZustand>`, `laden()` bei Resume.
- Strings: `ui/src/main/res/values{,-en}/strings_richtlinien.xml` (je 106 = 53 Titel + 53 `_text`),
  Gruppen-/Zustandswörter in `strings_schutz.xml` (`katalog_kern_alltag`, `katalog_zusatz`, `katalog_soll_an`,
  `katalog_ist_an`, `katalog_weicht_ab`, `katalog_ist_nicht_unterstuetzt`, `risiko_*`, `wirkung_*`).

### Navigation
- `ui/.../navigation/VigilNavigation.kt`: typsichere `@Serializable`-Routen; `composable<Katalog>` ->
  `KatalogSeite(...) { id -> nav.navigate(Richtlinie(id.wert)) }`. `composable<Richtlinie>` liest `toRoute<Richtlinie>().id`.
  Jede Seite hat ein **eigenes** ViewModel (bewusst, siehe KDoc). Sicherheitsprotokoll navigiert schon mit fester ID nach `Richtlinie`.
- `ui/.../navigation/Seite.kt`: enum `Seite` (Tabelle aller Seiten mit `titel`/`zweck`/`verweise`) -- brauchbare Quelle für die globale Suche.
- Einstieg: Start -> Schutz -> Katalog -> Richtlinie (3 Ebenen tief, Experte zusätzlich eingeklappt).
- Es gibt heute **keinerlei Suche** in :ui (grep search/suche ohne Treffer, kein SearchBar/TextField-Filter außerhalb von Eingabeseiten).

### Bezüge außerhalb der Katalogliste
- Wächter: `kern/.../waechter/Waechter.kt` (enum, 19 Wächter + Abgleichs-Wächter), Anzeigename über
  `Waechter.anzeigename()` (`ui/.../gemeinsam/Kerntexte.kt`, Strings `kt_w_*`); Seite `WaechterSeite` mit Abschnitten
  (`w_abschnitt_kb`, `w_abschnitt_fremde_hand`, ...), Detail `WaechterDetail(id)`.
- Einstellungen: `EinstellungenSeite` mit `NavigationsZeile`n (PIN ändern, Codes, Maßnahmenwerte, FRP-Konten, Anzeige, Update, Info, Export);
  Navigation über `Einstellungswege`.
- Apps: `AppsSeite`/`AppsViewModel` (dynamische Paketliste, Gerätedaten).
- Android-Restriktionsname (`no_usb_file_transfer`): nur in `:geraet` (`Massnahmen.kt`, `restriktion(...)`, `idFuerRestriktion`).
  `:ui` darf :geraet nicht importieren (Modulregeln), kennt aber die Konstantennamen als `Richtlinientexte.api`.

## 2. Befunde zur Datenqualität (Suche stört?)

Geprüft per Skript über beide strings_richtlinien.xml:
- **Vollständig:** 53/53 Titel und 53/53 `_text` in de und en, Schlüsselmengen identisch, keine leeren Strings.
  `SchutzTest` (Zeile ~147) erzwingt `Richtlinientexte.ids == Katalog.ids` und nicht-leere `api`.
  Keine Richtlinie ohne Titel oder Text.
- **Keine doppelten Titel** (de wie en, case-insensitiv). Aber **semantische Beinahe-Dubletten**, bei denen Treffer
  ohne klare Rangfolge verwirren:
  - "Kamera sperren" (`camera_dpm`) vs. "Kamera am Sperrbildschirm aus" (`keyguard_disable_secure_camera`)
  - "Bluetooth sperren" (`bluetooth`) vs. "Bluetooth-Teilen sperren" (`bluetooth_sharing`)
  - USB-Gruppe: `usb_file_transfer`, `usb_autolock_on_screen_off`, `usb_data_signaling`, `usb_otg` ("Wechseldatenträger sperren" -- findet sich nicht über "USB" im Titel, nur im Text)
  - Zeit: `config_date_time`, `auto_time`, `auto_time_zone`, `max_time_to_lock`, `strong_auth_timeout`
  - Sperrbildschirm: `keyguard_hide_notifications`, `biometric_lockdown`, `keyguard_disable_shortcuts`, `organization_name`, `lockscreen_info`, `lockscreen_lockdown` ("Diebstahl-Sperre")
- **Verb-Rauschen:** 32 von 53 deutschen Titeln enthalten "sperr*", 20 englische beginnen mit "Block". Der Suchbegriff
  "sperren"/"block" ist wertlos und muss niedrig gewichtet bzw. als Stoppwort behandelt werden (IDF-ähnliche Gewichtung genügt: Wort in >25 % der Titel -> Gewicht klein).
- **Begriffskollision mit Wächtern:** Titel enthalten "Wächter" (`failed_attempts_guard`, `user_ca_watch`,
  `permission_guard`). Bei globaler Suche nach "Wächter" konkurrieren Richtlinien mit dem Bereich Wächter -> Treffer
  müssen nach Typ gruppiert werden.
- **Entwicklerjargon in Nutzertexten:** fünf `_text`-Strings enthalten Meilensteine "(ab M4)" (`security_logging`,
  `app_allowlist_suspension`, `user_ca_watch`, `permission_guard`, `network_logging`). Würde "M4" suchbar machen und ist
  generell veraltet -> Textbereinigung oder Stoppwort `m\d`.
- **Navigationsbegriffe im Text:** `accessibility_ime_allowlist_text` und `system_updates_text` nennen
  "Einstellungen -> Maßnahmenwerte" -> Suche "Maßnahmenwerte" träfe Richtlinien statt der Seite; Textfeld-Treffer niedriger gewichten als Titel.
- **Namenskonflikt von Ressourcen:** `rl_*` liegt auch in `strings_schutz.xml` (`rl_bereich`, `rl_stand`, `rl_kennung`, ...).
  Für den Suchindex nur über `Richtlinientexte` auflösen, nicht per Namenspräfix `rl_` (sonst falsche Einträge).
- **`api`-Text ist deutsch/englisch gemischt und unlokalisiert** ("App-Logik (Gerätemerker), ...") und für 19 App-Logik-Einträge ohne
  Restriktionsnamen. Als Suchquelle nur der technische Teil (Regex `DISALLOW_\w+`, `set\w+`) verwenden.
- Wertabhängige Richtlinien (`MIT_WERT`, `MIT_ANZEIGE`: `private_dns_enforced`, `organization_name`, `lockscreen_info`, ...):
  Detailseite verweist weiter auf Maßnahmenwerte/Anzeige; Treffer sollte das als Zusatzaktion zeigen.
- Titel max. 53 Zeichen (de) -> in der Trefferliste umbrechen, nicht abschneiden (Barrierefreiheit, Schrift 200 %).

## 3. Suchindex

Neue reine Kotlin-Klasse (testbar ohne Android) plus dünner Compose-Adapter.

```
data class RichtlinieEintrag(          // pro Katalog-ID, einmalig je Locale gebaut
    val id: KatalogId,
    val titel: String,                  // lokalisiert, Anzeige
    val beschreibung: String,           // lokalisiert
    val zuordnung: Zuordnung,
    val gruppeName: String,             // lokalisierter Gruppenname
    val risiko: Risiko, val wirkung: Wirkungsart,
    val aussperrRelevant: Boolean,
    val restriktion: String?,           // "no_usb_file_transfer", aus api abgeleitet
    val apiName: String,                // Richtlinientexte.api
    val stichwoerter: List<String>,     // de+en Synonyme (s. u.)
)
```

Quellen und Gewichte (höher = wichtiger):

| Feld | Gewicht | Herkunft |
|---|---|---|
| Titel (lokalisiert) | 10 | `stringResource(Richtlinientexte.zu(id).name)` -> besser `Resources.getString` im ViewModel/`remember(locale)` |
| Katalog-ID (auch ohne `_`) | 8 | `id.wert`, zusätzlich Tokens "usb file transfer" |
| Stichwörter/Synonyme | 7 | neue Ressource `strings_suche.xml` oder `string-array` je ID (de + en, beide immer durchsuchbar) |
| Android-Restriktionsname | 6 | `no_` + `DISALLOW_X.lowercase()` aus `Richtlinientexte.api`; Sonderfälle als Tabelle |
| API-Methodenname | 4 | z. B. `setCameraDisabled` aus `api` |
| Beschreibung | 3 | `erklaerung` |
| Gruppenname | 2 | `katalog_kern_*`, Zusatz, Experte |
| Risiko-/Wirkungswort | 1 | "Aussperrgefahr", "Nutzerrestriktion" |

Zustandsfelder (Soll/Ist) werden **nicht** getextet indiziert, sondern als Filterattribute aus `Schutzlage` zur Laufzeit
berechnet (siehe 5), damit der Index nicht bei jedem Rücklesen neu gebaut wird. Optional: Wörter wie "an", "aus",
"weicht ab" als Spezialtoken, die einen Zustandsfilter setzen ("abweichung" -> Chip aktiv) -- nice-to-have.

Locale: Index je `Configuration.locales[0]` bauen und beim Sprachwechsel verwerfen (`remember(LocalConfiguration.current.locales)`).
Stichwörter beider Sprachen immer aufnehmen: Nutzer mit deutscher App tippen oft "bluetooth", "adb", "2G", "wifi".

### Synonyme/Stichwörter (Beispiele; Pflege als Ressource, nicht Code)
- `debugging`: adb, usb debugging, entwickleroptionen, developer options
- `factory_reset`: werksreset, zurücksetzen, reset, wipe, auf werkseinstellungen
- `frp_policy`: frp, factory reset protection, google-konto, diebstahlschutz
- `cellular_2g`: 2g, gsm, mobilfunk, imsi-catcher, stingray
- `wifi_state` / `wifi_min_security` / `dhcp_hostname`: wlan, wifi, hotspot, hostname, offenes netz
- `usb_otg`: otg, usb-stick, sd-karte, microsd, speicherkarte
- `lockscreen_lockdown`: diebstahl, flugmodus, hotspot, theft
- `location_enforce`: gps, ortung, standort, location
- `unknown_sources`: sideloading, apk, play protect, quellen
- `security_logging`/`network_logging`: log, audit, netzprotokoll
- `camera_dpm` / `keyguard_disable_secure_camera`: kamera, camera, fotos
- `system_updates`: ota, update, wartungsfenster
- `private_dns_enforced`: dns, dot, doh, adblock
- `forensik_schutz`: cellebrite, gerätekopie, extraktion, bfu, afu
- `daily_reboot`/`inactivity_reboot`: reboot, neustart, afu, bfu
Aufwand: 53 Einträge x 2 Sprachen x 3-6 Begriffe; Review durch den Nutzer (Prozessregel: Texte nur mit Nutzerentscheidung).
Ein Test (siehe 9) erzwingt: jede ID mindestens 2 Stichwörter, keine Stichwort-Kollision mit Titel der Dublette.

## 4. Matching

Pipeline `Suchnormalisierung` (reine Funktion, `kern` oder `ui/schutz`, Locale-unabhängig):
1. `lowercase(Locale.ROOT)`, trimmen, Mehrfach-Leerzeichen kollabieren.
2. Umlaute: `ä->ae, ö->oe, ü->ue, ß->ss` **und** zusätzlich Diakritika entfernen (`Normalizer.NFD`, `\p{M}` löschen),
   damit "Waechter", "Wächter", "Wachter" gleich werden. Beide Fassungen vergleichen (Eingabe und Index werden gleich normalisiert).
3. Trennzeichen (`-`, `_`, `/`, `.`, `(`, `)`) -> Leerzeichen; "usb-debugging", "usb_debugging" und "USB Debugging" sind identisch.
4. Tokenisieren; Stoppwörter (de/en: der, die, das, und, für, "sperren", "block", "aus", "an" nur niedrig gewichtet).
5. Zusammengesetzte Wörter: Teilstring-Treffer innerhalb eines Tokens zulassen ab >= 3 Zeichen ("sperrbild" trifft "Sperrbildschirm"),
   weil Deutsch Komposita bildet.

Bewertung je Token (Summe über Tokens, UND-Verknüpfung: alle Tokens müssen irgendwo treffen):
- exakt = 1.0, Präfix eines Worts = 0.8, Teilstring (>= 3 Zeichen) = 0.5, Fuzzy = 0.3.
- Multiplikator Feldgewicht (Tabelle oben); Bonus +5 wenn Titel mit der gesamten Anfrage beginnt; exakte ID = +20 (ganz oben).
- **Fuzzy-light:** nur für Tokens >= 5 Zeichen, Damerau-Levenshtein <= 1 (>= 8 Zeichen: <= 2), nur gegen Titel- und Stichwort-Tokens
  (nicht gegen Beschreibung, sonst zu viel Rauschen). Reicht für Tippfehler ("bluetoth", "kammera"); keine Phonetik.
- Mindestlänge der Anfrage 2 Zeichen (Ausnahme "2g"); leere Anfrage -> keine Treffer, sondern Standardkatalog.
- Stabile Sortierung: Score absteigend, dann Katalogreihenfolge (`Katalog.alle`-Index), damit das Ergebnis deterministisch ist.
- 53 Einträge: lineares Scannen, keine Index-Datenstruktur nötig (< 1 ms). Kein Debounce-Zwang, aber `collapseWhitespace`
  und Berechnung in `derivedStateOf`/ViewModel-`combine`.

Trefferhervorhebung: Textstelle über normalisierte Offsets zurückmappen (Normalisierung ändert Längen: "ä->ae") -> beim Normalisieren
eine Offset-Tabelle mitführen; Fallback ohne Hervorhebung. Hervorhebung nie nur über Farbe (fett/Unterstreichung zusätzlich).

## 5. Filter und Zustand

`FilterChip`-Zeile (Material 3), horizontal scrollbar, eine "Zurücksetzen"-Aktion am Ende:

| Chip | Typ | Quelle |
|---|---|---|
| Gruppe: Alltag / Festung / Einzeln / Unterwegs / Experte | Mehrfachauswahl (ODER) | `Richtlinie.zuordnung` |
| Zustand: An / Aus | Einfachauswahl | `Standzeile.sollAn` (oder Ist? -> an Soll koppeln, Ist ist Abweichungs-Chip) |
| Weicht ab | Umschalter | `Standzeile.weichtAb`, plus `offen` ("nicht bestätigt") |
| Aussperrgefahr / PIN nötig | Umschalter | siehe Hinweis |
| Nicht unterstützt | Umschalter | `!Standzeile.unterstuetzt` |
| Mit Wert | optional | `Richtlinientexte.MIT_WERT`/`MIT_ANZEIGE` |
| Braucht Konto | optional | `Richtlinie.brauchtKonto` |

Hinweis "PIN nötig": Laut `RichtlinieSeite`/`SchutzViewModel` verlangt der Pfad die PIN für **jede Abschwächung**
(Ausschalten); Einschalten braucht höchstens das L1-Wort (aussperr-relevante IDs, `aussperrRelevant`).
Deshalb sinnvoll zwei getrennte Begriffe: "PIN nötig zum Ausschalten" = Soll an (also aktuell eingeschaltet) und
"Wort/Prüfung nötig" = `aussperrRelevant`. Für den Chip: "Braucht PIN" = `sollAn` (wahr für die Aktion Ausschalten),
"Aussperrgefahr" = `risiko == AUSSPERRGEFAHR` oder `aussperrRelevant`. Beschriftung vorab mit dem Nutzer klären, sonst Missverständnis.

Gerätefähigkeit: `lage.unterstuetzt` (Set<KatalogId>). Nicht unterstützte Richtlinien (z. B. `thread_network`, `app_functions`
vor API 36, `dhcp_hostname` vor API 35) standardmäßig **anzeigen**, aber mit Text "auf diesem Gerät nicht unterstützt"
(`katalog_ist_nicht_unterstuetzt`), nicht ausblenden -- sonst findet der Nutzer nichts und denkt, die Richtlinie gäbe es nicht.
Der Filter kann sie ausblenden oder isoliert zeigen.

Zustand während Laden/unlesbar: `Schutzlage == null` -> Filter für Soll/Ist deaktiviert (disabled-Chips mit Hinweis), Textsuche
bleibt möglich (Titel/Beschreibung hängen nicht am Gerät).

Filterzustand: `rememberSaveable` im Composable (UI-Zustand, überlebt Rotation), Suchtext ebenfalls; nicht persistent speichern.

## 6. Ergebnisdarstellung und Navigation

- Wiederverwendung von `KatalogZeile` (heute `private`): auf `internal` ändern und um optionale Hervorhebung und Gruppenhinweis
  ("Festung - Kern") erweitern. So bleiben Tag `rl_<id>`, IstPunkt, Standtext und Klick identisch -> bestehende Tests gelten weiter.
- Trefferzeile zeigt: Titel (hervorgehoben), Gruppenname, `standText(s)` (Soll/Ist/weicht ab), ggf. Treffergrund
  ("Treffer in: Stichwort 'adb'" / "Android-Schlüssel no_debugging_features"), damit Synonym-Treffer erklärbar sind.
- Experte: bei aktiver Suche **nicht** eingeklappt halten; Treffer aus Experte erscheinen, mit Kennzeichnung "Experte" (Warnband
  `katalog_experte_text` einmal über der Liste, wenn mindestens ein Experte-Treffer vorhanden). Damit bleibt E-10 gewahrt:
  Der eingeklappte Normalzustand (Test `Katalog - 26 Kern sichtbar ... Experte eingeklappt`) ändert sich nicht, solange die Anfrage leer ist.
- Navigation: Klick -> `onRichtlinie(id)` -> `nav.navigate(Richtlinie(id.wert))` (bestehend). Kein neuer Detailbildschirm.
  Zurück führt in die Suche mit erhaltenem Suchtext (Suchzustand im Back-Stack-Eintrag per `rememberSaveable`; `KatalogSeite` bleibt auf dem Stack).
- Leerer Treffer: Text "Keine Richtlinie gefunden", Vorschläge: Filter zurücksetzen; "Meintest du ...?" (bester Fuzzy-Treffer) optional.
- Zählinfo "12 von 53 Richtlinien" als Live-Region (Ansage nach Eingabepause).
- Zeilen mit `heightIn(min = VigilAbstand.zeileZweizeilig)`, Umbruch erlauben.

## 7. Einbettung in Material 3 / Compose

Das Projekt nutzt eigene Komponenten (`VigilSeite`, `ListenAbschnitt`, `NavigationsZeile`, ...), kein Scaffold/TopAppBar.
`VigilSeite` hat eine Kopfzeile mit Titel und Zurück; Inhalt in `Column` mit `verticalScroll`.

Empfehlung: **eingebettetes `SearchBar`/`DockedSearchBar`-ähnliches Feld im Inhalt der KatalogSeite**, nicht Vollbild-`SearchBar`
mit Expand-Animation, weil:
- `SearchBar` (M3 1.4: `SearchBar(inputField = SearchBarDefaults.InputField(...), expanded, onExpandedChange)`) bringt eine eigene Fensterlogik
  (Expanded-Overlay, `WindowInsets`) mit; `VigilSeite` verwaltet Insets selbst (`safeDrawing`), das gibt Doppel-Insets/Fokusprobleme.
- Die Liste ist klein (53) und bereits die Zielansicht -> Inline-Filtern der Katalogliste ist natürlicher als Overlay-Liste.

Plan:
1. In `KatalogInhalt` oberhalb der Gruppen: `SearchBarDefaults.InputField`/`OutlinedTextField` (Tag `suche_feld`) mit
   Lupen-Icon, "Löschen"-Knopf, `ImeAction.Search`, `KeyboardCapitalization.None`, `autoCorrect = false`.
   (Falls das Projekt nur Material-Icons-Core hat: Vektor in `design` neu zeichnen wie `vigil_zurueck`; prüfen, ob `material-icons` eingebunden ist -- `design` nutzt `painterResource(R.drawable.vigil_zurueck)`, also vermutlich nicht.)
2. `FilterChip`-Reihe (`LazyRow`/`FlowRow`, `horizontalScroll`).
3. Wenn `suche.isBlank() && filter.leer` -> bisherige Gruppenansicht; sonst flache Trefferliste (`ListenAbschnitt`).
4. Zustand: `data class Suchzustand(val text: String, val gruppen: Set<Zuordnung>, val nurAbweichung: Boolean, ...)`
   als `rememberSaveable` mit Saver; reine Funktion `Richtliniensuche.suche(index, zustand, lage): List<Treffer>`.
5. Optional später: Einstiegspunkt auf `SchutzSeite` (Such-Lupe in der Kopfzeile) -> navigiert zu `Katalog` mit Fokus im Suchfeld
   (Route `Katalog(suche: Boolean = false)`; Änderung an `SchutzRouten.kt` und `VigilNavigation.kt`).

Wiederverwendbarkeit: Suchlogik in `de.ble1st.vigil.ui.suche` (neues Paket) mit `RichtlinienIndex`, `Suchnormalisierung`,
`Richtliniensuche`, `Suchfilter`; Compose-Teile `SuchFeld`, `FilterChips`, `TrefferListe`.

## 8. Barrierefreiheit

- Suchfeld: `contentDescription`/Label "Richtlinien suchen", Placeholder nur Zusatz (nie einzige Beschriftung); IME-Aktion Suchen.
- Treffer-Anzahl als `liveRegion = LiveRegionMode.Polite` (wie `VigilSeite`-Rückmeldung), mit Debounce ~500 ms, damit TalkBack nicht je Buchstabe spricht.
- Chips: `selected`-Semantik (FilterChip liefert Role/Toggle), Beschriftung enthält Zustand nicht nur über Farbe/Häkchen;
  Mindestgröße 48 dp (`VigilAbstand.trefferMin`). Bei Schrift >= 150 % `FlowRow` statt Scroll-Zeile (wie `Wertzeile` mit `GROSSE_SCHRIFT`).
- Trefferzeile: eine zusammengeführte Semantik (`mergeDescendants`), Reihenfolge Titel -> Gruppe -> Zustand -> Treffergrund;
  `Role.Button`, `stateDescription` mit Zustand (bestehendes Muster `experte_kopf`).
- Status nie nur über Form/Farbe: `IstPunkt` ist reine Form + Text daneben (bleibt).
- Fokusreihenfolge: Kopf -> Suchfeld -> Chips -> Treffer (`traversalIndex` der `VigilSeite` beachten).
- Tastatur: Fokus bleibt im Feld nach Filterwechsel; "Löschen" mit Beschreibung "Suche leeren"; Zurück-Geste leert zuerst Suche, dann Seite verlassen (optional `BackHandler`).
- Kontrast und 200 % Schrift: Roborazzi-Bilder analog `katalog_200.png`.
- Sprachumgebung: beide Locales (de/en) im Test; englische Suche "factory reset" muss `factory_reset` finden.

## 9. Tests

Unit (JVM, `ui/src/test`, ohne Android, wie `SchutzTest`):
- `SuchnormalisierungTest`: Umlaute/ß/Großschreibung/Trennzeichen, Idempotenz, `Wächter` == `Waechter` == `WAECHTER`.
- `RichtliniensucheTest`: Beispiele ("adb" -> `debugging` zuerst; "2g" -> `cellular_2g`; "bluetooth" -> `bluetooth` vor `bluetooth_sharing`;
  "kamera" -> `camera_dpm` und `keyguard_disable_secure_camera`; "usb" -> alle vier USB-IDs; "xyz" -> leer; "sperren" nicht allein dominierend).
- Tippfehler: "bluetoth", "kammera" (Fuzzy), aber "kamer" -> Präfix.
- Vollständigkeits-/Qualitätstest (analog `SchutzTest` Zeile 147): jede der 53 IDs hat Titel, Beschreibung, >= 2 Stichwörter (de) und >= 2 (en);
  keine zwei Richtlinien mit gleichem normalisiertem Titel; jede Restriktion `no_*` eindeutig auf genau eine ID abgebildet
  (Querprüfung mit `:geraet` nur im `:app`-/`:geraet`-Test, nicht in `:ui`).
- Filtertests: Kombination Gruppe x Abweichung x nicht unterstützt über eine `Schutzlage` aus `TestOberflaeche`.
- Property: Reihenfolge deterministisch; Ergebnis ⊆ `Katalog.ids`.

Compose/Robolectric (`ui/src/test`, Muster `SchutzComposeTest`, `createAndroidComposeRule`, `@Config(qualifiers = "de-w411dp-h2400dp-xhdpi")`):
- Suchfeld tippen ("adb") -> Tag `rl_debugging` vorhanden, `rl_cellular_2g` nicht; Klick -> Navigation mit richtiger ID (Lambda-Capture).
- Experte bleibt bei leerer Anfrage eingeklappt (bestehender Test unverändert grün); mit Anfrage erscheinen Experte-Treffer.
- Filter-Chip "Weicht ab" mit präparierter Lage -> genau die abweichenden IDs.
- Barrierefreiheit: `BarrierefreiheitTest.kt` erweitern (Mindestgröße 48 dp, Beschriftungen, Live-Region).
- `LokalisierungTest` erweitern: englische Locale `en`, Suche "factory reset" und "Wächter"-Fallback.

Roborazzi (`ui/src/test/screenshots`, `./gradlew :ui:recordRoborazziDebug`):
- `suche_leer_hell/dunkel`, `suche_treffer_hell/dunkel`, `suche_treffer_200` (Schrift 200 %), `suche_keine_treffer`, sw600dp.
- CI nur aufnehmen, nicht vergleichen (Projektregel M3 Dl. 1).

## 10. Beziehung zur globalen Suche (Einstellungen, Wächter, Apps)

Zwei Ebenen, damit der Aufwand klein bleibt:

**Ebene A -- Richtliniensuche (diese Aufgabe):** nur Katalog, lebt in `KatalogSeite`, nutzt `Schutzlage`.

**Ebene B -- Globale Suche (optional, später):** gemeinsames Interface
```
interface Suchquelle { val typ: Suchtyp; fun eintraege(): List<Sucheintrag> }
data class Sucheintrag(val titel: String, val untertitel: String?, val typ: Suchtyp, val ziel: Any /* Route */, val stichwoerter: List<String>)
```
- Richtlinien: 53 Einträge -> Ziel `Richtlinie(id)`.
- Einstellungen: statische Liste aus `Einstellungswege`/`Seite`-Enum: PIN ändern, Codes, Maßnahmenwerte, FRP-Konten, Anzeige, Update, Info, Export, Hinweise, Biometrie, Sprache -- Ziel = Route; Titel aus vorhandenen Strings (`seite_*`, `einst_*`).
  Seiten ohne Parameter sind trivial; Abschnitte innerhalb Seiten (z. B. "Biometrie") brauchen Anker/`scrollTo`-Argument (zweiter Schritt).
- Wächter: `Waechter.entries` mit `anzeigename()` (+ Beschreibung `kt_w_*`), Ziel `WaechterDetail(id.name)`; plus Unterseiten Meldungen, Reaktionen, Automatik, Kiosk.
- Apps: dynamisch (installierte Pakete, Datenschutz); **nicht** in den statischen Index, nur on-demand aus `AppsViewModel` (Name + Paketname)
  und nur auf der Appseite durchsuchen; globale Suche zeigt dort nur "In Apps suchen" als Aktion.
- Gruppierte Ergebnisse (Überschriften Richtlinien / Einstellungen / Wächter / Apps), Reihenfolge nach Typ-Bonus.
- Einstieg: Lupe in `StartSeite` (Kopfzeile) -> neue Route `Suche`; ViewModel `SucheViewModel(abh)` (je Seite eigene Instanz, wie bisher).
- Datenschutz/Sicherheit: Suchanfragen nur im Speicher, nie in Protokoll/Export/Log schreiben (Vigil-Linie: kein Telemetrie-, kein Protokolleintrag für Suchtext);
  `FLAG_SECURE`/Bildschirmschutz gilt unverändert (`bildschirmschutz`).
- Die Normalisierung und das Matching aus 4. sind identisch -> ein gemeinsames Paket `ui.suche`, Ebene A ist ein Spezialfall (`Suchtyp.RICHTLINIE`).

## 11. Konkrete Umsetzungspunkte (Dateien/Funktionen)

| Datei | Änderung |
|---|---|
| `ui/.../schutz/KatalogSeite.kt` | `KatalogInhalt`: Suchfeld + Chips + Treffer-/Gruppenumschaltung; `KatalogZeile` -> `internal`, Hervorhebungsparameter; Suchzustand `rememberSaveable` |
| `ui/.../suche/` (neu) | `Suchnormalisierung.kt`, `RichtlinienIndex.kt`, `Richtliniensuche.kt`, `Suchfilter.kt`, `SuchTeile.kt` (Feld, Chips, Treffer) |
| `ui/.../schutz/Richtlinientexte.kt` | zusätzlich `restriktion(id)`/`methode(id)` aus `api` oder neues Feld `Text.restriktion: String?`; Stichwortzugriff `stichwoerter(id)` |
| `ui/src/main/res/values{,-en}/strings_suche.xml` (neu) | Stichwörter je ID (`rl_<id>_stichwoerter`), UI-Texte (Suchfeld, Chips, Keine Treffer, Anzahl) |
| `ui/.../schutz/SchutzTeile.kt` | `standText`/`Standzeile` bleibt; ggf. `Standzeile.filter(...)`-Helfer |
| `ui/.../navigation/VigilNavigation.kt`, `schutz/SchutzRouten.kt` | optional: `Katalog(suche)`-Argument, später Route `Suche` |
| `ui/.../schutz/SchutzViewModel.kt` | unverändert (liefert `Schutzlage`); Suche reiner UI-Zustand |
| `ui/src/test/...` | `SucheTest.kt`, `SucheComposeTest.kt`, Erweiterung `BarrierefreiheitTest`, `LokalisierungTest`, `SeitenBilderTest` |
| `design/` | ggf. Lupen-/Löschen-Icon als Drawable |

Texte bereinigen (kleine Voraufgabe): "(ab M4)" aus fünf `_text`-Strings in beiden Sprachen entfernen, sofern Nutzer zustimmt.

## 12. Aufwand (Schritte, grobe Schätzung für eine Person)

1. Datenaufbereitung: Restriktionsnamen ableiten, Index-Datenklasse, Locale-Aufbau, Stichwort-Ressourcen anlegen (de/en, 53 IDs): 1,5 Tage (davon ~0,5 Tag Textredaktion + Nutzerfreigabe).
2. Normalisierung + Matching + Scoring + Fuzzy-light + Unit-Tests: 1,5 Tage.
3. Filtermodell und Zustandsableitung aus `Schutzlage` (Gruppe, An/Aus, Abweichung, Aussperr/PIN, nicht unterstützt) + Tests: 1 Tag.
4. Compose-UI in `KatalogInhalt` (Suchfeld, Chips, Trefferliste, Leerzustand, Experte-Regel, Zurücksetzen): 2 Tage.
5. Barrierefreiheit-Feinschliff (Live-Region, Semantik, 200 % Schrift, Fokus, Back-Verhalten) + Tests: 1 Tag.
6. Roborazzi-Bilder, Robolectric-Compose-Tests, Lokalisierungstest en: 1 Tag.
7. Bereinigung der Beinahe-Dubletten/Texte, Review-Runde: 0,5 Tag.

Summe Ebene A (Richtliniensuche): ca. 8,5 Personentage, MVP (ohne Fuzzy, ohne Hervorhebung, Gruppe + Abweichung als einzige Chips): ca. 4 Tage.
Ebene B (globale Suche, `Suche`-Route, Einstellungen + Wächter + Apps-Hook): zusätzlich ca. 4-5 Tage.

## 13. Risiken und offene Entscheidungen

- Chip-Bezeichnung "PIN nötig": Semantik klären (Ausschalten vs. aussperr-relevant), siehe 5.
- Soll vs. Ist: "Zustand an/aus" bezieht sich auf Soll (Absicht) oder Ist (Gerät)? Vorschlag: Chips an/aus = Soll, Abweichung separat.
- Gruppenname "Härtung" existiert im Code nicht; entweder neuen Oberbegriff einführen (Texte) oder bei den fünf realen Zuordnungen bleiben.
- Experte-Treffer sichtbar machen widerspricht ggf. der Absicht "eingeklappt, damit nicht versehentlich eingeschaltet" (E-10): Warnband + unveränderter Schalter-Pfad (PIN/Prüfstelle) mildern das.
- Stichwortpflege ist Textarbeit mit Nutzerfreigabe (Prozessregel "Neue IDs nur mit Nutzerentscheidung" betrifft IDs, nicht Stichwörter, aber Texte sind nutzersichtbar).
- `:ui` darf :geraet nicht kennen: Restriktionsnamen aus `Richtlinientexte.api` ableiten und per Test in `:app`/`:geraet` gegen `Massnahmen` absichern.
- Material-3-`SearchBar` (Expanded-Overlay) bewusst nicht gewählt; falls gewünscht (z. B. für globale Suche auf Start), dort einsetzen, weil keine `VigilSeite`-Insets stören.
