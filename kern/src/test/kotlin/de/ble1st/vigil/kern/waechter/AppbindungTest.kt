package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ports.Appstand
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** W-10: Vertrauen und Freigabe gelten für ein Signaturzertifikat und enden mit der Deinstallation. */
class AppbindungTest {
    private fun app(paket: String, signatur: String?) = App(paket, paket, system = false, signatur = signatur)

    @Test
    fun `Deinstalliertes wird vergessen, Digest wird nachgetragen`() {
        val stand = Appstand(
            freigegeben = setOf("org.frei", "org.weg"),
            vertraut = setOf("org.v", "org.weg"),
            pausiert = setOf("org.weg"),
            entzogen = mapOf("org.weg" to setOf("x")),
        )
        val neu = Appbindung.pflegen(stand, listOf(app("org.v", "aa"), app("org.frei", "bb")))
        assertEquals(setOf("org.frei"), neu.freigegeben)
        assertEquals(setOf("org.v"), neu.vertraut)
        assertTrue(neu.pausiert.isEmpty() && neu.entzogen.isEmpty())
        assertEquals(mapOf("org.v" to "aa", "org.frei" to "bb"), neu.signaturen)
    }

    @Test
    fun `BF-07 - vergessen entfernt alle Regeln und Merker genau dieses Pakets`() {
        val stand = Appstand(
            freigegeben = setOf("org.weg", "org.bleibt"),
            vertraut = setOf("org.weg"),
            pausiert = setOf("org.weg", "org.bleibt"),
            entzogen = mapOf("org.weg" to setOf("android.permission.CAMERA"), "org.bleibt" to setOf("x")),
            signaturen = mapOf("org.weg" to "aa", "org.bleibt" to "bb"),
        )
        val neu = Appbindung.vergessen(stand, "org.weg")
        assertEquals(setOf("org.bleibt"), neu.freigegeben)
        assertTrue(neu.vertraut.isEmpty())
        assertEquals(setOf("org.bleibt"), neu.pausiert)
        assertEquals(mapOf("org.bleibt" to setOf("x")), neu.entzogen)
        assertEquals(mapOf("org.bleibt" to "bb"), neu.signaturen)
    }

    @Test
    fun `leere App-Liste aendert nichts, ein vorhandener Digest wird nicht ueberschrieben`() {
        val stand = Appstand(vertraut = setOf("org.v"), signaturen = mapOf("org.v" to "aa"))
        assertEquals(stand, Appbindung.pflegen(stand, emptyList()))
        assertEquals(stand, Appbindung.pflegen(stand, listOf(app("org.v", "zz"))))
    }

    @Test
    fun `gleicher Paketname mit anderem Zertifikat ist nicht vertraut, Altbestand ohne Digest gilt`() {
        val stand = Appstand(
            vertraut = setOf("org.v", "org.alt"),
            freigegeben = setOf("org.f"),
            signaturen = mapOf("org.v" to "aa", "org.f" to "ff"),
        )
        val apps = listOf(app("org.v", "ZZ"), app("org.alt", "qq"), app("org.f", "ff"))
        val wirksam = Appbindung.gebunden(stand, apps)
        assertEquals(setOf("org.alt"), wirksam.vertraut)
        assertEquals(setOf("org.f"), wirksam.freigegeben)
        // nicht lesbarer Digest bei gespeichertem Digest ⇒ nicht vertraut
        assertTrue(Appbindung.gebunden(stand, listOf(app("org.v", null))).vertraut.none { it == "org.v" })
    }

    @Test
    fun `zurueckgegebene Rechte - an den Digest gebunden, mit der App vergessen`() {
        val k = "android.permission.CAMERA"
        val stand = Appstand(zurueckgegeben = mapOf("org.z" to setOf(k), "org.weg" to setOf(k)))
        val neu = Appbindung.pflegen(stand, listOf(app("org.z", "aa")))
        assertEquals(mapOf("org.z" to setOf(k)), neu.zurueckgegeben)
        assertEquals(mapOf("org.z" to "aa"), neu.signaturen)
        // Gleicher Name, anderes Zertifikat ⇒ keine Ausnahme vom Wächter #15.
        assertTrue(Appbindung.gebunden(neu, listOf(app("org.z", "ZZ"))).zurueckgegeben.isEmpty())
        assertEquals(neu.zurueckgegeben, Appbindung.gebunden(neu, listOf(app("org.z", "aa"))).zurueckgegeben)
        assertTrue(Appbindung.vergessen(neu, "org.z").zurueckgegeben.isEmpty())
    }

    @Test
    fun `Merker einer deinstallierten App und unlesbare Schluessel verfallen, andere bleiben`() {
        val stand = Appstand(
            offen = setOf("org.v#AUSFUEHREN", "org.weg#AUSFUEHREN", "org.v#RECHT#x.R", "kaputt"),
        )
        val neu = Appbindung.pflegen(stand, listOf(app("org.v", "aa")))
        assertEquals(setOf("org.v#AUSFUEHREN", "org.v#RECHT#x.R"), neu.offen)
        // gebunden() lässt den Merker unberührt (er ist Besitz-Merker, kein Vertrauen).
        assertEquals(neu.offen, Appbindung.gebunden(neu, listOf(app("org.v", "aa"))).offen)
    }
}
