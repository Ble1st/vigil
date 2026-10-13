package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.testing.WardenVektoren
import de.ble1st.vigil.testing.WardenVektoren.GRUND_FREMD_APP
import de.ble1st.vigil.testing.WardenVektoren.GRUND_IMPORT
import de.ble1st.vigil.testing.WardenVektoren.GRUND_LOESCHEN
import de.ble1st.vigil.testing.WardenVektoren.GRUND_PASSWORT_QUALITAET
import de.ble1st.vigil.testing.WardenVektoren.GRUND_SCHEMA
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import java.io.File
import java.security.MessageDigest

/**
 * Akzeptanztest: die eingefrorenen Warden-Testvektoren gegen die Kotlin-Prüfstelle (Plan §6.1, V7).
 * Gleiches Urteil, gleiche Codes, gleiches Wort, gleiche Ausstiege, gleiche betroffene IDs.
 */
class WardenVektorenTest {
    private val ordner = File(requireNotNull(javaClass.getResource("/vektoren")) { "vektoren fehlen" }.toURI())

    private val satz = WardenVektoren.lesen(
        ordner.listFiles { f -> f.name.endsWith(".json") && f.name != RELEVANZ }!!
            .associate { it.name to it.readText() },
    )

    @TestFactory
    fun `jeder anwendbare Warden-Vektor ergibt dasselbe Urteil`(): List<DynamicTest> = satz.anwendbar.map { v ->
        DynamicTest.dynamicTest("${v.datei}: ${v.name}") {
            val schluessel = "${v.datei}/${v.name}"
            val urteil = Pruefstelle.bewerten(v.anfrage, v.fakten)
            if (schluessel in P02_ABWEICHUNG) {
                // P-02 (bewusste Abweichung von Warden): die Reaktion prüft das Trio nur beim Vervollständigen.
                assertEquals(Urteil.Erlaubt(v.erwartet.ausstiege), urteil, schluessel)
            } else if (schluessel in K01_ABWEICHUNG) {
                // K-01 (bewusste Abweichung): der Kiosk zählt nur PIN und Codes; das Urteil nennt weiter die allgemeine
                // Zahl (v.erwartet.ausstiege), die Codes kommen um L2B dazu bzw. das Urteil wird zur Verweigerung.
                val soll = K01_ABWEICHUNG.getValue(schluessel)
                assertEquals(Urteil.Verweigert(soll, sortedSetOf(), v.erwartet.ausstiege), urteil, schluessel)
            } else {
                assertEquals(v.erwartet, urteil, schluessel)
            }
        }
    }

    @Test
    fun `Zahl der Faelle und Ausschluesse stimmt`() {
        assertEquals(GESAMT, satz.gesamt)
        assertEquals(GESAMT - AUSSCHLUESSE.size, satz.anwendbar.size)
        assertEquals(AUSSCHLUESSE, satz.ausgeschlossen.associate { it.name to it.grund })
    }

    @Test
    fun `jeder Code wird von mindestens einem Vektor getroffen`() {
        val erwartet = satz.anwendbar.flatMap { it.erwartet.codes }.toSet()
        val tatsaechlich = satz.anwendbar.flatMap { Pruefstelle.bewerten(it.anfrage, it.fakten).codes }.toSet()
        assertEquals(Pruefcode.entries.toSet(), erwartet, "Abdeckung der Erwartungen")
        assertEquals(Pruefcode.entries.toSet(), tatsaechlich, "Abdeckung der Prüfstelle")
    }

    @Test
    fun `jede Anfrageart kommt vor`() {
        val arten = satz.anwendbar.map { it.anfrage::class.simpleName }.toSet()
        assertEquals(setOf("Einzeln", "Profil", "Reaktion", "KioskScharf", "KioskBoot", "PaketeSperren"), arten)
    }

    @Test
    fun `Relevanzliste entspricht Warden bis auf die begruendeten Abweichungen`() {
        val warden = WardenVektoren.relevanz(File(ordner, RELEVANZ).readText())
        val abgebildet = (warden - RELEVANZ_NICHT_IN_VIGIL.keys).map { WardenVektoren.id(it) }.toSet()
        assertTrue(warden.containsAll(RELEVANZ_NICHT_IN_VIGIL.keys))
        assertEquals(abgebildet, Relevanz.AUSSPERR_RELEVANT)
    }

    @Test
    fun `eingefrorene Kopie entspricht den Pruefsummen in der README`() {
        val readme = File(ordner, "README.md").readText()
        val dateien = ordner.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }
        assertEquals(VEKTORDATEIEN, dateien.size)
        for (d in dateien) {
            val summe = MessageDigest.getInstance("SHA-256").digest(d.readBytes())
                .joinToString("") { "%02x".format(it) }
            assertTrue(readme.contains("`$summe`  `${d.name}`")) { "Prüfsumme von ${d.name} fehlt oder weicht ab" }
        }
    }

    private companion object {
        val P02_ABWEICHUNG = setOf("l1_trio.json/l1_regel_zielmenge_ohne_export")

        /**
         * K-01: Biometrie und Displaysperre-Notweg sind kein Kiosk-Ausstieg (der Pfad verlangt PIN oder Code, E-89).
         * Warden zählte sie mit: Beschädigter PIN-Speicher mit Biometrie und Codes ⇒ jetzt zusätzlich L2B; Notweg
         * Displaysperre im Boot ⇒ jetzt gelöst statt angeheftet (VERWEIGERN, L2B).
         */
        val K01_ABWEICHUNG = mapOf(
            "l2_kiosk.json/l2_pin_speicher_beschaedigt_verweigert" to
                listOf(Pruefcode.L2A_PIN_SPEICHER, Pruefcode.L2B_ZU_WENIG_AUSSTIEGE),
            "l2_kiosk.json/l2_boot_notweg_displaysperre_zaehlt" to listOf(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE),
        )

        const val RELEVANZ = "relevanz.json"
        const val VEKTORDATEIEN = 12
        const val GESAMT = 148

        /** Warden-IDs der Relevanzliste, die Vigil nicht führt (Begründung in `Relevanz`). */
        val RELEVANZ_NICHT_IN_VIGIL = mapOf(
            "password_quality" to "Vigil: nur required_password_complexity",
            "unknown_sources" to "Warden: nur für den Notbetrieb gelistet, keine Regel nennt sie",
            "unknown_sources_global" to "gestrichen (Review #52), keine Regel nennt sie",
            "auto_time" to "Warden: nur für den Notbetrieb gelistet, Einschalten schlägt nie an",
        )

        /** Die ausgeschlossenen Fälle, ausdrücklich (Plan §6.1: Ausschlüsse nur mit Begründung). */
        val AUSSCHLUESSE: Map<String, String> = mapOf(
            "l11_import_verweigert" to GRUND_IMPORT,
            "l1_adb_import_wort" to GRUND_IMPORT,
            "l1_import_vervollstaendigt_wort" to GRUND_IMPORT,
            "l4_import_mit_fehlender_tastatur" to GRUND_IMPORT,
            "l4_import_ohne_system_ime_verweigert" to GRUND_IMPORT,
            "l5_mobilfunk_sperre_bei_wlan_schalter_import_ohne_sim_verweigert" to GRUND_IMPORT,
            "l9_import_loeschen_verweigert" to GRUND_IMPORT,
            "l7_install_import_verweigert" to GRUND_IMPORT,
            "l7_install_import_deinstallation_verweigert" to GRUND_IMPORT,
            "lockerung_import_alles_aus" to GRUND_IMPORT,
            "l6_passwortqualitaet_bestaetigen" to GRUND_PASSWORT_QUALITAET,
            "mehrere_befunde_strengstes_urteil" to GRUND_PASSWORT_QUALITAET,
            "l6_sperre_reicht_qualitaet_fragt_trotzdem" to GRUND_PASSWORT_QUALITAET,
            "l7_install_katalog_mit_l6_wort" to GRUND_PASSWORT_QUALITAET,
            "l2_fremde_app_zulaessig" to GRUND_FREMD_APP,
            "l9_regel_loeschen_verweigert" to GRUND_LOESCHEN,
            "schema_leeres_objekt" to GRUND_SCHEMA,
            "schema_falsche_version" to GRUND_SCHEMA,
            "schema_nullbares_feld_fehlt" to GRUND_SCHEMA,
            "schema_unbekanntes_faktenfeld" to GRUND_SCHEMA,
            "schema_loeschen_fehlt" to GRUND_SCHEMA,
            "schema_unbekannte_art" to GRUND_SCHEMA,
            "schema_negative_codes" to GRUND_SCHEMA,
            "schema_doppelter_schluessel" to GRUND_SCHEMA,
            "schema_kein_json" to GRUND_SCHEMA,
        )
    }
}
