# Entscheidungen für den Autor – Feature-Runde 2 (16.10.2026)

Gesammelt aus Abschnitt 4 (bei `nutzer.md` auch 5 und 6) der Teilberichte in diesem Verzeichnis. Je Zeile die Frage
und die Empfehlung des Agenten, der die Funktion gebaut hat. Umgesetzt ist jeweils die Empfehlung; eine Ablehnung
heißt also Nacharbeit. Annahmen ohne Entscheidungsbedarf (reine Gerätetests, Merge-Hinweise) stehen nur in den
Teilberichten.

**Entscheidung des Autors am 16.10.2026: alle 23 Punkte so bestätigt, wie sie umgesetzt sind.** Offen bleiben damit nur die
als spätere Arbeit markierten Punkte (7, 16, 17 am Core-M6 prüfen – 16 inzwischen behoben, Gegenprobe am Core-M6; 22/23 als eigener Übersetzungsauftrag).

| Nr | Teil | Frage | Empfehlung des Agenten (so umgesetzt) |
|---|---|---|---|
| 1 | waechter, nutzer | Vier neue Ereignisarten (34 statt 30) trotz KONZEPT §6.5 („keine neue Ereignisart ohne Nutzerentscheidung“) | Nutzerauftrag vom 16.10.2026 als diese Entscheidung werten; bitte bestätigen. |
| 2 | auswerter | **E-14a (Vorschlag, nicht beschlossen):** Auswertung „Netzverkehr“ hält Domains je App bis **30 Tage** – länger als die 7 Tage des Netzprotokolls (E-14) | E-14a aufnehmen: abgeleitete Auswertung ≤ 30 Tage, nur Hostnamen + Zähler, nie Adressen/Ports, nie Export/Backup, gelöscht mit „Protokoll löschen“. Bei Ablehnung `Netzverkehr.AUFBEWAHRUNG_TAGE` auf 7 setzen (eine Konstante). |
| 3 | auswerter | Standard des Schalters „Domains aufzeichnen“ | **an**, solange `network_logging` im Soll ist (das selbst Experte und Standard aus ist); Alternative: Standard aus (`Netzverkehr.aufzeichnen`: `?: false`). |
| 4 | auswerter | Entsperr-Chronik bei „Protokoll löschen“ mitlöschen? (DSGVO Art. 17) | Derzeit **nicht** gelöscht, konsistent mit dem gesicherten Sicherheitsprotokoll (`sicherheitsprotokoll.json`), aus dem sie stammt; Autor soll entscheiden, ob beide gemeinsam in die Löschung aufgenommen werden. |
| 5 | auswerter | Netzverkehr im Wochenbericht | weggelassen – `Wochenbericht.kt` hat kein Muster für externe Zähler; ein neues Feld berührte Berichtsform, Speicher und UI (eigener Auftrag). |
| 6 | waechter | Fremde Installer-Herkunft nur HINWEIS statt WARNUNG | HINWEIS, weil die App-Prüfung den Sideload schon als WARNUNG (`APP_AUFFAELLIG`, SIDELOAD) meldet; nur der Installer-**Wechsel** ist WARNUNG. |
| 7 | waechter | F-Droid Privileged Extension (`org.fdroid.fdroid.privileged`) in die Positivliste? | Nicht aufgenommen; nachtragen, falls am Core-M6 beobachtet wird, dass sie als installierendes Paket eingetragen ist. |
| 8 | waechter | Tracker-Scan für System-Apps | Parameter `mitSystemApps` vorhanden, Standard aus, **keine** UI-Einstellung – offen, ob eine gewünscht ist. |
| 9 | automatik | Kamera bei Sperre ohne Anruf-Bezug | Bewusst: die Kamera wird auch während eines Anrufs abgeschaltet (keine Videoanrufe bei gesperrtem Gerät, keine Kamera-Schnelltaste); im Hinweistext genannt. |
| 10 | automatik | Puffer-Abfluss nur im Boot-Abgleich | So gelassen; Folge: ein bei unlesbarem Sperrzustand (fail-closed) gepufferter Rückruf fließt erst beim nächsten Boot-Abgleich ab (Neustart oder App-Update). |
| 11 | proapp | Inkognito im Profil „Browser härten“ | **Inkognito bleibt** (`IncognitoModeAvailability` nicht gesetzt): Datenschutzwerkzeug des Besitzers, Vigil führt keinen Verlaufsnachweis. |
| 12 | proapp | DNS im Browser-Profil | fest `DnsOverHttpsMode=automatic` ohne `DnsOverHttpsTemplates` (sonst Bruch der Namensauflösung; mit striktem privaten DNS löst der Browser über den System-Resolver auf). |
| 13 | proapp | `WebRtcIpHandling` | nicht gesetzt (bricht Browser-Anrufe; ein Android-VPN leitet ohnehin allen Verkehr). |
| 14 | proapp | Ablehnung durch Android: Mobilfunkdaten ⇒ ABWEICHUNG, Pausieren ⇒ weiter FEHLER | So umgesetzt; der Zusatzauftrag sprach von „wie bisher ABWEICHUNG“, tatsächlich war und ist das Pausieren FEHLER mit Teilabbruch – bitte bestätigen. |
| 15 | proapp | Rechte verweigern bei System-Apps | Nicht angeboten (Android lehnt system-feste/rollengebundene Rechte ab, ein verweigertes Recht einer Systemkomponente stört still, der Abgleich würde endlos nachsetzen); Zurückgeben bleibt möglich. |
| 16 | proapp | Mobilfunkdaten-Eintrag nach Deinstallation/Neuinstallation | **Behoben (16.10.2026, Emulatortest Runde 2 B-1): Soll bleibt, Liste wird bei Neuinstallation neu geschrieben.** Android behält den Namen in der DPM-Liste, sperrt aber nur die alte UID. Vigil lässt `mobildatenGesperrt` bei Deinstallation stehen (verschärfend) und schreibt bei `PACKAGE_ADDED`/`PACKAGE_REPLACED` die Liste über den Änderungspfad ohne und mit dem Paket neu (`Auftrag.Mobildaten.erneuern`), damit die neue UID erfasst wird. Aufheben bleibt Lockerung mit PIN. Am Core-M6 mit `dumpsys netpolicy` gegenprüfen. |
| 17 | nutzer | `LEAVE_ALL_SYSTEM_APPS_ENABLED` beim Leihnutzer | Fehlt (Flags laut Auftrag); ohne das Flag fehlen im Leihnutzer evtl. Kamera, Browser, Telefon (Werkstatt!). Am Core-M6 prüfen, ggf. Flag ergänzen. |
| 18 | nutzer | Rückweg aus dem Leihnutzer | Ohne „Mehrere Nutzer“ (`user_switcher_enabled`) nur per Neustart; optional „Abmelden“-Knopf über `setLogoutEnabled`/Affiliation (`setAffiliationIds`) – nicht umgesetzt. |
| 19 | nutzer | Kurzes Fenster ohne Grundschutz beim ersten Start im Leihnutzer | Hingenommen; Alternative wäre, die Restriktionen vom Device Owner aus vorzubelegen – nicht umgesetzt. |
| 20 | nutzer | Umfang des Grundschutzes im Leihnutzer | Nur `no_install_unknown_sources`, `no_debugging_features`, `no_config_credentials`; bewusst ohne `no_usb_file_transfer` (gilt geräteweit über das Haupt-Soll), `no_modify_accounts`, `no_install_apps` (Nutzbarkeit). |
| 21 | nutzer | Eigener Leihnutzer nach einem Prozessneustart | Nur im Prozess gemerkt; danach gilt er als „fremd“ (fail-closed, kein Anlegen); er ist ohnehin spätestens nach dem Neustart weg. |
| 22 | nutzer | Offene Übersetzungsstellen (B-3-Rest) | Eigener Auftrag: `Betriebsbild.signatur`, `erweiterterSchutz.text`, `Auswegbefund.gruende`/`maengel`, Exportprüfungs-Gründe, `buildTyp` r8test, Nachweisfluss „zu viele Rückfragen“, `Updatebild`/Updateregel-/Integritätstexte, Prozessenden, `Gesundheitseintrag.ausfall` (~73 Stellen), AUTO_REVOKE-Zeile, Meldetext `text`/`wasTun`, Verweigert-Gründe der Pfade, `Kettenbefund.grund`, `Richtlinientexte.api`, `Sicherheitstag.titel`. |
| 23 | nutzer | Wochenbericht und Benachrichtigungs-Privatinhalte in englischer Oberfläche | Bleiben deutsch (persistierte Kern-Strings); Teil des Auftrags aus Nr. 22. |
