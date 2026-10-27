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
 *    mit `ACCESS_COARSE_LOCATION` (seit 1.1.14, E-114, dazu `ACCESS_BACKGROUND_LOCATION`), **nur** in `:waechter`
 *    (der WLAN-Leser) – nie `NEARBY_WIFI_DEVICES`, kein anderes Sensorrecht.
 * 2. Den einzigen Berechtigungsdialog startet die WLAN-Seite (`ui/waechter/Wlananzeige.kt`) – nur dort ein
 *    `RequestPermission(s)`-Vertrag oder `requestPermissions(`.
 * 3. `FLAG_INCLUDE_LOCATION_INFO` nur in der Wache (`laufzeit/anker/Wlanwache.kt`), `getConfiguredNetworks` in
 *    `src/main` nur im Leser (`waechter/WlanLeser.kt`).
 * 4. **Kein Standort selbst:** keine Ortsabfrage (`getLastKnownLocation`, `requestLocationUpdates`, Fused Location,
 *    Geocoder, GNSS, `android.location.Location`) in `src/main` und `src/debug`; `LocationManager` nur in der DPM-Hülle
 *    (Schalterstand `isLocationEnabled`, `location_enforce`).
 * 5. **Kein Scan:** kein `startScan(`, kein `getScanResults`/`scanResults` in `src/main` und `src/debug`.
 *
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026 „Standortrecht im Hintergrund genehmigt“, Plan E-114):**
 * Regel 1 lässt jetzt zusätzlich `ACCESS_BACKGROUND_LOCATION` zu – nur in `:waechter`. Dazu:
 * 6. **Hintergrund-Standort nie selbst gewährt:** `ACCESS_BACKGROUND_LOCATION` steht im Code nur auf der WLAN-Seite
 *    (Anfrage, allein – nie zusammen mit einem anderen Recht in einem Aufruf), im Dienst und im Leser (je
 *    `checkSelfPermission`) und im Debug-Befehl; nie in einer Datei mit `setPermissionGrantState`,
 *    `PERMISSION_GRANT_STATE_GRANTED` oder `setPermissionPolicy`; keine Richtlinie `PERMISSION_POLICY_AUTO_GRANT`; die
 *    Selbstgewährung nennt kein Standortrecht.
 * 7. **Kein Vordergrunddienst vom Typ Standort:** kein `foregroundServiceType` mit `location`, kein
 *    `FOREGROUND_SERVICE_LOCATION` im Manifest, kein `FOREGROUND_SERVICE_TYPE_LOCATION` im Code.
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
    fun `Manifest - Sensorrecht nur FINE, COARSE und BACKGROUND in waechter, nie NEARBY_WIFI_DEVICES`() {
        val manifeste = projektwurzel().walkTopDown()
            .filter { it.name == "AndroidManifest.xml" && "/src/" in it.path && "/build/" !in it.path }
            .filter { m -> AUSSERHALB.none { "/$it/" in m.path.replace(projektwurzel().path, "") } }
            .toList()
        assertTrue(manifeste.size >= 5) { "Manifeste nicht gefunden: $manifeste" }
        val rechte = manifeste.flatMap { m ->
            RECHT.findAll(m.readText()).map { m.path.removePrefix(projektwurzel().path) to it.groupValues[1] }.toList()
        }
        erwarteLeer(
            "verbotenes Recht im Manifest (E-113/E-114: kein NEARBY_WIFI_DEVICES, kein Standort-Vordergrunddienst)",
            rechte.filter { (_, r) -> r in VERBOTEN }.map { "${it.first}: ${it.second}" },
        )
        val sensor = rechte.filter { (_, r) -> r.removePrefix("android.permission.") in SENSORRECHTE }
        assertEquals(
            setOf(WAECHTER_MANIFEST to FEIN, WAECHTER_MANIFEST to GROB, WAECHTER_MANIFEST to HINTERGRUND),
            sensor.toSet(),
        ) { "Sensorrechte im Manifest nur FINE + COARSE + BACKGROUND (E-114) in :waechter: $sensor" }
        assertEquals(1, sensor.count { it.second == HINTERGRUND }) { "Hintergrund-Standort genau einmal: $sensor" }
    }

    /** E-114: `ACCESS_BACKGROUND_LOCATION` nie selbst gewährt, nie mit einem anderen Recht in einer Anfrage. */
    @Test
    fun `Hintergrund-Standort nie selbst gewaehrt und nur an den erlaubten Stellen`() {
        val mitHintergrund = quellen().filter { HINTERGRUND_NAME in nurCode(it.text) }.map { it.path }
        erwarteLeer(
            "ACCESS_BACKGROUND_LOCATION außerhalb von WLAN-Seite, Dienst, Leser, Debug-Befehl und Rechte-Wächter #15",
            mitHintergrund.filterNot { p -> (HINTERGRUND_ERLAUBT + FREMDE_RECHTE).any { p.endsWith(it) } },
        )
        assertTrue(mitHintergrund.any { it.endsWith(WLAN_SEITE) }) { "WLAN-Seite fragt „Immer zulassen“ nicht" }
        assertTrue(mitHintergrund.any { it.endsWith(LESER) }) { "Leser prüft das Hintergrund-Recht nicht" }
        erwarteLeer(
            "Hintergrund-Standort neben Selbstgewährung oder Rechte-Richtlinie",
            quellen().filter { d -> HINTERGRUND_NAME in nurCode(d.text) && GEWAEHREN.containsMatchIn(nurCode(d.text)) }
                .map { it.path },
        )
        erwarteLeer(
            "Rechte-Richtlinie „automatisch erteilen“ im Code",
            quellen().filter { "PERMISSION_POLICY_AUTO_GRANT" in nurCode(it.text) }.map { it.path },
        )
        val selbst = produktion().single { it.path.endsWith(SELBSTGEWAEHRUNG) }
        assertFalse("LOCATION" in nurCode(selbst.text)) { "Selbstgewährung nennt ein Standortrecht" }
        val seite = nurCode(produktion().single { it.path.endsWith(WLAN_SEITE) }.text)
        assertFalse(ZUSAMMEN.containsMatchIn(seite)) { "„Immer zulassen“ zusammen mit anderen Rechten angefragt" }
        assertTrue(ZUSAMMEN.containsMatchIn("arrayOf(GENAU, HINTERGRUND)"))
        assertFalse(ZUSAMMEN.containsMatchIn("arrayOf(GENAU, Manifest.permission.ACCESS_COARSE_LOCATION)"))
        assertTrue(GEWAEHREN.containsMatchIn("dpm.setPermissionGrantState(a, p, r, s)"))
    }

    /** E-114: kein Vordergrunddienst vom Typ Standort – Vigil braucht keinen (die Rückrufe kommen ohne ihn). */
    @Test
    fun `kein Vordergrunddienst vom Typ Standort`() {
        val manifeste = projektwurzel().walkTopDown()
            .filter { it.name == "AndroidManifest.xml" && "/src/" in it.path && "/build/" !in it.path }
            .filter { m -> AUSSERHALB.none { "/$it/" in m.path.replace(projektwurzel().path, "") } }
            .toList()
        erwarteLeer(
            "foregroundServiceType mit location im Manifest",
            manifeste.filter { DIENSTTYP.containsMatchIn(it.readText()) }.map { it.path },
        )
        erwarteLeer(
            "FOREGROUND_SERVICE_TYPE_LOCATION im Code",
            quellen().filter { "FOREGROUND_SERVICE_TYPE_LOCATION" in nurCode(it.text) }.map { it.path },
        )
        assertTrue(DIENSTTYP.containsMatchIn("android:foregroundServiceType=\"dataSync|location\""))
        assertFalse(DIENSTTYP.containsMatchIn("android:foregroundServiceType=\"dataSync\""))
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
        const val SELBSTGEWAEHRUNG = "/geraet/src/main/kotlin/de/ble1st/vigil/geraet/Selbstgewaehrung.kt"

        /** E-114: das Hintergrund-Recht (Name im Code, voller Name im Manifest). */
        const val HINTERGRUND_NAME = "ACCESS_BACKGROUND_LOCATION"
        const val HINTERGRUND = "android.permission.$HINTERGRUND_NAME"

        /** E-114: die einzigen Stellen mit dem Hintergrund-Recht im Code. */
        val HINTERGRUND_ERLAUBT = listOf(
            WLAN_SEITE, LESER, "/app/src/main/java/de/ble1st/vigil/Wlanortdienst.kt",
            "/app/src/debug/java/de/ble1st/vigil/debug/WlanDebugBefehle.kt",
        )

        /**
         * #15 Berechtigungs-Wächter: Namen und Texte der Rechte **anderer** Apps (entziehen bzw. zurückgeben, nie
         * erteilen – `ArchitekturTest` „Sensorrechte nie GRANTED“); dort steht das Hintergrund-Recht nur als Name.
         */
        val FREMDE_RECHTE = listOf(
            "/geraet/src/main/kotlin/de/ble1st/vigil/geraet/Pakete.kt",
            "/kern/src/main/kotlin/de/ble1st/vigil/kern/waechter/Appregister.kt",
            "/kern/src/main/kotlin/de/ble1st/vigil/kern/waechter/Rechtenamen.kt",
            "/ui/src/main/kotlin/de/ble1st/vigil/ui/gemeinsam/Rechtetexte.kt",
        )
        val GEWAEHREN = Regex("""\bsetPermissionGrantState\(|PERMISSION_GRANT_STATE_GRANTED|\bsetPermissionPolicy\(""")

        /** E-114: eine Anfrage mit „Immer zulassen“ und einem anderen Recht zugleich (Android lehnt dann alle ab). */
        val ZUSAMMEN = Regex("""arrayOf\([^)]*(?:HINTERGRUND|BACKGROUND_LOCATION)""")
        val DIENSTTYP = Regex("""foregroundServiceType="[^"]*\blocation\b""")

        val RECHT = Regex("""<uses-permission[^>]*android:name="([^"]+)"""")

        /** Sensorrechte wie `ArchitekturTest.SENSORRECHTE`, dazu Aktivität und Medien-Standort. */
        val SENSORRECHTE = setOf(
            "CAMERA", "RECORD_AUDIO", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION",
            "BODY_SENSORS", "BODY_SENSORS_BACKGROUND", "ACTIVITY_RECOGNITION", "ACCESS_MEDIA_LOCATION",
        )

        val VERBOTEN = setOf(
            "android.permission.NEARBY_WIFI_DEVICES",
            "android.permission.FOREGROUND_SERVICE_LOCATION",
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
