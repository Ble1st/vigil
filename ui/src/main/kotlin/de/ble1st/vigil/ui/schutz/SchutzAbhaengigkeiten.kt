package de.ble1st.vigil.ui.schutz

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten

/**
 * Soll und Rücklesen für die Schutz-Seiten (Stufen, Katalog, Richtlinie). Gelesen auf dem Strang der
 * Implementierung; `null` je ID = nicht lesbar (wahrhaftig: unbekannt ist nie „an“).
 *
 * @property wahl die gespeicherte Wahl (Stufe, Zusatz, einzelne Zu-/Abwahl).
 * @property soll wirksame Soll-Menge.
 * @property offen Soll-IDs ohne bestätigtes Rücklesen.
 * @property ist Rücklesen je Katalog-ID (`null` = nicht lesbar).
 * @property unterstuetzt IDs, für die auf diesem Gerät eine Maßnahme wirkt.
 * @property frpKonten Zahl der FRP-Konten (`null` = nicht lesbar) – nur für die Vorschau von `frp_policy`.
 * @property hinweise Erklärtexte anzeigen (Einstellung „Hinweise“).
 */
data class Schutzlage(
    val wahl: Richtlinienwahl,
    val soll: Set<KatalogId>,
    val offen: Set<KatalogId>,
    val ist: Map<KatalogId, Boolean?>,
    val unterstuetzt: Set<KatalogId>,
    val frpKonten: Int?,
    val hinweise: Boolean = true,
) {
    /** Frp-Konten wie die Planung: unlesbar ⇒ wie bisher (eine Konto-ID im Soll bleibt drin). */
    val frpFuerVorschau: Int
        get() = frpKonten ?: if (soll.any { Katalog.finde(it)?.brauchtKonto == true }) 1 else 0
}

/** Was `ui.schutz` (Stufen, Katalog, Richtlinie) von außen braucht; `:app` implementiert es (Plan §2.2). */
interface SchutzAbhaengigkeiten : NachweisAbhaengigkeiten {
    /** `null` = Soll nicht lesbar. */
    suspend fun schutzlage(): Schutzlage?
}
