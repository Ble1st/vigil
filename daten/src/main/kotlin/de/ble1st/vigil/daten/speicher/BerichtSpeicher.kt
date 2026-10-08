package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.bericht.Berichtsform
import de.ble1st.vigil.kern.bericht.Berichtsformen
import kotlinx.serialization.Serializable
import java.io.File

/**
 * **Wochenberichte** (#54, M6 Dl. 3) in `zustand/berichte.json`: die letzten [Berichtsformen.VERLAUF] Berichte,
 * neueste zuerst (Seite `Wochenbericht`: aktueller + Verlauf). Atomar wie jede Zustandsdatei (E-39); unlesbar ⇒
 * `null` (die Seite sagt „nicht lesbar“), ein neuer Bericht ersetzt dann die Datei.
 */
class BerichtSpeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    /** Gespeicherte Berichte, neueste zuerst; leer = noch keiner, `null` = Datei unlesbar. */
    fun berichte(): List<Berichtsform>? = runCatching { speicher.lesen()?.berichte.orEmpty() }.getOrNull()

    /** Neuen Bericht vorn anhängen, höchstens [Berichtsformen.VERLAUF] behalten. */
    @Synchronized
    fun ablegen(b: Berichtsform): Result<Unit> {
        val bisher = berichte().orEmpty()
        return speicher.schreiben(Form(berichte = (listOf(b) + bisher).take(Berichtsformen.VERLAUF)))
    }

    @Serializable
    internal data class Form(val v: Int = 1, val berichte: List<Berichtsform> = emptyList())
}
