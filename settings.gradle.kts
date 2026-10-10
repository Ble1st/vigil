pluginManagement {
    // Convention-Plugins (Plan §2.3): vigil.jvm, vigil.android.lib, vigil.android.compose,
    // vigil.android.app, vigil.detekt, vigil.modulregeln.
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Vigil"

// 10 Module (Plan §2.1, Entscheidung E-15 vom 07.10.2026) + :testapk (Installations-Probe für den Emulatortest,
// M4 Dl. 3, hängt von nichts ab) + :benchmark (V-05: Macrobenchmark, testet :app, nie Teil von tools/pruefen.sh).
// Erlaubte Richtungen prüft ./gradlew pruefeModulgraph.
include(
    ":app",
    ":kern",
    ":geraet",
    ":daten",
    ":waechter",
    ":laufzeit",
    ":design",
    ":ui",
    ":testing",
    ":pruefung-architektur",
    ":testapk",
    ":benchmark",
)
