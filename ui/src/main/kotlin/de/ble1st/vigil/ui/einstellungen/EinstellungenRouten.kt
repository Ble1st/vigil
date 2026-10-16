package de.ble1st.vigil.ui.einstellungen

import kotlinx.serialization.Serializable

/** Routen des Bereichs Einstellungen (Plan §3.4). */
@Serializable
data object Einstellungen

@Serializable
data object Codes

@Serializable
data object Update

@Serializable
data object Info

/** PIN ändern (alte PIN, neue zweimal). */
@Serializable
data object PinAendern

/** PIN vergessen (E-51): neue PIN mit einem Wiederherstellungscode. */
@Serializable
data object PinVergessen

/** FRP-Konten (E-54, M7 Dl. 2): Google-Konto-IDs für den Werksreset-Schutz. */
@Serializable
data object FrpKonten

/** Anzeige auf dem Sperrbildschirm (0.9.7, Offen 22): Organisationsname und eigener Text. */
@Serializable
data object Anzeige

/** N20: Checkliste „Gerät prüfen“ (gelesene Befunde und Selbstauskunft). */
@Serializable
data object GeraetPruefen

/** Maßnahmenwerte (E-43). */
@Serializable
data object Massnahmenwerte

/** Leihnutzer: ephemerer Nebennutzer (Reise, Werkstatt, Verleihen), Start mit PIN. */
@Serializable
data object Leihnutzer

/** Wege aus den Einstellungen zu den Unterseiten. */
class Einstellungswege(
    val pinAendern: () -> Unit = {},
    val codes: () -> Unit = {},
    val werte: () -> Unit = {},
    val info: () -> Unit = {},
    /** M7 Dl. 2: FRP-Konten (E-54). */
    val frpKonten: () -> Unit = {},
    /** 0.9.7: Anzeige auf dem Sperrbildschirm (Organisationsname, eigener Text). */
    val anzeige: () -> Unit = {},
    /** N20: Checkliste „Gerät prüfen“. */
    val geraetPruefen: () -> Unit = {},
    /** M7: Selbstupdate aus Datei (#63). */
    val update: () -> Unit = {},
    /** M3-Befund 2: „PIN prüfen“ öffnet die Nachweis-Seite (PIN testen, ohne etwas zu ändern). */
    val pinPruefen: () -> Unit = {},
    /** M6 Dl. 2: Seite Export (signierter Export, Prüfung, E-38). */
    val export: () -> Unit = {},
    /** Zusatzseiten des Debug-Builds (Titel → öffnen); im Release leer. */
    val zusatz: List<Pair<String, () -> Unit>> = emptyList(),
    /** Leihnutzer (ephemerer Nebennutzer). */
    val leihnutzer: () -> Unit = {},
)
