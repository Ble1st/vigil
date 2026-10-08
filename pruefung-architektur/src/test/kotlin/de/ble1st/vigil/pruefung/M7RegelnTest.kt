package de.ble1st.vigil.pruefung

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * M7 Dl. 1: Selbstupdate (`PackageInstaller` nur im Installierer, `commit` nur nach dem zweiten Hash), keine
 * Platzhalter-Routen mehr, `RELEASE_FINGERPRINT` nur aus `tools/release-fingerprint.txt` (E-98, kein erfundener Wert).
 */
class M7RegelnTest {
    private val projekt: KoScope = Konsist.scopeFromProject()

    private fun produktion(): List<KoFileDeclaration> =
        projekt.files.filter { it.moduleName != PRUEFMODUL && it.path.contains("/src/main/") }

    private fun erwarteLeer(regel: String, verstoesse: List<String>) =
        assertTrue(verstoesse.isEmpty()) { "$regel:\n" + verstoesse.joinToString("\n") }

    /**
     * Die Installations-API (`packageInstaller`, Sessions, `SessionParams`) nur in `:geraet/Installierer`. Ausnahme
     * (begründet): `:waechter/AppLeser` liest die Konstanten `PackageInstaller.PACKAGE_SOURCE_*` der
     * Installationsquelle fremder Apps (#13) – lesen, nie installieren.
     */
    @Test
    fun `PackageInstaller nur im Installierer`() {
        val fremd = produktion().filterNot { it.path.endsWith(INSTALLIERER) }.flatMap { d ->
            val code = nurCode(d.text)
            val treffer = SESSION_API.findAll(code).map { it.value }.toList() +
                PAKETINSTALLER.findAll(code).filterNot { m ->
                    d.path.endsWith(APPLESER) && code.startsWith("PackageInstaller.PACKAGE_SOURCE_", m.range.first)
                }.map { it.value }.filterNot { d.path.endsWith(APPLESER) && it == IMPORT_PI }
            treffer.map { "${d.path}: $it" }
        }
        erwarteLeer("PackageInstaller außerhalb von $INSTALLIERER", fremd)
        assertTrue(produktion().single { it.path.endsWith(INSTALLIERER) }.text.contains("createSession(")) {
            "Installierer ohne Session"
        }
    }

    /** `commit(` nur im Installierer (Session) und in `kern/update/Selbstupdate` – dort erst nach `hashGleich(`. */
    @Test
    fun `commit nur nach dem zweiten Hash`() {
        val mitCommit = produktion().filter { COMMIT.containsMatchIn(nurCode(it.text)) }.map { it.path }
        erwarteLeer("commit( außerhalb von Installierer/Selbstupdate", mitCommit.filterNot { p ->
            p.endsWith(INSTALLIERER) || p.endsWith(SELBSTUPDATE)
        })
        val code = nurCode(produktion().single { it.path.endsWith(SELBSTUPDATE) }.text)
        val ablauf = code.substring(code.indexOf("fun installieren("))
        val hash2 = ablauf.indexOf("Updateregeln.hashGleich(p.sha256, zweit)")
        val schreiben = ablauf.indexOf("sitzung.schreiben(")
        val commit = ablauf.indexOf("sitzung.commit(")
        assertTrue(schreiben in 0 until hash2 && hash2 < commit) { "Reihenfolge schreiben→Hash 2→commit verletzt" }
        val inst = nurCode(produktion().single { it.path.endsWith(INSTALLIERER) }.text)
        assertEquals(1, COMMIT.findAll(inst).count()) { "Installierer: genau ein commit" }
        assertTrue(inst.indexOf("override fun commit(") < inst.indexOf("s.commit(")) { "commit nur in fun commit" }
    }

    /** Seit M7 Dl. 1: keine Platzhalter-Route, keine Platzhalter-Seite in `src/main`. */
    @Test
    fun `keine Platzhalter`() {
        val navigation = produktion().single { it.path.endsWith(NAVIGATION) }.text
        erwarteLeer("Platzhalter in der Navigation", PLATZHALTER.findAll(nurCode(navigation)).map { it.value }.toList())
        erwarteLeer(
            "Platzhalter-Seite in src/main",
            produktion().filter { "fun PlatzhalterSeite(" in it.text || it.name.startsWith("Platzhalter") }
                .map { it.path },
        )
    }

    /**
     * E-98: `BuildConfig.RELEASE_FINGERPRINT` entsteht nur aus `tools/release-fingerprint.txt` (genau ein
     * `buildConfigField`, kein Literal), wird nur in `Betriebsdienst` gelesen, und kein Quelltext enthält einen
     * SHA-256-Fingerabdruck als Literal (nichts erfunden). Die Datei selbst ist leer oder trägt genau einen SHA-256.
     */
    @Test
    fun `RELEASE_FINGERPRINT nur aus der Datei`() {
        val wurzel = projektwurzel()
        val gradle = File(wurzel, "app/build.gradle.kts").readText()
        assertEquals(1, Regex("buildConfigField\\(\"String\", \"RELEASE_FINGERPRINT\"").findAll(gradle).count())
        assertTrue("\"\\\"\$releaseFingerabdruck\\\"\"" in gradle) { "RELEASE_FINGERPRINT nicht aus der Variable" }
        assertTrue("tools/release-fingerprint.txt" in gradle && "preReleaseBuild" in gradle) { "Datei/Abbruch fehlt" }
        val leser = produktion().filter { "RELEASE_FINGERPRINT" in nurCode(it.text) }.map { it.path }
        erwarteLeer("RELEASE_FINGERPRINT außerhalb von Betriebsdienst", leser.filterNot { it.endsWith(BETRIEBSDIENST) })
        val literale = produktion().flatMap { d -> HEX64.findAll(d.text).map { "${d.path}: ${it.value}" }.toList() }
        erwarteLeer("SHA-256-Literal im Quelltext", literale)
        val datei = File(wurzel, "tools/release-fingerprint.txt").readLines()
            .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        assertTrue(datei.size <= 1 && datei.all { HEX64.matches(it.replace(":", "")) }) { "Datei: $datei" }
    }

    /**
     * M7 Dl. 2: Build-Typ `r8test` = `initWith(release)`, debug-signiert, nicht debuggable, ohne Paket-Suffix, Quellen
     * aus `src/release` (nie `src/debug`), und `pruefeR8test` (apkanalyzer) existiert.
     */
    @Test
    fun `r8test ohne Debug-Quellen`() {
        val gradle = File(projektwurzel(), "app/build.gradle.kts").readText()
        val block = gradle.substringAfter("create(\"r8test\")").substringBefore("\n        }")
        assertTrue("initWith(getByName(\"release\"))" in block) { "r8test nicht initWith(release): $block" }
        assertTrue("isDebuggable = false" in block && "signingConfigs.getByName(\"debug\")" in block) { block }
        assertTrue("applicationIdSuffix" !in block) { "r8test mit Paket-Suffix" }
        val quellen = gradle.substringAfter("sourceSets.getByName(\"r8test\")").substringBefore("}")
        assertTrue("src/release" in quellen && "src/debug" !in quellen) { "r8test-Quellen: $quellen" }
        assertTrue("tasks.register(\"pruefeR8test\")" in gradle && "tools/apk-pruefen.sh" in gradle)
    }

    private fun nurCode(text: String): String = text
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
        .replace(Regex("//[^\\n]*"), " ")

    private fun projektwurzel(): File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }
}

private const val PRUEFMODUL = "pruefung-architektur"
private const val INSTALLIERER = "/geraet/src/main/kotlin/de/ble1st/vigil/geraet/Installierer.kt"
private const val SELBSTUPDATE = "/kern/src/main/kotlin/de/ble1st/vigil/kern/update/Selbstupdate.kt"
private const val APPLESER = "/waechter/src/main/kotlin/de/ble1st/vigil/waechter/AppLeser.kt"
private const val BETRIEBSDIENST = "/app/src/main/java/de/ble1st/vigil/Betriebsdienst.kt"
private const val NAVIGATION = "/ui/navigation/VigilNavigation.kt"
private const val IMPORT_PI = "import android.content.pm.PackageInstaller"
private val SESSION_API =
    Regex("""\bpackageInstaller\b|\bcreateSession\(|\bopenSession\(|\babandonSession\(|\bmySessions\b|SessionParams""")
private val PAKETINSTALLER = Regex("""(import android\.content\.pm\.PackageInstaller)|\bPackageInstaller\b""")
private val COMMIT = Regex("""\.commit\(""")
private val PLATZHALTER = Regex("""Platzhalter\w*\(""")
private val HEX64 = Regex("""\b[0-9A-Fa-f]{64}\b""")
