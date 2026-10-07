package de.ble1st.vigil.kern.modell

import kotlinx.serialization.Serializable

/** Art einer Zeile des Änderungspfads. */
enum class Zeilenart {
    /** Eine je Vorgang: Herkunft, Auftrag, Entscheidung – steht vor jeder Wirkung. */
    VORGANG,

    /** Eine je Planschritt eines ausgeführten Vorgangs, mit Ergebnis und Soll-Stand. */
    SCHRITT,
}

/** Entscheidung über einen Vorgang (Kopfzeile). */
enum class Vorgangsentscheidung {
    AUSFUEHREN,
    NICHTS_ZU_TUN,
    VERWEIGERT,
    BRAUCHT_BESTAETIGUNG,
    BRAUCHT_FRISCHE_PIN,
    ABGEBROCHEN,
}

/** Ergebnis eines Planschritts. */
enum class Schrittergebnis {
    /** Gesetzt und rückgelesen wie gewollt. */
    GESETZT,

    /** Gerät hatte schon den Zielwert; nur der Soll ändert sich. */
    NUR_SOLL,

    /** Keine Maßnahme auf diesem Gerät; nur der Soll ändert sich. */
    NICHT_UNTERSTUETZT,

    /** Gesetzt, aber das Rücklesen zeigt den alten Wert. */
    ABWEICHUNG,

    /** Gesetzt, Rücklesen nicht möglich (z. B. DHCP-Hostname). */
    UNLESBAR,

    /** Setzen fehlgeschlagen – Teilabbruch. */
    FEHLER,

    /** Wegen eines Teilabbruchs nicht mehr versucht. */
    NICHT_AUSGEFUEHRT,
}

/**
 * Eine Protokollzeile des Änderungspfads – ein serialisierbares Objekt (Plan §4.4). Laufnummer, Kettenwert
 * und MAC ergänzt das Protokollformat in M1 Dl. 3; hier steht nur der Inhalt. Keine Geheimnisse, keine
 * Kennungen: IDs, Codes und kurze Texte.
 *
 * @property vorgang Kennung des Vorgangs (`elapsedRealtime` bei seinem Beginn); verbindet Kopf und Schritte.
 * @property ergebnis bei [Zeilenart.VORGANG] eine [Vorgangsentscheidung], bei [Zeilenart.SCHRITT] ein
 *   [Schrittergebnis] (Name des Enum-Werts).
 * @property id Katalog-ID bei Schrittzeilen.
 * @property an Zielwert bei Schrittzeilen.
 * @property sollOffen Schrittzeile: der Soll gilt für diese ID noch nicht als bestätigt.
 * @property codes Prüfstellen-Codes der Entscheidung.
 */
@Serializable
data class Protokollzeile(
    val art: Zeilenart,
    val vorgang: Long,
    val wandMs: Long,
    val laufMs: Long,
    val herkunft: Herkunft,
    val ergebnis: String,
    val text: String,
    val id: String? = null,
    val an: Boolean? = null,
    val sollOffen: Boolean? = null,
    val codes: List<String> = emptyList(),
)
