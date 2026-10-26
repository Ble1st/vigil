package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.automatik.Sperrende
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **T-B1 (Emulator-Feature-Test 7, 1.1.7): Kiosk beenden – erst den Lock Task lösen, dann Alias, Freigabeliste und
 * Fläche.** [Android] bildet nach, was Android tut (Logcat Feature-Test 7): `stopLockTask()` der Fläche hebt den Lock
 * Task nach einer Verzögerung auf, ohne eine Aufgabe abzuräumen; das Leeren der Freigabeliste bei gesperrtem Kiosk
 * räumt die Kiosk-Fläche **sofort** ab und startet den Startbildschirm, während der Zustand erst über einen Handler
 * frei wird – gewinnt der Start (Verzögerung > 0), zeigt Android „App is not available“ und bleibt gesperrt; ein
 * Home-Druck bei gesperrtem Kiosk und schon ausgeschaltetem Alias trifft den gesperrten Launcher ebenso.
 *
 * Invariante (bei jedem Schritt geprüft): **nie „Kiosk-Fläche weg, Lock Task noch gesperrt“**.
 */
class KioskendeTest {
    /** Nachgebildetes Android; [stop] = Schritte von `stopLockTask()` bis NONE (`null` = wirkt nie). */
    private class Android(val stop: Int?, val freigabeVerzug: Int = 1, val homeBei: Int? = null) {
        var zeit = 0
        var gesperrt = true
        var flaeche = true
        var alias = true
        var blockiert = false
        var verstoss: String? = null
        private var freiAb: Int? = null

        fun lesen(): Boolean = gesperrt

        /** `stopLockTask()` der Fläche (nur, wenn es eine gibt). */
        fun stoppen(): Boolean {
            if (!flaeche) return false
            if (stop != null && freiAb == null) freiAb = zeit + stop
            return true
        }

        /** Ein Takt vergeht (Handler, Home-Druck). */
        fun warten(@Suppress("UNUSED_PARAMETER") ms: Long) {
            zeit += 1
            if (!blockiert && freiAb?.let { zeit >= it } == true) gesperrt = false
            if (homeBei == zeit && gesperrt && !alias) blockieren("Home bei gesperrtem Kiosk ohne Alias")
            pruefen()
        }

        /** `setLockTaskPackages([])`: bei gesperrtem Kiosk räumt Android die Fläche ab, startet den Startbildschirm. */
        fun freigabeGeleert() {
            if (!gesperrt) return
            flaeche = false
            if (freigabeVerzug == 0) gesperrt = false else blockieren("Freigabeliste geleert, Start vor NONE")
            pruefen()
        }

        fun aliasAus() {
            alias = false
        }

        /** Die Fläche schließt sich (`finish()`). */
        fun schliessen() {
            flaeche = false
            pruefen()
        }

        private fun blockieren(wo: String) {
            blockiert = true
            gesperrt = true
            if (verstoss == null) verstoss = "BlockedAppActivity: $wo (t=$zeit)"
        }

        fun pruefen() {
            if (!flaeche && gesperrt && verstoss == null) verstoss = "Fläche weg, Lock Task gesperrt (t=$zeit)"
        }
    }

    private fun welt(): PfadWelt = PfadWelt(Soll.LEER, emptySet(), fakten = Beispiele.fakten(emptySet()))

    /** Kiosk ein, dann das nachgebildete [a] an den Fake hängen (der Pfad wartet über [Sperrende] wie `LockTask`). */
    private fun eingeschaltet(a: Android): PfadWelt {
        val w = welt()
        val ein = Auftrag.Kiosk(true, KioskStrenge.STANDARD, Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(ein))
        w.kioskgeraet.aufrufe.clear()
        w.kioskgeraet.loesen = { ergebnis(Sperrende.abwarten(Sperrende(a::lesen, a::stoppen), a::warten)) }
        w.kioskgeraet.frei = {
            val s = Sperrende(a::lesen, { true }, stabil = Sperrende.STABIL_NACH_FREIGABE)
            ergebnis(Sperrende.abwarten(s, a::warten))
        }
        w.kioskgeraet.beimFreigeben = a::freigabeGeleert
        w.kioskgeraet.beimStartbildschirm = { an -> if (!an) a.aliasAus() }
        return w
    }

    private fun ergebnis(l: Sperrende.Lage): Result<Unit> =
        if (l is Sperrende.Lage.Geloest) Result.success(Unit) else Result.failure(IllegalStateException("$l"))

    private fun beenden(w: PfadWelt): Ergebnis {
        val a = Auftrag.Kiosk.beenden()
        return w.ausfuehren(a, Freigabe(nachweis = w.nachweis(emptySet(), a)))
    }

    /** Die Fläche nach dem Pfad (`KioskActivity.beendet` → `Kioskschluss`): schließen nur bei „frei“. */
    private fun flaecheSchliessen(a: Android) {
        val l = Sperrende.abwarten(Sperrende(a::lesen, a::stoppen), a::warten)
        if (l is Sperrende.Lage.Geloest) a.schliessen()
    }

    @Test
    fun `Reihenfolge - zuerst Lock Task loesen und frei abwarten, dann Alias, dann Freigabeliste`() {
        val a = Android(stop = 12)
        val w = eingeschaltet(a)
        val r = beenden(w) as Ergebnis.Ausgefuehrt
        assertNull(r.abbruch)
        assertEquals(listOf("sperre loesen", "startbildschirm false", "freigeben"), w.kioskgeraet.aufrufe)
        assertEquals(12, a.zeit, "Alias und Freigabeliste erst nach dem Wechsel auf NONE")
        assertFalse(a.gesperrt)
        assertTrue(a.flaeche, "der Pfad schließt die Fläche nicht – sie schließt sich danach selbst")
        flaecheSchliessen(a)
        assertFalse(a.flaeche)
        assertNull(a.verstoss)
        assertTrue(w.pfad.kiosk.austrittQuittieren(), "onLockTaskModeExiting heftet nicht wieder an")
    }

    @Test
    fun `Gegenprobe - die alte Reihenfolge (Freigabeliste bei gesperrtem Kiosk) reproduziert T-B1`() {
        val a = Android(stop = 12, freigabeVerzug = 1)
        a.aliasAus()
        a.freigabeGeleert()
        assertTrue(a.blockiert)
        assertTrue(a.gesperrt && !a.flaeche)
        assertTrue(a.verstoss.orEmpty().startsWith("BlockedAppActivity"))
    }

    @Test
    fun `ohne Kiosk-Flaeche - Notausgang Freigabeliste, nachgeprueft, sonst ehrlich offen`() {
        // Gewinnt Android den Wettlauf (NONE ohne Verzug), ist der Kiosk aus und nichts offen.
        val gut = Android(stop = null, freigabeVerzug = 0).also { it.flaeche = false }
        val w = eingeschaltet(gut)
        val r = beenden(w) as Ergebnis.Ausgefuehrt
        val folge = listOf("sperre loesen", "startbildschirm false", "freigeben", "sperre frei")
        assertEquals(folge, w.kioskgeraet.aufrufe)
        assertNull(r.abbruch)
        assertFalse(gut.gesperrt)
        // Verliert er, bleibt der Lock Task gesperrt – das steht als „Lock Task“ unter den offenen Schritten.
        val schlecht = Android(stop = null, freigabeVerzug = 1).also { it.flaeche = false }
        val w2 = eingeschaltet(schlecht)
        val r2 = beenden(w2) as Ergebnis.Ausgefuehrt
        assertTrue(r2.abbruch.orEmpty().contains("Lock Task")) { "$r2" }
        assertFalse(w2.kioskablage.stand.aktiv)
        assertTrue(w2.protokoll.zeilen.any { "Kiosk beendet, offen:" in it.text && "Lock Task" in it.text })
    }

    /**
     * Eigenschaft über zufällige Verzögerungen (`stopLockTask` → NONE), Home-Drücke und Wettläufe der Freigabeliste:
     * mit Kiosk-Fläche und einer Verzögerung innerhalb der Grenze **nie** „Fläche weg, Lock Task gesperrt“, nie
     * „App is not available“, am Ende frei und geschlossen, nichts offen. Ohne wirksames Lösen (Fläche fehlt oder
     * `stopLockTask` wirkt nicht) bleibt der Lock Task nie **unbemerkt** gesperrt: dann steht „Lock Task“ im Ergebnis.
     */
    @Test
    fun `Eigenschaft - nie Flaeche weg bei gesperrtem Lock Task, nie unbemerkt gesperrt`() {
        val faelle = mutableMapOf<String, Int>()
        Eigenschaft.fuerAlle(
            Arb.int(0, Sperrende.VERSUCHE * Sperrende.TAKTE_JE_VERSUCH - 1).orNull(0.15),
            Arb.int(0, 2),
            Arb.int(0, 80).orNull(0.3),
            Arb.boolean(),
            durchlaeufe = 600,
        ) { stop, verzug, home, flaeche ->
            faelle.merge(fall(stop, verzug, home, flaeche), 1, Int::plus)
        }
        // Nicht leer: geordnetes Ende (mit Home-Druck), Notausgang gewonnen und verloren kommen alle vor.
        listOf("geordnet", "geordnet+home", "notausgang frei", "notausgang gesperrt").forEach { k ->
            assertTrue((faelle[k] ?: 0) > 0) { "Fall $k nie erzeugt: $faelle" }
        }
    }

    private fun fall(stop: Int?, verzug: Int, home: Int?, flaeche: Boolean): String {
        val a = Android(stop, verzug, home).also { it.flaeche = flaeche }
        val w = eingeschaltet(a)
        val r = beenden(w) as Ergebnis.Ausgefuehrt
        assertFalse(w.kioskablage.stand.aktiv)
        return if (flaeche && stop != null) {
            assertNull(a.verstoss) { "stop=$stop home=$home: ${a.verstoss}" }
            assertNull(r.abbruch)
            assertFalse(a.gesperrt)
            assertEquals("sperre loesen", w.kioskgeraet.aufrufe.first())
            assertFalse("sperre frei" in w.kioskgeraet.aufrufe)
            flaecheSchliessen(a)
            assertNull(a.verstoss)
            assertFalse(a.flaeche)
            if (home != null && home in 1..stop) "geordnet+home" else "geordnet"
        } else {
            assertEquals(a.gesperrt, r.abbruch.orEmpty().contains("Lock Task")) { "stop=$stop verzug=$verzug: $r" }
            if (a.gesperrt) "notausgang gesperrt" else "notausgang frei"
        }
    }
}
