package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.ports.Paketgeraet

/**
 * **Apps am Gerät** (Port `Paketgeraet`, M4 Dl. 3): Pausieren (`setPackagesSuspended`), gefährliche Rechte
 * entziehen bzw. zurückgeben (`setPermissionGrantState` **DENIED/DEFAULT, nie GRANTED**), Mobilfunkdaten sperren
 * (`setMeteredDataDisabledPackages`) und Browser härten (`setApplicationRestrictions`, Pro-App-Menü). Aufgerufen
 * nur vom Änderungspfad (`kern/aenderung/Paketpfad`) – Zero-Trust #12, Berechtigungs-Wächter #15, Reaktionen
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

    /** Rücklesen je Recht (`getPermissionGrantState == DENIED`) für den App-Abgleich; `null` = nicht lesbar. */
    override fun rechtVerweigert(paket: String, recht: String): Boolean? =
        runCatching { z.rechtVerweigert(paket, recht) }.getOrNull()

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
        val angenommen = ziel.filterTo(sortedSetOf()) { r ->
            runCatching { z.rechtSetzen(paket, r, verweigern = entziehen) }.getOrDefault(false)
        }
        check(ziel.isEmpty() || angenommen.isNotEmpty()) {
            "Android lehnt jede Rechte-Änderung für $paket ab"
        }
        // C-07: „angenommen“ ist kein Beweis – je Recht zurücklesen. Ein Recht, das Android annahm, aber nicht
        // (mehr) im Zielzustand steht, macht den Schritt zum Fehler (nie „GESETZT“ ohne Beleg); was Android
        // ausdrücklich ablehnte, bleibt wie bisher ein tolerierter Teilerfolg.
        val unbestaetigt = angenommen.filterNot { r ->
            runCatching { z.rechtVerweigert(paket, r) }.getOrNull() == entziehen
        }
        check(unbestaetigt.isEmpty()) {
            "Rücklesen widerspricht dem Setzen für $paket: ${unbestaetigt.size} Recht(e) nicht " +
                if (entziehen) "verweigert" else "zurückgegeben"
        }
        angenommen
    }

    /** Mobilfunkdaten-Sperrliste; `null` = nicht lesbar (nie „leer“). */
    override fun mobildatenListe(): Set<String>? = runCatching { z.mobildatenListe().toSortedSet() }.getOrNull()

    /** Ganze Liste schreiben (Vereinigung/Differenz bildet `Paketpfad`); Ergebnis: von Android abgelehnte Pakete. */
    override fun mobildatenSchreiben(pakete: Set<String>): Result<Set<String>> = runCatching {
        pruefen()
        z.mobildatenListeSetzen(pakete.sorted()).toSortedSet()
    }

    /** App-Restriktionen als Werte; `null` = nicht lesbar. */
    override fun browserRestriktionen(paket: String): Map<String, Any>? =
        runCatching { z.appRestriktionen(paket) }.getOrNull()

    /** Ganzes Bündel schreiben; nicht übersetzbare Werte (z. B. [Fremdwert]) ⇒ Fehler **vor** dem Setzen. */
    override fun browserSchreiben(paket: String, werte: Map<String, Any>): Result<Unit> = runCatching {
        pruefen()
        Browserbuendel.pruefen(werte)
        z.appRestriktionenSetzen(paket, werte)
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
