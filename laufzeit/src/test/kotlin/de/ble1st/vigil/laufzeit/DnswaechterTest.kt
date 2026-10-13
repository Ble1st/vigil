package de.ble1st.vigil.laufzeit

import android.app.admin.DevicePolicyManager
import de.ble1st.vigil.geraet.DnsBeobachtung
import de.ble1st.vigil.geraet.DnsRollbackMerker
import de.ble1st.vigil.geraet.Geraetemerker
import de.ble1st.vigil.geraet.Massnahmentabelle
import de.ble1st.vigil.geraet.NetzZustand
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Gesundheitseintrag
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.takt.Dnswaechter
import de.ble1st.vigil.testing.FakeUhr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Merker im Speicher (für die DNS-Wächter-Tests; das Pendant `FakeGeraetemerker` liegt in den `:geraet`-Tests). */
class FakeMerker(var eintraege: Set<String> = emptySet()) : Geraetemerker {
    /** Fehlerbilder: Schreiben liefert `failure` bzw. Lesen wirft. */
    var schreibenScheitert = false
    var lesenScheitert = false

    override fun lesen(): Set<String> {
        check(!lesenScheitert) { "Merker unlesbar" }
        return eintraege
    }

    override fun schreiben(merker: Set<String>): Result<Unit> {
        if (schreibenScheitert) return Result.failure(java.io.IOException("Platte voll"))
        eintraege = merker
        return Result.success(Unit)
    }
}

/** DNS-Wächter ohne aktiven Anbieter – für Takt-Tests, die ihn nur mitlaufen lassen (#68). */
fun ruhigerDnswaechter(gesundheit: Gesundheit, uhr: Uhr): Dnswaechter = Dnswaechter(
    dnsStand = { DevicePolicyManager.PRIVATE_DNS_MODE_OFF to null },
    netz = { NetzZustand.VALIDIERT },
    hostSetzen = { DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR },
    opportunistischSetzen = { DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR },
    merker = FakeMerker(),
    gesundheit = gesundheit,
    befund = {},
    mitteilen = {},
    uhr = uhr,
    warten = { _, a -> a() },
    verantwortlich = { false },
)

/**
 * #68 DNS-Wächter (Prüfmechanismus strenges Private DNS): Beobachtung nach dem Setzen, Netz-Gesundheit über
 * `NET_CAPABILITY_VALIDATED`, automatisches Zurücksetzen bei dauerhaftem Ausfall mit Rollback-Merker, Captive
 * Portal einmalig gemeldet, fremde Anbieter unangetastet. `warten` läuft synchron – die Nachmessung recursiert
 * genau einmal.
 */
class DnswaechterTest {
    private val uhr = FakeUhr()
    private val gesundheit = Gesundheit(Ablage(), uhr) {}
    private val merker = FakeMerker()
    private val befunde = mutableListOf<Waechterbefund>()
    private val mitteilungen = mutableListOf<Mitteilung>()

    // Ein gehorsames System: Setzen ändert den gelesenen Stand, Fehlercodes bleiben stehen.
    private var modus = DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC
    private var host: String? = null
    private var netz = NetzZustand.VALIDIERT
    private var standWirft = false
    private var hostCode = DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR
    private var opportunistischCode = DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR
    private var verantwortlich = true
    private var kennung: String? = null
    private var sperreGeloest = 0
    private var wartend: (() -> Unit)? = null
    private var verzoegert = false
    private val hostSetzungen = mutableListOf<String>()
    private var opportunistischGesetzt = 0

    /** Neue Instanz über dieselben geteilten Zustände – auch für den simulierten Prozesstod (M3). */
    private fun neuerWaechter() = Dnswaechter(
        dnsStand = {
            check(!standWirft) { "lesen gestört" }
            modus to host
        },
        netz = { netz },
        hostSetzen = { h ->
            hostSetzungen += h
            if (hostCode == DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR) {
                modus = DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME
                host = h
            }
            hostCode
        },
        opportunistischSetzen = {
            opportunistischGesetzt++
            if (opportunistischCode == DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR) {
                modus = DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC
                host = null
            }
            opportunistischCode
        },
        merker = merker,
        gesundheit = gesundheit,
        befund = { befunde += it },
        mitteilen = { mitteilungen += it },
        uhr = uhr,
        warten = { _, a -> if (verzoegert) wartend = a else a() },
        verantwortlich = { verantwortlich },
        netzKennung = { kennung },
        sperreLoesen = { sperreGeloest++ },
    )

    private val w = neuerWaechter()

    private val stand: Gesundheitseintrag get() = gesundheit.stand().von(Waechter.DNS_GESUNDHEIT)

    private fun arm(
        host: String = HOST,
        vorherModus: Int = DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC,
        vorherHost: String? = null
    ) {
        modus = DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME
        this.host = host
        w.beobachten(DnsBeobachtung(host, vorherModus, vorherHost))
    }

    @Test
    fun `validiertes Netz - gesund, Rollback-Merker weg, andere Merker bleiben, nichts gesetzt`() {
        merker.eintraege = setOf(
            "${Massnahmentabelle.DNS_ROLLBACK_PREFIX}$HOST:${uhr.wand}",
            "${Massnahmentabelle.DNS_ROLLBACK_PREFIX}dns.andere.example:1",
            "usb_autolock_on_screen_off",
        )
        arm()
        assertEquals("Netz validiert (Privates DNS $HOST)", w.pruefen())
        assertEquals(
            setOf(
                "${Massnahmentabelle.DNS_ROLLBACK_PREFIX}dns.andere.example:1",
                "usb_autolock_on_screen_off",
            ),
            merker.eintraege,
        )
        assertFalse(stand.faellt)
        assertEquals(0, opportunistischGesetzt)
        assertTrue(befunde.isEmpty())
        assertTrue(mitteilungen.isEmpty())
    }

    @Test
    fun `dns kaputt - Nachmessung, dann Ruecksetzen mit Merker, Protokollzeile und Warnung`() {
        arm()
        netz = NetzZustand.DNS_KAPUTT
        assertEquals("Netz nicht validiert – Nachmessung läuft", w.pruefen())
        assertEquals(DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC, modus)
        assertEquals(1, opportunistischGesetzt)
        // N3: der Rollback-Merker trägt die Laufuhr (uhr.lauf), nicht die verstellbare Wanduhr.
        assertEquals(setOf(rollbackEintrag()), merker.eintraege)
        assertEquals(1, befunde.size)
        assertEquals(Waechter.DNS_GESUNDHEIT.titel, befunde[0].quelle)
        assertEquals(Befundart.ZUSTAND, befunde[0].art)
        assertEquals(1, mitteilungen.size)
        assertEquals(Meldestufe.WARNUNG, mitteilungen[0].stufe)
        assertEquals("dns_rollback:$HOST", mitteilungen[0].schluessel)
        assertFalse(stand.faellt)
    }

    @Test
    fun `ruecksetzen stellt den frueheren strengen Anbieter wieder her, nicht opportunistisch`() {
        arm(vorherModus = DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME, vorherHost = "dns.alt.example")
        netz = NetzZustand.DNS_KAPUTT
        w.pruefen()
        assertEquals(listOf("dns.alt.example"), hostSetzungen)
        assertEquals(0, opportunistischGesetzt)
        assertEquals("dns.alt.example", host)
        assertEquals(DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME, modus)
    }

    @Test
    fun `Armung ueberlebt einen Prozesstod - Rollback nutzt den gespeicherten Vor-Zustand (Bugfind M3)`() {
        // Grace-Prüfung beurteilt nicht (KEIN_INTERNET), die Armung bleibt im Merker.
        netz = NetzZustand.KEIN_INTERNET
        arm(vorherModus = DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME, vorherHost = "dns.alt.example")
        val armEintrag = "${Massnahmentabelle.DNS_ARM_PREFIX}$HOST:" +
            "${DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME}:dns.alt.example"
        assertEquals(setOf(armEintrag), merker.eintraege)
        // Prozesstod: neue Instanz, die Armung ist nur noch im Merker.
        val nachTod = neuerWaechter()
        netz = NetzZustand.DNS_KAPUTT
        nachTod.pruefen()
        // Rollback stellt den früheren strengen Anbieter wieder her, nicht „opportunistisch“.
        assertEquals(listOf("dns.alt.example"), hostSetzungen)
        assertEquals(0, opportunistischGesetzt)
        assertEquals("dns.alt.example", host)
        // Armung und Rollback-Merker (N3: Laufuhr) sind danach sauber.
        assertEquals(setOf(rollbackEintrag()), merker.eintraege)
    }

    @Test
    fun `kein strenger Anbieter - gesund, nichts gesetzt`() {
        assertEquals("kein strenger Anbieter gesetzt", w.pruefen())
        modus = DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME
        assertEquals("kein strenger Anbieter gesetzt", w.pruefen())
        assertFalse(stand.faellt)
        assertEquals(0, opportunistischGesetzt)
        assertTrue(hostSetzungen.isEmpty())
    }

    @Test
    fun `fremder Anbieter - nicht beobachtet, auch bei kaputtem Netz kein Ruecksetzen`() {
        arm(host = "dns.fremd.example")
        verantwortlich = false
        netz = NetzZustand.DNS_KAPUTT
        assertEquals("Anbieter dns.fremd.example nicht von Vigil gesetzt – nicht beobachtet", w.pruefen())
        assertFalse(stand.faellt)
        assertEquals(0, opportunistischGesetzt)
        assertTrue(hostSetzungen.isEmpty())
        assertTrue(merker.eintraege.isEmpty())
    }

    @Test
    fun `captive portal - gesund und einmalig gemeldet, nie zurueckgesetzt`() {
        arm()
        netz = NetzZustand.CAPTIVE_PORTAL
        assertEquals("Captive Portal – Anmeldung nötig (Privates DNS $HOST)", w.pruefen())
        w.pruefen()
        assertFalse(stand.faellt)
        assertEquals(1, mitteilungen.size)
        assertEquals("dns_portal:$HOST", mitteilungen[0].schluessel)
        assertEquals(0, opportunistischGesetzt)
        assertTrue(merker.eintraege.isEmpty())
    }

    @Test
    fun `kein Internet oder unlesbar - gesund, nicht beurteilbar, nie zurueckgesetzt`() {
        arm()
        netz = NetzZustand.KEIN_INTERNET
        assertEquals("Netz nicht beurteilbar – nicht zurückgesetzt", w.pruefen())
        netz = NetzZustand.UNLESBAR
        assertEquals("Netz nicht beurteilbar – nicht zurückgesetzt", w.pruefen())
        assertFalse(stand.faellt)
        assertEquals(0, opportunistischGesetzt)
        assertTrue(merker.eintraege.isEmpty())
    }

    @Test
    fun `ruecksetzen vom System abgelehnt - Ausfall, Anbieter bleibt gesetzt`() {
        arm()
        opportunistischCode = DevicePolicyManager.PRIVATE_DNS_SET_ERROR_FAILURE_SETTING
        netz = NetzZustand.DNS_KAPUTT
        w.pruefen()
        assertTrue(stand.faellt)
        assertTrue(stand.ausfall.orEmpty().contains("Zurücksetzen"))
        assertEquals(DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME, modus)
        assertTrue(merker.eintraege.isEmpty())
        assertTrue(befunde.isEmpty())
        assertTrue(mitteilungen.isEmpty())
    }

    @Test
    fun `dns-Zustand nicht lesbar - Ausfall, nie zurueckgesetzt`() {
        standWirft = true
        assertEquals("DNS-Zustand nicht lesbar", w.pruefen())
        assertTrue(stand.faellt)
        assertEquals(0, opportunistischGesetzt)
    }

    /** Erwarteter Rollback-Merker: Laufuhr, Wanduhr und Boot-Zähler (Standard: unbekannt −1). */
    private fun rollbackEintrag(boot: Long = -1L) = DnsRollbackMerker.eintrag(HOST, uhr.lauf, uhr.wand, boot)

    @Test
    fun `Rollback-Merker traegt Wanduhr und Boot-Zaehler fuer den Guard ueber Neustarts`() {
        val mitBoot = Dnswaechter(
            dnsStand = { modus to host },
            netz = { netz },
            hostSetzen = { DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR },
            opportunistischSetzen = { DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR },
            merker = merker,
            gesundheit = gesundheit,
            befund = { befunde += it },
            mitteilen = { mitteilungen += it },
            uhr = uhr,
            warten = { _, a -> a() },
            verantwortlich = { true },
            bootZaehler = { 42L },
        )
        modus = DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME
        host = HOST
        netz = NetzZustand.DNS_KAPUTT
        mitBoot.beobachten(DnsBeobachtung(HOST, DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC, null))
        assertEquals(setOf(rollbackEintrag(boot = 42L)), merker.eintraege)
        // Der Guard der Maßnahme liest genau dieses Format.
        val jetzt = DnsRollbackMerker.Jetzt(uhr.lauf + 1_000, uhr.wand + 1_000, 42L)
        val frist = Massnahmentabelle.DNS_ROLLBACK_FRIST_MS
        assertTrue(DnsRollbackMerker.fristnah(rollbackEintrag(42L), HOST, jetzt, frist))
    }

    @Test
    fun `Rollback-Merker nicht schreibbar - Ausfall statt stillem Scheitern, Meldung ohne falsche Sperre (Befund 3)`() {
        arm()
        netz = NetzZustand.DNS_KAPUTT
        merker.schreibenScheitert = true
        w.pruefen()
        // Zurückgesetzt wurde (das System hat angenommen), aber die Sperre fehlt – und das wird gemeldet.
        assertEquals(DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC, modus)
        assertTrue(stand.faellt)
        assertTrue(stand.ausfall.orEmpty().contains("Merker nicht geschrieben"))
        assertTrue(mitteilungen.single().text.contains("nicht gespeichert"))
    }

    @Test
    fun `Merker unlesbar - kein Schreiben auf leerer Basis, Ausfall (Befund 3)`() {
        merker.eintraege = setOf("app_allowlist_suspension")
        merker.lesenScheitert = true
        modus = DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME
        host = HOST
        w.beobachten(DnsBeobachtung(HOST, DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC, null))
        merker.lesenScheitert = false
        assertEquals(setOf("app_allowlist_suspension"), merker.eintraege)
    }

    @Test
    fun `P-06 Rollback-Merker traegt die Netzkennung, in einem anderen Netz greift die Sperre nicht`() {
        kennung = "wlan-111"
        arm()
        netz = NetzZustand.DNS_KAPUTT
        w.pruefen()
        assertEquals(setOf(DnsRollbackMerker.eintrag(HOST, uhr.lauf, uhr.wand, -1L, "wlan-111")), merker.eintraege)
        val frist = Massnahmentabelle.DNS_ROLLBACK_FRIST_MS
        val eintrag = merker.eintraege.single()
        val selbes = DnsRollbackMerker.Jetzt(uhr.lauf + 1_000, uhr.wand + 1_000, -1L, "wlan-111")
        val anderes = selbes.copy(netz = "wlan-222")
        val unbekannt = selbes.copy(netz = null)
        assertTrue("selbes Netz: Guard gilt", DnsRollbackMerker.fristnah(eintrag, HOST, selbes, frist))
        assertFalse("anderes Netz: kein Guard", DnsRollbackMerker.fristnah(eintrag, HOST, anderes, frist))
        assertTrue(
            "Kennung unbekannt: fail-safe, Guard gilt",
            DnsRollbackMerker.fristnah(eintrag, HOST, unbekannt, frist),
        )
    }

    @Test
    fun `P-06 Netzwechsel zwischen den Messungen verwirft die Nachmessung, kein Zuruecksetzen`() {
        kennung = "wlan-111"
        arm()
        netz = NetzZustand.DNS_KAPUTT
        verzoegert = true
        assertEquals("Netz nicht validiert – Nachmessung läuft", w.pruefen())
        kennung = "mobil-222"
        checkNotNull(wartend).invoke()
        assertEquals(0, opportunistischGesetzt)
        assertEquals(DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME, modus)
        assertEquals(emptySet<String>(), merker.eintraege.filterNot { it.startsWith("dns_arm:") }.toSet())
        assertEquals(0, sperreGeloest)
    }

    @Test
    fun `P-05 Zuruecksetzen loest die Sperre der Einstellung, Fehlschlag laesst sie stehen`() {
        arm()
        netz = NetzZustand.DNS_KAPUTT
        w.pruefen()
        assertEquals(1, sperreGeloest)
    }

    @Test
    fun `P-05 Zuruecksetzen vom System abgelehnt - Sperre bleibt`() {
        arm()
        netz = NetzZustand.DNS_KAPUTT
        opportunistischCode = DevicePolicyManager.PRIVATE_DNS_SET_ERROR_FAILURE_SETTING
        w.pruefen()
        assertEquals(0, sperreGeloest)
    }

    private companion object {
        const val HOST = "dns.quad9.net"
    }
}
