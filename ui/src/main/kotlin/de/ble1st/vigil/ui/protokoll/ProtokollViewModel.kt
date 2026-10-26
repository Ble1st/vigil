package de.ble1st.vigil.ui.protokoll

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.protokoll.Neubeginn
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Was `ui.protokoll` von außen braucht; `:app` implementiert es (Plan §2.2). E-108/M1: das Löschen verlangt
 * einen frischen PIN-Nachweis im selben Vorgang – dafür erbt die Seite die [NachweisAbhaengigkeiten].
 */
interface ProtokollAbhaengigkeiten : NachweisAbhaengigkeiten, de.ble1st.vigil.ui.gemeinsam.Lagebeobachtung {
    /** Alle Zeilen der Kette in Schreibreihenfolge, **einmal je Ansicht** gelesen; `null` = nicht lesbar. */
    suspend fun protokollZeilen(): List<Kettenzeile>?

    /** Kettenprüfung (INTAKT/ABBRUCH/BRUCH/nicht prüfbar); `null` = nicht lesbar. */
    suspend fun protokollBefund(): Kettenbefund?

    /**
     * E-108/M1: löscht das Protokoll endgültig (auch Archiv) – nur mit frischer PIN im selben Vorgang
     * (`Nachweisstelle.mitPin` in `:app`); die nächste Zeile beginnt eine neue Kette.
     */
    suspend fun protokollLoeschenMitPin(pin: CharArray): Pinantwort
}

/** Bedienungen der Protokoll-Seite (Tests und Bilder ohne ViewModel). */
class Protokollaktionen(
    val typ: (Typfilter) -> Unit = {},
    val stufe: (Stufenfilter) -> Unit = {},
    val mehr: () -> Unit = {},
    val detail: (Kettenzeile?) -> Unit = {},
    val neuLaden: () -> Unit = {},
    val loeschenDialog: (Boolean) -> Unit = {},
    val loeschen: () -> Unit = {},
)

/** Filter nach Eintragstyp (gruppiert); SONSTIGE fängt auch unbekannte Typen späterer Versionen. */
enum class Typfilter(@param:StringRes val titel: Int, val typen: Set<Eintragstyp>) {
    ALLE(R.string.prot_alle, emptySet()),
    SICHERHEIT(R.string.prot_sicherheit, setOf(Eintragstyp.SICHERHEIT)),
    AENDERUNG(R.string.prot_aenderung, setOf(Eintragstyp.VORGANG, Eintragstyp.SCHRITT)),
    EREIGNIS(R.string.prot_ereignis, setOf(Eintragstyp.EREIGNIS, Eintragstyp.ZUSAMMENFASSUNG, Eintragstyp.REAKTION)),
    ZUSTAND(R.string.prot_zustand, setOf(Eintragstyp.WAECHTER, Eintragstyp.SELBSTTEST)),
    SONSTIGE(R.string.prot_sonstige, setOf(Eintragstyp.KUERZUNG, Eintragstyp.BERICHT)),
    ;

    fun passt(z: Kettenzeile): Boolean = when (this) {
        ALLE -> true
        SONSTIGE -> entries.filter { it != ALLE && it != SONSTIGE }.none { z.typ in it.namen }
        else -> z.typ in namen
    }

    private val namen: Set<String> get() = typen.mapTo(mutableSetOf()) { it.name }
}

/** Filter nach Meldestufe (Ereignisse; Wächter-Ausfall = Warnung, Zustand = Hinweis). */
enum class Stufenfilter(@param:StringRes val titel: Int, val stufe: Meldestufe?) {
    ALLE(R.string.prot_alle, null),
    GEFAHR(R.string.prot_gefahr, Meldestufe.GEFAHR),
    WARNUNG(R.string.prot_warnung, Meldestufe.WARNUNG),
    HINWEIS(R.string.prot_hinweis, Meldestufe.HINWEIS),
}

/**
 * Zustand der Protokoll-Seite: die einmal gelesenen [zeilen] (Cache je Ansicht), Filter und wie viele der
 * gefilterten Zeilen sichtbar sind (seitenweise, [ProtokollViewModel.SEITE]).
 */
data class ProtokollZustand(
    val zeilen: List<Kettenzeile>? = null,
    val gelesen: Boolean = false,
    val befund: Kettenbefund? = null,
    val typ: Typfilter = Typfilter.ALLE,
    val stufe: Stufenfilter = Stufenfilter.ALLE,
    val sichtbar: Int = ProtokollViewModel.SEITE,
    val detail: Kettenzeile? = null,
    val loeschenOffen: Boolean = false,
) {
    /** Gefiltert, neueste zuerst. */
    val gefiltert: List<Kettenzeile>
        get() = zeilen.orEmpty().asReversed().filter { typ.passt(it) && stufePasst(it) }

    private fun stufePasst(z: Kettenzeile): Boolean = stufe.stufe == null || stufeVon(z) == stufe.stufe

    val seite: List<Kettenzeile> get() = gefiltert.take(sichtbar)

    companion object {
        /** Meldestufe einer Zeile, soweit sie eine hat. */
        fun stufeVon(z: Kettenzeile): Meldestufe? = Eintraege.alsEreignis(z)?.stufe
            ?: Eintraege.alsWaechterbefund(z)?.let {
                when (it.art) {
                    Befundart.AUSFALL -> Meldestufe.WARNUNG
                    Befundart.ZUSTAND -> Meldestufe.HINWEIS
                    Befundart.IN_ORDNUNG -> null
                }
            }

        /**
         * Kurzer Text einer Zeile für die Liste (der volle Inhalt steht im Detail). M3-Befund 8: lesbar statt
         * Rohkennungen – Herkunft und Ergebnis als Wort, Katalog-IDs über [name] als Klartextname (unbekannt ⇒ ID).
         * Feature-Test 4 (1.1.4): Sicherheitszeilen gehen durch [kern] (die Übersetzung der Kern-Texte) – so steht der
         * Löschvermerk nach „Protokoll löschen“ in der Sprache der Oberfläche; Unbekanntes bleibt wörtlich.
         * **O-1 (Feature-Test 5, 1.1.5):** der Löschvermerk steht ganz da (ohne die Kürzung auf [KURZ] Zeichen) – nur
         * seine Prüfwerte gekürzt ([hashKurz]); vorher fiel „– mit gelöscht: …“ hinter „…“ weg.
         */
        fun kurz(z: Kettenzeile, name: (String) -> String = { it }, kern: (String) -> String = { it }): String =
            if (z.typ == Eintragstyp.SICHERHEIT.name && Neubeginn.ist(z)) {
                kern(hashKurz(z.inhalt))
            } else {
                gekuerzt(z, name, kern)
            }

        /** [kurz] für alle Zeilen außer dem Löschvermerk: lesbar und auf [KURZ] Zeichen gekürzt. */
        private fun gekuerzt(z: Kettenzeile, name: (String) -> String, kern: (String) -> String): String {
            val vorgang = if (z.typ == Eintragstyp.VORGANG.name || z.typ == Eintragstyp.SCHRITT.name) {
                runCatching { Eintraege.json.decodeFromString(Protokollzeile.serializer(), z.inhalt) }.getOrNull()
            } else {
                null
            }
            val text = when {
                vorgang != null -> listOfNotNull(
                    HERKUNFT[vorgang.herkunft.name] ?: wort(vorgang.herkunft.name),
                    wort(vorgang.ergebnis),
                    vorgang.id?.let { "${name(it)} ${if (vorgang.an == true) "an" else "aus"}" },
                    vorgang.text.ifEmpty { null },
                ).joinToString(" · ")
                // M5-D3-Befund 4: der Klartext-Titel der Art (Meldetexte), nie aus dem Enum-Namen gebaut.
                else -> Eintraege.alsEreignis(z)?.let { "${Meldetexte.fuer(it).titel} (${wort(it.stufe.name)})" }
                    ?: Eintraege.alsWaechterbefund(z)?.let { befundKurz(it.quelle, wort(it.art.name), it.text) }
                    ?: if (z.typ == Eintragstyp.SICHERHEIT.name) kern(z.inhalt) else z.inhalt
            }
            return if (text.length > KURZ) text.take(KURZ) + "…" else text
        }

        /** Herkunft eines Vorgangs als Wort. */
        private val HERKUNFT = mapOf(
            "OBERFLAECHE" to "App",
            "KACHEL" to "Kachel",
            "ABGLEICH" to "Abgleich",
            "REAKTION" to "Reaktion",
            "UEBERNAHME" to "Übernahme",
        )

        /** Wörter für Entscheidungen, Schrittergebnisse, Stufen, Befundarten (sonst klein, mit Leerzeichen). */
        private val WOERTER = mapOf(
            "AUSFUEHREN" to "ausgeführt",
            "NICHTS_ZU_TUN" to "nichts zu tun",
            "VERWEIGERT" to "verweigert",
            "BRAUCHT_BESTAETIGUNG" to "Rückfrage",
            "BRAUCHT_FRISCHE_PIN" to "braucht PIN",
            "ABGEBROCHEN" to "abgebrochen",
            "GESETZT" to "gesetzt",
            "NUR_SOLL" to "nur Soll",
            "NICHT_UNTERSTUETZT" to "nicht unterstützt",
            "ABWEICHUNG" to "weicht ab",
            "UNLESBAR" to "nicht lesbar",
            "NICHT_AUSGEFUEHRT" to "nicht ausgeführt",
            "FEHLER" to "Fehler",
            "GEFAHR" to "Gefahr",
            "WARNUNG" to "Warnung",
            "HINWEIS" to "Hinweis",
            "AUSFALL" to "Ausfall",
            "ZUSTAND" to "Zustand",
            "IN_ORDNUNG" to "wieder in Ordnung",
        )

        fun wort(roh: String): String = WOERTER[roh] ?: roh.lowercase().replace('_', ' ')

        /**
         * Befundzeile „Wächter: Art – Text“; 0.8.1-Nachtest Befund 4: sagt der Text nichts über die Art hinaus (leer
         * oder gleich, z. B. „wieder in Ordnung“), steht die Art nur einmal da.
         */
        fun befundKurz(quelle: String, art: String, text: String): String =
            if (text.isBlank() || text.trim().equals(art, ignoreCase = true)) {
                "$quelle: $art"
            } else {
                "$quelle: $art – $text"
            }

        /**
         * **O-1 (Feature-Test 5, 1.1.5):** Inhalt einer Zeile für das Detail in der Sprache der Oberfläche – nur
         * Sicherheitszeilen mit Vorlage (wie in der Liste, [kern]); `null` = keine Übersetzung (deutsch, ohne Vorlage
         * oder anderer Typ) – dann zeigt das Detail nur den Rohtext. Sonst steht der Rohtext als „Original“ darunter.
         */
        fun inhaltUebersetzt(z: Kettenzeile, kern: (String) -> String): String? =
            if (z.typ == Eintragstyp.SICHERHEIT.name) kern(z.inhalt).takeIf { it != z.inhalt } else null

        /** Jeder SHA-256-Wert (64 Hex) auf [HASH_KURZ] Zeichen + „…“ (Liste; das Detail zeigt ihn ganz). */
        fun hashKurz(text: String): String = HASH64.replace(text) { it.value.take(HASH_KURZ) + "…" }

        private val HASH64 = Regex("(?<![0-9a-f])[0-9a-f]{64}(?![0-9a-f])")
        private const val HASH_KURZ = 12
        private const val KURZ = 140
    }
}

/**
 * Protokoll-Seite (Plan §3.4 `Protokoll`, §4.4): Kettenstatus oben, Liste neueste zuerst mit Laufnummer, Filter nach
 * Typ und Stufe, Detail mit allen Feldern. Gelesen wird **einmal je Ansicht** (beim Öffnen und auf „neu laden“) –
 * Filter und weitere Seiten arbeiten auf dem Cache, nie je Zeile auf der Datei.
 */
class ProtokollViewModel(private val abh: ProtokollAbhaengigkeiten) : ViewModel() {
    /** E-97: Änderungszähler der Lage (Protokollzeilen). */
    val lageStand: kotlinx.coroutines.flow.StateFlow<Long> get() = abh.lageStand

    private val zustand = MutableStateFlow(ProtokollZustand())
    val stand: StateFlow<ProtokollZustand> = zustand.asStateFlow()

    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    /** E-108/M1: der Nachweis-Fluss für das Löschen (frische PIN im selben Vorgang). */
    val fluss = Nachweisfluss(abh, viewModelScope) { fertig() }

    fun laden() {
        viewModelScope.launch {
            val z = abh.protokollZeilen()
            val b = abh.protokollBefund()
            zustand.update { it.copy(zeilen = z, befund = b, gelesen = true, sichtbar = SEITE) }
        }
    }

    fun typ(t: Typfilter) = zustand.update { it.copy(typ = t, sichtbar = SEITE) }

    fun stufe(s: Stufenfilter) = zustand.update { it.copy(stufe = s, sichtbar = SEITE) }

    fun mehr() = zustand.update { it.copy(sichtbar = it.sichtbar + SEITE) }

    fun detail(z: Kettenzeile?) = zustand.update { it.copy(detail = z) }

    fun loeschenDialog(offen: Boolean) = zustand.update { it.copy(loeschenOffen = offen) }

    /**
     * E-108/M1: erst die Bestätigung (Dialog), dann die frische PIN im selben Vorgang – ohne PIN kein Löschen.
     * Nach bestandenem Nachweis liest die Seite neu.
     */
    fun loeschen() {
        fluss.mitPin { pin -> abh.protokollLoeschenMitPin(pin) }
    }

    private fun fertig() {
        if (fluss.zuletztBestanden) laden()
    }

    companion object {
        const val SEITE: Int = 50
    }
}
