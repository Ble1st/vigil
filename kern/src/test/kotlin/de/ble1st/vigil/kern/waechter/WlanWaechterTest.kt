package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.ANMELDESEITE
import de.ble1st.vigil.kern.ereignis.BAND
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.FRUEHER
import de.ble1st.vigil.kern.ereignis.GESPERRT
import de.ble1st.vigil.kern.ereignis.MINDESTSICHERHEIT
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NETZ
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import de.ble1st.vigil.kern.ereignis.WLANSTANDARD
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Nachbildung der Wlanwache (`:laufzeit`) für die Tests: Verbindungen kommen (mit der Lage beim Verbinden) und gehen
 * (mit Ende), dazu Sperre, Richtlinien, Prozess- und Geräteneustart. Jede Verbindung bekommt einen neuen Handle wie
 * bei Android; nach einem Prozess-Neustart sind die Verbindungen „schon da“ (Beginn = Anmeldung), nach einem
 * Geräteneustart verbindet sich das Gerät mit neuem Handle neu (vor Vigil, `bekannt = false`).
 */
internal class Funkbild(private val welt: WaechterWelt) {
    val verbunden = linkedMapOf<Long, Wlanverbindung>()
    val getrennt = mutableListOf<Wlanverbindung>()
    var gesperrt = false
    var boot = 7L
    var mindest: Boolean? = false
    var konfigsperre: Boolean? = false
    var lesbar = true

    /**
     * I-1 (1.1.1): die Wache ist noch nicht bereit ([bereit] = `false`) bzw. Android hat für diese Verbindungen noch
     * keinen Rückruf geliefert ([ohneRueckruf] – sie fehlen in der Lage).
     */
    var bereit = true
    val ohneRueckruf = mutableSetOf<Long>()

    /** F-WLAN-Standortrecht (1.1.11): Schalter, Recht, Standortfunktion, gespeicherte WLANs; `null` = keine Angabe. */
    var ort: Wlanort? = null
    private var naechster = 100L

    private val jetzt: Long get() = welt.uhr.lauf

    fun verbinden(
        sicherheit: Wlansicherheit = Wlansicherheit.OFFEN,
        ssid: String? = null,
        frequenz: Int = FREQUENZ,
        anmeldeseite: Boolean = false,
    ): Long {
        val n = naechster++
        verbunden[n] = Wlanverbindung(
            n, sicherheit, jetzt, true, gesperrt, gesperrt, frequenz, Wlanstandard.N, !anmeldeseite, anmeldeseite, ssid,
        )
        return n
    }

    fun trennen(n: Long) {
        val v = verbunden.remove(n) ?: return
        getrennt += v.copy(endeLaufMs = jetzt)
        while (getrennt.size > HOECHSTENS_GETRENNT) getrennt.removeAt(0)
    }

    /** Alle Verbindungen trennen. */
    fun alleTrennen() = verbunden.keys.toList().forEach(::trennen)

    /** Prozess-Neustart: die Wache meldet sich neu an – jede Verbindung „schon da“, Liste der getrennten leer. */
    fun prozessNeustart() {
        getrennt.clear()
        verbunden.replaceAll { _, v -> v.copy(seitLaufMs = jetzt, bekannt = false, gesperrt = gesperrt) }
    }

    /** Geräteneustart: neuer `BOOT_COUNT`, Laufzeit von vorn; das Gerät verbindet sich (vor Vigil) mit neuem Handle. */
    fun geraeteneustart() {
        boot++
        welt.uhr.lauf = START
        getrennt.clear()
        val alt = verbunden.values.toList()
        verbunden.clear()
        alt.forEach { v ->
            val n = naechster++
            verbunden[n] = v.copy(netz = n, seitLaufMs = jetzt, bekannt = false, gesperrt = false)
        }
    }

    fun lage(): Wlanlage = Wlanlage(
        verbindungen = if (lesbar) verbunden.values.filter { it.netz !in ohneRueckruf } else null,
        getrennt = getrennt.toList(),
        mindestWirksam = mindest,
        konfigsperreWirksam = konfigsperre,
        boot = boot,
        bereit = bereit,
        ort = ort,
    )

    companion object {
        const val FREQUENZ = 2_437
        const val START = 1_000L
        const val HOECHSTENS_GETRENNT = 16
    }
}

/**
 * **F-WLAN-Wächter (1.1.0):** Grundlinie (TOFU), Stufen (offen gesperrt/entsperrt, WEP, OWE, Richtlinie umgangen),
 * Drossel je Eimer (24 h, Steigerung), Flattern ≤ 10 s, keine Doppelmeldung nach Prozess- und Geräteneustart
 * (Eigenschaft), mit lesbarem Netznamen Zwilling, Herabstufung und Vertrauen, Ausfall, Einordnung, Merkmale,
 * Wochenzeile, Texte und Reaktionen.
 */
class WlanWaechterTest {
    private val welt = WaechterWelt()
    private val bild = Funkbild(welt)
    private var mindestSoll: Boolean? = false
    private var konfigSoll: Boolean? = false
    private var w = neuerWaechter()

    private fun neuerWaechter() = WlanWaechter({ bild.lage() }, welt.umgebung) {
        mindestSoll?.let { m ->
            setOfNotNull(WlanWaechter.MINDEST_ID.takeIf { m }, WlanWaechter.KONFIG_ID.takeIf { konfigSoll == true })
        }
    }

    private fun weiter(s: Long) = welt.uhr.weiter(s * 1_000L)

    private fun laufen(): Laufbericht = w.laufen()

    private fun meldungen(): List<Ereignis> = welt.ereignisse.toList()

    private fun zeilen(): List<String> = welt.zustaende()

    private fun linie(): Grundlinie = checkNotNull(welt.linien.g.von(Waechter.WLAN_SICHERHEIT))

    /** Grundlinie ohne WLAN setzen; danach ist alles „entsperrt, nicht verbunden“. */
    private fun grundlinie() {
        laufen()
        assertEquals(listOf("Grundlinie gesetzt: keine WLAN-Verbindung"), zeilen())
        welt.befunde.clear()
    }

    @Test
    fun `erster Lauf setzt die Grundlinie ohne Meldung - das offene Emulator-WLAN steht nur im Zustand`() {
        bild.gesperrt = true
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(5)
        assertEquals(0, laufen().ereignisse)
        assertEquals(listOf("Grundlinie gesetzt: verbunden mit WLAN (offen)"), zeilen())
        val st = checkNotNull(Wlanstand.aus(linie()))
        assertEquals(Wlansicherheit.OFFEN, st.sicherheit)
        assertEquals(Wlanband.GHZ_2, st.band)
        assertEquals(Wlanstandard.N, st.standard)
        assertFalse(st.namenLesbar)
        assertEquals(Wlanohnemeldung.GRUNDLINIE, WlanWaechter.sitzungen(linie()).single().grund)
        // Weitere Läufe derselben Verbindung melden nichts; Trennen der Grundlinien-Sitzung ⇒ kein Listeneintrag.
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        bild.alleTrennen()
        weiter(15)
        laufen()
        assertTrue(WlanWaechter.sitzungen(linie()).isEmpty())
        assertNull(Wlanstand.aus(linie())?.sicherheit)
    }

    @Test
    fun `offen entsperrt - HINWEIS mit lesbaren Etiketten, kein Netzname, keine BSSID`() {
        grundlinie()
        bild.verbinden(Wlansicherheit.OFFEN, frequenz = 5_180)
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        val e = meldungen().single()
        assertEquals(Ereignisart.WLAN_UNSICHER, e.art)
        assertEquals(Meldestufe.HINWEIS, e.stufe)
        assertEquals(Waechter.WLAN_SICHERHEIT.titel, e.quelle)
        assertEquals(
            mapOf(
                SICHERHEIT to "offen", GESPERRT to "nein", MINDESTSICHERHEIT to "nein", BAND to "5 GHz",
                WLANSTANDARD to "Wi-Fi 4 (802.11n)", ANMELDESEITE to "nein",
            ),
            e.nutzlast,
        )
        assertEquals(
            "Das Gerät hat sich mit einem offenen WLAN ohne Verschlüsselung verbunden – bei entsperrtem Gerät. Ohne " +
                "Verschlüsselung kann jeder in der Nähe mitlesen, und wer das Netz betreibt oder unter gleichem " +
                "Namen vortäuscht („böser Zwilling“), kann Seiten fälschen.",
            Meldetexte.fuer(e).text,
        )
        assertEquals("Unsicheres WLAN verbunden", Meldetexte.fuer(e).titel)
        assertNull(Meldetexte.fuer(e).detail)
        // Weitere Läufe derselben Verbindung melden nichts.
        weiter(600)
        assertEquals(0, laufen().ereignisse)
    }

    @Test
    fun `offen gesperrt - WARNUNG ohne Zutun, mit Anmeldeseite`() {
        grundlinie()
        bild.gesperrt = true
        bild.verbinden(Wlansicherheit.OFFEN, anmeldeseite = true)
        weiter(2)
        laufen()
        val e = meldungen().single()
        assertEquals(Meldestufe.WARNUNG, e.stufe)
        assertEquals("ja", e.nutzlast[GESPERRT])
        assertEquals("ja", e.nutzlast[ANMELDESEITE])
        val t = Meldetexte.fuer(e).text
        assertTrue(t.startsWith("Das Gerät hat sich mit einem offenen WLAN ohne Verschlüsselung verbunden – bei " +
            "gesperrtem Gerät, also ohne dein Zutun."), t)
        assertTrue(t.endsWith("Das Netz verlangt eine Anmeldeseite – dort keine Passwörter eingeben, die du anderswo " +
            "nutzt."), t)
    }

    @Test
    fun `WEP ist immer WARNUNG, OWE nur HINWEIS, gesicherte Netze melden nie`() {
        grundlinie()
        val wep = bild.verbinden(Wlansicherheit.WEP)
        weiter(2)
        laufen()
        bild.trennen(wep)
        weiter(20)
        bild.gesperrt = true
        bild.verbinden(Wlansicherheit.OWE)
        weiter(2)
        laufen()
        listOf(Wlansicherheit.PSK, Wlansicherheit.SAE, Wlansicherheit.EAP, Wlansicherheit.UNBEKANNT).forEach {
            bild.alleTrennen()
            weiter(20)
            bild.verbinden(it)
            weiter(2)
            laufen()
        }
        assertEquals(listOf(Meldestufe.WARNUNG, Meldestufe.HINWEIS), meldungen().map { it.stufe })
        assertEquals(listOf("WEP", "Enhanced Open (OWE)"), meldungen().map { it.nutzlast[SICHERHEIT] })
        assertTrue(Meldetexte.fuer(meldungen()[0]).text.contains("WEP lässt sich in Minuten knacken"))
        assertTrue(Meldetexte.fuer(meldungen()[1]).text.contains("prüft aber nicht, wer das Netz betreibt"))
    }

    @Test
    fun `Nur gesicherte WLANs im Soll und wirksam - offen oder OWE ist GEFAHR, nur wirksam oder nur Soll normal`() {
        grundlinie()
        mindestSoll = true
        bild.mindest = true
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        val e = meldungen().single()
        assertEquals(Meldestufe.GEFAHR, e.stufe)
        assertEquals("ja", e.nutzlast[MINDESTSICHERHEIT])
        assertTrue(Meldetexte.fuer(e).text.endsWith("„Nur gesicherte WLANs“ ist eingeschaltet und wirksam – diese " +
            "Verbindung hätte Android nicht zulassen dürfen."))
        // Im Soll, aber nicht wirksam (Abgleich gescheitert): normale Stufe, Feld „nein“.
        bild.alleTrennen()
        weiter(20)
        bild.mindest = false
        bild.gesperrt = true
        bild.verbinden(Wlansicherheit.WEP)
        weiter(2)
        laufen()
        assertEquals(Meldestufe.WARNUNG, meldungen().last().stufe)
        assertEquals("nein", meldungen().last().nutzlast[MINDESTSICHERHEIT])
        // Wirksam, aber nicht im Soll (ein anderer Admin): normale Stufe.
        mindestSoll = false
        bild.mindest = true
        bild.alleTrennen()
        weiter(20)
        bild.verbinden(Wlansicherheit.OWE)
        weiter(2)
        laufen()
        assertEquals(Meldestufe.HINWEIS, meldungen().last().stufe)
        // Nicht lesbar ⇒ unbekannt.
        mindestSoll = null
        assertEquals(null, WlanBewerter.beides(null, true))
        assertEquals(false, WlanBewerter.beides(null, false))
    }

    @Test
    fun `Drossel - ohne Netznamen je Sicherheitsart einmal in 24 h, eine hoehere Stufe meldet nach`() {
        grundlinie()
        val a = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        bild.trennen(a)
        weiter(60)
        laufen()
        // Wieder entsperrt verbunden: schon gemeldet (gleiche Stufe).
        val b = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        assertEquals(1, meldungen().size)
        assertEquals(Wlanohnemeldung.SCHON_GEMELDET, WlanWaechter.sitzungen(linie()).first().grund)
        bild.trennen(b)
        weiter(60)
        // Gesperrt: höhere Stufe ⇒ meldet nach.
        bild.gesperrt = true
        val c = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        assertEquals(listOf(Meldestufe.HINWEIS, Meldestufe.WARNUNG), meldungen().map { it.stufe })
        // Gleiche Stufe innerhalb von 24 h: still; eine andere Sicherheitsart hat ihren eigenen Eimer.
        bild.trennen(c)
        weiter(3_600)
        val d = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        assertEquals(2, meldungen().size)
        bild.trennen(d)
        weiter(60)
        bild.verbinden(Wlansicherheit.WEP)
        weiter(2)
        laufen()
        assertEquals(3, meldungen().size)
        // Nach 24 h meldet offen wieder.
        bild.alleTrennen()
        weiter(24 * 3_600)
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        assertEquals(4, meldungen().size)
        assertEquals("offen", meldungen().last().nutzlast[SICHERHEIT])
    }

    @Test
    fun `Flattern - Wiederverbindung binnen 10 s setzt die Sitzung fort, spaeter ist es eine neue`() {
        grundlinie()
        bild.gesperrt = true
        val a = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        bild.trennen(a)
        weiter(2)
        laufen()
        weiter(4)
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        assertEquals(1, meldungen().size)
        val s = WlanWaechter.sitzungen(linie())
        assertEquals(1, s.size)
        assertTrue(s.single().offen)
        assertEquals(Meldestufe.WARNUNG, s.single().stufe)
        // Getrennt und 15 s später wieder: neue Sitzung (in 24 h schon gemeldet), die alte in der Liste.
        bild.alleTrennen()
        weiter(15)
        laufen()
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        assertEquals(1, meldungen().size)
        val zwei = WlanWaechter.sitzungen(linie())
        assertEquals(2, zwei.size)
        assertEquals(Wlanohnemeldung.SCHON_GEMELDET, zwei.first().grund)
        assertFalse(zwei.last().offen)
        // Dauer der ersten Sitzung: über das Flattern hinweg (2 + 2 + 4 + 2 + 15 s ab dem ersten Verbinden).
        assertTrue(zwei.last().sekunden >= 10, "${zwei.last().sekunden}")
    }

    @Test
    fun `Prozess- und Geraeteneustart - dieselbe Verbindung meldet nicht erneut, nach 24 h wieder`() {
        grundlinie()
        bild.gesperrt = true
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        assertEquals(1, meldungen().size)
        // Prozess-Neustart: neuer Wächter, die Wache meldet sich neu an – dieselbe Verbindung.
        bild.prozessNeustart()
        w = neuerWaechter()
        weiter(30)
        laufen()
        assertEquals(1, meldungen().size)
        assertEquals(1, WlanWaechter.sitzungen(linie()).count { it.offen })
        // Geräteneustart: dieselbe Verbindung vor Vigil („schon da“) – Feature-Test 2 (1.1.2): sie setzt die beim
        // Herunterfahren offene, schon gemeldete Sitzung fort (Bewertung bleibt, keine zweite Zeile in der Liste).
        weiter(600)
        bild.geraeteneustart()
        w = neuerWaechter()
        weiter(5)
        laufen()
        assertEquals(1, meldungen().size)
        val s = WlanWaechter.sitzungen(linie())
        val fort = s.single { it.offen }
        assertEquals(Meldestufe.WARNUNG, fort.stufe)
        assertNull(fort.grund)
        assertEquals(true, fort.gesperrt)
        assertTrue(fort.id.startsWith("${bild.boot}-"), fort.id)
        assertEquals(0, s.count { !it.offen })
        assertTrue(fort.sekunden >= 30, "${fort.sekunden}")
        // Nach 24 h ohne Lauf (Gerät lange aus): der nächste Neustart meldet wieder – die Lage ist nicht mehr dieselbe,
        // „schon da“ zählt wie gesperrt (ohne Zutun).
        welt.uhr.wand += 24 * 3_600_000L
        bild.geraeteneustart()
        w = neuerWaechter()
        weiter(5)
        laufen()
        assertEquals(2, meldungen().size)
        assertEquals(Meldestufe.WARNUNG, meldungen().last().stufe)
        assertEquals("unbekannt", meldungen().last().nutzlast[GESPERRT])
        assertEquals(
            "Das Gerät hat sich mit einem offenen WLAN ohne Verschlüsselung verbunden. Ohne Verschlüsselung kann " +
                "jeder in der Nähe mitlesen, und wer das Netz betreibt oder unter gleichem Namen vortäuscht („böser " +
                "Zwilling“), kann Seiten fälschen.",
            Meldetexte.fuer(meldungen().last()).text,
        )
    }

    /** Ein Schritt der Eigenschaft. */
    private enum class Schritt {
        OFFEN,
        WEP,
        OWE,
        GESICHERT,
        TRENNEN,
        SPERREN,
        ENTSPERREN,
        PROZESS,
        GERAET,
        MINUTE,
        STUNDE,
    }

    /**
     * Eine Zufallsfolge von Schritten gegen Wache, Wächter und Uhr; merkt je gemeldeter Verbindung die Zahl der
     * Meldungen und je Eimer (Sicherheitsart) Wanduhr und Stufe jeder Meldung.
     */
    private class Folge {
        val welt = WaechterWelt()
        val bild = Funkbild(welt)
        var w = WlanWaechter({ bild.lage() }, welt.umgebung).also { it.laufen() }
        val gemeldet = mutableMapOf<String, Int>()
        val eimer = mutableMapOf<String, MutableList<Pair<Long, Meldestufe>>>()

        fun schritt(s: Schritt) {
            when (s) {
                Schritt.OFFEN -> bild.verbinden(Wlansicherheit.OFFEN)
                Schritt.WEP -> bild.verbinden(Wlansicherheit.WEP)
                Schritt.OWE -> bild.verbinden(Wlansicherheit.OWE)
                Schritt.GESICHERT -> bild.verbinden(Wlansicherheit.PSK)
                Schritt.TRENNEN -> bild.alleTrennen()
                Schritt.SPERREN -> bild.gesperrt = true
                Schritt.ENTSPERREN -> bild.gesperrt = false
                Schritt.PROZESS -> neustart { bild.prozessNeustart() }
                Schritt.GERAET -> neustart { bild.geraeteneustart() }
                Schritt.MINUTE -> welt.uhr.weiter(60_000L)
                Schritt.STUNDE -> welt.uhr.weiter(3_600_000L)
            }
            welt.uhr.weiter(2_000L)
            lauf()
        }

        private fun neustart(was: () -> Unit) {
            was()
            w = WlanWaechter({ bild.lage() }, welt.umgebung)
        }

        private fun lauf() {
            val vorher = welt.ereignisse.size
            w.laufen()
            welt.ereignisse.drop(vorher).forEach { e ->
                val offen = WlanWaechter.sitzungen(welt.linien.g.von(Waechter.WLAN_SICHERHEIT))
                    .first { it.offen && it.stufe == e.stufe && it.sicherheit.text == e.nutzlast[SICHERHEIT] }
                gemeldet[offen.id] = (gemeldet[offen.id] ?: 0) + 1
                eimer.getOrPut(offen.sicherheit.kuerzel) { mutableListOf() } += welt.uhr.wand to e.stufe
            }
        }
    }

    @Test
    fun `Eigenschaft - je Eimer in 24 h nur steigende Stufen, jede Verbindung einmal, auch ueber Neustarts`() {
        fuerAlle(Arb.list(Arb.enum<Schritt>(), 5..40), durchlaeufe = 400) { schritte ->
            val f = Folge()
            schritte.forEach(f::schritt)
            assertTrue(f.gemeldet.values.all { it == 1 }) { "doppelt gemeldet: ${f.gemeldet} ($schritte)" }
            f.eimer.values.forEach { liste ->
                liste.zipWithNext().forEach { (a, b) ->
                    assertTrue(b.first - a.first >= WlanBewerter.DROSSEL_MS || b.second > a.second) {
                        "Doppelmeldung binnen 24 h: $liste ($schritte)"
                    }
                }
            }
            // Mindestens eine Folge meldet überhaupt (sonst prüfte die Eigenschaft nichts).
            if (schritte.containsAll(listOf(Schritt.OFFEN, Schritt.WEP))) assertTrue(f.eimer.isNotEmpty())
        }
    }

    /**
     * **I-1 (Feature-Test 1, 1.1.1):** der Lauf, der die Wache anmeldet, kam vor den ersten Rückrufen – Grundlinie
     * „keine WLAN-Verbindung“, drei Sekunden später WARNUNG für das längst verbundene offene „AndroidWifi“. Jetzt
     * wartet der Lauf (keine Grundlinie, keine Meldung, kein Ausfall), bis die Wache bereit ist.
     */
    @Test
    fun `I-1 Lauf vor dem ersten Rueckruf - keine Grundlinie, kein Ausfall, danach die offene Verbindung still`() {
        val n = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(600)
        bild.prozessNeustart()
        bild.bereit = false
        bild.ohneRueckruf += n
        val b = laufen()
        assertEquals(WlanWaechter.NICHT_BEREIT, b.text)
        assertEquals(0, b.ereignisse)
        assertTrue(zeilen().isEmpty())
        assertNull(welt.linien.g.von(Waechter.WLAN_SICHERHEIT))
        assertTrue(welt.ausfaelle().isEmpty())
        // Die Rückrufe kommen („schon da“), die Wache ist bereit.
        weiter(3)
        bild.ohneRueckruf.clear()
        bild.bereit = true
        assertEquals(0, laufen().ereignisse)
        assertEquals(listOf("Grundlinie gesetzt: verbunden mit WLAN (offen)"), zeilen())
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        assertTrue(meldungen().isEmpty())
    }

    /**
     * **I-1 (1.1.1), Sicherheitsnetz:** kam der Rückruf einer schon bei der Anmeldung bestehenden Verbindung erst nach
     * der ersten Grundlinie (die Wache wartete höchstens bis zur Obergrenze), gehört sie trotzdem zur Grundlinie – sie
     * begann nicht nach ihr.
     */
    @Test
    fun `I-1 Rueckruf erst nach der ersten Grundlinie - die schon bestehende Verbindung gehoert zur Grundlinie`() {
        bild.gesperrt = true
        val n = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(600)
        bild.prozessNeustart()
        bild.ohneRueckruf += n
        weiter(15)
        laufen()
        assertEquals(listOf("Grundlinie gesetzt: keine WLAN-Verbindung"), zeilen())
        bild.ohneRueckruf.clear()
        weiter(2)
        assertEquals(0, laufen().ereignisse)
        assertEquals(Wlanohnemeldung.GRUNDLINIE, WlanWaechter.sitzungen(linie()).single().grund)
        // Eine danach neu aufgebaute Verbindung ist dagegen neu und meldet wie immer.
        bild.trennen(n)
        weiter(15)
        laufen()
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        assertEquals(Meldestufe.WARNUNG, meldungen().single().stufe)
    }

    /**
     * **I-1 (1.1.1), Prozess-Neustart:** sah ein Lauf nach der Neuanmeldung die Verbindung noch nicht, bekam ihre
     * offene Sitzung ein Ende; kam die Verbindung danach wieder, blieb das Ende stehen – ein späterer Lauf schloss die
     * noch bestehende Verbindung ab, und nach Ablauf der 24-h-Drossel meldete der nächste sie ein zweites Mal.
     */
    @Test
    fun `I-1 Prozess-Neustart - ein Lauf ohne die Verbindung laesst ihre Sitzung nicht enden, keine Doppelmeldung`() {
        grundlinie()
        bild.gesperrt = true
        val n = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        weiter(60)
        bild.prozessNeustart()
        w = neuerWaechter()
        bild.ohneRueckruf += n
        laufen()
        bild.ohneRueckruf.clear()
        weiter(2)
        laufen()
        weiter(25L * 60 * 60)
        assertEquals(0, laufen().ereignisse)
        weiter(1)
        assertEquals(0, laufen().ereignisse)
        assertEquals(1, meldungen().size)
        assertTrue(WlanWaechter.sitzungen(linie()).single().offen)
    }

    private enum class Rueckrufschritt { LAUF_WARTET, LAUF_BEREIT, RUECKRUF, WARTEN, SPERREN }

    /**
     * **I-1 (1.1.1), Eigenschaft „Lauf vor dem ersten Rückruf“:** beliebig viele Verbindungen bestehen schon bei der
     * Anmeldung der Wache; Läufe kommen vor, zwischen und nach ihren Rückrufen, mit wartender oder (nach der
     * Obergrenze) schon bereiter Wache, gesperrt oder nicht. Keine dieser Verbindungen meldet je – sie waren nie neu.
     */
    @Test
    fun `Eigenschaft I-1 - schon bei der Anmeldung bestehende Verbindungen melden nie, egal wann der Rueckruf kommt`() {
        fuerAlle(
            Arb.list(Arb.enum<Wlansicherheit>(), 0..4),
            Arb.list(Arb.enum<Rueckrufschritt>(), 0..12),
            durchlaeufe = 400,
        ) { arten, schritte ->
            val welt = WaechterWelt()
            val f = Funkbild(welt)
            val n = arten.map { f.verbinden(it) }
            welt.uhr.weiter(60_000L)
            f.prozessNeustart()
            f.bereit = false
            f.ohneRueckruf += n
            val w = WlanWaechter({ f.lage() }, welt.umgebung)
            schritte.forEach { s ->
                when (s) {
                    Rueckrufschritt.LAUF_WARTET -> {
                        f.bereit = f.ohneRueckruf.isEmpty()
                        w.laufen()
                    }
                    Rueckrufschritt.LAUF_BEREIT -> {
                        f.bereit = true
                        w.laufen()
                    }
                    Rueckrufschritt.RUECKRUF -> f.ohneRueckruf.firstOrNull()?.let(f.ohneRueckruf::remove)
                    Rueckrufschritt.WARTEN -> welt.uhr.weiter(5_000L)
                    Rueckrufschritt.SPERREN -> f.gesperrt = !f.gesperrt
                }
            }
            f.ohneRueckruf.clear()
            f.bereit = true
            w.laufen()
            welt.uhr.weiter(30_000L)
            w.laufen()
            assertTrue(welt.ereignisse.isEmpty()) { "Fehlalarm: ${welt.ereignisse} ($arten, $schritte)" }
            val g = checkNotNull(welt.linien.g.von(Waechter.WLAN_SICHERHEIT))
            assertTrue(WlanWaechter.sitzungen(g).all { it.grund == Wlanohnemeldung.GRUNDLINIE }) { "$arten $schritte" }
        }
    }

    @Test
    fun `mit lesbarem Netznamen - offener Zwilling eines gesicherten Netzes ist GEFAHR, Herabstufung WARNUNG`() {
        grundlinie()
        val heim = bild.verbinden(Wlansicherheit.SAE, ssid = "\"Heimnetz\"")
        weiter(2)
        laufen()
        assertTrue(meldungen().isEmpty())
        bild.trennen(heim)
        weiter(60)
        // Derselbe Name, jetzt WPA2 statt WPA3: Herabstufung.
        val herab = bild.verbinden(Wlansicherheit.PSK, ssid = "\"Heimnetz\"")
        weiter(2)
        laufen()
        val h = meldungen().single()
        assertEquals(Ereignisart.WLAN_ZWILLING, h.art)
        assertEquals(Meldestufe.WARNUNG, h.stufe)
        assertEquals(Wlanbefund.HERABSTUFUNG.text, h.nutzlast[BEFUND])
        assertEquals("WPA3-Personal", h.nutzlast[FRUEHER])
        assertEquals("WPA/WPA2-Personal", h.nutzlast[SICHERHEIT])
        val k = checkNotNull(h.nutzlast[NETZ])
        assertEquals(Wlaneinordnung.schluessel("Heimnetz"), k)
        assertEquals("WLAN-Sicherheit herabgestuft", Meldetexte.fuer(h).titel)
        assertEquals(
            "Ein bekanntes WLAN nutzt eine schwächere Sicherheit als zuvor (zuvor WPA3-Personal, jetzt " +
                "WPA/WPA2-Personal) – bei entsperrtem Gerät. Muster einer Herabstufung: jemand erzwingt die ältere, " +
                "leichter angreifbare Verschlüsselung.",
            Meldetexte.fuer(h).text,
        )
        bild.trennen(herab)
        weiter(60)
        // Derselbe Name offen: Zwilling, GEFAHR – auch bei entsperrtem Gerät.
        bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"Heimnetz\"")
        weiter(2)
        laufen()
        val z = meldungen().last()
        assertEquals(Ereignisart.WLAN_ZWILLING, z.art)
        assertEquals(Meldestufe.GEFAHR, z.stufe)
        assertEquals("Möglicher WLAN-Zwilling", Meldetexte.fuer(z).titel)
        assertTrue(Meldetexte.fuer(z).text.startsWith("Das Gerät hat sich mit einem WLAN gleichen Namens wie ein " +
            "bisher gesichertes Netz verbunden (zuvor WPA3-Personal, jetzt offen) – bei entsperrtem Gerät."))
        // Ein fremdes offenes Netz mit lesbarem Namen ist nur unsicher.
        bild.alleTrennen()
        weiter(60)
        bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"Cafe\"")
        weiter(2)
        laufen()
        assertEquals(Ereignisart.WLAN_UNSICHER, meldungen().last().art)
        assertEquals(Wlaneinordnung.schluessel("Cafe"), meldungen().last().nutzlast[NETZ])
        // Der Netzname steht nirgends in der Grundlinie und in keiner Nutzlast.
        val alles = linie().namen.toString() + linie().bekannt + meldungen().map { it.nutzlast }
        assertFalse("Heimnetz" in alles || "Cafe" in alles, alles)
    }

    @Test
    fun `Vertrauen - nur mit Netzschluessel, gebunden an Schluessel und Sicherheitsart`() {
        grundlinie()
        val gast = bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"Gastnetz\"")
        weiter(2)
        laufen()
        assertEquals(1, meldungen().size)
        val k = Wlaneinordnung.schluessel("Gastnetz")
        assertTrue(w.bestaetigen(k, "mit PIN"))
        assertEquals("als WLAN vertraut (mit PIN): Netz ‹$k› (offen)", zeilen().last())
        assertTrue(k + "-o" in Wlanvertrauen.alle(linie()))
        assertTrue(linie().gemeldet.isEmpty())
        bild.trennen(gast)
        weiter(25 * 3_600)
        bild.gesperrt = true
        val wieder = bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"Gastnetz\"")
        weiter(2)
        laufen()
        assertEquals(1, meldungen().size)
        assertEquals(Wlanohnemeldung.VERTRAUT, WlanWaechter.sitzungen(linie()).first { it.offen }.grund)
        // Dasselbe Netz mit WEP ist nicht vertraut.
        bild.trennen(wieder)
        weiter(60)
        bild.verbinden(Wlansicherheit.WEP, ssid = "\"Gastnetz\"")
        weiter(2)
        laufen()
        assertEquals(2, meldungen().size)
        // Ohne Netzschlüssel: kein Vertrauen.
        bild.alleTrennen()
        weiter(60)
        bild.verbinden(Wlansicherheit.OWE)
        weiter(2)
        laufen()
        assertFalse(w.bestaetigen("*-e", "mit PIN"))
        assertFalse(w.bestaetigen("unbekannt", "mit PIN"))
        // Mit Art im Schlüssel (wie die Oberfläche ihn übergibt).
        assertTrue(w.bestaetigen("$k-w", "mit PIN"))
        assertTrue(k + "-w" in Wlanvertrauen.alle(linie()))
    }

    @Test
    fun `Ausfall - Wache nicht angemeldet oder Grundlinie unlesbar, nie still`() {
        bild.lesbar = false
        val b = laufen()
        assertEquals("WLAN-Verbindungen nicht lesbar", b.ausfall)
        bild.lesbar = true
        welt.linien.wirft = true
        assertEquals("Grundlinie nicht lesbar", laufen().ausfall)
        assertTrue(meldungen().isEmpty())
    }

    @Test
    fun `Einordnung - Netzname ohne Anfuehrungszeichen, geschwaerzt null, Schluessel ist ein Pruefwert`() {
        assertEquals("Heimnetz", Wlaneinordnung.name("\"Heimnetz\""))
        assertEquals("0a1b2c", Wlaneinordnung.name("0a1b2c"))
        assertNull(Wlaneinordnung.name("<unknown ssid>"))
        assertNull(Wlaneinordnung.name(""))
        assertNull(Wlaneinordnung.name(null))
        assertNull(Wlanverbindung(1, Wlansicherheit.OFFEN, 0, ssid = "<unknown ssid>").schluessel)
        val k = Wlaneinordnung.schluessel("Heimnetz")
        assertEquals(16, k.length)
        assertTrue(k.all { it in '0'..'9' || it in 'a'..'f' })
        assertFalse(Wlanverbindung(1, Wlansicherheit.OFFEN, 0, ssid = "\"Heimnetz\"").toString().contains("Heimnetz"))
        assertEquals(Wlanband.GHZ_2, Wlanband.aus(2_412))
        assertEquals(Wlanband.GHZ_5, Wlanband.aus(5_180))
        assertEquals(Wlanband.GHZ_6, Wlanband.aus(5_955))
        assertEquals(Wlanband.GHZ_60, Wlanband.aus(60_480))
        assertNull(Wlanband.aus(-1))
        assertNull(Wlanband.aus(null))
        assertTrue(Wlansicherheit.PSK.schwaecherAls(Wlansicherheit.SAE))
        assertFalse(Wlansicherheit.UNBEKANNT.schwaecherAls(Wlansicherheit.SAE))
        assertEquals(setOf(Wlansicherheit.OFFEN, Wlansicherheit.WEP, Wlansicherheit.OWE),
            Wlansicherheit.entries.filter { it.meldbar }.toSet())
    }

    @Test
    fun `Merkmale - Text und Lesen ergeben dasselbe, Kuerzel eindeutig`() {
        val s = Wlansitzung(
            "7-101", Wlansicherheit.OWE, 1_000, 30, "a1b2c3d4e5f60718", Wlanband.GHZ_6, Wlanstandard.AX, true, true,
            false, Wlanbefund.ZWILLING, Wlansicherheit.SAE, Meldestufe.GEFAHR, null, true, 7, 500, 900,
        )
        assertEquals(s, Wlansitzung.lesen(s.text))
        val leer = Wlansitzung("7-102", Wlansicherheit.OFFEN, 1)
        assertEquals(leer, Wlansitzung.lesen(leer.text))
        assertEquals(Wlandrossel(5, Meldestufe.WARNUNG), Wlandrossel.lesen(Wlandrossel(5, Meldestufe.WARNUNG).text))
        val st = Wlanstand(Wlansicherheit.PSK, Wlanband.GHZ_5, Wlanstandard.AC, true, false, 9, true, false, null)
        assertEquals(st, Wlanstand.lesen(st.text))
        assertEquals(Netzverlauf(Wlansicherheit.SAE, 3), Netzverlauf.lesen(Netzverlauf(Wlansicherheit.SAE, 3).text))
        assertEquals(Wlansicherheit.SAE, Netzverlauf(Wlansicherheit.PSK, 1).mit(Wlansicherheit.SAE, 2).staerkste)
        assertEquals(Wlansicherheit.SAE, Netzverlauf(Wlansicherheit.SAE, 1).mit(Wlansicherheit.OFFEN, 2).staerkste)
        listOf(
            Wlansicherheit.entries.map { it.kuerzel }, Wlanband.entries.map { it.kuerzel },
            Wlanstandard.entries.map { it.kuerzel }, Wlanbefund.entries.map { it.kuerzel },
            Wlanohnemeldung.entries.map { it.kurz },
        ).forEach { assertEquals(it.size, it.toSet().size) }
        assertEquals(Wlansicherheit.entries.size, Wlansicherheit.entries.map { it.text }.toSet().size)
    }

    @Test
    fun `Wochenzeile - je Lage nur bei Vorkommen, ohne Grundlinie und vertraute`() {
        grundlinie()
        assertNull(WlanWaechter.wochenzeile(linie(), welt.uhr.wand))
        val a = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        laufen()
        bild.trennen(a)
        weiter(20)
        bild.gesperrt = true
        bild.verbinden(Wlansicherheit.WEP)
        weiter(2)
        laufen()
        assertEquals(
            "Unsichere WLAN-Verbindungen der letzten 7 Tage: 1× bei gesperrtem Gerät, 1× bei entsperrtem Gerät",
            WlanWaechter.wochenzeile(linie(), welt.uhr.wand),
        )
        assertNull(WlanWaechter.wochenzeile(linie(), welt.uhr.wand + 8 * 24 * 3_600_000L))
        assertEquals(1, WlanWaechter.gemeldet(linie()).size)
    }

    @Test
    fun `Liste - hoechstens 20 beendete Sitzungen und 30 Tage`() {
        grundlinie()
        repeat(25) {
            val n = bild.verbinden(Wlansicherheit.OFFEN)
            weiter(2)
            laufen()
            bild.trennen(n)
            weiter(20)
            laufen()
        }
        assertEquals(WlanBewerter.HOECHSTENS, WlanWaechter.sitzungen(linie()).count { !it.offen })
        welt.uhr.weiter(31L * 24 * 3_600_000L)
        laufen()
        assertTrue(WlanWaechter.sitzungen(linie()).isEmpty())
    }

    @Test
    fun `Texte - Grundlinie, unbekannte Sicherheit, Zwilling ohne Lage`() {
        assertEquals("Grundlinie gesetzt: keine WLAN-Verbindung", WlanWaechter.grundlinientext(null))
        assertEquals(
            "Grundlinie gesetzt: verbunden mit WLAN (WPA3-Personal)",
            WlanWaechter.grundlinientext(Wlanstand(Wlansicherheit.SAE)),
        )
        assertEquals(
            "Das Gerät hat sich mit einem unsicheren WLAN verbunden.",
            Meldetexte.wlantext(mapOf(SICHERHEIT to "x")),
        )
        val z = Meldetexte.zwillingstext(
            mapOf(BEFUND to Wlanbefund.ZWILLING.text, SICHERHEIT to "WEP", FRUEHER to "WPA/WPA2-Personal"),
        )
        assertEquals(
            "Das Gerät hat sich mit einem WLAN gleichen Namens wie ein bisher gesichertes Netz verbunden (zuvor " +
                "WPA/WPA2-Personal, jetzt WEP). Muster eines „bösen Zwillings“: jemand täuscht den bekannten " +
                "Netznamen ohne Passwort vor.",
            z,
        )
    }

    @Test
    fun `Reaktionen - nur Grundmenge, Standard Melden, Richtlinie und WLAN aus waehlbar, kein Paket`() {
        listOf(Ereignisart.WLAN_UNSICHER, Ereignisart.WLAN_ZWILLING).forEach { a ->
            assertEquals(Reaktionstabelle.GRUNDMENGE, Reaktionstabelle.erlaubt(a))
            assertEquals(setOf(Reaktion(Aktion.MELDEN)), Reaktionstabelle.standard(a))
            val erlaubt = Reaktionstabelle.erlaubt(a)
            assertTrue(Aktion.WLAN_AUS in erlaubt && Aktion.RICHTLINIE_EIN in erlaubt)
            assertFalse(Aktion.PAKETE_PAUSIEREN in erlaubt || Aktion.SPERREN in erlaubt)
        }
        assertEquals(Meldestufe.WARNUNG, Ereignisart.WLAN_UNSICHER.stufe)
        assertEquals(Meldestufe.GEFAHR, Ereignisart.WLAN_ZWILLING.stufe)
    }
}
