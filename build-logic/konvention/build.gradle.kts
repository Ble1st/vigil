plugins {
    `kotlin-dsl`
    // V-12: Spotless direkt auf build-logic anwenden (ein Convention-Plugin kann sich nicht selbst kompilieren).
    alias(libs.plugins.spotless)
}

// V-12: ktlint-Version direkt aus dem Catalog (gradle/libs.versions.toml, `ktlint`) – eine Quelle (kein
// gespiegeltes Literal mehr). `libs` ist im Script-Rumpf der typ-sichere Accessor (build-logic/settings.gradle.kts
// bindet den Catalog ein); im plugins-Block gibt es ihn nicht, daher hier unterhalb davon.
val ktlintVersion: String = libs.versions.ktlint.get()

group = "de.ble1st.vigil.buildlogic"

// Nur zum Kompilieren: die Plugins selbst stehen über die Wurzel-build.gradle.kts (apply false) auf dem
// Klassenpfad der Module.
dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.compose.gradle.plugin)
    // V-05: Das androidx.baselineprofile-Plugin als Laufzeitabhängigkeit – das Convention-Plugin
    // vigil.baselineprofile (nur :app) wendet es per pluginManager an. So landet es auf dem Klassenpfad des
    // Builds, ohne dass ein Modul das androidx-Plugin selbst deklarieren muss.
    implementation(libs.androidx.baselineprofile.gradle.plugin)
    // V-12: Das Spotless-Plugin als Laufzeitabhängigkeit – vigil.spotless wendet es per pluginManager an.
    implementation(libs.spotless.gradle.plugin)
}

gradlePlugin {
    plugins {
        register("vigilJvm") {
            id = "vigil.jvm"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilJvmPlugin"
        }
        register("vigilAndroidLib") {
            id = "vigil.android.lib"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilAndroidLibPlugin"
        }
        register("vigilAndroidCompose") {
            id = "vigil.android.compose"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilAndroidComposePlugin"
        }
        register("vigilAndroidApp") {
            id = "vigil.android.app"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilAndroidAppPlugin"
        }
        register("vigilBaselineprofile") {
            id = "vigil.baselineprofile"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilBaselineprofilePlugin"
        }
        register("vigilDetekt") {
            id = "vigil.detekt"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilDetektPlugin"
        }
        register("vigilSpotless") {
            id = "vigil.spotless"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilSpotlessPlugin"
        }
        register("vigilModulregeln") {
            id = "vigil.modulregeln"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilModulregelnPlugin"
        }
    }
}

// V-12: build-logic-Quellen selbst mit ktlint formatieren.
spotless {
    kotlin {
        target("src/**/*.kt")
        targetExclude("**/build/**")
        ktlint(ktlintVersion)
    }
    kotlinGradle {
        target("*.kts")
        targetExclude("**/build/**")
        ktlint(ktlintVersion)
    }
}
