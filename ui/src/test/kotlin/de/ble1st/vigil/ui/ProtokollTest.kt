package de.ble1st.vigil.ui

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.ui.protokoll.ProtokollViewModel
import de.ble1st.vigil.ui.protokoll.ProtokollZustand
import de.ble1st.vigil.ui.protokoll.Stufenfilter
import de.ble1st.vigil.ui.protokoll.Typfilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Beispielzeilen der Kette (Prüfsummen sind hier Platzhalter – die Seite prüft nicht selbst, das tut der Befund). */
object Beispielprotokoll {
    private val NULLEN = "0".repeat(64)

    fun zeile(n: Long, typ: Eintragstyp, inhalt: String) =
        Kettenzeile(n, 1_760_000_000_000L + n * 60_000L, n * 1_000L, typ.name, inhalt, NULLEN, "bWFj")

    fun ereignis(n: Long, art: Ereignisart): Kettenzeile {
        val e = Ereignis(art, 1L, 1L, "test", art.pflicht.associateWith { "x" })
        return zeile(n, Eintragstyp.EREIGNIS, Eintraege.json.encodeToString(Ereignis.serializer(), e))
    }

    /** 120 Zeilen: je 30 SICHERHEIT, SELBSTTEST, Ereignis (Gefahr), Ereignis (Hinweis). */
    val zeilen: List<Kettenzeile> = (1L..120L).map { n ->
        when (n % 4) {
            0L -> zeile(n, Eintragstyp.SICHERHEIT, "PIN gesetzt")
            1L -> zeile(n, Eintragstyp.SELBSTTEST, "Prüfstellen-Selbsttest bestanden")
            2L -> ereignis(n, Ereignisart.entries.first { it.stufe == Meldestufe.GEFAHR })
            else -> ereignis(n, Ereignisart.entries.first { it.stufe == Meldestufe.HINWEIS })
        }
    }
}

/** Protokoll-Seite ohne Oberfläche: neueste zuerst, Filter Typ/Stufe, seitenweise aus dem Cache der Ansicht. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProtokollTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    @Test
    fun `neueste zuerst, seitenweise, Filter Typ und Stufe`() {
        val ui = TestOberflaeche().apply { zeilen = Beispielprotokoll.zeilen }
        val vm = ProtokollViewModel(ui).also { it.laden() }
        val z = vm.stand.value
        assertEquals(120L, z.seite.first().n)
        assertEquals(ProtokollViewModel.SEITE, z.seite.size)
        vm.mehr()
        assertEquals(100, vm.stand.value.seite.size)

        vm.typ(Typfilter.SICHERHEIT)
        val s = vm.stand.value
        assertEquals(30, s.gefiltert.size)
        assertTrue(s.gefiltert.all { it.typ == "SICHERHEIT" })
        assertEquals(ProtokollViewModel.SEITE.coerceAtMost(30), s.seite.size)

        vm.typ(Typfilter.ALLE)
        vm.stufe(Stufenfilter.GEFAHR)
        assertEquals(30, vm.stand.value.gefiltert.size)
        vm.typ(Typfilter.SICHERHEIT)
        assertTrue(vm.stand.value.gefiltert.isEmpty())
        vm.typ(Typfilter.ZUSTAND)
        vm.stufe(Stufenfilter.ALLE)
        assertTrue(vm.stand.value.gefiltert.all { it.typ == "SELBSTTEST" })
    }

    @Test
    fun `loeschen - Dialog-Zustand, frische PIN im selben Vorgang, danach neu gelesen (E-108 M1)`() {
        val pin = "482915"
        val ui = TestOberflaeche().apply {
            zeilen = Beispielprotokoll.zeilen
            nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
        }
        val vm = ProtokollViewModel(ui).also { it.laden() }
        assertEquals(120, vm.stand.value.zeilen?.size)
        assertFalse(vm.stand.value.loeschenOffen)
        vm.loeschenDialog(true)
        assertTrue(vm.stand.value.loeschenOffen)
        vm.loeschenDialog(false)
        assertFalse(vm.stand.value.loeschenOffen)
        // M1: ohne PIN-Eingabe im Nachweis passiert nichts.
        vm.loeschen()
        assertFalse(ui.protokollGeloescht)
        pin.forEach(vm.fluss::ziffer)
        vm.fluss.pinBestaetigen()
        assertTrue(ui.protokollGeloescht)
        assertEquals(0, vm.stand.value.zeilen?.size)
    }

    /** M5-D3-Befund 4: Ereigniszeilen zeigen den Klartext der Art, nie den Enum-Namen („Notfall pin“). */
    @Test
    fun `Ereigniszeilen mit Klartext statt Enum-Namen`() {
        Ereignisart.entries.forEach { art ->
            val z = Beispielprotokoll.ereignis(1, art)
            val k = ProtokollZustand.kurz(z)
            val titel = de.ble1st.vigil.kern.ereignis.Meldetexte.fuer(Eintraege.alsEreignis(z)!!).titel
            assertTrue("$art: $k", k.startsWith("$titel ("))
        }
        listOf("Notfall pin", "Fehlversuche schwelle", "Adb an").forEach { roh ->
            val texte = Ereignisart.entries.map { ProtokollZustand.kurz(Beispielprotokoll.ereignis(1, it)) }
            assertTrue(roh, texte.none { it.startsWith(roh) })
        }
        assertTrue(ProtokollZustand.kurz(Beispielprotokoll.ereignis(1, Ereignisart.NOTFALL_PIN))
            .startsWith("Notfall-PIN eingegeben"))
    }

    @Test
    fun `unbekannter Typ spaeterer Versionen landet unter Sonstige, nie verloren`() {
        val fremd = Beispielprotokoll.zeile(1, Eintragstyp.BERICHT, "x").copy(typ = "NEU_IN_V9")
        val ui = TestOberflaeche().apply { zeilen = listOf(fremd) }
        val vm = ProtokollViewModel(ui).also { it.laden() }
        vm.typ(Typfilter.SONSTIGE)
        assertEquals(listOf(fremd), vm.stand.value.gefiltert)
    }

    @Test
    fun `Nachtest 081 Befund 4 - Rueckkehr nennt den Waechter und einmal wieder in Ordnung`() {
        fun befund(art: Befundart, text: String): Kettenzeile {
            val b = Waechterbefund("Soll-Abgleich", art, text, 1L, 1L)
            val inhalt = Eintraege.json.encodeToString(Waechterbefund.serializer(), b)
            return Beispielprotokoll.zeile(1, Eintragstyp.WAECHTER, inhalt)
        }
        val rueckkehr = ProtokollZustand.kurz(befund(Befundart.IN_ORDNUNG, "wieder in Ordnung"))
        assertEquals("Soll-Abgleich: wieder in Ordnung", rueckkehr)
        assertEquals(1, Regex("wieder in Ordnung").findAll(rueckkehr).count())
        assertEquals("Soll-Abgleich: wieder in Ordnung", ProtokollZustand.kurz(befund(Befundart.IN_ORDNUNG, "")))
        assertEquals(
            "Soll-Abgleich: Ausfall – Debug: provozierter Ausfall",
            ProtokollZustand.kurz(befund(Befundart.AUSFALL, "Debug: provozierter Ausfall")),
        )
    }
}
