package de.ble1st.vigil

import android.content.Context
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.geraet.Supportergebnis
import de.ble1st.vigil.geraet.Supportmeldung
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** N1: Texte in der Systemsprache (de/en), kurz ≤ 200 Zeichen, Sprachwechsel bringt neu an, nie eine Ausnahme. */
@RunWith(AndroidJUnit4::class)
class SupportdienstTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()

    private class Mitschrift : Supportmeldung {
        val texte = mutableListOf<Pair<String, String>>()
        var wirft = false

        override fun anbringen(kurz: String, lang: String): Supportergebnis {
            check(!wirft) { "kaputt" }
            texte += kurz to lang
            return Supportergebnis(true, true)
        }
    }

    private fun dienst(m: Supportmeldung, sprache: String) =
        Supportdienst(app, m) { LocaleList.forLanguageTags(sprache) }

    @Test
    fun `deutsch und englisch, kurz hoechstens 200 Zeichen, lang nennt Frist und Wiederherstellungscode`() {
        val m = Mitschrift()
        dienst(m, "de-DE").anbringen("Test")
        dienst(m, "en-US").anbringen("Test")
        val (deKurz, deLang) = m.texte[0]
        val (enKurz, enLang) = m.texte[1]
        assertEquals("Gesperrt durch Vigil – lockern in Vigil › Richtlinien (PIN).", deKurz)
        assertEquals("Locked by Vigil – relax it in Vigil › Policies (PIN).", enKurz)
        listOf(deKurz, enKurz).forEach { assertTrue(it, it.length <= Supportmeldung.MAX_KURZ) }
        assertTrue(deLang.contains("befristet") && deLang.contains("Wiederherstellungscode"))
        assertTrue(enLang.contains("limited time") && enLang.contains("recovery code"))
    }

    @Test
    fun `Sprachwechsel bringt neu an, andere Signale nicht, Ausnahme wird Logtext`() {
        val m = Mitschrift()
        val d = dienst(m, "en")
        d.leser.empfangen(Systemereignis(Signal.BILDSCHIRM_AN, 0L, 0L))
        assertTrue(m.texte.isEmpty())
        d.leser.empfangen(Systemereignis(Signal.SPRACHE, 0L, 0L))
        assertEquals(1, m.texte.size)
        m.wirft = true
        assertTrue(d.anbringen("Test").contains("nicht angebracht"))
    }
}
