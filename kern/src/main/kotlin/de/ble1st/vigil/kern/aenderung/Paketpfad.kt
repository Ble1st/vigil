package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.ports.Appablage
import de.ble1st.vigil.kern.ports.Appstand
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Paketgeraet
import de.ble1st.vigil.kern.ports.Protokoll
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle
import de.ble1st.vigil.kern.selbsttest.SelbsttestStand
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.kern.waechter.Appmerker
import de.ble1st.vigil.kern.waechter.Appregel
import de.ble1st.vigil.kern.waechter.Browserhaertung

/**
 * Die Ports für Aufträge an Apps (M4 Dl. 3): das Gerät (Pausieren, Rechte, Mobilfunkdaten, Browser-Härtung) und die
 * App-Listen.
 */
data class Paketumgebung(val geraet: Paketgeraet, val apps: Appablage) {
    companion object {
        /** Nicht verdrahtet: jede Wirkung scheitert ehrlich, die Listen sind leer und nicht schreibbar. */
        val KEINE: Paketumgebung = Paketumgebung(
            object : Paketgeraet {
                override fun pausieren(pakete: Set<String>, an: Boolean) = fehlt<Set<String>>()

                override fun pausiert(paket: String): Boolean? = null

                override fun rechte(paket: String, rechte: Set<String>?, entziehen: Boolean) = fehlt<Set<String>>()

                override fun mobildatenSchreiben(pakete: Set<String>) = fehlt<Set<String>>()

                override fun browserSchreiben(paket: String, werte: Map<String, Any>) = fehlt<Unit>()
            },
            object : Appablage {
                override fun lesen(): Appstand = Appstand()

                override fun schreiben(stand: Appstand): Result<Unit> = fehlt()
            },
        )

        private fun <T> fehlt(): Result<T> = Result.failure(IllegalStateException("Paketumgebung nicht verdrahtet"))
    }
}

/**
 * **Aufträge an Apps im einen Änderungspfad** ([Auftrag.Appauftrag], M4 Dl. 3) – aufgerufen nur von
 * [Aenderungen.ausfuehren], nachdem dort die Herkunft geprüft ist (nur Oberfläche lockert, Kachel nie, Abgleich und
 * Übernahme nie). Ablauf, jede Stufe kann ablehnen, dann ist nichts geändert:
 * 1. **Verschärfung** (Pausieren, Rechte entziehen): Selbsttest bestanden, dann Prüfstelle **L3** (`PaketeSperren`,
 *    unlesbare Fakten ⇒ `FAKTEN_UNLESBAR`) – Notfall-, Telefon-, Startbildschirm-, Tastatur-, Installer-Pakete und
 *    Vigil selbst nie. Vertrauen entziehen wirkt nicht am Gerät und braucht keine Prüfung.
 * 2. **Lockerung** (Freigeben, Rechte zurückgeben, Vertrauen): frischer Nachweis für genau diesen Auftrag –
 *    zuerst nur **geprüft**, nach der Kopfzeile eingelöst (eine Ablehnung oder ein Protokollausfall verbraucht ihn
 *    nicht; ohne eingelösten Nachweis keine Lockerung).
 * 3. **Kopfzeile** vor jeder Wirkung, dann Wirkung + Rücklesen (Pausieren) und die App-Listen, je Paket eine
 *    Schrittzeile. Ein Protokollausfall steht in [Ergebnis.protokollAusfall].
 *
 * **Merker** (Pro-App-Menü Paket 2): vor der Wirkung wird `Appstand.offen` je Paket/Regel vorgemerkt und nur
 * gelöscht, wenn das Rücklesen den Zielzustand belegt – nach FEHLER/ABWEICHUNG/UNLESBAR bleibt er stehen und der
 * Abgleich (`waechter/Appabgleich`) löst ihn auf, **nie** durch Lockern. Protokoll ohne Klartext: Kopfzeile ohne
 * Paketliste ab mehr als [MAX_NAMEN] Paketen, Rechte als Kurzname (`CAMERA`), keine Anzeigenamen.
 *
 * **Mobilfunkdaten** ([Auftrag.Mobildaten]) und **Browser-Härtung** ([Auftrag.Browser]) ersetzen bei Android jeweils
 * eine **ganze** Liste bzw. ein ganzes Bündel. Der Pfad liest deshalb zuerst den Ist-Stand, bildet Vereinigung bzw.
 * Differenz (Fremdwerte bleiben erhalten) und schreibt dann vollständig; ist der Ist-Stand nicht lesbar, schreibt er
 * **nichts** (FEHLER) – ein Schreiben ins Blaue könnte fremde Einträge löschen. Danach Rücklesen je Paket.
 */
internal class Paketpfad(
    protokoll: Protokoll,
    uhr: Uhr,
    private val frischePin: FrischePin,
    private val selbsttest: SelbsttestStand,
    private val u: Paketumgebung,
    private val kennung: Vorgangskennung = Vorgangskennung(uhr),
) {
    private val log = Pfadprotokoll(protokoll, uhr)

    fun ausfuehren(a: Auftrag.Appauftrag, freigabe: Freigabe, fakten: FaktenQuelle): Ergebnis {
        val vorgang = kennung.naechste()
        val ablehnung = vorpruefung(a, freigabe, fakten)
        val kopf = if (ablehnung == null) {
            log.kopf(vorgang, a.herkunft, Vorgangsentscheidung.AUSFUEHREN.name, beschreibung(a))
        } else {
            log.kopf(vorgang, a.herkunft, ablehnung.entscheidung.name, ablehnung.grund, ablehnung.codes)
        }
        return when {
            ablehnung != null -> ablehnung.ergebnis.mitProtokollausfall(kopf.isFailure)
            // W-09: Ein nicht schreibbares Protokoll blockiert nie eine **Verschärfung** (Pausieren, Rechte entziehen,
            // Vertrauen entziehen) – sie wirkt, der Ausfall steht im Ergebnis. Nur Lockerungen brauchen die Kopfzeile.
            kopf.isFailure && a.lockert -> Ergebnis.Abgebrochen("Protokoll nicht schreibbar", protokollAusfall = true)
            // Erst nach der Kopfzeile verbrauchen (bis hier nur geprüft); verfallen ⇒ keine Lockerung.
            a.lockert && freigabe.nachweis?.let { frischePin.einloesen(it, emptySet(), a) } != true -> {
                val fehlt = nachweisFehlt()
                log.kopf(vorgang, a.herkunft, fehlt.entscheidung.name, fehlt.grund)
                    .let { fehlt.ergebnis.mitProtokollausfall(it.isFailure) }
            }
            else -> wirken(vorgang, a).mitProtokollausfall(kopf.isFailure)
        }
    }

    /** Stufen 1 und 2 vor der Kopfzeile: die Ablehnung oder `null`, wenn der Auftrag ausgeführt werden darf. */
    private fun vorpruefung(a: Auftrag.Appauftrag, freigabe: Freigabe, fakten: FaktenQuelle): Ablehnung? = when {
        a.pakete.isEmpty() || a.pakete.any { it.isBlank() } -> Ablehnung("keine gültigen Pakete")
        a is Auftrag.Browser && !Browserhaertung.unterstuetzt(a.paket) ->
            Ablehnung("kein unterstützter Chromium-Browser: ${a.paket}")
        a.lockert -> nachweis(a, freigabe)
        a is Auftrag.Vertrauen -> null
        // E-73: einer vertrauten App entzieht Vigil nichts (auch keine Reaktion).
        a is Auftrag.Rechte && vertraut(a.paket) -> Ablehnung("vertraute App – Rechte bleiben (E-73): ${a.paket}")
        else -> verschaerfung(a, fakten)
    }

    /** Vertraut laut App-Liste; unlesbar ⇒ nicht vertraut (Verschärfen bleibt möglich). */
    private fun vertraut(paket: String): Boolean =
        runCatching { paket in u.apps.lesen().vertraut }.getOrDefault(false)

    /** Nur prüfen – eingelöst wird nach der Kopfzeile ([ausfuehren]). */
    private fun nachweis(a: Auftrag.Appauftrag, freigabe: Freigabe): Ablehnung? {
        val n = freigabe.nachweis
        return if (n != null && frischePin.pruefen(n, emptySet(), a)) null else nachweisFehlt()
    }

    private fun nachweisFehlt(): Ablehnung =
        Ablehnung(
            "frischer Nachweis fehlt",
            Ergebnis.BrauchtFrischePin(emptySet()),
            Vorgangsentscheidung.BRAUCHT_FRISCHE_PIN,
        )

    private fun verschaerfung(a: Auftrag.Appauftrag, fakten: FaktenQuelle): Ablehnung? {
        val bestanden = runCatching { selbsttest.bestanden() }.getOrDefault(false)
        val f = if (bestanden) runCatching { fakten.fakten() }.getOrNull() else null
        val urteil = f?.let { Pruefstelle.bewerten(Anfrage.PaketeSperren(a.pakete), it) }
        return when {
            !bestanden -> Ablehnung("Prüfstellen-Selbsttest nicht bestanden: keine Verschärfung an Apps")
            urteil == null -> Ablehnung("Fakten nicht lesbar", codes = listOf(Pruefcode.FAKTEN_UNLESBAR))
            urteil is Urteil.Erlaubt -> null
            // L3 kennt keine Rückfrage; käme eine, gälte sie ohne Dialog als Verweigerung.
            else -> Ablehnung("Prüfstelle verweigert", codes = urteil.codes, urteil = urteil)
        }
    }

    private fun wirken(vorgang: Long, a: Auftrag.Appauftrag): Ergebnis {
        val stand = runCatching { u.apps.lesen() }.getOrNull()
        entzogenVorher = stand?.entzogen.orEmpty()
        val vorgemerkt = merker(a)
        // Merker vor der Wirkung (nie halb gesetzt ohne Vermerk); scheitert das Schreiben, meldet der Pfad es unten.
        if (stand != null && vorgemerkt.isNotEmpty()) u.apps.schreiben(stand.copy(offen = stand.offen + vorgemerkt))
        val schritte = schritte(a)
        val ok = schritte.filter { it.second in WIRKSAM }.map { it.first }.toSet()
        val bestaetigt = bestaetigt(a, schritte)
        val gespeichert = stand != null && u.apps.schreiben(
            listen(stand, a, ok).let { it.copy(offen = it.offen + vorgemerkt - bestaetigt) },
        ).isSuccess
        val text = if (gespeichert) "" else "App-Liste nicht gespeichert"
        // Jede Schrittzeile wird versucht; ein Ausfall wird vermerkt, ändert aber nichts an der Wirkung.
        val zeilenOk = schritte.map { (paket, ergebnis) ->
            val abw = abweichendeSchluessel.remove(paket)?.let { " – abweichend: ${schluesselText(it)}" }
                ?: if (androidAbgelehnt.remove(paket)) " – von Android abgelehnt" else ""
            val mit = mitgegeben.remove(paket)?.takeIf { it.isNotEmpty() }
                ?.let { " – von Android mit zurückgegeben: ${rechteText(it)}" }.orEmpty()
            zeile(vorgang, a, Zeilenart.SCHRITT, ergebnis.name, "$paket ${wirkung(a)}$abw$mit${zusatz(text)}").isSuccess
        }.all { it }
        val fehler = schritte.firstOrNull { it.second == Schrittergebnis.FEHLER }?.first
        return Ergebnis.Ausgefuehrt(
            emptyList(),
            sollBestaetigt = gespeichert && ok.size == schritte.size,
            abbruch = fehler?.let { "Wirkung fehlgeschlagen: $it" } ?: text.ifEmpty { null },
            protokollAusfall = !zeilenOk,
        )
    }

    /** Wirkung und Rücklesen je Auftragsart: je Paket ein Schrittergebnis. */
    private fun schritte(a: Auftrag.Appauftrag): List<Pair<String, Schrittergebnis>> = when (a) {
        is Auftrag.Pakete -> pausieren(a)
        is Auftrag.Rechte -> rechte(a)
        is Auftrag.Vertrauen -> listOf(a.paket to Schrittergebnis.NUR_SOLL)
        is Auftrag.Mobildaten -> listOf(a.paket to mobildaten(a))
        is Auftrag.Browser -> listOf(a.paket to browser(a))
    }

    /** Die Merker-Schlüssel dieses Auftrags (Vertrauen wirkt nicht am Gerät: keiner). */
    private fun merker(a: Auftrag.Appauftrag): Set<String> = when (a) {
        is Auftrag.Pakete -> a.pakete.mapTo(sortedSetOf()) { Appmerker.schluessel(it, Appregel.AUSFUEHREN) }
        is Auftrag.Rechte ->
            a.rechte?.mapTo(sortedSetOf()) { Appmerker.schluessel(a.paket, Appregel.RECHT, it) }
                ?: sortedSetOf(Appmerker.schluessel(a.paket, Appregel.RECHT))
        is Auftrag.Vertrauen -> emptySet()
        is Auftrag.Mobildaten -> sortedSetOf(Appmerker.schluessel(a.paket, Appregel.MOBILDATEN))
        is Auftrag.Browser -> sortedSetOf(Appmerker.schluessel(a.paket, Appregel.BROWSER))
    }

    /** Merker, deren Zielzustand belegt ist: Schritt GESETZT (Rücklesen) bzw. NUR_SOLL. */
    private fun bestaetigt(a: Auftrag.Appauftrag, schritte: List<Pair<String, Schrittergebnis>>): Set<String> {
        val belegt = schritte.filter { it.second == Schrittergebnis.GESETZT || it.second == Schrittergebnis.NUR_SOLL }
        return when (a) {
            is Auftrag.Pakete -> belegt.mapTo(sortedSetOf()) { Appmerker.schluessel(it.first, Appregel.AUSFUEHREN) }
            // Gewählte Rechte: nur die, deren Rücklesen den Zielzustand belegt (Teilablehnung lässt den Rest stehen).
            is Auftrag.Rechte -> when {
                a.rechte != null -> belegteRechte[a.paket].orEmpty()
                    .mapTo(sortedSetOf()) { Appmerker.schluessel(a.paket, Appregel.RECHT, it) }
                belegt.isEmpty() -> emptySet()
                else -> merker(a)
            }
            is Auftrag.Vertrauen -> emptySet()
            is Auftrag.Mobildaten, is Auftrag.Browser -> if (belegt.isEmpty()) emptySet() else merker(a)
        }
    }

    private fun pausieren(a: Auftrag.Pakete): List<Pair<String, Schrittergebnis>> {
        val r = runCatching { u.geraet.pausieren(a.pakete, a.pausieren) }.getOrElse { Result.failure(it) }
        val nicht = r.getOrNull() ?: return a.pakete.sorted().map { it to Schrittergebnis.FEHLER }
        // Android lässt manche (System-)Pakete nicht pausieren (Rückgabe von `setPackagesSuspended`): FEHLER mit
        // klarer Schrittzeile statt eines stummen Fehlschlags.
        androidAbgelehnt += nicht
        return a.pakete.sorted().map { p ->
            val ist = runCatching { u.geraet.pausiert(p) }.getOrNull()
            p to when {
                p in nicht -> Schrittergebnis.FEHLER
                ist == a.pausieren -> Schrittergebnis.GESETZT
                ist == null -> Schrittergebnis.UNLESBAR
                else -> Schrittergebnis.ABWEICHUNG
            }
        }
    }

    /**
     * Rechte entziehen (`DENIED`) bzw. zurückgeben (`DEFAULT`). Bei **gewählten** Rechten wird jedes einzeln
     * zurückgelesen: Android darf einzelne Rechte ablehnen (`setPermissionGrantState` ⇒ `false`, z. B. nicht
     * angefordert), das Gerät meldet dann nur einen Teilerfolg. Ein gewähltes Recht, das nicht im Zielzustand steht,
     * macht den Schritt zur ABWEICHUNG (nie „GESETZT“ ohne Beleg), ein nicht lesbares zu UNLESBAR – der Merker des
     * Rechts bleibt dann stehen. Ohne Auswahl („alle gefährlichen“) bleibt der Teilerfolg des Geräts toleriert.
     */
    private fun rechte(a: Auftrag.Rechte): List<Pair<String, Schrittergebnis>> {
        val r = runCatching { u.geraet.rechte(a.paket, a.rechte, a.entziehen) }.getOrElse { Result.failure(it) }
        umgestellt[a.paket] = r.getOrNull().orEmpty()
        val gewaehlt = a.rechte
        if (r.isFailure || gewaehlt == null) {
            return listOf(a.paket to if (r.isSuccess) Schrittergebnis.GESETZT else Schrittergebnis.FEHLER)
        }
        val ist = gewaehlt.associateWith { recht ->
            runCatching { u.geraet.rechtVerweigert(a.paket, recht) }.getOrNull()
        }
        belegteRechte[a.paket] = ist.filterValues { it == a.entziehen }.keys
        if (!a.entziehen) mitgegeben[a.paket] = mitZurueckgegeben(a.paket, gewaehlt)
        return listOf(
            a.paket to when {
                ist.values.all { it == a.entziehen } -> Schrittergebnis.GESETZT
                ist.values.any { it != null && it != a.entziehen } -> Schrittergebnis.ABWEICHUNG
                else -> Schrittergebnis.UNLESBAR
            },
        )
    }

    /**
     * Mobilfunkdaten sperren bzw. freigeben: Liste lesen, Paket hinzufügen bzw. entfernen, **vollständig**
     * schreiben, zurücklesen. Andere Einträge der Liste bleiben (Vigil ist zwar der einzige Admin, aber ein älterer
     * Vorgang, ein Fremd-Eintrag aus `adb` oder ein Paket, das Android später ablehnt, gehen so nie verloren).
     * Meldet Android das Paket als **nicht** gesperrt (Rückgabe des Setzers), ist der Schritt eine ABWEICHUNG –
     * auch wenn die Liste es enthält.
     *
     * [Auftrag.Mobildaten.erneuern] (B-1, Neuinstallation): steht das Paket schon in der Liste, wird zuerst die Liste
     * **ohne** das Paket und danach **mit** ihm geschrieben – Android ordnet Paketnamen nur beim Schreiben einer UID
     * zu, ein unveränderter Eintrag erfasst die neue UID sonst nicht. Scheitert der erste Schreibvorgang, wird
     * trotzdem die volle Liste geschrieben (nie eine Lücke stehen lassen).
     */
    private fun mobildaten(a: Auftrag.Mobildaten): Schrittergebnis {
        val p = a.paket
        // Ohne gelesene Liste kein Schreiben (FEHLER): Android ersetzt die ganze Liste.
        val nicht = runCatching { u.geraet.mobildatenListe() }.getOrNull()?.let { alt ->
            val neu = (if (a.sperren) alt + p else alt - p).toSortedSet()
            if (a.sperren && a.erneuern && p in alt) runCatching { u.geraet.mobildatenSchreiben(neu - p) }
            runCatching { u.geraet.mobildatenSchreiben(neu) }.getOrElse { Result.failure(it) }.getOrNull()
        }
        val ist = if (nicht == null) null else runCatching { u.geraet.mobildatenListe() }.getOrNull()
        return when {
            nicht == null -> Schrittergebnis.FEHLER
            a.sperren && p in nicht -> Schrittergebnis.ABWEICHUNG
            ist == null -> Schrittergebnis.UNLESBAR
            (p in ist) == a.sperren -> Schrittergebnis.GESETZT
            else -> Schrittergebnis.ABWEICHUNG
        }
    }

    /**
     * Browser härten bzw. zurücknehmen: Bündel lesen, Profil darüberlegen bzw. dessen Schlüssel entfernen
     * (`Browserhaertung.haerten`/`zuruecknehmen`, fremde Schlüssel bleiben), vollständig schreiben, zurücklesen.
     * GESETZT nur, wenn **jeder** Profilschlüssel den Soll-Wert hat (Härten) bzw. keiner mehr steht (Zurücknehmen);
     * die abweichenden Schlüssel stehen in der Schrittzeile (Policy-Namen, kein Klartext des Nutzers).
     */
    private fun browser(a: Auftrag.Browser): Schrittergebnis {
        val p = a.paket
        val profil = Browserhaertung.profil(p)
        val alt = profil?.let { runCatching { u.geraet.browserRestriktionen(p) }.getOrNull() }
        if (profil == null || alt == null) return Schrittergebnis.FEHLER
        val neu = if (a.haerten) Browserhaertung.haerten(alt, profil) else Browserhaertung.zuruecknehmen(alt, profil)
        val r = runCatching { u.geraet.browserSchreiben(p, neu) }.getOrElse { Result.failure(it) }
        val ist = if (r.isSuccess) runCatching { u.geraet.browserRestriktionen(p) }.getOrNull() else null
        val abweichend = when {
            ist == null -> null
            a.haerten -> Browserhaertung.abweichungen(ist, profil)
            else -> profil.keys.filterTo(sortedSetOf()) { it in ist }
        }
        if (!abweichend.isNullOrEmpty()) abweichendeSchluessel[p] = abweichend
        return when {
            r.isFailure -> Schrittergebnis.FEHLER
            abweichend == null -> Schrittergebnis.UNLESBAR
            abweichend.isEmpty() -> Schrittergebnis.GESETZT
            else -> Schrittergebnis.ABWEICHUNG
        }
    }

    /**
     * **B-1 (Emulatortest 23.10.2026):** Android gibt beim Zurückgeben eines Rechts verbundene Rechte mit zurück –
     * `ACCESS_FINE_LOCATION` auf `DEFAULT` setzt auch `ACCESS_COARSE_LOCATION` auf `DEFAULT` (die Festlegung
     * `POLICY_FIXED` fällt weg). Vigils Liste „entzogen“ führte COARSE weiter als „von Vigil entzogen“. Jetzt werden
     * die übrigen entzogenen Rechte des Pakets nach dem Zurückgeben zurückgelesen: was nicht mehr verweigert ist
     * (`getPermissionGrantState ≠ DENIED`), gilt wie ein zurückgegebenes Recht (verlässt „entzogen“, steht in
     * „zurückgegeben“ – der Wächter #15 entzieht es nicht erneut). Nicht lesbar ⇒ bleibt stehen. Erteilt wird nie.
     */
    private fun mitZurueckgegeben(paket: String, gewaehlt: Set<String>): Set<String> =
        (entzogenVorher[paket].orEmpty() - gewaehlt).filterTo(sortedSetOf()) { recht ->
            runCatching { u.geraet.rechtVerweigert(paket, recht) }.getOrNull() == false
        }

    /** Die Liste „entzogen“ vor der Wirkung (für [mitZurueckgegeben]). */
    private var entzogenVorher: Map<String, Set<String>> = emptyMap()

    /** Rechte, die Android beim letzten Zurückgeben mit zurückgegeben hat ([mitZurueckgegeben]). */
    private val mitgegeben = mutableMapOf<String, Set<String>>()

    /** Profilschlüssel, die nach dem letzten [browser] nicht im Zielzustand stehen (für die Schrittzeile). */
    private val abweichendeSchluessel = mutableMapOf<String, Set<String>>()

    /** Pakete, die Android beim letzten [pausieren] abgelehnt hat (für die Schrittzeile). */
    private val androidAbgelehnt = mutableSetOf<String>()

    /** Die vom letzten [rechte] umgestellten Rechte (für die Liste „entzogen“). */
    private val umgestellt = mutableMapOf<String, Set<String>>()

    /** Gewählte Rechte, deren Rücklesen nach dem letzten [rechte] den Zielzustand belegt (Merker, Liste). */
    private val belegteRechte = mutableMapOf<String, Set<String>>()

    private fun listen(s: Appstand, a: Auftrag.Appauftrag, ok: Set<String>): Appstand = when (a) {
        is Auftrag.Pakete -> if (a.pausieren) {
            s.copy(pausiert = s.pausiert + ok, freigegeben = s.freigegeben - ok)
        } else {
            s.copy(pausiert = s.pausiert - ok, freigegeben = s.freigegeben + ok)
        }
        is Auftrag.Rechte -> {
            val alt = s.entzogen[a.paket].orEmpty()
            val geaendert = umgestellt.remove(a.paket).orEmpty()
            // Zurückgeben: nur was das Rücklesen als nicht mehr verweigert belegt, verlässt die Liste.
            val frei = belegteRechte.remove(a.paket).orEmpty() + mitgegeben[a.paket].orEmpty()
            val neu = if (a.entziehen) alt + geaendert else alt - geaendert - frei
            // Zurückgegeben merkt sich, was der Wächter #15 nicht wieder entziehen darf; ein Entzug hebt es auf.
            val zurueck = s.zurueckgegeben[a.paket].orEmpty()
            val zurueckNeu = if (a.entziehen) zurueck - geaendert else zurueck + ((geaendert + frei) intersect alt)
            s.copy(
                entzogen = s.entzogen.mitEintrag(a.paket, neu),
                zurueckgegeben = s.zurueckgegeben.mitEintrag(a.paket, zurueckNeu),
            )
        }
        is Auftrag.Vertrauen ->
            s.copy(vertraut = if (a.vertraut) s.vertraut + a.paket else s.vertraut - a.paket)
        is Auftrag.Mobildaten -> s.copy(
            mobildatenGesperrt = if (a.sperren) s.mobildatenGesperrt + ok else s.mobildatenGesperrt - ok,
        )
        is Auftrag.Browser -> s.copy(
            browserGehaertet = if (a.haerten) s.browserGehaertet + ok else s.browserGehaertet - ok,
        )
    }

    /** [paket] → [rechte] ersetzen; leer ⇒ Eintrag weg (keine leeren Listen in `apps.json`). */
    private fun Map<String, Set<String>>.mitEintrag(paket: String, rechte: Set<String>): Map<String, Set<String>> =
        (this - paket) + (if (rechte.isEmpty()) emptyMap() else mapOf(paket to rechte))

    /** Schrittzeile: „an“ = verschärfend (Pausieren, Entziehen), „aus“ = Lockerung – wie bei Katalog-IDs. */
    private fun zeile(vorgang: Long, a: Auftrag.Appauftrag, art: Zeilenart, ergebnis: String, text: String) =
        log.schreiben(
            log.zeile(vorgang, a.herkunft, art, ergebnis, text, an = (!a.lockert).takeIf { art == Zeilenart.SCHRITT }),
        )

    /** Ablehnung vor jeder Wirkung (genau eine Kopfzeile). */
    private class Ablehnung(
        val grund: String,
        val ergebnis: Ergebnis,
        val entscheidung: Vorgangsentscheidung,
        val codes: List<Pruefcode> = emptyList(),
    ) {
        constructor(grund: String, codes: List<Pruefcode> = emptyList(), urteil: Urteil? = null) :
            this(grund, Ergebnis.Verweigert(grund, codes, urteil), Vorgangsentscheidung.VERWEIGERT, codes)
    }

    companion object {
        private val WIRKSAM = setOf(Schrittergebnis.GESETZT, Schrittergebnis.NUR_SOLL, Schrittergebnis.UNLESBAR)

        private fun zusatz(text: String) = if (text.isEmpty()) "" else " – $text"

        /** Höchstens so viele Namen (Pakete, Rechte) stehen im Protokoll; mehr werden nur gezählt. */
        const val MAX_NAMEN: Int = 3

        fun wirkung(a: Auftrag.Appauftrag): String = when (a) {
            is Auftrag.Pakete -> if (a.pausieren) "pausieren" else "freigeben"
            is Auftrag.Rechte -> (if (a.entziehen) "Rechte entziehen" else "Rechte zurückgeben") +
                (a.rechte?.let { " ${rechteText(it)}" } ?: " (alle gefährlichen)")
            is Auftrag.Vertrauen -> if (a.vertraut) "vertrauen" else "Vertrauen entziehen"
            is Auftrag.Mobildaten -> mobilText(a)
            is Auftrag.Browser -> if (a.haerten) "Browser härten" else "Browser-Härtung zurücknehmen"
        }

        /** B-1: das Neuschreiben nach einer Neuinstallation steht als solches im Protokoll. */
        private fun mobilText(a: Auftrag.Mobildaten): String = when {
            !a.sperren -> "Mobilfunkdaten freigeben"
            a.erneuern -> "Mobilfunkdaten sperren (neu installiert)"
            else -> "Mobilfunkdaten sperren"
        }

        /** Policy-Namen (kein Geheimnis); ab mehr als [MAX_NAMEN] nur die Anzahl. */
        private fun schluesselText(schluessel: Set<String>): String =
            if (schluessel.size <= MAX_NAMEN) schluessel.sorted().toString() else "(${schluessel.size} Schlüssel)"

        /** Kurznamen (`CAMERA`), nie die langen Android-Namen; ab mehr als [MAX_NAMEN] nur die Anzahl. */
        private fun rechteText(rechte: Set<String>): String =
            if (rechte.size <= MAX_NAMEN) {
                rechte.map { it.substringAfterLast('.') }.sorted().toString()
            } else {
                "(${rechte.size} Rechte)"
            }

        /** Paketnamen sind erlaubt (kein Geheimnis), aber nie Anzeigenamen und nie lange Listen. */
        fun beschreibung(a: Auftrag.Appauftrag): String {
            val pakete = if (a.pakete.size <= MAX_NAMEN) a.pakete.sorted().toString() else "(${a.pakete.size} Pakete)"
            return "Apps $pakete: ${wirkung(a)}"
        }

        /** Herkünfte, die Apps verschärfen dürfen (Lockerung nur [Herkunft.OBERFLAECHE]). */
        val HERKUENFTE: Set<Herkunft> = setOf(Herkunft.OBERFLAECHE, Herkunft.REAKTION)
    }
}
