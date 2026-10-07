package de.ble1st.vigil.kern.modell

/**
 * Ebene im Katalog (Plan §4.1): **Kern** = Stufen-IDs + Einzelschalter (26), **Zusatz** = nur über den
 * Zusatz „Unterwegs“ (Konzept §2.2 „O (Zusatz Unterwegs)“), **Experte** = eingeklappt, Standard aus,
 * höchstens 20 (E-10).
 */
enum class Ebene { KERN, ZUSATZ, EXPERTE }

/** Wo eine ID ihren Platz hat; jede ID genau einen (Konzept §2.4, W1 §2.1/§2.2). */
enum class Zuordnung(val ebene: Ebene) {
    /** In beiden Stufen (Alltag ⊂ Festung). */
    ALLTAG(Ebene.KERN),

    /** Nur in der Stufe Festung. */
    FESTUNG(Ebene.KERN),

    /** Außerhalb jeder Stufe; ein Stufenwechsel ändert sie nie (`forensik_schutz`, `usb_otg`). */
    EINZELSCHALTER(Ebene.KERN),

    /** Nur über den additiven Zusatz Unterwegs. */
    UNTERWEGS(Ebene.ZUSATZ),

    /** Expertenbereich, nur einzeln, Standard aus. */
    EXPERTE(Ebene.EXPERTE),
}

/** Art der Umsetzung; die konkrete DPM-Zuordnung liegt in der Maßnahmen-Tabelle von `:geraet` (M2). */
enum class Wirkungsart { RESTRIKTION, KEYGUARD_BIT, DPM_METHODE, APP_LOGIK }

/** Folgen für den Nutzer (Anzeige, Reihenfolge der Hinweise). */
enum class Risiko { EMPFOHLEN, KOMFORTVERLUST, AUSSPERRGEFAHR }

/**
 * Ein Katalogeintrag. Für **jede** ID gilt: Einschalten ist die Verschärfung, Ausschalten die
 * Abschwächung (verlangt im Änderungspfad den frischen Nachweis). Eine ID mit umgekehrter Richtung
 * gäbe es nur mit Nutzerentscheidung; [einschaltenVerschaerft] hält das ausdrücklich fest.
 *
 * @property pruefregeln Regeln der Prüfstelle, die beim Einschalten dieser ID ein anderes Urteil als
 *   „erlaubt“ liefern können (aussperr-relevant, Plan §4.2); leer = immer erlaubt.
 * @property brauchtKonto wirkt nur mit eingetragenem FRP-Konto (`frp_policy`); die Stufe lässt sie sonst aus.
 */
data class Richtlinie(
    val id: KatalogId,
    val zuordnung: Zuordnung,
    val wirkung: Wirkungsart,
    val risiko: Risiko,
    val pruefregeln: Set<Pruefregel> = emptySet(),
    val brauchtKonto: Boolean = false,
    val einschaltenVerschaerft: Boolean = true,
) {
    val ebene: Ebene get() = zuordnung.ebene

    val aussperrRelevant: Boolean get() = pruefregeln.isNotEmpty()
}
