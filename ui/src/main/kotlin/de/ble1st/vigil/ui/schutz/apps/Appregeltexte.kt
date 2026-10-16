package de.ble1st.vigil.ui.schutz.apps

import androidx.annotation.StringRes
import de.ble1st.vigil.kern.waechter.Appregel
import de.ble1st.vigil.kern.waechter.Appregelzeile
import de.ble1st.vigil.kern.waechter.Appzustand
import de.ble1st.vigil.ui.R

/** Texte und Test-Kennungen der Regelzeilen (je Enum-Wert eine String-Ressource, keine festen Knöpfe). */
object Appregeltexte {
    @StringRes
    fun zustand(z: Appzustand): Int = when (z) {
        Appzustand.ERLAUBT -> R.string.apps_zustand_erlaubt
        Appzustand.VERBOTEN -> R.string.apps_zustand_verboten
        Appzustand.STANDARD -> R.string.apps_zustand_standard
    }

    /** Zustand einer Zeile: Mobilfunkdaten „Gesperrt“, Browser „Gehärtet“ statt des allgemeinen „Verboten“. */
    @StringRes
    fun zustand(regel: Appregel, z: Appzustand): Int = when {
        regel == Appregel.MOBILDATEN && z == Appzustand.VERBOTEN -> R.string.proapp_zustand_gesperrt
        regel == Appregel.BROWSER && z == Appzustand.VERBOTEN -> R.string.proapp_zustand_gehaertet
        else -> zustand(z)
    }

    /** „Überschrieben“ (App-Eintrag über der globalen Regel) oder „Geerbt“. */
    @StringRes
    fun quelle(z: Appregelzeile): Int =
        if (z.ueberschrieben) R.string.apps_quelle_ueberschrieben else R.string.apps_quelle_geerbt

    /**
     * Beschriftung der Aktion „[z] auf [ziel]“. Ein Wechsel zurück in den Standard bzw. die Freigabe einer
     * überschriebenen Regel heißt „Zurücksetzen“; wo der Pfad die PIN verlangt, steht „mit PIN“ dabei.
     */
    @StringRes
    fun aktion(z: Appregelzeile, ziel: Appzustand): Int? = when {
        // Mobilfunkdaten und Browser: eigene, eindeutige Beschriftung statt „Zurücksetzen“.
        z.regel == Appregel.MOBILDATEN || z.regel == Appregel.BROWSER -> aktionDerRegel(z.regel, ziel)
        ziel == z.zuruecksetzen && z.ueberschrieben ->
            if (z.regel.lockert(ziel)) R.string.apps_zuruecksetzen_pin else R.string.apps_zuruecksetzen
        else -> aktionDerRegel(z.regel, ziel)
    }

    @StringRes
    private fun aktionDerRegel(regel: Appregel, ziel: Appzustand): Int? = when (regel) {
        Appregel.AUSFUEHREN -> when (ziel) {
            Appzustand.VERBOTEN -> R.string.apps_aktion_pausieren
            Appzustand.ERLAUBT -> R.string.apps_freigeben
            Appzustand.STANDARD -> null
        }
        Appregel.RECHT -> when (ziel) {
            Appzustand.VERBOTEN -> R.string.apps_aktion_verweigern
            Appzustand.STANDARD -> R.string.apps_aktion_zurueckgeben
            Appzustand.ERLAUBT -> null
        }
        Appregel.VERTRAUEN -> when (ziel) {
            Appzustand.ERLAUBT -> R.string.apps_vertrauen
            Appzustand.STANDARD -> R.string.apps_vertrauen_weg
            Appzustand.VERBOTEN -> null
        }
        Appregel.MOBILDATEN, Appregel.BROWSER -> aktionProApp(regel, ziel)
    }

    /** Mobilfunkdaten und Browser: VERBOTEN = sperren/härten, STANDARD = freigeben/zurücknehmen (PIN). */
    @StringRes
    private fun aktionProApp(regel: Appregel, ziel: Appzustand): Int? {
        val mobil = regel == Appregel.MOBILDATEN
        return when (ziel) {
            Appzustand.VERBOTEN -> if (mobil) R.string.proapp_mobildaten_sperren else R.string.proapp_browser_haerten
            Appzustand.STANDARD ->
                if (mobil) R.string.proapp_mobildaten_freigeben else R.string.proapp_browser_zuruecknehmen
            Appzustand.ERLAUBT -> null
        }
    }

    fun zeilenTag(z: Appregelzeile): String =
        "regel_${z.regel.name}" + (z.parameter?.let { "_${it.substringAfterLast('.')}" } ?: "")

    /**
     * Test-Kennung der Aktion. Die bekannten Kennungen der Apps-Seite bleiben: `freigeben` (Ausführen erlauben),
     * `pausieren`, `vertrauen`, sonst `<Zeile>_<Ziel>`.
     */
    fun aktionsTag(z: Appregelzeile, ziel: Appzustand): String = when (z.regel) {
        Appregel.AUSFUEHREN -> if (ziel == Appzustand.ERLAUBT) "freigeben" else "pausieren"
        Appregel.VERTRAUEN -> "vertrauen"
        Appregel.RECHT -> "${zeilenTag(z)}_${ziel.name}"
        Appregel.MOBILDATEN -> "mobildaten_${ziel.name}"
        Appregel.BROWSER -> "browser_${ziel.name}"
    }
}
