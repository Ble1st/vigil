package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.daten.speicher.JsonSpeicher
import de.ble1st.vigil.daten.speicher.Migration
import de.ble1st.vigil.daten.speicher.Migrationsschritt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MigrationTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Serializable
    private data class Form(val a: Int = 0, val b: String = "")

    private fun datei() = File(tmp.root, "z.json")

    @Test
    fun `M2 - aktuelle Version 1, Migration M0 nach M2 ist leer`() {
        assertEquals(1, Migration.VIGIL.aktuell)
        val o = JsonObject(mapOf("v" to JsonPrimitive(1), "a" to JsonPrimitive(3)))
        assertEquals(o, Migration.VIGIL.hochziehen(o))
    }

    @Test
    fun `fehlende Datei ergibt null, Rundweg schreibt v`() {
        val s = JsonSpeicher(AtomareDatei(datei()), Form.serializer())
        assertNull(s.lesen())
        s.schreiben(Form(1, "x")).getOrThrow()
        assertEquals(Form(1, "x"), s.lesen())
        assertEquals("""{"a":1,"b":"x","v":1}""", datei().readText())
    }

    @Test
    fun `ohne v oder mit zu neuem v ist die Datei unlesbar`() {
        val s = JsonSpeicher(AtomareDatei(datei()), Form.serializer())
        datei().writeText("""{"a":1}""")
        assertThrows(IllegalStateException::class.java) { s.lesen() }
        datei().writeText("""{"v":2,"a":1}""")
        assertThrows(IllegalStateException::class.java) { s.lesen() }
    }

    @Test
    fun `ein spaeterer Schritt wird angewandt und additiv nachgetragen`() {
        val v2 = Migration(2, mapOf(1 to Migrationsschritt { alt -> JsonObject(alt + ("b" to JsonPrimitive("neu"))) }))
        datei().writeText("""{"v":1,"a":5}""")
        val s = JsonSpeicher(AtomareDatei(datei()), Form.serializer(), v2)
        assertEquals(Form(5, "neu"), s.lesen())
        s.schreiben(Form(6, "neu")).getOrThrow()
        assertEquals("""{"a":6,"b":"neu","v":2}""", datei().readText())
        val ohneSchritt = JsonSpeicher(AtomareDatei(datei()), Form.serializer(), Migration(3))
        assertThrows(IllegalStateException::class.java) { ohneSchritt.lesen() }
    }
}
