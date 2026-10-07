// :pruefung-architektur – nur Tests: Konsist-Regeln über die Quellen aller Module (Plan §6.4).
plugins {
    id("vigil.jvm")
}

dependencies {
    testImplementation(libs.konsist)
}

tasks.withType<Test>().configureEach {
    // Konsist liest die Quelltexte aller Module: Änderungen dort müssen den Test neu auslösen.
    val wurzel = rootProject.layout.projectDirectory
    listOf("app", "kern", "geraet", "daten", "waechter", "laufzeit", "design", "ui", "testing").forEach { m ->
        inputs.files(wurzel.dir("$m/src").asFileTree.matching { include("**/*.kt", "**/*.kts") })
            .withPropertyName("quellen-$m").withPathSensitivity(PathSensitivity.RELATIVE)
    }
}
