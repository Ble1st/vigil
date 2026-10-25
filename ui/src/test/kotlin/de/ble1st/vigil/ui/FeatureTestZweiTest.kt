package de.ble1st.vigil.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.kern.bericht.Berichtsformen
import de.ble1st.vigil.kern.bericht.Hinweisgruppe
import de.ble1st.vigil.kern.bericht.Wochenbericht
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisnamen
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.protokoll.Berichttexte
import de.ble1st.vigil.ui.waechter.Reaktionstexte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

private fun ressourcen(sprache: Locale): Resources =
    Kontext.createConfigurationContext(Configuration(Kontext.resources.configuration).apply { setLocale(sprache) })
        .resources

/** Englische Anzeige eines deutschen Kern-Texts (wie `kernText` in englischer Oberfläche). */
private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

/** J-3: Muster eines rohen Enum-Namens. */
private val ROH = Regex("[A-Z]{2,}_[A-Z_]+")

/** J-3: die rohen Namen, die nie in einer Wochenbericht-Zeile stehen dürfen (Arten und Stufen, auch ohne „_“). */
private val NAMEN: List<Regex> = (Ereignisart.entries.map { it.name } + Stufe.entries.map { it.name })
    .map { Regex("\\b$it\\b") }

/** Die beiden Sicherheitsprotokoll-Titel aus dem Befund J-2 (Feature-Test 2). */
private const val ADB = "Sicherheitsprotokoll: ADB-Shell genutzt (erster Zugriff seit dem Gerätestart)"
private const val SPERRE = "Sicherheitsprotokoll: Displaysperre entfernt (Komplexität 0)"
private const val ADB_EN = "Security log: ADB shell used (first access since device start)"
private const val SPERRE_EN = "Security log: Screen lock removed (complexity 0)"

/**
 * **J-2 und J-3 (Feature-Test 2, 1.1.2): Wochenbericht ohne Mischsprache und ohne rohe Namen.**
 *
 * J-2: der englische Bericht zeigte „Entprellt (Sicherheitsprotokoll: ADB-Shell genutzt …; Security log:
 * Displaysperre entfernt …): 16“ – auf den Sammeltitel („Titel; Titel“, B-7) passte die Vorlage „Entprellt ({})“ nicht
 * mehr. Jetzt wird jeder Einzeltitel übersetzt, in allen Abschnitten. J-3: der deutsche Bericht zeigte „Entprellt
 * (UHR_VERSTELLT): 4“ – jede Ereignisart hat jetzt einen deutschen Anzeigenamen (`Ereignisnamen`, wörtlich die
 * deutsche Ressource `ea_*`) samt englischer Übersetzung; der Schutztest geht über alle Arten und beide Sprachen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class FeatureTestZweiTest {
    /** Die Zeilen eines gespeicherten Berichts mit Abschnitt (deutsch, wie gespeichert). */
    private fun zeilen(b: Wochenbericht): List<Pair<String, String>> =
        Berichtsformen.aus(b, vonHand = true).abschnitte.flatMap { a -> a.zeilen.map { a.titel to it } }

    private fun bericht(
        jeArt: Map<Ereignisart, Int> = emptyMap(),
        artTitel: Map<Ereignisart, String> = emptyMap(),
        entprellt: Map<Ereignisart, Long> = emptyMap(),
        gezaehlt: Map<Ereignisart, Long> = emptyMap(),
        hinweise: List<Hinweisgruppe> = emptyList(),
    ) = Wochenbericht(
        vonWandMs = 0, bisWandMs = 7 * 86_400_000L, zeilen = 181, jeTyp = mapOf("EREIGNIS" to jeArt.values.sum()),
        jeArt = jeArt, jeStufe = mapOf(Meldestufe.WARNUNG to jeArt.values.sum()), unlesbar = 0, zusammengefasst = 0,
        hinweise = hinweise, exportAlterTage = 1, ausfaelle = emptyList(), zustaende = emptyList(),
        kette = Kettenbefund.Intakt(181), gezaehlt = gezaehlt, entprellt = entprellt, artTitel = artTitel,
        stufe = Stufe.FESTUNG.anzeigename,
    )

    @Test
    fun `J-2 Entprellt mit Sammeltitel - jeder Einzeltitel englisch, deutsch unveraendert`() {
        val sammel = "$ADB; $SPERRE"
        val b = bericht(
            jeArt = mapOf(Ereignisart.SICHERHEITSPROTOKOLL to 8),
            artTitel = mapOf(Ereignisart.SICHERHEITSPROTOKOLL to sammel),
            entprellt = mapOf(Ereignisart.SICHERHEITSPROTOKOLL to 16L),
        )
        val z = zeilen(b)
        val entprellt = z.single { it.second.startsWith("Entprellt") }
        assertEquals("Entprellt ($sammel): 16", entprellt.second)
        assertEquals(
            "Debounced ($ADB_EN; $SPERRE_EN): 16",
            Berichttexte.zeile(entprellt.second, entprellt.first, ::englisch),
        )
        assertEquals(entprellt.second, Berichttexte.zeile(entprellt.second, entprellt.first) { it })
        // „Ereignisse der Woche“ mit demselben Sammeltitel (B-7) bleibt richtig.
        val ereignisse = z.single { it.second.startsWith(sammel) }
        assertEquals("$ADB_EN; $SPERRE_EN: 8", Berichttexte.zeile(ereignisse.second, ereignisse.first, ::englisch))
        // „Hinweise der Woche“: ein Hinweis mit Sammeltitel – je Titel übersetzt (Quelle vorn, Anzahl hinten).
        val h = bericht(hinweise = listOf(Hinweisgruppe(Waechter.SICHERHEITSPROTOKOLL.titel, sammel, 2)))
        val hinweis = zeilen(h).single { it.first == Berichtsformen.HINWEISE }
        assertEquals("$sammel (2×)", hinweis.second)
        assertEquals("$ADB_EN; $SPERRE_EN (2×)", Berichttexte.zeile(hinweis.second, hinweis.first, ::englisch))
    }

    /**
     * **Schutztest J-2/J-3:** jede Ereignisart in jedem Abschnitt – mit Sammeltitel aus echten Meldetiteln (wo die Art
     * verschiedene kennt), mit einem Titel, ohne Zeile der Woche (Anzeigename) –, nur gezählt, entprellt, als Hinweis;
     * in beiden Sprachen kein roher Name, englisch kein deutscher Rahmen und kein deutscher Sammeltitel-Rest.
     */
    @Test
    fun `Schutztest - jede Art, jeder Abschnitt, beide Sprachen ohne rohen Namen, englisch ohne Rest`() {
        val titel = (Erzeugerproben.alle() + Nutzlastproben.alle())
            .groupBy { it.art }
            .mapValues { (_, es) -> es.mapNotNull { runCatching { Meldetexte.fuer(it).titel }.getOrNull() }.distinct() }
        val mitZeile = Ereignisart.entries.filterIndexed { i, _ -> i % 3 != 0 }
        val artTitel = mitZeile.associateWith { a ->
            titel[a].orEmpty().takeIf { it.size > 1 }?.sorted()?.take(3)?.joinToString("; ")
                ?: titel[a]?.firstOrNull() ?: Ereignisnamen.von(a)
        }
        val alle = Ereignisart.entries.associateWith { 2L }
        val hinweise = Ereignisart.entries.map { a ->
            Hinweisgruppe(Waechter.SOLL_ABGLEICH.titel, artTitel[a] ?: Ereignisnamen.von(a), 2)
        }
        val b = bericht(mitZeile.associateWith { 1 }, artTitel, alle, alle, hinweise)
        val z = zeilen(b)
        assertTrue(z.size > 3 * Ereignisart.entries.size)
        val sammeltitel = artTitel.values.filter { "; " in it }
        assertTrue("keine Art mit Sammeltitel – der Test prüfte J-2 nicht", sammeltitel.size >= 3)
        z.forEach { (abschnitt, zeile) ->
            listOf(zeile, Berichttexte.zeile(zeile, abschnitt) { it }, Berichttexte.zeile(zeile, abschnitt, ::englisch))
                .forEach { t ->
                    assertFalse("roh: $t", ROH.containsMatchIn(t))
                    NAMEN.forEach { n -> assertFalse("roh ${n.pattern}: $t", n.containsMatchIn(t)) }
                }
            val en = Berichttexte.zeile(zeile, abschnitt, ::englisch)
            listOf("Entprellt", "Sicherheitsprotokoll", "Nur gezählt", "Stufe:", "Festung").forEach { w ->
                assertFalse("deutsch „$w“: $en (aus $zeile)", w in en)
            }
            if (zeile.startsWith("Entprellt")) assertTrue(en, en.startsWith("Debounced ("))
        }
        // Jeder Einzeltitel eines Sammeltitels ist englisch (Ereignisse, Entprellt) – kein Teil bleibt wörtlich.
        z.filter { (_, zeile) -> sammeltitel.any { it in zeile } }.forEach { (abschnitt, zeile) ->
            val en = Berichttexte.zeile(zeile, abschnitt, ::englisch)
            sammeltitel.first { it in zeile }.split("; ").forEach { teil ->
                assertFalse("Teil „$teil“ deutsch in $en", teil in en && englisch(teil) != teil)
            }
        }
    }

    /** J-3: jede Art hat einen eigenen deutschen Anzeigenamen = deutsche Ressource; Stufen und Kiosk-Strengen auch. */
    @Test
    fun `J-3 Anzeigenamen - gleich der deutschen Ressource, englisch uebersetzt, ohne Rueckfall`() {
        val de = ressourcen(Locale.GERMAN)
        val en = ressourcen(Locale.ENGLISH)
        Ereignisart.entries.forEach { a ->
            val name = Ereignisnamen.von(a)
            assertEquals(a.name, de.getString(Reaktionstexte.art(a)), name)
            assertFalse(a.name, ROH.containsMatchIn(name) || name == a.name)
            val e = englisch(name)
            val gleich = de.getString(Reaktionstexte.art(a)) == en.getString(Reaktionstexte.art(a))
            assertTrue("$name → $e", e != name || gleich)
        }
        assertEquals(Ereignisart.entries.size, Ereignisart.entries.map(Ereignisnamen::von).toSet().size)
        assertEquals("Fortress", englisch(Stufe.FESTUNG.anzeigename))
        assertEquals("Everyday", englisch(Stufe.ALLTAG.anzeigename))
        assertEquals("Strict", englisch(KioskStrenge.STRENG.anzeigename))
        assertEquals("Quick", englisch(KioskStrenge.SCHNELL.anzeigename))
        val (alt, neu) = KioskStrenge.STANDARD.anzeigename to KioskStrenge.STRENG.anzeigename
        val kachel = "Kiosk: Strenge der Kachel $alt → $neu"
        assertEquals("Kiosk: tile strictness Standard → Strict", englisch(kachel))
        // Boot-Spur: der Grund einer Neustart-Reaktion nennt die Art mit Namen (beide Sprachen lesbar).
        val name = Ereignisnamen.von(Ereignisart.FEHLVERSUCHE_SCHWELLE)
        assertEquals("reaction Failed attempts above the threshold", englisch("Reaktion $name"))
    }

    /** J-3: gespeicherte Berichte bis 1.1.1 mit rohen Namen werden in beiden Sprachen mit Anzeigenamen gezeigt. */
    @Test
    fun `J-3 gespeicherte Altform - rohe Namen in beiden Sprachen umgeschrieben`() {
        val g = Berichtsformen.GEZAEHLT
        assertEquals("Entprellt (Uhr verstellt): 4", Berichttexte.zeile("Entprellt (UHR_VERSTELLT): 4", g) { it })
        assertEquals("Debounced (Clock changed): 4", Berichttexte.zeile("Entprellt (UHR_VERSTELLT): 4", g, ::englisch))
        assertEquals("Entprellt (Gerät offline): 4", Berichttexte.zeile("Entprellt (OFFLINE_SEIT): 4", g) { it })
        assertEquals("Entprellt (Bildschirm aus): 12", Berichttexte.zeile("Entprellt (BILDSCHIRM_AUS): 12", g) { it })
        assertEquals("Entprellt (Gerät entsperrt): 35", Berichttexte.zeile("Entprellt (ENTSPERRT): 35", g) { it })
        assertEquals("Debounced (Device unlocked): 35", Berichttexte.zeile("Entprellt (ENTSPERRT): 35", g, ::englisch))
        val p = Berichtsformen.PROTOKOLL
        assertEquals("Stufe: Festung", Berichttexte.zeile("Stufe: FESTUNG", p) { it })
        assertEquals("Level: Fortress", Berichttexte.zeile("Stufe: FESTUNG", p, ::englisch))
        assertEquals("Level: Everyday", Berichttexte.zeile("Stufe: Alltag", p, ::englisch))
    }
}
