package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ports.Appstand

/**
 * **Vertrauen und Freigabe gelten für ein Zertifikat, nicht für einen Namen** (W-10; rein; ebenso die vom Nutzer
 * zurückgegebenen Rechte): „vertraut“ und „freigegeben“ standen nur nach Paketname in [Appstand]. Wird eine
 * vertraute App deinstalliert und ein anderes Paket mit demselben Namen installiert, ließen App-Prüfung, Zero-Trust
 * und Berechtigungs-Wächter es in Ruhe. Deshalb
 *
 * * [pflegen]: Eintrag **bei Deinstallation löschen** (Paket nicht mehr in der App-Liste) und den
 *   **Signaturdigest nachtragen** (Altbestand und neue Einträge; Vertrauen und Freigabe entstehen im Änderungspfad
 *   ohne Zugriff auf Signaturen, der Wächter-Lauf trägt sie beim nächsten Lauf nach), ebenso verfallen die
 *   Merker (`Appstand.offen`) einer deinstallierten App;
 * * **Ausnahme Mobilfunkdaten** (B-1, Emulatortest Runde 2): `Appstand.mobildatenGesperrt` bleibt bei Deinstallation
 *   **stehen**. Android behält den Paketnamen in `getMeteredDataDisabledPackages`, wendet die Sperre aber nur auf die
 *   alte UID an – nahm Vigil die App aus dem Soll, war sie nach einer Neuinstallation still entsperrt, während die
 *   Liste die Sperre weiter behauptete. Das Soll stehen zu lassen ist verschärfend (fail-closed, keine PIN nötig);
 *   nach der Neuinstallation schreibt der Paketpfad die Liste neu (`Auftrag.Mobildaten.erneuern`), damit die neue
 *   UID erfasst wird. Aufheben bleibt die Lockerung mit PIN im Pro-App-Menü;
 * * [gebunden]: wirksam sind Vertrauen und Freigabe nur, wo der gespeicherte Digest zum aktuellen passt. Ein
 *   bekannter, aber abweichender oder nicht lesbarer Digest ⇒ nicht vertraut (verschärfend).
 *
 * Eine leere App-Liste ändert nichts (unlesbar ist nicht „alles deinstalliert“).
 */
object Appbindung {
    fun pflegen(stand: Appstand, apps: List<App>): Appstand {
        if (apps.isEmpty()) return stand
        val je = apps.associateBy { it.paket }
        val installiert = je.keys
        val vertraut = stand.vertraut.filterTo(sortedSetOf()) { it in installiert }
        val freigegeben = stand.freigegeben.filterTo(sortedSetOf()) { it in installiert }
        val zurueckgegeben = stand.zurueckgegeben.filterKeys { it in installiert }
        val gebunden = vertraut + freigegeben + zurueckgegeben.keys
        val signaturen = stand.signaturen.filterKeys { it in gebunden }.toMutableMap()
        gebunden.forEach { p ->
            if (p !in signaturen) je[p]?.signatur?.let { signaturen[p] = it }
        }
        return stand.copy(
            freigegeben = freigegeben,
            vertraut = vertraut,
            pausiert = stand.pausiert.filterTo(sortedSetOf()) { it in installiert },
            entzogen = stand.entzogen.filterKeys { it in installiert },
            zurueckgegeben = zurueckgegeben,
            // B-1: die Mobilfunkdaten-Sperre bleibt (gilt nach Neuinstallation wieder); die Browser-Härtung
            // verlässt mit der App das Soll (wie die Pausierung).
            mobildatenGesperrt = stand.mobildatenGesperrt,
            browserGehaertet = stand.browserGehaertet.filterTo(sortedSetOf()) { it in installiert },
            // Paket 2: Merker einer deinstallierten App (oder unlesbare Schlüssel) verfallen mit ihr.
            offen = stand.offen.filterTo(sortedSetOf()) { Appmerker.lesen(it)?.paket in installiert },
            signaturen = signaturen.toSortedMap(),
        )
    }

    /**
     * BF-07: eine **deinstallierte** App (Daten entfernt) sofort vergessen – Freigabe, Vertrauen, Pausierung,
     * entzogene Rechte, Browser-Härtung, Merker und Signaturdigest –, ohne auf die nächste Paketliste zu warten. Eine
     * Neuinstallation beginnt so ohne Altlast (kein stilles Wiederentziehen eines Rechts). Die
     * **Mobilfunkdaten-Sperre bleibt** (B-1, siehe Klassen-KDoc): sie ist verschärfend und Android hält den Namen
     * ohnehin in seiner Liste – Vigil setzt sie nach der Neuinstallation für die neue UID nach.
     */
    fun vergessen(stand: Appstand, paket: String): Appstand = stand.copy(
        freigegeben = stand.freigegeben - paket,
        vertraut = stand.vertraut - paket,
        pausiert = stand.pausiert - paket,
        entzogen = stand.entzogen - paket,
        zurueckgegeben = stand.zurueckgegeben - paket,
        browserGehaertet = stand.browserGehaertet - paket,
        offen = stand.offen.filterTo(sortedSetOf()) { Appmerker.lesen(it)?.paket != paket },
        signaturen = (stand.signaturen - paket).toSortedMap(),
    )

    /**
     * Der wirksame Stand: Vertrauen, Freigabe und zurückgegebene Rechte nur bei passendem Digest (kein Eintrag ⇒
     * Altbestand, gilt). Ein fremdes Paket mit demselben Namen bekommt so keine Ausnahme vom Wächter #15.
     */
    fun gebunden(stand: Appstand, apps: List<App>): Appstand {
        val je = apps.associateBy { it.paket }

        // Kein gespeicherter Digest (Altbestand) oder App nicht in der Liste ⇒ gilt; sonst muss er passen.
        fun passt(paket: String): Boolean {
            val gespeichert = stand.signaturen[paket]
            return gespeichert == null || je[paket]?.let { it.signatur == gespeichert } ?: true
        }
        return stand.copy(
            vertraut = stand.vertraut.filterTo(sortedSetOf(), ::passt),
            freigegeben = stand.freigegeben.filterTo(sortedSetOf(), ::passt),
            zurueckgegeben = stand.zurueckgegeben.filterKeys(::passt),
        )
    }
}
