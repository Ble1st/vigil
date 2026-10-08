package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe

/**
 * Die Tags des Android-Sicherheitsprotokolls (`android.app.admin.SecurityLog.TAG_*`, compileSdk 37) mit dem
 * Anzeigenamen aus Warden (`data/SecurityLogStore.kt` `TAG_NAMES`, 46 Zeilen, 1:1 übernommen). [nummer] ist der
 * Zahlenwert der Konstante – `:kern` kennt kein Android; `:waechter` prüft die Zahlen gegen das SDK
 * (`SicherheitstagSdkTest`). Gespeichert wird die Nummer, nicht der Name.
 */
enum class Sicherheitstag(val nummer: Int, val titel: String) {
    ADB_SHELL_INTERACTIVE(210001, "Interaktive ADB-Shell gestartet"),
    ADB_SHELL_CMD(210002, "ADB-Shell-Befehl ausgeführt"),
    SYNC_RECV_FILE(210003, "Datei per ADB empfangen"),
    SYNC_SEND_FILE(210004, "Datei per ADB gesendet"),
    APP_PROCESS_START(210005, "App-Prozess gestartet"),
    KEYGUARD_DISMISSED(210006, "Sperrbildschirm entsperrt"),
    KEYGUARD_DISMISS_AUTH_ATTEMPT(210007, "Entsperrversuch am Sperrbildschirm"),
    KEYGUARD_SECURED(210008, "Gerät gesperrt"),
    OS_STARTUP(210009, "System gestartet"),
    OS_SHUTDOWN(210010, "System heruntergefahren"),
    LOGGING_STARTED(210011, "Sicherheitsprotokoll aktiviert"),
    LOGGING_STOPPED(210012, "Sicherheitsprotokoll deaktiviert"),
    MEDIA_MOUNT(210013, "USB-/Wechseldatenträger eingehängt"),
    MEDIA_UNMOUNT(210014, "USB-/Wechseldatenträger ausgehängt"),
    PASSWORD_CHANGED(210036, "Sperrbildschirm-Passwort geändert"),
    PASSWORD_EXPIRATION_SET(210016, "Passwortablauf konfiguriert"),
    PASSWORD_COMPLEXITY_SET(210017, "Passwortkomplexität konfiguriert"),
    MAX_SCREEN_LOCK_TIMEOUT_SET(210019, "Sperrbildschirm-Timeout konfiguriert"),
    MAX_PASSWORD_ATTEMPTS_SET(210020, "Maximale Fehlversuche konfiguriert"),
    KEYGUARD_DISABLED_FEATURES_SET(210021, "Sperrbildschirm-Funktionen geändert"),
    REMOTE_LOCK(210022, "Remote-Sperre ausgelöst"),
    WIPE_FAILURE(210023, "Wipe-Versuch fehlgeschlagen"),
    KEY_GENERATED(210024, "Kryptografischer Schlüssel erzeugt"),
    KEY_IMPORT(210025, "Kryptografischer Schlüssel importiert"),
    KEY_DESTRUCTION(210026, "Kryptografischer Schlüssel gelöscht"),
    CERT_AUTHORITY_INSTALLED(210029, "CA-Zertifikat installiert"),
    CERT_AUTHORITY_REMOVED(210030, "CA-Zertifikat entfernt"),
    USER_RESTRICTION_ADDED(210027, "Restriktion aktiviert"),
    USER_RESTRICTION_REMOVED(210028, "Restriktion deaktiviert"),
    CAMERA_POLICY_SET(210034, "Kamera-Richtlinie geändert"),
    PASSWORD_COMPLEXITY_REQUIRED(210035, "Passwortkomplexität-Anforderung geändert"),
    WIFI_CONNECTION(210037, "WLAN-Verbindung hergestellt"),
    WIFI_DISCONNECTION(210038, "WLAN-Verbindung getrennt"),
    BLUETOOTH_CONNECTION(210039, "Bluetooth-Verbindung hergestellt"),
    BLUETOOTH_DISCONNECTION(210040, "Bluetooth-Verbindung getrennt"),
    PACKAGE_INSTALLED(210041, "App installiert"),
    PACKAGE_UPDATED(210042, "App aktualisiert"),
    PACKAGE_UNINSTALLED(210043, "App deinstalliert"),
    CERT_VALIDATION_FAILURE(210033, "Zertifikatsprüfung fehlgeschlagen"),
    KEY_INTEGRITY_VIOLATION(210032, "Schlüsselintegrität verletzt"),
    CRYPTO_SELF_TEST_COMPLETED(210031, "Krypto-Selbsttest abgeschlossen"),
    BACKUP_SERVICE_TOGGLED(210044, "Sicherungsdienst umgeschaltet"),
    NFC_ENABLED(210045, "NFC aktiviert"),
    NFC_DISABLED(210046, "NFC deaktiviert"),
    PASSWORD_HISTORY_LENGTH_SET(210018, "Passwort-Historie konfiguriert"),
    LOG_BUFFER_SIZE_CRITICAL(210015, "Protokollpuffer fast voll"),
    ;

    companion object {
        private val NACH_NUMMER = entries.associateBy { it.nummer }

        fun von(nummer: Int): Sicherheitstag? = NACH_NUMMER[nummer]

        /** Name für Nutzlast und Anzeige (`TAG_<Nummer>` für Tags künftiger Android-Versionen). */
        fun name(nummer: Int): String = von(nummer)?.name ?: "TAG_$nummer"

        fun titel(nummer: Int): String = von(nummer)?.titel ?: "Unbekanntes Ereignis (Tag $nummer)"
    }
}

/** Ein Eintrag des Sicherheitsprotokolls ohne Android-Typen ([daten] = `SecurityEvent.getData()` als Texte). */
data class Sicherheitslogeintrag(val id: Long, val tag: Int, val zeitNs: Long, val daten: List<String>) {
    /** Schlüssel zum Erkennen schon gesicherter Einträge (Warden `SecurityLogMerge.key`). */
    val schluessel: String get() = "$zeitNs|$tag|${daten.joinToString("|")}"
}

/** Stand einer vom System beim Start abgeräumten Restriktion (Warden `SecurityLogAlarm.RestriktionLage`, B-A). */
enum class RestriktionLage { NICHT_IM_SOLL, IM_SOLL_GESETZT, IM_SOLL_FEHLT }

/**
 * Ein Alarm aus dem Sicherheitsprotokoll (Warden `SecurityLogAlarm.Alarm`).
 *
 * @property einmalig ≠ `null`: nur einmal je Wert melden (ADB-Shell je Boot, Boot-Prüfzustand je Zustand).
 * @property detail Rohkennungen (Paket einer fremden Verwaltung, Restriktionsschlüssel) – nur im Detail.
 */
data class Sicherheitsalarm(
    val tag: Int,
    val stufe: Meldestufe,
    val text: String,
    val einmalig: String? = null,
    val detail: String? = null,
) {
    /** Boot-Prüfzustand: ein dauerhafter Gerätezustand, kein Ereignis (Warden `ZUSTANDS_TAGS`, 1.12.8). */
    val zustand: Boolean get() = tag == Sicherheitstag.OS_STARTUP.nummer
}

/**
 * **Tag → Stufe-Tabelle** (Plan §5.1 #9; Warden `sentinel/SecurityLogAlarm.einordnen`, **1:1 übernommen**, Warden
 * „kritisch“ = Vigil GEFAHR). Alle übrigen Tags (App-Starts, Entsperren, Fehlversuche – die wertet der
 * Fehlversuchs-Automat in M5 aus –, Schlüssel erzeugt/gelöscht, Datenträger, WLAN/Bluetooth, NFC, Pakete,
 * `OS_SHUTDOWN` – Marke für die Boot-Spur in M5) sind Alltag und kein Alarm, werden aber gesichert.
 *
 * | Tag | Stufe | Bedingung |
 * |---|---|---|
 * | `ADB_SHELL_CMD`, `ADB_SHELL_INTERACTIVE` | HINWEIS | einmal je Boot |
 * | `LOGGING_STOPPED`, `KEY_INTEGRITY_VIOLATION` | GEFAHR | immer |
 * | `CRYPTO_SELF_TEST_COMPLETED` | GEFAHR | Ergebnis 0 |
 * | `OS_STARTUP` | WARNUNG als **Zustand** | Prüfzustand nicht `green`/`enforcing`, einmal je Zustand |
 * | `CERT_AUTHORITY_INSTALLED` | WARNUNG | erfolgreich (stößt den Nutzer-CA-Wächter an) |
 * | `USER_RESTRICTION_REMOVED` | WARNUNG | fremde Verwaltung; System beim Start: HINWEIS je Boot (außer Soll fehlt) |
 * | `PASSWORD_CHANGED` | WARNUNG | Komplexität 0 (Displaysperre entfernt) |
 * | `BACKUP_SERVICE_TOGGLED` | WARNUNG | fremde Verwaltung |
 * | `LOG_BUFFER_SIZE_CRITICAL`, `WIPE_FAILURE` | WARNUNG | immer |
 * | Richtlinien-Tags (siehe `FREMDE_RICHTLINIEN`: `PASSWORD_*`, `MAX_*`, Keyguard, Kamera, Restriktion, Fernsperre) |
 *   HINWEIS | fremde Verwaltung |
 *
 * Texte nennen keine Rohkennungen; Paket einer fremden Verwaltung und Restriktionsschlüssel stehen im Detail.
 */
object SicherheitslogBewerter {
    /** So meldet `SecurityEvent` den Admin bei Änderungen durch das System selbst. */
    const val SYSTEM_ADMIN: String = "NULL"

    /** Vom Android-16-Systemdienst beim Start abgeräumt (Warden B-A). */
    val SYSTEM_BOOT_RESTRIKTIONEN: Set<String> = setOf("no_cellular_2g", "no_install_unknown_sources_globally")

    private val FREMDE_RICHTLINIEN: Map<Sicherheitstag, String> = mapOf(
        Sicherheitstag.PASSWORD_COMPLEXITY_SET to "Passwortkomplexität",
        Sicherheitstag.PASSWORD_COMPLEXITY_REQUIRED to "Passwortkomplexität",
        Sicherheitstag.PASSWORD_EXPIRATION_SET to "Passwortablauf",
        Sicherheitstag.PASSWORD_HISTORY_LENGTH_SET to "Passwort-Historie",
        Sicherheitstag.MAX_SCREEN_LOCK_TIMEOUT_SET to "Sperr-Timeout",
        Sicherheitstag.MAX_PASSWORD_ATTEMPTS_SET to "maximale Fehlversuche",
        Sicherheitstag.KEYGUARD_DISABLED_FEATURES_SET to "Sperrbildschirm-Funktionen",
        Sicherheitstag.CAMERA_POLICY_SET to "Kamera-Richtlinie",
        Sicherheitstag.USER_RESTRICTION_ADDED to "Restriktion gesetzt",
        Sicherheitstag.REMOTE_LOCK to "Fernsperre",
    )

    /** Ordnet ein Ereignis ein; `null` = kein Alarm. Richtlinien-Ereignisse von Vigil selbst sind nie ein Alarm. */
    @Suppress("CyclomaticComplexMethod") // eine Zeile je Tag, wie die Tabelle oben (Warden 1:1)
    fun einordnen(
        e: Sicherheitslogeintrag,
        eigenesPaket: String,
        boot: String = "",
        lage: (String) -> RestriktionLage? = { null },
        richtlinie: (String) -> String? = { null },
    ): Sicherheitsalarm? {
        val d = e.daten
        val tag = Sicherheitstag.von(e.tag) ?: return null
        return when (tag) {
            Sicherheitstag.ADB_SHELL_CMD, Sicherheitstag.ADB_SHELL_INTERACTIVE -> Sicherheitsalarm(
                e.tag, Meldestufe.HINWEIS, "ADB-Shell genutzt (erster Zugriff seit dem Gerätestart)", "adb:$boot",
            )
            Sicherheitstag.LOGGING_STOPPED ->
                Sicherheitsalarm(e.tag, Meldestufe.GEFAHR, "Sicherheitsprotokoll wurde ausgeschaltet")
            Sicherheitstag.KEY_INTEGRITY_VIOLATION -> Sicherheitsalarm(
                e.tag, Meldestufe.GEFAHR, "Integrität eines Schlüssels verletzt", detail = d.getOrNull(0),
            )
            Sicherheitstag.CRYPTO_SELF_TEST_COMPLETED ->
                Sicherheitsalarm(e.tag, Meldestufe.GEFAHR, "Krypto-Selbsttest fehlgeschlagen")
                    .takeIf { zahl(d.getOrNull(0)) == 0L }
            Sicherheitstag.OS_STARTUP -> bootzustand(e.tag, d.getOrNull(0), d.getOrNull(1))
            Sicherheitstag.CERT_AUTHORITY_INSTALLED ->
                Sicherheitsalarm(e.tag, Meldestufe.WARNUNG, "CA-Zertifikat installiert", detail = d.getOrNull(1))
                    .takeIf { zahl(d.getOrNull(0)) == 1L }
            Sicherheitstag.USER_RESTRICTION_REMOVED -> ruecknahme(e, eigenesPaket, boot, lage, richtlinie)
            Sicherheitstag.PASSWORD_CHANGED ->
                Sicherheitsalarm(e.tag, Meldestufe.WARNUNG, "Displaysperre entfernt (Komplexität 0)")
                    .takeIf { zahl(d.getOrNull(0)) == 0L }
            Sicherheitstag.BACKUP_SERVICE_TOGGLED -> fremd(d, eigenesPaket)?.let { admin ->
                val an = if (zahl(d.getOrNull(2)) == 1L) "ein" else "aus"
                Sicherheitsalarm(
                    e.tag, Meldestufe.WARNUNG, "Fremde Verwaltung schaltete den Android-Backup-Dienst $an",
                    detail = "Verwaltung: $admin",
                )
            }
            Sicherheitstag.LOG_BUFFER_SIZE_CRITICAL -> Sicherheitsalarm(
                e.tag, Meldestufe.WARNUNG, "Protokollpuffer fast voll – Ereignisse können verloren gehen",
            )
            Sicherheitstag.WIPE_FAILURE -> Sicherheitsalarm(e.tag, Meldestufe.WARNUNG, "Löschversuch fehlgeschlagen")
            in FREMDE_RICHTLINIEN -> fremd(d, eigenesPaket)?.let { admin ->
                Sicherheitsalarm(
                    e.tag, Meldestufe.HINWEIS, "Fremde Verwaltung änderte: ${FREMDE_RICHTLINIEN.getValue(tag)}",
                    detail = "Verwaltung: $admin",
                )
            }
            else -> null
        }
    }

    /**
     * Ereignisse einordnen; [bekannt] verhindert Wiederholungen bei [Sicherheitsalarm.einmalig] (auch innerhalb der
     * Liste). Ergebnis: die zu meldenden Alarme in Reihenfolge.
     */
    fun alarme(
        eintraege: List<Sicherheitslogeintrag>,
        eigenesPaket: String,
        bekannt: Set<String>,
        boot: String = "",
        lage: (String) -> RestriktionLage? = { null },
        richtlinie: (String) -> String? = { null },
    ): List<Sicherheitsalarm> {
        val gesehen = bekannt.toMutableSet()
        return eintraege.mapNotNull { einordnen(it, eigenesPaket, boot, lage, richtlinie) }
            .filter { a -> a.einmalig == null || gesehen.add(a.einmalig) }
    }

    /** Merker früherer Boots (ADB-Hinweis, Systemrücknahme) wegräumen, sonst wüchse die Menge mit jedem Start. */
    fun behalten(bekannt: Set<String>, boot: String): Set<String> = bekannt.filterNot {
        (it.startsWith("adb:") && it != "adb:$boot") || (it.startsWith("sys:") && !it.startsWith("sys:$boot:"))
    }.toSet()

    private fun bootzustand(tag: Int, boot: String?, verity: String?): Sicherheitsalarm? =
        if (boot != null && verity != null && "$boot/$verity" != "green/enforcing") {
            Sicherheitsalarm(
                tag, Meldestufe.WARNUNG, "Gerät startete mit Prüfzustand ${wert(boot)} / dm-verity ${wert(verity)}",
                einmalig = "boot:$boot/$verity",
            )
        } else {
            null
        }

    /** M4-Dl.-2-Befund 4: ein leerer Wert (Emulator liefert keinen Prüfzustand) heißt „unbekannt“. */
    private fun wert(w: String): String = w.ifBlank { "unbekannt" }

    private fun ruecknahme(
        e: Sicherheitslogeintrag,
        eigenesPaket: String,
        boot: String,
        lage: (String) -> RestriktionLage?,
        richtlinie: (String) -> String?,
    ): Sicherheitsalarm? {
        val tag = e.tag
        val admin = e.daten.getOrNull(0)
        val schluessel = e.daten.getOrNull(2)
        val bezug = bezug(schluessel, richtlinie)
        return when {
            admin == null || admin == eigenesPaket -> null
            admin == SYSTEM_ADMIN && schluessel != null && schluessel in SYSTEM_BOOT_RESTRIKTIONEN ->
                systemRuecknahme(tag, schluessel, boot, lage(schluessel), bezug)
            else -> Sicherheitsalarm(
                tag, Meldestufe.WARNUNG, "Eine Restriktion wurde von einer fremden Verwaltung zurückgenommen",
                detail = "$bezug, Verwaltung: $admin",
            )
        }
    }

    /**
     * E-71 (M4-D3-Befund 3): das Detail nennt zuerst die Katalog-ID mit Klartextnamen ([richtlinie], z. B.
     * „USB-Datenübertragung sperren (usb_file_transfer)“), den Android-Schlüssel erst danach.
     */
    private fun bezug(schluessel: String?, richtlinie: (String) -> String?): String {
        val name = schluessel?.let { runCatching { richtlinie(it) }.getOrNull() } ?: KEINE_RICHTLINIE
        return "Richtlinie: $name · Android-Schlüssel: ${schluessel ?: "?"}"
    }

    /** Warden B-A: Systemrücknahme beim Start – nur eine echte Abweichung vom Soll ist eine Warnung. */
    private fun systemRuecknahme(tag: Int, schluessel: String, boot: String, lage: RestriktionLage?, bezug: String) =
        when (lage) {
            RestriktionLage.IM_SOLL_FEHLT, null -> Sicherheitsalarm(
                tag,
                Meldestufe.WARNUNG,
                "Eine Restriktion wurde vom System zurückgenommen" +
                    if (lage != null) " und nicht wiederhergestellt" else "",
                detail = bezug,
            )
            RestriktionLage.IM_SOLL_GESETZT, RestriktionLage.NICHT_IM_SOLL -> Sicherheitsalarm(
                tag,
                Meldestufe.HINWEIS,
                "Systemdienst räumte eine Restriktion beim Gerätestart ab – " +
                    if (lage == RestriktionLage.IM_SOLL_GESETZT) "Richtlinie wieder gesetzt" else "nicht im Soll",
                einmalig = "sys:$boot:$schluessel",
                detail = bezug,
            )
        }

    /** E-71: Restriktion ohne Katalog-ID (Vigil setzt sie nie als Richtlinie). */
    const val KEINE_RICHTLINIE: String = "keine Vigil-Richtlinie"

    private fun fremd(d: List<String>, eigenesPaket: String): String? = d.getOrNull(0)?.takeIf { it != eigenesPaket }

    private fun zahl(wert: String?): Long? = wert?.trim()?.toLongOrNull()
}
