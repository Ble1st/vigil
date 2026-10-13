package de.ble1st.vigil.ui.schutz

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.AbschnittsKopf
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinie
import de.ble1st.vigil.kern.modell.Zuordnung
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.suche.RichtlinienIndex
import de.ble1st.vigil.ui.suche.Richtlinienstand
import de.ble1st.vigil.ui.suche.SuchFeld
import de.ble1st.vigil.ui.suche.SuchFilterChips
import de.ble1st.vigil.ui.suche.SuchLeer
import de.ble1st.vigil.ui.suche.SuchTrefferzahl
import de.ble1st.vigil.ui.suche.Suchindex
import de.ble1st.vigil.ui.suche.Suchzustand
import de.ble1st.vigil.ui.suche.SuchzustandSaver
import de.ble1st.vigil.ui.suche.rememberSuchindex

/** Katalog mit ViewModel; [onRichtlinie] öffnet das Detail. */
@Composable
fun KatalogSeite(vm: SchutzViewModel, zurueck: () -> Unit, onRichtlinie: (KatalogId) -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    KatalogInhalt(z, zurueck, onRichtlinie)
}

/** Gruppen des Katalogs (Plan §4.1): drei Kern-Gruppen (26), Zusatz Unterwegs (7), Experte (eingeklappt). */
object Kataloggruppen {
    val KERN: List<Pair<Int, Zuordnung>> = listOf(
        R.string.katalog_kern_alltag to Zuordnung.ALLTAG,
        R.string.katalog_kern_festung to Zuordnung.FESTUNG,
        R.string.katalog_kern_einzeln to Zuordnung.EINZELSCHALTER,
    )

    fun von(z: Zuordnung): List<Richtlinie> = Katalog.alle.filter { it.zuordnung == z }

    val EXPERTE: List<Richtlinie> get() = von(Zuordnung.EXPERTE)
}

/**
 * Katalog (Plan §3.4 `Katalog`, W2 „26 sichtbar + eingeklappt“): Kern-IDs gruppiert und immer sichtbar, Zusatz
 * Unterwegs, Experte eingeklappt mit Warnband (E-10: Standard aus, ≤ 20). Je Zeile Soll/Ist als Text und
 * Form-Punkt; Tipp öffnet das Richtlinien-Detail. Am Emulator gefährliche IDs sind hier normale Richtlinien.
 */
@Composable
fun KatalogInhalt(z: SchutzZustand, zurueck: (() -> Unit)?, onRichtlinie: (KatalogId) -> Unit) {
    var experteOffen by rememberSaveable { mutableStateOf(false) }
    var suche by rememberSaveable(stateSaver = SuchzustandSaver) { mutableStateOf(Suchzustand()) }
    val index = rememberSuchindex()
    val experteZustand = stringResource(
        if (experteOffen) R.string.zustand_ausgeklappt else R.string.zustand_eingeklappt,
    )
    VigilSeite(titel = stringResource(R.string.seite_katalog), zurueck = zurueck) {
        val lage = z.lage
        if (lage == null) {
            val text = if (z.gelesen) R.string.schutz_nicht_lesbar else R.string.schutz_laedt
            Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        // Suche (features.md §3): Feld und Chips inline; ohne Anfrage und Filter bleibt die Gruppenansicht unverändert.
        SuchFeld(suche.text, { suche = suche.copy(text = it) })
        SuchFilterChips(suche, { suche = it })
        if (suche.aktiv) {
            Treffersicht(index, suche, { suche = it }, lage, onRichtlinie)
            return@VigilSeite
        }
        Kataloggruppen.KERN.forEach { (titel, zuordnung) ->
            Gruppe(stringResource(titel), Kataloggruppen.von(zuordnung), lage, onRichtlinie)
        }
        Gruppe(stringResource(R.string.katalog_zusatz), Kataloggruppen.von(Zuordnung.UNTERWEGS), lage, onRichtlinie)
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = VigilAbstand.zeileEinzeilig)
                    .testTag("experte_kopf")
                    // Aus-/Eingeklappt als Zustand ansagen, nicht nur über das Wort „zeigen“/„verbergen“.
                    .semantics { stateDescription = experteZustand }
                    .clickable(role = Role.Button) { experteOffen = !experteOffen },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AbschnittsKopf(
                    stringResource(R.string.katalog_experte, Kataloggruppen.EXPERTE.size),
                    modifier = Modifier.weight(1f),
                )
                // M7 Dl. 2 (Barrierefreiheit): nur die Zeile ist bedienbar – vorher war der Knopf eine zweite
                // Fokusstelle für dieselbe Aktion.
                Text(
                    stringResource(
                        if (experteOffen) R.string.katalog_experte_verbergen else R.string.katalog_experte_zeigen,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = VigilAbstand.m),
                )
            }
            if (experteOffen) {
                StatusBanner(
                    StatusStufe.WARNUNG,
                    stringResource(R.string.katalog_experte_band),
                    text = stringResource(R.string.katalog_experte_text),
                )
                Gruppe(null, Kataloggruppen.EXPERTE, lage, onRichtlinie)
            }
        }
    }
}

/**
 * Flache Trefferliste bei aktiver Suche: Zahl als Live-Region, Experte sichtbar mit Warnband, nicht unterstützte
 * IDs bleiben sichtbar (Hinweis steht in der Zeile). Klick öffnet wie im Katalog `Richtlinie(id)`.
 */
@Composable
private fun Treffersicht(
    index: RichtlinienIndex,
    suche: Suchzustand,
    onSuche: (Suchzustand) -> Unit,
    lage: Schutzlage,
    onRichtlinie: (KatalogId) -> Unit,
) {
    val treffer = remember(index, suche, lage) {
        index.suche(suche) { id ->
            val s = Standzeile.aus(lage, id)
            Richtlinienstand(sollAn = s.sollAn, weichtAb = s.weichtAb, unterstuetzt = s.unterstuetzt)
        }
    }
    SuchTrefferzahl(treffer.size, index.groesse)
    if (treffer.isEmpty()) {
        SuchLeer(suche, onSuche)
        return
    }
    if (treffer.any { it.zuordnung == Zuordnung.EXPERTE }) {
        StatusBanner(
            StatusStufe.WARNUNG,
            stringResource(R.string.katalog_experte_band),
            text = stringResource(R.string.katalog_experte_text),
        )
    }
    if (treffer.any { it.id !in lage.unterstuetzt }) {
        Text(
            stringResource(R.string.suche_nicht_unterstuetzt_hinweis),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    ListenAbschnitt {
        treffer.forEachIndexed { i, t ->
            val r = Katalog.finde(t.id) ?: return@forEachIndexed
            if (i > 0) Trennlinie()
            KatalogZeile(
                r,
                lage,
                onRichtlinie,
                gruppe = stringResource(Suchindex.gruppenName(r.zuordnung)),
                grund = t.grund?.let(Suchindex::grundText)?.let { stringResource(it) },
            )
        }
    }
}

@Composable
private fun Gruppe(titel: String?, liste: List<Richtlinie>, lage: Schutzlage, onRichtlinie: (KatalogId) -> Unit) {
    ListenAbschnitt(titel = titel) {
        liste.forEachIndexed { i, r ->
            if (i > 0) Trennlinie()
            KatalogZeile(r, lage, onRichtlinie)
        }
    }
}

@Composable
private fun KatalogZeile(
    r: Richtlinie,
    lage: Schutzlage,
    onRichtlinie: (KatalogId) -> Unit,
    gruppe: String? = null,
    grund: String? = null,
) {
    val s = Standzeile.aus(lage, r.id)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.zeileZweizeilig)
            .testTag("rl_${r.id.wert}")
            .clickable(role = Role.Button) { onRichtlinie(r.id) }
            .padding(vertical = VigilAbstand.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VigilAbstand.m),
    ) {
        IstPunkt(s)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
            Text(richtlinienName(r.id), style = MaterialTheme.typography.bodyLarge)
            if (gruppe != null) {
                Text(
                    listOfNotNull(gruppe, grund).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                standText(s),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (lage.hinweise) {
                Richtlinientexte.zu(r.id)?.let {
                    Text(
                        stringResource(it.erklaerung),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
