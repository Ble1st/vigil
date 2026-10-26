package de.ble1st.vigil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.nutzer.Leihnutzerstatus
import de.ble1st.vigil.kern.nutzer.Nutzerlage
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.einstellungen.AnzeigeInhalt
import de.ble1st.vigil.ui.einstellungen.EinstellungenInhalt
import de.ble1st.vigil.ui.einstellungen.EinstellungenZustand
import de.ble1st.vigil.ui.einstellungen.Einstellungswege
import de.ble1st.vigil.ui.einstellungen.InfoInhalt
import de.ble1st.vigil.ui.einstellungen.LeihnutzerGastSeite
import de.ble1st.vigil.ui.einstellungen.LeihnutzerInhalt
import de.ble1st.vigil.ui.einstellungen.LeihnutzerZustand
import de.ble1st.vigil.ui.einstellungen.PinAendernInhalt
import de.ble1st.vigil.ui.einstellungen.PinAendernZustand
import de.ble1st.vigil.ui.einstellungen.PinPhase
import de.ble1st.vigil.ui.einstellungen.Pineingabe
import de.ble1st.vigil.ui.einstellungen.WerteInhalt
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.nachweis.KachelEntschaerfenInhalt
import de.ble1st.vigil.ui.nachweis.KachelPhase
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import de.ble1st.vigil.ui.nachweis.PinInhalt
import de.ble1st.vigil.ui.nachweis.UrteilInhalt
import de.ble1st.vigil.ui.protokoll.ProtokollInhalt
import de.ble1st.vigil.ui.protokoll.ProtokollZustand
import de.ble1st.vigil.ui.protokoll.Protokollaktionen
import de.ble1st.vigil.ui.protokoll.SicherheitsprotokollInhalt
import de.ble1st.vigil.ui.protokoll.SicherheitsprotokollZustand
import de.ble1st.vigil.ui.schutz.AppsInhalt
import de.ble1st.vigil.ui.schutz.AppsZustand
import de.ble1st.vigil.ui.schutz.Appsaktionen
import de.ble1st.vigil.ui.schutz.EingabeInhalt
import de.ble1st.vigil.ui.schutz.KatalogInhalt
import de.ble1st.vigil.ui.schutz.RichtlinieInhalt
import de.ble1st.vigil.ui.schutz.SchutzInhalt
import de.ble1st.vigil.ui.schutz.SchutzZustand
import de.ble1st.vigil.ui.schutz.Schutzaktionen
import de.ble1st.vigil.ui.schutz.Stufenlogik
import de.ble1st.vigil.ui.start.EinfuehrungInhalt
import de.ble1st.vigil.ui.start.EinfuehrungZustand
import de.ble1st.vigil.ui.start.Einfuehrungsaktionen
import de.ble1st.vigil.ui.start.Einfuehrungslage
import de.ble1st.vigil.ui.start.Lage
import de.ble1st.vigil.ui.start.Schritt
import de.ble1st.vigil.ui.start.StartInhalt
import de.ble1st.vigil.ui.start.StartViewModel
import de.ble1st.vigil.ui.start.StartZustand
import de.ble1st.vigil.ui.start.Stufenvorschau
import de.ble1st.vigil.ui.waechter.MeldungenInhalt
import de.ble1st.vigil.ui.waechter.MeldungenZustand
import de.ble1st.vigil.ui.waechter.Meldungsaktionen
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import de.ble1st.vigil.ui.waechter.Waechterlogik
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Roborazzi-Referenzbilder der Seiten (M3 Dl. 1–3, M4 Dl. 4) hell und dunkel; dabei kein abgeschnittener Text.
 * Aufnehmen:
 * `./gradlew :ui:recordRoborazziDebug` (in CI nur aufnehmen, kein Vergleich). Dialoge werden als Inhalt ohne
 * eigenes Fenster aufgenommen (`PinInhalt`, `UrteilInhalt`; ein Dialog wäre ein zweites Fenster).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h1400dp-mdpi")
class SeitenBilderTest {
    @get:Rule
    val regel = createComposeRule()

    private fun bild(name: String, inhalt: @Composable () -> Unit) {
        var dunkel by mutableStateOf(false)
        regel.setContent { VigilTheme(dunkel = dunkel) { inhalt() } }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            regel.onRoot().captureRoboImage("src/test/screenshots/${name}_${if (d) "dunkel" else "hell"}.png")
        }
    }

    /**
     * M7 Dl. 2: dieselbe Seite bei **200 % Schrift** (hell), Bild `<name>_200.png`; kein Text abgeschnitten.
     * Die zehn wichtigsten Seiten (Start, Schutz, Katalog, Wächter, Meldungen, Protokoll, Export, Einstellungen, Info,
     * PIN-Abfrage) – Plan §6.1 „Komponentenkatalog hell/dunkel/200 %“.
     */
    private fun bild200(name: String, inhalt: @Composable () -> Unit) {
        regel.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = 2f)) {
                VigilTheme(dunkel = false) { inhalt() }
            }
        }
        regel.zeichneFrame()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onRoot().captureRoboImage("src/test/screenshots/${name}_200.png")
    }

    private val lage =
        Lage(true, false, Stufe.FESTUNG, 0, 1_760_000_000_000L, Kettenbefund.Intakt(42), codesUebrig = 5)
    private val einf = Einfuehrungslage(true, true, true, true, null, false, 5, true, false)

    private fun start(l: Lage) = StartZustand(l, StartViewModel.aussage(l))

    @Test fun startGeschuetzt() = bild("start_festung") { StartInhalt(start(lage)) {} }

    @Test fun startEinfuehrungOffen() =
        bild("start_einfuehrung") { StartInhalt(start(lage.copy(einfuehrungOffen = true, stufe = null))) {} }

    /** Feature-Test 4 (1.1.4): Startseite mit Ausfall – das Banner „Ausfall“ oben, darunter „Zu den Wächtern“. */
    @Test fun startAusfall() = bild("start_ausfall") {
        StartInhalt(start(lage.copy(ausfaelle = listOf(Waechter.BOOT_INTEGRITAET)))) {}
    }

    @Test fun startAdbOffen() = bild("start_adb_offen") {
        StartInhalt(start(lage.copy(stufe = Stufe.ALLTAG, adbSperreOffen = true, codesUebrig = 1))) {}
    }

    @Test fun protokoll() = bild("protokoll") {
        val z = ProtokollZustand(Beispielprotokoll.zeilen, true, Kettenbefund.Intakt(120), sichtbar = 8)
        ProtokollInhalt(z, {}, Protokollaktionen())
    }

    @Test fun codeEingabe() {
        val fluss = Nachweisfluss(TestOberflaeche(), MainScope()) { _: Ergebnis? -> }
        bild("nachweis_code") { PinInhalt(Dialogzustand.Pin(codeMoeglich = true, code = true), fluss) }
    }

    @Test fun nichtVerwaltet() = bild("nicht_verwaltet") { StartInhalt(start(lage.copy(deviceOwner = false))) {} }

    @Test fun einfuehrungPin() = bild("einfuehrung_pin") {
        EinfuehrungInhalt(EinfuehrungZustand(Schritt.PIN, einf, pinZiffern = 4), false, Einfuehrungsaktionen())
    }

    @Test fun einfuehrungCodes() = bild("einfuehrung_codes") {
        // Beispiel, keine echten Codes.
        val codes = listOf("ABCD-EFGH", "JKLM-NPQR", "STUV-WXYZ", "2345-6789", "HJKL-MNPQ")
        EinfuehrungInhalt(EinfuehrungZustand(Schritt.CODES, einf, codes = codes), false, Einfuehrungsaktionen())
    }

    @Test fun einfuehrungStufe() {
        val ui = TestOberflaeche()
        val v = Stufe.entries.associateWith { s -> runBlocking { ui.vorschau(s, true) } }
        bild("einfuehrung_stufe") { StufenInhalt(v) }
    }

    @Composable
    private fun StufenInhalt(v: Map<Stufe, Stufenvorschau>) {
        EinfuehrungInhalt(
            EinfuehrungZustand(Schritt.STUFE, einf, vorschau = v, gewaehlt = Stufe.ALLTAG),
            false,
            Einfuehrungsaktionen(),
        )
    }

    @Test fun einfuehrungAbschluss() = bild("einfuehrung_abschluss") {
        EinfuehrungInhalt(EinfuehrungZustand(Schritt.ABSCHLUSS, einf), false, Einfuehrungsaktionen())
    }

    @Test fun nachweisGesperrt() {
        val fluss = Nachweisfluss(TestOberflaeche(), MainScope()) { _: Ergebnis? -> }
        bild("nachweis_pin") { PinInhalt(Dialogzustand.Pin(ziffern = 0, sperreRestS = 28, fehlversuche = 5), fluss) }
    }

    private fun schutz(): SchutzZustand {
        val ui = TestOberflaeche().apply { wahl = Richtlinienwahl(Stufe.FESTUNG) }
        val l = checkNotNull(runBlocking { ui.schutzlage() })
        return SchutzZustand(l, true, Stufenlogik.entwurf(l.wahl).copy(stufe = Stufe.ALLTAG, adbSperre = false))
    }

    @Test fun schutzStufe() = bild("schutz_stufe") { SchutzInhalt(schutz(), {}, Schutzaktionen()) }

    @Test fun katalog() = bild("katalog") { KatalogInhalt(schutz(), {}) {} }

    @Test fun richtlinie() = bild("richtlinie") { RichtlinieInhalt(schutz(), "debugging", {}, {}) { _, _ -> } }

    private fun einstellungen(): EinstellungenZustand {
        val ui = TestOberflaeche().apply { wahl = Richtlinienwahl(Stufe.FESTUNG) }
        return EinstellungenZustand(runBlocking { ui.einstellungslage() })
    }

    @Test fun einstellungenSeite() = bild("einstellungen") {
        EinstellungenInhalt(einstellungen(), {}, Einstellungswege(), {}, {}) {}
    }

    @Test fun werteSeite() = bild("werte") { WerteInhalt(einstellungen(), {}) {} }

    /** 0.9.7: Anzeige auf dem Sperrbildschirm – beide Werte gesetzt, Richtlinien im Soll, Gerät stimmt überein. */
    @Test fun anzeigeSeite() = bild("anzeige") {
        val w = Einstellwerte(
            organisationsname = "Familie Muster",
            sperrbildschirmText = "Gefunden? Bitte melden:\n+49 170 1234567",
        )
        val l = runBlocking { TestOberflaeche().einstellungslage() }.copy(
            werte = w,
            soll = Einstellwerte.ANZEIGE_IDS,
            anzeigeIst = Einstellwerte.ANZEIGE_IDS.associateWith { true },
        )
        AnzeigeInhalt(EinstellungenZustand(l), {}) {}
    }

    /** N20: Checkliste „Gerät prüfen“ – ein Befund an, Entwickleroptionen aus, zwei Punkte abgehakt. */
    @Test fun geraetPruefenSeite() = bild("geraet_pruefen") {
        val l = de.ble1st.vigil.ui.einstellungen.Checklistenlage(
            passwoerterSichtbar = true,
            entwickleroptionen = false,
            usbDebugging = false,
            erledigt = mapOf("sim_pin" to 1_760_000_000_000L, "codes_verwahrt" to 1_760_000_000_000L),
        )
        de.ble1st.vigil.ui.einstellungen.GeraetPruefenInhalt(
            de.ble1st.vigil.ui.einstellungen.ChecklisteZustand(l, gelesen = true),
            {},
            { _, _ -> },
        ) {}
    }

    @Test fun urteil() = bild("urteil") {
        VigilKarte { UrteilInhalt(listOf(Pruefcode.L1_ADB_BESTAETIGEN, Pruefcode.FAKTEN_UNLESBAR), "") }
    }

    @Test fun info() = bild("info") {
        val l = runBlocking { TestOberflaeche().einstellungslage() }
        InfoInhalt(l.copy(versionName = "0.4.0", versionCode = 4, buildTyp = "debug"), {})
    }

    @Test fun kachelNeustart() = bild("kachel_neustart") {
        KachelEntschaerfenInhalt(Kachelart.NEUSTART, KachelPhase.NEUSTART, false, {}, {})
    }

    @Test fun kachelGesperrt() = bild("kachel_gesperrt") {
        KachelEntschaerfenInhalt(Kachelart.USB_UEBERTRAGUNG, KachelPhase.GESPERRT, false, {}, {})
    }

    @Test fun pinVergessen() = bild("pin_vergessen") {
        PinAendernInhalt(PinAendernZustand(phase = PinPhase.CODE, mitCode = true), false, {}, Pineingabe())
    }

    // --- M4 Dl. 4: Wächter, Wächter-Detail, Meldungen, Apps, Eingabe, Sicherheitsprotokoll ---

    private val waechterZustand =
        WaechterZustand(M4Beispiele.waechter, gelesen = true, zeilen = M4Beispiele.zeilen)

    @Test fun waechter() = bild("waechter") { WaechterInhalt(waechterZustand, {}, {}, {}, {}) }

    @Test fun waechterDetail() = bild("waechter_detail") {
        WaechterDetailInhalt(waechterZustand, Waechter.BEDIENUNGSHILFEN.name, {}, {}, {})
    }

    @Test fun meldungen() = bild("meldungen") {
        val m = Waechterlogik.meldungen(M4Beispiele.zeilen)
        val gelesen = m.filter { it.n == 1L }.map { it.marke }.toSet()
        MeldungenInhalt(MeldungenZustand(m, true, marken = gelesen), {}, Meldungsaktionen())
    }

    @Test fun apps() = bild("apps") { AppsInhalt(AppsZustand(M4Beispiele.apps, true), {}, Appsaktionen()) }

    @Test fun appDetail() = bild("app_detail") {
        AppsInhalt(AppsZustand(M4Beispiele.apps, true, detail = M4Beispiele.app.paket), {}, Appsaktionen())
    }

    /** Kamera zurückgegeben, nicht erteilt: Hinweis „selbst erteilen“ und Knopf zu den App-Einstellungen. */
    @Test fun appDetailZurueckgegeben() = bild("app_detail_zurueckgegeben") {
        val app = M4Beispiele.app.copy(
            entzogen = setOf(M4Beispiele.KONTAKTE),
            zurueckgegeben = setOf(M4Beispiele.KAMERA),
        )
        AppsInhalt(AppsZustand(M4Beispiele.apps.copy(apps = listOf(app)), true, detail = app.paket), {}, Appsaktionen())
    }

    @Test fun eingabe() = bild("eingabe") { EingabeInhalt(M4Beispiele.eingabe, emptySet(), false, {}) { _, _ -> } }

    // --- M5 Dl. 4: Reaktionen, Automatik ---

    @Test fun reaktionen() = bild("reaktionen") {
        val b = de.ble1st.vigil.kern.reaktion.Belegung.STANDARD.mit(
            de.ble1st.vigil.kern.ereignis.Ereignisart.OFFLINE_SEIT,
            setOf(
                de.ble1st.vigil.kern.reaktion.Reaktion(de.ble1st.vigil.kern.reaktion.Aktion.MELDEN),
                de.ble1st.vigil.kern.reaktion.Reaktion(de.ble1st.vigil.kern.reaktion.Aktion.SPERREN),
            ),
        )
        de.ble1st.vigil.ui.waechter.ReaktionenInhalt(
            de.ble1st.vigil.ui.waechter.ReaktionenZustand(b, gelesen = true),
            {},
            de.ble1st.vigil.ui.waechter.Reaktionsbedienung(),
        )
    }

    @Test fun automatik() = bild("automatik") {
        val s = runBlocking { TestOberflaeche().automatikstand() }
        de.ble1st.vigil.ui.waechter.AutomatikInhalt(
            de.ble1st.vigil.ui.waechter.AutomatikZustand(s, gelesen = true),
            {},
            {},
            de.ble1st.vigil.ui.waechter.Automatikbedienung(),
        )
    }

    @Test fun sicherheitsprotokoll() = bild("sicherheitsprotokoll") {
        SicherheitsprotokollInhalt(SicherheitsprotokollZustand(M4Beispiele.sicherheit, true), {}, {}, {}, {})
    }

    // M6 Dl. 3: Wochenbericht, Export und ExportPruefen (fehlten in Dl. 2), hell und dunkel.
    @Test fun wochenbericht() = bild("wochenbericht") {
        de.ble1st.vigil.ui.protokoll.WochenberichtInhalt(
            de.ble1st.vigil.ui.protokoll.WochenberichtZustand(M6Beispiele.berichte, gelesen = true),
            {},
        ) {}
    }

    @Test fun export() = bild("export") {
        de.ble1st.vigil.ui.protokoll.ExportInhalt(
            de.ble1st.vigil.ui.protokoll.ExportZustand(M6Beispiele.exportbild, gelesen = true),
            {},
            {},
            {},
            {},
        )
    }

    @Test fun exportPruefen() = bild("export_pruefen") {
        de.ble1st.vigil.ui.protokoll.ExportPruefenInhalt(
            de.ble1st.vigil.ui.protokoll.ExportZustand(befund = M6Beispiele.intakt, geprueft = true),
            {},
            {},
        )
    }

    // --- M7 Dl. 2: Update und Info mit Betriebslage (neu aufgenommen), 200 % für die zehn wichtigsten Seiten ---

    private val betrieb = de.ble1st.vigil.ui.einstellungen.Betriebsbild(
        signatur = de.ble1st.vigil.kern.betrieb.Signaturstatus.KEIN_FINGERABDRUCK,
        integritaet = emptyList(),
        fingerabdruckKurz = "AB:AB:AB:AB … AB:AB:AB:AB",
        releaseKurz = null,
        backup = false,
        keystoreStufe = "TEE",
        selbstschutz = false to false,
        selbstschutzImSoll = false,
        prozessenden = emptyList(),
    )

    private fun infoInhalt(): @Composable () -> Unit {
        val l = runBlocking { TestOberflaeche().einstellungslage() }
        return { InfoInhalt(l.copy(versionName = "0.8.0", versionCode = 8, buildTyp = "debug"), {}, betrieb) }
    }

    @Test fun infoBetrieb() = bild("info_betrieb", infoInhalt())

    @Test fun update() = bild("update") {
        de.ble1st.vigil.ui.einstellungen.UpdateInhalt(
            de.ble1st.vigil.ui.einstellungen.UpdateZustand(
                de.ble1st.vigil.ui.einstellungen.Updatebild(
                    "0.8.0",
                    8,
                    true,
                    null,
                    letztes = null,
                    start = null,
                    sitzungOffen = false,
                ),
                gelesen = true,
            ),
            {},
            {},
            {},
            {},
        )
    }

    @Test fun start200() = bild200("start_festung") { StartInhalt(start(lage)) {} }

    @Test fun startAusfall200() =
        bild200("start_ausfall") { StartInhalt(start(lage.copy(ausfaelle = listOf(Waechter.BOOT_INTEGRITAET)))) {} }

    @Test fun schutz200() = bild200("schutz_stufe") { SchutzInhalt(schutz(), {}, Schutzaktionen()) }

    @Test fun katalog200() = bild200("katalog") { KatalogInhalt(schutz(), {}) {} }

    @Test fun waechter200() = bild200("waechter") { WaechterInhalt(waechterZustand, {}, {}, {}, {}) }

    @Test fun meldungen200() = bild200("meldungen") {
        MeldungenInhalt(MeldungenZustand(Waechterlogik.meldungen(M4Beispiele.zeilen), true), {}, Meldungsaktionen())
    }

    private val nutzerlage = Nutzerlage(
        deviceOwner = true,
        hauptnutzer = true,
        mehrnutzer = true,
        nutzerAnzahl = 1,
        hoechstens = null,
        status = Leihnutzerstatus.KEINER,
        nutzerwechselGesperrt = false,
        kioskAktiv = false,
        addUserImSoll = true,
    )

    @Test fun leihnutzer() = bild("leihnutzer") { LeihnutzerInhalt(LeihnutzerZustand(nutzerlage), {}, {}) {} }

    @Test fun leihnutzerGesperrt() = bild("leihnutzer_gesperrt") {
        LeihnutzerInhalt(LeihnutzerZustand(nutzerlage.copy(status = Leihnutzerstatus.FREMD, nutzerAnzahl = 2)), {
        }, {}) {}
    }

    @Test fun leihnutzerGast() = bild("leihnutzer_gast") { LeihnutzerGastSeite() }

    @Test fun protokoll200() = bild200("protokoll") {
        ProtokollInhalt(
            ProtokollZustand(Beispielprotokoll.zeilen, true, Kettenbefund.Intakt(120), sichtbar = 8),
            {},
            Protokollaktionen(),
        )
    }

    @Test fun export200() = bild200("export") {
        de.ble1st.vigil.ui.protokoll.ExportInhalt(
            de.ble1st.vigil.ui.protokoll.ExportZustand(M6Beispiele.exportbild, gelesen = true),
            {},
            {},
            {},
            {},
        )
    }

    @Test fun einstellungen200() = bild200("einstellungen") {
        EinstellungenInhalt(einstellungen(), {}, Einstellungswege(), {}, {}) {}
    }

    @Test fun info200() = bild200("info_betrieb", infoInhalt())

    @Test fun nachweisPin200() {
        val fluss = Nachweisfluss(TestOberflaeche(), MainScope()) { _: Ergebnis? -> }
        bild200("nachweis_pin") { PinInhalt(Dialogzustand.Pin(ziffern = 2), fluss) }
    }
}
