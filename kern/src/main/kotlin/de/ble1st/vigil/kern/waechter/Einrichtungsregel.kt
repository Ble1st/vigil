package de.ble1st.vigil.kern.waechter

/**
 * Lage der Geräteverwaltung (M7-Gesamttest Befund 1): Vigil arbeitet erst, wenn es **Device Owner** ist **und** sein
 * Admin-Empfänger aktiv ist (`isDeviceOwnerApp` + `isAdminActive`).
 */
data class Verwaltung(val deviceOwner: Boolean, val adminAktiv: Boolean) {
    val bereit: Boolean get() = deviceOwner && adminAktiv
}

/** Stand des Betriebsstarts eines Prozesses. */
enum class Einrichtungsstand(val text: String) {
    /** Noch nicht Device Owner bzw. Admin nicht aktiv: Betriebsstart wartet, kein Ausfall. */
    EINRICHTUNG("Einrichtung läuft"),

    /** Ein Schritt warf, während Vigil (noch) nicht Device Owner war – Wiederholung beim nächsten Signal. */
    WARTET("wartet auf Geräteverwaltung"),

    /** Betriebsstart vollständig gelaufen (Schritte erfolgreich oder echter Ausfall). */
    BEREIT("bereit"),
}

/** Ergebnis eines Schritts im Betriebsstart. */
sealed interface Schrittfolge {
    data object Erfolg : Schrittfolge

    /** Ohne Geräteverwaltung gescheitert: nicht als Ausfall zählen, später wiederholen. */
    data class Wartet(val grund: String) : Schrittfolge

    /** Mit Geräteverwaltung gescheitert: echter Fehler, bleibt ein Ausfall. */
    data class Ausfall(val grund: String) : Schrittfolge
}

/**
 * **Regel des Erststarts nach `dpm set-device-owner`** (M7-Gesamttest Befund 1, rein): `dpm set-device-owner`
 * aktiviert zuerst den Admin (Broadcast `DEVICE_ADMIN_ENABLED` startet den Prozess) und setzt erst danach den Device
 * Owner – der erste Start sieht also oft „Admin aktiv, aber noch nicht Device Owner“, jede DPM-Abfrage wirft
 * `SecurityException`. Ein Schritt, der wirft, **wartet** deshalb, solange Vigil nicht verwaltet ist (oder die Lage
 * nicht lesbar ist); ist Vigil Device Owner mit aktivem Admin und der Schritt wirft trotzdem, ist es ein **Ausfall**.
 */
object Einrichtungsregel {
    fun bewerten(fehler: Throwable?, verwaltung: Verwaltung?): Schrittfolge {
        if (fehler == null) return Schrittfolge.Erfolg
        val grund = fehler.message?.let { "${fehler.javaClass.simpleName}: $it" } ?: fehler.javaClass.simpleName
        return if (verwaltung?.bereit == true) Schrittfolge.Ausfall(grund) else Schrittfolge.Wartet(grund)
    }
}
