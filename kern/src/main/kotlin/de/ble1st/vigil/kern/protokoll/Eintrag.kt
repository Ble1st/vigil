package de.ble1st.vigil.kern.protokoll

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ereignis.Zusammenfassung
import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.modell.Zeilenart
import kotlinx.serialization.json.Json

/**
 * Typ einer Protokollzeile (gespeichert wird der Name – nie umbenennen, nur anhängen). Der [Eintrag.inhalt] ist
 * je Typ ein serialisiertes Objekt ([Eintraege]).
 */
enum class Eintragstyp {
    /** Kopfzeile eines Vorgangs im Änderungspfad ([Protokollzeile], [Zeilenart.VORGANG]). */
    VORGANG,

    /** Schrittzeile im Änderungspfad ([Protokollzeile], [Zeilenart.SCHRITT]). */
    SCHRITT,

    /** Ein [Ereignis] nach Entprellung und Flutschutz. */
    EREIGNIS,

    /** Flutschutz-Vermerk ([Zusammenfassung]). */
    ZUSAMMENFASSUNG,

    /** Wächter-Befund ([Waechterbefund]: Ausfall, Zustand, wieder in Ordnung). */
    WAECHTER,

    /** Ergebnis einer Reaktion (`reaktion/Reaktionen`), auch übersprungene. */
    REAKTION,

    /** Kürzungsvermerk ([Kuerzungsvermerk]) – verkettet, vor dem Entfernen alter Zeilen geschrieben. */
    KUERZUNG,

    /** Wochenbericht (Kurzzeile). */
    BERICHT,

    /** Ergebnis des Prüfstellen-Selbsttests. */
    SELBSTTEST,

    /**
     * Nachweis und Rückweg ohne Geheimnis (M3): PIN gesetzt, Codes erzeugt oder verbraucht, Biometrie-Schlüssel
     * ungültig, Export geschrieben. Keine Ereignisart (keine Meldung, keine Reaktion).
     */
    SICHERHEIT,
}

/** Ein Protokolleintrag vor der Verkettung (Laufnummer, Vorgänger-Hash und MAC ergänzt [Kette]). */
data class Eintrag(val typ: Eintragstyp, val wandMs: Long, val laufMs: Long, val inhalt: String)

/** Einträge aus den Fachobjekten bauen und wieder lesen (eine JSON-Konfiguration für alle). */
object Eintraege {
    val json: Json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun vorgang(z: Protokollzeile): Eintrag = Eintrag(
        if (z.art == Zeilenart.VORGANG) Eintragstyp.VORGANG else Eintragstyp.SCHRITT,
        z.wandMs,
        z.laufMs,
        json.encodeToString(Protokollzeile.serializer(), z),
    )

    fun ereignis(e: Ereignis): Eintrag =
        Eintrag(Eintragstyp.EREIGNIS, e.wandMs, e.laufMs, json.encodeToString(Ereignis.serializer(), e))

    fun zusammenfassung(z: Zusammenfassung, laufMs: Long): Eintrag {
        val inhalt = json.encodeToString(Zusammenfassung.serializer(), z)
        return Eintrag(Eintragstyp.ZUSAMMENFASSUNG, z.letzteWandMs, laufMs, inhalt)
    }

    fun waechter(b: Waechterbefund): Eintrag =
        Eintrag(Eintragstyp.WAECHTER, b.wandMs, b.laufMs, json.encodeToString(Waechterbefund.serializer(), b))

    fun text(typ: Eintragstyp, wandMs: Long, laufMs: Long, text: String): Eintrag = Eintrag(typ, wandMs, laufMs, text)

    /** Liest ein Ereignis aus einer Zeile; `null` bei anderem Typ oder unlesbarem Inhalt. */
    fun alsEreignis(z: Kettenzeile): Ereignis? = if (z.typ != Eintragstyp.EREIGNIS.name) {
        null
    } else {
        runCatching { json.decodeFromString(Ereignis.serializer(), z.inhalt) }.getOrNull()
    }

    fun alsZusammenfassung(z: Kettenzeile): Zusammenfassung? = if (z.typ != Eintragstyp.ZUSAMMENFASSUNG.name) {
        null
    } else {
        runCatching { json.decodeFromString(Zusammenfassung.serializer(), z.inhalt) }.getOrNull()
    }

    fun alsWaechterbefund(z: Kettenzeile): Waechterbefund? = if (z.typ != Eintragstyp.WAECHTER.name) {
        null
    } else {
        runCatching { json.decodeFromString(Waechterbefund.serializer(), z.inhalt) }.getOrNull()
    }
}
