package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L3 Kritische Pakete (Warden `l03_pakete.rs`): Vigil, Telefon, Einstellungen, Systemoberfläche,
 * Startbildschirm, Tastatur, Paketinstaller sowie die installierten Notfall-, SOS- und Update-Pakete dürfen
 * nie pausiert oder versteckt werden – der Notruf bleibt immer erreichbar (Plan §4.5).
 */
internal object L03Pakete {
    /**
     * Feste System-Pakete (AOSP-Namen). C-08/P-14: außer Einstellungen und Systemoberfläche auch die Telefonie- und
     * Notfall-Basis – Telefon-Dienst (`phone`), Telecom (`server.telecom`), Telefonie-Provider und die Play-Dienste
     * (Standort-/Notruf-Ortung ELS, Push, FRP). Pausieren oder Rechte-Entzug träfe sonst den Notruf. Dieselben
     * Namen schützt Android teils selbst; eine rollenbasierte Auflösung (`RoleManager`) wäre robuster, ist aber
     * eine Geräteabfrage (Port) und hier bewusst nicht gebaut.
     *
     * B-3 (Emulatortest Runde 2): zusätzlich `com.android.shell` – das Paket hinter `adb shell`/`adb install`.
     * Android lehnt das Pausieren **nicht** ab; pausiert, wären adb-Shell und Fehlerberichte lahmgelegt und der
     * Entwickler (bzw. der Notausgang über adb) ausgesperrt. Die Warden-Testvektoren (`vektoren/l3_l4.json`) enthalten
     * das Paket nicht, die Erweiterung bricht sie also nicht (wie die Telefonie-Pakete aus C-08 eine Vigil-Ergänzung).
     */
    val SYSTEM_PAKETE: Set<String> = setOf(
        "com.android.settings",
        "com.android.systemui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.providers.telephony",
        "com.google.android.gms",
        "com.android.shell",
    )

    /** Die kritischen Pakete; `null`, wenn ein nötiger Fakt fehlt (auch `notfallPakete`). */
    fun kritische(f: Fakten): Set<String>? {
        val einzeln = listOf(f.launcher, f.dialer, f.aktiveIme, f.installer)
        val notfall = f.notfallPakete
        if (einzeln.any { it == null } || notfall == null) return null
        return SYSTEM_PAKETE + f.eigenesPaket + einzeln.filterNotNull() + notfall
    }

    fun pakete(s: Sammler, p: Anfrage.PaketeSperren, f: Fakten) {
        if (p.pakete.isEmpty()) return
        val kritisch = kritische(f)
        if (kritisch == null) {
            s.befund(Pruefcode.FAKTEN_UNLESBAR, Art.VERWEIGERN)
            return
        }
        val getroffen = p.pakete.intersect(kritisch)
        if (getroffen.isNotEmpty()) s.befundPakete(Pruefcode.L3_KRITISCHES_PAKET, Art.VERWEIGERN, getroffen)
    }

    /** Zero-Trust pausiert Neuinstallationen; ohne lesbaren Launcher, Dialer und Tastatur nicht beurteilbar. */
    fun richtlinie(s: Sammler, neu: Set<KatalogId>, f: Fakten) {
        val unlesbar = f.launcher == null || f.dialer == null || f.aktiveIme == null
        if (Relevanz.ZERO_TRUST in neu && unlesbar) {
            s.befund(Pruefcode.FAKTEN_UNLESBAR, Art.VERWEIGERN, listOf(Relevanz.ZERO_TRUST))
        }
    }
}
