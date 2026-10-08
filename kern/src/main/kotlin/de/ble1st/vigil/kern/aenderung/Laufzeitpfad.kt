package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.automatik.Besitzablage
import de.ble1st.vigil.kern.automatik.Laufzeitgeraet
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Geraet
import de.ble1st.vigil.kern.ports.Protokoll
import de.ble1st.vigil.kern.ports.SollSpeicher
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle
import de.ble1st.vigil.kern.pruefstelle.Relevanz
import de.ble1st.vigil.kern.selbsttest.SelbsttestStand

/** Die Ports der Laufzeitwirkungen (M5): Restriktionen ohne Katalog-ID und die Besitzlisten. */
data class Laufzeitumgebung(val geraet: Laufzeitgeraet, val besitz: Besitzablage) {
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
 *   `LockscreenLockdownManager`; die Zustandswechsel selbst werden nur gezählt, E-63).
 */
class Laufzeitpfad(
    private val geraet: Geraet,
    private val soll: SollSpeicher,
    private val protokoll: Protokoll,
    private val uhr: Uhr,
    private val selbsttest: SelbsttestStand,
    private val u: Laufzeitumgebung,
) {
    fun ausfuehren(a: Auftrag.Laufzeit, fakten: FaktenQuelle): Ergebnis {
        val vorgang = uhr.laufMs()
        val besitz = runCatching { u.besitz.liste(a.besitzer).getOrThrow() }.getOrNull()
        val sollIds = runCatching { soll.lesen().ids }.getOrNull()
        return when {
            besitz == null -> ablehnen(vorgang, a, Ergebnis.Abgebrochen("Besitzliste nicht lesbar"))
            sollIds == null -> ablehnen(vorgang, a, Ergebnis.Abgebrochen("Soll nicht lesbar"))
            a.ziele.isEmpty() -> Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = true)
            a.an -> setzen(vorgang, a, besitz, sollIds, fakten)
            else -> zuruecknehmen(vorgang, a, besitz, sollIds)
        }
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
        val pruefung = if (neu.isEmpty()) null else pruefstelle(neu, fakten)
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

    /** Fehler ⇒ eine Zeile (Teilabbruch); Erfolg ⇒ keine (siehe Klassenbeschreibung). */
    private fun ergebnis(vorgang: Long, a: Auftrag.Laufzeit, fehler: List<String>): Ergebnis {
        if (fehler.isEmpty()) return Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = true)
        val text = "${beschreibung(a)}: nicht wirksam ${fehler.sorted()}"
        protokollieren(zeile(vorgang, Zeilenart.VORGANG, Vorgangsentscheidung.AUSFUEHREN.name, text))
        return Ergebnis.Ausgefuehrt(emptyList(), sollBestaetigt = false, abbruch = "nicht wirksam: ${fehler.sorted()}")
    }

    /** Aussperr-relevante Katalog-IDs (`usb_data_signaling`: L1-ADB) prüft die Prüfstelle wie eine Reaktion. */
    private fun pruefstelle(neu: Set<String>, fakten: FaktenQuelle): Ergebnis? {
        val ids = neu.mapNotNull { katalogZiel(it) }.filter { Relevanz.istRelevant(it) }.toSet()
        val f = if (ids.isEmpty()) null else runCatching { fakten.fakten() }.getOrNull()
        val urteil = f?.let {
            Pruefstelle.bewerten(Anfrage.Reaktion(Aenderung(it.katalogAktiv, it.katalogAktiv + ids)), it)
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

    private fun ablehnen(vorgang: Long, a: Auftrag.Laufzeit, e: Ergebnis): Ergebnis {
        val (entscheidung, grund, codes) = when (e) {
            is Ergebnis.Verweigert -> Triple(Vorgangsentscheidung.VERWEIGERT, e.grund, e.codes)
            is Ergebnis.Abgebrochen -> Triple(Vorgangsentscheidung.ABGEBROCHEN, e.grund, emptyList())
            else -> Triple(Vorgangsentscheidung.ABGEBROCHEN, e.toString(), emptyList())
        }
        protokollieren(
            zeile(vorgang, Zeilenart.VORGANG, entscheidung.name, "${beschreibung(a)}: $grund")
                .copy(codes = codes.map { it.name }),
        )
        return e
    }

    private fun zeile(vorgang: Long, art: Zeilenart, ergebnis: String, text: String) = Protokollzeile(
        art = art,
        vorgang = vorgang,
        wandMs = uhr.wandMs(),
        laufMs = uhr.laufMs(),
        herkunft = Herkunft.REAKTION,
        ergebnis = ergebnis,
        text = text,
    )

    private fun protokollieren(z: Protokollzeile) {
        runCatching { protokoll.schreiben(z) }
    }

    companion object {
        fun beschreibung(a: Auftrag.Laufzeit): String =
            "Laufzeit ${a.besitzer} ${if (a.an) "setzen" else "zurücknehmen"} ${a.ziele.sorted()}"
    }
}
