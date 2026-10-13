package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.ereignis.ABGELAUFEN
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.FRIST
import de.ble1st.vigil.kern.ereignis.MINUTEN
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.OFFEN
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Befehl
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionslage
import de.ble1st.vigil.kern.reaktion.Reaktionsplanung
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.kern.waechter.SollAbgleich
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.orNull
import io.kotest.property.arbitrary.subsequence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Netz-Automaten #38–#41 (M5 Dl. 3): PS-1, PS-2, PO-1, PN-W1 und Funk-Auto-Aus. */
class NetzautomatenTest {
    private val an = Einstellwerte(simNotschalter = true, offlineSchwellen = Einstellwerte.OFFLINE_MINUTEN.toSet())

    private fun lage(
        stand: Netzstand = Netzstand(),
        sim: Map<Int, Simzustand>? = mapOf(0 to Simzustand.BEREIT),
        gesperrt: Boolean? = true,
        laufMs: Long = 1_000_000L,
        boot: Long = 1L,
        online: Boolean? = true,
        werte: Einstellwerte = an,
        soll: Set<KatalogId> = emptySet(),
        besitz: Map<String, Set<String>> = emptyMap(),
        netzweg: Netzweglage = Netzweglage(true, false, true),
        funk: Funklage = Funklage(),
    ) = Automatiklage(
        soll, gesperrt, true, false, laufMs, Beispiele.JETZT, boot, werte = werte, besitz = besitz, netz = stand,
        sim = sim, online = online, netzweg = netzweg, funk = funk,
    )

    /** Stand nach den Befehlen (wie der Ausführer: `Stand` speichert). */
    private fun nach(befehle: List<Automatikbefehl>, vorher: Netzstand): Netzstand =
        befehle.filterIsInstance<Automatikbefehl.Stand>().lastOrNull()?.stand ?: vorher

    private fun simEreignisse(b: List<Automatikbefehl>) =
        b.filterIsInstance<Automatikbefehl.Ereignis>().filter { it.art == Ereignisart.SIM_ENTNOMMEN_GESPERRT }

    private data class Schritt(val zustand: Simzustand?, val gesperrt: Boolean?, val neuerBoot: Boolean)

    /**
     * **PS-1** „SIM-Ereignis nur bei READY→ABSENT **und** gesperrt, einmal je BOOT_COUNT“: Für jede Folge von
     * SIM-Zuständen, Sperrlagen und Neustarts entsteht `SIM_ENTNOMMEN_GESPERRT` genau dann, wenn im selben Boot der
     * vorige Zustand BEREIT, der jetzige FEHLT, das Gerät gesperrt und in diesem Boot noch nichts ausgelöst war.
     */
    @Test
    fun `PS-1 SIM-Ereignis nur bei BEREIT nach FEHLT und gesperrt, einmal je Boot`() = fuerAlle(
        Arb.list(
            Arb.bind(Arb.enum<Simzustand>().orNull(0.1), Arb.boolean().orNull(0.1), Arb.boolean()) { z, g, n ->
                Schritt(z, g, n)
            },
            1..20,
        ),
        durchlaeufe = 800,
    ) { folge ->
        var stand = Netzstand()
        var boot = 1L
        var lauf = 1_000_000L
        var vorher: Simzustand? = null
        var ausgeloestInBoot = false
        var ersterLauf = true
        folge.forEach { s ->
            if (s.neuerBoot) {
                boot++
                lauf = 1_000L
                ausgeloestInBoot = false
            }
            lauf += 1_000L
            val l = lage(stand, s.zustand?.let { mapOf(0 to it) }, s.gesperrt, lauf, boot)
            val b = Netzautomaten.auf(Eingang.SimWechsel, l)
            val gleicherBoot = !ersterLauf && !s.neuerBoot
            val erwartet = gleicherBoot && vorher == Simzustand.BEREIT && s.zustand == Simzustand.FEHLT &&
                s.gesperrt == true && !ausgeloestInBoot
            assertEquals(if (erwartet) 1 else 0, simEreignisse(b).size) { "$s vorher=$vorher" }
            if (erwartet) {
                ausgeloestInBoot = true
                assertEquals(OFFEN, simEreignisse(b).single().nutzlast[FRIST])
                assertEquals(Meldestufe.GEFAHR, simEreignisse(b).single().stufe)
            }
            stand = nach(b, stand)
            if (s.zustand != null) vorher = s.zustand
            ersterLauf = false
        }
    }

    @Test
    fun `SIM-Notschalter aus, leerer Slot, entsperrt und neuer Boot loesen nichts aus`() {
        val bereit = Netzstand(boot = 1L, sim = mapOf(0 to Simzustand.BEREIT))
        val fehlt = mapOf(0 to Simzustand.FEHLT)
        assertTrue(simEreignisse(Netzautomaten.auf(Eingang.SimWechsel, lage(bereit, fehlt, werte = Einstellwerte())))
            .isEmpty())
        val entsperrt = Netzautomaten.auf(Eingang.SimWechsel, lage(bereit, fehlt, gesperrt = false))
        assertTrue(simEreignisse(entsperrt).isEmpty())
        assertTrue(entsperrt.any { it is Automatikbefehl.Zeile && it.text.contains("bewusst nicht ausgelöst") })
        assertTrue(simEreignisse(Netzautomaten.auf(Eingang.SimWechsel, lage(bereit, fehlt, boot = 2L))).isEmpty())
        val leer = Netzstand(boot = 1L, sim = mapOf(0 to Simzustand.FEHLT))
        assertTrue(simEreignisse(Netzautomaten.auf(Eingang.SimWechsel, lage(leer, fehlt))).isEmpty())
        // Ausgelöst: Ereignis, Alarm SIM_FRIST in 15 s, offene Frist im Stand (vor dem Ereignis gespeichert).
        val b = Netzautomaten.auf(Eingang.SimWechsel, lage(bereit, fehlt))
        assertTrue(b.first() is Automatikbefehl.Stand)
        val termin = b.filterIsInstance<Automatikbefehl.Planen>().single().termin
        assertEquals(Alarmart.SIM_FRIST, termin.art)
        assertEquals(1_000_000L + SimNotschalter.FRIST_MS, termin.zeitpunktMs)
        assertEquals(Simfrist(0, 1_000_000L, 1L), nach(b, bereit).simFrist)
        assertEquals(1L, nach(b, bereit).simAusgeloest)
    }

    /**
     * **PS-2** „Entsperren in der Frist ⇒ keine Reaktion außer MELDEN“: Für jede Belegung (⊆ erlaubt) plant die
     * Reaktion mit `frist = offen` nur `MELDEN`; entsperrt das Gerät in der Frist, bricht der Automat ab (Zeile,
     * Alarm abgesagt, keine `Reaktion`); nach der Frist folgt die Reaktion mit `frist = abgelaufen` ohne Meldung.
     */
    @Test
    fun `PS-2 Entsperren in der Frist bricht ab, nur MELDEN vorher`() {
        val erlaubt = Reaktionstabelle.erlaubt(Ereignisart.SIM_ENTNOMMEN_GESPERRT).toList()
            .filterNot { it == Aktion.RICHTLINIE_EIN }
        fuerAlle(Arb.subsequence(erlaubt), Arb.boolean(), durchlaeufe = 300) { aktionen, afu ->
            val belegung = aktionen.map { Reaktion(it) }.toSet()
            val rl = Reaktionslage(afu, false, 1L, 2_000_000L, Soll.LEER)
            val offen = Ereignis(Ereignisart.SIM_ENTNOMMEN_GESPERRT, 1L, 1L, "t", mapOf(FRIST to OFFEN))
            val vorher = Reaktionsplanung.planen(offen, belegung, rl, null, false)
            assertTrue(vorher.none { it !is Befehl.Uebersprungen && it.aktion != Aktion.MELDEN }) { "$vorher" }
            val ab = offen.copy(nutzlast = mapOf(FRIST to ABGELAUFEN))
            val danach = Reaktionsplanung.planen(ab, belegung, rl, null, false)
            assertTrue(danach.none { it is Befehl.Melden }) { "$danach" }
        }
        val frist = Netzstand(boot = 1L, sim = mapOf(0 to Simzustand.FEHLT), simFrist = Simfrist(0, 1_000_000L, 1L))
        val ab = Netzautomaten.auf(Eingang.Entsperrt, lage(frist, mapOf(0 to Simzustand.FEHLT), gesperrt = false))
        assertTrue(ab.none { it is Automatikbefehl.Reaktion })
        assertTrue(ab.any { it is Automatikbefehl.Absagen && it.art == Alarmart.SIM_FRIST })
        assertTrue(ab.any { it is Automatikbefehl.Zeile && it.text.contains("entsperrt") })
        assertNull(nach(ab, frist).simFrist)
        // SIM wieder da ⇒ ebenfalls Abbruch; unlesbar ⇒ warten (höchstens MAX_WARTEN).
        val zurueck = Netzautomaten.auf(Eingang.Alarm(Alarmart.SIM_FRIST), lage(frist, laufMs = 1_020_000L))
        assertTrue(zurueck.none { it is Automatikbefehl.Reaktion } && zurueck.any { it is Automatikbefehl.Zeile })
        val unklar = Netzautomaten.auf(Eingang.Alarm(Alarmart.SIM_FRIST), lage(frist, null, laufMs = 1_020_000L))
        assertEquals(1, nach(unklar, frist).simFrist?.versuche)
        // Frist abgelaufen, gesperrt, Slot leer ⇒ Reaktion (ohne neue Meldung).
        val fehlt = mapOf(0 to Simzustand.FEHLT)
        val ende = Netzautomaten.auf(Eingang.Alarm(Alarmart.SIM_FRIST), lage(frist, fehlt, laufMs = 1_016_000L))
        val r = ende.filterIsInstance<Automatikbefehl.Reaktion>().single()
        assertEquals(ABGELAUFEN, r.nutzlast[FRIST])
        // Zu früh geliefert ⇒ neu planen, nichts ausgelöst.
        val frueh = Netzautomaten.auf(Eingang.Alarm(Alarmart.SIM_FRIST), lage(frist, fehlt, laufMs = 1_005_000L))
        assertTrue(frueh.none { it is Automatikbefehl.Reaktion } && frueh.any { it is Automatikbefehl.Planen })
    }

    /**
     * **PO-1** „je Schwelle genau einmal, Reihenfolge aufsteigend, Rücksetzen bei online“: Für jede Folge von
     * Online/Offline-Eingängen mit wachsender Laufzeit und jede Schwellenauswahl meldet `OFFLINE_SEIT` jede Schwelle
     * höchstens einmal je Offline-Phase, genau dann, wenn die Phase sie erreicht hat, aufsteigend; online beendet die
     * Phase.
     */
    @Test
    fun `PO-1 Offline je Schwelle einmal, aufsteigend, online setzt zurueck`() = fuerAlle(
        Arb.subsequence(Einstellwerte.OFFLINE_MINUTEN),
        Arb.list(Arb.bind(Arb.boolean(), Arb.long(0L..50 * 60_000L)) { o, d -> o to d }, 1..25),
        durchlaeufe = 600,
    ) { schwellen, folge ->
        val werte = Einstellwerte(offlineSchwellen = schwellen.toSet())
        var stand = Netzstand(boot = 1L)
        var lauf = 1_000_000L
        var seit: Long? = null
        val gemeldet = mutableSetOf<Int>()
        folge.forEach { (online, schritt) ->
            lauf += schritt
            val b = Netzautomaten.auf(Eingang.Netzwechsel, lage(stand, laufMs = lauf, online = online, werte = werte))
            val m = b.filterIsInstance<Automatikbefehl.Ereignis>().filter { it.art == Ereignisart.OFFLINE_SEIT }
                .map { it.nutzlast.getValue(MINUTEN).toInt() }
            if (online) {
                assertTrue(m.isEmpty())
                seit = null
                gemeldet.clear()
            } else {
                val beginn = seit ?: lauf
                seit = beginn
                val erwartet = schwellen.sorted().filter { it !in gemeldet && lauf - beginn >= it * 60_000L }
                assertEquals(erwartet, m)
                assertEquals(m.sorted(), m)
                gemeldet += m
            }
            stand = nach(b, stand)
            assertEquals(seit, stand.offlineSeitLaufMs)
        }
    }

    /**
     * **PN-W1** „Netzweg: `wifi_state` nie wirksam ohne Mobilfunkweg; Soll unverändert“: `wifi_state` im Soll und am
     * Gerät, beliebige Folgen des Mobilfunkwegs (belegt/nicht, auch unlesbar) – nach jedem Eingang ist die
     * WLAN-Schalter-Sperre am Gerät genau dann wirksam, wenn der Weg belegt ist; der Soll bleibt; die Besitzliste
     * `netzweg` nennt die ausgesetzte ID.
     */
    @Test
    fun `PN-W1 Netzweg wifi_state nie wirksam ohne Mobilfunkweg, Soll bleibt`() = fuerAlle(
        Arb.list(
            Arb.bind(Arb.boolean().orNull(0.2), Arb.boolean(), Arb.boolean()) { d, f, s -> Triple(d, f, s) },
            1..12,
        ),
        durchlaeufe = 400,
    ) { folge ->
        val wlan = Netzweg.WLAN_SCHALTER
        val w = PfadWelt(Soll.LEER.copy(ids = sortedSetOf(wlan)), setOf(wlan), fakten = Beispiele.fakten(setOf(wlan)))
        val sollVorher = w.speicher.soll
        folge.forEach { (daten, flug, sim) ->
            val nw = Netzweglage(daten, flug, sim)
            w.fakten = Beispiele.fakten(w.geraet.zustand.filterValues { it }.keys)
                .copy(mobileDatenAn = daten, flugmodusAn = flug, simBereit = sim)
            val l = lage(Netzstand(boot = 1L), soll = w.speicher.soll.ids, besitz = w.besitz.je.toMap(), netzweg = nw)
            Netzweg.auf(l, l.netz!!).filterIsInstance<Automatikbefehl.Laufzeit>().forEach { w.ausfuehren(it.auftrag) }
            assertEquals(nw.belegt, w.geraet.zustand[wlan] == true) { "$nw besitz=${w.besitz.je}" }
            assertEquals(!nw.belegt, wlan.wert in w.besitz.je[Besitzer.NETZWEG].orEmpty())
        }
        assertEquals(sollVorher, w.speicher.soll)
    }

    @Test
    fun `L5 verweigert wifi_state ohne Mobilfunkweg, Netzweg-Laufzeit nur fuer wifi_state`() {
        val wlan = Netzweg.WLAN_SCHALTER
        val w = PfadWelt(fakten = Beispiele.fakten().copy(simBereit = false))
        val r = w.ausfuehren(Auftrag.Einzeln(wlan, true, Herkunft.OBERFLAECHE))
        assertTrue(r is Ergebnis.Verweigert && Pruefcode.L5_KEIN_NETZWEG in r.codes) { "$r" }
        val fremd = w.ausfuehren(Auftrag.Laufzeit(Besitzer.NETZWEG, setOf("bluetooth"), an = false))
        assertTrue(fremd is Ergebnis.Verweigert) { "$fremd" }
        assertTrue(w.geraet.aufrufe.isEmpty())
        // Abgleich lässt eine ausgesetzte ID in Ruhe (nie abweichend).
        val soll = Soll.LEER.copy(ids = sortedSetOf(wlan))
        val b = SollAbgleich.bewerten(soll, { false }, setOf(wlan), ausgesetzt = setOf(wlan))
        assertTrue(b.abweichend.isEmpty())
    }

    @Test
    fun `Diebstahl-Sperre nur mit Mobilfunkweg um WLAN-Schalter und Mobilfunk erweitert, Netzweg gibt sie zurueck`() {
        val soll = setOf(Sperrautomaten.DIEBSTAHL_ID)
        val mit = lage(Netzstand(boot = 1L), soll = soll)
        val ziele = Sperrautomaten.DIEBSTAHL.auf(Eingang.BildschirmAus, mit)
            .filterIsInstance<Automatikbefehl.Laufzeit>().single().auftrag.ziele
        assertTrue(ziele.containsAll(Sperrautomaten.NETZWEG_RESTRIKTIONEN))
        val ohne = mit.copy(netzweg = Netzweglage(true, true, true))
        val ziele2 = Sperrautomaten.DIEBSTAHL.auf(Eingang.BildschirmAus, ohne)
            .filterIsInstance<Automatikbefehl.Laufzeit>().single().auftrag.ziele
        assertEquals(Sperrautomaten.DIEBSTAHL_RESTRIKTIONEN, ziele2)
        // W-15: Netz seit über 5 min weg gibt die Sperre noch nicht frei, erst nach der Freigabe-Verzögerung.
        val kurz = mit.copy(netz = Netzstand(boot = 1L, offlineSeitLaufMs = mit.laufMs - 6 * 60_000L))
        assertTrue(Sperrautomaten.DIEBSTAHL.auf(Eingang.BildschirmAus, kurz)
            .filterIsInstance<Automatikbefehl.Laufzeit>().single().auftrag.ziele.contains("no_change_wifi_state"))
        val lang = mit.copy(
            netz = Netzstand(
                boot = 1L,
                offlineSeitLaufMs = mit.laufMs - (Netzweg.NETZVERLUST_FREIGABE_MIN + 1) * 60_000L,
            ),
            online = false,
        )
        assertFalse(Sperrautomaten.DIEBSTAHL.auf(Eingang.BildschirmAus, lang)
            .filterIsInstance<Automatikbefehl.Laufzeit>().single().auftrag.ziele.contains("no_change_wifi_state"))
        // Die Freigabe der gehaltenen Restriktionen folgt derselben Verzögerung.
        val gehalten = mapOf(Besitzer.DIEBSTAHL_SPERRE to Sperrautomaten.NETZWEG_RESTRIKTIONEN)
        val nochHaltend = Netzweg.auf(kurz.copy(besitz = gehalten, online = false), kurz.netz!!)
        assertTrue(nochHaltend.filterIsInstance<Automatikbefehl.Laufzeit>()
            .none { it.auftrag.besitzer == Besitzer.DIEBSTAHL_SPERRE })
        val frei = Netzweg.auf(lang.copy(besitz = gehalten), lang.netz!!)
        assertTrue(frei.filterIsInstance<Automatikbefehl.Laufzeit>()
            .any { it.auftrag.besitzer == Besitzer.DIEBSTAHL_SPERRE && !it.auftrag.an })
        // Weg fällt weg, während die Diebstahl-Sperre sie hält ⇒ zurückgeben (nur Eigenes).
        val besitz = mapOf(Besitzer.DIEBSTAHL_SPERRE to Sperrautomaten.NETZWEG_RESTRIKTIONEN + "no_config_wifi")
        val los = Netzweg.auf(ohne.copy(besitz = besitz), Netzstand(boot = 1L))
            .filterIsInstance<Automatikbefehl.Laufzeit>().single().auftrag
        assertEquals(Auftrag.Laufzeit(Besitzer.DIEBSTAHL_SPERRE, Sperrautomaten.NETZWEG_RESTRIKTIONEN, false), los)
    }

    @Test
    fun `Funk-Auto-Aus schaltet nach der Frist ab, ruht mit wifi_state im Soll, unlesbar nie`() {
        val werte = Einstellwerte(funkAusWlan = true, funkAusBt = true, funkAusMinuten = 15)
        val funk = Funklage(wlanAn = true, wlanVerbunden = false, btAn = true, btVerbunden = null)
        var stand = Netzstand(boot = 1L)
        val alarm = Eingang.Alarm(Alarmart.FUNK_AUS)
        val erst = Netzautomaten.auf(alarm, lage(stand, werte = werte, funk = funk))
        stand = nach(erst, stand)
        assertEquals(1_000_000L, stand.wlanLeerSeitLaufMs)
        assertNull(stand.btLeerSeitLaufMs) // unlesbar „verbunden“ ⇒ nie abschalten
        assertTrue(erst.any { it is Automatikbefehl.Planen && it.termin.art == Alarmart.FUNK_AUS })
        val spaeterLage = lage(stand, laufMs = 1_000_000L + 15 * 60_000L, werte = werte, funk = funk)
        val spaeter = Netzautomaten.auf(alarm, spaeterLage)
        assertEquals(listOf(Funk.WLAN), spaeter.filterIsInstance<Automatikbefehl.FunkAus>().map { it.funk })
        // wifi_state im Soll (nicht ausgesetzt) ⇒ WLAN-Auto-Aus ruht.
        val ruht = lage(stand, laufMs = 1_000_000L + 15 * 60_000L, werte = werte, funk = funk,
            soll = setOf(Netzweg.WLAN_SCHALTER))
        assertTrue(Netzautomaten.auf(alarm, ruht).none { it is Automatikbefehl.FunkAus })
        // Aus ⇒ Alarm abgesagt, Marken weg.
        val aus = Netzautomaten.auf(alarm, lage(stand, funk = funk, werte = Einstellwerte()))
        assertTrue(aus.any { it is Automatikbefehl.Absagen && it.art == Alarmart.FUNK_AUS })
        assertEquals(5 * 60_000L, FunkAutoAus.taktMs(lage(werte = werte)))
    }

    /**
     * **E-85 PO-A** „Offline-Prüfalarm nur offline mit offener Schwelle, auf die nächste Schwelle“: Für beliebige
     * Folgen von Online/Offline-Eingängen (auch der Alarm selbst) und jede Schwellenauswahl wird `OFFLINE_PRUEFUNG`
     * nur geplant, wenn das Gerät offline ist und eine Schwelle aussteht – genau auf Marke + nächste Schwelle; ohne
     * offene Schwelle oder online steht nach dem Eingang kein Termin.
     */
    @Test
    fun `E-85 Offline-Pruefalarm nur offline mit offener Schwelle auf die naechste Schwelle`() = fuerAlle(
        Arb.subsequence(Einstellwerte.OFFLINE_MINUTEN),
        Arb.list(Arb.bind(Arb.boolean().orNull(0.1), Arb.long(0L..50 * 60_000L), Arb.boolean()) { o, d, a ->
            Triple(o, d, a)
        }, 1..25),
        durchlaeufe = 600,
    ) { schwellen, folge ->
        val werte = Einstellwerte(offlineSchwellen = schwellen.toSet())
        var stand = Netzstand(boot = 1L)
        var termine = emptyMap<Alarmart, Termin>()
        var lauf = 1_000_000L
        folge.forEach { (online, schritt, alarm) ->
            lauf += schritt
            val e = if (alarm) Eingang.Alarm(Alarmart.OFFLINE_PRUEFUNG) else Eingang.Netzwechsel
            val l = lage(stand, laufMs = lauf, online = online, werte = werte).copy(termine = termine)
            val b = Netzautomaten.auf(e, l)
            stand = nach(b, stand)
            val planen = b.filterIsInstance<Automatikbefehl.Planen>()
                .filter { it.termin.art == Alarmart.OFFLINE_PRUEFUNG }
            val absagen = b.filterIsInstance<Automatikbefehl.Absagen>().any { it.art == Alarmart.OFFLINE_PRUEFUNG }
            val offen = schwellen.sorted().firstOrNull { it !in stand.offlineGefeuert }
            val seit = stand.offlineSeitLaufMs
            if (online == false && offen != null && seit != null) {
                val soll = maxOf(seit + offen * 60_000L, lauf)
                planen.forEach { assertEquals(soll, it.termin.zeitpunktMs) }
                assertFalse(absagen)
                termine = termine + (Alarmart.OFFLINE_PRUEFUNG to (planen.lastOrNull()?.termin
                    ?: termine.getValue(Alarmart.OFFLINE_PRUEFUNG)))
                assertEquals(soll, termine.getValue(Alarmart.OFFLINE_PRUEFUNG).zeitpunktMs)
            } else {
                assertTrue(planen.isEmpty())
                if (Alarmart.OFFLINE_PRUEFUNG in termine) assertTrue(absagen)
                termine = termine - Alarmart.OFFLINE_PRUEFUNG
            }
        }
    }

    @Test
    fun `E-85 Offline-Pruefalarm Ablauf 15 dann 30 dann abgesagt, Selbstheilung plant nie verschoben`() {
        val werte = Einstellwerte(offlineSchwellen = setOf(15, 30))
        val start = Netzautomaten.auf(Eingang.Netzwechsel, lage(Netzstand(boot = 1L), online = false, werte = werte))
        val s1 = nach(start, Netzstand(boot = 1L))
        val t1 = start.filterIsInstance<Automatikbefehl.Planen>().single().termin
        assertEquals(Alarmart.OFFLINE_PRUEFUNG to 1_000_000L + 15 * 60_000L, t1.art to t1.zeitpunktMs)
        // Der Alarm kommt nach 15 min: Ereignis 15, nächster Termin auf 30.
        val l2 = lage(s1, laufMs = t1.zeitpunktMs, online = false, werte = werte)
            .copy(termine = mapOf(Alarmart.OFFLINE_PRUEFUNG to t1))
        val b2 = Netzautomaten.auf(Eingang.Alarm(Alarmart.OFFLINE_PRUEFUNG), l2)
        assertEquals(listOf("15"), b2.filterIsInstance<Automatikbefehl.Ereignis>().map { it.nutzlast[MINUTEN] })
        val t2 = b2.filterIsInstance<Automatikbefehl.Planen>().single().termin
        assertEquals(1_000_000L + 30 * 60_000L, t2.zeitpunktMs)
        val s2 = nach(b2, s1)
        // Selbstheilung (PendingIntent fehlt, z. B. nach force-stop): derselbe Zeitpunkt, nie verschoben.
        val heil = Terminheilung.auf(
            lage(s2, laufMs = t1.zeitpunktMs + 60_000L, online = false, werte = werte)
                .copy(termine = mapOf(Alarmart.OFFLINE_PRUEFUNG to t2)),
            geplant = emptySet(),
        ).filterIsInstance<Automatikbefehl.Planen>().single { it.termin.art == Alarmart.OFFLINE_PRUEFUNG }
        assertEquals(t2.zeitpunktMs, heil.termin.zeitpunktMs)
        // Nach 30 min: Ereignis 30, keine Schwelle mehr offen ⇒ abgesagt.
        val l3 = lage(s2, laufMs = t2.zeitpunktMs, online = false, werte = werte)
            .copy(termine = mapOf(Alarmart.OFFLINE_PRUEFUNG to t2))
        val b3 = Netzautomaten.auf(Eingang.Alarm(Alarmart.OFFLINE_PRUEFUNG), l3)
        assertTrue(b3.any { it is Automatikbefehl.Absagen && it.art == Alarmart.OFFLINE_PRUEFUNG })
        // Online bzw. ohne Schwellen: die Selbstheilung sagt einen stehenden Alarm ab und plant keinen.
        val online = Terminheilung.auf(lage(s2, online = true, werte = werte), setOf(Alarmart.OFFLINE_PRUEFUNG))
        assertTrue(online.any { it is Automatikbefehl.Absagen && it.art == Alarmart.OFFLINE_PRUEFUNG })
        val ohne = Terminheilung.auf(lage(s2, online = false, werte = Einstellwerte()), emptySet())
        assertTrue(ohne.none { it is Automatikbefehl.Planen && it.termin.art == Alarmart.OFFLINE_PRUEFUNG })
        assertEquals(5, Alarmart.entries.size)
        assertEquals(4207, Alarmart.OFFLINE_PRUEFUNG.code)
    }

    /** M5-D3-Befund 2: erstes Bildschirm-aus nach langer Offline-Zeit, jetzt online – die alte Marke zählt nicht. */
    @Test
    fun `Diebstahl-Sperre prueft den Netzweg mit dem neuen Netzstand desselben Eingangs`() {
        val alt = Netzstand(boot = 1L, offlineSeitLaufMs = 1_000_000L - 60 * 60_000L)
        val l = lage(alt, online = true, soll = setOf(Sperrautomaten.DIEBSTAHL_ID))
        val (_, b) = Automaten.auf(Eingang.BildschirmAus, l, Forensikstand())
        val ziele = b.filterIsInstance<Automatikbefehl.Laufzeit>()
            .single { it.auftrag.besitzer == Besitzer.DIEBSTAHL_SPERRE }.auftrag.ziele
        assertTrue(ziele.containsAll(Sperrautomaten.NETZWEG_RESTRIKTIONEN)) { "$ziele" }
        // Gegenprobe: wirklich offline seit 60 min ⇒ ohne WLAN-Schalter-Sperre.
        val off = Automaten.auf(Eingang.BildschirmAus, l.copy(online = false), Forensikstand()).second
            .filterIsInstance<Automatikbefehl.Laufzeit>().single { it.auftrag.besitzer == Besitzer.DIEBSTAHL_SPERRE }
        assertTrue(off.auftrag.ziele.none { it in Sperrautomaten.NETZWEG_RESTRIKTIONEN })
    }

    @Test
    fun `Termin-Selbstheilung kennt FUNK_AUS und SIM_FRIST`() {
        val werte = Einstellwerte(funkAusWlan = true)
        val frist = Netzstand(boot = 1L, simFrist = Simfrist(0, 990_000L, 1L))
        val b = Terminheilung.auf(lage(frist, werte = werte), geplant = emptySet())
            .filterIsInstance<Automatikbefehl.Planen>().associate { it.termin.art to it.termin.zeitpunktMs }
        assertEquals(1_000_000L + 5 * 60_000L, b[Alarmart.FUNK_AUS])
        assertEquals(1_005_000L, b[Alarmart.SIM_FRIST])
        val ohne = Terminheilung.auf(lage(Netzstand(boot = 1L)), setOf(Alarmart.FUNK_AUS, Alarmart.SIM_FRIST))
        val abgesagt = ohne.map { (it as Automatikbefehl.Absagen).art }.toSet()
        assertEquals(setOf(Alarmart.FUNK_AUS, Alarmart.SIM_FRIST), abgesagt)
    }

    @Test
    fun `Reaktion WLAN_AUS ruht mit gesperrtem WLAN-Schalter`() {
        val e = Ereignis(Ereignisart.OFFLINE_SEIT, 1L, 1L, "t", mapOf(MINUTEN to "15"), Meldestufe.WARNUNG)
        val soll = Soll.LEER.copy(ids = sortedSetOf(Netzweg.WLAN_SCHALTER))
        val b = Reaktionsplanung.planen(e, setOf(Reaktion(Aktion.WLAN_AUS)), Reaktionslage(true, false, 1L, 1L, soll),
            null, false)
        assertTrue(b.single() is Befehl.Uebersprungen)
        val frei = Reaktionsplanung.planen(e, setOf(Reaktion(Aktion.WLAN_AUS)),
            Reaktionslage(true, false, 1L, 1L, Soll.LEER), null, false)
        assertTrue(frei.single() is Befehl.Geraet)
    }
}
