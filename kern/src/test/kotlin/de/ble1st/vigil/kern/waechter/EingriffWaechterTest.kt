package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.pair
import io.kotest.property.arbitrary.set
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **F-Eingriffswerkzeuge (1.1.0):** Erkennung (Paketliste, Metadaten, Zip-Einträge, Systembau), Grundlinie (TOFU),
 * Meldung je Befund genau einmal, keine Doppelmeldung nach Neustart/Update, Vertrauen mit Bindung, Budget und
 * Fortsetzung, unlesbar sichtbar, Ausfall.
 */
class EingriffWaechterTest {
    private val welt = WaechterWelt()
    private var apps: List<App>? = listOf(app("org.example.notiz"))
    private var bau: Systembau? = Systembau("release-keys", "user")

    /** Befunde des Prüfers je Paket (fehlt = unauffällig); [unlesbar] = Pakete, deren APK nicht lesbar ist. */
    private val apk = mutableMapOf<String, Map<Eingriffsbefund, String>>()
    private val unlesbar = mutableSetOf<String>()
    private val geprueft = mutableListOf<String>()
    private var dauerMs = 0L
    private var fortgesetzt = 0

    private val pruefer = Eingriffspruefer { a ->
        geprueft += a.paket
        welt.uhr.weiter(dauerMs)
        if (a.paket in unlesbar) {
            Eingriffsprobe.Unlesbar("Lesefehler")
        } else {
            Eingriffsprobe.Gelesen(apk[a.paket].orEmpty())
        }
    }

    private fun waechter() = EingriffWaechter({ apps }, pruefer, { bau }, EIGEN, welt.umgebung, { fortgesetzt++ })

    private val w = waechter()

    private fun app(paket: String, update: Long = 1, signatur: String = "aa".repeat(32), system: Boolean = false) = App(
        paket, "App $paket", system, signatur = signatur, aktualisiertMs = update, apks = listOf("/data/app/$paket"),
    )

    private fun werkzeug() = welt.ereignisse.filter { it.art == Ereignisart.EINGRIFFSWERKZEUG }

    private fun indiz() = welt.ereignisse.filter { it.art == Ereignisart.EINGRIFF_INDIZ }

    private fun merkmal(schluessel: String) =
        welt.linien.g.von(Waechter.EINGRIFFSWERKZEUGE)?.namen?.get(schluessel)?.let(Eingriffsmerkmal::lesen)

    private fun gadget(paket: String) =
        mapOf(Eingriffsbefund.FRIDA_GADGET to "APK-Eintrag lib/arm64-v8a/libfrida-gadget.so").also { apk[paket] = it }

    // --- Erkennung ---

    @Test
    fun `Erkennung - Zip-Eintraege, Metadaten, Paketliste und Systembau`() {
        val e = Eingriffserkennung
        assertEquals(Eingriffsbefund.FRIDA_GADGET, e.ausEintrag("lib/arm64-v8a/libfrida-gadget.so")?.first)
        assertEquals(Eingriffsbefund.FRIDA_GADGET, e.ausEintrag("lib/x86_64/libfrida-gadget-16.5.so")?.first)
        assertEquals(Eingriffsbefund.FRIDA_GADGET, e.ausEintrag("lib/armeabi-v7a/libfrida-gadget.config.so")?.first)
        assertEquals(Eingriffsbefund.XPOSED_MODUL, e.ausEintrag("assets/xposed_init")?.first)
        assertEquals(Eingriffsbefund.XPOSED_MODUL, e.ausEintrag("META-INF/xposed/java_init.list")?.first)
        assertEquals(Eingriffsbefund.LSPATCH, e.ausEintrag("assets/lspatch/config.json")?.first)
        listOf(
            "lib/arm64-v8a/libfrida.so", "assets/frida/libfrida-gadget.so", "lib/libfrida-gadget.so",
            "classes.dex", "assets/xposed_init.txt", "META-INF/MANIFEST.MF", "res/lspatch.xml",
        ).forEach { assertNull(e.ausEintrag(it), it) }
        val viele = e.ausEintraegen(
            sequenceOf("lib/x86/libfrida-gadget.so", "lib/arm64-v8a/libfrida-gadget.so", "assets/xposed_init"),
        )
        assertEquals("APK-Eintrag lib/arm64-v8a/libfrida-gadget.so", viele[Eingriffsbefund.FRIDA_GADGET])
        assertEquals(setOf(Eingriffsbefund.FRIDA_GADGET, Eingriffsbefund.XPOSED_MODUL), viele.keys)
        assertEquals(
            mapOf(Eingriffsbefund.XPOSED_MODUL to "Manifest-Eintrag xposedminversion"),
            e.ausMetadaten(listOf("com.google.android.gms.version", "xposedminversion", "xposedmodule")),
        )
        assertTrue(e.ausMetadaten(listOf("android.max_aspect", "xposed")).isEmpty())
        assertEquals(Eingriffsbefund.ROOT_VERWALTUNG, e.ausPaket("com.topjohnwu.magisk").keys.single())
        assertEquals("bekannter Paketname (LSPosed)", e.ausPaket("org.lsposed.manager").values.single())
        assertTrue(e.ausPaket("com.topjohnwu.magisk.fake").isEmpty())
        assertEquals(
            setOf(Eingriffsbefund.TEST_KEYS, Eingriffsbefund.ENTWICKLERBAU),
            e.ausSystembau(Systembau("dev-keys", "userdebug")).keys,
        )
        assertEquals(setOf(Eingriffsbefund.TEST_KEYS), e.ausSystembau(Systembau("release-keys,test-keys", "user")).keys)
        assertTrue(e.ausSystembau(Systembau("release-keys", "user")).isEmpty())
        assertTrue(e.ausSystembau(Systembau(null, null)).isEmpty())
    }

    @Test
    fun `Werkzeugliste - eindeutige Pakete, nur App-Befunde ohne APK-Pruefung`() {
        assertEquals(Werkzeugliste.ALLE.size, Werkzeugliste.ALLE.map { it.paket }.toSet().size)
        assertTrue(Werkzeugliste.ALLE.size >= 15)
        Werkzeugliste.ALLE.forEach { assertTrue(it.befund.app && !it.befund.ausApk, it.paket) }
        assertEquals(Eingriffsbefund.entries.size, Eingriffsbefund.entries.map { it.kurz }.toSet().size)
    }

    @Test
    fun `Merkmal - Text hin und zurueck, ungueltig ist null`() {
        val m = Eingriffsmerkmal(
            "5:abc", Eingriffsstatus.GEPRUEFT, setOf(Eingriffsbefund.FRIDA_GADGET, Eingriffsbefund.XPOSED_MODUL),
            setOf(Eingriffsbefund.FRIDA_GADGET), setOf(Eingriffsbefund.XPOSED_MODUL), "abcd", inventur = true,
        )
        assertEquals(m, Eingriffsmerkmal.lesen(m.text))
        assertEquals(setOf(Eingriffsbefund.FRIDA_GADGET), m.offen)
        val leer = Eingriffsmerkmal("1:-", Eingriffsstatus.AUSSTEHEND)
        assertEquals(leer, Eingriffsmerkmal.lesen("k=1:-|s=A|b=|m=|v=|t=|i=0"))
        assertNull(Eingriffsmerkmal.lesen("k=1|s=Q|b="))
        assertNull(Eingriffsmerkmal.lesen("k=1|s=O|b=Z"))
        assertNull(Eingriffsmerkmal.lesen("s=O"))
    }

    // --- Wächter ---

    @Test
    fun `erster Lauf - Grundlinie ohne Meldung, offene Befunde sichtbar, Systembau als Anzeichen`() {
        bau = Systembau("test-keys", "userdebug")
        apps = listOf(app("org.example.notiz"), app("com.topjohnwu.magisk"), app("com.spiel"))
        gadget("com.spiel")
        val b = w.laufen()
        assertEquals(0, b.ereignisse)
        assertTrue(welt.ereignisse.isEmpty())
        assertTrue("Grundlinie gesetzt: Apps 3, offene Befunde 3" in welt.zustaende(), welt.zustaende().toString())
        assertTrue("Offene Befunde: 3 (Systembau, com.spiel, com.topjohnwu.magisk)" in welt.zustaende())
        val g = welt.linien.g.von(Waechter.EINGRIFFSWERKZEUGE)!!
        assertEquals(setOf("com.spiel", "com.topjohnwu.magisk", EingriffWaechter.SYSTEM), g.gemeldet)
        assertEquals(setOf(Eingriffsbefund.FRIDA_GADGET), merkmal("com.spiel")?.bekannt)
        val bilanz = Eingriffsbilanz.aus(g)
        assertEquals(3, bilanz.apps)
        assertEquals(2, bilanz.offeneApps)
        assertTrue(bilanz.offenesSystem)
        // Zweiter Lauf, Neustart (neuer Wächter, gleiche Ablage): nichts.
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(0, waechter().laufen().ereignisse)
        assertEquals(listOf("org.example.notiz", "com.topjohnwu.magisk", "com.spiel").sorted(), geprueft.sorted())
    }

    @Test
    fun `neue App mit Xposed-Modul - GEFAHR einmal, nicht nach Neustart, nicht nach Update ohne neuen Befund`() {
        w.laufen()
        apps = apps!! + app("de.modul")
        apk["de.modul"] = mapOf(Eingriffsbefund.XPOSED_MODUL to "Manifest-Eintrag xposedmodule")
        assertEquals(1, w.laufen().ereignisse)
        val e = werkzeug().single()
        assertEquals(Meldestufe.GEFAHR, e.stufe)
        assertEquals("de.modul", e.nutzlast[PAKET])
        assertEquals("App de.modul", e.nutzlast[NAME])
        assertEquals(Eingriffsbefund.XPOSED_MODUL.text, e.nutzlast[BEFUND])
        assertEquals("Beleg: Manifest-Eintrag xposedmodule", e.nutzlast[DETAIL])
        assertEquals(Waechter.EINGRIFFSWERKZEUGE.titel, e.quelle)
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(0, waechter().laufen().ereignisse)
        // Update (neuer Schlüssel ⇒ neu geprüft), gleicher Befund: keine zweite Meldung.
        apps = apps!!.map { if (it.paket == "de.modul") it.copy(aktualisiertMs = 9) else it }
        val vorher = geprueft.count { it == "de.modul" }
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(vorher + 1, geprueft.count { it == "de.modul" })
        assertEquals(1, werkzeug().size)
    }

    @Test
    fun `Update bringt das Frida-Gadget in eine bekannte App - GEFAHR mit Beleg`() {
        w.laufen()
        gadget("org.example.notiz")
        assertEquals(0, w.laufen().ereignisse) // gleicher Schlüssel ⇒ nicht neu geprüft
        apps = listOf(app("org.example.notiz", update = 2))
        assertEquals(1, w.laufen().ereignisse)
        val t = Meldetexte.fuer(werkzeug().single())
        assertEquals("Eingriffswerkzeug: App org.example.notiz", t.titel)
        assertEquals("„App org.example.notiz“ ${Eingriffsbefund.FRIDA_GADGET.text}.", t.text)
        assertEquals(
            "Paket org.example.notiz · Beleg: APK-Eintrag lib/arm64-v8a/libfrida-gadget.so",
            t.detail,
        )
        assertTrue("vertrauen (mit PIN)" in t.wasTun && "deinstallieren" in t.wasTun, t.wasTun)
        // Gadget wieder weg und neu: meldet erneut (der Befund hatte die Grundlinie verlassen).
        apk.remove("org.example.notiz")
        apps = listOf(app("org.example.notiz", update = 3))
        w.laufen()
        gadget("org.example.notiz")
        apps = listOf(app("org.example.notiz", update = 4))
        w.laufen()
        assertEquals(2, werkzeug().size)
    }

    @Test
    fun `Root-Verwaltung nach der Grundlinie - sofort aus dem Paketnamen, auch ueber dem Budget`() {
        apps = (1..5).map { app("org.example.a$it") }
        w.laufen()
        dauerMs = EingriffWaechter.BUDGET_MS
        apps = apps!! + app("com.topjohnwu.magisk") + app("me.weishu.kernelsu") + app("com.zzz.neu")
        assertEquals(2, w.laufen().ereignisse)
        assertEquals(
            listOf("com.topjohnwu.magisk", "me.weishu.kernelsu"),
            werkzeug().map { it.nutzlast.getValue(PAKET) },
        )
        assertTrue(werkzeug().all { it.nutzlast[BEFUND] == Eingriffsbefund.ROOT_VERWALTUNG.text })
        assertEquals("Beleg: bekannter Paketname (Magisk)", werkzeug().first().nutzlast[DETAIL])
        // Nur die erste neue App wurde geprüft, der Rest steht aus – Fortsetzung angestoßen.
        assertEquals(Eingriffsstatus.AUSSTEHEND, merkmal("me.weishu.kernelsu")?.status)
        assertEquals(1, fortgesetzt)
        dauerMs = 0
        gadget("com.zzz.neu")
        w.laufen()
        assertEquals(3, werkzeug().size)
        assertEquals(Eingriffsbefund.FRIDA_GADGET.text, werkzeug().last().nutzlast[BEFUND])
        assertEquals(0, w.laufen().ereignisse)
    }

    @Test
    fun `Inventur ueber mehrere Laeufe - still, erst ein Update danach meldet`() {
        dauerMs = EingriffWaechter.BUDGET_MS
        apps = listOf(app("a.eins"), app("b.zwei"), app("c.drei"))
        gadget("c.drei")
        w.laufen()
        assertEquals(listOf("a.eins"), geprueft)
        assertEquals(1, fortgesetzt)
        assertTrue(merkmal("c.drei")!!.inventur)
        assertFalse(welt.zustaende().any { it.startsWith("Offene Befunde") || it.startsWith("Keine offenen") })
        w.laufen()
        w.laufen()
        assertTrue(welt.ereignisse.isEmpty())
        assertEquals(Eingriffsstatus.GEPRUEFT, merkmal("c.drei")?.status)
        assertFalse(merkmal("c.drei")!!.inventur)
        assertEquals(setOf(Eingriffsbefund.FRIDA_GADGET), merkmal("c.drei")?.bekannt)
        assertTrue("Offene Befunde: 1 (c.drei)" in welt.zustaende())
        // Ein Update während der Inventur beendet sie: der Befund meldet.
        welt.linien.g = Grundlinien()
        geprueft.clear()
        w.laufen()
        apps = listOf(app("a.eins"), app("b.zwei"), app("c.drei", update = 7))
        dauerMs = 0
        w.laufen()
        assertEquals(1, werkzeug().size)
    }

    @Test
    fun `Vertrauen mit PIN - still bei gleicher Signatur, neuer Befund oder neue Signatur meldet`() {
        w.laufen()
        apps = apps!! + app("de.dev")
        gadget("de.dev")
        w.laufen()
        assertEquals(1, werkzeug().size)
        assertTrue(w.bestaetigen("de.dev", Waechterlauf.MIT_PIN))
        assertTrue("als Werkzeug vertraut (mit PIN): de.dev" in welt.zustaende())
        assertEquals(emptySet<Eingriffsbefund>(), merkmal("de.dev")?.offen)
        assertFalse("de.dev" in welt.linien.g.von(Waechter.EINGRIFFSWERKZEUGE)!!.gemeldet)
        // Update, gleiche Signatur, gleicher Befund: still.
        apps = apps!!.map { if (it.paket == "de.dev") it.copy(aktualisiertMs = 2) else it }
        assertEquals(0, w.laufen().ereignisse)
        // Neuer Befund: meldet nur den neuen.
        apk["de.dev"] = apk.getValue("de.dev") + (Eingriffsbefund.XPOSED_MODUL to "APK-Eintrag assets/xposed_init")
        apps = apps!!.map { if (it.paket == "de.dev") it.copy(aktualisiertMs = 3) else it }
        assertEquals(1, w.laufen().ereignisse)
        assertEquals(Eingriffsbefund.XPOSED_MODUL.text, werkzeug().last().nutzlast[BEFUND])
        assertTrue(w.bestaetigen("de.dev", Waechterlauf.MIT_PIN))
        // Andere Signatur (anderer Herausgeber): das Vertrauen verfällt, beide Befunde melden.
        apps = apps!!.map { if (it.paket == "de.dev") it.copy(aktualisiertMs = 4, signatur = "bb".repeat(32)) else it }
        assertEquals(2, w.laufen().ereignisse)
        assertEquals(emptySet<Eingriffsbefund>(), merkmal("de.dev")?.vertraut)
        // Unbekanntes Paket oder ohne Befund: kein Vertrauen.
        assertFalse(w.bestaetigen("org.example.notiz", Waechterlauf.MIT_PIN))
        assertFalse(w.bestaetigen("gibt.es.nicht", Waechterlauf.MIT_PIN))
    }

    @Test
    fun `Systembau - Wechsel auf Test-Schluessel ist WARNUNG, vertrauen haelt ueber Systemupdates`() {
        w.laufen()
        bau = Systembau("test-keys", "user")
        assertEquals(1, w.laufen().ereignisse)
        val e = indiz().single()
        assertEquals(Meldestufe.WARNUNG, e.stufe)
        assertEquals(Eingriffsbefund.TEST_KEYS.text, e.nutzlast[BEFUND])
        assertEquals("Beleg: Systemeigenschaft ro.build.tags = test-keys", e.nutzlast[DETAIL])
        assertNull(e.nutzlast[PAKET])
        val t = Meldetexte.fuer(e)
        assertEquals("Anzeichen für verändertes System", t.titel)
        assertEquals("${Eingriffsbefund.TEST_KEYS.text}.", t.text)
        assertEquals("Beleg: Systemeigenschaft ro.build.tags = test-keys", t.detail)
        assertTrue(w.bestaetigen(EingriffWaechter.SYSTEM, Waechterlauf.MIT_PIN))
        assertTrue("als Werkzeug vertraut (mit PIN): Systembau" in welt.zustaende())
        bau = Systembau("test-keys", "user")
        assertEquals(0, w.laufen().ereignisse)
        bau = Systembau("test-keys", "userdebug")
        assertEquals(1, w.laufen().ereignisse)
        assertEquals(Eingriffsbefund.ENTWICKLERBAU.text, indiz().last().nutzlast[BEFUND])
        // Nicht lesbar: der letzte Stand bleibt, kein Ereignis.
        bau = null
        assertEquals(0, w.laufen().ereignisse)
        val beide = setOf(Eingriffsbefund.TEST_KEYS, Eingriffsbefund.ENTWICKLERBAU)
        assertEquals(beide, merkmal(EingriffWaechter.SYSTEM)?.befunde)
    }

    @Test
    fun `System-Apps - nur der Paketname, ohne Befund nicht in der Grundlinie`() {
        apps = listOf(app("com.android.settings", system = true), app("eu.chainfire.supersu", system = true))
        w.laufen()
        assertTrue(geprueft.isEmpty())
        assertNull(merkmal("com.android.settings"))
        assertEquals(setOf(Eingriffsbefund.ROOT_VERWALTUNG), merkmal("eu.chainfire.supersu")?.offen)
    }

    @Test
    fun `nicht lesbar - sichtbar, jeder Lauf versucht es erneut, nie unauffaellig`() {
        apps = listOf(app("org.example.notiz"), app("x.kaputt"))
        unlesbar += "x.kaputt"
        w.laufen()
        assertEquals(Eingriffsstatus.UNLESBAR, merkmal("x.kaputt")?.status)
        assertTrue("Keine offenen Befunde (Apps geprüft: 2, nicht prüfbar: 1)" in welt.zustaende())
        w.laufen()
        assertEquals(2, geprueft.count { it == "x.kaputt" })
        unlesbar.clear()
        gadget("x.kaputt")
        w.laufen()
        // Die erste Grundlinie war schon gesetzt, die App aber noch in der Inventur: still.
        assertTrue(welt.ereignisse.isEmpty())
        assertTrue("Offene Befunde: 1 (x.kaputt)" in welt.zustaende())
    }

    @Test
    fun `Deinstallation mit Befund - Zustandszeile, Neuinstallation meldet wieder`() {
        apps = listOf(app("org.example.notiz"), app("com.topjohnwu.magisk"))
        w.laufen()
        apps = listOf(app("org.example.notiz"))
        w.laufen()
        assertTrue("nicht mehr installiert: com.topjohnwu.magisk" in welt.zustaende(), welt.zustaende().toString())
        assertTrue("Keine offenen Befunde (Apps geprüft: 1)" in welt.zustaende())
        apps = listOf(app("org.example.notiz"), app("com.topjohnwu.magisk", update = 5))
        assertEquals(1, w.laufen().ereignisse)
        assertEquals(1, welt.zustaende().count { it.startsWith("nicht mehr installiert") })
    }

    @Test
    fun `Ausfall - Apps oder Grundlinie nicht lesbar, Wochenzeile nur mit offenen Befunden`() {
        apps = null
        assertEquals("Apps nicht lesbar", w.laufen().ausfall)
        apps = listOf(app("org.example.notiz"))
        welt.linien.wirft = true
        assertEquals("Grundlinie nicht lesbar", w.laufen().ausfall)
        welt.linien.wirft = false
        w.laufen()
        assertNull(EingriffWaechter.wochenzeile(welt.linien.g.von(Waechter.EINGRIFFSWERKZEUGE)))
        assertNull(EingriffWaechter.wochenzeile(null))
        apps = apps!! + app("org.lsposed.manager")
        w.laufen()
        assertEquals(
            "Offene Befunde: 1 (org.lsposed.manager)",
            EingriffWaechter.wochenzeile(welt.linien.g.von(Waechter.EINGRIFFSWERKZEUGE)),
        )
        val viele = (1..5).associate { "p$it" to setOf(Eingriffsbefund.FRIDA_GADGET) }
        assertEquals(
            "Offene Befunde: 5 (5 Pakete)",
            EingriffWaechter.zusammenfassung(Eingriffsbilanz(5, viele, emptyMap(), 0, 0)),
        )
    }

    @Test
    fun `Debug-Lauf mit zusaetzlichen Befunden - echte Pipeline, naechster normaler Lauf ohne sie`() {
        w.laufen()
        val beleg = "APK-Eintrag assets/lspatch/config.json"
        val zusatz = mapOf("org.example.notiz" to mapOf(Eingriffsbefund.LSPATCH to beleg))
        assertEquals(1, w.pruefen(bau, zusatz).ereignisse)
        assertEquals(Eingriffsbefund.LSPATCH.text, werkzeug().single().nutzlast[BEFUND])
        val system = mapOf(EingriffWaechter.SYSTEM to mapOf(Eingriffsbefund.TEST_KEYS to "Debug"))
        assertEquals(1, w.pruefen(bau, system).ereignisse)
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(emptySet<Eingriffsbefund>(), merkmal("org.example.notiz")?.befunde)
    }

    /**
     * **Eigenschaft (keine Doppelmeldung):** für jede Folge von APK-Befunden einer App (mit Updates, Neustarts des
     * Wächters dazwischen) meldet ein Befund genau dann, wenn er im Schritt neu ist (im Schritt davor fehlte) – die
     * erste Grundlinie meldet nie, ein Neustart nie.
     */
    @Test
    fun `Eigenschaft - ein Befund meldet genau beim Auftauchen, Grundlinie und Neustart still`() = fuerAlle(
        Arb.list(
            Arb.pair(
                Arb.set(Arb.element(Eingriffsbefund.entries.filter { it.ausApk }), 0..3),
                Arb.boolean(),
            ),
            1..20,
        ),
        durchlaeufe = 400,
    ) { schritte ->
        val welt = WaechterWelt()
        var befunde = emptySet<Eingriffsbefund>()
        var update = 0L
        val p = Eingriffspruefer { Eingriffsprobe.Gelesen(befunde.associateWith { "Beleg" }) }
        val liste = { listOf(App("de.probe", "Probe", false, signatur = "cc", aktualisiertMs = update)) }
        var waechter = EingriffWaechter(liste, p, { Systembau("release-keys", "user") }, EIGEN, welt.umgebung)
        var vorher = emptySet<Eingriffsbefund>()
        schritte.forEachIndexed { i, (jetzt, neustart) ->
            if (neustart) waechter = EingriffWaechter(liste, p, { Systembau(null, null) }, EIGEN, welt.umgebung)
            befunde = jetzt
            update++
            val n = welt.ereignisse.size
            waechter.laufen()
            val gemeldet = welt.ereignisse.drop(n).map { e ->
                Eingriffsbefund.entries.single { it.text == e.nutzlast[BEFUND] }
            }
            val erwartet = if (i == 0) emptySet() else jetzt - vorher
            assertEquals(erwartet, gemeldet.toSet(), "Schritt $i: $schritte")
            assertEquals(gemeldet.size, gemeldet.toSet().size)
            vorher = jetzt
        }
    }

    private companion object {
        const val EIGEN = "de.ble1st.vigil"
    }
}
