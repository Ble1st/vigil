package de.ble1st.vigil.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.ui.Oberflaeche
import de.ble1st.vigil.ui.einstellungen.Anzeige
import de.ble1st.vigil.ui.einstellungen.AnzeigeSeite
import de.ble1st.vigil.ui.einstellungen.ChecklisteViewModel
import de.ble1st.vigil.ui.einstellungen.Codes
import de.ble1st.vigil.ui.einstellungen.CodesSeite
import de.ble1st.vigil.ui.einstellungen.Einstellungen
import de.ble1st.vigil.ui.einstellungen.EinstellungenSeite
import de.ble1st.vigil.ui.einstellungen.EinstellungenViewModel
import de.ble1st.vigil.ui.einstellungen.Einstellungswege
import de.ble1st.vigil.ui.einstellungen.FrpKonten
import de.ble1st.vigil.ui.einstellungen.FrpKontenSeite
import de.ble1st.vigil.ui.einstellungen.GeraetPruefen
import de.ble1st.vigil.ui.einstellungen.GeraetPruefenSeite
import de.ble1st.vigil.ui.einstellungen.Info
import de.ble1st.vigil.ui.einstellungen.InfoSeite
import de.ble1st.vigil.ui.einstellungen.InfoViewModel
import de.ble1st.vigil.ui.einstellungen.Leihnutzer
import de.ble1st.vigil.ui.einstellungen.LeihnutzerSeite
import de.ble1st.vigil.ui.einstellungen.LeihnutzerViewModel
import de.ble1st.vigil.ui.einstellungen.Massnahmenwerte
import de.ble1st.vigil.ui.einstellungen.PinAendern
import de.ble1st.vigil.ui.einstellungen.PinAendernSeite
import de.ble1st.vigil.ui.einstellungen.PinAendernViewModel
import de.ble1st.vigil.ui.einstellungen.PinVergessen
import de.ble1st.vigil.ui.einstellungen.Update
import de.ble1st.vigil.ui.einstellungen.UpdateSeite
import de.ble1st.vigil.ui.einstellungen.UpdateViewModel
import de.ble1st.vigil.ui.einstellungen.WerteSeite
import de.ble1st.vigil.ui.frist.FristViewModel
import de.ble1st.vigil.ui.nachweis.BildschirmschutzBereitstellen
import de.ble1st.vigil.ui.nachweis.LocalCodesOeffnen
import de.ble1st.vigil.ui.nachweis.LocalPinVergessenOeffnen
import de.ble1st.vigil.ui.nachweis.Nachweis
import de.ble1st.vigil.ui.nachweis.NachweisSeite
import de.ble1st.vigil.ui.nachweis.NachweisViewModel
import de.ble1st.vigil.ui.protokoll.EntsperrTagRoute
import de.ble1st.vigil.ui.protokoll.EntsperrTagSeite
import de.ble1st.vigil.ui.protokoll.EntsperrchronikRoute
import de.ble1st.vigil.ui.protokoll.EntsperrchronikSeite
import de.ble1st.vigil.ui.protokoll.EntsperrchronikViewModel
import de.ble1st.vigil.ui.protokoll.Export
import de.ble1st.vigil.ui.protokoll.ExportPruefen
import de.ble1st.vigil.ui.protokoll.ExportPruefenSeite
import de.ble1st.vigil.ui.protokoll.ExportSeite
import de.ble1st.vigil.ui.protokoll.ExportViewModel
import de.ble1st.vigil.ui.protokoll.NetzverkehrAppRoute
import de.ble1st.vigil.ui.protokoll.NetzverkehrAppSeite
import de.ble1st.vigil.ui.protokoll.NetzverkehrRoute
import de.ble1st.vigil.ui.protokoll.NetzverkehrSeite
import de.ble1st.vigil.ui.protokoll.NetzverkehrViewModel
import de.ble1st.vigil.ui.protokoll.Protokoll
import de.ble1st.vigil.ui.protokoll.ProtokollSeite
import de.ble1st.vigil.ui.protokoll.ProtokollViewModel
import de.ble1st.vigil.ui.protokoll.Sicherheitsprotokoll
import de.ble1st.vigil.ui.protokoll.SicherheitsprotokollSeite
import de.ble1st.vigil.ui.protokoll.SicherheitsprotokollViewModel
import de.ble1st.vigil.ui.protokoll.Wochenbericht
import de.ble1st.vigil.ui.protokoll.WochenberichtSeite
import de.ble1st.vigil.ui.protokoll.WochenberichtViewModel
import de.ble1st.vigil.ui.schutz.Apps
import de.ble1st.vigil.ui.schutz.AppsSeite
import de.ble1st.vigil.ui.schutz.AppsViewModel
import de.ble1st.vigil.ui.schutz.Eingabe
import de.ble1st.vigil.ui.schutz.EingabeSeite
import de.ble1st.vigil.ui.schutz.Katalog
import de.ble1st.vigil.ui.schutz.KatalogSeite
import de.ble1st.vigil.ui.schutz.Richtlinie
import de.ble1st.vigil.ui.schutz.RichtlinieSeite
import de.ble1st.vigil.ui.schutz.Schutz
import de.ble1st.vigil.ui.schutz.SchutzSeite
import de.ble1st.vigil.ui.schutz.SchutzViewModel
import de.ble1st.vigil.ui.schutz.Vorschau
import de.ble1st.vigil.ui.start.Einfuehrung
import de.ble1st.vigil.ui.start.EinfuehrungSeite
import de.ble1st.vigil.ui.start.EinfuehrungViewModel
import de.ble1st.vigil.ui.start.NichtVerwaltet
import de.ble1st.vigil.ui.start.NichtVerwaltetSeite
import de.ble1st.vigil.ui.start.Start
import de.ble1st.vigil.ui.start.StartSeite
import de.ble1st.vigil.ui.start.StartViewModel
import de.ble1st.vigil.ui.waechter.Automatik
import de.ble1st.vigil.ui.waechter.AutomatikSeite
import de.ble1st.vigil.ui.waechter.AutomatikViewModel
import de.ble1st.vigil.ui.waechter.Kiosk
import de.ble1st.vigil.ui.waechter.KioskSeite
import de.ble1st.vigil.ui.waechter.KioskViewModel
import de.ble1st.vigil.ui.waechter.Meldungen
import de.ble1st.vigil.ui.waechter.MeldungenSeite
import de.ble1st.vigil.ui.waechter.MeldungenViewModel
import de.ble1st.vigil.ui.waechter.Reaktionen
import de.ble1st.vigil.ui.waechter.ReaktionenSeite
import de.ble1st.vigil.ui.waechter.ReaktionenViewModel
import de.ble1st.vigil.ui.waechter.Waechter
import de.ble1st.vigil.ui.waechter.WaechterDetail
import de.ble1st.vigil.ui.waechter.WaechterDetailSeite
import de.ble1st.vigil.ui.waechter.WaechterSeite
import de.ble1st.vigil.ui.waechter.WaechterViewModel
import de.ble1st.vigil.ui.waechter.Waechterwege

/**
 * Der NavHost der MainActivity (Plan §3.3): typsichere `@Serializable`-Routen, Startziel [Start]; je Seite ein
 * ViewModel, Zustand als `StateFlow`. Seit M7 Dl. 1 hat **jede** Route eine echte Seite (keine Platzhalter mehr,
 * Konsist). Stellt den Bildschirmschutz für Dialoge bereit (E-50).
 *
 * **ViewModels sind bewusst je Seite (je Back-Stack-Eintrag) eigen** – auch `SchutzViewModel` (Schutz, Vorschau,
 * Katalog, Richtlinie) und `EinstellungenViewModel` (Einstellungen, Eingabe, Codes, Maßnahmenwerte, FRP-Konten)
 * kommen mehrfach vor und werden nicht geteilt: (1) jede Instanz trägt einen eigenen `Nachweisfluss` mit
 * Dialogzustand (PIN, Wort, Urteil) und Auftragsstand (`laeuft`, `ergebnis`, `abgebrochen`, `meldung`) – geteilt
 * erschiene derselbe Dialog bzw. „Ausgeführt“ auf zwei Seiten, und ein laufender Auftrag sperrte die andere Seite;
 * (2) `EinstellungenZustand.codes` hält die neuen Wiederherstellungscodes im Klartext nur bis „notiert“ – ein
 * geteiltes ViewModel ließe sie über die Seite hinaus am Leben; (3) Eltern-Eintrag per `getBackStackEntry` wäre
 * nicht immer da (Meldeziele, Sicherheitsprotokoll → Richtlinie). Jede Seite liest ihre Lage beim Anzeigen neu
 * (`laden()`), es geht also nichts verloren – nur ein Lesevorgang mehr.
 */
@Composable
fun VigilNavigation(
    abh: Oberflaeche,
    modifier: Modifier = Modifier,
    nav: NavHostController = rememberNavController(),
    ziel: Meldungsziel? = null,
    zusatz: List<Zusatzseite> = emptyList(),
) {
    val oeffnen: (Seite) -> Unit = { nav.navigate(it.route) }
    val zurueck: () -> Unit = { nav.popBackStack() }
    StartWiederherstellen(nav)
    // Antippen einer Benachrichtigung (E-59): `Meldungen` oder `Waechter/{id}`, je Antippen einmal.
    LaunchedEffect(ziel) {
        val z = ziel?.ziel ?: return@LaunchedEffect
        meldezielRoute(z)?.let { nav.meldezielOeffnen(it) }
    }
    CompositionLocalProvider(
        LocalCodesOeffnen provides { nav.navigate(Codes) },
        LocalPinVergessenOeffnen provides { nav.navigate(PinVergessen) },
    ) {
        BildschirmschutzBereitstellen({ abh.bildschirmschutz }) {
            Ziele(abh, nav, modifier, oeffnen, zurueck, zusatz)
        }
    }
}

/** Route eines Meldeziels (`Meldeziel.EXTRA`); `null` = unbekanntes Ziel (nichts öffnen). */
internal fun meldezielRoute(z: String): Any? {
    val id = Meldeziel.waechterId(z)
    return when {
        id != null -> WaechterDetail(id)
        z == Meldeziel.MELDUNGEN -> Meldungen
        z == Meldeziel.APPS -> Apps
        z == Meldeziel.EXPORT -> Export
        z == Meldeziel.WOCHENBERICHT -> Wochenbericht
        z == Meldeziel.UPDATE -> Update
        z == Meldeziel.INFO -> Info
        z == Meldeziel.LEIHNUTZER -> Leihnutzer
        else -> null
    }
}

/**
 * **O-4 (Feature-Test 5, 1.1.5): ein Meldeziel ersetzt alles über der Startseite.** Bis 1.1.4 legte sich jede per
 * Mitteilung (bzw. `am start … ZIEL`) geöffnete Seite auf den Rückstapel – nach 31 Zielen brauchte es über 20 × Zurück
 * bis zur Startseite. Jetzt bleibt höchstens „Startseite → Ziel“: ein Zurück führt zur Startseite, die oben beginnt
 * (1.1.4, M-1). Wie ein Zurück verwirft das auch eine offene Unterseite (etwa eine PIN-Eingabe); die Einführung setzt
 * am ersten offenen Schritt fort (ihr Stand ist gespeichert).
 */
internal fun NavHostController.meldezielOeffnen(route: Any) = navigate(route) {
    popUpTo<Start> { inclusive = false }
    launchSingleTop = true
}

/**
 * BF-09: Ein NavHost ohne Ziel zeichnet nichts (leere Oberfläche). Bleibt der Stapel einmal ohne Seite (letzte Seite
 * abgeräumt, wiederhergestellter Zustand ohne gültiges Ziel), geht es zurück auf die Startseite – nie ein leerer
 * Bildschirm. Vor dem ersten Ziel (Graph noch nicht gesetzt) wird nichts angefasst.
 */
@Composable
internal fun StartWiederherstellen(nav: NavHostController) {
    val aktuell by nav.currentBackStackEntryAsState()
    var gesehen by remember(nav) { mutableStateOf(false) }
    LaunchedEffect(aktuell) {
        if (aktuell != null) {
            gesehen = true
        } else if (gesehen) {
            nav.navigate(Start) { launchSingleTop = true }
        }
    }
}

/** Die Routentabelle: je Route ein Ziel. */
@Composable
private fun Ziele(
    abh: Oberflaeche,
    nav: NavHostController,
    modifier: Modifier,
    oeffnen: (Seite) -> Unit,
    zurueck: () -> Unit,
    zusatz: List<Zusatzseite>,
) {
    NavHost(navController = nav, startDestination = Start, modifier = modifier) {
        composable<Start> { StartSeite(viewModel { StartViewModel(abh) }, onOeffnen = oeffnen) }
        composable<Einfuehrung> {
            EinfuehrungSeite(viewModel { EinfuehrungViewModel(abh) }) {
                nav.navigate(Start) { popUpTo<Start> { inclusive = true } }
            }
        }
        composable<NichtVerwaltet> { NichtVerwaltetSeite(zurueck = zurueck) }
        composable<Schutz> {
            SchutzSeite(
                viewModel { SchutzViewModel(abh) },
                zurueck,
                { nav.navigate(Katalog) },
                { nav.navigate(Apps) },
                { nav.navigate(Eingabe) },
            )
        }
        // Die Vorschau (exakter Diff + Anwenden) steht auf der Stufen-Seite selbst; die Route führt dorthin.
        composable<Vorschau> {
            SchutzSeite(viewModel { SchutzViewModel(abh) }, zurueck, onKatalog = { nav.navigate(Katalog) })
        }
        composable<Katalog> {
            KatalogSeite(viewModel { SchutzViewModel(abh) }, zurueck) { id -> nav.navigate(Richtlinie(id.wert)) }
        }
        composable<Richtlinie> {
            val id = it.toRoute<Richtlinie>().id
            RichtlinieSeite(
                viewModel { SchutzViewModel(abh, abh) },
                id,
                zurueck,
                onWerte = { nav.navigate(Massnahmenwerte) },
                onAnzeige = { nav.navigate(Anzeige) },
                fristen = viewModel { FristViewModel(abh) },
            )
        }
        composable<Apps> { AppsSeite(viewModel { AppsViewModel(abh) }, zurueck) }
        composable<Eingabe> { EingabeSeite(viewModel { EinstellungenViewModel(abh, abh) }, zurueck) }
        composable<Waechter> {
            WaechterSeite(
                viewModel { WaechterViewModel(abh) },
                zurueck,
                { w -> nav.navigate(WaechterDetail(w.name)) },
                { nav.navigate(Meldungen) },
                { nav.navigate(Reaktionen) },
                { nav.navigate(Automatik) },
                { nav.navigate(Kiosk) },
            )
        }
        composable<WaechterDetail> {
            // F-Netzprotokoll-Auswertung (1.1.0): Wege zu Netzverkehr, einer Richtlinie und den Apps.
            val wege = Waechterwege(
                netzverkehr = { nav.navigate(NetzverkehrRoute) },
                richtlinie = { id -> nav.navigate(Richtlinie(id)) },
                apps = { nav.navigate(Apps) },
            )
            WaechterDetailSeite(viewModel { WaechterViewModel(abh) }, it.toRoute<WaechterDetail>().id, zurueck, wege)
        }
        composable<Meldungen> { MeldungenSeite(viewModel { MeldungenViewModel(abh) }, zurueck) }
        composable<Reaktionen> { ReaktionenSeite(viewModel { ReaktionenViewModel(abh) }, zurueck) }
        composable<Automatik> {
            AutomatikSeite(viewModel { AutomatikViewModel(abh) }, zurueck) { nav.navigate(Schutz) }
        }
        composable<Kiosk> { KioskSeite(viewModel { KioskViewModel(abh) }, zurueck) }
        composable<Protokoll> {
            ProtokollSeite(
                viewModel { ProtokollViewModel(abh) },
                zurueck,
                export = { nav.navigate(Export) },
                sicherheitsprotokoll = { nav.navigate(Sicherheitsprotokoll) },
                wochenbericht = { nav.navigate(Wochenbericht) },
                netzverkehr = { nav.navigate(NetzverkehrRoute) },
                entsperrchronik = { nav.navigate(EntsperrchronikRoute) },
            )
        }
        composable<Sicherheitsprotokoll> {
            SicherheitsprotokollSeite(viewModel { SicherheitsprotokollViewModel(abh) }, zurueck) {
                nav.navigate(Richtlinie(SICHERHEITSPROTOKOLL_ID))
            }
        }
        composable<Wochenbericht> { WochenberichtSeite(viewModel { WochenberichtViewModel(abh) }, zurueck) }
        composable<Export> {
            ExportSeite(viewModel { ExportViewModel(abh) }, zurueck) { nav.navigate(ExportPruefen) }
        }
        composable<ExportPruefen> { ExportPruefenSeite(viewModel { ExportViewModel(abh) }, zurueck) }
        // --- Auswerter: Netzverkehr (Domains je App) und Entsperr-Chronik ---
        composable<NetzverkehrRoute> {
            NetzverkehrSeite(
                viewModel { NetzverkehrViewModel(abh) },
                zurueck,
                app = { p -> nav.navigate(NetzverkehrAppRoute(p)) },
                richtlinie = { nav.navigate(Richtlinie(NETZPROTOKOLL_ID)) },
            )
        }
        composable<NetzverkehrAppRoute> {
            NetzverkehrAppSeite(viewModel {
                NetzverkehrViewModel(abh)
            }, it.toRoute<NetzverkehrAppRoute>().paket, zurueck)
        }
        composable<EntsperrchronikRoute> {
            EntsperrchronikSeite(
                viewModel { EntsperrchronikViewModel(abh) },
                zurueck,
                tag = { t -> nav.navigate(EntsperrTagRoute(t)) },
                richtlinie = { nav.navigate(Richtlinie(SICHERHEITSPROTOKOLL_ID)) },
            )
        }
        composable<EntsperrTagRoute> {
            EntsperrTagSeite(viewModel { EntsperrchronikViewModel(abh) }, it.toRoute<EntsperrTagRoute>().tag, zurueck)
        }
        composable<Einstellungen> {
            val wege = Einstellungswege(
                pinAendern = { nav.navigate(PinAendern) },
                codes = { nav.navigate(Codes) },
                werte = { nav.navigate(Massnahmenwerte) },
                frpKonten = { nav.navigate(FrpKonten) },
                anzeige = { nav.navigate(Anzeige) },
                geraetPruefen = { nav.navigate(GeraetPruefen) },
                info = { nav.navigate(Info) },
                update = { nav.navigate(Update) },
                pinPruefen = { nav.navigate(Nachweis) },
                export = { nav.navigate(Export) },
                zusatz = zusatz.mapIndexed { i, z -> z.titel to { nav.navigate(Zusatzseite.route(i)) } },
                leihnutzer = { nav.navigate(Leihnutzer) },
            )
            EinstellungenSeite(viewModel { EinstellungenViewModel(abh, checkliste = abh) }, zurueck, wege)
        }
        composable<Codes> { CodesSeite(viewModel { EinstellungenViewModel(abh) }, zurueck) }
        composable<PinAendern> { PinAendernSeite(viewModel { PinAendernViewModel(abh) }, zurueck) }
        composable<PinVergessen> { PinAendernSeite(viewModel { PinAendernViewModel(abh, mitCode = true) }, zurueck) }
        composable<Massnahmenwerte> { WerteSeite(viewModel { EinstellungenViewModel(abh) }, zurueck) }
        composable<FrpKonten> { FrpKontenSeite(viewModel { EinstellungenViewModel(abh) }, zurueck) }
        composable<Anzeige> { AnzeigeSeite(viewModel { EinstellungenViewModel(abh) }, zurueck) }
        composable<GeraetPruefen> { GeraetPruefenSeite(viewModel { ChecklisteViewModel(abh) }, zurueck) }
        composable<Update> { UpdateSeite(viewModel { UpdateViewModel(abh) }, zurueck) }
        composable<Info> { InfoSeite(viewModel { InfoViewModel(abh) }, zurueck) }
        composable<Nachweis> { NachweisSeite(viewModel { NachweisViewModel(abh) }, zurueck) }
        composable<Leihnutzer> { LeihnutzerSeite(viewModel { LeihnutzerViewModel(abh) }, zurueck) }
        zusatz.forEachIndexed { i, z -> composable(Zusatzseite.route(i)) { z.inhalt(zurueck) } }
    }
}

/**
 * Ziel aus einer Benachrichtigung ([Meldeziel]); [nummer] unterscheidet zwei Antipp-Vorgänge mit gleichem Ziel,
 * damit jedes Antippen genau einmal navigiert.
 */
data class Meldungsziel(val ziel: String, val nummer: Long)

/** Richtlinie „Sicherheitsprotokoll“ (Weg von der Seite Sicherheitsprotokoll, wenn es nicht im Soll ist). */
private const val SICHERHEITSPROTOKOLL_ID = "security_logging"

/** Richtlinie „Netzprotokoll“ (Weg von der Seite Netzverkehr, wenn es nicht im Soll ist). */
private const val NETZPROTOKOLL_ID = "network_logging"
