package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.ports.Appstand

/**
 * Die Sicht auf **eine** App für das Register (alles bereits gelesen, keine Ports).
 *
 * @property pausiertSoll Vigil hat sie pausiert (`Appstand.pausiert`).
 * @property pausiertIst Android meldet sie als pausiert (`null` = nicht lesbar).
 * @property geschuetzt die Prüfstelle (L3) verweigert jede Verschärfung (Notfall, Telefon, Startbildschirm …): die
 *   Seite bietet dann keine Verschärfung an, statt eine Ablehnung zu erzeugen.
 */
data class Appsicht(
    val paket: String,
    val pausiertSoll: Boolean,
    val pausiertIst: Boolean?,
    val freigegeben: Boolean,
    val vertraut: Boolean,
    val angefordert: Set<String>,
    val gewaehrt: Set<String>,
    val entzogen: Set<String>,
    val geschuetzt: Boolean = false,
)

/**
 * Eine Zeile des dynamischen App-Menüs: eine Regel (bei `RECHT` mit [parameter]) mit Zustand und Quelle.
 *
 * @property waehlbar Zustände, die der Nutzer jetzt setzen kann (ohne den aktuellen); leer = nur Anzeige.
 * @property zuruecksetzen Zielzustand von „Zurücksetzen“ bei einem **Überschrieben**-Eintrag; `null` = nicht möglich.
 * @property abweichend Soll und Ist am Gerät stimmen nicht überein (Konflikt-Chip).
 * @property nurSelbst entzogenes Sensorrecht: Vigil gibt es nie zurück (der Nutzer erteilt es in Android selbst).
 */
data class Appregelzeile(
    val regel: Appregel,
    val parameter: String?,
    val zustand: Appzustand,
    val quelle: Regelquelle,
    val waehlbar: Set<Appzustand>,
    val zuruecksetzen: Appzustand?,
    val abweichend: Boolean,
    val nurSelbst: Boolean = false,
) {
    /** „Überschrieben“: ein App-Eintrag liegt über der globalen Regel; sonst „geerbt“. */
    val ueberschrieben: Boolean get() = quelle == Regelquelle.APP
}

/**
 * **Register der App-Regeln** (Pro-App-Menü Paket 1; rein): bildet den bestehenden [Appstand] **verlustfrei** auf
 * Regeleinträge ab (keine Migration, kein neues Feld außer dem Merker), erzeugt die Zeilen der Detailseite und die
 * Aufträge dazu. Alle Aufträge laufen unverändert durch den einen Pfad (`Paketpfad`): **Pausieren** ist eine
 * Verschärfung (ohne PIN), **Freigeben**, **Recht zurückgeben**, **Vertrauen geben** sind Lockerungen (frischer
 * Nachweis, nur Oberfläche). Die Reaktionstabelle wählt keine neuen Regeln.
 */
object Appregister {
    /**
     * Sensorrechte (Plan §4.1): nur verweigern, nie erteilen oder zurückgeben – die Seite zeigt dafür „nur selbst“.
     */
    val SENSORRECHTE: Set<String> = setOf(
        "android.permission.CAMERA",
        "android.permission.RECORD_AUDIO",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_BACKGROUND_LOCATION",
        "android.permission.BODY_SENSORS",
        "android.permission.BODY_SENSORS_BACKGROUND",
    )

    /**
     * Die wirksamen Einträge von [paket] aus [stand]: Ausführen (`pausiert` ⇒ VERBOTEN, `freigegeben` ⇒ ERLAUBT),
     * je Recht aus [angefordert] ∪ `entzogen` (`entzogen` ⇒ VERBOTEN), Vertrauen. Kein Eintrag im Stand ⇒
     * STANDARD/GLOBAL („geerbt“).
     */
    fun eintraege(stand: Appstand, paket: String, angefordert: Set<String> = emptySet()): List<Appeintrag> {
        val entzogen = stand.entzogen[paket].orEmpty()
        val ausfuehren = when {
            paket in stand.pausiert -> Appzustand.VERBOTEN to Regelquelle.APP
            paket in stand.freigegeben -> Appzustand.ERLAUBT to Regelquelle.APP
            else -> Appzustand.STANDARD to Regelquelle.GLOBAL
        }
        val vertrauen = if (paket in stand.vertraut) {
            Appzustand.ERLAUBT to Regelquelle.APP
        } else {
            Appzustand.STANDARD to Regelquelle.GLOBAL
        }
        return buildList {
            add(Appeintrag(paket, Appregel.AUSFUEHREN, null, ausfuehren.first, ausfuehren.second))
            (angefordert + entzogen).sorted().forEach { r ->
                val verweigert = r in entzogen
                add(
                    Appeintrag(
                        paket, Appregel.RECHT, r,
                        if (verweigert) Appzustand.VERBOTEN else Appzustand.STANDARD,
                        if (verweigert) Regelquelle.APP else Regelquelle.GLOBAL,
                    ),
                )
            }
            add(Appeintrag(paket, Appregel.VERTRAUEN, null, vertrauen.first, vertrauen.second))
        }
    }

    /**
     * Die Gegenrichtung: legt [eintraege] auf [stand] (je betroffenes Paket ersetzt, `signaturen` und `offen`
     * bleiben). `eintraege(anwenden(s, eintraege(s, p)), p) == eintraege(s, p)` – die Abbildung ist verlustfrei.
     */
    fun anwenden(stand: Appstand, eintraege: Collection<Appeintrag>): Appstand {
        val pakete = eintraege.mapTo(sortedSetOf()) { it.paket }
        var neu = stand.copy(
            pausiert = stand.pausiert - pakete,
            freigegeben = stand.freigegeben - pakete,
            vertraut = stand.vertraut - pakete,
            entzogen = stand.entzogen - pakete,
        )
        eintraege.filter { it.quelle == Regelquelle.APP }.forEach { e -> neu = einzeln(neu, e) }
        return neu
    }

    private fun einzeln(s: Appstand, e: Appeintrag): Appstand = when {
        e.regel == Appregel.AUSFUEHREN && e.zustand == Appzustand.VERBOTEN -> s.copy(pausiert = s.pausiert + e.paket)
        e.regel == Appregel.AUSFUEHREN && e.zustand == Appzustand.ERLAUBT ->
            s.copy(freigegeben = s.freigegeben + e.paket)
        e.regel == Appregel.VERTRAUEN && e.zustand == Appzustand.ERLAUBT -> s.copy(vertraut = s.vertraut + e.paket)
        e.regel == Appregel.RECHT && e.zustand == Appzustand.VERBOTEN && e.parameter != null ->
            s.copy(entzogen = s.entzogen + (e.paket to s.entzogen[e.paket].orEmpty() + e.parameter))
        else -> s
    }

    /** Die Zeilen der Detailseite: Ausführen, je Recht, Vertrauen – aus dem Register, nicht aus festen Knöpfen. */
    fun zeilen(s: Appsicht): List<Appregelzeile> = listOf(ausfuehren(s)) + rechte(s) + vertrauen(s)

    /** Zeilen mit Soll/Ist-Widerspruch (Konflikt-Chip). */
    fun abweichungen(s: Appsicht): List<Appregelzeile> = zeilen(s).filter { it.abweichend }

    private fun ausfuehren(s: Appsicht): Appregelzeile {
        val pausiert = s.pausiertSoll || s.pausiertIst == true
        val zustand = when {
            pausiert -> Appzustand.VERBOTEN
            s.freigegeben -> Appzustand.ERLAUBT
            else -> Appzustand.STANDARD
        }
        // Nur was Vigil hält (pausiert oder freigegeben im Soll) ist „überschrieben“; ein fremd gesetztes Pausieren
        // zeigt die Seite als VERBOTEN, aber geerbt – und ohne Freigabe (Vigil gibt nur eigene Pausen frei).
        val app = s.pausiertSoll || (s.freigegeben && s.pausiertIst != true)
        return Appregelzeile(
            regel = Appregel.AUSFUEHREN,
            parameter = null,
            zustand = zustand,
            quelle = if (app) Regelquelle.APP else Regelquelle.GLOBAL,
            waehlbar = ausfuehrenWaehlbar(s, pausiert),
            zuruecksetzen = Appzustand.ERLAUBT.takeIf { s.pausiertSoll && !s.geschuetzt },
            abweichend = (s.pausiertSoll && s.pausiertIst == false) || (s.freigegeben && s.pausiertIst == true),
        )
    }

    /** Wählbare Ziele der Zeile „Ausführen“: geschützt nie, eigene Pause nur freigeben, fremde Pause nichts. */
    private fun ausfuehrenWaehlbar(s: Appsicht, pausiert: Boolean): Set<Appzustand> = when {
        s.geschuetzt -> emptySet()
        s.pausiertSoll -> setOf(Appzustand.ERLAUBT)
        pausiert -> emptySet()
        else -> setOf(Appzustand.VERBOTEN)
    }

    private fun rechte(s: Appsicht): List<Appregelzeile> = (s.angefordert + s.entzogen).sorted().map { r ->
        val entzogen = r in s.entzogen
        val sensor = r in SENSORRECHTE
        val waehlbar = when {
            // Zurückgeben ist eine Lockerung: auch für vertraute und geschützte Apps, nie für Sensorrechte.
            entzogen -> if (sensor) emptySet() else setOf(Appzustand.STANDARD)
            // E-73: einer vertrauten App entzieht Vigil nichts; L3: geschützte Pakete nie.
            s.geschuetzt || s.vertraut -> emptySet()
            else -> setOf(Appzustand.VERBOTEN)
        }
        Appregelzeile(
            regel = Appregel.RECHT,
            parameter = r,
            zustand = if (entzogen) Appzustand.VERBOTEN else Appzustand.STANDARD,
            quelle = if (entzogen) Regelquelle.APP else Regelquelle.GLOBAL,
            waehlbar = waehlbar,
            zuruecksetzen = Appzustand.STANDARD.takeIf { entzogen && !sensor },
            // Soll verweigert, Android meldet es als gewährt: der Abgleich verschärft nach.
            abweichend = entzogen && r in s.gewaehrt,
            nurSelbst = entzogen && sensor,
        )
    }

    private fun vertrauen(s: Appsicht): Appregelzeile = Appregelzeile(
        regel = Appregel.VERTRAUEN,
        parameter = null,
        zustand = if (s.vertraut) Appzustand.ERLAUBT else Appzustand.STANDARD,
        quelle = if (s.vertraut) Regelquelle.APP else Regelquelle.GLOBAL,
        waehlbar = setOf(if (s.vertraut) Appzustand.STANDARD else Appzustand.ERLAUBT),
        zuruecksetzen = Appzustand.STANDARD.takeIf { s.vertraut },
        abweichend = false,
    )

    /**
     * Der Auftrag für „[regel] von [paket] auf [ziel]“ (Herkunft Oberfläche); `null` = nicht setzbar (Zielzustand
     * nicht wählbar, `RECHT` ohne Parameter, ein Sensorrecht zurückgeben).
     */
    fun auftrag(
        paket: String,
        regel: Appregel,
        parameter: String?,
        ziel: Appzustand,
        herkunft: Herkunft = Herkunft.OBERFLAECHE,
    ): Auftrag.Appauftrag? = when {
        ziel !in regel.waehlbar -> null
        regel == Appregel.AUSFUEHREN -> Auftrag.Pakete(setOf(paket), ziel == Appzustand.VERBOTEN, herkunft)
        regel == Appregel.VERTRAUEN -> Auftrag.Vertrauen(paket, ziel == Appzustand.ERLAUBT, herkunft)
        parameter == null -> null
        ziel == Appzustand.STANDARD && parameter in SENSORRECHTE -> null
        else -> Auftrag.Rechte(paket, setOf(parameter), entziehen = ziel == Appzustand.VERBOTEN, herkunft = herkunft)
    }
}
