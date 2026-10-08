package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.protokoll.JsonlProtokollDatei
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * M2-Offenpunkt „nicht die ganze Datei je Eintrag“: `letzte()` liest nur das Dateiende, `anzahl()` zählt nur nach
 * fremden Änderungen neu – beide gleich der vollen Lesung über `zeilen()`.
 */
class ProtokollLesenTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun gleich(d: JsonlProtokollDatei) {
        assertEquals(d.zeilen().lastOrNull { it.isNotEmpty() }, d.letzte())
        assertEquals(d.zeilen().size, d.anzahl())
    }

    @Test
    fun `letzte und anzahl wie zeilen - leer, Blockgrenzen, Ersetzen, fremdes Ende`() {
        val d = JsonlProtokollDatei(tmp.root)
        gleich(d)
        listOf("a", "b".repeat(5_000), "c", "d".repeat(9_000)).forEach {
            d.anhaengen(it).getOrThrow()
            gleich(d)
        }
        d.ersetzen(listOf("x", "y".repeat(4_096))).getOrThrow()
        gleich(d)
        d.anhaengen("z").getOrThrow()
        gleich(d)

        // Fremd: unvollständiges Ende ohne Zeilenende (Stromausfall) – anzahl zählt neu, letzte sieht es.
        File(tmp.root, JsonlProtokollDatei.DATEI).appendText("{halb")
        gleich(d)
        assertEquals("{halb", d.letzte())
    }
}
