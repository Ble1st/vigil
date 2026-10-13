package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.HERKUNFT
import de.ble1st.vigil.kern.ereignis.TAG
import de.ble1st.vigil.kern.ereignis.TEXT

/**
 * Port: die gesicherten Sicherheitsprotokoll-Einträge (`:daten/SicherheitsprotokollSpeicher`, Warden
 * `SecurityLogStore`): `retrieveSecurityLogs` ist ein Drain-Puffer, deshalb wird alles Abgeholte gesichert.
 */
interface Sicherheitslogablage {
    /** Hängt [neu] an (die ältesten fallen über der Höchstzahl weg); Ergebnis: Zahl der gesicherten Einträge. */
    fun anhaengen(neu: List<Sicherheitslogeintrag>, wandMs: Long): Result<Int>

    /** Schlüssel aller gesicherten Einträge (Vor-Neustart-Abgleich: schon vor dem Neustart Geholtes zählt nicht). */
    fun schluessel(): Set<String>

    /** Merker der Einmal-Alarme ([Sicherheitsalarm.einmalig]). */
    fun bekannt(): Set<String>

    fun bekanntSetzen(bekannt: Set<String>): Result<Unit>
}

/**
 * Was der Sicherheitsprotokoll-Wächter außer Ablage und Umgebung braucht.
 *
 * @property holen `retrieveSecurityLogs` über `:geraet` (`null` = Android liefert nichts: aus oder Ratenbegrenzung).
 * @property imSoll `security_logging` steht im Soll – sonst ist der Wächter nur Zustand „aus“.
 * @property caPruefen stößt den Nutzer-CA-Wächter an (`TAG_CERT_AUTHORITY_INSTALLED`, zweiter Auslöser von #8).
 * @property richtlinie E-71: Restriktionsschlüssel → „Klartextname (Katalog-ID)“, `null` = keine Vigil-Richtlinie.
 */
class Sicherheitslogquellen(
    val holen: () -> List<Sicherheitslogeintrag>?,
    val eigenesPaket: String,
    val boot: () -> Long,
    val imSoll: () -> Boolean,
    val lage: (String) -> RestriktionLage? = { null },
    val caPruefen: () -> Unit = {},
    val richtlinie: (String) -> String? = { null },
)

/**
 * **Sicherheitsprotokoll-Wächter #9/#10** (Warden `SecurityLogAlarm`, `SecurityLogStore`): holt neue Einträge
 * (`onSecurityLogsAvailable`, 6-h-Lauf), sichert sie und bewertet sie mit der Tag → Stufe-Tabelle
 * ([SicherheitslogBewerter]) zu Ereignissen `SICHERHEITSPROTOKOLL` mit der Stufe aus der Tabelle; der
 * Boot-Prüfzustand wird ein **Zustand** (kein Ausfall, kein Ereignis). Die Vor-Neustart-Einträge aus dem
 * Boot-Abgleich laufen durch dieselbe Tabelle ([vorNeustart], Herkunft „vor Neustart“), ohne das schon vor dem
 * Neustart Geholte. Ohne `security_logging` im Soll: nur Zustand „aus“ (einmal), kein Ausfall.
 */
class Sicherheitslogwaechter(
    private val q: Sicherheitslogquellen,
    private val ablage: Sicherheitslogablage,
    private val u: Waechterumgebung,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.SICHERHEITSPROTOKOLL

    override fun laufen(): Laufbericht {
        // W-07: ein Lesefehler beim Soll ist nicht „aus (nicht im Soll)“ – Ausfall statt stillem Erfolg.
        val an = runCatching(q.imSoll).getOrNull() ?: return u.ausfall(waechter, "Soll nicht lesbar")
        merkenEinmal(if (an) null else AUS, AUS_TEXT)
        val roh = if (an) runCatching(q.holen) else Result.success(null)
        val fehler = roh.exceptionOrNull()
        val eintraege = roh.getOrNull()
        return when {
            fehler != null -> u.ausfall(waechter, "Abruf gescheitert: ${fehler.javaClass.simpleName}")
            eintraege != null -> auswerten(eintraege, LAUFEND)
            else -> {
                u.gesundheit.erfolg(waechter)
                Laufbericht(waechter, if (an) "nichts abrufbar (Ratenbegrenzung oder leer)" else "aus (nicht im Soll)")
            }
        }
    }

    /** #10: Einträge von vor dem Neustart (Boot-Abgleich) – nur die noch nicht gesicherten. */
    fun vorNeustart(eintraege: List<Sicherheitslogeintrag>): Laufbericht {
        val schon = runCatching { ablage.schluessel() }.getOrDefault(emptySet())
        return auswerten(eintraege.filter { it.schluessel !in schon }, VOR_NEUSTART)
    }

    /**
     * Sichern, bewerten, melden (auf dem Strang). Öffentlich für den Debug-Befehl `seclog_test` (synthetischer
     * Eintrag mit [herkunft] „Debug-Test“).
     */
    fun auswerten(eintraege: List<Sicherheitslogeintrag>, herkunft: String): Laufbericht =
        if (eintraege.isEmpty()) {
            u.gesundheit.erfolg(waechter)
            Laufbericht(waechter, "$herkunft: nichts Neues")
        } else {
            bewerten(eintraege, herkunft)
        }

    private fun bewerten(eintraege: List<Sicherheitslogeintrag>, herkunft: String): Laufbericht {
        val gesichert = ablage.anhaengen(eintraege, u.uhr.wandMs())
        val bootId = runCatching(q.boot).getOrDefault(-1L)
        val boot = (if (herkunft == VOR_NEUSTART) "vor:" else "") + bootId
        val bekannt = runCatching { ablage.bekannt() }.getOrDefault(emptySet())
        val alarme = SicherheitslogBewerter.alarme(eintraege, q.eigenesPaket, bekannt, boot, q.lage, q.richtlinie)
        // E-72 (M4-D3-Befund 5): ein Einmal-Schlüssel gilt erst als verbraucht, wenn die Pipeline das Ereignis nicht
        // entprellt hat – sonst meldet der nächste Lauf es noch einmal.
        val neuBekannt = alarme.filter { a -> melden(a, herkunft) }.mapNotNull { it.einmalig }
        // Bugfind N6: Retention mit dem echten Boot (als Schlüssel-String) – sonst verwirft der „vor:“-Lauf
        // die Schlüssel des aktuellen Boots und meldet adb-Alarme nach einem ausgebliebenen Neustart doppelt.
        if (neuBekannt.isNotEmpty()) {
            ablage.bekanntSetzen(SicherheitslogBewerter.behalten(bekannt, bootId.toString()) + neuBekannt)
        }
        if (alarme.any { it.tag == Sicherheitstag.CERT_AUTHORITY_INSTALLED.nummer }) runCatching(q.caPruefen)
        if (gesichert.isFailure) return u.ausfall(waechter, "Sicherheitsprotokoll nicht speicherbar")
        u.gesundheit.erfolg(waechter)
        val ereignisse = alarme.count { !it.zustand }
        return Laufbericht(waechter, "$herkunft: ${eintraege.size} Einträge, $ereignisse Alarme", ereignisse)
    }

    /** Meldet [a]; `true` = angekommen (Zustandszeile oder nicht entprelltes Ereignis, E-72). */
    private fun melden(a: Sicherheitsalarm, herkunft: String): Boolean {
        if (a.zustand) {
            u.zustand(waechter, "${a.text} (${Sicherheitstag.titel(a.tag)}, $herkunft)")
            return true
        }
        val nutzlast = mapOf(TAG to Sicherheitstag.name(a.tag), TEXT to a.text, HERKUNFT to herkunft) +
            listOfNotNull(a.detail?.let { DETAIL to it })
        val art = Ereignisart.SICHERHEITSPROTOKOLL
        return u.durch(Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, a.stufe))
    }

    /** Zustandszeile nur bei Wechsel des Merkmals (Gesundheit „gemeldet“), etwa „aus“ einmal statt je Takt. */
    private fun merkenEinmal(merkmal: String?, text: String) {
        if (runCatching { u.gesundheit.gemeldet(waechter) }.getOrNull() == merkmal) return
        // Bugfind N14: Schreibfehler nicht in den Wächterlauf werfen (sonst crash statt Befund).
        runCatching { u.gesundheit.gemeldetSetzen(waechter, merkmal) }
        if (merkmal != null) u.zustand(waechter, text)
    }

    companion object {
        const val LAUFEND: String = "laufend"
        const val VOR_NEUSTART: String = "vor Neustart"
        private const val AUS = "aus"
        private const val AUS_TEXT = "Sicherheitsprotokoll aus („security_logging“ nicht im Soll) – keine Auswertung"
    }
}
