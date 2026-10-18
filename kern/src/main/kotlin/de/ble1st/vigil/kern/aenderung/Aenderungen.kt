package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.frist.Fristpfad
import de.ble1st.vigil.kern.frist.Fristumgebung
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Pruefregel
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.plan.Aenderungsplan
import de.ble1st.vigil.kern.plan.Planschritt
import de.ble1st.vigil.kern.plan.Planung
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Geraet
import de.ble1st.vigil.kern.ports.Protokoll
import de.ble1st.vigil.kern.ports.SollSpeicher
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle
import de.ble1st.vigil.kern.pruefstelle.Relevanz
import de.ble1st.vigil.kern.reaktion.ReaktionsSpeicher
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.kern.sicherheit.FrischePin

/**
 * **Der eine Änderungspfad** (Plan §2.6, Konzept §4.4, Warden `data/Aenderungen.kt`): Jede Änderung von
 * Richtlinien und Soll läuft hier durch; `Geraet.setzen` ruft außerhalb dieses Pakets niemand auf (Konsist).
 *
 * Ablauf von [ausfuehren] – jede Stufe kann ablehnen, dann ist **nichts** geändert:
 * 1. **Lage lesen:** Soll, unterstützte IDs, Rücklesen je ID; Fakten tolerant (unlesbar ⇒ `null`).
 * 2. **Plan** (`plan/Planung`): Schritte je ID mit Richtung und „nicht unterstützt“, feste Reihenfolge.
 * 3. **Herkunft:** `ABGLEICH` nur als Soll-Abgleich, `UEBERNAHME` nur als Übernahme bei leerem Soll (E-27);
 *    nur `OBERFLAECHE` darf lockern, `KACHEL` wird mit `KACHEL_NUR_IN_APP` verweigert (E-23),
 *    `REAKTION`/`ABGLEICH`/`UEBERNAHME` schalten nie ab. Nach einer Übernahme keine Verschärfung über den Soll
 *    hinaus, bis die Einführung (PIN, Codes, Export) abgeschlossen ist (E-27).
 * 4. **Relevanz → Prüfstelle → Urteil:** nur wenn am Gerät etwas neu eingeschaltet wird und es eine
 *    Zielmenge ist oder eine aussperr-relevante ID betrifft; zum Ausführungszeitpunkt mit frischen Fakten.
 *    Unlesbare Fakten verweigern jede solche Verschärfung; Lockerungen brauchen keine Fakten.
 * 5. **Bestätigung:** ohne Dialog (Kachel, Reaktion, Abgleich, Übernahme) gilt BESTÄTIGEN als VERWEIGERN.
 * 6. **Frischer Nachweis** (erst nach der Prüfstelle **geprüft**, ohne ihn zu verbrauchen – [FrischePin.pruefen]):
 *    Herkünfte mit Nachweispflicht brauchen ihn für jede Lockerung und jede L1-relevante Verschärfung; bei
 *    aktivem fremdem Dienst nur als Einmal-Token für genau diesen Auftrag (E-31).
 * 7. **Kopfzeile** ins Protokoll – vor jeder Wirkung; scheitert sie, bricht der Vorgang ohne Wirkung ab **und der
 *    Nachweis bleibt unverbraucht**. Erst **nach** der Kopfzeile wird er eingelöst ([FrischePin.einloesen]); ist er
 *    dann nicht mehr gültig (Frist zwischen Prüfen und Einlösen abgelaufen), gibt es `BrauchtFrischePin` ohne
 *    Wirkung. Eine Lockerung geschieht also nie ohne eingelösten Nachweis; eine Ablehnung (Prüfstelle, Regel,
 *    Protokollausfall) verbraucht ihn nie.
 * 8. **Soll vormerken** (alle wirkenden IDs „offen“), dann **setzen + rücklesen** Schritt für Schritt; der erste
 *    Fehler beim Setzen bricht ab (Teilabbruch, Rest „nicht ausgeführt“).
 * 9. **Soll abschließen:** offen bleibt jede ID ohne bestätigtes Rücklesen (nie als bestätigt gespeichert).
 * 10. **Eine Schrittzeile je Planschritt** mit Ergebnis und Soll-Stand.
 *
 * **Befristete Lockerung (F1)** ([fristen]): Der Merker wird vor der Lockerung gespeichert, die Lockerung selbst
 * läuft unverändert durch diesen Pfad (Nachweis, Prüfstelle, Kopfzeile); die Rücknahme nach Ablauf ist eine
 * Verschärfung mit Herkunft REAKTION (kein Nachweis, Prüfstelle wie jede Verschärfung). Abbruch und Verlängerung
 * brauchen einen frischen Nachweis.
 *
 * **Selbsttest fail-closed** (Plan §5.4 #64): Ist der Prüfstellen-Selbsttest nicht bestanden (oder nicht gelaufen),
 * verweigert der Pfad jede Verschärfung, die am Gerät wirkt; Lockerungen und reine Soll-Schritte bleiben möglich.
 *
 * Die **Reaktionstabelle** (E-13, [Auftrag.Reaktionswahl]) ändert sich ebenfalls nur hier: Herkunft OBERFLAECHE,
 * Aktionen in der erlaubten Menge, frischer Nachweis (auch zum Verschärfen; geprüft, nach der Kopfzeile
 * eingelöst), Kopfzeile vor dem Speichern.
 *
 * Wirft nie; jeder Port-Fehler wird zum [Ergebnis], ein Programmfehler (unerwartete Ausnahme) zu
 * [Ergebnis.Abgebrochen] mit Protokollversuch – vor der Wirkung ohne jede Änderung (fail-closed). Ein gescheiterter
 * Protokollversuch steht in [Ergebnis.protokollAusfall]; er ändert nie die Entscheidung. Läuft synchron auf dem
 * einen Strang (`:laufzeit`).
 */
class Aenderungen(
    private val geraet: Geraet,
    private val soll: SollSpeicher,
    protokoll: Protokoll,
    uhr: Uhr,
    private val frischePin: FrischePin,
    private val umgebung: Pfadumgebung,
    pakete: Paketumgebung = Paketumgebung.KEINE,
    laufzeit: Laufzeitumgebung = Laufzeitumgebung.KEINE,
    kiosk: Kioskumgebung = Kioskumgebung.KEINE,
    /**
     * Nach jedem **ausgeführten** Richtlinien-Auftrag (jede Herkunft): z. B. die Termin-Selbstheilung der Automaten
     * einreihen – „Täglicher Neustart aus“ sagt den Termin sofort ab (M5-Gesamttest Befund 5/9), auch wenn der Auftrag
     * nicht aus der Oberfläche kam. Darf den Pfad nicht wieder betreten (nur einreihen).
     */
    private val nachRichtlinie: (Auftrag) -> Unit = {},
    /**
     * F1 (befristete Lockerung): Merkerablage, Neustartzähler und Meldung an die Gesundheit. Ohne sie
     * ([Fristumgebung.KEINE]) bricht jede befristete Lockerung ab, ohne etwas zu lockern.
     */
    frist: Fristumgebung = Fristumgebung.KEINE,
) {
    private val reaktionsSpeicher: ReaktionsSpeicher get() = umgebung.reaktionen

    /** Eine Kennungsquelle für alle Teilpfade: Vorgänge sind eindeutig, auch bei gleicher Laufuhr-Millisekunde. */
    private val kennung = Vorgangskennung(uhr)
    private val log = Pfadprotokoll(protokoll, uhr)
    private val paketpfad = Paketpfad(protokoll, uhr, frischePin, umgebung.selbsttest, pakete, kennung)
    private val laufzeitpfad = Laufzeitpfad(geraet, soll, protokoll, uhr, umgebung.selbsttest, laufzeit, kennung)

    /** Core-M6 (1.0.2): hängende Reste eigener Laufzeit-Restriktionen bereinigen (Dienststart, Boot-Abgleich). */
    fun restriktionsResteBereinigen(): String = laufzeitpfad.resteBereinigen()

    /** M6: der Vigil-Kiosk (#46–#48) – Restriktionen über den [laufzeitpfad] (Besitzer `kiosk`). */
    val kiosk: Kioskpfad = Kioskpfad(protokoll, uhr, frischePin, umgebung.selbsttest, kiosk, kennung) { a, f ->
        laufzeitpfad.ausfuehren(a, f)
    }

    /**
     * F1: befristete Lockerung mit Auto-Rücknahme. Jede Lockerung und jede Rücknahme läuft durch [ausfuehren]
     * (Rücknahme = Verschärfung mit Herkunft REAKTION, durch die Prüfstelle); die Merker verwaltet [Fristpfad].
     */
    val fristen: Fristpfad = Fristpfad(geraet, soll, log, uhr, frischePin, frist, kennung) { a, f, q ->
        ausfuehren(a, f, q)
    }

    /** Lage zum Ausführungszeitpunkt; [fakten] `null` = nicht lesbar. */
    private class Lage(
        val soll: Soll,
        val unterstuetzt: Set<KatalogId>,
        val fakten: Fakten?,
        val ist: (KatalogId) -> Boolean?,
    )

    /** Ablehnung vor jeder Wirkung, mit der Entscheidung für die Kopfzeile. */
    private class Ablehnung(val ergebnis: Ergebnis, val entscheidung: Vorgangsentscheidung, val codes: List<Pruefcode>)

    // Gewolltes fail-closed-Fangnetz: jeder Programmfehler wird zum Abbruch-Ergebnis samt Protokollversuch.
    @Suppress("TooGenericExceptionCaught")
    fun ausfuehren(auftrag: Auftrag, freigabe: Freigabe, fakten: FaktenQuelle): Ergebnis = try {
        verteilen(auftrag, freigabe, fakten)
    } catch (e: Exception) {
        programmfehler(auftrag, e)
    }

    /**
     * Netz unter allem: ein Programmfehler (Planung, Prüfstelle, Katalog, Uhr …) wird zum fail-closed
     * [Ergebnis.Abgebrochen] samt Protokollversuch statt zur Ausnahme. Vor der Kopfzeile ist nichts geändert
     * (siehe [richtlinien]); danach ist der Zustand unbestimmt, der Soll-Abgleich zeigt ihn.
     */
    private fun programmfehler(auftrag: Auftrag, e: Exception): Ergebnis {
        val grund = "Programmfehler (${e.javaClass.simpleName}) – Ergebnis unbestimmt, Soll-Abgleich prüfen"
        val geschrieben = runCatching {
            log.kopf(kennung.naechste(), auftrag.herkunft, Vorgangsentscheidung.ABGEBROCHEN.name, grund).isSuccess
        }.getOrDefault(false)
        return Ergebnis.Abgebrochen(grund, protokollAusfall = !geschrieben)
    }

    private fun verteilen(auftrag: Auftrag, freigabe: Freigabe, fakten: FaktenQuelle): Ergebnis = when (auftrag) {
        is Auftrag.Reaktionswahl -> reaktionWaehlen(kennung.naechste(), auftrag, freigabe)
        is Auftrag.Appauftrag -> apps(auftrag, freigabe, fakten)
        // M5: Laufzeitwirkung der Automaten – Soll bleibt, Lockern nur aus der eigenen Besitzliste.
        is Auftrag.Laufzeit -> laufzeitpfad.ausfuehren(auftrag, fakten)
        // M6: Vigil-Kiosk – L2, Lock-Task-Freigabe, Restriktionen mit Besitzliste; Beenden nur mit Nachweis.
        is Auftrag.Kiosk -> kiosk.ausfuehren(auftrag, freigabe, fakten)
        else -> richtlinien(auftrag, freigabe, fakten).also { e ->
            if (e is Ergebnis.Ausgefuehrt) {
                runCatching { nachRichtlinie(auftrag) }
                // F1: eine Lockerung ohne Frist löst ältere Fristmerker derselben IDs ab (nie Rücknahme „später“).
                runCatching { fristen.unbefristetGelockert(auftrag, e) }
            }
        }
    }

    /**
     * Aufträge an Apps (M4 Dl. 3, [Paketpfad]): Herkunft hier – nur OBERFLAECHE lockert, KACHEL nie
     * (`KACHEL_NUR_IN_APP`), ABGLEICH/UEBERNAHME gar nicht; REAKTION nur verschärfend.
     */
    private fun apps(a: Auftrag.Appauftrag, freigabe: Freigabe, fakten: FaktenQuelle): Ergebnis {
        val ablehnung = when {
            a.herkunft == Herkunft.KACHEL ->
                verweigert("Apps nur in der App", listOf(Pruefcode.KACHEL_NUR_IN_APP))
            a.herkunft !in Paketpfad.HERKUENFTE -> verweigert("${a.herkunft} ändert keine Apps")
            a.lockert && a.herkunft != Herkunft.OBERFLAECHE ->
                verweigert("${a.herkunft} schwächt nie ab: ${Paketpfad.beschreibung(a)}")
            else -> null
        }
        if (ablehnung != null) return ablehnen(kennung.naechste(), a, ablehnung)
        return paketpfad.ausfuehren(a, freigabe, fakten)
    }

    private fun richtlinien(auftrag: Auftrag, freigabe: Freigabe, fakten: FaktenQuelle): Ergebnis {
        val vorgang = kennung.naechste()
        val lage = lageLesen(fakten).getOrElse { fehler ->
            return ablehnen(vorgang, auftrag, abgebrochen("Lage nicht lesbar (${fehler.javaClass.simpleName})"))
        }
        return richtlinienMitLage(vorgang, auftrag, lage, freigabe)
    }

    /** Fortsetzung von [richtlinien] mit gelesener [lage]: entwerfen, ablehnen oder durchführen. */
    private fun richtlinienMitLage(vorgang: Long, auftrag: Auftrag, lage: Lage, freigabe: Freigabe): Ergebnis {
        // Planung, Regeln, Prüfstelle und Nachweisprüfung wirken nichts: ein Programmfehler hier ⇒ fail-closed.
        val entwurf = runCatching { entwerfen(auftrag, lage, freigabe) }.getOrElse { fehler ->
            val grund = "Programmfehler bei Planung/Prüfung (${fehler.javaClass.simpleName}) – nichts geändert"
            return ablehnen(vorgang, auftrag, abgebrochen(grund))
        }
        return if (entwurf.ablehnung != null) {
            ablehnen(vorgang, auftrag, entwurf.ablehnung)
        } else {
            durchfuehren(vorgang, auftrag, entwurf.plan, lage, freigabe, entwurf.nachweis)
        }
    }

    /** Plan und erste Ablehnung (oder keine); [nachweis] = was nach der Kopfzeile eingelöst werden muss. */
    private class Entwurf(val plan: Aenderungsplan, val ablehnung: Ablehnung?, val nachweis: Set<KatalogId>)

    private fun entwerfen(auftrag: Auftrag, lage: Lage, freigabe: Freigabe): Entwurf {
        val plan = Planung.planen(auftrag, lage.soll, lage.ist, lage.unterstuetzt, lage.fakten?.frpKonten)
        val vorab = herkunftsregel(auftrag, plan, lage.soll)
            ?: einfuehrungsregel(plan, lage)
            ?: selbsttestregel(plan)
        var wirkplan = plan
        var ablehnung = vorab ?: pruefstelle(auftrag, plan, lage, freigabe)
        if (vorab == null && ablehnung != null && auftrag.herkunft == Herkunft.REAKTION) {
            // P-03: Eine Reaktion ist kein Alles-oder-nichts – verweigerte IDs entfallen, der Rest wirkt.
            teilplan(auftrag, plan, lage, freigabe)?.let {
                wirkplan = it
                ablehnung = null
            }
        }
        ablehnung = ablehnung ?: nachweis(auftrag, wirkplan, freigabe)
        return Entwurf(einfuehrungAbschliessen(wirkplan, lage), ablehnung, nachweisFuer(auftrag.herkunft, wirkplan))
    }

    /**
     * P-03: Die Prüfstelle beurteilt die Zielmenge einer Reaktion; nennt sie verweigerte IDs, werden genau diese
     * Verschärfungen zurückgestellt und der Rest erneut geprüft, bis er erlaubt ist. `null`, wenn nichts Wirkendes
     * übrig bliebe oder die Verweigerung keine ID nennt (unlesbare Fakten, nur Pakete): dann bleibt es bei der
     * Ablehnung des ganzen Plans.
     */
    private fun teilplan(auftrag: Auftrag, plan: Aenderungsplan, lage: Lage, freigabe: Freigabe): Aenderungsplan? {
        var aktuell = plan
        var zurueck = emptyList<Planschritt>()
        var ergebnis: Aenderungsplan? = null
        var weiter = true
        while (weiter) {
            val a = pruefstelle(auftrag, aktuell, lage, freigabe)
            val betroffen = (a?.ergebnis as? Ergebnis.Verweigert)?.urteil?.betroffen.orEmpty()
            val raus = aktuell.schritte.filter { it.an && it.wirkt && it.id.wert in betroffen }
            when {
                a == null -> {
                    ergebnis = aktuell.copy(zurueckgestellt = zurueck).takeIf { aktuell.einAmGeraet.isNotEmpty() }
                    weiter = false
                }
                raus.isEmpty() -> weiter = false
                else -> {
                    zurueck = zurueck + raus
                    aktuell = aktuell.copy(schritte = aktuell.schritte - raus.toSet())
                }
            }
        }
        return ergebnis
    }

    /** E-13: Reaktionstabelle einstellen – nur Oberfläche, erlaubte Menge, frischer Nachweis, Kopfzeile zuerst. */
    private fun reaktionWaehlen(vorgang: Long, a: Auftrag.Reaktionswahl, freigabe: Freigabe): Ergebnis {
        val fehler = Reaktionstabelle.fehler(a.art, a.reaktionen)
        val ablehnung = when {
            a.herkunft == Herkunft.KACHEL ->
                verweigert("Reaktionstabelle nur in der App", listOf(Pruefcode.KACHEL_NUR_IN_APP))
            a.herkunft != Herkunft.OBERFLAECHE -> verweigert("Reaktionstabelle nur über die Oberfläche (E-13)")
            fehler != null -> verweigert(fehler)
            // Nur prüfen: eine Ablehnung (auch ein Protokollausfall) verbraucht den Nachweis nicht.
            freigabe.nachweis?.let { frischePin.pruefen(it, emptySet(), a) } != true -> nachweisFehlt(emptySet())
            else -> null
        }
        return when {
            ablehnung != null -> ablehnen(vorgang, a, ablehnung)
            log.kopf(vorgang, a.herkunft, Vorgangsentscheidung.AUSFUEHREN.name, beschreibung(a)).isFailure ->
                Ergebnis.Abgebrochen("Protokoll nicht schreibbar", protokollAusfall = true)
            // Erst nach der Kopfzeile verbrauchen; zwischen Prüfen und Einlösen abgelaufen ⇒ keine Wirkung.
            freigabe.nachweis?.let { frischePin.einloesen(it, emptySet(), a) } != true ->
                ablehnen(vorgang, a, nachweisFehlt(emptySet()))
            else -> {
                val gespeichert = runCatching {
                    reaktionsSpeicher.schreiben(reaktionsSpeicher.lesen().mit(a.art, a.reaktionen)).getOrThrow()
                }.isSuccess
                val abbruch = if (gespeichert) null else "Reaktionstabelle nicht gespeichert"
                Ergebnis.Ausgefuehrt(emptyList(), gespeichert, abbruch)
            }
        }
    }

    private fun lageLesen(fakten: FaktenQuelle): Result<Lage> = runCatching {
        val sollJetzt = soll.lesen()
        val unterstuetzt = geraet.unterstuetzt()
        val gelesen = HashMap<KatalogId, Boolean?>()
        val ist = { id: KatalogId ->
            if (id !in gelesen) gelesen[id] = runCatching { geraet.ist(id) }.getOrNull()
            gelesen[id]
        }
        Lage(sollJetzt, unterstuetzt, runCatching { fakten.fakten() }.getOrNull(), ist)
    }

    private fun herkunftsregel(auftrag: Auftrag, plan: Aenderungsplan, soll: Soll): Ablehnung? {
        val h = auftrag.herkunft
        val unbekannt = when (auftrag) {
            is Auftrag.Einzeln -> setOf(auftrag.id) - Katalog.ids
            is Auftrag.Wahl -> auftrag.wahl.ein + auftrag.wahl.aus - Katalog.ids
            is Auftrag.Abgleich, Auftrag.Uebernahme, is Auftrag.Reaktionswahl, is Auftrag.Appauftrag,
            is Auftrag.Laufzeit, is Auftrag.Kiosk,
            -> emptySet()
        }
        return when {
            (h == Herkunft.ABGLEICH) != (auftrag is Auftrag.Abgleich) ->
                verweigert("Herkunft ABGLEICH nur als Soll-Abgleich und umgekehrt")
            (h == Herkunft.UEBERNAHME) != (auftrag is Auftrag.Uebernahme) ->
                verweigert("Herkunft UEBERNAHME nur als Übernahme und umgekehrt")
            auftrag is Auftrag.Uebernahme && soll != Soll.LEER ->
                verweigert("Übernahme nur einmalig in der Einrichtungsphase (Soll nicht leer)")
            unbekannt.isNotEmpty() -> verweigert("unbekannte Katalog-ID: ${unbekannt.sorted()}")
            plan.aus.isEmpty() || h.darfAbschwaechen -> null
            h == Herkunft.KACHEL ->
                verweigert("Kacheln dürfen nur verschärfen: ${plan.aus.sorted()}", listOf(Pruefcode.KACHEL_NUR_IN_APP))
            else -> verweigert("$h schwächt nie ab: ${plan.aus.sorted()}")
        }
    }

    /**
     * E-27: Nach der Übernahme keine Verschärfung über den übernommenen Soll hinaus, bis die Einführung
     * abgeschlossen ist. Wiederherstellen (Abgleich) und Lockern bleiben möglich; unlesbare Fakten zählen als
     * „nicht abgeschlossen“.
     */
    private fun einfuehrungsregel(plan: Aenderungsplan, lage: Lage): Ablehnung? {
        val darueber = plan.ein - lage.soll.ids
        return if (lage.soll.einfuehrungOffen && darueber.isNotEmpty() && !einfuehrungFertig(lage.fakten)) {
            verweigert("Einführung nach der Übernahme offen (PIN, Codes, Export): ${darueber.sorted()} nicht")
        } else {
            null
        }
    }

    /** Plan §5.4 #64: ohne bestandenen Selbsttest keine Verschärfung am Gerät (fail-closed). */
    private fun selbsttestregel(plan: Aenderungsplan): Ablehnung? {
        val bestanden = runCatching { umgebung.selbsttest.bestanden() }.getOrDefault(false)
        return if (plan.einAmGeraet.isNotEmpty() && !bestanden) {
            verweigert("Prüfstellen-Selbsttest nicht bestanden: keine Verschärfung ${plan.einAmGeraet.sorted()}")
        } else {
            null
        }
    }

    /** Einführung abgeschlossen: Marke im neuen Soll löschen (E-27). */
    private fun einfuehrungAbschliessen(plan: Aenderungsplan, lage: Lage): Aenderungsplan =
        if (lage.soll.einfuehrungOffen && plan.sollNeu.einfuehrungOffen && einfuehrungFertig(lage.fakten)) {
            plan.copy(sollNeu = plan.sollNeu.copy(einfuehrungOffen = false))
        } else {
            plan
        }

    private fun pruefstelle(auftrag: Auftrag, plan: Aenderungsplan, lage: Lage, freigabe: Freigabe): Ablehnung? {
        val neu = plan.einAmGeraet
        val noetig = neu.isNotEmpty() && (zielmenge(auftrag) || neu.any(Relevanz::istRelevant))
        val f = lage.fakten
        return when {
            !noetig -> null
            f == null -> verweigert("Fakten nicht lesbar", listOf(Pruefcode.FAKTEN_UNLESBAR))
            else -> urteilen(auftrag.herkunft, Pruefstelle.bewerten(anfrage(auftrag, plan, f), f), freigabe)
        }
    }

    private fun urteilen(herkunft: Herkunft, u: Urteil, freigabe: Freigabe): Ablehnung? = when (u) {
        is Urteil.Erlaubt -> null
        is Urteil.Verweigert ->
            Ablehnung(
                Ergebnis.Verweigert("Prüfstelle verweigert", u.codes, u),
                Vorgangsentscheidung.VERWEIGERT,
                u.codes,
            )
        is Urteil.Bestaetigung -> when {
            !herkunft.dialog -> {
                val kachel = if (herkunft == Herkunft.KACHEL) listOf(Pruefcode.KACHEL_NUR_IN_APP) else emptyList()
                val codes = (u.codes + kachel).distinct().sortedBy { it.ordinal }
                Ablehnung(
                    Ergebnis.Verweigert("ohne Dialog keine Bestätigung möglich", codes, u),
                    Vorgangsentscheidung.VERWEIGERT,
                    codes,
                )
            }
            freigabe.deckt(u) -> null
            else -> Ablehnung(Ergebnis.BrauchtBestaetigung(u), Vorgangsentscheidung.BRAUCHT_BESTAETIGUNG, u.codes)
        }
    }

    private fun nachweis(auftrag: Auftrag, plan: Aenderungsplan, freigabe: Freigabe): Ablehnung? {
        val benoetigt = nachweisFuer(auftrag.herkunft, plan)
        val n = freigabe.nachweis
        return when {
            benoetigt.isEmpty() -> null
            // Nur prüfen; eingelöst wird erst nach der Kopfzeile ([durchfuehren]).
            n != null && frischePin.pruefen(n, benoetigt, auftrag) -> null
            else -> nachweisFehlt(benoetigt)
        }
    }

    private fun nachweisFehlt(ids: Set<KatalogId>) =
        Ablehnung(Ergebnis.BrauchtFrischePin(ids), Vorgangsentscheidung.BRAUCHT_FRISCHE_PIN, emptyList())

    @Suppress("LongParameterList") // Vorgang, Auftrag, Plan, Lage, Freigabe und der einzulösende Umfang
    private fun durchfuehren(
        vorgang: Long,
        auftrag: Auftrag,
        plan: Aenderungsplan,
        lage: Lage,
        freigabe: Freigabe,
        nachweis: Set<KatalogId>,
    ): Ergebnis {
        val entscheidung = if (plan.istLeer) Vorgangsentscheidung.NICHTS_ZU_TUN else Vorgangsentscheidung.AUSFUEHREN
        val text = beschreibung(auftrag, plan) + hinweis(auftrag, plan, lage)
        val kopf = log.kopf(vorgang, auftrag.herkunft, entscheidung.name, text)
        return when {
            kopf.isFailure -> Ergebnis.Abgebrochen("Protokoll nicht schreibbar", protokollAusfall = true)
            // Erst jetzt verbrauchen (Kopfzeile steht): ein Protokollausfall hat den Nachweis nicht gekostet. Keine
            // Wirkung ohne eingelösten Nachweis – ist er zwischen Prüfen und Einlösen verfallen, bleibt alles beim
            // Alten.
            nachweis.isNotEmpty() && freigabe.nachweis?.let { frischePin.einloesen(it, nachweis, auftrag) } != true ->
                ablehnen(vorgang, auftrag, nachweisFehlt(nachweis))
            else -> wirken(vorgang, auftrag, plan, lage)
        }
    }

    /**
     * P-12: Der Soll-Abgleich prüft keine L1-Rückwege (E-24). Stellt er das Rückbau-Trio ohne einen einzigen
     * Wiederherstellungscode wieder her, steht das als Hinweis in der Kopfzeile (kein Blockieren – der Soll wurde
     * beim Setzen beurteilt).
     */
    private fun hinweis(auftrag: Auftrag, plan: Aenderungsplan, lage: Lage): String {
        val ist = lage.fakten?.katalogAktiv.orEmpty()
        val stelltTrioHer = auftrag.herkunft == Herkunft.ABGLEICH && !ist.containsAll(Relevanz.TRIO) &&
            (ist + plan.einAmGeraet).containsAll(Relevanz.TRIO)
        return if (stelltTrioHer && lage.fakten?.codesUebrig == 0) {
            "; Hinweis: Rückbau-Trio ohne Wiederherstellungscodes wiederhergestellt"
        } else {
            ""
        }
    }

    /** Nach Kopfzeile und Nachweis: Soll vormerken, Schritte ausführen, Soll abschließen, Schrittzeilen schreiben. */
    private fun wirken(vorgang: Long, auftrag: Auftrag, plan: Aenderungsplan, lage: Lage): Ergebnis {
        val beruehrt = (plan.schritte + plan.zurueckgestellt).mapTo(sortedSetOf()) { it.id }
        // N5: unberührte offene IDs bleiben offen – ein fremder Vorgang darf sie nicht als bestätigt speichern.
        // Nur die berührten werden neu bewertet: virkend vorgemerkt, bei OFFEN-Ergebnis wieder offen.
        // BF-01: eine unberührte offene ID, die das Gerät inzwischen rückgelesen wie gewollt hat, ist bestätigt.
        val inzwischen = lage.soll.offen.filterTo(sortedSetOf()) { id ->
            id !in beruehrt && id in lage.unterstuetzt && lage.ist(id) == (id in plan.sollNeu.ids)
        }
        val altOffen = lage.soll.offen - beruehrt - inzwischen
        val sollAendert = plan.sollNeu != lage.soll || !plan.istLeer || inzwischen.isNotEmpty()
        val wirkend = plan.schritte.filter { it.wirkt }.map { it.id }
        val vorgemerkt = !sollAendert || speichern(plan.sollNeu.copy(offen = (altOffen + wirkend).toSortedSet()))
        val berichte = (if (vorgemerkt) schritteAusfuehren(plan.schritte) else plan.schritte.map(::nichtAusgefuehrt)) +
            plan.zurueckgestellt.map(::nichtAusgefuehrt)
        val offen = (altOffen + berichte.filter { it.ergebnis in OFFEN }.map { it.schritt.id }).toSortedSet()
        val abgeschlossen = vorgemerkt && (!sollAendert || speichern(plan.sollNeu.copy(offen = offen)))
        val zeilenOk = schrittzeilen(vorgang, auftrag, berichte, offen, abgeschlossen)
        return Ergebnis.Ausgefuehrt(
            berichte,
            sollBestaetigt = abgeschlossen && offen.isEmpty(),
            abbruch = abbruchGrund(vorgemerkt, abgeschlossen, berichte),
            protokollAusfall = !zeilenOk,
        )
    }

    /**
     * Eine Zeile je Planschritt, nach dem Abschluss des Solls – jede kennt ihren endgültigen Soll-Stand. `false`,
     * wenn mindestens eine Zeile nicht geschrieben werden konnte (die Wirkung steht dann ohne Zeile; kein Abbruch).
     */
    private fun schrittzeilen(
        vorgang: Long,
        auftrag: Auftrag,
        berichte: List<Schrittbericht>,
        offen: Set<KatalogId>,
        abgeschlossen: Boolean,
    ): Boolean {
        val text = if (abgeschlossen) "" else "Soll nicht bestätigt gespeichert"
        // Jede Zeile wird versucht (kein Kurzschluss), auch wenn eine davor scheiterte.
        return berichte.map { b ->
            val s = b.schritt
            // Auch das Bauen der Zeile (Uhren) darf die schon geschehene Wirkung nicht zur Ausnahme machen.
            runCatching {
                val z = log.zeile(
                    vorgang, auftrag.herkunft, Zeilenart.SCHRITT, b.ergebnis.name, text,
                    id = s.id.wert, an = s.an, sollOffen = !abgeschlossen || s.id in offen,
                )
                log.schreiben(z).isSuccess
            }.getOrDefault(false)
        }.all { it }
    }

    private fun abbruchGrund(vorgemerkt: Boolean, abgeschlossen: Boolean, berichte: List<Schrittbericht>): String? {
        val fehler = berichte.firstOrNull { it.ergebnis == Schrittergebnis.FEHLER }
        return when {
            !vorgemerkt -> "Soll nicht vorgemerkt – nichts gesetzt"
            fehler != null -> "Setzen fehlgeschlagen: ${fehler.schritt.id}"
            !abgeschlossen -> "Soll nach dem Setzen nicht gespeichert"
            else -> null
        }
    }

    private fun schritteAusfuehren(schritte: List<Planschritt>): List<Schrittbericht> {
        var abgebrochen = false
        val unbestaetigt = mutableSetOf<KatalogId>()
        return schritte.map { s ->
            when {
                abgebrochen -> nichtAusgefuehrt(s)
                // P-13: Eine Verschärfung, deren Absicherung nicht bestätigt ist (ABWEICHUNG/UNLESBAR), bleibt aus.
                s.an && ABSICHERUNG[s.id] in unbestaetigt -> nichtAusgefuehrt(s)
                !s.unterstuetzt -> Schrittbericht(s, Schrittergebnis.NICHT_UNTERSTUETZT)
                !s.geraetNoetig -> Schrittbericht(s, Schrittergebnis.NUR_SOLL)
                else -> setzenUndRuecklesen(s).also {
                    abgebrochen = it.ergebnis == Schrittergebnis.FEHLER
                    if (it.ergebnis == Schrittergebnis.ABWEICHUNG || it.ergebnis == Schrittergebnis.UNLESBAR) {
                        unbestaetigt += s.id
                    }
                }
            }
        }
    }

    private fun setzenUndRuecklesen(s: Planschritt): Schrittbericht {
        val gesetzt = runCatching { geraet.setzen(s.id, s.an) }.getOrElse { Result.failure(it) }
        if (gesetzt.isFailure) return Schrittbericht(s, Schrittergebnis.FEHLER)
        val ist = runCatching { geraet.ist(s.id) }.getOrNull()
        val ergebnis = when (ist) {
            s.an -> Schrittergebnis.GESETZT
            null -> Schrittergebnis.UNLESBAR
            else -> Schrittergebnis.ABWEICHUNG
        }
        return Schrittbericht(s, ergebnis, ist)
    }

    private fun nichtAusgefuehrt(s: Planschritt) = Schrittbericht(s, Schrittergebnis.NICHT_AUSGEFUEHRT)

    private fun speichern(neu: Soll): Boolean =
        runCatching { soll.schreiben(neu) }.getOrElse { Result.failure(it) }.isSuccess

    /** Ablehnung: genau eine Kopfzeile, sonst nichts; ein Protokollausfall wird im Ergebnis vermerkt. */
    private fun ablehnen(vorgang: Long, auftrag: Auftrag, a: Ablehnung): Ergebnis {
        val grund = when (val e = a.ergebnis) {
            is Ergebnis.Verweigert -> e.grund
            is Ergebnis.Abgebrochen -> e.grund
            // M5-D3-Befund 5: keine leere Liste – die Reaktionstabelle hat keine Katalog-IDs.
            is Ergebnis.BrauchtFrischePin -> when {
                auftrag is Auftrag.Reaktionswahl -> "frischer Nachweis fehlt für die Reaktionstabelle"
                e.ids.isEmpty() -> "frischer Nachweis fehlt"
                else -> "frischer Nachweis fehlt für ${e.ids.sorted()}"
            }
            else -> ""
        }
        val geschrieben = log.kopf(vorgang, auftrag.herkunft, a.entscheidung.name, grund, a.codes).isSuccess
        return a.ergebnis.mitProtokollausfall(!geschrieben)
    }

    private fun verweigert(grund: String, codes: List<Pruefcode> = emptyList()) =
        Ablehnung(Ergebnis.Verweigert(grund, codes), Vorgangsentscheidung.VERWEIGERT, codes)

    private fun abgebrochen(grund: String) =
        Ablehnung(Ergebnis.Abgebrochen(grund), Vorgangsentscheidung.ABGEBROCHEN, emptyList())

    companion object {
        /** Schritt-Ergebnisse, nach denen der Soll für die ID offen bleibt. */
        private val OFFEN = setOf(
            Schrittergebnis.ABWEICHUNG,
            Schrittergebnis.UNLESBAR,
            Schrittergebnis.FEHLER,
            Schrittergebnis.NICHT_AUSGEFUEHRT,
        )

        /** IDs der L1-Regeln (Trio, ADB): ihr Einschalten verlangt bei Nachweispflicht einen frischen Nachweis. */
        val L1_IDS: Set<KatalogId> = listOf(Pruefregel.L1_TRIO, Pruefregel.L1_ADB)
            .flatMapTo(sortedSetOf()) { Relevanz.JE_REGEL.getValue(it) }

        /**
         * P-13: Absicherungen anderer Regeln (Schlüssel = abgesicherte ID, Wert = ihre Absicherung, L8). Ist die
         * Absicherung nach dem Setzen nicht bestätigt (ABWEICHUNG/UNLESBAR), wird die abgesicherte Verschärfung
         * nicht ausgeführt – sonst bliebe die Uhr gesperrt, ohne dass die automatische Zeit steht.
         */
        private val ABSICHERUNG: Map<KatalogId, KatalogId> = mapOf(Relevanz.UHR_SPERRE to Relevanz.AUTO_ZEIT)

        /**
         * P-15: Verschärfungen, die einen Fremden aus der offenen App-Sitzung heraus zum Vandalismus befähigen
         * (Aussperren vom Selbstupdate, Standort/Ortung festnageln); ihre Rücknahme braucht ohnehin die PIN, also
         * auch ihr Einschalten.
         */
        val VANDALISMUS_IDS: Set<KatalogId> = Relevanz.INSTALL_SPERREN + KatalogId("location_enforce")

        /**
         * Für welche IDs ein Auftrag dieser Herkunft einen frischen Nachweis braucht: jede Lockerung (Soll oder
         * Gerät) und jede am Gerät wirkende L1- oder Vandalismus-Verschärfung – die Oberfläche fordert genau
         * diesen Umfang an.
         */
        fun nachweisFuer(herkunft: Herkunft, plan: Aenderungsplan): Set<KatalogId> = if (herkunft.nachweisPflicht) {
            (plan.aus + plan.einAmGeraet.filter { it in L1_IDS || it in VANDALISMUS_IDS }).toSortedSet()
        } else {
            emptySet()
        }

        /**
         * Einführung abgeschlossen (E-27): PIN gesetzt und lesbar, mindestens ein Code, ein Export. Unlesbar ⇒
         * nicht abgeschlossen.
         */
        fun einfuehrungFertig(f: Fakten?): Boolean =
            f != null && f.pinGesetzt && f.pinSpeicherLesbar == true && (f.codesUebrig ?: 0) > 0 &&
                f.letzterExportWandMs != null

        /** Profil und Reaktion prüfen die Zielmenge (L1-Trio, L5), Einzelschalter und Abgleich den Übergang. */
        private fun zielmenge(auftrag: Auftrag): Boolean =
            auftrag is Auftrag.Wahl || auftrag.herkunft == Herkunft.REAKTION

        /** Prüfstellen-Anfrage zum Plan; `vorher` ist der Ist laut Fakten. */
        private fun anfrage(auftrag: Auftrag, plan: Aenderungsplan, f: Fakten): Anfrage {
            val a = Aenderung(f.katalogAktiv, f.katalogAktiv - plan.ausAmGeraet + plan.einAmGeraet)
            return when (auftrag.herkunft) {
                // E-27: die Übernahme prüft wie der Abgleich (nur fail-closed-Regeln).
                Herkunft.ABGLEICH, Herkunft.UEBERNAHME -> Anfrage.Abgleich(a)
                Herkunft.REAKTION -> Anfrage.Reaktion(a)
                Herkunft.OBERFLAECHE, Herkunft.KACHEL ->
                    if (auftrag is Auftrag.Wahl) Anfrage.Profil(a) else Anfrage.Einzeln(a)
            }
        }

        private fun beschreibung(auftrag: Auftrag, plan: Aenderungsplan): String =
            "${beschreibung(auftrag)}; aus ${plan.aus.sorted()}; ein ${plan.ein.sorted()}" +
                zurueckgestellt(plan)

        private fun zurueckgestellt(plan: Aenderungsplan): String =
            if (plan.zurueckgestellt.isEmpty()) "" else "; zurückgestellt ${plan.zurueckgestellt.map { it.id }}"

        private fun beschreibung(auftrag: Auftrag): String = when (auftrag) {
            is Auftrag.Einzeln -> "Einzeln ${auftrag.id} ${if (auftrag.an) "an" else "aus"}"
            is Auftrag.Wahl -> "Wahl Stufe ${auftrag.wahl.stufe}, Zusatz ${auftrag.wahl.zusatz.sorted()}"
            is Auftrag.Abgleich -> "Abgleich ${auftrag.ids.sorted()}"
            Auftrag.Uebernahme -> "Übernahme des Ist als Soll"
            is Auftrag.Reaktionswahl -> "Reaktion ${auftrag.art} → ${auftrag.reaktionen.map { it.toString() }.sorted()}"
            is Auftrag.Appauftrag -> Paketpfad.beschreibung(auftrag)
            is Auftrag.Laufzeit -> Laufzeitpfad.beschreibung(auftrag)
            is Auftrag.Kiosk -> Kioskpfad.beschreibung(auftrag)
        }
    }
}
