package de.ble1st.vigil.waechter

import android.app.KeyguardManager
import android.content.Context
import android.telephony.TelephonyManager
import de.ble1st.vigil.kern.waechter.Rufabo
import de.ble1st.vigil.kern.waechter.Rufumleitungslage
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **F-Rufumleitung (1.1.0): Leser des Rufumleitungs-Wächters** – nur lesend. Die Indikatoren je SIM-Abo kommen aus
 * dem Rückruf-Speicher in `:laufzeit` ([abos], `Rufumleitungswache`:
 * `TelephonyCallback.CallForwardingIndicatorListener` je aktiver Subscription); dazu je Slot, ob die SIM bereit ist
 * (`getSimState(slot)`, ohne Recht), und ob das Gerät gesperrt ist (`KeyguardManager.isKeyguardLocked`).
 *
 * **Recht:** die Rückrufe und die Liste der Abos verlangen `READ_PHONE_STATE` (Vigil gewährt es sich als Device
 * Owner selbst, `geraet/Selbstgewaehrung.telefonie`). Fehlt es, liefert [abos] `null` ⇒ `null` ⇒ **Ausfall**, nie
 * „keine Umleitung“. Ohne Telefonie (Tablet) ⇒ keine Abos (der Wächter ruht).
 */
class RufumleitungLeser(context: Context, private val abos: () -> List<Rufabo>?) : WaechterLeser<Rufumleitungslage> {
    private val app: Context = context.applicationContext

    override fun lesen(): Rufumleitungslage? {
        val liste = abos() ?: return null
        val telefon = app.getSystemService(TelephonyManager::class.java)
        val mitSim = liste.map { a ->
            val bereit = runCatching { telefon?.getSimState(a.slot) == TelephonyManager.SIM_STATE_READY }.getOrNull()
            a.copy(bereit = bereit)
        }
        val gesperrt = runCatching { app.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked }.getOrNull()
        return Rufumleitungslage(mitSim, gesperrt)
    }
}
