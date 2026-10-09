package de.ble1st.vigil.pruefung

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * V-03/V-13 (Bericht 2026-10-09 §5): Die PC-Werkzeuge existieren und referenzieren Dateien, die existieren –
 * `tools/protokoll-pruefen.kts` (Kettenprüfung ohne Schlüssel, Konzept §5c) mit Runner
 * `tools/protokoll-pruefen.sh` (Kotlin-Compiler aus dem Gradle-Cache) und der pre-commit-Hook
 * `tools/hooks/pre-commit` (ruft `tools/pruefen.sh`, E-104).
 */
class WerkzeugeTest {
    private val wurzel: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    @Test
    fun `protokoll-pruefen Skript und Runner existieren`() {
        val skript = File(wurzel, "tools/protokoll-pruefen.kts")
        val runner = File(wurzel, "tools/protokoll-pruefen.sh")
        assertTrue(skript.isFile, "tools/protokoll-pruefen.kts fehlt (V-03)")
        assertTrue(runner.isFile, "tools/protokoll-pruefen.sh fehlt (V-03)")
        assertTrue(runner.canExecute(), "tools/protokoll-pruefen.sh ist nicht ausführbar")
        val text = runner.readText()
        assertTrue("protokoll-pruefen.kts" in text, "Runner ohne Verweis auf tools/protokoll-pruefen.kts")
        assertTrue("K2JVMCompiler" in text, "Runner ohne K2JVMCompiler-Aufruf")
        assertTrue("kotlin-compiler-embeddable" in text, "Runner ohne Gradle-Cache-Pfad zum Compiler")
    }

    @Test
    fun `pre-commit-Hook existiert und ruft pruefen auf`() {
        val hook = File(wurzel, "tools/hooks/pre-commit")
        assertTrue(hook.isFile, "tools/hooks/pre-commit fehlt (V-13)")
        assertTrue(hook.canExecute(), "tools/hooks/pre-commit ist nicht ausführbar")
        assertTrue("pruefen.sh" in hook.readText(), "Hook ohne Aufruf von tools/pruefen.sh")
        assertTrue(File(wurzel, "tools/pruefen.sh").isFile, "tools/pruefen.sh fehlt (E-104)")
    }
}
