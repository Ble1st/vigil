package de.ble1st.vigil.ui.nachweis

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.PinNachweis
import de.ble1st.vigil.kern.sicherheit.Nachweislage
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import javax.crypto.Mac

/** Bereitschaft des Biometrie-Nachweises (Schlüssel `vigil_biometrie` in `:daten`, E-36). */
sealed interface Biometriezugang {
    /** [mac] geht als `CryptoObject` in den `BiometricPrompt`; er rechnet erst nach bestandener Class-3-Biometrie. */
    class Bereit(val mac: Mac) : Biometriezugang

    /** Biometrie ist nicht als Nachweis zugelassen. */
    data object Aus : Biometriezugang

    /** Der Schlüssel wurde nach einer Biometrie-Änderung ungültig – gelöscht, Biometrie aus, Zeile im Protokoll. */
    data object Ungueltig : Biometriezugang

    /** Vorübergehend nicht nutzbar – diesmal PIN. */
    data object Stoerung : Biometriezugang
}

/**
 * Was `ui.nachweis` von außen braucht (Plan §2.2: jedes Oberflächen-Paket deklariert sein Abhängigkeits-Interface,
 * `:app` implementiert es). Nur `:kern`-Typen; alles Blockierende läuft in der Implementierung auf dem einen Strang.
 * Aufträge gehen **nur** über [ausfuehren] (= `Aenderungen.ausfuehren`, der eine Änderungspfad).
 */
interface NachweisAbhaengigkeiten {
    /** FLAG_SECURE auf PIN-, Codes- und Nachweis-Seiten (Release immer; Debug-Build per Debug-Schalter abschaltbar). */
    val bildschirmschutz: Boolean

    suspend fun nachweislage(): Nachweislage

    /** PIN prüfen (`kern/sicherheit/Nachweisstelle`); [pin] wird überschrieben. */
    suspend fun pinPruefen(pin: CharArray): Pinantwort

    /** Wiederherstellungscode prüfen und bei Treffer verbrauchen (`Nachweisstelle.codePruefen`); wird überschrieben. */
    suspend fun codePruefen(code: CharArray): Pinantwort

    /** Ist Biometrie als Nachweis zugelassen (Schlüssel vorhanden)? */
    suspend fun biometrieZugelassen(): Boolean

    suspend fun biometrieVorbereiten(): Biometriezugang

    /** Nach dem Prompt: [kryptoProbe] rechnet mit dem Mac aus dem `CryptoObject`; `true` = Nachweis bestätigt. */
    suspend fun biometrieBestanden(kryptoProbe: () -> Unit): Boolean

    /** Token aus `FrischePin.nachweis` für genau [auftrag] und [umfang] (30 s bzw. Einmal-Token, E-31). */
    fun nachweisAusstellen(umfang: Set<KatalogId>, auftrag: Auftrag?): PinNachweis?

    /** Der eine Änderungspfad (`Aenderungen.ausfuehren`) mit frischen Fakten. */
    suspend fun ausfuehren(auftrag: Auftrag, freigabe: Freigabe): Ergebnis
}
