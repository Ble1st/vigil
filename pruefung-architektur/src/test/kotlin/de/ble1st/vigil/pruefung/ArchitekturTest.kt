package de.ble1st.vigil.pruefung

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Konsist-Grundregeln (Plan §6.4, M0 „leer grün“): Importgrenzen der Module als zweite Schranke neben
 * `pruefeModulgraph`, dazu die Regeln, die schon heute ohne Fachcode gelten. Weitere Regeln aus §6.4
 * kommen mit dem Code, den sie betreffen (M1–M7).
 *
 * Konsist wirft bei Prüfungen auf leeren Listen; leere Module (M0) gelten deshalb ausdrücklich als grün.
 */
class ArchitekturTest {
    private val projekt: KoScope = Konsist.scopeFromProject()

    /** Alle Kotlin-Dateien eines Moduls (ohne dieses Prüfmodul). */
    private fun modul(name: String): List<KoFileDeclaration> = projekt.files.filter { it.moduleName == name }

    private fun produktion(): List<KoFileDeclaration> =
        projekt.files.filter { it.moduleName != PRUEFMODUL && it.path.contains("/src/main/") }

    private fun alleOhnePruefmodul(): List<KoFileDeclaration> =
        projekt.files.filter { it.moduleName != PRUEFMODUL && !it.path.contains("/build-logic/") }

    private fun verletzt(dateien: List<KoFileDeclaration>, verboten: (String) -> Boolean): List<String> =
        dateien.flatMap { d -> d.imports.filter { verboten(it.name) }.map { "${d.path}: import ${it.name}" } }

    private fun erwarteLeer(regel: String, verstoesse: List<String>) =
        assertTrue(verstoesse.isEmpty()) { "$regel:\n" + verstoesse.joinToString("\n") }

    @Test
    fun `projekt wird gefunden`() {
        // Schutz gegen „grün, weil nichts gelesen“: :design/:ui M0, :kern/:testing M1, :daten/:geraet M2, :waechter M4.
        listOf("design", "ui", "kern", "testing", "daten", "geraet", "waechter").forEach { m ->
            assertTrue(modul(m).isNotEmpty()) { "Konsist findet :$m nicht" }
        }
    }

    @Test
    fun `kern importiert nichts Android-haftes und keine Coroutines`() = erwarteLeer(
        ":kern ohne android/androidx/coroutines (Plan §2.1)",
        verletzt(modul("kern")) { n -> listOf("android.", "androidx.", "kotlinx.coroutines").any { n.startsWith(it) } },
    )

    @Test
    fun `kern-Produktionscode importiert nur Stdlib, kotlinx-serialization und sich selbst`() = erwarteLeer(
        ":kern/src/main nur kotlin.*, kotlinx.serialization.*, de.ble1st.vigil.kern.* und JDK-PBKDF2 (Plan §2.1)",
        verletzt(modul("kern").filter { it.path.contains("/src/main/") }) { n ->
            KERN_ERLAUBT.none { n.startsWith(it) }
        },
    )

    @Test
    fun `Klassen mit Geheimnissen ueberschreiben toString`() = erwarteLeer(
        "PinNachweis, Code, PinHash: toString ohne Inhalt (Plan §6.4 Regel 10)",
        produktion().flatMap { d -> d.classes().filter { it.name in GEHEIMNISTRAEGER } }
            .filter { k -> k.functions().none { it.name == "toString" && it.hasOverrideModifier } }
            .map { "${it.path}: ${it.name}" },
    )

    @Test
    fun `testing importiert nichts Android-haftes`() = erwarteLeer(
        ":testing ohne Android (Plan §2.1)",
        verletzt(modul("testing")) { it.startsWith("android.") || it.startsWith("androidx.") },
    )

    @Test
    fun `waechter importiert nichts aus geraet`() = erwarteLeer(
        ":waechter darf nie :geraet kennen – Wächter schreiben nie (Plan §2.1)",
        verletzt(modul("waechter")) { it.startsWith("de.ble1st.vigil.geraet") },
    )

    @Test
    fun `daten kennt weder Geraet noch Waechter noch Laufzeit noch Oberflaeche`() = erwarteLeer(
        ":daten ohne :geraet/:waechter/:laufzeit/:ui (Plan §2.1)",
        verletzt(modul("daten")) { n ->
            listOf("geraet", "waechter", "laufzeit", "ui", "design").any { n.startsWith("de.ble1st.vigil.$it.") }
        },
    )

    @Test
    fun `ui kennt weder Speicher noch Geraet noch Laufzeit`() = erwarteLeer(
        ":ui ohne :daten/:geraet/:waechter/:laufzeit (Plan §6.4 Regel 6)",
        verletzt(modul("ui")) { n -> VERBOTEN_FUER_UI.any { n.startsWith(it) } },
    )

    @Test
    fun `design bleibt domaenenfrei`() = erwarteLeer(
        ":design ohne Fachmodule (Plan §2.1)",
        verletzt(modul("design")) { n -> n.startsWith("de.ble1st.vigil.") && !n.startsWith("de.ble1st.vigil.design") },
    )

    @Test
    fun `kein Loeschcode im ganzen Code`() = erwarteLeer(
        "kein wipeData/wipeDevice/Nutzer entfernen (E-8: kein eigener Löschcode)",
        alleOhnePruefmodul().filter { d -> LOESCHAUFRUFE.any { d.text.contains(it) } }.map { it.path },
    )

    /**
     * S-08: Vigil baut **nie** selbst eine Netzverbindung auf (Datenschutz, `PRIVACY.md`: kein Netzcode). Das Recht
     * `INTERNET` steht allein im Manifest von `:geraet`, weil die DPM-Prüfung des strengen Private DNS in diesem
     * Prozess einen TLS-Handshake macht – das ist Systemcode, kein Vigil-Code. Geprüft wird der Quelltext ohne
     * Kommentare und Zeichenketten in `src/main` aller Module; `android.net.*` (`ConnectivityManager`,
     * `NetworkCapabilities`, `Uri`) ist erlaubt, `java.net`, `HttpURLConnection`, OkHttp, Ktor und `android.net.http`
     * nicht. Es gibt bewusst keine Ausnahmeliste: der Code erfüllt die Regel ohne Ausnahmen.
     */
    @Test
    fun `kein Netzcode in der Produktion`() = erwarteLeer(
        "kein java.net/HttpURLConnection/OkHttp/Ktor in src/main (S-08)",
        produktion().filter { d -> NETZCODE.containsMatchIn(nurCode(d.text)) }.map { it.path },
    )

    @Test
    fun `Netzcode-Regel erkennt Importe und Verbindungsklassen, aber keine Kommentare, Texte oder android-net`() {
        assertTrue(NETZCODE.containsMatchIn(nurCode("import java.net.URL")))
        assertTrue(NETZCODE.containsMatchIn(nurCode("val c = URL(u).openConnection() as HttpsURLConnection")))
        assertTrue(NETZCODE.containsMatchIn(nurCode("import javax.net.ssl.SSLSocket")))
        assertTrue(NETZCODE.containsMatchIn(nurCode("import okhttp3.OkHttpClient")))
        assertTrue(NETZCODE.containsMatchIn(nurCode("import android.net.http.HttpEngine")))
        val harmlos = "// java.net.URL\n/* HttpURLConnection */ val t = \"java.net\"\n" +
            "import android.net.ConnectivityManager\nimport android.net.Uri\nimport android.net.NetworkCapabilities"
        assertFalse(NETZCODE.containsMatchIn(nurCode(harmlos)))
    }

    /**
     * Plan §6.4 Regel 2 (Vorbereitung des Warden-`AenderungsWegeTest`): Setz-Aufrufe auf den Ports `Geraet` und
     * `Massnahme` (`.setzen(`) nur im einen Änderungspfad und in den namentlich erlaubten Stellen. Geprüft wird
     * der Quelltext ohne Kommentare und Zeichenketten in `src/main` **aller** Module (ohne `:testing`, dessen
     * Fakes die Ports implementieren) – neue Module (`:geraet`, `:laufzeit`, `:ui`) sind damit automatisch erfasst.
     */
    @Test
    fun `setzen nur im Aenderungspfad`() = erwarteLeer(
        "Geraet/Massnahme.setzen( nur in kern/aenderung (+ erlaubte Stellen, Plan §6.4 Regel 2)",
        produktion().filter { it.moduleName != "testing" }.filter { d ->
            SETZEN.containsMatchIn(nurCode(d.text)) && SETZEN_ERLAUBT.keys.none { d.path.contains(it) }
        }.map { it.path },
    )

    @Test
    fun `setzen-Regel erkennt Aufrufe, aber keine Kommentare, Texte oder Deklarationen`() {
        assertTrue(SETZEN.containsMatchIn(nurCode("val r = geraet.setzen(id, true)")))
        assertTrue(SETZEN.containsMatchIn(nurCode("m\n    .setzen(an)")))
        val harmlos = "// geraet.setzen(id)\n/* x.setzen( */ val t = \"a.setzen(\"\noverride fun setzen(an: Boolean)"
        assertFalse(SETZEN.containsMatchIn(nurCode(harmlos)))
    }

    @Test
    fun `Positivliste fuer setzen ohne Leichen und mit Begruendung`() {
        val treffer = produktion().filter { SETZEN.containsMatchIn(nurCode(it.text)) }.map { it.path }
        SETZEN_ERLAUBT.forEach { (stelle, grund) ->
            assertTrue(treffer.any { it.contains(stelle) }) { "Erlaubte Stelle ohne setzen (streichen): $stelle" }
            assertTrue(grund.length >= MIN_BEGRUENDUNG) { "Begründung fehlt für $stelle" }
        }
    }

    /**
     * Plan §6.4 Regel 1: DPM-, UserManager- und WifiManager-**Setter** nur in `:geraet`. Geprüft: Produktionsdateien
     * außerhalb von `:geraet`, die einen dieser Dienste importieren, rufen keinen Setter (`.set…(`, `.add…(`,
     * `.clear…(`, `lockNow`, `reboot`) auf – Lesen bleibt erlaubt (Wächter in `:waechter`, ab M4).
     */
    @Test
    fun `Systemsetter nur in geraet`() = erwarteLeer(
        "DPM-/UserManager-/WifiManager-Setter nur in :geraet (Plan §6.4 Regel 1)",
        produktion().filter { it.moduleName != "geraet" }
            .filter { d -> d.imports.any { it.name in SYSTEMDIENSTE } && SYSTEMSETTER.containsMatchIn(nurCode(d.text)) }
            .map { it.path },
    )

    /**
     * Plan §6.4 Regel 7 (Konzept §5a): `Build.VERSION.SDK_INT` nur in `:geraet` und nur als Vergleich `>= 36`
     * (`BAKLAVA`) – genau **eine** Weiche (automatische Zeit); minSdk 35 macht alle älteren überflüssig.
     */
    @Test
    fun `genau eine SDK-Weiche, nur in geraet, nur ab 36`() {
        val stellen = alleOhnePruefmodul().filter { it.path.contains("/src/") }.flatMap { d ->
            SDK_INT.findAll(nurCode(d.text)).map { d to it.value }.toList()
        }
        erwarteLeer(
            "SDK_INT nur in :geraet/src/main und nur >= BAKLAVA/36",
            stellen.filter { (d, v) -> !d.path.contains("/geraet/src/main/") || !SDK_AB_36.matches(v) }
                .map { (d, v) -> "${d.path}: $v" },
        )
        assertTrue(stellen.size == 1) { "genau eine SDK-Weiche erwartet, gefunden: ${stellen.map { it.first.path }}" }
    }

    /**
     * `FrischePin.bestaetigt()` – „die PIN-Abfrage wurde gerade bestanden“ – ruft in `src/main` genau **eine** Stelle
     * auf: `kern/sicherheit/Nachweisstelle.kt` (M3), und zwar erst nach geprüfter PIN, geprüftem Code oder
     * gerechneter Biometrie-Krypto. `ui/nachweis` erreicht sie über sein Abhängigkeits-Interface (die Oberfläche
     * kennt weder PIN-Speicher noch Pfeffer). Sonst nur der Debug-Knopf (`app/src/debug`).
     */
    @Test
    fun `PIN-Bestaetigung nur in der Nachweisstelle und in src-debug`() {
        val treffer = produktion().filter { it.moduleName != "testing" }
            .filter { d -> BESTAETIGT.containsMatchIn(nurCode(d.text)) }.map { it.path }
        erwarteLeer(
            "FrischePin.bestaetigt() in src/main nur in $NACHWEISSTELLE",
            treffer.filterNot { it.endsWith(NACHWEISSTELLE) },
        )
        assertTrue(treffer.any { it.endsWith(NACHWEISSTELLE) }) { "Nachweisstelle ruft bestaetigt() nicht (Leiche?)" }
    }

    @Test
    fun `kein Modell kennt Loeschen`() = erwarteLeer(
        "E-8/E-22: in :kern weder Aktion noch Feld, Typ oder Code für Löschen (ersetzt Eigenschaft P15)",
        modul("kern").filter { it.path.contains("/src/main/") }.flatMap { d ->
            val namen = d.classes().flatMap { k -> k.enumConstants.map { it.name } } +
                d.classesAndInterfacesAndObjects().map { it.name } +
                d.properties(includeNested = true).map { it.name }
            namen.filter { n -> LOESCHNAMEN.any { n.contains(it, ignoreCase = true) } }
                .filterNot { n -> d.path.endsWith(TAG_TABELLE) && n == BEOBACHTETER_TAG }
                .map { "${d.path}: $it" }
        },
    )

    /**
     * Plan §6.4 Regel 2 (zweiter Teil): `neustart(`/`sperrenJetzt(` nur in `kern/reaktion`, `kern/aenderung` und
     * `laufzeit/AutomatikAusfuehrer.kt` (ab M5). Die Fakes in `:testing` implementieren den Port nur.
     */
    @Test
    fun `neustart und sperrenJetzt nur in Reaktion und Aenderungspfad`() = erwarteLeer(
        "neustart(/sperrenJetzt( nur in kern/reaktion, kern/aenderung, laufzeit/AutomatikAusfuehrer.kt",
        produktion().filter { it.moduleName != "testing" }.filter { d ->
            NEUSTART_SPERREN.containsMatchIn(nurCode(d.text)) && NEUSTART_ERLAUBT.none { d.path.contains(it) }
        }.map { it.path },
    )

    /** Die Ereignisarten laut `kern/ereignis/Ereignisart.kt` (Konsist liest die Enum-Konstanten). */
    private fun ereignisarten(): List<String> = modul("kern").filter { it.path.endsWith("/ereignis/Ereignisart.kt") }
        .flatMap { d -> d.classes().filter { it.name == "Ereignisart" } }
        .flatMap { k -> k.enumConstants.map { it.name } }

    /**
     * Plan §6.4 Regel 4, Teil „Tabellenzeile“: Jede Ereignisart steht ausdrücklich in beiden `when`-Zweigen der
     * Reaktionstabelle (erlaubte Menge und Standard) – der Compiler erzwingt die Vollständigkeit, dieser Test,
     * dass niemand sie durch einen `else`-Zweig ersetzt.
     */
    @Test
    fun `jede Ereignisart hat eine Zeile in der Reaktionstabelle`() {
        val arten = ereignisarten()
        assertTrue(arten.size == ANZAHL_EREIGNISARTEN) { "${arten.size} statt $ANZAHL_EREIGNISARTEN Arten (Plan §5.5)" }
        val tabelle = modul("kern").single { it.path.endsWith("/reaktion/Reaktionstabelle.kt") }
        val code = nurCode(tabelle.text).lines().filterNot { it.startsWith("import ") }.joinToString("\n")
        assertFalse(ELSE_ZWEIG.containsMatchIn(code)) { "Reaktionstabelle mit else-Zweig" }
        erwarteLeer(
            "jede Ereignisart in erlaubt() und standard() der Reaktionstabelle (Plan §6.4 Regel 4)",
            arten.filter { a -> Regex("\\b$a\\b").findAll(code).count() < 2 },
        )
    }

    /** Ereignisarten ohne Erzeuger in `src/main` (außerhalb von `kern/ereignis` und `kern/reaktion`). */
    private fun ohneErzeuger(arten: Collection<String>): List<String> {
        val erzeuger = produktion().filter { it.moduleName != "testing" }
            .filterNot { d -> listOf("/kern/ereignis/", "/kern/reaktion/").any { d.path.contains(it) } }
            .map { d -> nurCode(d.text).lines().filterNot { it.trimStart().startsWith("import ") }.joinToString("\n") }
        return arten.filter { a -> erzeuger.none { Regex("\\bEreignisart\\.$a\\b").containsMatchIn(it) } }
    }

    /**
     * Plan §6.4 Regel 4, Teil „Produktionserzeuger“ – **eingeschaltet für die Arten mit Erzeuger seit M4 Dl. 1/2**
     * ([ERZEUGT]): Jede wird außerhalb von `kern/ereignis` und `kern/reaktion` von Produktionscode erzeugt
     * (`Ereignisart.X` im Code, Importzeilen zählen nicht).
     */
    @Test
    fun `Ereignisarten mit Erzeuger seit M4 haben einen Produktionserzeuger`() = erwarteLeer(
        "Ereignisart ohne Produktionserzeuger (Plan §6.4 Regel 4, M4 Dl. 1/2)",
        ohneErzeuger(ERZEUGT),
    )

    /**
     * Plan §2.1/§2.2, Auftrag M4 Dl. 2: **`:waechter` setzt nie** – keine `set…(`-Aufrufe und keine
     * `add…Restriction(`/`clear…Restriction(` in `:waechter/src/main` (zweite Schranke neben der fehlenden
     * Abhängigkeit zu `:geraet`).
     */
    @Test
    fun `waechter setzt nie`() {
        val dateien = modul("waechter").filter { it.path.contains("/src/main/") }
        assertTrue(dateien.isNotEmpty()) { "Konsist findet :waechter/src/main nicht" }
        erwarteLeer(
            ":waechter ruft keine Setter (set…, add…/clear…Restriction, setzen)",
            dateien.filter { d -> WAECHTER_SETZT.containsMatchIn(nurCode(d.text)) }.map { it.path },
        )
    }

    /** Plan §6.4 Regel 4, letzter Teil: jeder Wächter-Leser in `:waechter` ist in `:app/Dienste` verdrahtet. */
    @Test
    fun `jeder Waechter-Leser ist verdrahtet`() {
        val leser = modul("waechter").filter { it.path.contains("/src/main/") }.flatMap { d ->
            d.classes().filter { k -> k.parents().any { it.name.startsWith("WaechterLeser") } }.map { it.name }
        }
        assertTrue(leser.size >= MIN_LESER) { "zu wenige Leser gefunden: $leser" }
        val dienste = modul("app").single { it.path.endsWith("/main/java/de/ble1st/vigil/Dienste.kt") }
        erwarteLeer("Leser ohne Verdrahtung in Dienste.kt", leser.filterNot { nurCode(dienste.text).contains(it) })
    }

    /**
     * Auftrag M4 Dl. 2 (#9): **Tag → Stufe-Tabelle vollständig** – jeder in Warden gelistete Tag
     * (`data/SecurityLogStore.kt` `TAG_NAMES`, Testdaten [WARDEN_TAGS]) hat eine Zeile in
     * `kern/waechter/Sicherheitstag`.
     */
    @Test
    fun `Tag-Stufe-Tabelle hat jeden Warden-Tag`() {
        val zeilen = modul("kern").filter { it.path.endsWith("/waechter/Sicherheitsprotokoll.kt") }
            .flatMap { d -> d.classes().filter { it.name == "Sicherheitstag" } }
            .flatMap { k -> k.enumConstants.map { "TAG_" + it.name } }
        assertTrue(zeilen.size == WARDEN_TAGS.size && zeilen.toSet() == WARDEN_TAGS.toSet()) {
            "fehlt: ${WARDEN_TAGS - zeilen.toSet()}, zu viel: ${zeilen - WARDEN_TAGS.toSet()}"
        }
    }

    /** Die beiden Listen decken genau die 33 Arten ab – keine Art fällt durch. */
    @Test
    fun `Erzeugerlisten decken alle Ereignisarten ab`() {
        val arten = ereignisarten().toSet()
        assertTrue((ERZEUGT + OFFEN).toSet() == arten && (ERZEUGT intersect OFFEN.toSet()).isEmpty()) {
            "ERZEUGT + OFFEN ≠ Ereignisarten: fehlt ${arten - ERZEUGT.toSet() - OFFEN.toSet()}"
        }
    }

    /**
     * Regel 4 „Produktionserzeuger“ **vollständig** (seit M5 Dl. 3): jede der 33 Arten wird von Produktionscode
     * erzeugt; [OFFEN] ist leer (SIM-Notschalter #38 und Offline #39 in `kern/automatik/Netzautomaten`).
     */
    @Test
    fun `jede Ereignisart hat einen Produktionserzeuger`() {
        assertTrue(OFFEN.isEmpty()) { "OFFEN muss leer sein: $OFFEN" }
        assertTrue(ereignisarten().size == ANZAHL_ARTEN) { "46 Ereignisarten erwartet: ${ereignisarten().size}" }
        erwarteLeer("jede Ereignisart mit Produktionserzeuger (Plan §6.4 Regel 4)", ohneErzeuger(ereignisarten()))
    }

    /**
     * M5 Dl. 3 (Plan §6.4 Regel 1): WLAN und Bluetooth **schalten** (`setWifiEnabled`, `BluetoothAdapter.disable`) nur
     * in `:geraet` – die Device-Owner-Ausnahme ist eine Gerätewirkung wie jeder Setter.
     */
    @Test
    fun `WLAN- und Bluetooth-Abschalten nur in geraet`() {
        val treffer = produktion().filter { d -> FUNK_AUS.containsMatchIn(nurCode(d.text)) }.map { it.path }
        erwarteLeer("setWifiEnabled/BluetoothAdapter außerhalb von :geraet", treffer.filterNot { "/geraet/" in it })
        assertTrue(treffer.any { it.endsWith(FUNK_DATEI) }) { "AndroidFunk nicht gefunden (Leiche?)" }
    }

    /**
     * M5-D2-Befund 7 (ANR bei `SECURITY_LOGS_AVAILABLE` unter Last): Der Device-Admin-Empfänger **reiht nur ein** und
     * kehrt sofort zurück – kein Warten auf den Strang, kein `runBlocking`, kein `goAsync`, kein `Thread.sleep`.
     */
    @Test
    fun `Device-Admin-Empfaenger reiht nur ein`() {
        val d = produktion().single { it.path.endsWith(ADMIN_EMPFAENGER) }
        val code = nurCode(d.text)
        erwarteLeer("blockierende Aufrufe im Device-Admin-Empfänger", BLOCKIERT.findAll(code).map { it.value }.toList())
        // Seit M6 Dl. 3 (M5-Gesamttest Befund 2): auf dem Strang einreihen, die Laufzeit entsteht erst dort.
        assertTrue(Regex("""strang\.einreihen\s*\{\s*wirt\.laufzeit\.verteiler\.""").containsMatchIn(code)) {
            "Empfänger reiht nicht über Strang und Verteiler ein"
        }
    }

    /**
     * M5 Dl. 3, Positivliste der Laufzeitwirkung um den **Netzweg** erweitert: Aufträge mit dem Besitzer `NETZWEG`
     * (Soll-IDs aussetzen, Plan §2.6) erteilt nur `kern/automatik/Netzautomaten.kt`.
     */
    @Test
    fun `Netzweg-Aussetzen nur aus dem Netzweg-Automaten`() {
        val treffer = produktion().filter { d -> NETZWEG_AUFTRAG.containsMatchIn(nurCode(d.text)) }.map { it.path }
        erwarteLeer(
            "Auftrag.Laufzeit(Besitzer.NETZWEG …) außerhalb des Netzweg-Automaten",
            treffer.filterNot { it.endsWith(NETZ_AUTOMATEN) },
        )
        assertTrue(treffer.isNotEmpty()) { "Netzweg-Automat erteilt keinen Auftrag (Leiche?)" }
    }

    /**
     * Plan §4.1, Auftrag M4 Dl. 3: **Sensorrechte nie erteilen** – `PERMISSION_GRANT_STATE_GRANTED` steht in
     * `src/main` nur in der Selbstgewährung von `POST_NOTIFICATIONS`/`BLUETOOTH_CONNECT` (E-67)/`READ_PHONE_STATE`
     * (F-Rufumleitung, 1.1.0), und dort steht kein
     * Sensorrecht, auch kein `BLUETOOTH_SCAN`. (Der Port
     * `Paketgeraet` kennt nur DENIED/DEFAULT; Unit-Test `GeraetTest` „Sensorrechte nie erteilt“, Eigenschaft PP1.)
     */
    @Test
    fun `Sensorrechte nie GRANTED`() {
        val granted = produktion().filter { d -> nurCode(d.text).contains("PERMISSION_GRANT_STATE_GRANTED") }
        erwarteLeer(
            "PERMISSION_GRANT_STATE_GRANTED außerhalb der Selbstgewährung",
            granted.map { it.path }.filterNot { it.endsWith(SELBSTGEWAEHRUNG) },
        )
        erwarteLeer(
            "Sensorrecht in einer Datei mit PERMISSION_GRANT_STATE_GRANTED",
            granted.flatMap { d ->
                (SENSORRECHTE + "BLUETOOTH_SCAN").filter { r -> Regex("\\b$r\\b").containsMatchIn(d.text) }
            },
        )
        assertTrue(granted.any { it.path.endsWith(SELBSTGEWAEHRUNG) }) { "Selbstgewährung nicht gefunden" }
    }

    /**
     * Auftrag M4 Dl. 3: **`setPackagesSuspended` nur in `:geraet` und nur über den Änderungspfad** – der Systemaufruf
     * (und `setPermissionGrantState` an fremden Apps) steht nur in der DPM-Hülle bzw. der Selbstgewährung; die Wirkung
     * am Port (`.pausieren(`, `.rechte(`, `.rechtSetzen(`) rufen nur `kern/aenderung/Paketpfad` und `geraet/Pakete`.
     */
    @Test
    fun `Pakete nur ueber den Aenderungspfad`() {
        erwarteLeer(
            "setPackagesSuspended/setPermissionGrantState außerhalb der DPM-Hülle",
            produktion().filter { d -> SYSTEMAUFRUF_PAKETE.containsMatchIn(nurCode(d.text)) }
                .map { it.path }.filterNot { it.endsWith(DPM_HUELLE) || it.endsWith(SELBSTGEWAEHRUNG) },
        )
        erwarteLeer(
            "Paketwirkung außerhalb von Paketpfad/Pakete",
            produktion().filter { it.moduleName != "testing" }
                .filter { d -> PAKETWIRKUNG.containsMatchIn(nurCode(d.text)) }
                .map { it.path }.filterNot { p -> PAKETWIRKUNG_ERLAUBT.any { p.endsWith(it) } },
        )
        assertTrue(PAKETWIRKUNG.containsMatchIn(nurCode("u.geraet.pausieren(pakete, true)")))
        assertFalse(PAKETWIRKUNG.containsMatchIn(nurCode("// geraet.pausieren(x)\noverride fun pausieren(a: Int)")))
        assertTrue(PAKETWIRKUNG.containsMatchIn(nurCode("u.geraet.mobildatenSchreiben(neu)")))
        assertTrue(PAKETWIRKUNG.containsMatchIn(nurCode("z.appRestriktionenSetzen(paket, werte)")))
        assertTrue(SYSTEMAUFRUF_PAKETE.containsMatchIn(nurCode("dpm.setApplicationRestrictions(admin, p, b)")))
    }

    /**
     * Auftrag M5 Dl. 2 (#43): **Melder stumm für `NOTFALL_PIN`** – der Melder wählt den Kanal je Ereignis über
     * `Meldekanal.fuerEreignis` (stumme Arten ⇒ kein Kanal, kein Posting), `Meldekanal.STUMM` enthält `NOTFALL_PIN`,
     * und die Reaktionsplanung überspringt `MELDEN` für stumme Arten.
     */
    @Test
    fun `Melder stumm fuer NOTFALL_PIN`() {
        val melder = produktion().single { it.path.endsWith("/laufzeit/melder/Melder.kt") }
        val kanal = produktion().single { it.path.endsWith("/kern/ereignis/Meldekanal.kt") }
        val planung = produktion().single { it.path.endsWith("/kern/reaktion/Reaktionsplanung.kt") }
        val stumm = Regex("STUMM[^=]*=\\s*setOf\\([^)]*NOTFALL_PIN")
        val fehler = listOfNotNull(
            "Melder.kt ruft nicht Meldekanal.fuerEreignis(ereignis.art, …)"
                .takeUnless { nurCode(melder.text).contains("Meldekanal.fuerEreignis(ereignis.art") },
            "Meldekanal.STUMM ohne NOTFALL_PIN".takeUnless { stumm.containsMatchIn(nurCode(kanal.text)) },
            "Reaktionsplanung überspringt MELDEN für STUMM nicht"
                .takeUnless { nurCode(planung.text).contains("in Meldekanal.STUMM") },
        )
        erwarteLeer("Notfall-PIN darf nie eine Benachrichtigung erzeugen (#43)", fehler)
    }

    /** Plan §6.4 Regel 3, E-59: `NotificationChannel(` nur in `laufzeit/melder/Kanaele.kt` (drei Kanäle, `:kern`). */
    @Test
    fun `NotificationChannel nur in Kanaele`() = erwarteLeer(
        "NotificationChannel( außerhalb von laufzeit/melder/Kanaele.kt (E-59)",
        produktion().filter { d -> Regex("""\bNotificationChannel\s*\(""").containsMatchIn(nurCode(d.text)) }
            .filterNot { it.path.endsWith("/laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/melder/Kanaele.kt") }
            .map { it.path },
    )

    /** E-4: kein Vordergrunddienst in `src/main` (nur `DeviceAdminService` als Prozessanker). */
    @Test
    fun `kein Vordergrunddienst in main`() = erwarteLeer(
        "startForegroundService/startForeground/foregroundServiceType in src/main (E-4: nur DeviceAdminService)",
        produktion().filter { d -> VORDERGRUND.containsMatchIn(nurCode(d.text)) }.map { it.path },
    )

    @Test
    fun `keine Simulatoren in main`() = erwarteLeer(
        "src/main ohne Simulator/Simulation, Debug-Hilfen nur in src/debug (Plan §6.4 Regel 8)",
        produktion().filter { d ->
            d.name.contains("Simulat") || d.classesAndInterfacesAndObjects().any { it.name.contains("Simulat") }
        }.map { it.path },
    )

    /**
     * M4 Dl. 4: der Wächter-Simulator lebt **nur** in `src/debug` – kein `src/main`- und kein `src/release`-Code nennt
     * ihn (auch nicht als Referenz); `src/main` kennt nur die neutrale Zusatzseiten-Liste (`Debugseiten`).
     */
    @Test
    fun `Simulator nur im Debug-Build`() {
        val nennen = projekt.files.filter { d -> SIMULATOR.containsMatchIn(nurCode(d.text)) }
        assertTrue(nennen.any { it.path.contains("/app/src/debug/") }) { "Simulator in src/debug nicht gefunden" }
        erwarteLeer(
            "Simulator-Referenz außerhalb von app/src/debug",
            nennen.map { it.path }.filterNot { it.contains("/app/src/debug/") || it.contains("/src/test/") },
        )
    }

    /**
     * Erzeuger-Regel vollständig (M4-DoD, M5): jede Art hat einen Produktionserzeuger ([ERZEUGT]), keine steht mehr in
     * [OFFEN], und der Debug-Simulator (`Simulator.kt` + `SimulatorFremdhand.kt`) deckt **alle 46 Arten** ab (K-B,
     * K-C und die nur gezählten Zustandswechsel, M5 Dl. 4) – jede Art mit eigenem Fall `Ereignisart.X`.
     */
    @Test
    fun `Erzeuger-Regel vollstaendig und Simulator deckt alle Arten ab`() {
        assertTrue(ERZEUGT.containsAll(KB) && KB.none { it in OFFEN }) { "K-B ohne Erzeuger: ${KB - ERZEUGT.toSet()}" }
        erwarteLeer("K-B ohne Erzeuger in src/main", ohneErzeuger(KB))
        val sim = projekt.files.filter { d -> SIMULATOR_DATEIEN.any { d.path.endsWith(it) } }
        assertTrue(sim.size == SIMULATOR_DATEIEN.size) { "Simulator-Dateien nicht gefunden: ${sim.map { it.path }}" }
        val text = sim.joinToString("\n") { nurCode(it.text) }
        val alle = ERZEUGT.toSet()
        assertTrue(alle.size == ANZAHL_ARTEN) { "Arten: ${alle.size}" }
        erwarteLeer(
            "Art ohne Simulator-Fall",
            alle.filterNot { Regex("Ereignisart\\.$it\\b").containsMatchIn(text) },
        )
    }

    @Test
    fun `hoechstens drei Activities und nur in app`() {
        val activities = produktion().flatMap { d ->
            d.classes().filter { k -> k.parents().any { it.name.endsWith("Activity") } }.map { d.moduleName to it.name }
        }
        assertTrue(activities.all { it.first == "app" }) { "Activity außerhalb von :app: $activities" }
        assertTrue(activities.size <= MAX_ACTIVITIES) { "mehr als $MAX_ACTIVITIES Activities (Plan §3.3): $activities" }
    }

    /**
     * Plan §6.4 Regel 9 / E-50: **jede** Activity in `src/main` setzt die sicheren Fenster über
     * `Fensterregeln.anwenden` (Release: FLAG_SECURE immer; Debug: Schalter) – in `onCreate` und in `onResume`.
     */
    @Test
    fun `jede Activity nutzt Fensterregeln in onCreate und onResume`() {
        val activities = produktion().flatMap { d ->
            d.classes().filter { k -> k.parents().any { it.name.endsWith("Activity") } }
        }
        assertTrue(activities.isNotEmpty()) { "keine Activity gefunden" }
        erwarteLeer(
            "Activity ohne Fensterregeln.anwenden( in onCreate/onResume (E-50, Plan §6.4 Regel 9)",
            activities.flatMap { k ->
                listOf("onCreate", "onResume").filter { f ->
                    k.functions().none { it.name == f && nurCode(it.text).contains(FENSTERREGELN) }
                }.map { "${k.path}: ${k.name}.$it" }
            },
        )
    }

    /**
     * E-50: Jeder Compose-Dialog (`Dialog`, `AlertDialog`, `BasicAlertDialog`, `ModalBottomSheet`) in `:ui` und
     * `:design` bekommt ein sicheres Fenster: `properties = sichereDialogEigenschaften(…)` (`SecureOn`, Debug-Schalter)
     * bzw. in `:design` ausdrücklich `SecureFlagPolicy.SecureOn` als Vorgabe.
     */
    @Test
    fun `jeder Dialog in ui und design setzt SecureOn`() {
        val dateien = (modul("ui") + modul("design")).filter { it.path.contains("/src/main/") }
        val aufrufe = dateien.flatMap { d -> DIALOG.findAll(nurCode(d.text)).map { d to it }.toList() }
        assertTrue(aufrufe.isNotEmpty()) { "keine Dialoge gefunden (Muster veraltet?)" }
        erwarteLeer(
            "Dialog ohne sicheres Fenster (properties = sichereDialogEigenschaften() bzw. SecureOn, E-50)",
            aufrufe.filter { (d, m) ->
                val argumente = klammerInhalt(nurCode(d.text), m.range.last)
                SICHERER_DIALOG.none { argumente.contains(it) }
            }.map { (d, m) -> "${d.path}: ${m.value}" },
        )
    }

    @Test
    fun `Dialog-Regel erkennt Aufrufe, aber keine eigenen Dialog-Funktionen`() {
        val code = "fun PinDialog(x: Int) {}\n" +
            "AlertDialog(onDismissRequest = {}, properties = sichereDialogEigenschaften())"
        val m = DIALOG.findAll(code).toList()
        assertTrue(m.size == 1 && m.single().value.startsWith("AlertDialog"))
        assertTrue(klammerInhalt(code, m.single().range.last).contains("sichereDialogEigenschaften("))
    }

    /**
     * E-23 / Karte V-M3-05: `Herkunft.KACHEL` erteilt in `src/main` nur `kern/aenderung/Kachelschalter.kt` (nur
     * einschalten); die Entschärfen-Activity lockert als OBERFLAECHE. Modell und Pfad nennen die Herkunft nur.
     */
    @Test
    fun `Herkunft KACHEL nur im Kachelschalter und im Pfad`() = erwarteLeer(
        "Herkunft.KACHEL in src/main nur in kern/aenderung/Kachelschalter.kt und kern/aenderung/Aenderungen.kt",
        produktion().filter { it.moduleName != "testing" }
            .filter { d -> nurCode(d.text).contains("Herkunft.KACHEL") }
            .filterNot { d -> KACHEL_ERLAUBT.any { d.path.endsWith(it) } }
            .map { it.path },
    )

    /** M6 Dl. 1: `startLockTask`/`stopLockTask` nur in der `KioskActivity` (Plan §3.3). */
    @Test
    fun `Lock Task anheften und loesen nur in der KioskActivity`() {
        val treffer = produktion().filter { d -> LOCK_TASK_AUFRUF.containsMatchIn(nurCode(d.text)) }.map { it.path }
        val fremd = treffer.filterNot { it.endsWith(KIOSK_ACTIVITY) }
        erwarteLeer("startLockTask/stopLockTask nur in $KIOSK_ACTIVITY", fremd)
        assertTrue(treffer.any { it.endsWith(KIOSK_ACTIVITY) }) { "KioskActivity ruft startLockTask nicht (Leiche?)" }
    }

    /** M6 Dl. 1: Lock-Task-Freigabe, -Merkmale und Startbildschirm-Alias nur in `:geraet/LockTask`. */
    @Test
    fun `setLockTaskPackages und Startbildschirm-Alias nur in geraet-LockTask`() {
        val treffer = produktion().filter { d -> LOCK_TASK_SETZER.containsMatchIn(nurCode(d.text)) }.map { it.path }
        val fremd = treffer.filterNot { it.endsWith(LOCK_TASK_DATEI) }
        erwarteLeer("Lock-Task-Setzer/Alias nur in $LOCK_TASK_DATEI", fremd)
        assertTrue(treffer.any { it.endsWith(LOCK_TASK_DATEI) }) { "LockTask ohne Setzer (Leiche?)" }
    }

    /** M6 Dl. 1: den Startbildschirm-Alias schaltet nur der Kiosk-Automat im Pfad (`Kioskpfad`). */
    @Test
    fun `Home-Alias nur ueber den Kiosk-Automaten geschaltet`() {
        val treffer = produktion().filter { it.moduleName != "testing" }
            .filter { d -> ALIAS_SCHALTEN.containsMatchIn(nurCode(d.text)) }.map { it.path }
        erwarteLeer("Kioskgeraet.startbildschirm( nur in $KIOSKPFAD", treffer.filterNot { it.endsWith(KIOSKPFAD) })
        assertTrue(treffer.any { it.endsWith(KIOSKPFAD) }) { "Kioskpfad schaltet den Alias nicht (Leiche?)" }
    }

    /**
     * M5 Dl. 1 (Plan §2.8, §6.4 Regel 5 verschärft): `AlarmManager` nur in `laufzeit/alarm` – genau fünf Alarme
     * (E-85) an einer Stelle (Warden hatte sieben Alarmketten verteilt).
     */
    @Test
    fun `AlarmManager nur in laufzeit-alarm`() {
        val treffer = produktion().filter { d -> d.imports.any { it.name == "android.app.AlarmManager" } }
            .map { it.path }
        erwarteLeer("AlarmManager nur in $ALARM_PAKET", treffer.filterNot { it.contains(ALARM_PAKET) })
        assertTrue(treffer.isNotEmpty()) { "keine Alarm-Hülle gefunden (Leiche?)" }
    }

    /**
     * E-85 (Plan §2.8): **genau fünf Alarme** – `enum class Alarmart` hat fünf Einträge mit eindeutigen `requestCode`s
     * 4201…4207; ein sechster braucht eine Nutzerentscheidung.
     */
    @Test
    fun `genau fuenf Alarme`() {
        val text = nurCode(projekt.files.single { it.path.endsWith(ALARM_DATEI) }.text)
        val block = text.substringAfter("enum class Alarmart").substringBefore(";\n")
        val codes = Regex("""^\s{4}([A-Z_]+)\(wanduhr = \w+, code = (\d+)""", RegexOption.MULTILINE).findAll(block)
            .map { it.groupValues[1] to it.groupValues[2].toInt() }.toList()
        assertTrue(codes.size == ANZAHL_ALARME) { "Alarme: $codes (E-85: genau $ANZAHL_ALARME)" }
        assertTrue(codes.map { it.second }.toSet().size == codes.size) { "requestCode doppelt: $codes" }
        assertTrue(codes.any { it.first == "OFFLINE_PRUEFUNG" && it.second == OFFLINE_CODE }) { "E-85 fehlt: $codes" }
    }

    /**
     * M5 Dl. 1: Laufzeitwirkungen (`Auftrag.Laufzeit`) erzeugen in `src/main` nur die Automaten (`kern/automatik`) –
     * Herkunft REAKTION mit Besitzliste ist kein allgemeiner Lockerungsweg.
     */
    @Test
    fun `Laufzeitwirkung nur aus den Automaten`() = erwarteLeer(
        "Auftrag.Laufzeit( in src/main nur in kern/automatik",
        produktion().filter { it.moduleName != "testing" }
            .filter { d -> nurCode(d.text).contains("Auftrag.Laufzeit(") && !d.path.contains(AUTOMATIK_PAKET) }
            .map { it.path },
    )

    @Test
    fun `Systemplanung und Empfaenger nur in laufzeit`() = erwarteLeer(
        "AlarmManager/WorkManager/JobScheduler/ContentObserver/registerReceiver nur in :laufzeit (Plan §6.4 Regel 5)",
        produktion().filter { it.moduleName != "laufzeit" }.flatMap { d ->
            val importe = d.imports.map { it.name }.filter { n -> NUR_LAUFZEIT_IMPORTE.any { n.startsWith(it) } }
            val aufruf = if (d.text.contains("registerReceiver(")) listOf("registerReceiver(") else emptyList()
            (importe + aufruf).map { "${d.path}: $it" }
        },
    )

    private companion object {
        const val PRUEFMODUL = "pruefung-architektur"
        const val MAX_ACTIVITIES = 3

        // JDK-Kryptografie nur für die PIN-Hash-Logik (sicherheit/PinHash.kt, M1 Dl. 2): PBKDF2, zeitkonstanter
        // Vergleich, Base64 – Teil der JVM, kein Android, keine Fremdbibliothek. Keystore/Zufall bleiben Ports.
        // B-02: HMAC-SHA-256 für die Prüfwerte (waechter/Pruefsalz.kt, Schlüssel kommt als Bytes von außen).
        // B-03/B-04: JDK-Unicode (Normalizer, BreakIterator) für die Anzeigetexte (modell/Anzeigetexte.kt).
        val KERN_ERLAUBT = listOf(
            "kotlin.", "kotlinx.serialization.", "de.ble1st.vigil.kern.",
            "javax.crypto.SecretKeyFactory", "javax.crypto.spec.PBEKeySpec", "java.security.MessageDigest",
            "java.util.Base64", "javax.crypto.Mac", "javax.crypto.spec.SecretKeySpec",
            "java.text.Normalizer", "java.text.BreakIterator",
        )
        val GEHEIMNISTRAEGER = setOf("PinNachweis", "Code", "PinHash")
        val VERBOTEN_FUER_UI = listOf(
            "de.ble1st.vigil.daten", "de.ble1st.vigil.geraet", "de.ble1st.vigil.waechter", "de.ble1st.vigil.laufzeit",
        )

        // Zusammengesetzt, damit dieser Test sich nicht selbst findet.
        // Leihnutzer: auch kein Entfernen von Nutzern – ein ephemerer Leihnutzer verschwindet durch Android selbst.
        val LOESCHAUFRUFE = listOf("wipe" + "Data", "wipe" + "Device", "remove" + "User")
        val LOESCHNAMEN = listOf("loesch", "wipe")

        /**
         * Einzige Ausnahme: der **beobachtete** Android-Tag `TAG_WIPE_FAILURE` in der Tag → Stufe-Tabelle (#9, Warden
         * 1:1) – ein Eintrag des System-Sicherheitsprotokolls, keine Vigil-Aktion und kein Löschmodell.
         */
        const val TAG_TABELLE = "/kern/src/main/kotlin/de/ble1st/vigil/kern/waechter/Sicherheitsprotokoll.kt"
        const val BEOBACHTETER_TAG = "WIPE_FAILURE"
        const val MIN_BEGRUENDUNG = 20
        const val ANZAHL_EREIGNISARTEN = 46

        /**
         * Ereignisarten mit echtem Erzeuger: M4 Dl. 1 (Boot, Prozessanker, Soll-Abgleich, Kettenprüfung), M4 Dl. 2
         * (Wächter K-B #1–#11) und M4 Dl. 3 (#17–#20) – alle 20 K-B-Arten.
         */
        val ERZEUGT = listOf(
            "GESTARTET", "BILDSCHIRM_AUS", "ENTSPERRT", "SOLL_ABWEICHUNG", "PROTOKOLL_BRUCH",
            "BEDIENUNGSHILFE_NEU", "ZUGRIFF_NEU", "GERAETEADMIN_NEU", "AUTOFILL_NEU", "OVERLAY_NEU", "APP_AUFFAELLIG",
            "ADB_AN", "NUTZER_CA_NEU", "SICHERHEITSPROTOKOLL", "STANDARD_APP_GEAENDERT",
            "KENNUNG_GEAENDERT", "KONTO_GEAENDERT", "DATENTRAEGER_EIN", "DATENTRAEGER_AUS", "UHR_VERSTELLT",
            // M5 Dl. 1: USB-Wächter #27 (kern/automatik/UsbForensik)
            "USB_BEI_SPERRE",
            // M5 Dl. 2: #32–#34 (kern/waechter/Fremdhand), #35–#37 (kern/waechter/Bootspur), #43 (Nachweisstelle)
            "FEHLVERSUCH", "FEHLVERSUCHE_SCHWELLE", "DISPLAYSPERRE_SCHWAECHER", "BIOMETRIE_NEU",
            "ABGESICHERTER_START", "UNERWARTETER_NEUSTART", "NOTFALL_PIN",
            // M5 Dl. 3: #38 SIM-Notschalter, #39 Offline (kern/automatik/Netzautomaten)
            "SIM_ENTNOMMEN_GESPERRT", "OFFLINE_SEIT",
            // Leihnutzer (16.10.2026): kern/nutzer/Leihnutzerstart
            "LEIHNUTZER",
            // 16.10.2026: Installer-Herkunft, Bluetooth-Kopplung, Tracker-Scan (kern/waechter)
            "INSTALLER_AUFFAELLIG", "BLUETOOTH_KOPPLUNG", "TRACKER_NEU",
            // F-Rufumleitung (1.1.0): kern/waechter/RufumleitungWaechter
            "RUFUMLEITUNG_AN", "RUFUMLEITUNG_AUS",
            // F-Eingriffswerkzeuge (1.1.0): kern/waechter/EingriffWaechter
            "EINGRIFFSWERKZEUG", "EINGRIFF_INDIZ",
            // F-Kamera/Mikrofon bei Sperre (1.1.0): kern/waechter/SensorWaechter
            "KAMERA_BEI_SPERRE", "MIKROFON_BEI_SPERRE",
            // F-Bildschirmübertragung (1.1.0): kern/waechter/UebertragungWaechter
            "BILDSCHIRM_UEBERTRAGUNG",
            // F-WLAN-Wächter (1.1.0): kern/waechter/WlanWaechter
            "WLAN_UNSICHER", "WLAN_ZWILLING",
            // F-Netzprotokoll-Auswertung (1.1.0): kern/auswertung/Netzauswertung (Netzerkennung.art), Wächter
            "NETZ_NEUE_ZIELE", "NETZ_BEI_SPERRE", "NETZ_DNS_UMGEHUNG",
        )

        /** Die 20 K-B-Arten (Plan §5.1, §5.4) – M4 vollständig. */
        val KB = listOf(
            "BEDIENUNGSHILFE_NEU", "ZUGRIFF_NEU", "GERAETEADMIN_NEU", "AUTOFILL_NEU", "OVERLAY_NEU", "APP_AUFFAELLIG",
            "ADB_AN", "NUTZER_CA_NEU", "SICHERHEITSPROTOKOLL", "STANDARD_APP_GEAENDERT", "KENNUNG_GEAENDERT",
            "KONTO_GEAENDERT", "DATENTRAEGER_EIN", "DATENTRAEGER_AUS", "UHR_VERSTELLT", "SOLL_ABWEICHUNG",
            "PROTOKOLL_BRUCH", "BILDSCHIRM_AUS", "ENTSPERRT", "GESTARTET",
        )

        /** Nur gezählte Zustandswechsel (E-63) – echt auslösbar, kein Simulator-Fall nötig. */
        val ZUSTANDSWECHSEL = listOf("BILDSCHIRM_AUS", "ENTSPERRT", "GESTARTET")

        /** Simulator-Dateien (M5 Dl. 4): K-B in `Simulator.kt`, K-C und Zustandswechsel in `SimulatorFremdhand.kt`. */
        val SIMULATOR_DATEIEN = listOf(
            "/app/src/debug/java/de/ble1st/vigil/debug/Simulator.kt",
            "/app/src/debug/java/de/ble1st/vigil/debug/SimulatorFremdhand.kt",
        )

        /** Bezeichner des Debug-Simulators (Klasse, Seite). */
        val SIMULATOR = Regex("\\bSimulator\\w*\\b")

        /** Seit M5 Dl. 3 leer: alle Arten haben einen Produktionserzeuger (seit 1.1.0: 46). */
        val OFFEN: List<String> = emptyList()
        const val ANZAHL_ARTEN = 46
        const val ANZAHL_ALARME = 5
        const val ALARM_DATEI = "/kern/src/main/kotlin/de/ble1st/vigil/kern/automatik/Automatik.kt"
        const val OFFLINE_CODE = 4207

        /**
         * WLAN/BT schalten (Device-Owner-Ausnahme): `setWifiEnabled(` und `BluetoothAdapter.enable()/disable()` nur
         * in `:geraet/AndroidFunk`. Lesen über `BluetoothAdapter` bleibt erlaubt (Kennungen-Leser #17, E-67).
         */
        val FUNK_AUS = Regex("""\bsetWifiEnabled\s*\(|\.\s*(disable|enable)\s*\(\s*\)""")
        const val FUNK_DATEI = "/geraet/src/main/kotlin/de/ble1st/vigil/geraet/AndroidFunk.kt"

        /** Netzweg-Auftrag (Besitzer `NETZWEG`) – nur der Netzweg-Automat. */
        val NETZWEG_AUFTRAG = Regex("""Auftrag\.Laufzeit\(\s*Besitzer\.NETZWEG""")
        const val ADMIN_EMPFAENGER = "/laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/anker/VigilAdminEmpfaenger.kt"
        val BLOCKIERT = Regex("""\b(warten|runBlocking|goAsync|sleep|await)\s*\(""")
        const val NETZ_AUTOMATEN = "/kern/src/main/kotlin/de/ble1st/vigil/kern/automatik/Netzautomaten.kt"

        /** Sensorrechte (Plan §4.1): ein Device Owner darf sie nie erteilen (`SecurityException` ab targetSdk 35). */
        val SENSORRECHTE = listOf(
            "CAMERA", "RECORD_AUDIO", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION",
            "BODY_SENSORS", "BODY_SENSORS_BACKGROUND",
        )

        /**
         * Die einzige Stelle mit `PERMISSION_GRANT_STATE_GRANTED`: Vigil gewährt sich `POST_NOTIFICATIONS` (#61),
         * `BLUETOOTH_CONNECT` (E-67) und `READ_PHONE_STATE` (F-Rufumleitung, 1.1.0).
         */
        const val SELBSTGEWAEHRUNG = "/geraet/src/main/kotlin/de/ble1st/vigil/geraet/Selbstgewaehrung.kt"

        /**
         * Die dünne DPM-Hülle: einzige Stelle für `setPackagesSuspended`/`setPermissionGrantState` an fremden Apps,
         * seit dem Pro-App-Menü auch `setMeteredDataDisabledPackages` (Mobilfunkdaten je App) und
         * `setApplicationRestrictions` (Browser härten, Managed Configuration).
         */
        const val DPM_HUELLE = "/geraet/src/main/kotlin/de/ble1st/vigil/geraet/AndroidDpmZugriff.kt"

        /** Aufruf am Port `Paketgeraet` bzw. an der Hülle: `x.pausieren(`, `x.rechte(`, `x.rechtSetzen(`. */
        val SYSTEMAUFRUF_PAKETE = Regex(
            """\b(setPackagesSuspended|setPermissionGrantState|setMeteredDataDisabledPackages|""" +
                """setApplicationRestrictions)\s*\(""",
        )

        /**
         * Positivliste der Paketwirkung: `x.pausieren(`, `x.rechte(`, `x.rechtSetzen(`, Mobilfunkdaten
         * (`x.mobildatenSchreiben(`, Hülle `x.mobildatenListeSetzen(`) und Browser-Härtung (`x.browserSchreiben(`,
         * Hülle `x.appRestriktionenSetzen(`) – nur in [PAKETWIRKUNG_ERLAUBT].
         */
        val PAKETWIRKUNG = Regex(
            """\.\s*(pausieren|rechte|rechtSetzen|mobildatenSchreiben|mobildatenListeSetzen|browserSchreiben|""" +
                """appRestriktionenSetzen)\s*\(""",
        )
        val PAKETWIRKUNG_ERLAUBT = listOf(
            "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/Paketpfad.kt",
            "/geraet/src/main/kotlin/de/ble1st/vigil/geraet/Pakete.kt",
        )

        /** `:waechter` setzt nie: Setter, Restriktions-Änderungen, der Änderungsport. */
        val WAECHTER_SETZT = Regex("""\.\s*(set[A-Z]\w*|(add|clear)\w*Restriction\w*|setzen)\s*\(""")
        const val MIN_LESER = 8

        /** Testdaten: die Tags aus Warden `data/SecurityLogStore.kt` `TAG_NAMES` (Stand 1.12.0, 46 Zeilen). */
        val WARDEN_TAGS = listOf(
            "TAG_ADB_SHELL_INTERACTIVE", "TAG_ADB_SHELL_CMD", "TAG_SYNC_RECV_FILE", "TAG_SYNC_SEND_FILE",
            "TAG_APP_PROCESS_START", "TAG_KEYGUARD_DISMISSED", "TAG_KEYGUARD_DISMISS_AUTH_ATTEMPT",
            "TAG_KEYGUARD_SECURED", "TAG_OS_STARTUP", "TAG_OS_SHUTDOWN", "TAG_LOGGING_STARTED", "TAG_LOGGING_STOPPED",
            "TAG_MEDIA_MOUNT", "TAG_MEDIA_UNMOUNT", "TAG_PASSWORD_CHANGED", "TAG_PASSWORD_EXPIRATION_SET",
            "TAG_PASSWORD_COMPLEXITY_SET", "TAG_MAX_SCREEN_LOCK_TIMEOUT_SET", "TAG_MAX_PASSWORD_ATTEMPTS_SET",
            "TAG_KEYGUARD_DISABLED_FEATURES_SET", "TAG_REMOTE_LOCK", "TAG_WIPE_FAILURE", "TAG_KEY_GENERATED",
            "TAG_KEY_IMPORT", "TAG_KEY_DESTRUCTION", "TAG_CERT_AUTHORITY_INSTALLED", "TAG_CERT_AUTHORITY_REMOVED",
            "TAG_USER_RESTRICTION_ADDED", "TAG_USER_RESTRICTION_REMOVED", "TAG_CAMERA_POLICY_SET",
            "TAG_PASSWORD_COMPLEXITY_REQUIRED", "TAG_WIFI_CONNECTION", "TAG_WIFI_DISCONNECTION",
            "TAG_BLUETOOTH_CONNECTION", "TAG_BLUETOOTH_DISCONNECTION", "TAG_PACKAGE_INSTALLED", "TAG_PACKAGE_UPDATED",
            "TAG_PACKAGE_UNINSTALLED", "TAG_CERT_VALIDATION_FAILURE", "TAG_KEY_INTEGRITY_VIOLATION",
            "TAG_CRYPTO_SELF_TEST_COMPLETED", "TAG_BACKUP_SERVICE_TOGGLED", "TAG_NFC_ENABLED", "TAG_NFC_DISABLED",
            "TAG_PASSWORD_HISTORY_LENGTH_SET", "TAG_LOG_BUFFER_SIZE_CRITICAL",
        )

        /** Vordergrunddienst (E-4): Start- und Typ-Aufrufe, Manifest-Attribut im Code. */
        val VORDERGRUND = Regex("""\b(startForegroundService|startForeground)\s*\(|foregroundServiceType""")

        /** Aufruf `x.neustart(` oder `x.sperrenJetzt(` (Deklarationen ohne Punkt zählen nicht). */
        val NEUSTART_SPERREN = Regex("""\.\s*(neustart|sperrenJetzt)\s*\(""")
        val NEUSTART_ERLAUBT = listOf(
            "/kern/src/main/kotlin/de/ble1st/vigil/kern/reaktion/",
            "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/",
            "/laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/AutomatikAusfuehrer.kt",
        )
        val ELSE_ZWEIG = Regex("""\belse\s*->""")

        /** Ein Setz-Aufruf auf einem Empfänger: `geraet.setzen(`, `it.setzen(`, `massnahme.setzen(`. */
        val SETZEN = Regex("""\.\s*setzen\s*\(""")

        /**
         * Erlaubte Stellen (Pfadteil → Begründung). Später kommen hinzu: `laufzeit/…/AutomatikAusfuehrer.kt`
         * (Laufzeitwirkung der Automaten, Plan §2.4) und die `Geraet`-Implementierung in `:geraet` (M2).
         */
        val SETZEN_ERLAUBT = mapOf(
            "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/" to
                "der eine Änderungspfad: Prüfstelle, Nachweis, Soll und Protokoll vor jedem Setzen",
            "/geraet/src/main/kotlin/de/ble1st/vigil/geraet/DpmGeraet.kt" to
                "Implementierung des Ports Geraet: reicht Geraet.setzen an genau eine Maßnahme weiter (M2)",
        )

        /** Netzcode (S-08): `java.net`/`javax.net`, `HttpURLConnection`, OkHttp, Ktor, `android.net.http`, Apache. */
        val NETZCODE = Regex(
            """(?<![\w.])(?:java|javax)\.net\b|\b(?:Https?)?URLConnection\b|\bokhttp3\b|\bio\.ktor\b""" +
                """|\bandroid\.net\.http\b|\borg\.apache\.http\b""",
        )

        /** Systemdienste mit Settern (Plan §6.4 Regel 1). */
        val SYSTEMDIENSTE = setOf(
            "android.app.admin.DevicePolicyManager", "android.os.UserManager", "android.net.wifi.WifiManager",
        )
        val SYSTEMSETTER = Regex("""\.\s*(set[A-Z]\w*|add[A-Z]\w*|clear[A-Z]\w*|lockNow|reboot)\s*\(""")

        const val NACHWEISSTELLE = "/kern/src/main/kotlin/de/ble1st/vigil/kern/sicherheit/Nachweisstelle.kt"

        /**
         * Aufruf `x.bestaetigt()` bzw. `x.bestaetigt(Nachweisquelle.…)` (E-89); die Eigenschaft `freigabe.bestaetigt`
         * ohne Klammern zählt nicht.
         */
        val BESTAETIGT = Regex("""\.\s*bestaetigt\s*\(\s*(Nachweisquelle\.\w+|quelle)?\s*\)""")

        /** `SDK_INT` samt Vergleich (Regel 7). */
        val SDK_INT = Regex("""SDK_INT\s*[<>=!]*\s*[\w.]*""")
        val SDK_AB_36 = Regex("""SDK_INT\s*>=\s*(36|(Build\.)?(VERSION_CODES\.)?BAKLAVA)""")

        private val BLOCKKOMMENTAR = Regex("/\\*[\\s\\S]*?\\*/")
        private val ROHTEXT = Regex("\"\"\"[\\s\\S]*?\"\"\"")
        private val TEXT = Regex("\"(?:\\\\.|[^\"\\\\])*\"")
        private val ZEILENKOMMENTAR = Regex("//[^\\n]*")

        /** Quelltext ohne Block-/Zeilenkommentare und Zeichenketten (Muster Warden `SchichtRegel.nurCode`). */
        fun nurCode(text: String): String = text
            .replace(BLOCKKOMMENTAR, " ")
            .replace(ROHTEXT, " ")
            .replace(TEXT, " ")
            .replace(ZEILENKOMMENTAR, " ")

        const val FENSTERREGELN = "Fensterregeln.anwenden("
        val DIALOG = Regex("""\b(AlertDialog|BasicAlertDialog|Dialog|ModalBottomSheet)\s*\(""")
        val SICHERER_DIALOG = listOf("sichereDialogEigenschaften(", "SecureFlagPolicy.SecureOn")
        val KACHEL_ERLAUBT = listOf(
            "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/Kachelschalter.kt",
            "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/Aenderungen.kt",
            // M6: der Kiosk-Teil des Pfads (Kachel: nur einschalten ohne Rückfrage, beenden verweigert).
            "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/Kioskpfad.kt",
        )

        /** M6 Kiosk: `startLockTask`/`stopLockTask` nur in der `KioskActivity`. */
        val LOCK_TASK_AUFRUF = Regex("""\b(startLockTask|stopLockTask)\b""")
        const val KIOSK_ACTIVITY = "/app/src/main/java/de/ble1st/vigil/KioskActivity.kt"

        /** `setLockTaskPackages`/`setLockTaskFeatures` und der Startbildschirm-Alias nur in `:geraet/LockTask`. */
        val LOCK_TASK_SETZER =
            Regex(
                """\b(setLockTaskPackages|setLockTaskFeatures|setComponentEnabledSetting|""" +
                    """addPersistentPreferredActivity|clearPackagePersistentPreferredActivities)\s*\(""",
            )
        const val LOCK_TASK_DATEI = "/geraet/src/main/kotlin/de/ble1st/vigil/geraet/LockTask.kt"

        /** Den Alias schaltet nur der Kiosk-Teil des Pfads (`Kioskgeraet.startbildschirm(`). */
        val ALIAS_SCHALTEN = Regex("""\.\s*startbildschirm\s*\(""")
        const val KIOSKPFAD = "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/Kioskpfad.kt"

        /** Text zwischen der Klammer bei [auf] und der passenden schließenden Klammer. */
        fun klammerInhalt(code: String, auf: Int): String {
            var tiefe = 0
            for (i in auf until code.length) {
                when (code[i]) {
                    '(' -> tiefe++
                    ')' -> if (--tiefe == 0) return code.substring(auf, i + 1)
                }
            }
            return code.substring(auf)
        }

        const val ALARM_PAKET = "/laufzeit/src/main/kotlin/de/ble1st/vigil/laufzeit/alarm/"
        const val AUTOMATIK_PAKET = "/kern/src/main/kotlin/de/ble1st/vigil/kern/automatik/"

        val NUR_LAUFZEIT_IMPORTE = listOf(
            "android.app.AlarmManager", "androidx.work.", "android.app.job.", "android.database.ContentObserver",
        )
    }
}
