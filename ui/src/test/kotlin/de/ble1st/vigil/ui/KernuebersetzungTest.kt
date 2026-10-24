package de.ble1st.vigil.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.ui.gemeinsam.KERNMUSTER
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.protokoll.Berichttexte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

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
