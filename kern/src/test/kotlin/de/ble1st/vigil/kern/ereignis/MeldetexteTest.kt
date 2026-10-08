package de.ble1st.vigil.kern.ereignis

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Melder-Klartexte: jede Art der Wächter K-B #1–#11 hat Titel, Text und „was tun“; Rohkennungen nur im Detail. */
class MeldetexteTest {
    private val paket = "com.evil.spy"

    private fun ereignis(art: Ereignisart): Ereignis {
        val n = art.pflicht.associateWith { if (it == PAKET) paket else "WERT" } + (NAME to "Spion-App")
        return Ereignis(art, 1, 1, "Test", n)
    }

    private val kb = listOf(
        Ereignisart.BEDIENUNGSHILFE_NEU, Ereignisart.ZUGRIFF_NEU, Ereignisart.GERAETEADMIN_NEU,
        Ereignisart.AUTOFILL_NEU, Ereignisart.OVERLAY_NEU, Ereignisart.APP_AUFFAELLIG, Ereignisart.ADB_AN,
        Ereignisart.NUTZER_CA_NEU, Ereignisart.SICHERHEITSPROTOKOLL, Ereignisart.STANDARD_APP_GEAENDERT,
        Ereignisart.SOLL_ABWEICHUNG, Ereignisart.PROTOKOLL_BRUCH,
    )

    @Test
    fun `eigene Texte ohne Rohkennung, Paket nur im Detail`() {
        kb.forEach { art ->
            val t = Meldetexte.fuer(ereignis(art))
            assertFalse(t.titel.startsWith("Vigil meldet")) { "$art ohne eigenen Titel" }
            assertTrue(t.text.isNotBlank() && t.wasTun.isNotBlank()) { "$art" }
            assertFalse(t.titel.contains(paket) || t.text.contains(paket) || t.wasTun.contains(paket)) { "$art" }
            if (PAKET in art.pflicht) assertTrue(t.detail.orEmpty().contains(paket)) { "$art: Paket im Detail" }
            assertTrue(t.lang.contains("Was tun: "))
        }
    }

    @Test
    fun `App-Label steht im Text`() {
        assertEquals(
            "„Spion-App“ kann jetzt den Bildschirm lesen und das Gerät bedienen.",
            Meldetexte.fuer(ereignis(Ereignisart.BEDIENUNGSHILFE_NEU)).text,
        )
    }
}
