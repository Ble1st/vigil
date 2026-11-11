package de.ble1st.vigil.daten.protokoll

import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.Kettenpruefung
import de.ble1st.vigil.kern.protokoll.Neubeginn

/**
 * Ergebnis von [DatenStart.pruefen].
 *
 * @property vorher Befund der Kette, wie sie beim Start vorlag (vor jeder Bereinigung).
 * @property nachher Befund nach Bereinigung des Endes und Nachziehen des Kopfes (bei `Abbruch`), sonst [vorher].
 * @property ende was am Dateiende bereinigt wurde (`null` = nichts angefasst).
 * @property uebergang Beschreibung eines abgeschlossenen unterbrochenen Übergangs (archivieren/loeschen,
 *   Bugfind M4) oder `null`.
 * @property ereignis `PROTOKOLL_BRUCH` bei einem Bruch – der Aufrufer reiht es in die Pipeline ein.
 * @property ausfall Ausfall-Meldung (WARNUNG), wenn die Kette nicht prüfbar ist (E-35) – an den Meldungsport.
 * @property vermerk Zustandszeile zum Abbruch, die schon ins Protokoll geschrieben wurde (oder `null`).
 */
data class Startbericht(
    val vorher: Kettenbefund,
    val nachher: Kettenbefund,
    val ende: Endebefund?,
    val kopfNachgezogen: Boolean,
    val ereignis: Ereignis?,
    val ausfall: Waechterbefund?,
    val vermerk: Waechterbefund?,
    val uebergang: String? = null,
)

/**
 * Startroutine des Protokolls (Plan §2.7, §4.4; E-35), einmal beim Prozessstart vor dem ersten Eintrag:
 *
 * 1. Unterbrochenen Übergang abschließen (archivieren/loeschen, Bugfind M4) – **bevor** die Kette geprüft wird,
 *    sonst entstünde aus dem halb vollzogenen Schritt ein dauerhafter falscher Bruch. **Feature-Test 4 (1.1.4):** fehlt
 *    nach „Protokoll löschen“ noch der Löschvermerk als erste Zeile (Prozessende dazwischen, Schlüssel rechnete
 *    nicht), wird er jetzt geschrieben – nur in eine leere Datei (sonst wäre er nicht mehr die erste Zeile).
 * 2. Kette prüfen, **bevor** etwas angefasst wird (sonst verschwände der Abbruch spurlos).
 * 3. Bei `Abbruch`: unvollständiges Ende bereinigen, Kopf nachziehen (Zeile ohne Kopf), neu prüfen und den
 *    Abbruch als Wächterzustand ins Protokoll schreiben („als ABBRUCH vermerkt“) – Warnung, keine Manipulation.
 * 4. Bei `Bruch`: nichts ändern (Beweis bleibt), Ereignis `PROTOKOLL_BRUCH` liefern.
 * 5. Bei `Unpruefbar` (Schlüssel rechnet nicht): Ausfall-Meldung WARNUNG, **kein** `PROTOKOLL_BRUCH` (E-35).
 */
class DatenStart(private val protokoll: DatenProtokoll, private val uhr: Uhr) {
    private val datei get() = protokoll.datei

    fun pruefen(): Startbericht {
        val uebergang = runCatching { datei.uebergangAbschliessen() }.getOrNull()
        runCatching { loeschvermerkNachholen() }
        val vorher = protokoll.pruefen()
        if (vorher !is Kettenbefund.Abbruch) return bericht(vorher, vorher, null, false).copy(uebergang = uebergang)
        val ende = runCatching { datei.endeBereinigen() }.getOrNull()
        val nachgezogen = runCatching { kopfNachziehen() }.getOrDefault(false)
        val nachher = protokoll.pruefen()
        val zustand = befund(
            Befundart.ZUSTAND,
            "Protokoll: Schreiben unterbrochen (Abbruch an Zeile ${vorher.position}: ${vorher.grund}); " +
                "Ende ${endetext(ende)}, Kopf ${if (nachgezogen) "nachgezogen" else "unverändert"}",
        )
        val vermerkt = protokoll.eintragen(Eintraege.waechter(zustand)).isSuccess
        return bericht(vorher, nachher, ende, nachgezogen)
            .copy(vermerk = zustand.takeIf { vermerkt }, uebergang = uebergang)
    }

    /**
     * Feature-Test 4 (1.1.4): offener Löschvermerk ⇒ erste Zeile der neuen Kette; danach Marker weg.
     * **SA-06 (1.1.16):** steht schon anderes in der neuen Kette (der Vermerk scheiterte, eine spätere Zeile gelang),
     * wird er trotzdem nachgetragen – bis 1.1.15 fiel er dann still weg, und die Löschung blieb ohne Spur. Steht er
     * schon in der Kette (Ende zwischen Zeile und Marker), ist er erledigt.
     */
    private fun loeschvermerkNachholen() {
        val vermerk = datei.offenerVermerk() ?: return
        val steht = !datei.leer() && datei.zeilen().asSequence().filter { it.isNotEmpty() }.mapNotNull(Kette::lesen)
            .any { Neubeginn.ist(it) && it.inhalt == vermerk }
        if (steht || protokoll.eintragen(Neubeginn.eintrag(vermerk, uhr.wandMs(), uhr.laufMs())).isSuccess) {
            datei.vermerkErledigt()
        }
    }

    private fun kopfNachziehen(): Boolean {
        val alt = datei.kopf() ?: Kettenkopf.LEER
        val neu = Kettenpruefung.kopfNachziehen(datei.zeilen().lastOrNull(), alt, protokoll.schluessel)
        if (neu == alt) return false
        datei.kopfSetzen(neu).getOrThrow()
        return true
    }

    private fun bericht(vorher: Kettenbefund, nachher: Kettenbefund, ende: Endebefund?, nachgezogen: Boolean) =
        Startbericht(
            vorher = vorher,
            nachher = nachher,
            ende = ende,
            kopfNachgezogen = nachgezogen,
            ereignis = (nachher as? Kettenbefund.Bruch)?.let { b ->
                Ereignis(
                    Ereignisart.PROTOKOLL_BRUCH,
                    uhr.wandMs(),
                    uhr.laufMs(),
                    QUELLE,
                    mapOf(BEFUND to "Zeile ${b.position}: ${b.grund}"),
                )
            },
            ausfall = (nachher as? Kettenbefund.Unpruefbar)?.let {
                befund(Befundart.AUSFALL, "Protokoll: ${it.grund}")
            },
            vermerk = null,
        )

    private fun befund(art: Befundart, text: String) = Waechterbefund(QUELLE, art, text, uhr.wandMs(), uhr.laufMs())

    private fun endetext(e: Endebefund?): String = when (e) {
        null -> "nicht bereinigt"
        Endebefund.Sauber -> "sauber"
        Endebefund.Ergaenzt -> "Zeilenende ergänzt"
        is Endebefund.Abgeschnitten -> "${e.bytes} Byte abgeschnitten"
    }

    companion object {
        /** Quelle der Meldungen (Anzeige). */
        const val QUELLE: String = "Protokollkette"
    }
}
