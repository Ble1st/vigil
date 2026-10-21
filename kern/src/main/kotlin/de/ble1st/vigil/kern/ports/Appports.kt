package de.ble1st.vigil.kern.ports

/**
 * Port: Ist-Rücklesen je Paket (Pro-App-Menü Paket 2) – **nur lesend**, ohne jede Wirkung. Der App-Abgleich
 * (`waechter/Appabgleich`) und der Änderungspfad (Rücklesen nach dem Setzen) lesen hierüber. `null` = nicht lesbar:
 * nie als „nicht gesetzt“ deuten (W-07: ein Lesefehler ist kein Erfolg und kein Befund).
 */
interface Appistleser {
    /** Rücklesen `isPackageSuspended`; `null` = nicht lesbar. */
    fun pausiert(paket: String): Boolean?

    /**
     * Rücklesen des Rechts [recht] (`getPermissionGrantState == DENIED`): `true` = von der Verwaltung verweigert,
     * `false` = nicht verweigert (Standard oder erteilt), `null` = nicht lesbar. Ein Port ohne Rücklesen liefert
     * `null` – der Abgleich zählt das dann als Lesefehler, nie als Übereinstimmung.
     */
    fun rechtVerweigert(paket: String, recht: String): Boolean? = null

    /**
     * Rücklesen `getMeteredDataDisabledPackages`: die **vollständige** Liste der Pakete, denen die Verwaltung
     * gemessene Netze (Mobilfunk, als gebührenpflichtig markiertes WLAN) sperrt; `null` = nicht lesbar. Ein Port
     * ohne Rücklesen liefert `null` (nie „leer“ – leer hieße „nichts gesperrt“).
     */
    fun mobildatenListe(): Set<String>? = null

    /**
     * Rücklesen `getApplicationRestrictions` (Managed Configuration) von [paket] als Werte ohne Android-Typen
     * (`Boolean`, `Int`, `String`; andere Typen als Platzhalter, der nie einem Soll-Wert gleicht und sich nicht
     * schreiben lässt – `:geraet/Fremdwert`); leer = keine Restriktionen, `null` = nicht lesbar.
     */
    fun browserRestriktionen(paket: String): Map<String, Any>? = null
}

/**
 * Port: Apps am Gerät verändern (`:geraet/Pakete` über `DevicePolicyManager`, M4 Dl. 3). **Aufgerufen nur vom
 * Änderungspfad** (`kern/aenderung/Paketpfad`, Konsist „Pakete nur über den Änderungspfad“). Kein Aufruf wirft;
 * Fehler kommen als `Result.failure`. Das Rücklesen kommt von [Appistleser].
 */
interface Paketgeraet : Appistleser {
    /** `setPackagesSuspended`; Ergebnis: Pakete, die Android **nicht** umgestellt hat (leer = alle). */
    fun pausieren(pakete: Set<String>, an: Boolean): Result<Set<String>>

    /**
     * Gefährliche Rechte von [paket] **entziehen** (`PERMISSION_GRANT_STATE_DENIED`) oder dem Nutzer
     * **zurückgeben** (`PERMISSION_GRANT_STATE_DEFAULT`, nur von Vigil verweigerte). **Nie `GRANTED`.** [rechte]
     * `null` = alle angeforderten gefährlichen, noch nicht verweigerten (E-73: auch nie erteilte werden
     * festgenagelt) bzw. alle von der Verwaltung verweigerten. Ergebnis: die umgestellten
     * Rechte.
     */
    fun rechte(paket: String, rechte: Set<String>?, entziehen: Boolean): Result<Set<String>>

    /**
     * `setMeteredDataDisabledPackages` mit der **vollständigen** Liste [pakete] (Android ersetzt die Liste des
     * Admins; Vereinigung/Differenz bildet der Änderungspfad aus [mobildatenListe]). Ergebnis: die Pakete, die
     * Android **nicht** sperren konnte (nicht installiert, Admin-Paket …; leer = alle gesperrt).
     */
    fun mobildatenSchreiben(pakete: Set<String>): Result<Set<String>>

    /**
     * `setApplicationRestrictions` für [paket] mit dem **vollständigen** Bündel [werte] (Android ersetzt das
     * Bündel; leer = alle Restriktionen weg). Erlaubte Werttypen: `Boolean`, `Int`, `String` – alles andere ist ein
     * Fehler, bevor etwas geschrieben wird (nie ein halb übersetztes Bündel).
     */
    fun browserSchreiben(paket: String, werte: Map<String, Any>): Result<Unit>
}

/**
 * Was Vigil über Apps festhält (`:daten`, `zustand/apps.json`).
 *
 * @property freigegeben vom Nutzer mit frischer PIN freigegebene Pakete (Zero-Trust pausiert sie nicht wieder).
 * @property vertraut vertraute Apps (App-Prüfung und Berechtigungs-Wächter lassen sie in Ruhe, Warden `TrustedApps`).
 * @property pausiert von Vigil pausierte Pakete (Besitz: nur diese gibt eine Freigabe sicher zurück).
 * @property entzogen von Vigil entzogene Rechte je Paket.
 * @property offen Merker „Ist nicht bestätigt“ (Paket 2): Schlüssel `paket#REGEL[#parameter]` (`waechter/Appmerker`),
 *   vorgemerkt **vor** dem Setzen und gelöscht erst, wenn das Rücklesen den Zielzustand belegt (oder der Abgleich ihn
 *   herstellt). Bleibt nach FEHLER/ABWEICHUNG/UNLESBAR/Teilabbruch stehen – nie halb gesetzt ohne Vermerk.
 * @property signaturen W-10: Signaturdigest (SHA-256 des Signaturzertifikats, Hex) je vertrautem bzw. freigegebenem
 *   Paket; Vertrauen und Freigabe gelten nur für dieses Zertifikat (`waechter/Appbindung`). Fehlt ein Eintrag
 *   (Altbestand), wird er beim nächsten Lauf nachgetragen.
 * @property mobildatenGesperrt Pakete, denen Vigil Mobilfunkdaten (gemessene Netze) sperrt
 *   (`setMeteredDataDisabledPackages`; Soll für den App-Abgleich).
 * @property browserGehaertet Chromium-Browser, denen Vigil das feste Härtungsprofil
 *   (`waechter/Browserhaertung`) als Managed Configuration gesetzt hat (Soll für den App-Abgleich).
 * @property zurueckgegeben vom Nutzer mit frischer PIN zurückgegebene Rechte je Paket (`DEFAULT`, auch Sensorrechte).
 *   Der Berechtigungs-Wächter #15 entzieht sie nicht erneut – sonst nähme er beim nächsten Lauf zurück, was der
 *   Nutzer eben freigegeben hat. Gebunden an den Signaturdigest wie Vertrauen und Freigabe (W-10); ein Entzug
 *   desselben Rechts (Oberfläche oder Reaktion) hebt den Eintrag auf.
 */
data class Appstand(
    val freigegeben: Set<String> = emptySet(),
    val vertraut: Set<String> = emptySet(),
    val pausiert: Set<String> = emptySet(),
    val entzogen: Map<String, Set<String>> = emptyMap(),
    val signaturen: Map<String, String> = emptyMap(),
    val offen: Set<String> = emptySet(),
    val mobildatenGesperrt: Set<String> = emptySet(),
    val browserGehaertet: Set<String> = emptySet(),
    val zurueckgegeben: Map<String, Set<String>> = emptyMap(),
)

/** Port: der gespeicherte [Appstand]. [lesen] wirft bei unlesbarer Datei (fehlt sie, ist alles leer). */
interface Appablage {
    fun lesen(): Appstand

    fun schreiben(stand: Appstand): Result<Unit>
}
