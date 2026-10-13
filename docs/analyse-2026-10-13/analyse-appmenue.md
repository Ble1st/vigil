# Analyse und Entwurf: dynamisches Pro-App-Menü (Vigil)

Stand: 2026-10-13, nur gelesen, kein Code geändert. Quellen: `kern/aenderung/Paketpfad.kt`, `kern/waechter/Appwaechter.kt`,
`kern/ports/Appports.kt`, `kern/pruefstelle/L03Pakete.kt`, `kern/modell/Auftrag.kt`, `geraet/Pakete.kt`,
`geraet/AndroidDpmZugriff.kt`, `daten/speicher/AppSpeicher.kt`, `ui/schutz/Apps*.kt`, `app/Seitenlagen.kt`,
`kern/katalog/Katalog.kt`, `pruefung-architektur/.../ArchitekturTest.kt`, Konzept 2026-10-07, `bericht.md`.
Tags: [belegt] = im Code gelesen, [Annahme] = aus Android-Wissen, am Gerät/AOSP-Quelle zu prüfen.

---------------------------------------------------------------------------------------------------

## 1. Ist-Zustand

### 1.1 Pro-App-Aktionen und -Zustände heute

| Zustand / Aktion | Datenhaltung (`Appstand`, `zustand/apps.json`) | Wirkung am Gerät | Wer setzt es | Richtung |
|---|---|---|---|---|
| **pausiert** | `pausiert` (Besitz: „von Vigil pausiert“) | `setPackagesSuspended` (24), Rücklesen `isPackageSuspended` | Zero-Trust #12 (Wächter, nur im Soll `app_allowlist_suspension`), Reaktion `PAKETE_PAUSIEREN` | Verschärfung |
| **freigegeben** | `freigegeben` | `setPackagesSuspended(false)` | nur Oberfläche, frische PIN | Lockerung |
| **vertraut** | `vertraut` (+ `signaturen`, W-10: gilt nur für dasselbe Zertifikat) | keine Gerätewirkung (`NUR_SOLL`) | nur Oberfläche, frische PIN (Vertrauen **entziehen** = Verschärfung, ohne PIN) | Lockerung bei „vertrauen“ |
| **Rechte entzogen** | `entzogen: Map<Paket, Set<Recht>>` | `setPermissionGrantState(DENIED)` (23), Rücklesen `getPermissionGrantState`, je Recht | Berechtigungs-Wächter #15 (nur im Soll `permission_guard`), Reaktion `RECHTE_ENTZIEHEN` | Verschärfung |
| **Rechte zurückgeben** | `entzogen` verkleinert | `setPermissionGrantState(DEFAULT)` – **nie GRANTED** | nur Oberfläche, frische PIN, nur von Vigil entzogene, nie Sensorrechte (Knopf fehlt) | Lockerung |
| **auffällig** (nur Anzeige) | `Grundlinie.namen` je Paket (`Appmerkmal`: gemeldete Befunde, angeforderte Rechte) | keine; Ereignis `APP_AUFFAELLIG` | App-Prüfung #13/#14 | – |

Befunde der App-Prüfung (`Appbefund`): SIDELOAD, KEIN_STARTSYMBOL, BEDIENUNGSHILFE, OVERLAY, ADMIN, INSTALLIEREN, NEUE_RECHTE.
System-Apps und Vigil haben nie Befunde; vertraute Apps werden von App-Prüfung und Berechtigungs-Wächter übergangen
(E-73: einer vertrauten App entzieht Vigil auch auf Reaktion nichts).

Nicht pro App, aber verwandt: Tastatur-/Bedienungshilfen-Freigabe (`Einstellwerte.eingabeFreigabe`, eigene Seite
`EingabeSeite`, Katalog `accessibility_ime_allowlist`); Kiosk-Paket (`LockTask`, `setLockTaskPackages`, Besitzer KIOSK);
Selbstschutz (`setUserControlDisabledPackages` + `setUninstallBlocked` nur für das eigene Paket).

### 1.2 Wo es in der UI erscheint

* Seite **Apps** (`ui/schutz/AppsSeite.kt`, `AppsViewModel.kt`, Route über `SchutzRouten`, Mitteilungsziel `Meldeziel.APPS`):
  * Liste „Dritt-Apps“ (System und Vigil ausgeblendet), sortiert nach `Appstatus`-Ordinal (PAUSIERT, AUFFAELLIG, VERTRAUT,
    FREIGEGEBEN, UNAUFFAELLIG), je Zeile Name, Statusbadge (Wort + Form), Befundtexte.
  * Hinweisband „Zero-Trust aus“, wenn `app_allowlist_suspension` nicht im Soll.
  * **Detail** (Antippen): Paket, Quelle (Store/Sideload/Andere + Installer), Befunde, Rechteliste (entzogen / gewährt /
    angefordert), Knöpfe: *Freigeben* (nur wenn `pausiert && vonVigilPausiert`), *Vertrauen geben/entziehen*, *Rechte
    zurückgeben* (nur Nicht-Sensor), Hinweiszeile für entzogene Sensorrechte.
* Mitteilungen „Neue App pausiert“ (Aktion „Freigeben“) und „Rechte entzogen“ führen auf diese Seite.
* Die Lage (`Appslage`/`Appzeile`) wird in `:app/Seitenlagen.apps()` aus App-Leser + `Appstand` + Live-Rücklesen
  `pakete.pausiert()` zusammengesetzt; `Appslogik.nach()` zeigt das erwartete Ergebnis sofort an, bis neu gelesen ist.
* Es gibt **keine** pro-App-Aktion „pausieren“ durch den Nutzer (Pausieren kommt nur über Zero-Trust/Reaktion), kein
  „verstecken“, keinen Schutz vor Zwangsbeenden, keine Einzel-Rechte-Auswahl (nur „alle zurückgeben“).

### 1.3 Änderungspfad und Prüfstelle für Apps [belegt]

```
UI / Wächter / Reaktion
  └─ Aenderungen.ausfuehren(Auftrag.Appauftrag)           (Pakete | Rechte | Vertrauen; sealed Appauftrag)
       ├─ Herkunftsprüfung (apps(), Aenderungen.kt:150)
       │     KACHEL         -> verweigert KACHEL_NUR_IN_APP
       │     ABGLEICH/ÜBERN. -> verweigert (nicht in Paketpfad.HERKUENFTE = {OBERFLAECHE, REAKTION})
       │     lockert && != OBERFLAECHE -> verweigert "schwächt nie ab"
       └─ Paketpfad.ausfuehren
            1. vorpruefung
               - Pakete leer/leer-String -> Ablehnung
               - lockert  -> frischer PinNachweis nur *prüfen* (frischePin.pruefen, an genau diesen Auftrag gebunden)
               - Vertrauen entziehen -> keine Prüfung
               - Rechte entziehen && vertraut -> Ablehnung (E-73)
               - sonst Verschärfung: Selbsttest bestanden? Fakten lesbar? Pruefstelle.bewerten(PaketeSperren)
                 -> L03Pakete: kritische Pakete (Launcher, Dialer, aktive IME, Installer, Notfall/SOS, Settings,
                    SystemUI, Telefonie, GMS, Vigil) -> VERWEIGERN L3_KRITISCHES_PAKET; Fakt null -> FAKTEN_UNLESBAR
            2. Kopfzeile ins Protokoll (VOR jeder Wirkung)
               - Protokollausfall blockiert nur Lockerungen (W-09), nie Verschärfungen
            3. Lockerung: Nachweis jetzt *einlösen* (nach der Kopfzeile; Ablehnung/Ausfall verbraucht ihn nicht)
            4. Wirkung + Rücklesen (Pausieren: isPackageSuspended je Paket; Rechte: je Recht in :geraet/Pakete, C-07)
            5. Appstand schreiben (nur wirksame Pakete), je Paket eine Schrittzeile (GESETZT/NUR_SOLL/UNLESBAR/ABWEICHUNG/FEHLER)
```

Eigenheiten, die der Entwurf erben muss:

* **Verschärfung vs. Lockerung** ist am Auftrag als `lockert` modelliert (Pakete: `!pausieren`, Rechte: `!entziehen`,
  Vertrauen: `vertraut`). Es gibt keine dritte Klasse. Lockerung = nur OBERFLAECHE + frischer Nachweis; Verschärfung = auch REAKTION.
* **Kein Soll im Katalogsinn:** Pro-App-Zustände stehen nicht in `Soll.ids`, nicht in `Ist`, nicht in `Fakten.katalogAktiv`.
  Sie sind „Besitz“-Listen in `Appstand`. Ein Soll-Abgleich für `pausiert`/`entzogen` existiert nach meiner Lesung nicht
  (nur Zero-Trust-Nachhol für *neue* Apps, Berechtigungs-Wächter für *offene* Rechte; die Seite liest `pausiert` live) – nicht
  abschließend geprüft; ob eine von Hand entpausierte App wieder pausiert wird, wäre zu klären.
* **Architektur-Konsist:** `ArchitekturTest` „Pakete nur über den Änderungspfad“: `setPackagesSuspended`/
  `setPermissionGrantState` nur in der DPM-Hülle (`AndroidDpmZugriff`) bzw. Selbstgewährung; `.pausieren(`/`.rechte(`/
  `.rechtSetzen(` am Port nur in `Paketpfad` und `geraet/Pakete`. Jede neue Wirkung braucht eine analoge Regel.
* **Protokoll ohne Klartext:** `Protokollzeile` = Art, Vorgang, Uhren, Herkunft, Ergebnis, `text`, `id`, `an`, `sollOffen`,
  `codes`. Die Paketschrittzeile trägt heute `"$paket ${wirkung}"` im `text` – Paketnamen sind also im Protokoll
  (Kopfzeile: `Apps [..]: pausieren`). Rechtenamen stehen als Android-Konstanten im Text. Keine PIN, keine Konten.
* **minSdk 35, compileSdk 37** (`VigilAndroidLibPlugin`): alle unten genannten Mindest-API-Stufen sind erfüllt; die
  Min-API-Spalte dient der Dokumentation und `hatFunktion`-Prüfung nur dort, wo Stufen > 35 (API 36) im Spiel sind.

---------------------------------------------------------------------------------------------------

## 2. Entwurf: dynamisches Pro-App-Menü

### 2.1 Leitidee

Das Menü wird **aus einem Register typisierter App-Regeln** erzeugt, nicht aus festen Knöpfen. Jede Regel kennt:
Titel, Wirkung, Richtung (verschärfend/lockernd je Zielzustand), Min-API, Rücklesbarkeit, Schutzprüfung (L3 ja/nein),
Zielgruppe (Normal/Experte) und ob sie das Entfernen oder den Notruf berühren könnte. Die UI zeigt je App nur die Regeln,
die für diese App und dieses Gerät sinnvoll und verfügbar sind (dynamisch), und gruppiert sie nach Zustand.

Ausdrücklich **keine neuen Katalog-IDs**: Der Katalog (53 IDs, Experte genau 20, `Katalog.EXPERTE_HOECHSTENS`) bleibt
unverändert. Per-Paket-Zustand ist kein Merkmal des Geräts, sondern einer App – er gehört in einen eigenen Typ, wie es
bei `Auftrag.Pakete/Rechte/Vertrauen`, `Auftrag.Laufzeit` und `Auftrag.Kiosk` bereits der Fall ist. Der globale Schalter
einer Regel (z. B. „neue Apps pausieren“) bleibt die vorhandene Katalog-ID; die App-Ebene ist eine **Ausnahme/Ergänzung**
dazu.

### 2.2 Datenmodell (`:kern`, neues Paket `kern/apps`, reine JVM)

```kotlin
/** Welche Regel (Dimension) – geschlossen, damit Protokoll/Tests Namen statt Texte tragen. */
enum class Appregel(
    val minApi: Int,
    val rueckleser: Rueckleser,            // JA / TEILWEISE / NEIN
    val verschaerftNach: Appzustand,       // Zustand, der verschärft (meist VERBOTEN)
    val l3: Boolean,                       // Prüfstelle L3 gilt (Notfall-/System-Pakete geschützt)
    val ebene: Ebene,                      // NORMAL oder EXPERTE (Anzeige hinter „Mehr“)
    val ausnahmeVonGlobal: Boolean,        // erlaubt eine App-Ausnahme einer globalen Regel
) {
    AUSFUEHREN(24, JA, VERBOTEN, l3 = true, NORMAL, ausnahmeVonGlobal = true),        // pausieren (existiert)
    RECHT(23, JA, VERBOTEN, l3 = true, NORMAL, false),                                 // je Recht (existiert)
    VERTRAUEN(0, NEIN /*nur Soll*/, ERLAUBT, l3 = false, NORMAL, true),               // (existiert)
    VERSTECKT(21, JA, VERBOTEN, l3 = true, EXPERTE, false),                            // NEU
    NICHT_STOPPBAR(30, JA, ERLAUBT /*schützt die App*/, l3 = false, EXPERTE, false),   // NEU
    // spätere Kandidaten, siehe 2.4: DEINSTALLATION, CREDENTIAL_ANBIETER, VPN_IMMER
}

enum class Appzustand { ERLAUBT, VERBOTEN, STANDARD }

/** Woher der wirksame Zustand kommt. */
enum class Regelquelle { GLOBAL, APP }

/** Parameter der Regel, z. B. das Recht bei RECHT; sonst null. Keine Freitexte. */
data class Appeintrag(
    val paket: String,
    val regel: Appregel,
    val parameter: String? = null,
    val zustand: Appzustand,
    val quelle: Regelquelle,
)

/** Die Lage einer App: was gilt wirksam (Ist), was ist Vigils Wille (Soll), was ist Besitz. */
data class Appregellage(
    val paket: String,
    val eintraege: List<Appeintrag>,      // wirksamer Stand je Regel/Parameter
    val abweichend: Set<Pair<Appregel, String?>> = emptySet(),   // Soll != Ist (Merker)
)
```

Bedeutung der Zustände (einheitlich für alle Regeln):

* `VERBOTEN` – Vigil schränkt aktiv ein (pausiert, Recht verweigert, versteckt).
* `ERLAUBT` – ausdrückliche **Nutzerentscheidung**, die eine globale Regel für diese App aufhebt oder die App
  schützt (freigegeben, vertraut, Tastatur erlaubt, nicht stoppbar).
* `STANDARD` – kein Eintrag; es gilt das Android-Verhalten bzw. die globale Regel.

`Regelquelle` unterscheidet, ob der wirksame Zustand aus einer **globalen** Regel folgt (z. B. Zero-Trust pausiert alle
Neuen; Katalog-ID im Soll) oder aus einem **App**-Eintrag (Nutzer/Reaktion hat diese App gesetzt). Daraus ergibt sich
die Anzeige „pausiert – weil Zero-Trust (global)“ gegenüber „freigegeben – von dir“ und die Regel, dass ein globaler
`VERBOTEN` ohne App-Eintrag **nicht** per App gelockert wird, sondern nur als App-`ERLAUBT`-Ausnahme (= die heutige
„Freigabe“).

Abbildung auf den **vorhandenen** `Appstand` (verlustfrei, keine Migration nötig):

| Neue Sicht | Heutiges Feld |
|---|---|
| `AUSFUEHREN`/VERBOTEN, Quelle App | `pausiert` |
| `AUSFUEHREN`/ERLAUBT | `freigegeben` |
| `VERTRAUEN`/ERLAUBT | `vertraut` (+ `signaturen`) |
| `RECHT(r)`/VERBOTEN | `entzogen[paket] ∋ r` |
| `VERSTECKT`/VERBOTEN (neu) | neues Feld `versteckt: Set<String>` |
| `NICHT_STOPPBAR`/ERLAUBT (neu) | neues Feld `geschuetzt: Set<String>` (Besitz) |

Persistenz: `AppSpeicher.Form` bekommt zwei Felder mit Standardwert (`emptyList()`); kotlinx.serialization liest alte
Dateien weiter (Altbestand bleibt gültig, fehlt ein Feld ⇒ leer). `Appbindung.pflegen` (Deinstalliertes vergessen) und
`gebunden` (W-10) um die neuen Mengen erweitern. Keine eigene Datei, kein zweiter Schreibweg.

### 2.3 Regel-Register statt hartverdrahteter UI

```kotlin
object Appregeln {
    fun fuer(app: App, geraet: Geraetefaehigkeiten): List<Appregel>      // dynamisch: Sensorrecht-Knopf nur Info,
                                                                         // VERSTECKT nur nicht-kritisch, API-Stufe, System-App ...
    fun zustaende(regel, app, stand, fakten): List<Appeintrag>
    fun aufträge(regel, paket, parameter, ziel: Appzustand, herkunft): Auftrag.Appauftrag
}
```

Die Seite fragt `Appregeln.fuer(...)` und rendert jede Regel als Zeile mit Schalter (Dreiwert: Standard / Erlaubt / Verboten
nur dort, wo sinnvoll – meist Zweiwert). Neue Regel = ein Enum-Eintrag + Wirkung in `:geraet` + Testzeilen; die Seite
braucht keine Änderung (Titel/Erklärung als String-Ressource je Enum-Wert). `Appslogik` (Status, Sortierung, `nach()`)
wird um den Regeleintrag erweitert, `Appstatus` bleibt die Kurzzusammenfassung in der Liste.

### 2.4 DPM-Per-App-APIs: genutzt und ungenutzt

| API | Min-API | Rücklesbar | Heute | Eignung pro App | Bemerkung |
|---|---|---|---|---|---|
| `setPackagesSuspended` / `isPackageSuspended` | 24 | ja | genutzt (Zero-Trust, Reaktion) | ja | UI-Aktion „pausieren“ durch den Nutzer fehlt, siehe 2.6 |
| `setPermissionGrantState` DENIED/DEFAULT / `getPermissionGrantState` | 23 | ja (je Recht) | genutzt | ja | **nie GRANTED** (Plan §4.1, Konsist). Einzelrechte statt „alle“ in der UI fehlen |
| `setApplicationHidden` / `isApplicationHidden` | 21 | ja | **ungenutzt** [kein Treffer im Code] | ja, stärker als Pausieren | App verschwindet für Nutzer wie deinstalliert, Daten bleiben; Dienste laufen nicht. Experte, L3 verpflichtend, Warnung „App nicht mehr sichtbar“. Wirkt auf Benachrichtigungen/Autostart [Annahme] – Rücklesen reicht, Verhalten am Gerät prüfen |
| `setUserControlDisabledPackages` / `getUserControlDisabledPackages` | 30 | ja (Liste) | nur eigenes Paket (Selbstschutz) | bedingt | **Achtung: ersetzt die ganze Liste.** Selbstschutz, Pro-App und Kiosk würden sich überschreiben ⇒ Besitzliste nötig (Muster `Besitzablage`/`Besitzer`): Vigil schreibt immer `eigen ∪ geschuetzt`. Schützt App vor „Beenden erzwingen“ / „Daten löschen“ durch den Nutzer; sinnvoll für Pflicht-Apps (z. B. Authenticator), nicht für Unbekannte |
| `setUninstallBlocked` / `isUninstallBlocked` | 18 / 24 | ja | nur eigenes Paket | **nicht empfohlen** | Konzept Grundregel 4: „Vigil sperrt nie … das Entfernen fremder Apps“ (§Grundregeln, M-Liste Z. 624). Käme nur mit Nutzerentscheidung und eigener Prüfregel (Selbstupdate, Notruf) |
| `setPermittedInputMethods` / `…AccessibilityServices` | 21 | ja | genutzt (Katalog + Eingabe-Seite) | ja, als **Sicht** | In der App-Detailseite als Zeile „Tastatur/Bedienungshilfe erlaubt“ anzeigen (Link auf `EingabeSeite`), nicht doppelt schreiben |
| `setLockTaskPackages` | 21 | ja | nur Kiosk | nein | Kiosk-eigen (Besitzer KIOSK), nicht in das App-Menü ziehen |
| `setAlwaysOnVpnPackage` (+ Lockdown) / `getAlwaysOnVpnPackage`, `isAlwaysOnVpnLockdownEnabled` | 24 | ja | **ungenutzt** | bedingt | Genau eine App gerät-weit, Lockdown = kein Netz ohne VPN ⇒ Aussperr-/Notruf-Risiko (DNS-/Netzweg-L5). Nur als Experte-Idee, eigener L5-Fall nötig |
| `setCredentialManagerPolicy(PackagePolicy)` | 34 | ja (`getCredentialManagerPolicy`) | **ungenutzt** | ja, als Liste | Erlaubt/blockiert Credential-/Passkey-Anbieter je Paket (Allow-/Blocklist). Struktur wie `eingabeFreigabe`; „Quelle global“ (Policy) + App-Ausnahme [Annahme: Verhalten bei Systemanbieter prüfen] |
| `setApplicationRestrictions` (Managed Configuration) / `getApplicationRestrictions` | 21 | ja | **ungenutzt** | nein (generisch) | Bundle je App, anwendungsspezifisch; kein generisches Menü, höchstens später für einzelne bekannte Apps |
| `setPermissionPolicy` (Auto-Deny/Prompt) | 23 | ja | genutzt (Experte `permission_policy_auto_deny`) | – | Gerätweit; bleibt Katalog |
| `setApplicationExemptions` | 34 | ja | **ungenutzt** | unsicher | In AOSP als `@SystemApi` geführt [Annahme] – nicht verfügbar für normale Device Owner; nicht planen |
| `setKeepUninstalledPackages` | 28 | ja | ungenutzt | nein | Betrifft Daten nach Deinstallation, kein Nutzen für Zielgruppe |
| `setPersistentPreferredActivity`, `setDefaultSmsApplication` | 21 / 23 | ja | nein (gestrichen: „Standard-App“, Konzept Z. 146) | nein | Bleibt gestrichen; SMS-Rolle wird nur als `geschuetzt` des Zero-Trust gelesen |
| `setCrossProfilePackages`, Profil-APIs | 34 | – | nein | nein | Zweitnutzer/Profile sind (C-06/W-11) offen, nicht Teil dieses Menüs |

Empfohlene Reihenfolge der **neuen** Regeln: 1. Nutzer-Pausieren (kein neuer API-Weg), 2. Einzelrechte (kein neuer API-Weg),
3. `VERSTECKT` (Experte), 4. `NICHT_STOPPBAR` (Experte, mit Besitzliste), 5. optional Credential-Anbieter-Liste.
`setUninstallBlocked` für Fremd-Apps und `AlwaysOnVpn` bewusst **nicht**.

### 2.5 Einordnung in Katalog / Soll / Ist / Merker

* **Katalog:** unverändert 53 IDs, Experte 20. Keine neue ID. `Katalog.EXPERTE_HOECHSTENS` und der Test, der „Experte
  genau 20“ prüft (laut `bericht.md` P-08), bleiben grün. Die *globalen* Voreinstellungen bleiben die bestehenden IDs
  (`app_allowlist_suspension`, `permission_guard`, `accessibility_ime_allowlist`, `permission_policy_auto_deny`).
* **Soll:** Das Soll der Katalog-IDs bleibt `Soll.ids`. Der **App-Soll** ist `Appstand` (Besitz: „was Vigil gesetzt hat und
  halten will“). Er ändert sich nur über `Auftrag.Appauftrag` – derselbe Grundsatz „Soll ändert sich nur über den Pfad“.
  Der App-Soll wird **nie** in `Soll.wahl`/Stufen übernommen (ein Stufenwechsel darf keine Nutzerentscheidung pro App
  überschreiben) und gehört nicht in die Übernahme von Warden.
* **Ist:** Neuer Port-Leser `Paketgeraet.lesen(paket, regel, parameter): Zustandslesen?` (Ergebnis `null` = nicht lesbar,
  Muster wie `pausiert()`); am Gerät `isApplicationHidden`, `getUserControlDisabledPackages`, `getPermissionGrantState`,
  `isPackageSuspended`. Kein Eintrag in `Fakten.katalogAktiv` (dort stehen nur Katalog-IDs).
* **Merker (offen/Abweichung):** Analog zu `Soll.offen`, aber **ohne** neue Katalog-ID:
  `Appstand.offen: Set<String>` mit Schlüsseln `"paket#REGEL[#parameter]"` – vorgemerkt vor dem Setzen, bleibt nach
  FEHLER/ABWEICHUNG/Teilabbruch stehen („nie halb gespeichert ohne Vermerk“). Der Abgleich ist ein **Wächterlauf**
  (`Waechterlauf`, Muster `ZeroTrustWaechter`; Nachhol-Abgleich beim Dienststart, 6 h, Paket-Signal): liest Ist je
  Besitz-Eintrag, versucht bei Abweichung zu **verschärfen** (Wirkung erneut) und meldet bei Widerspruch ein Ereignis
  (neue Ereignisart nur nach Nutzerentscheidung; sonst vorhandenes `SOLL_ABWEICHUNG`). Nie wird dabei gelockert.
* **Besitzlisten für geteilte Listen:** `setUserControlDisabledPackages` und jede künftige Paketliste (Credential-Policy)
  folgen dem Muster der `Besitzablage`: Vigil schreibt die Vereinigung aller Besitzer (`SELBSTSCHUTZ`, `APP_GESCHUETZT`);
  Rücknahme entfernt nur den eigenen Anteil. Das verhindert, dass Pro-App den Selbstschutz aushebelt (kritisch: der
  Selbstschutz hängt an genau dieser Liste und der Ist-Wert `selbstschutz()` verlangt beide Teile).

### 2.6 Prüfstellen-Regeln

Die Prüfstelle bewertet heute `Anfrage.PaketeSperren(pakete)`. Der Entwurf erweitert **ohne neue Anfrageart**, weil
Verschärfung ⇒ „ein Paket wird in seiner Nutzbarkeit eingeschränkt“ immer dieselbe L3-Frage ist:

| Regel/Aktion | Prüfung (verschärfend) | Prüfung (lockernd) |
|---|---|---|
| AUSFUEHREN (pausieren) | L3 `PaketeSperren` (heute) | PIN-Nachweis, nur OBERFLAECHE |
| RECHT(r) entziehen | L3; vertraut ⇒ Ablehnung (E-73) | PIN, nur Vigil-entzogene, nie Sensorrecht |
| VERSTECKT an | L3 **plus** Nutzerbestätigung (BESTÄTIGEN-Urteil mit Wort? s. u.), nie System-/Launcher-/Installer-Paket, nur Apps mit Startsymbol | PIN, nur OBERFLAECHE |
| NICHT_STOPPBAR an | **kein** L3 (schützt, schränkt Nutzer nur bei Beenden ein); wohl aber „Ist“-Rücklesen der gemergten Liste | PIN (Schutz aufheben zählt als **Lockerung**) |
| VERTRAUEN | keine Gerätewirkung, PIN (unverändert) | – |

Neue Prüfcodes nur wo nötig (Ergänzung im `Pruefcode`-Enum, Zuordnung in `Pruefregel`):
* `L3_KRITISCHES_PAKET` gilt für VERSTECKT mit; **kein** neuer Code.
* `L12_SELBSTSCHUTZ_LISTE` (neu, nur falls `NICHT_STOPPBAR` kommt): Verweigern, wenn die Vereinigung den Eigen-Eintrag
  `de.ble1st.vigil` nicht mehr enthält (die Liste darf den Selbstschutz nie verlieren). Alternativ rein am Port erzwingen
  (Eigenpaket immer dazu) und gar keinen Code vergeben – **einfacher und empfohlen**.
* VERSTECKT ist heikler als Pausieren (App „weg“, kein Dialog): Empfehlung `Urteil.Bestaetigung` ohne Wort
  (Zwei-Schritt-Dialog), kein `BESTAETIGUNGSWORT`.

Herkunftsmatrix bleibt: KACHEL nie (`KACHEL_NUR_IN_APP`), ABGLEICH/ÜBERNAHME nie; REAKTION nur Verschärfung
(PAKETE_PAUSIEREN, RECHTE_ENTZIEHEN; **nicht** VERSTECKT – Reaktion darf nicht „Apps verschwinden lassen“; so bleibt die
Reaktionstabelle unverändert). Das **Nutzer-Pausieren** (Verschärfung mit Herkunft OBERFLAECHE) braucht keine PIN – wie
bei jeder Verschärfung –, was dem Konzept „Verschärfen ist billig, Lockern teuer“ entspricht.

Unverändert: Selbsttest-Pflicht vor jeder Verschärfung; `FAKTEN_UNLESBAR` bei fehlenden Fakten; E-73.

### 2.7 Protokollierung ohne Klartext

Vorgaben: Zeilen tragen nur Namen aus geschlossenen Mengen, Paketnamen, kurze Zähler – keine Freitexte, Anzeigenamen
oder Rechtebeschreibungen.

* **Kopfzeile** (`Zeilenart.VORGANG`): `text = "Apps [n]: <wirkung>"` – künftig **ohne** Paketlisten, wenn mehr als 3
  Pakete (heute alphabetische Liste im Klartext). Die Regel ist `Appregel.name` (z. B. `VERSTECKT`).
* **Schrittzeile**: `id = null`; `text = "<paket> <REGEL>[:<KURZRECHT>] an|aus"`, `an` = verschärfend. Paketnamen sind
  bereits heute enthalten und gelten als nicht geheim (Konzept: „Paket, ID oder Kurztext – nie Kennungen/Geheimnisse“);
  App-**Anzeigenamen** nie (Seitenzeile `"$paket ${wirkung}"`, nicht der Name).
* **Rechte:** Kurzname (`CAMERA`), nie der lange Android-Name samt Beschreibung; bei „alle gefährlichen“ nur die Anzahl
  (`n Rechte`), nicht die Liste.
* **Codes:** Prüfcode-Namen (`L3_KRITISCHES_PAKET`).
* **Nicht protokollieren:** Signaturdigest, Installer-Paket, Befund-Detailtexte, Sperrbildschirmtexte. Der `Appstand`
  hält den Digest weiterhin nur in `apps.json`.
* **Ereignisse/Mitteilungen:** `Ereignis.nutzlast` wie `APP_AUFFAELLIG` (PAKET, NAME, BEFUND, DETAIL) – NAME ist ein
  Anzeigename und geht in die Mitteilung, nicht ins Sicherheitsprotokoll des Änderungspfads. Das bleibt so.
* Zusätzlich ein **Zähler** je Regel (Muster `Laufzeitumgebung.gezaehlt`, E-77), damit Wächterläufe ohne Zeile sichtbar
  bleiben – kein Zeilenflug im Protokoll.

### 2.8 UI-Skizze

Liste (Dritt-Apps), Filterzeile oben, Zeilen unverändert in der Struktur, mit Kurzzustand je Regel:

```
┌ Apps ──────────────────────────────────────────────┐
│ [i] Neue Apps pausieren: aus  (Festung)            │   <- Hinweisband (heute)
│ Filter:  Alle · Pausiert · Auffällig · Vertraut     │   <- neu (dynamisch aus Zuständen)
│                                                    │
│ ■ Bank-App                  PAUSIERT (Zero-Trust)  │
│   Befunde: Sideload                                │
│ ▲ Taschenlampe             AUFFÄLLIG               │
│   Overlay · Rechte entzogen: 2                     │
│ ● Authenticator             VERTRAUT  · geschützt  │
│ ○ Foto-App                  OK                     │
└────────────────────────────────────────────────────┘
```

Detail (Regeln dynamisch, Zustand als Wort + Form, Quelle als Zusatz):

```
┌ Taschenlampe ──────────────────────────────────────┐
│ AUFFÄLLIG                                          │
│ de.example.taschenlampe                            │
│ Quelle: Sideload (…installer)                      │
│ Befunde: Overlay · fordert Rechte an               │
│                                                    │
│ AKTIVITÄT                                          │
│  Ausführen              ERLAUBT   [Pausieren]      │
│    Quelle: Standard (global: aus)                  │
│  Sichtbarkeit           ERLAUBT   [Verstecken…]    │  <- Experte, hinter „Mehr“
│                                                    │
│ RECHTE                                             │
│  CAMERA     verweigert (Vigil)    nur selbst       │  <- Sensorrecht: kein Knopf
│  CONTACTS   verweigert (Vigil)    [Zurückgeben]    │
│  STORAGE    angefordert           [Verweigern]     │
│  [ Alle gefährlichen verweigern ]                  │
│                                                    │
│ VERTRAUEN                                          │
│  Vertraut               NEIN      [Vertrauen]      │  <- PIN
│                                                    │
│ SCHUTZ (Experte)                                   │
│  Nicht beenden lassen   AUS       [Einschalten]    │
│                                                    │
│ Eingabe: Tastatur erlaubt: nein (→ Eingabe-Seite)  │
│ Abweichung: Pausieren gesetzt, Gerät meldet aktiv  │  <- Merker, nur wenn Soll != Ist
└────────────────────────────────────────────────────┘
```

Regeln der Oberfläche:
* Zustand immer als **Wort + Form** (Barrierefreiheit wie heute `StatusBadge`), nie nur Farbe.
* Verschärfen: ein Tipp + Bestätigungsdialog (bei VERSTECKT); Lockern: PIN-Nachweis wie heute über `Nachweisfluss`.
* Knöpfe, die L3 sicher ablehnt (Notfall, Telefon, Launcher), werden **nicht angeboten** (Anzeige „geschützt“), damit
  keine Ablehnungs-Dialoge entstehen. Die Quelle ist `Fakten.kritische`; die Seite braucht dafür eine lesende
  Abfrage in `Appslage` (`geschuetzt: Set<String>`).
* Experte-Regeln erst nach „Mehr anzeigen“ (kein Aufblähen für die Hauptzielgruppe).
* Erste Stufe der Umsetzung ändert die Seite kaum: nur die Regelzeilen kommen dazu.

### 2.9 Fehler-/Grenzfälle, die der Entwurf adressieren muss

* **Selbstschutz-Liste (kritisch):** `setUserControlDisabledPackages` überschreibt; ein naives Pro-App-Setzen zerstört
  den Selbstschutz, `selbstschutz()` meldet dann „aus“, der Abgleich schaltet ihn wieder an und löscht die App-Einträge.
  Lösung: Besitzliste, Setzen nur über einen Port (`Schutzliste`), Schreibtest.
* **Pausieren vs. Verstecken vs. Entfernen:** Reihenfolge der Stärke Pausieren < Verstecken < Deinstallationssperre
  (nicht angeboten). Pausieren ist weiterhin der Standardweg.
* **App wird deinstalliert/neu installiert:** `Appbindung.pflegen` räumt auf; neue Einträge ebenso (`versteckt`,
  `geschuetzt`), Signaturbindung gilt auch für `geschuetzt`/`versteckt`-Freigaben (W-10: andere Signatur ⇒ Eintrag
  verfällt, nicht übertragen).
* **System-Apps:** nie anbieten (Seite zeigt sie heute schon nicht); `L3` trifft zusätzlich Launcher/Dialer/IME/Installer.
* **Nicht lesbar:** Rücklesen `null` ⇒ Schritt `UNLESBAR`, Merker bleibt, nie „GESETZT“ ohne Beleg (C-07).
* **Protokollausfall:** Verschärfung wirkt, Lockerung nicht (W-09) – unverändert.
* **Mehrere Nutzer/Profile:** nicht Teil; `Appstand` ist pro Gerät/Hauptnutzer (C-06 offen).

---------------------------------------------------------------------------------------------------

## 3. Teststrategie

Grundsatz: Die reinen Teile (Register, Zustandsabbildung, Pfadregeln) in `:kern` ohne Android, wie `PaketpfadTest`,
`AppWaechterTest`, `PfadEigenschaftenTest`.

| Ebene | Test | Inhalt |
|---|---|---|
| `:kern` Einheit | `AppregelnTest` | `fuer(app, fähigkeiten)`: System-App ⇒ leer; Sensorrecht ⇒ nur Info; VERSTECKT nur Experte; API-Stufe |
| `:kern` Einheit | `AppstandAbbildungTest` | Abbildung alte Felder ⇄ Regelsicht verlustfrei (Eigenschaft: Hin- und Zurückabbildung ist identisch) |
| `:kern` Pfad | `PaketpfadTest` erweitert | je neue Regel: Herkunftsmatrix (KACHEL/ABGLEICH/ÜBERNAHME/REAKTION), PIN nur bei Lockerung, Nachweis wird erst nach Kopfzeile eingelöst, Protokollausfall blockiert nur Lockerung, L3 verweigert Notfallpaket, Rücklesen-ABWEICHUNG ⇒ Merker bleibt |
| `:kern` Eigenschaft | `PfadEigenschaftenTest` | „Verschärfung ändert nie weniger Schutz als vorher“, „keine Lockerung ohne eingelösten Nachweis“, „VERSTECKT nie durch REAKTION“ |
| `:kern` Katalog | `KatalogTest` | unverändert; **Regressionsanker:** 53 IDs, Experte = `EXPERTE_HOECHSTENS` |
| `:kern` Vektoren | `testing`-Vektoren | neuer Fall `l3_versteckt_launcher_verweigert`, `faelle` mit `art: PAKETE_SPERREN` (gleiche Struktur) |
| `:kern` Wächter | `AppWaechterTest` erweitert | Nachhol-Abgleich: Ist weicht ab ⇒ Verschärfung, nie Lockerung; unlesbar ⇒ Ausfall (kein stiller Erfolg, W-07) |
| `:geraet` | `GeraetTest`/`GeraeteFakes` | `Pakete.lesen/versteckt/schuetzen`, Rücklesen je Paket, `SecurityException`/Ablehnung ⇒ `failure`, **Listenmerge** (Selbstschutz bleibt erhalten, Unit: Fake-DPM zeichnet `setUserControlDisabledPackages` auf) |
| `:daten` | `SpeicherTest` | alte `apps.json` ohne neue Felder liest sich leer; Rundlauf sortiert; unlesbar ⇒ wirft (Zero-Trust fällt aus) |
| `:ui` | `AppsViewModelTest`/`Appslogik` | Status, Sortierung, `nach()` je Regel, Sensorrecht-Knopf fehlt, „geschützt“ statt Knopf |
| `:ui` Bilder | Screenshots (`ui/src/test/screenshots`) | Liste mit Filter, Detail mit Regelzeilen, leerer Zustand, Experte eingeklappt/offen |
| Architektur | `ArchitekturTest` | neue Systemaufrufe (`setApplicationHidden`, `setUserControlDisabledPackages` für Fremd-Apps) nur in DPM-Hülle bzw. `geraet/Pakete`; `PAKETWIRKUNG` um `.verstecken(`/`.schuetzen(` erweitern; Konsist „kein `GRANTED`“ bleibt |
| Gerät | Emulator/Testgerät (nur Vigil-Test-App, nie Notruf/Dialer, Konzept §Testregeln) | Verstecken → App weg, Rücklesen `true`; Schutz → „Beenden erzwingen“ ausgegraut; Selbstschutz weiter an; Neustart behält Zustand |

Negativtests, die Pflicht sind: Eigenes Paket und Notfallpaket als Ziel jeder neuen Regel; vertraute App + Rechte entziehen
(E-73); abgelaufener/fremder Nachweis; Doppelklick (`laeuft`-Sperre der Seite); Teilabbruch bei mehreren Paketen.

---------------------------------------------------------------------------------------------------

## 4. Aufwand in Schritten

Zeitangaben als KI-Stunden grob [Schätzung], je Schritt eigenständig lieferbar und testbar.

| # | Schritt | Inhalt | Module | Aufwand | Risiko |
|---|---|---|---|---|---|
| 1 | Register und Abbildung | `Appregel`, `Appzustand`, `Regelquelle`, `Appeintrag`, Abbildung auf `Appstand`; nur Lesesicht, UI unverändert | `:kern` | 1–2 | niedrig |
| 2 | Nutzer-Pausieren | `Auftrag.Pakete(pausieren=true, OBERFLAECHE)` aus der Detailseite (Pfad existiert); Knopf „Pausieren“, L3-Info „geschützt“ | `:ui`, `:app` | 1–2 | niedrig |
| 3 | Einzelrechte | `Auftrag.Rechte(paket, {recht}, entziehen)` je Recht; UI Zeile je Recht mit Knopf; Sensorrechte nur verweigern | `:ui` | 1–2 | niedrig |
| 4 | Dynamische Detailseite | Seite aus `Appregeln.fuer()`; Filter in der Liste; Quelle (global/app) anzeigen; Ressourcen je Regel | `:ui` | 2–3 | niedrig |
| 5 | App-Abgleich (Ist/Merker) | `Paketgeraet.lesen`, `Appstand.offen`, Wächterlauf mit Nachhol-Abgleich; nur verschärfend | `:kern`, `:geraet`, `:app` | 3–4 | mittel (Wächter-Gesundheit, W-07) |
| 6 | Verstecken (Experte) | `setApplicationHidden`/`isApplicationHidden`, Pfad, Bestätigungsdialog, L3, Konsist-Regel, Test | `:kern`, `:geraet`, `:ui` | 3–4 | mittel (App-Verhalten am Gerät prüfen) |
| 7 | Nicht stoppbar (Experte) | Besitzliste für `setUserControlDisabledPackages` (Selbstschutz+App), Pfad, Rücklesen der Union, Tests | `:kern`, `:geraet`, `:daten` | 3–4 | **hoch** (Selbstschutz) |
| 8 | Credential-Anbieter-Liste (optional) | `PackagePolicy` Allow/Block, Seite in Eingabe | `:geraet`, `:ui` | 3–4 | mittel, Nutzerwunsch fraglich |
| 9 | Protokoll-Härtung | Kopfzeile ohne Paketliste >3, Kurzrechte, Zähler | `:kern` | 1 | niedrig |

Empfohlenes Paket 1 (ohne neue DPM-Wirkung): Schritte 1, 2, 3, 4, 9 – etwa 6–10 KI-Stunden, **keine** Änderung an
Katalog, Prüfstellenregeln oder Gerätewirkung. Paket 2 (Merker/Abgleich, Schritt 5). Paket 3 (Verstecken/Schutz,
Schritte 6–7) nur nach Nutzerentscheidung (Prozessregel „neue IDs/Wirkungen nur mit Nutzerentscheidung“).

### Offene Entscheidungen (für Nutzer/Konzept)

1. Soll `VERSTECKT` überhaupt kommen (Konzept: Vigil macht nichts unsichtbar, Zielgruppe)? Empfehlung: Experte oder nicht.
2. `NICHT_STOPPBAR`: lohnt das Risiko am Selbstschutz? Empfehlung: erst nach Besitzliste (Schritt 7) und Gerätetest.
3. Soll der Nutzer **ohne PIN** pausieren dürfen (Verschärfung, ja nach Konzept), und soll eine Freigabe weiter PIN brauchen (ja)?
4. Darf die Reaktionstabelle jemals `VERSTECKT` wählen? Empfehlung: nein.
5. Neue Ereignisart für App-Abweichung oder `SOLL_ABWEICHUNG` wiederverwenden?
6. `setUninstallBlocked` für Fremd-Apps bleibt gestrichen (Grundregel 4) – bitte bestätigen.
