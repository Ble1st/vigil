package de.ble1st.vigil.laufzeit.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.util.Log
import de.ble1st.vigil.geraet.Installierer
import de.ble1st.vigil.kern.update.Paketstand
import de.ble1st.vigil.kern.update.Sitzungsstatus
import de.ble1st.vigil.laufzeit.LaufzeitWirt

/**
 * **Ergebnis-Empfänger des Selbstupdates** (#63, Warden `receiver/SelfUpdateResultReceiver.kt`). Nicht exportiert:
 * das Ergebnis kommt über den expliziten, eigenen PendingIntent ([ruecksender]) vom Installer. Er **reiht nur ein**:
 * Ergebnis lesen (`Installierer.ergebnis`), bei `STATUS_PENDING_USER_ACTION` die Session verwerfen (nie den
 * Bestätigungs-Intent starten – als Device Owner nicht vorgesehen), alles Weitere (Protokoll SICHERHEIT, Mitteilung,
 * Wächter `SELBSTUPDATE`) auf dem Strang in `:app/Updatedienst`. Nach einem Erfolg läuft das im **neuen** Prozess.
 */
class SelbstupdateEmpfaenger : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ergebnis = Installierer.ergebnis(intent.extras)
        if (ergebnis.status == Sitzungsstatus.NUTZERAKTION_VERLANGT) {
            Installierer.verwerfen(context.applicationContext, ergebnis.sessionId)
        }
        Log.i(TAG, "Selbstupdate-Ergebnis Session ${ergebnis.sessionId}: ${ergebnis.status}")
        val wirt = context.applicationContext as? LaufzeitWirt ?: return
        val ende = goAsync()
        wirt.strang.einreihen {
            runCatching { wirt.laufzeit.ablaeufe.selbstupdate?.invoke(ergebnis)?.let { Log.i(TAG, it) } }
                .onFailure { Log.e(TAG, "Selbstupdate-Ergebnis: ${it.javaClass.simpleName}") }
            ende.finish()
        }
    }

    companion object {
        private const val TAG = "VigilUpdate"

        /**
         * Der Rücksender für `Session.commit`: explizit an diesen Empfänger, veränderlich (der Installer trägt
         * `EXTRA_STATUS` & Co. ein), je Session ein eigener Request-Code.
         */
        fun ruecksender(context: Context, sessionId: Int, ziel: Paketstand): IntentSender {
            val app = context.applicationContext
            val antwort = Intent(app, SelbstupdateEmpfaenger::class.java)
                .setPackage(app.packageName)
                .putExtra(Installierer.EXTRA_ZIEL_VC, ziel.versionCode)
                .putExtra(Installierer.EXTRA_ZIEL_NAME, ziel.versionName)
            return PendingIntent.getBroadcast(
                app,
                sessionId,
                antwort,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            ).intentSender
        }
    }
}
