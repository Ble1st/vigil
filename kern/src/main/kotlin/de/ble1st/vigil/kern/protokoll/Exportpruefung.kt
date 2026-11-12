package de.ble1st.vigil.kern.protokoll

import kotlinx.serialization.Serializable

/** Ergebnis der Signaturprüfung eines Exports. */
enum class Signaturbefund {
    /** Signatur (E-45: ECDSA) mit dem Protokollschlüssel stimmt: das Manifest ist seit dem Export unverändert. */
    GUELTIG,

    /** Signatur stimmt nicht: fremdes Gerät, alter Schlüssel (HMAC vor E-45/E-38), Manifest/Signatur verändert. */
    PASST_NICHT,

    /** Der Schlüssel rechnet jetzt nicht (E-38-Lage) oder der Export wurde ohne Signatur geschrieben. */
    NICHT_PRUEFBAR,

    /** `signatur.json` fehlt oder ist unlesbar. */
    FEHLT,
}

/**
 * **Alt (vor E-45):** das `signatur.json` der HMAC-Ära (`mac` statt `signatur`, Verfahren „HMAC-SHA256“) – nur
 * gelesen, um alte Exporte als „alter Schlüssel“ ([Signaturbefund.PASST_NICHT]) statt als „nicht prüfbar“
 * zu erkennen. Nie geschrieben.
 */
@Serializable
internal data class AlteSignatur(val mac: String? = null)

/** Verhältnis des Exports zur heutigen Kette (Laufnummern und Zeilen-Hashes). */
sealed interface Praefixbefund {
    /** Jede Exportzeile, die es heute noch gibt, ist unverändert Teil der heutigen Kette – bis Laufnummer [bisN]. */
    data class Teil(val bisN: Long) : Praefixbefund

    /** Ab Laufnummer [abN] weicht der Export von der heutigen Kette ab (oder reicht über sie hinaus). */
    data class Abweichend(val abN: Long, val grund: String) : Praefixbefund

    /** Der Export liegt ganz vor der heutigen Kette (inzwischen gekürzt) – nichts mehr zu vergleichen. */
    data class Vorher(val bisN: Long) : Praefixbefund

    /** Kein Vergleich möglich (Export oder heutige Kette leer bzw. unlesbar). */
    data class Unbekannt(val grund: String) : Praefixbefund

    /**
     * **Feature-Test 4 (1.1.4):** die heutige Kette beginnt mit einem Löschvermerk ([Neubeginn]) und der Export
     * stammt aus der Zeit davor (bis Laufnummer [bisN]). **N-B1 (Feature-Test 5, 1.1.5):** abgestuft
     * ([Vorkettenabgleich]); [fehlend] = Zeilen der gelöschten Kette, die nach dem Export noch kamen (bei
     * [Vorkettenabgleich.LUECKE] ohne seinen eigenen Exportvermerk; `null` = nicht bestimmbar).
     */
    data class AusVorkette(val bisN: Long, val abgleich: Vorkettenabgleich, val fehlend: Long?) : Praefixbefund
}

/**
 * **N-B1 (Feature-Test 5, 1.1.5): wie ein Export von vor „Protokoll löschen“ zum Löschvermerk steht.** Der Vermerk
 * nennt zwei prüfbare Stellen der gelöschten Kette: ihr Ende (letzte Laufnummer, Kopf-Hash) und – seit 1.1.5 – den
 * letzten Export ([LetzterExport]). Nur dort lässt sich die letzte Exportzeile per Hash mit der gelöschten Kette
 * verbinden; überall sonst ist „passt“ nicht belegbar.
 */
enum class Vorkettenabgleich {
    /**
     * Vollständig bis zur Löschung: die letzte Exportzeile ist das Ende der gelöschten Kette, oder sie ist der Anker
     * des letzten Exports und danach kam nur dessen eigener Exportvermerk.
     */
    PASST,

    /** Der Anker des letzten Exports stimmt, aber danach kamen noch weitere Zeilen (Zahl in `fehlend`). */
    LUECKE,

    /**
     * Ein älterer Export (oder ein Vermerk ohne Anker, vor 1.1.5): der Vermerk nennt seine letzte Zeile nicht – nicht
     * prüfbar; `fehlend` = Zeilen bis zum Ende der gelöschten Kette.
     */
    UNBELEGT,

    /** Gleiche Laufnummer wie eine genannte Stelle, aber anderer Hash – oder über das Ende hinaus: andere Kette. */
    WIDERSPRICHT,
}

/** Gesamturteil für die Seite (Reihenfolge = Vorrang). */
enum class Exporturteil {
    /** Keine Vigil-Exportdatei (Manifest oder Protokoll fehlt, ZIP unlesbar). */
    KEIN_EXPORT,

    /** Eine Datei passt nicht zum Manifest oder die Kette ist gebrochen (V-M6-05). */
    BRUCH,

    /** Signatur passt nicht zu diesem Gerät (fremdes Gerät, alter Schlüssel) – Inhalt nicht bestätigt. */
    SIGNATUR_PASST_NICHT,

    /** Signatur oder Kette nicht prüfbar (Schlüssel fehlt, unsignierter Export). */
    UNPRUEFBAR,

    /** Die Kette im Export endet mit einem Schreibabbruch (keine Manipulation). */
    ABBRUCH,

    /** Manifest, Signatur und Kette stimmen. */
    INTAKT,
}

/** Eine Datei, die nicht zum Manifest passt. */
data class Dateifehler(val name: String, val grund: String)

/** Eine archivierte Kette im Export (E-38/E-45): nur Verkettung geprüft (ihr Schlüssel ist verloren/archiviert). */
data class Archivbefund(val name: String, val zeilen: Int, val verkettung: Kettenbefund)

/**
 * Befund einer Exportprüfung (M6 Dl. 2, Seite `ExportPruefen`).
 *
 * @property mitSignatur die Kette wurde mit dem Schlüssel dieses Geräts (Signatur je Zeile, E-45) geprüft;
 *   `false` = nur Laufnummern und SHA-256-Verkettung (Signatur passt nicht oder Schlüssel fehlt).
 */
data class Exportbefund(
    val urteil: Exporturteil,
    val signatur: Signaturbefund,
    val dateifehler: List<Dateifehler>,
    val kette: Kettenbefund?,
    val mitSignatur: Boolean,
    val praefix: Praefixbefund,
    val zeilen: Int,
    val ersteN: Long?,
    val letzteN: Long?,
    val erstelltWandMs: Long?,
    val lagebericht: Boolean,
    val archive: List<Archivbefund>,
    val grund: String? = null,
)

/**
 * **Prüfung eines Exports am selben Gerät** (Plan §4.6, Inventur #65): rein, ohne Datei und ohne Zustand – sie liest
 * nur (E-7: kein Import). Schritte:
 * 1. Manifest lesen; je Datei SHA-256 vergleichen (fehlt, verändert, nicht im Manifest).
 * 2. Signatur: Signatur (E-45: ECDSA, vor 0.9.3 HMAC) über das Manifest mit dem Protokollschlüssel
 *    ([Exportformat.eingabe]). Ein Export der HMAC-Ära gilt als „alter Schlüssel“ (passt nicht), ein unsignierter
 *    als „nicht prüfbar“.
 * 3. Kette der enthaltenen Zeilen mit dem Kopf aus dem Export ([Kettenpruefung]) – mit Signatur, wenn der
 *    Schlüssel rechnet und zu diesem Export passt; passt schon die Signatur der ersten Zeile nicht
 *    (fremder/alter Schlüssel), nur Verkettung, und das Urteil bleibt „Signatur passt nicht“ – nie „intakt“.
 * 4. Präfix: jede Exportzeile mit Laufnummer in der heutigen Kette muss dort byte-gleich (gleicher Hash) stehen.
 * 5. Archive (E-38/E-45): nur Verkettung (ihr Schlüssel ist verloren bzw. archiviert).
 */
object Exportpruefung {
    fun pruefen(dateien: Map<String, ByteArray>, schluessel: ProtokollSchluessel?, heute: List<String>): Exportbefund {
        val manifest = dateien[Exportformat.MANIFEST]?.let { b ->
            runCatching { Exportformat.json.decodeFromString(Manifest.serializer(), String(b, Charsets.UTF_8)) }
                .getOrNull()
        }
        val protokoll = dateien[Exportformat.PROTOKOLL]
        if (manifest == null || protokoll == null || manifest.format != Exportformat.FORMAT) {
            return leer(if (manifest == null) "Manifest fehlt oder ist unlesbar" else "keine Vigil-Exportdatei")
        }
        val fehler = dateifehler(manifest, dateien)
        val signatur = signatur(dateien, schluessel)
        val zeilen = text(protokoll)
        val kopf = dateien[Exportformat.KOPF]?.let(::kopf)
        val (kette, mitSignatur) = kette(zeilen, kopf, schluessel, signatur)
        val gelesen = zeilen.mapNotNull(Kette::lesen)
        return Exportbefund(
            urteil = urteil(fehler, signatur, kette),
            signatur = signatur,
            dateifehler = fehler,
            kette = kette,
            mitSignatur = mitSignatur,
            praefix = praefix(gelesen, heute.filter { it.isNotEmpty() }.mapNotNull(Kette::lesen)),
            zeilen = zeilen.size,
            ersteN = gelesen.firstOrNull()?.n,
            letzteN = gelesen.lastOrNull()?.n,
            erstelltWandMs = manifest.erstelltWandMs,
            lagebericht = Exportformat.LAGE in dateien,
            archive = archive(dateien),
        )
    }

    /** Verhältnis der Exportzeilen [export] zur heutigen Kette [heute] (beide gelesen, älteste zuerst). */
    @Suppress("ReturnCount") // je Abweichung ein früher Ausstieg
    fun praefix(export: List<Kettenzeile>, heute: List<Kettenzeile>): Praefixbefund {
        if (export.isEmpty()) return Praefixbefund.Unbekannt("Export ohne lesbare Zeile")
        if (heute.isEmpty()) return Praefixbefund.Unbekannt("heutige Kette leer oder unlesbar")
        ausVorkette(export, heute.first())?.let { return it }
        // SA-06 (Fehlertestlauf 12.11.2026): weicht der Export ab oder liegt er vor der heutigen Kette, kann der nach
        // einer Kürzung weitergetragene Löschvermerk ihn der gelöschten Kette zuordnen.
        return when (val v = vergleich(export, heute)) {
            is Praefixbefund.Abweichend -> weitergetragen(export, heute, abweichend = true) ?: v
            is Praefixbefund.Vorher -> weitergetragen(export, heute, abweichend = false) ?: v
            else -> v
        }
    }

    /** Zeilenweiser Vergleich mit der heutigen Kette (Teil, vorher, abweichend). */
    @Suppress("ReturnCount") // je Abweichung ein früher Ausstieg
    private fun vergleich(export: List<Kettenzeile>, heute: List<Kettenzeile>): Praefixbefund {
        val jeN = heute.associateBy { it.n }
        val erste = heute.first().n
        val letzte = heute.last().n
        var verglichen = 0
        for (z in export) {
            val h = jeN[z.n]
            when {
                z.n < erste -> Unit
                z.n > letzte -> return Praefixbefund.Abweichend(z.n, "reicht über die heutige Kette hinaus")
                h == null || Kette.hash(h) != Kette.hash(z) ->
                    return Praefixbefund.Abweichend(z.n, "Zeile ${z.n} weicht von der heutigen ab")
                else -> verglichen++
            }
        }
        val ende = export.last()
        return when {
            verglichen > 0 -> Praefixbefund.Teil(ende.n)
            // Ganz vor der heutigen Kette: schließt sie lückenlos an, ist der Export ihr Vorgänger.
            ende.n + 1 == erste && heute.first().prev == Kette.hash(ende) -> Praefixbefund.Teil(ende.n)
            else -> Praefixbefund.Vorher(ende.n)
        }
    }

    /**
     * **SA-06 (Fehlertestlauf 12.11.2026):** ist die heutige Kette gekürzt, steht der Löschvermerk nicht mehr in
     * Zeile 1, sondern weitergetragen weiter hinten ([Kuerzung.neubeginnWeitertragen]). Jeder Export der heutigen
     * Kette enthält ihn (als Zeile 1 oder als Kopie); fehlt er im Export, stammt der Export aus der gelöschten
     * Kette – dann gilt derselbe Abgleich wie bei Zeile 1 ([vorkette]). Bei einem sonst „vorher“ liegenden Export
     * nur, wenn der Abgleich nicht widerspricht (ein alter Export der heutigen Kette aus 1.1.15 trägt keine Kopie).
     */
    private fun weitergetragen(
        export: List<Kettenzeile>,
        heute: List<Kettenzeile>,
        abweichend: Boolean
    ): Praefixbefund? {
        val vermerk = heute.firstOrNull { Neubeginn.ist(it) && it.n > 1L }
            ?.takeIf { v -> export.none { Neubeginn.ist(it) && it.inhalt == v.inhalt } }
        val ende = export.last()
        return vermerk?.let { vorkette(it, ende) }
            ?.takeIf { (abgleich, _) -> abweichend || abgleich != Vorkettenabgleich.WIDERSPRICHT }
            ?.let { (abgleich, fehlend) -> Praefixbefund.AusVorkette(ende.n, abgleich, fehlend) }
    }

    /**
     * Feature-Test 4 (1.1.4): beginnt die heutige Kette ([erste], Laufnummer 1) mit einem Löschvermerk und ist die
     * erste Exportzeile nicht dieser Vermerk, stammt der Export aus der gelöschten Kette – kein „abweichend ab 1“.
     */
    private fun ausVorkette(export: List<Kettenzeile>, erste: Kettenzeile): Praefixbefund? {
        if (erste.n != 1L || !Neubeginn.ist(erste) || Kette.hash(export.first()) == Kette.hash(erste)) return null
        val ende = export.last()
        val (abgleich, fehlend) = vorkette(erste, ende)
        return Praefixbefund.AusVorkette(ende.n, abgleich, fehlend)
    }

    /**
     * **N-B1 (Feature-Test 5, 1.1.5):** die letzte Exportzeile [ende] gegen den Löschvermerk [vermerk] – Regel siehe
     * [Vorkettenabgleich]. `tools/protokoll-pruefen.kts` (`--loeschvermerk`) rechnet dieselbe Regel; die Fixtures
     * `tools/testdaten/protokoll/geloescht-*.zip` prüft `ExportpruefungTest` gegen beide.
     */
    @Suppress("ReturnCount") // je Stelle des Vermerks ein früher Ausstieg
    fun vorkette(vermerk: Kettenzeile, ende: Kettenzeile): Pair<Vorkettenabgleich, Long?> {
        val letzteN = Neubeginn.letzteN(vermerk)
        val kopf = Neubeginn.kopfHash(vermerk)
        if (letzteN == null || kopf == null) return Vorkettenabgleich.UNBELEGT to null
        val h = Kette.hash(ende)
        val anker = Neubeginn.letzterExport(vermerk)
        return when {
            ende.n > letzteN -> Vorkettenabgleich.WIDERSPRICHT to null
            ende.n == letzteN && h == kopf -> Vorkettenabgleich.PASST to 0L
            ende.n == letzteN -> Vorkettenabgleich.WIDERSPRICHT to null
            anker != null && ende.n == anker.bisN -> when {
                h != anker.kopfHash -> Vorkettenabgleich.WIDERSPRICHT to null
                // Danach kam der eigene Exportvermerk – und ggf. weitere Zeilen, die im Export fehlen.
                letzteN - ende.n <= 1 -> Vorkettenabgleich.PASST to 0L
                else -> Vorkettenabgleich.LUECKE to letzteN - ende.n - 1
            }
            else -> Vorkettenabgleich.UNBELEGT to letzteN - ende.n
        }
    }

    private fun dateifehler(m: Manifest, dateien: Map<String, ByteArray>): List<Dateifehler> {
        val genannt = m.dateien.associateBy { it.name }
        val ausManifest = m.dateien.mapNotNull { e ->
            val b = dateien[e.name]
            when {
                b == null -> Dateifehler(e.name, "fehlt")
                Exportformat.sha256(b) != e.sha256 || b.size.toLong() != e.bytes ->
                    Dateifehler(e.name, "verändert (SHA-256 passt nicht)")
                else -> null
            }
        }
        val fremd = (dateien.keys - genannt.keys - setOf(Exportformat.MANIFEST, Exportformat.SIGNATUR))
            .sorted().map { Dateifehler(it, "nicht im Manifest") }
        return ausManifest + fremd
    }

    @Suppress("ReturnCount") // fehlt, unlesbar, alt/unsigniert, Verfahren, Schlüssel, Ergebnis
    private fun signatur(dateien: Map<String, ByteArray>, schluessel: ProtokollSchluessel?): Signaturbefund {
        val manifest = dateien[Exportformat.MANIFEST] ?: return Signaturbefund.FEHLT
        val roh = dateien[Exportformat.SIGNATUR] ?: return Signaturbefund.FEHLT
        val s = runCatching {
            Exportformat.json.decodeFromString(Exportsignatur.serializer(), String(roh, Charsets.UTF_8))
        }.getOrNull() ?: return Signaturbefund.FEHLT
        if (s.signatur == null) {
            // Unsigned (E-38-Lage) oder alt (HMAC vor E-45): ein alter HMAC-Schlüssel ⇒ passt nicht.
            val alt = runCatching {
                Exportformat.json.decodeFromString(AlteSignatur.serializer(), String(roh, Charsets.UTF_8))
            }.getOrNull()
            return if (alt?.mac != null) Signaturbefund.PASST_NICHT else Signaturbefund.NICHT_PRUEFBAR
        }
        if (s.verfahren != Exportformat.VERFAHREN) return Signaturbefund.PASST_NICHT
        val ok = schluessel?.let { Kette.signaturPruefen(it, Exportformat.eingabe(manifest), s.signatur) }
        return when {
            ok == null -> Signaturbefund.NICHT_PRUEFBAR
            !ok -> Signaturbefund.PASST_NICHT
            else -> Signaturbefund.GUELTIG
        }
    }

    /** Mit Signatur, solange der Schlüssel zu diesem Export passt; sonst nur Verkettung (siehe Klasse). */
    @Suppress("ReturnCount") // ohne Schlüssel, fremder Schlüssel, Ergebnis
    private fun kette(
        zeilen: List<String>,
        kopf: Kettenkopf?,
        schluessel: ProtokollSchluessel?,
        signatur: Signaturbefund,
    ): Pair<Kettenbefund, Boolean> {
        val ohne = { Kettenpruefung.pruefen(zeilen, kopf, null) to false }
        // SA-02 (1.1.16): auch ein unsignierter Export (signatur.json ohne Signatur) wird mit dem Schlüssel geprüft,
        // solange die erste Zeile zu ihm passt – bis 1.1.15 prüfte ihn die App dann nur auf Verkettung, und ein
        // umgeschriebener Export mit neu gerechneten Hashes galt als „nicht prüfbar“ statt als Bruch.
        if (schluessel == null) return ohne()
        val erste = zeilen.firstOrNull()?.let(Kette::lesen)
        val fremd = signatur != Signaturbefund.GUELTIG && erste != null &&
            Kette.signaturPruefen(schluessel, Kette.rumpf(erste), Kette.auth(erste) ?: "") != true
        if (fremd) return ohne()
        val mit = Kettenpruefung.pruefen(zeilen, kopf, schluessel)
        return if (mit is Kettenbefund.Unpruefbar) ohne() else mit to true
    }

    private fun urteil(fehler: List<Dateifehler>, signatur: Signaturbefund, kette: Kettenbefund): Exporturteil = when {
        fehler.isNotEmpty() || kette is Kettenbefund.Bruch -> Exporturteil.BRUCH
        signatur == Signaturbefund.PASST_NICHT -> Exporturteil.SIGNATUR_PASST_NICHT
        signatur != Signaturbefund.GUELTIG || kette is Kettenbefund.Unpruefbar -> Exporturteil.UNPRUEFBAR
        kette is Kettenbefund.Abbruch -> Exporturteil.ABBRUCH
        else -> Exporturteil.INTAKT
    }

    private fun archive(dateien: Map<String, ByteArray>): List<Archivbefund> =
        dateien.keys.filter { it.startsWith(Exportformat.ARCHIV) && it.endsWith(".jsonl") }.sorted().map { name ->
            val zeilen = text(dateien.getValue(name))
            val kopf = dateien[name.removeSuffix(".jsonl") + ".kopf.json"]?.let(::kopf)
            Archivbefund(name.removePrefix(Exportformat.ARCHIV), zeilen.size, Kettenpruefung.pruefen(zeilen, kopf))
        }

    private fun kopf(b: ByteArray): Kettenkopf? = runCatching {
        Exportformat.json.decodeFromString(Exportkopf.serializer(), String(b, Charsets.UTF_8))
    }.getOrNull()?.let { Kettenkopf(it.n, it.hash) }

    private fun text(b: ByteArray): List<String> =
        String(b, Charsets.UTF_8).split('\n').dropLastWhile { it.isEmpty() }

    private fun leer(grund: String) = Exportbefund(
        urteil = Exporturteil.KEIN_EXPORT,
        signatur = Signaturbefund.FEHLT,
        dateifehler = emptyList(),
        kette = null,
        mitSignatur = false,
        praefix = Praefixbefund.Unbekannt(grund),
        zeilen = 0,
        ersteN = null,
        letzteN = null,
        erstelltWandMs = null,
        lagebericht = false,
        archive = emptyList(),
        grund = grund,
    )
}
