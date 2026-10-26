package de.ble1st.vigil.pruefung

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **P-B1 (Feature-Test 6, 1.1.6): eine Intent-Form für die Haupt-Activity.** Intents auf `MainActivity` und den
 * eigenen Launcher-Eintrag baut nur `laufzeit/Appstart` (Launcher-Form ohne Paket) bzw. `MainActivity.intent`, das
 * dorthin delegiert; der Melder öffnet jede Mitteilung darüber. Bis 1.1.5 baute der Melder seinen Intent aus
 * `getLaunchIntentForPackage` (mit Paket) und die Kacheln aus `Intent(app, MainActivity::class.java)` (ohne Aktion) –
 * jede Form, die nicht die des Launchers ist, machte den Task nach dem Antippen für den Launcher „fremd“.
 */
class AppstartRegelnTest {
    private val projekt: KoScope = Konsist.scopeFromProject()

    private fun produktion(): List<KoFileDeclaration> =
        projekt.files.filter { it.moduleName != PRUEFMODUL && it.path.contains("/src/main/") }

    @Test
    fun `Intents auf die Haupt-Activity nur ueber Appstart`() {
        val verstoesse = produktion()
            .filterNot { f -> AUSGENOMMEN.any { f.path.endsWith(it) } }
            .flatMap { f -> MUSTER.flatMap { m -> m.findAll(nurCode(f.text)).map { "${f.path}: ${it.value}" } } }
        assertTrue(verstoesse.isEmpty()) {
            "Intent auf die Haupt-Activity ohne Appstart:\n" + verstoesse.joinToString("\n")
        }
        val melder = nurCode(produktion().single { it.path.endsWith(MELDER) }.text)
        assertTrue("Appstart.intent(" in melder) { "Melder öffnet Mitteilungen nicht über Appstart" }
        val haupt = nurCode(produktion().single { it.path.endsWith(MAIN_ACTIVITY) }.text)
        assertTrue("Appstart.intent(" in haupt) { "MainActivity.intent delegiert nicht an Appstart" }
    }

    private fun nurCode(text: String): String = text
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
        .replace(Regex("//[^\\n]*"), " ")
}

private const val PRUEFMODUL = "pruefung-architektur"
private const val APPSTART = "/laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/Appstart.kt"
private const val MAIN_ACTIVITY = "/app/src/main/java/de/ble1st/vigil/MainActivity.kt"
private const val MELDER = "/laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/melder/Melder.kt"
private val AUSGENOMMEN = listOf(APPSTART, MAIN_ACTIVITY)

/** `MainActivity::class` (Intent, ComponentName) und der Launcher-Eintrag des **eigenen** Pakets. */
private val MUSTER = listOf(
    Regex("""\bMainActivity::class\b"""),
    Regex("""getLaunchIntentForPackage\(\s*(\w+\.)?packageName\s*\)"""),
)
