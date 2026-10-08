package de.ble1st.vigil.pruefung

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** M6 Dl. 3: E-29-Ausnahmen (E-91, E-94), WorkManager ohne Default-Initializer, erreichbare Routen (M6-D1 Befund 1). */
class M6Dl3RegelnTest {
    private val projekt: KoScope = Konsist.scopeFromProject()

    private fun produktion(): List<KoFileDeclaration> =
        projekt.files.filter { it.moduleName != PRUEFMODUL && it.path.contains("/src/main/") }

    private fun erwarteLeer(regel: String, verstoesse: List<String>) =
        assertTrue(verstoesse.isEmpty()) { "$regel:\n" + verstoesse.joinToString("\n") }

    /**
     * **Genau zwei Ausnahmen zu E-29** (ohne schreibbares Protokoll keine Änderung): E-91 Kiosk-Ausstieg (nur im
     * `Kioskpfad`) und E-94 Laufzeitwirkungen der Automaten (nur im `Laufzeitpfad`). Keine dritte Stelle nennt eine
     * „Ausnahme zu E-29“.
     */
    @Test
    fun `E-29 genau zwei Ausnahmen - E-91 im Kioskpfad, E-94 im Laufzeitpfad`() {
        val e91 = produktion().filter { "E-91" in it.text }.map { it.path }
        val e94 = produktion().filter { "E-94" in it.text }.map { it.path }
        erwarteLeer("E-91 nur in $KIOSKPFAD", e91.filterNot { it.endsWith(KIOSKPFAD) })
        erwarteLeer("E-94 nur in $LAUFZEITPFAD", e94.filterNot { it.endsWith(LAUFZEITPFAD) })
        assertTrue(e91.isNotEmpty() && e94.isNotEmpty()) { "Vermerk fehlt: E-91 $e91, E-94 $e94" }
        val ausnahmen = produktion().filter { AUSNAHME.containsMatchIn(it.text) }.map { it.path }.sorted()
        val relativ = ausnahmen.map { p -> p.substring(p.indexOf("/kern/")) }
        assertEquals(listOf(KIOSKPFAD, LAUFZEITPFAD).sorted(), relativ)
    }

    /** M5-Gesamttest Befund 2: WorkManager nicht über `androidx.startup` auf dem Hauptfaden starten. */
    @Test
    fun `WorkManager-Default-Initializer im Manifest von app entfernt`() {
        val manifest = projekt.files.firstOrNull { it.path.endsWith(APP_MANIFEST) }?.text
            ?: java.io.File(projektwurzel(), APP_MANIFEST.removePrefix("/")).readText()
        assertTrue(INITIALIZER_ENTFERNT.containsMatchIn(manifest)) {
            "tools:node=\"remove\" für WorkManagerInitializer fehlt"
        }
        val anwendung = produktion().single { it.path.endsWith(LAUFZEIT_KT) }.text
        assertTrue("Configuration.Provider" in anwendung) { "LaufzeitAnwendung ohne Configuration.Provider" }
    }

    /**
     * **M6-D1 Befund 1:** Jede in der Navigation registrierte Route (`composable<X>`) außer dem Start und den
     * Platzhaltern ist von irgendwo erreichbar – ein `navigate(X…)` in `:ui` oder ein `Seite.ENUM`, dessen Route X
     * ist, in einem Aufruf außerhalb der Seitentabelle.
     */
    @Test
    fun `jede registrierte Route ist erreichbar`() {
        val ui = produktion().filter { it.moduleName == "ui" }
        val navigation = ui.single { it.path.endsWith(NAVIGATION) }.text
        val seiten = ui.single { it.path.endsWith(SEITE) }.text
        val routen = COMPOSABLE.findAll(navigation).map { it.groupValues[1] }.toSet()
        val platzhalter = PLATZHALTER.findAll(navigation).map { it.groupValues[1] }.toSet()
        val code = ui.filterNot { it.path.endsWith(SEITE) }.joinToString("\n") { it.text }
        val enumRoute = SEITE_EINTRAG.findAll(seiten).associate { it.groupValues[1] to it.groupValues[2] }
        val ueberSeite = SEITE_AUFRUF.findAll(code).mapNotNull { enumRoute[it.groupValues[1]] }.toSet()
        val unerreichbar = routen.filterNot { r ->
            val direkt = Regex("""navigate\(\s*$r\b""").containsMatchIn(code)
            r == START || r in OHNE_EINSTIEG || r in platzhalter || r in ueberSeite || direkt
        }
        erwarteLeer("Routen ohne navigate(...) bzw. Seite-Aufruf", unerreichbar.sorted())
    }

    /** #58 (E-14): `retrieveNetworkLogs` nur in `:geraet` (`Netzprotokolle`). */
    @Test
    fun `retrieveNetworkLogs nur in geraet`() {
        val treffer = produktion().filter { "retrieveNetworkLogs" in nurCode(it.text) }
        val fremd = treffer.filterNot { it.moduleName == "geraet" }.map { it.path }
        erwarteLeer("retrieveNetworkLogs außerhalb von :geraet", fremd)
        assertTrue(treffer.isNotEmpty()) { "Netzprotokoll-Abruf fehlt" }
    }

    /** E-14: Aufbewahrung des Netzprotokolls als Konstante ≤ 7 Tage; die Ablage nutzt die Bereinigung. */
    @Test
    fun `Netzprotokoll-Aufbewahrung hoechstens 7 Tage als Konstante`() {
        val kern = produktion().single { it.path.endsWith(NETZPROTOKOLL) }.text
        val tage = AUFBEWAHRUNG.find(kern)?.groupValues?.get(1)?.toInt()
        assertTrue(tage != null && tage <= 7) { "AUFBEWAHRUNG_TAGE = $tage" }
        val speicher = produktion().single { it.path.endsWith(NETZ_SPEICHER) }.text
        assertTrue("Netzprotokoll.bereinigen(" in speicher) { "Ablage ohne Bereinigung" }
    }

    private fun nurCode(text: String): String = text
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
        .replace(Regex("//[^\\n]*"), " ")

    private fun projektwurzel(): java.io.File = generateSequence(java.io.File("").absoluteFile) { it.parentFile }
        .first { java.io.File(it, "settings.gradle.kts").exists() }
}

private const val PRUEFMODUL = "pruefung-architektur"
private const val KIOSKPFAD = "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/Kioskpfad.kt"
private const val LAUFZEITPFAD = "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/Laufzeitpfad.kt"
private const val APP_MANIFEST = "/app/src/main/AndroidManifest.xml"
private const val LAUFZEIT_KT = "/laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/Laufzeit.kt"
private const val NAVIGATION = "/ui/navigation/VigilNavigation.kt"
private const val SEITE = "/ui/navigation/Seite.kt"
private const val START = "Start"
private const val NETZPROTOKOLL = "/kern/src/main/kotlin/de/ble1st/vigil/kern/protokoll/Netzprotokoll.kt"
private const val NETZ_SPEICHER = "/daten/src/main/kotlin/de/ble1st/vigil/daten/speicher/NetzprotokollSpeicher.kt"
private val AUFBEWAHRUNG = Regex("""const val AUFBEWAHRUNG_TAGE: Int = (\d+)""")

/**
 * Bewusst ohne eigenen Einstieg (je begründet): `Vorschau` ist ein Alias der Stufen-Seite (die Vorschau steht dort
 * selbst), `NichtVerwaltet` zeigt die Startseite inline (ohne Device Owner). Jede weitere Route braucht einen Weg.
 */
private val OHNE_EINSTIEG = setOf("Vorschau", "NichtVerwaltet")
private val AUSNAHME = Regex("""Ausnahme zu\s+(\*\s+)?E-29""")
private val INITIALIZER_ENTFERNT =
    Regex("""androidx\.work\.WorkManagerInitializer"\s+android:value="androidx\.startup"\s+tools:node="remove"""")
private val COMPOSABLE = Regex("""composable<(\w+)>""")
private val PLATZHALTER = Regex("""composable<(\w+)>\s*\{\s*Platzhalter\(""")
private val SEITE_EINTRAG = Regex("""^\s*([A-Z_]+)\(\s*(\w+)\b""", RegexOption.MULTILINE)
private val SEITE_AUFRUF = Regex("""\bSeite\.([A-Z_]+)\b""")
