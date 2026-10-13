package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.ereignis.ABGELAUFEN
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.FRIST
import de.ble1st.vigil.kern.ereignis.MINUTEN
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.OFFEN
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId

/** SIM-Zustand eines Slots (vereinfacht aus `TelephonyManager.SIM_STATE_*`). */
enum class Simzustand {
    /** `SIM_STATE_READY`. */
    BEREIT,

    /** `SIM_STATE_ABSENT` – Slot leer. */
    FEHLT,

    /** `SIM_STATE_UNKNOWN` (etwa während eines Modem-Neustarts) – kein Beweis für eine Entnahme. */
    UNBEKANNT,

    /** Alles andere (PIN verlangt, gesperrt, nicht bereit …) – eine Karte steckt. */
    ANDERS,
}

/**
 * Der Mobilfunk-Datenweg (L5-Fakten, Warden `data/Netzweg.kt` `NetzwegStand`): `null` = nicht lesbar bzw. ohne
 * Telefonie.
 */
data class Netzweglage(val mobileDatenAn: Boolean?, val flugmodusAn: Boolean?, val simBereit: Boolean?) {
    /** Daten an, Flugmodus aus, SIM bereit – gleich `pruefstelle/L05Netzweg.mobilfunkwegBelegt`. */
    val belegt: Boolean get() = mobileDatenAn == true && flugmodusAn == false && simBereit == true

    /** Warum nicht belegt (Protokoll, Zustand); `null` = belegt. */
    fun grund(): String? = when {
        simBereit == null && mobileDatenAn == null -> "Mobilfunk nicht lesbar"
        simBereit != true -> if (simBereit == null) "SIM-Zustand nicht lesbar" else "SIM nicht bereit"
        flugmodusAn != false -> if (flugmodusAn == null) "Flugmodus nicht lesbar" else "Flugmodus an"
        mobileDatenAn != true -> if (mobileDatenAn == null) "mobile Daten nicht lesbar" else "mobile Daten aus"
        else -> null
    }

    companion object {
        val UNLESBAR: Netzweglage = Netzweglage(null, null, null)
    }
}

/** Funkzustand für #41 (`null` = nicht lesbar ⇒ nie abschalten). */
data class Funklage(
    val wlanAn: Boolean? = null,
    val wlanVerbunden: Boolean? = null,
    val btAn: Boolean? = null,
    val btVerbunden: Boolean? = null,
)

/** Die beiden Funkarten des Funk-Auto-Aus (#41) und der Reaktionen `WLAN_AUS`/`BT_AUS`. */
enum class Funk(val titel: String) { WLAN("WLAN"), BT("Bluetooth") }

/** Offene SIM-Frist (#38): Slot, Beginn (Laufzeit), Boot, Wartevorgänge bei unlesbarem SIM-Zustand. */
data class Simfrist(val slot: Int, val seitLaufMs: Long, val boot: Long, val versuche: Int = 0)

/**
 * **Persistenter Stand der Netz-Automaten** #38/#39/#41 (`:daten/zustand/netz.json`). Laufzeit-Marken
 * (`elapsedRealtime`) gelten nur im Boot [boot]; ein neuer Boot verwirft sie (Warden: Marke größer als „jetzt“).
 *
 * @property sim letzter gesehener Zustand je Slot (Grundlinie des Übergangs READY → ABSENT).
 * @property simAusgeloest `BOOT_COUNT` der letzten Auslösung – höchstens **eine** je Boot (PS-1).
 * @property offlineSeitLaufMs Beginn der laufenden Offline-Phase; `null` = online.
 * @property offlineGefeuert in dieser Phase schon gemeldete Schwellen (Minuten).
 * @property wlanLeerSeitLaufMs / [btLeerSeitLaufMs] Beginn „an, aber unverbunden“ (Funk-Auto-Aus).
 */
data class Netzstand(
    val boot: Long? = null,
    val sim: Map<Int, Simzustand> = emptyMap(),
    val simFrist: Simfrist? = null,
    val simAusgeloest: Long? = null,
    val offlineSeitLaufMs: Long? = null,
    val offlineGefeuert: Set<Int> = emptySet(),
    val wlanLeerSeitLaufMs: Long? = null,
    val btLeerSeitLaufMs: Long? = null,
)

/** Port: der [Netzstand] (`:daten`). [lesen] wirft bei unlesbarer Datei (dann ruhen die Netz-Automaten). */
interface Netzablage {
    fun lesen(): Netzstand

    fun schreiben(s: Netzstand): Result<Unit>
}

/**
 * **#38 SIM-Notschalter** (Warden `sentinel/SimKillswitch.kt`, **ohne Löschen**, E-8): Ausgelöst wird nur ein
 * **Übergang** „Slot war BEREIT → Slot FEHLT“ bei **gesperrtem** Gerät (Keyguard) und eingeschalteter
 * Automatik-Einstellung `simNotschalter` – nie ein leerer Slot, ein SIM-Wechsel am entsperrten Gerät, Flugmodus oder
 * eine SIM, die ihre PIN verlangt. Ein neuer Boot erfasst nur die Grundlinie (WD-22: SIM am ausgeschalteten Gerät
 * entnommen löst nichts aus), und je Boot gibt es höchstens **eine** Auslösung (PS-1).
 *
 * Folge: Ereignis `SIM_ENTNOMMEN_GESPERRT` (GEFAHR) mit Nutzlast `frist = offen` – die Reaktionstabelle meldet sofort,
 * alle übrigen Reaktionen (Standard `SPERREN`, optional `KIOSK_EIN`/`NEUSTART_BFU`) warten das **Abbruch-Fenster**
 * [FRIST_MS] ab (Alarm `SIM_FRIST`). Wird das Gerät in der Frist entsperrt oder steckt die SIM wieder, bleibt das
 * Ereignis stehen, die Reaktion außer `MELDEN` entfällt (PS-2). Nach der Frist (gesperrt, Slot leer) läuft die
 * Reaktion mit `frist = abgelaufen` ([Automatikbefehl.Reaktion]). Ein unlesbarer SIM-Zustand verlängert die Frist
 * höchstens [MAX_WARTEN]-mal (Warden `decideWipe` WAIT), danach Abbruch.
 */
object SimNotschalter {
    const val FRIST_MS: Long = 15_000L
    const val MAX_WARTEN: Int = 4
    private val A = Automat.SIM_NOTSCHALTER

    /** @param neuerBoot der Stand stammt aus einem früheren Boot (oder es gibt noch keinen): nur Grundlinie. */
    fun auf(e: Eingang, l: Automatiklage, s: Netzstand, neuerBoot: Boolean): Pair<Netzstand, List<Automatikbefehl>> {
        val frist = s.simFrist
        return when {
            neuerBoot -> l.sim?.let { s.copy(sim = it) to emptyList() } ?: (s to emptyList())
            e is Eingang.Alarm && e.art == Alarmart.SIM_FRIST -> fristEnde(l, s)
            frist != null && l.gesperrt == false ->
                abbrechen(l.sim?.let { s.copy(sim = it) } ?: s, "Gerät in der Frist entsperrt")
            e in AUSWERTEN || e is Eingang.Alarm -> auswerten(l, s)
            else -> s to emptyList()
        }
    }

    /** Eingänge, bei denen die Slots gelesen und verglichen werden (Warden: SIM-Signal, Bildschirm an/aus). */
    private val AUSWERTEN: Set<Eingang> = setOf(
        Eingang.SimWechsel, Eingang.BildschirmAus, Eingang.BildschirmAn, Eingang.Entsperrt, Eingang.Boot,
        Eingang.Takt,
    )

    private fun auswerten(l: Automatiklage, s: Netzstand): Pair<Netzstand, List<Automatikbefehl>> {
        val jetzt = l.sim ?: return s to emptyList()
        val neu = s.copy(sim = jetzt)
        val slot = jetzt.keys.sorted().firstOrNull { s.sim[it] == Simzustand.BEREIT && jetzt[it] == Simzustand.FEHLT }
        return when {
            slot == null || !l.werte.simNotschalter -> neu to emptyList()
            l.gesperrt != true -> neu to listOf(
                Automatikbefehl.Zeile(
                    A,
                    "SIM aus Slot ${slot + 1} bei entsperrtem Gerät entnommen – SIM-Notschalter bewusst nicht " +
                        "ausgelöst",
                ),
            )
            s.simAusgeloest == l.boot -> neu to listOf(
                Automatikbefehl.Zeile(
                    A,
                    "SIM aus Slot ${slot + 1} erneut entnommen – in diesem Gerätestart schon ausgelöst",
                ),
            )
            else -> ausloesen(l, neu, slot)
        }
    }

    private fun ausloesen(l: Automatiklage, s: Netzstand, slot: Int): Pair<Netzstand, List<Automatikbefehl>> {
        val text = "SIM aus Slot ${slot + 1} bei gesperrtem Gerät entnommen"
        val neu = s.copy(simFrist = Simfrist(slot, l.laufMs, l.boot), simAusgeloest = l.boot)
        return neu to listOf(
            Automatikbefehl.Ereignis(A, Ereignisart.SIM_ENTNOMMEN_GESPERRT, Meldestufe.GEFAHR, nutzlast(text, OFFEN)),
            Automatikbefehl.Planen(A, Termin(Alarmart.SIM_FRIST, l.laufMs + FRIST_MS, l.boot)),
        )
    }

    /** Ende der Frist (Alarm): Warden `decideWipe` ohne Löschen. */
    private fun fristEnde(l: Automatiklage, s: Netzstand): Pair<Netzstand, List<Automatikbefehl>> {
        val f = s.simFrist ?: return s to listOf(Automatikbefehl.Absagen(A, Alarmart.SIM_FRIST))
        val zustand = l.sim?.get(f.slot)
        val vergangen = l.laufMs - f.seitLaufMs
        return when {
            f.boot != l.boot -> abbrechen(s, "ein Neustart liegt dazwischen")
            l.gesperrt != true -> abbrechen(s, "Gerät in der Frist entsperrt")
            zustand == null || zustand == Simzustand.UNBEKANNT -> warten(l, s, f)
            zustand != Simzustand.FEHLT -> abbrechen(s, "SIM wieder erkannt")
            vergangen < FRIST_MS -> s to listOf(
                Automatikbefehl.Planen(A, Termin(Alarmart.SIM_FRIST, f.seitLaufMs + FRIST_MS, f.boot, f.versuche)),
            )
            else -> s.copy(simFrist = null) to listOf(
                Automatikbefehl.Absagen(A, Alarmart.SIM_FRIST),
                Automatikbefehl.Zeile(
                    A,
                    "SIM-Notschalter: Frist abgelaufen, Gerät gesperrt, Slot leer – Reaktion folgt",
                ),
                Automatikbefehl.Reaktion(
                    A,
                    Ereignisart.SIM_ENTNOMMEN_GESPERRT,
                    Meldestufe.GEFAHR,
                    nutzlast("SIM aus Slot ${f.slot + 1} bei gesperrtem Gerät entnommen", ABGELAUFEN),
                ),
            )
        }
    }

    private fun warten(l: Automatiklage, s: Netzstand, f: Simfrist): Pair<Netzstand, List<Automatikbefehl>> {
        if (f.versuche >= MAX_WARTEN) return abbrechen(s, "SIM-Zustand nicht lesbar")
        val neu = f.copy(versuche = f.versuche + 1)
        return s.copy(simFrist = neu) to listOf(
            Automatikbefehl.Planen(A, Termin(Alarmart.SIM_FRIST, l.laufMs + FRIST_MS, f.boot, neu.versuche)),
        )
    }

    /** PS-2: Ereignis bleibt, die Reaktion außer `MELDEN` entfällt. */
    private fun abbrechen(s: Netzstand, grund: String): Pair<Netzstand, List<Automatikbefehl>> =
        s.copy(simFrist = null) to listOf(
            Automatikbefehl.Absagen(A, Alarmart.SIM_FRIST),
            Automatikbefehl.Zeile(A, "SIM-Notschalter: Reaktion abgebrochen – $grund (das Ereignis bleibt)"),
        )

    private fun nutzlast(text: String, frist: String) = mapOf(TEXT to text, FRIST to frist)
}

/**
 * **#39 Offline-Wächter** (Warden `sentinel/OfflineWatch.kt`): Marke „offline seit“ (`elapsedRealtime`, persistent)
 * beim ersten Eingang ohne Standardnetz; je eingestellter Schwelle (15/30/60/120 min, Automatik-Einstellung
 * `offlineSchwellen`, Standard leer = aus wie Warden ohne Regel) **genau einmal** je Offline-Phase
 * `OFFLINE_SEIT(n)` (WARNUNG), aufsteigend (PO-1); wieder online ⇒ Marke und gemeldete Schwellen fallen weg. Die Marke
 * wird **vor** dem Ereignis gespeichert (Befehl `Stand` zuerst). Geprüft wird bei jedem Eingang (Netz-Rückruf,
 * Bildschirm, Entsperren, Alarme, 6 h, Dienststart) – einen Minutentakt gibt es nicht. **E-85:** Solange das Gerät
 * offline ist und eine Schwelle noch aussteht, steht der Alarm `OFFLINE_PRUEFUNG` auf genau dieser nächsten Schwelle
 * (Marke + n min); online, ohne Schwellen oder nach der letzten Schwelle wird er abgesagt. Die Marke dient auch dem
 * Netzweg (#40: „seit über 5 min kein Netz“).
 */
object Offline {
    const val MINUTE_MS: Long = 60_000L
    private val A = Automat.OFFLINE

    fun auf(l: Automatiklage, s: Netzstand, e: Eingang = Eingang.Takt): Pair<Netzstand, List<Automatikbefehl>> {
        // Marke größer als „jetzt“ (BOOT_COUNT nicht lesbar, Warden): neue Phase.
        val zukunft = (s.offlineSeitLaufMs ?: 0L) > l.laufMs
        val basis = if (zukunft) s.copy(offlineSeitLaufMs = null, offlineGefeuert = emptySet()) else s
        val (neu, befehle) = when (l.online) {
            null -> s to emptyList()
            true -> mitNetz(l, basis)
            false -> ohneNetz(l, basis)
        }
        return neu to befehle + listOfNotNull(pruefalarm(e, l, neu))
    }

    /**
     * E-85: Zeitpunkt der nächsten Offline-Prüfung (Laufzeit) – Marke + nächste nicht gemeldete Schwelle, frühestens
     * jetzt; `null` = kein Alarm nötig (online, unbekannt, keine Schwelle offen, Marke aus einem anderen Boot).
     */
    fun naechstePruefung(l: Automatiklage, s: Netzstand): Long? {
        val seit = s.offlineSeitLaufMs?.takeIf { l.online == false && it <= l.laufMs }
        val naechste = l.werte.offlineSchwellen.sorted().firstOrNull { it !in s.offlineGefeuert }
        return if (seit == null || naechste == null) null else maxOf(seit + naechste * MINUTE_MS, l.laufMs)
    }

    /** E-85: planen, wenn der Termin fehlt/abweicht oder der Alarm gerade kam; sonst absagen, wenn noch einer steht. */
    private fun pruefalarm(e: Eingang, l: Automatiklage, s: Netzstand): Automatikbefehl? {
        val t = naechstePruefung(l, s)
        val alt = l.termine[Alarmart.OFFLINE_PRUEFUNG]
        val alarm = e is Eingang.Alarm && e.art == Alarmart.OFFLINE_PRUEFUNG
        return when {
            t == null -> Automatikbefehl.Absagen(A, Alarmart.OFFLINE_PRUEFUNG).takeIf { alt != null || alarm }
            alarm || alt == null || alt.zeitpunktMs != t || alt.boot != l.boot ->
                Automatikbefehl.Planen(A, Termin(Alarmart.OFFLINE_PRUEFUNG, t, l.boot))
            else -> null
        }
    }

    private fun mitNetz(l: Automatiklage, basis: Netzstand): Pair<Netzstand, List<Automatikbefehl>> {
        val zeile = basis.offlineSeitLaufMs?.takeIf { basis.offlineGefeuert.isNotEmpty() }?.let { seit ->
            Automatikbefehl.Zeile(A, "Wieder online nach ${(l.laufMs - seit) / MINUTE_MS} min ohne Netz")
        }
        return basis.copy(offlineSeitLaufMs = null, offlineGefeuert = emptySet()) to listOfNotNull(zeile)
    }

    private fun ohneNetz(l: Automatiklage, basis: Netzstand): Pair<Netzstand, List<Automatikbefehl>> {
        val seit = basis.offlineSeitLaufMs ?: l.laufMs
        val faellig = l.werte.offlineSchwellen.sorted()
            .filter { m -> m !in basis.offlineGefeuert && l.laufMs - seit >= m * MINUTE_MS }
        val neu = basis.copy(offlineSeitLaufMs = seit, offlineGefeuert = basis.offlineGefeuert + faellig)
        return neu to faellig.map { m ->
            Automatikbefehl.Ereignis(
                A,
                Ereignisart.OFFLINE_SEIT,
                Meldestufe.WARNUNG,
                mapOf(MINUTEN to m.toString(), TEXT to "Gerät seit mindestens $m Minuten offline"),
            )
        }
    }

    /** Minuten ohne Netz in diesem Boot; `null` = online oder unbekannt. */
    fun offlineMinuten(l: Automatiklage, s: Netzstand): Long? =
        s.offlineSeitLaufMs?.takeIf { s.boot == l.boot && it <= l.laufMs }?.let { (l.laufMs - it) / MINUTE_MS }
}

/**
 * **#40 Netzweg** (Warden `sentinel/NetzwegWaechter.kt`, P-06, Plan §2.6): Die WLAN-Schalter-Sperre (`wifi_state`)
 * darf nie ohne Mobilfunk-Datenweg wirken. Fällt der Weg weg (SIM weg, Flugmodus, mobile Daten aus, unlesbar, oder
 * seit über [NETZVERLUST_MIN] min kein Netz), wird die **Laufzeitwirkung ausgesetzt** – `Auftrag.Laufzeit` mit dem
 * Besitzer [Besitzer.NETZWEG]; **der Soll bleibt** (Invariante 1), der Soll-Abgleich lässt die ausgesetzte ID in
 * Ruhe. Kommt der Weg zurück, wird sie wieder wirksam (über die Prüfstelle, fail-closed). Hält die Diebstahl-Sperre
 * WLAN-Schalter oder Mobilfunk-Einstellungen ([Sperrautomaten.NETZWEG_RESTRIKTIONEN]), gibt sie sie zurück
 * (Warden `LockscreenLockdownManager.netzwegVerloren`) – bei bloßem Netzverlust (Mobilfunkweg belegt) erst nach
 * [NETZVERLUST_FREIGABE_MIN] min und mit Protokollzeile (W-15: Abschirmung darf die Sperre nicht schnell aufheben).
 */
object Netzweg {
    val WLAN_SCHALTER: KatalogId = KatalogId("wifi_state")
    const val NETZVERLUST_MIN: Long = 5
    private val A = Automat.NETZWEG

    /**
     * W-15: Verzögerung, nach der ein bloßer **Netzverlust** (Mobilfunkweg belegt, aber kein Netz) die Restriktionen
     * der Diebstahl-Sperre freigibt. Fehlt der Mobilfunkweg selbst (SIM, Flugmodus, Daten), gilt weiter sofort; ein
     * Netzverlust allein (Abschirmung, Störung, SIM-Zustand) hebelt die Sperre erst nach dieser Zeit aus.
     */
    const val NETZVERLUST_FREIGABE_MIN: Long = 60

    /** Grund, die WLAN-Schalter-Sperre auszusetzen; `null` = Mobilfunkweg belegt und Netz da (oder erst kurz weg). */
    fun grund(l: Automatiklage, s: Netzstand): String? = l.netzweg.grund()
        ?: Offline.offlineMinuten(l, s)?.takeIf { it >= NETZVERLUST_MIN }?.let { "seit über 5 Minuten kein Netz" }

    /**
     * W-15: Grund, WLAN-Schalter und Mobilfunk-Einstellungen der **Diebstahl-Sperre** freizugeben (und gar nicht erst
     * zu setzen): der fehlende Mobilfunkweg oder ein Netzverlust von mindestens [NETZVERLUST_FREIGABE_MIN] min;
     * `null` = die Sperre hält.
     */
    fun freigabeGrund(l: Automatiklage, s: Netzstand): String? = l.netzweg.grund()
        ?: Offline.offlineMinuten(l, s)?.takeIf { it >= NETZVERLUST_FREIGABE_MIN }
            ?.let { "seit über $NETZVERLUST_FREIGABE_MIN Minuten kein Netz" }

    fun auf(l: Automatiklage, s: Netzstand): List<Automatikbefehl> {
        val grund = grund(l, s)
        val freigabe = freigabeGrund(l, s)
        val ausgesetzt = l.eigene(Besitzer.NETZWEG)
        val wlanSoll = WLAN_SCHALTER in l.soll
        val diebstahl = l.eigene(Besitzer.DIEBSTAHL_SPERRE) intersect Sperrautomaten.NETZWEG_RESTRIKTIONEN
        return if (grund != null) {
            listOfNotNull(
                Automatikbefehl.Laufzeit(A, Auftrag.Laufzeit(Besitzer.NETZWEG, setOf(WLAN_SCHALTER.wert), an = false))
                    .takeIf { wlanSoll },
                Automatikbefehl.Zeile(
                    A,
                    "Netzweg: WLAN-Sperre ausgesetzt – kein Mobilfunk-Datenweg ($grund); Soll bleibt",
                )
                    .takeIf { wlanSoll && WLAN_SCHALTER.wert !in ausgesetzt },
                Automatikbefehl.Laufzeit(A, Auftrag.Laufzeit(Besitzer.DIEBSTAHL_SPERRE, diebstahl, an = false))
                    .takeIf { freigabe != null && diebstahl.isNotEmpty() },
                Automatikbefehl.Zeile(
                    A,
                    "Diebstahl-Sperre: WLAN-Schalter und Mobilfunk-Einstellungen freigegeben – kein " +
                        "Mobilfunk-Datenweg ($freigabe)",
                ).takeIf { freigabe != null && diebstahl.isNotEmpty() },
            )
        } else if (WLAN_SCHALTER.wert in ausgesetzt) {
            listOf(
                Automatikbefehl.Laufzeit(A, Auftrag.Laufzeit(Besitzer.NETZWEG, setOf(WLAN_SCHALTER.wert), an = true)),
                Automatikbefehl.Zeile(A, "Netzweg: Mobilfunk-Datenweg wieder da – WLAN-Sperre wieder wirksam"),
            )
        } else {
            emptyList()
        }
    }
}

/**
 * **#41 Funk-Auto-Aus** (Warden `sentinel/RadioAutoOffManager.kt`, E-18, Automatik-Einstellung E-26, Standard aus):
 * WLAN bzw. Bluetooth, die seit [de.ble1st.vigil.kern.modell.Einstellwerte.funkAusMinuten] eingeschaltet, aber
 * unverbunden sind, werden abgeschaltet (Befehl `FunkAus`, nur `:geraet`). Unlesbar ⇒ wie „verbunden“ (nie
 * abschalten). Das WLAN-Auto-Aus **ruht**, solange der WLAN-Schalter als Richtlinie gesperrt ist (`wifi_state` im
 * Soll und nicht vom Netzweg ausgesetzt) – sonst könnte der Nutzer WLAN nicht wieder einschalten (Warden
 * `wlanAutoAusRuht`). Setzt nie eine Restriktion und keinen Soll. Takt: Alarm `FUNK_AUS` alle
 * max(5 min, Frist/3) (Warden `checkIntervalMillis`); geplant von hier, geheilt von der Termin-Selbstheilung.
 */
object FunkAutoAus {
    const val MIN_TAKT_MS: Long = 5 * 60_000L
    private val A = Automat.FUNK_AUS

    fun aktiv(l: Automatiklage): Boolean = l.werte.funkAusWlan || l.werte.funkAusBt

    /** Warden `checkIntervalMillis`: ein Drittel der Frist, nie öfter als alle 5 min. */
    const val TAKT_TEILER: Int = 3

    fun taktMs(l: Automatiklage): Long =
        maxOf(MIN_TAKT_MS, l.werte.funkAusMinuten * Offline.MINUTE_MS / TAKT_TEILER)

    /** WLAN-Auto-Aus ruht: `wifi_state` im Soll und nicht ausgesetzt. */
    fun wlanRuht(l: Automatiklage): Boolean =
        Netzweg.WLAN_SCHALTER in l.soll && Netzweg.WLAN_SCHALTER.wert !in l.eigene(Besitzer.NETZWEG)

    fun auf(e: Eingang, l: Automatiklage, s: Netzstand): Pair<Netzstand, List<Automatikbefehl>> {
        val alarm = e is Eingang.Alarm && e.art == Alarmart.FUNK_AUS
        return when {
            !aktiv(l) -> s.copy(wlanLeerSeitLaufMs = null, btLeerSeitLaufMs = null) to
                listOfNotNull(Automatikbefehl.Absagen(A, Alarmart.FUNK_AUS).takeIf { alarm })
            !alarm && e != Eingang.Takt && e != Eingang.Boot -> s to emptyList()
            else -> pruefen(l, s, alarm)
        }
    }

    private fun pruefen(l: Automatiklage, s: Netzstand, alarm: Boolean): Pair<Netzstand, List<Automatikbefehl>> {
        val frist = l.werte.funkAusMinuten * Offline.MINUTE_MS
        val (wlanSeit, wlan) = pruefen(
            Funk.WLAN, l.werte.funkAusWlan && !wlanRuht(l), l.funk.wlanAn, l.funk.wlanVerbunden,
            s.wlanLeerSeitLaufMs, l, frist,
        )
        val (btSeit, bt) =
            pruefen(Funk.BT, l.werte.funkAusBt, l.funk.btAn, l.funk.btVerbunden, s.btLeerSeitLaufMs, l, frist)
        val planen = Automatikbefehl.Planen(A, Termin(Alarmart.FUNK_AUS, l.laufMs + taktMs(l), l.boot))
            .takeIf { alarm }
        return s.copy(wlanLeerSeitLaufMs = wlanSeit, btLeerSeitLaufMs = btSeit) to
            listOfNotNull(wlan, bt, planen)
    }

    /** Ein Funk: neue Leerlauf-Marke und ggf. der Abschaltbefehl. */
    @Suppress("LongParameterList") // eine Funkart, alles Werte
    private fun pruefen(
        funk: Funk,
        an: Boolean,
        ein: Boolean?,
        verbunden: Boolean?,
        seit: Long?,
        l: Automatiklage,
        frist: Long,
    ): Pair<Long?, Automatikbefehl?> = when {
        !an || ein != true || verbunden != false -> null to null
        seit == null || seit > l.laufMs -> l.laufMs to null
        l.laufMs - seit < frist -> seit to null
        else -> null to Automatikbefehl.FunkAus(A, funk, l.werte.funkAusMinuten)
    }
}

/**
 * Die Netz-Automaten zusammen (#38 → #39 → #40 → #41, fester Ablauf, ein gemeinsamer [Netzstand]): Hat sich der
 * Stand geändert, steht der Befehl `Stand` **vor** allen übrigen (Marken und gemeldete Schwellen sind gespeichert,
 * bevor ein Ereignis entsteht – stirbt der Prozess dazwischen, meldet nichts doppelt).
 */
object Netzautomaten {
    fun auf(e: Eingang, l: Automatiklage): List<Automatikbefehl> {
        val s0 = l.netz ?: return emptyList()
        // Ein neuer Boot verwirft alle Laufzeit-Marken und die offene Frist; die SIM erfasst nur die Grundlinie.
        val neuerBoot = s0.boot == null || s0.boot != l.boot
        val basis = if (neuerBoot) Netzstand(boot = l.boot, sim = s0.sim, simAusgeloest = s0.simAusgeloest) else s0
        val (s1, sim) = SimNotschalter.auf(e, l, basis, neuerBoot)
        val (s2, offline) = Offline.auf(l, s1, e)
        val netzweg = Netzweg.auf(l, s2)
        val (s3, funk) = FunkAutoAus.auf(e, l, s2)
        val stand = if (s3 != s0) listOf(Automatikbefehl.Stand(Automat.OFFLINE, s3)) else emptyList()
        return stand + sim + offline + netzweg + funk
    }
}
