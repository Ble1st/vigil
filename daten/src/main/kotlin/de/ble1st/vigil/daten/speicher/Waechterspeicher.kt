package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.waechter.Bootspurablage
import de.ble1st.vigil.kern.waechter.Bootspurstand
import de.ble1st.vigil.kern.waechter.Fehlversuchsablage
import de.ble1st.vigil.kern.waechter.Fehlversuchsstand
import de.ble1st.vigil.kern.waechter.Gesundheitsablage
import de.ble1st.vigil.kern.waechter.Gesundheitseintrag
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [Gesundheitsablage] (Plan §2.7 „Wächter-Grundlinien, Gesundheit“, §5.1 #23): `waechter/gesundheit.json`,
 * atomar mit `fsync`. Fehlt die Datei, ist der Stand leer; unlesbar ⇒ wirft (`Gesundheit` zählt das als leer).
 */
class GesundheitSpeicher(datei: File) : Gesundheitsablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    override fun lesen(): Gesundheitsstand =
        Gesundheitsstand(speicher.lesen()?.je.orEmpty().mapValues { it.value.alsEintrag() })

    @Synchronized
    override fun schreiben(stand: Gesundheitsstand): Result<Unit> =
        speicher.schreiben(Form(stand.je.toSortedMap().mapValues { EintragForm.aus(it.value) }))

    @Serializable
    internal data class EintragForm(
        val letzterLaufWandMs: Long? = null,
        val letzterErfolgWandMs: Long? = null,
        val ausfall: String? = null,
        val ausfallSeitWandMs: Long? = null,
        val gemeldet: String? = null,
    ) {
        fun alsEintrag() =
            Gesundheitseintrag(letzterLaufWandMs, letzterErfolgWandMs, ausfall, ausfallSeitWandMs, gemeldet)

        companion object {
            fun aus(e: Gesundheitseintrag) =
                EintragForm(e.letzterLaufWandMs, e.letzterErfolgWandMs, e.ausfall, e.ausfallSeitWandMs, e.gemeldet)
        }
    }

    @Serializable
    internal data class Form(val je: Map<String, EintragForm> = emptyMap())
}

/**
 * **Boot-Spur** (Plan §5.2 #35–#37, Port [Bootspurablage]) in `waechter/bootspur.json`: der zuletzt **bewertete**
 * Neustartzähler (`BOOT_COUNT`, Feld `boot` wie bisher – die Marke aus M4 ist die Grundlinie), die Shutdown-Marke
 * (`ACTION_SHUTDOWN`), der Boot mit gemeldetem abgesichertem Modus und die Zeiten der unerwarteten Neustarts (24 h).
 * Fehlt die Datei ⇒ `null`; unlesbar ⇒ [lesen] wirft (Ausfall des Wächters).
 */
class Bootspur(datei: File) : Bootspurablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Marke.serializer())

    override fun lesen(): Bootspurstand? = speicher.lesen()?.let {
        Bootspurstand(it.boot, it.sauberBoot, it.sicherGemeldetBoot, it.unerwartet)
    }

    @Synchronized
    override fun schreiben(s: Bootspurstand): Result<Unit> {
        val alt = runCatching { speicher.lesen() }.getOrNull()
        val neu = Marke(
            boot = s.gesehen ?: -1L,
            wandMs = System.currentTimeMillis(),
            laufMs = android.os.SystemClock.elapsedRealtime(),
            anlass = alt?.anlass ?: "Boot-Spur",
            vorherBoot = if (alt != null && alt.boot != s.gesehen) alt.boot else alt?.vorherBoot,
            sauberBoot = s.sauber,
            sicherGemeldetBoot = s.sicherGemeldet,
            unerwartet = s.unerwartet,
        )
        return speicher.schreiben(neu)
    }

    @Serializable
    data class Marke(
        val boot: Long,
        val wandMs: Long,
        val laufMs: Long,
        val anlass: String,
        val vorherBoot: Long? = null,
        val sauberBoot: Long? = null,
        val sicherGemeldetBoot: Long? = null,
        val unerwartet: List<Long> = emptyList(),
    )
}

/**
 * **Vor-Neustart-Sicherheitsprotokoll** (Plan §5.1 #10, Warden `SecurityLogStore.capturePreRebootLogs`): die Einträge,
 * die Android beim Boot über `retrievePreRebootSecurityLogs` herausgibt, als JSON-Zeilen in
 * `waechter/sicherheit_vor_neustart.json` (ersetzt je Boot, höchstens [HOECHSTENS] Einträge, die neuesten zuerst
 * behalten). Ausgewertet wird ab M4 Dl. 2 (Sicherheitsprotokoll-Bewerter).
 */
class VorNeustartProtokoll(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    fun lesen(): List<Eintrag> = runCatching { speicher.lesen()?.eintraege.orEmpty() }.getOrDefault(emptyList())

    @Synchronized
    fun ersetzen(eintraege: List<Eintrag>, wandMs: Long): Result<Int> = runCatching {
        val behalten = eintraege.sortedByDescending { it.zeitNs }.take(HOECHSTENS)
        speicher.schreiben(Form(wandMs, behalten)).getOrThrow()
        behalten.size
    }

    /** Ein Sicherheitsprotokoll-Eintrag ohne Auswertung: Kennung, Tag, Zeit, Stufe, Daten als Text. */
    @Serializable
    data class Eintrag(val id: Long, val tag: Int, val zeitNs: Long, val stufe: Int, val daten: String)

    @Serializable
    internal data class Form(val geholtWandMs: Long = 0, val eintraege: List<Eintrag> = emptyList())

    companion object {
        const val HOECHSTENS: Int = 2_000
    }
}

/**
 * **Fehlversuchs-Zähler** #32 (`waechter/fehlversuche.json`, Port [Fehlversuchsablage]): Fehlversuche in Folge an der
 * Displaysperre, bootübergreifend (ein Neustart setzt ihn nicht zurück – nur eine erfolgreiche Entsperrung). Fehlt die
 * Datei, gibt es keine Fehlversuche; ist sie unlesbar, wirft [lesen] (der Wächter zählt dann ab der Schwelle weiter).
 */
class FehlversuchSpeicher(datei: File) : Fehlversuchsablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    override fun lesen(): Fehlversuchsstand =
        speicher.lesen()?.let { Fehlversuchsstand(it.anzahl, it.ersterWandMs, it.schwelleGemeldet) }
            ?: Fehlversuchsstand()

    @Synchronized
    override fun schreiben(s: Fehlversuchsstand): Result<Unit> =
        speicher.schreiben(Form(s.anzahl, s.ersterWandMs, s.schwelleGemeldet))

    @Serializable
    internal data class Form(val anzahl: Int = 0, val ersterWandMs: Long? = null, val schwelleGemeldet: Boolean = false)
}
