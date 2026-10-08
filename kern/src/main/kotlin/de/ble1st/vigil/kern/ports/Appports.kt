package de.ble1st.vigil.kern.ports

/**
 * Port: Apps am Gerät verändern (`:geraet/Pakete` über `DevicePolicyManager`, M4 Dl. 3). **Aufgerufen nur vom
 * Änderungspfad** (`kern/aenderung/Paketpfad`, Konsist „Pakete nur über den Änderungspfad“). Kein Aufruf wirft;
 * Fehler kommen als `Result.failure`.
 */
interface Paketgeraet {
    /** `setPackagesSuspended`; Ergebnis: Pakete, die Android **nicht** umgestellt hat (leer = alle). */
    fun pausieren(pakete: Set<String>, an: Boolean): Result<Set<String>>

    /** Rücklesen `isPackageSuspended`; `null` = nicht lesbar. */
    fun pausiert(paket: String): Boolean?

    /**
     * Gefährliche Rechte von [paket] **entziehen** (`PERMISSION_GRANT_STATE_DENIED`) oder dem Nutzer
     * **zurückgeben** (`PERMISSION_GRANT_STATE_DEFAULT`, nur von Vigil verweigerte). **Nie `GRANTED`.** [rechte]
     * `null` = alle angeforderten gefährlichen, noch nicht verweigerten (E-73: auch nie erteilte werden
     * festgenagelt) bzw. alle von der Verwaltung verweigerten. Ergebnis: die umgestellten
     * Rechte.
     */
    fun rechte(paket: String, rechte: Set<String>?, entziehen: Boolean): Result<Set<String>>
}

/**
 * Was Vigil über Apps festhält (`:daten`, `zustand/apps.json`).
 *
 * @property freigegeben vom Nutzer mit frischer PIN freigegebene Pakete (Zero-Trust pausiert sie nicht wieder).
 * @property vertraut vertraute Apps (App-Prüfung und Berechtigungs-Wächter lassen sie in Ruhe, Warden `TrustedApps`).
 * @property pausiert von Vigil pausierte Pakete (Besitz: nur diese gibt eine Freigabe sicher zurück).
 * @property entzogen von Vigil entzogene Rechte je Paket.
 */
data class Appstand(
    val freigegeben: Set<String> = emptySet(),
    val vertraut: Set<String> = emptySet(),
    val pausiert: Set<String> = emptySet(),
    val entzogen: Map<String, Set<String>> = emptyMap(),
)

/** Port: der gespeicherte [Appstand]. [lesen] wirft bei unlesbarer Datei (fehlt sie, ist alles leer). */
interface Appablage {
    fun lesen(): Appstand

    fun schreiben(stand: Appstand): Result<Unit>
}
