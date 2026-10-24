@file:Suppress("MatchingDeclarationName") // Zählung und Band gehören zusammen

package de.ble1st.vigil.ui.gemeinsam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.ui.R

/**
 * **B-4 (Emulatortest 23.10.2026):** die Schritte eines ausgeführten Auftrags nach ihrem Ergebnis gezählt. Bisher
 * zählte das Ergebnis-Band `schritte.size` als „angewendet“ – auch gescheiterte (`FEHLER`), nicht unterstützte und
 * wegen eines Teilabbruchs nicht mehr versuchte Schritte („Angewendet: 1 · nicht bestätigt: 0“ trotz
 * `SCHRITT FEHLER private_dns_enforced`).
 *
 * @property angewendet gesetzt und bestätigt (`GESETZT`) oder schon am Gerät (`NUR_SOLL`).
 * @property nichtBestaetigt gesetzt, Rücklesen zeigt etwas anderes oder nichts (`ABWEICHUNG`, `UNLESBAR`).
 * @property gescheitert Android hat das Setzen abgelehnt (`FEHLER`).
 * @property nichtUnterstuetzt keine Maßnahme auf diesem Gerät (`NICHT_UNTERSTUETZT`; nur der Soll ändert sich).
 * @property nichtAusgefuehrt nach einem Fehler nicht mehr versucht (`NICHT_AUSGEFUEHRT`, Teilabbruch).
 * @property abgebrochen der Vorgang wurde nach einem Fehler abgebrochen ([Ergebnis.Ausgefuehrt.teilabbruch]).
 */
data class Schrittzaehlung(
    val angewendet: Int,
    val nichtBestaetigt: Int,
    val gescheitert: Int,
    val nichtUnterstuetzt: Int,
    val nichtAusgefuehrt: Int,
    val abgebrochen: Boolean,
) {
    /** Mindestens ein Schritt wirkt nicht, weil Android ablehnte (gescheitert oder deshalb nicht ausgeführt). */
    val abgelehnt: Boolean get() = gescheitert > 0 || nichtAusgefuehrt > 0

    /** Nichts gescheitert, aber mindestens ein Schritt ohne Maßnahme auf diesem Gerät. */
    val nurNichtUnterstuetzt: Boolean get() = !abgelehnt && nichtBestaetigt == 0 && nichtUnterstuetzt > 0

    companion object {
        fun aus(e: Ergebnis.Ausgefuehrt): Schrittzaehlung {
            fun zahl(vararg r: Schrittergebnis) = e.schritte.count { it.ergebnis in r }
            return Schrittzaehlung(
                angewendet = zahl(Schrittergebnis.GESETZT, Schrittergebnis.NUR_SOLL),
                nichtBestaetigt = zahl(Schrittergebnis.ABWEICHUNG, Schrittergebnis.UNLESBAR),
                gescheitert = zahl(Schrittergebnis.FEHLER),
                nichtUnterstuetzt = zahl(Schrittergebnis.NICHT_UNTERSTUETZT),
                nichtAusgefuehrt = zahl(Schrittergebnis.NICHT_AUSGEFUEHRT),
                abgebrochen = e.teilabbruch,
            )
        }
    }
}

/**
 * Das Ergebnis-Band der Seiten Schutz, Richtlinie und Maßnahmenwerte: „Angewendet: n · nicht bestätigt: m“, dazu –
 * nur wenn vorhanden – gescheiterte, nicht unterstützte und nicht ausgeführte Schritte, und bei einem Teilabbruch ein
 * Satz, dass die übrigen Schritte nicht liefen. Ein Fehler steht in der Fehlerfarbe, nie nur über die Farbe.
 */
@Composable
fun Ergebnisband(e: Ergebnis.Ausgefuehrt, modifier: Modifier = Modifier) {
    val z = Schrittzaehlung.aus(e)
    val teile = buildList {
        add(stringResource(R.string.schutz_ergebnis, z.angewendet, z.nichtBestaetigt))
        if (z.gescheitert > 0) add(stringResource(R.string.schutz_ergebnis_gescheitert, z.gescheitert))
        if (z.nichtUnterstuetzt > 0) {
            add(stringResource(R.string.schutz_ergebnis_nicht_unterstuetzt, z.nichtUnterstuetzt))
        }
        if (z.nichtAusgefuehrt > 0) add(stringResource(R.string.schutz_ergebnis_nicht_ausgefuehrt, z.nichtAusgefuehrt))
    }
    // Ohne Fehler die Farbe der Umgebung (wie bisher), mit Fehler die Fehlerfarbe.
    val farbe = if (z.abgelehnt) MaterialTheme.colorScheme.error else Color.Unspecified
    Column(modifier.testTag("ergebnisband"), verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
        Text(teile.joinToString(" · "), style = MaterialTheme.typography.bodyLarge, color = farbe)
        if (z.abgebrochen) {
            Text(
                stringResource(R.string.schutz_ergebnis_abbruch),
                style = MaterialTheme.typography.bodyMedium,
                color = farbe,
            )
        }
    }
}
