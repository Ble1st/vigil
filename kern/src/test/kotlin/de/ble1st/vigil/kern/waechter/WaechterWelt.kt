package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.testing.FakeUhr

/** Fakes für Wächterläufe: Grundlinien und Gesundheit im Speicher, Ereignisse und Befunde als Listen. */
class WaechterWelt {
    class Linien(var g: Grundlinien = Grundlinien(), var wirft: Boolean = false) : Grundlinienablage {
        override fun lesen(): Grundlinien {
            check(!wirft) { "unlesbar" }
            return g
        }

        override fun schreiben(g: Grundlinien): Result<Unit> {
            this.g = g
            return Result.success(Unit)
        }
    }

    class GesundheitsSpeicher(var stand: Gesundheitsstand = Gesundheitsstand()) : Gesundheitsablage {
        override fun lesen(): Gesundheitsstand = stand

        override fun schreiben(stand: Gesundheitsstand): Result<Unit> {
            this.stand = stand
            return Result.success(Unit)
        }
    }

    val uhr = FakeUhr()
    val linien = Linien()
    val ereignisse = mutableListOf<Ereignis>()
    val befunde = mutableListOf<Waechterbefund>()
    val gesundheit = Gesundheit(GesundheitsSpeicher(), uhr) { befunde += it }
    val umgebung = Waechterumgebung(linien, gesundheit, { ereignisse += it }, { befunde += it }, uhr)

    fun zustaende(): List<String> = befunde.filter { it.art == Befundart.ZUSTAND }.map { it.text }

    fun ausfaelle(): List<String> = befunde.filter { it.art == Befundart.AUSFALL }.map { it.text }
}
