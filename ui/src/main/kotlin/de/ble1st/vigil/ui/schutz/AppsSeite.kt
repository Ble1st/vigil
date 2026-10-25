package de.ble1st.vigil.ui.schutz

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.waechter.Appquelle
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Kerntexte
import de.ble1st.vigil.ui.gemeinsam.Rechtetexte
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.schutz.apps.Appsfilter
import de.ble1st.vigil.ui.schutz.apps.Regelabschnitte

/** Apps-Seite mit ViewModel; System-Zurück schließt zuerst das App-Detail. */
@Composable
fun AppsSeite(vm: AppsViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    BackHandler(enabled = z.detail != null) { vm.detail(null) }
    AppsInhalt(
        z,
        zurueck,
        Appsaktionen(
            vm::detail, vm::freigeben, vm::vertrauen, vm::rechteZurueck, vm::regel, vm::filter, vm::suche,
        ),
    )
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * Apps (Plan §3.4): Zero-Trust-Hinweisband (wenn aus), Filter und Suche, Dritt-Apps mit Status (Wort + Form) und
 * Befunden; Antippen ⇒ App-Detail mit Quelle, Befunden und den **Regeln aus dem Register** (Ausführen, je Recht,
 * Vertrauen – Zustand, Geerbt/Überschrieben, Zurücksetzen; Lockerungen mit frischem Nachweis über den Pfad).
 */
@Composable
fun AppsInhalt(z: AppsZustand, zurueck: (() -> Unit)?, a: Appsaktionen) {
    val app = z.detailApp
    VigilSeite(
        titel = app?.name ?: stringResource(R.string.seite_apps),
        zurueck = if (app != null) ({ a.detail(null) }) else zurueck,
    ) {
        val lage = z.lage
        when {
            !z.gelesen -> Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            lage == null -> Text(stringResource(R.string.apps_nicht_lesbar), style = MaterialTheme.typography.bodyLarge)
            app != null -> AppDetail(app, z, a)
            else -> Liste(z, lage, a)
        }
    }
}

@Composable
private fun Liste(z: AppsZustand, lage: Appslage, a: Appsaktionen) {
    if (!lage.zeroTrustAn) {
        StatusBanner(
            stufe = StatusStufe.HINWEIS,
            titel = stringResource(R.string.apps_zt_aus),
            text = stringResource(R.string.apps_zt_aus_text),
            modifier = Modifier.testTag("zt_aus"),
        )
    }
    if (lage.apps.isEmpty()) {
        Text(stringResource(R.string.apps_keine), style = MaterialTheme.typography.bodyLarge)
        return
    }
    OutlinedTextField(
        value = z.suche,
        onValueChange = a.suche,
        label = { Text(stringResource(R.string.apps_suche)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("apps_suche"),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
        Appsfilter.entries.forEach { f ->
            FilterChip(
                selected = z.filter == f,
                onClick = { a.filter(f) },
                label = { Text(stringResource(f.titel)) },
                modifier = Modifier.testTag("apps_filter_${f.name}"),
            )
        }
    }
    val sichtbar = z.sichtbar
    if (sichtbar.isEmpty()) {
        Text(
            stringResource(R.string.apps_suche_nichts),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag("apps_nichts_gefunden"),
        )
        return
    }
    val titel = if (z.filter == Appsfilter.SYSTEM) R.string.proapp_system_titel else R.string.apps_dritt
    ListenAbschnitt(titel = stringResource(titel, sichtbar.size)) {
        Appslogik.sortiert(sichtbar).forEachIndexed { i, app ->
            if (i > 0) Trennlinie()
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = VigilAbstand.zeileZweizeilig)
                    .clickable(role = Role.Button) { a.detail(app.paket) }
                    .padding(vertical = VigilAbstand.s)
                    .testTag("app_${app.paket}"),
                verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
            ) {
                Text(app.name, style = MaterialTheme.typography.titleMedium)
                Statusbadge(app)
                if (app.system) SystemKennung(app.paket)
                if (app.befunde.isNotEmpty()) {
                    Text(
                        app.befunde.map { stringResource(Kerntexte.appbefund(it)) }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** Kennzeichnung einer vorinstallierten System-App in Liste und Detail (Wort, nicht nur Farbe). */
@Composable
private fun SystemKennung(paket: String) {
    Text(
        stringResource(R.string.proapp_system_app),
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.testTag("system_$paket"),
    )
}

@Composable
private fun Statusbadge(app: Appzeile) {
    val s = Appslogik.status(app)
    val stufe = when (s) {
        Appstatus.PAUSIERT -> StatusStufe.GESPERRT
        Appstatus.AUFFAELLIG -> StatusStufe.WARNUNG
        else -> StatusStufe.OK
    }
    StatusBadge(stufe = stufe, text = stringResource(s.wort))
}

@Composable
private fun AppDetail(app: Appzeile, z: AppsZustand, a: Appsaktionen) {
    Statusbadge(app)
    if (app.system) SystemKennung(app.paket)
    Text(app.paket, style = VigilTypo.code)
    Wert(R.string.apps_quelle, quelle(app))
    if (app.befunde.isNotEmpty()) {
        ListenAbschnitt(titel = stringResource(R.string.apps_befunde)) {
            app.befunde.forEach {
                Text("• ${stringResource(Kerntexte.appbefund(it))}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Regelabschnitte(app, z.laeuft) { regel, parameter, ziel -> a.regel(app, regel, parameter, ziel) }
    when {
        z.ergebnis != null ->
            Text(stringResource(R.string.apps_ausgefuehrt), style = MaterialTheme.typography.bodyLarge)
        z.abgebrochen -> Text(stringResource(R.string.apps_nichts), style = MaterialTheme.typography.bodyLarge)
    }
    Aktionen(app, z.laeuft, a)
}

/**
 * Sammelaktion „alle zurückgeben“ und – für zurückgegebene, noch nicht erteilte Rechte – der Weg zu den
 * App-Einstellungen von Android: Vigil erteilt nie (`GRANTED`), der Nutzer erteilt dort selbst. Einzelaktionen stehen
 * in den Regeln.
 */
@Composable
private fun Aktionen(app: Appzeile, laeuft: Boolean, a: Appsaktionen) {
    val zurueck = Appslogik.zurueckgebbar(app)
    if (zurueck.isNotEmpty()) {
        OutlinedButton(
            onClick = { a.rechteZurueck(app) },
            enabled = !laeuft,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("rechte_zurueck"),
        ) {
            // K-1 (Feature-Test 3, 1.1.3): die Rechte mit Namen („Kamera“), nicht als Kennung („CAMERA“).
            Text(stringResource(R.string.apps_rechte_zurueck, zurueck.map { Rechtetexte.name(it) }.joinToString()))
        }
    }
    val selbst = Appslogik.selbstErteilen(app)
    if (selbst.isNotEmpty()) {
        Text(
            stringResource(R.string.apps_rechte_selbst_erteilen, selbst.map { Rechtetexte.name(it) }.joinToString()),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("selbst_erteilen_hinweis"),
        )
        val kontext = LocalContext.current
        OutlinedButton(
            onClick = { appEinstellungenOeffnen(kontext, app.paket) },
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("app_einstellungen"),
        ) {
            Text(stringResource(R.string.apps_app_einstellungen))
        }
    }
}

/**
 * Öffnet die App-Info von Android für [paket] (dort erteilt der Nutzer Rechte selbst). Fehlt die Seite oder verbietet
 * eine Richtlinie den Start, passiert nichts – nie ein Absturz.
 */
private fun appEinstellungenOeffnen(kontext: Context, paket: String) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", paket, null))
    if (kontext !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        kontext.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // keine App-Info-Seite auf diesem Gerät
    } catch (_: SecurityException) {
        // Start verboten (Richtlinie)
    }
}

@Composable
private fun quelle(app: Appzeile): String {
    val q = stringResource(
        when (app.quelle) {
            Appquelle.STORE -> R.string.apps_quelle_store
            Appquelle.SIDELOAD -> R.string.apps_quelle_sideload
            Appquelle.ANDERE -> R.string.apps_quelle_andere
            Appquelle.SYSTEM -> R.string.apps_quelle_system
        },
    )
    return app.installer?.let { "$q ($it)" } ?: q
}

@Composable
private fun Wert(titel: Int, wert: String) = Wertzeile(stringResource(titel), wert)
