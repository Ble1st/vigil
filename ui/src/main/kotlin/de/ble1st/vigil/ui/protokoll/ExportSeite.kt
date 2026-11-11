@file:Suppress("MatchingDeclarationName") // Seiten Export und ExportPruefen + ihr ViewModel

package de.ble1st.vigil.ui.protokoll

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.bericht.Exportgrund
import de.ble1st.vigil.kern.protokoll.Exportbefund
import de.ble1st.vigil.kern.protokoll.Exporturteil
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Praefixbefund
import de.ble1st.vigil.kern.protokoll.Signaturbefund
import de.ble1st.vigil.kern.protokoll.Vorkettenabgleich
import de.ble1st.vigil.kern.waechter.Schluesselattestierung
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.einstellungen.stufeKurz
import de.ble1st.vigil.ui.gemeinsam.NeuLesenImVordergrund
import de.ble1st.vigil.ui.gemeinsam.Zeitformat
import de.ble1st.vigil.ui.gemeinsam.exporthinweisText
import de.ble1st.vigil.ui.gemeinsam.mehrzahlMenge
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import de.ble1st.vigil.ui.schutz.Wertzeile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Zustand der Seiten Export und ExportPruefen. */
data class ExportZustand(
    val bild: Exportbild? = null,
    val gelesen: Boolean = false,
    val laeuft: Boolean = false,
    val befund: Exportbefund? = null,
    val geprueft: Boolean = false,
    @param:StringRes val meldung: Int? = null,
    /** V-02: Attestierungszustand des Protokollschlüssels (gespeichert, sonst aus der Stufe abgeleitet). */
    val attestierung: Schluesselattestierung = Schluesselattestierung.UNBEKANNT,
    /** Keystore-Stufe des Protokollschlüssels – für die stufe-präzise Attestierungsanzeige. */
    val keystoreStufe: String? = null,
)

/**
 * Seiten „Export“ und „ExportPruefen“ (M6 Dl. 2): signierter Export per SAF, Prüfung einer Exportdatei (nur lesen),
 * E-38/E-45-Ausweg mit Bestätigungswort und frischer PIN (Nachweisfluss `mitWortUndPin`; E-45 migriert eine
 * HMAC-Kette auf Signaturen).
 */
class ExportViewModel(private val abh: ExportAbhaengigkeiten) : ViewModel() {
    /** E-97: Änderungszähler der Lage (Protokollzeilen). */
    val lageStand: kotlinx.coroutines.flow.StateFlow<Long> get() = abh.lageStand

    private val zustand = MutableStateFlow(ExportZustand())
    val stand: StateFlow<ExportZustand> = zustand.asStateFlow()
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz
    val fluss = Nachweisfluss(abh, viewModelScope) { fertig() }

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    fun exportieren(ziel: Uri?) {
        if (ziel == null || zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        viewModelScope.launch {
            val ok = abh.exportieren(ziel)
            val meldung = if (ok) R.string.ex_geschrieben else R.string.ex_fehler
            zustand.update { it.copy(laeuft = false, meldung = meldung) }
            neuLesen()
        }
    }

    fun pruefen(quelle: Uri?) {
        if (quelle == null || zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, befund = null, geprueft = false) }
        viewModelScope.launch {
            val b = abh.exportPruefen(quelle)
            zustand.update { it.copy(laeuft = false, befund = b, geprueft = true) }
        }
    }

    /** E-38/E-45: erst das Bestätigungswort, dann die frische PIN im selben Vorgang. */
    fun schluesselNeu() {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        fluss.mitWortUndPin(emptyList()) { pin -> abh.schluesselNeuMitPin(pin, fluss.bestaetigtesWort.orEmpty()) }
    }

    private fun fertig() {
        val ok = fluss.zuletztBestanden
        zustand.update { it.copy(laeuft = false, meldung = if (ok) R.string.ex_e38_fertig else null) }
        viewModelScope.launch { neuLesen() }
    }

    private suspend fun neuLesen() {
        val b = abh.exportbild()
        // V-02: Attestierung des Protokollschlüssels aus dem Betriebsbild (Bereich Betrieb, Seite Info) –
        // gespeicherter Datensatz zuerst, erst ohne Datensatz (V1-Schlüssel) Ableitung aus der Stufe.
        val betrieb = abh.betriebsbild()
        val attestierung = betrieb?.attestierung?.takeIf { it != Schluesselattestierung.UNBEKANNT }
            ?: Schluesselattestierung.ausStufeText(betrieb?.keystoreStufe)
        zustand.update {
            it.copy(bild = b, attestierung = attestierung, keystoreStufe = betrieb?.keystoreStufe, gelesen = true)
        }
    }
}

/** Seite „Export“ mit ViewModel. */
@Composable
fun ExportSeite(vm: ExportViewModel, zurueck: () -> Unit, pruefenOeffnen: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    // E-97: solange die Seite sichtbar ist, nach jeder Lage-Änderung neu lesen (wie die Startseite).
    NeuLesenImVordergrund(vm.lageStand, vm::laden)
    val z by vm.stand.collectAsStateWithLifecycle()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ZIP)) { vm.exportieren(it) }
    ExportInhalt(z, zurueck, { export.launch(Exportname.jetzt()) }, pruefenOeffnen, vm::schluesselNeu)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/** Inhalt der Seite Export (ohne ViewModel; Tests). */
@Composable
fun ExportInhalt(
    z: ExportZustand,
    zurueck: (() -> Unit)?,
    exportieren: () -> Unit,
    pruefenOeffnen: () -> Unit,
    schluesselNeu: () -> Unit,
) {
    VigilSeite(
        titel = stringResource(R.string.seite_export),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
        rueckmeldungTag = "ex_meldung",
    ) {
        val b = z.bild
        when {
            !z.gelesen -> Text(stringResource(R.string.ex_laedt))
            b == null -> Text(stringResource(R.string.nicht_lesbar), style = MaterialTheme.typography.bodyLarge)
            else -> {
                if (b.schluesselFehlt) AuswegAbschnitt(z.laeuft, schluesselNeu)
                StandAbschnitt(b, z.attestierung, z.keystoreStufe)
                ListenAbschnitt(titel = stringResource(R.string.ex_exportieren_titel)) {
                    Text(stringResource(R.string.ex_signatur_text), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = exportieren, enabled = !z.laeuft, modifier = knopf("ex_exportieren")) {
                        Text(stringResource(R.string.ex_exportieren))
                    }
                    OutlinedButton(onClick = pruefenOeffnen, modifier = knopf("ex_pruefen_oeffnen")) {
                        Text(stringResource(R.string.seite_export_pruefen))
                    }
                }
                if (b.archive.isNotEmpty()) {
                    ListenAbschnitt(titel = stringResource(R.string.ex_archiv)) {
                        Text(stringResource(R.string.ex_archiv_text), style = MaterialTheme.typography.bodyMedium)
                        b.archive.forEach { a ->
                            Wertzeile(a.name, pluralStringResource(R.plurals.ex_bytes, mehrzahlMenge(a.bytes), a.bytes))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StandAbschnitt(b: Exportbild, attestierung: Schluesselattestierung, keystoreStufe: String?) {
    ListenAbschnitt(titel = stringResource(R.string.ex_stand)) {
        if (b.grund != Exportgrund.KEINER) {
            StatusBadge(StatusStufe.WARNUNG, text = stringResource(R.string.ex_faellig))
            Text(
                exporthinweisText(b.hinweis),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("ex_hinweis"),
            )
        }
        Wertzeile(
            stringResource(R.string.einst_letzter_export),
            b.letzterExportWandMs?.let(::datum) ?: stringResource(R.string.export_nie),
        )
        Wertzeile(stringResource(R.string.ex_anzahl), b.exporte.toString())
        Wertzeile(
            stringResource(R.string.ex_offen),
            b.offeneZeilen?.let { n ->
                pluralStringResource(R.plurals.ex_offen_wert, mehrzahlMenge(n), n,
                    b.fuellstand ?: 0)
            }
                ?: stringResource(R.string.nicht_lesbar),
        )
        // V-02: die Signatur rechnet mit dem Protokollschlüssel (E-45: ECDSA-Paar) – dessen Attestierung steht hier.
        Wertzeile(stringResource(R.string.ex_attestierung), attestierungsText(attestierung, keystoreStufe))
        // SA-03 (1.1.16): die Schlüssel-ID bindet einen Export am PC an dieses Gerät (--geraeteschluessel).
        Wertzeile(
            stringResource(R.string.ex_schluessel_id),
            b.schluesselId?.let(::idGruppen) ?: stringResource(R.string.nicht_lesbar),
            code = b.schluesselId != null,
        )
    }
}

/** SA-03: die 64 Hex-Zeichen der Schlüssel-ID in Vierergruppen (zum Abgleich mit dem PC-Werkzeug lesbar). */
internal fun idGruppen(id: String): String = id.chunked(ID_GRUPPE).joinToString(" ")

private const val ID_GRUPPE = 4

/**
 * V-02: Anzeige des Attestierungszustands des Protokollschlüssels – Software (Emulator, Geräte ohne
 * TEE/StrongBox) ist „nicht attestierbar“, TEE/StrongBox „attestiert" (bei der Erzeugung gegen den Google
 * Hardware Attestation Root verifiziert, Ergebnis in der Attestierungsablage gespeichert). Nicht attestierbar
 * bei TEE/StrongBox heißt: das Gerät liefert keine Attestierungskette (Messung 10.10.2026, damals HMAC-Schlüssel;
 * seit 0.9.3 ist der Protokollschlüssel (E-45) ein ECDSA-Paar).
 */
@Composable
private fun attestierungsText(attestierung: Schluesselattestierung, keystoreStufe: String?): String =
    when (attestierung) {
        Schluesselattestierung.ATTESTIERT -> stringResource(R.string.ex_attest_attestiert)
        Schluesselattestierung.NICHT_ATTESTIERBAR -> if (keystoreStufe == "SOFTWARE") {
            stringResource(R.string.ex_attest_nicht)
        } else {
            stringResource(R.string.ex_attest_nicht_tee, stufeKurz(keystoreStufe))
        }
        Schluesselattestierung.UNBEKANNT -> stringResource(R.string.nicht_lesbar)
    }

@Composable
private fun AuswegAbschnitt(laeuft: Boolean, schluesselNeu: () -> Unit) {
    ListenAbschnitt(titel = stringResource(R.string.ex_e38_titel)) {
        StatusBadge(StatusStufe.WARNUNG, text = stringResource(R.string.ex_e38_badge))
        Text(stringResource(R.string.ex_e38_text), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = schluesselNeu, enabled = !laeuft, modifier = knopf("ex_e38")) {
            Text(stringResource(R.string.ex_e38_knopf))
        }
    }
}

/** Seite „ExportPruefen“ mit ViewModel. */
@Composable
fun ExportPruefenSeite(vm: ExportViewModel, zurueck: () -> Unit) {
    val z by vm.stand.collectAsStateWithLifecycle()
    val waehlen = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.pruefen(it) }
    ExportPruefenInhalt(z, zurueck) { waehlen.launch(arrayOf(ZIP, "application/octet-stream")) }
}

/** Inhalt der Seite ExportPruefen (ohne ViewModel; Tests). */
@Composable
fun ExportPruefenInhalt(z: ExportZustand, zurueck: (() -> Unit)?, waehlen: () -> Unit) {
    VigilSeite(titel = stringResource(R.string.seite_export_pruefen), zurueck = zurueck) {
        ListenAbschnitt(titel = stringResource(R.string.ex_pruefen_titel)) {
            Text(stringResource(R.string.ex_pruefen_text), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = waehlen, enabled = !z.laeuft, modifier = knopf("ex_waehlen")) {
                Text(stringResource(R.string.ex_waehlen))
            }
        }
        val b = z.befund
        when {
            z.laeuft -> Text(stringResource(R.string.ex_prueft))
            z.geprueft && b == null ->
                Text(stringResource(R.string.ex_unlesbar), modifier = Modifier.testTag("ex_urteil"))
            b != null -> Befund(b)
        }
    }
}

@Composable
private fun Befund(b: Exportbefund) {
    val (stufe, text) = when (b.urteil) {
        Exporturteil.INTAKT -> StatusStufe.OK to R.string.ex_u_intakt
        Exporturteil.ABBRUCH -> StatusStufe.HINWEIS to R.string.ex_u_abbruch
        Exporturteil.BRUCH -> StatusStufe.GEFAHR to R.string.ex_u_bruch
        Exporturteil.SIGNATUR_PASST_NICHT -> StatusStufe.WARNUNG to R.string.ex_u_signatur
        Exporturteil.UNPRUEFBAR -> StatusStufe.WARNUNG to R.string.ex_u_unpruefbar
        Exporturteil.KEIN_EXPORT -> StatusStufe.WARNUNG to R.string.ex_u_kein
    }
    ListenAbschnitt(titel = stringResource(R.string.ex_ergebnis)) {
        StatusBadge(stufe, text = stringResource(text), modifier = Modifier.testTag("ex_urteil"))
        b.grund?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        SignaturUndPraefix(b)
        Wertzeile(stringResource(R.string.ex_zeilen), "${b.zeilen} (${b.ersteN ?: "–"}…${b.letzteN ?: "–"})")
        b.erstelltWandMs?.let { Wertzeile(stringResource(R.string.ex_erstellt), datum(it)) }
        b.dateifehler.forEach { f -> Wertzeile(f.name, f.grund) }
        b.archive.forEach { a ->
            Wertzeile(a.name, pluralStringResource(R.plurals.ex_archiv_wert, a.zeilen, a.zeilen, kette(a.verkettung)))
        }
        Text(stringResource(R.string.ex_beweis), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * M6-D2 Befund 1: bei verändertem oder unprüfbarem Inhalt keine beruhigenden Sätze – die Signatur deckt nur das
 * Manifest, der Präfix-Vergleich ist dann nicht verlässlich.
 */
@Composable
private fun SignaturUndPraefix(b: Exportbefund) {
    val verlaesslich = b.urteil == Exporturteil.INTAKT || b.urteil == Exporturteil.ABBRUCH
    val signatur = if (b.signatur == Signaturbefund.GUELTIG && !verlaesslich) {
        stringResource(R.string.ex_s_nur_manifest)
    } else {
        stringResource(signaturText(b.signatur))
    }
    Text(
        stringResource(R.string.ex_signatur) + ": " + signatur,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.testTag("ex_signatur"),
    )
    Wertzeile(stringResource(R.string.ex_kette), ketteText(b))
    val praefix = if (verlaesslich) praefixText(b.praefix) else stringResource(R.string.ex_p_nicht_verlaesslich)
    Text(
        stringResource(R.string.ex_praefix) + ": " + praefix,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.testTag("ex_praefix"),
    )
}

@StringRes
private fun signaturText(s: Signaturbefund): Int = when (s) {
    Signaturbefund.GUELTIG -> R.string.ex_s_gueltig
    Signaturbefund.PASST_NICHT -> R.string.ex_s_passt_nicht
    Signaturbefund.NICHT_PRUEFBAR -> R.string.ex_s_nicht_pruefbar
    Signaturbefund.FEHLT -> R.string.ex_s_fehlt
}

@Composable
private fun ketteText(b: Exportbefund): String {
    val k = b.kette ?: return stringResource(R.string.nicht_lesbar)
    val zusatz = if (b.mitSignatur) "" else " " + stringResource(R.string.ex_ohne_signatur)
    return kette(k) + zusatz
}

@Composable
private fun kette(k: Kettenbefund): String = when (k) {
    is Kettenbefund.Intakt -> pluralStringResource(R.plurals.ex_k_intakt, k.zeilen, k.zeilen)
    is Kettenbefund.Abbruch -> stringResource(R.string.ex_k_abbruch, k.position, k.grund)
    is Kettenbefund.Bruch -> stringResource(R.string.ex_k_bruch, k.position, k.grund)
    is Kettenbefund.Unpruefbar -> stringResource(R.string.ex_k_unpruefbar, k.grund)
}

@Composable
private fun praefixText(p: Praefixbefund): String = when (p) {
    is Praefixbefund.Teil -> stringResource(R.string.ex_p_teil, p.bisN)
    is Praefixbefund.Abweichend -> stringResource(R.string.ex_p_abweichend, p.abN, p.grund)
    is Praefixbefund.Vorher -> stringResource(R.string.ex_p_vorher, p.bisN)
    is Praefixbefund.Unbekannt -> p.grund
    // Feature-Test 4 (1.1.4): Export aus der Kette vor „Protokoll löschen“ (Löschvermerk am Anfang der heutigen).
    is Praefixbefund.AusVorkette -> vorketteText(p)
}

/** N-B1 (Feature-Test 5, 1.1.5): abgestuft – vollständig, Lücke nach dem letzten Export, nicht prüfbar, fremd. */
@Composable
private fun vorketteText(p: Praefixbefund.AusVorkette): String {
    val fehlend = p.fehlend
    return when {
        p.abgleich == Vorkettenabgleich.PASST -> stringResource(R.string.ex_p_vor_loeschung_passt, p.bisN)
        p.abgleich == Vorkettenabgleich.WIDERSPRICHT -> stringResource(R.string.ex_p_vor_loeschung_fremd, p.bisN)
        fehlend == null -> stringResource(R.string.ex_p_vor_loeschung_unbekannt, p.bisN)
        p.abgleich == Vorkettenabgleich.LUECKE ->
            pluralStringResource(R.plurals.ex_p_vor_loeschung_luecke, mehrzahlMenge(fehlend), p.bisN, fehlend)
        else -> pluralStringResource(R.plurals.ex_p_vor_loeschung_unbelegt, mehrzahlMenge(fehlend), p.bisN, fehlend)
    }
}

private fun datum(wandMs: Long): String =
    Zeitformat.datumZeit(wandMs)

private fun knopf(tag: String) = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag(tag)

private const val ZIP = "application/zip"
