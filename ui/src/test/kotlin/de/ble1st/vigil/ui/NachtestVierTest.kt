package de.ble1st.vigil.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.kern.bericht.Berichtsformen
import de.ble1st.vigil.kern.bericht.Exporterinnerung
import de.ble1st.vigil.kern.bericht.Exportlage
import de.ble1st.vigil.kern.bericht.Hinweisgruppe
import de.ble1st.vigil.kern.bericht.Wochenbericht
import de.ble1st.vigil.kern.ereignis.ANZAHL
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.MINUTEN
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.ereignis.TAG
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Herkunftsbefund
import de.ble1st.vigil.kern.waechter.Herkunftsmerkmal
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.gemeinsam.KERNEINZAHL
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import de.ble1st.vigil.ui.waechter.Herkunftsanzeige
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

/** Wörter, an denen die Suche nach einer Mehrzahl hinter „1“ endet (Präpositionen, Verben). */
private val HALT =
    setOf("of", "in", "at", "since", "while", "after", "for", "from", "than", "is", "was", "has", "to", "with")

/** Wörter auf „s“, die keine Mehrzahl sind. */
private val KEINE_MEHRZAHL =
    setOf("this", "its", "us", "yes", "plus", "status", "always", "dns", "carries", "contains", "fills")

/** E-2/F-1: Die erste englische Mehrzahl hinter einer alleinstehenden 1 („1 guards“, „1 apps“), sonst `null`. */
internal fun mehrzahlNachEins(t: String): String? = Regex("""(?<![\w.:/-])1 ([A-Za-z][A-Za-z -]*)""").findAll(t)
    .firstNotNullOfOrNull { m ->
        m.groupValues[1].split(' ').filter { it.isNotEmpty() }.takeWhile { it.lowercase() !in HALT }.take(4)
            .firstOrNull { w ->
                w.length > 2 && w.endsWith("s") && !w.endsWith("ss") && w.lowercase() !in KEINE_MEHRZAHL
            }
    }

/** F-1: deutsche Mehrzahl hinter einer alleinstehenden 1 („1 Apps“, „1 prüfbare Ausstiege“). */
private val DEUTSCHE_MEHRZAHL = Regex(
    """(?<![\w.:/-])1 (?:[\wäöüß-]+ )?(Apps|Nutzer-Apps|Einträge|Zeilen|Tage|Fehlversuche|Einschränkungen|""" +
        """Meldungen|Auswege|Ausstiege|Ziffern|Richtlinien|Signaturen|Ereignisse|Schritte|Konten|Pakete|Geräte|""" +
        """Domains|Verbindungen|Entsperrungen|Punkte)\b""",
)

/** Eine Ressource einer `values*`-Datei: Name, Text (roh) und Datei. */
private data class Ressource(val name: String, val text: String, val datei: String)

/** Alle `<string>` bzw. (mit [plural]) die „other“-Form aller `<plurals>` der Module in [ordner] (`values-en`). */
private fun ressourcen(ordner: String, plural: Boolean): List<Ressource> =
    listOf("ui", "design", "laufzeit", "app").flatMap { m ->
        File("../$m/src/main/res/$ordner").listFiles().orEmpty().filter { it.extension == "xml" }.flatMap { f ->
            val muster = if (plural) PLURALS else STRING
            muster.findAll(f.readText()).map { Ressource(it.groupValues[1], it.groupValues[2], "$m/${f.name}") }
        }
    }

private val STRING = Regex("""<string name="([^"]+)"[^>]*>([^<]*)</string>""")
private val PLURALS = Regex(
    """<plurals name="([^"]+)">.*?<item quantity="other">([^<]*)</item>.*?</plurals>""",
    RegexOption.DOT_MATCHES_ALL,
)

/** Platzhalter `%1$d`, `%2$s`, `%d`, `%1$02d` einer Ressource. */
private val PLATZHALTER = Regex("""%(?:(\d+)\$)?0?\d*([ds])""")

/** Werte für [text]: eine 1 an jeder Stelle (Zahl für `d`, Text für `s`). */
private fun einsen(text: String): Array<Any> {
    val stellen = PLATZHALTER.findAll(text).toList()
    var frei = 0
    val typen = sortedMapOf<Int, String>()
    stellen.forEach { m -> typen[m.groupValues[1].toIntOrNull() ?: ++frei] = m.groupValues[2] }
    return Array((typen.keys.maxOrNull() ?: 0)) { i -> if (typen[i + 1] == "s") "1" else 1 }
}

/**
 * **F-1 (Emulator-Nachtest 4, 24.10.2026): Einzahl bei 1 – für jede Ressource, nicht nur die gemeldeten.** Englische
 * UI-Ressourcen mit fester Mehrzahl („State: 1 apps from unknown sources“) sind jetzt `<plurals>`; dieser Test liest
 * **alle** `values-en` aller Module: kein `%n$d <Wort>s` außerhalb von `<plurals>` (außer mit Einzahl-Ressource `…_1`
 * wie bei [KERNEINZAHL]), und jede Ressource mit einer 1 gerendert ergibt keine Mehrzahl – englisch wie deutsch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class NachtestVierEinzahlTest {
    @Test
    fun `F-1 values-en - keine feste Mehrzahl hinter einem Zahl-Platzhalter ausserhalb von plurals`() {
        val alle = ressourcen("values-en", plural = false)
        assertTrue(alle.size > 500)
        val namen = alle.map { it.name }.toSet()
        val einzahl = KERNEINZAHL.keys.map(Kontext.resources::getResourceEntryName).toSet()
        val reste = alle.flatMap { r ->
            FESTE_MEHRZAHL.findAll(r.text).map { it.groupValues[2] }
                .filter { w -> w.length > 2 && !w.endsWith("ss") && w !in VERBEN }
                .filter { "${r.name}_1" !in namen }
                .map { "${r.datei} ${r.name}: „${r.text}“ ($it)" }.toList()
        }
        assertTrue("${reste.size} feste Mehrzahl ohne <plurals>:\n" + reste.joinToString("\n"), reste.isEmpty())
        // Eine Einzahl-Ressource `…_1` der Kern-Vorlagen wird auch benutzt (KERNEINZAHL), sonst wäre sie nur Zierde.
        val kern = alle.filter { it.datei.endsWith("strings_kernmuster.xml") && "${it.name}_1" in namen }
        assertTrue(kern.size >= 30)
        kern.forEach { assertTrue("${it.name}_1 ohne KERNEINZAHL", it.name in einzahl) }
        // Der Fund des Nachtests wäre rot gewesen.
        assertTrue(FESTE_MEHRZAHL.containsMatchIn("%1\$d apps from unknown sources"))
        assertTrue(FESTE_MEHRZAHL.containsMatchIn("no known trackers (%1\$d apps)"))
    }

    @Test
    fun `F-1 jede Ressource mit einer 1 - englisch und deutsch Einzahl`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val einzahl = KERNEINZAHL.keys.toSet()
        val reste = mutableListOf<String>()
        var geprueft = 0
        val strings = ressourcen("values-en", plural = false)
        val namen = strings.map { it.name }.toSet()
        strings.filter { PLATZHALTER.containsMatchIn(it.text) }.forEach { r ->
            val id = en.getIdentifier(r.name, "string", Kontext.packageName)
            // Modul ohne :ui-Ressourcen, Einzahl über KERNEINZAHL bzw. `…_1`, Zählwörter in eigenen Plural-Teilen.
            val ohneEigeneEinzahl = "${r.name}_1" !in namen && r.name !in ZUSAMMENGESETZT
            if (id == 0 || id in einzahl || !ohneEigeneEinzahl) return@forEach
            val t = en.getString(id, *einsen(r.text))
            geprueft++
            mehrzahlNachEins(t)?.let { reste += "en ${r.name}: „$t“ ($it)" }
        }
        ressourcen("values-en", plural = true).forEach { r ->
            val id = en.getIdentifier(r.name, "plurals", Kontext.packageName)
            assertTrue(r.name, id != 0)
            val werte = einsen(r.text)
            val tEn = en.getQuantityString(id, 1, *werte)
            val tDe = de.getQuantityString(id, 1, *werte)
            geprueft++
            mehrzahlNachEins(tEn)?.let { reste += "en ${r.name}: „$tEn“ ($it)" }
            DEUTSCHE_MEHRZAHL.find(tDe)?.let { reste += "de ${r.name}: „$tDe“ (${it.value})" }
        }
        assertTrue("$geprueft", geprueft > 150)
        assertTrue("${reste.size} Mehrzahl nach 1:\n" + reste.joinToString("\n"), reste.isEmpty())
    }

    @Test
    fun `F-1 gemeldete Stellen - Installer-Herkunft und Tracker-Scan mit einer App, dazu Beispiele der Klasse`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val eine = Grundlinie(
            setOf("de.ble1st.vigil.testapp"),
            setOf("de.ble1st.vigil.testapp"),
            mapOf(
                "de.ble1st.vigil.testapp" to
                    Herkunftsmerkmal(null, gemeldet = setOf(Herkunftsbefund.FREMD)).text,
            ),
            gesetztWandMs = M4Beispiele.T,
        )
        val z = Herkunftsanzeige.installerZustand(eine)
        assertTrue(z.mehrzahl)
        assertEquals(1, z.zahl)
        assertEquals("1 app from unknown sources", en.getQuantityString(z.text, 1, 1))
        assertEquals("1 App fremder Herkunft", de.getQuantityString(z.text, 1, 1))
        assertEquals("2 apps from unknown sources", en.getQuantityString(z.text, 2, 2))
        val q = { r: Resources, id: Int, n: Int, a: Array<Any> -> r.getQuantityString(id, n, *a) }
        assertEquals("no known trackers (1 app)", q(en, R.plurals.w_zustand_tracker_keine, 1, arrayOf(1)))
        assertEquals("keine bekannten Tracker (1 App)", q(de, R.plurals.w_zustand_tracker_keine, 1, arrayOf(1)))
        assertEquals("1 watchdog checked.", q(en, R.plurals.w_geprueft, 1, arrayOf(1)))
        assertEquals("1 alert, 1 unread", q(en, R.plurals.m_anzahl, 1, arrayOf(1, 1)))
        assertEquals("1 Meldung, davon 1 ungelesen", q(de, R.plurals.m_anzahl, 1, arrayOf(1, 1)))
        assertEquals("1 byte", q(en, R.plurals.ex_bytes, 1, arrayOf(1L)))
        assertEquals("intact (1 entry)", q(en, R.plurals.ex_k_intakt, 1, arrayOf(1)))
        assertEquals("intakt (1 Zeile)", q(de, R.plurals.ex_k_intakt, 1, arrayOf(1)))
        assertEquals("2 entries (3 % until truncation)", q(en, R.plurals.ex_offen_wert, 2, arrayOf(2L, 3)))
        assertEquals(
            "Currently set: 1 restriction (until unlock).",
            q(en, R.plurals.au_besitz_gesetzt, 1, arrayOf(1)),
        )
    }

    @Test
    fun `F-1 Rahmen mit zwei Zaehlwoertern - Netzprotokoll und Tracker-Bilanz je Teil Einzahl`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        val q = { r: Resources, id: Int, n: Int, a: Array<Any> -> r.getQuantityString(id, n, *a) }
        assertEquals(
            "1 event in 1 entry (0 KiB)",
            en.getString(
                R.string.np_zahl,
                q(en, R.plurals.np_ereignisse, 1, arrayOf(1)),
                q(en, R.plurals.np_zeilen, 1, arrayOf(1)),
                0,
            ),
        )
        assertEquals(
            "Known trackers in 1 of 1 user app (1 different signature).",
            en.getString(
                R.string.w_tk_bilanz,
                1,
                q(en, R.plurals.w_tk_nutzerapps, 1, arrayOf(1)),
                q(en, R.plurals.w_tk_signaturen, 1, arrayOf(1)),
            ),
        )
        assertEquals(
            "Bekannte Tracker in 2 von 5 Nutzer-Apps (3 verschiedene Signaturen).",
            de.getString(
                R.string.w_tk_bilanz,
                2,
                q(de, R.plurals.w_tk_nutzerapps, 5, arrayOf(5)),
                q(de, R.plurals.w_tk_signaturen, 3, arrayOf(3)),
            ),
        )
    }

    @Test
    fun `F-1 Meldetexte mit Zaehler - englisch Einzahl, deutsch woertlich der Kern-Text`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        listOf(Ereignisart.FEHLVERSUCHE_SCHWELLE to ANZAHL, Ereignisart.OFFLINE_SEIT to MINUTEN).forEach { (art, k) ->
            listOf("1", "5").forEach { n ->
                val e = Ereignis(art, 1, 1, "Q", art.pflicht.associateWith { "x" } + mapOf(k to n))
                val tEn = Meldetextlokal.text(e, { r, a -> en.getString(r, *a) }) { it }
                val tDe = Meldetextlokal.text(e, { r, a -> de.getString(r, *a) }) { it }
                assertEquals("$art $n", Meldetexte.fuer(e).text, tDe)
                assertTrue("„$tEn“", mehrzahlNachEins(tEn) == null && n in tEn)
            }
        }
    }

    private companion object {
        /** `%n$d`/`%n$s` direkt vor einem Wort auf „s“ (kein Etikett „signatures:“). */
        val FESTE_MEHRZAHL = Regex("""%(\d+\$)?[ds] ([A-Za-z][A-Za-z-]*s)\b(?!:)""")

        /** Verben auf „s“ hinter einem Namen („%1$s contains …“, „Line %1$s carries …“) – keine Mehrzahl. */
        val VERBEN = setOf("contains", "carries")

        /** Rahmen, deren Zählwörter in eigenen `<plurals>` stehen („Known trackers in %1$d of %2$s (%3$s)“). */
        val ZUSAMMENGESETZT = setOf("w_tk_bilanz")
    }
}

/**
 * **F-2 (Emulator-Nachtest 4, 24.10.2026, Rückschritt aus 1.0.7): Vorlagen, deren Wert selbst eine „ · “-Liste ist.**
 * „Ereignisse: 75 (Gefahr 4 · Warnung 39 · Hinweis 32)“ blieb englisch deutsch, weil seit E-1 kein Wert über den
 * Trenner reichen durfte. Geschützt wird die **Klasse**: jede Vorlage mit jeder Trenner-Vorlage als Wert an jeder
 * Stelle, und jede Zeile des Wochenberichts, wie `Berichtsformen` sie erzeugt, mit typischen Werten – ohne deutsche
 * Reste.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class NachtestVierTrennerTest {
    private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

    @Test
    fun `F-2 die gemeldete Zeile - Ereignisse mit Stufen englisch`() {
        assertEquals(
            "Events: 75 (danger 4 · warning 39 · notice 32)",
            Berichttexte.zeile("Ereignisse: 75 (Gefahr 4 · Warnung 39 · Hinweis 32)", ::englisch),
        )
        val zeile = "Ereignisse: 75 (Gefahr 4 · Warnung 39 · Hinweis 32)"
        assertEquals("Events: 75 (danger 4 · warning 39 · notice 32)", englisch(zeile))
        // E-1 bleibt: „Paket {}“ schluckt die folgenden Teile nicht.
        assertEquals(
            "Package: com.x · Source: no installer (installed manually)",
            englisch("Paket com.x · Quelle: kein Installer (von Hand installiert)"),
        )
    }

    @Test
    fun `F-2 jede Vorlage mit einer Trenner-Vorlage als Wert - kein deutsches Bruchstueck bleibt`() {
        val muster = Kernuebersetzung.muster
        val trenner = muster.filter { it.mitTrenner }
        assertTrue(trenner.size >= 2)
        fun fuellen(v: String, werte: List<String>): String {
            var i = 0
            return Regex("\\{\\}").replace(v) { Regex.escapeReplacement(werte[i++]) }
        }

        // Deutsche Bruchstücke einer Vorlage, die ihre englische Fassung nicht enthält („Gefahr“, „Ereignisse:“).
        fun bruchstuecke(m: Kernuebersetzung.Muster): List<String> {
            val en = Kontext.getString(m.res, *Array(m.stellen) { "W" })
            return m.vorlage.split("{}").map { it.trim(' ', '(', ')', ':', '·', '–', ',', ';') }
                .filter { s -> s.length > 2 && s.any(Char::isLetter) && s !in en }
        }

        // Wie in den echten Zeilen steht die Liste am Ende oder in Klammern („Ereignisse: {} ({})“); vor „: “ oder
        // einem weiteren Wert ist die Grenze zweier Werte ohnehin mehrdeutig (auch ohne Trenner).
        fun geschlossen(m: Kernuebersetzung.Muster, stelle: Int): Boolean =
            m.vorlage.split("{}")[stelle + 1].let { it.isEmpty() || it.startsWith(")") }
        val reste = muster.filter { it.stellen > 0 }.flatMap { a ->
            (0 until a.stellen).filter { geschlossen(a, it) }.flatMap { stelle ->
                trenner.mapNotNull { b ->
                    val innen = fuellen(b.vorlage, List(b.stellen) { "W$it" })
                    val text = fuellen(a.vorlage, List(a.stellen) { if (it == stelle) innen else "V$it" })
                    val en = englisch(text)
                    (bruchstuecke(a) + bruchstuecke(b)).firstOrNull { it in en }?.let { "„$en“ ⇐ „$text“ ($it)" }
                }
            }
        }.distinct()
        assertTrue("${reste.size} deutsche Bruchstücke:\n" + reste.joinToString("\n"), reste.isEmpty())
    }

    @Test
    fun `F-2 Wochenbericht - jede erzeugte Zeile englisch ohne deutsche Reste, typische Werte`() {
        val varianten = listOf(
            bericht(gefahren = 4, kette = Kettenbefund.Intakt(181), exportTage = 1, kiosk = true, ausfall = true),
            bericht(
                gefahren = 0,
                kette = Kettenbefund.Bruch(7, "Hash"),
                exportTage = null,
                kiosk = false,
                ausfall = false,
            ),
            bericht(gefahren = 1, kette = Kettenbefund.Abbruch(3, "x"), exportTage = 45, kiosk = null, ausfall = false),
            bericht(gefahren = 0, kette = Kettenbefund.Unpruefbar("x"), exportTage = 0, kiosk = false, ausfall = false),
        )
        val zeilen = varianten.flatMap { b ->
            val f = Berichtsformen.aus(b, vonHand = false)
            listOf(f.kopfzeile to englisch(f.kopfzeile)) + f.abschnitte.flatMap { a ->
                listOf(a.titel to englisch(a.titel)) + a.zeilen.map { it to Berichttexte.zeile(it, ::englisch) }
            }
        }.distinct()
        assertTrue(zeilen.size > 40)
        val reste = zeilen.filter { STRENG.containsMatchIn(it.second) }.map { "„${it.second}“ ⇐ „${it.first}“" }
        assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
        val text = zeilen.map { it.second }
        assertTrue(text.toString(), "Events: 75 (danger 4 · warning 39 · notice 32)" in text)
        assertTrue(text.toString(), text.any { it.startsWith("Kiosk") && " · " in it })
    }

    private fun bericht(gefahren: Int, kette: Kettenbefund, exportTage: Long?, kiosk: Boolean?, ausfall: Boolean) =
        Wochenbericht(
            vonWandMs = 0,
            bisWandMs = 7 * TAG,
            zeilen = 181,
            jeTyp = mapOf("EREIGNIS" to 75),
            jeArt = mapOf(
                Ereignisart.SOLL_ABWEICHUNG to 39,
                Ereignisart.APP_AUFFAELLIG to 4 + gefahren,
                Ereignisart.ADB_AN to 32 - gefahren,
            ),
            jeStufe = mapOf(Meldestufe.GEFAHR to gefahren, Meldestufe.WARNUNG to 39, Meldestufe.HINWEIS to 32),
            unlesbar = 1,
            zusammengefasst = 3,
            hinweise = HINWEISE,
            exportAlterTage = exportTage,
            ausfaelle = listOfNotNull(
                Waechterbefund(
                    Waechter.BOOT_INTEGRITAET.titel, Befundart.AUSFALL,
                    "Boot-Integrität nicht attestierbar (Kette nicht attestiert, Zertifikate gültig)", 1, 1,
                ).takeIf { ausfall },
            ),
            zustaende = listOf(
                Waechterbefund(
                    Waechter.APP_PRUEFUNG.titel,
                    Befundart.ZUSTAND,
                    "Grundlinie gesetzt: 0 Dritt-Apps, davon 0 auffällig",
                    1,
                    1,
                ),
            ),
            kette = kette,
            gezaehlt = mapOf(
                Ereignisart.BILDSCHIRM_AUS to 12L,
                Ereignisart.ENTSPERRT to 9L,
                Ereignisart.GESTARTET to 1L,
            ),
            exportZeile = Exportlage(exportTage?.let { 7 * TAG - it * TAG }, 7 * TAG, 900, 1000)
                .let(Exporterinnerung::text),
            entprellt = mapOf(Ereignisart.APP_AUFFAELLIG to 3L),
            artTitel = ARTTITEL,
            ausfaelleWoche = if (ausfall) 1 else 0,
            sicherheit = 2,
            aenderungen = 5,
            kioskEin = 1,
            kioskAus = 1,
            stufe = "Festung", // J-3 (1.1.2): Anzeigename der Stufe wie `Berichtdienst`
            kioskAktiv = kiosk,
        )

    private companion object {
        const val TAG = 24L * 60 * 60 * 1000

        /** Hinweise der Woche wie im Emulator-Bericht (mit und ohne „(Zustand)“). */
        val HINWEISE = listOf(
            Hinweisgruppe("Boot-Abgleich (Zustand)", "nach Neustart: 11 Schritte, davon 0 gescheitert", 3),
            Hinweisgruppe(Waechter.INSTALLER_HERKUNFT.titel, "Vigil-Testapp", 2),
            Hinweisgruppe(
                Waechter.TRACKER_SCAN.titel,
                "Tracker-Scan: 0 Apps mit Trackern (0 Signaturen) von 1 Nutzer-Apps",
                1,
            ),
        )

        /** Melder-Titel je Art, wie `Wochenberichte.erstellen` sie sammelt. */
        val ARTTITEL = listOf(
            Ereignisart.SOLL_ABWEICHUNG,
            Ereignisart.APP_AUFFAELLIG,
            Ereignisart.ADB_AN,
        ).associateWith {
            val n = it.pflicht.associateWith { "x" } + mapOf(NAME to "Vigil-Testapp")
            Meldetexte.fuer(Ereignis(it, 1, 1, "Q", n)).titel
        }

        /** Deutsche Wörter der Wochenbericht-Vorlagen (strenger als die allgemeine Wortliste). */
        val STRENG = Regex(
            "[äöüßÄÖÜ]|\\b(Ereignisse|Gefahr|Gefahren|Warnung|Hinweis|Hinweise|Protokollzeilen|Zeilen|Stufe|" +
                "Änderungen|Vorgänge|Sicherheitszeilen|beendet|gestartet|Letzter|Ausfälle|Ausfall|offen|Jetzt|" +
                "Entprellt|Bildschirm|Entsperrt|Gerät|Woche|Tagen|Tage|nie|intakt|Abbruch|GEBROCHEN|Grundlinie|" +
                "davon|Schritte|gescheitert|nach|nicht|und|oder|keine|kein|Einträge|Zustand|Wächter|zusammengefasst|" +
                "Unlesbare|Nichts|gezählt)\\b",
        )
    }
}

/**
 * **F-3 (Emulator-Nachtest 4, 24.10.2026): ein Etikett im Detail der Benachrichtigung.** Die Zeile trägt schon
 * „Detail: …“; die Einzelheiten ([DETAIL]) stehen deshalb ohne eigenes „Details:“ (vorher „Detail: Details: …“ bzw.
 * „Detail: Log tag: … · Details: …“). Deutsch ist das Detail wörtlich der Kern-Text (ohne „Einzelheiten:“).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class NachtestVierDetailTest {
    @Test
    fun `F-3 Detail ohne doppeltes Etikett - Konto, USB, Sicherheitsprotokoll, App, jede Meldungsart`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)

        // Pflichtfelder mit einem Wert, der in keinem Detail vorkommt (sonst ordnet das Detail ihn als Feld zu).
        fun detail(r: Resources, art: Ereignisart, n: Map<String, String>) = Benachrichtigungstexte.meldung(
            r,
            Ereignis(art, 1, 1, "Q", art.pflicht.associateWith { "~" } + n),
        ).detail
        val konto = mapOf("richtung" to "hinzu", NAME to "com.google", DETAIL to "com.google (571b601e8db18e80)")
        assertEquals("com.google (571b601e8db18e80)", detail(en, Ereignisart.KONTO_GEAENDERT, konto))
        assertEquals(
            "USB data connection while the device is locked (no trusted accessory connected)",
            detail(
                en,
                Ereignisart.USB_BEI_SPERRE,
                mapOf(DETAIL to "USB-Datenverbindung bei gesperrtem Gerät (kein vertrautes Zubehör verbunden)"),
            ),
        )
        val sp = mapOf(TAG to "USER_RESTRICTION_REMOVED", DETAIL to "Verwaltung: com.admin")
        val spEn = detail(en, Ereignisart.SICHERHEITSPROTOKOLL, sp).orEmpty()
        assertTrue(spEn, spEn.endsWith(" · Administrator: com.admin") && spEn.indexOf(':') < spEn.indexOf(" · "))
        val app = mapOf(PAKET to "com.x", DETAIL to "Quelle: kein Installer (von Hand installiert)")
        assertEquals(
            "Package: com.x · Source: no installer (installed manually)",
            detail(en, Ereignisart.APP_AUFFAELLIG, app),
        )
        assertEquals(
            "Paket com.x · Quelle: kein Installer (von Hand installiert)",
            detail(de, Ereignisart.APP_AUFFAELLIG, app),
        )
        val etikettEn = en.getString(R.string.m_feld_detail)
        val etikettDe = de.getString(R.string.m_feld_detail)
        Ereignisart.entries.forEach { art ->
            val n = mapOf(PAKET to "com.x", TAG to "TAG_X", DETAIL to "Wert")
            listOf(en to etikettEn, de to etikettDe).forEach { (r, etikett) ->
                val d = detail(r, art, n).orEmpty()
                assertTrue("$art „$d“", "$etikett:" !in d)
            }
        }
    }
}
