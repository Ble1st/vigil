// :testapk – Installations-Probe für den Emulatortest (M4 Dl. 3, V-M4-08, #13/#15): eine leere App ohne Code
// (applicationId de.ble1st.vigil.testapp, Activity = android.app.Activity) mit genau einem gefährlichen Recht
// (CAMERA). Hängt von nichts ab (pruefeModulgraph), wird nie ausgeliefert; Signatur = Debug-Schlüssel.
// SDK-Stufen (compile/min/target) aus dem Version Catalog – eine Quelle mit den Convention-Plugins; die Module
// nutzen bewusst nicht vigil.android.* (kein Detekt/Robolectric/Lint-Wurzel für eine Probe-App).
plugins {
    id("com.android.application")
}

android {
    namespace = "de.ble1st.vigil.testapp"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        applicationId = "de.ble1st.vigil.testapp"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        lintConfig = rootProject.file("config/lint/lint.xml")
    }
}
