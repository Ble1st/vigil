package de.ble1st.vigil.ui.frist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.kern.frist.Frist
import de.ble1st.vigil.kern.frist.Fristanzeige
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.schutz.richtlinienName

/** Bedienungen der Liste (für Tests und Bilder ohne ViewModel). */
class Fristaktionen(
    val jetzt: (Long) -> Unit = {},
    val abbrechen: (Long) -> Unit = {},
    val verlaengern: (Long, Frist) -> Unit = { _, _ -> },
)

/**
 * Die Liste „Befristete Lockerungen“ mit ViewModel; nur Merker, die [nurIds] berühren (`null` = alle). Zeigt nichts,
 * solange kein Merker offen ist.
 */
@Composable
fun FristListe(vm: FristViewModel, nurIds: Set<KatalogId>? = null) {
    val z by vm.stand.collectAsStateWithLifecycle()
    FristListeInhalt(z, Fristaktionen(vm::jetzt, vm::abbrechen, vm::verlaengern), nurIds)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/** Der Inhalt der Liste ohne ViewModel. */
@Composable
fun FristListeInhalt(z: FristZustand, a: Fristaktionen, nurIds: Set<KatalogId>? = null) {
    val offene = z.offene.orEmpty().filter { nurIds == null || it.ids.any { id -> id in nurIds } }
    if (offene.isEmpty()) return
    Text(
        stringResource(R.string.frist_offen_titel),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.testTag("frist_liste"),
    )
    if (z.fehler) Text(stringResource(R.string.frist_ausfall), style = MaterialTheme.typography.bodyMedium)
    offene.forEach { f -> Fristkarte(f, z.laeuft, a) }
}

@Composable
private fun Fristkarte(f: Fristanzeige, laeuft: Boolean, a: Fristaktionen) {
    VigilKarte(modifier = Modifier.testTag("frist_${f.nr}")) {
        Text(
            f.ids.sortedBy { it.wert }.map { richtlinienName(it) }.joinToString(", "),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(restText(f), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(
            onClick = { a.jetzt(f.nr) },
            enabled = !laeuft,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("frist_jetzt_${f.nr}"),
        ) { Text(stringResource(R.string.frist_jetzt)) }
        OutlinedButton(
            onClick = { a.abbrechen(f.nr) },
            enabled = !laeuft,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                .testTag("frist_abbrechen_${f.nr}"),
        ) { Text(stringResource(R.string.frist_abbrechen)) }
        Text(stringResource(R.string.frist_verlaengern), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            Frist.entries.forEach { fr ->
                AssistChip(
                    onClick = { a.verlaengern(f.nr, fr) },
                    enabled = !laeuft,
                    label = { Text(stringResource(Fristwahl.text(fr))) },
                    modifier = Modifier.testTag("frist_verlaengern_${f.nr}_${fr.name}"),
                )
            }
        }
    }
}

@Composable
private fun restText(f: Fristanzeige): String = when {
    f.versuche > 0 && f.restMs == 0L -> stringResource(R.string.frist_wiederholung)
    f.restMs == 0L -> stringResource(R.string.frist_faellig)
    else -> stringResource(R.string.frist_rest, Fristrest.text(f.restMs))
}

/** „noch n min“ aus der Restzeit (aufgerundet, mindestens 1 min; ab 60 min „h min“). */
object Fristrest {
    private const val MINUTE_MS = 60_000L
    private const val STUNDE_MIN = 60L

    fun text(restMs: Long): String {
        val min = ((restMs + MINUTE_MS - 1) / MINUTE_MS).coerceAtLeast(1L)
        return if (min < STUNDE_MIN) "$min min" else "${min / STUNDE_MIN} h ${min % STUNDE_MIN} min"
    }
}
