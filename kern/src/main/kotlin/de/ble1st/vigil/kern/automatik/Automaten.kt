package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.waechter.pruefwert

/**
 * **Sperr-Automat** (Plan §2.4 Schablone 2, Warden WD-04): bei `BILDSCHIRM_AUS` – nur mit [sollId] im Soll – die
 * [ziele] als Laufzeitwirkung setzen (der Pfad setzt nur, was weder im Soll steht noch schon gesetzt ist, und trägt
 * es **vor** der Wirkung in die Besitzliste ein); bei `ENTSPERRT` – und bei `BILDSCHIRM_AN` ohne Sperrbildschirm
 * (Sperrverzögerung, Smart Lock: dann kommt nie ein `USER_PRESENT`) – **nur das Gemerkte** zurücknehmen, auch wenn
 * die Richtlinie inzwischen aus ist. Beim Boot: unlesbar (F-06) ⇒ setzen, gesperrt ⇒ mit [keyguardPruefen] erst
 * nach der Nachprüfung setzen (N-2: der Boot-Eingang kommt nach dem Direktstart erst mit der ersten Entsperrung),
 * sonst Gemerktes zurück. Der Soll ändert sich nie.
 *
 * **V-6 ([keyguardPruefen]):** Bei „Display aus“ **ohne** bestätigte Displaysperre (`gesperrt == false`, etwa
 * Sperrverzögerung oder gar keine Sperre) wird nicht sofort gesetzt, sondern nach [KEYGUARD_WARTEN_MS] erneut
 * geprüft ([Eingang.SperrePruefen]) und nur bei dann gesperrtem Gerät gesetzt. `null` (unlesbar) bleibt
 * fail-closed: sofort setzen. Eine Sperrverzögerung über [KEYGUARD_WARTEN_MS] wirkt damit erst beim nächsten
 * Display-aus (dokumentierte Grenze).
 */
class Sperrautomat(
    val automat: Automat,
    val besitzer: String,
    val sollId: KatalogId,
    private val keyguardPruefen: Boolean = false,
    private val ziele: (Automatiklage) -> Set<String>,
) {
    fun auf(e: Eingang, l: Automatiklage): List<Automatikbefehl> = when (e) {
        Eingang.BildschirmAus -> bildschirmAus(l)
        Eingang.SperrePruefen -> if (keyguardPruefen && l.gesperrt == true) setzen(l) else emptyList()
        Eingang.Entsperrt -> zuruecknehmen(l)
        Eingang.BildschirmAn -> if (l.gesperrt == false) zuruecknehmen(l) else emptyList()
        // F-06: Beim Boot ist ein nicht lesbarer Sperrzustand fail-closed ein „gesperrt“ (das Gerät ist nach dem Start
        // gesperrt); das Gesetzte nimmt das nächste Entsperren bzw. Display-an ohne Sperre wieder zurück.
        // N-2 (Emulatortest Runde 3): seit dem Direktstart läuft der Boot-Eingang erst nach der ersten Entsperrung,
        // der Keyguard liest dann noch kurz „gesperrt“ (im Abgang). Ein lesbares „gesperrt“ wird deshalb wie bei V-6
        // nach [KEYGUARD_WARTEN_MS] nachgeprüft und nur dann gesetzt; unlesbar bleibt sofort (fail-closed).
        Eingang.Boot -> boot(l)
        else -> emptyList()
    }

    private fun boot(l: Automatiklage): List<Automatikbefehl> = when (l.gesperrt) {
        false -> zuruecknehmen(l)
        true -> if (keyguardPruefen && sollId in l.soll) warten() else setzen(l)
        null -> setzen(l)
    }

    private fun bildschirmAus(l: Automatiklage): List<Automatikbefehl> =
        if (keyguardPruefen && l.gesperrt == false && sollId in l.soll) warten() else setzen(l)

    private fun warten(): List<Automatikbefehl> =
        listOf(Automatikbefehl.Warten(automat, KEYGUARD_WARTEN_MS, Eingang.SperrePruefen))

    private fun setzen(l: Automatiklage): List<Automatikbefehl> {
        val z = ziele(l)
        return if (sollId in l.soll && z.isNotEmpty()) {
            listOf(Automatikbefehl.Laufzeit(automat, Auftrag.Laufzeit(besitzer, z, an = true)))
        } else {
            emptyList()
        }
    }

    companion object {
        /** V-6: Wartezeit bis zur zweiten Keyguard-Prüfung nach „Display aus“ (Standard-Sperrverzögerung 5 s). */
        const val KEYGUARD_WARTEN_MS: Long = 10_000L
    }

    /** PA-U1/PA-D1: zurückgenommen wird genau die eigene Besitzliste – nie etwas anderes. */
    private fun zuruecknehmen(l: Automatiklage): List<Automatikbefehl> {
        val eigene = l.eigene(besitzer)
        if (eigene.isEmpty()) return emptyList()
        return listOf(Automatikbefehl.Laufzeit(automat, Auftrag.Laufzeit(besitzer, eigene, an = false)))
    }
}

/** Die beiden Sperr-Automaten #25 und #29. */
object Sperrautomaten {
    val USB_FILE_TRANSFER: KatalogId = KatalogId("usb_file_transfer")
    val USB_DATENLEITUNG: KatalogId = KatalogId("usb_data_signaling")
    val USB_AUTOSPERRE_ID: KatalogId = KatalogId("usb_autolock_on_screen_off")
    val DIEBSTAHL_ID: KatalogId = KatalogId("lockscreen_lockdown")

    /**
     * V-2: `no_config_tethering` beendet in AOSP (`Tethering.UserRestrictionActionListener`) einen laufenden
     * Hotspot und verhindert den Start bis zum Entsperren; mit
     * [de.ble1st.vigil.kern.modell.Einstellwerte.hotspotBeiSperre] entfällt sie aus der Sperrliste.
     */
    const val TETHERING: String = "no_config_tethering"

    /**
     * Diebstahl-Sperre: genau die Grundliste von Warden `LockscreenLockdownManager.sperrListe` (API ≥ 28) – Flugmodus,
     * Standort, WLAN-Netze, Bluetooth-Kopplung, Hotspot. WLAN-Schalter und Mobilfunk-Einstellungen
     * ([NETZWEG_RESTRIKTIONEN], P-06) kommen seit M5 Dl. 3 **nur mit belegtem Mobilfunk-Datenweg** dazu (#40).
     */
    val DIEBSTAHL_RESTRIKTIONEN: Set<String> = sortedSetOf(
        "no_airplane_mode",
        "no_config_location",
        "no_config_wifi",
        "no_config_bluetooth",
        TETHERING,
    )

    /**
     * #40 (P-06, Warden `LockscreenLockdownManager`): WLAN-Schalter (`DISALLOW_CHANGE_WIFI_STATE`, API 33) und
     * Mobilfunk-Einstellungen (`DISALLOW_CONFIG_MOBILE_NETWORKS`) – nur bei belegtem Mobilfunk-Datenweg, der Netzweg
     * gibt sie zurück, sobald er wegfällt.
     */
    val NETZWEG_RESTRIKTIONEN: Set<String> = sortedSetOf("no_change_wifi_state", "no_config_mobile_networks")

    /**
     * **#25 USB-Auto-Sperre** (Warden `UsbAutoLockManager`): `usb_file_transfer` (MTP/PTP); die Hardware-Variante
     * `usb_data_signaling` nur mit der Automatik-Einstellung [de.ble1st.vigil.kern.modell.Einstellwerte.usbHardware],
     * wenn das Gerät sie kann und kein vertrautes Zubehör verbunden ist (Kopfhörer, Android Auto).
     */
    val USB: Sperrautomat = Sperrautomat(Automat.USB_AUTOSPERRE, Besitzer.USB_AUTOSPERRE, USB_AUTOSPERRE_ID) { l ->
        val hardware = l.werte.usbHardware && l.usbAbschaltbar == true && !l.vertrautVerbunden
        setOfNotNull(USB_FILE_TRANSFER.wert, USB_DATENLEITUNG.wert.takeIf { hardware })
    }

    /**
     * **#29 Diebstahl-Sperre** (Warden `LockscreenLockdownManager`, WD-04). Das Mikrofon (N18) setzt die
     * [Mikrofonsperre] als eigenen Auftrag mit demselben Besitzer – das Entsperren nimmt es hier mit zurück; ebenso
     * die Kamera ([Kamerasperre], Katalog-ID `camera_dpm` als Ziel – steht sie im Soll, gibt der Pfad nur den Besitz
     * ab, die Kamera bleibt aus).
     */
    val DIEBSTAHL: Sperrautomat = Sperrautomat(
        Automat.DIEBSTAHL_SPERRE, Besitzer.DIEBSTAHL_SPERRE, DIEBSTAHL_ID, keyguardPruefen = true,
    ) { l ->
        // P-06: WLAN-Schalter und Mobilfunk-Einstellungen nur mit Mobilfunk-Datenweg (gleiche Prüfung wie der Netzweg).
        val netzweg = l.netz != null && Netzweg.freigabeGrund(l, l.netz) == null
        val basis = DIEBSTAHL_RESTRIKTIONEN.filterNot { l.werte.hotspotBeiSperre && it == TETHERING }.toSet()
        if (netzweg) basis + NETZWEG_RESTRIKTIONEN else basis
    }
}

/**
 * Zustand des USB-Wächters #27 (nur im Prozess, wie Warden): [daten] = letzter USB-Datenzustand (`null` = noch
 * keine Grundlinie), [letzterAlarmLaufMs] für die 30-s-Entprellung.
 */
data class Forensikstand(val daten: Boolean? = null, val letzterAlarmLaufMs: Long? = null)

/**
 * **#27 USB-Wächter / Forensik** und **#26 Zubehör-Liste** (Warden `WardenGuardService.onUsbState`,
 * `ForensikZubehoer`, `UsbAccessoryAllowlist`): Eine **neue** USB-Datenverbindung (Flanke aus → an, nicht der
 * Sticky-Anfangswert) bei **gesperrtem** Gerät ⇒ 3 s warten (ein Autoradio meldet sich erst nach dem AOA-Wechsel als
 * Zubehör), dann `USB_BEI_SPERRE` – GEFAHR, bei verbundenem vertrautem AOA-Zubehör nur HINWEIS (W-01: die Kennung
 * ist host-gesendet und spoofbar, die Allowlist nimmt also nur die Meldestufe zurück, nicht die Reaktion). Die
 * Reaktionstabelle startet mit `forensik_schutz` neu (`NEUSTART_BFU`). Angesteckte Geräte werden nur bei
 * **entsperrtem** Gerät gemerkt; ein PC taucht nie in der Liste auf und ist damit nie vertraut.
 */
object UsbForensik {
    const val WARTEN_MS: Long = 3_000L
    const val ENTPRELLUNG_MS: Long = 30_000L
    private val A = Automat.USB_FORENSIK

    fun auf(e: Eingang, l: Automatiklage, s: Forensikstand): Pair<Forensikstand, List<Automatikbefehl>> = when (e) {
        is Eingang.UsbZustand -> zustand(e, l, s)
        Eingang.UsbPruefen -> s to pruefen(l)
        is Eingang.UsbAngesteckt ->
            s to if (l.gesperrt == false) listOf(Automatikbefehl.Merken(A, e.zubehoer)) else emptyList()
        else -> s to emptyList()
    }

    private fun zustand(
        e: Eingang.UsbZustand,
        l: Automatiklage,
        s: Forensikstand,
    ): Pair<Forensikstand, List<Automatikbefehl>> {
        val vorher = s.daten
        val neu = s.copy(daten = e.daten)
        val flanke = !e.anfang && vorher == false && e.daten
        val entprellt = s.letzterAlarmLaufMs?.let { l.laufMs - it in 0 until ENTPRELLUNG_MS } == true
        return when {
            !flanke || l.gesperrt != true || entprellt -> neu to emptyList()
            e.zubehoerModus -> neu.copy(letzterAlarmLaufMs = l.laufMs) to pruefen(l)
            else -> neu.copy(letzterAlarmLaufMs = l.laufMs) to
                listOf(Automatikbefehl.Warten(A, WARTEN_MS, Eingang.UsbPruefen))
        }
    }

    /**
     * Nach der Wartezeit: immer das Ereignis `USB_BEI_SPERRE` (PA-F1, W-01). Ein vertrautes AOA-Zubehör senkt nur
     * die Meldestufe auf HINWEIS – es hebelt die Reaktion (`NEUSTART_BFU` mit `forensik_schutz`) **nicht** aus:
     * Hersteller und Modell sendet der USB-Host selbst, ein Forensik-Host kann sich als vertrautes Zubehör
     * melden.
     */
    fun pruefen(l: Automatiklage): List<Automatikbefehl> {
        val vertraut = l.vertrautesAoa
        // E-107: nur der Prüfwert des Namens ins Protokoll; der Klartext bleibt in der app-internen Liste.
        val detail = if (vertraut != null) {
            "USB-Datenverbindung bei gesperrtem Gerät, vertrautes Zubehör ‹${pruefwert(vertraut)}› verbunden " +
                "(Kennung vom Host gesendet, nicht beweisend) – Neustart-Schutz bleibt wirksam"
        } else {
            "USB-Datenverbindung bei gesperrtem Gerät (kein vertrautes Zubehör verbunden)"
        }
        val stufe = if (vertraut != null) Meldestufe.HINWEIS else Meldestufe.GEFAHR
        return listOf(Automatikbefehl.Ereignis(A, Ereignisart.USB_BEI_SPERRE, stufe, mapOf(DETAIL to detail)))
    }
}

/**
 * **#30 Inaktivitäts-Neustart** (Warden `InactivityRebootManager`): jedes Entsperren plant den Alarm neu
 * (ELAPSED, jetzt + N min); feuert er und ist das Gerät **gesperrt** und AFU, folgt `NEUSTART_BFU`. Anruf (oder nicht
 * lesbar) bzw. ausgebliebener Neustart ⇒ Folgeversuch in 5 min, höchstens [MAX_VERSUCHE]; danach wieder N min.
 * Nicht gesperrt oder schon BFU ⇒ nur neu planen. Ein Alarm vor dem gespeicherten Termin (ein Entsperren hat ihn
 * verschoben) wirkt nicht.
 */
object Inaktivitaet {
    val ID: KatalogId = KatalogId("inactivity_reboot")
    const val FOLGE_MS: Long = 5 * 60_000L
    const val MAX_VERSUCHE: Int = 3
    private const val MINUTE_MS: Long = 60_000L

    /** Spielraum für einen zu früh gelieferten Alarm (inexakt). */
    private const val SPIELRAUM_MS: Long = 60_000L

    fun fristMs(l: Automatiklage): Long = l.werte.inaktivitaetMinuten * MINUTE_MS

    fun auf(e: Eingang, l: Automatiklage): List<Automatikbefehl> {
        val an = ID in l.soll
        return when (e) {
            Eingang.Entsperrt -> if (an) listOf(planen(l, l.laufMs + fristMs(l))) else absagen(l)
            // Boot/Dienststart: ein gültiger Termin dieses Boots bleibt (ein Prozessneustart setzt die Frist nicht
            // zurück); nach einem Neustart beginnt sie neu.
            Eingang.Boot -> when {
                !an -> absagen(l)
                gueltig(l.termine[Alarmart.INAKTIVITAET], l) -> emptyList()
                else -> listOf(planen(l, l.laufMs + fristMs(l)))
            }
            is Eingang.Alarm -> if (e.art != Alarmart.INAKTIVITAET) emptyList() else if (an) alarm(l) else absagen(l)
            is Eingang.NeustartAusgeblieben ->
                if (e.art == Alarmart.INAKTIVITAET && an) folgeversuch(l, e.grund) else emptyList()
            else -> emptyList()
        }
    }

    /** Termin aus diesem Boot und noch nicht fällig. */
    fun gueltig(t: Termin?, l: Automatiklage): Boolean = t != null && t.boot == l.boot && t.zeitpunktMs > l.laufMs

    private fun alarm(l: Automatiklage): List<Automatikbefehl> {
        val t = l.termine[Alarmart.INAKTIVITAET]
        val frueh = t != null && t.boot == l.boot && l.laufMs + SPIELRAUM_MS < t.zeitpunktMs
        return when {
            frueh -> emptyList()
            l.gesperrt != true || !l.afu -> listOf(planen(l, l.laufMs + fristMs(l)))
            l.anruf != false -> folgeversuch(l, "Anruf läuft oder nicht lesbar")
            else -> listOf(
                // Erst neu planen (scheitert der Neustart, ersetzt der Folgeversuch diesen Termin).
                planen(l, l.laufMs + fristMs(l)),
                Automatikbefehl.Neustart(
                    Automat.INAKTIVITAET,
                    "Inaktivität: ${l.werte.inaktivitaetMinuten} min ohne Entsperren",
                    Alarmart.INAKTIVITAET,
                ),
            )
        }
    }

    private fun folgeversuch(l: Automatiklage, grund: String): List<Automatikbefehl> {
        val versuche = (l.termine[Alarmart.INAKTIVITAET]?.versuche ?: 0) + 1
        return if (versuche <= MAX_VERSUCHE) {
            listOf(
                planen(l, l.laufMs + FOLGE_MS, versuche),
                Automatikbefehl.Zeile(
                    Automat.INAKTIVITAET,
                    "Inaktivitäts-Neustart übersprungen: $grund – Folgeversuch in 5 min ($versuche/$MAX_VERSUCHE)",
                ),
            )
        } else {
            listOf(
                planen(l, l.laufMs + fristMs(l)),
                Automatikbefehl.Zeile(
                    Automat.INAKTIVITAET,
                    "Inaktivitäts-Neustart nach $MAX_VERSUCHE Folgeversuchen ausgesetzt: $grund",
                ),
            )
        }
    }

    private fun planen(l: Automatiklage, zeitpunkt: Long, versuche: Int = 0) =
        Automatikbefehl.Planen(Automat.INAKTIVITAET, Termin(Alarmart.INAKTIVITAET, zeitpunkt, l.boot, versuche))

    private fun absagen(l: Automatiklage): List<Automatikbefehl> =
        if (Alarmart.INAKTIVITAET in l.termine) {
            listOf(Automatikbefehl.Absagen(Automat.INAKTIVITAET, Alarmart.INAKTIVITAET))
        } else {
            emptyList()
        }
}

/**
 * **#31 Täglicher Neustart** (Experte `daily_reboot`, E-19; Warden O-03, `TaeglicherNeustartRegel`): RTC-Alarm zur
 * eingestellten Uhrzeit. Feuert er und ist das Gerät gesperrt, AFU und ohne Anruf, wird zuerst der nächste Tag geplant,
 * dann `NEUSTART_BFU`. **E-79:** steht etwas entgegen (nicht gesperrt, Anruf, BFU) – oder blieb der Neustart aus –,
 * wird der Termin wie in Warden um [VERSCHIEBUNG_MS] verschoben, höchstens [MAX_VERSCHIEBUNGEN]-mal; danach Zeile
 * „ausgelassen“ und der nächste Tag.
 */
object TaeglicherNeustart {
    val ID: KatalogId = KatalogId("daily_reboot")
    const val VERSCHIEBUNG_MS: Long = 15 * 60_000L
    const val MAX_VERSCHIEBUNGEN: Int = 8

    fun auf(e: Eingang, l: Automatiklage): List<Automatikbefehl> {
        val an = ID in l.soll
        val naechster = l.naechsterTaeglich
        return when {
            e is Eingang.Alarm && e.art == Alarmart.TAEGLICHER_NEUSTART -> if (an) alarm(l) else absagen(l)
            e is Eingang.NeustartAusgeblieben && e.art == Alarmart.TAEGLICHER_NEUSTART ->
                if (an) verschieben(l, e.grund) else emptyList()
            e == Eingang.Boot || e == Eingang.Zeitwechsel ->
                // N11: der Verschiebungs-Zähler überdauert Boot/Zeitwechsel (ein dazwischenliegender Boot
                // umgeht sonst die 8er-Obergrenze); der Termin ist persistiert ([Terminablage]).
                if (an && naechster != null) {
                    listOf(planen(l, naechster, l.termine[Alarmart.TAEGLICHER_NEUSTART]?.versuche ?: 0))
                } else if (an) {
                    emptyList()
                } else {
                    absagen(l)
                }
            else -> emptyList()
        }
    }

    private fun alarm(l: Automatiklage): List<Automatikbefehl> {
        val grund = when {
            l.gesperrt != true -> "Gerät nicht gesperrt"
            !l.afu -> "bereits im BFU-Zustand"
            l.anruf != false -> "Anruf läuft oder nicht lesbar"
            else -> null
        }
        if (grund != null) return verschieben(l, grund)
        val naechster = l.naechsterTaeglich?.let { listOf(planen(l, it)) }.orEmpty()
        val uhrzeit = uhrzeit(l.werte.neustartMinute)
        // Erst der nächste Tag; bleibt der Neustart aus, verschiebt NeustartAusgeblieben diesen Termin (E-79).
        return naechster + Automatikbefehl.Neustart(
            Automat.TAEGLICHER_NEUSTART,
            "Täglicher Neustart ($uhrzeit)",
            folge = Alarmart.TAEGLICHER_NEUSTART,
        )
    }

    /** E-79: 15 min später erneut, höchstens 8-mal je Termin; danach nächster Tag. */
    private fun verschieben(l: Automatiklage, grund: String): List<Automatikbefehl> {
        val bisher = l.termine[Alarmart.TAEGLICHER_NEUSTART]?.versuche ?: 0
        val uhrzeit = uhrzeit(l.werte.neustartMinute)
        return if (bisher < MAX_VERSCHIEBUNGEN) {
            val n = bisher + 1
            listOf(
                planen(l, l.wandMs + VERSCHIEBUNG_MS, n),
                Automatikbefehl.Zeile(
                    Automat.TAEGLICHER_NEUSTART,
                    "Täglicher Neustart verschoben: $grund – neuer Versuch in 15 min ($n/$MAX_VERSCHIEBUNGEN)",
                ),
            )
        } else {
            val text = "Täglicher Neustart ausgelassen: $grund (nach $MAX_VERSCHIEBUNGEN Verschiebungen) – " +
                "nächster Termin morgen $uhrzeit"
            l.naechsterTaeglich?.let { listOf(planen(l, it)) }.orEmpty() +
                Automatikbefehl.Zeile(Automat.TAEGLICHER_NEUSTART, text)
        }
    }

    private fun planen(l: Automatiklage, wandMs: Long, versuche: Int = 0) = Automatikbefehl.Planen(
        Automat.TAEGLICHER_NEUSTART,
        Termin(Alarmart.TAEGLICHER_NEUSTART, wandMs, l.boot, versuche),
    )

    private fun absagen(l: Automatiklage): List<Automatikbefehl> = if (Alarmart.TAEGLICHER_NEUSTART in l.termine) {
        listOf(Automatikbefehl.Absagen(Automat.TAEGLICHER_NEUSTART, Alarmart.TAEGLICHER_NEUSTART))
    } else {
        emptyList()
    }

    /** „HH:MM“ einer Minute des Tages. */
    fun uhrzeit(minute: Int): String = "%02d:%02d".format(minute / STUNDE, minute % STUNDE)

    private const val STUNDE = 60
}

/**
 * **#50 Termin-Selbstheilung** (Warden `AlarmSelfHealJob`, `FLAG_NO_CREATE`-Prinzip): Für jeden **aktiven** Alarm,
 * dessen `PendingIntent` fehlt ([geplant] enthält ihn nicht – nach `force-stop`, Neustart, App-Update), wird neu
 * geplant – **nie verschoben**: ein gespeicherter, noch gültiger Termin bleibt sein Zeitpunkt. Ein `PendingIntent`
 * bleibt nach dem Feuern bestehen; ist sein Termin seit mehr als [UEBERFAELLIG_MS] vorbei (der Alarm wurde nicht
 * verarbeitet), gilt er ebenfalls als fehlend. Ein inaktiver, aber geplanter Alarm wird abgesagt. Seit M5 Dl. 3
 * auch `FUNK_AUS` (aktiv mit Funk-Auto-Aus) und `SIM_FRIST` (aktiv mit offener Frist dieses Boots), seit M5 Dl. 4
 * `OFFLINE_PRUEFUNG` (E-85: aktiv, solange offline mit offener Schwelle).
 */
object Terminheilung {
    const val UEBERFAELLIG_MS: Long = 60 * 60_000L

    fun auf(l: Automatiklage, geplant: Set<Alarmart>): List<Automatikbefehl> = Alarmart.entries.mapNotNull { art ->
        val aktiv = aktiv(art, l)
        val fehlt = art !in geplant || ueberfaellig(art, l)
        when {
            aktiv && fehlt -> zeitpunkt(art, l)?.let { t ->
                Automatikbefehl.Planen(Automat.TERMINE, Termin(art, t, l.boot, l.termine[art]?.versuche ?: 0))
            }
            !aktiv && (art in geplant || art in l.termine) -> Automatikbefehl.Absagen(Automat.TERMINE, art)
            else -> null
        }
    }

    /** Termin seit mehr als [UEBERFAELLIG_MS] fällig (Laufzeit-Termine nur im selben Boot). */
    private fun ueberfaellig(art: Alarmart, l: Automatiklage): Boolean {
        val t = l.termine[art] ?: return false
        val jetzt = if (art.wanduhr) l.wandMs else l.laufMs
        return (art.wanduhr || t.boot == l.boot) && jetzt - t.zeitpunktMs > UEBERFAELLIG_MS
    }

    fun aktiv(art: Alarmart, l: Automatiklage): Boolean = when (art) {
        Alarmart.INAKTIVITAET -> Inaktivitaet.ID in l.soll
        Alarmart.TAEGLICHER_NEUSTART -> TaeglicherNeustart.ID in l.soll
        Alarmart.FUNK_AUS -> FunkAutoAus.aktiv(l)
        // Nur eine offene Frist dieses Boots; ist der Stand unlesbar, bleibt ein geplanter Alarm stehen.
        Alarmart.SIM_FRIST -> l.netz?.simFrist?.let { it.boot == l.boot } ?: (l.netz == null)
        Alarmart.OFFLINE_PRUEFUNG -> l.netz?.let { n -> n.boot == l.boot && Offline.naechstePruefung(l, n) != null }
            ?: (Alarmart.OFFLINE_PRUEFUNG in l.termine)
    }

    private fun zeitpunkt(art: Alarmart, l: Automatiklage): Long? {
        val t = l.termine[art]
        return when (art) {
            Alarmart.INAKTIVITAET ->
                t?.takeIf { it.boot == l.boot && it.zeitpunktMs > l.laufMs }?.zeitpunktMs
                    ?: (l.laufMs + Inaktivitaet.fristMs(l))
            Alarmart.TAEGLICHER_NEUSTART -> t?.takeIf { it.zeitpunktMs > l.wandMs }?.zeitpunktMs ?: l.naechsterTaeglich
            Alarmart.FUNK_AUS ->
                t?.takeIf { it.boot == l.boot && it.zeitpunktMs > l.laufMs }?.zeitpunktMs
                    ?: (l.laufMs + FunkAutoAus.taktMs(l))
            Alarmart.SIM_FRIST -> l.netz?.simFrist?.let { f -> maxOf(f.seitLaufMs + SimNotschalter.FRIST_MS, l.laufMs) }
            Alarmart.OFFLINE_PRUEFUNG -> l.netz?.let { n -> Offline.naechstePruefung(l, n) }
                ?: t?.takeIf { it.boot == l.boot }?.zeitpunktMs
        }
    }
}

/** Alle Automaten zusammen: ein Eingang → Befehle in fester Reihenfolge (rein, deterministisch). */
object Automaten {
    fun auf(e: Eingang, l: Automatiklage, f: Forensikstand): Pair<Forensikstand, List<Automatikbefehl>> {
        val (forensik, usb) = UsbForensik.auf(e, l, f)
        // M5-D3-Befund 2: die Diebstahl-Sperre prüft den Netzweg mit dem **neuen** Netzstand dieses Eingangs (sonst
        // galt beim ersten Bildschirm-aus nach langer Offline-Zeit noch die alte Offline-Marke).
        val netz = Netzautomaten.auf(e, l)
        val neuerStand = netz.filterIsInstance<Automatikbefehl.Stand>().lastOrNull()?.stand ?: l.netz
        // N18: das Mikrofon direkt nach der Diebstahl-Sperre (eigener Auftrag, gleicher Besitzer), dann die Kamera.
        val befehle = Sperrautomaten.USB.auf(e, l) + Sperrautomaten.DIEBSTAHL.auf(e, l.copy(netz = neuerStand)) +
            Mikrofonsperre.auf(e, l) + Kamerasperre.auf(e, l) + usb + Inaktivitaet.auf(e, l) +
            TaeglicherNeustart.auf(e, l) + netz
        return forensik to befehle
    }
}
