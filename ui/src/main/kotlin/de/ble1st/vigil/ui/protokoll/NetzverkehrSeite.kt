package de.ble1st.vigil.ui.protokoll

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.AkzentBadge
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.auswertung.Appverkehr
import de.ble1st.vigil.kern.auswertung.Domainspur
import de.ble1st.vigil.kern.auswertung.Netzauswertung
import de.ble1st.vigil.kern.auswertung.Netzverkehr
import de.ble1st.vigil.kern.auswertung.Netzverkehrstand
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Netzauswertungstexte
import de.ble1st.vigil.ui.gemeinsam.Zeitformat
import de.ble1st.vigil.ui.gemeinsam.erkennungsliste
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Lage der Seite „Netzverkehr“ (Auswerter über das Netzprotokoll #58).
 *
 * @property imSoll `network_logging` steht im Soll (`null` = Soll nicht lesbar) – ohne liefert Android nichts.
 * @property aufzeichnen Schalter „Domains aufzeichnen“ wirksam; [ausdruecklich] = vom Nutzer gesetzt (sonst Standard).
 * @property stand der Auswerter-Stand; `null` = nicht lesbar.
 * @property namen Paket → App-Name (unbekannt ⇒ fehlt, die Seite zeigt dann den Paketnamen).
 * @property gemeinsam B-5: Schlüssel mit gemeinsamer UID (`com.google.uid.shared:10144`) → alle Pakete dieser UID
 *   (sortiert; aufgelöst in `:waechter/Paketlage.uidPakete`). Die Seite zeigt den Namen des ersten Pakets und
 *   „(+n weitere)“, das Detail alle Pakete.
 */
data class Netzverkehrlage(
    val imSoll: Boolean?,
    val aufzeichnen: Boolean,
    val ausdruecklich: Boolean,
    val stand: Netzverkehrstand?,
    val namen: Map<String, String> = emptyMap(),
    val gemeinsam: Map<String, List<String>> = emptyMap(),
)

/**
 * Was die Seiten „Netzverkehr“ und „Netzverkehr einer App“ brauchen; `:app` implementiert es
 * (`Netzverkehrdienst`). Grundlinie und Schalter nur mit **frischer PIN im selben Vorgang** – beides ändert, was
 * Vigil über dich speichert bzw. was es als „neu“ markiert. Die Vorgaben antworten „nicht lesbar“.
 */
interface NetzverkehrAbhaengigkeiten : NachweisAbhaengigkeiten {
    /** `null` = gar nicht lesbar. */
    suspend fun netzverkehr(): Netzverkehrlage? = null

    /** Grundlinie jetzt festlegen (friert die bekannten Domains je App ein). */
    suspend fun netzGrundlinieMitPin(pin: CharArray): Pinantwort = Pinantwort.NichtPruefbar

    /** Schalter „Domains aufzeichnen“ setzen. */
    suspend fun netzAufzeichnenMitPin(pin: CharArray, an: Boolean): Pinantwort = Pinantwort.NichtPruefbar
}

/** Zustand beider Seiten; [nurNeue] = Filter „nur neue“ im Detail. */
data class NetzverkehrZustand(
    val lage: Netzverkehrlage? = null,
    val gelesen: Boolean = false,
    val nurNeue: Boolean = false,
)

/** Je Seite (Liste, Detail) ein eigenes ViewModel; liest beim Anzeigen und nach jedem bestandenen Nachweis neu. */
class NetzverkehrViewModel(private val abh: NetzverkehrAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(NetzverkehrZustand())
    val stand: StateFlow<NetzverkehrZustand> = zustand.asStateFlow()

    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    val fluss = Nachweisfluss(abh, viewModelScope) { fertig() }

    fun laden() {
        viewModelScope.launch {
            val l = abh.netzverkehr()
            zustand.update { it.copy(lage = l, gelesen = true) }
        }
    }

    fun nurNeue(an: Boolean) = zustand.update { it.copy(nurNeue = an) }

    fun grundlinie() = fluss.mitPin { pin -> abh.netzGrundlinieMitPin(pin) }

    fun aufzeichnen(an: Boolean) = fluss.mitPin { pin -> abh.netzAufzeichnenMitPin(pin, an) }

    private fun fertig() {
        if (fluss.zuletztBestanden) laden()
    }
}

/** Bedienungen der Liste (Tests und Bilder ohne ViewModel). */
class Netzverkehraktionen(
    val app: (String) -> Unit = {},
    val grundlinie: () -> Unit = {},
    val aufzeichnen: (Boolean) -> Unit = {},
    val richtlinie: () -> Unit = {},
)

@Composable
fun NetzverkehrSeite(vm: NetzverkehrViewModel, zurueck: () -> Unit, app: (String) -> Unit, richtlinie: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    NetzverkehrInhalt(z, zurueck, Netzverkehraktionen(app, vm::grundlinie, vm::aufzeichnen, richtlinie))
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

@Composable
fun NetzverkehrAppSeite(vm: NetzverkehrViewModel, paket: String, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    NetzverkehrAppInhalt(z, paket, zurueck, vm::nurNeue)
}

/**
 * Seite „Netzverkehr“: Zustand (Netzprotokoll im Soll? Aufzeichnung an?), Grundlinie mit Lernphase, App-Liste
 * (Name, Domains, davon neu, Verbindungen ohne Namen), Grenzen der Aussage. [zone] nur für reproduzierbare Bilder.
 */
@Composable
fun NetzverkehrInhalt(
    z: NetzverkehrZustand,
    zurueck: (() -> Unit)?,
    a: Netzverkehraktionen,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    VigilSeite(titel = stringResource(R.string.seite_netzverkehr), zurueck = zurueck) {
        Text(stringResource(R.string.nv_text), style = MaterialTheme.typography.bodyLarge)
        val lage = z.lage
        val stand = lage?.stand
        when {
            !z.gelesen -> Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            lage == null || stand == null ->
                Text(stringResource(R.string.prot_nicht_lesbar), style = MaterialTheme.typography.bodyLarge)
            else -> {
                Zustandsabschnitt(lage, a)
                Grundlinienabschnitt(stand, a, zone)
                Appliste(stand, lage, a.app)
            }
        }
        Grenzen()
    }
}

@Composable
private fun Zustandsabschnitt(l: Netzverkehrlage, a: Netzverkehraktionen) {
    if (l.imSoll != true) {
        StatusBanner(
            stufe = StatusStufe.HINWEIS,
            titel = stringResource(R.string.nv_aus),
            text = stringResource(R.string.nv_aus_text),
            modifier = Modifier.testTag("nv_aus"),
        )
        OutlinedButton(
            onClick = a.richtlinie,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("nv_richtlinie"),
        ) { Text(stringResource(R.string.nv_zur_richtlinie)) }
    } else if (!l.aufzeichnen) {
        StatusBanner(
            stufe = StatusStufe.HINWEIS,
            titel = stringResource(R.string.nv_aufzeichnung_aus),
            text = stringResource(R.string.nv_aufzeichnung_aus_text),
            modifier = Modifier.testTag("nv_aufzeichnung_aus"),
        )
    }
    SchalterZeile(
        titel = stringResource(R.string.nv_schalter),
        an = l.aufzeichnen,
        onAenderung = a.aufzeichnen,
        beschreibung = stringResource(
            if (l.ausdruecklich) R.string.nv_schalter_gesetzt else R.string.nv_schalter_standard,
        ),
        modifier = Modifier.testTag("nv_schalter"),
    )
}

@Composable
private fun Grundlinienabschnitt(s: Netzverkehrstand, a: Netzverkehraktionen, zone: ZoneId) {
    ListenAbschnitt(titel = stringResource(R.string.nv_grundlinie), modifier = Modifier.testTag("nv_grundlinie")) {
        val g = s.grundlinieMs
        val ab = s.automatischAbMs
        val text = when {
            g != null && s.grundlinieVonHand ->
                stringResource(R.string.nv_grundlinie_hand, Zeitformat.datumZeit(g, zone))
            g != null -> stringResource(R.string.nv_grundlinie_auto, Zeitformat.datumZeit(g, zone))
            ab != null -> stringResource(R.string.nv_lernphase, Zeitformat.datumZeit(ab, zone))
            else -> pluralStringResource(R.plurals.nv_lernphase_offen, LERNTAGE, LERNTAGE)
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
        if (g != null) {
            val (neu, apps) = Netzverkehr.neuGesamt(s)
            Text(
                stringResource(
                    R.string.nv_neu_gesamt,
                    pluralStringResource(R.plurals.nv_domains, neu, neu),
                    pluralStringResource(R.plurals.nv_app_anzahl, apps, apps),
                ),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("nv_neu_gesamt"),
            )
            s.letzterLaufMs?.let { t ->
                Text(
                    pluralStringResource(
                        R.plurals.nv_neu_letzter,
                        s.neuLetzterLauf,
                        s.neuLetzterLauf,
                        Zeitformat.datumZeit(t, zone),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Text(
            pluralStringResource(R.plurals.nv_grundlinie_erklaerung, LERNTAGE, LERNTAGE),
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(
            onClick = a.grundlinie,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("nv_grundlinie_setzen"),
        ) { Text(stringResource(R.string.nv_grundlinie_setzen)) }
    }
}

@Composable
private fun Appliste(s: Netzverkehrstand, lage: Netzverkehrlage, app: (String) -> Unit) {
    val zeilen = Netzverkehr.uebersicht(s)
    ListenAbschnitt(
        titel = stringResource(R.string.nv_apps, zeilen.size),
        modifier = Modifier.testTag("nv_apps"),
    ) {
        if (zeilen.isEmpty()) {
            Text(stringResource(R.string.nv_keine), style = MaterialTheme.typography.bodyLarge)
        }
        zeilen.forEachIndexed { i, z ->
            if (i > 0) Trennlinie()
            // F-Netzprotokoll-Auswertung (1.1.0): offene Befunde der App als Markierung (nie eine Domain).
            val markierung = z.befunde.takeIf { it.isNotEmpty() }
                ?.let { stringResource(R.string.nv_befunde, erkennungsliste(it)) }
            val teile = listOfNotNull(
                pluralStringResource(R.plurals.nv_domains, z.domains, z.domains),
                pluralStringResource(R.plurals.nv_davon_neu, z.neu, z.neu).takeIf { s.grundlinieMs != null },
                pluralStringResource(R.plurals.nv_ohne_name, z.ohneName.toInt(), z.ohneName).takeIf { z.ohneName > 0 },
                markierung,
            )
            NavigationsZeile(
                titel = appName(z.paket, lage),
                untertitel = teile.joinToString(" · "),
                onClick = { app(z.paket) },
                modifier = Modifier.testTag("nv_app_${z.paket}"),
            )
        }
    }
}

@Composable
private fun appName(paket: String, lage: Netzverkehrlage?): String {
    if (paket == Netzverkehr.OHNE_PAKET) return stringResource(R.string.nv_ohne_paket)
    val pakete = lage?.gemeinsam?.get(paket).orEmpty()
    val name = lage?.namen?.get(paket) ?: pakete.firstOrNull() ?: paket
    // B-5: gemeinsame UID – erster Name und die Zahl der übrigen Pakete dieser UID.
    return if (pakete.size > 1) stringResource(R.string.nv_uid_weitere, name, pakete.size - 1) else name
}

/** Was die Liste nicht zeigt (geprüft gegen die Android-Doku des Netzprotokolls, siehe Changelog-Teil). */
@Composable
private fun Grenzen() {
    ListenAbschnitt(titel = stringResource(R.string.nv_grenzen), modifier = Modifier.testTag("nv_grenzen")) {
        listOf(
            R.string.nv_grenze_quelle,
            R.string.nv_grenze_cache,
            R.string.nv_grenze_doh,
            R.string.nv_grenze_private_dns,
            R.string.nv_grenze_fenster,
            R.string.nv_grenze_geraet,
        ).forEach { t ->
            Text(
                stringResource(t),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = VigilAbstand.s),
            )
        }
    }
}

/** Detail „Netzverkehr einer App“: Domains zuletzt gesehen zuerst, Markierung „neu“, Filter „nur neue“. */
@Composable
fun NetzverkehrAppInhalt(
    z: NetzverkehrZustand,
    paket: String,
    zurueck: (() -> Unit)?,
    nurNeue: (Boolean) -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val lage = z.lage
    val stand = lage?.stand
    val name = appName(paket, lage)
    VigilSeite(titel = name, zurueck = zurueck) {
        Text(paket, style = MaterialTheme.typography.bodyMedium)
        lage?.gemeinsam?.get(paket)?.let { pakete ->
            Text(
                stringResource(R.string.nv_uid_pakete, pakete.joinToString()),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("nv_uid_pakete"),
            )
        }
        when {
            !z.gelesen -> Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            stand == null ->
                Text(stringResource(R.string.prot_nicht_lesbar), style = MaterialTheme.typography.bodyLarge)
            else -> Domainliste(stand, paket, z.nurNeue, nurNeue, zone)
        }
    }
}

@Composable
private fun Domainliste(s: Netzverkehrstand, paket: String, nurNeue: Boolean, filter: (Boolean) -> Unit, zone: ZoneId) {
    if (s.grundlinieMs != null) {
        FilterChip(
            selected = nurNeue,
            onClick = { filter(!nurNeue) },
            label = { Text(stringResource(R.string.nv_nur_neue)) },
            modifier = Modifier.testTag("nv_nur_neue"),
        )
    } else {
        Text(stringResource(R.string.nv_ohne_grundlinie), style = MaterialTheme.typography.bodyMedium)
    }
    val ohne = s.apps[paket]?.ohneNameGesamt ?: 0L
    if (ohne > 0) {
        Text(
            pluralStringResource(R.plurals.nv_ohne_name_detail, ohne.toInt(), ohne),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag("nv_ohne_name"),
        )
    }
    s.apps[paket]?.let { a -> Auswertung(s, a, zone) }
    val domains = Netzverkehr.domains(s, paket, nurNeue && s.grundlinieMs != null)
    ListenAbschnitt(titel = pluralStringResource(R.plurals.nv_domains, domains.size, domains.size)) {
        if (domains.isEmpty()) {
            Text(
                stringResource(if (nurNeue) R.string.nv_keine_neuen else R.string.nv_keine_domains),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        domains.forEachIndexed { i, (d, spur) ->
            if (i > 0) Trennlinie()
            Domainzeile(d, spur, s.neu(spur), zone)
        }
    }
}

/**
 * F-Netzprotokoll-Auswertung (1.1.0): Etiketten der DNS-Umgehung (Art, Dienst, zuletzt, Anzahl, ob gemeldet bzw. aus
 * der Grundlinie), Verkehr bei Sperre (Vergleichswert, letzte Phase) und vertraute Erkennungen der App.
 */
@Composable
private fun Auswertung(s: Netzverkehrstand, a: Appverkehr, zone: ZoneId) {
    if (a.umgehung.isNotEmpty()) {
        val tag = Modifier.testTag("nv_umgehung")
        ListenAbschnitt(titel = stringResource(R.string.nv_umgehung_titel), modifier = tag) {
            a.umgehung.entries.sortedByDescending { it.value.zuletztMs }.forEach { (u, spur) ->
                Text(
                    stringResource(
                        R.string.nv_umgehung_zeile,
                        stringResource(Netzauswertungstexte.befund(u.art)),
                        stringResource(Netzauswertungstexte.dienst(u.dienst)),
                        Zeitformat.datumZeit(spur.zuletztMs, zone),
                        spur.anzahl,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val stand = when {
                    Netzauswertung.bekannt(s, u, spur) -> R.string.nv_umgehung_grundlinie
                    spur.gemeldet -> R.string.nv_umgehung_gemeldet
                    else -> R.string.nv_umgehung_offen
                }
                Text(stringResource(stand), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (a.sperre.hoechstens > 0 || a.sperre.phaseAnzahl > 0) {
        ListenAbschnitt(titel = stringResource(R.string.nv_sperre_titel), modifier = Modifier.testTag("nv_sperre")) {
            Text(
                stringResource(R.string.nv_sperre_zeile, a.sperre.hoechstens, a.sperre.phaseAnzahl),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    if (a.vertraut.isNotEmpty()) {
        Text(
            stringResource(R.string.nv_vertraut, erkennungsliste(a.vertraut)),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("nv_vertraut"),
        )
    }
}

@Composable
private fun Domainzeile(domain: String, s: Domainspur, neu: Boolean, zone: ZoneId) {
    val neuText = stringResource(R.string.nv_neu)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.zeileZweizeilig)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = VigilAbstand.s)
            .testTag("nv_domain_$domain"),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        if (neu) AkzentBadge(text = neuText)
        // F-Netzprotokoll-Auswertung (1.1.0): zum ersten Mal bei gesperrtem Gerät gesehen.
        if (s.erstmalsGesperrt == true) AkzentBadge(text = stringResource(R.string.nv_erstmals_gesperrt))
        Text(domain, style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(
                R.string.nv_domain_zeile,
                Zeitformat.datumZeit(s.zuletztMs, zone),
                Zeitformat.datumZeit(s.erstmalsMs, zone),
                s.anzahl,
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Dauer der Lernphase in Tagen (Mengenwahl und Wert der Plural-Texte). */
private const val LERNTAGE: Int = Netzverkehr.LERNPHASE_TAGE
