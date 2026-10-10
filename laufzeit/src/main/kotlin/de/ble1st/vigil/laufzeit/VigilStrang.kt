package de.ble1st.vigil.laufzeit

import android.util.Log
import de.ble1st.vigil.kern.ports.Strang
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext

/**
 * **Der eine Strang** (Plan §2.8, Warden `sentinel/RegelAusfuehrer.kt`): ein `CoroutineScope` im Anwendungs-Scope
 * mit `Dispatchers.Default.limitedParallelism(1)` und `SupervisorJob`. Alle Pipeline-, Wächter-, Automatik- und
 * Änderungsaufträge laufen hier **seriell in Einreihungsreihenfolge** (FIFO: der begrenzte Dispatcher arbeitet seine
 * Warteschlange der Reihe nach ab, und jede Aufgabe ist synchron – `:kern` hat keine Unterbrechungspunkte), nie auf
 * dem Hauptfaden. Eine Ausnahme in einer Aufgabe beendet den Strang nicht (sie wird geloggt, die nächste läuft).
 *
 * Ersetzt `EinStrang` (M2: ein Executor-Faden); der Port [Strang] aus `:kern` bleibt.
 */
class VigilStrang(basis: CoroutineDispatcher = Dispatchers.Default) : Strang, CoroutineScope {
    private val dispatcher: CoroutineDispatcher = basis.limitedParallelism(1)
    private val fehler = CoroutineExceptionHandler { _, e ->
        Log.e(TAG, "Aufgabe gescheitert: ${e.javaClass.simpleName}", e)
    }

    override val coroutineContext: CoroutineContext = SupervisorJob() + dispatcher + fehler

    /** Reiht [aufgabe] ein (jeder Faden); kehrt sofort zurück. */
    override fun einreihen(aufgabe: () -> Unit) {
        launch { runCatching(aufgabe).onFailure { Log.e(TAG, "Aufgabe gescheitert: ${it.javaClass.simpleName}", it) } }
    }

    /** Führt [aufgabe] auf dem Strang aus und liefert ihr Ergebnis (aus einer Coroutine; reiht sich hinten ein). */
    suspend fun <T> ausfuehren(aufgabe: () -> T): T = withContext(dispatcher) { aufgabe() }

    /**
     * Für Worker (als `CoroutineWorker`, V-16) – nie den Hauptfaden: wartet höchstens [fristMs] auf das Ergebnis
     * von [aufgabe] auf dem Strang; `null` bei Ablauf der Frist (die Aufgabe läuft dann trotzdem zu Ende) oder
     * Ausnahme. **suspend** (V-16): ersetzt die frühere `runBlocking`-Brücke, die Worker-Fäden blockierte; der
     * `goAsync`-Weg (#37, `VigilAdminService`) wartet stattdessen mit einer `CountDownLatch`.
     */
    suspend fun <T> warten(fristMs: Long, aufgabe: () -> T): T? {
        val auftrag = async { runCatching(aufgabe).getOrNull() }
        return withTimeoutOrNull(fristMs) { auftrag.await() }
    }

    private companion object {
        const val TAG = "VigilStrang"
    }
}
