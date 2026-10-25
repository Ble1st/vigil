package de.ble1st.vigil.kern.ereignis

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Melder-Klartexte: jede Art der Wächter K-B #1–#20 hat Titel, Text und „was tun“; Rohkennungen nur im Detail. */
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
        Ereignisart.SOLL_ABWEICHUNG, Ereignisart.PROTOKOLL_BRUCH, Ereignisart.KENNUNG_GEAENDERT,
        Ereignisart.KONTO_GEAENDERT, Ereignisart.DATENTRAEGER_EIN, Ereignisart.DATENTRAEGER_AUS,
        Ereignisart.UHR_VERSTELLT, Ereignisart.INSTALLER_AUFFAELLIG, Ereignisart.BLUETOOTH_KOPPLUNG,
        Ereignisart.TRACKER_NEU, Ereignisart.EINGRIFFSWERKZEUG, Ereignisart.EINGRIFF_INDIZ,
        Ereignisart.KAMERA_BEI_SPERRE, Ereignisart.MIKROFON_BEI_SPERRE, Ereignisart.BILDSCHIRM_UEBERTRAGUNG,
        Ereignisart.WLAN_UNSICHER, Ereignisart.WLAN_ZWILLING, Ereignisart.NETZ_NEUE_ZIELE, Ereignisart.NETZ_BEI_SPERRE,
        Ereignisart.NETZ_DNS_UMGEHUNG,
    )

    /** M5-D3-Befund 4: jede der 33 Arten hat einen echten Klartext – nie leer, nie aus dem Enum-Namen gebaut. */
    @Test
    fun `jede Art hat einen Klartext, keiner leer, keiner aus dem Enum-Namen`() {
        Ereignisart.entries.forEach { art ->
            val t = Meldetexte.fuer(ereignis(art))
            assertTrue(t.titel.isNotBlank() && t.text.isNotBlank()) { "$art leer" }
            val ausEnum = t.titel.contains(art.name) || t.titel.startsWith("Vigil meldet")
            assertFalse(ausEnum) { "$art: ${t.titel}" }
        }
    }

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

    @Test
    fun `Konto hinzu und weg, Uhr mit Sprung im Detail`() {
        val n = mapOf(RICHTUNG to "hinzu", NAME to "com.google (m…@gmail.com)")
        val hinzu = Ereignis(Ereignisart.KONTO_GEAENDERT, 1, 1, "Test", n)
        assertEquals("Konto hinzugefügt", Meldetexte.fuer(hinzu).titel)
        val weg = hinzu.copy(nutzlast = mapOf(RICHTUNG to "weg", NAME to "com.google (g…@gmail.com)"))
        assertEquals("Konto entfernt", Meldetexte.fuer(weg).titel)
        val u = mapOf(SPRUNG_MS to "-7200000", TEXT to "Uhr um −2 h verstellt")
        val uhr = Ereignis(Ereignisart.UHR_VERSTELLT, 1, 1, "Test", u)
        val t = Meldetexte.fuer(uhr)
        assertEquals("Uhr um −2 h verstellt.", t.text)
        assertEquals("Sprung -7200000 ms", t.detail)
    }
}
