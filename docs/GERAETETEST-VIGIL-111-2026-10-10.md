# Emulatortest Vigil 0.9.4 – E-111 Prüfmechanismus Privates DNS am 10.10.2026 – GRÜN, ein wichtiger Befund (behoben: `INTERNET`-Recht), kein ANR, kein Absturz

Ziel: E-111 live belegen – der Prüfmechanismus für `private_dns_enforced` (E-43 Wert `dnsHost`):
Anbieterliste + eigene Adresse in der UI, Setzzeit-Prüfung der DPM-API, DNS-Wächter #68
(Watchdog-Rollback bei nicht validierendem Netz, Loop-Schutz). Gerät: `emulator-5556` (AVD
`vigil-api35`, Android 15 / API 35 `google_apis` x86_64, headless, laufend; Vigil 0.9.3 vc 16 war
installiert und Device Owner, App-PIN [Test-PIN], Einführung abgeschlossen, Stufe ALLTAG). HEAD
`8d12be2` (Arbeitsbaum mit den E-111-Änderungen). Gebaut mit `./gradlew :app:assembleDebug`
(grün, nach der Manifest-Änderung, Commit `8d12be2`, Arbeitsbaum mit Änderungen); die APK stammt
aus diesem Lauf:

| Datei | SHA-256 | Paket / versionCode |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | `18555a893012b1873a2b138616028238124cfa81fee77a6915634307b81f6d57` | `de.ble1st.vigil` **17** / `0.9.4` (debug-signiert) |

`aapt dump badging`: `package: name='de.ble1st.vigil' versionCode='17' versionName='0.9.4'`.
`aapt dump permissions`: enthält jetzt `android.permission.INTERNET` (Befund B1, siehe unten).

Verbote nicht berührt: kein `pm uninstall/clear`, kein `rm`, kein `locksettings`, kein Werksreset,
kein `git stash`, kein `dpm` außer über die Debug-Receiver (`AenderungDebugReceiver setzen`) und
`tools/emulator.sh provisionieren` (nicht nötig – DO blieb bei `install -r` erhalten), kein Zugriff
auf `~/.vigil-keys`, nichts an Warden, keine `sudo`-/iptables-Regeln auf der Workstation.
**Test-Aktionen im Emulator-Gast (root, reversibel, nach dem Test zurückgesetzt):** zwei
`iptables -A OUTPUT … -j DROP`-Regeln auf `9.9.9.9:853` und `149.112.112.112:853` (nach dem Test
mit `iptables -D` entfernt, `iptables -L OUTPUT | grep -c DROP` = 0), `svc wifi disable/enable`
(Netz neu evaluieren), `svc data disable`/`enable` (aktives Netz auf WLAN zwingen), und die
Merker-Datei `files/zustand/geraetemerker.json` per `printf` überschrieben (Zeitstempel des
Rollback-Merkers auf `1` gesetzt = abgelaufen; **kein** `rm`).

Debug-Abkürzungen: `S=adb -s emulator-5556 shell`, `W=… .debug.WaechterDebugReceiver --es befehl`,
`L=… .debug.LaufzeitDebugReceiver --es befehl`, `O=… .debug.OberflaecheDebugReceiver --es befehl`,
`A=… .debug.AenderungDebugReceiver --es befehl`. vor den UI-Dumps `${O} bildschirmschutz --ez an
false` (FLAG_SECURE global aus, am Ende wieder `--ez an true`), Bedienung per `uiautomator dump` +
`input tap`; PIN-Dialog per Ziffernblock (PIN [Test-PIN]).

## Ergebnis je Prüfung

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Install + Device Owner erhalten | grün | `adb install -r app-debug.apk`: Success (0.9.3 vc 16 → 0.9.4 vc 17, gleiche Debug-Signatur); `dumpsys device_policy`: `admin=ComponentInfo{de.ble1st.vigil/de.ble1st.vigil.VigilDeviceAdminReceiver}`; App-Daten (zustand/) erhalten |
| App startet, kein Absturz | grün | `logcat -d`: 0× „FATAL EXCEPTION“, 0× `AndroidRuntime` aus dem Vigil-Prozess (die Zeilen im Puffer stammen vom `uiautomator dump`-eigenen VM); Prozess lebt: `ps -A` zeigt `de.ble1st.vigil` |
| ANR-Nachweis | grün | `logcat -d \| grep -ciE "ANR in de.ble1st.vigil"` = 0; `logcat -d -b crash` = 0 Zeilen |
| UI: Anbieterliste im DNS-Dialog | grün | Werte-Seite → „Private DNS provider“: Dialog-Dump zeigt 6 Radio-Zeilen – Quad9 (dns.quad9.net), Cloudflare (1dot1dot1dot1.cloudflare-dns.com), Google (dns.google), AdGuard (dns.adguard-dns.com), Mullvad (dns.mullvad.net), NextDNS (dns.nextdns.io) – plus „Custom address“ (Test-Tag `wert_dns_eigene`), Hinweistext „After applying, Vigil checks whether the network works with …“, „Cancel“ / „Apply (with PIN)“ |
| UI: Eigene Adresse + ungültig-Bogus-Host (Setzzeit-Prüfung) | grün | „Custom address“ angetippt ⇒ Feld mit aktuellem Wert; geleert, `dns.invalid` eingegeben (Format-Gate passiert: `hostGueltig` ist rein formal) ⇒ „Apply (with PIN)“ aktiv ⇒ PIN [Test-PIN] ⇒ DPM lehnt ab: `NetworkUtils: TLS handshake to dns.invalid failed.` (Auflösung schlägt fehl); Gerät **unverändert** (`private_dns_mode=hostname`, `private_dns_specifier=dns.quad9.net`); Protokoll n=40 SICHERHEIT „Maßnahmenwerte geändert“, n=41 VORGANG AUSFUEHREN, n=42 SCHRITT FEHLER (`sollOffen=true`); Werte-Seite zeigt „dns.invalid · Policy on“ + Snackbar „Value saved.“ |
| Quad9 gesetzt (Soll-Abgleich nach Installation) | grün | Protokoll n=32 SCHRITT ABGLEICH `GESETZT … private_dns_enforced an=true`; `NetworkUtils: TLS handshake to dns.quad9.net succeeded.`; `settings get global private_dns_mode` = `hostname`, `private_dns_specifier` = `dns.quad9.net`; n=33 SOLL_ABWEICHUNG „repariert“, n=37/38 KENNUNG_GEAENDERT (nicht gesetzt → fester Anbieter; keiner → dns.quad9.net) |
| Quad9 gesetzt über die UI (Radio) | grün | Dialog → Quad9-Zeile angetippt (Radio `checked=true` auf der Zeile, Feld verschwindet – `eigene=false`) → „Apply (with PIN)“ → PIN [Test-PIN] → Protokoll n=43 SICHERHEIT, n=44 VORGANG NICHTS_ZU_TUN (Gerät schon korrekt); Wert gespeichert dns.invalid → dns.quad9.net |
| Watchdog: Netz validiert | grün | `${W} dns_jetzt` ⇒ `dns_jetzt: Netz validiert (Privates DNS dns.quad9.net)`; `dumpsys connectivity`: `UsePrivateDns: true PrivateDnsServerName: dns.quad9.net ValidatedPrivateDnsAddresses: [149.112.112.112]` (WLAN) und `[9.9.9.9]` (Mobil) |
| Watchdog: Rollback nach DoT-Sperre | grün | iptables DROP `9.9.9.9:853` + `149.112.112.112:853` (Gast, root; Zähler steigen), `svc wifi disable/enable` (WLAN evaluiert neu: CONNECTED **ohne** VALIDATED), `svc data disable` (aktives Netz = WLAN; Mobilfunk hielt ein stale VALIDATED – Befund B3) ⇒ `${W} dns_jetzt`: `dns_jetzt: Netz nicht validiert – Nachmessung läuft` (DNS_KAPUTT) ⇒ Nachmessung nach 30 s ⇒ **automatisches Zurücksetzen**: `private_dns_mode=opportunistic`, `private_dns_specifier=null`; Merker-Datei: `{"ids":["dns_rollback:dns.quad9.net:1791719493007","failed_attempts_guard","lockscreen_lockdown","usb_autolock_on_screen_off"],"v":1}` (andere Einträge erhalten); Protokoll n=45 WÄCHTER ZUSTAND „Privates DNS „dns.quad9.net“ zurückgesetzt – das Netz validierte nicht (früherer Zustand wiederhergestellt)“, n=46/47 KENNUNG_GEAENDERT (fester Anbieter → automatisch; dns.quad9.net → keiner); WARNUNG-Benachrichtigung: Titel „Privates DNS zurückgesetzt“, Text „Der Anbieter „dns.quad9.net“ ließ das Netz nicht validieren. Vigil hat den früheren Zustand wiederhergestellt; ein erneutes Setzen ist 24 h gesperrt.“, Aktion „Ansehen“ (Deep-Link Wächter/DNS_GESUNDHEIT); `${W} dns_jetzt` danach: „kein strenger Anbieter gesetzt“ |
| Recovery nach dem Rollback | grün | von allein: `NetworkMonitor/102: PROBE_DNS connectivitycheck.gstatic.com … OK` (13:51:35, nach dem Rollback, Sperre noch aktiv – nur 853 war gesperrt); `dumpsys connectivity`: WLAN wieder VALIDATED |
| Loop-Schutz: fristnahes erneutes Setzen verweigert | grün | `${A} setzen --es id private_dns_enforced --ez ziel true --ez bestaetigen true` (Merker frisch, 24 h) ⇒ `abbruch=Setzen fehlgeschlagen … schritte=[private_dns_enforced an FEHLER ist=null]`, `ruecklesen: ist=false … offen=true`; Modus unverändert `opportunistic`; **kein** `TLS handshake`-Eintrag um 13:52:53 – der Guard (`dnsZuletztZurueckgesetzt`) greift **vor** der DPM-Probe; Protokoll n=48 VORGANG AUSFUEHREN, n=49 SCHRITT FEHLER |
| Loop-Schutz: nach Merker-Ablauf wieder erlaubt | grün | Merker-Zeitstempel per `printf` auf `1` gesetzt (abgelaufen, > 24 h) ⇒ `${A} setzen … ziel true` ⇒ `schritte=[private_dns_enforced an GESETZT ist=true]`, `ruecklesen: ist=true offen=false`; `TLS handshake to dns.quad9.net succeeded`; 60 s Gnadenfrist ⇒ `${W} dns_jetzt`: „Netz validiert (Privates DNS dns.quad9.net)“; Merker-Datei danach: `dns_rollback`-Eintrag **entfernt** (`rollbackMerkerWeg` – Netz wieder da), nur die 3 Katalog-IDs übrig |
| Wächter-Seite: DNS_GESUNDHEIT sichtbar | grün | Wächter-Seite → Abschnitt „Routines“: „Private DNS“ – „State: runs on schedule“ (ohne Grundlinie, wie verdrahtet), „Check: last 11.10.2026 13:55 · last succes…“ |
| Wächter-Gesundheit | grün | `${L} gesundheit` ⇒ `gesundheit DNS_GESUNDHEIT letzterLauf=2026-10-11T11:55:14.712Z letzterErfolg=2026-10-11T11:55:14.712Z ausfall=- seit=- gemeldet=-` |
| Aufräumen (Endzustand) | grün | `${A} setzen … --ez ziel false` ⇒ `schritte=[private_dns_enforced aus GESETZT ist=false]`, Modus `opportunistic`/Specifier `null` (Soll ohne `private_dns_enforced`); iptables-Regeln entfernt (0 DROP); `svc data enable`; `${O} bildschirmschutz --ez an true`; Startseite: „Open deviations: none“; `dns_jetzt`: „kein strenger Anbieter gesetzt“ |

## Befunde

- **B1 – wichtig, behoben: `INTERNET`-Recht nötig.** Der erste Setzversuch (vor dem Fix)
  schlug fehl: `NetworkUtils: TLS handshake to dns.quad9.net failed. java.net.SocketException:
  socket failed: EPERM (Operation not permitted)` – `DevicePolicyManager
  .setGlobalPrivateDnsModeSpecifiedHost` prüft den Anbieter **im App-Prozess**
  (`PrivateDnsConnectivityChecker.canConnectToPrivateDnsServer`, TLS-Handshake auf 853; Stack
  `AndroidDpmZugriff.dnsHostSetzen` → `DevicePolicyManager.setGlobalPrivateDnsModeSpecifiedHost`
  → `PrivateDnsConnectivityChecker`), und Vigil deklarierte kein `INTERNET`. Ohne das Recht
  scheitert das Socket mit EPERM und das Setzen ist **nie** erfolgreich – `private_dns_enforced`
  war damit faktisch unwirksam (0.9.3 hatte denselben `check(code == NO_ERROR)`). Gegenprobe:
  vom Emulator aus (`nc -z 9.9.9.9 853`, Shell-UID) ist der Port offen, Netz validiert, DNS
  löst auf – nur der App fehlte das Recht. **Fix:** `android.permission.INTERNET` in
  `geraet/src/main/AndroidManifest.xml` deklariert (Vigil-eigener Code baut weiterhin **keine**
  Verbindung auf – keine HTTP-Clients, die Wächter lesen nur Zustand; das Recht dient
  ausschließlich der DPM-Prüfung). Danach: `TLS handshake to dns.quad9.net succeeded` und alle
  Setz-Vorgänge laufen. Privacy-Folge: Android-17-Checkliste in `docs/STAND.md` (CT-default-on
  und LAN-Pflicht) von „N/A“ auf „betrifft Vigil potenziell“ aktualisiert. **Gesamt-EPERM im
  Log: 1** (nur der Vor-Fix-Versuch).
- **B2 – DPM-Setzzeit-Prüfung ist stärker als angenommen:** nicht nur Namensauflösung, sondern
  ein vollständiger DoT-TLS-Handshake gegen den Anbieter (`PrivateDnsConnectivityChecker`). Ein
  Host, der auflöst, aber kein DoT auf 853 anbietet, wird ebenfalls abgelehnt
  (`PRIVATE_DNS_SET_ERROR_HOST_NOT_SERVING` ⇒ nichts gesetzt). STAND.md entsprechend präzisiert.
- **B3 – Emulator-Netz: stale VALIDATED auf dem Mobilfunk.** Nach dem WLAN-Toggle wurde das
  Mobilfunknetz (mit noch gültigem VALIDATED von vor der Sperre) zum aktiven Netz; der Wächter
  liest das **aktive** Netz und meldete daher zunächst „validiert“. Erst `svc data disable`
  (aktives Netz = unvalidiertes WLAN) ergab DNS_KAPUTT. Kein Code-Befund – der Wächter liest
  korrekt das aktive Netz; für den Test musste das stale Netz ausgeschlossen werden.
- **B4 – Bedienung: Soft-Tastatur überdeckt „Apply“.** Im DNS-Dialog liegt die Tastatur über dem
  „Apply (with PIN)“-Button; ein Tap landet auf einer Taste (einmal „u“ ins Feld getippt).
  Workaround: Feld tippen → Inhalt löschen/neu eingeben → `KEYCODE_BACK` (Tastatur zu, Dialog
  bleibt) → „Apply“ tippen. Reiner Test-Bedienbefund, kein App-Fehler (das Dialog-Layout ist
  `verticalScroll`, der Button rutscht bei offener Tastatur unter die Tastatur).
- **B5 – Test-Werkzeuge im Gast:** `iptables` (root), `svc wifi`, `svc data` und das Überschreiben
  der Merker-Datei (per `printf`, kein `rm`) sind Emulator-Test-Aktionen; alle reversibel und
  nach dem Test zurückgesetzt (Regeln entfernt, Daten wieder an, Merker nach Validierung vom
  Wächter selbst entfernt, Richtlinie ausgeschaltet, Bildschirmschutz wieder an).

## Abgrenzung

Kein vollständiger Kartensatz – dieser Lauf prüft gezielt E-111 (Anbieterliste, eigene Adresse,
Setzzeit-Prüfung, Watchdog-Rollback, Loop-Schutz, Wächter-Seite) auf dem Emulator; die übrige
App-Logik ist durch `GERAETETEST-VIGIL-081-2026-10-08` (0.8.1), den Core-M6-Live-Test (0.9.2) und
`GERAETETEST-VIGIL-R8TEST-092-2026-10-10.md` (0.9.2) belegt. `tools/pruefen.sh` (spotlessCheck,
testDebugUnitTest inkl. `DnswaechterTest` 9/0, `MassnahmenTest` 20/0, `ModellTest` 8/0,
`WerteDnsTest` 4/0, lintDebug, detekt, assembleDebug, assembleUpdateProbe, assembleR8test,
pruefeR8test) wurde nach der Manifest-Änderung erneut ausgeführt (grün, siehe Commit).
