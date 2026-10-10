package de.ble1st.vigil.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * `vigil.baselineprofile` (V-05, nur `:app`): Baseline-Profil nach dem offiziellen Muster
 * (developer.android.com/topic/performance/baselineprofiles) – das `androidx.baselineprofile`-Plugin
 * (über build-logic als Laufzeitabhängigkeit auf dem Klassenpfad des Builds) liest
 * `app/src/main/baseline-prof.txt` ein und erzeugt die Generate-Tasks
 * `:app:generateR8testBaselineProfile` / `:app:generateReleaseBaselineProfile` (nur für
 * nicht-debuggbare Buildtypen; es gibt kein `generateDebugBaselineProfile`). AGP bettet die Datei in
 * nicht-debuggbare APKs ein (`assets/dexopt/baseline.prof`; in Debug-APKs wird sie nur kompiliert
 * und geprüft), `androidx.profileinstaller` (app/build.gradle.kts) installiert sie zur Laufzeit.
 *
 * Die Generierung braucht ein angeschlossenes Gerät/Emulator und ist **nie** Teil von `tools/pruefen.sh`
 * (kein Emulator im Pflichtlauf; das Skript prüft nur, dass die Datei existiert). Das vorhandene Profil
 * ist kuratiert – der Kommentar in `app/src/main/baseline-prof.txt` nennt den Regenerierungsweg.
 */
class VigilBaselineprofilePlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("androidx.baselineprofile")
        Unit
    }
}
