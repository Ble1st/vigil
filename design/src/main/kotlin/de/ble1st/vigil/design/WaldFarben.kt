package de.ble1st.vigil.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/*
 * Farb-Tokens „Wald“ (Plan §3.2). Herkunft: Warden Stil Wald „Ruhe“ (Warden/docs/umbau/STIL-WALD-RUHE.md,
 * res/values{,-night}/colors.xml, Profil Waldgrün). Vigil übernimmt nur dieses eine Profil, keine
 * dynamischen Farben. Die Werte stehen hier als Kotlin-Konstanten, damit der Kontrast-Test rein auf der
 * JVM läuft (KontrastTest).
 */

/** Die vier Token einer Statusstufe (Plan §3.2, Tabelle „Status“). */
@Immutable
data class StatusFarben(
    /** Symbol und Statuswort auf der Seitenfläche. */
    val akzent: Color,
    /** Fläche eines Banners/einer Karte dieser Stufe. */
    val container: Color,
    /** Schrift auf [container]. */
    val aufContainer: Color,
    /** Badge-Fläche, trägt Weiß, in beiden Modi dunkel. */
    val badge: Color,
)

/** Alle Farb-Tokens eines Modus (hell oder dunkel). */
@Immutable
data class WaldFarben(
    val dunkel: Boolean,
    /** Seitenfläche (`background`/`surface`). */
    val seite: Color,
    /** Karte (hell lowest, dunkel container). */
    val karte: Color,
    /** `surfaceContainer…` lowest → highest. */
    val containerLowest: Color,
    val containerLow: Color,
    val container: Color,
    val containerHigh: Color,
    val containerHighest: Color,
    val flaecheGedimmt: Color,
    val flaecheHell: Color,
    /** Linie statt Rahmen (`surfaceVariant`, `outlineVariant`). */
    val linie: Color,
    /** Schrift auf Seite und Karte. */
    val aufFlaeche: Color,
    /** Fließtext, ≥ 7:1. */
    val aufFlaecheGedaempft: Color,
    /** Nicht-Text-Umriss, ≥ 3:1. */
    val umriss: Color,
    val invers: Color,
    val aufInvers: Color,
    val inversAkzent: Color,
    /** Akzent Wald (Moos): Hauptknopf, Fortschritt, Listensymbole, Abschnittsköpfe, Auswahl – nie Status. */
    val akzent: Color,
    val aufAkzent: Color,
    /** Tonale Akzentfläche (PIN-Taste, tonaler Knopf). */
    val taste: Color,
    val aufTaste: Color,
    val ok: StatusFarben,
    val hinweis: StatusFarben,
    val warnung: StatusFarben,
    val gefahr: StatusFarben,
    val gesperrt: StatusFarben,
) {
    /** Schrift auf Badges: immer Weiß. */
    val aufBadge: Color get() = WEISS

    /** Farben einer Stufe; Ausfall nutzt die Warnfarben (unterscheidet sich durch Symbol und Wort). */
    fun status(stufe: StatusStufe): StatusFarben = when (stufe) {
        StatusStufe.OK -> ok
        StatusStufe.HINWEIS -> hinweis
        StatusStufe.WARNUNG, StatusStufe.AUSFALL -> warnung
        StatusStufe.GEFAHR -> gefahr
        StatusStufe.GESPERRT -> gesperrt
    }

    companion object {
        private val WEISS = Color(0xFFFFFFFF)

        // Badges bleiben in beiden Modi dunkel und tragen Weiß.
        private val BADGE_OK = Color(0xFF064E3B)
        private val BADGE_HINWEIS = Color(0xFF1E40AF)
        private val BADGE_WARNUNG = Color(0xFF843C0C)
        private val BADGE_GEFAHR = Color(0xFF991B1B)
        private val BADGE_GESPERRT = Color(0xFF111512)

        val HELL = WaldFarben(
            dunkel = false,
            seite = Color(0xFFFBFCFA),
            karte = Color(0xFFFFFFFF),
            containerLowest = Color(0xFFFFFFFF),
            containerLow = Color(0xFFF6F8F5),
            container = Color(0xFFF0F3EF),
            containerHigh = Color(0xFFE9EDE8),
            containerHighest = Color(0xFFE2E8E3),
            flaecheGedimmt = Color(0xFFD9DFDA),
            flaecheHell = Color(0xFFFFFFFF),
            linie = Color(0xFFE2E8E3),
            aufFlaeche = Color(0xFF18211C),
            aufFlaecheGedaempft = Color(0xFF4B5A50),
            umriss = Color(0xFF66756B),
            invers = Color(0xFF232824),
            aufInvers = Color(0xFFF3F6F3),
            inversAkzent = Color(0xFF34D399),
            akzent = Color(0xFF3A5C12),
            aufAkzent = WEISS,
            taste = Color(0xFFE3EBD3),
            aufTaste = Color(0xFF2E4A10),
            ok = StatusFarben(Color(0xFF064E3B), Color(0xFFD1FAE5), Color(0xFF064E3B), BADGE_OK),
            hinweis = StatusFarben(Color(0xFF1E40AF), Color(0xFFDBEAFE), Color(0xFF1E3A8A), BADGE_HINWEIS),
            warnung = StatusFarben(Color(0xFF843C0C), Color(0xFFFEF3C7), Color(0xFF78350F), BADGE_WARNUNG),
            gefahr = StatusFarben(Color(0xFF991B1B), Color(0xFFFEE2E2), Color(0xFF7F1D1D), BADGE_GEFAHR),
            gesperrt = StatusFarben(Color(0xFF111512), Color(0xFF232824), Color(0xFFF3F6F3), BADGE_GESPERRT),
        )

        val DUNKEL = WaldFarben(
            dunkel = true,
            seite = Color(0xFF101310),
            karte = Color(0xFF191D1A),
            containerLowest = Color(0xFF090C0A),
            containerLow = Color(0xFF151815),
            container = Color(0xFF191D1A),
            containerHigh = Color(0xFF212521),
            containerHighest = Color(0xFF303631),
            flaecheGedimmt = Color(0xFF101310),
            flaecheHell = Color(0xFF393F3A),
            linie = Color(0xFF2D322D),
            aufFlaeche = Color(0xFFE9EEEA),
            aufFlaecheGedaempft = Color(0xFFB1BAB3),
            umriss = Color(0xFF838C84), // M7 Dl. 2: vorher 808981 (2,99:1 auf surfaceBright)
            invers = Color(0xFFE9EEEA),
            aufInvers = Color(0xFF111512),
            inversAkzent = Color(0xFF047857),
            akzent = Color(0xFFC5E1A5),
            aufAkzent = Color(0xFF1A2E05),
            taste = Color(0xFF2A3A1C),
            aufTaste = Color(0xFFDDEBC8),
            ok = StatusFarben(Color(0xFF34D399), Color(0xFF064E3B), Color(0xFFA7F3D0), BADGE_OK),
            hinweis = StatusFarben(Color(0xFF93C5FD), Color(0xFF172554), Color(0xFFBFDBFE), BADGE_HINWEIS),
            warnung = StatusFarben(Color(0xFFFBBF24), Color(0xFF422006), Color(0xFFFDE68A), BADGE_WARNUNG),
            gefahr = StatusFarben(Color(0xFFFCA5A5), Color(0xFF4C1414), Color(0xFFFECACA), BADGE_GEFAHR),
            gesperrt = StatusFarben(Color(0xFFE9EEEA), Color(0xFFE9EEEA), Color(0xFF111512), BADGE_GESPERRT),
        )
    }
}
