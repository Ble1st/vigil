@file:Suppress("MatchingDeclarationName") // Seite + ihre Bedienungsklasse

package de.ble1st.vigil.ui.waechter

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.komponenten.AkzentBadge
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.sichereDialogEigenschaften
import de.ble1st.vigil.ui.schutz.Richtlinientexte

/** Bedienungen der Seite „Reaktionen“ (Vorschau und Tests ohne ViewModel). */
class Reaktionsbedienung(
    val oeffnen: (Ereignisart) -> Unit = {},
    val umschalten: (Reaktion) -> Unit = {},
    val speichern: () -> Unit = {},
    val standard: () -> Unit = {},
    val schliessen: () -> Unit = {},
)

/** Seite „Reaktionen“ mit ViewModel. */
@Composable
fun ReaktionenSeite(vm: ReaktionenViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    val b = Reaktionsbedienung(vm::oeffnen, vm::umschalten, vm::speichern, vm::standard, vm::schliessen)
    ReaktionenInhalt(z, zurueck, b)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * Reaktionstabelle (Plan §3.4 `Reaktionen`, E-13): je Ereignisart Klartext, Stufe und die wirksamen Reaktionen
 * („Standard“ bzw. „eigene Wahl“); Antippen öffnet die Auswahl aus der erlaubten Menge. Hinweis: Löschen gibt es nicht.
 */
@Composable
fun ReaktionenInhalt(z: ReaktionenZustand, zurueck: (() -> Unit)?, b: Reaktionsbedienung) {
    VigilSeite(titel = stringResource(R.string.seite_reaktionen), zurueck = zurueck) {
        Text(stringResource(R.string.re_einleitung), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.re_kein_loeschen),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("re_kein_loeschen"),
        )
        z.meldung?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
        when {
            !z.gelesen -> Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            z.belegung == null -> Text(stringResource(R.string.re_unlesbar), style = MaterialTheme.typography.bodyLarge)
            else -> {
                Gruppe(R.string.re_gruppe_fremde_hand, Reaktionenlogik.FREMDE_HAND, z, b)
                Gruppe(R.string.re_gruppe_schadsoftware, Reaktionenlogik.SCHADSOFTWARE, z, b)
                Gruppe(R.string.re_gruppe_zustand, Reaktionenlogik.ZUSTANDSWECHSEL, z, b)
            }
        }
    }
    z.auswahl?.let { AuswahlDialog(it, z, b) }
}

@Composable
private fun Gruppe(titel: Int, arten: List<Ereignisart>, z: ReaktionenZustand, b: Reaktionsbedienung) {
    val zeilen = z.zeilen.associateBy { it.art }
    ListenAbschnitt(titel = stringResource(titel)) {
        arten.forEachIndexed { i, art ->
            if (i > 0) Trennlinie()
            zeilen[art]?.let { Zeile(it, enabled = !z.laeuft) { b.oeffnen(art) } }
        }
    }
}

@Composable
private fun Zeile(r: Reaktionszeile, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.zeileZweizeilig)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = VigilAbstand.s)
            .testTag("reaktion_${r.art.name}"),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        Text(stringResource(Reaktionstexte.art(r.art)), style = MaterialTheme.typography.titleMedium)
        StatusBadge(r.art.stufe.alsStatus())
        Text(
            stringResource(R.string.re_jetzt, reaktionenText(r.jetzt)),
            style = MaterialTheme.typography.bodyMedium,
        )
        AkzentBadge(stringResource(if (r.eigen) R.string.re_eigen else R.string.re_standard))
    }
}

/** „Melden, Neustart (BFU), Richtlinie einschalten: USB-Dateiübertragung sperren“ – Klartext, keine Rohkennung. */
@Composable
fun reaktionenText(r: Set<Reaktion>): String {
    val teile = r.sortedWith(compareBy({ it.aktion.ordinal }, { it.id?.wert })).map { x ->
        val aktion = stringResource(Reaktionstexte.aktion(x.aktion))
        val id = x.id
        if (id == null) aktion else "$aktion: ${richtlinienname(id.wert)}"
    }
    return teile.joinToString(", ")
}

@Composable
private fun richtlinienname(id: String): String =
    Richtlinientexte.zu(KatalogId(id))?.let { stringResource(it.name) } ?: id

/** Auswahl einer Art: nur die erlaubten Aktionen als Schalter; Speichern/Standard je mit frischer PIN (Pfad). */
@Composable
private fun AuswahlDialog(a: Reaktionsauswahl, z: ReaktionenZustand, b: Reaktionsbedienung) {
    AlertDialog(
        onDismissRequest = b.schliessen,
        properties = sichereDialogEigenschaften(),
        shape = VigilFormen.sehrGross,
        title = { Text(stringResource(Reaktionstexte.art(a.art)), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag("re_auswahl"),
                verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
            ) {
                Text(stringResource(R.string.re_auswahl_text), style = MaterialTheme.typography.bodyMedium)
                if (Reaktionenlogik.stumm(a.art)) {
                    Text(stringResource(R.string.re_notfall_stumm), style = MaterialTheme.typography.bodyMedium)
                }
                Reaktionenlogik.angebot(a.art).forEach { aktion -> Aktionsschalter(a, aktion, b) }
                if (Reaktionenlogik.richtlinieMoeglich(a.art)) RichtlinienAuswahl(a, b)
                z.meldung?.let {
                    Text(
                        stringResource(it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (z.belegung?.je?.containsKey(a.art) == true) {
                    TextButton(
                        onClick = b.standard,
                        enabled = !z.laeuft,
                        modifier = Modifier.testTag("re_standard"),
                    ) { Text(stringResource(R.string.re_standard_wiederherstellen)) }
                }
            }
        },
        confirmButton = {
            Button(onClick = b.speichern, enabled = !z.laeuft, modifier = Modifier.testTag("re_speichern")) {
                Text(stringResource(R.string.re_speichern))
            }
        },
        dismissButton = { TextButton(onClick = b.schliessen) { Text(stringResource(R.string.abbrechen)) } },
    )
}

@Composable
private fun Aktionsschalter(a: Reaktionsauswahl, aktion: Aktion, b: Reaktionsbedienung) {
    val r = Reaktion(aktion)
    SchalterZeile(
        titel = stringResource(Reaktionstexte.aktion(aktion)),
        an = r in a.gewaehlt,
        onAenderung = { b.umschalten(r) },
        beschreibung = if (Reaktionenlogik.kioskHinweis(aktion)) stringResource(R.string.re_kiosk_hinweis) else null,
        modifier = Modifier.testTag("re_aktion_${aktion.name}"),
    )
}

/** `RICHTLINIE_EIN`: gewählte Richtlinien und – aufklappbar – alle Katalog-IDs mit Klartextnamen. */
@Composable
private fun RichtlinienAuswahl(a: Reaktionsauswahl, b: Reaktionsbedienung) {
    val gewaehlt = a.gewaehlt.filter { it.aktion == Aktion.RICHTLINIE_EIN }
    var offen by remember { mutableStateOf(false) }
    Text(stringResource(R.string.ak_richtlinie_ein), style = MaterialTheme.typography.titleSmall)
    gewaehlt.forEach { r ->
        SchalterZeile(titel = richtlinienname(r.id?.wert.orEmpty()), an = true, onAenderung = { b.umschalten(r) })
    }
    TextButton(onClick = { offen = !offen }, modifier = Modifier.testTag("re_richtlinien")) {
        Text(stringResource(if (offen) R.string.re_richtlinien_zu else R.string.re_richtlinien_auf))
    }
    if (offen) {
        Katalog.ids.filter { id -> gewaehlt.none { it.id == id } }.forEach { id ->
            val r = Reaktion(Aktion.RICHTLINIE_EIN, id)
            SchalterZeile(titel = richtlinienname(id.wert), an = false, onAenderung = { b.umschalten(r) })
        }
    }
}
