package de.ble1st.vigil.kern.modell

/**
 * Alles, was Prüfstelle und Profile lesen (Warden `pruefstelle/fakten.rs`, Feldnamen wie die camelCase-Namen
 * der Testvektoren, Plan §4.2). Gesammelt zum Ausführungszeitpunkt von `:geraet/FaktenSammler` (M2).
 *
 * **`null` heißt „Fakt unlesbar“.** Bei einer Verschärfung führt ein unlesbarer Fakt, den eine Regel braucht,
 * zur Verweigerung (`FAKTEN_UNLESBAR`, fail-closed); Lockerungen erreichen keine Regel.
 *
 * @property katalogAktiv aktive Richtlinien laut Gerät (Ist, Rücklesen).
 * @property kioskEigene Restriktionen, die der aktive Kiosk selbst hält (Besitzliste).
 * @property codesUebrig übrige Wiederherstellungscodes.
 * @property letzterExportWandMs Wanduhr des letzten Exports; `null` = nie exportiert.
 * @property jetztWandMs max(Wanduhr, Uhr-Hochwassermarke) – eine zurückgestellte Uhr macht keinen alten
 *   Export wieder frisch (`sentinel/ClockWatch.kt`).
 * @property pinSpeicherLesbar `false` = PIN-Speicher beschädigt.
 * @property aktiveIme Paket der aktiven Tastatur.
 * @property imeAllowlist Pakete, die bei „Bedienungshilfen und Tastaturen begrenzen“ Tastatur sein dürfen.
 * @property eigenesPaket Paket von Vigil selbst.
 * @property installer Paket des System-Paketinstallers.
 * @property notrufBestaetigt Notruf im strengen Kiosk lokal bestätigt (L2C).
 * @property apm Advanced Protection Mode (nur Information).
 * @property komplexitaetNeueSperre würde `required_password_complexity` sofort eine neue Displaysperre
 *   verlangen? `null` zählt wie `true` (L6).
 * @property notfallPakete installierte Notfall-, SOS- und Update-Pakete (L3).
 * @property systemImes installierte System-Tastaturen (`FLAG_SYSTEM`, L4).
 * @property mobileDatenAn mobile Daten an (L5); `null` zählt als nicht belegt.
 * @property flugmodusAn Flugmodus an (L5).
 * @property simBereit SIM bereit (L5).
 * @property notfallRechteFehlen Notfall-Apps, denen ein benötigtes Recht fehlt (L11); leer = alle versorgt.
 * @property biometrieKlasse3 **E-96:** Biometrie zählt als Ausstieg (L2) nur, wenn Class-3-Biometrie eingerichtet ist
 *   **und** Vigils eigener Biometrie-Nachweis-Schlüssel existiert und gültig ist ([biometrieAusstieg]); die
 *   System-Biometrie allein genügt nicht. In den Warden-Vektoren steht derselbe Feldname für „Biometrie als Nachweis
 *   zugelassen“ (Abbildung unverändert, siehe `testing/WardenVektoren`).
 * @property selbstupdateOffen eine eigene Installations-Session (Selbstupdate, M7) ist offen; L7 verweigert dann jede
 *   neue Installationssperre (sie bräche das laufende Update ab). `null` = nicht lesbar.
 * @property frpKonten eingetragene FRP-Konten (Profile: `frp_policy` nur mit Konto). Nicht Teil der
 *   Warden-Prüfstelle; `null` = nicht lesbar ⇒ `frp_policy` bleibt aus.
 */
data class Fakten(
    val katalogAktiv: Set<KatalogId>,
    val kioskEigene: Set<KatalogId>,
    val codesUebrig: Int?,
    val letzterExportWandMs: Long?,
    val jetztWandMs: Long,
    val pinGesetzt: Boolean,
    val pinSpeicherLesbar: Boolean?,
    val biometrieKlasse3: Boolean?,
    val displaysperre: Boolean?,
    val aktiveIme: String?,
    val imeAllowlist: Set<String>?,
    val launcher: String?,
    val dialer: String?,
    val eigenesPaket: String,
    val installer: String?,
    val notrufBestaetigt: Boolean,
    val apm: Boolean?,
    val komplexitaetNeueSperre: Boolean?,
    val notfallPakete: Set<String>?,
    val systemImes: Set<String>?,
    val mobileDatenAn: Boolean?,
    val flugmodusAn: Boolean?,
    val simBereit: Boolean?,
    val notfallRechteFehlen: Set<String>?,
    val frpKonten: Int?,
    // Bugfind N1: Default null (fail-closed) – „nicht gesetzt“ zählt wie „nicht lesbar“, nie wie „keine Session“.
    val selbstupdateOffen: Boolean? = null,
) {
    init {
        require(codesUebrig == null || codesUebrig >= 0) { "codesUebrig negativ" }
        require(frpKonten == null || frpKonten >= 0) { "frpKonten negativ" }
    }

    companion object {
        /**
         * **E-96:** Biometrie-Fakt für die Prüfstelle aus System-Biometrie ([system], Class 3 eingerichtet) und Vigils
         * Schlüssel ([schluessel], vorhanden und gültig): `false`, sobald eines fehlt; `null`, wenn eines unlesbar ist
         * und keines fehlt; sonst `true`.
         */
        fun biometrieAusstieg(system: Boolean?, schluessel: Boolean?): Boolean? = when {
            system == false || schluessel == false -> false
            system == null || schluessel == null -> null
            else -> true
        }
    }
}
