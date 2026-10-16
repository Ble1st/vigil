package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.waechter.Bootgrundlinie
import de.ble1st.vigil.kern.waechter.Bootgrundlinienablage
import de.ble1st.vigil.kern.waechter.Bootmerkmale
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [Bootgrundlinienablage] (N12 Boot-Integrität): die TOFU-Grundlinie in `waechter/bootgrundlinie.json`, atomar
 * mit `fsync`. **Eigene Datei** (nicht in `grundlinien.json`, das Mengen-Grundlinien hält) und wie alle Zustandsdateien
 * nicht im Backup (`allowBackup=false`, beide Regeldateien schließen alle Domänen aus) und nicht im Export (der
 * enthält nur Protokoll und Lagebericht).
 *
 * Inhalt: `verifiedBootKey` und `verifiedBootHash` (hex, je Firmware für alle Geräte gleich, keine Gerätekennung),
 * `deviceLocked`, `verifiedBootState`, die drei Patchlevel und der Zeitpunkt des Setzens. Fehlt die Datei, ist nichts
 * gesetzt (erster Lauf); unlesbar ⇒ wirft (der Wächter fällt aus, statt still eine neue Grundlinie zu setzen).
 */
class Bootgrundlinienspeicher(datei: File) : Bootgrundlinienablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Synchronized
    override fun lesen(): Bootgrundlinie? = speicher.lesen()?.alsKern()

    @Synchronized
    override fun schreiben(g: Bootgrundlinie): Result<Unit> = speicher.schreiben(Form.aus(g))

    @Serializable
    internal data class Form(
        val verifiedBootKey: String,
        val deviceLocked: Boolean,
        val verifiedBootState: String,
        val verifiedBootHash: String? = null,
        val osPatchLevel: Long? = null,
        val vendorPatchLevel: Long? = null,
        val bootPatchLevel: Long? = null,
        val gesetztWandMs: Long = 0L,
    ) {
        fun alsKern() = Bootgrundlinie(
            Bootmerkmale(
                bootSchluessel = verifiedBootKey,
                gesperrt = deviceLocked,
                zustand = verifiedBootState,
                bootHash = verifiedBootHash,
                osPatch = osPatchLevel,
                vendorPatch = vendorPatchLevel,
                bootPatch = bootPatchLevel,
            ),
            gesetztWandMs,
        )

        companion object {
            fun aus(g: Bootgrundlinie) = Form(
                verifiedBootKey = g.merkmale.bootSchluessel,
                deviceLocked = g.merkmale.gesperrt,
                verifiedBootState = g.merkmale.zustand,
                verifiedBootHash = g.merkmale.bootHash,
                osPatchLevel = g.merkmale.osPatch,
                vendorPatchLevel = g.merkmale.vendorPatch,
                bootPatchLevel = g.merkmale.bootPatch,
                gesetztWandMs = g.gesetztWandMs,
            )
        }
    }
}
