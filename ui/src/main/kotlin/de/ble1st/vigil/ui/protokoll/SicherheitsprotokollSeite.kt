package de.ble1st.vigil.ui.protokoll

import androidx.annotation.StringRes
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag
import de.ble1st.vigil.kern.waechter.Sicherheitstag
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Kerntexte
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Ein gesicherter Eintrag des System-Sicherheitsprotokolls mit seiner Stufe laut Tag → Stufe-Tabelle (`null` = kein
 * Alarm) und Herkunft ([vorNeustart] = aus `retrievePreRebootSecurityLogs`, #10).
 */
data class Sicherheitszeile(val eintrag: Sicherheitslogeintrag, val stufe: Meldestufe?, val vorNeustart: Boolean)

/** Lage der Seite; [imSoll] = `security_logging` im Soll (sonst Zustand „aus (nicht im Soll)“). */
data class Sicherheitsprotokolllage(
    val imSoll: Boolean,
    val zeilen: List<Sicherheitszeile>,
    val netz: Netzlage? = null,
)

/**
 * Netzprotokoll (#58, E-14, Experte): [an] laut Gerät (`null` = unlesbar), Einträge (gefaltet: [zeilen] Zeilen mit
 * zusammen [eintraege] Ereignissen), Dateigröße, die letzten Einträge (neueste zuerst), Aufbewahrung in Tagen.
 */
data class Netzlage(
    val an: Boolean?,
    val eintraege: Int,
    val zeilen: Int,
    val bytes: Long,
    val letzte: List<Netzeintrag>,
    val aufbewahrungTage: Int,
)

/** Was die Seite „Sicherheitsprotokoll“ braucht; `:app` implementiert es (`SicherheitsprotokollSpeicher`). */
interface SicherheitsprotokollAbhaengigkeiten {
    /** `null` = nicht lesbar. */
    suspend fun sicherheitsprotokoll(): Sicherheitsprotokolllage?
}

/** Filter nach Stufe; OHNE = Einträge ohne Alarm. */
enum class Sicherheitsfilter(@param:StringRes val titel: Int) {
    ALLE(R.string.prot_alle),
    GEFAHR(R.string.prot_gefahr),
    WARNUNG(R.string.prot_warnung),
    HINWEIS(R.string.prot_hinweis),
    OHNE(R.string.sp_ohne),
    ;

    fun passt(z: Sicherheitszeile): Boolean = when (this) {
        ALLE -> true
        GEFAHR -> z.stufe == Meldestufe.GEFAHR
        WARNUNG -> z.stufe == Meldestufe.WARNUNG
        HINWEIS -> z.stufe == Meldestufe.HINWEIS
        OHNE -> z.stufe == null
    }
}

data class SicherheitsprotokollZustand(
    val lage: Sicherheitsprotokolllage? = null,
    val gelesen: Boolean = false,
    val filter: Sicherheitsfilter = Sicherheitsfilter.ALLE,
    val sichtbar: Int = SEITE,
) {
    /** Neueste zuerst, gefiltert. */
    val gefiltert: List<Sicherheitszeile>
        get() = lage?.zeilen.orEmpty().sortedByDescending { it.eintrag.zeitNs }.filter(filter::passt)

    companion object {
        const val SEITE: Int = 50
    }
}

class SicherheitsprotokollViewModel(private val abh: SicherheitsprotokollAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(SicherheitsprotokollZustand())
    val stand: StateFlow<SicherheitsprotokollZustand> = zustand.asStateFlow()

    fun laden() {
        viewModelScope.launch {
            val l = abh.sicherheitsprotokoll()
            zustand.update { it.copy(lage = l, gelesen = true) }
        }
    }

    fun filter(f: Sicherheitsfilter) =
        zustand.update { it.copy(filter = f, sichtbar = SicherheitsprotokollZustand.SEITE) }

    fun mehr() = zustand.update { it.copy(sichtbar = it.sichtbar + SicherheitsprotokollZustand.SEITE) }
}

@Composable
fun SicherheitsprotokollSeite(vm: SicherheitsprotokollViewModel, zurueck: () -> Unit, richtlinie: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    SicherheitsprotokollInhalt(z, zurueck, richtlinie, vm::filter, vm::mehr)
}

/**
 * Sicherheitsprotokoll (Plan §3.4): gesicherte Einträge mit Stufe (Wort + Form), Tag, Zeit, Daten; Filter Stufe;
 * „vor Neustart“ markiert. Ohne `security_logging` im Soll der Zustand „aus (nicht im Soll)“ mit Weg zur Richtlinie.
 */
@Composable
fun SicherheitsprotokollInhalt(
    z: SicherheitsprotokollZustand,
    zurueck: (() -> Unit)?,
    richtlinie: () -> Unit,
    filter: (Sicherheitsfilter) -> Unit,
    mehr: () -> Unit,
) {
    VigilSeite(titel = stringResource(R.string.seite_sicherheitsprotokoll), zurueck = zurueck) {
        val lage = z.lage
        when {
            !z.gelesen -> Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            lage == null -> Text(stringResource(R.string.prot_nicht_lesbar), style = MaterialTheme.typography.bodyLarge)
            else -> {
                if (!lage.imSoll) {
                    StatusBanner(
                        stufe = StatusStufe.HINWEIS,
                        titel = stringResource(R.string.sp_aus),
                        text = stringResource(R.string.sp_aus_text),
                        modifier = Modifier.testTag("sp_aus"),
                    )
                    OutlinedButton(
                        onClick = richtlinie,
                        modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                            .testTag("sp_richtlinie"),
                    ) { Text(stringResource(R.string.sp_zur_richtlinie)) }
                }
                Liste(z, filter, mehr)
                lage.netz?.let { Netzabschnitt(it) }
            }
        }
    }
}

/** „Netzprotokoll (Experte)“: Zähler, letzte Einträge, Aufbewahrungshinweis – nur Anzeige, kein Auswerter. */
@Composable
private fun Netzabschnitt(n: Netzlage) {
    ListenAbschnitt(titel = stringResource(R.string.np_titel), modifier = Modifier.testTag("netzprotokoll")) {
        val an = when (n.an) {
            true -> R.string.np_an
            false -> R.string.np_aus
            null -> R.string.nicht_lesbar
        }
        Text(stringResource(an), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(
                R.string.np_zahl,
                pluralStringResource(R.plurals.np_ereignisse, n.eintraege, n.eintraege),
                pluralStringResource(R.plurals.np_zeilen, n.zeilen, n.zeilen),
                n.bytes / KIB,
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            pluralStringResource(R.plurals.np_aufbewahrung, n.aufbewahrungTage, n.aufbewahrungTage),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("np_aufbewahrung"),
        )
        n.letzte.forEach { e ->
            val ziel = e.ziel + (e.port?.let { ":$it" } ?: "")
            val mal = if (e.anzahl > 1) " (${e.anzahl}×)" else ""
            Text(
                "${zeitMs(e.t)} · ${netzart(e.art)} · ${e.paket ?: "?"} → $ziel$mal",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private const val KIB = 1024L

/** Art eines Netzprotokoll-Eintrags übersetzt (vorher roh „dns“/„connect“); Unbekanntes bleibt die Kennung. */
@Composable
private fun netzart(art: String): String = when (art) {
    Netzeintrag.DNS -> stringResource(R.string.np_art_dns)
    Netzeintrag.VERBINDUNG -> stringResource(R.string.np_art_verbindung)
    else -> art
}

private fun zeitMs(ms: Long): String = DateTimeFormatter.ofPattern("dd.MM. HH:mm")
    .format(java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()))

@Composable
private fun Liste(z: SicherheitsprotokollZustand, filter: (Sicherheitsfilter) -> Unit, mehr: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
        Sicherheitsfilter.entries.forEach { f ->
            FilterChip(
                selected = z.filter == f,
                onClick = { filter(f) },
                label = { Text(stringResource(f.titel)) },
                modifier = Modifier.testTag("spfilter_${f.name}"),
            )
        }
    }
    val g = z.gefiltert
    Text(
        stringResource(R.string.sp_anzahl, minOf(z.sichtbar, g.size), g.size, z.lage?.zeilen.orEmpty().size),
        style = MaterialTheme.typography.bodyMedium,
    )
    if (g.isEmpty()) {
        Text(stringResource(R.string.sp_keine), style = MaterialTheme.typography.bodyLarge)
        return
    }
    ListenAbschnitt {
        g.take(z.sichtbar).forEachIndexed { i, s ->
            if (i > 0) Trennlinie()
            Zeile(s)
        }
    }
    if (g.size > z.sichtbar) {
        OutlinedButton(
            onClick = mehr,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
        ) { Text(stringResource(R.string.prot_mehr, SicherheitsprotokollZustand.SEITE)) }
    }
}

@Composable
private fun Zeile(s: Sicherheitszeile) {
    var offen by remember { mutableStateOf(false) }
    val tag = Sicherheitstag.entries.firstOrNull { it.nummer == s.eintrag.tag }
    val zustand = stringResource(if (offen) R.string.zustand_ausgeklappt else R.string.zustand_eingeklappt)
    // D-2 (Nachtest 2, 24.10.2026): die Android-Kennung des Tags (`SecurityLog.TAG_…`) steht nicht mehr roh in der
    // Kurzzeile („· ADB_SHELL_CMD“), sondern beschriftet im aufgeklappten Detail – als technische Kennung für den
    // Abgleich mit Android-Dokumentation und Exporten; der Titel darüber ist schon übersetzt.
    val kennung = tag?.let { stringResource(R.string.sp_kennung, "TAG_${it.name}", it.nummer) }
    val details = listOfNotNull(kennung, s.eintrag.daten.joinToString(" | ").ifEmpty { null })
    val hatDetails = details.isNotEmpty()
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.zeileZweizeilig)
            // Nur Zeilen mit Einzelheiten klappen auf: nur dort einen Zustand ansagen.
            .semantics { if (hatDetails) stateDescription = zustand }
            .clickable(role = Role.Button) { offen = !offen }
            .padding(vertical = VigilAbstand.s)
            .testTag("sp_${s.eintrag.id}_${s.eintrag.zeitNs}"),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        val stufe = s.stufe
        if (stufe != null) {
            StatusBadge(
                stufe = when (stufe) {
                    Meldestufe.GEFAHR -> StatusStufe.GEFAHR
                    Meldestufe.WARNUNG -> StatusStufe.WARNUNG
                    Meldestufe.HINWEIS -> StatusStufe.HINWEIS
                },
            )
        }
        Text(
            // B-7: Tag-Titel in der Sprache der Oberfläche (deutsch = Sicherheitstag.titel).
            tag?.let { stringResource(Kerntexte.sicherheitstag(it)) }
                ?: stringResource(R.string.sp_tag_unbekannt, s.eintrag.tag),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            listOfNotNull(
                zeitNs(s.eintrag.zeitNs),
                stringResource(R.string.sp_vor_neustart).takeIf { s.vorNeustart },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
        )
        if (offen && hatDetails) Text(details.joinToString("\n"), style = VigilTypo.code)
    }
}

private fun zeitNs(ns: Long): String = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
    .format(Instant.ofEpochMilli(ns / NS_JE_MS).atZone(ZoneId.systemDefault()))

private const val NS_JE_MS = 1_000_000L
