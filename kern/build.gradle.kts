// :kern – reines Kotlin/JVM, kein Android (Plan §2.2). Erlaubt: Kotlin-Stdlib, kotlinx-serialization-json.
plugins {
    id("vigil.jvm")
}

dependencies {
    testImplementation(project(":testing"))
}
