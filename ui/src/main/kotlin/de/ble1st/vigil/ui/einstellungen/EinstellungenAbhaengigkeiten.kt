package de.ble1st.vigil.ui.einstellungen

import android.net.Uri
import androidx.annotation.StringRes
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.sicherheit.PinAenderung
import de.ble1st.vigil.kern.sicherheit.PinNeuMitCode
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten

/**
 * Stand für die Einstellungen (Plan §3.4 `Einstellungen`, `Codes`). `null` = nicht lesbar.
 *
 * @property werte Maßnahmenwerte (E-43); `null` = Datei unlesbar (dann nichts änderbar).
 * @property soll wirksame Soll-Menge – eine Wertänderung bei aktiver ID läuft als Auftrag über den Pfad.
 * @property version Anzeige „Name (Code)“; [versionName], [versionCode], [buildTyp] einzeln für die Seite Info.
 */
data class Einstellungslage(
    val hinweise: Boolean,
    val biometrieMoeglich: Boolean,
    val biometrieAn: Boolean,
    val codesUebrig: Int?,
    val werte: Einstellwerte?,
    val soll: Set<KatalogId>,
    val letzterExportWandMs: Long?,
    val version: String,
    val commit: String,
    val buildTyp: String = "",
    val versionName: String = "",
    val versionCode: Long = 0,
    /** E-54: Namen (E-Mail) der Google-Konten des Geräts – nur zur Orientierung auf der Seite FRP-Konten. */
    val googleKonten: List<String> = emptyList(),
    /** 0.9.7: Vigil ist Device Owner – nur dann lässt Android die Anzeige auf dem Sperrbildschirm setzen. */
    val deviceOwner: Boolean = true,
    /**
     * 0.9.7: Rücklesen der Anzeige-IDs (`organization_name`, `lockscreen_info`) – stimmt das Gerät mit dem Soll-Wert
     * überein? `null` = nicht lesbar; fehlt die ID, wurde nicht gelesen.
     */
    val anzeigeIst: Map<KatalogId, Boolean?> = emptyMap(),
    /**
     * B-01: Ein gespeicherter Anzeigetext war ungültig und gilt als leer (Systemstandard) – die Seite sagt es, statt
     * ihn still verschwinden zu lassen.
     */
    val anzeigeVerworfen: Boolean = false,
)

/** Welcher Wert gerade bearbeitet wird. */
enum class Wertart(val id: KatalogId, @param:StringRes val titel: Int) {
    STARKE_AUTH(Einstellwerte.STARKE_AUTH, R.string.werte_starke_auth),
    SPERRZEIT(Einstellwerte.SPERRZEIT, R.string.werte_sperrzeit),
    KOMPLEXITAET(Einstellwerte.KOMPLEXITAET, R.string.werte_komplexitaet),
    UPDATE(Einstellwerte.UPDATES, R.string.werte_update),
    DNS(Einstellwerte.DNS, R.string.werte_dns),
    EINGABE(Einstellwerte.EINGABE, R.string.werte_eingabe),
}

/** Art eines Eingabe-Dienstes (Plan §4.1 `accessibility_ime_allowlist`). */
enum class Eingabeart { TASTATUR, BEDIENUNGSHILFE }

/**
 * Ein installierter Eingabe-Dienst; [system] = `FLAG_SYSTEM` (Android lässt ihn trotz Freigabeliste immer zu).
 */
data class Eingabeeintrag(val paket: String, val name: String, val art: Eingabeart, val system: Boolean)

/**
 * Lage der Seite „Eingabe“: installierte Tastaturen und Bedienungshilfen, die aktive Tastatur (Paket, `null` =
 * nicht lesbar) und ob `accessibility_ime_allowlist` im Soll ist (dann wirkt eine Änderung sofort über den Pfad).
 */
data class Eingabelage(val eintraege: List<Eingabeeintrag>, val aktiveIme: String?, val idAktiv: Boolean)

/** Neue Codes mit frischer PIN: [codes] nur bei bestandener PIN und gespeicherten Codes (Klartext nur jetzt). */
class Codeserneuerung(val antwort: Pinantwort, val codes: List<String>?) {
    override fun toString(): String = "Codeserneuerung($antwort, codes=${codes?.size})"
}

/**
 * Was `ui.einstellungen` von außen braucht; `:app` implementiert es (Plan §2.2). Alles mit Sicherheitswirkung
 * verlangt die **frische PIN im selben Vorgang** (E-49, `Nachweisstelle.mitPin`) – nie Biometrie, nie ein offenes
 * 30-s-Fenster. Eingaben (`CharArray`) werden in der Implementierung überschrieben.
 */
interface EinstellungenAbhaengigkeiten : NachweisAbhaengigkeiten {
    suspend fun einstellungslage(): Einstellungslage

    /** Hinweise (Erklärtexte) an/aus – ohne Sicherheitswirkung, ohne PIN. */
    suspend fun hinweiseSetzen(an: Boolean): Boolean

    suspend fun pinAendern(alt: CharArray, neu: CharArray, wiederholung: CharArray): PinAenderung

    /** E-56 „PIN vergessen“, Schritt 1: Code zuerst prüfen, ohne ihn zu verbrauchen (`codeVorpruefen`). */
    suspend fun codeVorpruefen(code: CharArray): Pinantwort

    /** E-51 „PIN vergessen“: neue PIN mit einem Wiederherstellungscode (`Nachweisstelle.pinMitCode`). */
    suspend fun pinMitCode(code: CharArray, neu: CharArray, wiederholung: CharArray): PinNeuMitCode

    /** Fünf neue Codes, alte sofort ungültig; Zeile SICHERHEIT. */
    suspend fun codesNeu(pin: CharArray): Codeserneuerung

    /** E-49: Biometrie zulassen (Schlüssel anlegen, nur Class 3) oder abschalten. */
    suspend fun biometrieMitPin(pin: CharArray, an: Boolean): Pinantwort

    /**
     * Maßnahmenwerte speichern (nur gültige); merkt die alten für [werteZuruecknehmen]. [basis] ist der Stand, auf
     * dem [neu] aufbaut: mit ihm wird nur das geänderte Feld geschrieben (B-07, kein Lost Update); `null` = ganzes
     * [neu].
     */
    suspend fun werteMitPin(pin: CharArray, neu: Einstellwerte, basis: Einstellwerte? = null): Pinantwort

    /** Nimmt die **zuletzt** mit PIN gespeicherten Werte einmal zurück (der Auftrag dazu wurde nicht ausgeführt). */
    suspend fun werteZuruecknehmen(): Boolean

    /** Einfacher SAF-Export (E-46). */
    suspend fun exportieren(ziel: Uri): Boolean
}

/** Seite „Eingabe“ (M4 Dl. 4): installierte IMEs und Bedienungshilfen; `:app` implementiert es. */
fun interface EingabeAbhaengigkeiten {
    /** `null` = nicht lesbar. */
    suspend fun eingabelage(): Eingabelage?
}
