package de.ble1st.vigil.testing

import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Besitzablage
import de.ble1st.vigil.kern.automatik.Laufzeitgeraet
import de.ble1st.vigil.kern.automatik.Termin
import de.ble1st.vigil.kern.automatik.Terminablage
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.kern.automatik.Zubehoerablage
import de.ble1st.vigil.kern.modell.KatalogId

/**
 * Nutzerrestriktionen im Speicher (Port `Laufzeitgeraet`); [aktiv] = gesetzte Restriktionen, [ids] = Restriktion →
 * Katalog-ID (E-65), [schlaegtFehl] lässt das Setzen scheitern.
 */
class FakeLaufzeitgeraet(
    val aktiv: MutableSet<String> = sortedSetOf(),
    var ids: Map<String, KatalogId> = mapOf("no_config_location" to KatalogId("location_enforce")),
    var schlaegtFehl: Set<String> = emptySet(),
) : Laufzeitgeraet {
    val aufrufe: MutableList<Pair<String, Boolean>> = mutableListOf()

    /** Restriktionen, die Android still verwirft (Setzen „gelingt“, Rücklesen zeigt keine Änderung; N18). */
    var verworfen: Set<String> = emptySet()

    override fun ist(restriktion: String): Boolean = restriktion in aktiv || restriktion in fremdWirksam

    override fun setzen(restriktion: String, an: Boolean): Result<Unit> {
        aufrufe += restriktion to an
        if (restriktion in schlaegtFehl) return Result.failure(IllegalStateException("Setzen fehlgeschlagen"))
        if (restriktion !in verworfen) {
            if (an) aktiv += restriktion else aktiv -= restriktion
        }
        return Result.success(Unit)
    }

    override fun katalogId(restriktion: String): KatalogId? = ids[restriktion]

    /** Am Gerät wirksam, aber nicht von Vigil gesetzt (hängende Reste, Basis-Restriktionen). */
    val fremdWirksam: MutableSet<String> = sortedSetOf()

    /** Reste, die Auffrischen nicht entfernt (Basis-Restriktion des Systems). */
    var basis: Set<String> = emptySet()

    override fun nichtEigenWirksam(): Set<String> = fremdWirksam.toSortedSet()

    override fun auffrischen(restriktion: String): Result<Unit> {
        aufrufe += restriktion to true
        aufrufe += restriktion to false
        if (restriktion !in basis) fremdWirksam -= restriktion
        return Result.success(Unit)
    }
}

/** Besitzlisten im Speicher; [lesenWirft]/[schreibenScheitert] simulieren eine kaputte Datei. */
class FakeBesitzablage(
    val je: MutableMap<String, Set<String>> = mutableMapOf(),
    var lesenWirft: Boolean = false,
    var schreibenScheitert: Boolean = false,
) : Besitzablage {
    override fun liste(besitzer: String): Result<Set<String>> =
        if (lesenWirft) Result.failure(IllegalStateException("unlesbar")) else Result.success(je[besitzer].orEmpty())

    override fun ersetzen(besitzer: String, eintraege: Set<String>): Result<Unit> {
        if (schreibenScheitert) return Result.failure(IllegalStateException("nicht schreibbar"))
        if (eintraege.isEmpty()) je -= besitzer else je[besitzer] = eintraege.toSortedSet()
        return Result.success(Unit)
    }
}

/** Termine im Speicher. */
class FakeTerminablage(val je: MutableMap<Alarmart, Termin> = mutableMapOf()) : Terminablage {
    override fun lesen(): Map<Alarmart, Termin> = je.toMap()

    override fun schreiben(termin: Termin): Result<Unit> {
        je[termin.art] = termin
        return Result.success(Unit)
    }

    override fun entfernen(art: Alarmart): Result<Unit> {
        je -= art
        return Result.success(Unit)
    }
}

/** Zubehör-Liste im Speicher. */
class FakeZubehoerablage(val liste: MutableList<Zubehoer> = mutableListOf()) : Zubehoerablage {
    override fun lesen(): List<Zubehoer> = liste.toList()

    override fun merken(z: Zubehoer): Result<Unit> {
        val alt = liste.firstOrNull { it.schluessel == z.schluessel }
        liste.removeAll { it.schluessel == z.schluessel }
        liste += z.copy(vertraut = alt?.vertraut ?: false)
        return Result.success(Unit)
    }

    override fun vertrauen(schluessel: String, vertraut: Boolean): Result<Boolean> {
        val i = liste.indexOfFirst { it.schluessel == schluessel }
        if (i < 0) return Result.success(false)
        liste[i] = liste[i].copy(vertraut = vertraut)
        return Result.success(true)
    }

    override fun entfernen(schluessel: String): Result<Boolean> =
        Result.success(liste.removeAll { it.schluessel == schluessel })
}

/** M6: Kiosk-Zustand im Speicher; [lesenWirft]/[schreibenScheitert] für fail-closed-Fälle. */
class FakeKioskablage(
    var stand: de.ble1st.vigil.kern.automatik.Kioskstand = de.ble1st.vigil.kern.automatik.Kioskstand(),
    var lesenWirft: Boolean = false,
    var schreibenScheitert: Boolean = false,
) : de.ble1st.vigil.kern.automatik.Kioskablage {
    override fun lesen(): Result<de.ble1st.vigil.kern.automatik.Kioskstand> =
        if (lesenWirft) Result.failure(IllegalStateException("unlesbar")) else Result.success(stand)

    override fun schreiben(stand: de.ble1st.vigil.kern.automatik.Kioskstand): Result<Unit> {
        if (schreibenScheitert) return Result.failure(IllegalStateException("nicht schreibbar"))
        this.stand = stand
        return Result.success(Unit)
    }
}

/**
 * M6: Lock Task im Speicher – Freigabe, Merkmale (Strenge), Startbildschirm-Alias; [aufrufe] in Reihenfolge.
 * T-B1 (1.1.7): [loesen]/[frei] liefern das Ergebnis von `sperreLoesen`/`sperreFrei` (Standard: gelöst),
 * [beimFreigeben] bildet nach, was Android beim Leeren der Freigabeliste tut (Eigenschaftstest der Reihenfolge).
 */
class FakeKioskgeraet(
    var deviceOwner: Boolean = true,
    var vorbereitenScheitert: Boolean = false,
) : de.ble1st.vigil.kern.automatik.Kioskgeraet {
    var freigegeben: Boolean = false
    var strenge: de.ble1st.vigil.kern.modell.KioskStrenge? = null
    var startbildschirm: Boolean = false
    val aufrufe: MutableList<String> = mutableListOf()
    var loesen: () -> Result<Unit> = { Result.success(Unit) }
    var frei: () -> Result<Unit> = { Result.success(Unit) }
    var beimFreigeben: () -> Unit = {}
    var beimStartbildschirm: (Boolean) -> Unit = {}

    override fun sperreLoesen(): Result<Unit> {
        aufrufe += "sperre loesen"
        return loesen()
    }

    override fun sperreFrei(): Result<Unit> {
        aufrufe += "sperre frei"
        return frei()
    }

    override fun deviceOwner(): Boolean = deviceOwner

    override fun vorbereiten(strenge: de.ble1st.vigil.kern.modell.KioskStrenge): Result<Unit> {
        aufrufe += "vorbereiten $strenge"
        if (vorbereitenScheitert) return Result.failure(IllegalStateException("Lock Task nicht freigegeben"))
        freigegeben = true
        this.strenge = strenge
        return Result.success(Unit)
    }

    override fun freigeben(): Result<Unit> {
        aufrufe += "freigeben"
        freigegeben = false
        strenge = null
        beimFreigeben()
        return Result.success(Unit)
    }

    override fun startbildschirm(an: Boolean): Result<Unit> {
        aufrufe += "startbildschirm $an"
        startbildschirm = an
        beimStartbildschirm(an)
        return Result.success(Unit)
    }

    override fun lage(): de.ble1st.vigil.kern.automatik.Kiosklage =
        de.ble1st.vigil.kern.automatik.Kiosklage(freigegeben, strenge?.ordinal, startbildschirm)
}
