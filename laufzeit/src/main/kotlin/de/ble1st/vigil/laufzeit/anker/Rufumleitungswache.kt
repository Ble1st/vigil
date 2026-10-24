package de.ble1st.vigil.laufzeit.anker

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import de.ble1st.vigil.kern.waechter.Rufabo
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * **F-Rufumleitung (1.1.0): der Rufumleitungs-Indikator je SIM-Abo.** Meldet sich mit
 * `TelephonyCallback.CallForwardingIndicatorListener` (API 31) bei **jeder** aktiven Subscription an (Dual-SIM, eSIM;
 * `TelephonyManager.createForSubscriptionId`) und bei einer Änderung der Abos neu
 * (`SubscriptionManager.OnSubscriptionsChangedListener`). Android ruft sofort nach der Anmeldung mit dem aktuellen
 * Wert zurück und danach bei jeder Änderung – kein Abfragen, kein Takt (Akku/Doze: nur Rückrufe).
 *
 * Gespeichert wird nur im Speicher je Abo: Slot, an/aus, seit wann ([Rufabo]); keine Rufnummer, kein Umleitungsziel
 * (Android liefert keins). Jeder Rückruf reiht – **5 s entprellt** ([ENTPRELLUNG_MS], ein Netz meldet beim
 * Anmelden oft mehrfach) – das Signal [Signal.RUFUMLEITUNG] ein; den Vergleich mit der Grundlinie macht der Wächter
 * (`kern/waechter/RufumleitungWaechter`) auf dem Strang.
 *
 * **Lebensdauer:** die Wache gehört zu den Diensten des Prozesses; den Prozess hält der Prozessanker
 * (`VigilAdminService`, gebunden, solange Vigil Device Owner ist) am Leben. Stirbt der Prozess, meldet der nächste
 * Dienststart neu an und bekommt den aktuellen Wert sofort – die Grundlinie liegt auf der Platte, eine Umleitung in
 * der Zwischenzeit wird also beim nächsten Lauf gemeldet, keine zweimal. **Recht:** `READ_PHONE_STATE` (selbst
 * gewährt im Betriebsstart); fehlt es, bleibt die Wache abgemeldet ([abos] = `null`) und jeder Wächterlauf versucht
 * es mit [sicherstellen] erneut.
 *
 * @param signal reiht das Signal ein (`Verteiler.einreihen`); von jedem Faden.
 * @param planen führt die Aufgabe nach `ms` aus (Hauptfaden-`Handler`; das Signal geht ohnehin über den Strang).
 */
class Rufumleitungswache(
    context: Context,
    private val signal: (Systemereignis) -> Unit,
    private val planen: (ms: Long, aufgabe: () -> Unit) -> Unit,
) {
    private val app: Context = context.applicationContext
    private val werte = ConcurrentHashMap<String, Rufabo>()
    private val rueckrufe = HashMap<String, Rueckruf>()
    private var abomeldung: SubscriptionManager.OnSubscriptionsChangedListener? = null
    private val generation = AtomicLong()

    /** Angemeldet (mindestens der Abo-Beobachter)? */
    val angemeldet: Boolean @Synchronized get() = abomeldung != null

    /**
     * Anmelden, falls noch nicht geschehen und das Recht da ist; danach die Rückrufe an die aktiven Abos angleichen.
     * Auf dem Strang (Binder-Aufrufe). `false` = ohne Recht oder ohne Telefonie nicht angemeldet. Wirft nicht.
     */
    @Synchronized
    fun sicherstellen(): Boolean = runCatching {
        if (!recht()) return@runCatching false
        val sm = app.getSystemService(SubscriptionManager::class.java) ?: return@runCatching false
        if (abomeldung == null) {
            val l = object : SubscriptionManager.OnSubscriptionsChangedListener() {
                override fun onSubscriptionsChanged() = melden()
            }
            sm.addOnSubscriptionsChangedListener(Runnable::run, l)
            abomeldung = l
        }
        angleichen(sm)
        true
    }.onFailure { Log.w(TAG, "Anmelden: ${it.javaClass.simpleName}") }.getOrDefault(false)

    /**
     * Die aktiven Abos mit dem zuletzt gemeldeten Indikator; `null` = nicht lesbar (Recht fehlt, nicht angemeldet).
     * Ohne Telefonie eine leere Liste. Auf dem Strang aufrufen (meldet bei Bedarf erst an).
     */
    @Synchronized
    fun abos(): List<Rufabo>? {
        val aktiv = if (sicherstellen()) runCatching { aktiveAbos() }.getOrNull() else null
        return when {
            aktiv != null -> aktiv.map { (schluessel, slot) ->
                werte[schluessel]?.copy(slot = slot) ?: Rufabo(schluessel, slot, null, SystemClock.elapsedRealtime())
            }
            // Ohne Telefonie (Tablet) gibt es nichts zu lesen – der Wächter ruht; sonst fehlt das Recht.
            !telefonie() -> emptyList()
            else -> null
        }
    }

    /**
     * Ein Indikator-Wert (Rückruf von Android; öffentlich für den Debug-Befehl `rufumleitung_signal`): merken, seit
     * wann er gilt, und das Signal entprellt einreihen. Von jedem Faden.
     */
    fun indikator(schluessel: String, slot: Int, an: Boolean) {
        val jetzt = SystemClock.elapsedRealtime()
        werte.compute(schluessel) { _, alt ->
            if (alt != null && alt.umleitung == an) alt.copy(slot = slot) else Rufabo(schluessel, slot, an, jetzt)
        }
        melden()
    }

    /** Abmelden (Tests, Debug); die Werte bleiben stehen. */
    @Synchronized
    fun abmelden() {
        val tm = app.getSystemService(TelephonyManager::class.java)
        rueckrufe.values.forEach { r -> runCatching { tm?.unregisterTelephonyCallback(r) } }
        rueckrufe.clear()
        val sm = app.getSystemService(SubscriptionManager::class.java)
        abomeldung?.let { l -> runCatching { sm?.removeOnSubscriptionsChangedListener(l) } }
        abomeldung = null
    }

    /** Debug/Log: angemeldete Abos und Werte. */
    @Synchronized
    override fun toString(): String =
        "Rufumleitungswache(angemeldet=$angemeldet, rueckrufe=${rueckrufe.keys.sorted()}, werte=${werte.values})"

    /** Rückrufe an die aktiven Abos angleichen: neue anmelden, weggefallene abmelden. */
    @SuppressLint("MissingPermission") // READ_PHONE_STATE prüft sicherstellen() unmittelbar davor (recht())
    private fun angleichen(sm: SubscriptionManager) {
        val tm = app.getSystemService(TelephonyManager::class.java) ?: return
        val aktiv = aktiveAbos(sm).toMap()
        (rueckrufe.keys - aktiv.keys).forEach { k ->
            rueckrufe.remove(k)?.let { r -> runCatching { tm.unregisterTelephonyCallback(r) } }
            werte.remove(k)
        }
        aktiv.filterKeys { it !in rueckrufe }.forEach { (k, slot) ->
            val r = Rueckruf(k, slot)
            runCatching { tm.createForSubscriptionId(k.toInt()).registerTelephonyCallback(Runnable::run, r) }
                .onSuccess { rueckrufe[k] = r }
                .onFailure { Log.w(TAG, "Rückruf $k: ${it.javaClass.simpleName}") }
        }
    }

    /** Aktive Abos: Subscription-ID (Text) → Slot. Verlangt `READ_PHONE_STATE` (nur nach sicherstellen()). */
    @SuppressLint("MissingPermission")
    private fun aktiveAbos(
        sm: SubscriptionManager? = app.getSystemService(SubscriptionManager::class.java),
    ): List<Pair<String, Int>> = sm?.activeSubscriptionInfoList.orEmpty()
        .filter { it.simSlotIndex >= 0 }
        .map { it.subscriptionId.toString() to it.simSlotIndex }
        .sortedBy { it.second }

    /** Entprellt: das Signal erst nach [ENTPRELLUNG_MS] Ruhe (jeder neue Rückruf schiebt es hinaus). */
    private fun melden() {
        val g = generation.incrementAndGet()
        runCatching {
            planen(ENTPRELLUNG_MS) {
                val e = Systemereignis(Signal.RUFUMLEITUNG, System.currentTimeMillis(), SystemClock.elapsedRealtime())
                if (generation.get() == g) signal(e)
            }
        }
    }

    private fun recht(): Boolean =
        app.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    private fun telefonie(): Boolean = app.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    /** Ein Rückruf je Abo (Binder-Faden: nur merken und einreihen). */
    private inner class Rueckruf(private val schluessel: String, private val slot: Int) :
        TelephonyCallback(),
        TelephonyCallback.CallForwardingIndicatorListener {
        override fun onCallForwardingIndicatorChanged(cfi: Boolean) = indikator(schluessel, slot, cfi)
    }

    companion object {
        /** Ruhezeit vor dem Signal: mehrere Rückrufe beim Anmelden ergeben einen Wächterlauf. */
        const val ENTPRELLUNG_MS: Long = 5_000L
        private const val TAG = "VigilRufumleitung"
    }
}
