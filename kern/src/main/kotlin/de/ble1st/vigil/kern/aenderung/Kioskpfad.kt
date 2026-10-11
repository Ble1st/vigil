package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.automatik.Besitzablage
import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.automatik.Kiosk
import de.ble1st.vigil.kern.automatik.Kioskablage
import de.ble1st.vigil.kern.automatik.Kioskanlass
import de.ble1st.vigil.kern.automatik.Kioskgeraet
import de.ble1st.vigil.kern.automatik.Kiosklage
import de.ble1st.vigil.kern.automatik.Kioskstand
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Nachweisquelle
import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Protokoll
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle
import de.ble1st.vigil.kern.selbsttest.SelbsttestStand
import de.ble1st.vigil.kern.sicherheit.FrischePin

/**
 * Die Ports des Kiosks (M6): Zustand, Lock Task/Startbildschirm, Besitzliste der Kiosk-Restriktionen und die
 * Android-Version (L2C gilt nur unter derselben, Warden `NotrufBestaetigung`).
 */
data class Kioskumgebung(
    val ablage: Kioskablage,
    val geraet: Kioskgeraet,
    val besitz: Besitzablage,
    val sdk: () -> Int,
) {
    companion object {
        /** Ohne Kiosk (Tests, die ihn nicht brauchen): jeder Kiosk-Auftrag bricht ab. */
        val KEINE: Kioskumgebung = Kioskumgebung(
            object : Kioskablage {
                override fun lesen(): Result<Kioskstand> = Result.failure(IllegalStateException("kein Kiosk"))

                override fun schreiben(stand: Kioskstand): Result<Unit> =
                    Result.failure(IllegalStateException("kein Kiosk"))
            },
            object : Kioskgeraet {
                override fun deviceOwner(): Boolean = false

                override fun vorbereiten(strenge: KioskStrenge): Result<Unit> = fehlt()

                override fun freigeben(): Result<Unit> = fehlt()

                override fun startbildschirm(an: Boolean): Result<Unit> = fehlt()

                override fun lage(): Kiosklage = Kiosklage(null, null, null)
            },
            Laufzeitumgebung.KEINE.besitz,
            sdk = { 0 },
        )

        private fun fehlt(): Result<Unit> = Result.failure(IllegalStateException("kein Kiosk"))
    }
}

/** Ergebnis von [Kioskpfad.fortsetzen] (Boot-Abgleich, Dienststart, Wachhund). */
sealed interface Kioskfortsetzung {
    /** Kiosk aus – nichts zu tun. */
    data object Aus : Kioskfortsetzung

    /** Fortgesetzt: Freigabe, Merkmale, Restriktionen, Startbildschirm nachgezogen; [fehler] = was nicht wirkte. */
    data class Fortgesetzt(val strenge: KioskStrenge, val fehler: List<String>) : Kioskfortsetzung

    /** Die Prüfstelle (Kiosk-Boot) sieht keinen prüfbaren Ausstieg ⇒ Kiosk gelöst (Warden Boot-Notausstieg E-06). */
    data class Geloest(val grund: String) : Kioskfortsetzung

    /** Zustand nicht lesbar – nichts angefasst. */
    data class Unlesbar(val grund: String) : Kioskfortsetzung
}

/**
 * **Kiosk im einen Änderungspfad** (M6, Inventur #46, Plan §2.6 `Kiosk(an)`), aufgerufen nur aus [Aenderungen].
 *
 * **Einschalten** ([Auftrag.Kiosk.ein]): Herkunft OBERFLAECHE, KACHEL (E-23 – Verschärfung ohne PIN, keine Rückfrage)
 * oder REAKTION (E-33 – nur STRENG); ABGLEICH/UEBERNAHME nie. Dann Selbsttest (fail-closed), Device Owner, frische
 * Fakten, **Prüfstelle L2** (`KioskScharf`: L2A PIN/Speicher, L2B Ausstiege, L2C Notruf bei STRENG, L2D fremde App –
 * immer verweigert, E-12; dazu L1 über die Kiosk-Restriktionen). Ohne Dialog (Kachel, Reaktion) gilt eine Rückfrage
 * als Verweigerung. Danach Kopfzeile, **Zustand „aktiv“ zuerst** (Warden), Lock-Task-Freigabe + Merkmale (rückgelesen;
 * scheitert das, wird alles zurückgenommen), Restriktionen als Laufzeitwirkung (Besitzer `kiosk`, Soll bleibt),
 * Startbildschirm-Alias. Anheften (`startLockTask`) tut danach nur die `KioskActivity`.
 *
 * **Ausschalten**: nur OBERFLAECHE mit **frischem Nachweis** aus PIN oder Wiederherstellungscode – PK-1. **E-89:** Ein
 * Nachweis der Quelle [Nachweisquelle.BIOMETRIE] wird verweigert („Nachweisquelle nicht zulässig“, kein Prüfcode) und
 * nicht verbraucht; die Oberfläche bietet im Kiosk ohnehin keine Biometrie an. Dann Zustand „aus“ (bei Schreibfehler
 * bleibt der Kiosk aktiv), danach [beendetMitNachweis] (damit der folgende `onLockTaskModeExiting` nicht wieder
 * anheftet), Startbildschirm-Alias aus,
 * eigene Restriktionen zurück (nur die Besitzliste, PK-3), Freigabeliste leer (beendet den Lock Task). **Ausnahme zu
 * E-29 (E-91, eine von genau zwei; die andere sind die Laufzeitwirkungen):** Ist das Protokoll nicht schreibbar,
 * endet der Kiosk trotzdem – ein Ausweg darf nie am Protokoll hängen (sonst Aussperrung); das Ergebnis nennt den
 * Teilabbruch.
 */
class Kioskpfad(
    private val protokoll: Protokoll,
    private val uhr: Uhr,
    private val frischePin: FrischePin,
    private val selbsttest: SelbsttestStand,
    private val u: Kioskumgebung,
    private val laufzeit: (Auftrag.Laufzeit, FaktenQuelle) -> Ergebnis,
) {
    /** Der Kiosk wurde in diesem Prozess eben über den Pfad mit Nachweis beendet (für `onLockTaskModeExiting`). */
    @Volatile
    var beendetMitNachweis: Boolean = false
        private set

    /** Einmal nach dem Austritt gelesen und zurückgesetzt. */
    fun austrittQuittieren(): Boolean = beendetMitNachweis.also { beendetMitNachweis = false }

    fun ausfuehren(a: Auftrag.Kiosk, freigabe: Freigabe, fakten: FaktenQuelle): Ergebnis {
        val vorgang = uhr.laufMs()
        return if (a.ein) einschalten(vorgang, a, freigabe, fakten) else ausschalten(vorgang, a, freigabe, fakten)
    }

    @Suppress("ReturnCount") // je Ablehnungsstufe ein früher Ausstieg (Herkunft, Selbsttest, L2, Zustand, Gerät)
    private fun einschalten(vorgang: Long, a: Auftrag.Kiosk, freigabe: Freigabe, fakten: FaktenQuelle): Ergebnis {
        val stand = u.ablage.lesen().getOrElse {
            return ablehnen(vorgang, a, Ergebnis.Abgebrochen("Kiosk-Zustand nicht lesbar"))
        }
        val vorab = herkunftEin(a) ?: selbsttestRegel() ?: deviceOwnerRegel()
        if (vorab != null) return ablehnen(vorgang, a, vorab)
        if (stand.aktiv) {
            zeile(vorgang, a, Vorgangsentscheidung.NICHTS_ZU_TUN, "Kiosk läuft schon (${stand.strenge})")
            return Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = true)
        }
        val f = runCatching { fakten.fakten() }.getOrNull()
            ?: return ablehnen(vorgang, a, UNLESBAR)
        val anfrage = Anfrage.KioskScharf(
            strenge = a.strenge,
            setzt = Kiosk.RESTRIKTIONEN - f.katalogAktiv,
            fremdApp = a.fremdApp,
            ueberKachel = a.herkunft == Herkunft.KACHEL,
        )
        urteilen(a.herkunft, Pruefstelle.bewerten(anfrage, f), freigabe)?.let { return ablehnen(vorgang, a, it) }
        if (zeile(vorgang, a, Vorgangsentscheidung.AUSFUEHREN, beschreibung(a)).isFailure) {
            return Ergebnis.Abgebrochen("Protokoll nicht schreibbar")
        }
        val aktiv = stand.copy(
            aktiv = true,
            strenge = a.strenge,
            anlass = anlass(a.herkunft),
            seitWandMs = uhr.wandMs(),
        )
        if (u.ablage.schreiben(aktiv).isFailure) {
            return Ergebnis.Abgebrochen("Kiosk-Zustand nicht schreibbar – nichts gesetzt")
        }
        val vorbereitet = u.geraet.vorbereiten(a.strenge)
        if (vorbereitet.isFailure) {
            // Warden: scheitert ein Schritt, wird alles zurückgenommen.
            u.geraet.freigeben()
            u.ablage.schreiben(stand)
            val grund = "Lock Task nicht freigegeben: ${vorbereitet.exceptionOrNull()?.message.orEmpty()}"
            zeile(vorgang, a, Vorgangsentscheidung.ABGEBROCHEN, grund)
            return Ergebnis.Abgebrochen(grund)
        }
        val fehler = nachziehen(fakten)
        if (fehler.isNotEmpty()) zeile(vorgang, a, Vorgangsentscheidung.AUSFUEHREN, "Kiosk: nicht wirksam $fehler")
        return Ergebnis.Ausgefuehrt(emptyList(), fehler.isEmpty(), fehler.takeIf { it.isNotEmpty() }?.toString())
    }

    @Suppress("ReturnCount") // Herkunft, Nachweis, dann Wirkung
    private fun ausschalten(vorgang: Long, a: Auftrag.Kiosk, freigabe: Freigabe, fakten: FaktenQuelle): Ergebnis {
        val herkunft = when (a.herkunft) {
            Herkunft.OBERFLAECHE -> null
            Herkunft.KACHEL -> Ergebnis.Verweigert(
                "Kiosk beenden nur in der App mit PIN oder Code",
                listOf(Pruefcode.KACHEL_NUR_IN_APP),
            )
            else -> Ergebnis.Verweigert("${a.herkunft} beendet nie den Kiosk")
        }
        if (herkunft != null) return ablehnen(vorgang, a, herkunft)
        val n = freigabe.nachweis
        if (n != null && n.quelle == Nachweisquelle.BIOMETRIE) return ablehnen(vorgang, a, QUELLE_UNZULAESSIG)
        if (n == null || !frischePin.einloesen(n, emptySet(), a)) {
            return ablehnen(vorgang, a, Ergebnis.BrauchtFrischePin(emptySet()))
        }
        val fehler = mutableListOf<String>()
        // E-91: Ausnahme zu E-29 (neben den Laufzeitwirkungen) – ohne schreibbares Protokoll endet der Kiosk
        // trotzdem (Aussperrschutz).
        if (zeile(vorgang, a, Vorgangsentscheidung.AUSFUEHREN, beschreibung(a)).isFailure) fehler += "Protokoll"
        val stand = u.ablage.lesen().getOrNull()
        // N8: die Marke erst nach erfolgreichem Zustands-Schreiben setzen – bei einem Schreibfehler gilt der
        // Kiosk weiter als aktiv, und der folgende onLockTaskModeExiting (über aufraeumen) heftet wieder an.
        if (u.ablage.schreiben((stand ?: Kioskstand()).copy(aktiv = false)).isFailure) {
            fehler += "Kiosk-Zustand"
        } else {
            // Der folgende onLockTaskModeExiting darf nicht wieder anheften.
            beendetMitNachweis = true
        }
        fehler += aufraeumen(fakten)
        if (fehler.isNotEmpty()) zeile(vorgang, a, Vorgangsentscheidung.AUSFUEHREN, "Kiosk beendet, offen: $fehler")
        return Ergebnis.Ausgefuehrt(emptyList(), fehler.isEmpty(), fehler.takeIf { it.isNotEmpty() }?.toString())
    }

    /**
     * #48 / #47: Kiosk laut Zustand aktiv ⇒ Prüfstelle **Kiosk-Boot** (ohne prüfbaren Ausstieg oder mit Trio ohne Codes
     * ⇒ lösen, Warden E-06); sonst Freigabe, Merkmale, Restriktionen und Startbildschirm nachziehen. Anheften tut die
     * `KioskActivity`, die der Aufrufer danach zeigt.
     */
    @Suppress("ReturnCount") // unlesbar, aus, gelöst, fortgesetzt
    fun fortsetzen(fakten: FaktenQuelle, anlass: String): Kioskfortsetzung {
        val stand = u.ablage.lesen().getOrElse { return Kioskfortsetzung.Unlesbar("Kiosk-Zustand nicht lesbar") }
        if (!stand.aktiv) return Kioskfortsetzung.Aus
        val f = runCatching { fakten.fakten() }.getOrNull()
        val urteil = f?.let { Pruefstelle.bewerten(Anfrage.KioskBoot, it) }
        if (urteil != null && urteil !is Urteil.Erlaubt) {
            val grund = "kein prüfbarer Ausstieg (${urteil.codes.joinToString()})"
            loesen(stand, "Kiosk nach $anlass gelöst: $grund", fakten)
            return Kioskfortsetzung.Geloest(grund)
        }
        // Unlesbare Fakten lösen nicht (das wäre eine Lockerung durch einen Lesefehler) – fortsetzen.
        val vorbereitet = u.geraet.vorbereiten(stand.strenge)
        val fehler = (if (vorbereitet.isSuccess) emptyList() else listOf("Lock-Task-Freigabe")) + nachziehen(fakten)
        if (fehler.isNotEmpty()) {
            text("Kiosk nach $anlass fortgesetzt, nicht wirksam: $fehler", Vorgangsentscheidung.AUSFUEHREN)
        }
        return Kioskfortsetzung.Fortgesetzt(stand.strenge, fehler)
    }

    /** Lesender Blick für Seite und Debug. */
    fun stand(): Result<Kioskstand> = u.ablage.lesen()

    fun lage(): Kiosklage = runCatching { u.geraet.lage() }.getOrDefault(Kiosklage(null, null, null))

    private fun loesen(stand: Kioskstand, text: String, fakten: FaktenQuelle) {
        beendetMitNachweis = true
        u.ablage.schreiben(stand.copy(aktiv = false))
        aufraeumen(fakten)
        text(text, Vorgangsentscheidung.AUSFUEHREN)
    }

    /** Restriktionen (Laufzeitwirkung, Besitzer `kiosk`) und Startbildschirm; liefert, was nicht wirkte. */
    private fun nachziehen(fakten: FaktenQuelle): List<String> {
        val r = laufzeit(Kiosk.restriktionenSetzen(), fakten)
        val home = u.geraet.startbildschirm(true)
        return listOfNotNull(
            "Restriktionen".takeUnless { r is Ergebnis.Ausgefuehrt && r.sollBestaetigt },
            "Startbildschirm".takeIf { home.isFailure },
        )
    }

    /** Jeder Schritt für sich (Warden `releaseDevicePolicies`): Alias, eigene Restriktionen, Freigabeliste. */
    private fun aufraeumen(fakten: FaktenQuelle): List<String> {
        val home = runCatching { u.geraet.startbildschirm(false) }.getOrElse { Result.failure(it) }
        val eigene = u.besitz.liste(Besitzer.KIOSK).getOrNull()
        val r = if (eigene.isNullOrEmpty()) null else laufzeit(Kiosk.restriktionenZurueck(eigene), fakten)
        val frei = runCatching { u.geraet.freigeben() }.getOrElse { Result.failure(it) }
        return listOfNotNull(
            "Startbildschirm".takeIf { home.isFailure },
            "Besitzliste".takeIf { eigene == null },
            "Restriktionen".takeIf { r != null && !(r is Ergebnis.Ausgefuehrt && r.sollBestaetigt) },
            "Lock-Task-Freigabe".takeIf { frei.isFailure },
        )
    }

    private fun herkunftEin(a: Auftrag.Kiosk): Ergebnis? = when {
        a.herkunft == Herkunft.ABGLEICH || a.herkunft == Herkunft.UEBERNAHME ->
            Ergebnis.Verweigert("${a.herkunft} startet keinen Kiosk")
        a.herkunft == Herkunft.REAKTION && a.strenge != KioskStrenge.STRENG ->
            Ergebnis.Verweigert("Kiosk als Reaktion nur STRENG (E-33)")
        else -> null
    }

    private fun selbsttestRegel(): Ergebnis? = if (runCatching { selbsttest.bestanden() }.getOrDefault(false)) {
        null
    } else {
        Ergebnis.Verweigert("Prüfstellen-Selbsttest nicht bestanden: kein Kiosk")
    }

    private fun deviceOwnerRegel(): Ergebnis? = if (runCatching { u.geraet.deviceOwner() }.getOrDefault(false)) {
        null
    } else {
        Ergebnis.Verweigert("Vigil ist nicht Device Owner: kein Kiosk")
    }

    /** Wie `Aenderungen.urteilen`: ohne Dialog (Kachel, Reaktion) ist eine Rückfrage eine Verweigerung. */
    private fun urteilen(herkunft: Herkunft, u: Urteil, freigabe: Freigabe): Ergebnis? = when (u) {
        is Urteil.Erlaubt -> null
        is Urteil.Verweigert -> Ergebnis.Verweigert("Prüfstelle verweigert", u.codes, u)
        is Urteil.Bestaetigung -> when {
            !herkunft.dialog -> {
                val kachel = if (herkunft == Herkunft.KACHEL) listOf(Pruefcode.KACHEL_NUR_IN_APP) else emptyList()
                val codes = (u.codes + kachel).distinct().sortedBy { it.ordinal }
                Ergebnis.Verweigert("ohne Dialog keine Bestätigung möglich", codes, u)
            }
            freigabe.deckt(u) -> null
            else -> Ergebnis.BrauchtBestaetigung(u)
        }
    }

    private fun ablehnen(vorgang: Long, a: Auftrag.Kiosk, e: Ergebnis): Ergebnis {
        val (entscheidung, grund, codes) = when (e) {
            is Ergebnis.Verweigert -> Triple(Vorgangsentscheidung.VERWEIGERT, e.grund, e.codes)
            is Ergebnis.Abgebrochen -> Triple(Vorgangsentscheidung.ABGEBROCHEN, e.grund, emptyList())
            is Ergebnis.BrauchtFrischePin ->
                Triple(Vorgangsentscheidung.BRAUCHT_FRISCHE_PIN, "frischer Nachweis fehlt für das Beenden", emptyList())
            is Ergebnis.BrauchtBestaetigung ->
                Triple(Vorgangsentscheidung.BRAUCHT_BESTAETIGUNG, beschreibung(a), e.urteil.codes)
            is Ergebnis.Ausgefuehrt -> Triple(Vorgangsentscheidung.AUSFUEHREN, beschreibung(a), emptyList())
        }
        val z = zeile(vorgang, a.herkunft, entscheidung, "${beschreibung(a)}: $grund")
        schreiben(z.copy(codes = codes.map { it.name }))
        return e
    }

    private fun zeile(vorgang: Long, a: Auftrag.Kiosk, e: Vorgangsentscheidung, text: String): Result<Unit> =
        schreiben(zeile(vorgang, a.herkunft, e, text))

    private fun text(text: String, e: Vorgangsentscheidung) =
        schreiben(zeile(uhr.laufMs(), Herkunft.REAKTION, e, text))

    private fun zeile(vorgang: Long, h: Herkunft, e: Vorgangsentscheidung, text: String) = Protokollzeile(
        art = Zeilenart.VORGANG,
        vorgang = vorgang,
        wandMs = uhr.wandMs(),
        laufMs = uhr.laufMs(),
        herkunft = h,
        ergebnis = e.name,
        text = text,
    )

    private fun schreiben(z: Protokollzeile): Result<Unit> =
        runCatching { protokoll.schreiben(z) }.getOrElse { Result.failure(it) }

    companion object {
        private val UNLESBAR = Ergebnis.Verweigert("Fakten nicht lesbar", listOf(Pruefcode.FAKTEN_UNLESBAR))

        /** E-89: Grund ohne Prüfcode (wie die REAKTION-Lockerung). */
        val QUELLE_UNZULAESSIG: Ergebnis.Verweigert =
            Ergebnis.Verweigert("Nachweisquelle nicht zulässig: Kiosk beenden nur mit PIN oder Wiederherstellungscode")

        fun anlass(h: Herkunft): Kioskanlass = when (h) {
            Herkunft.KACHEL -> Kioskanlass.KACHEL
            Herkunft.REAKTION -> Kioskanlass.REAKTION
            else -> Kioskanlass.NUTZER
        }

        fun beschreibung(a: Auftrag.Kiosk): String = if (a.ein) {
            "Kiosk ein (${a.strenge}, Anlass ${anlass(a.herkunft).titel})" + (a.fremdApp?.let { ", App $it" } ?: "")
        } else {
            "Kiosk aus"
        }
    }
}
