package de.ble1st.vigil.ui.protokoll

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.auswertung.Entsperrart
import de.ble1st.vigil.kern.auswertung.Entsperrchronik
import de.ble1st.vigil.kern.auswertung.Entsperrmethode
import de.ble1st.vigil.kern.auswertung.Entsperrtag
import de.ble1st.vigil.kern.auswertung.Entsperrung
import de.ble1st.vigil.ui.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/**
 * Lage der Seite „Entsperr-Chronik“: [imSoll] = `security_logging` im Soll (`null` = nicht lesbar), [eintraege] =
 * die Chronik (`null` = nicht lesbar).
 */
data class Entsperrlage(val imSoll: Boolean?, val eintraege: List<Entsperrung>?)

/** Was die Seite braucht; `:app` implementiert es (`Entsperrdienst`). Die Vorgabe antwortet „nicht lesbar“. */
interface EntsperrchronikAbhaengigkeiten {
    suspend fun entsperrlage(): Entsperrlage? = null
}

data class EntsperrchronikZustand(val lage: Entsperrlage? = null, val gelesen: Boolean = false)

class EntsperrchronikViewModel(private val abh: EntsperrchronikAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(EntsperrchronikZustand())
    val stand: StateFlow<EntsperrchronikZustand> = zustand.asStateFlow()

    fun laden() {
        viewModelScope.launch {
            val l = abh.entsperrlage()
            zustand.update { it.copy(lage = l, gelesen = true) }
        }
    }
}

@Composable
fun EntsperrchronikSeite(
    vm: EntsperrchronikViewModel,
    zurueck: () -> Unit,
    tag: (Long) -> Unit,
    richtlinie: () -> Unit,
) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    EntsperrchronikInhalt(z, zurueck, tag, richtlinie)
}

@Composable
fun EntsperrTagSeite(vm: EntsperrchronikViewModel, tag: Long, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    EntsperrTagInhalt(z, tag, zurueck)
}

/** Versatz der Ortszeit zu UTC im jeweiligen Augenblick (für `:kern`, das kein `java.time` kennt). */
private fun versatz(zone: ZoneId): (Long) -> Long =
    { ms -> zone.rules.getOffset(Instant.ofEpochMilli(ms)).totalSeconds * MS_JE_S }

private const val MS_JE_S = 1000L

/**
 * Seite „Entsperr-Chronik“: Tagesübersicht (Datum, Entsperrungen, Fehlversuche, erste/letzte Entsperrung, davon
 * nachts 23–6 Uhr hervorgehoben). Ohne `security_logging` im Soll der Hinweis „vor dem Einschalten keine Daten“.
 */
@Composable
fun EntsperrchronikInhalt(
    z: EntsperrchronikZustand,
    zurueck: (() -> Unit)?,
    tag: (Long) -> Unit,
    richtlinie: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    VigilSeite(titel = stringResource(R.string.seite_entsperrchronik), zurueck = zurueck) {
        Text(stringResource(R.string.ec_text), style = MaterialTheme.typography.bodyLarge)
        val lage = z.lage
        val eintraege = lage?.eintraege
        when {
            !z.gelesen -> Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            lage == null || eintraege == null ->
                Text(stringResource(R.string.prot_nicht_lesbar), style = MaterialTheme.typography.bodyLarge)
            else -> {
                if (lage.imSoll != true) {
                    StatusBanner(
                        stufe = StatusStufe.HINWEIS,
                        titel = stringResource(R.string.ec_aus),
                        text = stringResource(R.string.ec_aus_text),
                        modifier = Modifier.testTag("ec_aus"),
                    )
                    OutlinedButton(
                        onClick = richtlinie,
                        modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                            .testTag("ec_richtlinie"),
                    ) { Text(stringResource(R.string.sp_zur_richtlinie)) }
                }
                Tagesliste(Entsperrchronik.tage(eintraege, versatz(zone)), tag, zone)
            }
        }
        Text(
            pluralStringResource(
                R.plurals.ec_hinweis,
                Entsperrchronik.AUFBEWAHRUNG_TAGE,
                Entsperrchronik.AUFBEWAHRUNG_TAGE,
            ),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("ec_hinweis"),
        )
    }
}

@Composable
private fun Tagesliste(tage: List<Entsperrtag>, oeffnen: (Long) -> Unit, zone: ZoneId) {
    ListenAbschnitt(titel = stringResource(R.string.ec_tage, tage.size), modifier = Modifier.testTag("ec_tage")) {
        if (tage.isEmpty()) Text(stringResource(R.string.ec_keine), style = MaterialTheme.typography.bodyLarge)
        tage.forEachIndexed { i, t ->
            if (i > 0) Trennlinie()
            Tageszeile(t, zone) { oeffnen(t.tag) }
        }
    }
}

@Composable
private fun Tageszeile(t: Entsperrtag, zone: ZoneId, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.zeileZweizeilig)
            .semantics(mergeDescendants = true) {}
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = VigilAbstand.m)
            .testTag("ec_tag_${t.tag}"),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        Text(datum(t.tag), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            if (t.nachts > 0) {
                StatusBadge(
                    stufe = StatusStufe.WARNUNG,
                    text = pluralStringResource(R.plurals.ec_nachts, t.nachts, t.nachts),
                )
            }
            if (t.fehlversuche > 0) {
                StatusBadge(
                    stufe = StatusStufe.HINWEIS,
                    text = pluralStringResource(R.plurals.ec_fehlversuche, t.fehlversuche, t.fehlversuche),
                )
            }
        }
        val erste = t.ersteMs
        val letzte = t.letzteMs
        val spanne = if (erste != null && letzte != null) {
            stringResource(R.string.ec_spanne, uhrzeit(erste, zone), uhrzeit(letzte, zone))
        } else {
            null
        }
        Text(
            listOfNotNull(
                pluralStringResource(R.plurals.ec_entsperrungen, t.entsperrungen, t.entsperrungen),
                spanne,
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Detail eines Tages: jeder Eintrag mit Uhrzeit, Art, Methode; nachts und Fehlversuche hervorgehoben. */
@Composable
fun EntsperrTagInhalt(
    z: EntsperrchronikZustand,
    tag: Long,
    zurueck: (() -> Unit)?,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    VigilSeite(titel = datum(tag), zurueck = zurueck) {
        val eintraege = z.lage?.eintraege
        when {
            !z.gelesen -> Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            eintraege == null ->
                Text(stringResource(R.string.prot_nicht_lesbar), style = MaterialTheme.typography.bodyLarge)
            else -> {
                val v = versatz(zone)
                val liste = Entsperrchronik.tage(eintraege, v).firstOrNull { it.tag == tag }?.eintraege.orEmpty()
                ListenAbschnitt(titel = pluralStringResource(R.plurals.ec_eintraege, liste.size, liste.size)) {
                    if (liste.isEmpty()) {
                        Text(stringResource(R.string.ec_tag_leer), style = MaterialTheme.typography.bodyLarge)
                    }
                    liste.asReversed().forEachIndexed { i, e ->
                        if (i > 0) Trennlinie()
                        Eintragszeile(e, Entsperrchronik.nachts(e.wandMs, v), zone)
                    }
                }
            }
        }
    }
}

@Composable
private fun Eintragszeile(e: Entsperrung, nachts: Boolean, zone: ZoneId) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.zeileEinzeilig)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = VigilAbstand.s)
            .testTag("ec_eintrag_${e.wandMs}_${e.art.name}"),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            if (nachts && e.art == Entsperrart.ENTSPERRT) {
                StatusBadge(stufe = StatusStufe.WARNUNG, text = stringResource(R.string.ec_nachts_kurz))
            }
            if (e.art == Entsperrart.VERSUCH_FEHLGESCHLAGEN) {
                StatusBadge(stufe = StatusStufe.HINWEIS, text = stringResource(R.string.ec_fehlversuch))
            }
        }
        Text(
            "${sekunde(e.wandMs, zone)} · ${stringResource(art(e.art))}",
            style = MaterialTheme.typography.titleSmall,
        )
        if (e.art != Entsperrart.GESPERRT) {
            Text(stringResource(methode(e.methode)), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@StringRes
private fun art(a: Entsperrart): Int = when (a) {
    Entsperrart.ENTSPERRT -> R.string.ec_art_entsperrt
    Entsperrart.VERSUCH_OK -> R.string.ec_art_versuch_ok
    Entsperrart.VERSUCH_FEHLGESCHLAGEN -> R.string.ec_art_versuch_fehl
    Entsperrart.GESPERRT -> R.string.ec_art_gesperrt
}

@StringRes
private fun methode(m: Entsperrmethode): Int = when (m) {
    Entsperrmethode.PIN -> R.string.ec_methode_pin
    Entsperrmethode.BIOMETRIE -> R.string.ec_methode_biometrie
    Entsperrmethode.UNBEKANNT -> R.string.ec_methode_unbekannt
}

/** „Do., 15.10.2026“ in der Sprache der Oberfläche (Wochentag kurz). */
@Composable
private fun datum(tag: Long): String {
    val d = LocalDate.ofEpochDay(tag)
    val sprache = LocalConfiguration.current.locales[0]
    return "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, sprache)}, ${DATUM.format(d)}"
}

private val DATUM: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private val UHR: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val UHR_S: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

private fun uhrzeit(ms: Long, zone: ZoneId): String = UHR.format(Instant.ofEpochMilli(ms).atZone(zone))

private fun sekunde(ms: Long, zone: ZoneId): String = UHR_S.format(Instant.ofEpochMilli(ms).atZone(zone))
