package de.ble1st.vigil.kern.modell

/**
 * Änderung der aktiven Richtlinien (wirksame Mengen vor und nach dem Vorgang). Eine Lösch-Aktion gibt es in
 * Vigil nicht, auch nicht als Modell (E-8, E-22).
 */
data class Aenderung(val vorher: Set<KatalogId>, val nachher: Set<KatalogId>) {
    /** In dieser Änderung neu eingeschaltete IDs; leer = reine Lockerung (kann nie aussperren). */
    val neu: Set<KatalogId> get() = nachher - vorher
}

/**
 * Kiosk-Strenge (Warden `SentinelTriggerProfile`): nur [STRENG] verlangt die Notruf-Bestätigung (L2C). J-3
 * (Feature-Test 2, 1.1.2): [anzeigename] ist der deutsche Name der Kiosk-Seite (Ressource `ki_*`) für Kern-Texte wie
 * „Kiosk: Strenge der Kachel Standard → Streng“ – gespeichert bleibt der Name.
 */
enum class KioskStrenge(val anzeigename: String) { STRENG("Streng"), STANDARD("Standard"), SCHNELL("Schnell") }

/**
 * Anfrage an die Prüfstelle. Die Art bestimmt, wie streng L1/L5 schauen (Übergang oder Zielmenge), ob ein
 * Dialog möglich ist und ob L7 das Wort zulässt (Warden `fakten.rs` `Anfrage`; `IMPORT` entfällt, E-7).
 */
sealed interface Anfrage {
    /** Einzelschalter im Katalog (Oberfläche): Übergang; L7-Installationssperre nur hier mit Wort. */
    data class Einzeln(val aenderung: Aenderung) : Anfrage

    /** Stufe oder Zusatz anwenden: L1-Trio und L5 prüfen die Zielmenge. */
    data class Profil(val aenderung: Aenderung) : Anfrage

    /** Reaktion ohne Dialog (Herkunft REAKTION): Zielmenge, BESTÄTIGEN gilt als VERWEIGERN. */
    data class Reaktion(val aenderung: Aenderung) : Anfrage

    /**
     * Soll-Abgleich (E-24, Herkunft ABGLEICH): Verschärfungen je ID auf den schon beurteilten Soll. Nur die
     * fail-closed-Regeln (`FAKTEN_UNLESBAR`, L2B Ausstiege, L3, L4, L5); keine L1-Frische (Codes, Export,
     * Wort) – die wurde beim Setzen des Solls erbracht. Ohne Dialog.
     */
    data class Abgleich(val aenderung: Aenderung) : Anfrage

    /**
     * Kiosk scharfschalten.
     *
     * @property setzt Restriktionen, die der Kiosk beim Scharfschalten setzt.
     * @property fremdApp Paket einer fremden Kiosk-App; Vigil hat nur den eigenen Kiosk (E-12), jede fremde
     *   App wird mit `L2D_FREMD_APP` verweigert.
     * @property ueberKachel aus der Schnellkachel: keine Rückfrage möglich.
     */
    data class KioskScharf(
        val strenge: KioskStrenge,
        val setzt: Set<KatalogId>,
        val fremdApp: String?,
        val ueberKachel: Boolean,
    ) : Anfrage

    /** Wiederanheften des Kiosks nach dem Neustart (kein Dialog). */
    data object KioskBoot : Anfrage

    /** Pakete pausieren oder verstecken (Zero-Trust, Berechtigungs-Wächter, Kiosk-Liste). */
    data class PaketeSperren(val pakete: Set<String>) : Anfrage
}
