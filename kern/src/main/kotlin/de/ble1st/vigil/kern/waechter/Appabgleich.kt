package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.ports.Appistleser
import de.ble1st.vigil.kern.ports.Appstand

/**
 * Was ein App-Abgleich ergab.
 *
 * @property ausfall Grund, wenn der Lauf **nicht** als Erfolg zählen darf (Ist nicht lesbar, Verschärfung
 *   gescheitert, Liste nicht schreibbar – W-07: ein Lesefehler ist nie „alles in Ordnung“); `null` = in Ordnung.
 */
data class Appabgleichsbericht(
    val geprueft: Int = 0,
    val verschaerft: Int = 0,
    val nachgezogen: Int = 0,
    val geschuetzt: Int = 0,
    val ausfall: String? = null,
) {
    val text: String
        get() = "Abgleich: $geprueft geprüft, $verschaerft erneut gesetzt, $nachgezogen nachgezogen" +
            if (geschuetzt > 0) ", $geschuetzt geschützt" else ""
}

/**
 * **App-Abgleich** (Pro-App-Menü Paket 2; läuft im Lauf der App-Prüfung – Dienststart, 6 h, Paket-Signale): liest
 * das **Ist** je Paket (pausiert, Recht verweigert, Mobilfunkdaten gesperrt, Browser gehärtet) über [Appistleser] und
 * vergleicht es mit dem Soll (`Appstand.pausiert`, `entzogen`, `mobildatenGesperrt`, `browserGehaertet`) und dem
 * Merker `Appstand.offen`. **Nur verschärfend – nie lockern:**
 *
 * * Soll verboten, Ist erlaubt (von Hand entpausiert, Recht neu erteilt, Vorgang halb gelaufen) ⇒ die Verschärfung
 *   wird über den einen Pfad **erneut gesetzt** ([verschaerfen], Herkunft Reaktion: Prüfstelle L3, Selbsttest,
 *   Protokoll wie sonst). Ein Paket, das L3 schützt, bleibt unberührt und zählt als „geschützt“.
 * * Ist strenger als das Soll **und** ein Merker steht (eine Verschärfung lief halb): das Soll wird **nachgezogen**.
 *   Ohne Merker bleibt eine fremde Verschärfung unberührt (es wird nichts gelockert, nichts übernommen).
 * * Freigaben, Vertrauen und zurückgegebene Rechte werden **nie** zurückgenommen oder erzwungen.
 *
 * Merker werden erst gelöscht, wenn das Ist den Zielzustand belegt. Fehler stehen im Bericht
 * ([Appabgleichsbericht.ausfall]) – der aufrufende Wächter meldet dann einen Ausfall statt Erfolg (W-07). Das
 * Protokoll bekommt nur Zähler und höchstens drei Paketnamen (keine Anzeigenamen); eine erneute Verschärfung ist
 * zusätzlich ein `SOLL_ABWEICHUNG` (keine neue Ereignisart).
 */
class AppAbgleich(
    private val ist: Appistleser,
    private val q: Appquellen,
    private val u: Waechterumgebung,
    private val verschaerfen: (Auftrag.Appauftrag) -> Ergebnis,
    private val waechter: Waechter = Waechter.APP_PRUEFUNG,
) {
    /** Eine Soll/Ist-Prüfung: [recht] = `null` bei Ausführen; [soll] und [ist] bedeuten „verboten“. */
    private class Pruefung(
        val paket: String,
        val regel: Appregel,
        val recht: String?,
        val soll: Boolean,
        val ist: Boolean?,
    ) {
        val schluessel: String get() = Appmerker.schluessel(paket, regel, recht)
        val sammel: String get() = Appmerker.schluessel(paket, regel)
    }

    /** [stand] ist der gepflegte, gebundene Stand dieses Laufs; [apps] die installierten Apps. */
    fun abgleichen(apps: List<App>, stand: Appstand): Appabgleichsbericht {
        if (apps.isEmpty()) return Appabgleichsbericht()
        val pruefungen = pruefungen(stand, apps.associateBy { it.paket })
        val lesefehler = pruefungen.filter { it.ist == null }
        val erneut = pruefungen.filter { it.soll && it.ist == false }
        val nachziehen = pruefungen.filter { !it.soll && it.ist == true && it.schluessel in stand.offen }
        val ausgang = erneut.groupBy { it.paket to it.regel }.mapValues { (_, liste) -> erneutSetzen(liste) }
        val gescheitert = ausgang.filterValues { it == Ausgang.GESCHEITERT }.keys.mapTo(sortedSetOf()) { it.first }
        val geschuetzt = ausgang.filterValues { it == Ausgang.GESCHUETZT }.keys.mapTo(sortedSetOf()) { it.first }
        // Ungelöstes bleibt vermerkt; was L3 schützt, lässt sich nie lösen und hält den Merker nicht fest.
        val blockiert = (lesefehler + erneut.filter { it.paket in gescheitert })
            .flatMap { listOf(it.schluessel, it.sammel) }.toSet()
        val loeschen = stand.offen - blockiert
        val geschrieben = (nachziehen.isEmpty() && loeschen.isEmpty()) || speichern(nachziehen, loeschen)
        val bericht = Appabgleichsbericht(
            geprueft = pruefungen.size,
            verschaerft = ausgang.count { it.value == Ausgang.OK },
            nachgezogen = nachziehen.size,
            geschuetzt = geschuetzt.size,
            ausfall = ausfall(lesefehler.size, gescheitert, geschrieben),
        )
        melden(bericht, gescheitert + geschuetzt)
        return bericht
    }

    /** Alle Soll- und Merker-Einträge der installierten Dritt-Apps mit Ist-Rücklesen. */
    private fun pruefungen(stand: Appstand, je: Map<String, App>): List<Pruefung> {
        val eigen = q.eigenesPaket
        val liste = mutableListOf<Pruefung>()
        // Die Mobilfunkdaten-Liste ist eine Liste für alle Pakete: einmal je Lauf lesen, nur wenn gebraucht.
        mobilliste = lazy { runCatching { ist.mobildatenListe() }.getOrNull() }
        stand.mobildatenGesperrt.filter { it in je && it != eigen }.forEach { p ->
            liste += Pruefung(p, Appregel.MOBILDATEN, null, soll = true, ist = mobilGesperrt(p))
        }
        stand.browserGehaertet.filter { it in je && it != eigen }.forEach { p ->
            liste += Pruefung(p, Appregel.BROWSER, null, soll = true, ist = gehaertet(p))
        }
        stand.pausiert.filter { it in je && it != eigen }.forEach { p ->
            liste += Pruefung(p, Appregel.AUSFUEHREN, null, soll = true, ist = pausiert(p))
        }
        // E-73: einer vertrauten App entzieht Vigil nichts – der Pfad lehnte es ohnehin ab.
        stand.entzogen.filter { (p, _) -> p in je && p != eigen && p !in stand.vertraut }.forEach { (p, rechte) ->
            rechte.sorted().forEach { r ->
                liste += Pruefung(p, Appregel.RECHT, r, soll = true, ist = verweigert(p, r))
            }
        }
        stand.offen.mapNotNull { Appmerker.lesen(it) }.filter { it.paket in je && it.paket != eigen }.forEach { m ->
            liste += merkerPruefungen(stand, je.getValue(m.paket), m)
        }
        return liste.distinctBy { it.schluessel }
    }

    private fun pausiert(paket: String): Boolean? = runCatching { ist.pausiert(paket) }.getOrNull()

    private var mobilliste: Lazy<Set<String>?> = lazyOf(null)

    private fun mobilGesperrt(paket: String): Boolean? = mobilliste.value?.let { paket in it }

    /** Hält der Browser das volle Profil? `null` = nicht lesbar (oder kein unterstützter Browser). */
    private fun gehaertet(paket: String): Boolean? =
        runCatching { ist.browserRestriktionen(paket) }.getOrNull()?.let { Browserhaertung.gehaertet(paket, it) }

    /** Steht **irgendein** Profilschlüssel (eine Härtung lief halb)? `null` = nicht lesbar. */
    private fun teilweiseGehaertet(paket: String): Boolean? =
        runCatching { ist.browserRestriktionen(paket) }.getOrNull()?.let { Browserhaertung.restVorhanden(paket, it) }

    private fun verweigert(paket: String, recht: String): Boolean? =
        runCatching { ist.rechtVerweigert(paket, recht) }.getOrNull()

    /** Prüfungen für einen Merker ohne Soll-Eintrag (die mit Soll-Eintrag stehen schon in der Liste). */
    private fun merkerPruefungen(stand: Appstand, app: App, m: Appmerker.Teile): List<Pruefung> = when {
        m.regel == Appregel.AUSFUEHREN && app.paket !in stand.pausiert ->
            listOf(Pruefung(app.paket, m.regel, null, soll = false, ist = pausiert(app.paket)))
        m.regel == Appregel.RECHT -> {
            val entzogen = stand.entzogen[app.paket].orEmpty()
            val rechte = m.parameter?.let { setOf(it) } ?: app.angefordert
            (rechte - entzogen).sorted().map { r ->
                Pruefung(app.paket, m.regel, r, soll = false, ist = verweigert(app.paket, r))
            }
        }
        m.regel == Appregel.MOBILDATEN && app.paket !in stand.mobildatenGesperrt ->
            listOf(Pruefung(app.paket, m.regel, null, soll = false, ist = mobilGesperrt(app.paket)))
        // Halb gelaufene Härtung: schon ein Profilschlüssel genügt zum Nachziehen ins Soll – der nächste Lauf setzt
        // dann das volle Profil (verschärfend), statt einen Rest stehen zu lassen.
        m.regel == Appregel.BROWSER && app.paket !in stand.browserGehaertet ->
            listOf(Pruefung(app.paket, m.regel, null, soll = false, ist = teilweiseGehaertet(app.paket)))
        else -> emptyList()
    }

    private enum class Ausgang { OK, GESCHUETZT, GESCHEITERT }

    /** Eine Verschärfung je Paket über den Pfad (Herkunft Reaktion); nie eine Lockerung. */
    private fun erneutSetzen(liste: List<Pruefung>): Ausgang {
        val paket = liste.first().paket
        val auftrag: Auftrag.Appauftrag = when (liste.first().regel) {
            Appregel.AUSFUEHREN -> Auftrag.Pakete(setOf(paket), pausieren = true, herkunft = Herkunft.REAKTION)
            Appregel.MOBILDATEN -> Auftrag.Mobildaten(paket, sperren = true, herkunft = Herkunft.REAKTION)
            Appregel.BROWSER -> Auftrag.Browser(paket, haerten = true, herkunft = Herkunft.REAKTION)
            else -> Auftrag.Rechte(paket, liste.mapNotNullTo(sortedSetOf()) { it.recht }, true, Herkunft.REAKTION)
        }
        return when (val e = runCatching { verschaerfen(auftrag) }.getOrNull()) {
            is Ergebnis.Ausgefuehrt -> if (e.abbruch == null && e.sollBestaetigt) Ausgang.OK else Ausgang.GESCHEITERT
            is Ergebnis.Verweigert ->
                if (Pruefcode.L3_KRITISCHES_PAKET in e.codes) Ausgang.GESCHUETZT else Ausgang.GESCHEITERT
            else -> Ausgang.GESCHEITERT
        }
    }

    /**
     * Nachziehen und Merker löschen in **einem** Lesen-Ändern-Schreiben; danach wird zurückgelesen – ein
     * Schreibfehler bleibt nicht unbemerkt (`false`).
     */
    private fun speichern(nachziehen: List<Pruefung>, loeschen: Set<String>): Boolean {
        val pausieren = nachziehen.filter { it.regel == Appregel.AUSFUEHREN }.mapTo(sortedSetOf()) { it.paket }
        val mobil = nachziehen.filter { it.regel == Appregel.MOBILDATEN }.mapTo(sortedSetOf()) { it.paket }
        val browser = nachziehen.filter { it.regel == Appregel.BROWSER }.mapTo(sortedSetOf()) { it.paket }
        val rechte = nachziehen.filter { it.regel == Appregel.RECHT }
            .groupBy({ it.paket }, { it.recht.orEmpty() }).mapValues { (_, r) -> r.toSortedSet() }
        runCatching {
            q.aendern { s ->
                val entzogen = (s.entzogen.keys + rechte.keys).associateWith { p ->
                    (s.entzogen[p].orEmpty() + rechte[p].orEmpty()).toSortedSet()
                }
                s.copy(
                    pausiert = s.pausiert + pausieren,
                    freigegeben = s.freigegeben - pausieren,
                    entzogen = entzogen,
                    mobildatenGesperrt = s.mobildatenGesperrt + mobil,
                    browserGehaertet = s.browserGehaertet + browser,
                    offen = s.offen - loeschen,
                )
            }
        }
        val neu = runCatching { q.stand() }.getOrNull() ?: return false
        return neu.offen.none { it in loeschen } && neu.pausiert.containsAll(pausieren) &&
            neu.mobildatenGesperrt.containsAll(mobil) && neu.browserGehaertet.containsAll(browser) &&
            rechte.all { (p, r) -> neu.entzogen[p].orEmpty().containsAll(r) }
    }

    private fun ausfall(lesefehler: Int, gescheitert: Set<String>, geschrieben: Boolean): String? {
        val teile = listOfNotNull(
            "Ist nicht lesbar ($lesefehler)".takeIf { lesefehler > 0 },
            "Verschärfung gescheitert (${namen(gescheitert)})".takeIf { gescheitert.isNotEmpty() },
            "App-Liste nicht schreibbar".takeIf { !geschrieben },
        )
        return teile.takeIf { it.isNotEmpty() }?.joinToString("; ")
    }

    /** Zustandszeile und Ereignis – nur Zähler und höchstens drei Paketnamen, nie Anzeigenamen. */
    private fun melden(b: Appabgleichsbericht, ungeloest: Set<String>) {
        if (b.verschaerft + b.nachgezogen + b.geschuetzt == 0) return
        val offen = if (ungeloest.isEmpty()) "" else " (offen: ${namen(ungeloest)})"
        u.zustand(waechter, b.text + offen)
        if (b.verschaerft > 0) {
            val nutzlast = mapOf(
                IDS to "Pro-App-Regeln",
                REPARATUR to "App-Zustand erneut gesetzt (${b.verschaerft})",
            )
            u.ereignis(Ereignis(Ereignisart.SOLL_ABWEICHUNG, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast))
        }
    }

    private fun namen(pakete: Set<String>): String =
        if (pakete.size <= MAX_NAMEN) pakete.sorted().joinToString() else "${pakete.size} Pakete"

    private companion object {
        const val MAX_NAMEN = 3
        const val REPARATUR = "reparatur"
    }
}
