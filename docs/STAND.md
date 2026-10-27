# Stand Vigil

**Kurzstatus (27.10.2026):** Version **1.1.15** (versionCode 47; Update-Probe 1.1.15-probe, vc 48): **Nutzerauftrag
27.10.2026 („satz abschwächen und xb1 und aa-a1“)**, drei Punkte, kein weiterer Umfang. **X-B1** (FT11, niedrig): die
Kiosk-Fläche trägt `android:resumeWhilePausing="true"` – Android startet und sperrt sie, ohne auf die Pause der oberen
Activity zu warten; unter ADB-Dauerfeuer (`am start … Settings` im 0,6-s-Takt) verlor bis 1.1.14 jeder Start der Fläche
das Rennen gegen den nächsten Fremdstart (AOSP `TaskFragment.startPausing`/`completePause`, W-15: 9,6 s). Einzige
Manifest-Änderung, kein Recht. **AA-A1** (FT14): die sichtbare WLAN-Seite liest nach jedem Lauf des WLAN-Wächters neu
(`Waechterbereich.nachLauf` → `wlanStand`) – Verbinden, Trennen, wesentliche Änderung ≈ 2 s nach dem Rückruf, ohne
„Check now“, ohne Takt. **AC-A1** (FT15): „Android erinnert regelmäßig“ → „Android kann erinnern – ob und wie oft,
entscheidet Android; die Datenschutz-Übersicht zeigt die Zugriffe“ (en/de; `LocationAccessCheck` zählt nur
Hintergrundzugriffe, Vigils zählen als `fg`/`top`). Details `CHANGELOG.md` „1.1.15“ und „Nutzerauftrag 27.10.2026“
unten. **Nicht** am Emulator geprüft – Prüfanweisungen für den Feature-Test 16 am Ende des Berichts.

**Version 1.1.14** (versionCode 46; Update-Probe 1.1.14-probe, vc 47, am Emulator bestätigt im Feature-Test 15 – keine
neuen Befunde, Anmerkung AC-A1 in 1.1.15 umgesetzt): **WLAN-Wächter
auch im Hintergrund** (Nutzerentscheidung 27.10.2026 „Standortrecht im Hintergrund genehmigt“, Plan E-114,
`docs/changelog-teile/1.1.14-wlan-hintergrund.md`). Zweite Stufe „Auch im Hintergrund prüfen“ auf der WLAN-Seite, nur mit
„Netznamen prüfen“ an und genauem Recht: erklärender Dialog (Nutzen, Kosten: Android erinnert regelmäßig – seit 1.1.15 „kann erinnern“, AC-A1 –,
Datenschutz-Übersicht), dann Androids Einstellungsseite „Immer zulassen“ (`ACCESS_BACKGROUND_LOCATION` allein angefragt); einschalten
ohne, ausschalten mit PIN (danach Namen nur im Vordergrund – eigene Schranke, auch bei noch erteiltem Recht; kein
`revokeSelfPermissionOnKill`). Mit dem Recht Netznamen und gespeicherte WLANs auch ohne sichtbare Seite – ein
untergeschobenes WLAN meldet sofort (neuer Auslöser `CONFIGURED_NETWORKS_CHANGE`), ein Zwilling beim Verbinden. Entzug
von außen: still „nur Vordergrund“, eine Zeile je 24 h; Kiosk: „erst Kiosk beenden“. Vigil gewährt sich nichts, kein
Standort, kein Scan, kein Vordergrunddienst. Manifest `:waechter` `+ ACCESS_BACKGROUND_LOCATION`; Konsist
`WlanStandortRegelnTest` erweitert. Details `CHANGELOG.md` „1.1.14“ und „Funktion „WLAN auch im Hintergrund““ unten.
Im Feature-Test 15 bestätigt (Evil Twin im Hintergrund, Entzug still, Kiosk-Hinweis, Rückschritt-Proben grün).

**Version 1.1.13** (versionCode 45; Update-Probe 1.1.13-probe, vc 46, am Emulator bestätigt im Feature-Test 14): **Befund des
Emulator-Feature-Tests 13 behoben** (`GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 13 (1.1.12, Bestätigung)“, Z-B1,
sehr niedrig): die WLAN-Wache behält Beginn, „bekannt“ und Lage derselben Verbindung auch bei mehreren Neuanmeldungen
kurz hintereinander (Merker zusammengeführt, ohne Netznamen, begrenzt), Rückrufe einer abgemeldeten Anmeldung wirken
nicht mehr. Kein neuer Umfang, keine Manifest-Änderung. Details `CHANGELOG.md` „1.1.13“ und „Umsetzung in 1.1.13“
unten. Im Feature-Test 14 bestätigt (Z-B1 behoben, Rückschritt-Proben grün, keine neuen Befunde).

**Version 1.1.12** (versionCode 44; Update-Probe 1.1.12-probe, vc 45, am Emulator bestätigt im Feature-Test 13; Befund
Z-B1 behoben in 1.1.13): **Befunde des Emulator-Feature-Tests 12 behoben** (`GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 12 (1.1.11,
WLAN-Standortrecht)“, Y-B1…Y-B5, alle niedrig bzw. sehr niedrig). Y-B3: „Netznamen prüfen“ ausschalten löscht jetzt jeden
Prüfwert der Netze im Wächter (Sitzungen und Drossel namenlos, Vertrauen weg; das Protokoll bleibt), die Texte sagen das
ehrlich; Y-B1: „Verbunden seit“ bleibt bei derselben Verbindung (Wache und Lage); Y-B5: der Ablehnungshinweis übersteht
das erneute Öffnen der Seite; Y-B2/Y-B4: Grund und Dialog je Lage. Kein neuer Umfang, keine Manifest-Änderung. Details
`CHANGELOG.md` „1.1.12“ und „Umsetzung in 1.1.12“ unten. Im Feature-Test 13 bestätigt (alle Wortlaut-Zeilen, Update-Kette,
Datenschutz-Zählung 0).

**Version 1.1.11** (versionCode 43; Update-Probe 1.1.11-probe, vc 44, am Emulator bestätigt im Feature-Test 12 in allen
Tabellenzeilen; Befunde Y-B1…Y-B5 behoben in 1.1.12): **WLAN-Wächter mit
optionalem Standortrecht** (Nutzerentscheidung 26.10.2026 „optional“, Plan E-113, `docs/changelog-teile/
1.1.11-wlan-standort.md`). Karte „Netznamen prüfen (Standortrecht)“ auf der WLAN-Seite: nur auf Wunsch des Nutzers,
erklärender Dialog, dann der Android-Dialog (FINE mit COARSE); einschalten ohne, ausschalten mit PIN; Vigil gewährt sich
das Recht nie, schaltet die Standortfunktion nie ein, kein Hintergrund-Standort, kein `NEARBY_WIFI_DEVICES`. Mit Recht
und Standortfunktion: Netznamen (nur als Prüfwert) und gespeicherte WLANs – ein neu gespeichertes WLAN ohne Passwort mit
dem Namen eines gesicherten Netzes ⇒ `WLAN_ZWILLING` GEFAHR, Grundlinie ohne Alarm; Entzug bzw. Standortfunktion aus als
entprellte Zustandszeile. **Grenze:** ohne Hintergrund-Standort gibt Android die Namen nur heraus, solange Vigil geöffnet
ist. Manifest `:waechter` + `ACCESS_FINE_LOCATION`/`ACCESS_COARSE_LOCATION`; Architekturregel `WlanStandortRegelnTest`.

**Version 1.1.10** (versionCode 42; Update-Probe 1.1.10-probe, vc 43, am Emulator bestätigt im Feature-Test 11 – W-B1,
W-B3 behoben, W-B2 nicht mehr aufgetreten): **Befunde des
Emulator-Feature-Tests 10 behoben** (`GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 10 (1.1.9, Bestätigung)“): W-B1
mittel – startete in den ersten Sekunden nach dem Erscheinen der Kiosk-Fläche eine andere Activity, wurde die Fläche
pausiert, bevor sie anheftete, und die andere App blieb 12…22 s ohne Lock Task vorn; W-B2 niedrig – `ANGEHEFTET` stand
im Log, obwohl Android `startLockTask()` ablehnte; W-B3 niedrig – im Boot-Weg fehlte die Wachhund-Zeile der
Ankerbindung, ohne Kiosk die Zählung des Boot-Starts. Details `CHANGELOG.md` „1.1.10“ und „Umsetzung in 1.1.10“ unten.
Android sperrt die Fläche jetzt schon beim Start (`android:lockTaskMode="if_whitelisted"`, der Alias erbt es – die
einzige Manifest-Änderung), eine begrenzte Kiosk-Wache holt eine überholte oder ungesperrte Fläche zurück (wartet bei
Notruf-Wahl, Anruf und Sperrbildschirm), `ANGEHEFTET` erst nach Androids Bestätigung, die offene Notruf-Wahl geht jedem
Zeigen vor, und nicht-directBootAware-Komponenten holen den Start schon in `RUNNING_UNLOCKING` nach. Kein neuer Umfang,
kein neues Recht. Am Emulator bestätigt im Feature-Test 11 (Restbefund X-B1 niedrig, nur mit ADB-Dauerfeuer).

**Version 1.1.9** (versionCode 41; Update-Probe 1.1.9-probe, vc 42, am Emulator geprüft im Feature-Test 10 – V-B1 im
Normalfall bestätigt, `LOCKED` 2,0…3,4 s nach dem Entsperren, kein Rückschritt; neue Befunde W-B1…W-B3, behoben in
1.1.10): Befund des Emulator-Feature-Tests 9 behoben (V-B1: Lock Task nach einem Neustart mit aktivem Kiosk teils erst
nach 20–25 s, weil die Kiosk-Fläche ihren Zustand auf dem Strang hinter der Start-Arbeit las); die Fläche liest auf
einem eigenen Lesefaden, ein Vorlauf zeigt sie beim Prozessstart, `Direktstart.nachholen` im Direktstart. Details
`CHANGELOG.md` „1.1.9“.

**Version 1.1.8** (versionCode 40; Update-Probe 1.1.8-probe, vc 41, am Emulator geprüft im Feature-Test 9 – U-B1,
Bremse und U-B2 bestätigt, neuer vorbestehender Befund V-B1, behoben in 1.1.9): **Rückschritt aus
1.1.7 behoben** (Emulator-Feature-Test 8, `GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 8 (1.1.7, Bestätigung)“,
U-B1 hoch: „Home“ im Kiosk startete den Startbildschirm-Alias in einer Endlosschleife, weil er sich in `onCreate` schloss
und Android einen beendeten Startbildschirm sofort neu startet), dazu U-B2 (Notruf-Knopf im Lock Task abgefangen);
Details `CHANGELOG.md` „1.1.8“ und „Umsetzung in 1.1.8“ unten. Die Kiosk-Fläche ist jetzt selbst die
Startbildschirm-Activity – genau eine Activity in einer Aufgabe (`type=home`); „Home“ trifft dieselbe Instanz, sie
schließt sich nie bei aktivem Kiosk und beim Beenden erst nach gelöstem Lock Task **und** zurückgenommenem Alias. Bremse
gegen Startschleifen (10 neue Instanzen in 10 s ⇒ Notausgang, ehrlich gemeldet), der Wachhund zählt den Prozessstart
früh. Der Notruf-Knopf öffnet die Notruf-Wahl des Systems, deren Paket (nur dieses) in der Lock-Task-Freigabeliste
steht. Kein neues Recht, `<queries>` um die Notruf-Wahl ergänzt. Am Emulator bestätigt im Feature-Test 9. **1.1.7 nicht
freigeben.**

**Version 1.1.7** (versionCode 39; Update-Probe 1.1.7-probe, vc 40, am Emulator geprüft im Feature-Test 8 – **mit
Rückschritt U-B1**, behoben in 1.1.8): Befund des
Emulator-Feature-Tests 7 (`GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 7 (1.1.6, Bestätigung)“, T-B1) behoben,
Details `CHANGELOG.md` „1.1.7“ und „Umsetzung in 1.1.7“ unten. Beim Beenden des Kiosks löst die Kiosk-Fläche zuerst den
Lock Task selbst (`stopLockTask`), der Pfad wartet begrenzt auf `LOCK_TASK_MODE_NONE` und nimmt erst dann Alias,
Restriktionen und Freigabeliste zurück; die Fläche schließt sich erst bei „frei“ (bis 1.1.6 leerte der Pfad die
Freigabeliste bei gesperrtem Kiosk – Android startete den Launcher vor dem Aufheben, im Wettlauf zeigte es „App is not
available“ und blieb gesperrt). „Home“ im Kiosk holt die eine Kiosk-Fläche nach vorn (der Alias ist keine zweite
gesperrte Aufgabe mehr). Kein neuer Umfang, kein neues Recht, Manifest unverändert. Am Emulator geprüft im
Feature-Test 8: das Beenden ist sauber (22 Läufe ohne „App is not available“), „Home“ im Kiosk aber löste eine
Endlosschleife aus (U-B1, Rückschritt durch 1.1.7) – behoben in 1.1.8.

**Version 1.1.6** (versionCode 38; Update-Probe 1.1.6-probe, vc 39, am Emulator geprüft im Feature-Test 7): Befunde des
Emulator-Feature-Tests 6 (`GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 6 (1.1.5, Abschluss)“, P-B1, P-B2)
behoben, Details `CHANGELOG.md` „1.1.6“ und „Umsetzung in 1.1.6“ unten. Es gibt genau **eine** `MainActivity`
(`singleTask`; nach einer angetippten Mitteilung stapelte bis 1.1.5 jeder Launcher-Start eine weitere, weil der
Mitteilungs-Intent aus `getLaunchIntentForPackage` das Paket trug und so die Identität des Tasks änderte); alle
Mitteilungen und Kacheln öffnen die App mit der Intent-Form des Launchers (`laufzeit/Appstart`). Das Detail einer
Protokollzeile nennt den Typ übersetzt (P-B2). Kein neuer Umfang, kein neues Recht. Am Emulator nachgeprüft im
Feature-Test 7 (alle Zeilen bestätigt; Befund T-B1 im Kiosk-Ende, nicht durch 1.1.6 → 1.1.7).

**Version 1.1.5** (versionCode 37; Update-Probe 1.1.5-probe, vc 38, am Emulator geprüft im Feature-Test 6): Befund und
Beobachtungen des Emulator-Feature-Tests 5 (`GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 5 (1.1.4)“, N-B1,
O-1…O-6) umgesetzt, Details `CHANGELOG.md` „1.1.5“ und „Umsetzung in 1.1.5“ unten. Der Löschvermerk nennt den Anker
des letzten Exports; die Export-Prüfung (am Gerät und `tools/protokoll-pruefen.sh --loeschvermerk`) antwortet
abgestuft – passt / Lücke mit Zahl / nicht prüfbar mit Zahl / passt nicht (N-B1: ein Export direkt vor dem Löschen
passte nie, weil er selbst die Zeile „Export geschrieben“ nach sich zieht). Seite „Protokoll“: Löschvermerk in der
Liste ganz (Prüfwerte gekürzt), Detail übersetzt samt Original (O-1). Netzauswertung: DoT meldet auch in der
Lernphase (O-3). Meldeziele hinterlassen höchstens „Startseite → Ziel“ (O-4). Kein neues Recht. Am Emulator nachgeprüft
im Feature-Test 6 (alle Zeilen bestätigt; Befunde P-B1, P-B2 → 1.1.6).

**Version 1.1.4** (versionCode 36; Update-Probe 1.1.4-probe, vc 37, am Emulator geprüft im Feature-Test 5): Befund und
Beobachtungen des Emulator-Feature-Tests 4 (`GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 4 (1.1.3)“, L-B1, §16)
umgesetzt, Details `CHANGELOG.md` „1.1.4“ und „Umsetzung in 1.1.4“ unten. Die Startseite beginnt bei jeder Rückkehr oben
(das Ausfall-Banner lag nach „Zurück“ oberhalb des sichtbaren Bereichs, weil der Scroll-Stand über die Navigation
gemerkt wurde – im Abzug fehlte es); die Plakette wächst mit mehrzeiligem Text (L-B1); Rechte in fester Folge nach
Kennung (eine Wochenbericht-Zeile je Sachverhalt); Ausfalltext „Benachrichtigungen“ bei gleichem Hindernis-Stand gleich;
„Protokoll löschen“ beginnt die neue Kette mit einem Löschvermerk (Zahlen und Kopf-Hash, keine Inhalte; Export-Prüfung
und `tools/protokoll-pruefen.sh` kennen ihn); Debug-Ausfall englisch. Kein neues Recht. Am Emulator nachgeprüft im
Feature-Test 5 (alle prüfbaren Zeilen bestätigt bis auf `passt=true` – Befund N-B1 und Beobachtungen O-1…O-6 → 1.1.5).

**Version 1.1.3** (versionCode 35; Update-Probe 1.1.3-probe, vc 36, am Emulator geprüft im Feature-Test 4): Befunde des
Emulator-Feature-Tests 3 (`GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 3 (1.1.2)“, K-1…K-3, Beobachtungen,
Anleitungen) behoben, Details `CHANGELOG.md` „1.1.3“ und „Umsetzung in 1.1.3“ unten. Der Ausfall „Benachrichtigungen“
hält je **Hindernis** (`laufzeit/melder/Hindernisstand`: endet nur durch eine gezeigte Meldung desselben Kanals oder
eine Probe, die es nicht mehr sieht; eigene Ausfall- und Sammelmitteilungen heben nie auf – K-2); Kanäle und Rechte mit
Namen statt Kennung („Kanal „Warnungen“ stummgeschaltet“, „Rechte entzogen: … (Kamera, Mikrofon)“), Boot-Spur
„Neustart (Startzähler 26 → 27)“, ältere Zeilen schreibt `Kernaltform` in beiden Sprachen um (K-1/K-3); Wachhund-Zeile
bei ausgeschaltetem Kiosk neutral; Lesemarken der Seite „Meldungen“ je Zeile (Laufnummer und Zeit – nach „Protokoll
löschen“ galt eine neue Meldung sonst als gelesen). Kein neues Recht. Am Emulator nachgeprüft im Feature-Test 4 (alle
prüfbaren Zeilen bestätigt; Befund L-B1 und Beobachtungen §16 → 1.1.4).

**Version 1.1.2** (versionCode 34; Update-Probe 1.1.2-probe, vc 35, am Emulator geprüft im Feature-Test 3): Befunde des
Emulator-Feature-Tests 2 (`GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 2 (1.1.1)“, J-1…J-3, U-2, Anleitungen)
behoben, Details `CHANGELOG.md` „1.1.2“ und „Umsetzung in 1.1.2“ unten sowie in den Teilberichten (Kamera/Mikrofon,
WLAN, Rufumleitung, Netzauswertung). Das **Buch der Mitteilungen** hält Nummern und Zahl der Sammelmitteilung in Vigil
selbst (eine Sperre, Nachzug nach 2 s – J-1), zurückgestellte Mitteilungen füllen die Grenze nicht dauerhaft (U-2),
**Gefahr je Vorfall** eine neue Nummer (eine zurückgestellte verschluckt keine neue Gefahr derselben Sache),
vorgetäuschte Hindernisse im Debug-Bau (`--es zwinge …`, I-3c) und `lauf --es id MELDER`; Wochenbericht ohne
Mischsprache (J-2) und ohne rohe Namen (J-3, `Ereignisnamen`, Stufen- und Kiosk-Namen); WLAN-Sitzung über einen
Geräteneustart fortgesetzt (kein „Lage unbekannt“ für die schon bestehende Verbindung). Kein neues Recht. Am Emulator
nachgeprüft im Feature-Test 3 (alle Zeilen bestätigt bis auf I-3c (5) → K-2; K-1/K-3 Sprache).

**Version 1.1.1** (versionCode 33; Update-Probe 1.1.1-probe, vc 34, am Emulator geprüft im Feature-Test 2): Befunde des
Emulator-Feature-Tests 1 der Runde 1.1.0 (`GERAETETEST-EMULATOR-2026-10-25.md`, I-1…I-5, Beobachtungen B-1…B-7)
behoben, Details `CHANGELOG.md` „1.1.1“ und je Funktion „Umsetzung in 1.1.1“ im Teilbericht. Wächter warten auf den
ersten vollständigen Rückruf-Stand (WLAN: Momentaufnahme der bestehenden Netze, Bereitschaft, Sicherheitsnetz im
Bewerter – kein Fehlalarm im Erstlauf, I-1; Kamera der Sensorwache: gleiches Muster behoben), der Melder bleibt unter
der Grenze von Android (höchstens 40 aktive, Sammelmitteilung je Kanal, Gefahr nie verloren, ehrliches „Mitteilung
nicht angezeigt“, „Gelesen“/„Alle gelesen“ entfernt die Mitteilungen, I-3/B-6), zweite Sitzung derselben Sperrphase
gezählt (I-2), Rückwärtsauflösungen keine Domain (I-4), Display-Dauer über einen Neustart per Wanduhr bzw. „mindestens“
(I-5); Richtlinien-Nachlauf der Wächterseiten (B-1), Wochenzeile der Rufumleitung (B-2), inaktive SIM-Abos (B-3),
Reaktionsergebnis als Wort (B-5), neutraler Sammeltitel im Wochenbericht und Anleitungen (B-7). Kein neues Recht.
Am Emulator nachgeprüft im Feature-Test 2 (alle Zeilen bestätigt, I-3c Schritt 2 erst mit 1.1.2 prüfbar).

**Feature-Runde 1.1.0 (25.10.2026, abgeschlossen, Details `CHANGELOG.md` „1.1.0“; am Emulator geprüft im
Feature-Test 1, `GERAETETEST-EMULATOR-2026-10-25.md` – Befunde behoben in 1.1.1):** Version **1.1.0**
(versionCode 32; Update-Probe 1.1.0-probe, vc 33). Restbefunde des Emulator-Nachtests 6
(`GERAETETEST-EMULATOR-2026-10-24.md`, H-1…H-3) behoben – Nutzlast-Werte im Meldungsdetail übersetzt (H-1,
`Detailfelder.zeilen`), alle Zeilen der Automaten und der Laufzeit mit Vorlagen und getriebenen Erzeuger-Proben
(H-2), Laufzeitwirkungen im Wochenbericht mit Anzeigenamen (H-3, `Besitzer.wirkung`). **Funktion „Rufumleitung“**
(Vorschlag Nr. 3, Teilbericht `docs/changelog-teile/1.1.0-rufumleitung.md`): Wächter `RUFUMLEITUNG` (Aufzählung
`Waechter` jetzt 46), Ereignisarten jetzt **36** (`RUFUMLEITUNG_AN` WARNUNG/GEFAHR, `RUFUMLEITUNG_AUS` HINWEIS),
Indikator je SIM-Abo über `TelephonyCallback` (`laufzeit/anker/Rufumleitungswache`, Lebensdauer = Prozess), neues
selbst gewährtes Recht `READ_PHONE_STATE` (Anruf-Erkennung dafür auf `isInManagedCall`); **nicht** am Emulator
geprüft. **Funktion „Eingriffswerkzeuge erkennen“** (Vorschlag Nr. 15, Teilbericht
`docs/changelog-teile/1.1.0-eingriffswerkzeuge.md`): Wächter `EINGRIFFSWERKZEUGE` (Aufzählung `Waechter` jetzt 47),
Ereignisarten jetzt **38** (`EINGRIFFSWERKZEUG` GEFAHR, `EINGRIFF_INDIZ` WARNUNG), Root-/Hooking-Werkzeuge über
Paketnamen, Manifest-Metadaten und Zip-Verzeichnis der APKs (`waechter/ApkEingriffspruefer`), Systembau
(`SystembauLeser`); TOFU, Vertrauen je App mit PIN, Wochenbericht-Zeile; neue Test-APK
`testapk/build/outputs/apk/eingriff/testapk-eingriff.apk` (Bautyp `eingriff`, im Gate gebaut); kein neues Recht;
**nicht** am Emulator geprüft. **Funktion „Kamera/Mikrofon bei Sperre“** (Vorschlag Nr. 14, Teilbericht
`docs/changelog-teile/1.1.0-kamera-mikrofon-sperre.md`): Wächter `SENSOR_BEI_SPERRE` (Aufzählung `Waechter` jetzt 48),
Ereignisarten jetzt **40** (`KAMERA_BEI_SPERRE` GEFAHR/HINWEIS, `MIKROFON_BEI_SPERRE` WARNUNG/GEFAHR/HINWEIS), Belegung
nur über Rückrufe (`laufzeit/anker/Sensorwache`: `CameraManager.AvailabilityCallback`, `AudioRecordingCallback`),
Sperrphase aus Bildschirm aus/an und Entsperren, Anruf-Ausnahme über `isInCall`, stummgeschaltet milder; höchstens
eine Meldung je Sensor und Sperrphase (Steigerung meldet nach), Phase und Sitzung über Prozess-Neustarts in der
Grundlinie; Detailseite mit den letzten Sitzungen, „Datenschutz öffnen“ und Grenzen (App nicht erkennbar);
Wochenbericht-Zeile; neue Test-APK `testapk/build/outputs/apk/lauscher/testapk-lauscher.apk` (Bautyp `lauscher`,
Vordergrunddienst mit `AudioRecord`/Camera2, Daten sofort verworfen, im Gate gebaut); kein neues Recht; **nicht** am
Emulator geprüft. **Funktion „Bildschirmübertragung“** (Vorschlag Nr. 5, Teilbericht
`docs/changelog-teile/1.1.0-bildschirmuebertragung.md`): Wächter `BILDSCHIRM_UEBERTRAGUNG` (Aufzählung `Waechter`
jetzt 49), Ereignisarten jetzt **41** (`BILDSCHIRM_UEBERTRAGUNG` HINWEIS/WARNUNG/GEFAHR), Displays nur über Rückrufe
(`laufzeit/anker/Displaywache`: `DisplayListener`, Einordnung über EDID, `MediaRouter`, `overlay_display_devices`;
`addScreenRecordingCallback` für eine Aufnahme mit Vigil im Bild – neues normales Recht `DETECT_SCREEN_RECORDING`),
entsperrt Hinweis, gesperrt Warnung, gesperrt und Bildschirm aus oder ohne sichere Ausgabe Gefahr, N5 wirksam eine
Stufe milder; unter 2 s eine Zeile, höchstens eine Meldung je Ziel und Sperrphase, über Prozess- und Geräteneustarts
in der Grundlinie; Vertrauen je Display mit PIN; Detailseite, Wochenbericht-Zeile; neue Test-APK
`testapk/build/outputs/apk/anzeige/testapk-anzeige.apk` (Bautyp `anzeige`: öffentliches virtuelles Display bzw.
MediaProjection-Aufnahme, Bilder sofort verworfen, im Gate gebaut); **nicht** am Emulator geprüft. **Funktion
„WLAN-Wächter“** (Vorschlag Nr. 20, Teilbericht `docs/changelog-teile/1.1.0-wlan-waechter.md`): Wächter
`WLAN_SICHERHEIT` (Aufzählung `Waechter` jetzt 50), Ereignisarten jetzt **43** (`WLAN_UNSICHER` HINWEIS/WARNUNG/GEFAHR,
`WLAN_ZWILLING` WARNUNG/GEFAHR), Verbindungen nur über einen eigenen `NetworkCallback` auf `TRANSPORT_WIFI`
(`laufzeit/anker/Wlanwache`; der Standardnetz-Rückruf des Ankers sieht WLAN hinter VPN/mit Anmeldeseite nicht) und nur
Felder ohne Standortrecht (`getCurrentSecurityType`, Frequenz, Standard); offen bei Sperre Warnung, entsperrt Hinweis,
WEP Warnung, OWE Hinweis, „Nur gesicherte WLANs“ wirksam und doch offen Gefahr; Flattern ≤ 10 s einmal, je
Sicherheitsart höchstens einmal in 24 h, über Neustarts in der Grundlinie; Zwilling, Herabstufung und Vertrauen nur mit
lesbarem Netznamen (ohne Standortrecht nie – seit 1.1.11 optional mit „Netznamen prüfen“, E-113); Detailseite,
Wochenbericht-Zeile; kein neues Recht (1.1.0); **nicht** am Emulator geprüft. **Funktion „Netzprotokoll-Auswertung“** (Vorschlag Nr. 2, letzter
Feature-Schritt der Runde, Teilbericht `docs/changelog-teile/1.1.0-netzauswertung.md`): Wächter `NETZ_AUSWERTUNG`
(Aufzählung `Waechter` jetzt 51), Ereignisarten jetzt **46** (`NETZ_NEUE_ZIELE` HINWEIS/WARNUNG, `NETZ_BEI_SPERRE`
WARNUNG, `NETZ_DNS_UMGEHUNG` WARNUNG/HINWEIS), ausgewertet im bestehenden Stapelpfad des Netzprotokolls #58 (nur mit
`network_logging` im Soll und „Domains aufzeichnen“ an, sonst „inaktiv“): neue registrierbare Domains nach der
Grundlinie, erste Sendung einer stillen App, Verkehr bei Sperre (neuer Sperrverlauf `waechter/sperrverlauf.json`
≤ 48 h, unklare Lage zählt nie), DNS am Systemresolver vorbei (DoT, feste Liste der DoH-Dienste mit Quellen, TOFU),
optional viele Verbindungen ohne DNS-Namen; je App und Erkennung höchstens eine Meldung in 24 h, Stapelmarke gegen
doppelte Stapel, Vertrauen je App mit PIN (Signatur); nie Hostname, Adresse oder Port in Ereignis, Mitteilung oder
Wochenbericht; Detailseite, Markierungen auf der Seite Netzverkehr, Wochenbericht-Zeile; kein neues Recht;
**nicht** am Emulator geprüft.

**Kurzstatus (24.10.2026):** Version **1.0.9** (versionCode 31; Update-Probe 1.0.9-probe, vc 32): Befunde des
Emulator-Nachtests 5 vom 24.10.2026 (`GERAETETEST-EMULATOR-2026-10-24.md`, G-1…G-3) behoben, letzter
Sprach-Durchgang – „; “ als Listentrenner der Kern-Übersetzung (Ausweg-Benachrichtigung ganz englisch, G-1),
Wochenbericht-Hinweise „Quelle: Titel“ je Teil übersetzt und alle Datenträger-Texte (G-2), Tracker-Bilanz ohne Verb
(G-3), dazu die freien Texte aller Ereignis-Erzeuger (Uhr, Offline, SIM, abgesicherter Modus, Tracker-Kategorien) in
Benachrichtigung, Meldungsdetail und Wochenbericht; **nicht** am Emulator nachgeprüft. **Davor (24.10.2026):**
Version **1.0.8** (versionCode 30; Update-Probe 1.0.8-probe, vc 31): Befunde des
Emulator-Nachtests 4 vom 24.10.2026 (`GERAETETEST-EMULATOR-2026-10-24.md`, F-1…F-3) behoben – englische und deutsche
Einzahl bei 1 für alle UI-Ressourcen mit Zählwort (32 neue `<plurals>`, generischer Schutztest über alle `values-en`),
Wochenbericht-Zeile „Events: … (danger … · warning … · notice …)“ wieder englisch (F-2, Trenner-Vorlage als Wert),
Detail der Benachrichtigung mit nur einem Etikett (F-3); **nicht** am Emulator nachgeprüft. **Davor (24.10.2026):**
Version **1.0.7** (versionCode 29; Update-Probe 1.0.7-probe, vc 30): Befunde des
Emulator-Nachtests 3 vom 24.10.2026 (`GERAETETEST-EMULATOR-2026-10-24.md`, E-1, E-2) behoben – Einzelheiten der
Meldung „Auffällige App“ in Klartext ohne Enum-Namen und ohne doppeltes Paket (E-1, auch für gespeicherte Altform,
keine Doppelmeldung), englische Zahlen-Vorlagen mit Einzahl („1 watchdog failed“, `KERNEINZAHL`) und einheitlich
„watchdog“/„suspicious“ (E-2); **nicht** am Emulator nachgeprüft. **Davor (24.10.2026):** Version **1.0.6**
(versionCode 28; Update-Probe 1.0.6-probe, vc 29): Befunde des
Emulator-Nachtests 2 vom 24.10.2026 (`GERAETETEST-EMULATOR-2026-10-24.md`, D-1…D-3) behoben – Benachrichtigungen in
der App-Sprache über denselben Übersetzungsweg wie die Oberfläche (D-1, Port `Benachrichtigungssprache`),
Sicherheitsprotokoll ohne rohen Tag in der Zeile (D-2), Keystore-Stufe übersetzt (D-3); **nicht** am Emulator
nachgeprüft. **Davor (24.10.2026):** Version **1.0.5** (versionCode 27; Update-Probe 1.0.5-probe, vc 28): Befunde des
Emulator-Nachtests vom 24.10.2026 (`GERAETETEST-EMULATOR-2026-10-24.md`, C-1…C-5) behoben – Autozeitwache holt einen
in die 1-s-Pause gefallenen Auslöser nach (C-1), Grundlinien Standard-Apps/Kennungen, Sicherheitsprotokoll-Titel im
Wächter-Detail, Meldungsdetail (Art, Feldnamen) und Build-Typ der Prüfbauten übersetzt (C-2…C-5, Klassen-Schutz in
`KernuebersetzungTest`); App-Revision im Pflichtlauf vor dem Commit „<HEAD>+baum:<Baum>“ statt „-dirty“ (Hinweis b);
`adb reboot` bleibt „unerwarteter Neustart“ (Hinweis a, bewusst); **nicht** am Emulator nachgeprüft. **Davor
(24.10.2026):** Version **1.0.4** (versionCode 26; Update-Probe 1.0.4-probe, vc 27): Befunde des
Emulatortests vom 23.10.2026 (`GERAETETEST-EMULATOR-2026-10-23.md`, B-1…B-10) behoben – Ergebnis-Band trennt
Gescheitertes, automatische Zeit wird auf API 35 sofort wiederhergestellt (`Autozeitwache`, echte Sperre bleibt
`config_date_time`; am Core-M6 prüfen), eigene Kiosk-/Zeit-Rückrufe still, Anzeige-Übersetzung der Kern-Texte
(`Kernuebersetzung`, Rest siehe CHANGELOG 1.0.4), große Schrift, FRP mit einer PIN, Fehlversuche der Vigil-PIN im
Protokoll; **nicht** am Emulator nachgeprüft. **Vorher (18.10.2026):** Version **1.0.3** (versionCode 25; Update-Probe 1.0.3-probe, vc 26; 1.0.3 gibt entzogene Sensorrechte mit PIN zurück (`DEFAULT`, nie `GRANTED`, E-112) und der Berechtigungs-Wächter entzieht zurückgegebene Rechte nicht erneut; 1.0.2 behebt hängende Restriktionen `no_change_wifi_state`/`no_config_mobile_networks` nach Netzweg-Freigabe beim Herunterfahren – am Core-M6 WLAN und Mobilfunk-Einstellungen gesperrt; 1.0.0/vc 22 am 16.10.2026 mit Feature-Runde 2, 1.0.1 mit den Befunden N-1…N-4 aus Emulatortest Runde 3 – Kamera-Doppelkennung, Besitz-Abbildung `wifi_state`, Boot-Nachprüfung der Diebstahl-Sperre, Schonfrist `accessibility_ime_allowlist`, Anzeigepaket gemeinsamer UID; Prüfung der Fixes am Core-M6 durch den Nutzer, Details `CHANGELOG.md` „1.0.1“), Meilenstein **M7
Betriebsreife am Emulator abgeschlossen**; letzte Arbeit: 0.9.4–0.9.7 (E-111 Privates DNS, Bugfind H1/M1–M7/N1–N24,
API-35-Fix `auto_time`, Anzeige auf dem Sperrbildschirm = Offen 22 umgesetzt, Verhalten am echten Gerät noch ungeprüft). Nächster Schritt **M9** (Release 1.0, Core-M6-Provisionierung) – Details je Stand unter
„Offen“ und „Nächste Schritte“ am Ende, ausführliche Chronik direkt darunter, Erledigtes unter „Erledigt“.

> **Widerspruch E-9 – Klärung durch den Nutzer nötig (nicht aufgelöst):** Dieser Kopf, „Offen“ **17**, „Nächste
> Schritte“ und der Abschnitt „E-9: was der Nutzer vor M9 liefern muss“ führen E-9 (Release-Schlüssel, Fingerabdruck)
> als **offen**; `CHANGELOG.md` (0.9.6) und `tools/release-fingerprint.txt` (enthält einen eingetragenen
> Fingerabdruck) sagen, E-9 sei umgesetzt und der erste Release-Bau erfolgt. `~/.vigil-keys` ist auf der Maschine, auf
> der dieser Stand zuletzt bearbeitet wurde (13.10.2026), **nicht vorhanden** – der Schlüssel ist von hier aus nicht
> prüfbar (und wird von Agenten nie gelesen). Welche Aussage gilt, kann nur der Nutzer klären.

**Bericht-Umsetzung Policies/Funk-Sperre (0.9.8, Details `CHANGELOG.md` „0.9.8“):** P-01 (Marke nach
Neustart begrenzt), P-02/P-03 (Reaktion: Trio nur beim Vervollständigen, Teilplan je ID, `Aenderungsplan.zurueckgestellt`),
P-09/P-10 (PinBremse selber Boot = Laufuhr, Biometrie hebt keine Sperre auf), P-12 (Hinweis), P-13 (Absicherung
`ABSICHERUNG`), P-15 (`VANDALISMUS_IDS` brauchen Nachweis), W-01 (`USB_BEI_SPERRE` immer, vertrautes AOA nur HINWEIS),
W-15 (`Netzweg.NETZVERLUST_FREIGABE_MIN` = 60), V-1/V-2/V-6/F-03/F-06 (Diebstahl-Sperre: Hotspot-Texte,
`Einstellwerte.hotspotBeiSperre`, `Eingang.SperrePruefen` nach 10 s, Boot fail-closed). **Nicht** am Gerät geprüft.

**Funktionen F1/F3 (0.9.8, Details `CHANGELOG.md` „0.9.8“):** F3 Patchstand-Wächter
(`Waechter.PATCHSTAND`, 120/240 Tage, Befund ZUSTAND, WARNUNG zusätzlich Mitteilung; verdrahtet in
`Dienste.systemwaechter()`), F1 befristete Lockerung (`kern/frist`, `Fristspeicher`, `Fristlauf`/`Fristtakte`,
Auswahl und Liste auf der Richtlinienseite). **Nicht** am Gerät geprüft.

**Feature-Recherche umgesetzt (16.10.2026, „1.0.0“, Details `CHANGELOG.md`;
Recherche `docs/analyse-2026-10-16/feature-recherche.md`):** N1 Support-Meldung (`geraet/Supportmeldung`,
Boot-Schritt 9/10, Signal `SPRACHE`), N2/N3/N5–N11/N21 zehn neue Katalog-IDs (Katalog **64**: Kern 33, Unterwegs 11,
Experte 20), N12 Boot-Integritäts-Wächter (`Waechter.BOOT_INTEGRITAET`, TOFU-Grundlinie `waechter/bootgrundlinie.json`,
frische TEE-Attestierung je Lauf), N13 Echtheit am PC (`schluessel.json` im Export, `tools/protokoll-pruefen` Exit 5
UNBELEGT), N14 `PolicyUpdateReceiver` (`RichtlinienEmpfaenger`), N16 Systemupdate-Hinweis im Patchstand-Wächter,
N18 Mikrofon bei Sperre (`Einstellwerte.mikrofonBeiSperre`, Signal `AUDIOMODUS`), N20 Seite „Gerät prüfen“
(Checkliste `zustand/checkliste.json`, Befunde `TEXT_SHOW_PASSWORD`/Entwickleroptionen), MTE-Anzeige (Info › Betrieb).
Nicht umgesetzt (Entscheidung nötig): N4 Always-on-VPN, N15 Advanced Protection (API 36), N17 IOC-Import (E-7),
N19 Reset-Token (Sicherheitsinvariante), N22 Common-Criteria-Modus (destruktive Rücknahme). Dazu: Roborazzi-Gate
(`verifyRoborazziDebug` in `tools/pruefen.sh`, leere Erstbilder behoben), Abhängigkeiten auf neuestem stabilen Stand,
Rechte-Teilablehnung im Paketpfad. Am Emulator geprüft (1 Kern/4 GB, Debug + r8test, grün: `GERAETETEST-EMULATOR-2026-10-16.md`, Befunde B-1 N14 Direct Boot – seit der Feature-Runde 2 behoben, B-2 Emulator-Grenzen, B-3 Übersetzung – teilweise behoben); Feature-Runde 2 am Emulator geprüft (`GERAETETEST-EMULATOR-2026-10-16-RUNDE2.md`, grün; Kachel-Befund B-4 behoben; Befunde B-1, B-3, B-5, B-6, B-7, B-8 behoben – Abschnitt „Befunde Emulatortest Runde 2 behoben“ unten); **nicht** am Core-M6 (Boot-Integrität, N13-Echtheit, eSIM, MTE nur dort belegbar).

**Feature-Runde 2 (16.10.2026, „1.0.0“, Details `CHANGELOG.md`; fünf Branches in `main`
gemergt, Teilberichte samt Emulator-Testschritten `docs/changelog-teile/<name>.md`, offene Entscheidungen
`docs/changelog-teile/ENTSCHEIDUNGEN.md`):** **Nicht** am Emulator und **nicht** am Core-M6 geprüft.
Ereignisarten jetzt **34** (30 + `LEIHNUTZER`, `INSTALLER_AUFFAELLIG`, `BLUETOOTH_KOPPLUNG`, `TRACKER_NEU`;
KONZEPT §6.5 verlangt dafür eine Nutzerentscheidung – der Nutzerauftrag vom 16.10.2026 gilt als diese),
Aufzählung `Waechter` jetzt 45 Einträge (+3).

- **Wächter:** Installer-Herkunft (`INSTALLER_HERKUNFT`), Bluetooth-Kopplung (`BLUETOOTH_KOPPLUNG`) und
  Tracker-Scan (`TRACKER_SCAN`) verdrahtet (`Dienste.herkunftwaechter()`). Grundlinien aller drei in
  `waechter/grundlinien.json`. Tracker-Scan: 10 s Budget je Lauf, Fortsetzung nach 60 s.
- **Automatik:** Kamera bei Sperre (`Einstellwerte.kameraBeiSperre`, `kern/automatik/Kamerasperre`, `camera_dpm`
  als Laufzeitziel der Diebstahl-Sperre).
- **N14 Befund B-1 behoben:** `RichtlinienEmpfaenger` directBootAware, DE-Puffer `richtlinien_direktstart.json`,
  Abfluss im Boot-Abgleich (Branch `f/automatik`), Emulatortest offen.
- **Pro-App-Menü** um drei Funktionen erweitert (`f/proapp`): Mobilfunkdaten je App sperren (`Auftrag.Mobildaten`,
  `setMeteredDataDisabledPackages`), Browser härten (`Auftrag.Browser`, festes Chromium-Policy-Profil
  `kern/waechter/Browserhaertung`, `setApplicationRestrictions`), System-Apps in der Liste (Chip „System“,
  Pausieren mit L3, kein Rechte-Verweigern). Neue Appregeln `MOBILDATEN`, `BROWSER`; `Appstand` +
  `mobildatenGesperrt`, `browserGehaertet` (Altbestand leer). Konsist `Pakete nur ueber den Aenderungspfad`
  erweitert.
- **Auswerter (`f/auswerter`):** Seite „Netzverkehr“ (Domains je App aus #58, `kern/auswertung/Netzverkehr`,
  `waechter/netzverkehr.json`, Fenster 30 Tage/300 Domains je App/150 Apps, Grundlinie mit PIN oder automatisch
  nach 7 Tagen Lernphase, Schalter „Domains aufzeichnen“) und Seite „Entsperr-Chronik“ (Keyguard-Tags aus #9 über
  die umhüllte Ablage des Wächters, `waechter/entsperrungen.json`, 30 Tage/3 000 Einträge). Kein neuer Wächter,
  keine neue Ereignisart.
- **Leihnutzer (`f/nutzer`):** Einstellungen › Leihnutzer und QS-Kachel legen mit PIN einen ephemeren Nebennutzer
  an (`MAKE_USER_EPHEMERAL|SKIP_SETUP_WIZARD`) und wechseln hinein; nie `removeUser`. Im Nebennutzer läuft Vigil
  ohne Dienste (`LaufzeitWirt.betrieb=false`), setzt nur den Grundschutz (`no_install_unknown_sources`,
  `no_debugging_features`, `no_config_credentials`). Ereignisart `LEIHNUTZER` (Hinweis, nur MELDEN).
- **B-3 teilweise behoben:** Startseite und Export-Seite ohne deutsche Kern-Texte in englischer Oberfläche
  (ausgefallene Wächter, Exporterinnerung, „nur n prüfbar“); Restliste in `docs/changelog-teile/nutzer.md` §6.
- **B-2 (Emulator-Grenzen):** Boot-Integrität (N12), N13-Echtheit, eSIM (`sim_globally_locked`) und MTE sind nur
  am Core-M6 positiv prüfbar (`GERAETETEST-EMULATOR-2026-10-16.md`).
- **Befunde Emulatortest Runde 2 behoben (16.10.2026, nicht erneut am Emulator geprüft):** B-1 Mobilfunkdaten-Soll
  bleibt bei Deinstallation, Paket-neu/-ersetzt schreibt die DPM-Liste über den Änderungspfad neu
  (`Auftrag.Mobildaten.erneuern`, ohne/mit Paket – neue UID); B-3 `com.android.shell` in L3 (Warden-Vektoren
  unberührt); B-5 gemeinsame UID im Netzverkehr nur zur Anzeige aufgelöst (`Paketlage.uidPakete`, „(+n weitere)“);
  B-7 Echo eigener Richtlinien-Änderungen (≤ 30 s, `laufzeit/takt/EigeneRichtlinien`, vermerkt in
  `AndroidDpmZugriff`) ohne Zustandszeile, fremde wie bisher; B-8 Sprache-Zeile „folgt dem System (Deutsch/English)“;
  B-6 Tracker-Scan-Grenze = entpackte DEX-Größe (150 MB) statt APK-Größe. Details `CHANGELOG.md`.
- **Invarianten (neu, durch Konsist bzw. Eigenschaftstest gesichert):** Direktstart: nur `RichtlinienEmpfaenger` ist
  directBootAware und schreibt vor der Entsperrung ausschließlich in den DE-Puffer; die Application startet erst bei
  `ACTION_USER_UNLOCKED` (Konsist `DirektstartRegelnTest`). `camera_dpm` im Soll ⇒ Kamerasperre wirkungslos, nie
  Rücknahme (Eigenschaftstest `KamerasperreTest`). **E-14a (beschlossen 16.10.2026):** abgeleitete Auswertung
  Netzverkehr ≤ 30 Tage, nur Hostnamen + Zähler, nie Adressen/Ports, nie Export/Backup, gelöscht mit „Protokoll
  löschen“ (Konsist `AuswerterRegelnTest` sichert ≤ 30).
- **Neue bzw. erweiterte Konsist-Regeln:** `DirektstartRegelnTest` (Richtlinien-Empfänger reiht nur ein oder
  puffert; einzige `directBootAware`-Komponente der Projekt-Manifeste; `VigilApplication.onCreate` greift vor der
  Entsperrung auf nichts zu), `AuswerterRegelnTest` (Aufbewahrung ≤ 30 als Konstante, Speicher nur durch das
  Fenster, Export kennt `netzverkehr.json` und `entsperrungen.json` nicht), „kein Löschcode“ erfasst jetzt auch
  `removeUser`, `Pakete nur ueber den Aenderungspfad` um Mobilfunkdaten/Browser erweitert, Zähler
  `ANZAHL_EREIGNISARTEN`/`ANZAHL_ARTEN` = 34.

## Statuschronik (ausführlich, bisheriger Kopf – unverändert übernommen)

**Stand:** 11.10.2026 · Version **0.9.6 (versionCode 19; Update-Probe 0.9.6-probe, vc 20)** · **Meilenstein M7
Betriebsreife am Emulator abgeschlossen** (Nachtest 0.8.1 grün, Bericht `GERAETETEST-VIGIL-081-2026-10-08.md`:
Karte „Provisioning-Erststart“ auf API 35/36, Ausfall-Ablösung belegt). **0.8.3:** Bericht
`BERICHT-VERBESSERUNGEN-2026-10-09` – V-01…V-17 umgesetzt (u. a. Key-Attestierung V-02, API-36-Katalog-IDs
V-04/V-06/V-07, v3-Signatur-Lineage V-08 = E-103, Baseline-Profil + `:benchmark` V-05, `values-en` V-11,
Spotless/ktlint V-12, pre-commit-Hook V-13). **0.9.0:** Datenschutz-Gap P1–P5 umgesetzt (E-105…E-110):
Datenschutzerklärung (`PRIVACY.md`) + Info-Seite, Kontonamen nur als Prüfwert, Protokoll löschen,
Release-Logs gestrippt (R8), Kennungs-/Zubehörnamen nur als Prüfwert. **0.9.4:** E-111 – Prüfmechanismus für
wertabhängige Richtlinien (Privates DNS: Anbieterliste in der Oberfläche + DNS-Wächter #68 mit automatischem
Rollback und Loop-Schutz). **Nächster Schritt M9 wartet auf den Nutzer:** **E-9**
(Release-Schlüssel und Fingerabdruck), **Go für den Core-M6** (adb-Provisionierung). **E-20 erledigt:**
Emulator-Displaysperre freigegeben, Snapshot `vigil-do-gesperrt` angelegt (`tools/emulator.sh displaysperre`) –
Sperr-Karten laufen echt. M7 umfasst Release-Skript `tools/release.sh`, Build-Typ `r8test` + `pruefeR8test`, lokale
Prüfung `tools/pruefen.sh` (E-104, kein CI), Barrierefreiheits-Abnahme, Android-16-Anzeige, Seite FRP-Konten
(E-54), E-100…E-104; M6 grün, M5 und M4 abgeschlossen, M3 im Kern grün, M2 grün, M1 abgeschlossen, M0 grün. **0.9.6 (vc 19):**
API-35-Fix `auto_time` (Schalter „Automatische Einstellung“ entsperrt) live auf Core-M6 + Emulator
grün; NTP pausiert (wartet auf Android 16 auf dem Core-M6, Offen 21 auskommentiert, kein NTP-Code);
Organisationsname-Recherche (Offen 22); Appbewertung `BERICHT-APPBEWERTUNG-2026-10-11.md` (Alltag/
Langzeittest GRÜN, Sicherheit GRÜN).

## Arbeitsregeln

- **E-102 Parallelarbeit (geteilter Arbeitsbaum und Index):** Testagenten committen nur ihre eine Berichtsdatei mit
  `git commit -o docs/GERAETETEST-….md`; Implementierungsagenten stagen gezielt (`git add <Datei> …`) **nur unmittelbar
  vor dem Commit** – nie `git add -A`, nie `git stash`; `git pull --rebase origin main` nur bei sauberem `git status`.
- **E-104 kein CI** (Repo privat): Prüfung läuft **lokal** vor jedem Commit und Release mit `tools/pruefen.sh`
  (Gradle-Wrapper-Prüfsumme + `pruefeModulgraph spotlessCheck testDebugUnitTest lintDebug detekt assembleDebug
  assembleUpdateProbe assembleR8test pruefeR8test`); **Debug-APK, Update-Probe und r8test stammen immer aus demselben Lauf** (M7-D1-Befund 1).
- Build nie parallel: `flock -w 3600 ~/.warden-build.lock ./gradlew --no-daemon …` (gilt auch für `tools/pruefen.sh`
  und `tools/release.sh`).
- Agenten lesen und erzeugen keinen Release-Schlüssel, öffnen keine `keystore.properties` und tragen keinen
  Fingerabdruck in `tools/release-fingerprint.txt` ein (E-9, E-98).
- **Kotlin-2.4-Idiome nur für neue APIs (V-14):** Context Parameters und Explicit Backing Fields (stable in
  Kotlin 2.4) werden für **neue** Kern-APIs geprüft; bestehende APIs werden nicht rückwirkend umgestellt
  (kein Retrofit – Bericht Abschnitt 5, V-14).

## Erledigt

### Nutzerauftrag 27.10.2026 (X-B1, AA-A1, AC-A1) – Version 1.1.15 – 27.10.2026 (Umsetzung in 1.1.15)

- Auftrag wörtlich „satz abschwächen und xb1 und aa-a1“; drei Punkte, kein weiterer Umfang; FT15 hatte 1.1.14 ohne neue
  Befunde bestätigt.
- **X-B1 Ursache (AOSP, `lc/w-15.log`):** der Start der Fläche wartet auf die Pause der oberen Activity
  (`TaskFragment.resumeTopActivity` → `startPausing`, `PAUSE_TIMEOUT` 500 ms); `completePause(resumeNext)` setzt die dann
  obere Aufgabe fort – unter Dauerfeuer die Einstellungen; die Sperre beim Start kommt erst in `realStartActivityLocked`.
  **Fix:** `android:resumeWhilePausing="true"` an `KioskActivity` (Alias erbt): `pauseImmediately`, Start und Sperre im
  selben Aufruf. Verworfen: `moveTaskToFront` (`REORDER_TASKS`, dieselbe Pause), BAL (nicht die Ursache), Takt/Flags der
  Wache (nur statistisch), früheres `startLockTask` (kein Token vor dem Start, „Invalid task, not in foreground“).
  Grenzen: obere Activity mit Bild-im-Bild; eine andere laufende Pause (dann sperrt das nächste Zeigen der Wache); ADB
  bleibt mächtiger (`am stack remove`, `am force-stop`; `cmd activity task lock stop` beendet `LOCKED` nicht).
- **AA-A1 Ursache:** die Seite las nur bei Protokollzeile, Öffnen oder „Jetzt prüfen“. **Fix:** `Waechterbereich.nachLauf`,
  `Bedienung.wlanStand`, `NeuLesenImVordergrund(wlanStand, ruheMs = 0)` auf der WLAN-Seite. Andere Detailseiten mit
  demselben Muster (Rufumleitung, Bildschirmübertragung, Kamera/Mikrofon bei Sperre, Bluetooth, Datenträger,
  Grundlinien-Seiten) bewusst unverändert.
- **AC-A1:** Karte und Dialog en/de abgeschwächt; Teilbericht 1.1.14 §10 (Recherche `LocationAccessCheck`,
  `getLastAccessBackgroundTime`, `processStateToUidState`), `PRIVACY.md`, Plan E-114.
- Tests: `FeatureTestElfDauerfeuerTest` (neu), `FeatureTestZehnModellTest` (Stand `sofort`, `ALT_1110`),
  `FeatureTestZehnFlaecheTest` (Manifest), `WlanSeiteLaufTest`, `WlanSeiteAuffrischenTest`, `WlanHintergrundAblaufTest`;
  10 Bilder neu. Rot-Probe mit 1.1.14: 3 von 3 rot; Modell 1.1.14 rot in 164 von 600 Dauerfeuer-Läufen.
- Manifest `:app` `+ android:resumeWhilePausing="true"` (einzige Änderung); kein neues Recht, kein Netzwerkcode,
  nichts Neues gespeichert. Debug-Logzeile `WLAN-Seite: Lauf <n> fertig – …`.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.15“ (Feature-Test 16, Tabelle AD).

### Funktion „WLAN auch im Hintergrund“ (Nutzerentscheidung 27.10.2026, Plan E-114) – Version 1.1.14 – 27.10.2026

- Grundlage: „Standortrecht im Hintergrund genehmigt“ (Nutzer, 27.10.2026); E-113 sagte „kein
  `ACCESS_BACKGROUND_LOCATION` – eine Erweiterung bräuchte eine neue Entscheidung“, E-114 ist sie.
- Recherche (AOSP `android15-release`, Teilbericht §2): mit erteiltem Hintergrund-Recht setzt `PermissionPolicyService`
  den App-Op `FINE_LOCATION` auf „erlaubt“ – `ConnectivityService` hebt die Schwärzung der `WifiInfo` beim Zustellen
  auch ohne sichtbare Seite auf, `getConfiguredNetworks` liefert die Liste (Device Owner: ganze Liste); ab API 30 öffnet
  die alleinige Anfrage die Einstellungsseite („Immer zulassen“, `NO_UI_SETTINGS_REDIRECT`); das Recht ist
  `hardRestricted`, `adb install` und Vigils Installer-Sitzung geben es frei; Entzug beendet den Prozess;
  `LocationAccessCheck` erinnert (nur bei Zugriffen im Uid-Zustand Hintergrund – AC-A1, 1.1.15: bei Vigil womöglich
  nie); `revokeSelfPermissionOnKill` widerriefe erst beim Prozessende.
- Umsetzung: `Wlanhintergrund` (Kern), Einstellwert `wlanHintergrund`, Leser/Wache mit Namens-Schranke
  (`namenNutzbar`, `laufzeit/Vordergrund`), Empfänger `CONFIGURED_NETWORKS_CHANGE` (nur mit „Netznamen prüfen“),
  `Wlanortdienst` (ein ohne, aus mit PIN; „Netznamen prüfen“ aus schaltet mit aus), Karte, Dialog, Lagen inkl. Kiosk,
  Zustandszeile bei Entzug (24 h), Texte en/de, Debug `wlan_ort --es fall hintergrund|hintergrund_entzug`, `wlan_lesen`
  mit Hintergrund-Zeile.
- Manifest `:waechter` `+ ACCESS_BACKGROUND_LOCATION`; `WlanStandortRegelnTest` erweitert; `Selbstgewaehrung`
  unverändert; kein Vordergrunddienst, kein `NEARBY_WIFI_DEVICES`, kein Netzwerkcode.
- Tests: Kern `WlanHintergrundTest`, Robolectric `WlanwacheHintergrundTest`, `WlanLeserTest`, App
  `WlanHintergrundDienstTest`, UI `WlanHintergrundUiTest` (21 Bilder `waechter_wlan_hg_*`), 12 WLAN-Bilder neu.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.14“ (Feature-Test 15).

### Befund Emulator-Feature-Test 13 (Z-B1) – Version 1.1.13 – 27.10.2026 (Umsetzung in 1.1.13)

- Feature-Test 13 (1.1.12, vc 44): Y-B1…Y-B5 bestätigt behoben, Rückschritt-Proben Y-R1…Y-R6 grün, kein Wortlaut-Befund.
  Ein Befund (sehr niedrig, Race).
- **Z-B1 Ursache (Code, AOSP und Logcat):** `Wlanwache.abmeldenBehalten()` ersetzte den Merker durch `verbunden`; folgt
  eine Neuanmeldung der vorigen, bevor deren Rückrufe kamen (Einschalten über den Android-Dialog: `einschalten` +
  `auffrischen`), ist `verbunden` leer – der Beginn war weg. Dazu kam der Rückruf der abgemeldeten Anmeldung noch an
  (`ConnectivityManager.CallbackHandler` holt ihn unter `sCallbacks` und ruft ihn danach ohne Sperre auf; er wartete auf
  die Wache, während der Strang neu anmeldete): zweimal „(schon da)“ binnen 1 ms (02:06:15). In den Wiederholungen 2
  und 4 (03:37:01, 03:39:50) verwarf Android ihn („callback not found for CALLBACK_AVAILABLE message“) – der Beginn ging
  auch dort verloren (`seit` 1169798 → 1221595, 1340017 → 1391264; die Wache war in diesem Prozess schon angemeldet).
- **Fix:** Merker zusammenführen statt ersetzen (`verbunden` hat Vorrang), nur Beginn/„bekannt“/Lage (kein Netzname,
  keine `networkId`), leer, sobald die neue Anmeldung bereit ist (I-1) oder die Verbindung getrennt ist; `abmelden`
  vergisst alles. Rückrufe eines abgemeldeten Callback-Objekts sind wirkungslos (auch keine vorzeitige Bereitschaft,
  kein falsches „getrennt“). I-1, Anmeldefenster und „neuer Handle beginnt neu“ unverändert.
- Debug: `wlan_lesen --ez doppelt true [--el pause_ms <n>]`, `wlan_lesen` zeigt `vorher=<n>`.
- Tests: laufzeit `WlanwacheTest` (4 neue Fälle); mit der Wache von 1.1.12 rot (4 von 6).
- Kein neues Recht, keine Manifest-Änderung, kein Netzwerkcode, nichts Neues gespeichert.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.13“ (Feature-Test 14, Bestätigung).

### Befunde Emulator-Feature-Test 12 (Y-B1…Y-B5) – Version 1.1.12 – 27.10.2026 (Umsetzung in 1.1.12)

- Feature-Test 12 (1.1.11, vc 43): alle Zeilen der Prüftabelle §7 des Teilberichts `1.1.11-wlan-standort.md` bestätigt
  (Rechtedialog nur auf Wunsch, nie selbst gewährt, Namen nur im Vordergrund, Evil-Twin-Fall Gefahr genau einmal, Entzug
  und Standortfunktion je eine Zeile, Update-Kette, kein Klartextname außerhalb der Live-Zeile). Fünf Befunde.
- **Y-B3 (niedrig) Ursache:** `WlanWaechter.ohneOrt` ließ Sitzungen (`k=`), Drossel `d-<Prüfwert>-<Art>` und `v-…`
  stehen. **Fix:** nur namenlose Schlüssel bleiben (Lage ohne Netz und „Name lesbar“, Sitzungen ohne Netzschlüssel,
  Betriebsart, Drossel als `*<n>-<Art>` mit Zeit und Stufe); mit Namen zählen die namenlosen Eimer mit
  (`WlanBewerter.vergleichseimer`). Texte (Rückmeldung, Sicherheitszeile – alte bleibt übersetzbar –, Karte, Dialog),
  `PRIVACY.md`, Teilbericht §3/§5/§6.
- **Y-B1 (niedrig) Ursache:** `Wlanwache.neuAnmelden()` vergaß die Verbindungen. **Fix:** `vorNeuanmeldung` – dieselbe
  Verbindung (gleicher Handle, „schon da“) behält Beginn, „bekannt“, Lage; Kern: `Wlanstand.verbindung`, „Verbunden
  seit“ bleibt bei „schon da“ derselben Verbindung (auch Prozess-Neustart; Stand von 1.1.11 über die laufende Sitzung).
- **Y-B5 (niedrig) Ursache:** Zustand nur in der Karte; die Seite entstand beim erneuten Öffnen über ein Meldeziel
  (`wl.sh`: `am start … ZIEL` nach dem Sprachwechsel) neu – eine reine Konfigurationsänderung behielt ihn (Robolectric
  belegt). **Fix:** `Wlananfragegedaechtnis` im Prozess (`:app/Bedienung`), `WlanortAbhaengigkeiten.wlanAnfrageMerken`,
  `Wlanortlage.ablehnung`; vergessen bei erteiltem Recht.
- **Y-B2/Y-B4 (sehr niedrig):** Gründe je Lage (Netzname, Wächterzustand), Dialog je Lage (erteilt / fragt nicht mehr /
  fragt).
- A-1…A-11: kein Code-Fehler von 1.1.11; S-6 und „Nur dieses Mal“ bewusst unverändert.
- Tests: kern `WlanVergessenTest` (Eigenschaft, 500 Verläufe), laufzeit `WlanwacheTest`, ui
  `FeatureTestZwoelfNeuaufbauTest`, `FeatureTestZwoelfTest` (en/de, zwei neue Bilder); mit 1.1.11 rot (Kern 4/5, Wache
  1/2, Neuaufbau 2/2). Tests aus 1.1.11 grün (`WlanStandortUiTest`: Zustand „Standortfunktion aus“ hat jetzt den eigenen
  Text, Y-B2).
- Kein neues Recht, keine Manifest-Änderung, kein Netzwerkcode; gespeichert wird nichts Neues (die Lage trägt zusätzlich
  die Verbindungs-Nummer `<BOOT_COUNT>-<Handle>`, wie die Sitzungen schon).
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.12“ (Feature-Test 13, Bestätigung).

### Befunde Emulator-Feature-Test 10 (W-B1…W-B3) – Version 1.1.10 – 26.10.2026 (Umsetzung in 1.1.10)

- Feature-Test 10 (1.1.9, vc 41, Bestätigung): V-B1 im Normalfall bestätigt (`LOCKED` 2,0…3,4 s nach dem Entsperren,
  nach einem Prozess-Tod 2,4 s, kein Rückschritt, R-1…R-6 grün). Neu **W-B1 (mittel):** ein Fremdstart in den ersten ≈
  1…3 s nach dem Erscheinen der Fläche pausierte sie vor dem Anheften, die andere App blieb 12,4…22,1 s ohne Lock Task
  vorn (8 von 11 Läufen mit Escape); **W-B2 (niedrig):** `ANGEHEFTET` trotz abgelehntem `startLockTask()` (V-5, V-12,
  V-15); **W-B3 (niedrig):** Wachhund-Zeile der Ankerbindung fehlte im Boot-Weg (9 von 9), ohne Kiosk die Zählung.
- **W-B1 Ursache:** Anheften erst in `onResume`, hinter Lesefaden und erstem Frame (2…9 s am Emulator); der Vorlauf
  zeigte genau einmal, `entscheiden` nur bei `RESUMED`. **Fix (Ansätze 1, 3, 4; 2 geprüft, nicht nötig):**
  `android:lockTaskMode="if_whitelisted"` an `KioskActivity` (Alias erbt es, `ParsedActivityImpl.makeAlias`) – Android
  sperrt die Aufgabe in `realStartActivityLocked` beim Start, vor `onCreate`, auch beim eigenen Startbildschirm-Start
  (`ActivityOptions.setLockTaskEnabled` wirkte nur bei Vigils Starts und wirft ohne Freigabe `SecurityException`).
  Kiosk-Wache (`Kioskwache.kt`: `Wachregel`, `Anheftwache`, `Kioskwache`; eigener Faden `vigil-kiosk-wache`, 0,5 s, ≤ 20
  s, nie verlängert; Ende bei gesperrt, Kiosk aus, Lösen; wartet bei Notruf-Wahl, Anruf, Sperrbildschirm, fehlender
  Freigabe; zeigt eine lebende Fläche per `onNewIntent`, ohne lebende höchstens 2 neue Instanzen je Wache).
  Notruf-Vorrang in `KioskActivity.zeigen` (bis 1.1.9 holte der Betriebsstart die Fläche über eine offene Notruf-Wahl).
- **W-B2 Fix:** `Anheftpruefung` (10 × 100 ms `lockTaskModeState`), `ANGEHEFTET (… , LOCKED nach … ms)` erst bei
  Androids Bestätigung, sonst „Anheften abgelehnt … – die Kiosk-Wache versucht es erneut“; `SCHON (LOCKED, …)` mit
  Strenge und Merkmalen; `neu (…, Lock Task …)`.
- **W-B3 Ursache und Fix:** Zählung blieb ohne Kiosk wirklich aus (nicht nur die Zeile). Der Anker entsteht in
  `RUNNING_UNLOCKING`, `isUserUnlocked()` ist dort noch `false`. `Direktstart.nachholen(…, ceKomponente = true)` aus
  Prozessanker, Device-Admin-Empfänger und Kiosk-Fläche (nicht directBootAware ⇒ CE offen); Richtlinien-Empfänger
  unverändert. Logzeile „… vor Prozessanker nachgeholt (Entsperrung läuft, CE-Speicher offen)“.
- BAL: `BAL_ALLOW_VISIBLE_WINDOW` bzw. `BAL_ALLOW_ALLOWLISTED_COMPONENT` (Device Owner), die Sperre beim Start ist kein
  Start. Bremse zählt nur `onCreate`; `rapidActivityLaunch` nur echte Starts.
- Grenzen: überholt ein Fremdstart den Start der Fläche, holt die Wache sie binnen ≈ 1…1,6 s zurück (Modell); stirbt
  Vigil bei offener, gesperrter Notruf-Wahl, räumt Android sie mit ab (vorbestehend, AOSP `clearLockedTask`); Anruf
  nicht feststellbar ⇒ die Wache zeigt nicht.
- Tests: app `FeatureTestZehnModellTest` (Android als Test-Doppel, 2 000 zufällige Läufe, Reproduktionen des Testers;
  1.1.9-Verdrahtung rot), `FeatureTestZehnFlaecheTest` (Robolectric, `AnheftenShadow`; kurz zurückgesetzter Stand 8 von
  11 rot), `KioskwacheTest`; laufzeit `DirektstartTest` (Anker in `RUNNING_UNLOCKING` – mit 1.1.9 rot);
  pruefung-architektur `DirektstartRegelnTest` (CE-Beleg nur aus nicht-directBootAware-Komponenten). Kiosk-Tests aus
  1.1.7/1.1.8/1.1.9 grün.
- Kein neues Recht, kein Netzwerkcode, keine neuen Daten, keine neuen Texte (nur Logcat); Manifest: nur `lockTaskMode`.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.10“ (Feature-Test 11, Bestätigung).

### Befund Emulator-Feature-Test 9 (V-B1) – Version 1.1.9 – 26.10.2026 (Umsetzung in 1.1.9)

- Feature-Test 9 (1.1.8, vc 40, Bestätigung): U-B1 behoben (HOME im Kiosk ohne Schleife, ≈ 350 Drücke, `neu` 1,
  `rapid` 0), Bremse und Wachhund (W-1…W-3), U-B2 (Notruf-Wahl, N-1…N-4) und die Rückschritt-Proben bestätigt. Neu
  **V-B1 (mittel, Funktion/Sicherheit, vorbestehend):** nach einem Neustart mit aktivem Kiosk stand die Fläche sofort vorn,
  der Lock Task galt in 3 von 6 Neustarts aber erst nach 20,5 / 21,9 / 25,3 s (`NONE`, Settings per `am start` 16 s
  vorn); Nebenbeobachtung: „Wachhund: Prozessstart schon früh gezählt“ fehlte in den Boot-Läufen.
- **V-B1 Ursache:** `KioskActivity.zustandLesen` las auf dem einen Strang. Im Direktstart wartet der Start der
  Application auf `ACTION_USER_UNLOCKED`; kam der Broadcast vor dem `onResume` der Fläche, stand die Start-Arbeit
  (Protokollkette ≈ 9,7 s am Emulator, Selbsttest, Betriebsstart mit Wächterlauf) vor dem Lesen – angeheftet erst
  0,13–0,22 s nach „Betriebsstart (Dienststart): fertig“; kam die Fläche zuerst, nach ≈ 2 s. Ebenso nach einem
  Prozess-Tod (K-4, ≈ 5 s).
- **V-B1 Fix:** `Kiosklesefaden`/`Kiosklesung` (`:app`): Lesen von `zustand/kiosk.json` auf einem eigenen Faden (nie
  Strang, nie Hauptfaden; nur lesend, eigene `KioskSpeicher`-Instanz, `DatenOrte.kiosk`), Anheften gleich danach auf dem
  Hauptfaden; K-02 schon nach dem ersten Lesefehler vorläufig fail-closed; nie anheften während eines laufenden Schlusses.
  Freigabeliste und Merkmale stehen als DPM-Richtlinie `lockTask` über den Neustart (Beleg Feature-Test 9: `LOCKED` vor
  dem Betriebsstart) – der schnelle Pfad setzt nichts, der Kioskpfad setzt beides beim Betriebsstart wie bisher; das Log
  nennt beim Anheften Zeit, Strenge und die gesetzten Merkmale (`LockTask.merkmaleGesetzt`). Vorlauf beim Prozessstart
  (`Kiosklesefaden.vorlauf` aus `VigilApplication.starten`): bei aktivem Kiosk die Fläche sofort zeigen.
- **Nebenbefund Ursache und Fix:** der Prozessanker wird nach der Entsperrung vor `ACTION_USER_UNLOCKED` gebunden; seine
  Signale standen vor der Startroutine und fanden keine Leser (bei Kiosk aus fehlte der Wachhund-Zählschritt des
  Boot-Starts). `Direktstart.nachholen`: Prozessanker, Device-Admin-/Richtlinien-Empfänger und Kiosk-Fläche holen den
  wartenden Start vor dem ersten Einreihen nach (genau einmal; gesperrt ohne Wirkung).
- Grenzen: vor der ersten Entsperrung läuft keine Activity von Vigil (Sperrbildschirm bzw. Androids `FallbackHome`);
  fehlte die Lock-Task-Freigabe nach dem Neustart, bliebe es beim Weg über den Betriebsstart.
- Tests: app `FeatureTestNeunModellTest` (Modell mit virtueller Uhr, 2 000 zufällige Reihenfolgen; 1.1.8-Verdrahtung
  rot), `FeatureTestNeunFlaecheTest` (Robolectric, hängender Strang, verzögerte Datei, Prozess-Tod, Vorlauf, K-02,
  Direktstart, Beenden; mit dem `KioskActivity` von 1.1.8 9 von 12 rot), `KioskActivityTest` (Test „nicht anheften,
  solange der Strang hängt“ umgekehrt); laufzeit `DirektstartTest` (`nachholen`, Reihenfolge Startroutine vor den
  Signalen – mit 1.1.8 rot); pruefung-architektur `DirektstartRegelnTest`. Kiosk-Tests aus 1.1.7/1.1.8 grün.
- Kein neues Recht, kein Netzwerkcode, keine neuen Daten, keine neuen Texte, Manifest unverändert.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.9“ (Feature-Test 10, Bestätigung).

### Befunde Emulator-Feature-Test 8 (U-B1 Rückschritt, U-B2) – Version 1.1.8 – 26.10.2026 (Umsetzung in 1.1.8)

- Feature-Test 8 (1.1.7, vc 39, Bestätigung): das Beenden des Kiosks ist sauber (T-B1 behoben: 10/10 Debug-Läufe nach
  HOME, 12/12 Läufe mit echter PIN ohne HOME, kein „App is not available“); R-1, R-2, R-4, R-5 bestätigt. Neu: **U-B1
  (hoch, Rückschritt durch 1.1.7)** – „Home“ im Kiosk (STANDARD und STRENG) startete `KioskStartAlias` in einer
  Endlosschleife (≈ 28 Starts/s, Fläche unbedienbar, Vigil alle ≈ 7 s vom System getötet, nur ein Neustart half, im
  Test viermal); **U-B2 (mittel, vorbestehend)** – der Notruf-Knopf öffnete nur „Phone is not available right now“.
- **U-B1 Ursache:** 1.1.7 ließ den Alias in `onCreate` die Fläche nach vorn holen und `finish()` rufen. Android startet
  eine beendete Startbildschirm-Activity sofort neu, und der Start der Fläche aus dem Alias landete bei ihm selbst
  (gleiche Ziel-Activity, `singleTask`, obenauf ⇒ `result code=3`, `wm_new_intent` auf den Alias) – die echte Fläche
  kam nie nach vorn. Auch nach einem Neustart mit aktivem Kiosk lief die Schleife an (dort endete sie zufällig nach
  ≈ 3 s). Die Robolectric-Tests bildeten das System nicht nach.
- **U-B1 Fix (Weg 3: die Fläche ist der Startbildschirm, eine Activity, eine Aufgabe):** der Alias schließt sich nie
  bei aktivem Kiosk und leitet nicht weiter (`KioskActivity.onCreate`); Vigil zeigt die Fläche bei aktivem Alias als
  Startbildschirm (`KioskActivity.zeigen`/`zeigenIntent`: `ACTION_MAIN` + `CATEGORY_HOME`, ohne Komponente, nur im
  eigenen Paket ⇒ Aufgabe `type=home`; `Kioskbetrieb.zeigen`, Kachel), sodass „Home“ dieselbe Instanz trifft
  (`onNewIntent`) und im Lock Task nur diese eine Aufgabe liegt; `Kioskschluss` schließt erst bei „frei“ **und**
  zurückgenommenem Alias (sonst startete Android die Fläche sofort neu), räumt einen verwaisten Alias einmal auf (K-03)
  und bleibt nach ≈ 30 s offen mit dem Ausfall „Startbildschirm-Alias nach dem Beenden noch aktiv – Kiosk-Bildschirm
  bleibt offen“ (`Kioskbetrieb.schlussGescheitert`). Die Reihenfolge des Beendens aus 1.1.7 (erst Lock Task lösen, dann
  Alias, Restriktionen, Freigabeliste) bleibt. STRENG: ohne `LOCK_TASK_FEATURE_HOME` fehlt nur die Home-Schaltfläche;
  der Alias ist auch dort Startbildschirm, eine Home-Taste führt in dieselbe Fläche (Prüftabelle 1.1.7 U-3 b war falsch).
- **Wachhund griff nicht – Ursache:** gezählt wurde erst beim Signal `ANKER_GEBUNDEN` auf dem Strang, hinter
  Startroutine und Betriebsstart (> 7 s im belasteten Lock Task); Android tötete Vigil vorher – kein Zählschritt.
  **Fix:** `kern/automatik/Startschleife` (Bremse: 10 neue Instanzen der Fläche in 10 s ⇒ einmal Notausgang
  `Kioskpfad.absturzschleifeLoesen(…, art = Startschleife)`, Protokoll „Kiosk gelöst (Startschleife): …“, Ausfall
  „Kiosk nach Startschleife gelöst: Kiosk-Bildschirm: Startgrenze 10 in 10 s erreicht“), `Kioskbetrieb.flaecheGestartet`
  (aus `onCreate`), `Kioskbetrieb.prozessstartFrueh` (bei aktivem Kiosk vor dem Betriebsstart, einmal je Prozess; die
  Ankerbindung zählt dann nicht doppelt). Debug `startschleife_test`. Grenze: ein Tod vor dem Ende der Startroutine
  (≈ 1,5 s) zählt weiterhin nicht.
- **U-B2 Ursache:** im gesperrten Zustand ersetzt Android jede Activity eines nicht freigegebenen Pakets durch
  `BlockedAppActivity` (`ActivityStartInterceptor`), auch die Telefon-App (`ACTION_DIAL tel:112`); die
  `isEmergencyCallTask`-Ausnahme greift dort nicht (der Wortlaut „AOSP lässt die System-Telefon-App im Lock Task zu
  [Wissen]“ stimmte nicht). **Fix:** der Knopf öffnet die Notruf-Wahl des Systems (`ACTION_DIAL_EMERGENCY` mit 112, an
  das Paket der ersten System-Activity dafür, `LockTask.notrufWahl`/`notrufPaket`), und nur dieses Paket kommt zu Vigil
  in die Freigabeliste (`LockTask.vorbereiten`, `freigabeliste`); die Telefon-App bleibt gesperrt (auf AOSP/Pixel
  trennbar). Grenzen: liegt die Notruf-Wahl in der Telefon-App selbst, ist diese im Kiosk erreichbar; andere Activities
  des Notruf-Pakets können sich öffnen (STANDARD/SCHNELL über Mitteilungen); der Anrufbildschirm eines echten Notrufs
  ist nicht prüfbar (L2C, Core-M6).
- Tests: kern `StartschleifeTest`, `KioskTest` (Art „Startschleife“); app `FeatureTestAchtHomeTest` (Robolectric mit
  nachgebildetem System inkl. „beendeter Startbildschirm wird sofort neu gestartet“ – mit dem `onCreate` von 1.1.7 rot:
  25 Starts), `KioskschlussStartbildschirmTest`, `FeatureTestAchtManifestTest`, `FeatureTestAchtBremseTest`,
  `FeatureTestAchtNotrufTest`; `FeatureTestSiebenKioskTest` (der Test „Alias schließt sich“ ist umgekehrt).
- Texte: neue Kern-Texte mit Übersetzung (`km_ki_startgrenze`, `km_ki_start_aber`, `km_ki_start_aus`,
  `km_ki_alias_offen`, `km_bn_startschleife`), Notruf-Knopf „Notruf-Wahl“/„emergency dialer“. Kein neues Recht, kein
  Netzwerkcode, keine neuen Daten. Manifest: `:geraet` `<queries>` + `DIAL_EMERGENCY`. Freigabeliste: Vigil + Notruf-Wahl.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.8“ (Feature-Test 9, Bestätigung).

### Befund Emulator-Feature-Test 7 (T-B1) – Version 1.1.7 – 26.10.2026 (Umsetzung in 1.1.7)

- Feature-Test 7 (1.1.6, vc 38, Bestätigung): alle Zeilen der Tabelle „Umsetzung in 1.1.6“ bestätigt (T-1…T-6),
  Rückschritt-Proben R-1…R-5 grün, Kurz-Regression grün; kein Absturz, kein ANR. Neu: T-B1 (niedrig, Funktion – Kiosk
  beenden nach „Home“: einmal in vier Läufen „App is not available“, LOCKED bis „OK“).
- **T-B1 Ursache:** `Kioskpfad.aufraeumen` leerte die Freigabeliste bei gesperrtem Kiosk; Android räumte die
  Kiosk-Aufgaben ab und startete den Launcher, bevor es den Lock Task (per Handler) aufhob – im Wettlauf wurde der
  Launcher als gesperrte App abgefangen (`BlockedAppActivity`, im Lock Task immer startbar ⇒ wieder LOCKED). Nach „Home“
  lag zusätzlich der Alias als zweite gesperrte Aufgabe obenauf. Nicht durch 1.1.6 (`singleTask` der `MainActivity`
  berührt keinen Kiosk-Task).
- **T-B1 Fix:** `kern/automatik/Sperrende` (begrenzter Ablauf „lösen anfordern – auf frei warten“, 50-ms-Takt, drei
  Anforderungen, unlesbar nie frei, nach der Freigabe nur stabil frei); Port `Kioskgeraet.sperreLoesen`/`sperreFrei`
  (`:geraet/LockTask`, liest `ActivityManager.lockTaskModeState`, wartet nur auf dem Strang); `Kioskpfad.aufraeumen` in
  der Reihenfolge Lock Task lösen → Alias → eigene Restriktionen → Freigabeliste (Notausgang ohne Fläche, danach
  nachgeprüft, sonst „Lock Task“ offen); `KioskActivity`: `flaecheLoesen` (der Pfad bittet die lebende Fläche um
  `stopLockTask`), `Kioskschluss` (schließen nur bei NONE, nicht blockierend; sonst Fläche offen und Ausfall
  `Kioskbetrieb.sperreNichtGeloest`), der Alias holt die eine Fläche nach vorn und schließt sich; `Kioskbetrieb` schließt
  nach Kiosk-Boot-Lösen und Absturzschleife eine lebende Fläche (`flaecheSchliessen`). Neuer Ausfalltext mit
  Übersetzung (`km_ki_sperre_offen`).
- Tests: kern `SperrendeTest`, `KioskendeTest` (nachgebildetes Android, Eigenschaft „nie Fläche weg bei gesperrtem Lock
  Task“), `KioskTest`; app `KioskschlussTest`, `FeatureTestSiebenKioskTest` (Robolectric); geraet `LockTaskSperreTest`.
- Manifest unverändert; kein neues Recht, kein Netzwerkcode, keine neuen Daten.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.7“ (Feature-Test 8, Bestätigung).

### Befunde Emulator-Feature-Test 6 (P-B1, P-B2) – Version 1.1.6 – 26.10.2026 (Umsetzung in 1.1.6)

- Feature-Test 6 (1.1.5, vc 37, Abschluss): alle Zeilen der Tabelle „Umsetzung in 1.1.5“ bestätigt (Q-1a…Q-6),
  Rückschritt-Proben R-1…R-5 grün; kein Absturz, kein ANR. Neu: P-B1 (niedrig, Funktion), P-B2 (sehr niedrig,
  Sprache), Beobachtungen S-1…S-6 (ohne Befund-Status).
- **P-B1:** Manifest `MainActivity` `launchMode="singleTask"` (Affinität des Pakets); `laufzeit/Appstart` – der eine
  Intent auf die Haupt-Activity in Launcher-Form (`Intent.makeMainActivity`, ohne Paket, `Appstart.FLAGS`, Ziel als
  Extra); `Melder.oeffnen` (alle Mitteilungsarten und der Knopf) darüber statt `getLaunchIntentForPackage` (trug das
  Paket ⇒ nach dem Antippen passte kein Launcher-Start mehr zum Task); `MainActivity.intent` für `Kacheldienst.leihnutzer`
  und `Nebennutzer` (vorher `Intent(app, MainActivity::class.java)` ohne Aktion); `LeihnutzerKachel` mit
  `Appstart.FLAGS`. Kiosk und Entschärfen unverändert (eigene Tasks). Grenze: ein Launcher-Start schließt eine aus
  Vigil geöffnete fremde Seite im Task (App-Info, Dateiauswahl).
- **P-B2:** `ProtokollDetailInhalt` mit `typName`; `typWort(Eintragstyp)` vollständig über `when`; Referenzbild
  `protokoll_detail_loeschvermerk_en` neu („Type Security“).
- Aufräumen `/sdcard/Download` (Test-Exporte): Hinweis im Testbericht (dürfen bleiben; entfernen von Hand in „Dateien“).
- Tests: app `FeatureTestSechsManifestTest`, `FeatureTestSechsNavigationTest`; laufzeit `AppstartTest`; ui
  `FeatureTestSechsProtokollTest`; Konsist `AppstartRegelnTest`.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.6“ (Feature-Test 7, Bestätigung).

### Befund Emulator-Feature-Test 5 (N-B1, Beobachtungen O-1…O-6) – Version 1.1.5 – 26.10.2026 (Umsetzung in 1.1.5)

- Feature-Test 5 (1.1.4, vc 36): alle am Emulator prüfbaren Zeilen der Tabelle „Umsetzung in 1.1.4“ bestätigt (M-1a…f,
  L-B1a/b, W-1, N-1, P-1 bis auf `passt=true`, P-2, D-1), Rückschritt-Proben R-1…R-7 grün; kein Absturz, kein ANR.
  Neu: N-B1 (niedrig, Prüfwerkzeug) und Beobachtungen O-1…O-6.
- **N-B1:** `kern/protokoll/Neubeginn`: `LetzterExport`, `Vorkette.export`, Vermerk „…, letzter Export bis Laufnummer x
  mit Kopf-Hash g)“, `letzterExport(z)`; `Exportformat.vermerk`/`vermerkBis` (die Exportzeile, `app/Exportdienst`);
  `Exportpruefung.vorkette` → `Praefixbefund.AusVorkette(bisN, abgleich, fehlend)` mit `Vorkettenabgleich` (PASST,
  LUECKE, UNBELEGT, WIDERSPRICHT); `ui/protokoll/ExportSeite` je Stufe ein Text (`ex_p_vor_loeschung_*`);
  `Kernmuster` `km_lv_vermerk_export`; `tools/protokoll-pruefen.kts` `--loeschvermerk` (gleiche Regel), Fixtures
  `geloescht-nach-export.zip`, `geloescht-luecke.zip`, `vor-loeschen-frueh.zip`, Selbsttest +7. Entscheidung: ein
  Anker im Vermerk statt einer Ausnahme „eine Zeile davor passt“ – nur der Hash belegt die Verbindung; ein älterer
  Export bleibt „nicht prüfbar“ mit der Zahl der fehlenden Zeilen, nie „passt“.
- **O-1:** `ProtokollZustand.kurz` (Vermerk ungekürzt, `hashKurz`), `inhaltUebersetzt`, `ProtokollDetailInhalt`
  („Original (Protokoll)“); Referenzbilder `protokoll_loeschvermerk_en`, `protokoll_detail_loeschvermerk_en`.
- **O-3:** `Netzauswertung.bekannt(s, u, spur)` – DoT nie bekannt (TOFU nur DoH), offene Befunde vor „Lernphase“
  (`NetzauswertungWaechter.zusammenfassung`, `Netzauswertungsanzeige.zustand`), Text `w_na_lernphase_dot`; Teilbericht
  Netzauswertung §14 (Entscheidung, Lernphase endet von selbst nach 7 Tagen ab dem ersten Stapel mit Domains).
- **O-4:** `VigilNavigation`: `meldezielRoute`, `meldezielOeffnen` (`popUpTo<Start>`, `launchSingleTop`).
- Anleitungen O-2 (Kaltstart mit `run-as … kill -9`), O-3 (DoH-Regression), O-5 (WLAN-Drossel 24 h), O-6 (Altformen)
  im Testbericht.
- Tests: `ExportpruefungTest`, `ProtokollDateiTest`, kern `NetzauswertungTest`, `NetzauswertungWaechterTest`, ui
  `NetzauswertungTest`, `FeatureTestFuenfTest` (neu: -ProtokollTest, -BilderTest, -ExportTest, -NavigationTest),
  Selbsttest `tools/protokoll-pruefen-selbsttest.sh`.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.5“ (Feature-Test 6, Abschluss).

### Befund Emulator-Feature-Test 4 (L-B1, Beobachtungen §16) – Version 1.1.4 – 26.10.2026 (Umsetzung in 1.1.4)

- Feature-Test 4 (1.1.3, vc 35): alle am Emulator prüfbaren Zeilen der Tabelle „Umsetzung in 1.1.3“ bestätigt (K-1…K-3,
  B-W, L-1…L-3, A-2), Rückschritt-Proben R-1…R-6 grün, R-7 teilweise (L-B1); kein Absturz, kein ANR. Neu: L-B1 (sehr
  niedrig, Darstellung) und Beobachtungen §16.
- **Startseite, Statusbanner (§16):** Ursache im Logcat des Testers belegt (`Skipping invisible child … Attention – a
  watchdog failed.; visible: false`, Koordinaten über der Kopfzeile): das Banner lag nach „Zurück“ oberhalb des
  sichtbaren Bereichs – `VigilSeite` merkte den Scroll-Stand über die Navigation (`rememberScrollState`), das
  Testwerkzeug hatte die Seite nach unten gewischt; Compose 1.12 meldet Kind-Knoten außerhalb des Bereichs unsichtbar.
  `StartSeite`: eigener `ScrollState` (`VigilSeite(scrollZustand = …)`), oben bei jedem `RESUMED`, neue Banner-Aussage ⇒
  nach oben. Test `FeatureTestVierStartTest` (AccessibilityNodeInfo: Laden, Neuzusammensetzung, Rückkehr, Sprachwechsel);
  Referenzbilder `start_ausfall_{hell,dunkel,200}`.
- **L-B1:** `design/komponenten/Badges.kt` `Plakettenform` – einzeilig Pille, mehrzeilig 12-dp-Ecken
  (`VigilFormen.mittel`); Referenzbilder `plakette_ausfall_200_{de,en}`, bestehende unverändert.
- **Rechte-Folge:** `Rechtenamen.namen` (nach Kennung) im Berechtigungs-Wächter (Zeile, Mitteilung),
  `Rechtenamen.einheitlich` im Wochenbericht (vor dem Zählen) und in `Kernaltform`.
- **Melder-Ausfalltext:** `Gesundheit.ausfallWiederholt(w, grund, meldetext)`; `Laufzeit.melderNachpruefen` speichert
  den Grund der Melder-Probe, die Protokollzeile bleibt „Benachrichtigungen eingeschränkt: …“.
- **Löschvermerk (E-108/M1):** `kern/protokoll/Neubeginn` (Text, Bestand, Lesen); `JsonlProtokollDatei.loeschen(vermerk)`
  mit Marker `loeschen:<v>` → `vermerk:<v>`, `offenerVermerk`/`vermerkErledigt`; `DatenProtokoll.loeschen` schreibt ihn
  als erste Zeile, `DatenStart` holt ihn nach; `Daten.beimLoeschen` nennt die Ablagen mit Daten.
  `Exportpruefung.praefix` → `Praefixbefund.AusVorkette`; Seite „Protokoll“ übersetzt Sicherheitszeilen;
  `tools/protokoll-pruefen.kts` meldet den Vermerk, Fixture `geloescht-neue-kette.zip`; `PRIVACY.md` ergänzt.
  Entscheidung: nichts in KONZEPT/PLAN verlangt Spurlosigkeit (KONZEPT §6.2 Invariante 2 regelt nur, dass Löschen eine
  direkte Handlung mit frischer PIN ist), der Bugfind M1 nannte den Vermerk als Ergänzung.
- Debug-Ausfall `km_debug_ausfall` (en). Anleitungsnotizen (Diebstahl-Sperre 17 → 25 → 17, Entprellung `konto_test`,
  r8test-Stichproben vor L-3) im Testbericht.
- Tests: `FeatureTestVierTest` (neu: -StartTest, -ProtokollTest, -BilderTest), `MelderAusfallTest`, `AppWaechterTest`,
  `WochenberichtTest`, `ExportpruefungTest`, `ProtokollDateiTest`, `AuswerterSpeicherTest`; `SeitenBilderTest`.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.4“ (Feature-Test 5).

### Befunde Emulator-Feature-Test 3 (K-1…K-3) – Version 1.1.3 – 25.10.2026 (Umsetzung in 1.1.3)

- Feature-Test 3 (1.1.2, vc 34): alle Zeilen der Tabelle „Umsetzung in 1.1.2“ bestätigt bis auf I-3c (5); Rückschritt-
  Proben R-1…R-7 grün, kein Absturz, kein ANR; Befunde K-1, K-3 (Sprache, sehr niedrig), K-2 (Funktion, niedrig),
  Beobachtungen (Wachhund-Zeile, „Mark all as read“ einmal ohne Wirkung), Anleitungen §12.
- **K-2:** `laufzeit/melder/Hindernisstand` (rein) – offene Hindernisse je Kanal (KANAL stumm/fehlt/herabgestuft,
  POSTEN gescheitert) bzw. für alle (APP_AUS, GRENZE). Endet nur durch eine gezeigte Meldung/Mitteilung/einen Bericht
  desselben Kanals (App aus, Grenze: jede gezeigte) oder eine Probe (`Melder.probe`), die es nicht mehr sieht; POSTEN
  nur durch einen gezeigten Posten. Ausfall- und Sammelmitteilungen heben nie auf; `erfolg` erst ohne offenes
  Hindernis, `fehler` nennt alle offenen („; “). `Laufzeit.melderNachpruefen` nutzt die Probe (`Ablaeufe.melderProbe`,
  `Dienste`). `Meldungsport.ausfall` liefert den `Meldeausgang`; `Ereignisse.befund` vermerkt „– Mitteilung nicht
  angezeigt: …“, wenn die Zeile den Grund nicht schon nennt (`Ereignisse.mitAusgang`). Stummer Kanal „Bericht“: kein
  Ausfall (Entscheidung). Debug `--es zwinge a,b --es kanal gefahr,warnungen` (`Meldezwang.hindernisse`/`stumm`),
  `mitteilungen_lesen` mit `offen=…`.
- **K-3:** `Meldekanal.anzeigename`/`inText`; Kern-Texte „Kanal „Warnungen“ …“; Vorlagen `km_melder_*` mit
  Anführungszeichen, Kanalnamen `km_kanal_*` (en Danger/Warnings/Report), `km_melder_eingeschraenkt` als Liste;
  `ui/gemeinsam/Kernaltform` (Kanal-ID → Name) in `Kernuebersetzung.uebersetzen`, im deutschen `uebersetzer()` und in
  `Berichttexte.altform`.
- **K-1:** `BootspurBewerter.STARTZAEHLER` („Neustart (Startzähler a → b): …“, „Grundlinie gesetzt: Startzähler n“,
  „Startzähler nicht lesbar“); `kern/waechter/Rechtenamen` (41 gefährliche Rechte) + `ui/gemeinsam/Rechtetexte`
  (`rn_*`, de/en) – Berechtigungs-Wächter (Zeile, Mitteilung), Rufumleitung-Ausfall, Seite „Apps“ (Knopf, Hinweis,
  Regelzeile mit Kennung als Zusatz); Rechte-Listen in `Kernuebersetzung` über die eigene Ressource (`RECHTELISTEN`);
  `Kernaltform` schreibt `BOOT_COUNT`, Kennungen der Rechte und `READ_PHONE_STATE?` älterer Zeilen um.
- **Beobachtungen:** Wachhund bei Kiosk aus „… bei ausgeschaltetem Kiosk – nur zur Information, nichts ausgelöst“
  (`Kioskbetrieb.NUR_INFO`, Altform umgeschrieben). Lesemarken `kern/protokoll/Lesemarke` (Laufnummer + Zeit,
  `OberflaechenSpeicher.marken`; Marken bis 1.1.2 verfallen), `MeldungenViewModel.laden` vereinigt die Marken.
- Anleitungen: Teilberichte Rufumleitung (echte SIM Slot 1, Ausfalltext), Netzauswertung (Netzprotokoll an),
  Eingriffswerkzeuge (`adb uninstall` + `adb install`, ≥ 1 min, Rechte mit Namen); Testbericht
  (Wischen nach `uiautomator dump`, „Mark all as read“ nur mit ungelesener Meldung – `$R konto_test`, J-3a-`grep`,
  „Ignored enqueue“ → fehlendes `notification_enqueue`, R-1 ≥ 1 min).
- Tests: `MelderAusfallTest` (neu, mit Eigenschaft „kein Flattern“), `HindernisstandTest` (neu), `FeatureTestDreiTest`
  (neu: K-1/K-3, Schutztest Wochenbericht mit Ausnahmeliste, Wächterseite de/en, Lesemarken), `MelderTest`,
  `MitteilungsbuchTest`, `AusfallAbloesungTest`, `MeldungsspracheTest`, `BedienungTest`, `AppWaechterTest`,
  `BootbefundTest`, `RufumleitungWaechterTest`, `RufumleitungTest`, `NachtestSechsTest`, `M4ComposeTest`; Referenzbilder
  `app_detail*` (Rechte mit Namen).
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.3“ (Feature-Test 4).

### Befunde Emulator-Feature-Test 2 (J-1…J-3, U-2) – Version 1.1.2 – 25.10.2026 (Umsetzung in 1.1.2)

- Feature-Test 2 (1.1.1, vc 33): alle Zeilen der Tabelle „Umsetzung in 1.1.1“ bestätigt (I-3c nur Schritt 1), kein
  Absturz, kein ANR; Befunde J-1 (Funktion, niedrig), J-2, J-3 (Sprache, niedrig), Umgebung U-2, Anleitungen §17.
- **J-1:** `laufzeit/melder/Mitteilungsbuch` (rein): gezeigte Nummern und Zahl je Kanal in Vigil, Abgleich mit Android
  (weggewischt/angetippt ⇒ weg, Sammelmitteilung weg ⇒ Zähler von vorn, unbekannt ⇒ übernommen), Gnadenfrist 5 s für
  die verzögerte Zustellung; `Melder` postet unter einer Sperre, Nachzug der Sammelmitteilung nach 2 s
  (`Melder.NACHZUG_MS`, gegen das Verwerfen schneller Aktualisierungen durch Android), `Mitteilungsablage` als Naht für
  Tests; Extras tragen den Platz (`MITTEILUNG_PLATZ`). Zurücksetzen: weggewischt/angetippt, „Alle gelesen“, Paketersatz,
  Geräteneustart; Prozess-Neustart übernimmt die Zahl.
- **U-2:** zurückgestellte Mitteilungen (von Android weiter gelistet) zählen nur bis zum Weichen, danach Geister
  (nicht gezählt, Nummer gemieden, `Mitteilungsbuch.frei`); `mitteilungen_lesen` zeigt „Android listet=n (davon
  zurückgestellt/entfernt=g …)“. **Entscheidung:** Gefahr je Vorfall eine neue Nummer, die ältere derselben Sache wird
  entfernt (eine Mitteilung je Sache bleibt); Warnungen und übrige je Sache (Zurückstellung gilt weiter).
- **I-3c:** `laufzeit/melder/Meldezwang` + `app/src/debug/Meldezwaenge` (Release `src/release`: immer `null`), Debug
  `mitteilungen_test … --es zwinge kanal_stumm|app_aus|grenze|aus [--es kanal gefahr]`; `Laufzeit.melderPruefen` hinter
  `lauf --es id MELDER`; der Melder wird in `app/Meldungssprache.kt` (`appMelder`) gebaut.
- **J-2:** `Berichttexte` – Entprellt-Rahmen über die Vorlage, jeder Einzeltitel für sich (`Berichttexte.titel`) in
  Ereignissen, Nur gezählt, Entprellt, Hinweisen.
- **J-3:** `kern/ereignis/Ereignisnamen` (46 Arten, = Ressource `ea_*`), `Stufe.anzeigename`,
  `KioskStrenge.anzeigename`; `Berichtsform`, Kurzzeile, `Wochenberichte.titel`, `WaechterAbhaengigkeiten.titel`,
  Neustartmarke der Reaktionen, Kiosk-Nachweis, `AutomatikAusfuehrer.text` ohne rohe Namen; Altform gespeicherter
  Berichte in beiden Sprachen umgeschrieben; `Kernuebersetzung.exakt` ergänzt.
- **WLAN nach Neustart:** `WlanBewertung` – beim Herunterfahren offene Sitzung (`vorNeustart`, letzter Stand ≤ 24 h;
  beim Herunterfahren getrennt ≤ 10 min vor dem Start) setzt sich mit der Verbindung „schon da“ desselben Netzes fort
  (`wiederbeleben`).
- Anleitungen: Teilberichte Kamera/Mikrofon (Lauscher vertrauen), WLAN (Reihenfolge der Logzeilen), Rufumleitung
  (gleiches Abo, Ruhe ohne `lauf alle`), Netzauswertung (`$A` für `netzverkehr_einspeisen`); Testbericht ebenso.
- Tests: `MitteilungsbuchTest` (neu: Stoß 60, Eigenschaft, vier Fäden, Zurücksetzen, U-2, Gefahr je Vorfall, I-3c),
  `MelderTest`, `WlanNeustartTest` (neu, mit Eigenschaft), `WlanWaechterTest`, `WochenberichtTest`, `ReaktionTest`,
  `FeatureTestZweiTest` (neu: J-2, Schutztest J-3 über alle Arten und beide Sprachen), `NachtestVier/Fuenf/SechsTest`.
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.2“ (Feature-Test 3).

### Befunde Emulator-Feature-Test 1 (I-1…I-5, B-1…B-7) – Version 1.1.1 – 25.10.2026

- Feature-Test 1 (1.1.0, vc 32): kein Absturz, kein ANR, alle sechs Funktionen am Emulator belegt; Befunde I-1
  (mittel), I-3 (mittel), I-2, I-4 (niedrig), I-5 (sehr niedrig), Beobachtungen B-1…B-7.
- **I-1:** `Wlanwache` mit Momentaufnahme (`getAllNetworks`), Bereitschaft (`Wlanrueckrufe.bereit`/`Wlanlage.bereit`)
  und Nachlauf; `WlanWaechter` wartet; `WlanBewerter` Sicherheitsnetz „schon bei der Grundlinie da“ und Ende einer
  wieder gemeldeten Sitzung gelöscht. Gleiches Muster: `Sensorwache` Kamera (`Sensorbelegung.bereit`, Erstlauf wartet).
  Geprüft und nicht betroffen: Mikrofon, Displaywache, Rufumleitungswache, Eingriffswerkzeuge, Netzauswertung,
  Sperrverlauf.
- **I-3/B-6:** `laufzeit/melder/Mitteilungsgrenze` (≤ 40, Sammelmitteilung je Kanal, Gefahr erst über 48),
  `Meldungsport.melden` → `Meldeausgang`, `Reaktionen` protokolliert „Mitteilung nicht angezeigt: …“;
  `Melder.entfernen` hinter „Gelesen“/„Alle gelesen“ (`WaechterAbhaengigkeiten.mitteilungenEntfernen`); Mitteilungen
  wegwischbar (geprüft); Debug `mitteilungen_test`, `mitteilungen_lesen`.
- **I-2:** `Sensorsperre.schliessen` zählt nach dem Ende, Zeitgeber für die Schwelle einer ungezählten Sitzung.
- **I-4:** `Netzprotokoll.rueckwaerts`; `:geraet/Netzprotokolle` übernimmt PTR nicht, `Netzverkehr` blendet und
  beschneidet gespeicherte „null“.
- **I-5:** `UebertragungsBewertung.wiederbeleben` über die Wanduhr, sonst `Zielsitzung.mindestens` („mindestens …“).
- **B-1** `app/Richtliniennachlauf.kt`; **B-2** `RufumleitungWaechter.wochenzeile`; **B-3** `Rufmerkmal.aktiv`;
  **B-5** `Reaktionen.ergebnistext`; **B-7** `Wochenberichte.sammeltitel`, Anleitungen in den Teilberichten; **B-4**
  gewollt (Anleitung).
- Tests: `WlanWaechterTest`, `SensorWaechterTest`, `UebertragungWaechterTest`, `RufumleitungWaechterTest`,
  `ReaktionTest`, `NetzverkehrTest`, `WochenberichtTest`, `MitteilungsgrenzeTest`, `MelderTest`, `RufumleitungTest`,
  `UebertragungTest`, `M4SeitenTest` (je mit Eigenschaften für I-1, I-2, I-3).
- Prüfanweisungen: `docs/GERAETETEST-EMULATOR-2026-10-25.md`, „Umsetzung in 1.1.1“.

### Funktion „Netzprotokoll-Auswertung“ (Vorschlag Nr. 2) – Version 1.1.0 – 25.10.2026

- Recherche (AOSP `android15-release`, Chromium): DNS-Ereignisse mit der UID der anfragenden App, Verbindungen nur
  TCP über `libnetd_client` (UDP/QUIC unsichtbar); DoT des Systemresolvers (`DnsTlsSocket::tcpConnect`) nie als
  Verbindung, NetworkStack nur mit DNS-Ereignissen der Private-DNS-Prüfung (ausgenommen); Stapel ≤ 1200 bzw. 90 min,
  5 min erneut lieferbar; `dpm force-network-logs` für die Shell erlaubt (10 s Drossel); Chrome als DO-Gerät ohne DoH,
  eigener UDP-Resolver; Firefox-TRR-Name über den Systemresolver; Liste der DoH-/DoT-Dienste mit Quellen.
- Kern (rein): `auswertung/Netzziele.kt` (registrierbare Domain ohne PSL, Adressen ohne `java.net`, `Dohdienst`),
  `auswertung/Sperrverlauf.kt` (Sperrverlauf ≤ 48 h, Zuordnung mit eingeklammerter Entsperr-Chronik),
  `auswertung/Netzauswertung.kt` (Regeln, Drossel 24 h je App und Erkennung mit Steigerung, TOFU, Stapelmarke,
  Vertrauen, Bilanz, Wochenzeile), `auswertung/Netzverkehr.kt` erweitert (Zähler und Etiketten im 30-Tage-Fenster),
  `waechter/NetzauswertungWaechter.kt`; Ereignisarten 43 → 46, Reaktionen mit Paket, Standard Melden.
- Daten/Leser/App: `NetzverkehrSpeicher` erweitert, `SperrverlaufSpeicher` (neu, im Löschen), `waechter/NetzappLeser`
  (Name, Installation, Signatur, System, Browser nur für Pakete des Stapels), `Sperrverlaufdienst` (Signale hinter
  `Netzdienst.leser`), Auswertung in `Netzverkehrdienst.aufnehmen`, Wächter in der Wächterliste, Wochenbericht.
- Oberfläche: Zustand (inaktiv mit Weg, Lernphase, offene Befunde 7 Tage), Detailseite (Stand, offene Befunde mit
  Vertrauen, vertraute Apps, Was tun, Grenzen), Markierungen auf der Seite Netzverkehr, Texte de/en, Referenzbilder.
- Debug: `netzverkehr_einspeisen` mit `verbindungen`, `mit_namen`, `vor_minuten`, `wiederholen`, `gesperrt`;
  `netzauswertung_lauf|_lesen|_vertrauen|_beginn`; Simulator-Fälle.
- Kein neues Recht, kein Netzwerkcode; Konsist `AuswerterRegelnTest` erweitert; `PRIVACY.md`.
- Prüfanweisungen: `docs/changelog-teile/1.1.0-netzauswertung.md` §8; offen für den Core-M6: §9.

### Funktion „WLAN-Wächter“ (Vorschlag Nr. 20) – Version 1.1.0 – 25.10.2026

- Recherche (AOSP `android15-release`): ohne Standortrecht lesbar `getCurrentSecurityType()`, Frequenz, Standard;
  geschwärzt Netzname, BSSID, `networkId` (auch für den Device Owner, auch synchron); `getConfiguredNetworks()` leer;
  `CONFIGURED_NETWORKS_CHANGE` ohne Daten und verrauscht (nicht benutzt); OWE zählt bei der Mindeststufe als offen.
- Wächter `WLAN_SICHERHEIT` (`kern/waechter/Wlan.kt`: Etiketten, `Wlaneinordnung` – Netzschlüssel = HMAC-Prüfwert –,
  `Wlanverbindung`, `Wlanlage`; `WlanBewerter.kt` rein – offen gesperrt/unbekannt WARNUNG, entsperrt HINWEIS, WEP
  WARNUNG, OWE HINWEIS, Richtlinie umgangen GEFAHR, Flattern ≤ 10 s, Drossel 24 h je Sicherheitsart bzw. Netz,
  Steigerung, mit Netzname Zwilling/Herabstufung/Vertrauen –; `Wlanmerkmale.kt`; `WlanWaechter.kt`), Wache
  `:laufzeit/anker/Wlanwache` (eigener `NetworkCallback` auf `TRANSPORT_WIFI` neben dem unveränderten
  Standardnetz-Rückruf des Ankers, nur wesentliche Änderungen, Signal `WLAN` 2 s entprellt), Leser
  `:waechter/WlanLeser` (Mindeststufe, `DISALLOW_ADD_WIFI_CONFIG`, `BOOT_COUNT`); verdrahtet in `Dienste`
  (Wächterliste mit den Soll-IDs), Auslöser `WLAN`, Dienststart, 6 h.
- Ereignisarten 41 → 43 (`WLAN_UNSICHER` WARNUNG, `WLAN_ZWILLING` GEFAHR), Reaktionen Standard Melden (Grundmenge,
  darin Richtlinie ein mit `wifi_min_security`/`add_wifi_config_locked` und WLAN aus), Konsist-Zähler 43,
  Simulator-Fälle, Debug-Befehle `wlan_test|_lesen|_vertrauen`.
- Oberfläche: Zustand, Detailseite (aktuelle Verbindung, Richtlinien, gespeicherte Netze „nicht lesbar“, vertraute
  Netze, letzte unsichere Verbindungen, Was tun mit Knopf zu den WLAN-Einstellungen, Grenzen), Texte de/en,
  Referenzbilder; Wochenbericht-Zeile.
- Kein neues Recht; offene Nutzerentscheidung Standortrecht (Teilbericht §6); `PRIVACY.md`.
- Prüfanweisungen: `docs/changelog-teile/1.1.0-wlan-waechter.md` §8; offen für den Core-M6: §9.

### Funktion „Bildschirmübertragung“ (Vorschlag Nr. 5) – Version 1.1.0 – 25.10.2026

- Wächter `BILDSCHIRM_UEBERTRAGUNG` (`kern/waechter/Uebertragung.kt`: `Displayeinordnung` – eingebaut, Art,
  Simulation, stabiler Schlüssel –, `UebertragungBewerter` rein – entsperrt HINWEIS, gesperrt WARNUNG, gesperrt und
  Bildschirm aus oder ohne sichere Ausgabe GEFAHR, N5 im Soll und wirksam für unsichere Displays milder, unter 2 s eine
  Zeile, Phasen mit Historie, Sitzungen über Neustarts, Steigerung, Zeilen-Drossel –; `UebertragungWaechter.kt`;
  Merkmale in `Uebertragungsmerkmale.kt`), Wache `:laufzeit/anker/Displaywache` (`DisplayListener`,
  `addScreenRecordingCallback`, `MediaRouter`/`overlay_display_devices` zur Einordnung, Sperrphase als Signalleser,
  entfernte Ziele mit Dauer, Signal `UEBERTRAGUNG` 2 s entprellt, `vormerken`), Leser `:waechter/UebertragungLeser`
  (`isDeviceLocked`, `isInteractive`, `getScreenCaptureDisabled(null)`, `BOOT_COUNT`); verdrahtet in `Dienste`
  (Wächterliste mit N5 im Soll, `verteiler.anmelden(uebertragung)`), Auslöser `UEBERTRAGUNG`, Entsperren,
  Dienststart, 6 h.
- Ereignisarten 40 → 41, Reaktionen Standard Melden (nur Grundmenge, darin Richtlinie ein mit N5), Konsist-Zähler 41,
  Simulator-Fall, Debug-Befehle `anzeige_test|_lesen|_vertrauen`.
- Oberfläche: Zustand, Detailseite (aktive Displays und Übertragungen mit Lage, vertraute Displays, letzte Ereignisse,
  Vertrauen mit PIN, Was tun mit zwei Einstellungs-Knöpfen, Grenzen), Texte de/en, Referenzbilder; Wochenbericht-Zeile.
- Neues Recht `DETECT_SCREEN_RECORDING` (normal, `laufzeit`-Manifest); Test-APK-Bautyp `anzeige` (`:testapk`, im Gate
  gebaut); `PRIVACY.md`.
- Prüfanweisungen: `docs/changelog-teile/1.1.0-bildschirmuebertragung.md` §6; offen für den Core-M6: §7.

### Funktion „Kamera/Mikrofon bei Sperre“ (Vorschlag Nr. 14) – Version 1.1.0 – 25.10.2026

- Wächter `SENSOR_BEI_SPERRE` (`kern/waechter/Sensorsperre.kt`: `SensorBewerter` rein – Kamera ≥ 3 s bei Sperre und
  Bildschirm aus GEFAHR, Mikrofon ≥ 15 s WARNUNG, > 2 min GEFAHR, Bildschirm an HINWEIS, stumm eine Stufe milder,
  Anruf-Ausnahme nur Mikrofon; `SensorWaechter`; Merkmale `Sperrphase`/`Sitzungseintrag` in `Sensormerkmale.kt`),
  Wache `:laufzeit/anker/Sensorwache` (Rückrufe, Sperrphase als Signalleser vor den Wächtern, Signal `SENSOR`,
  `vormerken` als einmaliger Zeitgeber der nächsten Schwelle), Leser `:waechter/SensorLeser` (`isDeviceLocked`,
  `isInteractive`, `isInCall`, `no_unmute_microphone`/`isMicrophoneMute`, `BOOT_COUNT`); verdrahtet in `Dienste`
  (Wächterliste, `verteiler.anmelden(sensoren)`), Auslöser `SENSOR`, Bildschirm aus/an, Entsperren, Audio-Modus,
  Dienststart, 6 h.
- Ereignisarten 38 → 40, Reaktionen Standard Melden (nur Grundmenge), Konsist-Zähler 40, Simulator-Fälle,
  Debug-Befehle `sensor_sperre_test|_lesen`.
- Oberfläche: Zustand (gemeldete Sitzung in 30 Tagen ⇒ Warnung), Detailseite (letzte Sitzungen bei Sperre, Was tun
  mit „Datenschutz öffnen“, Grenzen), Texte de/en, Referenzbilder; Wochenbericht-Zeile (`Berichtdienst`).
- Test-APK-Bautyp `lauscher` (`:testapk`, Vordergrunddienst, Daten sofort verworfen), im Gate gebaut; kein neues Recht;
  `PRIVACY.md`.
- Prüfanweisungen: `docs/changelog-teile/1.1.0-kamera-mikrofon-sperre.md` §6; offen für den Core-M6: §7.

### Funktion „Eingriffswerkzeuge erkennen“ (Vorschlag Nr. 15) – Version 1.1.0 – 25.10.2026

- Wächter `EINGRIFFSWERKZEUGE` (`kern/waechter/Eingriffswerkzeuge.kt`: feste `Werkzeugliste`, reine
  `Eingriffserkennung`, `EingriffBewerter`, `EingriffWaechter` mit TOFU, Inventur über Läufe, 5-s-Budget, Vertrauen mit
  Signaturbindung), Prüfer `:waechter/ApkEingriffspruefer` (Metadaten-Schlüssel, Zip-Zentralverzeichnis von Basis- und
  Split-APKs) und `SystembauLeser`, verdrahtet in `Dienste.eingriffswaechter()` (Fortsetzung nach 60 s); Auslöser im
  `Waechterbereich` (Paket neu/ersetzt vor dem Tracker-Scan, entfernt), Dienststart, 6 h.
- Ereignisarten 36 → 38, Reaktionen Standard Melden (Werkzeug: volle Menge mit Paket, Anzeichen: Grundmenge),
  Konsist-Zähler 38, Simulator-Fälle, Debug-Befehle `eingriff_test|_pruefen|_lesen|_vertrauen`.
- Oberfläche: Zustand (GEFAHR/WARNUNG/HINWEIS/OK), Detailseite (offene Befunde mit Vertrauen per PIN, vertraute
  Werkzeuge, Prüfstand, Was tun, Grenzen), Texte de/en, Referenzbilder; Wochenbericht-Zeile (`Berichtdienst`).
- Test-APK-Bautyp `eingriff` (`:testapk`, Attrappen ohne Code), im Gate gebaut; kein neues Recht; `PRIVACY.md`.
- Prüfanweisungen: `docs/changelog-teile/1.1.0-eingriffswerkzeuge.md` §6; offen für den Core-M6: §7.

### Funktion „Rufumleitung“ (Vorschlag Nr. 3) – Version 1.1.0 – 25.10.2026

- Wächter `RUFUMLEITUNG` (`kern/waechter/Rufumleitung.kt`: TOFU-Grundlinie je SIM-Abo, an ⇒ WARNUNG, gesperrt oder
  neue SIM ⇒ GEFAHR, aus nach 5 min Ruhe ⇒ HINWEIS; nur bei bereiter SIM), Leser `:waechter/RufumleitungLeser`,
  Wache `:laufzeit/anker/Rufumleitungswache` (Rückruf je Subscription, Abo-Beobachter, Signal `RUFUMLEITUNG` 5 s
  entprellt), verdrahtet in `Dienste` (Betriebsstart-Schritt „Telefonie-Recht (Rufumleitung)“, Nachprüfung).
- Ereignisarten 34 → 36, Reaktionen Standard Melden (an: volle Menge ohne Paket, aus: Grundmenge), Konsist-Zähler 36,
  Simulator-Fälle, Debug-Befehle `rufumleitung_test|_signal|_lesen`.
- Oberfläche: Zustand, Detailseite (Abos, Prüfen und löschen, Grenzen), Texte de/en, Referenzbilder.
- `READ_PHONE_STATE` selbst gewährt (`Selbstgewaehrung.telefonie`); Anruf-Erkennung `isInManagedCall`; `PRIVACY.md`.
- Prüfanweisungen: `docs/changelog-teile/1.1.0-rufumleitung.md` §6; offen für den Core-M6: §7.

### Restbefunde Emulator-Nachtest 6 (H-1…H-3) – Version 1.1.0 – 25.10.2026

- Nachtest 6 (1.0.9): G-1…G-3 am Emulator bestätigt, kein Absturz, keine Rückschritte; neu H-1, H-2 (niedrig), H-3
  (sehr niedrig), nur Sprache/Wortlaut.
- **H-1:** feste Nutzlast-Werte (`richtung`, `frist`, `schritt`) und Befunde der Kettenprüfung als Vorlagen;
  Meldungsdetail über `Detailfelder.zeilen`; en „Detail: Package: …“ in Mitteilungen.
- **H-2:** Vorlagen für jede Zeile der Automaten (SIM, Offline, Netzweg, Neustarts) samt Gründen, für den
  `AutomatikAusfuehrer`, die Ablehnungsgründe des Änderungspfads und Kachel/Kiosk/Nutzer in `:app`; vorn in
  `KERNMUSTER`.
- **H-3:** `Besitzer.wirkung` (`:kern`, nur Berichtstext), Altform gespeicherter Berichte in der Seite umgeschrieben.
- Schutz: `NachtestSechsTest` (getriebene Automaten, Quelltext-Abgleich, jeder Nutzlast-Wert), `Erzeugerproben`
  erweitert; Prüfanweisungen im Bericht, Abschnitt „Umsetzung in 1.1.0“.

### Befunde Emulator-Nachtest 5 24.10.2026 (G-1…G-3) – Version 1.0.9 – 24.10.2026

- Nachtest 5 (1.0.8): F-1…F-3 am Emulator bestätigt, kein Absturz, keine Rückschritte; neu G-1 (niedrig), G-2 und G-3
  (sehr niedrig).
- Details, Begründungen und Tests: `CHANGELOG.md` „1.0.9“; Prüfanweisungen für den Nachtest 6:
  `GERAETETEST-EMULATOR-2026-10-24.md`, Abschnitt „Umsetzung in 1.0.9“.
- **G-1:** `Kernuebersetzung.erlaubt`/`listeGeschlossen` – „; “ ist Listentrenner wie „ · “; Tiefe 6.
- **G-2:** `Berichttexte.zeile` – Hinweiszeile mit bekannter Quelle (`Kernuebersetzung.bekannt`) je Teil, im Abschnitt
  „Wächter“ keine Zählzeile; „{} eingehängt“ hinter die Titel; Datenträger-Vorlagen `km_dt_*`.
- **G-3:** `w_tk_bilanz` ohne Verb („Known trackers in … of …“ / „Bekannte Tracker in … von …“).
- **Klasse:** 23 Vorlagen für freie Erzeuger-Texte (Uhr, Dauer, Offline, SIM, abgesicherter Modus, „Google
  Werbe-ID“), Tracker-Liste je Eintrag (`Meldetextlokal.trackerliste`). Schutz: `NachtestFuenfTest`
  (`Erzeugerproben` in Benachrichtigung, Meldungsdetail und jeder Wochenbericht-Zeile; Kongruenz aller Ressourcen).
- `:kern` unverändert; deutsche Anzeige weiter wörtlich der Kern-Text („1 Fehlversuche“ bewusst nicht korrigiert).

### Befunde Emulator-Nachtest 4 24.10.2026 (F-1…F-3) – Version 1.0.8 – 24.10.2026

- Nachtest 4 (1.0.7): E-1, E-2 am Emulator bestätigt, kein Absturz; neu F-1 (niedrig), F-2 (niedrig, Rückschritt),
  F-3 (sehr niedrig).
- Details, Begründungen und Tests: `CHANGELOG.md` „1.0.8“; Prüfanweisungen für den Nachtest 5:
  `GERAETETEST-EMULATOR-2026-10-24.md`, Abschnitt „Umsetzung in 1.0.8“.
- **F-1:** 27 Ressourcen → `<plurals>`, drei Rahmen mit 5 Plural-Teilen, `Waechterzustand.gezaehlt`, `mehrzahlMenge`;
  Meldetexte mit Zähler-Text über `…_1`; `KERNEINZAHL` ohne Lücke. Schutz: `NachtestVierEinzahlTest`.
- **F-2:** `Kernuebersetzung.geschlossen` – ein Wert darf „ · “ enthalten, wenn er als Ganzes eine Trenner-Vorlage ist.
  Schutz: `NachtestVierTrennerTest` (jede Vorlage × Trenner-Vorlage, jede Wochenbericht-Zeile aus `Berichtsformen`).
- **F-3:** `Benachrichtigungstexte.detail` ohne Etikett für `detail`. Schutz: `NachtestVierDetailTest`.

### Befunde Emulator-Nachtest 3 24.10.2026 (E-1, E-2) – Version 1.0.7 – 24.10.2026

- Nachtest 3 (1.0.6): D-1…D-3 am Emulator bestätigt, kein Absturz; neu E-1 (niedrig), E-2 (sehr niedrig).
- Details, Begründungen und Tests: `CHANGELOG.md` „1.0.7“; Prüfanweisungen für den Nachtest 4:
  `GERAETETEST-EMULATOR-2026-10-24.md`, Abschnitt „Umsetzung in 1.0.7“.
- **E-1:** `kern/waechter/Appdetail` (Klartext, Altform lesbar), `Meldetexte.einzelheiten`/`anzeigeNutzlast` (Paket
  einmal), `Kernuebersetzung` trennt an „ · “ und übersetzt Listen; Installer-Herkunft/Tracker ohne Paket im Detail.
- **E-2:** `KERNEINZAHL` (33 Vorlagen mit Einzahl), `values-en` einheitlich „watchdog“/„suspicious“.

### Befunde Emulator-Nachtest 2 24.10.2026 (D-1…D-3) – Version 1.0.6 – 24.10.2026

- Nachtest 2 (1.0.5): C-1…C-5 und Hinweise a/b am Emulator bestätigt, kein Absturz; neu D-1…D-3 (niedrig).
- Details, Begründungen und Tests: `CHANGELOG.md` „1.0.6“; Prüfanweisungen für den Nachtest 3:
  `GERAETETEST-EMULATOR-2026-10-24.md`, Abschnitt „Umsetzung in 1.0.6“.
- **D-1:** `Melder` übersetzt über `Benachrichtigungssprache` (`:app/Meldungssprache` → `ui/waechter/
  Benachrichtigungstexte`) im `Sprachkontext` (App-Sprache), Kanäle nach Sprachwechsel neu benannt.
- **D-2/D-3:** Tag nur noch beschriftet im aufgeklappten Detail; `keystoreStufeText` über `Schluesselstufe`.

### Befunde Emulator-Nachtest 24.10.2026 (C-1…C-5 und Hinweise) – Version 1.0.5 – 24.10.2026

- Nachtest 1.0.4: B-1…B-10 und die Hinweise aus Runde 2 am Emulator bestätigt, kein Absturz; neu C-1…C-5 (niedrig).
- Details, Begründungen und Tests: `CHANGELOG.md` „1.0.5“; Prüfanweisungen für den Nachtest:
  `GERAETETEST-EMULATOR-2026-10-24.md`, Abschnitt „Umsetzung in 1.0.5“.
- **C-1:** `Autozeitwache` mit einem Nachlauf je Pause (`nachholen`, auf dem Strang) – keine Schleife, kein Dauerfeuer.
- **C-2…C-5:** `Grundlinientexte.unterzeile`, `Lokaltext.oder` über `kernText`, `Detailfelder` (Meldungsdetail),
  `InfoSeite.buildtypText`; `KernuebersetzungKlassenTest`/`NachtestSeitenEnglischTest` lesen die Erzeuger-Quelltexte
  bzw. prüfen jeden Text der Seiten.
- **Bewusst nicht geändert (Hinweis a):** `adb reboot` umgeht das Herunterfahren des Frameworks (kein
  `ACTION_SHUTDOWN`) und bleibt „unerwarteter Neustart“ (HINWEIS, #37); geordnet über `svc power reboot`.
- **Hinweis b:** `BuildConfig.COMMIT` = „<HEAD>+baum:<Baum>“, wenn der Arbeitsbaum dem Index entspricht (Pflichtlauf im
  pre-commit-Hook); Prüfung nach dem Commit `git log -1 --format=%t`. Gate unverändert.

### Befunde Emulatortest 23.10.2026 (B-1…B-10 und Hinweise) – Version 1.0.4 – 24.10.2026

- Details, Begründungen und Tests: `CHANGELOG.md` „1.0.4“; Prüfanweisungen für den Nachtest:
  `GERAETETEST-EMULATOR-2026-10-23.md`, Abschnitt „Umsetzung in 1.0.4“.
- **Bewusst nicht geändert:** Teilabbruch des Änderungspfads nach dem ersten Fehler (Konzept §4.4, Aenderungen.kt
  Schritt 8); keine `auto_time`-Sperre über `setAutoTimeRequired(true)` (wäre `config_date_time`); Protokoll-Seite und
  übrige Kern-Texte ohne Vorlage bleiben deutsch (ENTSCHEIDUNGEN Nr. 22/23, Restliste im CHANGELOG).
- **Neu am Core-M6 zu prüfen:** Autozeitwache (Schalter „Uhrzeit automatisch einstellen“ abschalten ⇒ sofort wieder an,
  `SOLL_ABWEICHUNG`), `config_date_time` bleibt nach „auto_time aus“ gesetzt.

### F2 Smart Lock / Trust Agents sperren – Unveröffentlicht

- **Katalog:** `trust_agents_disabled` (FESTUNG, KEYGUARD_BIT, Risiko KOMFORTVERLUST, keine Prüfregel); Katalog jetzt
  54 IDs (Kern 27: Alltag 16, Festung +9, Einzelschalter 2; Zusatz 7; Experte 20), 5 Keyguard-Bits.

### Anzeige auf dem Sperrbildschirm (Offen 22) + DNS-Wächter-Boot-Zähler – Version 0.9.7 – 13.10.2026

- **Funktion:** Einstellungen › „Anzeige auf dem Sperrbildschirm“ (`ui.einstellungen.AnzeigeSeite`, Route `Anzeige`):
  Organisationsname (`setOrganizationName`, höchstens 60 Zeichen, einzeilig) und eigener Sperrbildschirm-Text
  (`setDeviceOwnerLockScreenInfo`, höchstens 200 Zeichen, 3 Zeilen). Leer = Systemstandard (`null`). Der Systemsatz
  „Dieses Gerät wird von … verwaltet“ ist system-gerendert, nur der Name darin ist änderbar – die Seite sagt das.
- **Katalog:** `organization_name`, `lockscreen_info` (EXPERTE, Standard aus, DPM_METHODE, Risiko EMPFOHLEN; Experte
  jetzt 20 = E-10-Grenze, Katalog 53 IDs, 22 DPM-Methoden). Die eingefrorenen Warden-Vektoren sind unberührt.
- **Soll-Wert** in `:daten` (`Einstellwerte.organisationsname/sperrbildschirmText`, `WerteSpeicher`; Altdatei ohne
  Felder = leer; ungültige Werte werden nie geschrieben, manipulierte Datei ⇒ fail-closed). Prüfung `Anzeigetexte`
  (`:kern`): nur druckbare Zeichen, keine Steuer-/Formatzeichen, Zählung in Unicode-Zeichen.
- **Ist-Regel:** „Wunsch im Merker **und** Gerät hat genau den Soll-Wert“ (Muster `auto_time` API 35); leer ≙ `null`.
  Boot/6 h/App-Update stellen Abweichungen wieder her (Test `MassnahmenTest`).
- **Nachweisregel:** wie `private_dns_enforced` – jede Wertänderung inkl. Zurücksetzen verlangt frische PIN
  (`werteMitPin` → `Auftrag.Einzeln(id, true)` über den einen Pfad); Ausschalten der ID = Lockerung mit Nachweis.
- **Datenschutz:** Klartext nur in `zustand/werte.json`; Protokoll/Log/`toString`: „Länge n ‹Prüfwert›“. `PRIVACY.md`
  ergänzt, Seite warnt „auf dem gesperrten Gerät sichtbar – keine Geheimnisse“.
- **DNS:** `Dnswaechter` in `Dienste.kt` mit `bootZaehler = zugriff::bootZaehler` verdrahtet.
- **Debug:** `${X} anzeige_setzen` / `${X} anzeige_lesen` (nur `app/src/debug`).
- **Version 0.9.7 (vc 20)**, Update-Probe vc 21. Screenshots `anzeige_hell/dunkel.png` neu, bestehende unverändert.
- **Unverifiziert (kein Gerät/Emulator genutzt):** das genaue Android-Verhalten (Rücklesewert, Anzeige auf dem
  Sperrbildschirm, Reaktion bei OEM-Abweichungen, `null` vs. leerer String) – siehe „Nächste Schritte“.

### API-35-Fix `auto_time` + NTP pausiert + Organisationsname-Recherche – Version 0.9.6 – 11.10.2026

- **Fix (Offen 21 alt, Befund mittel):** `ZeitSchalter.schalten` (API 35) war beim Abschalten eine
  No-Op (`if (!an) return`) – `setAutoTimeEnabled(admin, true)` sperrte den Schalter „Automatische
  Einstellung“ dauerhaft. Jetzt `if (an) dpm.setAutoTimeEnabled(admin, true) else
  dpm.setAutoTimeRequired(admin, false)` (Sperre aufheben, automatische Zeit bleibt an; KDoc
  dokumentiert Bug + Begründung). API 36+ unverändert (`AUTO_TIME_NOT_CONTROLLED_BY_POLICY`).
- **Version 0.9.6 (vc 19).** Gate grün: `tools/pruefen.sh` (modulgraph, spotless, alle Unit-Tests,
  lint, detekt, assembleDebug, assembleUpdateProbe vc 20, assembleR8test, pruefeR8test) –
  `pruefen-api35fix.log`.
- **Core-M6-Live-Test grün** (vc 19; `GERAETETEST-VIGIL-AUTOTIME-API35-2026-10-11.md`): vc 19
  installiert (DO erhalten, Boot-Abgleich nach App-Update 9 Schritte 0 gescheitert, Protokoll
  intakt); Fix-Zyklus an/aus AUSGEFUEHRT; **Schalter „Automatische Einstellung“ entsperrt**
  (`enabled=true`, schaltet sichtbar um – mit vc 18 war er gesperrt); Force-Test: `settings put
  global auto_time 0` hält (keine Rest-Policy); Soll-Abgleich 16 IDs grün; PIN [Test-PIN] bestätigt (kein
  Fehlversuch); `screen_off_timeout` wieder 30000.
- **Emulator-Live-Test grün** (vc 19, `emulator-5556`): install über vc 18, DO erhalten; Zyklus an
  (`ist=true`) / aus (`ist=false`) AUSGEFUEHRT; `ruecklesen auto_time` loggt (`ist=true imSoll=true`);
  UI: `Set time automatically` `enabled=true`, Tap schreibt `auto_time` 1→0→1 (stock AOSP – Gegensatz
  zum M6-ROM-Quirk, Befund B1); Endzustand `auto_time=1`, Abgleich 14 IDs grün, 0 ANR, 0 Absturz.
- **NTP auskommentiert (Nutzer):** Offen 21 pausiert bis Android 16 auf dem Core-M6; verifiziert:
  **kein NTP-Code im Repo**, keine Aufrufstelle (grep-Beleg in Offen 21); M6 `ntp_server` leer.
- **Recherche Organisationsname (Offen 22):** `setOrganizationName` (seit API 24, DO) änderbar +
  systemseitig persistent; Umsetzung in 0.9.7 (siehe oben).
- Version jetzt 0.9.6 (vc 19).

### Tiefer Bugfind (Bericht `BERICHT-BUGFIND-2026-10-10.md`: H1, M1–M7, N1–N24) – Version 0.9.5 – 11.10.2026

- **Alle 32 Befunde umgesetzt** (Nutzer-Go „alle punkte umsetzen danach emulator und core m6 tests,
  danach r8 test“): **H1** Notfall-Sperre nicht mehr über den Wiederherstellungscode-Pfad umgehbar;
  **M1** Protokoll-Löschen braucht eine frische PIN im selben Vorgang (`Nachweisfluss.mitPin` →
  `protokollLoeschenMitPin`, nicht mehr selbstverwischend ohne Nachweis; seit 1.1.4 zusätzlich der
  „hilfsweise“ Lösch-Vermerk als erste Zeile der neuen Kette, Feature-Test 4); **M2** Melder meldet einen
  stummgeschalteten GEFAHR-Kanal als Fehler; **M3** Dnswaechter persistiert den Vor-Zustand (kein
  Privacy-Downgrade nach Prozesstod); **M4** Protokoll-Archivierung/Löschung crash-atomar
  (`.uebergang`-Marker, Heilung beim Start); **M5** Regelkürzung löscht den Manipulationsbeweis
  nicht mehr (Kürzung wird bei Kettenbruch verweigert); **M6** PinBremse setzt abgelaufene Sperren
  nach Neustart nicht in voller Länge neu; **M7** Wiederherstellungscodes verraten die Zahl der
  übrigen Codes nicht mehr (Blindberechnung entfernt). **N1** `selbstupdateOffen` fail-closed
  (`null` statt `false`); **N2** Update-Dedup vergleicht `wandMs` mit; **N3** DNS-Loop-Guard über
  `laufMs`/Boot statt `wandMs`; **N4** Boot-Fallback fail-closed; **N5** offen-Menge beim Soll-Save
  erhalten; **N6** adb-Einmal-Schlüssel nur mit echten Boot-Werten filtern; **N7** Notification-IDs
  sequentiell (keine `String.hashCode()`-Kollision); **N8** Kiosk-Marke bei Schreibfehler
  zurücknehmen; **N9** Fremddienst-Fallback prüft alle drei Dienste (nicht nur Bedienungshilfe);
  **N10** `Verweigert` zählt nicht als Wächter-Ausfall; **N11** Neustart-`versuche` boot-übergreifend
  persistiert; **N12** Boot-Fallback startet WorkManager nicht auf dem Hauptfaden; **N13** UI-Hinweis
  bei frp-gated AUS im Soll; **N14** `gemeldetSetzen` überall mit `runCatching`; **N15**
  Kiosk-Schreibfehler werden geloggt; **N16** Doku-Drift „Leer = Debug-Build“ korrigiert; **N17**
  Update-Erfolgszweig an Versions-Mismatch gekoppelt; **N18** `kopf()` unterscheidet `null` von
  leer (kein dauerhafter Bruch; Fehler `ProtokollKopfFehlt`); **N19** Netzprotokoll mit
  Zukunfts-Obergrenze; **N20** nur eine echte Schreibbestätigung zählt als „gelandet“ (E-29-Retry
  entfällt nicht mehr einmalig); **N21** Bruch-Marke erst nach erfolgreicher Zustellung persistiert;
  **N22** `pruefen()` liest Zeilen + Kopf in einem Lock; **N23** dir-fsync + `@Synchronized` für
  Netz- und Sicherheitsprotokoll-Speicher; **N24** `notfallAktiv()` bei unlesbarem BOOT_COUNT
  fail-closed.
- **Regressionstests:** je Befund mindestens ein Unit-Test (kern/daten/geraet/laufzeit/ui), inkl.
  neuer Datei `laufzeit/.../AutomatikAusfuehrerTest.kt` und erweiterter `MelderTest`,
  `ProtokollDateiTest`, `NotfallPinTest`, `PinBremseTest`, `ProtokollTest`, `ReaktionTest` u. a.;
  gefrorene Warden-Vektoren (`WardenVektoren.kt`) und Arbitraries (`VigilArbs.kt`) an die neue
  `selbstupdateOffen`-Domain (`null`) angepasst.
- **Gate grün:** `tools/pruefen.sh` (modulgraph, spotless, alle `testDebugUnitTest`, lint, detekt,
  assembleDebug, assembleUpdateProbe, assembleR8test, pruefeR8test) – letzter Lauf vollständig grün;
  r8test-APK sauber (debuggable=false, 4354 Klassen im Dex, keine Debug-/Simulator-Klasse von Vigil,
  Mapping 5139 Klassen geprüft).
- **Emulator-Live-Test grün** (vc 18; `GERAETETEST-VIGIL-BUGFIND-2026-10-11.md`): M5 Kürzung
  verweigert live (Kettenbruch erkannt, Datei unverändert), N18 `ProtokollKopfFehlt` live (nichts
  angehängt), M4 Heilung eines `.uebergang`-Markers live (Archiv + neue Kette), N7 zwei GEFAHR-Alarme
  → genau eine Notification live, M6 FEHLVERSUCHE_SCHWELLE → NEUSTART_BFU (echter Reboot beobachtet,
  Gerät erholt, DO intakt), H1 Notfall-PIN (6-stellig gesetzt/entfernt, 4-stellig → Mangel),
  Soll-Abgleich 14 IDs bestätigt, Seclog-Alarm positiv (LOGGING_STOPPED → GEFAHR), 0 ANR, 0 Absturz.
- **Core-M6-Live-Test grün** (vc 18; gleiches Dokument): **E-45-Live-Nachweis erbracht** – Ausweg-
  Migration live vollzogen (Bestätigungswort + PIN), `vigil_protokoll_sig` stufe=**TEE**,
  `attestierung=ATTESTIERT`, AUSWEGE-Mangel behoben; signierter Export `INTAKT` mit
  `signatur=GUELTIG`, alte HMAC-Kette (72 Zeilen) archiviert und verkettet intakt; E-29 fail-closed
  vor der Migration live beobachtet („Protokoll nicht schreibbar“); Richtlinien-Zyklus
  (`camera_dpm` an/aus) live, Protokoll anhängen/kürzen live, N7/H1/Seclog live, Soll 16 IDs
  bestätigt, 0 ANR, 0 Absturz.
- Version jetzt 0.9.5 (vc 18).

### M8 Durchlauf 6 (Emulator-Live-Test: alle „Nie am Emulator setzen“-Richtlinien; Konsistenz-Fix `NIE_AM_EMULATOR`) – Version 0.9.4 – 11.10.2026

- **Alle 10 „Nie am Emulator setzen“-Richtlinien live am Emulator getestet** (Nutzer-Go „core m6 verbunden,
  teste alle richtlinien, die die adb und verbindung abbrechen – test am emulator“; Core-M6 dabei **nicht**
  berührt): jede ID einmal an- und ausgeschaltet über `AenderungDebugReceiver setzen … ziel true/false
  bestaetigen true`, mit Geräte-Prüfung (dumpsys/EnforcingAdmin-Probe, Gegenproben), adb-Check, Soll-Grep
  und App-Gesundheit. **Ergebnis: 10/10 grün, keine Code-Fehler** – die Loop „Fehler beheben“ war nicht
  nötig. Details und Kurzbelege: `GERAETETEST-VIGIL-M8-D6-2026-10-11.md`.
- **Live-Befunde (keine Code-Änderung nötig):** `debugging` ist am Emulator tatsächlich zerstörend (adb
  nach dem Setzen sofort `device offline`, adbd vom System beendet) – Erholung **ohne** guestseitigen adbd
  über die Emulator-Console (`telnet localhost:5556` → `avd snapshot load vigil-test-matrix`, Snapshot vor
  dem Test angelegt) belegt; `self_protection` tötet den App-Prozess **nicht** (PID stabil,
  `setUserControlDisabledPackages` sperrt nur die Nutzer-Kontrolle; `pm disable`/`pm uninstall` abgewiesen);
  `usb_data_signaling` trennt am Emulator **kein** adb (Emulator-adb läuft nicht über die guestseitige
  USB-Datensignalisierung; auf echter Hardware schon – bleibt Produktiv-only); `wifi_state` reißt die
  bestehende WLAN-Verbindung nicht ab (bleibt CONNECTED/VALIDATED, Ping ok – sperrt nur Änderungen);
  `apps_control` ist per adb-Shell nicht gegenprüfbar (`pm clear`/`pm disable` scheitern mit
  Shell-Permission unabhängig von der Restriction). L1-Gate (`L1_ADB_BESTAETIGEN`) und PIN-Frische greifen
  bei den verbindungsbrechenden Karten wie verdrahtet.
- **Konsistenz-Fix:** `NIE_AM_EMULATOR` (`AenderungDebugReceiver`) enthielt noch `private_dns_enforced`,
  obwohl diese ID seit E-111 „Erlaubt“ ist – der `stufe`-Befehl hätte sie fälschlich in die `aus`-Liste
  aufgenommen. Aus der Liste entfernt (KDoc aktualisiert). Betrifft nur den Debug-Befehl `stufe`.
- **Tests:** `tools/pruefen.sh` nach der Änderung grün (spotlessCheck, testDebugUnitTest, lintDebug,
  detekt, assembleDebug, assembleUpdateProbe, assembleR8test, pruefeR8test). Keine neuen Unit-Tests –
  die Debug-Receiver sind nicht unit-getestet; die Änderung ist eine Konstanten-Liste.

### M8 Durchlauf 4 (E-45: Signaturen statt HMAC) – Version 0.9.3 – 10.10.2026

- **E-45 umgesetzt (Nutzer-Go erteilt):** Der Protokollschlüssel ist ein ECDSA-P-256-Schlüsselpaar
  `vigil_protokoll_sig` (Keystore, SIGN|VERIFY, ohne Nutzer-Authentifizierung, mit
  Attestierungs-Challenge wie V-02). **Port:** `ProtokollSchluessel` = `signieren` +
  `verifizieren` (verify-basiert, nie byte-verglichen – ECDSA ist nicht deterministisch).
  `Kettenzeile` trägt `sig`; das alte `mac`-Feld bleibt nur lesbar für archivierte Ketten,
  `Kette.hash` deckt `sig ?: mac` ab, Rumpf-Format `vigil-protokoll/1` bleibt (Verkettung der
  Alt-Ketten prüfbar). Eine Alt-Zeile (HMAC) ist mit dem Signaturschlüssel „nicht prüfbar“,
  kein Bruch.
- **Migration wie bei E-38 (Nutzer-getriggert):** Nach dem Update rechnet der Signaturschlüssel
  nicht (HMAC-Kette voll) ⇒ Ausweg-Bewerter „Protokollschlüssel fehlt oder ist veraltet
  (E-38/E-45)“, Seite Export bietet den Ausweg (Bestätigungswort + frische PIN). Der Ausweg
  löscht `vigil_protokoll_mac` **und** `vigil_protokoll_sig`, archiviert die alte Kette
  unprüfbar, die neue beginnt mit dem verketteten Vermerk (Text unverändert). **Am Emulator
  live belegt** (GERAETETEST-VIGIL-R8TEST-093-2026-10-11, r8test, echte HMAC-Kette mit 28
  Zeilen aus dem Snapshot): Migration per UI (Wort `AUSSPERREN` + PIN), neue Kette trägt
  `sig` (24/24 Zeilen, 0 `mac`), HMAC-Schlüssel gelöscht, Export ECDSA-signiert
  (`signatur.json` mit `signatur`, Verfahren `ECDSA-P256-SHA256`), „Export prüfen“ **INTAKT**
  (Signatur gültig via öffentlichem Schlüssel, Archiv-Kette verkettet intakt 28/28),
  Legacy-Export (unsigniert) ⇒ „nicht prüfbar“ (fail-closed). Der EC-Schlüssel ist dort
  SOFTWARE ⇒ „nicht attestierbar“, der E-45-Mangel bleibt (fail-closed, erwartet). Am Core-M6
  attestiert das neue Paar gegen die Google-Wurzel ⇒ E-45-Mangel nach der Migration behoben
  (**Live-Nachweis steht aus**: Gerät am 11.10. nicht angeschlossen – kein USB, kein adb
  über WLAN).
- **Befund Emulator (E-29 fail-closed, kein Deadlock):** Hat ein Gerät eine HMAC-Kette und ist
  die Einführung noch offen, verweigert Einführungsschritt 4 (Stufe) mit „Protokoll nicht
  schreibbar“, bis der Ausweg die Migration läuft. Nach einem Prozess-Neustart landet die App
  auf der Startseite („Zu der Seite Export“ erreichbar, Ausweg möglich); ohne Neustart ist die
  Einführung nicht überspringbar und der Ausweg nicht erreichbar.
- **Export-Signatur-Schema:** `signatur.json` = `signatur` (ECDSA) + Verfahren
  `ECDSA-P256-SHA256` + Schlüssel `vigil_protokoll_sig`; ZIP-Format bleibt `vigil-export/1`.
  Alte HMAC-Exporte ⇒ „Signatur passt nicht (alter Schlüssel)“, alte unsignierte ⇒ „nicht
  prüfbar“. `Exportbefund.mitMac` → `mitSignatur`; String `ex_ohne_mac` → `ex_ohne_signatur`.
- **Tests:** `FakeProtokollSchluessel` mit echtem EC-Paar; neu: „Signatur ist verify-basiert“,
  „Legacy-Zeilen bleiben lesbar und verkettet prüfbar“ (`ProtokollTest`), „alter HMAC-Export vor
  E-45“ (`ExportpruefungTest`), „E-45 Migration“ (`SchluesselauswegTest`: HMAC-Kette archiviert,
  HMAC-Schlüssel gelöscht, neue Kette signiert). `tools/pruefen.sh` grün.
- Update-Probe jetzt 0.9.3-probe (vc 17).

### M8 Durchlauf 5 (E-111: Prüfmechanismus für wertabhängige Richtlinien – Privates DNS) – Version 0.9.4 – 10.10.2026

- **E-111 umgesetzt (Nutzer-Go „setze um + Emulator test“):** Wertabhängige Richtlinien bekamen einen
  **Prüfmechanismus**, zuerst für `private_dns_enforced` (E-43 Wert `dnsHost`): Strenges Private DNS sperrt ein
  Gerät aus dem Netz, wenn der Anbieter das Netz nicht validieren lässt – die DPM-API prüft den Anbieter beim
  Setzen selbst (`setGlobalPrivateDnsModeSpecifiedHost` macht einen **TLS-Handshake auf 853 im App-Prozess**,
  `PrivateDnsConnectivityChecker`, blockierend; Code ≠ NO_ERROR ⇒ nichts gesetzt; am Emulator belegt: auch ein
  auflösender Host ohne DoT-Dienst wird abgelehnt), aber ein Anbieter, der erst später nicht mehr antwortet,
  blieb stehen. Drei Stufen:
  1. **Setzzeit-Prüfung** (vorhanden): `Massnahmen.dnsSetzen` verlangt `PRIVATE_DNS_SET_NO_ERROR` – nie auf dem
     Hauptfaden. Die Prüfung braucht `INTERNET` (Befund unten).
  2. **Watchdog #68** (`laufzeit/takt/Dnswaechter`, Wächter `DNS_GESUNDHEIT`): nach erfolgreichem Setzen armiert
     (`dnsBeobachten` mit dem Zustand davor, Gnadenfrist 60 s), dann Prüfung des aktiven Netzes über
     `NET_CAPABILITY_VALIDATED` (`AndroidDpmZugriff.netzZustand`, lesend): validiert ⇒ gesund (Rollback-Merker
     weg); Captive Portal ⇒ gesund, einmalig je Anbieter gemeldet; kein Internet/unlesbar ⇒ gesund, nie
     zurückgesetzt; DNS kaputt ⇒ Nachmessung nach 30 s, dann **automatisches Zurücksetzen** auf den vorherigen
     Zustand (ohne Armung „opportunistisch“ – die DPM-API kennt kein `setGlobalPrivateDnsModeOff`) mit
     Protokollzeile (ZUSTAND) und WARNUNG (`dns_rollback:<host>`, Deep-Link `Waechter/DNS_GESUNDHEIT`). Läuft
     außerdem im 6-h-Takt und per Debug `dns_jetzt`.
  3. **Loop-Schutz**: Der Rollback schreibt einen Merker `dns_rollback:<host>:<wandMs>` (24 h frisch,
     `Massnahmentabelle.DNS_ROLLBACK_FRIST_MS`); `dnsSetzen` verweigert ein fristnahes erneutes Setzen
     desselben Hosts – sonst kämpften Soll-Abgleich (repariert jede Abweichung) und Wächter gegeneinander. Nur
     der eigene Anbieter wird beobachtet (`verantwortlich`: Wert eingestellt und ID im Soll); ein fremder strenger
     Anbieter bleibt unangetastet.
- **Oberfläche:** Der DNS-Dialog ist jetzt eine **Anbieterliste** (`DnsListe`): bekannte DoT-Anbieter
  (`Einstellwerte.DNS_ANBIETER`: Quad9, Cloudflare, Google, AdGuard, Mullvad, NextDNS) als Radio-Auswahl plus
  „Eigene Adresse“ mit Eingabefeld (aktiv, sobald der Host kein bekannter Anbieter ist); `hostGueltig` bleibt
  das Gate, `mangel()` ebenso. Hinweistext erklärt den Prüfmechanismus (de/en). Wächter-Seite:
  `DNS_GESUNDHEIT` unter „Abläufe“, ohne Grundlinie, Beschreibung `w_b_dns_gesundheit`.
- **Robolectric-Limitation (Test):** Textfelder **in einem Dialog** erreichen nie den Idle-Zustand
  (`AppNotIdleException`; Varianten-Matrix: AlertDialog/`ui.window.Dialog` × readOnly/keyboardOptions/
  autoAdvance – nur außerhalb von Dialogen idle). Daher testet `WerteDnsTest` die Liste direkt (`DnsListe`
  `internal`) und den Dialog nur ohne Feld; die Ungültig-Sperre ist über `EinstellungenTest` (ViewModel) belegt.
- **Am Emulator live belegt** (`GERAETETEST-VIGIL-111-2026-10-10.md`): Setzzeit-Prüfung (bogus-Host `dns.invalid`
  wird per TLS-Handshake-Prüfung von der DPM-API abgelehnt), Anbieterliste + eigene Adresse in der UI, Quad9
  gesetzt und validiert, Watchdog-Rollback nach iptables-Sperre des DoT-Ports im Emulator-Gast (root, nach dem
  Test entfernt: Nachmessung ⇒ opportunistisch, Merker, Protokollzeile, WARNUNG mit Deep-Link), Loop-Schutz
  (fristnahes erneutes Setzen verweigert – der Guard greift vor der DPM-Probe; nach Merker-Ablauf wieder erlaubt,
  Merker nach erneuter Validierung entfernt).
- **Befund Emulator (E-111, wichtig):** Der erste Setzversuch schlug fehl – `setGlobalPrivateDnsModeSpecifiedHost`
  prüft den Anbieter **im App-Prozess** (`PrivateDnsConnectivityChecker`, TLS-Handshake auf 853;
  `NetworkUtils: TLS handshake to dns.quad9.net failed … SocketException: socket failed: EPERM`), und Vigil
  deklarierte kein `INTERNET` (die Wächter brauchen nur `ACCESS_NETWORK_STATE`). Ohne das Recht kann die
  DPM-API einen strengen Anbieter **nie** setzen – `private_dns_enforced` war damit faktisch unwirksam (in 0.9.3
  derselbe `check(code == NO_ERROR)`, also dort ebenso). **Fix:** `INTERNET` in `:geraet/AndroidManifest.xml`
  deklariert (Vigil-eigener Code baut weiterhin keine Verbindung auf; das Recht dient ausschließlich der
  DPM-Prüfung). Privacy-Folge: Android-17-Checkliste (CT/LAN-Zeilen) aktualisiert.
- **Tests:** kern `ModellTest` (Anbieter-Hosts gültig, Default dabei); geraet `MassnahmenTest` (Arm nach dem
  Setzen mit vorherigem Modus; Guard verweigert fristnahen Host, lässt abgelaufenen und fremden);
  laufzeit `DnswaechterTest` (9 Fälle: validiert, Rollback opportunistisch und auf früheren Host, Captive Portal
  einmalig, kein Internet/unlesbar, fremder Anbieter unangetastet, Ausfall bei Lese-/Setzfehler, Merker weg und
  andere bleiben); ui `WerteDnsTest` (4 Fälle). `tools/pruefen.sh` grün.
- Update-Probe jetzt 0.9.4-probe (vc 18).

### M8 Durchlauf 3 (Ausweg-Gründe präzise, Permission-Sperrung live geprüft) – Version 0.9.2 – 10.10.2026

- **Anzeige (Core-M6):** „fehlt“ auf der Ausweg-Seite täuschte – Biometrie fehlt, weil das Gerät
  keine Klasse-3-Biometrie hat (`biometricStrength` 15 = WEAK), der Displaysperre-Notweg zählt
  erst bei beschädigtem PIN-Speicher. `Auswegbefund.gruende` liefert die Begründungen, die
  Wächter-Seite zeigt sie an (Kern-Text, keine neuen Strings nötig).
- **Live-Prüfung #15 `permission_guard` (belegt, zurückgesetzt):** Vorher: aus (nicht im Soll),
  keine Dritt-Apps, `apps.json` nicht angelegt, 0 suspendiert, keine Denials. Mit Test-App
  `de.ble1st.test.fremdverwaltung` (+CAMERA/READ_CONTACTS, gewährt): Wächter an → `install -r`
  → Lauf 20:56 → `setPermissionGrantState(DENIED)`: `granted=false, POLICY_FIXED` (dumpsys),
  `entzogen`-Eintrag in `apps.json`, Protokoll #51→#52→#53 „Rechte entzogen: Vigil Test
  Fremdverwaltung (CAMERA, READ_CONTACTS)“, private WARNUNG-Benachrichtigung. Re-Lauf: „281
  Apps, 0 verdächtig mit offenen gefährlichen Rechten“. Wieder aus (PIN), App deinstalliert;
  `entzogen` bleibt (nie erteilen).

### M8 Durchlauf 2 (Attestierungsanzeige ehrlich, Befund Core-M6) – Version 0.9.1 – 10.10.2026

- **Befund:** „App zeigt Mängel“ – die Ausweg-Warnung (E-45) blieb nach frischem Export. Ursache
  gemessen (Test-App `de.ble1st.test.attest`, Scratchpad): Der Core-M6 attestiert **asymmetrische**
  Schlüssel (RSA/EC, Kette endet bei `CN=Key Attestation CA1`, Root-SHA-256 =
  gepinnte Google-EC-Wurzel), liefert für **HMAC-Schlüssel** mit Challenge aber **keine**
  Zertifikatskette (`getCertificateChain` leer) und hat keinen StrongBox. Vigils Protokollschlüssel
  ist HMAC ⇒ `attestiert: false` ist eine echte Geräte-Limitation, kein App-Bug.
- **Fix Anzeige:** Info und Export zeigten die Attestierung abgeleitet aus der Keystore-Stufe
  (TEE ⇒ „attestiert“) – Täuschung. Beide zeigen jetzt den gespeicherten Datensatz
  (`Betriebsbild.attestierung` ← `Betriebsdienst.bild()` ← Attestierungsablage); Ableitung aus der
  Stufe nur ohne Datensatz (V1) oder unlesbar. „Nicht attestierbar“ stufe-präzise (neue Strings
  `info_attest_nicht_tee`/`ex_attest_nicht_tee`, de/en); E-45-Mangel nennt die Stufe
  (`AuswegBewerter.e45Begruendung`).
- **~~Offen (Nutzer-Entscheidung):~~ Umgesetzt (0.9.3, M8 Durchlauf 4, Nutzer-Go erteilt):** E-45-Mangel
  auf dem Core-M6 loswerden heißt **Signaturen statt HMAC** (ECDSA-P-256-Schlüsselpaar als
  Protokollschlüssel) – Protokoll-Migration (alte Kette ⇒ Archiv wie bei Schlüsselverlust E-38,
  Export-Signatur-Schema). Details siehe M8 Durchlauf 4.
- Update-Probe jetzt 0.9.1-probe (vc 15).

### M8 Durchlauf 1 (Datenschutz-Gap P1–P5, E-105…E-110) – Version 0.9.0 – 10.10.2026

- **E-109 Datenschutzerklärung (P1):** `PRIVACY.md` im Repo-Root (Datenarten, Ort, Dauer, Rechte,
  kein Netzverkehr) und Abschnitt „Datenschutz“ auf der Seite Info (DSGVO Art. 13,
  MASVS-PRIVACY-3).
- **E-105 Kontonamen nur als Prüfwert (P2):** `Konten.merkmal` = „typ|prüfwert“ statt
  „typ|gekürzt“ – der Kontoname steht nie im Klartext (Protokoll, Meldung, Export); Vergleich
  läuft unverändert über den Schlüssel (MASVS-PRIVACY-1). `Konten.kurz` entfernt.
- **E-106 Kennungsnamen nur als Prüfwert (P5):** `Kennungen.merkmal` für Namen = Prüfwert (leer
  bleibt leer ⇒ „nicht gesetzt“); `geaendert` vergleicht nur den Prüfwert und gleicht das
  Altformat „kurz#prüfwert“ an – Umstieg ohne Fehl-Ereignis; `kurzname` entfernt
  (MASVS-PRIVACY-2).
- **E-107 USB-Zubehörname nur als Prüfwert im Protokoll (P5):** Die Forensik-Zeile nennt
  vertrautes AOA-Zubehör nur als Prüfwert; der Klartextname bleibt nur in der app-internen
  Zubehör-Liste zur Wiedererkennung (wie Paketnamen on-device).
- **E-108 Protokoll löschen (P3):** `JsonlProtokollDatei.loeschen()` löscht Protokoll, Kopf und
  Archiv endgültig; `DatenProtokoll.loeschen()` stößt die Beobachter an; Knopf mit
  Bestätigungsdialog auf der Protokoll-Seite, danach **frische PIN im selben Vorgang**
  (`Nachweisfluss.mitPin` → `ProtokollAbhaengigkeiten.protokollLoeschenMitPin` →
  `Bedienung` → `Nachweisstelle.mitPin`; Bugfind M1) – wie jede andere zerstörerische Aktion
  (DSGVO Art. 17, MASVS-PRIVACY-4). Die nächste Zeile beginnt eine neue Kette – seit 1.1.4 (Feature-Test 4) ist das
  der Löschvermerk (Zahlen und Kopf-Hash der alten Kette, keine Inhalte).
- **E-110 Release-Logs gestrippt (P4):** `app/proguard-rules.pro` mit `-assumenosideeffects`
  für `android.util.Log` – gilt für `release` und `r8test` (Android-Risk „Log Info Disclosure“).
- Update-Probe jetzt 0.9.0-probe (vc 14).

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

### M1 Durchlauf 2 (`:kern`, `:testing`, `:pruefung-architektur`)

- Entscheidungen E-22…E-26 im Plan (Supervisor): L9 und Aktion `LOESCHEN` gestrichen ⇒ **19 Codes**; Kachel nur
  verschärfen; Anfrageart `ABGLEICH` nur fail-closed; kein Einfrieren; Funk-Auto-Aus als Automatik-Einstellung.
- Neue Pakete `plan` (Planung: Auftrag → Schritte, Reihenfolge Lockerungen → neutrale → aussperr-relevante
  Verschärfungen), `aenderung` (der eine Pfad `Aenderungen.ausfuehren(auftrag, freigabe, fakten)`), `sicherheit`
  (FrischePin, PinHash/PinVerfahren, Wiederherstellungscodes, PinBremse); Ports `Geraet`, `SollSpeicher`,
  `Protokoll`, `Uhr`, `Pfeffer`, `Zufall`; Modell `Auftrag`, `Freigabe`, `Soll`, `Protokollzeile` (serialisierbar).
- PIN-Hash: PBKDF2-HMAC-SHA256, 120 000 Iterationen, Salz 16 Byte, 256 Bit, Keystore-Pfeffer als Port (wie Warden v3;
  Anhebung nach Messung am Core-M6 in M2, ohne Formatwechsel).
- Warden-Vektoren: 148 Fälle, 123 anwendbar und grün, 25 begründet ausgeschlossen (+1 L9-Löschfall); alle 19 Codes.
- 33 Eigenschaftstests (P1–P14, PR1–PR5, PF1–PF13), je 2 000 Fälle; 243 Tests in `:kern`, 16 Konsist-Tests
  (neu: „setzen nur im Änderungspfad“ mit Positivliste, „kein Modell kennt Löschen“); `:kern/src/main` 2 337 Zeilen.

### M1 Durchlauf 3 (`:kern`, `:testing`, `:pruefung-architektur`)

- Entscheidungen E-27…E-31 im Plan (Supervisor). E-27: `Auftrag.Uebernahme` (Ist als Soll, nur bei leerem Soll,
  Prüfung wie Abgleich, keine Gerätewirkung), danach `Soll.einfuehrungOffen` bis PIN, Codes und Export. E-31:
  `FrischePin` gibt bei fremdem Dienst nur ein an den Auftrag gebundenes Einmal-Token mit genau dem Umfang aus.
- Neue Pakete: `ereignis` (30 Ereignisarten, Entprellung 60 s, Flutschutz 10 je Art und Stunde, Wächterbefund
  Ausfall/Zustand, Pipeline über Port `Strang`), `reaktion` (10 Aktionen ohne Löschen, Reaktionstabelle mit 30 Zeilen,
  Neustartregel, Reaktionen über den Änderungspfad mit Herkunft REAKTION; Tabelle einstellbar nur über
  `Auftrag.Reaktionswahl`, E-13), `protokoll` (Kettenzeile mit Laufnummer, SHA-256-Vorgänger, HMAC über Port,
  Kettenkopf, Kettenprüfung INTAKT/ABBRUCH/BRUCH/nicht prüfbar, Kürzung mit Vermerk, `Protokollschreiber`,
  fsync-Vertrag im Port `ProtokollDatei`), `bericht` (Wochenbericht), `selbsttest` (21 Goldfälle, alle 19 Codes,
  Katalog↔Maßnahmen-Abgleich; der Änderungspfad verweigert ohne bestandenen Selbsttest jede Verschärfung am Gerät).
- Vektoren: Warden 148 Fälle, 123 anwendbar und grün, 25 begründet ausgeschlossen; **38 eigene Vigil-Vektoren** in
  6 Dateien (`kern/src/test/resources/vektoren-vigil/`, Funktionen GATE/PFAD/REAKTION), alle grün.
- 41 Eigenschaftstests (P1–P14, PR1–PR5, PF1–PF13, PE1–PE7) je 2 000 Fälle; 328 Tests in `:kern`, 19 Konsist-Tests
  (1 vorbereitet und abgeschaltet: Erzeuger je Ereignisart ab M4), 13 Android-Unit-Tests; `:kern/src/main` 4 112 Zeilen.

### M2 Durchlauf 1 (`:daten`, E-34-Port in `:kern`, Debug-Empfänger)

- Entscheidungen E-32…E-35 im Plan (Supervisor): Aktionsmenge (10) und Neustart-Verbot bestätigt, Kiosk-Reaktion
  streng/fail-closed, Flutschutz/Entprellung bestätigt und **persistent** (E-34), `Unpruefbar` = Ausfall WARNUNG
  (E-35).
- `:daten/protokoll`: `JsonlProtokollDatei` (Port `ProtokollDatei`: `filesDir/protokoll/protokoll.jsonl` + `kopf.json`;
  Zeile + `fsync` vor dem atomaren Kopf; unvollständiges Ende ergänzen bzw. abschneiden; `ersetzen` atomar; eigene
  Obergrenze 4 MiB), `DatenProtokoll` (Ports `Protokoll`/`Protokollbuch`, Regelkürzung ab 2 100 auf 2 000 Zeilen,
  **E-29:** Kürzung vor der Verweigerung mit Reserve für den Vermerk), `DatenStart.pruefen()` (prüfen vor jeder
  Bereinigung; Abbruch ⇒ Ende bereinigen, Kopf nachziehen, Zustandszeile ins Protokoll; Bruch ⇒ `PROTOKOLL_BRUCH`,
  Datei unberührt; nicht prüfbar ⇒ Ausfall, E-35).
- `:daten/schluessel`: AndroidKeyStore `vigil_protokoll_mac` (HMAC, ohne Nutzer-Auth, ohne „nur entsperrt“) und
  `vigil_pin_pfeffer` (HMAC, ohne Nutzer-Auth, „nur entsperrt“ bei sicherer Displaysperre wie Warden v3); StrongBox
  nur versucht, Rückfall TEE; Selbsttest je erzeugtem Schlüssel; **neu erzeugt nur ohne abhängige Daten** (Protokoll
  leer bzw. keine PIN/Codes) – sonst `null` ⇒ „nicht prüfbar“, keine PIN (E-28). `SicherZufall`.
- `:daten/speicher`: eigene atomare JSON-Dateien (Temp + `fsync` + `rename` + Verzeichnis-`fsync`) mit Schemafeld
  `v` und Migration (M0→M2 leer) statt DataStore (Begründung in `JsonSpeicher.kt`): `DateiSollSpeicher` (inkl.
  `einfuehrungOffen`, fail-closed), `DateiReaktionsSpeicher`, `DateiNeustartMerker` (DE-Speicher), `PinSpeicher`
  (`v1|…`, verbrauchte Codes, „beschädigt“ ≠ „leer“), `BremseSpeicher` (unlesbar ⇒ volle gedeckelte Sperre),
  `FlutschutzSpeicher` (E-34, mit `BOOT_COUNT`), `Hochwassermarke`, `Besitzlisten` (für M5). `Daten`/`DatenOrte`
  bauen alles (Verdrahtung in `VigilApp` folgt in Dl. 2).
- `:kern/ereignis`: Port `Ereignisstandspeicher` + `Ereignisstand`; `Ereignisse` lädt/sichert den Stand (E-34).
- `app/src/debug`: `ProtokollDebugReceiver` (nur Debug, `DUMP`-geschützt) für V-M2-01.
- Tests: 34 neue Android-Unit-Tests in `:daten` (Dateien im Temp-Ordner, 1 Robolectric), Eigenschaften **PD1**
  (beliebige Folge von Anhängen/Kürzen/Neustarts ⇒ INTAKT) und **PD2** (Abschneiden an beliebiger Byte-Position ⇒
  ABBRUCH oder INTAKT, nie BRUCH) je 500 Fälle auf echten Dateien; 3 neue `:kern`-Tests (E-34); Konsist +1
  (`:daten` ohne `:geraet`/`:waechter`/`:laufzeit`/`:ui`). `:daten/src/main` 1 090 Zeilen.

### M2 Durchlauf 2 (`:geraet`, Verdrahtung, Debug-Knopf)

- Entscheidungen E-36…E-39 im Plan (Supervisor): Nutzer-Authentifizierung nur für den Biometrie-Schlüssel (M3),
  Pfeffer „nur entsperrt“ bei sicherer Displaysperre; Kettenbefund `Abbruch` = Wächterbefund ZUSTAND (keine
  Meldung, keine Ereignisart); Ausweg „neuer Protokollschlüssel“ erst M6; DataStore aus dem Version Catalog.
- `:geraet` (neu, 1 100 Zeilen `main`): `DpmZugriff`/`AndroidDpmZugriff` (dünne Hülle, Admin
  `de.ble1st.vigil/.VigilDeviceAdminReceiver`, **einzige SDK-Weiche**: automatische Zeit ab API 36),
  `Massnahmentabelle` (**48/48**: 17 Restriktionen, 4 Keyguard-Bits, 18 DPM-Methoden, 9 App-Logik über den
  Gerätemerker; `setzen` nur Systemaufruf, Rücklesen frisch, unlesbar ⇒ `null`), `DpmGeraet` (Port `Geraet`,
  ohne Device Owner fail-closed, nie Hauptfaden), `FaktenSammler` + `Systemlage` (alle `Fakten`, unlesbar ⇒
  `null`; PIN/Codes/Uhr-Marke über Port `Eigenquelle`), `AndroidGeraetezustand` (AFU, Anruf über
  `AudioManager.mode`, `BOOT_COUNT`, Konten, USB abschaltbar, Selbstupdate-Sessions), `Neustart` (einziger Weg,
  Anruf-Regel), `SperrenJetzt`, `Pakete` (`setPackagesSuspended`), `DpmReaktionsgeraet`.
- **DHCP-Rücklesen** (`dhcp_hostname`, API 35): nach dem Rückruf von `querySendDhcpHostnameRestriction`, höchstens
  2 s, nie auf dem Hauptfaden; ohne Antwort `null` = ungeprüft (Schritt `UNLESBAR`, Soll bleibt offen, Abgleich
  versucht es erneut). Kein Merker als Ersatz.
- `:daten`: `Merkerliste` (`zustand/geraetemerker.json`) für App-Logik-IDs und `auto_time` (API 35).
- `:laufzeit`: `EinStrang` (ein Faden „VigilStrang“, FIFO), `LogMelder` (Übergang bis M4: nur Logcat).
- `:app`: `VigilApplication` + `Dienste` (Verdrahtung von Hand, kein DI-Framework): `Daten`,
  `Massnahmentabelle`, `DpmGeraet`, `FaktenSammler`, `FrischePin`, `Aenderungen` mit `Pfadumgebung`,
  `Reaktionen`, `Ereignisse` mit `FlutschutzSpeicher`. **Start** auf dem Strang: `DatenStart.pruefen()`
  (Ereignis/Ausfall in die Pipeline), dann Prüfstellen-Selbsttest (Zeile `SELBSTTEST`); bis er bestanden ist,
  verweigert der Pfad jede Verschärfung am Gerät.
- `app/src/debug`: `AenderungDebugReceiver` (Debug-Knopf, Befehle unten); `ProtokollDebugReceiver` nutzt jetzt die
  `Daten` der App (eine Instanz je Prozess).
- Konsist +3: Systemsetter nur in `:geraet` (Regel 1), genau eine SDK-Weiche nur in `:geraet` und nur `>= 36`
  (Regel 7), `FrischePin.bestaetigt()` nie in `src/main`; `DpmGeraet` in der setzen-Positivliste.
- Tests: 24 neue in `:geraet` (Tabelle vollständig, Selbsttest besteht mit echter Tabelle, Richtung je ID,
  Keyguard-Bits überschneidungsfrei, DHCP, Eingabeliste, Hardware, Merker, Änderungspfad mit echter Tabelle,
  Robolectric-Hüllen), 1 in `:daten`, 1 Verdrahtungstest in `:app` (Robolectric: Start, Selbsttest, ohne Device
  Owner fail-closed); gesamt 404 Unit-Tests + 23 Konsist-Tests (1 abgeschaltet).

### M3 Durchlauf 1 (Start, Einführung, Nachweis, Sitzung)

- Entscheidungen E-40…E-46 im Plan (Supervisor): Gerätemerker als Ist (App-Logik, `auto_time`), `auto_time` aus
  lässt die Zeit an, DHCP-Vertrag, genaue Werte ab M3, `QUERY_ALL_PACKAGES` in M4, Keystore `SOFTWARE` = WARNUNG
  (M6), einfacher Export in M3 (E-46).
- **UI-Architektur** (`:ui`): ein `ViewModel` je Seite (AndroidX Lifecycle), Zustand als `StateFlow`, Aufträge nur über
  `Aenderungen.ausfuehren` (Interface `NachweisAbhaengigkeiten.ausfuehren`, implementiert in `:app/Bedienung` auf dem
  Strang); `:ui` deklariert seine Abhängigkeits-Interfaces (`StartAbhaengigkeiten`, `EinfuehrungAbhaengigkeiten`,
  `NachweisAbhaengigkeiten`, Summe `Oberflaeche`), `:app` implementiert sie (`Bedienung`). Navigation Compose mit
  typisierten Routen, eine `MainActivity` (jetzt `FragmentActivity` für `BiometricPrompt`).
- **Startseite** (`ui.start`): eine große `StatusAussage` („Geschützt – Festung.“/„Geschützt – Alltag.“, „Einführung
  offen.“, „Achtung.“, „Gefahr.“ bei Kettenbruch), Lage-Karte (Stufe, offene Abweichungen, letzter Export,
  Protokoll-Zustand), Bereiche; solange die Einführung offen ist nur „Einführung fortsetzen“. Ohne Device Owner
  **„Nicht verwaltet.“** mit adb-Hinweis und Kontenhinweis, ohne Knopf. M0-Befund 2 erledigt.
- **Einführung** (`ui.start`): PIN → Codes → Export → Stufe → Abschluss, nicht überspringbar, System-Zurück
  verschluckt, „Schritt n von 5“. Der Schritt ergibt sich nur aus dem gespeicherten Stand (PIN-Speicher,
  `zustand/einfuehrung.json` mit `codesNotiert`/`abgeschlossen`, `zustand/export.json`, Soll-Stufe). PIN zweimal,
  Regeln in `kern/sicherheit/PinRegeln` (6–16 Ziffern, keine Wiederholung, keine Folge auf/ab auch über 9→0, kein
  2er-/3er-Muster); 5 Codes einmal sichtbar, Pflicht-Bestätigung „notiert“ (bis dahin ersetzt die Einführung sie);
  Export per SAF `ACTION_CREATE_DOCUMENT` (E-46: ZIP mit `protokoll.jsonl` + `kopf.json`, setzt
  `letzterExportWandMs`, Zeile SICHERHEIT); Stufe Alltag/Festung mit Vorschau (Anzahl an/aus + IDs), Anwenden als
  `Auftrag.Wahl` (OBERFLAECHE) durch den Pfad mit Wort- und PIN-Rückfrage; Abschluss mit „Zurück kommst du mit deiner
  PIN oder einem deiner Wiederherstellungscodes (übrig: n)“ und optional „Fingerabdruck als Nachweis zulassen“ (nur mit Class 3).
- **Nachweis** (`ui.nachweis`): `Nachweisfluss` (Auftrag → Pfad → Wort-/PIN-Dialog → gleicher Auftrag mit
  `Freigabe`, höchstens 4 Läufe), PIN-Dialog mit `PinZiffernblock` (`:design`, keine Tastatur-App), Bremse „Noch n s
  gesperrt“ (Countdown), Wort-Dialog (Groß/Klein egal, zeitkonstanter Vergleich `kern/sicherheit/Bestaetigungswort`,
  danach das kanonische Wort an den Pfad), Urteil-Dialog mit Titel + „was tun“ je Code (19 Codes, `Urteiltexte`).
  Token = `FrischePin.nachweis(umfang, auftrag)` (30 s, an den Auftrag gebunden; Einmal-Token bei fremder
  Bedienungshilfe, E-31). Route `Nachweis` = Seite „Mit PIN bestätigen“ ohne Auftrag (bis Dl. 2 erreichbar über
  Einstellungen → Wiederherstellungscodes → Nachweis).
- **`kern/sicherheit/Nachweisstelle`**: die **einzige** Stelle in `src/main`, die `FrischePin.bestaetigt()` aufruft
  (Konsist-Regel angepasst): PIN prüfen (Bremse vorher, gesperrt ⇒ kein Rechnen; unlesbar/kein Pfeffer ⇒ kein
  Fehlversuch), Code prüfen (Treffer vor der Freigabe verbraucht), Biometrie (zählt nur, wenn die Krypto-Probe mit
  dem `CryptoObject`-Mac rechnet), PIN setzen (nur ohne PIN), Codes erzeugen. `PinStand` von `:daten` nach `:kern`
  verschoben; Ports `PinAblage`/`BremsAblage` (`PinSpeicher`/`BremseSpeicher`). Neuer **Eintragstyp `SICHERHEIT`**
  (PIN gesetzt, Codes erzeugt/verbraucht, Biometrie-Schlüssel ungültig, Export, Einführung abgeschlossen – nie ein
  Geheimnis; keine Ereignisart).
- **Biometrie** (E-36): `:daten/schluessel/BiometrieSchluessel` `vigil_biometrie` (HMAC, `setUserAuthenticationRequired`,
  je Vorgang nur `BIOMETRIC_STRONG`, `setInvalidatedByBiometricEnrollment`, StrongBox versucht/TEE), nur angelegt,
  wenn der Nutzer sie zulässt und Class 3 eingerichtet ist; `BiometricPrompt` mit `CryptoObject(mac)`.
  Invalidierung ⇒ Schlüssel gelöscht, Biometrie aus, Zeile SICHERHEIT (Kanarienvogel-Grundlage M5).
- **Sitzungsende** (`:laufzeit/Sitzungsende`, angemeldet in `VigilApplication`): `FrischePin.verfallen()` bei
  `SCREEN_OFF` und wenn keine Vigil-Activity mehr sichtbar ist (`ProcessLifecycleOwner` `ON_STOP`) – V-M3-06.
- **Sichere Fenster** (`ui.nachweis.SichererBereich`): `FLAG_SECURE`, `setHideOverlayWindows(true)`
  (`HIDE_OVERLAY_WINDOWS` im Manifest), `setAccessibilityDataSensitive(YES)` **nur** auf PIN-Schritt, Codes-Schritt,
  Nachweis-Seite und in PIN-/Wort-Dialogen (eigenes Dialogfenster). Alle anderen Seiten bleiben in Dl. 1
  fotografierbar. **Release:** FLAG_SECURE immer an (`app/src/release/Fensterregeln`). **Debug:** an, per
  Debug-Schalter abschaltbar (`app/src/debug/Fensterregeln`, Marke `files/debug/bildschirmschutz_aus`, Befehl unten);
  Overlay-Ausblenden und „Bedienungshilfen-sensibel“ bleiben auch dann an.
- **M2-Befunde:** `ProtokollDebugReceiver` `anhaengen … --ez kopf_ueberspringen true` (letzte Zeile ohne Kopf ⇒
  `Abbruch` reproduzierbar, nur `src/debug`); `schluessel` nennt `vigil_protokoll_mac`, `vigil_pin_pfeffer` und
  `vigil_biometrie` (falls vorhanden); Gegenprobe der Restriktionen über `dumpsys device_policy | grep -A6 "Global
  Policies"`; die Start-Logzeilen erscheinen 5–20 s nach dem Boot (der Prozess startet als Device Admin selbst –
  kein `logcat -c` vor `am start`).
- Tests: 31 neue – `:kern` 10 (`NachweisstelleTest`: PIN-Regeln, Setzen, Bremse, Codes, Biometrie-Probe, Wort),
  `:ui` 20 (`NachweisflussTest` 4, `ViewModelTest` 4, `OberflaecheComposeTest` 3 auf Robolectric: Pflichtreihenfolge
  ohne Zurück, falsche PIN ⇒ Bremse, richtige ⇒ Token für genau den Auftrag, „jeder der 19 Codes hat einen Text“;
  `SeitenBilderTest` 9 mit Roborazzi-Referenzbildern hell/dunkel unter `ui/src/test/screenshots/`, nur `record`),
  `:app` 1 (Export-Verdrahtung); gesamt **435 Unit-Tests** + 23 Konsist-Tests (1 abgeschaltet). Zeilen `main`:
  `:ui` 1 843, `:kern` 4 452, `:daten` 1 286, `:app` 443, `:design` 1 108.

### M3 Durchlauf 2 (Schutz, Einstellungen, Protokoll, Code-Eingabe)

- Entscheidungen E-47…E-50 im Plan (Supervisor): Eintragstyp `SICHERHEIT` bestätigt; `debugging`/`factory_reset`
  bleiben in Alltag, Schalter **„ADB-Sperre jetzt“** (Standard an) in Einführung und Stufen-Seite, Lage-Zeile „ADB-Sperre
  offen“, „ADB-Sperre jetzt setzen“ (E-48); Biometrie in den Einstellungen nur mit frischer PIN (E-49); sichere Fenster
  auf allen Seiten erst in Dl. 3 (E-50).
- **Stufen-Seite** (`ui.schutz`, Route `Schutz`; `Vorschau` führt dorthin): aktuelle Stufe groß, Alltag/Festung,
  Zusatz Unterwegs (additiv, Aus nur eigene IDs), „ADB-Sperre jetzt“, **exakter Diff** (Zahl an/aus, Klartextnamen,
  aussperr-relevante IDs, „Abschwächen braucht deine PIN“), Anwenden als `Auftrag.Wahl` (OBERFLAECHE) über den
  Nachweisfluss; Einzelschalter `forensik_schutz`, `usb_otg` als `Auftrag.Einzeln`. Reine Logik in
  `ui/schutz/Stufenlogik` (Entwurf, Wahl, Diff, ADB offen). Der Entwurf übernimmt den gespeicherten ADB-Stand (eine
  offene ADB-Sperre zeigt den Schalter aus); ohne Stufe Standard an.
- **Katalog** (`Katalog`): 26 Kern-IDs in drei Gruppen (Alltag 16, Festung +8, Einzelschalter 2), Zusatz Unterwegs (7),
  Experte (15) eingeklappt mit Warnband; je Zeile Soll/Ist als Text („Soll an · Gerät an · weicht ab“) und Form-Punkt
  (voll/Ring/Quadrat, Textfarbe – kein Wald-Akzent als Status). **Richtlinien-Detail** (`Richtlinie/{id}`):
  Erklärung, Kennung, Bereich, Umsetzung + API-Herkunft, Risiko mit Prüfregeln, Wert-Hinweis mit Weg zu den
  Maßnahmenwerten, Stand, ein Schalter (Einschalten gefüllt, Ausschalten „mit PIN“ als Umriss). Klartext für alle 48
  IDs in `strings_richtlinien.xml` (`Richtlinientexte`, Vollständigkeitstest).
- **Einstellungen** (`ui.einstellungen`): Grund (Darstellung folgt dem System, Hinweise an/aus – steuern die
  Erklärtexte in Katalog und Stufen-Seite, Sprache Deutsch), **PIN ändern** (alt → neu → Wiederholung, ein Aufruf
  `Nachweisstelle.pinAendern`: Regeln/Gleichheit vor der alten PIN, Bremse, Codes bleiben, Zeile SICHERHEIT), **Codes
  neu** (frische PIN, alte sofort ungültig, Anzeige einmal mit „notiert“, sicheres Fenster), **Biometrie**
  zulassen/abschalten nur mit frischer PIN (E-49), **Maßnahmenwerte**, Export (wie Einführung), Info (Version, Commit aus
  `BuildConfig.COMMIT` = HEAD beim Bauen, Lizenz-Hinweis). Frische PIN = `Nachweisfluss.mitPin` →
  `Nachweisstelle.mitPin(pin) { Aktion }` (Prüfung und Aktion unter einer Sperre, ohne Biometrie, ohne 30-s-Fenster).
- **Maßnahmenwerte (E-43)**: `kern/modell/Einstellwerte` (Frist starke Entsperrung 1/2/4/8/24/72 h, Sperre nach
  15 s…10 min, Komplexität niedrig/mittel/hoch, Update-Fenster 00–02/02–04/04–06/22–00, DNS-Anbieter geprüft,
  Eingabe-Freigabe als Paketliste); `:daten/WerteSpeicher` (`zustand/werte.json`, unlesbar ⇒ Fehler statt Vorgabe);
  `Dienste.werte` = `Massnahmenwerte.aus(…)`. **Rücklesen genau:** `strong_auth_timeout`, `max_time_to_lock`,
  `required_password_complexity`, `system_updates`, `private_dns_enforced` (Modus **und** Anbieter, neu
  `DpmZugriff.dnsHost`) und `accessibility_ime_allowlist` (beide Listen = Freigabe) gelten nur bei genau dem
  eingestellten Wert als „an“. **Wertänderung bei aktiver ID:** frische PIN → speichern → `Auftrag.Einzeln(id, an)`
  über den Pfad (das Gerät weicht vom neuen Wert ab, der Pfad setzt und liest zurück); verweigert der Pfad oder bricht
  der Nutzer ab, nimmt die Seite den Wert zurück (`werteZuruecknehmen`, Zeile SICHERHEIT).
- **Protokoll-Seite** (`ui.protokoll`): Kettenstatus oben als Wort + Satz (intakt / Schreiben unterbrochen / Kette
  gebrochen / nicht prüfbar), Liste neueste zuerst mit Laufnummer, Wanduhr, Typ, Kurztext; Filter Typ (Alle,
  Sicherheit, Änderung, Ereignis, Zustand, Sonstige – unbekannte Typen landen dort) und Stufe (Gefahr/Warnung/Hinweis
  aus Ereignis bzw. Wächterbefund); seitenweise je 50; Detail-Dialog mit allen Feldern (n, Wand, Lauf, Typ, Inhalt,
  prev, mac). Gelesen **einmal je Ansicht** (Cache im ViewModel). **M2-Offenpunkt:** `ProtokollDatei.letzte()` liest
  nur das Dateiende (Schreiber vor jedem Eintrag), `JsonlProtokollDatei.anzahl()` zählt nur nach fremden Änderungen
  neu (Regelkürzung) – kein Lesen der ganzen Datei je Eintrag mehr.
- **Code-Eingabe im Nachweis-Dialog**: Umschalter „Mit Wiederherstellungscode“ (nicht bei frischer PIN im selben
  Vorgang) → Feld ohne Vorschläge → `Nachweisstelle.codePruefen` (Treffer vor der Freigabe verbraucht, Zeile
  SICHERHEIT) → weiter wie nach der PIN; danach Hinweis „Noch gültige Codes: n“, unter 2 Rat zu neuen Codes, bei 0
  Warnung und Knopf „Codes neu erzeugen“ (Navigation über `LocalCodesOeffnen`).
- **Startseite**: Lage-Zeilen „ADB-Sperre: offen“ (nur wenn offen, Zustand) und „Wiederherstellungscodes: n“ (unter 2
  „n – neue erzeugen“); Protokoll-Zeile wie bisher.
- `app/src/debug`: `OberflaecheDebugReceiver stand` zusätzlich `aus zusatz debuggingImSoll hinweise`; neuer Befehl
  `werte` (gespeicherte Werte + Gerätewerte Frist/Sperrzeit/Komplexität/Update).
- Tests: +36 – `:ui` `SchutzTest` 9 (Diff, Unterwegs additiv, ADB-Schalter wählt `debugging` ab, Festung → Alltag nur
  mit Nachweis für genau den Auftrag, Einzelschalter, Texte vollständig), `SchutzComposeTest` 1 (26 Kern sichtbar,
  Experte eingeklappt ≤ 20, aufklappbar), `EinstellungenTest` 7 (Wert ⇒ Auftrag, inaktiv ⇒ nur speichern, Verweigerung
  ⇒ zurück, ungültig, Codes neu, Biometrie ohne Biometrie-Knopf, PIN ändern), `ProtokollTest` 2,
  `ProtokollComposeTest` 2 (Filter, Code-Eingabe verbraucht genau einen Code), 7 neue Roborazzi-Seiten hell/dunkel;
  `:kern` 2 (`mitPin`, `pinAendern`); `:geraet` 1 („Rücklesen genauer Wert“); `:daten` 4 (`WerteSpeicher`,
  `OberflaechenSpeicher`, `letzte`/`anzahl`). Gesamt **471 Unit-Tests** + 23 Konsist-Tests (1 abgeschaltet). Zeilen
  `main`: `:ui` 4 384, `:kern` 4 599, `:daten` 1 422, `:geraet` 1 143, `:app` 569.

### M3 Durchlauf 3 (Kacheln, Entschärfen, sichere Fenster, PIN vergessen, Info) – Version 0.4.0

- Entscheidungen E-51…E-54 im Plan (Supervisor): „PIN vergessen“ mit Wiederherstellungscode (E-51), fremder Wert am
  Gerät = „weicht ab“, der Abgleich (M4) darf ihn überschreiben (E-52), `factory_reset` am Emulator erlaubt (E-53),
  FRP-Konten in M7 – bis dahin lässt die Stufe `frp_policy` aus (E-54).
- **Kacheln** (`:laufzeit/kachel`): `UsbUebertragungKachel` (`usb_file_transfer`, `TOGGLEABLE_TILE`) und
  `NeustartKachel`, beide mit `BIND_QUICK_SETTINGS_TILE`, Vektorsymbole, Zustände aktiv/inaktiv/nicht verfügbar
  (ohne Device Owner oder unlesbar). Logik in `kern/aenderung/Kachelschalter`: Antippen bei **aus** ⇒ sofort
  **verschärfen** über `Aenderungen.ausfuehren` mit Herkunft **KACHEL**, ohne PIN; bei **an** ⇒ nur die
  Entschärfen-Activity. Eine Lockerung mit Herkunft KACHEL verweigert der Pfad (`KACHEL_NUR_IN_APP`, E-23, V-M3-05).
  Bei gesperrtem Gerät erst `unlockAndRun`. Die Kacheln erreichen die Dienste über `KachelWirt`/`Kachelbedienung`
  (`:app/Kacheldienst`, alles auf dem Strang, Rückruf auf dem Hauptfaden).
- **`KachelEntschaerfenActivity`** (`:app`, Inhalt `ui.nachweis.KachelEntschaerfenSeite`): nicht exportiert,
  `excludeFromRecents`, `showWhenLocked=false`, `taskAffinity=""`, `singleTask`; bei Keyguard nur „Erst Gerät
  entsperren“. **USB erlauben:** Auftrag `Einzeln(usb_file_transfer, aus, OBERFLAECHE)` durch den Nachweisfluss – der
  Pfad verlangt den frischen Nachweis (PIN, Code oder Biometrie), Token an genau diesen Auftrag gebunden (30 s bzw.
  Einmal-Token); eine offene Sitzung zählt nie (der Fluss fragt immer). **Neustart:** Rückfrage (BFU-Erklärung), dann
  **frische PIN im selben Vorgang** (`Nachweisstelle.mitPin`, ohne Code, ohne Biometrie) → `Reaktionen.neustartVonHand`
  (derselbe Neustart-Weg wie `NEUSTART_BFU`: Anruf oder unlesbar ⇒ verweigert mit Hinweis, Merker, Zeile REAKTION
  `VON_HAND: NEUSTART_BFU – …`). Schließt sich nach Erfolg (Toast) oder Abbruch.
- **Sichere Fenster überall (E-50):** `Fensterregeln.anwenden(activity)` in `onCreate` und `onResume` jeder Activity
  (`Fensterschutz`: FLAG_SECURE nach Build-Typ, `setHideOverlayWindows(true)` immer); jeder Compose-Dialog in `:ui`
  setzt `properties = sichereDialogEigenschaften()` (`SecureFlagPolicy.SecureOn`; bei abgeschaltetem Debug-Schalter
  `Inherit`), `VigilDialog` in `:design` immer `SecureOn`; `SichererBereich` markiert PIN-/Code-Inhalte zusätzlich
  „Bedienungshilfen-sensibel“. Debug-Schalter `bildschirmschutz` wirkt **global** (nur `src/debug`); Release immer an.
- **PIN vergessen (E-51):** `Nachweisstelle.pinMitCode` – Regeln und Gleichheit vor dem Code (Tippfehler kostet
  keinen Code), Code gegen dieselbe PinBremse (gesperrt ⇒ nicht geprüft, falsch ⇒ Fehlversuch), neue PIN und
  verbrauchter Code in **einem** Schreibvorgang, Zeile SICHERHEIT „PIN mit Wiederherstellungscode neu gesetzt, Code
  verbraucht, übrig n“; die Bremse wird **nicht** zurückgesetzt, `FrischePin` wird **nicht** bestätigt. Wege: Link
  „PIN vergessen? Mit Wiederherstellungscode“ in „PIN ändern“, auf der Nachweis-Seite und im PIN-Dialog der App (Route
  `PinVergessen`, nicht in der Entschärfen-Activity); danach „noch n Codes“, unter 2 Rat zu neuen Codes.
- **Feinschliff:** Countdown der Bremse in „PIN ändern“/„PIN vergessen“ läuft sekündlich mit (Eingaben bis 0
  gesperrt, auch beim Öffnen während einer laufenden Sperre); Route **`Info`** als Seite (Version, versionCode,
  Commit, Build-Typ, Module, Lizenzhinweis Apache-2.0); Einstellungen → Info.
- `app/src/debug`: `AenderungDebugReceiver kachel` (s. Tabelle); `stufe` wählt `factory_reset` nicht mehr ab (E-53).
- Konsist +4: jede Activity ruft `Fensterregeln.anwenden(` in `onCreate` und `onResume`; jeder
  `Dialog`/`AlertDialog`/`BasicAlertDialog`/`ModalBottomSheet` in `:ui`/`:design` mit `sichereDialogEigenschaften(` bzw.
  `SecureFlagPolicy.SecureOn` (+ Regeltest); `Herkunft.KACHEL` in `src/main` nur in `Kachelschalter.kt` und
  `Aenderungen.kt`.
- Tests: +24 – `:kern` 10 (`KachelTest` 4: KACHEL-Lockerung ⇒ `KACHEL_NUR_IN_APP` auch mit gültigem Nachweis,
  Verschärfung ohne PIN, an ⇒ Entschärfen, ohne DO nicht verfügbar; `NeustartVonHandTest` 3: Anruf/unlesbar ⇒
  verweigert, sonst Merker + Zeile + Neustart, Merker-/Neustartfehler; `NachweisstelleTest` +3: PIN vergessen),
  `:ui` 12 (`KachelUndPinVergessenTest` 8, Roborazzi Info, Entschärfen Neustart/gesperrt, PIN vergessen hell/dunkel),
  `:app` 2 (`KachelEntschaerfenActivityTest`, Robolectric: Keyguard gesperrt ⇒ nur Hinweis, FLAG_SECURE; fremde
  Kachelart ⇒ sofort zu). Gesamt **495 Unit-Tests + 27 Konsist-Tests** (1 abgeschaltet). Zeilen `main`: `:kern`
  4 808, `:ui` 4 843, `:daten` 1 422, `:geraet` 1 143, `:design` 1 112, `:app` 739, `:laufzeit` 200.
- **Platzhalter-Routen** (noch ohne Seite, 13): M4 `Apps`, `Eingabe`, `Waechter`, `Waechter/{id}`, `Meldungen`,
  `Sicherheitsprotokoll`; M5 `Reaktionen`, `Automatik`; M6 `Kiosk`, `Wochenbericht`, `Export`, `ExportPruefen`;
  M7 `Update`. (`Vorschau` führt auf die Stufen-Seite; `Info` hat seit Dl. 3 eine Grundfassung, Integrität/DO-Status/
  Absturzgründe kommen in M7.)

### M4 Durchlauf 1 (Laufzeit-Infrastruktur, M3-Befunde) – 08.10.2026

- **Entscheidungen E-55…E-59** im Plan: Neustart-Kachel PIN **oder** Biometrie (E-55, Umsetzung Dl. 4), PIN vergessen:
  Code zuerst, Erfolg setzt die Bremse zurück (E-56), gescheiterte Kachel-Verschärfung ⇒ WARNUNG (E-57), M3-Befunde
  10/12 kein Mangel (E-58), genau drei Kanäle, HINWEIS nie als Benachrichtigung (E-59).
- **Strang** (`:laufzeit/VigilStrang`): `CoroutineScope` mit `Dispatchers.Default.limitedParallelism(1)` +
  `SupervisorJob`, FIFO, ersetzt `EinStrang`; `warten(frist)` für Worker. Debug-Build: DPM (`:geraet/
  Hauptfadenpruefung`, jeder DPM-Zugriff in `AndroidDpmZugriff`) und Keystore (`:daten/Fadenpruefung`) **nie auf dem
  Hauptfaden** – Verstoß = harter Abbruch mit Ort (Logtag `VigilFaden`); Release prüft nicht, Robolectric nie.
- **Prozessanker** `VigilAdminService` (E-4, kein Vordergrunddienst): `Anker` meldet in `onCreate` **4 Empfänger**
  (System: `SCREEN_ON/OFF`, `USB_STATE`, `USB_DEVICE/ACCESSORY_ATTACHED`, `TIME_CHANGED`,
  `TIMEZONE_CHANGED`, `ACTION_SHUTDOWN`; Pakete `PACKAGE_ADDED/REPLACED/REMOVED` mit Schema
  `package`; Datenträger `MEDIA_MOUNTED/EJECT` mit Schema `file`; **exportiert**: `USER_PRESENT`,
  `SIM_STATE_CHANGED` – nicht vom Systemprozess (uid 1000) gesendet, geschützte Broadcasts, Fix 0.8.4) und **4 Beobachter** (`ENABLED_ACCESSIBILITY_SERVICES`,
  `enabled_notification_listeners`, `ADB_ENABLED`, `DEVELOPMENT_SETTINGS_ENABLED`) an, `onDestroy` meldet ab. Jeder
  Empfang wird als `Systemereignis` (eigene Klasse, **keine** Ereignisart) über den `Verteiler` auf den Strang gereicht
  (Zähler, Logtag `VigilSignal`, Leser-Schnittstelle `Signalleser` für Dl. 2/3). **`BILDSCHIRM_AUS` und `ENTSPERRT`
  erzeugen jetzt ihre Ereignisart.**
- **Device-Admin-Rückrufe** (`VigilAdminEmpfaenger`, `VigilDeviceAdminReceiver` erbt, Name unverändert):
  `onPasswordFailed/Succeeded/Changed`, `onSecurityLogsAvailable`, `onNetworkLogsAvailable`,
  `onLockTaskModeEntering/Exiting`, `onEnabled`, `onTransferOwnershipComplete` → nur einreihen.
- **Boot-Abgleich #49** (`BootEmpfaenger` für `BOOT_COMPLETED`/`MY_PACKAGE_REPLACED` → beschleunigte `BootArbeit`):
  9 einzeln abgesicherte Schritte – Daten/Migration, Selbsttest, Selbstschutz (nur wenn `self_protection` im Soll),
  Soll-Abgleich, Boot-Spur-Marke (`waechter/bootspur.json`, Bewertung M5), Vor-Neustart-Sicherheitsprotokoll
  (`retrievePreRebootSecurityLogs` → `waechter/sicherheit_vor_neustart.json`, Auswertung Dl. 2), Takte planen, Kiosk
  (M6), `GESTARTET` (nur nach Neustart). Fehler ⇒ Zustandszeile mit Schritt + Ausfall „Boot-Abgleich“, nächster
  Schritt läuft weiter; am Ende eine Zusammenfassung.
- **Worker-Takte** (`Takte`, `KEEP`, keine Bedingungen): `vigil_6h` (`SechsStundenLauf`: Soll-Abgleich, Kettenprüfung,
  Flutschutz abschließen; Hooks Wächter-Grundlinien Dl. 2/3, Termin-Selbstheilung M5), `vigil_24h` (`TagesLauf`: Hook
  Berechtigungs-Wächter Dl. 3), `vigil_7d` (`WochenLauf`: Hook Wochenbericht M6); geplant beim Prozessstart und im
  Boot-Abgleich.
- **Soll-Abgleich #21** (`:kern/waechter/SollAbgleich` rein + `:laufzeit/takt/Abgleichlauf`): Rücklesen über die
  Maßnahmen, abweichende Soll-IDs (auch fremder Wert, E-52) **nur einschalten** über `Auftrag.Abgleich` (Herkunft
  ABGLEICH), dann `SOLL_ABWEICHUNG` (WARNUNG) mit `ids` und `reparatur`; Rücklesen nicht möglich bzw. „am Gerät an,
  nicht im Soll“ ⇒ **kein Ereignis**, eine Zustandszeile je Änderung; Soll/Gerät nicht lesbar ⇒ Ausfall.
  Eigenschaft **PA1** „Abgleich erzeugt nie Lockerung“ (500 Fälle, mit echtem Pfad).
- **Kettenalarm #22** (`Kettenwaechter`): Bruch ⇒ `PROTOKOLL_BRUCH` (GEFAHR, derselbe Bruch nur einmal), Abbruch ⇒
  Zustandszeile (E-37), nicht prüfbar ⇒ Ausfall WARNUNG (E-35).
- **Wächter-Gesundheit #23** (`:kern/waechter/Gesundheit`, Ablage `waechter/gesundheit.json`): je Wächter letzter
  Lauf, letzter Erfolg, Ausfall-Grund/seit; Ausfall-Meldung (WARNUNG) **einmal je Ausfall**, Rückkehr nur als
  Protokollzeile „wieder in Ordnung“. Wächter bisher: `SOLL_ABGLEICH`, `PROTOKOLLKETTE`, `BOOT_ABGLEICH`, `MELDER`.
- **Melder** (`:laufzeit/melder`, Port `Meldungsport` – vorher `Melder` – in `:kern`): Kanäle `gefahr` (HIGH, Ton),
  `warnungen` (DEFAULT), `bericht` (LOW), alle `VISIBILITY_PRIVATE`; Stufe → Kanal (`Meldekanal.fuer`), **HINWEIS
  postet nie**; öffentliche Fassung nur „Vigil: Gefahr erkannt“/„Vigil: Warnung“; Gruppe je Kanal; Antippen öffnet
  `Meldungen` bzw. bei Ausfall `Waechter/{id}` (Platzhalter-Seiten). Ohne Recht ⇒ Ausfall „Benachrichtigungen“.
  **SelfGrant #61** (`:geraet/Selbstgewaehrung`): `POST_NOTIFICATIONS` als Device Owner selbst gewährt beim Start.
  `LogMelder` entfernt.
- **E-57:** scheitert eine Kachel-Verschärfung, schreibt `Kacheldienst` einen Ausfall-Befund (Protokoll + WARNUNG).
- **Manifest:** `QUERY_ALL_PACKAGES` (E-44, `:app`, `<queries>` in `:geraet` bleibt), `POST_NOTIFICATIONS`,
  `RECEIVE_BOOT_COMPLETED`, `BootEmpfaenger`; **kein** Vordergrunddienst.
- **M3-Befunde:** 1 Bildschirmschutz wird bei jedem Fortsetzen neu gelesen (`BildschirmschutzBereitstellen`), Dialoge
  und Geheimnis-Bereiche folgen ihm; 2 **Route `Nachweis` über Einstellungen → „PIN prüfen“** erreichbar (Begründung:
  echter Nutzen „weiß ich meine PIN noch?“ ohne Änderung, und V-M3-06 bleibt mit Originalweg prüfbar – Entfernen
  hätte den Testweg auf den Forensik-Dialog verbogen); 6 Ziffernblock-Bestätigung einzeilig mit `autoSize`; 7 = E-56
  (Code zuerst, `Nachweisstelle.codeVorpruefen`, Treffer ohne zweite PBKDF2-Runde eingelöst); 8 Klartextnamen statt
  Katalog-IDs (Vorschau, Protokoll), Herkunft/Ergebnis/Typ als Wort, „Schutzänderung“ statt „Änderungspfad“,
  Kachel-Untertitel „erlaubt“; 9/5/11 unten in der Anleitung; 10/12 kein Mangel (E-58); 3/4/13/14 Hinweise ohne Code.
- **Befund 9 (Commit im Build):** `BuildConfig.COMMIT` ist der HEAD **beim Bauen**. Ablauf je Versions-Commit:
  Version setzen → `assembleDebug` → committen. Die APK trägt dann den **Vorgänger**-Hash des Versions-Commits –
  so gewollt; für einen Bericht zählt der Hash in „Info“ zusammen mit versionCode. (Eine saubere Lösung folgt mit dem
  Release-Skript in M7.)
- Konsist +4: Erzeuger-Regel für `GESTARTET`, `BILDSCHIRM_AUS`, `ENTSPERRT`, `SOLL_ABWEICHUNG`, `PROTOKOLL_BRUCH`
  eingeschaltet (Rest `@Disabled` mit Liste `OFFEN`, Listen decken genau 30 Arten), kein Vordergrunddienst (E-4),
  `NotificationChannel(` nur in `laufzeit/melder/Kanaele.kt`.
- Tests: +27 (gesamt **518 Unit-Tests + 31 Konsist-Tests**, 1 abgeschaltet). Zeilen `main`: `:laufzeit` 1 247 (vorher
  200), `:kern` 5 131, `:daten` 1 556, `:geraet` 1 246, `:app` 891, `:ui` 4 980, `:design` 1 127.

### M4 Durchlauf 2 (Wächter K-B #1–#11, #24; E-60…E-62) – 08.10.2026

- **Entscheidungen E-60…E-62** im Plan. **E-60:** HINWEIS mit Reaktion nur `MELDEN` wird **nur gezählt**
  (`kern/ereignis/Zaehlregel`, `Verarbeitung.Gezaehlt`, Zähler im Ereignisstand, bootübergreifend; keine Protokoll-
  und keine Reaktionszeile), Eigenschaft **PE-Z**. Betrifft `BILDSCHIRM_AUS`, `ENTSPERRT`, `GESTARTET`, aber auch
  `ADB_AN` vor der Einführung und Sicherheitsprotokoll-Hinweise (ADB-Shell, fremde Verwaltung). **E-61:**
  `kern/waechter/Kettenmerkmal` – Prozessstart (`Dienste.startroutine`) und 6-h-Lauf setzen dieselbe Bruch-Marke.
  **E-62:** bestätigt, wie Dl. 1 umgesetzt.
- **Schablone Wächter** (`:kern/waechter`): Port `WaechterLeser<B>` (null = Ausfall), `Element` (Schlüssel, Name,
  Paket, fremd), `Grundlinie`/`Grundlinien` + Port `Grundlinienablage` (`:daten/GrundlinienSpeicher`,
  `waechter/grundlinien.json`), **`MengenBewerter`** (erster Lauf = Grundlinie ohne Ereignis, Zustand „Grundlinie
  gesetzt“; fremder Neuzugang ⇒ genau ein Ereignis, danach „gemeldet“; Wegfall ⇒ Zustand; nicht-fremd still;
  Eigenschaften **PW1–PW3**), `Mengenwaechter` (Grundlinie vor den Ereignissen gespeichert; Gesundheit je Lauf),
  `AdbWaechter`, `Sicherheitslogwaechter`; „übernehmen“ = Grundlinie := Ist, in `src/main` nur über
  `Dienste.grundlinieUebernehmen` mit `Nachweisstelle.mitPin` (E-49; Oberfläche Dl. 4).
- **Wächter** (Leser `:waechter`, nur lesend; Bewerter `:kern`; Auslöser `:laufzeit/waechter/Waechterbereich`):

  | # | Wächter | Leser | Ereignis/Stufe | Auslöser |
  |---|---|---|---|---|
  | 1 | `BEDIENUNGSHILFEN` | `ENABLED_ACCESSIBILITY_SERVICES` (Komponenten) | `BEDIENUNGSHILFE_NEU` GEFAHR | Beobachter, Dienststart, 6 h |
  | 2 | `BENACHRICHTIGUNGSZUGRIFF` | `enabled_notification_listeners` (Pakete) | `ZUGRIFF_NEU` GEFAHR | Beobachter, Dienststart, 6 h |
  | 3 | `GERAETEADMINS` | `DPM.getActiveAdmins` (ohne Vigil/System) | `GERAETEADMIN_NEU` GEFAHR | Bildschirm an, Dienststart, 6 h |
  | 4 | `AUTOFILL` | `AutofillManager`, Rückfall `autofill_service`; `DISALLOW_AUTOFILL` ⇒ keiner | `AUTOFILL_NEU` WARNUNG | Beobachter (neu), Bildschirm an, Dienststart, 6 h |
  | 5 | `OVERLAY` | AppOps `SYSTEM_ALERT_WINDOW` je installierter App | `OVERLAY_NEU` WARNUNG | AppOps-Beobachter (neu), Pakete, Dienststart, 6 h |
  | 6 | `INSTALL_ERLAUBNIS` | AppOps `android:request_install_packages` je App | `APP_AUFFAELLIG` WARNUNG („darf unbekannte Apps installieren“) | Pakete, Dienststart, 6 h |
  | 7 | `ADB` | `ADB_ENABLED`, `DEVELOPMENT_SETTINGS_ENABLED` | `ADB_AN` HINWEIS vor / GEFAHR nach der Einführung, je Phase einmal; `debugging` im Soll ⇒ Soll-Abgleich | Beobachter, Dienststart, 6 h |
  | 8 | `NUTZER_CA` | `DPM.getInstalledCaCerts` (Nutzer-Store) → SHA-256, CN | `NUTZER_CA_NEU` GEFAHR | 6 h, Dienststart, `TAG_CERT_AUTHORITY_INSTALLED` |
  | 9 | `SICHERHEITSPROTOKOLL` | `:geraet/Sicherheitsprotokolle.laufend` (`retrieveSecurityLogs`), Ablage `waechter/sicherheitsprotokoll.json` (≤ 2 000) | `SICHERHEITSPROTOKOLL`, Stufe aus der Tabelle | `onSecurityLogsAvailable`, 6 h, Dienststart |
  | 10 | (dasselbe) | `retrievePreRebootSecurityLogs` im Boot-Schritt, ohne schon Gesichertes | wie #9, `herkunft: vor Neustart` | Boot-Abgleich |
  | 11 | `STANDARD_APPS` | Intent-Auflösung wie Warden (SMS über `Telephony.Sms`) für SMS/Telefon/Browser/Assistent/Startbildschirm | `STANDARD_APP_GEAENDERT` WARNUNG | Bildschirm an, Pakete entfernt, Dienststart, 6 h |

  „Fremd“ = nicht System (`FLAG_SYSTEM`/`FLAG_UPDATED_SYSTEM_APP`), nicht Vigil, nicht in der Eingabe-Freigabe
  (Einstellungen); ein unbekanntes Paket gilt als fremd. **Tag → Stufe-Tabelle** (`kern/waechter/Sicherheitsprotokoll`):
  46 Tags (Namen aus Warden `TAG_NAMES`, Nummern SDK 37, `SicherheitstagSdkTest`), Bewertung = Warden
  `SecurityLogAlarm.einordnen` 1:1 (kritisch = GEFAHR): GEFAHR `LOGGING_STOPPED`, `KEY_INTEGRITY_VIOLATION`,
  `CRYPTO_SELF_TEST_COMPLETED`=0; WARNUNG `CERT_AUTHORITY_INSTALLED` (+ #8), `USER_RESTRICTION_REMOVED` fremd,
  `PASSWORD_CHANGED`=0, `BACKUP_SERVICE_TOGGLED` fremd, `LOG_BUFFER_SIZE_CRITICAL`, `WIPE_FAILURE`; `OS_STARTUP` nicht
  green/enforcing = **Zustand** (einmal je Zustand); HINWEIS ADB-Shell (einmal je Boot) und 10 Richtlinien-Tags einer
  fremden Verwaltung; alle übrigen (Fehlversuche → M5, `OS_SHUTDOWN` → Boot-Spur M5, Schlüssel, Medien, Pakete …) kein
  Alarm. Ohne `security_logging` im Soll: Zustand „aus“ (einmal), kein Ausfall. Rohkennungen (Verwaltungspaket,
  Restriktion, CA-Inhaber) nur im Detail.
- **#24 FrischePin:** `Fremddienststand` liest die Grundlinien von #1, #2, #4 (`fremdAktiv` des letzten Laufs) –
  fremder Dienst ⇒ Einmal-Token (E-31); ohne Grundlinie Live-Abfrage, unlesbar = aktiv.
- **Melder-Klartexte** (`kern/ereignis/Meldetexte`): Titel, Text mit App-Namen, „Was tun“, Detail (Paket, Komponente,
  Fingerabdruck, IDs) für alle Arten der Wächter #1–#11 sowie `SOLL_ABWEICHUNG`/`PROTOKOLL_BRUCH`; übrige Arten
  allgemein bis Dl. 3/M5. Benachrichtigungsnummer je Sache **und Stufe** (Dl.-1-Befund 1: eine Warnung ersetzt keine
  Gefahr-Meldung mehr).
- **Anker:** 3 Empfänger, **6 Beobachter** (neu `autofill_service` und AppOps `SYSTEM_ALERT_WINDOW` über
  `startWatchingMode` – ohne `WATCH_APPOPS` meldet Android womöglich nur eigene Änderungen [Wissen, ungeprüft]; Pakete,
  Dienststart und 6-h-Lauf holen nach). Dienststart (Prozessstart) lässt alle Wächter einmal laufen; der 6-h-Lauf
  meldet `Wächter n gelaufen, m Ereignisse, k Ausfall`.
- **Konsist** +3: „`:waechter` setzt nie“, „jeder Leser in `Dienste` verdrahtet“, „Tag-Tabelle hat jeden Warden-Tag“
  (Testdaten aus Warden); Erzeuger-Regel jetzt für **15 Arten** (Importzeilen zählen nicht mehr), `OFFEN` = 15
  (K-B #17–#20 in Dl. 3, K-C in M5); Ausnahme `WIPE_FAILURE` (beobachteter Tag) in „kein Modell kennt Löschen“.
- Tests: gesamt **578** (544 Unit + 34 Konsist, 1 abgeschaltet); neu u. a. PE-Z, PW1–PW3, Mengen-/ADB-/
  Sicherheitsprotokoll-Wächter, Tag-Tabelle, Meldetexte, Einmal-Token mit Wächterzustand, Robolectric-Leser #1/#2/#7.
  Zeilen `main`: `:waechter` 322 (vorher 0), `:kern` 6 068, `:laufzeit` 1 348, `:daten` 1 668, `:geraet` 1 277,
  `:app` 1 025.

### M4 Durchlauf 3 (Wächter K-B #12–#20, E-63…E-65) – 08.10.2026

- **Entscheidungen E-63…E-65** im Plan. **E-63:** nur die Zustandswechsel `BILDSCHIRM_AUS`, `ENTSPERRT`, `GESTARTET`
  werden gezählt (`Zaehlregel.ZUSTANDSWECHSEL`); alle **Wächter-Hinweise** (`ADB_AN` vor der Einführung,
  Sicherheitsprotokoll-Hinweise, `KENNUNG_GEAENDERT`, `DATENTRAEGER_*`, `UHR_VERSTELLT` …) laufen durch Protokoll und
  Flutschutz, ohne Benachrichtigung; der Wochenbericht nennt die Zählerstände (`Wochenbericht.gezaehlt`, Kurzzeile
  „ · gezählt …“). **E-64:** AppOps-Beobachter ist Zugabe (laut Emulatortest Dl. 2 live auch für fremde Änderungen),
  verbindlich bleibt die Nachholung. **E-65:** `Massnahmentabelle.idFuerRestriktion` (17 Restriktionen +
  `no_config_location` → `location_enforce`), `Dienste.restriktionslage` für das Sicherheitsprotokoll (B-A).
- **Aufträge an Apps im einen Änderungspfad** (`kern/modell/Auftrag.Appauftrag`, `kern/aenderung/Paketpfad`):
  `Auftrag.Pakete(pakete, pausieren, herkunft)`, `Auftrag.Rechte(paket, rechte?, entziehen, herkunft)`,
  `Auftrag.Vertrauen(paket, vertraut, herkunft)`. Herkunft: nur OBERFLAECHE lockert (Freigeben, Rechte zurückgeben,
  Vertrauen – immer mit **frischem Nachweis** für genau diesen Auftrag), REAKTION nur verschärfend, KACHEL ⇒
  `KACHEL_NUR_IN_APP`, ABGLEICH/UEBERNAHME nie; jede Verschärfung: Selbsttest bestanden, dann **L3**
  (`PaketeSperren`, unlesbare Fakten ⇒ `FAKTEN_UNLESBAR`); Kopfzeile vor der Wirkung, je Paket eine Schrittzeile
  (`an` = verschärfend). Ports `Paketgeraet` (`:geraet/Pakete`: `setPackagesSuspended`, `setPermissionGrantState`
  **DENIED/DEFAULT, nie GRANTED**) und `Appablage` (`:daten/AppSpeicher`, `zustand/apps.json`: freigegeben,
  vertraut, von Vigil pausiert, entzogene Rechte). Die Reaktionen `PAKETE_PAUSIEREN`/`RECHTE_ENTZIEHEN` laufen jetzt
  ebenfalls über den Pfad (`Reaktionsgeraet` ohne Paketmethoden).
- **Wächter** (Leser `:waechter`, Bewerter `:kern/waechter/Appwaechter.kt` + `Systemwaechter.kt`, Auslöser
  `Waechterbereich`):

  | # | Wächter | Leser | Bewerter / Ereignis | Auslöser | Reaktion |
  |---|---|---|---|---|---|
  | 12 | `ZERO_TRUST` (nur mit `app_allowlist_suspension` im Soll) | `AppLeser` (alle Pakete, `MATCH_UNINSTALLED_PACKAGES`) | Grundlinie = Pakete beim Einschalten (nie rückwirkend); neue Nicht-System-App außer Vigil, freigegeben, vertraut, SMS-/Telefon-/Startbildschirm-Inhaber ⇒ pausieren; **kein Ereignis** | `PACKAGE_ADDED` (zuerst), Dienststart (=Boot), 6 h; aus ⇒ Grundlinie verworfen | `Auftrag.Pakete(pausieren, REAKTION)` → L3; Mitteilung WARNUNG „Neue App pausiert: ‹Label›“ mit Knopf „Freigeben“ (Ziel `Apps`) |
  | 13/14 | `APP_PRUEFUNG` | `AppLeser`: Quelle (`getInstallSourceInfo`: Installer/Update-Eigentümer, `packageSource`), Startsymbol, Bedienungshilfe, Overlay, Admin, Install-Erlaubnis angefordert, gefährliche Rechte angefordert/gewährt | `AppBewerter` (System nie, vertraut nie); `APP_AUFFAELLIG` WARNUNG je App und **neuer** Befundmenge (Merkmal `g=…|r=…` in der Grundlinie); „neue gefährliche Rechte nach Update“ = Diff der angeforderten Rechte | `PACKAGE_ADDED/REPLACED/REMOVED`, Dienststart, 6 h | Meldung |
  | 15 | `BERECHTIGUNGEN` (nur mit `permission_guard` im Soll) | `AppLeser` | verdächtig (bleibender Befund), nicht vertraut, gewährte gefährliche Rechte | **24-h-Lauf** (`Laufzeit.tagesLauf`), Paket-Signale | `Auftrag.Rechte(entziehen, REAKTION)` → L3 → DENIED; Mitteilung WARNUNG „Rechte entzogen“; kein Einfrieren (E-25) |
  | 16 | `AUTO_REVOKE` | `AutoRevokeLeser` | **Zustand** nur bei Änderung; kein Ereignis, kein Ausfall | 24 h, Dienststart | – |
  | 17 | `KENNUNGEN` | `KennungenLeser`: `device_name`, Bluetooth-Name/-Sichtbarkeit, `private_dns_mode`/`_specifier`, `captive_portal_mode` | Grundlinie (Namen gekürzt + Prüfwert, nie Klartext); `KENNUNG_GEAENDERT` HINWEIS je geänderter Kennung (Alt → Neu) | 4 Settings-Beobachter (Signal `KENNUNG`), Bildschirm an, Dienststart, 6 h | protokolliert (E-63) |
  | 18 | `KONTEN` | `KontenLeser` (`AccountManager`, DO ohne `GET_ACCOUNTS`) | `KONTO_GEAENDERT`: hinzu WARNUNG; Google weg GEFAHR nur mit `frp_policy` im Soll, sonst WARNUNG; anderes weg HINWEIS; ein Ereignis je Richtung; Grundlinie mit Prüfwert + „typ (k…@domain)“ | `OnAccountsUpdateListener` (Signal `KONTEN`), Dienststart, 6 h | Meldung |
  | 19 | `DATENTRAEGER` | `DatentraegerLeser` (`storageVolumes` entnehmbar+eingehängt, `isDeviceLocked`) | `DATENTRAEGER_EIN` HINWEIS (gesperrt WARNUNG), `DATENTRAEGER_AUS` HINWEIS; `usb_otg` im Soll ⇒ zusätzlich `SOLL_ABWEICHUNG` + Soll-Abgleich | `StorageVolumeCallback`, `MEDIA_MOUNTED/EJECT`, Dienststart, 6 h | Meldung ab WARNUNG |
  | 20 | `UHR` | `UhrLeser` (Wand, Lauf, `BOOT_COUNT`, `currentNetworkTimeClock`) | `UhrBewerter` = Warden `ClockWatch` 1:1 (Schwelle 2 min, Warnung ab 5 min zurück ohne Netzzeit, nach Neustart > 5 min vor der Marke); `UHR_VERSTELLT` HINWEIS/WARNUNG; **Hochwassermarke** + Bezug in `waechter/uhr.json` (Port `Uhrablage`) ⇒ `Fakten.jetztWandMs` | `TIME_CHANGED`, `TIMEZONE_CHANGED`, Dienststart, 6 h | Meldung ab WARNUNG |

- **#16-Ergebnis (E-17): nicht sauber lesbar.** Der globale Schalter „Rechte ungenutzter Apps zurücknehmen“ liegt in
  `DeviceConfig` (Namensraum `permissions`) und ist nur mit `READ_DEVICE_CONFIG` lesbar [Wissen];
  `isAutoRevokeWhitelisted(paket)` verlangt für fremde Pakete die Installer-Rolle. Lesbar ist nur Vigils eigene Ausnahme
  (`isAutoRevokeWhitelisted()`). Zustand: „Rechte ungenutzter Apps zurücknehmen: nicht lesbar (…); Vigil selbst: …“.
- **Melder:** `Mitteilung` (Port `Meldungsport.mitteilen`) für Wächter-Reaktionen ohne Ereignisart, mit Knopf
  (`Meldeziel.APPS`); Klartexte für `APP_AUFFAELLIG` (allgemein), `KENNUNG_GEAENDERT`, `KONTO_GEAENDERT` (hinzu/weg),
  `DATENTRAEGER_EIN/AUS`, `UHR_VERSTELLT`.
- **Anker:** 3 Empfänger, **12 Beobachter** (+4 Kennungs-Settings, `OnAccountsUpdateListener`,
  `StorageVolumeCallback`); neue Signale `KENNUNG`, `KONTEN`. `Waechterbereich.alle()` ohne die täglichen Wächter
  (`TAEGLICH` = #15, #16), `taeglich()` im 24-h-Lauf; Paket-Signale lösen Zero-Trust **zuerst** aus.
- **`:testapk`** (neues Modul, hängt von nichts ab, `pruefeModulgraph` kennt es): `de.ble1st.vigil.testapp`, Activity =
  `android.app.Activity` (kein Code), ein gefährliches Recht `CAMERA`; APK
  `testapk/build/outputs/apk/debug/testapk-debug.apk` (Debug-Schlüssel). Installations-Probe für V-M4-08, #13, #15.
- **Konsist** +2: „Sensorrechte nie GRANTED“ (`PERMISSION_GRANT_STATE_GRANTED` nur in der Selbstgewährung von
  `POST_NOTIFICATIONS`, dort kein Sensorrecht), „Pakete nur über den Änderungspfad“ (`setPackagesSuspended`/
  `setPermissionGrantState` nur in `AndroidDpmZugriff`/`Selbstgewaehrung`, `.pausieren(`/`.rechte(`/`.rechtSetzen(`
  nur in `Paketpfad`/`Pakete`); Erzeuger-Regel jetzt für **20 Arten** (alle K-B), `OFFEN` = 10 (nur K-C, M5).
- Tests: gesamt **609** (573 Unit + 36 Konsist, 1 abgeschaltet); neu u. a. **PZ1** (Zero-Trust pausiert nie ein
  kritisches Paket, echter Pfad), **PZ2** (Freigabe nie ohne frisches Token, alle Herkünfte/Nachweisarten/fremder
  Dienst), **PP1** (Berechtigungs-Wächter erteilt nie), **PU1** (Uhr: Sprung unter der Schwelle kein Ereignis, Marke
  monoton), Wächter-/Pfad-Tests #12–#20, Robolectric-Leser (`SystemleserTest`), Speicher (`AppSpeicher`, Uhr-Bezug),
  E-65-Tabelle, `Pakete` DENIED/DEFAULT. Zeilen `main`: `:waechter` 551, `:kern` 7 400, `:laufzeit` 1 445,
  `:geraet` 1 370, `:daten` 1 746, `:app` 1 117.

### M4 Durchlauf 4 (Seiten, Simulator, Befunde, E-66…E-70) – Version 0.5.0 – 08.10.2026

- **Entscheidungen E-66…E-70** im Plan: Zero-Trust nie rückwirkend (E-66, bestätigt), `BLUETOOTH_CONNECT` als Device
  Owner selbst gewährt, nie `BLUETOOTH_SCAN` (E-67), keine Reaktionszeile „MELDEN übersprungen (Hinweis)“ (E-68),
  `:testapk` = 11. Modul (E-69, Plan §2.1), Gesamtlauf nach Einführung und Stufenwechsel (E-70).
- **Seiten** (`:ui`, je ein ViewModel, Abhängigkeits-Interfaces `WaechterAbhaengigkeiten`, `AppsAbhaengigkeiten`,
  `EingabeAbhaengigkeiten`, `SicherheitsprotokollAbhaengigkeiten`; `:app/Seitenlagen` liest auf dem Strang):
  - **Wächter** (`Waechter`): K-B #1–#20 und Abläufe (#21–#23, Boot), je Zeile **Zustand** als Badge mit Wort („in
    Ordnung (n bekannt)“, „n gemeldet, nicht übernommen“ – ADB GEFAHR, sonst WARNUNG –, „noch keine Grundlinie“, „aus
    (nicht im Soll)“) und **getrennt** die Prüfung (#23): „Prüfung: zuletzt … · letzter Erfolg …“ bzw. Badge **Ausfall**
    mit Grund und „seit“. M5-Wächter als „… – kommt“ ausgegraut. „Jetzt prüfen“ = Gesamtlauf (`Dienste.gesamtlauf`).
  - **Wächter-Detail** (`Waechter/{id}`): Beschreibung, Zustand + Prüfung, Grundlinie (höchstens 15, Name und Kennung,
    gemeldete zuerst), letzte 10 Ereignisse/Zustände aus dem Protokoll, „Grundlinie übernehmen (mit PIN)“ nur bei
    Mengen-Wächtern (#1–#6, #8, #11) über `Nachweisfluss.mitPin` → `Dienste.grundlinieUebernehmen` (frische PIN im
    selben Vorgang, ohne Code/Biometrie).
  - **Meldungen**: Ereignisse ab WARNUNG aus dem Protokoll, neueste zuerst, Filter Gefahr/Warnung, Detail-Dialog (Was
    ist passiert, Was tun, Detaildaten), „Neu: …“ bis gelesen; **gelesen nur lokal** (`zustand/oberflaeche.json`,
    höchstens 2 000 Laufnummern; das Protokoll bleibt unberührt).
  - **Apps**: Dritt-Apps (ohne System und Vigil) mit Status (pausiert/auffällig/vertraut/freigegeben/unauffällig) und
    Befunden; App-Detail (Paket, Quelle mit Installer, Befunde, gefährliche Rechte angefordert/gewährt/von Vigil
    entzogen) mit **Freigeben** (nur von Vigil pausierte), **Vertrauen geben/entziehen**, **Rechte zurückgeben** (nur
    von Vigil entzogene **ohne** Sensorrechte; Sensorrechte nur als Hinweis „erteile sie selbst“) – je ein Auftrag mit
    Herkunft OBERFLAECHE durch den Pfad, der frische Nachweis gilt nur für genau diesen Auftrag. Zero-Trust aus ⇒
    Hinweisband. Weg: Schutz → Apps.
  - **Eingabe**: installierte Tastaturen und Bedienungshilfen; System (`FLAG_SYSTEM`/`FLAG_UPDATED_SYSTEM_APP`)
    „System – immer erlaubt“ ohne Schalter, Dritt-Dienste schaltbar (frische PIN, speichern; bei aktiver
    `accessibility_ime_allowlist` danach `Auftrag.Einzeln` über den Pfad, wie die Maßnahmenwerte; Verweigerung ⇒ Wert
    zurück). L4 sichtbar: aktive Dritt-Tastatur nicht freigegeben ⇒ Band „Prüfstelle L4: …“ mit „was tun“, ebenso ohne
    System-Tastatur. Weg: Schutz → Eingabe.
  - **Sicherheitsprotokoll**: gesicherte Einträge (`SicherheitsprotokollSpeicher`) neueste zuerst mit Stufe (Tag →
    Stufe-Tabelle), Tag-Titel, Zeit, Daten (antippen), Herkunft „vor Neustart“ (aus der Vor-Neustart-Ablage); Filter
    Alle/Gefahr/Warnung/Hinweis/Ohne Alarm; ohne `security_logging` im Soll Band „aus (nicht im Soll)“ mit Weg zur
    Richtlinie. Weg: Protokoll → Sicherheitsprotokoll.
- **Deep-Link:** Melder-Ziele `Meldungen`, `Waechter/{id}` (Ausfall) und jetzt auch `Apps` (Mitteilungen „Neue App
  pausiert“/„Rechte entzogen“) öffnen die Seite (`VigilNavigation`, `MainActivity` mit `Meldeziel.EXTRA`).
- **E-55:** Neustart-Kachel: frische PIN **oder** Class-3-Biometrie (`Nachweisfluss.mitPinOderBiometrie`,
  `Bedienung.neustartMitBiometrie`: Krypto-Probe und Neustart-Weg in einem Strang-Schritt), kein Code.
- **E-70:** `Gesamtlauf` – nach „Einführung abschließen“ (Erfolg) und nach jedem ausgeführten `Auftrag.Wahl` reiht
  `Dienste.gesamtlaufEinreihen` den Wächter-Gesamtlauf ein (Log `Vigil: Gesamtlauf (…): n Wächter, …`).
- **Befunde:** D1-4 Anleitung (`dumpsys notification` statt `list_channels`, `hasBound=true`); D2-3 = E-70; D2-4
  OS_STARTUP mit leerem Prüfzustand ⇒ „unbekannt“; D2-5 jedes Boot-Schrittergebnis als Logzeile `VigilTakt: Boot-Schritt
  …` und das Vor-Neustart-Ergebnis als Zustandszeile „Vor-Neustart-Sicherheitsprotokoll: …“; D2-6 siehe unten; D2-7
  Debug-Übernahme schreibt „Grundlinie übernommen (Debug, ohne PIN)“.
- **D2-6 `dhcp_hostname` nach dem Neustart [Einschätzung]:** Der Abgleich las „aus“ und die Reparatur sofort danach
  „an“ – die Restriktion war also gespeichert, nur das **Rücklesen kurz nach dem Start** lieferte über den Rückruf von
  `querySendDhcpHostnameRestriction` den Vorgabewert 0 (der WLAN-Dienst lädt seine gespeicherten Einstellungen
  asynchron nach dem Start). Lösung `laufzeit/takt/Nachlesen`: für asynchron rückgelesene IDs (nur `dhcp_hostname`)
  wird ein „aus“ bis zu 2× nach je 3 s neu gelesen (an ⇒ in Ordnung, unlesbar ⇒ nur Zustand); bleibt es **innerhalb
  10 min nach dem Start** „aus“, zieht der Abgleich es über den Pfad nach (nur Einschalten) und schreibt nur die
  Zustandszeile „kurz nach dem Start „aus“ gelesen (Rücklesen asynchron), ohne Meldung nachgezogen: dhcp_hostname“ –
  **kein** `SOLL_ABWEICHUNG`. Außerhalb der Frist bleibt es eine echte Abweichung. Am Core-M6 prüfen.
- **E-67:** `Selbstgewaehrung.bluetooth()` beim Start (Log `Bluetooth-Recht selbst gewährt (E-67): true`), Manifest
  `:laufzeit` mit `BLUETOOTH_CONNECT`.
- **Debug-Simulator** (`app/src/debug`, Seite „Simulator (Debug)“ unter Einstellungen ganz unten): 17 Knöpfe, je K-B-
  Ereignisart außer den nur gezählten Zustandswechseln (`BILDSCHIRM_AUS`, `ENTSPERRT`, `GESTARTET` – echt auslösbar).
  Jeder Fall läuft auf dem Strang **durch den echten Bewerter** und die echte Pipeline (Entprellung, Flutschutz,
  Protokoll, Reaktion, Melder); Mengen-/ADB-/Kennungen-Wächter laufen gegen eine **Kopie** der Grundlinie mit eigener
  Gesundheit (echte Grundlinien und Gesundheit bleiben). Fälle: Mengen-Wächter mit synthetischem fremdem Element
  „Vigil-Simulator“ (`de.ble1st.vigil.simulator`, CA „CN=Vigil Simulator-CA“, Rolle Browser), ADB an (Phase laut
  Einführung), Sicherheitsprotokoll `LOGGING_STOPPED` (wird gesichert, Herkunft „Simulator“), Gerätename
  „Vigil-Simulator“, Konto/Datenträger/Uhr wie `konto_test`/`datentraeger_test`/`uhr_test` (−2 h), Soll-Abweichung (echter
  `Abgleichlauf`, eine gesetzte Soll-ID – bevorzugt `usb_file_transfer` – wird als „aus“ gelesen, Reparatur über den
  echten Pfad), Kettenbruch (echter `Kettenwaechter` mit synthetischem `Bruch(0, Simulator)`, eigene Gesundheit).
  Ergebnis je Knopf auf der Seite und im Logcat (`VigilDebug: simulator <ART> (Standard …, Kanal …): …` und `simulator
  eingespeist <ART> stufe=… kanal=…: protokolliert|entprellt (60 s)|Flutschutz…`). In `src/main` steht nur die neutrale
  `Zusatzseite`; `src/release/Debugseiten` liefert eine leere Liste.
- **Release ohne Simulator** (geprüft): `assembleRelease` baut **ohne** Keystore (kein `signingConfig`, R8 an) ⇒
  `app/build/outputs/apk/release/app-release-unsigned.apk`; `apkanalyzer dex packages <apk> | grep -ci simulat` ⇒ `0`,
  kein Paket `de.ble1st.vigil.debug` im Release-Dex, `unzip -p <apk> 'classes*.dex' | grep -ac Simulator` ⇒ `0`;
  Gegenprobe Debug-APK: `de.ble1st.vigil.debug.Simulator` vorhanden.
- Konsist +2: „Simulator nur im Debug-Build“ (Bezeichner `Simulator…` nur in `app/src/debug`), „Erzeuger-Regel K-B
  vollständig und Simulator deckt K-B ab“ (20 K-B-Arten in `ERZEUGT`, keine in `OFFEN`, jeder K-B-Fall außer den
  Zustandswechseln in `Simulator.kt`); „Sensorrechte nie GRANTED“ prüft auch `BLUETOOTH_SCAN`.
- Tests: gesamt **640** (602 Unit + 38 Konsist, 1 abgeschaltet); neu u. a. `M4SeitenTest` 12 (Zustand ≠ Ausfall,
  Jetzt prüfen, Übernehmen nur mit PIN, Meldungen/gelesen lokal, Freigeben/Rechte/Vertrauen als Auftrag, Eingabe mit
  Auftrag, L4, Sicherheitsprotokoll-Filter, E-55 Biometrie/gescheiterte Probe), `M4ComposeTest` 5 (Ausfall getrennt
  vom Zustand sichtbar, Sensorrecht ohne Knopf, Zero-Trust-Band, System-IME nicht abschaltbar), Roborazzi `waechter`,
  `waechter_detail`, `meldungen`, `apps`, `app_detail`, `eingabe`, `sicherheitsprotokoll` hell/dunkel,
  `GesamtlaufTest` 2 (E-70), Nachlesen (D2-6), Vor-Neustart-Zeile (D2-5), OS_STARTUP (D2-4), E-68.
  Zeilen `main`: `:ui` 6 614, `:kern` 7 414, `:laufzeit` 1 544, `:app` 1 319 (+ `src/debug` 1 255), `:daten` 1 761,
  `:geraet` 1 386, `:waechter` 552, `:design` 1 127.
- **Platzhalter-Routen** (noch ohne Seite, 7): M5 `Reaktionen`, `Automatik`; M6 `Kiosk`, `Wochenbericht`, `Export`,
  `ExportPruefen`; M7 `Update`.

### M5 Durchlauf 1 (USB, Diebstahl-Sperre, Alarme, Neustarts; E-71…E-75) – 08.10.2026

- **Entscheidungen E-71…E-75** im Plan, **D3-Befunde umgesetzt:** E-71 Restriktions-Rücknahme (Sicherheitsprotokoll
  B-A) nennt im Detail „Richtlinie: ‹Klartext› (‹Katalog-ID›) · Android-Schlüssel: no_…“ (ohne ID „keine
  Vigil-Richtlinie“); E-72 der Einmal-Schlüssel `sys:<boot>:<schlüssel>` wird erst verbraucht, wenn die Pipeline das
  Ereignis **nicht** entprellt hat (`Waechterumgebung.durch`); E-73 „Rechte entziehen“ nagelt bei verdächtigen Apps
  auch **nie erteilte** gefährliche Rechte als DENIED fest (`Pakete.rechte`, Berechtigungs-Wächter nach „offen“ =
  angefordert/gewährt minus `entzogen`), an **vertrauten** Apps verweigert der Pfad jeden Entzug; E-74 Kennungen
  „nicht gesetzt“ = leer („nicht gesetzt“ in der Anzeige), „nicht lesbar“ nur bei Ausnahme; E-75 nur Vermerk (M9).
- **Schablone Automat** (`:kern/automatik`, rein): Eingänge `BildschirmAus/An`, `Entsperrt`, `UsbZustand(daten =
  verbunden ∧ konfiguriert, Zubehör-Modus, Sticky-Anfang)`, `UsbPruefen` (nach 3 s), `UsbAngesteckt`, `Alarm(art)`,
  `Boot`, `Zeitwechsel`, `NeustartAusgeblieben`; Lage (Soll, Keyguard gesperrt, AFU, Anruf, Laufzeit/Wand/Boot,
  Automatik-Werte, Besitzlisten, Termine, Zubehör-Liste, verbundene USB-Kennungen, `canUsbDataSignalingBeDisabled`,
  nächster täglicher Termin); Befehle `Laufzeit`, `Neustart`, `Ereignis`, `Planen`, `Absagen`, `Warten`, `Merken`,
  `Zeile`. **Ausführer** `:laufzeit/automatik/AutomatikAusfuehrer` (Signalleser am Verteiler, Alarm-Empfänger,
  Boot-Schritt „Takte planen“, Dienststart) – keine Logik außer Signal → Eingang; Gesundheit je Automat
  (`Waechter.USB_AUTOSPERRE`, `USB_FORENSIK`, `DIEBSTAHL_SPERRE`, `INAKTIVITAET`, `TAEGLICHER_NEUSTART`, `TERMINE`;
  auf der Wächter-Seite noch nicht, Seite Automatik in Dl. 4).

  | # | Automat | Eingänge | Ausgänge | Persistenz |
  |---|---|---|---|---|
  | 25 | `Sperrautomaten.USB` (`usb_autolock_on_screen_off`) | Bildschirm aus ⇒ setzen; Entsperrt bzw. Bildschirm an **ohne** Sperrbildschirm ⇒ Eigenes zurück; Boot: gesperrt ⇒ setzen, sonst zurück | `Auftrag.Laufzeit(usb_autosperre, {usb_file_transfer [+ usb_data_signaling]})` | `zustand/besitz.json` |
  | 26 | Zubehör-Liste (Teil von #27) | `USB_DEVICE/ACCESSORY_ATTACHED` **nur entsperrt** | `Merken` (`vendor:product` bzw. `Hersteller\|Modell`, Name, Zeit; keine Seriennummer; ≤ 50, vertraute bleiben) | `zustand/zubehoer.json` |
  | 27 | `UsbForensik` | `USB_STATE`-Flanke aus → an (Sticky-Anfang nur Grundlinie) bei **gesperrt**, 30-s-Entprellung | Zubehör-Modus sofort, sonst `Warten(3 s)` → `USB_BEI_SPERRE` (GEFAHR; bei verbundenem vertrautem **AOA** nur HINWEIS, W-01: die host-gesendete Kennung hebelt die Reaktion nicht aus) → Reaktionstabelle (Standard `NEUSTART_BFU` nur mit `forensik_schutz`) | Grundlinie im Prozess (wie Warden) |
  | 28 | Forensik-Neustart | Reaktion `NEUSTART_BFU` | `Neustartregel` (nur AFU, 1×/10 min, Anruf ⇒ übersprungen + Zeile); Merker **mit Anlass** vor dem Neustart (#37) | `neustart.json` (DE) |
  | 29 | `Sperrautomaten.DIEBSTAHL` (`lockscreen_lockdown`) | wie #25 | `Auftrag.Laufzeit(diebstahl_sperre, {no_airplane_mode, no_config_location, no_config_wifi, no_config_bluetooth, no_config_tethering})` (Warden-Grundliste; `no_config_tethering` **beendet einen laufenden Hotspot** (AOSP `Tethering`), ohne Wiederherstellung – abschaltbar mit `Einstellwerte.hotspotBeiSperre`; Display aus ohne bestätigte Sperre prüft nach 10 s erneut, V-6; WLAN-Schalter/mobile Daten erst mit Netzweg, Dl. 3) | `zustand/besitz.json` |
  | 30 | `Inaktivitaet` (`inactivity_reboot`) | Entsperrt ⇒ Alarm jetzt + N min (ELAPSED); Boot/Dienststart: gültiger Termin bleibt, sonst neu; Alarm: gesperrt ∧ AFU ∧ kein Anruf ⇒ `Neustart`, Anruf/ausgeblieben ⇒ Folgeversuch 5 min (≤ 3), nicht gesperrt/BFU ⇒ neu planen; zu früher Alarm wirkt nicht | `Planen`/`Neustart`/`Zeile` | `zustand/termine.json` |
  | 31 | `TaeglicherNeustart` (`daily_reboot`, Experte) | Alarm (RTC) ⇒ nächster Tag planen, dann nur gesperrt ∧ AFU ∧ kein Anruf ⇒ `Neustart`, sonst Zeile „ausgelassen … nächster Termin morgen HH:MM“; Boot/Zeitwechsel ⇒ neu planen | `Planen`/`Neustart`/`Zeile` | `zustand/termine.json` |
  | 50 | `Terminheilung` | 6-h-Lauf, Boot-Abgleich, Dienststart, jedes Bildschirm aus/Entsperren | aktiver Alarm ohne `PendingIntent` (`FLAG_NO_CREATE`) oder > 1 h überfällig ⇒ neu planen **mit gespeichertem Zeitpunkt** (nie verschieben); inaktiv ⇒ absagen | `zustand/termine.json` |

- **Lockerung durch Automaten** (`kern/aenderung/Laufzeitpfad`, `Auftrag.Laufzeit`, Herkunft REAKTION, **Soll nie**):
  verschärfen nur, was weder im Soll steht (auch über die Katalog-ID der Restriktion, E-65 `no_config_location` →
  `location_enforce`) noch schon gesetzt ist; die Besitzliste ist **vor** der Wirkung geschrieben (sonst nichts
  gesetzt); Selbsttest fail-closed; aussperr-relevante IDs (`usb_data_signaling` = L1-ADB) prüft die Prüfstelle wie
  eine Reaktion (ohne Dialog ⇒ Rückfrage = Verweigerung). **Lockern nur aus der eigenen Besitzliste** – sonst
  `VERWEIGERT` **ohne Prüfcode** (wie jede Herkunfts-Lockerung seit M1; kein neuer Code). Steht ein eigenes Ziel
  inzwischen im Soll, wird nur der Besitz abgegeben. Erfolg schreibt **keine** Protokollzeile (Warden-Lehre:
  Display-aus/Entsperren verdrängten sonst das Protokoll), Ablehnung und Fehler je eine Kopfzeile.
- **Alarm-Hülle** (`:laufzeit/alarm/Alarme`, einzige `AlarmManager`-Stelle): `INAKTIVITAET` (ELAPSED, Code 4201),
  `TAEGLICHER_NEUSTART` (RTC, 4204), `FUNK_AUS` (4205) und `SIM_FRIST` (4206) **reserviert** (nie geplant);
  `setAndAllowWhileIdle`, eigener `PendingIntent` je Alarm an den nicht exportierten `AlarmEmpfaenger` (reiht nur ein).
  Uhrzeit des täglichen Neustarts in Ortszeit (`Alarme.naechsterTermin`, volle Stunden, Standard 04:00).
- **Neustarts** (#28, #30, #31): einziger Weg bleibt `:geraet/Neustart` mit Anruf-Regel; Automatik über
  `Reaktionen.automatikNeustart(anlass)` (`Neustartregel.automatik`: nur AFU, nie bei Anruf/unlesbar, 1×/10 min),
  Protokollzeilen `AUTOMATIK: NEUSTART_BFU – …`; Merker trägt jetzt den Anlass (Reaktion ‹Art›, von Hand, Automatik).
- **Automatik-Werte** in `Einstellwerte` (`zustand/werte.json`): Inaktivitätsfrist (10/30/60/120/240/**480**/720/1440/
  4320 min, Warden), Neustart-Uhrzeit (volle Stunden, **04:00**), USB-Hardware-Variante (**aus**). Oberfläche Dl. 4.
- **Anker:** `USB_STATE` mit `konfiguriert`, `zubehoer`, Sticky-`anfang`; `USB_DEVICE/ACCESSORY_ATTACHED` mit
  Kennung und Name (`laufzeit/anker/Usbkennung`). `:geraet`: `Laufzeitrestriktionen` (Port `Laufzeitgeraet`),
  `AndroidGeraetezustand.gesperrt()` (Keyguard).
- **Ereignisarten:** `USB_BEI_SPERRE` hat jetzt den Erzeuger `kern/automatik/UsbForensik` (Klartext „USB-Verbindung
  bei gesperrtem Gerät“); `BILDSCHIRM_AUS`/`ENTSPERRT` sind echte Automaten-Eingänge. Erzeugt **21 von 30** (Konsist
  `OFFEN` = 9).
- **Konsist** +2: „`AlarmManager` nur in `laufzeit/alarm`“, „`Auftrag.Laufzeit(` nur aus `kern/automatik`“; Erzeuger-
  Regel um `USB_BEI_SPERRE`; Neustart-Positivliste unverändert (der Ausführer ruft `automatikNeustart`, nie `neustart(`).
- Tests: gesamt **666** (626 Unit + 40 Konsist, 1 abgeschaltet; vorher 640); neu u. a. **PA-U1/PA-D1** (Sperr-Automaten mit echtem
  Pfad: nie Fremdes gelockert, Soll unverändert, Vorgesetztes bleibt, nach ENTSPERRT Besitzlisten leer), **PA-N1**
  (Automatik-Neustart ≤ 1/10 min, nie Anruf, nie BFU, Merker mit Anlass), **PA-I1** (Entsperren plant, Neustart nur
  gesperrt), **PA-F1** (vertrautes AOA ⇒ nur Stufe HINWEIS, OTG/PC nie; W-01), Forensik-Flanke/3 s/Entprellung, Folgeversuche,
  täglich, Selbstheilung (nie verschieben, überfällig), Robolectric `AlarmeTest` (ShadowAlarmManager: ELAPSED/RTC,
  ersetzen, absagen, reservierte nie, Empfänger nicht exportiert, Ortszeit), Speicher (Termine, Zubehör, Merker,
  Werte), E-71/E-72/E-73, Gesamtlauf plant Termine nach Aufträgen. Zeilen `main`: `:kern` 8 361 (vorher 7 414),
  `:laufzeit` 1 943 (1 544), `:daten` 1 876 (1 761), `:geraet` 1 421 (1 386), `:app` 1 398 (1 319; `src/debug` 1 436),
  `:waechter` 560, `:ui` 6 626, `:design` 1 127. versionCode bleibt 5 (bis Dl. 4).

### M5 Durchlauf 2 (Gerät in fremder Hand #32–#37, Notfall-PIN #43; E-76…E-80) – 08.10.2026

- **Entscheidungen E-76…E-80** im Plan (Supervisor): E-76 Laufzeitwirkungen der Automaten als `Auftrag.Laufzeit` im
  einen Pfad (Plan §2.4/§6.4 angepasst), E-77 Erfolg ohne Protokollzeile, nur gezählt, E-78 USB-Hardware-Sperre:
  Wort + PIN beim Einschalten (Seite Automatik **und** Laufzeitpfad zusammen in Dl. 4), E-79 täglicher Neustart 15 min
  verschoben (höchstens 8), E-80 „Vertrauen entziehen“ ohne PIN.
- **Wächter „Gerät in fremder Hand“** (Bewerter rein in `:kern/waechter/Fremdhand.kt` und `Bootspur.kt`, Leser in
  `:waechter`, Auslöser `Waechterbereich`, Wächter-Gesundheit je Wächter, eigener Abschnitt auf der Wächter-Seite):

  | # | Wächter | Auslöser | Ereignis / Stufe | Reaktion (Standard) |
  |---|---|---|---|---|
  | 32 | `FEHLVERSUCHE` (`FehlversuchsWaechter`, Zähler `waechter/fehlversuche.json`, bootübergreifend) | `onPasswordFailed` (Signal `PASSWORT_FALSCH`), `onPasswordSucceeded` setzt zurück | `FEHLVERSUCH` HINWEIS je Fehlversuch (protokolliert, nie gemeldet, E-63); ab der Schwelle (`Einstellwerte.fehlversuchSchwelle`, Warden 3/4/5/7/10, Standard **5**) **genau ein** `FEHLVERSUCHE_SCHWELLE` WARNUNG je Folge (PF-S1) | `NEUSTART_BFU` (nur AFU, 1×/10 min, nie bei Anruf); **nie Löschen** |
  | 33 | `DISPLAYSPERRE` (`SperrLeser`: `isDeviceSecure`, `getPasswordComplexity` – als Device Owner ohne `REQUEST_PASSWORD_COMPLEXITY`) | `onPasswordChanged`, Entsperren (`USER_PRESENT`), Dienststart, 6 h | erster Lauf = Grundlinie **= Ist, auch „unsicher“** (Zustand, kein Ereignis); danach nur bei Verschlechterung: entfernt ⇒ `DISPLAYSPERRE_SCHWAECHER` GEFAHR, Stufe gesunken ⇒ WARNUNG (PD-1); mit `required_password_complexity` im Soll und Stufe darunter zusätzlich `SOLL_ABWEICHUNG` | Melden |
  | 34 | `BIOMETRIE` (Kanarienschlüssel `vigil_kanarie`, `:daten/KanarienSchluessel`: AES, Auth je Vorgang, `setInvalidatedByBiometricEnrollment(true)`; getrennt von `vigil_biometrie`) | Bildschirm an, Dienststart, 6 h | `Cipher.init` ⇒ `KeyPermanentlyInvalidatedException` (oder Schlüssel fehlt) ⇒ `BIOMETRIE_NEU` GEFAHR, Schlüssel neu angelegt (Zustandszeile); ruhender Wächter + neue Biometrie ⇒ ebenso; ohne Class-3-Biometrie **ruht** er (Zustand) | Melden |
  | 35 | `BOOT_SPUR` (`BootLeser`: `BOOT_COUNT`, `isSafeMode`, `no_safe_boot`; Spur `waechter/bootspur.json`) | Boot-Schritt „Boot-Spur“, Dienststart, 6 h – idempotent je `BOOT_COUNT` (PB-1); `ACTION_SHUTDOWN` setzt die Shutdown-Marke (Empfänger hält den Broadcast mit `goAsync`, wartet ≤ 3 s auf den Strang) | Übergang gesehener → jetziger Boot einmal bewertet; Gegenprobe aus `retrievePreRebootSecurityLogs` nur bei neuem Boot (`TAG_OS_SHUTDOWN`, `KEYGUARD_DISMISSED`, `APP_PROCESS_START`) | – |
  | 36 | (dasselbe) | Start **ohne Vigil** dazwischen (Lücke im `BOOT_COUNT`) oder `isSafeMode` | `ABGESICHERTER_START`: Lücke ⇒ WARNUNG („vermutlich“), mit Beleg „entsperrt, Vigil lief nicht“ WARNUNG, `no_safe_boot` gesetzt ⇒ HINWEIS; **`safe_boot` im Soll ⇒ belegter Fall GEFAHR (Soll-Abweichung)** | Melden; **kein Neustart** (E-32, Tabelle) |
  | 37 | (dasselbe) | neuer Boot ohne Lücke, **nicht** von Vigil (Merker-Anlass, PB-2), ohne Shutdown-Marke und ohne `TAG_OS_SHUTDOWN` | `UNERWARTETER_NEUSTART` HINWEIS; mehr als 3 in 24 h WARNUNG | Melden; kein Neustart |

- **#43 Notfall-PIN** (`kern/sicherheit/Nachweisstelle`): eigener Hash (`PinStand.notfall`, `:daten/PinSpeicher` Feld
  `notfall`), gleiche Regeln, **nie gleich der Haupt-PIN** (`NotfallSetzung.GleichHauptPin`; umgekehrt lehnt PIN
  ändern/PIN vergessen eine neue Haupt-PIN gleich der Notfall-PIN ab: `PinMangel.WIE_NOTFALL`). `notfallSetzen`/
  `notfallEntfernen` (Oberfläche in Dl. 4 hinter `mitPin`; jetzt Debug). Erkennung in `pinPruefen` **nur nach einer
  falschen Haupt-PIN** (`notfallPruefen`, zwei PBKDF2-Runden wie jede falsche Eingabe – die Laufzeit verrät nichts):
  Antwort **wie „falsch“** (zählt in der Bremse), Ereignis `NOTFALL_PIN` (GEFAHR) über den Strang, und bis zum
  Neustart ist **jede** Eingabe falsch (PIN, Code, Biometrie). **Stumm:** `Meldekanal.STUMM` – der Melder postet nie
  (`fuerEreignis`), die Reaktionsplanung überspringt `MELDEN` („stumm (keine Benachrichtigung)“), die Seite Meldungen
  zeigt sie nicht; Protokollzeile ja. Reaktionstabelle: `NOTFALL_PIN` erlaubt nur `MELDEN`, `SPERREN`, `NEUSTART_BFU`
  (Standard Melden + Neustart). **Kein Löschen** (E-8/E-22).
- **Displaysperre am Emulator:** Der Emulator hat keine Sperre (`isDeviceSecure=false`) – der erste Lauf setzt die
  Grundlinie „keine Displaysperre“ **ohne** Ereignis (Zustandszeile „Grundlinie gesetzt: Keine Displaysperre …“), die
  Wächter-Seite zeigt den Zustand „keine Displaysperre – Schutz bei Diebstahl wirkungslos“ (WARNUNG-Badge) und die
  Startseite eine Lage-Zeile „Displaysperre: keine – …“. Ereignisse nur bei Verschlechterung, also am Emulator nur
  synthetisch (`displaysperre_test`).
- **Ereignisarten:** 7 neue echte Erzeuger – `FEHLVERSUCH`, `FEHLVERSUCHE_SCHWELLE`, `DISPLAYSPERRE_SCHWAECHER`,
  `BIOMETRIE_NEU` (`Fremdhand.kt`), `ABGESICHERTER_START`, `UNERWARTETER_NEUSTART` (`Bootspur.kt`), `NOTFALL_PIN`
  (`Nachweisstelle`). Erzeugt **28 von 30**; Konsist `OFFEN` = `SIM_ENTNOMMEN_GESPERRT`, `OFFLINE_SEIT` (Dl. 3).
  `FEHLVERSUCHE_SCHWELLE` hat laut Auftrag die Stufe WARNUNG (der Bewerter setzt sie; die Standardstufe der Art bleibt
  GEFAHR, nie umbenannt).
- **M4-Gesamttest-Befunde:** 2 Anleitung V-M4-05 (`ADB_AN` vor der Einführung = HINWEIS mit Zeile); 3 App-Status
  „freigegeben“ vor „auffällig“; 4 = E-80; 5 Apps-Seite zeigt die Wirkung sofort (erwartete Lage aus dem Auftrag,
  Knöpfe gesperrt bis neu gelesen); 6 Simulator-Beschriftung = tatsächliche Stufe, Dauertexte auf Minuten gerundet
  („+2 h“), `uhr_test` mit echter Wanduhr im Protokoll; 9 `:testapk` mit `SYSTEM_ALERT_WINDOW` und
  `REQUEST_INSTALL_PACKAGES`; 11 Wächter ohne Mengen-Grundlinie „läuft (ohne Grundlinie)“; 12 Vor-Neustart-Zeile
  „keine – Sicherheitsprotokoll aus (nicht im Soll)“ / „keine – Android lieferte keine …“ / „keine Einträge …“;
  13/15 Anleitung (unten); 14 PIN-Dialog mit festem Platz für die Meldung – **Ursache:** die Zeile „Falsche PIN …“
  verschwand mit der ersten Ziffer, der Ziffernblock sprang eine Zeile nach oben und der nächste Tipp (Koordinaten aus
  dem vorigen `uiautomator dump`) traf eine andere Stelle; die Eingabe selbst ging nicht verloren (Prüfung lief schon
  nicht mehr). 1/7/8/10 ohne Code (Hinweise, siehe Offen).
- **E-79** täglicher Neustart: nicht gesperrt/Anruf/BFU oder ausgebliebener Neustart ⇒ Termin +15 min (`Termin.versuche`),
  Zeile „Täglicher Neustart verschoben: … (n/8)“; nach 8 ⇒ „ausgelassen … nächster Termin morgen HH:MM“.
- **Konsist** +1 „Melder stumm für NOTFALL_PIN“; Erzeuger-Regel jetzt 28 Arten; „jeder Leser verdrahtet“ mit
  `SperrLeser`, `BootLeser`; „kein Löschcode“, „kein Modell kennt Löschen“ unverändert grün.
- Tests: gesamt **689** (648 Unit + 41 Konsist, 1 abgeschaltet; vorher 666); neu u. a.
  **PF-S1**, **PD-1**, **PB-1**, **PB-2**, **PN-1**, Fehlversuchs-/Displaysperre-/Biometrie-/Boot-Spur-Wächter,
  Gegenprobe, Notfall-PIN (≠ Haupt-PIN, wie falsch bis zum Neustart, Wechsel behält sie), E-79. Zeilen `main`:
  `:kern` 9 278 (vorher 8 361), `:laufzeit` 1 994 (1 943), `:daten` 1 994 (1 876), `:app` 1 459 (1 398; `src/debug`
  1 637), `:waechter` 606 (560), `:ui` 6 708 (6 626), `:geraet` 1 421, `:design` 1 127. versionCode bleibt 5.

### M5 Durchlauf 3 (SIM, Offline, Netzweg, Funk-Auto-Aus, Reaktionswahl; E-81…E-84) – 08.10.2026

- **Entscheidungen E-81…E-84** im Plan (Supervisor) und umgesetzt: **E-81** `NOTFALL_PIN` erlaubt nur `MELDEN`
  (stumm), `SPERREN`, `NEUSTART_BFU` – einzige Art der ausdrücklichen Ausnahmeliste `Reaktionstabelle.
  AUSNAHMEN_GRUNDMENGE` (Grundmenge für alle übrigen; PE-Z angepasst); **E-82** jeder Fehlversuch ab der Schwelle
  löst `FEHLVERSUCHE_SCHWELLE` erneut aus, bis eine Entsperrung gelingt (PF-S1 neu; Schleifenschutz 1×/10 min, nie bei
  Anruf, nur AFU bleibt); **E-83** die Notfall-Sperre „jede Eingabe falsch bis zum Neustart“ ist persistent
  (`sicherheit/notfall.json`, `BOOT_COUNT` des Auslösens, Port `Notfallmarke`; unlesbar ⇒ nur der Speicherstand, nie
  Dauersperre); **E-84** Debug `ausfall_test --es id <WAECHTER>`.
- **Katalog geprüft:** `wifi_state` und `bluetooth` sind Experte-IDs (seit M1; Maßnahmen `DISALLOW_CHANGE_WIFI_STATE`,
  `DISALLOW_BLUETOOTH`). `sim_killswitch`, `offline_watch`, `radio_auto_off` gibt es **nicht** – nicht angelegt, als
  **Automatik-Einstellungen** gelöst (wie E-26): `Einstellwerte.simNotschalter` (Standard aus, Warden „nichts tun“),
  `offlineSchwellen` ⊆ {15, 30, 60, 120} (Standard leer = aus, Warden ohne Regel), `funkAusWlan`/`funkAusBt`
  (Standard aus, E-18), `funkAusMinuten` ∈ {1, 5, 15, 30, 60, 120} (Standard 15). Speicher `zustand/werte.json`;
  Oberfläche Dl. 4 (hinter `werteMitPin`), jetzt Debug `automatik_werte`.
- **Netz-Automaten** (`:kern/automatik/Netzautomaten.kt`, rein; ein gemeinsamer persistenter `Netzstand` in
  `zustand/netz.json`, Befehl `Stand` **vor** allen Ereignissen; ein neuer Boot verwirft alle Laufzeit-Marken):

  | # | Automat | Auslöser | Wirkung | Persistenz |
  |---|---|---|---|---|
  | 38 | `SimNotschalter` (Einstellung `simNotschalter`) | `SIM_STATE_CHANGED`, Bildschirm aus/an, Entsperren, Boot, 6 h, Alarm `SIM_FRIST` | Übergang Slot **BEREIT → FEHLT** im selben Boot **und** Keyguard gesperrt ⇒ `SIM_ENTNOMMEN_GESPERRT` (GEFAHR, Nutzlast `frist=offen`: nur **MELDEN** sofort) + Alarm `SIM_FRIST` (+15 s, Abbruch-Fenster). Entsperrt in der Frist oder SIM wieder da ⇒ Zeile „Reaktion abgebrochen … (das Ereignis bleibt)“; Frist abgelaufen, gesperrt, Slot leer ⇒ Reaktion mit `frist=abgelaufen` (Standard `SPERREN`, optional `KIOSK_EIN` – „kommt in M6“, `NEUSTART_BFU`), ohne zweite Meldung; SIM-Zustand unlesbar ⇒ Frist bis zu 4× verlängert, dann Abbruch. Entsperrt entnommen ⇒ nur Zeile. Neuer Boot ⇒ nur Grundlinie. **Höchstens eine Auslösung je `BOOT_COUNT`** (PS-1). **Kein Löschen.** | SIM je Slot, Frist (Slot, Beginn, Boot, Versuche), `simAusgeloest` |
  | 39 | `Offline` (Einstellung `offlineSchwellen`) | jeder Automaten-Eingang (Netz-Rückruf `registerDefaultNetworkCallback` ⇒ Signal `NETZ`, Bildschirm, Entsperren, Alarme, 6 h, Dienststart) | Marke „offline seit“ (`elapsedRealtime`) beim ersten Eingang ohne Standardnetz; je Schwelle **genau einmal** je Phase `OFFLINE_SEIT` (WARNUNG, `minuten`), aufsteigend; online ⇒ Marke und Schwellen weg (Zeile „wieder online nach n min“, nur wenn etwas gemeldet war) – PO-1. Reaktion Standard `MELDEN`, erlaubt u. a. `SPERREN`, `KIOSK_EIN`. **Kein Minutentakt** (Entscheidungsvorschlag unten) | Marke, gemeldete Schwellen |
  | 40 | `Netzweg` (`wifi_state` im Soll bzw. Diebstahl-Sperre) | jeder Eingang | Mobilfunkweg weg (SIM nicht bereit, Flugmodus, mobile Daten aus, unlesbar **oder** > 5 min offline) ⇒ `Auftrag.Laufzeit(netzweg, {wifi_state}, an=false)`: **Laufzeitwirkung ausgesetzt, Soll bleibt**, Pfadzeile „Netzweg: [wifi_state] ausgesetzt (Soll bleibt)“ + Zustand „Netzweg: WLAN-Sperre ausgesetzt – kein Mobilfunk-Datenweg (Grund); Soll bleibt“; Weg zurück ⇒ `an=true`: Selbsttest + Prüfstelle wie der Abgleich (L5 mit frischen Fakten, fail-closed) ⇒ „wieder wirksam“. Hält die Diebstahl-Sperre `no_change_wifi_state`/`no_config_mobile_networks`, gibt sie sie zurück (eigene Besitzliste) | Besitzliste `netzweg` (= ausgesetzte Soll-IDs) |
  | 41 | `FunkAutoAus` (Einstellungen `funkAusWlan`/`funkAusBt`/`funkAusMinuten`) | Alarm `FUNK_AUS` (Kette alle max(5 min, Frist/3), Termin-Selbstheilung), 6 h, Boot | WLAN/BT an **und** unverbunden seit der Frist ⇒ `AndroidFunk.aus` (Zeile „… automatisch abgeschaltet“, Hinweis ohne Meldung wie Warden W2-C4; Fehler ⇒ Ausfall „Funk-Auto-Aus“); unlesbar = verbunden (nie abschalten); WLAN ruht mit `wifi_state` im Soll (nicht ausgesetzt). Setzt nie eine Restriktion, nie Soll | Leerlauf-Marken je Funk |

- **Diebstahl-Sperre #29** um `no_change_wifi_state` + `no_config_mobile_networks` erweitert – **nur mit belegtem
  Mobilfunkweg** (gleiche Netzweg-Prüfung `Netzweg.grund`), sonst die Warden-Grundliste wie bisher.
- **Laufzeitpfad, Sonderfall Netzweg** (`kern/aenderung/Laufzeitpfad`): Besitzer `netzweg` nennt **Soll-IDs**, nur
  `wifi_state` aussetzbar (jedes andere Ziel ⇒ `VERWEIGERT`); Aussetzen = Lockerung der Wirkung (Liste **vor** der
  Wirkung, keine Prüfstelle – Grundregel „Lockerung ⇒ erlaubt“), Wiederherstellen nur Eigenes mit Prüfstelle
  (Anfrage `Abgleich`). Jede tatsächliche Netzweg-Änderung schreibt eine Zeile (Plan §2.6), sonst gilt E-77.
  Der **Soll-Abgleich** lässt ausgesetzte IDs in Ruhe (`SollAbgleich.bewerten(…, ausgesetzt)`, `Abgleichlauf`), sonst
  stellte er die WLAN-Sperre ohne Netz wieder her.
- **L5** (`wifi_state` ohne Mobilfunkweg ⇒ `L5_KEIN_NETZWEG`) war seit M1 verdrahtet; jetzt mit Tests am Pfad (PN-W1,
  Einzelschalter verweigert). Warden-Vektoren unverändert grün.
- **WLAN/BT aus** (`:geraet/AndroidFunk`, einzige Stelle): `WifiManager.setWifiEnabled(false)` und
  `BluetoothAdapter.disable()` – für normale Apps seit API 29 bzw. 33 wirkungslos, für den **Device Owner
  ausdrücklich ausgenommen** (AOSP „Deprecation Exemptions: Device Owner“; Warden live bestätigt); Erfolg nur bei
  Rückgabe `true`, BT braucht `BLUETOOTH_CONNECT` (E-67, selbst gewährt). Neues Recht `CHANGE_WIFI_STATE` (normal).
  Die Reaktionen `WLAN_AUS`/`BT_AUS` wirken jetzt echt (bisher „kommt“); `WLAN_AUS` wird bei gesperrtem WLAN-Schalter
  (`wifi_state` im Soll) übersprungen (Warden `AUDIT_WLAN_AUS_UEBERSPRUNGEN`).
- **Alarme:** `FUNK_AUS` (4205) und `SIM_FRIST` (4206) sind gebaut (alle vier `gebaut`); Termin-Selbstheilung kennt
  beide (Funk aktiv mit Einstellung, SIM-Frist aktiv mit offener Frist dieses Boots).
- **Reaktionstabelle einstellbar (E-13):** `Auftrag.Reaktionswahl` durch den Pfad (nur OBERFLAECHE, frische PIN auch
  zum Verschärfen, Kopfzeile vor dem Speichern, `zustand/reaktionen.json`); Validierung gegen die erlaubte Menge
  inkl. E-81; **Standard wiederherstellen** = Wahl der Standardbelegung (die Zeile entfällt). Oberfläche Dl. 4, jetzt
  Debug `reaktion_setzen`.
- **Ereignisarten 30/30:** `SIM_ENTNOMMEN_GESPERRT` und `OFFLINE_SEIT` haben echte Erzeuger
  (`kern/automatik/Netzautomaten`); Klartexte „SIM entnommen“, „Gerät offline“. Konsist-Regel „jede Ereignisart hat
  einen Produktionserzeuger“ **eingeschaltet** (`@Disabled` entfernt, `OFFEN` leer).
- **Wächter-Gesundheit** je neuem Automaten (`SIM_NOTSCHALTER`, `OFFLINE`, `NETZWEG`, `FUNK_AUS`; Texte in `:ui`,
  Seite Automatik in Dl. 4). Anker: Netz-Rückruf, SIM-Signal ⇒ Eingänge `SimWechsel`, `Netzwechsel`; 6-h-Lauf ⇒
  `Takt`.
- **Konsist** +2 / 1 eingeschaltet: „WLAN-/BT-Schalten nur in `:geraet`“ (`setWifiEnabled(`, `.disable()/.enable()`;
  Lesen über `BluetoothAdapter` in `:waechter` bleibt, E-67), „`Auftrag.Laufzeit(Besitzer.NETZWEG` nur im
  Netzweg-Automaten“ (Positivliste der Laufzeitwirkung um den Netzweg erweitert); Erzeuger-Regel vollständig.
- **M5-D2-Befunde (Koordinator, vorrangig):** **1 (HOCH) Notfall-PIN wurde nie gespeichert** – `PinSpeicher`
  (`daten/speicher/Sicherheitsspeicher.kt`) las/schrieb nur `pin` und `codes`; das Feld `notfall` fehlte, die Angabe
  „`:daten/PinSpeicher` Feld `notfall`“ in Dl. 2 war falsch (die Tests liefen nur im Arbeitsspeicher). Jetzt
  `PinForm(pin, codes, notfall)` (fehlendes Feld = keine Notfall-PIN), Datei-Rundweg-Test in `:daten`
  (`SpeicherTest` „Notfall-PIN Datei-Rundweg …“: schreiben → neue Instanz → Hash gleich, Altdatei, PIN-Wechsel
  behält ihn); die E-83-Marke `NotfallSpeicher` hat ebenfalls einen Datei-Rundweg (`NetzspeicherTest`). **2** über
  der Schwelle „Fehlversuch 6 (über der Schwelle 5)“ statt „6/5“. **7/ANR** bei `SECURITY_LOGS_AVAILABLE` unter
  Last: der Empfänger (`laufzeit/anker/VigilAdminEmpfaenger`) reiht schon nur ein (`Verteiler.einreihen` →
  `launch`, kein Warten, kein `goAsync`); neue Konsist-Regel sichert das ab. Die ANR-Zeit fällt in den Prozessstart
  unter Last (Load 7–47, gleichzeitig ANRs in SystemUI/Launcher) [Einschätzung] – am Core-M6 gegenprüfen.
  **4** Anleitungen: `adb reboot` schickt **kein** `ACTION_SHUTDOWN` (Boot-Spur „unerwartet“ ist richtig), für
  „sauber“ `svc power reboot`; eine pausierte App zeigt den System-Dialog „Blocked by work policy“.
- Tests: gesamt **709** (665 Unit + 44 Konsist, **0** abgeschaltet; vorher 689); neu u. a. **PS-1**, **PS-2**,
  **PO-1**, **PN-W1**, **PR-1**, **PF-S1** (neu, E-82), **PE-Z** (E-81), E-83 (Prozessneustart), Netzstand-/Werte-/
  Notfall-Rundwege, Diebstahl mit/ohne Mobilfunkweg, Funk-Auto-Aus, Termin-Selbstheilung FUNK_AUS/SIM_FRIST, Alarme
  (Robolectric), Konsist +3 und Erzeuger-Regel eingeschaltet. Zeilen `main`: `:kern` 9 969 (vorher 9 278),
  `:laufzeit` 2 078 (1 994), `:daten` 2 101 (1 994), `:geraet` 1 548 (1 421), `:app` 1 484 (1 459; `src/debug` 1 875,
  vorher 1 637), `:waechter` 606, `:ui` 6 713 (6 708), `:design` 1 127. versionCode bleibt 5.

### M5 Durchlauf 4 (Seiten Reaktionen und Automatik, Simulator K-C; E-85, E-86) – Version 0.6.0 – 08.10.2026

- **Entscheidungen E-85/E-86** im Plan (eigener Commit): §2.8 „5 Alarme“, Inventur §5.2 vermerkt E-86.
- **E-85** `Alarmart.OFFLINE_PRUEFUNG` (ELAPSED, Code 4207): `Offline.naechstePruefung` = Marke + nächste noch
  nicht gemeldete Schwelle (frühestens jetzt); der Offline-Automat plant ihn bei jedem Eingang, wenn er fehlt/abweicht
  oder gerade kam, und sagt ihn ab, sobald online, ohne Schwellen oder nach der letzten Schwelle. Die
  Termin-Selbstheilung kennt ihn (aktiv nur offline mit offener Schwelle dieses Boots, nie verschoben). Eigenschaft
  **PO-A** (beliebige Online/Offline-/Alarm-Folgen: geplant nur offline mit offener Schwelle, genau auf die nächste)
  und Ablauftest 15 → 30 → abgesagt; Konsist „genau fünf Alarme“ (Einträge + eindeutige `requestCode`s).
- **Seite Reaktionen** (`ui.waechter.ReaktionenSeite`, Weg: Wächter → Reaktionen): drei Gruppen (Gerät in fremder
  Hand, Schadsoftware und Einstellungen, Zustandswechsel), je Art Klartext, Stufe (Badge), wirksame Reaktionen im
  Klartext und „Standard“/„eigene Wahl“. Antippen öffnet die Auswahl (Dialog, sicheres Fenster) – **nur die erlaubte
  Menge** als Schalter (`Reaktionenlogik.angebot`, die Auswahl nimmt nichts anderes an); Notfall-PIN mit Hinweis
  „stumm“, nur Melden/Sperren/Neustart (E-81); Kiosk nur bei SIM/Offline mit „wirkt erst mit dem Kiosk (M6)“;
  „Richtlinie einschalten“ über eine aufklappbare Liste aller Katalog-IDs (Klartextnamen). „Mit PIN speichern“ und
  „Standard wiederherstellen (mit PIN)“ sind je ein `Auftrag.Reaktionswahl` (OBERFLAECHE) durch den Pfad, der immer
  die frische PIN verlangt. Hinweis „Löschen gibt es nicht“.
- **Seite Automatik** (`ui.waechter.AutomatikSeite`, Weg: Wächter → Automatik): USB-Auto-Sperre (Katalog-ID, Stand
  der Besitzliste), **USB-Datenleitung kappen (E-78)**: Einschalten nur wenn `canUsbDataSignalingBeDisabled`, mit
  Bestätigungswort (Rückfrage L1-ADB) **und** frischer PIN (`Nachweisfluss.mitWortUndPin`), Ausschalten mit PIN; zur
  Laufzeit prüft der `Laufzeitpfad` die Datenleitung der USB-Auto-Sperre nur fail-closed (`Anfrage.Abgleich`), jeder
  andere Besitzer bleibt bei „Rückfrage = Verweigerung“. **Zubehör**: Liste mit Art („Zubehör-Modus“ bzw.
  „USB-Gerät (nicht vertrauensfähig)“), „Vertrauen (mit PIN)“ **nur für AOA** (D1-3; `Bedienung.zubehoerVertrauen`
  verweigert Nicht-AOA zusätzlich), „Entfernen“ ohne PIN (nimmt das Vertrauen, Verschärfung wie E-80; Port
  `Zubehoerablage.entfernen`). Diebstahl-Sperre (Katalog-ID, Besitzlisten-Stand), Inaktivitäts-Neustart (Katalog-ID +
  Frist aus der festen Auswahl), täglicher Neustart (Experte, Uhrzeit volle Stunden), Fehlversuch-Schwelle (3/4/5/7/10),
  **Notfall-PIN** einrichten/ändern (zweimal in derselben PIN-Fläche, Regeln, dann Haupt-PIN; „gleich der Haupt-PIN“ ⇒
  eigener Fehlertext) und entfernen (Haupt-PIN), SIM-Notschalter („sperrt, löscht nie“), Offline-Schwellen
  (15/30/60/120 einzeln), Funk-Auto-Aus (WLAN/BT getrennt, Frist), Forensik-Schutz (Einzelschalter, Verweis auf Schutz).
  Katalog-Schalter laufen als `Auftrag.Einzeln` über den Pfad; Automatik-Einstellwerte (E-86) mit frischer PIN
  (`Bedienung.automatikMitPin`, Zeile SICHERHEIT „Automatik-Einstellungen geändert: …“). Geänderte Frist, Uhrzeit,
  Funk-Werte oder Schwellen verwerfen ihren Termin und planen neu (`AutomatikAusfuehrer.neuPlanen`, Log `VigilTakt:
  Automatik-Einstellungen: Termine geplant=…`).
- **Wächter-Seite**: „Kommt mit M5“ entfernt; Abschnitt **„Automaten“** mit allen zehn Automaten (Zustand + Prüfung):
  „aus (nicht im Soll)“ bzw. „aus (Automatik-Einstellung)“, Netzweg „WLAN-Sperre ausgesetzt – kein
  Mobilfunk-Datenweg“ (WARNUNG), sonst „läuft (ohne Grundlinie)“; Knöpfe „Reaktionen“ und „Automatik“.
- **Startseite**: Lage-Zeilen „Netzweg: WLAN-Sperre ausgesetzt …“ (Besitzliste `netzweg`), „Netz: offline seit n min“
  (Offline-Marke dieses Boots), „Ausfall: ‹Wächter›“; mit mindestens einem Ausfall die Aussage **„Achtung – Wächter
  ausgefallen.“** (Form AUSFALL, nach dem Kettenbruch, vor allem anderen) und der Knopf „Zu den Wächtern“.
- **Befunde M5-D1/D2:** D1-1 jedes von der Pipeline entprellte Ereignis (auch aus den Automaten) schreibt die Logzeile
  `VigilTakt: entprellt <ART> (60 s, gleiche Art/Sache) – Quelle …, keine Protokollzeile` (nie Protokoll); D1-3 oben;
  D2-3 Anleitung: eine pausierte App zeigt den System-Dialog „Blocked by work policy“ (Text vom System); **D2-6 eine
  PIN-Fläche** (`ui.nachweis.PinFlaeche`): Kopf oben (scrollt), unten ein Block fester Höhe (Punkte, zweizeilige
  Meldung, Ziffernblock) am unteren Rand – PIN-Dialog (fensterfüllend, `PinFenster`), Kachel-Seite, Einführung
  (PIN-Schritt), „PIN ändern“/„PIN vergessen“ und Notfall-PIN-Eingabe nutzen dieselbe Fläche (`VigilSeite(scrollen =
  false)`); die „1“ steht damit überall gleich weit über dem unteren Rand.
- **Befunde M5-D3** (Koordinator): 1 Startseite färbt sich bei Ausfall (oben, Test `Start - Ausfall faerbt …`);
  2 Diebstahl-Sperre prüft den Netzweg mit dem **neuen** Netzstand desselben Eingangs (`Automaten.auf`, Test); 3 =
  D1-1 (die Logzeile hängt am Verteiler, über den auch die Automaten melden); 4 Protokoll-Liste nutzt die Meldetexte
  (Klartext je Art, auch für die drei Zustandswechsel, kein Enum-Name; `NOTFALL_PIN` mit Text), Tests
  `MeldetexteTest`/`ProtokollTest`; 5 Ablehnung der Reaktionswahl ohne PIN: „frischer Nachweis fehlt für die
  Reaktionstabelle“.
- **Simulator K-C** (`app/src/debug/.../SimulatorFremdhand.kt`, Seite „Simulator (Debug)“): jetzt **alle 30 Arten**,
  Schalter **„Debug-Fakt gesperrt“** (Standard an). USB bei Sperre (echter `UsbForensik`: Flanke, Wartezeit, Prüfung;
  entsperrt ⇒ kein Ereignis), Fehlversuch / Schwelle (echter Fehlversuchs-Wächter gegen einen Kopie-Zähler),
  Displaysperre (echter Bewerter, „Sperre entfernt“), Biometrie (Kanarienschlüssel „ungültig“), abgesicherter Start /
  unerwarteter Neustart (echter Boot-Spur-Bewerter), SIM entnommen (echter Notschalter gegen einen Kopie-Netzstand,
  ohne Frist-Alarm), offline (echter Offline-Automat, Kopie-Marke 16 min, Schwelle 15), Notfall-PIN (Ereignis stumm:
  Zeile „Kanal keiner – stumm, keine Benachrichtigung erwartet“), Zustandswechsel (nur gezählt). Echte Zähler,
  Grundlinien und Netzstände bleiben; Pipeline, **Reaktionstabelle** und Melder sind echt (Neustart möglich).
  Konsist „Simulator deckt alle 30 Arten ab“. **Release ohne Simulator** (erneut geprüft): `assembleRelease` ⇒
  `app-release-unsigned.apk`; `apkanalyzer dex packages … | grep -ci simulat` ⇒ `0`, Paket `de.ble1st.vigil.debug`
  ⇒ `0`, `unzip -p … 'classes*.dex' | grep -ac Simulator` ⇒ `0`; Gegenprobe Debug-APK: `de.ble1st.vigil.debug.Simulator`.
- Tests: gesamt **733** (688 Unit + 45 Konsist, 0 abgeschaltet; vorher 709); neu u. a. **PO-A** (E-85) und
  Ablauf 15 → 30 → abgesagt, E-78 zur Laufzeit (USB-Auto-Sperre fail-closed, andere Besitzer verweigert, unlesbar ⇒
  nichts), `AutomatikwerteTest`, Diebstahl-Reihenfolge (D3-2), Meldetexte/Protokoll-Klartexte (D3-4), Zubehör entfernen
  (Datei), `M5SeitenTest` 10 (Reaktionen: Angebot nur erlaubte Menge, NOTFALL_PIN-Menge, Auswahl außerhalb nicht
  angenommen, Speichern/Standard als Auftrag mit frischer PIN, Abbruch; Automatik: USB-Hardware Wort + PIN bzw. nicht
  möglich, Zubehör nur AOA, Notfall-PIN Regeln/ungleich/≠ Haupt-PIN/entfernen, Katalog-Schalter + Werte; Startseite
  Ausfall), `M5ComposeTest` 3, Roborazzi `reaktionen`, `automatik` hell/dunkel (dazu neu aufgenommen: PIN-Fläche in
  `nachweis_pin`, `nachweis_code`, `einfuehrung_pin`, `waechter`, `protokoll`), Konsist „genau fünf Alarme“ und
  „Simulator deckt alle 30 Arten ab“. Zeilen `main`: `:kern` 10 076 (vorher 9 969), `:ui` 8 172 (6 713), `:laufzeit`
  2 091 (2 078), `:app` 1 600 (1 484; `src/debug` 2 083, vorher 1 875), `:daten` 2 109 (2 101), `:geraet` 1 548,
  `:waechter` 606, `:design` 1 131 (1 127). **versionCode 6, versionName 0.6.0.**
- **Platzhalter-Routen** jetzt 5: M6 `Kiosk`, `Wochenbericht`, `Export`, `ExportPruefen`; M7 `Update`.

### M6 Durchlauf 1 (Vigil-Kiosk #46–#48, E-87/E-88) – 08.10.2026

- **Entscheidungen E-87/E-88** im Plan (eigener Commit). **E-87:** `Neustartregel` überspringt `NEUSTART_BFU` auf
  `FEHLVERSUCHE_SCHWELLE` ohne `failed_attempts_guard` im Soll („Fehlversuchs-Schutz (failed_attempts_guard) nicht im
  Soll – nur gezählt und protokolliert“); Zähler, `FEHLVERSUCH`, `FEHLVERSUCHE_SCHWELLE` und Meldung laufen immer. Seite
  Automatik: Schalter „Reagieren (Fehlversuchs-Schutz)“ (Katalog-Schalter, aus nur mit PIN). Offen 11 erledigt.
  **E-88:** Simulator-Schalter „Neustart unterdrücken (E-88)“ (Standard an) – der Fall läuft durch eine
  Pipeline-Kopie, deren Reaktionstabelle `NEUSTART_BFU` auslässt; steht in der echten Tabelle ein Neustart, schreibt
  der Simulator nur die Zeile „‹ART›: NEUSTART_BFU – Neustart unterdrückt (Debug)“.
- **Kiosk im einen Pfad** (`kern/aenderung/Kioskpfad`, Modell `Auftrag.Kiosk(ein, strenge, herkunft, fremdApp)`,
  Regeln `kern/automatik/Kiosk`):

  | Schritt | Einschalten | Beenden |
  |---|---|---|
  | Herkunft | OBERFLAECHE, KACHEL (ohne PIN, ohne Rückfrage, E-23), REAKTION nur STRENG (E-33); ABGLEICH/UEBERNAHME nie | nur OBERFLAECHE; KACHEL ⇒ `KACHEL_NUR_IN_APP`, andere ⇒ verweigert |
  | Prüfung | Selbsttest, Device Owner, frische Fakten, **Prüfstelle L2** (`KioskScharf`: L2A PIN/Speicher, L2B Ausstiege, L2C Notruf bei STRENG, **L2D fremde App ⇒ immer VERWEIGERN**, L1 über `factory_reset`/`safe_boot`); ohne Dialog Rückfrage = Verweigerung | **frischer Nachweis** (PIN oder Code; die Oberfläche bietet keine Biometrie an) |
  | Wirkung | Kopfzeile → Zustand „aktiv“ (`zustand/kiosk.json`) → Lock-Task-Freigabe nur Vigil + Merkmale (rückgelesen; scheitert das ⇒ alles zurück) → Restriktionen als `Auftrag.Laufzeit(kiosk, {factory_reset, safe_boot})` (nur was weder im Soll noch gesetzt ist; Prüfstelle zur Laufzeit wie der Abgleich) → Startbildschirm-Alias an | `beendetMitNachweis` → Kopfzeile → Zustand „aus“ → Alias aus → eigene Besitzliste zurück → Freigabeliste leer (beendet den Lock Task); **Ausnahme zu E-29:** auch ohne schreibbares Protokoll (Ausweg, sonst Aussperrung), Teilabbruch im Ergebnis |

- **Lock-Task-Merkmale** (`:geraet/LockTask`, einzige Stelle für `setLockTaskPackages`/`setLockTaskFeatures`/Alias):
  STRENG = `KEYGUARD`; STANDARD = `KEYGUARD`, `GLOBAL_ACTIONS`, `SYSTEM_INFO`, `NOTIFICATIONS`, `HOME` (Warden-Befund:
  `NOTIFICATIONS` nur mit `HOME`); SCHNELL = STANDARD + `OVERVIEW`. **Notruf:** jede Strenge behält den
  Sperrbildschirm (`KEYGUARD` – ohne ihn schaltet Lock Task die Displaysperre und deren Notruf-Taste ab); AOSP
  `LockTaskController.isEmergencyCallTask` lässt Notruf-Wähler, `ACTION_CALL_EMERGENCY` und die System-Telefon-App im
  Lock Task zu [Wissen] – **überholt (Feature-Test 8, U-B2):** im gesperrten Zustand fängt Android jede Activity eines
  nicht freigegebenen Pakets vorab ab (`BlockedAppActivity`, „Phone is not available right now“). Seit 1.1.8 öffnet der
  Notruf-Knopf der Kiosk-Fläche die Notruf-Wahl des Systems (`ACTION_DIAL_EMERGENCY` mit 112, ohne PIN), und deren
  Paket steht mit Vigil in der Freigabeliste (`LockTask.notrufPaket`, nur eine System-App); bis 1.1.7 `ACTION_DIAL
  tel:112` an die System-Telefon-App. Abweichung von Warden: Warden-STRICT = `NONE` (ohne Sperrbildschirm).
- **`KioskActivity`** (`:app`, dritte Activity, nicht exportiert, `excludeFromRecents`, eigener Task): `startLockTask()`
  nur bei aktivem Kiosk **und** `isLockTaskPermitted` (`Kioskanheftung`), `stopLockTask()` nur nach `Kiosk(aus)`;
  Zurück verschluckt (Hinweis auf der Fläche); Fläche aus `:ui` (Uhr, Strenge, Notruf, „Beenden …“). Alias
  `KioskStartAlias` (`CATEGORY_HOME`, standardmäßig deaktiviert) nur während des Kiosks. **Seit 1.1.8 (U-B1):** bei
  aktivem Alias ist die Fläche selbst die Startbildschirm-Activity (gestartet mit dem Startbildschirm-Intent, eine
  Aufgabe `type=home`); „Home“ trifft dieselbe Instanz, geschlossen wird erst bei „frei“ und zurückgenommenem Alias.
- **Austritt ohne Nachweis** (`onLockTaskModeExiting` ⇒ Signal `SPERRMODUS_AUS` ⇒ `Kioskbetrieb.austritt`): Zustand
  aktiv und nicht über den Pfad beendet ⇒ Kiosk-Bildschirm sofort wieder (heftet in `onResume` an) + Ausfall-Befund
  WARNUNG „Kiosk ohne Nachweis verlassen – sofort wieder angeheftet“ (Kanal `warnungen`); Zustand unlesbar ⇒ **nicht**
  anheften (Aussperrgefahr), Ausfall.
- **#47 Wachhund:** neues Signal `ANKER_GEBUNDEN` (Prozessanker `onCreate` = jeder Prozessstart unter Device Owner);
  3 in 60 s im selben Boot ⇒ bei aktivem Kiosk Ausfall „Wachhund: 3 Prozessstarts in 60 s bei aktivem Kiosk“ (WARNUNG)
  und Reparatur (Fortsetzen), sonst Zustandszeile; danach neue Zählung. Keine neue Ereignisart.
- **#48:** Boot-Schritt „Kiosk fortsetzen“ und Dienststart: Prüfstelle `KioskBoot` (kein Ausstieg bzw. Trio ohne
  Codes ⇒ Kiosk **gelöst**, Ausfall-Meldung – Warden E-06), sonst Freigabe/Merkmale/Restriktionen/Alias nachziehen und
  Kiosk-Bildschirm zeigen. Unlesbare Fakten lösen nicht.
- **Reaktion `KIOSK_EIN`** über den Pfad (`Auftrag.Kiosk(ein, STRENG, REAKTION)`), danach Kiosk-Bildschirm; erlaubt
  nur bei `SIM_ENTNOMMEN_GESPERRT`/`OFFLINE_SEIT` (E-12), ohne Notruf-Bestätigung ⇒ `VERWEIGERT [L2C_NOTRUF_UNBESTAETIGT]`.
- **Kiosk-Kachel** (`KioskKachel`, `Kachelart.KIOSK`): aus ⇒ `Kiosk(ein, Vorgabe, KACHEL)`, Erfolg öffnet den
  Kiosk-Bildschirm, Verweigerung ⇒ Ausfall-Meldung „Kiosk über die Kachel verweigert: …“ (E-57); an ⇒
  Entschärfen-Activity (PIN/Code, keine Biometrie).
- **Seite Kiosk** (Wächter → Kiosk): Status, Strenge (Erklärung je Profil + L2-Urteil mit den Fakten von jetzt),
  „Notruf im Kiosk geprüft“ (PIN; gilt nur für dieselbe Android-Hauptversion, Text: der Nutzer prüft selbst am
  Sperrbildschirm), „Kiosk starten“ (Nachweisfluss: Rückfragen L2B/L2C mit Wort, Verweigerung mit Grund),
  Kachel-Vorgabe (PIN), Hinweise Ausstieg/Reaktion. Wächter-Seite: „Kiosk“ im Abschnitt Automaten. Fakten:
  `kioskEigene` = Besitzliste `kiosk`, `notrufBestaetigt` aus `zustand/kiosk.json`.
- **Konsist** +3: `startLockTask`/`stopLockTask` nur `KioskActivity`; Lock-Task-Setzer und Alias (`setComponentEnabled…`,
  `…PersistentPreferredActivit…`) nur `:geraet/LockTask`; `Kioskgeraet.startbildschirm(` nur im `Kioskpfad`;
  Herkunft-KACHEL-Positivliste um `Kioskpfad` erweitert.
- Tests: gesamt **756** (708 Unit + 48 Konsist, vorher 733); neu **PK-1** (Kiosk-Ausstieg nie ohne Nachweis, alle
  Herkünfte × Nachweisarten × Strengen), **PK-2** (`KIOSK_EIN` nur SIM/Offline, nur STRENG, ohne Notruf verweigert),
  **PK-3** (nur Eigenes zurück, Soll bleibt), **PK-4** (Fremd-App immer verweigert), Kioskpfad (Ein/Aus, Rollback,
  fail-closed, Fortsetzen/Lösen), Austritt-Regel, Wachhund, Notruf-Version, E-87; Robolectric `KioskActivityTest` 6
  (heftet nur aktiv + erlaubt an, Notruf sichtbar, sicheres Fenster, Austritt ⇒ wieder angeheftet). Warden-Vektoren
  unverändert grün. Zeilen `main`: `:kern` 10 624 (vorher 10 076), `:ui` 8 685 (8 172), `:laufzeit` 2 120 (2 091),
  `:app` 1 931 (1 600; `src/debug` 2 269, vorher 2 083), `:daten` 2 178 (2 109), `:geraet` 1 682 (1 548), `:waechter`
  606, `:design` 1 131. versionCode bleibt 6.
- **Platzhalter-Routen** jetzt 4: M6 `Wochenbericht`, `Export`, `ExportPruefen`; M7 `Update`.

### M6 Durchlauf 2 (signierter Export, ExportPruefen, Erinnerung #55, E-38, E-89…E-92) – 08.10.2026

- **Entscheidungen E-89…E-92** im Plan (eigener Commit). **E-89:** `PinNachweis` trägt die `Nachweisquelle`
  (PIN/CODE/BIOMETRIE, gesetzt von der `Nachweisstelle` über `FrischePin.bestaetigt(quelle)`); `Auftrag.Kiosk(aus)` mit
  Biometrie-Nachweis ⇒ `VERWEIGERT` „Nachweisquelle nicht zulässig …“ (ohne Prüfcode, Nachweis nicht verbraucht); PK-1
  um die Quelle erweitert. **E-90:** Test „jede Strenge enthält `KEYGUARD`“ (`:geraet/LockTaskTest`). **E-91:** der
  Kiosk-Ausstieg wirkt ohne schreibbares Protokoll (Teilabbruch „Protokoll“, seit Dl. 1) – Test „einzige Ausnahme zu
  E-29“ (Richtlinien-Aufträge und Kiosk-Start ohne Protokoll ohne Wirkung) + Konsist (Vermerk nur im `Kioskpfad`).
  **E-92:** Vermerk in „Nie am Emulator setzen“.
- **Signierter Export** (`kern/protokoll/Exportformat`, `:daten/export/Exporteur`; ersetzt den einfachen Export aus M3,
  Einführung und Debug nutzen denselben Exporteur): ZIP `vigil-export-JJJJMMTT-HHMM.zip` mit

  | Datei | Inhalt |
  |---|---|
  | `protokoll.jsonl`, `kopf.json` | Protokolldatei und Kettenkopf unverändert (unter der Sperre der Datei gelesen) |
  | `lagebericht.json` | Zeit (Wand/Lauf), `BOOT_COUNT`, Version/versionCode/Commit, Android-Version, Device Owner, Stufe, Zusatz, Soll-IDs, offene IDs, je Wächter letzter Lauf/Erfolg/Ausfall, Kettenbefund, Zeilen, Kiosk aktiv, Exportzähler – **keine** Seriennummer, MAC, IMEI, Konten |
  | `archiv/kette-….jsonl`, `….kopf.json` | archivierte Ketten nach E-38 |
  | `manifest.json` | Format `vigil-export/1`, Zeit, je Datei Name, SHA-256, Größe |
  | `signatur.json` | HMAC-SHA256 über `"vigil-export/1\nmanifest\n" + manifest.json` mit `vigil_protokoll_mac`, dazu `manifestSha256` (Prüfwert ohne Keystore – belegt nur heiles Manifest); ohne rechnenden Schlüssel `mac = null` + Grund |

  **Beweiskraft:** die Signatur beweist die Unverändertheit **gegenüber diesem Gerät** (nur dessen Keystore-Schlüssel
  rechnet sie nach); eine Prüfung auf anderem Gerät/PC war in V1 kein Ziel (E-7) – seit N13 (16.10.2026) belegt `tools/protokoll-pruefen` Verkettung **und** Echtheit am PC über `schluessel.json` (öffentlicher Schlüssel + Attestierungskette). Die eigene Format-Kennung verhindert
  Verwechslung mit Zeilen-MACs. Nach dem Export: `letzterExportWandMs`, Zähler, letzte exportierte Laufnummer
  (`zustand/export.json`, additiv), Zeile SICHERHEIT „Export geschrieben (signiert, n Zeilen bis Laufnummer …,
  k Archive, Manifest …)“. **Abweichung Plan §2.7/§4.6:** dort stand ECDSA-Schlüssel `vigil_export_signatur` mit
  Fingerabdruck; laut Auftrag HMAC mit dem Protokollschlüssel (Entscheidungsvorschlag im Bericht).
- **ExportPruefen** (`kern/protokoll/Exportpruefung`, rein; `:daten/Exportleser` mit Grenzen 32 MiB/256 Dateien, keine
  Ordner): liest nur (E-7). Manifest (fehlt/verändert/nicht im Manifest), Signatur (GUELTIG/PASST_NICHT/NICHT_PRUEFBAR/
  FEHLT), Kette mit dem Kopf aus dem Export (mit MAC, wenn der Schlüssel passt; passt schon die MAC der ersten Zeile
  nicht – fremdes Gerät/alter Schlüssel – nur Verkettung, Urteil nie „intakt“), Präfix gegen die heutige Kette („Teil der
  heutigen Kette bis Laufnummer n“ / „abweichend ab n“ / „liegt vor der heutigen Kette (gekürzt)“), Archive nur
  verkettet. Urteil: INTAKT, ABBRUCH, **BRUCH** (Datei verändert oder Kettenbruch – V-M6-05), SIGNATUR_PASST_NICHT,
  UNPRUEFBAR, KEIN_EXPORT.
- **Export-Erinnerung #55** (`kern/bericht/Exporterinnerung`): fällig bei „letzter Export > 30 Tage oder nie“ oder
  **Füllstand** > 80 % der Kürzungsgrenze (2 100 Zeilen) **seit dem letzten Export** (Kopf-Laufnummer − letzte
  exportierte Laufnummer; so mahnt ein eingeschwungenes Protokoll nicht nach jedem Export). Startseite: Zeile „Letzter
  Export … – fällig“ + Klartext; Wochenbericht: `exportZeile` (Hook für Dl. 3); Benachrichtigung im Kanal **`bericht`**
  (`Melder.berichten`, Antippen ⇒ Seite Export) **einmal je Fälligkeit** (Fälligkeit = Grund + letzter Export),
  entprellt 7 Tage; geprüft im 6-h-Takt und beim Dienststart. L1-Export-Frische ≤ 7 Tage unverändert.
- **E-38 Schlüsselverlust-Ausweg** (`:daten/protokoll/Schluesselausweg`, `kern/protokoll/Schluesselwechsel`): nur wenn
  das Protokoll nicht leer ist **und** `vigil_protokoll_mac` nicht rechnet. Startseite „Achtung.“ + Knopf „Zur Seite
  Export“; Seite Export „Neuen Schlüssel anlegen (Wort und PIN)“ ⇒ Bestätigungswort, dann frische PIN im selben Vorgang
  (`Exportdienst.schluesselNeu` → `Nachweisstelle.mitPin`). Ablauf: Schlüssel-Eintrag löschen → `protokoll.jsonl` und
  `kopf.json` nach `protokoll/archiv/kette-JJJJMMTT-HHMMSS.jsonl` / `.kopf.json` (schreibgeschützt, „unprüfbar
  archiviert“, in jedem Export) → erste Zeile der neuen Kette (n = 1, neuer Schlüssel) = Zeile SICHERHEIT „Protokollschlüssel
  neu angelegt (E-38, mit PIN und Bestätigungswort); vorige Kette unprüfbar archiviert als … (n Zeilen, letzte
  Laufnummer …, letzter Hash …)“. Danach ist das Protokoll schreibbar, Änderungen wieder möglich (E-29); der Füllstand
  zählt ab der neuen Kette.
- **Seiten** `Export` (Stand: letzter Export, Zähler, Zeilen seit dem Export mit %, Hinweis; „Protokoll jetzt
  exportieren“ per SAF `CreateDocument`; Erklärung der Signatur; Archiv-Liste; E-38-Abschnitt nur im Fehlerfall; Weg
  zu `ExportPruefen`) und `ExportPruefen` (SAF `OpenDocument`, Ergebnis: Urteil, Signatur, Kette mit Position/Grund,
  Präfix, Zeilen, Datei- und Archivbefunde, Hinweis zur Beweiskraft). Protokoll-Seite und Einstellungen („Export und
  Prüfung …“) führen dorthin; der Einführungsschritt bleibt (signiert, neuer Dateiname). Platzhalter-Routen jetzt 2
  (`Wochenbericht`, `Update`).
- **Konsist** +3 (`ExportRegelnTest`): E-91-Vermerk nur im Kioskpfad, SAF-Dateiwahl nur `:ui`/`:app`, E-38 (`ausweg.ausfuehren(`
  nur im `Exportdienst`, der Bestätigungswort und `mitPin` prüft; `archivieren(` nur im Ausweg; Protokollschlüssel
  löschen in `src/main` nur in `Daten`); Regel „`bestaetigt()` nur Nachweisstelle“ kennt `bestaetigt(quelle)`.
- **Tests:** PX-1 (Export → Prüfen INTAKT + Signatur gültig; jede Byte-Änderung in einer Protokollzeile ⇒ BRUCH mit
  Manifest-Fehler und Kettenbruch; neu signiert ohne Schlüssel nie INTAKT), PX-2 (Präfix auch nach weiteren Zeilen und
  Kürzung), PX-3 (E-38: neue Kette INTAKT auch nach Neustart, Vermerk verweist auf den letzten alten Hash, Archiv
  byte-gleich und schreibgeschützt), PE-E1 (Erinnerung genau einmal je Fälligkeit), Fremdschlüssel/unsigniert/kein
  Export, Datei-Roundtrips (Export-ZIP, Archiv, `ExportSpeicher` mit alter Datei), PK-1 mit Quelle, E-91, E-90.
  Gesamt ****780** (729 Unit + 51 Konsist, vorher 756; +24)**. Zeilen `main`: `:kern` 11 206 (vorher 10 624), `:ui` 9 080 (8 685), `:daten` 2 412 (2 178), `:app` 2 125 (1 931; `src/debug` 2 391, vorher 2 269), `:laufzeit` 2 128 (2 120), `:geraet` 1 682, `:waechter` 606, `:design` 1 131. versionCode bleibt 6.

### M6 Durchlauf 3 (Wochenbericht #54, Ausweg-Bewerter #67, Netzprotokoll #58, Auto-Revoke #16, Befunde, E-93…E-95) – Version 0.7.0 – 08.10.2026

- **Entscheidungen E-93…E-95** im Plan (eigener Commit): E-93 Export-Signatur HMAC (ECDSA/Fingerabdruck in §2.7/§4.6
  gestrichen), **E-94** Laufzeitwirkungen der Automaten als **zweite** Ausnahme zu E-29 (Vermerk im `Laufzeitpfad`,
  Konsist „genau zwei Ausnahmen“: E-91 nur `Kioskpfad`, E-94 nur `Laufzeitpfad`, „Ausnahme zu E-29“ nur dort;
  Eigenschaft „Laufzeitwirkung bei Protokollfehler: Besitzliste konsistent, Soll unverändert“), E-95 bestätigt.
  Offen 14 erledigt.
- **Wochenbericht #54** (`kern/bericht/Wochenbericht` + `Berichtsform`, `:daten/BerichtSpeicher` `zustand/berichte.json`,
  `:app/Berichtdienst`): Zeitraum 7 Tage; Zählung je Typ, Art (Melder-Titel) und Stufe; **Hinweise der Woche** =
  protokollierte HINWEIS-Ereignisse + Wächter-Zustände (einzige Sammelstelle, nie eine Benachrichtigung); „Nur gezählt“
  = Zustandswechsel (E-60/E-63), **entprellte Ereignisse** (neu im Ereignisstand) und **Laufzeitwirkungen (E-77**, neu:
  `Laufzeitumgebung.gezaehlt` je „‹Besitzer› setzen|zurücknehmen“); Wächter (offene Ausfälle, Ausfall-Zeilen der Woche,
  roter Ausweg-Zustand); Kette, Export (`exportZeile`), Stufe, Änderungen (Vorgangszeilen), SICHERHEIT-Zeilen,
  Kiosk-Nutzung (ausgeführte „Kiosk ein“/„Kiosk aus“). **WochenLauf** (7 d): Bericht ablegen (letzte 8), Zeile `BERICHT`,
  **eine** Benachrichtigung im Kanal `bericht` (`Meldeziel.WOCHENBERICHT`, Antippen ⇒ Seite), Zähler leeren. Seite
  **Wochenbericht** (aktueller Bericht vollständig, Verlauf als Kopfzeilen; „Jetzt erstellen“ ohne PIN, ohne Meldung,
  Zähler bleiben) statt Platzhalter, Weg über die Seite Protokoll.
- **Ausweg-Bewerter #67** (`kern/waechter/AuswegBewerter`, rein; `:app/Auswegdienst`): Zustand je Ausweg (PIN, Codes,
  Biometrie Klasse 3, Displaysperre-Notweg – gezählt **wie L2** über `Pruefstelle.ausstiege`; Export ≤ 7 Tage nur
  angezeigt). Vigils Biometrie-Schlüssel ist ein Fakt (`vorhanden() == false` ⇒ Biometrie zählt nicht – dieselbe
  Zählung mit angepasstem Fakt, PA-W1). Befund **WARNUNG** bei < 2 prüfbaren Auswegen, Protokoll nicht schreibbar (E-29),
  Protokollschlüssel fehlt (E-38), Keystore-Stufe SOFTWARE (E-45). Neuer Wächter-Eintrag `AUSWEGE` („Auswege und
  Schlüssel“, Abschnitt Abläufe) – **Zustand** (rot), nie Ausfall; Zustandszeile bei jeder Änderung, Mitteilung WARNUNG
  (`warnungen`, Antippen ⇒ Wächter-Detail) **einmal je Verschlechterung** (Merkmal in der Gesundheit); Lage-Zeile der
  Startseite „Ausweg: nur n prüfbar“. Lauf im 6-h-Takt, beim Dienststart und auf „Jetzt prüfen“; vor dem Abschluss der
  Einführung weder Mitteilung noch Zustandszeile (wie D2-3). Keine neue Ereignisart.
- **Netzprotokoll #58 (E-14):** Katalog-ID `network_logging` (Experte, Standard aus) und Maßnahme
  `setNetworkLoggingEnabled` **waren vorhanden**. `onNetworkLogsAvailable` reiht `NETZPROTOKOLL` mit Batch-Token ein;
  `:app/Netzdienst` holt auf dem Strang über `:geraet/Netzprotokolle` (einzige `retrieveNetworkLogs`-Stelle) DNS- und
  Connect-Metadaten **ohne Nutzdaten** (DNS: Name + Zahl der Antworten, keine Adressen; Connect: Adresse, Port),
  gefaltet je 10 min; `:daten/NetzprotokollSpeicher` (`waechter/netzprotokoll.jsonl`, atomar neu geschrieben) löscht
  **alles älter als 7 Tage** bei jedem Abruf und im Tageslauf, Obergrenze 5 000 Einträge/2 MiB
  (`kern/protokoll/Netzprotokoll`, Konstante `AUFBEWAHRUNG_TAGE = 7`, Konsist). Abschnitt **„Netzprotokoll (Experte)“**
  auf der Seite Sicherheitsprotokoll (an/aus, Zähler, KiB, letzte 20 Einträge, Aufbewahrungshinweis). Auswerter
  „Netzverkehr“ seit 16.10.2026 (siehe Kurzstatus „Feature-Runde 2“); das Netzprotokoll selbst bleibt ≤ 7 Tage.
- **Auto-Revoke #16:** Wächter-Seite „Systemfunktion aktiv/aus/nicht lesbar“ (aus dem Zustandstext), Detail mit
  Erklärtext und Einstellungen-Pfad („App-Aktivität bei Nichtnutzung pausieren“); weiter kein Ereignis.
- **M5-Gesamttest-Befunde 1/2/5** und **M6-D1/D2-Befunde** – Tabellen unten.
- Tests: gesamt **819** (763 Unit + 56 Konsist, vorher 780; +39): PB-W1 (PE7 erweitert: Zähler summieren genau),
  Wochenbericht Kiosk/Stufe/Änderungen, PA-W1, Bewerter-Regeln (Codes 0, E-29/E-38/E-45, einmal je Verschlechterung),
  PN-L1, Netzprotokoll falten/7 Tage, E-94-Eigenschaft, E-77-Zählung, Befund 5, Datei-Roundtrips `BerichtSpeicher` und
  `NetzprotokollSpeicher`, `M6ComposeTest` (Export, ExportPruefen intakt/Bruch, Wochenbericht, Kiosk-Weg, Auswege,
  Auto-Revoke, Netzprotokoll), Roborazzi `wochenbericht`, `export`, `export_pruefen` hell/dunkel (neu aufgenommen; dabei
  `waechter`, `einstellungen`, `einfuehrung_abschluss` wegen verankerter Rückmeldung/Kiosk-Knopf neu), Robolectric
  `StartOhneHauptfadenTest` (Dienste nicht auf dem Hauptfaden, `onCreate` < 100 ms, Empfänger < 100 ms, Manifest),
  `EmpfaengerOhneHauptfadenTest` (Empfänger < 100 ms, Laufzeit auf dem Strang, `WorkManager.isInitialized() == false`,
  Wachhund-Neubindung), `ViewModelTest` (Startseite beobachtet), Konsist +5 (E-29 genau zwei, WorkManager-Initializer
  entfernt, jede Route erreichbar, `retrieveNetworkLogs` nur `:geraet`, Aufbewahrung ≤ 7). Zeilen `main`: `:kern`
  11 661 (vorher 11 206), `:ui` 9 473 (9 080), `:daten` 2 539 (2 412), `:app` 2 421 (2 125; `src/debug` 2 490, vorher
  2 391), `:laufzeit` 2 199 (2 128), `:geraet` 1 723 (1 682), `:waechter` 606, `:design` 1 176 (1 131).
- **Platzhalter-Routen** jetzt 1: `Update` (M7).

### M7 Durchlauf 1 (Selbstupdate #63, Selbstprüfung #59, Prozessenden #60, Backup, Info/Update, E-96…E-99) – 08.10.2026

- **Entscheidungen E-96…E-98** im Plan (eigener Commit), **E-99** mit den M6-Gesamttest-Befunden.
- **Selbstupdate #63:** Regeln **rein in `kern/update/Updateregeln`** (Device Owner, keine Installationssperre
  `DISALLOW_INSTALL_APPS`, Datei ≤ 100 MiB, lesbare APK mit gültiger Signatur, **gleicher Paketname**, **identisches
  Signaturzertifikat** – gleiche Signer-Menge aus `GET_SIGNING_CERTIFICATES`, eine v3-Rotation gilt als fremd –, keine
  Test-Version (`testOnly`; `debuggable` nur, wenn die installierte App selbst debuggable ist), **versionCode strikt
  größer**); jede Regel mit Klartext (ERFUELLT/VERLETZT/OFFEN). Ablauf `kern/update/Selbstupdate`: Datei per SAF →
  **Kopie** in `noBackupFilesDir/selbstupdate` (`:daten/Updateablage`, Obergrenze schon beim Lesen, **Hash 1** beim
  Kopieren) → Regeln auf der Kopie → „Installieren“ nur mit **frischer PIN** (`Nachweisstelle.mitPin`) → alle Regeln
  **erneut** mit frischen Werten, Kopie muss gleichen Hash und gleiches Manifest haben → Session (`:geraet/Installierer`,
  `MODE_FULL_INSTALL`, `setAppPackageName`, `INSTALL_REASON_POLICY`, `setRequireUserAction(USER_ACTION_NOT_REQUIRED)`)
  → Kopie schreiben, **Hash 2** der geschriebenen Bytes → `hashGleich(Hash 1, Hash 2)` → erst dann `commit` mit dem
  Rücksender an `laufzeit/update/SelbstupdateEmpfaenger` (nicht exportiert, reiht nur ein; `PENDING_USER_ACTION` ⇒
  Session verworfen, nie ein Dialog). Ergebnis (`:app/Updatedienst`, auch im neuen Prozess): Zeile SICHERHEIT einmal je
  Session+Status (`zustand/update.json`), Erfolg ⇒ Wächter `SELBSTUPDATE` grün + Mitteilung „Update installiert:
  Version … (vc n)“ Kanal `bericht` (Antippen ⇒ Seite Update), Fehlschlag ⇒ Ausfall `SELBSTUPDATE` (Mitteilung WARNUNG
  über die Gesundheit, deutscher Grund aus `INSTALL_FAILED_…`). `MY_PACKAGE_REPLACED` ⇒ Boot-Abgleich (wie bisher).
  **L7:** Fakt `selbstupdateOffen` (offene eigene Sessions) – eine neue Installationssperre wird bei offener Session
  auch einzeln VERWEIGERT (`L7_INSTALL_SPERRE`), unlesbar ⇒ `FAKTEN_UNLESBAR`. Seite **Update** (Einstellungen →
  Update): Version, „APK wählen“, Prüfergebnis je Regel, „Installieren (mit PIN)“, Ergebnis.
- **Update-Probe:** Build-Typ `updateProbe` (= Debug, gleiche Debug-Signatur und Debug-Quellen, `versionCode` 8,
  `versionName` `0.7.0-probe`); `./gradlew :app:assembleUpdateProbe` ⇒ **`app/build/outputs/update-probe/
  app-updateProbe.apk`**.
- **Signatur-Selbstprüfung #59 (E-98)** im Start-Ablauf auf dem Strang (`:app/Betriebsdienst`, Regeln
  `kern/betrieb/Integritaet`): Release + `FLAG_DEBUGGABLE` ⇒ GEFAHR (PI-1), Debugger im Release ⇒ WARNUNG, eigener
  Signatur-SHA-256 ≠ `BuildConfig.RELEASE_FINGERPRINT` ⇒ GEFAHR + Startseite „Fremde Signatur“ (keine Ereignisart);
  Zeile ZUSTAND einmal je Ergebnis (`zustand/betrieb.json`). Debug: Status „kein Release-Fingerabdruck hinterlegt“.
  `tools/release-fingerprint.txt` (Kommentar + leere Zeile) ⇒ `BuildConfig.RELEASE_FINGERPRINT`;
  `assembleRelease` bricht leer ab (`pruefeReleaseFingerabdruck`, Zitat im Bericht). Kein Signing im Repo,
  `keystore.properties` in `.gitignore`.
- **Absturz-Erfassung #60:** `getHistoricalProcessExitReasons` beim Start, `setProcessStateSummary("vc=…")` trägt den
  versionCode; je auffälligem Ende (Absturz, nativ, Signal, ANR, Startfehler, Speichermangel, Ressourcen) **eine** Zeile
  ZUSTAND (Art, Zeit, versionCode, Beschreibung gekürzt, **kein Stacktrace**), Marke rückt erst danach vor, ≤ 10 je
  Start; Absturz/ANR ⇒ Mitteilung WARNUNG höchstens einmal je 24 h (Ziel Info).
- **Backup-Status:** `isBackupServiceEnabled` auf der Seite Info („aus – gut“ / „an – prüfen“).
- **Selbstschutz #62:** Maßnahme und Boot-Schritt bestanden schon (setzt `setUserControlDisabledPackages([vigil])` und
  `setUninstallBlocked`), der 6-h-Soll-Abgleich zieht jede Soll-ID nach. Neu: beide Teile einzeln zurückgelesen
  (`DpmZugriff.selbstschutzTeile`, Seite Info, Debug `selbstschutz_stand`). Am Emulator nie setzen (Liste unten).
- Seite **Info** vollständig (Version, versionCode, Commit, Build, Signaturstatus, Fingerabdruck gekürzt, Release-
  Fingerabdruck hinterlegt ja/nein, Backup, Keystore-Stufe, Selbstschutz, letzte Prozessenden, Module, Lizenzen);
  **Platzhalter entfernt** (`PlatzhalterSeite` ist jetzt die Testprobe `ui/src/test/…/SeitenProbe`), Konsist „keine
  Platzhalter“.
- **E-96:** `Fakten.biometrieAusstieg(System, Schlüssel)` – L2 zählt Biometrie nur mit Vigils gültigem Schlüssel
  (`BiometrieSchluessel.gueltig()` über `Eigenstand`); Warden-Vektoren: Feld abgebildet als „Biometrie als Nachweis
  eingerichtet“ (beide Seiten = Vektorwert), **kein** Ausschluss. **E-97:** `ui/gemeinsam/Lagebeobachtung`
  (`NeuLesenImVordergrund`) auf Wächter, Wächter-Detail, Export, Meldungen, Protokoll.
- Tests: gesamt **855** (vorher 819; +36): PU-1, PU-2, PI-1, E-96-Eigenschaft, L7-Session, Prozessenden, Sitzungs-
  ergebnis, Datei-Roundtrips `Updateablage`/`Updatemarken`/`Betriebsspeicher`, `InstalliererTest` und
  `SelbstupdateEmpfaengerTest` (Robolectric), `M7ComposeTest` (Update, Info), Konsist `M7RegelnTest` (PackageInstaller
  nur Installierer, `commit(` nur nach Hash 2, keine Platzhalter, `RELEASE_FINGERPRINT` nur aus der Datei, kein
  SHA-256-Literal), M6-Gesamttest-Befunde. Zeilen `main`: `:kern` 12 363 (vorher 11 661), `:ui` 9 828 (9 473),
  `:daten` 2 738 (2 539), `:app` 2 762 (2 421; `src/debug` 2 583), `:laufzeit` 2 260 (2 199), `:geraet` 1 938 (1 723),
  `:waechter` 629 (606), `:design` 1 176.

### M7 Durchlauf 2 (Release-Skript, r8test, Barrierefreiheit, Android 16, FRP-Konten, E-100…E-104) – Version 0.8.0 – 08.10.2026

- **Entscheidungen E-100…E-102** im Plan (eigener Commit), **E-104** (Nutzer: kein CI) mit der Barrierefreiheit.
  Abschnitt „Arbeitsregeln“ oben (E-102, E-104).
- **Signierung ohne Schlüssel im Repo (E-9):** `app/build.gradle.kts` liest `keystore.properties` **außerhalb** des
  Repos (Standard `~/.vigil-keys/keystore.properties`, `-PvigilKeystoreProperties=<datei>`); `signingConfigs.release`
  nur mit vollständiger Datei (v2 + **v3**, v1/v4 aus); `pruefeReleaseSignatur` + `pruefeReleaseFingerabdruck` an
  `preReleaseBuild`. Nachweis (Wegwerf-Pfad, keine Datei):
  ```
  > E-98: tools/release-fingerprint.txt enthält keinen Release-Fingerabdruck – assembleRelease abgebrochen. …
  > E-9: keine keystore.properties unter <wegwerf-pfad>/fehlt.properties – assembleRelease abgebrochen (kein
    Rückfall auf den Debug-Schlüssel). …
  BUILD FAILED
  ```
- **`tools/release.sh`** (+ `tools/apk-pruefen.sh`, gemeinsam mit `pruefeR8test`): Vorbedingungen, `tools/pruefen.sh`,
  `assembleRelease -PvigilReleaseSignatur=skript` (unsigniert), `apksigner sign` (v3; Lineage ⇒ v3-only `--lineage`),
  `verify --print-certs -v`, Zertifikat-SHA-256 = Fingerabdruck (sonst Exit 8), apkanalyzer (Dex, Manifest,
  R8-Mapping), `release/vigil-<v>-vc<n>.apk`, `release/mapping-vc<n>.txt`, `release/SHA256SUMS`, `--tag`. Passwörter
  nur per Umgebungsvariable. `--fingerprint-file` und `--ohne-tests` nur im Probelauf. Nachweise **nur mit zwei
  Wegwerf-Testschlüsseln** (`keytool` im Scratchpad des Agenten, Alias `test`, danach gelöscht – nie in
  `~/.vigil-keys/`, nie im Repo, nie in `tools/release-fingerprint.txt`):
  - ohne Schlüssel/Fingerabdruck:
    ```
    $ tools/release.sh --dry-run --keystore-properties <scratch>/fehlt.properties          # Exit 4
    release: Fehler: …/tools/release-fingerprint.txt enthält keinen Release-Fingerabdruck (E-98) – der Nutzer trägt
             ihn nach E-9 ein (docs/RELEASE-SCHLUESSEL.md)
    $ tools/release.sh --dry-run --fingerprint-file <scratch>/fp1.txt --keystore-properties <scratch>/fehlt.properties
    release: Fehler: keine keystore.properties unter <scratch>/fehlt.properties (E-9: …)        # Exit 5
    $ tools/release.sh --fingerprint-file x
    release: Fehler: --fingerprint-file nur im Probelauf (…)                                     # Exit 2
    ```
  - Wegwerf-Schlüssel 1, voller Probelauf (inkl. `tools/pruefen.sh`):
    ```
    release: Version 0.8.0 (versionCode 8) – PROBELAUF
    pruefen: Gradle-Wrapper ok (7a9ce74c…262c5d)
    apk-pruefen: sauber – debuggable=false, 4308 Klassen im Dex, … Mapping 5090 Klassen geprüft (…/app-r8test.apk)
    pruefen: grün – Debug-APK, Update-Probe und r8test aus diesem Lauf (Commit ee1d1f3e8c, …)
    release:   verify: Verified using v3 scheme (APK Signature Scheme v3): true
    release:   verify: Number of signers: 1
    release:   verify: V3.0 Signer: certificate DN: CN=Vigil Wegwerf-Testschluessel 1, O=NUR TEST
    release: Signatur gültig (v3), Fingerabdruck wie erwartet (b1adda24…eccae8), Lineage: keine
    apk-pruefen: sauber – debuggable=false, 4308 Klassen im Dex, … (…/vigil-0.8.0-vc8.apk)
    release: geschrieben: release/probelauf/vigil-0.8.0-vc8.apk (SHA-256 a6b68dd1…c484b),
             release/probelauf/mapping-vc8.txt, SHA256SUMS
    release: PROBELAUF fertig – nichts getaggt                                                  # Exit 0
    ```
  - falscher Schlüssel (Schlüssel 2 gegen Fingerabdruck 1) ⇒ Exit 8; **Rotation** (`apksigner rotate` 1 → 2,
    Probelauf mit `--lineage`):
    ```
    release: Zertifikat: de788aab…aae495 / erwartet: b1adda24…eccae8
    release: Fehler: Fingerabdruck weicht ab – …                                                # Exit 8
    $ apksigner rotate --out <scratch>/lineage --old-signer --ks wegwerf1.p12 … --new-signer --ks wegwerf2.p12 …
    $ tools/release.sh --dry-run --ohne-tests --lineage <scratch>/lineage --keystore-properties <scratch>/wegwerf2…
    release:   verify: V3.0 Signer: certificate DN: CN=Vigil Wegwerf-Testschluessel 2, O=NUR TEST
    release:   verify: V3.0 Signer: certificate SHA-256 digest: de788aab…aae495
    release:   Signer #1 in lineage certificate SHA-256 digest: b1adda24…eccae8
    release:   Signer #2 in lineage certificate SHA-256 digest: de788aab…aae495
    release: Signatur gültig (v3), Fingerabdruck wie erwartet (de788aab…), Lineage: 2 Signer in der Lineage   # Exit 0
    ```
    `verify --print-certs -v` zeigt den **signierenden** (neuen) Schlüssel; beide Signer stehen in
    `apksigner lineage --in <apk> --print-certs` (Signer #1 alt, #2 neu) – das Skript gibt beide aus und prüft, dass der
    neueste Lineage-Eintrag signiert. Ablauf für den Nutzer: `docs/RELEASE-SCHLUESSEL.md` „Schlüsselwechsel“.
- **Build-Typ `r8test`** (`initWith(release)`, R8 + Shrink, Debug-Signatur, kein Paket-Suffix, `debuggable=false`,
  Quellen `src/main` + `src/release`, `BuildConfig.R8TEST` nur für Info): `./gradlew :app:assembleR8test` ⇒
  **`app/build/outputs/apk/r8test/app-r8test.apk`** (0.8.0, vc 8, „Android Debug“-Zertifikat); `:app:pruefeR8test`:
  ```
  apk-pruefen: sauber – debuggable=false, 4308 Klassen im Dex, keine Debug-/Simulator-Klasse von Vigil,
  Mapping 5090 Klassen geprüft (app/build/outputs/apk/r8test/app-r8test.apk)
  ```
  Konsist `r8test ohne Debug-Quellen`. Gegenprobe: dieselbe Prüfung auf die Debug-APK meldet `debuggable=true`, alle
  `de.ble1st.vigil.debug.*`-Empfänger im Manifest und die Simulator-Klassen (Exit 3).
- **E-104 kein CI:** `.github/` entfernt; **`tools/pruefen.sh`** = Gradle-Wrapper-Prüfsumme
  (`gradle/wrapper/gradle-wrapper.jar.sha256`, offizieller Wert 9.7.1) + `pruefeModulgraph testDebugUnitTest lintDebug
  detekt assembleDebug assembleUpdateProbe assembleR8test pruefeR8test` unter `flock`, `--no-daemon`, JDK 25; README
  und Plan §6.4 angepasst; `tools/release.sh` ruft es als Vorbedingung.
- **Barrierefreiheits-Abnahme:** `BarrierefreiheitTest` (Robolectric) öffnet **jede Route** des NavHost (hell und
  dunkel) und prüft jede klick-/umschaltbare Fläche auf Beschreibung, Zielgröße ≥ 48 dp (äußere Layoutgröße inkl.
  `minimumInteractiveComponentSize`), Überschrift (erste = Seitentitel), doppelte Fokusstellen; Gegenprobe
  `erkenntMaengel`. `KontrastTokensTest`: **jedes** Farb-Token beider Modi und alle M3-Rollenpaare (Text ≥ 4,5:1,
  Nicht-Text ≥ 3:1, Vollständigkeit per Reflexion). `BarrierefreiheitKomponentenTest`: Live-Regionen, Karte als
  Einheit, Fokus-Reihenfolge. **Gefunden und behoben:** (1) Umriss dunkel `#808981` auf `surfaceBright` nur 2,99:1 ⇒
  `#838C84` (3,11:1); (2) Katalog „Experte“: Zeile **und** Knopf „Anzeigen“ – zwei Fokusstellen für eine Aktion ⇒
  nur die Zeile; (3) Statusaussage/Banner ohne Live-Region und in Einzelteilen gelesen ⇒ Live-Region (höflich) +
  `mergeDescendants`; (4) Karten in Einzelteilen gelesen ⇒ `mergeDescendants`; (5) Fokus-Reihenfolge Kopf → Inhalt →
  Rückmeldung explizit (`traversalIndex`), Rückmeldung als eine Einheit. Ohne Mangel: alle Symbolknöpfe beschriftet
  („Zurück“, „PIN löschen“), alle Ziele ≥ 48 dp. Roborazzi: 10 Seiten bei **200 %** (`*_200.png`), Info mit
  Betriebslage und Update neu (hell/dunkel).
- **Android 16:** `ErweiterterSchutzLeser` (`:geraet`, Interface = API-36-Weiche) mit `ErweiterterSchutzAb36`
  (`isAdvancedProtectionEnabled` + `registerAdvancedProtectionCallback`, Recht `QUERY_ADVANCED_PROTECTION_MODE`) und
  `OHNE` (Android 15); gewählt in **derselben** SDK-Weiche wie `setAutoTimePolicy` (`AndroidDpmZugriff.plattform`,
  Konsist „genau eine SDK-Weiche“ unverändert grün). `ErweiterterSchutzStand` liest beim Start, folgt dem Callback
  (Logzeile, keine Protokollzeile/Ereignisart). Seite Info: „Erweiterter Schutz (Android 16): an / aus / nicht
  verfügbar (Android 15) / nicht lesbar“. Kein Setter.
- **FRP-Konten (E-54):** `Einstellwerte.frpKonten` (Ziffern, ≤ 30 Stellen, ≤ 5, keine doppelt; `Wertmangel.FRP_KONTO`;
  `betroffen` ⇒ `frp_policy`), gespeichert in `zustand/werte.json`, `Massnahmenwerte.aus` ⇒ Maßnahme `frp_policy`
  und `Fakten.frpKonten`. Seite **Einstellungen → FRP-Konten**: Google-Konten des Geräts (`KontenLeser`, Typ
  `com.google`, nur Orientierung – die ID ist als DO nicht lesbar), Eingabe der Konto-ID (nur Ziffern) mit Erklärtext
  [Wissen: People API `people/me` › `metadata.sources.id`], Speichern/Entfernen **mit PIN**; steht `frp_policy` im Soll,
  setzt der Pfad die Richtlinie neu (`Auftrag.Einzeln`), sonst Hinweis „wirkt nach erneutem Anwenden der Stufe“.
  Ohne Konten bleibt `frp_policy` „nicht unterstützt“.
- **M7-D1-Befunde:** (1) `BuildConfig.COMMIT` mit `-dirty` bei geändertem Arbeitsbaum, Debug-APK/Probe/r8test aus
  einem Lauf (`tools/pruefen.sh`); (2) Knopf „Auswege prüfen (Wächter)“ beim E-99-Kopf; (3) `ui/gemeinsam/Zeitformat`
  (`08.10.2026, 18:33`) für Prozessende-Mitteilung, Update-Ergebnis, Start, Einstellungen, Export, Kiosk-Uhr; (4)
  Wächter-Detail zeigt SICHERHEIT-Zeilen, die mit dem Wächternamen beginnen (Selbstupdate); (5) Anleitung unten.
- **Version 0.8.0 (vc 8)**; Update-Probe automatisch **0.8.0-probe (vc 9)** (E-101).
- Tests: gesamt **889** (vorher 855): Barrierefreiheit (Routen hell/dunkel + Gegenprobe, Komponenten 3),
  Kontrast-Tokens 3, Roborazzi +14 Bilder-Tests, FRP (ViewModel PIN/Fakt, Mängel, Seite), Erweiterter Schutz (Fake +
  Robolectric-Hülle), FRP-Werte `:geraet`, Zeitformat, M7-D1-Befunde, Konsist r8test. Zeilen `main`:
  `:kern` 12 406 (vorher 12 363), `:ui` 10 012 (9 828), `:daten` 2 742 (2 738), `:app` 2 791 (2 762; `src/debug`
  2 583), `:laufzeit` 2 260, `:geraet` 2 028 (1 938), `:waechter` 629, `:design` 1 201 (1 176).

### M6-Gesamttest-Befunde (Bericht `GERAETETEST-VIGIL-M6-2026-10-08.md`) – Stand

| Befund | Stand |
|---|---|
| 1 Wochenlauf/Ausweg vor der Einführung | **erledigt**: Wochenlauf ⇒ „Einführung offen – kein Bericht, keine Meldung“ (Zähler laufen), Ausweg-Lage-Zeile und E-99-Kopf erst nach der Einführung; Robolectric-Test |
| 2 Präfix doppelt in „Hinweise der Woche“ | **erledigt** (`Berichtsformen.hinweise`); Test |
| 3 Startseite bei rotem Ausweg | **E-99**: Kopf „Achtung – Auswege prüfen.“ (Warnform); am Emulator wegen E-45 dauerhaft – **gewollt**; ViewModel-Test |
| 4 Kurzzeile „Ausfälle 0“ vs. Abschnitt | **erledigt**: eine Quelle `Wochenbericht.ausfalltext` („Ausfälle in der Woche: n (offen: m)“); Test |
| 5 Kiosk-Start ⇒ „Standard-App geändert“ | **erledigt**: Standard-Apps-Leser meldet bei Vigils Kiosk-Alias den eigentlichen Launcher weiter (kein Wechsel beim Start, keiner beim Beenden); Test |
| 6 Anleitung | **erledigt**: Vermerke in „Emulatortest M7 Dl. 1“ (push nach `Download/` nur mit `usb_file_transfer` kurz aus; `click-tile` nach Beenden: `remove-tile` + `add-tile`; Notfall-PIN-Abschnitt liegt auf der Seite Automatik in der Mitte) |
| 7 `netzprotokoll_stand` | **erledigt** (Debug): `ereignisse=` (Summe der Faltungen) neben `zeilen=`, ältester/neuester als Min/Max |

### M6-D1-Befunde (Bericht `GERAETETEST-VIGIL-M6-D1-2026-10-08.md`) – Stand

| Befund | Stand |
|---|---|
| 1 HOCH Seite Kiosk nicht erreichbar | **erledigt**: Knopf „Kiosk“ auf der Wächter-Seite (`zu_kiosk`); Konsist „jede registrierte Route erreichbar“ (`navigate(X…)` oder `Seite.ENUM`-Aufruf; ausgenommen Start, Platzhalter und begründet `Vorschau`/`NichtVerwaltet`). Eine Startseiten-Lage-Zeile bei aktivem Kiosk ist nicht gebaut (die Kiosk-Fläche liegt dann ohnehin vorn) |
| 2 Wachhund zählt Neubindungen | **erledigt**: `Prozessmarke.ersteBindung()` (statische Marke je Prozess) – nur die erste Anker-Bindung eines Prozesses sendet `ANKER_GEBUNDEN`; Test „Neubindung ohne Prozessneustart zählt nicht“. `wachhund_test` (Debug) zählt weiter direkt |
| 3 ANR in `Daten.<init>` aus `onCreate` | **erledigt** (mit M5-Befund 2): `onCreate` verdrahtet nur; Dienste/Daten/Keystore entstehen als erste Aufgabe auf dem Strang (`startenAufStrang`), `SecureRandom` lazy (Daten.kt:101 war `SicherZufall()`); Robolectric: `onCreate` < 100 ms, Bau nicht auf dem Hauptfaden (Bau-Faden statt Datei-Zähler – Abweichung) |
| 4 „Wird geprüft …“ rot | **erledigt**: neutrale Farbe (`onSurfaceVariant`) in PIN-Fläche und Code-Eingabe |
| 5 Anleitung | **erledigt**: Vermerke in „Emulatortest M6 (Gesamt)“ |

### M6-D2-Befunde (Bericht `GERAETETEST-VIGIL-M6-D2-2026-10-08.md`) – Stand

| Befund | Stand |
|---|---|
| 1 ExportPruefen bei BRUCH irreführend | **erledigt**: bei BRUCH/SIGNATUR_PASST_NICHT/UNPRUEFBAR/KEIN_EXPORT Präfix „nicht verlässlich – die Datei ist verändert oder nicht prüfbar“, Signatur „ok, Inhalt trotzdem verändert (die Signatur deckt nur das Manifest)“; Compose-Test |
| 2 Startseite zeigt alte Werte | **erledigt** für die Startseite: `DatenProtokoll.beobachten` zählt je geschriebener Zeile, `StartViewModel.beobachten` liest im Vordergrund entprellt (500 ms) neu. Andere Lage-Seiten lesen weiter beim Fortsetzen (Vorschlag: gleiches Muster in M7 für Wächter/Export) |
| 3 Erinnerung vor der Einführung | **erledigt**: `erinnerungPruefen` schweigt bis zum Abschluss der Einführung (Robolectric-Test) |
| 4 Debug E-89 / Erinnerung | **erledigt**: `kiosk_test --ez ein false --es simulation BIOMETRIE` ⇒ `VERWEIGERT … Nachweisquelle nicht zulässig`; `export_erinnerung --ez faellig true` setzt bewusst **nur** die Meldung (Anleitung) |
| 5 `${L} selbsttest` gibt es nicht | **erledigt**: Anleitung nutzt `${W} uhr_test` |

### M5-Gesamttest-Befunde (Bericht `GERAETETEST-VIGIL-M5-2026-10-08.md`) – Stand

| Befund | Stand |
|---|---|
| 1 Rückmeldungen am Seitenkopf bei gescrollter Seite unsichtbar | **erledigt** (M6 Dl. 3): `VigilSeite(rueckmeldung = …)` unten verankert (Snackbar-Farben, Live-Region) auf Reaktionen, Automatik, Wächter, Wächter-Detail, Einstellungen, Codes, Werte, Export, Kiosk, Wochenbericht |
| 2 ANR beim Prozessstart (`WorkManagerInitializer` auf dem Hauptfaden) | **erledigt** (M6 Dl. 3): `InitializationProvider` behält nur ProcessLifecycle, `WorkManagerInitializer` per `tools:node="remove"`; `LaufzeitAnwendung : Configuration.Provider` (WorkManager startet beim ersten `getInstance` auf dem Strang); Device-Admin-Empfänger, Prozessanker, Alarm- und Boot-Empfänger greifen erst **auf dem Strang** auf die Laufzeit zu; Nachweis: `StartOhneHauptfadenTest`, `EmpfaengerOhneHauptfadenTest` (< 100 ms, `WorkManager.isInitialized() == false` nach dem Empfänger-Aufruf), Konsist |
| 3 Wort-Dialog zeigt internen Code | **erledigt**: Wort-Dialog nur Klartext (Titel + „was tun“), Code nur noch im Urteil-Dialog |
| 4 „1 Tage“ | **erledigt**: `plurals au_tage` („1 Tag“, „3 Tage“) |
| 5 Termin nach „Täglicher Neustart aus“ bis zur Selbstheilung geplant | **erledigt** (M6 Dl. 3): Ursache – die Heilung hing nur an Aufträgen der **Oberfläche** (`Bedienung` → `Gesamtlauf.nachAuftrag`); der Test schaltete per Debug-`setzen` (eigener Weg). Jetzt heilt der **Pfad selbst** nach jedem ausgeführten Richtlinien-Auftrag jeder Herkunft (`Aenderungen(nachRichtlinie)` ⇒ `automatik.selbstheilung()` eingereiht); Test `M6Dl3PfadTest` |
| 6 Anleitung | **erledigt** (unten bei den Anleitungen M5 vermerkt) |

## Debug-Befehle für den Emulatortest (nur Debug-Build)

Alle Befehle: `adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.AenderungDebugReceiver --es befehl …`
(der Empfänger ist mit `android.permission.DUMP` geschützt, das hat nur die adb-Shell). Ausgabe:
`adb -s emulator-5556 logcat -d -s VigilDebug:I Vigil:I` (Zeilen beginnen mit dem Befehl, Ergebnis mit Urteil-Codes:
`AUSGEFUEHRT sollBestaetigt=… schritte=[<id> an|aus <GESETZT|ABWEICHUNG|UNLESBAR|…> ist=…]`, `VERWEIGERT codes=[…]`,
`BRAUCHT_FRISCHE_PIN ids=[…]`, `BRAUCHT_BESTAETIGUNG codes=[…]`, `ABGEBROCHEN grund=…`).

| Befehl | Extras | Wirkung |
|---|---|---|
| `setzen` | `--es id <katalogId> --ez ziel true\|false`, optional `--es herkunft OBERFLAECHE\|KACHEL\|REAKTION`, `--ez bestaetigen true`, `--es unlesbar alle\|<feld>` | Einzel-ID über den Änderungspfad (Standard OBERFLAECHE). Verlangt der Pfad einen frischen Nachweis, simuliert der Empfänger die PIN (Zeile `versuch=2`). `bestaetigen` bestätigt eine Prüfstellen-Rückfrage (Wort automatisch). `unlesbar` macht Fakten nur für diesen Auftrag unlesbar: `alle` oder `systemImes`, `aktiveIme`, `imeAllowlist`, `displaysperre`, `codesUebrig`, `pinSpeicherLesbar`, `notfallPakete`, `mobileDatenAn`, `komplexitaetNeueSperre`. Danach immer eine `ruecklesen`-Zeile. |
| `ruecklesen` | `--es id <katalogId>` | `ist` (vom Gerät), `unterstuetzt`, `imSoll`, `offen`, `deviceOwner` |
| `fakten` | optional `--es unlesbar …` | alle Fakten der Prüfstelle (`fakten: Fakten(…)`) und `zustand: deviceOwner=… afu=… anrufAktiv=… boot=… konten=… usbAbschaltbar=… selbstupdateSessions=… selbsttest=…` |
| `selbsttest` | – | Prüfstellen-Selbsttest erneut, Zeile `SELBSTTEST` ins Protokoll |
| `abgleich` | – | Soll-Abgleich (Herkunft ABGLEICH, nur verschärfend) für alle Soll-IDs |

**Seit M3 Dl. 1 zusätzlich:**

| Empfänger / Befehl | Extras | Wirkung |
|---|---|---|
| `AenderungDebugReceiver` `stufe` | `--es stufe ALLTAG\|FESTUNG` | Stufenwahl über den Pfad wie der Einführungsschritt, die IDs „Nie am Emulator setzen“ einzeln abgewählt (seit Dl. 3 ohne `factory_reset`, E-53); Debug-Nachweis, Rückfragen bestätigt |
| `AenderungDebugReceiver` `kachel` *(Dl. 3)* | `--es id usb_file_transfer\|neustart`, `--ez ziel true\|false`, `--ez oeffnen true` | `ziel true`: wie Antippen der Kachel (`Kachelschalter.antippen`; aus ⇒ `AUSGEFUEHRT …` mit Herkunft KACHEL, an ⇒ `ENTSCHAERFEN`); `ziel false`: Lockerung **direkt mit Herkunft KACHEL** durch den Pfad ⇒ `VERWEIGERT codes=[KACHEL_NUR_IN_APP]` (V-M3-05); `oeffnen true`: öffnet die `KachelEntschaerfenActivity` wie die Kachel. Danach `ruecklesen` |
| `OberflaecheDebugReceiver` `bildschirmschutz` | `--ez an false\|true` | FLAG_SECURE **global** aus/an (alle Activities und Dialoge, E-50; Debug-Build; Release immer an); wirkt beim nächsten Öffnen/Fortsetzen (Home + App) |
| `OberflaecheDebugReceiver` `export` | – | einfacher Export (E-46) ohne SAF-Dialog nach `/sdcard/Android/data/de.ble1st.vigil/files/vigil-protokoll-debug.zip`, setzt `letzterExportWandMs` |
| `OberflaecheDebugReceiver` `stand` | – | `pinGesetzt codesUebrig codesNotiert export stufe sollIds offen einfuehrungOffenSoll abgeschlossen sperreRestMs biometrieSchluessel frisch` (ohne Geheimnisse); seit Dl. 2 auch `aus zusatz debuggingImSoll hinweise` |
| `OberflaecheDebugReceiver` `werte` *(Dl. 2)* | – | gespeicherte Maßnahmenwerte und Gerätewerte `starkeAuthMs sperrzeitMs komplexitaet update` |
| `ProtokollDebugReceiver` `anhaengen` | `--ez kopf_ueberspringen true` | letzte Zeile ohne Kettenkopf ⇒ `Abbruch`, beim nächsten Start bereinigt |
| `ProtokollDebugReceiver` `schluessel` | – | Stufe von `vigil_protokoll_mac`, `vigil_pin_pfeffer` (+ `vigil_biometrie`, falls vorhanden) |

**Seit M4 Dl. 1** – `adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.LaufzeitDebugReceiver --es
befehl …` (Ausgabe `logcat -d -s VigilDebug:I VigilSignal:I VigilMelder:I VigilAnker:I VigilTakt:I Vigil:I`):

| Befehl | Extras | Wirkung |
|---|---|---|
| `sechs_stunden` | – | 6-h-Lauf jetzt: `sechs_stunden: Soll-Abgleich abweichend=… unlesbar=…; Kette Intakt; …` |
| `boot` | `--es anlass Neustart\|App-Update` | Boot-Abgleich jetzt; Zeile `boot: nach …: 9 Schritte, n gescheitert` und je Schritt `boot schritt <Name>: <Ergebnis>` |
| `kette_pruefen` | – | nur Kettenprüfung (#22): `kette_pruefen: Intakt(zeilen=…)` |
| `melder_test` | `--es stufe GEFAHR\|WARNUNG\|HINWEIS` | Testmeldung direkt an den Melder: `melder_test stufe=… kanal=gefahr\|warnungen\|keiner gepostet=true\|false` (HINWEIS ⇒ `kanal=keiner gepostet=false`) |
| `gesundheit` | – | je Wächter eine Zeile `gesundheit <WAECHTER> letzterLauf=… letzterErfolg=… ausfall=… seit=… gemeldet=…` |
| `signale` | – | Zähler des Verteilers: `signale: {BILDSCHIRM_AUS=…, ENTSPERRT=…} ereignisse={…}` |
| `abweichung_simulieren` | `--es id <katalogId>` | setzt die Maßnahme **am Kern vorbei** aus (Restriktion bzw. Gerätemerker; nur Debug) und startet den 6-h-Lauf: `… am Kern vorbei aus ok ist=false`, `sechs_stunden: …`, `… danach ist=true` (V-M4-09) |

**Seit M4 Dl. 2** – `adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.WaechterDebugReceiver --es
befehl …` (Ausgabe `logcat -d -s VigilDebug:I VigilWaechter:I VigilSignal:I VigilMelder:I Vigil:I`):

| Befehl | Extras | Wirkung |
|---|---|---|
| `lauf` | `--es id <WAECHTER>\|alle` | einen Wächter jetzt: `lauf BEDIENUNGSHILFEN: 2 Einträge, davon 1 Dritt-Apps, neu gemeldet 1, weg 0 ereignisse=1 ausfall=-`. Namen: `BEDIENUNGSHILFEN`, `BENACHRICHTIGUNGSZUGRIFF`, `GERAETEADMINS`, `AUTOFILL`, `OVERLAY`, `INSTALL_ERLAUBNIS`, `ADB`, `NUTZER_CA`, `SICHERHEITSPROTOKOLL`, `STANDARD_APPS` |
| `grundlinie_uebernehmen` | `--es id <WAECHTER>` | Grundlinie := Ist, gemeldet leer; **Debug ohne PIN** (`src/main` nur mit frischer PIN) |
| `zustand` | – | je Wächter `letzterLauf`, `ausfall`, `bekannt`, `gemeldet` (Namen), `fremdAktiv`; dazu `fremderDienst=` (#24) und `gezaehlt={…}` (E-60) |
| `seclog_test` | `--es tag TAG_…`, optional `--es daten "a\|b"` | synthetischer Sicherheitsprotokoll-Eintrag durch die Tag → Stufe-Tabelle (Herkunft „Debug-Test“, wird gesichert); ohne `daten` passende Beispielwerte (CA: `1\|CN=Vigil Test-CA`, `OS_STARTUP`: `orange\|enforcing`, fremde Verwaltung `com.fremd.verwaltung`) |

**Seit M4 Dl. 3** – derselbe `WaechterDebugReceiver` (`W=… .debug.WaechterDebugReceiver --es befehl`), Ausgabe
`logcat -d -s VigilDebug:I VigilWaechter:I VigilSignal:I VigilMelder:I VigilTakt:I Vigil:I`. Synthetische Befehle
(`uhr_test`, `datentraeger_test`, `konto_test`) laufen durch die echten Bewerter und die Pipeline, ändern aber
**keine** Grundlinie und keine Uhr-Marke; `lauf --es id` kennt jetzt auch `ZERO_TRUST`, `APP_PRUEFUNG`, `BERECHTIGUNGEN`,
`AUTO_REVOKE`, `KENNUNGEN`, `KONTEN`, `DATENTRAEGER`, `UHR`.

| Befehl | Extras | Wirkung |
|---|---|---|
| `app_pruefen` | `--es paket <pkg>` | Merkmale und Befunde (`quelle installer startsymbol rechte gewaehrt befunde verdaechtig`), dann `lauf APP_PRUEFUNG` |
| `zero_trust_abgleich` | – | Nachhol-Abgleich #12 jetzt (`lauf ZERO_TRUST: … neu n …`), danach `apps=Appstand(…)` |
| `freigeben` | `--es paket <pkg>` | `Auftrag.Pakete(freigeben, OBERFLAECHE)` durch den Pfad: `versuch=1: BRAUCHT_FRISCHE_PIN`, `versuch=2: AUSGEFUEHRT …` – **Debug ohne PIN** (Token simuliert; `src/main` nur mit frischem Nachweis) |
| `rechte_entziehen` | `--es paket <pkg>` | `Auftrag.Rechte(entziehen, REAKTION)` wie der Berechtigungs-Wächter: `AUSGEFUEHRT …` bzw. `VERWEIGERT codes=[L3_KRITISCHES_PAKET]`, `entzogen={…}` |
| `uhr_test` | `--el sprung_ms <ms>` (Standard 7200000) | erst `lauf UHR`, dann synthetische Messung „jetzt + Sprung“ durch den Uhr-Bewerter: `stufe=… sprung=… text=…`, Ereignis in die Pipeline; **Uhr am Emulator nie verstellen** |
| `datentraeger_test` | `--ez ein true\|false` | synthetische „Vigil-Test-Karte“ (UUID `VIGIL-TEST`) ein- bzw. ausgehängt gegen die echte Grundlinie (vorher einmal `lauf --es id DATENTRAEGER`) |
| `konto_test` | optional `--ez weg true` | synthetisches Konto `com.google (v…@gmail.com)` hinzu bzw. weg gegen die echte Grundlinie (vorher `lauf --es id KONTEN`) |
| `zustand` | – | wie Dl. 2, dazu `apps=Appstand(…)` und `uhr=Uhrstand(…)` |

**Seit M4 Dl. 4:** Seite **„Simulator (Debug)“** (App → Einstellungen → ganz unten; nur Debug-Build), je K-B-Ereignisart
ein Knopf (Beschreibung unter „M4 Durchlauf 4“). `grundlinie_uebernehmen` schreibt jetzt „Grundlinie übernommen (Debug,
ohne PIN)“. Der Simulator-Fall `SOLL_ABWEICHUNG` braucht eine gesetzte Soll-ID (nach der Einführung bzw. `${A} stufe`).

**Seit M5 Dl. 1** – `U=adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.AutomatikDebugReceiver --es
befehl` (Ausgabe `logcat -d -s VigilDebug:I VigilAutomatik:I VigilSignal:I VigilMelder:I Vigil:I`). Der Emulator hat
**keinen Sperrbildschirm** (`USER_PRESENT` kommt nie, M4-Gesamttest Befund 10): Befehle mit `--ez gesperrt true` laufen
durch einen eigenen Ausführer mit dem **Debug-Fakt „gesperrt“** – alles andere ist echt (Pfad, Besitzlisten, Alarme,
Pipeline, Reaktionstabelle, Neustart-Weg). Extras mit `|` in Einfachquotes **im** Remote-Befehl:
`adb -s emulator-5556 shell "am broadcast -n de.ble1st.vigil/.debug.AutomatikDebugReceiver --es befehl usb_state --ez
gesperrt true --es aoa 'Vigil|Testradio'"`.

| Befehl | Extras | Wirkung |
|---|---|---|
| `signal` | `--es art BILDSCHIRM_AUS\|BILDSCHIRM_AN\|ENTSPERRT\|BOOT`, optional `--ez gesperrt true\|false` | ein Automaten-Eingang: `signal … → <besitzer> setzen\|zurücknehmen [...]: AUSGEFUEHRT\|VERWEIGERT … besitz=[…]`, danach `besitzliste: {…}` |
| `usb_state` | `--ez connected true --ez gesperrt true`, optional `--ez zubehoer true`, `--es aoa '<Hersteller\|Modell>'` | Grundlinie „keine Daten“, dann die Flanke; `→ warte 3000 ms`, nach 3 s (Tag `VigilAutomatik`) `Ereignis USB_BEI_SPERRE/GEFAHR` (bei vertrautem AOA `/HINWEIS`, Nutzlast nennt den Prüfwert; die Reaktion läuft weiter); `aoa` gilt nur für diesen Befehl als verbunden |
| `zubehoer_merken` | `--es kennung '<k>'`, optional `--es name <n>` | wie Anstecken bei entsperrtem Gerät (Liste `zustand/zubehoer.json`) |
| `zubehoer_vertrauen` | `--es kennung '<k>'`, optional `--ez vertraut false` | **Debug ohne PIN** (`src/main`: Seite Automatik, Dl. 4); `Success(false)` = Kennung unbekannt |
| `zubehoer` | – | je Eintrag `zubehoer <k> name=… aoa=… vertraut=… gesehen=…` |
| `inaktivitaet_jetzt` | optional `--ez gesperrt true`, `--ez echt true` | Inaktivitäts-Alarm sofort (Termin = jetzt); `echt`: über `AlarmManager` und den echten `AlarmEmpfaenger` mit echtem Sperrzustand (am Emulator ⇒ nur neu planen) |
| `taeglich_jetzt` | optional `--ez gesperrt true` | Alarm des täglichen Neustarts sofort |
| `alarme` | – | je Alarm `alarm <ART> gebaut=… geplant=<FLAG_NO_CREATE> termin=… restMs=… versuche=…`, dazu `neustartmerker: Neustartmarke(boot, laufMs, anlass)` |
| `alarm_verlieren` | `--es art INAKTIVITAET\|TAEGLICHER_NEUSTART` | nur den `PendingIntent` absagen (Termin bleibt) – wie nach `force-stop` |
| `selbstheilung` | – | Termin-Selbstheilung #50 jetzt: `Termine geplant=[…] geplant <ART> um <t> …` |
| `frist` / `uhrzeit` | `--ei minuten 10\|30\|…` bzw. `--ei minute 0\|60\|…\|1380` | Automatik-Werte (Debug ohne PIN), gilt ab dem nächsten Planen |
| `besitzliste` | – | `besitzliste: {diebstahl_sperre=[…], usb_autosperre=[…]}` |
| `lage` | – | die Lage der Automaten (Soll, gesperrt, AFU, Anruf, Termine, Zubehör …) |

Der 6-h-Lauf (`${L} sechs_stunden`) endet jetzt mit `Termine geplant=[…]` statt „Termine: ab M5“; der Boot-Schritt
„Takte planen“ nennt zusätzlich die Automatik (`… ; <Befehle>; Termine geplant=[…]`).

**Seit M5 Dl. 2** – derselbe `WaechterDebugReceiver` (`W=… .debug.WaechterDebugReceiver --es befehl`), Ausgabe
`logcat -d -s VigilDebug:I VigilWaechter:I VigilSignal:I VigilMelder:I Vigil:I`. Synthetisch ist nur der Eingang –
Bewerter, Pipeline (Entprellung 60 s, Flutschutz, Protokoll), Reaktionstabelle und Melder sind echt.
`displaysperre_test`, `biometrie_test` und `boot_spur` ändern **keine** echte Grundlinie bzw. Boot-Spur.
`${W} lauf --es id` kennt jetzt auch `FEHLVERSUCHE`, `DISPLAYSPERRE`, `BIOMETRIE`, `BOOT_SPUR`.

| Befehl | Extras | Wirkung |
|---|---|---|
| `fehlversuch` | `--ei anzahl n` (1–20), optional `--ez richtig true` | n synthetische `onPasswordFailed`-Signale über den **echten** Verteiler (Zähler `waechter/fehlversuche.json` echt): je Signal `fehlversuch i: Signal PASSWORT_FALSCH`, `VigilWaechter: FEHLVERSUCHE: Fehlversuch i/5`; ab der Schwelle (5) `FEHLVERSUCHE_SCHWELLE` ⇒ Reaktion `NEUSTART_BFU` (**der Emulator startet neu** – nur angekündigt). `--ez richtig true` = ein `onPasswordSucceeded` (Zähler 0, Zustandszeile „Erfolgreich entsperrt nach n Fehlversuchen …“) |
| `displaysperre_test` | optional `--ez sicher true\|false` (Standard false), `--ei stufe 0\|65536\|196608\|327680`, `--ez soll true` | synthetischer Ist gegen die synthetische Grundlinie „sicher, hoch“: ohne Extras ⇒ `DISPLAYSPERRE_SCHWAECHER` GEFAHR „Displaysperre entfernt …“; `--ez sicher true --ei stufe 65536` ⇒ WARNUNG „geschwächt: hoch → niedrig“; `--ez soll true` ⇒ zusätzlich `SOLL_ABWEICHUNG` (`ids: required_password_complexity`). Zeile `displaysperre_test … eingespeist … protokolliert` und `echte Grundlinie unverändert […]` |
| `biometrie_test` | – | der echte Biometrie-Wächter gegen eine **Kopie** der Grundlinie („aktiv“) mit einem Kanarienschlüssel, der „ungültig“ meldet ⇒ `BIOMETRIE_NEU` GEFAHR; Zustandszeile „Kanarienschlüssel neu angelegt“; `echter Kanarienschlüssel vorhanden=false` am Emulator (keine Biometrie) |
| `boot_spur` | optional `--ez shutdown true\|false` (Standard true), `--ez safe true`, `--ei luecke n`, `--ez vigil true` | synthetischer Übergang „BOOT_COUNT − 1 − Lücke → jetzt“ durch den echten Bewerter: `shutdown false` ⇒ `UNERWARTETER_NEUSTART` HINWEIS (keine Meldung); `vigil true` ⇒ „von Vigil veranlasst“, nie unerwartet (PB-2); `safe true` ⇒ `ABGESICHERTER_START` WARNUNG (mit `safe_boot` im Soll GEFAHR); `luecke 1` ⇒ „vermutlich abgesicherter Modus“ WARNUNG. Zeile `boot_spur … meldungen=[…]`, `echte Spur unverändert …` |
| `notfall_pin_setzen` | `--es pin <6–16 Ziffern>`, optional `--ez entfernen true` | Notfall-PIN setzen/entfernen **ohne Haupt-PIN (nur Debug**; `src/main`: Einstellungen in Dl. 4 hinter frischer PIN): `Gesetzt`, `GleichHauptPin`, `Mangel`, `KeineHauptPin`. **Eingabe nur über den echten PIN-Dialog** (z. B. Einstellungen → „PIN prüfen“) |

**Seit M5 Dl. 3** – `U` (`AutomatikDebugReceiver`) und `W` (`WaechterDebugReceiver`), Ausgabe
`logcat -d -s VigilDebug:I VigilAutomatik:I VigilSignal:I Vigil:I`. Synthetisch sind nur SIM-Zustand, Netz und
Mobilfunkweg (eigener Ausführer mit Debug-Fakten); Automaten, Pfad, Besitzlisten, Alarme, Pipeline, Reaktionen echt.

| Befehl | Extras | Wirkung |
|---|---|---|
| `${U} sim_test` | `--ez gesperrt true` (Standard), `--ez echt_frist true` | schaltet den Notschalter ein (Debug ohne PIN), Grundlinie Slot 0 BEREIT, dann FEHLT ⇒ `SIM_ENTNOMMEN_GESPERRT` + Alarm `SIM_FRIST`; ohne `echt_frist` wird der echte Alarm abgesagt (sonst bricht der echte Ausführer am entsperrten Emulator ab) |
| `${U} sim_entsperrt` | – | Eingang `ENTSPERRT` mit offener Frist ⇒ „Reaktion abgebrochen … (das Ereignis bleibt)“ |
| `${U} sim_frist` | `--ez gesperrt true` | Frist-Ende jetzt, Slot 0 FEHLT ⇒ Reaktion nach der Frist (Standard `SPERREN`) |
| `${U} offline_test` | `--ei minuten n` (Standard 30), `--es schwellen 15,30,60,120` | Offline-Marke vor n min (Debug), Eingang `Takt` ohne Netz ⇒ `OFFLINE_SEIT` je erreichter Schwelle |
| `${U} netzweg_test` | `--ez mobilfunk true\|false`, `--ez gesperrt true`, `--ez soll true` | Netz-Automaten mit synthetischem Mobilfunkweg; `soll true` = nur Plan mit `wifi_state` im Soll (nichts ausgeführt, E-53) |
| `${U} funk_aus_jetzt` | `--es funk WLAN\|BT`, `--ez direkt true` | Leerlauf-Marken auf „Frist abgelaufen“, Alarm `FUNK_AUS` verarbeiten; `direkt` = `AndroidFunk.aus` (Device-Owner-Ausnahme belegen; danach `svc wifi enable`) |
| `${U} automatik_werte` | `--ez sim`, `--es schwellen`, `--ez wlan`, `--ez bt`, `--ei funk_minuten` | Automatik-Einstellungen **ohne PIN** (Debug), danach Termin-Selbstheilung |
| `${U} reaktion_setzen` | `--es art <ART> --es aktionen "MELDEN,SPERREN"` [`--es id <katalogId>`] bzw. `--ez standard true` | E-13 über den echten Pfad (OBERFLAECHE, simulierte PIN: `versuch=1 BRAUCHT_FRISCHE_PIN`, `versuch=2 …`), danach `jetzt=… eigen=… erlaubt=…` |
| `${W} ausfall_test` | `--es id <WAECHTER>` | E-84: Ausfall über die echte Gesundheit ⇒ Meldung `warnungen`, Deep-Link `Waechter/{id}` (einmal je Ausfall; `lauf --es id` meldet die Rückkehr) |
| `${W} dns_jetzt` | – | E-111/#68: DNS-Wächter jetzt prüfen (sonst Gnadenfrist 60 s nach dem Setzen bzw. 6-h-Takt): `dns_jetzt: Netz validiert (Privates DNS …)` bzw. `… nicht validiert – Nachmessung läuft` / `… zurückgesetzt (früherer Zustand)` |

**Seit M6 Dl. 1** – Kiosk über `U` (`AutomatikDebugReceiver`), Ausgabe `logcat -d -s VigilDebug:I Vigil:I
VigilSignal:I`; jede Ausgabe endet mit `kiosk_stand: Kioskstand(aktiv=…, strenge=…) lage=Kiosklage(erlaubt=…,
merkmale=…, startbildschirm=…) lockTaskModeState=0|1|2 besitz=[…] android=…` (0 = keiner, 1 = Kiosk/LOCKED).

| Befehl | Extras | Wirkung |
|---|---|---|
| `${U} kiosk_test` | `--ez ein true --es strenge STRENG\|STANDARD\|SCHNELL`, optional `--es herkunft OBERFLAECHE\|KACHEL\|REAKTION`, `--ez bestaetigen true`, `--es simulation NUR_PIN\|KEINER`, `--es fremd <paket>` | `Auftrag.Kiosk(ein)` durch den **echten** Pfad (L2 mit echten Fakten; `simulation` nimmt Auswege nur weg): `kiosk_test ein … versuch=1: AUSGEFUEHRT\|BRAUCHT_BESTAETIGUNG codes=[…]\|VERWEIGERT grund=… codes=[…]`; `bestaetigen` bestätigt die Rückfrage (Wort automatisch); ausgeführt ⇒ Kiosk-Bildschirm. `--ez ein false` = `Kiosk(aus)` mit **simulierter PIN** (`versuch=1: BRAUCHT_FRISCHE_PIN`, `versuch=2: AUSGEFUEHRT`) |
| `${U} kiosk_notruf_bestaetigen` | optional `--ez zuruecknehmen true` | L2C „Notruf im Kiosk geprüft“ **ohne PIN** (nur Debug; `src/main`: Seite Kiosk mit PIN). Kein Notruf-Test! |
| `${U} kiosk_austritt_simulieren` | – | derselbe Weg wie `onLockTaskModeExiting`: `kiosk_austritt_simulieren: wieder angeheftet` (bei aktivem Kiosk) bzw. `Kiosk regulär beendet` |
| `${U} wachhund_test` | `--ei anzahl 3` | n Prozessanker-Bindungen jetzt: `wachhund_test 1: Wachhund: 1 Prozessstart(s) in 60 s` … `3: Wachhund: 3 Prozessstarts in 60 s bei aktivem Kiosk – fortgesetzt (…)` bzw. `… bei ausgeschaltetem Kiosk – nur zur Information, nichts ausgelöst` (bis 1.1.2 `(Kiosk aus, nur Zustand)`) |
| `${U} startschleife_test` | `--ei anzahl 10` | **U-B1 (1.1.8):** n neue Instanzen der Kiosk-Fläche jetzt melden (wie `KioskActivity.onCreate`); ab 10 binnen 10 s Notausgang: `Kiosk-Bildschirm: Startschleife (10 Starts im Fenster) – Notausgang`, dann `Kiosk nach Startschleife gelöst: Kiosk-Bildschirm: Startgrenze 10 in 10 s erreicht` (Ausfall Kiosk, Protokoll „Kiosk gelöst (Startschleife): …“); die Bremse schweigt danach, bis 10 s lang keine neue Instanz kam |
| `${U} kiosk_stand` | – | nur die Stand-Zeile; seit 1.1.8 mit `startbildschirm=true\|false` (Alias) und `notrufWahl=<Paket>` (U-B2: Paket der Notruf-Wahl in der Freigabeliste, `null` = keine) |
| `${A} kachel --es id kiosk` | `--ez ziel true` (Antippen) bzw. `--ez ziel false` (Beenden mit Herkunft KACHEL), `--ez oeffnen true` | wie die Kachel: aus ⇒ `AUSGEFUEHRT` + Kiosk-Bildschirm bzw. `VERWEIGERT codes=[…, KACHEL_NUR_IN_APP]`; an ⇒ `ENTSCHAERFEN`; `ziel false` ⇒ `VERWEIGERT codes=[KACHEL_NUR_IN_APP]` |

Simulator (Einstellungen → „Simulator (Debug)“): Schalter **„Neustart unterdrücken (E-88)“** (Standard an) – kein
`reaktion_setzen … MELDEN` mehr vor den Neustart-Fällen nötig.

**Seit M6 Dl. 2** – `X=adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.ExportDebugReceiver --es
befehl` (Ausgabe `logcat -d -s VigilDebug:I Vigil:I`). Dateien liegen App-intern unter `files/` (`--es datei` = Name dort,
Standard `vigil-export-debug.zip`); Gegenprobe per `run-as` geht im Debug-Build: `${S} run-as de.ble1st.vigil ls files`.

| Befehl | Extras | Wirkung |
|---|---|---|
| `${X} export_debug` | – | signierter Export ohne SAF nach `files/vigil-export-debug.zip`, setzt `letzterExportWandMs`, Zeile SICHERHEIT; Log `export_debug: ok=true … bericht=Exportbericht(zeilen=…, bisN=…, archive=…, signiert=true, …)` |
| `${X} export_manipulieren` | `--es datei vigil-export-debug.zip` | Kopie `files/vigil-export-debug-manipuliert.zip`, **ein** Byte (Buchstabe) in der Mitte von `protokoll.jsonl` +1, Manifest/Signatur unverändert (V-M6-05) |
| `${X} export_pruefen` | `--es datei <name>` | Prüfung wie die Seite (nur lesen): `urteil=INTAKT signatur=GUELTIG kette=Intakt(…) mitMac=true praefix=Teil(bisN=…) …` bzw. `urteil=BRUCH … dateifehler=[Dateifehler(name=protokoll.jsonl, …)]` |
| `${X} schluessel_verlust_simulieren` | – | löscht `vigil_protokoll_mac` (**nur Debug**): `noetig=true kette=Unpruefbar(…)`; danach ist das Protokoll nicht schreibbar und Änderungen werden verweigert (E-29), bis zum E-38-Ausweg auf der Seite Export |
| `${X} export_erinnerung` | `--ez faellig true` | synthetische Erinnerung über den echten Melder (Kanal `bericht`, Antippen ⇒ Seite Export); ohne Extra der echte Lauf `Export-Erinnerung: ALT gemeldet` bzw. `… keine neue Fälligkeit` |

**Seit M6 Dl. 3** – derselbe `X` (`ExportDebugReceiver`), Ausgabe `logcat -d -s VigilDebug:I Vigil:I VigilTakt:I`;
außerdem `${U} kiosk_test --ez ein false --es simulation PIN|CODE|BIOMETRIE` (Beenden mit simuliertem Nachweis der Quelle;
BIOMETRIE ⇒ E-89 `VERWEIGERT grund=Nachweisquelle nicht zulässig …`, Kiosk bleibt).

| Befehl | Extras | Wirkung |
|---|---|---|
| `${X} wochenbericht_jetzt` | optional `--ez melden true` | Bericht jetzt wie „Jetzt erstellen“ (abgelegt, Zeile `BERICHT`, keine Meldung, Zähler bleiben); `melden true` = wie der Wochenlauf (Meldung Kanal `bericht`, Zähler geleert). Log `wochenbericht_jetzt …: <Kopfzeile> \| <Kurzzeile>` und je Abschnitt `wochenbericht <Titel>: …` |
| `${X} ausweg_test` | `--ei codes 0`, optional `--ez software true` | **echter** Bewerter-Lauf mit synthetisch angepassten Fakten (nur wegnehmen): `ausweg_test codes=0 …: 1 Auswege prüfbar – nur 1 von mindestens 2 … je={PIN=OK, CODES=FEHLT, …} lage=Ausweg: nur 1 prüfbar`; Zustandszeile, Mitteilung WARNUNG „Auswege prüfen“ (einmal je Verschlechterung); Startseite/Wächter-Seite zeigen den Befund bis zum nächsten echten Lauf |
| `${X} ausweg_stand` | – | echter Lauf ohne Anpassung (stellt den echten Zustand wieder her), dazu die Auswegfakten ohne Prüfstellen-Fakten (`schluesselstufe=SOFTWARE` am Emulator erwartet, E-45) |
| `${X} netzprotokoll_alt_einspeisen` | `--ei tage 8`, optional `--ei anzahl 3` | synthetische Einträge mit Zeitstempel vor n Tagen **direkt in die Datei** (am Bereinigen vorbei, nur Debug) |
| `${X} netzprotokoll_bereinigen` | – | wie der Tageslauf: `Netzprotokoll bereinigt: n entfernt` |
| `${X} netzprotokoll_stand` | – | `an=… ereignisse=… zeilen=… bytes=… aeltester=<ms> neuester=<ms> jetzt=<ms> aufbewahrungTage=7` |

**Seit M7 Dl. 1** – derselbe `X` (`ExportDebugReceiver`), Ausgabe `logcat -d -s VigilDebug:I Vigil:I VigilUpdate:I
VigilBetrieb:I`. Dateien: absoluter Pfad oder relativ zu `files/` der App; eine APK aus `/data/local/tmp` legt man so
ab (die App darf `/data/local/tmp` nicht lesen): `adb -s emulator-5556 shell "cat /data/local/tmp/probe.apk | run-as
de.ble1st.vigil sh -c 'cat > files/probe.apk'"`.

| Befehl | Extras | Wirkung |
|---|---|---|
| `${X} update_pruefen` | `--es datei probe.apk` | wie „APK wählen“ ohne SAF: Kopie, Hash 1, Log `update_pruefen probe.apk: ERLAUBT\|VERWEIGERT groesse=… sha256=…` und je Regel `regel <REGEL> <ERFUELLT\|VERLETZT\|OFFEN>: <Klartext>`; Zeile SICHERHEIT „Selbstupdate geprüft …“ |
| `${X} update_installieren` | `--es datei probe.apk --ez freigabe true` | prüfen und **ohne PIN** installieren (die Debug-Freigabe ersetzt den Nachweis; ohne `freigabe true` nur Prüfung). Log `update_installieren (Debug-Freigabe statt PIN): Gestartet(sessionId=…)`; danach startet Android Vigil neu |
| `${X} anzeige_setzen` | `--es name <Text>` und/oder `--es text <Text>` (Zeilen mit `\n`), `--ez name_leer true` / `--ez text_leer true` | 0.9.7: validiert, schreibt den Soll-Wert **ohne PIN** und führt `Einzeln(id, true)` je geänderter ID aus; Log nur Länge + Prüfwert (`anzeige_setzen organization_name: …`), danach Rücklesen |
| `${X} anzeige_lesen` | – | 0.9.7: Soll und Gerät beider Werte (Länge + Prüfwert), Rücklesen der ID und Soll-Zugehörigkeit |
| `${X} update_stand` | – | `update_stand: <Name> (<vc>) do=… offen=… letztes=<Ergebnis> start=… pruefung=…` |
| `${X} integritaet_jetzt` | – | `integritaet_jetzt: release=false debuggable=true debugger=false signer=1 erwartet=leer ⇒ KEIN_FINGERABDRUCK stufe=null eigener=… befunde=[]` (am Emulator erwartet) |
| `${X} exit_gruende` | – | rohe Prozessenden `exit grund=… art=… status=… zeit=… vc=… beschreibung=…` und `exit_gruende Erfassung: Prozessenden: n neu, Mitteilung ja\|nein` |
| `${X} backup_status` | – | `backup_status: isBackupServiceEnabled=false\|true\|null` |
| `${X} selbstschutz_stand` | – | `selbstschutz_stand: stoppGesperrt=… deinstallierenGesperrt=… imSoll=…` |

**Nie am Emulator setzen** (sperren adb, Installation, Netz oder den abgesicherten Start): `debugging`, `safe_boot`,
`usb_data_signaling`, `install_apps`, `uninstall_apps`, `apps_control`, `self_protection`, `wifi_state`,
`location_enforce`, `required_password_complexity`.
**Am Emulator live getestet (M8 Dl. 6, alle 10 an/aus, grün, `GERAETETEST-VIGIL-M8-D6-2026-10-11`):** die Liste
bleibt – der Test belegt, dass die Richtlinien wirken (u. a. `debugging` trennt adb sofort, Wiederherstellung
per Console-Snapshot), nicht dass sie bedenkenlos eingeschaltet bleiben dürfen. Am Produktivgerät (Core M6)
weiterhin nur gezielt und mit Ausweg.
**Erlaubt seit E-111:** `private_dns_enforced` (strenges Privates DNS) – der Prüfmechanismus (#68) setzt einen
Anbieter, der das Netz nicht validieren lässt, automatisch zurück (Rollback + 24-h-Loop-Schutz); am Emulator mit
echtem WLAN und iptables-Sperre des DoT-Ports live belegt (`GERAETETEST-VIGIL-111-2026-10-10`). Seit M8 Dl. 6
auch aus `NIE_AM_EMULATOR` im Code entfernt (war dort noch eingetragen).
**Erlaubt seit E-53:** `factory_reset` (sperrt nur „Zurücksetzen“ in den Einstellungen; der Snapshot-`reset` bleibt).
**Vermerk E-92:** `safe_boot` als **Kiosk-Laufzeitrestriktion** (Besitzer `kiosk`, nur während des Kiosks, beim Beenden
zurückgenommen) ist am Emulator zulässig; hängt der Kiosk, `tools/emulator.sh reset`. Als Soll-ID bleibt `safe_boot` verboten.
Ungefährlich: `usb_file_transfer`, `camera_dpm`, `keyguard_disable_secure_camera`, `nearby_streaming`,
`bluetooth_sharing`, `content_suggestions`, `dhcp_hostname`, `forensik_schutz` (App-Logik), `factory_reset`.

**Startzeilen:** Nach dem Boot startet der Prozess als Device Admin selbst; `Vigil: Protokoll beim Start: …` und
`Prüfstellen-Selbsttest …` stehen dann 5–20 s nach „Boot fertig“ schon im Puffer – vor `am start` kein `logcat -c`.

**V-M2-01 – Kette nach `emu kill` = Abbruch statt Bruch** (`ProtokollDebugReceiver`, wie Dl. 1): `--es befehl
anhaengen --ei anzahl 2000 --ei pause_ms 5` an `de.ble1st.vigil/.debug.ProtokollDebugReceiver`, währenddessen
`adb -s emulator-5556 emu kill`, Emulator neu starten. **Neu seit Dl. 2:** Beim Prozessstart prüft die App selbst
(`Vigil: Protokoll beim Start: Abbruch(…) → Intakt(…)`); danach `--es befehl pruefen` ⇒ `befund=Intakt`, und die
Zustandszeile „Schreiben unterbrochen“ steht im Protokoll. Erwartung nie `Bruch`.

**V-M2-02 – Restriktion setzen/rücklesen:**
1. `--es befehl fakten` ⇒ `deviceOwner=true … selbsttest=true`.
2. `--es befehl setzen --es id usb_file_transfer --ez ziel true` ⇒ `versuch=1: AUSGEFUEHRT sollBestaetigt=true
   schritte=[usb_file_transfer an GESETZT ist=true]`; `ruecklesen usb_file_transfer: ist=true … imSoll=true
   offen=false`; Gegenprobe `adb shell dumpsys device_policy | grep -A6 "Global Policies"` (API 35: die Restriktion
   steht dort als `UserRestrictionPolicyKey userRestriction_no_usb_file_transfer` mit `mValue= true`; „user
   restrictions“ liefert nichts, `grep no_usb_file_transfer` allein trifft auch den leeren „Local Policies“-Eintrag).
3. `--es befehl setzen --es id usb_file_transfer --ez ziel false` ⇒ `versuch=1: BRAUCHT_FRISCHE_PIN
   ids=[usb_file_transfer]`, `versuch=2: AUSGEFUEHRT … usb_file_transfer aus GESETZT ist=false`; `ist=false
   imSoll=false`.
4. Je eine Zeile für Keyguard-Bit, DPM-Methode und App-Logik: `keyguard_disable_secure_camera`, `camera_dpm`,
   `forensik_schutz` an und aus (wie 2/3).
5. `--es befehl setzen --es id dhcp_hostname --ez ziel true` ⇒ `GESETZT ist=true` (Rückruf kam) oder
   `UNLESBAR ist=null` (Rückruf nicht binnen 2 s, Soll `offen=true`) – beides ist vertragsgemäß, nie `ABWEICHUNG`.
   Danach wieder `ziel false`.
6. `--es befehl abgleich` ⇒ `AUSGEFUEHRT` (oder leer, wenn nichts abweicht); Herkunft ABGLEICH schaltet nie ab.

**V-M2-03 – unlesbarer Fakt ⇒ Verweigern:**
1. `--es befehl setzen --es id accessibility_ime_allowlist --ez ziel true --es unlesbar systemImes` ⇒
   `VERWEIGERT codes=[FAKTEN_UNLESBAR]`; `ruecklesen … ist=false imSoll=false` (nichts geändert).
2. Dasselbe mit `--es unlesbar alle` ⇒ `VERWEIGERT codes=[FAKTEN_UNLESBAR] grund=Fakten nicht lesbar`.
3. Gegenprobe ohne Prüfregel: `--es befehl setzen --es id usb_file_transfer --ez ziel true --es unlesbar alle` ⇒
   `AUSGEFUEHRT` (keine Regel braucht Fakten), danach `ziel false` zurück.

**Seit 1.1.0 (F-Rufumleitung)** – `WaechterDebugReceiver` (Ausgabe `logcat -d -s VigilDebug:I VigilWaechter:I
VigilRufumleitung:I`); Prüftabelle `docs/changelog-teile/1.1.0-rufumleitung.md` §6:

| Befehl | Extras | Wirkung |
|---|---|---|
| `rufumleitung_test` | `--ei slot 1\|2 --ez an true\|false`, optional `--ez gesperrt true\|false`, `--ez neu true`, `--ez sofort true` | der echte Wächter mit synthetischer Lage (echte Abos, der Slot mit dem gewünschten Indikator, ohne SIM ein Abo `debug-<slot>`; `neu` = neues Abo; `sofort` = „aus“ ohne 5 min Ruhe); Ereignis, Benachrichtigung, Protokoll und Grundlinie echt |
| `rufumleitung_signal` | `--ei slot <n> --ez an true\|false` | ein Rückruf in die echte Wache (nur aktiver Slot): Signal nach 5 s, Leser mit echtem Sperrzustand |
| `rufumleitung_lesen` | – | Wache (angemeldet, Rückrufe, Werte), Lage des Lesers, Grundlinie |
| `simulieren` | `--es art RUFUMLEITUNG_AN\|RUFUMLEITUNG_AUS` | Simulator-Fall gegen eine Grundlinien-Kopie |

**Seit 1.1.0 (F-Eingriffswerkzeuge)** – `WaechterDebugReceiver` (Ausgabe `logcat -d -s VigilDebug:I VigilWaechter:I`);
echter Auslöser `adb install testapk/build/outputs/apk/eingriff/testapk-eingriff.apk`; Prüftabelle
`docs/changelog-teile/1.1.0-eingriffswerkzeuge.md` §6:

| Befehl | Extras | Wirkung |
|---|---|---|
| `eingriff_test` | optional `--es befund <BEFUND>` (mit `--es paket <pkg>` für App-Befunde), `--es tags <ro.build.tags>`, `--es typ <ro.build.type>` | der echte Wächter für einen Lauf mit erfundenem Befund und/oder Systembau; Ereignis, Benachrichtigung, Protokoll, Grundlinie echt; der nächste normale Lauf liest wieder den echten Stand |
| `eingriff_pruefen` | `--es paket <pkg>` | Manifest-Metadaten und Zip-Verzeichnis einer App direkt prüfen (ohne Merkmal, ohne Ereignis) |
| `eingriff_lesen` | – | Systembau, Zusammenfassung, offene und vertraute Befunde der Grundlinie |
| `eingriff_vertrauen` | `--es paket <pkg>\|@system` | vertrauen ohne PIN (nur Debug) |
| `simulieren` | `--es art EINGRIFFSWERKZEUG\|EINGRIFF_INDIZ` | Simulator-Fall gegen eine Grundlinien-Kopie |

**Seit 1.1.0 (F-Kamera/Mikrofon bei Sperre)** – `WaechterDebugReceiver` (Ausgabe `logcat -d -s VigilDebug:I
VigilWaechter:I VigilSensor:I VigilLauscher:I`); echter Auslöser `testapk/build/outputs/apk/lauscher/testapk-lauscher.apk`
(`adb shell am start -n de.ble1st.vigil.testapp.lauscher/.Start --es sensor mikrofon|kamera --ei verzoegerung 5 --ei
sekunden 150 [--ei runden n --ei pause s]`, danach `adb shell input keyevent KEYCODE_SLEEP`; Rechte per `pm grant`);
Prüftabelle `docs/changelog-teile/1.1.0-kamera-mikrofon-sperre.md` §6:

| Befehl | Extras | Wirkung |
|---|---|---|
| `sensor_sperre_test` | `--es sensor kamera\|mikrofon --ez an true\|false`, optional `--ez bildschirm_aus <b>`, `--ez gesperrt <b>` (je Standard `true`), `--ez anruf <b>`, `--ez stumm <b>`, `--ei sekunden <s>` (Standard Kamera 5, Mikrofon 20), `--ez neu true` | der echte Wächter für einen Lauf mit vorgetäuschten Rückrufen und Lage (Sensor belegt, gesperrt und Bildschirm aus seit `sekunden`); ohne `neu` Fortsetzung der gespeicherten Phase/Sitzung (Steigerung prüfbar), `an false` beendet die Sitzung, `gesperrt false` die Phase; Ereignis, Benachrichtigung, Protokoll, Grundlinie echt |
| `sensor_sperre_lesen` | optional `--ez neu true` | Wache (angemeldet, belegte Kameras, Aufnahmen, Sperrphase), Lage des Lesers, Grundlinie, Wochenzeile; `neu` meldet vorher ab und wieder an (Lecktest) |
| `simulieren` | `--es art KAMERA_BEI_SPERRE\|MIKROFON_BEI_SPERRE` | Simulator-Fall gegen eine Grundlinien-Kopie |

**Seit 1.1.0 (F-Bildschirmübertragung)** – `WaechterDebugReceiver` (Ausgabe `logcat -d -s VigilDebug:I VigilWaechter:I
VigilAnzeige:I VigilAnzeigeTest:I`); echte Auslöser `adb shell settings put global overlay_display_devices
1280x720/320` (Entfernen: `adb shell settings delete global overlay_display_devices`, sicher: `…/320,secure`) und
`testapk/build/outputs/apk/anzeige/testapk-anzeige.apk` (`adb shell am start -n
de.ble1st.vigil.testapp.anzeige/.Start --es art virtuell|aufnahme --ei verzoegerung 5 --ei sekunden 30`; bei
`aufnahme` den Zustimmungsdialog per uiautomator bestätigen); Prüftabelle
`docs/changelog-teile/1.1.0-bildschirmuebertragung.md` §6:

| Befehl | Extras | Wirkung |
|---|---|---|
| `anzeige_test` | `--es art extern\|virtuell\|uebertragung\|simuliert\|aufnahme --ez an true\|false`, optional `--es name <n>` (Standard „Vigil-Test“), `--ez sicher <b>` (Standard `false`), `--ez gesperrt <b>` (Standard `true`), `--ez bildschirm_aus <b>` (Standard `false`), `--ei breite <px> --ei hoehe <px>`, `--ez neu true` | der echte Wächter für einen Lauf mit der echten Lage und einem vorgetäuschten Ziel (seit 3 s; `extern` mit erfundener Hersteller-Kennung); ohne `neu` Fortsetzung der gespeicherten Sperrphase (keine Doppelmeldung, Steigerung prüfbar), `an false` beendet eine offene Sitzung (Zeile mit Dauer); Ereignis, Benachrichtigung, Protokoll, Grundlinie echt |
| `anzeige_lesen` | optional `--ez neu true` | Wache (angemeldet, Aufnahme-Rückruf, Ziele mit Schlüssel, eingebaute, entfernte, verborgene IDs, Aufnahme, Sperrphase, Simulation, Route), Lage des Lesers, Grundlinie, Wochenzeile; `neu` meldet vorher ab und wieder an (Lecktest) |
| `anzeige_vertrauen` | `--es schluessel <k>` (aus der Meldung, „Target ID“) | vertrauen ohne PIN (nur Debug); die Aufnahme (`aufnahme`) lässt sich nicht vertrauen |
| `simulieren` | `--es art BILDSCHIRM_UEBERTRAGUNG` | Simulator-Fall gegen eine Grundlinien-Kopie (externer Bildschirm mit sicherer Ausgabe bei Sperre ⇒ WARNUNG) |

**Seit 1.1.0 (F-WLAN-Wächter)** – `WaechterDebugReceiver` (Ausgabe `logcat -d -s VigilDebug:I VigilWaechter:I
VigilWlan:I VigilSignal:I`); echte Auslöser: das offene Emulator-Netz „AndroidWifi“ (`adb shell cmd wifi status` zeigt
`Security type: 0`; Neuverbindung mit `adb shell svc wifi disable` und `adb shell svc wifi enable`, gesperrt nach
`input keyevent KEYCODE_SLEEP`), die Richtlinie „Nur gesicherte WLANs“ (trennt „AndroidWifi“ sofort) und eine
Evil-Twin-Konfiguration ohne Zugangspunkt (`adb shell cmd wifi add-network VigilTest wpa2 passwort123`, dann
`adb shell cmd wifi add-network VigilTest open`; `cmd wifi list-networks`, Aufräumen `cmd wifi forget-network <id>` –
Vigil sieht sie ohne Standortrecht **nicht**, seit 1.1.11 mit „Netznamen prüfen“ bei offener WLAN-Seite schon);
Prüftabelle `docs/changelog-teile/1.1.0-wlan-waechter.md` §8, für das Standortrecht `1.1.11-wlan-standort.md` §7:

| Befehl | Extras | Wirkung |
|---|---|---|
| `wlan_test` | optional `--es sicherheit offen\|wep\|owe\|wpa2\|wpa3\|eap\|unbekannt` (Standard `offen`), `--es ssid <s>` (lesbarer Netzname wie mit Standortrecht – nur Speicher, gespeichert der Prüfwert), `--es frueher <art>` (dasselbe Netz vorher mit dieser Sicherheit ⇒ Verlauf für Zwilling/Herabstufung), `--ez gesperrt <b>` (Standard `true`), `--ez anmeldeseite <b>`, `--ei frequenz <MHz>` (Standard 2437), `--ez mindest <b>` („Nur gesicherte WLANs“ im Soll und wirksam vortäuschen), `--ez neu true` (neue Verbindung), `--ez trennen true` | der echte Wächter für einen Lauf mit der echten Lage und einer vorgetäuschten Verbindung (seit 3 s); ohne `neu` Fortsetzung derselben Verbindung (keine Doppelmeldung), `trennen` trennt sie (Flattern ≤ 10 s prüfbar); Ereignis, Benachrichtigung, Protokoll, Grundlinie echt |
| `wlan_lesen` | optional `--ez neu true` | (1.1.11: dazu Recht, Standortfunktion, Betriebsart, Zahl gespeicherter Netze; Namen und BSSID nie im Klartext – „‹lesbar›“ + Prüfwert) was Android **ohne Standortrecht** herausgibt – je Weg (Rückruf der Wache, synchrones `getNetworkCapabilities`, `getConnectionInfo`) Netzname, BSSID, `networkId`, Sicherheitsart, Frequenz, Standard; Zahl der gespeicherten Netze (`getConfiguredNetworks`, ohne Standortrecht 0); Wache, Lage, Grundlinie, Wochenzeile; `neu` meldet vorher ab und wieder an (Lecktest) |
| `wlan_vertrauen` | `--es schluessel <k>` (Feld „Network ID“ der Meldung oder `<Prüfwert>-<Art>`) | vertrauen ohne PIN (nur Debug); ohne Netzschlüssel `false` |
| `wlan_ort` (1.1.11) | `--es fall entzug\|standort_aus\|aktiv\|aus` | ein Lauf mit vorgetäuschter Betriebsart „Netznamen prüfen“ ⇒ Zustandszeilen (je Art höchstens einmal in 24 h) |
| `wlan_konfig` (1.1.11) | `--es ssid <s>`, optional `--es sicherheit offen\|wep\|owe\|wpa2\|wpa3` (Standard `wpa2`), `--ez feste_mac true`, `--ez weg true`, `--ez leeren true` | gespeicherte WLANs vortäuschen (zu den echten), ein Lauf mit „Netznamen prüfen“ aktiv: erstes Lesen = Grundlinie, neues offenes Netz mit dem Namen eines gesicherten ⇒ `WLAN_ZWILLING` GEFAHR; Log nur mit Prüfwert |
| `simulieren` | `--es art WLAN_UNSICHER\|WLAN_ZWILLING` | Simulator-Fall gegen eine Grundlinien-Kopie (offenes WLAN bei Sperre ⇒ WARNUNG; mit erfundenem Netznamen, den die Kopie als WPA3-Netz kennt ⇒ GEFAHR) |

**Seit 1.1.0 (F-Netzprotokoll-Auswertung)** – `WaechterDebugReceiver` und `AuswerterDebugReceiver` (Ausgabe
`logcat -d -s VigilDebug:I VigilWaechter:I Vigil:I`); echte Auslöser: Netzprotokoll (Experte, PIN) an, DNS-Verkehr der
Shell `adb shell ping -c 1 -W 1 <name>` (Schlüssel `android.uid.shell:2000`, Anzeige „Shell“), dann
`adb shell dpm force-network-logs` (Stapel sofort; ≥ 10 s zwischen zwei Aufrufen), Sperre mit `input keyevent
KEYCODE_SLEEP`; DoT echt nur, falls `adb shell nc` vorhanden (`nc -w 2 1.1.1.1 853 </dev/null` – prüfen); Lernzeiten
(3 Tage je App, 7 Tage Sperre, 24-h-Schutzfenster der Etiketten) überbrücken `--ei vor_tagen` und
`netzauswertung_beginn`; Prüftabelle `docs/changelog-teile/1.1.0-netzauswertung.md` §8:

| Befehl | Extras | Wirkung |
|---|---|---|
| `netzverkehr_einspeisen` (Auswerter) | wie bisher `--es paket`, `--es domains`, `--ei ohne_name`, `--ei vor_tagen`, `--ez immer`; neu `--es verbindungen "1.1.1.1:853,[2606:4700:4700::1111]:443"` (ohne DNS-Namen im Stapel; `--ez mit_namen true` mit), `--ei vor_minuten n`, `--ei wiederholen n` (alles n-mal im Sekundenabstand), `--ez gesperrt true\|false` (Zeitraum des Stapels ± 1 min im Sperrverlauf vortäuschen) | synthetischer Stapel durch denselben Pfad wie ein echter (`Netzverkehrdienst.aufnehmen` → Wächter `NETZ_AUSWERTUNG`) |
| `netzauswertung_lauf` | – | Wächterlauf (Zustand, Gesundheit; wertet nichts aus) |
| `netzauswertung_lesen` | optional `--es paket <p>` | Bereitschaft, Bilanz (offene Befunde, Vertrauen, Lernzeiten, Stapelmarken), Sperrverlauf, Wochenzeile; mit `paket` Zähler, Etiketten, Sperrspur, Meldungen – ohne Domains, Adressen, Ports |
| `netzauswertung_vertrauen` | `--es paket <p>` | vertrauen ohne PIN (nur Debug) |
| `netzauswertung_beginn` | optional `--ei vor_tagen n` (Standard 8) | Beginn der Auswertung zurückdatieren (Schutzfenster der Etiketten und Lernzeit „Verkehr bei Sperre“ vorbei) |
| `simulieren` | `--es art NETZ_NEUE_ZIELE\|NETZ_BEI_SPERRE\|NETZ_DNS_UMGEHUNG` | der echte Wächter gegen eine Kopie (6 neue Domains ⇒ HINWEIS, 25 Anfragen in einer Sperrphase ⇒ WARNUNG, DoT zu 1.1.1.1 ⇒ WARNUNG) |

## Emulatortest M3 (Gesamt) – Anleitung für Sonnet

Fasst die Karten aus Dl. 1, 2 und 3 zusammen (die Einzelanleitungen Dl. 1/2 sind hierin aufgegangen). Grundlage:
`tools/emulator.sh reset` (Snapshot `vigil-do-basis`), Debug-APK 0.4.0 installieren, `am start -n
de.ble1st.vigil/.MainActivity`. Abkürzungen: `B=adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.`,
Ausgabe `adb -s emulator-5556 logcat -d -s VigilDebug:I Vigil:I`. Bedienung per `uiautomator dump` + `input tap`. Seit
Dl. 3 ist **jede** Seite FLAG_SECURE: für `uiautomator`/Fotos vorher `${B}OberflaecheDebugReceiver --es befehl
bildschirmschutz --ez an false` und Home + App (am Ende wieder `--ez an true`; `uiautomator dump` funktioniert auch
mit FLAG_SECURE, nur Bildschirmfotos nicht).
**Test-PIN:** nur als ‹PIN› (neue PIN ‹PIN2›); nie Ziffern, Codes oder das Bestätigungswort im Klartext in Berichten.
**Nur in der Vigil-App testen** – keinen Anruf auslösen, nie Dialer/Notruf; die Anruf-Regel des Neustarts ist per
Unit-Test belegt (`NeustartVonHandTest`, `KachelUndPinVergessenTest`).

**Zerstörende Karten (nur angekündigt, danach `tools/emulator.sh reset`):** „ADB-Sperre jetzt setzen“ und „Alltag
anwenden“ mit Schalter „ADB-Sperre jetzt“ **an** (adb getrennt). **Neustart-Kachel mit ‹PIN›:** der Emulator startet
neu – harmlos (kein Datenverlust), aber danach ist der Prozess frisch: warten bis `sys.boot_completed=1`; läuft der
Emulator nicht mehr, `tools/emulator.sh start` (Kaltstart **ohne** Snapshot, der Gerätestand bleibt). Nach dem
Neustart ist das Gerät BFU – einmal entsperren (Wischen, der Emulator hat keine sichere Sperre).

**Kachel-Testweg:** zuerst `adb -s emulator-5556 shell cmd statusbar help | grep -i tile`. [Wissen, ungeprüft]
API 35 kennt `add-tile`, `remove-tile`, `click-tile`. Dann:
`adb shell cmd statusbar add-tile de.ble1st.vigil/de.ble1st.vigil.laufzeit.kachel.UsbUebertragungKachel` (bzw.
`…NeustartKachel`), Klick per `adb shell cmd statusbar click-tile <dieselbe Komponente>`, Zustand per `adb shell
dumpsys statusbar | grep -A3 -i vigil` oder `cmd statusbar expand-settings` + `uiautomator dump`. Fehlt `click-tile`:
Debug-Befehl `${B}AenderungDebugReceiver --es befehl kachel …` (gleiche Logik `Kachelschalter.antippen`) und
`--ez oeffnen true` (öffnet die Entschärfen-Activity wie die Kachel; `am start` geht nicht, die Activity ist nicht
exportiert).

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| Start (M0-Befund 2) | App öffnen | „Einführung offen.“ mit Satz, Knopf „Einführung fortsetzen“, Lage-Karte (Stufe keine, Export noch nie, Protokoll „intakt (Zeilen: n)“); Bildschirmfoto nur mit `bildschirmschutz` aus (V-M3-07) |
| V-M3-01 a PIN | „Einführung fortsetzen“; `input keyevent BACK` | „Schritt 1 von 5“ bleibt (Zurück verschluckt). `123456` + „Weiter“ ⇒ „Eine fortlaufende Folge …“; Test-PIN, „Weiter“, andere 6 Ziffern, „PIN speichern“ ⇒ „verschieden“; Test-PIN zweimal ⇒ „Schritt 2 von 5“; Protokoll: Zeile `SICHERHEIT` „PIN gesetzt“ |
| V-M3-07 FLAG_SECURE überall | auf **jeder** Seite (Start, Schutz, Katalog, Protokoll, Einstellungen, Info, PIN-Schritt) und bei offenem Dialog (z. B. Protokollzeile, Wort-Dialog) `adb exec-out screencap -p > s.png`; `dumpsys window windows \| grep -i -E "mCurrentFocus\|fl=.*SECURE"` | Bild schwarz/leer, jedes Vigil-Fenster (auch Dialogfenster) mit `SECURE`. Für Fotos: `${B}OberflaecheDebugReceiver --es befehl bildschirmschutz --ez an false`, Home + App ⇒ Foto sichtbar (auch Dialoge, die danach geöffnet werden); danach `--ez an true`, Home + App ⇒ wieder schwarz |
| V-M3-01 b Codes | „Codes erzeugen“ | 5 Codes `XXXX-XXXX`; „Weiter“ erst nach Schalter „notiert“; danach „Schritt 3 von 5“; `${B}OberflaecheDebugReceiver --es befehl stand` ⇒ `codesUebrig=5 codesNotiert=true` (Codes nie notieren/fotografieren) |
| V-M3-01 c Export | **ohne SAF-Automatisierung:** `${B}OberflaecheDebugReceiver --es befehl export`; dann Home + App öffnen | Log `export: ok=true datei=/storage/emulated/0/Android/data/de.ble1st.vigil/files/vigil-protokoll-debug.zip bytes=… letzterExportWandMs=…`; `adb pull` der Datei, `unzip -l` ⇒ `protokoll.jsonl` + `kopf.json`; Seite „Schritt 4 von 5“. (Optional SAF: Knopf „Ziel wählen und exportieren“ ⇒ DocumentsUI „Speichern“) |
| V-M3-04 L1-Wort | Stufe „Alltag“ wählen ⇒ Vorschau „Richtlinien an: n · aus: 0“ + IDs; „Alltag anwenden“ | Dialog „Bestätigen“ mit „USB-Debugging wird gesperrt“ + `L1_ADB_BESTAETIGEN`; falsches Wort ⇒ „Das Wort stimmt nicht.“; das Bestätigungswort **klein** geschrieben ⇒ PIN-Dialog |
| Nachweis: Bremse | im PIN-Dialog 5× falsche PIN | 1.–4.: „Falsche PIN (Fehlversuche: n).“; 5.: „Noch 30 s gesperrt“ zählt herunter, Tasten aus; „Abbrechen“ ⇒ nichts angewendet (`stand` ⇒ `stufe=null`, `dumpsys device_policy` ohne neue Restriktion) |
| V-M3-02 a Alltag mit Diff (Einführung) | „Schritt 4 von 5“: Karte „Alltag“ wählen; Schalter „ADB-Sperre jetzt“ ausschalten | Vorschau „Richtlinien an: n · aus: 0“, n um 1 kleiner als mit Schalter an; „Alltag anwenden“ ⇒ **kein** Wort-Dialog (L1_ADB entfällt, kein Trio), aber PIN-Dialog (`factory_reset` ist L1-relevant) – ‹PIN› ⇒ „Schritt 5 von 5“; `stand` ⇒ `stufe=ALLTAG aus=[debugging] debuggingImSoll=false`; Abschluss ⇒ Startseite mit Lage-Zeile „ADB-Sperre: offen (USB-Debugging erlaubt)“, adb funktioniert weiter |
| V-M3-01 d Abschluss | „Einführung abschließen“ | Startseite „Geschützt – Alltag.“ (oder „Achtung.“, falls ein Rücklesen offen blieb, z. B. DHCP) mit Lage-Karte und Bereichen; Zeile SICHERHEIT „Einführung abgeschlossen“ |
| V-M3-02 b Stufen-Seite, Diff | Start → Schutz | „Alltag.“ groß, Banner „ADB-Sperre offen“ mit Knopf „ADB-Sperre jetzt setzen“; Karte „Festung“ wählen ⇒ Vorschau „Richtlinien an: 8 · aus: 0“ mit Klartextnamen (u. a. „Tastaturen und Bedienungshilfen begrenzen“, „Selbstschutz von Vigil“) und Zeile „Aussperr-relevant …“; zurück auf Alltag ⇒ „Keine Änderung gegenüber dem Soll.“, „Anwenden“ aus. **Festung nicht anwenden** (`self_protection`, `accessibility_ime_allowlist`) |
| V-M3-02 c Unterwegs | Schalter „Zusatz Unterwegs“ an | Vorschau „an: 7 · aus: 0“; „Anwenden“ ⇒ PIN-Dialog erscheint **nicht** zwingend (nur Verschärfung); `stand` ⇒ `zusatz=[UNTERWEGS]`; Schalter aus ⇒ Vorschau „an: 0 · aus: 7“ + „Abschwächen braucht deine PIN.“ |
| V-M3-03 Abschwächen nur mit PIN | Unterwegs aus anwenden | PIN-Dialog; „Abbrechen“ ⇒ „Nichts geändert.“, `stand` ⇒ `zusatz=[UNTERWEGS]`; erneut, ‹PIN› ⇒ `zusatz=[]`; Protokoll: VORGANG `BRAUCHT_FRISCHE_PIN`, dann `AUSFUEHREN` |
| V-M3-03 Code statt PIN | Einzelschalter „Forensik-Schutz“ an, danach aus; im PIN-Dialog „Mit Wiederherstellungscode“, einen notierten Code (Groß/Klein egal) | „Code prüfen“ ⇒ Dialog „Code verbraucht – Noch gültige Codes: 4.“; `stand` ⇒ `codesUebrig=4`; Protokoll SICHERHEIT „Code verbraucht, übrig 4“; derselbe Code erneut ⇒ „Der Code passt nicht“ |
| V-M3-05 Kachel ohne PIN ⇒ verweigert | `${B}AenderungDebugReceiver --es befehl kachel --es id usb_file_transfer --ez ziel true`, dann `… --ez ziel false` | 1.: `kachel usb_file_transfer antippen stand=INAKTIV: AUSGEFUEHRT … usb_file_transfer an GESETZT ist=true` (ohne PIN, Herkunft KACHEL); 2.: `kachel usb_file_transfer ziel=false herkunft=KACHEL stand=AKTIV: VERWEIGERT codes=[KACHEL_NUR_IN_APP]`, `ruecklesen … ist=true` (nichts gelockert); Protokoll: VORGANG mit Herkunft KACHEL |
| Kachel USB sperren (Schnelleinstellung) | Kachel hinzufügen (`add-tile`), Zustand bei „erlaubt“; `click-tile` | Kachel inaktiv „erlaubt – antippen sperrt“ ⇒ nach dem Klick aktiv „gesperrt“, **keine** PIN-Abfrage; `ruecklesen usb_file_transfer` ⇒ `ist=true imSoll=true` |
| Kachel USB erlauben nur mit Nachweis | bei „gesperrt“ `click-tile` (oder `kachel … --ez oeffnen true`) | Seite „USB-Dateiübertragung erlauben“ mit PIN-Dialog (mit Code-Umschalter, **ohne** „PIN vergessen“); „Abbrechen“ ⇒ Seite schließt, `ist=true`; erneut, ‹PIN› ⇒ Toast „USB-Dateiübertragung erlaubt.“, Seite zu, `ist=false`; Protokoll VORGANG Herkunft OBERFLAECHE `BRAUCHT_FRISCHE_PIN`, dann `AUSFUEHREN`. Gegenprobe Sitzung ≠ Nachweis: in der App ‹PIN› eingeben (Nachweis-Seite), sofort Kachel ⇒ trotzdem PIN-Dialog |
| Kachel bei gesperrtem Gerät | `input keyevent KEYCODE_POWER`, wecken (Sperrbildschirm), `click-tile` | System verlangt erst das Entsperren (`unlockAndRun`); die Entschärfen-Seite erscheint nie über der Sperre (`showWhenLocked=false`); nach dem Entsperren PIN-Dialog bzw. „Erst Gerät entsperren“, solange gesperrt |
| Neustart-Kachel: Rückfrage und PIN | `add-tile …NeustartKachel`, `click-tile` (oder `kachel --es id neustart --ez oeffnen true`) | Seite „Gerät neu starten“ mit BFU-Erklärung, Umriss-Knopf „Jetzt neu starten (mit PIN)“; PIN-Dialog **ohne** Code-Umschalter und ohne Biometrie; falsche PIN ⇒ „Falsche PIN …“, kein Neustart; „Abbrechen“ ⇒ Rückfrage bleibt, „Abbrechen“ ⇒ Seite zu. **Mit ‹PIN› nur als angekündigte Karte** (Emulator startet neu, s. oben): Protokoll nach dem Boot `REAKTION … VON_HAND: NEUSTART_BFU – Kachel, mit PIN: Neustart wird ausgelöst` |
| Kachel ohne Device Owner | nur falls ein Emulator ohne DO bereitsteht (sonst auslassen) | beide Kacheln „nicht verfügbar“ |
| V-M3-06 Sitzung ≠ Nachweis | Start → Einstellungen → **„PIN prüfen“** (seit M4 Dl. 1) → „Mit PIN bestätigen“, Test-PIN | „Nachweis erbracht …“; `stand` ⇒ `frisch=true`; `input keyevent KEYCODE_POWER` ⇒ `stand` ⇒ `frisch=false`. Wieder wecken, Test-PIN ⇒ `frisch=true`; `input keyevent HOME`, 2 s ⇒ `frisch=false`; Test-PIN, 31 s warten ⇒ `frisch=false` |
| Katalog | Schutz → „Alle Richtlinien“ | drei Kern-Gruppen (16/8/2 Zeilen), „Zusatz Unterwegs“ (7), Kopf „Experte (15)“ eingeklappt; „Anzeigen“ ⇒ Warnband „Experte“ + 15 Zeilen; je Zeile „Soll … · Gerät …“ |
| Richtlinie | Katalog → „USB-Dateiübertragung sperren“ | Detail mit Kennung `usb_file_transfer`, „Nutzerrestriktion“, `UserManager.DISALLOW_USB_FILE_TRANSFER`, „Empfohlen“, „Keine Prüfregel …“; „Einschalten“ ⇒ Stand „Soll an · Gerät an“; „Ausschalten (mit PIN)“ ⇒ PIN-Dialog, ‹PIN› ⇒ „Soll aus · Gerät aus“. Gegenprobe `dumpsys device_policy` wie V-M2-02 |
| ADB-Sperre jetzt setzen | nur als **angekündigte zerstörende Karte** | Wort-Dialog (L1_ADB_BESTAETIGEN) + PIN ⇒ adb getrennt; danach `reset` |
| Einstellungen | Start → Einstellungen | Abschnitte Grund/Sicherheit/Protokoll/Info, Version „0.4.0 (4)“, Zeile „Info“, Commit 10 Zeichen; „Hinweise anzeigen“ aus ⇒ Katalog ohne Erklärzeilen |
| Info | Einstellungen → Info | Version „0.4.0“, versionCode „4“, Commit (10 Zeichen), Build-Typ „debug“, Modulliste (10), Lizenzen-Text |
| PIN ändern | Einstellungen → PIN ändern: falsche alte PIN, neue zweimal | „Die alte PIN stimmt nicht (Fehlversuche: n)“; dann ‹PIN› + neue ‹PIN2› zweimal ⇒ „PIN geändert …“; Protokoll SICHERHEIT „PIN geändert“; danach gilt nur ‹PIN2› (in Berichten nur „neue Test-PIN“) |
| PIN ändern: Countdown | in „PIN ändern“ fünfmal falsche alte PIN (je neue ‹PIN2› zweimal) | ab dem 5. Fehlversuch „Zu viele Fehlversuche – noch n s gesperrt.“, die Sekunden zählen sichtbar herunter, Ziffernblock aus; bei 0 wieder bedienbar |
| PIN vergessen (E-51) | „PIN ändern“ → „PIN vergessen? Mit Wiederherstellungscode“; einen notierten Code (Groß/Klein egal), dann neue ‹PIN3› zweimal | „Neue PIN gesetzt. Der Code ist verbraucht – noch gültige Codes: n.“; `stand` ⇒ `codesUebrig` um 1 kleiner; Protokoll SICHERHEIT „PIN mit Wiederherstellungscode neu gesetzt, Code verbraucht, übrig n“; danach gilt nur ‹PIN3›; derselbe Code erneut ⇒ „Der Code passt nicht (Fehlversuche: 1)“. Weg auch über Start → Einstellungen → „PIN prüfen“ („PIN vergessen? …“) und im PIN-Dialog jeder App-Seite |
| Codes neu | Einstellungen → Wiederherstellungscodes → „Neue Codes erzeugen (mit PIN)“ | PIN-Dialog **ohne** Code-Umschalter und ohne Biometrie; 5 neue Codes (nie notieren/fotografieren; Seite ist FLAG_SECURE), „notiert“ + „Fertig“; `stand` ⇒ `codesUebrig=5`; ein alter Code passt nicht mehr |
| Maßnahmenwerte (E-43) | Einstellungen → Maßnahmenwerte → „Höchste Zeit bis zur Sperre“ → 30 s → „Übernehmen (mit PIN)“ | `werte` ⇒ `sperrzeitSekunden=30`; ist `max_time_to_lock` an (Unterwegs an), folgt ein Auftrag: `werte` ⇒ `sperrzeitMs=30000`, `ruecklesen max_time_to_lock` ⇒ `ist=true`; bei Unterwegs aus nur gespeichert (`sperrzeitMs=0`). Abbruch im PIN-Dialog ⇒ alter Wert |
| Protokoll | Start → Protokoll | „Kette intakt.“ mit Zeilenzahl; Liste neueste zuerst (`#n · Datum · TYP`); Filter „Sicherheit“ ⇒ nur SICHERHEIT; Zeile antippen ⇒ Dialog „Zeile n“ mit Inhalt, Vorgänger, Signatur; nach `ProtokollDebugReceiver anhaengen … kopf_ueberspringen true` + „Neu lesen und prüfen“ ⇒ „Schreiben unterbrochen.“ |
| Startseite | nach den Karten | Lage-Zeilen „ADB-Sperre: offen …“ (solange offen), „Wiederherstellungscodes: n“ (bei 1: „1 – neue erzeugen“) |
| Stufe (Debug) | `${B}AenderungDebugReceiver --es befehl stufe --es stufe ALLTAG`; Home + App | Log `stufe ALLTAG ohne [debugging, factory_reset] versuch=…: AUSGEFUEHRT …`; Seite „Schritt 5 von 5“ „Fertig“ mit „… (übrig: 5)“ |
| M2-Befund 1 Abbruch | `${B}ProtokollDebugReceiver --es befehl anhaengen --ei anzahl 3 --ez kopf_ueberspringen true` | Log `anhaengen ohne Kopf: letzte Zeile ok=true … befund=Abbruch(…)`; Startseite (Home + App) zeigt Protokoll „Schreiben unterbrochen“; dann `am force-stop de.ble1st.vigil` + `am start …` ⇒ `Vigil: Protokoll beim Start: Abbruch(…) → Intakt(…)`; `pruefen` ⇒ `Intakt`; nie `Bruch` |
| M2-Befund 2 Schlüssel | `${B}ProtokollDebugReceiver --es befehl schluessel` | `vigil_protokoll_mac stufe=… vigil_pin_pfeffer stufe=…` (am Emulator `SOFTWARE` erwartet, E-45); `vigil_biometrie` nur, wenn Biometrie zugelassen |

Hinweise zu den übernommenen Karten: Die Stufen-Karte „Stufe (Debug)“ wählt seit Dl. 3 nur noch die IDs der Liste
„Nie am Emulator setzen“ ab (`factory_reset` bleibt drin, E-53). „Alltag anwenden“ über die Oberfläche (V-M3-02 a) ist
mit Schalter „ADB-Sperre jetzt“ **aus** ungefährlich.

## Emulatortest M4 (Gesamt) – Anleitung für Sonnet

Fasst die Karten aus Dl. 1–3 zusammen (die Einzelanleitungen sind hierin aufgegangen) und ergänzt Dl. 4 (Seiten,
Simulator, Deep-Link, Befunde). Grundlage: `tools/emulator.sh reset` (Snapshot `vigil-do-basis`), **neu gebaute**
Debug-APK **0.5.0 (5)** installieren, App einmal öffnen (Dienststart: alle Wächter setzen ihre Grundlinie; Zero-Trust und
Berechtigungs-Wächter sind ohne Soll „aus“). Abkürzungen: `W=adb -s emulator-5556 shell am broadcast -n
de.ble1st.vigil/.debug.WaechterDebugReceiver --es befehl`, `L=… .debug.LaufzeitDebugReceiver --es befehl`, `A=…
.debug.AenderungDebugReceiver --es befehl`, `S=adb -s emulator-5556 shell`. Bedienung per `uiautomator dump` + `input
tap` (vorher `… OberflaecheDebugReceiver --es befehl bildschirmschutz --ez an false`, Home + App; am Ende wieder an).
**Test-APK:** `testapk/build/outputs/apk/debug/testapk-debug.apk` (Paket `de.ble1st.vigil.testapp`, „Vigil-Testapp“,
fordert `CAMERA` an; baut mit `assembleDebug`). Nur in der Vigil-App bzw. der Test-App testen (nie Dialer/Notruf).
**Nie** `adb_enabled`/`development_settings_enabled` auf 0 setzen, **Uhr nie verstellen** (nur `uhr_test`/Simulator).
Meldungen: `dumpsys notification --noredact | grep -A6 de.ble1st.vigil`; Protokoll über die Seiten Protokoll/Meldungen
oder den Debug-Export. **Entprellung:** dieselbe Art/Sache binnen 60 s kommt nur einmal an (Debug-/Simulator-Zeile
zeigt dann „entprellt (60 s)“), höchstens 10 je Art und Stunde (Flutschutz). **Quoting** für Extras mit `|` (D3-Befund
6): `adb -s emulator-5556 shell "am broadcast -n … --es daten 'NULL|0|no_x'"`. Liste „Nie am Emulator setzen“ unverändert
(oben).

### Teil A – Infrastruktur (Dl. 1)

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| Anker gebunden (#51/#52) | nach dem Start `logcat -d -s VigilAnker:I` | `Prozessanker gebunden: Empfänger/Beobachter 3/12` (bzw. 3/11); `dumpsys activity services de.ble1st.vigil` zeigt `VigilAdminService … hasBound=true` (D1-Befund 4: keine Literale `[bound]`) |
| Signale → Ereignisse | `input keyevent KEYCODE_SLEEP`, dann `KEYCODE_WAKEUP` + wischen (Emulator ohne Keyguard: `USER_PRESENT` kommt evtl. nicht, Befund M3-4); `${L} signale` | `BILDSCHIRM_AUS≥1` (und `ENTSPERRT`, falls `USER_PRESENT` kam); Protokoll-Seite: Ereignis „Bildschirm aus (Hinweis)“; **keine** Benachrichtigung (HINWEIS, E-59) |
| Kanäle + SelfGrant (#61) | `dumpsys notification \| grep -A3 "de.ble1st.vigil"` (API 35 kennt `cmd notification list_channels` nicht, D1-Befund 4); `dumpsys package de.ble1st.vigil \| grep -E "POST_NOTIFICATIONS\|BLUETOOTH_CONNECT"` | genau drei Kanäle `gefahr` (Wichtigkeit 4), `warnungen` (3), `bericht` (2); `POST_NOTIFICATIONS: granted=true` und **`BLUETOOTH_CONNECT: granted=true`** (E-67, ohne Dialog; Log `Bluetooth-Recht selbst gewährt (E-67): true`); **kein** `BLUETOOTH_SCAN` |
| Melder | `${L} melder_test --es stufe GEFAHR`, `… WARNUNG`, `… HINWEIS` | GEFAHR ⇒ `kanal=gefahr gepostet=true`, Meldung „Schutz weicht vom Soll ab“ mit Ton; WARNUNG ⇒ `kanal=warnungen`; HINWEIS ⇒ `kanal=keiner gepostet=false`, keine neue Meldung. `dumpsys notification --noredact \| grep -E "vis=PRIVATE\|publicVersion"`; Antippen der Meldung öffnet die App auf der Seite **„Meldungen“** |
| V-M4-09 Soll-Abweichung repariert | Einführung abschließen oder `${A} stufe --es stufe ALLTAG`; `${A} ruecklesen --es id usb_file_transfer` ⇒ `ist=true`; dann `${L} abweichung_simulieren --es id usb_file_transfer` | Log: `am Kern vorbei aus ok ist=false`, `sechs_stunden: Soll-Abgleich abweichend=1 …`, `danach ist=true`; Protokoll: Vorgang **Abgleich · ausgeführt · USB-Dateiübertragung sperren an** und Ereignis „Soll abweichung (Warnung)“ mit `ids: usb_file_transfer`, `reparatur: repariert`; Benachrichtigung im Kanal `warnungen` („Schutz weicht vom Soll ab“) |
| Abgleich ohne Abweichung | sofort noch einmal `${L} sechs_stunden` | `abweichend=0`; keine neue Meldung |
| Kettenalarm | `${L} kette_pruefen` | `Intakt(…)`; `${L} gesundheit` ⇒ `PROTOKOLLKETTE … ausfall=-` |
| Boot-Abgleich | `${L} boot`; danach angekündigter echter Neustart: `adb -s emulator-5556 reboot`, warten auf `sys.boot_completed=1`, nach 30–60 s `logcat -d -s VigilTakt:I` | `boot: nach Neustart: 9 Schritte, 0 gescheitert` (am Emulator „Vor-Neustart-Sicherheitsprotokoll: keine …“ erwartet); nach dem echten Neustart je Schritt `VigilTakt: Boot-Schritt <Name>: …` (D2-Befund 5) und `Boot-Abgleich: nach Neustart: 9 Schritte, …`; Protokoll: Zustand „Vor-Neustart-Sicherheitsprotokoll: …“ (D2-Befund 5), Zeile „Boot-Abgleich: nach Neustart …“; **kein** `SOLL_ABWEICHUNG` für `dhcp_hostname` (D2-Befund 6, s. Karte unten); „Gestartet“ wird nur gezählt (E-63) |
| Takte geplant | `adb shell dumpsys jobscheduler \| grep -i de.ble1st.vigil` | drei periodische Jobs (WorkManager `SystemJobService`), Intervalle 6 h, 24 h, 7 d |
| Gesundheit | `${L} gesundheit` | vier Zeilen (`SOLL_ABGLEICH`, `PROTOKOLLKETTE`, `BOOT_ABGLEICH`, `MELDER`), nach den Karten ohne Ausfall |
| M3-Befund 1 | `OberflaecheDebugReceiver bildschirmschutz --ez an false`, Home + App, Protokollzeile antippen; `dumpsys window windows \| grep -E "SECURE"` | Dialogfenster **ohne** SECURE, Foto sichtbar; nach dem Schließen bleibt die Seite fotografierbar |
| M3-Befund 2 / V-M3-06 | Einstellungen → **„PIN prüfen“** → „Mit PIN bestätigen“, ‹PIN› | Nachweis-Seite; `stand` ⇒ `frisch=true`; `KEYCODE_POWER` ⇒ `frisch=false` (Ablauf wie V-M3-06) |
| M3-Befund 7 (E-56) | Einstellungen → PIN ändern → „PIN vergessen? …“: falscher Code | „Der Code passt nicht (Fehlversuche: 1) …“ **sofort**, noch vor der neuen PIN; mit gültigem Code ⇒ neue PIN zweimal ⇒ „Neue PIN gesetzt …“; `stand` ⇒ `sperreRestMs=0` (Bremse zurückgesetzt) |
| M3-Befund 6 | `settings put system font_scale 2.0`, PIN-Ziffernblock | Taste „Weiter“/„PIN speichern“ einzeilig (Schrift kleiner), kein „Weite / r“; danach `font_scale 1.0` |
| M3-Befund 8 | Stufen-Seite Festung (nicht anwenden), Protokoll-Seite | „Vigil fragt vor diesen Sperren nach …“ mit Klartextnamen; Protokollzeilen „App · ausgeführt · USB-Dateiübertragung sperren an“, Kopf „Änderung“ statt „VORGANG“ |

### Teil B – Wächter #1–#11 (Dl. 2)

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| Grundlinien | nach dem Start `${W} zustand`, `logcat -s VigilWaechter:I Vigil:I` | 10 Zeilen `zustand <WÄCHTER> … bekannt=…`; Log `Dienststart: 10 Wächter, … Ereignisse`; Protokoll: je Wächter Zustand „Grundlinie gesetzt: …“; `SICHERHEITSPROTOKOLL` vor der Einführung „aus (nicht im Soll)“ als Zustand (einmal) |
| E-60 | `input keyevent KEYCODE_SLEEP`, `KEYCODE_WAKEUP`; `${L} signale`; `${W} zustand` | `BILDSCHIRM_AUS≥1` im Signalzähler, `zustand gezaehlt={BILDSCHIRM_AUS=…}`; **keine** Protokollzeile „Bildschirm aus“ mehr, keine Reaktionszeile (Dl.-1-Befund 2 erledigt) |
| V-M4-01 Bedienungshilfe | echt nur der Nicht-Fremd-Zweig (D2-Befund 1: das System verwirft nicht installierte Komponenten): `${S} settings put secure enabled_accessibility_services com.android.systemui.accessibility.accessibilitymenu/.AccessibilityMenuService` ⇒ live `0 Dritt-Apps`, kein Ereignis; danach `settings delete`. **Fremder Zweig über den Simulator** (Karte „Simulator“ unten); die folgende Erwartung gilt für den Simulator-Fall | Log `… neu gemeldet 1`; Protokoll: Ereignis `BEDIENUNGSHILFE_NEU` (Gefahr) mit `paket`, Reaktionszeile MELDEN; Meldung im Kanal `gefahr` „Neue Bedienungshilfe aktiv“ mit „Was tun“ und „Detail: Paket …“ (ohne Label zeigt der Name das Paket); `${W} zustand` ⇒ `fremdAktiv=true`, `fremderDienst=true` (#24, Einmal-Token; Wirkung per Unit-Test `FremddienstTokenTest`); zweiter `lauf` ⇒ `neu gemeldet 0`. Danach `${S} settings delete secure enabled_accessibility_services` ⇒ Zustand „nicht mehr da: …“, `fremderDienst=false` |
| V-M4-02 Benachr.-Zugriff | `${S} cmd notification allow_listener com.example.fremd/.Mitleser` (scheitert bei nicht installiertem Paket: dann `${S} settings put secure enabled_notification_listeners com.example.fremd/.Mitleser`); ggf. `${W} lauf --es id BENACHRICHTIGUNGSZUGRIFF` | `ZUGRIFF_NEU` (Gefahr), Meldung „Neuer Benachrichtigungszugriff“; zurück mit `cmd notification disallow_listener …` bzw. dem alten Wert (vorher mit `settings get` sichern) |
| V-M4-03 Admin (nur Zustand) | `${W} lauf --es id GERAETEADMINS`, `${W} zustand`; `${S} dumpsys device_policy \| grep -i admin` | `bekannt=1` (Vigil selbst, nicht fremd), `ereignisse=0`; kein `GERAETEADMIN_NEU` |
| V-M4-04 Overlay | `${S} pm list packages -3`: gibt es außer `de.ble1st.vigil` eine Dritt-App ‹P›, `${S} appops set ‹P› SYSTEM_ALERT_WINDOW allow`, sonst eine System-App; dann `${W} lauf --es id OVERLAY` | Dritt-App ⇒ `OVERLAY_NEU` (Warnung, Kanal `warnungen`, „Neues Overlay-Recht“); System-App ⇒ **kein** Ereignis, `zustand OVERLAY bekannt` um 1 größer (System = nicht fremd). Zurück: `appops set ‹P› SYSTEM_ALERT_WINDOW default` + `lauf` ⇒ Zustand „nicht mehr da“. Zusatz #6: `appops set ‹P› REQUEST_INSTALL_PACKAGES allow` + `lauf --es id INSTALL_ERLAUBNIS` ⇒ `APP_AUFFAELLIG` „… darf unbekannte Apps installieren“ (nur bei Dritt-App) |
| V-M4-05 ADB an | vor der Einführung: `${W} lauf --es id ADB`, `${W} zustand`; dann Einführung über die Oberfläche abschließen (V-M3-01, Schalter **„ADB-Sperre jetzt“ aus**), danach `${W} lauf --es id ADB` zweimal | vor der Einführung: `ADB_AN` als HINWEIS **mit Protokollzeile** (E-63, M4-Gesamttest Befund 2), **keine** Meldung, `gezaehlt` bleibt ohne `ADB_AN`; nach der Einführung **einmal** `ADB_AN` GEFAHR (Protokoll + Meldung „USB-Debugging ist an“, Kanal `gefahr`), zweiter Lauf `ereignisse=0` |
| V-M4-06 Nutzer-CA | `${W} seclog_test --es tag TAG_CERT_AUTHORITY_INSTALLED`; `logcat -s VigilWaechter:I` | `seclog_test … 1 Alarme`; Ereignis `SICHERHEITSPROTOKOLL` (Warnung, `tag: CERT_AUTHORITY_INSTALLED`, Detail „CN=Vigil Test-CA“); direkt danach Log `NUTZER_CA: 0 Einträge …` (Wächter #8 angestoßen). Ein echtes Nutzer-CA ist ohne UI nicht installierbar – #8 selbst per Unit-Test |
| V-M4-07 Sicherheitslog-Tag | nacheinander `seclog_test --es tag` `TAG_LOGGING_STOPPED`, `TAG_OS_STARTUP`, `TAG_ADB_SHELL_CMD` (2×), `TAG_KEYGUARD_DISMISS_AUTH_ATTEMPT`, `TAG_USER_RESTRICTION_REMOVED` | `LOGGING_STOPPED` ⇒ GEFAHR (Kanal `gefahr`); `OS_STARTUP` ⇒ nur Zustand „Gerät startete mit Prüfzustand orange …“, keine Meldung; `ADB_SHELL_CMD` ⇒ HINWEIS mit Protokollzeile ohne Meldung (E-63), das zweite Mal gar nicht (einmal je Boot); `KEYGUARD_DISMISS_AUTH_ATTEMPT` ⇒ `0 Alarme`; `USER_RESTRICTION_REMOVED` ⇒ WARNUNG, Text ohne Paketnamen, Detail „Restriktion: no_sms, Verwaltung: com.fremd.verwaltung“ |
| Sicherheitsprotokoll echt | nach der Einführung (Alltag enthält `security_logging`): `${W} lauf --es id SICHERHEITSPROTOKOLL` | `laufend: n Einträge, m Alarme` oder `nichts abrufbar (Ratenbegrenzung oder leer)`; **kein** Ausfall; nach `adb reboot` im Boot-Log `Vor-Neustart-Sicherheitsprotokoll: n Einträge gesichert; vor Neustart: …` |
| Standard-App (#11) | am Emulator ohne zweiten Inhaber nicht echt auslösbar (D2-Befund 2) ⇒ **Simulator** „STANDARD_APP_GEAENDERT“ | `STANDARD_APP_GEAENDERT` (Warnung) „Neue Standard-App für Browser: „‹Label›““, Zustand „nicht mehr da: …“ für den alten Inhaber; zurück mit `add-role-holder` des alten Pakets |
| Übernehmen | `${W} grundlinie_uebernehmen --es id BEDIENUNGSHILFEN`, `${W} zustand` | `true`; `gemeldet=[]`, Zustandszeile „Grundlinie übernommen (Debug, ohne PIN)“ (D2-Befund 7) |
| Melder (Dl.-1-Befund 1) | `${L} melder_test --es stufe GEFAHR`, dann `… WARNUNG` | beide Meldungen stehen gleichzeitig (`gefahr` und `warnungen`), Titel „Schutz weicht vom Soll ab“ |

### Teil C – Wächter #12–#20 (Dl. 3)

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| Grundlinien Dl. 3 | nach dem Start `${W} zustand` | 18 Wächter-Zeilen (neu `ZERO_TRUST` – ohne Grundlinie, `APP_PRUEFUNG`, `KENNUNGEN`, `KONTEN`, `DATENTRAEGER` mit `bekannt=…`, `UHR`, `AUTO_REVOKE`, `BERECHTIGUNGEN`); `zustand uhr=Uhrstand(…markeMs=…)`; Protokoll: Zustand „Grundlinie gesetzt: n Dritt-Apps, davon k auffällig“ (App-Prüfung), „Uhr-Marke gesetzt“; `Prozessanker gebunden: Empfänger/Beobachter 3/12` (bzw. 3/11, falls ein Rückruf fehlt) |
| V-M4-08 a Zero-Trust an | `${A} setzen --es id app_allowlist_suspension --ez ziel true` (App-Logik, ungefährlich; meldet der Pfad `BRAUCHT_BESTAETIGUNG`, mit `--ez bestaetigen true` wiederholen); `${W} zero_trust_abgleich` | `AUSGEFUEHRT … app_allowlist_suspension an GESETZT`; `lauf ZERO_TRUST: Grundlinie gesetzt (n Pakete)`; Zustand „Zero-Trust an: n Pakete als Grundlinie (nie rückwirkend)“ – **keine** vorhandene App pausiert |
| V-M4-08 b Installation ⇒ pausiert | `adb -s emulator-5556 install testapk/build/outputs/apk/debug/testapk-debug.apk`; 5 s warten; `logcat -d -s VigilWaechter:I VigilSignal:I` | `Signal PAKET_NEU {paket=de.ble1st.vigil.testapp}`, danach `ZERO_TRUST: … neu 1` **vor** `APP_PRUEFUNG`; `${S} dumpsys package de.ble1st.vigil.testapp \| grep -i suspend` ⇒ `suspended=true`; Meldung Kanal `warnungen` „Neue App pausiert: Vigil-Testapp“ mit Knopf **„Freigeben“** (Antippen öffnet die App auf der Seite **„Apps“**, Deep-Link-Karte unten); Protokoll: Änderung Herkunft Reaktion „Apps [de.ble1st.vigil.testapp]: pausieren“ + Schritt `GESETZT`, Zustand „neue App pausiert: Vigil-Testapp“, Ereignis `APP_AUFFAELLIG` (Warnung, „wurde ohne App-Store installiert“); App-Start (`${S} monkey -p de.ble1st.vigil.testapp 1`) ⇒ System-Dialog „Blocked by work policy“ (M5-D2-Befund; nicht „App pausiert“) |
| V-M4-08 c Freigeben nur mit PIN | `${W} freigeben --es paket de.ble1st.vigil.testapp`; dann `${W} zero_trust_abgleich` | `versuch=1: BRAUCHT_FRISCHE_PIN`, `versuch=2: AUSGEFUEHRT bestaetigt=true`; `suspended=false`; `apps=Appstand(freigegeben=[de.ble1st.vigil.testapp] …)`; der Abgleich pausiert sie **nicht** wieder; Protokoll: Vorgang Oberfläche `BRAUCHT_FRISCHE_PIN`, dann `AUSFUEHREN` „freigeben“ |
| #13 App-Prüfung | `${W} app_pruefen --es paket de.ble1st.vigil.testapp` | `quelle=SIDELOAD installer=… startsymbol=true rechte=[CAMERA] befunde=[SIDELOAD] verdaechtig=true`; zweiter Aufruf ⇒ `lauf APP_PRUEFUNG: … neu gemeldet 0` (je Befundmenge einmal) |
| #15 Berechtigungs-Wächter | `${A} setzen --es id permission_guard --ez ziel true`; `adb -s emulator-5556 install -r -g testapk/…/testapk-debug.apk` (gewährt CAMERA, Signal `PAKET_ERSETZT`); `${W} lauf --es id BERECHTIGUNGEN` | `lauf BERECHTIGUNGEN: … 1 verdächtig mit gewährten Rechten` (bzw. 0, wenn das Paket-Signal schon entzog); `${S} dumpsys package de.ble1st.vigil.testapp \| grep -A1 CAMERA` ⇒ `granted=false` mit `POLICY_FIXED`; Meldung „Rechte entzogen: Vigil-Testapp“ (Kanal `warnungen`); Protokoll Vorgang Reaktion „Rechte entziehen (alle gefährlichen)“; **nie** ein `granted=true` durch Vigil. Gegenprobe direkt: `${W} rechte_entziehen --es paket de.ble1st.vigil.testapp` ⇒ `AUSGEFUEHRT`; `rechte_entziehen --es paket com.android.settings` ⇒ `VERWEIGERT codes=[L3_KRITISCHES_PAKET]` |
| #16 Auto-Revoke | `${W} lauf --es id AUTO_REVOKE` | `Rechte ungenutzter Apps zurücknehmen: nicht lesbar (…); Vigil selbst: …`; Zustand nur einmal, kein Ereignis, kein Ausfall |
| #17 Kennungen (E-63) | `${S} settings get global device_name` (merken), `${S} settings put global device_name Vigil-Test`; 5 s; danach alten Wert zurück | live `Signal KENNUNG`, `KENNUNGEN: … geändert 1`; Protokoll: Ereignis „Kennung geändert“ (**Hinweis**) „Gerätename: „…“ → „Vi…““; **keine** Benachrichtigung; `zustand gezaehlt=` enthält **kein** `KENNUNG_GEAENDERT` (nur Zustandswechsel werden gezählt) |
| V-M4-10 Konto (Simulator) | `${W} lauf --es id KONTEN`; `${W} konto_test`; `${W} konto_test --ez weg true` | `konto_test weg=false frp=false: hinzu=[com.google (v…@gmail.com)] … [KONTO_GEAENDERT/WARNUNG]` ⇒ Meldung „Konto hinzugefügt“ (Kanal `warnungen`); `weg=true` ⇒ `KONTO_GEAENDERT/WARNUNG` „Konto entfernt“ (GEFAHR nur mit `frp_policy` im Soll – am Emulator nicht, E-54); Grundlinie unverändert (`zustand KONTEN bekannt=…` gleich) |
| V-M4-11 microSD (Simulator) | `${W} lauf --es id DATENTRAEGER`; `${W} datentraeger_test --ez ein true`; `… --ez ein false`; dann `${A} setzen --es id usb_otg --ez ziel true` (ungefährlich), `datentraeger_test --ez ein true`, danach `usb_otg` wieder aus (mit PIN-Simulation) | 1.: `[DATENTRAEGER_EIN/HINWEIS]` – Protokoll „Datenträger eingehängt“, **keine** Meldung (E-63); 2.: `[DATENTRAEGER_AUS/HINWEIS]`; 3.: `[DATENTRAEGER_EIN/HINWEIS, SOLL_ABWEICHUNG/WARNUNG]` ⇒ Meldung „Schutz weicht vom Soll ab“ (`ids: usb_otg`), Log `Soll-Abgleich` danach `abweichend=0` (Restriktion steht) |
| V-M4-12 Uhr (Simulator) | `${W} uhr_test --el sprung_ms 7200000`; **> 60 s warten** (Entprellung, D3-Befund 4); `${W} uhr_test --el sprung_ms -7200000`; `${W} uhr_test --el sprung_ms 60000`; `${W} zustand` | +2 h ⇒ `stufe=HINWEIS … Uhr um +2 h verstellt` (Protokoll, keine Meldung); −2 h ⇒ `stufe=WARNUNG` ⇒ Meldung „Uhr verstellt“ (Kanal `warnungen`, Detail „Sprung -7200000 ms“); 1 min ⇒ `stufe=null`, nichts; `zustand uhr=` Marke unverändert (synthetisch, nichts gespeichert) |
| E-65 Restriktionslage | `${W} seclog_test --es tag TAG_USER_RESTRICTION_REMOVED --es daten "NULL\|0\|no_cellular_2g"` | ohne `cellular_2g` im Soll: Zustand/Hinweis „Systemdienst räumte eine Restriktion beim Gerätestart ab – nicht im Soll“ (kein WARNUNG mehr wie vor E-65) |
| Tageslauf | `${L} sechs_stunden`; Takte unverändert | `Wächter 16 gelaufen …` (ohne #15/#16); `adb shell dumpsys jobscheduler \| grep -i vigil` drei Jobs |
| Gesundheit | `${L} gesundheit` | 22 Zeilen, nach den Karten ohne Ausfall (die Simulator-Fälle ändern die Gesundheit nicht) |

### Teil D – Dl. 4: Seiten, Simulator, Deep-Link, Befunde

Seiten über die App öffnen: Start → Wächter; Wächter → Meldungen; Start → Schutz → Apps bzw. Eingabe; Start →
Protokoll → Sicherheitsprotokoll; Simulator: Start → Einstellungen → ganz unten „Simulator (Debug)“.

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| Wächter-Seite (Ausfall ≠ Zustand) | Start → Wächter | Abschnitte „Wächter gegen Schadsoftware“ (18 Zeilen für #1–#20; #9/#10 und #13/#14 je eine), „Abläufe“ (4), „Kommt mit M5“ (7 Zeilen „… – kommt“, grau); je Zeile Badge **„Zustand: …“** (z. B. „in Ordnung (n bekannt)“, „noch keine Grundlinie“, „aus (nicht im Soll)“ bei Zero-Trust/Berechtigungs-Wächter/Sicherheitsprotokoll ohne Soll) und **darunter getrennt** „Prüfung: zuletzt … · letzter Erfolg …“ bzw. ein eigenes Badge „Ausfall: …“; Status nie nur Farbe (Symbol + Wort) |
| Ausfall sichtbar | [Wissen, ungeprüft] `${S} appops set de.ble1st.vigil POST_NOTIFICATION ignore`, dann `${L} melder_test --es stufe WARNUNG`, danach Wächter-Seite (Home + App) | Zeile „Benachrichtigungen“ (Abläufe): Zustand „läuft im Takt“ **und getrennt** Badge „Ausfall: …“; danach `appops set … POST_NOTIFICATION allow`, `melder_test` erneut ⇒ Ausfall weg, Protokoll „wieder in Ordnung“. Greift `appops` nicht (kein Ausfall), Karte gelb mit Verweis auf `M4ComposeTest` „Ausfall getrennt vom Zustand“ |
| Jetzt prüfen (E-70-Weg) | Wächter → „Jetzt prüfen“ | Text „16 Wächter geprüft.“ (ohne die täglichen #15/#16); Log `Vigil: Gesamtlauf (Jetzt prüfen): 16 Wächter, … Ereignisse, … Ausfall`; Prüfzeilen mit neuer Uhrzeit |
| Wächter-Detail + Übernehmen | Wächter → „Benachrichtigungszugriff“ (nach V-M4-02 mit `com.example.fremd` aktiv) | Beschreibung, Zustand „1 gemeldet, nicht übernommen“, Grundlinie mit „com.example.fremd – gemeldet“, „Letzte Ereignisse“ mit `ZUGRIFF_NEU`; „Grundlinie übernehmen (mit PIN)“ ⇒ PIN-Dialog **ohne** Code-Umschalter und ohne Biometrie; falsche PIN ⇒ „Falsche PIN …“; ‹PIN› ⇒ „Grundlinie übernommen.“, Zustand „in Ordnung“, Protokoll Zustand „Grundlinie übernommen (mit PIN): …“. Bei Wächtern ohne Mengen-Grundlinie (z. B. ADB, Uhr) gibt es den Knopf nicht |
| Meldungen | Wächter → Meldungen (nach einigen Karten mit WARNUNG/GEFAHR) | Liste nur Gefahr/Warnung, neueste zuerst, „n Meldungen, davon k ungelesen“, „Neu: …“; Filter „Gefahr“/„Warnung“; Antippen ⇒ Dialog mit „Was ist passiert“, „Was tun“, „Detaildaten“ (art, quelle, nutzlast); danach ohne „Neu:“; „Alle als gelesen markieren“; Protokoll-Seite unverändert (Zeilenzahl gleich – gelesen ist nur lokal) |
| Apps + Freigeben (V-M4-08 c über die Seite) | V-M4-08 a/b (Teil C) ausführen, dann Schutz → Apps | Band „Zero-Trust ist aus.“ nur ohne `app_allowlist_suspension`; Zeile „Vigil-Testapp“ mit Badge „pausiert“ und Befund „wurde ohne App-Store installiert“; Antippen ⇒ App-Detail (Paket, „Quelle: von Hand installiert (…)“, Befunde, Rechte); „Freigeben (mit PIN)“ ⇒ PIN-Dialog; „Abbrechen“ ⇒ „Nichts geändert.“; ‹PIN› ⇒ „Ausgeführt.“, Status „freigegeben“, `dumpsys package de.ble1st.vigil.testapp \| grep -i suspend` ⇒ `suspended=false`; Protokoll Vorgang Oberfläche `BRAUCHT_FRISCHE_PIN`, dann `AUSFUEHREN` |
| Apps: Vertrauen + Rechte zurück | nach Karte #15 (Teil C, CAMERA entzogen) App-Detail öffnen | „Gefährliche Rechte: CAMERA – von Vigil entzogen“; Knopf „Rechte zurückgeben (mit PIN): CAMERA“ (seit 1.0.3, E-112) ⇒ ‹PIN› ⇒ „von dir zurückgegeben, nicht erteilt“, Hinweis und Knopf „App-Einstellungen öffnen“, `${W} zustand` ⇒ `zurueckgegeben={de.ble1st.vigil.testapp=[android.permission.CAMERA]}`, `adb shell dumpsys package de.ble1st.vigil.testapp` ⇒ CAMERA ohne `POLICY_FIXED`; ein weiterer Lauf #15 entzieht CAMERA nicht erneut; „Vertrauen geben (mit PIN)“ ⇒ ‹PIN› ⇒ Status „vertraut“, `${W} zustand` ⇒ `apps=Appstand(… vertraut=[de.ble1st.vigil.testapp] …)`; „Vertrauen entziehen (mit PIN)“ ⇒ wieder weg |
| Eingabe | Schutz → Eingabe | Text je nach `accessibility_ime_allowlist` (Alltag: aus); Abschnitte Tastaturen/Bedienungshilfen; System-Einträge (z. B. „AOSP“/Gboard, TalkBack falls installiert) mit „System – immer erlaubt“ und **ausgegrautem** Schalter (Tippen bewirkt nichts); Dritt-Einträge (am Emulator meist keine) schaltbar mit PIN. **Festung nicht anwenden** (Liste „Nie am Emulator setzen“ betrifft `accessibility_ime_allowlist` nicht, aber Festung enthält `self_protection`) – L4-Band nur per Unit-Test (`M4SeitenTest` L4) |
| Sicherheitsprotokoll | vor der Einführung: Protokoll → Sicherheitsprotokoll; nach der Einführung (Alltag enthält `security_logging`) + `${W} seclog_test --es tag TAG_LOGGING_STOPPED` erneut öffnen | vorher Band „Sicherheitsprotokoll aus (nicht im Soll).“ mit Knopf „Zur Richtlinie …“ (öffnet Richtlinie `security_logging`); nachher kein Band, Liste neueste zuerst mit Badge „Gefahr“ und Titel „Sicherheitsprotokoll wurde ausgeschaltet“, Filter „Gefahr“/„Ohne Alarm“; antippen zeigt Daten; nach `adb reboot` Einträge mit „vor Neustart“, falls Android welche liefert |
| Deep-Link | Meldung „Neue App pausiert: Vigil-Testapp“ (V-M4-08 b) bzw. eine GEFAHR-/WARNUNG-Meldung bzw. eine Ausfall-Meldung antippen (`cmd statusbar expand-notifications`, `uiautomator dump`, `input tap`) | „Neue App pausiert“ (Text und Knopf „Freigeben“) ⇒ Seite **Apps**; Ereignis-Meldung ⇒ Seite **Meldungen**; Ausfall-Meldung ⇒ **Wächter-Detail** des Wächters; bei laufender App ebenso (`onNewIntent`) |
| E-70 Gesamtlauf nach Einführung | Einführung über die Oberfläche abschließen (Schalter „ADB-Sperre jetzt“ **aus**), **ohne** `${W} lauf` | binnen weniger Sekunden Log `Vigil: Gesamtlauf (Einführung abgeschlossen): …` und `ADB_AN` GEFAHR (Protokoll + Meldung „USB-Debugging ist an“) – ohne weiteren Auslöser (D2-Befund 3); ebenso nach einem Stufenwechsel auf der Stufen-Seite `Gesamtlauf (Stufenwechsel)` |
| D2-Befund 6 dhcp nach Neustart | nach der Einführung (Alltag enthält `dhcp_hostname`) angekündigter Neustart `adb -s emulator-5556 reboot`; nach 60 s `logcat -d -s VigilTakt:I Vigil:I` | **kein** `SOLL_ABWEICHUNG` (keine Meldung „Schutz weicht vom Soll ab“); entweder nichts (Nachlesen las „an“) oder Protokoll-Zustand „kurz nach dem Start „aus“ gelesen (Rücklesen asynchron), ohne Meldung nachgezogen: dhcp_hostname“; `${A} ruecklesen --es id dhcp_hostname` ⇒ `ist=true` (oder `null`) |
| D2-Befund 4/5 | nach dem Neustart Protokoll-Seite | Zustand „Gerät startete mit Prüfzustand unbekannt / dm-verity …“ (kein doppeltes Leerzeichen); Zustand „Vor-Neustart-Sicherheitsprotokoll: …“ |
| E-55 Neustart-Kachel | Kachel-Testweg wie M3 (`${A} kachel --es id neustart --ez oeffnen true`), „Jetzt neu starten (mit PIN)“ | PIN-Dialog **ohne** Code-Umschalter; Knopf „Mit Biometrie“ nur, wenn Biometrie zugelassen ist (am Emulator meist nicht ⇒ nur PIN; Biometrie-Weg per Unit-Test `M4SeitenTest` E-55). Mit ‹PIN› nur als angekündigte Karte (Neustart) |

**Simulator-Karten** (Start → Einstellungen → „Simulator (Debug)“; je Knopf einmal tippen, **zwischen gleichen Arten
> 60 s**; Ergebnis steht oben auf der Seite und im Log `logcat -d -s VigilDebug:I`; Meldung per `dumpsys notification
--noredact | grep -A6 de.ble1st.vigil`). Erwartung je Knopf: Log `simulator <ART> (Standard <STUFE>, Kanal <kanal>): …`
und `simulator eingespeist <ART> stufe=… kanal=…: protokolliert`; Protokoll-Ereignis der Art; Meldung im genannten Kanal
(HINWEIS: **keine** Meldung).

| Knopf | Erwartung (Stufe → Kanal, Text) |
|---|---|
| BEDIENUNGSHILFE_NEU | GEFAHR → `gefahr`, „Neue Bedienungshilfe aktiv“, „„Vigil-Simulator“ kann jetzt den Bildschirm lesen …“, Detail mit Paket `de.ble1st.vigil.simulator` (V-M4-01 fremder Zweig) |
| ZUGRIFF_NEU | GEFAHR → `gefahr`, „Neuer Benachrichtigungszugriff“ |
| GERAETEADMIN_NEU | GEFAHR → `gefahr`, „Neuer Geräteadministrator“ (V-M4-03 fremder Zweig) |
| AUTOFILL_NEU | WARNUNG → `warnungen`, „Autofill-Dienst gewechselt“ |
| OVERLAY_NEU | WARNUNG → `warnungen`, „Neues Overlay-Recht“ (V-M4-04 Dritt-App-Zweig) |
| APP_AUFFAELLIG | WARNUNG → `warnungen`, „Auffällige App: Vigil-Simulator“, „… darf unbekannte Apps installieren“ |
| ADB_AN | vor der Einführung HINWEIS → keine Meldung (protokolliert); nach der Einführung GEFAHR → `gefahr`, „USB-Debugging ist an“ |
| NUTZER_CA_NEU | GEFAHR → `gefahr`, „Neues Nutzer-Zertifikat“ mit „CN=Vigil Simulator-CA“ (V-M4-06: echt ohne UI nicht installierbar) |
| SICHERHEITSPROTOKOLL | GEFAHR → `gefahr`, „Sicherheitsprotokoll: Sicherheitsprotokoll wurde ausgeschaltet“ (Eintrag erscheint auf der Seite Sicherheitsprotokoll, Herkunft „Simulator“) |
| STANDARD_APP_GEAENDERT | WARNUNG → `warnungen`, „Standard-App geändert“, „Neue Standard-App für Browser: „Vigil-Simulator“.“ (#11) |
| KENNUNG_GEAENDERT | HINWEIS → keine Meldung; Protokoll „Gerätename: „…“ → „Vi…““ (echter Gerätename bleibt) |
| KONTO_GEAENDERT | WARNUNG → `warnungen`, „Konto hinzugefügt“ (V-M4-10) |
| DATENTRAEGER_EIN | HINWEIS → keine Meldung (bei gesperrtem Gerät WARNUNG); mit `usb_otg` im Soll zusätzlich `SOLL_ABWEICHUNG` |
| DATENTRAEGER_AUS | HINWEIS → keine Meldung (V-M4-11 microSD) |
| UHR_VERSTELLT | −2 h ⇒ WARNUNG → `warnungen`, „Uhr verstellt“; Uhr-Marke unverändert (V-M4-12) |
| SOLL_ABWEICHUNG | nach der Einführung: WARNUNG → `warnungen`, „Schutz weicht vom Soll ab“, `ids: usb_file_transfer`, `reparatur: repariert` (echter Abgleich, Gerät unverändert); vorher „keine gesetzte Soll-ID …“ (V-M4-09 ergänzend) |
| PROTOKOLL_BRUCH | GEFAHR → `gefahr`, „Protokollkette gebrochen“, Detail „Zeile 0: Simulator“ (synthetisch – die echte Kette bleibt intakt: `${L} kette_pruefen` ⇒ `Intakt`) |

**DoD-Tabelle für den Bericht:** je K-B-Ereignisart (20) eine Zeile „echt / Simulator / gezählt“, Stufe und Kanal laut
Beleg; `BILDSCHIRM_AUS`, `ENTSPERRT`, `GESTARTET` nur gezählt (E-63, `${W} zustand` ⇒ `gezaehlt=`).

Zum Schluss `adb -s emulator-5556 uninstall de.ble1st.vigil.testapp` und `${A} setzen --es id app_allowlist_suspension
--ez ziel false` bzw. `permission_guard … false` (PIN-Simulation) – oder `tools/emulator.sh reset`.

## Emulatortest M5 Dl. 1 – Anleitung für Sonnet

Grundlage: `tools/emulator.sh reset`, **neu gebaute** Debug-APK (versionCode 5, Commit laut Info) installieren, App
einmal öffnen; **ohne** Einführung reicht der Pfad mit PIN-Simulation (`${A} setzen … --ez ziel true`). Abkürzungen wie
oben (`A`, `L`, `W`, `U`, `S=adb -s emulator-5556 shell`). Restriktionen prüfen: `${S} dumpsys device_policy | grep -A12
"Global Policies"` bzw. `| grep -i "no_config\|no_airplane\|no_usb_file"`. **Grenze:** Der Emulator hat keinen
Sperrbildschirm – `USER_PRESENT` (Entsperren) und ein echtes „gesperrt“ gibt es nicht. Karten mit „gesperrt“ laufen
über den Debug-Fakt (`--ez gesperrt true`); echte Belege brauchen `tools/emulator.sh displaysperre` (**E-20**,
Freigabe erteilt) oder das Core-M6. **Neustart-Karten** (03, 05) starten den Emulator neu:
vorher ankündigen, danach warten bis `adb -s emulator-5556 wait-for-device` + `sys.boot_completed=1`; startet er nicht
selbst wieder, `tools/emulator.sh start` (lädt keinen Snapshot). Nie Notruf/Dialer, nichts aus „Nie am Emulator
setzen“ (auch nicht `usb_data_signaling`), keine Uhrverstellung.

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| V-M5-01 Display aus ⇒ Diebstahl-/USB-Sperre | `${A} setzen --es id lockscreen_lockdown --ez ziel true`, `${A} setzen --es id usb_autolock_on_screen_off --ez ziel true` (`usb_file_transfer` **nicht** im Soll); `${S} input keyevent KEYCODE_SLEEP` (echtes `SCREEN_OFF`); `${U} besitzliste`; `${A} ruecklesen --es id usb_file_transfer`; Gegenprobe Debug: `${U} signal --es art BILDSCHIRM_AUS --ez gesperrt true` | Log `VigilSignal: Signal BILDSCHIRM_AUS`, `VigilAutomatik: BildschirmAus: diebstahl_sperre setzen […]: AUSGEFUEHRT besitz=[no_airplane_mode, no_config_bluetooth, no_config_location, no_config_tethering, no_config_wifi]` und `usb_autosperre setzen [usb_file_transfer]: AUSGEFUEHRT`; `dumpsys device_policy` zeigt die fünf Restriktionen + `no_usb_file_transfer`; `ruecklesen … ist=true imSoll=false` (**Soll unverändert**); **keine** Protokollzeile für den Erfolg |
| V-M5-02 Entsperren ⇒ frei, nur Eigenes | Nach 01: `${S} input keyevent KEYCODE_WAKEUP` (Bildschirm an ohne Sperrbildschirm ⇒ zurücknehmen); `${U} besitzliste`; Debug-Variante: erneut `signal BILDSCHIRM_AUS --ez gesperrt true`, dann `${U} signal --es art ENTSPERRT`. **WD-04:** `${A} setzen --es id usb_file_transfer --ez ziel true`, Bildschirm aus/an | `besitzliste: {}`, `dumpsys` ohne die fünf Restriktionen und ohne `no_usb_file_transfer`; Log `zurücknehmen […]: AUSGEFUEHRT`. WD-04: `usb_autosperre` erscheint **nicht** in der Besitzliste, nach dem Wecken bleibt `usb_file_transfer ist=true imSoll=true` |
| V-M5-03 USB bei Sperre ⇒ Neustart 1×/10 min | `${A} setzen --es id forensik_schutz --ez ziel true`; `${U} usb_state --ez connected true --ez gesperrt true` (**Neustart, angekündigt**); nach dem Start sofort noch einmal `${U} usb_state --ez connected true --ez gesperrt true`; `${U} alarme` (Merker); Gegenprobe ohne `forensik_schutz` (aus mit PIN-Simulation) | 1.: nach 3 s `Ereignis USB_BEI_SPERRE/GEFAHR`, Meldung Kanal `gefahr` „USB-Verbindung bei gesperrtem Gerät“, Protokoll `REAKTION … NEUSTART_BFU – Neustart wird ausgelöst`, Emulator startet neu; 2.: Ereignis + `NEUSTART_BFU – übersprungen: letzter Reaktionsneustart vor weniger als 10 min`, **kein** Neustart; `neustartmerker: Neustartmarke(…, anlass=Reaktion USB_BEI_SPERRE)`; ohne `forensik_schutz`: Meldung, `übersprungen: USB bei Sperre ohne Einzelschalter forensik_schutz` |
| V-M5-04 AOA vertraut ⇒ kein Neustart (Sim.) | `forensik_schutz` an; `${U} zubehoer_merken --es kennung 'Vigil\|Testradio'`, `${U} zubehoer_vertrauen --es kennung 'Vigil\|Testradio'`, `${U} zubehoer`; `usb_state … --es aoa 'Vigil\|Testradio'` (Quoting oben); Gegenprobe **mit `forensik_schutz` aus**: `zubehoer_merken --es kennung 1234:5678`, vertrauen, `usb_state … --es aoa 1234:5678` | 1.: `zubehoer Vigil\|Testradio … aoa=true vertraut=true`; nach 3 s Zustandszeile „Forensik-Schutz: vertrautes Zubehör ‹Vigil Testradio› – kein Neustart“, **kein** `USB_BEI_SPERRE`, kein Neustart; Gegenprobe: OTG-Gerät ist nie vertrauensfähig ⇒ `USB_BEI_SPERRE` (ein PC erscheint gar nicht in der Liste) |
| V-M5-05 Inaktivität ⇒ Neustart | `${A} setzen --es id inactivity_reboot --ez ziel true`; `${U} selbstheilung`, `${U} alarme` (geplant, restMs ≈ 8 h); `${U} frist --ei minuten 10`, `${U} signal --es art ENTSPERRT`, `alarme` (restMs ≈ 10 min); `${U} inaktivitaet_jetzt --ez echt true` (echter Alarm, nicht gesperrt); dann `${U} inaktivitaet_jetzt --ez gesperrt true` (**Neustart, angekündigt**; nicht binnen 10 min nach 03) | `alarm INAKTIVITAET gebaut=true geplant=true …`; `echt`: Log `VigilAutomatik: Alarm INAKTIVITAET` und `geplant INAKTIVITAET` (neu geplant, kein Neustart – nicht gesperrt); `gesperrt`: Protokoll `AUTOMATIK: NEUSTART_BFU – Inaktivität: 10 min ohne Entsperren: Neustart wird ausgelöst`, Neustart; danach `neustartmerker … anlass=Inaktivität: 10 min ohne Entsperren`, `alarme` nach dem Start wieder geplant (Boot-Abgleich) |
| V-M5-11 Alarme nach `force-stop` wiederhergestellt | `inactivity_reboot` an, `${U} alarme` (Termin notieren); `${S} am force-stop de.ble1st.vigil` (am DO beendet das den Prozess evtl. nicht, M4-D3 Befund 5), `${U} alarme`; falls weiter `geplant=true`: `${U} alarm_verlieren --es art INAKTIVITAET` ⇒ `geplant=false`; dann `${L} sechs_stunden` (oder App öffnen = Dienststart) und `${U} alarme`; `${S} dumpsys alarm \| grep -A3 de.ble1st.vigil` | danach `geplant=true` mit **demselben** Termin (nie verschoben); `sechs_stunden: … Termine geplant=[] geplant INAKTIVITAET um <gleicher Wert> …`; `dumpsys alarm` zeigt einen `ELAPSED_WAKEUP`-Alarm von `de.ble1st.vigil` |
| Täglich (Zusatz) | `${A} setzen --es id daily_reboot --ez ziel true`, `${U} selbstheilung`, `${U} alarme`; `${U} taeglich_jetzt` (nicht gesperrt) | `alarm TAEGLICHER_NEUSTART geplant=true termin=<nächstes 04:00 Ortszeit als UTC>`; Zustandszeile „Täglicher Neustart ausgelassen: Gerät nicht gesperrt – nächster Termin morgen 04:00“, kein Neustart |
| Ablehnung fremder Lockerung (Zusatz) | `${A} setzen --es id usb_file_transfer --ez ziel true`, dann `${U} signal --es art ENTSPERRT` | Besitzliste leer ⇒ kein Auftrag; `usb_file_transfer` bleibt gesetzt (PA-U1 ist als Eigenschaft belegt) |

Am Ende: `lockscreen_lockdown`, `usb_autolock_on_screen_off`, `forensik_schutz`, `inactivity_reboot`, `daily_reboot`
aus (PIN-Simulation) oder `tools/emulator.sh reset`. Bericht `docs/GERAETETEST-VIGIL-M5-D1-2026-10-08.md`.

## Emulatortest M5 Dl. 2 – Anleitung für Sonnet

Grundlage: `tools/emulator.sh reset`, **neu gebaute** Debug-APK (versionCode 5, Commit laut Info) installieren, App
einmal öffnen (Dienststart: alle Wächter laufen einmal, die neuen setzen ihre Grundlinie). Abkürzungen wie oben
(`A`, `L`, `W`, `U`, `S=adb -s emulator-5556 shell`); Protokoll über die Seite Protokoll oder den Debug-Export,
Meldungen per `dumpsys notification --noredact | grep -A6 de.ble1st.vigil`. **Grenzen:** Der Emulator hat keine
Displaysperre (`isDeviceSecure=false`, keine Fehlversuche möglich), keine Class-3-Biometrie und kein
Vor-Neustart-Sicherheitsprotokoll – Fehlversuche, Displaysperre-Verschlechterung und Biometrie nur synthetisch.
**Neustart-Karten** (06 b, Boot-Spur c/d, Notfall-PIN) starten den Emulator neu: vorher ankündigen, danach `adb -s
emulator-5556 wait-for-device` + `sys.boot_completed=1`; startet er nicht selbst wieder, `tools/emulator.sh start`.
Zwischen zwei Reaktionsneustarts **≥ 10 min** (Schleifenschutz). Nie Notruf/Dialer, nichts aus „Nie am Emulator
setzen“ (auch nicht `safe_boot`, `required_password_complexity`), keine Uhrverstellung, kein `locksettings` direkt (E-20: nur `tools/emulator.sh displaysperre`).

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| Wächter-Seite (neu) | Start → Wächter | Abschnitt **„Gerät in fremder Hand“** mit Fehlversuchs-Schutz („läuft (ohne Grundlinie)“), Displaysperre (**„keine Displaysperre – Schutz bei Diebstahl wirkungslos“**, Warnung-Badge), Biometrie („ruht (keine Biometrie eingerichtet)“), Boot-Spur („läuft (ohne Grundlinie)“); „Kommt mit M5“ nur noch USB, SIM, Offline; Uhr/Sicherheitsprotokoll/Rechte ungenutzter Apps „läuft (ohne Grundlinie)“ (M4-Befund 11); „Jetzt prüfen“ ⇒ „20 Wächter geprüft.“ |
| Startseite Lage | Start | Zeile **„Displaysperre: keine – Schutz bei Diebstahl wirkungslos“** (kein Alarm, keine Meldung) |
| V-M5-06 a Fehlversuche (Sim.) | `${W} fehlversuch --ei anzahl 3`; `${W} lauf --es id FEHLVERSUCHE`; `${W} fehlversuch --ez richtig true` | je Signal `VigilWaechter: FEHLVERSUCHE: Fehlversuch n/5`; Protokoll 3× Ereignis `FEHLVERSUCH` (HINWEIS, Text „Fehlversuch n/5 an der Displaysperre“), **keine** Meldung, keine Reaktionszeile; `lauf … 3 Fehlversuche in Folge (Schwelle 5)`; nach `richtig`: Zustand „Erfolgreich entsperrt nach 3 Fehlversuchen – Zähler zurückgesetzt“, `fehlversuch: Zähler jetzt Fehlversuchsstand(anzahl=0, …)` |
| V-M5-06 b Schwelle ⇒ Neustart (Sim., **Neustart**) | `${W} fehlversuch --ei anzahl 5` (≥ 10 min nach dem letzten Reaktionsneustart); nach dem Start `${W} lauf --es id FEHLVERSUCHE`, `${U} alarme` | Fehlversuch 1…5, beim 5. zusätzlich `FEHLVERSUCHE_SCHWELLE` WARNUNG ⇒ Meldung Kanal `warnungen` „Fehlversuche an der Displaysperre“, Reaktionszeile `FEHLVERSUCHE_SCHWELLE: NEUSTART_BFU – Neustart wird ausgelöst`, Emulator startet neu; danach `5 Fehlversuche in Folge` (**Boot setzt nicht zurück**), `neustartmerker … anlass=Reaktion FEHLVERSUCHE_SCHWELLE`; Protokoll Boot-Spur „Neustart BOOT_COUNT n → n+1: von Vigil veranlasst (Reaktion FEHLVERSUCHE_SCHWELLE)“, **kein** `UNERWARTETER_NEUSTART`; ein weiterer `fehlversuch --ei anzahl 1` ⇒ kein zweites SCHWELLE; am Ende `fehlversuch --ez richtig true` |
| V-M5-07 Displaysperre (Sim.) | `${W} lauf --es id DISPLAYSPERRE` (zweimal); `${W} displaysperre_test`; nach > 60 s `${W} displaysperre_test --ez sicher true --ei stufe 65536 --ez soll true` | `lauf …: keine Displaysperre ereignisse=0` (zweimal, **kein Dauer-Alarm**); Protokoll beim ersten Dienststart Zustand „Grundlinie gesetzt: Keine Displaysperre eingerichtet …“; Test 1: `DISPLAYSPERRE_SCHWAECHER` GEFAHR, Meldung `gefahr` „Displaysperre geschwächt“ / „Displaysperre entfernt …“; Test 2: WARNUNG „geschwächt: hoch → niedrig“ + `SOLL_ABWEICHUNG` (Kanal `warnungen`, Detail „Richtlinien required_password_complexity“); `echte Grundlinie unverändert [sicher=false, stufe=0]` |
| V-M5-08 Biometrie (Sim.) | `${W} lauf --es id BIOMETRIE`; `${W} biometrie_test` | `lauf …: Biometrie keine, Wächter ruht`, Zustand „Wächter ruht: keine Biometrie (Klasse 3) eingerichtet“ (einmal); Test: `BIOMETRIE_NEU` GEFAHR, Meldung `gefahr` „Neue Biometrie“; Zustand „Kanarienschlüssel neu angelegt (neue Grundlinie)“; echte Grundlinie bleibt `ruht`. Echte Biometrie: am Emulator `adb -e emu finger touch 1` setzt **keinen** Fingerabdruck ein (Einrichtung braucht die Einstellungen + Displaysperre, E-20) – Karte gelb mit Verweis auf `FremdhandTest` |
| Boot-Spur a (Sim.) | `${W} boot_spur --ez shutdown false`; `${W} boot_spur --ez vigil true --ez shutdown false`; `${W} boot_spur --ez safe true`; `${W} boot_spur --ei luecke 1` | 1: `UNERWARTETER_NEUSTART` HINWEIS (Protokoll, **keine** Meldung); 2: Zeile „von Vigil veranlasst (Debug boot_spur)“, `meldungen=[]`; 3: `ABGESICHERTER_START` WARNUNG, Meldung `warnungen` „Abgesicherter Start“, **keine** Reaktionszeile `NEUSTART_BFU` (E-32); 4: „vermutlich im abgesicherten Modus … 1 Gerätestart ohne Vigil“ WARNUNG |
| Boot-Spur b idempotent | `${W} lauf --es id BOOT_SPUR` zweimal; `${L} boot` | `lauf BOOT_SPUR: BOOT_COUNT n schon bewertet ereignisse=0` (beide), Boot-Schritt `Boot-Spur: BOOT_COUNT n schon bewertet` (PB-1) |
| Boot-Spur c sauber (**Neustart**) | `adb -s emulator-5556 shell svc power reboot` (geht über `ShutdownThread` ⇒ `ACTION_SHUTDOWN`); danach `logcat -d -s VigilWaechter:I VigilTakt:I` | vor dem Neustart `VigilWaechter: BOOT_SPUR: Shutdown-Marke gesetzt`; danach Zustand „Neustart BOOT_COUNT n → n+1: sauber heruntergefahren“, **kein** Ereignis. Gegenprobe `adb reboot`: schickt **kein** `ACTION_SHUTDOWN` (belegt im Emulatortest M5 Dl. 2) ⇒ `UNERWARTETER_NEUSTART` HINWEIS ist richtig; für „sauber“ immer `svc power reboot` |
| Boot-Spur d unerwartet (**Neustart**) | `adb -s emulator-5556 emu kill`, `tools/emulator.sh start` (ohne Snapshot), App-Prozess abwarten | Protokoll `UNERWARTETER_NEUSTART` HINWEIS „Unerwarteter Neustart ohne sauberes Herunterfahren …“, Zustand „Neustart BOOT_COUNT … : unerwartet (kein Herunterfahren gesehen)“, **keine** Meldung, keine Neustart-Reaktion |
| Notfall-PIN (**Neustart**) | `${W} notfall_pin_setzen --es pin <Haupt-PIN>` (⇒ `GleichHauptPin`), dann `--es pin <andere Test-PIN>` (⇒ `Gesetzt`); Bildschirmschutz aus; Start → Einstellungen → „PIN prüfen“: zuerst eine **falsche** PIN, dann die **Notfall-PIN** eingeben | `GleichHauptPin`, dann `Gesetzt`, Protokoll SICHERHEIT „Notfall-PIN gesetzt“ (ohne PIN); falsche PIN ⇒ „Falsche PIN (Fehlversuche: 1)“; Notfall-PIN ⇒ Dialog zeigt **ebenso** „Falsche PIN (Fehlversuche: 2)“, **keine** Benachrichtigung (`dumpsys notification` ohne neue Vigil-Meldung), Protokoll Ereignis `NOTFALL_PIN` GEFAHR + `NOTFALL_PIN: MELDEN – übersprungen: stumm (keine Benachrichtigung)` + `NEUSTART_BFU – Neustart wird ausgelöst`, Emulator startet neu; Meldungen-Seite zeigt sie **nicht**; nach dem Start Haupt-PIN wieder „richtig“, Boot-Spur „von Vigil veranlasst (Reaktion NOTFALL_PIN)“. Am Ende `notfall_pin_setzen --ez entfernen true` |
| M4-Befunde | Apps: Test-APK installieren, „Freigeben“, „Vertrauen geben“/„Vertrauen entziehen“; PIN-Dialog: falsche PIN, dann sofort 6 Ziffern per `input tap` (Koordinaten aus dem Dump **vor** der falschen PIN); Simulator-Seite; `${W} uhr_test`; Wächter-Seite; nach `adb reboot` Protokoll | Status sofort „freigegeben“ bzw. „vertraut“ und Knopf gewechselt (Befunde 3/5); Knopf „Vertrauen entziehen“ **ohne** „(mit PIN)“ und ohne PIN-Dialog (E-80); alle 6 Ziffern zählen, die Meldungszeile hat festen Platz (Befund 14); Simulator-Knöpfe „UHR_VERSTELLT (WARNUNG)“, „SICHERHEITSPROTOKOLL (GEFAHR)“ und Logzeile `simulator … (Stufe …, Kanal …)` = tatsächliche Stufe; `uhr_test` Text „+2 h“ bzw. „−2 h“, Protokollzeit = jetzt (Befund 6); Vor-Neustart-Zeile „keine – Android lieferte keine …“ bzw. „… aus (nicht im Soll)“ (Befund 12); `appops set de.ble1st.vigil.testapp SYSTEM_ALERT_WINDOW allow` ⇒ `OVERLAY_NEU` für die Test-App echt (Befund 9) |
| Täglicher Neustart (E-79) | `${A} setzen --es id daily_reboot --ez ziel true`, `${U} selbstheilung`, `${U} taeglich_jetzt` (nicht gesperrt), `${U} alarme` | Zustand „Täglicher Neustart verschoben: Gerät nicht gesperrt – neuer Versuch in 15 min (1/8)“, `alarm TAEGLICHER_NEUSTART … restMs≈900000 versuche=1`; am Ende `daily_reboot` aus |

Hinweise zur Anleitung (M4-Gesamttest): **Befund 13** – läuft vor der Einführung der Debug-`export`, entfällt
Schritt 3 (Export) der Einführung (es folgt direkt „Schritt 4 von 5“) – vor der Einführung keinen Debug-Export.
**Befund 15** – in den Gesamttest M5 (Dl. 4) kommen zusätzlich: Start-Dialog einer pausierten App, „PIN vergessen“
mit gültigem Code (Codes bei der Einführung notieren, nur als „Test-Code“ berichten), Gesamtlauf nach einem
Stufenwechsel (Stufen-Seite), Neustart-Kachel mit ‹PIN› (angekündigter Neustart).

Am Ende: `daily_reboot` aus (PIN-Simulation), Notfall-PIN entfernt, `fehlversuch --ez richtig true` oder
`tools/emulator.sh reset`. Bericht `docs/GERAETETEST-VIGIL-M5-D2-2026-10-08.md`.

## Emulatortest M5 Dl. 3 – Anleitung für Sonnet

Grundlage: `tools/emulator.sh reset`, **neu gebaute** Debug-APK (versionCode 5, Commit laut Info) installieren, App
einmal öffnen. Abkürzungen wie oben (`A`, `L`, `W`, `U`, `S=adb -s emulator-5556 shell`); Log über
`adb -s emulator-5556 logcat -d -s VigilDebug:I VigilAutomatik:I VigilSignal:I Vigil:I`, Protokoll über die Seite
Protokoll, Meldungen per `dumpsys notification --noredact | grep -A6 de.ble1st.vigil`. **Synthetisch:** SIM, Offline
und Mobilfunkweg werden nur als Debug-Fakten eingespeist (die Emulator-SIM, `gsm`-Befehle und der Telnet-Port bleiben
unberührt); Automaten, Pfad, Besitzlisten, Alarme, Pipeline, Reaktionstabelle und Melder sind echt. **Nie** `wifi_state`
setzen (E-53), nie Notruf/Dialer, kein `locksettings` direkt (E-20: nur `tools/emulator.sh displaysperre`). **Neustart nur**, wenn eine Karte `NEUSTART_BFU`
einstellt (hier keine).

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| V-M5-09 a SIM entnommen (Sim.) | `${U} sim_test --ez gesperrt true`; `${U} alarme` | `sim_test Grundlinie BEREIT` (Zeile Netzstand), dann `BEREIT → FEHLT gesperrt=true → Ereignis SIM_ENTNOMMEN_GESPERRT/GEFAHR`, `geplant SIM_FRIST …`; Meldung Kanal `gefahr` „SIM entnommen“ (Text „SIM aus Slot 1 bei gesperrtem Gerät entnommen“); Protokoll: Ereignis mit `frist: offen`, Reaktionszeile `SIM_ENTNOMMEN_GESPERRT: SPERREN – übersprungen: nach der Frist (15 s), entfällt bei Entsperren`; `sim_test: echter SIM_FRIST-Alarm abgesagt`; `alarme`: `SIM_FRIST gebaut=true geplant=false termin=lauf=…` |
| V-M5-09 b Frist abgelaufen (Sim.) | ≥ 15 s nach a: `${U} sim_frist --ez gesperrt true` | Zeile „SIM-Notschalter: Frist abgelaufen, Gerät gesperrt, Slot leer – Reaktion folgt“, `Reaktion nach Frist SIM_ENTNOMMEN_GESPERRT`; Protokoll `MELDEN – übersprungen: schon vor der Frist gemeldet`, `SPERREN – ausgeführt` (Bildschirm geht aus); **keine** zweite Meldung; `gelöscht SIM_FRIST` |
| V-M5-09 c Entsperrt in der Frist (PS-2) | `${U} sim_test --ez gesperrt true` erst **nach** a/b in einem **neuen** Boot möglich (einmal je Boot) – daher: `${A} …` nicht nötig, stattdessen nach `tools/emulator.sh reset` erneut: `${U} sim_test --ez gesperrt true`, dann sofort `${U} sim_entsperrt` | Zeile „SIM-Notschalter: Reaktion abgebrochen – Gerät in der Frist entsperrt (das Ereignis bleibt)“, `gelöscht SIM_FRIST`; Meldung „SIM entnommen“ steht (aus a), **keine** `SPERREN`-Zeile „ausgeführt“ |
| V-M5-09 d einmal je Boot, entsperrt nie (PS-1) | im selben Boot erneut `${U} sim_test --ez gesperrt true`; dann `${U} sim_test --ez gesperrt false` | 1: Zeile „SIM aus Slot 1 erneut entnommen – in diesem Gerätestart schon ausgelöst“, **kein** Ereignis; 2: Zeile „… bei entsperrtem Gerät entnommen – SIM-Notschalter bewusst nicht ausgelöst“, kein Ereignis |
| V-M5-09 e echte Frist (optional) | nach `reset`: `${U} sim_test --ez gesperrt true --ez echt_frist true`, 30 s warten | der **echte** Alarm `SIM_FRIST` kommt beim echten Ausführer an (Emulator: entsperrt) ⇒ Zeile „… Reaktion abgebrochen – Gerät in der Frist entsperrt“ (`VigilAutomatik: Alarm SIM_FRIST`) |
| V-M5-10 a Offline (Sim., PO-1) | `${U} offline_test --ei minuten 35 --es schwellen 15,30,60,120`; nochmals `${U} offline_test --ei minuten 35`; `${U} offline_test --ei minuten 65` | 1: `OFFLINE_SEIT` 15 und 30 (je WARNUNG, Kanal `warnungen` „Gerät offline“, Text „seit mindestens 15/30 Minuten offline“), aufsteigend; 2: die Marke wird neu gesetzt (Debug), daher wieder 15/30 – **im echten Betrieb** nur einmal je Phase (Unit-Test PO-1); 3: 15/30/60 |
| V-M5-10 b Rücksetzen bei online | danach Bildschirm aus/an (`${S} input keyevent 26` zweimal) | echter Eingang mit Netz ⇒ Zeile „Wieder online nach n min ohne Netz“, `${U} lage` zeigt `offlineSeitLaufMs=null` im Netzstand |
| V-M5-10 c Netzweg + Diebstahl (Sim.) | `${A} setzen --es id lockscreen_lockdown --ez ziel true` (falls nicht im Soll); `${U} netzweg_test --ez mobilfunk true --ez gesperrt true`; `${U} signal --es art BILDSCHIRM_AUS --ez gesperrt true`; `${U} besitzliste`; `${U} netzweg_test --ez mobilfunk false --ez gesperrt true`; `${U} besitzliste`; `${U} signal --es art ENTSPERRT` | Bildschirm aus mit Mobilfunkweg ⇒ Besitzliste `diebstahl_sperre` enthält zusätzlich `no_change_wifi_state`, `no_config_mobile_networks` (Gegenprobe `dumpsys device_policy`); `mobilfunk false` ⇒ `diebstahl_sperre zurücknehmen [no_change_wifi_state, no_config_mobile_networks]: AUSGEFUEHRT`, Zeile „Diebstahl-Sperre: WLAN-Schalter und Mobilfunk-Einstellungen freigegeben – kein Mobilfunk-Datenweg (SIM nicht bereit)“; Entsperren ⇒ Besitzlisten leer |
| V-M5-10 d Netzweg mit `wifi_state` (nur Plan) | `${U} netzweg_test --ez mobilfunk false --ez soll true`; `${U} netzweg_test --ez mobilfunk true --ez soll true` | 1: `grund=SIM nicht bereit`, Plan `Laufzeit(… netzweg … [wifi_state], an=false)` + Zeile „Netzweg: WLAN-Sperre ausgesetzt …; Soll bleibt“; 2: kein Netzweg-Plan (nichts ausgesetzt). **Nichts** wird am Gerät gesetzt (E-53); PN-W1 belegt der Unit-Test |
| L5 Einzelschalter | `${A} setzen --es id wifi_state --ez ziel true --es unlesbar mobileDatenAn` | `VERWEIGERT codes=[L5_KEIN_NETZWEG]` (bzw. `FAKTEN_UNLESBAR`), `ruecklesen wifi_state: ist=false imSoll=false` – **es wird nichts gesetzt** |
| Funk-Auto-Aus | `${U} automatik_werte --ez wlan true --ez bt true --ei funk_minuten 1`; `${U} alarme`; `${U} funk_aus_jetzt`; `${U} funk_aus_jetzt --es funk WLAN --ez direkt true`; danach **`${S} svc wifi enable`**; zum Schluss `${U} automatik_werte --ez wlan false --ez bt false` | `alarm FUNK_AUS gebaut=true geplant=true … restMs≈300000`; `funk_aus_jetzt lage: Funklage(wlanAn=true, wlanVerbunden=true …)` ⇒ verbunden, **nichts** abgeschaltet (Emulator-WLAN „AndroidWifi“ ist verbunden); `direkt WLAN: Success` = Device-Owner-Ausnahme belegt (WLAN geht aus; `Failure … abgelehnt` ⇒ Befund); BT am Emulator meist „kein Bluetooth-Adapter“ ⇒ gelb; am Ende Alarm abgesagt |
| Reaktionswahl (E-13, E-81) | `${U} reaktion_setzen --es art OFFLINE_SEIT --es aktionen "MELDEN,SPERREN"`; `${U} reaktion_setzen --es art NOTFALL_PIN --es aktionen "MELDEN,WLAN_AUS"`; `${U} reaktion_setzen --es art SIM_ENTNOMMEN_GESPERRT --es aktionen "MELDEN,KIOSK_EIN"`; `${U} reaktion_setzen --es art OFFLINE_SEIT --ez standard true` | 1: `versuch=1: BRAUCHT_FRISCHE_PIN`, `versuch=2: AUSGEFUEHRT`, `jetzt=[MELDEN, SPERREN] eigen=true`; 2: `VERWEIGERT grund=NOTFALL_PIN: nicht erlaubt [WLAN_AUS]`, `erlaubt=[MELDEN, SPERREN, NEUSTART_BFU]`; 3: `AUSGEFUEHRT` (Kiosk erlaubt, Wirkung „kommt in M6“); 4: `jetzt=[MELDEN] eigen=false`; Protokollzeilen „Reaktion … → …“ (Herkunft OBERFLAECHE) |
| E-84 Ausfall | `${W} ausfall_test --es id UHR`; Meldung antippen; danach `${W} lauf --es id UHR` | `ausfall_test UHR: …`; Meldung Kanal `warnungen` „Wächter ausgefallen“ (o. ä.), Antippen öffnet **Wächter → Uhr** (Deep-Link `Waechter/UHR`), Startseite färbt sich; nach `lauf` Zeile „wieder in Ordnung“ |
| E-82 Fehlversuche | `${W} fehlversuch --ei anzahl 4`; `${W} fehlversuch --ei anzahl 1` (5. ⇒ Schwelle, **Neustart** angekündigt) – nur mit ≥ 10 min Abstand zu einem Reaktionsneustart; **ohne** Neustart-Wunsch stattdessen: `${U} reaktion_setzen --es art FEHLVERSUCHE_SCHWELLE --es aktionen MELDEN`, dann `fehlversuch --ei anzahl 7` | ab dem 5. Fehlversuch **jeder** ein `FEHLVERSUCHE_SCHWELLE` (6, 7, … – Nutzlast `anzahl`, je eine Meldung `warnungen`, Flutschutz ab 10/h); am Ende `fehlversuch --ez richtig true` und `reaktion_setzen --es art FEHLVERSUCHE_SCHWELLE --ez standard true` |
| E-83 Notfall-Sperre persistent | `${W} notfall_pin_setzen --es pin <andere Test-PIN>`; Reaktion ohne Neustart: `${U} reaktion_setzen --es art NOTFALL_PIN --es aktionen MELDEN`; Einstellungen → „PIN prüfen“: falsche PIN, dann Notfall-PIN; `${S} am force-stop de.ble1st.vigil`; App öffnen, „PIN prüfen“ mit der **Haupt-PIN** | nach dem Prozessneustart ist die Haupt-PIN weiter „falsch“ (Sperre bis zum Neustart, `sicherheit/notfall.json`); kein `NEUSTART_BFU`; Aufräumen: `tools/emulator.sh reset` (neuer Boot hebt die Sperre auf) – vorher nichts weiter testen |

Am Ende: Funk-Auto-Aus aus, `svc wifi enable`, Reaktionen Standard, `tools/emulator.sh reset`. Bericht
`docs/GERAETETEST-VIGIL-M5-D3-2026-10-08.md`.

## Emulatortest M5 (Gesamt) – Anleitung für Sonnet

**Vermerk nach dem Gesamttest (Befund 6, 08.10.2026):** Die Diebstahl-Sperre setzt **mit** Mobilfunkweg 7 statt 5
Restriktionen (zusätzlich Netz-Restriktionen); der E-85-Alarm steht im `dumpsys alarm` als
`…alarm.OFFLINE_PRUEFUNG`, nicht als `4207`; V-M5-01 braucht vorher `${A} setzen --es id usb_file_transfer --ez ziel
false`, weil Alltag `usb_file_transfer` setzt; E-85 „derselbe Termin“ ist nur mit echter Offline-Phase (`svc wifi
disable; svc data disable`) prüfbar.

Fasst M5 zusammen: die Karten aus „Emulatortest M5 Dl. 1/2/3“ (oben, **unverändert gültig**, dort die genauen
Erwartungen) werden einmal komplett wiederholt, dazu die Karten von Dl. 4. Grundlage: `tools/emulator.sh reset`
(Snapshot `vigil-do-basis`), **neu gebaute** Debug-APK **0.6.0 (6)** installieren, App einmal öffnen, Einführung
abschließen (PIN, Codes als „Test-Code“ notieren, Export, Stufe Alltag). Abkürzungen `A`, `L`, `W`, `U`,
`S=adb -s emulator-5556 shell` wie oben; Bedienung per `uiautomator dump` + `input tap` (Bildschirmschutz vorher aus,
am Ende an). **Neustart-Karten** vorher ankündigen, ≥ 10 min Abstand zwischen Reaktionsneustarts; sonst Reaktion
vorher auf Melden stellen (Seite Reaktionen oder `${U} reaktion_setzen`). Nie Notruf/Dialer, nichts aus „Nie am
Emulator setzen“ (auch nicht `usb_data_signaling` – die Hardware-Option nur bis zur Wort-Rückfrage bzw. mit
„Gerät kann es nicht“ prüfen), keine Uhrverstellung, kein `locksettings` direkt (E-20: nur `tools/emulator.sh
displaysperre`, Abschnitt unten).

### Teil A – Karten V-M5-01…11 (Wiederholung Dl. 1–3)

| Karte | Wo | Erwartung (Kurzform; Details in den Dl.-Anleitungen) |
|---|---|---|
| V-M5-01 Display aus ⇒ Diebstahl-/USB-Sperre | Dl. 1 | Besitzlisten gesetzt, Soll unverändert, keine Protokollzeile für den Erfolg |
| V-M5-02 Entsperren ⇒ frei | Dl. 1 | Besitzlisten leer, WD-04 (Vorgesetztes bleibt) |
| V-M5-03 USB bei Sperre ⇒ Neustart 1×/10 min | Dl. 1 (**Neustart**) | Neustart, Merker-Anlass; zweites Mal „übersprungen“ |
| V-M5-04 AOA vertraut ⇒ kein Neustart | Dl. 1 + **Seite Automatik** | Zubehör per `${U} zubehoer_merken` anlegen, dann **auf der Seite** „Vertrauen (mit PIN)“ (nur beim AOA-Eintrag sichtbar; beim OTG-Eintrag `1234:5678` **kein** Vertrauen-Knopf – D1-3); danach `usb_state … aoa` ⇒ „vertrautes Zubehör – kein Neustart“ |
| V-M5-05 Inaktivität ⇒ Neustart | Dl. 1 (**Neustart**) | Frist jetzt über die Seite Automatik (10 min, PIN) statt `${U} frist`: `${U} alarme` zeigt sofort den neuen Termin (≈ 10 min, `neuPlanen`) |
| V-M5-06 Fehlversuche | Dl. 2 + E-82 aus Dl. 3 | Schwelle über die Seite Automatik (z. B. 3, PIN) ⇒ `${W} fehlversuch --ei anzahl 3` löst bei 3 aus |
| V-M5-07 Displaysperre | Dl. 2 | wie dort |
| V-M5-08 Biometrie | Dl. 2 | wie dort (gelb ohne Emulator-Fingerabdruck) |
| V-M5-09 SIM (Sim.) | Dl. 3 | Notschalter jetzt über die Seite Automatik einschalten (PIN), dann `sim_test` usw. |
| V-M5-10 Offline/Netzweg (Sim.) | Dl. 3 + **E-85** (Teil B) | Schwellen über die Seite Automatik |
| V-M5-11 Alarme nach `force-stop` | Dl. 1 | auch `OFFLINE_PRUEFUNG` (Teil B) wird mit gleichem Termin geheilt |
| Notfall-PIN (Wiederholung, **Neustart**) | Dl. 2/Dl. 3 | jetzt **über die Seite Automatik** einrichten: „Einrichten“ ⇒ PIN-Fläche „Neue Notfall-PIN eingeben“, zweimal, dann Haupt-PIN; Versuch mit der **Haupt-PIN als Notfall-PIN** ⇒ „Die Notfall-PIN darf nicht gleich deiner PIN sein.“; zu einfache (`123456`) ⇒ Regeltext; danach Einstellungen → „PIN prüfen“: falsche PIN, dann Notfall-PIN ⇒ „Falsche PIN“, **keine** Benachrichtigung, Protokoll `Notfall-PIN eingegeben` (Klartext, D3-4), Neustart; nach dem Start „Entfernen (mit PIN)“ |
| Dl.-1–3-Zusatzkarten | Dl. 1–3 | Täglich (E-79), Ablehnung fremder Lockerung, Boot-Spur a–d, M4-Befunde, Reaktionswahl (E-13/E-81), E-84 Ausfall, E-83 |

### Teil B – Dl. 4

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| Seite Reaktionen | Start → Wächter → „Reaktionen“; „Notfall-PIN eingegeben“ antippen; „Gerät offline“ antippen, „Sperren“ an, „Mit PIN speichern“, PIN; erneut öffnen, „Standard wiederherstellen (mit PIN)“ | Gruppen „Gerät in fremder Hand“, „Schadsoftware und Einstellungen“, „Zustandswechsel (nur gezählt)“; Hinweis „Löschen gibt es nicht …“; Notfall-PIN-Auswahl zeigt **nur** Melden, Sperren, Neustart (+ Hinweis stumm), kein WLAN/BT/Stufe/Richtlinie; Offline zeigt „Kiosk einschalten – wählbar, wirkt erst mit dem Kiosk (M6)“; nach dem Speichern „eigene Wahl“, Protokoll Vorgang „Reaktion OFFLINE_SEIT → [MELDEN, SPERREN]“ und **keine** Zeile „frischer Nachweis fehlt für []“ (D3-5: „… für die Reaktionstabelle“); `${U} reaktion_setzen --es art OFFLINE_SEIT --ez standard true` nicht nötig |
| Seite Automatik – Schalter | Wächter → „Automatik“; Diebstahl-Sperre an (keine PIN), aus (PIN); Offline-Schwelle 15 an (PIN); Funk-Auto-Aus WLAN an (PIN), dann aus | Katalog-Schalter als Auftrag (Protokoll Vorgang), Abschalten fragt die PIN; Werte mit PIN, Zeile SICHERHEIT „Automatik-Einstellungen geändert: …“; Log `VigilTakt: Automatik-Einstellungen: Termine geplant=…`; Wächter-Seite: „Offline“ nicht mehr „aus (Automatik-Einstellung)“ |
| E-78 USB-Hardware | „Zusätzlich die Datenleitung kappen“ antippen | am Emulator meist „Dieses Gerät kann die USB-Datenleitung nicht abschalten.“ (Schalter gesperrt) – dann gelb mit Verweis auf `M5SeitenTest` „USB-Hardware verlangt Wort und PIN“; kann der Emulator es (`${A} fakten` ⇒ `usbAbschaltbar=true`): Rückfrage mit Bestätigungswort erscheint, falsches Wort ⇒ Fehlertext, **dann abbrechen** (nicht einschalten, E-53) |
| Zubehör entfernen | Zubehör-Eintrag „Entfernen“ | ohne PIN entfernt, `${U} zubehoer` ohne Eintrag |
| Wächter-Seite | Start → Wächter | kein „Kommt mit M5“; Abschnitt „Automaten“ mit zehn Einträgen (USB-Auto-Sperre … Funk-Auto-Aus), je Zustand + Prüfzeile; „Jetzt prüfen“ |
| Startseite Lage | `${U} netzweg_test --ez mobilfunk false --ez soll true` reicht nicht (nur Plan) – stattdessen `${U} offline_test --ei minuten 35 --es schwellen 15,30` und Startseite öffnen; `${W} ausfall_test --es id UHR`, Startseite | Zeile „Netz: offline seit 35 min“ (bis zum nächsten Eingang mit Netz); bei Ausfall Aussage **„Achtung – Wächter ausgefallen.“**, Zeile „Ausfall: Uhr“, Knopf „Zu den Wächtern“ (D3-1); nach `${W} lauf --es id UHR` wieder „Geschützt – Alltag.“ |
| E-85 Offline-Prüfalarm | Offline-Schwellen 15,30 (Seite); `${U} offline_test --ei minuten 1 --es schwellen 15,30`; `${U} alarme`; `${U} alarm_verlieren --es art OFFLINE_PRUEFUNG`; `${U} selbstheilung`; `${U} alarme`; Bildschirm aus/an (online) ; `${U} alarme` | nach `offline_test`: `alarm OFFLINE_PRUEFUNG gebaut=true geplant=true … restMs≈840000` (Marke + 15 min); nach Verlieren + Selbstheilung **derselbe** Termin; nach einem Eingang mit Netz `gelöscht OFFLINE_PRUEFUNG` und `geplant=false` |
| D1-1/D3-3 entprellt | zweimal binnen 60 s `${U} offline_test --ei minuten 35` | zweites Mal Log `VigilTakt: entprellt OFFLINE_SEIT (60 s, gleiche Art/Sache) – Quelle Offline …`, keine Protokollzeile |
| D3-2 Reihenfolge | `${A} setzen --es id lockscreen_lockdown --ez ziel true`; `${U} offline_test --ei minuten 65`; dann (online) `${U} netzweg_test --ez mobilfunk true --ez gesperrt true`, `${U} signal --es art BILDSCHIRM_AUS --ez gesperrt true`; `${U} besitzliste` | Besitzliste `diebstahl_sperre` enthält **schon beim ersten** Bildschirm-aus `no_change_wifi_state`, `no_config_mobile_networks` |
| D3-4 Protokoll-Klartexte | Seite Protokoll nach Notfall-PIN-/Fehlversuch-Karten | „Notfall-PIN eingegeben (Gefahr)“, „Fehlversuche an der Displaysperre (Warnung)“, „USB-Debugging eingeschaltet …“ – nie „Notfall pin“, „Fehlversuche schwelle“, „Adb an“ |
| D2-6 Ziffernblock | `uiautomator dump` im PIN-Dialog einer App-Seite, auf der Kachel-Seite „Gerät neu starten“, in „PIN ändern“, im Einführungs-PIN-Schritt (nach `reset`) und in der Notfall-PIN-Eingabe | die Taste „1“ hat überall **dieselbe** y-Koordinate (±2 px), ebenso „Prüfen/Weiter“ |
| Simulator 30/30 | Einstellungen → „Simulator (Debug)“; Schalter „Debug-Fakt gesperrt“ an; vorher `${U} reaktion_setzen` für `USB_BEI_SPERRE`, `FEHLVERSUCHE_SCHWELLE`, `NOTFALL_PIN` auf `MELDEN` (sonst **Neustart**; *ab M6 Dl. 1 unnötig: Schalter „Neustart unterdrücken (E-88)“, Standard an*); dann jeden Knopf (30) einmal, je Art ≥ 60 s Abstand nur bei Wiederholung | je Knopf Zeile `simulator <ART> (Stufe …, Kanal …): …`; K-C: USB „Ereignis USB_BEI_SPERRE/GEFAHR“ (Schalter aus ⇒ „kein Ereignis“), Fehlversuch HINWEIS ohne Meldung, Schwelle WARNUNG `warnungen`, Displaysperre/Biometrie GEFAHR `gefahr`, abgesicherter Start WARNUNG, unerwarteter Neustart HINWEIS ohne Meldung, SIM GEFAHR (Schalter aus ⇒ „bewusst nicht ausgelöst“), offline WARNUNG, **Notfall-PIN „Kanal keiner – stumm, keine Benachrichtigung erwartet“** (`dumpsys notification` ohne neue Vigil-Meldung), Zustandswechsel „nur gezählt“; echte Zähler unverändert (`${W} lauf --es id FEHLVERSUCHE` ⇒ 0) |
| Release ohne Simulator | (Opus belegt, siehe Dl. 4) | optional `apkanalyzer` wiederholen |

Am Ende: Reaktionen auf Standard, Automatik-Werte zurück (Seite oder `${U} automatik_werte`), Notfall-PIN entfernt,
Bildschirmschutz an, `tools/emulator.sh reset`. Bericht `docs/GERAETETEST-VIGIL-M5-GESAMT-2026-10-08.md`.

### E-20: Emulator-Displaysperre (erledigt 10.10.2026)

Ohne Displaysperre laufen alle „gesperrt“-Karten über den **Debug-Fakt** (der Emulator hat ohne Displaysperre keinen
Sperrbildschirm, `USER_PRESENT` kommt nie, `isDeviceSecure=false`). Mit einer Displaysperre am Emulator wären
zusätzlich **echt** belegbar: Keyguard „gesperrt“ für Diebstahl-/USB-Sperre (V-M5-01/02 mit echtem Entsperren und
`USER_PRESENT`), Inaktivitäts- und täglicher Neustart mit echtem `inaktivitaet_jetzt --ez echt true` (V-M5-05),
Forensik-Neustart (V-M5-03) ohne Debug-Ausführer, Fehlversuche über echte falsche Eingaben am Sperrbildschirm
(`onPasswordFailed`, V-M5-06), Displaysperre-Wächter mit echter Grundlinie „sicher“ und echter Entfernung (V-M5-07),
Fingerabdruck einrichten (V-M5-08, `adb -e emu finger touch`), SIM-Frist mit echtem Sperrzustand (V-M5-09 e), und
der Pfeffer-Schlüssel „nur entsperrt“ (E-36) unter echter Sperre.

**Umsetzung (Freigabe erteilt durch den Nutzer am 10.10.2026):** `tools/emulator.sh displaysperre [pin]` setzt die
Test-Sperr-PIN per `locksettings set-pin` (PIN-Default siehe `tools/emulator.sh`, überschreibbar per zweitem Argument oder
`VIGIL_TEST_PIN`; im Bericht nur „Test-Sperr-PIN“), prüft `${A} fakten` ⇒ `displaysperre=true` und `deviceOwner=true`
und speichert den Snapshot **`vigil-do-gesperrt`** (angelegt am 10.10.2026 auf AVD `vigil-api35`; Grundlage: `reset`
auf `vigil-do-basis` + provisionieren, Debug-APK 0.8.3 versionCode 11). `tools/emulator.sh displaysperre-aufraeumen
[pin]` räumt auf (`locksettings clear --old` + `reset` auf `vigil-do-basis`). Karten echt:
`VIGIL_SNAPSHOT=vigil-do-gesperrt tools/emulator.sh reset`, Sperren mit `input keyevent KEYCODE_SLEEP`, Entsperren per
`input keyevent KEYCODE_WAKEUP` + Swipe-up (`input swipe 540 2350 540 400 800`) + `input text <Test-Sperr-PIN>` +
`input keyevent 66`; Karten 01–09 ohne `--ez gesperrt`.

**Echt belegt am 10.10.2026:** `displaysperre=true`; Keyguard gesperrt (`mIsShowing=true`, `mInputRestricted=true`,
`mTrusted=false`); falsche PIN ⇒ Signal `PASSWORT_FALSCH` + „FEHLVERSUCHE: Fehlversuch 1/5“ (V-M5-06 echt); richtige
PIN ⇒ Signal `PASSWORT_RICHTIG` + „entsperrt, Zähler 0“ + Keyguard dismissed (`mIsShowing=false`) + systemseitiges
`USER_PRESENT` (dreimal via NearbyDiscovery im logcat belegt).

**Befund (erledigt 10.10.2026, Fix 0.8.4):** Vigil-Signal `ENTSPERRT` lief nicht ein, obwohl das System
`USER_PRESENT` broadcastet (zuerst am Emulator, am Core-M6 reproduziert und per Probe-App belegt: `USER_PRESENT`
kommt vom SystemUI (uid 10183), `SIM_STATE_CHANGED` vom Telefon-Prozess (uid 1001) – einem nicht exportierten
Empfänger werden beide nie zugestellt). Fix: beide Aktionen werden in `Anker` **exportiert** registriert
(geschützte Broadcasts – nur das System darf senden); alle übrigen Empfänger bleiben nicht exportiert.
**Echt belegt am Core-M6 (0.8.4, vc 12):** Gerät sperren → mit PIN entsperren ⇒ `VigilSignal: Signal ENTSPERRT`,
`signale … ENTSPERRT=1`, `ereignisse={ENTSPERRT=1}`, `zustand gezaehlt={… ENTSPERRT=1}`; außerdem empfängt der
Anker nun das Sticky-`SIM_STATE_CHANGED` als Grundlinie. Test `AnkerTest`: „nur USER_PRESENT und
SIM_STATE_CHANGED sind exportiert registriert, alle anderen nicht“. V-M5-02 „echtes Entsperren“ ist damit am
Emulator und am Core-M6 über das echte `ENTSPERRT` belegbar.

## Emulatortest M6 Dl. 1 – Anleitung für Sonnet

Grundlage: `tools/emulator.sh reset` (Snapshot `vigil-do-basis`), **neu gebaute** Debug-APK (versionCode 6, Commit laut
Info) installieren, App öffnen, Einführung abschließen (PIN, Codes als „Test-Code“ notieren, Export, Stufe Alltag).
Abkürzungen `A`, `L`, `W`, `U`, `S=adb -s emulator-5556 shell` wie oben; Bedienung per `uiautomator dump` + `input
tap` (Bildschirmschutz vorher aus, am Ende an). Lock-Task-Beleg: `${S} dumpsys activity activities | grep -i
locktask` (`mLockTaskModeState=LOCKED` bzw. `NONE`) und `${S} dumpsys device_policy | grep -i -A3 "lock task"`.
**Notruf:** den Knopf „Notruf“ **nie antippen**, keine Notruf-Wahl am Sperrbildschirm öffnen, keinen Dialer starten –
nur prüfen, dass der Knopf sichtbar ist (Text „Notruf“ im Dump). Die Notruf-Bestätigung (L2C) setzt nur der Debug-Befehl
`kiosk_notruf_bestaetigen` (synthetisch). **Hinweis:** Während eines Kiosks setzt Vigil `safe_boot` und `factory_reset`
als Laufzeitwirkung (Warden-Muster) und nimmt sie beim Beenden zurück; hängt der Kiosk, `tools/emulator.sh reset`.
**Neustart-Karten** (02) vorher ankündigen; danach `wait-for-device` + `sys.boot_completed=1`, ggf. `tools/emulator.sh
start`.

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| V-M6-01 a Kiosk Start (Seite) | Start → Wächter → „Kiosk“; Strenge „Standard“; „Kiosk starten (Standard)“; Dump; `${U} kiosk_stand`; `dumpsys activity … locktask`; `${U} besitzliste` | Seite zeigt „Prüfstelle: erlaubt – n prüfbare Ausstiege“; nach dem Start Kiosk-Fläche „Vigil-Kiosk“ mit Uhrzeit, „Kiosk aktiv – Standard“, Knopf **„Notruf“ sichtbar** (nicht antippen), „Beenden …“; `kiosk_stand: … aktiv=true, strenge=STANDARD … erlaubt=true … startbildschirm=true lockTaskModeState=1`; `mLockTaskModeState=LOCKED`; Besitzliste `kiosk=[factory_reset, safe_boot]`; Protokoll Vorgang „Kiosk ein (STANDARD, Anlass Nutzer)“ |
| V-M6-01 b Home/Zurück wirkungslos | im Kiosk `${S} input keyevent KEYCODE_HOME`, dann `${S} input keyevent KEYCODE_BACK`, Dump; `${S} dumpsys activity activities \| grep -i "mResumedActivity\|topResumed"` | Home: weiter die Kiosk-Fläche (Alias `KioskStartAlias` = Kiosk), kein Launcher; Zurück: Hinweis „Zurück ist im Kiosk gesperrt …“, Kiosk bleibt; `LOCKED` |
| V-M6-01 c Ausstieg nur mit PIN/Code | „Beenden …“: PIN-Dialog **ohne** Biometrie-Knopf; erst „Abbrechen“ (Kiosk bleibt), dann falsche PIN (Kiosk bleibt), dann richtige PIN; danach `kiosk_stand`, `besitzliste`, `dumpsys … locktask`; Gegenprobe mit Wiederherstellungscode (neuer Start, „Mit Wiederherstellungscode“) | Abbruch/falsch ⇒ weiter `LOCKED`; richtige PIN ⇒ Toast „Kiosk beendet.“, `NONE`, `aktiv=false … startbildschirm=false`, Besitzliste ohne `kiosk`, `dumpsys device_policy` ohne Lock-Task-Paket; Protokoll „Kiosk aus“; Code ⇒ ebenso, ein Code weniger |
| V-M6-01 d STRENG ohne/mit Notruf-Bestätigung | Seite Kiosk: „Streng“ wählen ⇒ Urteil „Rückfrage beim Start – Notruf …“; `${U} kiosk_test --ez ein true --es strenge STRENG --es herkunft KACHEL`; dann `${U} kiosk_notruf_bestaetigen`; Seite neu laden; „Kiosk starten (Streng)“; `kiosk_stand`; Home-Taste; Beenden mit PIN | Kachel-Weg: `VERWEIGERT … codes=[L2C_NOTRUF_UNBESTAETIGT, KACHEL_NUR_IN_APP]`; nach der Bestätigung „Bestätigt: Notruf im Kiosk geprüft.“, Start ohne Rückfrage, `merkmale=32` (nur `KEYGUARD`; STANDARD = 55, SCHNELL = 63), Home-Taste ohne Wirkung; Beenden wie c |
| V-M6-02 Kiosk nach Neustart (**Neustart**) | Kiosk „Standard“ starten; `${S} svc power reboot`; nach dem Start ohne Antippen Dump, `kiosk_stand`, `logcat -d -s Vigil:I VigilTakt:I \| grep -i kiosk`, `${L} boot` (Boot-Schritte) | nach dem Start sofort die Kiosk-Fläche (Alias als Startbildschirm), `LOCKED`, `aktiv=true`; Log `Kiosk beim Start: fortgesetzt (STANDARD), Kiosk-Bildschirm gezeigt` bzw. Boot-Schritt `Kiosk fortsetzen: fortgesetzt (STANDARD)…`; danach Beenden mit PIN |
| Kachel ein/aus | `${U} kiosk_notruf_bestaetigen --ez zuruecknehmen true`; `${A} kachel --es id kiosk --ez ziel true`; `kiosk_stand`; `${A} kachel --es id kiosk --ez ziel false`; `${A} kachel --es id kiosk --ez ziel true` (jetzt an) ; `${A} kachel --es id kiosk --ez oeffnen true` | 1: `antippen stand=INAKTIV: AUSGEFUEHRT` (Vorgabe Standard) + Kiosk-Fläche; 2: `VERWEIGERT codes=[KACHEL_NUR_IN_APP]`; 3: `ENTSCHAERFEN`; 4: Seite „Kiosk beenden“ mit PIN-Dialog (ohne Biometrie) ⇒ mit PIN beendet, Toast „Kiosk beendet.“ |
| L2-Verweigerung ohne Codes (synthetisch) | `${U} kiosk_test --ez ein true --es strenge SCHNELL --es simulation NUR_PIN`; dann `--es herkunft KACHEL --es simulation NUR_PIN`; dann `--es simulation KEINER`; `--es fremd com.example.app` | 1: `BRAUCHT_BESTAETIGUNG codes=[L2B_ZU_WENIG_AUSSTIEGE]` (nur PIN ⇒ Rückfrage); 2: `VERWEIGERT … [L2B_ZU_WENIG_AUSSTIEGE, KACHEL_NUR_IN_APP]`; 3: `VERWEIGERT … [L2A_PIN_SPEICHER, …]`; 4: `VERWEIGERT … [L2D_FREMD_APP]`; jeweils `aktiv=false`, `NONE` |
| Austritt ohne Nachweis | Kiosk starten (Standard); `${U} kiosk_austritt_simulieren`; dann **echt**: `${S} am task lock stop` (beendet den Lock Task am Kiosk vorbei, falls der Befehl auf API 35 existiert); `dumpsys … locktask`; `dumpsys notification --noredact \| grep -A6 de.ble1st.vigil` | Simulation: `wieder angeheftet`, Meldung Kanal `warnungen` „… Kiosk ohne Nachweis verlassen – sofort wieder angeheftet“, Protokoll Ausfall-Zeile; echt: Log `Signal SPERRMODUS_AUS`, `Kiosk-Austritt: wieder angeheftet`, binnen ~1 s wieder `LOCKED` (sonst Befund); am Ende Beenden mit PIN |
| Wachhund (#47) | Kiosk aus: `${U} wachhund_test`; Kiosk an (Standard): `${U} wachhund_test`; Wächter-Seite „Kiosk“ | aus: dritter Aufruf `… bei ausgeschaltetem Kiosk – nur zur Information, nichts ausgelöst` (bis 1.1.2 `… (Kiosk aus, nur Zustand)`), Zustandszeile, keine Meldung; an: `… bei aktivem Kiosk – fortgesetzt (STANDARD)…`, Ausfall-Meldung `warnungen` „Wachhund: 3 Prozessstarts in 60 s bei aktivem Kiosk“, Kiosk bleibt `LOCKED` |
| `KIOSK_EIN` als Reaktion (Sim.) | `${U} reaktion_setzen --es art OFFLINE_SEIT --es aktionen "MELDEN,KIOSK_EIN"`; `${U} kiosk_notruf_bestaetigen --ez zuruecknehmen true`; `${U} offline_test --ei minuten 20 --es schwellen 15`; Protokoll; dann `${U} kiosk_notruf_bestaetigen`, > 60 s warten, `${U} offline_test --ei minuten 20 --es schwellen 15`; am Ende Beenden mit PIN, `reaktion_setzen --es art OFFLINE_SEIT --ez standard true`, Schwellen zurück | ohne Bestätigung: Reaktionszeile `OFFLINE_SEIT: KIOSK_EIN – Verweigert [L2C_NOTRUF_UNBESTAETIGT]`, kein Kiosk; mit: `KIOSK_EIN – Ausgefuehrt, Kiosk-Bildschirm gezeigt`, Kiosk **Streng** (`merkmale=32`), Anlass Reaktion |
| E-87 Fehlversuchs-Schutz | Seite Automatik: Schalter „Reagieren (Fehlversuchs-Schutz)“ aus (PIN); `${W} fehlversuch --ei anzahl 5`; Protokoll; Schalter wieder an | ohne ID: `FEHLVERSUCHE_SCHWELLE` + Meldung `warnungen`, Reaktionszeile `NEUSTART_BFU – übersprungen: Fehlversuchs-Schutz (failed_attempts_guard) nicht im Soll …`, **kein** Neustart; am Ende `fehlversuch --ez richtig true` |
| E-88 Simulator | Simulator-Seite: Schalter „Neustart unterdrücken (E-88)“ an (Standard); Knopf `FEHLVERSUCHE_SCHWELLE`, `NOTFALL_PIN`, `USB_BEI_SPERRE` (mit `forensik_schutz`) | kein Neustart; Protokoll je Fall „‹ART›: NEUSTART_BFU – Neustart unterdrückt (Debug)“, Melden wie bisher (Notfall-PIN stumm) |

Am Ende: Kiosk beendet (PIN), Notruf-Bestätigung zurückgenommen, Reaktionen Standard, Bildschirmschutz an,
`tools/emulator.sh reset`. Bericht `docs/GERAETETEST-VIGIL-M6-D1-2026-10-08.md`.

## Emulatortest M6 Dl. 2 – Anleitung für Sonnet

Grundlage: `tools/emulator.sh reset`, **neu gebaute** Debug-APK installieren, Einführung abschließen (PIN, Codes,
Export-Schritt **mit SAF** – Dateiname `vigil-export-JJJJMMTT-HHMM.zip`, Stufe Alltag). Abkürzungen `A`, `L`, `S`, `X` wie
oben; Bildschirmschutz vorher aus, am Ende an. **Zerstörend (ankündigen):** E-38 löscht den Protokollschlüssel (nur
Debug) und archiviert die Kette – danach immer `reset`. Kein Notruf, keine Gradle-Aufrufe.

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| V-M6-04 a Export + Prüfung (SAF) | Protokoll → „Export“; Stand ablesen; „Protokoll jetzt exportieren“ ⇒ SAF (Downloads), Dateiname prüfen; „Export prüfen“ ⇒ „Datei wählen“ ⇒ eben gespeicherte Datei | Stand „Exporte bisher“ +1, „Seit dem letzten Export 0 Zeilen“ (bzw. wenige); Ergebnis „Intakt – unverändert seit dem Export.“, Signatur „gültig“, Kette „intakt (n Zeilen)“, Heutiges Protokoll „Teil der heutigen Kette bis Laufnummer n“; Protokoll-Zeile SICHERHEIT „Export geschrieben (signiert, …)“ |
| V-M6-04 b Export per Debug | `${X} export_debug`; `${X} export_pruefen` | `ok=true … signiert=true`; `urteil=INTAKT signatur=GUELTIG … mitMac=true praefix=Teil(…)` |
| V-M6-04 c Präfix nach weiteren Zeilen | `${W} uhr_test` (je eine Zeile „Uhr verstellt“; `${L} selbsttest` gibt es nicht – D2-5) 3×; `${X} export_pruefen` | weiter `INTAKT`, `praefix=Teil(bisN=<alte letzte Laufnummer>)` |
| V-M6-05 manipulierte Zeile | `${X} export_manipulieren`; `${X} export_pruefen --es datei vigil-export-debug-manipuliert.zip`; Datei per `${S} run-as de.ble1st.vigil cp files/vigil-export-debug-manipuliert.zip /sdcard/Download/` und auf der Seite „Export prüfen“ wählen | Log `urteil=BRUCH … kette=Bruch(position=…, grund=… MAC passt nicht \| unlesbare Zeile …)`, `dateifehler=[… protokoll.jsonl, verändert …]`; Seite „Bruch – die Datei wurde verändert.“ mit Position und Grund |
| Lagebericht ohne Kennungen | `${S} run-as de.ble1st.vigil unzip -p files/vigil-export-debug.zip lagebericht.json` (falls `unzip` fehlt: Datei nach Download kopieren und `adb pull`, dann lokal `unzip -p`) | JSON mit `boot`, `version`, `stufe`, `sollIds`, `waechter`; **keine** Seriennummer/MAC/IMEI/Konten (grep `serial\|mac\|imei` nur in Feldnamen wie `…` – keine Werte) |
| Erinnerung | `${X} export_erinnerung --ez faellig true`; `${S} dumpsys notification --noredact \| grep -A6 de.ble1st.vigil`; Benachrichtigung antippen; dann `${X} export_erinnerung` zweimal | Meldung Kanal `bericht` „Protokoll exportieren (Debug)“, Antippen öffnet Seite Export; echter Lauf direkt nach dem Export: `… KEINER – keine neue Fälligkeit` (zweimal gleich, keine zweite Meldung) |
| Startseite | Start ansehen | Zeile „Letzter Export …“ ohne „– fällig“ (frisch exportiert) |
| E-38 (**zerstörend**) | `${X} export_debug` (alte Kette sichern); `${X} schluessel_verlust_simulieren`; Startseite; `${A} setzen --es id camera_dpm --ez ziel true`; Seite Export ⇒ „Neuen Schlüssel anlegen (Wort und PIN)“: erst falsches Wort, dann richtiges Wort + falsche PIN, dann richtiges Wort + Test-PIN; danach Startseite, Protokoll-Seite, `${A} setzen --es id camera_dpm --ez ziel true` und `false`; `${X} export_debug`; `${X} export_pruefen`; `${X} export_pruefen --es datei <Kopie der alten Datei>` | nach dem Verlust: Startseite **„Achtung.“** + „Zur Seite Export“, Lage „Protokollschlüssel: fehlt …“; `setzen` ⇒ `ABGEBROCHEN … Protokoll nicht schreibbar` (E-29); falsches Wort ⇒ „falsch“, keine PIN-Abfrage; falsche PIN ⇒ Fehlversuch, nichts archiviert; richtig ⇒ Startseite ohne „Achtung“ (bzw. andere Aussage), Seite Export ohne E-38-Abschnitt, Archiv-Liste `kette-….jsonl` + `.kopf.json`; Protokoll Zeile **#1** SICHERHEIT „Protokollschlüssel neu angelegt (E-38 …); vorige Kette unprüfbar archiviert als kette-… (n Zeilen, letzte Laufnummer …, letzter Hash …)“; `setzen` wieder `AUSGEFUEHRT`; neuer Export `INTAKT`, `archive=[Archivbefund(name=kette-….jsonl, zeilen=n, verkettung=Intakt(n))]`; alter Export ⇒ `SIGNATUR_PASST_NICHT`, `praefix=Abweichend(abN=1, …)` |
| E-89 Kiosk-Ausstieg | (nur Debug-Pfad, keine Biometrie am Emulator) Kiosk starten (Seite Kiosk, Standard), „Beenden …“ mit PIN | PIN-Dialog ohne Biometrie-Knopf wie Dl. 1; Biometrie-Verweigerung ist nur per Unit-Test (PK-1) belegt |
| M5-Befunde 3/4 | Seite Automatik: Option „USB-Datenleitung kappen“ einschalten (Wort-Dialog), Abbrechen; Frist-Auswahl Inaktivität öffnen | Wort-Dialog ohne `L1_ADB_BESTAETIGEN`-Zeile; Fristen „1 Tag“, „3 Tage“ |

Am Ende: Bildschirmschutz an, `tools/emulator.sh reset`. Bericht `docs/GERAETETEST-VIGIL-M6-D2-2026-10-08.md`.

## Emulatortest M6 (Gesamt) – Anleitung für Sonnet

Fasst M6 zusammen: die Karten aus „Emulatortest M6 Dl. 1“ und „Dl. 2“ (oben, **gültig mit den Vermerken unten**) werden
einmal komplett wiederholt, dazu die Karten von Dl. 3. Grundlage: `tools/emulator.sh reset` (Snapshot
`vigil-do-basis`), **neu gebaute** Debug-APK **0.7.0 (7)** installieren, App öffnen, Einführung abschließen (PIN, Codes
als „Test-Code“ notieren, Export mit SAF, Stufe Alltag). Abkürzungen `A`, `L`, `W`, `U`, `X`, `S=adb -s emulator-5556
shell` wie oben; Bedienung per `uiautomator dump` + `input tap` (Bildschirmschutz vorher aus, am Ende an). **Notruf:**
Knopf „Notruf“ nie antippen, keinen Dialer starten (nur Sichtbarkeit prüfen). **Neustart-Karten** (V-M6-02) vorher
ankündigen. **Zerstörend (ankündigen):** E-38 (Teil B) löscht den Protokollschlüssel – danach `reset` und Grundlage neu.
Keine Uhrverstellung, nichts aus „Nie am Emulator setzen“ (Ausnahme E-92: `safe_boot` nur als Kiosk-Laufzeitwirkung),
kein `locksettings` direkt (E-20: nur `tools/emulator.sh displaysperre`, Abschnitt „E-20“ oben).

**Vermerke aus den Tests Dl. 1/Dl. 2 (D1-5, D2-4/5):** Die Besitzliste im Kiosk ist nur `[safe_boot]`, wenn
`factory_reset` schon im Alltag-Soll steht (Erwartung „`kiosk=[safe_boot]` oder `[factory_reset, safe_boot]`“); Home ist
in STRENG nicht gesperrt, führt aber über den Alias in die Kiosk-Fläche (Erwartung „bleibt im Kiosk“); `am task lock
stop` ist am Emulator wirkungslos – Austritt ohne Nachweis nur mit `kiosk_austritt_simulieren` belegbar; nach einem
Neustart steht `LOCKED` erst nach der Logzeile „Kiosk-Bildschirm: ANGEHEFTET“ (bis ~30 s unter Last); `cmd statusbar
click-tile` braucht vorher `cmd statusbar add-tile de.ble1st.vigil/…KioskKachel`; Zeilen für V-M6-04 c mit `${W}
uhr_test`; `export_erinnerung --ez faellig true` setzt **nur die Meldung**, nicht die Lage-Zeile der Startseite.

### Teil A – Kiosk (V-M6-01/02 und die Dl.-1-Karten)

| Karte | Wo | Erwartung (Kurzform) |
|---|---|---|
| D1-1 Seite Kiosk erreichbar | Start → Wächter → Knopf **„Kiosk“** | Seite Kiosk öffnet sich (Status, Strenge, „Kiosk starten …“); `uiautomator dump` enthält „Kiosk starten“ |
| V-M6-01 a–d | Dl. 1 – **jetzt über die Seite Kiosk** statt `kiosk_test` | wie Dl. 1 (mit Vermerken); Seite zeigt „Prüfstelle: erlaubt – n prüfbare Ausstiege“, bei „Streng“ ohne Bestätigung „Rückfrage beim Start – Notruf …“, nach `kiosk_notruf_bestaetigen` „Bestätigt: Notruf im Kiosk geprüft.“ |
| V-M6-02 Kiosk nach Neustart (**Neustart**) | Dl. 1 | wie dort; zusätzlich `dumpsys dropbox --print data_app_anr` ohne neuen Vigil-ANR (D1-3) |
| D1-2 Wachhund | Kiosk an (Standard), Kiosk beenden, wieder starten; `${U} kiosk_stand` | `wachhundBoot` bleibt beim Kiosk-Start/-Ende gleich (keine Zählung bei Neubindung ohne Prozessneustart); `${U} wachhund_test` wie Dl. 1 |
| D1-4 „Wird geprüft …“ | PIN-Dialog (z. B. Kiosk beenden), PIN eingeben und Screenshot während der Prüfung | Statustext in neutraler Farbe (nicht rot) – Screenshot, gelb, wenn zu kurz sichtbar |
| E-89 am Emulator | Kiosk (Standard) starten; `${U} kiosk_test --ez ein false --es simulation BIOMETRIE`; dann `--es simulation PIN` | 1: `versuch=2 (Nachweis BIOMETRIE simuliert): VERWEIGERT grund=Nachweisquelle nicht zulässig …`, `aktiv=true`, `LOCKED`; 2: `AUSGEFUEHRT`, `NONE` |
| Übrige Dl.-1-Karten | Dl. 1 | Kachel ein/aus, L2-Verweigerung, Austritt (simuliert), `KIOSK_EIN` als Reaktion, E-87, E-88 – wie dort |

### Teil B – Export (V-M6-04/05, E-38, Erinnerung)

| Karte | Wo | Erwartung |
|---|---|---|
| V-M6-04 a–c, V-M6-05, Lagebericht | Dl. 2 (Vermerk `uhr_test`) | wie dort; **D2-1:** bei der manipulierten Datei zeigt die Seite „Bruch – …“, **„Signatur: Signatur ok, Inhalt trotzdem verändert (die Signatur deckt nur das Manifest)“** und **„Heutiges Protokoll: nicht verlässlich – …“** (kein „Teil der heutigen Kette“) |
| D2-3 Erinnerung erst nach der Einführung | vor dem Abschluss der Einführung (`reset`, App öffnen, Einführung nicht abschließen): `${X} export_erinnerung`; `dumpsys notification --noredact \| grep -A6 de.ble1st.vigil` | `export_erinnerung: Export-Erinnerung: Einführung offen – keine Meldung`, keine Meldung „Protokoll exportieren“; nach dem Abschluss wie Dl. 2 |
| D2-2 Startseite aktualisiert sich | Startseite offen lassen; `${X} export_debug`; nach ~1 s `uiautomator dump` | Zeile „Letzter Export …“ zeigt die neue Uhrzeit **ohne** Zurück-Navigation |
| Erinnerung, Startseite | Dl. 2 | wie dort (Vermerk: `faellig true` nur Meldung) |
| E-38 (**zerstörend**) | Dl. 2, zuletzt in Teil B | wie dort; zusätzlich vor dem Ausweg Wächter → „Auswege und Schlüssel“: Zustand „Achtung – …“, Mangel „Protokollschlüssel fehlt (E-38 …)“ und „Protokoll nicht schreibbar (E-29 …)“; danach `reset` und Grundlage neu |

### Teil C – Dl. 3: Wochenbericht, Ausweg-Bewerter, Netzprotokoll, Auto-Revoke, M5-Befunde

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| V-M6-03 a Wochenbericht jetzt (Seite) | Bildschirm 3× aus/an (`${S} input keyevent KEYCODE_SLEEP` / `KEYCODE_WAKEUP`), `${W} uhr_test` 2×; Protokoll → „Wochenbericht“ → „Jetzt erstellen“ | Rückmeldung „Bericht erstellt.“ unten; Bericht „TT.MM.JJJJ bis TT.MM.JJJJ“, Badge, „Von Hand erstellt (ohne Benachrichtigung)“; Abschnitte Ereignisse der Woche, **Hinweise der Woche** (enthält „Uhr verstellt“ als Hinweis, **keine** Warnung/Gefahr-Art, **kein** „Bildschirm aus“), Nur gezählt („Bildschirm aus: n“, „Entsperrt: n“, ggf. „Laufzeitwirkung …“), Wächter, Protokoll/Export/Änderungen („Stufe: ALLTAG“), Kiosk („Kiosk gestartet: n · beendet: m“ aus Teil A); keine neue Benachrichtigung |
| V-M6-03 b Wochenlauf mit Meldung (Sim.) | `${X} wochenbericht_jetzt --ez melden true`; `${S} dumpsys notification --noredact \| grep -B2 -A8 de.ble1st.vigil`; Meldung antippen; `${X} wochenbericht_jetzt` | Log `wochenbericht_jetzt melden=true: …`; **eine** Meldung Kanal `bericht` Titel „Wochenbericht“; Antippen öffnet die Seite Wochenbericht; zweiter Aufruf: „Nur gezählt: Nichts gezählt.“ (Zähler geleert) und Verlauf mit 2 Einträgen; Protokoll-Zeile Typ BERICHT |
| Ausweg-Bewerter synthetisch | Wächter → „Jetzt prüfen“; Wächter-Detail „Auswege und Schlüssel“; `${X} ausweg_test --ei codes 0`; Startseite; Benachrichtigungen; `${X} ausweg_test --ei codes 0` erneut; `${X} ausweg_stand` | Am Emulator schon echt **rot**: Mangel „Schlüssel nur in Software, kein TEE (E-45)“ (Zustand sichtbar, Prüfzeile **ohne** Ausfall-Badge); Detail: „Vigil-PIN: vorhanden“, „Wiederherstellungscodes: vorhanden“, „Biometrie (Klasse 3): fehlt“, „Gezählt wie beim Kiosk (L2): 2 prüfbar, mindestens 2 nötig.“; nach `codes 0`: Log `1 Auswege prüfbar – nur 1 von mindestens 2 …`, Startseite Zeile **„Ausweg: nur 1 prüfbar“**, **eine** Meldung Kanal `warnungen` „Auswege prüfen“; zweiter Aufruf: keine zweite Meldung; `ausweg_stand` ⇒ wieder 2 prüfbar, Lage-Zeile weg |
| Netzprotokoll (Experte) | Schutz → Katalog → „network_logging“ einschalten (Experte; ggf. Rückfrage bestätigen); im Emulator Netzverkehr erzeugen (`${S} ping -c 3 example.com`, Browser-Seite laden); warten bis `logcat -s VigilAdmin:I Vigil:I \| grep -i netzprotokoll` eine Zeile zeigt (Android liefert Stapel erst nach ~1200 Ereignissen bzw. 1,5 h – sonst gelb „kein Stapel“); `${X} netzprotokoll_stand`; Seite Sicherheitsprotokoll | Log `Netzprotokoll: n Ereignisse aus Stapel … übernommen`; Abschnitt „Netzprotokoll (Experte)“: „Netzprotokoll ist an …“, Zähler, letzte Einträge `dns · <app> → <name>` ohne Inhalte, Hinweis „älter als 7 Tage löscht Vigil automatisch“; danach Richtlinie wieder **aus** |
| Netzprotokoll Löschung > 7 Tage (Sim.) | `${X} netzprotokoll_alt_einspeisen --ei tage 8`; `${X} netzprotokoll_stand`; `${X} netzprotokoll_bereinigen`; `${X} netzprotokoll_stand`; `${L} boot` nicht nötig | vorher `eintraege` +3, `aeltester` ≈ jetzt − 8 Tage; `Netzprotokoll bereinigt: 3 entfernt`; danach kein Eintrag älter als 7 Tage |
| Auto-Revoke (#16, V-M6-06) | Wächter → „Rechte ungenutzter Apps“ | Zustand „nicht lesbar“ (am Emulator erwartet) bzw. „Systemfunktion aktiv“; Detail mit Erklärung und Pfad „App-Aktivität bei Nichtnutzung pausieren“; keine Meldung |
| M5-Befund 1 Rückmeldung unten | Seite Automatik: ganz nach unten scrollen, Notfall-PIN „Einrichten“ mit der Haupt-PIN als Notfall-PIN | Text „Die Notfall-PIN darf nicht gleich deiner PIN sein.“ **unten verankert** sichtbar (ohne Hochscrollen) |
| M5-Befund 2 kein Start-ANR | `${S} am force-stop de.ble1st.vigil`; `${S} am broadcast -a android.app.action.SECURITY_LOGS_AVAILABLE -n de.ble1st.vigil/.VigilDeviceAdminReceiver` (falls verweigert: Neustart aus V-M6-02 nutzen); `dumpsys dropbox --print data_app_anr \| grep -c de.ble1st.vigil` | kein neuer Vigil-ANR; Log `VigilStrang`/`Vigil: Protokoll beim Start` erscheint; `WorkManagerInitializer` nicht im Hauptfaden |
| M5-Befund 5 Termin sofort weg | Seite Automatik: „Täglich neu starten“ an (Experte; ggf. über `${A} setzen --es id daily_reboot --ez ziel true`), `${U} alarme`; dann **aus** über `${A} setzen --es id daily_reboot --ez ziel false` (PIN simuliert); sofort `${U} alarme` | nach „aus“ sofort `alarm TAEGLICHER_NEUSTART … geplant=false` (ohne `${U} selbstheilung`) |
| 200 % Schrift | `${S} settings put system font_scale 2.0`; Seiten Wochenbericht, Wächter-Detail „Auswege und Schlüssel“, Sicherheitsprotokoll (Netzprotokoll-Abschnitt), Export prüfen; danach `1.0` | Text bricht um, nichts abgeschnitten, Rückmeldung unten lesbar |

Am Ende: Kiosk beendet (PIN), Notruf-Bestätigung zurückgenommen, `network_logging` aus, Reaktionen Standard,
Bildschirmschutz an, `font_scale 1.0`, `tools/emulator.sh reset`. Bericht `docs/GERAETETEST-VIGIL-M6-GESAMT-2026-10-08.md`.

## Emulatortest M7 Dl. 1 – Anleitung für Sonnet

**Vorher (Supervisor, Opus-Lauf, nicht der Testagent):** `./gradlew assembleDebug :app:assembleUpdateProbe` – zwei
APKs: `app/build/outputs/apk/debug/app-debug.apk` (**0.7.0, vc 7**) und `app/build/outputs/update-probe/
app-updateProbe.apk` (**0.7.0-probe, vc 8**, gleiche Debug-Signatur). Der Testagent baut nichts. Grundlage:
`tools/emulator.sh reset`, vc-7-APK installieren, App öffnen, Einführung (PIN, Codes als „Test-Code“, Export, **Stufe
Alltag**). Abkürzungen `A`, `L`, `W`, `U`, `X`, `S` wie oben. **Festung ist am Emulator nicht anwendbar** (enthält IDs
aus „Nie am Emulator setzen“) ⇒ Selbstupdate unter **Alltag + Einzel-IDs** (z. B. `camera_dpm`, `factory_reset`).
Notruf nie antippen. Kein `pm uninstall`, kein `pm clear`.
**Vermerke (M6-Gesamttest Befund 6):** `adb push` nach `/sdcard/Download` scheitert, solange `usb_file_transfer` im
Soll steht ⇒ vorher `${A} setzen --es id usb_file_transfer --ez ziel false`, pushen, danach `ziel true`; ein zweites
`cmd statusbar click-tile` nach dem Beenden braucht `remove-tile` + `add-tile`; der Abschnitt Notfall-PIN liegt auf der
Seite Automatik in der Mitte, nicht am Ende.

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| Info-Seite | Einstellungen → Info | „Signatur-Selbstprüfung“: Badge „kein Release-Fingerabdruck hinterlegt“, eigener Fingerabdruck gekürzt (`XX:XX:XX:XX … XX:XX:XX:XX`), „Release-Fingerabdruck hinterlegt: nein – …“; Betrieb: Backup-Dienst (am Emulator meist „aus – gut“ oder „an – prüfen“, Wert mit `${X} backup_status` vergleichen), Keystore-Stufe `SOFTWARE`, Selbstschutz „Stopp erzwingen frei, Deinstallieren frei (nicht im Soll)“; „Letzte Prozessenden“; **keine** Platzhalter-Seite mehr (Einstellungen → Update ist eine echte Seite) |
| Selbstprüfung | `${X} integritaet_jetzt` | `release=false debuggable=true … ⇒ KEIN_FINGERABDRUCK stufe=null …`; keine Mitteilung; Protokoll einmal Zeile „Selbstprüfung: kein Release-Fingerabdruck hinterlegt“ (Typ WAECHTER/ZUSTAND, nicht bei jedem Start erneut) |
| Prozessenden | **M7-D1-Befund 5:** `am force-stop` ist am Emulator für den Device Owner wirkungslos. Absturz: `${S} run-as de.ble1st.vigil kill -11 $(${S} pidof de.ble1st.vigil)`, App öffnen, `${X} exit_gruende`; still: dasselbe mit `kill -9` | `-11` ⇒ eine Zeile „Prozessende: Absturz (nativ/Signal) …“ ohne Stacktrace + Mitteilung WARNUNG (höchstens 1 je 24 h), unter Info sichtbar; `-9` ⇒ `exit grund=… SIGNALED` **ohne** Zeile/Mitteilung (gewollt: Signal 9 ist kein Absturz) |
| V-M7-01 Update gleiches Zertifikat (vc 7 → 8) | Probe nach `/data/local/tmp/probe.apk` pushen und per `run-as` nach `files/probe.apk` (siehe Debug-Abschnitt); `${X} update_pruefen --es datei probe.apk`; dann **über die Oberfläche**: Probe zusätzlich nach `/sdcard/Download/` (Vermerk `usb_file_transfer`), Einstellungen → Update → „APK wählen“ → Datei; Prüfergebnis ansehen; „Installieren (mit PIN)“ → PIN | Log: alle Regeln `ERFUELLT`, `ERLAUBT`; Seite: Badge „Alle Regeln erfüllt“, „✓ Neuere Version …: 0.7.0 (7) → 0.7.0-probe (8)“, „✓ Identisches Signaturzertifikat …“; nach PIN: „Installation gestartet (Session n) …“, Vigil startet neu; `${S} dumpsys package de.ble1st.vigil \| grep versionCode` ⇒ `versionCode=8`; Mitteilung Kanal `bericht` „Vigil-Update – Update installiert: Version 0.7.0-probe (vc 8)“; Protokoll SICHERHEIT „Selbstupdate geprüft: erlaubt …“, „Selbstupdate gestartet: Session n, … SHA-256 … (zweimal geprüft)“, „Selbstupdate installiert: jetzt Version 0.7.0-probe (8)“; Boot-Abgleich „App-Update“; Wächter „Selbstupdate“ grün; `${X} update_stand` ⇒ `letztes=Selbstupdate installiert …`. Alternativ ohne SAF: `${X} update_installieren --es datei probe.apk --ez freigabe true` |
| V-M7-02 Downgrade verweigert | nach V-M7-01 (vc 8 installiert): vc-7-Debug-APK als `files/alt.apk` ablegen; `${X} update_pruefen --es datei alt.apk`; dieselbe Datei über die Seite | `VERWEIGERT`, `regel VERSION VERLETZT: Downgrade: Datei 0.7.0 (7) ist älter als 0.7.0-probe (8)`; Seite Badge „Verweigert“, **kein** „Installieren“-Knopf; Zeile SICHERHEIT „Selbstupdate geprüft: verweigert – Neuere Version …“. Gleiche Version: Probe noch einmal prüfen ⇒ `gleiche Version` |
| V-M7-03 fremdes Paket / Zertifikat | `testapk/build/outputs/apk/debug/testapk-debug.apk` als `files/fremd.apk`; `${X} update_pruefen --es datei fremd.apk`; zusätzlich eine Textdatei (`echo x > …`) als `files/kein.apk` | `regel PAKET VERLETZT: Datei ist „de.ble1st.vigil.testapp“, nicht de.ble1st.vigil`; Textdatei ⇒ `regel APK VERLETZT: keine lesbare APK`. **Fremdes Zertifikat** ist am Emulator ohne zweiten Schlüssel nicht herstellbar – belegt nur per Unit-Test (PU-1, `SelbstupdateTest`) – im Bericht „gelb, per Unit-Test belegt“ |
| L7 bei offener Session | (nur lesen) `${A} fakten` während keiner Installation | `zustand: … selbstupdateSessions=0`; `fakten: … selbstupdateOffen=false` |
| V-M7-04 Stopp erzwingen/Deinstallieren gesperrt (**zerstörend, ankündigen, nur mit Debug-Freigabe des Supervisors**) | `${A} setzen --es id self_protection --ez ziel true` (PIN simuliert; Rückfrage L7 nur bei aktiver Installationssperre); `${X} selbstschutz_stand`; Einstellungen → Apps → Vigil ansehen (Knöpfe „Beenden erzwingen“/„Deinstallieren“); **danach `tools/emulator.sh reset`** (der Schutz bleibt sonst bestehen) | `selbstschutz_stand: stoppGesperrt=true deinstallierenGesperrt=true imSoll=true`; Info „Stopp erzwingen gesperrt, Deinstallieren gesperrt (im Soll)“; in den Einstellungen beide Knöpfe ausgegraut. Ohne Freigabe: Karte auslassen (`self_protection` steht in „Nie am Emulator setzen“) |
| M6-Befunde | wie M6 Gesamt Teil C (Wochenbericht) und Kiosk Teil A, jeweils nur die Erwartung | vor der Einführung: Log `Wochenbericht: Einführung offen – kein Bericht, keine Meldung`, Startseite **ohne** „Ausweg: …“; danach Kopf **„Achtung – Auswege prüfen.“** (E-99, am Emulator wegen SOFTWARE-Keystore dauerhaft – gewollt); Wochenbericht „Wächter: Ausfälle in der Woche: n (offen: m)“ und Kurzzeile gleich; „Hinweise der Woche“ ohne doppelten Präfix; Kiosk-Start/-Ende **ohne** Meldung „Standard-App geändert“ |
| E-97 | Seite Wächter offen lassen, `${W} uhr_test`; Seite Protokoll offen lassen, `${X} export_debug` | Wächter-/Protokoll-Seite zeigen die neue Zeile nach ~1 s **ohne** Zurück-Navigation |

Am Ende: `usb_file_transfer` wieder an, Bildschirmschutz an, `tools/emulator.sh reset`. Bericht
`docs/GERAETETEST-VIGIL-M7-D1-2026-10-08.md`.

## Emulatortest M7 (Gesamt) – Anleitung für Sonnet

Fasst M7 zusammen: die Karten aus „Emulatortest M7 Dl. 1“ (oben, **gültig mit den Vermerken dort**, jetzt
**0.8.0 vc 8 → Probe 0.8.0-probe vc 9**) einmal komplett, dazu die Karten von Dl. 2. **Vorher (Supervisor, Opus-Lauf):**
`tools/pruefen.sh` – baut **in einem Lauf** `app/build/outputs/apk/debug/app-debug.apk` (0.8.0, vc 8),
`app/build/outputs/update-probe/app-updateProbe.apk` (0.8.0-probe, vc 9) und
`app/build/outputs/apk/r8test/app-r8test.apk` (0.8.0, vc 8, R8, debug-signiert). Info → „Commit“ darf **kein**
`-dirty` tragen (sonst stammt die APK nicht aus einem Commit – Bericht gelb). Der Testagent baut nichts. Grundlage:
`tools/emulator.sh reset`, vc-8-Debug-APK, Einführung (PIN, Codes als „Test-Code“, Export, Stufe Alltag).
Abkürzungen `A`, `L`, `W`, `U`, `X`, `S` wie oben. Notruf nie antippen; kein `pm uninstall`, kein `pm clear`; nichts aus
„Nie am Emulator setzen“; E-20 (`locksettings`) **erledigt** – Snapshot `vigil-do-gesperrt` angelegt; Sperr-Karten laufen echt (Befund `ENTSPERRT` siehe Abschnitt „E-20“).

### Teil A – V-M7-01…04 (Wiederholung Dl. 1, Vermerke beachten)

| Karte | Erwartung (Kurzform) |
|---|---|
| V-M7-01 Update vc 8 → 9 über die Oberfläche | wie Dl. 1 mit „0.8.0 (8) → 0.8.0-probe (9)“; danach Wächter-Detail **„Selbstupdate“** listet die Zeilen „Selbstupdate geprüft/gestartet/installiert …“ (M7-D1-Befund 4); Ergebnis- und Mitteilungszeit im Format `TT.MM.JJJJ, HH:MM` (Befund 3) |
| V-M7-02 Downgrade, V-M7-03 fremdes Paket/keine APK | wie Dl. 1 (vc 8 gegen vc 9) |
| V-M7-04 Selbstschutz (**zerstörend, nur mit Freigabe**) | wie Dl. 1, danach `reset` |
| Prozessenden (Befund 5) | Karte „Prozessenden“ oben (mit `run-as … kill -11` / `kill -9`); Mitteilung und Info mit deutschem Datum |
| E-99-Knopf (Befund 2) | am Emulator ist der Kopf „Achtung – Auswege prüfen.“ dauerhaft (E-45): Knopf **„Auswege prüfen (Wächter)“** sichtbar, öffnet die Wächter-Seite |

### Teil B – Dl. 2

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| V-M7-05 r8test-Rauchtest aller Seiten | nach Teil A (`reset`, vc-8-Debug-APK, Einführung): `adb -s emulator-5556 install -r app/build/outputs/apk/r8test/app-r8test.apk` (gleiche Signatur ⇒ ohne Datenverlust, DO bleibt; ist nach V-M7-01 noch die Probe mit vc + 1 installiert, braucht es **einmal `install -r -d`** – M7-Gesamttest Befund 5b); App öffnen; **jede Seite** über die Oberfläche öffnen: Start, Einführung (nur ansehen), Schutz, Katalog (Experte aufklappen), eine Richtlinie, Apps, Eingabe, Wächter, ein Wächter-Detail, Meldungen, Reaktionen, Automatik, Kiosk (nur Seite, **nicht** starten), Protokoll, Sicherheitsprotokoll, Wochenbericht, Export, Export prüfen, Einstellungen, Codes (nur ansehen), PIN ändern (abbrechen), Maßnahmenwerte, FRP-Konten, Update, Info; je Seite `uiautomator dump`; danach `${S} pidof de.ble1st.vigil` und `dumpsys dropbox --print data_app_crash \| grep -c de.ble1st.vigil` | kein Absturz, kein ANR; Info → Build **„r8test (R8-Prüfbau, debug-signiert – nie verteilen)“**, Signatur „Debug-Build …“; **keine** Debug-Seite (Simulator) in den Einstellungen; `${X} …`-Befehle antworten **nicht** (`am broadcast … .debug.…` ⇒ „Broadcast completed: result=0“ ohne Logzeile – kein Debug-Empfänger im r8test); `${S} dumpsys package de.ble1st.vigil \| grep -E "versionCode\|flags="` ⇒ `versionCode=8`, `flags=` **ohne** `DEBUGGABLE`. Am Ende Debug-APK wieder installieren (`install -r`, gleiche vc) |
| V-M7-06 API-36-AVD-Lauf | Abbild liegt lokal (`system-images;android-36;default;x86_64`, `sdkmanager --list_installed`, 08.10.2026 belegt). Einmalig: `VIGIL_AVD=vigil-api36 VIGIL_ABBILD="system-images;android-36;default;x86_64" tools/emulator-einrichten.sh`; dann **nur** mit `VIGIL_AVD=vigil-api36 VIGIL_SNAPSHOT=vigil-do-basis-36` und **ohne** laufende `vigil-api35`: `tools/emulator.sh start`, `VIGIL_AVD=vigil-api36 tools/emulator.sh provisionieren` (vc-8-Debug-APK), `… snapshot-sichern`. Danach: App öffnen, Einführung, Stufe Alltag (**ohne Einführung bietet die Startseite keine Navigation** – Info/Einstellungen erst danach, M7-Gesamttest Befund 5a); Info ansehen; `${A} setzen --es id auto_time --ez ziel true` (PIN simuliert) und `${S} dumpsys device_policy \| grep -i autotime`; Rauchtest wie V-M7-05 mit der **Debug**-APK (Start, Schutz, Wächter, Protokoll, Einstellungen, Info) | Provisioning `Success`; Info **„Erweiterter Schutz (Android 16): aus“** (oder „an“; **nicht** „nicht verfügbar“); Logzeile `Erweiterter Schutz: …` beim Start; `auto_time` über `setAutoTimePolicy` (Rücklesen ok, Uhr-Schalter in den Systemeinstellungen gesperrt); kein Absturz. Danach Emulator `stop`; die Warden-AVD nie anfassen. Falls `emulator-einrichten.sh` am Abbild scheitert (kein `google_apis` ⇒ DO-Provisioning geht trotzdem): Karte gelb mit Fehlermeldung |
| Erweiterter Schutz (API 35) | auf `vigil-api35`: Einstellungen → Info | Zeile „Erweiterter Schutz (Android 16): nicht verfügbar (Android 15)“ |
| FRP-Konten (E-54) | Einstellungen → **FRP-Konten**; Feld „Google-Konto-ID“: `12ab34` tippen | Liste „Google-Konten auf diesem Gerät“: „Keine Google-Konten … (am Emulator ohne Play-Dienste immer leer)“; Feld nimmt nur Ziffern (`1234`); „Konto-ID speichern (mit PIN)“ ⇒ PIN-Dialog; nach PIN Rückmeldung „gespeichert“, Liste zeigt `1234`, Einstellungen-Zeile „1 eingetragen“; `${A} fakten` ⇒ `frpKonten=1`; „Konto-ID 1234 entfernen (mit PIN)“ ⇒ wieder leer, `frpKonten=0`. `frp_policy` bleibt am Emulator „nicht unterstützt“ (kein PDB/GMS) – **nicht** einschalten. Falsche PIN ⇒ nichts gespeichert |
| Barrierefreiheit – TalkBack | `${S} pm list packages \| grep -i talkback`; **falls vorhanden**: `${S} settings put secure enabled_accessibility_services com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService` und `${S} settings put secure accessibility_enabled 1`, Startseite, Wächter, Info antippen/wischen (Screenshot), danach beide Werte zurücksetzen (`settings delete secure enabled_accessibility_services`, `accessibility_enabled 0`). **Sonst** (google_apis ohne TalkBack erwartet): `uiautomator dump` auf Start, Wächter, Katalog, PIN-Dialog, Einstellungen | ohne TalkBack: jeder `clickable="true"`-Knoten **oder sein Kind** hat `text` oder `content-desc` (Compose fasst die Beschriftung des Kinds am klickbaren Knoten zusammen, M7-Gesamttest Befund 3a; Zurück-Pfeil: `content-desc="Zurück"`, PIN-Taste Löschen: `content-desc="Löschen"`, Befund 3b); Katalog-Kopf „Experte …“ ist **ein** klickbarer Knoten (kein zweiter „Anzeigen“-Knopf); Statusaussage der Startseite als ein Knoten mit Aussage + Satz. Mit TalkBack: Reihenfolge Titel → Aussage → Inhalt → Rückmeldung; Bedienungshilfen-Wächter zählt TalkBack **nicht** als Dritt-App (System-App ⇒ `davon 0 Dritt-Apps`, **keine** WARNUNG – gewollt, M7-Gesamttest Befund 4); WARNUNG nur bei Bedienungshilfen von Dritt-Apps. Hinweis: Vigil sperrt mit `accessibility_ime_allowlist` fremde Bedienungshilfen – vorher nicht im Soll (Stufe Alltag ohne Experten-ID) |
| Barrierefreiheit – 200 % | `${S} settings put system font_scale 2.0`; Start, Wächter, Katalog, FRP-Konten, Info, Update, PIN-Dialog; danach `1.0` | nichts abgeschnitten, Knöpfe vollständig lesbar, Rückmeldung unten lesbar |
| M7-D1-Befunde | Info → Commit; Prozessende-Mitteilung (Teil A) | Commit ohne `-dirty` (bei sauberem Bau); Datumsformat deutsch überall |

### Nachtest 0.8.1 (Bericht `GERAETETEST-VIGIL-081-2026-10-08.md`) – Stand (0.8.2)

| Befund | Stand |
|---|---|
| 1 Info: Fehlerpfad „Versuch 1“ nur auf API 36 | **Anleitung:** Karte „Provisioning-Erststart“ nennt API 36 als belegende Stelle |
| 2 Info: kein Weg für frischen Zustand | **behoben:** `tools/emulator.sh start-neu [--fenster] [--ja-loeschen]` (`-wipe-data -no-snapshot-load -no-snapshot-save`, Warnung, 5 s Bedenkzeit, verweigert bei laufendem Emulator und – ohne `--ja-loeschen` – bei der AVD mit dem Basis-Snapshot); `tools/emulator-einrichten.sh --name <AVD>` (Warden-AVDs ausgeschlossen). **Empfehlung: zweite AVD `vigil-api35-frisch`** für frische Tests, `vigil-api35` + `vigil-do-basis` bleiben unberührt. `start`, `start-fenster`, `reset`, `snapshot-sichern`, `stop`, `status`, `provisionieren`: Aufrufmuster per Stub-SDK alt/neu verglichen, gleich. Hinterlassene AVD `vigil-api35-081` (Nachtest) kann der Nutzer mit `avdmanager delete avd -n vigil-api35-081` entfernen |
| 3 Info: Screenshots schwarz, PIN-Feld API 36 | **Anleitung:** Karte „Provisioning-Erststart“ ergänzt |
| 4 GERING Protokoll „wieder in Ordnung – wieder in Ordnung“ | **behoben:** `ProtokollZustand.befundKurz` – Text gleich der Art (oder leer) ⇒ nur „Wächter: Art“ (Test in `ProtokollTest`) |
| 5 GERING Text unter „ADB-Sperre jetzt“ beschreibt nur „aus“ | **behoben:** `adbJetztText(an)` in Einführung und Stufen-Seite – an: Sperre mit der Stufe, adb-Zugriff endet, Rückweg (unter „Alle Richtlinien“ aufheben, adb selbst in den Entwickleroptionen einschalten); aus: bisheriger Text (Compose-Tests in `SchutzComposeTest`) |
| 6 Info (nicht belegt) | offen: Gegenprobe `MELDER`/Prozessneustart, Wächter-Seite API 36 – am Core-M6 mitbeobachten |

### M7-Gesamttest-Befunde (Bericht `GERAETETEST-VIGIL-M7-2026-10-08.md`) – Stand (0.8.1)

| Befund | Stand |
|---|---|
| 1 MITTEL stehender Ausfall „Achtung – Wächter ausgefallen.“ nach `dpm set-device-owner` | **behoben (0.8.1), am Emulator belegt** (Nachtest 0.8.1, API 36 mit Fehlerpfad, API 35 Normalweg). Ursache: `dpm set-device-owner` aktiviert zuerst den Admin (Broadcast `DEVICE_ADMIN_ENABLED` startet den Prozess) und setzt erst danach den Device Owner; scheitert der Versuch (Skript „Versuch 1“), nimmt die Shell den Admin wieder weg. Der erste Prozess lief deshalb **ohne** Device Owner: `isBackupServiceEnabled` warf `SecurityException`, `Selbstgewaehrung` lieferte `false` (`isDeviceOwnerApp` = false), der sofort laufende 6-h-Worker las im Soll-Abgleich „Vigil ist nicht Device Owner“ ⇒ Ausfall „Gerät nicht lesbar“, die Ausfall-Meldung fand kein Benachrichtigungsrecht ⇒ Ausfall „Benachrichtigungen“. Abgelöst wurde nichts, weil Soll-Abgleich nur im 6-h-Takt/Boot und Benachrichtigungen nur beim nächsten erfolgreichen Posten liefen – „Jetzt prüfen“ und der Dienststart liefen nur die 20 Wächter K-B. **Fix a (Ablösung):** `Laufzeit.ausfaelleNachpruefen` (Dienststart, 6 h, „Jetzt prüfen“) läuft Soll-Abgleich und Kette bei offenem Ausfall sofort erneut und prüft für „Benachrichtigungen“, ob Vigil posten darf (`Melder.bereit`) – ein Erfolg beendet den Ausfall (Zeile „wieder in Ordnung“); „Jetzt prüfen“ führt den Soll-Abgleich immer aus. **Fix b (Reihenfolge):** `laufzeit/Einrichtung` – Selbstgewährung, Betrieb, Kiosk, Automatik, Wächter, Auswege, Takte und Export-Erinnerung laufen erst mit Device Owner **und** aktivem Admin, vorher „Einrichtung läuft“ (kein Ausfall) mit Nachfassen nach 3 s … 5 min, bei `onEnabled`, „Jetzt prüfen“ und 6 h; ein Schritt, der ohne Device Owner wirft, „wartet auf Geräteverwaltung“ und wird wiederholt; `Gesundheit` zählt ohne Device Owner keinen Ausfall (WARTET), mit Device Owner bleibt ein Fehler ein Ausfall. Tests `EinrichtungTest`, `AusfallAbloesungTest`, `EinrichtungsregelTest`, `WaechterGesundheitTest` (Eigenschaft „Zustand = letzter Lauf je Wächter“), `GesundheitSpeicherTest` |
| 2 GERING 200 %: Chip „Schne/ll“, „Fingerabdr/uck“ | **behoben:** Kiosk-Strenge-Chips in einer `FlowRow` (umbrechen als Ganzes, Name einzeilig); `Wertzeile` mit Silbentrennung (`Hyphens.Auto`), ab 150 % Schrift Beschriftung über dem Wert. Referenzbilder (200 %) nicht neu aufgenommen |
| 3a Klickbare Knoten tragen Text über ihre Kinder | **Anleitung angepasst:** Compose fasst die Beschriftung des Kinds am klickbaren Knoten zusammen; geprüft wird „klickbarer Knoten **oder sein Kind** hat `text`/`content-desc`“ |
| 3b PIN-Taste heißt „Löschen“ | **Anleitung angepasst:** `content-desc="Löschen"` (im PIN-Dialog eindeutig) |
| 3c Update-Seite zeigt altes Debug-Prüfergebnis | **behoben:** vor der ersten Auswahl auf der Seite kein Prüfergebnis (`UpdateViewModel`, Test `UpdateSeiteLeerTest`) |
| 4 TalkBack ist keine Dritt-App | **Anleitung angepasst:** TalkBack (System-App) ⇒ **keine** WARNUNG des Bedienungshilfen-Wächters (gewollt); WARNUNG nur für Bedienungshilfen von Dritt-Apps |
| 5a V-M7-06 ohne Einführung keine Navigation | **Anleitung angepasst:** für Info/Einstellungen ist die Einführung nötig |
| 5b r8test über die Probe | **Anleitung angepasst:** nach V-M7-01 (Probe installiert) braucht r8test einmal `install -r -d` |
| 5c/5d, 6 | Info; offen bleiben fremdes Zertifikat (Unit-Test), V-M7-04 (Freigabe), TalkBack-Gesten (Core-M6) |

### Testkarte „Provisioning-Erststart“ (Befund 1, je auf API 35 **und** API 36)

APKs aus **einem** `tools/pruefen.sh`-Lauf (ab 0.8.2: Debug 0.8.2 vc 10, Probe 0.8.2-probe vc 11, r8test 0.8.2 vc 10).
**Ohne** DO-Snapshot provisionieren (sonst ist der Erststart nicht belegt); nie zwei Vigil-Emulatoren gleichzeitig.
Frischer Zustand: zweite AVD (`tools/emulator-einrichten.sh --name vigil-api35-frisch`, dann
`VIGIL_AVD=vigil-api35-frisch tools/emulator.sh start-neu`) – `start` behält den Device Owner, `start-neu` löscht die
Datenpartition und verweigert bei `vigil-api35` (Basis-Snapshot) ohne `--ja-loeschen`.
**Hinweise (Nachtest 0.8.1):**
- Bildschirmfotos sind wegen FLAG_SECURE **schwarz** – vorher `adb -s <serial> shell am broadcast -n
  de.ble1st.vigil/.debug.OberflaecheDebugReceiver --es befehl bildschirmschutz --ez an false`, dann Home + App (am
  Ende wieder `--ez an true`); `uiautomator dump` geht auch mit FLAG_SECURE.
- Auf **API 36** (Drei-Tasten-Navigation) sitzt das PIN-Feld samt „Weiter“ rund **63 px höher** als auf API 35 –
  feste Tap-Koordinaten anpassen bzw. aus `uiautomator dump` lesen.
- Der Fehlerpfad „Versuch 1“ (Admin aktiv, Device Owner noch nicht gesetzt, Admin wieder entzogen) trat **nur auf
  API 36** auf; am frischen API-35-AVD gelang `dpm set-device-owner` im ersten Versuch. Belegende Stelle für den
  Fehlerpfad ist API 36; API 35 belegt den Normalweg.

| Schritt | Erwartung |
|---|---|
| Frischer Emulator ohne Device Owner (`tools/emulator.sh start-neu` auf der zweiten AVD; API 36: `VIGIL_AVD=vigil-api36 VIGIL_EMU_PORT=5558 tools/emulator.sh start-neu`), dann `tools/emulator.sh provisionieren <Debug-APK>` | `Success: Device owner set …` (auch nach „Versuch 1“) |
| `logcat -d -s Vigil:I \| grep -E "Einrichtung läuft\|Betriebsstart"` | ggf. „Einrichtung läuft (Dienststart): … – Betriebsstart wartet, kein Ausfall“, danach **„Betriebsstart (…): fertig; Benachrichtigungsrecht: selbst gewährt; …“** (Anlass „Admin aktiv“, „Nachfassen nach … s“ oder „Dienststart“) |
| **direkt** danach App öffnen, Startseite | **kein** „Achtung – Wächter ausgefallen.“, keine Lage-Zeile „Ausfall: …“ (Einführung offen ist richtig) |
| Wächter-Seite, „Jetzt prüfen“ | Log `Gesamtlauf (Jetzt prüfen): 20 Wächter, … 0 Ausfall; Soll-Abgleich in Ordnung` |
| Gegenprobe Ablösung (optional, Debug): `${W} ausfall_test --es id SOLL_ABGLEICH` (bzw. `--es id MELDER`), dann „Jetzt prüfen“ bzw. Prozessneustart (`kill -9` + `am start`) | Ausfall erscheint, nach dem nächsten erfolgreichen Lauf Protokollzeile „Soll-Abgleich: wieder in Ordnung“ (ab 0.8.2 einmal), Startseite ohne „Achtung“ |

### M7-D1-Befunde (Bericht `GERAETETEST-VIGIL-M7-D1-2026-10-08.md`) – Stand

| Befund | Stand |
|---|---|
| 1 MITTEL Probe aus älterem Stand als die Debug-APK | **behoben:** `tools/pruefen.sh` baut Debug, Probe und r8test im selben Lauf; `BuildConfig.COMMIT` mit `-dirty`; Info zeigt es. **Probe und Debug-APK stammen immer aus demselben Lauf.** |
| 2 GERING kein Knopf beim E-99-Kopf | **behoben:** „Auswege prüfen (Wächter)“ (`start_auswege`) |
| 3 GERING Datumsformat „10/8/26 6:33 PM“ | **behoben:** `ui/gemeinsam/Zeitformat` überall (Test `ZeitformatTest`, Systemsprache Englisch) |
| 4 GERING Wächter-Detail Selbstupdate leer | **behoben:** SICHERHEIT-Zeilen mit Wächternamen (Test `M7D1BefundeTest`) |
| 5 Anleitung `am force-stop` wirkungslos | **übernommen:** Karte „Prozessenden“ mit `run-as … kill -11` / `kill -9`; `usb_file_transfer`-Vermerk bestätigt |
| *(Platzhalter Supervisor)* | *weitere Befunde aus dem Bericht nachtragen* |

### E-9: was der Nutzer vor M9 liefern muss

> **Widerspruch, Klärung durch den Nutzer nötig:** Laut `CHANGELOG.md` 0.9.6 und `tools/release-fingerprint.txt` sind
> die Schritte 1–2 bereits erfolgt (Fingerabdruck eingetragen, erster Release-Bau). Diese Liste und der Kopf führen sie
> als offen. Nicht aufgelöst; `~/.vigil-keys` ist auf dieser Maschine nicht vorhanden (13.10.2026).

1. Vigil-Release-Schlüssel erzeugen und offline sichern (`docs/RELEASE-SCHLUESSEL.md` §1), `~/.vigil-keys/keystore.properties`
   anlegen (§3).
2. SHA-256 des Zertifikats als eine Zeile in `tools/release-fingerprint.txt` committen (§2) – erst dann bauen
   `assembleRelease` und `tools/release.sh`.
3. Einmal `tools/release.sh --dry-run` (Nutzer, lokal) ⇒ `release/probelauf/` mit gültiger v3-Signatur, danach
   `tools/release.sh --tag` für 0.9.0/1.0 (M9) und `git push origin v<version>`.
4. ~~Entscheidung **E-103** (Rotation im Selbstupdate, Vorschlag unten unter „Offen“)~~ – entschieden und
   umgesetzt (0.8.3, V-08; „Offen“ #19).
Ohne Schritt 1–2 bleibt Info „kein Release-Fingerabdruck hinterlegt“ und M9 (Release 1.0 signiert vom Nutzer) blockiert.

Am Ende: `font_scale 1.0`, Bedienungshilfen zurückgesetzt, Debug-APK installiert, `tools/emulator.sh reset` (API 35),
API-36-Emulator gestoppt. Bericht `docs/GERAETETEST-VIGIL-M7-2026-10-08.md`.

## Android 17 (targetSdk 37) – Plattform-Checkliste

Abgehakt am 09.10.2026 gegen `developer.android.com/about/versions/17/behavior-changes-17` (V-09, Bericht
Abschnitt 5). Vigil baut mit `compileSdk`/`targetSdk 37`; die Android-17-Verhaltensänderungen betreffen Vigil
so:

| Android-17-Änderung | Stand | Begründung / Folge |
|---|---|---|
| Certificate Transparency default-on | **betrifft Vigil potenziell** | `INTERNET` seit E-111 deklariert (`:geraet`) – ausschließlich für die DPM-Setzzeit-Prüfung von `private_dns_enforced` (`setGlobalPrivateDnsModeSpecifiedHost` macht einen TLS-Handshake auf 853 **im App-Prozess**, ohne das Recht EPERM); Vigil-eigener Code baut keine Verbindung auf (keine HTTP-Clients, die Wächter lesen nur Zustand). Die eine TLS-Verbindung, die CT beträfe, ist die DPM-Prüfung selbst |
| Local-Network-Pflicht (LAN-Zugriff braucht Nutzerfreigabe) | **betrifft Vigil potenziell** | wie oben: `INTERNET` nur für die DPM-DoT-Prüfung (Unicast zu einem externen DoT-Server, kein LAN-Zugriff) |
| HID-Datastream-Gating (USB-HID braucht Freigabe) | **N/A** | Vigil nutzt selbst keine HID-Datastreams; die eigene USB-Härtung (`usb_file_transfer`, USB-Auto-Sperre bei Display aus) bleibt davon unberührt |
| Striktes RemoteViews-Speicherlimit | **N/A** | Kacheln sind `TileService` (Quick Settings), keine RemoteViews; Widgets nutzt Vigil nicht |
| Orientation/Resizability auf sw600dp+ vom System ignoriert | **betrifft Vigil potenziell** | Vigil deklariert weder `screenOrientation` noch `resizeableActivity`; auf sw600dp+ (Tablet/Foldable) wären solche Deklarationen wirkungslos. **Referenzbilder sw600dp** (Katalog, Start, Wächter) unter `ui/src/test/screenshots/` erzeugt ein paralleler Agent in dieser Welle (Roborazzi); danach Resizability einmalig an einem sw600dp-Emulator (Tablet/Foldable-AVD) prüfen |
| Predictive Back default-on (ab targetSdk 36) | **erfüllt** | Nicht deaktiviert (`enableOnBackInvokedCallback` nicht gesetzt); keine Seite ersetzt die Gesten-Navigation – Back wird nur bewusst verschluckt, wo nicht navigiert werden soll (Einführung: Schritte nicht überspringbar; Kiosk: `zurueckSperre`; geöffneter Detail-Dialog) |
| Play-Pflicht „target API 36 ab 31.08.2026“ | **N/A** | Kein Play-Vertrieb (Sideload/Device Owner, Selbstupdate aus Datei) – die Play-Pflicht betrifft Vigil nicht |

## Doze und der 6-h-Takt

Die Wächter laufen über WorkManager-Takte (`KEEP`, keine Bedingungen; M4 Dl. 1): `vigil_6h`
(`SechsStundenLauf`: Soll-Abgleich, Kettenprüfung, Flutschutz abschließen, Termin-Selbstheilung), `vigil_24h`,
`vigil_7d` – geplant beim Prozessstart und im Boot-Abgleich. Dazu beschleunigte Boot-Arbeit (expedited) nach
`BOOT_COMPLETED`/`MY_PACKAGE_REPLACED` und `setAndAllowWhileIdle` nur für den Inaktivitäts-Neustart.

**Erwartete Drift (dokumentiertes Plattformverhalten, V-10):** In Doze werden Periodic Works in Maintenance
Windows verschoben (`developer.android.com/develop/background-work/background-tasks/persistent`) – der
6-h-Takt ist **kein Echtzeit-Takt**, im Doze läuft er später als alle 6 h. Bewusst so; kompensiert durch:

1. **Boot-Abgleich** nach jedem Start: Selbsttest, Soll-Abgleich, Takte planen (beschleunigt, expedited).
2. **Ereignis-Empfänger:** Ein Teil der Wächter läuft ereignisgesteuert statt taktgesteuert (Beobachter:
   Bedienungshilfen, Pakete, ADB, AppOps; `BILDSCHIRM_AUS`/`ENTSPERRT` als eigene Ereignisarten).
3. **„Jetzt prüfen“** (Wächter-Seite, `Dienste.gesamtlauf`): Gesamtlauf aller Wächter und immer Soll-Abgleich
   auf Knopfdruck; bei offenem Ausfall prüfen Prozessstart, 6-h-Takt und „Jetzt prüfen“ sofort erneut
   (Ausfall-Ablösung 0.8.1, Protokollzeile „wieder in Ordnung“).

Optional, noch nicht umgesetzt (V-10): `setExpedited` für den 6-h-Lauf nach einem offenen Wächter-Ausfall –
expedited hat ein Kontingent, deshalb nur bei Ausfall, nicht dauerhaft.

## Offen

1. Sonnet-Test **„Emulatortest M5 (Gesamt)“** (Anleitung oben); M5 Dl. 1–3 getestet, Dl. 3 ohne roten Befund.
2. ~~**E-20** `locksettings`-Freigabe (Nutzer) – sonst bleiben die Sperr-Karten mit Debug-Fakt, echte Belege am Core-M6.~~ **erledigt (10.10.2026):** Freigabe erteilt; `tools/emulator.sh displaysperre` setzt die Test-Sperr-PIN und speichert den Snapshot `vigil-do-gesperrt` (AVD `vigil-api35`). Sperr-Karten laufen echt; Befund `ENTSPERRT` (Anker-Lieferung) **erledigt (0.8.4)** – am Core-M6 echt belegt (siehe Abschnitt „E-20“).
3. USB-Hardware-Sperre (E-78) am Emulator nicht einschaltbar (E-53, meist nicht unterstützt); am Core-M6 prüfen, ob
   `canUsbDataSignalingBeDisabled` dort `true` liefert.
4. Netzweg/WLAN-Sperre am Emulator nur synthetisch (`wifi_state` nie setzen, E-53); echte Aussetzung, Flugmodus und
   SIM-Entnahme am Core-M6 (M9). `BT_AUS` am Emulator meist ohne Adapter.
5. ~~PBKDF2-Iterationen und Keystore-Stufe (E-45, TEE) am Core-M6.~~ E-45 **umgesetzt (0.9.3)**: der
   Protokollschlüssel ist ECDSA (`vigil_protokoll_sig`); **Keystore-Stufe TEE + Attestierung am Core-M6
   live belegt (11.10.2026)** (`GERAETETEST-VIGIL-BUGFIND-2026-10-11.md`: `vigil_protokoll_sig stufe=TEE`,
   `attestierung=ATTESTIERT` nach der Ausweg-Migration); PBKDF2-Iterationen bleiben als Gerätekarte (M9).
6. Kiosk (M6 Dl. 1) gebaut; **Notruf-Weg im Kiosk am Core-M6 vom Nutzer prüfen** (Sperrbildschirm-Notruf und
   Telefon-App aus dem Lock Task, L2C) – am Emulator nie. Signierter Export + `ExportPruefen` seit M6 Dl. 2.
7. ~~FRP-Konten-Einstellung (E-54)~~ – erledigt (M7 Dl. 2); Wirkung am Core-M6 mit echtem Google-Konto prüfen
   (Konto-ID-Weg [Wissen] dort bestätigen).
8. ~~Platzhalter-Route `Update`~~ – erledigt (M7 Dl. 1, keine Platzhalter mehr).
9. Boot-Spur am Core-M6 (Vor-Neustart-Sicherheitsprotokoll, `ACTION_SHUTDOWN` bei `adb reboot`, Lücke).
10. #16 Auto-Revoke für fremde Apps nicht lesbar (Android ohne öffentliche API) – Anzeige „nicht lesbar“ mit Erklärung seit M6 Dl. 3; am Core-M6 bestätigen; Zero-Trust-Freigabeliste überlebt Deinstallation; D2-6/E-75 `dhcp_hostname`.
11. ~~`failed_attempts_guard` ohne Laufzeitwirkung~~ – **erledigt mit E-87** (M6 Dl. 1): die ID bindet den Neustart
    ab der Schwelle, Schalter auf der Seite Automatik.
12. ~~Wochenbericht-Zähler E-77~~ – erledigt (M6 Dl. 3).
13. ~~M5-Gesamttest-Befunde 1, 2, 5~~ – erledigt (M6 Dl. 3).
14. ~~Laufzeitwirkungen ohne schreibbares Protokoll~~ – entschieden mit **E-94** (zweite Ausnahme zu E-29).
15. Netzprotokoll am Emulator: Android liefert Stapel erst nach ~1200 Ereignissen bzw. periodisch – Abruf am Emulator
    evtl. nicht in Testzeit belegbar (Löschung > 7 Tage ist synthetisch belegt); am Core-M6 echt prüfen.
16. ~~L2 zählt Biometrie aus dem System-Fakt~~ – entschieden mit **E-96** (M7 Dl. 1); E-45 umgesetzt (0.9.3),
    Keystore-Stufe TEE + Attestierung des Signaturschlüssels am Core-M6 **live belegt (11.10.2026)**
    (`GERAETETEST-VIGIL-BUGFIND-2026-10-11.md`).
17. **E-9** Release-Schlüssel (Nutzer, Anleitung `docs/RELEASE-SCHLUESSEL.md`): bis dahin bricht `assembleRelease` ab
    und die Signatur-Selbstprüfung zeigt „kein Release-Fingerabdruck hinterlegt“.
    **Widerspruch, Klärung durch den Nutzer nötig:** `CHANGELOG.md` 0.9.6 und `tools/release-fingerprint.txt`
    (Fingerabdruck eingetragen) sagen, E-9 sei erledigt; dieser Eintrag und der Kopf führen es als offen.
    `~/.vigil-keys` ist auf dieser Maschine nicht vorhanden (Stand 13.10.2026) – nicht prüfbar.
18. ~~M7 Dl. 2~~ – umgesetzt (0.8.0); Sonnet-Test „Emulatortest M7 (Gesamt)“ grün mit Befunden
    (`GERAETETEST-VIGIL-M7-2026-10-08.md`), Befunde in 0.8.1 behoben; Nachtest „Provisioning-Erststart“ (API 35 und 36) grün
    (`GERAETETEST-VIGIL-081-2026-10-08.md`), Restbefunde in 0.8.2 behoben – am Core-M6 bei der adb-Provisionierung
    beobachten.
19. ~~**E-103 (Vorschlag, Entscheidung offen):** Das Selbstupdate akzeptiert eine v3-Schlüsselrotation, wenn der
    **installierte** Signer in der Lineage (`SigningInfo.signingCertificateHistory`) der neuen APK steht und der neue
    Signer dem (dann neuen) Release-Fingerabdruck entspricht; sonst bleibt „fremdes Zertifikat“.~~ – **entschieden
    und umgesetzt (0.8.3, V-08):** Das Selbstupdate akzeptiert eine v3-Signatur-Lineage: `kern/update/Updateregeln`
    prüft `Paketstand.zertifikatshistorie` gegen den hinterlegten Release-Fingerabdruck (E-98), unbekannter
    Vorgänger bleibt „fremdes Zertifikat“. Verdrahtet über `:geraet/Installierer` (History aus
    `signingCertificateHistory`) und `Betriebsdienst.releaseFingerabdruck()` (einzige Leser-Stelle von
    `BuildConfig.RELEASE_FINGERPRINT`, Konsist M7). Rotation im Feld: Schlüssel wechseln, `tools/release-fingerprint.txt`
    aktualisieren, dann erst das Update ausrollen.
20. TalkBack am Emulator (google_apis) vermutlich nicht installiert – Barrierefreiheit dort über `uiautomator`; echter
    TalkBack-Durchgang am Core-M6 (M9).
21. **NTP – vorerst auskommentiert (Nutzer, 11.10.2026): wartet auf Android 16 auf dem Core-M6.**
    Verifiziert: **kein NTP-Code im Repo** – `grep -ri ntp` über alle Quellen (kt/kts/md/sh) findet nur
    diesen Eintrag, den KDoc-Hinweis in `AndroidDpmZugriff.kt` (`ZeitSchalter`: „… schaltete NTP komplett
    aus“ – eine Begründung des API-35-Fix, kein Aufruf) und die Datenschutz-Aussage in `PRIVACY.md`
    („kein HTTP, kein NTP“). Es existiert **keine Aufrufstelle** – es wird nichts aufgerufen. Der Core-M6
    läuft mit `ntp_server` leer (Test-Server war revertiert). Der in der auskommentierten Recherche
    enthaltene API-35-Befund (`auto_time` aus = No-Op, Schalter blieb gesperrt) ist mit **0.9.6 behoben**
    (siehe Erledigt). Wiedereinschalten, sobald Android 16 auf dem Core-M6 verfügbar ist – dann
    API-Erstprüfung (bisher keine DPM-NTP-API bis einschließlich API 37).
    <!--
    Auskommentiert am 11.10.2026 (wartet auf Android 16 auf dem Core-M6). Alter Text:

    **NTP (Nutzer-Frage 11.10., Recherche API 37/SDK + Doku + Live am Core-M6 API 35):** Es gibt **keine
    DPM-API für den NTP-Server** (kein `setNtpServer`, javap gegen `android.jar` API 37 bestätigt; auch
    `DevicePolicyManager.setTime` existiert im SDK nicht – Xamarin-Dokument ist ein Artefakt). Was es seit
    **Android 6 (API 23)** gibt: `DevicePolicyManager.setAutoTimeRequired(admin, boolean)` – erzwingt die
    automatische Zeitsynchronisation (NTP) und sperrt die manuelle Zeiteinstellung. **Vigil hat das bereits
    als `auto_time` (EXPERTE, EMPFOHLEN)** – SDK-Weiche: ab API 36 `setAutoTimePolicy`, auf API 35
    `setAutoTimeEnabled`; dazu `auto_time_zone` (V-07). Server-Auswahl nur über das versteckte
    `Settings.Global.NTP_SERVER` (String „ntp_server“; im API-37-SDK nicht mehr als public Konstante) –
    Schreiben braucht `WRITE_SECURE_SETTINGS`, seit **Android 6 (API 23)** als AppOp ohne root per
    `adb shell pm grant <pkg> android.permission.WRITE_SECURE_SETTINGS` vergebbar (bis Deinstallation, nicht
    verwaltet). `android.permission.SET_TIME` (seit API 1) ist signature|privileged – für DO-Apps nicht
    nutzbar. Live am Core-M6: `auto_time` an ⇒ `settings get global auto_time`=1 (NTP erzwungen).
    **Befund (mittel):** Auf API 35 ist `auto_time` **aus** wirkungslos – `setAutoTimeEnabled(admin, true)`
    sperrt den Schalter „Automatische Einstellung“ (Tap wirkungslos, Kontroll-Tap am 24h-Schalter derselben
    Seite funktionierte), und der Abschalt-Pfad ist eine No-Op (`ZeitSchalter.schalten`: `if (!an) return`) ⇒
    `auto_time` bleibt 1, der Schalter bleibt gesperrt, obwohl Vigil `ist=false` meldet (Merker). Fix-Vorschlag
    API 35: beim Abschalten `setAutoTimeRequired(admin, false)` (Sperre aufheben, automatische Zeit bleibt
    an) statt No-Op. Auf API 36+ ist der Pfad korrekt (`AUTO_TIME_NOT_CONTROLLED_BY_POLICY`). Seiteneffekt
    des Tests: Der Core-M6 läuft derzeit mit erzwungener automatischer Zeit (Schalter gesperrt) – entspricht
    dem Soll-Zustand „an“; eine Rücknahme ist ohne Fix nicht möglich.
    -->
22. **~~Organisationsname auf dem Sperrbildschirm~~ – umgesetzt in 0.9.7 (Organisationsname **und** eigener
    Sperrbildschirm-Text, Katalog `organization_name`/`lockscreen_info`, Seite „Anzeige auf dem Sperrbildschirm“;
    Details unter „Erledigt“). Offen bleibt nur die Gerätebeobachtung (Nächste Schritte). Ursprüngliche Recherche
    (Nutzer-Frage 11.10.):** Änderbar über
    `DevicePolicyManager.setOrganizationName(admin, name)` – seit **API 24**, nur Device Owner,
    `getOrganizationName(admin)` liest ihn zurück (javap + `api-versions.xml` API 37 bestätigt). Der Name
    wird auf dem Sperrbildschirm angezeigt; ohne Namen zeigt AOSP den Default „Dieses Gerät gehört deiner
    Organisation“ (am Core-M6 live gesehen; `dumpsys device_policy`: `organizationColor` Default, kein Name
    gesetzt). **Persistenz:** der DPM-Service persistiert den Namen geräteseitig (überlebt Neustarts) –
    Vigil müsste nur den **Soll-Wert** selbst speichern (Muster wie `private_dns` `dnsHost`). Der Satz
    selbst ist system-gerendert – nur der Name ist änderbar, nicht der ganze Text. `cmd device_policy`
    bietet **keinen** Shell-Setter (Kommandoliste geprüft) – Live-Test erst bei Umsetzung. **Umsetzung
    (offen, wartet auf Nutzer-Go):** Katalog-ID `organization_name` (EXPERTE) als wert-Richtlinie:
    `dpm("organization_name", ist={ getOrganizationName(admin)?.toString() == sollWert }, setzen={
    setOrganizationName(admin, sollWert) })` + UI-Feld + Wächter-Abgleich; optional `setOrganizationColor`
    (Letzteres weiterhin nicht umgesetzt).

## Nächste Schritte

- **NTP wieder einschalten, sobald Android 16 auf dem Core-M6 ist** (API-Erstprüfung; Offen 21 ist
  auskommentiert, es gibt keinen NTP-Code und keine Aufrufstelle).
- **Anzeige auf dem Sperrbildschirm am Gerät prüfen** (Emulator und Core-M6, vc 20): `${X} anzeige_setzen --es name
  … --es text …`, Rücklesen mit `anzeige_lesen`, Sperrbildschirm ansehen (Systemsatz, Text), Zurücksetzen,
  Abgleich nach Abweichung (`cmd`-Setter gibt es nicht – Abweichung nur über die App erzeugbar). Bisher nur durch
  Unit-/Robolectric-Tests mit `FakeDpmZugriff` belegt.
- Debug-Befund beobachten: `ruecklesen auto_time` lieferte am Core-M6 **keine Logzeile** (andere IDs
  schon) – siehe `GERAETETEST-VIGIL-AUTOTIME-API35-2026-10-11.md` Befund B2.
- **M7 am Emulator abgeschlossen** (0.8.2; 0.8.3: Bericht-Verbesserungen V-01…V-17; E-20: Snapshot
  `vigil-do-gesperrt`). Nächster Schritt **M9**, wartet auf den Nutzer: **E-9** (Schlüssel, Fingerabdruck –
  Abschnitt „E-9: was der Nutzer vor M9 liefern muss“), **Go für den Core-M6** (adb-Provisionierung).
- Optional (Supervisor): kurzer Emulator-Blick auf 0.8.2 (Protokollzeile „wieder in Ordnung“ einmal, Text unter
  „ADB-Sperre jetzt“ an/aus) auf der zweiten AVD mit `start-neu`.
- M9 vorbereiten: Emulator-Nachweis `transferOwnership` Warden → Vigil. Vorhanden: `<support-transfer-ownership/>`
  in `device_admin.xml`, `VigilAdminEmpfaenger.onTransferOwnershipComplete` reiht `Signal.UEBERTRAGUNG_FERTIG` ein,
  `Auftrag.Uebernahme`/`Herkunft.UEBERNAHME` (E-27: Ist ⇒ Soll, nur einschalten) samt Planung. Fehlt: Verdrahtung
  Signal ⇒ `Auftrag.Uebernahme` + Protokollzeile, Warden-Seite (Übergabeknopf oder Shell-Weg, eigener Auftrag mit
  Nutzerfreigabe), Karte V-M9-01 auf `vigil-api35` (Warden als DO, dann Übergabe, Rücklesen, Neustart).
- Rückfragen an den Nutzer nur für E-9 (**Widerspruch Kopf/Offen 17 ↔ CHANGELOG 0.9.6/`tools/release-fingerprint.txt` klären**).
