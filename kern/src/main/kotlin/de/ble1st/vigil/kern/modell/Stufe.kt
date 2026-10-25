package de.ble1st.vigil.kern.modell

/**
 * Stufen (E-5): Alltag (= Warden „Produktiv“) ⊂ Festung. Keine weiteren Profile (V6). J-3 (Feature-Test 2, 1.1.2):
 * [anzeigename] ist der deutsche Name der Oberfläche (Ressource `stufe_*`) für Kern-Texte wie die Wochenbericht-Zeile
 * „Stufe: Festung“ – gespeichert bleibt der Name.
 */
enum class Stufe(val anzeigename: String) { ALLTAG("Alltag"), FESTUNG("Festung") }

/** Additive Zusätze über der Stufe: nur Unterwegs (= Warden Reise + Grenzübertritt, W1 §2.1). */
enum class Zusatz { UNTERWEGS }

/**
 * Die Wahl des Nutzers, aus der sich der Soll ergibt (`profil/Profile.wirksam`).
 *
 * @property stufe `null` = Einrichtungsphase, noch keine Stufe.
 * @property ein einzeln eingeschaltete IDs außerhalb von Stufe und Zusatz (Einzelschalter, Experte).
 * @property aus einzeln abgewählte IDs der Stufe oder des Zusatzes (nur mit Nachweis entstanden).
 */
data class Richtlinienwahl(
    val stufe: Stufe?,
    val zusatz: Set<Zusatz> = emptySet(),
    val ein: Set<KatalogId> = emptySet(),
    val aus: Set<KatalogId> = emptySet(),
) {
    init {
        require(ein.intersect(aus).isEmpty()) { "ID zugleich einzeln ein und aus: ${ein.intersect(aus)}" }
    }
}
