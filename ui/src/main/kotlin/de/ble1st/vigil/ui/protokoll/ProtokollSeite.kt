package de.ble1st.vigil.ui.protokoll

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.StatusAussage
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.NeuLesenImVordergrund
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.sichereDialogEigenschaften
import de.ble1st.vigil.ui.schutz.Richtlinientexte
import de.ble1st.vigil.ui.schutz.Wertzeile
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Protokoll-Seite mit ViewModel (liest beim Öffnen einmal). */
@Composable
fun ProtokollSeite(
    vm: ProtokollViewModel,
    zurueck: () -> Unit,
    export: (() -> Unit)? = null,
    sicherheitsprotokoll: (() -> Unit)? = null,
    wochenbericht: (() -> Unit)? = null,
    netzverkehr: (() -> Unit)? = null,
    entsperrchronik: (() -> Unit)? = null,
) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    // E-97: solange die Seite sichtbar ist, nach jeder Lage-Änderung neu lesen (wie die Startseite).
    NeuLesenImVordergrund(vm.lageStand, vm::laden)
    val z by vm.stand.collectAsStateWithLifecycle()
    val a = Protokollaktionen(vm::typ, vm::stufe, vm::mehr, vm::detail, vm::laden, vm::loeschenDialog, vm::loeschen)
    ProtokollInhalt(z, zurueck, a, sicherheitsprotokoll, export, wochenbericht, netzverkehr, entsperrchronik)
    // E-108/M1: nach der Bestätigung folgt die frische PIN im selben Vorgang.
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/** Protokoll (Plan §3.4): Kettenstatus als Textstatus, Filter, Liste neueste zuerst, Detail-Dialog. */
@Composable
fun ProtokollInhalt(
    z: ProtokollZustand,
    zurueck: (() -> Unit)?,
    a: Protokollaktionen,
    sicherheitsprotokoll: (() -> Unit)? = null,
    export: (() -> Unit)? = null,
    wochenbericht: (() -> Unit)? = null,
    netzverkehr: (() -> Unit)? = null,
    entsperrchronik: (() -> Unit)? = null,
) {
    VigilSeite(titel = stringResource(R.string.seite_protokoll), zurueck = zurueck) {
        val wege = listOf(sicherheitsprotokoll, export, wochenbericht, netzverkehr, entsperrchronik)
        if (wege.any { it != null }) {
            ListenAbschnitt {
                sicherheitsprotokoll?.let {
                    NavigationsZeile(titel = stringResource(R.string.seite_sicherheitsprotokoll), onClick = it)
                }
                // M6 Dl. 2: signierter Export und Prüfung (Seiten Export, ExportPruefen).
                export?.let { NavigationsZeile(titel = stringResource(R.string.seite_export), onClick = it) }
                // M6 Dl. 3: Wochenbericht (#54) – aktueller Bericht und Verlauf.
                wochenbericht?.let {
                    NavigationsZeile(titel = stringResource(R.string.seite_wochenbericht), onClick = it)
                }
                // Auswerter: Domains je App (Netzprotokoll) und Entsperr-Chronik (Sicherheitsprotokoll).
                netzverkehr?.let { NavigationsZeile(titel = stringResource(R.string.seite_netzverkehr), onClick = it) }
                entsperrchronik?.let {
                    NavigationsZeile(titel = stringResource(R.string.seite_entsperrchronik), onClick = it)
                }
            }
        }
        if (!z.gelesen) {
            Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        Kettenstatus(z.befund)
        val zeilen = z.zeilen
        if (zeilen == null) {
            Text(stringResource(R.string.prot_nicht_lesbar), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        Filter(z, a)
        val gefiltert = z.gefiltert
        Text(
            stringResource(R.string.prot_anzahl, minOf(z.sichtbar, gefiltert.size), gefiltert.size, zeilen.size),
            style = MaterialTheme.typography.bodyMedium,
        )
        ListenAbschnitt {
            gefiltert.take(z.sichtbar).forEachIndexed { i, k ->
                if (i > 0) Trennlinie()
                Zeile(k) { a.detail(k) }
            }
        }
        if (gefiltert.size > z.sichtbar) {
            OutlinedButton(
                onClick = a.mehr,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("prot_mehr"),
            ) { Text(stringResource(R.string.prot_mehr, ProtokollViewModel.SEITE)) }
        }
        OutlinedButton(
            onClick = a.neuLaden,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
        ) { Text(stringResource(R.string.prot_neu_laden)) }
        OutlinedButton(
            onClick = { a.loeschenDialog(true) },
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("prot_loeschen"),
        ) { Text(stringResource(R.string.prot_loeschen)) }
    }
    if (z.loeschenOffen) {
        AlertDialog(
            onDismissRequest = { a.loeschenDialog(false) },
            properties = sichereDialogEigenschaften(),
            shape = VigilFormen.sehrGross,
            title = {
                Text(stringResource(R.string.prot_loeschen_titel), style = MaterialTheme.typography.headlineSmall)
            },
            text = { Text(stringResource(R.string.prot_loeschen_text), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(onClick = {
                    a.loeschenDialog(false)
                    a.loeschen()
                }) { Text(stringResource(R.string.prot_loeschen_ja)) }
            },
            dismissButton = {
                TextButton(onClick = { a.loeschenDialog(false) }) { Text(stringResource(R.string.abbrechen)) }
            },
        )
    }
    z.detail?.let { Detail(it) { a.detail(null) } }
}

/** Kettenstatus als **Wort und Satz** (nie Farbe allein): intakt, Schreiben unterbrochen, Bruch, nicht prüfbar. */
@Composable
fun Kettenstatus(b: Kettenbefund?) {
    val (aussage, stufe, satz) = when (b) {
        is Kettenbefund.Intakt ->
            Triple(R.string.prot_intakt, StatusStufe.OK, stringResource(R.string.prot_intakt_satz, b.zeilen))
        is Kettenbefund.Abbruch ->
            Triple(R.string.prot_abbruch, StatusStufe.HINWEIS, stringResource(R.string.prot_abbruch_satz))
        is Kettenbefund.Bruch ->
            Triple(R.string.prot_bruch, StatusStufe.GEFAHR, stringResource(R.string.prot_bruch_satz))
        is Kettenbefund.Unpruefbar ->
            Triple(R.string.prot_unpruefbar, StatusStufe.WARNUNG, stringResource(R.string.prot_unpruefbar_satz))
        null -> Triple(R.string.prot_unpruefbar, StatusStufe.WARNUNG, stringResource(R.string.prot_nicht_lesbar))
    }
    StatusAussage(aussage = stringResource(aussage), stufe = stufe, satz = satz, modifier = Modifier.testTag("kette"))
}

@Composable
private fun Filter(z: ProtokollZustand, a: Protokollaktionen) {
    Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
        Text(stringResource(R.string.prot_filter_typ), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            Typfilter.entries.forEach { t ->
                FilterChip(
                    selected = z.typ == t,
                    onClick = { a.typ(t) },
                    label = { Text(stringResource(t.titel)) },
                    modifier = Modifier.testTag("typ_${t.name}"),
                )
            }
        }
        Text(stringResource(R.string.prot_filter_stufe), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            Stufenfilter.entries.forEach { s ->
                FilterChip(
                    selected = z.stufe == s,
                    onClick = { a.stufe(s) },
                    label = { Text(stringResource(s.titel)) },
                    modifier = Modifier.testTag("stufe_${s.name}"),
                )
            }
        }
    }
}

@Composable
private fun Zeile(k: Kettenzeile, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.zeileZweizeilig)
            .testTag("zeile_${k.n}")
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = VigilAbstand.s),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        Text(
            stringResource(R.string.prot_kopf, k.n, zeit(k.wandMs), typName(k.typ)),
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            ProtokollZustand.kurz(k, idName(), Kernuebersetzung.uebersetzer()),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun Detail(k: Kettenzeile, onSchliessen: () -> Unit) {
    AlertDialog(
        onDismissRequest = onSchliessen,
        properties = sichereDialogEigenschaften(),
        shape = VigilFormen.sehrGross,
        title = { Text(stringResource(R.string.prot_detail, k.n), style = MaterialTheme.typography.headlineSmall) },
        text = { ProtokollDetailInhalt(k, Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { Button(onClick = onSchliessen) { Text(stringResource(R.string.verstanden)) } },
    )
}

/**
 * Felder des Details. **O-1 (Feature-Test 5, 1.1.5):** Sicherheitszeilen mit Vorlage (etwa der Löschvermerk) stehen
 * unter „Inhalt“ in der Sprache der Oberfläche, der gespeicherte deutsche Text darunter als „Original (Protokoll)“ –
 * bis 1.1.4 zeigte das Detail auch englisch nur den Rohtext.
 */
@Composable
internal fun ProtokollDetailInhalt(k: Kettenzeile, modifier: Modifier = Modifier) {
    val uebersetzt = ProtokollZustand.inhaltUebersetzt(k, Kernuebersetzung.uebersetzer())
    Column(modifier.testTag("detail_${k.n}"), verticalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
        Wertzeile(stringResource(R.string.prot_feld_n), k.n.toString())
        Wertzeile(stringResource(R.string.prot_feld_wand), zeit(k.wandMs))
        Wertzeile(stringResource(R.string.prot_feld_lauf), k.laufMs.toString())
        Wertzeile(stringResource(R.string.prot_feld_typ), typName(k.typ))
        Text(stringResource(R.string.prot_feld_inhalt), style = MaterialTheme.typography.titleSmall)
        if (uebersetzt != null) {
            Text(uebersetzt, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.prot_feld_original), style = MaterialTheme.typography.titleSmall)
        }
        Text(k.inhalt, style = VigilTypo.code)
        Text(stringResource(R.string.prot_feld_prev), style = MaterialTheme.typography.titleSmall)
        Text(k.prev, style = VigilTypo.code)
        Text(stringResource(R.string.prot_feld_sig), style = MaterialTheme.typography.titleSmall)
        Text(Kette.auth(k) ?: "–", style = VigilTypo.code)
    }
}

private fun zeit(wandMs: Long): String = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
    .format(Instant.ofEpochMilli(wandMs).atZone(ZoneId.systemDefault()))

/** Katalog-ID → Klartextname (M3-Befund 8); unbekannte oder ungültige Kennungen bleiben stehen. */
@Composable
private fun idName(): (String) -> String {
    val res = LocalContext.current.resources
    return { id ->
        runCatching { Richtlinientexte.zu(KatalogId(id)) }.getOrNull()?.let { res.getString(it.name) } ?: id
    }
}

/**
 * Eintragstyp als Wort (M3-Befund 8: kein „VORGANG“/„SCHRITT“) – im Zeilenkopf und, seit **P-B2 (Feature-Test 6,
 * 1.1.6)**, auch im Detail (bis 1.1.5 stand dort der rohe Name, in en etwa „Type SICHERHEIT“). Ein unbekannter Typ
 * einer späteren Version bleibt stehen.
 */
@Composable
internal fun typName(typ: String): String = typWort(typ)?.let { stringResource(it) } ?: typ

/** Text des Typs [typ] (gespeicherter Name); `null` = kein [Eintragstyp] dieser Version. */
@StringRes
internal fun typWort(typ: String): Int? = Eintragstyp.entries.firstOrNull { it.name == typ }?.let { typWort(it) }

/** Text je [Eintragstyp] – vollständig über `when`, ein neuer Typ braucht hier sein Wort. */
@StringRes
internal fun typWort(typ: Eintragstyp): Int = when (typ) {
    Eintragstyp.VORGANG -> R.string.prot_typ_vorgang
    Eintragstyp.SCHRITT -> R.string.prot_typ_schritt
    Eintragstyp.EREIGNIS -> R.string.prot_typ_ereignis
    Eintragstyp.ZUSAMMENFASSUNG -> R.string.prot_typ_zusammenfassung
    Eintragstyp.WAECHTER -> R.string.prot_typ_waechter
    Eintragstyp.REAKTION -> R.string.prot_typ_reaktion
    Eintragstyp.KUERZUNG -> R.string.prot_typ_kuerzung
    Eintragstyp.BERICHT -> R.string.prot_typ_bericht
    Eintragstyp.SELBSTTEST -> R.string.prot_typ_selbsttest
    Eintragstyp.SICHERHEIT -> R.string.prot_typ_sicherheit
}
