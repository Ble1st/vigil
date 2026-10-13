package de.ble1st.vigil.ui.suche

import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Zuordnung

/** Filter „Soll“: egal, nur Soll an oder nur Soll aus. */
enum class SollFilter { EGAL, AN, AUS }

/** Soll/Ist einer ID, soweit die Suche sie braucht (die UI bildet ihn aus ihrer Standzeile). */
data class Richtlinienstand(val sollAn: Boolean, val weichtAb: Boolean, val unterstuetzt: Boolean)

/**
 * Suchtext und Filter-Chips (UI-Zustand, nicht persistent). Nicht unterstützte IDs bleiben standardmäßig sichtbar;
 * [nurNichtUnterstuetzt] zeigt sie isoliert.
 */
data class Suchzustand(
    val text: String = "",
    val gruppen: Set<Zuordnung> = emptySet(),
    val soll: SollFilter = SollFilter.EGAL,
    val nurAbweichend: Boolean = false,
    val nurAussperrRelevant: Boolean = false,
    val nurNichtUnterstuetzt: Boolean = false,
) {
    val anfrageAktiv: Boolean
        get() = Suchnormalisierung.normalisiere(text).length >= Suchnormalisierung.MIN_ANFRAGE

    val filterAktiv: Boolean
        get() = gruppen.isNotEmpty() || soll != SollFilter.EGAL || nurAbweichend || nurAussperrRelevant ||
            nurNichtUnterstuetzt

    /** `false` = die Seite zeigt die gewohnte Gruppenansicht. */
    val aktiv: Boolean get() = anfrageAktiv || filterAktiv

    fun ohneFilter(): Suchzustand = copy(
        gruppen = emptySet(),
        soll = SollFilter.EGAL,
        nurAbweichend = false,
        nurAussperrRelevant = false,
        nurNichtUnterstuetzt = false,
    )

    fun gruppeUmschalten(g: Zuordnung): Suchzustand =
        copy(gruppen = if (g in gruppen) gruppen - g else gruppen + g)

    /** Erneutes Wählen desselben Soll-Chips hebt ihn auf. */
    fun sollUmschalten(neu: SollFilter): Suchzustand = copy(soll = if (soll == neu) SollFilter.EGAL else neu)

    fun laesst(eintrag: SuchEintrag, stand: Richtlinienstand): Boolean =
        (gruppen.isEmpty() || eintrag.zuordnung in gruppen) &&
            when (soll) {
                SollFilter.EGAL -> true
                SollFilter.AN -> stand.sollAn
                SollFilter.AUS -> !stand.sollAn
            } &&
            (!nurAbweichend || stand.weichtAb) &&
            (!nurAussperrRelevant || eintrag.aussperrRelevant) &&
            (!nurNichtUnterstuetzt || !stand.unterstuetzt)
}

/** Eine Anfrage-ID als Kennung. */
internal fun KatalogId.suchform(): String = Suchnormalisierung.normalisiere(wert)
