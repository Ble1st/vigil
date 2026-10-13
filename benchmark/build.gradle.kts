// :benchmark – Macrobenchmark (V-05, Bericht Abschnitt 5): misst den Kaltstart der App auf einem
// angeschlossenen Gerät/Emulator (`./gradlew :benchmark:connectedDebugAndroidTest`). Der Test-Code
// liegt in src/main/kotlin – bei com.android.test kompiliert AGP 9 die Haupt-Quelle des Test-APKs
// (src/androidTest bleibt ungenutzt). Testet :app
// (targetProjectPath), hängt sonst von nichts ab (pruefeModulgraph) und ist NICHT Teil von tools/pruefen.sh
// (kein Emulator im Pflichtlauf; das Skript prüft nur, dass das Baseline-Profil app/src/main/baseline-prof.txt
// existiert). Das zugehörige Baseline-Profil wird separat kuratiert bzw. per
// `./gradlew :app:generateR8testBaselineProfile` auf einem Gerät regeneriert.
plugins {
    // Das Plugin steht über die Wurzel-build.gradle.kts (apply false) bereits auf dem Klassenpfad
    // (AGP-Jar) – wie :testapk ohne Version deklariert. Kotlin kommt aus AGP 9 selbst
    // (BasePlugin verdrahtet die eingebaute Kotlin-Unterstützung auch für com.android.test;
    // ein kotlin-android-Plugin ist seit AGP 9 nicht mehr zulässig).
    id("com.android.test")
}

android {
    namespace = "de.ble1st.vigil.benchmark"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Die App, die gemessen wird.
    targetProjectPath = ":app"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.benchmark.macro.junit4)
    implementation(libs.androidx.test.ext.junit)
}
