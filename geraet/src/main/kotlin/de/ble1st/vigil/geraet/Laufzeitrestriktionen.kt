package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.automatik.Laufzeitgeraet
import de.ble1st.vigil.kern.modell.KatalogId

/**
 * Port `Laufzeitgeraet` (M5): Nutzerrestriktionen **ohne** eigene Katalog-ID – die Diebstahl-Sperre #29
 * (`no_airplane_mode`, `no_config_wifi` …). Aufgerufen nur vom Änderungspfad (`kern/aenderung/Laufzeitpfad`), der
 * Besitzliste und Soll vorher geprüft hat. Wie [DpmGeraet]: ohne Device Owner oder auf dem Hauptfaden ⇒ Fehler.
 */
class Laufzeitrestriktionen(private val z: DpmZugriff, private val tabelle: Massnahmentabelle) : Laufzeitgeraet {
    /** Gesetzt = von Vigil gesetzt **oder** am Nutzer wirksam (ein hängender Rest gilt nicht als zurückgenommen). */
    override fun ist(restriktion: String): Boolean? = runCatching {
        restriktion in z.restriktionen() || restriktion in z.restriktionenWirksam().orEmpty()
    }.getOrNull()

    override fun nichtEigenWirksam(): Set<String>? = runCatching {
        val wirksam = z.restriktionenWirksam() ?: return null
        wirksam - z.restriktionen()
    }.getOrNull()

    override fun auffrischen(restriktion: String): Result<Unit> = runCatching {
        check(z.istDeviceOwner()) { "Vigil ist nicht Device Owner" }
        check(!z.hauptfaden()) { "Auffrischen nie auf dem Hauptfaden (Plan §2.8)" }
        require(restriktion.startsWith("no_")) { "keine Nutzerrestriktion: $restriktion" }
        z.restriktionAuffrischen(restriktion)
    }

    override fun setzen(restriktion: String, an: Boolean): Result<Unit> = runCatching {
        check(z.istDeviceOwner()) { "Vigil ist nicht Device Owner" }
        check(!z.hauptfaden()) { "Setzen nie auf dem Hauptfaden (Plan §2.8)" }
        require(restriktion.startsWith("no_")) { "keine Nutzerrestriktion: $restriktion" }
        z.restriktionSetzen(restriktion, an)
    }

    /** E-65: die Katalog-ID, die diese Restriktion als Richtlinie setzt (`no_config_location` → `location_enforce`). */
    override fun katalogId(restriktion: String): KatalogId? = tabelle.idFuerRestriktion(restriktion)
}
