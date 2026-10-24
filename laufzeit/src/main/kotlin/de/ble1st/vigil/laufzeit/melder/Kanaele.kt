package de.ble1st.vigil.laufzeit.melder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.laufzeit.R

/**
 * **Die drei Kanäle** (E-59, Plan §6.4 Regel 3 – `NotificationChannel(` nur hier): `gefahr` (hoch, Ton, Sperrbildschirm
 * nur Titel), `warnungen` (Standard), `bericht` (niedrig). Kein vierter Kanal (kein Vordergrunddienst, E-4).
 * [anlegen] ist idempotent (Android behält Nutzereinstellungen eines vorhandenen Kanals); nach einem Sprachwechsel
 * ruft die Anwendung es erneut (`onConfigurationChanged`), damit Name und Beschreibung der Sprache folgen.
 */
object Kanaele {
    fun anlegen(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        // D-1: Name und Beschreibung in der App-Sprache; ein erneutes Anlegen benennt vorhandene Kanäle um.
        val k = Sprachkontext.fuer(context)
        nm.createNotificationChannels(Meldekanal.entries.map { kanal(k, it) })
    }

    private fun kanal(context: Context, k: Meldekanal): NotificationChannel {
        val (name, text) = when (k) {
            Meldekanal.GEFAHR -> R.string.kanal_gefahr to R.string.kanal_gefahr_text
            Meldekanal.WARNUNGEN -> R.string.kanal_warnungen to R.string.kanal_warnungen_text
            Meldekanal.BERICHT -> R.string.kanal_bericht to R.string.kanal_bericht_text
        }
        return NotificationChannel(k.id, context.getString(name), wichtigkeit(k)).apply {
            description = context.getString(text)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
    }

    /** Wichtigkeit je Kanal (E-59): hoch mit Ton, Standard, niedrig. */
    fun wichtigkeit(k: Meldekanal): Int = when (k) {
        Meldekanal.GEFAHR -> NotificationManager.IMPORTANCE_HIGH
        Meldekanal.WARNUNGEN -> NotificationManager.IMPORTANCE_DEFAULT
        Meldekanal.BERICHT -> NotificationManager.IMPORTANCE_LOW
    }
}
