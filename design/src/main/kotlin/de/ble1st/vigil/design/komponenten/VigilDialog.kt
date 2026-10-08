package de.ble1st.vigil.design.komponenten

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import de.ble1st.vigil.design.R
import de.ble1st.vigil.design.VigilFormen

/**
 * Grundkomponente 8 – Dialog (Plan §3.3, Vorbild `WardenDialog`): Titel `headlineSmall`, Text, Aktionen
 * mit Verb zuerst. Eine **Gefahr-Aktion ist nie gefüllt und nie vorausgewählt** (Umriss in Gefahrfarbe).
 * Immer im eigenen Dialogfenster mit `FLAG_SECURE` (`SecureFlagPolicy.SecureOn`, E-50).
 */
@Composable
fun VigilDialog(
    titel: String,
    text: String,
    bestaetigen: String,
    onBestaetigen: () -> Unit,
    onAbbrechen: () -> Unit,
    modifier: Modifier = Modifier,
    gefahr: Boolean = false,
    abbrechen: String = stringResource(R.string.vigil_abbrechen),
) {
    AlertDialog(
        onDismissRequest = onAbbrechen,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        modifier = modifier,
        shape = VigilFormen.sehrGross,
        title = { Text(titel, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            if (gefahr) {
                OutlinedButton(
                    onClick = onBestaetigen,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(bestaetigen) }
            } else {
                Button(onClick = onBestaetigen) { Text(bestaetigen) }
            }
        },
        dismissButton = { TextButton(onClick = onAbbrechen) { Text(abbrechen) } },
    )
}
