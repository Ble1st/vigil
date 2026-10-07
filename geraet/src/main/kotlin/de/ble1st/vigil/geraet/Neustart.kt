package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.reaktion.Geraetezustand
import de.ble1st.vigil.kern.reaktion.Reaktionsgeraet

/**
 * **Der einzige Neustart-Weg** von Vigil (Plan §8 M5, `DevicePolicyManager.reboot`). Anruf-Regel: läuft ein Anruf
 * oder ist das nicht lesbar, wird nicht neu gestartet (Notruf!); Android wirft zusätzlich selbst bei laufendem
 * Anruf (`IllegalStateException`, Warden AF-07). Wer wann neu startet (Schleifenschutz, AFU, 10 min), entscheidet
 * allein `kern/reaktion/Neustartregel`; aufgerufen wird [ausloesen] nur über [DpmReaktionsgeraet].
 */
class Neustart(private val z: DpmZugriff, private val zustand: Geraetezustand) {
    fun ausloesen(): Result<Unit> {
        if (zustand.anrufAktiv() != false) {
            return Result.failure(IllegalStateException("Anruf läuft oder nicht lesbar – kein Neustart"))
        }
        return runCatching { z.neustarten() }
    }
}

/** Bildschirm sofort sperren (`lockNow`). */
class SperrenJetzt(private val z: DpmZugriff) {
    fun ausloesen(): Result<Unit> = runCatching { z.sperren() }
}

/**
 * Pakete pausieren (`setPackagesSuspended`) – Grundlage für Zero-Trust und die Reaktion `PAKETE_PAUSIEREN`
 * (Nutzung ab M4). Die Prüfstelle (L3: kritische und Notfall-Pakete) hat **vorher** erlaubt; Android lehnt
 * zusätzlich eigene Schutzpakete ab (Admin, Launcher, Installer, Standard-Dialer …).
 */
class Pakete(private val z: DpmZugriff) {
    /** Ergebnis: Pakete, die Android nicht umgestellt hat (leer = alle). */
    fun pausieren(pakete: Set<String>, an: Boolean): Result<Set<String>> =
        runCatching { z.pausieren(pakete.sorted(), an).toSortedSet() }

    /** `null` = nicht lesbar. */
    fun pausiert(paket: String): Boolean? = runCatching { z.pausiert(paket) }.getOrNull()
}

/**
 * Laufzeitwirkungen einer Reaktion (Port `Reaktionsgeraet`). In M2 wirken Sperren, Neustart und Pausieren; WLAN/BT
 * aus (M5), Kiosk (M6) und Rechte entziehen (M4) melden ehrlich „noch nicht gebaut“ statt still Erfolg.
 */
class DpmReaktionsgeraet(
    private val sperren: SperrenJetzt,
    private val neustartWeg: Neustart,
    private val pakete: Pakete,
) : Reaktionsgeraet {
    override fun sperrenJetzt(): Result<Unit> = sperren.ausloesen()

    override fun neustart(): Result<Unit> = neustartWeg.ausloesen()

    override fun wlanAus(): Result<Unit> = fehlt("WLAN aus", "M5")

    override fun btAus(): Result<Unit> = fehlt("Bluetooth aus", "M5")

    override fun kioskEin(): Result<Unit> = fehlt("Kiosk", "M6")

    override fun paketPausieren(paket: String): Result<Unit> = pakete.pausieren(setOf(paket), true).mapCatching {
        check(it.isEmpty()) { "Android hat $paket nicht pausiert" }
    }

    override fun rechteEntziehen(paket: String): Result<Unit> = fehlt("Rechte entziehen", "M4")

    private fun fehlt(was: String, ab: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("$was kommt in $ab"))
}
