package de.ble1st.vigil.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.betrieb.Signaturstatus
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.waechter.App
import de.ble1st.vigil.kern.waechter.Appbefund
import de.ble1st.vigil.kern.waechter.Appdetail
import de.ble1st.vigil.kern.waechter.Appquelle
import de.ble1st.vigil.kern.waechter.Bootregel
import de.ble1st.vigil.kern.waechter.BootspurBewerter
import de.ble1st.vigil.kern.waechter.DisplaysperreBewerter
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.HerkunftBewerter
import de.ble1st.vigil.kern.waechter.Kennung
import de.ble1st.vigil.kern.waechter.Kennungen
import de.ble1st.vigil.kern.waechter.SicherheitslogBewerter
import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag
import de.ble1st.vigil.kern.waechter.Sicherheitstag
import de.ble1st.vigil.kern.waechter.Sperrlage
import de.ble1st.vigil.kern.waechter.Sperrstufe
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.einstellungen.Betriebsbild
import de.ble1st.vigil.ui.einstellungen.InfoInhalt
import de.ble1st.vigil.ui.gemeinsam.KERNEINZAHL
import de.ble1st.vigil.ui.gemeinsam.KERNMUSTER
import de.ble1st.vigil.ui.gemeinsam.Kerntexte
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.protokoll.SicherheitsprotokollInhalt
import de.ble1st.vigil.ui.protokoll.SicherheitsprotokollZustand
import de.ble1st.vigil.ui.protokoll.Sicherheitsprotokolllage
import de.ble1st.vigil.ui.protokoll.Sicherheitszeile
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import de.ble1st.vigil.ui.waechter.Detailfelder
import de.ble1st.vigil.ui.waechter.Grundlinientexte
import de.ble1st.vigil.ui.waechter.Meldung
import de.ble1st.vigil.ui.waechter.MeldungenInhalt
import de.ble1st.vigil.ui.waechter.MeldungenZustand
import de.ble1st.vigil.ui.waechter.Meldungsaktionen
import de.ble1st.vigil.ui.waechter.Reaktionstexte
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

/**
 * **D-1: Texte aus Aufrufen im Quelltext** (`Mitteilung(…)`, `berichten(…)`): je Aufruf die Argumente der obersten
 * Ebene; je Argument die Zeichenketten (mit `+` verbundene zusammen) bzw. eine Konstante der Datei
 * (`const val X = "…"`). Platzhalter `${…}` (auch mit Anführungszeichen darin) bleiben roh stehen (`mitWerten` ersetzt
 * sie). Reicht für die Erzeuger-Quelltexte; kein Kotlin-Parser.
 */
internal object Quelltextaufrufe {
    /** Argumente (roh) jedes Aufrufs `name(` – nicht die Deklaration (`class name(`, `fun name(`). */
    fun argumente(q: String, name: String): List<List<String>> =
        Regex("\\b$name\\(").findAll(q).filterNot { m ->
            val davor = q.substring(maxOf(0, m.range.first - 6), m.range.first)
            davor.endsWith("class ") || davor.endsWith("fun ")
        }.map { m -> teilen(q, m.range.last + 1) }.toList()

    /** Die Zeichenketten-Gruppen eines Arguments (Quelltext zwischen den Anführungszeichen, verbunden). */
    fun texte(arg: String, konstanten: Map<String, String>): List<String> {
        val gruppen = mutableListOf<String>()
        var i = 0
        var aktuell: StringBuilder? = null
        while (i < arg.length) {
            val c = arg[i]
            when {
                c == '"' -> {
                    val ende = stringEnde(arg, i)
                    (aktuell ?: StringBuilder().also { aktuell = it }).append(arg, i + 1, ende - 1)
                    i = ende
                    val weiter = Regex("^\\s*\\+\\s*\"").find(arg.substring(i))
                    if (weiter != null) {
                        i += weiter.value.length - 1
                    } else {
                        gruppen += aktuell.toString()
                        aktuell = null
                    }
                }
                c.isUpperCase() && (i == 0 || !arg[i - 1].isLetterOrDigit() && arg[i - 1] != '.') -> {
                    val wort = Regex("^[A-Z][A-Z0-9_]+").find(arg.substring(i))?.value
                    wort?.let { konstanten[it] }?.let { gruppen += it }
                    i += wort?.length ?: 1
                }
                else -> i++
            }
        }
        return gruppen
    }

    /** `const val X(: String)? = "…" (+ "…")*` der Datei. */
    fun konstanten(q: String): Map<String, String> =
        Regex("const val ([A-Z][A-Z0-9_]*)(?::\\s*String)?\\s*=\\s*").findAll(q).mapNotNull { m ->
            val rest = q.substring(m.range.last + 1).takeWhile { it != '\n' } +
                q.substring(m.range.last + 1).lineSequence().drop(1).firstOrNull().orEmpty()
            texte(rest.substringBefore("const val"), emptyMap()).firstOrNull()?.let { m.groupValues[1] to it }
        }.toMap()

    private fun teilen(q: String, start: Int): List<String> {
        val args = mutableListOf<String>()
        var tiefe = 1
        var i = start
        var anfang = start
        while (i < q.length && tiefe > 0) {
            val c = q[i]
            if (c == '"') {
                i = stringEnde(q, i)
                continue
            }
            if (c in "([{") tiefe++
            if (c in ")]}") tiefe--
            if (tiefe == 0 || c == ',' && tiefe == 1) {
                args += q.substring(anfang, i)
                anfang = i + 1
            }
            i++
        }
        return args.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** Index hinter dem schließenden `"` der Zeichenkette ab [start] (mit `${…}` samt inneren Zeichenketten). */
    private fun stringEnde(q: String, start: Int): Int {
        var i = start + 1
        while (i < q.length) {
            when {
                q[i] == '\\' -> i += 2
                q[i] == '"' -> return i + 1
                q.startsWith("\${", i) -> i = platzhalterEnde(q, i + 2)
                else -> i++
            }
        }
        return i
    }

    /** Index hinter dem `}` eines Platzhalters `${…}`, dessen Inhalt bei [start] beginnt. */
    private fun platzhalterEnde(q: String, start: Int): Int {
        var tiefe = 1
        var i = start
        while (i < q.length && tiefe > 0) {
            if (q[i] == '"') {
                i = stringEnde(q, i)
                continue
            }
            if (q[i] == '{') tiefe++
            if (q[i] == '}') tiefe--
            i++
        }
        return i
    }
}

/** Englische Anzeige eines deutschen Kern-Texts (wie `kernText` in englischer Oberfläche). */
private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

/**
 * Deutsche Wörter und Zeichen, die in einer englischen Anzeige nicht stehen dürfen (B-7). Bewusst nur eindeutig
 * deutsche Wörter – Namen, Pakete, Katalog-IDs und Zahlen bleiben erlaubt.
 */
private val DEUTSCH = Regex(
    "[äöüßÄÖÜ]|\\b(nicht|und|oder|gesetzt|Grundlinie|davon|keine|kein|lesbar|schreibbar|Einträge|geprüft|" +
        "gescheitert|übernommen|Geräte|Konten|Zähler|Soll|Wächter|Schritte|eingerichtet|Neustart|Gerät|seit|" +
        "wurde|ist|sind|aus|mit|ohne|nach|vor|bei|Fehlversuch|Displaysperre|Sicherheitsprotokoll|Zustand)\\b",
)

private fun pruefeEnglisch(original: String, anzeige: String) =
    assertTrue("deutscher Rest in „$anzeige“ (aus „$original“)", DEUTSCH.find(anzeige) == null)

/** Alle Texte mit deutschem Rest auf einmal melden (eine Liste statt des ersten Fehlers). */
private fun pruefeAlle(paare: List<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }.map { "„${it.second}“ ⇐ „${it.first}“" }
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

/**
 * **B-7 (Emulatortest 23.10.2026), deutsche Seite:** Jede Vorlage aus [KERNMUSTER] hat eine deutsche Ressource, die mit
 * Werten **wörtlich** die Vorlage ergibt; die Meldetexte der Oberfläche sind wörtlich die von `:kern/Meldetexte`. So
 * kann eine Änderung am Erzeuger-Text die Übersetzung nicht still aushebeln (die Vorlage passt dann nicht mehr und der
 * Korpus- bzw. Quelltext-Test unten wird rot).
 */
@RunWith(RobolectricTestRunner::class)
class KernuebersetzungDeutschTest {
    @Test
    fun `jede Vorlage - deutsche Ressource mit Werten gleich der Vorlage`() {
        KERNMUSTER.forEach { (vorlage, res) ->
            val n = vorlage.split("{}").size - 1
            val werte = Array(n) { "W$it" }
            var i = 0
            val erwartet = Regex("\\{\\}").replace(vorlage) { "W${i++}" }
            assertEquals(vorlage, erwartet, Kontext.getString(res, *werte))
        }
    }

    @Test
    fun `E-2 Einzahl-Ressourcen - deutsch woertlich die Vorlage, Zaehler-Stelle vorhanden`() {
        val vorlagen = KERNMUSTER.associate { (v, r) -> r to v }
        assertTrue(KERNEINZAHL.size >= 30)
        KERNEINZAHL.forEach { (res, einzahl) ->
            val (stelle, eins) = einzahl
            val vorlage = checkNotNull(vorlagen[res]) { "Einzahl ohne Vorlage: $res" }
            val n = vorlage.split("{}").size - 1
            assertTrue(vorlage, stelle in 0 until n)
            val werte = Array(n) { "W$it" }
            assertEquals(vorlage, Kontext.getString(res, *werte), Kontext.getString(eins, *werte))
        }
    }

    @Test
    fun `Vorlagen eindeutig und jede erreichbar - keine fruehere Vorlage verdeckt eine spaetere`() {
        val muster = Kernuebersetzung.muster
        assertEquals(KERNMUSTER.size, KERNMUSTER.map { it.first }.toSet().size)
        muster.forEachIndexed { i, m ->
            var j = 0
            val beispiel = Regex("\\{\\}").replace(m.vorlage) { "Wert${j++}" }
            val erster = muster.indexOfFirst { it.regex.matches(beispiel) }
            assertEquals("„${m.vorlage}“ wird von „${muster[erster].vorlage}“ verdeckt", i, erster)
        }
    }

    @Test
    fun `Meldetexte - deutsche Oberflaeche gleich Kern-Text fuer jede Art`() {
        val varianten = listOf(
            emptyMap(),
            mapOf("name" to "Fremd-App", "text" to "Ein Text", "befund" to "hat kein Startsymbol"),
            mapOf("richtung" to "hinzu", "schritt" to "angelegt", "rolle" to "Browser", "herkunft" to "vor Neustart"),
        )
        Ereignisart.entries.forEach { art ->
            varianten.forEach { extra ->
                val n = art.pflicht.associateWith { "x" } + extra
                val e = Ereignis(art, 1, 1, "Uhr", n)
                val kern = Meldetexte.fuer(e)
                val text = Meldetextlokal.text(e, { r, a -> Kontext.getString(r, *a) }) { it }
                assertEquals("$art $extra", kern.text, text)
                assertEquals("$art $extra", kern.wasTun, Kontext.getString(Meldetextlokal.wasTun(e)))
            }
        }
    }

    @Test
    fun `D-1 deutsche Benachrichtigung - jede Meldung woertlich der Kern-Text, freie Texte unveraendert`() {
        Ereignisart.entries.forEach { art ->
            val e = Ereignis(art, 1, 1, "Uhr", art.pflicht.associateWith { "x" } + mapOf("paket" to "com.x"))
            assertEquals("$art", Meldetexte.fuer(e), Benachrichtigungstexte.meldung(Kontext.resources, e))
        }
        listOf("Sicherheitspatch veraltet", "Ansehen", "Grundlinie nicht lesbar", "Neue App pausiert: Foto")
            .forEach { assertEquals(it, Benachrichtigungstexte.text(Kontext.resources, it)) }
    }

    @Test
    fun `E-1 deutsche Einzelheiten der auffaelligen App - Klartext, Paket einmal, auch fuer die Altform`() {
        val alt = Ereignis(
            Ereignisart.APP_AUFFAELLIG, 1, 1, Waechter.APP_PRUEFUNG.titel,
            mapOf(
                "paket" to "de.ble1st.vigil.testapp", "name" to "Vigil-Testapp", "befund" to Appbefund.SIDELOAD.text,
                "detail" to "Paket de.ble1st.vigil.testapp · Quelle keine (sideload) · Befunde SIDELOAD, OVERLAY, " +
                    "INSTALLIEREN",
            ),
        )
        assertEquals(
            "Paket de.ble1st.vigil.testapp · Quelle: kein Installer (von Hand installiert) · " +
                "Befunde: ohne App-Store, Über anderen Apps einblenden, Unbekannte Apps installieren",
            Benachrichtigungstexte.meldung(Kontext.resources, alt).detail,
        )
        // Die Nummer der Benachrichtigung (Entprell-Schlüssel) hängt nicht am Detail – keine Doppelmeldung.
        assertEquals(alt.schluessel, alt.copy(nutzlast = alt.nutzlast - "detail").schluessel)
    }

    @Test
    fun `E-2 deutscher Wochenbericht - ein Waechter ausgefallen bleibt woertlich`() {
        listOf("1 Wächter ausgefallen", "2 Wächter ausgefallen", "Wächter")
            .forEach { assertEquals(it, Benachrichtigungstexte.text(Kontext.resources, it)) }
    }

    @Test
    fun `deutsche Oberflaeche - Wochenbericht-Zeilen bleiben woertlich`() {
        listOf("Protokollzeilen: 181", "Installer-Herkunft: Vigil-Simulator: 4", "Leihnutzer: Leihnutzer angelegt (2×)")
            .forEach { assertEquals(it, Berichttexte.zeile(it) { t -> t }) }
    }
}

/**
 * **B-7, englische Seite:** der Korpus aus dem Emulatortest (Wächter-Befunde, Ereignistexte, Wochenbericht) und die
 * Vorlagen der Erzeuger-Quelltexte (`u.zustand(waechter, "…")`/`u.ausfall(waechter, "…")` in `:kern/waechter`) werden
 * ohne deutsche Reste angezeigt. Ein neuer Befundtext ohne Vorlage macht diesen Test rot – so bleiben neue Fälle nicht
 * unbemerkt deutsch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class KernuebersetzungEnglischTest {
    @Test
    fun `englische Ressourcen ohne deutsche Reste und mit gleich vielen Werten`() {
        KERNMUSTER.forEach { (vorlage, res) ->
            val n = vorlage.split("{}").size - 1
            val text = Kontext.getString(res, *Array(n) { "1" })
            assertTrue("$vorlage → $text", "{}" !in text && "%" !in text.replace("% ", ""))
            if (vorlage !in ERLAUBT_GLEICH) pruefeEnglisch(vorlage, text)
        }
    }

    @Test
    fun `Korpus des Emulatortests - englisch ohne deutsche Reste`() {
        val korpus = File("src/test/resources/kerntexte/korpus.txt").readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
        assertTrue(korpus.size > 50)
        pruefeAlle(
            korpus.map { zeile ->
                zeile to if (zeile.startsWith(WB)) {
                    Berichttexte.zeile(zeile.removePrefix(WB), ::englisch)
                } else {
                    englisch(zeile)
                }
            },
        )
    }

    @Test
    fun `Erzeuger-Quelltexte der Waechter - englisch ohne deutsche Reste`() {
        val quellen = File("../kern/src/main/kotlin/de/ble1st/vigil/kern/waechter").listFiles().orEmpty()
            .filter { it.extension == "kt" }
        assertTrue(quellen.isNotEmpty())
        val vorlagen = quellen.flatMap { f -> AUFRUF.findAll(f.readText()).map { it.groupValues[1] }.toList() }
        assertTrue(vorlagen.size > 50)
        pruefeAlle(vorlagen.map(::mitWerten).distinct().map { it to englisch(it) })
    }

    @Test
    fun `Beispiele - verschachtelte Texte, rohe Enum-Namen und Fallback`() {
        assertEquals(
            "Baseline set: 3 entries, 0 of them third-party apps",
            englisch("Grundlinie gesetzt: 3 Einträge, davon 0 Dritt-Apps"),
        )
        assertEquals(
            "Boot integrity not attestable (chain not attested, certificates valid)",
            englisch("Boot-Integrität nicht attestierbar (Kette nicht attestiert, Zertifikate gültig)"),
        )
        assertEquals("Identifiers not readable", englisch("Kennungen nicht lesbar"))
        assertEquals("Ganz neuer Text", englisch("Ganz neuer Text"))
    }

    private companion object {
        const val WB = "WB|"
        val AUFRUF = Regex("""\b(?:u\.)?(?:zustand|ausfall)\(\s*waechter\s*,\s*"((?:[^"\\]|\\.)*)"\s*\)""")

        /** Platzhalter `${…}`/`$name` des Quelltexts durch einen Wert ersetzen. */
        fun mitWerten(t: String): String =
            t.replace(Regex("""\$\{[^}]*(\{[^}]*\}[^}]*)*\}"""), "1").replace(Regex("""\$[a-zA-Z_][\w.]*"""), "1")

        /** Vorlagen, deren englischer Text gleich lautet oder bewusst deutsche Kennungen trägt. */
        val ERLAUBT_GLEICH = setOf("{}: {} → {}", "{} – {}", "{}; {}", "{} → {}")
    }
}

/**
 * **C-2…C-5 (Emulator-Nachtest 24.10.2026), Klassen-Schutz:** Die Reste lagen nicht in den Vorlagen, sondern in Wegen
 * daneben – Rollen und Kennungs-Schlüssel der Grundlinie, Meldungstitel ohne festen Titel (Sicherheitsprotokoll),
 * Nutzlast-Schlüssel und Art im Meldungsdetail, Build-Typ der Seite Info. Diese Tests lesen die **Erzeuger-Quelltexte**
 * (`Sicherheitsprotokoll.kt`, `StandardAppsLeser.ROLLEN`, Nutzlast-Schlüssel der Ereignis-Erzeuger), sodass ein neuer
 * Tag, eine neue Rolle oder ein neues Nutzlast-Feld ohne Übersetzung bzw. Beschriftung rot wird.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class KernuebersetzungKlassenTest {
    @Test
    fun `C-3 Meldungstitel ohne festen Titel - englisch ohne deutsche Reste, auch jeder Sicherheitsprotokoll-Text`() {
        val ohneTitel = Ereignisart.entries.mapNotNull { art ->
            val e = Ereignis(art, 1, 1, "Quelle", art.pflicht.associateWith { "x" })
            if (Kerntexte.meldetitel(e) != null) null else runCatching { Meldetexte.fuer(e).titel }.getOrNull()
        }
        assertTrue(ohneTitel.isNotEmpty())
        val quelle = File("../kern/src/main/kotlin/de/ble1st/vigil/kern/waechter/Sicherheitsprotokoll.kt").readText()
        // Ein Text mit „+“ dahinter wird im Erzeuger fortgesetzt: endet er auf einen Trenner („ab – “), folgt ein Wert,
        // sonst ein optionaler Zusatz (der Text allein ist dann schon eine Form).
        val texte = ALARM.findAll(quelle).map { m ->
            val t = mitWerten(m.groupValues[1])
            if (m.groupValues[2].isNotEmpty() && t.endsWith(" ")) "${t}1" else t
        }.toList()
        assertTrue(texte.toString(), texte.size >= 10)
        val titel = ohneTitel + texte.map { t ->
            Meldetexte.fuer(
                Ereignis(Ereignisart.SICHERHEITSPROTOKOLL, 1, 1, "Q", mapOf("tag" to "X", "text" to t)),
            ).titel
        }
        pruefeAlle(titel.distinct().map { it to englisch(it) })
    }

    @Test
    fun `C-2 Rollen der Standard-Apps und Kennungen der Grundlinie - je eine Uebersetzung`() {
        val leser = File("../waechter/src/main/kotlin/de/ble1st/vigil/waechter/StandardAppsLeser.kt").readText()
        val rollen = ROLLE.findAll(leser).map { it.groupValues[1] }.toList()
        assertEquals(rollen.toString(), 5, rollen.size)
        rollen.forEach { r ->
            val res = Grundlinientexte.rolleRes(r)
            assertNotNull("Rolle „$r“ ohne Übersetzung", res)
            pruefeEnglisch(r, Kontext.getString(checkNotNull(res)))
        }
        val werte = listOf("", "0", "1", "2", "off", "opportunistic", "hostname", "dns.google", "225b52700344060b")
        pruefeAlle(
            Kennung.entries.flatMap { k ->
                listOf(k.anzeige to englisch(k.anzeige)) +
                    werte.map { v -> Kennungen.anzeige(k, v).let { it to englisch(it) } }
            },
        )
    }

    @Test
    fun `C-4 jeder Nutzlast-Schluessel der Ereignis-Erzeuger hat eine Beschriftung, englisch ohne deutsche Reste`() {
        val quellen = listOf("kern", "laufzeit", "waechter", "app").flatMap { m ->
            File("../$m/src/main").walkTopDown().filter { it.extension == "kt" }.toList()
        }
        val texte = quellen.map { it.readText() }
        fun konstanten(t: String) = KONSTANTE.findAll(t).map { it.groupValues[1] to it.groupValues[2] }.toList()
        // Auflösung wie der Compiler sie meist trifft: Konstante der Datei, dann die Feldnamen aus `Ereignisart.kt`,
        // sonst eine im Projekt eindeutige Konstante (z. B. `Waechterumgebung.PHASE`).
        val ereignisart = File("../kern/src/main/kotlin/de/ble1st/vigil/kern/ereignis/Ereignisart.kt")
        val ereignisfelder = konstanten(ereignisart.readText()).toMap()
        val eindeutig = texte.flatMap(::konstanten).groupBy({ it.first }, { it.second })
            .filterValues { it.toSet().size == 1 }.mapValues { it.value.first() }
        val schluessel = texte.filter { "Ereignis(" in it }.flatMap { t ->
            val eigen = konstanten(t).toMap()
            NUTZLAST.findAll(t).mapNotNull { m ->
                val n = m.groupValues[1]
                eigen[n] ?: ereignisfelder[n] ?: eindeutig[n]
            }.toList() + LITERAL.findAll(t).map { it.groupValues[1] }.toList()
        }.toSet() - KEINE_NUTZLAST
        assertTrue(schluessel.toString(), schluessel.containsAll(listOf("paket", "reparatur", "ids", "phase")))
        val ohne = schluessel.filter { Detailfelder.feld(it) == null }
        assertTrue("Nutzlast-Schlüssel ohne Beschriftung (Detailfelder): $ohne", ohne.isEmpty())
        Detailfelder.FELDER.values.forEach { pruefeEnglisch("Detailfeld", Kontext.getString(it)) }
    }

    @Test
    fun `D-1 Benachrichtigung jeder Meldungsart - Titel, Text, Was tun und Detail englisch`() {
        val varianten = listOf(
            emptyMap(),
            mapOf("name" to "Fremd-App", "paket" to "com.fremd", "befund" to "hat kein Startsymbol"),
            mapOf("richtung" to "hinzu", "schritt" to "angelegt", "rolle" to "Browser", "herkunft" to "vor Neustart"),
            mapOf("ids" to "auto_time", "reparatur" to "repariert", "phase" to "nach Einführung", "kennung" to "k1"),
            mapOf("text" to "${BootspurBewerter.TEXT_UNERWARTET}${BootspurBewerter.BELEG} – 10-mal in 24 Stunden"),
        )
        val paare = Ereignisart.entries.flatMap { art ->
            varianten.flatMap { extra ->
                val e = Ereignis(art, 1, 1, Waechter.SOLL_ABGLEICH.titel, art.pflicht.associateWith { "x" } + extra)
                val t = Benachrichtigungstexte.meldung(Kontext.resources, e)
                listOfNotNull(t.titel, t.text, t.wasTun, t.detail).map { "$art $extra" to it }
            }
        }
        pruefeAlle(paare)
        val e = Ereignis(
            Ereignisart.SOLL_ABWEICHUNG, 1, 1, Waechter.SOLL_ABGLEICH.titel,
            mapOf("ids" to "auto_time", "reparatur" to "repariert"),
        )
        val t = Benachrichtigungstexte.meldung(Kontext.resources, e)
        assertEquals("Protection deviates from target", t.titel)
        assertEquals("Policies were not as set – repaired.", t.text)
        assertEquals("Policies: auto_time", t.detail)
    }

    @Test
    fun `D-1 Mitteilungen, Berichte und Ausfaelle der Erzeuger-Quelltexte - englisch ohne deutsche Reste`() {
        val quellen = listOf("kern", "laufzeit", "waechter", "app").flatMap { m ->
            File("../$m/src/main").walkTopDown().filter { it.extension == "kt" }.toList()
        }
        val texte = mutableListOf<String>()
        var aufrufe = 0
        quellen.forEach { f ->
            val q = f.readText()
            val konstanten = Quelltextaufrufe.konstanten(q)
            AUFRUFE.forEach { (name, ohne) ->
                Quelltextaufrufe.argumente(q, name).forEach { args ->
                    aufrufe++
                    args.forEachIndexed { i, a ->
                        val benannt = BENANNT.find(a)?.groupValues?.get(1)
                        val weg = if (benannt != null) benannt in OHNE_NAMEN else i in ohne
                        if (!weg) texte += Quelltextaufrufe.texte(a.replace(BENANNT, ""), konstanten).map(::mitWerten)
                    }
                }
            }
            texte += GESUNDHEIT_AUSFALL.findAll(q).map { mitWerten(it.groupValues[1]) }
        }
        // Erzeuger mit Texten aus Enums bzw. Konstanten (nicht als Aufruf-Literal im Quelltext).
        texte += Bootregel.entries.flatMap { listOf(it.titel, it.text) }
        assertTrue("$aufrufe Aufrufe, ${texte.size} Texte", aufrufe >= 15 && texte.size >= 40)
        assertTrue(texte.toString(), "Neue App pausiert: 1" in texte && "Vigil-Update" in texte)
        // Strenger als die Wortliste: jeder Text hat eine Übersetzung (bleibt nicht wörtlich stehen).
        val ohne = texte.distinct().filter { englisch(it) == it && it !in GLEICH_ERLAUBT }
        assertTrue("${ohne.size} ohne Übersetzung:\n" + ohne.joinToString("\n"), ohne.isEmpty())
        pruefeAlle(texte.distinct().map { it to englisch(it) })
        // Rohe Ereignisart-Namen (Sammelmeldung „… (ADB_AN) …“) werden zum Anzeigenamen.
        assertEquals(
            "3 more danger events (${Kontext.getString(Reaktionstexte.art(Ereignisart.ADB_AN))}) were combined.",
            englisch("3 weitere Gefahr-Ereignisse (ADB_AN) wurden zusammengefasst."),
        )
    }

    @Test
    fun `E-1 Einzelheiten jeder Meldungsart - englisch ohne deutsche Reste, ohne Enum-Namen, Paket nur einmal`() {
        val paket = PROBEPAKET
        val proben = einzelheitenProben(paket)
        val paare = proben.flatMap { (art, details) ->
            details.flatMap { d ->
                val n = art.pflicht.associateWith { "x" } + mapOf("paket" to paket, "detail" to d)
                val e = Ereignis(art, 1, 1, "Quelle", n)
                val de = Meldetexte.fuer(e).detail.orEmpty()
                val en = Benachrichtigungstexte.meldung(Kontext.resources, e).detail.orEmpty()
                val seite = englisch(Meldetexte.einzelheiten(e).orEmpty())
                listOf(de, en, seite).forEach { t ->
                    assertTrue("Enum-Name in „$t“ ($art, „$d“)", ENUM.findAll(t).none { it.value !in ROH_ERLAUBT })
                    assertTrue("Paket doppelt in „$t“", t.split(paket).size <= 2)
                }
                listOf("$art $d" to en, "$art $d" to seite)
            }
        }
        pruefeAlle(paare)
        val e = Ereignis(
            Ereignisart.APP_AUFFAELLIG, 1, 1, "Q",
            mapOf("paket" to paket, "befund" to "x", "detail" to proben.getValue(Ereignisart.APP_AUFFAELLIG)[4]),
        )
        assertEquals(
            "Package: $paket · Details: Source: no installer (installed manually) · Findings: no app store, " +
                "Display over other apps, Install unknown apps",
            Benachrichtigungstexte.meldung(Kontext.resources, e).detail,
        )
    }

    @Test
    fun `E-1 Klasse - kein Erzeuger baut Enum-Namen oder toString in Einzelheiten ein`() {
        val quellen = listOf("kern", "laufzeit", "waechter", "app").flatMap { m ->
            File("../$m/src/main").walkTopDown().filter { it.extension == "kt" }.toList()
        }
        val funde = quellen.flatMap { f ->
            val zeilen = f.readLines()
            zeilen.indices.filter { DETAIL_ZUWEISUNG.containsMatchIn(zeilen[it]) }.mapNotNull { i ->
                // Die Anweisung bis zur nächsten Leerzeile bzw. höchstens acht Zeilen.
                val stueck = zeilen.drop(i).take(8).takeWhile { it.isNotBlank() }.joinToString("\n")
                ROHNAME.find(stueck)?.let { "${f.name}:${i + 1}: ${it.value}" }
            }
        }
        assertTrue("Enum-Name/toString in Einzelheiten:\n" + funde.joinToString("\n"), funde.isEmpty())
        assertTrue(ROHNAME.containsMatchIn("\"Befunde ${'$'}{befunde.sorted().joinToString { it.name }}\""))
    }

    @Test
    fun `E-2 Zahlen-Vorlagen - mit einer 1 englisch die Einzahl, auch Watchdog statt Guard`() {
        val reste = KERNMUSTER.map { it.first }.filter { "{}" in it }.flatMap { vorlage ->
            val n = vorlage.split("{}").size - 1
            val einzeln = (0 until n).map { i -> List(n) { j -> if (j == i) "1" else "2" } }
            val belegungen = listOf(List(n) { "1" }) + einzeln
            belegungen.mapNotNull { werte ->
                var k = 0
                val deutsch = Regex("\\{\\}").replace(vorlage) { werte[k++] }
                val en = englisch(deutsch)
                mehrzahlNachEins(en)?.let { "„$en“ ⇐ „$deutsch“ ($it)" }
            }
        }.distinct()
        assertTrue("${reste.size} Mehrzahl nach 1:\n" + reste.joinToString("\n"), reste.isEmpty())
        assertEquals("1 watchdog failed", englisch("1 Wächter ausgefallen"))
        assertEquals("2 watchdogs failed", englisch("2 Wächter ausgefallen"))
        assertEquals("Watchdogs", englisch("Wächter"))
        assertTrue(mehrzahlNachEins("1 guards failed") != null && mehrzahlNachEins("1 of them is ok") == null)
    }

    @Test
    fun `E-2 Begriffe - englische Oberflaeche einheitlich watchdog und suspicious`() {
        val dateien = listOf("ui", "laufzeit", "app", "design").flatMap { m ->
            File("../$m/src/main/res/values-en").listFiles().orEmpty().filter { it.extension == "xml" }
        }
        assertTrue(dateien.size > 20)
        val texte = dateien.flatMap { f -> RESSOURCE.findAll(f.readText()).map { "${f.name}: ${it.groupValues[1]}" } }
        val falsch = texte.filter { UNEINHEITLICH.containsMatchIn(it.substringAfter(": ")) }
        assertTrue("uneinheitliche Begriffe:\n" + falsch.joinToString("\n"), falsch.isEmpty())
        assertEquals("Suspicious app", Kontext.getString(Reaktionstexte.art(Ereignisart.APP_AUFFAELLIG)))
    }

    private companion object {
        const val PROBEPAKET = "com.fremd.app"

        /** E-1: Einzelheiten wie die Erzeuger sie schreiben (heutige Form und gespeicherte Altform bis 1.0.6). */
        fun einzelheitenProben(paket: String): Map<Ereignisart, List<String>> {
            val app = App(paket, "Fremd-App", system = false, quelle = Appquelle.SIDELOAD)
            val alle = Appbefund.entries.toSet()
            return mapOf(
                Ereignisart.APP_AUFFAELLIG to Appquelle.entries.map { q ->
                    val a = app.copy(quelle = q, installer = "com.x".takeIf { q != Appquelle.SIDELOAD })
                    Appdetail.text(a, alle, setOf("android.permission.CAMERA"))
                } + listOf(
                    "Paket $paket · Quelle keine (sideload) · Befunde SIDELOAD, OVERLAY, INSTALLIEREN",
                    "Paket $paket · Quelle com.android.vending (store) · Befunde ${alle.joinToString { it.name }} · " +
                        "neu angefordert CAMERA",
                ),
                Ereignisart.INSTALLER_AUFFAELLIG to listOf(
                    "Installer ${HerkunftBewerter.anzeige(null)} · angestoßen von com.y · Ursprung https://example.org",
                    "Installer com.a → com.b",
                    "Paket $paket · Installer com.a",
                ),
                Ereignisart.TRACKER_NEU to
                    listOf("Signaturen Firebase, Facebook", "Paket $paket · Signaturen Firebase"),
                Ereignisart.SICHERHEITSPROTOKOLL to listOf(
                    "Verwaltung: com.admin",
                    "Richtlinie: ${SicherheitslogBewerter.KEINE_RICHTLINIE} · " +
                        "Android-Schlüssel: no_usb, Verwaltung: com.admin",
                    "Richtlinie: ${SicherheitslogBewerter.KEINE_RICHTLINIE} · Android-Schlüssel: ?",
                ),
                Ereignisart.DISPLAYSPERRE_SCHWAECHER to listOf(null, true, false).flatMap { sicher ->
                    listOf(null, Sperrstufe.KEINE, Sperrstufe.MITTEL)
                        .map { DisplaysperreBewerter.beschreiben(Sperrlage(sicher, it)) }
                },
                Ereignisart.USB_BEI_SPERRE to listOf(
                    "USB-Datenverbindung bei gesperrtem Gerät (kein vertrautes Zubehör verbunden)",
                    "USB-Datenverbindung bei gesperrtem Gerät, vertrautes Zubehör ‹ab12cd34› verbunden " +
                        "(Kennung vom Host gesendet, nicht beweisend) – Neustart-Schutz bleibt wirksam",
                ),
                Ereignisart.DATENTRAEGER_EIN to listOf("UUID 1234-5678"),
            )
        }

        /** E-1: ein roher Enum-Name (`SIDELOAD`, `NEUE_RECHTE`) in angezeigten Einzelheiten. */
        val ENUM = Regex("\\b[A-Z][A-Z_]{3,}\\b")

        /** Rohe Kennungen, die bewusst stehen bleiben (Kurzname eines Android-Rechts, UUID). */
        val ROH_ERLAUBT = setOf("CAMERA", "UUID")

        /** Zuweisung von Einzelheiten in Erzeuger-Quelltexten. */
        val DETAIL_ZUWEISUNG = Regex("""\bDETAIL to\b|\bdetail = """)

        /** Enum-Name oder `toString()` in einem Text. */
        val ROHNAME = Regex("""\.name(\.lowercase\(\))?\}|\{ it\.name \}|\.toString\(\)""")

        /** Eine Zeichenkette einer Ressource (`<string name="…">…</string>`). */
        val RESSOURCE = Regex("""<string name="[^"]+">([^<]*)</string>""")

        /** E-2: „guard(s)“ für einen Wächter, „conspicuous“ für eine auffällige App. */
        val UNEINHEITLICH = Regex("(?i)\\bguards?\\b|conspicuous")

        /** Wörter, an denen die Suche nach einer Mehrzahl hinter „1“ endet (Präpositionen, Verben). */
        val HALT = setOf("of", "in", "at", "since", "while", "after", "for", "from", "than", "is", "was", "has", "to")

        /** Wörter auf „s“, die keine Mehrzahl sind. */
        val KEINE_MEHRZAHL = setOf("this", "its", "us", "yes", "plus", "status", "always", "dns", "carries")

        /** Die erste Mehrzahl hinter einer alleinstehenden 1 („1 guards“), sonst `null`. */
        fun mehrzahlNachEins(t: String): String? = Regex("""(?<![\w.:/-])1 ([A-Za-z][A-Za-z -]*)""").findAll(t)
            .firstNotNullOfOrNull { m ->
                m.groupValues[1].split(' ').filter { it.isNotEmpty() }.takeWhile { it.lowercase() !in HALT }.take(4)
                    .firstOrNull { w ->
                        w.length > 2 && w.endsWith("s") && !w.endsWith("ss") && w.lowercase() !in KEINE_MEHRZAHL
                    }
            }

        /** D-1: Aufrufe, die eine Benachrichtigung tragen, und ihre Argumente ohne Text (Stufe, Sache, Ziel). */
        val AUFRUFE = listOf("Mitteilung" to setOf(0, 1), "berichten" to setOf(2), "gefahrMelden" to setOf(0))
        val BENANNT = Regex("""^\s*([a-z][a-zA-Z]*)\s*=\s*""")
        val OHNE_NAMEN = setOf("stufe", "schluessel", "ziel")

        /** Benachrichtigungstexte, die englisch gleich lauten (Name, Kennung). */
        val GLEICH_ERLAUBT = setOf("1", "Vigil")

        /** `gesundheit.ausfall(Waechter.X, "…")` und `fehler("…")` des Melders – Ausfälle außerhalb von `:kern`. */
        val GESUNDHEIT_AUSFALL =
            Regex("""(?:\bausfall\(\s*Waechter\.[A-Z_]+\s*,|\bfehler\()\s*"((?:[^"\\]|\\.)*)"\s*[,)]""")

        /** `Sicherheitsalarm(tag, Meldestufe.X, "Text" …)` – der Text eines Sicherheitsprotokoll-Befunds. */
        val ALARM = Regex("""Meldestufe\.[A-Z]+,\s*"((?:[^"\\]|\\.)*)"(\s*\+)?""")

        /** `RoleManager.ROLE_X to "Name"` in `StandardAppsLeser.ROLLEN`. */
        val ROLLE = Regex("""RoleManager\.ROLE_[A-Z]+ to "([^"]+)"""")

        /** `const val NAME: String = "schluessel"` (auch ohne Typ). */
        val KONSTANTE = Regex("""const val ([A-Z][A-Z0-9_]*)(?::\s*String)?\s*=\s*"([a-zA-Z0-9]+)"""")

        /** `NAME to …` in einer Nutzlast (nur Konstanten mit Schlüssel-Wert zählen). */
        val NUTZLAST = Regex("""\b([A-Z][A-Z0-9_]*) to """)

        /** Schlüssel neben Ereignis-Erzeugern, die keine Nutzlast sind (`Fremdhand.ANZEIGE`: Grundlinien-Name). */
        val KEINE_NUTZLAST = setOf("anzeige")

        /** `"schluessel" to …` direkt als Text in einer Nutzlast. */
        val LITERAL = Regex("\"([a-z][a-zA-Z0-9]*)\" to ")

        fun mitWerten(t: String): String =
            t.replace(Regex("""\$\{[^}]*(\{[^}]*\}[^}]*)*\}"""), "1").replace(Regex("""\$[a-zA-Z_][\w.]*"""), "1")
    }
}

/**
 * **C-2…C-5, die Seiten selbst (englisch):** Wächter-Detail Standard-Apps, Kennungen und Sicherheitsprotokoll,
 * Meldungsdetail und Info zeigen keinen deutschen Rest, keinen rohen Enum-Namen und keinen rohen Schlüssel – geprüft
 * wird **jeder** Text der Seite, nicht nur die gemeldete Stelle.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class NachtestSeitenEnglischTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private var aktuell: (@Composable () -> Unit)? by mutableStateOf(null)
    private var gesetzt = false

    /** Zeigt [inhalt] (die Regel erlaubt nur ein `setContent` je Test – danach wird der Inhalt getauscht). */
    private fun texte(inhalt: @Composable () -> Unit): List<String> {
        if (gesetzt) {
            regel.runOnIdle { aktuell = inhalt }
        } else {
            aktuell = inhalt
            gesetzt = true
            regel.setContent { VigilTheme(dunkel = false) { aktuell?.invoke() } }
        }
        regel.waitForIdle()
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    private fun ohneReste(texte: List<String>, vararg roh: String) {
        pruefeAlle(texte.map { it to it })
        roh.forEach { r -> assertTrue("roh „$r“ in $texte", texte.none { r in it }) }
    }

    private fun zustand(w: Waechter, g: Grundlinie, zeilen: List<Kettenzeile>) =
        WaechterZustand(
            M4Beispiele.waechter.copy(grundlinien = Grundlinien(mapOf(w.name to g))),
            gelesen = true,
            zeilen = zeilen,
        )

    @Test
    fun `C-2 Standard-Apps - Rollen englisch, mit Paket`() {
        val g = Grundlinie(
            setOf("Assistent=com.google.qsb", "Startbildschirm=com.example.launcher", "Telefon=com.example.dialer"),
            namen = mapOf(
                "Assistent=com.google.qsb" to "Google",
                "Startbildschirm=com.example.launcher" to "Pixel Launcher",
                "Telefon=com.example.dialer" to "Phone",
            ),
            gesetztWandMs = M4Beispiele.T,
        )
        val t =
            texte { WaechterDetailInhalt(zustand(Waechter.STANDARD_APPS, g, emptyList()), "STANDARD_APPS", {}, {}, {}) }
        assertTrue(t.toString(), "Assistant: com.google.qsb" in t && "Home screen: com.example.launcher" in t)
        ohneReste(t, "Assistent", "Startbildschirm", "Telefon=")
    }

    @Test
    fun `C-2 Kennungen - Name der Kennung und lesbarer Wert statt Schluessel`() {
        val namen = mapOf(
            "device_name" to "225b52700344060b",
            "bluetooth_name" to "",
            "private_dns_mode" to "opportunistic",
            "private_dns_specifier" to "",
            "captive_portal_mode" to "1",
        )
        val g = Grundlinie(namen.keys, namen = namen, gesetztWandMs = M4Beispiele.T)
        val t = texte { WaechterDetailInhalt(zustand(Waechter.KENNUNGEN, g, emptyList()), "KENNUNGEN", {}, {}, {}) }
        assertTrue(t.toString(), "Bluetooth name" in t && "Private DNS" in t && "automatic" in t && "not set" in t)
        ohneReste(t, *namen.keys.toTypedArray())
    }

    @Test
    fun `C-3 Sicherheitsprotokoll - letzte Ereignisse englisch wie im Wochenbericht`() {
        val e = Ereignis(
            Ereignisart.SICHERHEITSPROTOKOLL, M4Beispiele.T, 1, Waechter.SICHERHEITSPROTOKOLL.titel,
            mapOf("tag" to "ADB_SHELL_CMD", "text" to "ADB-Shell genutzt (erster Zugriff seit dem Gerätestart)"),
        )
        val z = Beispielprotokoll.zeile(
            1, Eintragstyp.EREIGNIS, Eintraege.json.encodeToString(Ereignis.serializer(), e),
        )
        val g = Grundlinie(emptySet(), gesetztWandMs = M4Beispiele.T)
        val t = texte {
            WaechterDetailInhalt(zustand(Waechter.SICHERHEITSPROTOKOLL, g, listOf(z)), "SICHERHEITSPROTOKOLL", {
            }, {}, {})
        }
        assertTrue(t.toString(), "Security log: ADB shell used (first access since device start)" in t)
        ohneReste(t, "Sicherheitsprotokoll")
    }

    @Test
    fun `C-4 Meldungsdetail - Art mit Namen, Felder beschriftet, kein Enum und kein deutscher Schluessel`() {
        listOf(
            Ereignis(Ereignisart.UNERWARTETER_NEUSTART, M4Beispiele.T, 1, Waechter.BOOT_ABGLEICH.titel),
            Ereignis(
                Ereignisart.SOLL_ABWEICHUNG, M4Beispiele.T, 1, Waechter.SOLL_ABGLEICH.titel,
                mapOf("ids" to "auto_time", "reparatur" to "repariert"),
            ),
        ).forEach { e ->
            val m = Meldung(1, M4Beispiele.T, e)
            val t = texte { MeldungenInhalt(MeldungenZustand(listOf(m), true, detail = m), {}, Meldungsaktionen()) }
            val daten = t.single { it.startsWith("Type: ") }
            assertTrue(daten, daten.startsWith("Type: ${Kontext.getString(Reaktionstexte.art(e.art))}"))
            if ("reparatur" in e.nutzlast) assertTrue(daten, "Repair: " in daten && "Policies: auto_time" in daten)
            ohneReste(t, e.art.name, "reparatur", "type:")
        }
    }

    @Test
    fun `E-1 Meldungsdetail auffaellige App - Art wie Titel, Paket einmal, Einzelheiten englisch ohne Enum-Namen`() {
        val paket = "de.ble1st.vigil.testapp"
        val befund = listOf(Appbefund.SIDELOAD, Appbefund.OVERLAY, Appbefund.INSTALLIEREN)
        listOf(
            "Paket $paket · Quelle keine (sideload) · Befunde SIDELOAD, OVERLAY, INSTALLIEREN",
            Appdetail.text(App(paket, "Vigil-Testapp", false, quelle = Appquelle.SIDELOAD), befund.toSet(), emptySet()),
        ).forEach { detail ->
            val e = Ereignis(
                Ereignisart.APP_AUFFAELLIG, M4Beispiele.T, 1, Waechter.APP_PRUEFUNG.titel,
                mapOf(
                    "paket" to paket, "name" to "Vigil-Testapp",
                    "befund" to befund.joinToString("; ") { it.text }, "detail" to detail,
                ),
            )
            val m = Meldung(1, M4Beispiele.T, e)
            val t = texte { MeldungenInhalt(MeldungenZustand(listOf(m), true, detail = m), {}, Meldungsaktionen()) }
            val daten = t.single { it.startsWith("Type: ") }
            assertTrue(daten, daten.startsWith("Type: Suspicious app"))
            assertTrue(t.toString(), t.any { it.startsWith("Suspicious app: Vigil-Testapp") })
            assertEquals(daten, 2, daten.split(paket).size)
            assertTrue(daten, "Details: Source: no installer (installed manually) · Findings: no app store, " in daten)
            ohneReste(t, "SIDELOAD", "OVERLAY", "INSTALLIEREN", "sideload", "Quelle", "Befunde", "Conspicuous")
        }
    }

    @Test
    fun `D-2 Sicherheitsprotokoll-Seite - kein roher Tag in der Zeile, Android-Kennung beschriftet im Detail`() {
        val tag = Sicherheitstag.ADB_SHELL_CMD
        val zeile =
            Sicherheitszeile(Sicherheitslogeintrag(1, tag.nummer, 1_000_000L, emptyList()), Meldestufe.HINWEIS, false)
        val z = SicherheitsprotokollZustand(Sicherheitsprotokolllage(true, listOf(zeile)), gelesen = true)
        val zu = texte { SicherheitsprotokollInhalt(z, {}, {}, {}, {}) }
        assertTrue(zu.toString(), Kontext.getString(Kerntexte.sicherheitstag(tag)) in zu)
        ohneReste(zu, tag.name)
        regel.onNodeWithText(Kontext.getString(Kerntexte.sicherheitstag(tag))).performClick()
        regel.waitForIdle()
        val auf = regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
        assertTrue(auf.toString(), "Android identifier: TAG_ADB_SHELL_CMD (210002)" in auf)
    }

    @Test
    fun `D-3 Info - Keystore-Stufe uebersetzt, kein roher Enum-Name`() {
        val l = runBlocking { TestOberflaeche().einstellungslage() }
        mapOf(
            "SOFTWARE" to "Software",
            "TEE" to "TEE (trusted execution environment)",
            "STRONGBOX" to "StrongBox (security chip)",
            "UNBEKANNT(7)" to "unknown (level 7)",
            null to Kontext.getString(R.string.nicht_lesbar),
        ).forEach { (stufe, erwartet) ->
            val b = Betriebsbild(
                signatur = Signaturstatus.KEIN_FINGERABDRUCK,
                integritaet = emptyList(),
                fingerabdruckKurz = "AB:AB",
                releaseKurz = null,
                backup = false,
                keystoreStufe = stufe,
                selbstschutz = false to false,
                selbstschutzImSoll = false,
                prozessenden = emptyList(),
            )
            val t = texte { InfoInhalt(l, {}, b) }
            assertTrue("$stufe: $t", erwartet in t)
            ohneReste(t, "SOFTWARE", "STRONGBOX", "UNBEKANNT")
        }
    }

    @Test
    fun `C-5 Info - Build-Typ der Pruefbauten englisch, debug und release unveraendert`() {
        val l = runBlocking { TestOberflaeche().einstellungslage() }
        mapOf(
            "r8test" to "r8test (R8 test build, debug-signed – never distribute)",
            "updateProbe" to "updateProbe (update probe, debug-signed – never distribute)",
            "debug" to "debug",
            "release" to "release",
        ).forEach { (typ, erwartet) ->
            val t = texte { InfoInhalt(l.copy(buildTyp = typ), {}) }
            assertTrue("$typ: $t", erwartet in t)
            ohneReste(t, "Prüfbau")
        }
    }
}
