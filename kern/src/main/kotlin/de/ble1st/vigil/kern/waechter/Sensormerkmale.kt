package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe

// ---------------------------------------------------------------------------------------------------------------
// F-Kamera/Mikrofon bei Sperre (1.1.0): gespeicherte Merkmale des Wächters (Grundlinie `waechter/grundlinien.json`)
// ---------------------------------------------------------------------------------------------------------------

/** Robuster Merkmal-Text `a=1|b=x` (Grundlinie; unbekannte Schlüssel späterer Versionen bleiben ohne Folge). */
internal object Merkmalfelder {
    fun lesen(t: String): Map<String, String> = t.split('|').mapNotNull { f ->
        val i = f.indexOf('=')
        if (i > 0) f.substring(0, i) to f.substring(i + 1) else null
    }.toMap()

    fun schreiben(felder: List<Pair<String, String>>): String = felder.joinToString("|") { (k, v) -> "$k=$v" }

    fun stufe(s: Meldestufe?): String = when (s) {
        Meldestufe.HINWEIS -> "H"
        Meldestufe.WARNUNG -> "W"
        Meldestufe.GEFAHR -> "G"
        null -> "-"
    }

    fun stufe(t: String?): Meldestufe? = when (t) {
        "H" -> Meldestufe.HINWEIS
        "W" -> Meldestufe.WARNUNG
        "G" -> Meldestufe.GEFAHR
        else -> null
    }

    fun wahr(b: Boolean?): String = when (b) {
        true -> "1"
        false -> "0"
        null -> "?"
    }

    fun wahr(t: String?): Boolean? = when (t) {
        "1" -> true
        "0" -> false
        else -> null
    }
}

/**
 * **F-Kamera/Mikrofon bei Sperre: Sperrphase** in der Grundlinie (Schlüssel [SensorWaechter.PHASE]): Gerätestart,
 * Beginn (`elapsedRealtime`) und je Sensor die höchste schon gemeldete Stufe – **höchstens eine Meldung je Sensor und
 * Phase**, eine Steigerung (WARNUNG → GEFAHR) darf einmal nachmelden. Dazu, seit wann der Bildschirm aus ist
 * ([ausSeitLaufMs]) – damit die 2-min-Grenze nach einem Prozess-Neustart nicht neu beginnt. Text
 * `b=12|s=123456|a=123460|k=G|m=-`.
 */
data class Sperrphase(
    val boot: Long,
    val seitLaufMs: Long,
    val gemeldet: Map<Sensor, Meldestufe> = emptyMap(),
    val ausSeitLaufMs: Long? = null,
) {
    val text: String
        get() = Merkmalfelder.schreiben(
            listOf("b" to "$boot", "s" to "$seitLaufMs", "a" to (ausSeitLaufMs?.toString() ?: "")) +
                Sensor.entries.map { it.kuerzel to Merkmalfelder.stufe(gemeldet[it]) },
        )

    companion object {
        /** Liest eine Phase; `null` = kein gültiger Text (dann gilt keine Phase als offen). */
        fun lesen(t: String): Sperrphase? {
            val f = Merkmalfelder.lesen(t)
            val boot = f["b"]?.toLongOrNull()
            val seit = f["s"]?.toLongOrNull()
            if (boot == null || seit == null) return null
            val gemeldet = Sensor.entries.mapNotNull { s -> Merkmalfelder.stufe(f[s.kuerzel])?.let { s to it } }.toMap()
            return Sperrphase(boot, seit, gemeldet, f["a"]?.toLongOrNull())
        }
    }
}

/**
 * **F-Kamera/Mikrofon bei Sperre: eine Sitzung bei Sperre** – der zusammenhängende Teil einer Belegung bei gesperrtem
 * Gerät. Offen in der Grundlinie unter `offen-<k|m>`, beendet (sofern [gezaehlt]) in der Liste „letzte Sitzungen“
 * unter `l<Beginn>-<k|m>`. Gespeichert werden nur Zeiten, Sensor, Dauer, Bildschirm, Anruf, stumm, Stufe und das
 * Etikett der Quelle – **kein Inhalt, keine App** (Android verrät sie nicht).
 *
 * @property beginnWandMs Beginn des gesperrten Teils (Wanduhr, Anzeige).
 * @property sekunden Dauer des gesperrten Teils (zuletzt bewertet bzw. bis zum Ende).
 * @property aus der Bildschirm war dabei mindestens so lange aus, wie die Entprellung verlangt.
 * @property anruf ein Anruf lief (`true`), nie gesehen (`false`), nicht lesbar (`null`).
 * @property stumm nur Mikrofon: zuletzt stummgeschaltet (`true`/`false`, `null` = unbekannt); Kamera `null`.
 * @property stufe höchste gemeldete Stufe dieser Sitzung; `null` = nicht gemeldet.
 * @property ausnahme nicht gemeldet, weil ein Anruf lief (nur Mikrofon).
 * @property gezaehlt der gesperrte Teil hat die Entprellung erreicht (nur solche Sitzungen stehen in der Liste).
 * @property offen läuft noch; dann gelten [boot], [sensorSeitLaufMs], [sperrSeitLaufMs] und [nachAnrufLaufMs] für die
 *   Fortsetzung nach einem Prozess-Neustart.
 * @property nachAnrufLaufMs erster Lauf ohne Anruf nach einer Anruf-Ausnahme – ab hier zählt das Mikrofon neu.
 */
data class Sitzungseintrag(
    val sensor: Sensor,
    val beginnWandMs: Long,
    val sekunden: Long,
    val aus: Boolean = false,
    val anruf: Boolean? = false,
    val stumm: Boolean? = null,
    val stufe: Meldestufe? = null,
    val ausnahme: Boolean = false,
    val quellen: List<Aufnahmequelle> = emptyList(),
    val gezaehlt: Boolean = false,
    val offen: Boolean = true,
    val boot: Long = -1L,
    val sensorSeitLaufMs: Long = 0L,
    val sperrSeitLaufMs: Long = 0L,
    val nachAnrufLaufMs: Long? = null,
) {
    /** Schlüssel in der Liste der beendeten Sitzungen (sortiert nach Beginn). */
    val listenschluessel: String get() = "${SensorWaechter.LISTE}${beginnWandMs.toString().padStart(BREITE, '0')}-" +
        sensor.kuerzel

    val text: String
        get() = Merkmalfelder.schreiben(
            listOf(
                "z" to sensor.kuerzel, "t" to "$beginnWandMs", "d" to "$sekunden", "a" to Merkmalfelder.wahr(aus),
                "r" to Merkmalfelder.wahr(anruf), "u" to Merkmalfelder.wahr(stumm), "g" to Merkmalfelder.stufe(stufe),
                "x" to Merkmalfelder.wahr(ausnahme), "q" to quellen.joinToString(",") { it.name },
                "n" to Merkmalfelder.wahr(gezaehlt), "o" to Merkmalfelder.wahr(offen), "b" to "$boot",
                "s" to "$sensorSeitLaufMs", "p" to "$sperrSeitLaufMs", "e" to (nachAnrufLaufMs?.toString() ?: ""),
            ),
        )

    companion object {
        private const val BREITE = 13

        /** Liest einen Eintrag; `null` = kein gültiger Text. */
        fun lesen(t: String): Sitzungseintrag? {
            val f = Merkmalfelder.lesen(t)
            val sensor = Sensor.entries.firstOrNull { it.kuerzel == f["z"] }
            val beginn = f["t"]?.toLongOrNull()
            val dauer = f["d"]?.toLongOrNull()
            if (sensor == null || beginn == null || dauer == null) return null
            return Sitzungseintrag(
                sensor, beginn, dauer, Merkmalfelder.wahr(f["a"]) == true, Merkmalfelder.wahr(f["r"]),
                Merkmalfelder.wahr(f["u"]), Merkmalfelder.stufe(f["g"]), Merkmalfelder.wahr(f["x"]) == true,
                f["q"].orEmpty().split(',').mapNotNull { n -> Aufnahmequelle.entries.firstOrNull { it.name == n } },
                Merkmalfelder.wahr(f["n"]) == true, Merkmalfelder.wahr(f["o"]) == true, f["b"]?.toLongOrNull() ?: -1L,
                f["s"]?.toLongOrNull() ?: 0L, f["p"]?.toLongOrNull() ?: 0L, f["e"]?.toLongOrNull(),
            )
        }
    }
}
