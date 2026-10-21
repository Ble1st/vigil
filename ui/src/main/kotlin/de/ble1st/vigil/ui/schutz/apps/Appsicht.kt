package de.ble1st.vigil.ui.schutz.apps

import de.ble1st.vigil.kern.waechter.Appsicht
import de.ble1st.vigil.ui.schutz.Appzeile

/** Die Sicht des Registers (`kern/waechter/Appregister`) auf eine Zeile der Apps-Seite. */
fun Appzeile.alsSicht(): Appsicht = Appsicht(
    paket = paket,
    pausiertSoll = vonVigilPausiert,
    pausiertIst = pausiert,
    freigegeben = freigegeben,
    vertraut = vertraut,
    angefordert = angefordert,
    gewaehrt = gewaehrt,
    entzogen = entzogen,
    geschuetzt = geschuetzt,
    mobildatenSoll = mobildatenGesperrt,
    mobildatenIst = mobildatenIst,
    browserSoll = browserGehaertet,
    browserIst = browserIst,
    system = system,
    zurueckgegeben = zurueckgegeben,
)
