// Oberste Build-Datei: Plugins werden hier nur deklariert, angewendet im Modul :app.
plugins {
    alias(libs.plugins.android.application) apply false
    // Compose-Compiler: zieht KGP 2.4.20 auf den Klassenpfad (AGP 9 bringt Kotlin selbst mit,
    // ein separates kotlin-android-Plugin ist nicht nötig – wie bei Warden).
    alias(libs.plugins.kotlin.compose) apply false
}
