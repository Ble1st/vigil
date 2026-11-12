package de.ble1st.vigil.kern.protokoll

/** Ergebnis der Kettenprüfung (Plan §4.4: „Abbruch“ ≠ „Manipulation“). Positionen sind Dateizeilen ab 1. */
sealed interface Kettenbefund {
    /** Lückenlos, jede Signatur stimmt (wenn geprüft), Kopf passt. */
    data class Intakt(val zeilen: Int) : Kettenbefund

    /**
     * Schreiben wurde unterbrochen (Stromausfall): unvollständige letzte Zeile (Null-Bytes, abgeschnittenes JSON)
     * oder Kopf genau eine gültige Zeile zurück. Warnung, keine Manipulation; der Schreiber zieht den Kopf nach.
     */
    data class Abbruch(val position: Int, val grund: String) : Kettenbefund

    /** Manipulation oder Verlust: geänderte, vertauschte, fehlende oder eingeschobene Zeile, Kopf ohne Zeile. */
    data class Bruch(val position: Int, val grund: String) : Kettenbefund

    /** Der Protokollschlüssel rechnet nicht – die Signaturen sind nicht prüfbar (Ausfall, kein Bruch). */
    data class Unpruefbar(val grund: String) : Kettenbefund
}

/**
 * Kettenprüfung ohne Gerät (Warden `data/AuditChain.kt`, `JsonLinesStore.kt`; Plan §4.4, §5.1 #22): rein über
 * die rohen Dateizeilen, den getrennt gespeicherten [Kettenkopf] und – wenn vorhanden – den Signatur-Schlüssel
 * ([ProtokollSchluessel]). Ohne Schlüssel (Export-Prüfung am Gerät, M6; archivierte Ketten E-38/E-45) prüft
 * sie nur Laufnummern und SHA-256-Verkettung.
 *
 * Regeln:
 * * Nur die **letzte** Zeile darf unlesbar sein (Abbruch); weiter vorn ist eine unlesbare Zeile ein Bruch, denn
 *   der Schreiber schneidet ein unvollständiges Ende vor dem nächsten Anhängen ab ([ProtokollDatei]).
 * * Laufnummern lückenlos aufsteigend, `prev` = SHA-256 der Vorgängerzeile, Signatur über den Rumpf (E-45;
 *   **verify-basiert**, nie byte-verglichen – ECDSA-Signaturen sind nicht deterministisch). Eine Zeile mit
 *   einem alten HMAC statt einer Signatur (vor E-45) ist mit dem Signaturschlüssel nicht prüfbar, kein Bruch –
 *   außer sie steht in einer Kette mit Signaturen (SA-02: dann Bruch, siehe [gemischt]).
 * * Anfang: `n = 1` mit `prev` = [Kette.ANFANG], oder ein gekürzter Anfang, den ein verketteter
 *   [Kuerzungsvermerk] genau belegt (`bis = n − 1`, `letzterHash = prev`; Warden `AuditKuerzung`).
 * * Ende: Kopf = letzte Zeile (intakt) oder genau eine Zeile zurück (Abbruch zwischen Zeile und Kopf);
 *   alles andere ist ein Bruch (abgeschnittenes Ende, Kopf ohne Zeile).
 */
object Kettenpruefung {
    fun pruefen(zeilen: List<String>, kopf: Kettenkopf?, schluessel: ProtokollSchluessel? = null): Kettenbefund {
        val roh = zeilen.dropLastWhile { it.isEmpty() }
        val k = kopf ?: Kettenkopf.LEER
        if (roh.isEmpty()) return if (k.n == 0L) Kettenbefund.Intakt(0) else bruch(1, "Datei leer, Kopf n=${k.n}")
        val gelesen = roh.map(Kette::lesen)
        val unlesbar = gelesen.dropLast(1).indexOfFirst { it == null }
        val letzteUnlesbar = gelesen.last() == null
        val gueltig = gelesen.filterNotNull()
        return when {
            unlesbar >= 0 -> bruch(unlesbar + 1, "unlesbare Zeile mitten in der Kette")
            gueltig.isEmpty() && k.n == 0L -> Kettenbefund.Abbruch(1, "erste Zeile unvollständig")
            gueltig.isEmpty() -> bruch(1, "einzige Zeile unlesbar")
            else -> anfang(gueltig) ?: verkettung(gueltig) ?: erste(gemischt(gueltig), signaturen(gueltig, schluessel))
                ?: ende(gueltig, k, letzteUnlesbar)
        }
    }

    /**
     * Kopf nach einem Abbruch zwischen Zeile und Kopf nachziehen (Warden `AuditLog.kopfNachziehen`): Ist die
     * letzte Zeile genau die Nachfolgerin des Kopfes (Laufnummer, Hash, gültige Signatur), rückt der Kopf auf
     * sie vor; sonst bleibt er. Ein fremd angehängter Eintrag besteht die Signatur-Prüfung nicht.
     */
    fun kopfNachziehen(letzteZeile: String?, kopf: Kettenkopf, schluessel: ProtokollSchluessel): Kettenkopf {
        val z = letzteZeile?.let(Kette::lesen) ?: return kopf
        val sig = Kette.auth(z)
        val folgt = sig != null && z.n == kopf.n + 1 && z.prev == kopf.hash &&
            Kette.signaturPruefen(schluessel, Kette.rumpf(z), sig) == true
        return if (folgt) Kette.kopf(z) else kopf
    }

    private fun anfang(z: List<Kettenzeile>): Kettenbefund? {
        val erste = z.first()
        val vermerke = z.mapNotNull(Kuerzung::vermerk)
        val belegt = erste.n == 1L && erste.prev == Kette.ANFANG ||
            erste.n > 1L && vermerke.any { it.bis == erste.n - 1 && it.letzterHash == erste.prev }
        return if (belegt) null else bruch(1, "Anfang der Kette fehlt ohne passenden Kürzungsvermerk")
    }

    private fun verkettung(z: List<Kettenzeile>): Kettenbefund? = (1 until z.size).firstNotNullOfOrNull { i ->
        when {
            z[i].n != z[i - 1].n + 1 -> bruch(i + 1, "Laufnummer ${z[i].n} statt ${z[i - 1].n + 1}")
            z[i].prev != Kette.hash(z[i - 1]) -> bruch(i + 1, "Vorgänger-Hash passt nicht")
            else -> null
        }
    }

    /**
     * **SA-02 (Sicherheitsaudit 11.11.2026, 1.1.16):** Zeilen mit Signatur und Zeilen mit altem HMAC in **einer** Kette
     * gibt es nie – mit dem Signaturschlüssel beginnt Vigil immer eine neue Kette (E-38/E-45, die alte wird
     * archiviert). Ein Gemisch ist darum ein Bruch: sonst ließe sich ein verändertes Ende als „alter HMAC, nicht
     * prüfbar“ tarnen (mit oder ohne Schlüssel).
     */
    private fun gemischt(z: List<Kettenzeile>): Kettenbefund? {
        if (z.none { it.sig != null }) return null
        val alt = z.indexOfFirst { it.sig == null }
        return if (alt < 0) null else bruch(alt + 1, "alter HMAC in einer signierten Kette")
    }

    /**
     * Dritter Fehlertestlauf (12.11.2026): von Gemisch ([g]) und Signaturbefund ([s]) zählt die **erste** Bruchstelle –
     * eine gefälschte Signatur in Zeile 2 vor einem alten HMAC in Zeile 9 ist der Bruch an Zeile 2; ein „nicht prüfbar“
     * wegen des HMAC weicht dem Gemisch.
     */
    private fun erste(g: Kettenbefund?, s: Kettenbefund?): Kettenbefund? = when {
        g !is Kettenbefund.Bruch -> s
        s is Kettenbefund.Bruch && s.position < g.position -> s
        else -> g
    }

    private fun signaturen(z: List<Kettenzeile>, schluessel: ProtokollSchluessel?): Kettenbefund? =
        if (schluessel == null) {
            null
        } else {
            z.withIndex().firstNotNullOfOrNull { (i, zeile) ->
                val sig = zeile.sig
                when {
                    // Alt-Kette (vor E-45): HMAC statt Signatur – mit dem Signaturschlüssel nicht prüfbar.
                    sig == null -> Kettenbefund.Unpruefbar("Zeile ${zeile.n} trägt einen alten HMAC (vor E-45)")
                    else -> when (Kette.signaturPruefen(schluessel, Kette.rumpf(zeile), sig)) {
                        null -> Kettenbefund.Unpruefbar("Schlüssel rechnet nicht")
                        false -> bruch(i + 1, "Signatur passt nicht")
                        true -> null
                    }
                }
            }
        }

    private fun ende(z: List<Kettenzeile>, k: Kettenkopf, letzteUnlesbar: Boolean): Kettenbefund {
        val letzte = z.last()
        val pos = z.size
        return when {
            k.n == letzte.n && k.hash == Kette.hash(letzte) && letzteUnlesbar ->
                Kettenbefund.Abbruch(pos + 1, "unvollständige letzte Zeile")
            k.n == letzte.n && k.hash == Kette.hash(letzte) -> Kettenbefund.Intakt(pos)
            k.n == letzte.n - 1 && k.hash == letzte.prev ->
                Kettenbefund.Abbruch(pos, "Kopf eine Zeile zurück: Schreiben zwischen Zeile und Kopf unterbrochen")
            else -> bruch(pos, "Kopf (n=${k.n}) passt nicht zum Dateiende (n=${letzte.n})")
        }
    }

    private fun bruch(position: Int, grund: String) = Kettenbefund.Bruch(position, grund)
}
