package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.automatik.Funk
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
 * Laufzeitwirkungen einer Reaktion (Port `Reaktionsgeraet`): Sperren und Neustart wirken; WLAN/BT aus seit M5 Dl. 3
 * über [funkAus] ([AndroidFunk.aus], Device-Owner-Ausnahme); Kiosk (M6) meldet ehrlich „noch nicht gebaut“ statt still
 * Erfolg. Pausieren und Rechte laufen seit M4 Dl. 3 über den Änderungspfad ([Pakete] als Port `Paketgeraet`).
 */
class DpmReaktionsgeraet(
    private val sperren: SperrenJetzt,
    private val neustartWeg: Neustart,
    private val funkAus: (Funk) -> Result<Unit> = { fehlt("${it.titel} aus", "der Verdrahtung") },
    /** M6: den Kiosk-Bildschirm (`KioskActivity`) zeigen – nach dem Einschalten durch den Änderungspfad. */
    private val kioskZeigen: () -> Result<Unit> = { fehlt("Kiosk-Bildschirm", "der Verdrahtung") },
) : Reaktionsgeraet {
    override fun sperrenJetzt(): Result<Unit> = sperren.ausloesen()

    override fun neustart(): Result<Unit> = neustartWeg.ausloesen()

    override fun wlanAus(): Result<Unit> = funkAus(Funk.WLAN)

    override fun btAus(): Result<Unit> = funkAus(Funk.BT)

    override fun kioskEin(): Result<Unit> = kioskZeigen()

    private companion object {
        fun fehlt(was: String, ab: String): Result<Unit> =
            Result.failure(UnsupportedOperationException("$was kommt in $ab"))
    }
}
