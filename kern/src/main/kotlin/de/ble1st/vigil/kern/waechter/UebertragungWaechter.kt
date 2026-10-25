package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.AUFLOESUNG
import de.ble1st.vigil.kern.ereignis.BILDSCHIRM
import de.ble1st.vigil.kern.ereignis.BILDSCHIRMAUFNAHME
import de.ble1st.vigil.kern.ereignis.DISPLAYART
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.GESPERRT
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.SICHER
import de.ble1st.vigil.kern.ereignis.WERT_AN
import de.ble1st.vigil.kern.ereignis.WERT_AUS
import de.ble1st.vigil.kern.ereignis.ZIEL

/**
 * **F-Bildschirmübertragung (1.1.0): Wächter** (`Waechter.BILDSCHIRM_UEBERTRAGUNG`, Ereignisart
 * `BILDSCHIRM_UEBERTRAGUNG`). Leser `:waechter/UebertragungLeser` (Ziele aus `:laufzeit/Displaywache`, Sperre,
 * Bildschirm, `getScreenCaptureDisabled`, `BOOT_COUNT`), Bewerter [UebertragungBewerter], Grundlinie in
 * `waechter/grundlinien.json`. [n5ImSoll] = `screen_capture_disabled` steht im Soll (`:app/Dienste`).
 *
 * Auslöser: Rückrufe der Wache (Signal `UEBERTRAGUNG`, 2 s entprellt), Entsperren, Dienststart, 6 h und ein noch
 * junges Ziel ([nachpruefen]). Displays nicht lesbar ⇒ **Ausfall**.
 *
 * Grundlinie **vor** den Ereignissen gespeichert (nur wenn geändert): nach Prozess- oder Geräteneustart meldet
 * dasselbe Ziel nicht erneut.
 *
 * **Stufenzuordnung:** läuft in jeder Stufe und schon während der Einführung – nur lesend, keine Gerätewirkung,
 * Rückrufe statt Abfragen; keine Katalog-ID, kein Schalter. **Reaktionen:** Standard nur Melden, wählbar nur die
 * Grundmenge – darin „Richtlinie einschalten“ mit `screen_capture_disabled` (über den einen Änderungspfad) und WLAN aus
 * (beendet Miracast); ein Paket gibt es nicht, Sperren hilft nicht (gesperrt) und ein Neustart trennt kein Kabel.
 * **Vertrauen** je Display mit PIN ([bestaetigen]).
 */
class UebertragungWaechter(
    private val leser: WaechterLeser<Uebertragungslage>,
    private val u: Waechterumgebung,
    private val n5ImSoll: () -> Boolean? = { null },
    private val nachpruefen: (Long) -> Unit = {},
) : Waechterlauf {
    override val waechter: Waechter = Waechter.BILDSCHIRM_UEBERTRAGUNG

    override fun laufen(): Laufbericht = pruefen(runCatching { leser.lesen() }.getOrNull())

    /** Bewertet [lage] (öffentlich für den Debug-Befehl `anzeige_test`: synthetisches Ziel, echte Pipeline). */
    fun pruefen(lage: Uebertragungslage?): Laufbericht {
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            lage?.ziele == null -> u.ausfall(waechter, "Displays nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(lage, alle)
        }
    }

    private fun bewerten(lage: Uebertragungslage, alle: Grundlinien): Laufbericht {
        val soll = runCatching { n5ImSoll() }.getOrNull()
        val b = UebertragungBewerter.bewerten(alle.von(waechter), lage, soll, u.uhr.wandMs(), u.uhr.laufMs())
        val gespeichert = !b.geaendert || u.ablage.schreiben(alle.mit(waechter, b.grundlinie)).isSuccess
        if (b.ersterLauf) u.zustand(waechter, grundlinientext(offene(b.grundlinie).size))
        b.zeilen.forEach { u.zustand(waechter, it) }
        b.meldungen.forEach { u.ereignis(ereignis(it)) }
        b.pruefenInMs?.let { ms -> runCatching { nachpruefen(ms) } }
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, berichtstext(lage, b), b.meldungen.size)
    }

    private fun ereignis(m: Uebertragungsmeldung): Ereignis {
        val s = m.sitzung
        val display = if (s.art == Displayart.AUFNAHME) {
            emptyMap()
        } else {
            mapOf(NAME to s.name, SICHER to SensorWaechter.wert(s.sicher)) +
                (s.aufloesung?.let { mapOf(AUFLOESUNG to it) } ?: emptyMap())
        }
        val bildschirm = s.aus?.let { mapOf(BILDSCHIRM to if (it) WERT_AUS else WERT_AN) } ?: emptyMap()
        val nutzlast = mapOf(
            ZIEL to s.schluessel,
            DISPLAYART to s.art.text,
            GESPERRT to SensorWaechter.wert(s.gesperrt),
            BILDSCHIRMAUFNAHME to SensorWaechter.wert(s.n5),
        ) + display + bildschirm
        val art = Ereignisart.BILDSCHIRM_UEBERTRAGUNG
        return Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, m.stufe)
    }

    /**
     * „Vertrauen“ (mit frischer PIN): das Display [schluessel] (offen oder in der Liste) gilt als eigenes – gebunden
     * an seinen Schlüssel (Name, Größe, Hersteller-Kennung, Präsentations-Flag) und seine Art. Eine Bildschirmaufnahme
     * lässt sich nicht vertrauen. Die offene Sitzung zählt ab jetzt als vertraut (keine Endzeile).
     */
    override fun bestaetigen(schluessel: String, nachweis: String): Boolean {
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        val g = alle?.von(waechter)
        val s = g?.let { sitzung(it, schluessel) }?.takeIf { it.art != Displayart.AUFNAHME }
        val neu = if (g != null && s != null) vertraut(g, s) else null
        val ok = alle != null && neu != null && u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        if (ok) u.zustand(waechter, "als Display vertraut ($nachweis): „${s?.name}“ (${s?.art?.text})")
        return ok
    }

    private fun vertraut(g: Grundlinie, s: Zielsitzung): Grundlinie {
        val v = Vertrauensmerkmal(s.art, s.name, s.breite, s.hoehe, u.uhr.wandMs())
        val offenSchluessel = OFFEN + s.schluessel
        val offen = g.namen[offenSchluessel]?.let(Zielsitzung::lesen)
            ?.let { mapOf(offenSchluessel to it.copy(grund = Ohnemeldung.VERTRAUT).text) } ?: emptyMap()
        val namen = g.namen + mapOf(VERTRAUT + s.schluessel to v.text) + offen
        return g.copy(bekannt = namen.keys.toSortedSet(), gemeldet = g.gemeldet - offenSchluessel, namen = namen)
    }

    private fun berichtstext(lage: Uebertragungslage, b: Uebertragungsbefund): String =
        "Ziele ${lage.ziele?.size} (eingebaut ${lage.eingebaut}), entfernt ${lage.entfernt.size}, gesperrt " +
            "${lage.gesperrt}, Bildschirm aus ${lage.bildschirmAus}, N5 wirksam ${lage.n5Wirksam}, gemeldet " +
            "${b.meldungen.size}, Zeilen ${b.zeilen.size}" +
            (b.pruefenInMs?.let { ", nächste Prüfung in $it ms" } ?: "")

    companion object {
        /**
         * Grundlinien-Schlüssel der offenen und der zuletzt beendeten Sperrphase, der Entfern-Marke und der Lage für
         * die Detailseite.
         */
        const val PHASE: String = "phase"
        const val PHASE_VORHER: String = "phase-vorher-"
        const val MARKE: String = "marke"
        const val STAND: String = "stand"

        /** Präfixe: offene Sitzung, beendete Sitzung (Liste), vertrautes Display, Zeilen-Drossel. */
        const val OFFEN: String = "offen-"
        const val LISTE: String = "l"
        const val VERTRAUT: String = "v-"
        const val DROSSEL: String = "z-"

        private const val WOCHE_MS = 7L * 24 * 60 * 60_000L

        /** Die Sitzung [schluessel]: die offene, sonst die neueste der Liste; `null` = unbekannt. */
        private fun sitzung(g: Grundlinie, schluessel: String): Zielsitzung? =
            g.namen[OFFEN + schluessel]?.let(Zielsitzung::lesen)
                ?: sitzungen(g).firstOrNull { it.schluessel == schluessel }

        /** Alle offenen Sitzungen (auch aus der Grundlinie und vertraute), älteste zuerst. */
        fun offene(g: Grundlinie?): List<Zielsitzung> = g?.namen.orEmpty().filterKeys { it.startsWith(OFFEN) }
            .values.mapNotNull(Zielsitzung::lesen).sortedBy { it.beginnWandMs }

        /**
         * Die Sitzungen für Liste, Zustand und Wochenbericht – beendete und offene, ohne Grundlinie und vertraute,
         * neueste zuerst.
         */
        fun sitzungen(g: Grundlinie?): List<Zielsitzung> = g?.namen.orEmpty()
            .filterKeys { (it.startsWith(LISTE) || it.startsWith(OFFEN)) }.values.mapNotNull(Zielsitzung::lesen)
            .filter { it.grund != Ohnemeldung.GRUNDLINIE && it.grund != Ohnemeldung.VERTRAUT }
            .sortedByDescending { it.beginnWandMs }

        /** Zustandszeile der ersten Grundlinie: Zahl der schon vorhandenen Ziele. */
        fun grundlinientext(n: Int): String = when (n) {
            0 -> "Grundlinie gesetzt: kein zusätzliches Display aktiv"
            1 -> "Grundlinie gesetzt: 1 zusätzliches Display aktiv"
            else -> "Grundlinie gesetzt: $n zusätzliche Displays aktiv"
        }

        /** Merkmale einer Sitzung für die Zustandszeile (je Eintrag eine Kern-Vorlage). */
        fun merkmale(s: Zielsitzung): List<String> = listOfNotNull(
            when (s.gesperrt) {
                true -> BEI_SPERRE
                false -> BEI_ENTSPERRT
                null -> null
            },
            SensorWaechter.BEI_AUS.takeIf { s.gesperrt == true && s.aus == true },
            ausgabe(s),
            N5_GESPERRT.takeIf { s.n5 == true },
            ergebnis(s),
        )

        private fun ausgabe(s: Zielsitzung): String? = when {
            s.art == Displayart.AUFNAHME -> null
            s.sicher == true -> MIT_SICHERER
            s.sicher == false -> OHNE_SICHERE
            else -> null
        }

        private fun ergebnis(s: Zielsitzung): String = when (s.stufe) {
            Meldestufe.GEFAHR -> SensorWaechter.GEMELDET_GEFAHR
            Meldestufe.WARNUNG -> SensorWaechter.GEMELDET_WARNUNG
            Meldestufe.HINWEIS -> SensorWaechter.ALS_HINWEIS
            null -> when (s.grund) {
                Ohnemeldung.SCHON_GEMELDET -> SCHON_IN_SPERRE
                Ohnemeldung.KURZ -> UNTER_2_S
                else -> SensorWaechter.NICHT_GEMELDET
            }
        }

        /** Zustandszeile am Ende einer Sitzung (nur Protokoll, keine Meldung). */
        fun endzeile(s: Zielsitzung, neustart: Boolean = false): String {
            val wie = merkmale(s).joinToString(", ")
            val d = dauer(s)
            return when {
                s.art == Displayart.AUFNAHME && neustart ->
                    "Bildschirmaufnahme mit Vigil im Bild endete mit dem Neustart, zuletzt nach $d ($wie)"
                s.art == Displayart.AUFNAHME -> "Bildschirmaufnahme mit Vigil im Bild beendet nach $d ($wie)"
                neustart -> "Display „${s.name}“ (${s.art.text}) endete mit dem Neustart, zuletzt nach $d ($wie)"
                else -> "Display „${s.name}“ (${s.art.text}) entfernt nach $d ($wie)"
            }
        }

        /**
         * Dauer einer Sitzung, sprachneutral („2 min 5 s“); **I-5 (1.1.1):** über einen Geräteneustart nicht sicher
         * bestimmbar ⇒ „mindestens …“ (Kern-Vorlage, die Oberfläche übersetzt sie).
         */
        fun dauer(s: Zielsitzung): String =
            SensorWaechter.dauer(s.sekunden).let { if (s.mindestens) "$MINDESTENS $it" else it }

        /** I-5: Vorsatz einer nicht sicher bestimmbaren Dauer. */
        const val MINDESTENS: String = "mindestens"

        /** Zustandszeile einer Verbindung unter 2 s (hinzugefügt und gleich wieder entfernt). */
        fun kurzzeile(s: Zielsitzung): String {
            val wie = merkmale(s).joinToString(", ")
            val d = SensorWaechter.dauer(s.sekunden)
            return if (s.art == Displayart.AUFNAHME) {
                "Bildschirmaufnahme mit Vigil im Bild nur $d ($wie)"
            } else {
                "Display „${s.name}“ (${s.art.text}) nur $d vorhanden ($wie)"
            }
        }

        /** Sammelzeile der Drossel: so viele Zeilen zu [name] blieben in der Stunde weg. */
        fun drosselzeile(name: String, weg: Int): String = if (weg == 1) {
            "„$name“: 1 weitere Verbindung nicht einzeln protokolliert"
        } else {
            "„$name“: $weg weitere Verbindungen nicht einzeln protokolliert"
        }

        /**
         * Wochenbericht-Zeile (`Berichtdienst`): neue Ziele der letzten 7 Tage je Lage (gesperrt/entsperrt) – `null`,
         * wenn es keine gab (die Meldungen selbst zählt der Bericht über ihren Titel).
         */
        fun wochenzeile(g: Grundlinie?, jetztWandMs: Long): String? {
            val woche = sitzungen(g).filter { it.beginnWandMs >= jetztWandMs - WOCHE_MS }
            val gesperrt = woche.count { it.gesperrt == true }
            val entsperrt = woche.size - gesperrt
            val teile = listOfNotNull(
                "$gesperrt× bei gesperrtem Gerät".takeIf { gesperrt > 0 },
                "$entsperrt× bei entsperrtem Gerät".takeIf { entsperrt > 0 },
            )
            val text = "Neue Displays und Übertragungen der letzten 7 Tage: ${teile.joinToString(", ")}"
            return text.takeIf { teile.isNotEmpty() }
        }

        const val BEI_SPERRE: String = "bei gesperrtem Gerät"
        const val BEI_ENTSPERRT: String = "bei entsperrtem Gerät"
        const val MIT_SICHERER: String = "mit sicherer Ausgabe"
        const val OHNE_SICHERE: String = "ohne sichere Ausgabe"
        const val N5_GESPERRT: String = "Bildschirmaufnahme gesperrt"
        const val SCHON_IN_SPERRE: String = "in dieser Sperre schon gemeldet"
        const val UNTER_2_S: String = "nicht gemeldet (unter 2 s)"
    }
}
