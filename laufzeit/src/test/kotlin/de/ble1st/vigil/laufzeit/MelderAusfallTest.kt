package de.ble1st.vigil.laufzeit

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Pfadumgebung
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisse
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.reaktion.Meldeausgang
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Gesundheitsablage
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.Verteiler
import de.ble1st.vigil.laufzeit.boot.Bootabgleich
import de.ble1st.vigil.laufzeit.melder.Benachrichtigungssprache
import de.ble1st.vigil.laufzeit.melder.Kanaele
import de.ble1st.vigil.laufzeit.melder.Meldehindernis
import de.ble1st.vigil.laufzeit.melder.Melder
import de.ble1st.vigil.laufzeit.melder.Meldezwang
import de.ble1st.vigil.laufzeit.takt.Abgleichlauf
import de.ble1st.vigil.laufzeit.takt.Kettenwaechter
import de.ble1st.vigil.laufzeit.waechter.Waechterbereich
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.FakeFaktenQuelle
import de.ble1st.vigil.testing.FakeGeraet
import de.ble1st.vigil.testing.FakeProtokoll
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeUhr
import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * **K-2 (Feature-Test 3, 1.1.3): der Ausfall „Benachrichtigungen“ hält, solange ein Hindernis besteht** – die ganze
 * Kette wie im Betrieb: [Melder] (träge Android-Nachbildung, vorgetäuschte Hindernisse), [Gesundheit] und ein Befund
 * wie `Ereignisse.befund` (Ausfall ⇒ Ausfall-Mitteilung, Zeile mit ehrlichem Ausgang), dazu die Probe
 * `Laufzeit.melderPruefen` (`lauf --es id MELDER`).
 *
 * Befund K-2: bei stummem Kanal „Gefahr“ hob die gleich danach gezeigte Ausfall-Mitteilung (Kanal „Warnungen“) den
 * Ausfall wieder auf – Protokoll „wieder in Ordnung“ vor jedem Ausfall, Wächterseite ohne Ausfall.
 */
@RunWith(AndroidJUnit4::class)
class MelderAusfallTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun vorbereiten() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Kanaele.anlegen(app)
    }

    /** Die Welt des Tests: Melder samt Gesundheit, Zeilen des Wächters „Benachrichtigungen“ und die Probe. */
    private class Welt(app: Application) {
        var zwang: Meldezwang? = null
        val android = TraegesAndroid({ 0L })
        val uhr = FakeUhr()
        val zeilen = mutableListOf<Waechterbefund>()
        private val ablage = object : Gesundheitsablage {
            var stand = Gesundheitsstand()

            override fun lesen(): Gesundheitsstand = stand

            override fun schreiben(stand: Gesundheitsstand): Result<Unit> {
                this.stand = stand
                return Result.success(Unit)
            }
        }
        val melder: Melder

        // Wie `Ereignisse.befund`: ein Ausfall postet die Ausfall-Mitteilung, die Zeile trägt ihren ehrlichen Ausgang.
        val gesundheit = Gesundheit(ablage, uhr) { b ->
            val a = if (b.art == Befundart.AUSFALL) runCatching { melder.ausfall(b) }.getOrNull() else null
            zeilen += Ereignisse.mitAusgang(b, a)
        }
        private var naechste = 1

        init {
            melder = Melder(
                app, Benachrichtigungssprache.KERN, { gesundheit.ausfall(Waechter.MELDER, it) },
                { gesundheit.erfolg(Waechter.MELDER) }, { zwang }, android, { _, _ -> }, { 0L },
            )
        }

        val laufzeit: Laufzeit = bauen()

        private fun bauen(): Laufzeit {
            val usb = KatalogId("usb_file_transfer")
            val geraet = FakeGeraet(zustand = mutableMapOf(usb to true))
            val soll = FakeSollSpeicher(Soll(Richtlinienwahl(stufe = null, ein = setOf(usb)), setOf(usb)))
            val pfad = Aenderungen(
                geraet, soll, FakeProtokoll(), uhr, FrischePin(uhr) { false },
                Pfadumgebung(FakeReaktionsSpeicher()) { true },
            )
            val abgleich = Abgleichlauf(
                soll, geraet, pfad, FakeFaktenQuelle(), { emptySet() }, gesundheit, {}, {}, uhr,
            )
            val kette = Kettenwaechter({ Kettenbefund.Intakt(1) }, gesundheit, {}, {}, uhr)
            val strang = VigilStrang()
            return Laufzeit(strang, Verteiler(strang) {}) {
                Ablaeufe(
                    gesundheit,
                    Taktwaechter(abgleich, kette, ruhigerDnswaechter(gesundheit, uhr)) {},
                    Bootabgleich(emptyList(), gesundheit, {}, uhr),
                    Waechterbereich(emptyList()),
                    melderBereit = melder::bereit,
                    kanalprobe = melder::kanalproblem,
                    melderProbe = melder::probe,
                )
            }
        }

        fun melden(stufe: Meldestufe): Meldeausgang {
            val e = Ereignis(
                Ereignisart.SOLL_ABWEICHUNG, 1L, 2L, "Soll-Abgleich", mapOf(IDS to "id_${naechste++}"), stufe,
            )
            return melder.melden(e, stufe)
        }

        fun mitteilen() = melder.mitteilen(Mitteilung(Meldestufe.WARNUNG, "m${naechste++}", "Neue App pausiert", "x"))

        fun berichten() = melder.berichten("Wochenbericht", "ruhig ${naechste++}", Meldeziel.WOCHENBERICHT)

        val faellt: Boolean get() = gesundheit.stand().von(Waechter.MELDER).faellt
        val ausfall: String? get() = gesundheit.stand().von(Waechter.MELDER).ausfall

        fun melderzeilen(art: Befundart) = zeilen.filter { it.quelle == Waechter.MELDER.titel && it.art == art }
    }

    private fun gefahrStumm() = Meldezwang(Meldehindernis.KANAL_STUMM, Meldekanal.GEFAHR)

    /** Der Befund K-2 wörtlich: stummer Kanal „Gefahr“ – Ausfall bleibt, kein „wieder in Ordnung“, Probe ehrlich. */
    @Test
    fun `K-2 Gefahr-Kanal stumm - Ausfall bleibt trotz gezeigter Ausfall-Mitteilung, Probe ohne wieder in Ordnung`() {
        val w = Welt(app)
        w.zwang = gefahrStumm()
        val stumm = "Kanal „Gefahr“ stummgeschaltet"
        assertEquals(Meldeausgang.NichtGezeigt(stumm), w.melden(Meldestufe.GEFAHR))
        assertTrue("Ausfall muss stehen", w.faellt)
        assertEquals(stumm, w.ausfall)
        // Die Ausfall-Mitteilung steht im Kanal „Warnungen“ (gezeigt) – und hebt den Ausfall nicht auf.
        w.android.ablaufen()
        assertTrue(w.android.gezeigt.values.any { it.art == Melder.ART_AUSFALL && it.kanal == "warnungen" })
        assertEquals(listOf(stumm), w.melderzeilen(Befundart.AUSFALL).map { it.text })
        assertTrue(w.melderzeilen(Befundart.IN_ORDNUNG).isEmpty())
        // Jede weitere Gefahr, eine Warnung und die Probe: kein Flattern, kein „wieder in Ordnung“.
        assertEquals(Meldeausgang.NichtGezeigt(stumm), w.melden(Meldestufe.GEFAHR))
        assertEquals(Meldeausgang.Gezeigt, w.melden(Meldestufe.WARNUNG))
        assertEquals("Benachrichtigungen eingeschränkt ($stumm)", w.laufzeit.melderPruefen())
        assertTrue(w.faellt)
        assertTrue(w.melderzeilen(Befundart.IN_ORDNUNG).isEmpty())
        assertEquals("Benachrichtigungen eingeschränkt: $stumm", w.melderzeilen(Befundart.AUSFALL).last().text)
        // Hindernis weg: die Probe bestätigt es – genau ein „wieder in Ordnung“.
        w.zwang = null
        assertEquals("Benachrichtigungen wieder erlaubt", w.laufzeit.melderPruefen())
        assertFalse(w.faellt)
        assertEquals(1, w.melderzeilen(Befundart.IN_ORDNUNG).size)
        assertEquals("Benachrichtigungen in Ordnung", w.laufzeit.melderPruefen())
    }

    /** Eine gezeigte Gefahr hebt den Ausfall des Gefahr-Kanals auf – die Ausfall- und Sammelmitteilungen nie. */
    @Test
    fun `K-2 nur eine gezeigte Meldung desselben Kanals hebt den Ausfall auf`() {
        val w = Welt(app)
        w.zwang = gefahrStumm()
        w.melden(Meldestufe.GEFAHR)
        w.mitteilen()
        w.berichten()
        assertTrue("Mitteilung und Bericht anderer Kanäle heben ihn nicht auf", w.faellt)
        w.zwang = null
        assertEquals(Meldeausgang.Gezeigt, w.melden(Meldestufe.GEFAHR))
        assertFalse(w.faellt)
        assertEquals(1, w.melderzeilen(Befundart.IN_ORDNUNG).size)
    }

    /**
     * Beide Kanäle stumm: die Ausfall-Mitteilung geht in den Kanal „Warnungen“ und wird dort nicht gezeigt – der
     * Ausfall nennt beide Kanäle; ein anderer Wächter vermerkt ehrlich „Mitteilung nicht angezeigt: …“ in seiner Zeile.
     */
    @Test
    fun `K-2 beide Kanaele stumm - Ausfall nennt beide, Zeile sagt, dass die Mitteilung nicht gezeigt wurde`() {
        val w = Welt(app)
        w.zwang = Meldezwang(setOf(Meldehindernis.KANAL_STUMM), setOf(Meldekanal.GEFAHR, Meldekanal.WARNUNGEN))
        val beide = "Kanal „Gefahr“ stummgeschaltet; Kanal „Warnungen“ stummgeschaltet"
        w.melden(Meldestufe.GEFAHR)
        assertTrue(w.faellt)
        assertEquals(beide, w.ausfall)
        assertEquals(listOf(beide), w.melderzeilen(Befundart.AUSFALL).map { it.text })
        w.android.ablaufen()
        assertTrue("keine Ausfall-Mitteilung – Kanal „Warnungen“ stumm", w.android.gezeigt.isEmpty())
        // Ein anderer Wächter fällt aus: seine Mitteilung kann nicht gezeigt werden – die Zeile sagt es.
        w.gesundheit.ausfall(Waechter.SOLL_ABGLEICH, "Gerät nicht lesbar")
        val soll = w.zeilen.last { it.quelle == Waechter.SOLL_ABGLEICH.titel }
        assertEquals("Gerät nicht lesbar – Mitteilung nicht angezeigt: Kanal „Warnungen“ stummgeschaltet", soll.text)
        // Nur „Gefahr“ wieder an: der Ausfall bleibt (Warnungen weiter stumm), Grund nur noch Warnungen.
        w.zwang = Meldezwang(Meldehindernis.KANAL_STUMM, Meldekanal.WARNUNGEN)
        assertEquals(Meldeausgang.Gezeigt, w.melden(Meldestufe.GEFAHR))
        assertTrue(w.faellt)
        assertTrue(w.melderzeilen(Befundart.IN_ORDNUNG).isEmpty())
        w.laufzeit.melderPruefen()
        assertTrue(w.ausfall.orEmpty(), "Kanal „Warnungen“ stummgeschaltet" in w.ausfall.orEmpty())
        assertFalse(w.ausfall.orEmpty(), "Gefahr" in w.ausfall.orEmpty())
    }

    /**
     * **Feature-Test 4 (1.1.4), §16:** derselbe Hindernis-Stand ⇒ derselbe Ausfalltext auf der Wächterseite, ob die
     * Ausfall-Mitteilung nach `lauf MELDER` gezeigt wurde (nur Kanal „Gefahr“ stumm) oder nicht (Kanal „Warnungen“
     * stumm, beide stumm). Bis 1.1.3 stand im ersten Fall „Benachrichtigungen eingeschränkt: Kanal „Gefahr“ …“, in den
     * anderen der Grund des Melders. Die Protokollzeile der Wiederholung (W-05) bleibt „Benachrichtigungen
     * eingeschränkt: …“.
     */
    @Test
    fun `Feature-Test 4 - lauf MELDER laesst den Ausfalltext beim Grund aller offenen Hindernisse`() {
        val gefahr = "Kanal „Gefahr“ stummgeschaltet"
        val warnungen = "Kanal „Warnungen“ stummgeschaltet"
        listOf(
            setOf(Meldekanal.GEFAHR) to gefahr,
            setOf(Meldekanal.WARNUNGEN) to warnungen,
            setOf(Meldekanal.GEFAHR, Meldekanal.WARNUNGEN) to "$gefahr; $warnungen",
        ).forEach { (kanaele, grund) ->
            val w = Welt(app)
            w.zwang = Meldezwang(setOf(Meldehindernis.KANAL_STUMM), kanaele)
            w.melden(if (Meldekanal.GEFAHR in kanaele) Meldestufe.GEFAHR else Meldestufe.WARNUNG)
            assertEquals(grund, w.ausfall)
            repeat(2) {
                w.laufzeit.melderPruefen()
                w.android.ablaufen()
                assertEquals(kanaele.toString(), grund, w.ausfall)
            }
            val zeile = w.melderzeilen(Befundart.AUSFALL).last().text
            assertTrue(zeile, zeile.startsWith("Benachrichtigungen eingeschränkt: "))
            assertTrue(w.melderzeilen(Befundart.IN_ORDNUNG).isEmpty())
        }
    }

    /** App aus, Grenze und „Posten gescheitert“ folgen derselben Regel (die Probe hält „Posten gescheitert“). */
    @Test
    fun `K-2 App aus, Grenze und Posten gescheitert - gleiche Regel, Probe ehrlich`() {
        val w = Welt(app)
        w.zwang = Meldezwang(Meldehindernis.GRENZE)
        w.melden(Meldestufe.WARNUNG)
        assertTrue(w.faellt)
        val grenze = "Benachrichtigungen weiter eingeschränkt (Grenze der Mitteilungen erreicht)"
        assertEquals(grenze, w.laufzeit.melderPruefen())
        assertTrue(w.faellt)
        w.zwang = Meldezwang(Meldehindernis.APP_AUS)
        assertEquals("Benachrichtigungen weiter nicht erlaubt", w.laufzeit.melderPruefen())
        w.zwang = null
        assertEquals("Benachrichtigungen wieder erlaubt", w.laufzeit.melderPruefen())
        assertFalse(w.faellt)
        // Posten gescheitert im Kanal „Gefahr“: keine Probe kann es widerlegen, eine Warnung auch nicht.
        w.android.wirft = setOf("gefahr")
        assertEquals(Meldeausgang.NichtGezeigt("Posten gescheitert: SecurityException"), w.melden(Meldestufe.GEFAHR))
        assertTrue(w.faellt)
        w.melden(Meldestufe.WARNUNG)
        assertEquals(
            "Benachrichtigungen weiter eingeschränkt (Posten gescheitert: SecurityException)",
            w.laufzeit.melderPruefen(),
        )
        assertTrue(w.faellt)
        w.android.wirft = emptySet()
        assertEquals(Meldeausgang.Gezeigt, w.melden(Meldestufe.GEFAHR))
        assertFalse(w.faellt)
        assertEquals(2, w.melderzeilen(Befundart.IN_ORDNUNG).size)
    }

    /** Ein stummer Kanal „Bericht“ ist eine Entscheidung des Nutzers – ehrlicher Ausgang, aber kein Ausfall. */
    @Test
    fun `K-2 stummer Kanal Bericht - kein Ausfall`() {
        val w = Welt(app)
        w.zwang = Meldezwang(Meldehindernis.KANAL_STUMM, Meldekanal.BERICHT)
        w.berichten()
        assertFalse(w.faellt)
        assertTrue(w.zeilen.isEmpty())
    }

    /** Eine Änderung der Welt oder ein Schritt von Vigil. */
    private enum class Schritt {
        APP_AUS,
        GEFAHR_STUMM,
        WARNUNGEN_STUMM,
        BERICHT_STUMM,
        GRENZE,
        GEFAHR_WIRFT,
        WARNUNGEN_WIRFT,
        GEFAHR,
        WARNUNG,
        MITTEILUNG,
        BERICHT,
        PROBE,
        ANDERER_AUSFALL,
    }

    /**
     * **Eigenschaft K-2:** über beliebige Folgen von Hindernissen (an/aus), Meldungen, Mitteilungen, Berichten, Proben
     * und Ausfällen anderer Wächter flattert der Ausfall nicht: „wieder in Ordnung“ nur, wenn die Welt frei von jedem
     * prüfbaren Hindernis ist und kein Kanal mehr wirft, dessen Scheitern Vigil gesehen hat; höchstens ein „wieder in
     * Ordnung“ zwischen zwei Änderungen der Welt; mit freier Welt endet der Ausfall nach Probe und je einer Meldung.
     */
    @Test
    fun `K-2 Eigenschaft - kein Flattern ueber beliebige Folgen von Meldungen und Proben`() {
        fuerAlle(Arb.list(Arb.enum<Schritt>(), 1..40), durchlaeufe = 300) { schritte ->
            val l = Lauf(Welt(app), schritte)
            schritte.forEach(l::schritt)
            // Welt frei: Probe, je eine Meldung, Probe – der Ausfall endet.
            l.welt.clear()
            l.zwang()
            listOf(Schritt.PROBE, Schritt.GEFAHR, Schritt.WARNUNG, Schritt.PROBE).forEach(l::schritt)
            assertFalse("Ausfall bleibt trotz freier Welt nach $schritte: ${l.w.ausfall}", l.w.faellt)
        }
    }

    /** Ein Durchlauf der Eigenschaft: die Welt (Hindernisse an/aus) und was Vigil davon gesehen hat. */
    private class Lauf(val w: Welt, private val schritte: List<Schritt>) {
        val welt = mutableSetOf<Schritt>()

        /** Kanäle, deren Werfen Vigil gesehen und seither nicht widerlegt hat. */
        private val gesehen = mutableSetOf<String>()
        private var rueckkehrSeitAenderung = 0

        /** Die Welt in vorgetäuschte Hindernisse und werfende Kanäle übersetzen. */
        fun zwang() {
            val h = HINDERNIS.filterKeys { it in welt }.values.toSet()
            val stumm = STUMM.filterKeys { it in welt }.values.toSet()
            val alle = if (stumm.isEmpty()) h else h + Meldehindernis.KANAL_STUMM
            w.zwang = if (alle.isEmpty()) null else Meldezwang(alle, stumm.ifEmpty { setOf(Meldekanal.WARNUNGEN) })
            w.android.wirft = WIRFT.filterKeys { it in welt }.values.toSet()
        }

        fun schritt(s: Schritt) {
            val vorher = w.melderzeilen(Befundart.IN_ORDNUNG).size
            w.android.versuche.clear()
            ausfuehren(s)
            w.android.versuche.forEach { (k, geworfen) ->
                if (geworfen) gesehen.add(k.orEmpty()) else gesehen.remove(k.orEmpty())
            }
            val neu = w.melderzeilen(Befundart.IN_ORDNUNG).size - vorher
            if (neu > 0) rueckkehr(s, neu)
            // Eine Meldung, die ein Hindernis trifft, setzt den Ausfall (bzw. lässt ihn stehen).
            val trifft = TRIFFT[s].orEmpty()
            if (welt.any { it in trifft }) assertTrue("kein Ausfall bei $welt nach $s in $schritte", w.faellt)
        }

        private fun ausfuehren(s: Schritt) {
            when (s) {
                in WELT -> {
                    if (!welt.add(s)) welt.remove(s)
                    rueckkehrSeitAenderung = 0
                    zwang()
                }
                Schritt.GEFAHR -> w.melden(Meldestufe.GEFAHR)
                Schritt.WARNUNG -> w.melden(Meldestufe.WARNUNG)
                Schritt.MITTEILUNG -> w.mitteilen()
                Schritt.BERICHT -> w.berichten()
                Schritt.PROBE -> w.laufzeit.melderPruefen()
                else -> w.gesundheit.ausfall(Waechter.SOLL_ABGLEICH, "Gerät nicht lesbar")
            }
        }

        /** „wieder in Ordnung“ nur ohne prüfbares Hindernis, ohne gesehenes Werfen, einmal je Änderung der Welt. */
        private fun rueckkehr(s: Schritt, neu: Int) {
            rueckkehrSeitAenderung += neu
            val wirftGesehen = w.android.wirft.intersect(gesehen)
            assertFalse("„wieder in Ordnung“ trotz Hindernis $welt nach $s in $schritte", welt.any { it in PRUEFBAR })
            assertTrue("„wieder in Ordnung“ trotz Werfen $wirftGesehen in $schritte", wirftGesehen.isEmpty())
            assertTrue("Flattern: $rueckkehrSeitAenderung× in $schritte", rueckkehrSeitAenderung <= 1)
        }
    }

    private companion object {
        val WELT = setOf(
            Schritt.APP_AUS, Schritt.GEFAHR_STUMM, Schritt.WARNUNGEN_STUMM, Schritt.BERICHT_STUMM, Schritt.GRENZE,
            Schritt.GEFAHR_WIRFT, Schritt.WARNUNGEN_WIRFT,
        )

        /** Hindernisse, die eine Probe sieht (ein stummer Kanal „Bericht“ ist keines). */
        val PRUEFBAR = setOf(Schritt.APP_AUS, Schritt.GEFAHR_STUMM, Schritt.WARNUNGEN_STUMM, Schritt.GRENZE)

        val HINDERNIS = mapOf(Schritt.APP_AUS to Meldehindernis.APP_AUS, Schritt.GRENZE to Meldehindernis.GRENZE)
        val STUMM = mapOf(
            Schritt.GEFAHR_STUMM to Meldekanal.GEFAHR,
            Schritt.WARNUNGEN_STUMM to Meldekanal.WARNUNGEN,
            Schritt.BERICHT_STUMM to Meldekanal.BERICHT,
        )
        val WIRFT = mapOf(Schritt.GEFAHR_WIRFT to "gefahr", Schritt.WARNUNGEN_WIRFT to "warnungen")

        /** Welche Hindernisse eine Meldung dieses Schritts treffen (App aus, Grenze, ihr Kanal stumm oder werfend). */
        private val ALLE = setOf(Schritt.APP_AUS, Schritt.GRENZE)
        val TRIFFT = mapOf(
            Schritt.GEFAHR to ALLE + Schritt.GEFAHR_STUMM + Schritt.GEFAHR_WIRFT,
            Schritt.WARNUNG to ALLE + Schritt.WARNUNGEN_STUMM + Schritt.WARNUNGEN_WIRFT,
            Schritt.MITTEILUNG to ALLE + Schritt.WARNUNGEN_STUMM + Schritt.WARNUNGEN_WIRFT,
        )
    }
}
