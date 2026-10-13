package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.testing.Beispiele
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AenderungenTest {
    private val credentials = KatalogId("credentials")
    private val debugging = KatalogId("debugging")
    private val gut = Beispiele.fakten()

    private fun soll(vararg an: String): Soll {
        val wahl = Richtlinienwahl(stufe = null, ein = ids(*an))
        return Soll(wahl, Profile.wirksam(wahl, 1))
    }

    @Test
    fun `neutrale Verschaerfung wird gesetzt, rueckgelesen und als bestaetigter Soll gespeichert`() {
        val w = PfadWelt(fakten = gut)
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
        e as Ergebnis.Ausgefuehrt
        assertTrue(e.sollBestaetigt)
        assertEquals(listOf(Schrittergebnis.GESETZT), e.schritte.map { it.ergebnis })
        assertEquals(listOf(credentials to true), w.geraet.aufrufe)
        assertEquals(ids("credentials"), w.speicher.soll.ids)
        assertTrue(w.speicher.soll.bestaetigt)
        // vormerken (offen) → abschließen (bestätigt)
        assertEquals(listOf(ids("credentials"), emptySet()), w.speicher.geschrieben.map { it.offen })
        assertEquals(listOf(Zeilenart.VORGANG, Zeilenart.SCHRITT), w.protokoll.zeilen.map { it.art })
        assertEquals(Vorgangsentscheidung.AUSFUEHREN.name, w.protokoll.zeilen[0].ergebnis)
    }

    @Test
    fun `Lockerung ohne Nachweis braucht frische PIN, nichts geaendert`() {
        val w = PfadWelt(soll("credentials"), ids("credentials"), fakten = gut)
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, false, Herkunft.OBERFLAECHE))
        assertEquals(Ergebnis.BrauchtFrischePin(ids("credentials")), e)
        assertTrue(w.geraet.aufrufe.isEmpty())
        assertTrue(w.speicher.geschrieben.isEmpty())
        assertEquals(1, w.protokoll.zeilen.size)
        assertEquals(Vorgangsentscheidung.BRAUCHT_FRISCHE_PIN.name, w.protokoll.zeilen.single().ergebnis)
    }

    @Test
    fun `Lockerung mit Nachweis geht auch ohne lesbare Fakten, der Nachweis gilt nur einmal`() {
        val w = PfadWelt(soll("credentials", "bluetooth_sharing"), ids("credentials", "bluetooth_sharing"))
        val n = w.nachweis(ids("credentials", "bluetooth_sharing"))
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, false, Herkunft.OBERFLAECHE), Freigabe(n))
        assertTrue((e as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertEquals(listOf(credentials to false), w.geraet.aufrufe)
        val zweiter = Auftrag.Einzeln(KatalogId("bluetooth_sharing"), false, Herkunft.OBERFLAECHE)
        val zweimal = w.ausfuehren(zweiter, Freigabe(n))
        assertInstanceOf(Ergebnis.BrauchtFrischePin::class.java, zweimal)
    }

    @Test
    fun `Soll-Lockerung ohne Geraetewirkung braucht ebenfalls den Nachweis`() {
        // Soll an, Gerät schon aus: Abwählen ändert nur den Soll – bleibt eine Lockerung.
        val w = PfadWelt(soll("credentials"), emptySet(), fakten = gut)
        assertInstanceOf(
            Ergebnis.BrauchtFrischePin::class.java,
            w.ausfuehren(Auftrag.Einzeln(credentials, false, Herkunft.OBERFLAECHE)),
        )
    }

    @Test
    fun `Kachel lockert nie, auch nicht mit gueltigem Nachweis (E-23)`() {
        val w = PfadWelt(soll("credentials"), ids("credentials"), fakten = gut)
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, false, Herkunft.KACHEL), Freigabe(w.nachweis()))
        assertEquals(listOf(Pruefcode.KACHEL_NUR_IN_APP), (e as Ergebnis.Verweigert).codes)
        assertTrue(w.geraet.aufrufe.isEmpty())
        assertEquals(listOf(Pruefcode.KACHEL_NUR_IN_APP.name), w.protokoll.zeilen.single().codes)
    }

    @Test
    fun `Kachel-Verschaerfung mit Rueckfrage wird mit KACHEL_NUR_IN_APP verweigert`() {
        val w = PfadWelt(fakten = gut)
        val e = w.ausfuehren(Auftrag.Einzeln(debugging, true, Herkunft.KACHEL), PfadWelt.allesBestaetigt(w.nachweis()))
        e as Ergebnis.Verweigert
        assertEquals(listOf(Pruefcode.L1_ADB_BESTAETIGEN, Pruefcode.KACHEL_NUR_IN_APP), e.codes)
        assertTrue(w.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `L1-Verschaerfung braucht Bestaetigung mit Wort und dann frischen Nachweis`() {
        val w = PfadWelt(fakten = gut)
        val auftrag = Auftrag.Einzeln(debugging, true, Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.BrauchtBestaetigung::class.java, w.ausfuehren(auftrag))
        val ohneWort = Freigabe(bestaetigt = setOf(Pruefcode.L1_ADB_BESTAETIGEN))
        assertInstanceOf(Ergebnis.BrauchtBestaetigung::class.java, w.ausfuehren(auftrag, ohneWort))
        val mitWort = ohneWort.copy(wort = BESTAETIGUNGSWORT)
        assertEquals(Ergebnis.BrauchtFrischePin(ids("debugging")), w.ausfuehren(auftrag, mitWort))
        val e = w.ausfuehren(auftrag, mitWort.copy(nachweis = w.nachweis(ids("debugging"))))
        assertTrue((e as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertTrue(w.geraet.aufrufe.isNotEmpty() && w.geraet.aufrufe.all { it == debugging to true })
    }

    @Test
    fun `aussperr-relevante Verschaerfung ohne lesbare Fakten wird verweigert`() {
        val w = PfadWelt(fakten = null)
        val e = w.ausfuehren(
            Auftrag.Einzeln(KatalogId("accessibility_ime_allowlist"), true, Herkunft.OBERFLAECHE),
            PfadWelt.allesBestaetigt(w.nachweis()),
        )
        assertEquals(listOf(Pruefcode.FAKTEN_UNLESBAR), (e as Ergebnis.Verweigert).codes)
        assertTrue(w.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `Reaktion darf nur verschaerfen`() {
        val w = PfadWelt(Soll(Richtlinienwahl(Stufe.FESTUNG), Profile.FESTUNG), Profile.FESTUNG, fakten = gut)
        val alltag = Auftrag.Wahl(Richtlinienwahl(Stufe.ALLTAG), Herkunft.REAKTION)
        val runter = w.ausfuehren(alltag, Freigabe(w.nachweis()))
        assertTrue((runter as Ergebnis.Verweigert).grund.contains("REAKTION schwächt nie ab"))
        assertTrue(w.geraet.aufrufe.isEmpty())
        val ein = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.REAKTION))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, ein)
    }

    @Test
    fun `Abgleich stellt den Soll ohne L1-Frische wieder her (E-24), nur mit Ausstieg`() {
        val trio = ids("debugging", "factory_reset", "safe_boot")
        val s = soll("debugging", "factory_reset", "safe_boot")
        // Keine Codes, alter Export: beim Setzen wäre das verweigert worden, der Abgleich prüft es nicht neu.
        val ohneRueckweg =
            gut.copy(codesUebrig = 0, letzterExportWandMs = null, katalogAktiv = ids("factory_reset", "safe_boot"))
        val w = PfadWelt(s, ids("factory_reset", "safe_boot"), fakten = ohneRueckweg)
        val e = w.ausfuehren(Auftrag.Abgleich(trio))
        assertTrue((e as Ergebnis.Ausgefuehrt).sollBestaetigt)
        assertEquals(listOf(debugging to true), w.geraet.aufrufe)
        assertEquals(s.ids, w.speicher.soll.ids)

        val ohneAusstieg = ohneRueckweg.copy(pinGesetzt = false, biometrieKlasse3 = false, displaysperre = false)
        val w2 = PfadWelt(s, ids("factory_reset", "safe_boot"), fakten = ohneAusstieg)
        val e2 = w2.ausfuehren(Auftrag.Abgleich(trio))
        assertEquals(listOf(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE), (e2 as Ergebnis.Verweigert).codes)
    }

    @Test
    fun `Abgleich fasst IDs ausserhalb des Solls nie an und ABGLEICH gibt es nur als Abgleich`() {
        val w = PfadWelt(soll("credentials"), ids("bluetooth_sharing"), fakten = gut)
        val e = w.ausfuehren(Auftrag.Abgleich(ids("credentials", "bluetooth_sharing")))
        assertEquals(listOf(credentials to true), w.geraet.aufrufe)
        assertTrue((e as Ergebnis.Ausgefuehrt).sollBestaetigt)
        val falsch = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.ABGLEICH))
        assertInstanceOf(Ergebnis.Verweigert::class.java, falsch)
    }

    @Test
    fun `Ruecklese-Abweichung laesst den Soll offen`() {
        val w = PfadWelt(fakten = gut)
        w.geraet.ignoriertStill = setOf(credentials)
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)) as Ergebnis.Ausgefuehrt
        assertEquals(ids("credentials"), e.abweichungen)
        assertFalse(e.sollBestaetigt)
        assertEquals(ids("credentials"), w.speicher.soll.offen)
        assertEquals(true, w.protokoll.zeilen.last().sollOffen)
    }

    @Test
    fun `Bugfind N5 - unberuehrte offene IDs bleiben bei einem fremden Vorgang offen`() {
        val w = PfadWelt(fakten = gut)
        w.geraet.ignoriertStill = setOf(credentials)
        val e1 = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)) as Ergebnis.Ausgefuehrt
        assertFalse(e1.sollBestaetigt)
        assertEquals(ids("credentials"), w.speicher.soll.offen)
        // Fremder Vorgang, der credentials nicht berührt (ADB braucht die bestätigte Freigabe).
        val e2 = w.ausfuehren(
            Auftrag.Einzeln(debugging, true, Herkunft.OBERFLAECHE),
            PfadWelt.allesBestaetigt(w.nachweis()),
        ) as Ergebnis.Ausgefuehrt
        // debugging selbst ist gesetzt und rückgelesen; der Soll bleibt wegen credentials unbestätigt.
        assertEquals(listOf(credentials to true, debugging to true), w.geraet.aufrufe)
        assertTrue(e2.abweichungen.isEmpty())
        assertFalse(e2.sollBestaetigt)
        // Der Soll behält die offene credentials-ID; debugging ist bestätigt und aus `offen` raus.
        assertEquals(ids("credentials"), w.speicher.soll.offen)
        assertEquals(ids("credentials", "debugging"), w.speicher.soll.ids)
        assertEquals(ids("credentials"), w.speicher.geschrieben.last().offen)
    }

    @Test
    fun `BF-01 - eine zuvor gescheiterte offene ID, die spaeter stimmt, wird beim naechsten Vorgang bestaetigt`() {
        val w = PfadWelt(fakten = gut)
        w.geraet.ignoriertStill = setOf(credentials)
        w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE))
        assertEquals(ids("credentials"), w.speicher.soll.offen)
        // Das Gerät stimmt inzwischen (etwa gültiger Anbieter nachgetragen), ohne dass Vigil credentials berührt.
        w.geraet.zustand[credentials] = true
        val e = w.ausfuehren(
            Auftrag.Einzeln(debugging, true, Herkunft.OBERFLAECHE),
            PfadWelt.allesBestaetigt(w.nachweis()),
        ) as Ergebnis.Ausgefuehrt
        assertTrue(e.sollBestaetigt)
        assertTrue(w.speicher.soll.offen.isEmpty())
    }

    @Test
    fun `BF-01 - ein leerer Abgleich-Auftrag bestaetigt nur den Soll, ohne etwas zu setzen`() {
        val w = PfadWelt(fakten = gut)
        w.geraet.ignoriertStill = setOf(credentials)
        w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE))
        w.geraet.zustand[credentials] = true
        val vorher = w.geraet.aufrufe.size
        val e = w.ausfuehren(Auftrag.Abgleich(ids("credentials"))) as Ergebnis.Ausgefuehrt
        assertTrue(e.sollBestaetigt)
        assertEquals(vorher, w.geraet.aufrufe.size)
        assertTrue(w.speicher.soll.offen.isEmpty())
    }

    @Test
    fun `Fehler beim Setzen bricht ab, Rest nicht ausgefuehrt, alles offen und protokolliert`() {
        val w = PfadWelt(fakten = gut)
        val ziel = Richtlinienwahl(stufe = null, ein = ids("credentials", "bluetooth_sharing", "camera_dpm"))
        w.geraet.schlaegtFehl = setOf(KatalogId("camera_dpm"))
        val e = w.ausfuehren(Auftrag.Wahl(ziel, Herkunft.OBERFLAECHE)) as Ergebnis.Ausgefuehrt
        assertTrue(e.teilabbruch)
        assertEquals(
            listOf(Schrittergebnis.GESETZT, Schrittergebnis.FEHLER, Schrittergebnis.NICHT_AUSGEFUEHRT),
            e.schritte.map { it.ergebnis },
        )
        assertEquals(ids("camera_dpm", "credentials"), w.speicher.soll.offen)
        assertEquals(1 + 3, w.protokoll.zeilen.size)
    }

    @Test
    fun `ohne Protokoll keine Wirkung`() {
        val w = PfadWelt(fakten = gut)
        w.protokoll.fehlerAb = 1
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE))
        assertInstanceOf(Ergebnis.Abgebrochen::class.java, e)
        assertTrue(w.geraet.aufrufe.isEmpty())
        assertTrue(w.speicher.geschrieben.isEmpty())
    }

    @Test
    fun `Soll nicht vormerkbar - nichts gesetzt, Teilabbruch mit Zeilen`() {
        val w = PfadWelt(fakten = gut)
        w.speicher.schreibenFehlerAb = 1
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)) as Ergebnis.Ausgefuehrt
        assertTrue(e.teilabbruch)
        assertEquals(listOf(Schrittergebnis.NICHT_AUSGEFUEHRT), e.schritte.map { it.ergebnis })
        assertTrue(w.geraet.aufrufe.isEmpty())
        assertEquals(Soll.LEER, w.speicher.soll)
        assertEquals(2, w.protokoll.zeilen.size)
    }

    @Test
    fun `Soll nach dem Setzen nicht speicherbar - bleibt vorgemerkt mit Vermerk`() {
        val w = PfadWelt(fakten = gut)
        w.speicher.schreibenFehlerAb = 2
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)) as Ergebnis.Ausgefuehrt
        assertTrue(e.teilabbruch)
        assertFalse(e.sollBestaetigt)
        assertEquals(ids("credentials"), w.speicher.soll.offen)
        assertEquals("Soll nicht bestätigt gespeichert", w.protokoll.zeilen.last().text)
    }

    @Test
    fun `nicht unterstuetzte ID aendert nur den Soll`() {
        val w = PfadWelt(unterstuetzt = Katalog.ids - credentials, fakten = gut)
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)) as Ergebnis.Ausgefuehrt
        assertEquals(listOf(Schrittergebnis.NICHT_UNTERSTUETZT), e.schritte.map { it.ergebnis })
        assertTrue(w.geraet.aufrufe.isEmpty())
        assertEquals(ids("credentials"), w.speicher.soll.ids)
    }

    @Test
    fun `Stufe senken verlangt einen Nachweis, der genau die Aus-IDs deckt`() {
        val festung = Soll(Richtlinienwahl(Stufe.FESTUNG), Profile.FESTUNG)
        val w = PfadWelt(festung, Profile.FESTUNG, fakten = gut.copy(katalogAktiv = Profile.FESTUNG))
        val auftrag = Auftrag.Wahl(Richtlinienwahl(Stufe.ALLTAG), Herkunft.OBERFLAECHE)
        val aus = Profile.FESTUNG - Profile.ALLTAG
        val zuKlein = Freigabe(w.nachweis(aus - KatalogId("self_protection")))
        assertEquals(Ergebnis.BrauchtFrischePin(aus.toSortedSet()), w.ausfuehren(auftrag, zuKlein))
        val e = w.ausfuehren(auftrag, Freigabe(w.nachweis(aus))) as Ergebnis.Ausgefuehrt
        assertTrue(e.sollBestaetigt)
        assertEquals(Profile.ALLTAG, w.geraet.aktiv)
    }

    @Test
    fun `nichts zu tun schreibt eine Kopfzeile und keinen Soll`() {
        val w = PfadWelt(soll("credentials"), ids("credentials"), fakten = gut)
        val e = w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE)) as Ergebnis.Ausgefuehrt
        assertTrue(e.schritte.isEmpty())
        assertTrue(w.speicher.geschrieben.isEmpty())
        assertEquals(Vorgangsentscheidung.NICHTS_ZU_TUN.name, w.protokoll.zeilen.single().ergebnis)
    }

    @Test
    fun `Protokollzeile ist serialisierbar`() {
        val w = PfadWelt(fakten = gut)
        w.ausfuehren(Auftrag.Einzeln(credentials, true, Herkunft.OBERFLAECHE))
        val z = w.protokoll.zeilen.last()
        val text = Json.encodeToString(de.ble1st.vigil.kern.modell.Protokollzeile.serializer(), z)
        assertEquals(z, Json.decodeFromString(de.ble1st.vigil.kern.modell.Protokollzeile.serializer(), text))
        assertTrue(text.contains("\"id\":\"credentials\""))
    }

    @Test
    fun `P-03 Reaktion fuehrt den erlaubten Teil aus, die verweigerte ID bleibt offen im Soll`() {
        val w = PfadWelt(fakten = gut.copy(aktiveIme = SWIFTKEY, imeAllowlist = setOf(SWIFTKEY)))
        val wahl = Richtlinienwahl(stufe = null, ein = ids("credentials", "accessibility_ime_allowlist"))
        val e = w.ausfuehren(Auftrag.Wahl(wahl, Herkunft.REAKTION)) as Ergebnis.Ausgefuehrt
        assertEquals(listOf(credentials to true), w.geraet.aufrufe)
        assertEquals(
            mapOf(
                KatalogId("accessibility_ime_allowlist") to Schrittergebnis.NICHT_AUSGEFUEHRT,
                credentials to Schrittergebnis.GESETZT,
            ),
            e.schritte.associate { it.schritt.id to it.ergebnis },
        )
        assertFalse(e.sollBestaetigt)
        assertEquals(ids("accessibility_ime_allowlist"), w.speicher.soll.offen)
        assertEquals(ids("accessibility_ime_allowlist", "credentials"), w.speicher.soll.ids)
        assertTrue(w.protokoll.zeilen.first().text.contains("zurückgestellt"))
        // Eine einzelne verweigerte ID bleibt eine Ablehnung ohne jede Wirkung.
        val w2 = PfadWelt(fakten = gut.copy(aktiveIme = SWIFTKEY, imeAllowlist = setOf(SWIFTKEY)))
        val nur = w2.ausfuehren(Auftrag.Einzeln(KatalogId("accessibility_ime_allowlist"), true, Herkunft.REAKTION))
        assertInstanceOf(Ergebnis.Verweigert::class.java, nur)
        assertTrue(w2.geraet.aufrufe.isEmpty())
    }

    @Test
    fun `P-13 nicht bestaetigte Absicherung auto_time haelt config_date_time zurueck`() {
        val w = PfadWelt(fakten = gut)
        w.geraet.ignoriertStill = setOf(KatalogId("auto_time"))
        val wahl = Richtlinienwahl(stufe = null, ein = ids("auto_time", "config_date_time"))
        val e = w.ausfuehren(Auftrag.Wahl(wahl, Herkunft.OBERFLAECHE), PfadWelt.allesBestaetigt(w.nachweis()))
        e as Ergebnis.Ausgefuehrt
        assertEquals(
            mapOf(
                KatalogId("auto_time") to Schrittergebnis.ABWEICHUNG,
                KatalogId("config_date_time") to Schrittergebnis.NICHT_AUSGEFUEHRT,
            ),
            e.schritte.associate { it.schritt.id to it.ergebnis },
        )
        assertEquals(listOf(KatalogId("auto_time") to true), w.geraet.aufrufe)
        assertFalse(e.sollBestaetigt)
    }

    @Test
    fun `P-12 Abgleich stellt das Trio ohne Codes her, mit Hinweis in der Kopfzeile`() {
        val trio = ids("debugging", "factory_reset", "safe_boot")
        val ohneCodes = gut.copy(codesUebrig = 0, katalogAktiv = ids("factory_reset", "safe_boot"))
        val sollTrio = soll("debugging", "factory_reset", "safe_boot")
        val w = PfadWelt(sollTrio, ids("factory_reset", "safe_boot"), fakten = ohneCodes)
        w.ausfuehren(Auftrag.Abgleich(trio))
        assertTrue(w.protokoll.zeilen.first().text.contains("Hinweis: Rückbau-Trio ohne Wiederherstellungscodes"))
    }

    @Test
    fun `P-15 Verschaerfung mit Vandalismus-Potenzial braucht den frischen Nachweis`() {
        val w = PfadWelt(fakten = gut)
        val auftrag = Auftrag.Einzeln(KatalogId("location_enforce"), true, Herkunft.OBERFLAECHE)
        assertEquals(Ergebnis.BrauchtFrischePin(ids("location_enforce")), w.ausfuehren(auftrag))
        assertTrue(w.geraet.aufrufe.isEmpty())
        val e = w.ausfuehren(auftrag, Freigabe(w.nachweis()))
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, e)
    }

    private companion object {
        const val SWIFTKEY = "com.touchtype.swiftkey"
    }
}
