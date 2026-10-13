package de.ble1st.vigil.buildlogic

import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.Lint
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType

/**
 * Gemeinsame Werte aller Vigil-Module (Plan §2.3). Die SDK-Stufen stehen **nur** im Version Catalog
 * (`gradle/libs.versions.toml`: `androidCompileSdk`, `androidMinSdk`, `androidTargetSdk`) und werden von hier und
 * von den eigenständigen Modulen :testapk/:benchmark gelesen.
 */
internal object Vigil {
    /** Bytecode-Ziel für JVM- und Android-Module; das Build-JDK ist 25. */
    val JAVA_ZIEL: JavaVersion = JavaVersion.VERSION_17
    const val JAVA_ZIEL_INT = 17
}

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

/** Eine ganzzahlige SDK-Stufe aus dem Version Catalog (`androidCompileSdk` usw.). */
internal fun Project.sdkStufe(version: String): Int =
    libs.findVersion(version).orElseThrow { IllegalStateException("Version Catalog: Version „$version“ fehlt") }
        .requiredVersion.toInt()

internal fun VersionCatalog.lib(alias: String): Provider<MinimalExternalModuleDependency> =
    findLibrary(alias).orElseThrow { IllegalStateException("Version Catalog: Bibliothek „$alias“ fehlt") }

/** Lint-Einstellungen für alle Module (Android und JVM über com.android.lint). */
internal fun Lint.vigilLint(project: Project) {
    abortOnError = true
    // Sicherheits-Checks sind in config/lint/lint.xml auf „error“ hochgestuft; sonstige Warnungen bleiben Warnungen.
    warningsAsErrors = false
    checkDependencies = false
    lintConfig = project.rootProject.file("config/lint/lint.xml")
}

/** Android-Grundeinstellungen für App und Bibliotheken. */
internal fun CommonExtension.vigilAndroid(project: Project) {
    compileSdk = project.sdkStufe("androidCompileSdk")
    defaultConfig.minSdk = project.sdkStufe("androidMinSdk")
    compileOptions.sourceCompatibility = Vigil.JAVA_ZIEL
    compileOptions.targetCompatibility = Vigil.JAVA_ZIEL
    lint.vigilLint(project)
    // Robolectric-/Compose-Tests lesen echte Ressourcen (Farben, Themes, Strings).
    testOptions.unitTests.isIncludeAndroidResources = true
}

/**
 * Robolectric offline (Muster Warden): Gradle löst das android-all-JAR auf (Cache, Prüfsummen) statt
 * Robolectric zur Testlaufzeit selbst aus dem Netz zu laden. Version muss zu `sdk=` in
 * src/test/resources/robolectric.properties passen.
 */
internal fun Project.robolectricOffline() {
    val androidAll = configurations.create("robolectricAndroidAll") {
        isCanBeConsumed = false
        isTransitive = false
    }
    dependencies.add(androidAll.name, libs.lib("robolectric-android-all"))
    val ziel = layout.buildDirectory.dir("robolectric-android-all")
    val kopieren = tasks.register<Sync>("robolectricAndroidAllKopieren") {
        from(androidAll)
        into(ziel)
    }
    val zielPfad = ziel.get().asFile.absolutePath
    tasks.withType<Test>().configureEach {
        inputs.files(kopieren).withPropertyName("robolectricAndroidAll")
            .withPathSensitivity(org.gradle.api.tasks.PathSensitivity.NAME_ONLY)
        systemProperty("robolectric.offline", "true")
        systemProperty("robolectric.dependency.dir", zielPfad)
        // Robolectric (NATIVE-Grafik) + Compose brauchen mehr als 512 MB Heap.
        maxHeapSize = "2g"
        // SDK 37 unter Robolectric braucht diese Öffnungen ab JDK 17 (in Warden belegt).
        jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED", "--add-opens=java.base/java.io=ALL-UNNAMED")
    }
}
