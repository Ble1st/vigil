package de.ble1st.vigil.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.kern.bericht.Berichtsformen
import de.ble1st.vigil.kern.bericht.Hinweisgruppe
import de.ble1st.vigil.kern.bericht.Wochenbericht
import de.ble1st.vigil.kern.ereignis.ANZAHL
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.HERKUNFT
import de.ble1st.vigil.kern.ereignis.KENNUNG
import de.ble1st.vigil.kern.ereignis.MINUTEN
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.RICHTUNG
import de.ble1st.vigil.kern.ereignis.TAG
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.waechter.Appbefund
import de.ble1st.vigil.kern.waechter.AuswegBewerter
import de.ble1st.vigil.kern.waechter.Auswegfakten
import de.ble1st.vigil.kern.waechter.BiometrieWaechter
import de.ble1st.vigil.kern.waechter.BootspurBewerter
import de.ble1st.vigil.kern.waechter.Datentraeger
import de.ble1st.vigil.kern.waechter.DatentraegerWaechter
import de.ble1st.vigil.kern.waechter.Datentraegerlage
import de.ble1st.vigil.kern.waechter.DisplaysperreBewerter
import de.ble1st.vigil.kern.waechter.DisplaysperreWaechter
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Herkunftsbefund
import de.ble1st.vigil.kern.waechter.Kennung
import de.ble1st.vigil.kern.waechter.Kennungen
import de.ble1st.vigil.kern.waechter.Schluesselattestierung
import de.ble1st.vigil.kern.waechter.Schluesselstufe
import de.ble1st.vigil.kern.waechter.Sperrlage
import de.ble1st.vigil.kern.waechter.Sperrstufe
import de.ble1st.vigil.kern.waechter.Trackerliste
import de.ble1st.vigil.kern.waechter.Trackerscan
import de.ble1st.vigil.kern.waechter.UhrBewerter
import de.ble1st.vigil.kern.waechter.UhrWaechter
import de.ble1st.vigil.kern.waechter.Uhrprobe
import de.ble1st.vigil.kern.waechter.Uhrstand
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.ui.gemeinsam.KERNMUSTER
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

/** Die Ressourcen in [sprache] (unabhängig vom Qualifier der Testklasse). */
private fun ressourcen(sprache: Locale): Resources =
    Kontext.createConfigurationContext(Configuration(Kontext.resources.configuration).apply { setLocale(sprache) })
        .resources

/** Englische Anzeige eines deutschen Kern-Texts (wie `kernText` in englischer Oberfläche). */
private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

/**
 * Deutsche Wörter, die in keiner englischen Anzeige stehen dürfen – die Listen der Vorgänger-Tests (B-7, F-2) und die
 * Wörter der Erzeuger-Texte, die erst in Nachtest 5 auffielen (Datenträger, Uhr, Offline, SIM, abgesicherter Modus,
 * Tracker-Kategorien, Mängel der Auswege).
 */
private val DEUTSCH = Regex(
    "[äöüßÄÖÜ]|\\b(nicht|und|oder|gesetzt|Grundlinie|davon|keine|kein|lesbar|schreibbar|Einträge|geprüft|" +
        "gescheitert|übernommen|Geräte|Konten|Zähler|Soll|Wächter|Schritte|eingerichtet|Neustart|Gerät|seit|" +
        "wurde|ist|sind|aus|mit|ohne|nach|vor|bei|Fehlversuch|Displaysperre|Sicherheitsprotokoll|Zustand|" +
        "Ereignisse|Gefahr|Warnung|Hinweis|Hinweise|Protokollzeilen|Zeilen|Stufe|Vorgänge|beendet|gestartet|" +
        "Letzter|Ausfall|offen|Jetzt|Entprellt|Bildschirm|Entsperrt|Woche|Tagen|Tage|Tag(?! Manager)|nie|Werbe-ID|" +
        "intakt|Abbruch|" +
        "zusammengefasst|Unlesbare|Nichts|gezählt|Datenträger|Wechseldatenträger|eingehängt|entfernt|tragbar|" +
        "unverschlüsselt|Uhr|verstellt|voraus|zurück|stimmt|Minuten|mindestens|entnommen|Gerätestart|" +
        "Gerätestarts|vermutlich|abgesicherten|abgesicherter|Modus|trotz|Richtlinie|Analyse|Werbung|" +
        "Absturzberichte|Profilbildung|Standort|Identifikation|Auswege|Auswegen|prüfbar|Schlüssel|attestierbar|" +
        "Fakten|Protokoll|Abgleich|Sperre|Folge|Schwelle|erreicht|gekoppelt|entkoppelt|Kennung|repariert)\\b",
)

/** Alle Texte mit deutschem Rest auf einmal melden (eine Liste statt des ersten Fehlers). */
private fun pruefeAlle(paare: Collection<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }.map { "„${it.second}“ ⇐ „${it.first}“" }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

/** Ein Ereignis wie vom Erzeuger: Pflichtfelder ohne eigenen Wert mit einem neutralen Platzhalter. */
private fun ereignis(art: Ereignisart, quelle: Waechter, n: Map<String, String>, stufe: Meldestufe = art.stufe) =
    Ereignis(art, Beispiele.JETZT, 1, quelle.titel, art.pflicht.associateWith { "x" } + n, stufe)

/**
 * **Die freien Texte (`text`, `befund`, `reparatur`) jedes Ereignis-Erzeugers** – über die öffentlichen Erzeuger
 * selbst (Datenträger, Uhr, Displaysperre, Tracker, Auswege), sonst über ihre Konstanten bzw. die wörtliche Form
 * aus dem Erzeuger-Quelltext (Fehlversuche, SIM, Offline, abgesicherter Modus). `jede Art mit freiem Text hat eine
 * Probe` sichert, dass eine neue Ereignisart mit freiem Text hier nicht fehlt.
 */
internal object Erzeugerproben {
    private const val T = Beispiele.JETZT
    private const val MINUTE = 60_000L
    private const val STUNDE = 60 * MINUTE
    private const val TAG_MS = 24 * STUNDE

    fun alle(): List<Ereignis> = buildList {
        // #19 Datenträger (G-2): eingehängt bei offenem, gesperrtem und unlesbarem Sperrzustand, entfernt, Soll.
        val alt = Grundlinie(setOf("9999-0000"), namen = mapOf("9999-0000" to "Old card"))
        listOf(true, false, null).forEach { gesperrt ->
            val lage = Datentraegerlage(listOf(Datentraeger("1234-ABCD", "SanDisk card")), gesperrt)
            addAll(DatentraegerWaechter.ereignisse(alt, lage, otg = true, wandMs = T, laufMs = 1))
        }
        // Ohne Beschreibung setzt der Leser „Datenträger“ als Namen ein.
        val ohneName = Datentraegerlage(listOf(Datentraeger("5678", "Datenträger")), false)
        addAll(DatentraegerWaechter.ereignisse(alt, ohneName, otg = false, wandMs = T, laufMs = 1))
        // #20 Uhr: vor/zurück, mit und ohne Netzzeit, Hochwassermarke, nach einem Neustart.
        val uhr = Uhrstand(T, 0, 5, T)
        listOf(
            Uhrprobe(T + 10 * MINUTE, 0, 5, null),
            Uhrprobe(T + 3 * MINUTE, 0, 5, null),
            Uhrprobe(T - 3 * TAG_MS - 4 * STUNDE, 0, 5, T),
            Uhrprobe(T - TAG_MS, 0, 5, T - TAG_MS),
            Uhrprobe(T + 2 * STUNDE + 5 * MINUTE, 0, 5, T),
            Uhrprobe(T - 2 * TAG_MS, 0, 6, null),
            Uhrprobe(T - TAG_MS - 3 * STUNDE, 0, 6, null),
            Uhrprobe(T - 20 * MINUTE, 0, 6, null),
        ).forEach { p -> UhrWaechter.ereignis(UhrBewerter.bewerten(uhr, p), p)?.let(::add) }
        // #8 Kennungen, #21 Bluetooth.
        Kennung.entries.forEach { k ->
            val text = "${k.anzeige}: ${Kennungen.anzeige(k, "0")} → ${Kennungen.anzeige(k, "1")}"
            val n = mapOf(KENNUNG to k.schluessel, TEXT to text)
            add(ereignis(Ereignisart.KENNUNG_GEAENDERT, Waechter.KENNUNGEN, n))
        }
        listOf(
            "hinzu" to "Neues Bluetooth-Gerät gekoppelt (Kennung ‹ab12›)",
            "weg" to "Bluetooth-Gerät entkoppelt (Kennung ‹ab12›)",
        ).forEach { (r, t) ->
            val n = mapOf(RICHTUNG to r, TEXT to t)
            add(ereignis(Ereignisart.BLUETOOTH_KOPPLUNG, Waechter.BLUETOOTH_KOPPLUNG, n))
        }
        addAll(fremdhand())
        addAll(sonstige())
        // H-1/H-2 (Nachtest 6, `NachtestSechsTest.kt`): jeder Nutzlast-Wert der Erzeuger, die Ereignisse der Automaten.
        addAll(Nutzlastproben.alle())
        addAll(Laufzeitproben.ereignisse())
        // Jede Art auch ohne freien Text (Titel und Wochenbericht-Zeile jeder Art).
        Ereignisart.entries.forEach { add(ereignis(it, Waechter.SOLL_ABGLEICH, mapOf(NAME to "Photo"))) }
    }

    /** Fehlversuche (Fremdhand `text`), Displaysperre, Biometrie, Boot-Spur. */
    private fun fremdhand(): List<Ereignis> = buildList {
        listOf("Fehlversuch 3/5 an der Displaysperre", "Fehlversuch 7 (über der Schwelle 5) an der Displaysperre")
            .forEach { add(ereignis(Ereignisart.FEHLVERSUCH, Waechter.FEHLVERSUCHE, mapOf(ANZAHL to "3", TEXT to it))) }
        listOf("1", "5").forEach { anzahl ->
            val text = "$anzahl Fehlversuche in Folge an der Displaysperre – Schwelle $anzahl erreicht"
            val n = mapOf(ANZAHL to anzahl, TEXT to text)
            add(ereignis(Ereignisart.FEHLVERSUCHE_SCHWELLE, Waechter.FEHLVERSUCHE, n))
        }
        val hoch = Sperrlage(true, Sperrstufe.HOCH)
        listOf(Sperrlage(false, Sperrstufe.KEINE), Sperrlage(true, Sperrstufe.NIEDRIG)).forEach { neu ->
            val befund = DisplaysperreBewerter.bewerten(hoch, neu)
            addAll(DisplaysperreWaechter.ereignisse(befund, neu, Sperrstufe.MITTEL, T, 1))
        }
        listOf(BiometrieWaechter.TEXT_GEAENDERT, BiometrieWaechter.TEXT_NEU)
            .forEach { add(ereignis(Ereignisart.BIOMETRIE_NEU, Waechter.BIOMETRIE, mapOf(TEXT to it))) }
        // Boot-Spur: unerwarteter Neustart und abgesicherter Modus (Bootspur.kt, mit und ohne Soll-Zusatz).
        val b = BootspurBewerter
        listOf(
            b.TEXT_UNERWARTET, b.TEXT_UNERWARTET + b.BELEG, "${b.TEXT_UNERWARTET}${b.BELEG} – 3-mal in 24 Stunden",
            "${b.TEXT_UNERWARTET} – 1-mal in 24 Stunden",
        ).forEach { add(ereignis(Ereignisart.UNERWARTETER_NEUSTART, Waechter.BOOT_SPUR, mapOf(TEXT to it))) }
        listOf(
            b.TEXT_JETZT, b.TEXT_BELEG,
            "1 Gerätestart ohne Vigil – abgesicherter Modus ist gesperrt, vermutlich ohne Entsperren wieder " +
                "ausgeschaltet",
            "Gerät war vermutlich im abgesicherten Modus gestartet: 2 Gerätestarts ohne Vigil (oder ohne Entsperren " +
                "wieder ausgeschaltet)",
            "Gerät war vermutlich im abgesicherten Modus gestartet: 1 Gerätestart ohne Vigil (oder ohne Entsperren " +
                "wieder ausgeschaltet)",
        ).flatMap { listOf(it, it + b.TEXT_SOLL) }
            .forEach { add(ereignis(Ereignisart.ABGESICHERTER_START, Waechter.BOOT_SPUR, mapOf(TEXT to it))) }
    }

    /** Automatik, Tracker, Befunde, Reparatur, Sicherheitsprotokoll, Notfall-PIN. */
    private fun sonstige(): List<Ereignis> = buildList {
        // Automatik: SIM-Notschalter und Offline-Wächter (Netzautomaten.kt).
        listOf(1, 2).forEach { slot ->
            val text = "SIM aus Slot $slot bei gesperrtem Gerät entnommen"
            add(ereignis(Ereignisart.SIM_ENTNOMMEN_GESPERRT, Waechter.SIM_NOTSCHALTER, mapOf(TEXT to text)))
        }
        listOf("1", "15", "120").forEach { m ->
            val text = "Gerät seit mindestens $m Minuten offline"
            add(ereignis(Ereignisart.OFFLINE_SEIT, Waechter.OFFLINE, mapOf(MINUTEN to m, TEXT to text)))
        }
        // Tracker: jede Signatur mit ihrer Kategorie, einzeln und als Liste.
        val ids = Trackerliste.ALLE.map { it.id }
        (ids.take(2).map { listOf(it) } + listOf(ids)).forEach { i ->
            add(ereignis(Ereignisart.TRACKER_NEU, Waechter.TRACKER_SCAN, mapOf(TEXT to Trackerscan.beschreibung(i))))
        }
        // Befunde (Appwaechter: „; “-Liste, Installer-Herkunft) und Reparatur-Stände des Soll-Abgleichs.
        val befunde = Appbefund.entries.sorted().joinToString("; ") { it.text }
        add(ereignis(Ereignisart.APP_AUFFAELLIG, Waechter.APP_PRUEFUNG, mapOf(NAME to "Photo", BEFUND to befunde)))
        Herkunftsbefund.entries.forEach {
            add(ereignis(Ereignisart.INSTALLER_AUFFAELLIG, Waechter.INSTALLER_HERKUNFT, mapOf(BEFUND to it.text)))
        }
        listOf(
            "repariert", "teilweise repariert", "nicht repariert", "nicht repariert: zu viele Rückfragen",
            "Datenträger trotz Sperre eingehängt – Abgleich", "App-Zustand erneut gesetzt (2)",
        ).forEach { add(ereignis(Ereignisart.SOLL_ABWEICHUNG, Waechter.SOLL_ABGLEICH, mapOf("reparatur" to it))) }
        // Sicherheitsprotokoll und Notfall-PIN.
        listOf("laufend", "vor Neustart").forEach { h ->
            val n = mapOf(TAG to "MEDIA_MOUNT", TEXT to "USB-/Wechseldatenträger eingehängt", HERKUNFT to h)
            add(ereignis(Ereignisart.SICHERHEITSPROTOKOLL, Waechter.SICHERHEITSPROTOKOLL, n))
        }
        val notfall = "Notfall-PIN eingegeben – stille Reaktion (keine Benachrichtigung)"
        add(ereignis(Ereignisart.NOTFALL_PIN, Waechter.SOLL_ABGLEICH, mapOf(TEXT to notfall)))
    }

    /** Ausweg-Befunde (G-1): jede Mängel-Kombination, wie `AuswegBewerter` sie schreibt. */
    fun auswege(): List<String> {
        val fakten = listOf(
            null,
            Beispiele.fakten(),
            Beispiele.fakten().copy(codesUebrig = 0),
            Beispiele.fakten().copy(codesUebrig = 0, pinGesetzt = false),
            Beispiele.fakten().copy(biometrieKlasse3 = true, codesUebrig = 0),
        )
        return fakten.flatMap { f ->
            listOf(true, false, null).flatMap { schreibbar ->
                listOf(true, false).flatMap { schluessel ->
                    (Schluesselstufe.entries + null).flatMap { stufe ->
                        listOf(null, Schluesselattestierung.ATTESTIERT).map { att ->
                            AuswegBewerter.bewerten(Auswegfakten(f, null, schreibbar, schluessel, stufe, att)).text
                        }
                    }
                }
            }
        }.distinct()
    }

    /**
     * `u.zustand(waechter, "…")`/`u.ausfall(waechter, "…")` der Wächter-Quelltexte, Platzhalter mit einem Wert; seit
     * H-2 (Nachtest 6) dazu jede Zeile der getriebenen Automaten samt Gründen und die Zeilen der Laufzeit- und
     * App-Erzeuger ([Laufzeitproben]).
     */
    fun zustaende(): List<String> =
        (
            File("../kern/src/main/kotlin/de/ble1st/vigil/kern/waechter").listFiles().orEmpty()
                .filter { it.extension == "kt" }
                .flatMap { f -> AUFRUF.findAll(f.readText()).map { mitWerten(it.groupValues[1]) }.toList() } +
                Laufzeitproben.texte() + Laufzeitproben.quelltexte()
            ).distinct()

    private val AUFRUF = Regex("""\b(?:u\.)?(?:zustand|ausfall)\(\s*waechter\s*,\s*"((?:[^"\\]|\\.)*)"\s*\)""")

    private fun mitWerten(t: String): String =
        t.replace(Regex("""\$\{[^}]*(\{[^}]*\}[^}]*)*\}"""), "1").replace(Regex("""\$[a-zA-Z_][\w.]*"""), "1")
}

/** Ein Wochenbericht mit [hinweise], [zustaende] und [ausfaelle] (sonst die Werte des F-2-Tests). */
private fun bericht(
    hinweise: List<Hinweisgruppe>,
    zustaende: List<Waechterbefund> = emptyList(),
    ausfaelle: List<Waechterbefund> = emptyList(),
    arten: List<Ereignis> = emptyList(),
) = Wochenbericht(
    vonWandMs = 0,
    bisWandMs = 7 * 86_400_000L,
    zeilen = 181,
    jeTyp = mapOf("EREIGNIS" to 75),
    jeArt = arten.associate { it.art to 2 },
    jeStufe = mapOf(Meldestufe.GEFAHR to 1, Meldestufe.WARNUNG to 39, Meldestufe.HINWEIS to 32),
    unlesbar = 0,
    zusammengefasst = 0,
    hinweise = hinweise,
    exportAlterTage = 1,
    ausfaelle = ausfaelle,
    zustaende = zustaende,
    kette = Kettenbefund.Intakt(181),
    gezaehlt = emptyMap(),
    exportZeile = null,
    entprellt = arten.associate { it.art to 1L },
    artTitel = arten.associate { it.art to Meldetexte.fuer(it).titel },
    ausfaelleWoche = ausfaelle.size,
    sicherheit = 0,
    aenderungen = 0,
    kioskEin = 0,
    kioskAus = 0,
    stufe = "Festung",
    kioskAktiv = false,
)

/** Jede Zeile eines Berichts, wie die Seite sie in der Oberflächen-Sprache [k] zeigt (Original → Anzeige). */
private fun zeilen(b: Wochenbericht, k: (String) -> String): List<Pair<String, String>> {
    val f = Berichtsformen.aus(b, vonHand = false)
    return listOf(f.kopfzeile to k(f.kopfzeile)) +
        f.abschnitte.flatMap { a ->
            listOf(a.titel to k(a.titel)) + a.zeilen.map { it to Berichttexte.zeile(it, a.titel, k) }
        }
}

/**
 * **G-1 (Emulator-Nachtest 5, 24.10.2026): Benachrichtigung „Check recovery options“ mit nur einem Ausweg.** Der
 * Ausweg-Text „{} Auswege prüfbar – {}“ trägt seine Mängel als „; “-Liste; ohne Regel für diesen Trenner griff die
 * Vorlage bzw. „{} – {}“ den ganzen Rest und ließ ihn deutsch. Geschützt wird die **Klasse**: jede Mängel-Kombination
 * des Bewerters in Benachrichtigung, Wochenbericht (Zustand, Hinweis) und jede Zustandszeile der Wächter mit einem
 * „; “-Partner.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class NachtestFuenfAuswegTest {
    @Test
    fun `G-1 die gemeldete Benachrichtigung - ein Ausweg, Schluessel nur Software`() {
        val f = Beispiele.fakten().copy(codesUebrig = 0)
        val b = AuswegBewerter.bewerten(Auswegfakten(f, null, true, true, Schluesselstufe.SOFTWARE))
        assertEquals(
            "1 Auswege prüfbar – nur 1 von mindestens 2 Auswegen prüfbar; Schlüssel nicht attestierbar – nur " +
                "Software, kein Hardware-Nachweis (E-45)",
            b.text,
        )
        val en = ressourcen(Locale.ENGLISH)
        assertEquals(
            "1 recovery option verifiable – only 1 of at least 2 recovery options verifiable; Key not attestable – " +
                "software only, no hardware proof (E-45)",
            Benachrichtigungstexte.text(en, b.text),
        )
        assertEquals("Check recovery options", Benachrichtigungstexte.text(en, "Auswege prüfen"))
        // Deutsch wörtlich der Kern-Text; der Normalfall (zwei Auswege, Trenner „ – “) bleibt wie in 1.0.8.
        assertEquals(b.text, Benachrichtigungstexte.text(ressourcen(Locale.GERMAN), b.text))
        assertEquals(
            "2 recovery options verifiable – Key not attestable – software only, no hardware proof (E-45)",
            englisch("2 Auswege prüfbar – Schlüssel nicht attestierbar – nur Software, kein Hardware-Nachweis (E-45)"),
        )
    }

    @Test
    fun `G-1 Klasse - jede Maengel-Kombination in Benachrichtigung und Wochenbericht englisch`() {
        val texte = Erzeugerproben.auswege()
        assertTrue(texte.toString(), texte.size >= 20 && texte.any { it.count { c -> c == ';' } >= 2 })
        val en = ressourcen(Locale.ENGLISH)
        val titel = Waechter.AUSWEGE.titel
        val b = bericht(
            hinweise = texte.map { Hinweisgruppe("$titel (Zustand)", it, 1) },
            zustaende = texte.map { Waechterbefund(titel, Befundart.ZUSTAND, it, 1, 1) },
        )
        pruefeAlle(texte.map { it to Benachrichtigungstexte.text(en, it) } + zeilen(b, ::englisch))
        // Deutsch bleibt jede Zeile wörtlich.
        zeilen(b) { it }.forEach { (o, a) -> assertEquals(o, a) }
    }

    @Test
    fun `G-1 Klasse - Listentrenner Semikolon zwischen zwei Erzeuger-Texten, auch hinter einer Vorlage`() {
        val alle = (Erzeugerproben.zustaende() + Erzeugerproben.auswege()).distinct()
        val sauber = alle.filter { DEUTSCH.find(englisch(it)) == null }
        assertTrue("${sauber.size} von ${alle.size}", sauber.size > 50 && sauber.size == alle.size)
        val partner = listOf(
            "Schlüssel nicht attestierbar – nur Software, kein Hardware-Nachweis (E-45)",
            "Protokoll nicht schreibbar (E-29: keine Änderung möglich)",
            "am Gerät an, nicht im Soll: auto_time",
        )
        val paare = sauber.flatMap { a ->
            partner.flatMap { p ->
                listOf("$a; $p", "$p; $a").map { it to englisch(it) } +
                    "Zustand – ${Waechter.SOLL_ABGLEICH.titel}: $a; $p".let {
                        it to Berichttexte.zeile(it, Berichtsformen.WAECHTER, ::englisch)
                    }
            }
        }
        pruefeAlle(paare)
        // Die Zustandszeile des Soll-Abgleichs (`Abgleichlauf.zustand`) mit beiden Teilen.
        assertEquals(
            "Read-back not possible: auto_time; on at the device, not in target: usb_otg",
            englisch("Rücklesen nicht möglich: auto_time; am Gerät an, nicht im Soll: usb_otg"),
        )
    }
}

/**
 * **G-2 (Emulator-Nachtest 5, 24.10.2026): „Datenträger: Datenträger mounted“ im Wochenbericht** – und die Klasse
 * dahinter: freie Texte der Erzeuger (`text`, `befund`, `reparatur`), die in einem Anzeige-Kontext deutsch blieben.
 * Jeder Erzeuger-Text ([Erzeugerproben]) wird in **jedem** Kontext gerendert – Benachrichtigung (Titel, Text, „Was
 * tun“, Detail), Meldungsdetail („Was ist passiert“, Einzelheiten) und jede Zeile des Wochenberichts (Ereignisse je
 * Art, Hinweise mit jeder Wächter-Quelle, Entprellt, Zustand, Ausfall).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class NachtestFuenfErzeugerTest {
    @Test
    fun `G-2 die gemeldete Zeile - Quelle und Titel je uebersetzt`() {
        assertEquals(
            "Storage media: Storage medium mounted",
            Berichttexte.zeile("Datenträger: Datenträger eingehängt", ::englisch),
        )
        assertEquals(
            "Storage media: Storage medium removed (3×)",
            Berichttexte.zeile("Datenträger: Datenträger entfernt (3×)", ::englisch),
        )
        val zeile = "Datenträger: Datenträger eingehängt"
        assertEquals(zeile, Berichttexte.zeile(zeile) { it })
        // Unverändert: ganze Vorlagen, deren Quelle für sich bekannt ist, deren Rest aber nicht.
        assertEquals(
            englisch("Protokoll: Schreiben unterbrochen (Zeile 3: x)"),
            Berichttexte.zeile("Protokoll: Schreiben unterbrochen (Zeile 3: x)", ::englisch),
        )
    }

    @Test
    fun `G-2 Datentraeger - jeder Text des Waechters englisch`() {
        val e = Erzeugerproben.alle().filter { it.quelle == Waechter.DATENTRAEGER.titel }
        assertTrue(e.size >= 6)
        val en = ressourcen(Locale.ENGLISH)
        val ein = e.first { it.art == Ereignisart.DATENTRAEGER_EIN && it.stufe == Meldestufe.WARNUNG }
        assertEquals(
            "Removable storage medium mounted while the device is locked: SanDisk card – portable, unencrypted.",
            Benachrichtigungstexte.meldung(en, ein).text,
        )
        assertEquals("Storage medium mounted", Benachrichtigungstexte.meldung(en, ein).titel)
        val soll = e.first { it.art == Ereignisart.SOLL_ABWEICHUNG }
        pruefeAlle(listOf(soll.toString() to Benachrichtigungstexte.meldung(en, soll).text))
        assertEquals("USB/removable storage mounted", englisch("USB-/Wechseldatenträger eingehängt"))
    }

    @Test
    fun `G-2 Klasse - jeder Erzeuger-Text in Benachrichtigung und Meldungsdetail englisch, deutsch woertlich`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val proben = Erzeugerproben.alle()
        assertTrue("${proben.size}", proben.size > 100)
        val paare = proben.flatMap { e ->
            val m = Benachrichtigungstexte.meldung(en, e)
            val seite = Meldetextlokal.text(e, { r, a -> en.getString(r, *a) }, ::englisch)
            val einzel = Meldetexte.einzelheiten(e)?.let(::englisch)
            assertEquals("$e", Meldetexte.fuer(e), Benachrichtigungstexte.meldung(de, e))
            listOfNotNull(m.titel, m.text, m.wasTun, m.detail, seite, einzel).map { "${e.art} ${e.nutzlast}" to it }
        }
        pruefeAlle(paare)
    }

    @Test
    fun `G-2 Klasse - jede Art mit freiem Text hat eine Probe`() {
        val en = ressourcen(Locale.ENGLISH)
        val marke = "§MARKE§"
        val mitText = Ereignisart.entries.filter { art ->
            listOf(TEXT, BEFUND, "reparatur").any { feld ->
                val e = Ereignis(art, 1, 1, "Q", art.pflicht.associateWith { "x" } + mapOf(feld to marke))
                marke in Meldetextlokal.text(e, { r, a -> en.getString(r, *a) }) { it }
            }
        }
        assertTrue(mitText.toString(), mitText.size >= 15)
        val belegt = Erzeugerproben.alle()
            .filter { e -> listOf(TEXT, BEFUND, "reparatur").any { it in e.nutzlast } }.map { it.art }.toSet()
        val fehlt = mitText.filter { it !in belegt && it !in OHNE_ERZEUGER_TEXT }
        assertTrue("Ereignisarten mit freiem Text ohne Erzeuger-Probe: $fehlt", fehlt.isEmpty())
    }

    @Test
    fun `G-2 Klasse - jede Wochenbericht-Zeile jeder Art und jeder Waechter-Quelle englisch`() {
        val proben = Erzeugerproben.alle()
        val titel = proben.map { Meldetexte.fuer(it).titel }.distinct()
        val hinweise = Waechter.entries.flatMap { w -> titel.map { Hinweisgruppe(w.titel, it, 2) } } +
            proben.map { Hinweisgruppe(it.quelle, Meldetexte.fuer(it).titel, 1) }
        val b = bericht(hinweise = hinweise, arten = proben.distinctBy { it.art })
        val z = zeilen(b, ::englisch)
        assertTrue("${z.size}", z.size > 1000)
        pruefeAlle(z)
        assertTrue(z.any { it.second == "Storage media: Storage medium mounted (2×)" })
        zeilen(b) { it }.forEach { (o, a) -> assertEquals(o, a) }
    }

    @Test
    fun `G-2 Klasse - Zustand, Ausfall und Hinweis jeder Zustandszeile mit jeder Waechter-Quelle englisch`() {
        val texte = Erzeugerproben.zustaende() + Erzeugerproben.auswege()
        assertTrue("${texte.size}", texte.size > 50)
        val quellen = Waechter.entries.map { it.titel }
        val b = bericht(
            hinweise = quellen.flatMap { q ->
                texte.take(TEXTE_JE_QUELLE).map { Hinweisgruppe("$q (Zustand)", it, 1) }
            } +
                texte.map { Hinweisgruppe("${Waechter.DATENTRAEGER.titel} (Zustand)", it, 1) },
            zustaende = quellen.map { Waechterbefund(it, Befundart.ZUSTAND, texte.first(), 1, 1) } +
                texte.map { Waechterbefund(Waechter.DATENTRAEGER.titel, Befundart.ZUSTAND, it, 1, 1) },
            ausfaelle = quellen.map { Waechterbefund(it, Befundart.AUSFALL, "Grundlinie nicht lesbar", 1, 1) } +
                texte.map { Waechterbefund(Waechter.UHR.titel, Befundart.AUSFALL, it, 1, 1) },
        )
        pruefeAlle(zeilen(b, ::englisch))
    }

    private companion object {
        /** Arten, deren freier Text nur aus Debug-Befehlen bzw. ohne eigenen Erzeuger-Text kommt. */
        val OHNE_ERZEUGER_TEXT = emptySet<Ereignisart>()

        const val TEXTE_JE_QUELLE = 8
    }
}

/**
 * **G-3 (Emulator-Nachtest 5, 24.10.2026): „0 of 1 user app contain known trackers“** – das Verb richtete sich nach
 * keinem Zähler. Die Bilanz ist jetzt ohne Verb gefasst („Known trackers in 0 of 1 user app …“); die Klasse – ein
 * Verb in fester Mehrzahl hinter einer 1 bzw. hinter „of 1 …“/„von 1 …“ – wird für jede Ressource aller Module
 * geprüft, englisch und deutsch, Strings wie `<plurals>`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class NachtestFuenfKongruenzTest {
    @Test
    fun `G-3 Tracker-Bilanz - null, eine und zwei Apps, englisch und deutsch`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        fun bilanz(r: Resources, mit: Int, apps: Int, sig: Int) = r.getString(
            R.string.w_tk_bilanz,
            mit,
            r.getQuantityString(R.plurals.w_tk_nutzerapps, apps, apps),
            r.getQuantityString(R.plurals.w_tk_signaturen, sig, sig),
        )
        assertEquals("Known trackers in 0 of 1 user app (0 different signatures).", bilanz(en, 0, 1, 0))
        assertEquals("Known trackers in 1 of 1 user app (1 different signature).", bilanz(en, 1, 1, 1))
        assertEquals("Known trackers in 2 of 5 user apps (3 different signatures).", bilanz(en, 2, 5, 3))
        assertEquals("Bekannte Tracker in 0 von 1 Nutzer-App (0 verschiedene Signaturen).", bilanz(de, 0, 1, 0))
        assertEquals("Bekannte Tracker in 1 von 5 Nutzer-Apps (1 verschiedene Signatur).", bilanz(de, 1, 5, 1))
    }

    @Test
    fun `G-3 Klasse - kein Verb in fester Mehrzahl hinter einer 1, englisch und deutsch, alle Module`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val reste = mutableListOf<String>()
        var geprueft = 0
        MODULE.flatMap { m ->
            File("../$m/src/main/res/values-en").listFiles().orEmpty().filter { it.extension == "xml" }
        }.forEach { f ->
            val text = f.readText()
            // Kern-Vorlagen: deutsch bewusst wörtlich der Kern-Text (Protokoll), englisch mit Einzahl über KERNEINZAHL.
            val deutschPruefen = !f.name.startsWith("strings_kernmuster")
            STRING.findAll(text).forEach { m -> geprueft += strings(m.groupValues[1], deutschPruefen, en, de, reste) }
            PLURALS.findAll(text).forEach { m -> geprueft += plurals(m.groupValues[1], en, de, reste) }
        }
        // Kern-Vorlagen englisch: jede Stelle eine 1 (über die Kern-Übersetzung samt Einzahl).
        KERNMUSTER.map { it.first }.filter { "{}" in it }.forEach { v ->
            val t = englisch(v.replace("{}", "1"))
            geprueft++
            KONGRUENZ_EN.find(t)?.let { reste += "kern „$t“ ⇐ „$v“" }
        }
        assertTrue("$geprueft", geprueft > 400)
        assertTrue("${reste.size} Kongruenz:\n" + reste.joinToString("\n"), reste.isEmpty())
        // Die Funde des Nachtests wären rot gewesen.
        assertTrue(KONGRUENZ_EN.containsMatchIn("0 of 1 user app contain known trackers"))
        assertTrue(KONGRUENZ_DE.containsMatchIn("0 von 1 Nutzer-App enthalten bekannte Tracker"))
        assertTrue(KONGRUENZ_EN.find("1 of 5 user apps contain known trackers") == null)
    }

    /** Eine `<string>` mit Zahl-Platzhalter, mit Einsen gerendert; 1 = geprüft, 0 = keine solche Ressource. */
    private fun strings(name: String, deutsch: Boolean, en: Resources, de: Resources, reste: MutableList<String>): Int {
        val id = en.getIdentifier(name, "string", Kontext.packageName)
        if (id == 0 || !PLATZHALTER.containsMatchIn(en.getString(id))) return 0
        val tEn = en.getString(id, *einsen(en.getString(id)))
        KONGRUENZ_EN.find(tEn)?.let { reste += "en $name: „$tEn“" }
        val tDe = de.getString(id, *einsen(de.getString(id)))
        if (deutsch) KONGRUENZ_DE.find(tDe)?.let { reste += "de $name: „$tDe“" }
        return 1
    }

    /** Ein `<plurals>` mit Menge 1, englisch und deutsch; 1 = geprüft, 0 = nicht in `:ui`. */
    private fun plurals(name: String, en: Resources, de: Resources, reste: MutableList<String>): Int {
        val id = en.getIdentifier(name, "plurals", Kontext.packageName)
        if (id == 0) return 0
        val werte = einsen(en.getQuantityString(id, 2))
        listOf(en to KONGRUENZ_EN, de to KONGRUENZ_DE).forEach { (r, regel) ->
            val t = r.getQuantityString(id, 1, *werte)
            regel.find(t)?.let { reste += "$name: „$t“" }
        }
        return 1
    }

    private companion object {
        val MODULE = listOf("ui", "design", "laufzeit", "app")
        val STRING = Regex("""<string name="([^"]+)"[^>]*>[^<]*</string>""")
        val PLURALS = Regex("""<plurals name="([^"]+)">""")
        val PLATZHALTER = Regex("""%(?:(\d+)\$)?0?\d*([ds])""")

        /** „1 app contain“, „of 1 user app contain“ (Verb in Mehrzahl hinter einer Einzahl). */
        val KONGRUENZ_EN = Regex("""(?<![\w.:/-])1 (?:[A-Za-z-]+ ){0,3}?(contain|are|were|have)\b""")

        /** „1 Nutzer-App enthalten“, „von 1 App sind“. */
        val KONGRUENZ_DE = Regex("""(?<![\w.:/-])1 (?:[A-Za-zäöüßÄÖÜ-]+ ){0,2}?(enthalten|sind|wurden|haben)\b""")

        /** Werte für [text]: eine 1 an jeder Stelle (Zahl für `d`, Text für `s`). */
        fun einsen(text: String): Array<Any> {
            var frei = 0
            val typen = sortedMapOf<Int, String>()
            PLATZHALTER.findAll(text).forEach { m ->
                typen[m.groupValues[1].toIntOrNull() ?: ++frei] = m.groupValues[2]
            }
            return Array(typen.keys.maxOrNull() ?: 0) { i -> if (typen[i + 1] == "s") "1" else 1 }
        }
    }
}
