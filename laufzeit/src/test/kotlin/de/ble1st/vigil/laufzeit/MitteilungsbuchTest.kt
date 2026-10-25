package de.ble1st.vigil.laufzeit

import android.Manifest
import android.app.Application
import android.app.Notification
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.reaktion.Meldeausgang
import de.ble1st.vigil.laufzeit.melder.Benachrichtigungssprache
import de.ble1st.vigil.laufzeit.melder.Kanaele
import de.ble1st.vigil.laufzeit.melder.Meldehindernis
import de.ble1st.vigil.laufzeit.melder.Melder
import de.ble1st.vigil.laufzeit.melder.Meldezwang
import de.ble1st.vigil.laufzeit.melder.Mitteilungsablage
import de.ble1st.vigil.laufzeit.melder.Mitteilungsgrenze
import de.ble1st.vigil.laufzeit.melder.Systemmitteilung
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * **J-1 (Feature-Test 2, 1.1.2): Android als träge Nachbildung** hinter dem Melder – wie der Systemdienst:
 * * `notify`/`cancel` kommen erst [verzoegerungMs] später an (Handler des Systemdienstes; bis dahin listet [aktive]
 *   den alten Stand – höchstens 1 s, weniger als die Gnadenfrist des Buchs);
 * * eine Aktualisierung einer **gezeigten** Mitteilung, während die App mehr als 5 Aufträge je Sekunde stellt, wird
 *   verworfen („Shedding“, [verworfen]);
 * * zurückgestellte Mitteilungen ([zurueckstellen]) listet [aktive] weiter (auch nach `cancel` der App), ein Posten
 *   ihrer Nummer wird verschluckt (U-2, „Geister“).
 * K-2 (Feature-Test 3, 1.1.3): `notify()` in einen Kanal aus [wirft] wirft (Posten gescheitert); [versuche] hält jeden
 * Postversuch (Kanal, geworfen). Nur unter der Sperre des Melders aufgerufen – ohne eigene Synchronisierung.
 */
internal class TraegesAndroid(private val uhr: () -> Long, var verzoegerungMs: Long = 0L) : Mitteilungsablage {
    val gezeigt = linkedMapOf<Int, Systemmitteilung>()
    val zurueckgestellt = linkedMapOf<Int, Systemmitteilung>()
    var verworfen = 0
    var wirft: Set<String> = emptySet()
    val versuche = mutableListOf<Pair<String?, Boolean>>()
    private val auftraege = ArrayDeque<Pair<Long, () -> Unit>>()
    private val zeiten = ArrayDeque<Long>()

    override fun aktive(): List<Systemmitteilung> {
        schritt()
        return (gezeigt + zurueckgestellt).values.toList()
    }

    override fun zeigen(nummer: Int, n: Notification) {
        val geworfen = n.channelId in wirft
        versuche += n.channelId to geworfen
        if (geworfen) throw SecurityException("Testkanal wirft")
        val jetzt = uhr()
        zeiten.addLast(jetzt)
        while (zeiten.first() <= jetzt - SEKUNDE) zeiten.removeFirst()
        val schnell = zeiten.size > RATE
        val s = Melder.systemmitteilung(nummer, null, n, jetzt)
        einreihen {
            when {
                nummer in zurueckgestellt -> zurueckgestellt[nummer] = s
                nummer in gezeigt && schnell -> verworfen++
                else -> gezeigt[nummer] = s
            }
        }
    }

    override fun entfernen(tag: String?, nummer: Int) = einreihen { gezeigt.remove(nummer) }

    /** Der Nutzer stellt die Mitteilung [nummer] zurück (sie bleibt gelistet, ihre Nummer verschluckt Posten). */
    fun zurueckstellen(nummer: Int) {
        ablaufen()
        gezeigt.remove(nummer)?.let { zurueckgestellt[nummer] = it }
    }

    /** Der Nutzer wischt [nummer] weg (bzw. tippt sie an). */
    fun wegwischen(nummer: Int) {
        ablaufen()
        gezeigt.remove(nummer)
    }

    fun ablaufen() {
        while (auftraege.isNotEmpty()) auftraege.removeFirst().second()
    }

    fun meldungen(kanal: String? = null): List<Systemmitteilung> =
        gezeigt.values.filter { it.art == Melder.ART_MELDUNG && (kanal == null || it.kanal == kanal) }

    fun sammel(kanal: String): Systemmitteilung? =
        gezeigt.values.singleOrNull { it.art == Melder.ART_SAMMEL && it.kanal == kanal }

    private fun einreihen(a: () -> Unit) {
        auftraege.addLast(uhr() to a)
        schritt()
    }

    private fun schritt() {
        while (auftraege.isNotEmpty() && auftraege.first().first + verzoegerungMs <= uhr()) {
            auftraege.removeFirst().second()
        }
    }

    private companion object {
        const val SEKUNDE = 1_000L
        const val RATE = 5
    }
}

/**
 * **J-1 und U-2 (Feature-Test 2, 1.1.2): das Buch der Mitteilungen.** Die Zahl der Sammelmitteilung ist kumulativ
 * richtig – auch bei Stößen, verzögerter Zustellung, verworfenen Aktualisierungen und aus mehreren Fäden; der
 * Nachzug bringt den letzten Stand an. Zurückgesetzt wird sie, wenn die Sammelmitteilung weggewischt wird, mit „Alle
 * gelesen“, beim Paketersatz/Geräteneustart (Android leer); ein Prozess-Neustart übernimmt sie. Zurückgestellte
 * Mitteilungen füllen die Grenze nicht dauerhaft, eine zurückgestellte Gefahr verschluckt keine neue Gefahr derselben
 * Sache. I-3c: vorgetäuschte Hindernisse gehen denselben Weg wie echte.
 */
@RunWith(AndroidJUnit4::class)
class MitteilungsbuchTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private var uhr = 0L

    // Ausfall und Erfolg ruft der Melder nach seiner Sperre – im Fäden-Test von mehreren Fäden zugleich.
    private val fehler: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val erfolge: MutableList<Unit> = Collections.synchronizedList(mutableListOf())
    private var zwang: Meldezwang? = null
    private val nachzuege = mutableListOf<() -> Unit>()
    private var naechste = 1

    @Before
    fun vorbereiten() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Kanaele.anlegen(app)
    }

    private fun melder(android: TraegesAndroid) = Melder(
        app, Benachrichtigungssprache.KERN, { fehler += it }, { erfolge += Unit }, { zwang }, android,
        { _, a -> nachzuege += a }, { uhr },
    )

    /** Eine neue Sache je Aufruf (Warnung „Schutz weicht vom Soll ab“ bzw. Gefahr „Protokoll verändert“). */
    private fun ereignis(stufe: Meldestufe, sache: Int = naechste++): Ereignis = when (stufe) {
        Meldestufe.GEFAHR -> Ereignis(
            Ereignisart.PROTOKOLL_BRUCH, 1L, 2L, "Soll-Abgleich", mapOf(BEFUND to "Zeile $sache"), stufe,
        )
        else -> Ereignis(Ereignisart.SOLL_ABWEICHUNG, 1L, 2L, "Soll-Abgleich", mapOf(IDS to "id_$sache"), stufe)
    }

    /** Ruhe nach einem Stoß: Android stellt zu, der zuletzt geplante Nachzug läuft, Android stellt ihn zu. */
    private fun ruhe(android: TraegesAndroid) {
        android.ablaufen()
        uhr += Melder.NACHZUG_MS + 1_000L
        nachzuege.lastOrNull()?.invoke()
        android.ablaufen()
    }

    private val warnungen = Meldekanal.WARNUNGEN.id
    private val gefahr = Meldekanal.GEFAHR.id

    /**
     * Der Befund J-1: 60 Meldungen in 2 s (Stoß), Android stellt 0,4 s später zu und verwirft schnelle
     * Aktualisierungen der Sammelmitteilung – bis 1.1.1 „zusammengefasst: 11“ statt 66 (bzw. 2 statt ≈ 31). Jetzt nennt
     * sie nach dem Nachzug genau die gefalteten.
     */
    @Test
    fun `J-1 Stoss von 60 Meldungen - die Sammelmitteilung zaehlt jede gefaltete`() {
        val android = TraegesAndroid({ uhr }, verzoegerungMs = 400L)
        val m = melder(android)
        // Zuvor 45 einzelne im Abstand von 1,2 s (wie im Test: „zusammengefasst: 6“).
        repeat(45) {
            assertEquals(Meldeausgang.Gezeigt, m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG))
            uhr += 1_200L
        }
        ruhe(android)
        assertEquals(45 - android.meldungen(warnungen).size, android.sammel(warnungen)?.anzahl)
        // Ein Stoß von 60 in 2 s.
        repeat(60) {
            assertEquals(Meldeausgang.Gezeigt, m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG))
            uhr += 33L
        }
        assertTrue("Android verwarf keine Aktualisierung – die Nachbildung prüfte nichts", android.verworfen > 0)
        ruhe(android)
        val gezeigt = android.meldungen(warnungen).size
        assertEquals(105 - gezeigt, android.sammel(warnungen)?.anzahl)
        assertEquals(Mitteilungsgrenze.HOECHSTENS - 1, gezeigt)
        assertTrue("${android.gezeigt.size}", android.gezeigt.size <= Mitteilungsgrenze.HOECHSTENS)
        assertTrue(fehler.isEmpty())
        assertTrue(m.aktivStand(), m.aktivStand().contains("zusammengefasst={warnungen=${105 - gezeigt}}"))
    }

    /** Ein Stoß der Eigenschaft: [anzahl] Meldungen der Stufe, je [abstand] ms auseinander, danach [pause] ms. */
    private data class Stoss(val anzahl: Int, val gefahr: Boolean, val abstand: Int, val pause: Int)

    /**
     * **Eigenschaft J-1:** beliebige Stöße von Warnungen und Gefahren, beliebige Verzögerung von Android und Pausen –
     * nach der Ruhe nennt jede Sammelmitteilung genau die gefalteten Meldungen ihres Kanals (gepostet − sichtbar), nie
     * mehr als 50 aktiv, ohne Gefahr nie mehr als 40, jede neue Meldung „gezeigt“.
     */
    @Test
    fun `Eigenschaft J-1 - die Zahl der Sammelmitteilung ist kumulativ richtig, egal wie Android hinterherhinkt`() {
        val stoss = Arb.bind(Arb.int(1..70), Arb.boolean(), Arb.int(0..400), Arb.int(0..3_000), ::Stoss)
        fuerAlle(Arb.list(stoss, 1..5), Arb.long(0L..1_000L), durchlaeufe = 60) { stoesse, verzoegerung ->
            uhr = 0L
            nachzuege.clear()
            val android = TraegesAndroid({ uhr }, verzoegerung)
            val m = melder(android)
            val gepostet = mutableMapOf(warnungen to 0, gefahr to 0)
            stoesse.forEach { s ->
                val stufe = if (s.gefahr) Meldestufe.GEFAHR else Meldestufe.WARNUNG
                repeat(s.anzahl) {
                    assertEquals(Meldeausgang.Gezeigt, m.melden(ereignis(stufe), stufe))
                    gepostet.merge(if (s.gefahr) gefahr else warnungen, 1, Int::plus)
                    uhr += s.abstand
                }
                uhr += s.pause
            }
            ruhe(android)
            gepostet.forEach { (kanal, n) ->
                val sichtbar = android.meldungen(kanal).size
                assertEquals("$kanal $stoesse $verzoegerung", n - sichtbar, android.sammel(kanal)?.anzahl ?: 0)
            }
            assertTrue("${android.gezeigt.size}", android.gezeigt.size <= Mitteilungsgrenze.ANDROID)
            if (gepostet.getValue(gefahr) == 0) assertTrue(android.gezeigt.size <= Mitteilungsgrenze.HOECHSTENS)
        }
    }

    /** J-1: vier Fäden posten zugleich je 15 – eine Sperre für Buch, Grenze und `notify()`, die Zahl stimmt. */
    @Test
    fun `J-1 parallel aus vier Faeden - Grenze und Zahl stimmen`() {
        val android = TraegesAndroid({ uhr }, verzoegerungMs = 200L)
        val m = melder(android)
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(FAEDEN)
        val ergebnisse = (0 until FAEDEN).map { f ->
            pool.submit<List<Meldeausgang>> {
                start.await()
                (0 until JE_FADEN).map { i ->
                    val e = ereignis(Meldestufe.WARNUNG, sache = 1_000 * (f + 1) + i)
                    m.melden(e, Meldestufe.WARNUNG)
                }
            }
        }
        start.countDown()
        val alle = ergebnisse.flatMap { it.get(30, TimeUnit.SECONDS) }
        pool.shutdown()
        assertTrue(alle.all { it == Meldeausgang.Gezeigt })
        ruhe(android)
        val gezeigt = android.meldungen(warnungen).size
        assertEquals(FAEDEN * JE_FADEN - gezeigt, android.sammel(warnungen)?.anzahl)
        assertEquals(Mitteilungsgrenze.HOECHSTENS, android.gezeigt.size)
    }

    /**
     * J-1, Zurücksetzen: weggewischte Sammelmitteilung ⇒ die nächste beginnt bei den neu gefalteten; „Alle gelesen“
     * ⇒ von vorn; Prozess-Neustart ⇒ die Zahl aus den Extras, weiter gezählt; Paketersatz/Geräteneustart (Android
     * leer) ⇒ von vorn.
     */
    @Test
    fun `J-1 Zuruecksetzen - weggewischt, Alle gelesen, Prozess-Neustart, Paketersatz`() {
        val android = TraegesAndroid({ uhr })
        var m = melder(android)
        repeat(45) { m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG) }
        ruhe(android)
        val erste = checkNotNull(android.sammel(warnungen))
        assertEquals(45 - android.meldungen(warnungen).size, erste.anzahl)
        // Weggewischt: die nächste Sammelmitteilung zählt nur die danach gefalteten (die erste Meldung danach passt
        // noch unter die Grenze, die zweite faltet zwei – eine für sich, eine für die neue Sammelmitteilung).
        android.wegwischen(erste.nummer)
        repeat(2) { m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG) }
        ruhe(android)
        val zweite = checkNotNull(android.sammel(warnungen))
        assertEquals(2, zweite.anzahl)
        // Prozess-Neustart: neuer Melder, Android unverändert – die Zahl kommt aus den Extras und zählt weiter.
        m = melder(android)
        nachzuege.clear()
        repeat(3) { m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG) }
        ruhe(android)
        assertEquals(zweite.anzahl + 3, android.sammel(warnungen)?.anzahl)
        // „Alle gelesen“: Meldungen und Sammelmitteilung weg; die nächste Faltung beginnt von vorn.
        assertTrue(m.entfernen(null) > 0)
        ruhe(android)
        assertTrue(android.gezeigt.isEmpty())
        repeat(41) { m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG) }
        ruhe(android)
        assertEquals(41 - android.meldungen(warnungen).size, android.sammel(warnungen)?.anzahl)
        // Paketersatz bzw. Geräteneustart: Android entfernt alle, der neue Prozess beginnt leer.
        android.gezeigt.clear()
        m = melder(android)
        repeat(41) { m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG) }
        ruhe(android)
        assertEquals(41 - android.meldungen(warnungen).size, android.sammel(warnungen)?.anzahl)
    }

    /**
     * **U-2:** vom Nutzer zurückgestellte Mitteilungen listet Android weiter (`getActiveNotifications`), auch nach dem
     * Entfernen durch Vigil. Bis 1.1.1 zählten sie dauerhaft zur Grenze („aktiv=41“, nach „Alle gelesen“ „aktiv=7“ bei
     * 2 echten) und wurden bei jeder Meldung erneut „gefaltet“ (+1). Jetzt weichen sie einmal und sind danach Geister:
     * sichtbar stehen wieder 40, die Zahl stimmt, „Alle gelesen“ lässt keine stehen.
     */
    @Test
    fun `U-2 zurueckgestellte fuellen die Grenze nicht dauerhaft, die Zahl stimmt`() {
        val android = TraegesAndroid({ uhr })
        val m = melder(android)
        repeat(40) { m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG) }
        android.ablaufen()
        android.gezeigt.keys.take(10).forEach(android::zurueckstellen)
        repeat(30) { m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG) }
        ruhe(android)
        assertEquals(Mitteilungsgrenze.HOECHSTENS, android.gezeigt.size)
        assertEquals(70 - android.meldungen(warnungen).size, android.sammel(warnungen)?.anzahl)
        assertTrue(m.aktivStand(), m.aktivStand().contains("zurückgestellt/entfernt=10"))
        assertTrue(m.aktivStand(), m.aktivStand().startsWith("aktiv=40 "))
        // „Alle gelesen“: Android listet nur noch die 10 Geister – Vigil zählt keine davon.
        m.entfernen(null)
        ruhe(android)
        assertTrue(android.gezeigt.isEmpty())
        assertTrue(m.aktivStand(), m.aktivStand().startsWith("aktiv=0 "))
    }

    /**
     * **U-2, Entscheidung:** Android verschluckt jeden Posten einer zurückgestellten Nummer bis zum Ablauf der
     * Zurückstellung. Eine Gefahr hat deshalb eine Nummer je Vorfall: die neue Gefahr derselben Sache erscheint sofort
     * (neue Nummer) und ersetzt die ältere (die zurückgestellte taucht nie wieder auf); ohne Zurückstellung bleibt es
     * bei einer Mitteilung je Sache. Warnungen behalten die Nummer je Sache (die Zurückstellung gilt weiter), eine von
     * Vigil entfernte, noch zurückgestellte Nummer wird gemieden.
     */
    @Test
    fun `U-2 eine zurueckgestellte Gefahr verschluckt keine neue Gefahr derselben Sache`() {
        val android = TraegesAndroid({ uhr })
        val m = melder(android)
        val g = ereignis(Meldestufe.GEFAHR)
        m.melden(g, Meldestufe.GEFAHR)
        android.ablaufen()
        val erste = android.meldungen(gefahr).single()
        android.zurueckstellen(erste.nummer)
        assertEquals(Meldeausgang.Gezeigt, m.melden(g, Meldestufe.GEFAHR))
        android.ablaufen()
        val neue = android.meldungen(gefahr).single()
        assertNotEquals(erste.nummer, neue.nummer)
        assertEquals(g.schluessel, neue.sache)
        // Ohne Zurückstellung: die nächste Gefahr derselben Sache ersetzt sie (eine Mitteilung je Sache).
        m.melden(g, Meldestufe.GEFAHR)
        android.ablaufen()
        assertEquals(1, android.meldungen(gefahr).count { it.sache == g.schluessel })
        // Warnung: gleiche Nummer je Sache (ersetzt) …
        val w = ereignis(Meldestufe.WARNUNG)
        m.melden(w, Meldestufe.WARNUNG)
        m.melden(w, Meldestufe.WARNUNG)
        android.ablaufen()
        val warnung = android.meldungen(warnungen).single()
        // … zurückgestellt und auf der Seite gelesen (Vigil entfernt sie, Android führt sie weiter): eine neue
        // Warnung derselben Sache meidet die Nummer und erscheint.
        android.zurueckstellen(warnung.nummer)
        assertEquals(1, m.entfernen(setOf(w.schluessel)))
        m.melden(w, Meldestufe.WARNUNG)
        android.ablaufen()
        val wieder = android.meldungen(warnungen).single()
        assertNotEquals(warnung.nummer, wieder.nummer)
        assertTrue(fehler.isEmpty())
    }

    /**
     * **I-3c (Feature-Test 2, 1.1.2):** ein vorgetäuschtes Hindernis (nur Debug-Bau) geht denselben Weg wie ein echtes:
     * ehrlicher Ausgang, Ausfall-Grund, Probe; aufgehoben zeigt die nächste Meldung wieder und hebt den Ausfall auf.
     */
    @Test
    fun `I-3c vorgetaeuscht - Kanal stumm, App aus, Grenze wie echt`() {
        val android = TraegesAndroid({ uhr })
        val m = melder(android)
        zwang = Meldezwang(Meldehindernis.KANAL_STUMM)
        assertEquals(
            Meldeausgang.NichtGezeigt("Kanal „Warnungen“ stummgeschaltet"),
            m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG),
        )
        assertEquals("Kanal „Warnungen“ stummgeschaltet", m.kanalproblem())
        // Ein anderer Kanal ist nicht betroffen.
        assertEquals(Meldeausgang.Gezeigt, m.melden(ereignis(Meldestufe.GEFAHR), Meldestufe.GEFAHR))
        zwang = Meldezwang(Meldehindernis.KANAL_STUMM, Meldekanal.GEFAHR)
        assertEquals("Kanal „Gefahr“ stummgeschaltet", m.kanalproblem())
        zwang = Meldezwang(Meldehindernis.APP_AUS)
        assertEquals(
            Meldeausgang.NichtGezeigt("Benachrichtigungen nicht erlaubt"),
            m.melden(ereignis(Meldestufe.GEFAHR), Meldestufe.GEFAHR),
        )
        assertTrue(!m.bereit())
        zwang = Meldezwang(Meldehindernis.GRENZE)
        assertEquals(
            Meldeausgang.NichtGezeigt("Grenze der Mitteilungen erreicht"),
            m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG),
        )
        val gruende = listOf(
            "Kanal „Warnungen“ stummgeschaltet", "Benachrichtigungen nicht erlaubt", "Grenze der Mitteilungen erreicht",
        )
        assertEquals(gruende, fehler)
        // Aufgehoben: die nächste Meldung wird gezeigt und hebt den Ausfall auf (erfolg).
        zwang = null
        val vorher = erfolge.size
        assertEquals(Meldeausgang.Gezeigt, m.melden(ereignis(Meldestufe.WARNUNG), Meldestufe.WARNUNG))
        assertEquals(vorher + 1, erfolge.size)
        assertEquals(null, m.kanalproblem())
        android.ablaufen()
        assertEquals(2, android.gezeigt.size)
    }

    private companion object {
        const val FAEDEN = 4
        const val JE_FADEN = 15
    }
}
