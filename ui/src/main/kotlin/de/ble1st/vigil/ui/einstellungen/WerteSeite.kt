package de.ble1st.vigil.ui.einstellungen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Komplexitaet
import de.ble1st.vigil.kern.modell.Updatefenster
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.sichereDialogEigenschaften

/** Maßnahmenwerte mit ViewModel (E-43). */
@Composable
fun WerteSeite(vm: EinstellungenViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    WerteInhalt(z, zurueck, vm::wert)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * Maßnahmenwerte (E-43): je Wert die aktuelle Einstellung und ob die Richtlinie an ist; „Ändern“ öffnet eine Auswahl
 * (feste Werte) bzw. ein Feld (DNS-Anbieter, Pakete). Übernehmen verlangt die PIN; bei aktiver Richtlinie folgt der
 * Auftrag über den Pfad (das ViewModel).
 */
@Composable
fun WerteInhalt(z: EinstellungenZustand, zurueck: (() -> Unit)?, uebernehmen: (Einstellwerte) -> Unit) {
    var offen by remember { mutableStateOf<Wertart?>(null) }
    VigilSeite(
        titel = stringResource(R.string.seite_werte),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
    ) {
        val l = z.lage
        val w = l?.werte
        Text(stringResource(R.string.werte_text), style = MaterialTheme.typography.bodyLarge)
        z.ergebnis?.let {
            Text(
                stringResource(R.string.schutz_ergebnis, it.schritte.size, it.abweichungen.size),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (w == null) {
            val text = if (l == null) R.string.einst_laedt else R.string.werte_nicht_lesbar
            Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        ListenAbschnitt {
            Wertart.entries.forEachIndexed { i, a ->
                if (i > 0) Trennlinie()
                val aktiv = a.id in l.soll
                NavigationsZeile(
                    titel = stringResource(a.titel),
                    untertitel = wertText(a, w) + if (aktiv) " · " + stringResource(R.string.werte_aktiv) else "",
                    onClick = { if (!z.laeuft) offen = a },
                    modifier = Modifier.testTag("wert_${a.name}"),
                )
            }
        }
    }
    val a = offen
    val werte = z.lage?.werte
    if (a != null && werte != null) {
        WertDialog(a, werte, onSchliessen = { offen = null }) { neu ->
            offen = null
            uebernehmen(neu)
        }
    }
}

@Composable
fun wertText(a: Wertart, w: Einstellwerte): String = when (a) {
    Wertart.STARKE_AUTH -> stringResource(R.string.werte_stunden, w.starkeAuthStunden)
    Wertart.SPERRZEIT -> sekundenText(w.sperrzeitSekunden)
    Wertart.KOMPLEXITAET -> komplexitaetText(w.komplexitaet)
    Wertart.UPDATE -> fensterText(w.updatefenster)
    Wertart.DNS -> w.dnsHost
    Wertart.EINGABE ->
        w.eingabeFreigabe.sorted().joinToString(", ").ifEmpty { stringResource(R.string.werte_eingabe_leer) }
}

@Composable
private fun sekundenText(s: Int): String = if (s >= MINUTE_S && s % MINUTE_S == 0) {
    stringResource(R.string.werte_minuten, s / MINUTE_S)
} else {
    stringResource(R.string.werte_sekunden, s)
}

@Composable
private fun komplexitaetText(k: Komplexitaet): String = stringResource(
    when (k) {
        Komplexitaet.NIEDRIG -> R.string.komplexitaet_niedrig
        Komplexitaet.MITTEL -> R.string.komplexitaet_mittel
        Komplexitaet.HOCH -> R.string.komplexitaet_hoch
    },
)

@Composable
private fun fensterText(f: Updatefenster): String = stringResource(
    R.string.werte_fenster,
    f.startMinute / MINUTEN_JE_STUNDE,
    f.startMinute % MINUTEN_JE_STUNDE,
    f.endeMinute / MINUTEN_JE_STUNDE,
    f.endeMinute % MINUTEN_JE_STUNDE,
)

/** Auswahl bzw. Eingabe eines Werts; „Übernehmen“ nur bei gültigem, geändertem Wert. */
@Composable
private fun WertDialog(a: Wertart, w: Einstellwerte, onSchliessen: () -> Unit, uebernehmen: (Einstellwerte) -> Unit) {
    var neu by remember(a, w) { mutableStateOf(w) }
    AlertDialog(
        onDismissRequest = onSchliessen,
        properties = sichereDialogEigenschaften(),
        shape = VigilFormen.sehrGross,
        title = { Text(stringResource(a.titel), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
            ) {
                when (a) {
                    Wertart.STARKE_AUTH -> Einstellwerte.STARKE_AUTH_STUNDEN.forEach { h ->
                        Wahl(stringResource(R.string.werte_stunden, h), neu.starkeAuthStunden == h) {
                            neu = neu.copy(starkeAuthStunden = h)
                        }
                    }
                    Wertart.SPERRZEIT -> Einstellwerte.SPERRZEIT_SEKUNDEN.forEach { s ->
                        Wahl(sekundenText(s), neu.sperrzeitSekunden == s) { neu = neu.copy(sperrzeitSekunden = s) }
                    }
                    Wertart.KOMPLEXITAET -> Komplexitaet.entries.forEach { k ->
                        Wahl(komplexitaetText(k), neu.komplexitaet == k) { neu = neu.copy(komplexitaet = k) }
                    }
                    Wertart.UPDATE -> Einstellwerte.UPDATEFENSTER.forEach { f ->
                        Wahl(fensterText(f), neu.updatefenster == f) { neu = neu.copy(updatefenster = f) }
                    }
                    Wertart.DNS -> DnsListe(neu) { neu = it }
                    Wertart.EINGABE -> Pakete(neu.eingabeFreigabe) { neu = neu.copy(eingabeFreigabe = it) }
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = { uebernehmen(neu) },
                enabled = neu != w && neu.mangel() == null,
                modifier = Modifier.testTag("wert_uebernehmen"),
            ) { Text(stringResource(R.string.werte_uebernehmen)) }
        },
        dismissButton = { TextButton(onClick = onSchliessen) { Text(stringResource(R.string.abbrechen)) } },
    )
}

@Composable
private fun Wahl(text: String, gewaehlt: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.trefferMin)
            .selectable(selected = gewaehlt, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s),
    ) {
        RadioButton(selected = gewaehlt, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * Auswahl des DoT-Anbieters (E-43 `dnsHost`, #68 Prüfmechanismus): bekannte Anbieter als Radio-Liste, „Eigene
 * Adresse“ mit Eingabefeld (aktiv, sobald der Host kein bekannter Anbieter ist). Ein ungültiger Host sperrt
 * „Übernehmen“ (über `mangel` wie gehabt). `internal` für direkte Tests – Textfelder in Dialogen erreichen unter
 * Robolectric nie den Idle-Zustand, daher ohne `AlertDialog` getestet.
 */
@Composable
internal fun DnsListe(w: Einstellwerte, onWert: (Einstellwerte) -> Unit) {
    var eigene by remember(w.dnsHost) { mutableStateOf(!Einstellwerte.istBekannterDnsHost(w.dnsHost)) }
    Einstellwerte.DNS_ANBIETER.forEachIndexed { i, a ->
        Wahl(
            "${a.name} (${a.host})",
            !eigene && w.dnsHost == a.host,
            modifier = Modifier.testTag("wert_dns_anbieter_$i"),
        ) {
            eigene = false
            onWert(w.copy(dnsHost = a.host))
        }
    }
    Wahl(
        stringResource(R.string.werte_dns_eigene),
        eigene,
        modifier = Modifier.testTag("wert_dns_eigene"),
    ) { eigene = true }
    if (eigene) {
        Feld(w.dnsHost, Einstellwerte.hostGueltig(w.dnsHost), Modifier.testTag("wert_dns_feld")) {
            onWert(w.copy(dnsHost = it.trim().lowercase()))
        }
    }
    Text(stringResource(R.string.werte_dns_hinweis), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Feld(wert: String, gueltig: Boolean, modifier: Modifier = Modifier, onWert: (String) -> Unit) {
    OutlinedTextField(
        value = wert,
        onValueChange = onWert,
        singleLine = true,
        isError = !gueltig,
        supportingText = if (gueltig) null else ({ Text(stringResource(R.string.werte_ungueltig)) }),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        modifier = modifier,
    )
}

@Composable
private fun Pakete(pakete: Set<String>, onPakete: (Set<String>) -> Unit) {
    var eingabe by remember { mutableStateOf("") }
    pakete.sorted().forEach { p ->
        val weg = stringResource(R.string.werte_paket_weg, p)
        TextButton(onClick = { onPakete(pakete - p) }) { Text(weg) }
    }
    val gueltig = eingabe.isEmpty() || Einstellwerte.paketGueltig(eingabe.trim())
    OutlinedTextField(
        value = eingabe,
        onValueChange = { eingabe = it },
        singleLine = true,
        isError = !gueltig,
        label = { Text(stringResource(R.string.werte_paket_feld)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
    )
    TextButton(
        onClick = {
            onPakete(pakete + eingabe.trim())
            eingabe = ""
        },
        enabled = eingabe.isNotBlank() && gueltig,
    ) { Text(stringResource(R.string.werte_paket_hinzu)) }
}

private const val MINUTE_S = 60
private const val MINUTEN_JE_STUNDE = 60
