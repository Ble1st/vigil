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
 * @property mobildatenSoll Vigil sperrt ihr Mobilfunkdaten (`Appstand.mobildatenGesperrt`).
 * @property mobildatenIst Android führt sie in `getMeteredDataDisabledPackages` (`null` = nicht lesbar).
 * @property browserSoll Vigil hat sie als Browser gehärtet (`Appstand.browserGehaertet`).
 * @property browserIst das gelesene Bündel hält das volle Profil (`null` = nicht lesbar oder kein Browser).
 * @property system vorinstallierte System-App (`FLAG_SYSTEM`/`FLAG_UPDATED_SYSTEM_APP`): Pausieren und
 *   Mobilfunkdaten ja (L3 schützt die kritischen Pakete), **Rechte verweigern nein** – siehe [Appregister].
 * @property zurueckgegeben vom Nutzer zurückgegebene Rechte (`Appstand.zurueckgegeben`): der Wächter #15 lässt sie in
 *   Ruhe; die Seite zeigt sie als „überschrieben“ (Standard).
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
    val mobildatenSoll: Boolean = false,
    val mobildatenIst: Boolean? = null,
    val browserSoll: Boolean = false,
    val browserIst: Boolean? = null,
    val system: Boolean = false,
    val zurueckgegeben: Set<String> = emptySet(),
)

/**
 * Eine Zeile des dynamischen App-Menüs: eine Regel (bei `RECHT` mit [parameter]) mit Zustand und Quelle.
 *
 * @property waehlbar Zustände, die der Nutzer jetzt setzen kann (ohne den aktuellen); leer = nur Anzeige.
 * @property zuruecksetzen Zielzustand von „Zurücksetzen“ bei einem **Überschrieben**-Eintrag; `null` = nicht möglich.
 * @property abweichend Soll und Ist am Gerät stimmen nicht überein (Konflikt-Chip).
 */
data class Appregelzeile(
    val regel: Appregel,
    val parameter: String?,
    val zustand: Appzustand,
    val quelle: Regelquelle,
    val waehlbar: Set<Appzustand>,
    val zuruecksetzen: Appzustand?,
    val abweichend: Boolean,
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
     * Sensorrechte (Plan §4.1): Vigil **erteilt** sie nie (`GRANTED` verbietet Android einem Device Owner ab targetSdk
     * 35 ohnehin). Zurückgeben (`DEFAULT`) ist dagegen erlaubt wie bei jedem anderen Recht: es hebt nur Vigils
     * Festlegung (`POLICY_FIXED`) auf – das Recht bleibt entzogen, bis der Nutzer es in Android selbst erteilt. Ohne
     * Rückgabe könnte er das nie: ein festgelegtes Recht ist in den Android-Einstellungen gesperrt.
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
            add(einschraenkung(paket, Appregel.MOBILDATEN, paket in stand.mobildatenGesperrt))
            if (Browserhaertung.unterstuetzt(paket)) {
                add(einschraenkung(paket, Appregel.BROWSER, paket in stand.browserGehaertet))
            }
        }
    }

    /** Eine Ja/Nein-Einschränkung (Mobilfunkdaten, Browser): im Soll ⇒ VERBOTEN/APP, sonst STANDARD/GLOBAL. */
    private fun einschraenkung(paket: String, regel: Appregel, imSoll: Boolean): Appeintrag = if (imSoll) {
        Appeintrag(paket, regel, null, Appzustand.VERBOTEN, Regelquelle.APP)
    } else {
        Appeintrag(paket, regel, null, Appzustand.STANDARD, Regelquelle.GLOBAL)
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
            mobildatenGesperrt = stand.mobildatenGesperrt - pakete,
            browserGehaertet = stand.browserGehaertet - pakete,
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
        e.zustand == Appzustand.VERBOTEN -> einschraenkungAnwenden(s, e)
        else -> s
    }

    /** Mobilfunkdaten/Browser: VERBOTEN ⇒ Paket in die passende Soll-Menge. */
    private fun einschraenkungAnwenden(s: Appstand, e: Appeintrag): Appstand = when (e.regel) {
        Appregel.MOBILDATEN -> s.copy(mobildatenGesperrt = s.mobildatenGesperrt + e.paket)
        Appregel.BROWSER -> s.copy(browserGehaertet = s.browserGehaertet + e.paket)
        else -> s
    }

    /**
     * Die Zeilen der Detailseite: Ausführen, je Recht, Vertrauen, Mobilfunkdaten und – nur bei unterstützten
     * Chromium-Browsern – Browser härten; aus dem Register, nicht aus festen Knöpfen.
     */
    fun zeilen(s: Appsicht): List<Appregelzeile> =
        listOf(ausfuehren(s)) + rechte(s) + vertrauen(s) + mobildaten(s) + listOfNotNull(browser(s))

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
        // Zurückgegeben (und nicht wieder entzogen): ein App-Eintrag über der globalen Regel des Wächters #15.
        val zurueck = !entzogen && r in s.zurueckgegeben
        val waehlbar = when {
            // Zurückgeben ist eine Lockerung: auch für vertraute und geschützte Apps, auch für Sensorrechte.
            entzogen -> setOf(Appzustand.STANDARD)
            // E-73: einer vertrauten App entzieht Vigil nichts; L3: geschützte Pakete nie. System-Apps: kein
            // Verweigern – Android lehnt system-feste und rollengebundene Rechte ab (`setPermissionGrantState` ⇒
            // false, Teilerfolg), ein verweigertes Recht einer Systemkomponente (Kamera, Kontakte-Provider) bricht
            // Gerätefunktionen still, und der Abgleich würde das Verweigern bei jedem Lauf erneut versuchen.
            s.geschuetzt || s.vertraut || s.system -> emptySet()
            else -> setOf(Appzustand.VERBOTEN)
        }
        Appregelzeile(
            regel = Appregel.RECHT,
            parameter = r,
            zustand = if (entzogen) Appzustand.VERBOTEN else Appzustand.STANDARD,
            quelle = if (entzogen || zurueck) Regelquelle.APP else Regelquelle.GLOBAL,
            waehlbar = waehlbar,
            zuruecksetzen = Appzustand.STANDARD.takeIf { entzogen },
            // Soll verweigert, Android meldet es als gewährt: der Abgleich verschärft nach.
            abweichend = entzogen && r in s.gewaehrt,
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
     * Mobilfunkdaten: Soll gesperrt ⇒ VERBOTEN (aufheben mit PIN); ein Eintrag nur am Gerät (halber Vorgang, fremd)
     * zeigt VERBOTEN geerbt ohne Aktion – der Abgleich zieht ihn mit Merker nach, Vigil hebt nur eigene Sperren auf.
     */
    private fun mobildaten(s: Appsicht): Appregelzeile =
        jaNein(Appregel.MOBILDATEN, s.mobildatenSoll, s.mobildatenIst, s.geschuetzt)

    /** Browser härten, nur für `Browserhaertung.PAKETE`; Ist = volles Profil gelesen. */
    private fun browser(s: Appsicht): Appregelzeile? = if (Browserhaertung.unterstuetzt(s.paket)) {
        jaNein(Appregel.BROWSER, s.browserSoll, s.browserIst, s.geschuetzt)
    } else {
        null
    }

    private fun jaNein(regel: Appregel, soll: Boolean, ist: Boolean?, geschuetzt: Boolean): Appregelzeile {
        val verboten = soll || ist == true
        return Appregelzeile(
            regel = regel,
            parameter = null,
            zustand = if (verboten) Appzustand.VERBOTEN else Appzustand.STANDARD,
            quelle = if (soll) Regelquelle.APP else Regelquelle.GLOBAL,
            waehlbar = when {
                soll -> setOf(Appzustand.STANDARD)
                verboten || geschuetzt -> emptySet()
                else -> setOf(Appzustand.VERBOTEN)
            },
            zuruecksetzen = Appzustand.STANDARD.takeIf { soll },
            // Soll gesperrt/gehärtet, Android meldet es nicht (mehr): der Abgleich setzt nach.
            abweichend = soll && ist == false,
        )
    }

    /**
     * Der Auftrag für „[regel] von [paket] auf [ziel]“ (Herkunft Oberfläche); `null` = nicht setzbar (Zielzustand
     * nicht wählbar, `RECHT` ohne Parameter, `BROWSER` bei einem nicht unterstützten Paket).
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
        regel == Appregel.MOBILDATEN -> Auftrag.Mobildaten(paket, ziel == Appzustand.VERBOTEN, herkunft)
        regel == Appregel.BROWSER ->
            Auftrag.Browser(paket, ziel == Appzustand.VERBOTEN, herkunft).takeIf { Browserhaertung.unterstuetzt(paket) }
        parameter == null -> null
        else -> Auftrag.Rechte(paket, setOf(parameter), entziehen = ziel == Appzustand.VERBOTEN, herkunft = herkunft)
    }
}
