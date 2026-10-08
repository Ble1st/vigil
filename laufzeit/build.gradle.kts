// :laufzeit – VigilAdminService, Empfänger, Worker, Alarme, Kanäle, Strang (Plan §2.2).
plugins {
    id("vigil.android.lib")
}

android {
    namespace = "de.ble1st.vigil.laufzeit"
}

dependencies {
    implementation(project(":kern"))
    implementation(project(":daten"))
    implementation(project(":geraet"))
    implementation(project(":waechter"))
    // Sitzungsende bei Hintergrund (ProcessLifecycleOwner, Plan §4.5).
    implementation(libs.androidx.lifecycle.process)
    // Der eine Strang (Plan §2.8): limitedParallelism(1) + SupervisorJob.
    implementation(libs.kotlinx.coroutines.core)
    // Melder (NotificationCompat, ContextCompat).
    implementation(libs.androidx.core.ktx)
    // Takte 6 h / 24 h / 7 d und Boot-Arbeit (Plan §2.8).
    implementation(libs.androidx.work.runtime)
    testImplementation(project(":testing"))
    testImplementation(libs.androidx.work.testing)
}
