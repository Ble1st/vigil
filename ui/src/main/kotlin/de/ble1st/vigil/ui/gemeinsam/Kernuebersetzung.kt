package de.ble1st.vigil.ui.gemeinsam

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.kern.auswertung.Dohdienst
import de.ble1st.vigil.kern.auswertung.Netzbefund
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisnamen
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.update.Updateregel
import de.ble1st.vigil.kern.waechter.Appbefund
import de.ble1st.vigil.kern.waechter.Appquelle
import de.ble1st.vigil.kern.waechter.Aufnahmequelle
import de.ble1st.vigil.kern.waechter.Ausweg
import de.ble1st.vigil.kern.waechter.Displayart
import de.ble1st.vigil.kern.waechter.Eingriffsbefund
import de.ble1st.vigil.kern.waechter.Rechtenamen
import de.ble1st.vigil.kern.waechter.Sicherheitstag
import de.ble1st.vigil.kern.waechter.Trackerkategorie
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Wlanband
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanstandard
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
 *
 * **K-1/K-3 (Feature-Test 3, 1.1.3):** vor jeder Anzeige – auch in der deutschen Oberfläche – schreibt [Kernaltform]
 * ältere Kern-Texte in die heutige Form um (Kanal-ID → Anzeigename, `BOOT_COUNT` → Startzähler, Kennungen der Rechte →
 * Namen); sonst bleibt der deutsche Text wörtlich.
 */
object Kernuebersetzung {
    /** Eine Vorlage mit Platzhaltern `{}` und ihre Ressource. */
    class Muster(val vorlage: String, val res: Int) {
        val stellen: Int = vorlage.split(PLATZHALTER).size - 1
        val regex: Regex = Regex(vorlage.split(PLATZHALTER).joinToString("(.+?)") { Regex.escape(it) })

        /** Die Vorlage trennt selbst mit „ · “ – nur dann darf ein Wert den Trenner enthalten. */
        val mitTrenner: Boolean = TRENNER in vorlage

        /** G-1: Die Vorlage trennt selbst mit „; “ (Mängel-, Teil- und Befund-Listen). */
        val mitSemikolon: Boolean = SEMIKOLON in vorlage

        /** G-1: Die Vorlage hat eigenen Text neben Platzhaltern und „; “ (nicht die bloße Verknüpfung „{}; {}“). */
        val eigen: Boolean = vorlage.replace(PLATZHALTER, "").replace(SEMIKOLON, "").isNotBlank()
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
            // E-1: Stichpunkte und Quelle in den Einzelheiten der Meldung „Auffällige App“.
            Appbefund.entries.forEach { put(it.kurz, Appdetailtexte.appbefundKurz(it)) }
            Appquelle.entries.forEach { put(it.text, Appdetailtexte.appquelle(it)) }
            Updateregel.entries.forEach { put(it.titel, Kerntexte.updateregel(it)) }
            Trackerkategorie.entries.forEach { put(it.titel, Kerntexte.trackerkategorie(it)) }
            // F-Eingriffswerkzeuge (1.1.0): Satzteil (Nutzlast `befund`) und Stichwort je Befund.
            Eingriffsbefund.entries.forEach { put(it.text, Eingriffstexte.befund(it)) }
            Eingriffsbefund.entries.forEach { put(it.titel, Eingriffstexte.titel(it)) }
            // F-Kamera/Mikrofon bei Sperre (1.1.0): Etikett der Aufnahmequelle (Nutzlast `aufnahmequelle`).
            Aufnahmequelle.entries.forEach { put(it.text, Sensortexte.quelle(it)) }
            // F-Bildschirmübertragung (1.1.0): Etikett der Art des Ziels (Nutzlast `displayart`, Zustandszeilen).
            Displayart.entries.forEach { put(it.text, Uebertragungstexte.art(it)) }
            // F-WLAN-Wächter (1.1.0): Etiketten der Nutzlast (`sicherheit`, `frueher`, `band`, `wlanstandard`,
            // `befund`).
            Wlansicherheit.entries.forEach { put(it.text, Wlantexte.sicherheit(it)) }
            Wlanband.entries.forEach { put(it.text, Wlantexte.band(it)) }
            Wlanstandard.entries.forEach { put(it.text, Wlantexte.standard(it)) }
            Wlanbefund.entries.forEach { put(it.text, Wlantexte.befund(it)) }
            // F-Netzprotokoll-Auswertung (1.1.0): Etiketten der Nutzlast (`befund`, `dienst`).
            Netzbefund.entries.forEach { put(it.text, Netzauswertungstexte.befund(it)) }
            Dohdienst.entries.forEach { put(it.text, Netzauswertungstexte.dienst(it)) }
            Sicherheitstag.entries.forEach { put(it.titel, Kerntexte.sicherheitstag(it)) }
            meldetitelFest().forEach { (t, r) -> put(t, r) }
            // D-1: rohe Ereignisart-Namen in Kern-Texten (Sammelmeldung „… (ADB_AN) …“) → Anzeigename.
            Ereignisart.entries.forEach { put(it.name, Reaktionstexte.art(it)) }
            // J-3 (Feature-Test 2, 1.1.2): die deutschen Anzeigenamen der Arten (`Ereignisnamen`, wörtlich die deutsche
            // Ressource `ea_*`), der Stufen und der Kiosk-Strengen – ein schon belegter Text behält seine Übersetzung.
            Ereignisart.entries.forEach { dazu(Ereignisnamen.von(it), Reaktionstexte.art(it)) }
            dazu(Stufe.ALLTAG.anzeigename, R.string.stufe_alltag)
            dazu(Stufe.FESTUNG.anzeigename, R.string.stufe_festung)
            dazu(KioskStrenge.STRENG.anzeigename, R.string.ki_streng)
            dazu(KioskStrenge.STANDARD.anzeigename, R.string.ki_standard)
            dazu(KioskStrenge.SCHNELL.anzeigename, R.string.ki_schnell)
            // K-3 (Feature-Test 3, 1.1.3): Anzeigenamen der Kanäle (wie Android sie in den App-Einstellungen zeigt).
            dazu(Meldekanal.GEFAHR.anzeigename, R.string.km_kanal_gefahr)
            dazu(Meldekanal.WARNUNGEN.anzeigename, R.string.km_kanal_warnungen)
            dazu(Meldekanal.BERICHT.anzeigename, R.string.km_kanal_bericht)
            // K-1 (Feature-Test 3, 1.1.3): Namen der gefährlichen Rechte („Kamera“ → „Camera“).
            Rechtenamen.NAMEN.forEach { (kurz, name) -> Rechtetexte.res(kurz)?.let { dazu(name, it) } }
        }
    }

    /** J-3: [text] → [res], wenn der Text noch keine Übersetzung hat. */
    private fun MutableMap<String, Int>.dazu(text: String, res: Int) {
        if (text !in this) put(text, res)
    }

    /**
     * Übersetzt [text] mit [holen] (Ressource + Argumente → Text). Unbekanntes bleibt; [tiefe] begrenzt die
     * Verschachtelung (jeder Platzhalter wird höchstens [TIEFE]-mal weiter zerlegt).
     *
     * E-1/E-2 (Emulator-Nachtest 3, 24.10.2026): Ein Wert reicht nie über den Trenner „ · “, es sei denn, die Vorlage
     * trennt selbst damit – sonst schluckte „Paket {}“ alle folgenden Teile der Einzelheiten („Package p · Quelle keine
     * …“). Passt keine Vorlage, wird Teil für Teil übersetzt. Werte einer Listen-Vorlage ([KERNLISTEN]) werden je
     * Eintrag übersetzt; ist der Zähler einer Vorlage aus [KERNEINZAHL] genau 1, gilt deren Einzahl-Ressource.
     *
     * F-2 (Emulator-Nachtest 4, 24.10.2026): Ein Wert darf den Trenner doch enthalten, wenn er **als Ganzes** eine
     * Vorlage mit Trenner ist ([geschlossen]) – „Ereignisse: 75 (Gefahr 4 · Warnung 39 · Hinweis 32)“ ist „Ereignisse:
     * {} ({})“ mit „Gefahr {} · Warnung {} · Hinweis {}“ als zweitem Wert. Die ganze Zeile geht so vor die Teile; die
     * Einzelheiten „Paket p · Quelle: …“ bleiben getrennt (ihr Rest ist keine Vorlage mit Trenner).
     *
     * G-1 (Emulator-Nachtest 5, 24.10.2026): Dasselbe für den Listentrenner „; “ (Mängel der Auswege, Teile einer
     * Zustandszeile, Befunde): ein Wert reicht nur über „; “, wenn die Vorlage selbst damit trennt oder der Wert als
     * Ganzes eine eigene Vorlage mit „; “ ist – sonst griff „{} Auswege prüfbar – {}“ bzw. „{} – {}“ den ganzen Rest
     * „…; Schlüssel nicht attestierbar – nur Software, …“ und ließ ihn deutsch. Die Liste wird dann über „{}; {}“ je
     * Teil übersetzt.
     */
    @Suppress("ReturnCount") // exakter Treffer, erste passende Vorlage, Teile, sonst unverändert
    fun uebersetzen(roh: String, holen: (Int, Array<String>) -> String, tiefe: Int = 0): String {
        if (roh.isBlank() || tiefe > TIEFE) return roh
        // K-1/K-3 (1.1.3): ältere Kern-Texte zuerst in die heutige Form (nur einmal, auf der obersten Ebene).
        val text = if (tiefe == 0) Kernaltform.umschreiben(roh) else roh
        exakt[text]?.let { return holen(it, emptyArray()) }
        val treffer = muster.firstNotNullOfOrNull { m ->
            m.regex.matchEntire(text)?.groupValues?.drop(1)
                ?.takeIf { roh -> roh.all { w -> erlaubt(m, w) } }?.let { m to it }
        }
        if (treffer != null) {
            val (m, roh) = treffer
            val liste = m.res in KERNLISTEN
            val werte = roh.map { w ->
                if (liste) {
                    w.split(LISTE).joinToString(LISTE) { recht(m.res, it, holen) ?: uebersetzen(it, holen, tiefe + 1) }
                } else {
                    uebersetzen(w, holen, tiefe + 1)
                }
            }
            val res = KERNEINZAHL[m.res]?.takeIf { (stelle, _) -> roh.getOrNull(stelle) == EINS }?.second ?: m.res
            return holen(res, werte.toTypedArray())
        }
        if (TRENNER in text) return text.split(TRENNER).joinToString(TRENNER) { uebersetzen(it, holen, tiefe + 1) }
        return text
    }

    /**
     * **K-1 (Feature-Test 3, 1.1.3):** in den Vorlagen mit Rechte-Liste ([RECHTELISTEN]) ein Recht über seine eigene
     * Ressource ([Rechtetexte]) – „Kamera“ ist dort das Recht („Camera“), nicht das Wort der Sensorwache („camera“).
     */
    private fun recht(res: Int, teil: String, holen: (Int, Array<String>) -> String): String? =
        if (res in RECHTELISTEN) rechte[teil]?.let { holen(it, emptyArray()) } else null

    /** K-1: deutscher Name eines Rechts → Ressource. */
    private val rechte: Map<String, Int> by lazy {
        Rechtenamen.NAMEN.entries.mapNotNull { (kurz, name) -> Rechtetexte.res(kurz)?.let { name to it } }.toMap()
    }

    /** K-1: Vorlagen, deren Liste Rechte nennt („Rechte entzogen: p (Kamera, Mikrofon)“, Mitteilung dazu). */
    private val RECHTELISTEN: Set<Int> = setOf(R.string.km_rechte_entzogen, R.string.km_bn_rechte_text)

    /** G-2: Ist [text] als Ganzes ein bekannter Kern-Text (Wächtername, Quelle, fester Titel)? */
    fun bekannt(text: String): Boolean = text in exakt

    /** E-1/F-2/G-1: Darf [wert] als Wert von [m] über einen Trenner („ · “, „; “) reichen? */
    private fun erlaubt(m: Muster, wert: String): Boolean =
        (m.mitTrenner || TRENNER !in wert || geschlossen(wert)) &&
            (m.mitSemikolon || SEMIKOLON !in wert || listeGeschlossen(wert))

    /** F-2: [wert] ist als Ganzes eine Vorlage, die selbst mit „ · “ trennt („Gefahr {} · Warnung {} · Hinweis {}“). */
    private fun geschlossen(wert: String): Boolean = muster.any { it.mitTrenner && it.regex.matches(wert) }

    /** G-1: [wert] ist als Ganzes eine eigene Vorlage mit „; “ („{} Einträge gesichert; {}“, nicht „{}; {}“). */
    private fun listeGeschlossen(wert: String): Boolean =
        muster.any { it.mitSemikolon && it.eigen && it.regex.matches(wert) }

    /** Der Übersetzer der aktuellen Oberflächen-Sprache (Deutsch: unverändert). */
    @Suppress("SpreadOperator") // getString nimmt die Werte nur als vararg
    @Composable
    fun uebersetzer(): (String) -> String {
        val k = LocalResources.current
        val deutsch = stringResource(R.string.ue_sprache) == DEUTSCH
        return remember(k, deutsch) {
            if (deutsch) {
                { t: String -> Kernaltform.umschreiben(t) }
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
    private const val TRENNER = " · "
    private const val SEMIKOLON = "; "
    private const val LISTE = ", "
    private const val EINS = "1"
    private const val MARKE = "\u0001"
    private const val DEUTSCH = "de"
    private const val TIEFE = 6
}

/** [text] (ein deutscher Kern-Text) in der Sprache der Oberfläche; ohne Zuordnung unverändert. */
@Composable
fun kernText(text: String): String = Kernuebersetzung.uebersetzer()(text)
