package de.ble1st.vigil.kern.modell

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.reaktion.Reaktion

/**
 * Ein Änderungswunsch an den einen Änderungspfad (`aenderung/Aenderungen`, Plan §2.6, Konzept §4.4).
 * Oberfläche, Kachel, Soll-Abgleich, Reaktionen und die Übernahme erzeugen nur solche Objekte; was am Gerät
 * geschieht, entscheidet allein der Pfad.
 */
sealed interface Auftrag {
    val herkunft: Herkunft

    /** Eine Katalog-ID ein- oder ausschalten (Katalog-Schalter, Kachel, Reaktion `RICHTLINIE_EIN`). */
    data class Einzeln(val id: KatalogId, val an: Boolean, override val herkunft: Herkunft) : Auftrag

    /**
     * Neue [Richtlinienwahl] als Zielzustand (Stufe, Zusatz, einzelne Ab-/Zuwahl; Reaktion `STUFE_ANHEBEN`).
     * Einzelschalter und Experte-IDs ändern sich nur, wenn die Wahl selbst sie ändert.
     */
    data class Wahl(val wahl: Richtlinienwahl, override val herkunft: Herkunft) : Auftrag

    /**
     * Soll-Abgleich (E-24): die genannten IDs wieder auf den gespeicherten Soll bringen – nur einschalten, der
     * Soll selbst bleibt unverändert. IDs außerhalb des Solls werden nie angefasst (Abschalten wäre Lockerung).
     */
    data class Abgleich(val ids: Set<KatalogId>) : Auftrag {
        override val herkunft: Herkunft get() = Herkunft.ABGLEICH
    }

    /**
     * Übernahme von Warden (E-27, einmalig nach `transferOwnership`, nur bei leerem Soll): Der rückgelesene
     * Ist aller unterstützten Katalog-IDs wird als Soll übernommen (Wahl ohne Stufe, IDs einzeln). Am Gerät
     * ändert sich dabei nichts; geprüft wird wie beim Abgleich (nur fail-closed-Regeln, keine L1-Frische).
     * Danach ist die Einführung Pflicht ([Soll.einfuehrungOffen]).
     */
    data object Uebernahme : Auftrag {
        override val herkunft: Herkunft get() = Herkunft.UEBERNAHME
    }

    /**
     * Reaktionstabelle einstellen (E-13): für [art] die Reaktionen [reaktionen] (⊆ erlaubte Menge, nicht leer).
     * Nur Herkunft OBERFLAECHE, immer mit frischem Nachweis (jede Änderung, auch eine Verschärfung).
     */
    data class Reaktionswahl(val art: Ereignisart, val reaktionen: Set<Reaktion>, override val herkunft: Herkunft) :
        Auftrag
}

/**
 * Was die Oberfläche zum Auftrag beigesteuert hat.
 *
 * @property nachweis frischer PIN-Nachweis (nur `sicherheit/FrischePin` stellt ihn aus).
 * @property bestaetigt Codes eines BESTÄTIGEN-Urteils, die der Nutzer im Dialog bestätigt hat.
 * @property wort eingegebenes Bestätigungswort (nur nötig, wenn ein bestätigter Code es verlangt).
 */
data class Freigabe(
    val nachweis: PinNachweis? = null,
    val bestaetigt: Set<Pruefcode> = emptySet(),
    val wort: String? = null,
) {
    /** Deckt diese Freigabe die Rückfrage [u]? Alle Codes bestätigt und, falls verlangt, das Wort richtig. */
    fun deckt(u: Urteil.Bestaetigung): Boolean = bestaetigt.containsAll(u.codes) && (u.wort == null || wort == u.wort)

    companion object {
        val KEINE: Freigabe = Freigabe()
    }
}
