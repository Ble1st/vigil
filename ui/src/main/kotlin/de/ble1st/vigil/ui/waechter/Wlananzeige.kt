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
     * offenen/WEP/OWE-Netz verbunden ⇒ HINWEIS; sonst in Ordnung.
     */
    fun zustand(g: Grundlinie?): Waechterzustand {
        if (g == null) return Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_keine_grundlinie)
        val konfig = WlanWaechter.konfigUebersicht(g).gemeldet
        val gemeldet = WlanWaechter.gemeldet(g).size
        val jetzt = Wlanstand.aus(g)?.sicherheit?.meldbar == true
        val eingeschraenkt = Wlanortstand.aus(g)?.betrieb?.eingeschraenkt == true
        return when {
            konfig > 0 -> Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_wl_konfig, konfig)
            gemeldet > 0 -> Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_wl_gemeldet, gemeldet)
            eingeschraenkt -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_wl_ort)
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
 * (nur angezeigt, nie gespeichert), sonst nur ob lesbar.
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
            ort?.betrieb == Wlanortbetrieb.AKTIV -> stringResource(R.string.w_wl_name_vordergrund)
            st.namenLesbar -> stringResource(R.string.w_wl_name_pruefwert)
            else -> stringResource(R.string.w_wl_name_nicht)
        },
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("wl_name"),
    )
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
 */
@Composable
internal fun WlanOrtKarte(o: Wlanortlage, laeuft: Boolean, wege: Waechterwege) {
    val kontext = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf(false) }
    var abgelehnt by rememberSaveable { mutableStateOf(false) }
    var dauerhaft by rememberSaveable { mutableStateOf(false) }
    val anfrage = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { erg ->
        when {
            erg[GENAU] == true -> {
                abgelehnt = false
                wege.wlanEin()
            }
            // Nur „ungefähr“ gewählt: kein Ablehnen – die Karte erklärt den genauen Standort (Lage „ungefähr“).
            erg[Manifest.permission.ACCESS_COARSE_LOCATION] == true -> abgelehnt = false
            else -> {
                abgelehnt = true
                dauerhaft = kontext.aktivitaet()?.shouldShowRequestPermissionRationale(GENAU) == false
            }
        }
    }
    val fragen = { anfrage.launch(arrayOf(GENAU, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    ListenAbschnitt(titel = stringResource(R.string.w_wl_ort_titel), modifier = Modifier.testTag("wl_ort")) {
        Text(stringResource(R.string.w_wl_ort_text), style = MaterialTheme.typography.bodyMedium)
        Ortstand(o)
        when (o.betrieb) {
            Wlanortbetrieb.AKTIV -> Hinweis(R.string.w_wl_ort_vordergrund)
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
            Wlanortbetrieb.AUS -> AusWege(o, abgelehnt && !o.genau, dauerhaft, laeuft, kontext, fragen) {
                dialog = true
            }
        }
        if (o.gewuenscht) {
            Hinweis(R.string.w_wl_ort_aus_hinweis)
            OutlinedButton(
                onClick = wege.wlanAus,
                enabled = !laeuft,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("wl_ort_aus"),
            ) { Text(stringResource(R.string.w_wl_ort_aus)) }
        }
    }
    if (dialog) {
        Erklaerdialog(o.genau, { dialog = false }) {
            dialog = false
            if (o.genau) wege.wlanEin() else fragen()
        }
    }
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
 * Funktion aus: abgelehnt (⇒ App-Einstellungen, „Erneut fragen“ solange Android noch fragt), nur ungefähr erteilt,
 * Recht noch erteilt (Vigil nutzt es nicht – entziehen nur in den App-Einstellungen), dazu „einschalten …“.
 */
@Composable
private fun AusWege(
    o: Wlanortlage,
    abgelehnt: Boolean,
    dauerhaft: Boolean,
    laeuft: Boolean,
    kontext: Context,
    fragen: () -> Unit,
    einschalten: () -> Unit,
) {
    when {
        abgelehnt -> {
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
 * mit Standortzugriff, nur im Vordergrund), Daten (nur Prüfwerte, keine BSSID, kein Standort) und der Weg zurück.
 */
@Composable
internal fun Erklaerdialog(erteilt: Boolean, abbrechen: () -> Unit, weiter: () -> Unit) {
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
                    R.string.w_wl_ort_dialog_weg,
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
                    Text(stringResource(if (erteilt) R.string.w_wl_ort_dialog_ein else R.string.w_wl_ort_dialog_weiter))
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
