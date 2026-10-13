package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L1 Rückbau-Trio (Warden `l01_trio.rs`): Werksreset-, Safe-Boot- und ADB-Sperre zusammen lassen bei einem
 * Vigil-Fehler nur den Recovery-Modus. Verlangt zwei Rückwege – mindestens einen Wiederherstellungscode und
 * einen Export jünger als 7 Tage; sind beide da, BESTÄTIGEN mit dem Wort.
 */
internal object L01Trio {
    /** Höchstalter des letzten Exports. */
    const val EXPORT_HOECHSTALTER_MS: Long = 7L * 24 * 60 * 60 * 1000

    fun enthaeltTrio(ids: Set<KatalogId>): Boolean = ids.containsAll(Relevanz.TRIO)

    /**
     * Der Export ist jung genug **und plausibel**: Zukunftswerte (`letzter` nach `jetztWandMs`, also Uhr
     * zurückgestellt oder Export unter vorgestellter Uhr), nicht positive Werte (Epoche 0 / beschädigte Ablage) und
     * Überlauf gelten als nicht frisch. `jetztWandMs` ist schon `max(Wanduhr, Hochwassermarke)` – eine
     * zurückgestellte Uhr macht keinen alten Export frisch, eine vorgestellte höchstens einen jungen älter.
     */
    fun exportFrisch(f: Fakten): Boolean {
        val alter = f.letzterExportWandMs?.takeIf { it > 0 }?.let { letzter ->
            runCatching { Math.subtractExact(f.jetztWandMs, letzter) }.getOrNull()
        }
        return alter != null && alter in 0 until EXPORT_HOECHSTALTER_MS
    }

    /**
     * Übergang `vorher → nachher` (wirksame Mengen inkl. Kiosk-Restriktionen). `zielmenge`: Profil –
     * fehlende Rückwege verweigern auch bei schon vollständigem Trio; das Wort verlangt nur ein Übergang, der
     * das Trio vervollständigt. Die Reaktion prüft nur das Vervollständigen (P-02): ein alter Export oder 0 Codes
     * darf eine Schutzverschärfung bei schon vollständigem Trio nicht blockieren.
     */
    fun pruefen(s: Sammler, vorher: Set<KatalogId>, nachher: Set<KatalogId>, f: Fakten, zielmenge: Boolean) {
        if (!enthaeltTrio(nachher)) return
        val vervollstaendigt = !enthaeltTrio(vorher)
        if (!vervollstaendigt && !zielmenge) return
        var fehlt = codesFehlen(s, f)
        if (!exportFrisch(f)) {
            s.befund(Pruefcode.L1_TRIO_EXPORT_ALT, Art.VERWEIGERN, Relevanz.TRIO)
            fehlt = true
        }
        if (!fehlt && vervollstaendigt) s.befund(Pruefcode.L1_TRIO_BESTAETIGEN, Art.BESTAETIGEN, Relevanz.TRIO)
    }

    /** Kiosk-Boot: nur der Rückweg „Codes“ zählt (ein alter Export allein löst den Kiosk nicht). */
    fun boot(s: Sammler, aktiv: Set<KatalogId>, f: Fakten) {
        if (enthaeltTrio(aktiv)) codesFehlen(s, f)
    }

    private fun codesFehlen(s: Sammler, f: Fakten): Boolean = when (f.codesUebrig) {
        null -> {
            s.befund(Pruefcode.FAKTEN_UNLESBAR, Art.VERWEIGERN, Relevanz.TRIO)
            true
        }
        0 -> {
            s.befund(Pruefcode.L1_TRIO_KEINE_CODES, Art.VERWEIGERN, Relevanz.TRIO)
            true
        }
        else -> false
    }
}
