package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.VigilArbs
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Eigenschaften der Prüfstelle (Plan §6.1, Nummern wie Warden `eigenschaften.rs`): P1 Lockerung, P2 Trio,
 * P3 unlesbar ⇒ verweigert, P4 nur relevante IDs, P5 Monotonie, P6 Determinismus, P7 ADB, P8 L7-Sperre,
 * P9 Notfall-Pakete, P10 System-Tastatur, P11 Netzweg, P12 Auto-Deny; dazu Vigil-eigene P13–P15.
 */
class EigenschaftenTest {
    private val arten = Arb.int(0..2)
    private val notfallPaket = Arb.element(VigilArbs.NOTFALL)

    private fun aenderungsart(a: Aenderung, art: Int): Anfrage = VigilArbs.aenderungsanfrage(a, art)

    private fun zielmenge(anfrage: Anfrage) = anfrage is Anfrage.Profil || anfrage is Anfrage.Reaktion

    private fun aenderungVon(anfrage: Anfrage): Aenderung? = when (anfrage) {
        is Anfrage.Einzeln -> anfrage.aenderung
        is Anfrage.Profil -> anfrage.aenderung
        is Anfrage.Reaktion -> anfrage.aenderung
        else -> null
    }

    @Test
    fun `P1 Lockerung wird immer erlaubt`() = fuerAlle(VigilArbs.aenderung, VigilArbs.fakten, arten) { a, f, art ->
        val locker = Aenderung(a.vorher, a.nachher intersect a.vorher, loeschen = false)
        assertEquals(Urteil.Erlaubt(Pruefstelle.ausstiege(f)), Pruefstelle.bewerten(aenderungsart(locker, art), f))
    }

    @Test
    fun `P2 Trio ohne Rueckweg wird verweigert`() = fuerAlle(VigilArbs.anfrage, VigilArbs.fakten) { anfrage, f ->
        val (vorher, nachher, neu) = when (anfrage) {
            is Anfrage.KioskScharf -> {
                val v = f.katalogAktiv + f.kioskEigene
                Triple(v, v + anfrage.setzt, true)
            }
            else -> aenderungVon(anfrage)
                ?.let { Triple(it.vorher + f.kioskEigene, it.nachher + f.kioskEigene, it.neu.isNotEmpty()) }
                ?: return@fuerAlle
        }
        val rueckwegFehlt = (f.codesUebrig ?: 0) < 1 || !L01Trio.exportFrisch(f)
        val vervollstaendigt = L01Trio.enthaeltTrio(nachher) && !L01Trio.enthaeltTrio(vorher)
        if (neu && vervollstaendigt && rueckwegFehlt) {
            assertTrue(Pruefstelle.bewerten(anfrage, f) is Urteil.Verweigert)
        }
    }

    @Test
    fun `P3 unlesbarer Fakt bei Verschaerfung wird verweigert`() =
        fuerAlle(VigilArbs.anfrage, VigilArbs.fakten) { anfrage, f -> p3(anfrage, f) }

    private fun p3(anfrage: Anfrage, f: Fakten) {
        val erwartet = when (anfrage) {
            is Anfrage.KioskScharf -> f.pinGesetzt && f.pinSpeicherLesbar == null
            is Anfrage.PaketeSperren -> anfrage.pakete.isNotEmpty() &&
                listOf(f.launcher, f.dialer, f.aktiveIme, f.installer, f.notfallPakete).any { it == null }
            Anfrage.KioskBoot -> f.codesUebrig == null && L01Trio.enthaeltTrio(f.katalogAktiv + f.kioskEigene)
            else -> unlesbarBeiAenderung(requireNotNull(aenderungVon(anfrage)), f, zielmenge(anfrage))
        }
        if (erwartet) {
            val u = Pruefstelle.bewerten(anfrage, f)
            assertTrue(u is Urteil.Verweigert && u.hat(Pruefcode.FAKTEN_UNLESBAR)) { "$anfrage → $u" }
        }
    }

    private fun unlesbarBeiAenderung(a: Aenderung, f: Fakten, zielmenge: Boolean): Boolean {
        val neu = a.neu
        val vorher = a.vorher + f.kioskEigene
        val nachher = a.nachher + f.kioskEigene
        val l1 = neu.isNotEmpty() && L01Trio.enthaeltTrio(nachher) &&
            (zielmenge || !L01Trio.enthaeltTrio(vorher)) && f.codesUebrig == null
        val l3 = Relevanz.ZERO_TRUST in neu && listOf(f.launcher, f.dialer, f.aktiveIme).any { it == null }
        val l4 = Relevanz.EINGABE_FREIGABE in neu &&
            listOf(f.aktiveIme, f.imeAllowlist, f.systemImes).any { it == null }
        val l11 = Relevanz.AUTO_DENY in neu && f.notfallRechteFehlen == null
        return l1 || l3 || l4 || l11
    }

    @Test
    fun `P4 ein Urteil nennt nur relevante IDs`() = fuerAlle(VigilArbs.anfrage, VigilArbs.fakten) { anfrage, f ->
        val u = Pruefstelle.bewerten(anfrage, f)
        if (u is Urteil.Erlaubt) return@fuerAlle
        assertTrue(u.codes.isNotEmpty())
        when (anfrage) {
            is Anfrage.PaketeSperren -> assertTrue(anfrage.pakete.containsAll(u.betroffen))
            is Anfrage.KioskScharf, Anfrage.KioskBoot ->
                assertTrue(u.betroffen.all { Relevanz.istRelevant(KatalogId(it)) })
            else -> {
                val a = requireNotNull(aenderungVon(anfrage))
                assertTrue(u.betroffen.all { Relevanz.istRelevant(KatalogId(it)) }) { "${u.betroffen}" }
                assertTrue(a.loeschen || u.betroffen.isNotEmpty())
                if (anfrage is Anfrage.Einzeln) assertTrue(a.loeschen || a.neu.any(Relevanz::istRelevant))
            }
        }
    }

    @Test
    fun `P5 mehr Rueckwege machen das Urteil nie strenger`() =
        fuerAlle(VigilArbs.anfrage, VigilArbs.fakten, Arb.int(0..15)) { anfrage, f, bits ->
            val g = f.copy(
                codesUebrig = if (bits and 1 != 0) (f.codesUebrig ?: 0) + 1 else f.codesUebrig,
                biometrieKlasse3 = if (bits and 2 != 0) true else f.biometrieKlasse3,
                displaysperre = if (bits and 4 != 0) true else f.displaysperre,
                letzterExportWandMs = if (bits and 8 != 0) f.jetztWandMs - STUNDE else f.letzterExportWandMs,
            )
            val vorher = Pruefstelle.bewerten(anfrage, f)
            val nachher = Pruefstelle.bewerten(anfrage, g)
            assertTrue(nachher.strenge <= vorher.strenge) { "$vorher → $nachher" }
            assertTrue(nachher.ausstiege >= vorher.ausstiege)
        }

    @Test
    fun `P6 Urteil ist deterministisch und unabhaengig von der Reihenfolge`() =
        fuerAlle(VigilArbs.anfrage, VigilArbs.fakten) { anfrage, f ->
            val u = Pruefstelle.bewerten(anfrage, f)
            assertEquals(u, Pruefstelle.bewerten(anfrage, f))
            val umgedreht = f.copy(
                katalogAktiv = f.katalogAktiv.reversed().toCollection(LinkedHashSet()),
                imeAllowlist = f.imeAllowlist?.reversed()?.toCollection(LinkedHashSet()),
            )
            assertEquals(u, Pruefstelle.bewerten(anfrage, umgedreht))
            assertEquals(u.codes.sortedBy { it.ordinal }, u.codes)
            assertEquals(u.ausstiege, Pruefstelle.ausstiege(f))
        }

    @Test
    fun `P7 ADB-Sperre nie ohne Wort`() = fuerAlle(VigilArbs.aenderung, VigilArbs.fakten, arten) { a, f, art ->
        val u = Pruefstelle.bewerten(aenderungsart(a, art), f)
        if (Relevanz.ADB.any { it in a.neu }) {
            assertTrue(u !is Urteil.Erlaubt) { "$u" }
            if (u is Urteil.Bestaetigung) assertEquals(BESTAETIGUNGSWORT, u.wort)
        }
    }

    @Test
    fun `P8 Installationssperre nur einzeln mit Wort`() =
        fuerAlle(VigilArbs.aenderung, VigilArbs.fakten, arten) { a, f, art -> p8(a, f, art) }

    private fun p8(a: Aenderung, f: Fakten, art: Int) {
        val anfrage = aenderungsart(a, art)
        val u = Pruefstelle.bewerten(anfrage, f)
        val sperre = Relevanz.INSTALL_SPERREN.filter { it in a.neu }
        if (sperre.isEmpty()) return
        assertTrue(u.hat(Pruefcode.L7_INSTALL_SPERRE) && u.betroffen.containsAll(sperre.map { it.wert })) { "$u" }
        when (anfrage) {
            is Anfrage.Einzeln -> if (u is Urteil.Bestaetigung) assertEquals(BESTAETIGUNGSWORT, u.wort)
            else -> assertTrue(u is Urteil.Verweigert) { "$u" }
        }
    }

    @Test
    fun `P9 Notfall-Paket wird nie pausiert`() =
        fuerAlle(VigilArbs.teilmenge(VigilArbs.PAKETE, 3), notfallPaket, VigilArbs.fakten) { p, n, f ->
            val g = f.copy(notfallPakete = (f.notfallPakete ?: emptySet()) + n)
            val u = Pruefstelle.bewerten(Anfrage.PaketeSperren(p + n), g)
            assertTrue(u is Urteil.Verweigert) { "$u" }
            assertTrue(u.hat(Pruefcode.L3_KRITISCHES_PAKET) || u.hat(Pruefcode.FAKTEN_UNLESBAR))
            if (u.hat(Pruefcode.L3_KRITISCHES_PAKET)) assertTrue(n in u.betroffen)
        }

    @Test
    fun `P10 ohne System-Tastatur nie erlaubt`() =
        fuerAlle(VigilArbs.aenderung, VigilArbs.fakten, arten) { a0, f0, art -> p10(a0, f0, art) }

    private fun p10(a0: Aenderung, f0: Fakten, art: Int) {
        val id = Relevanz.EINGABE_FREIGABE
        val a = a0.copy(vorher = a0.vorher - id, nachher = a0.nachher + id)
        val f = f0.copy(katalogAktiv = f0.katalogAktiv - id, kioskEigene = f0.kioskEigene - id)
        val liste = f.imeAllowlist
        val system = f.systemImes
        val ohneSystem = liste == null || system == null || liste.none { it in system }
        val u = Pruefstelle.bewerten(aenderungsart(a, art), f)
        if (ohneSystem) {
            assertTrue(u is Urteil.Verweigert) { "$u" }
            assertTrue(u.hat(Pruefcode.L4_KEINE_SYSTEM_IME) || u.hat(Pruefcode.FAKTEN_UNLESBAR)) { "$u" }
        }
        if (u.hat(Pruefcode.L4_KEINE_SYSTEM_IME)) assertTrue(id.wert in u.betroffen)
    }

    @Test
    fun `P11 WLAN-Schalter nie ohne Mobilfunkweg`() =
        fuerAlle(VigilArbs.aenderung, VigilArbs.fakten, Arb.int(0..5)) { a0, f, wahl ->
            val wlan = Relevanz.WLAN_SCHALTER
            val neuEinschalten = wahl >= 3
            val a = Aenderung(if (neuEinschalten) a0.vorher - wlan else a0.vorher, a0.nachher + wlan)
            val anfrage = aenderungsart(a, wahl)
            val u = Pruefstelle.bewerten(anfrage, f)
            val belegt = L05Netzweg.mobilfunkwegBelegt(f)
            val greift = Relevanz.NETZ.any { it in a.neu } || (zielmenge(anfrage) && a.neu.isNotEmpty())
            if (!belegt && greift) {
                assertTrue(u is Urteil.Verweigert && u.hat(Pruefcode.L5_KEIN_NETZWEG)) { "$u" }
                assertTrue(wlan.wert in u.betroffen) { "$u" }
            }
            if (belegt) assertTrue(!u.hat(Pruefcode.L5_KEIN_NETZWEG))
        }

    @Test
    fun `P12 Auto-Deny nie ohne Notfall-Freigaben`() =
        fuerAlle(VigilArbs.aenderung, VigilArbs.fakten, Arb.int(0..5)) { a0, f, wahl ->
            val id = Relevanz.AUTO_DENY
            val schonAn = wahl >= 3
            val a = Aenderung(if (schonAn) a0.vorher + id else a0.vorher - id, a0.nachher + id)
            val u = Pruefstelle.bewerten(aenderungsart(a, wahl), f)
            val fehlt = f.notfallRechteFehlen?.isNotEmpty() ?: true
            if (!schonAn && fehlt) {
                assertTrue(u is Urteil.Verweigert && id.wert in u.betroffen) { "$u" }
                assertEquals(f.notfallRechteFehlen != null, u.hat(Pruefcode.L11_NOTFALL_OHNE_FREIGABE))
                assertTrue(u.hat(Pruefcode.L11_NOTFALL_OHNE_FREIGABE) || u.hat(Pruefcode.FAKTEN_UNLESBAR))
            } else {
                assertTrue(!u.hat(Pruefcode.L11_NOTFALL_OHNE_FREIGABE))
            }
            val aus = Aenderung(a.vorher + id, a.vorher - id)
            assertTrue(Pruefstelle.bewerten(Anfrage.Einzeln(aus), f) is Urteil.Erlaubt)
        }

    @Test
    fun `P13 fremde Kiosk-App wird immer verweigert`() = fuerAlle(VigilArbs.kiosk, VigilArbs.fakten) { k, f ->
        val u = Pruefstelle.bewerten(k, f)
        assertEquals(k.fremdApp != null, u.hat(Pruefcode.L2D_FREMD_APP))
        if (k.fremdApp != null) assertTrue(u is Urteil.Verweigert)
    }

    @Test
    fun `P14 ohne Dialog gibt es nie eine Bestaetigung`() =
        fuerAlle(VigilArbs.aenderung, VigilArbs.fakten, Arb.boolean()) { a, f, boot ->
            val anfrage = if (boot) Anfrage.KioskBoot else Anfrage.Reaktion(a)
            val u = Pruefstelle.bewerten(anfrage, f)
            assertTrue(u !is Urteil.Bestaetigung) { "$u" }
            val einzeln = Pruefstelle.bewerten(Anfrage.Einzeln(a), f)
            // Reaktion prüft mindestens so streng wie der Einzelschalter (Zielmenge ⊇ Übergang).
            if (!boot && einzeln !is Urteil.Erlaubt) assertTrue(u is Urteil.Verweigert) { "$einzeln → $u" }
        }

    @Test
    fun `P15 eine Loeschaktion wird immer verweigert`() =
        fuerAlle(VigilArbs.aenderung, VigilArbs.fakten, arten) { a, f, art ->
        val u = Pruefstelle.bewerten(aenderungsart(a.copy(loeschen = true), art), f)
        assertTrue(u is Urteil.Verweigert && u.hat(Pruefcode.L9_LOESCHEN)) { "$u" }
    }

    private companion object {
        const val STUNDE = 60L * 60 * 1000
    }
}
