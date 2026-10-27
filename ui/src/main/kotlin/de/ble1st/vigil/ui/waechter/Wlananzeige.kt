package de.ble1st.vigil.ui.waechter

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlanband
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.kern.waechter.Wlanhintergrund
import de.ble1st.vigil.kern.waechter.Wlanohnemeldung
import de.ble1st.vigil.kern.waechter.Wlanortbetrieb
import de.ble1st.vigil.kern.waechter.Wlanortstand
import de.ble1st.vigil.kern.waechter.Wlansitzung
import de.ble1st.vigil.kern.waechter.Wlanstand
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.kern.waechter.Wlanvertrauen
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.einstellungen.einstellungenOeffnen
import de.ble1st.vigil.ui.gemeinsam.Wlantexte
import de.ble1st.vigil.ui.nachweis.sichereDialogEigenschaften

/**
 * **F-WLAN-Wächter (1.1.0): Zustand und Detail des Wächters** aus seiner Grundlinie (Sitzungen `Wlansitzung`, vertraute
 * Netze `Wlanvertrauen`, Lage `Wlanstand`; beendete Sitzungen bleiben 30 Tage). Kein Netzname aus der Grundlinie – nie
 * gespeichert. **F-WLAN-Standortrecht (1.1.11):** die Karte „Netznamen prüfen“ aus der Live-Lage ([Wlanortlage]); der
 * Name der aktuellen Verbindung erscheint nur dort, live, nie gespeichert.
 */
object Wlananzeige {
    /**
     * Ein noch gespeichertes untergeschobenes WLAN (1.1.11) bzw. eine gemeldete Verbindung (Warnung/Gefahr) in den
     * gespeicherten 30 Tagen ⇒ **WARNUNG** (nie GEFAHR: es kann das eigene offene Gastnetz gewesen sein); „Netznamen
     * prüfen“ eingeschaltet, aber ohne Recht bzw. Standortfunktion (1.1.11) ⇒ HINWEIS; gerade mit einem
     * offenen/WEP/OWE-Netz verbunden ⇒ HINWEIS; sonst in Ordnung. **Y-B2 (1.1.12):** der Hinweis nennt den Grund –
     * das Recht fehlt, nur der ungefähre Standort ist erteilt ([ort], live) bzw. die Standortfunktion ist aus (bis
     * 1.1.11 ein Text für alles, en „location permission or location missing“). **F-WLAN-Hintergrund (1.1.14):** „Auch
     * im Hintergrund prüfen“ an, aber „Immer zulassen“ fehlt ⇒ HINWEIS (nach den Gründen der ersten Stufe).
     */
    fun zustand(g: Grundlinie?, ort: Wlanortlage? = null): Waechterzustand {
        if (g == null) return Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_keine_grundlinie)
        val konfig = WlanWaechter.konfigUebersicht(g).gemeldet
        val gemeldet = WlanWaechter.gemeldet(g).size
        val jetzt = Wlanstand.aus(g)?.sicherheit?.meldbar == true
        val stand = Wlanortstand.aus(g)
        val betrieb = stand?.betrieb
        return when {
            konfig > 0 -> Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_wl_konfig, konfig)
            gemeldet > 0 -> Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_wl_gemeldet, gemeldet)
            betrieb == Wlanortbetrieb.STANDORT_AUS ->
                Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_wl_ort_standort)
            betrieb == Wlanortbetrieb.OHNE_RECHT && ort?.ungefaehr == true && !ort.genau ->
                Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_wl_ort_ungefaehr)
            betrieb == Wlanortbetrieb.OHNE_RECHT -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_wl_ort)
            betrieb == Wlanortbetrieb.AKTIV && stand.hintergrund == Wlanhintergrund.ENTZOGEN ->
                Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_wl_hg_entzogen)
            jetzt -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_wl_verbunden)
            else -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_wl_keine)
        }
    }
}

/**
 * Detail: aktuelle Verbindung (Sicherheit, Band, Standard, Prüfung, Netzname – live nur mit „Netznamen prüfen“), die
 * Karte „Netznamen prüfen (Standortrecht)“ (1.1.11), die beiden Richtlinien, gespeicherte Netze (ohne Recht ehrlich:
 * nicht lesbar), vertraute Netze, letzte unsichere Verbindungen (mit „Vertrauen (mit PIN)“, nur mit Netzschlüssel),
 * „Was tun“ mit dem Knopf zu den WLAN-Einstellungen und die Grenzen.
 */
@Composable
fun WlanDetail(z: WaechterZustand, bestaetigen: (Waechter, String) -> Unit, wege: Waechterwege = Waechterwege()) {
    val g = z.lage?.grundlinien?.von(Waechter.WLAN_SICHERHEIT)
    val st = Wlanstand.aus(g)
    val ort = z.lage?.wlanOrt
    ListenAbschnitt(titel = stringResource(R.string.w_wl_jetzt_titel), modifier = Modifier.testTag("wl_jetzt")) {
        Verbindung(st, ort)
    }
    ort?.let { WlanOrtKarte(it, z.laeuft, wege) }
    ListenAbschnitt(titel = stringResource(R.string.w_wl_richtlinien_titel), modifier = Modifier.testTag("wl_regeln")) {
        Text(stringResource(R.string.w_wl_mindest, an(st?.mindest)), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.w_wl_konfig, an(st?.konfigsperre)), style = MaterialTheme.typography.bodyMedium)
    }
    ListenAbschnitt(titel = stringResource(R.string.w_wl_gespeichert_titel), modifier = Modifier.testTag("wl_gesp")) {
        Gespeichert(g)
    }
    val vertraut = Wlanvertrauen.alle(g)
    ListenAbschnitt(titel = stringResource(R.string.w_wl_vertraut_titel), modifier = Modifier.testTag("wl_vertraut")) {
        if (vertraut.isEmpty()) {
            Text(stringResource(R.string.w_wl_vertraut_keins), style = MaterialTheme.typography.bodyMedium)
        }
        vertraut.toSortedMap().forEach { (k, v) ->
            val name = stringResource(Wlantexte.sicherheit(v.sicherheit))
            val eintrag = stringResource(R.string.w_wl_vertraut_eintrag, k.substringBeforeLast('-'), name)
            Text(eintrag, style = VigilTypo.code)
        }
        if (vertraut.isNotEmpty()) {
            Text(stringResource(R.string.w_wl_vertraut_hinweis), style = MaterialTheme.typography.bodySmall)
        }
    }
    ListenAbschnitt(
        titel = stringResource(R.string.w_wl_liste_titel, zeit(g?.gesetztWandMs)),
        modifier = Modifier.testTag("wl_liste"),
    ) {
        val liste = WlanWaechter.gezaehlt(g)
        if (liste.isEmpty()) {
            Text(stringResource(R.string.w_wl_liste_keine), style = MaterialTheme.typography.bodyMedium)
        }
        liste.forEachIndexed { i, s ->
            if (i > 0) Trennlinie()
            val vertrauen = s.vertrauensschluessel?.takeIf { it !in vertraut && s.stufe != null }
                ?.let { k -> { bestaetigen(Waechter.WLAN_SICHERHEIT, k) } }
            Sitzungszeile(s, vertrauen, z.laeuft)
        }
    }
    WasTun()
    ListenAbschnitt(titel = stringResource(R.string.w_bu_grenzen_titel), modifier = Modifier.testTag("wl_grenzen")) {
        Text(stringResource(R.string.w_wl_grenzen), style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Die aktuelle Verbindung: Sicherheit, Band und Standard, seit wann, Prüfung, Netzname – mit „Netznamen prüfen“ live
 * (nur angezeigt, nie gespeichert), sonst nur ob lesbar. **Y-B2 (1.1.12):** „nicht lesbar“ mit dem Grund der Lage
 * ([nichtLesbar]) – bis 1.1.11 hieß es immer „ohne Standortrecht“, auch bei erteiltem Recht.
 */
@Composable
private fun Verbindung(st: Wlanstand?, ort: Wlanortlage?) {
    val s = st?.sicherheit
    if (s == null) {
        Text(stringResource(R.string.w_wl_jetzt_keine), style = MaterialTheme.typography.bodyMedium)
        return
    }
    Text(
        stringResource(R.string.w_wl_sicherheit, stringResource(Wlantexte.sicherheit(s))),
        style = MaterialTheme.typography.titleSmall,
    )
    funk(st.band, st.standard)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    Text(stringResource(R.string.w_wl_seit, zeit(st.seitWandMs)), style = MaterialTheme.typography.bodySmall)
    Text(
        stringResource(R.string.w_wl_pruefung, ja(st.validiert), ja(st.anmeldeseite)),
        style = MaterialTheme.typography.bodySmall,
    )
    val name = ort?.netzname
    Text(
        when {
            name != null -> stringResource(R.string.w_wl_name_live, name.text, ort.netzschluessel.orEmpty())
            st.namenLesbar && ort?.betrieb != Wlanortbetrieb.AKTIV -> stringResource(R.string.w_wl_name_pruefwert)
            else -> stringResource(nichtLesbar(ort))
        },
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("wl_name"),
    )
}

/**
 * **Y-B2 (Feature-Test 12, 1.1.12): warum der Netzname nicht lesbar ist** – je Lage: im Vordergrund gleich lesbar
 * (aktiv, Vigil gerade im Hintergrund), Standortfunktion aus, „Netznamen prüfen“ aus bei erteiltem Recht (Vigil nutzt
 * es nicht), nur ungefährer Standort, kein Standortrecht (auch ohne Lage).
 */
private fun nichtLesbar(o: Wlanortlage?): Int = when {
    o == null -> R.string.w_wl_name_nicht
    // 1.1.14: mit „Auch im Hintergrund“ gibt Android den Namen immer heraus – er kommt mit dem nächsten Rückruf.
    o.betrieb == Wlanortbetrieb.AKTIV && o.hintergrund == Wlanhintergrund.AKTIV -> R.string.w_wl_name_gleich
    o.betrieb == Wlanortbetrieb.AKTIV -> R.string.w_wl_name_vordergrund
    o.betrieb == Wlanortbetrieb.STANDORT_AUS -> R.string.w_wl_name_standort_aus
    o.genau -> R.string.w_wl_name_aus_recht
    o.ungefaehr -> R.string.w_wl_name_ungefaehr
    else -> R.string.w_wl_name_nicht
}

/**
 * **F-WLAN-Standortrecht (1.1.11):** die gespeicherten WLANs aus der Grundlinie – Zahl, ohne Passwort, feste MAC,
 * Grundlinie (TOFU) und schon dort vorhandene Zwillinge, gemeldete; ohne Grundlinie ehrlich „nicht lesbar“. Nie Namen.
 */
@Composable
private fun Gespeichert(g: Grundlinie?) {
    val u = WlanWaechter.konfigUebersicht(g)
    if (u.gesetztWandMs == null) {
        Text(stringResource(R.string.w_wl_gespeichert), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val stil = MaterialTheme.typography.bodyMedium
    Text(pluralStringResource(R.plurals.w_wl_gespeichert_zahl, u.anzahl, u.anzahl, zeit(u.gelesenWandMs)), style = stil)
    Text(stringResource(R.string.w_wl_gespeichert_merkmale, u.ohnePasswort, u.festeMac), style = stil)
    if (u.gemeldet > 0) {
        Text(pluralStringResource(R.plurals.w_wl_gespeichert_gemeldet, u.gemeldet, u.gemeldet), style = stil)
    }
    if (u.zwillingeInGrundlinie > 0) {
        val n = u.zwillingeInGrundlinie
        Text(pluralStringResource(R.plurals.w_wl_gespeichert_zwillinge, n, n), style = stil)
    }
    Text(
        stringResource(R.string.w_wl_gespeichert_grundlinie, zeit(u.gesetztWandMs)),
        style = MaterialTheme.typography.bodySmall,
    )
}

/**
 * **F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026 „optional“, Plan E-113): die Karte „Netznamen prüfen
 * (Standortrecht)“.** Zustand (Schalter in Vigil, Recht, Standortfunktion, Name lesbar) und je Lage der Weg:
 * einschalten nur über den erklärenden Dialog (Nutzen und Kosten) und danach den **Android-Dialog** – das Recht
 * erteilt der Nutzer dort, Vigil nie; abgelehnt bzw. „nicht mehr fragen“ ⇒ App-Einstellungen; Standortfunktion aus ⇒
 * Standort-Einstellungen (Vigil schaltet sie nie ein); ausschalten mit PIN, das Recht entziehen nur in den
 * App-Einstellungen (Vigil kann es nicht).
 *
 * **Y-B5 (Feature-Test 12, 1.1.12):** das Ergebnis der Android-Abfrage geht an das ViewModel
 * ([Waechterwege.wlanAnfrage]) und kommt mit der Lage zurück ([Wlanortlage.abgelehnt]) – der Hinweis „abgelehnt“ samt
 * „Erneut fragen“ bzw. „Android fragt nicht mehr“ übersteht so den Neuaufbau und das erneute Öffnen der Seite; bis
 * 1.1.11 stand er nur im Zustand der Karte. **Y-B4:** der erklärende Dialog passt zur Lage ([Erklaerdialog]).
 */
@Composable
internal fun WlanOrtKarte(o: Wlanortlage, laeuft: Boolean, wege: Waechterwege) {
    val kontext = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf(false) }
    val anfrage = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { erg ->
        wege.wlanAnfrage(ablehnung(erg, kontext))
        if (erg[GENAU] == true) wege.wlanEin()
    }
    val nichtMehr = o.abgelehnt == Wlanablehnung.DAUERHAFT
    val fragen = { anfrage.launch(arrayOf(GENAU, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    ListenAbschnitt(titel = stringResource(R.string.w_wl_ort_titel), modifier = Modifier.testTag("wl_ort")) {
        Text(stringResource(R.string.w_wl_ort_text), style = MaterialTheme.typography.bodyMedium)
        Ortstand(o)
        when (o.betrieb) {
            Wlanortbetrieb.AKTIV -> Hinweis(
                if (o.hintergrund == Wlanhintergrund.AKTIV) {
                    R.string.w_wl_ort_hintergrund
                } else {
                    R.string.w_wl_ort_vordergrund
                },
            )
            Wlanortbetrieb.STANDORT_AUS -> {
                Hinweis(R.string.w_wl_ort_standort_aus)
                Knopf(R.string.w_wl_ort_standort_knopf, "wl_ort_standort", laeuft) {
                    einstellungenOeffnen(kontext, Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                }
            }
            Wlanortbetrieb.OHNE_RECHT -> {
                Hinweis(if (o.ungefaehr) R.string.w_wl_ort_ungefaehr else R.string.w_wl_ort_fehlt)
                Knopf(R.string.w_wl_ort_app, "wl_ort_app", laeuft) { appEinstellungen(kontext) }
            }
            Wlanortbetrieb.AUS -> AusWege(o, laeuft, kontext, fragen) { dialog = true }
        }
        if (o.gewuenscht) {
            Hinweis(R.string.w_wl_ort_aus_hinweis)
            OutlinedButton(
                onClick = wege.wlanAus,
                enabled = !laeuft,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("wl_ort_aus"),
            ) { Text(stringResource(R.string.w_wl_ort_aus)) }
            // F-WLAN-Hintergrund (1.1.14): die zweite Stufe – nur mit eingeschaltetem „Netznamen prüfen“.
            Trennlinie()
            WlanHintergrundTeil(o, laeuft, wege)
        }
    }
    if (dialog) {
        Erklaerdialog(o.genau, { dialog = false }, nichtMehr) {
            dialog = false
            when {
                o.genau -> wege.wlanEin()
                // Y-B4: Android fragt nicht mehr – die Abfrage käme gar nicht, der Weg sind die App-Einstellungen.
                nichtMehr -> appEinstellungen(kontext)
                else -> fragen()
            }
        }
    }
}

/**
 * Y-B5 (1.1.12): das Ergebnis der Android-Abfrage – `null` = erteilt (genau; nur „ungefähr“ ist kein Ablehnen, die
 * Karte erklärt dann den genauen Standort), sonst abgelehnt bzw. [Wlanablehnung.DAUERHAFT], wenn Android nicht mehr
 * fragt.
 */
private fun ablehnung(erg: Map<String, Boolean>, kontext: Context): Wlanablehnung? = when {
    erg[GENAU] == true || erg[Manifest.permission.ACCESS_COARSE_LOCATION] == true -> null
    kontext.aktivitaet()?.shouldShowRequestPermissionRationale(GENAU) == false -> Wlanablehnung.DAUERHAFT
    else -> Wlanablehnung.ABGELEHNT
}

/** Schalter in Vigil, Recht (genau/ungefähr/fehlt), Standortfunktion, Name lesbar (nur bei eingeschaltetem). */
@Composable
private fun Ortstand(o: Wlanortlage) {
    val stil = MaterialTheme.typography.bodySmall
    val recht = when {
        o.genau -> R.string.w_wl_ort_recht_genau
        o.ungefaehr -> R.string.w_wl_ort_recht_ungefaehr
        else -> R.string.w_wl_ort_recht_fehlt
    }
    Column(Modifier.padding(vertical = VigilAbstand.s).testTag("wl_ort_stand")) {
        Text(stringResource(R.string.w_wl_ort_funktion, an(o.gewuenscht)), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.w_wl_ort_recht, stringResource(recht)), style = stil)
        Text(stringResource(R.string.w_wl_ort_standort, an(o.standortAn)), style = stil)
        if (o.gewuenscht) Text(stringResource(R.string.w_wl_ort_name, ja(o.netzname != null)), style = stil)
    }
}

/**
 * Funktion aus: abgelehnt (⇒ App-Einstellungen, „Erneut fragen“ solange Android noch fragt; Y-B5: aus der Lage),
 * nur ungefähr erteilt, Recht noch erteilt (Vigil nutzt es nicht – entziehen nur in den App-Einstellungen), dazu
 * „einschalten …“.
 */
@Composable
private fun AusWege(o: Wlanortlage, laeuft: Boolean, kontext: Context, fragen: () -> Unit, einschalten: () -> Unit) {
    val abgelehnt = o.abgelehnt
    when {
        abgelehnt != null -> {
            val dauerhaft = abgelehnt == Wlanablehnung.DAUERHAFT
            Hinweis(R.string.w_wl_ort_abgelehnt)
            if (dauerhaft) Hinweis(R.string.w_wl_ort_dauerhaft)
            Knopf(R.string.w_wl_ort_app, "wl_ort_app", laeuft) { appEinstellungen(kontext) }
            if (!dauerhaft) Knopf(R.string.w_wl_ort_nochmal, "wl_ort_nochmal", laeuft, fragen)
        }
        o.ungefaehr && !o.genau -> {
            Hinweis(R.string.w_wl_ort_ungefaehr)
            Knopf(R.string.w_wl_ort_app, "wl_ort_app", laeuft) { appEinstellungen(kontext) }
        }
        o.genau -> {
            Hinweis(R.string.w_wl_ort_aus_recht)
            Knopf(R.string.w_wl_ort_app, "wl_ort_app", laeuft) { appEinstellungen(kontext) }
        }
    }
    Button(
        onClick = einschalten,
        enabled = !laeuft,
        modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("wl_ort_ein"),
    ) { Text(stringResource(R.string.w_wl_ort_ein)) }
}

/**
 * Der erklärende Dialog **vor** dem Android-Dialog: Nutzen, Kosten (Standortfunktion geräteweit, Akku, Vigil als App
 * mit Standortzugriff, nur im Vordergrund), Daten (nur Prüfwerte, keine BSSID, kein Standort), was als Nächstes kommt
 * und der Weg zurück (Y-B3, 1.1.12: was das Ausschalten löscht und was im Protokoll bleibt).
 *
 * **Y-B4 (Feature-Test 12, 1.1.12): der nächste Schritt passt zur Lage** – Recht schon [erteilt]: Android fragt nicht,
 * „Einschalten“ schaltet sofort ein; Android fragt [nichtMehr] („Nicht mehr fragen“): der Knopf öffnet die
 * App-Einstellungen; sonst „Danach fragt Android …“. Bis 1.1.11 stand „Danach fragt Android“ immer da.
 */
@Composable
internal fun Erklaerdialog(erteilt: Boolean, abbrechen: () -> Unit, nichtMehr: Boolean = false, weiter: () -> Unit) {
    val naechstes = when {
        erteilt -> R.string.w_wl_ort_dialog_erteilt
        nichtMehr -> R.string.w_wl_ort_dialog_nicht_mehr
        else -> R.string.w_wl_ort_dialog_fragen
    }
    val knopf = when {
        erteilt -> R.string.w_wl_ort_dialog_ein
        nichtMehr -> R.string.w_wl_ort_app
        else -> R.string.w_wl_ort_dialog_weiter
    }
    AlertDialog(
        onDismissRequest = abbrechen,
        properties = sichereDialogEigenschaften(),
        shape = VigilFormen.sehrGross,
        modifier = Modifier.testTag("wl_ort_dialog"),
        title = {
            Text(stringResource(R.string.w_wl_ort_dialog_titel), style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(VigilAbstand.s),
            ) {
                listOf(
                    R.string.w_wl_ort_dialog_nutzen, R.string.w_wl_ort_dialog_kosten, R.string.w_wl_ort_dialog_daten,
                    naechstes, R.string.w_wl_ort_dialog_zurueck,
                ).forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
            }
        },
        // Beide Knöpfe untereinander und breit: bei 200 % Schrift bricht „Weiter zur Android-Abfrage“ um, und die
        // Knopfzeile des AlertDialog legte „Abbrechen“ dann darunter (überdeckt).
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
                Button(
                    onClick = weiter,
                    modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("wl_ort_weiter"),
                ) {
                    Text(stringResource(knopf))
                }
                TextButton(
                    onClick = abbrechen,
                    modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                        .testTag("wl_ort_abbrechen"),
                ) { Text(stringResource(R.string.abbrechen)) }
            }
        },
    )
}

/**
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026 „Standortrecht im Hintergrund genehmigt“, Plan E-114):
 * die zweite Stufe „Auch im Hintergrund prüfen“** – nur mit „Netznamen prüfen“ an (sonst fehlt der Teil). Zustand
 * (in Vigil an/aus, „Immer zulassen“ erteilt) und je Lage der Weg:
 * * einschalten nur über den erklärenden Dialog ([Hintergrunddialog]: Nutzen, Kosten – Android **kann** erinnern, ob
 *   und wie oft entscheidet Android (AC-A1, 1.1.15); die Datenschutz-Übersicht zeigt die Zugriffe) und danach die
 *   **Einstellungsseite von Android** (`requestPermission` für
 *   `ACCESS_BACKGROUND_LOCATION` allein, bei erteiltem genauem Recht: ab API 30 kein Dialog, sondern
 *   `Prompt.NO_UI_SETTINGS_REDIRECT` – dort „Immer zulassen“); eingeschaltet wird erst mit erteiltem Recht. Nur möglich
 *   bei aktiver Funktion (genaues Recht, Standortfunktion an);
 * * ausschalten mit PIN – danach nutzt Vigil Namen nur noch im Vordergrund; das noch erteilte Recht zurücknehmen kann
 *   nur Android (App-Einstellungen, Vigil nie);
 * * „Immer zulassen“ außerhalb zurückgenommen ⇒ ehrlich „fehlt – nur im Vordergrund“, Weg in die App-Einstellungen;
 * * **Kiosk:** die Einstellungsseite ist im Lock Task nicht erreichbar ⇒ statt der Knöpfe „erst den Kiosk beenden“.
 */
@Composable
internal fun WlanHintergrundTeil(o: Wlanortlage, laeuft: Boolean, wege: Waechterwege) {
    val kontext = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf(false) }
    val anfrage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { erteilt ->
        wege.hintergrundAnfrage(if (erteilt) null else hintergrundAblehnung(kontext))
        if (erteilt) wege.hintergrundEin()
    }
    val nichtMehr = o.hintergrundAbgelehnt == Wlanablehnung.DAUERHAFT
    Column(Modifier.padding(vertical = VigilAbstand.s).testTag("wl_hg")) {
        val stil = MaterialTheme.typography.bodySmall
        Text(stringResource(R.string.w_wl_hg_titel), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.w_wl_hg_funktion, an(o.hintergrundGewuenscht)), style = stil)
        Text(stringResource(R.string.w_wl_hg_recht, ja(o.hintergrundRecht)), style = stil)
        hintergrundHinweise(o).forEach { Hinweis(it) }
        HintergrundKnoepfe(o, laeuft, wege, { dialog = true }) { appEinstellungen(kontext) }
    }
    if (dialog) {
        Hintergrunddialog(o.hintergrundRecht, { dialog = false }, nichtMehr) {
            dialog = false
            when {
                o.hintergrundRecht -> wege.hintergrundEin()
                nichtMehr -> appEinstellungen(kontext)
                else -> anfrage.launch(HINTERGRUND)
            }
        }
    }
}

/**
 * F-WLAN-Hintergrund (1.1.14): die Knöpfe der zweiten Stufe – einschalten nur bei aktiver Funktion (ohne erteiltes
 * Recht über die Einstellungsseite, im Kiosk nicht erreichbar: dann einmal ehrlich „erst Kiosk beenden“), der Weg in
 * die App-Einstellungen (wieder erteilen, zurücknehmen) und ausschalten mit PIN.
 */
@Composable
private fun HintergrundKnoepfe(
    o: Wlanortlage,
    laeuft: Boolean,
    wege: Waechterwege,
    einschalten: () -> Unit,
    einstellungenOeffnen: () -> Unit,
) {
    val einMoeglich = o.betrieb == Wlanortbetrieb.AKTIV && !o.hintergrundGewuenscht
    val einGesperrt = einMoeglich && o.kiosk && !o.hintergrundRecht
    val einstellungen = hintergrundEinstellungen(o)
    if (o.kiosk && (einstellungen || einGesperrt)) {
        Hinweis(R.string.w_wl_hg_kiosk)
    } else if (einstellungen) {
        Knopf(R.string.w_wl_ort_app, "wl_hg_app", laeuft, einstellungenOeffnen)
    }
    if (einMoeglich && !einGesperrt) {
        Button(
            onClick = einschalten,
            enabled = !laeuft,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("wl_hg_ein"),
        ) { Text(stringResource(R.string.w_wl_hg_ein)) }
    }
    if (o.hintergrundGewuenscht) {
        Hinweis(R.string.w_wl_hg_aus_hinweis)
        OutlinedButton(
            onClick = wege.hintergrundAus,
            enabled = !laeuft,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("wl_hg_aus"),
        ) { Text(stringResource(R.string.w_wl_hg_aus)) }
    }
}

/** F-WLAN-Hintergrund (1.1.14): die Hinweise der zweiten Stufe je Lage (reine Auswahl). */
private fun hintergrundHinweise(o: Wlanortlage): List<Int> = when {
    o.betrieb != Wlanortbetrieb.AKTIV -> listOf(R.string.w_wl_hg_ruht)
    o.hintergrund == Wlanhintergrund.AKTIV -> listOf(R.string.w_wl_hg_aktiv)
    o.hintergrund == Wlanhintergrund.ENTZOGEN -> listOf(R.string.w_wl_hg_entzogen)
    o.hintergrundAbgelehnt == Wlanablehnung.DAUERHAFT ->
        listOf(R.string.w_wl_hg_abgelehnt, R.string.w_wl_hg_dauerhaft)
    o.hintergrundAbgelehnt != null -> listOf(R.string.w_wl_hg_abgelehnt)
    o.hintergrundRecht -> listOf(R.string.w_wl_hg_aus_recht)
    else -> listOf(R.string.w_wl_hg_aus_text)
}

/**
 * F-WLAN-Hintergrund (1.1.14): ein Schritt braucht die Einstellungsseite von Android – „Immer zulassen“ wieder
 * erteilen (entzogen, abgelehnt) oder das noch erteilte Recht zurücknehmen (in Vigil aus).
 */
private fun hintergrundEinstellungen(o: Wlanortlage): Boolean =
    o.betrieb == Wlanortbetrieb.AKTIV && o.hintergrund != Wlanhintergrund.AKTIV &&
        (o.hintergrund == Wlanhintergrund.ENTZOGEN || o.hintergrundAbgelehnt != null || o.hintergrundRecht)

/**
 * F-WLAN-Hintergrund (1.1.14): Ergebnis der Anfrage „Immer zulassen“ ohne Recht – [Wlanablehnung.DAUERHAFT], wenn
 * Android die Einstellungsseite nicht mehr von selbst öffnet (zweimal ohne Wahl zurück bzw. „nicht mehr fragen“:
 * `FLAG_PERMISSION_USER_FIXED`, `GrantPermissionsViewModel.sendDirectlyToSettings`), sonst abgelehnt.
 */
private fun hintergrundAblehnung(kontext: Context): Wlanablehnung =
    if (kontext.aktivitaet()?.shouldShowRequestPermissionRationale(HINTERGRUND) == false) {
        Wlanablehnung.DAUERHAFT
    } else {
        Wlanablehnung.ABGELEHNT
    }

/**
 * **F-WLAN-Hintergrund (1.1.14): der erklärende Dialog vor der Einstellungsseite** – Nutzen (auch in der Tasche: ein
 * untergeschobenes WLAN sofort, ein Zwilling schon beim Verbinden), Kosten (Android **kann** mit einer Mitteilung an
 * den Hintergrund-Standort erinnern – ob und wie oft, entscheidet Android; die Datenschutz-Übersicht zeigt die
 * Zugriffe; Standortfunktion bleibt an), Daten (wie bisher nur Prüfwerte), der nächste Schritt je Lage
 * (Einstellungsseite „Immer zulassen“; schon erteilt ⇒ sofort ein; Android öffnet die Seite nicht mehr ⇒
 * App-Einstellungen) und der Weg zurück (PIN; Recht zurücknehmen nur in Android).
 *
 * **AC-A1 (Emulator-Feature-Test 15, 1.1.15):** bis 1.1.14 versprach der Dialog „Android erinnert dich regelmäßig“.
 * Die Erinnerung (`LocationAccessCheck` im PermissionController) zählt nur Zugriffe im Uid-Zustand Hintergrund
 * (`OpEntry.getLastAccessBackgroundTime`: `UID_STATE_BACKGROUND`…`CACHED`); Vigils Zugriffe zählen als `top` bzw. `fg`
 * (der `DeviceAdminService` hält den Prozess auf `PROCESS_STATE_BOUND_FOREGROUND_SERVICE`) – sie kam am Emulator nie.
 */
@Composable
internal fun Hintergrunddialog(
    erteilt: Boolean,
    abbrechen: () -> Unit,
    nichtMehr: Boolean = false,
    weiter: () -> Unit,
) {
    val naechstes = when {
        erteilt -> R.string.w_wl_hg_dialog_erteilt
        nichtMehr -> R.string.w_wl_hg_dialog_nicht_mehr
        else -> R.string.w_wl_hg_dialog_seite
    }
    val knopf = when {
        erteilt -> R.string.w_wl_ort_dialog_ein
        nichtMehr -> R.string.w_wl_ort_app
        else -> R.string.w_wl_hg_dialog_weiter
    }
    AlertDialog(
        onDismissRequest = abbrechen,
        properties = sichereDialogEigenschaften(),
        shape = VigilFormen.sehrGross,
        modifier = Modifier.testTag("wl_hg_dialog"),
        title = {
            Text(stringResource(R.string.w_wl_hg_dialog_titel), style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(VigilAbstand.s),
            ) {
                listOf(
                    R.string.w_wl_hg_dialog_nutzen, R.string.w_wl_hg_dialog_kosten, R.string.w_wl_hg_dialog_daten,
                    naechstes, R.string.w_wl_hg_dialog_zurueck,
                ).forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
            }
        },
        // Wie der erste Dialog: beide Knöpfe untereinander und breit (200 % Schrift).
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
                Button(
                    onClick = weiter,
                    modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("wl_hg_weiter"),
                ) { Text(stringResource(knopf)) }
                TextButton(
                    onClick = abbrechen,
                    modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                        .testTag("wl_hg_abbrechen"),
                ) { Text(stringResource(R.string.abbrechen)) }
            }
        },
    )
}

@Composable
private fun Hinweis(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(vertical = VigilAbstand.xs),
    )
}

@Composable
private fun Knopf(text: Int, tag: String, laeuft: Boolean, aktion: () -> Unit) {
    OutlinedButton(
        onClick = aktion,
        enabled = !laeuft,
        modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag(tag),
    ) { Text(stringResource(text)) }
}

private const val GENAU = Manifest.permission.ACCESS_FINE_LOCATION

/** F-WLAN-Hintergrund (1.1.14): „Immer zulassen“ – allein angefragt, nachdem das genaue Recht erteilt ist. */
private const val HINTERGRUND = Manifest.permission.ACCESS_BACKGROUND_LOCATION

/** Die Activity hinter einem Compose-Kontext (für „nicht mehr fragen“); `null` = keine. */
private tailrec fun Context.aktivitaet(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.aktivitaet()
    else -> null
}

/**
 * Öffnet die App-Info von Android für Vigil (dort erteilt bzw. entzieht der Nutzer das Standortrecht selbst). Fehlt
 * die Seite oder verbietet eine Richtlinie den Start, passiert nichts – nie ein Absturz.
 */
private fun appEinstellungen(kontext: Context) {
    val paket = Uri.fromParts("package", kontext.packageName, null)
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, paket)
    if (kontext !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        kontext.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // keine App-Info-Seite auf diesem Gerät
    } catch (_: SecurityException) {
        // Start verboten (Richtlinie)
    }
}

/** Je Sitzung: Kopf (Zeit · Sicherheit · Dauer bzw. „verbunden“), Band/Standard, Umstände, ggf. Vertrauen. */
@Composable
private fun Sitzungszeile(s: Wlansitzung, vertrauen: (() -> Unit)?, laeuft: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
        val art = stringResource(Wlantexte.sicherheit(s.sicherheit))
        val kopf = stringResource(R.string.w_bu_zeile, zeit(s.beginnWandMs), art, SensorWaechter.dauer(s.sekunden))
        val zeile = if (s.offen) stringResource(R.string.w_wl_laeuft, kopf) else kopf
        Text(zeile, style = MaterialTheme.typography.titleSmall)
        funk(s.band, s.standard)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        s.schluessel?.let { Text(stringResource(R.string.w_wl_netz, it), style = VigilTypo.code) }
        Text(umstaende(s), style = MaterialTheme.typography.bodyMedium)
        if (vertrauen != null) {
            OutlinedButton(
                onClick = vertrauen,
                enabled = !laeuft,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                    .testTag("wl_vertrauen_${s.id}"),
            ) { Text(stringResource(R.string.w_wl_vertrauen)) }
        }
    }
}

@Composable
private fun WasTun() {
    ListenAbschnitt(titel = stringResource(R.string.w_bu_tun_titel), modifier = Modifier.testTag("wl_tun")) {
        Text(stringResource(R.string.mx_tun_wlan_unsicher), style = MaterialTheme.typography.bodyMedium)
        val kontext = LocalContext.current
        OutlinedButton(
            onClick = {
                if (!einstellungenOeffnen(kontext, Settings.ACTION_WIFI_SETTINGS)) {
                    einstellungenOeffnen(kontext, Settings.ACTION_SETTINGS)
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("wl_einstellungen"),
        ) { Text(stringResource(R.string.w_wl_einstellungen)) }
    }
}

/** „5 GHz · Wi-Fi 6 (802.11ax)“; `null` = beides unbekannt. */
@Composable
private fun funk(band: Wlanband?, standard: Wlanstandard?): String? {
    val teile = listOfNotNull(
        band?.let { stringResource(Wlantexte.band(it)) },
        standard?.let { stringResource(Wlantexte.standard(it)) },
    )
    return teile.joinToString(" · ").ifEmpty { null }
}

/** „bei gesperrtem Gerät · mit Anmeldeseite · Zwilling eines Netzes mit WPA3-Personal · als Gefahr gemeldet“. */
@Composable
private fun umstaende(s: Wlansitzung): String {
    val frueher = s.frueher?.let { stringResource(Wlantexte.sicherheit(it)) }
    val teile = listOfNotNull(
        stringResource(
            when (s.gesperrt) {
                true -> R.string.w_bu_gesperrt
                false -> R.string.w_bu_entsperrt
                null -> R.string.w_wl_lage_unbekannt
            },
        ),
        stringResource(R.string.w_wl_anmeldeseite).takeIf { s.anmeldeseite == true },
        stringResource(R.string.w_wl_mindest_kurz).takeIf { s.mindest == true },
        when (s.befund) {
            // KONFIGURATION (1.1.11) betrifft gespeicherte WLANs, nie eine Sitzung – derselbe Kurztext.
            Wlanbefund.ZWILLING, Wlanbefund.KONFIGURATION ->
                stringResource(R.string.w_wl_zwilling_kurz, frueher.orEmpty())
            Wlanbefund.HERABSTUFUNG -> stringResource(R.string.w_wl_herab_kurz, frueher.orEmpty())
            null -> null
        },
        stringResource(ergebnis(s)),
    )
    return teile.joinToString(" · ")
}

private fun ergebnis(s: Wlansitzung): Int = when (s.stufe) {
    Meldestufe.GEFAHR -> R.string.w_bu_gemeldet_gefahr
    Meldestufe.WARNUNG -> R.string.w_bu_gemeldet_warnung
    Meldestufe.HINWEIS -> R.string.w_bu_hinweis
    null -> when (s.grund) {
        Wlanohnemeldung.SCHON_GEMELDET -> R.string.w_wl_schon
        Wlanohnemeldung.GRUNDLINIE -> R.string.w_bu_grundlinie
        Wlanohnemeldung.VERTRAUT -> R.string.w_bu_ist_vertraut
        null -> R.string.w_bu_nicht
    }
}

@Composable
private fun ja(b: Boolean?): String = stringResource(
    when (b) {
        true -> R.string.w_bu_ja
        false -> R.string.w_bu_nein
        null -> R.string.w_bu_unbekannt
    },
)

@Composable
private fun an(b: Boolean?): String = stringResource(
    when (b) {
        true -> R.string.w_bu_an
        false -> R.string.w_bu_aus
        null -> R.string.w_bu_nicht_lesbar
    },
)
