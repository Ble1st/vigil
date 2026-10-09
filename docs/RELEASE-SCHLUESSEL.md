# Vigil-Release-Schlüssel (E-9) – Anleitung für den Nutzer

**Stand:** 09.10.2026 (E-103/V-08: Selbstupdate akzeptiert die Signatur-Lineage; M7 Durchlauf 2: Signierkonfiguration, `tools/release.sh`, Schlüsselwechsel). Diese Anleitung beschreibt, was **du** (nicht ein Agent) für das erste
signierte Vigil-Release erzeugst und einträgst. Agenten lesen und erzeugen keinen Schlüssel, öffnen keinen Keystore
und keine `keystore.properties` und tragen keinen Fingerabdruck ein (Plan §7, E-9, E-98).

## Was gebraucht wird

| Was | Wo | Geheim? |
|---|---|---|
| Keystore-Datei (PKCS12, `.p12`) mit **einem** Schlüssel, Alias `vigil` | außerhalb des Repos, z. B. `~/.vigil-keys/vigil-release.p12`, plus Offline-Kopie (USB-Stick/Papier-Backup des Passworts) | **ja** |
| `keystore.properties` (vier Zeilen, siehe unten) | **außerhalb** des Repos: `~/.vigil-keys/keystore.properties` (anderer Ort: `tools/release.sh --keystore-properties <datei>` bzw. Gradle `-PvigilKeystoreProperties=<datei>`); der Name steht zusätzlich in `.gitignore` | **ja** |
| Rotations-Lineage (nur nach einem Schlüsselwechsel) | `~/.vigil-keys/vigil-lineage` | nein, aber mit den Schlüsseln sichern |
| SHA-256-Fingerabdruck des Zertifikats | `vigil/tools/release-fingerprint.txt` (eine Zeile) – wird committet | nein (öffentlich) |

Eigener Schlüssel für Vigil – **nicht** den Warden-Schlüssel wiederverwenden (E-9).

## 1. Schlüssel erzeugen (einmal, offline)

```sh
mkdir -p ~/.vigil-keys && chmod 700 ~/.vigil-keys
keytool -genkeypair -v \
  -storetype PKCS12 \
  -keystore ~/.vigil-keys/vigil-release.p12 \
  -alias vigil \
  -keyalg RSA -keysize 4096 \
  -validity 10950 \
  -dname "CN=<dein Name>, OU=Vigil, O=Privat, C=DE"
chmod 600 ~/.vigil-keys/vigil-release.p12
```

- `keytool` liegt im JDK (`$JAVA_HOME/bin/keytool`, z. B. `~/.gradle/jdks/jdk-25*/bin/keytool`).
- Passwort: lang, nur bei dir; bei PKCS12 sind Store- und Schlüsselpasswort gleich.
- **Sichern:** die `.p12` offline kopieren. Ohne diese Datei gibt es **kein** Update der installierten Vigil mehr
  (das Selbstupdate verlangt ein identisches Zertifikat; Android ebenso).

## 2. Fingerabdruck ablesen und eintragen (E-98)

```sh
keytool -list -v -keystore ~/.vigil-keys/vigil-release.p12 -alias vigil | grep "SHA256:"
```

Ausgabe z. B. `SHA256: 3A:F1:…:9C` (32 Paare). Diesen Wert **als eine Zeile** in `tools/release-fingerprint.txt`
unter die Kommentarzeilen schreiben (Doppelpunkte erlaubt, Groß-/Kleinschreibung egal) und committen.
Gegenprobe nach dem ersten signierten Build: `apksigner verify --print-certs vigil-<version>.apk` zeigt unter
„certificate SHA-256 digest“ denselben Wert (ohne Doppelpunkte).

Wirkung: `BuildConfig.RELEASE_FINGERPRINT` trägt den Wert; die Signatur-Selbstprüfung (#59) vergleicht beim Start
den eigenen Signatur-Hash damit (Abweichung ⇒ GEFAHR „Fremde Signatur“). Ist die Datei leer, bricht
`./gradlew assembleRelease` ab (`pruefeReleaseFingerabdruck`).

## 3. `keystore.properties` anlegen

Datei `~/.vigil-keys/keystore.properties` (Rechte `600`) mit vier Zeilen:

```properties
storeFile=/home/<du>/.vigil-keys/vigil-release.p12
storePassword=<Passwort>
keyAlias=vigil
keyPassword=<Passwort>
```

`storeFile` absolut oder relativ zur Datei; der Keystore darf **nicht** im Repo liegen (das Skript bricht sonst ab).

## 4. Release bauen (`tools/release.sh`, nur lokal)

```sh
tools/release.sh --dry-run      # Probelauf: baut, signiert, prüft, legt release/probelauf/ an, kein Tag
tools/release.sh --tag          # echtes Release von main mit sauberem Arbeitsbaum; danach git push origin v<version>
```

Ablauf: Vorbedingungen (Branch `main`, sauberer Arbeitsbaum, CHANGELOG-Abschnitt `## <version> …`, Tag frei,
Fingerabdruck in `tools/release-fingerprint.txt`, `keystore.properties` vollständig) → `tools/pruefen.sh`
(E-104 statt CI: Wrapper-Prüfsumme, Pflicht-Build, Update-Probe, `r8test` + `pruefeR8test`) → unter dem Build-Lock
(`flock ~/.warden-build.lock`, `--no-daemon`) `assembleRelease` (unsigniert, `-PvigilReleaseSignatur=skript`) → `apksigner sign` (Schema v3, dazu v2; mit Lineage nur
v3) → `apksigner verify --print-certs -v` + Vergleich des Zertifikat-SHA-256 mit `tools/release-fingerprint.txt`
(Abweichung ⇒ Abbruch) → `tools/apk-pruefen.sh` (apkanalyzer: `debuggable=false`, keine Debug-/Simulator-Klassen in Dex,
Manifest und R8-Mapping) → `release/vigil-<version>-vc<n>.apk`, `release/mapping-vc<n>.txt`, `release/SHA256SUMS`
(`release/` ist gitignored; das Mapping für Stacktraces aufheben) → mit `--tag` `git tag -a v<version>`.

Passwörter gehen per Umgebungsvariable an `apksigner` (nie auf der Kommandozeile); das Skript liest
`keystore.properties` nur zeilenweise. Ohne Fingerabdruck (Exit 4) oder ohne `keystore.properties` (Exit 5) bricht es
vor dem Build ab; `./gradlew assembleRelease` bricht ebenso ab (`pruefeReleaseFingerabdruck`, `pruefeReleaseSignatur`).
Mit vorhandener `keystore.properties` signiert auch Gradle selbst (v2 + v3, ohne v1/v4) – für ein Release immer das
Skript nehmen (Prüfungen, Lineage, Ablage).

## 5. Schlüsselwechsel (Rotation, Signaturschema v3 mit Lineage, E-9)

Nur wenn der Schlüssel ersetzt werden muss (z. B. Verdacht auf Abfluss) **und der alte noch vorhanden ist**:

1. Neuen Schlüssel wie in Abschnitt 1 erzeugen, anderer Dateiname, z. B. `~/.vigil-keys/vigil-release-2.p12`.
2. Lineage erzeugen – der alte Schlüssel bestätigt den neuen:
   ```sh
   apksigner rotate --out ~/.vigil-keys/vigil-lineage \
     --old-signer --ks ~/.vigil-keys/vigil-release.p12 --ks-key-alias vigil \
     --new-signer --ks ~/.vigil-keys/vigil-release-2.p12 --ks-key-alias vigil
   apksigner lineage --in ~/.vigil-keys/vigil-lineage --print-certs   # Signer #1 = alt, #2 = neu
   ```
3. `keystore.properties` auf den **neuen** Schlüssel umstellen, den neuen Fingerabdruck in
   `tools/release-fingerprint.txt` eintragen (Abschnitt 2) und committen.
4. Alten Schlüssel, neuen Schlüssel und `vigil-lineage` offline sichern.

`tools/release.sh` findet `~/.vigil-keys/vigil-lineage` von selbst (`--lineage <datei>` / `--ohne-lineage` zum
Übersteuern) und signiert dann **v3-only** mit `--lineage` (minSdk 35 braucht kein v1/v2; `apksigner` verlangt für
v1/v2 sonst den ältesten Signer). Nachweis im Lauf: `verify --print-certs -v` zeigt den signierenden (neuen) Schlüssel
(`V3.0 Signer: certificate SHA-256 digest` = neuer Fingerabdruck), `apksigner lineage --in <apk> --print-certs` zeigt
beide (Signer #1 alt, #2 neu); das Skript bricht ab, wenn die APK keine Lineage mit ≥ 2 Signern trägt oder deren
neuester Eintrag nicht der signierende Schlüssel ist.

Android installiert ein so signiertes Update über die alte Installation (der alte Schlüssel steht in der Lineage).

**Vigils Selbstupdate** akzeptiert die Rotation (**E-103**/V-08): Die neue APK muss eine v3-**Signatur-Lineage**
tragen (`PackageInfo.signingInfo.signingCertificateHistory`), in der der **installierte** Signer als Vorgänger
steht, und der neue (signierende) Schlüssel muss dem hinterlegten Fingerabdruck in
`tools/release-fingerprint.txt` entsprechen (E-98 – deshalb Schritt 3 vor dem ersten rotierten Build). Ein
**unbekannter Vorgänger** – der installierte Signer fehlt in der History der neuen APK – wird als **Gefahr**
erkannt und das Update **verweigert** („fremdes Zertifikat“). Die Signatur-Selbstprüfung (#59) vergleicht
weiterhin den aktuellen Signer mit `tools/release-fingerprint.txt`.

Erprobt am 08.10.2026 **nur mit zwei Wegwerf-Testschlüsseln** im Scratchpad des Agenten (danach gelöscht; nie in
`~/.vigil-keys/`, nie im Repo): `apksigner rotate` → Release-Probelauf mit `--lineage` → `verify` zeigt den neuen
Signer, `lineage` beide (Zitate in `docs/STAND.md`, M7 Dl. 2).

## 6. Was du dem Supervisor meldest

Nur: „Schlüssel erzeugt, offline gesichert, Fingerabdruck in `tools/release-fingerprint.txt` committet (Commit …)“.
Kein Passwort, keinen Pfad mit Inhalt, keine Datei.

## Hinweise

- Debug-Builds, die Update-Probe und der Build-Typ `r8test` sind debug-signiert; dort ist der Vergleich nur Anzeige
  („Debug-Build – nicht mit dem Release verglichen“). `tools/release.sh` lehnt sie ab (Fingerabdruck weicht ab).
- Agenten testen das Skript nur mit Wegwerf-Schlüsseln im Scratchpad und übergeben deren Fingerabdruck per
  `--fingerprint-file` (nur im Probelauf erlaubt) – nie über `tools/release-fingerprint.txt`.
