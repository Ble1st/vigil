package de.ble1st.vigil.laufzeit

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Laufzeitumgebung
import de.ble1st.vigil.kern.aenderung.Pfadumgebung
import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Automatiklage
import de.ble1st.vigil.kern.automatik.Eingang
import de.ble1st.vigil.kern.automatik.Sperrautomaten
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.reaktion.Neustartentscheidung
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.alarm.Alarmplaner
import de.ble1st.vigil.laufzeit.automatik.AutomatikAusfuehrer
import de.ble1st.vigil.laufzeit.automatik.Automatikumgebung
import de.ble1st.vigil.laufzeit.automatik.Lagequelle
import de.ble1st.vigil.testing.FakeBesitzablage
import de.ble1st.vigil.testing.FakeFaktenQuelle
import de.ble1st.vigil.testing.FakeGeraet
import de.ble1st.vigil.testing.FakeLaufzeitgeraet
import de.ble1st.vigil.testing.FakeProtokoll
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeTerminablage
import de.ble1st.vigil.testing.FakeUhr
import de.ble1st.vigil.testing.FakeZubehoerablage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Bugfind N10: eine **Verweigerung** der Laufzeitwirkung (geplanter Schutz, z. B. Selbsttest nicht
 * bestanden oder Notfall-Sperre) zählt nicht als Wächter-Ausfall; ein Abbruch schon.
 */
@RunWith(AndroidJUnit4::class)
class AutomatikAusfuehrerTest {
    private val uhr = FakeUhr()
    private val ablage = Ablage()
    private val gesundheit = Gesundheit(ablage, uhr) {}
    private val besitz = FakeBesitzablage()
    private val laufzeitgeraet = FakeLaufzeitgeraet()

    private fun ausfuehrer(selbsttest: Boolean, besitzSchreibt: Boolean = true): AutomatikAusfuehrer {
        besitz.schreibenScheitert = !besitzSchreibt
        return AutomatikAusfuehrer(
            Automatikumgebung(
                aenderungen = Aenderungen(
                    FakeGeraet(), FakeSollSpeicher(), FakeProtokoll(), uhr, FrischePin(uhr) { false },
                    Pfadumgebung(FakeReaktionsSpeicher()) { selbsttest },
                    laufzeit = Laufzeitumgebung(laufzeitgeraet, besitz),
                ),
                fakten = FakeFaktenQuelle(),
                automatikNeustart = { Neustartentscheidung.ANRUF },
                ereignis = {},
                befund = {},
                gesundheit = gesundheit,
                alarme = object : Alarmplaner {
                    override fun planen(art: Alarmart, zeitpunktMs: Long): Result<Unit> = Result.success(Unit)
                    override fun loeschen(art: Alarmart): Result<Unit> = Result.success(Unit)
                    override fun geplant(art: Alarmart): Boolean = false
                },
                termine = FakeTerminablage(),
                zubehoer = FakeZubehoerablage(),
                besitz = besitz,
                lage = Lagequelle(
                    soll = { setOf(Sperrautomaten.USB_AUTOSPERRE_ID) },
                    gesperrt = { true },
                    afu = { true },
                    anruf = { false },
                    boot = { 1L },
                    werte = { Einstellwerte() },
                    usbAbschaltbar = { null },
                    verbunden = { emptyList() },
                    naechsterTaeglich = { _, _ -> 0L },
                ),
                uhr = uhr,
                warten = { _, a -> a() },
            ),
        )
    }

    private fun lage() = Automatiklage(
        soll = setOf(Sperrautomaten.USB_AUTOSPERRE_ID),
        gesperrt = true,
        afu = true,
        anruf = false,
        laufMs = uhr.lauf,
        wandMs = uhr.wand,
        boot = 1L,
    )

    private fun usbAutosperre() = ablage.stand.von(Waechter.USB_AUTOSPERRE)

    @Test
    fun `Verweigerte Laufzeitwirkung ist kein Ausfall (Bugfind N10)`() {
        // Selbsttest nicht bestanden ⇒ die Verschärfung wird verweigert (geplanter Schutz).
        val a = ausfuehrer(selbsttest = false)
        val texte = a.verarbeiten(Eingang.BildschirmAus, lage())
        assertTrue("$texte", texte.any { it.contains("VERWEIGERT") })
        assertFalse("Verweigerung zaehlt nicht als Ausfall", usbAutosperre().faellt)
        assertNull(usbAutosperre().ausfall)
    }

    @Test
    fun `Ausgefuehrte Laufzeitwirkung ist gesund, Abbruch ist Ausfall (Kontrolle N10)`() {
        val a = ausfuehrer(selbsttest = true)
        val texte = a.verarbeiten(Eingang.BildschirmAus, lage())
        assertTrue("$texte", texte.any { it.contains("AUSGEFUEHRT") })
        assertFalse(usbAutosperre().faellt)
        assertNull(usbAutosperre().ausfall)
        // Besitzliste nicht schreibbar ⇒ Abbruch ⇒ Ausfall.
        val b = ausfuehrer(selbsttest = true, besitzSchreibt = false)
        b.verarbeiten(Eingang.BildschirmAus, lage())
        assertTrue(usbAutosperre().faellt)
        assertTrue(usbAutosperre().ausfall.orEmpty().contains("Besitzliste"))
    }
}
