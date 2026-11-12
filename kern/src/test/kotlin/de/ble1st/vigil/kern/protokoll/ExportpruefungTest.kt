package de.ble1st.vigil.kern.protokoll

import de.ble1st.vigil.testing.Eigenschaft
import de.ble1st.vigil.testing.FakeProtokollDatei
import de.ble1st.vigil.testing.FakeProtokollSchluessel
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.int
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** M6 Dl. 2: signierter Export und Prüfung am selben Gerät (Plan §4.6, #65), Eigenschaften PX-1, PX-2. */
class ExportpruefungTest {
    private val schluessel = FakeProtokollSchluessel()

    /** Eine Kette aus [anzahl] Zeilen über dem Dateivertrag (Schreiber wie die App). */
    private class Welt(val schluessel: ProtokollSchluessel) {
        val datei = FakeProtokollDatei()
        val schreiber = Protokollschreiber(datei, schluessel)
        private var i = 0

        fun schreiben(anzahl: Int) = repeat(anzahl) {
            i++
            val e = Eintrag(Eintragstyp.REAKTION, 1_000L + i, 10L + i, "Zeile $i äöü \"x\"")
            check(schreiber.eintragen(e).isSuccess)
        }

        /**
         * N-B1 (1.1.5): Export wie am Gerät – danach die Zeile „Export geschrieben (… bis Laufnummer n …)“
         * (`Exportdienst` über [Exportformat.vermerk]).
         */
        fun exportMitVermerk(): Map<String, ByteArray> {
            val bis = datei.kopf()?.n
            val e = export()
            val v = Exportformat.vermerk("signiert", datei.inhalt.size, bis, 0, "b87198810a78" + "0".repeat(52))
            check(schreiber.eintragen(Eintraege.text(Eintragstyp.SICHERHEIT, 1_500L + i, 15L + i, v)).isSuccess)
            return e
        }

        /** „Protokoll löschen“ wie `DatenProtokoll.loeschen`: Bestand, leeren, Vermerk als erste Zeile. */
        fun loeschen(): Kettenzeile {
            val bestand = Neubeginn.bestand(datei.zeilen(), datei.kopf(), 0, listOf(Neubeginn.SPERRVERLAUF))
            datei.inhalt.clear()
            datei.gespeicherterKopf = null
            check(schreiber.eintragen(Neubeginn.eintrag(Neubeginn.text(bestand), 2_000L, 20L)).isSuccess)
            return Kette.lesen(datei.inhalt.first())!!
        }

        fun rohzeilen(): ByteArray = datei.inhalt.joinToString("") { it + "\n" }.toByteArray(Charsets.UTF_8)

        fun kopf(): ByteArray = datei.kopf()!!.let { k ->
            Exportformat.json.encodeToString(Exportkopf.serializer(), Exportkopf(1, k.n, k.hash)).toByteArray()
        }

        fun export(mitSchluessel: ProtokollSchluessel = schluessel, extra: Map<String, ByteArray> = emptyMap()) =
            Exportformat.zusammenstellen(
                mapOf(Exportformat.PROTOKOLL to rohzeilen(), Exportformat.KOPF to kopf(), Exportformat.LAGE to LAGE) +
                    extra,
                WAND,
                mitSchluessel,
            )
    }

    private fun pruefen(export: Map<String, ByteArray>, w: Welt, s: ProtokollSchluessel? = schluessel) =
        Exportpruefung.pruefen(export, s, w.datei.zeilen())

    @Test
    fun `frischer Export ist INTAKT, Signatur gueltig, Teil der heutigen Kette`() {
        val w = Welt(schluessel)
        w.schreiben(7)
        val b = pruefen(w.export(), w)
        assertEquals(Exporturteil.INTAKT, b.urteil)
        assertEquals(Signaturbefund.GUELTIG, b.signatur)
        assertEquals(Kettenbefund.Intakt(7), b.kette)
        assertTrue(b.mitSignatur)
        assertEquals(Praefixbefund.Teil(7), b.praefix)
        assertTrue(b.lagebericht)
        assertEquals(1L to 7L, b.ersteN to b.letzteN)
    }

    /**
     * **Feature-Test 4 (1.1.4):** nach „Protokoll löschen“ beginnt die heutige Kette mit dem Löschvermerk. Ein Export
     * von vorher ist dann nicht „abweichend ab 1“, sondern „vor der Löschung“ – und passt genau zum Vermerk, wenn er
     * bis zur letzten gelöschten Zeile reicht (Laufnummer und Kopf-Hash). Ein Export von danach ist wie immer Teil der
     * Kette.
     */
    @Test
    fun `Export vor Protokoll loeschen - passt zum Neubeginn statt abweichend`() {
        val w = Welt(schluessel)
        w.schreiben(5)
        val frueh = w.export()
        w.schreiben(3)
        val voll = w.export()
        val bestand = Neubeginn.bestand(w.datei.zeilen(), w.datei.kopf(), 0, listOf(Neubeginn.SPERRVERLAUF))
        w.datei.inhalt.clear()
        w.datei.gespeicherterKopf = null
        check(w.schreiber.eintragen(Neubeginn.eintrag(Neubeginn.text(bestand), 2_000L, 20L)).isSuccess)
        w.schreiben(2)
        assertEquals(Praefixbefund.AusVorkette(8, Vorkettenabgleich.PASST, 0L), pruefen(voll, w).praefix)
        // Ein älterer Export: der Vermerk nennt Laufnummer 5 nicht (ohne Exportzeile kein Anker) – 3 Zeilen fehlen.
        assertEquals(Praefixbefund.AusVorkette(5, Vorkettenabgleich.UNBELEGT, 3L), pruefen(frueh, w).praefix)
        assertEquals(Exporturteil.INTAKT, pruefen(voll, w).urteil)
        assertEquals(Praefixbefund.Teil(3), pruefen(w.export(), w).praefix)
        // Der Vermerk selbst: Zahlen und Hash, keine Inhalte der gelöschten Zeilen.
        val vermerk = Kette.lesen(w.datei.inhalt.first())!!
        assertEquals(8L, Neubeginn.letzteN(vermerk))
        assertFalse("Zeile 1" in vermerk.inhalt)
        assertTrue(vermerk.inhalt.endsWith("archivierte Ketten 0) – mit gelöscht: Sperrverlauf"), vermerk.inhalt)
    }

    /**
     * SA-06 (Fehlertestlauf 12.11.2026): nach einer Kürzung steht der Löschvermerk nicht mehr in Zeile 1, sondern
     * weitergetragen weiter hinten – ein Export der gelöschten Kette wird trotzdem ihr zugeordnet (statt „vorher“ bzw.
     * „abweichend“); ein Export der heutigen, gekürzten Kette bleibt Teil von ihr.
     */
    @Test
    fun `SA-06 gekuerzte heutige Kette - weitergetragener Vermerk ordnet den alten Export zu`() {
        val w = Welt(schluessel)
        w.schreiben(8)
        val voll = w.export()
        w.loeschen()
        w.schreiben(12)
        assertEquals(true, w.schreiber.kuerzen(behalten = 4, wandMs = 5_000L, laufMs = 50L).getOrThrow())
        val heute = w.datei.inhalt.mapNotNull(Kette::lesen)
        assertTrue(heute.first().n > 1L && heute.any { Neubeginn.ist(it) }, "$heute")
        assertEquals(Praefixbefund.AusVorkette(8, Vorkettenabgleich.PASST, 0L), pruefen(voll, w).praefix)
        assertTrue(pruefen(w.export(), w).praefix is Praefixbefund.Teil, "${pruefen(w.export(), w).praefix}")
        // Dritter Fehlertestlauf: ein fremder Export (andere Kette, gleiche Laufnummern) widerspricht dem Vermerk –
        // die genauere Angabe „abweichend ab Zeile …“ bleibt stehen.
        val fremd = Welt(schluessel).also { it.schreiben(14) }.export()
        assertTrue(pruefen(fremd, w).praefix is Praefixbefund.Abweichend, "${pruefen(fremd, w).praefix}")
    }

    /**
     * **N-B1 (Feature-Test 5, 1.1.5):** am Gerät zieht jeder Export die Zeile „Export geschrieben …“ nach sich – ein
     * Export direkt vor „Protokoll löschen“ endete deshalb immer eine Zeile vor der gelöschten Kette und passte nie
     * (1.1.4: `AusVorkette(bisN=230, passt=false)`). Jetzt nennt der Vermerk den Anker des letzten Exports.
     */
    @Test
    fun `N-B1 Export direkt vor dem Loeschen passt, danach nur sein Exportvermerk`() {
        val w = Welt(schluessel)
        w.schreiben(5)
        val export = w.exportMitVermerk()
        val vermerk = w.loeschen()
        assertEquals(6L, Neubeginn.letzteN(vermerk))
        val anker = Neubeginn.letzterExport(vermerk)!!
        assertEquals(5L, anker.bisN)
        val ende = Kette.lesen(String(export.getValue(Exportformat.PROTOKOLL)).trim().lines().last())!!
        assertEquals(Kette.hash(ende), anker.kopfHash)
        w.schreiben(2)
        val b = pruefen(export, w)
        assertEquals(Praefixbefund.AusVorkette(5, Vorkettenabgleich.PASST, 0L), b.praefix)
        assertEquals(Exporturteil.INTAKT, b.urteil)
        val teil = ", letzter Export bis Laufnummer 5 mit Kopf-Hash ${anker.kopfHash})"
        assertTrue(teil in vermerk.inhalt, vermerk.inhalt)
    }

    @Test
    fun `N-B1 letzter Export mit vielen Folgezeilen - Luecke mit Zahl, aelterer Export nicht pruefbar`() {
        val w = Welt(schluessel)
        w.schreiben(3)
        val alt = w.exportMitVermerk() // bis 3, Vermerk #4
        w.schreiben(2)
        val letzter = w.exportMitVermerk() // bis 6, Vermerk #7
        w.schreiben(12) // #8 … #19
        w.loeschen()
        // Der letzte Export: Anker stimmt, aber danach kamen außer seinem Vermerk noch 12 Zeilen.
        assertEquals(Praefixbefund.AusVorkette(6, Vorkettenabgleich.LUECKE, 12L), pruefen(letzter, w).praefix)
        // Ein älterer Export gilt nie als vollständig: der Vermerk nennt Laufnummer 3 nicht, 16 Zeilen folgten.
        assertEquals(Praefixbefund.AusVorkette(3, Vorkettenabgleich.UNBELEGT, 16L), pruefen(alt, w).praefix)
    }

    @Test
    fun `N-B1 fremde Kette - gleiche Laufnummer wie Anker oder Ende, anderer Hash, oder darueber hinaus`() {
        val w = Welt(schluessel)
        w.schreiben(5)
        w.exportMitVermerk() // bis 5, Vermerk #6
        w.loeschen()
        val fremd = Welt(FakeProtokollSchluessel.fremd()) // andere Signaturen, damit andere Hashes
        fremd.schreiben(5)
        val beiAnker = fremd.export() // endet bei 5 = Anker
        assertEquals(Praefixbefund.AusVorkette(5, Vorkettenabgleich.WIDERSPRICHT, null), pruefen(beiAnker, w).praefix)
        fremd.schreiben(1)
        val beiEnde = fremd.export() // endet bei 6 = Ende der gelöschten Kette
        assertEquals(Praefixbefund.AusVorkette(6, Vorkettenabgleich.WIDERSPRICHT, null), pruefen(beiEnde, w).praefix)
        fremd.schreiben(3)
        val darueber = fremd.export() // 9 > 6
        assertEquals(Praefixbefund.AusVorkette(9, Vorkettenabgleich.WIDERSPRICHT, null), pruefen(darueber, w).praefix)
    }

    @Test
    fun `N-B1 Vermerk von 1_1_4 ohne Anker - Export eine Zeile davor ist nicht pruefbar, nie passt`() {
        val w = Welt(schluessel)
        w.schreiben(5)
        val export = w.exportMitVermerk()
        val b = Neubeginn.bestand(w.datei.zeilen(), w.datei.kopf(), 0).copy(export = null)
        w.datei.inhalt.clear()
        w.datei.gespeicherterKopf = null
        check(w.schreiber.eintragen(Neubeginn.eintrag(Neubeginn.text(b), 2_000L, 20L)).isSuccess)
        assertEquals(Praefixbefund.AusVorkette(5, Vorkettenabgleich.UNBELEGT, 1L), pruefen(export, w).praefix)
        val unlesbar = Kette.lesen(w.datei.inhalt.first())!!.copy(inhalt = Neubeginn.UNLESBAR)
        val ende = Kette.lesen(String(export.getValue(Exportformat.PROTOKOLL)).trim().lines().last())!!
        assertEquals(Vorkettenabgleich.UNBELEGT to null, Exportpruefung.vorkette(unlesbar, ende))
    }

    @Test
    fun `N-B1 Exportzeile - Form und Laufnummer, andere Zeilen ohne Anker`() {
        val v = Exportformat.vermerk("signiert", 230, 230L, 0, "b87198810a78" + "f".repeat(52))
        assertEquals(
            "Export geschrieben (signiert, 230 Zeilen bis Laufnummer 230, 0 Archive, Manifest b87198810a78…)",
            v,
        )
        fun zeile(typ: Eintragstyp, inhalt: String) = Kettenzeile(1, 1, 1, typ.name, inhalt, Kette.ANFANG, sig = "x")
        assertEquals(230L, Exportformat.vermerkBis(zeile(Eintragstyp.SICHERHEIT, v)))
        val ohne = Exportformat.vermerk("OHNE Signatur (Protokollschlüssel rechnet nicht)", 3, 3L, 1, "ab".repeat(32))
        assertEquals(3L, Exportformat.vermerkBis(zeile(Eintragstyp.SICHERHEIT, ohne)))
        val leer = Exportformat.vermerk("x", 0, null, 0, "")
        assertEquals(null, Exportformat.vermerkBis(zeile(Eintragstyp.SICHERHEIT, leer)))
        assertEquals(null, Exportformat.vermerkBis(zeile(Eintragstyp.BERICHT, v)))
        val fremd = "Vigil-PIN falsch (bis Laufnummer 3, x)"
        assertEquals(null, Exportformat.vermerkBis(zeile(Eintragstyp.SICHERHEIT, fremd)))
    }

    /**
     * **N-B1, Gleichlauf mit dem PC-Werkzeug:** dieselben Fixtures wie `tools/protokoll-pruefen-selbsttest.sh`
     * (`--loeschvermerk`) ergeben am Gerät dieselben Stufen und Zahlen.
     */
    @Test
    fun `N-B1 Fixtures des PC-Werkzeugs - gleiche Stufen wie tools protokoll-pruefen`() {
        fun zeilen(name: String): List<Kettenzeile> {
            val datei = generateSequence(java.io.File("").absoluteFile) { it.parentFile }
                .map { java.io.File(it, "tools/testdaten/protokoll/$name") }.first { it.isFile }
            java.util.zip.ZipInputStream(datei.inputStream()).use { zip ->
                generateSequence { zip.nextEntry }.forEach { e ->
                    if (e.name == Exportformat.PROTOKOLL) {
                        return String(zip.readBytes(), Charsets.UTF_8).lines().filter { it.isNotEmpty() }
                            .map { Kette.lesen(it)!! }
                    }
                }
            }
            error("$name ohne ${Exportformat.PROTOKOLL}")
        }
        fun abgleich(export: String, bezug: String) =
            Exportpruefung.vorkette(zeilen(bezug).first(), zeilen(export).last())
        assertEquals(Vorkettenabgleich.PASST to 0L, abgleich("intakt-sig.zip", "geloescht-nach-export.zip"))
        assertEquals(Vorkettenabgleich.PASST to 0L, abgleich("intakt-sig.zip", "geloescht-neue-kette.zip"))
        assertEquals(Vorkettenabgleich.LUECKE to 3L, abgleich("intakt-sig.zip", "geloescht-luecke.zip"))
        assertEquals(Vorkettenabgleich.UNBELEGT to 3L, abgleich("vor-loeschen-frueh.zip", "geloescht-nach-export.zip"))
        val fremd = abgleich("intakt-mac-alt.zip", "geloescht-nach-export.zip")
        assertEquals(Vorkettenabgleich.WIDERSPRICHT to null, fremd)
    }

    @Test
    fun `fremder oder alter Schluessel - Signatur passt nicht, Kette nur verkettet geprueft`() {
        val w = Welt(schluessel)
        w.schreiben(4)
        val fremd = FakeProtokollSchluessel.fremd()
        val b = pruefen(w.export(), w, fremd)
        assertEquals(Exporturteil.SIGNATUR_PASST_NICHT, b.urteil)
        assertEquals(Kettenbefund.Intakt(4), b.kette)
        assertFalse(b.mitSignatur)
    }

    @Test
    fun `Schluessel fehlt oder Export ohne Signatur - UNPRUEFBAR, nie INTAKT`() {
        val w = Welt(schluessel)
        w.schreiben(3)
        assertEquals(Exporturteil.UNPRUEFBAR, pruefen(w.export(), w, FakeProtokollSchluessel(fehlt = true)).urteil)
        assertEquals(Exporturteil.UNPRUEFBAR, pruefen(w.export(), w, null).urteil)
        val ohne = w.export(mitSchluessel = FakeProtokollSchluessel(fehlt = true))
        val b = pruefen(ohne, w)
        assertEquals(Signaturbefund.NICHT_PRUEFBAR, b.signatur)
        assertEquals(Exporturteil.UNPRUEFBAR, b.urteil)
    }

    /**
     * SA-02 (1.1.16): ein unsignierter Export (signatur.json ohne Signatur) mit umgeschriebener Zeile, Hashes und Kopf
     * neu gerechnet, ist mit dem Schlüssel ein BRUCH – bis 1.1.15 prüfte die App ihn nur auf Verkettung („nicht
     * prüfbar“). Unverändert bleibt er UNPRUEFBAR (die Signatur über das Manifest fehlt).
     */
    @Test
    fun `SA-02 unsignierter Export wird mit dem Schluessel geprueft - Umschreiben ist ein BRUCH`() {
        val w = Welt(schluessel)
        w.schreiben(4)
        val ohneSignatur = FakeProtokollSchluessel(fehlt = true)
        assertEquals(Exporturteil.UNPRUEFBAR, pruefen(w.export(mitSchluessel = ohneSignatur), w).urteil)
        var prev = Kette.ANFANG
        val umgeschrieben = w.datei.inhalt.mapIndexed { i, roh ->
            val z = Kette.lesen(roh)!!.let { if (i == 1) it.copy(inhalt = "umgeschrieben") else it }.copy(prev = prev)
            prev = Kette.hash(z)
            z
        }
        val kopf = Exportkopf(1, umgeschrieben.last().n, Kette.hash(umgeschrieben.last()))
        val export = Exportformat.zusammenstellen(
            mapOf(
                Exportformat.PROTOKOLL to umgeschrieben.joinToString("") { Kette.text(it) + "\n" }.toByteArray(),
                Exportformat.KOPF to Exportformat.json.encodeToString(Exportkopf.serializer(), kopf).toByteArray(),
                Exportformat.LAGE to LAGE,
            ),
            WAND,
            ohneSignatur,
        )
        val b = pruefen(export, w)
        assertEquals(Signaturbefund.NICHT_PRUEFBAR, b.signatur)
        assertEquals(Exporturteil.BRUCH, b.urteil) { "${b.kette}" }
    }

    @Test
    fun `kein Export, fremde Datei, fehlende Datei`() {
        val w = Welt(schluessel)
        w.schreiben(2)
        assertEquals(Exporturteil.KEIN_EXPORT, pruefen(emptyMap(), w).urteil)
        assertEquals(Exporturteil.KEIN_EXPORT, pruefen(mapOf("x" to byteArrayOf(1)), w).urteil)
        val zusatz = w.export() + ("beilage.txt" to "hallo".toByteArray())
        val b = pruefen(zusatz, w)
        assertEquals(Exporturteil.BRUCH, b.urteil)
        assertEquals(listOf(Dateifehler("beilage.txt", "nicht im Manifest")), b.dateifehler)
        val ohneLage = w.export() - Exportformat.LAGE
        assertEquals(Dateifehler(Exportformat.LAGE, "fehlt"), pruefen(ohneLage, w).dateifehler.single())
    }

    /**
     * PX-1: Export → Prüfen am selben Gerät ⇒ INTAKT und Signatur gültig; **jede** Byte-Änderung in einer
     * Protokollzeile ⇒ BRUCH (Manifest-Fehler und/oder Kettenbruch). Wer zusätzlich Manifest und Signatur neu
     * schreibt (ohne den Schlüssel), kommt nie zu INTAKT.
     */
    @Test
    fun `PX-1 Export intakt, jede Byte-Aenderung in einer Zeile BRUCH oder Manifest-Fehler`() = Eigenschaft.fuerAlle(
        Arb.int(1, 25),
        Arb.int(0, 10_000),
        Arb.int(1, 255),
        Arb.boolean(),
        durchlaeufe = 1_000,
    ) { anzahl, wo, delta, neuSigniert ->
        val w = Welt(schluessel)
        w.schreiben(anzahl)
        val export = w.export()
        assertEquals(Exporturteil.INTAKT, pruefen(export, w).urteil)
        val roh = export.getValue(Exportformat.PROTOKOLL).copyOf()
        // Nur Bytes innerhalb einer Zeile (nicht das Zeilenende selbst).
        val stellen = roh.indices.filter { roh[it] != '\n'.code.toByte() }
        val i = stellen[wo % stellen.size]
        roh[i] = (roh[i] + delta).toByte()
        val inhalt = export - Exportformat.MANIFEST - Exportformat.SIGNATUR + (Exportformat.PROTOKOLL to roh)
        val manipuliert = if (neuSigniert) {
            Exportformat.zusammenstellen(inhalt, WAND, FakeProtokollSchluessel.fremd())
        } else {
            export + (Exportformat.PROTOKOLL to roh)
        }
        val b = pruefen(manipuliert, w)
        assertNotEquals(Exporturteil.INTAKT, b.urteil) { "Stelle $i delta $delta neu=$neuSigniert" }
        if (!neuSigniert) {
            assertEquals(Exporturteil.BRUCH, b.urteil)
            assertTrue(b.dateifehler.any { it.name == Exportformat.PROTOKOLL })
            assertInstanceOf(Kettenbefund.Bruch::class.java, b.kette) { "Stelle $i: ${b.kette}" }
        }
    }

    /**
     * PX-2: Ein Export ist Präfix der Kette – auch nachdem weitere Zeilen geschrieben (und gekürzt) wurden; eine
     * geänderte heutige Zeile im überlappenden Bereich zeigt „abweichend ab n“.
     */
    @Test
    fun `PX-2 Export bleibt Praefix der weiter geschriebenen Kette`() = Eigenschaft.fuerAlle(
        Arb.int(1, 30),
        Arb.int(0, 40),
        Arb.boolean(),
        durchlaeufe = 500,
    ) { vorher, nachher, kuerzen ->
        val w = Welt(schluessel)
        w.schreiben(vorher)
        val export = w.export()
        w.schreiben(nachher)
        if (kuerzen) w.schreiber.kuerzen(maxOf(1, (vorher + nachher) / 2), 9L, 9L)
        val b = pruefen(export, w)
        assertEquals(Exporturteil.INTAKT, b.urteil)
        val p = b.praefix
        assertTrue(p == Praefixbefund.Teil(vorher.toLong()) || p == Praefixbefund.Vorher(vorher.toLong())) { "$p" }
        if (!kuerzen) assertEquals(Praefixbefund.Teil(vorher.toLong()), p)
        // Heutige Zeile 1 verändert (ohne Kürzung im Bereich): abweichend ab 1.
        if (!kuerzen) {
            val z = Kette.lesen(w.datei.inhalt[0])!!
            w.datei.inhalt[0] = Kette.text(z.copy(inhalt = z.inhalt + "!"))
            assertEquals(1L, (pruefen(export, w).praefix as Praefixbefund.Abweichend).abN)
        }
    }

    /**
     * **E-45:** Ein Export der HMAC-Ära (vor 0.9.3: `mac` + Verfahren „HMAC-SHA256“, HMAC-Zeilen) ist am selben
     * Gerät **„Signatur passt nicht“** (alter Schlüssel) – nie „nicht prüfbar“ und nie „intakt“; seine Kette
     * wird nur verkettet geprüft. Derselbe alte Export **ohne** Signatur (E-38-Lage damals) ist „nicht prüfbar“.
     */
    @Test
    fun `alter HMAC-Export vor E-45 - Signatur passt nicht, Kette nur verkettet, unsigniert unpruefbar`() {
        val (zeilen, kopf) = legacyZeilen(4)
        val roh = zeilen.joinToString("") { it + "\n" }.toByteArray(Charsets.UTF_8)
        val kopfBytes = Exportformat.json.encodeToString(
            Exportkopf.serializer(),
            Exportkopf(1, kopf.n, kopf.hash),
        ).toByteArray(Charsets.UTF_8)
        val inhalt = mapOf(
            Exportformat.PROTOKOLL to roh,
            Exportformat.KOPF to kopfBytes,
            Exportformat.LAGE to LAGE,
        )
        val manifest = Exportformat.text(Exportformat.manifest(inhalt, WAND))
        val mac = javax.crypto.Mac.getInstance("HmacSHA256").run {
            init(javax.crypto.spec.SecretKeySpec(ByteArray(32) { 7 }, "HmacSHA256"))
            doFinal(Exportformat.eingabe(manifest))
        }
        fun signaturJson(macWert: String?): String {
            val macFeld = if (macWert == null) "null" else "\"$macWert\""
            return """{"format":"${Exportformat.FORMAT}",""" +
                """"verfahren":"HMAC-SHA256","schluessel":"vigil_protokoll_mac",""" +
                """"manifestSha256":"${Exportformat.sha256(manifest)}",""" +
                "\"mac\":$macFeld}"
        }
        val w = Welt(schluessel)
        w.schreiben(2)
        val macB64 = java.util.Base64.getEncoder().encodeToString(mac)
        val alt = pruefen(
            inhalt + (Exportformat.MANIFEST to manifest) +
                (Exportformat.SIGNATUR to signaturJson(macB64).toByteArray()),
            w,
        )
        assertEquals(Signaturbefund.PASST_NICHT, alt.signatur)
        assertEquals(Exporturteil.SIGNATUR_PASST_NICHT, alt.urteil)
        assertFalse(alt.mitSignatur)
        assertEquals(Kettenbefund.Intakt(4), alt.kette)
        val ohne = pruefen(
            inhalt + (Exportformat.MANIFEST to manifest) +
                (Exportformat.SIGNATUR to signaturJson(null).toByteArray()),
            w,
        )
        assertEquals(Signaturbefund.NICHT_PRUEFBAR, ohne.signatur)
        assertEquals(Exporturteil.UNPRUEFBAR, ohne.urteil)
    }

    /** Eine Alt-Kette (vor E-45): Zeilen mit `mac` statt `sig`, verkettet über [Kette.hash]. */
    private fun legacyZeilen(anzahl: Int): Pair<List<String>, Kettenkopf> {
        var prev = Kette.ANFANG
        val zeilen = (1..anzahl).map { n ->
            val z = Kettenzeile(
                n.toLong(), 1_000L + n, 10L + n, Eintragstyp.REAKTION.name, "alt $n", prev,
                mac = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { n.toByte() }),
            )
            prev = Kette.hash(z)
            Kette.text(z)
        }
        return zeilen to Kettenkopf(anzahl.toLong(), prev)
    }

    @Test
    fun `nach einem Schluesselwechsel beginnt die heutige Kette neu - Export weicht ab 1 ab, Archiv verkettet`() {
        val alt = Welt(schluessel)
        alt.schreiben(5)
        val neu = Welt(FakeProtokollSchluessel.fremd())
        neu.schreiben(2)
        val export = alt.export()
        val b = Exportpruefung.pruefen(export, neu.schluessel, neu.datei.zeilen())
        assertEquals(Exporturteil.SIGNATUR_PASST_NICHT, b.urteil)
        assertEquals(1L, (b.praefix as Praefixbefund.Abweichend).abN)
        // Das Archiv im neuen Export: nur Verkettung, intakt.
        val mitArchiv = neu.export(
            extra = mapOf(
                Exportformat.archivname("kette-1.jsonl") to alt.rohzeilen(),
                Exportformat.archivname("kette-1.kopf.json") to alt.kopf(),
            ),
        )
        val a = Exportpruefung.pruefen(mitArchiv, neu.schluessel, neu.datei.zeilen())
        assertEquals(Exporturteil.INTAKT, a.urteil)
        assertEquals(listOf(Archivbefund("kette-1.jsonl", 5, Kettenbefund.Intakt(5))), a.archive)
    }

    private companion object {
        const val WAND = 1_800_000_000_000L
        val LAGE = """{"v":1}""".toByteArray()
    }
}
