package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Pruefregel
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Beispiele.JETZT
import de.ble1st.vigil.testing.Beispiele.TAG
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Einzelfälle je Regel, ergänzend zu den Warden-Vektoren (Vigil-Besonderheiten zuerst). */
class PruefstelleTest {
    private val gut = Beispiele.fakten()

    private fun einzeln(vararg neu: String, vorher: Set<String> = emptySet()) =
        Anfrage.Einzeln(Aenderung(ids(*vorher.toTypedArray()), ids(*vorher.toTypedArray(), *neu)))

    @Test
    fun `Lockerung ist erlaubt auch ohne jeden lesbaren Fakt`() {
        val leer = gut.copy(
            codesUebrig = null, aktiveIme = null, imeAllowlist = null, launcher = null, notfallPakete = null,
        )
        val aus = Anfrage.Einzeln(Aenderung(ids("debugging", "factory_reset", "safe_boot"), emptySet()))
        assertEquals(Urteil.Erlaubt(1), Pruefstelle.bewerten(aus, leer))
    }

    @Test
    fun `L1 Trio mit Rueckwegen verlangt das Wort`() {
        val u = Pruefstelle.bewerten(einzeln("safe_boot", vorher = setOf("debugging", "factory_reset")), gut)
        assertEquals(Urteil.Bestaetigung(listOf(Pruefcode.L1_TRIO_BESTAETIGEN), BESTAETIGUNGSWORT, sortedSetOf(
            "debugging", "factory_reset", "safe_boot",
        ), 2), u)
    }

    @Test
    fun `L1 Export aus der Zukunft oder mit Ueberlauf ist nicht frisch`() {
        assertFalse(L01Trio.exportFrisch(gut.copy(letzterExportWandMs = JETZT + 1)))
        assertFalse(L01Trio.exportFrisch(gut.copy(letzterExportWandMs = Long.MIN_VALUE, jetztWandMs = Long.MAX_VALUE)))
        assertFalse(L01Trio.exportFrisch(gut.copy(letzterExportWandMs = JETZT - 7 * TAG)))
        assertTrue(L01Trio.exportFrisch(gut.copy(letzterExportWandMs = JETZT - 7 * TAG + 1)))
        assertTrue(L01Trio.exportFrisch(gut.copy(letzterExportWandMs = JETZT)))
    }

    @Test
    fun `L1 ADB allein verlangt das Wort, in der Reaktion verweigert`() {
        val u = Pruefstelle.bewerten(einzeln("usb_data_signaling"), gut)
        assertEquals(BESTAETIGUNGSWORT, (u as Urteil.Bestaetigung).wort)
        val r = Pruefstelle.bewerten(Anfrage.Reaktion(Aenderung(emptySet(), ids("debugging"))), gut)
        assertEquals(Urteil.Verweigert(listOf(Pruefcode.L1_ADB_BESTAETIGEN), sortedSetOf("debugging"), 2), r)
    }

    @Test
    fun `L2 Kiosk ohne PIN und mit fremder App wird verweigert`() {
        val k = Anfrage.KioskScharf(KioskStrenge.STRENG, emptySet(), fremdApp = SPIEL, ueberKachel = false)
        val u = Pruefstelle.bewerten(k, gut.copy(pinGesetzt = false))
        assertTrue(u is Urteil.Verweigert)
        assertEquals(
            listOf(
                Pruefcode.L2A_PIN_SPEICHER, Pruefcode.L2B_ZU_WENIG_AUSSTIEGE, Pruefcode.L2C_NOTRUF_UNBESTAETIGT,
                Pruefcode.L2D_FREMD_APP,
            ),
            u.codes,
        )
    }

    @Test
    fun `L2 Kiosk ueber die Kachel wird bei Rueckfrage verweigert`() {
        val k = Anfrage.KioskScharf(KioskStrenge.SCHNELL, emptySet(), fremdApp = null, ueberKachel = true)
        val u = Pruefstelle.bewerten(k, gut.copy(codesUebrig = 0))
        assertEquals(listOf(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE, Pruefcode.KACHEL_NUR_IN_APP), u.codes)
    }

    @Test
    fun `L3 schuetzt Vigil selbst und das Notfallpaket`() {
        val u = Pruefstelle.bewerten(Anfrage.PaketeSperren(setOf(Beispiele.VIGIL, Beispiele.NOTFALL, SPIEL)), gut)
        val kritisch = sortedSetOf(Beispiele.NOTFALL, Beispiele.VIGIL)
        assertEquals(Urteil.Verweigert(listOf(Pruefcode.L3_KRITISCHES_PAKET), kritisch, 2), u)
        assertEquals(Urteil.Erlaubt(2), Pruefstelle.bewerten(Anfrage.PaketeSperren(setOf(SPIEL)), gut))
    }

    @Test
    fun `L4 verlangt aktive und System-Tastatur in der Freigabe`() {
        val f = gut.copy(aktiveIme = "com.touchtype.swiftkey", imeAllowlist = setOf("com.touchtype.swiftkey"))
        val u = Pruefstelle.bewerten(einzeln("accessibility_ime_allowlist"), f)
        assertEquals(listOf(Pruefcode.L4_KEINE_SYSTEM_IME), u.codes)
        val leereListe = gut.copy(imeAllowlist = emptySet())
        val ohneListe = Pruefstelle.bewerten(einzeln("accessibility_ime_allowlist"), leereListe)
        assertTrue(ohneListe.hat(Pruefcode.L4_IME_FEHLT))
    }

    @Test
    fun `L5 WLAN-Schalter ohne SIM wird verweigert, nicht bestaetigt`() {
        val u = Pruefstelle.bewerten(einzeln("wifi_state"), gut.copy(simBereit = null))
        assertEquals(Urteil.Verweigert(listOf(Pruefcode.L5_KEIN_NETZWEG), sortedSetOf("wifi_state"), 2), u)
        assertEquals(Urteil.Erlaubt(2), Pruefstelle.bewerten(einzeln("wifi_state"), gut))
    }

    @Test
    fun `L6 fragt nur, wenn die Sperre nicht reicht`() {
        assertTrue(Pruefstelle.bewerten(einzeln("required_password_complexity"), gut) is Urteil.Bestaetigung)
        val reicht = gut.copy(komplexitaetNeueSperre = false)
        assertEquals(Urteil.Erlaubt(2), Pruefstelle.bewerten(einzeln("required_password_complexity"), reicht))
    }

    @Test
    fun `L7 Selbstschutz zur bestehenden Installationssperre fragt ohne Wort`() {
        val u = Pruefstelle.bewerten(einzeln("self_protection", vorher = setOf("install_apps")), gut)
        val betroffen = sortedSetOf("install_apps", "self_protection")
        assertEquals(Urteil.Bestaetigung(listOf(Pruefcode.L7_UPDATE_WEG), null, betroffen, 2), u)
        val profil = Pruefstelle.bewerten(Anfrage.Profil(Aenderung(emptySet(), ids("uninstall_apps"))), gut)
        assertEquals(listOf(Pruefcode.L7_INSTALL_SPERRE), profil.codes)
        assertTrue(profil is Urteil.Verweigert)
    }

    @Test
    fun `L8 nutzt die Vigil-ID config_date_time`() {
        assertEquals(listOf(Pruefcode.L8_UHR), Pruefstelle.bewerten(einzeln("config_date_time"), gut).codes)
        val mitAutoZeit = einzeln("config_date_time", vorher = setOf("auto_time"))
        assertEquals(Urteil.Erlaubt(2), Pruefstelle.bewerten(mitAutoZeit, gut))
        assertEquals(Urteil.Erlaubt(2), Pruefstelle.bewerten(einzeln("date_time"), gut))
    }

    @Test
    fun `Abgleich prueft keine L1-Frische, aber Ausstiege und fail-closed-Regeln (E-24)`() {
        val trio = ids("debugging", "factory_reset", "safe_boot")
        fun abgleich(neu: Set<KatalogId>, f: Fakten) =
            Pruefstelle.bewerten(Anfrage.Abgleich(Aenderung(emptySet(), neu)), f)
        val ohneRueckweg = gut.copy(codesUebrig = 0, letzterExportWandMs = null)
        assertEquals(Urteil.Erlaubt(1), abgleich(trio, ohneRueckweg))
        assertEquals(Urteil.Erlaubt(1), abgleich(ids("install_apps", "config_date_time"), ohneRueckweg))
        val ohneAusstieg = ohneRueckweg.copy(pinGesetzt = false)
        val u = abgleich(trio, ohneAusstieg)
        val betroffen = trio.mapTo(sortedSetOf()) { it.wert }
        assertEquals(Urteil.Verweigert(listOf(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE), betroffen, 0), u)
        assertEquals(Urteil.Erlaubt(0), abgleich(ids("credentials"), ohneAusstieg))
        val ohneSystemIme = gut.copy(imeAllowlist = setOf(SPIEL))
        assertEquals(
            listOf(Pruefcode.L4_IME_FEHLT, Pruefcode.L4_KEINE_SYSTEM_IME),
            abgleich(ids("accessibility_ime_allowlist"), ohneSystemIme).codes,
        )
        val ohneNetz = gut.copy(simBereit = false)
        assertEquals(listOf(Pruefcode.L5_KEIN_NETZWEG), abgleich(ids("wifi_state"), ohneNetz).codes)
        val rechteUnlesbar = gut.copy(notfallRechteFehlen = null)
        val autoDeny = ids("permission_policy_auto_deny")
        assertEquals(listOf(Pruefcode.FAKTEN_UNLESBAR), abgleich(autoDeny, rechteUnlesbar).codes)
        val rechteFehlen = gut.copy(notfallRechteFehlen = setOf(Beispiele.NOTFALL))
        assertEquals(Urteil.Erlaubt(2), abgleich(autoDeny, rechteFehlen))
        val lockerung = Anfrage.Abgleich(Aenderung(trio, emptySet()))
        assertEquals(Urteil.Erlaubt(0), Pruefstelle.bewerten(lockerung, ohneAusstieg))
    }

    @Test
    fun `L11 verweigert Auto-Deny, solange einer Notfall-App ein Recht fehlt`() {
        val f = gut.copy(notfallRechteFehlen = setOf(Beispiele.NOTFALL))
        val u = Pruefstelle.bewerten(einzeln("permission_policy_auto_deny"), f)
        val codes = listOf(Pruefcode.L11_NOTFALL_OHNE_FREIGABE)
        val erwartet = Urteil.Verweigert(codes, sortedSetOf("permission_policy_auto_deny"), 2)
        assertEquals(erwartet, u)
    }

    @Test
    fun `Ausstiege zaehlen PIN, Codes, Biometrie und Notweg`() {
        assertEquals(2, Pruefstelle.ausstiege(gut))
        assertEquals(3, Pruefstelle.ausstiege(gut.copy(biometrieKlasse3 = true)))
        assertEquals(1, Pruefstelle.ausstiege(gut.copy(pinSpeicherLesbar = false, codesUebrig = 0)))
        assertEquals(0, Pruefstelle.ausstiege(gut.copy(pinGesetzt = false, codesUebrig = null, displaysperre = null)))
    }

    @Test
    fun `jede Regel vergibt ihre Codes und alle Codes sind verteilt`() {
        val ausRegeln = Pruefregel.entries.flatMap { it.codes }
        assertEquals(ausRegeln.size, ausRegeln.toSet().size)
        val ohneGrundregeln = Pruefcode.entries.toSet() - Pruefcode.FAKTEN_UNLESBAR - Pruefcode.KACHEL_NUR_IN_APP
        assertEquals(ohneGrundregeln, ausRegeln.toSet())
        // Plan §4.2/E-22: 19 Codes = 17 aus Regeln + KACHEL_NUR_IN_APP + FAKTEN_UNLESBAR (L9 entfällt).
        assertEquals(PLAN_CODES, ausRegeln.size + 2)
        assertEquals(PLAN_CODES, Pruefcode.entries.size)
        assertEquals(Pruefregel.entries, Pruefstelle.REGELN)
    }

    private companion object {
        const val PLAN_CODES = 19
        const val SPIEL = "org.example.spiel"
    }
}
