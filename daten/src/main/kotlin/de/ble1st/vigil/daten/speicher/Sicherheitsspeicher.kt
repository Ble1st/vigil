package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.sicherheit.BremsAblage
import de.ble1st.vigil.kern.sicherheit.Bremsstand
import de.ble1st.vigil.kern.sicherheit.Codesatz
import de.ble1st.vigil.kern.sicherheit.Notfallmarke
import de.ble1st.vigil.kern.sicherheit.PinAblage
import de.ble1st.vigil.kern.sicherheit.PinBremse
import de.ble1st.vigil.kern.sicherheit.PinHash
import de.ble1st.vigil.kern.sicherheit.PinStand
import de.ble1st.vigil.kern.sicherheit.Zeitpunkt
import kotlinx.serialization.Serializable
import java.io.File

/**
 * `sicherheit/pin.json`. **„Keine PIN“ und „unlesbar“ sind verschieden:** [lesen] liefert bei fehlender Datei
 * [PinStand.LEER], bei einer beschädigten Datei oder einem beschädigten Hash aber einen Fehler – sonst könnte
 * eine zerstörte Datei als „noch keine PIN“ gelten und das Setzen einer neuen PIN ohne die alte erlauben.
 * Der Verbrauch eines Codes ist ein [schreiben] des neuen [Codesatz] (erst speichern, dann freigeben).
 */
class PinSpeicher(datei: File) : PinAblage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), PinForm.serializer())

    override fun lesen(): Result<PinStand> = runCatching {
        val f = speicher.lesen() ?: return@runCatching PinStand.LEER
        val pin = f.pin?.let { checkNotNull(PinHash.lesen(it)) { "PIN-Hash beschädigt" } }
        val codes = f.codes?.let { plaetze ->
            Codesatz(plaetze.map { p -> p?.let { checkNotNull(PinHash.lesen(it)) { "Code-Hash beschädigt" } } })
        }
        // #43 Notfall-PIN (M5-D2-Befund 1): eigenes Feld; fehlt es (ältere Datei), gibt es keine Notfall-PIN.
        val notfall = f.notfall?.let { checkNotNull(PinHash.lesen(it)) { "Notfall-Hash beschädigt" } }
        PinStand(pin, codes, notfall)
    }

    override fun schreiben(stand: PinStand): Result<Unit> = speicher.schreiben(
        PinForm(stand.pin?.kodieren(), stand.codes?.plaetze?.map { it?.kodieren() }, stand.notfall?.kodieren()),
    )

    /**
     * Sicher leer: Datei fehlt oder enthält weder PIN noch Codes. Eine unlesbare Datei ist **nicht** leer (dann
     * darf z. B. kein neuer Pfeffer-Schlüssel entstehen, der die alten Hashes still entwertet).
     */
    fun leer(): Boolean = lesen().getOrNull()?.leer == true

    @Serializable
    internal data class PinForm(val pin: String? = null, val codes: List<String?>? = null, val notfall: String? = null)
}

/**
 * Stand der [PinBremse] (Plan §2.7: Fehlversuche mit Wand- und Laufuhr, `BOOT_COUNT`): `sicherheit/bremse.json`.
 * Fehlt die Datei, gibt es keine Fehlversuche. Ist sie **unlesbar**, gilt fail-closed eine volle, gedeckelte
 * Sperre ab jetzt ([PinBremse.HOECHSTE_SPERRE_MS], nie länger – keine Aussperrung).
 */
class BremseSpeicher(datei: File) : BremsAblage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), BremseForm.serializer())

    override fun lesen(jetzt: Zeitpunkt): Bremsstand = runCatching { speicher.lesen()?.alsStand() ?: Bremsstand() }
        .getOrElse { voll(jetzt) }

    override fun schreiben(stand: Bremsstand): Result<Unit> = speicher.schreiben(BremseForm.aus(stand))

    @Serializable
    internal data class BremseForm(
        val fehlversuche: Int = 0,
        val dauerMs: Long = 0,
        val bisWandMs: Long = 0,
        val beiLaufMs: Long = 0,
        val bisLaufMs: Long = 0,
        val boot: Long = -1,
    ) {
        fun alsStand() = Bremsstand(fehlversuche, dauerMs, bisWandMs, beiLaufMs, bisLaufMs, boot)

        companion object {
            fun aus(s: Bremsstand) =
                BremseForm(s.fehlversuche, s.dauerMs, s.bisWandMs, s.beiLaufMs, s.bisLaufMs, s.boot)
        }
    }

    companion object {
        /**
         * Fehlversuche, ab denen [PinBremse.sperrdauer] gedeckelt ist (4 frei + 6 Verdopplungen + 1); jeder weitere
         * Fehlversuch sperrt dann wieder höchstens [PinBremse.HOECHSTE_SPERRE_MS].
         */
        const val GEDECKELT: Int = PinBremse.FREI + 7

        fun voll(jetzt: Zeitpunkt): Bremsstand {
            val d = PinBremse.HOECHSTE_SPERRE_MS
            return Bremsstand(GEDECKELT, d, jetzt.wandMs + d, jetzt.laufMs, jetzt.laufMs + d, jetzt.boot)
        }
    }
}

/**
 * Port [Notfallmarke] (E-83): `sicherheit/notfall.json` – der `BOOT_COUNT`, in dem die Notfall-PIN eingegeben wurde.
 * Bis zu einem neuen Boot ist danach jede Eingabe „falsch“, auch nach einem Prozessneustart. Fehlt die Datei ⇒ keine
 * Marke; unlesbar ⇒ wirft (die Nachweisstelle nutzt dann nur ihren Speicherstand).
 */
class NotfallSpeicher(datei: File) : Notfallmarke {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    override fun lesen(): Long? = speicher.lesen()?.boot

    @Synchronized
    override fun schreiben(boot: Long): Result<Unit> = speicher.schreiben(Form(boot))

    @Serializable
    internal data class Form(val boot: Long)
}
