package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Geraet

/**
 * Die Schnelleinstellungs-Kacheln von Vigil (Plan §5 „Ausschalten nur mit Nachweis“, E-23). [id] = die Katalog-ID,
 * die eine Kachel schaltet (`null` = Aktion ohne Zustand).
 */
enum class Kachelart(val id: KatalogId?) {
    /** USB-Dateiübertragung sperren (`usb_file_transfer`): an = Sperre an. */
    USB_UEBERTRAGUNG(KatalogId("usb_file_transfer")),

    /** Neustart in den BFU-Zustand – eine Aktion, nie „aktiv“; nur mit frischer PIN. */
    NEUSTART(null),

    /**
     * Vigil-Kiosk (M6, Warden `SentinelTileService`): aus ⇒ Kiosk sofort ein (Strenge aus der Einstellung, L2 ohne
     * Rückfrage); an ⇒ beenden nur in der Entschärfen-Activity mit PIN oder Code (E-23). Keine Katalog-ID.
     */
    KIOSK(null),
}

/** Was die Kachel anzeigt. */
enum class Kachelstand { AKTIV, INAKTIV, NICHT_VERFUEGBAR }

/** Was nach dem Antippen geschieht. */
sealed interface Kachelschritt {
    /** Verschärft ohne PIN über den einen Änderungspfad (Herkunft KACHEL); [ergebnis] wie vom Pfad. */
    data class Verschaerft(val ergebnis: Ergebnis) : Kachelschritt

    /** Lockern bzw. Neustart nur in der `KachelEntschaerfenActivity` mit frischem Nachweis (Herkunft OBERFLAECHE). */
    data object Entschaerfen : Kachelschritt

    /** Kein Device Owner, nicht unterstützt oder nicht lesbar – nichts geschieht. */
    data object NichtVerfuegbar : Kachelschritt
}

/**
 * **Kachel-Logik** (M3 Dl. 3, Warden `ui/tile/PolicyTileService`, Kachel-PIN-Fix): Antippen bei „aus“ verschärft
 * sofort über [Aenderungen.ausfuehren] mit Herkunft [Herkunft.KACHEL] – ohne PIN, ohne Dialog. Antippen bei „an“
 * lockert **nie** hier: Die Kachel öffnet die Entschärfen-Activity, die einen frischen Nachweis verlangt und den
 * Auftrag als OBERFLAECHE erteilt. Eine Lockerung mit Herkunft KACHEL verweigert der Pfad ohnehin mit
 * `KACHEL_NUR_IN_APP` (E-23, Karte V-M3-05). Läuft auf dem einen Strang (Binder-Aufrufe), nie auf dem Hauptfaden.
 */
class Kachelschalter(
    private val aenderungen: Aenderungen,
    private val geraet: Geraet,
    private val fakten: FaktenQuelle,
    private val deviceOwner: () -> Boolean,
) {
    fun stand(art: Kachelart): Kachelstand {
        val id = art.id
        return when {
            !verwaltet() -> Kachelstand.NICHT_VERFUEGBAR
            art == Kachelart.KIOSK -> when (aenderungen.kiosk.stand().getOrNull()?.aktiv) {
                true -> Kachelstand.AKTIV
                false -> Kachelstand.INAKTIV
                null -> Kachelstand.NICHT_VERFUEGBAR
            }
            id == null -> Kachelstand.INAKTIV
            else -> when (ist(id)) {
                true -> Kachelstand.AKTIV
                false -> Kachelstand.INAKTIV
                null -> Kachelstand.NICHT_VERFUEGBAR
            }
        }
    }

    fun antippen(art: Kachelart): Kachelschritt {
        val id = art.id
        return when (stand(art)) {
            Kachelstand.NICHT_VERFUEGBAR -> Kachelschritt.NichtVerfuegbar
            Kachelstand.AKTIV -> Kachelschritt.Entschaerfen
            Kachelstand.INAKTIV -> when {
                art == Kachelart.KIOSK -> Kachelschritt.Verschaerft(
                    aenderungen.ausfuehren(kioskEin(kioskVorgabe()), Freigabe.KEINE, fakten),
                )
                id == null -> Kachelschritt.Entschaerfen
                else -> Kachelschritt.Verschaerft(aenderungen.ausfuehren(verschaerfen(id), Freigabe.KEINE, fakten))
            }
        }
    }

    private fun verwaltet(): Boolean = runCatching(deviceOwner).getOrDefault(false)

    /** Strenge aus der Einstellung (Seite Kiosk); unlesbar ⇒ STANDARD (die Prüfstelle entscheidet ohnehin). */
    private fun kioskVorgabe(): KioskStrenge = aenderungen.kiosk.stand().getOrNull()?.vorgabe ?: KioskStrenge.STANDARD

    /** Rücklesen nur für unterstützte IDs; nicht lesbar ⇒ `null`. */
    private fun ist(id: KatalogId): Boolean? = runCatching {
        if (id in geraet.unterstuetzt()) geraet.ist(id) else null
    }.getOrNull()

    companion object {
        /** Der einzige Auftrag, den eine Kachel selbst erteilt: einschalten, Herkunft KACHEL. */
        fun verschaerfen(id: KatalogId): Auftrag.Einzeln = Auftrag.Einzeln(id, true, Herkunft.KACHEL)

        /** Kiosk über die Kachel: nur einschalten, Herkunft KACHEL (L2 ohne Rückfrage, E-23). */
        fun kioskEin(strenge: KioskStrenge): Auftrag.Kiosk = Auftrag.Kiosk(true, strenge, Herkunft.KACHEL)

        /** Der Auftrag der Entschärfen-Activity nach frischem Nachweis: ausschalten, Herkunft OBERFLAECHE. */
        fun entschaerfen(id: KatalogId): Auftrag.Einzeln = Auftrag.Einzeln(id, false, Herkunft.OBERFLAECHE)
    }
}
