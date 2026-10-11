package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.HERKUNFT
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.TAG
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Tag → Stufe-Tabelle (Warden 1:1) und Sicherheitsprotokoll-Wächter #9/#10. */
class SicherheitsprotokollTest {
    /**
     * **Testdaten: die Tag-Liste aus Warden** (`data/SecurityLogStore.kt` `TAG_NAMES`, Stand 1.12.0, kopiert am
     * 08.10.2026) – jeder dort gelistete Tag muss in [Sicherheitstag] eine Zeile haben (und umgekehrt).
     */
    private val wardenTags = """
        TAG_ADB_SHELL_INTERACTIVE TAG_ADB_SHELL_CMD TAG_SYNC_RECV_FILE TAG_SYNC_SEND_FILE TAG_APP_PROCESS_START
        TAG_KEYGUARD_DISMISSED TAG_KEYGUARD_DISMISS_AUTH_ATTEMPT TAG_KEYGUARD_SECURED TAG_OS_STARTUP TAG_OS_SHUTDOWN
        TAG_LOGGING_STARTED TAG_LOGGING_STOPPED TAG_MEDIA_MOUNT TAG_MEDIA_UNMOUNT TAG_PASSWORD_CHANGED
        TAG_PASSWORD_EXPIRATION_SET TAG_PASSWORD_COMPLEXITY_SET TAG_MAX_SCREEN_LOCK_TIMEOUT_SET
        TAG_MAX_PASSWORD_ATTEMPTS_SET TAG_KEYGUARD_DISABLED_FEATURES_SET TAG_REMOTE_LOCK TAG_WIPE_FAILURE
        TAG_KEY_GENERATED TAG_KEY_IMPORT TAG_KEY_DESTRUCTION TAG_CERT_AUTHORITY_INSTALLED TAG_CERT_AUTHORITY_REMOVED
        TAG_USER_RESTRICTION_ADDED TAG_USER_RESTRICTION_REMOVED TAG_CAMERA_POLICY_SET TAG_PASSWORD_COMPLEXITY_REQUIRED
        TAG_WIFI_CONNECTION TAG_WIFI_DISCONNECTION TAG_BLUETOOTH_CONNECTION TAG_BLUETOOTH_DISCONNECTION
        TAG_PACKAGE_INSTALLED TAG_PACKAGE_UPDATED TAG_PACKAGE_UNINSTALLED TAG_CERT_VALIDATION_FAILURE
        TAG_KEY_INTEGRITY_VIOLATION TAG_CRYPTO_SELF_TEST_COMPLETED TAG_BACKUP_SERVICE_TOGGLED TAG_NFC_ENABLED
        TAG_NFC_DISABLED TAG_PASSWORD_HISTORY_LENGTH_SET TAG_LOG_BUFFER_SIZE_CRITICAL
    """.trim().split(Regex("\\s+"))

    private val eigen = "de.ble1st.vigil"
    private val fremd = "com.fremd.mdm"

    private fun e(t: Sicherheitstag, vararg d: String) = Sicherheitslogeintrag(1, t.nummer, 1, d.toList())

    private fun stufe(t: Sicherheitstag, vararg d: String): Meldestufe? =
        SicherheitslogBewerter.einordnen(e(t, *d), eigen, "7")?.stufe

    @Test
    fun `Tabelle vollstaendig - jeder Warden-Tag hat genau eine Zeile`() {
        assertEquals(46, wardenTags.size)
        assertEquals(wardenTags.map { it.removePrefix("TAG_") }.toSet(), Sicherheitstag.entries.map { it.name }.toSet())
        assertEquals(Sicherheitstag.entries.size, Sicherheitstag.entries.map { it.nummer }.toSet().size)
    }

    @Test
    fun `OS_STARTUP mit leerem Pruefzustand nennt unbekannt (Befund 4)`() {
        val a = SicherheitslogBewerter.einordnen(e(Sicherheitstag.OS_STARTUP, "", "enforcing"), eigen, "7")
        assertEquals("Gerät startete mit Prüfzustand unbekannt / dm-verity enforcing", a?.text)
    }

    @Test
    fun `Stufen wie Warden SecurityLogAlarm einordnen`() {
        assertEquals(Meldestufe.HINWEIS, stufe(Sicherheitstag.ADB_SHELL_CMD))
        assertEquals(Meldestufe.HINWEIS, stufe(Sicherheitstag.ADB_SHELL_INTERACTIVE))
        assertEquals(Meldestufe.GEFAHR, stufe(Sicherheitstag.LOGGING_STOPPED))
        assertEquals(Meldestufe.GEFAHR, stufe(Sicherheitstag.KEY_INTEGRITY_VIOLATION, "alias"))
        assertEquals(Meldestufe.GEFAHR, stufe(Sicherheitstag.CRYPTO_SELF_TEST_COMPLETED, "0"))
        assertNull(stufe(Sicherheitstag.CRYPTO_SELF_TEST_COMPLETED, "1"))
        assertEquals(Meldestufe.WARNUNG, stufe(Sicherheitstag.OS_STARTUP, "orange", "enforcing"))
        assertNull(stufe(Sicherheitstag.OS_STARTUP, "green", "enforcing"))
        assertEquals(Meldestufe.WARNUNG, stufe(Sicherheitstag.CERT_AUTHORITY_INSTALLED, "1", "CN=Test"))
        assertNull(stufe(Sicherheitstag.CERT_AUTHORITY_INSTALLED, "0", "CN=Test"))
        assertEquals(Meldestufe.WARNUNG, stufe(Sicherheitstag.USER_RESTRICTION_REMOVED, fremd, "0", "no_x"))
        assertNull(stufe(Sicherheitstag.USER_RESTRICTION_REMOVED, eigen, "0", "no_x"))
        assertEquals(Meldestufe.WARNUNG, stufe(Sicherheitstag.USER_RESTRICTION_REMOVED, "NULL", "0", "no_cellular_2g"))
        assertEquals(Meldestufe.WARNUNG, stufe(Sicherheitstag.PASSWORD_CHANGED, "0", "0"))
        assertNull(stufe(Sicherheitstag.PASSWORD_CHANGED, "65536", "0"))
        assertEquals(Meldestufe.WARNUNG, stufe(Sicherheitstag.BACKUP_SERVICE_TOGGLED, fremd, "0", "1"))
        assertNull(stufe(Sicherheitstag.BACKUP_SERVICE_TOGGLED, eigen, "0", "1"))
        assertEquals(Meldestufe.WARNUNG, stufe(Sicherheitstag.LOG_BUFFER_SIZE_CRITICAL))
        assertEquals(Meldestufe.WARNUNG, stufe(Sicherheitstag.WIPE_FAILURE))
        listOf(
            Sicherheitstag.PASSWORD_COMPLEXITY_SET, Sicherheitstag.PASSWORD_COMPLEXITY_REQUIRED,
            Sicherheitstag.PASSWORD_EXPIRATION_SET, Sicherheitstag.PASSWORD_HISTORY_LENGTH_SET,
            Sicherheitstag.MAX_SCREEN_LOCK_TIMEOUT_SET, Sicherheitstag.MAX_PASSWORD_ATTEMPTS_SET,
            Sicherheitstag.KEYGUARD_DISABLED_FEATURES_SET, Sicherheitstag.CAMERA_POLICY_SET,
            Sicherheitstag.USER_RESTRICTION_ADDED, Sicherheitstag.REMOTE_LOCK,
        ).forEach { t ->
            assertEquals(Meldestufe.HINWEIS, stufe(t, fremd, "1"), "$t fremd")
            assertNull(stufe(t, eigen, "1"), "$t eigen")
        }
        // Alltag: kein Alarm (u. a. Fehlversuche – Automat in M5, OS_SHUTDOWN – Marke für die Boot-Spur in M5).
        listOf(
            Sicherheitstag.KEYGUARD_DISMISS_AUTH_ATTEMPT, Sicherheitstag.OS_SHUTDOWN, Sicherheitstag.KEY_GENERATED,
            Sicherheitstag.KEY_IMPORT, Sicherheitstag.KEY_DESTRUCTION, Sicherheitstag.MEDIA_MOUNT,
            Sicherheitstag.APP_PROCESS_START, Sicherheitstag.PACKAGE_INSTALLED, Sicherheitstag.NFC_ENABLED,
        ).forEach { assertNull(stufe(it, "0", "1"), "$it") }
    }

    @Test
    fun `Systemruecknahme beim Start - nur im Soll und fehlt ist Warnung`() {
        val ein = e(Sicherheitstag.USER_RESTRICTION_REMOVED, "NULL", "0", "no_cellular_2g")
        fun mit(l: RestriktionLage) = SicherheitslogBewerter.einordnen(ein, eigen, "7", { l })?.stufe
        assertEquals(Meldestufe.WARNUNG, mit(RestriktionLage.IM_SOLL_FEHLT))
        assertEquals(Meldestufe.HINWEIS, mit(RestriktionLage.IM_SOLL_GESETZT))
        assertEquals(Meldestufe.HINWEIS, mit(RestriktionLage.NICHT_IM_SOLL))
    }

    @Test
    fun `E-71 Detail nennt Klartext und Katalog-ID vor dem Android-Schluessel`() {
        val name = { s: String ->
            if (s == "no_usb_file_transfer") "USB-Übertragung sperren (usb_file_transfer)" else null
        }
        val fremd = e(Sicherheitstag.USER_RESTRICTION_REMOVED, "NULL", "0", "no_usb_file_transfer")
        val a = SicherheitslogBewerter.einordnen(fremd, eigen, "7", { null }, name)
        assertEquals(
            "Richtlinie: USB-Übertragung sperren (usb_file_transfer) · Android-Schlüssel: no_usb_file_transfer, " +
                "Verwaltung: NULL",
            a?.detail,
        )
        val ohne = e(Sicherheitstag.USER_RESTRICTION_REMOVED, "NULL", "0", "no_cellular_2g")
        val b = SicherheitslogBewerter.einordnen(ohne, eigen, "7", { RestriktionLage.NICHT_IM_SOLL }, name)
        assertEquals("Richtlinie: keine Vigil-Richtlinie · Android-Schlüssel: no_cellular_2g", b?.detail)
    }

    @Test
    fun `ADB-Hinweis einmal je Boot, Boot-Pruefzustand einmal je Zustand`() {
        val adb = e(Sicherheitstag.ADB_SHELL_CMD)
        val a = SicherheitslogBewerter.alarme(listOf(adb, adb), eigen, emptySet(), "7")
        assertEquals(1, a.size)
        assertTrue(SicherheitslogBewerter.alarme(listOf(adb), eigen, setOf("adb:7"), "7").isEmpty())
        assertEquals(1, SicherheitslogBewerter.alarme(listOf(adb), eigen, setOf("adb:7"), "8").size)
        assertEquals(setOf("boot:x/y"), SicherheitslogBewerter.behalten(setOf("adb:7", "boot:x/y"), "8"))
    }

    private class Ablage : Sicherheitslogablage {
        val eintraege = mutableListOf<Sicherheitslogeintrag>()
        var merker: Set<String> = emptySet()

        override fun anhaengen(neu: List<Sicherheitslogeintrag>, wandMs: Long): Result<Int> {
            eintraege += neu
            return Result.success(eintraege.size)
        }

        override fun schluessel(): Set<String> = eintraege.map { it.schluessel }.toSet()

        override fun bekannt(): Set<String> = merker

        override fun bekanntSetzen(bekannt: Set<String>): Result<Unit> {
            merker = bekannt
            return Result.success(Unit)
        }
    }

    @Test
    fun `Waechter - Ereignis mit Stufe aus der Tabelle, Zustand fuer Boot-Pruefzustand, CA angestossen`() {
        val w = WaechterWelt()
        val ablage = Ablage()
        var roh: List<Sicherheitslogeintrag>? = listOf(
            e(Sicherheitstag.LOGGING_STOPPED),
            e(Sicherheitstag.OS_STARTUP, "orange", "enforcing"),
            e(Sicherheitstag.CERT_AUTHORITY_INSTALLED, "1", "CN=Proxy"),
            e(Sicherheitstag.APP_PROCESS_START, "x"),
        )
        var ca = 0
        val q = Sicherheitslogquellen({ roh }, eigen, { 7L }, { true }, caPruefen = { ca++ })
        val s = Sicherheitslogwaechter(q, ablage, w.umgebung)
        assertEquals(2, s.laufen().ereignisse)
        assertEquals(listOf(Meldestufe.GEFAHR, Meldestufe.WARNUNG), w.ereignisse.map { it.stufe })
        assertTrue(w.ereignisse.all { it.art == Ereignisart.SICHERHEITSPROTOKOLL })
        assertEquals("CERT_AUTHORITY_INSTALLED", w.ereignisse[1].nutzlast[TAG])
        assertEquals("CN=Proxy", w.ereignisse[1].nutzlast[DETAIL])
        assertTrue(w.zustaende().single().contains("orange"))
        assertEquals(1, ca)
        assertEquals(4, ablage.eintraege.size)
        // Vor-Neustart: schon Gesichertes zählt nicht, Neues mit Herkunft „vor Neustart“.
        val neu = Sicherheitslogeintrag(9, Sicherheitstag.WIPE_FAILURE.nummer, 9, emptyList())
        s.vorNeustart(ablage.eintraege.toList() + neu)
        assertEquals(3, w.ereignisse.size)
        assertEquals(Sicherheitslogwaechter.VOR_NEUSTART, w.ereignisse.last().nutzlast[HERKUNFT])
        roh = null
        assertTrue(s.laufen().text.contains("nichts abrufbar"))
        assertNull(w.gesundheit.stand().von(Waechter.SICHERHEITSPROTOKOLL).ausfall)
    }

    @Test
    fun `Bugfind N6 - Vor-Neustart-Lauf behaelt die adb-Schluessel des aktuellen Boots`() {
        val w = WaechterWelt()
        val ablage = Ablage()
        var roh: List<Sicherheitslogeintrag>? = listOf(e(Sicherheitstag.ADB_SHELL_CMD))
        val q = Sicherheitslogquellen({ roh }, eigen, { 7L }, { true })
        val s = Sicherheitslogwaechter(q, ablage, w.umgebung)
        s.laufen() // Boot 7: adb einmal gemeldet, Schlüssel adb:7 gemerkt.
        assertEquals(setOf("adb:7"), ablage.merker)
        assertEquals(1, w.ereignisse.size)
        // Geplanter Neustart: Vor-Neustart-Lauf mit neuem Eintrag – Retention mit dem echten Boot.
        s.vorNeustart(listOf(Sicherheitslogeintrag(9, Sicherheitstag.ADB_SHELL_CMD.nummer, 9, emptyList())))
        assertTrue("adb:7" in ablage.merker, "adb:7 bleibt erhalten: ${ablage.merker}")
        // Neustart bleibt aus: ein neuer adb-Eintrag im selben Boot meldet nicht doppelt.
        roh = listOf(Sicherheitslogeintrag(11, Sicherheitstag.ADB_SHELL_CMD.nummer, 11, emptyList()))
        s.laufen()
        assertEquals(2, w.ereignisse.size)
    }

    @Test
    fun `E-72 Einmal-Schluessel erst nach nicht entprellter Verarbeitung verbraucht`() {
        val w = WaechterWelt()
        val ablage = Ablage()
        var durch = false
        val wu = w.umgebung
        val u = Waechterumgebung(wu.ablage, wu.gesundheit, wu.ereignis, wu.befund, wu.uhr) { durch }
        val ein = e(Sicherheitstag.USER_RESTRICTION_REMOVED, "NULL", "0", "no_cellular_2g")
        val q = Sicherheitslogquellen(
            { listOf(ein) }, eigen, { 7L }, { true }, lage = { RestriktionLage.NICHT_IM_SOLL },
        )
        val s = Sicherheitslogwaechter(q, ablage, u)
        s.laufen()
        assertTrue(ablage.merker.isEmpty(), "entprellt: Schlüssel bleibt frei")
        durch = true
        s.laufen()
        assertEquals(setOf("sys:7:no_cellular_2g"), ablage.merker)
    }

    @Test
    fun `Waechter - ohne security_logging im Soll nur Zustand aus, einmal, kein Ausfall`() {
        val w = WaechterWelt()
        val q = Sicherheitslogquellen({ error("darf nicht abrufen") }, eigen, { 7L }, { false })
        val s = Sicherheitslogwaechter(q, Ablage(), w.umgebung)
        s.laufen()
        s.laufen()
        assertEquals(1, w.zustaende().size)
        assertTrue(w.ausfaelle().isEmpty())
    }
}
