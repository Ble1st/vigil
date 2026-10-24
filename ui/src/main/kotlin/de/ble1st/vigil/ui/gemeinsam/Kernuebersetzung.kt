package de.ble1st.vigil.ui.gemeinsam

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.update.Updateregel
import de.ble1st.vigil.kern.waechter.Appbefund
import de.ble1st.vigil.kern.waechter.Ausweg
import de.ble1st.vigil.kern.waechter.Sicherheitstag
import de.ble1st.vigil.kern.waechter.Trackerkategorie
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.waechter.Reaktionstexte

/**
 * **Anzeige-Übersetzung deutscher Kern-Texte** (B-3/B-7, Emulatortest 23.10.2026). `:kern`, `:waechter`,
 * `:laufzeit` und `:app` schreiben Befunde, Ausfälle und Sicherheitszeilen als deutschen Klartext – vieles davon steht
 * im signierten, verketteten Protokoll (`protokoll.jsonl`) und **bleibt** dort unverändert (Beleg, Hash-Kette). Die
 * Oberfläche übersetzt nur beim **Anzeigen**:
 *
 * 1. **Ganzer Text bekannt** ([exakt]): Wächtertitel, Meldungstitel ohne Namen, App-Befunde, Ausweg-, Regel-,
 *    Tracker- und Sicherheitsprotokoll-Titel aus den Enums von `:kern` (dieselben Ressourcen wie [Kerntexte]), rohe
 *    Ereignisart-Namen (D-1) sowie die Vorlagen ohne Platzhalter aus [KERNMUSTER].
 * 2. **Vorlage passt** ([KERNMUSTER], in Reihenfolge, dazu die Meldungstitel mit App-Namen): jeder Platzhalter `{}`
 *    wird selbst wieder übersetzt (verschachtelte Texte wie „Grundlinie gesetzt: 3 Einträge, davon 0 Dritt-Apps“).
 * 3. **Sonst** bleibt der Kern-Text stehen (Fallback, nie ein leerer oder falscher Text).
 *
 * In der deutschen Oberfläche wird nichts umgerechnet ([uebersetzer] gibt den Text unverändert zurück) – die deutsche
 * Darstellung ist damit garantiert dieselbe wie vorher. `KernuebersetzungTest` sichert: deutsche Ressource = Vorlage,
 * englische Ausgabe ohne deutsche Reste für den Korpus des Emulatortests und für die Vorlagen der Erzeuger-Quelltexte.
 */
object Kernuebersetzung {
    /** Eine Vorlage mit Platzhaltern `{}` und ihre Ressource. */
    class Muster(val vorlage: String, val res: Int) {
        val stellen: Int = vorlage.split(PLATZHALTER).size - 1
        val regex: Regex = Regex(vorlage.split(PLATZHALTER).joinToString("(.+?)") { Regex.escape(it) })
    }

    /** Alle Vorlagen mit Platzhalter, in Prüfreihenfolge: Kern-Vorlagen, dann Meldungstitel mit Namen. */
    val muster: List<Muster> by lazy {
        KERNMUSTER.filter { PLATZHALTER in it.first }.map { (v, r) -> Muster(v, r) } + meldetitelMitNamen()
    }

    /** Ganze Texte ohne Platzhalter → Ressource. */
    val exakt: Map<String, Int> by lazy {
        buildMap {
            KERNMUSTER.filterNot { PLATZHALTER in it.first }.forEach { (v, r) -> put(v, r) }
            Waechter.entries.forEach { put(it.titel, Kerntexte.waechter(it)) }
            Ausweg.entries.forEach { put(it.titel, Kerntexte.ausweg(it)) }
            Appbefund.entries.forEach { put(it.text, Kerntexte.appbefund(it)) }
            Updateregel.entries.forEach { put(it.titel, Kerntexte.updateregel(it)) }
            Trackerkategorie.entries.forEach { put(it.titel, Kerntexte.trackerkategorie(it)) }
            Sicherheitstag.entries.forEach { put(it.titel, Kerntexte.sicherheitstag(it)) }
            meldetitelFest().forEach { (t, r) -> put(t, r) }
            // D-1: rohe Ereignisart-Namen in Kern-Texten (Sammelmeldung „… (ADB_AN) …“) → Anzeigename.
            Ereignisart.entries.forEach { put(it.name, Reaktionstexte.art(it)) }
        }
    }

    /**
     * Übersetzt [text] mit [holen] (Ressource + Argumente → Text). Unbekanntes bleibt; [tiefe] begrenzt die
     * Verschachtelung (jeder Platzhalter wird höchstens [TIEFE]-mal weiter zerlegt).
     */
    @Suppress("ReturnCount") // exakter Treffer, erste passende Vorlage, sonst unverändert
    fun uebersetzen(text: String, holen: (Int, Array<String>) -> String, tiefe: Int = 0): String {
        if (text.isBlank() || tiefe > TIEFE) return text
        exakt[text]?.let { return holen(it, emptyArray()) }
        for (m in muster) {
            val treffer = m.regex.matchEntire(text) ?: continue
            val werte = treffer.groupValues.drop(1).map { uebersetzen(it, holen, tiefe + 1) }
            return holen(m.res, werte.toTypedArray())
        }
        return text
    }

    /** Der Übersetzer der aktuellen Oberflächen-Sprache (Deutsch: unverändert). */
    @Suppress("SpreadOperator") // getString nimmt die Werte nur als vararg
    @Composable
    fun uebersetzer(): (String) -> String {
        val k = LocalResources.current
        val deutsch = stringResource(R.string.ue_sprache) == DEUTSCH
        return remember(k, deutsch) {
            if (deutsch) {
                { t: String -> t }
            } else {
                { t: String -> uebersetzen(t, { r, a -> k.getString(r, *a) }) }
            }
        }
    }

    /** Meldungstitel ohne Wert (z. B. „USB-Debugging ist an“) → Ressource. */
    private fun meldetitelFest(): Map<String, Int> = Ereignisart.entries.flatMap { art ->
        beispiele(art, null).mapNotNull { e ->
            val l = Kerntexte.meldetitel(e)?.takeIf { it.arg == null } ?: return@mapNotNull null
            runCatching { Meldetexte.fuer(e).titel }.getOrNull()?.let { it to l.res }
        }
    }.toMap()

    /** Meldungstitel mit App-Namen (z. B. „Auffällige App: {}“) als Vorlage. */
    private fun meldetitelMitNamen(): List<Muster> = Ereignisart.entries.flatMap { art ->
        beispiele(art, MARKE).mapNotNull { e ->
            val l = Kerntexte.meldetitel(e)?.takeIf { it.arg == MARKE } ?: return@mapNotNull null
            val titel = runCatching { Meldetexte.fuer(e).titel }.getOrNull()?.takeIf { MARKE in it }
            titel?.let { Muster(it.replace(MARKE, PLATZHALTER), l.res) }
        }
    }.distinctBy { it.vorlage }

    /** Beispiel-Ereignisse je Art – mit beiden Richtungen bzw. Schritten, wo der Titel davon abhängt. */
    private fun beispiele(art: Ereignisart, name: String?): List<Ereignis> =
        listOf("x", "hinzu", "angelegt").mapNotNull { wert ->
            runCatching {
                val n = art.pflicht.associateWith { wert } + (name?.let { mapOf(NAME to it) } ?: emptyMap())
                Ereignis(art, 1, 1, "Quelle", n)
            }.getOrNull()
        }

    private const val PLATZHALTER = "{}"
    private const val MARKE = "\u0001"
    private const val DEUTSCH = "de"
    private const val TIEFE = 4
}

/** [text] (ein deutscher Kern-Text) in der Sprache der Oberfläche; ohne Zuordnung unverändert. */
@Composable
fun kernText(text: String): String = Kernuebersetzung.uebersetzer()(text)
