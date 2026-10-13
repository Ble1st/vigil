package de.ble1st.vigil.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** BF-10: Endnutzer-Texte nennen keine Meilensteine („ab M4“, „from M6“). */
class MeilensteinTextTest {
    private val meilenstein = Regex("""\b(ab|from|seit|since)\s+M\d\b""")
    private val kommentar = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)

    @Test
    fun `Zeichenketten enthalten keine Meilenstein-Reste`() {
        val res = File("src/main/res")
        val dateien = res.listFiles { f -> f.isDirectory && f.name.startsWith("values") }
            .orEmpty().flatMap { it.listFiles { f -> f.extension == "xml" }.orEmpty().toList() }
        assertTrue("keine Ressourcen gefunden (${res.absolutePath})", dateien.isNotEmpty())
        val treffer = dateien.flatMap { f ->
            meilenstein.findAll(f.readText().replace(kommentar, "")).map { "${f.name}: ${it.value}" }.toList()
        }
        assertTrue("Meilenstein-Reste in Texten: $treffer", treffer.isEmpty())
    }
}
