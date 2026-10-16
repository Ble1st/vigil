package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.KENNUNG
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.RICHTUNG
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Bluetooth-Kopplung: Grundlinie, neu = Warnung, weg = Hinweis, BT aus, nie Klartext-MAC, Übernehmen, Ausfall. */
class BluetoothWaechterTest {
    private val welt = WaechterWelt()
    private var lage: Bluetoothlage? = Bluetoothlage(true, listOf(KOPFHOERER))
    private val w = BluetoothWaechter({ lage }, welt.umgebung)

    @AfterEach
    fun salzZurueck() = Pruefsalz.festlegen(null)

    private fun alleTexte(): String =
        (welt.ereignisse.flatMap { it.nutzlast.values + Meldetexte.fuer(it).lang } + welt.befunde.map { it.text } +
            welt.linien.g.toString()).joinToString("\n")

    @Test
    fun `erster Lauf Grundlinie, neues Geraet WARNUNG, entkoppelt HINWEIS`() {
        assertEquals(0, w.laufen().ereignisse)
        assertTrue(welt.zustaende().single().contains("1 gekoppelte Geräte"))
        lage = Bluetoothlage(true, listOf(KOPFHOERER, FREMD))
        assertEquals(1, w.laufen().ereignisse)
        val neu = welt.ereignisse.single()
        assertEquals(Ereignisart.BLUETOOTH_KOPPLUNG, neu.art)
        assertEquals(Meldestufe.WARNUNG, neu.stufe)
        assertEquals(BluetoothWaechter.HINZU, neu.nutzlast[RICHTUNG])
        assertEquals(Bluetoothkennung.KURZ, neu.nutzlast.getValue(KENNUNG).length)
        assertEquals(0, w.laufen().ereignisse) // gemeldet, kein zweites Mal
        assertEquals(1, welt.linien.g.von(Waechter.BLUETOOTH_KOPPLUNG)!!.gemeldet.size)
        lage = Bluetoothlage(true, listOf(FREMD))
        w.laufen()
        val weg = welt.ereignisse.last()
        assertEquals(Meldestufe.HINWEIS, weg.stufe)
        assertEquals(BluetoothWaechter.WEG, weg.nutzlast[RICHTUNG])
    }

    @Test
    fun `nie Klartext-MAC im Protokoll, in Meldung oder Grundlinie`() {
        w.laufen()
        lage = Bluetoothlage(true, listOf(KOPFHOERER, FREMD))
        w.laufen()
        lage = Bluetoothlage(true, emptyList())
        w.laufen()
        val alles = alleTexte()
        listOf(KOPFHOERER, FREMD, KOPFHOERER.replace(":", ""), FREMD.lowercase()).forEach {
            assertFalse(alles.contains(it, ignoreCase = true), it)
        }
        assertFalse(lage.toString().contains(":"))
    }

    @Test
    fun `Bluetooth aus - kein Vergleich, Grundlinie bleibt, kein Ausfall`() {
        w.laufen()
        val vorher = welt.linien.g
        lage = Bluetoothlage(false, emptyList())
        val b = w.laufen()
        assertEquals(null, b.ausfall)
        assertEquals(vorher, welt.linien.g)
        assertTrue(welt.ereignisse.isEmpty())
    }

    @Test
    fun `Grundlinie uebernehmen - gemeldete Geraete werden bekannt`() {
        w.laufen()
        lage = Bluetoothlage(true, listOf(KOPFHOERER, FREMD))
        w.laufen()
        assertTrue(w.uebernehmbar)
        assertTrue(w.uebernehmen("Test"))
        val g = welt.linien.g.von(Waechter.BLUETOOTH_KOPPLUNG)!!
        assertEquals(2, g.bekannt.size)
        assertTrue(g.gemeldet.isEmpty())
        lage = Bluetoothlage(false, emptyList())
        assertFalse(w.uebernehmen("Test"))
    }

    @Test
    fun `nicht lesbar ist Ausfall`() {
        lage = null
        assertTrue(w.laufen().ausfall != null)
        assertTrue(welt.ausfaelle().single().contains("nicht lesbar"))
    }

    @Test
    fun `Migration - Altformat ohne Salz meldet nach dem Umstieg nichts Neues`() {
        w.laufen() // ohne Salz: ungesalzener Prüfwert
        Pruefsalz.festlegen(ByteArray(Pruefsalz.SCHLUESSEL_BYTES) { 7 })
        assertEquals(0, w.laufen().ereignisse)
        val g = welt.linien.g.von(Waechter.BLUETOOTH_KOPPLUNG)!!
        assertEquals(setOf(Bluetoothkennung.schluessel(KOPFHOERER)), g.bekannt)
    }

    private companion object {
        const val KOPFHOERER = "00:1A:7D:DA:71:13"
        const val FREMD = "F0:99:B6:12:34:56"
    }
}
