package de.ble1st.vigil.laufzeit

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.melder.Benachrichtigungssprache
import de.ble1st.vigil.laufzeit.melder.Kanaele
import de.ble1st.vigil.laufzeit.melder.Melder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Melder (E-59): drei Kanäle, privat mit öffentlicher Fassung ohne Details, HINWEIS postet nichts. */
@RunWith(AndroidJUnit4::class)
class MelderTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val nm = app.getSystemService(NotificationManager::class.java)
    private val fehler = mutableListOf<String>()
    private val melder = Melder(app, fehler = { fehler += it })

    @Before
    fun recht() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun ereignis(art: Ereignisart, stufe: Meldestufe = art.stufe) =
        Ereignis(art, 1L, 2L, "Soll-Abgleich", mapOf(IDS to "usb_file_transfer", BEFUND to "Zeile 2"), stufe)

    @Test
    fun `drei Kanaele mit fester Wichtigkeit, privat auf dem Sperrbildschirm`() {
        Kanaele.anlegen(app)
        val kanaele = nm.notificationChannels.associateBy { it.id }
        assertEquals(setOf("gefahr", "warnungen", "bericht"), kanaele.keys)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, kanaele.getValue("gefahr").importance)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, kanaele.getValue("warnungen").importance)
        assertEquals(NotificationManager.IMPORTANCE_LOW, kanaele.getValue("bericht").importance)
        assertTrue(kanaele.values.all { it.lockscreenVisibility == Notification.VISIBILITY_PRIVATE })
    }

    @Test
    fun `Stufe waehlt den Kanal, Inhalt privat, oeffentliche Fassung ohne Details, HINWEIS postet nichts`() {
        Kanaele.anlegen(app)
        melder.melden(ereignis(Ereignisart.BILDSCHIRM_AUS), Meldestufe.HINWEIS)
        assertTrue(shadowOf(nm).allNotifications.isEmpty())

        melder.melden(ereignis(Ereignisart.PROTOKOLL_BRUCH), Meldestufe.GEFAHR)
        melder.melden(ereignis(Ereignisart.SOLL_ABWEICHUNG), Meldestufe.WARNUNG)
        val alle = shadowOf(nm).allNotifications
        assertEquals(listOf("gefahr", "warnungen"), alle.map { it.channelId }.sorted())
        alle.forEach { n ->
            assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility)
            val oeffentlich = requireNotNull(n.publicVersion) { "öffentliche Fassung fehlt" }
            val text = oeffentlich.extras.getCharSequence(Notification.EXTRA_TEXT).toString() +
                oeffentlich.extras.getCharSequence(Notification.EXTRA_TITLE)
            assertTrue("öffentlich ohne Details: $text", !text.contains("usb_file_transfer"))
            assertEquals("vigil_" + n.channelId, n.group)
        }
        assertEquals(mapOf(Meldekanal.GEFAHR to 1, Meldekanal.WARNUNGEN to 1), melder.zaehler())
        // Beobachtung (2) Nachtest 3: die öffentliche Fassung eines Berichts heißt „Bericht“, nicht „Warnung“.
        melder.berichten("Wochenbericht", "ruhig", Meldeziel.WOCHENBERICHT)
        val titel = shadowOf(nm).allNotifications.associate { n ->
            n.channelId to n.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        }
        assertEquals(
            mapOf("gefahr" to "Vigil: Gefahr erkannt", "warnungen" to "Vigil: Warnung", "bericht" to "Vigil: Bericht"),
            titel,
        )
    }

    @Test
    fun `D-1 Texte gehen durch die Sprache, Langtext deutsch woertlich Meldetext lang, Sache am Kern-Text`() {
        Kanaele.anlegen(app)
        val e = ereignis(Ereignisart.SOLL_ABWEICHUNG)
        melder.melden(e, Meldestufe.WARNUNG)
        val deutsch = shadowOf(nm).allNotifications.single()
        assertEquals(Meldetexte.fuer(e).lang, deutsch.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())

        val uebersetzt = Melder(app, sprache = Gross)
        uebersetzt.mitteilen(
            Mitteilung(Meldestufe.WARNUNG, "s", "Titel", "Text", detail = "Paket a", aktion = "Ansehen"),
        )
        uebersetzt.berichten("Wochenbericht", "ruhig", Meldeziel.WOCHENBERICHT)
        uebersetzt.ausfall(Waechterbefund("Uhr", Befundart.AUSFALL, "kaputt", 1L, 2L))
        val alle = shadowOf(nm).allNotifications.filter { it.channelId != null && it !== deutsch }.map { n ->
            listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT)
                .mapNotNull { n.extras.getCharSequence(it)?.toString() } +
                n.actions.orEmpty().map { it.title.toString() }
        }
        assertEquals(
            setOf(
                listOf("TITEL", "TEXT", "TEXT\nDetail: PAKET A", "ANSEHEN"),
                listOf("WOCHENBERICHT", "RUHIG", "RUHIG"),
                listOf("Ausfall: UHR", "KAPUTT", "KAPUTT"),
            ),
            alle.toSet(),
        )
        // Die Sache (Nummer) hängt am Kern-Text, nicht an der Übersetzung.
        assertEquals(melder.nummerFuer("bericht:Wochenbericht"), uebersetzt.nummerFuer("bericht:Wochenbericht"))
    }

    /** Eine „Sprache“, die jeden Text in Großbuchstaben setzt. */
    private object Gross : Benachrichtigungssprache {
        override fun meldung(k: Context, e: Ereignis) = Meldetexte.fuer(e).let { it.copy(titel = it.titel.uppercase()) }
        override fun text(k: Context, kern: String) = kern.uppercase()
    }

    @Test
    fun `Ausfall postet im Kanal Warnungen und oeffnet die Waechter-Seite`() {
        Kanaele.anlegen(app)
        melder.ausfall(Waechterbefund(Waechter.SOLL_ABGLEICH.titel, Befundart.AUSFALL, "Gerät nicht lesbar", 1L, 2L))
        val n = shadowOf(nm).allNotifications.single()
        assertEquals("warnungen", n.channelId)
        val ziel = shadowOf(n.contentIntent).savedIntent.getStringExtra(Meldeziel.EXTRA)
        assertEquals("Waechter/SOLL_ABGLEICH", ziel)
    }

    @Test
    fun `stummgeschalteter GEFAHR-Kanal postet nichts und meldet einen Ausfall (Bugfind M2)`() {
        // Nutzer hat den Kanal „gefahr“ stummgeschaltet (IMPORTANCE_NONE). Die Importance ist nach dem
        // Anlegen nicht mehr änderbar (so auch der Robolectric-Shadow) – ein Wiederaktivieren durch den
        // Nutzer simuliert der Test nicht; stattdessen die positive Kontrolle über einen anderen Kanal.
        nm.createNotificationChannel(
            android.app.NotificationChannel("gefahr", "Gefahr", NotificationManager.IMPORTANCE_NONE),
        )
        Kanaele.anlegen(app) // legt nur warnungen/bericht an; gefahr bleibt stumm
        melder.melden(ereignis(Ereignisart.PROTOKOLL_BRUCH), Meldestufe.GEFAHR)
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
        assertEquals(listOf("Kanal gefahr stummgeschaltet"), fehler)
        assertTrue("kein Zaehler-Eintrag bei Stummschaltung", melder.zaehler().isEmpty())
        // Andere Kanäle sind nicht betroffen: eine Warnung postet normal.
        melder.melden(ereignis(Ereignisart.SOLL_ABWEICHUNG), Meldestufe.WARNUNG)
        assertEquals(1, shadowOf(nm).allNotifications.size)
        assertEquals(1, fehler.size) // kein weiterer Fehler
    }

    @Test
    fun `Nummer je Sache - gleiche Sache ersetzt, verschiedene kollidieren nicht (Bugfind N7)`() {
        Kanaele.anlegen(app)
        val a = ereignis(Ereignisart.PROTOKOLL_BRUCH)
        melder.melden(a, Meldestufe.GEFAHR)
        melder.melden(a, Meldestufe.GEFAHR) // gleiche Sache: ersetzt die ältere Meldung
        assertEquals(1, shadowOf(nm).allNotifications.size)
        assertEquals(mapOf(Meldekanal.GEFAHR to 2), melder.zaehler()) // zwei Posts, eine Notification
        // Andere Sache: PROTOKOLL_BRUCH identifiziert die Sache über BEFUND – anderer Befund, eigene Nummer.
        val b = Ereignis(
            Ereignisart.PROTOKOLL_BRUCH, 1L, 2L, "Soll-Abgleich",
            mapOf(IDS to "usb_debugging", BEFUND to "Zeile 5"), Meldestufe.GEFAHR,
        )
        melder.melden(b, Meldestufe.GEFAHR)
        assertEquals(2, shadowOf(nm).allNotifications.size)
        assertEquals(mapOf(Meldekanal.GEFAHR to 3), melder.zaehler())
        // Gleiche Sache, andere Stufe: eigene Nummer (eine Warnung ersetzt keine Gefahr-Meldung).
        melder.melden(a, Meldestufe.WARNUNG)
        assertEquals(3, shadowOf(nm).allNotifications.size)
        assertEquals(mapOf(Meldekanal.GEFAHR to 3, Meldekanal.WARNUNGEN to 1), melder.zaehler())
    }

    @Test
    fun `Nummer ist aus der Sache abgeleitet - stabil ueber einen Neustart, begrenzt (Befund 8)`() {
        Kanaele.anlegen(app)
        val a = ereignis(Ereignisart.PROTOKOLL_BRUCH)
        melder.melden(a, Meldestufe.GEFAHR)
        // „Prozessneustart“: neuer Melder, leere Tabelle – dieselbe Sache ersetzt die vorhandene Meldung.
        val nachNeustart = Melder(app, fehler = { fehler += it })
        nachNeustart.melden(a, Meldestufe.GEFAHR)
        assertEquals(1, shadowOf(nm).allNotifications.size)
        assertEquals(melder.nummerFuer("x"), nachNeustart.nummerFuer("x"))
        // Die Tabelle wächst nicht unbegrenzt; alle Nummern bleiben im Nummernraum, im Prozess kollisionsfrei.
        val m = Melder(app)
        val nummern = (1..5_000).map { m.nummerFuer("sache-$it") }
        assertTrue(nummern.all { it in 1_000 until 1_000 + (1 shl 16) })
        assertEquals(512, nummern.takeLast(512).toSet().size)
        assertEquals(nummern.last(), m.nummerFuer("sache-5000"))
    }

    @Test
    fun `ohne Benachrichtigungsrecht kein Posten, sondern Ausfall-Grund`() {
        shadowOf(nm).setNotificationsEnabled(false)
        melder.melden(ereignis(Ereignisart.PROTOKOLL_BRUCH), Meldestufe.GEFAHR)
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
        assertEquals(listOf("Benachrichtigungen nicht erlaubt"), fehler)
    }
}
