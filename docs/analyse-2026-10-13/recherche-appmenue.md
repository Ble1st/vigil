# Recherche: dynamisches Pro-App-Menue (Vigil, Device Owner)

Stand: 2026-10-13. Methodik: Signaturen, Javadoc und `since`-Level wurden **lokal** aus
`~/Android/Sdk/sources/android-37.0/android/app/admin/DevicePolicyManager.java` und
`~/Android/Sdk/platforms/android-36/data/api-versions.xml` belegt (hoechste Verlaesslichkeit, im Folgenden "L").
Web-Quellen (W) wurden per Suche/Fetch-Zusammenfassung gelesen; die Zusammenfassungen des Fetch-Tools waren
mehrfach fehlerhaft (erfundene Methoden wie `setPackagePolicy`/`setAutoRevoke`, falsche AMAPI-Enums) und
wurden gegen Quellcode bzw. zweite Quelle korrigiert. Wo nur eine W-Quelle: "(unsicher)".

Projektkontext: minSdk 35, compileSdk/targetSdk 37 (`gradle/libs.versions.toml`). Damit sind alle unten
genannten APIs ohne Versionsweiche nutzbar. Vorhandene Ports: `Paketgeraet` (pausieren, rechte),
`DpmZugriff` (Restriktionen usw.), `Appablage`/`Appstand` (Soll-Zustand persistiert).

---------------------------------------------------------------------------------------------------

## 1. Pro-App-APIs im DevicePolicyManager (Aufrufer = Device Owner)

Legende Rueckleseguete: **Voll** = Getter liefert exakt den gesetzten Wert fuer die App; **Teil** = Getter
liefert Liste/aggregierten Wert oder aufgeloesten Wert; **Keine** = kein Getter, nur Seiteneffekt.
"nicht-Enterprise-DO" = per `dpm set-device-owner`/ADB gesetzt, kein Play/AMAPI, kein Zero-Touch.

| # | Richtlinie (pro App) | Methode | min. API (L) | Rueckleser | Semantik / Einschraenkung |
|---|---|---|---|---|---|
| 1 | Verbergen (hidden) | `setApplicationHidden(admin, pkg, bool)` | 21 | `isApplicationHidden` (Voll; ab 34 "resolved" ueber alle Admins) | Rueckgabe boolean = Erfolg. App verschwindet aus Launcher/Listen, Daten bleiben, verhaelt sich "deinstalliert". Auf System-Apps der Personal-Seite nur via Parent-Instanz (nicht DO-relevant). |
| 2 | Aussetzen (suspended) | `setPackagesSuspended(admin, String[], bool)` | 24 | `isPackageSuspended` (Voll, wirft `NameNotFoundException`) | Rueckgabe = **Array der Pakete, bei denen es NICHT geklappt hat**. Nicht aussetzbar: Device-Admins, aktiver Launcher, Package-Installer/Uninstaller/Verifier, Standard-Dialer, Permission-Controller. App sichtbar, ausgegraut, keine Aktivitaeten/Benachrichtigungen. Batchfaehig. |
| 3 | Deinstallation sperren | `setUninstallBlocked(admin, pkg, bool)` | 21 | `isUninstallBlocked` (Voll, ab 34 resolved; ab 11 nur sichtbare Pakete) | Void; ab 34 Ergebnis asynchron via `PolicyUpdateReceiver.onPolicySetResult` (nur relevant bei Coexistence mehrerer Admins). |
| 4 | Nutzerkontrolle sperren (Force-Stop/Daten loeschen) | `setUserControlDisabledPackages(admin, List<String>)` | 30 | `getUserControlDisabledPackages` (Teil: Gesamtliste, ab 34 resolved) | **Liste ersetzt Liste** (Read-Modify-Write noetig). Nimmt Apps zusaetzlich aus App-Standby-Buckets aus. Bei DO fuer alle Nutzer. Perm-Variante: `MANAGE_DEVICE_POLICY_APPS_CONTROL`. |
| 5 | Einzelne Laufzeitberechtigung | `setPermissionGrantState(admin, pkg, perm, GRANTED/DENIED/DEFAULT)` | 23 | `getPermissionGrantState` (Voll fuer die Richtlinie; DEFAULT = "Admin hat nichts gesetzt", sagt NICHT ob aktuell gewaehrt; echten Zustand via `PackageManager.checkPermission`) | Rueckgabe boolean, Zeitlimit 20 s (blockierend, nie auf Hauptfaden). **Sensoren-Sonderfall** (S+): LOCATION (fine/coarse/background), CAMERA, RECORD_AUDIO(+BACKGROUND), ACTIVITY_RECOGNITION, BODY_SENSORS, ab Android 16 (Baklava) auch Health-Connect-Berechtigungen: DO darf standardmaessig granten, **ausser** Provisioning mit `EXTRA_PROVISIONING_SENSORS_PERMISSION_GRANT_OPT_OUT` -> dann nur DENIED; Grant wirft ab targetSdk 35 `SecurityException` (nicht mehr stilles Scheitern). Android 17: `ACCESS_LOCAL_NETWORK` ist pro App voraussetzbar (W, unsicher). |
| 6 | Standard-Berechtigungsverhalten | `setPermissionPolicy(admin, PROMPT/AUTO_GRANT/AUTO_DENY)` | 23 | `getPermissionPolicy` (Voll) | **Global**, nicht pro App; wirkt wie "Standard" fuer Dreizustand (Vererbung!). Pro-App-Override = Eintrag 5. Gilt nur fuer targetSdk >= 23 Apps und ebenfalls mit Sensor-Ausnahme. |
| 7 | Verwaltete Konfiguration (App-Restrictions) | `setApplicationRestrictions(admin, pkg, Bundle)` | 21 | `getApplicationRestrictions(admin, pkg)` (Voll) | Nur sinnvoll fuer Apps mit `restrictions.xml`. Bundle-Schema kommt aus `RestrictionsManager.getManifestRestrictions(pkg)` -> **dynamisch erzeugbare Formulare**. Ab 34 mehrere Admins; ab 35 auch Role-Holder (W). Disk-I/O, nicht Hauptfaden. |
| 8 | Lock-Task (Kiosk) erlauben | `setLockTaskPackages(admin, String[])` | 21 | `getLockTaskPackages`, `isLockTaskPermitted(pkg)` (Voll) | Liste ersetzt Liste; ab 34 gemeinsam mit `setLockTaskFeatures` als eine Richtlinie (Fehler bei einem = Fehler bei beiden). Entfernen beendet laufende Lock-Tasks. |
| 9 | Messdaten/Mobilfunk-Daten sperren | `setMeteredDataDisabledPackages(admin, List)` | 28 | `getMeteredDataDisabledPackages` (Teil: Liste) | Rueckgabe = Liste der **nicht** gesetzten. Wirkt nur auf als "metered" eingestufte Netze (Mobilfunk, ggf. als gebuehrenpflichtig markiertes WLAN). **Kein** vollstaendiger Netz-Aus. |
| 10 | Immer-an-VPN + Lockdown-Ausnahme | `setAlwaysOnVpnPackage(admin, vpnPkg, lockdown, Set allowlist)` | 24 / Allowlist 29 | `getAlwaysOnVpnPackage`, `isAlwaysOnVpnLockdownEnabled`, `getAlwaysOnVpnLockdownWhitelist` (Voll) | Allowlist = Apps, die bei getrennter VPN **direkt** ins Netz duerfen (System-Apps immer). Wird **nicht** bei Installation/Deinstallation aktualisiert -> Vigil muss pflegen. Loescht nur eigene Konfiguration (ab 31). Vorsicht: Lockdown kann gesamtes Netz kappen. |
| 11 | Keep-Uninstalled | `setKeepUninstalledPackages(admin, List)` | 28 | `getKeepUninstalledPackages` | Nur DO. Kein Vorab-Cache. Fuer Pro-App-Menue niedrige Prioritaet. |
| 12 | Anmeldedaten-Anbieter | `setCredentialManagerPolicy(PackagePolicy)` | 34 | `getCredentialManagerPolicy` (Voll, Objekt) | `PackagePolicy` = Typ (BLOCKLIST / ALLOWLIST / ALLOWLIST_AND_SYSTEM) + Paketmenge. Eignet sich als Muster fuer "Erlauben/Verbieten pro App" mit eigenem Typ. |
| 13 | Bedienungshilfen / Tastaturen | `setPermittedAccessibilityServices(admin, List)` / `setPermittedInputMethods` | 21 | `get...` (Voll: Liste; `null` = alle, `[]` = nur System) | Rueckgabe boolean: **false** wenn ein aktuell aktiver Nicht-System-Dienst fehlt. Pro-App = Aufnahme in Allowlist; Standardzustand `null` ist "alle". Allowlist-Semantik: einzelne Verbote erzeugen implizit Allowlist aus **installierten** Apps (neu installierte Dienste sind dann gesperrt). |
| 14 | Standard-Dialer / -SMS | `setDefaultDialerApplication(pkg)` / `setDefaultSmsApplication(admin, pkg)` | 34 / 29 | **Kein** Getter in DPM (RoleManager/`Telecom` lesen) | Nur "setzen", kein "Standard zurueck". Paket muss Dialer-/SMS-Komponenten haben, sonst `IllegalArgumentException`. Fuer Tri-State ungeeignet (Radiobutton-Semantik). |
| 15 | Cross-Profile Pakete | `setCrossProfilePackages(admin, Set)` | 30 | `getCrossProfilePackages` | **Profile-Owner-API**, fuer reinen DO ohne Arbeitsprofil nicht nutzbar. |
| 16 | App-Ausnahmen (Suspension, Hibernation, Power, BG-Start, dismissible notifications) | `setApplicationExemptions(pkg, Set<Int>)` | 31 laut W, nicht geprueft (hidden) | `getApplicationExemptions` | `@SystemApi @hide`, braucht `MANAGE_DEVICE_POLICY_APP_EXEMPTIONS`: **fuer Vigil nicht nutzbar** (nur Role-Holder wie DPC-Support). |
| 17 | App-Daten loeschen | `clearApplicationUserData(admin, pkg, executor, cb)` | 28 | Callback `succeeded` | Aktion, keine Richtlinie. Scheitert bei Device-Admin-Apps/geschuetzten System-Paketen. |
| 18 | Systemapp (de)aktivieren | `enableSystemApp(admin, pkg)` / `installExistingPackage` | 21 / 28 | `PackageManager` | Gegenstueck zu "Verbergen" fuer vorinstallierte Apps. |
| 19 | Delegierte Scopes | `setDelegatedScopes(admin, pkg, scopes)` | 26 | `getDelegatedScopes` | Eine App als Verwalter fuer Teilbereiche (PACKAGE_ACCESS, PERMISSION_GRANT, BLOCK_UNINSTALL, APP_RESTRICTIONS, ...). Fuer Vigil-eigene Pro-App-Logik irrelevant, aber fuer "Fremd-MDM-Delegation" denkbar. |

### 1.1 Nicht vorhanden (haeufige Irrtuemer, in L geprueft)

| Behauptung | Befund |
|---|---|
| `setPackagePolicy`, `setAutoRevoke`, `setApplicationPolicy`, `setPackageNetworkAccess` im DPM | Existieren **nicht** (grep in android-37.0). Frueher Fetch-Output war halluziniert. |
| Pro-App "Internet sperren" | Kein DPM-API. Optionen: (a) `setMeteredDataDisabledPackages` (nur metered), (b) Always-on-VPN mit Lockdown **ohne** Allowlist-Eintrag + VPN, das Verkehr verwirft (Vigil-eigener `VpnService`, NetGuard-Muster; belegt GrapheneOS-aehnliche "Network"-Semantik nur annaehernd), (c) Firewall-Chain via Shell (`cmd connectivity`, nur Shell-UID/Shizuku, kein DO). |
| Auto-Revoke/Hibernation steuern | Nur via `setApplicationExemptions` (hidden) oder AMAPI. Im DPM fuer DO nicht oeffentlich. `PERMISSION_GRANT_STATE_GRANTED` verhindert aber Auto-Revoke der Berechtigung (W, unsicher). |
| AppOps setzen als DO | `AppOpsManager.setMode` braucht `MANAGE_APP_OPS_MODES` (Signatur/Privileged). Nur indirekt: bei targetSdk < M setzt `setPermissionGrantState(DENIED)` App-Op `MODE_IGNORED`. |
| Rollen (Browser, Assistent, Launcher ...) | `RoleManager.addRoleHolderAsUser` privilegiert. Nur Dialer (ab 34) und SMS per DPM; global verhindern via `DISALLOW_CONFIG_DEFAULT_APPS` (API 35, **Nutzerbeschraenkung**, nicht pro App). |
| App-Funktionen/Agenten pro App | `setAppFunctionsPolicy(int)` (Android 16/17) ist global, nicht pro App. `setNearbyAppStreamingPolicy`, `setUsbDataSignalingEnabled` ebenfalls global (L + W). |

### 1.2 Neuerungen Android 14-17 mit Pro-App-Bezug (W: developer.android.com/work/versions/android-NN)

| Version | Neu | Pro-App-Bezug |
|---|---|---|
| 14 (34) | `PackagePolicy` (Allow/Block-Listen), `setCredentialManagerPolicy`, `setManagedProfileContactsAccessPolicy`, `setManagedProfileCallerIdAccessPolicy`, `setDefaultDialerApplication`; Coexistence: resolved Getter | Paket-Listen-Typ als wiederverwendbares Modell |
| 15 (35) | `DISALLOW_CONFIG_DEFAULT_APPS`, `DISALLOW_ADD_PRIVATE_PROFILE`, Security-Log-Tag Backup | global, ergaenzend |
| 16 (36) | Health-Connect-Berechtigungen in Sensoren-Restriktion, `setAutoTimePolicy`, `setAppFunctionsPolicy`, NFC-Enable/Disable | Sensoren-Liste um Health erweitert |
| 17 (37) | `ACCESS_LOCAL_NETWORK` vorab granten, `ACCESS_HID`, Localhost-/Local-Network-Schutz, `setUsbDataSignalingEnabled` blockiert HID | neue Berechtigungen im Pro-App-Menue anzeigen (nur wenn App sie deklariert) |

---------------------------------------------------------------------------------------------------

## 2. Wie andere Werkzeuge ein Pro-App-Menue modellieren

| Werkzeug | Modell | Uebertragbar auf Vigil |
|---|---|---|
| **AMAPI `ApplicationPolicy`** (W: developers.google.com/android/management/reference/rest/v1/enterprises.policies) | Eine App = ein Objekt mit Feldern: `installType` (u. a. REQUIRED/OPTIONAL/BLOCKED/KIOSK), `disabled`, `lockTaskAllowed` (veraltet), `defaultPermissionPolicy`, `permissionGrants[]`, `managedConfiguration`, `userControlSettings` (Force-Stop/Daten loeschen, Android 11+), `alwaysOnVpnLockdownExemption` (VPN_LOCKDOWN_ENFORCED / VPN_LOCKDOWN_EXEMPTION), `credentialProviderPolicy`, `connectedWorkAndPersonalApp`, `autoUpdateMode`, `minimumVersionCode`, `workProfileWidgets`, `delegatedScopes`, `roles`. Keine Felder fuer Netz-Aus (Fetch-Behauptung `networkAccess` falsch). | **Beste Blaupause**: ein deklaratives Objekt pro Paket, jedes Feld mit "UNSPECIFIED" = Standard. Felder sind unabhaengig, nie "ein Schalter fuer alles". Pro-App-Wert **ueberschreibt** Policy-Default (`defaultPermissionPolicy` pro App ueberschreibt globalen). |
| **Intune (Android Enterprise)** | Pro App: Zuweisung (required/available/uninstall), App-Konfigurationsrichtlinie (Schema aus Manifest/Managed-Play), Berechtigungs-Override ("Berechtigungen"-Abschnitt in Konfigurationsrichtlinie), Per-App-VPN; Zuordnung Include/Exclude-Gruppen. | Trennung "Zuweisung" vs. "Konfiguration" vs. "Berechtigungen" als **Tabs**. (W, unsicher in Details) |
| **Knox Manage** | Pro App: Whitelist/Blacklist, Berechtigungen, Mobilfunkdaten blockieren, Laufverbot, Zeitplan/Ereignisse. | "Datennutzung pro App" und "Laufverbot" als eigene Schalter bestaetigen Bedarf (W: Samsung Knox Manage Feature List, unsicher) |
| **TestDPC (Google)** (W: github.com/googlesamples/android-testdpc) | Referenz-DPC: "Manage apps" -> App waehlen -> Dialog mit Eintraegen: Hide/Unhide, Suspend, Block uninstall, Clear app data, Enable/Disable, Permissions (pro Berechtigung Grant/Deny/Default Dreizustand), Restrictions (Manifest-getriebene Formulare), Lock-Task-Toggle, Cross-profile. Ist praktisch das Referenzmuster fuer Pro-App-Menue; Fetch ergab keine Detailseite, **Detailstruktur aus Gedaechtnis (unsicher)** - Quelltext (`PolicyManagementFragment`, `AppRestrictionsManagingPackageFragment`, `ManageAppFragment`) ist die Primaerquelle. |
| **Headwind MDM** | Pro App in Konfiguration: Haken "Icon anzeigen", Versionsbindung, "Entfernen" (App-Liste mit Aktion Install/Remove/Delete), Kiosk-Zuordnung. Kein feingranulares Rechte-Menue. | Zeigt Minimal-Modell: Sichtbarkeit + Installationsaktion (W: h-mdm.com, unsicher). |
| **Shelter** (W: github.com/PeterCxy/Shelter) | Pro App: Klonen, Einfrieren (Freeze = `setApplicationHidden`/`setPackagesSuspended` im Profil), Auto-Freeze, Batch-Freeze, "Alle auto-gefrorenen einfrieren", Cross-Profile-Dateien. | **Einfrieren** als zusammengefasste Aktion: Schalter + Batch + "Auto" nach Nutzung. |
| **Hail** (W: github.com/aistra0528/Hail) | Pro App ein Modus aus: *Deaktivieren* (`setApplicationEnabledSetting`, Launcher weg), *Verbergen* (`setApplicationHidden`), *Aussetzen* (`setPackagesSuspended`, grau). Modus global gewaehlt, Apps per Markierung "einfrieren" + Gruppen/Tags + Auto-Freeze. | Genau die drei DPM-Hebel (1, 2 aus Tabelle 1) als **Wahl der Intensitaet**: ausschliessend sinnvoll, nicht kumulativ. |
| **Insular/Island** (W: gitlab.com/secure-system/Insular) | Isolieren, Klonen, Einfrieren, Verbergen, Archivieren, VPN nur auf einer Seite, USB sperren. | Zeigt, dass "sichtbar/nutzbar" und "Netz" getrennt behandelt werden. |
| **App Ops / Shizuku (Rikka)** (W: apkmirror.com/apk/xingchen-rikka/app-ops-permission-manager) | Liste aller Apps; je App alle AppOps als Liste mit Dreizustand **allow / ignore / deny** (+ foreground/default), Suche/Filter nach Op, "nur ungewoehnliche" Filter. | **UI-Vorbild**: lange Liste dynamisch aus `AppOpsManager`; Default-Zustand sichtbar markiert ("Standard (erlaubt)"). Benoetigt Shizuku/Shell, daher nicht direkt fuer DO. |
| **GrapheneOS** (W: grapheneos.org/features) | Pro App: *Network*-Berechtigung (blockiert direkten und indirekten Netzzugriff), *Sensors*-Berechtigung (alle nicht abgedeckten Sensoren), *Storage Scopes* (App glaubt Vollzugriff, sieht nur freigegebene Dateien), *Contact Scopes* (nur gewaehlte Kontakte/Gruppen), Exploit-Protection-Kompatibilitaet (drei Schalter: dynamisches Codeladen aus Speicher/Speicher, WebView-JIT), pro Nutzerprofil getrennt. Laufzeit-Berechtigungs-UI mit Dreizustand (Erlauben/Nur bei Nutzung/Nie fragen). | Zeigt "virtuelle" Berechtigungen, die in Stock-DPM **nicht** abbildbar sind. Fuer Vigil nur als Ausblick/Anzeige "von GrapheneOS-System bereitgestellt, nicht durch Vigil setzbar". |

### 2.1 Gemeinsames Muster

1. Eine **Registry von Richtlinien-Deskriptoren** (nicht hartkodierte Schalter); App-Detail rendert alle Deskriptoren, die auf *dieses* Paket anwendbar sind.
2. Anwendbarkeit wird zur Laufzeit aus Paket-Metadaten abgeleitet (siehe 3).
3. Jede Richtlinie hat eigenen Zustand (unabhaengig), eigene Rueckmeldung (Erfolg/Fehlschlag) und eigene Erklaerung.

---------------------------------------------------------------------------------------------------

## 3. Dynamische Anwendbarkeit (je Paket ermitteln)

| Richtlinie | Bedingung / Quelle | Hinweis |
|---|---|---|
| Verbergen, Aussetzen, Deinstallation sperren, Nutzerkontrolle | immer; Aussetzen nicht bei Sperrliste (Dialer, Launcher, Installer ..., Eigenpaket) | Fehlschlag-Array von `setPackagesSuspended` als Beleg |
| Berechtigungen | `PackageInfo.requestedPermissions` (+ `requestedPermissionsFlags`) gefiltert auf `PermissionInfo.protectionLevel == dangerous` und `getPermissionInfo` | targetSdk < 23: Verhalten anders (nur AppOp). Sensor-Berechtigungen kennzeichnen ("nur Verbieten", falls Opt-out oder Policy). |
| App-Konfiguration | `RestrictionsManager.getManifestRestrictions(pkg)` nicht leer | Schema liefert Typ/Titel/Default je Schluessel -> Formular generisch erzeugen |
| Lock-Task | immer (nur wenn App Aktivitaet mit Launcher-Intent hat sinnvoll) | |
| Immer-an-VPN | App hat `BIND_VPN_SERVICE`-Service und `SERVICE_META_DATA_SUPPORTS_ALWAYS_ON != false`, Ziel-API >= 24 | Fuer **VPN-App-Auswahl**; "Lockdown-Ausnahme" gilt fuer alle anderen Apps |
| Metered-Daten sperren | App hat `INTERNET`-Berechtigung | |
| Bedienungshilfen / Tastatur | Paket hat `AccessibilityService` bzw. `InputMethod`-Dienst (`PackageManager.queryIntentServices`) | |
| Anmeldedaten-Anbieter | Paket hat Credential-Provider-Dienst (`android.credentials.CredentialProviderService`) | |
| Systemapp aktivieren | `ApplicationInfo.FLAG_SYSTEM` | |

Rueckleseregel: Beim Oeffnen der App-Detailansicht jede Richtlinie **einzeln** lesen (Tabelle 1); Fehler eines
Getters (SecurityException, NameNotFoundException) nur diese Zeile als "unbekannt" markieren.

---------------------------------------------------------------------------------------------------

## 4. UI-Muster

### 4.1 Dreizustand

| Zustand | Bedeutung | Technische Abbildung |
|---|---|---|
| **Standard** (Vererbung) | Vigil setzt nichts pro App; es gilt die globale Richtlinie bzw. Systemverhalten | Eintrag aus Liste entfernen / `GRANT_STATE_DEFAULT` / `null` |
| **Erlauben** | explizit zugelassen (auch gegen globales Verbot) | Allowlist-Eintrag, `GRANTED`, `setApplicationHidden(false)` ... |
| **Verbieten** | explizit untersagt | Blocklist-Eintrag, `DENIED`, hidden=true ... |

Wichtig: Nicht jede Richtlinie hat alle drei Zustaende. Tabelle:

| Richtlinie | Standard | Erlauben | Verbieten | Bemerkung |
|---|---|---|---|---|
| Berechtigung (pro perm) | DEFAULT | GRANTED (Sensoren evtl. gesperrt) | DENIED | echtes Dreizustand |
| Verbergen | nicht gesetzt = sichtbar | sichtbar | hidden | **Zweizustand** (Standard == Erlauben); Vigil muss "gesetzt von Vigil" selbst merken |
| Aussetzen | nicht gesetzt | -- | suspended | wie oben |
| Deinstallation | nicht gesetzt | -- | blockiert | |
| Nutzerkontrolle | nicht gesetzt | -- | gesperrt | |
| Metered-Daten | nicht gesetzt | erlaubt | gesperrt | |
| Lock-Task | nicht gesetzt | erlaubt | -- | |
| Bedienungshilfen/Tastatur | `null` (alle) | in Allowlist | nicht in Allowlist (bei aktiver Liste) | **Achtung**: Wechsel `null` -> Liste kippt Standard fuer **alle anderen** Apps. UI muss Auswirkung klar benennen ("Allowlist aktivieren"). |
| VPN-Lockdown | nicht gesetzt | Ausnahme (darf direkt) | erzwungen (Standard bei Lockdown) | nur wenn Lockdown global aktiv |

Empfehlung: UI-Komponente `SegmentedButton` (Material 3, Single-Choice, 2 oder 3 Segmente) oder `ListItem` mit
Trailing-`Switch` fuer echte Zweizustaende; Dreizustand nur dort, wo er technisch existiert. Zusatzzeile
"Wirksam: ..." zeigt den **aufgeloesten** Wert.

### 4.2 Vererbung und Konfliktanzeige

| Element | Muster | Quelle |
|---|---|---|
| Vererbungs-Marker | Pro Zeile Beschriftung "Geerbt: Verbieten (globale Richtlinie)" / "Ueberschrieben" + Aktion "Auf Standard zuruecksetzen" | Chrome-Enterprise-Admin-Konsole: "Inherited" / "Locally applied" / "Override" / "Inherit" (W: support.google.com/chrome/a/answer/2657289) |
| Prioritaet | Reihenfolge: Pro-App-Override > globale Richtlinie > System-Standard (analog VS Code: Workspace > User > Default; W) | |
| Konflikte | (1) Soll != Ist (Readback weicht ab, etwa durch Nutzer/anderen Admin) -> Warnsymbol + "Erneut anwenden"; (2) Abhaengigkeit: App erlaubt, aber global gesperrt (z. B. Berechtigung erlaubt, aber `DISALLOW_...`/Sensoren-Opt-out) -> Hinweiszeile mit Link zur globalen Richtlinie; (3) nicht umsetzbar (Fehlschlag-Array, SecurityException) -> rote Zeile mit Grund | |
| Wirkungsvorschau | Vor "Verbieten" bei riskanten Richtlinien (Aussetzen von Systemdiensten, Allowlist Bedienungshilfen) Bestaetigungsdialog mit Nennung des Effekts | |
| Selbstschutz | Eigenes Paket und kritische Systempakete in Detailansicht schreibgeschuetzt ("von Vigil geschuetzt") | Vorhandenes Konzept `selbstschutz` |

### 4.3 Suche, Filter, Gruppierung

| Funktion | Umsetzung |
|---|---|
| Suche | Material-3 `SearchBar`/`DockedSearchBar` (Compose Material3), Debounce, Treffer nach Name **und** Paketname; Tastaturabkuerzung bei Hardware-Tastatur |
| Filter-Chips | `FilterChip`: System / Nutzer, "Mit Einschraenkung" (hat >= 1 Override), "Konflikt", "Hat Berechtigung X", "Verborgen", "Ausgesetzt", "Netz gesperrt" |
| Sortierung | Name, zuletzt geaendert, Anzahl Overrides |
| Batch | Mehrfachauswahl (Long-Press) -> "Aussetzen/Verbergen/..." fuer mehrere (nutzt Array-APIs; Fehlschlag-Array je Paket melden) |
| Gruppen/Tags | wie Hail: Profil-Gruppen ("Arbeit", "Kinder") sind spaeter moeglich |

### 4.4 Layout (Compose)

| Baustein | Verwendung | Quelle |
|---|---|---|
| `NavigableListDetailPaneScaffold` + `rememberListDetailPaneScaffoldNavigator<T>()` | Liste links/oben, Detail rechts bzw. Vollbild auf Handy; `navigateTo(ListDetailPaneScaffoldRole.Detail, pkg)`; Back-Verhalten `PopUntilContentChange` | W: developer.android.com/develop/ui/compose/layouts/adaptive/list-detail (Abhaengigkeiten `material3.adaptive:adaptive`, `adaptive-layout`, `adaptive-navigation`, ab 1.1.0-beta1) |
| `LazyColumn` mit `stickyHeader` je Richtliniengruppe | Gruppen: Sichtbarkeit, Schutz, Berechtigungen, Netzwerk, Konfiguration, Systemrollen | |
| `ListItem` (headline, supporting, trailing Control) | Eine Zeile je Richtlinie; Supporting-Text = aufgeloester Zustand + Herkunft | |
| `ModalBottomSheet` | Auswahl bei komplexen Optionen (Berechtigung: Standard/Erlauben/Verbieten) | |
| Zustandsfluss | `UiState` aus Registry -> `List<PolicyRow(id, anwendbar, soll, ist, geerbt, konflikt, fehler)>`; Schreibaktionen pro Zeile ueber UseCase; **Ergebnis einzeln als Snackbar** | |

---------------------------------------------------------------------------------------------------

## 5. Umsetzungsvorschlag fuer Vigil (Skizze)

1. **`AppRichtlinie`-Deskriptor** (in `kern`): `id`, `titel`, `gruppe`, `zustaende: Set<{Standard, Erlauben, Verbieten}>`,
   `anwendbar(paket: PaketInfo): Boolean`, `lesen(paket): Wert`, `setzen(paket, Wert): Result`, `risiko`, `minApi`.
2. **Registry** aus Eintraegen 1-14 der Tabelle 1; neue Richtlinien = ein Eintrag, kein UI-Code.
3. **Soll-Zustand** in `Appablage` (pro Paket, pro Richtlinie, Zeitstempel); **Ist** per Readback. Abweichung = Konflikt-Chip.
4. **Listen-APIs** (4, 8, 9, 10, 13, 12) intern per Read-Modify-Write und **Mengen-Mutex** serialisieren
   (Liste ersetzt Liste -> Wettlaufgefahr bei zwei schnellen Umschaltungen).
5. **Fehlerkanal**: `setPackagesSuspended` -> Fehlschlag-Array; `setPermissionGrantState` -> `false`/`SecurityException`
   (Sensoren-Opt-out); `setPermitted...` -> `false` bei aktivem fehlendem Dienst; alle als `Result.failure` mit deutschem Text.
6. **Hauptfaden**: `setPermissionGrantState` (bis 20 s) und `setApplicationRestrictions` (Disk-I/O) nur im IO-Dispatcher.
7. **Dynamische Berechtigungsliste** aus `requestedPermissions`; nur gefaehrliche + Sonderberechtigungen mit DPM-Pfad anzeigen,
   Rest als reine Info ("kann Vigil nicht setzen").
8. **Test**: Geraetetests je Richtlinie mit Readback (Vorlage bestehende `GERAETETEST-*`-Dokumente); Robolectric deckt DPM nur begrenzt ab.

---------------------------------------------------------------------------------------------------

## 6. Unsicherheiten und offene Punkte

| Punkt | Status |
|---|---|
| API-Level der Tabelle 1 | **Belegt** (api-versions.xml API 36). `setApplicationExemptions` Level nicht geprueft (hidden). |
| Verhalten "Hidden" auf Systemapps pro Hersteller (Samsung/Pixel) | nicht geprueft; Geraetetest noetig. |
| Ob `setUserControlDisabledPackages`-Liste fuer reinen DO "alle Nutzer" bedeutet | L (Javadoc) sagt ja; Wirkung bei Sekundaernutzern nicht getestet. |
| Android 17 `ACCESS_LOCAL_NETWORK` per `setPermissionGrantState` | nur W-Zusammenfassung; im SDK 37-Quelltext nicht verifiziert. |
| Intune-/Knox-/Headwind-/TestDPC-UI-Details | nur Oberflaechenwissen (W/Gedaechtnis); als Inspiration, nicht als Spezifikation. |
| Pro-App-Netzsperre | nicht per DPM; benoetigt Vigil-eigenen VpnService (Aufwand, Akku, Konflikt mit Fremd-VPN) - **Entscheidung noetig**. |
| Auto-Revoke / App-Hibernation steuerbar? | nur ueber hidden `setApplicationExemptions`; fuer DO ohne Rolle nicht verfuegbar. |
| `setMeteredDataDisabledPackages` im WLAN | wirkt nur, wenn Netz als "metered" gilt. |
| Material3-Adaptive-Versionsstand (1.1/1.2) | Dokumentation nennt >= 1.1.0-beta1; aktuelle Stable im Projekt-Katalog pruefen (`libs.versions.toml` enthielt keinen `adaptive`-Eintrag). |

## 7. Quellen

Lokal (belegt):
- `~/Android/Sdk/sources/android-37.0/android/app/admin/DevicePolicyManager.java`, `PackagePolicy.java`
- `~/Android/Sdk/platforms/android-36/data/api-versions.xml`

Web:
- https://developer.android.com/reference/android/app/admin/DevicePolicyManager
- https://developer.android.com/work/versions/android-14
- https://developer.android.com/work/versions/android-15
- https://developer.android.com/work/versions/android-16
- https://developer.android.com/work/versions/android-17
- https://developers.google.com/android/management/reference/rest/v1/enterprises.policies
- https://google-api-android-management.hexdocs.pm/GoogleApi.AndroidManagement.V1.Model.ApplicationPolicy.html
- https://github.com/googlesamples/android-testdpc
- https://learn.microsoft.com/mem/intune/apps/app-configuration-policies-use-android
- https://docs.samsungknox.com/admin/knox-manage/assets/knox-manage-25-01-feature-list.pdf
- https://h-mdm.com/
- https://github.com/PeterCxy/Shelter
- https://github.com/aistra0528/Hail
- https://gitlab.com/secure-system/Insular
- https://apkmirror.com/apk/xingchen-rikka/app-ops-permission-manager
- https://grapheneos.org/features
- https://developer.android.com/develop/ui/compose/layouts/adaptive/list-detail
- https://support.google.com/chrome/a/answer/2657289
