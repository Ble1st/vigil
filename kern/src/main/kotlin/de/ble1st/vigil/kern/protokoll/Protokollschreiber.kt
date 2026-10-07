package de.ble1st.vigil.kern.protokoll

import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.ports.Protokoll

/** Port: typisierte Protokolleinträge (Ereignisse, Reaktionen, Wächter-Befunde, Berichte). */
fun interface Protokollbuch {
    fun eintragen(eintrag: Eintrag): Result<Unit>
}

/**
 * Schreibt verkettete Zeilen in die [ProtokollDatei] (Plan §2.7): Kopf lesen und – nach einem Abbruch zwischen
 * Zeile und Kopf – nachziehen, Zeile bilden (Laufnummer, Vorgänger-Hash, MAC), **Zeile mit fsync, dann Kopf mit
 * fsync**. Scheitert ein Schritt, ist das Ergebnis ein Fehler; der Änderungspfad verweigert dann jede Änderung
 * (E-29). Ohne Schlüssel wird nichts geschrieben (keine unsignierten Zeilen).
 *
 * Implementiert beide Ports: [Protokoll] (Änderungspfad) und [Protokollbuch].
 */
class Protokollschreiber(private val datei: ProtokollDatei, private val schluessel: ProtokollSchluessel) :
    Protokoll,
    Protokollbuch {
    @Synchronized
    override fun eintragen(eintrag: Eintrag): Result<Unit> = runCatching {
        val letzte = datei.zeilen().lastOrNull { it.isNotEmpty() }
        val kopf = Kettenpruefung.kopfNachziehen(letzte, aktuellerKopf(), schluessel)
        val z = checkNotNull(Kette.anhaengen(kopf, eintrag, schluessel)) { "Protokollschlüssel unbrauchbar" }
        datei.anhaengen(Kette.text(z)).getOrThrow()
        datei.kopfSetzen(Kette.kopf(z)).getOrThrow()
    }

    override fun schreiben(zeile: Protokollzeile): Result<Unit> = eintragen(Eintraege.vorgang(zeile))

    /**
     * Kürzt auf höchstens [behalten] alte Zeilen plus Vermerk (E-29: in M2 vor jeder Verweigerung wegen vollem
     * Speicher versucht). `true` = gekürzt, `false` = nichts zu tun; Fehler als `Result.failure`.
     */
    @Synchronized
    fun kuerzen(behalten: Int, wandMs: Long, laufMs: Long): Result<Boolean> = runCatching {
        val zeilen = datei.zeilen().filter { it.isNotEmpty() }.mapNotNull(Kette::lesen)
        val plan = Kuerzung.planen(zeilen, behalten) ?: return@runCatching false
        eintragen(Kuerzung.eintrag(plan.vermerk, wandMs, laufMs)).getOrThrow()
        datei.ersetzen(datei.zeilen().filter { it.isNotEmpty() }.drop(plan.entfernen)).getOrThrow()
        true
    }

    private fun aktuellerKopf(): Kettenkopf = datei.kopf() ?: Kettenkopf.LEER
}
