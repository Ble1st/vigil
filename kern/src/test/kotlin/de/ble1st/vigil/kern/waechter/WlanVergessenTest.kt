package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.NETZ
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Die Netznamen der Tests und ihre Prüfwerte (so stünden sie in der Grundlinie). */
private val NAMEN = listOf("AndroidWifi", "Heim", "Cafe")
private val PRUEFWERTE = NAMEN.map(Wlaneinordnung::schluessel)

/**
 * Y-B3: keine Spur eines Netz-Prüfwerts in der Grundlinie des WLAN-Wächters – über **alle** Schlüsselarten: kein
 * Prüfwert in Schlüssel oder Wert, kein Verlauf, keine gespeicherten WLANs samt Zeitpunkten, kein Vertrauen, Sitzungen
 * und Lage ohne Netz, jede Drossel namenlos. Leere Liste = sauber.
 */
internal fun spuren(g: Grundlinie?): List<String> {
    if (g == null) return emptyList()
    val texte = g.namen.flatMap { (k, v) -> listOf(k, v) } + g.bekannt + g.gemeldet
    return texte.filter { t -> PRUEFWERTE.any { it in t } }.map { "Prüfwert in „$it“" } +
        g.namen.keys.filter {
            it.startsWith(WlanWaechter.VERLAUF) || it.startsWith(WlanWaechter.KONFIG) ||
                it.startsWith(WlanWaechter.VERTRAUT) || it == WlanWaechter.KONFIG_GRUNDLINIE ||
                it == WlanWaechter.KONFIG_GELESEN
        }.map { "Schlüssel $it" } +
        g.namen.keys.filter { it.startsWith(WlanWaechter.DROSSEL) }
            .filterNot { it.removePrefix(WlanWaechter.DROSSEL).startsWith(WlanWaechter.OHNE_NAMEN) }
            .map { "Drossel $it" } +
        WlanWaechter.sitzungen(g).filter { it.schluessel != null }.map { "Sitzung ${it.id} mit Netz" } +
        listOfNotNull(Wlanstand.aus(g)?.netz?.let { "Lage mit Netz $it" })
}

/**
 * **Y-B3 (Feature-Test 12, 1.1.12):** „Netznamen prüfen“ ausschalten vergisst **jeden** aus Netznamen abgeleiteten
 * Prüfwert – Sitzungen und Drossel gehen in die namenlose Form ohne Recht über, Verlauf, gespeicherte WLANs und
 * Vertrauen fallen weg; danach weder Doppelmeldung noch Fehlalarm, die Drossel ohne Recht gilt weiter (Eigenschaft über
 * zufällige Verläufe mit und ohne Recht). Bis 1.1.11 blieben Sitzungen (`k=`), Drossel (`d-<Prüfwert>-o`) und vertraute
 * Netze stehen (Feature-Test 12 §6, `wlan_lesen` `grundlinie=`). **Y-B1:** „Verbunden seit“ bleibt bei derselben
 * Verbindung, auch wenn die Wache sie neu meldet (Neuanmeldung beim Öffnen der WLAN-Seite, Prozess-Neustart).
 */
class WlanVergessenTest {
    private val welt = WaechterWelt()
    private val bild = Funkbild(welt)
    private var w = neuerWaechter()

    private fun neuerWaechter() = WlanWaechter({ bild.lage() }, welt.umgebung) { emptySet() }

    private fun weiter(s: Long) = welt.uhr.weiter(s * 1_000L)

    private fun linie(): Grundlinie = checkNotNull(welt.linien.g.von(Waechter.WLAN_SICHERHEIT))

    private fun meldungen(): List<Ereignis> = welt.ereignisse.toList()

    private fun aktiv(vararg k: Wlankonfiguration) {
        bild.ort = Wlanort(gewuenscht = true, recht = true, standortAn = true, konfigurationen = k.toList())
    }

    /** Wie der Leser nach dem Ausschalten: Funktion aus, Netznamen und `networkId` entfernt. */
    private fun ohneRecht() {
        bild.ort = Wlanort(gewuenscht = false, recht = true, standortAn = true)
        bild.verbunden.replaceAll { _, v -> v.ohneOrt() }
        bild.getrennt.replaceAll { it.ohneOrt() }
    }

    @Test
    fun `Y-B3 Fall des Testers - Sitzungen, Drossel, Liste und Vertrauen ohne Pruefwert, danach keine Doppelmeldung`() {
        // Grundlinie ohne WLAN, dann „Netznamen prüfen“ an, ein gespeichertes Netz, Verbindung mit AndroidWifi.
        w.laufen()
        welt.befunde.clear()
        aktiv(Wlankonfiguration(0, "\"AndroidWifi\"", setOf(Wlansicherheit.OFFEN, Wlansicherheit.OWE)))
        bild.gesperrt = true
        val a = bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"AndroidWifi\"")
        weiter(2)
        assertEquals(1, w.laufen().ereignisse)
        bild.trennen(a)
        weiter(30)
        w.laufen()
        // Zweite Verbindung (entsperrt), mit Vertrauen.
        bild.gesperrt = false
        bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"AndroidWifi\"")
        weiter(2)
        w.laufen()
        val k = Wlaneinordnung.schluessel("AndroidWifi")
        assertTrue(w.bestaetigen("$k-o", "Test"))
        val vorher = linie()
        assertTrue(spuren(vorher).isNotEmpty(), "der Fall hat Prüfwerte (Sitzungen, Drossel, Vertrauen …)")
        assertTrue(vorher.namen.keys.any { it == WlanWaechter.DROSSEL + "$k-o" })
        val listeVorher = WlanWaechter.gezaehlt(vorher).size
        val drosselVorher = vorher.namen.filterKeys { it.startsWith(WlanWaechter.DROSSEL) }.values.toSet()

        assertTrue(w.ortVergessen())
        val g = linie()
        assertEquals(emptyList<String>(), spuren(g))
        // Die Liste „Recent insecure connections“ bleibt (ohne Netzkennung), die Drossel mit gleicher Zeit und Stufe.
        assertEquals(listeVorher, WlanWaechter.gezaehlt(g).size)
        assertEquals(drosselVorher, g.namen.filterKeys { it.startsWith(WlanWaechter.DROSSEL) }.values.toSet())
        assertTrue(Wlanvertrauen.alle(g).isEmpty())
        assertFalse(Wlanstand.aus(g)?.namenLesbar == true)
        assertEquals(Wlanortbetrieb.AKTIV, Wlanortstand.aus(g)?.betrieb)

        // Ohne Recht weiter: die laufende Sitzung meldet nicht neu, eine Neuverbindung binnen 24 h ist gedrosselt …
        welt.ereignisse.clear()
        ohneRecht()
        weiter(60)
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(emptyList<String>(), spuren(linie()))
        bild.alleTrennen()
        weiter(30)
        w.laufen()
        bild.gesperrt = true
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(Wlanohnemeldung.SCHON_GEMELDET, WlanWaechter.sitzungen(linie()).first { it.offen }.grund)
        // … und nach 24 h meldet sie wieder (die Drossel wird nicht stiller).
        bild.alleTrennen()
        weiter(24 * 3_600L)
        w.laufen()
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        assertEquals(1, w.laufen().ereignisse)
        assertNull(meldungen().single().nutzlast[NETZ])
        assertEquals(emptyList<String>(), spuren(linie()))
    }

    @Test
    fun `Y-B3 erneut einschalten - neue Grundlinie ohne Alarm, namenlose Drossel zaehlt auch mit Namen`() {
        w.laufen()
        aktiv(Wlankonfiguration(0, "\"Cafe\"", setOf(Wlansicherheit.OFFEN)))
        bild.gesperrt = true
        val n = bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"Cafe\"")
        weiter(2)
        assertEquals(1, w.laufen().ereignisse)
        bild.trennen(n)
        weiter(30)
        w.laufen()
        assertTrue(w.ortVergessen())
        welt.ereignisse.clear()
        welt.befunde.clear()
        // Wieder an (dasselbe Netz, binnen 24 h): Grundlinie der gespeicherten WLANs, keine zweite Meldung.
        aktiv(Wlankonfiguration(0, "\"Cafe\"", setOf(Wlansicherheit.OFFEN)))
        weiter(60)
        w.laufen()
        assertEquals(listOf("Gespeicherte WLANs als Grundlinie übernommen: 1"), welt.zustaende())
        bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"Cafe\"")
        weiter(2)
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(Wlanohnemeldung.SCHON_GEMELDET, WlanWaechter.sitzungen(linie()).first { it.offen }.grund)
    }

    /** Ein Schritt mit Recht (Netznamen, solange Vigil im Vordergrund ist). */
    private enum class MitRecht {
        OFFEN_HEIM,
        OFFEN_CAFE,
        OFFEN_OHNE_NAMEN,
        WEP_CAFE,
        OWE_OHNE_NAMEN,
        SAE_HEIM,
        PSK_CAFE,
        NAME_KOMMT,
        TRENNEN,
        SPERREN,
        ENTSPERREN,
        PROZESS,
        GERAET,
        MINUTE,
        STUNDE,
        VERTRAUEN,
        ZWILLING_GESPEICHERT,
    }

    /** Ein Schritt ohne Recht (nach dem Ausschalten: nie ein Netzname). */
    private enum class OhneRecht { OFFEN, WEP, OWE, PSK, TRENNEN, SPERREN, ENTSPERREN, PROZESS, GERAET, MINUTE, STUNDE }

    /**
     * Zwei Wächter auf derselben Wache: [a] vergisst beim Ausschalten, [b] (Zwilling) behält alles wie die Grundlinie
     * vor dem Ausschalten. Ohne Recht müssen beide genau gleich melden – das Vergessen ändert die Bewertung nicht.
     */
    private class Verlauf {
        val weltA = WaechterWelt()
        val weltB = WaechterWelt()
        val bild = Funkbild(weltA)
        var mitRecht = true
        var a = waechter(weltA)
        var b = waechter(weltB)
        val alleA = mutableListOf<Pair<Long, Ereignis>>()
        var nachherA = mutableListOf<Ereignis>()
        var nachherB = mutableListOf<Ereignis>()
        var pruefwerteVorher = false

        private fun waechter(w: WaechterWelt) = WlanWaechter({ lage() }, w.umgebung) { emptySet() }

        /** Wie der Leser: ohne Recht weder Netzname noch `networkId`. */
        private fun lage(): Wlanlage {
            val l = bild.lage()
            return if (mitRecht) l else l.copy(
                verbindungen = l.verbindungen?.map { it.ohneOrt() },
                getrennt = l.getrennt.map { it.ohneOrt() },
            )
        }

        fun uhrGleich() {
            weltB.uhr.wand = weltA.uhr.wand
            weltB.uhr.lauf = weltA.uhr.lauf
        }

        fun anfang() {
            bild.ort = Wlanort(true, true, true, listOf(HEIM_WPA))
            a.laufen()
            uhrGleich()
        }

        @Suppress("CyclomaticComplexMethod") // ein Zweig je Schritt, bewusst flach
        fun schritt(s: MitRecht) {
            when (s) {
                MitRecht.OFFEN_HEIM -> bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"Heim\"")
                MitRecht.OFFEN_CAFE -> bild.verbinden(Wlansicherheit.OFFEN, ssid = "\"Cafe\"")
                MitRecht.OFFEN_OHNE_NAMEN -> bild.verbinden(Wlansicherheit.OFFEN)
                MitRecht.WEP_CAFE -> bild.verbinden(Wlansicherheit.WEP, ssid = "\"Cafe\"")
                MitRecht.OWE_OHNE_NAMEN -> bild.verbinden(Wlansicherheit.OWE)
                MitRecht.SAE_HEIM -> bild.verbinden(Wlansicherheit.SAE, ssid = "\"Heim\"")
                MitRecht.PSK_CAFE -> bild.verbinden(Wlansicherheit.PSK, ssid = "\"Cafe\"")
                MitRecht.NAME_KOMMT -> bild.verbunden.replaceAll { _, v -> v.copy(ssid = v.ssid ?: "\"Cafe\"") }
                MitRecht.TRENNEN -> bild.alleTrennen()
                MitRecht.SPERREN -> bild.gesperrt = true
                MitRecht.ENTSPERREN -> bild.gesperrt = false
                MitRecht.PROZESS -> neustartA { bild.prozessNeustart() }
                MitRecht.GERAET -> neustartA { bild.geraeteneustart() }
                MitRecht.MINUTE -> weltA.uhr.weiter(60_000L)
                MitRecht.STUNDE -> weltA.uhr.weiter(3_600_000L)
                MitRecht.VERTRAUEN -> WlanWaechter.sitzungen(weltA.linien.g.von(Waechter.WLAN_SICHERHEIT))
                    .firstNotNullOfOrNull { it.vertrauensschluessel }?.let { a.bestaetigen(it, "Test") }
                MitRecht.ZWILLING_GESPEICHERT -> bild.ort = Wlanort(true, true, true, listOf(HEIM_WPA, HEIM_OFFEN))
            }
            weltA.uhr.weiter(2_000L)
            lauf(a, weltA, alleA)
        }

        /** Ausschalten: [a] vergisst, [b] übernimmt die Grundlinie davor (der Zwilling ohne Vergessen). */
        fun ausschalten() {
            weltB.linien.g = weltA.linien.g
            uhrGleich()
            pruefwerteVorher = spuren(weltA.linien.g.von(Waechter.WLAN_SICHERHEIT)).isNotEmpty()
            check(a.ortVergessen())
            mitRecht = false
            bild.ort = Wlanort(gewuenscht = false, recht = true, standortAn = true)
            b = waechter(weltB)
        }

        fun schritt(s: OhneRecht) {
            when (s) {
                OhneRecht.OFFEN -> bild.verbinden(Wlansicherheit.OFFEN)
                OhneRecht.WEP -> bild.verbinden(Wlansicherheit.WEP)
                OhneRecht.OWE -> bild.verbinden(Wlansicherheit.OWE)
                OhneRecht.PSK -> bild.verbinden(Wlansicherheit.PSK)
                OhneRecht.TRENNEN -> bild.alleTrennen()
                OhneRecht.SPERREN -> bild.gesperrt = true
                OhneRecht.ENTSPERREN -> bild.gesperrt = false
                OhneRecht.PROZESS -> neustartBeide { bild.prozessNeustart() }
                OhneRecht.GERAET -> neustartBeide { bild.geraeteneustart() }
                OhneRecht.MINUTE -> weltA.uhr.weiter(60_000L)
                OhneRecht.STUNDE -> weltA.uhr.weiter(3_600_000L)
            }
            weltA.uhr.weiter(2_000L)
            uhrGleich()
            nachherA += lauf(a, weltA, alleA)
            nachherB += lauf(b, weltB, mutableListOf())
        }

        private fun neustartA(was: () -> Unit) {
            was()
            a = waechter(weltA)
        }

        private fun neustartBeide(was: () -> Unit) {
            was()
            uhrGleich()
            a = waechter(weltA)
            b = waechter(weltB)
        }

        private fun lauf(w: WlanWaechter, welt: WaechterWelt, alle: MutableList<Pair<Long, Ereignis>>): List<Ereignis> {
            val vorher = welt.ereignisse.size
            w.laufen()
            val neu = welt.ereignisse.drop(vorher)
            alle += neu.map { welt.uhr.wand to it }
            return neu
        }

        companion object {
            val HEIM_WPA = Wlankonfiguration(1, "\"Heim\"", setOf(Wlansicherheit.PSK, Wlansicherheit.SAE))
            val HEIM_OFFEN = Wlankonfiguration(2, "\"Heim\"", setOf(Wlansicherheit.OFFEN))
        }
    }

    @Test
    fun `Eigenschaft Y-B3 - nach dem Ausschalten kein Pruefwert in einer Schluesselart, ohne Recht gleich gemeldet`() {
        var mitPruefwerten = 0
        var gemeldetNachher = 0
        fuerAlle(
            Arb.list(Arb.enum<MitRecht>(), 3..30),
            Arb.list(Arb.enum<OhneRecht>(), 1..30),
            durchlaeufe = 500,
        ) { mit, ohne ->
            val v = Verlauf()
            v.anfang()
            mit.forEach(v::schritt)
            v.ausschalten()
            if (v.pruefwerteVorher) mitPruefwerten++
            val fall = "($mit / $ohne)"
            val linie = { v.weltA.linien.g.von(Waechter.WLAN_SICHERHEIT) }
            assertEquals(emptyList<String>(), spuren(linie())) { "gleich nach dem Ausschalten $fall" }
            ohne.forEach { s ->
                v.schritt(s)
                assertEquals(emptyList<String>(), spuren(linie())) { "nach $s $fall" }
            }
            // Kein Fehlalarm, keine Doppelmeldung, nicht stiller: ohne Recht meldet er genau wie ohne Vergessen.
            assertEquals(v.nachherB.map(::kurz), v.nachherA.map(::kurz)) { "Meldungen ohne Recht $fall" }
            gemeldetNachher += v.nachherA.size
            // Die Drossel ohne Recht gilt weiter: je Sicherheitsart binnen 24 h nur eine höhere Stufe – gegen alle
            // Meldungen davor, auch die mit Namen (ohne die gespeicherten WLANs: die drosseln nicht).
            val verbindungen = v.alleA.filter { it.second.nutzlast[BEFUND] != Wlanbefund.KONFIGURATION.text }
            v.nachherA.forEach { e ->
                val (t, _) = verbindungen.first { it.second === e }
                val frueher = verbindungen.takeWhile { it.second !== e }.filter { (t0, f) ->
                    f.nutzlast[SICHERHEIT] == e.nutzlast[SICHERHEIT] && t - t0 < WlanBewerter.DROSSEL_MS
                }
                assertTrue(frueher.all { it.second.stufe < e.stufe }) { "Doppelmeldung binnen 24 h: $e $fall" }
            }
        }
        // Die Folgen prüfen etwas: viele hatten vor dem Ausschalten Prüfwerte, und ohne Recht wurde gemeldet.
        assertTrue(mitPruefwerten > 100) { "nur $mitPruefwerten Folgen mit Prüfwerten" }
        assertTrue(gemeldetNachher > 20) { "nur $gemeldetNachher Meldungen ohne Recht" }
    }

    private fun kurz(e: Ereignis): String = "${e.art}/${e.stufe}/${e.nutzlast.toSortedMap()}"

    @Test
    fun `Y-B1 - Neuanmeldung der Wache bei derselben Verbindung behaelt Verbunden seit, offen und gesichert`() {
        w.laufen()
        welt.befunde.clear()
        listOf(Wlansicherheit.OFFEN, Wlansicherheit.PSK).forEach { art ->
            bild.alleTrennen()
            weiter(30)
            w.laufen()
            val n = bild.verbinden(art)
            weiter(2)
            w.laufen()
            val seit = checkNotNull(Wlanstand.aus(linie())?.seitWandMs)
            assertEquals("${bild.boot}-$n", Wlanstand.aus(linie())?.verbindung)
            // Die WLAN-Seite wird geöffnet: die Wache meldet sich neu an, Android meldet die Verbindung „schon da“
            // (so lieferte sie 1.1.11: Beginn = Anmeldung) – „Verbunden seit“ bleibt.
            weiter(90)
            bild.verbunden[n] = checkNotNull(bild.verbunden[n]).copy(seitLaufMs = welt.uhr.lauf, bekannt = false)
            w.laufen()
            assertEquals(seit, Wlanstand.aus(linie())?.seitWandMs) { "$art nach Neuanmeldung" }
            // Prozess-Neustart: dasselbe.
            weiter(60)
            bild.prozessNeustart()
            w = neuerWaechter()
            w.laufen()
            assertEquals(seit, Wlanstand.aus(linie())?.seitWandMs) { "$art nach Prozess-Neustart" }
        }
        assertTrue(meldungen().none { it.stufe > Meldestufe.HINWEIS })
    }

    @Test
    fun `Y-B1 - eine neue Verbindung und ein Geraeteneustart beginnen neu, Stand von 1_1_11 ueber die Sitzung`() {
        w.laufen()
        val n = bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        w.laufen()
        val seit = checkNotNull(Wlanstand.aus(linie())?.seitWandMs)
        // Stand von 1.1.11 (ohne Verbindungskennung): die laufende Sitzung derselben Verbindung trägt den Beginn.
        val g = linie()
        val alt = checkNotNull(Wlanstand.aus(g)).copy(verbindung = null)
        welt.linien.g = welt.linien.g.mit(
            Waechter.WLAN_SICHERHEIT,
            g.copy(namen = g.namen + (WlanWaechter.STAND to alt.text)),
        )
        weiter(60)
        bild.prozessNeustart()
        w = neuerWaechter()
        w.laufen()
        assertEquals(seit, Wlanstand.aus(linie())?.seitWandMs)
        // Neue Verbindung: neuer Beginn.
        bild.trennen(n)
        weiter(30)
        w.laufen()
        bild.verbinden(Wlansicherheit.OFFEN)
        weiter(2)
        w.laufen()
        assertEquals(welt.uhr.wand - 2_000L, Wlanstand.aus(linie())?.seitWandMs)
        // Geräteneustart: die Verbindung ist neu (anderer Gerätestart), „Verbunden seit“ ab dem Start.
        weiter(600)
        bild.geraeteneustart()
        w = neuerWaechter()
        w.laufen()
        assertEquals(welt.uhr.wand, Wlanstand.aus(linie())?.seitWandMs)
        // Stand-Text hin und zurück.
        val st = Wlanstand(Wlansicherheit.OFFEN, seitWandMs = 5L, netz = "abc", verbindung = "7-100")
        assertEquals(st, Wlanstand.lesen(st.text))
    }
}
