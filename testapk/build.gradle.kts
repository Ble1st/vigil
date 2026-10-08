// :testapk – Installations-Probe für den Emulatortest (M4 Dl. 3, V-M4-08, #13/#15): eine leere App ohne Code
// (applicationId de.ble1st.vigil.testapp, Activity = android.app.Activity) mit genau einem gefährlichen Recht
// (CAMERA). Hängt von nichts ab (pruefeModulgraph), wird nie ausgeliefert; Signatur = Debug-Schlüssel.
plugins {
    id("com.android.application")
}

android {
    namespace = "de.ble1st.vigil.testapp"
    compileSdk = 37

    defaultConfig {
        applicationId = "de.ble1st.vigil.testapp"
        minSdk = 35
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        lintConfig = rootProject.file("config/lint/lint.xml")
    }
}
