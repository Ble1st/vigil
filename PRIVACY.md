# Datenschutzerklärung – Vigil

**Stand:** 10.10.2026 · Version 0.9.0

Vigil ist ein privates Sicherheitsprojekt für ein einzelnes Android-Gerät (Device Owner). Diese
Erklärung beschreibt, welche Daten die App verarbeitet, wo sie liegen und welche Rechte du hast.
Rechtsgrundlage ist die DSGVO; bei rein privater Nutzung greift die Haushaltsausnahme
(Art. 2 Abs. 2 lit. c DSGVO). Stellst du die App anderen Personen zur Verfügung, ist der jeweilige
Betreiber Verantwortlicher im Sinne der DSGVO – diese Erklärung gilt dann für ihn.

## Verantwortlicher

Privates Projekt (`de.ble1st.vigil`). Kontakt über das Repository.

## Welche Daten verarbeitet werden

| Daten | Wozu | Klartext oder minimiert |
|---|---|---|
| Ereignisse (z. B. „neue Bedienungshilfe“, „Konto hinzugefügt“) | Schutz des Geräts, Meldungen, Protokoll | App-Namen; Paketnamen nur im Meldungs-Detail |
| Konten (Wächter #18) | Konten-Änderungen erkennen | nur Typ + Prüfwert (SHA-256, 16 Zeichen) – nie der Kontoname |
| Kennungen: Gerätename, Bluetooth-Name (Wächter #17) | Kennungs-Änderungen erkennen | nur Prüfwert – nie im Klartext |
| USB-Zubehör (Forensik-Schutz #26/#27) | vertrautes Zubehör erkennen | Schlüssel `vendorId:productId` bzw. `Hersteller|Modell` (nie eine Seriennummer); im Protokoll nur Prüfwert |
| Zeitstempel, Wächter-Zustände, Gesundheit | Protokoll, Lagebericht, Wochenbericht | – |

**Nie verarbeitet:** PINs und Wiederherstellungscodes (nur gehashte Werte, PBKDF2-HMAC-SHA256 mit
Keystore-Pepper), Gerätekennungen (keine Seriennummer, keine ANDROID_ID, keine IMEI, keine
MAC-Adresse, keine Werbe-ID), Standortdaten, Inhalte von Apps, Benachrichtigungen, Kontakten oder
Dateien.

## Wo die Daten liegen

- Ausschließlich im **internen Speicher der App** (`MODE_PRIVATE`).
- **Kein Backup:** `allowBackup=false`; `backup_rules.xml` und `data_extraction_rules.xml`
  schließen Cloud-Backup und Geräte-Transfer vollständig aus.
- **Kein Netzverkehr:** Vigil baut keine Verbindung auf (kein HTTP, kein NTP); das Selbstupdate
  liest eine lokale APK-Datei. Benachrichtigungen verlassen das Gerät nicht.
- Das Protokoll ist hash-gekettet und per HMAC signiert (Keystore-Schlüssel); der Export ist
  zusätzlich signiert. Log-Ausgaben werden im Release-Build entfernt (R8).

## Speicherdauer

- Protokoll: selbstkürmend auf 2 000 Zeilen (plus Kürzungsvermerk), spätestens beim Löschen.
- Grundlinien und Einstellungen: bis zur Änderung bzw. Deinstallation.
- Archivierte Ketten (nur nach einem Schlüsselausweg, E-38): bis zum Löschen.

## Deine Rechte (DSGVO)

- **Auskunft und Datenübertragbarkeit (Art. 15, 20):** signierter Export
  (Einstellungen → Export) mit Protokoll, Lagebericht und Signatur.
- **Löschung (Art. 17):** „Protokoll löschen“ auf der Protokoll-Seite löscht Protokoll, Kopf und
  Archiv endgültig; die Deinstallation löscht alle übrigen App-Daten.
- **Berichtigung (Art. 16):** nicht anwendbar – Vigil erhebt keine von dir eingegebenen Daten.
- **Widerruf (Art. 7):** nicht anwendbar – Vigil holt keine Einwilligungen ein.

Rechtsgrundlage der Verarbeitung ist Art. 6 Abs. 1 lit. f DSGVO (berechtigtes Interesse: Schutz
des eigenen Geräts); bei rein privater Nutzung die Haushaltsausnahme (Art. 2 Abs. 2 lit. c DSGVO).

## Übersicht der Verarbeitungstätigkeiten

| Tätigkeit | Daten | Ort | Dauer |
|---|---|---|---|
| Wächter (#1–#43) | Ereignisse, Zustände, Prüfwerte | interner Speicher | bis Löschung/Kürzung |
| Protokoll | verkettete, signierte Zeilen | interner Speicher | 2 000 Zeilen (Kürzung) |
| Export | Kopie von Protokoll + Lagebericht | vom Nutzer gewähltes Ziel | Nutzer bestimmt |
| PIN und Codes | gehashte Werte + Keystore-Pepper | Keystore + interner Speicher | bis Änderung/Deinstallation |
