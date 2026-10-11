package de.ble1st.vigil.kern.update

/** Abbildung von `PackageInstaller.EXTRA_STATUS` (die Zahl übersetzt `:geraet/Installierer`). */
enum class Sitzungsstatus(val text: String) {
    ERFOLG("installiert"),

    /** `STATUS_PENDING_USER_ACTION` – als Device Owner nicht vorgesehen; Session wird verworfen, nie ein Dialog. */
    NUTZERAKTION_VERLANGT("System verlangte eine Bestätigung (als Device Owner nicht vorgesehen)"),
    BLOCKIERT("vom System blockiert"),
    ABGEBROCHEN("abgebrochen"),
    UNGUELTIG("ungültige Datei"),
    KONFLIKT("Konflikt mit der installierten App"),
    SPEICHER("zu wenig Speicher"),
    INKOMPATIBEL("nicht kompatibel"),
    FEHLGESCHLAGEN("fehlgeschlagen"),
}

/**
 * Endergebnis einer Session (Ergebnis-Empfänger in `:laufzeit`). Nach einem erfolgreichen Selbstupdate kommt es im
 * **neuen** Prozess an.
 *
 * @property zielVersionCode versionCode der installierten Datei (vom Updater mitgegeben), −1 = unbekannt.
 * @property meldung bereinigte Systemmeldung (ohne Pfade), `null` = keine.
 */
data class Sitzungsergebnis(
    val sessionId: Int,
    val status: Sitzungsstatus,
    val roh: Int,
    val zielVersionCode: Long,
    val zielVersionName: String?,
    val meldung: String?,
) {
    val erfolg: Boolean get() = status == Sitzungsstatus.ERFOLG

    /**
     * Erfolg **und** der laufende Prozess ist die gemeldete Version. N17: bei einem Versions-Mismatch
     * (gemeldet installiert, aber eine andere Version läuft) ist das kein grüner Wächter.
     */
    fun installiert(laufenderVersionCode: Long): Boolean =
        erfolg && (zielVersionCode < 0 || zielVersionCode == laufenderVersionCode)

    /** Protokolltext (SICHERHEIT); bei Erfolg wird geprüft, ob der laufende Prozess die erwartete Version ist. */
    fun text(laufenderVersionCode: Long): String {
        val ziel = "${zielVersionName ?: "?"} ($zielVersionCode)"
        return when {
            installiert(laufenderVersionCode) ->
                "Selbstupdate installiert: jetzt Version $ziel (Session $sessionId)"
            erfolg -> "Selbstupdate als installiert gemeldet, laufende Version $laufenderVersionCode statt $ziel"
            else -> "Selbstupdate fehlgeschlagen: ${status.text} (Status $roh), Ziel $ziel" +
                (meldung?.let { ", ${Updateregeln.bereinigen(it)}" } ?: "")
        }
    }

    /** Deutscher Grund zu einer Installer-Meldung (`INSTALL_FAILED_…`, Warden `InstallerMeldung`). */
    fun grund(): String = when (CODE.find(meldung.orEmpty())?.value) {
        "INSTALL_FAILED_TEST_ONLY" -> "Test-Version, vom System nicht als Update installiert"
        "INSTALL_FAILED_UPDATE_INCOMPATIBLE" -> "Signatur passt nicht zur installierten App"
        "INSTALL_FAILED_VERSION_DOWNGRADE" -> "Datei ist älter als die installierte Version"
        "INSTALL_FAILED_INSUFFICIENT_STORAGE" -> "zu wenig freier Speicher"
        else -> status.text
    }

    private companion object {
        val CODE = Regex("""INSTALL_(?:PARSE_)?FAILED_[A-Z0-9_]+""")
    }
}
