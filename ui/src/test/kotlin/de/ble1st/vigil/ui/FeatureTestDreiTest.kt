package de.ble1st.vigil.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.bericht.Berichtsformen
import de.ble1st.vigil.kern.bericht.Wochenbericht
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignisse
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Lesemarke
import de.ble1st.vigil.kern.reaktion.Meldeausgang
import de.ble1st.vigil.kern.reaktion.Neustartmarke
import de.ble1st.vigil.kern.waechter.Bootlage
import de.ble1st.vigil.kern.waechter.BootspurBewerter
import de.ble1st.vigil.kern.waechter.Bootspurstand
import de.ble1st.vigil.kern.waechter.Gesundheitseintrag
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Rechtenamen
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.gemeinsam.Kernaltform
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Rechtetexte
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.waechter.MeldungenViewModel
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

private fun ressourcen(sprache: Locale): Resources =
    Kontext.createConfigurationContext(Configuration(Kontext.resources.configuration).apply { setLocale(sprache) })
        .resources

/** Englische Anzeige eines deutschen Kern-Texts (wie `kernText` in englischer Oberfläche). */
private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

/** Deutsche Anzeige eines Kern-Texts (wie `kernText` in deutscher Oberfläche: nur die Altform umgeschrieben). */
private fun deutsch(t: String): String = Kernaltform.umschreiben(t)

/** Muster eines rohen Namens (Android-Einstellung, Enum, Kennung). */
private val ROH = Regex("[A-Z]{2,}_[A-Z_]+")

/**
 * **K-1 (Schutztest): bewusst erlaubte Kennungen in Wochenbericht-Zeilen** – je Kennung der Grund. Alles andere, was
 * wie ein roher Name aussieht (`[A-Z]{2,}_[A-Z_]+`), macht den Test rot.
 */
private val ERLAUBT: Map<String, String> = mapOf(
    // Prüfcodes der Prüfstelle (L1…L6) stehen wörtlich im Export und in `tools/protokoll-pruefen.sh` – eine Kennung,
    // die der Nutzer mit dem Handbuch nachschlägt (CHANGELOG 1.1.2, „bewusst geblieben“).
    "KRITISCHES_PAKET" to "Prüfcode L3_KRITISCHES_PAKET",
    // Ein Recht späterer Android-Versionen ohne Eintrag in `Rechtenamen` bleibt beim Kurznamen (lieber die Kennung als
    // ein falscher Name); die Probe steht unten in UNBEKANNT.
    "BODY_SENSORS_WRIST_TEMPERATURE" to "unbekanntes Recht (Android 16), kein Name hinterlegt",
)

/** Ein Recht ohne Namen in [Rechtenamen] (Probe für [ERLAUBT]). */
private const val UNBEKANNT = "BODY_SENSORS_WRIST_TEMPERATURE"

/**
 * **K-1…K-3 (Feature-Test 3, 1.1.3): Anzeige ohne rohe Namen.**
 *
 * K-1: der deutsche Wochenbericht zeigte „Neustart BOOT_COUNT 26 → 27: sauber heruntergefahren“ und „Rechte entzogen:
 * … (CAMERA, POST_NOTIFICATIONS, RECORD_AUDIO)“. K-3: die Ausfalltexte nannten die Kanal-ID („channel warnungen
 * muted“). Jetzt tragen schon die Kern-Texte die Namen („Neustart (Startzähler 26 → 27): …“, „Kamera“, „Kanal
 * „Warnungen“ …“); ältere Zeilen schreibt die Anzeige in beiden Sprachen um ([Kernaltform]).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class FeatureTestDreiTest {
    @Test
    fun `K-3 Kanal mit Anzeigenamen - Ausfall, Probe und Altform in beiden Sprachen`() {
        val faelle = listOf(
            "Kanal „Warnungen“ stummgeschaltet" to "channel “Warnings” muted",
            "Kanal „Gefahr“ stummgeschaltet" to "channel “Danger” muted",
            "Kanal „Bericht“ stummgeschaltet" to "channel “Report” muted",
            "Kanal „Gefahr“ fehlt" to "channel “Danger” missing",
            "Kanal „Warnungen“ herabgestuft" to "channel “Warnings” downgraded",
            "Benachrichtigungen eingeschränkt: Kanal „Gefahr“ stummgeschaltet, Kanal „Warnungen“ herabgestuft" to
                "Notifications restricted: channel “Danger” muted, channel “Warnings” downgraded",
            "Kanal „Gefahr“ stummgeschaltet; Kanal „Warnungen“ stummgeschaltet" to
                "channel “Danger” muted; channel “Warnings” muted",
            "Gerät nicht lesbar – Mitteilung nicht angezeigt: Kanal „Warnungen“ stummgeschaltet" to
                "Device not readable – notification not shown: channel “Warnings” muted",
        )
        faelle.forEach { (kern, en) ->
            assertEquals(kern, en, englisch(kern))
            assertEquals(kern, deutsch(kern))
        }
        // Altform (bis 1.1.2 mit der Kanal-ID): beide Sprachen mit dem Namen.
        Meldekanal.entries.forEach { k ->
            val alt = "Kanal ${k.id} stummgeschaltet"
            assertEquals("${k.inText} stummgeschaltet", deutsch(alt))
            assertFalse(englisch(alt), k.id in englisch(alt))
        }
        assertEquals(
            "Benachrichtigungen eingeschränkt: Kanal „Gefahr“ stummgeschaltet",
            deutsch("Benachrichtigungen eingeschränkt: Kanal gefahr stummgeschaltet"),
        )
        assertEquals(
            "Notifications restricted: channel “Warnings” muted",
            englisch("Benachrichtigungen eingeschränkt: Kanal warnungen stummgeschaltet"),
        )
        // Der Zusatz der Ausfall-Zeile entsteht nur, wenn der Grund nicht schon im Text steht.
        val b = Waechterbefund(Waechter.MELDER.titel, Befundart.AUSFALL, "Kanal „Warnungen“ stummgeschaltet", 1, 1)
        val warnungen = Meldeausgang.NichtGezeigt("Kanal „Warnungen“ stummgeschaltet")
        assertEquals(b, Ereignisse.mitAusgang(b, warnungen))
        assertEquals(b, Ereignisse.mitAusgang(b, Meldeausgang.Gezeigt))
        val soll = b.copy(quelle = Waechter.SOLL_ABGLEICH.titel, text = "Gerät nicht lesbar")
        assertEquals(
            "Gerät nicht lesbar – Mitteilung nicht angezeigt: Kanal „Warnungen“ stummgeschaltet",
            Ereignisse.mitAusgang(soll, warnungen).text,
        )
    }

    @Test
    fun `K-1 Startzaehler statt BOOT_COUNT - neue Zeilen und Altform in beiden Sprachen`() {
        val neu = BootspurBewerter.bewerten(
            Bootspurstand(gesehen = 26L, sauber = 26L),
            Bootlage(27L, sicherJetzt = false, sicherGesperrt = false, vigilNeustart = null, gegenprobe = null, 1L),
        ).zeile
        assertEquals("Neustart (Startzähler 26 → 27): sauber heruntergefahren", neu)
        val faelle = listOf(
            "Neustart BOOT_COUNT 26 → 27: sauber heruntergefahren" to (
                "Neustart (Startzähler 26 → 27): sauber heruntergefahren" to
                    "Restart (boot count 26 → 27): shut down cleanly"
                ),
            "Grundlinie gesetzt: BOOT_COUNT 7" to ("Grundlinie gesetzt: Startzähler 7" to "Baseline set: boot count 7"),
            "BOOT_COUNT nicht lesbar" to ("Startzähler nicht lesbar" to "Boot count not readable"),
        )
        faelle.forEach { (alt, erwartet) ->
            val (de, en) = erwartet
            assertEquals(de, deutsch(alt))
            assertEquals(de, deutsch(de))
            assertEquals(en, englisch(alt))
            assertEquals(en, englisch(de))
        }
        // Wochenbericht „Hinweise der Woche“ (gespeichert wie bis 1.1.2): beide Sprachen ohne rohen Namen.
        val zeile = "Boot-Spur (Zustand): Neustart BOOT_COUNT 26 → 27: sauber heruntergefahren"
        assertEquals(
            "Boot-Spur (Zustand): Neustart (Startzähler 26 → 27): sauber heruntergefahren",
            Berichttexte.zeile(zeile, Berichtsformen.HINWEISE, ::deutsch),
        )
        assertEquals(
            "Boot trace (state): Restart (boot count 26 → 27): shut down cleanly",
            Berichttexte.zeile(zeile, Berichtsformen.HINWEISE, ::englisch),
        )
        val vigil = BootspurBewerter.bewerten(
            Bootspurstand(gesehen = 3L),
            Bootlage(4L, false, false, Neustartmarke(3L, 1L, "Reaktion Fehlversuche über der Schwelle"), null, 1L),
        ).zeile.orEmpty()
        assertEquals(
            "Restart (boot count 3 → 4): caused by Vigil (reaction Failed attempts above the threshold)",
            englisch(vigil),
        )
    }

    @Test
    fun `K-1 Rechte mit Namen - jeder Name hat eine Ressource, Altform umgeschrieben, unbekannt bleibt Kennung`() {
        val de = ressourcen(Locale.GERMAN)
        val en = ressourcen(Locale.ENGLISH)
        Rechtenamen.NAMEN.forEach { (kurz, name) ->
            val res = checkNotNull(Rechtetexte.res(kurz)) { "keine Ressource für $kurz" }
            assertEquals(kurz, name, de.getString(res))
            assertFalse(kurz, ROH.containsMatchIn(en.getString(res)))
            assertEquals(kurz, "Permissions revoked: p (${en.getString(res)})", englisch("Rechte entzogen: p ($name)"))
        }
        val alt = "Rechte entzogen: de.ble1st.vigil.testapp.lauscher (CAMERA, POST_NOTIFICATIONS, RECORD_AUDIO)"
        assertEquals(
            "Rechte entzogen: de.ble1st.vigil.testapp.lauscher (Kamera, Benachrichtigungen, Mikrofon)",
            deutsch(alt),
        )
        assertEquals(
            "Permissions revoked: de.ble1st.vigil.testapp.lauscher (Camera, Notifications, Microphone)",
            englisch(alt),
        )
        assertEquals("Rechte entzogen: p ($UNBEKANNT)", deutsch("Rechte entzogen: p ($UNBEKANNT)"))
        assertEquals("Rechte entzogen: p (2 Rechte)", deutsch("Rechte entzogen: p (2 Rechte)"))
        val mitteilung = "Vigil hat der auffälligen App „Taschenlampe“ gefährliche Rechte entzogen bzw. gesperrt " +
            "(Kamera, Mikrofon)."
        assertEquals(
            "Vigil revoked or blocked dangerous permissions of the suspicious app “Taschenlampe” (Camera, Microphone).",
            englisch(mitteilung),
        )
        val ruf = "Rufumleitung nicht lesbar (Recht READ_PHONE_STATE?)"
        assertEquals("Rufumleitung nicht lesbar (Recht „Telefonstatus lesen“ fehlt?)", deutsch(ruf))
        assertEquals("Call forwarding not readable (permission “Read phone status” missing?)", englisch(ruf))
    }

    @Test
    fun `Beobachtung Kiosk aus - Wachhund-Zeile als Information, Ausfaelle unveraendert`() {
        val alt = "Wachhund: 3 Prozessstarts in 60 s"
        val neu = "Wachhund: 3 Prozessstarts in 60 s bei ausgeschaltetem Kiosk – nur zur Information, nichts ausgelöst"
        assertEquals(neu, deutsch(alt))
        assertEquals(neu, deutsch(neu))
        val en = "Watchdog: 3 process start(s) in 60 s with the kiosk off – for information only, nothing triggered"
        assertEquals(en, englisch(alt))
        assertEquals(en, englisch(neu))
        val aktiv = "Wachhund: 3 Prozessstarts in 60 s bei aktivem Kiosk"
        assertEquals(aktiv, deutsch(aktiv))
    }

    /**
     * **K-1 Schutztest:** jede Zustands- und Ausfallzeile der Erzeuger (Quelltexte samt Laufzeit- und App-Erzeugern,
     * getriebene Boot-Spur, Berechtigungs-Wächter, Melder) und die Altformen bis 1.1.2 im Wochenbericht – in beiden
     * Sprachen kein roher Name außer den bewusst erlaubten Kennungen ([ERLAUBT]).
     */
    @Test
    fun `K-1 Schutztest - Wochenbericht beider Sprachen nur mit erlaubten Kennungen`() {
        val alt = listOf(
            "Neustart BOOT_COUNT 26 → 27: sauber heruntergefahren", "Grundlinie gesetzt: BOOT_COUNT 1",
            "Rechte entzogen: de.ble1st.vigil.testapp.lauscher (CAMERA, POST_NOTIFICATIONS, RECORD_AUDIO)",
            "Rechte entzogen: p (${Rechtenamen.NAMEN.keys.take(3).joinToString()})",
            "Kanal warnungen stummgeschaltet", "Benachrichtigungen eingeschränkt: Kanal gefahr stummgeschaltet",
            "Rufumleitung nicht lesbar (Recht READ_PHONE_STATE?)", "Wachhund: 3 Prozessstarts in 60 s",
            "Rechte entzogen: p ($UNBEKANNT)", "Rechte nicht entzogen: p – [L3_KRITISCHES_PAKET]",
        )
        val boot = listOf(null, "Reaktion Fehlversuche über der Schwelle").map { anlass ->
            BootspurBewerter.bewerten(
                Bootspurstand(gesehen = 3L),
                Bootlage(4L, false, false, anlass?.let { Neustartmarke(3L, 1L, it) }, null, 1L),
            ).zeile.orEmpty()
        }
        val rechte = Rechtenamen.NAMEN.keys.chunked(3).map { k ->
            "Rechte entzogen: p (${k.map(Rechtenamen::von).joinToString()})"
        }
        val melder = Meldekanal.entries.flatMap { k ->
            listOf("stummgeschaltet", "fehlt", "herabgestuft").map { "${k.inText} $it" }
        }
        val texte = (Erzeugerproben.zustaende() + alt + boot + rechte + melder).distinct()
        val zustaende = texte.map { Waechterbefund(Waechter.BOOT_SPUR.titel, Befundart.ZUSTAND, it, 1L, 1L) }
        val ausfaelle = (alt + melder).map { Waechterbefund(Waechter.MELDER.titel, Befundart.AUSFALL, it, 1L, 1L) }
        val b = Wochenbericht(
            vonWandMs = 0, bisWandMs = 7 * 86_400_000L, zeilen = 181, jeTyp = emptyMap(), jeArt = emptyMap(),
            jeStufe = mapOf(Meldestufe.WARNUNG to 1), unlesbar = 0, zusammengefasst = 0, hinweise = emptyList(),
            exportAlterTage = 1, ausfaelle = ausfaelle, zustaende = zustaende, kette = Kettenbefund.Intakt(181),
            stufe = Stufe.FESTUNG.anzeigename,
        )
        val zeilen = Berichtsformen.aus(b, vonHand = true).abschnitte.flatMap { a -> a.zeilen.map { a.titel to it } }
        assertTrue(zeilen.size > texte.size / 2)
        val roh = zeilen.flatMap { (abschnitt, z) ->
            listOf(Berichttexte.zeile(z, abschnitt, ::deutsch), Berichttexte.zeile(z, abschnitt, ::englisch))
                .flatMap { t -> ROH.findAll(t).map { it.value to t }.toList() }
        }.filter { (wert, _) -> wert !in ERLAUBT }
        val liste = roh.distinct().joinToString("\n") { "${it.first} in „${it.second}“" }
        assertTrue("${roh.size} rohe Namen:\n$liste", roh.isEmpty())
        // Die erlaubten Kennungen kommen wirklich vor – sonst prüfte der Test die Ausnahmen nicht.
        val alle = zeilen.joinToString("\n") { (a, z) -> Berichttexte.zeile(z, a, ::englisch) }
        ERLAUBT.keys.forEach { assertTrue("Ausnahme $it nicht geprüft", it in alle) }
    }
}

/**
 * **K-3 (Feature-Test 3, 1.1.3), die Wächterseite selbst:** „Benachrichtigungen“ mit Ausfall (gespeichert noch mit der
 * Kanal-ID wie bis 1.1.2) und den letzten Ereignissen – deutsch „Kanal „Warnungen“ stummgeschaltet“, englisch „channel
 * “Warnings” muted“; nirgends die Kanal-ID.
 */
@RunWith(RobolectricTestRunner::class)
class FeatureTestDreiSeitenTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun seite(): List<String> {
        val zeile = Beispielprotokoll.zeile(
            1, Eintragstyp.WAECHTER,
            Eintraege.json.encodeToString(
                Waechterbefund.serializer(),
                Waechterbefund(
                    Waechter.MELDER.titel, Befundart.AUSFALL,
                    "Benachrichtigungen eingeschränkt: Kanal warnungen stummgeschaltet", 1L, 1L,
                ),
            ),
        )
        val gesundheit = Gesundheitsstand(
            M4Beispiele.waechter.gesundheit.je +
                (Waechter.MELDER.name to Gesundheitseintrag(1L, 1L, "Kanal gefahr stummgeschaltet", 1L)),
        )
        val lage = M4Beispiele.waechter.copy(gesundheit = gesundheit)
        val z = WaechterZustand(lage, gelesen = true, zeilen = listOf(zeile))
        regel.setContent { VigilTheme(dunkel = false) { WaechterDetailInhalt(z, Waechter.MELDER.name, {}, {}, {}) } }
        regel.waitForIdle()
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    @Test
    @Config(qualifiers = "de-w411dp-h4000dp-xhdpi")
    fun `deutsch - Kanal mit Namen, auch aus gespeicherten Zeilen`() {
        val t = seite()
        assertTrue(t.toString(), t.any { "Kanal „Gefahr“ stummgeschaltet" in it })
        assertTrue(t.toString(), t.any { "Kanal „Warnungen“ stummgeschaltet" in it })
        assertTrue(t.toString(), t.none { "Kanal gefahr" in it || "Kanal warnungen" in it })
    }

    @Test
    @Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
    fun `englisch - Kanal mit Namen wie in den App-Einstellungen`() {
        val t = seite()
        assertTrue(t.toString(), t.any { "channel “Danger” muted" in it })
        assertTrue(t.toString(), t.any { "channel “Warnings” muted" in it })
        assertTrue(t.toString(), t.none { "gefahr" in it || "warnungen" in it })
    }
}

/**
 * **Beobachtung Feature-Test 3 (1.1.3): „Alle gelesen“ und neue Meldungen.** Einmal zeigte die Seite „Meldungen“ eine
 * neue Meldung als gelesen (kein Knopf „Alle gelesen“). Ursache: die Marken hingen nur an der Laufnummer – nach
 * „Protokoll löschen“ (im Feature-Test 1) beginnt die Kette wieder bei #1, eine neue Meldung #607 traf die Marke einer
 * alten #607. Jetzt trägt jede Marke die Zeit ihrer Zeile ([Lesemarke]). Dazu: ein Lesen, das während „Alle gelesen“
 * läuft, nimmt die neuen Marken nicht zurück (Vereinigung).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FeatureTestDreiMeldungenTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private fun ui() = TestOberflaeche().apply { zeilen = M4Beispiele.zeilen }

    @Test
    fun `Marke einer frueheren Kette trifft eine neue Meldung mit derselben Laufnummer nicht`() {
        val ui = ui()
        val m = checkNotNull(MeldungenViewModel(ui).also { it.laden() }.stand.value.meldungen)
        // Marken aus einer gelöschten Kette: gleiche Laufnummern, andere Zeiten.
        ui.marken = m.map { Lesemarke(it.n, it.wandMs - 86_400_000L) }.toSet()
        val vm = MeldungenViewModel(ui).also { it.laden() }
        assertEquals(m.size, vm.stand.value.ungelesen)
        vm.alleGelesen()
        assertEquals(0, vm.stand.value.ungelesen)
        assertTrue(m.all { it.marke in ui.marken })
    }

    @Test
    fun `Alle gelesen waehrend des Lesens - keine Marke geht verloren`() {
        val ui = ui()
        val vm = MeldungenViewModel(ui).also { it.laden() }
        assertEquals(3, vm.stand.value.ungelesen)
        // Eine neue Protokollzeile stößt das Lesen an; es hält an, nachdem es den alten Stand gelesen hat.
        val warten = CompletableDeferred<Unit>()
        ui.gelesenWarten = warten
        vm.laden()
        vm.alleGelesen()
        assertEquals(0, vm.stand.value.ungelesen)
        warten.complete(Unit)
        assertEquals("das Lesen nahm die Marken nicht zurück", 0, vm.stand.value.ungelesen)
    }
}
