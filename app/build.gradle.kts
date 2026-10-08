// :app – Kompositionswurzel (Plan §2.2): MainActivity, Device-Admin-Empfänger, Manifest. Kennt alle Module.
plugins {
    id("vigil.android.app")
    id("vigil.android.compose")
}

// Kurzer Commit-Stand für „Info“ in den Einstellungen (ohne Git: „unbekannt“).
val commit: String = providers.exec {
    commandLine("git", "rev-parse", "--short=10", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim().ifEmpty { "unbekannt" } }.getOrElse("unbekannt")

/** versionCode der App; die Update-Probe (M7) baut dieselbe App mit +1. */
val vigilVersionCode: Int = 7
val vigilVersionName: String = "0.7.0"

/**
 * E-98: erwarteter Release-Fingerabdruck (SHA-256 des Signaturzertifikats) – **nur** aus `tools/release-fingerprint.txt`
 * (erste Zeile, die weder leer ist noch mit `#` beginnt; vom Nutzer nach E-9 eingetragen). Leer ⇒ der Debug-Build zeigt
 * „kein Release-Fingerabdruck hinterlegt“, `assembleRelease` bricht ab (`pruefeReleaseFingerabdruck`).
 */
val releaseFingerabdruck: String = providers.fileContents(
    rootProject.layout.projectDirectory.file("tools/release-fingerprint.txt"),
).asText.map { text ->
    text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }.orEmpty()
}.getOrElse("")

android {
    namespace = "de.ble1st.vigil"

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "de.ble1st.vigil"
        versionCode = vigilVersionCode
        versionName = vigilVersionName
        buildConfigField("String", "COMMIT", "\"$commit\"")
        buildConfigField("String", "RELEASE_FINGERPRINT", "\"$releaseFingerabdruck\"")
    }

    buildTypes {
        // M7: Update-Probe für die Emulator-Karten V-M7-01/02 – dieselbe Debug-App (Debug-Signatur, Debug-Quellen),
        // nur mit versionCode + 1. Bau: `./gradlew :app:assembleUpdateProbe` ⇒ app/build/outputs/update-probe/.
        create("updateProbe") {
            initWith(getByName("debug"))
            matchingFallbacks += listOf("debug")
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    sourceSets.getByName("updateProbe") {
        java.srcDir("src/debug/java")
        kotlin.srcDir("src/debug/java")
        manifest.srcFile("src/debug/AndroidManifest.xml")
    }
}

androidComponents {
    onVariants(selector().withBuildType("updateProbe")) { v ->
        v.outputs.forEach { o ->
            o.versionCode.set(vigilVersionCode + 1)
            o.versionName.set("$vigilVersionName-probe")
        }
    }
}

// E-98: ohne hinterlegten Fingerabdruck kein Release-Build (klarer Abbruch statt einer unprüfbaren App).
val pruefeReleaseFingerabdruck = tasks.register("pruefeReleaseFingerabdruck") {
    val wert = releaseFingerabdruck
    inputs.property("fingerabdruck", wert)
    doLast {
        val hex = wert.replace(":", "").replace(" ", "")
        if (wert.isBlank()) {
            throw GradleException(
                "E-98: tools/release-fingerprint.txt enthält keinen Release-Fingerabdruck – assembleRelease abgebrochen. " +
                    "Der Nutzer trägt den SHA-256 des Vigil-Release-Zertifikats ein (docs/RELEASE-SCHLUESSEL.md, E-9).",
            )
        }
        if (hex.length != 64 || !hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            throw GradleException("E-98: tools/release-fingerprint.txt: „$wert“ ist kein SHA-256 (64 Hex-Zeichen).")
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(pruefeReleaseFingerabdruck) }

// Update-Probe nach app/build/outputs/update-probe/ kopieren (Pfad für die Testanleitung).
val updateProbeKopieren = tasks.register<Copy>("updateProbeKopieren") {
    from(layout.buildDirectory.dir("outputs/apk/updateProbe")) { include("*.apk") }
    into(layout.buildDirectory.dir("outputs/update-probe"))
}
tasks.matching { it.name == "assembleUpdateProbe" }.configureEach { finalizedBy(updateProbeKopieren) }

dependencies {
    implementation(project(":kern"))
    implementation(project(":geraet"))
    implementation(project(":daten"))
    implementation(project(":waechter"))
    implementation(project(":laufzeit"))
    implementation(project(":design"))
    implementation(project(":ui"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment)
    // KachelEntschaerfenActivity: ViewModel der Seite aus :ui (viewModel { … }).
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.core)
}
