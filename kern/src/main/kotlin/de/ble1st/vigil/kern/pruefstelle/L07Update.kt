package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L7 Update-Weg (Warden `l07_update.rs`):
 * * **Installationssperre** (`L7_INSTALL_SPERRE`): `install_apps`, `uninstall_apps` oder `apps_control` neu
 *   eingeschaltet – als Einzelschalter BESTÄTIGEN mit Wort, in Profil und Reaktion VERWEIGERN.
 *   `DISALLOW_INSTALL_APPS` sperrt auch den Device Owner, also das Selbstupdate. **M7:** Ist eine eigene
 *   Selbstupdate-Session offen (`Fakten.selbstupdateOffen`), wird jede neue Sperre VERWEIGERT (auch einzeln) – sie
 *   bräche das laufende Update ab; nicht lesbar ⇒ `FAKTEN_UNLESBAR`.
 * * **Selbstschutz zur Installationssperre** (`L7_UPDATE_WEG`): `self_protection` kommt zu einer schon aktiven
 *   `install_apps` hinzu ⇒ BESTÄTIGEN ohne Wort. Die Sideload-Sperre zählt nicht.
 */
internal object L07Update {
    private fun kombination(ids: Set<KatalogId>): Boolean = Relevanz.SELBSTSCHUTZ in ids && Relevanz.INSTALL in ids

    @Suppress("LongParameterList") // Sammler, die drei Mengen, Fakten (Session offen), Einzelschalter
    fun pruefen(
        s: Sammler,
        neu: Set<KatalogId>,
        vorher: Set<KatalogId>,
        nachher: Set<KatalogId>,
        f: Fakten,
        einzeln: Boolean,
    ) {
        val sperre = Relevanz.INSTALL_SPERREN.filter { it in neu }
        if (sperre.isNotEmpty()) {
            when (f.selbstupdateOffen) {
                null -> s.befund(Pruefcode.FAKTEN_UNLESBAR, Art.VERWEIGERN, sperre)
                true -> s.befund(Pruefcode.L7_INSTALL_SPERRE, Art.VERWEIGERN, sperre)
                false -> s.befund(Pruefcode.L7_INSTALL_SPERRE, if (einzeln) Art.BESTAETIGEN else Art.VERWEIGERN, sperre)
            }
        }
        // Eine neue install_apps deckt schon die Installationssperre ab.
        if (kombination(nachher) && !kombination(vorher) && Relevanz.INSTALL !in neu) {
            s.befund(Pruefcode.L7_UPDATE_WEG, Art.BESTAETIGEN, listOf(Relevanz.INSTALL, Relevanz.SELBSTSCHUTZ))
        }
    }
}
