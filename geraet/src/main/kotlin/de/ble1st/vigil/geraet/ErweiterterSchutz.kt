package de.ble1st.vigil.geraet

import android.annotation.SuppressLint
import android.content.Context
import android.security.advancedprotection.AdvancedProtectionManager
import de.ble1st.vigil.kern.betrieb.ErweiterterSchutz
import java.util.concurrent.Executor

/**
 * Androids **Erweiterter Schutz** (Advanced Protection, ab Android 16, Plan §4.7): Vigil **liest nur** – es gibt
 * keinen Setter (der Modus gehört dem Nutzer, Warden zeigt ihn ebenso nur an). Die API-36-Weiche steckt in
 * [AndroidDpmZugriff] (die eine SDK-Weiche von Vigil); unter Android 15 gilt [OHNE].
 */
interface ErweiterterSchutzLeser {
    /** Aktueller Zustand; nie eine Ausnahme. */
    fun zustand(): ErweiterterSchutz

    /** Meldet jede Änderung (System-Callback); `close()` meldet ab. Ohne Android 16 geschieht nichts. */
    fun beobachten(beiAenderung: (ErweiterterSchutz) -> Unit): AutoCloseable

    companion object {
        /** Android 15: der Modus existiert nicht. */
        val OHNE: ErweiterterSchutzLeser = object : ErweiterterSchutzLeser {
            override fun zustand(): ErweiterterSchutz = ErweiterterSchutz.NICHT_VERFUEGBAR

            override fun beobachten(beiAenderung: (ErweiterterSchutz) -> Unit): AutoCloseable = AutoCloseable { }
        }
    }
}

/**
 * Hält den letzten Zustand: liest einmal beim Anlegen, folgt danach dem Callback. [beiWechsel] nur bei einer echten
 * Änderung (alt ≠ neu). Für Startseite/Info ohne erneuten Binder-Aufruf.
 */
class ErweiterterSchutzStand(
    private val leser: ErweiterterSchutzLeser,
    private val beiWechsel: (alt: ErweiterterSchutz, neu: ErweiterterSchutz) -> Unit = { _, _ -> },
) : AutoCloseable {
    @Volatile
    var aktuell: ErweiterterSchutz = leser.zustand()
        private set

    private val abo: AutoCloseable = leser.beobachten { neu ->
        val alt = aktuell
        aktuell = neu
        if (alt != neu) beiWechsel(alt, neu)
    }

    override fun close() = abo.close()
}

/**
 * Android 16+: `AdvancedProtectionManager.isAdvancedProtectionEnabled` (Berechtigung
 * `QUERY_ADVANCED_PROTECTION_MODE`) und `registerAdvancedProtectionCallback`. Fehlt der Dienst ⇒ NICHT_VERFUEGBAR,
 * scheitert der Aufruf ⇒ UNLESBAR.
 */
@SuppressLint("NewApi") // nur in der einen SDK-Weiche von AndroidDpmZugriff gebaut
internal class ErweiterterSchutzAb36(context: Context) : ErweiterterSchutzLeser {
    private val dienst: AdvancedProtectionManager? =
        runCatching { context.applicationContext.getSystemService(AdvancedProtectionManager::class.java) }.getOrNull()

    override fun zustand(): ErweiterterSchutz {
        val d = dienst ?: return ErweiterterSchutz.NICHT_VERFUEGBAR
        return runCatching { ErweiterterSchutz.von(d.isAdvancedProtectionEnabled) }
            .getOrDefault(ErweiterterSchutz.UNLESBAR)
    }

    override fun beobachten(beiAenderung: (ErweiterterSchutz) -> Unit): AutoCloseable {
        val d = dienst ?: return AutoCloseable { }
        val rueckruf = AdvancedProtectionManager.Callback { an -> beiAenderung(ErweiterterSchutz.von(an)) }
        val direkt = Executor { it.run() }
        val angemeldet = runCatching { d.registerAdvancedProtectionCallback(direkt, rueckruf) }.isSuccess
        return AutoCloseable {
            if (angemeldet) runCatching { d.unregisterAdvancedProtectionCallback(rueckruf) }
        }
    }
}
