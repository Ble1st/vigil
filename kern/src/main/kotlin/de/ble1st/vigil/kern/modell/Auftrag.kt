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
     *
     * **Stand (C-14): nicht verdrahtet.** Produktiv ruft niemand diesen Auftrag auf (nur Tests und
     * Eigenschaftsprüfungen); die Migration von Warden hat keinen Einstieg (Signal `UEBERTRAGUNG_FERTIG` ⇒ Auftrag
     * fehlt). Der Zweig bleibt bewusst: Die Pfadregeln ([Herkunft.UEBERNAHME] nur als Übernahme, nur bei leerem
     * Soll) sind getestet und halten die Tür fail-closed, bis die Migration gebaut oder verworfen ist; erst dann
     * Auftrag, Herkunft und `Planung` streichen.
     */
    data object Uebernahme : Auftrag {
        override val herkunft: Herkunft get() = Herkunft.UEBERNAHME
    }

    /**
     * **Laufzeitwirkung eines Automaten** (M5, Plan §2.6 „Ausnahmen, die keine sind“): [ziele] – Katalog-IDs oder
     * Nutzerrestriktionen ohne Katalog-ID – setzen ([an]) bzw. zurücknehmen; **der Soll ändert sich nie**. Herkunft
     * immer REAKTION; gelockert wird nur, was in der Besitzliste von [besitzer] steht (`aenderung/Laufzeitpfad`).
     */
    data class Laufzeit(val besitzer: String, val ziele: Set<String>, val an: Boolean) : Auftrag {
        override val herkunft: Herkunft get() = Herkunft.REAKTION
    }

    /**
     * **Vigil-Kiosk** ein- oder ausschalten (M6, Inventur #46, Plan §2.6 `Kiosk(an)`): Lock Task nur für Vigil
     * (E-12), Strenge-Profil [strenge], Kiosk-Restriktionen als Laufzeitwirkung mit Besitzer `kiosk` (Soll bleibt).
     * Einschalten aus Oberfläche, Kachel (E-23: nur verschärfen) oder Reaktion (E-33: nur STRENG) – immer erst nach
     * der Prüfstelle L2. **Ausschalten nur OBERFLAECHE mit frischem Nachweis** (PIN oder Wiederherstellungscode).
     *
     * @property fremdApp Paket einer fremden Kiosk-App – Vigil kennt nur den eigenen Kiosk (E-12): jede fremde App
     *   verweigert die Prüfstelle mit `L2D_FREMD_APP`.
     */
    data class Kiosk(
        val ein: Boolean,
        val strenge: KioskStrenge,
        override val herkunft: Herkunft,
        val fremdApp: String? = null,
    ) : Auftrag {
        companion object {
            /** Der einzige Auftrag zum Beenden: Oberfläche, Nachweis verlangt der Pfad (die Strenge zählt nicht). */
            fun beenden(): Kiosk = Kiosk(ein = false, strenge = KioskStrenge.STRENG, herkunft = Herkunft.OBERFLAECHE)
        }
    }

    /**
     * Reaktionstabelle einstellen (E-13): für [art] die Reaktionen [reaktionen] (⊆ erlaubte Menge, nicht leer).
     * Nur Herkunft OBERFLAECHE, immer mit frischem Nachweis (jede Änderung, auch eine Verschärfung).
     */
    data class Reaktionswahl(val art: Ereignisart, val reaktionen: Set<Reaktion>, override val herkunft: Herkunft) :
        Auftrag

    /**
     * Aufträge an **Apps** statt an Katalog-IDs (M4 Dl. 3: Zero-Trust #12, Berechtigungs-Wächter #15, vertraute
     * Apps #14). Sie ändern keinen Soll; der Pfad prüft Herkunft, Prüfstelle (L3 bei jeder Verschärfung) und den
     * frischen Nachweis (bei jeder Lockerung) genauso und schreibt Kopf- und Schrittzeilen (`aenderung/Paketpfad`).
     */
    sealed interface Appauftrag : Auftrag {
        /** Die betroffenen Pakete. */
        val pakete: Set<String>

        /** Lockerung (Freigeben, Rechte zurückgeben, Vertrauen): nur Oberfläche mit frischem Nachweis. */
        val lockert: Boolean
    }

    /**
     * Pakete **pausieren** (`setPackagesSuspended`, Zero-Trust, Reaktion `PAKETE_PAUSIEREN`) oder **freigeben**
     * (nur Oberfläche mit frischem Nachweis; danach in der Freigabeliste, der Nachhol-Abgleich pausiert sie nicht
     * wieder).
     */
    data class Pakete(override val pakete: Set<String>, val pausieren: Boolean, override val herkunft: Herkunft) :
        Appauftrag {
        override val lockert: Boolean get() = !pausieren
    }

    /**
     * Gefährliche Laufzeitrechte eines Pakets **entziehen** (`PERMISSION_GRANT_STATE_DENIED`, Berechtigungs-Wächter,
     * Reaktion `RECHTE_ENTZIEHEN`) oder dem Nutzer **zurückgeben** (`DEFAULT`, nur Oberfläche mit frischem Nachweis).
     * **Erteilt wird nie** – es gibt kein Modell dafür (Sensorrechte schon gar nicht, `SecurityException` ab
     * targetSdk 35, Plan §4.1).
     *
     * @property rechte die Rechte; `null` = alle gewährten gefährlichen (entziehen) bzw. alle von Vigil verweigerten
     *   (zurückgeben).
     */
    data class Rechte(
        val paket: String,
        val rechte: Set<String>?,
        val entziehen: Boolean,
        override val herkunft: Herkunft,
    ) : Appauftrag {
        override val pakete: Set<String> get() = setOf(paket)
        override val lockert: Boolean get() = !entziehen
    }

    /**
     * Eine App als **vertraut** markieren (App-Prüfung und Berechtigungs-Wächter lassen sie in Ruhe, Warden
     * `TrustedApps`) – Lockerung, nur mit frischem Nachweis – oder das Vertrauen entziehen.
     */
    data class Vertrauen(val paket: String, val vertraut: Boolean, override val herkunft: Herkunft) : Appauftrag {
        override val pakete: Set<String> get() = setOf(paket)
        override val lockert: Boolean get() = vertraut
    }

    /**
     * **Mobilfunkdaten** einer App **sperren** (`setMeteredDataDisabledPackages`: kein Netz auf gemessenen Netzen –
     * Mobilfunk, als gebührenpflichtig markiertes WLAN; im Heim-WLAN hat die App weiter Netz) oder die Sperre
     * **aufheben** (Lockerung, nur Oberfläche mit frischem Nachweis). Prüfstelle L3 wie beim Pausieren.
     *
     * @property erneuern B-1 (Emulatortest Runde 2): nach einer **Neuinstallation** steht der Paketname noch in der
     *   DPM-Liste, Android sperrt aber nur die alte UID. Mit `erneuern` (nur zusammen mit [sperren]) nimmt der Pfad
     *   das Paket kurz aus der Liste und schreibt es wieder hinein, damit Android die neue UID erfasst. Verschärfend
     *   (das Ergebnis ist „gesperrt“), deshalb ohne Nachweis; der Paketsignal-Pfad in `:app` setzt es.
     */
    data class Mobildaten(
        val paket: String,
        val sperren: Boolean,
        override val herkunft: Herkunft,
        val erneuern: Boolean = false,
    ) : Appauftrag {
        override val pakete: Set<String> get() = setOf(paket)
        override val lockert: Boolean get() = !sperren
    }

    /**
     * Einen Chromium-Browser **härten** (festes Policy-Profil `waechter/Browserhaertung` als Managed Configuration,
     * `setApplicationRestrictions`) oder die Härtung **zurücknehmen** (Lockerung, nur Oberfläche mit frischem
     * Nachweis; fremde Schlüssel im Bündel bleiben).
     */
    data class Browser(val paket: String, val haerten: Boolean, override val herkunft: Herkunft) : Appauftrag {
        override val pakete: Set<String> get() = setOf(paket)
        override val lockert: Boolean get() = !haerten
    }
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
