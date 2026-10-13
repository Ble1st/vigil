package de.ble1st.vigil.ui.suche

import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Zuordnung

/**
 * Durchsuchte Felder mit Gewicht; [unscharf] erlaubt Tippfehler-Treffer (nur Titel und Stichwörter). [teilstring]:
 * Treffer mitten im Wort (Komposita). [praefixAb]: kürzeste Anfrage, die ein Wort nur am Anfang treffen darf.
 * Stichwörter sind bewusst gewählte Begriffe: kurze Kürzel wie „adb“ treffen dort nur das ganze Wort, nicht das
 * Stichwort „adblock“ (BF-05); ab 4 Zeichen („adbl“) genügt der Wortanfang.
 */
enum class Suchfeld(
    val gewicht: Int,
    val unscharf: Boolean,
    val teilstring: Boolean = true,
    val praefixAb: Int = 1,
) {
    TITEL(10, true),
    KENNUNG(8, false),
    STICHWORT(7, true, teilstring = false, praefixAb = 4),
    RESTRIKTION(6, false),
    API(4, false),
    BESCHREIBUNG(3, false),
    GRUPPE(2, false),
}

/**
 * Rohdaten einer Richtlinie für den Index (lokalisiert vom Aufrufer geliefert, damit die Klasse ohne Android
 * testbar bleibt). [stichwoerter] enthält beide Sprachen; [api] ist der technische Herkunftstext.
 */
data class SuchEintrag(
    val id: KatalogId,
    val zuordnung: Zuordnung,
    val aussperrRelevant: Boolean,
    val titel: String,
    val beschreibung: String,
    val gruppe: String,
    val stichwoerter: List<String>,
    val api: String,
)

/** Ein Treffer; [grund] = Feld des schwächsten Treffers, `null` wenn der Titel genügt oder keine Anfrage besteht. */
data class Treffer(val id: KatalogId, val zuordnung: Zuordnung, val punkte: Int, val grund: Suchfeld?)

/**
 * Suchindex über die Katalogeinträge (53, lineares Scannen, < 1 ms). Bewertung je Anfragewort: exakt 10, Präfix 8,
 * Teilstring (ab 3 Zeichen, Komposita) 5, Fuzzy 3 (Abstand ≤ 1, ab 5 Zeichen, nur Titel/Stichwörter), mal
 * Feldgewicht; alle Wörter müssen irgendwo treffen (UND). Die Reihenfolge ist deterministisch: exakte Kennung zuerst,
 * dann Punkte absteigend, dann Katalogreihenfolge.
 */
class RichtlinienIndex(eintraege: List<SuchEintrag>) {
    private class Zeile(
        val eintrag: SuchEintrag,
        val position: Int,
        val kennung: String,
        val titel: String,
        val titelWoerter: Int,
        val felder: Map<Suchfeld, List<String>>,
    )

    private val zeilen: List<Zeile> = eintraege.mapIndexed { i, e ->
        val titel = Suchnormalisierung.normalisiere(e.titel)
        Zeile(
            eintrag = e,
            position = i,
            kennung = e.id.suchform(),
            titel = titel,
            titelWoerter = titel.split(' ').size,
            felder = mapOf(
                Suchfeld.TITEL to Suchnormalisierung.woerter(e.titel),
                Suchfeld.KENNUNG to Suchnormalisierung.woerter(e.id.wert),
                Suchfeld.STICHWORT to e.stichwoerter.flatMap { Suchnormalisierung.woerter(it) },
                Suchfeld.RESTRIKTION to ApiNamen.restriktionen(e.api).flatMap { Suchnormalisierung.woerter(it) },
                Suchfeld.API to ApiNamen.methoden(e.api).flatMap { Suchnormalisierung.woerter(it) },
                Suchfeld.BESCHREIBUNG to Suchnormalisierung.woerter(e.beschreibung),
                Suchfeld.GRUPPE to Suchnormalisierung.woerter(e.gruppe),
            ),
        )
    }

    val groesse: Int get() = zeilen.size

    /**
     * Treffer zu [zustand]. Ohne aktive Anfrage (Text kürzer als [Suchnormalisierung.MIN_ANFRAGE]) kommen alle
     * Einträge, die die Filter passieren, in Katalogreihenfolge.
     */
    fun suche(zustand: Suchzustand, stand: (KatalogId) -> Richtlinienstand): List<Treffer> {
        val norm = Suchnormalisierung.normalisiere(zustand.text)
        val sichtbar = zeilen.filter { zustand.laesst(it.eintrag, stand(it.eintrag.id)) }
        if (norm.length < Suchnormalisierung.MIN_ANFRAGE) {
            return sichtbar.map { Treffer(it.eintrag.id, it.eintrag.zuordnung, 0, null) }
        }
        val woerter = norm.split(' ')
        val inhaltlich = woerter.filterNot(Suchnormalisierung::istStoppwort)
        val gewertet = inhaltlich.ifEmpty { woerter }
        val gedaempft = inhaltlich.isEmpty()
        return sichtbar.mapNotNull { z -> bewerte(z, norm, gewertet, gedaempft) }
            .sortedWith(
                compareByDescending<Bewertung> { it.exakt }
                    .thenByDescending { it.treffer.punkte }
                    .thenBy { it.position },
            )
            .map { it.treffer }
    }

    private class Bewertung(val treffer: Treffer, val exakt: Boolean, val position: Int)

    private fun bewerte(z: Zeile, norm: String, woerter: List<String>, gedaempft: Boolean): Bewertung? {
        val exakt = z.kennung == norm
        var summe = 0
        var schwaechster = Int.MAX_VALUE
        var grund: Suchfeld? = null
        for (w in woerter) {
            var beste = 0
            var feld: Suchfeld? = null
            for (f in Suchfeld.entries) {
                val p = f.gewicht * passung(w, z.felder[f].orEmpty(), f)
                if (p > beste) {
                    beste = p
                    feld = f
                }
            }
            if (beste == 0) return if (exakt) Bewertung(treffer(z, 0, null), true, z.position) else null
            summe += beste
            if (beste < schwaechster) {
                schwaechster = beste
                grund = feld
            }
        }
        if (z.titel.startsWith(norm)) summe += TITEL_ANFANG
        if (gedaempft) summe /= STOPP_DAEMPFUNG
        // Kürzere Titel zuerst: „Bluetooth sperren“ vor „Bluetooth-Teilen sperren“ bei gleichem Treffer.
        summe -= z.titelWoerter
        val t = treffer(z, summe, grund?.takeIf { it != Suchfeld.TITEL })
        return Bewertung(t, exakt, z.position)
    }

    private fun treffer(z: Zeile, punkte: Int, grund: Suchfeld?) =
        Treffer(z.eintrag.id, z.eintrag.zuordnung, punkte, grund)

    private fun passung(wort: String, feld: List<String>, art: Suchfeld): Int {
        var beste = 0
        for (w in feld) {
            beste = maxOf(beste, wortpunkte(wort, w, art))
            if (beste == EXAKT) break
        }
        return beste
    }

    private fun wortpunkte(wort: String, w: String, art: Suchfeld): Int = when {
        w == wort -> EXAKT
        wort.length >= art.praefixAb && w.startsWith(wort) -> PRAEFIX
        art.teilstring && wort.length >= MIN_TEILSTRING && w.contains(wort) -> TEILSTRING
        art.unscharf && wort.length >= MIN_FUZZY && fuzzy(wort, w) -> FUZZY
        else -> 0
    }

    private fun fuzzy(a: String, b: String): Boolean =
        kotlin.math.abs(a.length - b.length) <= 1 && Suchnormalisierung.distanz(a, b) <= 1

    private companion object {
        const val EXAKT = 10
        const val PRAEFIX = 8
        const val TEILSTRING = 5
        const val FUZZY = 3
        const val MIN_TEILSTRING = 3
        const val MIN_FUZZY = 5
        const val TITEL_ANFANG = 50
        const val STOPP_DAEMPFUNG = 5
    }
}

/** Technische Namen aus dem (nicht übersetzten) API-Text einer Richtlinie. */
object ApiNamen {
    private val QUALIFIZIERT = Regex("[A-Za-z]+\\.([A-Za-z][A-Za-z0-9_]*)")
    private val SETTER = Regex("\\bset[A-Z][A-Za-z0-9]*")
    private val KEYGUARD = Regex("\\bKEYGUARD_[A-Z_]+")
    private const val DISALLOW = "DISALLOW_"

    /** `UserManager.DISALLOW_USB_FILE_TRANSFER` wird zu `no_usb_file_transfer` (Android-Schlüssel). */
    fun restriktionen(api: String): List<String> = QUALIFIZIERT.findAll(api)
        .map { it.groupValues[1] }
        .filter { it.startsWith(DISALLOW) }
        .map { "no_" + it.removePrefix(DISALLOW).lowercase(java.util.Locale.ROOT) }
        .distinct()
        .toList()

    /** Methoden- und Bit-Namen (`setCameraDisabled`, `KEYGUARD_DISABLE_...`, `reboot`). */
    fun methoden(api: String): List<String> {
        val qualifiziert = QUALIFIZIERT.findAll(api).map { it.groupValues[1] }.filterNot { it.startsWith(DISALLOW) }
        return (qualifiziert + SETTER.findAll(api).map { it.value } + KEYGUARD.findAll(api).map { it.value })
            .distinct()
            .toList()
    }
}
