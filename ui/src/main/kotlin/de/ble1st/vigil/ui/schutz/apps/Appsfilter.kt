package de.ble1st.vigil.ui.schutz.apps

import androidx.annotation.StringRes
import de.ble1st.vigil.kern.waechter.Appregister
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.schutz.Appslogik
import de.ble1st.vigil.ui.schutz.Appstatus
import de.ble1st.vigil.ui.schutz.Appzeile
import java.util.Locale

/** Filter der Apps-Liste (Chips über der Liste); die Zählung der Treffer macht [Appsliste]. */
enum class Appsfilter(@param:StringRes val titel: Int) {
    ALLE(R.string.apps_filter_alle),
    ABWEICHUNG(R.string.apps_filter_abweichung),
    PAUSIERT(R.string.apps_filter_pausiert),
    AUFFAELLIG(R.string.apps_filter_auffaellig),
    VERTRAUT(R.string.apps_filter_vertraut),

    /** Nur die vorinstallierten System-Apps (sonst ausgeblendet, damit die Liste die eigenen Apps zeigt). */
    SYSTEM(R.string.proapp_filter_system),
}

/** Reine Regeln für Filter und Suche der Apps-Liste (Tests ohne Android). */
object Appsliste {
    /**
     * Passt [a] zum Filter? Abweichung = Vorgabe und Gerät widersprechen sich in mindestens einer Regel.
     * **System-Apps** sind standardmäßig ausgeblendet (hunderte Pakete ohne eigenes Zutun); sie erscheinen unter
     * „System“ und – damit kein Eingriff unsichtbar bleibt – unter „Pausiert“ und „Abweichung“.
     */
    fun passt(a: Appzeile, filter: Appsfilter): Boolean = when (filter) {
        Appsfilter.SYSTEM -> a.system
        Appsfilter.PAUSIERT, Appsfilter.ABWEICHUNG -> passtOhneSystemregel(a, filter)
        else -> !a.system && passtOhneSystemregel(a, filter)
    }

    private fun passtOhneSystemregel(a: Appzeile, filter: Appsfilter): Boolean = when (filter) {
        Appsfilter.ALLE, Appsfilter.SYSTEM -> true
        Appsfilter.ABWEICHUNG -> abweichend(a)
        Appsfilter.PAUSIERT -> Appslogik.status(a) == Appstatus.PAUSIERT
        Appsfilter.AUFFAELLIG -> a.befunde.isNotEmpty()
        Appsfilter.VERTRAUT -> a.vertraut
    }

    /** Hat die App mindestens eine Regel, bei der Soll und Ist am Gerät nicht übereinstimmen? */
    fun abweichend(a: Appzeile): Boolean = Appregister.abweichungen(a.alsSicht()).isNotEmpty()

    /** Suche: Teilwort in Anzeigename oder Paketname, Groß-/Kleinschreibung egal; leer ⇒ alle. */
    fun sucht(a: Appzeile, suche: String): Boolean {
        val s = suche.trim().lowercase(Locale.ROOT)
        return s.isEmpty() || s in a.name.lowercase(Locale.ROOT) || s in a.paket.lowercase(Locale.ROOT)
    }

    fun gefiltert(apps: List<Appzeile>, filter: Appsfilter, suche: String): List<Appzeile> =
        apps.filter { passt(it, filter) && sucht(it, suche) }
}
