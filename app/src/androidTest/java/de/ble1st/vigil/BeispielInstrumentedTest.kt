package de.ble1st.vigil

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Gerüst für Gerätetests (AndroidJUnitRunner). Läuft nur auf Gerät/Emulator. */
@RunWith(AndroidJUnit4::class)
class BeispielInstrumentedTest {
    @Test
    fun paketname_stimmt() {
        val kontext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("de.ble1st.vigil", kontext.packageName)
    }
}
