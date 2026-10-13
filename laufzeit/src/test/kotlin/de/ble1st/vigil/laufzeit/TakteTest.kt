package de.ble1st.vigil.laufzeit

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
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
import de.ble1st.vigil.laufzeit.takt.VigilWorker
import de.ble1st.vigil.laufzeit.takt.hatOffenenAusfall
import de.ble1st.vigil.laufzeit.waechter.Waechterbereich
import de.ble1st.vigil.testing.FakeFaktenQuelle
import de.ble1st.vigil.testing.FakeGeraet
import de.ble1st.vigil.testing.FakeProtokoll
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeUhr
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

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

/** Tut nichts – die Test-WorkManager-Konfiguration reicht ihn für jede Arbeit aus (Planen ohne echte Läufe). */
class Leerlauf(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = Result.success()
}

/** Ein [VigilWorker], dessen Aufgabe und Frist der Test steuert (Befund 5). */
class ProbeLauf(context: Context, params: WorkerParameters) : VigilWorker(context, params) {
    override val name: String = "Probe"

    override val fristMs: Long = 150L

    override fun lauf(l: Laufzeit): String = aufgabe()

    companion object {
        @Volatile
        var aufgabe: () -> String = { "ok" }
    }
}

/**
 * V-10: Der periodische 6-h-Takt ist **nie** expedited (WorkManager lehnt es im `build()` ab); bei offenem
 * Wächter-Ausfall läuft stattdessen eine zusätzliche beschleunigte Einmal-Arbeit. Die Planen-Tests führen das echte
 * `build()` und `enqueue` gegen den WorkManager-Testhelfer aus (kein reiner Policy-Test).
 */
@RunWith(AndroidJUnit4::class)
@Config(application = TakteWirt::class)
class TakteTest {
    private val app = ApplicationProvider.getApplicationContext<TakteWirt>()

    @Before
    fun workManager() {
        val konfiguration = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = Leerlauf(appContext, workerParameters)
            })
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, konfiguration)
    }

    private fun eintraege(name: String) = WorkManager.getInstance(app).getWorkInfosForUniqueWork(name).get()

    @Test
    fun `PeriodicWorkRequest kann nie expedited sein - Plattformvertrag, den planen respektieren muss`() {
        val b = PeriodicWorkRequestBuilder<Leerlauf>(6, TimeUnit.HOURS)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        assertThrows(IllegalArgumentException::class.java) { b.build() }
    }

    @Test
    fun `planen ohne Ausfall - drei Takte echt gebaut und eingereiht, keine beschleunigte Arbeit`() {
        val p = Takte.planung(app) { false }
        assertTrue(p.text, p.ok)
        listOf(Takte.SECHS_STUNDEN, Takte.TAG, Takte.WOCHE).forEach { assertEquals(it, 1, eintraege(it).size) }
        assertTrue(eintraege(Takte.SECHS_STUNDEN_SCHNELL).isEmpty())
        // Idempotent: noch einmal planen verdoppelt nichts.
        assertTrue(Takte.planung(app) { false }.ok)
        assertEquals(1, eintraege(Takte.SECHS_STUNDEN).size)
    }

    @Test
    fun `planen mit offenem Ausfall - Takt bleibt periodisch, zusaetzlich expedited Einmal-Arbeit, wirft nie`() {
        val text = Takte.planen(app) { true }
        assertTrue(text, text.startsWith("Takte geplant"))
        assertTrue(text, text.contains("beschleunigt"))
        listOf(Takte.SECHS_STUNDEN, Takte.TAG, Takte.WOCHE, Takte.SECHS_STUNDEN_SCHNELL)
            .forEach { assertEquals(it, 1, eintraege(it).size) }
        // Nochmals planen wirft nie und lässt die Einmal-Arbeit unter ihrem Namen bestehen (KEEP; eine bereits
        // abgeschlossene bleibt im Testhelfer sichtbar, deshalb nur „vorhanden“).
        assertTrue(Takte.planung(app) { true }.ok)
        assertTrue(eintraege(Takte.SECHS_STUNDEN_SCHNELL).isNotEmpty())
    }

    @Test
    fun `planen wirft nie - auch nicht, wenn die Ausfall-Abfrage wirft`() {
        val text = Takte.planen(app) { error("Gesundheit nicht lesbar") }
        assertTrue(text, text.startsWith("Takte geplant"))
        assertTrue(eintraege(Takte.SECHS_STUNDEN_SCHNELL).isEmpty())
    }

    private fun probe(versuch: Int) = TestListenableWorkerBuilder<ProbeLauf>(app).setRunAttemptCount(versuch).build()

    @Test
    fun `Worker - Erfolg success, Ausnahme failure ohne Retry-Schleife (Befund 5)`() = runBlocking {
        ProbeLauf.aufgabe = { "ok" }
        assertEquals(ListenableWorker.Result.success(), probe(0).doWork())
        ProbeLauf.aufgabe = { error("kaputt") }
        assertEquals(ListenableWorker.Result.failure(), probe(0).doWork())
    }

    @Test
    fun `Worker - Fristablauf wird begrenzt wiederholt, dann failure (Befund 5)`() = runBlocking {
        ProbeLauf.aufgabe = {
            Thread.sleep(600)
            "spaet"
        }
        assertEquals(ListenableWorker.Result.retry(), probe(0).doWork())
        assertEquals(ListenableWorker.Result.retry(), probe(1).doWork())
        assertEquals(ListenableWorker.Result.failure(), probe(2).doWork())
    }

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
