@file:Suppress("MatchingDeclarationName") // Seite + ihr ViewModel

package de.ble1st.vigil.ui.waechter

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.Urteiltexte
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Zustand der Seite „Kiosk“; [wahl] = gewählte Strenge (Start), `null` = noch die Vorgabe. */
data class KioskZustand(
    val bild: Kioskbild? = null,
    val gelesen: Boolean = false,
    val wahl: KioskStrenge? = null,
    val laeuft: Boolean = false,
    @param:StringRes val meldung: Int? = null,
) {
    val strenge: KioskStrenge get() = wahl ?: bild?.vorgabe ?: KioskStrenge.STANDARD
}

/**
 * Seite „Kiosk“ (Plan §3.4, M6 Dl. 1): Status, Strenge mit Erklärung, „Notruf im Kiosk geprüft“ (L2C, frische PIN),
 * „Kiosk starten“ als `Auftrag.Kiosk(ein)` über den [de.ble1st.vigil.ui.nachweis.Nachweisfluss] (Rückfragen L2B/L2C
 * im Dialog, Verweigerung mit Grund), danach öffnet der Kiosk-Bildschirm. Ausstieg nur mit PIN oder Code.
 */
class KioskViewModel(private val abh: KioskAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(KioskZustand())
    val stand: StateFlow<KioskZustand> = zustand.asStateFlow()
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    private var startLaeuft = false
    val fluss = de.ble1st.vigil.ui.nachweis.Nachweisfluss(abh, viewModelScope) { e -> fertig(e) }

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    fun waehlen(s: KioskStrenge) = zustand.update { it.copy(wahl = s, meldung = null) }

    /** Kiosk mit der gewählten Strenge starten (Herkunft OBERFLAECHE; Prüfstelle L2 im Pfad). */
    fun starten() {
        if (zustand.value.laeuft || zustand.value.bild?.aktiv == true) return
        startLaeuft = true
        zustand.update { it.copy(laeuft = true, meldung = null) }
        fluss.ausfuehren(Auftrag.Kiosk(ein = true, strenge = zustand.value.strenge, herkunft = Herkunft.OBERFLAECHE))
    }

    /** Laufenden Kiosk wieder zeigen (z. B. nach dem Zurückholen der App). */
    fun zeigen() = abh.kioskZeigen()

    /** Gewählte Strenge als Vorgabe der Kachel speichern (frische PIN). */
    fun alsVorgabe() {
        val s = zustand.value.strenge
        if (zustand.value.laeuft || s == zustand.value.bild?.vorgabe) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        fluss.mitPin { pin -> abh.kioskVorgabeMitPin(pin, s) }
    }

    /** L2C: Notruf im Kiosk geprüft (bzw. zurücknehmen) – frische PIN im selben Vorgang. */
    fun notruf(bestaetigt: Boolean) {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        fluss.mitPin { pin -> abh.notrufMitPin(pin, bestaetigt) }
    }

    private fun fertig(e: Ergebnis?) {
        val war = startLaeuft
        startLaeuft = false
        val meldung = when {
            war && e is Ergebnis.Ausgefuehrt -> R.string.ki_gestartet.also { abh.kioskZeigen() }
            war -> null
            fluss.zuletztBestanden -> R.string.ki_gespeichert
            else -> null
        }
        zustand.update { it.copy(laeuft = false, meldung = meldung) }
        viewModelScope.launch { neuLesen() }
    }

    private suspend fun neuLesen() {
        val b = abh.kioskbild()
        zustand.update { it.copy(bild = b, gelesen = true) }
    }
}

/** Seite „Kiosk“ mit ViewModel. */
@Composable
fun KioskSeite(vm: KioskViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    KioskInhalt(z, zurueck, vm::waehlen, vm::starten, vm::zeigen, vm::alsVorgabe, vm::notruf)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/** Inhalt der Seite (ohne ViewModel; Vorschau und Tests). */
@Suppress("LongParameterList") // je Bedienelement ein Rückruf
@Composable
fun KioskInhalt(
    z: KioskZustand,
    zurueck: (() -> Unit)?,
    waehlen: (KioskStrenge) -> Unit,
    starten: () -> Unit,
    zeigen: () -> Unit,
    alsVorgabe: () -> Unit,
    notruf: (Boolean) -> Unit,
) {
    VigilSeite(
        titel = stringResource(R.string.seite_kiosk),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
        rueckmeldungTag = "ki_meldung",
    ) {
        val b = z.bild
        when {
            !z.gelesen -> Text(stringResource(R.string.ki_laedt))
            b == null -> Text(stringResource(R.string.ki_unlesbar), style = MaterialTheme.typography.bodyLarge)
            else -> {
                StatusAbschnitt(b, zeigen)
                NotrufAbschnitt(b, z.laeuft, notruf)
                if (!b.aktiv) StartAbschnitt(z, b, waehlen, starten, alsVorgabe)
                ListenAbschnitt(titel = stringResource(R.string.ki_hinweise)) {
                    Text(stringResource(R.string.ki_ausstieg), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.ki_reaktion), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun StatusAbschnitt(b: Kioskbild, zeigen: () -> Unit) {
    ListenAbschnitt(titel = stringResource(R.string.ki_status)) {
        if (b.aktiv) {
            StatusBadge(StatusStufe.HINWEIS, text = stringResource(R.string.ki_aktiv, strengeName(b.strenge)))
            Text(stringResource(R.string.ki_aktiv_text), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = zeigen, modifier = knopf("ki_zeigen")) { Text(stringResource(R.string.ki_zeigen)) }
        } else {
            Text(
                stringResource(if (b.deviceOwner) R.string.ki_aus else R.string.ki_kein_do),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("ki_stand"),
            )
        }
    }
}

@Composable
private fun NotrufAbschnitt(b: Kioskbild, laeuft: Boolean, notruf: (Boolean) -> Unit) {
    ListenAbschnitt(titel = stringResource(R.string.ki_notruf)) {
        Text(stringResource(R.string.ki_notruf_text), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(if (b.notrufBestaetigt) R.string.ki_notruf_ja else R.string.ki_notruf_nein),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag("ki_notruf_stand"),
        )
        OutlinedButton(
            onClick = { notruf(!b.notrufBestaetigt) },
            enabled = !laeuft,
            modifier = knopf("ki_notruf_knopf"),
        ) {
            Text(
                stringResource(
                    if (b.notrufBestaetigt) R.string.ki_notruf_zuruecknehmen else R.string.ki_notruf_bestaetigen,
                ),
            )
        }
    }
}

@Composable
private fun StartAbschnitt(
    z: KioskZustand,
    b: Kioskbild,
    waehlen: (KioskStrenge) -> Unit,
    starten: () -> Unit,
    alsVorgabe: () -> Unit,
) {
    ListenAbschnitt(titel = stringResource(R.string.ki_strenge)) {
        // M7-Gesamttest Befund 2: bei 200 % brach „Schnell“ mitten im Wort – die Chips umbrechen als Ganzes in die
        // nächste Zeile, der Name selbst nie.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            KioskStrenge.entries.forEach { s ->
                FilterChip(
                    selected = z.strenge == s,
                    onClick = { waehlen(s) },
                    label = { Text(strengeName(s), maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("ki_strenge_${s.name}"),
                )
            }
        }
        Text(stringResource(strengeText(z.strenge)), style = MaterialTheme.typography.bodyMedium)
        UrteilErklaerung(b.vorschau[z.strenge], b.vorschau.containsKey(z.strenge))
        Button(onClick = starten, enabled = !z.laeuft && b.deviceOwner, modifier = knopf("ki_starten")) {
            Text(stringResource(R.string.ki_starten, strengeName(z.strenge)))
        }
        Text(
            stringResource(R.string.ki_vorgabe, strengeName(b.vorgabe)),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (z.strenge != b.vorgabe) {
            OutlinedButton(onClick = alsVorgabe, enabled = !z.laeuft, modifier = knopf("ki_vorgabe")) {
                Text(stringResource(R.string.ki_vorgabe_knopf))
            }
        }
    }
}

/** L2-Urteil in Worten (nur Erklärung; der Pfad urteilt beim Start mit frischen Fakten). */
@Composable
private fun UrteilErklaerung(u: Urteil?, gelesen: Boolean) {
    val text = when {
        !gelesen -> return
        u == null -> stringResource(R.string.ki_urteil_unlesbar)
        u is Urteil.Erlaubt -> pluralStringResource(R.plurals.ki_urteil_erlaubt, u.ausstiege, u.ausstiege)
        u is Urteil.Bestaetigung -> stringResource(R.string.ki_urteil_rueckfrage) + " " + codes(u)
        else -> stringResource(R.string.ki_urteil_verweigert) + " " + codes(u)
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ki_urteil"))
}

@Composable
private fun codes(u: Urteil): String = u.codes.map { stringResource(Urteiltexte.zu(it).titel) }.joinToString(" ")

@Composable
fun strengeName(s: KioskStrenge): String = stringResource(
    when (s) {
        KioskStrenge.STRENG -> R.string.ki_streng
        KioskStrenge.STANDARD -> R.string.ki_standard
        KioskStrenge.SCHNELL -> R.string.ki_schnell
    },
)

@StringRes
private fun strengeText(s: KioskStrenge): Int = when (s) {
    KioskStrenge.STRENG -> R.string.ki_streng_text
    KioskStrenge.STANDARD -> R.string.ki_standard_text
    KioskStrenge.SCHNELL -> R.string.ki_schnell_text
}

private fun knopf(tag: String) = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag(tag)
