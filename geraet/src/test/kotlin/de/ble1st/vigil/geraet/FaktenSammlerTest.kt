package de.ble1st.vigil.geraet

import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.ids
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Fakten aus Systemlage, Maßnahmen und Eigenstand; unlesbar ⇒ `null`, nie eine Ausnahme. */
class FaktenSammlerTest {
    private val z = FakeDpmZugriff()
    private val system = FakeSystemlage()
    private val werte = Massnahmenwerte(eingabeFreigabe = setOf("swiftkey"))
    private val tabelle = Massnahmentabelle(z, { werte }, FakeGeraetemerker())
    private var eigen = Eigenstand(true, true, 4, 123L, null, ids("factory_reset"), false)
    private val sammler = FaktenSammler(system, tabelle, { eigen }, { werte }, "de.ble1st.vigil")

    @Test
    fun `E-96 Biometrie zaehlt nur mit Vigils gueltigem Schluessel, offene Session als L7-Fakt`() {
        system.biometrie = true
        assertEquals(null, sammler.fakten().biometrieKlasse3) // Schlüssel unbekannt (Standard null)
        eigen = eigen.copy(biometrieSchluessel = false)
        assertEquals(false, sammler.fakten().biometrieKlasse3)
        eigen = eigen.copy(biometrieSchluessel = true)
        assertEquals(true, sammler.fakten().biometrieKlasse3)
        system.biometrie = false
        assertEquals(false, sammler.fakten().biometrieKlasse3)
        // Bugfind N1: Default ist null (fail-closed) – „nicht gesetzt“ zählt wie „nicht lesbar“.
        assertEquals(null, sammler.fakten().selbstupdateOffen)
        eigen = eigen.copy(selbstupdateOffen = false)
        assertEquals(false, sammler.fakten().selbstupdateOffen)
        eigen = eigen.copy(selbstupdateOffen = true)
        assertEquals(true, sammler.fakten().selbstupdateOffen)
    }

    @Test
    fun `alle Felder gelesen`() {
        z.restriktionen += UserManager.DISALLOW_DEBUGGING_FEATURES
        system.fehlendeRechte = mapOf("com.android.emergency" to setOf("android.permission.SEND_SMS"))
        val f = sammler.fakten()
        assertEquals(ids("debugging"), f.katalogAktiv)
        assertEquals(ids("factory_reset"), f.kioskEigene)
        assertEquals(4, f.codesUebrig)
        assertEquals(123L, f.letzterExportWandMs)
        assertEquals(system.wand, f.jetztWandMs)
        assertTrue(f.pinGesetzt)
        assertEquals(true, f.displaysperre)
        assertEquals(FakeSystemlage.GBOARD, f.aktiveIme)
        assertEquals(setOf("swiftkey", FakeSystemlage.GBOARD), f.imeAllowlist)
        assertEquals(setOf(FakeSystemlage.GBOARD), f.systemImes)
        assertEquals("de.ble1st.vigil", f.eigenesPaket)
        assertEquals(setOf("com.android.emergency"), f.notfallPakete)
        assertEquals(setOf("com.android.emergency"), f.notfallRechteFehlen)
        assertEquals(true, f.komplexitaetNeueSperre)
        assertEquals(true, f.mobileDatenAn)
        assertEquals(false, f.flugmodusAn)
        assertEquals(0, f.frpKonten)
        assertNull("APM erst API 36 (keine weitere SDK-Weiche)", f.apm)
    }

    @Test
    fun `unlesbare Felder werden null`() {
        system.wirft = setOf("systemImes", "displaysperre", "installiert", "aktiveIme", "erreichteKomplexitaet")
        val f = sammler.fakten()
        assertNull(f.systemImes)
        assertNull("ohne System-Tastaturen keine Freigabeliste", f.imeAllowlist)
        assertNull(f.displaysperre)
        assertNull(f.notfallPakete)
        assertNull(f.notfallRechteFehlen)
        assertNull(f.aktiveIme)
        assertNull(f.komplexitaetNeueSperre)
    }

    @Test
    fun `ohne Telefonie sind die Netzweg-Fakten null, Eigenstand unlesbar ist fail-closed`() {
        system.telefonieWert = false
        val f = FaktenSammler(system, tabelle, { error("kaputt") }, { Massnahmenwerte() }, "p").fakten()
        assertNull(f.mobileDatenAn)
        assertNull(f.flugmodusAn)
        assertNull(f.simBereit)
        assertFalse(f.pinGesetzt)
        assertNull(f.pinSpeicherLesbar)
        assertNull(f.codesUebrig)
    }

    @Test
    fun `eine zurueckgestellte Uhr macht die Wanduhr nicht kleiner als die Marke`() {
        eigen = eigen.copy(uhrmarkeWandMs = system.wand + 1_000)
        assertEquals(system.wand + 1_000, sammler.fakten().jetztWandMs)
    }

    @Test
    fun `nicht unterstuetzte IDs zaehlen nicht als aktiv`() {
        z.restriktionen += UserManager.DISALLOW_CELLULAR_2G
        z.funktionen.remove("android.hardware.telephony")
        assertFalse(KatalogId("cellular_2g") in sammler.fakten().katalogAktiv)
    }
}

/** Die Android-Hüllen unter Robolectric: lesen ohne Absturz, ohne Device Owner fail-closed. */
@RunWith(AndroidJUnit4::class)
class AndroidHuellenTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun `Systemlage, Zustand und DPM-Huelle lesen ohne Ausnahme`() {
        val z = AndroidDpmZugriff(context)
        assertFalse(z.istDeviceOwner())
        val tabelle = Massnahmentabelle(z, { Massnahmenwerte() }, FakeGeraetemerker())
        val geraet = DpmGeraet(z, tabelle)
        assertTrue("ohne Device Owner keine Lage", runCatching { geraet.unterstuetzt() }.isFailure)
        assertTrue(geraet.setzen(KatalogId("debugging"), true).isFailure)
        val f = FaktenSammler(AndroidSystemlage(context), tabelle, { Eigenstand.UNLESBAR }, { Massnahmenwerte() },
            context.packageName).fakten()
        assertEquals(context.packageName, f.eigenesPaket)
        val zustand = AndroidGeraetezustand(context, z)
        assertTrue(zustand.boot() >= -1L)
        assertFalse(zustand.deviceOwner())
    }
}
