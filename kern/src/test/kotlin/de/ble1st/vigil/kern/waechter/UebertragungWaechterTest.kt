package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.AUFLOESUNG
import de.ble1st.vigil.kern.ereignis.BILDSCHIRM
import de.ble1st.vigil.kern.ereignis.BILDSCHIRMAUFNAHME
import de.ble1st.vigil.kern.ereignis.DISPLAYART
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.GESPERRT
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.SICHER
import de.ble1st.vigil.kern.ereignis.ZIEL
import de.ble1st.vigil.kern.modell.KatalogId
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
 * Nachbildung der Displaywache (`:laufzeit`) für die Tests: Displays kommen und gehen (mit der Lage beim Erscheinen),
 * entfernte merkt sie mit Dauer, dazu die Aufnahme, Sperre, Bildschirm, Prozess- und Geräteneustart. Jede Verbindung
 * trägt eine Nummer ([instanz]; wie im Bewerter: ein Schlüssel, solange ein Display mit ihm da ist) und die Sperrphase
 * ihres Erscheinens bzw. ihrer Neuanmeldung ([phaseVon]) – die Eigenschaft prüft je Verbindung und Phase.
 */
private class Anzeigebild(private val welt: WaechterWelt) {
    class Eintrag(
        var roh: Displayroh,
        val art: Displayart,
        var seit: Long,
        var bekannt: Boolean,
        val g: Boolean?,
        val a: Boolean?,
    )

    val ziele = linkedMapOf<Int, Eintrag>()
    val entfernt = mutableListOf<Displaysicht>()
    var aufnahme: Displaysicht? = null
    var gesperrt = false
    var aus = false
    var phaseSeit: Long? = null
    var phaseBekannt = true
    var boot = 7L
    var n5 = false
    var lesbar = true
    var phaseNr = 0
    private var naechsteId = 2
    private var naechsteInstanz = 1

    /** Schlüssel → Nummer der jüngsten Verbindung; Verbindung → Sperrphase beim Erscheinen (0 = entsperrt). */
    val instanz = mutableMapOf<String, Int>()
    val phaseVon = mutableMapOf<Int, Int>()

    private fun da(k: String): Boolean = ziele.values.any { Displayeinordnung.schluessel(it.roh) == k } ||
        (k == Displayeinordnung.AUFNAHME_SCHLUESSEL && aufnahme != null)

    private fun verbinden(k: String) {
        if (da(k)) return
        instanz[k] = naechsteInstanz
        phaseVon[naechsteInstanz++] = if (gesperrt) phaseNr else 0
    }

    /** Neu angemeldet (Neustart): der Bewerter sieht die Lage der Anmeldung. */
    private fun neuAngemeldet() {
        (ziele.values.map { Displayeinordnung.schluessel(it.roh) } + listOfNotNull(aufnahme?.schluessel)).forEach { k ->
            instanz[k]?.let { phaseVon[it] = if (gesperrt) phaseNr else 0 }
        }
    }

    private val jetzt: Long get() = welt.uhr.lauf

    fun anstecken(
        name: String = "Living room TV",
        sicher: Boolean = false,
        hersteller: String? = "SAM:7:2020",
        art: Displayart = if (hersteller != null) Displayart.EXTERN else Displayart.VIRTUELL,
    ): Int {
        val id = naechsteId++
        val roh = Displayroh(id, name, BREITE, HOEHE, praesentation = true, sicher = sicher, hersteller = hersteller)
        verbinden(Displayeinordnung.schluessel(roh))
        ziele[id] = Eintrag(roh, art, jetzt, true, gesperrt, aus)
        return id
    }

    fun abziehen(id: Int) {
        val e = ziele.remove(id) ?: return
        entfernt += sicht(e).copy(endeLaufMs = jetzt)
    }

    fun sicher(id: Int, sicher: Boolean) {
        ziele[id]?.let { it.roh = it.roh.copy(sicher = sicher) }
    }

    fun aufnahme(an: Boolean) {
        val alt = aufnahme
        if (an && alt == null) {
            verbinden(Displayeinordnung.AUFNAHME_SCHLUESSEL)
            aufnahme = Displaysicht(null, Displayart.AUFNAHME, jetzt, true, gesperrt, aus)
        }
        if (!an && alt != null) {
            entfernt += alt.copy(endeLaufMs = jetzt)
            aufnahme = null
        }
    }

    /** Bildschirm aus und sofort gesperrt (Ein/Aus-Taste sperrt sofort). */
    fun ausschalten() {
        aus = true
        if (phaseSeit == null) {
            phaseSeit = jetzt
            phaseBekannt = true
            phaseNr++
        }
        gesperrt = true
    }

    /** Bildschirm an, Gerät bleibt gesperrt (Sperrbildschirm). */
    fun einschalten() {
        aus = false
    }

    fun entsperren() {
        aus = false
        gesperrt = false
        phaseSeit = null
    }

    /** Prozess-Neustart: die Wache meldet sich neu an – jedes Ziel „schon da“ (Beginn = Anmeldung), Liste leer. */
    fun prozessNeustart() {
        entfernt.clear()
        ziele.values.forEach {
            it.seit = jetzt
            it.bekannt = false
        }
        aufnahme = aufnahme?.copy(seitLaufMs = jetzt, bekannt = false, gesperrt = gesperrt, aus = aus)
        if (gesperrt) {
            phaseSeit = jetzt
            phaseBekannt = false
        }
        neuAngemeldet()
    }

    /** Geräteneustart: neuer `BOOT_COUNT`, Laufzeit von vorn, gesperrt; verbundene Displays bleiben (angemeldet). */
    fun geraeteneustart() {
        boot++
        welt.uhr.lauf = START
        entfernt.clear()
        ziele.values.forEach {
            it.seit = jetzt
            it.bekannt = false
        }
        aufnahme = null
        gesperrt = true
        aus = true
        phaseSeit = jetzt
        phaseBekannt = false
        phaseNr++
        neuAngemeldet()
    }

    private fun sicht(e: Eintrag) = Displaysicht(
        e.roh, e.art, e.seit, e.bekannt, if (e.bekannt) e.g else gesperrt, if (e.bekannt) e.a else aus,
    )

    fun lage(): Uebertragungslage = Uebertragungslage(
        ziele = if (lesbar) ziele.values.map(::sicht) + listOfNotNull(aufnahme) else null,
        entfernt = entfernt.toList(),
        eingebaut = 1,
        simulation = false,
        gesperrt = gesperrt,
        bildschirmAus = aus,
        phaseSeitLaufMs = phaseSeit,
        phaseBekannt = phaseBekannt,
        n5Wirksam = n5,
        boot = boot,
    )

    companion object {
        const val BREITE = 1_920
        const val HOEHE = 1_080
        const val START = 1_000L
    }
}

/**
 * **F-Bildschirmübertragung (1.1.0):** Grundlinie (TOFU), Stufen (gesperrt, Bildschirm aus, ohne sichere Ausgabe,
 * entsperrt), N5 milder, Entprellung (unter 2 s eine Zeile), keine Doppelmeldung je Sperrphase und Verbindung – auch
 * nach Prozess- und Geräteneustart (Eigenschaft) –, Steigerung, Vertrauen, Aufnahme, Drossel, Ausfall, Einordnung,
 * Merkmale, Wochenzeile, Texte und Reaktionen.
 */
class UebertragungWaechterTest {
    private val welt = WaechterWelt()
    private val bild = Anzeigebild(welt)
    private val nachgeprueft = mutableListOf<Long>()
    private var soll: Boolean? = false
    private var w = neuerWaechter()

    private fun neuerWaechter() =
        UebertragungWaechter({ bild.lage() }, welt.umgebung, n5ImSoll = { soll }) { nachgeprueft += it }

    private fun weiter(s: Long) = welt.uhr.weiter(s * 1_000L)

    private fun laufen(): Laufbericht = w.laufen()

    /** Grundlinie setzen (erster Lauf, kein Display), danach ist alles „entsperrt, nichts verbunden“. */
    private fun grundlinie() {
        laufen()
        assertEquals(listOf("Grundlinie gesetzt: kein zusätzliches Display aktiv"), zeilen())
        welt.befunde.clear()
    }

    private fun meldungen(): List<Ereignis> = welt.ereignisse.toList()

    private fun zeilen(): List<String> = welt.zustaende()

    private fun linie(): Grundlinie = checkNotNull(welt.linien.g.von(Waechter.BILDSCHIRM_UEBERTRAGUNG))

    private fun schluessel(name: String = "Living room TV", hersteller: String? = "SAM:7:2020"): String =
        Displayeinordnung.schluessel(
            Displayroh(0, name, 1_920, 1_080, praesentation = true, sicher = false, hersteller = hersteller),
        )

    @Test
    fun `erster Lauf setzt die Grundlinie ohne Meldung - vorhandenes Display endet still`() {
        bild.ausschalten()
        val id = bild.anstecken()
        weiter(5)
        assertEquals(0, laufen().ereignisse)
        assertEquals(listOf("Grundlinie gesetzt: 1 zusätzliches Display aktiv"), zeilen())
        assertEquals(Ohnemeldung.GRUNDLINIE, UebertragungWaechter.offene(linie()).single().grund)
        welt.befunde.clear()
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        bild.abziehen(id)
        weiter(2)
        assertEquals(0, laufen().ereignisse)
        assertTrue(zeilen().isEmpty())
        assertTrue(UebertragungWaechter.sitzungen(linie()).isEmpty())
        assertTrue(UebertragungWaechter.offene(linie()).isEmpty())
    }

    @Test
    fun `entsperrt - HINWEIS mit Nutzlast, einmal je Verbindung, Entfernen nur als Zeile mit Dauer`() {
        grundlinie()
        val id = bild.anstecken(sicher = true)
        weiter(1)
        assertEquals(0, laufen().ereignisse)
        assertEquals(1_500L, nachgeprueft.last())
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        val e = meldungen().single()
        assertEquals(Ereignisart.BILDSCHIRM_UEBERTRAGUNG, e.art)
        assertEquals(Meldestufe.HINWEIS, e.stufe)
        assertEquals(Waechter.BILDSCHIRM_UEBERTRAGUNG.titel, e.quelle)
        assertEquals(
            mapOf(
                ZIEL to schluessel(), DISPLAYART to "externer Bildschirm", NAME to "Living room TV",
                AUFLOESUNG to "1920 × 1080", SICHER to "ja", GESPERRT to "nein", BILDSCHIRM to "an",
                BILDSCHIRMAUFNAHME to "nein",
            ),
            e.nutzlast,
        )
        assertEquals(
            "Ein externer Bildschirm „Living room TV“ (1920 × 1080) wurde verbunden – bei entsperrtem Gerät.",
            Meldetexte.fuer(e).text,
        )
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        bild.abziehen(id)
        weiter(2)
        assertEquals(0, laufen().ereignisse)
        assertEquals(
            listOf(
                "Display „Living room TV“ (externer Bildschirm) entfernt nach 1 min 3 s (bei entsperrtem Gerät, mit " +
                    "sicherer Ausgabe, als Hinweis protokolliert)",
            ),
            zeilen(),
        )
        val s = UebertragungWaechter.sitzungen(linie()).single()
        assertFalse(s.offen)
        assertEquals(63L, s.sekunden)
        // Eine neue Verbindung desselben Displays meldet wieder (entsperrt: je Verbindung).
        bild.anstecken(sicher = true)
        weiter(3)
        assertEquals(1, laufen().ereignisse)
    }

    @Test
    fun `gesperrt - sicher und Bildschirm an WARNUNG, ohne sichere Ausgabe oder Bildschirm aus GEFAHR`() {
        grundlinie()
        bild.ausschalten()
        bild.einschalten()
        bild.anstecken(name = "TV", sicher = true)
        weiter(3)
        laufen()
        bild.anstecken(name = "Capture", sicher = false, hersteller = null)
        weiter(3)
        laufen()
        bild.ausschalten()
        bild.anstecken(name = "TV2", sicher = true)
        weiter(3)
        laufen()
        assertEquals(listOf(Meldestufe.WARNUNG, Meldestufe.GEFAHR, Meldestufe.GEFAHR), meldungen().map { it.stufe })
        val v = meldungen()[1]
        assertEquals("virtuelles Display", v.nutzlast[DISPLAYART])
        assertEquals(
            "Eine App hat ein öffentliches virtuelles Display „Capture“ (1920 × 1080) angelegt – bei gesperrtem " +
                "Gerät. Das Display hat keine sichere Ausgabe (kein HDCP) – was es zeigt, lässt sich dort " +
                "mitschneiden.",
            Meldetexte.fuer(v).text,
        )
        assertEquals(
            "Ein externer Bildschirm „TV2“ (1920 × 1080) wurde verbunden – bei gesperrtem Gerät und ausgeschaltetem " +
                "Bildschirm.",
            Meldetexte.fuer(meldungen()[2]).text,
        )
    }

    @Test
    fun `N5 im Soll und wirksam - ohne sichere Ausgabe eine Stufe milder mit Zusatz, sonst nicht`() {
        soll = true
        bild.n5 = true
        grundlinie()
        bild.ausschalten()
        bild.anstecken(name = "Billig-Adapter", sicher = false)
        weiter(3)
        laufen()
        val m = meldungen().single()
        assertEquals(Meldestufe.WARNUNG, m.stufe)
        assertEquals("ja", m.nutzlast[BILDSCHIRMAUFNAHME])
        assertTrue(Meldetexte.fuer(m).text.endsWith(Meldetexte.UE_N5), Meldetexte.fuer(m).text)
        // Sichere Ausgabe: N5 hält dort nichts schwarz – keine Milderung, kein Zusatz.
        bild.anstecken(name = "HDCP-TV", sicher = true)
        weiter(3)
        laufen()
        assertEquals(Meldestufe.GEFAHR, meldungen().last().stufe)
        assertFalse(Meldetexte.fuer(meldungen().last()).text.contains(Meldetexte.UE_N5))
        // Nur wirksam, aber nicht im Soll: keine Milderung.
        soll = false
        bild.anstecken(name = "Fremd", sicher = false)
        weiter(3)
        laufen()
        assertEquals(Meldestufe.GEFAHR, meldungen().last().stufe)
        assertEquals("nein", meldungen().last().nutzlast[BILDSCHIRMAUFNAHME])
        assertEquals(Meldestufe.WARNUNG to true, UebertragungBewerter.stufe(true, true, false, true))
        assertEquals(Meldestufe.WARNUNG to true, UebertragungBewerter.stufe(true, false, false, true))
        assertEquals(Meldestufe.WARNUNG to false, UebertragungBewerter.stufe(true, false, true, true))
        assertEquals(Meldestufe.HINWEIS to false, UebertragungBewerter.stufe(false, true, false, true))
        // Gesperrt nicht lesbar: wie Bildschirm aus.
        assertEquals(Meldestufe.GEFAHR to false, UebertragungBewerter.stufe(null, true, true, false))
        assertEquals(Meldestufe.HINWEIS to false, UebertragungBewerter.stufe(null, false, true, false))
    }

    @Test
    fun `unter 2 s - eine Zeile, keine Meldung, einmal - laenger, aber nie gelaufen - Meldung und Ende`() {
        grundlinie()
        bild.ausschalten()
        val id = bild.anstecken(name = "Blitz")
        weiter(1)
        bild.abziehen(id)
        weiter(2)
        assertEquals(0, laufen().ereignisse)
        assertEquals(
            listOf(
                "Display „Blitz“ (externer Bildschirm) nur 1 s vorhanden (bei gesperrtem Gerät, bei ausgeschaltetem " +
                    "Bildschirm, ohne sichere Ausgabe, nicht gemeldet (unter 2 s))",
            ),
            zeilen(),
        )
        assertEquals(Ohnemeldung.KURZ, UebertragungWaechter.sitzungen(linie()).single().grund)
        welt.befunde.clear()
        laufen()
        assertTrue(zeilen().isEmpty())
        val id2 = bild.anstecken(name = "Kurzschluss")
        welt.uhr.weiter(2_500)
        bild.abziehen(id2)
        weiter(2)
        assertEquals(1, laufen().ereignisse)
        assertEquals(Meldestufe.GEFAHR, meldungen().single().stufe)
        assertEquals(
            listOf(
                "Display „Kurzschluss“ (externer Bildschirm) entfernt nach 2 s (bei gesperrtem Gerät, bei " +
                    "ausgeschaltetem Bildschirm, ohne sichere Ausgabe, als Gefahr gemeldet)",
            ),
            zeilen(),
        )
    }

    @Test
    fun `keine Doppelmeldung - dasselbe Display mehrfach in einer Sperre meldet einmal, neue Sperre wieder`() {
        grundlinie()
        bild.ausschalten()
        repeat(3) {
            val id = bild.anstecken()
            weiter(5)
            laufen()
            bild.abziehen(id)
            weiter(5)
            laufen()
        }
        assertEquals(1, meldungen().size)
        val z = zeilen()
        assertEquals(3, z.size)
        assertTrue(z[0].endsWith("als Gefahr gemeldet)"), z[0])
        assertTrue(z[1].endsWith("in dieser Sperre schon gemeldet)") && z[2].endsWith("schon gemeldet)"), "$z")
        // Ein anderes Display in derselben Sperre meldet sehr wohl.
        bild.anstecken(name = "Zweiter Monitor")
        weiter(3)
        assertEquals(1, laufen().ereignisse)
        bild.entsperren()
        laufen()
        bild.ausschalten()
        bild.anstecken()
        weiter(3)
        assertEquals(1, laufen().ereignisse)
        assertEquals(3, meldungen().size)
    }

    @Test
    fun `Steigerung - verliert die sichere Ausgabe meldet einmal GEFAHR nach, Flattern danach nichts`() {
        grundlinie()
        bild.ausschalten()
        bild.einschalten()
        val id = bild.anstecken(sicher = true)
        weiter(3)
        laufen()
        bild.sicher(id, false)
        weiter(3)
        laufen()
        assertEquals(listOf(Meldestufe.WARNUNG, Meldestufe.GEFAHR), meldungen().map { it.stufe })
        repeat(3) {
            bild.sicher(id, true)
            laufen()
            bild.sicher(id, false)
            laufen()
        }
        assertEquals(2, meldungen().size)
        assertEquals(Meldestufe.GEFAHR, UebertragungWaechter.offene(linie()).single().stufe)
    }

    @Test
    fun `Prozess-Neustart - dieselbe Sitzung ohne zweite Meldung, die Dauer laeuft weiter`() {
        grundlinie()
        bild.ausschalten()
        val id = bild.anstecken()
        weiter(5)
        assertEquals(1, laufen().ereignisse)
        bild.prozessNeustart()
        w = neuerWaechter()
        weiter(10)
        assertEquals(0, laufen().ereignisse)
        assertEquals(15L, UebertragungWaechter.offene(linie()).single().sekunden)
        weiter(5)
        bild.abziehen(id)
        weiter(2)
        laufen()
        assertEquals(1, meldungen().size)
        assertTrue(zeilen().single().contains("entfernt nach 20 s"), zeilen().toString())
    }

    @Test
    fun `Geraeteneustart - noch verbundenes Display setzt fort, fehlendes endet mit dem Neustart`() {
        grundlinie()
        bild.ausschalten()
        val id = bild.anstecken()
        weiter(5)
        laufen()
        val weg = bild.anstecken(name = "Weg")
        weiter(5)
        laufen()
        assertEquals(2, meldungen().size)
        bild.ziele.remove(weg)
        bild.geraeteneustart()
        w = neuerWaechter()
        assertEquals(0, laufen().ereignisse)
        assertEquals(
            listOf(
                "Display „Weg“ (externer Bildschirm) endete mit dem Neustart, zuletzt nach 5 s (bei gesperrtem " +
                    "Gerät, bei ausgeschaltetem Bildschirm, ohne sichere Ausgabe, als Gefahr gemeldet)",
            ),
            zeilen(),
        )
        assertEquals(8L, UebertragungWaechter.offene(linie()).single().boot)
        welt.befunde.clear()
        weiter(10)
        bild.abziehen(id)
        weiter(2)
        assertEquals(0, laufen().ereignisse)
        assertTrue(zeilen().single().contains("entfernt nach 20 s"), zeilen().toString())
    }

    /**
     * **I-5 (Feature-Test 1, 1.1.1):** nach einem Geräteneustart zählte die Dauer eines noch offenen Displays nur ab
     * dem Neustart (dazu die Zeit bis zum letzten Lauf davor) – „entfernt nach 1 min 11 s“ statt rund 2 min 20 s. Jetzt
     * läuft sie über die Wanduhr ab dem gespeicherten Beginn weiter; ist das nicht sicher (Lücke länger als ein
     * Neustart, Uhr zurückgestellt), steht die sicher gezählte Zeit als „mindestens …“ da.
     */
    @Test
    fun `I-5 Geraeteneustart - die Dauer eines noch verbundenen Displays laeuft ueber die Wanduhr weiter`() {
        assertEquals("entfernt nach 2 min 40 s (", neustartDauer(luecke = 70L))
    }

    @Test
    fun `I-5 Geraeteneustart - lange Luecke oder zurueckgestellte Uhr - mindestens die sicher gezaehlte Zeit`() {
        assertEquals("entfernt nach mindestens 30 s (", neustartDauer(luecke = 3L * 60 * 60))
        assertEquals("entfernt nach mindestens 30 s (", neustartDauer(luecke = -60L * 60))
        val s = UebertragungWaechter.sitzungen(linie()).single()
        assertTrue(s.mindestens)
        assertEquals(s, Zielsitzung.lesen(s.text))
        assertFalse(checkNotNull(Zielsitzung.lesen(s.copy(mindestens = false).text)).mindestens)
    }

    /**
     * Display entsperrt angesteckt, ein Lauf nach 2 s, dann 60 s ohne Lauf bis zum Herunterfahren; der Neustart dauert
     * [luecke] Sekunden Wanduhr (negativ: Uhr zurückgestellt), die Wache meldet sich danach an, 10 s später läuft der
     * Wächter, 18 s später wird das Display entfernt. Ergebnis: der Teil „entfernt nach … (“ der Endzeile.
     */
    private fun neustartDauer(luecke: Long): String {
        welt.linien.g = Grundlinien()
        welt.befunde.clear()
        bild.ziele.clear()
        bild.entsperren()
        w = neuerWaechter()
        grundlinie()
        val id = bild.anstecken()
        weiter(2)
        laufen()
        weiter(60)
        welt.uhr.wand += luecke * 1_000L
        bild.geraeteneustart()
        w = neuerWaechter()
        weiter(10)
        assertEquals(0, laufen().ereignisse)
        weiter(18)
        bild.abziehen(id)
        assertEquals(0, laufen().ereignisse)
        val ende = zeilen().single { it.startsWith("Display „Living room TV“") }
        return "entfernt nach " + ende.substringAfter("entfernt nach ").substringBefore("(") + "("
    }

    @Test
    fun `Vertrauen - mit PIN, gebunden an Schluessel und Art, Aufnahme und Unbekanntes nicht`() {
        grundlinie()
        val id = bild.anstecken(name = "Eigener Monitor", sicher = true)
        weiter(3)
        laufen()
        val k = UebertragungWaechter.offene(linie()).single().schluessel
        welt.befunde.clear()
        assertTrue(w.bestaetigen(k, Waechterlauf.MIT_PIN))
        assertEquals(listOf("als Display vertraut (mit PIN): „Eigener Monitor“ (externer Bildschirm)"), zeilen())
        assertEquals(Ohnemeldung.VERTRAUT, UebertragungWaechter.offene(linie()).single().grund)
        assertEquals(setOf(k), Vertrauensmerkmal.alle(linie()).keys)
        welt.befunde.clear()
        bild.abziehen(id)
        weiter(2)
        laufen()
        assertTrue(zeilen().isEmpty())
        bild.ausschalten()
        bild.anstecken(name = "Eigener Monitor", sicher = true)
        weiter(3)
        assertEquals(0, laufen().ereignisse)
        // Gleicher Name ohne Hersteller-Kennung (virtuell) ⇒ anderer Schlüssel ⇒ meldet.
        bild.anstecken(name = "Eigener Monitor", sicher = true, hersteller = null)
        weiter(3)
        assertEquals(1, laufen().ereignisse)
        // Gleicher Schlüssel, andere Art (etwa als Übertragung eingeordnet) ⇒ meldet.
        bild.ziele.keys.toList().forEach(bild::abziehen)
        weiter(2)
        laufen()
        bild.anstecken(name = "Eigener Monitor", sicher = true, art = Displayart.UEBERTRAGUNG)
        weiter(3)
        assertEquals(1, laufen().ereignisse)
        assertFalse(w.bestaetigen(Displayeinordnung.AUFNAHME_SCHLUESSEL, Waechterlauf.MIT_PIN))
        assertFalse(w.bestaetigen("000000000000", Waechterlauf.MIT_PIN))
    }

    @Test
    fun `Aufnahme mit Vigil im Bild - HINWEIS ohne Name und Groesse, Ende als Zeile`() {
        grundlinie()
        bild.aufnahme(true)
        weiter(3)
        assertEquals(1, laufen().ereignisse)
        val e = meldungen().single()
        assertEquals(Meldestufe.HINWEIS, e.stufe)
        assertEquals("Bildschirmaufnahme mit Vigil im Bild", e.nutzlast[DISPLAYART])
        assertNull(e.nutzlast[NAME])
        assertNull(e.nutzlast[SICHER])
        assertNull(e.nutzlast[AUFLOESUNG])
        assertEquals(
            "Eine Bildschirmaufnahme lief, während Vigil zu sehen war – bei entsperrtem Gerät.",
            Meldetexte.fuer(e).text,
        )
        bild.aufnahme(false)
        weiter(2)
        laufen()
        assertEquals(
            listOf(
                "Bildschirmaufnahme mit Vigil im Bild beendet nach 3 s (bei entsperrtem Gerät, als Hinweis " +
                    "protokolliert)",
            ),
            zeilen(),
        )
    }

    @Test
    fun `Drossel - hoechstens 6 Zeilen je Ziel und Stunde, danach eine Sammelzeile`() {
        grundlinie()
        repeat(8) {
            val id = bild.anstecken(name = "Wackelkontakt")
            weiter(3)
            laufen()
            bild.abziehen(id)
            weiter(3)
            laufen()
        }
        assertEquals(8, meldungen().size)
        assertEquals(6, zeilen().size)
        welt.befunde.clear()
        weiter(3_600)
        laufen()
        assertEquals(listOf("„Wackelkontakt“: 2 weitere Verbindungen nicht einzeln protokolliert"), zeilen())
        assertEquals(
            "„X“: 1 weitere Verbindung nicht einzeln protokolliert",
            UebertragungWaechter.drosselzeile("X", 1),
        )
    }

    @Test
    fun `Ausfall - Displays nicht lesbar, Grundlinie nicht lesbar - Schreiben nur bei Aenderung`() {
        bild.lesbar = false
        assertEquals("Displays nicht lesbar", laufen().ausfall)
        bild.lesbar = true
        welt.linien.wirft = true
        assertEquals("Grundlinie nicht lesbar", laufen().ausfall)
        welt.linien.wirft = false
        laufen()
        val vorher = welt.linien.g
        laufen()
        assertTrue(vorher === welt.linien.g, "ohne Änderung geschrieben")
        bild.anstecken()
        weiter(3)
        laufen()
        assertFalse(vorher === welt.linien.g)
    }

    @Test
    fun `Einordnung - eingebaut, Art, Simulation, Schluessel und Name nur aus oeffentlichen Merkmalen`() {
        fun roh(p: Boolean, s: Boolean, h: String? = null, standard: Boolean = false, id: Int = 3) =
            Displayroh(id, "Overlay #1", 1_280, 720, praesentation = p, sicher = s, hersteller = h, standard = standard)
        assertTrue(Displayeinordnung.eingebaut(roh(p = true, s = true, standard = true)))
        assertTrue(Displayeinordnung.eingebaut(roh(p = false, s = true)))
        assertTrue(Displayeinordnung.eingebaut(roh(p = false, s = false, h = "BOE:1:2024")))
        assertFalse(Displayeinordnung.eingebaut(roh(p = true, s = true, h = "SAM:1:2020")))
        assertFalse(Displayeinordnung.eingebaut(roh(p = false, s = false)))
        val sim = Displayeinordnung.simulationen("1280x720/320;1920x1080/320|720x480/142,secure")
        assertEquals(setOf(1_280 to 720, 1_920 to 1_080, 720 to 480), sim)
        assertTrue(Displayeinordnung.simulationen(null).isEmpty())
        assertTrue(Displayeinordnung.simulationen("kaputt").isEmpty())
        assertEquals(Displayart.SIMULIERT, Displayeinordnung.art(roh(true, false), sim, null))
        assertEquals(Displayart.VIRTUELL, Displayeinordnung.art(roh(true, false), emptySet(), null))
        assertEquals(Displayart.UEBERTRAGUNG, Displayeinordnung.art(roh(true, false), sim, 3))
        assertEquals(Displayart.EXTERN, Displayeinordnung.art(roh(true, true, "SAM:1:2020"), sim, 9))
        val k = Displayeinordnung.schluessel(roh(true, false, id = 3))
        assertEquals(12, k.length)
        assertTrue(k.all { it in "0123456789abcdef" })
        assertEquals(k, Displayeinordnung.schluessel(roh(true, false, id = 77)))
        assertFalse(k == Displayeinordnung.schluessel(roh(true, false, h = "SAM:1:2020")))
        assertFalse(k == Displayeinordnung.schluessel(roh(false, false)))
        assertEquals("Fern seher", Displayeinordnung.name("  Fern\nseher\t "))
        assertEquals("–", Displayeinordnung.name(" \n"))
        assertEquals(60, Displayeinordnung.name("x".repeat(200)).length)
    }

    @Test
    fun `Merkmale - Text hin und zurueck, auch mit Trennzeichen im Namen, Unsinn ergibt null`() {
        val s = Zielsitzung(
            "a1b2c3d4e5f6", Displayart.SIMULIERT, "A|B=%7C%", 1_280, 720, false, 123L, 45L, true, false, true,
            Meldestufe.WARNUNG, Ohnemeldung.SCHON_GEMELDET, offen = false, boot = 9L, seitLaufMs = -5L,
        )
        assertEquals(s, Zielsitzung.lesen(s.text))
        val a = Zielsitzung("aufnahme", Displayart.AUFNAHME, "Vigil", beginnWandMs = 1L)
        assertEquals(a, Zielsitzung.lesen(a.text))
        val p = Uebertragungsphase(7L, 99L, mapOf("aufnahme" to Meldestufe.HINWEIS, "ab" to Meldestufe.GEFAHR))
        assertEquals(p, Uebertragungsphase.lesen(p.text))
        assertEquals(p.copy(endeLaufMs = 120L), Uebertragungsphase.lesen(p.copy(endeLaufMs = 120L).text))
        val v = Vertrauensmerkmal(Displayart.EXTERN, "TV|1", 3_840, 2_160, 5L)
        assertEquals(v, Vertrauensmerkmal.lesen(v.text))
        val d = Zeilendrossel(1L, 6, 2, "Wackel|kontakt")
        assertEquals(d, Zeilendrossel.lesen(d.text))
        assertEquals(Entfernmarke(3L, 4L), Entfernmarke.lesen(Entfernmarke(3L, 4L).text))
        val st = Uebertragungsstand(2, null, true)
        assertEquals(st, Uebertragungsstand.lesen(st.text))
        listOf("", "k=|a=e", "unsinn").forEach { assertNull(Zielsitzung.lesen(it), it) }
        assertNull(Uebertragungsphase.lesen("b=x"))
        assertNull(Vertrauensmerkmal.lesen("a=?"))
    }

    @Test
    fun `Wochenzeile - je Lage, ohne Grundlinie und vertraute, null ohne Eintraege`() {
        grundlinie()
        assertNull(UebertragungWaechter.wochenzeile(linie(), welt.uhr.wand))
        bild.anstecken(name = "A")
        weiter(3)
        laufen()
        bild.ausschalten()
        bild.anstecken(name = "B")
        bild.anstecken(name = "C", hersteller = null)
        weiter(3)
        laufen()
        assertEquals(
            "Neue Displays und Übertragungen der letzten 7 Tage: 2× bei gesperrtem Gerät, 1× bei entsperrtem Gerät",
            UebertragungWaechter.wochenzeile(linie(), welt.uhr.wand),
        )
        assertNull(UebertragungWaechter.wochenzeile(linie(), welt.uhr.wand + 8L * 24 * 3_600_000L))
        assertEquals("Grundlinie gesetzt: 3 zusätzliche Displays aktiv", UebertragungWaechter.grundlinientext(3))
    }

    @Test
    fun `Texte und Reaktionen - jede Art mit Klartext, nur Grundmenge, Standard Melden, N5 waehlbar`() {
        Displayart.entries.forEach { a ->
            val n = mapOf(ZIEL to "x", DISPLAYART to a.text, NAME to "TV", AUFLOESUNG to "1 × 1", GESPERRT to "ja")
            val t = Meldetexte.fuer(Ereignis(Ereignisart.BILDSCHIRM_UEBERTRAGUNG, 1, 1, "Q", n))
            assertEquals("Bildschirmübertragung erkannt", t.titel)
            assertTrue(t.text.endsWith(" – bei gesperrtem Gerät.") && t.wasTun.contains("Bildschirmaufnahme sperren"))
        }
        val ohne = Meldetexte.fuer(
            Ereignis(Ereignisart.BILDSCHIRM_UEBERTRAGUNG, 1, 1, "Q", mapOf(ZIEL to "x", DISPLAYART to "x")),
        )
        assertEquals("Ein neues Display „–“ ist aktiv.", ohne.text)
        val a = Ereignisart.BILDSCHIRM_UEBERTRAGUNG
        assertEquals(Reaktionstabelle.GRUNDMENGE, Reaktionstabelle.erlaubt(a))
        assertEquals(setOf(Reaktion(Aktion.MELDEN)), Reaktionstabelle.standard(a))
        assertTrue(Aktion.RICHTLINIE_EIN in Reaktionstabelle.erlaubt(a))
        assertEquals("RICHTLINIE_EIN(screen_capture_disabled)", "${Reaktion(Aktion.RICHTLINIE_EIN, N5)}")
        assertEquals(listOf("ziel"), a.schluessel)
    }

    private enum class Schritt {
        EXTERN_SICHER,
        EXTERN_UNSICHER,
        VIRTUELL,
        ABZIEHEN_ERSTES,
        ABZIEHEN_LETZTES,
        UNSICHER,
        AUFNAHME_AN,
        AUFNAHME_AUS,
        BILDSCHIRM_AUS,
        BILDSCHIRM_AN,
        ENTSPERREN,
        KURZ,
        MITTEL,
        LANG,
        OHNE_LAUF,
        PROZESS_NEUSTART,
        GERAETE_NEUSTART,
    }

    /**
     * **Eigenschaft (keine Doppelmeldung):** für jede Folge aus Displays (wiederkehrende Namen), Entfernen, Verlust der
     * sicheren Ausgabe, Aufnahme, Bildschirm, Sperre, Zeit, ausgelassenen Läufen sowie Prozess- und Geräteneustarts:
     * je Verbindung und je Ziel und Sperrphase steigen die Stufen streng; es meldet nie im ersten Lauf, nie ein Ziel
     * unter 2 s, nur HINWEIS bei entsperrtem Erscheinen, WARNUNG/GEFAHR nur bei gesperrtem, GEFAHR nur bei
     * ausgeschaltetem Bildschirm oder ohne sichere Ausgabe.
     */
    @Test
    fun `Eigenschaft - je Verbindung und Sperrphase streng steigende Stufen, auch ueber Neustarts`() = fuerAlle(
        Arb.list(Arb.enum<Schritt>(), 1..40),
        durchlaeufe = 600,
    ) { schritte ->
        val welt = WaechterWelt()
        val bild = Anzeigebild(welt)
        var w = UebertragungWaechter({ bild.lage() }, welt.umgebung)
        val jeVerbindung = mutableMapOf<Int, MutableList<Meldestufe>>()
        val jePhase = mutableMapOf<Pair<Int, String>, MutableList<Meldestufe>>()
        var nr = 0
        w.laufen()
        assertTrue(welt.ereignisse.isEmpty())
        schritte.forEach { s ->
            // Jeder Rückruf hat seine eigene Millisekunde (wie `elapsedRealtime` am Gerät).
            welt.uhr.weiter(1)
            when (s) {
                Schritt.OHNE_LAUF -> return@forEach
                Schritt.PROZESS_NEUSTART, Schritt.GERAETE_NEUSTART -> {
                    if (s == Schritt.PROZESS_NEUSTART) bild.prozessNeustart() else bild.geraeteneustart()
                    w = UebertragungWaechter({ bild.lage() }, welt.umgebung)
                }
                else -> schritt(s, bild, welt, nr++)
            }
            val vorher = welt.ereignisse.size
            w.laufen()
            welt.ereignisse.drop(vorher).forEach { e ->
                pruefeMeldung(e)
                val k = checkNotNull(e.nutzlast[ZIEL])
                val v = checkNotNull(bild.instanz[k])
                jeVerbindung.getOrPut(v) { mutableListOf() } += e.stufe
                if (e.nutzlast[GESPERRT] == "ja") {
                    jePhase.getOrPut(checkNotNull(bild.phaseVon[v]) to k) { mutableListOf() } += e.stufe
                }
            }
        }
        (jeVerbindung.values + jePhase.values).forEach { stufen ->
            stufen.zipWithNext().forEach { (a, b) -> assertTrue(b > a, "$stufen") }
        }
    }

    /** Ein Schritt der Eigenschaft (außer Neustarts und ausgelassenem Lauf) an der Wache bzw. der Uhr. */
    @Suppress("CyclomaticComplexMethod") // ein Zweig je Schritt, bewusst flach
    private fun schritt(s: Schritt, bild: Anzeigebild, welt: WaechterWelt, nr: Int) {
        val name = NAMEN[nr % NAMEN.size]
        when (s) {
            Schritt.EXTERN_SICHER -> bild.anstecken(name = name, sicher = true)
            Schritt.EXTERN_UNSICHER -> bild.anstecken(name = name, sicher = false)
            Schritt.VIRTUELL -> bild.anstecken(name = name, hersteller = null)
            Schritt.ABZIEHEN_ERSTES -> bild.ziele.keys.firstOrNull()?.let(bild::abziehen)
            Schritt.ABZIEHEN_LETZTES -> bild.ziele.keys.lastOrNull()?.let(bild::abziehen)
            Schritt.UNSICHER -> bild.ziele.keys.lastOrNull()?.let { bild.sicher(it, false) }
            Schritt.AUFNAHME_AN -> bild.aufnahme(true)
            Schritt.AUFNAHME_AUS -> bild.aufnahme(false)
            Schritt.BILDSCHIRM_AUS -> bild.ausschalten()
            Schritt.BILDSCHIRM_AN -> bild.einschalten()
            Schritt.ENTSPERREN -> bild.entsperren()
            Schritt.KURZ -> welt.uhr.weiter(1_000)
            Schritt.MITTEL -> welt.uhr.weiter(3_000)
            Schritt.LANG -> welt.uhr.weiter(125_000)
            else -> Unit
        }
    }

    /** Jede Meldung: Stufe passt zur Lage beim Erscheinen (gesperrt, Bildschirm, sichere Ausgabe). */
    private fun pruefeMeldung(e: Ereignis) {
        val gesperrt = e.nutzlast[GESPERRT] == "ja"
        when (e.stufe) {
            Meldestufe.HINWEIS -> assertFalse(gesperrt, "HINWEIS bei Sperre: $e")
            Meldestufe.WARNUNG -> assertTrue(gesperrt && e.nutzlast[SICHER] == "ja", "WARNUNG: $e")
            Meldestufe.GEFAHR -> assertTrue(
                gesperrt && (e.nutzlast[BILDSCHIRM] == "aus" || e.nutzlast[SICHER] != "ja"),
                "GEFAHR: $e",
            )
        }
    }

    private companion object {
        val NAMEN = listOf("Living room TV", "Beamer", "Monitor")
        val N5 = KatalogId("screen_capture_disabled")
    }
}
