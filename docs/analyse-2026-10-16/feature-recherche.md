# Feature-Recherche: neue Funktionen, Best Practices, Vergleich

**Stand:** 16.10.2026 · Vigil 0.9.8 + „Unveröffentlicht“ · **Art:** reine Recherche, **kein Code geändert, nichts gebaut**
**Abgleich gegen:** `README.md`, `CHANGELOG.md` (0.9.6–0.9.8, Unveröffentlicht), `features.md` (F1–F10, Umsetzungsstand),
`docs/STAND.md` (Kopf, Offen 1–22), `bericht.md` (P-07, C-06, W-12), `Katalog.kt` (54 IDs), Wächter-Enum (40), DPM-Aufrufe in `:geraet`.

**Belastbarkeit:**
- API-Level und Aufrufer-Regeln stammen aus der lokalen SDK-Datei `platforms/android-37.0/data/api-versions.xml` und dem
  SDK-Quelltext `sources/android-37.0` (Javadoc von `DevicePolicyManager`, `UserManager`, `PolicyUpdateReceiver`,
  `AdvancedProtectionManager`). Das ist belastbarer als Web-Zusammenfassungen.
- Nichts davon ist am Core-M6 geprüft. „M6: ja“ heißt nur: Die API existiert ab API 35. OEM-Verhalten (Crosscall) ist offen.
- Core-M6-SoC laut Händlerangaben: Qualcomm **QCM4490** (Cortex-A78 + A55, ARMv8.2) ⇒ **kein MTE**.
- Was bereits da ist, steht nicht als Vorschlag drin. Das gilt für Inaktivitäts-Neustart, USB-Signal, Funk-Auto-Aus, Trust Agents,
  Patchstand, DNS, Sicherheitsprotokoll mit allen Tags, Diebstahl-Sperre, Kiosk, Pro-App-Menü, befristete Lockerung,
  Richtliniensuche und Anzeigetexte. Verbergen und Nicht-stoppbar sind bewusst verworfen und fehlen deshalb ebenfalls.
- Katalog-Grenze E-10: Experte steht bei 20/20. Neue IDs gehören deshalb nach Alltag, Festung oder Unterwegs, sind App-Logik
  ohne ID, oder sie verdrängen eine Experte-ID. Jede neue ID braucht deine Entscheidung und angepasste `KatalogTest`-Konstanten.

---

## A. Neue Feature-Vorschläge (22)

Legende: **DO** = Device-Owner-fähig · **M6** = mit API 35 nutzbar · Aufwand S/M/L · Prio hoch/mittel/niedrig

| # | Name | Nutzen / Bedrohung | Android-API (Mindest-API, DO) | M6 (API 35) | Aussperr-Risiko | Aufwand | Einordnung | Prio |
|---|---|---|---|---|---|---|---|---|
| N1 | **Support-Meldung in gesperrten Einstellungen** | Tippt man auf eine von Vigil gesperrte Einstellung, zeigt Android heute nur „vom Administrator deaktiviert“. Mit dem Aufruf steht dort z. B. „Gesperrt durch Vigil – Lockern in Vigil › Richtlinien (PIN)“. Das senkt Fehlbedienung und Panik und damit auch die Neigung zum Werksreset | `setShortSupportMessage` (≤ 200 Zeichen) / `setLongSupportMessage`, API 24, jeder aktive Admin | ja | keins | S | UI / App-Logik ohne Katalog-ID (immer an). Lokalisierung über `ACTION_LOCALE_CHANGED`, keine Nutzerdaten | **hoch** |
| N2 | **Standard-Apps festschreiben** | Verhindert, dass SMS, Telefon, Browser, Launcher oder Assistent unbemerkt umgebogen werden (Abfangen von 2FA-SMS, Phishing-Launcher). Ergänzt den Wächter `STANDARD_APPS`: Er verhindert, statt nur zu melden | `UserManager.DISALLOW_CONFIG_DEFAULT_APPS`, API 34, DO global | ja | gering. **Zu prüfen:** Wechselwirkung mit dem Kiosk-Home-Alias (`addPersistentPreferredActivity` ist eine DO-API und sollte nicht betroffen sein) | S | Festung | **hoch** |
| N3 | **VPN-Konfiguration sperren** | Ein fremdes oder bösartiges VPN (Netzabfang, Stalkerware) lässt sich nicht einrichten. Ab API 31 beendet das Setzen ein aktives, vom Nutzer angelegtes VPN | `DISALLOW_CONFIG_VPN`, API 21, DO | ja | gering. Ein Nutzer-VPN fällt weg ⇒ Hinweis in L-Regel | S | Festung (bericht P-07 „VPN-Sperre fehlt“) | **hoch** |
| N4 | **Always-on-VPN mit Lockdown für eine gewählte lokale App** (z. B. RethinkDNS als Offline-Firewall) | Ergibt pro App „Netz aus“ ohne eigenen `VpnService`, weil Vigil nur die Richtlinie setzt und keinen Netzcode enthält (Konsist bleibt grün). Ohne VPN kein Netz, also kein DNS- oder Daten-Leak | `setAlwaysOnVpnPackage(admin, pkg, lockdown, allowlist)`, API 24 bzw. 29 mit Allowlist, DO. Wirft `NameNotFoundException`/`UnsupportedOperationException` | ja | **mittel:** Stürzt die VPN-App ab, ist das Netz weg. Das ist keine Geräte-Aussperrung, trifft aber Selbstupdate-Downloads und Netzzeit. Neue L-Regel „Lockdown nur mit Ausweg“ | M | Experte (verdrängt eine ID) oder Einzelschalter | mittel |
| N5 | **Bildschirmaufnahme global sperren** | Screenshots und Bildschirmaufnahme durch Schad-Apps oder Bedienungshilfen-Missbrauch werden unterbunden, Assist-Anfragen gleich mit (Javadoc). Schützt Codes und Kontodaten auch außerhalb von Vigil | `setScreenCaptureDisabled`, API 21, DO = alle Nutzer | ja | keins, aber Komfortverlust (eigene Screenshots unmöglich) | S | Unterwegs (bericht P-07) | mittel |
| N6 | **KI-Bildschirmerfassung und Assist-Inhalt sperren** | Bildschirminhalt geht nicht an KI-Dienste und Assistent (Screenshot und Paketname). Ergänzt `content_suggestions` | `DISALLOW_CONTENT_CAPTURE` (API 29), `DISALLOW_ASSIST_CONTENT` (API 35), DO global | ja | keins. **Zu prüfen:** ob System-Funktionen (z. B. Live-Untertitel, „Circle to Search“) betroffen sind | S | Alltag (Datenschutz) | **hoch** |
| N7 | **Nahfeld-Funk aus** (NFC, Wi-Fi Direct, UWB) | Weniger Funk-Angriffsfläche. GrapheneOS schaltet NFC und UWB standardmäßig ab | `DISALLOW_NEAR_FIELD_COMMUNICATION_RADIO` (API 35, `@FlaggedApi` ⇒ **zu prüfen**, ob am M6 aktiv), `DISALLOW_WIFI_DIRECT` (API 33), `DISALLOW_ULTRA_WIDEBAND_RADIO` (API 34), alle DO | NFC: zu prüfen; Wi-Fi Direct: ja; UWB: M6 hat vermutlich kein UWB (dann ohne Wirkung) | keins, aber Komfortverlust (NFC-Bezahlen) | S–M | Unterwegs, eine ID „nahfeld_funk“. Optional als Teil der Diebstahl-Sperre | mittel |
| N8 | **Keine neuen WLANs** („F10-light“) | Neues Argument zu F10: Statt einer pflegebedürftigen SSID-Allowlist werden nur *neue* WLAN-Profile verboten. Bekannte Netze bleiben, man kann sich nicht aussperren. Wirkt gegen Evil-Twin-Einrichtung bei entsperrtem, gestohlenem Gerät | `DISALLOW_ADD_WIFI_CONFIG`, API 33, DO global | ja | gering (unterwegs kein neues Hotel-WLAN) ⇒ befristete Lockerung F1 passt | S | Unterwegs oder dynamisch in der Diebstahl-Sperre | mittel |
| N9 | **Netzwerk-Reset sperren** | Ein Dieb mit entsperrtem Gerät kann sonst per „Netzwerkeinstellungen zurücksetzen“ WLAN, Bluetooth und Mobilfunk-Einstellungen leeren. **Zu prüfen:** ob dabei auch Privates DNS oder VPN zurückfällt | `DISALLOW_NETWORK_RESET`, API 23, DO | ja | keins | S | Festung | niedrig–mittel |
| N10 | **eSIM-Download sperren** | Am entsperrten Gerät lässt sich kein fremdes eSIM-Profil laden (Rufnummernübernahme, Umgehung der SIM-Entnahme-Logik) | `DISALLOW_SIM_GLOBALLY`, API 35, nur DO oder PO eines org-eigenen Profils | ja | gering (Providerwechsel braucht Lockerung) | S | Festung | niedrig–mittel |
| N11 | **Sperrbildschirm-Benachrichtigungen ganz aus** | Stärker als `keyguard_hide_notifications` (`UNREDACTED`): Auf dem Sperrbildschirm erscheint überhaupt keine Benachrichtigung, also auch nicht, *dass* eine Bank-App oder ein Messenger meldet | Keyguard-Bit `KEYGUARD_DISABLE_SECURE_NOTIFICATIONS`, API 21, DO | ja | keins, aber Komfortverlust | S | Unterwegs (6. Keyguard-Bit, Bitfeld-Logik vorhanden) | niedrig–mittel |
| N12 | **Boot-Integritäts-Wächter (TOFU wie Auditor)** | Erkennt entsperrten Bootloader, fremdes OS oder Downgrade. Je Boot entsteht ein frischer Attestierungsschlüssel. `RootOfTrust` (`verifiedBootKey`, `deviceLocked`, `verifiedBootState`, `verifiedBootHash`) und die Patchlevel (`osPatchLevel`, `vendorPatchLevel`, `bootPatchLevel`) werden mit der bei der Einführung gespeicherten Grundlinie verglichen. Heute liest Vigil nur `verifiedBootState` als Info | Keystore-Attestierung (vorhanden), keine DPM-API | ja (TEE-Attestierung am M6 live belegt, STAND Offen 5) | keins (nur Meldung) | M | Wächter `BOOT_INTEGRITAET`, Ereignis GEFAHR bei Schlüssel- oder Lock-Wechsel | **hoch** |
| N13 | **Echtheit am PC prüfen** (Attestierung + ECDSA im Export) | Heute belegt der PC-Prüfer nur die Verkettung, nicht die Echtheit (README). Google empfiehlt, Attestierungen **nicht auf dem Gerät** zu verifizieren, weil ein kompromittiertes OS lügen kann. Dazu kommen Public Key und Attestierungskette von `vigil_protokoll_sig` in `kopf.json`. `tools/protokoll-pruefen.kts` prüft jede `sig` und die Kette gegen die Google-Wurzeln. Die Sperrliste (`attestation/status`-JSON) wird optional von Hand neben den Export gelegt, offline | X.509/ECDSA in Kotlin-Script, keine Android-API | ja | keins | M | Werkzeug + Export-Format (berührt Konzept §5c ⇒ **Nutzerentscheidung**) | **hoch** |
| N14 | **Sofortmeldung bei fremd geänderter Richtlinie** | Überschreibt das System (Advanced Protection, Rollen-Holder) eine Richtlinie oder lehnt es ein Setzen ab, meldet Android das per Callback. Heute sieht Vigil das erst im 6-h-Abgleich | `PolicyUpdateReceiver.onPolicyChanged`/`onPolicySetResult`, API 34. **Zu prüfen:** welche Richtlinien Callbacks liefern (nur die über das Coexistence-Framework gesetzten) | ja | keins | S–M | Wächter (Ergänzung `SOLL_ABGLEICH`, Ereignis `SOLL_ABWEICHUNG`) | mittel |
| N15 | **Advanced-Protection-Anzeige** | Android 16 kann einen „Erweiterten Schutz“ einschalten, der Restriktionen als System-Instanz setzt (bericht §4). Vigil zeigt den Zustand an und erklärt, warum ein Clear nicht wirkt | `AdvancedProtectionManager.isAdvancedProtectionEnabled` + Callback, **API 36**, Recht `QUERY_ADVANCED_PROTECTION_MODE` (Schutzstufe **zu prüfen**) | **nein** (erst mit Android 16 am M6) | keins | S | UI/Wächter. „Erweiterter Schutz nur Anzeige“ ist laut features.md halb fertig ⇒ hiermit echt lesen | niedrig (jetzt) |
| N16 | **Systemupdate-Hinweis** (Rest von F3) | Ein vorliegendes OTA wird gemeldet. Zusammen mit dem Patchstand wird sichtbar, dass ein Update wartet | `DeviceAdminReceiver.onSystemUpdatePending` + `getPendingSystemUpdate`, API 26, DO | ja | keins | S | Wächter `PATCHSTAND` | mittel |
| N17 | **Offline-IOC-Abgleich** (F6, neues Argument) | Seit F6 neu belegt: Es gibt eine gepflegte, freie Quelle. **AssoEchap/stalkerware-indicators** (CC BY 4.0) mit `ioc.yaml` (Paketnamen, **Signaturzertifikate**, C2-Domains) und `stalkerware.stix2` (MVT-kompatibel). Abgleich: Paketname und Zertifikat gegen App-Inventar (Signaturdigest liegt schon in `Appbindung`), Domains gegen das Netzprotokoll (dort fehlt bisher ein Auswerter). Import per Datei mit Prüfsummen-Anzeige | keine neue Android-API | ja | keins | M–L | Wächter `APP_PRUEFUNG` + Netzprotokoll-Auswerter. E-7 „kein Import“ abgrenzen ⇒ Nutzerentscheidung | mittel |
| N18 | **Mikrofon bei Sperre stumm** (F4, neues Argument) | F4 sollte Aufnahmen nur *erkennen*. Die Plattform erlaubt aber auch *Durchsetzung*: Bei Bildschirm aus oder in der Diebstahl-Sperre wird das Mikrofon global stummgeschaltet, beim Entsperren freigegeben. Ausnahme: laufender Anruf | `DISALLOW_UNMUTE_MICROPHONE`, API 21, DO global („the microphone will be muted“) | ja | gering. **Zu prüfen:** Gespräch am Sperrbildschirm annehmen, Rückkehr der Lautstärke nach Clear, Sprachassistent | M | App-Logik in der Diebstahl-Sperre oder Unterwegs, kombiniert mit F4-Erkennung | mittel |
| N19 | **Notausgang „PIN vergessen“ über Reset-Token** | Größter Aussperr-Hebel im Einzelgerät-Szenario: Ist die PIN vergessen, setzt ein Wiederherstellungscode die Bildschirmsperre zurück, ohne Werksreset. Laut Javadoc darf das Token **nie im Klartext** gespeichert werden. Deshalb wird es je Code gewrappt (Schlüssel aus Code-KDF) und im DE-Speicher abgelegt. Aktivierung erst nach `createConfirmDeviceCredentialIntent`. Gilt dann über Neustarts | `setResetPasswordToken`, `isResetPasswordTokenActive`, `resetPasswordWithToken`, API 26, DO, `FEATURE_SECURE_LOCK_SCREEN` | ja | **senkt** die Aussperrung, **erhöht** aber die Wirkung eines gestohlenen Codes: Gerätezugang statt nur Lockerung. Braucht Direct-Boot-UI vor dem Entsperren | L | Prüfstelle/Rückbau-Trio, Einführung. **Nutzerentscheidung** (Sicherheitsinvariante) | mittel |
| N20 | **Checkliste „nicht steuerbar“** (Selbstauskunft + Lesen, wo möglich) | Einige Best Practices kann ein DPC nicht setzen. Vigil führt sie als abhakbare Liste mit Erinnerung: SIM-PIN (`isIccLockEnabled` ist `@SystemApi` ⇒ nur Selbstauskunft), Theft Detection Lock, Offline Device Lock und Identity Check (Google-Dienste, keine DPM-API), Play Protect, „Passwörter anzeigen“ (`Settings.System.TEXT_SHOW_PASSWORD` öffentlich lesbar ⇒ echter Befund) | keine bzw. `Settings.System`-Lesen | ja | keins | S | UI (Einstellungen › Gerät prüfen), optional Wochenbericht | mittel |
| N21 | **Backup-Dienst als Soll** | Bei einem Device Owner ist Backup standardmäßig aus (Javadoc). Heute liest Vigil das nur (`isBackupServiceEnabled`). Daraus wird eine Soll-ID mit Rückbau. Der Tag `BACKUP_SERVICE_TOGGLED` (API 35) ist im Sicherheitsprotokoll schon bekannt und könnte WARNUNG auslösen | `setBackupServiceEnabled`, API 26, DO | ja | keins, aber Komfort-Entscheidung (Google-Backup gewollt?) | S | Alltag (bericht P-07 „Backup“) | niedrig–mittel |
| N22 | **Common-Criteria-Modus** (verworfen, neues Argument) | Früher verworfen, weil die Wirkung unbelegt war. Der AOSP-Javadoc nennt jetzt konkret: Bluetooth-Langzeitschlüssel und der WLAN-Konfigurationsspeicher werden zusätzlich per AES-GCM integritätsgeschützt. **Dagegen:** Ausschalten **löscht alle WLAN-Konfigurationen**, die Rücknahme ist also destruktiv. Samsung-spezifische CC-Extras gibt es am M6 nicht | `setCommonCriteriaModeEnabled`, API 30, DO | ja | keins, aber destruktive Rücknahme ⇒ nur mit Warnung | S | Experte (verdrängt eine ID) | niedrig |

**MTE (bericht C-06):** `setMtePolicy` gibt es ab API 34, `isMtePolicyEnforced` ab API 35. Laut Javadoc wirft der Aufruf ohne MTE-Hardware eine
`UnsupportedOperationException` und braucht einen Neustart. Der Core-M6 (QCM4490, ARMv8.2) hat kein MTE. **Empfehlung:** keine ID anlegen,
nur in der Geräteinfo „MTE: nicht unterstützt“ anzeigen.

**Bewusst nicht vorgeschlagen (Begründung):**
- `DISALLOW_MICROPHONE_TOGGLE` / `DISALLOW_CAMERA_TOGGLE`: erzwingen laut Javadoc, dass die Sensoren *eingeschaltet* bleiben, also das Gegenteil von Härtung.
- `setMaximumFailedPasswordsForWipe`, Duress-Wipe (x13a/Duress, GrapheneOS): Vigil löscht grundsätzlich nicht (SIM-Notschalter „Kein Löschen“).
- `setContentProtectionPolicy` (API 35, `@FlaggedApi`, Scam-Erkennung über Google-Dienste): Wirkung am M6 unklar ⇒ **zu prüfen**, zurzeit kein Vorschlag.
- `DISALLOW_OUTGOING_BEAM`: Android Beam gibt es seit Android 10 nicht mehr, die Restriktion bliebe wirkungslos.
- `setConfiguredNetworksLockdownState`: betrifft nur vom Admin angelegte WLANs, und Vigil legt keine an.
- `setRecommendedGlobalProxy`, `setPreferentialNetworkServiceConfigs`: brauchen einen Proxy oder Netzbetreiber-Slice, also Netz bzw. Server.
- `DISALLOW_TASK_CONTINUITY_HANDOFF` (API 37): am M6 frühestens mit Android 17.
- DO-Teilung à la Dhizuku: schwächt die DO-Grenze.

**Nicht neu, nur Erinnerung aus `bericht.md`:** W-12 (`adb_wifi_enabled` ist nicht öffentlich lesbar, `Settings.Global.ADB_ENABLED` und
`DEVELOPMENT_SETTINGS_ENABLED` sind es), Konten-Sperre `DISALLOW_MODIFY_ACCOUNTS` / `setAccountManagementDisabled` (P-07; Wechselwirkung mit
`frp_policy` und Wächter `KONTEN`, Aussperrgefahr bei FRP-Kontowechsel), F8 Credential Manager.

---

## B. Best-Practice-Abgleich

| Empfehlung (Quelle) | Vigil | Vorschlag |
|---|---|---|
| Sicheres Sperrverfahren, Komplexität (CIS 1.x, utexas #9/#10) | vorhanden (`required_password_complexity`, `strong_auth_timeout`) | – |
| Auto-Sperre/Timeout (CIS, utexas #11) | vorhanden (`max_time_to_lock`) | – |
| „Passwörter anzeigen“ aus (CIS 1.8 L2, utexas #12) | fehlt | N20: `TEXT_SHOW_PASSWORD` lesen und melden |
| Entwickleroptionen aus (CIS 1.9 L1, utexas #5) | teilweise (`debugging`, Wächter `ADB`) | `DEVELOPMENT_SETTINGS_ENABLED` als Befund lesen (W-12) |
| Smart Lock aus (CIS 1.12 L2) | vorhanden (F2 `trust_agents_disabled`) | – |
| SIM-PIN an (CIS 1.13 L2) | fehlt (nicht lesbar, `@SystemApi`) | N20: Selbstauskunft + Erinnerung |
| Löschen nach Fehlversuchen (utexas #13) | bewusst anders (Neustart/BFU statt Löschen) | beibehalten, Begründung in der Doku |
| Keine Fremdquellen (utexas #3, BSI „Apps nur aus vertrauenswürdigen Quellen“) | vorhanden (`unknown_sources`, `install_apps`) | – |
| Rechte prüfen, auch nach Updates (BSI „Sicherheit bei Apps“) | vorhanden (`permission_guard`, App-Prüfung `NEUE_RECHTE`) | – |
| Funk aus, wenn ungenutzt (BSI, utexas #19, GrapheneOS) | vorhanden (Funk-Auto-Aus, Diebstahl-Sperre) | N7 NFC/Wi-Fi Direct/UWB ergänzen |
| Updates zeitnah (BSI, CIS) | teilweise (Patchstand-Wächter, `system_updates`) | N16 OTA-Hinweis |
| Verschlüsselung (utexas #4, MDFPP) | implizit (FBE ab Android 10 Pflicht) | in N20 nur anzeigen (`getStorageEncryptionStatus`) |
| Attestierung extern verifizieren, Sperrliste prüfen (Google Key-Attestation-Doku) | teilweise (auf dem Gerät, Wurzeln gepinnt, ohne Sperrliste) | N13 PC-Prüfung, N12 TOFU |
| Bootloader gesperrt / Verified Boot (GrapheneOS Auditor, MDFPP) | teilweise (`verifiedBootState` nur Info) | N12 |
| USB bei Sperre (GrapheneOS USB-C-Kontrolle) | vorhanden (`usb_data_signaling`, Forensik-Neustart) | – |
| Auto-Neustart bei Sperre (GrapheneOS) | vorhanden (`inactivity_reboot`, `daily_reboot`) | – |
| 2G aus, WEP verhindern (Advanced Protection, GrapheneOS LTE-only) | vorhanden (`cellular_2g`, `wifi_min_security`) | – |
| Sideloading-Sperre, Play Protect (Advanced Protection) | teilweise (Sideloading ja, Play Protect F7 offen) | N20 Selbstauskunft statt Wächter |
| Bildschirminhalt schützen (OWASP MASVS-PLATFORM/STORAGE-2; Javadoc `setScreenCaptureDisabled`) | App: `FLAG_SECURE` überall; Gerät: fehlt | N5, N6 |
| Sensible Daten sicher speichern (MASVS-STORAGE-1) | vorhanden (Keystore TEE, Prüfwerte statt Klartext, `allowBackup=false`) | – |
| Integrität/Manipulation der App (MASVS-RESILIENCE-1/2) | vorhanden (Signatur-Selbstprüfung, R8, Release-Fingerabdruck) | Release-Schlüssel E-9 klären (STAND Offen 17) |
| Kein Netzcode / minimale Angriffsfläche (MASVS-NETWORK) | vorhanden (Konsist-Regel) | N4 delegiert Netzkontrolle ohne eigenen Netzcode |
| Backup-/Export-Sicherheit | teilweise: signierter Export ohne Verschlüsselung (bewusst, Offline-Prüfer); Backup-Dienst nur gelesen | N21 Backup-Soll; Export-Verschlüsselung bleibt verworfen |
| Nutzer verständlich informieren, warum gesperrt (Android-Enterprise-Muster „Support message“) | fehlt | N1 |
| Standard-Apps nicht änderbar (AMAPI/Android 14) | Wächter vorhanden, Sperre fehlt | N2 |
| Private Space / Zusatzprofile sperren (AMAPI `privateSpacePolicy`) | vorhanden (C-06 an `add_user`) | – |
| VPN erzwingen/sperren (AMAPI `alwaysOnVpnPackage`, MDFPP-VPN-Modul) | fehlt | N3, N4 |

Hinweis: Die CIS-Nummern stammen aus Inhaltsverzeichnissen v1.2–v1.5 (Spiegelseiten). Die aktuelle v1.6.0 (Okt. 2025) liegt nur bei CIS, die Level sind **zu prüfen**.
BSI SYS.3.2.4 (Android) war per Web nicht im Wortlaut erreichbar, also ebenfalls **zu prüfen** im Kompendium.

---

## C. Vergleich mit ähnlichen Apps/Projekten

| Projekt | Was es besser/anders macht | Übernehmbare Idee |
|---|---|---|
| [OwnDroid](https://github.com/BinTianqi/OwnDroid) | Breite DPM-Werkzeugkiste (Nutzerverwaltung, Passwort-Reset, WLAN, Netzlog), Aktivierung auch über Shizuku/Dhizuku | Passwort-Reset ⇒ N19 als sicherer Notausgang statt Rohfunktion |
| [MDPC](https://github.com/MrRare2/MDPC) (OwnDroid-Fork) | Common-Criteria-Modus, MTE, Always-on-VPN, Hardware-Monitor | N4, N22. MTE am M6 sinnlos. Hardware-Monitor ohne Sicherheitswert |
| [GrapheneOS](https://grapheneos.org/features) | USB-C-Sperre, Auto-Reboot, Duress-PIN, Netz- und Sensorrecht je App, NFC/UWB standardmäßig aus, Funk-Timeouts | N7 (NFC/UWB). Netz je App nur indirekt über N4. Duress verworfen |
| [GrapheneOS Auditor](https://github.com/GrapheneOS/Auditor) | Hardware-Attestierung mit Pairing (TOFU, Key-Pinning) zwischen zwei Geräten | N12 (TOFU-Grundlinie), N13 (Prüfung außerhalb des Geräts) |
| [Hail](https://github.com/aistra0528/Hail) | Einfrieren in drei Intensitäten (deaktivieren/verbergen/aussetzen), Arbeitsmodi DO/Dhizuku/Shizuku | Pausieren ist da. Intensitätsstufen bleiben verworfen (Verbergen) |
| [Shelter](https://f-droid.org/packages/net.typeblog.shelter/) / [Island](https://island.oasisfeng.com/) / [Insular](https://gitlab.com/secure-system/Insular) | Isolation über Arbeitsprofil, Einfrieren auf Abruf | Für Vigil nicht passend: DO plus eigenes Profil kollidiert mit `add_user`/C-06. Nur als Doku-Hinweis |
| [Dhizuku](https://github.com/iamr0s/Dhizuku) | Teilt DO-Rechte mit anderen Apps | Nicht übernehmen (schwächt die DO-Grenze). Optional: Wächter-Hinweis, falls Dhizuku-API-Pakete installiert sind (**zu prüfen**, ob sinnvoll) |
| [x13a/Wasted](https://github.com/x13a/Wasted) / [x13a/Duress](https://github.com/x13a/Duress) | Panik-Trigger (Kachel, Shortcut, USB bei Sperre, Fake-App), Duress-Passwort per Bedienungshilfe | Panik-Kachel ⇒ „Sofort sperren + BFU-Neustart“ (vorhanden über Kacheln/Reaktionen). Löschen verworfen. Beide Projekte vermutlich unbetreut |
| [Hypatia](https://github.com/Divested-Mobile/Hypatia) | Offline-Malware-Scan mit Signaturdatenbanken (Bloom-Filter, u. a. Amnesty-IOCs) | N17: lokale Liste, nur Paket- und Zertifikatsabgleich, kein Dateiscan |
| [AssoEchap/stalkerware-indicators](https://github.com/AssoEchap/stalkerware-indicators) | Gepflegte Stalkerware-IOCs: Pakete, Zertifikate, Domains, STIX2 | N17 (Datenquelle, CC BY 4.0) |
| [MVT](https://github.com/mvt-project/mvt) (Amnesty) | Forensik-Abgleich gegen STIX2-IOCs am PC | STIX2 als Importformat für N17. Sicherheitsprotokoll-Export für MVT-Analyse lesbar machen (**zu prüfen**) |
| [RethinkDNS](https://github.com/celzero/rethink-app) | Firewall je App, DNS-Filter, ohne Root (lokales VPN) | N4: Vigil erzwingt Rethink per Always-on + Lockdown |
| [Headwind MDM](https://github.com/h-mdm/hmdm-android) | Kiosk-Launcher mit Mehr-App-Kiosk, Server-Steuerung | Mehr-App-Kiosk (schon als „fehlend“ notiert). Server-Teil nicht übertragbar |
| [TestDPC](https://github.com/googlesamples/android-testdpc) | Referenz für alle DPM-Aufrufe | Vorlage für N1 (Support-Meldungen) und N19 (Reset-Token-Ablauf) |
| Android Management API ([Policy-Referenz](https://developers.google.com/android/management/reference/rest/v1/enterprises.policies)) | Felder `deviceConnectivityManagement` (USB, WLAN, Wi-Fi Direct, Tethering), `privateSpacePolicy`, `alwaysOnVpnPackage` | Gruppierung „Konnektivität“ für N7/N8 in der UI |
| Android-Diebstahlschutz ([Google-Blog](https://security.googleblog.com/2024/10/android-theft-protection.html)) | Theft Detection Lock, Offline Device Lock (Google-Dienste, Netz) | Kein DPM-Hebel. Vigil hat die Offline-Varianten (Diebstahl-Sperre, OFFLINE). Nur N20-Checkliste |
| Samsung Knox (CC-Modus, nur Ideenquelle) | CC-Modus blockiert u. a. den Download-Modus, verlangt signierte FOTA | Am M6 nicht umsetzbar. AOSP-Teil siehe N22 |

---

## D. Quellen

**Lokal (maßgeblich für API-Level und Aufrufer):**
- `~/Android/Sdk/platforms/android-37.0/data/api-versions.xml`
- `~/Android/Sdk/sources/android-37.0/android/app/admin/DevicePolicyManager.java`, `PolicyUpdateReceiver.java`;
  `android/os/UserManager.java`; `android/security/advancedprotection/AdvancedProtectionManager.java`;
  `android/telephony/TelephonyManager.java` (`isIccLockEnabled` = `@SystemApi`)

**Web:**
- https://developer.android.com/reference/android/app/admin/DevicePolicyManager
- https://developer.android.com/sdk/api_diff/35/changes/android.app.admin.DevicePolicyManager
- https://developer.android.com/privacy-and-security/security-key-attestation
- https://developers.google.com/android/management/reference/rest/v1/enterprises.policies
- https://support.google.com/work/android/answer/15528640 (Android 15 für Enterprise)
- https://bayton.org/android/android-16-enterprise-features/
- https://bayton.org/android/android-enterprise-faq/what-is-advanced-protection-mode/
- https://www.androidauthority.com/android-16-advanced-protection-mode-security-features-apk-teardown-3545203/
- https://security.googleblog.com/2024/10/android-theft-protection.html
- https://grapheneos.org/features
- https://github.com/GrapheneOS/Auditor
- https://github.com/BinTianqi/OwnDroid
- https://github.com/MrRare2/MDPC
- https://github.com/iamr0s/Dhizuku
- https://github.com/aistra0528/Hail
- https://f-droid.org/packages/net.typeblog.shelter/
- https://island.oasisfeng.com/
- https://gitlab.com/secure-system/Insular
- https://github.com/x13a/Wasted
- https://github.com/x13a/Duress
- https://github.com/Divested-Mobile/Hypatia
- https://github.com/AssoEchap/stalkerware-indicators
- https://github.com/mvt-project/mvt · https://docs.mvt.re/en/latest/iocs/
- https://github.com/celzero/rethink-app
- https://github.com/h-mdm/hmdm-android · https://github.com/h-mdm/hmdm-server
- https://github.com/googlesamples/android-testdpc
- https://www.cisecurity.org/benchmark/google_android · https://www.cisecurity.org/insights/blog/cis-benchmarks-monthly-update-october-2025
- https://paper.bobylive.com/Security/CIS/CIS_Google_Android_Benchmark_v1_2_0.pdf (Spiegel, inoffiziell)
- https://security.utexas.edu/handheld-hardening-checklists/android (als veraltet markiert)
- https://www.bsi.bund.de/DE/Themen/Verbraucherinnen-und-Verbraucher/Informationen-und-Empfehlungen/Cyber-Sicherheitsempfehlungen/Basisschutz-fuer-Computer-Mobilgeraete/Schutz-fuer-Mobilgeraete/Sicherheit-bei-Apps/sicherheit-bei-apps_node.html
- https://bsi.bund.de/EN/Themen/Oeffentliche-Verwaltung/Mindeststandards/Mobile_Device_Management/Mobile_Device_Management.html
- https://www.commoncriteriaportal.org/files/ppfiles/PP_MD_V1.0.pdf · https://docs.samsungknox.com/admin/fundamentals/whitepaper/samsung-knox-for-android/appendix/common-criteria-mode
- https://opensecurityarchitecture.org/frameworks/owasp-masvs-v2/controls
- https://www.newmobile.com/global/Crosscall-Core-M6/Specifications (SoC QCM4490)

---

## Empfohlene Reihenfolge (Vorschlag)

1. **Schnell und risikoarm (S):** N1 Support-Meldung, N2 Standard-Apps, N3 VPN-Sperre, N6 KI-/Assist-Sperre, N16 OTA-Hinweis
2. **Integrität (M):** N12 Boot-TOFU-Wächter, danach N13 PC-Echtheitsprüfung (Entscheidung zu Konzept §5c nötig)
3. **Funk/Unterwegs:** N7, N8, N5, N11 (Gerätetest NFC-Flag am M6 vorher)
4. **Entscheidungen nötig:** N4 Always-on-VPN, N17 IOC-Import (E-7), N18 Mikrofon, N19 Reset-Token, N21 Backup, N22 CC-Modus
5. **Nach Android 16 am M6:** N15 Advanced Protection

---

## E. Umsetzungsstand (16.10.2026)

| # | Stand | Hinweis |
|---|---|---|
| N1 | umgesetzt | `geraet/Supportmeldung`, `app/Supportdienst`, Boot-Schritt, Signal `SPRACHE` |
| N2, N3, N9, N10 | umgesetzt | Festung-IDs `default_apps_locked`, `vpn_config_locked`, `network_reset_locked`, `sim_globally_locked` |
| N5, N7, N8, N11 | umgesetzt | Unterwegs-IDs `screen_capture_disabled`, `nearfield_radio_disabled`, `add_wifi_config_locked`, `keyguard_secure_notifications_disabled` |
| N6, N21 | umgesetzt | Alltag-IDs `content_capture_disabled`, `backup_service_disabled` |
| N12 | umgesetzt | Wächter `BOOT_INTEGRITAET`, Grundlinie `waechter/bootgrundlinie.json`, kurzlebiger Schlüssel `vigil_boot_attest` |
| N13 | umgesetzt | `schluessel.json` im Export, `tools/protokoll-pruefen` prüft Kette + alle `sig`; Exit 5 UNBELEGT |
| N14 | umgesetzt | `RichtlinienEmpfaenger` (PolicyUpdateReceiver), Zustandszeile + Soll-Abgleich |
| N16 | umgesetzt | Patchstand-Wächter: `onSystemUpdatePending` + `getPendingSystemUpdate`, WARNUNG nach 30 Tagen |
| N18 | umgesetzt | Automatik-Wert `mikrofonBeiSperre`, Signal `AUDIOMODUS`, Anruf-Ausnahme |
| N20 | umgesetzt | Seite „Gerät prüfen“, `checkliste.json`, Befunde `TEXT_SHOW_PASSWORD`/Entwickleroptionen |
| MTE | umgesetzt (Anzeige) | Info › Betrieb, nur lesend |
| N4 | offen | braucht eine VPN-App und Entscheidung (Experte voll) |
| N15 | offen | API 36 – am Core-M6 erst mit Android 16 |
| N17 | offen | E-7 „kein Import“ – Nutzerentscheidung |
| N19 | offen | Sicherheitsinvariante (gestohlener Code ⇒ Gerätezugang) – Nutzerentscheidung |
| N22 | offen | Rücknahme löscht alle WLAN-Profile – Nutzerentscheidung |

Emulatortest 16.10.2026 (1 Kern/4 GB, API 35, Debug + r8test) grün, Bericht `docs/GERAETETEST-EMULATOR-2026-10-16.md`: belegt N1, N2–N11/N21, N13 (UNBELEGT bei Software-Attestierung), N18, N20, MTE-Anzeige; N12 fällt am Emulator fail-closed aus, N14-Boot-Rückrufe gehen vor der Nutzerentsperrung verloren (Befund B-1), N16 nur Tests. Am Core-M6 gar nicht geprüft (Liste „Nur am Gerät prüfbar“ je Punkt im CHANGELOG-Kontext).


### Feature-Runde 2 (Vorschläge 1, 3, 4, 5, 6, 7, 8, 10, 11 der Liste vom 16.10.2026 + B-1, B-3 + System-Apps pausierbar)

Details `CHANGELOG.md` „Unveröffentlicht nach 0.9.8“, Testschritte `docs/changelog-teile/<name>.md` Abschnitt 3,
offene Entscheidungen `docs/changelog-teile/ENTSCHEIDUNGEN.md`. Ereignisarten jetzt 34.

| Funktion | Branch | Stand | Hinweis |
|---|---|---|---|
| Installer-Herkunft | `f/waechter` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | Wächter `INSTALLER_HERKUNFT`, Ereignisart `INSTALLER_AUFFAELLIG` |
| Bluetooth-Kopplung | `f/waechter` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | Wächter `BLUETOOTH_KOPPLUNG`, nur gesalzene Prüfwerte; echte Kopplung nur am Core-M6 |
| Tracker-Scan | `f/waechter` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | Wächter `TRACKER_SCAN`, eigene Liste mit 97 Signaturen, Ereignisart `TRACKER_NEU` |
| Kamera bei Sperre | `f/automatik` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | `Einstellwerte.kameraBeiSperre`, `camera_dpm` als Laufzeitziel |
| Mobilfunkdaten je App | `f/proapp` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | `setMeteredDataDisabledPackages` |
| Browser härten | `f/proapp` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | festes Chromium-Policy-Profil, `setApplicationRestrictions` |
| System-Apps pausierbar | `f/proapp` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | Filter „System“, L3-Schutzliste unverändert, kein Rechte-Verweigern |
| Netzverkehr (Domains je App) | `f/auswerter` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | aus Netzprotokoll #58, 30 Tage (Vorschlag E-14a offen) |
| Entsperr-Chronik | `f/auswerter` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | aus Sicherheitsprotokoll #9 |
| Leihnutzer | `f/nutzer` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | ephemerer Nebennutzer mit PIN, Ereignisart `LEIHNUTZER` |
| B-1 N14 Direct Boot | `f/automatik` | umgesetzt, Emulatortest 16.10.2026 grün (RUNDE2) | `RichtlinienEmpfaenger` directBootAware, DE-Puffer |
| B-3 Übersetzung | `f/nutzer` | umgesetzt (Branch gemergt, teilweise), Emulatortest offen | Startseite und Export-Seite; Restliste in `docs/changelog-teile/nutzer.md` §6 |
