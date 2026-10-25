package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe

// ---------------------------------------------------------------------------------------------------------------
// F-Bildschirmübertragung (1.1.0): gespeicherte Merkmale des Wächters (Grundlinie `waechter/grundlinien.json`)
// ---------------------------------------------------------------------------------------------------------------

/** Freier Text (Display-Name) im Merkmal-Format `a=1|b=x`: `%` und `|` maskiert (Steuerzeichen entfernt der Kern). */
internal object Merkmaltext {
    fun maskieren(t: String): String = t.replace("%", "%25").replace("|", "%7C")

    fun demaskieren(t: String): String = t.replace("%7C", "|").replace("%25", "%")
}

/**
 * **F-Bildschirmübertragung: warum eine Sitzung nicht gemeldet wurde.** [kurz] steht in der Grundlinie (nie ändern).
 * Sitzungen aus der Grundlinie und vertraute Displays erscheinen weder im Protokoll noch in der Liste.
 */
enum class Ohnemeldung(val kurz: String) {
    /** Schon beim ersten Lauf vorhanden (TOFU). */
    GRUNDLINIE("b"),

    /** Vom Nutzer mit PIN als eigenes Display vertraut (gebunden an Name, Größe, Hersteller-Kennung und Art). */
    VERTRAUT("v"),

    /** Dasselbe Display wurde in dieser Sperrphase schon (mindestens so hoch) gemeldet. */
    SCHON_GEMELDET("p"),

    /** Hinzugefügt und binnen [UebertragungBewerter.KURZ_MS] wieder entfernt – nur eine Protokollzeile. */
    KURZ("k"),
    ;

    companion object {
        fun zu(kurz: String?): Ohnemeldung? = entries.firstOrNull { it.kurz == kurz }
    }
}

/**
 * **F-Bildschirmübertragung: eine Sitzung** – die zusammenhängende Anwesenheit eines Ziels (Display oder
 * Bildschirmaufnahme mit Vigil im Bild). Offen in der Grundlinie unter `offen-<Schlüssel>`, beendet in der Liste
 * „letzte Ereignisse“ unter `l<Beginn>-<Schlüssel>` (höchstens 20, längstens 30 Tage). Gespeichert werden nur Merkmale
 * und Zeiten – **kein Bildinhalt**.
 *
 * @property schluessel stabiler Schlüssel ([Displayeinordnung.schluessel]), nicht die wechselnde Display-ID.
 * @property name Display-Name (Fremdtext, wie ein Paketname angezeigt, nie übersetzt); `Vigil` bei der Aufnahme.
 * @property breite Breite in Pixel (aktueller Modus); `null` bei der Aufnahme.
 * @property sicher sichere Ausgabe (`FLAG_SECURE`, HDCP); `null` = unbekannt bzw. Aufnahme.
 * @property beginnWandMs Beginn (Wanduhr, Anzeige).
 * @property sekunden Dauer bis zum letzten Lauf bzw. bis zum Ende.
 * @property gesperrt Gerät beim Erscheinen gesperrt; `null` = nicht lesbar.
 * @property aus Bildschirm des Geräts beim Erscheinen aus; `null` = nicht lesbar.
 * @property n5 „Bildschirmaufnahme sperren“ im Soll und wirksam (zuletzt bewertet); `null` = nicht lesbar.
 * @property stufe höchste gemeldete Stufe; `null` = nicht gemeldet ([grund]).
 * @property grund warum nicht gemeldet; `null` = gemeldet (bzw. noch offen bewertet).
 * @property offen läuft noch; dann gelten [boot] und [seitLaufMs] für die Fortsetzung nach einem Prozess-Neustart.
 * @property mindestens **I-5 (Feature-Test 1, 1.1.1):** die Sitzung lief über einen Geräteneustart, dessen Dauer
 *   nicht sicher bestimmbar war (Wanduhr unplausibel oder das Gerät länger aus als ein Neustart) – [sekunden] ist dann
 *   nur die sicher gezählte Zeit (vor dem Neustart plus seit der Anmeldung danach), angezeigt als „mindestens …“.
 */
data class Zielsitzung(
    val schluessel: String,
    val art: Displayart,
    val name: String,
    val breite: Int? = null,
    val hoehe: Int? = null,
    val sicher: Boolean? = null,
    val beginnWandMs: Long,
    val sekunden: Long = 0L,
    val gesperrt: Boolean? = null,
    val aus: Boolean? = null,
    val n5: Boolean? = null,
    val stufe: Meldestufe? = null,
    val grund: Ohnemeldung? = null,
    val offen: Boolean = true,
    val boot: Long = -1L,
    val seitLaufMs: Long = 0L,
    val mindestens: Boolean = false,
) {
    /** Auflösung „1920 × 1080“ (sprachneutral); `null` ohne Größe (Aufnahme). */
    val aufloesung: String? get() = if (breite != null && hoehe != null) "$breite × $hoehe" else null

    /** Schlüssel in der Liste der beendeten Sitzungen (sortiert nach Beginn). */
    val listenschluessel: String
        get() = "${UebertragungWaechter.LISTE}${beginnWandMs.toString().padStart(BREITE, '0')}-$schluessel"

    val text: String
        get() = Merkmalfelder.schreiben(
            listOf(
                "k" to schluessel, "a" to art.kuerzel, "n" to Merkmaltext.maskieren(name),
                "w" to (breite?.toString() ?: ""), "h" to (hoehe?.toString() ?: ""), "s" to Merkmalfelder.wahr(sicher),
                "t" to "$beginnWandMs", "d" to "$sekunden", "g" to Merkmalfelder.wahr(gesperrt),
                "x" to Merkmalfelder.wahr(aus), "f" to Merkmalfelder.wahr(n5), "u" to Merkmalfelder.stufe(stufe),
                "r" to (grund?.kurz ?: "-"), "o" to Merkmalfelder.wahr(offen), "b" to "$boot", "e" to "$seitLaufMs",
            ) + listOfNotNull(("m" to Merkmalfelder.wahr(true)).takeIf { mindestens }),
        )

    companion object {
        private const val BREITE = 13

        /** Liest eine Sitzung; `null` = kein gültiger Text. */
        fun lesen(t: String): Zielsitzung? {
            val f = Merkmalfelder.lesen(t)
            val schluessel = f["k"]?.takeIf { it.isNotEmpty() }
            val art = Displayart.zu(f["a"])
            val beginn = f["t"]?.toLongOrNull()
            if (schluessel == null || art == null || beginn == null) return null
            return Zielsitzung(
                schluessel = schluessel,
                art = art,
                name = Merkmaltext.demaskieren(f["n"].orEmpty()),
                breite = f["w"]?.toIntOrNull(),
                hoehe = f["h"]?.toIntOrNull(),
                sicher = Merkmalfelder.wahr(f["s"]),
                beginnWandMs = beginn,
                sekunden = f["d"]?.toLongOrNull() ?: 0L,
                gesperrt = Merkmalfelder.wahr(f["g"]),
                aus = Merkmalfelder.wahr(f["x"]),
                n5 = Merkmalfelder.wahr(f["f"]),
                stufe = Merkmalfelder.stufe(f["u"]),
                grund = Ohnemeldung.zu(f["r"]),
                offen = Merkmalfelder.wahr(f["o"]) == true,
                boot = f["b"]?.toLongOrNull() ?: -1L,
                seitLaufMs = f["e"]?.toLongOrNull() ?: 0L,
                mindestens = Merkmalfelder.wahr(f["m"]) == true,
            )
        }
    }
}

/**
 * **F-Bildschirmübertragung: Sperrphase** in der Grundlinie (Schlüssel [UebertragungWaechter.PHASE], beendete unter
 * [UebertragungWaechter.PHASE_VORHER]): Gerätestart, Beginn und Ende (`elapsedRealtime`) und je Ziel die höchste schon
 * gemeldete Stufe – **höchstens eine Meldung je Ziel und Phase** (eine Steigerung darf einmal nachmelden). Text
 * `b=12|s=123456|e=|m=a1b2c3d4e5f6:W,aufnahme:H`.
 */
data class Uebertragungsphase(
    val boot: Long,
    val seitLaufMs: Long,
    val gemeldet: Map<String, Meldestufe> = emptyMap(),
    val endeLaufMs: Long? = null,
) {
    val text: String
        get() = Merkmalfelder.schreiben(
            listOf(
                "b" to "$boot", "s" to "$seitLaufMs", "e" to (endeLaufMs?.toString() ?: ""),
                "m" to gemeldet.toSortedMap().entries.joinToString(",") { (k, v) -> "$k:${Merkmalfelder.stufe(v)}" },
            ),
        )

    companion object {
        fun lesen(t: String): Uebertragungsphase? {
            val f = Merkmalfelder.lesen(t)
            val boot = f["b"]?.toLongOrNull()
            val seit = f["s"]?.toLongOrNull()
            if (boot == null || seit == null) return null
            val gemeldet = f["m"].orEmpty().split(',').mapNotNull { e ->
                val k = e.substringBefore(':', "")
                Merkmalfelder.stufe(e.substringAfter(':', ""))?.takeIf { k.isNotEmpty() }?.let { k to it }
            }.toMap()
            return Uebertragungsphase(boot, seit, gemeldet, f["e"]?.toLongOrNull())
        }
    }
}

/**
 * **F-Bildschirmübertragung: ein vertrautes Display** (Schlüssel `v-<Schlüssel>`): mit PIN bestätigt, gebunden an den
 * Schlüssel (Name, größter Modus, Hersteller-Kennung, Präsentations-Flag) **und** die Art – ein virtuelles Display
 * mit dem Namen des eigenen Fernsehers bleibt fremd. [name] und Größe nur für die Anzeige.
 */
data class Vertrauensmerkmal(
    val art: Displayart,
    val name: String,
    val breite: Int?,
    val hoehe: Int?,
    val wandMs: Long,
) {
    val text: String
        get() = Merkmalfelder.schreiben(
            listOf(
                "a" to art.kuerzel, "n" to Merkmaltext.maskieren(name), "w" to (breite?.toString() ?: ""),
                "h" to (hoehe?.toString() ?: ""), "t" to "$wandMs",
            ),
        )

    companion object {
        /** Die vertrauten Displays einer Grundlinie (Schlüssel → Merkmal). */
        fun alle(g: Grundlinie?): Map<String, Vertrauensmerkmal> = g?.namen.orEmpty()
            .filterKeys { it.startsWith(UebertragungWaechter.VERTRAUT) }
            .mapNotNull { (k, t) -> lesen(t)?.let { k.removePrefix(UebertragungWaechter.VERTRAUT) to it } }.toMap()

        fun lesen(t: String): Vertrauensmerkmal? {
            val f = Merkmalfelder.lesen(t)
            val art = Displayart.zu(f["a"]) ?: return null
            return Vertrauensmerkmal(
                art, Merkmaltext.demaskieren(f["n"].orEmpty()), f["w"]?.toIntOrNull(), f["h"]?.toIntOrNull(),
                f["t"]?.toLongOrNull() ?: 0L,
            )
        }
    }
}

/**
 * **F-Bildschirmübertragung: Zeilen-Drossel je Ziel** (Schlüssel `z-<Schlüssel>`): höchstens
 * [UebertragungBewerter.ZEILEN_JE_STUNDE] Protokollzeilen (Ende, kurze Verbindung) je Ziel und Stunde – ein
 * flatterndes Kabel spült sonst das Protokoll leer. Was darüber liegt, zählt [weg] und erscheint als eine Sammelzeile.
 */
data class Zeilendrossel(val fensterWandMs: Long, val zeilen: Int = 0, val weg: Int = 0, val name: String = "") {
    val text: String
        get() = Merkmalfelder.schreiben(
            listOf("t" to "$fensterWandMs", "z" to "$zeilen", "w" to "$weg", "n" to Merkmaltext.maskieren(name)),
        )

    companion object {
        fun lesen(t: String): Zeilendrossel? {
            val f = Merkmalfelder.lesen(t)
            val fenster = f["t"]?.toLongOrNull() ?: return null
            val name = Merkmaltext.demaskieren(f["n"].orEmpty())
            return Zeilendrossel(fenster, f["z"]?.toIntOrNull() ?: 0, f["w"]?.toIntOrNull() ?: 0, name)
        }
    }
}

/**
 * **F-Bildschirmübertragung: Stand der Rückruf-Liste** (Schlüssel [UebertragungWaechter.MARKE]): das Ende
 * (`elapsedRealtime`) der zuletzt verarbeiteten Entfernung je Gerätestart – die Wache hält ihre Liste bis zum Ende des
 * Prozesses, jede Entfernung zählt genau einmal.
 */
data class Entfernmarke(val boot: Long, val endeLaufMs: Long) {
    val text: String get() = Merkmalfelder.schreiben(listOf("b" to "$boot", "e" to "$endeLaufMs"))

    companion object {
        fun lesen(t: String): Entfernmarke? {
            val f = Merkmalfelder.lesen(t)
            val boot = f["b"]?.toLongOrNull()
            val ende = f["e"]?.toLongOrNull()
            return if (boot == null || ende == null) null else Entfernmarke(boot, ende)
        }
    }
}

/**
 * **F-Bildschirmübertragung: Lage für die Detailseite** (Schlüssel [UebertragungWaechter.STAND]): eingebaute Displays,
 * Entwickleroption „Sekundäre Displays simulieren“ und „Bildschirmaufnahme sperren“ (im Soll und wirksam) – zuletzt
 * gelesen. Nur Anzeige, keine Bewertung.
 */
data class Uebertragungsstand(val eingebaut: Int, val simulation: Boolean?, val n5: Boolean?) {
    val text: String
        get() = Merkmalfelder.schreiben(
            listOf("e" to "$eingebaut", "s" to Merkmalfelder.wahr(simulation), "f" to Merkmalfelder.wahr(n5)),
        )

    companion object {
        /** Lage einer Grundlinie; `null` = noch kein Lauf. */
        fun aus(g: Grundlinie?): Uebertragungsstand? = g?.namen?.get(UebertragungWaechter.STAND)?.let(::lesen)

        fun lesen(t: String): Uebertragungsstand? {
            val f = Merkmalfelder.lesen(t)
            val e = f["e"]?.toIntOrNull() ?: return null
            return Uebertragungsstand(e, Merkmalfelder.wahr(f["s"]), Merkmalfelder.wahr(f["f"]))
        }
    }
}
