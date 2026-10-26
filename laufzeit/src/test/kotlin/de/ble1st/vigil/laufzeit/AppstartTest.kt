package de.ble1st.vigil.laufzeit

import android.Manifest
import android.app.Application
import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.melder.Benachrichtigungssprache
import de.ble1st.vigil.laufzeit.melder.Kanaele
import de.ble1st.vigil.laufzeit.melder.Melder
import de.ble1st.vigil.laufzeit.melder.Mitteilungsablage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Android hinter dem Melder, das jede gepostete Mitteilung behält (auch die später gefalteten). */
private class Merkablage : Mitteilungsablage {
    val aktiv = linkedMapOf<Int, Notification>()
    val gepostet = mutableListOf<Notification>()

    override fun aktive() = aktiv.map { (nummer, n) -> Melder.systemmitteilung(nummer, null, n, 0L) }

    override fun zeigen(nummer: Int, n: Notification) {
        aktiv[nummer] = n
        gepostet += n
    }

    override fun entfernen(tag: String?, nummer: Int) {
        aktiv.remove(nummer)
    }
}

/**
 * **P-B1 (Feature-Test 6, 1.1.6): eine Intent-Form für jede Mitteilung.** Meldung, Gefahr, Ausfall, Reaktion samt
 * Knopf „Freigeben“, Bericht und Sammelmitteilung öffnen die App über [Appstart] – derselbe Intent wie der des
 * Launchers (`Intent.filterEquals`), ohne Paket, mit festen Flags und dem Ziel als Extra. Bis 1.1.5 kam er aus
 * `getLaunchIntentForPackage` (mit Paket): nach dem Antippen passte kein Launcher-Start mehr zum Task.
 */
@RunWith(AndroidJUnit4::class)
class AppstartTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val haupt by lazy { ComponentName(app.packageName, "de.ble1st.vigil.MainActivity") }
    private val ablage = Merkablage()
    private var naechste = 1

    @Before
    fun vorbereiten() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Kanaele.anlegen(app)
        // Wie in :app: genau eine Launcher-Activity im Paket.
        val pm = shadowOf(app.packageManager)
        pm.addActivityIfNotPresent(haupt)
        pm.addIntentFilterForActivity(
            haupt,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
    }

    private fun melder() =
        Melder(app, Benachrichtigungssprache.KERN, {}, {}, { null }, ablage, { _, _ -> }, { 0L })

    /** So startet der Launcher (Launcher3: `Intent.makeMainActivity` mit eigenen Flags). */
    private fun launcher() = Intent.makeMainActivity(haupt)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    private fun warnung() = Ereignis(
        Ereignisart.SOLL_ABWEICHUNG, 1L, 2L, "Soll-Abgleich", mapOf(IDS to "id_${naechste++}"), Meldestufe.WARNUNG,
    )

    private fun gefahr() = Ereignis(
        Ereignisart.PROTOKOLL_BRUCH, 1L, 2L, "Soll-Abgleich", mapOf(BEFUND to "Zeile 1"), Meldestufe.GEFAHR,
    )

    @Test
    fun `Appstart - Launcher-Form ohne Paket, feste Flags, Ziel als Extra`() {
        assertEquals(haupt, Appstart.hauptActivity(app))
        val i = Appstart.intent(app, Meldeziel.MELDUNGEN)
        assertEquals(Intent.ACTION_MAIN, i.action)
        assertEquals(setOf(Intent.CATEGORY_LAUNCHER), i.categories)
        assertEquals(haupt, i.component)
        assertNull("kein Paket (P-B1)", i.`package`)
        assertEquals(Appstart.FLAGS, i.flags)
        assertEquals(Meldeziel.MELDUNGEN, i.getStringExtra(Meldeziel.EXTRA))
        assertTrue(i.filterEquals(launcher()))
        assertTrue(Appstart.intent(haupt, Meldeziel.APPS).filterEquals(i))
        assertFalse(Appstart.intent(app).hasExtra(Meldeziel.EXTRA))
    }

    @Test
    fun `jede Mitteilung und jeder Knopf - derselbe Intent wie der Launcher`() {
        val m = melder()
        m.melden(warnung(), Meldestufe.WARNUNG)
        m.melden(gefahr(), Meldestufe.GEFAHR)
        m.ausfall(Waechterbefund(Waechter.SOLL_ABGLEICH.titel, Befundart.AUSFALL, "Gerät nicht lesbar", 1L, 2L))
        m.mitteilen(
            Mitteilung(
                Meldestufe.WARNUNG, "neu:com.example", "Neue App pausiert", "„com.example“ ist pausiert.",
                ziel = Meldeziel.APPS, aktion = "Freigeben",
            ),
        )
        m.berichten("Wochenbericht", "7 Tage ohne Befund", Meldeziel.WOCHENBERICHT)
        // Über die Grenze von Android: ältere weichen in die Sammelmitteilung.
        repeat(45) { m.melden(warnung(), Meldestufe.WARNUNG) }

        val arten = ablage.gepostet.map { it.extras.getString(Melder.EXTRA_ART) }.toSet()
        val alle = setOf(Melder.ART_MELDUNG, Melder.ART_AUSFALL, Melder.ART_MITTEILUNG, Melder.ART_BERICHT)
        assertEquals(alle + Melder.ART_SAMMEL, arten)
        val knoepfe = ablage.gepostet.flatMap { n -> n.actions.orEmpty().map { it.actionIntent } }
        assertEquals("Knopf „Freigeben“", 1, knoepfe.size)
        val intents = ablage.gepostet.map { it.contentIntent } + knoepfe
        intents.forEach { p ->
            assertTrue(shadowOf(p).isActivity)
            val i = shadowOf(p).savedIntent
            assertTrue("$i", i.filterEquals(launcher()))
            assertNull("kein Paket: $i", i.`package`)
            assertEquals(Appstart.FLAGS, i.flags)
        }
        val ziele = intents.map { shadowOf(it).savedIntent.getStringExtra(Meldeziel.EXTRA) }.toSet()
        val erwartet = setOf(
            Meldeziel.MELDUNGEN, Meldeziel.waechter(Waechter.SOLL_ABGLEICH.name), Meldeziel.APPS,
            Meldeziel.WOCHENBERICHT,
        )
        assertEquals(erwartet, ziele)
    }
}
