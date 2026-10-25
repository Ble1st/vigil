package de.ble1st.vigil.ui.waechter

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.protokoll.Lesemarke
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Kerntexte
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.NeuLesenImVordergrund
import de.ble1st.vigil.ui.gemeinsam.meldungText
import de.ble1st.vigil.ui.gemeinsam.meldungWasTun
import de.ble1st.vigil.ui.gemeinsam.oder
import de.ble1st.vigil.ui.gemeinsam.quelleText
import de.ble1st.vigil.ui.nachweis.sichereDialogEigenschaften
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Filter der Meldungen nach Stufe (nur Gefahr und Warnung – Hinweise werden nie gemeldet, E-59). */
enum class Meldungsfilter(@param:StringRes val titel: Int, val stufe: Meldestufe?) {
    ALLE(R.string.prot_alle, null),
    GEFAHR(R.string.prot_gefahr, Meldestufe.GEFAHR),
    WARNUNG(R.string.prot_warnung, Meldestufe.WARNUNG),
}

/**
 * Zustand der Meldungen-Seite: einmal je Ansicht gelesene Meldungen, lokal als gelesen markierte Zeilen ([marken],
 * Laufnummer und Zeit – Beobachtung Feature-Test 3, 1.1.3; nie eine Änderung am Protokoll), Filter, Detail.
 */
data class MeldungenZustand(
    val meldungen: List<Meldung>? = null,
    val gelesen: Boolean = false,
    val marken: Set<Lesemarke> = emptySet(),
    val filter: Meldungsfilter = Meldungsfilter.ALLE,
    val detail: Meldung? = null,
) {
    val sichtbar: List<Meldung>
        get() = meldungen.orEmpty().filter { filter.stufe == null || it.ereignis.stufe == filter.stufe }

    val ungelesen: Int get() = meldungen.orEmpty().count { it.marke !in marken }

    /** Ist [m] als gelesen markiert? */
    fun gelesen(m: Meldung): Boolean = m.marke in marken
}

/** Meldungen (Plan §3.4): Ereignisse ab WARNUNG aus dem Protokoll, neueste zuerst; „gelesen“ nur lokal. */
class MeldungenViewModel(private val abh: WaechterAbhaengigkeiten) : ViewModel() {
    /** E-97: Änderungszähler der Lage (Protokollzeilen). */
    val lageStand: kotlinx.coroutines.flow.StateFlow<Long> get() = abh.lageStand

    private val zustand = MutableStateFlow(MeldungenZustand())
    val stand: StateFlow<MeldungenZustand> = zustand.asStateFlow()

    /**
     * Meldungen und Marken lesen. **Beobachtung Feature-Test 3 (1.1.3):** die gelesenen Marken werden mit denen dieser
     * Ansicht **vereinigt** – ein „Alle gelesen“ während des Lesens (die Seite liest nach jeder Protokollzeile neu)
     * ging sonst bis zum nächsten Lesen verloren; „gelesen“ wird nur hinzugefügt, nie zurückgenommen.
     */
    fun laden() {
        viewModelScope.launch {
            val m = abh.protokollZeilen()?.let(Waechterlogik::meldungen)
            val g = abh.gelesen()
            zustand.update { it.copy(meldungen = m, marken = it.marken + g, gelesen = true) }
        }
    }

    fun filter(f: Meldungsfilter) = zustand.update { it.copy(filter = f) }

    /**
     * Detail öffnen markiert die Meldung als gelesen (lokal); B-6 (1.1.1): ihre Mitteilung verschwindet dann aus der
     * Leiste.
     */
    fun detail(m: Meldung?) {
        zustand.update { it.copy(detail = m) }
        if (m != null && !zustand.value.gelesen(m)) {
            merken(zustand.value.marken + m.marke)
            viewModelScope.launch { abh.mitteilungenEntfernen(setOf(m.ereignis.schluessel)) }
        }
    }

    /** „Alle gelesen“; B-6 (1.1.1): entfernt auch alle Meldungs-Mitteilungen samt Sammelmitteilungen. */
    fun alleGelesen() {
        merken(zustand.value.marken + zustand.value.meldungen.orEmpty().map { it.marke })
        viewModelScope.launch { abh.mitteilungenEntfernen(null) }
    }

    private fun merken(marken: Set<Lesemarke>) {
        zustand.update { it.copy(marken = marken) }
        viewModelScope.launch { abh.gelesenSetzen(marken) }
    }
}

/** Bedienungen der Meldungen-Seite (Tests und Bilder ohne ViewModel). */
class Meldungsaktionen(
    val filter: (Meldungsfilter) -> Unit = {},
    val detail: (Meldung?) -> Unit = {},
    val alleGelesen: () -> Unit = {},
)

@Composable
fun MeldungenSeite(vm: MeldungenViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    // E-97: solange die Seite sichtbar ist, nach jeder Lage-Änderung neu lesen (wie die Startseite).
    NeuLesenImVordergrund(vm.lageStand, vm::laden)
    val z by vm.stand.collectAsStateWithLifecycle()
    MeldungenInhalt(z, zurueck, Meldungsaktionen(vm::filter, vm::detail, vm::alleGelesen))
}

@Composable
fun MeldungenInhalt(z: MeldungenZustand, zurueck: (() -> Unit)?, a: Meldungsaktionen) {
    VigilSeite(titel = stringResource(R.string.seite_meldungen), zurueck = zurueck) {
        val alle = z.meldungen
        when {
            !z.gelesen -> Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            alle == null -> Text(stringResource(R.string.prot_nicht_lesbar), style = MaterialTheme.typography.bodyLarge)
            else -> Liste(z, a)
        }
    }
    z.detail?.let { MeldungDetail(it) { a.detail(null) } }
}

@Composable
private fun Liste(z: MeldungenZustand, a: Meldungsaktionen) {
    Text(
        pluralStringResource(R.plurals.m_anzahl, z.meldungen.orEmpty().size, z.meldungen.orEmpty().size, z.ungelesen),
        style = MaterialTheme.typography.bodyMedium,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
        Meldungsfilter.entries.forEach { f ->
            FilterChip(
                selected = z.filter == f,
                onClick = { a.filter(f) },
                label = { Text(stringResource(f.titel)) },
                modifier = Modifier.testTag("mfilter_${f.name}"),
            )
        }
    }
    if (z.ungelesen > 0) {
        OutlinedButton(
            onClick = a.alleGelesen,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
        ) { Text(stringResource(R.string.m_alle_gelesen)) }
    }
    val sichtbar = z.sichtbar
    if (sichtbar.isEmpty()) {
        Text(stringResource(R.string.m_keine), style = MaterialTheme.typography.bodyLarge)
        return
    }
    ListenAbschnitt {
        sichtbar.forEachIndexed { i, m ->
            if (i > 0) Trennlinie()
            Zeile(m, !z.gelesen(m)) { a.detail(m) }
        }
    }
}

@Composable
private fun Zeile(m: Meldung, neu: Boolean, onClick: () -> Unit) {
    val t = Meldetexte.fuer(m.ereignis)
    val titel = Kerntexte.meldetitel(m.ereignis).oder(t.titel)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.zeileZweizeilig)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = VigilAbstand.s)
            .testTag("meldung_${m.n}"),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        StatusBadge(stufe = m.ereignis.stufe.alsStatus())
        Text(
            if (neu) stringResource(R.string.m_neu, titel) else titel,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            "#${m.n} · ${zeit(m.wandMs)} · ${quelleText(m.ereignis.quelle)}",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Detail: Was ist passiert, Was tun, Detaildaten (Nutzlast mit Rohkennungen). */
@Composable
private fun MeldungDetail(m: Meldung, onSchliessen: () -> Unit) {
    val t = Meldetexte.fuer(m.ereignis)
    val titel = Kerntexte.meldetitel(m.ereignis).oder(t.titel)
    AlertDialog(
        onDismissRequest = onSchliessen,
        properties = sichereDialogEigenschaften(),
        shape = VigilFormen.sehrGross,
        title = { Text(titel, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(VigilAbstand.s),
            ) {
                StatusBadge(stufe = m.ereignis.stufe.alsStatus())
                Text(stringResource(R.string.m_passiert), style = MaterialTheme.typography.titleSmall)
                // B-7: „Was ist passiert“ und „Was tun“ in der Sprache der Oberfläche (deutsch: der Kern-Text).
                Text(meldungText(m.ereignis), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.m_was_tun), style = MaterialTheme.typography.titleSmall)
                Text(meldungWasTun(m.ereignis), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.m_daten), style = MaterialTheme.typography.titleSmall)
                // Detaildaten: Beschriftungen übersetzt, die Art mit Anzeigenamen (C-4: nie der Enum-Name), bekannte
                // Nutzlast-Felder beschriftet (Detailfelder), unbekannte als Rohkennung, Werte übersetzt.
                val kern = Kernuebersetzung.uebersetzer()
                val kopf = listOf(
                    stringResource(R.string.m_daten_art, stringResource(Reaktionstexte.art(m.ereignis.art))),
                    stringResource(R.string.m_daten_quelle, quelleText(m.ereignis.quelle)),
                    stringResource(R.string.m_daten_zeit, zeit(m.wandMs)),
                )
                // E-1: Einzelheiten ohne wiederholtes Paket, Altform der App-Prüfung als Klartext (Meldetexte);
                // H-1: auch die Werte übersetzt (Detailfelder.zeilen).
                val felder = Detailfelder.zeilen(m.ereignis, LocalResources.current, kern)
                Text((kopf + felder).joinToString("\n"), style = VigilTypo.code)
            }
        },
        confirmButton = { Button(onClick = onSchliessen) { Text(stringResource(R.string.verstanden)) } },
    )
}
