package de.ble1st.vigil.laufzeit

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.OutOfQuotaPolicy
import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Pfadumgebung
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Gesundheitsablage
import de.ble1st.vigil.kern.waechter.Gesundheitseintrag
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.Verteiler
import de.ble1st.vigil.laufzeit.boot.Bootabgleich
import de.ble1st.vigil.laufzeit.takt.Abgleichlauf
import de.ble1st.vigil.laufzeit.takt.Kettenwaechter
import de.ble1st.vigil.laufzeit.takt.Takte
import de.ble1st.vigil.laufzeit.takt.hatOffenenAusfall
import de.ble1st.vigil.laufzeit.waechter.Waechterbereich
import de.ble1st.vigil.testing.FakeFaktenQuelle
import de.ble1st.vigil.testing.FakeGeraet
import de.ble1st.vigil.testing.FakeProtokoll
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeUhr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Gesundheitsablage, deren Stand der Test setzt (wie in `TakteUndBootTest`). */
class Ablage(var stand: Gesundheitsstand = Gesundheitsstand()) : Gesundheitsablage {
    override fun lesen(): Gesundheitsstand = stand

    override fun schreiben(stand: Gesundheitsstand): Result<Unit> {
        this.stand = stand
        return Result.success(Unit)
    }
}

/** Application mit einer Laufzeit, deren Wächter-Gesundheit der Test steuert (V-10). */
class TakteWirt : Application(), LaufzeitWirt {
    val ablage = Ablage()
    private val uhr = FakeUhr()

    override val laufzeit: Laufzeit by lazy {
        val gesundheit = Gesundheit(ablage, uhr) {}
        val strang = VigilStrang()
        Laufzeit(strang, Verteiler(strang) { }) {
            Ablaeufe(
                gesundheit,
                Taktwaechter(
                    abgleich(gesundheit),
                    Kettenwaechter({ Kettenbefund.Intakt(0) }, gesundheit, {}, {}, uhr),
                    ruhigerDnswaechter(gesundheit, uhr),
                    {},
                ),
                Bootabgleich(emptyList(), gesundheit, {}, uhr),
                Waechterbereich(emptyList()),
            )
        }
    }

    private fun abgleich(gesundheit: Gesundheit): Abgleichlauf {
        val soll = FakeSollSpeicher(Soll.LEER)
        val geraet = FakeGeraet()
        val pfad = Aenderungen(
            geraet, soll, FakeProtokoll(), uhr, FrischePin(uhr) { false },
            Pfadumgebung(FakeReaktionsSpeicher()) { true },
        )
        return Abgleichlauf(soll, geraet, pfad, FakeFaktenQuelle(), { emptySet() }, gesundheit, {}, {}, uhr)
    }
}

/** Application, deren Laufzeit-Abläufe sich nicht bauen lassen (V-10: nicht lesbar ⇒ nie beschleunigt). */
class KaputterWirt : Application(), LaufzeitWirt {
    override val laufzeit: Laufzeit by lazy {
        Laufzeit(VigilStrang(), Verteiler({ it() }) { }) { error("im Takte-Test nicht gebraucht") }
    }
}

/**
 * V-10: Der 6-h-Takt darf `setExpedited` **nur setzen, wenn ein Wächter-Ausfall offen ist** (Quota-Schonung;
 * nie dauerhaft expedited). `planen` selbst initialisiert WorkManager nicht – das prüft der Emulatortest.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = TakteWirt::class)
class TakteTest {
    private val app = ApplicationProvider.getApplicationContext<TakteWirt>()

    @Test
    fun `sechsStundenPolicy - expedited nur bei offenem Ausfall, sonst keine Markierung`() {
        assertEquals(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST, Takte.sechsStundenPolicy(true))
        assertNull(Takte.sechsStundenPolicy(false))
    }

    @Test
    fun `hatOffenenAusfall - true erst mit Ausfall, false ohne und nach Erfolg`() {
        val ablage = Ablage()
        val gesundheit = Gesundheit(ablage, FakeUhr()) {}
        assertFalse(gesundheit.hatOffenenAusfall())
        ablage.stand = Gesundheitsstand(
            mapOf(Waechter.SOLL_ABGLEICH.name to Gesundheitseintrag(ausfall = "nicht lesbar")),
        )
        assertTrue(gesundheit.hatOffenenAusfall())
        ablage.stand = Gesundheitsstand(
            mapOf(Waechter.SOLL_ABGLEICH.name to Gesundheitseintrag(letzterErfolgWandMs = 1L)),
        )
        assertFalse(gesundheit.hatOffenenAusfall())
    }

    @Test
    fun `ausfallOffen liest die Gesundheit der Application`() {
        assertFalse(Takte.ausfallOffen(app))
        app.ablage.stand = Gesundheitsstand(mapOf(Waechter.MELDER.name to Gesundheitseintrag(ausfall = "kein Recht")))
        assertTrue(Takte.ausfallOffen(app))
    }
}

/** Ohne `LaufzeitWirt` (Standard-Application) ⇒ nie beschleunigt. */
@RunWith(AndroidJUnit4::class)
class TakteOhneWirtTest {
    @Test
    fun `ausfallOffen - ohne LaufzeitWirt false`() {
        val fremd = ApplicationProvider.getApplicationContext<Application>()
        assertFalse(Takte.ausfallOffen(fremd))
    }
}

/** Die Abläufe lassen sich nicht bauen ⇒ nie beschleunigt (der sichere Default). */
@RunWith(AndroidJUnit4::class)
@Config(application = KaputterWirt::class)
class TakteKaputterWirtTest {
    @Test
    fun `ausfallOffen - mit kaputten Ablaeufen false`() {
        val wirt = ApplicationProvider.getApplicationContext<KaputterWirt>()
        assertFalse(Takte.ausfallOffen(wirt))
    }
}
