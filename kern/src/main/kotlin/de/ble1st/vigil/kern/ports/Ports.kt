package de.ble1st.vigil.kern.ports

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Wirkungsart

/**
 * Port: liefert die Fakten der Prüfstelle zum Ausführungszeitpunkt (`:geraet/FaktenSammler`, M2). Einzelne
 * unlesbare Fakten kommen als `null`; wirft der Aufruf, verweigert der Änderungspfad jede Verschärfung.
 */
fun interface FaktenQuelle {
    fun fakten(): Fakten
}

/**
 * Port: das Gerät (Implementierung `:geraet/DpmGeraet` über die [Massnahmen], M2). **Schreibend nur aus
 * `kern/aenderung`** (Konsist „setzen nur im Änderungspfad“, Plan §6.4 Regel 2); Lesen ist frei.
 */
interface Geraet {
    /** Katalog-IDs, für die auf diesem Gerät eine Maßnahme wirkt (Hardware, Plattform). */
    fun unterstuetzt(): Set<KatalogId>

    /** Rücklesen; `null` = nicht lesbar oder nicht unterstützt. */
    fun ist(id: KatalogId): Boolean?

    fun setzen(id: KatalogId, an: Boolean): Result<Unit>
}

/**
 * Port: der gespeicherte Soll (`:daten`, atomare Datei, M2). [schreiben] ist synchron abgeschlossen (atomar,
 * fsync), bevor der Pfad das Gerät anfasst. Wirft [lesen], kann der Pfad nicht planen und bricht ab.
 */
interface SollSpeicher {
    fun lesen(): Soll

    fun schreiben(soll: Soll): Result<Unit>
}

/** Port: das Protokoll (`:daten/ProtokollDatei`, Zeile + fsync; Kette ab M1 Dl. 3). */
fun interface Protokoll {
    fun schreiben(zeile: Protokollzeile): Result<Unit>
}

/**
 * Port: der eine serielle Ausführer (Plan §2.8, Warden `sentinel/RegelAusfuehrer.kt`): FIFO, ein Faden, nie der
 * Hauptfaden. Implementierung in `:laufzeit` (M4, `limitedParallelism(1)`); `:kern` bleibt synchron.
 */
fun interface Strang {
    fun einreihen(aufgabe: () -> Unit)
}

/**
 * Port: Uhren. [laufMs] = `elapsedRealtime` (monoton, nicht verstellbar, beginnt nach jedem Neustart bei
 * null), [wandMs] = Wanduhr (verstellbar, überlebt Neustarts).
 */
interface Uhr {
    fun wandMs(): Long

    fun laufMs(): Long
}

/**
 * Port: PIN-Pfeffer – HMAC mit einem nicht exportierbaren Keystore-Schlüssel (`:daten/Schluessel`, M2,
 * Plan §2.7). `null` = Schlüssel fehlt oder ist unbrauchbar (dann ist keine PIN prüfbar, kein Fehlversuch).
 */
fun interface Pfeffer {
    fun hmac(wert: ByteArray): ByteArray?
}

/** Port: kryptografischer Zufall (`SecureRandom` in `:daten`, M2) für Salz und Wiederherstellungscodes. */
fun interface Zufall {
    fun bytes(anzahl: Int): ByteArray
}

/**
 * Eine Maßnahme setzt und liest genau eine Katalog-ID (Implementierung in `:geraet`, M2).
 * [ist] `null` = nicht lesbar (z. B. DHCP-Hostname vor dem asynchronen Rücklesen).
 */
interface Massnahme {
    val id: KatalogId
    val wirkung: Wirkungsart

    fun ist(): Boolean?

    fun setzen(an: Boolean): Result<Unit>
}

/** Port: die Maßnahmen-Tabelle in `:geraet` – je Katalog-ID genau eine Maßnahme (Plan §6.4 Regel 4). */
interface Massnahmen {
    fun alle(): List<Massnahme>
}

/** Ergebnis der Vollständigkeitsprüfung „jede ID hat genau eine Maßnahme“. */
data class Massnahmenluecken(
    val ohneMassnahme: Set<KatalogId>,
    val ohneKatalog: Set<KatalogId>,
    val doppelt: Set<KatalogId>,
    val falscheWirkung: Set<KatalogId>,
) {
    val vollstaendig: Boolean
        get() = ohneMassnahme.isEmpty() && ohneKatalog.isEmpty() && doppelt.isEmpty() && falscheWirkung.isEmpty()

    companion object {
        /** Vergleicht eine Maßnahmen-Tabelle mit dem Katalog (Architekturtest in M2 gegen `DpmGeraet`). */
        fun pruefen(massnahmen: Massnahmen): Massnahmenluecken {
            val alle = massnahmen.alle()
            val ids = alle.map { it.id }
            return Massnahmenluecken(
                ohneMassnahme = (Katalog.ids - ids.toSet()).toSortedSet(),
                ohneKatalog = (ids.toSet() - Katalog.ids).toSortedSet(),
                doppelt = ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.toSortedSet(),
                falscheWirkung = alle.filter { m -> Katalog.finde(m.id)?.let { it.wirkung != m.wirkung } == true }
                    .mapTo(sortedSetOf()) { it.id },
            )
        }
    }
}
