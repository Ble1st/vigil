package de.ble1st.vigil.kern.protokoll

import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.ports.Protokoll

/** Port: typisierte Protokolleinträge (Ereignisse, Reaktionen, Wächter-Befunde, Berichte). */
fun interface Protokollbuch {
    fun eintragen(eintrag: Eintrag): Result<Unit>
}

/** Nicht-leere Datei ohne lesbaren Kopf (Bugfind N18): Der Schreiber hängt nie `n=1` an eine volle Datei an. */
class ProtokollKopfFehlt(text: String) : IllegalStateException(text)

/**
 * Schreibt verkettete Zeilen in die [ProtokollDatei] (Plan §2.7): Kopf lesen und – nach einem Abbruch zwischen
 * Zeile und Kopf – nachziehen, Zeile bilden (Laufnummer, Vorgänger-Hash, Signatur), **Zeile mit fsync, dann
 * Kopf mit fsync**. Scheitert ein Schritt, ist das Ergebnis ein Fehler; der Änderungspfad verweigert dann jede
 * Änderung (E-29). Ohne Schlüssel wird nichts geschrieben (keine unsignierten Zeilen).
 *
 * Implementiert beide Ports: [Protokoll] (Änderungspfad) und [Protokollbuch].
 */
class Protokollschreiber(private val datei: ProtokollDatei, private val schluessel: ProtokollSchluessel) :
    Protokoll,
    Protokollbuch {
    @Synchronized
    override fun eintragen(eintrag: Eintrag): Result<Unit> = runCatching {
        val letzte = datei.letzte()
        val kopfGelesen = datei.kopf()
        // Bugfind N18: nicht-leere Datei ohne lesbaren Kopf ⇒ verweigern. Der Schreiber selbst erzeugt den
        // Zustand nie (Kopf nach jeder Zeile); ein fehlender Kopf bei Inhalt ist ein Bruch, kein Neuanfang.
        if (letzte != null && kopfGelesen == null) {
            throw ProtokollKopfFehlt("Protokoll nicht leer, aber der Kopf fehlt oder ist unlesbar")
        }
        val kopf = Kettenpruefung.kopfNachziehen(letzte, kopfGelesen ?: Kettenkopf.LEER, schluessel)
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
        // Bugfind M5: erst die Kette prüfen – eine Kürzung darf keinen Manipulationsbeweis entfernen,
        // bevor der Kettenwächter ihn gemeldet hat.
        when (val b = Kettenpruefung.pruefen(datei.zeilen(), datei.kopf(), schluessel)) {
            is Kettenbefund.Bruch ->
                error("Kürzung verweigert: Kettenbruch an Zeile ${b.position} (${b.grund})")
            is Kettenbefund.Unpruefbar -> error("Kürzung verweigert: ${b.grund}")
            else -> Unit
        }
        // SA-06: ein Neubeginn (Vermerk „Protokoll löschen“) unter den entfernten Zeilen wird zuerst weitergetragen –
        // die Zeile liegt hinter den behaltenen, plan.entfernen bleibt gültig; ein Abbruch danach lässt nur eine Kopie.
        Kuerzung.neubeginnWeitertragen(zeilen, plan.entfernen)?.let { text ->
            eintragen(Neubeginn.eintrag(text, wandMs, laufMs)).getOrThrow()
        }
        eintragen(Kuerzung.eintrag(plan.vermerk, wandMs, laufMs)).getOrThrow()
        datei.ersetzen(datei.zeilen().filter { it.isNotEmpty() }.drop(plan.entfernen)).getOrThrow()
        true
    }
}
