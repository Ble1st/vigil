package de.ble1st.vigil.ui.frist

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.frist.Frist
import de.ble1st.vigil.kern.frist.Fristantwort
import de.ble1st.vigil.kern.frist.Fristanzeige
import de.ble1st.vigil.kern.frist.Fristbericht
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten

/**
 * F1 – befristete Lockerung: was die Oberfläche von außen braucht (`:app` implementiert es über
 * `Aenderungen.fristen`; alles Blockierende läuft in der Implementierung auf dem einen Strang). Nur `:kern`-Typen.
 *
 * Einhängung: Der Lockerungs-Dialog der Richtlinienseite bietet [Fristwahl.AUSWAHL] an und ruft bei einer gewählten
 * Frist [befristetLockern] statt `NachweisAbhaengigkeiten.ausfuehren` (gleicher Auftrag, gleiche [Freigabe]; der
 * Nachweis wird wie bisher mit `nachweisAusstellen(umfang, auftrag)` geholt). „Dauerhaft“ bleibt der bisherige Weg.
 */
interface FristAbhaengigkeiten : NachweisAbhaengigkeiten {
    /**
     * Wie `ausfuehren`, aber die Lockerung wird mit [frist] vorgemerkt und nach Ablauf selbst wieder eingeschaltet.
     * Das Ergebnis ist das des Änderungspfads; ohne gelockerte ID im Auftrag läuft er wie sonst.
     */
    suspend fun befristetLockern(auftrag: Auftrag, freigabe: Freigabe, frist: Frist): Ergebnis

    /** Die offenen Fristen (nach Nummer); `null` = Merker nicht lesbar. */
    suspend fun offeneFristen(): List<Fristanzeige>?

    /**
     * Umfang und Bindung für den Nachweis zu Abbruch/Verlängerung der Frist [nr]
     * (`nachweisAusstellen(umfang, bindung)`); `null` = unbekannte Nummer.
     */
    suspend fun fristNachweisbedarf(nr: Long): Pair<Set<KatalogId>, Auftrag>?

    /** Lockerung dauerhaft lassen (Merker weg) – nur mit frischem Nachweis. */
    suspend fun fristAbbrechen(nr: Long, freigabe: Freigabe): Fristantwort

    /** Frist von jetzt neu setzen – nur mit frischem Nachweis. */
    suspend fun fristVerlaengern(nr: Long, frist: Frist, freigabe: Freigabe): Fristantwort

    /** Sofort wieder einschalten (eine Verschärfung, kein Nachweis). */
    suspend fun fristJetztZuruecknehmen(nr: Long): Fristbericht
}

/** Die Auswahl im Lockerungs-Dialog: die vier Fristen plus „Dauerhaft“ (`null`). */
object Fristwahl {
    /** Reihenfolge der Auswahl; `null` = dauerhaft (wie bisher). */
    val AUSWAHL: List<Frist?> = Frist.entries + listOf<Frist?>(null)

    /** Ressource des Auswahltexts. */
    fun text(frist: Frist?): Int = when (frist) {
        Frist.MIN_15 -> R.string.frist_15min
        Frist.STD_1 -> R.string.frist_1h
        Frist.STD_4 -> R.string.frist_4h
        Frist.STD_24 -> R.string.frist_24h
        null -> R.string.frist_dauerhaft
    }
}
