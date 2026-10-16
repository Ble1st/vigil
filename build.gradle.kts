// Oberste Build-Datei: Plugins nur deklarieren (apply false), damit die Convention-Plugins aus
// build-logic/ sie in den Modulen anwenden können. AGP 9 bringt Kotlin für Android-Module selbst mit;
// das Compose-Compiler-Plugin zieht KGP 2.4.21 auf den Klassenpfad (wie Warden).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.lint) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.roborazzi) apply false
    // Task pruefeModulgraph (Plan §2.1/§2.3).
    id("vigil.modulregeln")
}

// V-12 (Bericht 2026-10-09 §5): Spotless/ktlint zentral auf Wurzelprojekt und alle Module anwenden.
allprojects {
    pluginManager.apply("vigil.spotless")
}
