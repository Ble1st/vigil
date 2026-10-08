package de.ble1st.vigil.testing

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Strang
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.ProtokollDatei
import de.ble1st.vigil.kern.protokoll.ProtokollSchluessel
import de.ble1st.vigil.kern.protokoll.Protokollbuch
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Geraetezustand
import de.ble1st.vigil.kern.reaktion.Meldungsport
import de.ble1st.vigil.kern.reaktion.NeustartMerker
import de.ble1st.vigil.kern.reaktion.Neustartmarke
import de.ble1st.vigil.kern.reaktion.ReaktionsSpeicher
import de.ble1st.vigil.kern.reaktion.Reaktionsgeraet

/** Reaktionstabelle im Speicher; [schreibenScheitert] simuliert einen vollen Speicher. */
class FakeReaktionsSpeicher(var belegung: Belegung = Belegung.STANDARD, var schreibenScheitert: Boolean = false) :
    ReaktionsSpeicher {
    override fun lesen(): Belegung = belegung

    override fun schreiben(belegung: Belegung): Result<Unit> {
        if (schreibenScheitert) return Result.failure(IllegalStateException("Speicher voll"))
        this.belegung = belegung
        return Result.success(Unit)
    }
}

/** Laufzeitwirkungen im Speicher: jede Aktion wird gemerkt; [anruf] lässt den Neustart scheitern (DPM). */
class FakeReaktionsgeraet(var anruf: Boolean = false) : Reaktionsgeraet {
    val aufrufe: MutableList<String> = mutableListOf()

    private fun merken(was: String): Result<Unit> {
        aufrufe += was
        return Result.success(Unit)
    }

    override fun sperrenJetzt(): Result<Unit> = merken("sperren")

    override fun neustart(): Result<Unit> =
        if (anruf) Result.failure(IllegalStateException("Anruf läuft")) else merken("neustart")

    override fun wlanAus(): Result<Unit> = merken("wlan_aus")

    override fun btAus(): Result<Unit> = merken("bt_aus")

    override fun kioskEin(): Result<Unit> = merken("kiosk")

    override fun paketPausieren(paket: String): Result<Unit> = merken("pausieren:$paket")

    override fun rechteEntziehen(paket: String): Result<Unit> = merken("rechte:$paket")
}

/** Gerätezustand mit festen Werten. */
class FakeGeraetezustand(var afu: Boolean = true, var anruf: Boolean? = false, var boot: Long = 1L) : Geraetezustand {
    override fun afu(): Boolean = afu

    override fun anrufAktiv(): Boolean? = anruf

    override fun boot(): Long = boot
}

/** Neustart-Merker im Speicher; [schreibenScheitert] simuliert einen nicht schreibbaren Merker. */
class FakeNeustartMerker(var marke: Neustartmarke? = null, var schreibenScheitert: Boolean = false) : NeustartMerker {
    override fun lesen(): Neustartmarke? = marke

    override fun schreiben(marke: Neustartmarke?): Result<Unit> {
        if (schreibenScheitert) return Result.failure(IllegalStateException("nicht schreibbar"))
        this.marke = marke
        return Result.success(Unit)
    }
}

/** Melder-Fälschung (Port Meldungsport), die Meldungen und Ausfälle sammelt. */
class FakeMelder : Meldungsport {
    val meldungen: MutableList<Pair<Ereignis, Meldestufe>> = mutableListOf()
    val ausfaelle: MutableList<Waechterbefund> = mutableListOf()

    override fun melden(ereignis: Ereignis, stufe: Meldestufe) {
        meldungen += ereignis to stufe
    }

    override fun ausfall(befund: Waechterbefund) {
        ausfaelle += befund
    }
}

/** Strang mit FIFO-Warteschlange; [abarbeiten] führt alles in Reihenfolge aus. */
class FakeStrang : Strang {
    private val schlange = ArrayDeque<() -> Unit>()

    override fun einreihen(aufgabe: () -> Unit) {
        schlange.addLast(aufgabe)
    }

    fun abarbeiten() {
        while (schlange.isNotEmpty()) schlange.removeFirst().invoke()
    }
}

/** Protokollbuch im Speicher; [fehlerAb] = ab dem n-ten Eintrag (1-basiert) schlägt es fehl. */
class FakeProtokollbuch(var fehlerAb: Int? = null) : Protokollbuch {
    val eintraege: MutableList<Eintrag> = mutableListOf()
    private var versuche = 0

    override fun eintragen(eintrag: Eintrag): Result<Unit> {
        versuche++
        if (fehlerAb?.let { versuche >= it } == true) return Result.failure(IllegalStateException("Platte voll"))
        eintraege += eintrag
        return Result.success(Unit)
    }
}

/** Protokollschlüssel mit festem Testschlüssel (HMAC-SHA256); [fehlt] simuliert einen verlorenen Schlüssel. */
class FakeProtokollSchluessel(var fehlt: Boolean = false, private val schluessel: ByteArray = TESTSCHLUESSEL) :
    ProtokollSchluessel {
    override fun mac(daten: ByteArray): ByteArray? {
        if (fehlt) return null
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(schluessel, "HmacSHA256"))
        return mac.doFinal(daten)
    }

    private companion object {
        val TESTSCHLUESSEL = ByteArray(32) { (it * 7).toByte() }
    }
}

/**
 * Protokolldatei im Speicher mit dem Vertrag aus [ProtokollDatei] (unvollständiges Ende vor dem Anhängen
 * abschneiden). [stromausfall] simuliert harte Abbrüche: `NACH_ZEILE` = Zeile auf der Platte, Kopf nicht;
 * `MITTEN_IN_ZEILE` = nur ein Bruchstück der Zeile mit Null-Bytes, Kopf nicht.
 */
class FakeProtokollDatei : ProtokollDatei {
    enum class Abbruch { KEINER, NACH_ZEILE, MITTEN_IN_ZEILE }

    val inhalt: MutableList<String> = mutableListOf()
    var gespeicherterKopf: Kettenkopf? = null
    var stromausfall: Abbruch = Abbruch.KEINER
    var anhaengenScheitert: Boolean = false

    override fun zeilen(): List<String> = inhalt.toList()

    override fun kopf(): Kettenkopf? = gespeicherterKopf

    override fun anhaengen(zeile: String): Result<Unit> {
        if (anhaengenScheitert) return Result.failure(IllegalStateException("Platte voll"))
        // Vertrag: ein unvollständiges Ende (Bruchstück) vor dem Anhängen abschneiden.
        if (inhalt.isNotEmpty() && '\u0000' in inhalt.last()) inhalt.removeAt(inhalt.lastIndex)
        return when (stromausfall) {
            Abbruch.MITTEN_IN_ZEILE -> {
                inhalt += zeile.take(zeile.length / 2) + "\u0000".repeat(NULLEN)
                Result.failure(IllegalStateException("Stromausfall"))
            }
            Abbruch.NACH_ZEILE -> {
                inhalt += zeile
                Result.success(Unit)
            }
            Abbruch.KEINER -> {
                inhalt += zeile
                Result.success(Unit)
            }
        }
    }

    override fun kopfSetzen(kopf: Kettenkopf): Result<Unit> {
        if (stromausfall == Abbruch.NACH_ZEILE) return Result.failure(IllegalStateException("Stromausfall"))
        gespeicherterKopf = kopf
        return Result.success(Unit)
    }

    override fun ersetzen(zeilen: List<String>): Result<Unit> {
        inhalt.clear()
        inhalt += zeilen
        return Result.success(Unit)
    }

    private companion object {
        const val NULLEN = 40
    }
}
