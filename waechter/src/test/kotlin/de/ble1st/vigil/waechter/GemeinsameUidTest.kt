package de.ble1st.vigil.waechter

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** B-5: Namen mit gemeinsamer UID aus dem Netzprotokoll in die Pakete der UID auflösen (nur Anzeige). */
@RunWith(AndroidJUnit4::class)
class GemeinsameUidTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `nur die Form name-Doppelpunkt-uid gilt als gemeinsame UID`() {
        assertEquals(10144, GemeinsameUid.uid("com.google.uid.shared:10144"))
        assertNull(GemeinsameUid.uid("com.google.android.gms"))
        assertNull(GemeinsameUid.uid("?"))
        assertNull(GemeinsameUid.uid("a:b"))
        assertNull(GemeinsameUid.uid(":10144"))
    }

    @Test
    fun `Pakete der UID sortiert, unbekannte UID und normaler Paketname ergeben null`() {
        shadowOf(app.packageManager).setPackagesForUid(10144, "com.google.android.gsf", "com.google.android.gms")
        val lage = Paketlage(app)
        assertEquals(
            listOf("com.google.android.gms", "com.google.android.gsf"),
            lage.uidPakete("com.google.uid.shared:10144"),
        )
        assertNull(lage.uidPakete("com.google.uid.shared:20999"))
        assertNull(lage.uidPakete("com.google.android.gms"))
    }

    /** N-4: `android.uid.networkstack` wird vom Netzstack vertreten, nicht vom alphabetisch ersten Paket. */
    @Test
    fun `Anzeigepaket - Wort der sharedUserId vor Startsymbol vor Alphabet`() {
        val netz = listOf(
            "com.google.android.cellbroadcastservice",
            "com.android.networkstack.tethering",
            "com.android.networkstack",
        )
        assertEquals("com.android.networkstack", GemeinsameUid.anzeigePaket("android.uid.networkstack:1073", netz))
        // Allgemeine Teile (android, uid, shared, google) zeichnen kein Paket aus ⇒ Startsymbol entscheidet.
        val gms = listOf("com.google.android.gsf", "com.google.android.gms")
        assertEquals(
            "com.google.android.gsf",
            GemeinsameUid.anzeigePaket("com.google.uid.shared:10144", gms) { it == "com.google.android.gsf" },
        )
        // Ohne Startsymbol das alphabetisch erste.
        assertEquals("com.google.android.gms", GemeinsameUid.anzeigePaket("com.google.uid.shared:10144", gms))
        assertNull(GemeinsameUid.anzeigePaket("android.uid.foo:1", emptyList()))
    }

    @Test
    fun `Anzeigereihenfolge stellt das vertretende Paket nach vorn, die uebrigen bleiben sortiert`() {
        val lage = Paketlage(app)
        val cbs = "com.google.android.cellbroadcastservice"
        val tethering = "com.android.networkstack.tethering"
        val netz = "com.android.networkstack"
        assertEquals(
            listOf(netz, tethering, cbs),
            lage.anzeigeReihenfolge("android.uid.networkstack:1073", listOf(cbs, tethering, netz)),
        )
    }
}
