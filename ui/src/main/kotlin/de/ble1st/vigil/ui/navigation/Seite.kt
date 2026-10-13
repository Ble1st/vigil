package de.ble1st.vigil.ui.navigation

import androidx.annotation.StringRes
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.einstellungen.Anzeige
import de.ble1st.vigil.ui.einstellungen.Codes
import de.ble1st.vigil.ui.einstellungen.Einstellungen
import de.ble1st.vigil.ui.einstellungen.FrpKonten
import de.ble1st.vigil.ui.einstellungen.Info
import de.ble1st.vigil.ui.einstellungen.Massnahmenwerte
import de.ble1st.vigil.ui.einstellungen.PinAendern
import de.ble1st.vigil.ui.einstellungen.PinVergessen
import de.ble1st.vigil.ui.einstellungen.Update
import de.ble1st.vigil.ui.nachweis.Nachweis
import de.ble1st.vigil.ui.protokoll.Export
import de.ble1st.vigil.ui.protokoll.ExportPruefen
import de.ble1st.vigil.ui.protokoll.Protokoll
import de.ble1st.vigil.ui.protokoll.Sicherheitsprotokoll
import de.ble1st.vigil.ui.protokoll.Wochenbericht
import de.ble1st.vigil.ui.schutz.Apps
import de.ble1st.vigil.ui.schutz.Eingabe
import de.ble1st.vigil.ui.schutz.Katalog
import de.ble1st.vigil.ui.schutz.Richtlinie
import de.ble1st.vigil.ui.schutz.Schutz
import de.ble1st.vigil.ui.schutz.Vorschau
import de.ble1st.vigil.ui.start.Einfuehrung
import de.ble1st.vigil.ui.start.NichtVerwaltet
import de.ble1st.vigil.ui.start.Start
import de.ble1st.vigil.ui.waechter.Automatik
import de.ble1st.vigil.ui.waechter.Kiosk
import de.ble1st.vigil.ui.waechter.Meldungen
import de.ble1st.vigil.ui.waechter.Reaktionen
import de.ble1st.vigil.ui.waechter.Waechter
import de.ble1st.vigil.ui.waechter.WaechterDetail

/** Platzhalter-Argument für Detailrouten bis M1/M4 (keine Katalog-ID, keine Wächter-ID). */
private const val BEISPIEL = "beispiel"

/**
 * Bildschirmliste (Plan §3.4) als eine Tabelle: Route, Titel, Zweck, Meilenstein. M0 zeigt für jede
 * Seite einen Platzhalter; die Navigation zwischen ihnen folgt der Spalte „Navigation“.
 */
enum class Seite(
    val route: Any,
    @param:StringRes val titel: Int,
    @param:StringRes val zweck: Int,
    val meilenstein: Int,
) {
    START(Start, R.string.seite_start, R.string.zweck_start, 3),
    EINFUEHRUNG(Einfuehrung, R.string.seite_einfuehrung, R.string.zweck_einfuehrung, 3),
    NICHT_VERWALTET(NichtVerwaltet, R.string.seite_nicht_verwaltet, R.string.zweck_nicht_verwaltet, 3),
    SCHUTZ(Schutz, R.string.seite_schutz, R.string.zweck_schutz, 3),
    VORSCHAU(Vorschau, R.string.seite_vorschau, R.string.zweck_vorschau, 3),
    KATALOG(Katalog, R.string.seite_katalog, R.string.zweck_katalog, 3),
    RICHTLINIE(Richtlinie(id = BEISPIEL), R.string.seite_richtlinie, R.string.zweck_richtlinie, 3),
    APPS(Apps, R.string.seite_apps, R.string.zweck_apps, 4),
    EINGABE(Eingabe, R.string.seite_eingabe, R.string.zweck_eingabe, 4),
    WAECHTER(Waechter, R.string.seite_waechter, R.string.zweck_waechter, 4),
    WAECHTER_DETAIL(WaechterDetail(id = BEISPIEL), R.string.seite_waechter_detail, R.string.zweck_waechter_detail, 4),
    MELDUNGEN(Meldungen, R.string.seite_meldungen, R.string.zweck_meldungen, 4),
    REAKTIONEN(Reaktionen, R.string.seite_reaktionen, R.string.zweck_reaktionen, 5),
    AUTOMATIK(Automatik, R.string.seite_automatik, R.string.zweck_automatik, 5),
    KIOSK(Kiosk, R.string.seite_kiosk, R.string.zweck_kiosk, 6),
    PROTOKOLL(Protokoll, R.string.seite_protokoll, R.string.zweck_protokoll, 3),
    SICHERHEITSPROTOKOLL(
        Sicherheitsprotokoll,
        R.string.seite_sicherheitsprotokoll,
        R.string.zweck_sicherheitsprotokoll,
        4,
    ),
    WOCHENBERICHT(Wochenbericht, R.string.seite_wochenbericht, R.string.zweck_wochenbericht, 6),
    EXPORT(Export, R.string.seite_export, R.string.zweck_export, 6),
    EXPORT_PRUEFEN(ExportPruefen, R.string.seite_export_pruefen, R.string.zweck_export_pruefen, 6),
    EINSTELLUNGEN(Einstellungen, R.string.seite_einstellungen, R.string.zweck_einstellungen, 3),
    CODES(Codes, R.string.seite_codes, R.string.zweck_codes, 3),
    PIN_AENDERN(PinAendern, R.string.seite_pin_aendern, R.string.zweck_pin_aendern, 3),
    PIN_VERGESSEN(PinVergessen, R.string.seite_pin_vergessen, R.string.zweck_pin_vergessen, 3),
    WERTE(Massnahmenwerte, R.string.seite_werte, R.string.zweck_werte, 3),
    FRP_KONTEN(FrpKonten, R.string.seite_frp_konten, R.string.zweck_frp_konten, 7),
    ANZEIGE(Anzeige, R.string.seite_anzeige, R.string.zweck_anzeige, 8),
    UPDATE(Update, R.string.seite_update, R.string.zweck_update, 7),
    INFO(Info, R.string.seite_info, R.string.zweck_info, 3),
    NACHWEIS(Nachweis, R.string.seite_nachweis, R.string.zweck_nachweis, 3),
    ;

    /** Folgeseiten laut Spalte „Navigation“ bzw. Bereichszugehörigkeit. */
    val verweise: List<Seite>
        get() = when (this) {
            START -> listOf(SCHUTZ, WAECHTER, PROTOKOLL, EINSTELLUNGEN, EINFUEHRUNG, NICHT_VERWALTET)
            SCHUTZ -> listOf(VORSCHAU, KATALOG, APPS, EINGABE)
            VORSCHAU -> listOf(NACHWEIS)
            KATALOG -> listOf(RICHTLINIE)
            RICHTLINIE, APPS, EINGABE, REAKTIONEN, AUTOMATIK, CODES, UPDATE, WERTE, FRP_KONTEN,
            ANZEIGE,
            -> listOf(NACHWEIS)
            WAECHTER -> listOf(WAECHTER_DETAIL, MELDUNGEN, REAKTIONEN, AUTOMATIK, KIOSK)
            PROTOKOLL -> listOf(SICHERHEITSPROTOKOLL, WOCHENBERICHT, EXPORT, EXPORT_PRUEFEN)
            EINSTELLUNGEN -> listOf(PIN_AENDERN, CODES, WERTE, FRP_KONTEN, ANZEIGE, UPDATE, INFO)
            PIN_AENDERN, NACHWEIS -> listOf(PIN_VERGESSEN)
            else -> emptyList()
        }
}
