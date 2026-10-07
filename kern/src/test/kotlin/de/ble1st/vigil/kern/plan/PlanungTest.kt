package de.ble1st.vigil.kern.plan

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.pruefstelle.Relevanz
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.PfadArbs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlanungTest {
    private fun soll(wahl: Richtlinienwahl) = Soll(wahl, Profile.wirksam(wahl, 1))

    private fun plan(auftrag: Auftrag, soll: Soll, an: Set<KatalogId>, unterstuetzt: Set<KatalogId> = Katalog.ids) =
        Planung.planen(auftrag, soll, { id -> if (id in unterstuetzt) id in an else null }, unterstuetzt, 1)

    @Test
    fun `Lockerungen zuerst, dann neutrale, aussperr-relevante Verschaerfungen zuletzt`() {
        val vorher = soll(Richtlinienwahl(null, ein = ids("credentials", "camera_dpm")))
        val ziel = ids("config_date_time", "auto_time", "debugging", "bluetooth_sharing")
        val nachher = Richtlinienwahl(null, ein = ziel)
        val p = plan(Auftrag.Wahl(nachher, Herkunft.OBERFLAECHE), vorher, vorher.ids)
        assertEquals(
            listOf("camera_dpm", "credentials", "auto_time", "bluetooth_sharing", "config_date_time", "debugging"),
            p.schritte.map { it.id.wert },
        )
        assertEquals(ids("camera_dpm", "credentials"), p.aus)
        assertTrue(p.schritte.take(2).all { it.richtung == Richtung.LOCKERUNG })
    }

    @Test
    fun `Wahl fasst zuviel-IDs nicht an, holt fehlende Soll-IDs nach`() {
        val s = soll(Richtlinienwahl(Stufe.ALLTAG))
        val an = Profile.ALLTAG - KatalogId("credentials") + KatalogId("bluetooth")
        val p = plan(Auftrag.Wahl(Richtlinienwahl(Stufe.ALLTAG), Herkunft.OBERFLAECHE), s, an)
        val erwartet = Planschritt(KatalogId("credentials"), an = true, unterstuetzt = true, geraetNoetig = true)
        assertEquals(listOf(erwartet), p.schritte)
    }

    @Test
    fun `Einzeln ohne Aenderung von Soll und Geraet ergibt keinen Schritt, nur-Soll-Schritt ohne Geraet`() {
        val s = soll(Richtlinienwahl(null, ein = ids("credentials")))
        assertTrue(plan(Auftrag.Einzeln(KatalogId("credentials"), true, Herkunft.OBERFLAECHE), s, s.ids).istLeer)
        val nurSoll = plan(Auftrag.Einzeln(KatalogId("credentials"), false, Herkunft.OBERFLAECHE), s, emptySet())
        assertEquals(listOf(Planschritt(KatalogId("credentials"), false, true, geraetNoetig = false)), nurSoll.schritte)
        assertTrue(nurSoll.ausAmGeraet.isEmpty())
    }

    @Test
    fun `Stufe Festung abgewaehlt per Einzeln wird zur Abwahl in der Wahl`() {
        val s = soll(Richtlinienwahl(Stufe.FESTUNG))
        val p = plan(Auftrag.Einzeln(KatalogId("self_protection"), false, Herkunft.OBERFLAECHE), s, s.ids)
        assertEquals(ids("self_protection"), p.sollNeu.wahl.aus)
        assertEquals(s.ids - KatalogId("self_protection"), p.sollNeu.ids)
    }

    @Test
    fun `Abgleich plant nur Soll-IDs, die am Geraet fehlen, und laesst den Soll gleich`() {
        val s = soll(Richtlinienwahl(null, ein = ids("credentials", "camera_dpm")))
        val p = plan(Auftrag.Abgleich(ids("credentials", "camera_dpm", "bluetooth")), s, ids("camera_dpm", "bluetooth"))
        assertEquals(ids("credentials"), p.ein)
        assertEquals(s, p.sollNeu)
    }

    @Test
    fun `Einzeln waehlt Stufen-IDs ab oder zu und fuehrt andere IDs einzeln`() {
        val alltag = Richtlinienwahl(Stufe.ALLTAG)
        val ohneCredentials = Planung.einzeln(alltag, KatalogId("credentials"), false)
        assertEquals(ids("credentials"), ohneCredentials.aus)
        assertEquals(alltag, Planung.einzeln(ohneCredentials, KatalogId("credentials"), true))
        val mitUsb = Planung.einzeln(alltag, KatalogId("usb_otg"), true)
        assertEquals(ids("usb_otg"), mitUsb.ein)
        assertEquals(alltag, Planung.einzeln(mitUsb, KatalogId("usb_otg"), false))
        assertEquals(Profile.ALLTAG + KatalogId("usb_otg"), Profile.wirksam(mitUsb, 1))
        assertFalse(KatalogId("frp_policy") in Profile.wirksam(alltag, null))
    }

    @Test
    fun `PF12 Plan ist deterministisch, geordnet und jeder Schritt aendert etwas`() =
        fuerAlle(PfadArbs.fall) { f ->
            val ist = { id: KatalogId -> if (id in f.unterstuetzt) id in f.geraetAn else null }
            val p = Planung.planen(f.auftrag, f.soll, ist, f.unterstuetzt, 1)
            assertEquals(p, Planung.planen(f.auftrag, f.soll, ist, f.unterstuetzt, 1))
            val raenge = p.schritte.map { if (!it.an) 0 else if (Relevanz.istRelevant(it.id)) 2 else 1 }
            assertEquals(raenge.sorted(), raenge)
            assertEquals(p.schritte.size, p.schritte.map { it.id }.toSet().size)
            p.schritte.forEach { s ->
                assertTrue((s.id in f.soll.ids) != s.an || ist(s.id) != s.an) { "Schritt ohne Wirkung: $s" }
                assertEquals(s.an, s.id in p.sollNeu.ids)
            }
            if (f.auftrag is Auftrag.Abgleich) assertTrue(p.aus.isEmpty() && p.sollNeu == f.soll)
        }
}
