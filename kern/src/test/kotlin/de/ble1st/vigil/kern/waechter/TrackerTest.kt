package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.TEXT
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** DEX-Typtabelle, Signaturliste und Tracker-Scan-Wächter (Zwischenspeicher, Budget, fail-closed, Ereignis). */
class TrackerTest {
    // --- DEX-Leser ---

    private fun typen(b: ByteArray, stueck: Int = 7): List<String> =
        mutableListOf<String>().also { l -> Dexleser.typen(DexBauer.quelle(b, stueck)) { l += it } }

    @Test
    fun `DEX - liest nur Klassen-Deskriptoren der Typtabelle, auch bei kleinen Lesestuecken`() {
        val s = listOf("I", "Lcom/appsflyer/AppsFlyerLib;", "Ljava/lang/Object;", "kein Typ", "[Lcom/x/Y;", "Lde/a/B;")
        // Typen zeigen auf 0, 1, 2, 4, 5 – „kein Typ“ (3) ist nur eine Zeichenkette, kein Typ.
        val dex = DexBauer.bauen(s, listOf(0, 1, 2, 4, 5))
        listOf(1, 7, 4096).forEach { st ->
            assertEquals(listOf("Lcom/appsflyer/AppsFlyerLib;", "Ljava/lang/Object;", "Lde/a/B;"), typen(dex, st))
        }
        assertEquals(5, Dexleser.typen(DexBauer.quelle(dex)) {})
    }

    @Test
    fun `DEX - leere Typtabelle, doppelte Verweise einmal`() {
        assertEquals(emptyList<String>(), typen(DexBauer.bauen(listOf("Lx/Y;"), emptyList())))
        assertEquals(listOf("La/B;"), typen(DexBauer.bauen(listOf("La/B;"), listOf(0, 0))))
    }

    @Test
    fun `DEX - kaputte Dateien sind Dexfehler, nie ein stilles Ergebnis`() {
        val gut = DexBauer.bauen(listOf("La/B;", "Lc/D;"))
        val faelle = mapOf(
            "Magie" to gut.copyOf().also { it[0] = 'x'.code.toByte() },
            "Endian" to gut.copyOf().also { DexBauer.u4(it, 0x28, 0x78563412) },
            "abgeschnitten" to gut.copyOf(gut.size - 3),
            "Kopf zu kurz" to gut.copyOf(0x20),
            "Typ außerhalb" to gut.copyOf().also { DexBauer.u4(it, 0x70 + 8, 99) },
            "Tabelle außerhalb" to gut.copyOf().also { DexBauer.u4(it, 0x38, 1_000_000) },
            "Typen zu viele" to gut.copyOf().also { DexBauer.u4(it, 0x40, 70_000) },
        )
        faelle.forEach { (name, b) -> assertThrows(Dexfehler::class.java, { typen(b) }, name) }
    }

    // --- Signaturliste ---

    @Test
    fun `Liste - Umfang, eindeutige IDs, jede Kategorie, Paketgrenze, laengster Praefix`() {
        assertTrue(Trackerliste.ALLE.size in 60..120) { "${Trackerliste.ALLE.size}" }
        assertEquals(Trackerliste.ALLE.size, Trackerliste.ALLE.map { it.id }.toSet().size)
        assertEquals(Trackerkategorie.entries.toSet(), Trackerliste.ALLE.map { it.kategorie }.toSet())
        assertEquals("appsflyer", Trackerliste.finden("Lcom/appsflyer/AppsFlyerLib;")?.id)
        assertEquals("appsflyer", Trackerliste.finden("Lcom/appsflyer/internal/a/b;")?.id)
        assertNull(Trackerliste.finden("Lcom/appsflyerx/Foo;"))
        assertNull(Trackerliste.finden("Lcom/appsflyer;"))
        val adId = "Lcom/google/android/gms/ads/identifier/AdvertisingIdClient;"
        assertEquals("google_ad_id", Trackerliste.finden(adId)?.id)
        assertEquals("google_admob", Trackerliste.finden("Lcom/google/android/gms/ads/AdView;")?.id)
        assertEquals("google_mediation", Trackerliste.finden("Lcom/google/ads/mediation/Adapter;")?.id)
        assertNull(Trackerliste.finden("Landroidx/core/app/NotificationCompat;"))
        assertNull(Trackerliste.finden("I"))
        assertEquals("AppsFlyer (Profilbildung)", Trackerscan.beschreibung(listOf("appsflyer", "unbekannt")))
    }

    // --- Wächter ---

    private val welt = WaechterWelt()
    private var apps: List<App>? = emptyList()
    private val befunde = mutableMapOf<String, Scanergebnis>()
    private val gescannt = mutableListOf<String>()
    private var dauerMs = 0L
    private var fortgesetzt = 0
    private val scanner = Trackerscanner { a, _ ->
        gescannt += a.paket
        welt.uhr.weiter(dauerMs)
        befunde[a.paket] ?: Scanergebnis.Gefunden(emptySet())
    }
    private val w = TrackerWaechter({ apps }, scanner, "de.ble1st.vigil", welt.umgebung, fortsetzen = { fortgesetzt++ })

    private fun app(paket: String, update: Long = 1, system: Boolean = false) =
        App(paket, "App $paket", system, signatur = "ab".repeat(32), aktualisiertMs = update)

    private fun merkmal(p: String) =
        Trackermerkmal.lesen(welt.linien.g.von(Waechter.TRACKER_SCAN)!!.namen.getValue(p))!!

    @Test
    fun `Inventur ohne Ereignis, danach nur geaenderte Apps, neue Tracker nach Update = HINWEIS`() {
        apps = listOf(app("a"), app("b"), app("sys", system = true), app("de.ble1st.vigil"))
        befunde["a"] = Scanergebnis.Gefunden(setOf("appsflyer"))
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(listOf("a", "b"), gescannt)
        assertTrue(welt.zustaende().any { it.contains("1 Apps mit Trackern (1 Signaturen) von 2 Nutzer-Apps") })
        gescannt.clear()
        w.laufen()
        assertTrue(gescannt.isEmpty()) // Zwischenspeicher
        apps = listOf(app("a", update = 2), app("b"), app("neu"))
        befunde["a"] = Scanergebnis.Gefunden(setOf("appsflyer", "google_admob"))
        befunde["neu"] = Scanergebnis.Gefunden(setOf("sentry"))
        assertEquals(2, w.laufen().ereignisse)
        assertEquals(listOf("a", "neu"), gescannt)
        val e = welt.ereignisse.first { it.nutzlast["paket"] == "a" }
        assertEquals(Ereignisart.TRACKER_NEU, e.art)
        assertEquals(Meldestufe.HINWEIS, e.stufe)
        assertEquals("google_admob", e.nutzlast[BEFUND])
        assertEquals("Google AdMob (Werbung)", e.nutzlast[TEXT])
        // Update ohne neue Tracker: kein Ereignis
        apps = listOf(app("a", update = 3), app("b"), app("neu"))
        assertEquals(0, w.laufen().ereignisse)
    }

    @Test
    fun `Budget - Rest bleibt ausstehend, Fortsetzung angestossen, Inventur meldet auch spaeter nichts`() {
        dauerMs = 6_000L
        apps = (1..5).map { app("p$it") }
        befunde["p5"] = Scanergebnis.Gefunden(setOf("flurry"))
        w.laufen()
        assertEquals(listOf("p1", "p2"), gescannt) // 6 s + 6 s > 10 s Budget
        assertEquals(Scanstatus.AUSSTEHEND, merkmal("p3").status)
        assertEquals(1, fortgesetzt)
        assertTrue(welt.zustaende().none { it.startsWith("Tracker-Scan:") }) // Zusammenfassung erst am Ende
        w.laufen()
        w.laufen()
        assertEquals(Scanstatus.GEPRUEFT, merkmal("p5").status)
        assertTrue(welt.ereignisse.isEmpty())
        assertEquals(2, fortgesetzt) // zuletzt nichts mehr ausstehend ⇒ keine weitere Fortsetzung
        assertTrue(welt.zustaende().any { it.startsWith("Tracker-Scan: 1 Apps mit Trackern") })
    }

    @Test
    fun `fail-closed sichtbar - zu gross, Zeitlimit, unlesbar wird erneut versucht`() {
        apps = listOf(app("gross"), app("lahm"), app("kaputt"))
        befunde["gross"] = Scanergebnis.ZuGross
        befunde["kaputt"] = Scanergebnis.Unlesbar("Dexfehler")
        befunde["lahm"] = Scanergebnis.Zeitende
        w.laufen() // „gross“ zuerst (Einzelfrist), „kaputt“, „lahm“ ohne Einzelfrist ⇒ ausstehend
        assertEquals(Scanstatus.ZU_GROSS, merkmal("gross").status)
        assertEquals(Scanstatus.UNLESBAR, merkmal("kaputt").status)
        assertEquals(Scanstatus.AUSSTEHEND, merkmal("lahm").status)
        apps = listOf(app("lahm"), app("kaputt"))
        gescannt.clear()
        w.laufen() // „kaputt“ zuerst; „lahm“ wieder ohne Einzelfrist
        apps = listOf(app("lahm"))
        w.laufen() // jetzt erste App ⇒ Zeitlimit endgültig
        assertEquals(Scanstatus.ZEITLIMIT, merkmal("lahm").status)
        val b = Trackerbilanz.aus(welt.linien.g.von(Waechter.TRACKER_SCAN)!!)
        assertEquals(1, b.zuGross)
        assertTrue(b.text.contains("nicht geprüft 1"))
    }

    @Test
    fun `Scanner wirft - unlesbar, Leser oder Grundlinie unlesbar - Ausfall`() {
        val wirft = TrackerWaechter({ listOf(app("x")) }, { _, _ -> error("kaputt") }, "v", welt.umgebung)
        wirft.laufen()
        assertEquals(Scanstatus.UNLESBAR, merkmal("x").status)
        apps = null
        assertTrue(w.laufen().ausfall != null)
    }

    @Test
    fun `Merkmal - Hin und zurueck`() {
        val m = Trackermerkmal("5:abcd", Scanstatus.AUSSTEHEND, setOf("b", "a"), melden = true)
        assertEquals(m, Trackermerkmal.lesen(m.text))
        assertNull(Trackermerkmal.lesen("k=1|s=?"))
    }
}
