package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Protokollzeile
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

/** Die Ports für Aufträge an Apps (M4 Dl. 3): das Gerät (Pausieren, Rechte) und die App-Listen. */
data class Paketumgebung(val geraet: Paketgeraet, val apps: Appablage) {
    companion object {
        /** Nicht verdrahtet: jede Wirkung scheitert ehrlich, die Listen sind leer und nicht schreibbar. */
        val KEINE: Paketumgebung = Paketumgebung(
            object : Paketgeraet {
                override fun pausieren(pakete: Set<String>, an: Boolean) = fehlt<Set<String>>()

                override fun pausiert(paket: String): Boolean? = null

                override fun rechte(paket: String, rechte: Set<String>?, entziehen: Boolean) = fehlt<Set<String>>()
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
 * 2. **Lockerung** (Freigeben, Rechte zurückgeben, Vertrauen): frischer Nachweis für genau diesen Auftrag.
 * 3. **Kopfzeile** vor jeder Wirkung, dann Wirkung + Rücklesen (Pausieren) und die App-Listen, je Paket eine
 *    Schrittzeile.
 */
internal class Paketpfad(
    private val protokoll: Protokoll,
    private val uhr: Uhr,
    private val frischePin: FrischePin,
    private val selbsttest: SelbsttestStand,
    private val u: Paketumgebung,
) {
    fun ausfuehren(a: Auftrag.Appauftrag, freigabe: Freigabe, fakten: FaktenQuelle): Ergebnis {
        val vorgang = uhr.laufMs()
        val ablehnung = when {
            a.pakete.isEmpty() || a.pakete.any { it.isBlank() } -> Ablehnung("keine gültigen Pakete")
            a.lockert -> nachweis(a, freigabe)
            a is Auftrag.Vertrauen -> null
            // E-73: einer vertrauten App entzieht Vigil nichts (auch keine Reaktion).
            a is Auftrag.Rechte && vertraut(a.paket) -> Ablehnung("vertraute App – Rechte bleiben (E-73): ${a.paket}")
            else -> verschaerfung(a, fakten)
        }
        val kopf = if (ablehnung == null) {
            zeile(vorgang, a, Zeilenart.VORGANG, Vorgangsentscheidung.AUSFUEHREN.name, beschreibung(a))
        } else {
            zeile(vorgang, a, Zeilenart.VORGANG, ablehnung.entscheidung.name, ablehnung.grund, ablehnung.codes)
        }
        return when {
            ablehnung != null -> ablehnung.ergebnis
            kopf.isFailure -> Ergebnis.Abgebrochen("Protokoll nicht schreibbar")
            else -> wirken(vorgang, a)
        }
    }

    /** Vertraut laut App-Liste; unlesbar ⇒ nicht vertraut (Verschärfen bleibt möglich). */
    private fun vertraut(paket: String): Boolean =
        runCatching { paket in u.apps.lesen().vertraut }.getOrDefault(false)

    private fun nachweis(a: Auftrag.Appauftrag, freigabe: Freigabe): Ablehnung? {
        val n = freigabe.nachweis
        return if (n != null && frischePin.einloesen(n, emptySet(), a)) {
            null
        } else {
            val e = Ergebnis.BrauchtFrischePin(emptySet())
            Ablehnung("frischer Nachweis fehlt", e, Vorgangsentscheidung.BRAUCHT_FRISCHE_PIN)
        }
    }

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
        val schritte: List<Pair<String, Schrittergebnis>> = when (a) {
            is Auftrag.Pakete -> pausieren(a)
            is Auftrag.Rechte -> rechte(a)
            is Auftrag.Vertrauen -> listOf(a.paket to Schrittergebnis.NUR_SOLL)
        }
        val ok = schritte.filter { it.second in WIRKSAM }.map { it.first }.toSet()
        val gespeichert = stand != null && u.apps.schreiben(listen(stand, a, ok)).isSuccess
        val text = if (gespeichert) "" else "App-Liste nicht gespeichert"
        schritte.forEach { (paket, ergebnis) ->
            zeile(vorgang, a, Zeilenart.SCHRITT, ergebnis.name, "$paket ${wirkung(a)}${zusatz(text)}")
        }
        val fehler = schritte.firstOrNull { it.second == Schrittergebnis.FEHLER }?.first
        return Ergebnis.Ausgefuehrt(
            emptyList(),
            sollBestaetigt = gespeichert && ok.size == schritte.size,
            abbruch = fehler?.let { "Wirkung fehlgeschlagen: $it" } ?: text.ifEmpty { null },
        )
    }

    private fun pausieren(a: Auftrag.Pakete): List<Pair<String, Schrittergebnis>> {
        val r = runCatching { u.geraet.pausieren(a.pakete, a.pausieren) }.getOrElse { Result.failure(it) }
        val nicht = r.getOrNull() ?: return a.pakete.sorted().map { it to Schrittergebnis.FEHLER }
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

    private fun rechte(a: Auftrag.Rechte): List<Pair<String, Schrittergebnis>> {
        val r = runCatching { u.geraet.rechte(a.paket, a.rechte, a.entziehen) }.getOrElse { Result.failure(it) }
        umgestellt[a.paket] = r.getOrNull().orEmpty()
        return listOf(a.paket to if (r.isSuccess) Schrittergebnis.GESETZT else Schrittergebnis.FEHLER)
    }

    /** Die vom letzten [rechte] umgestellten Rechte (für die Liste „entzogen“). */
    private val umgestellt = mutableMapOf<String, Set<String>>()

    private fun listen(s: Appstand, a: Auftrag.Appauftrag, ok: Set<String>): Appstand = when (a) {
        is Auftrag.Pakete -> if (a.pausieren) {
            s.copy(pausiert = s.pausiert + ok, freigegeben = s.freigegeben - ok)
        } else {
            s.copy(pausiert = s.pausiert - ok, freigegeben = s.freigegeben + ok)
        }
        is Auftrag.Rechte -> {
            val alt = s.entzogen[a.paket].orEmpty()
            val geaendert = umgestellt.remove(a.paket).orEmpty()
            val neu = if (a.entziehen) alt + geaendert else alt - geaendert - a.rechte.orEmpty()
            s.copy(entzogen = (s.entzogen - a.paket) + (if (neu.isEmpty()) emptyMap() else mapOf(a.paket to neu)))
        }
        is Auftrag.Vertrauen ->
            s.copy(vertraut = if (a.vertraut) s.vertraut + a.paket else s.vertraut - a.paket)
    }

    private fun zeile(
        vorgang: Long,
        a: Auftrag.Appauftrag,
        art: Zeilenart,
        ergebnis: String,
        text: String,
        codes: List<Pruefcode> = emptyList(),
    ): Result<Unit> {
        val z = Protokollzeile(
            art = art,
            vorgang = vorgang,
            wandMs = uhr.wandMs(),
            laufMs = uhr.laufMs(),
            herkunft = a.herkunft,
            ergebnis = ergebnis,
            text = text,
            // Schrittzeilen: „an“ = verschärfend (Pausieren, Entziehen), „aus“ = Lockerung – wie bei Katalog-IDs.
            an = if (art == Zeilenart.SCHRITT) !a.lockert else null,
            codes = codes.map { it.name },
        )
        return runCatching { protokoll.schreiben(z) }.getOrElse { Result.failure(it) }
    }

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

        fun wirkung(a: Auftrag.Appauftrag): String = when (a) {
            is Auftrag.Pakete -> if (a.pausieren) "pausieren" else "freigeben"
            is Auftrag.Rechte -> (if (a.entziehen) "Rechte entziehen" else "Rechte zurückgeben") +
                (a.rechte?.let { " ${it.sorted()}" } ?: " (alle gefährlichen)")
            is Auftrag.Vertrauen -> if (a.vertraut) "vertrauen" else "Vertrauen entziehen"
        }

        fun beschreibung(a: Auftrag.Appauftrag): String = "Apps ${a.pakete.sorted()}: ${wirkung(a)}"

        /** Herkünfte, die Apps verschärfen dürfen (Lockerung nur [Herkunft.OBERFLAECHE]). */
        val HERKUENFTE: Set<Herkunft> = setOf(Herkunft.OBERFLAECHE, Herkunft.REAKTION)
    }
}
