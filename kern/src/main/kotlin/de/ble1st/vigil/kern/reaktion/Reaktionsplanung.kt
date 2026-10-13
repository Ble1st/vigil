package de.ble1st.vigil.kern.reaktion

import de.ble1st.vigil.kern.ereignis.ABGELAUFEN
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.FRIST
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.OFFEN
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.profil.Profile

/**
 * Lage für eine Reaktion (Fakten zum Ausführungszeitpunkt, `:laufzeit`/`:geraet` ab M4).
 *
 * @property afu Gerät seit dem Start mindestens einmal entsperrt (`UserManager.isUserUnlocked`).
 * @property anrufAktiv laufender Anruf (Notruf!); `null` = nicht lesbar ⇒ wie „ja“ (Neustart wartet).
 * @property boot `Settings.Global.BOOT_COUNT`, −1 = unbekannt.
 * @property laufMs `elapsedRealtime` jetzt.
 * @property soll gespeicherter Soll (für `STUFE_ANHEBEN` und den Einzelschalter `forensik_schutz`).
 * @property sollBekannt W-07: der Soll war lesbar (oder der letzte gelesene Stand liegt vor). `false` = unbekannt –
 *   dann gelten die Schutzschalter als eingeschaltet (verschärfend; die Neustartregel begrenzt weiter): ein
 *   unlesbarer Soll darf Neustart-Reaktionen nicht absagen wie ein leerer.
 */
data class Reaktionslage(
    val afu: Boolean,
    val anrufAktiv: Boolean?,
    val boot: Long,
    val laufMs: Long,
    val soll: Soll,
    val sollBekannt: Boolean = true,
) {
    val forensikSchutz: Boolean get() = !sollBekannt || FORENSIK_SCHUTZ in soll.ids

    /** E-87: `failed_attempts_guard` im Soll – sonst wird die Schwelle nur gezählt/protokolliert, kein Neustart. */
    val fehlversuchsSchutz: Boolean get() = !sollBekannt || FEHLVERSUCHSSCHUTZ in soll.ids

    companion object {
        val FORENSIK_SCHUTZ: KatalogId = KatalogId("forensik_schutz")
        val FEHLVERSUCHSSCHUTZ: KatalogId = KatalogId("failed_attempts_guard")
    }
}

/**
 * Merker des letzten **Vigil-eigenen** Neustarts (persistent, **vor** dem Neustart geschrieben; `:daten`, M2). Seit
 * M5 mit [anlass] (Reaktion, Automatik, von Hand) – Grundlage für #37 „Vigil-eigene Neustarts gemerkt“ (M5 Dl. 2).
 */
data class Neustartmarke(val boot: Long, val laufMs: Long, val anlass: String? = null)

/** Entscheidung über einen Reaktionsneustart (Warden `sentinel/RegelNeustart.kt`, `RegelNeustartRegel`). */
enum class Neustartentscheidung(val grund: String) {
    NEUSTART("Neustart in den BFU-Zustand"),
    SCHLEIFE("Art erlaubt keinen Neustart (Schleifengefahr)"),
    FORENSIK_AUS("USB bei Sperre ohne Einzelschalter forensik_schutz"),

    /** E-87: die Katalog-ID `failed_attempts_guard` bindet die Reaktion des Fehlversuchs-Schutzes. */
    FEHLVERSUCHSSCHUTZ_AUS("Fehlversuchs-Schutz (failed_attempts_guard) nicht im Soll – nur gezählt und protokolliert"),
    BEREITS_BFU("bereits im BFU-Zustand"),
    ANRUF("Anruf läuft oder nicht lesbar – Neustart übersprungen"),
    ZU_FRUEH("letzter Reaktionsneustart vor weniger als 10 min (Schleifenschutz)"),
    MERKER("Neustart-Merker nicht schreibbar – kein Neustart (Schleifenschutz)"),
    FEHLGESCHLAGEN("Android hat den Neustart abgelehnt"),
}

/** Schleifenschutz und Anruf-Regel des Reaktionsneustarts (rein). */
object Neustartregel {
    const val SPERRFRIST_MS: Long = 10 * 60_000L

    fun entscheiden(art: Ereignisart, lage: Reaktionslage, marke: Neustartmarke?): Neustartentscheidung = when {
        Aktion.NEUSTART_BFU !in Reaktionstabelle.erlaubt(art) -> Neustartentscheidung.SCHLEIFE
        art == Ereignisart.USB_BEI_SPERRE && !lage.forensikSchutz -> Neustartentscheidung.FORENSIK_AUS
        art == Ereignisart.FEHLVERSUCHE_SCHWELLE && !lage.fehlversuchsSchutz ->
            Neustartentscheidung.FEHLVERSUCHSSCHUTZ_AUS
        !lage.afu -> Neustartentscheidung.BEREITS_BFU
        lage.anrufAktiv != false -> Neustartentscheidung.ANRUF
        zuFrueh(lage, marke) -> Neustartentscheidung.ZU_FRUEH
        else -> Neustartentscheidung.NEUSTART
    }

    /**
     * Neustart einer **Automatik** (#30 Inaktivität, #31 täglich; ohne Ereignisart): dieselben Regeln ohne die
     * Arten-Prüfung – nur AFU, nie bei (möglichem) Anruf, höchstens 1× je 10 min.
     */
    fun automatik(lage: Reaktionslage, marke: Neustartmarke?): Neustartentscheidung = when {
        !lage.afu -> Neustartentscheidung.BEREITS_BFU
        lage.anrufAktiv != false -> Neustartentscheidung.ANRUF
        zuFrueh(lage, marke) -> Neustartentscheidung.ZU_FRUEH
        else -> Neustartentscheidung.NEUSTART
    }

    /**
     * Im selben Boot zählt die Laufzeit seit der Marke; nach einem Neustart ist die Laufzeit des neuen Boots die
     * Untergrenze der vergangenen Zeit (Warden: in den ersten 10 min nach einem Reaktionsneustart keiner mehr).
     *
     * Bugfind N4: Auch bei unlesbarem Boot (−1) gilt die Boot-Heuristik – die Laufuhr-Grenze deckt den Neustart
     * dazwischen ab. Ohne sie fiele der Schleifenschutz auf die reine Laufzeit zurück, und ein fehlgeschlagener
     * Neustart (kein Reboot) ließe sich im selben Boot sofort wiederholen.
     */
    fun zuFrueh(lage: Reaktionslage, marke: Neustartmarke?): Boolean = when {
        marke == null -> false
        marke.boot == lage.boot && lage.laufMs >= marke.laufMs ->
            lage.laufMs - marke.laufMs < SPERRFRIST_MS
        else -> lage.laufMs < SPERRFRIST_MS
    }
}

/** Ein auszuführender Schritt einer Reaktion. */
sealed interface Befehl {
    val aktion: Aktion

    data class Melden(val stufe: Meldestufe) : Befehl {
        override val aktion: Aktion get() = Aktion.MELDEN
    }

    /**
     * Über den Änderungspfad (Herkunft REAKTION) – `RICHTLINIE_EIN`, `STUFE_ANHEBEN`, seit M4 Dl. 3 auch
     * `PAKETE_PAUSIEREN`/`RECHTE_ENTZIEHEN` (Prüfstelle L3 im Pfad).
     */
    data class Aenderung(override val aktion: Aktion, val auftrag: Auftrag) : Befehl

    data class Geraet(override val aktion: Aktion) : Befehl

    data class Uebersprungen(override val aktion: Aktion, val grund: String) : Befehl
}

/**
 * Ereignis + Belegung + Lage → Befehle (rein, deterministisch). Reihenfolge: melden, Änderungen, Pakete, Funk,
 * Kiosk, sperren, zuletzt der Neustart (danach läuft nichts mehr). Reaktionen erzeugen nur Verschärfungen:
 * Richtlinien nur als Einschalten bzw. Stufenanhebung über den Änderungspfad (Herkunft REAKTION, der selbst nie
 * lockert), alles andere ist Laufzeitwirkung ohne Soll-Änderung.
 */
object Reaktionsplanung {
    private val REIHENFOLGE = listOf(
        Aktion.MELDEN, Aktion.RICHTLINIE_EIN, Aktion.STUFE_ANHEBEN, Aktion.PAKETE_PAUSIEREN, Aktion.RECHTE_ENTZIEHEN,
        Aktion.WLAN_AUS, Aktion.BT_AUS, Aktion.KIOSK_EIN, Aktion.SPERREN, Aktion.NEUSTART_BFU,
    )

    /** @param gefaltet vom Flutschutz nur gezählt: keine Meldung, die übrigen Reaktionen laufen. */
    fun planen(
        e: Ereignis,
        reaktionen: Set<Reaktion>,
        lage: Reaktionslage,
        marke: Neustartmarke?,
        gefaltet: Boolean,
    ): List<Befehl> {
        val erlaubt = Reaktionstabelle.erlaubt(e.art)
        return reaktionen.sortedWith(compareBy({ REIHENFOLGE.indexOf(it.aktion) }, { it.id?.wert.orEmpty() }))
            // E-68: ein HINWEIS wird nie gemeldet – dafür entsteht kein Befehl und keine Reaktionszeile.
            .filterNot { it.aktion == Aktion.MELDEN && e.stufe == Meldestufe.HINWEIS && !gefaltet }
            .map { r ->
                val frist = e.nutzlast[FRIST]
                when {
                    r.aktion !in erlaubt -> Befehl.Uebersprungen(r.aktion, "für ${e.art} nicht erlaubt")
                    // #38 SIM-Notschalter: erst melden, der Rest nach dem Abbruch-Fenster (PS-2).
                    frist == OFFEN && r.aktion != Aktion.MELDEN ->
                        Befehl.Uebersprungen(r.aktion, "nach der Frist (15 s), entfällt bei Entsperren")
                    frist == ABGELAUFEN && r.aktion == Aktion.MELDEN ->
                        Befehl.Uebersprungen(r.aktion, "schon vor der Frist gemeldet")
                    r.aktion == Aktion.WLAN_AUS && WLAN_SCHALTER in lage.soll.ids ->
                        Befehl.Uebersprungen(r.aktion, "WLAN-Schalter gesperrt (wifi_state) – nicht abschalten")
                    else -> befehl(e, r, lage, marke, gefaltet)
                }
            }
    }

    /** P-06 (Warden `AUDIT_WLAN_AUS_UEBERSPRUNGEN`): mit gesperrtem WLAN-Schalter käme WLAN nicht wieder an. */
    private val WLAN_SCHALTER = KatalogId("wifi_state")

    private fun befehl(
        e: Ereignis,
        r: Reaktion,
        lage: Reaktionslage,
        marke: Neustartmarke?,
        gefaltet: Boolean,
    ): Befehl =
        when (r.aktion) {
            Aktion.MELDEN -> melden(e, gefaltet)
            Aktion.RICHTLINIE_EIN ->
                Befehl.Aenderung(r.aktion, Auftrag.Einzeln(checkNotNull(r.id), true, Herkunft.REAKTION))
            Aktion.STUFE_ANHEBEN -> anheben(lage)
            Aktion.PAKETE_PAUSIEREN, Aktion.RECHTE_ENTZIEHEN ->
                e.nutzlast[PAKET]?.let { Befehl.Aenderung(r.aktion, appauftrag(r.aktion, it)) }
                    ?: Befehl.Uebersprungen(r.aktion, "kein Paket")
            Aktion.NEUSTART_BFU -> when (val n = Neustartregel.entscheiden(e.art, lage, marke)) {
                Neustartentscheidung.NEUSTART -> Befehl.Geraet(r.aktion)
                else -> Befehl.Uebersprungen(r.aktion, n.grund)
            }
            // M6 (E-12, E-33): Vigil-Kiosk STRENG über den einen Pfad – Prüfstelle L2 ohne Dialog (fail-closed).
            Aktion.KIOSK_EIN ->
                Befehl.Aenderung(r.aktion, Auftrag.Kiosk(ein = true, strenge = KioskStrenge.STRENG, Herkunft.REAKTION))
            Aktion.SPERREN, Aktion.WLAN_AUS, Aktion.BT_AUS -> Befehl.Geraet(r.aktion)
        }

    private fun melden(e: Ereignis, gefaltet: Boolean): Befehl = when {
        // #43: Notfall-PIN – keine Benachrichtigung (Angreifer darf nichts sehen); die Zeile steht im Protokoll.
        e.art in Meldekanal.STUMM -> Befehl.Uebersprungen(Aktion.MELDEN, "stumm (keine Benachrichtigung)")
        gefaltet -> Befehl.Uebersprungen(Aktion.MELDEN, "Flutschutz: zusammengefasst")
        else -> Befehl.Melden(e.stufe)
    }

    /** Paket pausieren bzw. alle gewährten gefährlichen Rechte entziehen – nur verschärfend (Herkunft REAKTION). */
    private fun appauftrag(aktion: Aktion, paket: String): Auftrag = if (aktion == Aktion.PAKETE_PAUSIEREN) {
        Auftrag.Pakete(setOf(paket), pausieren = true, herkunft = Herkunft.REAKTION)
    } else {
        Auftrag.Rechte(paket, rechte = null, entziehen = true, herkunft = Herkunft.REAKTION)
    }

    /** Alltag (oder keine Stufe) → Festung, nur additiv (`Profile.stufenwechsel`). */
    private fun anheben(lage: Reaktionslage): Befehl = if (lage.soll.wahl.stufe == Stufe.FESTUNG) {
        Befehl.Uebersprungen(Aktion.STUFE_ANHEBEN, "Stufe ist schon Festung")
    } else {
        val wahl = Profile.stufenwechsel(lage.soll.wahl, Stufe.FESTUNG)
        Befehl.Aenderung(Aktion.STUFE_ANHEBEN, Auftrag.Wahl(wahl, Herkunft.REAKTION))
    }
}
