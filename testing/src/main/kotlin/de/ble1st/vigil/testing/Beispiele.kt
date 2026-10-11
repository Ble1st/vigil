package de.ble1st.vigil.testing

import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId

/** Feste Beispielwerte für Unit-Tests (wie die Warden-Vektoren: Core-M6 mit Gboard). */
object Beispiele {
    const val JETZT: Long = 1_800_000_000_000L
    const val TAG: Long = 24L * 60 * 60 * 1000
    const val VIGIL: String = "de.ble1st.vigil"
    const val GBOARD: String = "com.google.android.inputmethod.latin"
    const val LAUNCHER: String = "com.sec.android.app.launcher"
    const val DIALER: String = "com.samsung.android.dialer"
    const val INSTALLER: String = "com.google.android.packageinstaller"
    const val NOTFALL: String = "com.android.emergency"

    /** Gute Fakten: alle lesbar, zwei Ausstiege (PIN, Codes), frischer Export, Mobilfunkweg belegt. */
    fun fakten(katalogAktiv: Set<KatalogId> = emptySet()): Fakten = Fakten(
        katalogAktiv = katalogAktiv,
        kioskEigene = emptySet(),
        codesUebrig = 3,
        letzterExportWandMs = JETZT - TAG,
        jetztWandMs = JETZT,
        pinGesetzt = true,
        pinSpeicherLesbar = true,
        biometrieKlasse3 = false,
        displaysperre = true,
        aktiveIme = GBOARD,
        imeAllowlist = setOf(GBOARD),
        launcher = LAUNCHER,
        dialer = DIALER,
        eigenesPaket = VIGIL,
        installer = INSTALLER,
        notrufBestaetigt = false,
        apm = null,
        komplexitaetNeueSperre = true,
        notfallPakete = setOf(NOTFALL),
        systemImes = setOf(GBOARD),
        mobileDatenAn = true,
        flugmodusAn = false,
        simBereit = true,
        notfallRechteFehlen = emptySet(),
        frpKonten = 1,
        // keine Selbstupdate-Session offen (sonst verweigert L7 jede Installationssperre)
        selbstupdateOffen = false,
    )
}
