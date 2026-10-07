package de.ble1st.vigil.design

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/**
 * Statusstufen der Oberfläche (Plan §3.2, Eskalationsleiter DK §4.2). Farbe nie allein: jede Stufe hat
 * ein eigenes Symbol und ein Wort. „In Ordnung“ nur für OK; Ausfall = technisch gescheitert (Warnfarben,
 * Werkzeug-Symbol).
 */
enum class StatusStufe(@param:DrawableRes val symbol: Int, @param:StringRes val wort: Int) {
    OK(R.drawable.vigil_status_ok, R.string.vigil_status_ok),
    HINWEIS(R.drawable.vigil_status_hinweis, R.string.vigil_status_hinweis),
    WARNUNG(R.drawable.vigil_status_warnung, R.string.vigil_status_warnung),
    AUSFALL(R.drawable.vigil_status_ausfall, R.string.vigil_status_ausfall),
    GEFAHR(R.drawable.vigil_status_gefahr, R.string.vigil_status_gefahr),
    GESPERRT(R.drawable.vigil_status_gesperrt, R.string.vigil_status_gesperrt),
    ;

    /** Ab Warnung erscheint eine Aussage als Banner statt als freier Satz (Eskalationsstufe ≥ 2). */
    val alsBanner: Boolean get() = this != OK && this != HINWEIS
}
