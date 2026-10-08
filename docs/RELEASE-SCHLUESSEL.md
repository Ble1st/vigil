# Vigil-Release-Schlüssel (E-9) – Anleitung für den Nutzer

**Stand:** 08.10.2026 (M7 Durchlauf 1). Diese Anleitung beschreibt, was **du** (nicht ein Agent) für das erste
signierte Vigil-Release erzeugst und einträgst. Agenten lesen und erzeugen keinen Schlüssel, öffnen keinen Keystore
und keine `keystore.properties` und tragen keinen Fingerabdruck ein (Plan §7, E-9, E-98).

## Was gebraucht wird

| Was | Wo | Geheim? |
|---|---|---|
| Keystore-Datei (PKCS12, `.p12`) mit **einem** Schlüssel, Alias `vigil` | außerhalb des Repos, z. B. `~/.vigil-keys/vigil-release.p12`, plus Offline-Kopie (USB-Stick/Papier-Backup des Passworts) | **ja** |
| `keystore.properties` (vier Zeilen, siehe unten) | Repo-Wurzel `vigil/keystore.properties` – steht in `.gitignore`, wird nie committet | **ja** |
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

## 3. `keystore.properties` anlegen (für das Release-Skript, M7 Dl. 2)

```properties
storeFile=/home/<du>/.vigil-keys/vigil-release.p12
storePassword=<Passwort>
keyAlias=vigil
keyPassword=<Passwort>
```

Die Signierkonfiguration selbst kommt erst mit dem Release-Skript in M7 Dl. 2 (Signaturschema v3 mit
Rotations-Lineage, `tools/release.sh`, bricht ohne Schlüssel ab). Bis dahin liegt **keine** Signing-Config im Repo.

## 4. Was du dem Supervisor meldest

Nur: „Schlüssel erzeugt, offline gesichert, Fingerabdruck in `tools/release-fingerprint.txt` committet (Commit …)“.
Kein Passwort, keinen Pfad mit Inhalt, keine Datei.

## Hinweise

- Schlüsselrotation (v3-Lineage) ist für später vorgesehen; das Selbstupdate behandelt eine Rotation bewusst als
  **fremdes** Zertifikat (nie über eine Rotation entscheiden) – eine Rotation bräuchte eine eigene Entscheidung.
- Debug-Builds und der spätere Build-Typ `r8test` sind debug-signiert; dort ist der Vergleich nur Anzeige
  („Debug-Build – nicht mit dem Release verglichen“).
