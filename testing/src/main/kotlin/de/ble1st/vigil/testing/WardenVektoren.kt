package de.ble1st.vigil.testing

import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Urteil
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** Ein anwendbarer Warden-Fall, auf Vigil abgebildet. */
data class Vektor(val datei: String, val name: String, val anfrage: Anfrage, val fakten: Fakten, val erwartet: Urteil)

/** Ein Warden-Fall, den Vigil bewusst nicht prüft, mit Begründung. */
data class Ausschluss(val datei: String, val name: String, val grund: String)

data class Vektorsatz(val anwendbar: List<Vektor>, val ausgeschlossen: List<Ausschluss>) {
    val gesamt: Int get() = anwendbar.size + ausgeschlossen.size
}

/**
 * Adapter für die Warden-Testvektoren (`Warden/testvectors/gate/`, Format `warden-testvektoren` v1,
 * Funktion `GATE`), eingefroren nach `kern/src/test/resources/vektoren/` (Plan §6.1).
 *
 * Abbildung Warden → Vigil: Anfrage `RICHTLINIEN` → [Anfrage.Einzeln], `PROFIL` → [Anfrage.Profil], `REGEL` →
 * [Anfrage.Reaktion], `KIOSK_SCHARF`/`KIOSK_BOOT`/`PAKETE_SPERREN` gleich; Kiosk-Profil `STRICT/STANDARD/FAST` →
 * [KioskStrenge]; IDs und Pakete nach [ID_ABBILDUNG] und [PAKET_ABBILDUNG], alle anderen IDs unverändert (für
 * die Prüfstelle neutral, auch wenn Vigil sie nicht im Katalog führt). Fakten-Feldnamen sind identisch;
 * `frpKonten` gibt es in Warden nicht (→ `null`).
 *
 * Nicht abbildbare Fälle werden nach [GRUENDE] ausgeschlossen, nie still übergangen.
 */
object WardenVektoren {
    const val FORMAT: String = "warden-testvektoren"

    /** Umbenannte Katalog-IDs (Plan §4.1). */
    val ID_ABBILDUNG: Map<String, String> = mapOf("date_time" to "config_date_time")

    /** Eigenes Paket (L3 schützt Vigil statt Warden). */
    val PAKET_ABBILDUNG: Map<String, String> = mapOf("de.ble1st.warden" to "de.ble1st.vigil")

    const val GRUND_IMPORT: String =
        "Anfrageart IMPORT: Vigil hat keinen Konfig-Import (E-7, Plan §1.3) – keine Entsprechung."
    const val GRUND_PASSWORT_QUALITAET: String =
        "ID password_quality: Vigil kennt nur required_password_complexity (Konzept §2.2 „nur dieser eine Weg“);" +
            " password_quality fragt in Warden ohne Fakt immer nach – keine gleichwertige Abbildung."
    const val GRUND_FREMD_APP: String =
        "Zulässige fremde Kiosk-App: Vigil hat nur den eigenen Kiosk (E-12), jede fremde App ⇒ L2D."
    const val GRUND_LOESCHEN: String =
        "Lösch-Aktion (L9): Vigil hat keine Löschaktion und kein Modell dafür (E-8, E-22) – L9 entfällt."
    const val GRUND_SCHEMA: String =
        "Erwartet INTERN (JSON-Schema der JNI-Gerätegrenze): Vigil übergibt Fakten typisiert ohne JSON-Grenze (V1)."

    val GRUENDE: List<String> =
        listOf(GRUND_IMPORT, GRUND_PASSWORT_QUALITAET, GRUND_FREMD_APP, GRUND_LOESCHEN, GRUND_SCHEMA)

    private val json = Json { isLenient = false }

    /** Liest alle Dateien (`name → Inhalt`, ohne `relevanz.json`) und bildet jeden Fall ab oder schließt ihn aus. */
    fun lesen(dateien: Map<String, String>): Vektorsatz {
        val anwendbar = mutableListOf<Vektor>()
        val ausgeschlossen = mutableListOf<Ausschluss>()
        for ((datei, text) in dateien.toSortedMap()) {
            val wurzel = json.parseToJsonElement(text).jsonObject
            require(wurzel.text("format") == FORMAT && wurzel.getValue("version").jsonPrimitive.int == 1) {
                "$datei: Format unbekannt"
            }
            for (f in wurzel.getValue("faelle").jsonArray.map { it.jsonObject }) {
                val name = f.text("name")
                require(f.text("funktion") == "GATE") { "$datei/$name: nur GATE-Fälle erwartet" }
                when (val grund = ausschlussGrund(f)) {
                    null -> anwendbar += abbilden(datei, name, f)
                    else -> ausgeschlossen += Ausschluss(datei, name, grund)
                }
            }
        }
        return Vektorsatz(anwendbar, ausgeschlossen)
    }

    /** Relevanzliste aus `relevanz.json` (Format `warden-relevanz`), Warden-Namen unverändert. */
    fun relevanz(text: String): List<String> {
        val wurzel = json.parseToJsonElement(text).jsonObject
        require(wurzel.text("format") == "warden-relevanz") { "relevanz.json: Format unbekannt" }
        return wurzel.getValue("aussperrRelevant").jsonArray.map { it.jsonPrimitive.content }
    }

    fun id(warden: String): KatalogId = KatalogId(ID_ABBILDUNG[warden] ?: warden)

    fun paket(warden: String): String = PAKET_ABBILDUNG[warden] ?: warden

    private fun ausschlussGrund(f: JsonObject): String? {
        val erwartet = f.getValue("erwartet").jsonObject
        if (erwartet.text("status") != "OK") return GRUND_SCHEMA
        val anfrage = f.getValue("eingabe").jsonObject.getValue("anfrage").jsonObject
        val fremd = anfrage["fremdApp"]?.takeUnless { it is JsonNull }?.jsonObject
        return when {
            anfrage.text("art") == "IMPORT" -> GRUND_IMPORT
            "\"password_quality\"" in f.toString() -> GRUND_PASSWORT_QUALITAET
            fremd != null && fremd.getValue("zulaessig").jsonPrimitive.boolean -> GRUND_FREMD_APP
            anfrage["loeschen"]?.jsonPrimitive?.boolean == true -> GRUND_LOESCHEN
            else -> null
        }
    }

    private fun abbilden(datei: String, name: String, f: JsonObject): Vektor {
        val eingabe = f.getValue("eingabe").jsonObject
        return Vektor(
            datei = datei,
            name = name,
            anfrage = anfrage(eingabe.getValue("anfrage").jsonObject),
            fakten = fakten(eingabe.getValue("fakten").jsonObject),
            erwartet = urteil(f.getValue("erwartet").jsonObject.getValue("wert").jsonObject),
        )
    }

    /** Anfrage im Vektorformat (auch für die Vigil-Vektoren, dort zusätzlich `ABGLEICH`, E-24). */
    fun anfrage(a: JsonObject): Anfrage = when (val art = a.text("art")) {
        "RICHTLINIEN" -> Anfrage.Einzeln(aenderung(a))
        "PROFIL" -> Anfrage.Profil(aenderung(a))
        "REGEL" -> Anfrage.Reaktion(aenderung(a))
        "ABGLEICH" -> Anfrage.Abgleich(aenderung(a))
        "KIOSK_BOOT" -> Anfrage.KioskBoot
        "PAKETE_SPERREN" -> Anfrage.PaketeSperren(a.textMenge("pakete").mapTo(sortedSetOf(), ::paket))
        "KIOSK_SCHARF" -> Anfrage.KioskScharf(
            strenge = when (val p = a.text("profil")) {
                "STRICT" -> KioskStrenge.STRENG
                "STANDARD" -> KioskStrenge.STANDARD
                "FAST" -> KioskStrenge.SCHNELL
                else -> error("Kiosk-Profil $p unbekannt")
            },
            setzt = a.idMenge("setzt"),
            fremdApp = a["fremdApp"]?.takeUnless { it is JsonNull }?.jsonObject?.text("paket")?.let(::paket),
            ueberKachel = a.getValue("ueberKachel").jsonPrimitive.boolean,
        )
        else -> error("Anfrageart $art unbekannt")
    }

    /** Fälle mit `loeschen = true` sind vorher ausgeschlossen ([GRUND_LOESCHEN]). */
    private fun aenderung(a: JsonObject): Aenderung {
        check(a["loeschen"]?.jsonPrimitive?.boolean != true) { "Lösch-Fall nicht ausgeschlossen" }
        return Aenderung(a.idMenge("vorher"), a.idMenge("nachher"))
    }

    /** Fakten im Vektorformat (Feldnamen wie `Fakten`, `frpKonten` = `null`). */
    fun fakten(o: JsonObject): Fakten = Fakten(
        katalogAktiv = o.idMenge("katalogAktiv"),
        kioskEigene = o.idMenge("kioskEigene"),
        codesUebrig = o.oder("codesUebrig") { it.jsonPrimitive.int },
        letzterExportWandMs = o.oder("letzterExportWandMs") { it.jsonPrimitive.long },
        jetztWandMs = o.getValue("jetztWandMs").jsonPrimitive.long,
        pinGesetzt = o.getValue("pinGesetzt").jsonPrimitive.boolean,
        pinSpeicherLesbar = o.oder("pinSpeicherLesbar") { it.jsonPrimitive.boolean },
        // E-96: Ein Warden-Vektor mit Biometrie meint „als Nachweis eingerichtet“ – in Vigil heißt das:
        // System-Biometrie Class 3 **und** Vigils gültiger Biometrie-Schlüssel. Beide tragen den Vektorwert;
        // kein Ausschluss nötig.
        biometrieKlasse3 = o.oder("biometrieKlasse3") { it.jsonPrimitive.boolean }
            .let { Fakten.biometrieAusstieg(it, it) },
        displaysperre = o.oder("displaysperre") { it.jsonPrimitive.boolean },
        aktiveIme = o.oder("aktiveIme") { paket(it.jsonPrimitive.content) },
        imeAllowlist = o.paketeOder("imeAllowlist"),
        launcher = o.oder("launcher") { paket(it.jsonPrimitive.content) },
        dialer = o.oder("dialer") { paket(it.jsonPrimitive.content) },
        eigenesPaket = paket(o.text("eigenesPaket")),
        installer = o.oder("installer") { paket(it.jsonPrimitive.content) },
        notrufBestaetigt = o.getValue("notrufBestaetigt").jsonPrimitive.boolean,
        apm = o.oder("apm") { it.jsonPrimitive.boolean },
        komplexitaetNeueSperre = o.oder("komplexitaetNeueSperre") { it.jsonPrimitive.boolean },
        notfallPakete = o.paketeOder("notfallPakete"),
        systemImes = o.paketeOder("systemImes"),
        mobileDatenAn = o.oder("mobileDatenAn") { it.jsonPrimitive.boolean },
        flugmodusAn = o.oder("flugmodusAn") { it.jsonPrimitive.boolean },
        simBereit = o.oder("simBereit") { it.jsonPrimitive.boolean },
        notfallRechteFehlen = o.paketeOder("notfallRechteFehlen"),
        frpKonten = null,
        // N1: Das Feld kam erst mit M7 hinzu; die gefrorenen Warden-Vektoren kennen es nicht.
        // Dort heißt Fehlen eindeutig „keine offene Session“ (false) – nicht „unlesbar“ (null).
        selbstupdateOffen = o.oder("selbstupdateOffen") { it.jsonPrimitive.boolean } ?: false,
    )

    /** Erwartetes Urteil im Vektorformat. */
    fun urteil(w: JsonObject): Urteil {
        val codes = w.getValue("codes").jsonArray.map { Pruefcode.valueOf(it.jsonPrimitive.content) }
        val betroffen = w.textMenge("betroffen").mapTo(sortedSetOf(), ::abbildenBetroffen)
        val ausstiege = w.getValue("ausstiege").jsonPrimitive.int
        return when (val art = w.text("urteil")) {
            "ERLAUBEN" -> Urteil.Erlaubt(ausstiege)
            "BESTAETIGEN" ->
                Urteil.Bestaetigung(codes, w.oder("wort") { it.jsonPrimitive.content }, betroffen, ausstiege)
            "VERWEIGERN" -> Urteil.Verweigert(codes, betroffen, ausstiege)
            else -> error("Urteil $art unbekannt")
        }
    }

    /** `betroffen` mischt Richtlinien-IDs und (bei L3) Paketnamen. */
    private fun abbildenBetroffen(wert: String): String = ID_ABBILDUNG[wert] ?: paket(wert)

    private fun JsonObject.text(feld: String): String = getValue(feld).jsonPrimitive.content

    private fun JsonObject.textMenge(feld: String): List<String> =
        getValue(feld).jsonArray.map { it.jsonPrimitive.content }

    private fun JsonObject.idMenge(feld: String): Set<KatalogId> = textMenge(feld).mapTo(sortedSetOf(), ::id)

    /** Nullbares Feld; Fehlen zählt wie `null` (Warden: optionale Fakten neuerer Stände). */
    private fun <T> JsonObject.oder(feld: String, lesen: (JsonElement) -> T): T? =
        this[feld]?.takeUnless { it is JsonNull }?.let(lesen)

    private fun JsonObject.paketeOder(feld: String): Set<String>? =
        oder(feld) { e -> (e as JsonArray).mapTo(sortedSetOf()) { paket(it.jsonPrimitive.content) } }
}
