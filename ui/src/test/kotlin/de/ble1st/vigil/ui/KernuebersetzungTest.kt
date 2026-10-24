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
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Kennung
import de.ble1st.vigil.kern.waechter.Kennungen
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.einstellungen.InfoInhalt
import de.ble1st.vigil.ui.gemeinsam.KERNMUSTER
import de.ble1st.vigil.ui.gemeinsam.Kerntexte
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.protokoll.Berichttexte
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

    private companion object {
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
