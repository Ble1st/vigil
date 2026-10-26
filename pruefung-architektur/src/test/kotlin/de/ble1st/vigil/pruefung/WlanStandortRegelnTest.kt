package de.ble1st.vigil.pruefung

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * **F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026 „optional“, Plan E-113): die Öffnung ist eng.** Bis
 * 1.1.10 hatte Vigil kein Sensorrecht im Manifest (Konzept: Vigil vermeidet Sensorrechte; `PRIVACY.md` „kein
 * Standort“) – geprüft war nur „Sensorrechte nie GRANTED“ (`ArchitekturTest`, bleibt unverändert). Jetzt gilt:
 *
 * 1. Im Manifest der Vigil-Module (nicht `:testapk`, `:benchmark`) steht als Sensorrecht **nur** `ACCESS_FINE_LOCATION`
 *    mit `ACCESS_COARSE_LOCATION`, **nur** in `:waechter` (der WLAN-Leser) – nie `ACCESS_BACKGROUND_LOCATION`, nie
 *    `NEARBY_WIFI_DEVICES`, kein anderes Sensorrecht.
 * 2. Den einzigen Berechtigungsdialog startet die WLAN-Seite (`ui/waechter/Wlananzeige.kt`) – nur dort ein
 *    `RequestPermission(s)`-Vertrag oder `requestPermissions(`.
 * 3. `FLAG_INCLUDE_LOCATION_INFO` nur in der Wache (`laufzeit/anker/Wlanwache.kt`), `getConfiguredNetworks` in
 *    `src/main` nur im Leser (`waechter/WlanLeser.kt`).
 * 4. **Kein Standort selbst:** keine Ortsabfrage (`getLastKnownLocation`, `requestLocationUpdates`, Fused Location,
 *    Geocoder, GNSS, `android.location.Location`) in `src/main` und `src/debug`; `LocationManager` nur in der DPM-Hülle
 *    (Schalterstand `isLocationEnabled`, `location_enforce`).
 * 5. **Kein Scan:** kein `startScan(`, kein `getScanResults`/`scanResults` in `src/main` und `src/debug`.
 */
class WlanStandortRegelnTest {
    private val projekt: KoScope = Konsist.scopeFromProject()

    private fun quellen(): List<KoFileDeclaration> = projekt.files.filter { f ->
        f.moduleName !in AUSSERHALB && ("/src/main/" in f.path || "/src/debug/" in f.path)
    }

    private fun produktion(): List<KoFileDeclaration> = quellen().filter { "/src/main/" in it.path }

    private fun erwarteLeer(regel: String, verstoesse: List<String>) =
        assertTrue(verstoesse.isEmpty()) { "$regel:\n" + verstoesse.joinToString("\n") }

    @Test
    fun `Manifest - Sensorrecht nur FINE mit COARSE in waechter, nie Hintergrund-Standort oder NEARBY_WIFI_DEVICES`() {
        val manifeste = projektwurzel().walkTopDown()
            .filter { it.name == "AndroidManifest.xml" && "/src/" in it.path && "/build/" !in it.path }
            .filter { m -> AUSSERHALB.none { "/$it/" in m.path.replace(projektwurzel().path, "") } }
            .toList()
        assertTrue(manifeste.size >= 5) { "Manifeste nicht gefunden: $manifeste" }
        val rechte = manifeste.flatMap { m ->
            RECHT.findAll(m.readText()).map { m.path.removePrefix(projektwurzel().path) to it.groupValues[1] }.toList()
        }
        erwarteLeer(
            "verbotenes Recht im Manifest (E-113: kein Hintergrund-Standort, kein NEARBY_WIFI_DEVICES)",
            rechte.filter { (_, r) -> r in VERBOTEN }.map { "${it.first}: ${it.second}" },
        )
        val sensor = rechte.filter { (_, r) -> r.removePrefix("android.permission.") in SENSORRECHTE }
        assertEquals(
            setOf(WAECHTER_MANIFEST to FEIN, WAECHTER_MANIFEST to GROB),
            sensor.toSet(),
        ) { "Sensorrechte im Manifest nur ACCESS_FINE_LOCATION + ACCESS_COARSE_LOCATION in :waechter: $sensor" }
    }

    @Test
    fun `Berechtigungsdialog nur auf der WLAN-Seite`() {
        val dialog = quellen().filter { d -> DIALOG.containsMatchIn(nurCode(d.text)) }.map { it.path }
        erwarteLeer("Berechtigungsdialog außerhalb der WLAN-Seite", dialog.filterNot { it.endsWith(WLAN_SEITE) })
        assertTrue(dialog.any { it.endsWith(WLAN_SEITE) }) { "WLAN-Seite fragt das Standortrecht nicht (Leiche?)" }
        assertTrue(DIALOG.containsMatchIn("rememberLauncherForActivityResult(Contracts.RequestPermission())"))
        assertTrue(DIALOG.containsMatchIn("activity.requestPermissions(arrayOf(x), 1)"))
        assertFalse(DIALOG.containsMatchIn("ActivityResultContracts.OpenDocument()"))
    }

    @Test
    fun `Standort-Flagge nur in der Wache, gespeicherte WLANs nur im Leser`() {
        val flagge = produktion().filter { "FLAG_INCLUDE_LOCATION_INFO" in nurCode(it.text) }.map { it.path }
        assertEquals(listOf(true), flagge.map { it.endsWith(WACHE) }.distinct()) { "Standort-Flagge: $flagge" }
        val liste = produktion().filter { KONFIGURATIONEN.containsMatchIn(nurCode(it.text)) }.map { it.path }
        assertEquals(listOf(true), liste.map { it.endsWith(LESER) }.distinct()) { "getConfiguredNetworks: $liste" }
        assertTrue(KONFIGURATIONEN.containsMatchIn("wm?.configuredNetworks"))
        assertTrue(KONFIGURATIONEN.containsMatchIn("wm.getConfiguredNetworks()"))
        assertFalse(KONFIGURATIONEN.containsMatchIn("getCallerConfiguredNetworks()"))
    }

    @Test
    fun `kein Standort selbst und kein Scan`() {
        erwarteLeer(
            "Ortsabfrage im Code (E-113: Vigil liest nie einen Standort)",
            quellen().flatMap { d -> ORTSABFRAGE.findAll(nurCode(d.text)).map { "${d.path}: ${it.value}" }.toList() },
        )
        erwarteLeer(
            "LocationManager außerhalb der DPM-Hülle",
            quellen().filter { "LocationManager" in nurCode(it.text) }.map { it.path }
                .filterNot { it.endsWith(DPM_HUELLE) },
        )
        erwarteLeer(
            "WLAN-Scan im Code (kein startScan, keine Scan-Ergebnisse)",
            quellen().flatMap { d -> SCAN.findAll(nurCode(d.text)).map { "${d.path}: ${it.value}" }.toList() },
        )
        listOf(
            "lm.getLastKnownLocation(p)", "requestLocationUpdates(a, b, c)", "import android.location.Location",
            "LocationServices.getFusedLocationProviderClient(c)", "Geocoder(context)", "registerGnssStatusCallback(x)",
        ).forEach { assertTrue(ORTSABFRAGE.containsMatchIn(it)) { it } }
        assertFalse(ORTSABFRAGE.containsMatchIn("import android.location.LocationManager"))
        assertTrue(SCAN.containsMatchIn("wm.startScan()") && SCAN.containsMatchIn("wm.scanResults"))
    }

    private fun nurCode(text: String): String = text
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
        .replace(Regex("//[^\\n]*"), " ")

    private fun projektwurzel(): File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private companion object {
        const val PRUEFMODUL = "pruefung-architektur"

        /** Nicht Vigil: Test-App, Benchmark und dieses Prüfmodul. */
        val AUSSERHALB = setOf(PRUEFMODUL, "testapk", "benchmark")

        const val FEIN = "android.permission.ACCESS_FINE_LOCATION"
        const val GROB = "android.permission.ACCESS_COARSE_LOCATION"
        const val WAECHTER_MANIFEST = "/waechter/src/main/AndroidManifest.xml"
        const val WLAN_SEITE = "/ui/src/main/kotlin/de/ble1st/vigil/ui/waechter/Wlananzeige.kt"
        const val WACHE = "/laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/anker/Wlanwache.kt"
        const val LESER = "/waechter/src/main/kotlin/de/ble1st/vigil/waechter/WlanLeser.kt"
        const val DPM_HUELLE = "/geraet/src/main/kotlin/de/ble1st/vigil/geraet/AndroidDpmZugriff.kt"

        val RECHT = Regex("""<uses-permission[^>]*android:name="([^"]+)"""")

        /** Sensorrechte wie `ArchitekturTest.SENSORRECHTE`, dazu Aktivität und Medien-Standort. */
        val SENSORRECHTE = setOf(
            "CAMERA", "RECORD_AUDIO", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION",
            "BODY_SENSORS", "BODY_SENSORS_BACKGROUND", "ACTIVITY_RECOGNITION", "ACCESS_MEDIA_LOCATION",
        )

        val VERBOTEN = setOf(
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.NEARBY_WIFI_DEVICES",
        )

        val DIALOG = Regex("""\bRequest(?:Multiple)?Permissions?\(\)|\brequestPermissions\(""")
        val KONFIGURATIONEN = Regex("""(?<![A-Za-z])(?:getConfiguredNetworks\(|configuredNetworks\b)""")
        val ORTSABFRAGE = Regex(
            """\b(?:getLastKnownLocation|requestLocationUpdates|requestSingleUpdate|getCurrentLocation|""" +
                """FusedLocationProviderClient|getFusedLocationProviderClient|LocationServices|Geocoder|""" +
                """registerGnssStatusCallback|registerGnssMeasurementsCallback|addNmeaListener|LocationListener|""" +
                """LocationRequest)\b|\bandroid\.location\.Location\b(?!Manager)""",
        )
        val SCAN = Regex("""\bstartScan\(|\bgetScanResults\(|\.scanResults\b""")
    }
}
