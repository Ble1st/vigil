package de.ble1st.vigil.laufzeit.automatik

import android.util.Log
import de.ble1st.vigil.geraet.FunkAnrufException
import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Automat
import de.ble1st.vigil.kern.automatik.Automaten
import de.ble1st.vigil.kern.automatik.Automatikbefehl
import de.ble1st.vigil.kern.automatik.Automatiklage
import de.ble1st.vigil.kern.automatik.Besitzablage
import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.automatik.Eingang
import de.ble1st.vigil.kern.automatik.Forensikstand
import de.ble1st.vigil.kern.automatik.Funk
import de.ble1st.vigil.kern.automatik.Funklage
import de.ble1st.vigil.kern.automatik.Netzablage
import de.ble1st.vigil.kern.automatik.Netzweglage
import de.ble1st.vigil.kern.automatik.Simzustand
import de.ble1st.vigil.kern.automatik.Terminablage
import de.ble1st.vigil.kern.automatik.Terminheilung
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.kern.automatik.Zubehoerablage
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.reaktion.Neustartentscheidung
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.alarm.Alarmplaner
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser
import de.ble1st.vigil.laufzeit.anker.Systemereignis

/**
 * Was die Automaten-Lage aus dem System liest (verdrahtet in `:app/Dienste`; der Debug-Build ersetzt [gesperrt] und
 * [verbunden], weil der Emulator keinen Sperrbildschirm hat).
 */
@Suppress("LongParameterList") // ein Leser je Lage-Feld
class Lagequelle(
    val soll: () -> Set<KatalogId>,
    val gesperrt: () -> Boolean?,
    val afu: () -> Boolean,
    val anruf: () -> Boolean?,
    val boot: () -> Long,
    val werte: () -> Einstellwerte,
    val usbAbschaltbar: () -> Boolean?,
    val verbunden: () -> List<String>,
    /** Nächster täglicher Termin (Minute des Tages, nach Wandzeit) – `laufzeit/alarm/Alarme.naechsterTermin`. */
    val naechsterTaeglich: (Int, Long) -> Long,
    /** #38: SIM-Zustand je Slot (`null` = nicht lesbar/keine Telefonie). */
    val sim: () -> Map<Int, Simzustand>? = { null },
    /** #39: Standardnetz vorhanden. */
    val online: () -> Boolean? = { null },
    /** #40: Mobilfunk-Datenweg (L5-Fakten). */
    val netzweg: () -> Netzweglage = { Netzweglage.UNLESBAR },
    /** #41: WLAN/Bluetooth an und verbunden. */
    val funk: () -> Funklage = { Funklage() },
)

/** Ports und Senken des Ausführers (Parameterobjekt, verdrahtet in `:app/Dienste`). */
@Suppress("LongParameterList")
class Automatikumgebung(
    val aenderungen: Aenderungen,
    val fakten: FaktenQuelle,
    /** `Reaktionen.automatikNeustart` – der eine Neustart-Weg mit Anruf-Regel und 10-min-Schutz. */
    val automatikNeustart: (String) -> Neustartentscheidung,
    /** Ein Ereignis in die Pipeline (`Verteiler.ereignis`). */
    val ereignis: (Ereignis) -> Unit,
    /** Eine Zustandszeile (`Ereignisse.befund`). */
    val befund: (Waechterbefund) -> Unit,
    val gesundheit: Gesundheit,
    val alarme: Alarmplaner,
    val termine: Terminablage,
    val zubehoer: Zubehoerablage,
    val besitz: Besitzablage,
    val lage: Lagequelle,
    val uhr: Uhr,
    /** Nach [Long] ms die Aufgabe auf dem Strang (USB-Wartezeit 3 s). */
    val warten: (Long, () -> Unit) -> Unit,
    /** #38/#39/#41: der persistente Netzstand (`:daten/NetzSpeicher`). */
    val netz: Netzablage? = null,
    /** #38: Reaktion auf ein schon gemeldetes Ereignis nach der Frist (`Reaktionen.reagieren`, ohne Pipeline). */
    val nachreaktion: (Ereignis) -> Unit = {},
    /** #41: Funk abschalten (`:geraet/AndroidFunk.aus`). */
    val funkAus: (Funk) -> Result<Unit> = { Result.failure(UnsupportedOperationException("nicht verdrahtet")) },
)

/**
 * **AutomatikAusfuehrer** (Plan §2.4 Schablone 2, `:laufzeit`): hört am Verteiler (Bildschirm, Entsperren, USB, Zeit),
 * bekommt Alarme und Boot, liest die Lage, gibt den Eingang an die reinen Automaten (`kern/automatik`) und führt
 * deren Befehle aus – Laufzeitwirkungen **nur** über den einen Änderungspfad (Herkunft REAKTION, Besitzliste),
 * Neustarts **nur** über `Reaktionen.automatikNeustart`, Termine über die Alarm-Hülle, Ereignisse über die Pipeline.
 * Keine Logik hier außer der Abbildung Signal → Eingang. Gesundheit je Automat (`Waechter` gleichen Namens).
 * Alles auf dem Strang aufrufen.
 */
class AutomatikAusfuehrer(private val u: Automatikumgebung) : Signalleser {
    /** Zustand des USB-Wächters (nur im Prozess; der Sticky-`USB_STATE` setzt beim Start die Grundlinie). */
    @Volatile
    var forensik: Forensikstand = Forensikstand()
        private set

    override fun empfangen(e: Systemereignis) {
        val eingang = eingang(e) ?: return
        verarbeiten(eingang)
        // Richtlinien-Wechsel (Inaktivität, täglich an/aus) wirken spätestens beim nächsten Sperren/Entsperren.
        if (e.signal == Signal.ENTSPERRT || e.signal == Signal.BILDSCHIRM_AUS) selbstheilung()
    }

    /** Ein Eingang durch alle Automaten; Ergebnis je Befehl als Text (Debug, Log). */
    fun verarbeiten(e: Eingang, lage: Automatiklage = lage()): List<String> {
        val (f, befehle) = Automaten.auf(e, lage, forensik)
        forensik = f
        return befehle.map { b -> ausfuehren(b).also { Log.i(TAG, "${e.javaClass.simpleName}: $it") } }
    }

    /** Boot-Abgleich (#49) bzw. Dienststart: Eingang `Boot` und Termin-Selbstheilung. */
    fun boot(): String = (verarbeiten(Eingang.Boot) + selbstheilung()).joinToString("; ").ifEmpty { "nichts zu tun" }

    /** 6-h-Takt (M5 Dl. 3): Eingang `Takt` (Netz-Automaten, Funk-Auto-Aus) und Termin-Selbstheilung. */
    fun takt(): String = (verarbeiten(Eingang.Takt) + selbstheilung()).joinToString("; ").ifEmpty { "nichts zu tun" }

    /**
     * **Termin-Selbstheilung #50** (6-h-Lauf, Boot, Dienststart): fehlende `PendingIntent`s der aktiven Alarme neu
     * planen (nie verschieben), inaktive löschen.
     */
    fun selbstheilung(): String {
        val l = lage()
        val geplant = Alarmart.entries.filter { u.alarme.geplant(it) }.toSet()
        val befehle = Terminheilung.auf(l, geplant)
        if (befehle.isEmpty()) u.gesundheit.erfolg(Waechter.TERMINE)
        val text = befehle.map(::ausfuehren)
        val kopf = "Termine geplant=${geplant.map { it.name }.sorted()}"
        return if (text.isEmpty()) kopf else "$kopf ${text.joinToString()}"
    }

    /**
     * Seite Automatik (M5 Dl. 4): nach einer geänderten Frist/Uhrzeit/Schwelle die Termine von [arten] verwerfen
     * (`PendingIntent` und gespeicherter Zeitpunkt) und über die Selbstheilung mit den neuen Werten neu planen – die
     * Selbstheilung allein verschiebt nie.
     */
    fun neuPlanen(arten: Set<Alarmart>): String {
        arten.forEach { art ->
            u.alarme.loeschen(art)
            u.termine.entfernen(art)
        }
        return selbstheilung()
    }

    /** W-07: zuletzt gelesener Soll dieses Prozesses (vor dem ersten Lesen leer). */
    @Volatile
    private var letzterSoll: Set<KatalogId> = emptySet()

    /** Die Lage jetzt (Debug: [lage] der Automatik ansehen). */
    fun lage(): Automatiklage {
        val q = u.lage
        val werte = runCatching(q.werte).getOrDefault(Einstellwerte())
        val wand = u.uhr.wandMs()
        return Automatiklage(
            // W-07: ein Lesefehler lässt den zuletzt gelesenen Soll stehen (nicht „leer“ ⇒ keine stille Absage).
            soll = runCatching(q.soll).onSuccess { letzterSoll = it }.getOrElse { letzterSoll },
            gesperrt = runCatching(q.gesperrt).getOrNull(),
            afu = runCatching(q.afu).getOrDefault(true),
            anruf = runCatching(q.anruf).getOrNull(),
            laufMs = u.uhr.laufMs(),
            wandMs = wand,
            boot = runCatching(q.boot).getOrDefault(-1L),
            werte = werte,
            besitz = Besitzer.ALLE.associateWith { b -> u.besitz.liste(b).getOrDefault(emptySet()) },
            termine = runCatching { u.termine.lesen() }.getOrDefault(emptyMap()),
            zubehoer = runCatching { u.zubehoer.lesen() }.getOrDefault(emptyList()),
            verbunden = runCatching(q.verbunden).getOrDefault(emptyList()),
            usbAbschaltbar = runCatching(q.usbAbschaltbar).getOrNull(),
            naechsterTaeglich = runCatching { q.naechsterTaeglich(werte.neustartMinute, wand) }.getOrNull(),
            // Unlesbarer Netzstand ⇒ `null`: die Netz-Automaten ruhen (nie aus einem leeren Stand auslösen).
            netz = u.netz?.let { n -> runCatching { n.lesen() }.getOrNull() },
            sim = runCatching(q.sim).getOrNull(),
            online = runCatching(q.online).getOrNull(),
            netzweg = runCatching(q.netzweg).getOrDefault(Netzweglage.UNLESBAR),
            funk = runCatching(q.funk).getOrDefault(Funklage()),
        )
    }

    @Suppress("CyclomaticComplexMethod") // eine Zeile je Befehlsart
    private fun ausfuehren(b: Automatikbefehl): String {
        val w = waechter(b.automat)
        return when (b) {
            is Automatikbefehl.Laufzeit -> laufzeit(b, w)
            is Automatikbefehl.Neustart -> {
                val n = u.automatikNeustart(b.anlass)
                val folge = b.folge
                if (n != Neustartentscheidung.NEUSTART && folge != null) {
                    verarbeiten(Eingang.NeustartAusgeblieben(folge, n.grund))
                }
                "Neustart (${b.anlass}): $n"
            }
            is Automatikbefehl.Ereignis -> {
                u.ereignis(Ereignis(b.art, u.uhr.wandMs(), u.uhr.laufMs(), w.titel, b.nutzlast, b.stufe))
                "Ereignis ${b.art}/${b.stufe}"
            }
            is Automatikbefehl.Planen -> {
                val r = u.alarme.planen(b.termin.art, b.termin.zeitpunktMs)
                    .mapCatching { u.termine.schreiben(b.termin).getOrThrow() }
                gesund(w, r.isSuccess, "Termin ${b.termin.art.titel} nicht planbar: ${ok(r)}")
                "geplant ${b.termin.art} um ${b.termin.zeitpunktMs} (Versuch ${b.termin.versuche}): ${ok(r)}"
            }
            is Automatikbefehl.Absagen -> {
                val r = u.alarme.loeschen(b.art).mapCatching { u.termine.entfernen(b.art).getOrThrow() }
                "gelöscht ${b.art}: ${ok(r)}"
            }
            is Automatikbefehl.Warten -> {
                u.warten(b.ms) { verarbeiten(b.dann) }
                "warte ${b.ms} ms"
            }
            is Automatikbefehl.Merken -> {
                val z = b.zubehoer.copy(gesehenWandMs = u.uhr.wandMs())
                "Zubehör gemerkt ${z.name}: ${ok(u.zubehoer.merken(z))}"
            }
            is Automatikbefehl.Zeile -> {
                u.befund(Waechterbefund(w.titel, Befundart.ZUSTAND, b.text, u.uhr.wandMs(), u.uhr.laufMs()))
                b.text
            }
            is Automatikbefehl.Stand -> {
                val r = u.netz?.schreiben(b.stand) ?: Result.failure(IllegalStateException("kein Netzspeicher"))
                gesund(w, r.isSuccess, "Netzstand nicht schreibbar")
                "Netzstand: ${ok(r)}"
            }
            is Automatikbefehl.Reaktion -> {
                u.nachreaktion(Ereignis(b.art, u.uhr.wandMs(), u.uhr.laufMs(), w.titel, b.nutzlast, b.stufe))
                "Reaktion nach Frist ${b.art}"
            }
            is Automatikbefehl.FunkAus -> funkAus(w, b)
        }
    }

    /**
     * N10: eine Verweigerung ist ein geplanter Schutz (z. B. L7 während des Selbstupdates oder die
     * Notfall-Sperre) – sie zählt nicht als Wächter-Ausfall. N18: ein Befehl mit `ausfallBeiFehler = false` meldet
     * nur Erfolg an die Gesundheit (die Abweichung schreibt der Pfad ins Protokoll).
     */
    private fun laufzeit(b: Automatikbefehl.Laufzeit, w: Waechter): String {
        val r = u.aenderungen.ausfuehren(b.auftrag, Freigabe.KEINE, u.fakten)
        val ok = when (r) {
            is Ergebnis.Ausgefuehrt -> r.abbruch == null
            is Ergebnis.Verweigert -> true
            else -> false
        }
        // N18: eine Zugabe (Mikrofon) ohne Wirkung ist nur die Abweichungszeile des Pfads, kein Ausfall.
        if (ok || b.ausfallBeiFehler) gesund(w, ok, "Laufzeitwirkung: ${text(r)}")
        return "${b.auftrag.besitzer} ${if (b.auftrag.an) "setzen" else "zurücknehmen"} " +
            "${b.auftrag.ziele.sorted()}: ${text(r)} besitz=${u.besitz.liste(b.auftrag.besitzer).getOrNull()}"
    }

    /**
     * #41: abschalten; Erfolg ⇒ Zustandszeile (Hinweis, keine Meldung – Warden W2-C4), Fehler ⇒ Ausfall.
     * C-03: ein laufender Anruf verschiebt das Abschalten ([FunkAnrufException]) – das ist kein Ausfall des Automaten.
     */
    private fun funkAus(w: Waechter, b: Automatikbefehl.FunkAus): String {
        val r = runCatching { u.funkAus(b.funk) }.getOrElse { Result.failure(it) }
        if (r.exceptionOrNull() is FunkAnrufException) {
            val verschoben = "${b.funk.titel} nicht abgeschaltet: Anruf läuft (verschoben)"
            gesund(w, true, verschoben)
            return verschoben
        }
        val text = if (r.isSuccess) {
            "${b.funk.titel} nach ${b.minuten} min ohne Verbindung automatisch abgeschaltet"
        } else {
            "${b.funk.titel} ließ sich nicht abschalten (${r.exceptionOrNull()?.message ?: "unbekannt"})"
        }
        if (r.isSuccess) {
            u.befund(Waechterbefund(w.titel, Befundart.ZUSTAND, text, u.uhr.wandMs(), u.uhr.laufMs()))
        }
        gesund(w, r.isSuccess, text)
        return text
    }

    private fun gesund(w: Waechter, ok: Boolean, grund: String) {
        runCatching { if (ok) u.gesundheit.erfolg(w) else u.gesundheit.ausfall(w, grund) }
    }

    /**
     * J-3 (Feature-Test 2, 1.1.2): jede Art des Ergebnisses als Wort – bis 1.1.1 stand für eine Rückfrage der
     * Klassenname (`javaClass.simpleName`, im R8-Bau verschleiert) im Ausfall „Laufzeitwirkung: …“.
     */
    private fun text(r: Ergebnis): String = when (r) {
        is Ergebnis.Ausgefuehrt -> if (r.abbruch == null) "AUSGEFUEHRT" else "TEILABBRUCH ${r.abbruch}"
        is Ergebnis.Verweigert -> "VERWEIGERT ${r.grund} codes=${r.codes}"
        is Ergebnis.Abgebrochen -> "ABGEBROCHEN ${r.grund}"
        is Ergebnis.BrauchtBestaetigung -> RUECKFRAGE
        is Ergebnis.BrauchtFrischePin -> FRISCHE_PIN
    }

    private fun ok(r: Result<*>): String =
        if (r.isSuccess) "ok" else "FEHLER ${r.exceptionOrNull()?.javaClass?.simpleName}"

    companion object {
        private const val TAG = "VigilAutomatik"

        /** J-3 (1.1.2): Ergebnis „Rückfrage“ bzw. „frische PIN“ einer Laufzeitwirkung (Kern-Text, übersetzt). */
        const val RUECKFRAGE: String = "nicht ausgeführt – Rückfrage nötig"
        const val FRISCHE_PIN: String = "nicht ausgeführt – frische PIN nötig"

        /** Gesundheit je Automat: der gleichnamige `Waechter`. */
        fun waechter(a: Automat): Waechter = Waechter.valueOf(a.name)

        /** System-Signal → Eingang der Automaten (`null` = keiner). */
        fun eingang(e: Systemereignis): Eingang? = when (e.signal) {
            Signal.BILDSCHIRM_AUS -> Eingang.BildschirmAus
            Signal.BILDSCHIRM_AN -> Eingang.BildschirmAn
            Signal.ENTSPERRT -> Eingang.Entsperrt
            Signal.USB_ZUSTAND -> Eingang.UsbZustand(
                daten = e.zusatz["verbunden"] == "true" && e.zusatz["konfiguriert"] == "true",
                zubehoerModus = e.zusatz["zubehoer"] == "true",
                anfang = e.zusatz["anfang"] == "true",
            )
            Signal.USB_GERAET, Signal.USB_ZUBEHOER -> e.zusatz["schluessel"]?.let { s ->
                Eingang.UsbAngesteckt(Zubehoer(s, e.zusatz["name"].orEmpty()))
            }
            Signal.ZEIT_GEAENDERT, Signal.ZEITZONE_GEAENDERT -> Eingang.Zeitwechsel
            Signal.SIM_ZUSTAND -> Eingang.SimWechsel
            Signal.NETZ -> Eingang.Netzwechsel
            Signal.AUDIOMODUS -> Eingang.AnrufWechsel
            else -> null
        }
    }
}
