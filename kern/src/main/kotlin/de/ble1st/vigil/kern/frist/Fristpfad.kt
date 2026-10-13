package de.ble1st.vigil.kern.frist

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Pfadprotokoll
import de.ble1st.vigil.kern.aenderung.Vorgangskennung
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.plan.Planung
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Geraet
import de.ble1st.vigil.kern.ports.SollSpeicher
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.sicherheit.FrischePin

/** Antwort von [Fristpfad.abbrechen] und [Fristpfad.verlaengern]. */
sealed interface Fristantwort {
    data object Erledigt : Fristantwort

    /** Kein gültiger frischer Nachweis für genau [ids]; nichts geändert. */
    data class BrauchtFrischePin(val ids: Set<KatalogId>) : Fristantwort

    /** Es gibt keinen Merker mit dieser Nummer (schon zurückgenommen oder abgebrochen). */
    data object Unbekannt : Fristantwort

    /** Merker oder Protokoll nicht les-/schreibbar; die Lockerung bleibt befristet. */
    data class Fehler(val grund: String) : Fristantwort
}

/** Anzeige eines offenen Merkers: [restMs] bis zur Rücknahme (0 = fällig bzw. in Wiederholung). */
data class Fristanzeige(val nr: Long, val ids: Set<KatalogId>, val restMs: Long, val versuche: Int)

/**
 * Ergebnis eines Rücknahme-Laufs.
 *
 * @property zurueckgenommen Nummern der erledigten Merker.
 * @property offen Zahl der Merker, die danach noch bestehen.
 * @property fehler je gescheiterter Rücknahme eine Kurzzeile („Nr 3: Prüfstelle/Pfad verweigert …“).
 * @property ausfall der Lauf selbst scheiterte (Merker unlesbar, Ausnahme); `null` = in Ordnung.
 */
data class Fristbericht(
    val zurueckgenommen: List<Long> = emptyList(),
    val offen: Int = 0,
    val fehler: List<String> = emptyList(),
    val ausfall: String? = null,
) {
    val ok: Boolean get() = ausfall == null && fehler.isEmpty()
}

/**
 * **F1 – befristete Lockerung mit Auto-Rücknahme** (features.md §2). Gebaut von
 * [de.ble1st.vigil.kern.aenderung.Aenderungen] (`Aenderungen.fristen`), teilt dessen Protokoll und Vorgangskennung.
 *
 * Ablauf einer befristeten Lockerung ([lockern]):
 * 1. nur Herkunft OBERFLAECHE, nur Richtlinien-Aufträge ([Auftrag.Einzeln], [Auftrag.Wahl]); ohne Nachweis gibt der
 *    Pfad wie heute `BrauchtFrischePin` zurück, es wird nichts vorgemerkt;
 * 2. die Lockerungen des Plans ([de.ble1st.vigil.kern.plan.Aenderungsplan.aus]) werden mit Frist als Merker
 *    gespeichert **vor** der Lockerung – scheitert das (Merker, Neustartzähler, Protokoll), gibt es **keine**
 *    Lockerung (es gibt nie eine unbefristete Lockerung ohne Merker);
 * 3. der Auftrag läuft **unverändert** durch den einen Änderungspfad (Prüfstelle, Nachweis, Kopfzeile, Rücklesen);
 *    nur bei klarer Ablehnung wird der Merker wieder entfernt.
 *
 * Die **Rücknahme** ([zuruecknehmenFaellige]) ist eine Verschärfung (Herkunft REAKTION, kein Nachweis, durch die
 * Prüfstelle). **Abbruch und Verlängerung** verlangen einen frischen Nachweis für genau die IDs des Merkers
 * ([umfang], [bindung]); sie sind Lockerungen der Dauer, deshalb nie ohne PIN. Eine spätere unbefristete Lockerung
 * derselben IDs über die Oberfläche löst den Merker dieser IDs ab ([unbefristetGelockert]).
 *
 * Läuft auf dem einen Strang (`:laufzeit`); Fehler der Ports werden zu Ergebnissen, nie zu Ausnahmen.
 */
@Suppress("LongParameterList") // Ports des Pfads, von Aenderungen von Hand verdrahtet
class Fristpfad internal constructor(
    private val geraet: Geraet,
    private val soll: SollSpeicher,
    private val log: Pfadprotokoll,
    private val uhr: Uhr,
    private val frischePin: FrischePin,
    private val umgebung: Fristumgebung,
    private val kennung: Vorgangskennung,
    ausfuehren: (Auftrag, Freigabe, FaktenQuelle) -> Ergebnis,
) {
    private val pfad: (Auftrag, Freigabe, FaktenQuelle) -> Ergebnis = ausfuehren
    private val ruecknahme = Ruecknahme(geraet, soll, ausfuehren)

    /** Läuft gerade der Auftrag einer befristeten Lockerung (der Merker gehört dann zu ihm). */
    private var eigenerAuftrag = false

    /** Vorbereitete Lockerung: die zu lockernden IDs und die Wahl davor/danach. */
    private class Vorbereitung(val ids: Set<KatalogId>, val vorher: Richtlinienwahl, val nachher: Richtlinienwahl)

    /** Gelesener Merkerstand samt Neustartzähler. */
    private class Stand(val liste: List<Fristeintrag>, val boot: Long)

    // --- befristet lockern -------------------------------------------------------------------------------------

    /**
     * Führt eine Lockerung [auftrag] mit [freigabe] aus und merkt dafür [frist] vor. Das Ergebnis ist das des
     * Änderungspfads; ohne Lockerung im Plan (z. B. reine Verschärfung) läuft der Auftrag wie sonst.
     */
    fun lockern(auftrag: Auftrag, freigabe: Freigabe, fakten: FaktenQuelle, frist: Frist): Ergebnis {
        val vorgang = kennung.naechste()
        val richtlinie = auftrag is Auftrag.Einzeln || auftrag is Auftrag.Wahl
        return when {
            !richtlinie || auftrag.herkunft != Herkunft.OBERFLAECHE ->
                ablehnen(vorgang, auftrag, "Befristen nur für Richtlinien-Aufträge der Oberfläche")
            // Ohne Nachweis gibt es keine Lockerung: der Pfad antwortet BrauchtFrischePin, nichts wird vorgemerkt.
            freigabe.nachweis == null -> pfad(auftrag, freigabe, fakten)
            else -> befristen(vorgang, auftrag, freigabe, fakten, frist)
        }
    }

    private fun befristen(vorgang: Long, auftrag: Auftrag, freigabe: Freigabe, fakten: FaktenQuelle, frist: Frist) =
        runCatching { vorbereiten(auftrag, fakten) }.fold(
            onSuccess = { v ->
                if (v.ids.isEmpty()) {
                    pfad(auftrag, freigabe, fakten)
                } else {
                    vormerken(vorgang, auftrag, freigabe, fakten, frist, v)
                }
            },
            onFailure = { abgebrochen(vorgang, auftrag, "Frist nicht vormerkbar: Lage nicht lesbar") },
        )

    private fun vorbereiten(auftrag: Auftrag, fakten: FaktenQuelle): Vorbereitung {
        val s = soll.lesen()
        val frp = runCatching { fakten.fakten().frpKonten }.getOrNull()
        val plan = Planung.planen(
            auftrag,
            s,
            { id -> runCatching { geraet.ist(id) }.getOrNull() },
            geraet.unterstuetzt(),
            frp,
        )
        return Vorbereitung(plan.aus, s.wahl, plan.sollNeu.wahl)
    }

    private fun merkerstand(): Stand? {
        val liste = umgebung.ablage.lesen().getOrNull()
        val boot = runCatching { umgebung.boot() }.getOrNull()
        return if (liste != null && boot != null) Stand(liste, boot) else null
    }

    private fun vormerken(
        vorgang: Long,
        auftrag: Auftrag,
        freigabe: Freigabe,
        fakten: FaktenQuelle,
        frist: Frist,
        v: Vorbereitung,
    ): Ergebnis {
        val stand = merkerstand()
        val eintrag = stand?.let {
            Fristeintrag(
                nr = (it.liste.maxOfOrNull { e -> e.nr } ?: 0L) + 1L,
                ids = v.ids,
                vorher = v.vorher,
                nachher = v.nachher,
                fristMs = frist.ms,
                laufMs = uhr.laufMs(),
                wandMs = uhr.wandMs(),
                boot = it.boot,
            )
        }
        return when {
            stand == null || eintrag == null ->
                abgebrochen(vorgang, auftrag, "Frist nicht vormerkbar: Merker oder Neustartzähler nicht lesbar")
            stand.liste.size >= HOECHSTENS ->
                ablehnen(vorgang, auftrag, "Zu viele befristete Lockerungen offen ($HOECHSTENS)")
            umgebung.ablage.schreiben(stand.liste + eintrag).isFailure ->
                abgebrochen(vorgang, auftrag, "Frist nicht gespeichert – keine Lockerung")
            log.kopf(vorgang, Herkunft.OBERFLAECHE, Vorgangsentscheidung.AUSFUEHREN.name, vormerkText(eintrag))
                .isFailure -> {
                streichen(eintrag.nr)
                Ergebnis.Abgebrochen("Protokoll nicht schreibbar", protokollAusfall = true)
            }
            else -> befristetAusfuehren(eintrag.nr, auftrag, freigabe, fakten)
        }
    }

    private fun befristetAusfuehren(nr: Long, auftrag: Auftrag, freigabe: Freigabe, fakten: FaktenQuelle): Ergebnis {
        eigenerAuftrag = true
        val e = try {
            pfad(auftrag, freigabe, fakten)
        } finally {
            eigenerAuftrag = false
        }
        // Nur bei klarer Ablehnung (nichts geändert) fällt der Merker weg; bei Abgebrochen/Ausgefuehrt bleibt er:
        // eine überflüssige Rücknahme ist harmlos, eine vergessene Lockerung nicht.
        val nichtsGeaendert = e is Ergebnis.BrauchtFrischePin || e is Ergebnis.Verweigert ||
            e is Ergebnis.BrauchtBestaetigung
        if (nichtsGeaendert) streichen(nr)
        return e
    }

    private fun streichen(nr: Long) {
        runCatching {
            val liste = umgebung.ablage.lesen().getOrThrow()
            umgebung.ablage.schreiben(liste.filterNot { it.nr == nr }).getOrThrow()
        }
    }

    // --- Anzeige ------------------------------------------------------------------------------------------------

    /** Die offenen Merker (nach Nummer); `failure` = Merker nicht lesbar. */
    fun offene(): Result<List<Fristanzeige>> = umgebung.ablage.lesen().map { liste ->
        val jetzt = zeit()
        liste.sortedBy { it.nr }.map { Fristanzeige(it.nr, it.ids, Fristzeit.restMs(it, jetzt), it.versuche) }
    }

    /** Der Umfang, für den Abbruch und Verlängerung des Merkers [nr] einen Nachweis brauchen (leer = unbekannt). */
    fun umfang(nr: Long): Set<KatalogId> = eintrag(nr)?.ids.orEmpty()

    /**
     * Der Auftrag, an den die Oberfläche den Nachweis für Abbruch/Verlängerung bindet
     * (`FrischePin.nachweis(umfang(nr), bindung(nr))`, nötig für den Einmal-Token bei fremdem Dienst, E-31).
     */
    fun bindung(nr: Long): Auftrag? = eintrag(nr)?.let { bindung(it) }

    private fun bindung(e: Fristeintrag): Auftrag? =
        e.ids.firstOrNull()?.let { Auftrag.Einzeln(it, an = false, herkunft = Herkunft.OBERFLAECHE) }

    private fun eintrag(nr: Long): Fristeintrag? =
        umgebung.ablage.lesen().getOrNull()?.firstOrNull { it.nr == nr }

    private fun zeit() = Fristzeit.Zeitpunkt(uhr.laufMs(), uhr.wandMs(), runCatching { umgebung.boot() }.getOrNull())

    /** Wann der Takt wieder schauen soll (ms ab jetzt): kleinste Restzeit, bei gescheiterter Rücknahme der Abstand. */
    fun naechsterTerminMs(): Long? = umgebung.ablage.lesen().getOrNull()?.let { liste ->
        val jetzt = zeit()
        liste.minOfOrNull { e ->
            val rest = Fristzeit.restMs(e, jetzt)
            if (rest == 0L && e.versuche > 0) WIEDERHOLUNG_MS else rest
        }
    }

    // --- Abbruch und Verlängerung (nur mit Nachweis) ------------------------------------------------------------

    /** Die Lockerung bleibt dauerhaft (Merker weg). Verlangt einen frischen Nachweis für [umfang]. */
    fun abbrechen(nr: Long, freigabe: Freigabe): Fristantwort =
        mitNachweis(nr, freigabe, "Frist abgebrochen, Lockerung bleibt") { null }

    /** Die Frist beginnt mit [frist] von jetzt neu. Verlangt einen frischen Nachweis für [umfang]. */
    fun verlaengern(nr: Long, frist: Frist, freigabe: Freigabe): Fristantwort {
        val z = zeit()
        val boot = z.boot
        return if (boot == null) {
            Fristantwort.Fehler("Neustartzähler nicht lesbar")
        } else {
            mitNachweis(nr, freigabe, "Frist verlängert auf ${frist.minuten} min") { e ->
                e.copy(fristMs = frist.ms, laufMs = z.laufMs, wandMs = z.wandMs, boot = boot, versuche = 0)
            }
        }
    }

    private fun mitNachweis(
        nr: Long,
        freigabe: Freigabe,
        text: String,
        neu: (Fristeintrag) -> Fristeintrag?,
    ): Fristantwort {
        val liste = umgebung.ablage.lesen().getOrNull()
        val e = liste?.firstOrNull { it.nr == nr }
        val n = freigabe.nachweis
        val vorgang = kennung.naechste()
        return when {
            liste == null -> Fristantwort.Fehler("Merker nicht lesbar")
            e == null -> Fristantwort.Unbekannt
            n == null || !frischePin.pruefen(n, e.ids, bindung(e)) -> brauchtPin(vorgang, e)
            // Kopfzeile vor der Wirkung; erst danach wird der Nachweis verbraucht (wie im Änderungspfad).
            log.kopf(vorgang, Herkunft.OBERFLAECHE, Vorgangsentscheidung.AUSFUEHREN.name, "$text: ${merkertext(e)}")
                .isFailure -> Fristantwort.Fehler("Protokoll nicht schreibbar")
            n == null || !frischePin.einloesen(n, e.ids, bindung(e)) -> brauchtPin(vorgang, e)
            else -> speichern(liste.mapNotNull { if (it.nr == nr) neu(it) else it })
        }
    }

    private fun brauchtPin(vorgang: Long, e: Fristeintrag): Fristantwort {
        log.kopf(
            vorgang,
            Herkunft.OBERFLAECHE,
            Vorgangsentscheidung.BRAUCHT_FRISCHE_PIN.name,
            "frischer Nachweis fehlt für ${e.ids.sorted()} (Frist Nr ${e.nr})",
        )
        return Fristantwort.BrauchtFrischePin(e.ids)
    }

    private fun speichern(liste: List<Fristeintrag>): Fristantwort {
        val geschrieben = umgebung.ablage.schreiben(liste)
        if (geschrieben.isSuccess && liste.isEmpty()) runCatching { umgebung.meldung.erfolg() }
        return geschrieben.fold(
            onSuccess = { Fristantwort.Erledigt },
            onFailure = { Fristantwort.Fehler("Merker nicht gespeichert") },
        )
    }

    // --- Ablösung durch eine unbefristete Lockerung -------------------------------------------------------------

    /**
     * Vom Änderungspfad nach jedem ausgeführten Richtlinien-Auftrag der Oberfläche aufgerufen: Was dieser Vorgang
     * **ohne Frist** gelockert hat, gehört nicht mehr zu einem älteren Merker (sonst würde der alte Merker die
     * bewusst gewollte Lockerung später doch zurücknehmen). Ein Fehler lässt den Merker stehen – die Rücknahme ist
     * die sichere Richtung.
     */
    fun unbefristetGelockert(auftrag: Auftrag, e: Ergebnis.Ausgefuehrt) {
        val gelockert = e.schritte
            .filter { !it.schritt.an && it.ergebnis !in NICHT_GELOCKERT }
            .mapTo(sortedSetOf()) { it.schritt.id }
        if (!eigenerAuftrag && auftrag.herkunft == Herkunft.OBERFLAECHE && gelockert.isNotEmpty()) {
            runCatching { ersetzen(gelockert) }
        }
    }

    private fun ersetzen(gelockert: Set<KatalogId>) {
        val liste = umgebung.ablage.lesen().getOrThrow()
        val neu = liste.mapNotNull { e ->
            val rest = e.ids - gelockert
            when {
                rest.size == e.ids.size -> e
                rest.isEmpty() -> null
                else -> e.copy(ids = rest)
            }
        }
        if (neu != liste) {
            umgebung.ablage.schreiben(neu).getOrThrow()
            log.kopf(
                kennung.naechste(),
                Herkunft.OBERFLAECHE,
                Vorgangsentscheidung.AUSFUEHREN.name,
                "Frist abgelöst durch Lockerung ohne Frist: ids ${gelockert.sorted()}",
            )
        }
    }

    // --- Rücknahme ----------------------------------------------------------------------------------------------

    /**
     * Nimmt alle **fälligen** Merker zurück (Takt, Boot, Wiederholung). Immer eine Verschärfung über den Pfad;
     * scheitert eine Rücknahme, bleibt ihr Merker (mit den noch offenen IDs) und die Gesundheit wird benachrichtigt.
     */
    fun zuruecknehmenFaellige(fakten: FaktenQuelle): Fristbericht {
        val jetzt = zeit()
        return abarbeiten(fakten) { Fristzeit.faellig(it, jetzt) }
    }

    /** Sofortige Rücknahme des Merkers [nr] (eine Verschärfung: kein Nachweis nötig). */
    fun jetztZuruecknehmen(nr: Long, fakten: FaktenQuelle): Fristbericht = abarbeiten(fakten) { it.nr == nr }

    private fun abarbeiten(fakten: FaktenQuelle, auswahl: (Fristeintrag) -> Boolean): Fristbericht {
        val bericht = runCatching {
            umgebung.ablage.lesen().fold(
                onSuccess = { liste -> zuruecknehmenAus(liste, fakten, auswahl) },
                onFailure = { Fristbericht(ausfall = "Fristmerker nicht lesbar") },
            )
        }.getOrElse { Fristbericht(ausfall = "Ausnahme ${it.javaClass.simpleName}") }
        melden(bericht)
        return bericht
    }

    private fun zuruecknehmenAus(
        liste: List<Fristeintrag>,
        fakten: FaktenQuelle,
        auswahl: (Fristeintrag) -> Boolean,
    ): Fristbericht {
        var bestand = liste
        val erledigt = mutableListOf<Long>()
        val fehler = mutableListOf<String>()
        var ausfall: String? = null
        for (e in liste.filter(auswahl).sortedBy { it.nr }) {
            runCatching {
                log.kopf(
                    kennung.naechste(),
                    Herkunft.REAKTION,
                    Vorgangsentscheidung.AUSFUEHREN.name,
                    "Frist abgelaufen, Rücknahme: ${merkertext(e)}, Versuch ${e.versuche + 1}",
                )
            }
            val stand = ruecknahme.zuruecknehmen(e, fakten)
            bestand = bestand.mapNotNull { if (it.nr == e.nr) (stand as? Ruecknahmestand.Offen)?.rest else it }
            if (stand is Ruecknahmestand.Offen) {
                fehler += "Nr ${e.nr}: ${stand.grund}"
                runCatching {
                    log.kopf(
                        kennung.naechste(),
                        Herkunft.REAKTION,
                        Vorgangsentscheidung.ABGEBROCHEN.name,
                        "Frist-Rücknahme offen: ${merkertext(stand.rest)}",
                    )
                }
            } else {
                erledigt += e.nr
            }
            // Nach jedem Merker speichern: ein Absturz mitten im Lauf verliert keine erledigte Rücknahme.
            if (umgebung.ablage.schreiben(bestand).isFailure) ausfall = "Fristmerker nicht gespeichert"
        }
        return Fristbericht(erledigt, bestand.size, fehler, ausfall)
    }

    private fun melden(b: Fristbericht) {
        runCatching {
            when {
                !b.ok -> umgebung.meldung.ausfall(ausfalltext(b))
                b.zurueckgenommen.isNotEmpty() && b.offen == 0 -> umgebung.meldung.erfolg()
            }
        }
    }

    private fun ausfalltext(b: Fristbericht): String =
        "Befristete Lockerung nicht zurückgenommen: " + (b.ausfall ?: b.fehler.joinToString("; "))

    // --- Protokolltexte (nur IDs und Fristen) -------------------------------------------------------------------

    private fun merkertext(e: Fristeintrag): String =
        "Nr ${e.nr}, ${e.fristMs / Frist.MS_JE_MINUTE} min, ids ${e.ids.sorted()}"

    private fun vormerkText(e: Fristeintrag): String = "Frist vorgemerkt: ${merkertext(e)}"

    private fun ablehnen(vorgang: Long, auftrag: Auftrag, grund: String): Ergebnis {
        val geschrieben = log.kopf(vorgang, auftrag.herkunft, Vorgangsentscheidung.VERWEIGERT.name, grund).isSuccess
        return Ergebnis.Verweigert(grund, protokollAusfall = !geschrieben)
    }

    private fun abgebrochen(vorgang: Long, auftrag: Auftrag, grund: String): Ergebnis {
        val geschrieben = log.kopf(vorgang, auftrag.herkunft, Vorgangsentscheidung.ABGEBROCHEN.name, grund).isSuccess
        return Ergebnis.Abgebrochen(grund, protokollAusfall = !geschrieben)
    }

    companion object {
        /** Höchstens so viele Merker gleichzeitig. */
        const val HOECHSTENS: Int = 32

        /** Abstand der Wiederholung einer gescheiterten Rücknahme. */
        const val WIEDERHOLUNG_MS: Long = 15L * Frist.MS_JE_MINUTE

        /** Schrittergebnisse ohne Lockerung (Setzen scheiterte bzw. wurde nicht versucht). */
        private val NICHT_GELOCKERT = setOf(Schrittergebnis.FEHLER, Schrittergebnis.NICHT_AUSGEFUEHRT)
    }
}
