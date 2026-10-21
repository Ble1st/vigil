package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.ports.Appstand
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.list
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Register der App-Regeln: Abbildung auf den Appstand, Zeilen der Detailseite, Aufträge, Merker-Schlüssel. */
class AppregisterTest {
    private val kamera = "android.permission.CAMERA"
    private val kontakte = "android.permission.READ_CONTACTS"

    private fun sicht(
        pausiertSoll: Boolean = false,
        pausiertIst: Boolean? = false,
        freigegeben: Boolean = false,
        vertraut: Boolean = false,
        angefordert: Set<String> = setOf(kamera, kontakte),
        gewaehrt: Set<String> = emptySet(),
        entzogen: Set<String> = emptySet(),
        geschuetzt: Boolean = false,
        zurueckgegeben: Set<String> = emptySet(),
    ) = Appsicht(
        "org.a", pausiertSoll, pausiertIst, freigegeben, vertraut, angefordert, gewaehrt, entzogen, geschuetzt,
        zurueckgegeben = zurueckgegeben,
    )

    private fun Appsicht.zeile(regel: Appregel, parameter: String? = null) =
        Appregister.zeilen(this).single { it.regel == regel && it.parameter == parameter }

    // --- Abbildung --------------------------------------------------------------------------------------------------

    @Test
    fun `Abbildung der alten Felder auf Regeleintraege`() {
        val stand = Appstand(
            pausiert = setOf("org.p"),
            freigegeben = setOf("org.f"),
            vertraut = setOf("org.v"),
            entzogen = mapOf("org.p" to setOf(kamera)),
        )
        val p = Appregister.eintraege(stand, "org.p", setOf(kamera, kontakte))
        assertEquals(
            listOf(
                Appeintrag("org.p", Appregel.AUSFUEHREN, null, Appzustand.VERBOTEN, Regelquelle.APP),
                Appeintrag("org.p", Appregel.RECHT, kamera, Appzustand.VERBOTEN, Regelquelle.APP),
                Appeintrag("org.p", Appregel.RECHT, kontakte, Appzustand.STANDARD, Regelquelle.GLOBAL),
                Appeintrag("org.p", Appregel.VERTRAUEN, null, Appzustand.STANDARD, Regelquelle.GLOBAL),
                Appeintrag("org.p", Appregel.MOBILDATEN, null, Appzustand.STANDARD, Regelquelle.GLOBAL),
            ),
            p,
        )
        assertEquals(Appzustand.ERLAUBT, Appregister.eintraege(stand, "org.f").first().zustand)
        assertEquals(
            Appzustand.ERLAUBT,
            Appregister.eintraege(stand, "org.v").single { it.regel == Appregel.VERTRAUEN }.zustand,
        )
        val leer = Appregister.eintraege(stand, "org.x")
        assertTrue(leer.all { it.zustand == Appzustand.STANDARD && it.quelle == Regelquelle.GLOBAL })
    }

    /** Die Abbildung ist verlustfrei: Eintraege → Stand → Eintraege ist die Identität (ohne Migration). */
    @Test
    fun `Hin- und Zurueckabbildung ist verlustfrei`() = fuerAlle(Arb.list(PAKET_ARB, 0..5)) { roh ->
        val pakete = roh.distinctBy { it.name }
        val stand = Appstand(
            pausiert = pakete.filter { it.pausiert }.mapTo(sortedSetOf()) { it.name },
            freigegeben = pakete.filter { it.freigegeben && !it.pausiert }.mapTo(sortedSetOf()) { it.name },
            vertraut = pakete.filter { it.vertraut }.mapTo(sortedSetOf()) { it.name },
            entzogen = pakete.filter { it.rechte.isNotEmpty() }.associate { it.name to it.rechte },
            signaturen = mapOf("org.sig" to "AB"),
            offen = setOf("org.x#AUSFUEHREN"),
            mobildatenGesperrt = pakete.filter { it.vertraut != it.pausiert }.mapTo(sortedSetOf()) { it.name },
        )
        val namen = pakete.map { it.name }.toSet()
        val eintraege = namen.flatMap { Appregister.eintraege(stand, it) }
        assertEquals(stand, Appregister.anwenden(stand, eintraege))
        val nurApp = eintraege.filter { it.quelle == Regelquelle.APP }
        val ohne = Appstand(signaturen = stand.signaturen, offen = stand.offen)
        assertEquals(stand, Appregister.anwenden(ohne, nurApp))
    }

    // --- Zeilen -----------------------------------------------------------------------------------------------------

    @Test
    fun `Ausfuehren - Standard, pausiert, freigegeben, Fremdpause und Abweichung`() {
        val standard = sicht().zeile(Appregel.AUSFUEHREN)
        assertEquals(Appzustand.STANDARD, standard.zustand)
        assertEquals(Regelquelle.GLOBAL, standard.quelle)
        assertEquals(setOf(Appzustand.VERBOTEN), standard.waehlbar)

        val pausiert = sicht(pausiertSoll = true, pausiertIst = true).zeile(Appregel.AUSFUEHREN)
        assertEquals(Appzustand.VERBOTEN, pausiert.zustand)
        assertTrue(pausiert.ueberschrieben)
        assertEquals(setOf(Appzustand.ERLAUBT), pausiert.waehlbar)
        assertEquals(Appzustand.ERLAUBT, pausiert.zuruecksetzen)
        assertFalse(pausiert.abweichend)

        val frei = sicht(freigegeben = true).zeile(Appregel.AUSFUEHREN)
        assertEquals(Appzustand.ERLAUBT, frei.zustand)
        assertEquals(setOf(Appzustand.VERBOTEN), frei.waehlbar)

        val fremd = sicht(pausiertIst = true).zeile(Appregel.AUSFUEHREN)
        assertEquals(Appzustand.VERBOTEN, fremd.zustand)
        assertEquals(Regelquelle.GLOBAL, fremd.quelle)
        assertTrue(fremd.waehlbar.isEmpty()) { "Vigil gibt nur eigene Pausen frei" }

        assertTrue(sicht(pausiertSoll = true, pausiertIst = false).zeile(Appregel.AUSFUEHREN).abweichend)
        assertTrue(sicht(freigegeben = true, pausiertIst = true).zeile(Appregel.AUSFUEHREN).abweichend)
        assertFalse(sicht(pausiertSoll = true, pausiertIst = null).zeile(Appregel.AUSFUEHREN).abweichend)
    }

    @Test
    fun `geschuetzte App bekommt keine Verschaerfung angeboten`() {
        val s = sicht(geschuetzt = true)
        assertTrue(s.zeile(Appregel.AUSFUEHREN).waehlbar.isEmpty())
        assertTrue(s.zeile(Appregel.RECHT, kamera).waehlbar.isEmpty())
        // Zurückgeben (Lockerung) bleibt, auch für geschützte und vertraute Apps.
        val mitEntzug = sicht(geschuetzt = true, vertraut = true, entzogen = setOf(kontakte))
        assertEquals(setOf(Appzustand.STANDARD), mitEntzug.zeile(Appregel.RECHT, kontakte).waehlbar)
    }

    @Test
    fun `Einzelrechte - Sensorrecht zurueckgebbar, vertraute App ohne Verweigern`() {
        // Plan §4.1: nie erteilen – zurückgeben (DEFAULT) aber ja, sonst bliebe das Recht in Android gesperrt.
        val z = sicht(entzogen = setOf(kamera)).zeile(Appregel.RECHT, kamera)
        assertEquals(Appzustand.VERBOTEN, z.zustand)
        assertEquals(setOf(Appzustand.STANDARD), z.waehlbar)
        assertEquals(Appzustand.STANDARD, z.zuruecksetzen)

        // Zurückgegeben: Standard, aber als App-Eintrag (der Wächter #15 lässt es in Ruhe); erneut verweigerbar.
        val zurueck = sicht(zurueckgegeben = setOf(kamera)).zeile(Appregel.RECHT, kamera)
        assertEquals(Appzustand.STANDARD, zurueck.zustand)
        assertEquals(Regelquelle.APP, zurueck.quelle)
        assertEquals(setOf(Appzustand.VERBOTEN), zurueck.waehlbar)

        val offen = sicht().zeile(Appregel.RECHT, kamera)
        assertEquals(Appzustand.STANDARD, offen.zustand)
        assertEquals(Regelquelle.GLOBAL, offen.quelle)
        assertEquals(setOf(Appzustand.VERBOTEN), offen.waehlbar)

        val nichtSensor = sicht(entzogen = setOf(kontakte)).zeile(Appregel.RECHT, kontakte)
        assertEquals(setOf(Appzustand.STANDARD), nichtSensor.waehlbar)
        assertEquals(Appzustand.STANDARD, nichtSensor.zuruecksetzen)

        // E-73: einer vertrauten App entzieht Vigil nichts.
        assertTrue(sicht(vertraut = true).zeile(Appregel.RECHT, kontakte).waehlbar.isEmpty())
        val widerspruch = sicht(entzogen = setOf(kontakte), gewaehrt = setOf(kontakte))
        assertTrue(widerspruch.zeile(Appregel.RECHT, kontakte).abweichend)
    }

    @Test
    fun `Mobilfunkdaten und Browser - Zeilen, Auftraege, verlustfreie Abbildung`() {
        val chrome = "com.android.chrome"
        val m = sicht().zeile(Appregel.MOBILDATEN)
        assertEquals(Appzustand.STANDARD, m.zustand)
        assertEquals(setOf(Appzustand.VERBOTEN), m.waehlbar)
        val gesperrt = sicht().copy(mobildatenSoll = true, mobildatenIst = false).zeile(Appregel.MOBILDATEN)
        assertEquals(setOf(Appzustand.STANDARD), gesperrt.waehlbar)
        assertTrue(gesperrt.abweichend && gesperrt.ueberschrieben)
        // nur am Gerät gesperrt (halber Vorgang): Anzeige ohne Aktion
        assertTrue(sicht().copy(mobildatenIst = true).zeile(Appregel.MOBILDATEN).waehlbar.isEmpty())
        assertTrue(sicht(geschuetzt = true).zeile(Appregel.MOBILDATEN).waehlbar.isEmpty())
        // „Browser härten“ nur bei unterstützten Browsern
        assertTrue(Appregister.zeilen(sicht()).none { it.regel == Appregel.BROWSER })
        val b = sicht().copy(paket = chrome, browserSoll = true, browserIst = true).zeile(Appregel.BROWSER)
        assertEquals(Appzustand.VERBOTEN, b.zustand)
        assertEquals(setOf(Appzustand.STANDARD), b.waehlbar)
        assertEquals(null, Appregister.auftrag("org.a", Appregel.BROWSER, null, Appzustand.VERBOTEN))
        assertEquals(
            Auftrag.Mobildaten("org.a", sperren = true, herkunft = Herkunft.OBERFLAECHE),
            Appregister.auftrag("org.a", Appregel.MOBILDATEN, null, Appzustand.VERBOTEN),
        )
        val stand = Appstand(mobildatenGesperrt = setOf(chrome, "org.a"), browserGehaertet = setOf(chrome))
        val e = Appregister.eintraege(stand, chrome)
        assertEquals(stand, Appregister.anwenden(stand, e))
        assertEquals(Appstand(mobildatenGesperrt = setOf("org.a")), Appregister.anwenden(stand, e.map {
            it.copy(zustand = Appzustand.STANDARD, quelle = Regelquelle.GLOBAL)
        }))
    }

    @Test
    fun `Vertrauen und Reihenfolge der Zeilen`() {
        val z = Appregister.zeilen(sicht(vertraut = true))
        assertEquals(
            listOf(Appregel.AUSFUEHREN, Appregel.RECHT, Appregel.RECHT, Appregel.VERTRAUEN, Appregel.MOBILDATEN),
            z.map { it.regel },
        )
        assertEquals(listOf(kamera, kontakte).sorted(), z.mapNotNull { it.parameter })
        val v = z.single { it.regel == Appregel.VERTRAUEN }
        assertEquals(Appzustand.ERLAUBT, v.zustand)
        assertEquals(setOf(Appzustand.STANDARD), v.waehlbar)
        assertEquals(setOf(Appzustand.ERLAUBT), sicht().zeile(Appregel.VERTRAUEN).waehlbar)
        assertTrue(Appregister.abweichungen(sicht()).isEmpty())
    }

    // --- Aufträge ---------------------------------------------------------------------------------------------------

    @Test
    fun `Auftraege - Pausieren Verschaerfung, Freigeben und Zurueckgeben Lockerung, nie erlauben`() {
        val o = Herkunft.OBERFLAECHE
        val pausieren = Appregister.auftrag("org.a", Appregel.AUSFUEHREN, null, Appzustand.VERBOTEN)
        assertEquals(Auftrag.Pakete(setOf("org.a"), true, o), pausieren)
        assertFalse(pausieren!!.lockert)
        val freigeben = Appregister.auftrag("org.a", Appregel.AUSFUEHREN, null, Appzustand.ERLAUBT)
        assertTrue(freigeben!!.lockert)
        assertNull(Appregister.auftrag("org.a", Appregel.AUSFUEHREN, null, Appzustand.STANDARD))

        val verweigern = Appregister.auftrag("org.a", Appregel.RECHT, kontakte, Appzustand.VERBOTEN)
        assertEquals(Auftrag.Rechte("org.a", setOf(kontakte), entziehen = true, herkunft = o), verweigern)
        val zurueck = Appregister.auftrag("org.a", Appregel.RECHT, kontakte, Appzustand.STANDARD)
        assertTrue(zurueck!!.lockert)
        assertEquals(
            Auftrag.Rechte("org.a", setOf(kamera), entziehen = false, herkunft = o),
            Appregister.auftrag("org.a", Appregel.RECHT, kamera, Appzustand.STANDARD),
        )
        assertNull(Appregister.auftrag("org.a", Appregel.RECHT, kamera, Appzustand.ERLAUBT)) {
            "Sensorrecht nie erteilen"
        }
        assertNull(Appregister.auftrag("org.a", Appregel.RECHT, kontakte, Appzustand.ERLAUBT)) { "nie erteilen" }
        assertNull(Appregister.auftrag("org.a", Appregel.RECHT, null, Appzustand.VERBOTEN))

        assertEquals(
            Auftrag.Vertrauen("org.a", true, o),
            Appregister.auftrag("org.a", Appregel.VERTRAUEN, null, Appzustand.ERLAUBT),
        )
        assertEquals(
            Auftrag.Vertrauen("org.a", false, o),
            Appregister.auftrag("org.a", Appregel.VERTRAUEN, null, Appzustand.STANDARD),
        )
        assertNull(Appregister.auftrag("org.a", Appregel.VERTRAUEN, null, Appzustand.VERBOTEN))
    }

    @Test
    fun `Regeln lockern genau dort, wo der Pfad den Nachweis verlangt`() {
        assertTrue(Appregel.AUSFUEHREN.lockert(Appzustand.ERLAUBT))
        assertFalse(Appregel.AUSFUEHREN.lockert(Appzustand.VERBOTEN))
        assertTrue(Appregel.RECHT.lockert(Appzustand.STANDARD))
        assertFalse(Appregel.RECHT.lockert(Appzustand.VERBOTEN))
        assertTrue(Appregel.VERTRAUEN.lockert(Appzustand.ERLAUBT))
        assertFalse(Appregel.VERTRAUEN.lockert(Appzustand.STANDARD))
        // Jeder wählbare Zielzustand hat einen Auftrag, dessen `lockert` zur Regel passt.
        Appregel.entries.forEach { r ->
            r.waehlbar.forEach { z ->
                val paket = if (r == Appregel.BROWSER) "com.android.chrome" else "org.a"
                val a = Appregister.auftrag(paket, r, kontakte.takeIf { r == Appregel.RECHT }, z)!!
                assertEquals(r.lockert(z), a.lockert) { "$r $z" }
            }
        }
    }

    // --- Merker -----------------------------------------------------------------------------------------------------

    @Test
    fun `Merker-Schluessel Rundweg und unlesbare Schluessel`() {
        assertEquals("org.a#AUSFUEHREN", Appmerker.schluessel("org.a", Appregel.AUSFUEHREN))
        assertEquals("org.a#RECHT#$kamera", Appmerker.schluessel("org.a", Appregel.RECHT, kamera))
        assertEquals(
            Appmerker.Teile("org.a", Appregel.RECHT, kamera),
            Appmerker.lesen("org.a#RECHT#$kamera"),
        )
        assertEquals(Appmerker.Teile("org.a", Appregel.AUSFUEHREN, null), Appmerker.lesen("org.a#AUSFUEHREN"))
        assertNull(Appmerker.lesen("org.a"))
        assertNull(Appmerker.lesen("org.a#UNBEKANNT"))
        assertNull(Appmerker.lesen("#AUSFUEHREN"))
    }

    private data class Paket(
        val name: String,
        val pausiert: Boolean,
        val freigegeben: Boolean,
        val vertraut: Boolean,
        val rechte: Set<String>,
    )

    private companion object {
        val PAKET_ARB: Arb<Paket> = arbitrary { rs ->
            val r = rs.random
            Paket(
                name = "org.p${r.nextInt(8)}",
                pausiert = r.nextBoolean(),
                freigegeben = r.nextBoolean(),
                vertraut = r.nextBoolean(),
                rechte = if (r.nextBoolean()) emptySet() else setOf("android.permission.CAMERA", "x.R${r.nextInt(3)}"),
            )
        }
    }
}
