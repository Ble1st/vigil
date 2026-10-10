package de.ble1st.vigil.geraet

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Die echte Hülle unter Robolectric (SDK 37 ⇒ Zweig ab API 36): die Plattform-Gates der neuen API-36-IDs
 * (V-04, V-06) melden „unterstützt". Die DPM-Getter lesen die Tests nicht – ohne Device Owner werfen sie.
 */
@RunWith(AndroidJUnit4::class)
class PlattformwegeTest {
    private val z = AndroidDpmZugriff(ApplicationProvider.getApplicationContext())

    @Test
    fun `ab API 36 sind Thread-Netzwerk und App-Funktionen unterstuetzt`() {
        assertTrue(z.threadNetzwerkUnterstuetzt())
        assertTrue(z.appFunktionenUnterstuetzt())
    }
}
