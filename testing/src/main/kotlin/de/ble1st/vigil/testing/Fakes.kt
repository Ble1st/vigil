package de.ble1st.vigil.testing

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Wirkungsart
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Geraet
import de.ble1st.vigil.kern.ports.Massnahme
import de.ble1st.vigil.kern.ports.Massnahmen
import de.ble1st.vigil.kern.ports.Pfeffer
import de.ble1st.vigil.kern.ports.Protokoll
import de.ble1st.vigil.kern.ports.SollSpeicher
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.ports.Zufall
import de.ble1st.vigil.kern.sicherheit.BremsAblage
import de.ble1st.vigil.kern.sicherheit.Bremsstand
import de.ble1st.vigil.kern.sicherheit.PinAblage
import de.ble1st.vigil.kern.sicherheit.PinStand
import de.ble1st.vigil.kern.sicherheit.Zeitpunkt
import de.ble1st.vigil.kern.waechter.Bootgrundlinie
import de.ble1st.vigil.kern.waechter.Bootgrundlinienablage
import java.io.IOException

/** Fakten-Port mit festen Werten; `wirft` simuliert einen Sammler, der gar nichts lesen kann. */
class FakeFaktenQuelle(var fakten: Fakten = Beispiele.fakten(), var wirft: Boolean = false) : FaktenQuelle {
    override fun fakten(): Fakten {
        check(!wirft) { "Fakten nicht lesbar" }
        return fakten
    }
}

/** In-Memory-Maßnahme: merkt den Zustand, kann still ignorieren oder fehlschlagen (Konzept §5d). */
class FakeMassnahme(
    override val id: KatalogId,
    override val wirkung: Wirkungsart,
    var an: Boolean? = false,
    var ignoriertStill: Boolean = false,
    var schlaegtFehl: Boolean = false,
) : Massnahme {
    val aufrufe: MutableList<Boolean> = mutableListOf()

    override fun ist(): Boolean? = an

    override fun setzen(an: Boolean): Result<Unit> {
        aufrufe += an
        if (schlaegtFehl) return Result.failure(IllegalStateException("Setzen fehlgeschlagen: $id"))
        if (!ignoriertStill) this.an = an
        return Result.success(Unit)
    }
}

/** Maßnahmen-Tabelle für Tests; Standard = je Katalog-ID genau eine Maßnahme mit passender Wirkungsart. */
class FakeMassnahmen(
    val liste: List<FakeMassnahme> = Katalog.alle.map { FakeMassnahme(it.id, it.wirkung) },
) : Massnahmen {
    override fun alle(): List<Massnahme> = liste
}

/**
 * Gerät im Speicher: merkt Zustand und jeden Setz-Aufruf. [ignoriertStill] simuliert eine Maßnahme, die
 * Erfolg meldet, aber nichts ändert (Rücklese-Abweichung); [schlaegtFehl] eine, die einen Fehler meldet;
 * [unlesbar] IDs ohne Rücklesen; [wirft] einen Port, der bei jedem Aufruf wirft.
 */
class FakeGeraet(
    var unterstuetzt: Set<KatalogId> = Katalog.ids,
    val zustand: MutableMap<KatalogId, Boolean> = mutableMapOf(),
    var ignoriertStill: Set<KatalogId> = emptySet(),
    var schlaegtFehl: Set<KatalogId> = emptySet(),
    var unlesbar: Set<KatalogId> = emptySet(),
    var wirft: Boolean = false,
) : Geraet {
    val aufrufe: MutableList<Pair<KatalogId, Boolean>> = mutableListOf()

    val aktiv: Set<KatalogId> get() = zustand.filterValues { it }.keys.toSortedSet()

    override fun unterstuetzt(): Set<KatalogId> {
        check(!wirft) { "Gerät nicht erreichbar" }
        return unterstuetzt
    }

    override fun ist(id: KatalogId): Boolean? {
        check(!wirft) { "Gerät nicht erreichbar" }
        return if (id !in unterstuetzt || id in unlesbar) null else zustand[id] ?: false
    }

    override fun setzen(id: KatalogId, an: Boolean): Result<Unit> {
        check(!wirft) { "Gerät nicht erreichbar" }
        aufrufe += id to an
        if (id in schlaegtFehl) return Result.failure(IllegalStateException("Setzen fehlgeschlagen: $id"))
        if (id !in ignoriertStill) zustand[id] = an
        return Result.success(Unit)
    }
}

/** Soll-Speicher im Speicher; [schreibenFehlerAb] = ab dem n-ten Schreiben (1-basiert) schlägt es fehl. */
class FakeSollSpeicher(
    var soll: Soll = Soll.LEER,
    var lesenWirft: Boolean = false,
    var schreibenFehlerAb: Int? = null,
) : SollSpeicher {
    val geschrieben: MutableList<Soll> = mutableListOf()

    override fun lesen(): Soll {
        check(!lesenWirft) { "Soll nicht lesbar" }
        return soll
    }

    override fun schreiben(soll: Soll): Result<Unit> {
        val nr = geschrieben.size + 1
        if (schreibenFehlerAb?.let { nr >= it } == true) {
            geschrieben += soll
            return Result.failure(IllegalStateException("Soll nicht schreibbar"))
        }
        geschrieben += soll
        this.soll = soll
        return Result.success(Unit)
    }
}

/** Protokoll im Speicher; [fehlerAb] = ab der n-ten Zeile (1-basiert) schlägt das Schreiben fehl. */
class FakeProtokoll(var fehlerAb: Int? = null) : Protokoll {
    val zeilen: MutableList<Protokollzeile> = mutableListOf()
    private var versuche = 0

    override fun schreiben(zeile: Protokollzeile): Result<Unit> {
        versuche++
        if (fehlerAb?.let { versuche >= it } == true) return Result.failure(IllegalStateException("Platte voll"))
        zeilen += zeile
        return Result.success(Unit)
    }
}

/** Stellbare Uhr: [laufMs] = elapsedRealtime, [wandMs] = Wanduhr. */
class FakeUhr(var wand: Long = Beispiele.JETZT, var lauf: Long = 1_000_000L) : Uhr {
    override fun wandMs(): Long = wand

    override fun laufMs(): Long = lauf

    /** Beide Uhren um [ms] vorstellen. */
    fun weiter(ms: Long) {
        wand += ms
        lauf += ms
    }
}

/** Pfeffer mit festem Testschlüssel (HMAC-SHA256); [fehlt] simuliert einen verlorenen Keystore-Schlüssel. */
class FakePfeffer(var fehlt: Boolean = false, private val schluessel: ByteArray = TESTSCHLUESSEL) : Pfeffer {
    override fun hmac(wert: ByteArray): ByteArray? {
        if (fehlt) return null
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(schluessel, "HmacSHA256"))
        return mac.doFinal(wert)
    }

    private companion object {
        val TESTSCHLUESSEL = ByteArray(32) { it.toByte() }
    }
}

/** Reproduzierbarer Zufall (fester Startwert) – nur für Tests, nie kryptografisch. */
class FakeZufall(startwert: Long = 7L) : Zufall {
    private val r = java.util.Random(startwert)

    override fun bytes(anzahl: Int): ByteArray = ByteArray(anzahl).also { r.nextBytes(it) }
}

/** PIN-/Code-Ablage im Speicher; [kaputt] = Datei unlesbar, [schreibenScheitert] = nicht schreibbar. */
class FakePinAblage(
    var stand: PinStand = PinStand.LEER,
    var kaputt: Boolean = false,
    var schreibenScheitert: Boolean = false,
) : PinAblage {
    override fun lesen(): Result<PinStand> =
        if (kaputt) Result.failure(IllegalStateException("PIN-Datei beschädigt")) else Result.success(stand)

    override fun schreiben(stand: PinStand): Result<Unit> {
        if (schreibenScheitert) return Result.failure(IOException("nicht schreibbar"))
        this.stand = stand
        return Result.success(Unit)
    }
}

/** Bremsstand im Speicher. */
class FakeBremsAblage(var stand: Bremsstand = Bremsstand()) :
    BremsAblage {
    /** SA-09 (1.1.16): `true` = Schreiben scheitert (etwa `/data` voll), der Stand bleibt. */
    var schreibfehler: Boolean = false

    override fun lesen(jetzt: Zeitpunkt) = stand

    override fun schreiben(stand: Bremsstand): Result<Unit> {
        if (schreibfehler) return Result.failure(java.io.IOException("Speicher voll"))
        this.stand = stand
        return Result.success(Unit)
    }
}

/** N12: Boot-Grundlinie im Speicher; [wirft] = unlesbare Datei, [schreibfehler] = nicht schreibbar. */
class FakeBootgrundlinienablage(
    var g: Bootgrundlinie? = null,
    var wirft: Boolean = false,
    var schreibfehler: Boolean = false,
) : Bootgrundlinienablage {
    var schreibvorgaenge: Int = 0

    override fun lesen(): Bootgrundlinie? {
        check(!wirft) { "Boot-Grundlinie unlesbar" }
        return g
    }

    override fun schreiben(g: Bootgrundlinie): Result<Unit> {
        if (schreibfehler) return Result.failure(IOException("nicht schreibbar"))
        schreibvorgaenge++
        this.g = g
        return Result.success(Unit)
    }
}
