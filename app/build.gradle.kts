// :app – Kompositionswurzel (Plan §2.2): MainActivity, Device-Admin-Empfänger, Manifest. Kennt alle Module.
import java.util.Properties

plugins {
    id("vigil.android.app")
    id("vigil.android.compose")
    // V-05: Baseline-Profil – erzeugt :app:generateR8testBaselineProfile (auf einem Gerät, nie im Pflichtlauf).
    id("vigil.baselineprofile")
}

// Kurzer Commit-Stand für „Info“ in den Einstellungen (ohne Git: „unbekannt“); „-dirty“, wenn der Arbeitsbaum beim
// Bau nicht sauber ist (M7-D1-Befund 1: so ist sichtbar, ob eine APK genau einem Commit entspricht).
val commitKurz: String = providers.exec {
    commandLine("git", "rev-parse", "--short=10", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim().ifEmpty { "unbekannt" } }.getOrElse("unbekannt")
val arbeitsbaumSauber: Boolean = providers.exec {
    commandLine("git", "status", "--porcelain", "--untracked-files=no")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.isBlank() }.getOrElse(true)

// Hinweis (b) Emulator-Nachtest 24.10.2026: Der Pflichtlauf im pre-commit-Hook (V-13) baut, **bevor** der Commit
// existiert – HEAD ist dann der Vorgänger, die Änderungen liegen im Index, die APK hieß „<Vorgänger>-dirty“. Stimmen
// die getrackten Dateien des Arbeitsbaums mit dem Index überein (`git diff --quiet`), ist der Inhalt des künftigen
// Commits schon bekannt: sein Baum (`git write-tree`). Dann heißt der Stand „<HEAD>+baum:<Baum>“; nach dem Commit gilt
// `git log -1 --format=%t` = Baum (Zuordnung: `git log --format='%h %t' | grep <Baum>`). Liegt etwas nicht im Index
// (oder ist der Index unvollständig zusammengeführt), bleibt es bei „-dirty“. Das Gate selbst ändert sich nicht.
val arbeitsbaumGleichIndex: Boolean = providers.exec {
    commandLine("git", "diff", "--quiet")
    isIgnoreExitValue = true
}.result.map { it.exitValue == 0 }.getOrElse(false)
val indexBaum: String = if (!arbeitsbaumSauber && arbeitsbaumGleichIndex) {
    providers.exec {
        commandLine("git", "write-tree")
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.trim().take(10) }.getOrElse("")
} else {
    ""
}
val commit: String = when {
    commitKurz == "unbekannt" || arbeitsbaumSauber -> commitKurz
    Regex("[0-9a-f]{10}").matches(indexBaum) -> "$commitKurz+baum:$indexBaum"
    else -> "$commitKurz-dirty"
}

/** versionCode der App; die Update-Probe (M7) baut dieselbe App automatisch mit +1 (E-101). */
val vigilVersionCode: Int = 47
val vigilVersionName: String = "1.1.15"

/**
 * E-98: erwarteter Release-Fingerabdruck (SHA-256 des Signaturzertifikats) – **nur** aus
 * `tools/release-fingerprint.txt`
 * (erste Zeile, die weder leer ist noch mit `#` beginnt; vom Nutzer nach E-9 eingetragen). Leer ⇒ der Debug-Build zeigt
 * „kein Release-Fingerabdruck hinterlegt“, `assembleRelease` bricht ab (`pruefeReleaseFingerabdruck`).
 */
val releaseFingerabdruck: String = providers.fileContents(
    // Nur für den Probelauf `tools/release.sh --dry-run --fingerprint-file <datei>` (Wegwerf-Schlüssel): eine andere
    // Datei per -PvigilFingerprintDatei; ein echtes Release liest immer die Repo-Datei (das Skript erzwingt das).
    providers.gradleProperty("vigilFingerprintDatei").orNull
        ?.let { rootProject.layout.projectDirectory.file(it) }
        ?: rootProject.layout.projectDirectory.file("tools/release-fingerprint.txt"),
).asText.map { text ->
    text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }.orEmpty()
}.getOrElse("")

/**
 * E-9 Signierung ohne Schlüssel im Repo: `keystore.properties` liegt **außerhalb** des Repos (Standard
 * `~/.vigil-keys/keystore.properties`, überschreibbar per `-PvigilKeystoreProperties=<datei>`) mit `storeFile`,
 * `storePassword`, `keyAlias`, `keyPassword`. Fehlt die Datei, gibt es keine Release-Signatur und `assembleRelease`
 * bricht ab (`pruefeReleaseSignatur`). `-PvigilReleaseSignatur=skript` (nur `tools/release.sh`): Gradle baut die
 * Release-APK **unsigniert**, das Skript signiert sie mit `apksigner` (v3 + Rotations-Lineage, die Gradle nicht kann).
 */
val keystorePropertiesDatei: File = providers.gradleProperty("vigilKeystoreProperties").orNull
    ?.let { file(it) }
    ?: File(System.getProperty("user.home"), ".vigil-keys/keystore.properties")
val signaturDurchSkript: Boolean = providers.gradleProperty("vigilReleaseSignatur").orNull == "skript"
val keystoreWerte: Properties? = keystorePropertiesDatei.takeIf { it.isFile }?.let { datei ->
    Properties().apply { datei.inputStream().use { load(it) } }
}
val signaturFelder = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
val fehlendeSignaturFelder: List<String> = signaturFelder.filter { keystoreWerte?.getProperty(it).isNullOrBlank() }

android {
    namespace = "de.ble1st.vigil"

    if (keystoreWerte != null && fehlendeSignaturFelder.isEmpty()) {
        signingConfigs {
            create("release") {
                storeFile = file(keystoreWerte.getProperty("storeFile"))
                storePassword = keystoreWerte.getProperty("storePassword")
                keyAlias = keystoreWerte.getProperty("keyAlias")
                keyPassword = keystoreWerte.getProperty("keyPassword")
                // Plan §7/E-9: Schema v3 (trägt den Rotationsnachweis), v4 nur für ADB-Incremental – aus.
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = false
            }
        }
    }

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
        getByName("release") {
            // Ohne Datei bleibt die APK unsigniert – pruefeReleaseSignatur bricht den Build dann ohnehin ab.
            signingConfig = if (signaturDurchSkript) null else signingConfigs.findByName("release")
        }
        // M7 Dl. 2 (Plan §7/§8 M7): R8-Prüfbau für Agententests ohne Release-Schlüssel – wie release (R8, Shrink,
        // nicht debuggable, gleiches Paket ohne Suffix), aber debug-signiert, damit er per `adb install -r` über die
        // Debug-App passt (DO bleibt). Quellen aus src/main + src/release, **nie** src/debug (keine Simulatoren,
        // keine Debug-Empfänger; `pruefeR8test` belegt das mit apkanalyzer). NIE verteilen.
        create("r8test") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
        }
        // M7: Update-Probe für die Emulator-Karten V-M7-01/02 – dieselbe Debug-App (Debug-Signatur, Debug-Quellen),
        // nur mit versionCode + 1. Bau: `./gradlew :app:assembleUpdateProbe` ⇒ app/build/outputs/update-probe/.
        create("updateProbe") {
            initWith(getByName("debug"))
            matchingFallbacks += listOf("debug")
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    sourceSets.getByName("r8test") {
        java.directories += "src/release/java"
        kotlin.directories += "src/release/java"
    }
    sourceSets.getByName("updateProbe") {
        java.directories += "src/debug/java"
        kotlin.directories += "src/debug/java"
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
                "E-98: tools/release-fingerprint.txt enthält keinen Release-Fingerabdruck – " +
                    "assembleRelease abgebrochen. Der Nutzer trägt den SHA-256 des Vigil-Release-Zertifikats " +
                    "ein (docs/RELEASE-SCHLUESSEL.md, E-9).",
            )
        }
        if (hex.length != 64 || !hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            throw GradleException("E-98: tools/release-fingerprint.txt: „$wert“ ist kein SHA-256 (64 Hex-Zeichen).")
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(pruefeReleaseFingerabdruck) }

// E-9: ohne keystore.properties (außerhalb des Repos) kein Release-Build – kein Rückfall auf den Debug-Schlüssel.
val pruefeReleaseSignatur = tasks.register("pruefeReleaseSignatur") {
    val pfad = keystorePropertiesDatei.absolutePath
    val vorhanden = keystoreWerte != null
    val fehlend = fehlendeSignaturFelder
    inputs.property("pfad", pfad)
    inputs.property("vorhanden", vorhanden)
    inputs.property("fehlend", fehlend)
    doLast {
        if (!vorhanden) {
            throw GradleException(
                "E-9: keine keystore.properties unter $pfad – assembleRelease abgebrochen (kein Rückfall auf den " +
                    "Debug-Schlüssel). Datei außerhalb des Repos anlegen (docs/RELEASE-SCHLUESSEL.md) oder " +
                    "-PvigilKeystoreProperties=<datei> angeben.",
            )
        }
        if (fehlend.isNotEmpty()) {
            throw GradleException("E-9: $pfad: es fehlen ${fehlend.joinToString()} – assembleRelease abgebrochen.")
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(pruefeReleaseSignatur) }

// M7 Dl. 2: r8test-APK mit apkanalyzer prüfen (tools/apk-pruefen.sh, dieselbe Prüfung wie tools/release.sh):
// debuggable=false, keine Vigil-Klasse aus einem Paket „debug“, kein Simulator – im Dex, im Manifest und
// laut R8-Mapping.
val pruefeR8test = tasks.register("pruefeR8test") {
    group = "verification"
    description = "Prüft die r8test-APK mit apkanalyzer: nicht debuggable, keine Debug-/Simulator-Klassen."
    val apk = layout.buildDirectory.file("outputs/apk/r8test/app-r8test.apk")
    val mapping = layout.buildDirectory.file("outputs/mapping/r8test/mapping.txt")
    val skript = rootProject.layout.projectDirectory.file("tools/apk-pruefen.sh")
    val sdk = androidComponents.sdkComponents.sdkDirectory
    dependsOn("assembleR8test")
    inputs.file(apk)
    inputs.file(mapping)
    inputs.file(skript)
    doLast {
        val prozess = ProcessBuilder(
            "bash",
            skript.asFile.absolutePath,
            apk.get().asFile.absolutePath,
            mapping.get().asFile.absolutePath,
        ).redirectErrorStream(true)
        prozess.environment()["APKANALYZER"] =
            sdk.get().file("cmdline-tools/latest/bin/apkanalyzer").asFile.absolutePath
        prozess.environment()["JAVA_HOME"] = System.getProperty("java.home")
        val p = prozess.start()
        val ausgabe = p.inputStream.bufferedReader().readText().trim()
        val code = p.waitFor()
        logger.lifecycle(ausgabe)
        if (code !=
            0) throw GradleException("pruefeR8test: apk-pruefen meldet Exit $code – r8test enthält Debug-Anteile")
    }
}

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
    // V-05: installiert das Baseline-Profil (app/src/main/baseline-prof.txt) zur Laufzeit.
    implementation(libs.androidx.profileinstaller)
}
