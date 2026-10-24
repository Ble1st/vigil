package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.automatik.Besitzablage
import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.automatik.Laufzeitgeraet
import de.ble1st.vigil.kern.automatik.Mikrofonsperre
import de.ble1st.vigil.kern.automatik.Sperrautomaten
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Geraet
import de.ble1st.vigil.kern.ports.Protokoll
import de.ble1st.vigil.kern.ports.SollSpeicher
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle
import de.ble1st.vigil.kern.pruefstelle.Relevanz
import de.ble1st.vigil.kern.selbsttest.SelbsttestStand

/**
 * Die Ports der Laufzeitwirkungen (M5): Restriktionen ohne Katalog-ID und die Besitzlisten; [gezaehlt] zählt jede
 * erfolgreiche Wirkung ohne Protokollzeile (E-77, Schlüssel [Laufzeitpfad.zaehlschluessel]).
 */
data class Laufzeitumgebung(
    val geraet: Laufzeitgeraet,
    val besitz: Besitzablage,
    val gezaehlt: (String) -> Unit = {},
) {
    companion object {
        /** Ohne Automaten (Tests, die sie nicht brauchen): jeder Laufzeit-Auftrag bricht ab. */
        val KEINE: Laufzeitumgebung = Laufzeitumgebung(
            object : Laufzeitgeraet {
                override fun ist(restriktion: String): Boolean? = null

                override fun setzen(restriktion: String, an: Boolean): Result<Unit> = fehlt()

                override fun katalogId(restriktion: String): KatalogId? = null
            },
            object : Besitzablage {
                override fun liste(besitzer: String): Result<Set<String>> = fehlt()

                override fun ersetzen(besitzer: String, eintraege: Set<String>): Result<Unit> = fehlt()
            },
        )

        private fun <T> fehlt(): Result<T> = Result.failure(IllegalStateException("keine Laufzeitumgebung"))
    }
}

/**
 * **Laufzeitwirkungen der Automaten im einen Änderungspfad** (M5 Dl. 1, Plan §2.6 „Ausnahmen, die keine sind“,
 * Warden WD-04): USB-Auto-Sperre (#25) und Diebstahl-Sperre (#29) setzen beim Sperren Ziele – Katalog-IDs
 * (`usb_file_transfer`, `usb_data_signaling`) oder Nutzerrestriktionen ohne Katalog-ID – und nehmen beim Entsperren
 * **nur ihr Eigenes** zurück. **Der Soll ändert sich nie.**
 *
 * Regeln:
 * * **Verschärfen** ([Auftrag.Laufzeit.an]): Selbsttest bestanden; für aussperr-relevante Katalog-IDs Prüfstelle
 *   (Anfrage `Reaktion`, ohne Dialog – eine Rückfrage gilt als Verweigerung). Gesetzt und **in die Besitzliste
 *   eingetragen** wird nur, was weder im Soll steht (auch nicht über seine Katalog-ID, E-65) noch schon gesetzt ist;
 *   die Besitzliste ist geschrieben, **bevor** das Gerät angefasst wird (stirbt der Prozess dazwischen, nimmt das
 *   Entsperren höchstens etwas nie Gesetztes wirkungslos zurück).
 * * **Lockern** (`an = false`): Herkunft REAKTION lockert **nur Ziele aus der eigenen Besitzliste**; jedes andere
 *   Ziel ⇒ `VERWEIGERT` – ohne Prüfcode, wie jede Herkunfts-Lockerung im Pfad seit M1 („REAKTION schwächt nie ab“;
 *   die 19 Codes kennen keinen dafür, L9 ist mit E-22 entfallen). Steht ein eigenes Ziel inzwischen im Soll, wird
 *   nur der Besitz abgegeben, die Wirkung bleibt (Warden `besitzAbgeben`). Aus der Besitzliste fällt ein Ziel erst
 *   **nach** dem erfolgreichen Zurücknehmen.
 * * **Protokoll:** Ablehnungen und Fehler schreiben eine Kopfzeile; ein erfolgreiches Setzen/Zurücknehmen nicht – es
 *   läuft bei jedem Sperren und Entsperren und würde das Protokoll verdrängen (Warden-Lehre
 *   `LockscreenLockdownManager`; die Zustandswechsel selbst werden nur gezählt, E-63). Erfolge werden stattdessen
 *   **gezählt** (E-77, [Laufzeitumgebung.gezaehlt] → Wochenbericht).
 * * **Ausnahme zu E-29 (E-94, die zweite neben dem Kiosk-Ausstieg):** Laufzeitwirkungen hängen **nicht** an einem
 *   schreibbaren Protokoll – Verschärfen und Zurücknehmen laufen auch dann, sonst bliebe z. B. die WLAN-Konfiguration
 *   nach dem Entsperren gesperrt. Die Fehler-/Ablehnungszeile wird versucht und scheitert still (nur im Ergebnis als
 *   [Ergebnis.protokollAusfall] vermerkt, nie als Abbruch); der Soll ändert sich nie, die Besitzliste bleibt
 *   konsistent.
 * * **Sonderfall Netzweg** (#40, Plan §2.6, Besitzer [Besitzer.NETZWEG]): hier nennt die Besitzliste **Soll-IDs**,
 *   deren Laufzeitwirkung ausgesetzt ist – nur [NETZWEG_AUSSETZBAR] (`wifi_state`). `an = false` setzt aus (Liste
 *   **vor** der Wirkung, Soll bleibt; eine Lockerung der Wirkung braucht keine Prüfstelle – Grundregel „Lockerung ⇒
 *   erlaubt“), `an = true` macht wieder wirksam (nur Eigenes; ist die ID noch im Soll: Selbsttest + Prüfstelle wie der
 *   Abgleich, fail-closed – L5 ohne Mobilfunkweg ⇒ bleibt ausgesetzt). Jede tatsächliche Änderung schreibt eine Zeile.
 */
class Laufzeitpfad(
    private val geraet: Geraet,
    private val soll: SollSpeicher,
    protokoll: Protokoll,
    uhr: Uhr,
    private val selbsttest: SelbsttestStand,
    private val u: Laufzeitumgebung,
    private val kennung: Vorgangskennung = Vorgangskennung(uhr),
) {
    private val log = Pfadprotokoll(protokoll, uhr)

    fun ausfuehren(a: Auftrag.Laufzeit, fakten: FaktenQuelle): Ergebnis {
        val vorgang = kennung.naechste()
        val besitz = runCatching { u.besitz.liste(a.besitzer).getOrThrow() }.getOrNull()
        val sollIds = runCatching { soll.lesen().ids }.getOrNull()
        return when {
            besitz == null -> ablehnen(vorgang, a, Ergebnis.Abgebrochen("Besitzliste nicht lesbar"))
            sollIds == null -> ablehnen(vorgang, a, Ergebnis.Abgebrochen("Soll nicht lesbar"))
            a.ziele.isEmpty() -> Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = true)
            a.besitzer == Besitzer.NETZWEG -> netzweg(vorgang, a, besitz, sollIds, fakten)
            a.an -> setzen(vorgang, a, besitz, sollIds, fakten)
            else -> zuruecknehmen(vorgang, a, besitz, sollIds)
        }
    }

    /**
     * **Hängende Reste bereinigen** (Core-M6, 18.10.2026, Release 1.0.2): Die Netzweg-Freigabe beim Herunterfahren
     * („SIM nicht bereit“) nahm `no_change_wifi_state` und `no_config_mobile_networks` zurück; die Policy-Engine
     * führte sie danach als „von niemandem gesetzt“, der Nutzerdienst hatte sie über den Neustart hinweg weiter
     * wirksam – WLAN ließ sich nicht einschalten, die Mobilfunk-Einstellungen nicht öffnen.
     *
     * Bereinigt wird nur, was **alle** Bedingungen erfüllt: eine von Vigils eigenen Laufzeit-Restriktionen
     * ([RESTE_KANDIDATEN]), am Gerät wirksam, von Vigil nicht (mehr) gesetzt, in **keiner** Besitzliste und weder
     * selbst noch über ihre Katalog-ID im Soll. Auffrischen = einmal setzen und aufheben; es wirkt nur auf den
     * Device-Policy-Anteil, eine Basis-Restriktion des Systems bleibt (dann „nicht bereinigt“). Unlesbar ⇒ nichts
     * anfassen. Eine Zeile nur, wenn es Reste gab.
     */
    fun resteBereinigen(): String {
        val kandidaten = runCatching { u.geraet.nichtEigenWirksam() }.getOrNull()?.intersect(RESTE_KANDIDATEN)
        val besitz = runCatching { Besitzer.ALLE.flatMap { u.besitz.liste(it).getOrThrow() }.toSet() }.getOrNull()
        val sollIds = runCatching { soll.lesen().ids }.getOrNull()
        val reste = if (besitz == null || sollIds == null) {
            null
        } else {
            kandidaten?.filter { z -> z !in besitz && id(z)?.let { it in sollIds } != true }?.toSortedSet()
        }
        return when {
            kandidaten == null -> "Restriktions-Reste: nicht lesbar"
            kandidaten.isEmpty() -> "Restriktions-Reste: keine"
            besitz == null -> "Restriktions-Reste: Besitzlisten nicht lesbar"
            sollIds == null -> "Restriktions-Reste: Soll nicht lesbar"
            reste.isNullOrEmpty() -> "Restriktions-Reste: keine"
            else -> auffrischen(reste)
        }
    }

    private fun auffrischen(reste: Set<String>): String {
        val bereinigt = reste.filter { z ->
            runCatching { u.geraet.auffrischen(z) }.getOrElse { Result.failure(it) }.isSuccess && ist(z) == false
        }
        val offen = reste - bereinigt.toSet()
        val text = "Restriktions-Reste (am Gerät wirksam, von Vigil nicht gesetzt, in keiner Besitzliste): " +
            "bereinigt ${bereinigt.sorted()}" + if (offen.isEmpty()) "" else ", nicht bereinigt ${offen.sorted()}"
        vorgangszeile(kennung.naechste(), if (offen.isEmpty()) "AUSGEFUEHRT" else "TEILWEISE", text)
        return text
    }

    private fun setzen(
        vorgang: Long,
        a: Auftrag.Laufzeit,
        besitz: Set<String>,
        sollIds: Set<KatalogId>,
        fakten: FaktenQuelle,
    ): Ergebnis {
        val bestanden = runCatching { selbsttest.bestanden() }.getOrDefault(false)
        // Nur, was nicht im Soll steht und nicht schon gesetzt ist; unlesbar ⇒ nicht anfassen (nicht „eigen“).
        val neu = if (bestanden) {
            a.ziele.filter { z -> id(z)?.let { it !in sollIds } ?: true }.filter { z -> ist(z) == false }.toSortedSet()
        } else {
            sortedSetOf()
        }
        val pruefung = if (neu.isEmpty()) null else pruefstelle(neu, fakten, a.besitzer)
        return when {
            !bestanden -> ablehnen(vorgang, a, Ergebnis.Verweigert("Prüfstellen-Selbsttest nicht bestanden"))
            neu.isEmpty() -> Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = true)
            pruefung != null -> ablehnen(vorgang, a, pruefung)
            u.besitz.ersetzen(a.besitzer, besitz + neu).isFailure ->
                ablehnen(vorgang, a, Ergebnis.Abgebrochen("Besitzliste nicht schreibbar – nichts gesetzt"))
            else -> ergebnis(vorgang, a, neu.filter { z -> wirken(z, true) != Schrittergebnis.GESETZT })
        }
    }

    private fun zuruecknehmen(
        vorgang: Long,
        a: Auftrag.Laufzeit,
        besitz: Set<String>,
        sollIds: Set<KatalogId>,
    ): Ergebnis {
        val fremd = a.ziele - besitz
        if (fremd.isNotEmpty()) {
            val grund = "REAKTION lockert nur Eigenes (Besitzliste ${a.besitzer}): ${fremd.sorted()} nicht"
            return ablehnen(vorgang, a, Ergebnis.Verweigert(grund))
        }
        val erledigt = a.ziele.filter { z ->
            // Soll gewinnt: Besitz abgeben, Wirkung bleibt.
            id(z)?.let { it in sollIds } == true || wirken(z, false) == Schrittergebnis.GESETZT
        }.toSet()
        val gespeichert = u.besitz.ersetzen(a.besitzer, besitz - erledigt).isSuccess
        val fehler = (a.ziele - erledigt).toList() + if (gespeichert) emptyList() else listOf("Besitzliste")
        return ergebnis(vorgang, a, fehler)
    }

    /** #40: Soll-IDs aussetzen bzw. wieder wirksam machen (siehe Klassenbeschreibung). */
    private fun netzweg(
        vorgang: Long,
        a: Auftrag.Laufzeit,
        besitz: Set<String>,
        sollIds: Set<KatalogId>,
        fakten: FaktenQuelle,
    ): Ergebnis {
        val fremd = a.ziele - NETZWEG_AUSSETZBAR.map { it.wert }.toSet()
        return when {
            fremd.isNotEmpty() ->
                ablehnen(vorgang, a, Ergebnis.Verweigert("Netzweg setzt nur wifi_state aus: ${fremd.sorted()} nicht"))
            !a.an -> aussetzen(vorgang, a, besitz, sollIds)
            else -> wiederWirksam(vorgang, a, besitz, sollIds, fakten)
        }
    }

    private fun aussetzen(vorgang: Long, a: Auftrag.Laufzeit, besitz: Set<String>, sollIds: Set<KatalogId>): Ergebnis {
        // Nur Soll-IDs; in die Liste **vor** der Wirkung. Gelockert wird, was am Gerät noch wirkt (unlesbar ⇒
        // versuchen: Lockerung zur Erreichbarkeit). Scheitert es, bleibt die ID in der Liste – der nächste Eingang
        // versucht es erneut.
        val kandidaten = a.ziele.filter { z -> KatalogId(z) in sollIds }.toSortedSet()
        val vermerkt = besitz.containsAll(kandidaten) || u.besitz.ersetzen(a.besitzer, besitz + kandidaten).isSuccess
        return when {
            kandidaten.isEmpty() -> Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = true)
            !vermerkt -> ablehnen(vorgang, a, Ergebnis.Abgebrochen("Besitzliste nicht schreibbar – nichts ausgesetzt"))
            else -> {
                val wirkt = kandidaten.filter { z -> ist(z) != false }
                val fehler = wirkt.filter { z -> wirken(z, false) != Schrittergebnis.GESETZT }
                netzwegZeile(vorgang, a, (wirkt - fehler.toSet()).toSet(), fehler, "ausgesetzt (Soll bleibt)")
            }
        }
    }

    private fun wiederWirksam(
        vorgang: Long,
        a: Auftrag.Laufzeit,
        besitz: Set<String>,
        sollIds: Set<KatalogId>,
        fakten: FaktenQuelle,
    ): Ergebnis {
        val fremd = a.ziele - besitz
        val imSoll = a.ziele.filter { KatalogId(it) in sollIds }.toSortedSet()
        val bestanden = runCatching { selbsttest.bestanden() }.getOrDefault(false)
        val ablehnung = when {
            fremd.isNotEmpty() -> Ergebnis.Verweigert("Netzweg: ${fremd.sorted()} nicht ausgesetzt")
            imSoll.isEmpty() -> null
            !bestanden -> Ergebnis.Verweigert("Prüfstellen-Selbsttest nicht bestanden")
            else -> abgleichPruefen(imSoll, fakten)
        }
        if (ablehnung != null) return ablehnen(vorgang, a, ablehnung)
        val wirksam = imSoll.filter { z -> ist(z) == true || wirken(z, true) == Schrittergebnis.GESETZT }.toSet()
        val erledigt = (a.ziele - imSoll) + wirksam
        val gespeichert = u.besitz.ersetzen(a.besitzer, besitz - erledigt).isSuccess
        val fehler = (imSoll - wirksam).toList() + if (gespeichert) emptyList() else listOf("Besitzliste")
        return netzwegZeile(vorgang, a, wirksam, fehler, "wieder wirksam")
    }

    /** Wie der Soll-Abgleich (E-24): nur fail-closed-Regeln, hier vor allem L5 mit frischen Fakten. */
    private fun abgleichPruefen(ids: Set<String>, fakten: FaktenQuelle): Ergebnis? {
        val f = runCatching { fakten.fakten() }.getOrNull()
            ?: return Ergebnis.Verweigert("Fakten nicht lesbar", listOf(Pruefcode.FAKTEN_UNLESBAR))
        val neu = ids.map(::KatalogId).toSet()
        val urteil = Pruefstelle.bewerten(Anfrage.Abgleich(Aenderung(f.katalogAktiv, f.katalogAktiv + neu)), f)
        return if (urteil is Urteil.Erlaubt) {
            null
        } else {
            Ergebnis.Verweigert("Prüfstelle verweigert", urteil.codes, urteil)
        }
    }

    /** Netzweg: jede tatsächliche Änderung eine Zeile (Plan §2.6), Fehler als Teilabbruch. */
    private fun netzwegZeile(
        vorgang: Long,
        a: Auftrag.Laufzeit,
        erfolg: Set<String>,
        fehler: List<String>,
        was: String,
    ): Ergebnis {
        val geschrieben = erfolg.isEmpty() ||
            vorgangszeile(vorgang, Vorgangsentscheidung.AUSFUEHREN.name, "Netzweg: ${erfolg.sorted()} $was")
        return ergebnis(vorgang, a, fehler).mitProtokollausfall(!geschrieben)
    }

    /** Fehler ⇒ eine Zeile (Teilabbruch); Erfolg ⇒ keine (siehe Klassenbeschreibung). */
    private fun ergebnis(vorgang: Long, a: Auftrag.Laufzeit, fehler: List<String>): Ergebnis {
        if (fehler.isEmpty()) {
            // E-77: Erfolg ohne Protokollzeile, nur gezählt (Wochenbericht).
            runCatching { u.gezaehlt(zaehlschluessel(a)) }
            return Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = true)
        }
        val text = "${beschreibung(a)}: nicht wirksam ${fehler.sorted()}"
        val geschrieben = vorgangszeile(vorgang, Vorgangsentscheidung.AUSFUEHREN.name, text)
        return Ergebnis.Ausgefuehrt(
            emptyList(),
            sollBestaetigt = false,
            abbruch = "nicht wirksam: ${fehler.sorted()}",
            protokollAusfall = !geschrieben,
        )
    }

    /**
     * Aussperr-relevante Katalog-IDs (`usb_data_signaling`: L1-ADB) prüft die Prüfstelle wie eine Reaktion (ohne
     * Dialog, Rückfrage = Verweigerung). **E-78:** Die USB-Auto-Sperre setzt `usb_data_signaling` nur mit der Option
     * „Datenleitung kappen“, deren Einschalten Bestätigungswort **und** PIN verlangt hat (Seite Automatik) – zur
     * Laufzeit prüft die Prüfstelle für diesen Besitzer daher nur fail-closed wie der Abgleich (unlesbare Fakten ⇒
     * keine Wirkung).
     */
    private fun pruefstelle(neu: Set<String>, fakten: FaktenQuelle, besitzer: String): Ergebnis? {
        val ids = neu.mapNotNull { katalogZiel(it) }.filter { Relevanz.istRelevant(it) }.toSet()
        val f = if (ids.isEmpty()) null else runCatching { fakten.fakten() }.getOrNull()
        val urteil = f?.let {
            val aenderung = Aenderung(it.katalogAktiv, it.katalogAktiv + ids)
            // M6: die Kiosk-Restriktionen hat die Prüfstelle L2 (KioskScharf, inkl. L1-Trio) beim Einschalten schon
            // beurteilt; zur Laufzeit wie der Abgleich nur fail-closed (unlesbar bzw. ohne Ausstieg ⇒ keine Wirkung).
            val anfrage = if (besitzer == Besitzer.USB_AUTOSPERRE || besitzer == Besitzer.KIOSK) {
                Anfrage.Abgleich(aenderung)
            } else {
                Anfrage.Reaktion(aenderung)
            }
            Pruefstelle.bewerten(anfrage, it)
        }
        return when {
            ids.isEmpty() || urteil is Urteil.Erlaubt -> null
            urteil == null -> Ergebnis.Verweigert("Fakten nicht lesbar", listOf(Pruefcode.FAKTEN_UNLESBAR))
            else -> Ergebnis.Verweigert("Prüfstelle verweigert (ohne Dialog)", urteil.codes, urteil)
        }
    }

    /** Setzen und rücklesen. */
    private fun wirken(z: String, an: Boolean): Schrittergebnis {
        val katalog = katalogZiel(z)
        val gesetzt = runCatching {
            if (katalog != null) geraet.setzen(katalog, an) else u.geraet.setzen(z, an)
        }.getOrElse { Result.failure(it) }
        if (gesetzt.isFailure) return Schrittergebnis.FEHLER
        return when (ist(z)) {
            an -> Schrittergebnis.GESETZT
            null -> Schrittergebnis.UNLESBAR
            else -> Schrittergebnis.ABWEICHUNG
        }
    }

    private fun ist(z: String): Boolean? = runCatching {
        val katalog = katalogZiel(z)
        if (katalog != null) geraet.ist(katalog) else u.geraet.ist(z)
    }.getOrNull()

    /** Das Ziel ist selbst eine Katalog-ID (dann wirkt es über deren Maßnahme), sonst `null` (Restriktion). */
    private fun katalogZiel(z: String): KatalogId? = Katalog.ids.firstOrNull { it.wert == z }

    /**
     * Katalog-ID, deren Soll für ein Ziel gilt: das Ziel selbst oder die ID, die die Restriktion als Richtlinie setzt
     * (E-65, `no_config_location` → `location_enforce`). Nur für die Soll-Prüfung – gesetzt wird immer das Ziel selbst.
     */
    private fun id(z: String): KatalogId? = katalogZiel(z) ?: runCatching { u.geraet.katalogId(z) }.getOrNull()

    /** Ablehnung: eine Kopfzeile, versucht (E-94: scheitert sie, ändert das die Ablehnung nie – nur vermerkt). */
    private fun ablehnen(vorgang: Long, a: Auftrag.Laufzeit, e: Ergebnis): Ergebnis {
        val (entscheidung, grund, codes) = when (e) {
            is Ergebnis.Verweigert -> Triple(Vorgangsentscheidung.VERWEIGERT, e.grund, e.codes)
            is Ergebnis.Abgebrochen -> Triple(Vorgangsentscheidung.ABGEBROCHEN, e.grund, emptyList())
            else -> Triple(Vorgangsentscheidung.ABGEBROCHEN, e.toString(), emptyList())
        }
        val geschrieben = log.kopf(vorgang, Herkunft.REAKTION, entscheidung.name, "${beschreibung(a)}: $grund", codes)
        return e.mitProtokollausfall(geschrieben.isFailure)
    }

    /** Kopfzeile dieses Pfads (Herkunft immer REAKTION); `true` = geschrieben. */
    private fun vorgangszeile(vorgang: Long, ergebnis: String, text: String): Boolean =
        log.kopf(vorgang, Herkunft.REAKTION, ergebnis, text).isSuccess

    companion object {
        /**
         * Vigils eigene Laufzeit-Restriktionen ohne Katalog-ID (Diebstahl-Sperre samt Netzweg-Paar, Mikrofon) – nur
         * sie bereinigt [resteBereinigen]; alles andere (Basis-Restriktionen des Systems, Katalog-Maßnahmen) nie.
         */
        val RESTE_KANDIDATEN: Set<String> = Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN +
            Sperrautomaten.NETZWEG_RESTRIKTIONEN + Mikrofonsperre.RESTRIKTION

        /** #40: die einzigen Soll-IDs, deren Laufzeitwirkung der Netzweg aussetzen darf. */
        val NETZWEG_AUSSETZBAR: Set<KatalogId> = setOf(KatalogId("wifi_state"))

        /** E-77-Zählschlüssel: „‹Besitzer› setzen|zurücknehmen“. */
        fun zaehlschluessel(a: Auftrag.Laufzeit): String =
            "${a.besitzer} ${if (a.an) Besitzer.SETZEN else Besitzer.ZURUECKNEHMEN}"

        fun beschreibung(a: Auftrag.Laufzeit): String =
            "Laufzeit ${a.besitzer} ${if (a.an) "setzen" else "zurücknehmen"} ${a.ziele.sorted()}"
    }
}
