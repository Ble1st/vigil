package de.ble1st.vigil.testing

import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.checkAll
import kotlinx.coroutines.runBlocking

/**
 * Eigenschaftstests mit kotest-property in einfachen JUnit-5-Tests (Plan §6.1). kotest ist suspend-basiert;
 * dieser Helfer kapselt `runBlocking`, damit `:kern`-Tests keine Coroutines importieren (Konsist-Regel).
 * Fester Startwert: jeder Lauf prüft dieselben Fälle (reproduzierbar in CI, Shrinking bleibt aktiv).
 */
object Eigenschaft {
    const val DURCHLAEUFE: Int = 2_000
    private const val STARTWERT: Long = 20_261_007L

    private fun konfig(durchlaeufe: Int) = PropTestConfig(seed = STARTWERT, iterations = durchlaeufe)

    fun <A> fuerAlle(a: Arb<A>, durchlaeufe: Int = DURCHLAEUFE, pruefe: (A) -> Unit) {
        runBlocking { checkAll(konfig(durchlaeufe), a) { pruefe(it) } }
    }

    fun <A, B> fuerAlle(a: Arb<A>, b: Arb<B>, durchlaeufe: Int = DURCHLAEUFE, pruefe: (A, B) -> Unit) {
        runBlocking { checkAll(konfig(durchlaeufe), a, b) { x, y -> pruefe(x, y) } }
    }

    fun <A, B, C> fuerAlle(
        a: Arb<A>,
        b: Arb<B>,
        c: Arb<C>,
        durchlaeufe: Int = DURCHLAEUFE,
        pruefe: (A, B, C) -> Unit,
    ) {
        runBlocking { checkAll(konfig(durchlaeufe), a, b, c) { x, y, z -> pruefe(x, y, z) } }
    }
}
