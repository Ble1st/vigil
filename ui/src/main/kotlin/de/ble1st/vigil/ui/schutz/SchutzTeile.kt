package de.ble1st.vigil.ui.schutz

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.ui.R

/** Bedienungen der Stufen-Seite (für Tests und Bilder ohne ViewModel). */
class Schutzaktionen(
    val stufe: (Stufe) -> Unit = {},
    val unterwegs: (Boolean) -> Unit = {},
    val adbSperre: (Boolean) -> Unit = {},
    val anwenden: () -> Unit = {},
    val einzeln: (KatalogId, Boolean) -> Unit = { _, _ -> },
    val adbSetzen: () -> Unit = {},
    val katalog: () -> Unit = {},
    val apps: () -> Unit = {},
    val eingabe: () -> Unit = {},
)

/** Klartextname einer ID; ohne Eintrag die Kennung selbst. */
@Composable
fun richtlinienName(id: KatalogId): String = Richtlinientexte.zu(id)?.let { stringResource(it.name) } ?: id.wert

/** Soll und Ist einer ID als Wörter (Status nie über Farbe allein, Plan §3.2). */
data class Standzeile(val sollAn: Boolean, val ist: Boolean?, val unterstuetzt: Boolean, val offen: Boolean) {
    val weichtAb: Boolean get() = unterstuetzt && ist != null && ist != sollAn

    companion object {
        fun aus(lage: Schutzlage, id: KatalogId) = Standzeile(
            sollAn = id in lage.soll,
            ist = lage.ist[id],
            unterstuetzt = id in lage.unterstuetzt,
            offen = id in lage.offen,
        )
    }
}

@Composable
fun standText(s: Standzeile): String {
    val soll = stringResource(if (s.sollAn) R.string.katalog_soll_an else R.string.katalog_soll_aus)
    val ist = stringResource(
        when {
            !s.unterstuetzt -> R.string.katalog_ist_nicht_unterstuetzt
            s.ist == null -> R.string.katalog_ist_unlesbar
            s.ist -> R.string.katalog_ist_an
            else -> R.string.katalog_ist_aus
        },
    )
    val zusatz = listOfNotNull(
        stringResource(R.string.katalog_weicht_ab).takeIf { s.weichtAb },
        stringResource(R.string.katalog_offen).takeIf { s.offen && !s.weichtAb },
    )
    return (listOf(soll, ist) + zusatz).joinToString(" · ")
}

/**
 * Ist-Punkt als **Form** (Plan §3.2: Wald-Akzent nie als Statusaussage): voll = Gerät an, Ring = aus, Quadrat =
 * nicht lesbar oder nicht unterstützt. Farbe ist die Textfarbe, die Bedeutung trägt der Text daneben.
 */
@Composable
fun IstPunkt(s: Standzeile, modifier: Modifier = Modifier) {
    val farbe = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.size(PUNKT)) {
        val strich = Stroke(width = size.minDimension / STRICH_TEIL)
        val r = size.minDimension / 2 - strich.width
        when {
            !s.unterstuetzt || s.ist == null -> drawRect(
                farbe,
                topLeft = Offset(strich.width, strich.width),
                size = Size(size.width - 2 * strich.width, size.height - 2 * strich.width),
                style = strich,
            )
            s.ist -> drawCircle(farbe, radius = r + strich.width / 2)
            else -> drawCircle(farbe, radius = r, style = strich)
        }
    }
}

/** Zeile „Titel – Wert“ in Karten. */
@Composable
fun Wertzeile(titel: String, wert: String, code: Boolean = false) {
    // M7-Gesamttest Befund 2: Silbentrennung mit Trennstrich statt Umbruch mitten im Wort („Fingerabdr/uck“); bei
    // großer Schrift (ab 150 %) steht die Beschriftung über dem Wert – die schmale Spalte entfällt.
    val titelStil = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph)
    val wertStil = if (code) VigilTypo.code else MaterialTheme.typography.bodyLarge
    if (LocalDensity.current.fontScale >= GROSSE_SCHRIFT) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
            Text(titel, style = titelStil)
            Text(wert, style = wertStil)
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VigilAbstand.m)) {
            Text(titel, style = titelStil, modifier = Modifier.weight(WERT_GEWICHT_TITEL))
            Text(wert, style = wertStil, modifier = Modifier.weight(WERT_GEWICHT_WERT))
        }
    }
}

/** Liste von IDs mit Klartextnamen (Vorschau). */
@Composable
fun IdListe(titel: String, ids: Set<KatalogId>) {
    if (ids.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
        Text(titel, style = MaterialTheme.typography.titleSmall)
        ids.forEach { id ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin / 2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s),
            ) {
                Text("–", style = MaterialTheme.typography.bodyMedium)
                Text(richtlinienName(id), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val PUNKT = 14.dp
private const val STRICH_TEIL = 7f
private const val WERT_GEWICHT_TITEL = 1f

/** Ab dieser Schriftgröße (System „Schriftgröße“) stehen Beschriftung und Wert untereinander. */
private const val GROSSE_SCHRIFT = 1.5f
private const val WERT_GEWICHT_WERT = 1.4f
