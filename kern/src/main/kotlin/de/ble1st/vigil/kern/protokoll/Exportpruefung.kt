package de.ble1st.vigil.kern.protokoll

/** Ergebnis der Signaturprüfung eines Exports. */
enum class Signaturbefund {
    /** HMAC mit dem Protokollschlüssel dieses Geräts stimmt: das Manifest ist seit dem Export unverändert. */
    GUELTIG,

    /** HMAC stimmt nicht: fremdes Gerät, alter Schlüssel (E-38) oder Manifest/Signatur verändert. */
    PASST_NICHT,

    /** Der Schlüssel rechnet jetzt nicht (E-38-Lage) oder der Export wurde ohne Signatur geschrieben. */
    NICHT_PRUEFBAR,

    /** `signatur.json` fehlt oder ist unlesbar. */
    FEHLT,
}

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

/** Eine archivierte Kette im Export (E-38): nur Verkettung geprüft (ihr Schlüssel ist verloren). */
data class Archivbefund(val name: String, val zeilen: Int, val verkettung: Kettenbefund)

/**
 * Befund einer Exportprüfung (M6 Dl. 2, Seite `ExportPruefen`).
 *
 * @property mitMac die Kette wurde mit dem Schlüssel dieses Geräts (MAC je Zeile) geprüft; `false` = nur Laufnummern
 *   und SHA-256-Verkettung (Signatur passt nicht oder Schlüssel fehlt).
 */
data class Exportbefund(
    val urteil: Exporturteil,
    val signatur: Signaturbefund,
    val dateifehler: List<Dateifehler>,
    val kette: Kettenbefund?,
    val mitMac: Boolean,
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
 * 2. Signatur: HMAC über das Manifest mit dem Protokollschlüssel ([Exportformat.eingabe]).
 * 3. Kette der enthaltenen Zeilen mit dem Kopf aus dem Export ([Kettenpruefung]) – mit MAC, wenn der Schlüssel
 *    rechnet und zu diesem Export passt; passt schon die MAC der ersten Zeile nicht (fremder/alter Schlüssel), nur
 *    Verkettung, und das Urteil bleibt „Signatur passt nicht“ – nie „intakt“.
 * 4. Präfix: jede Exportzeile mit Laufnummer in der heutigen Kette muss dort byte-gleich (gleicher Hash) stehen.
 * 5. Archive (E-38): nur Verkettung.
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
        val (kette, mitMac) = kette(zeilen, kopf, schluessel, signatur)
        val gelesen = zeilen.mapNotNull(Kette::lesen)
        return Exportbefund(
            urteil = urteil(fehler, signatur, kette),
            signatur = signatur,
            dateifehler = fehler,
            kette = kette,
            mitMac = mitMac,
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

    @Suppress("ReturnCount") // fehlt, unlesbar, Urteil
    private fun signatur(dateien: Map<String, ByteArray>, schluessel: ProtokollSchluessel?): Signaturbefund {
        val manifest = dateien[Exportformat.MANIFEST] ?: return Signaturbefund.FEHLT
        val s = dateien[Exportformat.SIGNATUR]?.let { b ->
            runCatching { Exportformat.json.decodeFromString(Exportsignatur.serializer(), String(b, Charsets.UTF_8)) }
                .getOrNull()
        } ?: return Signaturbefund.FEHLT
        val soll = schluessel?.let { Kette.mac(it, Exportformat.eingabe(manifest)) }
        return when {
            s.mac == null || soll == null -> Signaturbefund.NICHT_PRUEFBAR
            s.verfahren != Exportformat.VERFAHREN || !gleich(soll, s.mac) -> Signaturbefund.PASST_NICHT
            else -> Signaturbefund.GUELTIG
        }
    }

    /** Mit MAC, solange der Schlüssel zu diesem Export passt; sonst nur Verkettung (siehe Klassenbeschreibung). */
    @Suppress("ReturnCount") // ohne Schlüssel, fremder Schlüssel, Ergebnis
    private fun kette(
        zeilen: List<String>,
        kopf: Kettenkopf?,
        schluessel: ProtokollSchluessel?,
        signatur: Signaturbefund,
    ): Pair<Kettenbefund, Boolean> {
        val ohne = { Kettenpruefung.pruefen(zeilen, kopf, null) to false }
        if (schluessel == null || signatur == Signaturbefund.NICHT_PRUEFBAR) return ohne()
        val erste = zeilen.firstOrNull()?.let(Kette::lesen)
        val fremd = signatur != Signaturbefund.GUELTIG && erste != null &&
            Kette.mac(schluessel, Kette.rumpf(erste)) != erste.mac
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

    /** Zeitkonstanter Vergleich der Base64-Texte. */
    private fun gleich(a: String, b: String): Boolean =
        java.security.MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    private fun leer(grund: String) = Exportbefund(
        urteil = Exporturteil.KEIN_EXPORT,
        signatur = Signaturbefund.FEHLT,
        dateifehler = emptyList(),
        kette = null,
        mitMac = false,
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
