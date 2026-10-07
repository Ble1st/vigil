// :testing – Fakes, Arb-Generatoren, Vektor-Leser für Tests (Plan §2.2); Kotlin/JVM, kein Android.
plugins {
    id("vigil.jvm")
}

dependencies {
    api(project(":kern"))
    api(platform(libs.junit5.bom))
    api(libs.junit5.jupiter)
    api(libs.kotest.property)
}
