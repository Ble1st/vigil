package de.ble1st.vigil.kern.vektoren

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.PinNachweis
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.ReaktionsWelt
import de.ble1st.vigil.testing.WardenVektoren
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import java.io.File

/**
 * Eigene Vigil-Vektoren (alle `.json` in `kern/src/test/resources/vektoren-vigil/`, Format `vigil-testvektoren`
 * v1, Aufbau
 * wie die Warden-Vektoren, Konzept §5d). Funktionen:
 * * `GATE` – Prüfstelle wie Warden (Anfrage + Fakten → Urteil), zusätzlich Anfrageart `ABGLEICH` (E-24);
 * * `PFAD` – der Änderungspfad mit Soll, Gerät, Fakten, Auftrag, Nachweis, fremdem Dienst und Selbsttest-Stand;
 * * `REAKTION` – Ereignis + Belegung + Lage → Laufzeitwirkungen, Meldungen, Änderungen (nie Lockerung).
 * Fakten in `PFAD`/`REAKTION`/`GATE` sind Abweichungen von [BASIS]; `"@ALLTAG"`/`"@FESTUNG"` stehen für die IDs
 * der Stufe.
 */
class VigilVektorenTest {
    private val ordner = File(checkNotNull(javaClass.getResource("/vektoren-vigil")).toURI())
    private val json = Json { isLenient = false }

    private val faelle: List<Pair<String, JsonObject>> =
        ordner.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }.flatMap { d ->
            val wurzel = json.parseToJsonElement(d.readText()).jsonObject
            check(wurzel.text("format") == "vigil-testvektoren" && wurzel.getValue("version").jsonPrimitive.int == 1)
            wurzel.getValue("faelle").jsonArray.map { d.name to it.jsonObject }
        }

    @TestFactory
    fun `jeder Vigil-Vektor ergibt das erwartete Verhalten`(): List<DynamicTest> = faelle.map { (datei, f) ->
        DynamicTest.dynamicTest("$datei: ${f.text("name")}") {
            when (val funktion = f.text("funktion")) {
                "GATE" -> gate(f)
                "PFAD" -> pfad(f)
                "REAKTION" -> reaktion(f)
                else -> error("Funktion $funktion unbekannt")
            }
        }
    }

    @Test
    fun `Umfang - Dateien, Faelle und Pflichtthemen`() {
        assertEquals(DATEIEN, faelle.map { it.first }.toSortedSet())
        assertEquals(FAELLE, faelle.size)
        assertEquals(faelle.size, faelle.map { it.second.text("name") }.toSet().size, "Namen eindeutig")
        assertEquals(setOf("GATE", "PFAD", "REAKTION"), faelle.map { it.second.text("funktion") }.toSet())
    }

    private fun gate(f: JsonObject) {
        val e = f.obj("eingabe")
        val fakten = fakten(e.obj("fakten"), emptySet())!!
        val erwartet = WardenVektoren.urteil(f.obj("erwartet").obj("wert"))
        assertEquals(erwartet, Pruefstelle.bewerten(WardenVektoren.anfrage(e.obj("anfrage")), fakten))
    }

    private fun pfad(f: JsonObject) {
        val e = f.obj("eingabe")
        val soll = soll(e.obj("soll"))
        val geraetAn = ids(e.getValue("geraetAn").jsonArray)
        val w = PfadWelt(soll, geraetAn, fakten = fakten(e["fakten"], geraetAn))
        w.selbsttestBestanden = e.getValue("selbsttest").jsonPrimitive.boolean
        val auftrag = auftrag(e.obj("auftrag"))
        val n = nachweis(w, auftrag, e.text("nachweis"), e.getValue("fremderDienst").jsonPrimitive.boolean)
        val freigabe = if (e.getValue("bestaetigt").jsonPrimitive.boolean) PfadWelt.allesBestaetigt(n) else Freigabe(n)
        pruefePfad(f.obj("erwartet"), w, w.ausfuehren(auftrag, freigabe))
        f["erwartetNochmal"]?.jsonObject?.let { nochmal ->
            // Gleicher Ausgangszustand, gleiche Freigabe: das Token ist verbraucht.
            w.speicher.soll = soll
            w.geraet.zustand.clear()
            geraetAn.forEach { w.geraet.zustand[it] = true }
            w.geraet.aufrufe.clear()
            pruefePfad(nochmal, w, w.ausfuehren(auftrag, freigabe))
        }
    }

    private fun pruefePfad(erwartet: JsonObject, w: PfadWelt, e: Ergebnis) {
        assertEquals(erwartet.text("ergebnis"), ergebnisName(e), "$e")
        erwartet["codes"]?.let { c ->
            assertEquals(c.jsonArray.map { it.jsonPrimitive.content }, codes(e).map { it.name })
        }
        erwartet["gesetzt"]?.let { g ->
            assertEquals(paare(g.jsonArray), w.geraet.aufrufe)
        }
        erwartet["sollIds"]?.let { assertEquals(ids(it.jsonArray), w.speicher.soll.ids) }
        erwartet["einfuehrungOffen"]?.let { assertEquals(it.jsonPrimitive.boolean, w.speicher.soll.einfuehrungOffen) }
    }

    private fun reaktion(f: JsonObject) {
        val e = f.obj("eingabe")
        val soll = soll(e.obj("soll"))
        val geraetAn = ids(e.getValue("geraetAn").jsonArray)
        val w = ReaktionsWelt(soll, geraetAn)
        w.pfad.fakten = fakten(e.obj("fakten"), geraetAn)
        val lage = e.obj("lage")
        w.zustand.afu = lage.getValue("afu").jsonPrimitive.boolean
        w.zustand.anruf = lage.getValue("anruf").jsonPrimitive.booleanOrNull
        w.zustand.boot = lage.getValue("boot").jsonPrimitive.long
        val ev = e.obj("ereignis")
        val art = Ereignisart.valueOf(ev.text("art"))
        val nutzlast = ev["nutzlast"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }
            ?: ReaktionsWelt.standardNutzlast(art)
        val ereignis = w.ereignis(art, nutzlast).let { x ->
            ev["stufe"]?.let { x.copy(stufe = Meldestufe.valueOf(it.jsonPrimitive.content)) } ?: x
        }
        (e["belegung"] as? JsonArray)?.let { b ->
            val r = b.map { it.jsonObject }.map { o ->
                Reaktion(Aktion.valueOf(o.text("aktion")), o["id"]?.let { KatalogId(it.jsonPrimitive.content) })
            }
            w.pfad.reaktionsSpeicher.belegung = Belegung().mit(art, r.toSet())
        }
        val vorher = w.pfad.speicher.soll.ids
        w.reaktionen.reagieren(ereignis, gefaltet = false)
        val erwartet = f.obj("erwartet")
        assertEquals(erwartet.getValue("aufrufe").jsonArray.map { it.jsonPrimitive.content }, w.laufzeit.aufrufe)
        erwartet["gesetzt"]?.let { g ->
            assertEquals(paare(g.jsonArray), w.pfad.geraet.aufrufe)
        }
        erwartet["gemeldet"]?.let { g ->
            assertEquals(g.jsonArray.map { it.jsonPrimitive.content }, w.melder.meldungen.map { it.second.name })
        }
        if (erwartet.getValue("keineLockerung").jsonPrimitive.boolean) {
            assertTrue(w.pfad.geraet.aufrufe.none { !it.second }) { "Aus-Setzen: ${w.pfad.geraet.aufrufe}" }
            assertTrue(w.pfad.speicher.soll.ids.containsAll(vorher)) { "Soll gelockert" }
        }
    }

    /** Nachweis laut Vektor; `GEBUNDEN*` an den Auftrag, Umfang = vom Pfad verlangte IDs (Trockenlauf). */
    private fun nachweis(w: PfadWelt, auftrag: Auftrag, art: String, fremd: Boolean): PinNachweis? {
        w.fremderDienst = false
        // Trockenlauf nur für gebundene Nachweise: er darf nichts ausführen (sonst wäre der Vektor falsch gebaut).
        val benoetigt = if (art.startsWith("GEBUNDEN")) {
            val e = w.ausfuehren(auftrag)
            check(e is Ergebnis.BrauchtFrischePin) { "Trockenlauf ohne Nachweis: $e" }
            w.protokoll.zeilen.clear()
            e.ids
        } else {
            emptySet()
        }
        val anderer = Auftrag.Einzeln(KatalogId("bluetooth_sharing"), false, Herkunft.OBERFLAECHE)
        val n = when (art) {
            "KEINER" -> null
            "GUELTIG", "UNGEBUNDEN" -> w.nachweis(Katalog.ids)
            "GEBUNDEN" -> {
                w.fremderDienst = fremd
                w.nachweis(benoetigt, auftrag)
            }
            "GEBUNDEN_ANDERER" -> {
                w.fremderDienst = fremd
                w.nachweis(benoetigt, anderer)
            }
            "GEBUNDEN_GROSS" -> {
                w.fremderDienst = fremd
                w.nachweis(Katalog.ids, auftrag)
            }
            else -> error("Nachweis $art unbekannt")
        }
        w.fremderDienst = fremd
        return n
    }

    private fun auftrag(a: JsonObject): Auftrag = when (val art = a.text("art")) {
        "EINZELN" -> Auftrag.Einzeln(KatalogId(a.text("id")), a.getValue("an").jsonPrimitive.boolean, herkunft(a))
        "WAHL" -> Auftrag.Wahl(Richtlinienwahl(Stufe.valueOf(a.text("stufe"))), herkunft(a))
        "ABGLEICH" -> Auftrag.Abgleich(ids(a.getValue("ids").jsonArray))
        "UEBERNAHME" -> Auftrag.Uebernahme
        else -> error("Auftragsart $art unbekannt")
    }

    private fun herkunft(a: JsonObject) = Herkunft.valueOf(a.text("herkunft"))

    /** `[[id, an], …]` → Setz-Aufrufe. */
    private fun paare(a: JsonArray): List<Pair<KatalogId, Boolean>> =
        a.map { p -> KatalogId(p.jsonArray[0].jsonPrimitive.content) to p.jsonArray[1].jsonPrimitive.boolean }

    private fun soll(s: JsonObject): Soll {
        val stufe = (s["stufe"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.let(Stufe::valueOf)
        val wahl = Richtlinienwahl(stufe, ein = ids(s.getValue("ein").jsonArray))
        val offen = s["einfuehrungOffen"]?.jsonPrimitive?.boolean ?: false
        return Soll(wahl, Profile.wirksam(wahl, 1), einfuehrungOffen = offen)
    }

    /** Basis-Fakten mit Abweichungen; `katalogAktiv` ist ohne Angabe der Gerätezustand; `null` = unlesbar. */
    private fun fakten(abweichung: Any?, geraetAn: Set<KatalogId>): Fakten? {
        if (abweichung == null || abweichung is JsonNull) return null
        val basis = json.parseToJsonElement(BASIS).jsonObject +
            ("katalogAktiv" to JsonArray(geraetAn.map { JsonPrimitive(it.wert) }))
        return WardenVektoren.fakten(JsonObject(basis + (abweichung as JsonObject)))
    }

    private fun ids(a: JsonArray): Set<KatalogId> = a.flatMapTo(sortedSetOf()) { e ->
        when (val w = e.jsonPrimitive.content) {
            "@ALLTAG" -> Profile.ALLTAG
            "@FESTUNG" -> Profile.FESTUNG
            else -> setOf(KatalogId(w))
        }
    }

    private fun ergebnisName(e: Ergebnis): String = when (e) {
        is Ergebnis.Ausgefuehrt -> "AUSGEFUEHRT"
        is Ergebnis.Verweigert -> "VERWEIGERT"
        is Ergebnis.BrauchtFrischePin -> "BRAUCHT_FRISCHE_PIN"
        is Ergebnis.BrauchtBestaetigung -> "BRAUCHT_BESTAETIGUNG"
        is Ergebnis.Abgebrochen -> "ABGEBROCHEN"
    }

    private fun codes(e: Ergebnis) = when (e) {
        is Ergebnis.Verweigert -> e.codes
        is Ergebnis.BrauchtBestaetigung -> e.urteil.codes
        else -> emptyList()
    }

    private fun JsonObject.text(feld: String): String = getValue(feld).jsonPrimitive.content

    private fun JsonObject.obj(feld: String): JsonObject = getValue(feld).jsonObject

    private companion object {
        const val FAELLE = 38
        val DATEIEN = sortedSetOf(
            "abgleich.json", "einmaltoken.json", "kachel.json", "reaktion.json", "selbsttest.json", "uebernahme.json",
        )

        /** Wie `Beispiele.fakten()`: alle lesbar, PIN + Codes, frischer Export, Gboard, Mobilfunkweg. */
        const val BASIS = """{"kioskEigene":[],"codesUebrig":3,"letzterExportWandMs":1799913600000,
            "jetztWandMs":1800000000000,"pinGesetzt":true,"pinSpeicherLesbar":true,"biometrieKlasse3":false,
            "displaysperre":true,"aktiveIme":"com.google.android.inputmethod.latin",
            "imeAllowlist":["com.google.android.inputmethod.latin"],"launcher":"com.sec.android.app.launcher",
            "dialer":"com.samsung.android.dialer","eigenesPaket":"de.ble1st.vigil",
            "installer":"com.google.android.packageinstaller","notrufBestaetigt":false,"apm":null,
            "komplexitaetNeueSperre":true,"notfallPakete":["com.android.emergency"],
            "systemImes":["com.google.android.inputmethod.latin"],"mobileDatenAn":true,"flugmodusAn":false,
            "simBereit":true,"notfallRechteFehlen":[]}"""
    }
}
