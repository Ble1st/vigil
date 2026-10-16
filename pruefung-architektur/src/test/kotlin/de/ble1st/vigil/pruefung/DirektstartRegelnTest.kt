package de.ble1st.vigil.pruefung

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * N14 Befund B-1 (Direktstart): Der Policy-Engine-Empfänger ist die **einzige** `directBootAware`-Komponente; vor
 * der Entsperrung läuft nur das Puffern im DE-Speicher. Die Regel „Device-Admin-Empfänger reiht nur ein“
 * (`ArchitekturTest`) erfasst nur `VigilAdminEmpfaenger.kt` – für den `RichtlinienEmpfaenger` gilt sie hier sinngemäß:
 * kein Warten/Blockieren, entsperrt ⇒ über Strang und Verteiler einreihen, gesperrt ⇒ nur puffern, und die
 * Prüfung des Sperrzustands steht vor jedem Zugriff auf Application/Laufzeit.
 */
class DirektstartRegelnTest {
    private val projekt: KoScope = Konsist.scopeFromProject()

    private fun produktion(): List<KoFileDeclaration> =
        projekt.files.filter { it.moduleName != PRUEFMODUL && it.path.contains("/src/main/") }

    @Test
    fun `Richtlinien-Empfaenger reiht nur ein oder puffert`() {
        val code = nurCode(produktion().single { it.path.endsWith(EMPFAENGER) }.text)
        val blockiert = BLOCKIERT.findAll(code).map { it.value }.toList()
        assertTrue(blockiert.isEmpty()) { "blockierende Aufrufe im Richtlinien-Empfänger: $blockiert" }
        assertTrue(EINREIHEN.containsMatchIn(code)) { "Empfänger reiht nicht über Strang und Verteiler ein" }
        val einreihen = code.substring(code.indexOf("private fun einreihen("))
        val pruefung = einreihen.indexOf("Direktstart.entsperrt(")
        assertTrue(pruefung >= 0 && pruefung < einreihen.indexOf("applicationContext")) {
            "Sperrzustand nicht vor dem Zugriff auf die Application geprüft"
        }
        val puffern = code.substring(code.indexOf("private fun puffern(")).substringBefore("companion object")
        val verboten = LAUFZEIT_ZUGRIFF.findAll(puffern).map { it.value }.toList()
        assertTrue(verboten.isEmpty()) { "Puffern berührt die Laufzeit: $verboten" }
    }

    @Test
    fun `nur der Richtlinien-Empfaenger ist directBootAware`() {
        val manifeste = projektwurzel().walkTopDown()
            .filter { it.name == "AndroidManifest.xml" && "/src/main/" in it.path && "/build/" !in it.path }
            .toList()
        assertTrue(manifeste.size >= 2) { "Manifeste nicht gefunden: $manifeste" }
        val treffer = manifeste.flatMap { m ->
            KOMPONENTE.findAll(m.readText()).filter { DIREKT.containsMatchIn(it.value) }
                .map { NAME.find(it.value)?.groupValues?.get(1).orEmpty() }.toList()
        }
        assertEquals(listOf(".anker.RichtlinienEmpfaenger"), treffer)
    }

    @Test
    fun `Application startet erst nach der Entsperrung`() {
        val code = nurCode(produktion().single { it.path.endsWith(APPLICATION) }.text)
        val onCreate = code.substring(code.indexOf("override fun onCreate()")).substringBefore("private fun starten()")
        assertTrue("Direktstart.nachEntsperren(" in onCreate) { "onCreate ohne Direktstart.nachEntsperren" }
        val frueh = LAUFZEIT_ZUGRIFF.findAll(onCreate).map { it.value }.toList()
        assertTrue(frueh.isEmpty()) { "onCreate greift vor der Entsperrung zu: $frueh" }
    }

    private fun nurCode(text: String): String = text
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
        .replace(Regex("\"(?:\\\\.|[^\"\\\\])*\""), " ")
        .replace(Regex("//[^\\n]*"), " ")

    private fun projektwurzel(): File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }
}

private const val PRUEFMODUL = "pruefung-architektur"
private const val EMPFAENGER = "/laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/anker/RichtlinienEmpfaenger.kt"
private const val APPLICATION = "/app/src/main/java/de/ble1st/vigil/VigilApplication.kt"
private val BLOCKIERT = Regex("""\b(warten|runBlocking|goAsync|sleep|await)\s*\(""")
private val EINREIHEN = Regex("""strang\.einreihen\s*\{\s*wirt\.laufzeit\.verteiler\.""")

/** Zugriffe, die im Direktstart den CE-Speicher oder die Laufzeit erreichen würden. */
private val LAUFZEIT_ZUGRIFF = Regex("""\b(laufzeit|strang|dienste|fristlauf|Sitzungsende)\b""")
private val KOMPONENTE = Regex("""<(activity|activity-alias|receiver|service|provider)\b[^>]*>""")
private val DIREKT = Regex("""android:directBootAware="true"""")
private val NAME = Regex("""android:name="([^"]+)"""")
