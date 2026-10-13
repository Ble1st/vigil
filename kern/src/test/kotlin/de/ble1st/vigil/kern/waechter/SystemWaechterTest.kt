package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Entprellung
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.RICHTUNG
import de.ble1st.vigil.kern.ereignis.SPRUNG_MS
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Wächter #16–#20: Auto-Revoke (Zustand), Kennungen, Konten, Datenträger, Uhr (PU1). */
class SystemWaechterTest {
    @Test
    fun `Auto-Revoke - nur Zustand, nur bei Aenderung, nie Ereignis oder Ausfall`() {
        val w = WaechterWelt()
        var stand = Autorevoke(null, true)
        val a = AutoRevokeWaechter({ stand }, w.umgebung)
        a.laufen()
        a.laufen()
        assertEquals(1, w.zustaende().size)
        assertTrue(w.zustaende().single().contains("nicht lesbar"))
        stand = Autorevoke(null, false)
        a.laufen()
        assertEquals(2, w.zustaende().size)
        assertTrue(w.ereignisse.isEmpty() && w.ausfaelle().isEmpty())
    }

    @Test
    fun `Kennungen - erster Lauf still, Aenderung je Kennung ein Hinweis, unlesbar meldet nie, Namen nur Pruefwert`() {
        val w = WaechterWelt()
        var ist: Map<Kennung, String?> = mapOf(Kennung.GERAETENAME to "Pixel von Gerd", Kennung.DNS_MODUS to "off")
        val k = KennungenWaechter({ ist }, w.umgebung)
        k.laufen()
        assertTrue(w.ereignisse.isEmpty())
        ist = mapOf(Kennung.GERAETENAME to "Mallory", Kennung.DNS_MODUS to null)
        k.laufen()
        val e = w.ereignisse.single()
        assertEquals(Ereignisart.KENNUNG_GEAENDERT, e.art)
        assertEquals(Meldestufe.HINWEIS, e.stufe)
        assertEquals("Gerätename: „${pruefwert("Pixel von Gerd")}“ → „${pruefwert("Mallory")}“", e.nutzlast[TEXT])
        assertFalse(e.nutzlast[TEXT]!!.contains("Pixel"))
        assertFalse(e.nutzlast[TEXT]!!.contains("Mallory"))
        // unlesbarer DNS-Modus behielt den alten Wert: wieder lesbar und gleich ⇒ still
        ist = mapOf(Kennung.GERAETENAME to "Mallory", Kennung.DNS_MODUS to "off")
        k.laufen()
        assertEquals(1, w.ereignisse.size)
        // kein Klartext-Name in der Grundlinie
        assertFalse(w.linien.g.von(Waechter.KENNUNGEN)!!.namen.values.any { it.contains("Mallory") })
    }

    @Test
    fun `Kennungen - Namen nur als Pruefwert, Altformat wird angeglichen ohne Ereignis`() {
        val w = WaechterWelt()
        var ist: Map<Kennung, String?> = mapOf(Kennung.GERAETENAME to "Pixel von Gerd", Kennung.BT_NAME to "")
        val k = KennungenWaechter({ ist }, w.umgebung)
        k.laufen()
        assertTrue(w.ereignisse.isEmpty())
        val namen = w.linien.g.von(Waechter.KENNUNGEN)!!.namen
        assertEquals(pruefwert("Pixel von Gerd"), namen.getValue(Kennung.GERAETENAME.schluessel))
        assertEquals("", namen.getValue(Kennung.BT_NAME.schluessel))
        // Altformat (vor E-106: „kurz#prüfwert“) in der Grundlinie ⇒ Umstieg ohne Fehl-Ereignis
        val alt = w.linien.g.von(Waechter.KENNUNGEN)!!
        val altFormat = alt.copy(
            namen = alt.namen.mapValues {
                if (it.key == Kennung.GERAETENAME.schluessel) "Pi…#${pruefwert("Pixel von Gerd")}" else it.value
            },
        )
        w.linien.g = w.linien.g.mit(Waechter.KENNUNGEN, altFormat)
        k.laufen()
        assertTrue(w.ereignisse.isEmpty())
        assertEquals(
            pruefwert("Pixel von Gerd"),
            w.linien.g.von(Waechter.KENNUNGEN)!!.namen.getValue(Kennung.GERAETENAME.schluessel),
        )
        // Anzeige: leer heißt „nicht gesetzt“ (neu und alt), sonst nur der Prüfwert
        assertEquals("nicht gesetzt", Kennungen.anzeige(Kennung.BT_NAME, ""))
        assertEquals("nicht gesetzt", Kennungen.anzeige(Kennung.BT_NAME, "#${pruefwert("")}"))
        assertEquals("„${pruefwert("Audi")}“", Kennungen.anzeige(Kennung.BT_NAME, pruefwert("Audi")))
        assertEquals("„${pruefwert("Audi")}“", Kennungen.anzeige(Kennung.BT_NAME, "Au…#${pruefwert("Audi")}"))
    }

    @Test
    fun `Konten - hinzu Warnung, Google weg Gefahr nur mit frp, sonst Warnung, anderes weg Hinweis`() {
        val w = WaechterWelt()
        var konten = listOf(Konto("com.google", "gerd@gmail.com"), Konto("org.mail", "gerd"))
        var frp = true
        val k = KontenWaechter({ konten }, w.umgebung) { frp }
        k.laufen()
        assertTrue(w.ereignisse.isEmpty())
        konten = konten + Konto("com.google", "mallory@gmail.com")
        k.laufen()
        val hinzu = w.ereignisse.single()
        assertEquals(Meldestufe.WARNUNG, hinzu.stufe)
        assertEquals(KontenWaechter.HINZU, hinzu.nutzlast[RICHTUNG])
        assertEquals("com.google (${pruefwert("mallory@gmail.com")})", hinzu.nutzlast[NAME])
        assertFalse(hinzu.nutzlast[NAME]!!.contains("mallory"))
        konten = listOf(Konto("org.mail", "gerd"))
        k.laufen()
        assertEquals(Meldestufe.GEFAHR, w.ereignisse.last().stufe)
        frp = false
        konten = listOf(Konto("com.google", "x@gmail.com"))
        k.laufen() // org.mail weg (Hinweis), Google hinzu (Warnung)
        assertEquals(Meldestufe.HINWEIS, w.ereignisse.last().stufe)
        konten = emptyList()
        k.laufen()
        assertEquals(Meldestufe.WARNUNG, w.ereignisse.last().stufe)
        assertFalse(w.linien.g.von(Waechter.KONTEN)!!.namen.values.any { it.contains("gerd@") })
    }

    @Test
    fun `W-04 Konten - ein von der Pipeline entprelltes Ereignis wird nicht verbraucht und kommt im naechsten Lauf`() {
        val w = WaechterWelt()
        var schlucken = false
        val umgebung = Waechterumgebung(
            w.linien, w.gesundheit, { w.ereignisse += it }, { w.befunde += it }, w.uhr,
            verarbeitet = { e ->
                if (!schlucken) w.ereignisse += e
                !schlucken
            },
        )
        var konten = listOf(Konto("org.mail", "gerd"))
        val k = KontenWaechter({ konten }, umgebung) { true }
        k.laufen()
        konten = konten + Konto("com.google", "mallory@gmail.com")
        schlucken = true
        k.laufen()
        assertTrue(w.ereignisse.isEmpty())
        // die Grundlinie kennt das neue Konto noch nicht
        assertEquals(1, w.linien.g.von(Waechter.KONTEN)!!.bekannt.size)
        schlucken = false
        k.laufen()
        assertEquals(KontenWaechter.HINZU, w.ereignisse.single().nutzlast[RICHTUNG])
        assertEquals(2, w.linien.g.von(Waechter.KONTEN)!!.bekannt.size)
    }

    @Test
    fun `W-04 Entprell-Schluessel - anderes Konto, anderer Datentraeger und andere Stufe werden nicht verschluckt`() {
        val a = Ereignis(Ereignisart.KONTO_GEAENDERT, 0, 0, "x", mapOf(RICHTUNG to "weg", DETAIL to "com.google (1)"))
        val b = a.copy(nutzlast = mapOf(RICHTUNG to "weg", DETAIL to "org.mail (2)"))
        assertNotEquals(a.schluessel, b.schluessel)
        assertNotEquals(a.schluessel, a.copy(stufe = Meldestufe.GEFAHR).schluessel)
        val s = Entprellung.pruefen(Entprellung.Stand(), a).stand
        assertTrue(Entprellung.pruefen(s, b.copy(laufMs = 1_000)).durch)
        assertFalse(Entprellung.pruefen(s, a.copy(laufMs = 1_000)).durch)
    }

    @Test
    fun `Konten - Merkmal nur Typ und Pruefwert, Schluessel unterscheidet Namen`() {
        val a = Konto("com.google", "gerd@gmail.com")
        assertEquals("com.google|${pruefwert("gerd@gmail.com")}", Konten.merkmal(a))
        assertFalse(Konten.merkmal(a).contains("gerd"))
        assertEquals(Konten.schluessel(a), Konten.schluessel(Konto("com.google", "gerd@gmail.com")))
        assertNotEquals(Konten.schluessel(a), Konten.schluessel(Konto("com.google", "x@gmail.com")))
    }

    @Test
    fun `Datentraeger - ein Hinweis, gesperrt Warnung, aus Hinweis, usb_otg im Soll Soll-Abweichung und Abgleich`() {
        val w = WaechterWelt()
        var lage = Datentraegerlage(emptyList(), gesperrt = false)
        var otg = false
        var abgleiche = 0
        val d = DatentraegerWaechter({ lage }, w.umgebung, { otg }) { abgleiche++ }
        d.laufen()
        lage = Datentraegerlage(listOf(Datentraeger("1234-ABCD", "SD-Karte")), gesperrt = false)
        d.laufen()
        assertEquals(listOf(Ereignisart.DATENTRAEGER_EIN), w.ereignisse.map { it.art })
        assertEquals(Meldestufe.HINWEIS, w.ereignisse.last().stufe)
        lage = Datentraegerlage(emptyList(), gesperrt = true)
        d.laufen()
        assertEquals(Ereignisart.DATENTRAEGER_AUS, w.ereignisse.last().art)
        otg = true
        lage = Datentraegerlage(listOf(Datentraeger("9999-0000", "USB-Stick")), gesperrt = true)
        d.laufen()
        assertEquals(
            listOf(Ereignisart.DATENTRAEGER_EIN, Ereignisart.SOLL_ABWEICHUNG),
            w.ereignisse.takeLast(2).map { it.art },
        )
        assertEquals(Meldestufe.WARNUNG, w.ereignisse.takeLast(2).first().stufe)
        assertEquals(1, abgleiche)
    }

    @Test
    fun `Uhr - Sprung im selben Boot, Neustart vergleicht nur die Marke, Ereignis traegt den Sprung`() {
        val minute = 60_000L
        val s0 = UhrBewerter.bewerten(null, Uhrprobe(1_000 * minute, 10 * minute, 1, null)).stand
        // zwei Stunden zurück im selben Boot, ohne Netzzeit ⇒ Warnung
        val p1 = Uhrprobe(1_000 * minute + minute - 120 * minute, 11 * minute, 1, null)
        val b1 = UhrBewerter.bewerten(s0, p1)
        assertEquals(Meldestufe.WARNUNG, b1.stufe)
        assertEquals(-120 * minute, b1.sprungMs)
        assertEquals(s0.markeMs, b1.stand.markeMs)
        val e = UhrWaechter.ereignis(b1, p1)!!
        assertEquals((-120 * minute).toString(), e.nutzlast[SPRUNG_MS])
        // vorstellen: Hinweis, Marke nur um die verstrichene Zeit
        val p2 = Uhrprobe(p1.wandMs + 60 * minute, 12 * minute, 1, null)
        val b2 = UhrBewerter.bewerten(b1.stand, p2)
        assertEquals(Meldestufe.HINWEIS, b2.stufe)
        // nach Neustart 10 min vor der Marke ⇒ Warnung ohne Sprung im selben Boot
        val p3 = Uhrprobe(b2.stand.markeMs - 10 * minute, minute, 2, null)
        assertEquals(Meldestufe.WARNUNG, UhrBewerter.bewerten(b2.stand, p3).stufe)
        // kleine Korrektur ⇒ nichts
        val p4 = Uhrprobe(p2.wandMs + minute + 30_000, 13 * minute, 1, null)
        assertNull(UhrBewerter.bewerten(b2.stand, p4).stufe)
    }

    @Test
    fun `Uhr P-01 - Datum vor und Neustart hebt die Marke nur um den Spielraum, die Netzzeit bestaetigt`() {
        val minute = 60_000L
        val jahr = 365L * 24 * 60 * minute
        val s0 = UhrBewerter.bewerten(null, Uhrprobe(START, 10 * minute, 1, null)).stand
        // Datum ein Jahr vor, Neustart, ohne Netzzeit: Marke steigt höchstens um Laufzeit + Spielraum.
        val vergiftet = UhrBewerter.bewerten(s0, Uhrprobe(START + jahr, minute, 2, null))
        assertEquals(s0.markeMs + minute + UhrBewerter.NEUSTART_SPIELRAUM_MS, vergiftet.stand.markeMs)
        // Datum zurück (im selben Boot): die Marke bleibt, sie wird nie wieder um das Jahr gehoben.
        val zurueck = UhrBewerter.bewerten(vergiftet.stand, Uhrprobe(START + minute, 2 * minute, 2, null))
        assertEquals(vergiftet.stand.markeMs, zurueck.stand.markeMs)
        // Auch im selben Boot steigt sie nur mit der Laufuhr (plus Schwelle), nicht mit der falschen Wanduhr.
        val weiter = UhrBewerter.bewerten(vergiftet.stand, Uhrprobe(START + jahr + 6 * minute, 7 * minute, 2, null))
        assertTrue(weiter.stand.markeMs <= vergiftet.stand.markeMs + 6 * minute + UhrBewerter.SCHWELLE_MS)
        // Eine stimmige Netzzeit bestätigt die Wanduhr (legitim lang aus gewesen): die Marke folgt ihr voll.
        val netz = UhrBewerter.bewerten(s0, Uhrprobe(START + 3 * jahr, minute, 3, START + 3 * jahr))
        assertEquals(START + 3 * jahr, netz.stand.markeMs)
        // Normale Neustarts ohne Sprung ändern nichts am bisherigen Verhalten.
        val normal = UhrBewerter.bewerten(s0, Uhrprobe(START + 30 * minute, minute, 2, null))
        assertEquals(START + 30 * minute, normal.stand.markeMs)
    }

    /**
     * **PU1** „Uhr-Sprung-Bewerter“: für beliebige Folgen von Messungen (Wanduhr springt, Laufuhr steigt, Neustarts,
     * Netzzeit mal da, mal nicht) gilt: (a) die Marke sinkt nie, (b) im selben Boot ist ein Sprung unter der Schwelle
     * nie ein Ereignis, (c) ein Ereignis trägt immer einen Sprung.
     */
    @Test
    fun `PU1 Sprung unter der Schwelle kein Ereignis, Marke monoton`() = fuerAlle(
        Arb.list(SCHRITT, 1..25),
        durchlaeufe = 1_000,
    ) { schritte ->
        var stand: Uhrstand? = null
        var wand = START
        var lauf = 0L
        var boot = 1L
        schritte.forEach { s ->
            if (s.neustart) {
                boot++
                lauf = 0L
            }
            lauf += s.dauer
            wand += s.dauer + s.sprung
            val p = Uhrprobe(wand, lauf, boot, s.netz?.let { wand + it })
            val b = UhrBewerter.bewerten(stand, p)
            stand?.let { alt ->
                assertTrue(b.stand.markeMs >= alt.markeMs) { "Marke sank: ${alt.markeMs} → ${b.stand.markeMs}" }
                val gleicherBoot = alt.bezugBoot == boot && lauf >= alt.bezugLaufMs
                if (gleicherBoot && kotlin.math.abs(s.sprung) < UhrBewerter.SCHWELLE_MS) {
                    assertNull(b.stufe) { "Ereignis ohne Sprung über der Schwelle: $s" }
                }
            }
            if (b.stufe != null) assertTrue(b.sprungMs != null)
            stand = b.stand
        }
    }

    private data class Schritt(val dauer: Long, val sprung: Long, val neustart: Boolean, val netz: Long?)

    private companion object {
        const val START = 1_800_000_000_000L
        const val STUNDEN = 72L * 3_600_000L

        val SCHRITT: Arb<Schritt> = arbitrary {
            Schritt(
                dauer = Arb.long(0L..3_600_000L).bind(),
                sprung = Arb.long(-STUNDEN..STUNDEN).bind().let { if (Arb.boolean().bind()) it / 1_000 else it },
                neustart = Arb.boolean().bind() && Arb.boolean().bind(),
                netz = Arb.long(-600_000L..600_000L).orNull(0.5).bind(),
            )
        }
    }
}
