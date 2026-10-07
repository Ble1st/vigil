package de.ble1st.vigil.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.einstellungen.Codes
import de.ble1st.vigil.ui.einstellungen.Einstellungen
import de.ble1st.vigil.ui.einstellungen.Info
import de.ble1st.vigil.ui.einstellungen.Update
import de.ble1st.vigil.ui.gemeinsam.NachweisPlatzhalter
import de.ble1st.vigil.ui.gemeinsam.PlatzhalterSeite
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

/**
 * Der NavHost der MainActivity (Plan §3.3): typsichere `@Serializable`-Routen, Startziel [Start],
 * Nachweis als Dialog-Route. M0: jede Route zeigt ihren Platzhalter.
 */
@Composable
fun VigilNavigation(
    modifier: Modifier = Modifier,
    nav: NavHostController = rememberNavController(),
) {
    val oeffnen: (Seite) -> Unit = { nav.navigate(it.route) }
    val zurueck: () -> Unit = { nav.popBackStack() }

    @Composable
    fun Platzhalter(seite: Seite, detail: String? = null) =
        PlatzhalterSeite(seite = seite, onOeffnen = oeffnen, zurueck = zurueck, detail = detail)

    NavHost(navController = nav, startDestination = Start, modifier = modifier) {
        composable<Start> { PlatzhalterSeite(seite = Seite.START, onOeffnen = oeffnen, zurueck = null) }
        composable<Einfuehrung> {
            Platzhalter(Seite.EINFUEHRUNG, stringResource(R.string.detail_schritt, it.toRoute<Einfuehrung>().schritt))
        }
        composable<NichtVerwaltet> { Platzhalter(Seite.NICHT_VERWALTET) }
        composable<Schutz> { Platzhalter(Seite.SCHUTZ) }
        composable<Vorschau> { Platzhalter(Seite.VORSCHAU) }
        composable<Katalog> { Platzhalter(Seite.KATALOG) }
        composable<Richtlinie> {
            Platzhalter(Seite.RICHTLINIE, stringResource(R.string.detail_id, it.toRoute<Richtlinie>().id))
        }
        composable<Apps> { Platzhalter(Seite.APPS) }
        composable<Eingabe> { Platzhalter(Seite.EINGABE) }
        composable<Waechter> { Platzhalter(Seite.WAECHTER) }
        composable<WaechterDetail> {
            Platzhalter(Seite.WAECHTER_DETAIL, stringResource(R.string.detail_id, it.toRoute<WaechterDetail>().id))
        }
        composable<Meldungen> { Platzhalter(Seite.MELDUNGEN) }
        composable<Reaktionen> { Platzhalter(Seite.REAKTIONEN) }
        composable<Automatik> { Platzhalter(Seite.AUTOMATIK) }
        composable<Kiosk> { Platzhalter(Seite.KIOSK) }
        composable<Protokoll> { Platzhalter(Seite.PROTOKOLL) }
        composable<Sicherheitsprotokoll> { Platzhalter(Seite.SICHERHEITSPROTOKOLL) }
        composable<Wochenbericht> { Platzhalter(Seite.WOCHENBERICHT) }
        composable<Export> { Platzhalter(Seite.EXPORT) }
        composable<ExportPruefen> { Platzhalter(Seite.EXPORT_PRUEFEN) }
        composable<Einstellungen> { Platzhalter(Seite.EINSTELLUNGEN) }
        composable<Codes> { Platzhalter(Seite.CODES) }
        composable<Update> { Platzhalter(Seite.UPDATE) }
        composable<Info> { Platzhalter(Seite.INFO) }
        dialog<Nachweis> { NachweisPlatzhalter(onSchliessen = zurueck) }
    }
}
