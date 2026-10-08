package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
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
 * **Boot-Spur-Marke** (Plan §5.2 #35, Boot-Abgleich #49): der zuletzt gesehene Neustartzähler (`BOOT_COUNT`) mit
 * Wand- und Laufuhr und Anlass (Neustart/Update), in `waechter/bootspur.json`. Bewertet wird sie erst in M5
 * (Boot-Spur-Bewerter: abgesicherter Modus, unerwarteter Neustart); jetzt wird sie nur bei jedem Boot geschrieben.
 */
class Bootspur(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Marke.serializer())

    /** Die letzte Marke oder `null` (noch keine, oder unlesbar). */
    fun lesen(): Marke? = runCatching { speicher.lesen() }.getOrNull()

    /** Neue Marke; die vorige bleibt als [Marke.vorherBoot] stehen (für den Übergang). */
    @Synchronized
    fun merken(boot: Long, wandMs: Long, laufMs: Long, anlass: String): Result<Marke> = runCatching {
        val neu = Marke(boot, wandMs, laufMs, anlass, vorherBoot = lesen()?.boot)
        speicher.schreiben(neu).getOrThrow()
        neu
    }

    @Serializable
    data class Marke(
        val boot: Long,
        val wandMs: Long,
        val laufMs: Long,
        val anlass: String,
        val vorherBoot: Long? = null,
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
