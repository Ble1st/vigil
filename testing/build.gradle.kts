// :testing – Fakes, Arb-Generatoren, Vektor-Leser für Tests (Plan §2.2); Kotlin/JVM, kein Android.
plugins {
    id("vigil.jvm")
}

dependencies {
    api(project(":kern"))
    api(platform(libs.junit5.bom))
    api(libs.junit5.jupiter)
    api(libs.kotest.property)
    // Warden-Testvektoren (JSON) lesen – nur der Baum, keine generierten Serializer.
    implementation(libs.kotlinx.serialization.json)
    // kotest-property ist suspend-basiert; :testing kapselt runBlocking, damit :kern-Tests coroutine-frei bleiben.
    implementation(libs.kotlinx.coroutines.core)
}
