package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.ports.Paketgeraet

/**
 * **Apps am Gerät** (Port `Paketgeraet`, M4 Dl. 3): Pausieren (`setPackagesSuspended`) und gefährliche Rechte
 * entziehen bzw. zurückgeben (`setPermissionGrantState` **DENIED/DEFAULT, nie GRANTED**). Aufgerufen nur vom
 * Änderungspfad (`kern/aenderung/Paketpfad`) – Zero-Trust #12, Berechtigungs-Wächter #15, Reaktionen
 * `PAKETE_PAUSIEREN`/`RECHTE_ENTZIEHEN`. Die Prüfstelle (L3: kritische und Notfall-Pakete) hat **vorher** erlaubt;
 * Android lehnt zusätzlich eigene Schutzpakete ab (Admin, Launcher, Installer, Standard-Dialer …).
 *
 * Sensorrechte (Kamera, Mikrofon, Standort, Körpersensoren) dürfen nur entzogen werden; ein Erteilen würde ab
 * targetSdk 35 ohnehin mit `SecurityException` scheitern (Plan §4.1) – hier gibt es dafür keinen Weg.
 */
class Pakete(private val z: DpmZugriff) : Paketgeraet {
    /** Ohne Device Owner oder auf dem Hauptfaden: Fehler (nie halb gesetzt). */
    private fun pruefen() {
        check(z.istDeviceOwner()) { "Vigil ist nicht Device Owner" }
        check(!z.hauptfaden()) { "Pakete nie auf dem Hauptfaden (Plan §2.8)" }
    }

    override fun pausieren(pakete: Set<String>, an: Boolean): Result<Set<String>> = runCatching {
        pruefen()
        z.pausieren(pakete.sorted(), an).toSortedSet()
    }

    override fun pausiert(paket: String): Boolean? = runCatching { z.pausiert(paket) }.getOrNull()

    override fun rechte(paket: String, rechte: Set<String>?, entziehen: Boolean): Result<Set<String>> = runCatching {
        pruefen()
        val gefaehrlich = z.gefaehrlicheRechte(paket)
        val ziel = when {
            // E-73: ohne Auswahl alle angeforderten gefährlichen Rechte, die noch nicht verweigert sind – auch nie
            // erteilte (DENIED nagelt fest, die App kann sie später nicht beantragen).
            entziehen -> rechte?.intersect(gefaehrlich.keys) ?: gefaehrlich.keys.filterNot { r ->
                runCatching { z.rechtVerweigert(paket, r) }.getOrDefault(false)
            }
            else -> (rechte ?: gefaehrlich.keys).filter { r ->
                runCatching { z.rechtVerweigert(paket, r) }.getOrDefault(false)
            }
        }
        val umgestellt = ziel.filterTo(sortedSetOf()) { r ->
            runCatching { z.rechtSetzen(paket, r, verweigern = entziehen) }.getOrDefault(false)
        }
        check(ziel.isEmpty() || umgestellt.isNotEmpty()) {
            "Android lehnt jede Rechte-Änderung für $paket ab"
        }
        umgestellt
    }

    companion object {
        /**
         * Sensorrechte (Plan §4.1): nur entziehen, nie erteilen – Konsist prüft, dass `PERMISSION_GRANT_STATE_GRANTED`
         * in `src/main` nur bei der Selbstgewährung von `POST_NOTIFICATIONS` steht.
         */
        val SENSORRECHTE: Set<String> = setOf(
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.BODY_SENSORS",
            "android.permission.BODY_SENSORS_BACKGROUND",
        )
    }
}
