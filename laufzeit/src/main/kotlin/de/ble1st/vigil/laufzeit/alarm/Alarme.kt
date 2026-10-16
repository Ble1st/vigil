package de.ble1st.vigil.laufzeit.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Eingang
import de.ble1st.vigil.laufzeit.LaufzeitWirt
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Die Alarm-Hülle als Port (Tests ersetzen sie; Implementierung [Alarme]). */
interface Alarmplaner {
    /** Plant [art] auf [zeitpunktMs] (Uhr der Art); ersetzt einen bestehenden derselben Art. */
    fun planen(art: Alarmart, zeitpunktMs: Long): Result<Unit>

    fun loeschen(art: Alarmart): Result<Unit>

    /** `PendingIntent` beim System hinterlegt (`FLAG_NO_CREATE`, Warden `AlarmSelfHealJob`). */
    fun geplant(art: Alarmart): Boolean
}

/**
 * **Die fünf Alarme** (Plan §2.8, E-85; Inventur #30/#31/#41/#38/#39): einzige Stelle mit `AlarmManager`
 * (Konsist). Inexakt mit `setAndAllowWhileIdle` (kein `SCHEDULE_EXACT_ALARM`): `ELAPSED_REALTIME_WAKEUP` für Fristen,
 * `RTC_WAKEUP` für die Uhrzeit des täglichen Neustarts. Je Alarm ein eigener `PendingIntent` (eigene Aktion und
 * `requestCode`) an den nicht exportierten [AlarmEmpfaenger]; [geplant] prüft ihn mit `FLAG_NO_CREATE`
 * (Termin-Selbstheilung #50). Seit M5 Dl. 3 sind Funk-Auto-Aus und SIM-Frist gebaut, seit Dl. 4 die Offline-Prüfung.
 */
class Alarme(context: Context) : Alarmplaner {
    private val app: Context = context.applicationContext

    override fun planen(art: Alarmart, zeitpunktMs: Long): Result<Unit> = runCatching {
        val am = checkNotNull(app.getSystemService(AlarmManager::class.java)) { "Weckdienst nicht erreichbar" }
        val typ = if (art.wanduhr) AlarmManager.RTC_WAKEUP else AlarmManager.ELAPSED_REALTIME_WAKEUP
        am.setAndAllowWhileIdle(typ, zeitpunktMs, checkNotNull(pending(art, PendingIntent.FLAG_UPDATE_CURRENT)))
    }

    override fun loeschen(art: Alarmart): Result<Unit> = runCatching {
        pending(art, PendingIntent.FLAG_NO_CREATE)?.let { pi ->
            app.getSystemService(AlarmManager::class.java)?.cancel(pi)
            pi.cancel()
        }
    }

    override fun geplant(art: Alarmart): Boolean =
        runCatching { pending(art, PendingIntent.FLAG_NO_CREATE) != null }.getOrDefault(false)

    private fun pending(art: Alarmart, flag: Int): PendingIntent? = PendingIntent.getBroadcast(
        app,
        art.code,
        Intent(app, AlarmEmpfaenger::class.java).setAction(AKTION + art.name),
        flag or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val AKTION: String = "de.ble1st.vigil.alarm."

        /** Alarm-Art aus der Aktion des Empfängers; `null` = nicht unserer. */
        fun art(intent: Intent): Alarmart? = intent.action?.removePrefix(AKTION)
            ?.let { n -> Alarmart.entries.firstOrNull { it.name == n } }

        /**
         * Nächster Termin „täglich um [minute]“ nach [nachWandMs] in Ortszeit (Sommerzeit über `ZoneId`). Ein
         * nicht exakter Alarm kommt laut AOSP höchstens etwa eine Stunde später [Wissen]; „ab HH:MM“.
         */
        fun naechsterTermin(minute: Int, nachWandMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
            val jetzt = Instant.ofEpochMilli(nachWandMs).atZone(zone)
            val zeit = LocalTime.of(minute / MINUTEN_JE_STUNDE, minute % MINUTEN_JE_STUNDE)
            var t = jetzt.toLocalDate().atTime(zeit).atZone(zone)
            if (!t.isAfter(jetzt)) t = jetzt.toLocalDate().plusDays(1).atTime(zeit).atZone(zone)
            return t.toInstant().toEpochMilli()
        }

        private const val MINUTEN_JE_STUNDE = 60
    }
}

/**
 * Empfänger der fünf Alarme (Manifest `:laufzeit`, **nicht exportiert** – nur der eigene `PendingIntent` erreicht
 * ihn). Reiht nur ein (Plan §2.8): der Automat entscheidet auf dem Strang.
 */
class AlarmEmpfaenger : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val art = Alarme.art(intent) ?: return
        // Leihnutzer (Nebennutzer): kein Betrieb, der Alarm verfällt.
        val wirt = (context.applicationContext as? LaufzeitWirt)?.takeIf { it.betrieb } ?: return
        Log.i(TAG, "Alarm ${art.name}")
        val ende = goAsync()
        wirt.strang.einreihen {
            runCatching { wirt.laufzeit.ablaeufe.automatik?.verarbeiten(Eingang.Alarm(art)) }
                .onFailure { Log.e(TAG, "Alarm ${art.name}: ${it.javaClass.simpleName}") }
            ende.finish()
        }
    }

    private companion object {
        const val TAG = "VigilAutomatik"
    }
}
