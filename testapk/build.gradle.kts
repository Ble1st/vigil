// :testapk – Installations-Probe für den Emulatortest (M4 Dl. 3, V-M4-08, #13/#15): eine leere App ohne Code
// (applicationId de.ble1st.vigil.testapp, Activity = android.app.Activity) mit genau einem gefährlichen Recht
// (CAMERA). Seit 1.1.0 zusätzlich die Bautypen „eingriff“ (Attrappen für den Wächter Eingriffswerkzeuge),
// „lauscher“ (echter Auslöser für den Wächter Kamera/Mikrofon bei Sperre) und „anzeige“ (echter Auslöser für den
// Wächter Bildschirmübertragung), siehe unten.
// Hängt von nichts ab (pruefeModulgraph), wird nie ausgeliefert; Signatur = Debug-Schlüssel.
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

    // F-Eingriffswerkzeuge (1.1.0): zweite Probe als Bautyp „eingriff“ (eigene applicationId …testapp.eingriff, Debug-
    // Schlüssel) mit ATTRAPPEN eines Xposed-Moduls (Manifest-Metadaten, assets/xposed_init, META-INF/xposed/) und eines
    // Frida-Gadgets (lib/<abi>/libfrida-gadget.so als Textdatei) – kein Xposed-, kein Frida-Code. Quellsatz
    // src/eingriff; gebaut von tools/pruefen.sh (:testapk:assembleEingriff), Ausgabe
    // testapk/build/outputs/apk/eingriff/testapk-eingriff.apk. Der Debug-Bautyp (testapk-debug.apk) bleibt unverändert.
    buildTypes {
        create("eingriff") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".eingriff"
            versionNameSuffix = "-eingriff"
        }
        // F-Kamera/Mikrofon bei Sperre (1.1.0): dritte Probe „lauscher“ (…testapp.lauscher, Debug-Schlüssel) – eine
        // Activity startet einen Vordergrunddienst (Typ microphone bzw. camera), der nach einer Verzögerung N Sekunden
        // per AudioRecord aufnimmt bzw. die Kamera per Camera2 öffnet; alle Daten werden sofort verworfen (nichts
        // gespeichert, kein Netz). Quellsatz src/lauscher; gebaut von tools/pruefen.sh (:testapk:assembleLauscher),
        // Ausgabe testapk/build/outputs/apk/lauscher/testapk-lauscher.apk. Debug und „eingriff“ bleiben unverändert.
        create("lauscher") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".lauscher"
            versionNameSuffix = "-lauscher"
        }
        // F-Bildschirmübertragung (1.1.0): vierte Probe „anzeige“ (…testapp.anzeige, Debug-Schlüssel) – eine Activity
        // startet einen Vordergrunddienst, der nach einer Verzögerung N Sekunden ein öffentliches virtuelles Display
        // (eigener Inhalt, ohne Sonderrecht) bzw. eine MediaProjection-Bildschirmaufnahme (Zustimmungsdialog) in einen
        // ImageReader anlegt; jedes Bild wird sofort verworfen (nichts gespeichert, kein Netz). Quellsatz src/anzeige;
        // gebaut von tools/pruefen.sh (:testapk:assembleAnzeige), Ausgabe
        // testapk/build/outputs/apk/anzeige/testapk-anzeige.apk. Debug, „eingriff“ und „lauscher“ bleiben unverändert.
        create("anzeige") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".anzeige"
            versionNameSuffix = "-anzeige"
        }
    }

    // Die Attrappe ist kein ELF: nicht strippen (sonst Warnung „Unable to strip“), unverändert verpacken.
    packaging {
        jniLibs {
            keepDebugSymbols += "**/libfrida-gadget.so"
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        lintConfig = rootProject.file("config/lint/lint.xml")
    }
}
