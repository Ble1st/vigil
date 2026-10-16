package de.ble1st.vigil.ui.einstellungen

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.ui.R

/** Route `GeraetPruefen` (N20) mit ViewModel; „In den Einstellungen öffnen“ startet einen Standard-Intent. */
@Composable
fun GeraetPruefenSeite(vm: ChecklisteViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    val kontext = LocalContext.current
    GeraetPruefenInhalt(z, zurueck, vm::abhaken) { aktion ->
        if (!einstellungenOeffnen(kontext, aktion)) vm.oeffnenFehlgeschlagen()
    }
}

/**
 * Startet die Einstellungsseite [aktion] (nur `Settings.ACTION_…`). Fehlt sie auf dem Gerät oder verbietet eine
 * Richtlinie den Start, kommt `false` zurück – nie ein Absturz.
 */
internal fun einstellungenOeffnen(kontext: Context, aktion: String): Boolean {
    val intent = Intent(aktion).apply { if (kontext !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    return try {
        kontext.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

/**
 * „Gerät prüfen“ (N20): oben der Stand („3 Punkte offen“, Live-Region), dann die **gelesenen Befunde** (Passwörter
 * anzeigen, Entwickleroptionen, USB-Debugging nur zur Übersicht) und die **Selbstauskunft** zum Abhaken (SIM-PIN,
 * Diebstahlschutz, Play Protect, Wiederherstellungscodes). Je Punkt ein kurzer Erklärtext und, wo es einen
 * Standard-Intent gibt, „In den Einstellungen öffnen“. Die Seite setzt nichts am Gerät.
 */
@Composable
fun GeraetPruefenInhalt(
    z: ChecklisteZustand,
    zurueck: (() -> Unit)?,
    abhaken: (Pruefpunkt, Boolean) -> Unit,
    oeffnen: (String) -> Unit,
) {
    VigilSeite(
        titel = stringResource(R.string.seite_geraet_pruefen),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
    ) {
        Text(stringResource(R.string.checkliste_text), style = MaterialTheme.typography.bodyLarge)
        val l = z.lage
        if (l == null) {
            Text(
                stringResource(if (z.gelesen) R.string.nicht_lesbar else R.string.checkliste_laedt),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("checkliste_leer"),
            )
            return@VigilSeite
        }
        val offen = l.offen
        StatusBanner(
            if (offen == 0) StatusStufe.OK else StatusStufe.HINWEIS,
            if (offen == 0) {
                stringResource(R.string.checkliste_alles)
            } else {
                pluralStringResource(R.plurals.checkliste_offen, offen, offen)
            },
            modifier = Modifier.testTag("checkliste_stand"),
            text = if (offen == 0) null else stringResource(R.string.checkliste_offen_text),
        )
        ListenAbschnitt(titel = stringResource(R.string.checkliste_gelesen)) {
            Befundzeile(Befund.PASSWOERTER, l.passwoerterSichtbar, oeffnen)
            Trennlinie()
            Befundzeile(Befund.ENTWICKLER, l.entwickleroptionen, oeffnen)
            Trennlinie()
            Befundzeile(Befund.ADB, l.usbDebugging, oeffnen)
        }
        ListenAbschnitt(titel = stringResource(R.string.checkliste_selbst)) {
            Text(stringResource(R.string.checkliste_selbst_text), style = MaterialTheme.typography.bodyMedium)
            if (l.erledigt == null) {
                StatusBanner(StatusStufe.WARNUNG, stringResource(R.string.checkliste_speicher_unlesbar))
            }
            Pruefpunkt.entries.forEach { p ->
                Trennlinie()
                Punktzeile(p, l.erledigtAm(p), abhaken, oeffnen)
            }
        }
    }
}

/** Ein gelesener Wert: an ist der Befund. */
private enum class Befund(@param:StringRes val titel: Int, @param:StringRes val text: Int, val aktion: String) {
    PASSWOERTER(
        R.string.checkliste_passwoerter,
        R.string.checkliste_passwoerter_text,
        Settings.ACTION_PRIVACY_SETTINGS,
    ),
    ENTWICKLER(
        R.string.checkliste_entwickler,
        R.string.checkliste_entwickler_text,
        Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
    ),
    ADB(R.string.checkliste_adb, R.string.checkliste_adb_text, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
}

@Composable
private fun Befundzeile(b: Befund, an: Boolean?, oeffnen: (String) -> Unit) {
    val titel = stringResource(b.titel)
    Column(
        Modifier.fillMaxWidth().padding(vertical = VigilAbstand.m),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        // TalkBack liest Titel, Stand und Erklärung am Stück; der Knopf bleibt eigenes Ziel.
        Column(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag("befund_" + b.name.lowercase()),
            verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
        ) { BefundText(titel, b, an) }
        if (an != false) OeffnenKnopf(titel, b.aktion, oeffnen)
    }
}

@Composable
private fun BefundText(titel: String, b: Befund, an: Boolean?) {
    Text(titel, style = MaterialTheme.typography.bodyLarge)
    StatusBadge(
        when (an) {
            false -> StatusStufe.OK
            true -> StatusStufe.WARNUNG
            null -> StatusStufe.HINWEIS
        },
        text = stringResource(
            when (an) {
                false -> R.string.checkliste_aus
                true -> R.string.checkliste_an
                null -> R.string.nicht_lesbar
            },
        ),
    )
    Text(stringResource(b.text), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Punktzeile(
    p: Pruefpunkt,
    wann: Long?,
    abhaken: (Pruefpunkt, Boolean) -> Unit,
    oeffnen: (String) -> Unit,
) {
    val titel = stringResource(p.titel)
    val erklaerung = stringResource(p.text)
    val text = wann?.let { erklaerung + "\n" + stringResource(R.string.checkliste_abgehakt, datum(it)) } ?: erklaerung
    Column(
        Modifier.fillMaxWidth().padding(bottom = VigilAbstand.s),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        SchalterZeile(
            titel = titel,
            an = wann != null,
            onAenderung = { abhaken(p, it) },
            beschreibung = text,
            modifier = Modifier.testTag("punkt_" + p.schluessel),
        )
        p.aktion?.let { OeffnenKnopf(titel, it, oeffnen) }
    }
}

/** „In den Einstellungen öffnen“; TalkBack hört den Punkt mit (mehrere gleich beschriftete Knöpfe auf der Seite). */
@Composable
private fun OeffnenKnopf(titel: String, aktion: String, oeffnen: (String) -> Unit) {
    val beschreibung = stringResource(R.string.checkliste_oeffnen_beschreibung, titel)
    OutlinedButton(
        onClick = { oeffnen(aktion) },
        modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
            .semantics { contentDescription = beschreibung },
    ) { Text(stringResource(R.string.checkliste_oeffnen)) }
}
