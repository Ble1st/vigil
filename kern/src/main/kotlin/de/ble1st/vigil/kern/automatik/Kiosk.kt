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

    /** Freigabeliste leeren – beendet zugleich jeden noch gesperrten Task (Warden `releaseDevicePolicies`). */
    fun freigeben(): Result<Unit>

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

    /** Laufzeitwirkung beim Einschalten bzw. Fortsetzen (Pfad: Besitzliste vor der Wirkung, Soll unverändert). */
    fun restriktionenSetzen(): Auftrag.Laufzeit =
        Auftrag.Laufzeit(Besitzer.KIOSK, RESTRIKTIONEN.mapTo(sortedSetOf()) { it.wert }, an = true)

    /** Beim Beenden: genau die eigene Besitzliste zurück (PK-3, Warden `SentinelRestrictionPlan`). */
    fun restriktionenZurueck(eigene: Set<String>): Auftrag.Laufzeit =
        Auftrag.Laufzeit(Besitzer.KIOSK, eigene, an = false)

    /** Was nach `onLockTaskModeExiting` geschieht. */
    enum class Austritt {
        /** Kiosk laut Zustand aktiv, nicht über den Pfad beendet ⇒ sofort wieder anheften + WARNUNG. */
        WIEDER_ANHEFTEN,

        /** Kiosk aus oder eben mit Nachweis beendet. */
        NICHTS,

        /** Zustand nicht lesbar ⇒ nicht anheften (sonst Aussperrgefahr), Ausfall melden. */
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

    /** Ergebnis einer Zählung: neue Marken und ob die Schwelle erreicht ist. */
    data class Zaehlung(val marken: List<Long>, val ausgeloest: Boolean)

    fun zaehlen(stand: Kioskstand, boot: Long, laufMs: Long): Zaehlung {
        val alt = if (stand.wachhundBoot == boot) stand.wachhundLaufMs else emptyList()
        val neu = alt.filter { laufMs - it in 0 until FENSTER_MS } + laufMs
        return if (neu.size >= SCHWELLE) Zaehlung(emptyList(), true) else Zaehlung(neu, false)
    }
}
