package de.ble1st.vigil.testing

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Appablage
import de.ble1st.vigil.kern.ports.Appstand
import de.ble1st.vigil.kern.ports.Paketgeraet
import de.ble1st.vigil.kern.ports.Strang
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.ProtokollDatei
import de.ble1st.vigil.kern.protokoll.ProtokollSchluessel
import de.ble1st.vigil.kern.protokoll.Protokollbuch
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Geraetezustand
import de.ble1st.vigil.kern.reaktion.Meldeausgang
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

/**
 * Melder-Fälschung (Port Meldungsport), die Meldungen und Ausfälle sammelt. [ausgang] = was [melden] zurückgibt
 * (I-3, 1.1.1: z. B. „nicht angezeigt – Grenze“).
 */
class FakeMelder(
    var ausgang: Meldeausgang = Meldeausgang.Gezeigt,
    /** K-2 (1.1.3): was [ausfall] zurückgibt (z. B. „nicht angezeigt – Kanal „Warnungen“ stummgeschaltet“). */
    var ausfallAusgang: Meldeausgang = Meldeausgang.Gezeigt,
) : Meldungsport {
    val meldungen: MutableList<Pair<Ereignis, Meldestufe>> = mutableListOf()
    val ausfaelle: MutableList<Waechterbefund> = mutableListOf()
    val mitteilungen: MutableList<Mitteilung> = mutableListOf()

    override fun melden(ereignis: Ereignis, stufe: Meldestufe): Meldeausgang {
        meldungen += ereignis to stufe
        return ausgang
    }

    override fun ausfall(befund: Waechterbefund): Meldeausgang {
        ausfaelle += befund
        return ausfallAusgang
    }

    override fun mitteilen(m: Mitteilung) {
        mitteilungen += m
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

/**
 * Protokollschlüssel mit einem echten EC-P-256-Schlüsselpaar (E-45: Signaturen statt HMAC – wie der Keystore-Port
 * verify-basiert, nie byte-verglichen); [fehlt] simuliert einen verlorenen/unbrauchbaren Schlüssel.
 *
 * Das Standard-Paar ist **deterministisch** (fest eingebettetes Test-Paar, wie der frühere feste
 * HMAC-Testschlüssel): Tests, die mehrere Instanzen über demselben Verzeichnis anlegen („Neustart“),
 * brauchen denselben Schlüssel. [fremd] liefert ein frisches, zufälliges Paar – einen anderen „Geräteschlüssel“.
 */
class FakeProtokollSchluessel(
    var fehlt: Boolean = false,
    private val paar: java.security.KeyPair = TESTPAAR,
) : ProtokollSchluessel {
    override fun signieren(daten: ByteArray): ByteArray? {
        if (fehlt) return null
        return java.security.Signature.getInstance(VERFAHREN).run {
            initSign(paar.private)
            update(daten)
            sign()
        }
    }

    override fun verifizieren(daten: ByteArray, signatur: ByteArray): Boolean? {
        if (fehlt) return null
        return runCatching {
            java.security.Signature.getInstance(VERFAHREN).run {
                initVerify(paar.public)
                update(daten)
                verify(signatur)
            }
        }.getOrDefault(false)
    }

    companion object {
        const val VERFAHREN = "SHA256withECDSA"
        const val EC_BITS = 256

        // Festes Test-Schlüsselpaar (EC P-256, DER/Base64) – nur für Tests, nie produktiv. Fest
        // eingebettet statt per festem Seed erzeugt: deterministisch ohne SecureRandom (Lint
        // `SecureRandom` ist im Projekt ein Fehler, config/lint/lint.xml).
        private const val TEST_PRIVAT_B64 =
            "MIGHAgEAMBMGByqGSM49AgEGCCqGSM49AwEHBG0wawIBAQQgWEa7RBxo9ymUI0fYudd9OrBNPlZP" +
                "FV6Z1uLxqzB+vWKhRANCAASCIfcOmhz/eJDRVxcpmMucoa3MWu+vfCOEvflVxMrCNF+yzrMBPk8L" +
                "ufDI6H1KbteB/z0NQf2vDaGB/ju3wC+D"
        private const val TEST_OEFFENTLICH_B64 =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEgiH3Dpoc/3iQ0VcXKZjLnKGtzFrvr3wjhL35VcTK" +
                "wjRfss6zAT5PC7nwyOh9Sm7Xgf89DUH9rw2hgf47t8Avgw=="

        /** Deterministisches Test-Paar (fest eingebettet, siehe oben). */
        val TESTPAAR: java.security.KeyPair by lazy {
            val fabrik = java.security.KeyFactory.getInstance("EC")
            val privat = fabrik.generatePrivate(
                java.security.spec.PKCS8EncodedKeySpec(java.util.Base64.getDecoder().decode(TEST_PRIVAT_B64)),
            )
            val oeffentlich = fabrik.generatePublic(
                java.security.spec.X509EncodedKeySpec(java.util.Base64.getDecoder().decode(TEST_OEFFENTLICH_B64)),
            )
            java.security.KeyPair(oeffentlich, privat)
        }

        /** Ein fremder Schlüssel (zufälliges frisches Paar) – zum Testen „anderes Gerät/alter Schlüssel“. */
        fun fremd(): FakeProtokollSchluessel = FakeProtokollSchluessel(
            paar = java.security.KeyPairGenerator.getInstance("EC").apply { initialize(EC_BITS) }.generateKeyPair(),
        )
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

/**
 * Apps am Gerät im Speicher (Port `Paketgeraet`): merkt jeden Aufruf. [nichtPausierbar] lehnt Android ab,
 * [gewaehrt] sind die gewährten gefährlichen Rechte je Paket; [wirft] simuliert einen Port, der bei jedem Aufruf
 * scheitert. Ein Entzug setzt die Rechte auf „verweigert“, ein Zurückgeben gibt sie dem Nutzer zurück (nie erteilt).
 * [nichtEntziehbar] lehnt Android beim Entzug still ab (Teilerfolg wie `setPermissionGrantState` ⇒ `false`).
 */
class FakePaketgeraet(
    val pausiert: MutableSet<String> = mutableSetOf(),
    val gewaehrt: MutableMap<String, Set<String>> = mutableMapOf(),
    var nichtPausierbar: Set<String> = emptySet(),
    var wirft: Boolean = false,
) : Paketgeraet {
    val aufrufe: MutableList<String> = mutableListOf()
    val verweigert: MutableMap<String, Set<String>> = mutableMapOf()
    var nichtEntziehbar: Set<String> = emptySet()

    /** Jeder Rechte-Aufruf als (Paket, entziehen). */
    val rechteAufrufe: MutableList<Pair<String, Boolean>> = mutableListOf()

    override fun pausieren(pakete: Set<String>, an: Boolean): Result<Set<String>> {
        if (wirft) return Result.failure(IllegalStateException("Gerät nicht erreichbar"))
        val nicht = pakete.filterTo(sortedSetOf()) { it in nichtPausierbar }
        (pakete - nicht).forEach { p ->
            aufrufe += "${if (an) "pausieren" else "freigeben"}:$p"
            if (an) pausiert += p else pausiert -= p
        }
        return Result.success(nicht)
    }

    override fun pausiert(paket: String): Boolean? = if (wirft) null else paket in pausiert

    override fun rechtVerweigert(paket: String, recht: String): Boolean? =
        if (wirft) null else recht in verweigert[paket].orEmpty()

    override fun rechte(paket: String, rechte: Set<String>?, entziehen: Boolean): Result<Set<String>> {
        if (wirft) return Result.failure(IllegalStateException("Gerät nicht erreichbar"))
        rechteAufrufe += paket to entziehen
        aufrufe += "${if (entziehen) "entziehen" else "zurueckgeben"}:$paket"
        return Result.success(
            if (entziehen) {
                val weg = (rechte ?: gewaehrt[paket].orEmpty()) - nichtEntziehbar
                gewaehrt[paket] = gewaehrt[paket].orEmpty() - weg
                verweigert[paket] = verweigert[paket].orEmpty() + weg
                weg
            } else {
                val zurueck = rechte?.intersect(verweigert[paket].orEmpty()) ?: verweigert[paket].orEmpty()
                verweigert[paket] = verweigert[paket].orEmpty() - zurueck
                zurueck
            },
        )
    }

    /** Die Mobilfunkdaten-Liste des Admins (`getMeteredDataDisabledPackages`). */
    val mobildaten: MutableSet<String> = sortedSetOf()

    /** Pakete, die Android beim Sperren der Mobilfunkdaten ablehnt (Rückgabe des Setzers, nicht in der Liste). */
    var mobildatenAbgelehnt: Set<String> = emptySet()

    /** Mobilfunkdaten-Liste bzw. Browser-Bündel nicht lesbar (Rücklesen `null`). */
    var mobildatenUnlesbar: Boolean = false
    var browserUnlesbar: Boolean = false

    /** App-Restriktionen je Paket (`getApplicationRestrictions`). */
    val restriktionen: MutableMap<String, Map<String, Any>> = mutableMapOf()

    override fun mobildatenListe(): Set<String>? = if (wirft || mobildatenUnlesbar) null else mobildaten.toSortedSet()

    override fun mobildatenSchreiben(pakete: Set<String>): Result<Set<String>> {
        if (wirft) return Result.failure(IllegalStateException("Gerät nicht erreichbar"))
        aufrufe += "mobildaten:${pakete.sorted()}"
        val nicht = pakete.filterTo(sortedSetOf()) { it in mobildatenAbgelehnt }
        mobildaten.clear()
        mobildaten += pakete - nicht
        return Result.success(nicht)
    }

    override fun browserRestriktionen(paket: String): Map<String, Any>? =
        if (wirft || browserUnlesbar) null else restriktionen[paket].orEmpty()

    override fun browserSchreiben(paket: String, werte: Map<String, Any>): Result<Unit> {
        if (wirft) return Result.failure(IllegalStateException("Gerät nicht erreichbar"))
        aufrufe += "browser:$paket:${werte.size}"
        restriktionen[paket] = werte.toSortedMap()
        return Result.success(Unit)
    }
}

/** App-Listen im Speicher; [kaputt] = Datei unlesbar, [schreibenScheitert] = nicht schreibbar. */
class FakeAppablage(
    var stand: Appstand = Appstand(),
    var kaputt: Boolean = false,
    var schreibenScheitert: Boolean = false,
) : Appablage {
    override fun lesen(): Appstand {
        check(!kaputt) { "App-Listen unlesbar" }
        return stand
    }

    override fun schreiben(stand: Appstand): Result<Unit> {
        if (schreibenScheitert) return Result.failure(IllegalStateException("nicht schreibbar"))
        this.stand = stand
        return Result.success(Unit)
    }
}
