package de.ble1st.vigil.kern.bericht

import de.ble1st.vigil.kern.protokoll.Exportformat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** `lagebericht.json` des signierten Exports ([Lagebericht], [Lagewaechter]): Form, Rundlauf, keine Kennungen. */
class LageberichtTest {
    private fun bericht(waechter: List<Lagewaechter> = emptyList()) = Lagebericht(
        erstelltWandMs = 1_800_000_000_000L,
        erstelltLaufMs = 123_456L,
        boot = 42L,
        version = "0.9.3",
        versionCode = 903L,
        commit = "abc1234",
        android = 15,
        deviceOwner = true,
        stufe = "ALLTAG",
        zusatz = listOf("NETZ"),
        sollIds = listOf("credentials", "debugging"),
        offen = listOf("credentials"),
        waechter = waechter,
        kette = "ok",
        protokollZeilen = 17,
        kioskAktiv = false,
        exporte = 3,
    )

    private fun lesen(b: Lagebericht): Lagebericht =
        Exportformat.json.decodeFromString(Lagebericht.serializer(), String(b.bytes(), Charsets.UTF_8))

    @Test
    fun `Lagewaechter hat Standardwerte fuer nie gelaufen und kein Ausfall`() {
        val w = Lagewaechter("Boot-Spur")
        assertNull(w.letzterLaufWandMs)
        assertNull(w.letzterErfolgWandMs)
        assertNull(w.ausfall)
    }

    @Test
    fun `Rundlauf ueber bytes - alle Felder bleiben, auch Waechter mit Ausfall`() {
        val waechter = listOf(
            Lagewaechter("Boot-Spur", 10L, 10L, null),
            Lagewaechter("Fehlversuche", 20L, 5L, "Zähler nicht lesbar"),
            Lagewaechter("Displaysperre"),
        )
        val b = bericht(waechter)
        assertEquals(b, lesen(b))
        assertEquals("Zähler nicht lesbar", lesen(b).waechter[1].ausfall)
    }

    @Test
    fun `Standardwerte werden mitgeschrieben - Format-Version 1 und null-Felder`() {
        val text = String(bericht().copy(deviceOwner = null, protokollZeilen = null, kioskAktiv = null).bytes())
        assertTrue(text.contains("\"v\":1")) { text }
        assertTrue(text.contains("\"deviceOwner\":null")) { text }
        assertTrue(text.contains("\"protokollZeilen\":null")) { text }
        assertEquals(1, bericht().v)
    }

    @Test
    fun `bytes ist UTF-8 und deterministisch`() {
        val b = bericht(listOf(Lagewaechter("Wächter mit Umlaut", ausfall = "Größe")))
        assertTrue(b.bytes().contentEquals(b.bytes()))
        assertTrue(String(b.bytes(), Charsets.UTF_8).contains("Wächter mit Umlaut"))
    }

    @Test
    fun `keine Geraetekennungen im Schema (E-7)`() {
        val d = Lagebericht.serializer().descriptor
        val felder = (0 until d.elementsCount).map { d.getElementName(it) }
        val verboten = listOf("serial", "seriennummer", "mac", "imei", "konto", "account", "android_id", "androidid")
        felder.forEach { f ->
            assertFalse(verboten.any { f.lowercase().contains(it) }) { "Feld $f sieht nach Gerätekennung aus" }
        }
        val text = String(bericht().bytes()).lowercase()
        verboten.forEach { assertFalse(text.contains("\"$it")) { it } }
    }

    @Test
    fun `unbekannte Felder einer neueren Version stoeren das Lesen nicht`() {
        val text = String(bericht().bytes()).replaceFirst("{", "{\"neu\":\"feld\",")
        val gelesen = Exportformat.json.decodeFromString(Lagebericht.serializer(), text)
        assertEquals(bericht(), gelesen)
    }
}
