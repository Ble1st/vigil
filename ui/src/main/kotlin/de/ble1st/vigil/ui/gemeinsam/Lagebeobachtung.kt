package de.ble1st.vigil.ui.gemeinsam

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop

/**
 * **Beobachtungsmuster** (M6-D2 Befund 2, E-97): ein Änderungszähler der Lage – jede geschriebene Protokollzeile zählt
 * hoch. Seiten im Vordergrund lesen danach entprellt neu (Startseite, Wächter, Export, Meldungen, Protokoll).
 */
interface Lagebeobachtung {
    /** Zähler der Lage-Änderungen; Standard: ändert sich nie (Tests, Vorschau). */
    val lageStand: StateFlow<Long> get() = KEIN_STAND
}

private val KEIN_STAND = MutableStateFlow(0L)

/** Ruhezeit, bevor eine Seite nach einer Änderung neu liest. */
const val BEOBACHTEN_MS: Long = 500

/** Jede Änderung von [stand] (nach dem Startwert) entprellt an [laden] geben – im Scope des Aufrufers. */
@OptIn(FlowPreview::class)
suspend fun beobachten(stand: StateFlow<Long>, laden: suspend () -> Unit) {
    stand.drop(1).debounce(BEOBACHTEN_MS).collect { laden() }
}

/** E-97: solange die Seite sichtbar (RESUMED) ist, nach jeder Lage-Änderung [laden] aufrufen. */
@Composable
fun NeuLesenImVordergrund(stand: StateFlow<Long>, laden: () -> Unit) {
    val aktuell = rememberUpdatedState(laden)
    val lebenszyklus = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(stand, lebenszyklus) {
        lebenszyklus.repeatOnLifecycle(Lifecycle.State.RESUMED) { beobachten(stand) { aktuell.value() } }
    }
}
