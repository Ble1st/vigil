package de.ble1st.vigil

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.waechter.BootspurBewerter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.melder.Kanaele
import de.ble1st.vigil.laufzeit.melder.Melder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * **D-1 (Emulator-Nachtest 2, 24.10.2026), Ende zu Ende:** der Melder, wie `Dienste` ihn baut (mit [Meldungssprache]),
 * postet in englischer App-Sprache englische Titel, Texte, Knöpfe und Kanalnamen – vorher „Schutz weicht vom Soll ab“
 * und „Unerwarteter Neustart … – 10-mal in 24 Stunden“, während das Meldungsdetail englisch war. Deutsch bleibt die
 * Benachrichtigung wörtlich der Kern-Text (`Meldetext.lang`).
 */
@RunWith(AndroidJUnit4::class)
class MeldungsspracheTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val nm = app.getSystemService(NotificationManager::class.java)
    private val melder = Melder(app, sprache = Meldungssprache)

    @Before
    fun vorbereiten() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Kanaele.anlegen(app)
    }

    private fun Notification.titel() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private fun Notification.lang() = extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
    private fun alle() = shadowOf(nm).allNotifications

    private val abweichung = Ereignis(
        Ereignisart.SOLL_ABWEICHUNG, 1L, 2L, Waechter.SOLL_ABGLEICH.titel,
        mapOf(IDS to "auto_time", "reparatur" to "repariert"),
    )
    private val neustart = Ereignis(
        Ereignisart.UNERWARTETER_NEUSTART, 1L, 2L, Waechter.BOOT_SPUR.titel,
        mapOf(TEXT to "${BootspurBewerter.TEXT_UNERWARTET}${BootspurBewerter.BELEG} – 10-mal in 24 Stunden"),
        Meldestufe.WARNUNG,
    )

    @Test
    @Config(qualifiers = "en")
    fun `englisch - Meldung, Mitteilung, Ausfall, Bericht und Kanaele ohne deutschen Rest`() {
        melder.melden(abweichung, Meldestufe.WARNUNG)
        melder.melden(neustart, Meldestufe.WARNUNG)
        val (a, n) = alle().partition { "Policies" in it.lang() }.let { it.first.single() to it.second.single() }
        assertEquals("Protection deviates from target", a.titel())
        assertEquals("Policies were not as set – repaired.", a.text())
        assertTrue(a.lang(), "What to do: " in a.lang() && "Detail: Policies: auto_time" in a.lang())
        assertEquals("Unexpected restart", n.titel())
        assertTrue(n.text(), n.text().endsWith("– 10 times in 24 hours"))

        melder.mitteilen(
            Mitteilung(Meldestufe.WARNUNG, "x", "Sicherheitspatch veraltet", "Grundlinie nicht lesbar", "Paket a.b",
                aktion = "Ansehen"),
        )
        melder.ausfall(Waechterbefund(Waechter.SOLL_ABGLEICH.titel, Befundart.AUSFALL, "Gerät nicht lesbar", 1L, 2L))
        melder.berichten("Wochenbericht", "Keine Auffälligkeiten in den letzten 7 Tagen", "Wochenbericht")
        val texte =
            alle().flatMap { listOf(it.titel(), it.text(), it.lang()) + it.actions.orEmpty().map { b -> b.title } }
                .map(CharSequence::toString) +
                nm.notificationChannels.flatMap { listOf(it.name.toString(), it.description) }
        val deutsch = Regex("[äöüßÄÖÜ]|\\b(Was tun|nicht|Gerät|Grundlinie|Ausfall|Ansehen|Wochenbericht|Stunden|" +
            "Neustart|Soll|Richtlinien|Gefahr|Warnungen|Bericht|Keine)\\b")
        val reste = texte.filter { deutsch.containsMatchIn(it) }
        assertTrue("deutsche Reste: $reste", reste.isEmpty())
        assertTrue(texte.toString(), "View" in texte && "Failure: Target comparison" in texte)
    }

    /**
     * **K-3 (Feature-Test 3, 1.1.3):** der Ausfalltext nennt den Kanal so, wie Android ihn in den App-Einstellungen
     * zeigt – deutsch „Kanal „Warnungen“ stummgeschaltet“, englisch „channel “Warnings” muted“ (der Name des angelegten
     * Kanals in `:laufzeit` ist dieselbe Übersetzung wie in `:ui`); ältere Zeilen mit der Kanal-ID ebenso.
     */
    @Test
    fun `K-3 Kanal im Ausfalltext mit dem Namen aus den App-Einstellungen, beide Sprachen, auch die Altform`() {
        listOf("de", "en").forEach { sprache ->
            val k = app.createConfigurationContext(
                android.content.res.Configuration(app.resources.configuration).apply {
                    setLocale(java.util.Locale.forLanguageTag(sprache))
                },
            )
            Meldekanal.entries.forEach { kanal ->
                val name = k.getString(
                    when (kanal) {
                        Meldekanal.GEFAHR -> de.ble1st.vigil.laufzeit.R.string.kanal_gefahr
                        Meldekanal.WARNUNGEN -> de.ble1st.vigil.laufzeit.R.string.kanal_warnungen
                        Meldekanal.BERICHT -> de.ble1st.vigil.laufzeit.R.string.kanal_bericht
                    },
                )
                if (sprache == "de") assertEquals(kanal.anzeigename, name)
                val erwartet = if (sprache == "de") "Kanal „$name“ stummgeschaltet" else "channel “$name” muted"
                val kern = "${kanal.inText} stummgeschaltet"
                assertEquals(erwartet, Meldungssprache.text(k, kern))
                assertEquals(erwartet, Meldungssprache.text(k, "Kanal ${kanal.id} stummgeschaltet"))
            }
        }
    }

    @Test
    @Config(qualifiers = "de")
    fun `deutsch - Benachrichtigung woertlich der Kern-Text`() {
        melder.melden(abweichung, Meldestufe.WARNUNG)
        val n = alle().single()
        val kern = Meldetexte.fuer(abweichung)
        assertEquals(kern.titel, n.titel())
        assertEquals(kern.text, n.text())
        assertEquals(kern.lang, n.lang())
    }
}
