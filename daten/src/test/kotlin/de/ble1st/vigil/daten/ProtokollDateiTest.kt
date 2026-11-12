package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.protokoll.DatenProtokoll
import de.ble1st.vigil.daten.protokoll.Endebefund
import de.ble1st.vigil.daten.protokoll.JsonlProtokollDatei
import de.ble1st.vigil.daten.speicher.NetzprotokollSpeicher
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Exportformat
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.Kettenpruefung
import de.ble1st.vigil.kern.protokoll.LetzterExport
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import de.ble1st.vigil.kern.protokoll.Neubeginn
import de.ble1st.vigil.kern.protokoll.ProtokollDatei
import de.ble1st.vigil.kern.protokoll.ProtokollSchluessel
import de.ble1st.vigil.kern.protokoll.Protokollschreiber
import de.ble1st.vigil.testing.FakeProtokollSchluessel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class ProtokollDateiTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun welt(
        schluessel: ProtokollSchluessel = FakeProtokollSchluessel(),
        hoechstBytes: Long = JsonlProtokollDatei.HOECHST_BYTES,
        hoechstZeilen: Int = 2000,
        vorUmbenennen: () -> Unit = {},
    ) = ProtokollWelt(tmp.root, schluessel, hoechstBytes, hoechstZeilen, vorUmbenennen)

    @Test
    fun `Zeile liegt mit fsync in der Datei, bevor der Kopf geschrieben wird`() {
        val w = welt()
        val reihenfolge = mutableListOf<String>()
        val spion = object : ProtokollDatei by w.datei {
            override fun anhaengen(zeile: String): Result<Unit> =
                w.datei.anhaengen(zeile).also { reihenfolge += "Zeile" }

            override fun kopfSetzen(kopf: Kettenkopf): Result<Unit> {
                // Zum Zeitpunkt des Kopfes steht seine Zeile schon in der Datei (frisch von der Platte gelesen).
                val zuletzt = checkNotNull(Kette.lesen(File(tmp.root, JsonlProtokollDatei.DATEI).readLines().last()))
                assertEquals(kopf, Kette.kopf(zuletzt))
                reihenfolge += "Kopf"
                return w.datei.kopfSetzen(kopf)
            }
        }
        val schreiber = Protokollschreiber(spion, w.schluessel)
        repeat(3) { schreiber.eintragen(w.eintrag("Eintrag $it")).getOrThrow() }
        assertEquals(List(3) { listOf("Zeile", "Kopf") }.flatten(), reihenfolge)
        assertEquals(Kettenbefund.Intakt(3), w.protokoll.pruefen())
        assertFalse("keine liegengebliebene Temp-Datei", File(tmp.root, "kopf.json.neu").exists())
        assertTrue(w.bytes().last() == '\n'.code.toByte())
    }

    @Test
    fun `leeres Protokoll ist intakt, Start fasst nichts an`() {
        val b = welt().start.pruefen()
        assertEquals(Kettenbefund.Intakt(0), b.vorher)
        assertNull(b.ende)
        assertNull(b.ereignis)
        assertNull(b.ausfall)
    }

    @Test
    fun `abgeschnittene letzte Zeile mit Null-Bytes ist Abbruch statt Bruch, Start bereinigt und vermerkt`() {
        val w = welt()
        w.schreiben(3)
        val naechste = checkNotNull(Kette.anhaengen(checkNotNull(w.datei.kopf()), w.eintrag("halb"), w.schluessel))
        val text = Kette.text(naechste).toByteArray()
        w.roh(text.copyOf(text.size / 2) + ByteArray(40))
        val roh = Kettenpruefung.pruefen(w.datei.zeilen(), w.datei.kopf(), w.schluessel)
        assertTrue("$roh", roh is Kettenbefund.Abbruch)

        val b = w.start.pruefen()
        assertTrue(b.vorher is Kettenbefund.Abbruch)
        assertEquals(Endebefund.Abgeschnitten(text.size / 2 + 40), b.ende)
        assertEquals(Kettenbefund.Intakt(3), b.nachher)
        assertNull("Abbruch ist keine Manipulation", b.ereignis)
        assertNull(b.ausfall)
        assertEquals(Befundart.ZUSTAND, checkNotNull(b.vermerk).art)
        // Vermerkt: die Zustandszeile steht verkettet im Protokoll; weiteres Anhängen bleibt intakt.
        assertEquals(Eintragstyp.WAECHTER.name, Kette.lesen(w.datei.zeilen().last())?.typ)
        w.schreiben(2)
        assertEquals(Kettenbefund.Intakt(6), w.protokoll.pruefen())
    }

    @Test
    fun `Zeile ohne Kopf - Start zieht den Kopf nach`() {
        val w = welt()
        w.schreiben(2)
        val z = checkNotNull(Kette.anhaengen(checkNotNull(w.datei.kopf()), w.eintrag("ohne Kopf"), w.schluessel))
        w.datei.anhaengen(Kette.text(z)).getOrThrow()
        assertTrue(w.protokoll.pruefen() is Kettenbefund.Abbruch)
        val b = w.start.pruefen()
        assertTrue(b.kopfNachgezogen)
        assertEquals(Endebefund.Sauber, b.ende)
        assertEquals(Kettenbefund.Intakt(3), b.nachher)
        assertEquals(Kettenbefund.Intakt(4), w.protokoll.pruefen())
    }

    @Test
    fun `vollstaendige letzte Zeile ohne Zeilenende wird ergaenzt, nicht verworfen`() {
        val w = welt()
        w.schreiben(2)
        val z = checkNotNull(Kette.anhaengen(checkNotNull(w.datei.kopf()), w.eintrag("ohne \\n"), w.schluessel))
        w.roh(Kette.text(z).toByteArray())
        val b = w.start.pruefen()
        assertEquals(Endebefund.Ergaenzt, b.ende)
        assertTrue(b.kopfNachgezogen)
        assertEquals(Kettenbefund.Intakt(3), b.nachher)
    }

    @Test
    fun `manipulierte Zeile ist Bruch mit PROTOKOLL_BRUCH, die Datei bleibt unveraendert`() {
        val w = welt()
        w.schreiben(5)
        val zeilen = w.datei.zeilen().toMutableList()
        zeilen[1] = zeilen[1].replace("Zeile 1", "Zeile 9")
        w.datei.datei.writeText(zeilen.joinToString("") { it + "\n" })
        val vorher = w.bytes()
        val b = w.start.pruefen()
        assertTrue("${b.vorher}", b.vorher is Kettenbefund.Bruch)
        assertEquals(Ereignisart.PROTOKOLL_BRUCH, checkNotNull(b.ereignis).art)
        assertNull(b.ausfall)
        assertArrayEquals("Beweis bleibt liegen", vorher, w.bytes())
    }

    @Test
    fun `Schluessel rechnet nicht - Ausfall WARNUNG statt PROTOKOLL_BRUCH (E-35)`() {
        welt().schreiben(3)
        val ohne = welt(FakeProtokollSchluessel(fehlt = true))
        val b = ohne.start.pruefen()
        assertTrue(b.vorher is Kettenbefund.Unpruefbar)
        assertNull(b.ereignis)
        assertEquals(Befundart.AUSFALL, checkNotNull(b.ausfall).art)
        assertTrue("ohne Schlüssel wird nichts geschrieben", ohne.protokoll.eintragen(ohne.eintrag("x")).isFailure)
        assertEquals(3, ohne.datei.zeilen().size)
    }

    @Test
    fun `Kuerzung schreibt erst den Vermerk und ergibt eine intakte Kette`() {
        val w = welt()
        w.schreiben(20)
        assertTrue(w.protokoll.kuerzen(5).getOrThrow())
        val zeilen = w.datei.zeilen()
        assertEquals(6, zeilen.size)
        assertEquals(Eintragstyp.KUERZUNG.name, Kette.lesen(zeilen.last())?.typ)
        assertEquals(Kettenbefund.Intakt(6), w.protokoll.pruefen())
        w.schreiben(3)
        assertEquals(Kettenbefund.Intakt(9), w.protokoll.pruefen())
    }

    @Test
    fun `Regelkuerzung ueber der Zeilengrenze`() {
        val w = welt(hoechstZeilen = 10)
        w.schreiben(10 + 100 + 1)
        val anzahl = w.datei.zeilen().size
        assertTrue("$anzahl Zeilen", anzahl <= 11)
        assertEquals(Kettenbefund.Intakt(anzahl), w.protokoll.pruefen())
    }

    @Test
    fun `ersetzen ist atomar - Abbruch vor dem Umbenennen laesst die alte Datei intakt`() {
        val w = welt(vorUmbenennen = { throw IOException("Stromausfall vor dem Umbenennen") })
        w.schreiben(10)
        assertTrue(w.protokoll.kuerzen(3).isFailure)
        // Vermerk ist geschrieben, die Datei aber nicht ersetzt: ungekürzt und intakt (kern/Kuerzung).
        assertEquals(Kettenbefund.Intakt(11), w.protokoll.pruefen())
        assertTrue("Temp-Datei bleibt liegen", File(tmp.root, JsonlProtokollDatei.DATEI + ".neu").exists())
        // Nach dem „Neustart“ (neue Instanz ohne Störung) geht alles weiter; die Temp-Datei stört nicht.
        val neu = welt()
        assertEquals(Kettenbefund.Intakt(11), neu.start.pruefen().nachher)
        neu.schreiben(1)
        assertTrue(neu.protokoll.kuerzen(3).getOrThrow())
        assertEquals(Kettenbefund.Intakt(4), neu.protokoll.pruefen())
    }

    @Test
    fun `E-29 - volles Protokoll wird vor der Verweigerung gekuerzt`() {
        val w = welt(hoechstBytes = 3_000)
        w.schreiben(60)
        assertTrue(w.datei.laenge() <= 3_000 + JsonlProtokollDatei.RESERVE_BYTES)
        assertEquals(Kettenbefund.Intakt(w.datei.zeilen().size), w.protokoll.pruefen())
        assertTrue(w.datei.zeilen().any { Kette.lesen(it)?.typ == Eintragstyp.KUERZUNG.name })
    }

    @Test
    fun `ohne Kuerzungsmoeglichkeit bleibt die Verweigerung`() {
        val w = welt(hoechstBytes = 10)
        assertTrue(w.protokoll.eintragen(w.eintrag("passt nicht")).isFailure)
        assertTrue(w.datei.leer())
    }

    @Test
    fun `Kopf ist eine eigene atomare Datei mit Schemafeld`() {
        val w = welt()
        w.schreiben(1)
        val kopf = File(tmp.root, JsonlProtokollDatei.KOPF).readText()
        assertTrue(kopf, kopf.contains("\"v\":1"))
        assertNotNull(w.datei.kopf())
        File(tmp.root, JsonlProtokollDatei.KOPF).writeText("kaputt")
        assertNull("unlesbarer Kopf gilt als leer", w.datei.kopf())
        assertTrue(w.start.pruefen().vorher is Kettenbefund.Abbruch)
    }

    @Test
    fun `zeilenUndKopf liest Zeilen und Kopf in einem Schritt (Bugfind N22)`() {
        val w = welt()
        w.schreiben(3)
        val (zeilen, kopf) = w.datei.zeilenUndKopf()
        assertEquals(w.datei.zeilen(), zeilen)
        assertEquals(w.datei.kopf(), kopf)
        assertEquals(Kettenbefund.Intakt(3), w.protokoll.pruefen())
    }

    @Test
    fun `E-29-Retry landet trotz endeBereinigen-Reparatur (Bugfind N20)`() {
        // Datei endet mit einer vollständigen Zeile ohne Zeilenende (Stromausfall) und ist voll.
        val w0 = welt(hoechstBytes = 10_000_000)
        w0.schreiben(10)
        val z = checkNotNull(Kette.anhaengen(checkNotNull(w0.datei.kopf()), w0.eintrag("elfte"), w0.schluessel))
        w0.roh(Kette.text(z).toByteArray())
        // Neue Instanz mit knapper Obergrenze: die nächste Zeile passt nicht mehr. Genug Zeilen, damit
        // die E-29-Notkürzung (Halbierung plus Vermerk) danach noch Platz für den Retry lässt.
        val voll = welt(w0.schluessel, hoechstBytes = w0.datei.laenge() + 1)
        val r = voll.protokoll.eintragen(voll.eintrag("zwölfte"))
        assertTrue("$r", r.isSuccess)
        // Der Eintrag landet (die Reparatur allein zählt nicht als „gelandet“), nach Kürzung.
        assertTrue(voll.datei.zeilen().any { it.contains("zwölfte") })
        assertEquals(Kettenbefund.Intakt(voll.datei.zeilen().size), voll.protokoll.pruefen())
    }

    @Test
    fun `unterbrochene Archivierung wird abgeschlossen - Marker allein, nichts verschoben (Bugfind M4)`() {
        val w = welt()
        w.schreiben(3)
        // Stromausfall direkt nach dem Marker: nichts verschoben, Kette noch da.
        File(tmp.root, JsonlProtokollDatei.MARKER).writeText(JsonlProtokollDatei.MARKER_ARCHIVIEREN + ":halb")
        val b = welt(w.schluessel).start.pruefen()
        assertEquals("unterbrochene Archivierung (halb) abgeschlossen", b.uebergang)
        val neu = welt(w.schluessel)
        assertTrue(neu.datei.leer())
        assertNull(neu.datei.kopf())
        assertEquals(2, neu.datei.archive().size) // kette-….jsonl + kette-….kopf.json
        assertFalse(File(tmp.root, JsonlProtokollDatei.MARKER).exists())
        neu.schreiben(1)
        assertEquals(Kettenbefund.Intakt(1), neu.protokoll.pruefen())
    }

    @Test
    fun `halb archivierte Kette - Datei verschoben, Kopf nicht - wird beim Start geheilt (Bugfind M4)`() {
        val w = welt()
        w.schreiben(3)
        // Stromausfall mitten im Übergang: Marker + Datei schon verschoben, Kopf noch da.
        File(tmp.root, JsonlProtokollDatei.MARKER).writeText(JsonlProtokollDatei.MARKER_ARCHIVIEREN + ":halb")
        val archiv = File(tmp.root, JsonlProtokollDatei.ARCHIV).apply { mkdirs() }
        assertTrue(File(tmp.root, JsonlProtokollDatei.DATEI).renameTo(File(archiv, "halb.jsonl")))
        val b = welt(w.schluessel).start.pruefen()
        assertEquals("unterbrochene Archivierung (halb) abgeschlossen", b.uebergang)
        val neu = welt(w.schluessel)
        assertTrue(neu.datei.leer())
        assertNull(neu.datei.kopf())
        assertEquals(2, neu.datei.archive().size)
        neu.schreiben(1)
        assertEquals(Kettenbefund.Intakt(1), neu.protokoll.pruefen())
    }

    @Test
    fun `unterbrochene Loeschung wird beim Start abgeschlossen (Bugfind M4)`() {
        val w = welt()
        w.schreiben(3)
        File(tmp.root, JsonlProtokollDatei.MARKER).writeText(JsonlProtokollDatei.MARKER_LOESCHEN)
        val b = welt(w.schluessel).start.pruefen()
        assertEquals("unterbrochene Löschung abgeschlossen", b.uebergang)
        val neu = welt(w.schluessel)
        assertTrue(neu.datei.leer())
        assertNull(neu.datei.kopf())
        assertFalse(File(tmp.root, JsonlProtokollDatei.MARKER).exists())
        neu.schreiben(1)
        assertEquals(Kettenbefund.Intakt(1), neu.protokoll.pruefen())
    }

    @Test
    fun `loeschen entfernt Protokoll, Kopf und Archiv - die neue Kette beginnt mit dem Neubeginn`() {
        val w = welt()
        w.schreiben(3)
        w.datei.archivieren("alt").getOrThrow()
        w.schreiben(2)
        assertTrue(w.datei.archive().isNotEmpty())
        val letzte = checkNotNull(Kette.lesen(w.datei.zeilen().last()))
        w.protokoll.loeschen().getOrThrow()
        assertTrue(w.datei.archive().isEmpty())
        // Feature-Test 4 (1.1.4): genau eine Zeile – der Vermerk, ohne Inhalt der alten Zeilen.
        val zeilen = w.datei.zeilen().map { checkNotNull(Kette.lesen(it)) }
        assertEquals(1, zeilen.size)
        val vermerk = zeilen.single()
        assertEquals(1L, vermerk.n)
        assertEquals(Kette.ANFANG, vermerk.prev)
        assertEquals(Eintragstyp.SICHERHEIT.name, vermerk.typ)
        assertEquals(
            "Protokoll gelöscht (vorherige Kette: Zeilen 2, letzte Laufnummer ${letzte.n}, Kopf-Hash " +
                "${Kette.hash(letzte)}, archivierte Ketten 1)",
            vermerk.inhalt,
        )
        assertFalse(vermerk.inhalt.contains("Zeile 0"))
        assertTrue(Neubeginn.ist(vermerk))
        assertEquals(letzte.n, Neubeginn.letzteN(vermerk))
        assertEquals(Kette.hash(letzte), Neubeginn.kopfHash(vermerk))
        assertNull(w.datei.offenerVermerk())
        assertFalse(File(tmp.root, JsonlProtokollDatei.MARKER).exists())
        assertEquals(Kettenbefund.Intakt(1), w.protokoll.pruefen())
        w.schreiben(1)
        assertEquals(Kettenbefund.Intakt(2), w.protokoll.pruefen())
        // Erneut löschen: wieder genau der Vermerk (diesmal über 2 Zeilen, ohne Archiv).
        w.protokoll.loeschen().getOrThrow()
        val zweiter = checkNotNull(Kette.lesen(w.datei.zeilen().single()))
        assertTrue(zweiter.inhalt, zweiter.inhalt.startsWith("Protokoll gelöscht (vorherige Kette: Zeilen 2, "))
        assertTrue(zweiter.inhalt, zweiter.inhalt.endsWith("archivierte Ketten 0)"))
    }

    /**
     * **N-B1 (Feature-Test 5, 1.1.5):** der Vermerk nennt den Anker des letzten Exports – die Zeile, bis zu der er
     * reichte („Export geschrieben (… bis Laufnummer x …)“), mit ihrem Hash; ohne Export bleibt der Teil weg.
     */
    @Test
    fun `loeschen nach einem Export - der Vermerk nennt den letzten Export`() {
        val w = welt()
        w.schreiben(4)
        val ende = checkNotNull(Kette.lesen(w.datei.zeilen().last()))
        val vermerk = Exportformat.vermerk("signiert", 4, ende.n, 0, "c".repeat(64))
        w.protokoll.eintragen(Eintraege.text(Eintragstyp.SICHERHEIT, 5L, 5L, vermerk)).getOrThrow()
        w.schreiben(2)
        w.protokoll.loeschen().getOrThrow()
        val neu = checkNotNull(Kette.lesen(w.datei.zeilen().single()))
        assertEquals(LetzterExport(ende.n, Kette.hash(ende)), Neubeginn.letzterExport(neu))
        assertEquals(ende.n + 3, Neubeginn.letzteN(neu))
        assertTrue(
            neu.inhalt,
            neu.inhalt.endsWith(", letzter Export bis Laufnummer ${ende.n} mit Kopf-Hash ${Kette.hash(ende)})"),
        )
    }

    /**
     * **Feature-Test 4 (1.1.4):** Endet der Prozess zwischen Löschen und Vermerk (Marker `loeschen:<vermerk>` bzw.
     * `vermerk:<vermerk>`), schließt der Start die Löschung ab und schreibt den Vermerk als erste Zeile – nie eine
     * Löschung ohne Spur. **SA-06 (1.1.16):** stehen in der neuen Kette schon Zeilen (der Vermerk scheiterte, eine
     * spätere Zeile gelang), wird er trotzdem nachgetragen – bis 1.1.15 fiel er dann still weg; steht er schon in der
     * Kette, wird er nicht doppelt geschrieben.
     */
    @Test
    fun `Neubeginn nach Abbruch - der Start holt ihn nach, auch in eine nicht leere Kette`() {
        val text = "Protokoll gelöscht (vorherige Kette: Zeilen 3, letzte Laufnummer 3, Kopf-Hash " +
            "${"a".repeat(64)}, archivierte Ketten 0)"
        listOf(JsonlProtokollDatei.MARKER_LOESCHEN, JsonlProtokollDatei.MARKER_VERMERK).forEach { art ->
            tmp.root.listFiles()?.forEach { it.deleteRecursively() }
            val w = welt()
            w.schreiben(3)
            if (art == JsonlProtokollDatei.MARKER_VERMERK) w.datei.loeschen(text).getOrThrow()
            File(tmp.root, JsonlProtokollDatei.MARKER).writeText("$art:$text")
            val neu = welt(w.schluessel)
            val b = neu.start.pruefen()
            assertEquals(art, Kettenbefund.Intakt(1), b.vorher)
            assertEquals(art, text, checkNotNull(Kette.lesen(neu.datei.zeilen().single())).inhalt)
            assertFalse(art, File(tmp.root, JsonlProtokollDatei.MARKER).exists())
            // Ein zweiter Start schreibt ihn nicht noch einmal.
            welt(w.schluessel).start.pruefen()
            assertEquals(1, neu.datei.zeilen().size)
        }
        // SA-06: offener Vermerk, die Datei hat schon Zeilen – er wird nachgetragen (keine Löschung ohne Spur),
        // der Marker ist danach weg.
        tmp.root.listFiles()?.forEach { it.deleteRecursively() }
        val w = welt()
        w.schreiben(2)
        File(tmp.root, JsonlProtokollDatei.MARKER).writeText("${JsonlProtokollDatei.MARKER_VERMERK}:$text")
        welt(w.schluessel).start.pruefen()
        assertEquals(3, w.datei.zeilen().size)
        assertEquals(text, checkNotNull(Kette.lesen(w.datei.zeilen().last())).inhalt)
        assertFalse(File(tmp.root, JsonlProtokollDatei.MARKER).exists())
        // Steht er schon in der Kette (Ende zwischen Zeile und Marker), wird er nicht doppelt geschrieben.
        File(tmp.root, JsonlProtokollDatei.MARKER).writeText("${JsonlProtokollDatei.MARKER_VERMERK}:$text")
        welt(w.schluessel).start.pruefen()
        assertEquals(3, w.datei.zeilen().size)
        assertFalse(File(tmp.root, JsonlProtokollDatei.MARKER).exists())
    }

    /**
     * SA-06 (Fehlertestlauf 12.11.2026): in eine nicht leere Kette wird der offene Vermerk erst **nach** der
     * Kettenprüfung geschrieben – ein unterbrochenes Ende bleibt als Abbruch erkannt und vermerkt (sonst hätte das
     * Anhängen es vorher spurlos bereinigt); danach steht der Vermerk hinter der Zustandszeile. Einer gebrochenen Kette
     * wird nichts angehängt, der Marker bleibt.
     */
    @Test
    fun `SA-06 offener Vermerk - ein Abbruch am Ende wird zuerst erkannt und vermerkt, erst dann der Vermerk`() {
        val text = "Protokoll gelöscht (vorherige Kette: Zeilen 3, letzte Laufnummer 3, Kopf-Hash " +
            "${"a".repeat(64)}, archivierte Ketten 0)"
        val w = welt()
        w.schreiben(3)
        val naechste = checkNotNull(Kette.anhaengen(checkNotNull(w.datei.kopf()), w.eintrag("halb"), w.schluessel))
        val roh = Kette.text(naechste).toByteArray()
        w.roh(roh.copyOf(roh.size / 2))
        File(tmp.root, JsonlProtokollDatei.MARKER).writeText("${JsonlProtokollDatei.MARKER_VERMERK}:$text")
        val b = welt(w.schluessel).start.pruefen()
        assertTrue("${b.vorher}", b.vorher is Kettenbefund.Abbruch)
        assertEquals(Befundart.ZUSTAND, checkNotNull(b.vermerk).art)
        val zeilen = w.datei.zeilen().mapNotNull(Kette::lesen)
        assertEquals(Eintragstyp.WAECHTER.name, zeilen[zeilen.size - 2].typ)
        assertEquals(text, zeilen.last().inhalt)
        assertEquals(Kettenbefund.Intakt(5), w.protokoll.pruefen())
        assertFalse(File(tmp.root, JsonlProtokollDatei.MARKER).exists())
    }

    @Test
    fun `loeschen entfernt ueber beimLoeschen auch das Netzprotokoll - scheitert es, bleibt die Kette`() {
        val netz = NetzprotokollSpeicher(File(tmp.root, "netz/netzprotokoll.jsonl"))
        val jetzt = 1_800_000_000_000L
        netz.anhaengen(listOf(Netzeintrag(jetzt, "com.app", Netzeintrag.DNS, "beispiel.de")), jetzt).getOrThrow()
        val w = welt()
        val p = DatenProtokoll(
            w.datei,
            w.schluessel,
            w.uhr,
            beimLoeschen = { netz.loeschen().map { listOf(Neubeginn.NETZPROTOKOLL) } },
        )
        p.eintragen(w.eintrag("eins")).getOrThrow()
        assertEquals(1, netz.eintraege().size)
        p.loeschen().getOrThrow()
        // Nur noch der Löschvermerk (Feature-Test 4, 1.1.4) – er nennt das mit gelöschte Netzprotokoll.
        val vermerk = checkNotNull(Kette.lesen(w.datei.zeilen().single())).inhalt
        assertTrue(vermerk, vermerk.endsWith("archivierte Ketten 0) – mit gelöscht: Netzprotokoll"))
        assertFalse(vermerk, "com.app" in vermerk || "beispiel.de" in vermerk)
        assertTrue(netz.eintraege().isEmpty())
        assertFalse(File(tmp.root, "netz/netzprotokoll.jsonl").exists())

        // Scheitert das Löschen der weiteren Ablage: Fehler, Kette bleibt (erneut versuchbar).
        val kaputt = DatenProtokoll(
            w.datei,
            w.schluessel,
            w.uhr,
            beimLoeschen = { Result.failure(IllegalStateException("x")) },
        )
        kaputt.eintragen(w.eintrag("zwei")).getOrThrow()
        val vorher = w.datei.zeilen()
        assertTrue(kaputt.loeschen().isFailure)
        assertEquals(vorher, w.datei.zeilen())
        assertFalse(File(tmp.root, JsonlProtokollDatei.MARKER).exists())
    }
}
