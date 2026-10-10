package de.ble1st.vigil.benchmark

import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Kaltstart-Benchmark (V-05, Bericht Abschnitt 5): misst den Start der App bis zum ersten Frame
 * (`StartupTimingMetric`) für Kalt-, Warm- und Heißstart. Läuft nur auf einem angeschlossenen
 * Gerät/Emulator:
 *
 *     ./gradlew :benchmark:connectedDebugAndroidTest
 *
 * Nicht Teil von tools/pruefen.sh (kein Emulator im Pflichtlauf). Das Baseline-Profil
 * (`app/src/main/baseline-prof.txt`) deckt dieselben Startpfade ab und wird per
 * `./gradlew :app:generateR8testBaselineProfile` auf einem Gerät regeneriert.
 */
@RunWith(AndroidJUnit4::class)
class KaltstartBenchmark {
    @get:Rule
    val regel = MacrobenchmarkRule()

    @Test
    fun kaltstart() = regel.measureRepeated(
        packageName = "de.ble1st.vigil",
        metrics = listOf(StartupTimingMetric()),
        startupMode = StartupMode.COLD,
        iterations = 5,
    ) {
        startActivityAndWait()
    }

    @Test
    fun warmstart() = regel.measureRepeated(
        packageName = "de.ble1st.vigil",
        metrics = listOf(StartupTimingMetric()),
        startupMode = StartupMode.WARM,
        iterations = 5,
    ) {
        pressHome()
        startActivityAndWait()
    }

    @Test
    fun heissstart() = regel.measureRepeated(
        packageName = "de.ble1st.vigil",
        metrics = listOf(StartupTimingMetric()),
        startupMode = StartupMode.HOT,
        iterations = 5,
    ) {
        pressHome()
        startActivityAndWait()
    }
}
