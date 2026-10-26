package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.KioskStrenge

/** Wer den Kiosk eingeschaltet hat (Protokoll, Seite Kiosk). Gespeichert wird der Name – nie umbenennen. */
enum class Kioskanlass(val titel: String) {
    NUTZER("Nutzer"),
    KACHEL("Kachel"),
    REAKTION("Reaktion"),
}

/**
 * Der gespeicherte Kiosk-Zustand (`:daten`, `zustand/kiosk.json`; Inventur #46–#48).
 *
 * @property aktiv der Kiosk ist eingeschaltet – **zuerst** gespeichert, bevor das Gerät angefasst wird (Warden
 *   `prepareEngage`): stirbt der Prozess mittendrin, setzt der Boot-Abgleich bzw. der Dienststart ihn fort, statt
 *   einen halb eingerichteten Startbildschirm ohne Zustand zu hinterlassen.
 * @property strenge Strenge des laufenden Kiosks.
 * @property vorgabe Strenge für die Kiosk-Kachel und die Seite Kiosk (Einstellung, Standard [KioskStrenge.STANDARD]).
 * @property notrufSdk Android-Hauptversion (`Build.VERSION.RELEASE`), unter der der Nutzer „Notruf im Kiosk geprüft“
 *   bestätigt hat (L2C, Warden
 *   `NotrufBestaetigung`: gilt nur für dieselbe Hauptversion); `null` = nie bestätigt.
 * @property wachhundBoot / [wachhundLaufMs] #47: Prozessstarts (Prozessanker gebunden) im laufenden Boot.
 * @property wachhundAusloesungen K-06: wie oft der Wachhund im Boot [wachhundBoot] schon ausgelöst hat – ab
 *   [Wachhund.ESKALATION] gilt das als Absturzschleife und der Kiosk wird gelöst.
 */
data class Kioskstand(
    val aktiv: Boolean = false,
    val strenge: KioskStrenge = KioskStrenge.STANDARD,
    val anlass: Kioskanlass? = null,
    val seitWandMs: Long? = null,
    val boot: Long? = null,
    val vorgabe: KioskStrenge = KioskStrenge.STANDARD,
    val notrufSdk: Int? = null,
    val notrufWandMs: Long? = null,
    val wachhundBoot: Long? = null,
    val wachhundLaufMs: List<Long> = emptyList(),
    val wachhundAusloesungen: Int = 0,
) {
    /** L2C: die Notruf-Bestätigung gilt nur unter derselben Android-Version (Warden `NotrufBestaetigung.gilt`). */
    fun notrufBestaetigt(sdk: Int): Boolean = notrufSdk != null && notrufSdk == sdk && (notrufWandMs ?: 0L) > 0L
}

/** Port: der Kiosk-Zustand (`:daten/KioskSpeicher`). Fehlende Datei ⇒ [Kioskstand] (aus); unlesbar ⇒ Fehler. */
interface Kioskablage {
    fun lesen(): Result<Kioskstand>

    fun schreiben(stand: Kioskstand): Result<Unit>
}

/** Was [Kioskgeraet.lage] zurückliest (Debug, Seite Kiosk, Tests). `null` je Feld = nicht lesbar. */
data class Kiosklage(val erlaubt: Boolean?, val merkmale: Int?, val startbildschirm: Boolean?)

/**
 * Port: Lock Task und Startbildschirm-Alias (`:geraet/LockTask`, einzige Stelle für `setLockTaskPackages` und
 * `setLockTaskFeatures`). `startLockTask`/`stopLockTask` sind Activity-Methoden und stehen nur in `KioskActivity`.
 * Aufgerufen nur vom Änderungspfad (`kern/aenderung/Kioskpfad`); wirft nicht.
 */
interface Kioskgeraet {
    fun deviceOwner(): Boolean

    /** Freigabeliste = nur Vigil, Lock-Task-Merkmale der [strenge]; danach rückgelesen (sonst Fehler). */
    fun vorbereiten(strenge: KioskStrenge): Result<Unit>

    /**
     * Freigabeliste leeren – beendet zugleich jeden noch gesperrten Task (Warden `releaseDevicePolicies`). **T-B1:**
     * bei gesperrtem Kiosk nur der Notausgang nach einem gescheiterten [sperreLoesen] (Android räumt die Aufgaben dann
     * selbst ab und startet den Startbildschirm, noch ehe es den Lock Task aufhebt – siehe [Sperrende]).
     */
    fun freigeben(): Result<Unit>

    /**
     * **T-B1 (1.1.7):** den Lock Task über die Kiosk-Fläche lösen (`stopLockTask` in der `KioskActivity`, die vorn
     * bleibt) und begrenzt warten, bis Android „frei“ meldet ([Sperrende]); schon frei ⇒ sofort Erfolg. Fehler = nicht
     * gelöst (keine Fläche, Zeitgrenze, unlesbar). Blockiert höchstens ≈ 3 s – nur auf dem Strang.
     */
    fun sperreLoesen(): Result<Unit>

    /**
     * **T-B1:** nach [freigeben] ohne gelöste Sperre begrenzt warten, bis Android dauerhaft „frei“ meldet
     * ([Sperrende.STABIL_NACH_FREIGABE]); Fehler = noch gesperrt (etwa die Android-Meldung „App nicht verfügbar“ als
     * Ersatz-Startbildschirm) oder unlesbar. Nur auf dem Strang.
     */
    fun sperreFrei(): Result<Unit>

    /** Startbildschirm-Alias ein (Alias aktivieren + bevorzugte Activity) bzw. aus (Vorgabe löschen + deaktivieren). */
    fun startbildschirm(an: Boolean): Result<Unit>

    fun lage(): Kiosklage
}

/**
 * **Vigil-Kiosk** (Inventur #46–#48, Warden `SentinelManager`, `SentinelRestrictionPlan`, `SentinelKiosk`) – die
 * reinen Regeln; ausgeführt vom Änderungspfad (`kern/aenderung/Kioskpfad`), die Activity in `:app`.
 *
 * Zustände: **aus** → (Auftrag `Kiosk(ein)`, Prüfstelle L2) → **aktiv**(Strenge, Anlass) → (Auftrag `Kiosk(aus)` nur
 * mit frischem Nachweis PIN/Code) → **aus**. Ein Austritt aus dem Lock Task ohne diesen Auftrag
 * (`onLockTaskModeExiting`
 * bei aktivem Kiosk) heftet sofort wieder an ([nachAustritt]); nach einem Neustart setzt der Boot-Abgleich fort, sofern
 * die Prüfstelle (Kiosk-Boot) einen prüfbaren Ausstieg sieht, sonst löst er den Kiosk (Warden Boot-Notausstieg E-06).
 */
object Kiosk {
    /**
     * Restriktionen des Kiosks (Warden `SentinelManager.KIOSK_RESTRICTIONS`, Muster TestDPC): abgesicherter Modus und
     * Zurücksetzen über die Einstellungen umgingen ihn. Beide sind Katalog-IDs – gesetzt nur, was weder im Soll steht
     * noch schon gilt (Besitzliste [Besitzer.KIOSK]), zurückgenommen nur das Eigene. Der Soll ändert sich nie.
     */
    val RESTRIKTIONEN: Set<KatalogId> = sortedSetOf(KatalogId("factory_reset"), KatalogId("safe_boot"))

    /**
     * K-04: zusätzliche Restriktionen nur in der Strenge STRENG – jede rücklesbar (Nutzerrestriktion, der
     * Laufzeitpfad liest nach dem Setzen zurück), nur über die Besitzliste [Besitzer.KIOSK] zurückbaubar, ohne
     * Katalog-Eintrag nur als Laufzeitwirkung (der Soll ändert sich nie): `add_user` (Katalog-ID, zusammengesetzt:
     * auch Profiltypen), `no_user_switch` (Nutzerwechsel am Sperrbildschirm wäre ein Fluchtweg, der Lock Task gilt
     * je Nutzer) und `no_system_error_dialogs` (Absturz-/ANR-Dialoge fremder Apps legen sich sonst über den Kiosk).
     *
     * **Bewusst nicht** (K-04 geprüft): `no_create_windows` – es sperrt auch Toasts/Systemfenster, und der Kiosk meldet
     * einen gescheiterten Notruf-Start ausdrücklich per Toast (`kiosk_notruf_sperrbildschirm`); ohne Gerätetest nicht
     * zu verantworten. `debugging` (Trio, Aussperrgefahr), `install_apps`/`unknown_sources` (L7), `usb_file_transfer`
     * (Alltag) bleiben Sache des Nutzer-Soll.
     */
    val ZUSATZ_STRENG: Set<String> = sortedSetOf("add_user", "no_user_switch", "no_system_error_dialogs")

    /** Alle Ziele der Laufzeitwirkung je [strenge]: [RESTRIKTIONEN] immer, [ZUSATZ_STRENG] nur bei STRENG. */
    fun ziele(strenge: KioskStrenge): Set<String> {
        val basis = RESTRIKTIONEN.mapTo(sortedSetOf()) { it.wert }
        return if (strenge == KioskStrenge.STRENG) basis + ZUSATZ_STRENG else basis
    }

    /** Laufzeitwirkung beim Einschalten bzw. Fortsetzen (Pfad: Besitzliste vor der Wirkung, Soll unverändert). */
    fun restriktionenSetzen(strenge: KioskStrenge): Auftrag.Laufzeit =
        Auftrag.Laufzeit(Besitzer.KIOSK, ziele(strenge), an = true)

    /** Beim Beenden: genau die eigene Besitzliste zurück (PK-3, Warden `SentinelRestrictionPlan`). */
    fun restriktionenZurueck(eigene: Set<String>): Auftrag.Laufzeit =
        Auftrag.Laufzeit(Besitzer.KIOSK, eigene, an = false)

    /** Was nach `onLockTaskModeExiting` geschieht. */
    enum class Austritt {
        /** Kiosk laut Zustand aktiv, nicht über den Pfad beendet ⇒ sofort wieder anheften + WARNUNG. */
        WIEDER_ANHEFTEN,

        /** Kiosk aus oder eben mit Nachweis beendet. */
        NICHTS,

        /**
         * Zustand nicht lesbar (K-02): **nicht** als „aus“ werten – fail-closed wieder zeigen (die Activity heftet
         * nur an, wenn Android Vigil das Anheften erlaubt, die Freigabeliste also noch steht), Ausfall melden.
         */
        UNLESBAR,
    }

    /** [beendet] = der Pfad hat den Kiosk in diesem Prozess eben mit Nachweis beendet (vor dem Zustand gesetzt). */
    fun nachAustritt(stand: Result<Kioskstand>, beendet: Boolean): Austritt = when {
        beendet -> Austritt.NICHTS
        stand.isFailure -> Austritt.UNLESBAR
        stand.getOrThrow().aktiv -> Austritt.WIEDER_ANHEFTEN
        else -> Austritt.NICHTS
    }
}

/**
 * **#47 Wachhund** (Warden `SentinelManager.recordServiceDeath`, 3 Tode in 60 s): Jede Bindung des Prozessankers
 * (= jeder Prozessstart unter Device Owner) wird mit `elapsedRealtime` gezählt; [SCHWELLE] Starts binnen [FENSTER_MS]
 * im selben Boot lösen aus. **Nur bei aktivem Kiosk** ist das eine Ausfall-Meldung (WARNUNG über die
 * Wächter-Gesundheit) und der Kiosk wird repariert (Freigabe, Merkmale, Restriktionen) – keine neue Ereignisart; ohne
 * Kiosk nur eine Zustandszeile. Nach dem Auslösen beginnt die Zählung neu (Warden `resetDeathTracking`).
 */
object Wachhund {
    const val SCHWELLE: Int = 3
    const val FENSTER_MS: Long = 60_000L

    /** K-06: so viele Auslösungen im selben Boot gelten als Absturzschleife (Kiosk lösen statt nur reparieren). */
    const val ESKALATION: Int = 2

    /** Ergebnis einer Zählung: neue Marken und ob die Schwelle erreicht ist. */
    data class Zaehlung(val marken: List<Long>, val ausgeloest: Boolean)

    /**
     * K-06: [Zaehlung] samt Zahl der Auslösungen im Boot ([ausloesungen]) und [eskaliert] – die Schleife hat die
     * Schwelle in diesem Boot [ESKALATION]-mal erreicht: ein Reparieren (`fortsetzen`) verstärkt sie nur.
     */
    data class Auswertung(
        val marken: List<Long>,
        val ausgeloest: Boolean,
        val ausloesungen: Int,
        val eskaliert: Boolean,
    )

    fun zaehlen(stand: Kioskstand, boot: Long, laufMs: Long): Zaehlung {
        val alt = if (stand.wachhundBoot == boot) stand.wachhundLaufMs else emptyList()
        val neu = alt.filter { laufMs - it in 0 until FENSTER_MS } + laufMs
        return if (neu.size >= SCHWELLE) Zaehlung(emptyList(), true) else Zaehlung(neu, false)
    }

    /** [zaehlen] plus Eskalation; der Zähler gilt nur im selben Boot (ein neuer Boot beginnt bei 0). */
    fun auswerten(stand: Kioskstand, boot: Long, laufMs: Long): Auswertung {
        val z = zaehlen(stand, boot, laufMs)
        val bisher = if (stand.wachhundBoot == boot) stand.wachhundAusloesungen.coerceAtLeast(0) else 0
        // Nur bei aktivem Kiosk zählen: Prozessstarts ohne Kiosk sind keine Kiosk-Absturzschleife.
        val n = if (z.ausgeloest && stand.aktiv) bisher + 1 else bisher
        return Auswertung(z.marken, z.ausgeloest, n, z.ausgeloest && stand.aktiv && n >= ESKALATION)
    }
}
