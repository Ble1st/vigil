package de.ble1st.vigil.kern.reaktion

import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisnamen
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.SollSpeicher
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Protokollbuch

/**
 * Port: Laufzeitwirkungen einer Reaktion (`:geraet`/`:laufzeit`, M4–M6). Ändert nie einen Soll. Wirft nicht;
 * [neustart] liefert bei laufendem Anruf einen Fehler (DPM `IllegalStateException`, Warden AF-07).
 */
interface Reaktionsgeraet {
    fun sperrenJetzt(): Result<Unit>

    fun neustart(): Result<Unit>

    fun wlanAus(): Result<Unit>

    fun btAus(): Result<Unit>

    /**
     * Den Kiosk-Bildschirm zeigen (M6): Der Änderungspfad hat den Kiosk schon eingeschaltet (L2, Freigabe,
     * Restriktionen); anheften (`startLockTask`) kann nur die `KioskActivity`.
     */
    fun kioskEin(): Result<Unit>
}

/** Port: Gerätezustand für die Lage (AFU, Anruf, Neustartzähler; `:geraet`, M4/M5). */
interface Geraetezustand {
    fun afu(): Boolean

    /** `null` = nicht lesbar. */
    fun anrufAktiv(): Boolean?

    fun boot(): Long
}

/** Port: Merker des letzten Reaktionsneustarts (`:daten`, M2). */
interface NeustartMerker {
    fun lesen(): Neustartmarke?

    fun schreiben(marke: Neustartmarke?): Result<Unit>
}

/**
 * **I-3 (Feature-Test 1, 1.1.1): was der Melder mit einer Meldung tat.** Die Reaktion `MELDEN` protokolliert das
 * ehrlich – bisher stand „MELDEN – ausgeführt“ auch dann, wenn Android die Mitteilung verwarf (Grenze von 50 aktiven
 * Mitteilungen je App) oder der Kanal stumm war.
 */
sealed interface Meldeausgang {
    /** Gepostet: Android hat die Mitteilung angenommen, soweit Vigil das sehen kann. */
    data object Gezeigt : Meldeausgang

    /** Bewusst ohne Mitteilung: HINWEIS (E-59) oder eine stumme Art (#43, Notfall-PIN). */
    data object OhneMitteilung : Meldeausgang

    /** Nicht gezeigt – [grund] (Recht fehlt, Kanal stumm, Grenze der Mitteilungen erreicht, Posten gescheitert). */
    data class NichtGezeigt(val grund: String) : Meldeausgang
}

/**
 * Port: Benachrichtigungen (`:laufzeit/melder/Melder`, 3 Kanäle, E-59). Die Stufe wählt den Kanal
 * ([de.ble1st.vigil.kern.ereignis.Meldekanal.fuer]); **HINWEIS erzeugt nie eine Benachrichtigung**.
 */
interface Meldungsport {
    /** Meldet [ereignis] in der Stufe [stufe]; I-3 (1.1.1): mit dem ehrlichen [Meldeausgang]. */
    fun melden(ereignis: Ereignis, stufe: Meldestufe): Meldeausgang

    /**
     * Wächter-Ausfall (Warnung, färbt die Startseite) – kein Ereignis, keine Reaktion. **K-2 (Feature-Test 3, 1.1.3):**
     * mit dem ehrlichen [Meldeausgang] der Ausfall-Mitteilung (`Ereignisse.befund` vermerkt „Mitteilung nicht
     * angezeigt: …“ in der Zeile, wenn sie nicht gezeigt werden konnte – etwa bei stummem Kanal „Warnungen“).
     */
    fun ausfall(befund: Waechterbefund): Meldeausgang

    /** Mitteilung über eine Wächter-Reaktion ohne eigene Ereignisart („Neue App pausiert“, M4 Dl. 3). */
    fun mitteilen(m: Mitteilung)
}

/** Port: die eingestellte Reaktionstabelle (Zustand, `:daten`, M2). Schreiben nur aus dem Änderungspfad (E-13). */
interface ReaktionsSpeicher {
    fun lesen(): Belegung

    fun schreiben(belegung: Belegung): Result<Unit>
}

/** Lesende Ports einer Reaktion: eingestellte Tabelle, Fakten (Prüfstelle), Soll. */
data class Reaktionsquellen(val tabelle: ReaktionsSpeicher, val fakten: FaktenQuelle, val soll: SollSpeicher)

/** Die Laufzeit-Ports einer Reaktion, gebündelt. */
data class Reaktionsports(
    val geraet: Reaktionsgeraet,
    val zustand: Geraetezustand,
    val merker: NeustartMerker,
    val melder: Meldungsport,
)

/** Ergebnis von [Reaktionen.neustartVonHand]. */
enum class Handneustart {
    /** Merker und Protokollzeile geschrieben, Neustart ausgelöst. */
    AUSGELOEST,

    /** Ein Anruf läuft (oder das ist nicht lesbar) – kein Neustart (Notruf!). */
    ANRUF,

    /** Neustart-Merker nicht schreibbar – kein Neustart (Schleifenschutz). */
    MERKER,

    /** Android hat den Neustart abgelehnt (z. B. kein Device Owner). */
    FEHLGESCHLAGEN,
}

/** Was mit einem Befehl geschah. */
data class Reaktionsbericht(val befehl: Befehl, val ok: Boolean, val text: String)

/**
 * Führt die Reaktion auf ein Ereignis aus (Plan §2.5, §4.3), seriell auf dem einen Strang (Aufrufer: `Ereignisse`).
 * Richtlinien ändert sie **nur** über [Aenderungen.ausfuehren] mit Herkunft REAKTION (verschärfen, ohne Dialog);
 * Kiosk und Pakete erst nach der Prüfstelle (L2/L3, ohne Dialog: Rückfrage = Verweigerung; unlesbare Fakten =
 * Verweigerung). Vor dem Neustart: Merker schreiben (sonst kein Neustart) und Protokollzeile; scheitert der
 * Neustart, gilt wieder der alte Merker. Je Befehl eine Protokollzeile `REAKTION`.
 */
class Reaktionen(
    private val aenderungen: Aenderungen,
    private val quellen: Reaktionsquellen,
    private val ports: Reaktionsports,
    private val buch: Protokollbuch,
    private val uhr: Uhr,
) {
    /** Eingestellte Reaktionen für [art] (unlesbare Tabelle ⇒ Standardbelegung). */
    fun belegung(art: Ereignisart): Set<Reaktion> =
        runCatching { quellen.tabelle.lesen() }.getOrDefault(Belegung.STANDARD).fuer(art)

    /** W-07: zuletzt gelesener Soll – bleibt maßgeblich, wenn ein Lesefehler dazwischenkommt. */
    @Volatile
    private var letzterSoll: Soll? = null

    fun reagieren(e: Ereignis, gefaltet: Boolean): List<Reaktionsbericht> {
        val belegung = runCatching { quellen.tabelle.lesen() }.getOrDefault(Belegung.STANDARD)
        val sollGelesen = runCatching { quellen.soll.lesen() }.getOrNull()?.also { letzterSoll = it }
        val lage = Reaktionslage(
            afu = runCatching { ports.zustand.afu() }.getOrDefault(true),
            anrufAktiv = runCatching { ports.zustand.anrufAktiv() }.getOrNull(),
            boot = runCatching { ports.zustand.boot() }.getOrDefault(-1L),
            laufMs = uhr.laufMs(),
            soll = sollGelesen ?: letzterSoll ?: Soll.LEER,
            sollBekannt = sollGelesen != null || letzterSoll != null,
        )
        val marke = runCatching { ports.merker.lesen() }.getOrNull()
        val befehle = Reaktionsplanung.planen(e, belegung.fuer(e.art), lage, marke, gefaltet)
        // W-08: jeder Befehl für sich – eine Ausnahme eines früheren Befehls nimmt Sperre und Neustart nicht mit.
        return befehle.map { b -> sicher(e, b, lage, marke).also { r -> runCatching { protokollieren(e, r) } } }
    }

    private fun sicher(e: Ereignis, b: Befehl, lage: Reaktionslage, marke: Neustartmarke?): Reaktionsbericht =
        runCatching { ausfuehren(e, b, lage, marke) }
            .getOrElse { Reaktionsbericht(b, ok = false, text = "Ausnahme ${it.javaClass.simpleName}") }

    private fun ausfuehren(e: Ereignis, b: Befehl, lage: Reaktionslage, marke: Neustartmarke?): Reaktionsbericht =
        when (b) {
            is Befehl.Uebersprungen -> Reaktionsbericht(b, ok = true, text = "übersprungen: ${b.grund}")
            is Befehl.Melden -> melden(e, b)
            is Befehl.Aenderung -> {
                val r = aenderungen.ausfuehren(b.auftrag, Freigabe.KEINE, quellen.fakten)
                val text = ergebnistext(r)
                // M6: Kiosk eingeschaltet ⇒ den Kiosk-Bildschirm zeigen (er heftet an).
                val gezeigt = if (b.aktion == Aktion.KIOSK_EIN && r is Ergebnis.Ausgefuehrt) {
                    if (runCatching { ports.geraet.kioskEin() }.getOrElse { Result.failure(it) }.isSuccess) {
                        ", Kiosk-Bildschirm gezeigt"
                    } else {
                        ", Kiosk-Bildschirm nicht startbar"
                    }
                } else {
                    ""
                }
                Reaktionsbericht(b, r is Ergebnis.Ausgefuehrt, text + gezeigt)
            }
            is Befehl.Geraet -> geraet(e, b, lage, marke)
        }

    private fun geraet(e: Ereignis, b: Befehl.Geraet, lage: Reaktionslage, marke: Neustartmarke?): Reaktionsbericht =
        when (b.aktion) {
            Aktion.SPERREN -> bericht(b, ports.geraet.sperrenJetzt())
            Aktion.WLAN_AUS -> bericht(b, ports.geraet.wlanAus())
            Aktion.BT_AUS -> bericht(b, ports.geraet.btAus())
            Aktion.NEUSTART_BFU -> neustart(e, b, lage, marke)
            else -> Reaktionsbericht(b, false, "kein Gerätebefehl")
        }

    private fun neustart(e: Ereignis, b: Befehl.Geraet, lage: Reaktionslage, marke: Neustartmarke?): Reaktionsbericht {
        // J-3 (Feature-Test 2, 1.1.2): der Grund nennt die Art mit Anzeigenamen (Boot-Spur-Zeile „… (Reaktion
        // Fehlversuche über der Schwelle)“), nicht roh – gespeicherte ältere Marken bleiben, wie sie sind.
        val neu = Neustartmarke(lage.boot, lage.laufMs, "Reaktion ${Ereignisnamen.von(e.art)}")
        if (runCatching { ports.merker.schreiben(neu) }.getOrElse { Result.failure(it) }.isFailure) {
            return Reaktionsbericht(b, false, "Neustart-Merker nicht schreibbar – kein Neustart (Schleifenschutz)")
        }
        protokollieren(e, Reaktionsbericht(b, true, "Neustart wird ausgelöst"))
        val r = runCatching { ports.geraet.neustart() }.getOrElse { Result.failure(it) }
        if (r.isFailure) ports.merker.schreiben(marke)
        return bericht(b, r)
    }

    /**
     * **Neustart von Hand** (Neustart-Kachel, M3 Dl. 3): derselbe eine Neustart-Weg wie die Reaktion
     * `NEUSTART_BFU` – Anruf-Regel zuerst (läuft ein Anruf oder ist das nicht lesbar ⇒ [Handneustart.ANRUF]), dann
     * Merker (sonst kein Neustart), dann Protokollzeile REAKTION, dann der Neustart; scheitert er, gilt wieder der
     * alte Merker. Die frische PIN dafür prüft der Aufrufer (`Nachweisstelle.mitPin`). [anlass] steht im Protokoll.
     */
    fun neustartVonHand(anlass: String): Handneustart {
        val anruf = runCatching { ports.zustand.anrufAktiv() }.getOrNull()
        val marke = runCatching { ports.merker.lesen() }.getOrNull()
        val boot = runCatching { ports.zustand.boot() }.getOrDefault(-1L)
        val ergebnis = when {
            anruf != false -> Handneustart.ANRUF
            runCatching { ports.merker.schreiben(Neustartmarke(boot, uhr.laufMs(), "von Hand: $anlass")) }
                .getOrNull()?.isSuccess != true ->
                Handneustart.MERKER
            else -> {
                handzeile("$anlass: Neustart wird ausgelöst")
                val r = runCatching { ports.geraet.neustart() }.getOrElse { Result.failure(it) }
                if (r.isFailure) runCatching { ports.merker.schreiben(marke) }
                if (r.isSuccess) Handneustart.AUSGELOEST else Handneustart.FEHLGESCHLAGEN
            }
        }
        when (ergebnis) {
            Handneustart.AUSGELOEST -> Unit
            Handneustart.ANRUF -> handzeile("$anlass: übersprungen – Anruf läuft oder nicht lesbar")
            Handneustart.MERKER -> handzeile("$anlass: Neustart-Merker nicht schreibbar – kein Neustart")
            Handneustart.FEHLGESCHLAGEN -> handzeile("$anlass: Neustart fehlgeschlagen")
        }
        return ergebnis
    }

    /**
     * **Neustart einer Automatik** (#30 Inaktivität, #31 täglich – M5): derselbe eine Neustart-Weg wie
     * `NEUSTART_BFU` (Port `Reaktionsgeraet.neustart` → `:geraet/Neustart` mit Anruf-Regel), mit denselben Regeln
     * ([Neustartregel.automatik]: nur AFU, nie bei Anruf, 1× je 10 min). Merker mit [anlass] **vor** dem Neustart
     * (sonst keiner), Protokollzeile REAKTION, scheitert er, gilt wieder der alte Merker. Jede Entscheidung außer dem
     * Neustart steht als Zeile im Protokoll; das Ergebnis entscheidet über einen Folgeversuch.
     */
    fun automatikNeustart(anlass: String): Neustartentscheidung {
        val lage = Reaktionslage(
            afu = runCatching { ports.zustand.afu() }.getOrDefault(true),
            anrufAktiv = runCatching { ports.zustand.anrufAktiv() }.getOrNull(),
            boot = runCatching { ports.zustand.boot() }.getOrDefault(-1L),
            laufMs = uhr.laufMs(),
            soll = Soll.LEER,
        )
        val marke = runCatching { ports.merker.lesen() }.getOrNull()
        var n = Neustartregel.automatik(lage, marke)
        if (n == Neustartentscheidung.NEUSTART) {
            val merker = runCatching { ports.merker.schreiben(Neustartmarke(lage.boot, lage.laufMs, anlass)) }
            if (merker.getOrNull()?.isSuccess != true) {
                n = Neustartentscheidung.MERKER
            } else {
                automatikzeile("$anlass: Neustart wird ausgelöst")
                val r = runCatching { ports.geraet.neustart() }.getOrElse { Result.failure(it) }
                if (r.isSuccess) return n
                runCatching { ports.merker.schreiben(marke) }
                n = Neustartentscheidung.FEHLGESCHLAGEN
            }
        }
        automatikzeile("$anlass: übersprungen – ${n.grund}")
        return n
    }

    private fun automatikzeile(text: String) {
        val zeile = "AUTOMATIK: NEUSTART_BFU – $text"
        buch.eintragen(Eintraege.text(Eintragstyp.REAKTION, uhr.wandMs(), uhr.laufMs(), zeile))
    }

    private fun handzeile(text: String) {
        val zeile = "VON_HAND: NEUSTART_BFU – $text"
        buch.eintragen(Eintraege.text(Eintragstyp.REAKTION, uhr.wandMs(), uhr.laufMs(), zeile))
    }

    private fun bericht(b: Befehl, r: Result<Unit>): Reaktionsbericht =
        Reaktionsbericht(b, r.isSuccess, if (r.isSuccess) AUSGEFUEHRT else "fehlgeschlagen")

    /**
     * I-3 (1.1.1): „ausgeführt“ nur, wenn die Mitteilung gezeigt wurde (oder bewusst keine kam); sonst ehrlich
     * „Mitteilung nicht angezeigt: <Grund>“ – das Ereignis selbst steht im Protokoll und auf der Seite „Meldungen“.
     */
    private fun melden(e: Ereignis, b: Befehl.Melden): Reaktionsbericht =
        when (val a = ports.melder.melden(e, b.stufe)) {
            Meldeausgang.Gezeigt, Meldeausgang.OhneMitteilung -> Reaktionsbericht(b, true, AUSGEFUEHRT)
            is Meldeausgang.NichtGezeigt -> Reaktionsbericht(b, false, "Mitteilung nicht angezeigt: ${a.grund}")
        }

    /**
     * **B-5 (Feature-Test 1, 1.1.1):** das Ergebnis des Änderungspfads als Wort wie bei den übrigen Befehlen –
     * bisher stand der Klassenname („PAKETE_PAUSIEREN – Ausgefuehrt“) neben „MELDEN – ausgeführt“. Alte Zeilen
     * bleiben, wie sie sind (Hash-Kette); Prüfcodes einer Verweigerung bleiben Rohkennungen (Beleg).
     */
    private fun ergebnistext(r: Ergebnis): String = when (r) {
        is Ergebnis.Ausgefuehrt -> when {
            r.abbruch != null -> "teilweise ausgeführt: ${r.abbruch}"
            !r.sollBestaetigt -> "ausgeführt, Rücklesen nicht bestätigt"
            else -> AUSGEFUEHRT
        }
        is Ergebnis.BrauchtBestaetigung -> "nicht ausgeführt – Rückfrage nötig"
        is Ergebnis.BrauchtFrischePin -> "nicht ausgeführt – frische PIN nötig"
        is Ergebnis.Verweigert -> "verweigert" + if (r.codes.isEmpty()) "" else " ${r.codes}"
        is Ergebnis.Abgebrochen -> "abgebrochen: ${r.grund}"
    }

    private fun protokollieren(e: Ereignis, r: Reaktionsbericht) {
        val text = "${e.art}: ${r.befehl.aktion} – ${r.text}"
        buch.eintragen(Eintraege.text(Eintragstyp.REAKTION, uhr.wandMs(), uhr.laufMs(), text))
    }

    private companion object {
        const val AUSGEFUEHRT = "ausgeführt"
    }
}
