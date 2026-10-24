@file:Suppress("MatchingDeclarationName") // Seite + ihr ViewModel + Abhängigkeiten

package de.ble1st.vigil.ui.einstellungen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.kern.update.Regelstand
import de.ble1st.vigil.kern.update.Updatepruefung
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Kerntexte
import de.ble1st.vigil.ui.gemeinsam.kernText
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import de.ble1st.vigil.ui.schutz.Wertzeile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Was die Seite `Update` zeigt (#63, M7).
 *
 * @property pruefung letzte Prüfung dieses Prozesses (Regeln im Klartext), `null` = noch keine Datei gewählt.
 * @property letztes letztes Session-Ergebnis (Klartext mit Zeit), `null` = keines.
 * @property start Ergebnis des letzten „Installieren“ (gestartet/verweigert/abgebrochen), `null` = keines.
 */
data class Updatebild(
    val versionName: String,
    val versionCode: Long,
    val deviceOwner: Boolean,
    val pruefung: Updatepruefung?,
    val letztes: String?,
    val start: String?,
    val sitzungOffen: Boolean,
)

/** Was `ui.einstellungen` für die Seite `Update` braucht; `:app` implementiert es (`Updatedienst`). */
interface UpdateAbhaengigkeiten : NachweisAbhaengigkeiten {
    suspend fun updatebild(): Updatebild?

    /** Die per SAF gewählte Datei in den eigenen Speicher kopieren (Hash 1) und alle Regeln prüfen. */
    suspend fun updatePruefen(quelle: Uri): Updatepruefung?

    /** Die geprüfte Datei installieren – nur mit **frischer PIN** im selben Vorgang (`Nachweisstelle.mitPin`). */
    suspend fun updateInstallierenMitPin(pin: CharArray): Pinantwort

    /** Kopie und Prüfung verwerfen („Andere Datei wählen“). */
    suspend fun updateVerwerfen()
}

/** Zustand der Seite; [laeuft] = Prüfung oder Installation im Gang. */
data class UpdateZustand(val bild: Updatebild? = null, val gelesen: Boolean = false, val laeuft: Boolean = false)

/**
 * Seite `Update` (Plan §3.4/§4.8): installierte Version, „APK wählen“ (SAF `OpenDocument`), Prüfergebnis je Regel im
 * Klartext, „Installieren“ (frische PIN), Ergebnis. Die Regeln entscheidet `kern/update` – zweimal (Prüfung und
 * unmittelbar vor der Session); die Seite zeigt nur.
 */
class UpdateViewModel(private val abh: UpdateAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(UpdateZustand())
    val stand: StateFlow<UpdateZustand> = zustand.asStateFlow()
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    val fluss = Nachweisfluss(abh, viewModelScope) { _ -> fertig() }

    /**
     * M7-Gesamttest Befund 3c: Hat der Nutzer auf **dieser** Seite eine Datei gewählt? Vorher zeigt die Seite kein
     * Prüfergebnis – auch nicht das einer früheren (etwa per Debug geprüften) Datei.
     */
    private var gewaehlt = false

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    fun pruefen(quelle: Uri?) {
        if (quelle == null || zustand.value.laeuft) return
        gewaehlt = true
        zustand.update { it.copy(laeuft = true) }
        viewModelScope.launch {
            abh.updatePruefen(quelle)
            neuLesen()
        }
    }

    fun installieren() {
        if (zustand.value.laeuft || zustand.value.bild?.pruefung?.erlaubt != true) return
        zustand.update { it.copy(laeuft = true) }
        fluss.mitPin { pin -> abh.updateInstallierenMitPin(pin) }
    }

    fun verwerfen() {
        gewaehlt = false
        viewModelScope.launch {
            abh.updateVerwerfen()
            neuLesen()
        }
    }

    private fun fertig() {
        viewModelScope.launch { neuLesen() }
    }

    private suspend fun neuLesen() {
        val b = abh.updatebild()?.let { if (gewaehlt) it else it.copy(pruefung = null) }
        zustand.update { it.copy(bild = b, gelesen = true, laeuft = false) }
    }
}

/** Seite `Update` mit ViewModel. */
@Composable
fun UpdateSeite(vm: UpdateViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    val waehlen = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.pruefen(it) }
    UpdateInhalt(z, zurueck, { waehlen.launch(arrayOf(APK, BELIEBIG)) }, vm::installieren, vm::verwerfen)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/** Inhalt der Seite (ohne ViewModel; Tests). */
@Composable
fun UpdateInhalt(
    z: UpdateZustand,
    zurueck: (() -> Unit)?,
    waehlen: () -> Unit,
    installieren: () -> Unit,
    verwerfen: () -> Unit,
) {
    VigilSeite(titel = stringResource(R.string.seite_update), zurueck = zurueck) {
        val b = z.bild
        when {
            !z.gelesen -> Text(stringResource(R.string.einst_laedt))
            b == null -> Text(stringResource(R.string.up_unlesbar), style = MaterialTheme.typography.bodyLarge)
            else -> {
                ListenAbschnitt(titel = stringResource(R.string.up_installiert)) {
                    Wertzeile(stringResource(R.string.info_version_name), b.versionName)
                    Trennlinie()
                    Wertzeile(stringResource(R.string.info_version_code), b.versionCode.toString())
                    if (!b.deviceOwner) Text(stringResource(R.string.up_kein_do), Modifier.testTag("up_kein_do"))
                    if (b.sitzungOffen) Text(stringResource(R.string.up_sitzung_offen))
                }
                ListenAbschnitt(titel = stringResource(R.string.up_datei)) {
                    Text(stringResource(R.string.up_datei_text), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = waehlen, enabled = !z.laeuft, modifier = Modifier.knopf("up_waehlen")) {
                        Text(stringResource(R.string.up_waehlen))
                    }
                }
                b.pruefung?.let { Pruefabschnitt(it, z.laeuft, installieren, verwerfen) }
                ErgebnisAbschnitt(b)
            }
        }
    }
}

@Composable
private fun Pruefabschnitt(p: Updatepruefung, laeuft: Boolean, installieren: () -> Unit, verwerfen: () -> Unit) {
    ListenAbschnitt(titel = stringResource(R.string.up_pruefung)) {
        StatusBadge(
            if (p.erlaubt) StatusStufe.OK else StatusStufe.WARNUNG,
            text = stringResource(if (p.erlaubt) R.string.up_erlaubt else R.string.up_verweigert),
            modifier = Modifier.testTag("up_urteil"),
        )
        Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
            p.regeln.forEach { r ->
                val zeichen = when (r.stand) {
                    Regelstand.ERFUELLT -> stringResource(R.string.up_ok)
                    Regelstand.VERLETZT -> stringResource(R.string.up_nein)
                    Regelstand.OFFEN -> stringResource(R.string.up_offen)
                }
                val regel = stringResource(Kerntexte.updateregel(r.regel))
                val text = Kerntexte.regeltext(r.text)?.let { stringResource(it) } ?: kernText(r.text)
                Text("$zeichen $regel: $text", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (p.erlaubt) {
            Text(stringResource(R.string.up_pin_hinweis), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = installieren, enabled = !laeuft, modifier = Modifier.knopf("up_installieren")) {
                Text(stringResource(R.string.up_installieren))
            }
        }
        OutlinedButton(onClick = verwerfen, enabled = !laeuft, modifier = Modifier.knopf("up_verwerfen")) {
            Text(stringResource(R.string.up_verwerfen))
        }
    }
}

@Composable
private fun ErgebnisAbschnitt(b: Updatebild) {
    if (b.start == null && b.letztes == null) return
    ListenAbschnitt(titel = stringResource(R.string.up_ergebnis)) {
        // B-7: Ergebnis in der Sprache der Oberfläche; „letztes“ trägt hinten die Zeit „(TT.MM.JJJJ, HH:MM)“.
        b.start?.let {
            Text(kernText(it), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("up_start"))
        }
        b.letztes?.let {
            val zeit = it.lastIndexOf(" (").takeIf { i -> i > 0 && it.endsWith(")") }
            val anzeige = zeit?.let { i -> kernText(it.substring(0, i)) + it.substring(i) } ?: kernText(it)
            Text(anzeige, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("up_letztes"))
        }
    }
}

private fun Modifier.knopf(tag: String): Modifier = fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag(tag)

private const val APK = "application/vnd.android.package-archive"

/** Manche Dateimanager melden APKs auf microSD als `application/octet-stream`. */
private const val BELIEBIG = "application/octet-stream"
