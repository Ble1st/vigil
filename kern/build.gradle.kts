// :kern – reines Kotlin/JVM, kein Android (Plan §2.2). Erlaubt: Kotlin-Stdlib, kotlinx-serialization-json.
plugins {
    id("vigil.jvm")
    // Protokollzeilen sind serialisierbare Objekte (Plan §2.7, Kette ab M1 Dl. 3).
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(project(":testing"))
}
