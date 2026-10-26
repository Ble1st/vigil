package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.ports.Appstand
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.NachweisArt
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.subsequence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Zero-Trust #12, App-Prüfung #13/#14, Berechtigungs-Wächter #15 – mit dem echten Änderungspfad. */
class AppWaechterTest {
    /** Wächter-Welt + Pfad-Welt + Apps. */
    private class Welt(var apps: List<App> = emptyList()) {
        val pfad = PfadWelt(fakten = Beispiele.fakten())
        val w = WaechterWelt()
        val mitteilungen = mutableListOf<Mitteilung>()
        var zeroTrustAn = true
        var guardAn = true
        val quellen = Appquellen({ apps }, { pfad.apps.lesen() }, Beispiele.VIGIL, { mitteilungen += it })
        val zeroTrust = ZeroTrustWaechter(quellen, w.umgebung, { zeroTrustAn }, { setOf(SMS) }) { p ->
            pfad.ausfuehren(Auftrag.Pakete(setOf(p), pausieren = true, herkunft = Herkunft.REAKTION))
        }
        val pruefung = AppPruefungWaechter(quellen, w.umgebung)
        val guard = BerechtigungsWaechter(quellen, w.umgebung, { guardAn }) { p, r ->
            pfad.ausfuehren(Auftrag.Rechte(p, r, entziehen = true, herkunft = Herkunft.REAKTION))
        }
    }

    @Test
    fun `W-07 Zero-Trust und Berechtigungen - Lesefehler beim Soll ist ein Ausfall, die Grundlinie bleibt`() {
        val welt = Welt(listOf(app("org.alt")))
        welt.zeroTrust.laufen()
        var wirft = false
        val z = ZeroTrustWaechter(
            welt.quellen, welt.w.umgebung, { if (wirft) error("Soll unlesbar") else true }, { emptySet() },
        ) { p -> welt.pfad.ausfuehren(Auftrag.Pakete(setOf(p), pausieren = true, herkunft = Herkunft.REAKTION)) }
        val guardAktiv = { if (wirft) error("Soll unlesbar") else true }
        val g = BerechtigungsWaechter(welt.quellen, welt.w.umgebung, guardAktiv) { p, r ->
            welt.pfad.ausfuehren(Auftrag.Rechte(p, r, entziehen = true, herkunft = Herkunft.REAKTION))
        }
        wirft = true
        assertTrue(z.laufen().ausfall != null)
        assertTrue(g.laufen().ausfall != null)
        assertTrue(welt.w.linien.g.von(Waechter.ZERO_TRUST) != null, "Grundlinie bleibt erhalten")
        assertTrue(welt.w.zustaende().none { it.contains("verworfen") })
        wirft = false
        assertEquals(null, z.laufen().ausfall)
    }

    @Test
    fun `Zero-Trust - erster Lauf Grundlinie, neue App ueber den Pfad pausiert, Mitteilung mit Freigeben`() {
        val welt = Welt(listOf(app("org.alt"), app("com.android.foo", system = true)))
        welt.zeroTrust.laufen()
        assertTrue(welt.pfad.pakete.aufrufe.isEmpty())
        assertTrue(welt.w.zustaende().single().startsWith("Zero-Trust an: 2 Pakete"))
        welt.apps = welt.apps + app("org.neu", "Neue App")
        val b = welt.zeroTrust.laufen()
        assertEquals(null, b.ausfall)
        assertEquals(listOf("pausieren:org.neu"), welt.pfad.pakete.aufrufe)
        assertEquals(setOf("org.neu"), welt.pfad.apps.stand.pausiert)
        val m = welt.mitteilungen.single()
        assertEquals("Neue App pausiert: Neue App", m.titel)
        assertEquals(Meldeziel.APPS, m.ziel)
        assertEquals("Freigeben", m.aktion)
        val kopf = welt.pfad.protokoll.zeilen.first()
        assertEquals(Zeilenart.VORGANG, kopf.art)
        assertEquals(Herkunft.REAKTION, kopf.herkunft)
        // zweiter Lauf: nichts Neues
        welt.zeroTrust.laufen()
        assertEquals(1, welt.pfad.pakete.aufrufe.size)
        // kein Ereignis: das liefert die App-Prüfung
        assertTrue(welt.w.ereignisse.isEmpty())
    }

    @Test
    fun `Zero-Trust - Notfall, SMS, freigegeben, vertraut und System nie, unlesbare Fakten = erneut versuchen`() {
        val welt = Welt(emptyList())
        welt.zeroTrust.laufen()
        welt.pfad.apps.stand = Appstand(freigegeben = setOf("org.frei"), vertraut = setOf("org.vertraut"))
        welt.apps = listOf(
            app(Beispiele.NOTFALL), app(SMS), app("org.frei"), app("org.vertraut"), app("com.sys", system = true),
        )
        welt.zeroTrust.laufen()
        assertTrue(welt.pfad.pakete.aufrufe.isEmpty())
        assertTrue(welt.w.zustaende().any { it.contains("geschützt (L3)") })
        welt.pfad.fakten = null
        welt.apps = welt.apps + app("org.spaeter")
        val b = welt.zeroTrust.laufen()
        assertTrue(b.ausfall.orEmpty().contains("org.spaeter"))
        welt.pfad.fakten = Beispiele.fakten()
        welt.zeroTrust.laufen()
        assertEquals(listOf("pausieren:org.spaeter"), welt.pfad.pakete.aufrufe)
    }

    @Test
    fun `Zero-Trust aus verwirft die Grundlinie, wieder an beginnt ohne Rueckwirkung`() {
        val welt = Welt(listOf(app("org.a")))
        welt.zeroTrust.laufen()
        welt.zeroTrustAn = false
        welt.apps = welt.apps + app("org.b")
        welt.zeroTrust.laufen()
        assertEquals(null, welt.w.linien.g.von(Waechter.ZERO_TRUST))
        welt.zeroTrustAn = true
        welt.zeroTrust.laufen()
        assertTrue(welt.pfad.pakete.aufrufe.isEmpty())
    }

    @Test
    fun `Protokoll-Haertung - Zustandszeilen und Ausfaelle nennen nie Anzeigenamen, lange Listen nur als Zahl`() {
        val welt = Welt(listOf(app("org.alt")))
        welt.zeroTrust.laufen()
        welt.apps = welt.apps + app("org.neu", name = "Geheimer Name")
        welt.zeroTrust.laufen()
        assertEquals(listOf("neue App pausiert: org.neu"), welt.w.zustaende().drop(1))
        assertTrue(welt.w.zustaende().none { it.contains("Geheimer") })

        // Fünf Apps lassen sich nicht beurteilen (Fakten unlesbar): der Ausfall nennt die Zahl, nicht die Liste.
        welt.apps = welt.apps + (1..5).map { app("org.n$it", name = "Name $it") }
        welt.pfad.fakten = null
        val b = welt.zeroTrust.laufen()
        assertEquals("Pausieren gescheitert: 5 Pakete", b.ausfall)
        assertTrue(welt.w.ausfaelle().none { it.contains("Name ") })
    }

    @Test
    fun `Berechtigungs-Waechter - Zustandszeile mit Paket und Kurzrechten, nie mit dem Anzeigenamen`() {
        val welt = Welt(
            listOf(
                app(
                    "org.sideload", name = "Geheime Taschenlampe", quelle = Appquelle.SIDELOAD,
                    angefordert = setOf(KAMERA, MIKRO, STANDORT, "android.permission.READ_SMS"),
                ),
            ),
        )
        welt.guard.laufen()
        val zeile = welt.w.zustaende().single()
        assertEquals("Rechte entzogen: org.sideload (4 Rechte)", zeile)
        // Die Mitteilung an den Nutzer darf den Namen tragen – sie ist kein Protokoll.
        assertTrue(welt.mitteilungen.single().titel.contains("Geheime Taschenlampe"))
    }

    /**
     * **K-1 (Feature-Test 3, 1.1.3):** Zustandszeile und Mitteilung nennen die Rechte mit Namen („Kamera“), nicht als
     * Kennung („CAMERA“); ein unbekanntes Recht bleibt beim Kurznamen (nie ein falscher Name).
     */
    @Test
    fun `K-1 Berechtigungs-Waechter - Rechte mit Namen statt Kennung`() {
        val welt = Welt(
            listOf(
                app(
                    "org.sideload", name = "Taschenlampe", quelle = Appquelle.SIDELOAD,
                    angefordert = setOf(KAMERA, MIKRO, "android.permission.POST_NOTIFICATIONS"),
                ),
            ),
        )
        welt.guard.laufen()
        val zeile = welt.w.zustaende().single()
        // Feature-Test 4 (1.1.4): in fester Folge nach Kennung (CAMERA < POST_NOTIFICATIONS < RECORD_AUDIO).
        assertEquals("Rechte entzogen: org.sideload (Kamera, Benachrichtigungen, Mikrofon)", zeile)
        assertEquals(
            "Vigil hat der auffälligen App „Taschenlampe“ gefährliche Rechte entzogen bzw. gesperrt " +
                "(Kamera, Benachrichtigungen, Mikrofon).",
            welt.mitteilungen.single().text,
        )
        assertEquals("Kamera", Rechtenamen.von(KAMERA))
        assertEquals("Mikrofon", Rechtenamen.von("RECORD_AUDIO"))
        val unbekannt = "android.permission.BODY_SENSORS_WRIST_TEMPERATURE"
        assertEquals("BODY_SENSORS_WRIST_TEMPERATURE", Rechtenamen.von(unbekannt))
        assertTrue(Rechtenamen.NAMEN.values.none { ", " in it || "(" in it || ")" in it })
        assertEquals(Rechtenamen.NAMEN.size, Rechtenamen.NAMEN.values.toSet().size)
    }

    /**
     * **Feature-Test 4 (1.1.4), Beobachtung Wochenbericht:** „Rechte entzogen: …lauscher (Notifications, Camera,
     * Microphone) (2×)“ und „… (Camera, Notifications, Microphone) (2×)“ – derselbe Sachverhalt in zwei Zeilen, nur
     * die Folge der Namen unterschied die Rohtexte (Kern-Text 1.1.3 nach deutschem Namen, Altform 1.1.2 nach der
     * gespeicherten Kennung). Jetzt eine Folge (nach Kennung) für jede Form, in jeder Reihenfolge der Eingabe.
     */
    @Test
    fun `Feature-Test 4 - Rechte in fester Folge nach Kennung, jede gespeicherte Form gleich`() {
        val heute = "Rechte entzogen: p (Kamera, Benachrichtigungen, Mikrofon)"
        listOf(
            "Rechte entzogen: p (CAMERA, POST_NOTIFICATIONS, RECORD_AUDIO)",
            "Rechte entzogen: p (RECORD_AUDIO, CAMERA, POST_NOTIFICATIONS)",
            "Rechte entzogen: p (Benachrichtigungen, Kamera, Mikrofon)",
            "Rechte entzogen: p (Mikrofon, CAMERA, Benachrichtigungen)",
            heute,
        ).forEach { assertEquals(heute, Rechtenamen.einheitlich(it), it) }
        assertEquals(
            listOf("Kamera", "Benachrichtigungen", "Mikrofon"),
            Rechtenamen.namen(listOf(MIKRO, "android.permission.POST_NOTIFICATIONS", KAMERA, KAMERA)),
        )
        // Unverändert: Zahl statt Liste, Fremdes, andere Zeilen; ein Recht ohne Namen bleibt Kennung (sortiert mit).
        listOf(
            "Rechte entzogen: p (4 Rechte)", "Rechte entzogen: p (Kamera, irgendwas)", "Rechte nicht entzogen: p – []",
            "Neustart (Startzähler 1 → 2): sauber heruntergefahren",
        ).forEach { assertEquals(it, Rechtenamen.einheitlich(it)) }
        assertEquals(
            "Rechte entzogen: p (BODY_SENSORS_WRIST_TEMPERATURE, Kamera)",
            Rechtenamen.einheitlich("Rechte entzogen: p (Kamera, BODY_SENSORS_WRIST_TEMPERATURE)"),
        )
    }

    /**
     * **PZ1** „Zero-Trust pausiert nie ein kritisches Paket“: beliebige neue Pakete (auch Startbildschirm, Telefon,
     * Tastatur, Installer, Notfall, Einstellungen, Vigil selbst, System- und Dritt-Apps) – über den echten Pfad (L3)
     * wird keines der kritischen je pausiert.
     */
    @Test
    fun `PZ1 Zero-Trust pausiert nie ein kritisches Paket`() = fuerAlle(
        Arb.subsequence(KANDIDATEN),
        Arb.list(Arb.boolean(), KANDIDATEN.size..KANDIDATEN.size),
        durchlaeufe = 500,
    ) { neu, system ->
        val welt = Welt(emptyList())
        welt.zeroTrust.laufen()
        welt.apps = neu.mapIndexed { i, p -> app(p, system = system[i]) }
        welt.zeroTrust.laufen()
        val pausiert = welt.pfad.pakete.pausiert
        assertTrue((pausiert intersect KRITISCH).isEmpty()) { "kritisch pausiert: $pausiert" }
        val erwartet = neu.filterIndexed { i, p -> !system[i] && p !in KRITISCH && p != SMS }.toSet()
        assertEquals(erwartet, pausiert)
    }

    /**
     * **PZ2** „Freigabe ohne frisches Token wird nie ausgeführt“: für jede Herkunft, jede Nachweis-Art und mit oder
     * ohne fremden Dienst gibt der Pfad eine pausierte App nur frei, wenn die Herkunft OBERFLAECHE ist und ein
     * gültiger, frischer Nachweis vorliegt (bei fremdem Dienst nur als Einmal-Token für genau diesen Auftrag).
     */
    @Test
    fun `PZ2 Freigabe ohne frisches Token wird nie ausgefuehrt`() = fuerAlle(
        Arb.enum<Herkunft>(),
        Arb.enum<NachweisArt>(),
        Arb.boolean(),
        durchlaeufe = 500,
    ) { herkunft, art, fremd ->
        val pfad = PfadWelt(fakten = Beispiele.fakten())
        pfad.pakete.pausiert += "org.a"
        val auftrag = Auftrag.Pakete(setOf("org.a"), pausieren = false, herkunft = herkunft)
        val n = pfad.nachweis(art)
        pfad.fremderDienst = fremd
        val e = pfad.ausfuehren(auftrag, Freigabe(nachweis = n))
        val darf = herkunft == Herkunft.OBERFLAECHE && !fremd && art in setOf(NachweisArt.GUELTIG, NachweisArt.ZU_KLEIN)
        assertEquals(darf, "freigeben:org.a" in pfad.pakete.aufrufe) { "$herkunft $art fremd=$fremd: $e" }
        if (!darf) assertTrue("org.a" in pfad.pakete.pausiert)
    }

    @Test
    fun `Freigabe mit Einmal-Token fuer genau diesen Auftrag, danach in der Freigabeliste`() {
        val pfad = PfadWelt(fakten = Beispiele.fakten())
        pfad.pakete.pausiert += "org.a"
        pfad.fremderDienst = true
        val auftrag = Auftrag.Pakete(setOf("org.a"), pausieren = false, herkunft = Herkunft.OBERFLAECHE)
        val n = pfad.nachweis(emptySet(), auftrag)
        val e = assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, pfad.ausfuehren(auftrag, Freigabe(nachweis = n)))
        assertTrue(e.sollBestaetigt)
        assertEquals(setOf("org.a"), pfad.apps.stand.freigegeben)
        assertFalse("org.a" in pfad.pakete.pausiert)
        // dasselbe Token ein zweites Mal: verbraucht
        pfad.pakete.pausiert += "org.a"
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, pfad.ausfuehren(auftrag, Freigabe(nachweis = n)))
    }

    @Test
    fun `Pfad fuer Apps - Kachel, Abgleich und lockernde Reaktion verweigert, Kopfzeile je Vorgang`() {
        val pfad = PfadWelt(fakten = Beispiele.fakten())
        val kachel = pfad.ausfuehren(Auftrag.Pakete(setOf("org.a"), true, Herkunft.KACHEL))
        val codes = assertInstanceOf(Ergebnis.Verweigert::class.java, kachel).codes
        assertEquals(listOf(Pruefcode.KACHEL_NUR_IN_APP), codes)
        val abgleich = pfad.ausfuehren(Auftrag.Pakete(setOf("org.a"), true, Herkunft.ABGLEICH))
        assertInstanceOf(Ergebnis.Verweigert::class.java, abgleich)
        val zurueck = Auftrag.Rechte("org.a", null, entziehen = false, herkunft = Herkunft.REAKTION)
        assertInstanceOf(Ergebnis.Verweigert::class.java, pfad.ausfuehren(zurueck))
        val vertrauen = Auftrag.Vertrauen("org.a", vertraut = true, herkunft = Herkunft.REAKTION)
        assertInstanceOf(Ergebnis.Verweigert::class.java, pfad.ausfuehren(vertrauen))
        assertTrue(pfad.pakete.aufrufe.isEmpty())
        assertEquals(4, pfad.protokoll.zeilen.size)
        assertTrue(pfad.protokoll.zeilen.all { it.ergebnis == Vorgangsentscheidung.VERWEIGERT.name })
        pfad.selbsttestBestanden = false
        val ohneTest = pfad.ausfuehren(Auftrag.Pakete(setOf("org.a"), true, Herkunft.REAKTION))
        assertInstanceOf(Ergebnis.Verweigert::class.java, ohneTest)
        assertTrue(pfad.pakete.aufrufe.isEmpty())
    }

    @Test
    fun `Vertrauen nur mit Nachweis, Rechte zurueckgeben nur mit Nachweis und nie erteilt`() {
        val pfad = PfadWelt(fakten = Beispiele.fakten())
        val vertrauen = Auftrag.Vertrauen("org.a", vertraut = true, herkunft = Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, pfad.ausfuehren(vertrauen))
        pfad.ausfuehren(vertrauen, Freigabe(nachweis = pfad.nachweis()))
        assertEquals(setOf("org.a"), pfad.apps.stand.vertraut)
        pfad.ausfuehren(Auftrag.Vertrauen("org.a", vertraut = false, herkunft = Herkunft.OBERFLAECHE))
        assertTrue(pfad.apps.stand.vertraut.isEmpty())
        pfad.pakete.gewaehrt["org.a"] = setOf(KAMERA)
        pfad.ausfuehren(Auftrag.Rechte("org.a", null, entziehen = true, herkunft = Herkunft.REAKTION))
        assertEquals(mapOf("org.a" to setOf(KAMERA)), pfad.apps.stand.entzogen)
        val zurueck = Auftrag.Rechte("org.a", null, entziehen = false, herkunft = Herkunft.OBERFLAECHE)
        pfad.ausfuehren(zurueck, Freigabe(nachweis = pfad.nachweis()))
        assertTrue(pfad.apps.stand.entzogen.isEmpty())
        // zurückgegeben heißt „dem Nutzer überlassen“, nicht erteilt
        assertTrue(pfad.pakete.gewaehrt["org.a"].orEmpty().isEmpty())
    }

    @Test
    fun `App-Pruefung - Grundlinie still, Sideload meldet einmal, neue Rechte nach Update, vertraut und System nie`() {
        val welt = Welt(listOf(app("org.alt", quelle = Appquelle.SIDELOAD)))
        welt.pruefung.laufen()
        assertTrue(welt.w.ereignisse.isEmpty())
        assertTrue(welt.w.zustaende().single().contains("davon 1 auffällig"))
        welt.apps = welt.apps + app("org.neu", "Neu", quelle = Appquelle.SIDELOAD, startsymbol = false) +
            app("com.sys", system = true, quelle = Appquelle.SIDELOAD)
        welt.pruefung.laufen()
        val e = welt.w.ereignisse.single()
        assertEquals(Ereignisart.APP_AUFFAELLIG, e.art)
        assertEquals("wurde ohne App-Store installiert; hat kein Startsymbol", e.nutzlast[BEFUND])
        welt.pruefung.laufen()
        assertEquals(1, welt.w.ereignisse.size)
        // Update fordert neu die Kamera an
        welt.apps = welt.apps.map { if (it.paket == "org.alt") it.copy(angefordert = setOf(KAMERA)) else it }
        welt.pruefung.laufen()
        val update = welt.w.ereignisse.last()
        assertTrue(update.nutzlast[BEFUND].orEmpty().contains(Appbefund.NEUE_RECHTE.text))
        welt.pruefung.laufen()
        assertEquals(2, welt.w.ereignisse.size)
        // vertraut: still
        welt.pfad.apps.stand = Appstand(vertraut = setOf("org.v"))
        welt.apps = welt.apps + app("org.v", overlay = true)
        welt.pruefung.laufen()
        assertEquals(2, welt.w.ereignisse.size)
    }

    @Test
    fun `E-1 Einzelheiten - Klartext ohne Paket und Enum-Namen, Altform lesbar, Entprell-Schluessel unveraendert`() {
        val welt = Welt(listOf(app("org.alt")))
        welt.pruefung.laufen()
        welt.apps = welt.apps + app("org.neu", "Neu", quelle = Appquelle.SIDELOAD, overlay = true)
        welt.pruefung.laufen()
        val e = welt.w.ereignisse.single()
        val detail = e.nutzlast.getValue(DETAIL)
        val erwartet = "Quelle: kein Installer (von Hand installiert) · Befunde: ohne App-Store, " +
            "Über anderen Apps einblenden"
        assertEquals(erwartet, detail)
        assertFalse(Regex("[A-Z_]{4,}").containsMatchIn(detail), detail)
        assertFalse("org.neu" in detail, "Paket steht nur in `paket`")
        // Altform bis 1.0.6 (gespeichert): gleiche Anzeige, das Paket nur einmal.
        val altform = "Paket org.neu · Quelle keine (sideload) · Befunde SIDELOAD, OVERLAY · neu angefordert CAMERA"
        val alt = e.copy(nutzlast = e.nutzlast + (DETAIL to altform))
        assertEquals("$detail · neu angefordert: CAMERA", Meldetexte.einzelheiten(alt))
        assertEquals("Paket org.neu · $detail · neu angefordert: CAMERA", Meldetexte.fuer(alt).detail)
        assertEquals(Meldetexte.fuer(e).detail, "Paket org.neu · $detail")
        // Duplikate: Entprell-Schlüssel (und damit die Benachrichtigungsnummer) hängt an Art, Paket und Befund-Text.
        assertEquals(alt.schluessel, e.schluessel)
        Appquelle.entries.forEach { q ->
            val alle = Appbefund.entries.joinToString()
            val t = Appdetail.lesbar("Quelle com.x (${q.name.lowercase()}) · Befunde $alle")
            assertFalse(Regex("[A-Z_]{4,}").containsMatchIn(t), t)
            assertEquals(t, Appdetail.lesbar(t), "neue Form bleibt unverändert")
        }
        assertEquals("Quelle ganz (anders) · Befunde FREMD", Appdetail.lesbar("Quelle ganz (anders) · Befunde FREMD"))
    }

    @Test
    fun `Berechtigungs-Waechter - nur verdaechtige Apps, nur entziehen, aus = nichts`() {
        val welt = Welt(
            listOf(
                app("org.harmlos", gewaehrt = setOf(KAMERA)),
                app("org.sideload", quelle = Appquelle.SIDELOAD, gewaehrt = setOf(KAMERA, MIKRO)),
                app(Beispiele.NOTFALL, quelle = Appquelle.SIDELOAD, gewaehrt = setOf(STANDORT)),
            ),
        )
        welt.guardAn = false
        welt.guard.laufen()
        assertTrue(welt.pfad.pakete.aufrufe.isEmpty())
        welt.guardAn = true
        welt.pfad.pakete.gewaehrt.putAll(welt.apps.associate { it.paket to it.gewaehrt })
        val b = welt.guard.laufen()
        assertEquals(null, b.ausfall)
        assertEquals(listOf("entziehen:org.sideload"), welt.pfad.pakete.aufrufe)
        assertEquals(setOf(KAMERA, MIKRO), welt.pfad.apps.stand.entzogen["org.sideload"])
        assertEquals("Rechte entzogen: org.sideload", welt.mitteilungen.single().titel)
    }

    @Test
    fun `Berechtigungs-Waechter - zurueckgegebenes Sensorrecht wird nicht erneut entzogen`() {
        val welt = Welt(listOf(app("org.sideload", quelle = Appquelle.SIDELOAD, gewaehrt = setOf(KAMERA, MIKRO))))
        welt.pfad.pakete.gewaehrt.putAll(welt.apps.associate { it.paket to it.gewaehrt })
        welt.guardAn = true
        welt.guard.laufen()
        assertEquals(setOf(KAMERA, MIKRO), welt.pfad.apps.stand.entzogen["org.sideload"])
        val zurueck = Auftrag.Rechte("org.sideload", setOf(KAMERA), entziehen = false, herkunft = Herkunft.OBERFLAECHE)
        val r = welt.pfad.ausfuehren(zurueck, Freigabe(welt.pfad.nachweis()))
        assertTrue(r is Ergebnis.Ausgefuehrt) { "$r" }
        assertEquals(setOf(KAMERA), welt.pfad.apps.stand.zurueckgegeben["org.sideload"])
        val aufrufe = welt.pfad.pakete.aufrufe.size
        welt.guard.laufen()
        assertEquals(aufrufe, welt.pfad.pakete.aufrufe.size, "zurückgegeben: kein erneuter Entzug")
        assertEquals(setOf(MIKRO), welt.pfad.apps.stand.entzogen["org.sideload"])
    }

    @Test
    fun `E-73 nie erteilte Rechte verdaechtiger Apps festnageln, vertraute nie, nur einmal`() {
        val welt = Welt(
            listOf(
                app("org.sideload", quelle = Appquelle.SIDELOAD, angefordert = setOf(KAMERA, MIKRO)),
                app("org.vertraut", quelle = Appquelle.SIDELOAD, angefordert = setOf(KAMERA)),
            ),
        )
        welt.pfad.apps.stand = Appstand(vertraut = setOf("org.vertraut"))
        welt.guardAn = true
        welt.guard.laufen()
        assertEquals(listOf("entziehen:org.sideload"), welt.pfad.pakete.aufrufe)
        assertEquals(setOf(KAMERA, MIKRO), welt.pfad.apps.stand.entzogen["org.sideload"])
        welt.guard.laufen()
        assertEquals(1, welt.pfad.pakete.aufrufe.size, "festgenagelt: kein zweiter Aufruf")
        // Reaktion an einer vertrauten App: der Pfad verweigert, nichts am Gerät.
        val auftrag = Auftrag.Rechte("org.vertraut", null, entziehen = true, herkunft = Herkunft.REAKTION)
        val r = welt.pfad.ausfuehren(auftrag)
        assertTrue(r is Ergebnis.Verweigert) { "$r" }
        assertEquals(1, welt.pfad.pakete.aufrufe.size)
    }

    /**
     * **PP1** „Berechtigungs-Wächter erteilt nie“: beliebige Apps (Sensorrechte, Quellen, Befunde, vertraut) – jeder
     * Rechte-Aufruf am Gerät ist ein Entzug, kein Paket hat danach mehr gewährte Rechte als vorher, und eine
     * Rückgabe aus einer Reaktion verweigert der Pfad.
     */
    @Test
    fun `PP1 Berechtigungs-Waechter erteilt nie`() = fuerAlle(Arb.list(APP_ARB, 0..6), durchlaeufe = 500) { apps ->
        val welt = Welt(apps.distinctBy { it.paket })
        welt.pfad.pakete.gewaehrt.putAll(welt.apps.associate { it.paket to it.gewaehrt })
        val vorher = welt.pfad.pakete.gewaehrt.toMap()
        welt.guard.laufen()
        assertTrue(welt.pfad.pakete.rechteAufrufe.all { it.second }) { "${welt.pfad.pakete.rechteAufrufe}" }
        welt.pfad.pakete.gewaehrt.forEach { (p, r) -> assertTrue(vorher[p].orEmpty().containsAll(r)) }
        welt.apps.forEach { a ->
            val zurueck = Auftrag.Rechte(a.paket, a.angefordert, entziehen = false, herkunft = Herkunft.REAKTION)
            welt.pfad.ausfuehren(zurueck)
        }
        assertTrue(welt.pfad.pakete.rechteAufrufe.all { it.second })
    }

    @Test
    fun `Appmerkmal Rundweg und Bewerter ohne System-Befunde`() {
        val m = Appmerkmal(setOf(Appbefund.OVERLAY, Appbefund.SIDELOAD), setOf(KAMERA))
        assertEquals(m, Appmerkmal.lesen(m.text))
        assertEquals(null, Appmerkmal.lesen("g=UNSINN|r="))
        assertTrue(AppBewerter.befunde(app("x", system = true, quelle = Appquelle.SIDELOAD), emptySet()).isEmpty())
        val neu = AppBewerter.befunde(app("x", angefordert = setOf(KAMERA)), emptySet())
        assertEquals(setOf(Appbefund.NEUE_RECHTE), neu)
        assertFalse(AppBewerter.verdaechtig(app("x", angefordert = setOf(KAMERA))))
        assertEquals("CAMERA", AppBewerter.kurz(KAMERA))
    }

    private companion object {
        const val SMS = "com.sms.app"
        const val KAMERA = "android.permission.CAMERA"
        const val MIKRO = "android.permission.RECORD_AUDIO"
        const val STANDORT = "android.permission.ACCESS_FINE_LOCATION"
        val KRITISCH = setOf(
            Beispiele.LAUNCHER, Beispiele.DIALER, Beispiele.GBOARD, Beispiele.INSTALLER, Beispiele.NOTFALL,
            Beispiele.VIGIL, "com.android.settings", "com.android.systemui",
        )
        val KANDIDATEN = (KRITISCH + setOf(SMS, "org.a", "org.b", "org.c")).sorted()
        val SENSOR = listOf(KAMERA, MIKRO, STANDORT, "android.permission.BODY_SENSORS", "android.permission.READ_SMS")

        val APP_ARB: Arb<App> = arbitrary {
            app(
                Arb.element(KANDIDATEN).bind(),
                system = Arb.boolean().bind(),
                quelle = Arb.enum<Appquelle>().bind(),
                startsymbol = Arb.boolean().bind(),
                overlay = Arb.boolean().bind(),
                angefordert = Arb.subsequence(SENSOR).bind().toSet(),
                gewaehrt = Arb.subsequence(SENSOR).bind().toSet(),
            )
        }

        @Suppress("LongParameterList")
        fun app(
            paket: String,
            name: String = paket,
            system: Boolean = false,
            quelle: Appquelle = Appquelle.STORE,
            startsymbol: Boolean = true,
            overlay: Boolean = false,
            angefordert: Set<String> = emptySet(),
            gewaehrt: Set<String> = emptySet(),
        ) = App(
            paket = paket,
            name = name,
            system = system,
            quelle = quelle,
            startsymbol = startsymbol,
            overlay = overlay,
            angefordert = angefordert,
            gewaehrt = gewaehrt,
        )
    }
}
