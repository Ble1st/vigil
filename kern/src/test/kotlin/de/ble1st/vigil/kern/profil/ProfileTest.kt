package de.ble1st.vigil.kern.profil

import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Plan
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.modell.Zusatz
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.VigilArbs
import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProfileTest {
    private val gut = Beispiele.fakten()
    private val frp = KatalogId("frp_policy")

    @Test
    fun `Alltag ist Warden-Produktiv plus N6 und N21, Festung dreizehn mehr`() {
        assertEquals(ALLTAG, Profile.ALLTAG.size)
        assertEquals(ALLTAG + FESTUNG_ZUSAETZLICH, Profile.FESTUNG.size)
        assertTrue(Profile.ALLTAG.containsAll(ids("debugging", "factory_reset", "frp_policy", "lockscreen_lockdown")))
        assertFalse(KatalogId("location_enforce") in Profile.FESTUNG) // E-6
        assertTrue(Profile.EINZELSCHALTER.none { it in Profile.FESTUNG || it in Profile.UNTERWEGS })
    }

    @Test
    fun `frp_policy wirkt nur mit Konto`() {
        assertTrue(frp in Profile.wirksam(Stufe.ALLTAG, emptySet(), emptySet(), gut))
        assertFalse(frp in Profile.wirksam(Stufe.ALLTAG, emptySet(), emptySet(), gut.copy(frpKonten = 0)))
        assertFalse(frp in Profile.wirksam(Stufe.ALLTAG, emptySet(), emptySet(), gut.copy(frpKonten = null)))
    }

    @Test
    fun `Festung nach Alltag braucht Abschalten, die Pruefstelle erlaubt die Lockerung`() {
        val festung = Richtlinienwahl(Stufe.FESTUNG, setOf(Zusatz.UNTERWEGS), ein = ids("forensik_schutz"))
        val alltag = Profile.stufenwechsel(festung, Stufe.ALLTAG)
        val plan = Profile.diff(festung, alltag, gut)
        assertEquals(Profile.FESTUNG - Profile.ALLTAG - Profile.UNTERWEGS, plan.aus)
        assertTrue(plan.ein.isEmpty() && plan.istLockerung)
        assertEquals(ids("forensik_schutz"), alltag.ein)
        val ist = Profile.wirksam(festung, gut)
        val u = Pruefstelle.bewerten(Anfrage.Profil(plan.aenderung(ist)), gut.copy(katalogAktiv = ist))
        assertEquals(Urteil.Erlaubt(2), u)
    }

    @Test
    fun `Alltag anwenden fragt nach dem Wort fuer debugging`() {
        val plan = Profile.diff(Richtlinienwahl(null), Richtlinienwahl(Stufe.ALLTAG), gut)
        assertEquals(Profile.ALLTAG, plan.ein)
        val u = Pruefstelle.bewerten(Profile.anfrage(plan, gut), gut)
        assertTrue(u is Urteil.Bestaetigung && u.betroffen == setOf("debugging")) { "$u" }
    }

    @Test
    fun `Stufenwechsel verwirft Abwahlen der Stufe und behaelt Experte`() {
        val ein = ids("wifi_state", "app_allowlist_suspension")
        val wahl = Richtlinienwahl(Stufe.ALLTAG, ein = ein, aus = ids("credentials"))
        val neu = Profile.stufenwechsel(wahl, Stufe.FESTUNG)
        assertEquals(Richtlinienwahl(Stufe.FESTUNG, ein = ids("wifi_state")), neu)
    }

    @Test
    fun `PR1 Alltag ist echte Teilmenge von Festung`() {
        assertTrue(Profile.FESTUNG.containsAll(Profile.ALLTAG) && Profile.FESTUNG != Profile.ALLTAG)
        fuerAlle(VigilArbs.wahl, VigilArbs.fakten) { w, f ->
            val alltag = Profile.wirksam(Stufe.ALLTAG, w.zusatz, w.ein, f)
            assertTrue(Profile.wirksam(Stufe.FESTUNG, w.zusatz, w.ein, f).containsAll(alltag))
        }
    }

    @Test
    fun `PR2 Zusatz aus aendert nur Zusatz-IDs und schaltet nur ab`() =
        fuerAlle(VigilArbs.wahl, VigilArbs.fakten) { w, f ->
            val plan = Profile.diff(w, Profile.zusatz(w, Zusatz.UNTERWEGS, an = false), f)
            assertTrue(plan.ein.isEmpty())
            assertTrue(Profile.UNTERWEGS.containsAll(plan.aus))
            assertTrue(plan.aus.none { it in Profile.ids(w.stufe) || it in w.ein })
        }

    @Test
    fun `PR3 Zusatz ein und Stufe anheben schalten nie ab`() = fuerAlle(VigilArbs.wahl, VigilArbs.fakten) { w, f ->
        assertTrue(Profile.diff(w, Profile.zusatz(w, Zusatz.UNTERWEGS, an = true), f).aus.isEmpty())
        val hoeher = if (w.stufe == null) Stufe.ALLTAG else Stufe.FESTUNG
        assertTrue(Profile.diff(w, Profile.stufenwechsel(w, hoeher), f).aus.isEmpty())
    }

    @Test
    fun `PR4 Stufenwechsel aendert Einzelschalter und Experte nie`() =
        fuerAlle(VigilArbs.wahl, Arb.enum<Stufe>().orNull(0.2), VigilArbs.fakten) { w, ziel, f ->
            val plan = Profile.diff(w, Profile.stufenwechsel(w, ziel), f)
            val stufenfrei = w.ein.filter { it !in Profile.FESTUNG && it !in Profile.UNTERWEGS }
            assertTrue(plan.schritte.none { it.id in stufenfrei }) { "$plan" }
        }

    @Test
    fun `PR5 Diff angewendet ergibt die Zielmenge`() =
        fuerAlle(VigilArbs.wahl, VigilArbs.wahl, VigilArbs.fakten) { a, b, f ->
            val vorher = Profile.wirksam(a, f)
            val plan = Profile.diff(a, b, f)
            assertEquals(Profile.wirksam(b, f), plan.aenderung(vorher).nachher)
            assertEquals(Plan.LEER, Profile.diff(a, a, f))
        }

    private companion object {
        const val ALLTAG = 18
        const val FESTUNG_ZUSAETZLICH = 13
    }
}
